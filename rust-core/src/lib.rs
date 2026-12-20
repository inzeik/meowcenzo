use std::ffi::c_void;
use std::fs::File;
use std::path::Path;
use std::sync::atomic::{AtomicBool, AtomicI32, AtomicI64, AtomicU64, Ordering};
use std::thread::{self, JoinHandle};
use std::time::Duration;

use jni::JNIEnv;
use jni::objects::{JClass, JString};
use jni::sys::{jboolean, jint, jlong, jstring, JNI_FALSE, JNI_TRUE};
use parking_lot::Mutex;
use symphonia::core::audio::SampleBuffer;
use symphonia::core::codecs::DecoderOptions;
use symphonia::core::formats::{FormatOptions, SeekMode, SeekTo};
use symphonia::core::io::MediaSourceStream;
use symphonia::core::meta::MetadataOptions;
use symphonia::core::probe::Hint;
use symphonia::core::units::Time;
use symphonia::default::{get_codecs, get_probe};

// ---------- Raw AAudio FFI ----------
#[repr(C)]
struct AAudioStreamBuilder {
    _private: [u8; 0],
}

#[repr(C)]
struct AAudioStream {
    _private: [u8; 0],
}

#[link(name = "aaudio")]
extern "C" {
    fn AAudio_createStreamBuilder(builder: *mut *mut AAudioStreamBuilder) -> i32;
    fn AAudioStreamBuilder_setDirection(builder: *mut AAudioStreamBuilder, direction: i32);
    fn AAudioStreamBuilder_setFormat(builder: *mut AAudioStreamBuilder, format: i32);
    fn AAudioStreamBuilder_setSampleRate(builder: *mut AAudioStreamBuilder, sample_rate: i32);
    fn AAudioStreamBuilder_setChannelCount(builder: *mut AAudioStreamBuilder, channel_count: i32);
    fn AAudioStreamBuilder_openStream(
        builder: *mut AAudioStreamBuilder,
        stream: *mut *mut AAudioStream,
        error: *mut i32,
    ) -> i32;
    fn AAudioStreamBuilder_delete(builder: *mut AAudioStreamBuilder);
    fn AAudioStream_requestStart(stream: *mut AAudioStream) -> i32;
    fn AAudioStream_requestPause(stream: *mut AAudioStream) -> i32;
    fn AAudioStream_requestStop(stream: *mut AAudioStream) -> i32;
    fn AAudioStream_close(stream: *mut AAudioStream) -> i32;
    fn AAudioStream_write(
        stream: *mut AAudioStream,
        buffer: *const c_void,
        num_frames: i32,
        timeout_nanoseconds: i64,
    ) -> i32;
}

const AAUDIO_DIRECTION_OUTPUT: i32 = 0;
const AAUDIO_FORMAT_PCM_FLOAT: i32 = 2;

// ---------- Global Player State ----------
static PLAYING: AtomicBool = AtomicBool::new(false);
static STOPPING: AtomicBool = AtomicBool::new(false);
static POSITION_MS: AtomicU64 = AtomicU64::new(0);
static DURATION_MS: AtomicU64 = AtomicU64::new(0);
static CURRENT_INDEX: AtomicI64 = AtomicI64::new(-1);
static SHUFFLE: AtomicBool = AtomicBool::new(false);
static REPEAT_MODE: AtomicI32 = AtomicI32::new(0); // 0=off, 1=all, 2=one
static PLAYBACK_GEN: AtomicU64 = AtomicU64::new(0);
static PLAYLIST: Mutex<Vec<String>> = Mutex::new(Vec::new());

struct ActivePlayback {
    decode_handle: JoinHandle<()>,
    stream_ptr: usize,
}

static ACTIVE: Mutex<Option<ActivePlayback>> = Mutex::new(None);

