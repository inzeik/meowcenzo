

use std::collections::VecDeque;
use std::ffi::c_void;
use std::fs::File;
use std::io::{Read, Seek, SeekFrom};
use std::panic::{self, AssertUnwindSafe};
use std::path::Path;
use std::sync::atomic::{AtomicBool, AtomicI32, AtomicI64, AtomicU32, AtomicU64, Ordering};
use std::sync::Once;
use std::thread::{self, JoinHandle};
use std::time::{Duration, Instant};

use jni::JNIEnv;
use jni::objects::{JClass, JString};
use jni::sys::{jboolean, jint, jlong, jstring, JNI_FALSE, JNI_TRUE};
use parking_lot::Mutex;
mod levelling;
use levelling::Leveller;

use symphonia::core::audio::SampleBuffer;
use symphonia::core::codecs::{Decoder, DecoderOptions};
use symphonia::core::errors::Error as SymError;
use symphonia::core::formats::{FormatOptions, FormatReader, SeekMode, SeekTo};
use symphonia::core::io::MediaSourceStream;
use symphonia::core::meta::MetadataOptions;
use symphonia::core::probe::Hint;
use symphonia::core::units::{Time, TimeBase};
use symphonia::default::{get_codecs, get_probe};

#[repr(C)]
struct AAudioStreamBuilder { _private: [u8; 0] }

#[repr(C)]
struct AAudioStream { _private: [u8; 0] }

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
    fn AAudioStream_getFramesWritten(stream: *mut AAudioStream) -> i64;
    fn AAudioStream_getFramesRead(stream: *mut AAudioStream) -> i64;
}

const AAUDIO_DIRECTION_OUTPUT: i32 = 0;
const AAUDIO_FORMAT_PCM_FLOAT: i32 = 2;
const AAUDIO_ERROR_WOULD_BLOCK: i32 = -884;
const AAUDIO_ERROR_TIMEOUT: i32 = -885;

const WRITE_CHUNK_FRAMES: usize = 2048;
const WRITE_TIMEOUT_NS: i64 = 100_000_000;
const STALL_LIMIT_MS: u32 = 5000;
const MAX_STREAM_REOPENS: u32 = 8;
const MAX_PLAUSIBLE_MS: u64 = 86_400_000;

static PLAYING: AtomicBool = AtomicBool::new(false);
static POSITION_MS: AtomicU64 = AtomicU64::new(0);
static DURATION_MS: AtomicU64 = AtomicU64::new(0);
static CURRENT_INDEX: AtomicI64 = AtomicI64::new(-1);
static SHUFFLE: AtomicBool = AtomicBool::new(false);
static REPEAT_MODE: AtomicI32 = AtomicI32::new(0);
static PLAYBACK_GEN: AtomicU64 = AtomicU64::new(0);
static TRANSITIONING: AtomicBool = AtomicBool::new(false);
static FAIL_STREAK: AtomicU32 = AtomicU32::new(0);
static LAST_ERROR: Mutex<String> = Mutex::new(String::new());

static NATIVE_LOG: Mutex<VecDeque<String>> = Mutex::new(VecDeque::new());

static EQ: Mutex<(bool, [f32; 10])> = Mutex::new((false, [0.0; 10]));
static EQ_VERSION: AtomicU64 = AtomicU64::new(1);
const EQ_BANDS: [f32; 10] = [31.0, 62.0, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0];

fn nlog(level: &str, msg: &str) {
    match level {
        "E" => log::error!("{}", msg),
        "W" => log::warn!("{}", msg),
        _ => log::info!("{}", msg),
    }
    let mut q = NATIVE_LOG.lock();
    if q.len() >= 300 {
        q.pop_front();
    }
    q.push_back(format!("[{}] {}", level, msg));
}

#[derive(Default)]
struct Biquad {
    b0: f32, b1: f32, b2: f32, a1: f32, a2: f32,
    z: [[f32; 2]; 2],
}

#[derive(Default)]
struct Equalizer {
    version: u64,
    preamp: f32,
    filters: Vec<Biquad>,
}

impl Equalizer {
    fn process(&mut self, samples: &mut [f32], rate: f32) {
        let version = EQ_VERSION.load(Ordering::Acquire);
        if version != self.version {
            self.version = version;
            let (on, gains) = *EQ.lock();
            let old: Vec<[[f32; 2]; 2]> = self.filters.iter().map(|f| f.z).collect();
            self.filters.clear();
            let mut boost = 0.0f32;
            if on {
                for (freq, gain) in EQ_BANDS.iter().zip(gains.iter()) {
                    if *freq >= rate * 0.45 { continue; }
                    boost = boost.max(*gain);
                    let a = 10f32.powf(*gain / 40.0);
                    let w = 2.0 * std::f32::consts::PI * freq / rate;
                    let alpha = w.sin() / (2.0 * 1.41);
                    let a0 = 1.0 + alpha / a;
                    let z = old.get(self.filters.len()).copied().unwrap_or_default();
                    self.filters.push(Biquad {
                        b0: (1.0 + alpha * a) / a0,
                        b1: -2.0 * w.cos() / a0,
                        b2: (1.0 - alpha * a) / a0,
                        a1: -2.0 * w.cos() / a0,
                        a2: (1.0 - alpha / a) / a0,
                        z,
                    });
                }
            }
            self.preamp = 10f32.powf(-boost / 20.0);
        }
        if self.filters.is_empty() { return; }
        for (i, sample) in samples.iter_mut().enumerate() {
            let ch = i & 1;
            let mut x = *sample * self.preamp;
            for f in self.filters.iter_mut() {
                let y = f.b0 * x + f.z[ch][0];
                f.z[ch][0] = f.b1 * x - f.a1 * y + f.z[ch][1];
                f.z[ch][1] = f.b2 * x - f.a2 * y;
                x = y;
            }
            *sample = x.clamp(-1.0, 1.0);
        }
    }
}

