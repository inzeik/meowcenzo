//! meowcenzo native audio core: Symphonia decoding -> AAudio output.
//!
//! Threading model (important for stability):
//!
//! * `TRANSPORT` serialises every operation that tears down / rebuilds playback
//!   (play, next, previous, seek, stop, auto-advance). Two of them can never
//!   interleave, so streams cannot leak and two decoders can never run at once.
//! * Each playback session has ONE decode thread. That thread *owns* its AAudio
//!   stream: it opens nothing, but it always closes it on exit (normal end,
//!   error, or panic). Other threads only touch the stream via `STREAM`, a mutex
//!   that is also held while the stream is closed, so there is no use-after-free.
//! * While a track change is in flight `isActive()` stays true and `PLAYING`
//!   keeps the user's intent. The Kotlin watchers therefore never see a bogus
//!   "playback ended" state in the middle of a transition.
//! * No panic can cross the JNI boundary (that would abort the whole app):
//!   every entry point is wrapped in `catch_unwind`, as is the decode thread.

use std::ffi::c_void;
use std::fs::File;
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
use symphonia::core::audio::SampleBuffer;
use symphonia::core::codecs::{Decoder, DecoderOptions};
use symphonia::core::errors::Error as SymError;
use symphonia::core::formats::{FormatOptions, FormatReader, SeekMode, SeekTo};
use symphonia::core::io::MediaSourceStream;
use symphonia::core::meta::MetadataOptions;
use symphonia::core::probe::Hint;
use symphonia::core::units::{Time, TimeBase};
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
    fn AAudioStream_getFramesWritten(stream: *mut AAudioStream) -> i64;
    fn AAudioStream_getFramesRead(stream: *mut AAudioStream) -> i64;
}

const AAUDIO_DIRECTION_OUTPUT: i32 = 0;
const AAUDIO_FORMAT_PCM_FLOAT: i32 = 2;
const AAUDIO_ERROR_WOULD_BLOCK: i32 = -884;
const AAUDIO_ERROR_TIMEOUT: i32 = -885;

/// Frames handed to AAudio per write call. Bounded so a huge FLAC block
/// (e.g. 16384 frames @ 192 kHz) can never exceed a single write timeout.
const WRITE_CHUNK_FRAMES: usize = 2048;
const WRITE_TIMEOUT_NS: i64 = 100_000_000; // 100 ms per chunk
/// If the stream accepts no data at all for this long, treat it as dead.
const STALL_LIMIT_MS: u32 = 5000;
const MAX_STREAM_REOPENS: u32 = 8;

// ---------- Global Player State ----------
/// The user's intent: true = should be audible, false = paused/stopped.
static PLAYING: AtomicBool = AtomicBool::new(false);
static POSITION_MS: AtomicU64 = AtomicU64::new(0);
static DURATION_MS: AtomicU64 = AtomicU64::new(0);
static CURRENT_INDEX: AtomicI64 = AtomicI64::new(-1);
static SHUFFLE: AtomicBool = AtomicBool::new(false);
static REPEAT_MODE: AtomicI32 = AtomicI32::new(0); // 0=off, 1=all, 2=one
/// Bumped on every teardown / new session. Threads compare against the value
/// they were started with to know they have been superseded.
static PLAYBACK_GEN: AtomicU64 = AtomicU64::new(0);
/// True while a track change / seek is being performed.
static TRANSITIONING: AtomicBool = AtomicBool::new(false);
/// Consecutive tracks that failed to play; stops endless skip loops.
static FAIL_STREAK: AtomicU32 = AtomicU32::new(0);
/// Why the last playback attempt failed, shown to the user.
static LAST_ERROR: Mutex<String> = Mutex::new(String::new());

/// 10-band equaliser settings (gains in dB). The version tells the decode thread to rebuild.
static EQ: Mutex<(bool, [f32; 10])> = Mutex::new((false, [0.0; 10]));
static EQ_VERSION: AtomicU64 = AtomicU64::new(1);
const EQ_BANDS: [f32; 10] = [31.0, 62.0, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0];

#[derive(Default)]
struct Biquad {
    b0: f32, b1: f32, b2: f32, a1: f32, a2: f32,
    z: [[f32; 2]; 2],
}

