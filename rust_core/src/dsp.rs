use std::f32::consts::PI;
use std::sync::Mutex;

const COMB_TUNINGS_L: [usize; 4] = [1116, 1188, 1277, 1356];
const COMB_TUNINGS_R: [usize; 4] = [1139, 1211, 1300, 1379];
const ALLPASS_TUNINGS_L: [usize; 2] = [556, 441];
const ALLPASS_TUNINGS_R: [usize; 2] = [579, 464];

struct CombFilter {
    buffer: Vec<f32>,
    idx: usize,
    filter_store: f32,
}

impl CombFilter {
    fn new(size: usize) -> Self {
        Self {
            buffer: vec![0.0; size.max(1)],
            idx: 0,
            filter_store: 0.0,
        }
    }

    #[inline]
    fn process(&mut self, input: f32, feedback: f32, damp: f32) -> f32 {
        let output = self.buffer[self.idx];
        self.filter_store = output * (1.0 - damp) + self.filter_store * damp;
        self.buffer[self.idx] = input + self.filter_store * feedback;
        self.idx += 1;
        if self.idx >= self.buffer.len() {
            self.idx = 0;
        }
        output
    }

    fn clear(&mut self) {
        self.buffer.fill(0.0);
        self.filter_store = 0.0;
        self.idx = 0;
    }
}

struct AllpassFilter {
    buffer: Vec<f32>,
    idx: usize,
}

impl AllpassFilter {
    fn new(size: usize) -> Self {
        Self {
            buffer: vec![0.0; size.max(1)],
            idx: 0,
        }
    }

    #[inline]
    fn process(&mut self, input: f32) -> f32 {
        let buf_out = self.buffer[self.idx];
        let output = -input + buf_out;
        self.buffer[self.idx] = input + buf_out * 0.5;
        self.idx += 1;
        if self.idx >= self.buffer.len() {
            self.idx = 0;
        }
        output
    }

    fn clear(&mut self) {
        self.buffer.fill(0.0);
        self.idx = 0;
    }
}

struct StereoReverb {
    combs_l: Vec<CombFilter>,
    combs_r: Vec<CombFilter>,
    allpasses_l: Vec<AllpassFilter>,
    allpasses_r: Vec<AllpassFilter>,
    sample_rate: i32,
}

impl StereoReverb {
    fn new(sample_rate: i32) -> Self {
        let sr = sample_rate.max(22050);
        let scale = sr as f32 / 44100.0;
        let scale_len = |base: usize| ((base as f32) * scale).round().max(16.0) as usize;

        Self {
            combs_l: COMB_TUNINGS_L.iter().map(|&n| CombFilter::new(scale_len(n))).collect(),
            combs_r: COMB_TUNINGS_R.iter().map(|&n| CombFilter::new(scale_len(n))).collect(),
            allpasses_l: ALLPASS_TUNINGS_L.iter().map(|&n| AllpassFilter::new(scale_len(n))).collect(),
            allpasses_r: ALLPASS_TUNINGS_R.iter().map(|&n| AllpassFilter::new(scale_len(n))).collect(),
            sample_rate: sr,
        }
    }

    #[inline]
    fn process_sample(&mut self, in_l: f32, in_r: f32) -> (f32, f32) {
        let mono_in = (in_l + in_r) * 0.015;
        let feedback = 0.80;
        let damp = 0.28;

        let mut out_l = 0.0;
        for c in &mut self.combs_l {
            out_l += c.process(mono_in, feedback, damp);
        }
        for ap in &mut self.allpasses_l {
            out_l = ap.process(out_l);
        }

        let mut out_r = 0.0;
        for c in &mut self.combs_r {
            out_r += c.process(mono_in, feedback, damp);
        }
        for ap in &mut self.allpasses_r {
            out_r = ap.process(out_r);
        }

        (out_l, out_r)
    }

    fn clear(&mut self) {
        for c in &mut self.combs_l { c.clear(); }
        for c in &mut self.combs_r { c.clear(); }
        for ap in &mut self.allpasses_l { ap.clear(); }
        for ap in &mut self.allpasses_r { ap.clear(); }
    }
}

