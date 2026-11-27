use flate2::read::{DeflateDecoder, ZlibDecoder};
use jni::objects::JByteBuffer;
use jni::sys::{jbyteArray, jint};
use jni::JNIEnv;
use std::cell::RefCell;
use std::fs::File;
use std::io::{BufReader, BufWriter, Read, Seek, SeekFrom, Write};

/// Maximum compressed payload bytes accepted for a single song entry (8 MB).
pub(crate) const MAX_COMPRESSED_BYTES: u64 = 8 * 1024 * 1024;

/// Maximum decompressed MIDI/KAR output bytes allowed per song (4 MB).
/// Protects low-RAM Android 7.0 (Nougat) TV devices against zip bombs or corrupt streams.
pub(crate) const MAX_SONG_BYTES: u64 = 4 * 1024 * 1024;

/// Modest BufReader capacity (16 KB) for streaming `.blob` entries without large heap spikes.
pub(crate) const BLOB_READER_BUF_BYTES: usize = 16 * 1024;

thread_local! {
    /// Thread-local scratch buffer for unpack operations to avoid heap allocations.
    static SCRATCH_UNPACK: RefCell<Vec<u8>> = RefCell::new(Vec::with_capacity(128 * 1024));
}

/// Validates that `offset + len` does not overflow and fits within `source_len`.
#[inline]
pub(crate) fn validate_blob_bounds(
    offset: u64,
    len: u64,
    source_len: u64,
) -> Result<(), &'static str> {
    if len == 0 || len > MAX_COMPRESSED_BYTES {
        return Err("Invalid or excessive compressed_length");
    }
    let end = offset
        .checked_add(len)
        .ok_or("Blob offset + length overflow")?;
    if end > source_len {
        return Err("Blob offset + compressed_length exceeds file length");
    }
    Ok(())
}

/// Reads at most `MAX_SONG_BYTES` from `reader` into `out`, returning an error if the
/// decompressed stream exceeds `MAX_SONG_BYTES` or fails to produce a valid `"MThd"` header.
pub(crate) fn read_bounded_midi<R: Read>(reader: R, out: &mut Vec<u8>) -> Result<(), &'static str> {
    out.clear();
    let mut limited = reader.take(MAX_SONG_BYTES + 1);
    limited
        .read_to_end(out)
        .map_err(|_| "Decompression I/O error")?;
    if out.len() as u64 > MAX_SONG_BYTES {
        out.clear();
        return Err("Decompressed song exceeds MAX_SONG_BYTES cap");
    }
    if out.len() < 4 || &out[0..4] != b"MThd" {
        out.clear();
        return Err("Decompressed payload is not a valid MThd MIDI stream");
    }
    Ok(())
}

/// Streams directly from a seekable reader and decompresses only the song payload
/// into the reusable `out` buffer without loading the entire archive file into memory.
pub(crate) fn unpack_stream_into<R: Read + Seek>(
    mut reader: R,
    mut offset: u64,
    compressed_len: u64,
    source_len: u64,
    out: &mut Vec<u8>,
) -> Result<(), &'static str> {
    out.clear();
    validate_blob_bounds(offset, compressed_len, source_len)?;

    reader
        .seek(SeekFrom::Start(offset))
        .map_err(|_| "Failed to seek to song offset")?;

    let mut header = [0u8; 4];
    reader
        .read_exact(&mut header)
        .map_err(|_| "Failed to read 4-byte entry header")?;

    if &header == b"MKBL" {
        offset = offset
            .checked_add(6)
            .ok_or("Offset overflow after MKBL header")?;
        validate_blob_bounds(offset, compressed_len, source_len)?;
        reader
            .seek(SeekFrom::Start(offset))
            .map_err(|_| "Failed to seek past MKBL header")?;
        reader
            .read_exact(&mut header)
            .map_err(|_| "Failed to read entry header after MKBL")?;
    }

    reader
        .seek(SeekFrom::Start(offset))
        .map_err(|_| "Failed to rewind to payload start")?;

    if &header == b"MThd" {
        if compressed_len > MAX_SONG_BYTES {
            return Err("Uncompressed MIDI exceeds MAX_SONG_BYTES");
        }
        let chunk = reader.take(compressed_len);
        return read_bounded_midi(chunk, out);
    }

    if header[0] == 0x78 {
        {
            let chunk = reader.by_ref().take(compressed_len);
            let decoder = ZlibDecoder::new(chunk);
            if read_bounded_midi(decoder, out).is_ok() {
                return Ok(());
            }
        }

        if compressed_len > 2 {
            let deflate_offset = offset.checked_add(2).ok_or("Deflate offset overflow")?;
            let deflate_len = compressed_len - 2;
            validate_blob_bounds(deflate_offset, deflate_len, source_len)?;
            if reader.seek(SeekFrom::Start(deflate_offset)).is_ok() {
                let chunk = reader.take(deflate_len);
                let deflate_dec = DeflateDecoder::new(chunk);
                if read_bounded_midi(deflate_dec, out).is_ok() {
                    return Ok(());
                }
            }
        }
    }

    out.clear();
    Err("Unrecognized or corrupt compressed song stream")
}