/// Peaking filters plus a pre-gain that keeps boosts from clipping.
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
                    if *freq >= rate * 0.45 {
                        continue;
                    }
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
        if self.filters.is_empty() {
            return;
        }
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
/// Serialises all teardown/rebuild operations. Never taken by the decode thread.
static TRANSPORT: Mutex<()> = Mutex::new(());
/// Raw `AAudioStream*` of the live session (0 = none). Held while the stream is
/// used from outside the decode thread and while it is closed.
static STREAM: Mutex<usize> = Mutex::new(0);
/// Join handle of the live decode thread (Some = a session is loaded).
static ACTIVE: Mutex<Option<JoinHandle<()>>> = Mutex::new(None);

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
enum EndReason {
    /// Track finished normally.
    Eof,
    /// A newer operation replaced this session; nothing more to do.
    Superseded,
    /// Unrecoverable decode / IO problem (or a panic) in this track.
    DecodeFailed,
    /// Audio output is gone and could not be re-opened.
    StreamLost,
}

#[derive(Clone, Copy, PartialEq, Eq)]
enum StartMode {
    /// Start audible (user action).
    Play,
    /// Keep whatever play/pause state the user currently has (seek, auto-advance).
    Inherit,
}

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
    fn new() -> Self {
        TRANSITIONING.store(true, Ordering::SeqCst);
        TransitionGuard
    }
}

impl Drop for TransitionGuard {
    fn drop(&mut self) {
        TRANSITIONING.store(false, Ordering::SeqCst);
    }
}

fn is_stale(gen: u64) -> bool {
    PLAYBACK_GEN.load(Ordering::SeqCst) != gen
}

/// Runs `f`, converting any panic into `default` so it can never unwind into
/// the JVM (which would abort the process).
fn guarded<T>(default: T, f: impl FnOnce() -> T) -> T {
    match panic::catch_unwind(AssertUnwindSafe(f)) {
        Ok(v) => v,
        Err(_) => {
            log::error!("panic caught at JNI boundary");
            default
        }
    }
}

// ---------- Stream helpers ----------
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

/// Stops and closes a stream owned by the calling decode thread.
fn release_stream(stream: *mut AAudioStream) {
    if stream.is_null() {
        return;
    }
    let mut g = STREAM.lock();
    if *g == stream as usize {
        *g = 0;
    }
    unsafe {
        AAudioStream_requestStop(stream);
        AAudioStream_close(stream);
    }
}

/// Tries the file's own rate first, then rates devices commonly accept.
/// Works for any PCM rate (44.1 kHz up to 384 kHz) and any bit depth, since
/// decoded audio is always passed to the device as 32-bit float.
fn open_output(file_rate: i32) -> Result<(*mut AAudioStream, i32), String> {
    let mut rates = vec![file_rate];
    for r in [48000, 44100, 96000, 192000, 384000] {
        if !rates.contains(&r) {
            rates.push(r);
        }
    }
    let mut last = String::from("no output rate");
    for rate in rates {
        match try_open_stream(rate, 2) {
            Ok(s) => {
                log::info!("AAudio opened {} Hz", rate);
                return Ok((s, rate));
            }
            Err(e) => {
                log::warn!("{e}");
                last = e;
            }
        }
    }
    Err(last)
}

/// Replaces a dead stream with a fresh, paused one at the same sample rate.
fn reopen_stream(stream: &mut *mut AAudioStream, rate: i32) -> Result<(), String> {
    let fresh = try_open_stream(rate, 2)?;
    unsafe {
        AAudioStream_requestPause(fresh);
    }
    let old = *stream;
    {
        let mut g = STREAM.lock();
        *g = fresh as usize;
    }
    *stream = fresh;
    if !old.is_null() {
        unsafe {
            AAudioStream_requestStop(old);
            AAudioStream_close(old);
        }
    }
    Ok(())
}