static PLAYLIST: Mutex<Vec<String>> = Mutex::new(Vec::new());
static TRANSPORT: Mutex<()> = Mutex::new(());
static STREAM: Mutex<usize> = Mutex::new(0);
static ACTIVE: Mutex<Option<JoinHandle<()>>> = Mutex::new(None);

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
enum EndReason { Eof, Superseded, DecodeFailed, StreamLost }

#[derive(Clone, Copy, PartialEq, Eq)]
enum StartMode { Play, Inherit }

struct DecodeCtx {
    format: Box<dyn FormatReader>,
    decoder: Box<dyn Decoder>,
    track_id: u32,
    stream_rate: i32,
    start_offset_ms: u64,
    gen: u64,
    time_base: Option<TimeBase>,
    file_rate: usize,
}

struct TransitionGuard;
impl TransitionGuard {
    fn new() -> Self { TRANSITIONING.store(true, Ordering::SeqCst); TransitionGuard }
}
impl Drop for TransitionGuard {
    fn drop(&mut self) { TRANSITIONING.store(false, Ordering::SeqCst); }
}

fn is_stale(gen: u64) -> bool { PLAYBACK_GEN.load(Ordering::SeqCst) != gen }

fn guarded<T>(default: T, f: impl FnOnce() -> T) -> T {
    match panic::catch_unwind(AssertUnwindSafe(f)) {
        Ok(v) => v,
        Err(_) => {
            nlog("E", "panic caught at JNI boundary");
            default
        }
    }
}

fn find_alac_cookie(b: &[u8]) -> Option<(u32, u32)> {
    if b.len() < 36 { return None; }
    for i in 4..b.len().saturating_sub(31) {
        if &b[i..i + 4] == b"alac" {
            let size = u32::from_be_bytes([b[i - 4], b[i - 3], b[i - 2], b[i - 1]]);
            if size == 36 || size == 60 {
                let bits = b[i + 13] as u32;
                let rate = u32::from_be_bytes([b[i + 28], b[i + 29], b[i + 30], b[i + 31]]);
                if (16..=32).contains(&bits) && (8000..=768_000).contains(&rate) {
                    return Some((rate, bits));
                }
            }
        }
    }
    None
}

fn find_mvhd_ms(b: &[u8]) -> u64 {
    let mut i = 0usize;
    while i + 8 <= b.len() {
        let mut size = u32::from_be_bytes([b[i], b[i + 1], b[i + 2], b[i + 3]]) as usize;
        let typ = &b[i + 4..i + 8];
        let mut header = 8usize;
        if size == 1 {
            if i + 16 > b.len() { break; }
            let mut sz = [0u8; 8];
            sz.copy_from_slice(&b[i + 8..i + 16]);
            let s64 = u64::from_be_bytes(sz);
            if s64 > usize::MAX as u64 { break; }
            size = s64 as usize;
            header = 16;
        } else if size == 0 {
            size = b.len().saturating_sub(i);
        }
        if size < header || i.saturating_add(size) > b.len() { break; }

        if typ == b"mvhd" {
            let p = i + header;
            if p + 20 <= i + size {
                let version = b[p];
                let mut off = p + 4;
                if version == 1 {
                    off += 16;
                    if off + 12 <= i + size {
                        let timescale = u32::from_be_bytes([b[off], b[off + 1], b[off + 2], b[off + 3]]) as u64;
                        let dur = u64::from_be_bytes([
                            b[off + 4], b[off + 5], b[off + 6], b[off + 7],
                            b[off + 8], b[off + 9], b[off + 10], b[off + 11],
                        ]);
                        if timescale > 0 && dur > 0 {
                            let ms = dur.saturating_mul(1000) / timescale;
                            if ms > 0 && ms <= MAX_PLAUSIBLE_MS { return ms; }
                        }
                    }
                } else {
                    off += 8;
                    if off + 8 <= i + size {
                        let timescale = u32::from_be_bytes([b[off], b[off + 1], b[off + 2], b[off + 3]]) as u64;
                        let dur = u32::from_be_bytes([b[off + 4], b[off + 5], b[off + 6], b[off + 7]]) as u64;
                        if timescale > 0 && dur > 0 {
                            let ms = dur.saturating_mul(1000) / timescale;
                            if ms > 0 && ms <= MAX_PLAUSIBLE_MS { return ms; }
                        }
                    }
                }
            }
        }
        i = i.saturating_add(size);
    }
    0
}

fn read_alac_rate_and_bits(path: &str) -> Option<(u32, u32)> {
    let mut f = File::open(path).ok()?;
    let len = f.metadata().ok()?.len();
    let mut pos = 0u64;
    let mut moov: Option<(u64, u64)> = None;
    while pos + 8 <= len {
        if f.seek(SeekFrom::Start(pos)).is_err() { break; }
        let mut hdr = [0u8; 8];
        if f.read_exact(&mut hdr).is_err() { break; }
        let mut size = u32::from_be_bytes([hdr[0], hdr[1], hdr[2], hdr[3]]) as u64;
        let typ = [hdr[4], hdr[5], hdr[6], hdr[7]];
        let mut header = 8u64;
        if size == 1 {
            let mut ext = [0u8; 8];
            if f.read_exact(&mut ext).is_err() { break; }
            size = u64::from_be_bytes(ext);
            header = 16;
        } else if size == 0 {
            size = len.saturating_sub(pos);
        }
        if size < header { break; }
        if &typ == b"moov" {
            moov = Some((pos + header, size - header));
            break;
        }
        pos = pos.saturating_add(size);
    }
    if let Some((start, size)) = moov {
        if size > 0 && size <= 64 * 1024 * 1024 {
            let mut buf = vec![0u8; size as usize];
            if f.seek(SeekFrom::Start(start)).is_ok() && f.read_exact(&mut buf).is_ok() {
                if let Some(res) = find_alac_cookie(&buf) {
                    return Some(res);
                }
            }
        }
    }
    let scan_len = len.min(16 * 1024 * 1024) as usize;
    let mut buf = vec![0u8; scan_len];
    if f.seek(SeekFrom::Start(0)).is_ok() && f.read_exact(&mut buf).is_ok() {
        return find_alac_cookie(&buf);
    }
    None
}

