#[cfg(not(target_os = "android"))]
pub mod audio_out;
pub mod dsp;
pub mod midi;
pub mod pitch;
pub mod search;
pub mod sequencer;
pub mod songbook;
pub mod synth;
pub mod unpacker;

use jni::objects::{JByteArray, JByteBuffer, JClass, JShortArray, JString};
use jni::sys::{
    jboolean, jbyteArray, jfloat, jfloatArray, jint, jintArray, jlong, jlongArray, jshortArray,
    jstring,
};
use jni::JNIEnv;
use std::fs::File;
use std::io::BufReader;
use std::panic::{catch_unwind, AssertUnwindSafe};

use midi::*;
use pitch::*;
use search::*;
use songbook::*;
use unpacker::*;

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_ping(
    mut env: JNIEnv,
    _class: JClass,
    input: JString,
) -> jstring {
    let res = catch_unwind(AssertUnwindSafe(|| {
        let input_str: String = match env.get_string(&input) {
            Ok(s) => match s.to_str() {
                Ok(v) => v.to_string(),
                Err(_) => String::new(),
            },
            Err(_) => String::from("error reading input"),
        };

        let output_str = format!("Rust is connected: {}", input_str);

        match env.new_string(output_str) {
            Ok(s) => s.into_raw(),
            Err(_) => std::ptr::null_mut(),
        }
    }));

    match res {
        Ok(ptr) => ptr,
        Err(_) => std::ptr::null_mut(),
    }
}

/// Unpacks and decompresses a song from a blob file path via fast native streaming seek.
#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_extractSongFromBlob(
    mut env: JNIEnv,
    _class: JClass,
    blob_path: JString,
    offset: jlong,
    compressed_length: jint,
) -> jbyteArray {
    if offset < 0 || compressed_length <= 0 || (compressed_length as u64) > MAX_COMPRESSED_BYTES {
        return std::ptr::null_mut();
    }

    let res = catch_unwind(AssertUnwindSafe(|| {
        let raw_path: String = match env.get_string(&blob_path) {
            Ok(s) => match s.to_str() {
                Ok(slice) => slice.to_string(),
                Err(_) => return std::ptr::null_mut(),
            },
            Err(_) => return std::ptr::null_mut(),
        };

        let path = match resolve_local_fs_path(&raw_path) {
            Ok(p) => p,
            Err(_) => return std::ptr::null_mut(),
        };

        let file = match File::open(path) {
            Ok(f) => f,
            Err(_) => return std::ptr::null_mut(),
        };

        let file_len = match file.metadata() {
            Ok(m) => m.len(),
            Err(_) => return std::ptr::null_mut(),
        };

        if validate_blob_bounds(offset as u64, compressed_length as u64, file_len).is_err() {
            return std::ptr::null_mut();
        }

        let reader = BufReader::with_capacity(BLOB_READER_BUF_BYTES, file);
        unpack_to_jbyte_array(
            &env,
            reader,
            offset as u64,
            compressed_length as u64,
            file_len,
        )
    }));

    match res {
        Ok(ptr) => ptr,
        Err(_) => std::ptr::null_mut(),
    }
}

/// Zero-JNI-array transfer: unpacks and decompresses a song from a blob file path
/// directly into a caller-reused direct `ByteBuffer`.
#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_extractSongFromBlobIntoDirectBuffer(
    mut env: JNIEnv,
    _class: JClass,
    blob_path: JString,
    offset: jlong,
    compressed_length: jint,
    out_buffer: JByteBuffer,
) -> jint {
    if offset < 0 || compressed_length <= 0 || (compressed_length as u64) > MAX_COMPRESSED_BYTES {
        return -1;
    }

    let res = catch_unwind(AssertUnwindSafe(|| {
        let raw_path: String = match env.get_string(&blob_path) {
            Ok(s) => match s.to_str() {
                Ok(slice) => slice.to_string(),
                Err(_) => return -1,
            },
            Err(_) => return -1,
        };

        let path = match resolve_local_fs_path(&raw_path) {
            Ok(p) => p,
            Err(_) => return -1,
        };

        let file = match File::open(path) {
            Ok(f) => f,
            Err(_) => return -1,
        };

        let file_len = match file.metadata() {
            Ok(m) => m.len(),
            Err(_) => return -1,
        };

        if validate_blob_bounds(offset as u64, compressed_length as u64, file_len).is_err() {
            return -1;
        }

        let reader = BufReader::with_capacity(BLOB_READER_BUF_BYTES, file);
        unpack_to_direct_buffer(
            &env,
            reader,
            offset as u64,
            compressed_length as u64,
            file_len,
            &out_buffer,
        )
    }));

    res.unwrap_or(-1)
}

/// Zero-JNI-array transfer: unpacks and decompresses a song from a blob file path
/// and writes it directly to `output_path` on disk in native code.
#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_extractSongFromBlobToFile(
    mut env: JNIEnv,
    _class: JClass,
    blob_path: JString,
    offset: jlong,
    compressed_length: jint,
    output_path: JString,
) -> jint {
    if offset < 0 || compressed_length <= 0 || (compressed_length as u64) > MAX_COMPRESSED_BYTES {
        return -1;
    }

    let res = catch_unwind(AssertUnwindSafe(|| {
        let raw_path: String = match env.get_string(&blob_path) {
            Ok(s) => match s.to_str() {
                Ok(slice) => slice.to_string(),
                Err(_) => return -1,
            },
            Err(_) => return -1,
        };

        let raw_out_path: String = match env.get_string(&output_path) {
            Ok(s) => match s.to_str() {
                Ok(slice) => slice.to_string(),
                Err(_) => return -1,
            },
            Err(_) => return -1,
        };

        let path = match resolve_local_fs_path(&raw_path) {
            Ok(p) => p,
            Err(_) => return -1,
        };

        let out_path = match resolve_local_fs_path(&raw_out_path) {
            Ok(p) => p,
            Err(_) => return -1,
        };

        let file = match File::open(path) {
            Ok(f) => f,
            Err(_) => return -1,
        };

        let file_len = match file.metadata() {
            Ok(m) => m.len(),
            Err(_) => return -1,
        };

        if validate_blob_bounds(offset as u64, compressed_length as u64, file_len).is_err() {
            return -1;
        }

        let reader = BufReader::with_capacity(BLOB_READER_BUF_BYTES, file);
        unpack_to_file_path(
            reader,
            offset as u64,
            compressed_length as u64,
            file_len,
            out_path,
        )
    }));

    res.unwrap_or(-1)
}

