package com.example.midikaraokeplayer.desktop.server

import com.example.midikaraokeplayer.desktop.library.CategoryFilterMatchers
import com.example.midikaraokeplayer.desktop.library.DesktopBlobSongLibraryRepository
import com.example.midikaraokeplayer.desktop.library.SongbookExporter
import com.example.midikaraokeplayer.desktop.library.SongbookGrouping
import com.example.midikaraokeplayer.desktop.lyrics.LyricSentenceCaseFormatter
import com.example.midikaraokeplayer.desktop.model.DesktopBattleHelper
import com.example.midikaraokeplayer.desktop.model.DesktopHallOfFameManager
import com.example.midikaraokeplayer.desktop.model.DesktopLiveGreeting
import com.example.midikaraokeplayer.desktop.model.DesktopLiveGreetingType
import com.example.midikaraokeplayer.desktop.model.DesktopLiveReaction
import com.example.midikaraokeplayer.desktop.model.DesktopLiveReactionType
import com.example.midikaraokeplayer.desktop.model.DesktopPartyGameMode
import com.example.midikaraokeplayer.desktop.model.DesktopRouletteDare
import com.example.midikaraokeplayer.desktop.model.DesktopRouletteEngine
import com.example.midikaraokeplayer.desktop.model.DesktopRouletteSpinResult
import com.example.midikaraokeplayer.desktop.model.DesktopSongIntroTimingHelper
import com.example.midikaraokeplayer.desktop.model.DesktopSongItem
import com.example.midikaraokeplayer.desktop.model.DesktopStageSettings
import com.example.midikaraokeplayer.desktop.model.DesktopUpNextHelper
import com.example.midikaraokeplayer.desktop.model.QueuedSong
import com.example.midikaraokeplayer.desktop.player.DesktopMidiPlayer
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import org.json.JSONArray
import org.json.JSONObject
import java.io.*
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Desktop PC / Laptop Web Remote Server.
 * Serves the mobile-optimized BosSing Smartphone Web Remote on port 8080.
 * Guests connect via PC local Wi-Fi / LAN IP to search songs, reserve, control deck, and cheer.
 */
