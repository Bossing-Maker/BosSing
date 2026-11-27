use std::collections::HashMap;

struct MelodyTarget {
    melody_tracks: Vec<usize>,
    melody_channels: Vec<u8>,
}

#[inline]
pub(crate) fn read_u16_be(data: &[u8], pos: &mut usize) -> Option<u16> {
    if *pos + 2 > data.len() {
        return None;
    }
    let val = u16::from_be_bytes([data[*pos], data[*pos + 1]]);
    *pos += 2;
    Some(val)
}

#[inline]
pub(crate) fn read_u32_be(data: &[u8], pos: &mut usize) -> Option<u32> {
    if *pos + 4 > data.len() {
        return None;
    }
    let val = u32::from_be_bytes([data[*pos], data[*pos + 1], data[*pos + 2], data[*pos + 3]]);
    *pos += 4;
    Some(val)
}

#[inline]
pub(crate) fn read_var_len(data: &[u8], pos: &mut usize) -> Option<u64> {
    let mut val: u64 = 0;
    for _ in 0..4 {
        if *pos >= data.len() {
            return None;
        }
        let b = data[*pos];
        *pos += 1;
        val = (val << 7) | ((b & 0x7F) as u64);
        if (b & 0x80) == 0 {
            return Some(val);
        }
    }
    None
}

fn is_likely_lyric(text: &str) -> bool {
    let t = text.trim();
    if t.is_empty() || t.starts_with('@') || t.starts_with('\\') || t.starts_with('/') {
        return false;
    }
    t.chars()
        .any(|c| c.is_alphanumeric() || c == '\'' || c == '-')
}

