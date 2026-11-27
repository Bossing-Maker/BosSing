package com.example.midikaraokeplayer.desktop.library

import com.example.midikaraokeplayer.desktop.model.DesktopSongItem
import java.io.File
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class SongbookGrouping {
    ALPHABETICAL,
    CATEGORY
}

/**
 * Printable & Digital HTML/TXT Songbook Exporter for :desktop.
 * Supports grouping alphabetically (A-Z / #) or by category (Popular, OPM, Rock, Hugot/Ballads, Party, Birit, Duets)
 * and serves both desktop file export and `/songbook` / `/api/songbook.html` HTTP endpoints.
 */
object SongbookExporter {

    private const val PRE_RENDER_CARD_THRESHOLD = 500

    data class ExportResult(
        val htmlFile: File,
        val textFile: File,
        val totalSongCount: Int
    )

    private val CATEGORY_SECTIONS: List<Pair<String, String>> = listOf(
        "popular" to "Popular Hits",
        "opm" to "OPM Classics",
        "rock90s" to "90s Rock & Alt",
        "hugot" to "Hugot & Ballads",
        "party" to "Party & Dance",
        "birit" to "Birit Anthems",
        "duet" to "Duets"
    )

    @Volatile
    private var cachedHtmlBytes: ByteArray? = null

    @Volatile
    private var cachedKey: String = ""

    fun invalidateCache() {
        cachedHtmlBytes = null
        cachedKey = ""
    }

    fun getDefaultExportDirectory(rootDir: File? = null): File {
        if (rootDir != null) {
            val dir = File(rootDir, "Songbook")
            if (dir.exists() || dir.mkdirs()) return dir
        }
        val userHome = System.getProperty("user.home") ?: ""
        if (userHome.isNotBlank()) {
            val docsDir = File(userHome, "Documents/BosSing/Songbook")
            if (docsDir.exists() || docsDir.mkdirs()) return docsDir
        }
        val localAppData = System.getenv("LOCALAPPDATA")
        val fallbackBase = if (!localAppData.isNullOrBlank()) {
            File(localAppData, "BosSingKaraokePC/Songbook")
        } else {
            File("Songbook")
        }
        fallbackBase.mkdirs()
        return fallbackBase
    }

    fun getOrGenerateHtmlSongbookBytes(
        songs: List<DesktopSongItem>,
        groupBy: SongbookGrouping = SongbookGrouping.ALPHABETICAL
    ): ByteArray {
        val key = "${groupBy.name}:${songs.size}:${songs.firstOrNull()?.songNumber ?: 0}:${songs.lastOrNull()?.songNumber ?: 0}"
        val cached = cachedHtmlBytes
        if (cached != null && cachedKey == key) {
            return cached
        }
        val html = generateHtmlSongbook(songs, groupBy)
        val bytes = html.toByteArray(StandardCharsets.UTF_8)
        cachedHtmlBytes = bytes
        cachedKey = key
        return bytes
    }

    fun exportSongbook(
        songs: List<DesktopSongItem>,
        targetDir: File = getDefaultExportDirectory(),
        groupBy: SongbookGrouping = SongbookGrouping.ALPHABETICAL
    ): Result<ExportResult> {
        return runCatching {
            if (!targetDir.exists()) {
                targetDir.mkdirs()
            }
            val cleanSongs = sanitizeAndSortSongs(songs)
            val htmlFile = File(targetDir, "BosSing_Songbook.html")
            val textFile = File(targetDir, "BosSing_Songbook.txt")

            htmlFile.writeBytes(getOrGenerateHtmlSongbookBytes(cleanSongs, groupBy))
            textFile.writeText(generateTextSongbook(cleanSongs, groupBy), StandardCharsets.UTF_8)

            ExportResult(
                htmlFile = htmlFile,
                textFile = textFile,
                totalSongCount = cleanSongs.size
            )
        }
    }

    fun generateTextSongbook(
        songs: List<DesktopSongItem>,
        groupBy: SongbookGrouping = SongbookGrouping.ALPHABETICAL
    ): String {
        val cleanSongs = sanitizeAndSortSongs(songs)
        val dateStr = SimpleDateFormat("MMMM dd, yyyy", Locale.US).format(Date())
        val sb = StringBuilder(cleanSongs.size * 64 + 256)
        sb.appendLine("==================================================================")
        sb.appendLine("BOS-SING KARAOKE OFFICIAL SONGBOOK ($dateStr)")
        sb.appendLine("Total Songs: ${cleanSongs.size} | Grouping: ${if (groupBy == SongbookGrouping.CATEGORY) "Category" else "A-Z"}")
        sb.appendLine("==================================================================")
        sb.appendLine()

        val groups = groupSongs(cleanSongs, groupBy)
        for ((sectionLabel, groupSongsList) in groups) {
            sb.appendLine("--- $sectionLabel (${groupSongsList.size}) ---")
            for (s in groupSongsList) {
                val numStr = s.songNumber.toString().padStart(6, '0')
                val artist = s.artist.ifBlank { "Popular Artist" }
                sb.appendLine("$numStr  ${s.title} - $artist")
            }
            sb.appendLine()
        }
        return sb.toString()
    }