struct LowShelfBiquad {
    b0: f32,
    b1: f32,
    b2: f32,
    a1: f32,
    a2: f32,
    z1_l: f32,
    z2_l: f32,
    z1_r: f32,
    z2_r: f32,
}

impl LowShelfBiquad {
    fn new(sample_rate: i32, gain_db: f32) -> Self {
        let mut s = Self {
            b0: 1.0,
            b1: 0.0,
            b2: 0.0,
            a1: 0.0,
            a2: 0.0,
            z1_l: 0.0,
            z2_l: 0.0,
            z1_r: 0.0,
            z2_r: 0.0,
        };
        s.update_coefficients(sample_rate, gain_db);
        s
    }

    fn update_coefficients(&mut self, sample_rate: i32, gain_db: f32) {
        let sr = sample_rate.max(22050) as f32;
        let db = gain_db.clamp(0.0, 12.0);
        if db <= 0.01 {
            self.b0 = 1.0;
            self.b1 = 0.0;
            self.b2 = 0.0;
            self.a1 = 0.0;
            self.a2 = 0.0;
            return;
        }

        let f0 = 100.0f32;
        let slope = 0.8f32;
        let a = 10.0f32.powf(db / 40.0);
        let w0 = 2.0 * PI * f0 / sr;
        let cos_w0 = w0.cos();
        let sin_w0 = w0.sin();
        let alpha = (sin_w0 / 2.0) * ((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0).sqrt();
        let two_sqrt_a_alpha = 2.0 * a.sqrt() * alpha;

        let b0 = a * ((a + 1.0) - (a - 1.0) * cos_w0 + two_sqrt_a_alpha);
        let b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cos_w0);
        let b2 = a * ((a + 1.0) - (a - 1.0) * cos_w0 - two_sqrt_a_alpha);
        let a0 = (a + 1.0) + (a - 1.0) * cos_w0 + two_sqrt_a_alpha;
        let a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cos_w0);
        let a2 = (a + 1.0) + (a - 1.0) * cos_w0 - two_sqrt_a_alpha;

        self.b0 = b0 / a0;
        self.b1 = b1 / a0;
        self.b2 = b2 / a0;
        self.a1 = a1 / a0;
        self.a2 = a2 / a0;
    }

    #[inline]
    fn process_stereo(&mut self, in_l: f32, in_r: f32) -> (f32, f32) {
        let out_l = self.b0 * in_l + self.z1_l;
        self.z1_l = self.b1 * in_l - self.a1 * out_l + self.z2_l;
        self.z2_l = self.b2 * in_l - self.a2 * out_l;

        let out_r = self.b0 * in_r + self.z1_r;
        self.z1_r = self.b1 * in_r - self.a1 * out_r + self.z2_r;
        self.z2_r = self.b2 * in_r - self.a2 * out_r;

        (out_l, out_r)
    }

    fn clear_state(&mut self) {
        self.z1_l = 0.0;
        self.z2_l = 0.0;
        self.z1_r = 0.0;
        self.z2_r = 0.0;
    }
}

#[inline]
fn soft_limit(x: f32) -> f32 {
    if !x.is_finite() {
        return 0.0;
    }
    let ax = x.abs();
    if ax <= 0.85 {
        x
    } else {
        let excess = ax - 0.85;
        let compressed = 0.85 + (0.15 * (excess / (0.15 + excess)));
        x.signum() * compressed.min(0.999)
    }
}

pub struct RustAudioDsp {
    sample_rate: i32,
    master_music_gain: f32,
    guide_melody_gain: f32,
    reverb_amount: f32,
    bass_boost_db: f32,
    vocal_ducking_enabled: bool,
    mic_rms: f32,
    mic_rms_threshold: f32,
    duck_hangover_remaining: usize,
    duck_music_gain: f32,
    duck_melody_gain: f32,
    reverb: StereoReverb,
    bass_eq: LowShelfBiquad,
}