pub(crate) fn unpack_to_jbyte_array<R: Read + Seek>(
    env: &JNIEnv,
    reader: R,
    offset: u64,
    compressed_len: u64,
    source_len: u64,
) -> jbyteArray {
    SCRATCH_UNPACK.with(|cell| {
        let mut scratch = match cell.try_borrow_mut() {
            Ok(b) => b,
            Err(_) => return std::ptr::null_mut(),
        };

        let result =
            match unpack_stream_into(reader, offset, compressed_len, source_len, &mut scratch) {
                Ok(()) => match env.byte_array_from_slice(&scratch) {
                    Ok(jarr) => jarr.into_raw(),
                    Err(_) => std::ptr::null_mut(),
                },
                Err(_) => std::ptr::null_mut(),
            };

        scratch.clear();
        if scratch.capacity() > 512 * 1024 {
            scratch.shrink_to(128 * 1024);
        }

        result
    })
}

pub(crate) fn unpack_to_direct_buffer<R: Read + Seek>(
    env: &JNIEnv,
    reader: R,
    offset: u64,
    compressed_len: u64,
    source_len: u64,
    out_buffer: &JByteBuffer,
) -> jint {
    let dst_ptr = match env.get_direct_buffer_address(out_buffer) {
        Ok(ptr) if !ptr.is_null() => ptr,
        _ => return -1,
    };
    let dst_cap = match env.get_direct_buffer_capacity(out_buffer) {
        Ok(cap) if cap > 0 => cap,
        _ => return -1,
    };

    SCRATCH_UNPACK.with(|cell| {
        let mut scratch = match cell.try_borrow_mut() {
            Ok(b) => b,
            Err(_) => return -1,
        };

        let written: jint =
            match unpack_stream_into(reader, offset, compressed_len, source_len, &mut scratch) {
                Ok(()) => {
                    let len = scratch.len();
                    if len == 0 || len > dst_cap || len > (i32::MAX as usize) {
                        -1
                    } else {
                        unsafe {
                            std::ptr::copy_nonoverlapping(scratch.as_ptr(), dst_ptr, len);
                        }
                        len as jint
                    }
                }
                Err(_) => -1,
            };

        scratch.clear();
        if scratch.capacity() > 512 * 1024 {
            scratch.shrink_to(128 * 1024);
        }

        written
    })
}

pub(crate) fn unpack_to_file_path<R: Read + Seek>(
    reader: R,
    offset: u64,
    compressed_len: u64,
    source_len: u64,
    output_path: &str,
) -> jint {
    SCRATCH_UNPACK.with(|cell| {
        let mut scratch = match cell.try_borrow_mut() {
            Ok(b) => b,
            Err(_) => return -1,
        };

        let written: jint =
            match unpack_stream_into(reader, offset, compressed_len, source_len, &mut scratch) {
                Ok(()) => {
                    let len = scratch.len();
                    if len == 0 || len > (i32::MAX as usize) {
                        -1
                    } else {
                        match File::create(output_path) {
                            Ok(out_file) => {
                                let mut writer =
                                    BufWriter::with_capacity(BLOB_READER_BUF_BYTES, out_file);
                                if writer.write_all(&scratch).is_ok() && writer.flush().is_ok() {
                                    len as jint
                                } else {
                                    -1
                                }
                            }
                            Err(_) => -1,
                        }
                    }
                }
                Err(_) => -1,
            };

        scratch.clear();
        if scratch.capacity() > 512 * 1024 {
            scratch.shrink_to(128 * 1024);
        }

        written
    })
}

