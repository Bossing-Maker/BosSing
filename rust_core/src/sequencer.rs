use std::sync::Mutex;
use crate::midi::{read_u16_be, read_u32_be, read_var_len};
use crate::synth;

#[derive(Clone, Debug)]
pub struct TimedMidiEvent {
    pub time_ms: f64,
    pub status: u8,
    pub data1: u8,
    pub data2: u8,
}

pub struct RustMidiSequencer {
    events: Vec<TimedMidiEvent>,
    is_playing: bool,
    current_pos_ms: f64,
    duration_ms: f64,
    event_cursor: usize,
    transpose_semitones: i32,
    tempo_scale: f32,
    melody_channel: Option<u8>,
    mute_melody: bool,
}

impl RustMidiSequencer {
    pub fn new() -> Self {
        Self {
            events: Vec::new(),
            is_playing: false,
            current_pos_ms: 0.0,
            duration_ms: 0.0,
            event_cursor: 0,
            transpose_semitones: 0,
            tempo_scale: 1.0,
            melody_channel: None,
            mute_melody: false,
        }
    }

    pub fn load_midi_bytes(&mut self, data: &[u8]) -> bool {
        match parse_midi_file(data) {
            Some((events, duration)) => {
                self.events = events;
                self.duration_ms = duration;
                self.current_pos_ms = 0.0;
                self.event_cursor = 0;
                self.is_playing = false;
                synth::reset_global_synth();
                true
            }
            None => false,
        }
    }

    pub fn play(&mut self) -> bool {
        if self.events.is_empty() {
            return false;
        }
        if self.current_pos_ms >= self.duration_ms {
            self.current_pos_ms = 0.0;
            self.event_cursor = 0;
        }
        self.is_playing = true;
        true
    }

    pub fn pause(&mut self) -> bool {
        self.is_playing = false;
        self.send_all_notes_off(None);
        true
    }

    pub fn stop(&mut self) -> bool {
        self.is_playing = false;
        self.current_pos_ms = 0.0;
        self.event_cursor = 0;
        self.send_all_notes_off(None);
        synth::reset_global_synth();
        true
    }

    pub fn seek_ms(&mut self, target_ms: i64) -> bool {
        let clamped = (target_ms as f64).clamp(0.0, self.duration_ms);
        self.send_all_notes_off(None);
        self.current_pos_ms = clamped;

        // Find event cursor
        let cursor = self.events.partition_point(|e| e.time_ms < clamped);
        self.event_cursor = cursor;

        // Replay latest Program Change (0xC0) and Volume CC (0xB0, CC 7) up to target_ms
        for ch in 0..16u8 {
            let last_program = self.events[..cursor]
                .iter()
                .rfind(|e| (e.status & 0xF0) == 0xC0 && (e.status & 0x0F) == ch);
            if let Some(p) = last_program {
                synth::send_global_midi_event(p.status, p.data1, p.data2);
            }

            let last_vol = self.events[..cursor]
                .iter()
                .rfind(|e| (e.status & 0xF0) == 0xB0 && (e.status & 0x0F) == ch && e.data1 == 7);
            if let Some(v) = last_vol {
                synth::send_global_midi_event(v.status, v.data1, v.data2);
            }
        }

        true
    }

    pub fn set_transpose(&mut self, semitones: i32) -> bool {
        let clamped = semitones.clamp(-12, 12);
        if self.transpose_semitones != clamped {
            for ch in 0..16u8 {
                if ch != 9 {
                    self.send_all_notes_off(Some(ch));
                }
            }
            self.transpose_semitones = clamped;
        }
        true
    }

    pub fn set_tempo_scale(&mut self, scale: f32) -> bool {
        let clamped = scale.clamp(0.5, 2.0);
        self.tempo_scale = clamped;
        true
    }

