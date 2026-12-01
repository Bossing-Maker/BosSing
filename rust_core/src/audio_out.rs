use cpal::traits::{DeviceTrait, HostTrait, StreamTrait};
use cpal::{Sample, SampleFormat};
use ringbuf::{Consumer, HeapRb};
use std::sync::atomic::{AtomicBool, AtomicU32, Ordering};
use std::sync::{Arc, Mutex};
use std::thread;
use std::time::Duration;
use crate::synth;

static IS_RUNNING: AtomicBool = AtomicBool::new(false);
static MASTER_VOLUME: AtomicU32 = AtomicU32::new(1.0f32.to_bits());
static NEEDS_RECOVERY: AtomicBool = AtomicBool::new(false);
static HOST_THREAD: Mutex<Option<thread::JoinHandle<()>>> = Mutex::new(None);
static SELECTED_OUTPUT_DEVICE: Mutex<String> = Mutex::new(String::new());
static ACTIVE_DEVICE_NAME: Mutex<String> = Mutex::new(String::new());

pub fn is_audio_stream_running() -> bool {
    IS_RUNNING.load(Ordering::SeqCst)
}

pub fn set_master_volume(volume: f32) -> bool {
    let clamped = volume.clamp(0.0, 1.5);
    // Keep CPAL output callback gain at 1.0 and route Master Music Gain through DSP
    MASTER_VOLUME.store(1.0f32.to_bits(), Ordering::Relaxed);
    crate::dsp::set_master_music_volume(clamped)
}

pub fn list_output_devices() -> Vec<String> {
    let host = cpal::default_host();
    let mut names = Vec::new();
    if let Ok(devices) = host.output_devices() {
        for dev in devices {
            if let Ok(name) = dev.name() {
                let trimmed = name.trim().to_string();
                if !trimmed.is_empty() && !names.iter().any(|existing| existing == &trimmed) {
                    names.push(trimmed);
                }
            }
        }
    }
    names
}

pub fn get_active_output_device_name() -> String {
    if let Ok(lock) = ACTIVE_DEVICE_NAME.lock() {
        if !lock.is_empty() {
            return lock.clone();
        }
    }
    cpal::default_host()
        .default_output_device()
        .and_then(|d| d.name().ok())
        .unwrap_or_default()
}

pub fn get_selected_output_device_name() -> String {
    SELECTED_OUTPUT_DEVICE
        .lock()
        .map(|g| g.clone())
        .unwrap_or_default()
}

pub fn set_output_device_name(name: &str) -> bool {
    let cleaned = name.trim().to_string();
    if let Ok(mut lock) = SELECTED_OUTPUT_DEVICE.lock() {
        *lock = cleaned;
    } else {
        return false;
    }
    if is_audio_stream_running() {
        restart_audio_stream()
    } else {
        true
    }
}

pub fn restart_audio_stream() -> bool {
    stop_audio_stream();
    thread::sleep(Duration::from_millis(50));
    start_audio_stream()
}

fn device_matches(actual: &str, target: &str) -> bool {
    let a = actual.trim().to_lowercase();
    let t = target.trim().to_lowercase();
    !t.is_empty() && (a == t || a.contains(&t) || t.contains(&a))
}

fn resolve_target_device(host: &cpal::Host, selected_name: &str) -> Option<(cpal::Device, bool)> {
    let trimmed = selected_name.trim();
    if !trimmed.is_empty() {
        if let Ok(devices) = host.output_devices() {
            let mut partial: Option<cpal::Device> = None;
            for dev in devices {
                if let Ok(name) = dev.name() {
                    if name.trim().eq_ignore_ascii_case(trimmed) {
                        return Some((dev, false));
                    }
                    if partial.is_none() && device_matches(&name, trimmed) {
                        partial = Some(dev);
                    }
                }
            }
            if let Some(dev) = partial {
                return Some((dev, false));
            }
        }
        // Preferred device is currently disconnected; fall back to system default
        return host.default_output_device().map(|d| (d, true));
    }
    host.default_output_device().map(|d| (d, false))
}

fn check_device_route_changed(
    selected_name: &str,
    active_name: &str,
    using_fallback: bool,
) -> bool {
    let host = cpal::default_host();
    let trimmed = selected_name.trim();
    if trimmed.is_empty() {
        if let Some(def_dev) = host.default_output_device() {
            if let Ok(def_name) = def_dev.name() {
                if !active_name.is_empty() && def_name.trim() != active_name.trim() {
                    return true;
                }
            }
        }
        return false;
    }

    if using_fallback {
        // Check if preferred device (e.g., Bluetooth speaker) has reconnected
        if let Ok(devices) = host.output_devices() {
            for dev in devices {
                if let Ok(name) = dev.name() {
                    if device_matches(&name, trimmed) {
                        return true;
                    }
                }
            }
        }
        if let Some(def_dev) = host.default_output_device() {
            if let Ok(def_name) = def_dev.name() {
                if !active_name.is_empty() && def_name.trim() != active_name.trim() {
                    return true;
                }
            }
        }
    }
    false
}

