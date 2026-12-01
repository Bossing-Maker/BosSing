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
            "hamachi", "openvpn", "radmin", "clash", "mihomo", "sing-box",
            "surfshark", "nordlynx", "expressvpn", "proton", "mullvad",
            "cisco", "anyconnect", "fortinet", "rndis", "wi-fi direct",
            "teredo", "isatap", "bluetooth", "npcap",
            "loopback", "virtual", "km-test", "pseudo"
        )

        fun isVirtualOrIgnoredInterface(name: String, displayName: String): Boolean {
            val combined = "$name $displayName".lowercase(Locale.US)
            if (combined.startsWith("br-") || combined.contains(" br-")) return true
            return VIRTUAL_ADAPTER_KEYWORDS.any { kw -> combined.contains(kw) }
        }

        fun rankLanCandidates(candidates: List<NetworkInterfaceCandidate>): List<NetworkInterfaceCandidate> {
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
            if (validNonLoopback.isEmpty()) return emptyList()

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

            return pool.distinctBy { it.ipAddress }.sortedByDescending { scoreCandidate(it) }
        }

        fun selectPreferredLanIpv4(candidates: List<NetworkInterfaceCandidate>): String {
            return rankLanCandidates(candidates).firstOrNull()?.ipAddress ?: "127.0.0.1"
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

    @Volatile
    private var preferredIpOverride: String? = null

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

    fun getAvailableLanCandidates(): List<NetworkInterfaceCandidate> {
        return rankLanCandidates(enumerateLanCandidates())
    }

    fun getActiveAdapterLabel(): String {
        val ip = localIpAddress
        val match = getAvailableLanCandidates().firstOrNull { it.ipAddress == ip }
        return match?.displayName?.takeIf { it.isNotBlank() } ?: match?.name ?: "Local Network"
    }

    fun cyclePreferredLanIp(): String {
        val candidates = getAvailableLanCandidates()
        if (candidates.isEmpty()) {
            preferredIpOverride = null
            return refreshNetworkIp()
        }
        val curIp = localIpAddress
        val curIdx = candidates.indexOfFirst { it.ipAddress == curIp }
        val next = candidates[(curIdx + 1) % candidates.size]
        preferredIpOverride = next.ipAddress
        cachedLocalIp = next.ipAddress
        return next.ipAddress
    }

    fun refreshNetworkIp(): String {
        val candidates = enumerateLanCandidates()
        val ranked = rankLanCandidates(candidates)
        val overrideIp = preferredIpOverride
        val detected = if (overrideIp != null && ranked.any { it.ipAddress == overrideIp }) {
            overrideIp
        } else {
            preferredIpOverride = null
            ranked.firstOrNull()?.ipAddress ?: "127.0.0.1"
        }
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
        val html = DesktopKaraokeHtmlTemplates.buildRemoteHtml()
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
        json.put("synthEngine", midiPlayer.synthEngine)
        json.put("isBassMidiAvailable", midiPlayer.isBassMidiAvailable)
        json.put("isUsingBassMidi", midiPlayer.isUsingBassMidi)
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
            json.put("isLyricScrimEnabled", settings.effectiveLyricScrimLevel > 0.01f)
            json.put("lyricScrimLevel", settings.effectiveLyricScrimLevel)
            json.put("isDuetBattleEnabled", settings.isDuetBattleEnabled)
            json.put("duetPlayer1Name", settings.duetPlayer1Name)
            json.put("duetPlayer2Name", settings.duetPlayer2Name)
            json.put("lyricStylePreset", settings.lyricStylePreset)
            json.put("lyricOutlineGlowIntensity", settings.lyricOutlineGlowIntensity)
            json.put("lyricFontScale", settings.lyricFontScale)
            json.put("lyricVerticalPos", settings.lyricVerticalPos)
            json.put("lyricSyncOffsetMs", settings.lyricSyncOffsetMs)
        }

        val scoreState = midiPlayer.pitchScorer.scoreState.value
        json.put("isMicEnabled", scoreState.isMicEnabled)
        json.put("micLevel", scoreState.micLevel)
        json.put("isSinging", scoreState.isSinging)
        json.put("singerNoteName", scoreState.singerNoteName)
        json.put("targetNoteName", scoreState.targetNoteName)
        json.put("rating", scoreState.rating ?: "")
        json.put("runningScore", scoreState.runningScore)
        json.put("isMicMonitorEnabled", midiPlayer.micFxEngine.isMonitorEnabled)
        json.put("micVolume", midiPlayer.micFxEngine.micVolume.toDouble())
        json.put("echoLevel", midiPlayer.micFxEngine.echoLevel.toDouble())
        json.put("vocalPreset", midiPlayer.micFxEngine.vocalPreset.name)
        json.put("isNoiseGateEnabled", midiPlayer.micFxEngine.isNoiseGateEnabled)
        json.put("noiseGateThreshold", midiPlayer.micFxEngine.noiseGateThreshold.toDouble())
        json.put("isTonePresenceEnabled", midiPlayer.micFxEngine.isTonePresenceEnabled)
        json.put("vocalEqPreset", midiPlayer.micFxEngine.vocalEqPreset.name)
        json.put("vocalEqLowDb", midiPlayer.micFxEngine.vocalEqLowDb.toDouble())
        json.put("vocalEqMidDb", midiPlayer.micFxEngine.vocalEqMidDb.toDouble())
        json.put("vocalEqHighDb", midiPlayer.micFxEngine.vocalEqHighDb.toDouble())
        json.put("isKeypadVoiceEnabled", midiPlayer.buttonVoiceManager.isEnabled)
        json.put("isRecording", midiPlayer.performanceRecorder.isRecording.get())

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
        val html = DesktopKaraokeHtmlTemplates.buildStageHtml()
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
            "laugh" to "LAUGH",
            "buzzer" to "BUZZER",
            "fahhh" to "FAHHH",
            "buseng" to "BUSENG",
            "2beses" to "2 BESES",
            "kupal" to "KUPAL",
            "iyot" to "IYOT"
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
        val rawSound = try { JSONObject(body).optString("sound", "horn") } catch (_: Exception) { "horn" }
        val sound = rawSound.trim().lowercase(Locale.ROOT)
            .substringAfterLast('/').substringAfterLast('\\')
            .removeSuffix(".mp3").ifBlank { "horn" }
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
        if (action in listOf("stop", "cancel", "cancel_song", "next", "skip", "next_song") && !isAdmin) {
            writeForbidden(output, "Only Host Admin can skip or stop the song")
            return
        }
        if ((action.startsWith("vol_") || action in listOf("volume", "set_volume", "mute", "toggle_mute", "mic_volume", "melody_mute")) && !isAdmin) {
            writeForbidden(output, "Host Admin permission required to adjust volume")
            return
        }
        if (action in listOf(
                "echo_level",
                "vocal_preset",
                "vocal_eq_low",
                "vocal_eq_mid",
                "vocal_eq_high",
                "vocal_eq_preset",
                "vocal_eq_reset",
                "mic_monitor",
                "toggle_mic_monitor",
                "noise_gate",
                "noise_gate_toggle",
                "tone_presence",
                "tone_presence_toggle",
                "keypad_voice",
                "toggle_keypad_voice",
                "toggle_recording",
                "start_recording",
                "stop_recording"
            ) && !isAdmin
        ) {
            writeForbidden(output, "Host Admin permission required to adjust vocal FX or recorder settings")
            return
        }
        if (action in listOf("toggle_synth_engine", "synth_engine") && !isAdmin) {
            writeForbidden(output, "Host Admin permission required to switch synthesizer engine")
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
            "cancel", "cancel_song" -> midiPlayer.cancelSong()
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
            "mic_volume" -> {
                val colonVal = if (actionLower.contains(":")) actionLower.substringAfter(":").toDoubleOrNull() else null
                val rawVol = colonVal ?: when {
                    json.has("volume") -> json.optDouble("volume", 1.0)
                    json.has("micVolume") -> json.optDouble("micVolume", 1.0)
                    json.has("value") -> json.optDouble("value", 1.0)
                    else -> midiPlayer.micFxEngine.micVolume.toDouble()
                }
                val vol = (if (rawVol.isNaN()) 1.0 else rawVol).toFloat().coerceIn(0.0f, 1.5f)
                midiPlayer.setMicVolume(vol)
                onUpdateStageSettings?.invoke { it.copy(micVolume = vol) }
                midiPlayer.showHudMessage("MIC VOLUME: ${(vol * 100).toInt()}%")
            }
            "echo_level" -> {
                val colonVal = if (actionLower.contains(":")) actionLower.substringAfter(":").toDoubleOrNull() else null
                val rawLevel = colonVal ?: when {
                    json.has("echoLevel") -> json.optDouble("echoLevel", 0.40)
                    json.has("level") -> json.optDouble("level", 0.40)
                    json.has("volume") -> json.optDouble("volume", 0.40)
                    json.has("value") -> json.optDouble("value", 0.40)
                    else -> midiPlayer.micFxEngine.echoLevel.toDouble()
                }
                val level = (if (rawLevel.isNaN()) 0.40 else rawLevel).toFloat().coerceIn(0.0f, 1.0f)
                midiPlayer.setEchoLevel(level)
                onUpdateStageSettings?.invoke { it.copy(echoLevel = level) }
                midiPlayer.showHudMessage("ECHO LEVEL: ${(level * 100).toInt()}%")
            }
            "vocal_preset" -> {
                val rawActionVal = json.optString("action", "")
                val colonPreset = if (rawActionVal.contains(":")) rawActionVal.substringAfter(":").trim() else ""
                val rawPreset = colonPreset.ifBlank {
                    json.optString("preset", json.optString("vocalPreset", json.optString("mode", json.optString("value", "")))).trim()
                }
                val applyDefaultEcho = json.optBoolean("applyDefaultEcho", false)
                val resolved = midiPlayer.setVocalPreset(rawPreset.ifBlank { null }, applyDefaultEcho = applyDefaultEcho)
                val syncedEcho = midiPlayer.micFxEngine.echoLevel
                onUpdateStageSettings?.invoke {
                    if (applyDefaultEcho) {
                        it.copy(vocalPreset = resolved.name, echoLevel = syncedEcho)
                    } else {
                        it.copy(vocalPreset = resolved.name)
                    }
                }
            }
            "mic_monitor", "toggle_mic_monitor" -> {
                val colonEnabled = if (actionLower.contains(":")) {
                    when (actionLower.substringAfter(":").trim()) {
                        "on", "true", "1" -> true
                        "off", "false", "0" -> false
                        else -> null
                    }
                } else null
                val next = colonEnabled ?: if (json.has("enabled")) {
                    json.optBoolean("enabled", !midiPlayer.micFxEngine.isMonitorEnabled)
                } else {
                    !midiPlayer.micFxEngine.isMonitorEnabled
                }
                midiPlayer.setMicMonitorEnabled(next)
                onUpdateStageSettings?.invoke { it.copy(isMicMonitorEnabled = next) }
            }
            "noise_gate", "noise_gate_toggle" -> {
                val next = if (json.has("enabled")) {
                    json.optBoolean("enabled", !midiPlayer.micFxEngine.isNoiseGateEnabled)
                } else {
                    !midiPlayer.micFxEngine.isNoiseGateEnabled
                }
                midiPlayer.setNoiseGateEnabled(next)
                onUpdateStageSettings?.invoke { it.copy(isNoiseGateEnabled = next) }
                midiPlayer.showHudMessage("NOISE GATE: ${if (next) "ON" else "OFF"}")
            }
            "tone_presence", "tone_presence_toggle" -> {
                val next = if (json.has("enabled")) {
                    json.optBoolean("enabled", !midiPlayer.micFxEngine.isTonePresenceEnabled)
                } else {
                    !midiPlayer.micFxEngine.isTonePresenceEnabled
                }
                midiPlayer.setTonePresenceEnabled(next)
                onUpdateStageSettings?.invoke { it.copy(isTonePresenceEnabled = next) }
                midiPlayer.showHudMessage("VOCAL PRESENCE: ${if (next) "ON" else "OFF"}")
            }
            "vocal_eq_low", "vocal_eq_mid", "vocal_eq_high" -> {
                val colonVal = if (actionLower.contains(":")) actionLower.substringAfter(":").toDoubleOrNull() else null
                val rawDb = colonVal ?: json.optDouble("db", json.optDouble("value", 0.0))
                val db = (if (rawDb.isNaN()) 0.0 else rawDb).toFloat().coerceIn(-12.0f, 12.0f)
                when (action) {
                    "vocal_eq_low" -> midiPlayer.setVocalEqLowDb(db)
                    "vocal_eq_mid" -> midiPlayer.setVocalEqMidDb(db)
                    "vocal_eq_high" -> midiPlayer.setVocalEqHighDb(db)
                }
                val fx = midiPlayer.micFxEngine
                onUpdateStageSettings?.invoke {
                    it.copy(
                        vocalEqPreset = fx.vocalEqPreset.name,
                        vocalEqLowDb = fx.vocalEqLowDb,
                        vocalEqMidDb = fx.vocalEqMidDb,
                        vocalEqHighDb = fx.vocalEqHighDb
                    )
                }
                midiPlayer.showHudMessage("VOCAL EQ: ${fx.vocalEqLowDb}/${fx.vocalEqMidDb}/${fx.vocalEqHighDb} dB")
            }
            "vocal_eq_preset" -> {
                val rawActionVal = json.optString("action", "")
                val colonPreset = if (rawActionVal.contains(":")) rawActionVal.substringAfter(":").trim() else ""
                val rawPreset = colonPreset.ifBlank {
                    json.optString("preset", json.optString("vocalEqPreset", json.optString("value", ""))).trim()
                }
                val resolved = midiPlayer.setVocalEqPreset(rawPreset.ifBlank { null })
                val fx = midiPlayer.micFxEngine
                onUpdateStageSettings?.invoke {
                    it.copy(
                        vocalEqPreset = resolved.name,
                        vocalEqLowDb = fx.vocalEqLowDb,
                        vocalEqMidDb = fx.vocalEqMidDb,
                        vocalEqHighDb = fx.vocalEqHighDb
                    )
                }
            }
            "vocal_eq_reset" -> {
                midiPlayer.resetVocalEq()
                onUpdateStageSettings?.invoke {
                    it.copy(
                        vocalEqPreset = "FLAT",
                        vocalEqLowDb = 0.0f,
                        vocalEqMidDb = 0.0f,
                        vocalEqHighDb = 0.0f
                    )
                }
            }
            "keypad_voice", "toggle_keypad_voice" -> {
                val next = if (json.has("enabled")) {
                    json.optBoolean("enabled", !midiPlayer.buttonVoiceManager.isEnabled)
                } else {
                    !midiPlayer.buttonVoiceManager.isEnabled
                }
                midiPlayer.setKeypadVoiceEnabled(next)
                onUpdateStageSettings?.invoke { it.copy(isKeypadVoiceEnabled = next) }
                midiPlayer.showHudMessage("KEYPAD VOICE SFX: ${if (next) "ON" else "OFF"}")
            }
            "toggle_recording" -> {
                midiPlayer.toggleRecording()
            }
            "start_recording" -> {
                val title = json.optString("songTitle", "").trim().ifBlank { midiPlayer.playbackState.value.currentSong?.title }
                midiPlayer.startRecording(title)
            }
            "stop_recording" -> {
                midiPlayer.stopRecording()
            }
            "cycle_bgv", "bgv" -> {
                extraBgv = onCycleBgvRequested?.invoke()
                if (!extraBgv.isNullOrBlank()) {
                    midiPlayer.showHudMessage("BGV: $extraBgv")
                }
            }
            "cheer", "applause", "horn", "airhorn", "laugh", "buzzer", "fahhh", "buseng", "2beses", "kupal", "iyot" -> {
                val fxKey = if (action == "airhorn") "horn" else action
                midiPlayer.scoreEngine.playSoundFx(fxKey)
            }
            "insert_coin" -> midiPlayer.insertCoin(1)
            "toggle_coin_mode" -> {
                val next = !midiPlayer.playbackState.value.isCoinMode
                midiPlayer.setCoinMode(next)
                onUpdateStageSettings?.invoke { it.copy(isCoinMode = next) }
            }
            "toggle_synth_engine" -> {
                val nextEngine = midiPlayer.toggleSynthEngine()
                onUpdateStageSettings?.invoke { it.copy(synthEngine = nextEngine) }
            }
            "synth_engine" -> {
                val rawEngine = (if (actionLower.contains(":")) actionLower.substringAfter(":").trim() else "")
                    .ifBlank {
                        json.optString("engine", json.optString("value", json.optString("mode", ""))).trim()
                    }
                val normalized = when (rawEngine.uppercase(Locale.US)) {
                    "BASSMIDI", "BASS", "BASSMIDI_HD", "BASSMIDI HD" -> "BASSMIDI"
                    "RUSTYSYNTH", "RUST", "RUSTYSYNTH + WASAPI", "GERVILL", "FLUIDSYNTH", "FLUID" -> "RUSTYSYNTH"
                    else -> null
                }
                val targetEngine = normalized ?: if (midiPlayer.synthEngine == "BASSMIDI") "RUSTYSYNTH" else "BASSMIDI"
                if (targetEngine != midiPlayer.synthEngine) {
                    midiPlayer.toggleSynthEngine()
                } else {
                    midiPlayer.setSynthEngine(targetEngine)
                    if (midiPlayer.synthEngine == "BASSMIDI") {
                        if (midiPlayer.isBassMidiAvailable) {
                            val instCount = midiPlayer.activeInstrumentCount
                            midiPlayer.showHudMessage("SYNTH ENGINE: BASSMIDI HD ($instCount INST)")
                        } else {
                            midiPlayer.showHudMessage("BASSMIDI DLLS MISSING (libs/x64) — RUSTYSYNTH FALLBACK")
                        }
                    } else {
                        midiPlayer.showHudMessage("SYNTH ENGINE: RUSTYSYNTH + WASAPI")
                    }
                }
                onUpdateStageSettings?.invoke { it.copy(synthEngine = midiPlayer.synthEngine) }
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
        if (action in listOf(
                "mic_volume", "echo_level", "vocal_preset", "vocal_eq_low", "vocal_eq_mid",
                "vocal_eq_high", "vocal_eq_preset", "vocal_eq_reset", "mic_monitor", "toggle_mic_monitor",
                "noise_gate", "noise_gate_toggle", "tone_presence", "tone_presence_toggle",
                "keypad_voice", "toggle_keypad_voice"
            )
        ) {
            resp.put("micVolume", midiPlayer.micFxEngine.micVolume.toDouble())
            resp.put("echoLevel", midiPlayer.micFxEngine.echoLevel.toDouble())
            resp.put("vocalPreset", midiPlayer.micFxEngine.vocalPreset.name)
            resp.put("vocalEqPreset", midiPlayer.micFxEngine.vocalEqPreset.name)
            resp.put("vocalEqLowDb", midiPlayer.micFxEngine.vocalEqLowDb.toDouble())
            resp.put("vocalEqMidDb", midiPlayer.micFxEngine.vocalEqMidDb.toDouble())
            resp.put("vocalEqHighDb", midiPlayer.micFxEngine.vocalEqHighDb.toDouble())
            resp.put("isMicMonitorEnabled", midiPlayer.micFxEngine.isMonitorEnabled)
            resp.put("isNoiseGateEnabled", midiPlayer.micFxEngine.isNoiseGateEnabled)
            resp.put("isTonePresenceEnabled", midiPlayer.micFxEngine.isTonePresenceEnabled)
            resp.put("isKeypadVoiceEnabled", midiPlayer.buttonVoiceManager.isEnabled)
        }
        if (action in listOf("toggle_recording", "start_recording", "stop_recording")) {
            resp.put("isRecording", midiPlayer.performanceRecorder.isRecording.get())
        }
        if (action in listOf("toggle_synth_engine", "synth_engine")) {
            resp.put("synthEngine", midiPlayer.synthEngine)
            resp.put("isBassMidiAvailable", midiPlayer.isBassMidiAvailable)
            resp.put("isUsingBassMidi", midiPlayer.isUsingBassMidi)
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

    private fun enumerateLanCandidates(): List<NetworkInterfaceCandidate> {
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
            candidates
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun detectLocalIpAddress(): String {
        return selectPreferredLanIpv4(enumerateLanCandidates())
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