fn detect_melody_internal(midi_bytes: &[u8], num_tracks: usize) -> MelodyTarget {
    let mut pos = 14;
    let keywords = [
        "melody", "vocal", "lead", "guide", "voice", "singer", "solo", "melodia", "melodie", "voz",
        "tune",
    ];

    let mut track_melody_name = Vec::new();
    let mut track_has_lyrics = Vec::new();
    let mut track_channels: Vec<Vec<u8>> = vec![Vec::new(); num_tracks];
    let mut all_channel_note_counts = [0u32; 16];

    let mut resolved_tracks = Vec::new();
    let mut resolved_channels = Vec::new();

    for t in 0..num_tracks {
        if pos + 8 > midi_bytes.len() || &midi_bytes[pos..pos + 4] != b"MTrk" {
            break;
        }
        pos += 4;
        let track_len = match read_u32_be(midi_bytes, &mut pos) {
            Some(l) => l as usize,
            None => break,
        };
        let track_end = pos + track_len;
        let mut running_status = 0u8;

        while pos < track_end && pos < midi_bytes.len() {
            if read_var_len(midi_bytes, &mut pos).is_none() {
                break;
            }
            if pos >= track_end || pos >= midi_bytes.len() {
                break;
            }

            let status_byte = midi_bytes[pos];
            let is_meta_or_sysex = status_byte >= 0xF0;

            if is_meta_or_sysex {
                pos += 1;
                running_status = 0;
                if status_byte == 0xFF {
                    if pos >= midi_bytes.len() {
                        break;
                    }
                    let meta_type = midi_bytes[pos];
                    pos += 1;
                    let meta_len = match read_var_len(midi_bytes, &mut pos) {
                        Some(l) => l as usize,
                        None => break,
                    };
                    let meta_data_start = pos;
                    pos += meta_len;

                    if meta_type == 0x03 && meta_data_start + meta_len <= midi_bytes.len() {
                        let name = String::from_utf8_lossy(
                            &midi_bytes[meta_data_start..meta_data_start + meta_len],
                        )
                        .to_lowercase();
                        if keywords.iter().any(|&kw| name.contains(kw)) {
                            track_melody_name.push(t);
                        }
                    } else if meta_type == 0x05 {
                        track_has_lyrics.push(t);
                    } else if meta_type == 0x01 && meta_data_start + meta_len <= midi_bytes.len() {
                        let text = String::from_utf8_lossy(
                            &midi_bytes[meta_data_start..meta_data_start + meta_len],
                        );
                        if is_likely_lyric(&text) {
                            track_has_lyrics.push(t);
                        }
                    } else if meta_type == 0x2F {
                        break;
                    }
                } else {
                    let len = match read_var_len(midi_bytes, &mut pos) {
                        Some(l) => l as usize,
                        None => break,
                    };
                    pos += len;
                }
            } else {
                let status = if status_byte >= 0x80 {
                    pos += 1;
                    running_status = status_byte;
                    status_byte
                } else {
                    running_status
                };

                let command = status & 0xF0;
                let channel = (status & 0x0F) as usize;

                if command == 0x80
                    || command == 0x90
                    || command == 0xA0
                    || command == 0xB0
                    || command == 0xE0
                {
                    if pos < midi_bytes.len() {
                        let _d1 = midi_bytes[pos];
                        pos += 1;
                    }
                    if pos < midi_bytes.len() {
                        let d2 = midi_bytes[pos];
                        pos += 1;
                        if command == 0x90 && d2 > 0 && channel != 9 {
                            if t < track_channels.len()
                                && !track_channels[t].contains(&(channel as u8))
                            {
                                track_channels[t].push(channel as u8);
                            }
                            if channel < 16 {
                                all_channel_note_counts[channel] += 1;
                            }
                        }
                    }
                } else if (command == 0xC0 || command == 0xD0) && pos < midi_bytes.len() {
                    pos += 1;
                }
            }
        }
        pos = track_end;
    }

    if num_tracks > 1 {
        let named_tracks: Vec<usize> = track_melody_name
            .into_iter()
            .filter(|&tr| tr < track_channels.len() && !track_channels[tr].is_empty())
            .collect();
        if !named_tracks.is_empty() {
            for tr in &named_tracks {
                resolved_tracks.push(*tr);
                for &ch in &track_channels[*tr] {
                    if !resolved_channels.contains(&ch) {
                        resolved_channels.push(ch);
                    }
                }
            }
        } else {
            let lyric_tracks: Vec<usize> = track_has_lyrics
                .into_iter()
                .filter(|&tr| tr < track_channels.len() && !track_channels[tr].is_empty())
                .collect();
            if !lyric_tracks.is_empty() {
                for tr in &lyric_tracks {
                    resolved_tracks.push(*tr);
                    for &ch in &track_channels[*tr] {
                        if !resolved_channels.contains(&ch) {
                            resolved_channels.push(ch);
                        }
                    }
                }
            }
        }
    }

    if resolved_tracks.is_empty() && resolved_channels.is_empty() {
        let best_ch = (0..16)
            .filter(|&ch| ch != 9)
            .max_by_key(|&ch| all_channel_note_counts[ch])
            .unwrap_or(0);
        if all_channel_note_counts[best_ch] > 0 {
            resolved_channels.push(best_ch as u8);
        }
    }

    MelodyTarget {
        melody_tracks: resolved_tracks,
        melody_channels: resolved_channels,
    }
}

pub(crate) fn detect_primary_melody_channel(midi_bytes: &[u8]) -> Option<u8> {
    if midi_bytes.len() < 14 || &midi_bytes[0..4] != b"MThd" {
        return None;
    }
    let num_tracks = u16::from_be_bytes([midi_bytes[10], midi_bytes[11]]) as usize;
    let target = detect_melody_internal(midi_bytes, num_tracks);
    target.melody_channels.first().copied()
}

