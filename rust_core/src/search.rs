use jni::sys::jint;
use std::cell::RefCell;
use std::sync::RwLock;

pub(crate) const MAX_SEARCH_RESULTS_CAP: usize = 100;
pub(crate) const DEFAULT_SEARCH_RESULTS_CAP: usize = 50;

#[derive(Clone, Copy, Default)]
pub(crate) struct CompactEntry {
    pub(crate) song_id: i32,
    pub(crate) title_start: u32,
    pub(crate) title_len: u16,
    pub(crate) artist_start: u32,
    pub(crate) artist_len: u16,
    pub(crate) trigram_mask: u64,
}

pub(crate) struct CompactCatalog {
    pub(crate) entries: Vec<CompactEntry>,
    pub(crate) text_buffer: String,
    pub(crate) total_bytes_indexed: usize,
}

pub(crate) static CATALOG: RwLock<Option<CompactCatalog>> = RwLock::new(None);

thread_local! {
    static SCRATCH_QUERY: RefCell<String> = RefCell::new(String::with_capacity(128));
    static SCRATCH_SCORED: RefCell<Vec<(i32, i32)>> = RefCell::new(Vec::with_capacity(256));
}

fn append_normalized(input: &str, out: &mut String) {
    let mut last_was_space = false;
    for c in input.chars() {
        if c.is_ascii_alphanumeric() {
            out.push(c.to_ascii_lowercase());
            last_was_space = false;
        } else if c.is_alphanumeric() {
            for lower_c in c.to_lowercase() {
                out.push(lower_c);
            }
            last_was_space = false;
        } else if !last_was_space && !out.is_empty() {
            out.push(' ');
            last_was_space = true;
        }
    }
    if last_was_space && out.ends_with(' ') {
        out.pop();
    }
}

fn compute_trigram_mask(text: &[u8]) -> u64 {
    if text.len() < 3 {
        return 0;
    }
    let mut mask = 0u64;
    for window in text.windows(3) {
        let tri_val = ((window[0] as u32) << 10) ^ ((window[1] as u32) << 5) ^ (window[2] as u32);
        let bit_shift = tri_val % 64;
        mask |= 1u64 << bit_shift;
    }
    mask
}

fn levenshtein_distance(a: &[u8], b: &[u8], max_dist: usize) -> usize {
    if a == b {
        return 0;
    }
    if a.is_empty() {
        return b.len();
    }
    if b.is_empty() {
        return a.len();
    }
    if a.len().abs_diff(b.len()) > max_dist {
        return max_dist + 1;
    }

    let mut row = [0usize; 32];
    let len_b = b.len().min(31);
    for (j, item) in row.iter_mut().enumerate().take(len_b + 1) {
        *item = j;
    }

    for (i, &ca) in a.iter().enumerate().take(31) {
        let mut prev = row[0];
        row[0] = i + 1;
        let mut min_in_row = row[0];

        for (j, &cb) in b.iter().enumerate().take(len_b) {
            let old_row_j = row[j + 1];
            let cost = if ca == cb { 0 } else { 1 };
            let dist = (prev + cost).min(row[j] + 1).min(old_row_j + 1);
            prev = old_row_j;
            row[j + 1] = dist;
            if dist < min_in_row {
                min_in_row = dist;
            }
        }

        if min_in_row > max_dist {
            return max_dist + 1;
        }
    }

    row[len_b]
}

pub(crate) fn build_compact_catalog(bytes: &[u8]) -> Option<CompactCatalog> {
    if bytes.len() < 8 || &bytes[0..4] != b"SHUB" {
        return None;
    }

    let raw_song_count = u32::from_le_bytes([bytes[4], bytes[5], bytes[6], bytes[7]]) as usize;
    let record_size = 116usize;
    let max_possible_records = (bytes.len() - 8) / record_size;
    let song_count = raw_song_count.min(max_possible_records);

    let mut entries = Vec::with_capacity(song_count);
    let mut text_buffer = String::with_capacity(song_count * 40);

    let mut pos = 8usize;
    for _ in 0..song_count {
        if pos + record_size > bytes.len() {
            break;
        }

        let song_id =
            i32::from_le_bytes([bytes[pos], bytes[pos + 1], bytes[pos + 2], bytes[pos + 3]]);

        let title_slice = &bytes[pos + 4..pos + 56];
        let artist_slice = &bytes[pos + 56..pos + 108];

        let title_end = title_slice
            .iter()
            .position(|&b| b == 0)
            .unwrap_or(title_slice.len());
        let artist_end = artist_slice
            .iter()
            .position(|&b| b == 0)
            .unwrap_or(artist_slice.len());

        let title_raw = String::from_utf8_lossy(&title_slice[..title_end]);
        let artist_raw = String::from_utf8_lossy(&artist_slice[..artist_end]);

        let title_start = text_buffer.len() as u32;
        append_normalized(&title_raw, &mut text_buffer);
        let title_len = (text_buffer.len() as u32 - title_start).min(u16::MAX as u32) as u16;

        let artist_start = text_buffer.len() as u32;
        append_normalized(&artist_raw, &mut text_buffer);
        let artist_len = (text_buffer.len() as u32 - artist_start).min(u16::MAX as u32) as u16;

        let t_bytes = &text_buffer.as_bytes()
            [title_start as usize..(title_start as usize + title_len as usize)];
        let a_bytes = &text_buffer.as_bytes()
            [artist_start as usize..(artist_start as usize + artist_len as usize)];
        let trigram_mask = compute_trigram_mask(t_bytes) | compute_trigram_mask(a_bytes);

        entries.push(CompactEntry {
            song_id,
            title_start,
            title_len,
            artist_start,
            artist_len,
            trigram_mask,
        });

        pos += record_size;
    }

    entries.shrink_to_fit();
    text_buffer.shrink_to_fit();

    let total_bytes =
        entries.capacity() * std::mem::size_of::<CompactEntry>() + text_buffer.capacity();

    Some(CompactCatalog {
        entries,
        text_buffer,
        total_bytes_indexed: total_bytes,
    })
}