    pub fn set_melody_mute(&mut self, channel: i32, muted: bool) -> bool {
        if (0..16).contains(&channel) {
            let ch_u8 = channel as u8;
            self.melody_channel = Some(ch_u8);
            self.mute_melody = muted;
            if muted {
                self.send_all_notes_off(Some(ch_u8));
            }
            true
        } else {
            false
        }
    }

    pub fn get_position_ms(&self) -> i64 {
        self.current_pos_ms as i64
    }

    pub fn get_duration_ms(&self) -> i64 {
        self.duration_ms as i64
    }

    pub fn is_playing(&self) -> bool {
        self.is_playing
    }

    pub fn advance_and_dispatch(&mut self, frames: usize, sample_rate: i32) {
        if !self.is_playing || self.events.is_empty() || sample_rate <= 0 {
            return;
        }

        let delta_ms = (frames as f64 / sample_rate as f64) * 1000.0 * self.tempo_scale as f64;
        let target_ms = self.current_pos_ms + delta_ms;

        while self.event_cursor < self.events.len() {
            let evt = &self.events[self.event_cursor];
            if evt.time_ms > target_ms {
                break;
            }
            self.event_cursor += 1;

            let cmd = evt.status & 0xF0;
            let ch = evt.status & 0x0F;

            if self.mute_melody && self.melody_channel == Some(ch) && cmd == 0x90 && evt.data2 > 0 {
                // Mute melody Note On
                continue;
            }

            if ch != 9 && (cmd == 0x90 || cmd == 0x80) {
                let transposed_note = (evt.data1 as i32 + self.transpose_semitones).clamp(0, 127) as u8;
                synth::send_global_midi_event(evt.status, transposed_note, evt.data2);
            } else {
                synth::send_global_midi_event(evt.status, evt.data1, evt.data2);
            }
        }

        self.current_pos_ms = target_ms;

        if self.current_pos_ms >= self.duration_ms {
            self.is_playing = false;
            self.send_all_notes_off(None);
        }
    }

    fn send_all_notes_off(&self, target_channel: Option<u8>) {
        if let Some(ch) = target_channel {
            synth::send_global_midi_event(0xB0 | (ch & 0x0F), 123, 0);
        } else {
            for ch in 0..16u8 {
                synth::send_global_midi_event(0xB0 | ch, 123, 0);
            }
        }
    }
}

static GLOBAL_SEQUENCER: Mutex<Option<RustMidiSequencer>> = Mutex::new(None);

pub fn load_global_midi_bytes(data: &[u8]) -> bool {
    if let Ok(mut lock) = GLOBAL_SEQUENCER.lock() {
        if lock.is_none() {
            *lock = Some(RustMidiSequencer::new());
        }
        if let Some(ref mut seq) = *lock {
            return seq.load_midi_bytes(data);
        }
    }
    false
}

pub fn play_global_sequencer() -> bool {
    if let Ok(mut lock) = GLOBAL_SEQUENCER.lock() {
        if let Some(ref mut seq) = *lock {
            return seq.play();
        }
    }
    false
}

pub fn pause_global_sequencer() -> bool {
    if let Ok(mut lock) = GLOBAL_SEQUENCER.lock() {
        if let Some(ref mut seq) = *lock {
            return seq.pause();
        }
    }
    false
}

pub fn stop_global_sequencer() -> bool {
    if let Ok(mut lock) = GLOBAL_SEQUENCER.lock() {
        if let Some(ref mut seq) = *lock {
            return seq.stop();
        }
    }
    false
}

pub fn seek_global_sequencer_ms(target_ms: i64) -> bool {
    if let Ok(mut lock) = GLOBAL_SEQUENCER.lock() {
        if let Some(ref mut seq) = *lock {
            return seq.seek_ms(target_ms);
        }
    }
    false
}

pub fn set_global_transpose(semitones: i32) -> bool {
    if let Ok(mut lock) = GLOBAL_SEQUENCER.lock() {
        if let Some(ref mut seq) = *lock {
            return seq.set_transpose(semitones);
        }
    }
    false
}