/// Output device went away (headphones unplugged, BT switch...). Re-open the
/// output and leave playback PAUSED so audio never jumps to the loudspeaker.
fn recover_stream(
    stream: &mut *mut AAudioStream,
    rate: i32,
    running: &mut bool,
    attempts: &mut u32,
) -> bool {
    if *attempts >= MAX_STREAM_REOPENS {
        return false;
    }
    *attempts += 1;
    match reopen_stream(stream, rate) {
        Ok(()) => {
            PLAYING.store(false, Ordering::SeqCst);
            *running = false;
            log::warn!("audio output lost; re-opened stream and paused");
            true
        }
        Err(e) => {
            log::error!("could not re-open audio output: {e}");
            false
        }
    }
}

/// Makes the real stream state match `PLAYING`. Returns the intended state.
fn sync_stream_state(stream: *mut AAudioStream, running: &mut bool) -> bool {
    let want = PLAYING.load(Ordering::SeqCst);
    if want != *running {
        unsafe {
            if want {
                AAudioStream_requestStart(stream);
            } else {
                AAudioStream_requestPause(stream);
            }
        }
        *running = want;
    }
    want
}

/// Waits (bounded) until everything written has actually been played, so the
/// tail of a track is never cut off.
fn drain_stream(stream: *mut AAudioStream, gen: u64) {
    if stream.is_null() {
        return;
    }
    let deadline = Instant::now() + Duration::from_millis(2000);
    loop {
        if is_stale(gen) || !PLAYING.load(Ordering::SeqCst) || Instant::now() >= deadline {
            break;
        }
        let written = unsafe { AAudioStream_getFramesWritten(stream) };
        let read = unsafe { AAudioStream_getFramesRead(stream) };
        if read >= written {
            break;
        }
        thread::sleep(Duration::from_millis(10));
    }
}

// ---------- Queue helpers ----------
fn random_index(len: usize, cur_idx: usize) -> usize {
    let t = std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.subsec_nanos() as usize)
        .unwrap_or(0);
    let mut r = t % len;
    if len > 1 && r == cur_idx {
        r = (r + 1) % len;
    }
    r
}

fn compute_auto_next(ignore_repeat_one: bool) -> Option<usize> {
    let pl = PLAYLIST.lock();
    let len = pl.len();
    if len == 0 {
        return None;
    }
    let cur = CURRENT_INDEX.load(Ordering::SeqCst);
    let cur_idx = if cur >= 0 { cur as usize } else { 0 };
    let mut repeat = REPEAT_MODE.load(Ordering::SeqCst);
    if ignore_repeat_one && repeat == 2 {
        repeat = 0;
    }
    let shuffle = SHUFFLE.load(Ordering::SeqCst);

    if repeat == 2 {
        return Some(cur_idx);
    }
    if shuffle {
        return Some(random_index(len, cur_idx));
    }
    if cur_idx + 1 < len {
        Some(cur_idx + 1)
    } else if repeat == 1 {
        Some(0)
    } else {
        None
    }
}

// ---------- Transport (callers must hold TRANSPORT) ----------

/// Stops the decode thread (if any) and releases its audio stream.
/// Does not touch PLAYING or POSITION_MS.
fn teardown() {
    PLAYBACK_GEN.fetch_add(1, Ordering::SeqCst);
    let handle = ACTIVE.lock().take();
    if let Some(h) = handle {
        let _ = h.join();
    }
    // Safety net: the decode thread normally closes its own stream.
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
    }
    if result.is_err() {
        PLAYING.store(false, Ordering::SeqCst);
    }
    result
}

/// Converts a packet timestamp to milliseconds, using the track's time base when known.
fn ts_to_ms(ts: u64, time_base: Option<TimeBase>, rate: usize) -> u64 {
    match time_base {
        Some(tb) => {
            let t = tb.calc_time(ts);
            t.seconds * 1000 + (t.frac * 1000.0) as u64
        }
        None => ts * 1000 / rate.max(1) as u64,
    }
}