class DesktopKaraokeHttpServer(
    val port: Int = 8080,
    private val repository: DesktopBlobSongLibraryRepository,
    private val midiPlayer: DesktopMidiPlayer
) {
    data class NetworkInterfaceCandidate(
        val name: String,
        val displayName: String,
        val ipAddress: String,
        val isUp: Boolean,
        val isLoopback: Boolean,
        val isPointToPoint: Boolean = false
    )

    data class GuestPresenceSession(
        val clientId: String,
        @Volatile var currentSingerTag: String = "",
        @Volatile var avatar: String = "🎤",
        @Volatile var lastActiveMs: Long = System.currentTimeMillis(),
        val clientIp: String = ""
    )

    data class DesktopRouletteSnapshot(
        val isOpen: Boolean = false,
        val mode: DesktopPartyGameMode = DesktopPartyGameMode.ALL,
        val isSpinning: Boolean = false,
        val lastResult: DesktopRouletteSpinResult? = null
    )

    companion object {
        const val MAX_REQUEST_BODY_BYTES = 2 * 1024 * 1024 // 2 MB safety cap
        const val REACTION_RATE_WINDOW_MS = 2000L
        const val REACTION_RATE_MAX_BURST = 10
        const val REACTION_COMBO_WINDOW_MS = 3500L
        const val REACTION_TTL_MS = 3200L
        const val PRESENCE_ONLINE_WINDOW_MS = 20_000L
        const val PRESENCE_RETENTION_WINDOW_MS = 60_000L

        private val VIRTUAL_ADAPTER_KEYWORDS = listOf(
            "vethernet", "hyper-v", "wsl", "docker", "vmware", "virtualbox", "vbox",
            "virbr", "tap", "tun", "wg", "wireguard", "tailscale", "zerotier",
            "hamachi", "openvpn", "teredo", "isatap", "bluetooth", "npcap",
            "loopback", "virtual", "km-test", "pseudo"
        )

        fun isVirtualOrIgnoredInterface(name: String, displayName: String): Boolean {
            val combined = "$name $displayName".lowercase(Locale.US)
            if (combined.startsWith("br-") || combined.contains(" br-")) return true
            return VIRTUAL_ADAPTER_KEYWORDS.any { kw -> combined.contains(kw) }
        }

        fun selectPreferredLanIpv4(candidates: List<NetworkInterfaceCandidate>): String {
            val validNonLoopback = candidates.filter { c ->
                c.isUp &&
                    !c.isLoopback &&
                    !c.isPointToPoint &&
                    !c.ipAddress.contains(":") &&
                    !c.ipAddress.startsWith("127.") &&
                    !c.ipAddress.startsWith("169.254.") &&
                    c.ipAddress != "0.0.0.0" &&
                    c.ipAddress.isNotBlank()
            }
            if (validNonLoopback.isEmpty()) return "127.0.0.1"

            val physical = validNonLoopback.filterNot { isVirtualOrIgnoredInterface(it.name, it.displayName) }
            val pool = if (physical.isNotEmpty()) physical else validNonLoopback

            fun scoreCandidate(c: NetworkInterfaceCandidate): Int {
                var score = 0
                val ip = c.ipAddress
                if (ip.startsWith("192.168.")) score += 100
                else if (ip.startsWith("10.")) score += 80
                else if (isRfc1918ClassB(ip)) score += 70

                val label = "${c.name} ${c.displayName}".lowercase(Locale.US)
                if (label.contains("wi-fi") || label.contains("wifi") || label.contains("wlan")) score += 30
                else if (label.contains("ethernet") || label.startsWith("eth") || label.startsWith("en")) score += 25
                return score
            }

            return pool.maxByOrNull { scoreCandidate(it) }?.ipAddress ?: "127.0.0.1"
        }

        private fun isRfc1918ClassB(ip: String): Boolean {
            val parts = ip.split(".")
            if (parts.size != 4) return false
            val first = parts[0].toIntOrNull() ?: return false
            val second = parts[1].toIntOrNull() ?: return false
            return first == 172 && second in 16..31
        }

        private fun createBoundedThreadPool(): ThreadPoolExecutor {
            val pool = ThreadPoolExecutor(
                4, // Core pool size
                16, // Maximum worker threads
                30L, TimeUnit.SECONDS,
                LinkedBlockingQueue<Runnable>(100), // Bounded request queue capacity
                ThreadPoolExecutor.CallerRunsPolicy() // Safe rejection strategy: caller thread handles task if saturated
            )
            pool.allowCoreThreadTimeOut(true)
            return pool
        }
    }

    val isRunning = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var threadPool: ThreadPoolExecutor = createBoundedThreadPool()
    var activePort: Int = port
        private set

    val serverSessionId: String = UUID.randomUUID().toString()
    val reservationQueue = Collections.synchronizedList(mutableListOf<QueuedSong>())
    val checkedInSingers = Collections.synchronizedSet(LinkedHashSet<String>())
    val checkedInAvatars = ConcurrentHashMap<String, String>()
    val guestDeviceSessions = ConcurrentHashMap<String, Long>()
    val guestPresenceSessions = ConcurrentHashMap<String, GuestPresenceSession>()

    val liveReactionsQueue = Collections.synchronizedList(mutableListOf<DesktopLiveReaction>())
    private val reactionRateTimestamps = ConcurrentHashMap<String, ArrayDeque<Long>>()
    @Volatile
    var reactionComboCount: Int = 0
        private set
    @Volatile
    private var lastReactionTimestampMs: Long = 0L

    val liveGreetingsQueue = Collections.synchronizedList(mutableListOf<DesktopLiveGreeting>())
    @Volatile
    private var activeGreeting: DesktopLiveGreeting? = null
    @Volatile
    private var activeGreetingStartMs: Long = 0L

    @Volatile
    private var cachedLocalIp: String? = null

    var onCycleBgvRequested: (() -> String)? = null
    var onGetCurrentBgvName: (() -> String)? = null
    var onPlaySongDirect: ((DesktopSongItem) -> Boolean)? = null
    var onPlaySongWithSinger: ((DesktopSongItem, String?) -> Boolean)? = null
    var onPlayTrackWithDetails: ((DesktopSongItem, String?, String?, String?, DesktopRouletteDare?) -> Boolean)? = null
    var onGetStageSettings: (() -> DesktopStageSettings)? = null
    var onUpdateStageSettings: (((DesktopStageSettings) -> DesktopStageSettings) -> Unit)? = null
    var onReactionReceived: ((DesktopLiveReaction, Int) -> Unit)? = null
    var onGreetingReceived: ((DesktopLiveGreeting) -> Unit)? = null

    @Volatile
    var fallbackRouletteOpen: Boolean = false
    @Volatile
    var fallbackRouletteMode: DesktopPartyGameMode = DesktopPartyGameMode.ALL
    @Volatile
    var fallbackLastRouletteResult: DesktopRouletteSpinResult? = null

    var onGetRouletteSnapshot: (() -> DesktopRouletteSnapshot)? = null
    var onRouletteAction: ((action: String, mode: DesktopPartyGameMode?) -> DesktopRouletteSnapshot)? = null
    var onRouletteSpin: ((mode: DesktopPartyGameMode?, dareTitle: String?, darePenalty: String?, targetScore: Int?) -> DesktopRouletteSpinResult?)? = null

    val localIpAddress: String
        get() = cachedLocalIp ?: refreshNetworkIp()

    val serverUrl: String
        get() = "http://$localIpAddress:$activePort"

    fun refreshNetworkIp(): String {
        val detected = detectLocalIpAddress()
        cachedLocalIp = detected
        return detected
    }

    fun getConnectedGuestCount(windowMs: Long = 30_000L): Int {
        val cutoff = System.currentTimeMillis() - windowMs
        guestDeviceSessions.entries.removeIf { it.value < cutoff }
        guestPresenceSessions.entries.removeIf { it.value.lastActiveMs < cutoff }
        return maxOf(guestPresenceSessions.size, guestDeviceSessions.size)
    }

    fun getActiveLiveReactions(nowMs: Long = System.currentTimeMillis()): Pair<List<DesktopLiveReaction>, Int> {
        val snapshot = synchronized(liveReactionsQueue) {
            liveReactionsQueue.removeIf { (nowMs - it.timestampMs) > REACTION_TTL_MS }
            liveReactionsQueue.toList()
        }
        val combo = if (lastReactionTimestampMs > 0L && (nowMs - lastReactionTimestampMs) <= REACTION_COMBO_WINDOW_MS) {
            reactionComboCount
        } else {
            reactionComboCount = 0
            0
        }
        return snapshot to combo
    }

    fun getActiveGreetingState(nowMs: Long = System.currentTimeMillis()): Pair<DesktopLiveGreeting?, List<DesktopLiveGreeting>> {
        synchronized(liveGreetingsQueue) {
            val current = activeGreeting
            if (current != null && (nowMs - activeGreetingStartMs) >= current.durationMs) {
                activeGreeting = null
            }
            if (activeGreeting == null && liveGreetingsQueue.isNotEmpty()) {
                activeGreeting = liveGreetingsQueue.removeAt(0)
                activeGreetingStartMs = nowMs
            }
            return activeGreeting to liveGreetingsQueue.toList()
        }
    }

    fun start(): Result<String> {
        if (isRunning.get()) return Result.success(serverUrl)

        return runCatching {
            var created: ServerSocket? = null
            if (port == 0) {
                created = ServerSocket(0, 50, InetAddress.getByName("0.0.0.0"))
                activePort = created.localPort
            } else {
                var currentPort = port
                for (offset in 0..10) {
                    try {
                        created = ServerSocket(currentPort, 50, InetAddress.getByName("0.0.0.0"))
                        activePort = created.localPort
                        break
                    } catch (_: Exception) {
                        currentPort++
                    }
                }
            }

            serverSocket = created ?: throw IllegalStateException("Could not bind HTTP server to port $port..${port + 5}")
            isRunning.set(true)
            if (threadPool.isShutdown || threadPool.isTerminated) {
                threadPool = createBoundedThreadPool()
            }

            threadPool.execute {
                while (isRunning.get()) {
                    try {
                        val client = serverSocket?.accept() ?: break
                        threadPool.execute {
                            try {
                                handleClient(client)
                            } catch (_: Throwable) {}
                        }
                    } catch (_: Exception) {
                        if (!isRunning.get()) break
                    }
                }
            }

            println("BosSing Desktop Web Remote live at $serverUrl")
            serverUrl
        }
    }

    fun stop() {
        isRunning.set(false)
        try { serverSocket?.close() } catch (_: Exception) {}
        serverSocket = null
        try {
            threadPool.shutdown()
            if (!threadPool.awaitTermination(2, TimeUnit.SECONDS)) {
                threadPool.shutdownNow()
            }
        } catch (_: Exception) {
            try { threadPool.shutdownNow() } catch (_: Exception) {}
        }
    }

    private fun handleClient(socket: Socket) {
        socket.use { client ->
            client.soTimeout = 8000
            val input = BufferedInputStream(client.getInputStream())
            val output = client.getOutputStream()

            val headerBytes = ByteArrayOutputStream()
            var prev1 = -1; var prev2 = -1; var prev3 = -1
            while (true) {
                val b = input.read()
                if (b == -1) break
                headerBytes.write(b)
                if (prev3 == '\r'.code && prev2 == '\n'.code && prev1 == '\r'.code && b == '\n'.code) break
                prev3 = prev2; prev2 = prev1; prev1 = b
            }
            if (headerBytes.size() == 0) return

            val headerText = headerBytes.toString(StandardCharsets.US_ASCII.name())
            val lines = headerText.split("\r\n")
            if (lines.isEmpty()) return

            val parts = lines[0].split(" ")
            if (parts.size < 2) return
            val method = parts[0]
            val fullPath = parts[1]

            var contentLength = 0
            for (i in 1 until lines.size) {
                if (lines[i].startsWith("Content-Length:", ignoreCase = true)) {
                    contentLength = lines[i].substringAfter(":").trim().toIntOrNull() ?: 0
                }
            }

            if (contentLength > MAX_REQUEST_BODY_BYTES) {
                writeResponse(output, "413 Payload Too Large", "text/plain", "Payload Too Large".toByteArray())
                return
            }

            val body = if (contentLength > 0) {
                val b = ByteArray(contentLength)
                var total = 0
                while (total < contentLength) {
                    val r = input.read(b, total, contentLength - total)
                    if (r == -1) break
                    total += r
                }
                String(b, 0, total, StandardCharsets.UTF_8)
            } else ""

            val path = fullPath.substringBefore("?")
            val query = fullPath.substringAfter("?", "")
            val clientIp = client.inetAddress?.hostAddress ?: "127.0.0.1"
            val queryClientId = extractQueryParam(query, "clientId").trim()
            val bodyClientId = if (body.startsWith("{")) {
                try { JSONObject(body).optString("clientId", "").trim() } catch (_: Exception) { "" }
            } else ""
            val resolvedClientId = bodyClientId.ifBlank { queryClientId }.ifBlank { clientIp }
            val querySinger = extractQueryParam(query, "singer").trim()
            val queryAvatar = extractQueryParam(query, "avatar").trim()
            recordGuestHeartbeat(resolvedClientId, clientIp, querySinger, queryAvatar)

            when {
                method == "OPTIONS" -> writeResponse(output, "204 No Content", "text/plain", ByteArray(0))
                path == "/" || path == "/index.html" -> serveRemoteHtml(output)
                path == "/stage" || path == "/stage.html" -> serveStageHtml(output)
                path == "/songbook" || path == "/songbook.html" || path == "/api/songbook.html" -> serveSongbook(output, query)
                path == "/api/status" || path == "/status" -> serveStatus(output)
                path == "/api/songs" -> serveSongs(output, query)
                path == "/api/songs/favorite" && method == "POST" -> handleToggleFavorite(output, body)
                path == "/api/songs/hide" && method == "POST" -> handleSetHidden(output, body)
                path == "/api/songs/metadata" && method == "POST" -> handleUpdateMetadata(output, body)
                path == "/api/songbook/export" && method == "POST" -> handleExportSongbook(output, body)
                path == "/api/lyrics" -> serveLyrics(output)
                path == "/api/leaderboard" -> serveLeaderboard(output)
                path == "/api/soundboard/list" -> serveSoundboardList(output)
                path == "/api/bgv" || path == "/bgv.mp4" -> serveBgvVideo(output)
                path == "/api/checkin" && method == "POST" -> handleCheckIn(output, body, clientIp, resolvedClientId)
                path == "/api/reaction" && method == "POST" -> handleReaction(output, body, resolvedClientId)
                path == "/api/greeting" && method == "POST" -> handleGreeting(output, body)
                path == "/api/rate" && method == "POST" -> handleRateSong(output, body, resolvedClientId)
                path == "/api/battle/vote" && method == "POST" -> handleBattleVote(output, body, resolvedClientId)
                path == "/api/roulette/spin" && (method == "GET" || method == "POST") -> handleRouletteSpin(output, query, body)
                path == "/api/reserve" && method == "POST" -> handleReserve(output, body)
                path == "/api/play_now" && method == "POST" -> handlePlayNow(output, body)
                path == "/api/control" && method == "POST" -> handleControl(output, body, resolvedClientId)
                (path == "/api/soundfx" || path == "/api/soundboard") && method == "POST" -> handleSoundFx(output, body)
                path == "/api/queue/remove" && method == "POST" -> handleQueueRemove(output, body)
                path == "/api/queue/move" && method == "POST" -> handleQueueMove(output, body)
                path == "/api/queue/clear" && method == "POST" -> handleQueueClear(output, body)
                path == "/api/admin/verify" && method == "POST" -> handleAdminVerify(output, body)
                path == "/api/qr" || path == "/api/qr.svg" -> serveQrSvg(output)
                else -> writeResponse(output, "404 Not Found", "text/plain", "Not Found".toByteArray())
            }
        }
    }

    private fun serveRemoteHtml(output: OutputStream) {
        val html = """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no, viewport-fit=cover">
  <title>BOS-SING KARAOKE PC — Mobile Remote 2.0</title>
  <style>
    :root {
      --bg: #080B12;
      --card-bg: #0E1320;
      --card-border: #23304A;
      --accent-blue: #00BFFF;
      --accent-green: #00F5A0;
      --accent-gold: #FFD700;
      --accent-red: #E53935;
      --text-dim: #8F9CAE;
    }
    * { box-sizing: border-box; margin: 0; padding: 0; -webkit-tap-highlight-color: transparent; }
    body { background: var(--bg); color: #E8EDF5; font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; padding-bottom: 76px; min-height: 100vh; overflow-x: hidden; }
    
    /* Top Header */
    header { background: rgba(8, 11, 18, 0.96); backdrop-filter: blur(12px); -webkit-backdrop-filter: blur(12px); border-bottom: 1.5px solid var(--card-border); padding: 10px 14px; position: sticky; top: 0; z-index: 100; }
    .brand { display: flex; align-items: center; justify-content: space-between; margin-bottom: 8px; }
    .logo { font-size: 1.12rem; font-weight: 900; color: var(--accent-blue); letter-spacing: 0.5px; }
    .logo span { color: var(--accent-gold); }
    .host-pill { background: #131A2C; border: 1px solid var(--accent-green); border-radius: 12px; padding: 3px 8px; font-size: 0.72rem; font-weight: 700; color: var(--accent-green); display: flex; align-items: center; gap: 4px; }
    .role-badge { background: #131A2C; border: 1px solid #455A64; border-radius: 12px; padding: 3px 9px; font-size: 0.72rem; font-weight: 800; color: #CFD8DC; cursor: pointer; display: flex; align-items: center; gap: 4px; }
    .role-badge.admin { border-color: var(--accent-gold); color: var(--accent-gold); background: rgba(255, 215, 0, 0.14); box-shadow: 0 0 10px rgba(255, 215, 0, 0.25); }
    .btn-locked { opacity: 0.6; border-style: dashed !important; }
    .modal-overlay { display: none; position: fixed; top: 0; left: 0; right: 0; bottom: 0; background: rgba(8, 11, 18, 0.88); backdrop-filter: blur(6px); -webkit-backdrop-filter: blur(6px); z-index: 250; padding: 14px; align-items: center; justify-content: center; }
    .modal-overlay.open { display: flex; }
    .modal-card { background: var(--card-bg); border: 1.5px solid var(--accent-gold); border-radius: 16px; width: 100%; max-width: 360px; overflow: hidden; box-shadow: 0 12px 32px rgba(0,0,0,0.8); }
    .modal-header { background: linear-gradient(90deg, #1F1808, #131A2C); border-bottom: 1px solid var(--accent-gold); padding: 12px 16px; display: flex; align-items: center; justify-content: space-between; }
    .modal-header h2 { font-size: 1rem; color: var(--accent-gold); }
    .btn-close { background: transparent; border: none; color: #FFF; font-size: 1.1rem; cursor: pointer; padding: 2px 6px; }
    .modal-body { padding: 16px; }
    .btn-admin-unlock { width: 100%; background: linear-gradient(135deg, #FFD700, #FF9100); color: #080B12; border: none; border-radius: 10px; padding: 11px; font-weight: 900; font-size: 0.88rem; cursor: pointer; }
    .btn-admin-logout { width: 100%; background: #26161C; color: #FF8A80; border: 1px solid rgba(229,57,53,0.5); border-radius: 10px; padding: 10px; font-weight: 800; font-size: 0.85rem; cursor: pointer; }
    .pulse-dot { width: 7px; height: 7px; background: var(--accent-green); border-radius: 50%; box-shadow: 0 0 8px var(--accent-green); }

    /* Now Playing Deck */
    .deck-card { background: var(--card-bg); border: 1.5px solid var(--card-border); border-radius: 12px; padding: 10px; margin: 0 auto; max-width: 580px; }
    .now-title { font-size: 0.98rem; font-weight: 800; color: #FFF; text-align: center; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
    .now-meta { font-size: 0.76rem; color: var(--text-dim); text-align: center; margin-top: 2px; }
    .progress-bar-bg { width: 100%; height: 5px; background: #182236; border-radius: 3px; margin: 8px 0; overflow: hidden; }
    .progress-bar-fill { height: 100%; background: linear-gradient(90deg, var(--accent-blue), var(--accent-green)); width: 0%; transition: width 0.3s; }
    .deck-controls { display: grid; grid-template-columns: repeat(4, 1fr); gap: 6px; }
    .btn-deck { background: #161D2E; border: 1px solid var(--accent-blue); color: var(--accent-blue); border-radius: 8px; padding: 7px 4px; font-weight: 800; font-size: 0.76rem; text-align: center; cursor: pointer; }
    .btn-deck:active { background: var(--accent-blue); color: #080B12; }
    .btn-stop { border-color: var(--accent-red); color: var(--accent-red); }
    .btn-stop:active { background: var(--accent-red); color: #FFF; }

    /* Content Area */
    .container { max-width: 580px; margin: 10px auto; padding: 0 10px; }
    .tab-content { display: none; }
    .tab-content.active { display: block; }

    /* Songbook & Search */
    .singer-bar { display: flex; align-items: center; gap: 8px; margin-bottom: 8px; background: var(--card-bg); border: 1px solid var(--card-border); border-radius: 8px; padding: 6px 10px; font-size: 0.8rem; }
    .singer-input { background: transparent; border: none; color: var(--accent-green); font-weight: 700; outline: none; flex: 1; font-size: 0.85rem; }
    .search-box { width: 100%; background: var(--card-bg); border: 1.5px solid var(--accent-blue); border-radius: 10px; padding: 10px 14px; color: #FFF; font-size: 15px; outline: none; margin-bottom: 8px; }
    .cat-chips-row { display: flex; gap: 6px; overflow-x: auto; padding-bottom: 6px; margin-bottom: 6px; scrollbar-width: none; }
    .cat-chips-row::-webkit-scrollbar { display: none; }
    .cat-chip { background: #141B2D; border: 1px solid #2A3B5E; color: #CBD5E1; border-radius: 14px; padding: 5px 10px; font-size: 0.72rem; font-weight: 800; white-space: nowrap; cursor: pointer; }
    .cat-chip.active { background: var(--accent-blue); color: #080B12; border-color: var(--accent-blue); }
    .alpha-strip { display: flex; gap: 4px; overflow-x: auto; padding-bottom: 8px; margin-bottom: 6px; scrollbar-width: none; }
    .alpha-strip::-webkit-scrollbar { display: none; }
    .alpha-chip { background: #0E1528; border: 1px solid #25334F; color: #9AA8BC; border-radius: 6px; padding: 4px 8px; font-size: 0.72rem; font-weight: 800; white-space: nowrap; cursor: pointer; }
    .alpha-chip.active { background: var(--accent-gold); color: #080B12; border-color: var(--accent-gold); }
    .btn-songbook-link { background: rgba(255,215,0,0.14); border: 1px solid rgba(255,215,0,0.55); color: var(--accent-gold); border-radius: 14px; padding: 4px 10px; font-size: 0.72rem; font-weight: 800; text-decoration: none; white-space: nowrap; }
    .song-card { background: var(--card-bg); border: 1px solid var(--card-border); border-radius: 10px; padding: 9px 12px; margin-bottom: 6px; display: flex; align-items: center; justify-content: space-between; gap: 8px; }
    .song-info { flex: 1; min-width: 0; }
    .song-num-pill { display: inline-block; background: #172138; color: var(--accent-green); font-family: "Courier New", monospace; font-size: 0.76rem; font-weight: 800; padding: 2px 6px; border-radius: 4px; margin-right: 6px; }
    .song-name { font-size: 0.88rem; font-weight: 700; color: #FFF; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
    .song-artist { font-size: 0.74rem; color: var(--text-dim); margin-top: 2px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
    .song-actions { display: flex; align-items: center; gap: 6px; }
    .btn-fav { background: transparent; border: none; font-size: 1.15rem; cursor: pointer; padding: 4px; color: #607D8B; }
    .btn-fav.active { color: #E91E63; }
    .btn-act { border: none; border-radius: 6px; padding: 6px 10px; font-size: 0.74rem; font-weight: 800; cursor: pointer; }
    .btn-act-rsv { background: var(--accent-green); color: #080B12; }
    .btn-act-play { background: var(--accent-blue); color: #080B12; }
    .btn-act:active { transform: scale(0.94); }

    /* Live Queue Tab */
    .queue-item { background: var(--card-bg); border: 1.5px solid var(--card-border); border-radius: 10px; padding: 10px 12px; margin-bottom: 8px; display: flex; align-items: center; justify-content: space-between; }
    .queue-rank { font-size: 1.15rem; font-weight: 900; color: var(--accent-gold); width: 28px; }
    .queue-meta { flex: 1; min-width: 0; margin: 0 8px; }
    .queue-singer { font-size: 0.7rem; color: var(--accent-green); font-weight: 700; }
    .btn-queue-ctrl { background: #161D2E; border: 1px solid var(--card-border); color: #FFF; border-radius: 6px; width: 28px; height: 28px; font-weight: 800; cursor: pointer; margin-left: 4px; }
    .btn-del { color: var(--accent-red); border-color: rgba(229,57,53,0.4); }

    /* DJ Soundboard Tab */
    .dj-grid { display: grid; grid-template-columns: repeat(2, 1fr); gap: 10px; margin-top: 6px; }
    .dj-pad { border-radius: 14px; padding: 20px 12px; text-align: center; cursor: pointer; border: 2px solid; font-weight: 900; font-size: 1rem; display: flex; flex-direction: column; align-items: center; gap: 8px; box-shadow: 0 4px 14px rgba(0,0,0,0.4); user-select: none; }
    .dj-pad:active { transform: scale(0.95); filter: brightness(1.3); }
    .dj-pad span { font-size: 2rem; }
    .pad-airhorn { background: #26110D; border-color: #FF5722; color: #FF7043; }
    .pad-applause { background: #26210A; border-color: #FFD700; color: #FFE082; }
    .pad-laugh { background: #221D0D; border-color: #FFC107; color: #FFE082; }
    .pad-buzzer { background: #260C14; border-color: #E91E63; color: #F48FB1; }
    .pad-fahhh { background: #1C0F2B; border-color: #9C27B0; color: #CE93D8; }
    .pad-buseng { background: #0A2229; border-color: #00BCD4; color: #80DEEA; }
    .pad-2beses { background: #0E1B2E; border-color: #2196F3; color: #90CAF9; }
    .pad-cheer { background: #0A261A; border-color: #00F5A0; color: #A7F3D0; }

    /* Teleprompter Tab */
    .tele-card { background: #000; border: 2px solid var(--accent-blue); border-radius: 16px; padding: 24px 14px; text-align: center; min-height: 300px; display: flex; flex-direction: column; justify-content: center; position: relative; overflow: hidden; }
    .tele-line-1 { font-size: 1.7rem; font-weight: 900; color: var(--accent-blue); position: relative; display: inline-block; margin-bottom: 14px; line-height: 1.3; }
    .tele-swept { position: absolute; top: 0; left: 0; color: var(--accent-gold); white-space: nowrap; overflow: hidden; width: 0%; text-shadow: 0 0 16px rgba(255,215,0,0.8); }
    .tele-line-2 { font-size: 1.2rem; font-weight: 700; color: var(--text-dim); }
    .tele-countdown { display: flex; justify-content: center; gap: 10px; margin-bottom: 16px; }
    .tele-ball { width: 40px; height: 40px; border-radius: 50%; background: #162035; color: #FFF; font-size: 1.2rem; font-weight: 900; display: flex; align-items: center; justify-content: center; border: 2px solid #23304A; }
    .tele-ball.active { background: var(--accent-gold); color: #080B12; border-color: #FFF; transform: scale(1.15); box-shadow: 0 0 18px var(--accent-gold); }

    /* Numpad Tab */
    .numpad-display { background: #000; border: 2px solid var(--accent-green); border-radius: 12px; padding: 12px; text-align: center; margin-bottom: 10px; }
    .numpad-digits { font-family: "Courier New", monospace; font-size: 2.2rem; font-weight: 900; color: var(--accent-green); letter-spacing: 4px; }
    .numpad-preview { font-size: 0.82rem; color: var(--accent-gold); min-height: 20px; margin-top: 4px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
    .numpad-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 8px; }
    .btn-key { background: #141A29; border: 1.5px solid var(--card-border); color: #FFF; border-radius: 10px; padding: 14px 0; font-size: 1.3rem; font-weight: 800; cursor: pointer; text-align: center; }
    .btn-key:active { background: var(--accent-blue); color: #080B12; }
    .btn-key-del { background: #26161C; border-color: rgba(229,57,53,0.5); color: #FF8A80; font-size: 0.95rem; }
    .btn-key-play { background: #0B2533; border-color: var(--accent-blue); color: var(--accent-blue); font-size: 0.95rem; }
    .btn-key-rsv { background: #0A2B1D; border-color: var(--accent-green); color: var(--accent-green); font-size: 0.95rem; }

    /* Bottom Navigation Bar */
    nav { position: fixed; bottom: 0; left: 0; width: 100%; background: rgba(8, 11, 18, 0.98); backdrop-filter: blur(14px); -webkit-backdrop-filter: blur(14px); border-top: 1.5px solid var(--card-border); display: flex; justify-content: space-around; padding: 6px 0; z-index: 100; }
    .nav-btn { background: transparent; border: none; color: var(--text-dim); display: flex; flex-direction: column; align-items: center; font-size: 0.68rem; font-weight: 700; gap: 3px; cursor: pointer; flex: 1; padding: 4px 0; position: relative; }
    .nav-btn span { font-size: 1.25rem; }
    .nav-btn.active { color: var(--accent-blue); }
    .badge-count { position: absolute; top: 1px; right: 18%; background: var(--accent-gold); color: #080B12; font-size: 0.65rem; font-weight: 900; border-radius: 10px; padding: 1px 5px; }

    /* Party Tab, Check-In Bar & Modals */
    .checkin-bar { display: flex; align-items: center; justify-content: space-between; gap: 8px; margin-bottom: 8px; background: linear-gradient(135deg, rgba(0,191,255,0.08), rgba(0,245,160,0.08)); border: 1.2px solid #2A3F66; border-radius: 10px; padding: 7px 10px; }
    .checkin-pill { display: flex; align-items: center; gap: 6px; font-size: 0.82rem; font-weight: 800; color: var(--accent-gold); cursor: pointer; }
    .checkin-actions { display: flex; align-items: center; gap: 5px; flex-wrap: wrap; }
    .btn-mini-pill { background: #162035; border: 1px solid var(--accent-blue); color: var(--accent-blue); border-radius: 8px; padding: 4px 8px; font-size: 0.72rem; font-weight: 800; cursor: pointer; }
    .btn-mini-pill.gold { border-color: var(--accent-gold); color: var(--accent-gold); }
    .btn-mini-pill.wheel { border-color: #E040FB; color: #F3B3FF; background: rgba(224,64,251,0.12); }
    .dare-banner { display:none; margin: 6px auto 0 auto; max-width: 580px; background: linear-gradient(90deg, rgba(255,82,82,0.18), rgba(255,145,0,0.14)); border: 1.5px solid #FF5252; border-radius: 10px; padding: 7px 10px; font-size: 0.76rem; color: #FFE5E5; }
    .battle-hype-deck { display:none; margin: 8px auto 0 auto; max-width: 580px; background: linear-gradient(135deg, rgba(0,245,255,0.10), rgba(255,23,68,0.10)); border: 1.5px solid #FF9100; border-radius: 12px; padding: 9px 10px; }
    .battle-score-row { display: flex; justify-content: space-between; align-items: center; font-size: 0.78rem; font-weight: 800; margin-bottom: 6px; }
    .battle-vote-btns { display: grid; grid-template-columns: 1fr 1fr; gap: 8px; }
    .btn-vote-p1 { background: rgba(0,245,255,0.16); border: 1.5px solid #00F5FF; color: #E0FCFF; border-radius: 8px; padding: 8px 6px; font-weight: 900; font-size: 0.78rem; cursor: pointer; }
    .btn-vote-p2 { background: rgba(255,23,68,0.16); border: 1.5px solid #FF5252; color: #FFE5EA; border-radius: 8px; padding: 8px 6px; font-weight: 900; font-size: 0.78rem; cursor: pointer; }
    .btn-vote-p1.voted { background: #00F5FF; color: #080B12; }
    .btn-vote-p2.voted { background: #FF5252; color: #FFF; }
    .battle-assign-bar { background: var(--card-bg); border: 1.2px solid #2A3B5E; border-radius: 10px; padding: 8px 10px; margin-bottom: 8px; }
    .battle-assign-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 6px; margin-top: 6px; }
    .battle-input { background: #090D18; border: 1px solid #35496E; border-radius: 7px; padding: 6px 9px; color: #FFF; font-size: 0.78rem; outline: none; width: 100%; }
    .roulette-modes { display: grid; grid-template-columns: repeat(3, 1fr); gap: 5px; margin-bottom: 8px; }
    .btn-rmode { background: #141B2D; border: 1.2px solid #2B3B5E; color: #CBD5E1; border-radius: 8px; padding: 6px 4px; font-size: 0.72rem; font-weight: 800; cursor: pointer; }
    .btn-rmode.active { border-color: #E040FB; color: #FFF; background: rgba(224,64,251,0.22); }
    .roulette-result-box { display:none; margin-top: 8px; background: #090E1C; border: 1.5px solid #00E5FF; border-radius: 10px; padding: 10px; text-align: left; }
    .party-card { background: var(--card-bg); border: 1.5px solid var(--card-border); border-radius: 14px; padding: 12px; margin-bottom: 10px; }
    .party-title { font-size: 0.84rem; font-weight: 900; color: var(--accent-blue); margin-bottom: 8px; display: flex; align-items: center; justify-content: space-between; }
    .react-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 7px; }
    .btn-react { background: #141B2D; border: 1.2px solid #2A3B5E; border-radius: 10px; padding: 9px 4px; color: #FFF; font-size: 0.72rem; font-weight: 800; cursor: pointer; display: flex; flex-direction: column; align-items: center; gap: 3px; }
    .btn-react span { font-size: 1.35rem; }
    .btn-react:active { transform: scale(0.92); border-color: var(--accent-gold); }
    .star-row { display: flex; justify-content: center; gap: 8px; margin: 8px 0; }
    .btn-star { background: #161F33; border: 1.5px solid #2C3D5E; color: #64748B; border-radius: 10px; width: 46px; height: 42px; font-size: 1.4rem; cursor: pointer; }
    .btn-star.active-star { background: rgba(255,215,0,0.16); border-color: var(--accent-gold); color: var(--accent-gold); box-shadow: 0 0 12px rgba(255,215,0,0.35); }
    .greet-presets { display: flex; flex-wrap: wrap; gap: 6px; margin-bottom: 8px; }
    .btn-preset { background: #151E32; border: 1px solid #2C4166; color: #E2E8F0; border-radius: 14px; padding: 5px 10px; font-size: 0.72rem; font-weight: 700; cursor: pointer; }
    .avatar-grid { display: grid; grid-template-columns: repeat(5, 1fr); gap: 6px; margin-bottom: 10px; }
    .avatar-opt { background: #161F33; border: 1.5px solid #2B3B5E; border-radius: 10px; padding: 8px; font-size: 1.3rem; cursor: pointer; text-align: center; }
    .avatar-opt.selected { border-color: var(--accent-gold); background: rgba(255,215,0,0.16); }
    .roster-row { display: flex; align-items: center; justify-content: space-between; padding: 8px 10px; background: #141B2D; border: 1px solid #25334F; border-radius: 10px; margin-bottom: 6px; }

    /* Toast Notification */
    .toast { position: fixed; bottom: 82px; left: 50%; transform: translateX(-50%); background: var(--accent-green); color: #080B12; padding: 8px 18px; border-radius: 20px; font-weight: 800; font-size: 0.85rem; opacity: 0; transition: opacity 0.3s; pointer-events: none; z-index: 200; box-shadow: 0 4px 16px rgba(0,245,160,0.5); }
    .toast.show { opacity: 1; }
  </style>
</head>
<body>
  <header>
    <div class="brand">
      <div class="logo">🎤 BOS-SING KARAOKE <span>PC</span></div>
      <div style="display:flex; align-items:center; gap:6px;">
        <div id="roleBadge" class="role-badge guest" onclick="openAdminModal()" title="Tap to unlock Host Admin">
          <span id="roleIcon">👤</span><span id="roleText">GUEST</span>
        </div>
        <div class="host-pill" id="coinStatusPill" onclick="sendCtrl('insert_coin')" style="cursor:pointer; border-color:var(--accent-gold); color:var(--accent-gold);">🪙 Freeplay</div>
        <div class="host-pill"><div class="pulse-dot"></div> CONNECTED</div>
      </div>
    </div>
    <div class="deck-card">
      <div class="now-title" id="nowPlayingTitle">SELECT A SONG</div>
      <div class="now-meta" id="nowPlayingArtist">Host: Standby</div>
      <div class="progress-bar-bg"><div class="progress-bar-fill" id="nowProgress"></div></div>
      <div class="deck-controls">
        <button class="btn-deck" onclick="sendCtrl('prev')">⏮ PREV</button>
        <button class="btn-deck" onclick="sendCtrl('play_pause')">⏯ PLAY</button>
        <button class="btn-deck btn-stop" id="btnStopRemote" onclick="sendCtrl('stop')">🔒 STOP</button>
        <button class="btn-deck" id="btnSkipRemote" onclick="sendCtrl('next')">🔒 SKIP</button>
      </div>
      <div class="deck-controls" style="margin-top:6px;">
        <button class="btn-deck" onclick="sendCtrl('key_down')">- KEY</button>
        <button class="btn-deck" onclick="sendCtrl('key_up')">+ KEY</button>
        <button class="btn-deck" onclick="sendCtrl('tempo_down')">TEM -</button>
        <button class="btn-deck" onclick="sendCtrl('tempo_up')">TEM +</button>
      </div>
      <div class="deck-controls" style="margin-top:6px;">
        <button class="btn-deck" id="btnMelodyRemote" onclick="sendCtrl('cycle_melody')" style="grid-column: span 4;">🎵 Guide: AUTO</button>
        <button class="btn-deck" id="btnMuteRemote" onclick="sendCtrl('toggle_mute')" style="display:none;">🔊 MUTE</button>
        <button class="btn-deck" id="btnVolDownRemote" onclick="sendCtrl('vol_down')" style="display:none;">🔉 VOL -</button>
        <button class="btn-deck" id="btnVolUpRemote" onclick="sendCtrl('vol_up')" style="display:none;">🔊 VOL +</button>
      </div>
      <div class="deck-controls" style="margin-top:6px;">
        <button class="btn-deck" onclick="sendCtrl('cycle_bgv')">🎬 BGV</button>
        <button class="btn-deck" onclick="triggerFx('cheer')">🏆 CHEER</button>
        <button class="btn-deck" onclick="openRouletteModal()" style="border-color:#E040FB; color:#F3B3FF;">🎡 WHEEL</button>
        <button class="btn-deck" id="btnCoinRemote" onclick="sendCtrl('insert_coin')" style="border-color:var(--accent-gold); color:var(--accent-gold);">🪙 +Coin</button>
      </div>
    </div>
    <div class="dare-banner" id="activeDareBanner"></div>
    <div class="battle-hype-deck" id="battleHypeDeck">
      <div class="battle-score-row">
        <span style="color:#00F5FF;" id="battleP1Status">P1: 0 pts</span>
        <span style="color:#FFD700; font-size:0.72rem;">DUET BATTLE LIVE VOTES</span>
        <span style="color:#FF5252;" id="battleP2Status">P2: 0 pts</span>
      </div>
      <div class="battle-vote-btns">
        <button class="btn-vote-p1" id="btnVoteP1" onclick="voteBattle(1)">VOTE P1 (0)</button>
        <button class="btn-vote-p2" id="btnVoteP2" onclick="voteBattle(2)">VOTE P2 (0)</button>
      </div>
    </div>
  </header>

  <div class="container">
    <!-- GUEST CHECK-IN BAR (Persistent Across Songbook & Party) -->
    <div class="checkin-bar">
      <div class="checkin-pill" onclick="openCheckInModal()">
        <span id="singerAvatarDisplay">🎤</span>
        <span id="singerDisplayName">Guest</span>
        <span style="font-size:0.7rem; color:var(--text-dim); font-weight:600;">(Tap to Check In)</span>
      </div>
      <div class="checkin-actions">
        <button class="btn-mini-pill wheel" onclick="openRouletteModal()">🎡 Roulette</button>
        <button class="btn-mini-pill gold" onclick="openCheckInModal()">Check In</button>
        <button class="btn-mini-pill" onclick="openRosterModal()">Roster (<span id="rosterCountLabel">0</span>)</button>
      </div>
    </div>

    <!-- TAB 1: SONGBOOK -->
    <div class="tab-content active" id="tab-songs">
      <div class="battle-assign-bar">
        <div style="display:flex; align-items:center; justify-content:space-between;">
          <span style="font-size:0.76rem; font-weight:800; color:#FF9100;">⚔️ Duet Battle Assignment (P1 vs P2)</span>
          <label style="font-size:0.74rem; font-weight:800; color:#00F5A0; display:flex; align-items:center; gap:5px; cursor:pointer;">
            <input type="checkbox" id="battleReserveToggle" onchange="onBattleToggleChanged()"> Enable P1 vs P2
          </label>
        </div>
        <div class="battle-assign-grid" id="battleAssignInputs" style="display:none;">
          <input type="text" class="battle-input" id="battleP1Input" placeholder="Player 1 (Cyan)" value="Player 1">
          <input type="text" class="battle-input" id="battleP2Input" placeholder="Player 2 (Red)" value="Player 2">
        </div>
      </div>
      <div style="display:flex; gap:6px; align-items:center; margin-bottom:6px;">
        <input type="text" class="search-box" id="searchBox" style="margin-bottom:0; flex:1;" placeholder="Search 47,000+ songs, artists, or #..." oninput="resetAndSearch()">
        <a href="/songbook" target="_blank" class="btn-songbook-link">📖 Songbook</a>
      </div>
      <div class="cat-chips-row" id="catChipsRow">
        <button class="cat-chip active" onclick="selectCategoryFilter('ALL', '', this)">ALL</button>
        <button class="cat-chip" onclick="selectCategoryFilter('FAVORITES', '', this)">❤️ FAVS</button>
        <button class="cat-chip" onclick="selectCategoryFilter('RECENT', '', this)">🕘 RECENT</button>
        <button class="cat-chip" onclick="selectCategoryFilter('ALL', 'popular', this)">POPULAR</button>
        <button class="cat-chip" onclick="selectCategoryFilter('ALL', 'opm', this)">OPM</button>
        <button class="cat-chip" onclick="selectCategoryFilter('ALL', 'rock90s', this)">ROCK</button>
        <button class="cat-chip" onclick="selectCategoryFilter('ALL', 'duet', this)">DUETS</button>
        <button class="cat-chip" onclick="selectCategoryFilter('ALL', 'hugot', this)">BALLADS</button>
      </div>
      <div class="alpha-strip" id="alphaStrip">
        <button class="alpha-chip active" onclick="selectAlphaFilter('ALL', this)">ALL</button>
        ${(('A'..'Z').map { ch -> """<button class="alpha-chip" onclick="selectAlphaFilter('$ch', this)">$ch</button>""" } + """<button class="alpha-chip" onclick="selectAlphaFilter('#', this)">#</button>""").joinToString("")}
      </div>
      <div id="songsList"></div>
      <div id="songsLoadMoreWrap" style="display:none; text-align:center; padding:8px 0 14px 0;">
        <button class="btn-mini-pill" onclick="loadMoreSongs()">Load More Songs</button>
      </div>
    </div>

    <!-- TAB 2: LIVE QUEUE -->
    <div class="tab-content" id="tab-queue">
      <div style="display:flex; justify-content:space-between; align-items:center; margin-bottom:10px;">
        <span style="font-size:0.9rem; font-weight:800; color:var(--accent-gold);">📋 RESERVATION PLAYLIST</span>
        <div id="adminQueueActions" style="display:none;">
          <button class="btn-act" style="background:#26161C; color:#FF8A80;" onclick="clearAllQueue()">Clear All</button>
        </div>
      </div>
      <div id="queueList"></div>
    </div>

    <!-- TAB 3: PARTY CROWD (Roulette + Reactions + Rating + TV Greeting + DJ Drops) -->
    <div class="tab-content" id="tab-party">
      <div class="party-card" style="border-color:#E040FB;">
        <div class="party-title" style="color:#F3B3FF;">
          <span>🎡 SONG ROULETTE / MYSTERY WHEEL</span>
          <span id="partyRouletteBadge" style="color:var(--accent-gold); font-size:0.74rem;">ALL-IN</span>
        </div>
        <div style="font-size:0.76rem; color:var(--text-dim); margin-bottom:8px;">Spin the Neon Wheel on TV Stage for a Mystery Song, Singer, 1v1 Dare, or Duet Battle!</div>
        <div style="display:grid; grid-template-columns:1fr 1fr; gap:6px;">
          <button class="btn-act" style="background:linear-gradient(135deg,#E040FB,#00BFFF); color:#080B12; padding:9px;" onclick="openRouletteModal()">🎡 OPEN WHEEL</button>
          <button class="btn-act" style="background:#162035; border:1px solid #E040FB; color:#F3B3FF; padding:9px;" onclick="quickStageRouletteAction('roulette_spin')">⚡ QUICK SPIN ON TV</button>
        </div>
      </div>

      <div class="party-card">
        <div class="party-title">
          <span>🔥 LIVE STAGE REACTIONS</span>
          <span id="partyComboBadge" style="color:var(--accent-gold); font-size:0.76rem;">Ready</span>
        </div>
        <div class="react-grid">
          <button class="btn-react" onclick="sendReaction('🔥','Fire')"><span>🔥</span>Fire</button>
          <button class="btn-react" onclick="sendReaction('👏','Clap')"><span>👏</span>Clap</button>
          <button class="btn-react" onclick="sendReaction('❤️','Heart')"><span>❤️</span>Heart</button>
          <button class="btn-react" onclick="sendReaction('⭐','Star')"><span>⭐</span>Star</button>
          <button class="btn-react" onclick="sendReaction('😂','Laugh')"><span>😂</span>Laugh</button>
          <button class="btn-react" onclick="sendReaction('🎺','Horn')"><span>🎺</span>AirHorn</button>
          <button class="btn-react" onclick="sendReaction('🎉','Party')"><span>🎉</span>Party</button>
          <button class="btn-react" onclick="sendReaction('👑','Boss')"><span>👑</span>Boss</button>
        </div>
      </div>

      <div class="party-card">
        <div class="party-title">
          <span>⭐ CROWD JUDGE RATING</span>
          <span id="crowdRatingLiveText" style="color:var(--accent-green); font-size:0.74rem;">No votes yet</span>
        </div>
        <div class="star-row">
          <button class="btn-star" onclick="submitJudgeRating(1)">★</button>
          <button class="btn-star" onclick="submitJudgeRating(2)">★</button>
          <button class="btn-star" onclick="submitJudgeRating(3)">★</button>
          <button class="btn-star" onclick="submitJudgeRating(4)">★</button>
          <button class="btn-star" onclick="submitJudgeRating(5)">★</button>
        </div>
        <div id="judgeFeedback" style="text-align:center; font-size:0.75rem; color:var(--text-dim);">Tap 1-5 stars to rate the current singer!</div>
      </div>

      <div class="party-card">
        <div class="party-title"><span>💌 TV GREETING MARQUEE</span></div>
        <div class="greet-presets">
          <button class="btn-preset" onclick="sendGreetingMsg('Happy Birthday! 🎉')">🎂 Happy Birthday!</button>
          <button class="btn-preset" onclick="sendGreetingMsg('Cheers! Tagay na! 🍻')">🍻 Cheers!</button>
          <button class="btn-preset" onclick="sendGreetingMsg('Encore! One More Song! 🎤')">🎤 Encore!</button>
          <button class="btn-preset" onclick="sendGreetingMsg('Birit Pa More! 🔥')">🔥 Birit Pa More!</button>
        </div>
        <div style="display:flex; gap:6px;">
          <input type="text" class="search-box" id="greetingInput" placeholder="Send a shoutout to the TV stage..." style="margin-bottom:0; flex:1; padding:8px 12px; font-size:14px;">
          <button class="btn-act btn-act-rsv" style="padding:0 14px;" onclick="sendGreetingFromInput()">SEND</button>
        </div>
      </div>

      <div class="party-card" id="tab-drops">
        <div class="party-title"><span>🎛️ PARTY DJ SOUNDBOARD</span></div>
        <div class="dj-grid">
          <div class="dj-pad pad-airhorn" onclick="triggerFx('horn')"><span>🎺</span>AIRHORN</div>
          <div class="dj-pad pad-applause" onclick="triggerFx('applause')"><span>👏</span>APPLAUSE</div>
          <div class="dj-pad pad-laugh" onclick="triggerFx('laugh')"><span>😂</span>LAUGH</div>
          <div class="dj-pad pad-cheer" onclick="triggerFx('cheer')"><span>🏆</span>CHEER</div>
          <div class="dj-pad pad-buzzer" onclick="triggerFx('buzzer')"><span>🚨</span>BUZZER</div>
          <div class="dj-pad pad-fahhh" onclick="triggerFx('fahhh')"><span>💥</span>FAHHH</div>
          <div class="dj-pad pad-buseng" onclick="triggerFx('buseng')"><span>🌟</span>BUSENG</div>
          <div class="dj-pad pad-2beses" onclick="triggerFx('2beses')"><span>⚡</span>2 BESES</div>
        </div>
      </div>
    </div>

    <!-- TAB 4: TELEPROMPTER -->
    <div class="tab-content" id="tab-lyrics">
      <div class="tele-card">
        <div class="tele-countdown" id="teleCountdown" style="display:none;">
          <div class="tele-ball" id="tcd4">4</div>
          <div class="tele-ball" id="tcd3">3</div>
          <div class="tele-ball" id="tcd2">2</div>
          <div class="tele-ball" id="tcd1">1</div>
        </div>
        <div>
          <div class="tele-line-1" id="teleLine1">
            <span id="teleBase">♪ SELECT A SONG ♪</span>
            <span class="tele-swept" id="teleSwept">♪ SELECT A SONG ♪</span>
          </div>
        </div>
        <div class="tele-line-2" id="teleLine2"></div>
      </div>
    </div>

    <!-- TAB 5: NUMPAD -->
    <div class="tab-content" id="tab-numpad">
      <div class="numpad-display">
        <div class="numpad-digits" id="numpadDigits">000000</div>
        <div class="numpad-preview" id="numpadPreview">Enter 6-digit song number</div>
      </div>
      <div class="numpad-grid">
        <button class="btn-key" onclick="pressNum('1')">1</button>
        <button class="btn-key" onclick="pressNum('2')">2</button>
        <button class="btn-key" onclick="pressNum('3')">3</button>
        <button class="btn-key" onclick="pressNum('4')">4</button>
        <button class="btn-key" onclick="pressNum('5')">5</button>
        <button class="btn-key" onclick="pressNum('6')">6</button>
        <button class="btn-key" onclick="pressNum('7')">7</button>
        <button class="btn-key" onclick="pressNum('8')">8</button>
        <button class="btn-key" onclick="pressNum('9')">9</button>
        <button class="btn-key btn-key-del" onclick="delNum()">DEL</button>
        <button class="btn-key" onclick="pressNum('0')">0</button>
        <button class="btn-key btn-key-del" onclick="clearNum()">CLR</button>
        <button class="btn-key btn-key-play" style="grid-column: span 1;" onclick="commitNum('play')">▶ PLAY</button>
        <button class="btn-key btn-key-rsv" style="grid-column: span 2;" onclick="commitNum('rsv')">＋ RESERVE</button>
      </div>
    </div>

    <!-- TAB 6: FAVORITES -->
    <div class="tab-content" id="tab-favs">
      <div style="font-size:0.9rem; font-weight:800; color:var(--accent-green); margin-bottom:8px;">❤️ MY FAVORITE SONGS</div>
      <div id="favsList"></div>
    </div>
  </div>

  <nav>
    <button class="nav-btn active" id="btn-tab-songs" onclick="switchTab('songs')"><span>🎵</span>Songbook</button>
    <button class="nav-btn" id="btn-tab-queue" onclick="switchTab('queue')"><span>📋</span>Queue<div class="badge-count" id="queueBadge" style="display:none;">0</div></button>
    <button class="nav-btn" id="btn-tab-party" onclick="switchTab('party')"><span>🎉</span>Party</button>
    <button class="nav-btn" id="btn-tab-lyrics" onclick="switchTab('lyrics')"><span>🎤</span>Lyrics</button>
    <button class="nav-btn" id="btn-tab-numpad" onclick="switchTab('numpad')"><span>🔢</span>Numpad</button>
    <button class="nav-btn" id="btn-tab-favs" onclick="switchTab('favs')"><span>❤️</span>Favs</button>
  </nav>

  <!-- GUEST CHECK-IN MODAL -->
  <div class="modal-overlay" id="checkInModal" onclick="if(event.target===this) closeCheckInModal()">
    <div class="modal-card" style="border-color:var(--accent-blue);">
      <div class="modal-header" style="border-bottom-color:var(--accent-blue);">
        <h2 style="color:var(--accent-blue);">🎤 Guest Singer Check-In</h2>
        <button class="btn-close" onclick="closeCheckInModal()">✕</button>
      </div>
      <div class="modal-body">
        <div style="font-size:0.78rem; color:var(--text-dim); margin-bottom:8px;">Pick a badge &amp; set your singer name once — it auto-fills reservations and shoutouts!</div>
        <div class="avatar-grid" id="avatarPickerGrid">
          <div class="avatar-opt selected" onclick="selectAvatar('🎤', this)">🎤</div>
          <div class="avatar-opt" onclick="selectAvatar('🔥', this)">🔥</div>
          <div class="avatar-opt" onclick="selectAvatar('👑', this)">👑</div>
          <div class="avatar-opt" onclick="selectAvatar('⭐', this)">⭐</div>
          <div class="avatar-opt" onclick="selectAvatar('🎧', this)">🎧</div>
        </div>
        <input type="text" class="search-box" id="checkInNameInput" placeholder="Enter your singer name..." style="border-color:var(--accent-green);" onkeydown="if(event.key==='Enter') submitCheckIn()">
        <button type="button" class="btn-admin-unlock" style="background:linear-gradient(135deg,#00F5A0,#00BFFF);" onclick="submitCheckIn()">CHECK IN TO PARTY</button>
      </div>
    </div>
  </div>

  <!-- GUEST ROSTER MODAL -->
  <div class="modal-overlay" id="rosterModal" onclick="if(event.target===this) closeRosterModal()">
    <div class="modal-card" style="border-color:var(--accent-green);">
      <div class="modal-header" style="border-bottom-color:var(--accent-green);">
        <h2 style="color:var(--accent-green);">👥 Checked-In Guests</h2>
        <button class="btn-close" onclick="closeRosterModal()">✕</button>
      </div>
      <div class="modal-body" id="rosterModalBody" style="max-height:55vh; overflow-y:auto;"></div>
    </div>
  </div>

  <div class="modal-overlay" id="rouletteModal" onclick="if(event.target===this) closeRouletteModal()">
    <div class="modal-card" style="border-color:#E040FB; max-width:390px;">
      <div class="modal-header" style="border-bottom-color:#E040FB; background:linear-gradient(90deg, #250A2E, #131A2C);">
        <h2 style="color:#F3B3FF;">🎡 Song Roulette &amp; Dare Wheel</h2>
        <button class="btn-close" onclick="closeRouletteModal()">✕</button>
      </div>
      <div class="modal-body" style="max-height:78vh; overflow-y:auto;">
        <div class="roulette-modes">
          <button class="btn-rmode" data-rmode="song" onclick="selectRouletteMode('song')">🎵 Song</button>
          <button class="btn-rmode" data-rmode="singer" onclick="selectRouletteMode('singer')">🎤 Singer</button>
          <button class="btn-rmode" data-rmode="dare" onclick="selectRouletteMode('dare')">🎯 1v1 Dare</button>
          <button class="btn-rmode" data-rmode="battle" onclick="selectRouletteMode('battle')">⚔️ Battle</button>
          <button class="btn-rmode active" data-rmode="all" onclick="selectRouletteMode('all')" style="grid-column: span 2;">✨ All-In Chaos</button>
        </div>
        <div id="rouletteDareConfig" style="margin-bottom:8px;">
          <input type="text" class="battle-input" id="rouletteDareTitle" placeholder="Custom dare title (optional)..." style="margin-bottom:5px;">
          <div style="display:grid; grid-template-columns:2fr 1fr; gap:5px;">
            <input type="text" class="battle-input" id="rouletteDarePenalty" placeholder="Penalty (e.g. 1 Shot)">
            <input type="number" class="battle-input" id="rouletteTargetScore" value="80" min="50" max="100" placeholder="Target">
          </div>
        </div>
        <div style="text-align:center; margin:4px 0 8px 0;">
          <canvas id="rouletteWheelCanvas" width="220" height="220" style="max-width:220px;"></canvas>
        </div>
        <button type="button" class="btn-admin-unlock" id="btnSpinRoulette" style="background:linear-gradient(135deg,#E040FB,#00E5FF);" onclick="spinRoulette()">🎡 SPIN THE WHEEL!</button>
        <div class="roulette-result-box" id="rouletteResultBox">
          <div id="rouletteResCategory" style="font-size:0.74rem; font-weight:900; color:#00E5FF;"></div>
          <div id="rouletteResSinger" style="font-size:0.92rem; font-weight:900; color:#FFD700; margin-top:3px;"></div>
          <div id="rouletteResSong" style="font-size:0.86rem; font-weight:800; color:#FFF; margin-top:3px;"></div>
          <div id="rouletteResDare" style="font-size:0.76rem; color:#FF9E9E; margin-top:4px;"></div>
          <div style="display:grid; grid-template-columns:1fr 1fr; gap:6px; margin-top:8px;">
            <button type="button" class="btn-act btn-act-rsv" style="padding:8px;" onclick="commitRouletteResult(false)">＋ QUEUE SONG</button>
            <button type="button" class="btn-act btn-act-play" style="padding:8px;" onclick="commitRouletteResult(true)">▶ PLAY NOW</button>
          </div>
        </div>
      </div>
    </div>
  </div>

  <div class="modal-overlay" id="adminModal" onclick="if(event.target===this) closeAdminModal()">
    <div class="modal-card">
      <div class="modal-header">
        <h2>👑 Host Admin Login</h2>
        <button class="btn-close" onclick="closeAdminModal()">✕</button>
      </div>
      <div class="modal-body">
        <div id="adminModalLoginSection">
          <div style="font-size:0.80rem; color:var(--text-dim); margin-bottom:10px; line-height:1.4;">
            Enter the Host Admin password to unlock Master Volume, Priority RSV, Skip, Stop, and Queue Management.
          </div>
          <input type="password" class="search-box" id="adminPasswordInput" placeholder="Enter Host Password (BosSingAdmin)" style="border-color:var(--accent-gold);" onkeydown="if(event.key==='Enter') submitAdminPassword()">
          <button type="button" class="btn-admin-unlock" onclick="submitAdminPassword()">👑 UNLOCK HOST CONTROL</button>
        </div>
        <div id="adminModalActiveSection" style="display:none; text-align:center; padding:8px 0;">
          <div style="font-size:1.1rem; font-weight:800; color:var(--accent-gold); margin-bottom:6px;">👑 Host Admin Active</div>
          <div style="font-size:0.80rem; color:var(--text-dim); margin-bottom:14px;">You have full Host Admin privileges on this device.</div>
          <button type="button" class="btn-admin-logout" onclick="logoutAdmin()">Log Out to Guest Mode</button>
        </div>
      </div>
    </div>
  </div>

  <div class="toast" id="toast">Song Reserved!</div>

  <script>
    let searchTimer = null;
    let numpadBuffer = '';
    let currentQueue = [];
    let latestPresence = [];
    let isAdmin = false;
    let adminKey = sessionStorage.getItem('bossing_admin_key') || '';
    let activeServerSessionId = '';
    let favorites = JSON.parse(localStorage.getItem('bossing_favs') || '[]');
    let clientId = sessionStorage.getItem('bossing_client_id');
    if (!clientId) {
      clientId = 'web_' + Math.random().toString(36).slice(2, 10) + '_' + Date.now();
      sessionStorage.setItem('bossing_client_id', clientId);
    }
    let checkedInName = localStorage.getItem('bossing_singer') || '';
    let checkedInAvatar = localStorage.getItem('bossing_avatar') || '🎤';
    let lastRatedSongKey = '';
    let hasRatedCurrentSong = false;
    let lastBattleSongKey = '';
    let myBattleVote = 0;
    let currentRouletteMode = 'all';
    let lastRouletteSpinData = null;
    let rouletteWheelAngle = 0;
    let rouletteSpinAnim = null;

    function getCurrentSingerName() {
      return (checkedInName && checkedInName.trim()) ? checkedInName.trim() : 'Guest';
    }

    function onBattleToggleChanged() {
      const enabled = !!document.getElementById('battleReserveToggle')?.checked;
      const box = document.getElementById('battleAssignInputs');
      if (box) box.style.display = enabled ? 'grid' : 'none';
    }

    function getBattlePayloadParams() {
      const enabled = !!document.getElementById('battleReserveToggle')?.checked;
      if (!enabled) return {};
      const p1 = (document.getElementById('battleP1Input')?.value || '').trim() || 'Player 1';
      const p2 = (document.getElementById('battleP2Input')?.value || '').trim() || 'Player 2';
      return { battleP1: p1, battleP2: p2, singerName: p1 + ' vs ' + p2 };
    }

    async function voteBattle(player) {
      vibrate([30]);
      const res = await fetch('/api/battle/vote', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ player: player, clientId: clientId })
      });
      const data = await res.json().catch(() => ({}));
      if (res.ok && data.success !== false) {
        myBattleVote = player;
        showToast('Voted for Player ' + player + '!');
        updateStatus();
      } else {
        showToast(data.error || 'Could not submit battle vote');
      }
    }

    const WHEEL_SEGMENTS = [
      { label: '90s Rock', color: '#FF4081' },
      { label: 'OPM Love', color: '#E91E63' },
      { label: 'Party Dance', color: '#00E676' },
      { label: 'Anthems', color: '#FFD700' },
      { label: 'Bossing VIP', color: '#00E5FF' },
      { label: 'Wildcard', color: '#448AFF' }
    ];

    function drawRouletteCanvas(angleDeg) {
      const canvas = document.getElementById('rouletteWheelCanvas');
      if (!canvas) return;
      const ctx = canvas.getContext('2d');
      const w = canvas.width, h = canvas.height;
      const cx = w / 2, cy = h / 2, r = (w / 2) - 14;
      ctx.clearRect(0, 0, w, h);
      const segRad = (Math.PI * 2) / WHEEL_SEGMENTS.length;
      const rot = (angleDeg * Math.PI) / 180;
      WHEEL_SEGMENTS.forEach((seg, i) => {
        const a0 = rot + i * segRad;
        const a1 = a0 + segRad;
        ctx.beginPath();
        ctx.moveTo(cx, cy);
        ctx.arc(cx, cy, r, a0, a1);
        ctx.closePath();
        ctx.fillStyle = seg.color;
        ctx.fill();
        ctx.strokeStyle = '#0B1020';
        ctx.lineWidth = 2;
        ctx.stroke();

        ctx.save();
        ctx.translate(cx, cy);
        ctx.rotate(a0 + segRad / 2);
        ctx.fillStyle = '#080B12';
        ctx.font = 'bold 11px sans-serif';
        ctx.textAlign = 'right';
        ctx.fillText(seg.label, r - 10, 4);
        ctx.restore();
      });
      ctx.beginPath();
      ctx.arc(cx, cy, 22, 0, Math.PI * 2);
      ctx.fillStyle = '#0E1320';
      ctx.fill();
      ctx.strokeStyle = '#E040FB';
      ctx.lineWidth = 3;
      ctx.stroke();
      ctx.fillStyle = '#FFF';
      ctx.font = 'bold 10px sans-serif';
      ctx.textAlign = 'center';
      ctx.fillText('SPIN', cx, cy + 4);

      ctx.beginPath();
      ctx.moveTo(cx - 10, 4);
      ctx.lineTo(cx + 10, 4);
      ctx.lineTo(cx, 20);
      ctx.closePath();
      ctx.fillStyle = '#FFD700';
      ctx.fill();
    }

    function openRouletteModal() {
      const mod = document.getElementById('rouletteModal');
      if (mod) mod.classList.add('open');
      selectRouletteMode(currentRouletteMode);
      drawRouletteCanvas(rouletteWheelAngle);
      fetch('/api/control', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ action: 'open_roulette:' + currentRouletteMode, clientId: clientId })
      }).catch(() => {});
    }

    function closeRouletteModal() {
      const mod = document.getElementById('rouletteModal');
      if (mod) mod.classList.remove('open');
      fetch('/api/control', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ action: 'close_roulette', clientId: clientId })
      }).catch(() => {});
    }

    function selectRouletteMode(mode) {
      currentRouletteMode = mode || 'all';
      document.querySelectorAll('.btn-rmode').forEach(b => {
        b.classList.toggle('active', b.getAttribute('data-rmode') === currentRouletteMode);
      });
      const dareBox = document.getElementById('rouletteDareConfig');
      if (dareBox) {
        dareBox.style.display = (currentRouletteMode === 'dare' || currentRouletteMode === 'all') ? 'block' : 'none';
      }
    }

    async function quickStageRouletteAction(act) {
      await fetch('/api/control', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ action: act, mode: currentRouletteMode, clientId: clientId })
      });
      showToast('Stage Wheel triggered!');
      updateStatus();
    }

    async function spinRoulette() {
      const title = (document.getElementById('rouletteDareTitle')?.value || '').trim();
      const penalty = (document.getElementById('rouletteDarePenalty')?.value || '').trim();
      const target = parseInt(document.getElementById('rouletteTargetScore')?.value || '80', 10) || 80;
      const res = await fetch('/api/roulette/spin', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          mode: currentRouletteMode,
          dareTitle: title,
          penalty: penalty,
          targetScore: target,
          clientId: clientId
        })
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok || data.success === false) {
        showToast(data.error || 'Roulette spin failed');
        return;
      }
      lastRouletteSpinData = data;
      const segIdx = data.segmentIndex || 0;
      const startAngle = rouletteWheelAngle;
      const targetAngle = startAngle + 1440 + (270 - (segIdx * 60 + 30) - (startAngle % 360) + 360) % 360;
      const t0 = performance.now();
      if (rouletteSpinAnim) cancelAnimationFrame(rouletteSpinAnim);
      function anim(now) {
        const p = Math.min(1, (now - t0) / 1400);
        const eased = 1 - Math.pow(1 - p, 3);
        rouletteWheelAngle = startAngle + (targetAngle - startAngle) * eased;
        drawRouletteCanvas(rouletteWheelAngle);
        if (p < 1) {
          rouletteSpinAnim = requestAnimationFrame(anim);
        } else {
          renderRouletteResult(data);
        }
      }
      rouletteSpinAnim = requestAnimationFrame(anim);
    }

    function renderRouletteResult(data) {
      const box = document.getElementById('rouletteResultBox');
      if (!box || !data || !data.song) return;
      box.style.display = 'block';
      document.getElementById('rouletteResCategory').innerText = (data.modeBadge || data.mode || '').toUpperCase() + ' • ' + (data.challenge?.title || '');
      const singerTxt = (data.battleP1 && data.battleP2)
        ? ('⚔️ DUEL: ' + data.battleP1 + ' VS ' + data.battleP2)
        : (data.mode === 'song' ? '🎤 ANY SINGER' : ('🎤 SINGER: ' + (data.singer || 'Guest')));
      document.getElementById('rouletteResSinger').innerText = singerTxt;
      document.getElementById('rouletteResSong').innerText = '#' + String(data.song.number).padStart(6, '0') + ' ' + data.song.title + ' — ' + data.song.artist;
      const dEl = document.getElementById('rouletteResDare');
      if (data.dare) {
        dEl.style.display = 'block';
        dEl.innerText = '🎯 DARE (' + data.dare.targetScore + '+ pts): ' + data.dare.title + ' | Penalty: ' + (data.dare.penalty || data.dare.penaltyDesc || '');
      } else {
        dEl.style.display = 'none';
      }
    }

    async function commitRouletteResult(playImmediately) {
      const d = lastRouletteSpinData;
      if (!d || !d.song) return;
      const payload = {
        songNumber: d.song.number,
        singerName: d.singer || getCurrentSingerName(),
        battleP1: d.battleP1 || null,
        battleP2: d.battleP2 || null,
        dare: d.dare || null,
        clientId: clientId,
        adminKey: adminKey
      };
      const endpoint = playImmediately ? '/api/play_now' : '/api/reserve';
      const res = await fetch(endpoint, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload)
      });
      const out = await res.json().catch(() => ({}));
      if (res.ok && out.success !== false) {
        showToast(playImmediately ? ('Playing Roulette Pick #' + d.song.number) : ('Queued Roulette Pick #' + d.song.number));
        closeRouletteModal();
        updateStatus();
      } else {
        showToast(out.message || out.error || 'Could not apply roulette pick');
      }
    }

    function refreshCheckInBar() {
      const avEl = document.getElementById('singerAvatarDisplay');
      const nameEl = document.getElementById('singerDisplayName');
      if (avEl) avEl.innerText = checkedInAvatar || '🎤';
      if (nameEl) nameEl.innerText = checkedInName ? checkedInName : 'Guest (Not Checked In)';
    }

    function openCheckInModal() {
      const inp = document.getElementById('checkInNameInput');
      if (inp) inp.value = checkedInName || '';
      const mod = document.getElementById('checkInModal');
      if (mod) mod.classList.add('open');
      if (inp) setTimeout(() => inp.focus(), 100);
    }

    function closeCheckInModal() {
      const mod = document.getElementById('checkInModal');
      if (mod) mod.classList.remove('open');
    }

    function selectAvatar(av, el) {
      checkedInAvatar = av;
      document.querySelectorAll('.avatar-opt').forEach(node => node.classList.remove('selected'));
      if (el) el.classList.add('selected');
    }

    async function submitCheckIn() {
      const inp = document.getElementById('checkInNameInput');
      const name = inp ? inp.value.trim() : '';
      if (!name) {
        showToast('Please enter your singer name');
        return;
      }
      const oldName = checkedInName || '';
      const res = await fetch('/api/checkin', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ singerName: name, avatar: checkedInAvatar, clientId: clientId, oldName: oldName })
      });
      const data = await res.json().catch(() => ({}));
      if (res.ok && data.success !== false) {
        checkedInName = name;
        localStorage.setItem('bossing_singer', checkedInName);
        localStorage.setItem('bossing_avatar', checkedInAvatar);
        refreshCheckInBar();
        closeCheckInModal();
        showToast('Checked in as ' + checkedInAvatar + ' ' + checkedInName + '!');
        updateStatus();
      } else {
        showToast(data.error || 'Could not check in');
      }
    }

    function openRosterModal() {
      renderRosterModal();
      const mod = document.getElementById('rosterModal');
      if (mod) mod.classList.add('open');
    }

    function closeRosterModal() {
      const mod = document.getElementById('rosterModal');
      if (mod) mod.classList.remove('open');
    }

    function renderRosterModal() {
      const bodyEl = document.getElementById('rosterModalBody');
      if (!bodyEl) return;
      if (!latestPresence || latestPresence.length === 0) {
        bodyEl.innerHTML = '<div style="text-align:center; color:var(--text-dim); padding:16px;">No guests checked in yet.</div>';
        return;
      }
      bodyEl.innerHTML = latestPresence.map(g => {
        const name = g.singerName || g.name || 'Guest';
        const av = g.avatar || '🎤';
        const dot = g.isOnline ? '<span style="color:var(--accent-green);">● Online</span>' : '<span style="color:var(--text-dim);">○ Away</span>';
        const rmBtn = (isAdmin && name && name !== 'Guest')
          ? '<button class="btn-act" style="background:#26161C; color:#FF8A80;" onclick="removeSingerFromRoster(\'' + escapeJs(name) + '\')">Remove</button>'
          : '';
        return '<div class="roster-row">' +
          '<div><span style="font-size:1.1rem; margin-right:6px;">' + escapeHtml(av) + '</span><b>' + escapeHtml(name) + '</b> <span style="font-size:0.72rem; margin-left:6px;">' + dot + '</span></div>' +
          rmBtn +
        '</div>';
      }).join('');
    }

    async function removeSingerFromRoster(singerName) {
      if (!isAdmin) return;
      const res = await fetch('/api/control', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ action: 'remove_singer', singerName: singerName, adminKey: adminKey, clientId: clientId })
      });
      if (res.ok) {
        showToast('Removed ' + singerName);
        updateStatus();
      }
    }

    function normalizeSingerForOwnership(raw) {
      return (raw || '')
        .trim()
        .replace(/^[^\p{L}\p{N}]+/u, '')
        .replace(/[^\p{L}\p{N}]+$/u, '')
        .trim()
        .toLowerCase();
    }

    function isQueueOwner(itemSinger) {
      const normItem = normalizeSingerForOwnership(itemSinger);
      const normMe = normalizeSingerForOwnership(getCurrentSingerName());
      return !!normItem && !!normMe && normItem === normMe;
    }

    function setAdminState(active) {
      isAdmin = !!active;
      const badge = document.getElementById('roleBadge');
      const roleIcon = document.getElementById('roleIcon');
      const roleText = document.getElementById('roleText');
      if (badge && roleIcon && roleText) {
        badge.className = isAdmin ? 'role-badge admin' : 'role-badge guest';
        roleIcon.innerText = isAdmin ? '👑' : '👤';
        roleText.innerText = isAdmin ? 'ADMIN' : 'GUEST';
      }
      const btnStop = document.getElementById('btnStopRemote');
      if (btnStop) {
        btnStop.innerText = isAdmin ? '⏹ STOP' : '🔒 STOP';
        btnStop.classList.toggle('btn-locked', !isAdmin);
      }
      const btnSkip = document.getElementById('btnSkipRemote');
      if (btnSkip) {
        btnSkip.innerText = isAdmin ? '⏭ SKIP' : '🔒 SKIP';
        btnSkip.classList.toggle('btn-locked', !isAdmin);
      }
      const melBtn = document.getElementById('btnMelodyRemote');
      const muteBtn = document.getElementById('btnMuteRemote');
      const volDownBtn = document.getElementById('btnVolDownRemote');
      const volUpBtn = document.getElementById('btnVolUpRemote');
      if (melBtn) melBtn.style.gridColumn = isAdmin ? 'span 1' : 'span 4';
      [muteBtn, volDownBtn, volUpBtn].forEach(el => {
        if (el) el.style.display = isAdmin ? 'block' : 'none';
      });
      const qActions = document.getElementById('adminQueueActions');
      if (qActions) qActions.style.display = isAdmin ? 'block' : 'none';
      const loginSec = document.getElementById('adminModalLoginSection');
      const activeSec = document.getElementById('adminModalActiveSection');
      if (loginSec && activeSec) {
        loginSec.style.display = isAdmin ? 'none' : 'block';
        activeSec.style.display = isAdmin ? 'block' : 'none';
      }
      document.querySelectorAll('.btn-priority-rsv').forEach(btn => {
        btn.innerText = isAdmin ? '⚡ 1st' : '🔒 1st';
        btn.classList.toggle('btn-locked', !isAdmin);
      });
      if (document.getElementById('tab-queue').classList.contains('active')) {
        renderQueue();
      }
      if (document.getElementById('rosterModal').classList.contains('open')) {
        renderRosterModal();
      }
    }

    function openAdminModal() {
      const loginSec = document.getElementById('adminModalLoginSection');
      const activeSec = document.getElementById('adminModalActiveSection');
      if (loginSec && activeSec) {
        loginSec.style.display = isAdmin ? 'none' : 'block';
        activeSec.style.display = isAdmin ? 'block' : 'none';
      }
      const inp = document.getElementById('adminPasswordInput');
      if (inp && !isAdmin) {
        inp.value = '';
        setTimeout(() => inp.focus(), 120);
      }
      const mod = document.getElementById('adminModal');
      if (mod) mod.classList.add('open');
    }

    function closeAdminModal() {
      const mod = document.getElementById('adminModal');
      if (mod) mod.classList.remove('open');
    }

    async function checkAdminToken(key) {
      if (!key) return false;
      try {
        const res = await fetch('/api/admin/verify', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ key: key })
        });
        const data = await res.json().catch(() => ({}));
        if (res.ok && data.success) {
          activeServerSessionId = data.sessionId || activeServerSessionId;
          return true;
        }
      } catch (_) {}
      return false;
    }

    async function initAdminMode() {
      const urlParams = new URLSearchParams(window.location.search);
      const urlKey = urlParams.get('admin_key') || urlParams.get('admin');
      if (urlKey) {
        adminKey = urlKey;
        sessionStorage.setItem('bossing_admin_key', adminKey);
      } else {
        adminKey = sessionStorage.getItem('bossing_admin_key') || '';
      }
      localStorage.removeItem('bossing_admin_key');
      if (adminKey && await checkAdminToken(adminKey)) {
        setAdminState(true);
      } else {
        if (adminKey) {
          adminKey = '';
          sessionStorage.removeItem('bossing_admin_key');
        }
        setAdminState(false);
      }
      if (urlParams.has('admin_login') && !isAdmin) {
        setTimeout(openAdminModal, 250);
      }
    }

    async function submitAdminPassword() {
      const inp = document.getElementById('adminPasswordInput');
      const pass = inp ? inp.value.trim() : '';
      if (!pass) {
        showToast('Please enter Host Password');
        return;
      }
      try {
        const res = await fetch('/api/admin/verify', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ password: pass })
        });
        const data = await res.json().catch(() => ({}));
        if (res.ok && data.success) {
          adminKey = pass;
          activeServerSessionId = data.sessionId || '';
          sessionStorage.setItem('bossing_admin_key', adminKey);
          setAdminState(true);
          closeAdminModal();
          showToast('👑 Host Admin Unlocked!');
          updateStatus();
        } else {
          showToast('❌ ' + (data.message || 'Incorrect Host Password'));
        }
      } catch (_) {
        showToast('Verification failed');
      }
    }

    function logoutAdmin(showMsg = true, msg = 'Switched to Guest Mode') {
      adminKey = '';
      activeServerSessionId = '';
      sessionStorage.removeItem('bossing_admin_key');
      localStorage.removeItem('bossing_admin_key');
      setAdminState(false);
      closeAdminModal();
      if (showMsg) showToast(msg);
      updateStatus();
    }

    refreshCheckInBar();

    function switchTab(tabId) {
      const targetId = (tabId === 'drops') ? 'party' : tabId;
      document.querySelectorAll('.tab-content').forEach(el => el.classList.remove('active'));
      document.querySelectorAll('.nav-btn').forEach(el => el.classList.remove('active'));
      const content = document.getElementById('tab-' + targetId);
      const btn = document.getElementById('btn-tab-' + targetId);
      if (content) content.classList.add('active');
      if (btn) btn.classList.add('active');
      if (targetId === 'queue') renderQueue();
      if (targetId === 'favs') renderFavorites();
    }

    let activeRemoteFilter = 'ALL';
    let activeRemoteCategory = '';
    let activeRemoteLetter = 'ALL';
    let activeRemotePage = 0;
    const REMOTE_PAGE_LIMIT = 40;

    function selectCategoryFilter(filterMode, category, btnEl) {
      activeRemoteFilter = filterMode || 'ALL';
      activeRemoteCategory = category || '';
      activeRemotePage = 0;
      document.querySelectorAll('.cat-chip').forEach(b => b.classList.remove('active'));
      if (btnEl) btnEl.classList.add('active');
      onSearch();
    }

    function selectAlphaFilter(letter, btnEl) {
      activeRemoteLetter = letter || 'ALL';
      activeRemotePage = 0;
      document.querySelectorAll('.alpha-chip').forEach(b => b.classList.remove('active'));
      if (btnEl) btnEl.classList.add('active');
      onSearch();
    }

    function resetAndSearch() {
      activeRemotePage = 0;
      onSearch();
    }

    function loadMoreSongs() {
      activeRemotePage += 1;
      onSearch(true);
    }

    function onSearch(append) {
      clearTimeout(searchTimer);
      searchTimer = setTimeout(async () => {
        const q = document.getElementById('searchBox').value.trim();
        const url = '/api/songs?q=' + encodeURIComponent(q) +
          '&letter=' + encodeURIComponent(activeRemoteLetter) +
          '&category=' + encodeURIComponent(activeRemoteCategory) +
          '&filter=' + encodeURIComponent(activeRemoteFilter) +
          '&page=' + activeRemotePage +
          '&limit=' + REMOTE_PAGE_LIMIT;
        const res = await fetch(url);
        const list = await res.json();
        const container = document.getElementById('songsList');
        const loadMoreWrap = document.getElementById('songsLoadMoreWrap');
        if (!append && (!list || list.length === 0)) {
          container.innerHTML = '<div style="text-align:center; color:var(--text-dim); padding:16px;">No songs found</div>';
          if (loadMoreWrap) loadMoreWrap.style.display = 'none';
          return;
        }
        const html = (list || []).map(s => {
          const isFav = !!s.isFavorite || favorites.some(f => f.number === s.number);
          return '<div class="song-card">' +
            '<div class="song-info">' +
              '<div class="song-name"><span class="song-num-pill">#' + String(s.number).padStart(6, '0') + '</span>' + escapeHtml(s.title) + '</div>' +
              '<div class="song-artist">' + escapeHtml(s.artist) + '</div>' +
            '</div>' +
            '<div class="song-actions">' +
              '<button class="btn-fav ' + (isFav ? 'active' : '') + '" onclick="toggleFav(' + s.number + ', \'' + escapeJs(s.title) + '\', \'' + escapeJs(s.artist) + '\')">' + (isFav ? '❤️' : '🤍') + '</button>' +
              '<button class="btn-act btn-act-play" onclick="playNow(' + s.number + ', \'' + escapeJs(s.title) + '\')">▶ Sing</button>' +
              '<button class="btn-act btn-priority-rsv' + (isAdmin ? '' : ' btn-locked') + '" style="background:var(--accent-gold); color:#080B12;" onclick="reserve(' + s.number + ', \'' + escapeJs(s.title) + '\', true)">' + (isAdmin ? '⚡ 1st' : '🔒 1st') + '</button>' +
              '<button class="btn-act btn-act-rsv" onclick="reserve(' + s.number + ', \'' + escapeJs(s.title) + '\', false)">＋ RSV</button>' +
            '</div>' +
          '</div>';
        }).join('');
        if (append) {
          container.insertAdjacentHTML('beforeend', html);
        } else {
          container.innerHTML = html;
        }
        if (loadMoreWrap) {
          loadMoreWrap.style.display = (list && list.length >= REMOTE_PAGE_LIMIT) ? 'block' : 'none';
        }
      }, 100);
    }

    async function reserve(num, title, isFirst) {
      if (isFirst && !isAdmin) {
        showToast('🔒 Host Admin required for Priority RSV');
        openAdminModal();
        return;
      }
      const battleParams = getBattlePayloadParams();
      const singer = battleParams.singerName || getCurrentSingerName();
      const res = await fetch('/api/reserve', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          songNumber: num,
          singerName: singer,
          battleP1: battleParams.battleP1 || null,
          battleP2: battleParams.battleP2 || null,
          isFirst: !!isFirst,
          adminKey: adminKey
        })
      });
      const data = await res.json().catch(() => ({}));
      if (res.ok && data.success !== false) {
        showToast((isFirst ? 'Priority Reserved #' : 'Reserved #') + num + ' ' + title);
        vibrate([30]);
      } else if (res.status === 403) {
        showToast('🔒 ' + (data.error || 'Host Admin required'));
        openAdminModal();
      } else {
        showToast(data.error || data.message || '⚠️ Insert coin to reserve!');
        vibrate([60, 40, 60]);
      }
    }

    async function playNow(num, title) {
      const battleParams = getBattlePayloadParams();
      const singer = battleParams.singerName || getCurrentSingerName();
      const res = await fetch('/api/play_now', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          songNumber: num,
          singerName: singer,
          battleP1: battleParams.battleP1 || null,
          battleP2: battleParams.battleP2 || null,
          clientId: clientId,
          adminKey: adminKey
        })
      });
      const data = await res.json().catch(() => ({}));
      if (res.ok && data.success !== false) {
        showToast('Playing #' + num + ' ' + title);
        vibrate([40, 30, 40]);
      } else {
        showToast(data.error || data.message || '⚠️ Insert coin to play!');
        vibrate([60, 40, 60]);
      }
    }

    async function sendReaction(emoji, label) {
      vibrate([28]);
      const res = await fetch('/api/reaction', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ emoji: emoji, label: label, sender: getCurrentSingerName(), clientId: clientId })
      });
      const data = await res.json().catch(() => ({}));
      if (res.status === 429) {
        showToast('Slow down a bit!');
      } else if (res.ok) {
        showToast(emoji + ' ' + label + (data.comboCount >= 3 ? ' (' + data.comboCount + 'x HYPE!)' : ''));
      }
    }

    async function sendGreetingMsg(msg) {
      const clean = (msg || '').trim();
      if (!clean) {
        showToast('Enter a shoutout message first');
        return;
      }
      const res = await fetch('/api/greeting', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ message: clean, senderName: getCurrentSingerName(), clientId: clientId })
      });
      const data = await res.json().catch(() => ({}));
      if (res.ok && data.success !== false) {
        const inp = document.getElementById('greetingInput');
        if (inp) inp.value = '';
        showToast('💌 Shoutout queued for TV Stage!');
      } else {
        showToast(data.error || 'Could not send greeting');
      }
    }

    function sendGreetingFromInput() {
      const inp = document.getElementById('greetingInput');
      if (inp) sendGreetingMsg(inp.value);
    }

    async function submitJudgeRating(stars) {
      if (hasRatedCurrentSong) {
        showToast('You already rated this performance!');
        return;
      }
      vibrate([35, 30, 35]);
      const res = await fetch('/api/rate', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ rating: stars, clientId: clientId, guestName: getCurrentSingerName() })
      });
      const data = await res.json().catch(() => ({}));
      if (res.ok && data.success !== false) {
        hasRatedCurrentSong = true;
        document.querySelectorAll('.btn-star').forEach((btn, i) => {
          btn.classList.toggle('active-star', i < stars);
        });
        const fb = document.getElementById('judgeFeedback');
        if (fb) fb.innerText = 'Rated ' + stars + '/5 Stars — Thank you, Judge!';
        showToast('⭐ Rated ' + stars + '/5 Stars!');
        updateStatus();
      } else {
        showToast(data.error || 'Rating failed');
      }
    }

    async function triggerFx(name) {
      vibrate([45]);
      await fetch('/api/soundfx', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ sound: name })
      });
      showToast('DJ Drop: ' + name.toUpperCase() + ' 💥');
    }

    async function toggleFav(num, title, artist) {
      const idx = favorites.findIndex(f => f.number === num);
      const nextFav = idx < 0;
      if (!nextFav) {
        favorites.splice(idx, 1);
        showToast('Removed from Favorites');
      } else {
        favorites.push({ number: num, title: title, artist: artist });
        showToast('Added to Favorites ❤️');
      }
      localStorage.setItem('bossing_favs', JSON.stringify(favorites));
      try {
        await fetch('/api/songs/favorite', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ songNumber: num, favorite: nextFav })
        });
      } catch (e) {}
      activeRemotePage = 0;
      onSearch();
    }

    function renderFavorites() {
      const container = document.getElementById('favsList');
      if (favorites.length === 0) {
        container.innerHTML = '<div style="text-align:center; color:var(--text-dim); padding:20px;">No favorite songs saved yet.<br>Tap ❤️ on any song to save!</div>';
        return;
      }
      container.innerHTML = favorites.map(s => 
        '<div class="song-card">' +
          '<div class="song-info">' +
            '<div class="song-name"><span class="song-num-pill">#' + String(s.number).padStart(6, '0') + '</span>' + escapeHtml(s.title) + '</div>' +
            '<div class="song-artist">' + escapeHtml(s.artist) + '</div>' +
          '</div>' +
          '<div class="song-actions">' +
            '<button class="btn-fav active" onclick="toggleFav(' + s.number + ', \'' + escapeJs(s.title) + '\', \'' + escapeJs(s.artist) + '\')">❤️</button>' +
            '<button class="btn-act btn-act-play" onclick="playNow(' + s.number + ', \'' + escapeJs(s.title) + '\')">▶ Sing</button>' +
            '<button class="btn-act btn-act-rsv" onclick="reserve(' + s.number + ', \'' + escapeJs(s.title) + '\')">＋ RSV</button>' +
          '</div>' +
        '</div>'
      ).join('');
    }

    function renderQueue() {
      const container = document.getElementById('queueList');
      if (!currentQueue || currentQueue.length === 0) {
        container.innerHTML = '<div style="text-align:center; color:var(--text-dim); padding:24px;">No songs in queue.<br>Browse songbook to reserve!</div>';
        return;
      }
      container.innerHTML = currentQueue.map((q, idx) => {
        const canRemove = isAdmin || isQueueOwner(q.singerName);
        const battleTag = q.isBattle ? ' <span style="color:#FF9100; font-weight:900;">[BATTLE]</span>' : '';
        const dareTag = q.dare ? ' <span style="color:#FF5252; font-weight:900;">[DARE ' + q.dare.targetScore + '+]</span>' : '';
        return '<div class="queue-item">' +
          '<div class="queue-rank">#' + (idx + 1) + '</div>' +
          '<div class="queue-meta">' +
            '<div class="song-name">#' + String(q.number).padStart(6, '0') + ' ' + escapeHtml(q.title) + battleTag + dareTag + '</div>' +
            '<div class="song-artist">' + escapeHtml(q.artist) + '</div>' +
            '<div class="queue-singer">👤 ' + escapeHtml(q.singerName || 'Guest') + '</div>' +
          '</div>' +
          '<div>' +
            (isAdmin && idx > 0 ? '<button class="btn-queue-ctrl" onclick="moveQueue(' + idx + ',' + (idx - 1) + ')">▲</button>' : '') +
            (isAdmin && idx < currentQueue.length - 1 ? '<button class="btn-queue-ctrl" onclick="moveQueue(' + idx + ',' + (idx + 1) + ')">▼</button>' : '') +
            (canRemove ? '<button class="btn-queue-ctrl btn-del" onclick="removeQueue(' + idx + ')">✕</button>' : '') +
          '</div>' +
        '</div>';
      }).join('');
    }

    async function removeQueue(idx) {
      const res = await fetch('/api/queue/remove', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ index: idx, singerName: getCurrentSingerName(), adminKey: adminKey })
      });
      const data = await res.json().catch(() => ({}));
      if (res.ok && data.success !== false) {
        showToast('Removed from queue');
        updateStatus();
      } else {
        showToast('🔒 ' + (data.error || 'Only Host Admin or owner can remove'));
      }
    }

    async function moveQueue(from, to) {
      if (!isAdmin) {
        openAdminModal();
        return;
      }
      const res = await fetch('/api/queue/move', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ fromIndex: from, toIndex: to, adminKey: adminKey })
      });
      if (res.status === 403) {
        openAdminModal();
        return;
      }
      updateStatus();
    }

    async function clearAllQueue() {
      if (!isAdmin) {
        openAdminModal();
        return;
      }
      if (!confirm('Clear all queued songs?')) return;
      const res = await fetch('/api/queue/clear', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ adminKey: adminKey })
      });
      if (res.ok) {
        showToast('Queue cleared');
        updateStatus();
      } else {
        const data = await res.json().catch(() => ({}));
        showToast('🔒 ' + (data.error || 'Host Admin required'));
      }
    }

    function pressNum(d) {
      if (numpadBuffer.length < 6) {
        numpadBuffer += d;
        updateNumpadDisplay();
        vibrate([20]);
      }
    }
    function delNum() {
      if (numpadBuffer.length > 0) {
        numpadBuffer = numpadBuffer.slice(0, -1);
        updateNumpadDisplay();
      }
    }
    function clearNum() {
      numpadBuffer = '';
      updateNumpadDisplay();
    }
    async function updateNumpadDisplay() {
      document.getElementById('numpadDigits').innerText = numpadBuffer.padStart(6, '0');
      const num = parseInt(numpadBuffer, 10);
      if (num && num > 0) {
        const res = await fetch('/api/songs?q=' + num + '&limit=1');
        const list = await res.json();
        if (list && list.length > 0) {
          document.getElementById('numpadPreview').innerText = '🎵 ' + list[0].title + ' — ' + list[0].artist;
        } else {
          document.getElementById('numpadPreview').innerText = 'Song #' + numpadBuffer;
        }
      } else {
        document.getElementById('numpadPreview').innerText = 'Enter 6-digit song number';
      }
    }
    async function commitNum(action) {
      const num = parseInt(numpadBuffer, 10);
      if (!num || num <= 0) return;
      if (action === 'play') {
        await playNow(num, '#' + num);
      } else {
        await reserve(num, '#' + num);
      }
      numpadBuffer = '';
      updateNumpadDisplay();
    }

    async function sendCtrl(action) {
      const adminOnlyActions = ['stop', 'next', 'skip', 'next_song', 'clear_queue', 'toggle_mute', 'mute', 'vol_down', 'vol_up'];
      if (!isAdmin && (adminOnlyActions.includes(action) || action.startsWith('vol_'))) {
        showToast('🔒 Host Admin login required');
        openAdminModal();
        return;
      }
      vibrate([25]);
      const res = await fetch('/api/control', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ action: action, singerName: getCurrentSingerName(), adminKey: adminKey })
      });
      const data = await res.json().catch(() => ({}));
      if (res.status === 403 || data.success === false) {
        showToast('🔒 ' + (data.error || 'Host Admin required'));
        if (res.status === 403) openAdminModal();
        return;
      }
      updateStatus();
    }

    function showToast(msg) {
      const t = document.getElementById('toast');
      t.innerText = msg;
      t.className = 'toast show';
      setTimeout(() => t.className = 'toast', 1800);
    }

    function vibrate(pattern) {
      try { if (navigator.vibrate) navigator.vibrate(pattern); } catch(e) {}
    }

    function escapeHtml(s) {
      return (s || '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
    }
    function escapeJs(s) {
      return (s || '').replace(/\\/g, '\\\\').replace(/'/g, "\\'");
    }

    async function updateStatus() {
      try {
        const res = await fetch('/api/status?clientId=' + encodeURIComponent(clientId) + '&singer=' + encodeURIComponent(checkedInName || '') + '&avatar=' + encodeURIComponent(checkedInAvatar || '🎤'));
        const d = await res.json();

        if (d.sessionId) {
          if (activeServerSessionId && d.sessionId !== activeServerSessionId && isAdmin) {
            logoutAdmin(true, 'Host restarted — switched to Guest Mode');
            return;
          }
          activeServerSessionId = d.sessionId;
        }

        // Sync roster & party indicators
        latestPresence = Array.isArray(d.guestPresence) ? d.guestPresence : [];
        const rcEl = document.getElementById('rosterCountLabel');
        if (rcEl) rcEl.innerText = String(latestPresence.length);
        if (document.getElementById('rosterModal') && document.getElementById('rosterModal').classList.contains('open')) {
          renderRosterModal();
        }
        const comboEl = document.getElementById('partyComboBadge');
        if (comboEl) {
          comboEl.innerText = (d.reactionCombo && d.reactionCombo >= 3) ? ('🔥 ' + d.reactionCombo + 'x HYPE!') : 'Ready';
        }
        const crEl = document.getElementById('crowdRatingLiveText');
        if (crEl && d.crowdRating) {
          crEl.innerText = d.crowdRating.count > 0
            ? ('⭐ ' + d.crowdRating.average.toFixed(1) + '/5 (' + d.crowdRating.count + ' votes)')
            : 'No votes yet';
        }
        const songKey = (d.currentNumber || 0) + '|' + (d.currentSong || '');
        if (songKey !== lastRatedSongKey) {
          lastRatedSongKey = songKey;
          hasRatedCurrentSong = false;
          myBattleVote = 0;
          document.querySelectorAll('.btn-star').forEach(btn => btn.classList.remove('active-star'));
          const fb = document.getElementById('judgeFeedback');
          if (fb) fb.innerText = 'Tap 1-5 stars to rate the current singer!';
        }

        // Active Party Dare Banner
        const dareEl = document.getElementById('activeDareBanner');
        if (dareEl) {
          if (d.activeDare) {
            dareEl.style.display = 'block';
            dareEl.innerText = '🎯 DARE TARGET ' + d.activeDare.targetScore + '+ PTS • ' + d.activeDare.title + ' — Penalty: ' + (d.activeDare.penalty || d.activeDare.penaltyDesc || '');
          } else {
            dareEl.style.display = 'none';
          }
        }

        // Live Crowd Duet Battle Hype Deck
        const battleDeck = document.getElementById('battleHypeDeck');
        if (battleDeck) {
          if (d.isBattle) {
            battleDeck.style.display = 'block';
            const p1 = d.battleP1 || 'Player 1';
            const p2 = d.battleP2 || 'Player 2';
            const v1 = d.battleVotes1 || 0;
            const v2 = d.battleVotes2 || 0;
            document.getElementById('battleP1Status').innerText = p1 + ': ' + (d.duetPlayer1Score || 0) + ' pts';
            document.getElementById('battleP2Status').innerText = p2 + ': ' + (d.duetPlayer2Score || 0) + ' pts';
            const b1 = document.getElementById('btnVoteP1');
            const b2 = document.getElementById('btnVoteP2');
            b1.innerText = 'VOTE ' + p1 + ' (' + v1 + ')';
            b2.innerText = 'VOTE ' + p2 + ' (' + v2 + ')';
            b1.classList.toggle('voted', myBattleVote === 1);
            b2.classList.toggle('voted', myBattleVote === 2);
          } else {
            battleDeck.style.display = 'none';
          }
        }

        const prBadge = document.getElementById('partyRouletteBadge');
        if (prBadge && d.rouletteMode) {
          prBadge.innerText = String(d.rouletteMode).toUpperCase();
        }

        // Header Deck
        if (d.currentSong) {
          document.getElementById('nowPlayingTitle').innerText = d.currentSong;
          const kStr = d.currentKey ? ' [Key ' + (d.currentKey > 0 ? '+' : '') + d.currentKey + ']' : '';
          const tStr = d.currentTempo ? ' [Tempo ' + (d.currentTempo > 0 ? '+' : '') + (d.currentTempo * 2) + '%]' : '';
          const vPct = Math.round((d.volume || 0) * 100);
          const vStr = d.isMuted ? ' [MUTED]' : ' [Vol ' + vPct + '%]';
          const singerStr = d.currentSinger ? ('🎤 ' + d.currentSinger + ' • ') : '';
          document.getElementById('nowPlayingArtist').innerText = singerStr + (d.currentArtist || 'Playing') + kStr + tStr + vStr;
        }

        // Deck Melody Guide, Mute & Coin Mode
        const gMode = d.melodyGuideMode || (d.isMelodyMuted ? 'OFF' : 'AUTO');
        const melBtn = document.getElementById('btnMelodyRemote');
        if (melBtn) {
          melBtn.innerText = '🎵 Guide: ' + gMode;
          melBtn.style.color = (gMode === 'OFF') ? 'var(--accent-gold)' : 'var(--accent-blue)';
          melBtn.style.borderColor = (gMode === 'OFF') ? 'var(--accent-gold)' : 'var(--accent-blue)';
        }

        const muteBtn = document.getElementById('btnMuteRemote');
        if (muteBtn) {
          muteBtn.innerText = d.isMuted ? '🔇 MUTED' : '🔊 MUTE';
          muteBtn.style.color = d.isMuted ? 'var(--accent-red)' : 'var(--accent-blue)';
          muteBtn.style.borderColor = d.isMuted ? 'var(--accent-red)' : 'var(--accent-blue)';
        }

        if (d.isCoinMode) {
          document.getElementById('coinStatusPill').innerText = '🪙 Credits: ' + (d.coinCredits || 0);
          document.getElementById('coinStatusPill').style.borderColor = (d.coinCredits > 0) ? 'var(--accent-gold)' : 'var(--accent-red)';
          document.getElementById('coinStatusPill').style.color = (d.coinCredits > 0) ? 'var(--accent-gold)' : 'var(--accent-red)';
        } else {
          document.getElementById('coinStatusPill').innerText = '🪙 Freeplay';
          document.getElementById('coinStatusPill').style.borderColor = 'var(--accent-green)';
          document.getElementById('coinStatusPill').style.color = 'var(--accent-green)';
        }

        if (d.durationMs > 0) {
          const pct = Math.min(100, Math.max(0, Math.round((d.currentPositionMs / d.durationMs) * 100)));
          document.getElementById('nowProgress').style.width = pct + '%';
        } else {
          document.getElementById('nowProgress').style.width = '0%';
        }

        // Queue Badge & Sync
        currentQueue = d.queuedSongs || [];
        const badge = document.getElementById('queueBadge');
        if (currentQueue.length > 0) {
          badge.innerText = currentQueue.length;
          badge.style.display = 'block';
        } else {
          badge.style.display = 'none';
        }
        if (document.getElementById('tab-queue').classList.contains('active')) {
          renderQueue();
        }

        // Teleprompter
        const t1 = d.activeLine || (d.isPlaying ? '♪ ♪ ♪' : '♪ SELECT A SONG ♪');
        const t2 = d.nextLine || '';
        document.getElementById('teleBase').innerText = t1;
        document.getElementById('teleSwept').innerText = t1;
        document.getElementById('teleLine2').innerText = t2;
        const sweepPct = Math.round((d.sweepProgress || 0) * 100);
        document.getElementById('teleSwept').style.width = sweepPct + '%';

        const tcdBox = document.getElementById('teleCountdown');
        const cd = d.countdownRemaining || 0;
        if (cd > 0) {
          tcdBox.style.display = 'flex';
          for (let i = 1; i <= 4; i++) {
            const ball = document.getElementById('tcd' + i);
            if (ball) ball.className = (i === cd) ? 'tele-ball active' : 'tele-ball';
          }
        } else {
          tcdBox.style.display = 'none';
        }
      } catch(e) {}
    }

    initAdminMode();
    onSearch();
    setInterval(updateStatus, 80); // Smooth real-time teleprompter & queue polling
  </script>
</body>
</html>
""".trimIndent()

        val bytes = html.toByteArray(StandardCharsets.UTF_8)
        writeResponse(output, "200 OK", "text/html; charset=utf-8", bytes)
    }

    private fun serveStatus(output: OutputStream) {
        val nowMs = System.currentTimeMillis()
        val state = midiPlayer.playbackState.value
        val settings = onGetStageSettings?.invoke()
        val json = JSONObject()
        json.put("sessionId", serverSessionId)
        json.put("serverTimeMs", nowMs)
        json.put("isServerRunning", isRunning.get())
        json.put("serverUrl", serverUrl)
        json.put("localIpAddress", localIpAddress)
        json.put("activePort", activePort)
        json.put("connectedGuests", getConnectedGuestCount())
        json.put("isPlaying", state.isPlaying)
        json.put("currentPositionMs", state.currentPositionMs)
        json.put("durationMs", state.durationMs)
        json.put("currentKey", state.currentKey)
        json.put("currentTempo", state.currentTempo)
        json.put("currentSong", state.currentSong?.title ?: "SELECT A SONG")
        json.put("currentArtist", state.currentSong?.artist ?: "Artist: Standby")
        json.put("currentNumber", state.currentSong?.songNumber ?: 0)
        json.put("currentSinger", state.currentSinger ?: "")
        json.put("activeLine", state.activeLine?.text ?: "")
        json.put("nextLine", state.nextLine?.text ?: "")
        json.put("sweepProgress", state.sweepProgress)
        json.put("countdownRemaining", state.countdownRemaining)
        json.put("isScoreVisible", state.isScoreVisible)
        json.put("volume", state.volume)
        json.put("masterVolume", state.volume)
        json.put("isMuted", state.isMuted)
        json.put("isMelodyMuted", state.isMelodyMuted)
        json.put("melodyGuideMode", midiPlayer.melodyGuideMode)
        json.put("softGuideVolume", midiPlayer.softGuideVolume)
        json.put("guideMelodyVolume", midiPlayer.guideMelodyVolume)
        json.put("midiReverbLevel", midiPlayer.midiReverbLevel)
        json.put("bassBoostDb", midiPlayer.bassBoostDb)
        json.put("isVocalDuckingEnabled", midiPlayer.isVocalDuckingEnabled)
        json.put("scoringDifficulty", midiPlayer.scoringDifficulty)
        json.put("isCountdownEnabled", midiPlayer.isCountdownEnabled)
        json.put("isCoinMode", state.isCoinMode)
        json.put("coinCredits", state.coinCredits)
        json.put("hudMessage", midiPlayer.hudMessage.value ?: "")
        json.put("currentBgv", onGetCurrentBgvName?.invoke() ?: "Default")
        if (settings != null) {
            json.put("isPitchGuideEnabled", settings.isPitchGuideEnabled)
            json.put("is10FootStageModeEnabled", settings.is10FootStageModeEnabled)
            json.put("isBgvEnabled", settings.isBgvEnabled)
            json.put("bgvDimmerLevel", settings.bgvDimmerLevel)
            json.put("isLyricScrimEnabled", settings.isLyricScrimEnabled)
            json.put("isDuetBattleEnabled", settings.isDuetBattleEnabled)
            json.put("duetPlayer1Name", settings.duetPlayer1Name)
            json.put("duetPlayer2Name", settings.duetPlayer2Name)
            json.put("lyricStylePreset", settings.lyricStylePreset)
            json.put("lyricOutlineGlowIntensity", settings.lyricOutlineGlowIntensity)
        }

        val scoreState = midiPlayer.pitchScorer.scoreState.value
        json.put("isMicEnabled", scoreState.isMicEnabled)
        json.put("micLevel", scoreState.micLevel)
        json.put("isSinging", scoreState.isSinging)
        json.put("singerNoteName", scoreState.singerNoteName)
        json.put("targetNoteName", scoreState.targetNoteName)
        json.put("rating", scoreState.rating ?: "")
        json.put("runningScore", scoreState.runningScore)

        // Duet Battle & Live Crowd Voting State
        val duet = midiPlayer.scoreEngine.duetBattleState.value
        val battleVotes1 = midiPlayer.battleVoteManager.votes1
        val battleVotes2 = midiPlayer.battleVoteManager.votes2
        json.put("isBattle", duet.isEnabled)
        json.put("battleP1", duet.player1Name)
        json.put("battleP2", duet.player2Name)
        json.put("battleSinger1", duet.player1Name)
        json.put("battleSinger2", duet.player2Name)
        json.put("battleVotes1", battleVotes1)
        json.put("battleVotes2", battleVotes2)
        json.put("duetPlayer1Score", duet.player1Score)
        json.put("duetPlayer2Score", duet.player2Score)
        json.put("activeBattleTurn", duet.activeTurn.name)

        // Active 1v1 Dare & Song Roulette State
        state.activePartyDare?.let { dare ->
            json.put("activeDare", dareToJson(dare))
        }
        val rouletteSnap = onGetRouletteSnapshot?.invoke() ?: DesktopRouletteSnapshot(
            isOpen = fallbackRouletteOpen,
            mode = fallbackRouletteMode,
            isSpinning = false,
            lastResult = fallbackLastRouletteResult
        )
        json.put("isRouletteOpen", rouletteSnap.isOpen)
        json.put("rouletteMode", rouletteSnap.mode.apiKey)
        json.put("isRouletteSpinning", rouletteSnap.isSpinning)
        rouletteSnap.lastResult?.let { lastRes ->
            json.put("lastRouletteResult", rouletteResultToJson(lastRes))
        }

        val score = state.scoreResult
        if (score != null) {
            val scoreObj = JSONObject()
            scoreObj.put("score", score.score)
            scoreObj.put("title", score.title)
            scoreObj.put("greeting", score.greeting)
            scoreObj.put("trophyCount", score.trophyCount)
            score.battleMatch?.let { bm ->
                scoreObj.put(
                    "battleMatch",
                    JSONObject()
                        .put("singer1", bm.singer1)
                        .put("singer2", bm.singer2)
                        .put("score1", bm.score1)
                        .put("score2", bm.score2)
                        .put("baseScore1", bm.baseScore1)
                        .put("baseScore2", bm.baseScore2)
                        .put("votes1", bm.votes1)
                        .put("votes2", bm.votes2)
                        .put("bonus1", bm.bonus1)
                        .put("bonus2", bm.bonus2)
                        .put("winnerIndex", bm.winnerIndex)
                        .put("winnerName", bm.winnerName)
                )
            }
            score.dareEvaluation?.let { de ->
                scoreObj.put(
                    "dareEvaluation",
                    JSONObject()
                        .put("score", de.score)
                        .put("targetScore", de.targetScore)
                        .put("dareTitle", de.dareTitle)
                        .put("penaltyDesc", de.penaltyDesc)
                        .put("passed", de.passed)
                        .put("immunity", de.immunity)
                        .put("verdictTitle", de.verdictTitle)
                        .put("verdictDetail", de.verdictDetail)
                )
            }
            json.put("scoreResult", scoreObj)
        }

        // Queue & Up Next
        val qArr = JSONArray()
        val queueSingers = mutableListOf<String>()
        synchronized(reservationQueue) {
            json.put("queueCount", reservationQueue.size)
            reservationQueue.forEach { q ->
                val o = JSONObject()
                o.put("index", q.index)
                o.put("number", q.number)
                o.put("title", q.title)
                o.put("artist", q.artist)
                o.put("singerName", q.singerName)
                o.put("isBattle", q.isBattleTrack)
                q.resolvedBattlePair()?.let { (p1, p2) ->
                    o.put("battleP1", p1)
                    o.put("battleP2", p2)
                }
                q.dare?.let { d -> o.put("dare", dareToJson(d)) }
                qArr.put(o)
                if (q.singerName.isNotBlank()) queueSingers.add(q.singerName)
            }
            val nextSong = reservationQueue.firstOrNull()
            if (nextSong != null) {
                val upObj = JSONObject()
                    .put("number", nextSong.number)
                    .put("title", nextSong.title)
                    .put("artist", nextSong.artist)
                    .put("singerName", nextSong.singerName)
                    .put("isBattle", nextSong.isBattleTrack)
                nextSong.resolvedBattlePair()?.let { (p1, p2) ->
                    upObj.put("battleP1", p1)
                    upObj.put("battleP2", p2)
                }
                nextSong.dare?.let { d -> upObj.put("dare", dareToJson(d)) }
                json.put("upNext", upObj)
            }
        }
        json.put("queuedSongs", qArr)

        // Stage intro & Up-Next visibility metadata for /stage mirror
        val firstLyricMs = state.lyricsData.lines.firstOrNull()?.timestampMs ?: Long.MAX_VALUE
        val introCutoffMs = DesktopSongIntroTimingHelper.calculateCutoffMs(firstLyricMs)
        val showIntro = DesktopSongIntroTimingHelper.shouldShowIntro(
            isSongActive = state.isPlaying && state.currentSong != null && !state.isScoreVisible,
            currentPositionMs = state.currentPositionMs,
            cutoffMs = introCutoffMs
        )
        json.put("isIntroVisible", showIntro)
        val showUpNext = DesktopUpNextHelper.shouldShowUpNext(
            isPlaying = state.isPlaying,
            isScoreVisible = state.isScoreVisible,
            currentPositionMs = state.currentPositionMs,
            durationMs = state.durationMs,
            hasNextSong = qArr.length() > 0,
            isIntroVisible = showIntro
        )
        json.put("isUpNextVisible", showUpNext)

        // Active Singers & Guest Presence
        val combinedSingers = LinkedHashMap<String, String>()
        synchronized(checkedInSingers) {
            checkedInSingers.forEach { s ->
                val norm = normalizeSingerForOwnership(s).ifBlank { s.lowercase(Locale.ROOT) }
                combinedSingers.putIfAbsent(norm, s)
            }
        }
        val curSinger = state.currentSinger?.trim()
        if (!curSinger.isNullOrBlank()) {
            val norm = normalizeSingerForOwnership(curSinger).ifBlank { curSinger.lowercase(Locale.ROOT) }
            combinedSingers.putIfAbsent(norm, curSinger)
        }
        queueSingers.forEach { s ->
            val norm = normalizeSingerForOwnership(s).ifBlank { s.lowercase(Locale.ROOT) }
            combinedSingers.putIfAbsent(norm, s)
        }
        val activeSingersArr = JSONArray()
        combinedSingers.values.forEach { activeSingersArr.put(it) }
        json.put("activeSingers", activeSingersArr)

        guestPresenceSessions.entries.removeIf { (nowMs - it.value.lastActiveMs) > PRESENCE_RETENTION_WINDOW_MS }
        val presenceArr = JSONArray()
        val seenNormSingers = HashSet<String>()
        for (sess in guestPresenceSessions.values) {
            val isOnline = (nowMs - sess.lastActiveMs) <= PRESENCE_ONLINE_WINDOW_MS
            val isReg = sess.currentSingerTag.isNotBlank()
            val norm = normalizeSingerForOwnership(sess.currentSingerTag)
            if (norm.isNotBlank()) seenNormSingers.add(norm)
            val displayName = if (isReg) sess.currentSingerTag else "Guest"
            presenceArr.put(
                JSONObject()
                    .put("clientId", sess.clientId)
                    .put("name", displayName)
                    .put("singerName", displayName)
                    .put("avatar", sess.avatar)
                    .put("isOnline", isOnline)
                    .put("lastSeenMs", sess.lastActiveMs)
                    .put("isRegistered", isReg)
            )
        }
        synchronized(checkedInSingers) {
            for (s in checkedInSingers) {
                val norm = normalizeSingerForOwnership(s)
                if (norm.isNotBlank() && norm !in seenNormSingers) {
                    val av = checkedInAvatars[norm] ?: "🎤"
                    presenceArr.put(
                        JSONObject()
                            .put("clientId", "")
                            .put("name", s)
                            .put("singerName", s)
                            .put("avatar", av)
                            .put("isOnline", false)
                            .put("lastSeenMs", 0L)
                            .put("isRegistered", true)
                    )
                }
            }
        }
        json.put("guestPresence", presenceArr)

        // Live Crowd Reactions & Combo
        val (reactions, combo) = getActiveLiveReactions(nowMs)
        json.put("reactionCombo", combo)
        val reactArr = JSONArray()
        reactions.forEach { r ->
            reactArr.put(
                JSONObject()
                    .put("id", r.id)
                    .put("emoji", r.emoji)
                    .put("label", r.label)
                    .put("type", r.type.name)
                    .put("senderName", r.senderName ?: "")
                    .put("clientId", r.clientId ?: "")
                    .put("timestampMs", r.timestampMs)
                    .put("startXFraction", r.startXFraction.toDouble())
            )
        }
        json.put("liveReactions", reactArr)

        // TV Greeting Marquee Queue
        val (curGreeting, pendingGreetings) = getActiveGreetingState(nowMs)
        fun greetingToJson(g: DesktopLiveGreeting): JSONObject {
            return JSONObject()
                .put("id", g.id)
                .put("message", g.message)
                .put("senderName", g.senderName ?: "")
                .put("type", g.type.name)
                .put("timestampMs", g.timestampMs)
                .put("durationMs", g.durationMs)
        }
        if (curGreeting != null) {
            json.put("currentGreeting", greetingToJson(curGreeting))
        }
        val greetArr = JSONArray()
        if (curGreeting != null) greetArr.put(greetingToJson(curGreeting))
        pendingGreetings.forEach { greetArr.put(greetingToJson(it)) }
        json.put("activeGreetings", greetArr)
        json.put("greetingQueueCount", greetArr.length())

        // Crowd Rating Aggregation
        val mgr = midiPlayer.crowdRatingManager
        val crowdRatingObj = JSONObject()
            .put("average", mgr.averageRating.toDouble())
            .put("count", mgr.voteCount)
            .put("praise", mgr.audiencePraiseLabel)
        json.put("crowdRating", crowdRatingObj)
        json.put("crowdRatingAvg", mgr.averageRating.toDouble())
        json.put("crowdRatingCount", mgr.voteCount)

        writeResponse(output, "200 OK", "application/json", json.toString().toByteArray(StandardCharsets.UTF_8))
    }

    private fun serveStageHtml(output: OutputStream) {
        val html = """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width, initial-scale=1.0">
  <title>BosSingKaraokePC Stage View</title>
  <style>
    * { box-sizing: border-box; margin: 0; padding: 0; }
    body { background: #000; overflow: hidden; width: 100vw; height: 100vh; font-family: "Segoe UI", sans-serif; color: #FFF; }
    #bgv { position: absolute; width: 100%; height: 100%; object-fit: cover; z-index: 1; filter: brightness(0.7); }
    .stage-overlay { position: absolute; top: 0; left: 0; width: 100%; height: 100%; z-index: 10; display: flex; flex-direction: column; justify-content: space-between; padding: 28px 48px 66px 48px; pointer-events: none; }
    .marquee-pill { align-self: center; background: rgba(0,0,0,0.75); border: 2px solid #00BFFF; border-radius: 30px; padding: 8px 32px; color: #FFF; font-size: 1.25rem; font-weight: 700; box-shadow: 0 4px 20px rgba(0,191,255,0.4); }
    .intro-banner { position: absolute; top: 86px; left: 50%; transform: translateX(-50%); z-index: 15; background: linear-gradient(180deg, rgba(31,15,8,0.94), rgba(15,23,42,0.94)); border: 2px solid #FFD700; border-radius: 20px; padding: 14px 28px; text-align: center; box-shadow: 0 0 28px rgba(255,215,0,0.45); display: none; min-width: 360px; max-width: 78vw; }
    .intro-badge { display: inline-block; background: linear-gradient(90deg, #FF9100, #FFD700); color: #080B12; font-size: 0.78rem; font-weight: 900; padding: 3px 12px; border-radius: 999px; letter-spacing: 1px; margin-bottom: 6px; }
    .intro-singer { font-size: 1.85rem; font-weight: 900; color: #FFD700; margin-bottom: 2px; }
    .intro-song { font-size: 1.05rem; font-weight: 600; color: #E8EDF5; }
    .upnext-banner { position: absolute; top: 84px; left: 50%; transform: translateX(-50%); z-index: 14; background: rgba(11,19,38,0.92); border: 2px solid #00E5FF; border-radius: 999px; padding: 8px 20px; display: none; align-items: center; gap: 10px; box-shadow: 0 0 20px rgba(0,229,255,0.4); max-width: 85vw; }
    .upnext-badge { background: linear-gradient(90deg, #FFD700, #FF9100); color: #0B101C; font-size: 0.78rem; font-weight: 900; padding: 3px 10px; border-radius: 999px; }
    .upnext-text { font-size: 1rem; font-weight: 700; color: #FFF; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
    .upnext-cta { font-size: 0.78rem; font-weight: 800; color: #00E676; border: 1px solid rgba(0,230,118,0.6); border-radius: 999px; padding: 2px 9px; }
    .countdown-box { align-self: center; display: flex; gap: 18px; margin-top: 20px; }
    .countdown-ball { width: 64px; height: 64px; border-radius: 50%; background: #162035; color: #FFF; font-size: 1.8rem; font-weight: 900; display: flex; align-items: center; justify-content: center; border: 3px solid #23304A; transition: 0.2s; }
    .countdown-ball.active { background: #FFD700; color: #080B12; border-color: #FFF; transform: scale(1.18); box-shadow: 0 0 24px #FFD700; }
    .lyrics-container { width: 100%; text-align: center; margin-bottom: 32px; }
    .lyric-line-1 { font-size: 3.2rem; font-weight: 900; position: relative; display: inline-block; color: #00BFFF; text-shadow: -3px -3px 0 #000, 3px -3px 0 #000, -3px 3px 0 #000, 3px 3px 0 #000; letter-spacing: 1px; }
    .lyric-swept { position: absolute; top: 0; left: 0; color: #FFD700; overflow: hidden; white-space: nowrap; width: 0%; text-shadow: -3px -3px 0 #442200, 3px -3px 0 #442200, -3px 3px 0 #442200, 3px 3px 0 #442200; }
    .lyric-line-2 { font-size: 2.1rem; font-weight: 700; color: #CFD8DC; margin-top: 14px; text-shadow: -2px -2px 0 #000, 2px -2px 0 #000, -2px 2px 0 #000, 2px 2px 0 #000; }
    .score-card { position: absolute; top: 50%; left: 50%; transform: translate(-50%, -50%); z-index: 25; background: rgba(8, 11, 18, 0.92); border: 3px solid #FFD700; border-radius: 28px; padding: 36px 64px; text-align: center; box-shadow: 0 0 40px rgba(255,215,0,0.6); display: none; }
    .score-title { color: #00BFFF; font-size: 1.6rem; font-weight: 800; margin-bottom: 8px; letter-spacing: 2px; }
    .score-digits { font-family: "Courier New", monospace; font-size: 6.5rem; font-weight: 900; color: #FFD700; text-shadow: 0 0 30px #FFD700; margin: 4px 0; }
    .score-stars { color: #00F5A0; font-size: 2.4rem; margin-bottom: 12px; }
    .score-greet { color: #FFF; font-size: 1.5rem; font-weight: 700; }
    .score-crowd-pill { margin-top: 14px; display: none; background: rgba(255,215,0,0.12); border: 1.5px solid #FFD700; border-radius: 999px; padding: 6px 18px; color: #FFD700; font-size: 1rem; font-weight: 800; }
    .reaction-layer { position: absolute; inset: 0; z-index: 18; pointer-events: none; overflow: hidden; }
    .reaction-particle { position: absolute; bottom: 14%; text-align: center; animation: floatReaction 2.5s linear forwards; }
    .reaction-emoji { font-size: 2.6rem; filter: drop-shadow(0 0 10px rgba(0,245,160,0.6)); }
    .reaction-sender { margin-top: 2px; background: rgba(14,20,36,0.88); border: 1px solid #00BFFF; border-radius: 10px; padding: 2px 8px; font-size: 0.72rem; font-weight: 700; color: #00F5A0; white-space: nowrap; }
    @keyframes floatReaction {
      0% { transform: translateY(0) scale(0.5); opacity: 0; }
      15% { transform: translateY(-60px) scale(1.2); opacity: 1; }
      75% { transform: translateY(-340px) scale(1.0); opacity: 1; }
      100% { transform: translateY(-480px) scale(1.15); opacity: 0; }
    }
    .combo-badge { position: absolute; right: 28px; bottom: 72px; z-index: 20; display: none; align-items: center; gap: 6px; padding: 8px 16px; border-radius: 16px; border: 1.5px solid #FFF; background: linear-gradient(90deg, #D50000, #FF6D00, #FFD600); color: #FFF; font-size: 1rem; font-weight: 900; box-shadow: 0 0 18px rgba(255,145,0,0.7); }
    .stage-dare-badge { position: absolute; top: 82px; left: 50%; transform: translateX(-50%); z-index: 16; display: none; align-items: center; gap: 10px; background: rgba(34,10,16,0.92); border: 2px solid #FF5252; border-radius: 999px; padding: 6px 18px; color: #FFE5E5; font-size: 0.9rem; font-weight: 800; box-shadow: 0 0 16px rgba(255,82,82,0.45); max-width: 82vw; }
    .stage-battle-bar { position: absolute; top: 128px; left: 50%; transform: translateX(-50%); z-index: 15; display: none; flex-direction: column; gap: 5px; width: min(640px, 86vw); background: rgba(13,19,34,0.90); border: 1.5px solid #283750; border-radius: 12px; padding: 8px 14px; }
    .stage-battle-row { display: flex; justify-content: space-between; align-items: center; font-size: 0.88rem; font-weight: 800; }
    .stage-battle-tracks { display: flex; align-items: center; gap: 8px; }
    .stage-battle-track { flex: 1; height: 10px; background: #161E2E; border-radius: 6px; overflow: hidden; }
    .stage-battle-fill-p1 { height: 100%; background: linear-gradient(90deg, #00B4D8, #00F5FF); width: 2%; }
    .stage-battle-fill-p2 { height: 100%; background: linear-gradient(90deg, #FF5252, #FF1744); width: 2%; margin-left: auto; }
    .score-battle-match { margin-top: 12px; display: none; background: rgba(16,24,42,0.92); border: 1.5px solid #FF9100; border-radius: 14px; padding: 10px 16px; font-size: 0.96rem; }
    .score-dare-verdict { margin-top: 10px; display: none; border-radius: 12px; padding: 8px 14px; font-size: 0.92rem; font-weight: 800; }
    .greeting-bar { position: absolute; left: 32px; right: 32px; bottom: 14px; z-index: 22; height: 44px; display: none; align-items: center; gap: 12px; padding: 0 14px; border-radius: 22px; background: rgba(15,23,42,0.94); border: 2px solid #FFD700; box-shadow: 0 0 18px rgba(255,215,0,0.4); overflow: hidden; }
    .greeting-badge { flex-shrink: 0; background: linear-gradient(90deg, #FFB300, #FF6D00); color: #080B12; font-size: 0.78rem; font-weight: 900; padding: 4px 10px; border-radius: 10px; letter-spacing: 0.8px; }
    .greeting-track { flex: 1; overflow: hidden; white-space: nowrap; }
    .greeting-text { display: inline-block; padding-left: 100%; font-size: 1.05rem; font-weight: 700; color: #FFF; animation: marqueeScroll 8s linear infinite; }
    @keyframes marqueeScroll {
      0% { transform: translateX(0); }
      100% { transform: translateX(-100%); }
    }
  </style>
</head>
<body>
  <video id="bgv" autoplay loop muted playsinline src="/api/bgv"></video>

  <div class="stage-overlay">
    <div class="marquee-pill" id="marqueeText">BOS-SING ARCADIA KARAOKE</div>

    <div class="countdown-box" id="countdownBox" style="display:none;">
      <div class="countdown-ball" id="cd4">4</div>
      <div class="countdown-ball" id="cd3">3</div>
      <div class="countdown-ball" id="cd2">2</div>
      <div class="countdown-ball" id="cd1">1</div>
    </div>

    <div class="lyrics-container">
      <div>
        <div class="lyric-line-1" id="line1">
          <span id="line1Base">SELECT A SONG</span>
          <span class="lyric-swept" id="line1Swept">SELECT A SONG</span>
        </div>
      </div>
      <div class="lyric-line-2" id="line2"></div>
    </div>
  </div>

  <div class="intro-banner" id="introBanner">
    <div class="intro-badge">NEXT ON STAGE</div>
    <div class="intro-singer" id="introSinger">NOW SINGING</div>
    <div class="intro-song" id="introSong"></div>
  </div>

  <div class="upnext-banner" id="upNextBanner">
    <span class="upnext-badge">UP NEXT</span>
    <span class="upnext-text" id="upNextText"></span>
    <span class="upnext-cta">Grab the mic!</span>
  </div>

  <div class="stage-dare-badge" id="stageDareBadge"></div>
  <div class="stage-battle-bar" id="stageBattleBar">
    <div class="stage-battle-row">
      <span style="color:#00F5FF;" id="stageBattleP1Label">Player 1</span>
      <span style="color:#FFD700; font-size:0.78rem;" id="stageBattleVotesLabel">VOTES: 0 vs 0</span>
      <span style="color:#FF5252;" id="stageBattleP2Label">Player 2</span>
    </div>
    <div class="stage-battle-tracks">
      <div class="stage-battle-track"><div class="stage-battle-fill-p1" id="stageBattleP1Fill"></div></div>
      <span style="color:#FFD700; font-weight:900; font-size:0.78rem;">VS</span>
      <div class="stage-battle-track"><div class="stage-battle-fill-p2" id="stageBattleP2Fill"></div></div>
    </div>
  </div>

  <div class="reaction-layer" id="reactionLayer"></div>
  <div class="combo-badge" id="comboBadge">0x HYPE!</div>

  <div class="greeting-bar" id="greetingBar">
    <div class="greeting-badge" id="greetingBadge">GREETING</div>
    <div class="greeting-track"><span class="greeting-text" id="greetingText"></span></div>
  </div>

  <div class="score-card" id="scoreCard">
    <div class="score-title">* BOS-SING ARCADIA SCORE *</div>
    <div class="score-digits" id="scoreVal">98</div>
    <div class="score-stars" id="scoreStars">★★★★★</div>
    <div class="score-greet" id="scoreGreet">WHAT A NICE VOICE!</div>
    <div class="score-battle-match" id="scoreBattleMatch"></div>
    <div class="score-dare-verdict" id="scoreDareVerdict"></div>
    <div class="score-crowd-pill" id="scoreCrowdRating"></div>
  </div>

  <script>
    const seenReactionIds = new Set();
    let lastGreetingId = '';

    function spawnReaction(r) {
      const layer = document.getElementById('reactionLayer');
      if (!layer) return;
      const el = document.createElement('div');
      el.className = 'reaction-particle';
      const xPct = Math.max(58, Math.min(90, Math.round((r.startXFraction || 0.78) * 100)));
      el.style.left = xPct + '%';
      const emojiDiv = document.createElement('div');
      emojiDiv.className = 'reaction-emoji';
      emojiDiv.innerText = r.emoji || r.label || '*';
      el.appendChild(emojiDiv);
      if (r.senderName) {
        const nameDiv = document.createElement('div');
        nameDiv.className = 'reaction-sender';
        nameDiv.innerText = r.senderName;
        el.appendChild(nameDiv);
      }
      layer.appendChild(el);
      setTimeout(() => el.remove(), 2600);
    }

    async function poll() {
      try {
        const res = await fetch('/api/status');
        const d = await res.json();

        // Marquee
        if (d.currentSong && d.currentSong !== 'SELECT A SONG') {
          const num = String(d.currentNumber).padStart(6, '0');
          const singerSuffix = d.currentSinger ? (' [' + d.currentSinger + ']') : '';
          document.getElementById('marqueeText').innerText = '[' + num + '] ' + d.currentSong + ' - ' + d.currentArtist + singerSuffix;
        } else {
          document.getElementById('marqueeText').innerText = 'BOS-SING ARCADIA KARAOKE';
        }

        // Stage Intro Banner
        const introEl = document.getElementById('introBanner');
        if (d.isIntroVisible && d.currentSong && d.currentSong !== 'SELECT A SONG') {
          introEl.style.display = 'block';
          document.getElementById('introSinger').innerText = d.currentSinger || 'NOW SINGING';
          document.getElementById('introSong').innerText = d.currentSong + (d.currentArtist ? (' - ' + d.currentArtist) : '');
        } else {
          introEl.style.display = 'none';
        }

        // Up Next Alert Banner
        const upEl = document.getElementById('upNextBanner');
        if (d.isUpNextVisible && d.upNext) {
          upEl.style.display = 'flex';
          const sName = d.upNext.singerName ? (d.upNext.singerName + ' - ') : '';
          document.getElementById('upNextText').innerText = sName + "'" + d.upNext.title + "'";
        } else {
          upEl.style.display = 'none';
        }

        // Live Reactions + Combo
        if (Array.isArray(d.liveReactions)) {
          d.liveReactions.forEach(r => {
            if (r.id && !seenReactionIds.has(r.id)) {
              seenReactionIds.add(r.id);
              spawnReaction(r);
            }
          });
          if (seenReactionIds.size > 150) seenReactionIds.clear();
        }
        const comboEl = document.getElementById('comboBadge');
        if ((d.reactionCombo || 0) >= 3) {
          comboEl.style.display = 'flex';
          comboEl.innerText = d.reactionCombo + 'x HYPE!';
        } else {
          comboEl.style.display = 'none';
        }

        // TV Greeting Marquee
        const gBar = document.getElementById('greetingBar');
        if (d.currentGreeting) {
          gBar.style.display = 'flex';
          if (d.currentGreeting.id !== lastGreetingId) {
            lastGreetingId = d.currentGreeting.id;
            const gSender = d.currentGreeting.senderName ? (' -- from ' + d.currentGreeting.senderName) : '';
            document.getElementById('greetingBadge').innerText = d.currentGreeting.type === 'CHECK_IN' ? 'WELCOME' : 'GREETING';
            document.getElementById('greetingText').innerText = d.currentGreeting.message + gSender;
          }
        } else {
          gBar.style.display = 'none';
          lastGreetingId = '';
        }

        // Countdown
        const cdBox = document.getElementById('countdownBox');
        if (d.countdownRemaining > 0 && !d.isScoreVisible) {
          cdBox.style.display = 'flex';
          [1,2,3,4].forEach(n => {
            const el = document.getElementById('cd' + n);
            el.className = (n === d.countdownRemaining) ? 'countdown-ball active' : 'countdown-ball';
          });
        } else {
          cdBox.style.display = 'none';
        }

        // Lyrics
        if (!d.isScoreVisible) {
          const l1 = d.activeLine || (d.isPlaying ? '♪ ♪ ♪' : 'SELECT A SONG TO SING');
          const l2 = d.nextLine || '';
          document.getElementById('line1Base').innerText = l1;
          document.getElementById('line1Swept').innerText = l1;
          document.getElementById('line2').innerText = l2;
          const sweepPct = Math.round((d.sweepProgress || 0) * 100);
          document.getElementById('line1Swept').style.width = sweepPct + '%';
        }

        // Active Party Dare Badge & Live Duet Battle Bar
        const sdBadge = document.getElementById('stageDareBadge');
        if (d.activeDare && !d.isScoreVisible) {
          sdBadge.style.display = 'flex';
          sdBadge.innerText = '[TARGET ' + d.activeDare.targetScore + '+ PTS] ' + d.activeDare.title + ' - Penalty: ' + (d.activeDare.penalty || d.activeDare.penaltyDesc || '');
        } else {
          sdBadge.style.display = 'none';
        }

        const sbBar = document.getElementById('stageBattleBar');
        if (d.isBattle && !d.isScoreVisible) {
          sbBar.style.display = 'flex';
          const p1 = d.battleP1 || 'Player 1';
          const p2 = d.battleP2 || 'Player 2';
          const s1 = d.duetPlayer1Score || 0;
          const s2 = d.duetPlayer2Score || 0;
          document.getElementById('stageBattleP1Label').innerText = p1 + ' | ' + s1;
          document.getElementById('stageBattleP2Label').innerText = s2 + ' | ' + p2;
          document.getElementById('stageBattleVotesLabel').innerText = 'CROWD VOTES: ' + (d.battleVotes1 || 0) + ' vs ' + (d.battleVotes2 || 0);
          document.getElementById('stageBattleP1Fill').style.width = Math.max(2, Math.min(100, s1)) + '%';
          document.getElementById('stageBattleP2Fill').style.width = Math.max(2, Math.min(100, s2)) + '%';
        } else {
          sbBar.style.display = 'none';
        }

        // Score Card + Battle Match Breakdown + Dare Verdict + Crowd Rating
        const sc = document.getElementById('scoreCard');
        if (d.isScoreVisible && d.scoreResult) {
          sc.style.display = 'block';
          document.getElementById('scoreVal').innerText = d.scoreResult.score;
          document.getElementById('scoreStars').innerText = '★'.repeat(d.scoreResult.trophyCount || 5);
          document.getElementById('scoreGreet').innerText = d.scoreResult.greeting;

          const bmEl = document.getElementById('scoreBattleMatch');
          const bm = d.scoreResult.battleMatch;
          if (bm) {
            bmEl.style.display = 'block';
            const winBanner = bm.winnerIndex === 0 ? 'DRAW MATCH!' : ('WINNER: ' + bm.winnerName);
            bmEl.innerHTML = '<div style="color:#FFD700;font-weight:900;margin-bottom:4px;">' + winBanner + '</div>' +
              '<div><span style="color:#00F5FF;font-weight:800;">' + bm.singer1 + ': ' + bm.score1 + ' pts</span> (base ' + bm.baseScore1 + ' +' + bm.bonus1 + ', ' + bm.votes1 + ' votes) &nbsp;VS&nbsp; ' +
              '<span style="color:#FF5252;font-weight:800;">' + bm.singer2 + ': ' + bm.score2 + ' pts</span> (base ' + bm.baseScore2 + ' +' + bm.bonus2 + ', ' + bm.votes2 + ' votes)</div>';
          } else {
            bmEl.style.display = 'none';
          }

          const dvEl = document.getElementById('scoreDareVerdict');
          const dv = d.scoreResult.dareEvaluation;
          if (dv) {
            dvEl.style.display = 'block';
            dvEl.style.background = dv.passed ? 'rgba(0,230,118,0.16)' : 'rgba(255,82,82,0.18)';
            dvEl.style.border = dv.passed ? '1.5px solid #00E676' : '1.5px solid #FF5252';
            dvEl.style.color = dv.passed ? '#A7F3D0' : '#FFB4B4';
            dvEl.innerText = dv.verdictTitle + ' — ' + dv.verdictDetail;
          } else {
            dvEl.style.display = 'none';
          }

          const crowdEl = document.getElementById('scoreCrowdRating');
          if (d.crowdRating && d.crowdRating.count > 0) {
            crowdEl.style.display = 'inline-block';
            const praise = d.crowdRating.praise ? (' - ' + d.crowdRating.praise) : '';
            crowdEl.innerText = 'CROWD RATING: ' + Number(d.crowdRating.average).toFixed(1) + ' / 5.0 (' + d.crowdRating.count + ' votes)' + praise;
          } else {
            crowdEl.style.display = 'none';
          }
        } else {
          sc.style.display = 'none';
        }
      } catch(e) {}
    }
    setInterval(poll, 45); // 22 FPS status poll for ultra-fluid lyric sweep
    window.addEventListener('click', () => {
      const v = document.getElementById('bgv');
      if (v) v.play().catch(()=>{});
    });
  </script>
</body>
</html>
""".trimIndent()
        writeResponse(output, "200 OK", "text/html; charset=utf-8", html.toByteArray(StandardCharsets.UTF_8))
    }

    private fun serveBgvVideo(output: OutputStream) {
        val videoFile = repository.getActiveBgvVideo()

        if (videoFile != null) {
            try {
                val len = videoFile.length()
                val header = "HTTP/1.1 200 OK\r\n" +
                        "Content-Type: video/mp4\r\n" +
                        "Content-Length: $len\r\n" +
                        "Accept-Ranges: bytes\r\n" +
                        "Connection: close\r\n\r\n"
                output.write(header.toByteArray(StandardCharsets.US_ASCII))
                FileInputStream(videoFile).use { fis ->
                    fis.copyTo(output)
                }
            } catch (_: Exception) {}
        } else {
            writeResponse(output, "404 Not Found", "text/plain", "No BGV videos found".toByteArray())
        }
    }

    private fun serveSongbook(output: OutputStream, queryStr: String) {
        val groupParam = extractQueryParam(queryStr, "group").trim().lowercase(Locale.US)
        val groupBy = if (groupParam == "category" || groupParam == "categories") {
            SongbookGrouping.CATEGORY
        } else {
            SongbookGrouping.ALPHABETICAL
        }
        val songs = repository.getAllSongs()
        val bytes = SongbookExporter.getOrGenerateHtmlSongbookBytes(songs, groupBy)
        writeResponse(output, "200 OK", "text/html; charset=utf-8", bytes)
    }

    private fun serveSongs(output: OutputStream, queryStr: String) {
        val q = extractQueryParam(queryStr, "q").trim()
        val letter = extractQueryParam(queryStr, "letter").trim().ifBlank { "ALL" }
        val rawCategory = extractQueryParam(queryStr, "category").trim()
        val filter = extractQueryParam(queryStr, "filter").trim().ifBlank { "ALL" }
        val page = (extractQueryParam(queryStr, "page").toIntOrNull() ?: 0).coerceAtLeast(0)
        val limit = (extractQueryParam(queryStr, "limit").toIntOrNull() ?: 50).coerceIn(1, 100)

        val resolvedAlias = if (rawCategory.isBlank() && q.isNotBlank() && letter.equals("ALL", ignoreCase = true)) {
            CategoryFilterMatchers.resolveCategoryKey(q)
        } else {
            null
        }
        val effectiveCategory = rawCategory.ifBlank { resolvedAlias ?: "" }
        val effectiveQuery = if (resolvedAlias != null) "" else q

        val results = repository.getCatalogPage(
            query = effectiveQuery,
            letter = letter,
            category = effectiveCategory,
            filterMode = filter,
            page = page,
            limit = limit
        )

        val arr = JSONArray()
        results.forEach { s ->
            val obj = JSONObject()
            obj.put("number", s.songNumber)
            obj.put("title", s.title)
            obj.put("artist", s.artist)
            obj.put("isFavorite", repository.isFavorite(s.songNumber))
            obj.put("playCount", repository.getPlayCount(s.songNumber))
            arr.put(obj)
        }
        writeResponse(output, "200 OK", "application/json", arr.toString().toByteArray(StandardCharsets.UTF_8))
    }

    private fun handleToggleFavorite(output: OutputStream, body: String) {
        val json = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
        val songNum = json.optInt("songNumber", -1)
        if (songNum <= 0) {
            writeResponse(output, "400 Bad Request", "application/json", """{"success":false,"error":"Invalid songNumber"}""".toByteArray())
            return
        }
        val nextFav = if (json.has("favorite")) {
            val target = json.optBoolean("favorite", true)
            repository.metadataStore.setFavorite(songNum, target)
            target
        } else {
            repository.toggleFavorite(songNum)
        }
        val resp = JSONObject()
            .put("success", true)
            .put("songNumber", songNum)
            .put("isFavorite", nextFav)
            .toString()
        writeResponse(output, "200 OK", "application/json", resp.toByteArray(StandardCharsets.UTF_8))
    }

    private fun handleSetHidden(output: OutputStream, body: String) {
        val json = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
        val songNum = json.optInt("songNumber", -1)
        if (songNum <= 0) {
            writeResponse(output, "400 Bad Request", "application/json", """{"success":false,"error":"Invalid songNumber"}""".toByteArray())
            return
        }
        val hidden = json.optBoolean("hidden", true)
        repository.setHidden(songNum, hidden)
        SongbookExporter.invalidateCache()
        val resp = JSONObject()
            .put("success", true)
            .put("songNumber", songNum)
            .put("isHidden", hidden)
            .toString()
        writeResponse(output, "200 OK", "application/json", resp.toByteArray(StandardCharsets.UTF_8))
    }

    private fun handleUpdateMetadata(output: OutputStream, body: String) {
        val json = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
        val songNum = json.optInt("songNumber", -1)
        if (songNum <= 0) {
            writeResponse(output, "400 Bad Request", "application/json", """{"success":false,"error":"Invalid songNumber"}""".toByteArray())
            return
        }
        val title = json.optString("title", "").trim().takeIf { it.isNotEmpty() }
        val artist = json.optString("artist", "").trim().takeIf { it.isNotEmpty() }
        repository.updateSongMetadata(songNum, title, artist)
        SongbookExporter.invalidateCache()
        val updated = repository.findSongByNumber(songNum)
        val resp = JSONObject()
            .put("success", true)
            .put("songNumber", songNum)
            .put("title", updated?.title ?: title ?: "")
            .put("artist", updated?.artist ?: artist ?: "")
            .toString()
        writeResponse(output, "200 OK", "application/json", resp.toByteArray(StandardCharsets.UTF_8))
    }

    private fun handleExportSongbook(output: OutputStream, body: String) {
        val json = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
        val groupStr = json.optString("group", "alpha").trim().lowercase(Locale.US)
        val groupBy = if (groupStr == "category" || groupStr == "categories") {
            SongbookGrouping.CATEGORY
        } else {
            SongbookGrouping.ALPHABETICAL
        }
        val result = SongbookExporter.exportSongbook(
            songs = repository.getAllSongs(),
            targetDir = SongbookExporter.getDefaultExportDirectory(),
            groupBy = groupBy
        )
        if (result.isSuccess) {
            val r = result.getOrThrow()
            val resp = JSONObject()
                .put("success", true)
                .put("htmlPath", r.htmlFile.absolutePath)
                .put("textPath", r.textFile.absolutePath)
                .put("totalSongs", r.totalSongCount)
                .toString()
            writeResponse(output, "200 OK", "application/json", resp.toByteArray(StandardCharsets.UTF_8))
        } else {
            val err = result.exceptionOrNull()?.message ?: "Export failed"
            val resp = JSONObject().put("success", false).put("error", err).toString()
            writeResponse(output, "500 Internal Server Error", "application/json", resp.toByteArray(StandardCharsets.UTF_8))
        }
    }

    private fun serveLyrics(output: OutputStream) {
        val lines = midiPlayer.playbackState.value.lyricsData.lines
        val arr = JSONArray()
        for (l in lines) {
            val o = JSONObject()
            o.put("timestampMs", l.timestampMs)
            o.put("endTimestampMs", l.endTimestampMs)
            o.put("text", LyricSentenceCaseFormatter.formatText(l.text))
            arr.put(o)
        }
        writeResponse(output, "200 OK", "application/json", arr.toString().toByteArray(StandardCharsets.UTF_8))
    }

    private fun serveLeaderboard(output: OutputStream) {
        val records = DesktopHallOfFameManager.getTopRecords(50)
        val arr = JSONArray()
        for (r in records) {
            val o = JSONObject()
            o.put("songNumber", r.songNumber)
            o.put("songTitle", r.songTitle)
            o.put("singerName", r.singerName)
            o.put("score", r.score)
            o.put("timestampMs", r.timestampMs)
            arr.put(o)
        }
        writeResponse(output, "200 OK", "application/json", arr.toString().toByteArray(StandardCharsets.UTF_8))
    }

    private fun serveSoundboardList(output: OutputStream) {
        val pads = listOf(
            "horn" to "AIRHORN",
            "applause" to "APPLAUSE",
            "laugh" to "LAUGH",
            "cheer" to "CHEER",
            "buzzer" to "BUZZER",
            "fahhh" to "FAHHH",
            "buseng" to "BUSENG",
            "2beses" to "2 BESES"
        )
        val arr = JSONArray()
        for ((id, label) in pads) {
            arr.put(JSONObject().put("id", id).put("label", label))
        }
        writeResponse(output, "200 OK", "application/json", arr.toString().toByteArray(StandardCharsets.UTF_8))
    }

    private fun getExpectedAdminPassword(): String {
        return onGetStageSettings?.invoke()?.remoteAdminPassword
            ?.trim()?.ifBlank { "BosSingAdmin" } ?: "BosSingAdmin"
    }

    private fun isAdminAuthorized(json: JSONObject): Boolean {
        val provided = json.optString("adminKey", json.optString("key", "")).trim()
        return provided.isNotBlank() && provided == getExpectedAdminPassword()
    }

    private fun normalizeSingerForOwnership(raw: String): String {
        return raw.trim()
            .replace(Regex("^[^\\p{L}\\p{N}]+"), "")
            .replace(Regex("[^\\p{L}\\p{N}]+$"), "")
            .trim()
            .lowercase(Locale.ROOT)
    }

    private fun isQueueItemOwnedBySinger(item: QueuedSong, singerName: String): Boolean {
        val normReq = normalizeSingerForOwnership(singerName)
        val normOwner = normalizeSingerForOwnership(item.singerName)
        return normReq.isNotBlank() && normOwner.isNotBlank() && normReq == normOwner
    }

    private fun writeForbidden(output: OutputStream, message: String) {
        val payload = JSONObject().put("success", false).put("error", message).toString()
        writeResponse(output, "403 Forbidden", "application/json", payload.toByteArray(StandardCharsets.UTF_8))
    }

    private fun handleAdminVerify(output: OutputStream, body: String) {
        val json = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
        val pass = json.optString("password", json.optString("key", "")).trim()
        val expected = getExpectedAdminPassword()
        val valid = pass.isNotBlank() && pass == expected
        val resp = JSONObject()
            .put("success", valid)
            .put("sessionId", serverSessionId)
            .put("message", if (valid) "Host Admin Unlocked" else "Incorrect Host Password")
        writeResponse(
            output,
            if (valid) "200 OK" else "401 Unauthorized",
            "application/json",
            resp.toString().toByteArray(StandardCharsets.UTF_8)
        )
    }

    private fun dareToJson(d: DesktopRouletteDare): JSONObject {
        return JSONObject()
            .put("title", d.title)
            .put("description", d.description)
            .put("penalty", d.penaltyDesc)
            .put("penaltyDesc", d.penaltyDesc)
            .put("targetScore", d.targetScore)
    }

    private fun rouletteResultToJson(res: DesktopRouletteSpinResult): JSONObject {
        val obj = JSONObject()
            .put("mode", res.mode.apiKey)
            .put("modeTitle", res.mode.title)
            .put("modeBadge", res.mode.badge)
            .put("singer", res.singer)
            .put("segmentIndex", res.segmentIndex)
            .put("timestampMs", res.timestampMs)
            .put(
                "challenge",
                JSONObject()
                    .put("id", res.challenge.id)
                    .put("title", res.challenge.title)
                    .put("subtitle", res.challenge.subtitle)
                    .put("accentHex", res.challenge.accentHex)
            )
            .put(
                "song",
                JSONObject()
                    .put("number", res.song.songNumber)
                    .put("title", res.song.title)
                    .put("artist", res.song.artist)
            )
        if (!res.battleP1.isNullOrBlank()) obj.put("battleP1", res.battleP1)
        if (!res.battleP2.isNullOrBlank()) obj.put("battleP2", res.battleP2)
        res.dare?.let { obj.put("dare", dareToJson(it)) }
        return obj
    }

    private fun parseOptionalDare(json: JSONObject): DesktopRouletteDare? {
        val dareObj = json.optJSONObject("dare")
        if (dareObj != null) {
            val title = dareObj.optString("title", "").trim()
            val desc = dareObj.optString("description", "").trim()
            val penalty = dareObj.optString("penalty", dareObj.optString("penaltyDesc", "")).trim()
            val target = dareObj.optInt("targetScore", 80).coerceIn(50, 100)
            if (title.isNotBlank() || penalty.isNotBlank()) {
                return DesktopRouletteDare(
                    title = title.ifBlank { "Party Dare!" },
                    description = desc.ifBlank { "Score $target+ to stay safe!" },
                    penaltyDesc = penalty.ifBlank { "Take 1 Penalty Shot!" },
                    targetScore = target
                )
            }
        }
        val flatTitle = json.optString("dareTitle", "").trim()
        val flatPenalty = json.optString("darePenalty", "").trim()
        if (flatTitle.isNotBlank() || flatPenalty.isNotBlank()) {
            val target = json.optInt("dareTargetScore", 80).coerceIn(50, 100)
            return DesktopRouletteDare(
                title = flatTitle.ifBlank { "Party Dare!" },
                description = "Score $target+ to stay safe!",
                penaltyDesc = flatPenalty.ifBlank { "Take 1 Penalty Shot!" },
                targetScore = target
            )
        }
        return null
    }

    private fun resolveBattleSingersFromJson(json: JSONObject, rawSinger: String): Triple<String, String?, String?> {
        val p1 = json.optString("battleP1", json.optString("player1", "")).trim().ifBlank { null }
        val p2 = json.optString("battleP2", json.optString("player2", "")).trim().ifBlank { null }
        if (p1 != null && p2 != null) {
            val effectiveSinger = if (rawSinger.isBlank() || rawSinger.equals("Guest", ignoreCase = true)) {
                "$p1 vs $p2"
            } else {
                rawSinger
            }
            return Triple(effectiveSinger, p1, p2)
        }
        val parsed = DesktopBattleHelper.parseBattleSingers(rawSinger)
        return if (parsed != null) {
            Triple(rawSinger, parsed.first, parsed.second)
        } else {
            Triple(rawSinger, null, null)
        }
    }

    private fun performRouletteSpin(
        mode: DesktopPartyGameMode?,
        dareTitle: String? = null,
        darePenalty: String? = null,
        targetScore: Int? = null
    ): DesktopRouletteSpinResult {
        val effMode = mode ?: fallbackRouletteMode
        val spun = onRouletteSpin?.invoke(effMode, dareTitle, darePenalty, targetScore) ?: run {
            val songs = repository.searchSongs("", limit = 1000)
            val roster = synchronized(checkedInSingers) { checkedInSingers.toList() }
            DesktopRouletteEngine.spin(
                mode = effMode,
                contestants = roster,
                songs = songs,
                customDareTitle = dareTitle,
                customDarePenalty = darePenalty,
                customTargetScore = targetScore
            )
        }
        fallbackRouletteOpen = true
        fallbackRouletteMode = spun.mode
        fallbackLastRouletteResult = spun
        return spun
    }

    private fun handleRouletteSpin(output: OutputStream, query: String, body: String) {
        val json = if (body.trim().startsWith("{")) {
            try { JSONObject(body) } catch (_: Exception) { JSONObject() }
        } else {
            JSONObject()
        }
        val modeStr = json.optString("mode", extractQueryParam(query, "mode")).trim()
        val parsedMode = if (modeStr.isNotBlank()) DesktopPartyGameMode.fromParam(modeStr) else null
        val dareTitle = json.optString("dareTitle", json.optString("customDareTitle", extractQueryParam(query, "dareTitle")))
            .trim().ifBlank { null }
        val darePenalty = json.optString("penalty", json.optString("darePenalty", extractQueryParam(query, "penalty")))
            .trim().ifBlank { null }
        val targetRaw = if (json.has("targetScore")) json.optInt("targetScore", 0)
        else extractQueryParam(query, "targetScore").toIntOrNull() ?: 0
        val targetScore = if (targetRaw > 0) targetRaw.coerceIn(50, 100) else null

        val result = performRouletteSpin(parsedMode, dareTitle, darePenalty, targetScore)
        val payload = rouletteResultToJson(result).put("success", true)
        writeResponse(output, "200 OK", "application/json", payload.toString().toByteArray(StandardCharsets.UTF_8))
    }

    private fun handleBattleVote(output: OutputStream, body: String, resolvedClientId: String) {
        val json = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
        val rawPlayer = json.opt("player") ?: json.opt("team") ?: json.opt("choice")
        val player = when (rawPlayer) {
            is Number -> rawPlayer.toInt()
            is String -> when (rawPlayer.trim().lowercase(Locale.US)) {
                "1", "p1", "player1" -> 1
                "2", "p2", "player2" -> 2
                else -> 0
            }
            else -> 0
        }
        val effClient = json.optString("clientId", "").trim().ifBlank { resolvedClientId }
        val accepted = midiPlayer.battleVoteManager.submitVote(effClient, player)
        if (!accepted) {
            val err = JSONObject()
                .put("success", false)
                .put("error", "player must be 1 or 2")
                .toString()
            writeResponse(output, "400 Bad Request", "application/json", err.toByteArray(StandardCharsets.UTF_8))
            return
        }
        val resp = JSONObject()
            .put("success", true)
            .put("player", player)
            .put("battleVotes1", midiPlayer.battleVoteManager.votes1)
            .put("battleVotes2", midiPlayer.battleVoteManager.votes2)
            .put("totalVotes", midiPlayer.battleVoteManager.totalVotes)
            .toString()
        writeResponse(output, "200 OK", "application/json", resp.toByteArray(StandardCharsets.UTF_8))
    }

    private fun handleReserve(output: OutputStream, body: String) {
        val json = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
        val num = json.optInt("songNumber", -1)
        val rawSinger = json.optString("singerName", "Guest").ifBlank { "Guest" }
        val (singer, battleP1, battleP2) = resolveBattleSingersFromJson(json, rawSinger)
        val dare = parseOptionalDare(json)
        val isFirst = json.optBoolean("isFirst", json.optBoolean("priority", false))

        if (isFirst && !isAdminAuthorized(json)) {
            writeForbidden(output, "Host Admin permission required for Priority RSV")
            return
        }

        val song = repository.findSongByNumber(num)
        if (song != null) {
            if (!DesktopBlobSongLibraryRepository.isSupportedSongItem(song)) {
                val ext = File(song.filePath).extension.uppercase().ifEmpty { "UNKNOWN" }
                midiPlayer.showHudMessage("UNSUPPORTED FORMAT (.$ext): #${"%06d".format(song.songNumber)} ${song.title}")
                writeResponse(
                    output,
                    "400 Bad Request",
                    "application/json",
                    """{"success":false,"message":"Unsupported format (.$ext): Only MIDI/KAR (.mid, .kar) supported"}""".toByteArray()
                )
                return
            }
            if (!midiPlayer.canPlayOrReserve()) {
                midiPlayer.consumeCreditIfRequired()
                writeResponse(output, "400 Bad Request", "application/json", """{"success":false,"message":"Insert coin to reserve!"}""".toByteArray())
                return
            }
            val bytes = repository.extractMidiBytes(song)
            if (bytes == null || !DesktopBlobSongLibraryRepository.isValidMidiHeader(bytes)) {
                midiPlayer.showHudMessage("CANNOT RESERVE: Invalid or missing MIDI data for #${"%06d".format(song.songNumber)} ${song.title}")
                writeResponse(
                    output,
                    "400 Bad Request",
                    "application/json",
                    """{"success":false,"message":"Cannot reserve: Invalid or unreadable MIDI data"}""".toByteArray()
                )
                return
            }
            if (!midiPlayer.consumeCreditIfRequired()) {
                writeResponse(output, "400 Bad Request", "application/json", """{"success":false,"message":"Insert coin to reserve!"}""".toByteArray())
                return
            }
            val pos = synchronized(reservationQueue) {
                val insertAt = if (isFirst) 0 else reservationQueue.size
                reservationQueue.add(
                    insertAt,
                    QueuedSong(
                        index = insertAt,
                        number = song.songNumber,
                        title = song.title,
                        artist = song.artist,
                        singerName = singer,
                        battleP1 = battleP1,
                        battleP2 = battleP2,
                        dare = dare
                    )
                )
                normalizeQueueIndicesLocked()
                insertAt + 1
            }
            val label = if (isFirst) "Priority Reserved (#1)" else "Song reserved (#$pos)"
            midiPlayer.showHudMessage("${if (isFirst) "PRIORITY RSV" else "RESERVED"}: #${"%06d".format(song.songNumber)} ${song.title} ($singer)")
            val resp = JSONObject()
                .put("success", true)
                .put("message", label)
                .put("queuePosition", pos)
                .put("isBattle", battleP1 != null && battleP2 != null)
            if (battleP1 != null) resp.put("battleP1", battleP1)
            if (battleP2 != null) resp.put("battleP2", battleP2)
            if (dare != null) resp.put("dare", dareToJson(dare))
            writeResponse(
                output,
                "200 OK",
                "application/json",
                resp.toString().toByteArray(StandardCharsets.UTF_8)
            )
        } else {
            writeResponse(output, "400 Bad Request", "application/json", """{"success":false,"message":"Song not found"}""".toByteArray())
        }
    }

    private fun extractQueryParam(query: String, key: String): String {
        if (query.isBlank()) return ""
        val prefix = "$key="
        val part = query.split("&").firstOrNull { it.startsWith(prefix) } ?: return ""
        val raw = part.removePrefix(prefix)
        return try { URLDecoder.decode(raw, "UTF-8") } catch (_: Exception) { raw }
    }

    private fun recordGuestHeartbeat(
        clientId: String,
        clientIp: String,
        singerTag: String = "",
        avatar: String = ""
    ) {
        val now = System.currentTimeMillis()
        val key = clientId.trim().ifBlank { clientIp }
        guestDeviceSessions[key] = now
        val cleanSinger = singerTag.trim()
        val cleanAvatar = avatar.trim()
        guestPresenceSessions.compute(key) { _, existing ->
            if (existing == null) {
                GuestPresenceSession(
                    clientId = key,
                    currentSingerTag = cleanSinger,
                    avatar = cleanAvatar.ifBlank { "🎤" },
                    lastActiveMs = now,
                    clientIp = clientIp
                )
            } else {
                existing.lastActiveMs = now
                if (cleanSinger.isNotBlank()) existing.currentSingerTag = cleanSinger
                if (cleanAvatar.isNotBlank()) existing.avatar = cleanAvatar
                existing
            }
        }
    }

    private fun handleCheckIn(
        output: OutputStream,
        body: String,
        clientIp: String,
        resolvedClientId: String
    ) {
        val json = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
        val singerName = json.optString("singerName", "").trim()
        val avatar = json.optString("avatar", "🎤").trim().ifBlank { "🎤" }
        val oldName = json.optString("oldName", "").trim()
        val effClientId = json.optString("clientId", "").trim().ifBlank { resolvedClientId }.ifBlank { clientIp }

        if (singerName.isBlank()) {
            val payload = JSONObject().put("success", false).put("error", "Singer name cannot be empty").toString()
            writeResponse(output, "400 Bad Request", "application/json", payload.toByteArray(StandardCharsets.UTF_8))
            return
        }

        val norm = normalizeSingerForOwnership(singerName).ifBlank { singerName.lowercase(Locale.ROOT) }
        val oldNorm = normalizeSingerForOwnership(oldName)
        val now = System.currentTimeMillis()

        val myExistingNorm = normalizeSingerForOwnership(guestPresenceSessions[effClientId]?.currentSingerTag ?: "")
        val activeOnOtherClient = guestPresenceSessions.entries.any { (cid, sess) ->
            cid != effClientId &&
                normalizeSingerForOwnership(sess.currentSingerTag) == norm &&
                (now - sess.lastActiveMs) <= PRESENCE_RETENTION_WINDOW_MS
        }
        val takenInRosterByOther = synchronized(checkedInSingers) {
            checkedInSingers.any { s ->
                val sNorm = normalizeSingerForOwnership(s)
                sNorm == norm && sNorm != myExistingNorm && (oldNorm.isBlank() || sNorm != oldNorm)
            }
        }

        if (activeOnOtherClient || takenInRosterByOther) {
            val payload = JSONObject()
                .put("success", false)
                .put("error", "That name is already registered! Please choose a different name.")
                .toString()
            writeResponse(output, "409 Conflict", "application/json", payload.toByteArray(StandardCharsets.UTF_8))
            return
        }

        synchronized(checkedInSingers) {
            if (oldNorm.isNotBlank()) {
                checkedInSingers.removeIf { s -> normalizeSingerForOwnership(s) == oldNorm }
                checkedInAvatars.remove(oldNorm)
            }
            checkedInSingers.removeIf { s -> normalizeSingerForOwnership(s) == norm }
            checkedInSingers.add(singerName)
        }
        checkedInAvatars[norm] = avatar
        recordGuestHeartbeat(effClientId, clientIp, singerName, avatar)

        midiPlayer.showHudMessage("CHECKED IN: $singerName")
        val resp = JSONObject()
            .put("success", true)
            .put("singerName", singerName)
            .put("avatar", avatar)
            .put("clientId", effClientId)
            .put("message", "Welcome $singerName!")
            .toString()
        writeResponse(output, "200 OK", "application/json", resp.toByteArray(StandardCharsets.UTF_8))
    }

    private fun processReaction(
        emoji: String,
        label: String,
        sender: String?,
        clientId: String
    ): Pair<DesktopLiveReaction?, Int> {
        val now = System.currentTimeMillis()
        val clientKey = clientId.trim().ifBlank { "guest" }
        val deque = reactionRateTimestamps.computeIfAbsent(clientKey) { ArrayDeque() }
        val allowed = synchronized(deque) {
            while (deque.isNotEmpty() && (now - deque.peekFirst()) > REACTION_RATE_WINDOW_MS) {
                deque.pollFirst()
            }
            if (deque.size >= REACTION_RATE_MAX_BURST) {
                false
            } else {
                deque.addLast(now)
                true
            }
        }
        if (!allowed) {
            return null to reactionComboCount
        }

        val nextCombo = if (lastReactionTimestampMs > 0L && (now - lastReactionTimestampMs) <= REACTION_COMBO_WINDOW_MS) {
            reactionComboCount + 1
        } else {
            1
        }
        lastReactionTimestampMs = now
        reactionComboCount = nextCombo

        val cleanEmoji = emoji.trim().ifBlank { "🔥" }
        val cleanLabel = label.trim().ifBlank { "Hype" }
        val reaction = DesktopLiveReaction(
            emoji = cleanEmoji,
            label = cleanLabel,
            type = DesktopLiveReactionType.fromEmojiOrLabel(cleanEmoji, cleanLabel),
            senderName = sender?.trim()?.ifBlank { null },
            clientId = clientKey,
            timestampMs = now
        )
        synchronized(liveReactionsQueue) {
            liveReactionsQueue.removeIf { (now - it.timestampMs) > REACTION_TTL_MS }
            liveReactionsQueue.add(reaction)
            if (liveReactionsQueue.size > 40) {
                liveReactionsQueue.removeAt(0)
            }
        }
        onReactionReceived?.invoke(reaction, nextCombo)
        return reaction to nextCombo
    }

    private fun handleReaction(output: OutputStream, body: String, resolvedClientId: String) {
        val json = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
        val emoji = json.optString("emoji", "🔥").trim().ifBlank { "🔥" }
        val label = json.optString("label", "Hype").trim().ifBlank { "Hype" }
        val sender = json.optString("sender", json.optString("senderName", "")).trim().ifBlank { null }
        val effClient = json.optString("clientId", "").trim().ifBlank { resolvedClientId }

        val (reaction, combo) = processReaction(emoji, label, sender, effClient)
        if (reaction == null) {
            val payload = JSONObject()
                .put("success", false)
                .put("rateLimited", true)
                .put("combo", combo)
                .put("error", "Rate limit exceeded. Wait a moment before sending more reactions.")
                .toString()
            writeResponse(output, "429 Too Many Requests", "application/json", payload.toByteArray(StandardCharsets.UTF_8))
            return
        }

        val resp = JSONObject()
            .put("success", true)
            .put("id", reaction.id)
            .put("combo", combo)
            .put("type", reaction.type.name)
            .put("message", "Reaction received")
            .toString()
        writeResponse(output, "200 OK", "application/json", resp.toByteArray(StandardCharsets.UTF_8))
    }

    private fun handleGreeting(output: OutputStream, body: String) {
        val json = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
        val rawMessage = json.optString("message", "").trim()
        val sender = json.optString("senderName", json.optString("sender", "")).trim().ifBlank { null }
        val typeRaw = json.optString("type", "GREETING").trim().uppercase(Locale.US)
        val greetingType = if (typeRaw == "CHECK_IN") DesktopLiveGreetingType.CHECK_IN else DesktopLiveGreetingType.GREETING

        if (rawMessage.isBlank()) {
            val payload = JSONObject()
                .put("success", false)
                .put("error", "Greeting message cannot be empty")
                .toString()
            writeResponse(output, "400 Bad Request", "application/json", payload.toByteArray(StandardCharsets.UTF_8))
            return
        }

        val now = System.currentTimeMillis()
        val greeting = DesktopLiveGreeting(
            message = rawMessage.take(160),
            senderName = sender,
            type = greetingType,
            timestampMs = now
        )
        synchronized(liveGreetingsQueue) {
            liveGreetingsQueue.add(greeting)
            if (liveGreetingsQueue.size > 20) {
                liveGreetingsQueue.removeAt(0)
            }
        }
        getActiveGreetingState(now)
        onGreetingReceived?.invoke(greeting)

        val resp = JSONObject()
            .put("success", true)
            .put("id", greeting.id)
            .put("message", "Greeting displayed on TV")
            .toString()
        writeResponse(output, "200 OK", "application/json", resp.toByteArray(StandardCharsets.UTF_8))
    }

    private fun handleRateSong(output: OutputStream, body: String, resolvedClientId: String) {
        val json = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
        val rating = json.optInt("rating", 0)
        val guestName = json.optString("guestName", json.optString("singerName", "")).trim()
        val effClient = json.optString("clientId", "").trim()
            .ifBlank { resolvedClientId }
            .ifBlank { guestName }

        val accepted = midiPlayer.crowdRatingManager.submitRating(effClient, rating)
        if (!accepted) {
            val payload = JSONObject()
                .put("success", false)
                .put("rating", rating)
                .put("error", "Rating must be between 1 and 5")
                .toString()
            writeResponse(output, "400 Bad Request", "application/json", payload.toByteArray(StandardCharsets.UTF_8))
            return
        }

        val mgr = midiPlayer.crowdRatingManager
        val resp = JSONObject()
            .put("success", true)
            .put("rating", rating)
            .put("average", mgr.averageRating.toDouble())
            .put("count", mgr.voteCount)
            .put("praise", mgr.audiencePraiseLabel)
            .put("message", "Rating received")
            .toString()
        writeResponse(output, "200 OK", "application/json", resp.toByteArray(StandardCharsets.UTF_8))
    }

    private fun handlePlayNow(output: OutputStream, body: String) {
        val json = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
        val num = json.optInt("songNumber", -1)
        val rawSinger = json.optString("singerName", "").trim()
        val (resolvedSinger, battleP1, battleP2) = resolveBattleSingersFromJson(json, rawSinger)
        val singer = resolvedSinger.trim().ifBlank { null }
        val dare = parseOptionalDare(json)
        if (num > 0) {
            val song = repository.findSongByNumber(num)
            if (song != null) {
                if (!DesktopBlobSongLibraryRepository.isSupportedSongItem(song)) {
                    val ext = File(song.filePath).extension.uppercase().ifEmpty { "UNKNOWN" }
                    midiPlayer.showHudMessage("UNSUPPORTED FORMAT (.$ext): #${"%06d".format(song.songNumber)} ${song.title}")
                    writeResponse(
                        output,
                        "400 Bad Request",
                        "application/json",
                        """{"success":false,"message":"Unsupported format (.$ext): Only MIDI/KAR (.mid, .kar) supported"}""".toByteArray()
                    )
                    return
                }
                if (!midiPlayer.canPlayOrReserve()) {
                    midiPlayer.consumeCreditIfRequired()
                    writeResponse(output, "400 Bad Request", "application/json", """{"success":false,"message":"Insert coin to sing!"}""".toByteArray())
                    return
                }
                val bytes = repository.extractMidiBytes(song)
                if (bytes != null && DesktopBlobSongLibraryRepository.isValidMidiHeader(bytes)) {
                    val ok = onPlayTrackWithDetails?.invoke(song, singer, battleP1, battleP2, dare)
                        ?: if (battleP1 == null && battleP2 == null && dare == null) {
                            onPlaySongWithSinger?.invoke(song, singer) ?: onPlaySongDirect?.invoke(song)
                        } else {
                            null
                        }
                        ?: midiPlayer.playMidi(bytes, song, singer, battleP1, battleP2, dare)
                    if (ok) {
                        midiPlayer.consumeCreditIfRequired()
                        val singerTag = if (!singer.isNullOrBlank()) " ($singer)" else ""
                        midiPlayer.showHudMessage("PLAYING #${"%06d".format(song.songNumber)} ${song.title}$singerTag")
                        val resp = JSONObject()
                            .put("success", true)
                            .put("title", song.title)
                            .put("isBattle", battleP1 != null && battleP2 != null)
                        if (battleP1 != null) resp.put("battleP1", battleP1)
                        if (battleP2 != null) resp.put("battleP2", battleP2)
                        if (dare != null) resp.put("dare", dareToJson(dare))
                        writeResponse(output, "200 OK", "application/json", resp.toString().toByteArray(StandardCharsets.UTF_8))
                        return
                    }
                }
                midiPlayer.showHudMessage("PLAYBACK FAILED: #${"%06d".format(song.songNumber)} ${song.title}")
                writeResponse(output, "400 Bad Request", "application/json", """{"success":false,"message":"Playback failed: Invalid or unreadable MIDI data"}""".toByteArray())
                return
            }
        }
        writeResponse(output, "400 Bad Request", "application/json", """{"success":false}""".toByteArray())
    }

    private fun handleSoundFx(output: OutputStream, body: String) {
        val sound = try { JSONObject(body).optString("sound", "horn") } catch (_: Exception) { "horn" }
        val ok = midiPlayer.scoreEngine.playSoundFx(sound)
        writeResponse(output, "200 OK", "application/json", JSONObject().put("success", ok).put("sound", sound).toString().toByteArray(StandardCharsets.UTF_8))
    }

    private fun normalizeQueueIndicesLocked() {
        for (i in reservationQueue.indices) {
            val cur = reservationQueue[i]
            if (cur.index != i) {
                reservationQueue[i] = cur.copy(index = i)
            }
        }
    }

    private fun playQueuedNextSong(): Boolean {
        val nextQueued = synchronized(reservationQueue) {
            if (reservationQueue.isNotEmpty()) {
                val removed = reservationQueue.removeAt(0)
                normalizeQueueIndicesLocked()
                removed
            } else {
                null
            }
        }
        if (nextQueued == null) {
            midiPlayer.stop()
            midiPlayer.showHudMessage("QUEUE EMPTY - PLAYBACK STOPPED")
            return false
        }
        val song = repository.findSongByNumber(nextQueued.number) ?: return false
        val qSinger = nextQueued.singerName.trim().ifBlank { null }
        val pair = nextQueued.resolvedBattlePair()
        val detailResult = onPlayTrackWithDetails?.invoke(song, qSinger, pair?.first, pair?.second, nextQueued.dare)
        if (detailResult != null) return detailResult
        if (pair == null && nextQueued.dare == null) {
            val withSingerResult = onPlaySongWithSinger?.invoke(song, qSinger)
            if (withSingerResult != null) return withSingerResult
            val directResult = onPlaySongDirect?.invoke(song)
            if (directResult != null) return directResult
        }
        val bytes = repository.extractMidiBytes(song) ?: return false
        if (!DesktopBlobSongLibraryRepository.isValidMidiHeader(bytes)) return false
        return midiPlayer.playMidi(bytes, song, qSinger, pair?.first, pair?.second, nextQueued.dare)
    }

    private fun handleQueueRemove(output: OutputStream, body: String) {
        val json = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
        val idx = json.optInt("index", -1)
        val num = json.optInt("number", -1)
        val singerName = json.optString("singerName", "")
        val isAdmin = isAdminAuthorized(json)

        var forbiddenMsg: String? = null
        synchronized(reservationQueue) {
            val targetItem = when {
                idx in 0 until reservationQueue.size -> reservationQueue[idx]
                num > 0 -> reservationQueue.firstOrNull { it.number == num }
                else -> null
            }
            if (!isAdmin) {
                if (targetItem != null && !isQueueItemOwnedBySinger(targetItem, singerName)) {
                    forbiddenMsg = "You can only remove your own reserved songs"
                } else if (targetItem == null && normalizeSingerForOwnership(singerName).isBlank()) {
                    forbiddenMsg = "You can only remove your own reserved songs"
                }
            }
            if (forbiddenMsg == null) {
                if (idx in 0 until reservationQueue.size) {
                    reservationQueue.removeAt(idx)
                    normalizeQueueIndicesLocked()
                } else if (num > 0) {
                    if (reservationQueue.removeIf { it.number == num && (isAdmin || isQueueItemOwnedBySinger(it, singerName)) }) {
                        normalizeQueueIndicesLocked()
                    }
                }
            }
        }
        if (forbiddenMsg != null) {
            writeForbidden(output, forbiddenMsg)
            return
        }
        writeResponse(output, "200 OK", "application/json", """{"success":true}""".toByteArray())
    }

    private fun handleQueueMove(output: OutputStream, body: String) {
        val json = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
        if (!isAdminAuthorized(json)) {
            writeForbidden(output, "Host Admin permission required to reorder queue")
            return
        }
        val from = json.optInt("fromIndex", -1)
        val to = json.optInt("toIndex", -1)

        synchronized(reservationQueue) {
            if (from in 0 until reservationQueue.size && to in 0 until reservationQueue.size && from != to) {
                val item = reservationQueue.removeAt(from)
                reservationQueue.add(to, item)
                normalizeQueueIndicesLocked()
            }
        }
        writeResponse(output, "200 OK", "application/json", """{"success":true}""".toByteArray())
    }

    private fun handleQueueClear(output: OutputStream, body: String = "") {
        val json = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
        if (!isAdminAuthorized(json)) {
            writeForbidden(output, "Host Admin permission required to clear queue")
            return
        }
        synchronized(reservationQueue) {
            reservationQueue.clear()
        }
        writeResponse(output, "200 OK", "application/json", """{"success":true}""".toByteArray())
    }

    private fun handleControl(output: OutputStream, body: String, resolvedClientId: String = "") {
        val json = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
        val actionLower = json.optString("action", "").trim().lowercase(Locale.US)
        val action = actionLower.substringBefore(":")
        val isAdmin = isAdminAuthorized(json)

        if (action == "clear_queue" && !isAdmin) {
            writeForbidden(output, "Host Admin permission required to clear queue")
            return
        }
        if (action == "remove_singer" && !isAdmin) {
            writeForbidden(output, "Host Admin permission required to remove singer")
            return
        }
        if (action in listOf("stop", "next", "skip", "next_song") && !isAdmin) {
            writeForbidden(output, "Only Host Admin can skip or stop the song")
            return
        }
        if ((action.startsWith("vol_") || action in listOf("volume", "set_volume", "mute", "toggle_mute", "mic_volume", "melody_mute")) && !isAdmin) {
            writeForbidden(output, "Host Admin permission required to adjust volume")
            return
        }

        var extraBgv: String? = null
        when (action) {
            "play_pause" -> {
                val state = midiPlayer.playbackState.value
                if (state.isPlaying) midiPlayer.pause() else midiPlayer.resume()
            }
            "play" -> midiPlayer.resume()
            "pause" -> midiPlayer.pause()
            "stop" -> midiPlayer.stop()
            "next", "skip", "next_song" -> playQueuedNextSong()
            "prev", "previous", "prev_song" -> {
                midiPlayer.seek(0L)
                if (!midiPlayer.playbackState.value.isPlaying && midiPlayer.playbackState.value.currentSong != null) {
                    midiPlayer.resume()
                }
                midiPlayer.showHudMessage("REPLAYING TRACK FROM START")
            }
            "play_song", "play_dial" -> {
                val songNum = json.optInt("songNumber", json.optInt("value", -1))
                val singer = json.optString("singerName", "").trim().ifBlank { null }
                val song = if (songNum > 0) repository.findSongByNumber(songNum) else null
                if (song != null) {
                    val ok = onPlaySongWithSinger?.invoke(song, singer)
                        ?: onPlaySongDirect?.invoke(song)
                        ?: run {
                            val bytes = repository.extractMidiBytes(song)
                            bytes != null && DesktopBlobSongLibraryRepository.isValidMidiHeader(bytes) && midiPlayer.playMidi(bytes, song, singer)
                        }
                    if (!ok) {
                        writeResponse(output, "400 Bad Request", "application/json", """{"success":false,"message":"Playback failed"}""".toByteArray())
                        return
                    }
                }
            }
            "remove_singer" -> {
                val rawAction = json.optString("action", "")
                val singerToRemove = if (rawAction.contains(":")) {
                    rawAction.substringAfter(":").trim()
                } else {
                    json.optString("singerName", "").trim()
                }
                val normTarget = normalizeSingerForOwnership(singerToRemove)
                if (singerToRemove.isNotBlank()) {
                    synchronized(checkedInSingers) {
                        checkedInSingers.removeIf { s ->
                            val sNorm = normalizeSingerForOwnership(s)
                            (normTarget.isNotBlank() && sNorm == normTarget) || s.equals(singerToRemove, ignoreCase = true)
                        }
                    }
                    if (normTarget.isNotBlank()) {
                        checkedInAvatars.remove(normTarget)
                    }
                    guestPresenceSessions.values.forEach { sess ->
                        val sNorm = normalizeSingerForOwnership(sess.currentSingerTag)
                        if ((normTarget.isNotBlank() && sNorm == normTarget) || sess.currentSingerTag.equals(singerToRemove, ignoreCase = true)) {
                            sess.currentSingerTag = ""
                        }
                    }
                }
            }
            "reaction" -> {
                val emoji = json.optString("emoji", "🔥").trim().ifBlank { "🔥" }
                val label = json.optString("label", "Hype").trim().ifBlank { "Hype" }
                val sender = json.optString("sender", json.optString("senderName", "")).trim().ifBlank { null }
                val effClient = json.optString("clientId", "").trim().ifBlank { resolvedClientId }
                val (reaction, _) = processReaction(emoji, label, sender, effClient)
                if (reaction == null) {
                    val payload = JSONObject()
                        .put("success", false)
                        .put("rateLimited", true)
                        .put("error", "Rate limit exceeded")
                        .toString()
                    writeResponse(output, "429 Too Many Requests", "application/json", payload.toByteArray(StandardCharsets.UTF_8))
                    return
                }
            }
            "seek", "seek_ms" -> {
                val posMs = json.optLong("positionMs", json.optLong("seekMs", 0L))
                midiPlayer.seek(posMs)
            }
            "key_up" -> midiPlayer.setKey(midiPlayer.playbackState.value.currentKey + 1)
            "key_down" -> midiPlayer.setKey(midiPlayer.playbackState.value.currentKey - 1)
            "transpose", "set_key" -> {
                val semitones = json.optInt("semitones", json.optInt("value", 0))
                midiPlayer.setKey(semitones)
            }
            "tempo_up" -> midiPlayer.setTempo(midiPlayer.playbackState.value.currentTempo + 1)
            "tempo_down" -> midiPlayer.setTempo(midiPlayer.playbackState.value.currentTempo - 1)
            "tempo", "set_tempo" -> {
                val offset = json.optInt("tempoOffset", json.optInt("value", 0))
                midiPlayer.setTempo(offset)
            }
            "toggle_melody" -> {
                val muted = midiPlayer.toggleMelodyMute()
                val nextMode = if (muted) "OFF" else "AUTO"
                midiPlayer.setMelodyGuideMode(nextMode, midiPlayer.softGuideVolume)
                onUpdateStageSettings?.invoke { it.copy(melodyGuideMode = nextMode) }
            }
            "cycle_melody", "melody_mode" -> {
                val explicit = json.optString("mode", "").trim().uppercase(Locale.US)
                val nextMode = if (explicit in listOf("OFF", "SOFT", "FULL", "AUTO")) {
                    midiPlayer.setMelodyGuideMode(explicit, midiPlayer.softGuideVolume)
                    explicit
                } else {
                    midiPlayer.cycleMelodyGuideMode()
                }
                onUpdateStageSettings?.invoke { it.copy(melodyGuideMode = nextMode) }
            }
            "melody_mute" -> {
                val muted = json.optBoolean("muted", !midiPlayer.playbackState.value.isMelodyMuted)
                midiPlayer.setMelodyMute(muted)
            }
            "volume", "set_volume", "vol_set" -> {
                val colonVol = if (actionLower.contains(":")) actionLower.substringAfter(":").toDoubleOrNull() else null
                val vol = (colonVol ?: json.optDouble("volume", json.optDouble("value", 1.0))).toFloat().coerceIn(0.0f, 1.5f)
                midiPlayer.setVolume(vol)
                onUpdateStageSettings?.invoke { it.copy(masterVolume = vol) }
            }
            "vol_up" -> {
                val nextVol = (midiPlayer.playbackState.value.volume + 0.10f).coerceIn(0.0f, 1.5f)
                midiPlayer.setVolume(nextVol)
                onUpdateStageSettings?.invoke { it.copy(masterVolume = nextVol) }
                midiPlayer.showHudMessage("VOLUME: ${(nextVol * 100).toInt()}%")
            }
            "vol_down" -> {
                val nextVol = (midiPlayer.playbackState.value.volume - 0.10f).coerceIn(0.0f, 1.5f)
                midiPlayer.setVolume(nextVol)
                onUpdateStageSettings?.invoke { it.copy(masterVolume = nextVol) }
                midiPlayer.showHudMessage("VOLUME: ${(nextVol * 100).toInt()}%")
            }
            "mute", "toggle_mute", "vol_mute" -> {
                if (json.has("muted")) {
                    midiPlayer.setMasterMuted(json.optBoolean("muted"))
                } else {
                    midiPlayer.toggleMasterMute()
                }
            }
            "cycle_bgv", "bgv" -> {
                extraBgv = onCycleBgvRequested?.invoke()
                if (!extraBgv.isNullOrBlank()) {
                    midiPlayer.showHudMessage("BGV: $extraBgv")
                }
            }
            "cheer", "applause", "horn", "airhorn", "laugh", "buzzer", "fahhh", "buseng", "2beses" -> {
                val fxKey = if (action == "airhorn") "horn" else action
                midiPlayer.scoreEngine.playSoundFx(fxKey)
            }
            "insert_coin" -> midiPlayer.insertCoin(1)
            "toggle_coin_mode" -> {
                val next = !midiPlayer.playbackState.value.isCoinMode
                midiPlayer.setCoinMode(next)
                onUpdateStageSettings?.invoke { it.copy(isCoinMode = next) }
            }
            "remove_queue" -> {
                val idx = json.optInt("index", actionLower.substringAfter(":", "").toIntOrNull() ?: -1)
                val singerName = json.optString("singerName", "")
                var forbidden = false
                synchronized(reservationQueue) {
                    val item = reservationQueue.getOrNull(idx)
                    if (!isAdmin) {
                        if (item != null && !isQueueItemOwnedBySinger(item, singerName)) {
                            forbidden = true
                        } else if (item == null && normalizeSingerForOwnership(singerName).isBlank()) {
                            forbidden = true
                        }
                    }
                    if (!forbidden && idx in 0 until reservationQueue.size) {
                        reservationQueue.removeAt(idx)
                        normalizeQueueIndicesLocked()
                    }
                }
                if (forbidden) {
                    writeForbidden(output, "You can only remove your own reserved songs")
                    return
                }
            }
            "clear_queue" -> {
                synchronized(reservationQueue) {
                    reservationQueue.clear()
                }
            }
            "open_roulette" -> {
                val modeStr = actionLower.substringAfter(":", "").ifBlank { json.optString("mode", "") }
                val m = if (modeStr.isNotBlank()) DesktopPartyGameMode.fromParam(modeStr) else null
                fallbackRouletteOpen = true
                if (m != null) fallbackRouletteMode = m
                onRouletteAction?.invoke("open_roulette", m)
            }
            "close_roulette" -> {
                fallbackRouletteOpen = false
                onRouletteAction?.invoke("close_roulette", null)
            }
            "roulette_spin" -> {
                val modeStr = actionLower.substringAfter(":", "").ifBlank { json.optString("mode", "") }
                val m = if (modeStr.isNotBlank()) DesktopPartyGameMode.fromParam(modeStr) else null
                val dareTitle = json.optString("dareTitle", "").trim().ifBlank { null }
                val darePenalty = json.optString("penalty", json.optString("darePenalty", "")).trim().ifBlank { null }
                val targetRaw = json.optInt("targetScore", 0)
                val target = if (targetRaw > 0) targetRaw.coerceIn(50, 100) else null
                val spun = performRouletteSpin(m, dareTitle, darePenalty, target)
                val resp = JSONObject()
                    .put("success", true)
                    .put("action", action)
                    .put("result", rouletteResultToJson(spun))
                writeResponse(output, "200 OK", "application/json", resp.toString().toByteArray(StandardCharsets.UTF_8))
                return
            }
            "vote_battle" -> {
                val p = actionLower.substringAfter(":", "").toIntOrNull() ?: json.optInt("player", 0)
                val effClient = json.optString("clientId", "").trim().ifBlank { resolvedClientId }
                if (!midiPlayer.battleVoteManager.submitVote(effClient, p)) {
                    writeResponse(output, "400 Bad Request", "application/json", """{"success":false,"error":"player must be 1 or 2"}""".toByteArray())
                    return
                }
            }
        }
        val resp = JSONObject().put("success", true).put("action", action)
        if (extraBgv != null) resp.put("currentBgv", extraBgv)
        if (action == "vote_battle") {
            resp.put("battleVotes1", midiPlayer.battleVoteManager.votes1)
            resp.put("battleVotes2", midiPlayer.battleVoteManager.votes2)
        }
        writeResponse(output, "200 OK", "application/json", resp.toString().toByteArray(StandardCharsets.UTF_8))
    }

    private fun serveQrSvg(output: OutputStream) {
        val svg = generateQrSvg(serverUrl, 300)
        writeResponse(output, "200 OK", "image/svg+xml; charset=utf-8", svg.toByteArray(StandardCharsets.UTF_8))
    }

    private fun generateQrSvg(text: String, sizePx: Int): String {
        return try {
            val hints = EnumMap<EncodeHintType, Any>(EncodeHintType::class.java)
            hints[EncodeHintType.MARGIN] = 1
            val bitMatrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val width = bitMatrix.width
            val height = bitMatrix.height

            val sb = StringBuilder()
            sb.append("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 $width $height\" width=\"$width\" height=\"$height\">")
            sb.append("<rect width=\"100%\" height=\"100%\" fill=\"#FFFFFF\"/>")
            sb.append("<path fill=\"#000000\" d=\"")
            for (y in 0 until height) {
                for (x in 0 until width) {
                    if (bitMatrix.get(x, y)) {
                        sb.append("M$x,${y}h1v1h-1z ")
                    }
                }
            }
            sb.append("\"/></svg>")
            sb.toString()
        } catch (_: Exception) {
            "<svg xmlns=\"http://www.w3.org/2000/svg\"><text x=\"10\" y=\"20\">QR Code</text></svg>"
        }
    }

    private fun detectLocalIpAddress(): String {
        return try {
            val candidates = mutableListOf<NetworkInterfaceCandidate>()
            val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            for (intf in interfaces) {
                val up = runCatching { intf.isUp }.getOrDefault(false)
                val loopback = runCatching { intf.isLoopback }.getOrDefault(false)
                val p2p = runCatching { intf.isPointToPoint }.getOrDefault(false)
                val name = intf.name ?: ""
                val display = intf.displayName ?: name
                for (addr in Collections.list(intf.inetAddresses)) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        candidates.add(
                            NetworkInterfaceCandidate(
                                name = name,
                                displayName = display,
                                ipAddress = addr.hostAddress ?: "",
                                isUp = up,
                                isLoopback = loopback || addr.isLoopbackAddress,
                                isPointToPoint = p2p
                            )
                        )
                    }
                }
            }
            selectPreferredLanIpv4(candidates)
        } catch (_: Exception) {
            "127.0.0.1"
        }
    }

    private fun writeResponse(output: OutputStream, status: String, contentType: String, body: ByteArray) {
        val writer = OutputStreamWriter(output, StandardCharsets.UTF_8)
        writer.write("HTTP/1.1 $status\r\n")
        writer.write("Content-Type: $contentType\r\n")
        writer.write("Content-Length: ${body.size}\r\n")
        writer.write("Connection: close\r\n")
        writer.write("Access-Control-Allow-Origin: *\r\n")
        writer.write("\r\n")
        writer.flush()
        output.write(body)
        output.flush()
    }
}
