use std::fs::File;
use std::io::{BufReader, Cursor};
use std::sync::atomic::{AtomicI32, AtomicUsize, Ordering};
use std::sync::{Arc, Mutex};
use rustysynth::{SoundFont, Synthesizer, SynthesizerSettings};

static MAX_POLYPHONY: AtomicUsize = AtomicUsize::new(64);
static ACTIVE_SAMPLE_RATE: AtomicI32 = AtomicI32::new(44100);

pub struct RustAudioSynth {
    synth: Option<Synthesizer>,
    soundfont: Option<Arc<SoundFont>>,
    sample_rate: i32,
    max_polyphony: usize,
    active_sf_path: String,
    active_instrument_count: usize,
    master_gain: f32,
    target_gain: f32,
    fade_step: f32,
    pending_all_sound_off_at_zero: bool,
    scratch_left: Vec<f32>,
    scratch_right: Vec<f32>,
}

impl RustAudioSynth {
    pub fn new(sample_rate: i32) -> Self {
        let clamped_sr = sample_rate.clamp(16000, 192000);
        ACTIVE_SAMPLE_RATE.store(clamped_sr, Ordering::Relaxed);
        Self {
            synth: None,
            soundfont: None,
            sample_rate: clamped_sr,
            max_polyphony: MAX_POLYPHONY.load(Ordering::Relaxed).clamp(16, 512),
            active_sf_path: String::new(),
            active_instrument_count: 0,
            master_gain: 1.0,
            target_gain: 1.0,
            fade_step: 0.0,
            pending_all_sound_off_at_zero: false,
            scratch_left: vec![0.0f32; 2048],
            scratch_right: vec![0.0f32; 2048],
        }
    }

    pub fn load_soundfont(&mut self, sf_path: &str) -> bool {
        let file = match File::open(sf_path) {
            Ok(f) => f,
            Err(_) => return false,
        };
        let mut reader = BufReader::new(file);
        self.load_from_reader(&mut reader, sf_path)
    }

    pub fn load_soundfont_bytes(&mut self, sf_bytes: &[u8]) -> bool {
        let mut cursor = Cursor::new(sf_bytes);
        self.load_from_reader(&mut cursor, "<memory_bytes>")
    }

    fn load_from_reader<R: std::io::Read + std::io::Seek>(&mut self, reader: &mut R, path_desc: &str) -> bool {
        let sf = match SoundFont::new(reader) {
            Ok(s) => Arc::new(s),
            Err(_) => return false,
        };

        let mut settings = SynthesizerSettings::new(self.sample_rate);
        settings.enable_reverb_and_chorus = true;
        settings.maximum_polyphony = self.max_polyphony.clamp(16, 512);

        let inst_count = sf.get_presets().len();
        let synth = match Synthesizer::new(&sf, &settings) {
            Ok(s) => s,
            Err(_) => return false,
        };

        self.soundfont = Some(sf);
        self.synth = Some(synth);
        self.active_sf_path = path_desc.to_string();
        self.active_instrument_count = inst_count;
        self.master_gain = 1.0;
        self.target_gain = 1.0;
        self.fade_step = 0.0;
        self.pending_all_sound_off_at_zero = false;
        true
    }

    pub fn update_sample_rate(&mut self, new_sample_rate: i32) -> bool {
        let clamped_sr = new_sample_rate.max(22050);
        ACTIVE_SAMPLE_RATE.store(clamped_sr, Ordering::Relaxed);
        if self.sample_rate == clamped_sr {
            return false;
        }
        self.sample_rate = clamped_sr;
        if let Some(ref sf) = self.soundfont {
            let mut settings = SynthesizerSettings::new(clamped_sr);
            settings.enable_reverb_and_chorus = true;
            settings.maximum_polyphony = self.max_polyphony.clamp(16, 512);
            if let Ok(new_synth) = Synthesizer::new(sf, &settings) {
                self.synth = Some(new_synth);
                return true;
            }
        }
        false
    }