/// Finds the real length by adding up packet durations. Only reads the file, so it is quick.
fn scan_duration_ms(path: &str) -> u64 {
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
    let rate = track.codec_params.sample_rate.unwrap_or(44100) as usize;
    let mut end_ts: u64 = 0;
    for _ in 0..50_000_000u32 {
        match format.next_packet() {
            Ok(p) => {
                if p.track_id() == track_id {
                    end_ts = p.ts() + p.dur();
                }
            }
            Err(_) => break,
        }
    }
    let ms = ts_to_ms(end_ts, time_base, rate);
    if ms <= 86_400_000 { ms } else { 0 }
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
    let track = format.default_track().ok_or("no default track")?;
    let track_id = track.id;
    let time_base = track.codec_params.time_base;

    let file_rate = (track.codec_params.sample_rate.unwrap_or(44100) as usize).max(1);
    let total_frames = track.codec_params.n_frames.unwrap_or(0);

    // Only trust durations that are plausible for a music file (under 24 hours).
    let duration_ms = match (total_frames * 1000).checked_div(file_rate as u64) {
        Some(d) if total_frames > 0 && d > 0 && d <= 86_400_000 => d,
        _ => 0,
    };
    let duration_ms = if duration_ms == 0 { scan_duration_ms(path) } else { duration_ms };
    let mut decoder = get_codecs()
        .make(&track.codec_params, &DecoderOptions::default())
        .map_err(|e| format!("decoder: {e}"))?;

    // Seeking past the end used to fail and silently restart the track from 0.
    let mut start_ms = offset_ms;
    if duration_ms > 0 && start_ms >= duration_ms {
        start_ms = duration_ms.saturating_sub(500);
    }
    if start_ms > 0 {
        let secs = start_ms / 1000;
        let frac = (start_ms % 1000) as f64 / 1000.0;
        match format.seek(
            SeekMode::Accurate,
            SeekTo::Time {
                time: Time::new(secs, frac),
                track_id: Some(track_id),
            },
        ) {
            Ok(_) => decoder.reset(),
            Err(e) => {
                // Playing from 0 while reporting `offset` made the position lie.
                log::warn!("seek failed: {e}; starting from the beginning");
                start_ms = 0;
            }
        }
    }

    Ok(Source { format, decoder, track_id, file_rate, duration_ms, start_ms, time_base })
}

/// Gapless: keep the same output stream and carry straight on with the next
/// track when its sample rate matches.
fn try_gapless(ctx: &mut DecodeCtx) -> bool {
    let old = CURRENT_INDEX.load(Ordering::SeqCst);
    let Some(next) = compute_auto_next(false) else { return false };
    let Some(path) = PLAYLIST.lock().get(next).cloned() else { return false };
    let Ok(src) = open_source(&path, 0) else { return false };
    if src.file_rate as i32 != ctx.stream_rate || is_stale(ctx.gen) {
        return false;
    }
    // Fails if the user picked another track in the meantime.
    if CURRENT_INDEX
        .compare_exchange(old, next as i64, Ordering::SeqCst, Ordering::SeqCst)
        .is_err()
    {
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
        format,
        decoder,
        track_id,
        stream_rate,
        start_offset_ms: start_ms,
        gen,
        time_base,
        file_rate,
    };

    let spawned = thread::Builder::new()
        .name("meow-decode".into())
        .spawn(move || run_session(ctx, stream_addr));

    match spawned {
        Ok(handle) => {
            *ACTIVE.lock() = Some(handle);
            Ok(())
        }
        Err(e) => {
            release_stream(stream);
            Err(format!("spawn decode thread: {e}"))
        }
    }
}

fn play_index_locked(index: usize, offset_ms: u64, mode: StartMode) -> Result<(), String> {
    let path = {
        let pl = PLAYLIST.lock();
        pl.get(index)
            .cloned()
            .ok_or_else(|| "invalid playlist index".to_string())?
    };
    CURRENT_INDEX.store(index as i64, Ordering::SeqCst);
    start_internal(&path, offset_ms, mode)
}

/// User-initiated play of one index.
fn play_index_user(index: usize, offset_ms: u64, mode: StartMode) -> Result<(), String> {
    let _t = TRANSPORT.lock();
    FAIL_STREAK.store(0, Ordering::SeqCst);
    play_index_locked(index, offset_ms, mode)
}

/// Plays `first`, skipping over files that cannot be opened.
fn play_skipping_locked(first: usize, forward: bool) -> bool {
    let len = PLAYLIST.lock().len();
    if len == 0 {
        return false;
    }
    let mut idx = first % len;
    for _ in 0..len {
        match play_index_locked(idx, 0, StartMode::Play) {
            Ok(()) => return true,
            Err(e) => {
                log::warn!("cannot play index {idx}: {e}; skipping");
                idx = if forward { (idx + 1) % len } else { (idx + len - 1) % len };
            }
        }
    }
    false
}