/// Unpacks and decompresses a song using a borrowed raw OS file descriptor (`ParcelFileDescriptor.fd`).
#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_extractSongFromBlobFd(
    env: JNIEnv,
    _class: JClass,
    fd: jint,
    offset: jlong,
    compressed_length: jint,
) -> jbyteArray {
    if fd < 0
        || offset < 0
        || compressed_length <= 0
        || (compressed_length as u64) > MAX_COMPRESSED_BYTES
    {
        return std::ptr::null_mut();
    }

    let res = catch_unwind(AssertUnwindSafe(|| {
        #[cfg(unix)]
        {
            return with_borrowed_unix_fd(
                fd,
                offset as u64,
                compressed_length as u64,
                std::ptr::null_mut(),
                |reader, off, comp_len, file_len| {
                    unpack_to_jbyte_array(&env, reader, off, comp_len, file_len)
                },
            );
        }

        #[cfg(not(unix))]
        {
            let _ = (&env, fd, offset, compressed_length);
            std::ptr::null_mut()
        }
    }));

    match res {
        Ok(ptr) => ptr,
        Err(_) => std::ptr::null_mut(),
    }
}

/// Zero-allocation JNI transfer: unpacks and decompresses a song from a borrowed raw OS file descriptor
/// (`ParcelFileDescriptor.fd`) directly into a caller-reused direct `ByteBuffer`.
#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_extractSongFromBlobFdIntoDirectBuffer(
    env: JNIEnv,
    _class: JClass,
    fd: jint,
    offset: jlong,
    compressed_length: jint,
    out_buffer: JByteBuffer,
) -> jint {
    if fd < 0
        || offset < 0
        || compressed_length <= 0
        || (compressed_length as u64) > MAX_COMPRESSED_BYTES
    {
        return -1;
    }

    let res = catch_unwind(AssertUnwindSafe(|| {
        #[cfg(unix)]
        {
            return with_borrowed_unix_fd(
                fd,
                offset as u64,
                compressed_length as u64,
                -1,
                |reader, off, comp_len, file_len| {
                    unpack_to_direct_buffer(&env, reader, off, comp_len, file_len, &out_buffer)
                },
            );
        }

        #[cfg(not(unix))]
        {
            let _ = (&env, fd, offset, compressed_length, &out_buffer);
            -1
        }
    }));

    res.unwrap_or(-1)
}

/// Zero-JNI-array transfer: unpacks and decompresses a song from a borrowed raw OS file descriptor
/// (`ParcelFileDescriptor.fd`) and writes it directly to `output_path` on disk in native code.
#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_extractSongFromBlobFdToFile(
    mut env: JNIEnv,
    _class: JClass,
    fd: jint,
    offset: jlong,
    compressed_length: jint,
    output_path: JString,
) -> jint {
    if fd < 0
        || offset < 0
        || compressed_length <= 0
        || (compressed_length as u64) > MAX_COMPRESSED_BYTES
    {
        return -1;
    }

    let res = catch_unwind(AssertUnwindSafe(|| {
        let raw_out_path: String = match env.get_string(&output_path) {
            Ok(s) => match s.to_str() {
                Ok(slice) => slice.to_string(),
                Err(_) => return -1,
            },
            Err(_) => return -1,
        };

        let out_path = match resolve_local_fs_path(&raw_out_path) {
            Ok(p) => p,
            Err(_) => return -1,
        };

        #[cfg(unix)]
        {
            return with_borrowed_unix_fd(
                fd,
                offset as u64,
                compressed_length as u64,
                -1,
                |reader, off, comp_len, file_len| {
                    unpack_to_file_path(reader, off, comp_len, file_len, out_path)
                },
            );
        }

        #[cfg(not(unix))]
        {
            let _ = out_path;
            -1
        }
    }));

    res.unwrap_or(-1)
}

/// Backward compatibility alias forwarding to extractSongFromBlob.
#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_unpackSongFromBlob(
    env: JNIEnv,
    class: JClass,
    blob_path: JString,
    offset: jlong,
    length: jint,
) -> jbyteArray {
    Java_com_example_midikaraokeplayer_RustBridge_extractSongFromBlob(
        env, class, blob_path, offset, length,
    )
}

/// Decompresses in-memory ZLIB byte arrays with strict input/output bounds and scratch buffer reuse.
#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_decompressZlib(
    env: JNIEnv,
    _class: JClass,
    input: JByteArray,
) -> jbyteArray {
    if input.is_null() {
        return std::ptr::null_mut();
    }

    let res = catch_unwind(AssertUnwindSafe(|| {
        let compressed = match env.convert_byte_array(&input) {
            Ok(b) => b,
            Err(_) => return std::ptr::null_mut(),
        };

        if compressed.is_empty() || (compressed.len() as u64) > MAX_COMPRESSED_BYTES {
            return std::ptr::null_mut();
        }

        let mut out = Vec::with_capacity(compressed.len().saturating_mul(4).min(4 * 1024 * 1024));
        let cursor = std::io::Cursor::new(compressed);
        let decoder = flate2::read::ZlibDecoder::new(cursor);

        if read_bounded_midi(decoder, &mut out).is_err() {
            return std::ptr::null_mut();
        }

        match env.byte_array_from_slice(&out) {
            Ok(jarr) => jarr.into_raw(),
            Err(_) => std::ptr::null_mut(),
        }
    }));

    match res {
        Ok(ptr) => ptr,
        Err(_) => std::ptr::null_mut(),
    }
}

/// Populates or updates the global contiguous search index from `songs.idx` bytes.
#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_initSearchIndex(
    env: JNIEnv,
    _class: JClass,
    index_bytes: JByteArray,
) -> jboolean {
    let res = catch_unwind(AssertUnwindSafe(|| {
        if index_bytes.is_null() {
            return 0;
        }
        let bytes = match env.convert_byte_array(&index_bytes) {
            Ok(b) => b,
            Err(_) => return 0,
        };

        if let Some(catalog) = build_compact_catalog(&bytes) {
            if let Ok(mut lock) = CATALOG.write() {
                *lock = Some(catalog);
                1
            } else {
                0
            }
        } else {
            0
        }
    }));

    res.unwrap_or(0)
}

/// Checks whether the contiguous Rust search index is currently initialized in memory.
#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_isSearchIndexInitialized(
    _env: JNIEnv,
    _class: JClass,
) -> jboolean {
    let res = catch_unwind(AssertUnwindSafe(|| {
        if let Ok(lock) = CATALOG.read() {
            if lock.is_some() {
                return 1;
            }
        }
        0
    }));

    res.unwrap_or(0)
}

/// Returns the total RAM footprint of the indexed contiguous catalog in bytes.
#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_getSearchIndexMemoryBytes(
    _env: JNIEnv,
    _class: JClass,
) -> jlong {
    let res = catch_unwind(AssertUnwindSafe(|| {
        if let Ok(lock) = CATALOG.read() {
            if let Some(catalog) = lock.as_ref() {
                return catalog.total_bytes_indexed as jlong;
            }
        }
        0
    }));

    res.unwrap_or(0)
}