fn run_stream<T: Sample + cpal::SizedSample + cpal::FromSample<f32>>(
    device: &cpal::Device,
    config: &cpal::StreamConfig,
    active_device_name: &str,
    selected_device_name: &str,
    using_fallback: bool,
    mut consumer: Consumer<f32, Arc<HeapRb<f32>>>,
    is_running_render: Arc<AtomicBool>,
) -> Result<(), Box<dyn std::error::Error>> {
    let channels = (config.channels as usize).max(1);
    let err_fn = |err| {
        eprintln!("⚠️ WASAPI Audio Stream Error: {}", err);
        NEEDS_RECOVERY.store(true, Ordering::SeqCst);
    };

    let stream = device.build_output_stream(
        config,
        move |data: &mut [T], _: &cpal::OutputCallbackInfo| {
            let vol = f32::from_bits(MASTER_VOLUME.load(Ordering::Relaxed));
            if channels == 1 {
                for sample in data.iter_mut() {
                    let l = consumer.pop().unwrap_or(0.0) * vol;
                    let r = consumer.pop().unwrap_or(0.0) * vol;
                    let mono = (0.5 * (l + r)).clamp(-1.0, 1.0);
                    *sample = mono.to_sample::<T>();
                }
            } else {
                for frame in data.chunks_mut(channels) {
                    let l = (consumer.pop().unwrap_or(0.0) * vol).clamp(-1.0, 1.0);
                    let r = (consumer.pop().unwrap_or(0.0) * vol).clamp(-1.0, 1.0);
                    frame[0] = l.to_sample::<T>();
                    frame[1] = r.to_sample::<T>();
                    let zero = 0.0f32.to_sample::<T>();
                    for extra in frame.iter_mut().skip(2) {
                        *extra = zero;
                    }
                }
            }
        },
        err_fn,
        None,
    )?;

    stream.play()?;

    let mut poll_ticks: u32 = 0;
    while IS_RUNNING.load(Ordering::SeqCst) && !NEEDS_RECOVERY.load(Ordering::SeqCst) {
        thread::sleep(Duration::from_millis(20));
        poll_ticks = poll_ticks.wrapping_add(1);
        // Poll every ~400ms so Bluetooth connect/disconnect automatically re-routes the WASAPI stream
        if poll_ticks % 20 == 0
            && check_device_route_changed(selected_device_name, active_device_name, using_fallback)
        {
            eprintln!("🔄 Audio output device route changed. Re-binding WASAPI stream...");
            NEEDS_RECOVERY.store(true, Ordering::SeqCst);
            break;
        }
    }

    let _ = stream.pause();
    is_running_render.store(false, Ordering::SeqCst);
    Ok(())
}

fn sleep_interruptible_ms(total_ms: u64) {
    let steps = (total_ms / 20).max(1);
    for _ in 0..steps {
        if !IS_RUNNING.load(Ordering::SeqCst) {
            break;
        }
        thread::sleep(Duration::from_millis(20));
    }
}