impl RustAudioDsp {
    pub fn new(sample_rate: i32) -> Self {
        let sr = sample_rate.max(22050);
        Self {
            sample_rate: sr,
            master_music_gain: 1.0,
            guide_melody_gain: 1.0,
            reverb_amount: 0.35,
            bass_boost_db: 0.0,
            vocal_ducking_enabled: true,
            mic_rms: 0.0,
            mic_rms_threshold: 0.018,
            duck_hangover_remaining: 0,
            duck_music_gain: 1.0,
            duck_melody_gain: 1.0,
            reverb: StereoReverb::new(sr),
            bass_eq: LowShelfBiquad::new(sr, 0.0),
        }
    }

    pub fn set_sample_rate(&mut self, sample_rate: i32) {
        let sr = sample_rate.max(22050);
        if self.sample_rate != sr {
            self.sample_rate = sr;
            self.reverb = StereoReverb::new(sr);
            self.bass_eq.update_coefficients(sr, self.bass_boost_db);
            self.bass_eq.clear_state();
        }
    }

    pub fn set_master_music_gain(&mut self, gain: f32) {
        self.master_music_gain = if gain.is_finite() { gain.clamp(0.0, 1.5) } else { 1.0 };
    }

    pub fn set_guide_melody_gain(&mut self, gain: f32) {
        self.guide_melody_gain = if gain.is_finite() { gain.clamp(0.0, 1.0) } else { 1.0 };
    }

    pub fn set_reverb_amount(&mut self, amount: f32) {
        let clamped = if amount.is_finite() { amount.clamp(0.0, 1.0) } else { 0.0 };
        if clamped <= 0.001 && self.reverb_amount > 0.001 {
            self.reverb.clear();
        }
        self.reverb_amount = clamped;
    }

    pub fn set_bass_boost_db(&mut self, db: f32) {
        let clamped = if db.is_finite() { db.clamp(0.0, 12.0) } else { 0.0 };
        if (clamped - self.bass_boost_db).abs() > 0.001 {
            self.bass_boost_db = clamped;
            self.bass_eq.update_coefficients(self.sample_rate, clamped);
            if clamped <= 0.01 {
                self.bass_eq.clear_state();
            }
        }
    }

    pub fn set_vocal_ducking_enabled(&mut self, enabled: bool) {
        self.vocal_ducking_enabled = enabled;
        if !enabled {
            self.mic_rms = 0.0;
            self.duck_hangover_remaining = 0;
            self.duck_music_gain = 1.0;
            self.duck_melody_gain = 1.0;
        }
    }

    pub fn update_mic_activity_level(&mut self, rms: f32) {
        let clamped = if rms.is_finite() { rms.clamp(0.0, 1.0) } else { 0.0 };
        self.mic_rms = clamped;
        if self.vocal_ducking_enabled && clamped >= self.mic_rms_threshold {
            // ~350ms hangover before releasing ducking
            self.duck_hangover_remaining = (self.sample_rate as f32 * 0.35) as usize;
        }
    }

    pub fn step_ducking_frames(&mut self, frames: usize) {
        if !self.vocal_ducking_enabled || frames == 0 {
            self.duck_music_gain = 1.0;
            self.duck_melody_gain = 1.0;
            return;
        }

        let is_active = if self.mic_rms >= self.mic_rms_threshold {
            true
        } else if self.duck_hangover_remaining > 0 {
            self.duck_hangover_remaining = self.duck_hangover_remaining.saturating_sub(frames);
            true
        } else {
            false
        };

        let target_music = if is_active { 0.68 } else { 1.0 };   // ~ -3.3 dB
        let target_melody = if is_active { 0.35 } else { 1.0 };  // ~ -9.1 dB

        // Smooth attack (~25 ms) & release (~280 ms)
        let sr = self.sample_rate as f32;
        let coeff = if is_active {
            1.0 - (-(frames as f32) / (0.025 * sr)).exp()
        } else {
            1.0 - (-(frames as f32) / (0.280 * sr)).exp()
        };

        self.duck_music_gain += (target_music - self.duck_music_gain) * coeff;
        self.duck_melody_gain += (target_melody - self.duck_melody_gain) * coeff;
    }