/// High-performance fuzzy song search querying the pre-initialized native `CATALOG` directly.
#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_fuzzySearchInitializedCatalog(
    mut env: JNIEnv,
    _class: JClass,
    query: JString,
    max_results: jint,
) -> jintArray {
    if max_results <= 0 {
        return std::ptr::null_mut();
    }

    let res = catch_unwind(AssertUnwindSafe(|| {
        let raw_q: String = match env.get_string(&query) {
            Ok(s) => match s.to_str() {
                Ok(slice) => slice.trim().to_string(),
                Err(_) => return std::ptr::null_mut(),
            },
            Err(_) => return std::ptr::null_mut(),
        };

        if raw_q.is_empty() {
            return std::ptr::null_mut();
        }

        let top_ids = match search_catalog_internal(&raw_q, max_results) {
            Some(ids) => ids,
            None => return std::ptr::null_mut(),
        };

        match env.new_int_array(top_ids.len() as i32) {
            Ok(arr) => {
                if env.set_int_array_region(&arr, 0, &top_ids).is_ok() {
                    arr.into_raw()
                } else {
                    std::ptr::null_mut()
                }
            }
            Err(_) => std::ptr::null_mut(),
        }
    }));

    match res {
        Ok(ptr) => ptr,
        Err(_) => std::ptr::null_mut(),
    }
}

/// High-performance fuzzy song search optimized for Android 7.0 (Nougat) TV.
#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_fuzzySearchIndexBinary(
    mut env: JNIEnv,
    _class: JClass,
    index_bytes: JByteArray,
    query: JString,
    max_results: jint,
) -> jintArray {
    if max_results <= 0 {
        return std::ptr::null_mut();
    }

    let res = catch_unwind(AssertUnwindSafe(|| {
        let raw_q: String = match env.get_string(&query) {
            Ok(s) => match s.to_str() {
                Ok(slice) => slice.trim().to_string(),
                Err(_) => return std::ptr::null_mut(),
            },
            Err(_) => return std::ptr::null_mut(),
        };

        if raw_q.is_empty() {
            return std::ptr::null_mut();
        }

        {
            let need_init = match CATALOG.read() {
                Ok(lock) => lock.is_none(),
                Err(_) => true,
            };
            if need_init && !index_bytes.is_null() {
                if let Ok(bytes) = env.convert_byte_array(&index_bytes) {
                    if let Some(cat) = build_compact_catalog(&bytes) {
                        if let Ok(mut lock) = CATALOG.write() {
                            *lock = Some(cat);
                        }
                    }
                }
            }
        }

        let top_ids = match search_catalog_internal(&raw_q, max_results) {
            Some(ids) => ids,
            None => return std::ptr::null_mut(),
        };

        match env.new_int_array(top_ids.len() as i32) {
            Ok(arr) => {
                if env.set_int_array_region(&arr, 0, &top_ids).is_ok() {
                    arr.into_raw()
                } else {
                    std::ptr::null_mut()
                }
            }
            Err(_) => std::ptr::null_mut(),
        }
    }));

    match res {
        Ok(ptr) => ptr,
        Err(_) => std::ptr::null_mut(),
    }
}

/// Backward compatibility alias for exact/substring binary index search.
#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_searchIndexBinary(
    env: JNIEnv,
    class: JClass,
    index_bytes: JByteArray,
    query: JString,
    max_results: jint,
) -> jintArray {
    Java_com_example_midikaraokeplayer_RustBridge_fuzzySearchIndexBinary(
        env,
        class,
        index_bytes,
        query,
        max_results,
    )
}

/// Real-time native Rust YIN Pitch Detector JNI binding.
#[allow(clippy::not_unsafe_ptr_arg_deref)]
#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_detectPitch(
    env: JNIEnv,
    _class: JClass,
    pcm_shorts: jshortArray,
    length: jint,
    sample_rate: jint,
    threshold: jfloat,
    min_rms_threshold: jfloat,
) -> jfloatArray {
    let res = catch_unwind(AssertUnwindSafe(|| {
        if length <= 0 || sample_rate <= 0 {
            return std::ptr::null_mut();
        }
        let len = length as usize;
        let mut buffer = vec![0i16; len];
        let short_array = unsafe { JShortArray::from_raw(pcm_shorts) };
        if env
            .get_short_array_region(&short_array, 0, &mut buffer)
            .is_err()
        {
            return std::ptr::null_mut();
        }

        let pitch_opt = detect_pitch_internal(
            &buffer,
            len,
            sample_rate as u32,
            threshold,
            min_rms_threshold,
        );

        match pitch_opt {
            Some(res_arr) => match env.new_float_array(5) {
                Ok(arr) => {
                    if env.set_float_array_region(&arr, 0, &res_arr).is_ok() {
                        arr.into_raw()
                    } else {
                        std::ptr::null_mut()
                    }
                }
                Err(_) => std::ptr::null_mut(),
            },
            None => std::ptr::null_mut(),
        }
    }));

    match res {
        Ok(ptr) => ptr,
        Err(_) => std::ptr::null_mut(),
    }
}

/// Native Rust MIDI pitch transposer, tempo scaling, and lead melody guide track muting JNI binding.
#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_processMidi(
    env: JNIEnv,
    _class: JClass,
    midi_bytes: JByteArray,
    semitones: jint,
    tempo_multiplier: jfloat,
    mute_melody: jboolean,
    melody_volume_multiplier: jfloat,
) -> jbyteArray {
    let res = catch_unwind(AssertUnwindSafe(|| {
        let bytes = match env.convert_byte_array(&midi_bytes) {
            Ok(b) => b,
            Err(_) => return std::ptr::null_mut(),
        };

        let processed = process_midi_internal(
            &bytes,
            semitones,
            tempo_multiplier,
            mute_melody != 0,
            melody_volume_multiplier,
        );

        match env.byte_array_from_slice(&processed) {
            Ok(jarr) => jarr.into_raw(),
            Err(_) => std::ptr::null_mut(),
        }
    }));

    match res {
        Ok(ptr) => ptr,
        Err(_) => std::ptr::null_mut(),
    }
}

/// Native Rust Melody Notes Extractor JNI binding.
#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_extractMelodyNotes(
    env: JNIEnv,
    _class: JClass,
    midi_bytes: JByteArray,
) -> jlongArray {
    let res = catch_unwind(AssertUnwindSafe(|| {
        let bytes = match env.convert_byte_array(&midi_bytes) {
            Ok(b) => b,
            Err(_) => return std::ptr::null_mut(),
        };

        let notes = extract_melody_notes_internal(&bytes);

        let mut flat_longs = Vec::with_capacity(notes.len() * 4);
        for n in &notes {
            flat_longs.push(n.start_ms);
            flat_longs.push(n.end_ms);
            flat_longs.push(n.note_number as i64);
            flat_longs.push(n.channel as i64);
        }

        match env.new_long_array(flat_longs.len() as i32) {
            Ok(arr) => {
                if env.set_long_array_region(&arr, 0, &flat_longs).is_ok() {
                    arr.into_raw()
                } else {
                    std::ptr::null_mut()
                }
            }
            Err(_) => std::ptr::null_mut(),
        }
    }));

    match res {
        Ok(ptr) => ptr,
        Err(_) => std::ptr::null_mut(),
    }
}