fn mp4_duration_ms(path: &str) -> u64 {
    let mut f = match File::open(path) { Ok(f) => f, Err(_) => return 0 };
    let len = match f.metadata() { Ok(m) => m.len(), Err(_) => return 0 };
    let mut pos = 0u64;
    while pos + 8 <= len {
        if f.seek(SeekFrom::Start(pos)).is_err() { break; }
        let mut hdr = [0u8; 8];
        if f.read_exact(&mut hdr).is_err() { break; }
        let mut size = u32::from_be_bytes([hdr[0], hdr[1], hdr[2], hdr[3]]) as u64;
        let typ = [hdr[4], hdr[5], hdr[6], hdr[7]];
        let mut header = 8u64;
        if size == 1 {
            let mut ext = [0u8; 8];
            if f.read_exact(&mut ext).is_err() { break; }
            size = u64::from_be_bytes(ext);
            header = 16;
        } else if size == 0 {
            size = len.saturating_sub(pos);
        }
        if size < header { break; }
        if &typ == b"moov" {
            let inner_len = size - header;
            if inner_len > 64 * 1024 * 1024 { return 0; }
            let mut buf = vec![0u8; inner_len as usize];
            if f.read_exact(&mut buf).is_err() { return 0; }
            return find_mvhd_ms(&buf);
        }
        pos = pos.saturating_add(size);
    }
    0
}

fn try_open_stream(sample_rate: i32, channels: i32) -> Result<*mut AAudioStream, String> {
    if !(8000..=384_000).contains(&sample_rate) || channels < 1 {
        return Err(format!("invalid stream params {}Hz {}ch", sample_rate, channels));
    }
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

fn release_stream(stream: *mut AAudioStream) {
    if stream.is_null() { return; }
    let mut g = STREAM.lock();
    if *g == stream as usize { *g = 0; }
    unsafe {
        AAudioStream_requestStop(stream);
        AAudioStream_close(stream);
    }
}

fn open_output(file_rate: i32) -> Result<(*mut AAudioStream, i32), String> {
    let mut rates = Vec::new();
    if (8000..=384_000).contains(&file_rate) {
        rates.push(file_rate);
    }
    for r in [48_000, 44_100, 96_000, 192_000, 384_000] {
        if !rates.contains(&r) { rates.push(r); }
    }
    let mut last = String::from("no output rate");
    for rate in rates {
        match try_open_stream(rate, 2) {
            Ok(s) => {
                nlog("I", &format!("AAudio opened {} Hz", rate));
                return Ok((s, rate));
            }
            Err(e) => {
                nlog("W", &e);
                last = e;
            }
        }
    }
    Err(last)
}

fn reopen_stream(stream: &mut *mut AAudioStream, rate: i32) -> Result<(), String> {
    let fresh = try_open_stream(rate, 2)?;
    unsafe { AAudioStream_requestPause(fresh); }
    let old = *stream;
    { *STREAM.lock() = fresh as usize; }
    *stream = fresh;
    if !old.is_null() {
        unsafe {
            AAudioStream_requestStop(old);
            AAudioStream_close(old);
        }
    }
    Ok(())
}

fn recover_stream(
    stream: &mut *mut AAudioStream,
    rate: i32,
    running: &mut bool,
    attempts: &mut u32,
) -> bool {
    if *attempts >= MAX_STREAM_REOPENS { return false; }
    *attempts += 1;
    match reopen_stream(stream, rate) {
        Ok(()) => {
            PLAYING.store(false, Ordering::SeqCst);
            *running = false;
            nlog("W", "audio output lost; re-opened stream and paused");
            true
        }
        Err(e) => {
            nlog("E", &format!("could not re-open audio output: {e}"));
            false
        }
    }
}

fn sync_stream_state(stream: *mut AAudioStream, running: &mut bool) -> bool {
    let want = PLAYING.load(Ordering::SeqCst);
    if want != *running {
        unsafe {
            if want { AAudioStream_requestStart(stream); }
            else { AAudioStream_requestPause(stream); }
        }
        *running = want;
    }
    want
}

fn drain_stream(stream: *mut AAudioStream, gen: u64) {
    if stream.is_null() { return; }
    let deadline = Instant::now() + Duration::from_millis(2000);
    loop {
        if is_stale(gen) || !PLAYING.load(Ordering::SeqCst) || Instant::now() >= deadline { break; }
        let written = unsafe { AAudioStream_getFramesWritten(stream) };
        let read = unsafe { AAudioStream_getFramesRead(stream) };
        if read >= written { break; }
        thread::sleep(Duration::from_millis(10));
    }
}

fn random_index(len: usize, cur_idx: usize) -> usize {
    let t = std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.subsec_nanos() as usize)
        .unwrap_or(0);
    let mut r = t % len;
    if len > 1 && r == cur_idx { r = (r + 1) % len; }
    r
}

fn compute_auto_next(ignore_repeat_one: bool) -> Option<usize> {
    let pl = PLAYLIST.lock();
    let len = pl.len();
    if len == 0 { return None; }
    let cur = CURRENT_INDEX.load(Ordering::SeqCst);
    let cur_idx = if cur >= 0 { cur as usize } else { 0 };
    let mut repeat = REPEAT_MODE.load(Ordering::SeqCst);
    if ignore_repeat_one && repeat == 2 { repeat = 0; }
    let shuffle = SHUFFLE.load(Ordering::SeqCst);

    if repeat == 2 { return Some(cur_idx); }
    if shuffle { return Some(random_index(len, cur_idx)); }
    if cur_idx + 1 < len { Some(cur_idx + 1) }
    else if repeat == 1 { Some(0) }
    else { None }
}