/// Moves on after a track ended. Caller holds TRANSPORT.
fn advance_locked(after_failure: bool) {
    let len = PLAYLIST.lock().len();
    let mut tries = 0usize;
    let mut candidate = compute_auto_next(after_failure);
    while let Some(ni) = candidate {
        if FAIL_STREAK.load(Ordering::SeqCst) as usize >= len.max(1) {
            log::error!("every track failed in a row; stopping");
            break;
        }
        match play_index_locked(ni, 0, StartMode::Inherit) {
            Ok(()) => return,
            Err(e) => {
                log::warn!("auto-advance: cannot play index {ni}: {e}");
                FAIL_STREAK.fetch_add(1, Ordering::SeqCst);
                tries += 1;
                if tries >= len {
                    break;
                }
                candidate = compute_auto_next(true);
            }
        }
    }
    stop_locked();
}

// ---------- Decode thread ----------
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
        Err(_) => {
            log::error!("decode thread panicked; ending this track safely");
            EndReason::DecodeFailed
        }
    };

    if reason == EndReason::Eof {
        drain_stream(stream, gen);
    }
    release_stream(stream);
    log::info!("playback loop finished: {:?}", reason);

    if reason != EndReason::Superseded && !is_stale(gen) {
        let follow = thread::Builder::new()
            .name("meow-advance".into())
            .spawn(move || {
                let _ = panic::catch_unwind(AssertUnwindSafe(|| follow_up(gen, reason)));
            });
        if let Err(e) = follow {
            log::error!("could not spawn follow-up thread: {e}");
        }
    }
}

/// Runs after a session ended on its own (not because of a user action).
fn follow_up(gen: u64, reason: EndReason) {
    let _t = TRANSPORT.lock();
    if is_stale(gen) {
        return; // the user did something in the meantime
    }
    match reason {
        EndReason::Superseded => {}
        EndReason::StreamLost => stop_locked(),
        EndReason::Eof => {
            FAIL_STREAK.store(0, Ordering::SeqCst);
            advance_locked(false);
        }
        EndReason::DecodeFailed => {
            FAIL_STREAK.fetch_add(1, Ordering::SeqCst);
            advance_locked(true);
        }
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
            let frac = (*resample_pos - idx as f64) as f32;
            let l = stereo[idx * 2] * (1.0 - frac) + stereo[next * 2] * frac;
            let r = stereo[idx * 2 + 1] * (1.0 - frac) + stereo[next * 2 + 1] * frac;
            out.push(l);
            out.push(r);
            *resample_pos += ratio;
        }
        *resample_pos -= in_frames as f64;
        if *resample_pos < 0.0 {
            *resample_pos = 0.0;
        }
        out
    }
}

fn fail(msg: String) -> EndReason {
    *LAST_ERROR.lock() = msg;
    EndReason::DecodeFailed
}