fn stop_internal() {
    STOPPING.store(true, Ordering::SeqCst);
    PLAYING.store(false, Ordering::SeqCst);
    PLAYBACK_GEN.fetch_add(1, Ordering::SeqCst);

    let active = ACTIVE.lock().take();
    if let Some(a) = active {
        let stream_addr = a.stream_ptr;
        unsafe {
            let stream = stream_addr as *mut AAudioStream;
            if !stream.is_null() {
                AAudioStream_requestStop(stream);
            }
        }
        let _ = a.decode_handle.join();
        unsafe {
            let stream = stream_addr as *mut AAudioStream;
            if !stream.is_null() {
                AAudioStream_close(stream);
            }
        }
    }
    POSITION_MS.store(0, Ordering::SeqCst);
}

fn try_open_stream(sample_rate: i32, channels: i32) -> Result<*mut AAudioStream, String> {
    unsafe {
        let mut builder: *mut AAudioStreamBuilder = std::ptr::null_mut();
        let res = AAudio_createStreamBuilder(&mut builder);
        if res != 0 || builder.is_null() {
            return Err(format!("AAudio_createStreamBuilder failed: {res}"));
        }

        AAudioStreamBuilder_setDirection(builder, AAUDIO_DIRECTION_OUTPUT);
        AAudioStreamBuilder_setFormat(builder, AAUDIO_FORMAT_PCM_FLOAT);
        AAudioStreamBuilder_setSampleRate(builder, sample_rate);
        AAudioStreamBuilder_setChannelCount(builder, channels);

        let mut stream: *mut AAudioStream = std::ptr::null_mut();
        let mut err: i32 = 0;
        let open_res = AAudioStreamBuilder_openStream(builder, &mut stream, &mut err);
        AAudioStreamBuilder_delete(builder);

        if open_res != 0 || err != 0 || stream.is_null() {
            return Err(format!(
                "AAudio openStream failed at {}Hz: res={open_res}, err={err}",
                sample_rate
            ));
        }
        AAudioStream_requestStart(stream);
        Ok(stream)
    }
}

fn compute_auto_next() -> Option<usize> {
    let pl = PLAYLIST.lock();
    let len = pl.len();
    if len == 0 {
        return None;
    }
    let cur = CURRENT_INDEX.load(Ordering::SeqCst);
    let cur_idx = if cur >= 0 { cur as usize } else { 0 };
    let repeat = REPEAT_MODE.load(Ordering::SeqCst);
    let shuffle = SHUFFLE.load(Ordering::SeqCst);

    if repeat == 2 {
        return Some(cur_idx);
    }
    if shuffle {
        let t = std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .map(|d| d.subsec_nanos() as usize)
            .unwrap_or(0);
        let mut r = t % len;
        if len > 1 && r == cur_idx {
            r = (r + 1) % len;
        }
        return Some(r);
    }
    if cur_idx + 1 < len {
        Some(cur_idx + 1)
    } else if repeat == 1 {
        Some(0)
    } else {
        None
    }
}