fn teardown() {
    PLAYBACK_GEN.fetch_add(1, Ordering::SeqCst);
    let handle = ACTIVE.lock().take();
    if let Some(h) = handle { let _ = h.join(); }
    let leftover = {
        let mut g = STREAM.lock();
        let v = *g;
        *g = 0;
        v
    };
    if leftover != 0 {
        unsafe {
            let s = leftover as *mut AAudioStream;
            AAudioStream_requestStop(s);
            AAudioStream_close(s);
        }
    }
}

fn stop_locked() {
    let _transition = TransitionGuard::new();
    PLAYING.store(false, Ordering::SeqCst);
    teardown();
    POSITION_MS.store(0, Ordering::SeqCst);
}

fn start_internal(path: &str, offset_ms: u64, mode: StartMode) -> Result<(), String> {
    let _transition = TransitionGuard::new();
    teardown();
    *LAST_ERROR.lock() = String::new();
    let result = open_and_spawn(path, offset_ms, mode);
    if let Err(e) = &result {
        *LAST_ERROR.lock() = e.clone();
        nlog("E", &format!("start_internal failed: {e}"));
    }
    if result.is_err() {
        PLAYING.store(false, Ordering::SeqCst);
    }
    result
}

fn ts_to_ms(ts: u64, time_base: Option<TimeBase>, rate: usize) -> u64 {
    match time_base {
        Some(tb) => {
            let t = tb.calc_time(ts);
            t.seconds * 1000 + (t.frac * 1000.0) as u64
        }
        None => ts * 1000 / rate.max(1) as u64,
    }
}

fn scan_duration_ms(path: &str, fallback_rate: usize) -> u64 {
    let Ok(file) = File::open(path) else { return 0 };
    let mss = MediaSourceStream::new(Box::new(file), Default::default());
    let mut hint = Hint::new();
    if let Some(ext) = Path::new(path).extension().and_then(|e| e.to_str()) {
        hint.with_extension(ext);
    }
    let Ok(probed) = get_probe().format(&hint, mss, &FormatOptions::default(), &MetadataOptions::default()) else {
        return 0;
    };
    let mut format = probed.format;
    let Some(track) = format.default_track() else { return 0 };
    let (track_id, time_base) = (track.id, track.codec_params.time_base);
    let rate = track.codec_params.sample_rate
        .filter(|r| (8000..=768_000).contains(r))
        .map(|r| r as usize)
        .unwrap_or(fallback_rate)
        .max(1);
    let mut end_ts: u64 = 0;
    for _ in 0..50_000_000u32 {
        match format.next_packet() {
            Ok(p) => if p.track_id() == track_id { end_ts = p.ts() + p.dur(); },
            Err(_) => break,
        }
    }
    let ms = ts_to_ms(end_ts, time_base, rate);
    if ms > 0 && ms <= MAX_PLAUSIBLE_MS { ms } else { 0 }
}

struct Source {
    format: Box<dyn FormatReader>,
    decoder: Box<dyn Decoder>,
    track_id: u32,
    file_rate: usize,
    duration_ms: u64,
    start_ms: u64,
    time_base: Option<TimeBase>,
}

fn open_source(path: &str, offset_ms: u64) -> Result<Source, String> {
    let file = File::open(path).map_err(|e| format!("open file: {e}"))?;
    let mss = MediaSourceStream::new(Box::new(file), Default::default());

    let mut hint = Hint::new();
    if let Some(ext) = Path::new(path).extension().and_then(|e| e.to_str()) {
        hint.with_extension(ext);
    }

    let probed = get_probe()
        .format(&hint, mss, &FormatOptions { enable_gapless: true, ..Default::default() }, &MetadataOptions::default())
        .map_err(|e| format!("probe: {e}"))?;

    let mut format = probed.format;
    let mut probed_meta = probed.metadata;
    levelling::remember_gains(&mut format, &mut probed_meta);
    let track = format.default_track().ok_or("no default track")?;
    let track_id = track.id;
    let time_base = track.codec_params.time_base;

    let raw_rate = track.codec_params.sample_rate.unwrap_or(0) as u32;
    let mut file_rate_u32 = raw_rate;

    if !(8000..=768_000).contains(&file_rate_u32) {
        if let Some((alac_rate, _bits)) = read_alac_rate_and_bits(path) {
            nlog("I", &format!("ALAC cookie rate {} Hz", alac_rate));
            file_rate_u32 = alac_rate;
        } else if file_rate_u32 > 0 && file_rate_u32 <= 768 {
            file_rate_u32 *= 1000;
        } else {
            file_rate_u32 = 44_100;
            nlog("W", "sample rate unknown; defaulting to 44100 Hz");
        }
    }
    let file_rate = (file_rate_u32 as usize).max(1);
    let total_frames = track.codec_params.n_frames.unwrap_or(0);

    let mut duration_ms = 0u64;
    if total_frames > 0 {
        let d = total_frames.saturating_mul(1000) / file_rate as u64;
        if d > 0 && d <= MAX_PLAUSIBLE_MS { duration_ms = d; }
    }
    if duration_ms == 0 {
        let mp4d = mp4_duration_ms(path);
        if mp4d > 0 && mp4d <= MAX_PLAUSIBLE_MS { duration_ms = mp4d; }
    }
    if duration_ms == 0 {
        duration_ms = scan_duration_ms(path, file_rate);
    }

    nlog("I", &format!(
        "open_source: {} raw_rate={} file_rate={} frames={} dur_ms={}",
        Path::new(path).file_name().and_then(|s| s.to_str()).unwrap_or("?"),
        raw_rate, file_rate, total_frames, duration_ms
    ));

    let mut decoder = get_codecs()
        .make(&track.codec_params, &DecoderOptions::default())
        .map_err(|e| format!("decoder: {e}"))?;

    let mut start_ms = offset_ms;
    if duration_ms > 0 && start_ms >= duration_ms {
        start_ms = duration_ms.saturating_sub(500);
    }
    if start_ms > 0 {
        let secs = start_ms / 1000;
        let frac = (start_ms % 1000) as f64 / 1000.0;
        match format.seek(
            SeekMode::Accurate,
            SeekTo::Time { time: Time::new(secs, frac), track_id: Some(track_id) },
        ) {
            Ok(_) => decoder.reset(),
            Err(e) => {
                nlog("W", &format!("seek failed: {e}; starting from the beginning"));
                start_ms = 0;
            }
        }
    }

    Ok(Source { format, decoder, track_id, file_rate, duration_ms, start_ms, time_base })
}