    pub fn update_max_polyphony(&mut self, polyphony: usize) -> bool {
        let clamped = polyphony.clamp(16, 512);
        if self.max_polyphony == clamped && self.synth.is_some() {
            return true;
        }
        self.max_polyphony = clamped;
        if let Some(ref sf) = self.soundfont {
            let mut settings = SynthesizerSettings::new(self.sample_rate);
            settings.enable_reverb_and_chorus = true;
            settings.maximum_polyphony = clamped;
            if let Ok(new_synth) = Synthesizer::new(sf, &settings) {
                self.synth = Some(new_synth);
                return true;
            } else {
                return false;
            }
        }
        true
    }

    pub fn render_interleaved(&mut self, out: &mut [f32]) -> usize {
        if out.len() < 2 {
            return 0;
        }
        let frame_count = out.len() / 2;
        let has_synth = if let Some(ref mut synth) = self.synth {
            if self.scratch_left.len() < frame_count {
                self.scratch_left.resize(frame_count, 0.0);
                self.scratch_right.resize(frame_count, 0.0);
            }
            let left = &mut self.scratch_left[..frame_count];
            let right = &mut self.scratch_right[..frame_count];
            left.fill(0.0);
            right.fill(0.0);
            synth.render(left, right);

            for i in 0..frame_count {
                if (self.master_gain - self.target_gain).abs() > 0.0001 {
                    if self.master_gain < self.target_gain {
                        self.master_gain = (self.master_gain + self.fade_step).min(self.target_gain);
                    } else {
                        self.master_gain = (self.master_gain - self.fade_step).max(self.target_gain);
                    }
                } else {
                    self.master_gain = self.target_gain;
                }
                let g = self.master_gain;
                left[i] *= g;
                right[i] *= g;
            }

            crate::dsp::process_global_dsp_stereo(left, right, self.sample_rate);

            for i in 0..frame_count {
                out[i * 2] = left[i];
                out[i * 2 + 1] = right[i];
            }
            true
        } else {
            crate::dsp::step_ducking_only(frame_count);
            for sample in out.iter_mut() {
                *sample = 0.0;
            }
            false
        };

        if has_synth && self.pending_all_sound_off_at_zero && self.master_gain <= 0.0001 && self.target_gain <= 0.0001 {
            self.master_gain = 0.0;
            self.pending_all_sound_off_at_zero = false;
            self.send_all_sound_off();
        }

        frame_count
    }

    pub fn process_midi_event(&mut self, status: u8, data1: u8, data2: u8) {
        if self.synth.is_none() {
            return;
        }
        let event_type = status & 0xF0;
        let channel = (status & 0x0F) as i32;

        if event_type == 0x90 && data2 > 0 {
            if self.master_gain <= 0.0001 {
                self.reset_gain();
            } else if self.master_gain < 1.0 || self.target_gain < 1.0 {
                self.fade_in(5.0);
            }
        }

        if let Some(ref mut synth) = self.synth {

            match event_type {
                0x90 => {
                    if data2 > 0 {
                        synth.note_on(channel, data1 as i32, data2 as i32);
                    } else {
                        synth.note_off(channel, data1 as i32);
                    }
                }
                0x80 => {
                    synth.note_off(channel, data1 as i32);
                }
                0xB0 => {
                    synth.process_midi_message(channel, 0xB0, data1 as i32, data2 as i32);
                }
                0xC0 => {
                    synth.process_midi_message(channel, 0xC0, data1 as i32, 0);
                }
                0xE0 => {
                    synth.process_midi_message(channel, 0xE0, data1 as i32, data2 as i32);
                }
                _ => {
                    if status == 0xFF {
                        synth.reset();
                    }
                }
            }
        }
    }

    pub fn send_all_notes_off(&mut self) {
        if let Some(ref mut synth) = self.synth {
            for ch in 0..16 {
                synth.process_midi_message(ch, 0xB0, 64, 0);  // Damper / Sustain Pedal Off
                synth.process_midi_message(ch, 0xB0, 123, 0); // All Notes Off (smooth release)
            }
        }
    }

    pub fn send_all_sound_off(&mut self) {
        if let Some(ref mut synth) = self.synth {
            for ch in 0..16 {
                synth.process_midi_message(ch, 0xB0, 64, 0);  // Damper / Sustain Pedal Off
                synth.process_midi_message(ch, 0xB0, 120, 0); // All Sound Off
                synth.process_midi_message(ch, 0xB0, 123, 0); // All Notes Off
            }
        }
    }

