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

pub fn is_audio_stream_running() -> bool {
    IS_RUNNING.load(Ordering::SeqCst)
}

pub fn set_master_volume(volume: f32) -> bool {
    let clamped = volume.clamp(0.0, 1.5);
    // Keep CPAL output callback gain at 1.0 and route Master Music Gain through DSP
    MASTER_VOLUME.store(1.0f32.to_bits(), Ordering::Relaxed);
    crate::dsp::set_master_music_volume(clamped)
}

pub fn restart_audio_stream() -> bool {
    stop_audio_stream();
    thread::sleep(Duration::from_millis(50));
    start_audio_stream()
}

fn run_stream<T: Sample + cpal::SizedSample + cpal::FromSample<f32>>(
    device: &cpal::Device,
    config: &cpal::StreamConfig,
    mut consumer: Consumer<f32, Arc<HeapRb<f32>>>,
    is_running_render: Arc<AtomicBool>,
) -> Result<(), Box<dyn std::error::Error>> {
    let err_fn = |err| {
        eprintln!("⚠️ WASAPI Audio Stream Error: {}", err);
        NEEDS_RECOVERY.store(true, Ordering::SeqCst);
    };

    let stream = device.build_output_stream(
        config,
        move |data: &mut [T], _: &cpal::OutputCallbackInfo| {
            let vol = f32::from_bits(MASTER_VOLUME.load(Ordering::Relaxed));
            for sample in data.iter_mut() {
                let pcm_f32 = consumer.pop().unwrap_or(0.0) * vol;
                *sample = pcm_f32.clamp(-1.0, 1.0).to_sample::<T>();
            }
        },
        err_fn,
        None,
    )?;

    stream.play()?;

    while IS_RUNNING.load(Ordering::SeqCst) && !NEEDS_RECOVERY.load(Ordering::SeqCst) {
        thread::sleep(Duration::from_millis(20));
    }

    let _ = stream.pause();
    is_running_render.store(false, Ordering::SeqCst);
    Ok(())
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
            let device = match host.default_output_device() {
                Some(dev) => dev,
                None => {
                    eprintln!("⚠️ No default audio output device available.");
                    for _ in 0..15 {
                        if !IS_RUNNING.load(Ordering::SeqCst) {
                            break;
                        }
                        thread::sleep(Duration::from_millis(20));
                    }
                    continue;
                }
            };

            let config = match device.default_output_config() {
                Ok(cfg) => cfg,
                Err(e) => {
                    eprintln!("⚠️ Failed to get default output audio config: {}", e);
                    for _ in 0..15 {
                        if !IS_RUNNING.load(Ordering::SeqCst) {
                            break;
                        }
                        thread::sleep(Duration::from_millis(20));
                    }
                    continue;
                }
            };

            let sample_rate = config.sample_rate().0 as i32;
            let sample_format = config.sample_format();
            let stream_config: cpal::StreamConfig = config.into();

            // Preserve any loaded SoundFont while ensuring matching sample rate
            synth::ensure_global_synth_sample_rate(sample_rate);

            let rb = HeapRb::<f32>::new(8192);
            let (mut producer, consumer) = rb.split();

            let is_running_render = Arc::new(AtomicBool::new(true));
            let is_running_render_clone = Arc::clone(&is_running_render);

            // Producer / render thread
            let render_handle = thread::spawn(move || {
                let mut temp_buf = vec![0.0f32; 512];
                while is_running_render_clone.load(Ordering::SeqCst) && IS_RUNNING.load(Ordering::SeqCst) {
                    let space = producer.free_len();
                    if space >= 512 {
                        crate::sequencer::advance_and_dispatch_global(256, sample_rate);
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
                SampleFormat::F32 => run_stream::<f32>(&device, &stream_config, consumer, is_running_render.clone()),
                SampleFormat::I16 => run_stream::<i16>(&device, &stream_config, consumer, is_running_render.clone()),
                SampleFormat::U16 => run_stream::<u16>(&device, &stream_config, consumer, is_running_render.clone()),
                _ => Err("Unsupported sample format".into()),
            };

            if let Err(e) = res {
                eprintln!("⚠️ Audio stream run error: {}", e);
            }

            is_running_render.store(false, Ordering::SeqCst);
            let _ = render_handle.join();

            if !IS_RUNNING.load(Ordering::SeqCst) {
                break;
            }

            if NEEDS_RECOVERY.load(Ordering::SeqCst) {
                eprintln!("🔄 WASAPI device change / disconnect detected. Re-acquiring default output device...");
                thread::sleep(Duration::from_millis(200));
            } else {
                break;
            }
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
    true
}