fn start_internal(path: &str, offset_ms: u64, start_playing: bool) -> Result<(), String> {
    stop_internal();

    let file = File::open(path).map_err(|e| format!("open file: {e}"))?;
    let mss = MediaSourceStream::new(Box::new(file), Default::default());

    let mut hint = Hint::new();
    if let Some(ext) = Path::new(path).extension().and_then(|e| e.to_str()) {
        hint.with_extension(ext);
    }

    let probed = get_probe()
        .format(&hint, mss, &FormatOptions::default(), &MetadataOptions::default())
        .map_err(|e| format!("probe: {e}"))?;

    let mut format = probed.format;
    let track = format.default_track().ok_or("no default track")?;
    let track_id = track.id;

    let file_rate = track.codec_params.sample_rate.unwrap_or(44100) as usize;
    let file_channels = track.codec_params.channels.map(|c| c.count()).unwrap_or(2) as usize;
    let total_frames = track.codec_params.n_frames.unwrap_or(0);

    let duration_ms = if total_frames > 0 {
        (total_frames * 1000) / file_rate.max(1) as u64
    } else {
        0
    };
    DURATION_MS.store(duration_ms, Ordering::SeqCst);

    let mut decoder = get_codecs()
        .make(&track.codec_params, &DecoderOptions::default())
        .map_err(|e| format!("decoder: {e}"))?;

    if offset_ms > 0 {
        let secs = offset_ms / 1000;
        let frac = (offset_ms % 1000) as f64 / 1000.0;
        if let Err(e) = format.seek(
            SeekMode::Accurate,
            SeekTo::Time {
                time: Time::new(secs, frac),
                track_id: Some(track_id),
            },
        ) {
            log::warn!("seek failed: {e}");
        } else {
            decoder.reset();
        }
    }

    let (stream, stream_rate) = match try_open_stream(file_rate as i32, 2) {
        Ok(s) => {
            log::info!("AAudio opened native rate {} Hz", file_rate);
            (s, file_rate as i32)
        }
        Err(e1) => {
            log::warn!("{e1}; falling back to 48000 Hz stereo");
            let s = try_open_stream(48000, 2)?;
            (s, 48000)
        }
    };

    if !start_playing {
        unsafe {
            AAudioStream_requestPause(stream);
        }
    }

    STOPPING.store(false, Ordering::SeqCst);
    PLAYING.store(start_playing, Ordering::SeqCst);
    POSITION_MS.store(offset_ms, Ordering::SeqCst);

    let gen = PLAYBACK_GEN.fetch_add(1, Ordering::SeqCst) + 1;
    let stream_addr = stream as usize;

    let handle = thread::spawn(move || {
        let mut sample_buf: Option<SampleBuffer<f32>> = None;
        let mut played_frames: u64 = (offset_ms * stream_rate.max(1) as u64) / 1000;
        let stream = stream_addr as *mut AAudioStream;
        let ratio = file_rate as f64 / stream_rate as f64;
        let mut resample_pos: f64 = 0.0;

        loop {
            if STOPPING.load(Ordering::SeqCst) || PLAYBACK_GEN.load(Ordering::SeqCst) != gen {
                break;
            }
            if !PLAYING.load(Ordering::SeqCst) {
                thread::sleep(Duration::from_millis(10));
                continue;
            }

            let packet = match format.next_packet() {
                Ok(p) => p,
                Err(symphonia::core::errors::Error::IoError(e))
                    if e.kind() == std::io::ErrorKind::UnexpectedEof =>
                {
                    let next_idx = compute_auto_next();
                    if let Some(ni) = next_idx {
                        thread::spawn(move || {
                            for _ in 0..25 {
                                if STOPPING.load(Ordering::SeqCst)
                                    || PLAYBACK_GEN.load(Ordering::SeqCst) != gen
                                {
                                    return;
                                }
                                thread::sleep(Duration::from_millis(10));
                            }
                            if !STOPPING.load(Ordering::SeqCst)
                                && PLAYBACK_GEN.load(Ordering::SeqCst) == gen
                            {
                                let _ = play_index_internal(ni, 0, true);
                            }
                        });
                    } else {
                        thread::spawn(move || {
                            thread::sleep(Duration::from_millis(250));
                            if PLAYBACK_GEN.load(Ordering::SeqCst) == gen
                                && !STOPPING.load(Ordering::SeqCst)
                            {
                                stop_internal();
                            }
                        });
                    }
                    break;
                }
                Err(symphonia::core::errors::Error::ResetRequired) => continue,
                Err(e) => {
                    log::error!("packet error: {e}");
                    break;
                }
            };

            if packet.track_id() != track_id {
                continue;
            }

            let decoded = match decoder.decode(&packet) {
                Ok(d) => d,
                Err(symphonia::core::errors::Error::DecodeError(_)) => continue,
                Err(e) => {
                    log::error!("decode error: {e}");
                    break;
                }
            };

            if sample_buf.is_none() {
                sample_buf = Some(SampleBuffer::<f32>::new(
                    decoded.capacity() as u64,
                    *decoded.spec(),
                ));
            }
            let buf = sample_buf.as_mut().unwrap();
            buf.copy_interleaved_ref(decoded);
            let samples = buf.samples();

            let in_frames = samples.len() / file_channels;
            if in_frames == 0 {
                continue;
            }

            let mut stereo: Vec<f32> = Vec::with_capacity(in_frames * 2);
            for f in 0..in_frames {
                let base = f * file_channels;
                let l = if file_channels >= 1 { samples[base] } else { 0.0 };
                let r = if file_channels >= 2 { samples[base + 1] } else { l };
                stereo.push(l);
                stereo.push(r);
            }

            let out_stereo: Vec<f32> = if (ratio - 1.0).abs() < 0.001 {
                stereo
            } else if (ratio - 2.0).abs() < 0.001 {
                let out_frames = in_frames / 2;
                let mut out = Vec::with_capacity(out_frames * 2);
                for f in 0..out_frames {
                    let i0 = f * 2;
                    let i1 = i0 + 1;
                    let l = 0.5 * (stereo[i0 * 2] + stereo[i1 * 2]);
                    let r = 0.5 * (stereo[i0 * 2 + 1] + stereo[i1 * 2 + 1]);
                    out.push(l);
                    out.push(r);
                }
                out
            } else {
                let out_count = ((in_frames as f64) / ratio).floor() as usize;
                let mut out = Vec::with_capacity(out_count * 2);
                for _ in 0..out_count {
                    let idx = (resample_pos.floor() as usize).min(in_frames - 1);
                    let next = (idx + 1).min(in_frames - 1);
                    let frac = (resample_pos - idx as f64) as f32;
                    let l = stereo[idx * 2] * (1.0 - frac) + stereo[next * 2] * frac;
                    let r = stereo[idx * 2 + 1] * (1.0 - frac) + stereo[next * 2 + 1] * frac;
                    out.push(l);
                    out.push(r);
                    resample_pos += ratio;
                }
                resample_pos -= in_frames as f64;
                if resample_pos < 0.0 {
                    resample_pos = 0.0;
                }
                out
            };

            let out_frames = (out_stereo.len() / 2) as i32;
            if out_frames <= 0 {
                continue;
            }

            let written = unsafe {
                AAudioStream_write(
                    stream,
                    out_stereo.as_ptr() as *const c_void,
                    out_frames,
                    50_000_000,
                )
            };

            if written < 0 {
                if STOPPING.load(Ordering::SeqCst) {
                    break;
                }
                log::warn!("AAudioStream_write error: {written}");
                thread::sleep(Duration::from_millis(10));
                continue;
            }

            played_frames += out_frames as u64;
            let pos_ms = (played_frames * 1000) / stream_rate.max(1) as u64;
            POSITION_MS.store(pos_ms, Ordering::Relaxed);
        }

        log::info!("playback loop finished");
    });

    *ACTIVE.lock() = Some(ActivePlayback {
        decode_handle: handle,
        stream_ptr: stream_addr,
    });

    Ok(())
}