    fun generateHtmlSongbook(
        songs: List<DesktopSongItem>,
        groupBy: SongbookGrouping = SongbookGrouping.ALPHABETICAL
    ): String {
        val cleanSongs = sanitizeAndSortSongs(songs)
        val dateStr = SimpleDateFormat("MMMM dd, yyyy", Locale.US).format(Date())
        val groups = groupSongs(cleanSongs, groupBy)

        val tabsHtml = StringBuilder()
        tabsHtml.append("""<a href="#" class="alpha-btn active" data-group="ALL" onclick="selectGroup('ALL', this); return false;">ALL</a>""")
        for ((label, _) in groups) {
            val safeLabel = escapeHtml(label)
            val jsLabel = escapeJs(label)
            tabsHtml.append("""<a href="#" class="alpha-btn" data-group="$safeLabel" onclick="selectGroup('$jsLabel', this); return false;">$safeLabel</a>""")
        }

        // Pre-render song cards directly into HTML for <= 500 songs so static HTML inspection and printing work immediately without JS.
        val preRenderedHtml = StringBuilder()
        if (cleanSongs.size <= PRE_RENDER_CARD_THRESHOLD) {
            if (cleanSongs.isEmpty()) {
                preRenderedHtml.append("""<div class="empty-state">No songs found in the catalog.</div>""")
            } else {
                for ((sectionLabel, list) in groups) {
                    val safeSection = escapeHtml(sectionLabel)
                    preRenderedHtml.append(
                        """<div class="letter-divider" data-section="$safeSection"><div class="letter-title-wrap"><div class="letter-badge">${escapeHtml(sectionLabel.take(2).uppercase())}</div><div class="letter-label">$safeSection</div></div><div class="letter-sub">${list.size} SONG${if (list.size == 1) "" else "S"}</div></div>"""
                    )
                    for (s in list) {
                        val numStr = s.songNumber.toString().padStart(6, '0')
                        val title = escapeHtml(s.title)
                        val artist = escapeHtml(s.artist.ifBlank { "Popular Artist" })
                        preRenderedHtml.append(
                            """<div class="song-card" data-section="$safeSection"><div class="col-num-badge">$numStr</div><div class="col-info"><div class="song-title">$title</div><div class="song-artist">$artist</div></div><div class="col-actions"><button class="btn-song-action btn-rsv" onclick="reserveSong(${s.songNumber})">RSV</button><button class="btn-song-action btn-play" onclick="playSong(${s.songNumber})">SING</button></div></div>"""
                        )
                    }
                }
            }
        }

        // Compact embedded JSON: [songNumber, "000101", "title", "artist", "sectionLabel"]
        val jsonBuffer = StringBuilder(cleanSongs.size * 64 + 16)
        jsonBuffer.append("[")
        var idx = 0
        for ((sectionLabel, list) in groups) {
            for (s in list) {
                if (idx > 0) jsonBuffer.append(",")
                val numStr = s.songNumber.toString().padStart(6, '0')
                val artist = s.artist.ifBlank { "Popular Artist" }
                jsonBuffer.append("[")
                    .append(s.songNumber).append(",\"")
                    .append(numStr).append("\",\"")
                    .append(escapeJson(s.title)).append("\",\"")
                    .append(escapeJson(artist)).append("\",\"")
                    .append(escapeJson(sectionLabel)).append("\"]")
                idx++
            }
        }
        jsonBuffer.append("]")

        val alphaActive = if (groupBy == SongbookGrouping.ALPHABETICAL) "active" else ""
        val catActive = if (groupBy == SongbookGrouping.CATEGORY) "active" else ""

        return """<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width, initial-scale=1.0">
  <title>BosSing Karaoke Official Songbook</title>
  <style>
    * { box-sizing: border-box; margin: 0; padding: 0; font-family: "Segoe UI", -apple-system, BlinkMacSystemFont, Roboto, Arial, sans-serif; }
    body { background-color: #080C16; color: #E8EDF5; padding-bottom: 60px; min-height: 100vh; }
    .header-banner {
      background: radial-gradient(circle at 50% 20%, #1A243F 0%, #0A0F1D 100%);
      border-bottom: 2px solid rgba(255, 215, 0, 0.45);
      padding: 12px 16px;
      text-align: center;
      box-shadow: 0 2px 15px rgba(0, 0, 0, 0.6);
    }
    .top-nav-bar {
      max-width: 1280px;
      margin: 0 auto 8px auto;
      display: flex;
      justify-content: space-between;
      align-items: center;
      flex-wrap: wrap;
      gap: 8px;
    }
    .btn-nav, .print-btn, .group-link {
      background: rgba(20, 30, 52, 0.85);
      color: #00F5A0;
      border: 1px solid rgba(0, 245, 160, 0.45);
      padding: 5px 12px;
      border-radius: 16px;
      font-size: 0.76rem;
      font-weight: 700;
      text-decoration: none;
      cursor: pointer;
      display: inline-flex;
      align-items: center;
      gap: 4px;
    }
    .print-btn { color: #FFD700; border-color: rgba(255, 215, 0, 0.5); background: rgba(255, 215, 0, 0.12); }
    .group-link { color: #9AA8BC; border-color: #2A3759; }
    .group-link.active { color: #080C16; background: #00F0FF; border-color: #00F0FF; }
    .header-banner h1 { font-size: 1.35rem; font-weight: 800; color: #FFD700; text-transform: uppercase; letter-spacing: 1px; margin-bottom: 2px; }
    .header-banner p { color: #8A98AC; font-size: 0.76rem; margin-bottom: 6px; }
    .header-count-badge {
      display: inline-block;
      background: rgba(255, 215, 0, 0.12);
      border: 1px solid rgba(255, 215, 0, 0.45);
      color: #FFD700;
      padding: 2px 10px;
      border-radius: 10px;
      font-weight: 700;
      font-size: 0.72rem;
    }
    .controls-wrapper { max-width: 1280px; margin: 14px auto 8px auto; padding: 0 16px; }
    .search-input {
      width: 100%;
      padding: 11px 16px;
      border-radius: 8px;
      border: 1.5px solid #00F0FF;
      background: #0E1528;
      color: #FFFFFF;
      font-size: 0.98rem;
      outline: none;
      margin-bottom: 10px;
    }
    .toolbar-row { display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 8px; }
    .stats-bar { font-size: 0.86rem; color: #9AA8BC; font-weight: 600; }
    .alpha-sticky-container { position: sticky; top: 0; z-index: 50; background: rgba(8, 12, 22, 0.96); border-bottom: 1px solid #1E2D4A; padding: 8px 0; }
    .alpha-scroll-row { max-width: 1280px; margin: 0 auto; display: flex; gap: 6px; overflow-x: auto; padding: 0 16px; }
    .alpha-btn {
      background: #0F172A;
      color: #8F9CAE;
      border: 1px solid #1E293F;
      border-radius: 6px;
      padding: 5px 11px;
      font-size: 0.80rem;
      font-weight: 800;
      text-decoration: none;
      white-space: nowrap;
    }
    .alpha-btn.active { background: #FFD700; color: #080C16; border-color: #FFD700; }
    .songbook-container { max-width: 1280px; margin: 12px auto 0 auto; padding: 0 16px; }
    .song-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(360px, 1fr)); gap: 8px; }
    .letter-divider {
      grid-column: 1 / -1;
      display: flex;
      align-items: center;
      justify-content: space-between;
      margin: 18px 0 6px 0;
      padding: 8px 14px;
      background: linear-gradient(90deg, #1A1333 0%, #28124C 50%, #0F172A 100%);
      border: 1px solid #FFD700;
      border-left: 5px solid #FFD700;
      border-radius: 6px;
    }
    .letter-title-wrap { display: flex; align-items: center; gap: 10px; }
    .letter-badge { background: #FFD700; color: #080C16; font-weight: 900; padding: 4px 8px; border-radius: 5px; font-size: 0.9rem; }
    .letter-label { font-size: 0.96rem; font-weight: 900; color: #FFD700; letter-spacing: 1px; text-transform: uppercase; }
    .letter-sub { font-size: 0.76rem; color: #00F0FF; font-weight: 700; }
    .song-card {
      background: #0E1528;
      border: 1px solid #1C2744;
      border-left: 3.5px solid #FFD700;
      border-radius: 6px;
      padding: 8px 12px;
      display: flex;
      align-items: center;
      gap: 10px;
    }
    .col-num-badge {
      background: #181402;
      color: #FFD700;
      border: 1.5px solid #FFD700;
      padding: 4px 8px;
      border-radius: 5px;
      font-family: monospace;
      font-size: 0.90rem;
      font-weight: 900;
      min-width: 72px;
      text-align: center;
    }
    .col-info { flex: 1; min-width: 0; }
    .song-title { font-size: 0.92rem; font-weight: 700; color: #FFFFFF; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
    .song-artist { font-size: 0.78rem; font-weight: 600; color: #00F0FF; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; margin-top: 1px; }
    .col-actions { display: flex; gap: 4px; }
    .btn-song-action { border: none; border-radius: 4px; font-size: 0.72rem; font-weight: 800; padding: 5px 8px; cursor: pointer; }
    .btn-rsv { background: #004D40; color: #00E676; border: 1px solid #00E676; }
    .btn-play { background: #C2185B; color: #FFFFFF; border: 1px solid #FF4081; }
    .empty-state { grid-column: 1 / -1; text-align: center; color: #8F9CAE; padding: 32px; }
    @media print {
      body { background: #FFF !important; color: #000 !important; padding: 0 !important; }
      .header-banner { background: #FFF !important; border-bottom: 2px solid #000 !important; box-shadow: none !important; }
      .header-banner h1, .header-banner p, .header-count-badge { color: #000 !important; border-color: #000 !important; }
      .top-nav-bar, .controls-wrapper, .alpha-sticky-container, .col-actions { display: none !important; }
      .song-grid { display: block !important; column-count: 3; column-gap: 12px; }
      .letter-divider { break-after: avoid; background: none !important; border: none !important; border-bottom: 1.5px solid #000 !important; }
      .letter-badge { background: #000 !important; color: #FFF !important; }
      .letter-label { color: #000 !important; }
      .letter-sub { display: none !important; }
      .song-card { break-inside: avoid; background: #FFF !important; border: none !important; border-bottom: 1px dotted #888 !important; border-radius: 0 !important; padding: 3px 0 !important; }
      .col-num-badge { background: none !important; color: #000 !important; border: 1px solid #000 !important; }
      .song-title, .song-artist { color: #000 !important; }
    }
  </style>
</head>
<body>
  <div class="header-banner">
    <div class="top-nav-bar">
      <a href="/" class="btn-nav">Web Remote</a>
      <div style="display:flex; gap:6px;">
        <a href="/songbook?group=alpha" class="group-link $alphaActive">Group: A-Z</a>
        <a href="/songbook?group=category" class="group-link $catActive">Group: Category</a>
      </div>
      <button class="print-btn" onclick="window.print()">Print Songbook</button>
    </div>
    <h1>BosSing Karaoke Official Songbook</h1>
    <p>Printable &amp; Digital Catalog • ${if (groupBy == SongbookGrouping.CATEGORY) "Grouped by Category" else "Alphabetical A-Z"} • $dateStr</p>
    <div class="header-count-badge">${cleanSongs.size} SONGS AVAILABLE</div>
  </div>

  <div class="controls-wrapper">
    <input type="text" class="search-input" id="searchBox" placeholder="Filter songbook by title, artist, or song number..." oninput="applyFilter()">
    <div class="toolbar-row">
      <div class="stats-bar" id="matchCount">Showing ${cleanSongs.size} songs</div>
    </div>
  </div>

  <div class="alpha-sticky-container">
    <div class="alpha-scroll-row">
      $tabsHtml
    </div>
  </div>

  <div class="songbook-container">
    <div class="song-grid" id="songGrid">
      $preRenderedHtml
    </div>
  </div>

  <script>
    const RAW_SONGS = $jsonBuffer;
    let activeGroup = 'ALL';
    const songGrid = document.getElementById('songGrid');
    const matchCount = document.getElementById('matchCount');
    const searchBox = document.getElementById('searchBox');
    const PRE_RENDERED = ${cleanSongs.size <= PRE_RENDER_CARD_THRESHOLD};

    function escapeHtml(str) {
      return String(str || '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
    }

    function renderList(items) {
      if (!items || items.length === 0) {
        songGrid.innerHTML = '<div class="empty-state">No songs match your filter.</div>';
        matchCount.innerText = 'Showing 0 songs';
        return;
      }
      const cap = Math.min(items.length, 600);
      let html = '';
      let lastSection = '';
      for (let i = 0; i < cap; i++) {
        const s = items[i];
        const sec = s[4] || '';
        if (sec !== lastSection) {
          lastSection = sec;
          html += '<div class="letter-divider"><div class="letter-title-wrap"><div class="letter-badge">' + escapeHtml(sec.slice(0, 2).toUpperCase()) + '</div><div class="letter-label">' + escapeHtml(sec) + '</div></div></div>';
        }
        html += '<div class="song-card"><div class="col-num-badge">' + s[1] + '</div><div class="col-info"><div class="song-title">' + escapeHtml(s[2]) + '</div><div class="song-artist">' + escapeHtml(s[3]) + '</div></div><div class="col-actions"><button class="btn-song-action btn-rsv" onclick="reserveSong(' + s[0] + ')">RSV</button><button class="btn-song-action btn-play" onclick="playSong(' + s[0] + ')">SING</button></div></div>';
      }
      songGrid.innerHTML = html;
      matchCount.innerText = 'Showing ' + items.length + ' song' + (items.length === 1 ? '' : 's') + (items.length > cap ? ' (first ' + cap + ' shown; refine search)' : '');
    }

    function selectGroup(grp, el) {
      activeGroup = grp;
      document.querySelectorAll('.alpha-btn').forEach(b => b.classList.remove('active'));
      if (el) el.classList.add('active');
      applyFilter();
    }

    function applyFilter() {
      const q = (searchBox.value || '').trim().toLowerCase();
      const filtered = RAW_SONGS.filter(s => {
        if (activeGroup !== 'ALL' && s[4] !== activeGroup) return false;
        if (!q) return true;
        return s[1].toLowerCase().includes(q) || s[2].toLowerCase().includes(q) || s[3].toLowerCase().includes(q);
      });
      renderList(filtered);
    }

    async function reserveSong(num) {
      try {
        await fetch('/api/reserve', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ songNumber: num })
        });
      } catch (e) {}
    }

    async function playSong(num) {
      try {
        await fetch('/api/play_now', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ songNumber: num })
        });
      } catch (e) {}
    }

    if (!PRE_RENDERED) {
      renderList(RAW_SONGS);
    }
  </script>
</body>
</html>"""
    }