fn try_gapless(ctx: &mut DecodeCtx) -> bool {
    let old = CURRENT_INDEX.load(Ordering::SeqCst);
    let Some(next) = compute_auto_next(false) else { return false };
    let Some(path) = PLAYLIST.lock().get(next).cloned() else { return false };
    let Ok(src) = open_source(&path, 0) else { return false };
    if src.file_rate as i32 != ctx.stream_rate || is_stale(ctx.gen) { return false; }
    if CURRENT_INDEX.compare_exchange(old, next as i64, Ordering::SeqCst, Ordering::SeqCst).is_err() {
        return false;
    }
    DURATION_MS.store(src.duration_ms, Ordering::SeqCst);
    POSITION_MS.store(0, Ordering::SeqCst);
    FAIL_STREAK.store(0, Ordering::SeqCst);
    ctx.format = src.format;
    ctx.decoder = src.decoder;
    ctx.track_id = src.track_id;
    ctx.time_base = src.time_base;
    ctx.file_rate = src.file_rate;
    ctx.start_offset_ms = 0;
    true
}

fn open_and_spawn(path: &str, offset_ms: u64, mode: StartMode) -> Result<(), String> {
    let Source { format, decoder, track_id, file_rate, duration_ms, start_ms, time_base } =
        open_source(path, offset_ms)?;
    DURATION_MS.store(duration_ms, Ordering::SeqCst);

    let (stream, stream_rate) = open_output(file_rate as i32)?;

    if mode == StartMode::Play {
        PLAYING.store(true, Ordering::SeqCst);
    }
    POSITION_MS.store(start_ms, Ordering::SeqCst);

    let gen = PLAYBACK_GEN.fetch_add(1, Ordering::SeqCst) + 1;
    let stream_addr = stream as usize;
    *STREAM.lock() = stream_addr;

    let ctx = DecodeCtx {
        format, decoder, track_id, stream_rate,
        start_offset_ms: start_ms, gen, time_base, file_rate,
    };

    let spawned = thread::Builder::new()
        .name("meow-decode".into())
        .spawn(move || run_session(ctx, stream_addr));

    match spawned {
        Ok(handle) => { *ACTIVE.lock() = Some(handle); Ok(()) }
        Err(e) => { release_stream(stream); Err(format!("spawn decode thread: {e}")) }
    }
}

fn play_index_locked(index: usize, offset_ms: u64, mode: StartMode) -> Result<(), String> {
    let path = {
        let pl = PLAYLIST.lock();
        pl.get(index).cloned().ok_or_else(|| "invalid playlist index".to_string())?
    };
    CURRENT_INDEX.store(index as i64, Ordering::SeqCst);
    start_internal(&path, offset_ms, mode)
}

fn play_index_user(index: usize, offset_ms: u64, mode: StartMode) -> Result<(), String> {
    let _t = TRANSPORT.lock();
    FAIL_STREAK.store(0, Ordering::SeqCst);
    play_index_locked(index, offset_ms, mode)
}

fn play_skipping_locked(first: usize, forward: bool) -> bool {
    let len = PLAYLIST.lock().len();
    if len == 0 { return false; }
    let mut idx = first % len;
    for _ in 0..len {
        match play_index_locked(idx, 0, StartMode::Play) {
            Ok(()) => return true,
            Err(e) => {
                nlog("W", &format!("cannot play index {idx}: {e}; skipping"));
                idx = if forward { (idx + 1) % len } else { (idx + len - 1) % len };
            }
        }
    }
    false
}

fn advance_locked(after_failure: bool) {
    let len = PLAYLIST.lock().len();
    let mut tries = 0usize;
    let mut candidate = compute_auto_next(after_failure);
    while let Some(ni) = candidate {
        if FAIL_STREAK.load(Ordering::SeqCst) as usize >= len.max(1) {
            nlog("E", "every track failed in a row; stopping");
            break;
        }
        match play_index_locked(ni, 0, StartMode::Inherit) {
            Ok(()) => return,
            Err(e) => {
                nlog("W", &format!("auto-advance: cannot play index {ni}: {e}"));
                FAIL_STREAK.fetch_add(1, Ordering::SeqCst);
                tries += 1;
                if tries >= len { break; }
                candidate = compute_auto_next(true);
            }
        }
    }
    stop_locked();
}

fn run_session(mut ctx: DecodeCtx, stream_addr: usize) {
    let gen = ctx.gen;
    let mut stream = stream_addr as *mut AAudioStream;
    let mut running = true;

    let outcome = panic::catch_unwind(AssertUnwindSafe(|| {
        let mut eq = Equalizer::default();
        loop {
            let reason = decode_loop(&mut ctx, &mut stream, &mut running, &mut eq);
            if reason != EndReason::Eof || !try_gapless(&mut ctx) {
                break reason;
            }
        }
    }));
    let reason = match outcome {
        Ok(r) => r,
        Err(_) => { nlog("E", "decode thread panicked; ending this track safely"); EndReason::DecodeFailed }
    };

    if reason == EndReason::Eof { drain_stream(stream, gen); }
    release_stream(stream);
    nlog("I", &format!("playback loop finished: {:?}", reason));

    if reason != EndReason::Superseded && !is_stale(gen) {
        let follow = thread::Builder::new()
            .name("meow-advance".into())
            .spawn(move || {
                let _ = panic::catch_unwind(AssertUnwindSafe(|| follow_up(gen, reason)));
            });
        if let Err(e) = follow { nlog("E", &format!("could not spawn follow-up thread: {e}")); }
    }
}