    pub fn fade_out(&mut self, duration_ms: f32) {
        self.target_gain = 0.0;
        let frames = (self.sample_rate as f32 * (duration_ms.max(1.0) / 1000.0)).max(1.0);
        self.fade_step = (self.master_gain.max(0.01) / frames).max(0.0001);
        self.pending_all_sound_off_at_zero = true;
    }

    pub fn fade_in(&mut self, duration_ms: f32) {
        self.target_gain = 1.0;
        let frames = (self.sample_rate as f32 * (duration_ms.max(1.0) / 1000.0)).max(1.0);
        self.fade_step = ((1.0 - self.master_gain).max(0.01) / frames).max(0.0001);
        self.pending_all_sound_off_at_zero = false;
    }

    pub fn reset_gain(&mut self) {
        self.master_gain = 1.0;
        self.target_gain = 1.0;
        self.fade_step = 0.0;
        self.pending_all_sound_off_at_zero = false;
    }

    pub fn reset(&mut self) {
        if let Some(ref mut synth) = self.synth {
            synth.reset();
        }
        self.reset_gain();
    }

    pub fn get_instrument_count(&self) -> usize {
        self.active_instrument_count
    }

    pub fn get_sf_path(&self) -> &str {
        &self.active_sf_path
    }
}

static GLOBAL_SYNTH: Mutex<Option<RustAudioSynth>> = Mutex::new(None);

pub fn init_global_synth(sample_rate: i32) -> bool {
    if let Ok(mut lock) = GLOBAL_SYNTH.lock() {
        *lock = Some(RustAudioSynth::new(sample_rate));
        true
    } else {
        false
    }
}

/// Ensures `GLOBAL_SYNTH` exists and matches `sample_rate` WITHOUT discarding an already-loaded SoundFont.
pub fn ensure_global_synth_sample_rate(sample_rate: i32) -> bool {
    let mut synth_recreated = false;
    if let Ok(mut lock) = GLOBAL_SYNTH.lock() {
        if let Some(ref mut synth) = *lock {
            synth_recreated = synth.update_sample_rate(sample_rate);
        } else {
            *lock = Some(RustAudioSynth::new(sample_rate));
        }
    } else {
        return false;
    }
    if synth_recreated {
        crate::sequencer::sync_global_synth_controllers();
    }
    true
}

/// Initializes `GLOBAL_SYNTH` at `sample_rate` (44100/48000) and mounts `sf_path` if provided and not already loaded.
pub fn init_or_update_android_synth(sf_path: &str, sample_rate: i32) -> bool {
    if !ensure_global_synth_sample_rate(sample_rate) {
        return false;
    }
    let clean_path = sf_path.trim();
    if clean_path.is_empty() {
        return true;
    }
    if get_global_soundfont_path() == clean_path && get_global_instrument_count() > 0 {
        return true;
    }
    load_global_soundfont(clean_path)
}

/// Zero-Freeze Async SoundFont Loading: performs disk I/O, parsing, and synthesizer creation
/// completely outside the `GLOBAL_SYNTH` mutex lock, swapping the new instance in instantaneously.
pub fn load_global_soundfont(sf_path: &str) -> bool {
    let sample_rate = if let Ok(lock) = GLOBAL_SYNTH.lock() {
        if let Some(ref synth) = *lock {
            synth.sample_rate
        } else {
            44100
        }
    } else {
        44100
    };

    let mut new_synth = RustAudioSynth::new(sample_rate);
    if !new_synth.load_soundfont(sf_path) {
        return false;
    }

    let swapped = if let Ok(mut lock) = GLOBAL_SYNTH.lock() {
        *lock = Some(new_synth);
        true
    } else {
        false
    };

    if swapped {
        crate::sequencer::sync_global_synth_controllers();
    }
    swapped
}

/// Zero-Freeze Async SoundFont Bytes Loading: performs byte parsing and synthesizer creation
/// completely outside the `GLOBAL_SYNTH` mutex lock, swapping the new instance in instantaneously.
pub fn load_global_soundfont_bytes(sf_bytes: &[u8]) -> bool {
    let sample_rate = if let Ok(lock) = GLOBAL_SYNTH.lock() {
        if let Some(ref synth) = *lock {
            synth.sample_rate
        } else {
            44100
        }
    } else {
        44100
    };

    let mut new_synth = RustAudioSynth::new(sample_rate);
    if !new_synth.load_soundfont_bytes(sf_bytes) {
        return false;
    }

    let swapped = if let Ok(mut lock) = GLOBAL_SYNTH.lock() {
        *lock = Some(new_synth);
        true
    } else {
        false
    };

    if swapped {
        crate::sequencer::sync_global_synth_controllers();
    }
    swapped
}