#[inline]
pub(crate) fn resolve_local_fs_path(raw_path: &str) -> Result<&str, &'static str> {
    let trimmed = raw_path.trim();
    if trimmed.is_empty() {
        return Err("Empty file path");
    }
    if trimmed.starts_with("content://") {
        return Err("content:// URI cannot be opened via std::fs::File::open; use ContentResolver + extractSongFromBlobFd");
    }
    if let Some(stripped) = trimmed.strip_prefix("file://") {
        if stripped.is_empty() {
            return Err("Empty file:// path");
        }
        return Ok(stripped);
    }
    Ok(trimmed)
}

#[cfg(unix)]
pub(crate) fn with_borrowed_unix_fd<T, F>(
    raw_fd: jint,
    offset: u64,
    compressed_len: u64,
    fallback: T,
    op: F,
) -> T
where
    F: FnOnce(BufReader<&std::fs::File>, u64, u64, u64) -> T,
{
    use std::mem::ManuallyDrop;
    use std::os::unix::io::FromRawFd;

    let borrowed_file: ManuallyDrop<File> = unsafe { ManuallyDrop::new(File::from_raw_fd(raw_fd)) };
    let file_ref: &File = &borrowed_file;

    let file_len = match file_ref.metadata() {
        Ok(m) => m.len(),
        Err(_) => {
            let mut seek_ref = file_ref;
            match seek_ref.seek(SeekFrom::End(0)) {
                Ok(len) => len,
                Err(_) => return fallback,
            }
        }
    };

    if validate_blob_bounds(offset, compressed_len, file_len).is_err() {
        return fallback;
    }

    let reader = BufReader::with_capacity(BLOB_READER_BUF_BYTES, file_ref);
    op(reader, offset, compressed_len, file_len)
}

pub(crate) fn extract_zip_file_internal<F>(
    zip_path: &str,
    target_dir: &str,
    mut progress_cb: F,
) -> Result<u32, String>
where
    F: FnMut(&str, usize, u32),
{
    let file = File::open(zip_path).map_err(|e| format!("Failed to open zip file: {}", e))?;
    let reader = BufReader::with_capacity(128 * 1024, file);
    let mut archive =
        zip::ZipArchive::new(reader).map_err(|e| format!("Invalid zip archive: {}", e))?;

    let total_entries = archive.len().max(1);
    let target_path = std::path::Path::new(target_dir);
    if !target_path.exists() {
        let _ = std::fs::create_dir_all(target_path);
    }

    let mut extracted_count = 0;

    for i in 0..archive.len() {
        let mut zip_file = match archive.by_index(i) {
            Ok(f) => f,
            Err(_) => continue,
        };

        let raw_name = zip_file.name().replace('\\', "/");
        let entry_name = raw_name
            .trim_start_matches('/')
            .trim_start_matches("BosSing/")
            .trim_start_matches('/');

        if !entry_name.is_empty() && !entry_name.contains("..") {
            let out_file_path = target_path.join(entry_name);

            if zip_file.is_dir() || zip_file.name().ends_with('/') {
                let _ = std::fs::create_dir_all(&out_file_path);
            } else {
                if let Some(parent) = out_file_path.parent() {
                    if !parent.exists() {
                        let _ = std::fs::create_dir_all(parent);
                    }
                }

                if out_file_path.exists() {
                    let _ = std::fs::remove_file(&out_file_path);
                }

                if let Ok(out_file) = File::create(&out_file_path) {
                    let mut writer = BufWriter::with_capacity(128 * 1024, out_file);
                    let _ = std::io::copy(&mut zip_file, &mut writer);
                    let _ = writer.flush();
                }
            }
        }

        extracted_count += 1;
        let pct = ((extracted_count * 100) / total_entries) as u32;
        let display_name = if entry_name.is_empty() {
            &raw_name
        } else {
            entry_name
        };
        progress_cb(display_name, extracted_count, pct.min(100));
    }

    Ok(extracted_count as u32)
}