pub fn set_global_tempo_scale(scale: f32) -> bool {
    if let Ok(mut lock) = GLOBAL_SEQUENCER.lock() {
        if let Some(ref mut seq) = *lock {
            return seq.set_tempo_scale(scale);
        }
    }
    false
}

pub fn set_global_melody_mute(channel: i32, muted: bool) -> bool {
    if let Ok(mut lock) = GLOBAL_SEQUENCER.lock() {
        if let Some(ref mut seq) = *lock {
            return seq.set_melody_mute(channel, muted);
        }
    }
    false
}

pub fn get_global_sequencer_position_ms() -> i64 {
    if let Ok(lock) = GLOBAL_SEQUENCER.lock() {
        if let Some(ref seq) = *lock {
            return seq.get_position_ms();
        }
    }
    0
}

pub fn get_global_sequencer_duration_ms() -> i64 {
    if let Ok(lock) = GLOBAL_SEQUENCER.lock() {
        if let Some(ref seq) = *lock {
            return seq.get_duration_ms();
        }
    }
    0
}

pub fn is_global_sequencer_playing() -> bool {
    if let Ok(lock) = GLOBAL_SEQUENCER.lock() {
        if let Some(ref seq) = *lock {
            return seq.is_playing();
        }
    }
    false
}

pub fn advance_and_dispatch_global(frames: usize, sample_rate: i32) {
    if let Ok(mut lock) = GLOBAL_SEQUENCER.lock() {
        if let Some(ref mut seq) = *lock {
            seq.advance_and_dispatch(frames, sample_rate);
        }
    }
}