pub fn get_global_instrument_count() -> i32 {
    if let Ok(lock) = GLOBAL_SYNTH.lock() {
        if let Some(ref synth) = *lock {
            return synth.get_instrument_count() as i32;
        }
    }
    0
}

pub fn render_global_pcm_interleaved(out: &mut [f32]) -> usize {
    if let Ok(mut lock) = GLOBAL_SYNTH.lock() {
        if let Some(ref mut synth) = *lock {
            return synth.render_interleaved(out);
        }
    }
    0
}

pub fn send_global_midi_event(status: u8, data1: u8, data2: u8) -> bool {
    if let Ok(mut lock) = GLOBAL_SYNTH.lock() {
        if let Some(ref mut synth) = *lock {
            synth.process_midi_event(status, data1, data2);
            return true;
        }
    }
    false
}

pub fn send_all_sound_off_global() -> bool {
    if let Ok(mut lock) = GLOBAL_SYNTH.lock() {
        if let Some(ref mut synth) = *lock {
            synth.send_all_sound_off();
            return true;
        }
    }
    false
}

pub fn reset_global_gain() -> bool {
    if let Ok(mut lock) = GLOBAL_SYNTH.lock() {
        if let Some(ref mut synth) = *lock {
            synth.reset_gain();
            return true;
        }
    }
    false
}

pub fn fade_out_global(duration_ms: f32) -> bool {
    if let Ok(mut lock) = GLOBAL_SYNTH.lock() {
        if let Some(ref mut synth) = *lock {
            synth.fade_out(duration_ms);
            return true;
        }
    }
    false
}

pub fn fade_in_global(duration_ms: f32) -> bool {
    if let Ok(mut lock) = GLOBAL_SYNTH.lock() {
        if let Some(ref mut synth) = *lock {
            synth.fade_in(duration_ms);
            return true;
        }
    }
    false
}

pub fn reset_global_synth() -> bool {
    if let Ok(mut lock) = GLOBAL_SYNTH.lock() {
        if let Some(ref mut synth) = *lock {
            synth.reset();
            return true;
        }
    }
    false
}

pub fn set_global_max_polyphony(voices: i32) -> bool {
    let clamped = (voices.max(16) as usize).clamp(16, 512);
    MAX_POLYPHONY.store(clamped, Ordering::Relaxed);
    let mut updated = true;
    if let Ok(mut lock) = GLOBAL_SYNTH.lock() {
        if let Some(ref mut synth) = *lock {
            updated = synth.update_max_polyphony(clamped);
        }
    } else {
        return false;
    }
    if updated {
        crate::sequencer::sync_global_synth_controllers();
    }
    updated
}

pub fn get_global_max_polyphony() -> i32 {
    if let Ok(lock) = GLOBAL_SYNTH.lock() {
        if let Some(ref synth) = *lock {
            return synth.max_polyphony as i32;
        }
    }
    MAX_POLYPHONY.load(Ordering::Relaxed) as i32
}

pub fn get_global_sample_rate() -> i32 {
    if let Ok(lock) = GLOBAL_SYNTH.lock() {
        if let Some(ref synth) = *lock {
            return synth.sample_rate;
        }
    }
    ACTIVE_SAMPLE_RATE.load(Ordering::Relaxed)
}

pub fn get_global_soundfont_path() -> String {
    if let Ok(lock) = GLOBAL_SYNTH.lock() {
        if let Some(ref synth) = *lock {
            return synth.get_sf_path().to_string();
        }
    }
    String::new()
}

pub fn trigger_audio_panic_global() -> bool {
    if let Ok(mut lock) = GLOBAL_SYNTH.lock() {
        if let Some(ref mut synth) = *lock {
            synth.send_all_sound_off();
            synth.reset_gain();
        }
        return true;
    }
    false
}