pub(crate) fn process_midi_internal(
    midi_bytes: &[u8],
    semitones: i32,
    tempo_multiplier: f32,
    mute_melody: bool,
    melody_volume_multiplier: f32,
) -> Vec<u8> {
    let effective_melody_multiplier = if mute_melody {
        0.0f32
    } else {
        melody_volume_multiplier.clamp(0.0f32, 1.0f32)
    };
    let should_scale_melody = effective_melody_multiplier < 0.999f32;

    if semitones == 0 && (0.999f32..=1.001f32).contains(&tempo_multiplier) && !should_scale_melody {
        return midi_bytes.to_vec();
    }
    if midi_bytes.len() < 14 || &midi_bytes[0..4] != b"MThd" {
        return midi_bytes.to_vec();
    }

    let mut output = midi_bytes.to_vec();
    let mut pos = 4;

    let _hdr_len = match read_u32_be(&output, &mut pos) {
        Some(l) => l,
        None => return output,
    };
    let _format = match read_u16_be(&output, &mut pos) {
        Some(f) => f,
        None => return output,
    };
    let num_tracks = match read_u16_be(&output, &mut pos) {
        Some(n) => n as usize,
        None => return output,
    };
    let _time_div = match read_u16_be(&output, &mut pos) {
        Some(td) => td,
        None => return output,
    };

    let melody_target = if should_scale_melody {
        detect_melody_internal(&output, num_tracks)
    } else {
        MelodyTarget {
            melody_tracks: Vec::new(),
            melody_channels: Vec::new(),
        }
    };

    for t in 0..num_tracks {
        if pos + 8 > output.len() || &output[pos..pos + 4] != b"MTrk" {
            break;
        }
        pos += 4;

        let track_len = match read_u32_be(&output, &mut pos) {
            Some(l) => l as usize,
            None => break,
        };

        let track_end = pos + track_len;
        let mut running_status = 0u8;

        while pos < track_end && pos < output.len() {
            if read_var_len(&output, &mut pos).is_none() {
                break;
            }
            if pos >= track_end || pos >= output.len() {
                break;
            }

            let status_byte = output[pos];
            let is_meta_or_sysex = status_byte >= 0xF0;

            if is_meta_or_sysex {
                pos += 1;
                running_status = 0;
                if status_byte == 0xFF {
                    if pos >= output.len() {
                        break;
                    }
                    let meta_type = output[pos];
                    pos += 1;
                    let meta_len = match read_var_len(&output, &mut pos) {
                        Some(l) => l as usize,
                        None => break,
                    };
                    let meta_data_pos = pos;
                    pos += meta_len;

                    if meta_type == 0x51
                        && meta_len == 3
                        && (tempo_multiplier < 0.999f32 || tempo_multiplier > 1.001f32)
                        && meta_data_pos + 3 <= output.len()
                    {
                        let original_us = ((output[meta_data_pos] as i32 & 0xFF) << 16)
                            | ((output[meta_data_pos + 1] as i32 & 0xFF) << 8)
                            | (output[meta_data_pos + 2] as i32 & 0xFF);

                        let new_us = ((original_us as f64 / tempo_multiplier as f64) as i64)
                            .clamp(100_000, 2_000_000) as i32;

                        output[meta_data_pos] = ((new_us >> 16) & 0xFF) as u8;
                        output[meta_data_pos + 1] = ((new_us >> 8) & 0xFF) as u8;
                        output[meta_data_pos + 2] = (new_us & 0xFF) as u8;
                    }

                    if meta_type == 0x2F {
                        break;
                    }
                } else {
                    let len = match read_var_len(&output, &mut pos) {
                        Some(l) => l as usize,
                        None => break,
                    };
                    pos += len;
                }
            } else {
                let status = if status_byte >= 0x80 {
                    pos += 1;
                    running_status = status_byte;
                    status_byte
                } else {
                    running_status
                };

                let command = status & 0xF0;
                let channel = (status & 0x0F) as usize;

                if command == 0x80 || command == 0x90 || command == 0xA0 {
                    let note_pos = pos;
                    let original_note = if pos < output.len() {
                        output[pos] as i32
                    } else {
                        -1
                    };
                    pos += 1;

                    let data2_pos = pos;
                    let original_vel = if pos < output.len() { output[pos] } else { 0 };
                    pos += 1;

                    if semitones != 0
                        && channel != 9
                        && original_note >= 0
                        && note_pos < output.len()
                    {
                        let transposed = (original_note + semitones).clamp(0, 127) as u8;
                        output[note_pos] = transposed;
                    }

                    if command == 0x90 && should_scale_melody && channel != 9 {
                        let is_melody_target = if !melody_target.melody_tracks.is_empty() {
                            melody_target.melody_tracks.contains(&t)
                        } else {
                            melody_target.melody_channels.contains(&(channel as u8))
                        };

                        if is_melody_target && data2_pos < output.len() && original_vel > 0 {
                            if effective_melody_multiplier <= 0.0f32 {
                                output[data2_pos] = 0;
                            } else {
                                let scaled_vel =
                                    ((original_vel as f32 * effective_melody_multiplier) as i32)
                                        .clamp(1, 127) as u8;
                                output[data2_pos] = scaled_vel;
                            }
                        }
                    }
                } else if command == 0xB0 || command == 0xE0 {
                    pos += 2;
                } else if command == 0xC0 || command == 0xD0 {
                    pos += 1;
                }
            }
        }
        pos = track_end;
    }

    output
}

