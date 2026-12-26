use std::sync::atomic::{AtomicU32, Ordering};
use symphonia::core::formats::FormatReader;
use symphonia::core::meta::{Tag, Value};
use symphonia::core::probe::ProbedMetadata;

static GAIN_MODE: AtomicU32 = AtomicU32::new(0);

static TRACK_GAIN_DB: AtomicU32 = AtomicU32::new(0); 
static ALBUM_GAIN_DB: AtomicU32 = AtomicU32::new(0); 

pub fn set_gain_mode(mode: u32) {
    GAIN_MODE.store(mode, Ordering::SeqCst);
}

fn set_gain_db(atomic: &AtomicU32, db: f32) {
    atomic.store(db.to_bits(), Ordering::SeqCst);
}

fn get_gain_db(atomic: &AtomicU32) -> f32 {
    f32::from_bits(atomic.load(Ordering::SeqCst))
}

pub fn remember_gains(format: &mut Box<dyn FormatReader>, probed_meta: &mut ProbedMetadata) {
    set_gain_db(&TRACK_GAIN_DB, 0.0);
    set_gain_db(&ALBUM_GAIN_DB, 0.0);

    let mut track_gain: Option<f32> = None;
    let mut album_gain: Option<f32> = None;

    let mut check_tag = |tag: &Tag| {
        let name = tag.std_key.map(|k| format!("{k:?}")).unwrap_or_else(|| tag.key.clone()).to_uppercase();
        let val_str = match &tag.value {
            Value::String(s) => s.as_str(),
            _ => "",
        };

        if name.contains("REPLAYGAIN_TRACK_GAIN") || tag.key.eq_ignore_ascii_case("REPLAYGAIN_TRACK_GAIN") {
            if let Some(gain) = parse_gain_db(val_str) {
                track_gain = Some(gain);
            }
        } else if name.contains("REPLAYGAIN_ALBUM_GAIN") || tag.key.eq_ignore_ascii_case("REPLAYGAIN_ALBUM_GAIN") {
            if let Some(gain) = parse_gain_db(val_str) {
                album_gain = Some(gain);
            }
        }
    };

    if let Some(metadata) = format.metadata().current() {
        for tag in metadata.tags() {
            check_tag(tag);
        }
    }

    if let Some(meta_log) = probed_meta.get() {
        if let Some(metadata) = meta_log.current() {
            for tag in metadata.tags() {
                check_tag(tag);
            }
        }
    }

    if let Some(tg) = track_gain {
        set_gain_db(&TRACK_GAIN_DB, tg);
    }
    if let Some(ag) = album_gain {
        set_gain_db(&ALBUM_GAIN_DB, ag);
    }
}

fn parse_gain_db(s: &str) -> Option<f32> {
    let s = s.trim().trim_end_matches("dB").trim();
    s.parse::<f32>().ok()
}

pub struct Leveller {
    gain_factor: f32,
}

impl Default for Leveller {
    fn default() -> Self {
        let gain_mode = GAIN_MODE.load(Ordering::SeqCst);

        let gain_db = match gain_mode {
            1 => get_gain_db(&TRACK_GAIN_DB),
            2 => get_gain_db(&ALBUM_GAIN_DB),
            _ => 0.0,
        };

        let gain_factor = if gain_db != 0.0 {
            10.0f32.powf(gain_db.clamp(-24.0, 12.0) / 20.0)
        } else {
            1.0
        };

        Self {
            gain_factor,
        }
    }
}

impl Leveller {
    pub fn process(&mut self, stereo_samples: &mut [f32], _current_ms: u64, _duration_ms: u64) {
        let gain_factor = self.gain_factor;
        if gain_factor == 1.0 {
            return;
        }

        let num_frames = stereo_samples.len() / 2;
        if num_frames == 0 {
            return;
        }

        for f in 0..num_frames {
            let idx = f * 2;
            stereo_samples[idx] = (stereo_samples[idx] * gain_factor).clamp(-1.0, 1.0);
            stereo_samples[idx + 1] = (stereo_samples[idx + 1] * gain_factor).clamp(-1.0, 1.0);
        }
    }
}