fn follow_up(gen: u64, reason: EndReason) {
    let _t = TRANSPORT.lock();
    if is_stale(gen) { return; }
    match reason {
        EndReason::Superseded => {}
        EndReason::StreamLost => stop_locked(),
        EndReason::Eof => { FAIL_STREAK.store(0, Ordering::SeqCst); advance_locked(false); }
        EndReason::DecodeFailed => { FAIL_STREAK.fetch_add(1, Ordering::SeqCst); advance_locked(true); }
    }
}

fn to_output_rate(stereo: Vec<f32>, in_frames: usize, ratio: f64, resample_pos: &mut f64) -> Vec<f32> {
    if (ratio - 1.0).abs() < 0.001 {
        stereo
    } else if (ratio - 2.0).abs() < 0.001 {
        let out_frames = in_frames / 2;
        let mut out = Vec::with_capacity(out_frames * 2);
        for f in 0..out_frames {
            let i0 = f * 2;
            let i1 = i0 + 1;
            out.push(0.5 * (stereo[i0 * 2] + stereo[i1 * 2]));
            out.push(0.5 * (stereo[i0 * 2 + 1] + stereo[i1 * 2 + 1]));
        }
        out
    } else {
        let out_count = ((in_frames as f64) / ratio).floor() as usize;
        let mut out = Vec::with_capacity(out_count * 2);
        for _ in 0..out_count {
            let idx = (resample_pos.floor() as usize).min(in_frames - 1);
            let next = (idx + 1).min(in_frames - 1);
            let frac = (*resample_pos - idx as f64) as f32;
            out.push(stereo[idx * 2] * (1.0 - frac) + stereo[next * 2] * frac);
            out.push(stereo[idx * 2 + 1] * (1.0 - frac) + stereo[next * 2 + 1] * frac);
            *resample_pos += ratio;
        }
        *resample_pos -= in_frames as f64;
        if *resample_pos < 0.0 { *resample_pos = 0.0; }
        out
    }
}

fn fail(msg: String) -> EndReason {
    *LAST_ERROR.lock() = msg.clone();
    nlog("E", &msg);
    EndReason::DecodeFailed
}

