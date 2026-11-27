use std::cell::RefCell;

thread_local! {
    /// Thread-local scratch buffers for YIN pitch detection to avoid per-frame heap allocations.
    static SCRATCH_AUDIO: RefCell<Vec<f32>> = RefCell::new(Vec::with_capacity(2048));
    static SCRATCH_YIN: RefCell<Vec<f32>> = RefCell::new(Vec::with_capacity(1024));
}

/// Real-time native Rust YIN Pitch Detector Algorithm.
/// Analyzes input PCM 16-bit audio frames and returns Option<[frequency_hz, midi_note, clarity, rms_energy, cents_off]>.
/// Uses thread-local scratch buffers to achieve 0 heap allocations per audio frame.
pub(crate) fn detect_pitch_internal(
    pcm: &[i16],
    length: usize,
    sample_rate: u32,
    threshold: f32,
    min_rms_threshold: f32,
) -> Option<[f32; 5]> {
    if length < 256 || pcm.len() < length {
        return None;
    }

    let half_len = length / 2;

    SCRATCH_AUDIO.with(|audio_cell| {
        SCRATCH_YIN.with(|yin_cell| {
            let mut audio = audio_cell.borrow_mut();
            let mut yin_buffer = yin_cell.borrow_mut();

            audio.clear();
            let cap = audio.capacity();
            if cap < length {
                audio.reserve(length - cap);
            }

            // Step 1: Normalize PCM 16-bit shorts to floats [-1.0, 1.0] and compute RMS energy
            let mut sum_square = 0.0f64;
            for &sample in &pcm[..length] {
                let s = sample as f32 / 32768.0f32;
                audio.push(s);
                sum_square += (s * s) as f64;
            }

            let rms = (sum_square / length as f64).sqrt() as f32;
            if rms < min_rms_threshold {
                return None;
            }

            yin_buffer.clear();
            yin_buffer.resize(half_len, 0.0f32);

            // Step 2: Difference function
            for tau in 1..half_len {
                let mut diff = 0.0f32;
                for i in 0..half_len {
                    let delta = audio[i] - audio[i + tau];
                    diff += delta * delta;
                }
                yin_buffer[tau] = diff;
            }

            // Step 3: Cumulative mean normalized difference function (CMNDF)
            yin_buffer[0] = 1.0f32;
            let mut running_sum = 0.0f32;
            for (tau, item) in yin_buffer.iter_mut().enumerate().take(half_len).skip(1) {
                running_sum += *item;
                *item = if running_sum > 0.0f32 {
                    (*item * tau as f32) / running_sum
                } else {
                    1.0f32
                };
            }

            // Step 4: Constrain tau search to human vocal range [45 Hz .. 1200 Hz]
            let min_tau = (sample_rate / 1200).max(3) as usize;
            let max_tau = (half_len - 1).min((sample_rate / 45) as usize);
            if min_tau >= max_tau {
                return None;
            }

            let mut tau_estimate: i32 = -1;
            for tau in min_tau..max_tau {
                if yin_buffer[tau] < threshold {
                    let mut local_min = tau;
                    while local_min + 1 < max_tau
                        && yin_buffer[local_min + 1] < yin_buffer[local_min]
                    {
                        local_min += 1;
                    }
                    tau_estimate = local_min as i32;
                    break;
                }
            }

            if tau_estimate == -1 {
                let mut min_val = 1.0f32;
                let mut min_tau_est: i32 = -1;
                for (tau, &val) in yin_buffer.iter().enumerate().take(max_tau).skip(min_tau) {
                    if val < min_val {
                        min_val = val;
                        min_tau_est = tau as i32;
                    }
                }
                if min_tau_est != -1 && min_val < 0.65f32 {
                    tau_estimate = min_tau_est;
                } else {
                    return None;
                }
            }

            // Step 5: Parabolic interpolation for sub-sample accuracy
            let tau_idx = tau_estimate as usize;
            let better_tau: f32 = if tau_idx < 1 || tau_idx >= half_len - 1 {
                tau_estimate as f32
            } else {
                let s0 = yin_buffer[tau_idx - 1];
                let s1 = yin_buffer[tau_idx];
                let s2 = yin_buffer[tau_idx + 1];
                let denom = 2.0f32 * (2.0f32 * s1 - s2 - s0);
                if denom.abs() > 1e-6 {
                    tau_estimate as f32 + (s2 - s0) / denom
                } else {
                    tau_estimate as f32
                }
            };

            let freq = sample_rate as f32 / better_tau;
            if freq < 45.0f32 || freq > 1400.0f32 {
                return None;
            }

            let midi_float = if freq <= 0.0f32 {
                0.0f32
            } else {
                69.0f32 + 12.0f32 * ((freq / 440.0f32) as f64).ln() as f32 / std::f32::consts::LN_2
            };

            let rounded_midi = (midi_float.round() as i32).clamp(0, 127);
            let cents = (midi_float - rounded_midi as f32) * 100.0f32;
            let clarity = (1.0f32 - yin_buffer[tau_idx]).clamp(0.0f32, 1.0f32);

            Some([freq, midi_float, clarity, rms, cents])
        })
    })
}