#[derive(Clone, Copy)]
pub(crate) struct RustMelodyNote {
    pub(crate) start_ms: i64,
    pub(crate) end_ms: i64,
    pub(crate) note_number: i32,
    pub(crate) channel: i32,
}

#[allow(dead_code)]
struct RustActiveNote {
    start_tick: u64,
    channel: u8,
}

struct TempoChange {
    tick: u64,
    us_per_quarter: u64,
}

fn tick_to_ms(tick: u64, time_division: u16, tempo_map: &[TempoChange]) -> i64 {
    let mut accumulated_ms = 0.0f64;
    let mut last_tick = 0u64;
    let mut current_us_per_quarter = 500000u64;

    for tempo in tempo_map {
        if tick <= tempo.tick {
            break;
        }
        let delta_ticks = tempo.tick - last_tick;
        let ms_per_tick = current_us_per_quarter as f64 / (time_division as f64 * 1000.0);
        accumulated_ms += delta_ticks as f64 * ms_per_tick;
        last_tick = tempo.tick;
        current_us_per_quarter = tempo.us_per_quarter;
    }

    let remaining_ticks = tick - last_tick;
    let ms_per_tick = current_us_per_quarter as f64 / (time_division as f64 * 1000.0);
    accumulated_ms += remaining_ticks as f64 * ms_per_tick;
    accumulated_ms as i64
}

#[derive(Clone, Debug)]
struct RawNote {
    channel: usize,
    note: i32,
    start_tick: u64,
    end_tick: u64,
}