fn decode_loop(
    ctx: &mut DecodeCtx,
    stream: &mut *mut AAudioStream,
    running: &mut bool,
    eq: &mut Equalizer,
) -> EndReason {
    let mut leveller = Leveller::default();
    let gen = ctx.gen;
    let stream_rate = ctx.stream_rate.max(1);
    let mut sample_buf: Option<SampleBuffer<f32>> = None;
    let mut buf_cap_frames: u64 = 0;
    let mut buf_channels: usize = 0;
    let mut played_frames: u64 = (ctx.start_offset_ms * stream_rate as u64) / 1000;
    let session_start_frames = played_frames;
    let mut resample_pos: f64 = 0.0;
    let mut reopen_attempts: u32 = 0;
    let mut reset_streak: u32 = 0;
    let mut decode_err_streak: u32 = 0;
    let mut stalled_ms: u32 = 0;
    let mut pending_reset = false;

    loop {
        if is_stale(gen) { return EndReason::Superseded; }
        if pending_reset { ctx.decoder.reset(); pending_reset = false; }
        if !sync_stream_state(*stream, running) {
            thread::sleep(Duration::from_millis(10));
            continue;
        }

        let packet = match ctx.format.next_packet() {
            Ok(p) => { reset_streak = 0; p }
            Err(SymError::IoError(e)) => match e.kind() {
                std::io::ErrorKind::UnexpectedEof => {
                    let produced = played_frames.saturating_sub(session_start_frames);
                    return if produced >= (stream_rate as u64) / 4 { EndReason::Eof } else { EndReason::DecodeFailed };
                }
                std::io::ErrorKind::Interrupted | std::io::ErrorKind::WouldBlock => {
                    thread::sleep(Duration::from_millis(2));
                    continue;
                }
                _ => {
                    nlog("E", &format!("packet io error: {e}"));
                    return EndReason::DecodeFailed;
                }
            },
            Err(SymError::ResetRequired) => {
                reset_streak += 1;
                if reset_streak > 50 { return fail("decoder keeps resetting".into()); }
                ctx.decoder.reset();
                continue;
            }
            Err(e) => return fail(format!("read packet: {e}")),
        };

        if packet.track_id() != ctx.track_id { continue; }
        let packet_ts = packet.ts();

        let decoded = match ctx.decoder.decode(&packet) {
            Ok(d) => { decode_err_streak = 0; d }
            Err(SymError::DecodeError(_)) => {
                decode_err_streak += 1;
                if decode_err_streak <= 3 {
                    nlog("W", &format!("decode error #{} on track {}", decode_err_streak, ctx.track_id));
                }
                if decode_err_streak > 500 { return fail("too many decode errors".into()); }
                continue;
            }
            Err(SymError::ResetRequired) => {
                reset_streak += 1;
                if reset_streak > 50 { return EndReason::DecodeFailed; }
                pending_reset = true;
                continue;
            }
            Err(e) => return fail(format!("decode: {e}")),
        };

        let spec = *decoded.spec();
        let channels = spec.channels.count();
        if channels == 0 { continue; }
        let cap = decoded.capacity() as u64;
        if sample_buf.is_none() || cap > buf_cap_frames || channels != buf_channels {
            sample_buf = Some(SampleBuffer::<f32>::new(cap, spec));
            buf_cap_frames = cap;
            buf_channels = channels;
        }

        let spec_rate = spec.rate;
        let in_rate = if (8000..=768_000).contains(&spec_rate) {
            spec_rate as f64
        } else if (8000..=768_000).contains(&ctx.file_rate) {
            ctx.file_rate as f64
        } else {
            stream_rate as f64
        };

        let buf = match sample_buf.as_mut() { Some(b) => b, None => continue };
        buf.copy_interleaved_ref(decoded);
        let samples = buf.samples();

        let in_frames = samples.len() / channels;
        if in_frames == 0 { continue; }

        let mut stereo: Vec<f32> = Vec::with_capacity(in_frames * 2);
        for f in 0..in_frames {
            let base = f * channels;
            let l = samples[base];
            let r = if channels >= 2 { samples[base + 1] } else { l };
            stereo.push(l);
            stereo.push(r);
        }

        let ratio = in_rate / stream_rate as f64;
        let mut out_stereo = to_output_rate(stereo, in_frames, ratio, &mut resample_pos);
        eq.process(&mut out_stereo, stream_rate as f32);
        leveller.process(
            &mut out_stereo,
            ts_to_ms(packet_ts, ctx.time_base, ctx.file_rate),
            DURATION_MS.load(Ordering::SeqCst),
        );

        let total_out_frames = out_stereo.len() / 2;
        if total_out_frames == 0 {
            
            continue;
        }

        let mut offset = 0usize;
        while offset < total_out_frames {
            if is_stale(gen) { return EndReason::Superseded; }
            if !sync_stream_state(*stream, running) {
                thread::sleep(Duration::from_millis(10));
                continue;
            }

            let chunk = (total_out_frames - offset).min(WRITE_CHUNK_FRAMES);
            let written = unsafe {
                AAudioStream_write(
                    *stream,
                    out_stereo[offset * 2..].as_ptr() as *const c_void,
                    chunk as i32,
                    WRITE_TIMEOUT_NS,
                )
            };

            if written < 0 {
                if is_stale(gen) { return EndReason::Superseded; }
                if written == AAUDIO_ERROR_WOULD_BLOCK || written == AAUDIO_ERROR_TIMEOUT {
                    thread::sleep(Duration::from_millis(5));
                    continue;
                }
                nlog("W", &format!("AAudioStream_write error: {written}"));
                if !recover_stream(stream, stream_rate, running, &mut reopen_attempts) {
                    return EndReason::StreamLost;
                }
                stalled_ms = 0;
                continue;
            }

            if written == 0 {
                stalled_ms += (WRITE_TIMEOUT_NS / 1_000_000) as u32;
                if stalled_ms >= STALL_LIMIT_MS {
                    nlog("W", "audio stream stalled; re-opening");
                    if !recover_stream(stream, stream_rate, running, &mut reopen_attempts) {
                        return EndReason::StreamLost;
                    }
                    stalled_ms = 0;
                }
                continue;
            }

            stalled_ms = 0;
            let w = written as usize;
            offset += w;
            played_frames += w as u64;
            let pos_ms = played_frames * 1000 / stream_rate as u64;
            POSITION_MS.store(pos_ms, Ordering::Relaxed);
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_setEqualizer(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
    enabled: jboolean,
    gains: JString<'_>,
) {
    guarded((), || {
        let Ok(text) = env.get_string(&gains) else { return };
        let text: String = text.into();
        let mut bands = [0.0f32; 10];
        for (slot, value) in bands.iter_mut().zip(text.split(',')) {
            *slot = value.parse::<f32>().unwrap_or(0.0).clamp(-12.0, 12.0);
        }
        *EQ.lock() = (enabled != 0, bands);
        EQ_VERSION.fetch_add(1, Ordering::Release);
    })
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_setFadeMs(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    ms: jint,
) {
    levelling::set_fade_ms(ms.max(0) as u64);
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_setGainMode(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    mode: jint,
) {
    levelling::set_gain_mode(mode.max(0) as u32);
}

static INIT: Once = Once::new();

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_init(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
) {
    INIT.call_once(|| {
        android_logger::init_once(
            android_logger::Config::default()
                .with_tag("MeowcenzoRust")
                .with_max_level(log::LevelFilter::Info),
        );
        panic::set_hook(Box::new(|info| {
            let msg = format!("rust panic: {info}");
            log::error!("{}", msg);
            let mut q = NATIVE_LOG.lock();
            if q.len() >= 300 { q.pop_front(); }
            q.push_back(format!("[E] {}", msg));
        }));
        nlog("I", "Rust core initialized");
    });
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_setPlaylist(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
    playlist: JString<'_>,
) -> jboolean {
    guarded(JNI_FALSE, || {
        let s: String = match env.get_string(&playlist) {
            Ok(v) => v.into(),
            Err(_) => return JNI_FALSE,
        };
        let items: Vec<String> = s.split('\n').map(|x| x.trim().to_string()).filter(|x| !x.is_empty()).collect();
        let mut pl = PLAYLIST.lock();
        let cur = CURRENT_INDEX.load(Ordering::SeqCst);
        let current_path = if cur >= 0 { pl.get(cur as usize).cloned() } else { None };
        let new_idx = current_path.and_then(|p| items.iter().position(|x| *x == p)).map(|i| i as i64).unwrap_or(-1);
        *pl = items;
        CURRENT_INDEX.store(new_idx, Ordering::SeqCst);
        JNI_TRUE
    })
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_playIndex(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    index: jint,
    offset_ms: jlong,
) -> jboolean {
    guarded(JNI_FALSE, || {
        match play_index_user(index.max(0) as usize, offset_ms.max(0) as u64, StartMode::Play) {
            Ok(()) => JNI_TRUE,
            Err(e) => { nlog("E", &format!("playIndex failed: {e}")); JNI_FALSE }
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_playFile(
    mut env: JNIEnv<'_>,
    _class: JClass<'_>,
    path: JString<'_>,
) -> jboolean {
    guarded(JNI_FALSE, || {
        let path_str: String = match env.get_string(&path) {
            Ok(s) => s.into(),
            Err(_) => return JNI_FALSE,
        };
        nlog("I", &format!("playFile: {}", path_str));
        let idx = {
            let mut pl = PLAYLIST.lock();
            if let Some(pos) = pl.iter().position(|p| p == &path_str) { pos }
            else { pl.clear(); pl.push(path_str); 0 }
        };
        match play_index_user(idx, 0, StartMode::Play) {
            Ok(()) => JNI_TRUE,
            Err(e) => { nlog("E", &format!("playFile failed: {e}")); JNI_FALSE }
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_pause(_env: JNIEnv<'_>, _class: JClass<'_>) {
    guarded((), || {
        PLAYING.store(false, Ordering::SeqCst);
        let g = STREAM.lock();
        if *g != 0 { unsafe { AAudioStream_requestPause(*g as *mut AAudioStream); } }
        nlog("I", "pause called");
    })
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_resume(_env: JNIEnv<'_>, _class: JClass<'_>) {
    guarded((), || {
        let loaded = ACTIVE.lock().is_some() || TRANSITIONING.load(Ordering::SeqCst);
        if loaded {
            PLAYING.store(true, Ordering::SeqCst);
            let g = STREAM.lock();
            if *g != 0 { unsafe { AAudioStream_requestStart(*g as *mut AAudioStream); } }
        }
        nlog("I", "resume called");
    })
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_stop(_env: JNIEnv<'_>, _class: JClass<'_>) {
    guarded((), || {
        { let _t = TRANSPORT.lock(); stop_locked(); }
        nlog("I", "stop called");
    })
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_seekTo(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    position_ms: jlong,
) {
    guarded((), || {
        let idx = CURRENT_INDEX.load(Ordering::SeqCst);
        if idx < 0 { return; }
        let _ = play_index_user(idx as usize, position_ms.max(0) as u64, StartMode::Inherit);
        nlog("I", &format!("seekTo called: {}", position_ms));
    })
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_next(_env: JNIEnv<'_>, _class: JClass<'_>) {
    guarded((), || {
        let _t = TRANSPORT.lock();
        let len = PLAYLIST.lock().len();
        if len == 0 { return; }
        FAIL_STREAK.store(0, Ordering::SeqCst);
        let cur = CURRENT_INDEX.load(Ordering::SeqCst);
        let cur_idx = if cur >= 0 { cur as usize } else { 0 };
        let next_idx = if SHUFFLE.load(Ordering::SeqCst) { random_index(len, cur_idx) } else { (cur_idx + 1) % len };
        let _ = play_skipping_locked(next_idx, true);
    })
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_previous(_env: JNIEnv<'_>, _class: JClass<'_>) {
    guarded((), || {
        let _t = TRANSPORT.lock();
        let len = PLAYLIST.lock().len();
        if len == 0 { return; }
        FAIL_STREAK.store(0, Ordering::SeqCst);
        let cur = CURRENT_INDEX.load(Ordering::SeqCst);
        let cur_idx = if cur >= 0 { cur as usize } else { 0 };
        let prev_idx = (cur_idx + len - 1) % len;
        let _ = play_skipping_locked(prev_idx, false);
    })
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_setShuffle(_env: JNIEnv<'_>, _class: JClass<'_>, enabled: jboolean) {
    SHUFFLE.store(enabled != 0, Ordering::SeqCst);
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_setRepeatMode(_env: JNIEnv<'_>, _class: JClass<'_>, mode: jint) {
    REPEAT_MODE.store(mode, Ordering::SeqCst);
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_getPositionMs(_env: JNIEnv<'_>, _class: JClass<'_>) -> jlong {
    POSITION_MS.load(Ordering::Relaxed) as jlong
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_getDurationMs(_env: JNIEnv<'_>, _class: JClass<'_>) -> jlong {
    DURATION_MS.load(Ordering::Relaxed) as jlong
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_isPlaying(_env: JNIEnv<'_>, _class: JClass<'_>) -> jboolean {
    if PLAYING.load(Ordering::Relaxed) { JNI_TRUE } else { JNI_FALSE }
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_isActive(_env: JNIEnv<'_>, _class: JClass<'_>) -> jboolean {
    guarded(JNI_FALSE, || {
        if TRANSITIONING.load(Ordering::SeqCst) || ACTIVE.lock().is_some() { JNI_TRUE } else { JNI_FALSE }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_getCurrentIndex(_env: JNIEnv<'_>, _class: JClass<'_>) -> jint {
    CURRENT_INDEX.load(Ordering::Relaxed) as jint
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_getCurrentPath(env: JNIEnv<'_>, _class: JClass<'_>) -> jstring {
    guarded(std::ptr::null_mut(), || {
        let idx = CURRENT_INDEX.load(Ordering::Relaxed);
        if idx >= 0 {
            let path = PLAYLIST.lock().get(idx as usize).cloned();
            if let Some(path) = path {
                if let Ok(js) = env.new_string(path) { return js.into_raw(); }
            }
        }
        std::ptr::null_mut()
    })
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_getLastError(env: JNIEnv<'_>, _class: JClass<'_>) -> jstring {
    guarded(std::ptr::null_mut(), || {
        let msg = LAST_ERROR.lock().clone();
        match env.new_string(msg) {
            Ok(js) => js.into_raw(),
            Err(_) => std::ptr::null_mut(),
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_getNativeLog(env: JNIEnv<'_>, _class: JClass<'_>) -> jstring {
    guarded(std::ptr::null_mut(), || {
        let text = NATIVE_LOG.lock().iter().cloned().collect::<Vec<_>>().join("\n");
        match env.new_string(text) {
            Ok(js) => js.into_raw(),
            Err(_) => std::ptr::null_mut(),
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_clearNativeLog(_env: JNIEnv<'_>, _class: JClass<'_>) {
    guarded((), || { NATIVE_LOG.lock().clear(); })
}