    pub fn process_stereo(&mut self, left: &mut [f32], right: &mut [f32], sample_rate: i32) {
        self.set_sample_rate(sample_rate);
        let n = left.len().min(right.len());
        if n == 0 {
            return;
        }

        self.step_ducking_frames(n);

        let total_music_gain = self.master_music_gain * self.duck_music_gain;
        let apply_reverb = self.reverb_amount > 0.001;
        let wet_gain = self.reverb_amount * 0.45;
        let apply_bass = self.bass_boost_db > 0.01;

        for i in 0..n {
            let mut l = left[i] * total_music_gain;
            let mut r = right[i] * total_music_gain;

            if apply_reverb {
                let (rl, rr) = self.reverb.process_sample(l, r);
                l += rl * wet_gain;
                r += rr * wet_gain;
            }

            if apply_bass {
                let (bl, br) = self.bass_eq.process_stereo(l, r);
                l = bl;
                r = br;
            }

            left[i] = soft_limit(l);
            right[i] = soft_limit(r);
        }
    }
}

static GLOBAL_DSP: Mutex<Option<RustAudioDsp>> = Mutex::new(None);

fn with_global_dsp<F, R>(f: F) -> R
where
    F: FnOnce(&mut RustAudioDsp) -> R,
{
    let mut lock = GLOBAL_DSP.lock().unwrap_or_else(|p| p.into_inner());
    if lock.is_none() {
        *lock = Some(RustAudioDsp::new(44100));
    }
    f(lock.as_mut().unwrap())
}

pub fn set_master_music_volume(gain: f32) -> bool {
    with_global_dsp(|dsp| dsp.set_master_music_gain(gain));
    true
}

pub fn get_master_music_volume() -> f32 {
    with_global_dsp(|dsp| dsp.master_music_gain)
}

pub fn set_guide_melody_volume(gain: f32) -> bool {
    with_global_dsp(|dsp| dsp.set_guide_melody_gain(gain));
    true
}

pub fn get_guide_melody_volume() -> f32 {
    with_global_dsp(|dsp| dsp.guide_melody_gain)
}

pub fn set_music_reverb(amount: f32) -> bool {
    with_global_dsp(|dsp| dsp.set_reverb_amount(amount));
    true
}

pub fn get_music_reverb() -> f32 {
    with_global_dsp(|dsp| dsp.reverb_amount)
}

pub fn set_bass_boost_db(db: f32) -> bool {
    with_global_dsp(|dsp| dsp.set_bass_boost_db(db));
    true
}

pub fn get_bass_boost_db() -> f32 {
    with_global_dsp(|dsp| dsp.bass_boost_db)
}

pub fn set_vocal_ducking_enabled(enabled: bool) -> bool {
    with_global_dsp(|dsp| dsp.set_vocal_ducking_enabled(enabled));
    true
}

pub fn is_vocal_ducking_enabled() -> bool {
    with_global_dsp(|dsp| dsp.vocal_ducking_enabled)
}

pub fn update_mic_activity_level(rms: f32) -> bool {
    with_global_dsp(|dsp| dsp.update_mic_activity_level(rms));
    true
}

pub fn step_ducking_only(frames: usize) {
    with_global_dsp(|dsp| dsp.step_ducking_frames(frames));
}

pub fn get_current_duck_music_gain() -> f32 {
    with_global_dsp(|dsp| dsp.duck_music_gain)
}

pub fn get_current_duck_melody_gain() -> f32 {
    with_global_dsp(|dsp| dsp.duck_melody_gain)
}

pub fn process_global_dsp_stereo(left: &mut [f32], right: &mut [f32], sample_rate: i32) {
    with_global_dsp(|dsp| dsp.process_stereo(left, right, sample_rate));
}