    private fun sanitizeAndSortSongs(songs: List<DesktopSongItem>): List<DesktopSongItem> {
        return songs
            .filter {
                it.songNumber > 0 &&
                    !it.title.contains("BGV", ignoreCase = true) &&
                    !it.filePath.contains("/BGV/", ignoreCase = true) &&
                    !it.filePath.contains("\\BGV\\", ignoreCase = true)
            }
            .distinctBy { it.songNumber }
            .sortedWith(
                compareBy<DesktopSongItem, String>(String.CASE_INSENSITIVE_ORDER) { it.title }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.artist }
                    .thenBy { it.songNumber }
            )
    }

    private fun groupSongs(
        cleanSongs: List<DesktopSongItem>,
        groupBy: SongbookGrouping
    ): List<Pair<String, List<DesktopSongItem>>> {
        if (groupBy == SongbookGrouping.ALPHABETICAL) {
            val map = linkedMapOf<String, MutableList<DesktopSongItem>>()
            for (s in cleanSongs) {
                val first = s.title.trim().firstOrNull()?.uppercaseChar()
                val bucket = if (first != null && first in 'A'..'Z') first.toString() else "#"
                map.getOrPut(bucket) { mutableListOf() }.add(s)
            }
            return map.entries
                .sortedWith(compareBy<Map.Entry<String, MutableList<DesktopSongItem>>> { if (it.key == "#") 1 else 0 }.thenBy { it.key })
                .map { it.key to it.value }
        }

        val sections = linkedMapOf<String, MutableList<DesktopSongItem>>()
        val assigned = HashSet<Int>()
        for ((catKey, catLabel) in CATEGORY_SECTIONS) {
            val matched = cleanSongs.filter { s ->
                CategoryFilterMatchers.matchesCategory(catKey, s.title, s.artist)
            }
            if (matched.isNotEmpty()) {
                sections[catLabel] = matched.toMutableList()
                matched.forEach { assigned.add(it.songNumber) }
            }
        }
        val other = cleanSongs.filter { it.songNumber !in assigned }
        if (other.isNotEmpty()) {
            sections["Other Songs"] = other.toMutableList()
        }
        return sections.entries.map { it.key to it.value }
    }

    private fun escapeHtml(str: String): String {
        return str.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")
    }

    private fun escapeJs(str: String): String {
        return str.replace("\\", "\\\\")
            .replace("'", "\\'")
            .replace("\"", "\\\"")
    }

    private fun escapeJson(str: String): String {
        return str.replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", " ")
            .replace("\r", "")
            .replace("\t", " ")
    }
}