/// Native Rust MIDI Volume Normalization Gain JNI binding.
#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_calculateMidiVolumeNormalizationGain(
    env: JNIEnv,
    _class: JClass,
    midi_bytes: JByteArray,
) -> jfloat {
    let res = catch_unwind(AssertUnwindSafe(|| {
        let bytes = match env.convert_byte_array(&midi_bytes) {
            Ok(b) => b,
            Err(_) => return 1.0f32,
        };

        calculate_midi_volume_normalization_gain_internal(&bytes)
    }));

    res.unwrap_or(1.0f32)
}

/// Native Rust MIDI Lyric Data Extractor JNI binding.
#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_extractLyricsRaw(
    env: JNIEnv,
    _class: JClass,
    midi_bytes: JByteArray,
) -> jstring {
    let res = catch_unwind(AssertUnwindSafe(|| {
        let bytes = match env.convert_byte_array(&midi_bytes) {
            Ok(b) => b,
            Err(_) => return std::ptr::null_mut(),
        };

        match extract_lyric_data_internal(&bytes) {
            Some(s) => match env.new_string(s) {
                Ok(js) => js.into_raw(),
                Err(_) => std::ptr::null_mut(),
            },
            None => std::ptr::null_mut(),
        }
    }));

    match res {
        Ok(ptr) => ptr,
        Err(_) => std::ptr::null_mut(),
    }
}

/// Native Rust ZIP archive extractor JNI binding.
#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_extractZipFile(
    mut env: JNIEnv,
    _class: JClass,
    zip_path: JString,
    target_dir: JString,
    progress_callback: jni::objects::JObject,
) -> jboolean {
    let res = catch_unwind(AssertUnwindSafe(|| {
        let path_str: String = match env.get_string(&zip_path) {
            Ok(s) => s.into(),
            Err(_) => return 0,
        };
        let target_str: String = match env.get_string(&target_dir) {
            Ok(s) => s.into(),
            Err(_) => return 0,
        };

        let has_callback = !progress_callback.is_null();

        let result = extract_zip_file_internal(&path_str, &target_str, |entry_name, count, pct| {
            if has_callback {
                if let Ok(j_entry) = env.new_string(entry_name) {
                    let _ = env.call_method(
                        &progress_callback,
                        "invoke",
                        "(Ljava/lang/String;II)V",
                        &[
                            jni::objects::JValue::Object(&j_entry),
                            jni::objects::JValue::Int(count as i32),
                            jni::objects::JValue::Int(pct as i32),
                        ],
                    );
                }
            }
        });

        match result {
            Ok(_) => 1,
            Err(_) => 0,
        }
    }));

    res.unwrap_or(0)
}

/// Native Rust Songbook Text Generator JNI binding.
#[allow(clippy::not_unsafe_ptr_arg_deref)]
#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_generateTextSongbook(
    mut env: JNIEnv,
    _class: JClass,
    numbers: jintArray,
    titles: jni::objects::JObjectArray,
    artists: jni::objects::JObjectArray,
    date_str: JString,
) -> jstring {
    let res = catch_unwind(AssertUnwindSafe(|| {
        let date: String = match env.get_string(&date_str) {
            Ok(s) => s.into(),
            Err(_) => "2025-01-01".into(),
        };

        let num_array = unsafe { jni::objects::JIntArray::from_raw(numbers) };
        let len = match env.get_array_length(&num_array) {
            Ok(l) => l as usize,
            Err(_) => return std::ptr::null_mut(),
        };

        let mut nums = vec![0i32; len];
        if env.get_int_array_region(&num_array, 0, &mut nums).is_err() {
            return std::ptr::null_mut();
        }

        let mut items = Vec::with_capacity(len);
        for (i, &num) in nums.iter().enumerate().take(len) {
            let t_obj = match env.get_object_array_element(&titles, i as i32) {
                Ok(o) => o,
                Err(_) => continue,
            };
            let a_obj = match env.get_object_array_element(&artists, i as i32) {
                Ok(o) => o,
                Err(_) => continue,
            };

            let title_str: String = env
                .get_string(&JString::from(t_obj))
                .map(|s| s.into())
                .unwrap_or_default();
            let artist_str: String = env
                .get_string(&JString::from(a_obj))
                .map(|s| s.into())
                .unwrap_or_default();

            items.push(SongbookItem {
                song_number: num,
                title: title_str,
                artist: artist_str,
            });
        }

        items.retain(|it| it.song_number > 0 && !it.title.to_lowercase().contains("bgv"));
        items.sort_by(|a, b| {
            let cmp_title = a.title.to_lowercase().cmp(&b.title.to_lowercase());
            if cmp_title == std::cmp::Ordering::Equal {
                a.artist.to_lowercase().cmp(&b.artist.to_lowercase())
            } else {
                cmp_title
            }
        });

        let out_text = generate_text_songbook_internal(&items, &date);
        match env.new_string(out_text) {
            Ok(js) => js.into_raw(),
            Err(_) => std::ptr::null_mut(),
        }
    }));

    match res {
        Ok(ptr) => ptr,
        Err(_) => std::ptr::null_mut(),
    }
}