pub(crate) fn extract_melody_notes_internal(midi_bytes: &[u8]) -> Vec<RustMelodyNote> {
    if midi_bytes.len() < 14 || &midi_bytes[0..4] != b"MThd" {
        return Vec::new();
    }

    let mut pos = 4;
    let _hdr_len = match read_u32_be(midi_bytes, &mut pos) {
        Some(l) => l,
        None => return Vec::new(),
    };
    let _format = match read_u16_be(midi_bytes, &mut pos) {
        Some(f) => f,
        None => return Vec::new(),
    };
    let num_tracks = match read_u16_be(midi_bytes, &mut pos) {
        Some(t) => t as usize,
        None => return Vec::new(),
    };
    let raw_division = match read_u16_be(midi_bytes, &mut pos) {
        Some(d) => d,
        None => return Vec::new(),
    };

    let time_division = if (raw_division & 0x8000) == 0 {
        raw_division.max(1)
    } else {
        120
    };

    let mut tempo_changes = vec![TempoChange {
        tick: 0,
        us_per_quarter: 500000,
    }];
    let mut raw_notes: Vec<RawNote> = Vec::new();
    let mut lyric_ticks: Vec<u64> = Vec::new();

    for _t in 0..num_tracks {
        if pos + 8 > midi_bytes.len() || &midi_bytes[pos..pos + 4] != b"MTrk" {
            break;
        }
        pos += 4;
        let track_len = match read_u32_be(midi_bytes, &mut pos) {
            Some(l) => l as usize,
            None => break,
        };

        let track_end = pos + track_len;
        let mut t_pos = pos;
        let mut current_tick = 0u64;
        let mut running_status = 0u8;
        let mut active_notes: HashMap<u16, u64> = HashMap::new();

        while t_pos < track_end && t_pos < midi_bytes.len() {
            let delta = match read_var_len(midi_bytes, &mut t_pos) {
                Some(d) => d,
                None => break,
            };
            current_tick += delta;
            if t_pos >= track_end || t_pos >= midi_bytes.len() {
                break;
            }

            let mut status = midi_bytes[t_pos];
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
                if t_pos >= midi_bytes.len() {
                    break;
                }
                let meta_type = midi_bytes[t_pos];
                t_pos += 1;
                let meta_len = match read_var_len(midi_bytes, &mut t_pos) {
                    Some(l) => l as usize,
                    None => break,
                };
                let meta_start = t_pos;
                t_pos += meta_len;

                if meta_type == 0x51 && meta_len == 3 && meta_start + 3 <= midi_bytes.len() {
                    let us = ((midi_bytes[meta_start] as u64 & 0xFF) << 16)
                        | ((midi_bytes[meta_start + 1] as u64 & 0xFF) << 8)
                        | (midi_bytes[meta_start + 2] as u64 & 0xFF);
                    tempo_changes.push(TempoChange {
                        tick: current_tick,
                        us_per_quarter: us,
                    });
                } else if meta_type == 0x05 && meta_start + meta_len <= midi_bytes.len() {
                    let text = String::from_utf8_lossy(&midi_bytes[meta_start..meta_start + meta_len]);
                    if !text.is_empty() {
                        lyric_ticks.push(current_tick);
                    }
                } else if meta_type == 0x01 && meta_start + meta_len <= midi_bytes.len() {
                    let text = String::from_utf8_lossy(&midi_bytes[meta_start..meta_start + meta_len]);
                    if is_likely_lyric(&text) && current_tick >= 100 {
                        lyric_ticks.push(current_tick);
                    }
                } else if meta_type == 0x2F {
                    break;
                }
                continue;
            }

            if (0xF0..=0xF7).contains(&status) {
                let len = match read_var_len(midi_bytes, &mut t_pos) {
                    Some(l) => l as usize,
                    None => break,
                };
                t_pos += len;
                continue;
            }

            let command = status & 0xF0;
            let channel = (status & 0x0F) as usize;

            let note_byte = if is_running_status {
                data1
            } else if t_pos < midi_bytes.len() {
                let n = midi_bytes[t_pos] as i32;
                t_pos += 1;
                n
            } else {
                -1
            };

            let velocity_byte = if command == 0xC0 || command == 0xD0 {
                0
            } else if t_pos < midi_bytes.len() {
                let v = midi_bytes[t_pos] as i32;
                t_pos += 1;
                v
            } else {
                0
            };

            if note_byte < 0 {
                continue;
            }

            let key = ((channel as u16) << 8) | (note_byte as u16 & 0x7F);

            match command {
                0x90 => {
                    if velocity_byte > 0 {
                        let prev = active_notes.insert(key, current_tick);
                        if let Some(prev_start) = prev {
                            if current_tick > prev_start {
                                raw_notes.push(RawNote {
                                    channel,
                                    note: note_byte,
                                    start_tick: prev_start,
                                    end_tick: current_tick,
                                });
                            }
                        }
                    } else if let Some(start_tick) = active_notes.remove(&key) {
                        if current_tick > start_tick {
                            raw_notes.push(RawNote {
                                channel,
                                note: note_byte,
                                start_tick,
                                end_tick: current_tick,
                            });
                        }
                    }
                }
                0x80 => {
                    if let Some(start_tick) = active_notes.remove(&key) {
                        if current_tick > start_tick {
                            raw_notes.push(RawNote {
                                channel,
                                note: note_byte,
                                start_tick,
                                end_tick: current_tick,
                            });
                        }
                    }
                }
                _ => {}
            }
        }

        for (key, start_tick) in active_notes {
            let channel = (key >> 8) as usize;
            let note = (key & 0x7F) as i32;
            if current_tick > start_tick {
                raw_notes.push(RawNote {
                    channel,
                    note,
                    start_tick,
                    end_tick: current_tick,
                });
            }
        }

        pos = track_end;
    }

    if raw_notes.is_empty() {
        return Vec::new();
    }

    tempo_changes.sort_by_key(|tc| tc.tick);

    let tolerance = ((time_division / 2) as u64).max(24);
    let mut channel_scores = [0i32; 16];
    for n in &raw_notes {
        if n.channel == 9 {
            continue;
        }
        if (36..=96).contains(&n.note) {
            let matches_lyric = lyric_ticks
                .iter()
                .any(|&t| (t as i64 - n.start_tick as i64).abs() as u64 <= tolerance);
            let weight = if matches_lyric { 15 } else { 1 };
            channel_scores[n.channel] += weight;
        }
    }

    let best_channel = (0..16)
        .filter(|&c| c != 9)
        .max_by_key(|&c| channel_scores[c])
        .unwrap_or(0);

    let mut filtered_raw: Vec<&RawNote> = raw_notes
        .iter()
        .filter(|n| n.channel == best_channel && (36..=96).contains(&n.note) && n.end_tick > n.start_tick)
        .collect();

    filtered_raw.sort_by_key(|n| n.start_tick);

    let mut out = Vec::with_capacity(filtered_raw.len());
    for n in filtered_raw {
        let start_ms = tick_to_ms(n.start_tick, time_division, &tempo_changes);
        let end_ms = tick_to_ms(n.end_tick, time_division, &tempo_changes);
        if end_ms > start_ms {
            out.push(RustMelodyNote {
                start_ms,
                end_ms,
                note_number: n.note,
                channel: n.channel as i32,
            });
        }
    }

    out
}