#[inline]
fn format_id_stack(song_id: i32, buf: &mut [u8; 16]) -> &[u8] {
    if song_id <= 0 {
        if song_id == 0 {
            buf[15] = b'0';
            return &buf[15..16];
        }
        return &[];
    }
    let mut n = song_id as u32;
    let mut pos = 16usize;
    while n > 0 && pos > 0 {
        pos -= 1;
        buf[pos] = b'0' + (n % 10) as u8;
        n /= 10;
    }
    &buf[pos..16]
}

#[inline]
fn bytes_contains(haystack: &[u8], needle: &[u8]) -> bool {
    if needle.is_empty() {
        return true;
    }
    if needle.len() > haystack.len() {
        return false;
    }
    haystack.windows(needle.len()).any(|w| w == needle)
}

fn find_word_boundary_or_substr(candidate: &str, query: &str) -> (bool, bool) {
    if let Some(pos) = candidate.find(query) {
        let is_at_boundary =
            pos == 0 || candidate.as_bytes().get(pos - 1).is_none_or(|&b| b == b' ');
        (is_at_boundary, true)
    } else {
        (false, false)
    }
}

fn get_token_aliases(token: &str) -> &'static [&'static str] {
    match token {
        "sa" => &["sayo", "sya"],
        "sayo" => &["sa", "yo"],
        "ako" => &["ko"],
        "ko" => &["ako"],
        "mo" => &["mo'y"],
        "na" => &["nba", "ng"],
        "ng" => &["nang"],
        "nang" => &["ng"],
        "love" => &["luving", "luv"],
        "don't" => &["dont"],
        "dont" => &["don't"],
        "can't" => &["cant"],
        "cant" => &["can't"],
        "you" => &["u"],
        "u" => &["you"],
        "you're" => &["youre", "ur"],
        "youre" => &["you're", "ur"],
        "im" => &["i'm"],
        "i'm" => &["im"],
        _ => &[],
    }
}

fn score_match(candidate: &str, query: &str) -> i32 {
    if candidate.is_empty() || query.is_empty() {
        return 0;
    }
    if candidate == query {
        return 1000;
    }
    if candidate.starts_with(query) {
        return 800;
    }
    let (is_boundary, contains) = find_word_boundary_or_substr(candidate, query);
    if is_boundary {
        return 600;
    }
    if contains {
        return 400;
    }

    if query.len() >= 4 {
        let max_err = if query.len() <= 5 { 1 } else { 2 };
        let c_bytes = candidate.as_bytes();
        let q_bytes = query.as_bytes();

        let dist = levenshtein_distance(c_bytes, q_bytes, max_err);
        if dist <= max_err {
            return 250 - (dist as i32 * 50);
        }

        for word in candidate.split_whitespace() {
            if word.len() >= 3 {
                let w_dist = levenshtein_distance(word.as_bytes(), q_bytes, max_err);
                if w_dist <= max_err {
                    return 200 - (w_dist as i32 * 40);
                }
            }
        }
    }

    0
}

fn score_token_with_aliases(text: &str, token: &str) -> i32 {
    let direct = score_match(text, token);
    if direct > 0 {
        return direct;
    }

    let aliases = get_token_aliases(token);
    let mut best_alias_score = 0;
    for &alias in aliases {
        let s = score_match(text, alias);
        if s > best_alias_score {
            best_alias_score = s;
        }
    }

    if best_alias_score > 0 {
        (best_alias_score * 85) / 100
    } else {
        0
    }
}