// ============================================================================
// Native Rust SoundFont Synthesizer & Audio Engine JNI Exports (Desktop & Mobile)
// ============================================================================

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeInitRustSynth(
    _env: JNIEnv,
    _class: JClass,
    sample_rate: jint,
) -> jboolean {
    let ok = synth::init_global_synth(sample_rate as i32);
    if ok { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeLoadRustSoundFont(
    mut env: JNIEnv,
    _class: JClass,
    sf_path: JString,
) -> jboolean {
    let path_str: String = match env.get_string(&sf_path) {
        Ok(s) => match s.to_str() {
            Ok(v) => v.to_string(),
            Err(_) => return 0,
        },
        Err(_) => return 0,
    };
    let ok = synth::load_global_soundfont(&path_str);
    if ok { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeLoadRustSoundFontBytes(
    env: JNIEnv,
    _class: JClass,
    sf2_data: jbyteArray,
) -> jboolean {
    let array = unsafe { jni::objects::JByteArray::from_raw(sf2_data) };
    let bytes = match env.convert_byte_array(&array) {
        Ok(b) => b,
        Err(_) => return 0,
    };
    let ok = synth::load_global_soundfont_bytes(&bytes);
    if ok { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeGetRustInstrumentCount(
    _env: JNIEnv,
    _class: JClass,
) -> jint {
    synth::get_global_instrument_count() as jint
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeSendRustMidiEvent(
    _env: JNIEnv,
    _class: JClass,
    status: jint,
    data1: jint,
    data2: jint,
) -> jboolean {
    let ok = synth::send_global_midi_event(status as u8, data1 as u8, data2 as u8);
    if ok { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeRenderAudioPcm(
    mut env: JNIEnv,
    _class: JClass,
    out_buffer: jfloatArray,
) -> jint {
    let array = unsafe { jni::objects::JFloatArray::from_raw(out_buffer) };
    let len = match env.get_array_length(&array) {
        Ok(l) => l as usize,
        Err(_) => return 0,
    };
    if len < 2 { return 0; }
    let mut temp_buf = vec![0.0f32; len];
    let frames = synth::render_global_pcm_interleaved(&mut temp_buf);
    let _ = env.set_float_array_region(&array, 0, &temp_buf);
    frames as jint
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeResetRustSynth(
    _env: JNIEnv,
    _class: JClass,
) -> jboolean {
    let ok = synth::reset_global_synth();
    if ok { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeStartRustAudioStream(
    _env: JNIEnv,
    _class: JClass,
) -> jboolean {
    #[cfg(not(target_os = "android"))]
    let ok = audio_out::start_audio_stream();
    #[cfg(target_os = "android")]
    let ok = false;
    if ok { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeStopRustAudioStream(
    _env: JNIEnv,
    _class: JClass,
) -> jboolean {
    #[cfg(not(target_os = "android"))]
    let ok = audio_out::stop_audio_stream();
    #[cfg(target_os = "android")]
    let ok = false;
    if ok { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeRestartRustAudioStream(
    _env: JNIEnv,
    _class: JClass,
) -> jboolean {
    #[cfg(not(target_os = "android"))]
    let ok = audio_out::restart_audio_stream();
    #[cfg(target_os = "android")]
    let ok = false;
    if ok { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeIsRustAudioStreamRunning(
    _env: JNIEnv,
    _class: JClass,
) -> jboolean {
    #[cfg(not(target_os = "android"))]
    let running = audio_out::is_audio_stream_running();
    #[cfg(target_os = "android")]
    let running = false;
    if running { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeSetRustAudioVolume(
    _env: JNIEnv,
    _class: JClass,
    volume: jfloat,
) -> jboolean {
    #[cfg(not(target_os = "android"))]
    let ok = audio_out::set_master_volume(volume);
    #[cfg(target_os = "android")]
    let ok = dsp::set_master_music_volume(volume.clamp(0.0, 1.5));
    if ok { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeListRustOutputDevices(
    mut env: JNIEnv,
    _class: JClass,
) -> jni::sys::jobjectArray {
    #[cfg(not(target_os = "android"))]
    let devices = audio_out::list_output_devices();
    #[cfg(target_os = "android")]
    let devices: Vec<String> = Vec::new();

    let string_class = match env.find_class("java/lang/String") {
        Ok(c) => c,
        Err(_) => return std::ptr::null_mut(),
    };
    let empty_str = match env.new_string("") {
        Ok(s) => s,
        Err(_) => return std::ptr::null_mut(),
    };
    let arr = match env.new_object_array(devices.len() as i32, string_class, empty_str) {
        Ok(a) => a,
        Err(_) => return std::ptr::null_mut(),
    };
    for (idx, dev_name) in devices.iter().enumerate() {
        if let Ok(jstr) = env.new_string(dev_name) {
            let _ = env.set_object_array_element(&arr, idx as i32, jstr);
        }
    }
    arr.into_raw()
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeGetActiveRustOutputDevice(
    env: JNIEnv,
    _class: JClass,
) -> jstring {
    #[cfg(not(target_os = "android"))]
    let name = audio_out::get_active_output_device_name();
    #[cfg(target_os = "android")]
    let name = String::new();
    match env.new_string(name) {
        Ok(s) => s.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeSetRustOutputDevice(
    mut env: JNIEnv,
    _class: JClass,
    device_name: JString,
) -> jboolean {
    let name_str: String = match env.get_string(&device_name) {
        Ok(s) => match s.to_str() {
            Ok(v) => v.to_string(),
            Err(_) => String::new(),
        },
        Err(_) => String::new(),
    };
    #[cfg(not(target_os = "android"))]
    let ok = audio_out::set_output_device_name(&name_str);
    #[cfg(target_os = "android")]
    let ok = false;
    if ok { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeLoadRustMidiBytes(
    env: JNIEnv,
    _class: JClass,
    midi_bytes: jbyteArray,
) -> jboolean {
    let array = unsafe { jni::objects::JByteArray::from_raw(midi_bytes) };
    let bytes = match env.convert_byte_array(&array) {
        Ok(b) => b,
        Err(_) => return 0,
    };
    let ok = sequencer::load_global_midi_bytes(&bytes);
    if ok { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativePlayRustSequencer(
    _env: JNIEnv,
    _class: JClass,
) -> jboolean {
    let ok = sequencer::play_global_sequencer();
    if ok { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativePauseRustSequencer(
    _env: JNIEnv,
    _class: JClass,
) -> jboolean {
    let ok = sequencer::pause_global_sequencer();
    if ok { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeStopRustSequencer(
    _env: JNIEnv,
    _class: JClass,
) -> jboolean {
    let ok = sequencer::stop_global_sequencer();
    if ok { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeSeekRustSequencerMs(
    _env: JNIEnv,
    _class: JClass,
    position_ms: jlong,
) -> jboolean {
    let ok = sequencer::seek_global_sequencer_ms(position_ms as i64);
    if ok { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeSetRustTranspose(
    _env: JNIEnv,
    _class: JClass,
    semitones: jint,
) -> jboolean {
    let ok = sequencer::set_global_transpose(semitones as i32);
    if ok { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeSetRustTempoScale(
    _env: JNIEnv,
    _class: JClass,
    scale: jfloat,
) -> jboolean {
    let ok = sequencer::set_global_tempo_scale(scale as f32);
    if ok { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeSetRustMelodyMute(
    _env: JNIEnv,
    _class: JClass,
    channel: jint,
    muted: jboolean,
) -> jboolean {
    let ok = sequencer::set_global_melody_mute(channel as i32, muted != 0);
    if ok { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeGetRustSequencerPositionMs(
    _env: JNIEnv,
    _class: JClass,
) -> jlong {
    sequencer::get_global_sequencer_position_ms() as jlong
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeGetRustSequencerDurationMs(
    _env: JNIEnv,
    _class: JClass,
) -> jlong {
    sequencer::get_global_sequencer_duration_ms() as jlong
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeIsRustSequencerPlaying(
    _env: JNIEnv,
    _class: JClass,
) -> jboolean {
    let playing = sequencer::is_global_sequencer_playing();
    if playing { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeLoadRustMidiBytes(
    env: JNIEnv,
    class: JClass,
    midi_bytes: jbyteArray,
) -> jboolean {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeLoadRustMidiBytes(env, class, midi_bytes)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativePlayRustSequencer(
    env: JNIEnv,
    class: JClass,
) -> jboolean {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativePlayRustSequencer(env, class)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativePauseRustSequencer(
    env: JNIEnv,
    class: JClass,
) -> jboolean {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativePauseRustSequencer(env, class)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeStopRustAudioSequencer(
    env: JNIEnv,
    class: JClass,
) -> jboolean {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeStopRustSequencer(env, class)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeSeekRustSequencerMs(
    env: JNIEnv,
    class: JClass,
    position_ms: jlong,
) -> jboolean {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeSeekRustSequencerMs(env, class, position_ms)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeSetRustTranspose(
    env: JNIEnv,
    class: JClass,
    semitones: jint,
) -> jboolean {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeSetRustTranspose(env, class, semitones)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeSetRustTempoScale(
    env: JNIEnv,
    class: JClass,
    scale: jfloat,
) -> jboolean {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeSetRustTempoScale(env, class, scale)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeSetRustMelodyMute(
    env: JNIEnv,
    class: JClass,
    channel: jint,
    muted: jboolean,
) -> jboolean {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeSetRustMelodyMute(env, class, channel, muted)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeGetRustSequencerPositionMs(
    env: JNIEnv,
    class: JClass,
) -> jlong {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeGetRustSequencerPositionMs(env, class)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeGetRustSequencerDurationMs(
    env: JNIEnv,
    class: JClass,
) -> jlong {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeGetRustSequencerDurationMs(env, class)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeIsRustSequencerPlaying(
    env: JNIEnv,
    class: JClass,
) -> jboolean {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeIsRustSequencerPlaying(env, class)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeStartRustAudioStream(
    env: JNIEnv,
    class: JClass,
) -> jboolean {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeStartRustAudioStream(env, class)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeStopRustAudioStream(
    env: JNIEnv,
    class: JClass,
) -> jboolean {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeStopRustAudioStream(env, class)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeIsRustAudioStreamRunning(
    env: JNIEnv,
    class: JClass,
) -> jboolean {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeIsRustAudioStreamRunning(env, class)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeRestartRustAudioStream(
    env: JNIEnv,
    class: JClass,
) -> jboolean {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeRestartRustAudioStream(env, class)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeSetRustAudioVolume(
    env: JNIEnv,
    class: JClass,
    volume: jfloat,
) -> jboolean {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeSetRustAudioVolume(env, class, volume)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeInitRustSynth(
    env: JNIEnv,
    class: JClass,
    sample_rate: jint,
) -> jboolean {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeInitRustSynth(env, class, sample_rate)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeLoadRustSoundFont(
    env: JNIEnv,
    class: JClass,
    sf_path: JString,
) -> jboolean {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeLoadRustSoundFont(env, class, sf_path)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeLoadRustSoundFontBytes(
    env: JNIEnv,
    class: JClass,
    sf2_data: jbyteArray,
) -> jboolean {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeLoadRustSoundFontBytes(env, class, sf2_data)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeGetRustInstrumentCount(
    env: JNIEnv,
    class: JClass,
) -> jint {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeGetRustInstrumentCount(env, class)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeSendRustMidiEvent(
    env: JNIEnv,
    class: JClass,
    status: jint,
    data1: jint,
    data2: jint,
) -> jboolean {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeSendRustMidiEvent(env, class, status, data1, data2)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeRenderAudioPcm(
    env: JNIEnv,
    class: JClass,
    out_buffer: jfloatArray,
) -> jint {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeRenderAudioPcm(env, class, out_buffer)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeResetRustSynth(
    env: JNIEnv,
    class: JClass,
) -> jboolean {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeResetRustSynth(env, class)
}

static ANDROID_F32_SCRATCH: std::sync::Mutex<Vec<f32>> = std::sync::Mutex::new(Vec::new());
static ANDROID_I16_SCRATCH: std::sync::Mutex<Vec<i16>> = std::sync::Mutex::new(Vec::new());

pub(crate) fn render_android_audio_frames_into_slice(out_i16: &mut [i16]) -> usize {
    let total_frames = out_i16.len() / 2;
    if total_frames == 0 {
        return 0;
    }
    let total_samples = total_frames * 2;
    let sample_rate = synth::get_global_sample_rate().max(22050);

    let mut f32_guard = match ANDROID_F32_SCRATCH.lock() {
        Ok(g) => g,
        Err(p) => p.into_inner(),
    };
    if f32_guard.len() < total_samples {
        f32_guard.resize(total_samples, 0.0);
    }

    let mut rendered_frames = 0usize;
    while rendered_frames < total_frames {
        let chunk_frames = (total_frames - rendered_frames).min(256);
        let start_sample = rendered_frames * 2;
        let end_sample = start_sample + chunk_frames * 2;
        sequencer::advance_and_dispatch_global(chunk_frames, sample_rate);
        let actual = synth::render_global_pcm_interleaved(&mut f32_guard[start_sample..end_sample]);
        if actual == 0 {
            f32_guard[start_sample..end_sample].fill(0.0);
        }
        rendered_frames += chunk_frames;
    }

    for (dst, &src) in out_i16[..total_samples].iter_mut().zip(f32_guard[..total_samples].iter()) {
        let clamped = if src.is_finite() { src.clamp(-1.0, 1.0) } else { 0.0 };
        *dst = (clamped * 32767.0) as i16;
    }

    total_frames
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_initAndroidRustEngine(
    mut env: JNIEnv,
    _class: JClass,
    sf_path: JString,
    sample_rate: jint,
) -> jboolean {
    let res = catch_unwind(AssertUnwindSafe(|| {
        let path_str: String = if sf_path.is_null() {
            String::new()
        } else {
            match env.get_string(&sf_path) {
                Ok(s) => match s.to_str() {
                    Ok(v) => v.to_string(),
                    Err(_) => String::new(),
                },
                Err(_) => String::new(),
            }
        };
        synth::init_or_update_android_synth(&path_str, sample_rate as i32)
    }));
    match res {
        Ok(true) => 1,
        _ => 0,
    }
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_renderAndroidAudioFrames(
    mut env: JNIEnv,
    _class: JClass,
    out_buffer: jshortArray,
) -> jint {
    let res = catch_unwind(AssertUnwindSafe(|| {
        if out_buffer.is_null() {
            return 0;
        }
        let array = unsafe { JShortArray::from_raw(out_buffer) };
        let len = match env.get_array_length(&array) {
            Ok(l) => l as usize,
            Err(_) => return 0,
        };
        if len < 2 {
            return 0;
        }
        let mut i16_guard = match ANDROID_I16_SCRATCH.lock() {
            Ok(g) => g,
            Err(p) => p.into_inner(),
        };
        if i16_guard.len() < len {
            i16_guard.resize(len, 0);
        }
        let frames = render_android_audio_frames_into_slice(&mut i16_guard[..len]);
        let samples = (frames * 2).min(len);
        if samples > 0 {
            let _ = env.set_short_array_region(&array, 0, &i16_guard[..samples]);
        }
        frames as jint
    }));
    res.unwrap_or(0)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeStopRustSequencer(
    env: JNIEnv,
    class: JClass,
) -> jboolean {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeStopRustSequencer(env, class)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeSetMasterMusicVolume(
    env: JNIEnv,
    class: JClass,
    gain: jfloat,
) -> jboolean {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeSetMasterMusicVolume(env, class, gain)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeSetRustGuideMelodyVolume(
    env: JNIEnv,
    class: JClass,
    gain: jfloat,
) -> jboolean {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeSetGuideMelodyVolume(env, class, gain)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeSetRustMusicReverb(
    env: JNIEnv,
    class: JClass,
    amount: jfloat,
) -> jboolean {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeSetMusicReverb(env, class, amount)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeSetRustMelodyGuideMode(
    _env: JNIEnv,
    _class: JClass,
    channel: jint,
    mode: jint,
    custom_volume: jfloat,
) -> jboolean {
    let ok = sequencer::set_global_melody_guide_mode(channel as i32, mode as i32, custom_volume as f32);
    if ok { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeSetBassBoostDb(
    env: JNIEnv,
    class: JClass,
    db: jfloat,
) -> jboolean {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeSetBassBoostDb(env, class, db)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeSetVocalDuckingEnabled(
    env: JNIEnv,
    class: JClass,
    enabled: jboolean,
) -> jboolean {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeSetVocalDuckingEnabled(env, class, enabled)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeUpdateMicActivityLevel(
    env: JNIEnv,
    class: JClass,
    rms: jfloat,
) -> jboolean {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeUpdateMicActivityLevel(env, class, rms)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeTriggerAudioPanic(
    env: JNIEnv,
    class: JClass,
) -> jboolean {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeTriggerAudioPanic(env, class)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeGetSampleRate(
    env: JNIEnv,
    class: JClass,
) -> jint {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeGetSampleRate(env, class)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeGetActiveSoundFontPath(
    env: JNIEnv,
    class: JClass,
) -> jstring {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeGetActiveSoundFontPath(env, class)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeSetMaxPolyphony(
    env: JNIEnv,
    class: JClass,
    voices: jint,
) -> jboolean {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeSetMaxPolyphony(env, class, voices)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_RustBridge_nativeGetMaxPolyphony(
    env: JNIEnv,
    class: JClass,
) -> jint {
    Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeGetMaxPolyphony(env, class)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_ping(
    env: JNIEnv,
    class: JClass,
    input: JString,
) -> jstring {
    Java_com_example_midikaraokeplayer_RustBridge_ping(env, class, input)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_extractSongFromBlob(
    env: JNIEnv,
    class: JClass,
    blob_path: JString,
    offset: jlong,
    compressed_length: jint,
) -> jbyteArray {
    Java_com_example_midikaraokeplayer_RustBridge_extractSongFromBlob(env, class, blob_path, offset, compressed_length)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_initSearchIndex(
    env: JNIEnv,
    class: JClass,
    index_bytes: JByteArray,
) -> jboolean {
    Java_com_example_midikaraokeplayer_RustBridge_initSearchIndex(env, class, index_bytes)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_isSearchIndexInitialized(
    env: JNIEnv,
    class: JClass,
) -> jboolean {
    Java_com_example_midikaraokeplayer_RustBridge_isSearchIndexInitialized(env, class)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_fuzzySearchInitializedCatalog(
    env: JNIEnv,
    class: JClass,
    query: JString,
    max_results: jint,
) -> jintArray {
    Java_com_example_midikaraokeplayer_RustBridge_fuzzySearchInitializedCatalog(env, class, query, max_results)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_detectPitch(
    env: JNIEnv,
    class: JClass,
    pcm: jshortArray,
    length: jint,
    sample_rate: jint,
    threshold: jfloat,
    min_rms_threshold: jfloat,
) -> jfloatArray {
    Java_com_example_midikaraokeplayer_RustBridge_detectPitch(env, class, pcm, length, sample_rate, threshold, min_rms_threshold)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_extractMelodyNotes(
    env: JNIEnv,
    class: JClass,
    midi_bytes: JByteArray,
) -> jlongArray {
    Java_com_example_midikaraokeplayer_RustBridge_extractMelodyNotes(env, class, midi_bytes)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_extractLyricsRaw(
    env: JNIEnv,
    class: JClass,
    midi_bytes: JByteArray,
) -> jstring {
    Java_com_example_midikaraokeplayer_RustBridge_extractLyricsRaw(env, class, midi_bytes)
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeSetMasterMusicVolume(
    _env: JNIEnv,
    _class: JClass,
    gain: jfloat,
) -> jboolean {
    if dsp::set_master_music_volume(gain) { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeGetMasterMusicVolume(
    _env: JNIEnv,
    _class: JClass,
) -> jfloat {
    dsp::get_master_music_volume()
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeSetGuideMelodyVolume(
    _env: JNIEnv,
    _class: JClass,
    gain: jfloat,
) -> jboolean {
    let ok = dsp::set_guide_melody_volume(gain);
    sequencer::sync_global_melody_gain();
    if ok { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeGetGuideMelodyVolume(
    _env: JNIEnv,
    _class: JClass,
) -> jfloat {
    dsp::get_guide_melody_volume()
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeSetMusicReverb(
    _env: JNIEnv,
    _class: JClass,
    amount: jfloat,
) -> jboolean {
    if dsp::set_music_reverb(amount) { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeGetMusicReverb(
    _env: JNIEnv,
    _class: JClass,
) -> jfloat {
    dsp::get_music_reverb()
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeSetBassBoostDb(
    _env: JNIEnv,
    _class: JClass,
    db: jfloat,
) -> jboolean {
    if dsp::set_bass_boost_db(db) { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeGetBassBoostDb(
    _env: JNIEnv,
    _class: JClass,
) -> jfloat {
    dsp::get_bass_boost_db()
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeSetVocalDuckingEnabled(
    _env: JNIEnv,
    _class: JClass,
    enabled: jboolean,
) -> jboolean {
    let ok = dsp::set_vocal_ducking_enabled(enabled != 0);
    sequencer::sync_global_melody_gain();
    if ok { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeIsVocalDuckingEnabled(
    _env: JNIEnv,
    _class: JClass,
) -> jboolean {
    if dsp::is_vocal_ducking_enabled() { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeUpdateMicActivityLevel(
    _env: JNIEnv,
    _class: JClass,
    rms: jfloat,
) -> jboolean {
    if dsp::update_mic_activity_level(rms) { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeGetCurrentDuckingGain(
    _env: JNIEnv,
    _class: JClass,
) -> jfloat {
    dsp::get_current_duck_music_gain()
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeGetCurrentMelodyDuckingGain(
    _env: JNIEnv,
    _class: JClass,
) -> jfloat {
    dsp::get_current_duck_melody_gain()
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeSetMaxPolyphony(
    _env: JNIEnv,
    _class: JClass,
    voices: jint,
) -> jboolean {
    if synth::set_global_max_polyphony(voices as i32) { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeGetMaxPolyphony(
    _env: JNIEnv,
    _class: JClass,
) -> jint {
    synth::get_global_max_polyphony() as jint
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeGetSampleRate(
    _env: JNIEnv,
    _class: JClass,
) -> jint {
    synth::get_global_sample_rate() as jint
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeGetActiveSoundFontPath(
    env: JNIEnv,
    _class: JClass,
) -> jstring {
    let sf_path = synth::get_global_soundfont_path();
    match env.new_string(&sf_path) {
        Ok(s) => s.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_example_midikaraokeplayer_desktop_bridge_DesktopRustBridge_nativeTriggerAudioPanic(
    _env: JNIEnv,
    _class: JClass,
) -> jboolean {
    if synth::trigger_audio_panic_global() { 1 } else { 0 }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::io::Cursor;

    #[test]
    fn test_validate_blob_bounds_valid() {
        assert!(validate_blob_bounds(0, 100, 1000).is_ok());
        assert!(validate_blob_bounds(500, 500, 1000).is_ok());
    }

    #[test]
    fn test_validate_blob_bounds_zero_length() {
        assert!(validate_blob_bounds(0, 0, 1000).is_err());
    }

    #[test]
    fn test_validate_blob_bounds_overflow() {
        assert!(validate_blob_bounds(u64::MAX - 10, 100, u64::MAX).is_err());
    }

    #[test]
    fn test_validate_blob_bounds_exceed_source() {
        assert!(validate_blob_bounds(500, 600, 1000).is_err());
    }

    #[test]
    fn test_read_bounded_midi_valid() {
        let valid_midi = b"MThd\x00\x00\x00\x06\x00\x00\x00\x01\x00\x60";
        let mut out = Vec::new();
        assert!(read_bounded_midi(&valid_midi[..], &mut out).is_ok());
        assert_eq!(out, valid_midi);
    }

    #[test]
    fn test_read_bounded_midi_corrupt() {
        let invalid = b"NOT_MIDI_DATA";
        let mut out = Vec::new();
        assert!(read_bounded_midi(&invalid[..], &mut out).is_err());
    }

    #[test]
    fn test_unpack_stream_into_uncompressed() {
        let valid_midi = b"MThd\x00\x00\x00\x06\x00\x00\x00\x01\x00\x60";
        let cursor = Cursor::new(valid_midi.to_vec());
        let mut out = Vec::new();
        assert!(unpack_stream_into(
            cursor,
            0,
            valid_midi.len() as u64,
            valid_midi.len() as u64,
            &mut out
        )
        .is_ok());
        assert_eq!(out, valid_midi);
    }

    #[test]
    fn test_unpack_stream_into_zlib() {
        use flate2::write::ZlibEncoder;
        use flate2::Compression;
        use std::io::Write;

        let valid_midi = b"MThd\x00\x00\x00\x06\x00\x00\x00\x01\x00\x60";
        let mut encoder = ZlibEncoder::new(Vec::new(), Compression::default());
        encoder.write_all(valid_midi).unwrap();
        let compressed = encoder.finish().unwrap();

        let cursor = Cursor::new(compressed.clone());
        let mut out = Vec::new();
        assert!(unpack_stream_into(
            cursor,
            0,
            compressed.len() as u64,
            compressed.len() as u64,
            &mut out
        )
        .is_ok());
        assert_eq!(out, valid_midi);
    }

    #[test]
    fn test_yin_pitch_detection_sine_wave_a4() {
        let sample_rate = 44100u32;
        let freq = 440.0f32; // A4 note (MIDI 69)
        let sample_count = 1024;
        let mut pcm = vec![0i16; sample_count];
        for (i, sample) in pcm.iter_mut().enumerate() {
            let t = i as f32 / sample_rate as f32;
            let sine = (2.0 * std::f32::consts::PI * freq * t).sin();
            *sample = (sine * 20000.0) as i16;
        }

        let result = detect_pitch_internal(&pcm, sample_count, sample_rate, 0.20, 0.01);
        assert!(result.is_some());
        let [detected_freq, midi_note, clarity, rms, _cents] = result.unwrap();

        assert!((detected_freq - 440.0).abs() < 5.0);
        assert_eq!(midi_note.round() as i32, 69);
        assert!(clarity > 0.85);
        assert!(rms > 0.1);
    }

    #[test]
    fn test_yin_pitch_detection_silence() {
        let sample_count = 1024;
        let pcm = vec![0i16; sample_count];
        let result = detect_pitch_internal(&pcm, sample_count, 44100, 0.15, 0.02);
        assert!(result.is_none());
    }

    #[test]
    fn test_android_pcm_render_hook_and_sequencer_controls() {
        // Minimal SMF Type 0 MIDI: 480 TPQ, 120 BPM (500ms per beat), Note On C4 at 0, Note Off C4 at 480 ticks (500ms)
        let sample_midi: &[u8] = &[
            0x4D, 0x54, 0x68, 0x64, // MThd
            0x00, 0x00, 0x00, 0x06, // header length
            0x00, 0x00, // format 0
            0x00, 0x01, // 1 track
            0x01, 0xE0, // 480 ticks per quarter
            0x4D, 0x54, 0x72, 0x6B, // MTrk
            0x00, 0x00, 0x00, 0x13, // length 19
            0x00, 0x90, 0x3C, 0x64, // Note On ch0 C4 vel 100
            0x83, 0x60, 0x80, 0x3C, 0x00, // Delta 480 (0x83 0x60), Note Off ch0 C4
            0x83, 0x60, 0x90, 0x40, 0x64, // Delta 480, Note On E4
            0x00, 0xFF, 0x2F, 0x00, // End of track
        ];

        assert!(synth::init_or_update_android_synth("", 48000));
        assert_eq!(synth::get_global_sample_rate(), 48000);
        assert!(sequencer::load_global_midi_bytes(sample_midi));
        assert!(sequencer::get_global_sequencer_duration_ms() >= 900);
        assert!(sequencer::set_global_transpose(2));
        assert!(sequencer::set_global_tempo_scale(1.1));
        assert!(sequencer::set_global_melody_guide_mode(-1, 1, 0.35));
        assert!(sequencer::play_global_sequencer());
        assert!(sequencer::is_global_sequencer_playing());

        let mut i16_buf = vec![0i16; 1024 * 2];
        let frames = render_android_audio_frames_into_slice(&mut i16_buf);
        assert_eq!(frames, 1024);
        assert!(sequencer::get_global_sequencer_position_ms() > 0);

        assert!(sequencer::seek_global_sequencer_ms(500));
        assert_eq!(sequencer::get_global_sequencer_position_ms(), 500);
        assert!(synth::trigger_audio_panic_global());
        assert!(sequencer::stop_global_sequencer());
        assert!(!sequencer::is_global_sequencer_playing());
    }

    #[test]
    fn test_android_polyphony_and_sample_rate_controls() {
        assert!(synth::init_or_update_android_synth("", 44100));
        assert_eq!(synth::get_global_sample_rate(), 44100);

        for voices in [32, 64, 128, 256] {
            assert!(synth::set_global_max_polyphony(voices));
            assert_eq!(synth::get_global_max_polyphony(), voices);
        }

        assert!(synth::ensure_global_synth_sample_rate(48000));
        assert_eq!(synth::get_global_sample_rate(), 48000);
        assert!(synth::ensure_global_synth_sample_rate(44100));
        assert_eq!(synth::get_global_sample_rate(), 44100);
    }
}