fn parse_midi_file(bytes: &[u8]) -> Option<(Vec<TimedMidiEvent>, f64)> {
    if bytes.len() < 14 || &bytes[0..4] != b"MThd" {
        return None;
    }

    let mut pos = 4;
    let _hdr_len = read_u32_be(bytes, &mut pos)?;
    let _format = read_u16_be(bytes, &mut pos)?;
    let num_tracks = read_u16_be(bytes, &mut pos)? as usize;
    let raw_division = read_u16_be(bytes, &mut pos)?;

    let ticks_per_quarter = if (raw_division & 0x8000) == 0 {
        raw_division.max(1) as f64
    } else {
        120.0
    };

    struct RawTrackEvent {
        tick: u64,
        status: u8,
        data1: u8,
        data2: u8,
        meta_type: u8,
        meta_data: Vec<u8>,
    }

    let mut track_events_all: Vec<Vec<RawTrackEvent>> = Vec::with_capacity(num_tracks);

    for _ in 0..num_tracks {
        if pos + 8 > bytes.len() || &bytes[pos..pos + 4] != b"MTrk" {
            break;
        }
        pos += 4;
        let track_len = match read_u32_be(bytes, &mut pos) {
            Some(l) => l as usize,
            None => break,
        };

        let track_end = pos + track_len;
        let mut t_pos = pos;
        let mut current_tick = 0u64;
        let mut running_status = 0u8;
        let mut events = Vec::new();

        while t_pos < track_end && t_pos < bytes.len() {
            let delta = match read_var_len(bytes, &mut t_pos) {
                Some(d) => d,
                None => break,
            };
            current_tick += delta;
            if t_pos >= track_end || t_pos >= bytes.len() {
                break;
            }

            let mut status = bytes[t_pos];
            t_pos += 1;

            let mut data1: i32 = -1;
            let mut is_running_status = false;

            if (status & 0x80) == 0 {
                data1 = status as i32;
                status = running_status;
                is_running_status = true;
            } else if status < 0xF0 {
                running_status = status;
            } else if (0xF0..=0xF7).contains(&status) {
                running_status = 0;
            }

            if status == 0xFF {
                running_status = 0;
                if t_pos >= bytes.len() {
                    break;
                }
                let meta_type = bytes[t_pos];
                t_pos += 1;
                let meta_len = match read_var_len(bytes, &mut t_pos) {
                    Some(l) => l as usize,
                    None => break,
                };
                let meta_start = t_pos;
                t_pos += meta_len;
                let meta_data = if meta_start + meta_len <= bytes.len() {
                    bytes[meta_start..meta_start + meta_len].to_vec()
                } else {
                    Vec::new()
                };

                events.push(RawTrackEvent {
                    tick: current_tick,
                    status: 0xFF,
                    data1: 0,
                    data2: 0,
                    meta_type,
                    meta_data,
                });

                if meta_type == 0x2F {
                    break;
                }
                continue;
            }

            if (0xF0..=0xF7).contains(&status) {
                let len = match read_var_len(bytes, &mut t_pos) {
                    Some(l) => l as usize,
                    None => break,
                };
                t_pos += len;
                continue;
            }

            let command = status & 0xF0;

            let d1_byte = if is_running_status {
                data1 as u8
            } else if t_pos < bytes.len() {
                let b = bytes[t_pos];
                t_pos += 1;
                b
            } else {
                0
            };

            let d2_byte = if command == 0xC0 || command == 0xD0 {
                0
            } else if t_pos < bytes.len() {
                let b = bytes[t_pos];
                t_pos += 1;
                b
            } else {
                0
            };

            events.push(RawTrackEvent {
                tick: current_tick,
                status,
                data1: d1_byte,
                data2: d2_byte,
                meta_type: 0,
                meta_data: Vec::new(),
            });
        }
        track_events_all.push(events);
        pos = track_end;
    }

    struct TempoMapEntry {
        tick: u64,
        us_per_quarter: u32,
    }
    let mut tempo_map = vec![TempoMapEntry {
        tick: 0,
        us_per_quarter: 500000,
    }];

    for track in &track_events_all {
        for evt in track {
            if evt.status == 0xFF && evt.meta_type == 0x51 && evt.meta_data.len() == 3 {
                let us = ((evt.meta_data[0] as u32) << 16)
                    | ((evt.meta_data[1] as u32) << 8)
                    | (evt.meta_data[2] as u32);
                tempo_map.push(TempoMapEntry {
                    tick: evt.tick,
                    us_per_quarter: us,
                });
            }
        }
    }
    tempo_map.sort_by_key(|t| t.tick);

    let tick_to_ms = |target_tick: u64| -> f64 {
        let mut elapsed_ms = 0.0f64;
        let mut last_tick = 0u64;
        let mut current_us_per_quarter = 500000f64;

        for entry in &tempo_map {
            if entry.tick >= target_tick {
                break;
            }
            let delta_ticks = entry.tick - last_tick;
            let ms_per_tick = current_us_per_quarter / (ticks_per_quarter * 1000.0);
            elapsed_ms += delta_ticks as f64 * ms_per_tick;
            last_tick = entry.tick;
            current_us_per_quarter = entry.us_per_quarter as f64;
        }

        let delta_ticks = target_tick - last_tick;
        let ms_per_tick = current_us_per_quarter / (ticks_per_quarter * 1000.0);
        elapsed_ms + (delta_ticks as f64 * ms_per_tick)
    };

    let mut out_events = Vec::new();
    for track in track_events_all {
        for evt in track {
            if evt.status < 0xF0 {
                let time_ms = tick_to_ms(evt.tick);
                out_events.push(TimedMidiEvent {
                    time_ms,
                    status: evt.status,
                    data1: evt.data1,
                    data2: evt.data2,
                });
            }
        }
    }

    out_events.sort_by(|a, b| a.time_ms.partial_cmp(&b.time_ms).unwrap_or(std::cmp::Ordering::Equal));

    let duration_ms = out_events.last().map(|e| e.time_ms).unwrap_or(0.0);
    Some((out_events, duration_ms))
}