pub fn start_audio_stream() -> bool {
    if is_audio_stream_running() {
        return true;
    }

    IS_RUNNING.store(true, Ordering::SeqCst);
    NEEDS_RECOVERY.store(false, Ordering::SeqCst);

    let handle = thread::spawn(move || {
        while IS_RUNNING.load(Ordering::SeqCst) {
            NEEDS_RECOVERY.store(false, Ordering::SeqCst);

            let host = cpal::default_host();
            let selected_name = get_selected_output_device_name();
            let (device, using_fallback) = match resolve_target_device(&host, &selected_name) {
                Some(pair) => pair,
                None => {
                    if let Ok(mut lock) = ACTIVE_DEVICE_NAME.lock() {
                        lock.clear();
                    }
                    eprintln!("⚠️ No audio output device available.");
                    sleep_interruptible_ms(300);
                    continue;
                }
            };

            let active_name = device.name().unwrap_or_default();
            if let Ok(mut lock) = ACTIVE_DEVICE_NAME.lock() {
                *lock = active_name.clone();
            }

            let config = match device.default_output_config() {
                Ok(cfg) => cfg,
                Err(e) => {
                    eprintln!("⚠️ Failed to get output audio config for '{}': {}", active_name, e);
                    sleep_interruptible_ms(300);
                    continue;
                }
            };

            let raw_sample_rate = config.sample_rate().0 as i32;
            let synth_sample_rate = raw_sample_rate.clamp(16000, 192000);
            let sample_format = config.sample_format();
            let stream_config: cpal::StreamConfig = config.into();

            // Preserve any loaded SoundFont while ensuring matching sample rate
            synth::ensure_global_synth_sample_rate(synth_sample_rate);

            // Keep ring buffer tight (~46 ms @ 44.1 kHz stereo) so visual lyric sync tracks speaker output closely
            let rb = HeapRb::<f32>::new(4096);
            let (mut producer, consumer) = rb.split();

            let is_running_render = Arc::new(AtomicBool::new(true));
            let is_running_render_clone = Arc::clone(&is_running_render);

            // Producer / render thread (always produces stereo L/R interleaved pairs)
            let render_handle = thread::spawn(move || {
                let mut temp_buf = vec![0.0f32; 512];
                while is_running_render_clone.load(Ordering::SeqCst) && IS_RUNNING.load(Ordering::SeqCst) {
                    let space = producer.free_len();
                    if space >= 512 {
                        crate::sequencer::advance_and_dispatch_global(256, synth_sample_rate);
                        let rendered = synth::render_global_pcm_interleaved(&mut temp_buf);
                        if rendered > 0 {
                            let total_samples = rendered * 2;
                            for &s in &temp_buf[..total_samples] {
                                let _ = producer.push(s);
                            }
                        } else {
                            for _ in 0..512 {
                                let _ = producer.push(0.0);
                            }
                        }
                    } else {
                        thread::sleep(Duration::from_millis(1));
                    }
                }
            });

            let res = match sample_format {
                SampleFormat::F32 => run_stream::<f32>(
                    &device,
                    &stream_config,
                    &active_name,
                    &selected_name,
                    using_fallback,
                    consumer,
                    is_running_render.clone(),
                ),
                SampleFormat::I16 => run_stream::<i16>(
                    &device,
                    &stream_config,
                    &active_name,
                    &selected_name,
                    using_fallback,
                    consumer,
                    is_running_render.clone(),
                ),
                SampleFormat::U16 => run_stream::<u16>(
                    &device,
                    &stream_config,
                    &active_name,
                    &selected_name,
                    using_fallback,
                    consumer,
                    is_running_render.clone(),
                ),
                SampleFormat::I32 => run_stream::<i32>(
                    &device,
                    &stream_config,
                    &active_name,
                    &selected_name,
                    using_fallback,
                    consumer,
                    is_running_render.clone(),
                ),
                SampleFormat::U32 => run_stream::<u32>(
                    &device,
                    &stream_config,
                    &active_name,
                    &selected_name,
                    using_fallback,
                    consumer,
                    is_running_render.clone(),
                ),
                SampleFormat::I8 => run_stream::<i8>(
                    &device,
                    &stream_config,
                    &active_name,
                    &selected_name,
                    using_fallback,
                    consumer,
                    is_running_render.clone(),
                ),
                SampleFormat::U8 => run_stream::<u8>(
                    &device,
                    &stream_config,
                    &active_name,
                    &selected_name,
                    using_fallback,
                    consumer,
                    is_running_render.clone(),
                ),
                SampleFormat::F64 => run_stream::<f64>(
                    &device,
                    &stream_config,
                    &active_name,
                    &selected_name,
                    using_fallback,
                    consumer,
                    is_running_render.clone(),
                ),
                other => Err(format!("Unsupported sample format: {:?}", other).into()),
            };

            if let Err(e) = res {
                eprintln!("⚠️ Audio stream run error on '{}': {}", active_name, e);
                NEEDS_RECOVERY.store(true, Ordering::SeqCst);
            }

            is_running_render.store(false, Ordering::SeqCst);
            let _ = render_handle.join();

            if !IS_RUNNING.load(Ordering::SeqCst) {
                break;
            }

            if NEEDS_RECOVERY.load(Ordering::SeqCst) {
                eprintln!("🔄 WASAPI device change / recovery triggered. Re-acquiring audio output device...");
                sleep_interruptible_ms(220);
            } else {
                break;
            }
        }

        IS_RUNNING.store(false, Ordering::SeqCst);
        if let Ok(mut lock) = ACTIVE_DEVICE_NAME.lock() {
            lock.clear();
        }
    });

    if let Ok(mut lock) = HOST_THREAD.lock() {
        *lock = Some(handle);
    }

    true
}

pub fn stop_audio_stream() -> bool {
    IS_RUNNING.store(false, Ordering::SeqCst);
    NEEDS_RECOVERY.store(false, Ordering::SeqCst);
    if let Ok(mut lock) = HOST_THREAD.lock() {
        if let Some(handle) = lock.take() {
            let _ = handle.join();
        }
    }
    if let Ok(mut lock) = ACTIVE_DEVICE_NAME.lock() {
        lock.clear();
    }
    true
}
