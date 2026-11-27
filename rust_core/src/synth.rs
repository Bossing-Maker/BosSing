use std::fs::File;
use std::io::{BufReader, Cursor};
use std::sync::{Arc, Mutex};
use rustysynth::{SoundFont, Synthesizer, SynthesizerSettings};

pub struct RustAudioSynth {
    synth: Option<Synthesizer>,
    soundfont: Option<Arc<SoundFont>>,
    sample_rate: i32,
    active_sf_path: String,
    active_instrument_count: usize,
}

impl RustAudioSynth {
    pub fn new(sample_rate: i32) -> Self {
        Self {
            synth: None,
            soundfont: None,
            sample_rate: sample_rate.max(22050),
            active_sf_path: String::new(),
            active_instrument_count: 0,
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

        let inst_count = sf.get_presets().len();
        let synth = match Synthesizer::new(&sf, &settings) {
            Ok(s) => s,
            Err(_) => return false,
        };

        self.soundfont = Some(sf);
        self.synth = Some(synth);
        self.active_sf_path = path_desc.to_string();
        self.active_instrument_count = inst_count;
        true
    }

    pub fn render_interleaved(&mut self, out: &mut [f32]) -> usize {
        if out.len() < 2 {
            return 0;
        }
        let frame_count = out.len() / 2;
        if let Some(ref mut synth) = self.synth {
            let mut left = vec![0.0f32; frame_count];
            let mut right = vec![0.0f32; frame_count];
            synth.render(&mut left, &mut right);

            for i in 0..frame_count {
                out[i * 2] = left[i];
                out[i * 2 + 1] = right[i];
            }
            frame_count
        } else {
            for sample in out.iter_mut() {
                *sample = 0.0;
            }
            frame_count
        }
    }

    pub fn process_midi_event(&mut self, status: u8, data1: u8, data2: u8) {
        if let Some(ref mut synth) = self.synth {
            let event_type = status & 0xF0;
            let channel = (status & 0x0F) as i32;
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

    pub fn reset(&mut self) {
        if let Some(ref mut synth) = self.synth {
            synth.reset();
        }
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

pub fn load_global_soundfont(sf_path: &str) -> bool {
    if let Ok(mut lock) = GLOBAL_SYNTH.lock() {
        if let Some(ref mut synth) = *lock {
            return synth.load_soundfont(sf_path);
        }
    }
    false
}

pub fn load_global_soundfont_bytes(sf_bytes: &[u8]) -> bool {
    if let Ok(mut lock) = GLOBAL_SYNTH.lock() {
        if let Some(ref mut synth) = *lock {
            return synth.load_soundfont_bytes(sf_bytes);
        }
    }
    false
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

pub fn reset_global_synth() -> bool {
    if let Ok(mut lock) = GLOBAL_SYNTH.lock() {
        if let Some(ref mut synth) = *lock {
            synth.reset();
            return true;
        }
    }
    false
}