fn play_index_internal(index: usize, offset_ms: u64, start_playing: bool) -> Result<(), String> {
    let path = {
        let pl = PLAYLIST.lock();
        pl.get(index)
            .cloned()
            .ok_or_else(|| "invalid playlist index".to_string())?
    };
    CURRENT_INDEX.store(index as i64, Ordering::SeqCst);
    start_internal(&path, offset_ms, start_playing)
}

// ---------- JNI Functions ----------
#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_init(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
) {
    android_logger::init_once(
        android_logger::Config::default().with_max_level(log::LevelFilter::Info),
    );
    unsafe {
        ndk_context::initialize_android_context(std::ptr::null_mut(), std::ptr::null_mut());
    }
    log::info!("Rust core initialized");
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_setPlaylist(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
    playlist: JString<'_>,
) -> jboolean {
    let s: String = match env.get_string(&playlist) {
        Ok(v) => v.into(),
        Err(_) => return JNI_FALSE,
    };
    let items: Vec<String> = s
        .split('\n')
        .map(|x| x.trim().to_string())
        .filter(|x| !x.is_empty())
        .collect();
    *PLAYLIST.lock() = items;
    CURRENT_INDEX.store(-1, Ordering::SeqCst);
    JNI_TRUE
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_playIndex(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    index: jint,
    offset_ms: jlong,
) -> jboolean {
    match play_index_internal(index.max(0) as usize, offset_ms.max(0) as u64, true) {
        Ok(()) => JNI_TRUE,
        Err(e) => {
            log::error!("playIndex failed: {e}");
            JNI_FALSE
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_playFile(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
    path: JString<'_>,
) -> jboolean {
    let path_str: String = match env.get_string(&path) {
        Ok(s) => s.into(),
        Err(_) => return JNI_FALSE,
    };
    let idx = {
        let mut pl = PLAYLIST.lock();
        if let Some(pos) = pl.iter().position(|p| p == &path_str) {
            pos
        } else {
            pl.clear();
            pl.push(path_str);
            0
        }
    };
    match play_index_internal(idx, 0, true) {
        Ok(()) => JNI_TRUE,
        Err(e) => {
            log::error!("playFile failed: {e}");
            JNI_FALSE
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_pause(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
) {
    PLAYING.store(false, Ordering::SeqCst);
    let guard = ACTIVE.lock();
    if let Some(a) = guard.as_ref() {
        unsafe {
            let stream = a.stream_ptr as *mut AAudioStream;
            if !stream.is_null() {
                AAudioStream_requestPause(stream);
            }
        }
    }
    log::info!("pause called");
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_resume(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
) {
    let guard = ACTIVE.lock();
    if let Some(a) = guard.as_ref() {
        if !STOPPING.load(Ordering::SeqCst) {
            unsafe {
                let stream = a.stream_ptr as *mut AAudioStream;
                if !stream.is_null() {
                    AAudioStream_requestStart(stream);
                }
            }
            PLAYING.store(true, Ordering::SeqCst);
        }
    }
    log::info!("resume called");
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_stop(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
) {
    stop_internal();
    log::info!("stop called");
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_seekTo(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    position_ms: jlong,
) {
    let idx = CURRENT_INDEX.load(Ordering::SeqCst);
    if idx < 0 {
        return;
    }
    let was_playing = PLAYING.load(Ordering::SeqCst);
    let _ = play_index_internal(idx as usize, position_ms.max(0) as u64, was_playing);
    log::info!("seekTo called: {}", position_ms);
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_next(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
) {
    let len = PLAYLIST.lock().len();
    if len == 0 {
        return;
    }
    let cur = CURRENT_INDEX.load(Ordering::SeqCst);
    let cur_idx = if cur >= 0 { cur as usize } else { 0 };
    let next_idx = if SHUFFLE.load(Ordering::SeqCst) {
        let t = std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .map(|d| d.subsec_nanos() as usize)
            .unwrap_or(0);
        let mut r = t % len;
        if len > 1 && r == cur_idx {
            r = (r + 1) % len;
        }
        r
    } else {
        (cur_idx + 1) % len
    };
    let _ = play_index_internal(next_idx, 0, true);
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_previous(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
) {
    let len = PLAYLIST.lock().len();
    if len == 0 {
        return;
    }
    let cur = CURRENT_INDEX.load(Ordering::SeqCst);
    let cur_idx = if cur >= 0 { cur as usize } else { 0 };
    let prev_idx = (cur_idx + len - 1) % len;
    let _ = play_index_internal(prev_idx, 0, true);
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_setShuffle(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    enabled: jboolean,
) {
    SHUFFLE.store(enabled != 0, Ordering::SeqCst);
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_setRepeatMode(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    mode: jint,
) {
    REPEAT_MODE.store(mode, Ordering::SeqCst);
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_getPositionMs(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
) -> jlong {
    POSITION_MS.load(Ordering::Relaxed) as jlong
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_getDurationMs(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
) -> jlong {
    DURATION_MS.load(Ordering::Relaxed) as jlong
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_isPlaying(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
) -> jboolean {
    if PLAYING.load(Ordering::Relaxed) {
        JNI_TRUE
    } else {
        JNI_FALSE
    }
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_isActive(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
) -> jboolean {
    if ACTIVE.lock().is_some() {
        JNI_TRUE
    } else {
        JNI_FALSE
    }
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_getCurrentIndex(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
) -> jint {
    CURRENT_INDEX.load(Ordering::Relaxed) as jint
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_getCurrentPath(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
) -> jstring {
    let idx = CURRENT_INDEX.load(Ordering::Relaxed);
    if idx >= 0 {
        if let Some(path) = PLAYLIST.lock().get(idx as usize).cloned() {
            if let Ok(js) = env.new_string(path) {
                return js.into_raw();
            }
        }
    }
    std::ptr::null_mut()
}