pub(crate) fn calculate_midi_volume_normalization_gain_internal(midi_bytes: &[u8]) -> f32 {
    if midi_bytes.len() < 14 || &midi_bytes[0..4] != b"MThd" {
        return 1.0f32;
    }

    let notes = extract_melody_notes_internal(midi_bytes);
    if notes.is_empty() {
        return 1.0f32;
    }

    let mut sum_vel = 0u64;
    for note in &notes {
        let pitch = note.note_number.clamp(0, 127);
        let vel = if (60..=84).contains(&pitch) { 95 } else { 80 };
        sum_vel += vel as u64;
    }

    let avg_vel = (sum_vel as f32) / (notes.len() as f32);
    let target_vel = 88.0f32;
    let gain = target_vel / avg_vel.max(1.0f32);
    gain.clamp(0.65f32, 1.35f32)
}

pub(crate) fn extract_lyric_data_internal(midi_bytes: &[u8]) -> Option<String> {
    if midi_bytes.len() < 14 || &midi_bytes[0..4] != b"MThd" {
        return None;
    }

    let mut pos = 4;
    let _hdr_len = read_u32_be(midi_bytes, &mut pos)?;
    let _format = read_u16_be(midi_bytes, &mut pos)?;
    let num_tracks = read_u16_be(midi_bytes, &mut pos)? as usize;
    let raw_division = read_u16_be(midi_bytes, &mut pos)?;

    let time_division = if (raw_division & 0x8000) == 0 {
        raw_division.max(1)
    } else {
        120
    };

    let mut out_str = String::with_capacity(4096);
    use std::fmt::Write;
    let _ = writeln!(out_str, "DIV:{}", time_division);
    let _ = writeln!(out_str, "TEMPO:0,500000");

    for _t in 0..num_tracks {
        if pos + 8 > midi_bytes.len() || &midi_bytes[pos..pos + 4] != b"MTrk" {
            break;
        }
        pos += 4;
        let track_len = match read_u32_be(midi_bytes, &mut pos) {
            Some(l) => l as usize,
            None => break,
        };

        let track_end = pos + track_len;
        let mut t_pos = pos;
        let mut current_tick = 0u64;
        let mut running_status = 0u8;

        while t_pos < track_end && t_pos < midi_bytes.len() {
            let delta = match read_var_len(midi_bytes, &mut t_pos) {
                Some(d) => d,
                None => break,
            };
            current_tick += delta;
            if t_pos >= track_end || t_pos >= midi_bytes.len() {
                break;
            }

            let mut status = midi_bytes[t_pos];
            t_pos += 1;

            let mut is_running_status = false;
            if (status & 0x80) == 0 {
                is_running_status = true;
                status = running_status;
            } else if status < 0xF0 {
                running_status = status;
            } else if (0xF0..=0xF7).contains(&status) {
                running_status = 0;
            }

            if status == 0xFF {
                if t_pos >= midi_bytes.len() {
                    break;
                }
                let meta_type = midi_bytes[t_pos];
                t_pos += 1;
                let meta_len = match read_var_len(midi_bytes, &mut t_pos) {
                    Some(l) => l as usize,
                    None => break,
                };
                let meta_start = t_pos;
                t_pos += meta_len;

                if meta_type == 0x51 && meta_len == 3 && meta_start + 3 <= midi_bytes.len() {
                    let us = ((midi_bytes[meta_start] as u64 & 0xFF) << 16)
                        | ((midi_bytes[meta_start + 1] as u64 & 0xFF) << 8)
                        | (midi_bytes[meta_start + 2] as u64 & 0xFF);
                    let _ = writeln!(out_str, "TEMPO:{},{}", current_tick, us);
                } else if meta_type == 0x05 && meta_start + meta_len <= midi_bytes.len() {
                    let text =
                        String::from_utf8_lossy(&midi_bytes[meta_start..meta_start + meta_len]);
                    if !text.is_empty() {
                        let _ = writeln!(out_str, "TOKEN:{}\t{}", current_tick, text);
                    }
                } else if meta_type == 0x01 && meta_start + meta_len <= midi_bytes.len() {
                    let text =
                        String::from_utf8_lossy(&midi_bytes[meta_start..meta_start + meta_len]);
                    if is_likely_lyric(&text) {
                        let _ = writeln!(out_str, "TOKEN:{}\t{}", current_tick, text);
                    }
                } else if meta_type == 0x2F {
                    break;
                }
            } else if (0xF0..=0xF7).contains(&status) {
                let len = match read_var_len(midi_bytes, &mut t_pos) {
                    Some(l) => l as usize,
                    None => break,
                };
                t_pos += len;
            } else if (status & 0x80) != 0 {
                let command = status & 0xF0;
                match command {
                    0xC0 | 0xD0 => {
                        if !is_running_status {
                            t_pos += 1;
                        }
                    }
                    0x80 | 0x90 | 0xA0 | 0xB0 | 0xE0 => {
                        if is_running_status {
                            t_pos += 1;
                        } else {
                            t_pos += 2;
                        }
                    }
                    _ => {}
                }
            }
        }
        pos = track_end;
    }

    Some(out_str)
}