#[inline]
fn push_top_k(scored: &mut Vec<(i32, i32)>, limit: usize, song_id: i32, score: i32) {
    if limit == 0 {
        return;
    }
    if scored.len() == limit {
        if let Some(&(_, worst_score)) = scored.last() {
            if score <= worst_score {
                return;
            }
        }
        scored.pop();
    }
    let pos = scored.partition_point(|&(_, s)| s >= score);
    scored.insert(pos, (song_id, score));
}

pub(crate) fn search_catalog_internal(raw_q: &str, max_results: jint) -> Option<Vec<i32>> {
    let lock = CATALOG.read().ok()?;
    let catalog = lock.as_ref()?;

    let limit = if max_results <= 0 {
        DEFAULT_SEARCH_RESULTS_CAP
    } else {
        (max_results as usize).min(MAX_SEARCH_RESULTS_CAP)
    };

    let raw_q_bytes = raw_q.as_bytes();
    let is_numeric = !raw_q_bytes.is_empty() && raw_q_bytes.iter().all(|b| b.is_ascii_digit());
    let numeric_id: Option<i32> = if is_numeric {
        raw_q.parse::<i32>().ok()
    } else {
        None
    };

    let top_ids = SCRATCH_QUERY.with(|sq| {
        let mut norm_q = match sq.try_borrow_mut() {
            Ok(b) => b,
            Err(_) => return Vec::new(),
        };
        norm_q.clear();
        append_normalized(raw_q, &mut norm_q);
        if norm_q.is_empty() {
            return Vec::new();
        }

        let mut q_tokens: [&str; 12] = [""; 12];
        let mut token_count = 0usize;
        for tok in norm_q.split_whitespace() {
            if token_count < q_tokens.len() {
                q_tokens[token_count] = tok;
                token_count += 1;
            }
        }
        let is_multi = token_count > 1;

        let mut query_trigram_mask = 0u64;
        for &tok in &q_tokens[..token_count] {
            if tok.len() >= 3 {
                query_trigram_mask |= compute_trigram_mask(tok.as_bytes());
            }
        }

        let min_threshold = match norm_q.len() {
            1..=2 => 500,
            3 => 140,
            _ => 120,
        };

        SCRATCH_SCORED.with(|ss| {
            let mut scored = match ss.try_borrow_mut() {
                Ok(b) => b,
                Err(_) => return Vec::new(),
            };
            scored.clear();

            let mut id_stack_buf = [0u8; 16];
            let text_len = catalog.text_buffer.len();

            for entry in &catalog.entries {
                if !is_numeric
                    && query_trigram_mask != 0
                    && (entry.trigram_mask & query_trigram_mask) != query_trigram_mask
                    && !(token_count == 1 && q_tokens[0].len() >= 4)
                {
                    continue;
                }

                if let Some(target_num) = numeric_id {
                    if entry.song_id == target_num {
                        push_top_k(&mut scored, limit, entry.song_id, 2000);
                        continue;
                    }
                }

                if is_numeric {
                    let id_digits = format_id_stack(entry.song_id, &mut id_stack_buf);
                    if id_digits.starts_with(raw_q_bytes) {
                        push_top_k(&mut scored, limit, entry.song_id, 1500);
                        continue;
                    } else if bytes_contains(id_digits, raw_q_bytes) {
                        push_top_k(&mut scored, limit, entry.song_id, 700);
                        continue;
                    }
                }

                let t_start = entry.title_start as usize;
                let t_end = t_start.saturating_add(entry.title_len as usize);
                let a_start = entry.artist_start as usize;
                let a_end = a_start.saturating_add(entry.artist_len as usize);
                if t_end > text_len || a_end > text_len {
                    continue;
                }

                let title = &catalog.text_buffer[t_start..t_end];
                let artist = &catalog.text_buffer[a_start..a_end];

                let mut item_score = 0;

                if is_multi {
                    let mut match_all = true;
                    let mut token_score = 0;
                    for &t in &q_tokens[..token_count] {
                        let st = score_token_with_aliases(title, t);
                        let sa = score_token_with_aliases(artist, t);
                        let max_s = st.max(sa);
                        if max_s == 0 {
                            match_all = false;
                            break;
                        }
                        token_score += max_s;
                    }
                    if match_all {
                        item_score = token_score / (token_count as i32);
                    }
                } else {
                    let title_s = score_token_with_aliases(title, &norm_q);
                    let artist_s = score_token_with_aliases(artist, &norm_q);
                    item_score = (title_s * 12 / 10).max(artist_s);
                }

                if item_score >= min_threshold {
                    push_top_k(&mut scored, limit, entry.song_id, item_score);
                }
            }

            let out: Vec<i32> = scored.iter().map(|&(id, _)| id).collect();
            scored.clear();
            if scored.capacity() > 512 {
                scored.shrink_to(256);
            }
            out
        })
    });

    Some(top_ids)
}