fn decode_loop(
    ctx: &mut DecodeCtx,
    stream: &mut *mut AAudioStream,
    running: &mut bool,
    eq: &mut Equalizer,
) -> EndReason {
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
    // Set when the decoder asked for a reset; applied at the top of the next
    // iteration (keeps the decoder un-borrowed while we call reset()).
    let mut pending_reset = false;

    loop {
        if is_stale(gen) {
            return EndReason::Superseded;
        }
        if pending_reset {
            ctx.decoder.reset();
            pending_reset = false;
        }
        if !sync_stream_state(*stream, running) {
            thread::sleep(Duration::from_millis(10));
            continue;
        }

        let packet = match ctx.format.next_packet() {
            Ok(p) => {
                reset_streak = 0;
                p
            }
            Err(SymError::IoError(e)) => match e.kind() {
                std::io::ErrorKind::UnexpectedEof => {
                    // An "EOF" with (almost) no audio played means a broken file.
                    let produced = played_frames.saturating_sub(session_start_frames);
                    return if produced >= (stream_rate as u64) / 4 {
                        EndReason::Eof
                    } else {
                        EndReason::DecodeFailed
                    };
                }
                std::io::ErrorKind::Interrupted | std::io::ErrorKind::WouldBlock => {
                    thread::sleep(Duration::from_millis(2));
                    continue;
                }
                _ => {
                    log::error!("packet io error: {e}");
                    return EndReason::DecodeFailed;
                }
            },
            Err(SymError::ResetRequired) => {
                reset_streak += 1;
                if reset_streak > 50 {
                    return fail("decoder keeps resetting".into());
                }
                ctx.decoder.reset();
                continue;
            }
            Err(e) => {
                return fail(format!("read packet: {e}"));
            }
        };

        if packet.track_id() != ctx.track_id {
            continue;
        }
        let packet_ts = packet.ts();

        let decoded = match ctx.decoder.decode(&packet) {
            Ok(d) => {
                decode_err_streak = 0;
                d
            }
            Err(SymError::DecodeError(_)) => {
                decode_err_streak += 1;
                if decode_err_streak > 500 {
                    return fail("too many decode errors".into());
                }
                continue;
            }
            Err(SymError::ResetRequired) => {
                reset_streak += 1;
                if reset_streak > 50 {
                    return EndReason::DecodeFailed;
                }
                pending_reset = true;
                continue;
            }
            Err(e) => {
                return fail(format!("decode: {e}"));
            }
        };

        // Use the *decoded* layout, not what the container header claimed, and
        // grow the sample buffer if a later packet is bigger than the first
        // (copy_interleaved_ref panics otherwise).
        let spec = *decoded.spec();
        let channels = spec.channels.count();
        if channels == 0 {
            continue;
        }
        let cap = decoded.capacity() as u64;
        if sample_buf.is_none() || cap > buf_cap_frames || channels != buf_channels {
            sample_buf = Some(SampleBuffer::<f32>::new(cap, spec));
            buf_cap_frames = cap;
            buf_channels = channels;
        }
        let in_rate = if spec.rate > 0 { spec.rate as f64 } else { stream_rate as f64 };

        let buf = match sample_buf.as_mut() {
            Some(b) => b,
            None => continue,
        };
        buf.copy_interleaved_ref(decoded);
        let samples = buf.samples();

        let in_frames = samples.len() / channels;
        if in_frames == 0 {
            continue;
        }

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

        let total_out_frames = out_stereo.len() / 2;
        let mut offset = 0usize;
        while offset < total_out_frames {
            if is_stale(gen) {
                return EndReason::Superseded;
            }
            // Paused mid-packet: hold the remaining samples until resumed.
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
                if is_stale(gen) {
                    return EndReason::Superseded;
                }
                if written == AAUDIO_ERROR_WOULD_BLOCK || written == AAUDIO_ERROR_TIMEOUT {
                    thread::sleep(Duration::from_millis(5));
                    continue;
                }
                log::warn!("AAudioStream_write error: {written}");
                if !recover_stream(stream, stream_rate, running, &mut reopen_attempts) {
                    return EndReason::StreamLost;
                }
                stalled_ms = 0;
                continue;
            }

            if written == 0 {
                // Buffer did not accept anything within the timeout.
                stalled_ms += (WRITE_TIMEOUT_NS / 1_000_000) as u32;
                if stalled_ms >= STALL_LIMIT_MS {
                    log::warn!("audio stream stalled; re-opening");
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
            let pos_ms = ts_to_ms(packet_ts, ctx.time_base, ctx.file_rate);
            POSITION_MS.store(pos_ms, Ordering::Relaxed);
        }
    }
}

// ---------- JNI Functions ----------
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

static INIT: Once = Once::new();

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_init(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
) {
    // Safe to call any number of times (Activity re-creation calls it again).
    // The old ndk_context::initialize_android_context call panicked on the
    // second call, and a panic across JNI aborts the app. It was never needed:
    // this crate talks to AAudio directly.
    INIT.call_once(|| {
        android_logger::init_once(
            android_logger::Config::default().with_max_level(log::LevelFilter::Info),
        );
        panic::set_hook(Box::new(|info| {
            log::error!("rust panic: {info}");
        }));
        log::info!("Rust core initialized");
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
        let items: Vec<String> = s
            .split('\n')
            .map(|x| x.trim().to_string())
            .filter(|x| !x.is_empty())
            .collect();

        let mut pl = PLAYLIST.lock();
        // Keep pointing at the playing track if it is still in the new list;
        // otherwise next()/auto-advance would restart from the wrong index.
        let cur = CURRENT_INDEX.load(Ordering::SeqCst);
        let current_path = if cur >= 0 { pl.get(cur as usize).cloned() } else { None };
        let new_idx = current_path
            .and_then(|p| items.iter().position(|x| *x == p))
            .map(|i| i as i64)
            .unwrap_or(-1);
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
            Err(e) => {
                log::error!("playIndex failed: {e}");
                JNI_FALSE
            }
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
        match play_index_user(idx, 0, StartMode::Play) {
            Ok(()) => JNI_TRUE,
            Err(e) => {
                log::error!("playFile failed: {e}");
                JNI_FALSE
            }
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_pause(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
) {
    guarded((), || {
        PLAYING.store(false, Ordering::SeqCst);
        let g = STREAM.lock();
        if *g != 0 {
            unsafe {
                AAudioStream_requestPause(*g as *mut AAudioStream);
            }
        }
        log::info!("pause called");
    })
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_resume(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
) {
    guarded((), || {
        let loaded = ACTIVE.lock().is_some() || TRANSITIONING.load(Ordering::SeqCst);
        if loaded {
            PLAYING.store(true, Ordering::SeqCst);
            let g = STREAM.lock();
            if *g != 0 {
                unsafe {
                    AAudioStream_requestStart(*g as *mut AAudioStream);
                }
            }
        }
        log::info!("resume called");
    })
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_stop(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
) {
    guarded((), || {
        {
            let _t = TRANSPORT.lock();
            stop_locked();
        }
        log::info!("stop called");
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
        if idx < 0 {
            return;
        }
        // Inherit: a seek while paused stays paused, and a pause pressed
        // during the seek is not overwritten.
        let _ = play_index_user(idx as usize, position_ms.max(0) as u64, StartMode::Inherit);
        log::info!("seekTo called: {}", position_ms);
    })
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_next(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
) {
    guarded((), || {
        let _t = TRANSPORT.lock();
        let len = PLAYLIST.lock().len();
        if len == 0 {
            return;
        }
        FAIL_STREAK.store(0, Ordering::SeqCst);
        let cur = CURRENT_INDEX.load(Ordering::SeqCst);
        let cur_idx = if cur >= 0 { cur as usize } else { 0 };
        let next_idx = if SHUFFLE.load(Ordering::SeqCst) {
            random_index(len, cur_idx)
        } else {
            (cur_idx + 1) % len
        };
        let _ = play_skipping_locked(next_idx, true);
    })
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_previous(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
) {
    guarded((), || {
        let _t = TRANSPORT.lock();
        let len = PLAYLIST.lock().len();
        if len == 0 {
            return;
        }
        FAIL_STREAK.store(0, Ordering::SeqCst);
        let cur = CURRENT_INDEX.load(Ordering::SeqCst);
        let cur_idx = if cur >= 0 { cur as usize } else { 0 };
        let prev_idx = (cur_idx + len - 1) % len;
        let _ = play_skipping_locked(prev_idx, false);
    })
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
    guarded(JNI_FALSE, || {
        // Stays true across track changes and seeks so the service and UI
        // never mistake a transition for "playback ended".
        if TRANSITIONING.load(Ordering::SeqCst) || ACTIVE.lock().is_some() {
            JNI_TRUE
        } else {
            JNI_FALSE
        }
    })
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
    guarded(std::ptr::null_mut(), || {
        let idx = CURRENT_INDEX.load(Ordering::Relaxed);
        if idx >= 0 {
            let path = PLAYLIST.lock().get(idx as usize).cloned();
            if let Some(path) = path {
                if let Ok(js) = env.new_string(path) {
                    return js.into_raw();
                }
            }
        }
        std::ptr::null_mut()
    })
}

#[no_mangle]
pub extern "system" fn Java_com_meowcenzo_NativePlayer_getLastError(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
) -> jstring {
    guarded(std::ptr::null_mut(), || {
        let msg = LAST_ERROR.lock().clone();
        match env.new_string(msg) {
            Ok(js) => js.into_raw(),
            Err(_) => std::ptr::null_mut(),
        }
    })
}