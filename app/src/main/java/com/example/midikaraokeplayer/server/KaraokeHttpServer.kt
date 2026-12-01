package com.example.midikaraokeplayer.server

import android.content.Context
import android.util.Log
import com.example.midikaraokeplayer.model.LeaderboardEntry
import com.example.midikaraokeplayer.model.LyricLine
import com.example.midikaraokeplayer.model.SongItem
import com.example.midikaraokeplayer.util.NetworkHelper
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Collections
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import org.json.JSONObject

/**
 * Phase 18: Lightweight embedded HTTP Server for Wireless Smartphone Web Remote.
 *
 * Runs locally on Wi-Fi or Personal Hotspot (Zero Internet Required).
 * Allows party guests to scan a QR code, browse the songbook, reserve songs to the queue,
 * and control playback from their mobile browser.
 */
class KaraokeHttpServer(
    val port: Int = 8080,
    private val context: Context? = null,
    private val getStatus: () -> ServerStatus,
    private val searchSongs: (query: String) -> List<SongItem>,
    private val onReserveSong: (songNumber: Int, isFirst: Boolean, singerName: String?) -> Boolean,
    private val onControlAction: (action: String) -> Unit,
    private val getSongbookBytes: (() -> ByteArray)? = null,
    private val getSongbookHtml: (() -> String)? = null,
    private val getSoundBytes: ((fileName: String) -> ByteArray?)? = null,
    private val getLeaderboard: (() -> List<LeaderboardEntry>)? = null,
    private val getCatalogPage: ((query: String, letter: String, page: Int, limit: Int) -> List<SongItem>)? = null,
    private val getCategorySongs: ((category: String, query: String, page: Int, limit: Int) -> List<SongItem>)? = null,
    private val getAdminPassword: (() -> String)? = null,
    private val onResetLeaderboard: (() -> Unit)? = null,
    private val onReaction: ((emoji: String, label: String, senderName: String?) -> Unit)? = null,
    private val onSoundboard: ((soundId: String, senderName: String?) -> Boolean)? = null,
    private val getSoundboardList: (() -> List<String>)? = null,
    private val onRateSong: ((rating: Int, guestName: String?) -> Boolean)? = null,
    private val onSendGreeting: ((message: String, senderName: String?) -> Boolean)? = null,
    private val onCheckIn: ((singerName: String, avatar: String) -> Boolean)? = null,
    private val onCheckInWithOld: ((singerName: String, avatar: String, oldName: String?) -> Boolean)? = null,
    private val getAllSongs: (() -> List<SongItem>)? = null,
    private val getCurrentLyrics: (() -> List<LyricLine>)? = null
) {
    // Convenience constructor for 2-parameter onReserveSong lambdas
    constructor(
        port: Int = 8080,
        context: Context? = null,
        getStatus: () -> ServerStatus,
        searchSongs: (query: String) -> List<SongItem>,
        onReserveSong: (songNumber: Int, isFirst: Boolean) -> Boolean,
        onControlAction: (action: String) -> Unit,
        getSongbookBytes: (() -> ByteArray)? = null,
        getSongbookHtml: (() -> String)? = null,
        getSoundBytes: ((fileName: String) -> ByteArray?)? = null,
        getLeaderboard: (() -> List<LeaderboardEntry>)? = null,
        getCatalogPage: ((query: String, letter: String, page: Int, limit: Int) -> List<SongItem>)? = null,
        getCategorySongs: ((category: String, query: String, page: Int, limit: Int) -> List<SongItem>)? = null,
        getAdminPassword: (() -> String)? = null,
        onResetLeaderboard: (() -> Unit)? = null,
        onReaction: ((emoji: String, label: String, senderName: String?) -> Unit)? = null,
        onSoundboard: ((soundId: String, senderName: String?) -> Boolean)? = null,
        getSoundboardList: (() -> List<String>)? = null,
        onRateSong: ((rating: Int, guestName: String?) -> Boolean)? = null,
        onSendGreeting: ((message: String, senderName: String?) -> Boolean)? = null,
        onCheckIn: ((singerName: String, avatar: String) -> Boolean)? = null,
        onCheckInWithOld: ((singerName: String, avatar: String, oldName: String?) -> Boolean)? = null,
        getAllSongs: (() -> List<SongItem>)? = null
    ) : this(
        port = port,
        context = context,
        getStatus = getStatus,
        searchSongs = searchSongs,
        onReserveSong = { num, isFirst, _ -> onReserveSong(num, isFirst) },
        onControlAction = onControlAction,
        getSongbookBytes = getSongbookBytes,
        getSongbookHtml = getSongbookHtml,
        getSoundBytes = getSoundBytes,
        getLeaderboard = getLeaderboard,
        getCatalogPage = getCatalogPage,
        getCategorySongs = getCategorySongs,
        getAdminPassword = getAdminPassword,
        onResetLeaderboard = onResetLeaderboard,
        onReaction = onReaction,
        onSoundboard = onSoundboard,
        getSoundboardList = getSoundboardList,
        onRateSong = onRateSong,
        onSendGreeting = onSendGreeting,
        onCheckIn = onCheckIn,
        onCheckInWithOld = onCheckInWithOld,
        getAllSongs = getAllSongs,
        getCurrentLyrics = null
    )

    data class QueuedSongInfo(
        val index: Int,
        val songNumber: Int?,
        val title: String,
        val artist: String,
        val singerName: String? = null
    )

    data class ServerStatus(
        val isPlaying: Boolean,
        val currentSongTitle: String,
        val currentArtist: String = "",
        val currentKey: Int,
        val currentTempo: Int,
        val queueCount: Int,
        val queuedSongTitles: List<String>,
        val isMelodyGuideOn: Boolean = false,
        val melodyGuideMode: String = "OFF",
        val queuedSongs: List<QueuedSongInfo> = emptyList(),
        val isSongActive: Boolean = false,
        val currentSinger: String = "",
        val musicVolume: Float = 1.0f,
        val isMuted: Boolean = false,
        val bgvText: String = "BGV",
        val isRecording: Boolean = false,
        val crowdRatingAvg: Float = 0f,
        val crowdRatingCount: Int = 0,
        val isBattle: Boolean = false,
        val battleSinger1: String = "",
        val battleSinger2: String = "",
        val battleVotes1: Int = 0,
        val battleVotes2: Int = 0,
        val isMicEnabled: Boolean = false,
        val micVolume: Float = 1.0f,
        val echoLevel: Float = 0.40f,
        val vocalPreset: String = "classic",
        val isNoiseGateEnabled: Boolean = true,
        val isTonePresenceEnabled: Boolean = true,
        val bgvDimmer: Float = 0.40f,
        val currentPositionMs: Long = 0L,
        val activeLyricIndex: Int = -1,
        val totalDurationMs: Long = 0L,
        val highlightColorHex: String = "#00F5FF",
        val outlineThickness: Float = 6.0f,
        val fontDisplayName: String = "Radio Canada",
        val isAppForeground: Boolean = true
    )

    data class GuestDeviceSession(
        val clientIp: String,
        var currentSingerTag: String,
        var lastActiveMs: Long
    )

    companion object {
        private const val TAG = "KaraokeHttpServer"
        private const val MAX_HEADER_BYTES = 65_536
        private const val MAX_BODY_BYTES = 1_048_576
        private const val MAX_CLIENT_THREADS = 24
        private const val CLIENT_QUEUE_CAPACITY = 64
        private const val ADMIN_MAX_FAILURES = 5
        private const val ADMIN_LOCKOUT_MS = 30_000L
        private const val ADMIN_ATTEMPT_WINDOW_MS = 60_000L
    }

    val serverSessionId: String = java.util.UUID.randomUUID().toString()
    val checkedInSingers: MutableSet<String> = Collections.synchronizedSet(LinkedHashSet<String>())
    val guestDeviceSessions = ConcurrentHashMap<String, GuestDeviceSession>()
    private val adminFailureMap = ConcurrentHashMap<String, Pair<Int, Long>>()

    private fun parseJsonObject(body: String): JSONObject? {
        val trimmed = body.trim()
        if (!trimmed.startsWith("{")) return null
        return try {
            JSONObject(trimmed)
        } catch (_: Exception) {
            null
        }
    }

    private fun JSONObject?.optCleanString(key: String): String {
        if (this == null || !has(key) || isNull(key)) return ""
        return opt(key)?.toString() ?: ""
    }

    private fun isPasswordMatch(input: String, expected: String): Boolean {
        if (input.isBlank() || expected.isBlank()) return false
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            val inputHash = digest.digest(input.toByteArray(StandardCharsets.UTF_8))
            digest.reset()
            val expectedHash = digest.digest(expected.toByteArray(StandardCharsets.UTF_8))
            MessageDigest.isEqual(inputHash, expectedHash)
        } catch (_: Exception) {
            false
        }
    }

    fun recordGuestSession(clientIp: String, rawName: String?) {
        if (clientIp.isBlank()) return
        val now = System.currentTimeMillis()
        val cleanTag = rawName?.trim()?.takeIf { it.isNotBlank() } ?: ""
        var staleSingerNormToRemove: String? = null

        synchronized(guestDeviceSessions) {
            val existing = guestDeviceSessions[clientIp]
            if (existing != null) {
                existing.lastActiveMs = now
                if (cleanTag.isNotBlank()) {
                    if (existing.currentSingerTag.isNotBlank() && normalizeSingerName(existing.currentSingerTag) != normalizeSingerName(cleanTag)) {
                        staleSingerNormToRemove = normalizeSingerName(existing.currentSingerTag)
                    }
                    existing.currentSingerTag = cleanTag
                } else if (rawName != null) {
                    // Explicitly passed empty tag (e.g. ?singer= after logout) -> clear tag for this device
                    existing.currentSingerTag = ""
                }
            } else {
                guestDeviceSessions[clientIp] = GuestDeviceSession(
                    clientIp = clientIp,
                    currentSingerTag = cleanTag,
                    lastActiveMs = now
                )
            }
        }

        val oldNorm = staleSingerNormToRemove
        if (!oldNorm.isNullOrBlank()) {
            synchronized(checkedInSingers) {
                checkedInSingers.removeAll { normalizeSingerName(it) == oldNorm }
            }
        }
    }

    private fun normalizeSingerName(raw: String): String {
        return raw.trim()
            .replace(Regex("^[^a-zA-Z0-9]+"), "")
            .replace(Regex("[^a-zA-Z0-9]+$"), "")
            .trim()
            .lowercase(java.util.Locale.ROOT)
    }

    fun persistCheckedInSingers() {
        try {
            val snapshot = synchronized(checkedInSingers) { checkedInSingers.toSet() }
            context?.getSharedPreferences("KaraokeSettings", Context.MODE_PRIVATE)
                ?.edit()
                ?.putStringSet("registered_singers", snapshot)
                ?.apply()
        } catch (_: Exception) {}
    }

    fun clearAllSingers() {
        synchronized(checkedInSingers) {
            checkedInSingers.clear()
        }
        persistCheckedInSingers()
    }

    private fun createClientExecutor(): ThreadPoolExecutor {
        val threadCounter = AtomicInteger(1)
        val factory = ThreadFactory { runnable ->
            Thread(runnable, "KaraokeHttpWorker-${threadCounter.getAndIncrement()}").apply {
                isDaemon = true
            }
        }
        return ThreadPoolExecutor(
            4,
            MAX_CLIENT_THREADS,
            30L,
            TimeUnit.SECONDS,
            ArrayBlockingQueue(CLIENT_QUEUE_CAPACITY),
            factory
        ).apply {
            allowCoreThreadTimeOut(true)
        }
    }

    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private var threadPool: ThreadPoolExecutor = createClientExecutor()
    val isRunning = AtomicBoolean(false)
    var activePort: Int = port
        private set

    val serverUrl: String
        get() = "http://${NetworkHelper.getLocalIpAddress(context)}:$activePort"

    /**
     * Starts listening for mobile browser HTTP connections.
     */
    fun start(): Result<String> {
        if (isRunning.get()) return Result.success(serverUrl)
        clearAllSingers()

        return runCatching {
            // Try default port, fallback to next if port is already bound
            var currentTryPort = port
            var createdSocket: ServerSocket? = null
            for (offset in 0..5) {
                try {
                    createdSocket = ServerSocket(currentTryPort, 50, InetAddress.getByName("0.0.0.0"))
                    activePort = createdSocket.localPort
                    break
                } catch (e: Exception) {
                    Log.w(TAG, "Port $currentTryPort failed: ${e.message}")
                    currentTryPort++
                }
            }

            serverSocket = createdSocket ?: throw IllegalStateException("Could not bind HTTP server to port $port..${port + 5}")
            isRunning.set(true)
            if (threadPool.isShutdown) {
                threadPool = createClientExecutor()
            }

            acceptThread = Thread({
                while (isRunning.get()) {
                    try {
                        val client = serverSocket?.accept() ?: break
                        try {
                            threadPool.execute {
                                try {
                                    handleClient(client)
                                } catch (t: Throwable) {
                                    Log.w(TAG, "Client handling caught error: ${t.message}")
                                }
                            }
                        } catch (_: RejectedExecutionException) {
                            runCatching {
                                writeResponse(
                                    client.getOutputStream(),
                                    "503 Service Unavailable",
                                    "text/plain",
                                    "Server busy".toByteArray(StandardCharsets.UTF_8)
                                )
                            }
                            runCatching { client.close() }
                        }
                    } catch (e: Exception) {
                        if (!isRunning.get()) break
                        Log.e(TAG, "Error accepting client: ${e.message}")
                    }
                }
            }, "KaraokeHttpAccept").apply {
                isDaemon = true
                start()
            }

            Log.i(TAG, "Karaoke Web Remote Server live at $serverUrl")
            serverUrl
        }
    }

    /**
     * Stops the HTTP server and disconnects active sessions.
     */
    fun stop() {
        isRunning.set(false)
        try {
            serverSocket?.close()
        } catch (_: Exception) {}
        serverSocket = null
        try {
            acceptThread?.interrupt()
        } catch (_: Exception) {}
        acceptThread = null
        try {
            threadPool.shutdown()
            if (!threadPool.awaitTermination(500, TimeUnit.MILLISECONDS)) {
                threadPool.shutdownNow()
            }
        } catch (_: InterruptedException) {
            runCatching { threadPool.shutdownNow() }
        } catch (_: Exception) {
            runCatching { threadPool.shutdownNow() }
        }
    }

    private fun handleClient(socket: Socket) {
        try {
            socket.use { client ->
                client.soTimeout = 2500
                client.tcpNoDelay = true
                client.sendBufferSize = 65536
                val rawInput = java.io.BufferedInputStream(client.getInputStream(), 8192)
                val output = client.getOutputStream()

                // Read HTTP headers into a bounded buffer until \r\n\r\n or EOF
                val headerBytes = java.io.ByteArrayOutputStream()
                var prev1 = -1
                var prev2 = -1
                var prev3 = -1
                var headerExceeded = false
                while (true) {
                    val b = rawInput.read()
                    if (b == -1) break
                    if (headerBytes.size() >= MAX_HEADER_BYTES) {
                        headerExceeded = true
                        break
                    }
                    headerBytes.write(b)
                    if (prev3 == '\r'.code && prev2 == '\n'.code && prev1 == '\r'.code && b == '\n'.code) {
                        break
                    }
                    prev3 = prev2
                    prev2 = prev1
                    prev1 = b
                }
                if (headerExceeded) {
                    writeResponse(
                        output,
                        "431 Request Header Fields Too Large",
                        "application/json",
                        """{"success":false,"error":"HTTP headers exceed limit"}""".toByteArray(StandardCharsets.UTF_8)
                    )
                    return
                }
                if (headerBytes.size() == 0) return

                val headerText = headerBytes.toString(StandardCharsets.US_ASCII.name())
                val lines = headerText.split("\r\n")
                if (lines.isEmpty()) return

            val parts = lines[0].split(" ")
            if (parts.size < 2) return

            val method = parts[0]
            val fullPath = parts[1]

            // Parse Content-Length, Host, and Origin headers
            var contentLength = 0
            var hostHeader: String? = null
            var originHeader: String? = null
            for (i in 1 until lines.size) {
                val l = lines[i]
                when {
                    l.startsWith("Host:", ignoreCase = true) -> {
                        hostHeader = l.substringAfter(":").trim()
                    }
                    l.startsWith("Origin:", ignoreCase = true) -> {
                        originHeader = l.substringAfter(":").trim()
                    }
                    l.startsWith("Content-Length:", ignoreCase = true) -> {
                        val rawLen = l.substringAfter(":").trim().toLongOrNull()
                        if (rawLen == null || rawLen < 0L) {
                            writeResponse(
                                output,
                                "400 Bad Request",
                                "application/json",
                                """{"success":false,"error":"Invalid Content-Length"}""".toByteArray(StandardCharsets.UTF_8)
                            )
                            return
                        }
                        if (rawLen > MAX_BODY_BYTES) {
                            writeResponse(
                                output,
                                "413 Payload Too Large",
                                "application/json",
                                """{"success":false,"error":"Request body exceeds limit"}""".toByteArray(StandardCharsets.UTF_8)
                            )
                            return
                        }
                        contentLength = rawLen.toInt()
                    }
                }
            }

            // Block cross-origin browser CSRF POST requests when an external Origin header is present
            if (method == "POST" && !isAllowedPostOrigin(originHeader, hostHeader)) {
                writeResponse(
                    output,
                    "403 Forbidden",
                    "application/json",
                    """{"success":false,"error":"Cross-origin POST request blocked"}""".toByteArray(StandardCharsets.UTF_8)
                )
                return
            }

            // Read exact byte count if Content-Length specified (supports UTF-8 emojis & multibyte)
            val requestBody = if (contentLength > 0) {
                val bodyBytes = ByteArray(contentLength)
                var readTotal = 0
                while (readTotal < contentLength) {
                    val read = rawInput.read(bodyBytes, readTotal, contentLength - readTotal)
                    if (read == -1) break
                    readTotal += read
                }
                String(bodyBytes, 0, readTotal, StandardCharsets.UTF_8)
            } else ""

            val path = fullPath.substringBefore("?")
            val queryString = fullPath.substringAfter("?", "")

            val clientIp = client.inetAddress?.hostAddress ?: "127.0.0.1"
            val singerQuery = queryString.substringAfter("singer=", "").substringBefore("&").ifBlank { null }
            val decodedSinger = singerQuery?.let { try { URLDecoder.decode(it, "UTF-8") } catch (_: Exception) { it } }
            recordGuestSession(clientIp, decodedSinger)

            when {
                method == "OPTIONS" -> handleOptions(output)
                path == "/" || path == "/index.html" -> serveHtml(output)
                path == "/songbook" || path == "/api/songbook.html" -> serveSongbook(output)
                path == "/api/status" -> serveStatus(output)
                path == "/api/leaderboard" -> serveLeaderboard(output)
                path == "/api/qr" || path == "/api/qr.svg" -> serveQrSvg(output)
                path == "/api/songs" -> serveSongs(output, queryString)
                path.startsWith("/api/sound/") -> serveSound(output, path.substringAfterLast("/"))
                path == "/api/admin/verify" && method == "POST" -> handleAdminVerify(output, requestBody, clientIp)
                path == "/api/leaderboard/reset" && method == "POST" -> handleResetLeaderboard(output, requestBody)
                path == "/api/reserve" && method == "POST" -> handleReserve(output, requestBody)
                path == "/api/control" && method == "POST" -> handleControl(output, requestBody, clientIp)
                path == "/api/reaction" && method == "POST" -> handleReaction(output, requestBody)
                path == "/api/soundboard/list" -> handleSoundboardList(output)
                path == "/api/soundboard" && method == "POST" -> handleSoundboard(output, requestBody)
                path == "/api/rate" && method == "POST" -> handleRateSong(output, requestBody)
                path == "/api/greeting" && method == "POST" -> handleGreeting(output, requestBody)
                path == "/api/checkin" && method == "POST" -> handleCheckIn(output, requestBody, clientIp)
                path == "/api/roulette/spin" -> handleRouletteSpin(output, queryString)
                path == "/api/lyrics" -> serveLyrics(output)
                else -> serveNotFound(output)
            }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Client handling error: ${t.message}")
        }
    }

    private fun isAllowedPostOrigin(originHeader: String?, hostHeader: String?): Boolean {
        if (originHeader.isNullOrBlank()) {
            return true
        }
        if (originHeader.equals("null", ignoreCase = true)) {
            return false
        }
        val expectedHost = hostHeader?.trim()?.let { rawHost ->
            if (rawHost.startsWith("[")) rawHost.substringAfter("[").substringBefore("]")
            else rawHost.substringBefore(":")
        }?.lowercase() ?: return true

        val originHost = try {
            URI(originHeader).host?.trim('[', ']')?.lowercase()
        } catch (_: Exception) {
            null
        } ?: return false

        if (originHost == expectedHost) return true
        val loopbackHosts = setOf("localhost", "127.0.0.1", "::1")
        return originHost in loopbackHosts && expectedHost in loopbackHosts
    }

    private fun handleOptions(output: OutputStream) {
        writeResponse(output, "204 No Content", "text/plain", ByteArray(0))
    }

    private fun escapeJson(str: String): String {
        val sb = StringBuilder(str.length + 16)
        for (c in str) {
            when (c) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                else -> {
                    if (c < ' ') {
                        sb.append(String.format(java.util.Locale.US, "\\u%04x", c.code))
                    } else {
                        sb.append(c)
                    }
                }
            }
        }
        return sb.toString()
    }

    private fun serveQrSvg(output: OutputStream) {
        val targetUrl = if (serverUrl.contains("?")) "$serverUrl&qr=1" else if (serverUrl.endsWith("/")) "${serverUrl}?qr=1" else "$serverUrl/?qr=1"
        val svg = com.example.midikaraokeplayer.util.QrCodeHelper.generateQrSvg(targetUrl, fgColor = "#000000", bgColor = "#FFFFFF", sizePx = 300)
            ?: "<svg xmlns=\"http://www.w3.org/2000/svg\"><text x=\"10\" y=\"20\">QR Error</text></svg>"
        val bytes = svg.toByteArray(StandardCharsets.UTF_8)
        writeResponse(output, "200 OK", "image/svg+xml; charset=utf-8", bytes)
    }

    private fun serveHtml(output: OutputStream) {
        val htmlBytes = HTML_PAGE.toByteArray(StandardCharsets.UTF_8)
        writeResponse(output, "200 OK", "text/html; charset=utf-8", htmlBytes)
    }

    private fun serveSongbook(output: OutputStream) {
        val bytes = getSongbookBytes?.invoke()
            ?: getSongbookHtml?.invoke()?.toByteArray(StandardCharsets.UTF_8)
            ?: "<html><body><h1>Songbook Not Ready</h1></body></html>".toByteArray(StandardCharsets.UTF_8)
        writeResponse(output, "200 OK", "text/html; charset=utf-8", bytes)
    }

    private fun serveStatus(output: OutputStream) {
        val status = getStatus()
        val queueJson = status.queuedSongTitles.joinToString(",") { "\"${escapeJson(it)}\"" }
        val queueDetailsJson = status.queuedSongs.joinToString(",") { q ->
            """{"index":${q.index},"number":${q.songNumber ?: 0},"title":"${escapeJson(q.title)}","artist":"${escapeJson(q.artist)}","singerName":"${escapeJson(q.singerName ?: "")}"}"""
        }
        val checkedInSnapshot = synchronized(checkedInSingers) { checkedInSingers.toList() }
        val allActiveSingers = (checkedInSnapshot +
                listOfNotNull(status.currentSinger.takeIf { it.isNotBlank() }) +
                status.queuedSongs.mapNotNull { it.singerName?.takeIf { s -> s.isNotBlank() } })
            .distinctBy { it.trim().replace(Regex("^[^a-zA-Z0-9]+"), "").replace(Regex("[^a-zA-Z0-9]+$"), "").trim().lowercase().ifBlank { it.lowercase() } }
        val activeSingersJson = allActiveSingers.joinToString(",") { "\"${escapeJson(it)}\"" }

        val now = System.currentTimeMillis()

        synchronized(guestDeviceSessions) {
            guestDeviceSessions.values.removeAll { (now - it.lastActiveMs) > 60000L }
        }

        val activeDevicePresence = synchronized(guestDeviceSessions) {
            val fromSessions = guestDeviceSessions.values.map { session ->
                val isOnline = (now - session.lastActiveMs) <= 20000L
                val displayName = if (session.currentSingerTag.isNotBlank()) {
                    session.currentSingerTag
                } else {
                    "Guest 📱"
                }
                Triple(displayName, isOnline, session.currentSingerTag.isNotBlank())
            }
            val registeredNormalizedInSessions = guestDeviceSessions.values
                .map { normalizeSingerName(it.currentSingerTag) }
                .filter { it.isNotBlank() }
                .toSet()

            val offlineRegistered = checkedInSnapshot.filter { s ->
                normalizeSingerName(s) !in registeredNormalizedInSessions
            }.map { s ->
                Triple(s, false, true)
            }

            (fromSessions + offlineRegistered).map { (name, isOnline, isRegistered) ->
                """{"name":"${escapeJson(name)}","isOnline":$isOnline,"isRegistered":$isRegistered}"""
            }
        }
        val presenceJson = activeDevicePresence.joinToString(",")

        val jsonString = """{"sessionId":"$serverSessionId","serverTimeMs":$now,"isAppForeground":${status.isAppForeground},"isPlaying":${status.isPlaying},"isSongActive":${status.isSongActive},"currentSong":"${escapeJson(status.currentSongTitle)}","currentArtist":"${escapeJson(status.currentArtist)}","currentSinger":"${escapeJson(status.currentSinger)}","currentKey":${status.currentKey},"currentTempo":${status.currentTempo},"queueCount":${status.queueCount},"queue":[$queueJson],"queuedDetails":[$queueDetailsJson],"activeSingers":[$activeSingersJson],"guestPresence":[$presenceJson],"isMelodyGuideOn":${status.isMelodyGuideOn},"melodyGuideMode":"${escapeJson(status.melodyGuideMode)}","musicVolume":${status.musicVolume},"isMuted":${status.isMuted},"bgvText":"${escapeJson(status.bgvText)}","isRecording":${status.isRecording},"crowdRatingAvg":${status.crowdRatingAvg},"crowdRatingCount":${status.crowdRatingCount},"isBattle":${status.isBattle},"battleSinger1":"${escapeJson(status.battleSinger1)}","battleSinger2":"${escapeJson(status.battleSinger2)}","battleVotes1":${status.battleVotes1},"battleVotes2":${status.battleVotes2},"isMicEnabled":${status.isMicEnabled},"micVolume":${status.micVolume},"echoLevel":${status.echoLevel},"vocalPreset":"${escapeJson(status.vocalPreset)}","isNoiseGateEnabled":${status.isNoiseGateEnabled},"isTonePresenceEnabled":${status.isTonePresenceEnabled},"bgvDimmer":${status.bgvDimmer},"currentPositionMs":${status.currentPositionMs},"activeLyricIndex":${status.activeLyricIndex},"totalDurationMs":${status.totalDurationMs},"highlightColorHex":"${escapeJson(status.highlightColorHex)}","outlineThickness":${status.outlineThickness},"fontDisplayName":"${escapeJson(status.fontDisplayName)}"}"""
        val bytes = jsonString.toByteArray(StandardCharsets.UTF_8)
        writeResponse(output, "200 OK", "application/json", bytes)
    }

    private fun serveLyrics(output: OutputStream) {
        val status = getStatus()
        val lines = getCurrentLyrics?.invoke() ?: emptyList()
        val hasLyrics = lines.isNotEmpty()
        val linesJson = if (hasLyrics) {
            lines.mapIndexed { idx, line ->
                val syllablesJson = if (line.syllables.isNotEmpty()) {
                    line.syllables.joinToString(",") { syl ->
                        """{"text":"${escapeJson(syl.text)}","startMs":${syl.startMs},"durMs":${syl.durationMs}}"""
                    }
                } else ""
                """{"index":$idx,"timeMs":${line.timestampMs},"durMs":${line.durationMs},"text":"${escapeJson(line.text)}","syllables":[$syllablesJson]}"""
            }.joinToString(",")
        } else ""

        val now = System.currentTimeMillis()
        val jsonString = """{"hasLyrics":$hasLyrics,"serverTimeMs":$now,"title":"${escapeJson(status.currentSongTitle)}","artist":"${escapeJson(status.currentArtist)}","currentPositionMs":${status.currentPositionMs},"activeLyricIndex":${status.activeLyricIndex},"totalDurationMs":${status.totalDurationMs},"highlightColorHex":"${escapeJson(status.highlightColorHex)}","outlineThickness":${status.outlineThickness},"fontDisplayName":"${escapeJson(status.fontDisplayName)}","lines":[$linesJson]}"""
        val bytes = jsonString.toByteArray(StandardCharsets.UTF_8)
        writeResponse(output, "200 OK", "application/json; charset=utf-8", bytes)
    }

    private fun serveLeaderboard(output: OutputStream) {
        val list = getLeaderboard?.invoke() ?: emptyList()
        val itemsJson = list.take(15).mapIndexed { idx, e ->
            """{"rank":${idx + 1},"singerName":"${escapeJson(e.singerName)}","songTitle":"${escapeJson(e.songTitle)}","songArtist":"${escapeJson(e.songArtist)}","score":${e.score},"difficulty":"${escapeJson(e.difficulty.displayName)}","crowdRating":${e.crowdRating ?: 0f},"crowdRatingCount":${e.crowdRatingCount}}"""
        }.joinToString(",")
        val jsonString = "[$itemsJson]"
        val bytes = jsonString.toByteArray(StandardCharsets.UTF_8)
        writeResponse(output, "200 OK", "application/json", bytes)
    }

    private fun handleResetLeaderboard(output: OutputStream, body: String = "") {
        val json = parseJsonObject(body)
        val adminKey = json.optCleanString("adminKey")
        val expectedAdminPass = getAdminPassword?.invoke()
        val isAdmin = expectedAdminPass == null || isPasswordMatch(adminKey, expectedAdminPass)
        if (!isAdmin) {
            val jsonString = """{"success":false,"error":"Host Admin permission required to reset Hall of Fame"}"""
            writeResponse(output, "403 Forbidden", "application/json", jsonString.toByteArray(StandardCharsets.UTF_8))
            return
        }
        onResetLeaderboard?.invoke() ?: onControlAction("reset_leaderboard")
        val jsonString = """{"success":true,"message":"Hall of Fame reset"}"""
        val bytes = jsonString.toByteArray(StandardCharsets.UTF_8)
        writeResponse(output, "200 OK", "application/json", bytes)
    }

    private fun handleRouletteSpin(output: OutputStream, queryString: String = "") {
        onControlAction("roulette_spin")

        val modeParam = queryString.split("&")
            .firstOrNull { it.startsWith("mode=") }
            ?.substringAfter("mode=")
            ?.lowercase(java.util.Locale.ROOT) ?: ""

        val status = getStatus()
        val checkedInSnapshot = synchronized(checkedInSingers) { checkedInSingers.toList() }
        val registeredSingers = (listOfNotNull(status.currentSinger.takeIf { it.isNotBlank() }) +
                status.queuedSongs.mapNotNull { it.singerName?.takeIf { s -> s.isNotBlank() } } +
                checkedInSnapshot)
            .flatMap { raw ->
                com.example.midikaraokeplayer.model.BattleHelper.parseBattleSingers(raw)?.let { listOf(it.first, it.second) }
                    ?: listOf(raw)
            }
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.replace(Regex("^[^a-zA-Z0-9]+"), "").replace(Regex("[^a-zA-Z0-9]+$"), "").trim().lowercase().ifBlank { it.lowercase() } }

        val chosenSinger = if (modeParam == "battle") {
            when {
                registeredSingers.size >= 2 -> {
                    val shuffled = registeredSingers.shuffled()
                    "${shuffled[0]} vs ${shuffled[1]}"
                }
                registeredSingers.size == 1 -> "${registeredSingers[0]} vs Challenger 2"
                else -> "Singer 1 vs Singer 2"
            }
        } else {
            if (registeredSingers.isNotEmpty()) registeredSingers.random() else "Mystery Singer 🎤"
        }

        val challenges = listOf(
            Triple("🎸", "90s Rock / Aegis", listOf("aegis", "rock", "eraserheads", "rivermaya", "queen", "parokya", "siakol", "scorpions", "journey", "bon jovi", "metallica", "guns")),
            Triple("💖", "OPM Classic Love", listOf("love", "regine", "sharon", "martin", "gary", "ikaw", "mahal", "puso", "kahit", "sana", "forever", "heart", "alone", "miss")),
            Triple("🕺", "Party Dance Hits", listOf("dance", "disco", "party", "uptown", "abba", "vst", "hagibis", "tala", "bboom", "dynamite", "groove", "shake", "boogie")),
            Triple("🌟", "Videoke Anthems", listOf("my way", "total eclipse", "delilah", "sinister", "careless", "hotel", "touch", "wonderful", "piano", "stand by me", "yesterday", "sweet child")),
            Triple("👑", "Bossing Challenge", emptyList<String>()),
            Triple("🎲", "Wildcard Mystery", emptyList<String>())
        )
        val chosenChallenge = challenges.random()

        val allSongs = getAllSongs?.invoke() ?: searchSongs("")
        val matchingSongs = if (chosenChallenge.third.isNotEmpty() && allSongs.isNotEmpty()) {
            val kw = chosenChallenge.third
            val matches = allSongs.filter { s ->
                val title = s.title.lowercase(java.util.Locale.ROOT)
                val artist = s.artist.lowercase(java.util.Locale.ROOT)
                kw.any { title.contains(it) || artist.contains(it) }
            }
            if (matches.isNotEmpty()) matches else allSongs
        } else {
            allSongs
        }

        val chosenSong = if (matchingSongs.isNotEmpty()) {
            matchingSongs.random()
        } else {
            com.example.midikaraokeplayer.model.SongItem(
                id = "roulette_random",
                title = "Mystery Videoke Hit",
                artist = "Popular Artist",
                uriString = "",
                songNumber = 1001
            )
        }

        val sNum = chosenSong.songNumber ?: 0
        val sTitle = escapeJson(chosenSong.title)
        val sArtist = escapeJson(chosenSong.artist)
        val sSinger = escapeJson(chosenSinger)
        val cEmoji = escapeJson(chosenChallenge.first)
        val cTitle = escapeJson(chosenChallenge.second)

        val dares = listOf(
            Pair("🍺 Shot on the Line!", "Below 80 pts = 1 Penalty Shot (Tagay na Bossing!)"),
            Pair("🙈 Eyes Closed Verse!", "Sing Verse 1 with eyes closed! Below 80 = 1 Penalty Shot!"),
            Pair("🎭 Teleserye Drama Mode!", "Dramatic telenovela gestures! Below 80 = 1 Penalty Shot!"),
            Pair("💃 Dance Machine!", "Must dance continuously while singing! Below 80 = 1 Penalty Shot!"),
            Pair("🐿️ Falsetto / Head Voice!", "Hit chorus in high falsetto! Below 75 = 1 Penalty Shot!"),
            Pair("👑 Bossing Challenge!", "Target 85+ points! Below 85 = 2 Penalty Shots!")
        )
        val chosenDare = dares.random()
        val dTitle = escapeJson(chosenDare.first)
        val dPenalty = escapeJson(chosenDare.second)
        val dTarget = if (chosenDare.first.contains("75")) 75 else if (chosenDare.first.contains("85")) 85 else 80

        val json = """{"success":true,"singer":"$sSinger","challenge":{"emoji":"$cEmoji","title":"$cTitle"},"song":{"number":$sNum,"title":"$sTitle","artist":"$sArtist"},"dare":{"title":"$dTitle","targetScore":$dTarget,"penalty":"$dPenalty"}}"""
        writeResponse(output, "200 OK", "application/json", json.toByteArray(StandardCharsets.UTF_8))
    }

    private fun serveSound(output: OutputStream, fileName: String) {
        val cleanName = try {
            URLDecoder.decode(fileName, "UTF-8")
        } catch (_: Exception) {
            fileName
        }
        if (cleanName.isBlank() || cleanName.contains("..") || cleanName.contains("/") || cleanName.contains("\\")) {
            serveNotFound(output)
            return
        }
        val bytes = getSoundBytes?.invoke(cleanName)
        if (bytes != null && bytes.isNotEmpty()) {
            writeResponse(output, "200 OK", "audio/mpeg", bytes)
        } else {
            serveNotFound(output)
        }
    }

    private fun serveSongs(output: OutputStream, query: String) {
        var queryParam = ""
        var letterParam = "ALL"
        var categoryParam = ""
        var pageParam = 0
        var limitParam = 50

        if (query.isNotEmpty()) {
            for (part in query.split("&")) {
                val k = part.substringBefore("=")
                val v = part.substringAfter("=", "")
                when (k) {
                    "q" -> queryParam = try { URLDecoder.decode(v, "UTF-8") } catch (_: Exception) { v }
                    "letter" -> letterParam = try { URLDecoder.decode(v, "UTF-8") } catch (_: Exception) { v }
                    "category" -> categoryParam = try { URLDecoder.decode(v, "UTF-8") } catch (_: Exception) { v }
                    "page" -> pageParam = v.toIntOrNull() ?: 0
                    "limit" -> limitParam = (v.toIntOrNull() ?: 50).coerceIn(1, 100)
                }
            }
        }

        val resolvedCategory = if (categoryParam.isNotBlank()) {
            categoryParam
        } else {
            com.example.midikaraokeplayer.library.CategoryFilterMatchers.resolveCategoryKey(queryParam) ?: ""
        }

        val results = if (resolvedCategory.isNotBlank() && getCategorySongs != null) {
            getCategorySongs.invoke(resolvedCategory, queryParam, pageParam, limitParam)
        } else if (getCatalogPage != null) {
            getCatalogPage.invoke(queryParam, letterParam, pageParam, limitParam)
        } else {
            val searched = searchSongs(queryParam)
            val offset = (pageParam * limitParam).coerceAtLeast(0)
            searched.drop(offset).take(limitParam)
        }

        val itemsJson = results.joinToString(",") { s ->
            """{"number":${s.songNumber ?: 0},"title":"${escapeJson(s.title)}","artist":"${escapeJson(s.artist)}","duration":"${escapeJson(s.durationFormatted)}"}"""
        }
        val jsonString = "[$itemsJson]"
        val bytes = jsonString.toByteArray(StandardCharsets.UTF_8)
        writeResponse(output, "200 OK", "application/json", bytes)
    }

    private fun handleReserve(output: OutputStream, body: String) {
        val json = parseJsonObject(body)
        val songNumber = if (json != null && json.has("songNumber") && !json.isNull("songNumber")) {
            json.opt("songNumber")?.toString()?.toIntOrNull() ?: 0
        } else 0
        val isFirst = json?.optBoolean("isFirst", false) ?: false
        val singerName = json.optCleanString("singerName").trim().ifBlank { null }
        val adminKey = json.optCleanString("adminKey")

        val expectedAdminPass = getAdminPassword?.invoke()
        val isAdmin = expectedAdminPass == null || isPasswordMatch(adminKey, expectedAdminPass)

        if (isFirst && !isAdmin) {
            val jsonString = """{"success":false,"error":"Host Admin permission required for Priority RSV"}"""
            writeResponse(output, "403 Forbidden", "application/json", jsonString.toByteArray(StandardCharsets.UTF_8))
            return
        }

        if (!singerName.isNullOrBlank()) {
            val fullSinger = if (singerName.startsWith("🎤") || Regex("""^\p{So}|\p{Sk}""", RegexOption.IGNORE_CASE).containsMatchIn(singerName)) singerName.trim() else "🎤 ${singerName.trim()}"
            val norm = singerName.trim().replace(Regex("^[^a-zA-Z0-9]+"), "").replace(Regex("[^a-zA-Z0-9]+$"), "").trim().lowercase()
            synchronized(checkedInSingers) {
                checkedInSingers.removeAll { s ->
                    val sNorm = s.trim().replace(Regex("^[^a-zA-Z0-9]+"), "").replace(Regex("[^a-zA-Z0-9]+$"), "").trim().lowercase()
                    sNorm == norm
                }
                checkedInSingers.add(fullSinger)
            }
            persistCheckedInSingers()
        }

        val success = onReserveSong(songNumber, isFirst, singerName)
        val singerMsg = if (!singerName.isNullOrBlank()) " for $singerName" else ""
        val messageText = if (success) "Song #$songNumber Reserved$singerMsg!" else "Could not reserve song."
        val jsonString = """{"success":$success,"message":"${escapeJson(messageText)}"}"""
        val bytes = jsonString.toByteArray(StandardCharsets.UTF_8)
        writeResponse(output, "200 OK", "application/json", bytes)
    }

    private fun handleAdminVerify(output: OutputStream, body: String, clientIp: String = "127.0.0.1") {
        val now = System.currentTimeMillis()
        val ipKey = clientIp.ifBlank { "127.0.0.1" }
        val prevAttempt = adminFailureMap[ipKey]
        if (prevAttempt != null && prevAttempt.first >= ADMIN_MAX_FAILURES && (now - prevAttempt.second) < ADMIN_LOCKOUT_MS) {
            val jsonString = """{"success":false,"error":"Too many failed admin attempts. Please wait 30 seconds."}"""
            writeResponse(output, "429 Too Many Requests", "application/json", jsonString.toByteArray(StandardCharsets.UTF_8))
            return
        }

        val json = parseJsonObject(body)
        val inputPass = json.optCleanString("password").ifBlank { json.optCleanString("key") }
        val expected = getAdminPassword?.invoke()?.ifBlank { "BosSingAdmin" } ?: "BosSingAdmin"
        val correct = isPasswordMatch(inputPass, expected)
        if (correct) {
            adminFailureMap.remove(ipKey)
        } else {
            val newCount = if (prevAttempt != null && (now - prevAttempt.second) <= ADMIN_ATTEMPT_WINDOW_MS) {
                prevAttempt.first + 1
            } else {
                1
            }
            adminFailureMap[ipKey] = newCount to now
        }
        val jsonString = """{"success":$correct,"sessionId":"$serverSessionId","message":"${if (correct) "Host Admin Unlocked" else "Incorrect Host Password"}"}"""
        val bytes = jsonString.toByteArray(StandardCharsets.UTF_8)
        writeResponse(output, "200 OK", "application/json", bytes)
    }

    private fun handleControl(output: OutputStream, body: String, clientIp: String = "") {
        val json = parseJsonObject(body)
        val action = json.optCleanString("action")
        val digit = json.optCleanString("digit").trim().takeIf { it.length == 1 && it[0].isLetterOrDigit() }
        val songNumber = if (json != null && json.has("songNumber") && !json.isNull("songNumber")) {
            json.opt("songNumber")?.toString()?.toIntOrNull()
        } else null
        val index = if (json != null && json.has("index") && !json.isNull("index")) {
            json.opt("index")?.toString()?.toIntOrNull()
        } else null
        val adminKey = json.optCleanString("adminKey")
        val singerName = json.optCleanString("singerName").trim()
        val volumeVal = if (json != null && json.has("volume") && !json.isNull("volume")) {
            json.optDouble("volume", Double.NaN).takeIf { !it.isNaN() }?.toFloat()
        } else null
        val presetVal = json.optCleanString("preset").trim()
        val dimmerVal = if (json != null && json.has("dimmer") && !json.isNull("dimmer")) {
            json.optDouble("dimmer", Double.NaN).takeIf { !it.isNaN() }?.toFloat()
        } else null

        val expectedAdminPass = getAdminPassword?.invoke()
        val isAdmin = expectedAdminPass == null || isPasswordMatch(adminKey, expectedAdminPass)

        if (action == "reaction") {
            val emoji = json.optCleanString("emoji").trim().ifBlank { "🔥" }
            val label = json.optCleanString("label").trim().ifBlank { "Hype" }
            onReaction?.invoke(emoji, label, singerName.ifBlank { null })
            val jsonString = """{"success":true}"""
            writeResponse(output, "200 OK", "application/json", jsonString.toByteArray(StandardCharsets.UTF_8))
            return
        }

        // Restrict sensitive actions to Host Admin
        if (action == "clear_queue" && !isAdmin) {
            val jsonString = """{"success":false,"error":"Host Admin permission required to clear queue"}"""
            writeResponse(output, "403 Forbidden", "application/json", jsonString.toByteArray(StandardCharsets.UTF_8))
            return
        }

        if ((action == "stop" || action == "next") && !isAdmin) {
            val jsonString = """{"success":false,"error":"Only Host Admin can skip or stop the song"}"""
            writeResponse(output, "403 Forbidden", "application/json", jsonString.toByteArray(StandardCharsets.UTF_8))
            return
        }

        if (action.startsWith("vol_") && !isAdmin) {
            val jsonString = """{"success":false,"error":"Host Admin permission required to adjust volume"}"""
            writeResponse(output, "403 Forbidden", "application/json", jsonString.toByteArray(StandardCharsets.UTF_8))
            return
        }

        val isHostMixerAction = action == "mic_toggle" ||
            action == "mic_volume" ||
            action == "echo_level" ||
            action == "vocal_preset" ||
            action == "noise_gate_toggle" ||
            action == "tone_presence_toggle" ||
            action == "bgv_dimmer"
        if (isHostMixerAction && !isAdmin) {
            val jsonString = """{"success":false,"error":"Host Admin permission required for audio mixer controls"}"""
            writeResponse(output, "403 Forbidden", "application/json", jsonString.toByteArray(StandardCharsets.UTF_8))
            return
        }

        if (action.startsWith("remove_singer:") && !isAdmin) {
            val singerToRemove = action.removePrefix("remove_singer:").trim()
            val normToRemove = normalizeSingerName(singerToRemove)
            val callerTag = synchronized(guestDeviceSessions) {
                guestDeviceSessions[clientIp]?.currentSingerTag.orEmpty()
            }
            val normCaller = normalizeSingerName(callerTag)
            val isSelfRemoval = normCaller.isNotBlank() && normToRemove.isNotBlank() && normCaller == normToRemove
            if (!isSelfRemoval) {
                val jsonString = """{"success":false,"error":"Host Admin permission required to remove other singers"}"""
                writeResponse(output, "403 Forbidden", "application/json", jsonString.toByteArray(StandardCharsets.UTF_8))
                return
            }
        }

        if (singerName.isNotBlank()) {
            val fullSinger = if (singerName.startsWith("🎤") || Regex("""^\p{So}|\p{Sk}""", RegexOption.IGNORE_CASE).containsMatchIn(singerName)) singerName.trim() else "🎤 ${singerName.trim()}"
            val norm = singerName.trim().replace(Regex("^[^a-zA-Z0-9]+"), "").replace(Regex("[^a-zA-Z0-9]+$"), "").trim().lowercase()
            synchronized(checkedInSingers) {
                checkedInSingers.removeAll { s ->
                    val sNorm = s.trim().replace(Regex("^[^a-zA-Z0-9]+"), "").replace(Regex("[^a-zA-Z0-9]+$"), "").trim().lowercase()
                    sNorm == norm
                }
                checkedInSingers.add(fullSinger)
            }
            persistCheckedInSingers()
        }

        val fullAction = when {
            action == "digit" && digit != null -> "digit_$digit"
            (action == "play_song" || action == "play_dial") && songNumber != null -> {
                if (singerName.isNotBlank()) "play_song:$songNumber:$singerName" else "play_song:$songNumber"
            }
            action == "remove_queue" && index != null -> {
                // If not admin, verify caller owns this queued song (via singerName or IP session)
                if (!isAdmin) {
                    val effectiveSinger = singerName.ifBlank {
                        synchronized(guestDeviceSessions) {
                            guestDeviceSessions[clientIp]?.currentSingerTag.orEmpty()
                        }
                    }
                    val status = getStatus()
                    val item = status.queuedSongs.getOrNull(index)
                    val itemSinger = item?.singerName ?: ""
                    val normEffective = normalizeSingerName(effectiveSinger)
                    val normItem = normalizeSingerName(itemSinger)
                    val isOwner = effectiveSinger.isNotBlank() && itemSinger.isNotBlank() && (
                        (normEffective.isNotBlank() && normEffective == normItem) ||
                        itemSinger.contains(effectiveSinger, ignoreCase = true) ||
                        effectiveSinger.contains(itemSinger, ignoreCase = true)
                    )
                    if (!isOwner) {
                        val jsonString = """{"success":false,"error":"You can only remove your own reserved songs"}"""
                        writeResponse(output, "403 Forbidden", "application/json", jsonString.toByteArray(StandardCharsets.UTF_8))
                        return
                    }
                }
                "remove_queue:$index"
            }
            action == "vol_set" && volumeVal != null -> "vol_set:$volumeVal"
            action == "mic_volume" && volumeVal != null -> "mic_volume:$volumeVal"
            action == "echo_level" && volumeVal != null -> "echo_level:$volumeVal"
            action == "vocal_preset" && presetVal.isNotBlank() -> "vocal_preset:$presetVal"
            action == "bgv_dimmer" && dimmerVal != null -> "bgv_dimmer:$dimmerVal"
            else -> action
        }

        if (action.startsWith("remove_singer:")) {
            val singerToRemove = action.removePrefix("remove_singer:").trim()
            val normToRemove = singerToRemove.replace(Regex("^[^a-zA-Z0-9]+"), "").replace(Regex("[^a-zA-Z0-9]+$"), "").trim().lowercase()
            synchronized(checkedInSingers) {
                val toRemove = checkedInSingers.filter { s ->
                    val sNorm = s.trim().replace(Regex("^[^a-zA-Z0-9]+"), "").replace(Regex("[^a-zA-Z0-9]+$"), "").trim().lowercase()
                    (normToRemove.isNotBlank() && sNorm == normToRemove) || 
                    s.equals(singerToRemove, ignoreCase = true) || 
                    s.lowercase().contains(singerToRemove.lowercase())
                }
                checkedInSingers.removeAll(toRemove.toSet())
            }
            persistCheckedInSingers()
            synchronized(guestDeviceSessions) {
                if (clientIp.isNotBlank()) {
                    guestDeviceSessions[clientIp]?.currentSingerTag = ""
                }
                guestDeviceSessions.values.forEach { sess ->
                    val sNorm = normalizeSingerName(sess.currentSingerTag)
                    if (normToRemove.isNotBlank() && sNorm == normToRemove) {
                        sess.currentSingerTag = ""
                    }
                }
            }
        }

        if (fullAction.isNotEmpty()) {
            onControlAction(fullAction)
        }
        val jsonString = """{"success":true}"""
        val bytes = jsonString.toByteArray(StandardCharsets.UTF_8)
        writeResponse(output, "200 OK", "application/json", bytes)
    }

    private fun handleReaction(output: OutputStream, body: String) {
        val json = parseJsonObject(body)
        val emoji = json.optCleanString("emoji").trim().ifBlank { "🔥" }
        val label = json.optCleanString("label").trim().ifBlank { "Hype" }
        val sender = json.optCleanString("sender").trim().ifBlank { null }

        onReaction?.invoke(emoji, label, sender)

        val jsonString = """{"success":true,"message":"Reaction received"}"""
        val bytes = jsonString.toByteArray(StandardCharsets.UTF_8)
        writeResponse(output, "200 OK", "application/json", bytes)
    }

    private fun handleSoundboard(output: OutputStream, requestBody: String) {
        val json = parseJsonObject(requestBody)
        val soundId = if (json != null) {
            json.optCleanString("sound").trim()
        } else {
            Regex(""""?sound"?\s*:\s*"?([^",}\s]+)"?""").find(requestBody)?.groupValues?.get(1)?.trim() ?: ""
        }
        val sender = if (json != null) {
            json.optCleanString("sender").trim().ifBlank { null }
        } else {
            Regex(""""?sender"?\s*:\s*"([^"]*)"""").find(requestBody)?.groupValues?.get(1)?.trim()?.ifBlank { null }
        }

        val handled = onSoundboard?.invoke(soundId, sender) ?: false
        val jsonString = """{"success":$handled,"sound":"${escapeJson(soundId)}","message":"Sound played on TV"}"""
        val bytes = jsonString.toByteArray(StandardCharsets.UTF_8)
        writeResponse(output, "200 OK", "application/json", bytes)
    }

    private fun handleSoundboardList(output: OutputStream) {
        val sounds = getSoundboardList?.invoke() ?: listOf("airhorn", "buzzer", "laugh")
        val jsonArray = sounds.joinToString(prefix = "[", postfix = "]") { "\"${escapeJson(it)}\"" }
        val jsonString = """{"success":true,"sounds":$jsonArray}"""
        val bytes = jsonString.toByteArray(StandardCharsets.UTF_8)
        writeResponse(output, "200 OK", "application/json", bytes)
    }

    private fun handleRateSong(output: OutputStream, body: String) {
        val json = parseJsonObject(body)
        val rating = if (json != null && json.has("rating") && !json.isNull("rating")) {
            json.opt("rating")?.toString()?.toIntOrNull() ?: 0
        } else 0
        val guest = json.optCleanString("guestName").trim().ifBlank { null }

        val accepted = onRateSong?.invoke(rating, guest) ?: false

        val jsonString = """{"success":$accepted,"rating":$rating,"message":"${if (accepted) "Rating received" else "Invalid rating"}"}"""
        val bytes = jsonString.toByteArray(StandardCharsets.UTF_8)
        writeResponse(output, if (accepted) "200 OK" else "400 Bad Request", "application/json", bytes)
    }

    private fun handleGreeting(output: OutputStream, requestBody: String) {
        val json = parseJsonObject(requestBody)
        val message = json.optCleanString("message").trim()
        val sender = json.optCleanString("senderName").trim().ifBlank { null }

        if (message.isBlank()) {
            val jsonString = """{"success":false,"error":"Greeting message cannot be empty"}"""
            val bytes = jsonString.toByteArray(StandardCharsets.UTF_8)
            writeResponse(output, "400 Bad Request", "application/json", bytes)
            return
        }

        val accepted = onSendGreeting?.invoke(message, sender) ?: true
        val jsonString = """{"success":$accepted,"message":"Greeting displayed on TV"}"""
        val bytes = jsonString.toByteArray(StandardCharsets.UTF_8)
        writeResponse(output, "200 OK", "application/json", bytes)
    }

    private fun handleCheckIn(output: OutputStream, requestBody: String, clientIp: String = "127.0.0.1") {
        val json = parseJsonObject(requestBody)
        val singerName = json.optCleanString("singerName").trim()
        val avatar = json.optCleanString("avatar").trim().ifBlank { "🎤" }
        val oldName = json.optCleanString("oldName").trim()

        if (singerName.isBlank()) {
            val jsonString = """{"success":false,"error":"Singer name cannot be empty"}"""
            val bytes = jsonString.toByteArray(StandardCharsets.UTF_8)
            writeResponse(output, "400 Bad Request", "application/json", bytes)
            return
        }

        val norm = singerName.trim().replace(Regex("^[^a-zA-Z0-9]+"), "").replace(Regex("[^a-zA-Z0-9]+$"), "").trim().lowercase()
        val oldNorm = oldName.trim().replace(Regex("^[^a-zA-Z0-9]+"), "").replace(Regex("[^a-zA-Z0-9]+$"), "").trim().lowercase()

        val now = System.currentTimeMillis()
        val isRegisteredOnAnotherActiveDevice = synchronized(guestDeviceSessions) {
            val otherSession = guestDeviceSessions.entries.firstOrNull { (ip, session) ->
                ip != clientIp && normalizeSingerName(session.currentSingerTag) == norm && (now - session.lastActiveMs) <= 45000L
            }
            otherSession != null
        }
        val isTakenByOther = synchronized(checkedInSingers) {
            checkedInSingers.any { s ->
                val sNorm = normalizeSingerName(s)
                sNorm == norm && (oldNorm.isBlank() || sNorm != oldNorm)
            }
        }

        if (isRegisteredOnAnotherActiveDevice || isTakenByOther) {
            val jsonString = """{"success":false,"error":"That name is already registered! Please choose a different name."}"""
            val bytes = jsonString.toByteArray(StandardCharsets.UTF_8)
            writeResponse(output, "409 Conflict", "application/json", bytes)
            return
        }

        val fullSingerTag = if (singerName.startsWith(avatar) || avatar.isBlank()) singerName else "$avatar $singerName"

        synchronized(checkedInSingers) {
            if (oldNorm.isNotBlank()) {
                val toRemove = checkedInSingers.filter { s ->
                    val sNorm = s.trim().replace(Regex("^[^a-zA-Z0-9]+"), "").replace(Regex("[^a-zA-Z0-9]+$"), "").trim().lowercase()
                    sNorm == oldNorm
                }
                checkedInSingers.removeAll(toRemove.toSet())
            }
            if (norm.isNotBlank()) {
                val toRemoveSame = checkedInSingers.filter { s ->
                    val sNorm = s.trim().replace(Regex("^[^a-zA-Z0-9]+"), "").replace(Regex("[^a-zA-Z0-9]+$"), "").trim().lowercase()
                    sNorm == norm
                }
                checkedInSingers.removeAll(toRemoveSame.toSet())
            }
            checkedInSingers.add(fullSingerTag)
        }
        persistCheckedInSingers()
        recordGuestSession(clientIp, fullSingerTag)

        val accepted = onCheckInWithOld?.invoke(singerName, avatar, oldName.ifBlank { null })
            ?: onCheckIn?.invoke(singerName, avatar)
            ?: true
        val jsonString = """{"success":$accepted,"message":"Welcome ${escapeJson(fullSingerTag)}! Check-in displayed on TV."}"""
        val bytes = jsonString.toByteArray(StandardCharsets.UTF_8)
        writeResponse(output, "200 OK", "application/json", bytes)
    }

    private fun serveNotFound(output: OutputStream) {
        val bytes = "404 Not Found".toByteArray(StandardCharsets.UTF_8)
        writeResponse(output, "404 Not Found", "text/plain", bytes)
    }

    private fun writeResponse(output: OutputStream, status: String, contentType: String, body: ByteArray) {
        try {
            val writer = OutputStreamWriter(output, StandardCharsets.UTF_8)
            writer.write("HTTP/1.1 $status\r\n")
            writer.write("Content-Type: $contentType\r\n")
            writer.write("Content-Length: ${body.size}\r\n")
            writer.write("Connection: close\r\n")
            writer.write("Access-Control-Allow-Origin: *\r\n")
            writer.write("Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n")
            writer.write("Access-Control-Allow-Headers: Content-Type, Authorization\r\n")
            writer.write("Cache-Control: no-cache, no-store, must-revalidate\r\n")
            writer.write("Pragma: no-cache\r\n")
            writer.write("Expires: 0\r\n")
            writer.write("\r\n")
            writer.flush()
            output.write(body)
            output.flush()
        } catch (e: Exception) {
            Log.w(TAG, "Socket writeResponse error: ${e.message}")
        }
    }
}

/**
 * Mobile-responsive HTML5 / CSS3 / JavaScript Web Remote Page.
 * Styled with BosSing Karaoke Theme: Deep Black (#080B12), Panel (#10141E), Button (#171D2B),
 * Electric Blue (#00BFFF), Neon Green (#00F5A0), Soft White (#E8EDF5), and Poppins typography.
 */
private val HTML_PAGE: String by lazy {
    HTML_PART1_A + HTML_PART1_B + HTML_PART2_A + HTML_PART2_B + HTML_PART2_C + HTML_PART3_A + HTML_PART3_B + HTML_PART3_C
}

private const val HTML_PART1_A = """<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width, initial-scale=1.0, viewport-fit=cover">
  <meta name="mobile-web-app-capable" content="yes">
  <meta name="apple-mobile-web-app-capable" content="yes">
  <meta name="apple-mobile-web-app-status-bar-style" content="black-translucent">
  <title>BosSing Karaoke</title>
  <link rel="preconnect" href="https://fonts.googleapis.com">
  <link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>
  <link href="https://fonts.googleapis.com/css2?family=Poppins:wght@400;500;600;700&family=Radio+Canada:wght@700;800&display=swap" rel="stylesheet">
  <style>
    * { box-sizing: border-box; margin: 0; padding: 0; font-family: 'Poppins', -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; -webkit-tap-highlight-color: transparent; }
    html {
      -webkit-text-size-adjust: 100%;
      text-size-adjust: 100%;
      min-height: 100%;
    }
    body {
      -webkit-text-size-adjust: 100%;
      text-size-adjust: 100%;
      min-height: 100%;
      background-color: #080B12;
      color: #E8EDF5;
      padding: 12px 12px 100px 12px;
      max-width: 580px;
      margin: 0 auto;
      box-sizing: border-box;
    }
    input, select, textarea, button {
      font-size: 16px !important;
      touch-action: manipulation;
    }

    @media (max-width: 380px) {
      body { padding: 8px 5px; }
      .header h1 { font-size: 1.1rem; }
      .cap-label { font-size: 0.68rem; }
      .cap-btn { width: 24px; font-size: 1.1rem; }
      .btn-pad { font-size: 0.74rem; height: 42px; }
      .btn-num { font-size: 1.05rem; }
      .btn-transport { font-size: 0.78rem; height: 36px; }
      .dial-digits { font-size: 1.2rem; letter-spacing: 2px; }
      .greetings-deck, .reactions-deck { padding: 8px; }
      .btn-react { padding: 6px 4px; font-size: 0.70rem; }
    }
    .header { text-align: center; margin-bottom: 8px; }
    .header h1 { font-size: 1.25rem; color: #00BFFF; letter-spacing: 1.5px; font-weight: 700; text-transform: uppercase; }
    .status-container { display: inline-flex; align-items: center; justify-content: center; gap: 5px; margin: 0; background: rgba(16, 21, 36, 0.92); padding: 2px 8px; border-radius: 10px; border: 1px solid rgba(0, 245, 160, 0.28); cursor: pointer; user-select: none; transition: border-color 0.2s, background 0.2s; }
    .status-container:active { transform: scale(0.96); filter: brightness(1.2); }
    .status-dot { width: 7px; height: 7px; border-radius: 50%; display: inline-block; transition: background-color 0.3s, box-shadow 0.3s; flex-shrink: 0; }
    .status-dot.connected { background-color: #00F5A0; box-shadow: 0 0 6px #00F5A0; }
    .status-dot.reconnecting { background-color: #FFD700; box-shadow: 0 0 6px #FFD700; animation: pulse-sync 1.2s infinite ease-in-out; }
    .status-dot.disconnected { background-color: #FF1744; box-shadow: 0 0 6px #FF1744; }
    @keyframes pulse-sync { 0%, 100% { opacity: 1; transform: scale(1); } 50% { opacity: 0.35; transform: scale(0.85); } }
    .status-text { font-size: 0.68rem; font-weight: 700; letter-spacing: 0.3px; font-variant-numeric: tabular-nums; }
    .link-songbook { display: inline-flex; align-items: center; justify-content: center; gap: 4px; color: #00F5A0; font-size: 0.74rem; text-decoration: none; font-weight: 700; border: 1px solid #00F5A0; border-radius: 10px; padding: 4px 10px; transition: 0.2s; background: rgba(0, 245, 160, 0.08); white-space: nowrap; }
    .link-songbook:active { transform: scale(0.96); filter: brightness(1.2); }

    /* SINGER PROFILE BADGE */
    .singer-badge { display: inline-flex; align-items: center; gap: 6px; background: linear-gradient(135deg, rgba(255,215,0,0.12), rgba(255,107,107,0.12)); border: 1.5px solid #FFD700; border-radius: 16px; padding: 4px 12px; margin-top: 6px; cursor: pointer; transition: 0.2s; box-shadow: 0 0 10px rgba(255,215,0,0.15); }
    .singer-badge:active { transform: scale(0.96); filter: brightness(1.2); }
    .singer-badge-avatar { font-size: 1.1rem; }
    .singer-badge-name { font-size: 0.8rem; font-weight: 700; color: #FFD700; max-width: 140px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .singer-badge-edit { font-size: 0.7rem; color: #8F9CAE; }

    .now-playing { background: #0E1424; border: 1.5px solid #00BFFF; border-radius: 12px; padding: 10px; margin-bottom: 10px; text-align: center; box-shadow: 0 0 12px rgba(0,191,255,0.15); }
    .now-playing .title { font-size: 1.05rem; font-weight: 600; color: #E8EDF5; margin-bottom: 2px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .now-playing .meta { font-size: 0.82rem; color: #8F9CAE; font-weight: 500; }

    /* KEYPAD DECK */
    .keypad-deck { background: #0E1320; border: 1.5px solid #23304A; border-radius: 16px; padding: 10px; box-shadow: 0 6px 20px rgba(0,0,0,0.5); display: flex; flex-direction: column; gap: 8px; }

    /* TUNING ROW */
    .tuning-row { display: grid; grid-template-columns: 1.15fr 1.15fr 1.1fr; gap: 6px; }
    .capsule { background: #131A2C; border: 1px solid #283750; border-radius: 10px; display: flex; align-items: center; justify-content: space-between; padding: 2px 4px; height: 38px; }
    .cap-btn { background: transparent; border: none; color: #00BFFF; font-size: 1.25rem; font-weight: 700; cursor: pointer; width: 32px; height: 100%; display: flex; align-items: center; justify-content: center; }
    .cap-btn:active { transform: scale(0.85); color: #FFF; }
    .cap-label { font-size: 0.76rem; font-weight: 600; color: #E8EDF5; text-align: center; white-space: nowrap; }
    .btn-mel { background: #131A2C; border: 1px solid #283750; border-radius: 10px; color: #E8EDF5; font-size: 0.78rem; font-weight: 600; cursor: pointer; height: 38px; display: flex; align-items: center; justify-content: center; transition: 0.2s; }
    .btn-mel.mel-off { border-color: #283750; color: #8F9BB3; background: #131A2C; }
    .btn-mel.mel-soft { border-color: #29B6F6; color: #29B6F6; background: #082333; box-shadow: 0 0 10px rgba(41,182,246,0.3); }
    .btn-mel.mel-full { border-color: #00E676; color: #00E676; background: #083318; box-shadow: 0 0 10px rgba(0,230,118,0.3); }
    .btn-mel.mel-auto { border-color: #FFB300; color: #FFB300; background: #332608; box-shadow: 0 0 10px rgba(255,179,0,0.3); }

    /* TRANSPORT ROW */
    .transport-bar { display: grid; grid-template-columns: repeat(5, 1fr); gap: 6px; }
    .btn-transport { background: #131A2C; border: 1px solid #00BFFF; border-radius: 10px; color: #00BFFF; font-size: 0.85rem; font-weight: 600; height: 38px; display: flex; align-items: center; justify-content: center; cursor: pointer; transition: 0.1s; }
    .btn-transport:active { background: #00BFFF; color: #080B12; transform: scale(0.95); }
    .btn-transport.btn-playpause { font-size: 0.68rem; gap: 3px; font-weight: 700; white-space: nowrap; padding: 0 4px; }

    /* DIAL DISPLAY */
    .dial-display { background: #070B14; border: 1px solid #1C273C; border-radius: 10px; padding: 6px 10px; text-align: center; }
    .dial-digits { font-family: 'Courier New', monospace, sans-serif; font-size: 1.4rem; font-weight: 700; color: #00F5A0; letter-spacing: 4px; text-shadow: 0 0 10px rgba(0,245,160,0.5); }
    .dial-digits.dim { color: #2A473E; text-shadow: none; }
    .dial-preview { font-size: 0.75rem; color: #8F9CAE; margin-top: 2px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }

    /* 4x4 KEYPAD GRID */
    .keypad-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 6px; }
    .btn-pad { height: 46px; border-radius: 10px; font-size: 0.8rem; font-weight: 600; border: 1px solid #283750; background: #161D2E; color: #E8EDF5; display: flex; align-items: center; justify-content: center; gap: 4px; cursor: pointer; transition: 0.08s; box-shadow: 0 2px 4px rgba(0,0,0,0.3); }
    .btn-pad:active { transform: translateY(2px) scale(0.96); filter: brightness(1.3); }
    .btn-num { font-size: 1.15rem; font-weight: 700; color: #FFF; background: #131A2C; border-color: #24324D; }
    .btn-ico { font-size: 0.85rem; }

    /* Action button colors */
    .btn-rec { background: #2A1014; border-color: #FF1744; color: #FF5252; font-weight: 700; transition: all 0.2s; }
    .btn-rec:active { background: #FF1744; color: #FFF; }
    .btn-rec.recording { background: #D50000 !important; border-color: #FFF !important; color: #FFF !important; box-shadow: 0 0 16px rgba(255, 23, 68, 0.7); animation: pulseRec 1s infinite alternate; }
    @keyframes pulseRec { 0% { opacity: 0.85; transform: scale(0.97); } 100% { opacity: 1; transform: scale(1.03); } }
    .btn-cheer { background: #C2185B; border-color: #E91E63; color: #FFF; }
    .btn-rsvlist { background: #6A1B9A; border-color: #8E24AA; color: #FFF; }
    .btn-bgv { background: #00695C; border-color: #00897B; color: #FFF; }
    .btn-res { background: #00796B; border-color: #00F5A0; color: #00F5A0; font-size: 0.72rem; }
    .btn-can { background: #455A64; border-color: #78909C; color: #FFF; font-size: 0.72rem; }
    .btn-priority { background: #0D47A1; border-color: #00BFFF; color: #00BFFF; font-size: 0.68rem; }

    /* SINGER PROFILE LOCK STATE */
    .requires-singer-profile { transition: opacity 0.3s ease, filter 0.3s ease; }
    .requires-singer-profile.locked {
      opacity: 0.38 !important;
      filter: grayscale(0.6) !important;
    }
    .requires-singer-profile.locked button,
    .requires-singer-profile.locked input,
    .requires-singer-profile.locked select {
      pointer-events: none !important;
    }

    /* MODAL PANELS (Search & Reserved Queue) */
    .modal-overlay { display: none; position: fixed; top: 0; left: 0; right: 0; bottom: 0; background: rgba(8, 11, 18, 0.88); backdrop-filter: blur(6px); z-index: 200; padding: 14px; align-items: center; justify-content: center; overflow-y: auto; -webkit-overflow-scrolling: touch; }
    .modal-overlay.open { display: flex; }
    .modal-card { background: #0E1320; border: 1.5px solid #23304A; border-radius: 16px; width: 100%; max-width: 520px; max-height: 90vh; display: flex; flex-direction: column; box-shadow: 0 12px 32px rgba(0,0,0,0.8); overflow-y: auto; }
    .modal-header { display: flex; justify-content: space-between; align-items: center; padding: 12px 14px; background: #131A2C; border-bottom: 1px solid #283750; flex-shrink: 0; }
    .modal-header h2 { font-size: 1rem; font-weight: 700; color: #00BFFF; display: flex; align-items: center; gap: 6px; }
    .btn-close { background: transparent; border: none; color: #8F9CAE; font-size: 1.4rem; font-weight: 700; cursor: pointer; padding: 2px 8px; border-radius: 6px; }
    .btn-close:active { color: #FF1744; }
    .modal-body { padding: 12px 14px; overflow-y: auto; flex: 1; display: flex; flex-direction: column; gap: 8px; }

    /* Search inside modal */
    .search-input { width: 100%; background: #080B12; border: 1px solid #00BFFF; border-radius: 8px; padding: 10px 12px; color: #E8EDF5; font-size: 16px !important; font-family: 'Poppins', sans-serif; font-weight: 500; outline: none; margin-bottom: 6px; }
    .search-input::placeholder { color: #8F9CAE; }
    .song-list { display: flex; flex-direction: column; gap: 8px; }
    .song-card { background: #161D2E; border: 1px solid #283750; border-radius: 8px; padding: 8px 10px; display: flex; justify-content: space-between; align-items: center; }
    .song-info { flex: 1; min-width: 0; padding-right: 8px; }
    .song-title { font-weight: 600; font-size: 0.9rem; color: #E8EDF5; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .song-artist { font-size: 0.75rem; color: #8F9CAE; font-weight: 500; }
    .song-actions { display: flex; gap: 5px; }
    .btn-action-sm { background: #00F5A0; border: 1px solid #00F5A0; color: #080B12; font-weight: 700; border-radius: 6px; min-height: 32px; padding: 4px 9px; cursor: pointer; font-size: 0.72rem; }
    .btn-first-sm { background: #00BFFF; border: 1px solid #00BFFF; color: #080B12; font-weight: 700; border-radius: 6px; min-height: 32px; padding: 4px 9px; cursor: pointer; font-size: 0.72rem; }
    .btn-play-sm { background: #FF9100; border: 1px solid #FF9100; color: #080B12; font-weight: 700; border-radius: 6px; min-height: 32px; padding: 4px 9px; cursor: pointer; font-size: 0.72rem; }
    .btn-game-tab { padding: 5px 10px; border-radius: 12px; background: rgba(255, 255, 255, 0.08); border: 1px solid rgba(255, 255, 255, 0.18); color: #8F9CAE; font-size: 0.72rem; font-weight: 700; cursor: pointer; white-space: nowrap; transition: all 0.2s ease; }
    .btn-game-tab.selected { background: rgba(255, 145, 0, 0.25); border-color: #FF9100; color: #FFD700; box-shadow: 0 0 10px rgba(255, 145, 0, 0.3); }

    /* Queue inside modal */
    .queue-top-actions { display: flex; gap: 8px; margin-bottom: 8px; }
    .btn-q-action { flex: 1; background: #161D2E; border: 1px solid #283750; color: #E8EDF5; border-radius: 8px; padding: 8px 10px; font-weight: 600; font-size: 0.78rem; cursor: pointer; display: flex; align-items: center; justify-content: center; gap: 4px; }
    .btn-q-action:active { filter: brightness(1.3); }
    .btn-q-action.clear { border-color: #D32F2F; color: #FF5252; }
    .btn-q-action.play-next { border-color: #00BFFF; color: #00BFFF; }
    .queue-item { background: #161D2E; border: 1px solid #283750; border-radius: 8px; padding: 9px 11px; display: flex; justify-content: space-between; align-items: flex-start; margin-bottom: 7px; }
    .queue-item-info { flex: 1; min-width: 0; padding-right: 8px; }
    .queue-item-title { font-size: 0.90rem; font-weight: 700; color: #E8EDF5; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .queue-item-meta { font-size: 0.75rem; color: #8F9CAE; margin-top: 2px; }
    .queue-singer-tag { display: inline-flex; align-items: center; gap: 5px; margin-top: 5px; padding: 3px 8px; border-radius: 6px; font-size: 0.76rem; font-weight: 600; line-height: 1.25; }
    .queue-singer-tag.is-me { background: rgba(0, 245, 160, 0.15); border: 1px solid rgba(0, 245, 160, 0.50); color: #00F5A0; }
    .queue-singer-tag.is-other { background: rgba(255, 215, 0, 0.12); border: 1px solid rgba(255, 215, 0, 0.40); color: #FFD700; }
    .queue-singer-tag.is-guest { background: rgba(255, 255, 255, 0.06); border: 1px solid rgba(255, 255, 255, 0.14); color: #8F9CAE; }
    .btn-del-item { background: #2B181E; border: 1px solid #D32F2F; color: #FF5252; border-radius: 6px; padding: 6px 10px; font-size: 0.82rem; cursor: pointer; }
    .btn-del-item:active { background: #D32F2F; color: #FFF; }

    /* SINGER PROFILE MODAL STYLES */
    .avatar-grid { display: grid; grid-template-columns: repeat(5, 1fr); gap: 8px; margin: 10px 0; }
    .btn-avatar { background: #131A2C; border: 1.5px solid #283750; border-radius: 12px; font-size: 1.5rem; height: 46px; display: flex; align-items: center; justify-content: center; cursor: pointer; transition: 0.15s; }
    .btn-avatar.selected { border-color: #FFD700; background: rgba(255,215,0,0.2); box-shadow: 0 0 12px rgba(255,215,0,0.4); transform: scale(1.08); }
    .btn-save-profile { width: 100%; background: linear-gradient(135deg, #FFD700, #FF9100); color: #080B12; font-weight: 700; font-size: 0.95rem; border: none; border-radius: 10px; padding: 12px; cursor: pointer; margin-top: 10px; box-shadow: 0 4px 15px rgba(255,215,0,0.3); }
    .btn-save-profile:active { transform: scale(0.98); }

    /* ROLE BADGE & ADMIN STYLES */
    .role-badge { display: flex; align-items: center; gap: 5px; padding: 4px 10px; border-radius: 12px; font-size: 0.76rem; font-weight: 700; cursor: pointer; transition: 0.15s; }
    .role-badge.guest { background: #161D2E; border: 1px solid #283750; color: #8F9CAE; }
    .role-badge.guest:active { border-color: #FFD700; color: #FFD700; }
    .role-badge.admin { background: rgba(255, 215, 0, 0.15); border: 1.5px solid #FFD700; color: #FFD700; box-shadow: 0 0 10px rgba(255,215,0,0.3); animation: pulseAdmin 2s infinite; }
    @keyframes pulseAdmin { 0%, 100% { box-shadow: 0 0 8px rgba(255,215,0,0.25); } 50% { box-shadow: 0 0 16px rgba(255,215,0,0.5); } }

    /* MASTER VOLUME BAR (Admin Only) */
    .admin-volume-bar { background: #101524; border: 1.5px solid #FFD700; border-radius: 12px; padding: 8px 12px; margin-bottom: 8px; box-shadow: 0 4px 14px rgba(255,215,0,0.15); }
    .vol-header { display: flex; justify-content: space-between; align-items: center; font-size: 0.78rem; font-weight: 700; color: #FFD700; margin-bottom: 6px; }
    .vol-controls { display: flex; align-items: center; gap: 8px; }
    .btn-vol-tool { background: #1A2238; border: 1px solid #334368; color: #E8EDF5; border-radius: 8px; width: 34px; height: 34px; display: flex; align-items: center; justify-content: center; cursor: pointer; font-size: 0.9rem; font-weight: 700; }
    .btn-vol-tool:active { background: #FFD700; color: #080B12; }
    .vol-slider { flex: 1; accent-color: #FFD700; cursor: pointer; height: 6px; }

    /* TRUE FULL-SCREEN BROADCAST VIDEOKE STAGE (WYSIWYG LOOK-A-LIKE) */
    .teleprompter-fullscreen {
      display: none;
      position: fixed;
      top: 0;
      left: 0;
      right: 0;
      bottom: 0;
      width: 100vw;
      height: 100vh;
      height: 100dvh;
      background: radial-gradient(circle at center, #0F1A2C 0%, #060911 100%);
      z-index: 99999;
      flex-direction: column;
      box-sizing: border-box;
      margin: 0;
      padding: 0;
      overflow: hidden;
      -webkit-user-select: none;
      user-select: none;
    }
    .teleprompter-fullscreen.open {
      display: flex !important;
    }

    /* Broadcast Videoke Typography (Radio Canada / Bold Sans-Serif) */
    .videoke-lyric-box {
      position: relative;
      display: inline-block;
      max-width: 98%;
      margin: 0 auto;
      font-family: 'Radio Canada', 'Montserrat', -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, "Arial Black", sans-serif;
      font-weight: 800;
      letter-spacing: 0.5px;
      text-align: center;
      line-height: 1.25;
      cursor: pointer;
      user-select: none;
      -webkit-user-select: none;
      transition: transform 0.20s ease-out, opacity 0.20s ease-out;
    }
    .videoke-base-layer {
      display: block;
      color: #FFFFFF !important;
      paint-order: stroke fill;
      -webkit-text-stroke: 1.8px #000000;
      text-stroke: 1.8px #000000;
      text-shadow: 0 2px 5px rgba(0, 0, 0, 0.95), 0 0 2px #000000;
      white-space: pre-wrap;
    }
    .videoke-sweep-layer {
      position: absolute;
      top: 0;
      left: 0;
      right: 0;
      bottom: 0;
      display: block;
      color: #00F5FF;
      paint-order: stroke fill;
      -webkit-text-stroke: 1.8px #000000;
      text-stroke: 1.8px #000000;
      filter: drop-shadow(0 0 10px rgba(0, 245, 255, 0.85));
      text-shadow: 0 2px 5px rgba(0, 0, 0, 0.95);
      white-space: pre-wrap;
      pointer-events: none;
      clip-path: inset(0 100% 0 0);
      will-change: clip-path;
    }

    /* Landscape 2-Line Alternating Ping-Pong Stage (Tight TV Videoke Spacing) */
    .teleprompter-two-line-stage {
      display: flex;
      flex-direction: column;
      justify-content: center;
      align-items: center;
      flex: 1;
      width: 100%;
      height: 100%;
      padding: 10px 16px;
      box-sizing: border-box;
      gap: 10px;
      margin: auto 0;
    }
    .videoke-slot {
      width: 100%;
      display: flex;
      align-items: center;
      justify-content: center;
      min-height: 0;
      padding: 2px 0;
    }
    .videoke-slot .videoke-lyric-box {
      font-size: clamp(1.35rem, 4.4vw, 2.3rem);
      line-height: 1.25;
    }
    .videoke-slot.active .videoke-lyric-box {
      transform: scale(1.04);
    }
    .videoke-slot.inactive .videoke-lyric-box {
      transform: scale(0.94);
      opacity: 0.92;
    }

    /* Portrait Multi-Line Rolling Stage */
    .teleprompter-rolling-stage {
      display: flex;
      flex-direction: column;
      flex: 1;
      width: 100%;
      overflow-y: auto;
      scroll-behavior: smooth;
      -webkit-overflow-scrolling: touch;
      padding: 16px 14px;
      box-sizing: border-box;
    }
    .rolling-content {
      display: flex;
      flex-direction: column;
      gap: 14px;
      padding: 50px 0;
      margin: auto 0;
      text-align: center;
    }
    .rolling-content .videoke-lyric-box {
      font-size: clamp(1.15rem, 4.2vw, 1.75rem);
      line-height: 1.30;
    }
    .rolling-content .videoke-lyric-box.past {
      opacity: 0.45;
      transform: scale(0.90);
    }
    .rolling-content .videoke-lyric-box.current {
      opacity: 1.0;
      transform: scale(1.06);
    }
    .rolling-content .videoke-lyric-box.upcoming {
      opacity: 0.92;
      transform: scale(0.96);
    }
    .rolling-content .videoke-lyric-box.future {
      opacity: 0.55;
      transform: scale(0.88);
    }

    /* Duet & Battle Colors */
    .duet-red .videoke-sweep-layer {
      color: #FF1744 !important;
      filter: drop-shadow(0 0 12px rgba(255, 23, 68, 0.85)) !important;
    }
    .duet-blue .videoke-sweep-layer {
      color: #00F5FF !important;
      filter: drop-shadow(0 0 12px rgba(0, 245, 255, 0.85)) !important;
    }
    .duet-gold .videoke-sweep-layer {
      color: #FFD700 !important;
      filter: drop-shadow(0 0 12px rgba(255, 215, 0, 0.85)) !important;
    }

    /* Backwards compatibility helper for tests */
    .teleprompter-line {
      display: inline-block;
      font-family: 'Radio Canada', 'Montserrat', sans-serif;
      font-weight: 800;
    }

    /* Landscape Mode Header & Footer Compact Optimization */
    @media (orientation: landscape), (min-aspect-ratio: 4/3) {
      .teleprompter-header-bar {
        padding: 5px 14px !important;
      }
      .teleprompter-header-title {
        font-size: 0.90rem !important;
      }
      .teleprompter-footer-bar {
        padding: 5px 14px !important;
      }
      .teleprompter-footer-bar button {
        padding: 5px 12px !important;
        font-size: 0.78rem !important;
      }
      .teleprompter-two-line-stage {
        gap: 8px !important;
        padding: 6px 12px !important;
      }
      .videoke-slot .videoke-lyric-box {
        font-size: clamp(1.25rem, 4.0vw, 2.1rem) !important;
        line-height: 1.22 !important;
      }
    }

    .toast { position: fixed; bottom: 20px; left: 50%; transform: translateX(-50%); background: #00BFFF; color: #080B12; padding: 8px 16px; border-radius: 20px; font-weight: 600; font-size: 0.85rem; opacity: 0; transition: 0.3s; pointer-events: none; z-index: 300; box-shadow: 0 4px 12px rgba(0,0,0,0.5); }
    .toast.show { opacity: 1; }

    /* HALL OF FAME PODIUM & LEADERBOARD STYLES */
    .podium-container { display: flex; gap: 8px; align-items: flex-end; justify-content: center; margin: 4px 0 12px 0; width: 100%; box-sizing: border-box; }
    .podium-card { flex: 1; min-width: 0; display: flex; flex-direction: column; align-items: center; text-align: center; border-radius: 14px; padding: 10px 5px; box-sizing: border-box; transition: transform 0.2s; }
    .podium-card.first { flex: 1.15; background: linear-gradient(180deg, rgba(255, 215, 0, 0.32) 0%, #141724 100%); border: 1.8px solid #FFD700; box-shadow: 0 0 18px rgba(255, 215, 0, 0.35); padding: 14px 6px; }
    .podium-card.second { background: linear-gradient(180deg, rgba(192, 192, 192, 0.22) 0%, #141724 100%); border: 1.2px solid #C0C0C0; box-shadow: 0 0 10px rgba(192, 192, 192, 0.2); }
    .podium-card.third { background: linear-gradient(180deg, rgba(205, 127, 50, 0.22) 0%, #141724 100%); border: 1.2px solid #CD7F32; box-shadow: 0 0 10px rgba(205, 127, 50, 0.2); }
    .podium-icon { font-size: 1.6rem; line-height: 1; margin-bottom: 4px; }
    .podium-card.first .podium-icon { font-size: 1.9rem; }
    .podium-rank { font-size: 0.65rem; font-weight: 800; letter-spacing: 0.6px; text-transform: uppercase; margin-bottom: 4px; }
    .podium-card.first .podium-rank { color: #FFD700; }
    .podium-card.second .podium-rank { color: #C0C0C0; }
    .podium-card.third .podium-rank { color: #CD7F32; }
    .podium-name { font-size: 0.82rem; font-weight: 700; color: #FFF; width: 100%; max-width: 100%; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; margin-bottom: 6px; padding: 0 2px; }
    .podium-badge { display: inline-block; padding: 2px 8px; border-radius: 10px; font-size: 0.76rem; font-weight: 800; margin-bottom: 4px; }
    .podium-card.first .podium-badge { background: rgba(255, 215, 0, 0.25); border: 1px solid #FFD700; color: #FFF; }
    .podium-card.second .podium-badge { background: rgba(192, 192, 192, 0.20); border: 1px solid #C0C0C0; color: #C0C0C0; }
    .podium-card.third .podium-badge { background: rgba(205, 127, 50, 0.20); border: 1px solid #CD7F32; color: #CD7F32; }
    .podium-song { font-size: 0.68rem; color: #8F9CAE; width: 100%; max-width: 100%; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; padding: 0 2px; }

    @media (orientation: landscape) and (max-height: 520px) {
      body { padding: 4px 10px; }
      .header { margin-bottom: 4px; }
      .header h1 { font-size: 1rem; }
      .now-playing { padding: 6px; margin-bottom: 6px; }
      .keypad-deck { padding: 6px; gap: 5px; }
      .capsule, .btn-mel, .btn-transport { height: 32px; }
      .dial-digits { font-size: 1.15rem; }
      .btn-pad { height: 36px; font-size: 0.74rem; }
      .btn-num { font-size: 1rem; }
      .btn-react { height: 42px; }
      .react-emoji { font-size: 1.15rem; }
    }

    /* LIVE PARTY REACTIONS DOCK */
    .reactions-deck {
      background: #0E1320;
      border: 1.5px solid #23304A;
      border-radius: 16px;
      padding: 10px 12px;
      margin-top: 10px;
      box-shadow: 0 6px 20px rgba(0,0,0,0.5);
    }
    .reactions-header {
      display: flex;
      justify-content: space-between;
      align-items: center;
      margin-bottom: 8px;
    }
    .reactions-title {
      font-size: 0.8rem;
      font-weight: 700;
      color: #FFD700;
      letter-spacing: 0.5px;
    }
    .reactions-tip {
      font-size: 0.68rem;
      color: #00F5A0;
      font-weight: 600;
    }
    .reactions-grid {
      display: grid;
      grid-template-columns: repeat(4, 1fr);
      gap: 6px;
    }
    .btn-react {
      background: #131A2C;
      border: 1.5px solid #283750;
      border-radius: 12px;
      height: 52px;
      display: flex;
      flex-direction: column;
      align-items: center;
      justify-content: center;
      cursor: pointer;
      transition: transform 0.1s, border-color 0.15s, background-color 0.15s;
      padding: 2px;
    }
    .btn-react:active {
      transform: scale(0.88);
      border-color: #FFD700;
      background: rgba(255, 215, 0, 0.2);
    }
    .react-emoji {
      font-size: 1.35rem;
      line-height: 1.2;
    }
    .react-label {
      font-size: 0.62rem;
      font-weight: 600;
      color: #8F9CAE;
      margin-top: 2px;
      text-transform: uppercase;
      letter-spacing: 0.3px;
    }

    /* OPTION B: 🎛️ DJ SOUNDBOARD DECK */
    .soundboard-deck {
      background: linear-gradient(135deg, #0A121E, #140E20);
      border: 1.5px solid #00F5A0;
      border-radius: 16px;
      padding: 10px 12px;
      margin-top: 10px;
      box-shadow: 0 6px 20px rgba(0, 245, 160, 0.15);
    }
    .soundboard-header {
      display: flex;
      justify-content: space-between;
      align-items: center;
      margin-bottom: 8px;
    }
    .soundboard-title {
      font-size: 0.8rem;
      font-weight: 700;
      color: #00F5A0;
      letter-spacing: 0.5px;
    }
    .soundboard-tip {
      font-size: 0.68rem;
      color: #FFD700;
      font-weight: 600;
    }
    .soundboard-grid {
      display: grid;
      grid-template-columns: repeat(4, 1fr);
      gap: 6px;
    }
    .btn-sfx {
      background: #111A28;
      border: 1.5px solid #1E2D44;
      border-radius: 12px;
      height: 52px;
      display: flex;
      flex-direction: column;
      align-items: center;
      justify-content: center;
      cursor: pointer;
      transition: transform 0.1s, border-color 0.15s, background-color 0.15s;
      padding: 2px;
    }
    .btn-sfx:active {
      transform: scale(0.90);
      border-color: #00F5A0;
      background: rgba(0, 245, 160, 0.2);
    }
    .btn-sfx.btn-voice {
      border-color: #7C4DFF;
      background: #151028;
    }
    .btn-sfx.btn-voice:active {
      border-color: #B388FF;
      background: rgba(124, 77, 255, 0.25);
    }
    .sfx-emoji {
      font-size: 1.35rem;
      line-height: 1.2;
    }
    .sfx-label {
      font-size: 0.60rem;
      color: #A0B0C4;
      font-weight: 600;
      margin-top: 2px;
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
      max-width: 100%;
    }
    .btn-sfx.btn-voice .sfx-label {
      color: #D1C4E9;
    }
    .phone-flying-emoji {
      position: fixed;
      font-size: 2.2rem;
      pointer-events: none;
      z-index: 9999;
      animation: floatUpPhone 1.2s ease-out forwards;
    }
    @keyframes floatUpPhone {
      0% { opacity: 1; transform: translate(0, 0) scale(0.8); }
      30% { transform: translate(-10px, -40px) scale(1.3); }
      70% { opacity: 0.8; transform: translate(15px, -110px) scale(1.1); }
      100% { opacity: 0; transform: translate(-5px, -180px) scale(0.7); }
    }

    /* CELEBRITY GUEST JUDGES RATING DOCK (Phase 25) */
    .judge-deck {
      background: linear-gradient(135deg, #1C1504, #0E1320);
      border: 1.5px solid #FFD700;
      border-radius: 16px;
      padding: 10px 12px;
      margin-top: 10px;
      box-shadow: 0 0 18px rgba(255, 215, 0, 0.22);
      animation: fadeInJudge 0.35s ease-out;
    }
    @keyframes fadeInJudge {
      from { opacity: 0; transform: translateY(6px); }
      to { opacity: 1; transform: translateY(0); }
    }
    .judge-header {
      display: flex;
      justify-content: space-between;
      align-items: center;
      margin-bottom: 8px;
    }
    .judge-title {
      font-size: 0.8rem;
      font-weight: 800;
      color: #FFD700;
      letter-spacing: 0.6px;
      text-transform: uppercase;
      display: flex;
      align-items: center;
      gap: 5px;
    }
    .judge-singer {
      font-size: 0.72rem;
      color: #00BFFF;
      font-weight: 700;
      max-width: 140px;
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
    }
    .judge-stars {
      display: flex;
      justify-content: space-between;
      gap: 6px;
      margin-bottom: 6px;
    }
    .btn-star {
      flex: 1;
      height: 48px;
      background: #141A29;
      border: 1.5px solid #334155;
      border-radius: 12px;
      color: #FFD700;
      font-size: 1.25rem;
      font-weight: 800;
      display: flex;
      flex-direction: column;
      align-items: center;
      justify-content: center;
      cursor: pointer;
      transition: all 0.2s cubic-bezier(0.175, 0.885, 0.32, 1.275);
    }
    .btn-star .star-num {
      font-size: 0.65rem;
      color: #8F9CAE;
      margin-top: -2px;
    }
    .btn-star:active {
      transform: scale(1.18);
      background: #2E2005;
      border-color: #FFD700;
    }
    .btn-star.active-star {
      background: rgba(255, 215, 0, 0.28);
      border-color: #FFD700;
      box-shadow: 0 0 12px rgba(255, 215, 0, 0.55);
    }
    .btn-star.voted {
      cursor: default;
      opacity: 0.88;
    }
    .judge-feedback {
      font-size: 0.72rem;
      color: #00F5A0;
      text-align: center;
      font-weight: 600;
    }
    .judge-stats {
      font-size: 0.68rem;
      color: #8F9CAE;
      text-align: center;
      margin-top: 4px;
    }

    /* VOCAL & MIC FX DECK */
    .mic-deck-bar {
      background: #0E1320;
      border: 1.5px solid #23304A;
      border-radius: 14px;
      padding: 10px 12px;
      margin-bottom: 10px;
      box-shadow: 0 4px 16px rgba(0,0,0,0.4);
    }
    .mic-dot {
      width: 10px;
      height: 10px;
      border-radius: 50%;
      background: #FF5252;
      display: inline-block;
      box-shadow: 0 0 6px #FF5252;
      transition: all 0.2s;
    }
    .mic-dot.active {
      background: #00E676;
      box-shadow: 0 0 10px #00E676;
    }
    .mic-status-badge {
      font-size: 0.68rem;
      font-weight: 800;
      padding: 2px 6px;
      border-radius: 6px;
      background: rgba(255, 82, 82, 0.2);
      color: #FF5252;
      border: 1px solid rgba(255, 82, 82, 0.4);
      transition: all 0.2s;
    }
    .mic-status-badge.active {
      background: rgba(0, 230, 118, 0.2);
      color: #00E676;
      border-color: rgba(0, 230, 118, 0.4);
    }
    .btn-mic-toggle-quick {
      background: #1A2338;
      border: 1px solid #00E676;
      color: #00E676;
      border-radius: 8px;
      font-size: 0.75rem;
      font-weight: 700;
      padding: 4px 10px;
      cursor: pointer;
      transition: 0.15s;
    }
    .btn-mic-toggle-quick:active {
      transform: scale(0.95);
    }
    .btn-mic-toggle-quick.muted {
      border-color: #78909C;
      color: #78909C;
    }
    .mic-slider-card {
      background: #131A2C;
      border: 1px solid #24324D;
      border-radius: 10px;
      padding: 8px 10px;
    }
    .mic-slider {
      width: 100%;
      accent-color: #00E676;
      cursor: pointer;
    }
    .mic-slider.echo-vol {
      accent-color: #00E5FF;
    }
    .vocal-preset-chips {
      display: flex;
      flex-wrap: wrap;
      gap: 6px;
    }
    .btn-preset {
      background: #161D2E;
      border: 1px solid #283750;
      border-radius: 8px;
      color: #E8EDF5;
      font-size: 0.72rem;
      font-weight: 600;
      padding: 6px 8px;
      cursor: pointer;
      transition: 0.15s;
      flex: 1 1 calc(50% - 6px);
      text-align: center;
    }
    .btn-preset.selected {
      background: linear-gradient(135deg, #00B4D8, #0077B6);
      border-color: #90E0EF;
      color: #FFF;
      font-weight: 800;
      box-shadow: 0 0 10px rgba(0, 180, 216, 0.4);
    }
    .btn-dsp-chip {
      flex: 1;
      background: #131A2C;
      border: 1px solid #283750;
      border-radius: 8px;
      color: #8F9CAE;
      font-size: 0.72rem;
      font-weight: 700;
      padding: 6px 8px;
      cursor: pointer;
      transition: 0.15s;
      text-align: center;
    }
    .btn-dsp-chip.active {
      background: #0E291E;
      border-color: #00E676;
      color: #00E676;
    }

    /* WEB REMOTE 2.0: TOP DECK + LOCKED HALF-SCREEN SUB-PANEL + SWIPEABLE BOTTOM NAVIGATION DOCK */
    body {
      padding: 8px 10px 76px 10px !important;
      height: 100dvh;
      max-height: 100dvh;
      display: flex;
      flex-direction: column;
      box-sizing: border-box;
    }
    .top-brand-bar {
      display: flex;
      justify-content: space-between;
      align-items: center;
      width: 100%;
      margin-bottom: 6px;
      gap: 4px;
      flex-wrap: nowrap;
    }
    .brand-logo {
      font-size: 0.90rem;
      font-weight: 900;
      color: #00BFFF;
      letter-spacing: 0.3px;
      display: flex;
      align-items: center;
      gap: 4px;
      white-space: nowrap;
      flex-shrink: 1;
      min-width: 0;
      overflow: hidden;
      text-overflow: ellipsis;
    }
    .brand-logo span {
      color: #FFD700;
    }
    .top-badges-row {
      display: flex;
      align-items: center;
      gap: 4px;
      flex-shrink: 0;
      white-space: nowrap;
    }
    .top-pill-badge {
      display: inline-flex;
      align-items: center;
      gap: 3px;
      background: #101524;
      border-radius: 10px;
      padding: 3px 6px;
      font-size: 0.65rem;
      font-weight: 700;
      cursor: pointer;
      white-space: nowrap;
      line-height: 1.1;
    }
    .deck-card-2 {
      background: #0E1320;
      border: 1.5px solid #23304A;
      border-radius: 14px;
      padding: 8px 10px;
      margin-bottom: 6px;
      box-shadow: 0 4px 16px rgba(0, 0, 0, 0.45);
      flex-shrink: 0;
    }
    .deck-progress-bg {
      width: 100%;
      height: 4px;
      background: #182236;
      border-radius: 3px;
      margin: 5px 0 6px 0;
      overflow: hidden;
    }
    .deck-progress-fill {
      height: 100%;
      background: linear-gradient(90deg, #00BFFF, #00F5A0);
      width: 0%;
      transition: width 0.35s ease;
    }
    .deck-controls-grid {
      display: grid;
      grid-template-columns: repeat(4, 1fr);
      gap: 5px;
    }
    .btn-deck-2 {
      background: #141C2E;
      border: 1.2px solid #00BFFF;
      color: #00BFFF;
      border-radius: 8px;
      padding: 6px 4px;
      font-weight: 800;
      font-size: 0.73rem !important;
      text-align: center;
      cursor: pointer;
      display: flex;
      align-items: center;
      justify-content: center;
      gap: 3px;
      white-space: nowrap;
      transition: 0.12s;
    }
    .btn-deck-2:active {
      background: #00BFFF;
      color: #080B12;
      transform: scale(0.95);
    }
    .btn-deck-2.stop-btn {
      border-color: #FF5252;
      color: #FF5252;
    }
    .btn-deck-2.stop-btn:active {
      background: #FF5252;
      color: #FFF;
    }
    .btn-deck-2.gold-btn {
      border-color: #FFD700;
      color: #FFD700;
    }
    .btn-deck-2.gold-btn:active {
      background: #FFD700;
      color: #080B12;
    }

    /* LOCKED HALF-SCREEN SUB-PANEL VIEWPORT (NUMPAD SIZE) */
    .web-tab-panel {
      display: none;
      width: 100%;
      max-width: 540px;
      flex: 1 1 0;
      min-height: 270px;
      max-height: 410px;
      overflow-y: auto;
      overflow-x: hidden;
      -webkit-overflow-scrolling: touch;
      box-sizing: border-box;
      border-radius: 14px;
      animation: fadePanelIn 0.16s ease-out;
    }
    .web-tab-panel.active-panel {
      display: flex;
      flex-direction: column;
    }
    .web-tab-panel::-webkit-scrollbar {
      width: 4px;
    }
    .web-tab-panel::-webkit-scrollbar-thumb {
      background: #283750;
      border-radius: 4px;
    }
    @keyframes fadePanelIn {
      from { opacity: 0; transform: translateY(3px); }
      to { opacity: 1; transform: translateY(0); }
    }
    .inline-panel-card {
      background: #0E1320;
      border: 1.5px solid #23304A;
      border-radius: 14px;
      padding: 10px;
      box-shadow: 0 6px 20px rgba(0, 0, 0, 0.45);
      display: flex;
      flex-direction: column;
      flex: 1;
      min-height: 0;
      box-sizing: border-box;
    }
    .web-tab-panel .song-list,
    .web-tab-panel #leaderboardList {
      flex: 1;
      overflow-y: auto;
      min-height: 0;
      max-height: none !important;
      padding-right: 2px;
    }
    .web-tab-panel .keypad-deck {
      padding: 7px 9px;
      flex: 1;
      min-height: 0;
      box-sizing: border-box;
      display: flex;
      flex-direction: column;
      gap: 4px;
      justify-content: space-between;
    }
    .web-tab-panel .dial-display {
      padding: 4px 8px;
      margin-bottom: 0;
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 8px;
      flex-shrink: 0;
    }
    .web-tab-panel .dial-digits {
      font-size: 1.25rem;
      letter-spacing: 2.5px;
    }
    .web-tab-panel .dial-preview {
      margin-top: 0;
      text-align: right;
      flex: 1;
    }
    .web-tab-panel .tuning-row {
      margin-bottom: 0;
      gap: 4px;
      flex-shrink: 0;
    }
    .web-tab-panel .capsule,
    .web-tab-panel .btn-mel {
      height: 30px;
    }
    .web-tab-panel .transport-bar {
      margin-bottom: 0;
      gap: 4px;
      flex-shrink: 0;
    }
    .web-tab-panel .btn-transport {
      height: 30px;
      font-size: 0.78rem;
    }
    .web-tab-panel .keypad-grid {
      flex: 1;
      min-height: 0;
      gap: 4px;
      grid-template-rows: repeat(4, 1fr);
    }
    .web-tab-panel .btn-pad {
      height: 100%;
      min-height: 34px;
      max-height: 44px;
      padding: 3px 2px;
      font-size: 0.74rem !important;
    }
    .web-tab-panel .btn-num {
      font-size: 1.05rem !important;
    }
    .songbook-filter-bar {
      display: flex;
      gap: 6px;
      margin-bottom: 6px;
      flex-shrink: 0;
    }
    .btn-filter-pill {
      flex: 1;
      background: #131A2C;
      border: 1px solid #283750;
      color: #8F9CAE;
      border-radius: 8px;
      padding: 5px 10px;
      font-size: 0.74rem !important;
      font-weight: 700;
      cursor: pointer;
      text-align: center;
      transition: 0.15s;
    }
    .btn-filter-pill.active {
      background: rgba(0, 191, 255, 0.16);
      border-color: #00BFFF;
      color: #00BFFF;
    }
    .btn-fav-heart {
      background: transparent;
      border: none;
      font-size: 1.05rem !important;
      cursor: pointer;
      padding: 2px 5px;
      line-height: 1;
    }

    /* SWIPEABLE HORIZONTAL BOTTOM NAVIGATION DOCK (FUTURE-PROOF FOR MORE FEATURES) */
    .bottom-nav-dock {
      position: fixed;
      bottom: 0;
      left: 0;
      right: 0;
      background: rgba(8, 11, 18, 0.98);
      backdrop-filter: blur(14px);
      -webkit-backdrop-filter: blur(14px);
      border-top: 1.5px solid #23304A;
      padding: 6px 8px calc(6px + env(safe-area-inset-bottom, 0px)) 8px;
      z-index: 180;
      box-shadow: 0 -4px 20px rgba(0, 0, 0, 0.75);
    }
    .bottom-nav-grid {
      display: flex;
      flex-direction: row;
      align-items: center;
      gap: 6px;
      max-width: 580px;
      margin: 0 auto;
      overflow-x: auto;
      overflow-y: hidden;
      -webkit-overflow-scrolling: touch;
      scroll-snap-type: x proximity;
      scrollbar-width: none;
      padding: 1px 2px;
    }
    .bottom-nav-grid::-webkit-scrollbar {
      display: none;
    }
    .nav-tab-btn {
      flex: 0 0 68px;
      min-width: 68px;
      scroll-snap-align: center;
      background: #111726;
      border: 1px solid #1E2A42;
      border-radius: 11px;
      color: #8F9CAE;
      display: flex;
      flex-direction: column;
      align-items: center;
      justify-content: center;
      padding: 6px 4px;
      cursor: pointer;
      position: relative;
      transition: all 0.15s ease;
    }
    .nav-tab-btn .nav-ico {
      font-size: 1.15rem;
      line-height: 1.15;
    }
    .nav-tab-btn .nav-lbl {
      font-size: 0.64rem;
      font-weight: 700;
      margin-top: 2px;
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
      max-width: 100%;
    }
    .nav-tab-btn.active {
      color: #00BFFF;
      background: rgba(0, 191, 255, 0.16);
      border-color: #00BFFF;
      box-shadow: 0 0 10px rgba(0, 191, 255, 0.25);
    }
    .nav-tab-btn.active-gold {
      color: #FFD700;
    }
    .nav-badge-count {
      position: absolute;
      top: 2px;
      right: 6px;
      background: #FFD700;
      color: #080B12;
      font-size: 0.60rem;
      font-weight: 900;
      border-radius: 8px;
      padding: 0 4px;
      line-height: 1.3;
    }
  </style>
</head>
<body>
  <div class="header">
    <!-- TOP BRAND & CONNECTION BAR (Matches PC Mobile Remote 2.0 Screenshot) -->
    <div class="top-brand-bar">
      <div class="brand-logo">🎤 BOS-SING <span>KARAOKE</span></div>
      <div class="top-badges-row">
        <div id="guestsChip" class="top-pill-badge" onclick="openGuestRosterModal()" style="border:1px solid #00E5FF; color:#00E5FF;" title="View Live Connected Guests Roster">
          <span>👥</span> <span id="guestsCountText">0</span>
        </div>
        <div id="roleBadge" class="role-badge guest top-pill-badge" onclick="openAdminModal()" title="Tap to switch Host Admin / Guest">
          <span id="roleIcon">👤</span> <span id="roleText">GUEST</span>
        </div>
        <div class="status-container top-pill-badge" id="statusContainer" onclick="forceReconnect()" style="margin:0;" title="Wi-Fi Connection • Tap to Ping / Refresh">
          <span class="status-dot reconnecting" id="statusDot"></span>
          <span class="status-text" id="statusText" style="color: #FFD700; font-size:0.65rem;">Sync</span>
        </div>
      </div>
    </div>
    <h1 style="display:none;">BosSing Karaoke</h1>

    <!-- MINIMALIST SINGER INPUT BAR WITH DYNAMIC SAVE AND LOGOUT BUTTONS -->
    <div style="display:flex; align-items:center; gap:5px; background:#101524; border:1.2px solid #FFD700; border-radius:10px; padding:5px 8px; margin-bottom:6px;">
      <span style="font-size:0.78rem; font-weight:700; color:#FFD700; white-space:nowrap; flex-shrink:0;">🎤 Singer:</span>
      <input type="text" id="inlineSingerInput" class="search-input" placeholder="Your Name (Type to unlock)" maxlength="24" style="margin-bottom:0; font-size:15px !important; flex:1; min-width:0; padding:5px 7px; background:#080B12; border:1px solid #1C273C; border-radius:6px; color:#E8EDF5; font-weight:600;" oninput="onSingerInputChanged()" onkeydown="if(event.key==='Enter') saveSingerFromInline()">
      <button type="button" id="btnSaveSingerInline" onclick="saveSingerFromInline()" style="background:linear-gradient(135deg, #FFD700, #FF9100); border:none; color:#080B12; padding:5px 10px; font-size:0.75rem; font-weight:800; border-radius:6px; cursor:pointer; white-space:nowrap; flex-shrink:0; transition:all 0.2s ease;">✏️ SAVE</button>
      <button type="button" id="btnLogoutSingerInline" onclick="logoutSingerProfile()" style="display:none; background:#2A1218; border:1px solid #FF5252; color:#FF5252; padding:5px 7px; font-size:0.72rem; font-weight:700; border-radius:6px; cursor:pointer; white-space:nowrap; flex-shrink:0; transition:all 0.2s ease;" title="Log out & clear singer">🚪 Exit</button>
    </div>

    <!-- LIVE GUEST PRESENCE ROSTER MODAL -->
    <div class="modal-overlay" id="guestRosterModal" onclick="if(event.target===this) closeGuestRosterModal()">
      <div class="modal-card" style="max-width:380px;">
        <div class="modal-header" style="background:linear-gradient(90deg, #0A192F, #0E2A47); border-bottom:1.5px solid #00E5FF; padding:12px 14px; display:flex; justify-content:space-between; align-items:center;">
          <div style="font-size:0.95rem; font-weight:800; color:#00E5FF; display:flex; align-items:center; gap:6px;">
            <span>👥</span> LIVE GUEST PRESENCE ROSTER
          </div>
          <button class="btn-close" onclick="closeGuestRosterModal()">✕</button>
        </div>
        <div class="modal-body" style="padding:12px;" id="guestRosterList">
          <div style="color:#8F9CAE; text-align:center; padding:12px; font-size:0.8rem;">Loading guest status...</div>
        </div>
        <div class="modal-footer" style="padding:10px; text-align:center; background:#0A0E17;">
          <button type="button" onclick="closeGuestRosterModal()" style="background:#00E5FF; border:none; color:#080B12; padding:8px 22px; border-radius:8px; font-weight:800; font-size:0.85rem; cursor:pointer;">CLOSE</button>
        </div>
      </div>
    </div>

    <!-- APP OFFLINE / DISCONNECTED OVERLAY -->
    <div id="appOfflineOverlay" style="display:none; pointer-events:none; position:fixed; top:0; left:0; right:0; bottom:0; background:rgba(8, 11, 18, 0.96); z-index:99999; flex-direction:column; align-items:center; justify-content:center; text-align:center; padding:20px;">
      <div style="font-size:3rem; margin-bottom:10px;">🔴</div>
      <div style="font-size:1.25rem; font-weight:800; color:#FF5252;">Karaoke TV App Turned Off</div>
      <div style="font-size:0.85rem; color:#8F9CAE; margin-top:6px; max-width:320px;">The main Karaoke TV app is closed or offline. All remote sessions have been disconnected. Reconnect when the TV app starts.</div>
      <button type="button" onclick="location.reload()" style="margin-top:16px; background:#00E5FF; color:#080B12; border:none; padding:10px 22px; font-weight:800; font-size:0.9rem; border-radius:10px; cursor:pointer;">🔄 RECONNECT TO TV</button>
    </div>
    <!-- DUPLICATE TAB WARNING OVERLAY -->
    <div id="duplicateTabOverlay" style="display:none; pointer-events:none; position:fixed; top:0; left:0; right:0; bottom:0; background:rgba(8, 11, 18, 0.96); z-index:99999; flex-direction:column; align-items:center; justify-content:center; text-align:center; padding:20px;">
      <div style="font-size:3rem; margin-bottom:10px;">⚠️</div>
      <div style="font-size:1.2rem; font-weight:800; color:#FFD700;">Web Remote Open in Another Tab</div>
      <div style="font-size:0.85rem; color:#8F9CAE; margin-top:6px; max-width:320px;">You have another tab open with this Web Remote. To avoid duplicate commands, please use your active tab or claim control below.</div>
      <button type="button" onclick="useThisTabInstead()" style="margin-top:16px; background:#00E5FF; color:#080B12; border:none; padding:10px 22px; font-weight:800; font-size:0.9rem; border-radius:10px; cursor:pointer;">⚡ USE THIS TAB INSTEAD</button>
    </div>
    <!-- Hidden quick links preserved for automated test compatibility -->
    <div style="display:none;">
      <a href="#" onclick="openSearchModal(); return false;" class="link-songbook">📖 VIEW SONGBOOK</a>
      <a href="#" onclick="openLyricsModal(); return false;" class="link-songbook">📺 SCREEN LYRICS</a>
      <a href="#" onclick="openLeaderboard(); return false;" class="link-songbook">🏆 HALL OF FAME</a>
      <a href="#" onclick="openQrModal(); return false;" class="link-songbook">📱 SHARE QR</a>
    </div>
  </div>
"""

private const val HTML_PART1_B = """
  <!-- TOP NOW-PLAYING & QUICK TRANSPORT DECK (Matches Screenshot Layout) -->
  <div class="deck-card-2 now-playing">
    <div class="title" id="nowSong" style="font-size:1.0rem; font-weight:800; color:#FFF;">SELECT A SONG</div>
    <div class="meta" id="nowArtist" style="font-size:0.76rem; color:#8F9CAE;">Artist: Standby</div>
    <div id="nowSingerRow" style="display:none; margin-top:3px; font-size:0.78rem; font-weight:700; color:#FFD700;">
      🎤 SINGER: <span id="nowSingerName"></span>
    </div>
    <div class="deck-progress-bg"><div class="deck-progress-fill" id="nowProgressFill"></div></div>
    <div class="deck-controls-grid requires-singer-profile locked">
      <button type="button" class="btn-deck-2" onclick="handlePlayPauseClick()">⏯ PLAY</button>
      <button type="button" class="btn-deck-2 stop-btn" onclick="sendAction('stop')">⏹ STOP</button>
      <button type="button" class="btn-deck-2" onclick="sendAction('key_down')">- KEY</button>
      <button type="button" class="btn-deck-2" onclick="sendAction('key_up')">+ KEY</button>
    </div>
    <div class="deck-controls-grid requires-singer-profile locked" style="margin-top:6px;">
      <button type="button" class="btn-deck-2" id="btnDeckGuide" onclick="sendAction('melody_toggle')">🎵 Guide: OFF</button>
      <button type="button" class="btn-deck-2" onclick="sendAction('tempo_down')">TEM -</button>
      <button type="button" class="btn-deck-2" onclick="sendAction('tempo_up')">TEM +</button>
      <button type="button" class="btn-deck-2 gold-btn" onclick="sendAction('bgv')">📹 BGV</button>
    </div>
    <div style="margin-top: 6px; display:none;" id="liveLyricsBannerWrap">
      <button type="button" onclick="openLyricsModal()" id="btnLiveLyricsBanner" style="display:none; margin: 0 auto; background: linear-gradient(135deg, #00F5A0, #00B4D8); color: #080B12; border: none; padding: 5px 12px; font-weight: 800; font-size: 0.74rem; border-radius: 16px; cursor: pointer; align-items: center; gap: 5px;">
        📺 VIEW LIVE STAGE LYRICS 🎤
      </button>
    </div>
  </div>

  <!-- KEYPAD LOCK BANNER -->
  <div id="keypadLockBanner" onclick="const inp=document.getElementById('inlineSingerInput'); if(inp) inp.focus();" style="display:flex; align-items:center; justify-content:center; gap:6px; background:rgba(255, 215, 0, 0.12); border:1px dashed #FFD700; border-radius:10px; padding:7px 10px; margin-bottom:8px; cursor:pointer; font-size:0.75rem; font-weight:700; color:#FFD700;">🔒 Remote Locked — Type your name above & tap SAVE to unlock</div>

  <!-- PHASE 28: ⚔️ LIVE VOCAL DUEL HYPE DECK (Ultra-compact & collapsible so it NEVER covers Songbook) -->
  <div id="battleHypeDeck" style="display:none; margin: 4px 0 6px 0; background: rgba(20, 24, 38, 0.95); border: 1.2px solid #FFD700; border-radius: 10px; padding: 4px 8px; box-shadow: 0 0 10px rgba(255, 215, 0, 0.20);">
    <div style="display: flex; align-items: center; justify-content: space-between; gap: 6px;">
      <button type="button" onclick="voteBattle(1)" style="flex: 1; padding: 5px 6px; border-radius: 8px; background: linear-gradient(135deg, #00B4D8, #00F5FF); border: 1px solid #80FFFF; color: #080B12; font-weight: 800; font-size: 0.74rem; cursor: pointer; white-space: nowrap; overflow: hidden; text-overflow: ellipsis;" title="Vote Singer 1 (Cyan)">
        🩵 <span id="btnBattleSinger1">Singer 1</span> (<span id="btnBattleVotes1">0</span>)
      </button>
      <span style="font-weight: 900; font-size: 0.72rem; color: #FFD700; flex-shrink: 0; letter-spacing: 0.5px;">⚡VS⚡</span>
      <button type="button" onclick="voteBattle(2)" style="flex: 1; padding: 5px 6px; border-radius: 8px; background: linear-gradient(135deg, #FF1744, #B71C1C); border: 1px solid #FF8A80; color: #FFF; font-weight: 800; font-size: 0.74rem; cursor: pointer; white-space: nowrap; overflow: hidden; text-overflow: ellipsis;" title="Vote Singer 2 (Neon Red)">
        🔴 <span id="btnBattleSinger2">Singer 2</span> (<span id="btnBattleVotes2">0</span>)
      </button>
      <button type="button" onclick="toggleBattleDeckMinimize()" id="btnBattleMinimize" style="background: transparent; border: none; color: #8F9CAE; font-size: 0.85rem; padding: 2px 4px; cursor: pointer; flex-shrink: 0;" title="Minimize vote bar">✕</button>
    </div>
  </div>
  <div id="battleHypeMiniTab" onclick="toggleBattleDeckMinimize()" style="display:none; text-align: center; margin: 2px 0 4px 0;">
    <span style="display: inline-block; background: #FFD700; color: #080B12; font-size: 0.68rem; font-weight: 800; padding: 2px 8px; border-radius: 10px; cursor: pointer;">⚔️ DUEL VOTE ACTIVE (TAP TO EXPAND)</span>
  </div>

  <!-- ===================================================================== -->
  <!-- TABBED PANELS VIEWPORT (Switched via Fixed Bottom Navigation Bar)     -->
  <!-- ===================================================================== -->

  <!-- PANEL 1: 🎵 SONGBOOK (Default Active Panel like Screenshot) -->
  <div class="web-tab-panel active-panel" id="panel-songbook">
    <div class="inline-panel-card" id="searchModal">
      <div class="songbook-filter-bar">
        <button type="button" class="btn-filter-pill active" id="btnFilterAllSongs" onclick="setSongbookFilter('all')">🎵 All Songs</button>
        <button type="button" class="btn-filter-pill" id="btnFilterFavSongs" onclick="setSongbookFilter('favs')">❤️ Favorites</button>
      </div>
      <input type="text" class="search-input" id="searchBox" placeholder="Search title, artist, or #number..." oninput="onSearchInput()">
      <div class="song-list" id="songList">
        <div style="text-align:center; color:#8F9CAE; padding:16px;">Loading songs...</div>
      </div>
    </div>
  </div>

  <!-- PANEL 2: 📋 RESERVED QUEUE -->
  <div class="web-tab-panel" id="panel-queue">
    <div class="inline-panel-card" id="queueModal">
      <div style="display:flex; justify-content:space-between; align-items:center; margin-bottom:10px;">
        <div style="font-size:0.92rem; font-weight:800; color:#FFD700;">📋 Reserved Queue (<span id="modalQueueCount">0</span>)</div>
      </div>
      <div class="queue-top-actions" id="adminQueueActions" style="display:none;">
        <button class="btn-q-action clear" onclick="sendAction('clear_queue')">🗑 Clear Queue</button>
        <button class="btn-q-action play-next" onclick="sendAction('next')">▶| Play Next</button>
      </div>
      <div id="queueList" class="song-list">
        <div style="color:#8F9CAE; text-align:center; padding:16px;">No songs currently reserved</div>
      </div>
    </div>
  </div>

  <!-- PANEL 3: 🎛️ DJ SOUND DECK (DJ Drops) -->
  <div class="web-tab-panel" id="panel-dj">
    <div class="soundboard-deck requires-singer-profile locked" style="margin-top:0; opacity: 0.38; filter: grayscale(0.6);">
      <div class="soundboard-header">
        <span class="soundboard-title">🎛️ DJ SOUNDBOARD DECK</span>
        <span class="soundboard-tip">Plays live on TV 🔊</span>
      </div>
      <div class="soundboard-grid" id="soundboardGrid">
        <button type="button" class="btn-sfx" onclick="triggerSoundFx('2beses', '2beses', event)" title="2beses">
          <span class="sfx-emoji">✌️</span>
          <span class="sfx-label">2beses</span>
        </button>
        <button type="button" class="btn-sfx" onclick="triggerSoundFx('buseng', 'buseng', event)" title="buseng">
          <span class="sfx-emoji">👑</span>
          <span class="sfx-label">buseng</span>
        </button>
        <button type="button" class="btn-sfx" onclick="triggerSoundFx('buzzer', 'buzzer', event)" title="buzzer">
          <span class="sfx-emoji">🚨</span>
          <span class="sfx-label">buzzer</span>
        </button>
        <button type="button" class="btn-sfx" onclick="triggerSoundFx('fahhh', 'fahhh', event)" title="fahhh">
          <span class="sfx-emoji">💨</span>
          <span class="sfx-label">fahhh</span>
        </button>
        <button type="button" class="btn-sfx" onclick="triggerSoundFx('horn', 'horn', event)" title="horn">
          <span class="sfx-emoji">📢</span>
          <span class="sfx-label">horn</span>
        </button>
        <button type="button" class="btn-sfx" onclick="triggerSoundFx('iyot', 'iyot', event)" title="iyot">
          <span class="sfx-emoji">🤪</span>
          <span class="sfx-label">iyot</span>
        </button>
        <button type="button" class="btn-sfx" onclick="triggerSoundFx('kupal', 'kupal', event)" title="kupal">
          <span class="sfx-emoji">💣</span>
          <span class="sfx-label">kupal</span>
        </button>
        <button type="button" class="btn-sfx" onclick="triggerSoundFx('laugh', 'laugh', event)" title="laugh">
          <span class="sfx-emoji">😂</span>
          <span class="sfx-label">laugh</span>
        </button>
      </div>
    </div>
  </div>

  <!-- PANEL 3B: 🎮 PARTY GAMES ARCADE HUB (Battle Duet & Future Party Games) -->
  <div class="web-tab-panel" id="panel-games">
    <div class="inline-panel-card" style="border: 1.5px solid #00E5FF; background: linear-gradient(160deg, #0D1526 0%, #090D18 100%); padding: 10px;">
      <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 8px; flex-shrink: 0;">
        <div style="display: flex; align-items: center; gap: 6px;">
          <span style="font-size: 1.15rem;">🎮</span>
          <div>
            <div style="font-size: 0.86rem; font-weight: 900; color: #00E5FF; letter-spacing: 0.5px;">PARTY GAMES ARCADE</div>
            <div style="font-size: 0.66rem; color: #8F9CAE;">Interactive TV Stage Mini-Games</div>
          </div>
        </div>
        <span id="partyGameActiveBadge" style="background: rgba(0, 229, 255, 0.15); border: 1px solid #00E5FF; color: #00E5FF; font-size: 0.66rem; font-weight: 800; padding: 3px 8px; border-radius: 10px;">⚔️ DUET READY</span>
      </div>

      <!-- GAME SELECTOR TABS (Only Battle Duet Unlocked; Others Locked with SOON Badge) -->
      <div style="display: grid; grid-template-columns: repeat(4, 1fr); gap: 5px; margin-bottom: 8px; flex-shrink: 0;">
        <button type="button" id="btnGameTabDuet" onclick="selectPartyGameHubTab('duet')" style="position: relative; background: linear-gradient(135deg, rgba(0, 229, 255, 0.25), rgba(255, 23, 68, 0.25)); border: 1.5px solid #00E5FF; color: #FFF; border-radius: 9px; padding: 6px 4px; font-size: 0.68rem !important; font-weight: 800; cursor: pointer; display: flex; flex-direction: column; align-items: center; gap: 2px; box-shadow: 0 0 10px rgba(0, 229, 255, 0.2);">
          <span style="position: absolute; top: -5px; right: 4px; background: #00F5A0; color: #080B12; font-size: 0.50rem; font-weight: 900; padding: 1px 4px; border-radius: 5px; letter-spacing: 0.3px;">LIVE</span>
          <span style="font-size: 1.05rem;">⚔️</span>
          <span>Battle Duet</span>
        </button>
        <button type="button" id="btnGameTabTalent" onclick="selectPartyGameHubTab('talent')" style="position: relative; background: #0D121E; border: 1px dashed #283750; color: #5C6B82; border-radius: 9px; padding: 6px 4px; font-size: 0.68rem !important; font-weight: 700; cursor: pointer; display: flex; flex-direction: column; align-items: center; gap: 2px; opacity: 0.72;">
          <span style="position: absolute; top: -5px; right: 4px; background: #263248; border: 1px solid #FFD700; color: #FFD700; font-size: 0.48rem; font-weight: 800; padding: 0px 4px; border-radius: 5px;">🔒 SOON</span>
          <span style="font-size: 1.05rem; filter: grayscale(0.7);">🌟</span>
          <span>Got Talent</span>
        </button>
        <button type="button" id="btnGameTabDare" onclick="selectPartyGameHubTab('dare')" style="position: relative; background: #0D121E; border: 1px dashed #283750; color: #5C6B82; border-radius: 9px; padding: 6px 4px; font-size: 0.68rem !important; font-weight: 700; cursor: pointer; display: flex; flex-direction: column; align-items: center; gap: 2px; opacity: 0.72;">
          <span style="position: absolute; top: -5px; right: 4px; background: #263248; border: 1px solid #FFD700; color: #FFD700; font-size: 0.48rem; font-weight: 800; padding: 0px 4px; border-radius: 5px;">🔒 SOON</span>
          <span style="font-size: 1.05rem; filter: grayscale(0.7);">🍺</span>
          <span>Tagay Dare</span>
        </button>
        <button type="button" id="btnGameTabRoulette" onclick="selectPartyGameHubTab('roulette')" style="position: relative; background: #0D121E; border: 1px dashed #283750; color: #5C6B82; border-radius: 9px; padding: 6px 4px; font-size: 0.68rem !important; font-weight: 700; cursor: pointer; display: flex; flex-direction: column; align-items: center; gap: 2px; opacity: 0.72;">
          <span style="position: absolute; top: -5px; right: 4px; background: #263248; border: 1px solid #FFD700; color: #FFD700; font-size: 0.48rem; font-weight: 800; padding: 0px 4px; border-radius: 5px;">🔒 SOON</span>
          <span style="font-size: 1.05rem; filter: grayscale(0.7);">🎡</span>
          <span>Mystery Spin</span>
        </button>
      </div>

      <!-- SUB-VIEW 1: ⚔️ BATTLE DUET CONSOLE (ACTIVE) -->
      <div id="gameHubDuetSection" style="display: flex; flex-direction: column; gap: 7px; flex: 1;">
        <div style="background: rgba(16, 23, 38, 0.95); border: 1px solid #283750; border-radius: 11px; padding: 8px;">
          <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 6px;">
            <span style="font-size: 0.75rem; font-weight: 800; color: #FFD700;">⚔️ 1V1 DUET FACE-OFF SETUP</span>
            <button type="button" onclick="randomizeDuetPair()" style="background: #1A253B; border: 1px solid #FFD700; color: #FFD700; border-radius: 6px; padding: 3px 8px; font-size: 0.68rem !important; font-weight: 800; cursor: pointer;">🎲 Random Pair</button>
          </div>

          <div style="display: grid; grid-template-columns: 1fr auto 1fr; gap: 6px; align-items: center;">
            <div style="background: rgba(0, 245, 255, 0.08); border: 1.2px solid #00F5FF; border-radius: 8px; padding: 5px 7px;">
              <div style="font-size: 0.64rem; font-weight: 800; color: #00F5FF; margin-bottom: 2px;">🩵 SINGER 1 (CYAN)</div>
              <input type="text" id="duetInputSinger1" placeholder="Player 1" maxlength="16" style="width: 100%; background: #080B12; border: 1px solid #1E3A4C; border-radius: 5px; padding: 4px 6px; color: #FFF; font-size: 0.78rem !important; font-weight: 700; box-sizing: border-box; outline: none;">
            </div>

            <div style="font-size: 0.80rem; font-weight: 900; color: #FFD700; text-align: center;">⚡VS⚡</div>

            <div style="background: rgba(255, 23, 68, 0.08); border: 1.2px solid #FF1744; border-radius: 8px; padding: 5px 7px;">
              <div style="font-size: 0.64rem; font-weight: 800; color: #FF5252; margin-bottom: 2px;">🔴 SINGER 2 (RED)</div>
              <input type="text" id="duetInputSinger2" placeholder="Player 2" maxlength="16" style="width: 100%; background: #080B12; border: 1px solid #4C1E26; border-radius: 5px; padding: 4px 6px; color: #FFF; font-size: 0.78rem !important; font-weight: 700; box-sizing: border-box; outline: none;">
            </div>
          </div>

          <!-- Quick Guest Chips to Tap & Fill Singer 1 / Singer 2 -->
          <div id="duetGuestQuickChips" style="display: flex; flex-wrap: wrap; gap: 4px; margin-top: 6px;"></div>
        </div>

        <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 6px;">
          <button type="button" onclick="activateBattleDuetNow(false)" style="background: linear-gradient(135deg, #00E5FF, #0077B6); border: 1px solid #80FFFF; color: #080B12; border-radius: 9px; padding: 9px 8px; font-size: 0.75rem !important; font-weight: 900; cursor: pointer; box-shadow: 0 3px 12px rgba(0, 229, 255, 0.3);">
            ⚔️ START BATTLE DUET
          </button>
          <button type="button" onclick="activateBattleDuetNow(true)" style="background: linear-gradient(135deg, #FFD700, #FF9100); border: 1px solid #FFE57F; color: #080B12; border-radius: 9px; padding: 9px 8px; font-size: 0.75rem !important; font-weight: 900; cursor: pointer; box-shadow: 0 3px 12px rgba(255, 215, 0, 0.25);">
            🎵 PICK DUET SONG
          </button>
        </div>

        <div style="display: flex; justify-content: space-between; align-items: center; background: #101626; border: 1px solid #1E2A42; border-radius: 8px; padding: 6px 9px;">
          <span style="font-size: 0.68rem; color: #8F9CAE;">2-Color Lyrics (🩵 P1 / 🔴 P2 / 🟡 Both) + Dual Bars</span>
          <button type="button" onclick="deactivateBattleDuetToSolo()" style="background: #231720; border: 1px solid #FF5252; color: #FF8A80; border-radius: 6px; padding: 4px 8px; font-size: 0.68rem !important; font-weight: 800; cursor: pointer; white-space: nowrap;">🎤 Back to Solo</button>
        </div>
      </div>

      <!-- SUB-VIEW 2: FUTURE PARTY GAMES PREVIEW SLOT -->
      <div id="gameHubFutureSection" style="display: none; flex-direction: column; justify-content: center; align-items: center; text-align: center; background: rgba(16, 23, 38, 0.95); border: 1px dashed #FFD700; border-radius: 12px; padding: 16px 12px; flex: 1;">
        <div id="futureGameEmoji" style="font-size: 2.0rem; margin-bottom: 4px;">🌟</div>
        <div id="futureGameTitle" style="font-size: 0.90rem; font-weight: 900; color: #FFD700; margin-bottom: 4px;">BosSing Got Talent</div>
        <div id="futureGameDesc" style="font-size: 0.74rem; color: #A0AEC0; line-height: 1.4; max-width: 320px; margin-bottom: 10px;">
          Live Celebrity Judge Mode with ❌ Red Buzzer, 🌟 Golden Buzzer, and 3-Yeses Verdict on the TV screen!
        </div>
        <button type="button" onclick="selectPartyGameHubTab('duet')" style="background: #1A253B; border: 1px solid #00E5FF; color: #00E5FF; border-radius: 8px; padding: 6px 14px; font-size: 0.74rem !important; font-weight: 800; cursor: pointer;">
          ⬅ Back to ⚔️ Battle Duet
        </button>
      </div>
    </div>
  </div>

  <!-- PANEL 4: 🎉 LIVE CROWD REACTIONS & GUEST JUDGE -->
  <div class="web-tab-panel" id="panel-reactions">
    <div class="reactions-deck requires-singer-profile locked" style="margin-top:0; opacity: 0.38; filter: grayscale(0.6);">
      <div class="reactions-header">
        <span class="reactions-title">🎉 LIVE CROWD REACTIONS</span>
        <span class="reactions-tip">Tap to cheer on TV! 📺</span>
      </div>
      <div class="reactions-grid">
        <button type="button" class="btn-react" onclick="sendReaction('👏', 'Clap', event)" title="Clap / Applause">
          <span class="react-emoji">👏</span>
          <span class="react-label">Clap</span>
        </button>
        <button type="button" class="btn-react" onclick="sendReaction('🔥', 'Hype', event)" title="Hype / Fire">
          <span class="react-emoji">🔥</span>
          <span class="react-label">Hype</span>
        </button>
        <button type="button" class="btn-react" onclick="sendReaction('❤️', 'Love', event)" title="Love">
          <span class="react-emoji">❤️</span>
          <span class="react-label">Love</span>
        </button>
        <button type="button" class="btn-react" onclick="sendReaction('🎺', 'AirHorn', event)" title="DJ Air Horn">
          <span class="react-emoji">🎺</span>
          <span class="react-label">AirHorn</span>
        </button>
        <button type="button" class="btn-react" onclick="sendReaction('👎', 'Boo', event)" title="Boo / Thumbs Down" style="border-color: #FF5252; background: #261517;">
          <span class="react-emoji">👎</span>
          <span class="react-label" style="color: #FF5252;">Boo</span>
        </button>
        <button type="button" class="btn-react" onclick="sendReaction('🌟', 'Star', event)" title="Superstar">
          <span class="react-emoji">🌟</span>
          <span class="react-label">Star</span>
        </button>
        <button type="button" class="btn-react" onclick="sendReaction('🎉', 'Party', event)" title="Party Popper">
          <span class="react-emoji">🎉</span>
          <span class="react-label">Party</span>
        </button>
        <button type="button" class="btn-react" onclick="sendReaction('👑', 'Boss', event)" title="Boss King">
          <span class="react-emoji">👑</span>
          <span class="react-label">Boss</span>
        </button>
      </div>
    </div>

    <!-- CELEBRITY GUEST JUDGES: RATE SINGER (Phase 25) -->
    <div class="judge-deck" id="judgeDeck" style="display:block; margin-top:10px;">
      <div class="judge-header">
        <span class="judge-title">⭐ GUEST JUDGE RATING</span>
        <span class="judge-singer" id="judgeSingerName">Rate Singer</span>
      </div>
      <div class="judge-stars" id="judgeStars">
        <button type="button" class="btn-star" onclick="submitJudgeRating(1)" title="1 Star - Needs Work">⭐<span class="star-num">1</span></button>
        <button type="button" class="btn-star" onclick="submitJudgeRating(2)" title="2 Stars - Not Bad">⭐<span class="star-num">2</span></button>
        <button type="button" class="btn-star" onclick="submitJudgeRating(3)" title="3 Stars - Good Job">⭐<span class="star-num">3</span></button>
        <button type="button" class="btn-star" onclick="submitJudgeRating(4)" title="4 Stars - Great!">⭐<span class="star-num">4</span></button>
        <button type="button" class="btn-star" onclick="submitJudgeRating(5)" title="5 Stars - LEGENDARY!">⭐<span class="star-num">5</span></button>
      </div>
      <div class="judge-feedback" id="judgeFeedback">Tap a star to judge this performance!</div>
      <div class="judge-stats" id="judgeStats" style="display:none;">
        👥 Audience Score: <strong style="color:#FFD700;" id="judgeAvg">0.0</strong> ⭐ (<span id="judgeCount">0</span> votes)
      </div>
    </div>
  </div>

  <!-- PANEL 5: 💌 LIVE TV GREETINGS & DEDICATIONS -->
  <div class="web-tab-panel" id="panel-greetings">
    <div class="greetings-deck requires-singer-profile locked" style="margin: 0; background: linear-gradient(135deg, #1A0D1F, #0E1524); border: 1.5px solid #FF80AB; border-radius: 14px; padding: 12px; box-shadow: 0 4px 18px rgba(255, 64, 129, 0.18); box-sizing: border-box; width: 100%; opacity: 0.38; filter: grayscale(0.6);">
      <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 8px;">
        <div style="font-size: 0.82rem; font-weight: 800; color: #FF80AB; letter-spacing: 0.8px; display: flex; align-items: center; gap: 6px;">
          <span>💌</span> LIVE TV GREETINGS & DEDICATIONS
        </div>
        <div style="font-size: 0.70rem; color: #8F9CAE;">Scrolls on TV Marquee 📺</div>
      </div>

      <div style="display: flex; flex-wrap: wrap; gap: 6px; margin-bottom: 10px;">
        <button type="button" onclick="quickSendGreeting('🎂 Happy Birthday! 🎉')" style="flex: 1 1 auto; background: #26172A; border: 1px solid #FF80AB; color: #FFD700; border-radius: 8px; padding: 8px 10px; font-size: 0.75rem; font-weight: 700; cursor: pointer;">🎂 Birthday</button>
        <button type="button" onclick="quickSendGreeting('🍺 Shot Puno Barkada! 🍻')" style="flex: 1 1 auto; background: #26172A; border: 1px solid #FF80AB; color: #FF9100; border-radius: 8px; padding: 8px 10px; font-size: 0.75rem; font-weight: 700; cursor: pointer;">🍺 Shot Puno</button>
        <button type="button" onclick="quickSendGreeting('🌟 Galing Mo Idol! 👏')" style="flex: 1 1 auto; background: #26172A; border: 1px solid #FF80AB; color: #00F5A0; border-radius: 8px; padding: 8px 10px; font-size: 0.75rem; font-weight: 700; cursor: pointer;">🌟 Idol!</button>
        <button type="button" onclick="quickSendGreeting('💖 Love you all! 💖')" style="flex: 1 1 auto; background: #26172A; border: 1px solid #FF80AB; color: #FF80AB; border-radius: 8px; padding: 8px 10px; font-size: 0.75rem; font-weight: 700; cursor: pointer;">💖 Love</button>
        <button type="button" onclick="quickSendGreeting('🎉 Party Party! 🚀')" style="flex: 1 1 auto; background: #26172A; border: 1px solid #FF80AB; color: #00E5FF; border-radius: 8px; padding: 8px 10px; font-size: 0.75rem; font-weight: 700; cursor: pointer;">🎉 Party!</button>
      </div>

      <div style="display: flex; gap: 6px; width: 100%; box-sizing: border-box; align-items: center;">
        <input type="text" id="greetingInput" placeholder="Type greeting / dedication..." maxlength="100" style="flex: 1; min-width: 0; background: #0A0E18; border: 1px solid #3A4559; border-radius: 8px; padding: 9px 12px; color: #FFF; font-size: 0.82rem; outline: none; box-sizing: border-box;">
        <button type="button" onclick="sendCustomGreeting()" style="background: linear-gradient(135deg, #FF4081, #C2185B); border: 1px solid #FF80AB; color: #FFF; border-radius: 8px; padding: 9px 14px; font-size: 0.80rem; font-weight: 800; cursor: pointer; white-space: nowrap; flex-shrink: 0; box-shadow: 0 3px 10px rgba(255, 64, 129, 0.4);">
          SEND 🚀
        </button>
      </div>
    </div>
  </div>

  <!-- PANEL 6: 🎤 LIVE POCKET LYRICS -->
  <div class="web-tab-panel" id="panel-lyrics">
    <div class="inline-panel-card" style="text-align:center;">
      <div style="display:flex; justify-content:space-between; align-items:center; margin-bottom:8px; flex-shrink:0;">
        <div style="text-align:left; min-width:0; flex:1;">
          <div style="font-size:0.86rem; font-weight:800; color:#00F5A0;">🎤 LIVE STAGE LYRICS MONITOR</div>
          <div id="inlineLyricsSongSubtitle" style="font-size:0.70rem; color:#8F9CAE; overflow:hidden; text-overflow:ellipsis; white-space:nowrap;">Synced Live Pocket Stage</div>
        </div>
        <button type="button" onclick="openLyricsModal()" style="background:linear-gradient(135deg, #00F5A0, #00B4D8); border:none; color:#080B12; padding:6px 12px; border-radius:8px; font-size:0.74rem !important; font-weight:800; cursor:pointer; flex-shrink:0;">⛶ FULLSCREEN</button>
      </div>
      <div id="inlineLyricsPreviewBox" style="background:radial-gradient(circle at center, #0F1A2C 0%, #060911 100%); border:1.5px solid #1C2B42; border-radius:12px; padding:18px 10px; flex:1; min-height:190px; display:flex; flex-direction:column; justify-content:center; align-items:center; gap:18px; overflow:hidden;">
        <div class="videoke-lyric-box" id="inlineSlotTopBox" style="font-size:1.25rem; width:100%;">
          <span class="videoke-base-layer" id="inlineLyricLine1">♪ SELECT A SONG ♪</span>
          <span class="videoke-sweep-layer" id="inlineLyricSweep1" style="clip-path:inset(0 100% 0 0);">♪ SELECT A SONG ♪</span>
        </div>
        <div class="videoke-lyric-box" id="inlineSlotBottomBox" style="font-size:1.12rem; width:100%; opacity:0.88;">
          <span class="videoke-base-layer" id="inlineLyricLine2">Lyrics sync automatically while singing</span>
          <span class="videoke-sweep-layer" id="inlineLyricSweep2" style="clip-path:inset(0 100% 0 0);">Lyrics sync automatically while singing</span>
        </div>
      </div>
    </div>
  </div>

  <!-- PANEL 7: 🔢 NUMPAD (6-Digit Song Dialer & Full Keypad Deck) -->
  <div class="web-tab-panel" id="panel-numpad">
    <div class="keypad-deck requires-singer-profile locked" style="opacity: 0.38; filter: grayscale(0.6);">
      <div class="dial-display">
        <div class="dial-digits dim" id="dialDigits">000000</div>
        <div class="dial-preview" id="dialPreview">Enter 6-digit song number</div>
      </div>

      <div class="tuning-row">
        <div class="capsule">
          <button class="cap-btn" id="btnKeyDown" onclick="sendAction('key_down')">-</button>
          <span class="cap-label" id="keyLabel">KEY: 0</span>
          <button class="cap-btn" id="btnKeyUp" onclick="sendAction('key_up')">+</button>
        </div>
        <div class="capsule">
          <button class="cap-btn" id="btnTemDown" onclick="sendAction('tempo_down')">-</button>
          <span class="cap-label" id="temLabel">TEM: 0</span>
          <button class="cap-btn" id="btnTemUp" onclick="sendAction('tempo_up')">+</button>
        </div>
        <button class="btn-mel" id="btnMelody" onclick="sendAction('melody_toggle')">MEL: OFF</button>
      </div>

      <div class="transport-bar">
        <button class="btn-transport" onclick="openSearchModal()" title="Search / Songbook">🔍</button>
        <button class="btn-transport" onclick="sendAction('prev')" title="Previous">|◀</button>
        <button class="btn-transport btn-playpause" id="btnPlayPause" onclick="handlePlayPauseClick()" title="PLAY / PAUSE">
          <span id="playIcon">▶</span> PLAY / PAUSE
        </button>
        <button class="btn-transport" onclick="sendAction('next')" title="Next">▶|</button>
        <button class="btn-transport" onclick="sendAction('stop')" title="Stop">⏹</button>
      </div>

      <div class="keypad-grid">
        <button class="btn-pad btn-num" onclick="pressDigit('1')">1</button>
        <button class="btn-pad btn-num" onclick="pressDigit('2')">2</button>
        <button class="btn-pad btn-num" onclick="pressDigit('3')">3</button>
        <button class="btn-pad btn-rec" id="btnRecord" onclick="sendAction('record')" title="Record Singing Performance">
          <span class="btn-ico" id="recIcon">🔴</span> <span id="recText">REC</span>
        </button>

        <button class="btn-pad btn-num" onclick="pressDigit('4')">4</button>
        <button class="btn-pad btn-num" onclick="pressDigit('5')">5</button>
        <button class="btn-pad btn-num" onclick="pressDigit('6')">6</button>
        <button class="btn-pad btn-rsvlist" onclick="openQueueModal()">
          <span class="btn-ico">🎶</span> RSV List
        </button>

        <button class="btn-pad btn-num" onclick="pressDigit('7')">7</button>
        <button class="btn-pad btn-num" onclick="pressDigit('8')">8</button>
        <button class="btn-pad btn-num" onclick="pressDigit('9')">9</button>
        <button class="btn-pad btn-bgv" id="btnBgv" onclick="sendAction('bgv')">
          <span class="btn-ico">📹</span> BGV
        </button>

        <button class="btn-pad btn-res" onclick="commitReserve(false)">
          <span class="btn-ico">➕</span> RESERVE
        </button>
        <button class="btn-pad btn-num" onclick="pressDigit('0')">0</button>
        <button class="btn-pad btn-can" onclick="pressCancel()">
          <span class="btn-ico">⌫</span> CANCEL
        </button>
        <button class="btn-pad btn-priority" id="btnPriorityRsv" onclick="commitReserve(true)">
          <span class="btn-ico">⏩</span> Priority RSV
        </button>
      </div>
    </div>
  </div>

  <!-- PANEL 8: 🏆 HALL OF FAME LEADERBOARD -->
  <div class="web-tab-panel" id="panel-fame">
    <div class="inline-panel-card" id="leaderboardModal" style="border: 1.5px solid #FFD700;">
      <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 10px;">
        <div style="display: flex; align-items: center; gap: 8px;">
          <span style="font-size: 1.3rem;">🏆</span>
          <div>
            <div style="font-size: 0.92rem; font-weight: 800; color: #FFD700;">BOS-SING HALL OF FAME</div>
            <div style="font-size: 0.70rem; color: #8F9CAE;">Party Battle Leaderboard & Vocalist Records</div>
          </div>
        </div>
        <button type="button" class="btn-reset-leaderboard" onclick="confirmResetLeaderboard()" style="background:#161D2E; border:1px solid #334155; color:#E2E8F0; padding:6px 10px; border-radius:8px; font-weight:600; font-size:0.74rem !important; cursor:pointer;">
          🔄 Reset All
        </button>
      </div>
      <div id="leaderboardList">
        <div style="color:#8F9CAE; text-align:center; padding:16px;">Loading records...</div>
      </div>
    </div>
  </div>

  <!-- PANEL 9: 👑 GUEST / TAP ADMIN & VOCAL MIC FX -->
  <div class="web-tab-panel" id="panel-admin">
    <div class="inline-panel-card" style="margin-bottom:8px; flex: 0 0 auto;">
      <div style="font-size:0.92rem; font-weight:800; color:#FFD700; margin-bottom:4px; display:flex; align-items:center; justify-content:space-between;">
        <span style="display:flex; align-items:center; gap:6px;"><span>👑</span> Host Admin & Audio Control</span>
        <button type="button" onclick="openAdminModal()" style="background:rgba(255, 215, 0, 0.16); border:1px solid #FFD700; color:#FFD700; border-radius:8px; padding:4px 10px; font-size:0.72rem !important; font-weight:800; cursor:pointer;">🔑 LOGIN MODAL</button>
      </div>
      <div style="font-size:0.76rem; color:#8F9CAE; line-height:1.35; margin-bottom:6px;">
        Unlock full control for Master Volume, Clear Queue, Skip, Stop, and TV settings.
      </div>
      <div id="adminLoginSection">
        <div style="display:flex; gap:6px; align-items:center;">
          <input type="password" class="search-input" id="adminPasswordInput" placeholder="Enter Host Password..." style="margin:0; flex:1; padding:8px 10px;" onkeydown="if(event.key==='Enter') submitAdminPassword()">
          <button class="btn-save-profile" style="background:linear-gradient(135deg, #FFD700, #FF9100); margin:0; width:auto; padding:8px 14px; font-size:0.80rem !important; white-space:nowrap;" onclick="submitAdminPassword()">UNLOCK 👑</button>
        </div>
      </div>
      <div id="adminActiveSection" style="display:none; text-align:center; padding:6px 0;">
        <div style="font-size:0.95rem; font-weight:700; color:#FFD700; margin-bottom:4px;">👑 Host Admin Active — Full Privileges Unlocked</div>
        <button class="btn-q-action clear" style="width:100%; padding:8px;" onclick="logoutAdmin()">Log Out to Guest Mode</button>
      </div>
    </div>

    <!-- MASTER VOLUME CONTROLS (Host Admin Only) -->
    <div class="admin-volume-bar" id="adminVolumeBar" style="display:none;">
      <div class="vol-header">
        <span>👑 HOST MASTER VOLUME</span>
        <span id="volPercent" style="color:#00F5A0; font-family:monospace; font-size:0.85rem;">100%</span>
      </div>
      <div class="vol-controls">
        <button class="btn-vol-tool" id="btnVolMute" onclick="toggleMute()" title="Mute/Unmute">🔊</button>
        <button class="btn-vol-tool" onclick="changeVolume(-0.05)" title="Volume Down">➖</button>
        <input type="range" class="vol-slider" id="volSlider" min="0" max="100" value="100" oninput="onVolumeSlider(this.value)">
        <button class="btn-vol-tool" onclick="changeVolume(0.05)" title="Volume Up">➕</button>
      </div>
    </div>

    <!-- VOCAL & MIC ENGINE DECK -->
    <div class="mic-deck-bar" id="micDeckBar">
      <div class="mic-deck-header" onclick="toggleMicDeckCollapse()" style="display:flex; justify-content:space-between; align-items:center; cursor:pointer;">
        <div style="display:flex; align-items:center; gap:8px;">
          <span id="micDeckDot" class="mic-dot"></span>
          <span style="font-weight:800; font-size:0.85rem; letter-spacing:0.5px; color:#E0E6ED;">🎙️ VOCAL & MIC FX</span>
          <span id="micDeckStatusBadge" class="mic-status-badge">MUTED</span>
        </div>
        <button type="button" class="btn-mic-toggle-quick muted" id="btnQuickMicToggle" onclick="event.stopPropagation(); toggleWebMic();">
          🎤 <span id="quickMicText">MIC ON</span>
        </button>
      </div>

      <div id="micDeckBody" style="display:block; margin-top:10px;">
        <div style="display:grid; grid-template-columns: 1fr 1fr; gap:10px; margin-bottom:10px;">
          <div class="mic-slider-card">
            <div style="display:flex; justify-content:space-between; font-size:0.75rem; color:#A0AEC0; margin-bottom:4px;">
              <span>Mic Volume</span>
              <span id="micVolPercent" style="color:#00E676; font-weight:bold;">100%</span>
            </div>
            <input type="range" class="mic-slider" id="micVolSlider" min="0" max="150" value="100" oninput="onMicVolumeSlider(this.value)">
          </div>

          <div class="mic-slider-card">
            <div style="display:flex; justify-content:space-between; font-size:0.75rem; color:#A0AEC0; margin-bottom:4px;">
              <span>Echo Reverb</span>
              <span id="echoPercent" style="color:#00E5FF; font-weight:bold;">40%</span>
            </div>
            <input type="range" class="mic-slider echo-vol" id="echoSlider" min="0" max="100" value="40" oninput="onEchoSlider(this.value)">
          </div>
        </div>

        <div style="font-size:0.73rem; color:#8F9CAE; margin-bottom:6px; font-weight:700; text-transform:uppercase;">Vocal Reverb Style</div>
        <div class="vocal-preset-chips" id="vocalPresetChips">
          <button type="button" class="btn-preset selected" id="presetClassic" onclick="selectVocalPreset('classic')">🎤 Classic Videoke</button>
          <button type="button" class="btn-preset" id="presetConcert" onclick="selectVocalPreset('concert')">🏟️ Concert Arena</button>
          <button type="button" class="btn-preset" id="presetStudio" onclick="selectVocalPreset('studio')">🎙️ Studio Pro</button>
          <button type="button" class="btn-preset" id="presetCathedral" onclick="selectVocalPreset('cathedral')">🏛️ Cathedral</button>
          <button type="button" class="btn-preset" id="presetDry" onclick="selectVocalPreset('dry')">🚫 Dry Clean</button>
        </div>

        <div style="display:flex; gap:8px; margin-top:8px;">
          <button type="button" class="btn-dsp-chip active" id="btnNoiseGate" onclick="toggleNoiseGate()">
            🛡️ Anti-Hum Gate: <span id="noiseGateState">ON</span>
          </button>
          <button type="button" class="btn-dsp-chip active" id="btnTonePresence" onclick="toggleTonePresence()">
            ✨ Vocal Clarity: <span id="tonePresenceState">ON</span>
          </button>
        </div>
      </div>
    </div>
  </div>

  <!-- PANEL 10: 📱 SHARE QR CODE -->
  <div class="web-tab-panel" id="panel-qr">
    <div class="inline-panel-card" id="qrModal" style="text-align: center;">
      <div style="font-size:0.95rem; font-weight:800; color:#00BFFF; margin-bottom:6px;">
        <span>📱</span> Scan to Connect Remote
      </div>
      <p style="font-size:0.80rem; color:#8F9CAE; margin-bottom: 12px;">
        Have friends scan this QR from your phone so they can reserve songs without blocking the TV screen! 🎤
      </p>
      <div id="qrCodeContainer" style="background: #FFFFFF; padding: 10px; border-radius: 12px; display: inline-flex; box-shadow: 0 0 20px rgba(0,191,255,0.4); min-width: 175px; min-height: 175px; align-items: center; justify-content: center; margin: 0 auto;">
        <img id="qrImg" src="/api/qr" alt="QR Code" style="width: 165px; height: 165px; display: block; border-radius: 4px;" onerror="this.src='/api/qr.svg'">
      </div>
      <div style="margin-top: 8px; font-size: 0.78rem; color: #00F5A0; font-weight: 700;" id="qrUrlDisplay"></div>
    </div>
  </div>

  <!-- FIXED BOTTOM NAVIGATION DOCK (All 10 Panels Below Like Screenshot) -->
  <nav class="bottom-nav-dock">
    <div class="bottom-nav-grid">
      <button type="button" class="nav-tab-btn active" id="nav-btn-songbook" onclick="switchWebTab('songbook')">
        <span class="nav-ico">🎵</span>
        <span class="nav-lbl">Songbook</span>
      </button>
      <button type="button" class="nav-tab-btn" id="nav-btn-queue" onclick="switchWebTab('queue')">
        <span class="nav-ico">📋</span>
        <span class="nav-lbl">Queue</span>
        <span class="nav-badge-count" id="navQueueBadge" style="display:none;">0</span>
      </button>
      <button type="button" class="nav-tab-btn" id="nav-btn-dj" onclick="switchWebTab('dj')">
        <span class="nav-ico">🎛️</span>
        <span class="nav-lbl">DJ Deck</span>
      </button>
      <button type="button" class="nav-tab-btn" id="nav-btn-games" onclick="switchWebTab('games')">
        <span class="nav-ico">🎮</span>
        <span class="nav-lbl">Party Games</span>
      </button>
      <button type="button" class="nav-tab-btn" id="nav-btn-lyrics" onclick="switchWebTab('lyrics')">
        <span class="nav-ico">🎤</span>
        <span class="nav-lbl">Lyrics</span>
      </button>
      <button type="button" class="nav-tab-btn" id="nav-btn-numpad" onclick="switchWebTab('numpad')">
        <span class="nav-ico">🔢</span>
        <span class="nav-lbl">Numpad</span>
      </button>
      <button type="button" class="nav-tab-btn" id="nav-btn-reactions" onclick="switchWebTab('reactions')">
        <span class="nav-ico">🎉</span>
        <span class="nav-lbl">Reactions</span>
      </button>
      <button type="button" class="nav-tab-btn" id="nav-btn-greetings" onclick="switchWebTab('greetings')">
        <span class="nav-ico">💌</span>
        <span class="nav-lbl">Greetings</span>
      </button>
      <button type="button" class="nav-tab-btn" id="nav-btn-fame" onclick="switchWebTab('fame')">
        <span class="nav-ico">🏆</span>
        <span class="nav-lbl">Hall of Fame</span>
      </button>
      <button type="button" class="nav-tab-btn" id="nav-btn-admin" onclick="switchWebTab('admin')">
        <span class="nav-ico" id="navAdminIcon">👤</span>
        <span class="nav-lbl" id="navAdminLabel">Guest/Admin</span>
      </button>
      <button type="button" class="nav-tab-btn" id="nav-btn-qr" onclick="switchWebTab('qr')">
        <span class="nav-ico">📱</span>
        <span class="nav-lbl">Share QR</span>
      </button>
    </div>
  </nav>

  <!-- HOST ADMIN POPUP MODAL OVERLAY (Top-Level so it pops up cleanly from anywhere) -->
  <div class="modal-overlay" id="adminModal" onclick="if(event.target===this) closeAdminModal()">
    <div class="modal-card" style="max-width:360px; border:1.5px solid #FFD700;">
      <div class="modal-header" style="background:linear-gradient(90deg, #1F1808, #131A2C); border-bottom:1px solid #FFD700;">
        <h2 style="color:#FFD700;"><span>👑</span> Host Admin Login</h2>
        <button class="btn-close" onclick="closeAdminModal()">✕</button>
      </div>
      <div class="modal-body" style="padding:16px;">
        <div id="adminModalLoginSection">
          <div style="font-size:0.80rem; color:#8F9CAE; margin-bottom:10px; line-height:1.4;">
            Enter the Host Admin password to unlock Master Volume, Priority RSV, Skip, Stop, and Queue Management.
          </div>
          <input type="password" class="search-input" id="adminModalPasswordInput" placeholder="Enter Host Password (BosSingAdmin)" style="border-color:#FFD700;" onkeydown="if(event.key==='Enter') submitAdminPassword()">
          <button type="button" class="btn-save-profile" style="background:linear-gradient(135deg, #FFD700, #FF9100);" onclick="submitAdminPassword()">👑 UNLOCK HOST CONTROL</button>
        </div>
        <div id="adminModalActiveSection" style="display:none; text-align:center; padding:8px 0;">
          <div style="font-size:1.1rem; font-weight:800; color:#FFD700; margin-bottom:6px;">👑 Host Admin Active</div>
          <div style="font-size:0.80rem; color:#8F9CAE; margin-bottom:14px;">You have full Host Admin privileges on this phone.</div>
          <button type="button" class="btn-q-action clear" style="width:100%; padding:10px;" onclick="logoutAdmin()">Log Out to Guest Mode</button>
        </div>
      </div>
    </div>
  </div>

  <!-- PHASE 45: 📺 TRUE FULL-SCREEN LIVE STAGE LYRICS / MOBILE TELEPROMPTER -->
  <div class="teleprompter-fullscreen" id="lyricsModal">
    <!-- Top Header Bar -->
    <div class="teleprompter-header-bar" style="background: linear-gradient(90deg, #0D1627, #0A1B17); border-bottom: 2px solid #00F5A0; padding: 10px 16px; display: flex; align-items: center; justify-content: space-between; flex-shrink: 0; box-shadow: 0 4px 16px rgba(0, 245, 160, 0.2);">
      <div style="display: flex; align-items: center; gap: 10px; min-width: 0; flex: 1;">
        <div style="width: 34px; height: 34px; border-radius: 50%; background: rgba(0, 245, 160, 0.2); border: 1.5px solid #00F5A0; display: flex; align-items: center; justify-content: center; font-size: 1.1rem; flex-shrink: 0;">
          📺
        </div>
        <div style="min-width: 0; flex: 1;">
          <div class="teleprompter-header-title" id="teleprompterSongTitle" style="font-size: 1.02rem; font-weight: 800; color: #00F5A0; letter-spacing: 0.3px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap;">
            LIVE STAGE LYRICS
          </div>
          <div id="teleprompterArtist" style="font-size: 0.76rem; color: #8F9CAE; overflow: hidden; text-overflow: ellipsis; white-space: nowrap;">
            Personal Confidence Monitor
          </div>
        </div>
      </div>
      <div style="display:flex; align-items:center; gap:6px; flex-shrink: 0;">
        <button type="button" id="btnTeleprompterLayout" onclick="toggleTeleprompterLayout()" style="background:#132035; border:1px solid #00F5FF; color:#00F5FF; padding:6px 9px; border-radius:8px; font-size:0.75rem; font-weight:700; cursor:pointer;" title="Switch 2-Line Stage / Rolling">
          📺 2-LINE
        </button>
        <button type="button" id="btnWakeLock" onclick="toggleWakeLock()" style="background:#132820; border:1px solid #00F5A0; color:#00F5A0; padding:6px 9px; border-radius:8px; font-size:0.75rem; font-weight:700; cursor:pointer;" title="Keep screen awake">
          💡 AWAKE: ON
        </button>
        <button type="button" onclick="closeLyricsModal()" style="background:#1F293D; border:1px solid #33425E; color:#FFF; padding:6px 11px; border-radius:8px; font-size:0.82rem; font-weight:700; cursor:pointer;">✕ EXIT</button>
      </div>
    </div>

    <!-- Teleprompter Dual Viewport (2-Line Stage in Landscape / Rolling in Portrait) -->
    <div id="teleprompterContainer" style="flex: 1; display: flex; flex-direction: column; width: 100%; height: 100%; overflow: hidden; position: relative;">
      
      <!-- Landscape 2-Line Alternating Ping-Pong Stage (WYSIWYG TV Mirror) -->
      <div class="teleprompter-two-line-stage" id="teleprompterTwoLineStage" style="display:none;">
        <div class="videoke-slot" id="slotTopContainer">
          <div class="videoke-lyric-box" id="slotTopBox">
            <span class="videoke-base-layer" id="slotTopBase"></span>
            <span class="videoke-sweep-layer" id="slotTopSweep"></span>
          </div>
        </div>
        <div class="videoke-slot" id="slotBottomContainer">
          <div class="videoke-lyric-box" id="slotBottomBox">
            <span class="videoke-base-layer" id="slotBottomBase"></span>
            <span class="videoke-sweep-layer" id="slotBottomSweep"></span>
          </div>
        </div>
      </div>

      <!-- Portrait Multi-Line Rolling Stage -->
      <div class="teleprompter-rolling-stage" id="teleprompterRollingStage">
        <div class="rolling-content" id="teleprompterContent">
          <div style="color: #8F9CAE; font-size: 1rem; padding: 40px 10px; line-height: 1.5;">
            🎵 Select or play a song on the TV to stream live synchronized lyrics here!
          </div>
        </div>
      </div>

    </div>

    <!-- Bottom Docked Transport Controls Bar -->
    <div class="teleprompter-footer-bar" style="display:flex; justify-content:space-between; align-items:center; padding:9px 16px; border-top:1px solid #1E2E3D; background:#0A0F1D; flex-shrink: 0;">
      <div style="display:flex; align-items:center; gap:8px;">
        <button type="button" onclick="sendControl('prev')" style="background:#161D2E; border:1px solid #334155; color:#E2E8F0; padding:7px 13px; border-radius:8px; font-weight:700; font-size:0.80rem; cursor:pointer;" title="Restart Song">⏮ RESTART</button>
        <button type="button" onclick="sendControl('play_pause')" style="background:#00F5A0; border:none; color:#0A0E17; padding:7px 16px; border-radius:8px; font-weight:800; font-size:0.82rem; cursor:pointer;">⏯ PLAY/PAUSE</button>
        <button type="button" onclick="sendControl('stop')" style="background:#E53935; border:none; color:#FFF; padding:7px 13px; border-radius:8px; font-weight:700; font-size:0.80rem; cursor:pointer;">⏹ STOP</button>
      </div>
      <button type="button" onclick="closeLyricsModal()" style="background:#202B3D; border:1px solid #3A4D6B; color:#E2E8F0; padding:7px 16px; border-radius:8px; font-weight:700; font-size:0.82rem; cursor:pointer;">
        🚪 EXIT
      </button>
    </div>
  </div>

  <div class="toast" id="toast">Notice</div>
"""

private const val HTML_PART2_A = """
  <script>
    let dialBuffer = '';
    let searchTimeout = null;
    let dialLookupTimeout = null;
    let currentQueueData = [];
    let currentServerStatus = null;
    let selectedAvatar = '🎤';
    let previousSingerName = '';
    let previousSingerAvatar = '🎤';

    let isLyricsModalOpen = false;
    let currentLyricsData = null;
    let lastLyricsSongTitle = '';
    let currentActiveLyricIndex = -1;
    let wakeLock = null;
    let lastServerSyncTime = 0;
    let lastServerPositionMs = 0;
    let isPlayerActive = false;
    let currentStageHighlightColor = '#00F5FF';
    let teleprompterLayoutMode = 'auto';
    let lyricsAnimFrameId = null;
    let lyricsFastPollTimer = null;

    const searchClientCache = new Map();

    let currentWebTab = 'songbook';
    let currentSongbookFilter = 'all';
    let lastRenderedSongsList = [];

    function getFavoriteSet() {
      try {
        const raw = localStorage.getItem('bossing_fav_songs');
        return raw ? new Set(JSON.parse(raw)) : new Set();
      } catch (e) {
        return new Set();
      }
    }

    function toggleWebFav(num, ev) {
      if (ev) ev.stopPropagation();
      triggerHaptic();
      const favs = getFavoriteSet();
      const n = Number(num);
      if (favs.has(n)) {
        favs.delete(n);
      } else {
        favs.add(n);
      }
      try {
        localStorage.setItem('bossing_fav_songs', JSON.stringify(Array.from(favs)));
      } catch (e) {}
      renderSongs(lastRenderedSongsList);
    }

    function setSongbookFilter(mode) {
      currentSongbookFilter = mode;
      const btnAll = document.getElementById('btnFilterAllSongs');
      const btnFav = document.getElementById('btnFilterFavSongs');
      if (btnAll) btnAll.classList.toggle('active', mode === 'all');
      if (btnFav) btnFav.classList.toggle('active', mode === 'favs');
      renderSongs(lastRenderedSongsList);
    }

    function switchWebTab(tabId) {
      triggerHaptic();
      currentWebTab = tabId;
      const panels = document.querySelectorAll('.web-tab-panel');
      panels.forEach(p => {
        if (p.id === 'panel-' + tabId) {
          p.classList.add('active-panel');
        } else {
          p.classList.remove('active-panel');
        }
      });
      const btns = document.querySelectorAll('.nav-tab-btn');
      btns.forEach(b => {
        if (b.id === 'nav-btn-' + tabId) {
          b.classList.add('active');
          try {
            b.scrollIntoView({ behavior: 'smooth', block: 'nearest', inline: 'center' });
          } catch (e) {}
        } else {
          b.classList.remove('active');
        }
      });
      if (tabId === 'songbook') {
        if (initialSongsCache && initialSongsCache.length > 0) {
          renderSongs(initialSongsCache);
        } else {
          fetchInitialModalSongs();
        }
      } else if (tabId === 'queue') {
        updateStatus();
      } else if (tabId === 'fame') {
        loadLeaderboardData();
      } else if (tabId === 'qr') {
        const shareUrl = window.location.origin + '/?qr=1';
        const qrDisp = document.getElementById('qrUrlDisplay');
        if (qrDisp) qrDisp.innerText = shareUrl;
      } else if (tabId === 'lyrics') {
        startLyricsAnimationLoop();
        fetchLyrics();
      } else if (tabId === 'games') {
        initPartyGamesHub();
      } else if (tabId === 'admin') {
        const loginSec = document.getElementById('adminLoginSection');
        const activeSec = document.getElementById('adminActiveSection');
        if (loginSec && activeSec) {
          loginSec.style.display = isAdmin ? 'none' : 'block';
          activeSec.style.display = isAdmin ? 'block' : 'none';
        }
      }
      window.scrollTo({ top: 0, behavior: 'smooth' });
    }

    let isAdmin = false;
    let adminKey = sessionStorage.getItem('bossing_admin_key') || '';
    let activeServerSessionId = '';

    function setOverlay(id, isVisible) {
      const el = document.getElementById(id);
      if (!el) return;
      el.style.display = isVisible ? 'flex' : 'none';
      el.style.pointerEvents = isVisible ? 'auto' : 'none';
    }

    function setConnectionStatus(state, pingMs) {
      const dot = document.getElementById('statusDot');
      const text = document.getElementById('statusText');
      if (!dot || !text) return;
      if (state === 'connected' || state === true) {
        dot.className = 'status-dot connected';
        text.innerText = (pingMs !== undefined && pingMs !== null && pingMs >= 0) ? (pingMs + 'ms') : 'Online';
        text.style.color = '#00F5A0';
      } else if (state === 'reconnecting') {
        dot.className = 'status-dot reconnecting';
        text.innerText = 'Sync...';
        text.style.color = '#FFD700';
      } else {
        dot.className = 'status-dot disconnected';
        text.innerText = 'Offline';
        text.style.color = '#FF1744';
      }
    }

    function forceReconnect() {
      triggerHaptic();
      setConnectionStatus('reconnecting');
      failedPolls = 0;
      setOverlay('appOfflineOverlay', false);
      updateStatus(true);
      showToast('🔄 Re-syncing with TV...');
    }

    function triggerHaptic() {
      try {
        if (typeof navigator !== 'undefined' && navigator.vibrate) {
          navigator.vibrate(25);
        }
      } catch(e) {}
    }

    function showToast(msg) {
      triggerHaptic();
      const t = document.getElementById('toast');
      t.innerText = msg;
      t.classList.add('show');
      setTimeout(() => t.classList.remove('show'), 1500);
    }

    /* HOST ADMIN MODE AUTH & STATE */
    async function checkAdminToken(key) {
      if (!key) return false;
      try {
        const res = await fetch('/api/admin/verify', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ key: key })
        });
        const data = await res.json();
        if (data.success && data.sessionId) {
          activeServerSessionId = data.sessionId;
        }
        return data.success === true;
      } catch (e) {
        return false;
      }
    }

    async function initAdminMode() {
      const urlParams = new URLSearchParams(window.location.search);
      const isLoginPrompt = urlParams.get('admin_login') === '1' || urlParams.get('mode') === 'admin' || urlParams.has('admin_login');
      adminKey = sessionStorage.getItem('bossing_admin_key') || '';
      // Remove any persistent localStorage key to ensure clean logout on app restart/offline
      localStorage.removeItem('bossing_admin_key');

      if (adminKey) {
        const ok = await checkAdminToken(adminKey);
        if (ok) {
          setAdminState(true);
        } else {
          logoutAdmin(false);
        }
      } else {
        setAdminState(false);
      }

      if (isLoginPrompt && !isAdmin) {
        setTimeout(openAdminModal, 300);
      }
    }

    function setAdminState(active) {
      isAdmin = active;
      const roleBadge = document.getElementById('roleBadge');
      const roleIcon = document.getElementById('roleIcon');
      const roleText = document.getElementById('roleText');
      const volBar = document.getElementById('adminVolumeBar');
      const qActions = document.getElementById('adminQueueActions');

      if (roleBadge && roleIcon && roleText) {
        if (isAdmin) {
          roleBadge.className = 'role-badge admin top-pill-badge';
          roleIcon.innerText = '👑';
          roleText.innerText = 'ADMIN';
        } else {
          roleBadge.className = 'role-badge guest top-pill-badge';
          roleIcon.innerText = '👤';
          roleText.innerText = 'GUEST';
        }
      }
      const navAdminIcon = document.getElementById('navAdminIcon');
      const navAdminLabel = document.getElementById('navAdminLabel');
      if (navAdminIcon) navAdminIcon.innerText = isAdmin ? '👑' : '👤';
      if (navAdminLabel) navAdminLabel.innerText = isAdmin ? 'Host Admin' : 'Guest/Admin';
      const loginSec = document.getElementById('adminLoginSection');
      const activeSec = document.getElementById('adminActiveSection');
      if (loginSec && activeSec) {
        loginSec.style.display = isAdmin ? 'none' : 'block';
        activeSec.style.display = isAdmin ? 'block' : 'none';
      }
      const mLoginSec = document.getElementById('adminModalLoginSection');
      const mActiveSec = document.getElementById('adminModalActiveSection');
      if (mLoginSec && mActiveSec) {
        mLoginSec.style.display = isAdmin ? 'none' : 'block';
        mActiveSec.style.display = isAdmin ? 'block' : 'none';
      }
      if (volBar) volBar.style.display = isAdmin ? 'block' : 'none';
      if (qActions) qActions.style.display = isAdmin ? 'flex' : 'none';
      updateRemoteLockState();
      const partyGamesLink = document.getElementById('partyGamesLink');
      if (partyGamesLink) partyGamesLink.style.display = 'inline-block';
      const btnPriority = document.getElementById('btnPriorityRsv');
      if (btnPriority) {
        if (isAdmin) {
          btnPriority.innerHTML = '<span class="btn-ico">⏩</span> Priority RSV';
          btnPriority.title = 'Priority Reserve (Front of Queue)';
          btnPriority.style.opacity = '1.0';
        } else {
          btnPriority.innerHTML = '<span class="btn-ico">🔒</span> Priority RSV';
          btnPriority.title = 'Host Admin required for Priority RSV';
          btnPriority.style.opacity = '0.85';
        }
      }
    }

    function openAdminModal() {
      switchWebTab('admin');
      const loginSec = document.getElementById('adminLoginSection');
      const activeSec = document.getElementById('adminActiveSection');
      const mLoginSec = document.getElementById('adminModalLoginSection');
      const mActiveSec = document.getElementById('adminModalActiveSection');
      if (isAdmin) {
        if (loginSec) loginSec.style.display = 'none';
        if (activeSec) activeSec.style.display = 'block';
        if (mLoginSec) mLoginSec.style.display = 'none';
        if (mActiveSec) mActiveSec.style.display = 'block';
      } else {
        if (loginSec) loginSec.style.display = 'block';
        if (activeSec) activeSec.style.display = 'none';
        if (mLoginSec) mLoginSec.style.display = 'block';
        if (mActiveSec) mActiveSec.style.display = 'none';
        const mInp = document.getElementById('adminModalPasswordInput');
        const inp = document.getElementById('adminPasswordInput');
        if (mInp) mInp.value = '';
        if (inp) inp.value = '';
        setTimeout(() => {
          if (mInp) mInp.focus();
          else if (inp) inp.focus();
        }, 150);
      }
      const mod = document.getElementById('adminModal');
      if (mod) mod.classList.add('open');
    }

    function closeAdminModal() {
      const mod = document.getElementById('adminModal');
      if (mod) mod.classList.remove('open');
    }

    async function submitAdminPassword() {
      const mInp = document.getElementById('adminModalPasswordInput');
      const inp = document.getElementById('adminPasswordInput');
      const pass = ((mInp && mInp.value.trim()) ? mInp.value.trim() : (inp ? inp.value.trim() : ''));
      if (!pass) {
        showToast('Please enter password');
        return;
      }
      try {
        const res = await fetch('/api/admin/verify', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ password: pass })
        });
        const data = await res.json();
        if (data.success) {
          adminKey = pass;
          activeServerSessionId = data.sessionId || '';
          sessionStorage.setItem('bossing_admin_key', adminKey);
          localStorage.removeItem('bossing_admin_key');
          setAdminState(true);
          closeAdminModal();
          showToast('👑 Host Admin Access Granted!');
          updateStatus();
        } else {
          showToast('❌ ' + (data.message || 'Incorrect Password'));
        }
      } catch (e) {
        showToast('Verification failed');
      }
    }

    function logoutAdmin(showToastMsg = true, message = 'Switched to Guest Mode') {
      isAdmin = false;
      adminKey = '';
      activeServerSessionId = '';
      sessionStorage.removeItem('bossing_admin_key');
      localStorage.removeItem('bossing_admin_key');
      setAdminState(false);
      closeAdminModal();
      if (showToastMsg) {
        showToast(message);
      }
      updateStatus();
    }

    let volumeDebounce = null;
    function onVolumeSlider(val) {
      document.getElementById('volPercent').innerText = val + '%';
      clearTimeout(volumeDebounce);
      volumeDebounce = setTimeout(() => {
        const frac = parseInt(val, 10) / 100.0;
        sendAction('vol_set:' + frac);
      }, 100);
    }

    function changeVolume(delta) {
      if (delta > 0) sendAction('vol_up');
      else sendAction('vol_down');
    }

    function toggleMute() {
      sendAction('vol_mute');
    }

    /* SINGER PROFILE & FORCED CHECK-IN HANDLING (SESSION-ONLY / NO STALE RECOVERY) */
    function getStoredSingerName() {
      try {
        const storedSess = sessionStorage.getItem('bossing_singer_session_id');
        if (activeServerSessionId && storedSess && storedSess !== activeServerSessionId) {
          clearStoredSingerProfile();
          return '';
        }
        return (sessionStorage.getItem('bossing_singer_name') || window._singerName || '').trim();
      } catch (e) {
        return window._singerName || '';
      }
    }

    function getStoredSingerAvatar() {
      try {
        const storedSess = sessionStorage.getItem('bossing_singer_session_id');
        if (activeServerSessionId && storedSess && storedSess !== activeServerSessionId) {
          return '🎤';
        }
        return sessionStorage.getItem('bossing_singer_avatar') || window._singerAvatar || '🎤';
      } catch (e) {
        return '🎤';
      }
    }

    function setStoredSingerProfile(name, avatar) {
      try {
        sessionStorage.setItem('bossing_singer_name', name);
        sessionStorage.setItem('bossing_singer_avatar', avatar);
        if (activeServerSessionId) {
          sessionStorage.setItem('bossing_singer_session_id', activeServerSessionId);
        }
        // Wipe legacy persistent localStorage so stale names never leak across browser restarts
        localStorage.removeItem('bossing_singer_name');
        localStorage.removeItem('bossing_singer_avatar');
        localStorage.removeItem('bossing_singer_session_id');
        localStorage.removeItem('bossing_checked_in_sent');
      } catch (e) {}
      window._singerName = name;
      window._singerAvatar = avatar;
      updateSingerBadge();
    }

    function clearStoredSingerProfile() {
      try {
        sessionStorage.removeItem('bossing_singer_name');
        sessionStorage.removeItem('bossing_singer_avatar');
        sessionStorage.removeItem('bossing_singer_session_id');
        sessionStorage.removeItem('bossing_checked_in_sent');
        localStorage.removeItem('bossing_singer_name');
        localStorage.removeItem('bossing_singer_avatar');
        localStorage.removeItem('bossing_singer_session_id');
        localStorage.removeItem('bossing_checked_in_sent');
      } catch (e) {}
      window._singerName = '';
      window._singerAvatar = '🎤';
      previousSingerName = '';
      previousSingerAvatar = '🎤';
      const inlineInput = document.getElementById('inlineSingerInput');
      if (inlineInput) {
        inlineInput.value = '';
        inlineInput.placeholder = 'Your Name (Type to unlock)';
      }
      updateSingerBadge();
    }

    let pendingSongAction = null;

    function getFullSingerTag() {
      const name = getStoredSingerName();
      if (!name) return '';
      const av = getStoredSingerAvatar();
      return (name.startsWith(av) || /^\p{Extended_Pictographic}/u.test(name)) ? name : (av + ' ' + name);
    }

    function isSingerRegistered() {
      if (isAdmin) return true;
      const name = getStoredSingerName();
      return name.length > 0;
    }

    function requireSingerProfile(actionToResume) {
      if (!isSingerRegistered()) {
        if (actionToResume) pendingSongAction = actionToResume;
        showToast('🎤 Please type your name above & tap SAVE to unlock your remote!');
        const input = document.getElementById('inlineSingerInput');
        if (input) input.focus();
        return false;
      }
      return true;
    }

    function updateRemoteLockState() {
      const isForeground = !currentServerStatus || currentServerStatus.isAppForeground !== false;
      const isUnlocked = isSingerRegistered() && isForeground;
      const lockEls = document.querySelectorAll('.requires-singer-profile');
      lockEls.forEach(el => {
        if (isUnlocked) {
          el.classList.remove('locked');
          el.style.opacity = '1.0';
          el.style.filter = 'none';
        } else {
          el.classList.add('locked');
          el.style.opacity = '0.38';
          el.style.filter = 'grayscale(0.6)';
        }
      });
      const lockBanner = document.getElementById('keypadLockBanner');
      if (lockBanner) {
        lockBanner.style.display = isUnlocked ? 'none' : 'flex';
      }
    }

    function openSingerModal(isForced) {
      const currentName = getStoredSingerName();
      const currentAvatar = getStoredSingerAvatar();
      if (currentName) {
        previousSingerName = currentName;
        previousSingerAvatar = currentAvatar;
      }
      const input = document.getElementById('inputSingerName');
      input.value = currentName;
      input.placeholder = 'e.g. Mike, Queen Diva, Bossing...';
      selectAvatar(currentAvatar);

      const titleEl = document.getElementById('singerModalTitle');
      const subtitleEl = document.getElementById('singerModalSubtitle');
      const saveBtn = document.getElementById('btnSaveSingerProfile');
      const closeBtn = document.getElementById('btnModalClose');
      const cancelBtn = document.getElementById('btnCancelProfile');

      if (!currentName) {
        if (titleEl) titleEl.innerHTML = '<span style="font-size:1.2rem;">🎤</span> Party Singer Check-In';
        if (subtitleEl) subtitleEl.innerHTML = 'Enter your name or stage alias to join the <strong>Party Battle</strong>! 🏆';
        if (saveBtn) saveBtn.innerText = "LET'S SING & BATTLE! 🏆";
        if (closeBtn) closeBtn.style.display = 'block';
        if (cancelBtn) cancelBtn.style.display = 'block';
      } else {
        if (titleEl) titleEl.innerHTML = '<span style="font-size:1.2rem;">✏️</span> Edit Singer Profile';
        if (subtitleEl) subtitleEl.innerHTML = 'Need to fix a typo or update your avatar? Edit your singer profile below:';
        if (saveBtn) saveBtn.innerText = 'SAVE PROFILE 💾';
        if (closeBtn) closeBtn.style.display = 'block';
        if (cancelBtn) cancelBtn.style.display = 'block';
      }

      document.getElementById('singerModal').classList.add('open');
      const errEl = document.getElementById('singerNameError');
      if (errEl) errEl.style.display = 'none';
      setTimeout(() => {
        input.focus();
        if (input.value) {
          try { input.select(); } catch (e) {}
        }
      }, 150);
    }

    function cancelSingerModal() {
      document.getElementById('singerModal').classList.remove('open');
    }

    function closeSingerModal() {
      cancelSingerModal();
    }

    function selectAvatar(av) {
      selectedAvatar = av;
      const btns = document.querySelectorAll('#avatarGrid .btn-avatar');
      btns.forEach(b => {
        if (b.innerText === av) {
          b.classList.add('selected');
        } else {
          b.classList.remove('selected');
        }
      });
    }

    function executePendingSongAction() {
      if (!pendingSongAction) return;
      const act = pendingSongAction;
      pendingSongAction = null;
      if (act.type === 'reserve') {
        reserveSong(act.songNumber, act.isFirst);
      } else if (act.type === 'play') {
        playDirectSong(act.songNumber);
      }
    }

    function isNameTaken(newName, myCurrentName) {
      return false; // Allow users to freely register, update, or claim their singer name
    }
"""

private const val HTML_PART2_B = """
    let isSavingProfile = false;

    function onSingerInputChanged() {
      const btn = document.getElementById('btnSaveSingerInline');
      if (btn) {
        btn.disabled = false;
        btn.style.opacity = '1.0';
        btn.style.background = 'linear-gradient(135deg, #FFD700, #FF9100)';
        btn.style.color = '#080B12';
        btn.style.cursor = 'pointer';
        btn.style.padding = '5px 10px';
        btn.style.fontSize = '0.75rem';
        btn.innerHTML = '✏️ SAVE';
      }
    }

    function setSaveButtonSaved() {
      const btn = document.getElementById('btnSaveSingerInline');
      if (btn) {
        btn.disabled = true;
        btn.style.opacity = '0.6';
        btn.style.background = '#1F293D';
        btn.style.color = '#00F5A0';
        btn.style.cursor = 'default';
        btn.style.padding = '5px 8px';
        btn.style.fontSize = '0.72rem';
        btn.innerHTML = '✅';
      }
    }

    async function saveSingerFromInline() {
      if (isSavingProfile) return;
      const input = document.getElementById('inlineSingerInput');
      const name = (input ? input.value : '').trim();
      if (!name) {
        showToast('Please type a name first!');
        if (input) input.focus();
        return;
      }
      if (currentServerStatus && currentServerStatus.isAppForeground === false) {
        showToast('⚠️ TV App is closed or in background');
        return;
      }
      const oldNameToSend = previousSingerName || getStoredSingerName() || name;
      isSavingProfile = true;
      const saveBtn = document.getElementById('btnSaveSingerInline');
      if (saveBtn) {
        saveBtn.disabled = true;
        saveBtn.innerHTML = '⏳ SAVING...';
      }
      const ok = await sendCheckInApi(name, selectedAvatar, false, oldNameToSend);
      isSavingProfile = false;
      if (ok) {
        setStoredSingerProfile(name, selectedAvatar);
        previousSingerName = name;
        showToast('🎉 Welcome ' + name + '! Remote Unlocked!');
        setSaveButtonSaved();
        updateSingerBadge();
        executePendingSongAction();
      } else {
        if (saveBtn) {
          saveBtn.disabled = false;
          saveBtn.innerHTML = '✏️ RETRY';
          saveBtn.style.background = '#FF5252';
          saveBtn.style.color = '#FFF';
        }
      }
    }

    async function saveSingerProfile() {
      if (isSavingProfile) return;
      if (currentServerStatus && currentServerStatus.isAppForeground === false) {
        showToast('⚠️ TV App is closed or in background');
        return;
      }
      const nameInput = document.getElementById('inputSingerName');
      const errEl = document.getElementById('singerNameError');
      let name = nameInput ? nameInput.value.trim() : '';
      if (!name) {
        name = 'Guest ' + Math.floor(100 + Math.random() * 900);
      }
      const currentStored = previousSingerName || getStoredSingerName() || name;
      isSavingProfile = true;
      const ok = await sendCheckInApi(name, selectedAvatar, false, currentStored);
      isSavingProfile = false;
      if (ok) {
        setStoredSingerProfile(name, selectedAvatar);
        if (errEl) errEl.style.display = 'none';
        previousSingerName = name;
        previousSingerAvatar = selectedAvatar;
        const inlineInput = document.getElementById('inlineSingerInput');
        if (inlineInput) inlineInput.value = name;
        updateSingerBadge();
        const modal = document.getElementById('singerModal');
        if (modal) modal.classList.remove('open');
        showToast('Welcome, ' + selectedAvatar + ' ' + name + '! 🎤');
        executePendingSongAction();
      }
    }

    function logoutSingerProfile() {
      const name = getStoredSingerName();
      if (name) {
        sendAction('remove_singer:' + name);
      }
      clearStoredSingerProfile();
      try {
        fetch('/api/status?singer=', { cache: 'no-store' });
      } catch (e) {}
      showToast('🚪 Logged out! Name wiped out & remote locked.');
    }

    function updateSingerBadge() {
      const name = getStoredSingerName();
      const inlineInput = document.getElementById('inlineSingerInput');
      const saveBtn = document.getElementById('btnSaveSingerInline');
      const logoutBtn = document.getElementById('btnLogoutSingerInline');

      if (name) {
        if (inlineInput) inlineInput.value = name;
        if (saveBtn) {
          saveBtn.disabled = true;
          saveBtn.style.opacity = '0.6';
          saveBtn.style.background = '#1F293D';
          saveBtn.style.color = '#00F5A0';
          saveBtn.style.cursor = 'default';
          saveBtn.style.padding = '5px 8px';
          saveBtn.style.fontSize = '0.72rem';
          saveBtn.innerHTML = '✅';
        }
        if (logoutBtn) {
          logoutBtn.style.display = 'inline-block';
          logoutBtn.style.padding = '5px 7px';
          logoutBtn.style.fontSize = '0.72rem';
          logoutBtn.innerHTML = '🚪 Exit';
        }
      } else {
        if (inlineInput) {
          inlineInput.value = '';
          inlineInput.placeholder = 'Your Name (Type to unlock)';
        }
        if (saveBtn) {
          saveBtn.disabled = false;
          saveBtn.style.opacity = '1.0';
          saveBtn.style.background = 'linear-gradient(135deg, #FFD700, #FF9100)';
          saveBtn.style.color = '#080B12';
          saveBtn.style.cursor = 'pointer';
          saveBtn.style.padding = '5px 10px';
          saveBtn.style.fontSize = '0.75rem';
          saveBtn.innerHTML = '✏️ SAVE';
        }
        if (logoutBtn) logoutBtn.style.display = 'none';
      }
      updateRemoteLockState();
    }

    function initSingerProfile() {
      try {
        localStorage.removeItem('bossing_singer_name');
        localStorage.removeItem('bossing_singer_avatar');
      } catch (e) {}
      updateSingerBadge();
      preloadSongbookCache();
      const urlParams = new URLSearchParams(window.location.search);
      const isQrScan = urlParams.get('qr') === '1';
      if (isQrScan) {
        try {
          const cleanUrl = window.location.pathname;
          window.history.replaceState({}, document.title, cleanUrl);
        } catch (e) {}
      }
    }

    // Ensure modal stays closed and badge stays up to date on browser Back/Forward (BFCache)
    window.addEventListener('pageshow', () => {
      if (getStoredSingerName()) {
        const modal = document.getElementById('singerModal');
        if (modal) modal.classList.remove('open');
        updateSingerBadge();
      }
    });

    function openQrModal() {
      switchWebTab('qr');
      const mod = document.getElementById('qrModal');
      if (mod) mod.classList.add('open');
      const shareUrl = window.location.origin + '/?qr=1';
      const qrDisp = document.getElementById('qrUrlDisplay');
      if (qrDisp) qrDisp.innerText = shareUrl;
    }

    function closeQrModal() {
      const mod = document.getElementById('qrModal');
      if (mod) mod.classList.remove('open');
    }

    function openGuestRosterModal() {
      document.getElementById('guestRosterModal').classList.add('open');
      updateStatus();
    }

    function closeGuestRosterModal() {
      document.getElementById('guestRosterModal').classList.remove('open');
    }

    let initialSongsCache = null;
    let initialLoadingInProgress = false;

    async function preloadSongbookCache() {
      if (initialSongsCache && initialSongsCache.length > 0) return;
      try {
        const res = await fetch('/api/songs?q=&limit=50&_t=' + Date.now(), { cache: 'no-store' });
        if (res.ok) {
          const list = await res.json();
          if (list && list.length > 0) {
            initialSongsCache = list;
            if (currentWebTab === 'songbook') {
              renderSongs(initialSongsCache);
            }
          }
        }
      } catch (e) {}
    }

    function openSearchModal() {
      switchWebTab('songbook');
      const mod = document.getElementById('searchModal');
      if (mod) mod.classList.add('open');
      const box = document.getElementById('searchBox');
      if (box) {
        box.value = '';
      }
      if (initialSongsCache && initialSongsCache.length > 0) {
        renderSongs(initialSongsCache);
      } else {
        fetchInitialModalSongs();
      }
    }

    let modalSearchReqId = 0;
    let modalAbortController = null;

    async function fetchInitialModalSongs() {
      if (initialSongsCache && initialSongsCache.length > 0) {
        renderSongs(initialSongsCache);
        return;
      }
      if (initialLoadingInProgress) return;
      initialLoadingInProgress = true;

      const container = document.getElementById('songList');
      if (container) {
        container.innerHTML = '<div style="text-align:center; color:#8F9CAE; padding:16px;">Loading songs...</div>';
      }
      try {
        const res = await fetch('/api/songs?q=&limit=50&_t=' + Date.now(), { cache: 'no-store' });
        if (!res.ok) throw new Error('HTTP ' + res.status);
        const songs = await res.json();
        initialLoadingInProgress = false;
        if (songs && songs.length > 0) {
          initialSongsCache = songs;
        }
        renderSongs(songs);
      } catch (e) {
        initialLoadingInProgress = false;
        if (container) {
          container.innerHTML = '<div style="text-align:center; color:#FFB300; padding:16px;">Failed to load songs. <button onclick="fetchInitialModalSongs()" style="background:#00E5FF; color:#080B12; border:none; padding:5px 12px; border-radius:6px; font-weight:700; cursor:pointer; margin-left:6px;">Retry</button></div>';
        }
      }
    }

    function closeSearchModal() {
      const mod = document.getElementById('searchModal');
      if (mod) mod.classList.remove('open');
    }

    function openQueueModal() {
      switchWebTab('queue');
      const mod = document.getElementById('queueModal');
      if (mod) mod.classList.add('open');
      updateStatus();
    }

    function closeQueueModal() {
      const mod = document.getElementById('queueModal');
      if (mod) mod.classList.remove('open');
    }

    function escapeHtml(str) {
      if (!str) return '';
      return String(str)
        .split('&').join('&amp;')
        .split('<').join('&lt;')
        .split('>').join('&gt;')
        .split('"').join('&quot;')
        .split("'").join('&#039;');
    }

    async function openLeaderboard() {
      switchWebTab('fame');
      await loadLeaderboardData();
    }

    async function loadLeaderboardData() {
      const mod = document.getElementById('leaderboardModal');
      if (mod) mod.classList.add('open');
      const listEl = document.getElementById('leaderboardList');
      listEl.innerHTML = '<div style="color:#8F9CAE; text-align:center; padding:16px;">Loading Hall of Fame...</div>';
      try {
        const res = await fetch('/api/leaderboard?_t=' + Date.now(), { cache: 'no-store' });
        if (!res.ok) throw new Error();
        const data = await res.json();
        if (!data || data.length === 0) {
          listEl.innerHTML = '<div style="color:#8F9CAE; text-align:center; padding:24px 16px; font-size:0.85rem; line-height:1.5;">No party battle scores recorded yet.<br>Sing a song to claim your spot in the Hall of Fame!</div>';
          return;
        }

        const top3 = data.slice(0, 3);
        const runnersUp = data.slice(3, 10);

        const first = top3.find(e => e.rank === 1);
        const second = top3.find(e => e.rank === 2);
        const third = top3.find(e => e.rank === 3);

        function renderPodiumCard(entry, rank, rankText, icon, isFirst) {
          if (!entry) {
            return '<div class="podium-card ' + (isFirst ? 'first' : rank === 2 ? 'second' : 'third') + '" style="visibility:hidden;"></div>';
          }
          return '<div class="podium-card ' + (isFirst ? 'first' : rank === 2 ? 'second' : 'third') + '">' +
            '<div class="podium-icon">' + icon + '</div>' +
            '<div class="podium-rank">' + rankText + '</div>' +
            '<div class="podium-name" title="' + escapeHtml(entry.singerName) + '">' + escapeHtml(entry.singerName) + '</div>' +
            '<div class="podium-badge">' + entry.score + ' PTS</div>' +
            '<div class="podium-song" title="' + escapeHtml(entry.songTitle) + '">' + escapeHtml(entry.songTitle) + '</div>' +
          '</div>';
        }

        let html = '<div class="podium-container">';
        html += renderPodiumCard(second, 2, '2ND PLACE', '🥈', false);
        html += renderPodiumCard(first, 1, '1ST PLACE', '👑', true);
        html += renderPodiumCard(third, 3, '3RD PLACE', '🥉', false);
        html += '</div>';

        if (runnersUp.length > 0) {
          html += '<div style="font-size:0.72rem; font-weight:800; color:#00E5FF; letter-spacing:0.8px; margin:10px 0 6px 2px; text-transform:uppercase;">Runners-Up (Ranks 4 - 10)</div>';
          html += '<div style="display:flex; flex-direction:column; gap:6px;">';
          runnersUp.forEach(item => {
            html += '<div style="background:#141724; border:1px solid rgba(255,255,255,0.08); border-radius:10px; padding:8px 12px; display:flex; align-items:center; gap:10px;">' +
              '<div style="width:26px; height:26px; border-radius:50%; background:rgba(0,229,255,0.15); border:1px solid #00E5FF; color:#00E5FF; font-weight:800; font-size:0.75rem; display:flex; align-items:center; justify-content:center;">' +
                item.rank +
              '</div>' +
              '<div style="flex:1; min-width:0;">' +
                '<div style="font-weight:700; color:#FFF; font-size:0.85rem; overflow:hidden; text-overflow:ellipsis; white-space:nowrap;">' + escapeHtml(item.singerName) + '</div>' +
                '<div style="font-size:0.72rem; color:#8F9CAE; overflow:hidden; text-overflow:ellipsis; white-space:nowrap;">' + escapeHtml(item.songTitle) + (item.songArtist ? ' - ' + escapeHtml(item.songArtist) : '') + '</div>' +
              '</div>' +
              '<div style="font-weight:800; color:#00E5FF; font-size:0.95rem; white-space:nowrap;">' + item.score + ' <span style="font-size:0.65rem;">PTS</span></div>' +
            '</div>';
          });
          html += '</div>';
        }

        listEl.innerHTML = html;
      } catch(e) {
        listEl.innerHTML = '<div style="color:#FF1744; text-align:center; padding:16px;">Failed to load Hall of Fame.</div>';
      }
    }

    async function requestWakeLock() {
      try {
        if ('wakeLock' in navigator) {
          wakeLock = await navigator.wakeLock.request('screen');
          updateWakeLockBtn(true);
        }
      } catch (e) {
        updateWakeLockBtn(false);
      }
    }

    function releaseWakeLock() {
      if (wakeLock) {
        wakeLock.release().catch(e => {});
        wakeLock = null;
        updateWakeLockBtn(false);
      }
    }

    function updateWakeLockBtn(active) {
      const btn = document.getElementById('btnWakeLock');
      if (btn) {
        btn.innerHTML = active ? '💡 AWAKE: ON' : '💡 AWAKE: OFF';
        btn.style.color = active ? '#00F5A0' : '#8F9CAE';
        btn.style.borderColor = active ? '#00F5A0' : '#334155';
        btn.style.background = active ? '#132820' : '#161D2E';
      }
    }

    function toggleWakeLock() {
      if (wakeLock) {
        releaseWakeLock();
      } else {
        requestWakeLock();
      }
    }

    function toggleTeleprompterLayout() {
      if (teleprompterLayoutMode === 'auto') {
        const isLandscape = window.innerWidth > window.innerHeight;
        teleprompterLayoutMode = isLandscape ? 'rolling' : '2line';
      } else if (teleprompterLayoutMode === '2line') {
        teleprompterLayoutMode = 'rolling';
      } else {
        teleprompterLayoutMode = 'auto';
      }
      updateTeleprompterLayoutVisibility();
      triggerHaptic();
    }

    function updateTeleprompterLayoutVisibility() {
      const isLandscape = window.innerWidth > window.innerHeight;
      const useTwoLine = (teleprompterLayoutMode === '2line') || (teleprompterLayoutMode === 'auto' && isLandscape);
      const twoLineStage = document.getElementById('teleprompterTwoLineStage');
      const rollingStage = document.getElementById('teleprompterRollingStage');
      const layoutBtn = document.getElementById('btnTeleprompterLayout');

      if (twoLineStage) twoLineStage.style.display = useTwoLine ? 'flex' : 'none';
      if (rollingStage) rollingStage.style.display = useTwoLine ? 'none' : 'flex';

      if (layoutBtn) {
        if (teleprompterLayoutMode === 'auto') {
          layoutBtn.innerText = useTwoLine ? '📺 2-LINE' : '📜 ROLLING';
          layoutBtn.title = 'Current: Auto (' + (useTwoLine ? '2-Line Stage' : 'Rolling') + ') - Tap to toggle';
        } else if (teleprompterLayoutMode === '2line') {
          layoutBtn.innerText = '📺 2-LINE (LOCK)';
          layoutBtn.title = 'Locked: 2-Line Stage - Tap to toggle';
        } else {
          layoutBtn.innerText = '📜 ROLLING (LOCK)';
          layoutBtn.title = 'Locked: Rolling Waterfall - Tap to toggle';
        }
      }
    }

    window.addEventListener('resize', () => {
      if (isLyricsModalOpen) updateTeleprompterLayoutVisibility();
    });
    window.addEventListener('orientationchange', () => {
      setTimeout(() => { if (isLyricsModalOpen) updateTeleprompterLayoutVisibility(); }, 100);
    });

    async function openLyricsModal() {
      isLyricsModalOpen = true;
      const modal = document.getElementById('lyricsModal');
      if (modal) modal.classList.add('open');
      document.body.style.overflow = 'hidden';
      requestWakeLock();
      try {
        if (document.documentElement.requestFullscreen) {
          document.documentElement.requestFullscreen().catch(() => {});
        } else if (document.documentElement.webkitRequestFullscreen) {
          document.documentElement.webkitRequestFullscreen().catch(() => {});
        }
      } catch (e) {}

      updateTeleprompterLayoutVisibility();

      if (lyricsFastPollTimer) clearInterval(lyricsFastPollTimer);
      lyricsFastPollTimer = setInterval(updateStatus, 400);

      startLyricsAnimationLoop();
      await fetchLyrics();
      updateStatus();
    }

    function closeLyricsModal() {
      isLyricsModalOpen = false;
      const modal = document.getElementById('lyricsModal');
      if (modal) modal.classList.remove('open');
      document.body.style.overflow = '';
      releaseWakeLock();

      if (lyricsFastPollTimer) {
        clearInterval(lyricsFastPollTimer);
        lyricsFastPollTimer = null;
      }
      if (currentWebTab !== 'lyrics') {
        stopLyricsAnimationLoop();
      }

      try {
        if (document.exitFullscreen && document.fullscreenElement) {
          document.exitFullscreen().catch(() => {});
        } else if (document.webkitExitFullscreen && document.webkitFullscreenElement) {
          document.webkitExitFullscreen().catch(() => {});
        }
      } catch (e) {}
    }

    async function fetchLyrics() {
      try {
        const res = await fetch('/api/lyrics?_t=' + Date.now(), { cache: 'no-store' });
        if (!res.ok) return;
        const data = await res.json();
        currentLyricsData = data;
        lastLyricsSongTitle = data.title || '';
        if (data.highlightColorHex) currentStageHighlightColor = data.highlightColorHex;
        if (data.currentPositionMs !== undefined) {
          lastServerPositionMs = Number(data.currentPositionMs);
          lastServerSyncTime = performance.now();
        }
        renderTeleprompterLines(data);
      } catch (e) {
        console.warn('Failed to fetch lyrics:', e);
      }
    }

    function getLineHighlightColor(line) {
      if (!line) return currentStageHighlightColor || '#00F5FF';
      const text = (line.text || '').trim().toLowerCase();
      if (text.startsWith('1:') || text.startsWith('p1:') || text.startsWith('s1:') || text.startsWith('🔴')) {
        return '#00F5FF';
      }
      if (text.startsWith('2:') || text.startsWith('p2:') || text.startsWith('s2:') || text.startsWith('🔵')) {
        return '#FF1744';
      }
      if (text.startsWith('both:') || text.startsWith('duet:') || text.startsWith('together:') || text.startsWith('all:')) {
        return '#FFD700';
      }
      return currentStageHighlightColor || '#00F5FF';
    }

    function computeCharProgress(line, effectivePos) {
      if (!line) return { progress: 0, percent: 0 };
      const text = line.text || '';
      const charCount = text.length;
      if (charCount === 0) return { progress: 0, percent: 0 };
      if (effectivePos < line.timeMs) return { progress: 0, percent: 0 };
      if (effectivePos >= line.timeMs + line.durMs) return { progress: charCount, percent: 100 };

      if (line.syllables && line.syllables.length > 0) {
        let progress = 0;
        let prevEndChar = 0;
        let prevEndMs = line.timeMs;
        let matched = false;

        for (let i = 0; i < line.syllables.length; i++) {
          const syl = line.syllables[i];
          const sStartChar = text.indexOf(syl.text, prevEndChar);
          const startChar = sStartChar >= 0 ? sStartChar : prevEndChar;
          const sEndChar = Math.min(charCount, startChar + syl.text.length);

          if (startChar > prevEndChar && effectivePos < syl.startMs) {
            if (effectivePos >= prevEndMs) {
              const gapDuration = Math.max(1, syl.startMs - prevEndMs);
              const gapFraction = Math.max(0, Math.min(1, (effectivePos - prevEndMs) / gapDuration));
              progress = prevEndChar + gapFraction * (startChar - prevEndChar);
              matched = true;
              break;
            }
          }

          if (effectivePos < syl.startMs) {
            matched = true;
            break;
          } else if (effectivePos >= syl.startMs + syl.durMs) {
            progress = sEndChar;
            prevEndChar = sEndChar;
            prevEndMs = syl.startMs + syl.durMs;
          } else {
            const sylDur = Math.max(1, syl.durMs);
            const frac = Math.max(0, Math.min(1, (effectivePos - syl.startMs) / sylDur));
            progress = startChar + frac * (sEndChar - startChar);
            matched = true;
            break;
          }
        }
        if (!matched && effectivePos >= line.timeMs) progress = charCount;
        const clamped = Math.max(0, Math.min(charCount, progress));
        return { progress: clamped, percent: (clamped / charCount) * 100 };
      } else {
        const dur = Math.max(1, line.durMs);
        const frac = Math.max(0, Math.min(1, (effectivePos - line.timeMs) / dur));
        const clamped = Math.max(0, Math.min(charCount, frac * charCount));
        return { progress: clamped, percent: (clamped / charCount) * 100 };
      }
    }

    function resolveAlternatingLyrics(lines, activeIndex) {
      if (!lines || lines.length === 0) {
        return { slot1Line: null, isSlot1Active: false, slot2Line: null, isSlot2Active: false };
      }
      const clampedIndex = Math.max(0, Math.min(lines.length - 1, activeIndex));
      const isTopActive = (clampedIndex % 2 === 0);

      let slot1Line, slot2Line, isSlot1Active, isSlot2Active;
      if (isTopActive) {
        slot1Line = lines[clampedIndex] || null;
        slot2Line = lines[clampedIndex + 1] || null;
        isSlot1Active = true;
        isSlot2Active = false;
      } else {
        slot1Line = lines[clampedIndex + 1] || null;
        slot2Line = lines[clampedIndex] || null;
        isSlot1Active = false;
        isSlot2Active = true;
      }

      return {
        slot1Line: slot1Line,
        isSlot1Active: isSlot1Active,
        slot2Line: slot2Line,
        isSlot2Active: isSlot2Active
      };
    }

    function renderTeleprompterLines(data) {
      const titleEl = document.getElementById('teleprompterSongTitle');
      const artistEl = document.getElementById('teleprompterArtist');
      const contentEl = document.getElementById('teleprompterContent');
      if (!contentEl) return;

      if (titleEl) titleEl.innerText = data.title || 'SELECT A SONG';
      if (artistEl) artistEl.innerText = (data.artist && data.artist.trim()) ? ('Artist: ' + data.artist) : 'Personal Confidence Monitor';
      const inlineSub = document.getElementById('inlineLyricsSongSubtitle');
      if (inlineSub) {
        inlineSub.innerText = (data.title && data.title !== 'Select a Song')
          ? (data.title + (data.artist ? ' • ' + data.artist : ''))
          : 'Synced Live Pocket Stage';
      }

      if (!data.hasLyrics || !data.lines || data.lines.length === 0) {
        contentEl.innerHTML = '<div style="color: #8F9CAE; font-size: 0.95rem; padding: 48px 12px; line-height: 1.5;">' +
          '🎵 ' + (data.title && data.title !== 'Select a Song' ? ('Playing: <b>' + escapeHtml(data.title) + '</b><br><span style="font-size:0.8rem; opacity:0.8;">(Instrumental / No synced lyrics available for this song)</span>') : 'Select or play a song on the TV to stream live synchronized lyrics here!') +
          '</div>';

        const s1Base = document.getElementById('slotTopBase');
        const s1Sweep = document.getElementById('slotTopSweep');
        const s2Base = document.getElementById('slotBottomBase');
        const s2Sweep = document.getElementById('slotBottomSweep');
        if (s1Base) s1Base.innerText = 'SELECT A SONG';
        if (s1Sweep) { s1Sweep.innerText = 'SELECT A SONG'; s1Sweep.style.clipPath = 'inset(0 100% 0 0)'; }
        if (s2Base) s2Base.innerText = '🎵 BOSSSING KARAOKE PLAYER';
        if (s2Sweep) { s2Sweep.innerText = '🎵 BOSSSING KARAOKE PLAYER'; s2Sweep.style.clipPath = 'inset(0 100% 0 0)'; }

        const inL1 = document.getElementById('inlineLyricLine1');
        const inSw1 = document.getElementById('inlineLyricSweep1');
        const inL2 = document.getElementById('inlineLyricLine2');
        const inSw2 = document.getElementById('inlineLyricSweep2');
        const emptyTop = (data.title && data.title !== 'Select a Song') ? data.title : '♪ SELECT A SONG ♪';
        const emptyBot = (data.title && data.title !== 'Select a Song') ? '🎵 Instrumental / Playing on TV' : 'Lyrics sync automatically while singing';
        if (inL1) inL1.innerText = emptyTop;
        if (inSw1) { inSw1.innerText = emptyTop; inSw1.style.clipPath = 'inset(0 100% 0 0)'; }
        if (inL2) inL2.innerText = emptyBot;
        if (inSw2) { inSw2.innerText = emptyBot; inSw2.style.clipPath = 'inset(0 100% 0 0)'; }
        return;
      }

      const linesHtml = data.lines.map((l, idx) => {
        return '<div id="teleprompter-line-' + idx + '" class="videoke-lyric-box ' + (idx === 0 ? 'current' : 'upcoming') + '" onclick="sendControl(\'seek_line_' + idx + '\')">' +
          '<span class="videoke-base-layer">' + escapeHtml(l.text) + '</span>' +
          '<span class="videoke-sweep-layer" id="teleprompter-sweep-' + idx + '">' + escapeHtml(l.text) + '</span>' +
        '</div>';
      }).join('');

      contentEl.innerHTML = linesHtml;
      currentActiveLyricIndex = -1;
      renderKaraokeFrame(lastServerPositionMs || 0);
    }

    let lastActiveLineIndex = -1;
    let lastRenderedSlot1Text = '';
    let lastRenderedSlot2Text = '';

    function renderKaraokeFrame(currentPosMs) {
      if (!currentLyricsData || !currentLyricsData.lines || currentLyricsData.lines.length === 0) return;
      const lines = currentLyricsData.lines;
      const effectivePos = currentPosMs + 80;

      let activeIdx = -1;
      for (let i = 0; i < lines.length; i++) {
        const l = lines[i];
        const lStart = l.timeMs;
        const lEnd = l.timeMs + l.durMs;
        if (effectivePos >= lStart && effectivePos <= lEnd) {
          activeIdx = i;
          break;
        } else if (effectivePos < lStart) {
          if (i === 0) {
            activeIdx = 0;
          } else {
            const gap = lStart - effectivePos;
            activeIdx = (gap <= 2200) ? i : (i - 1);
          }
          break;
        }
      }
      if (activeIdx === -1 && lines.length > 0 && effectivePos >= lines[lines.length - 1].timeMs) {
        activeIdx = lines.length - 1;
      }
      if (activeIdx < 0) activeIdx = 0;

      const altInline = resolveAlternatingLyrics(lines, activeIdx);
      const inlineL1 = document.getElementById('inlineLyricLine1');
      const inlineSw1 = document.getElementById('inlineLyricSweep1');
      const inlineL2 = document.getElementById('inlineLyricLine2');
      const inlineSw2 = document.getElementById('inlineLyricSweep2');
      const inText1 = altInline.slot1Line ? (altInline.slot1Line.text || '') : '';
      const inText2 = altInline.slot2Line ? (altInline.slot2Line.text || '') : '';

      if (inlineL1 && inlineL1.innerText !== inText1) {
        inlineL1.innerText = inText1;
        if (inlineSw1) inlineSw1.innerText = inText1;
      }
      if (inlineL2 && inlineL2.innerText !== inText2) {
        inlineL2.innerText = inText2;
        if (inlineSw2) inlineSw2.innerText = inText2;
      }
      if (altInline.isSlot1Active && altInline.slot1Line && inlineSw1) {
        const prog1 = computeCharProgress(altInline.slot1Line, effectivePos);
        const col1 = getLineHighlightColor(altInline.slot1Line);
        inlineSw1.style.color = col1;
        inlineSw1.style.filter = 'drop-shadow(0 0 10px ' + col1 + ')';
        inlineSw1.style.clipPath = 'inset(0 ' + (100 - prog1.percent).toFixed(1) + '% 0 0)';
      } else if (inlineSw1) {
        inlineSw1.style.clipPath = 'inset(0 100% 0 0)';
      }
      if (altInline.isSlot2Active && altInline.slot2Line && inlineSw2) {
        const prog2 = computeCharProgress(altInline.slot2Line, effectivePos);
        const col2 = getLineHighlightColor(altInline.slot2Line);
        inlineSw2.style.color = col2;
        inlineSw2.style.filter = 'drop-shadow(0 0 10px ' + col2 + ')';
        inlineSw2.style.clipPath = 'inset(0 ' + (100 - prog2.percent).toFixed(1) + '% 0 0)';
      } else if (inlineSw2) {
        inlineSw2.style.clipPath = 'inset(0 100% 0 0)';
      }

      const isLandscape = window.innerWidth > window.innerHeight;
      const useTwoLine = (teleprompterLayoutMode === '2line') || (teleprompterLayoutMode === 'auto' && isLandscape);

      if (useTwoLine) {
        const altState = resolveAlternatingLyrics(lines, activeIdx);
        const s1Container = document.getElementById('slotTopContainer');
        const s1Base = document.getElementById('slotTopBase');
        const s1Sweep = document.getElementById('slotTopSweep');
        const s2Container = document.getElementById('slotBottomContainer');
        const s2Base = document.getElementById('slotBottomBase');
        const s2Sweep = document.getElementById('slotBottomSweep');

        const s1Text = altState.slot1Line ? altState.slot1Line.text : '';
        const s2Text = altState.slot2Line ? altState.slot2Line.text : '';

        if (s1Base && lastRenderedSlot1Text !== s1Text) {
          s1Base.innerText = s1Text;
          if (s1Sweep) s1Sweep.innerText = s1Text;
          lastRenderedSlot1Text = s1Text;
        }
        if (s2Base && lastRenderedSlot2Text !== s2Text) {
          s2Base.innerText = s2Text;
          if (s2Sweep) s2Sweep.innerText = s2Text;
          lastRenderedSlot2Text = s2Text;
        }

        if (altState.isSlot1Active && altState.slot1Line) {
          const prog = computeCharProgress(altState.slot1Line, effectivePos);
          const color = getLineHighlightColor(altState.slot1Line);
          if (s1Sweep) {
            s1Sweep.style.color = color;
            s1Sweep.style.filter = 'drop-shadow(0 0 12px ' + color + ')';
            s1Sweep.style.clipPath = 'inset(0 ' + (100 - prog.percent).toFixed(1) + '% 0 0)';
          }
          if (s1Container) { s1Container.classList.add('active'); s1Container.classList.remove('inactive'); }
        } else {
          if (s1Sweep) s1Sweep.style.clipPath = 'inset(0 100% 0 0)';
          if (s1Container) { s1Container.classList.remove('active'); s1Container.classList.add('inactive'); }
        }

        if (altState.isSlot2Active && altState.slot2Line) {
          const prog = computeCharProgress(altState.slot2Line, effectivePos);
          const color = getLineHighlightColor(altState.slot2Line);
          if (s2Sweep) {
            s2Sweep.style.color = color;
            s2Sweep.style.filter = 'drop-shadow(0 0 12px ' + color + ')';
            s2Sweep.style.clipPath = 'inset(0 ' + (100 - prog.percent).toFixed(1) + '% 0 0)';
          }
          if (s2Container) { s2Container.classList.add('active'); s2Container.classList.remove('inactive'); }
        } else {
          if (s2Sweep) s2Sweep.style.clipPath = 'inset(0 100% 0 0)';
          if (s2Container) { s2Container.classList.remove('active'); s2Container.classList.add('inactive'); }
        }

      } else {
        const activeLine = lines[activeIdx];
        if (activeLine) {
          const prog = computeCharProgress(activeLine, effectivePos);
          const sweepEl = document.getElementById('teleprompter-sweep-' + activeIdx);
          const color = getLineHighlightColor(activeLine);
          if (sweepEl) {
            sweepEl.style.color = color;
            sweepEl.style.filter = 'drop-shadow(0 0 12px ' + color + ')';
            sweepEl.style.clipPath = 'inset(0 ' + (100 - prog.percent).toFixed(1) + '% 0 0)';
          }
        }

        if (activeIdx !== lastActiveLineIndex) {
          syncTeleprompterActiveIndex(activeIdx);
          lastActiveLineIndex = activeIdx;
        }
      }
    }

    function syncTeleprompterActiveIndex(newActiveIdx) {
      if (!currentLyricsData || !currentLyricsData.lines || currentLyricsData.lines.length === 0) return;
      currentActiveLyricIndex = newActiveIdx;
      const total = currentLyricsData.lines.length;

      for (let i = 0; i < total; i++) {
        const el = document.getElementById('teleprompter-line-' + i);
        if (!el) continue;

        el.className = 'videoke-lyric-box teleprompter-line';
        if (i < newActiveIdx) {
          el.classList.add('past');
          const sweep = document.getElementById('teleprompter-sweep-' + i);
          if (sweep) sweep.style.clipPath = 'inset(0 0% 0 0)';
        } else if (i === newActiveIdx) {
          el.classList.add('current');
        } else if (i === newActiveIdx + 1) {
          el.classList.add('upcoming');
          const sweep = document.getElementById('teleprompter-sweep-' + i);
          if (sweep) sweep.style.clipPath = 'inset(0 100% 0 0)';
        } else {
          el.classList.add('future');
          const sweep = document.getElementById('teleprompter-sweep-' + i);
          if (sweep) sweep.style.clipPath = 'inset(0 100% 0 0)';
        }
      }

      const activeEl = document.getElementById('teleprompter-line-' + newActiveIdx);
      const container = document.getElementById('teleprompterRollingStage');
      if (activeEl && container) {
        const elTop = activeEl.offsetTop - container.offsetTop;
        const scrollTarget = elTop - (container.clientHeight / 2) + (activeEl.clientHeight / 2);
        container.scrollTo({
          top: Math.max(0, scrollTarget),
          behavior: 'smooth'
        });
      }
    }

    function startLyricsAnimationLoop() {
      if (lyricsAnimFrameId) cancelAnimationFrame(lyricsAnimFrameId);
      function tick() {
        if (isLyricsModalOpen || currentWebTab === 'lyrics') {
          if (isPlayerActive && currentLyricsData && currentLyricsData.lines && currentLyricsData.lines.length > 0) {
            const now = performance.now();
            const elapsed = Math.max(0, now - lastServerSyncTime);
            const currentPos = lastServerPositionMs + elapsed;
            renderKaraokeFrame(currentPos);
          }
          lyricsAnimFrameId = requestAnimationFrame(tick);
        } else {
          lyricsAnimFrameId = null;
        }
      }
      lyricsAnimFrameId = requestAnimationFrame(tick);
    }

    function stopLyricsAnimationLoop() {
      if (lyricsAnimFrameId) {
        cancelAnimationFrame(lyricsAnimFrameId);
        lyricsAnimFrameId = null;
      }
    }

    document.addEventListener('visibilitychange', async () => {
      if (wakeLock !== null && document.visibilityState === 'visible' && isLyricsModalOpen) {
        requestWakeLock();
      }
    });
"""

private const val HTML_PART2_C = """
    async function confirmResetLeaderboard() {
      if (!isAdmin && !adminKey) {
        showToast('🔒 Unlock Host Admin first to reset Hall of Fame!');
        openAdminModal();
        return;
      }
      if (!confirm("Are you sure you want to reset all party battle scores in the Hall of Fame?")) {
        return;
      }
      try {
        const res = await fetch('/api/leaderboard/reset', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ adminKey: adminKey })
        });
        if (res.ok) {
          openLeaderboard();
          showToast('🏆 Hall of Fame scores reset!');
        } else {
          const errData = await res.json().catch(() => ({}));
          showToast(errData.error || 'Host Admin permission required');
        }
      } catch(e) {
        showToast('Error: ' + e.message);
      }
    }

    function closeLeaderboardModal() {
      document.getElementById('leaderboardModal').classList.remove('open');
    }

    /* PHASE 26: SONG ROULETTE & MYSTERY WHEEL */
    let rouletteAudioCtx = null;
    let rouletteIsSpinning = false;
    let rouletteCurrentAngle = 0;
    let lastRouletteResult = null;

    const ROULETTE_SEGMENTS = [
      { label: 'Bossing', emoji: '👑', color: '#FF9100' },
      { label: '90s Rock', emoji: '🎸', color: '#E53935' },
      { label: 'Videoke Queen', emoji: '🎤', color: '#E040FB' },
      { label: 'OPM Love', emoji: '💖', color: '#FF4081' },
      { label: 'Party Champ', emoji: '🏆', color: '#00E5FF' },
      { label: 'Party Hits', emoji: '🕺', color: '#00E676' },
      { label: 'Karaoke Diva', emoji: '✨', color: '#FFD700' },
      { label: 'Wildcard', emoji: '🎲', color: '#7C4DFF' }
    ];

    function playRouletteTick() {
      try {
        if (!rouletteAudioCtx) {
          const AudioContext = window.AudioContext || window.webkitAudioContext;
          if (AudioContext) rouletteAudioCtx = new AudioContext();
        }
        if (rouletteAudioCtx && rouletteAudioCtx.state === 'suspended') {
          rouletteAudioCtx.resume();
        }
        if (rouletteAudioCtx) {
          const osc = rouletteAudioCtx.createOscillator();
          const gain = rouletteAudioCtx.createGain();
          osc.type = 'triangle';
          osc.frequency.setValueAtTime(700, rouletteAudioCtx.currentTime);
          osc.frequency.exponentialRampToValueAtTime(300, rouletteAudioCtx.currentTime + 0.04);
          gain.gain.setValueAtTime(0.12, rouletteAudioCtx.currentTime);
          gain.gain.exponentialRampToValueAtTime(0.001, rouletteAudioCtx.currentTime + 0.04);
          osc.connect(gain);
          gain.connect(rouletteAudioCtx.destination);
          osc.start();
          osc.stop(rouletteAudioCtx.currentTime + 0.045);
        }
      } catch(e) {}
    }

    function playRouletteCheer() {
      try {
        if (!rouletteAudioCtx) {
          const AudioContext = window.AudioContext || window.webkitAudioContext;
          if (AudioContext) rouletteAudioCtx = new AudioContext();
        }
        if (rouletteAudioCtx) {
          [523.25, 659.25, 783.99, 1046.50].forEach((freq, idx) => {
            const osc = rouletteAudioCtx.createOscillator();
            const gain = rouletteAudioCtx.createGain();
            osc.type = 'sine';
            osc.frequency.value = freq;
            const startTime = rouletteAudioCtx.currentTime + (idx * 0.1);
            gain.gain.setValueAtTime(0.18, startTime);
            gain.gain.exponentialRampToValueAtTime(0.001, startTime + 0.4);
            osc.connect(gain);
            gain.connect(rouletteAudioCtx.destination);
            osc.start(startTime);
            osc.stop(startTime + 0.45);
          });
        }
      } catch(e) {}
    }

    function drawRouletteWheel(angle) {
      const canvas = document.getElementById('rouletteWheelCanvas');
      if (!canvas) return;
      const ctx = canvas.getContext('2d');
      const width = canvas.width;
      const height = canvas.height;
      const cx = width / 2;
      const cy = height / 2;
      const radius = cx - 6;

      ctx.clearRect(0, 0, width, height);

      const numSegments = ROULETTE_SEGMENTS.length;
      const sliceAngle = (2 * Math.PI) / numSegments;

      for (let i = 0; i < numSegments; i++) {
        const seg = ROULETTE_SEGMENTS[i];
        const start = angle + (i * sliceAngle);
        const end = start + sliceAngle;

        ctx.beginPath();
        ctx.moveTo(cx, cy);
        ctx.arc(cx, cy, radius, start, end);
        ctx.closePath();
        ctx.fillStyle = seg.color;
        ctx.fill();
        ctx.strokeStyle = '#0E1320';
        ctx.lineWidth = 2.5;
        ctx.stroke();

        ctx.save();
        ctx.translate(cx, cy);
        ctx.rotate(start + sliceAngle / 2);
        ctx.textAlign = 'right';
        ctx.fillStyle = '#FFFFFF';
        ctx.font = 'bold 11px Poppins, sans-serif';
        ctx.shadowColor = 'rgba(0,0,0,0.8)';
        ctx.shadowBlur = 4;
        ctx.fillText(seg.emoji + ' ' + seg.label, radius - 16, 4);
        ctx.restore();
      }
    }

    function removeContestant(name) {
      if (!name) return;
      sendAction('remove_singer:' + name);
      const mySinger = getStoredSingerName();
      if (mySinger && (mySinger.toLowerCase() === name.toLowerCase() || name.toLowerCase().includes(mySinger.toLowerCase()))) {
        clearStoredSingerProfile();
        updateSingerBadge();
      }
      setTimeout(updateStatus, 150);
    }

    function renderRouletteContestants(singers) {
      const container = document.getElementById('rouletteContestantsList');
      if (!container) return;
      const title = document.getElementById('rouletteContestantsTitle');
      const mySinger = getStoredSingerName();
      const list = singers || [];
      const unique = Array.from(new Set(list)).slice(0, 12);
      if (title) title.innerText = '👥 ACTIVE CONTESTANTS (' + unique.length + ')';
      if (unique.length === 0) {
        container.innerHTML = '<span style="color:#8F9CAE; font-size:0.75rem; font-style:italic;">No players registered yet. Enter your name above to join!</span>';
        return;
      }
      container.innerHTML = unique.map(name => {
        const isMe = mySinger && name.toLowerCase().includes(mySinger.toLowerCase());
        const bg = isMe ? 'rgba(255, 215, 0, 0.25)' : 'rgba(255, 255, 255, 0.08)';
        const border = isMe ? '1px solid #FFD700' : '1px solid rgba(255, 255, 255, 0.15)';
        const color = isMe ? '#FFD700' : '#E2E8F0';
        return '<span style="display:inline-flex; align-items:center; gap:5px; padding:3px 8px; border-radius:10px; background:' + bg + '; border:' + border + '; color:' + color + '; font-size:0.7rem; font-weight:700;">' +
          '<span>' + escapeHtml(name) + '</span>' +
          '<span onclick="event.stopPropagation(); removeContestant(\'' + escapeHtml(name).split("'").join("\\'") + '\')" style="cursor:pointer; color:#FF5252; font-size:0.75rem; font-weight:bold; margin-left:3px;" title="Remove contestant">✕</span>' +
          '</span>';
      }).join('');
    }

    let currentWebGameMode = 'all';

    function selectWebGameMode(mode) {
      currentWebGameMode = mode;
      ['all', 'singer', 'song', 'dare', 'battle'].forEach(m => {
        const btn = document.getElementById('tabMode' + m.charAt(0).toUpperCase() + m.slice(1));
        if (btn) {
          if (m === mode) btn.classList.add('selected');
          else btn.classList.remove('selected');
        }
      });
      sendAction('open_roulette:' + mode);
      const statusText = document.getElementById('rouletteStatusText');
      const btnSpin = document.getElementById('btnSpinRoulette');
      const revealCard = document.getElementById('rouletteRevealCard');
      const singerRevealCard = document.getElementById('rouletteSingerRevealCard');
      const canvas = document.getElementById('rouletteWheelCanvas');
      const contestantsBox = document.getElementById('rouletteContestantsBox');
      if (canvas) canvas.style.display = 'block';
      if (contestantsBox) contestantsBox.style.display = 'block';
      if (btnSpin) btnSpin.style.display = 'inline-flex';
      if (revealCard) revealCard.style.display = 'none';
      if (singerRevealCard) singerRevealCard.style.display = 'none';

      const modalBody = document.querySelector('#rouletteModal .modal-body');
      if (modalBody) modalBody.scrollTop = 0;

      if (mode === 'singer') {
        if (statusText) statusText.innerText = '👤 Singer Picker: Tap SPIN to pick who sings next!';
        if (btnSpin) btnSpin.innerHTML = '<span>👤</span> SPIN FOR SINGER!';
      } else if (mode === 'song') {
        if (statusText) statusText.innerText = '🌟 BosSing Got Talent: Tap SPIN to pick a contestant & hit ❌ BUZZER / 🌟 GOLDEN BUZZER on TV!';
        if (btnSpin) btnSpin.innerHTML = '<span>🌟</span> SPIN GOT TALENT!';
      } else if (mode === 'dare') {
        if (statusText) statusText.innerText = '🍺 Tagay o Birit: Tap SPIN for a party dare or penalty shot!';
        if (btnSpin) btnSpin.innerHTML = '<span>🍺</span> SPIN FOR DARE!';
      } else if (mode === 'battle') {
        if (statusText) statusText.innerText = '🎤 Duet Battle: 2 Singers, 1 Song with 2-Color Lyric Lines & Dual Scores!';
        if (btnSpin) btnSpin.innerHTML = '<span>🎤</span> START DUET BATTLE!';
      } else {
        if (statusText) statusText.innerText = '🎰 All-In: Tap SPIN for Singer + Genre + Song + Dare!';
        if (btnSpin) btnSpin.innerHTML = '<span>🎡</span> SPIN ALL-IN!';
      }
    }

    function openRoulette() {
      const modal = document.getElementById('rouletteModal');
      if (modal) {
        modal.classList.add('open');
        selectWebGameMode(currentWebGameMode || 'all');
        drawRouletteWheel(rouletteCurrentAngle);
        renderRouletteContestants(currentServerStatus ? currentServerStatus.activeSingers : []);
        const revealCard = document.getElementById('rouletteRevealCard');
        const btnSpin = document.getElementById('btnSpinRoulette');
        if (revealCard) revealCard.style.display = 'none';
        if (btnSpin) {
          btnSpin.disabled = false;
          btnSpin.style.opacity = '1';
        }
        sendAction('open_roulette');
      }
    }

    function closeRouletteModal() {
      const modal = document.getElementById('rouletteModal');
      if (modal) modal.classList.remove('open');
      sendAction('close_roulette');
    }

    function openSongbookForWinner() {
      if (lastRouletteResult && lastRouletteResult.singer) {
        const winner = lastRouletteResult.singer;
        const nameInput = document.getElementById('inlineSingerInput');
        if (nameInput) nameInput.value = winner;
        setStoredSingerProfile(winner, '🎤');
      }
      closeRouletteModal();
      openSearchModal();
    }

    const TAGALOG_GUIDES = {
      all: [
        "1. PAANO LALAROIN: Ang Ultimate Videoke Party Challenge! Sa isang spin lang, pipiliin ng wheel ang: Singer + Mystery Genre + Surprise Song + Barkada Dare!",
        "2. TRIPLE CHALLENGE: Sino ang taya? Anong kanta? At anong dare ang kailangang gawin? Haharapin ng singer ang buong combo!",
        "3. BARKADA VOTING: Ang live audience gamit ang smartphone web remote ay pwedeng mag-cheer, mag-vote, at magbigay ng score!"
      ],
      singer: [
        "1. PAANO LALAROIN: Iikot ang wheel para pumili kung sinong registered singer ang susunod na sasabak sa mic.",
        "2. KANTA REGISTRATION: Pagkatapos pumili ng singer, malaya siyang makakapili ng anumang paboritong kanta sa Songbook Catalog.",
        "3. TIP: I-tap ang 'Pumili sa Songbook' para mabilis na ma-search at ma-reserve ang napiling kanta sa pangalan ng nanalo!"
      ],
      song: [
        "1. PAANO LALAROIN: 1 Singer ang sasabak sa stage habang ang 3 o higit pang audience gamit ang smartphone ang tatayong Celebrity Judges!",
        "2. LIVE ❌ BUZZER & 🌟 GOLDEN BUZZER: Habang kumakanta, pwedeng mag-press ng ❌ Red Buzzer ang judges kung sumasablay sa tono, o 🌟 Golden Buzzer para sa instant 100 PTS!",
        "3. JUDGES' VERDICT: Pagkatapos ng kanta, magpapakita sa TV screen ang score ng bawat judge at ang 3-YESES Final Verdict!"
      ],
      dare: [
        "1. PAANO LALAROIN: Bawat kanta ay magkakaroon ng Target Score (halimbawa: 80 PTS) at nakakatawang barkada dare o penalty shot.",
        "2. LIGTAS O PENALTY: Kapag naabot ng singer ang target score, LIGTAS siya sa penalty!",
        "3. TAGAY TIME: Kapag mababa sa target score ang nakuha, kailangang inumin ng singer ang 1 penalty shot (Tagay na Bossing) o gawin ang dare!"
      ],
      battle: [
        "1. PAANO LALAROIN: 2 Singers ang sasabak sa iisang kanta para magkasamang kumanta o magtapatan sa stage.",
        "2. 2-COLOR LYRICS: Ang mga linya sa teleprompter ay may 2 magkaibang kulay (🔴 Singer 1 = Cyan / 🔵 Singer 2 = Gold).",
        "3. DUAL SCORECARD: Pagkatapos ng kanta, magpapakita ang system ng 2 magkahiwalay na score card para malaman kung sino ang tunay na Duet Champion!"
      ]
    };

    function openHowToPlayWebModal() {
      const mode = currentWebGameMode || 'all';
      const guides = TAGALOG_GUIDES[mode] || TAGALOG_GUIDES['all'];
      const titleEl = document.getElementById('howToPlayTitle');
      const contentEl = document.getElementById('howToPlayContent');
      if (titleEl) titleEl.innerText = '❓ PAANO LARUIN (' + mode.toUpperCase() + ')';
      if (contentEl) {
        contentEl.innerHTML = guides.map(g => 
          '<div style="background:#131B2E; border:1px solid #23304A; border-radius:10px; padding:10px; margin-bottom:8px; color:#E2E8F0; font-size:0.82rem; font-weight:600; line-height:1.4;">' + escapeHtml(g) + '</div>'
        ).join('');
      }
      const modal = document.getElementById('howToPlayModal');
      if (modal) modal.classList.add('open');
    }

    function closeHowToPlayWebModal() {
      const modal = document.getElementById('howToPlayModal');
      if (modal) modal.classList.remove('open');
    }
"""

private const val HTML_PART3_A = """
    async function spinRouletteFromWeb() {
      if (rouletteIsSpinning) return;
      rouletteIsSpinning = true;

      const btnSpin = document.getElementById('btnSpinRoulette');
      const statusText = document.getElementById('rouletteStatusText');
      const revealCard = document.getElementById('rouletteRevealCard');

      if (btnSpin) {
        btnSpin.disabled = true;
        btnSpin.style.opacity = '0.6';
        btnSpin.innerHTML = '<span>⏳</span> SPINNING...';
      }
      if (statusText) statusText.innerText = '🎡 Selecting Mystery Singer & Song Challenge...';
      if (revealCard) revealCard.style.display = 'none';

      sendAction('roulette_spin');

      let result = null;
      try {
        const modeQ = encodeURIComponent(currentWebGameMode || 'all');
        const res = await fetch('/api/roulette/spin?mode=' + modeQ + '&_t=' + Date.now(), { cache: 'no-store' });
        if (res.ok) {
          result = await res.json();
        }
      } catch(e) {}

      if (!result || !result.song) {
        const fallbackSinger = (currentWebGameMode === 'battle')
          ? ((getStoredSingerName() || 'Singer 1') + ' vs Singer 2')
          : (getStoredSingerName() || 'Bossing 👑');
        result = {
          singer: fallbackSinger,
          challenge: { emoji: '🎸', title: '90s Rock / Aegis' },
          song: { number: 1001, title: 'Mystery Videoke Hit', artist: 'Popular Artist' }
        };
      }
      lastRouletteResult = result;

      const duration = 3200;
      const startTime = performance.now();
      const startAngle = rouletteCurrentAngle;
      const extraRotations = (5 + Math.floor(Math.random() * 3)) * (2 * Math.PI);
      const randomOffset = Math.random() * (2 * Math.PI);
      const totalRotation = extraRotations + randomOffset;
      let lastTickAngle = startAngle;

      function animateSpin(currentTime) {
        const elapsed = currentTime - startTime;
        const progress = Math.min(elapsed / duration, 1);
        const easeOut = 1 - Math.pow(1 - progress, 3);
        rouletteCurrentAngle = startAngle + (totalRotation * easeOut);

        drawRouletteWheel(rouletteCurrentAngle);

        const sliceAngle = (2 * Math.PI) / ROULETTE_SEGMENTS.length;
        if (Math.abs(rouletteCurrentAngle - lastTickAngle) >= sliceAngle) {
          playRouletteTick();
          lastTickAngle = rouletteCurrentAngle;
        }

        if (progress < 1) {
          requestAnimationFrame(animateSpin);
        } else {
          rouletteIsSpinning = false;
          playRouletteCheer();

          if (btnSpin) {
            btnSpin.disabled = false;
            btnSpin.style.opacity = '1.0';
            btnSpin.innerHTML = '<span>🔄</span> SPIN AGAIN!';
          }
          const singerRevealCard = document.getElementById('rouletteSingerRevealCard');
          const singerWinnerName = document.getElementById('rouletteSingerWinnerName');

          if (currentWebGameMode === 'singer' || currentWebGameMode === 'song') {
            if (statusText) statusText.innerText = (currentWebGameMode === 'song') ? '🌟 Got Talent Contestant Selected!' : '👑 Singer Selected!';
            if (singerWinnerName) singerWinnerName.innerText = '🎤 ' + (result.singer || 'Bossing');
            if (singerRevealCard) singerRevealCard.style.display = 'block';
            if (revealCard) revealCard.style.display = 'none';
          } else {
            if (statusText) statusText.innerText = '🎉 Mystery Challenge Selected!';
            if (singerRevealCard) singerRevealCard.style.display = 'none';
            if (revealCard) revealCard.style.display = 'block';

            const winnerSingerEl = document.getElementById('rouletteWinnerSinger');
            const challengeBadgeEl = document.getElementById('rouletteChallengeBadge');
            const songNumEl = document.getElementById('rouletteSongNumber');
            const songTitleEl = document.getElementById('rouletteSongTitle');
            const songArtistEl = document.getElementById('rouletteSongArtist');

            if (winnerSingerEl) winnerSingerEl.innerText = '🎤 ' + (result.singer || 'Bossing');
            if (challengeBadgeEl) challengeBadgeEl.innerText = (result.challenge?.emoji || '🎯') + ' ' + (result.challenge?.title || 'Mystery Challenge');
            if (songNumEl) songNumEl.innerText = result.song?.number ? '#' + String(result.song.number).padStart(6, '0') : '#000000';
            if (songTitleEl) songTitleEl.innerText = result.song?.title || 'Selected Song';
            if (songArtistEl) songArtistEl.innerText = result.song?.artist || 'Popular Artist';

            const dareTitleEl = document.getElementById('rouletteDareTitle');
            const darePenaltyEl = document.getElementById('rouletteDarePenalty');
            if (dareTitleEl && result.dare) {
              dareTitleEl.innerText = '🎯 TARGET: ' + (result.dare.targetScore || 80) + ' PTS • ' + (result.dare.title || 'Challenge');
            }
            if (darePenaltyEl && result.dare) {
              darePenaltyEl.innerText = result.dare.penalty || 'Below 80 pts = 1 Penalty Shot!';
            }
          }
        }
      }

      requestAnimationFrame(animateSpin);
    }

    async function reserveRouletteSong() {
      if (!lastRouletteResult || !lastRouletteResult.song) return;
      const num = lastRouletteResult.song.number;
      const singer = lastRouletteResult.singer || getStoredSingerName();
      try {
        const res = await fetch('/api/reserve', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            songNumber: num,
            isFirst: false,
            singerName: singer
          })
        });
        showToast('🎡 Reserved ' + lastRouletteResult.song.title + ' for ' + singer + '!');
        closeRouletteModal();
        updateStatus();
      } catch(e) {
        showToast('Failed to reserve song');
      }
    }

    async function playRouletteSongNow() {
      if (!lastRouletteResult || !lastRouletteResult.song) return;
      if (!isAdmin) {
        showToast('🔒 Host Admin permission required to interrupt playback');
        openAdminModal();
        return;
      }
      const num = lastRouletteResult.song.number;
      const singer = lastRouletteResult.singer || getStoredSingerName();
      try {
        await sendAction('play_song:' + num + ':' + (singer || ''));
        showToast('🎡 Playing ' + lastRouletteResult.song.title + ' for ' + singer + '!');
        closeRouletteModal();
      } catch(e) {
        showToast('Failed to play song');
      }
    }

    const voiceAudioCache = {};
    function playLocalVoice(d) {
      try {
        if (!voiceAudioCache[d]) {
          voiceAudioCache[d] = new Audio('/api/sound/n' + d + '.mp3');
        }
        const audio = voiceAudioCache[d];
        audio.currentTime = 0;
        audio.volume = 1.0;
        audio.play().catch(() => {});
      } catch(e) {}
    }

    function updateDialDisplay() {
      const elDigits = document.getElementById('dialDigits');
      const elPreview = document.getElementById('dialPreview');
      if (!dialBuffer) {
        elDigits.innerText = '000000';
        elDigits.classList.add('dim');
        elPreview.innerText = 'Enter 6-digit song number';
        elPreview.style.color = '#8F9CAE';
      } else {
        elDigits.innerText = dialBuffer.padStart(6, '0');
        elDigits.classList.remove('dim');
        lookupDialSong(dialBuffer);
      }
    }

    function pressDigit(d) {
      if (!requireSingerProfile()) return;
      if (dialBuffer.length < 6) {
        dialBuffer += d;
        updateDialDisplay();
        sendAction('digit_' + d);
        playLocalVoice(d);
      }
    }

    function pressCancel() {
      if (!requireSingerProfile()) return;
      if (dialBuffer.length > 0) {
        dialBuffer = dialBuffer.slice(0, -1);
        updateDialDisplay();
        sendAction('cancel_digit');
      }
    }

    function lookupDialSong(numStr) {
      clearTimeout(dialLookupTimeout);
      const num = parseInt(numStr, 10);
      if (isNaN(num)) return;
      dialLookupTimeout = setTimeout(async () => {
        try {
          const res = await fetch('/api/songs?q=' + encodeURIComponent(numStr) + '&limit=10');
          if (!res.ok) return;
          const songs = await res.json();
          const match = songs.find(s => s.number === num) || (songs.length > 0 && songs[0].number === num ? songs[0] : null);
          const elPreview = document.getElementById('dialPreview');
          if (match) {
            elPreview.innerText = '🎵 ' + match.title + (match.artist ? ' - ' + match.artist : '');
            elPreview.style.color = '#00F5A0';
          } else {
            elPreview.innerText = 'Song #' + numStr + ' (Not in songbook)';
            elPreview.style.color = '#FFB300';
          }
        } catch (e) {}
      }, 70);
    }

    async function commitReserve(isFirst) {
      if (isFirst && !isAdmin) {
        showToast('🔒 Host Admin access required for Priority RSV');
        openAdminModal();
        return;
      }
      if (!requireSingerProfile()) return;
      if (!dialBuffer) {
        showToast('Enter a song number first');
        return;
      }
      const num = parseInt(dialBuffer, 10);
      if (isNaN(num) || num <= 0) {
        showToast('Invalid song number');
        return;
      }
      await reserveSong(num, isFirst);
      dialBuffer = '';
      updateDialDisplay();
      sendAction('clear_dial');
    }

    async function handlePlayPauseClick() {
      if (dialBuffer) {
        const num = parseInt(dialBuffer, 10);
        if (!isNaN(num) && num > 0) {
          await playDirectSong(num);
          dialBuffer = '';
          updateDialDisplay();
          sendAction('clear_dial');
          return;
        }
      }
      sendAction('play_pause');
    }

    async function playDirectSong(songNumber) {
      if (currentServerStatus && currentServerStatus.isAppForeground === false) {
        showToast('⚠️ TV App is closed or in background');
        return;
      }
      if (!requireSingerProfile({ type: 'play', songNumber: songNumber })) return;
      const singerTag = getFullSingerTag();
      try {
        const res = await fetch('/api/control', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ action: 'play_song', songNumber: songNumber, singerName: singerTag })
        });
        if (!res.ok) throw new Error('HTTP ' + res.status);
        showToast('Playing Song #' + songNumber + (singerTag ? ' for ' + singerTag : ''));
        closeSearchModal();
        updateStatus();
      } catch (e) {
        showToast('Failed to play song');
      }
    }

    async function removeQueueItem(idx) {
      if (currentServerStatus && currentServerStatus.isAppForeground === false) {
        showToast('⚠️ TV App is closed or in background');
        return;
      }
      try {
        const res = await fetch('/api/control', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            action: 'remove_queue',
            index: idx,
            adminKey: adminKey,
            singerName: getStoredSingerName()
          })
        });
        const data = await res.json();
        if (!res.ok || data.success === false) {
          showToast(data.error || 'Failed to remove');
          return;
        }
        showToast('Removed from queue');
        updateStatus();
      } catch (e) {
        showToast('Failed to remove');
      }
    }

    async function sendAction(action) {
      if (currentServerStatus && currentServerStatus.isAppForeground === false) {
        showToast('⚠️ TV App is closed or in background');
        return;
      }
      if (!requireSingerProfile()) return;
      if (!isAdmin && (action === 'stop' || action === 'next')) {
        showToast('🔒 Host Admin required to skip or stop');
        openAdminModal();
        return;
      }
      try {
        const res = await fetch('/api/control', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            action: action,
            adminKey: adminKey,
            singerName: getStoredSingerName()
          })
        });
        const data = await res.json();
        if (!res.ok || data.success === false) {
          showToast(data.error || 'Permission Denied');
          return;
        }
        if (action === 'clear_queue') showToast('Queue Cleared');
        else if (action === 'next') showToast('Skipping to Next');
        else if (!action.startsWith('digit_') && !action.startsWith('vol_')) showToast('Command Sent');
        updateStatus();
      } catch (e) {
        if (!action.startsWith('digit_') && !action.startsWith('vol_')) showToast('Command timed out');
      }
    }

    /* PHASE 28: VOCAL BATTLE VOTING & MINIMIZE CONTROLS */
    let isBattleDeckMinimized = false;
    function toggleBattleDeckMinimize() {
      isBattleDeckMinimized = !isBattleDeckMinimized;
      const deck = document.getElementById('battleHypeDeck');
      const mini = document.getElementById('battleHypeMiniTab');
      if (deck && mini) {
        if (isBattleDeckMinimized) {
          deck.style.display = 'none';
          mini.style.display = 'block';
        } else {
          deck.style.display = 'block';
          mini.style.display = 'none';
        }
      }
    }

    async function voteBattle(team) {
      sendAction('vote_battle:' + team);
      if (team === 1) {
        spawnPhoneReaction('🩵', window.innerWidth * 0.3, window.innerHeight - 200);
        showToast('Voted for ' + (document.getElementById('btnBattleSinger1')?.innerText || 'Singer 1') + '! 🩵');
      } else {
        spawnPhoneReaction('🔴', window.innerWidth * 0.7, window.innerHeight - 200);
        showToast('Voted for ' + (document.getElementById('btnBattleSinger2')?.innerText || 'Singer 2') + '! 🔴');
      }
    }

    /* VOCAL & MIC ENGINE INTERACTIONS */
    function toggleMicDeckCollapse() {
      const body = document.getElementById('micDeckBody');
      if (body) {
        body.style.display = (body.style.display === 'none' || !body.style.display) ? 'block' : 'none';
      }
    }

    function toggleWebMic() {
      sendAction('mic_toggle');
    }

    function onMicVolumeSlider(val) {
      const vol = (parseInt(val) / 100).toFixed(2);
      const micPct = document.getElementById('micVolPercent');
      if (micPct) micPct.innerText = val + '%';
      sendAction('mic_volume:' + vol);
    }

    function onEchoSlider(val) {
      const echo = (parseInt(val) / 100).toFixed(2);
      const echoPct = document.getElementById('echoPercent');
      if (echoPct) echoPct.innerText = val + '%';
      sendAction('echo_level:' + echo);
    }

    function selectVocalPreset(presetId) {
      const presets = ['classic', 'concert', 'studio', 'cathedral', 'dry'];
      presets.forEach(p => {
        const btn = document.getElementById('preset' + p.charAt(0).toUpperCase() + p.slice(1));
        if (btn) {
          if (p === presetId) btn.classList.add('selected');
          else btn.classList.remove('selected');
        }
      });
      sendAction('vocal_preset:' + presetId);
    }

    function toggleNoiseGate() {
      sendAction('noise_gate_toggle');
    }

    function toggleTonePresence() {
      sendAction('tone_presence_toggle');
    }

    /* PHASE 24: LIVE CROWD REACTIONS */
    function spawnPhoneReaction(emoji, x, y) {
      try {
        const el = document.createElement('div');
        el.className = 'phone-flying-emoji';
        el.innerText = emoji;
        el.style.left = ((x || window.innerWidth / 2) - 18) + 'px';
        el.style.top = ((y || window.innerHeight - 130) - 20) + 'px';
        document.body.appendChild(el);
        setTimeout(() => el.remove(), 1200);
      } catch (_) {}
    }

    async function sendReaction(emoji, label, ev) {
      if (!requireSingerProfile()) return;
      if (navigator.vibrate) {
        try { navigator.vibrate(30); } catch (_) {}
      }
      const clientX = ev && ev.clientX ? ev.clientX : null;
      const clientY = ev && ev.clientY ? ev.clientY : null;
      spawnPhoneReaction(emoji, clientX, clientY);

      const sender = getStoredSingerName() || '';
      try {
        await fetch('/api/reaction', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ emoji: emoji, label: label, sender: sender })
        });
      } catch (e) {
        try {
          await fetch('/api/control', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ action: 'reaction', emoji: emoji, label: label, singerName: sender })
          });
        } catch (_) {}
      }
    }

    /* OPTION B: 🎛️ DJ SOUNDBOARD DECK TRIGGER */
    let lastSoundboardTrigger = 0;
    async function triggerSoundFx(soundId, label, ev) {
      if (!requireSingerProfile()) return;
      const now = Date.now();
      if (now - lastSoundboardTrigger < 300) return; // Anti-spam throttle
      lastSoundboardTrigger = now;

      if (navigator.vibrate) {
        try { navigator.vibrate(35); } catch (_) {}
      }

      const clientX = ev && ev.clientX ? ev.clientX : null;
      const clientY = ev && ev.clientY ? ev.clientY : null;
      let emoji = '🔊';
      if (ev && ev.currentTarget) {
        const emEl = ev.currentTarget.querySelector('.sfx-emoji');
        if (emEl && emEl.textContent) emoji = emEl.textContent.trim();
      }
      spawnPhoneReaction(emoji, clientX, clientY);

      showToast('🔊 ' + label + ' playing on TV!');

      const sender = getStoredSingerName() || '';
      try {
        await fetch('/api/soundboard', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ sound: soundId, sender: sender, label: label })
        });
      } catch (e) {
        try {
          await fetch('/api/reaction', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ emoji: emoji, label: label, sender: sender })
          });
        } catch (_) {}
      }
    }

    async function refreshSoundboardList() {
      try {
        const res = await fetch('/api/soundboard/list');
        if (!res.ok) return;
        const data = await res.json();
        if (!data.sounds || !data.sounds.length) return;
        const grid = document.getElementById('soundboardGrid');
        if (!grid) return;
        const emojiMap = {
          '2beses': '✌️', 'buseng': '👑', 'buzzer': '🚨', 'fahhh': '💨',
          'horn': '📢', 'iyot': '🤪', 'kupal': '💣', 'laugh': '😂'
        };
        grid.innerHTML = data.sounds.map(s => {
          const em = emojiMap[s.toLowerCase()] || '🔊';
          const safeHtml = escapeHtml(s);
          const safeJs = escapeHtml(s).replace(/'/g, "\\'");
          return '<button type="button" class="btn-sfx" onclick="triggerSoundFx(\'' + safeJs + '\', \'' + safeJs + '\', event)" title="' + safeHtml + '">' +
            '<span class="sfx-emoji">' + em + '</span>' +
            '<span class="sfx-label">' + safeHtml + '</span>' +
          '</button>';
        }).join('');
      } catch (_) {}
    }

    /* 🎮 PARTY GAMES ARCADE HUB & ⚔️ BATTLE DUET CONTROLLER */
    let nextDuetChipSlot = 1;

    function initPartyGamesHub() {
      const s1El = document.getElementById('duetInputSinger1');
      const s2El = document.getElementById('duetInputSinger2');
      const stored = (getStoredSingerName() || '').trim();
      if (stored.toLowerCase().includes(' vs ')) {
        const parts = stored.split(/\s+vs\s+/i);
        if (s1El && !s1El.value.trim()) s1El.value = (parts[0] || 'Player 1').trim();
        if (s2El && !s2El.value.trim()) s2El.value = (parts[1] || 'Player 2').trim();
      } else {
        if (s1El && !s1El.value.trim()) s1El.value = stored || 'Player 1';
        if (s2El && !s2El.value.trim()) s2El.value = 'Player 2';
      }
      renderDuetGuestChips();
    }

    function renderDuetGuestChips() {
      const box = document.getElementById('duetGuestQuickChips');
      if (!box) return;
      const singers = (currentServerStatus && Array.isArray(currentServerStatus.activeSingers))
        ? currentServerStatus.activeSingers
        : [];
      const cleanList = [];
      singers.forEach(raw => {
        const cleaned = String(raw || '').replace(/^🎤\s*/, '').trim();
        if (cleaned && !cleaned.toLowerCase().includes(' vs ') && !cleanList.includes(cleaned)) {
          cleanList.push(cleaned);
        }
      });
      if (cleanList.length === 0) {
        box.innerHTML = '<span style="font-size:0.65rem; color:#8F9CAE;">💡 Tip: Type any 2 player names above or tap 🎲 Random Pair!</span>';
        return;
      }
      box.innerHTML = '<span style="font-size:0.65rem; color:#8F9CAE; align-self:center;">Tap guest:</span>' +
        cleanList.slice(0, 6).map(name =>
          '<button type="button" onclick="assignGuestToDuetSlot(\'' + escapeHtml(name).replace(/'/g, "\\'") + '\')" style="background:#162035; border:1px solid #2D3F5E; color:#E2E8F0; border-radius:6px; padding:2px 7px; font-size:0.66rem !important; font-weight:700; cursor:pointer;">🎤 ' + escapeHtml(name) + '</button>'
        ).join('');
    }

    function assignGuestToDuetSlot(name) {
      triggerHaptic();
      const s1El = document.getElementById('duetInputSinger1');
      const s2El = document.getElementById('duetInputSinger2');
      if (nextDuetChipSlot === 1 && s1El) {
        s1El.value = name;
        nextDuetChipSlot = 2;
      } else if (s2El) {
        s2El.value = name;
        nextDuetChipSlot = 1;
      }
    }

    function randomizeDuetPair() {
      triggerHaptic();
      const singers = (currentServerStatus && Array.isArray(currentServerStatus.activeSingers))
        ? currentServerStatus.activeSingers.map(s => String(s || '').replace(/^🎤\s*/, '').trim()).filter(s => s && !s.toLowerCase().includes(' vs '))
        : [];
      const s1El = document.getElementById('duetInputSinger1');
      const s2El = document.getElementById('duetInputSinger2');
      if (singers.length >= 2) {
        const shuffled = [...singers].sort(() => Math.random() - 0.5);
        if (s1El) s1El.value = shuffled[0];
        if (s2El) s2El.value = shuffled[1];
      } else {
        const presets = [
          ['Team Cyan', 'Team Red'],
          ['Idol 1', 'Idol 2'],
          ['Bossing', 'Challenger'],
          ['Birit King', 'Birit Queen']
        ];
        const pick = presets[Math.floor(Math.random() * presets.length)];
        if (s1El) s1El.value = singers[0] || pick[0];
        if (s2El) s2El.value = pick[1];
      }
      showToast('🎲 Paired: ' + (s1El ? s1El.value : 'P1') + ' vs ' + (s2El ? s2El.value : 'P2'));
    }

    async function activateBattleDuetNow(goToSongbook) {
      triggerHaptic();
      const s1El = document.getElementById('duetInputSinger1');
      const s2El = document.getElementById('duetInputSinger2');
      const p1 = (s1El && s1El.value.trim()) ? s1El.value.trim() : 'Singer 1';
      const p2 = (s2El && s2El.value.trim()) ? s2El.value.trim() : 'Singer 2';
      const duetTag = p1 + ' vs ' + p2;

      const inlineInp = document.getElementById('inlineSingerInput');
      if (inlineInp) inlineInp.value = duetTag;
      setStoredSingerProfile(duetTag, '⚔️');
      updateRemoteLockState();

      const badge = document.getElementById('partyGameActiveBadge');
      if (badge) {
        badge.innerText = '⚔️ ' + duetTag;
        badge.style.borderColor = '#FFD700';
        badge.style.color = '#FFD700';
      }

      try {
        await fetch('/api/control', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            action: 'start_duet_battle:' + duetTag,
            singerName: duetTag,
            adminKey: adminKey
          })
        });
      } catch (_) {}

      showToast('⚔️ Battle Duet Active: ' + duetTag);
      updateStatus();
      if (goToSongbook) {
        switchWebTab('songbook');
      }
    }

    async function deactivateBattleDuetToSolo() {
      triggerHaptic();
      const s1El = document.getElementById('duetInputSinger1');
      const soloName = (s1El && s1El.value.trim()) ? s1El.value.trim() : 'Solo Singer';
      const inlineInp = document.getElementById('inlineSingerInput');
      if (inlineInp) inlineInp.value = soloName;
      setStoredSingerProfile(soloName, '🎤');
      updateRemoteLockState();

      const badge = document.getElementById('partyGameActiveBadge');
      if (badge) {
        badge.innerText = '🎤 SOLO MODE';
        badge.style.borderColor = '#00E5FF';
        badge.style.color = '#00E5FF';
      }

      try {
        await fetch('/api/control', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            action: 'stop_duet_battle:' + soloName,
            singerName: soloName,
            adminKey: adminKey
          })
        });
      } catch (_) {}

      showToast('🎤 Switched back to Solo Mode (' + soloName + ')');
      updateStatus();
    }

    function selectPartyGameHubTab(mode) {
      triggerHaptic();
      if (mode !== 'duet') {
        const gameNames = {
          talent: '🌟 BosSing Got Talent',
          dare: '🍺 Tagay o Birit Dare',
          roulette: '🎡 Mystery Spin'
        };
        showToast('🔒 ' + (gameNames[mode] || 'Party Game') + ' — Coming Soon in Next Release!');
        return;
      }
      const duetSec = document.getElementById('gameHubDuetSection');
      const futSec = document.getElementById('gameHubFutureSection');
      if (duetSec) duetSec.style.display = 'flex';
      if (futSec) futSec.style.display = 'none';
    }

    /* PHASE 29: LIVE TV SCREEN GREETINGS & MARQUEE DEDICATIONS */
    async function sendGreetingApi(message) {
      if (!requireSingerProfile()) return;
      if (!message || !message.trim()) {
        showToast('Please enter a greeting message');
        return;
      }
      const mySinger = getStoredSingerName();
      try {
        const res = await fetch('/api/greeting', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            message: message.trim(),
            senderName: mySinger
          })
        });
        const data = await res.json();
        if (res.ok && data.success !== false) {
          showToast('💌 Greeting sent to TV screen!');
          spawnPhoneReaction('💌');
          const inputEl = document.getElementById('greetingInput');
          if (inputEl) inputEl.value = '';
        } else {
          showToast(data.error || 'Failed to send greeting');
        }
      } catch (e) {
        showToast('Greeting request failed');
      }
"""

private const val HTML_PART3_B = """
    }

    function quickSendGreeting(presetMsg) {
      sendGreetingApi(presetMsg);
    }

    function sendCustomGreeting() {
      const inputEl = document.getElementById('greetingInput');
      if (inputEl) {
        sendGreetingApi(inputEl.value);
      }
    }

    async function sendCheckInApi(name, avatar, silentToast, oldName) {
      if (!name || !name.trim()) return false;
      try {
        const res = await fetch('/api/checkin', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            singerName: name.trim(),
            avatar: avatar || '🎤',
            oldName: (oldName || '').trim()
          })
        });
        const data = await res.json();
        if (res.ok && data.success !== false) {
          try {
            sessionStorage.setItem('bossing_checked_in_sent', name.trim());
          } catch (_) {}
          if (!silentToast) {
            showToast('👋 Checked in! Welcome message displayed on TV screen!');
            spawnPhoneReaction('👋');
          }
          updateStatus();
          return true;
        } else {
          const errMsg = data.error || 'That name is already registered! Please choose a different name.';
          if (!silentToast) {
            showToast('⚠️ ' + errMsg);
          }
          return false;
        }
      } catch (e) {
        console.warn('Check-in failed:', e);
        return false;
      }
    }

    function announceCheckIn() {
      const name = getStoredSingerName();
      const av = getStoredSingerAvatar();
      if (!name) {
        openSingerModal(true);
      } else {
        sendCheckInApi(name, av, false);
      }
    }

    let lastRatedSong = '';
    let hasRatedCurrentSong = false;
    const ratingLabels = {
      1: 'Needs Work 😬',
      2: 'Not Bad 👍',
      3: 'Good Job 🎵',
      4: 'Great! 🔥',
      5: 'LEGENDARY! 👑'
    };

    async function submitJudgeRating(stars) {
      if (hasRatedCurrentSong) {
        showToast('You already rated this song! ⭐');
        return;
      }
      hasRatedCurrentSong = true;
      if (navigator.vibrate) {
        try { navigator.vibrate([40, 50, 40]); } catch (_) {}
      }

      const starBtns = document.querySelectorAll('.btn-star');
      starBtns.forEach((btn, idx) => {
        if (idx < stars) btn.classList.add('active-star');
        btn.classList.add('voted');
      });

      const label = ratingLabels[stars] || (stars + ' Stars');
      const feedbackEl = document.getElementById('judgeFeedback');
      if (feedbackEl) {
        feedbackEl.innerHTML = '⭐ ' + stars + '/5 Stars Submitted (' + label + ') — Thanks Judge!';
        feedbackEl.style.color = '#FFD700';
      }

      const sender = getStoredSingerName() || 'Guest Judge';

      try {
        await fetch('/api/rate', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            rating: stars,
            guestName: sender
          })
        });
      } catch (e) {
        console.error('Rating failed', e);
      }

      showToast('⭐ ' + stars + ' Stars Submitted!');
      sendReaction('⭐', stars + ' Stars! (' + label + ')');
    }

    async function reserveSong(songNumber, isFirst) {
      if (currentServerStatus && currentServerStatus.isAppForeground === false) {
        showToast('⚠️ TV App is closed or in background');
        return;
      }
      if (isFirst && !isAdmin) {
        showToast('🔒 Host Admin access required for Priority RSV');
        openAdminModal();
        return;
      }
      if (!requireSingerProfile({ type: 'reserve', songNumber: songNumber, isFirst: isFirst })) return;
      const singerTag = getFullSingerTag();
      try {
        const res = await fetch('/api/reserve', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ songNumber: songNumber, isFirst: isFirst, singerName: singerTag, adminKey: adminKey })
        });
        const data = await res.json().catch(() => null);
        if (!res.ok || (data && !data.success)) {
          showToast((data && (data.error || data.message)) ? (data.error || data.message) : 'Failed to reserve');
          return;
        }
        showToast((data && data.message) ? data.message : (isFirst ? 'Priority Reserved' : 'Reserved'));
        updateStatus();
      } catch (e) {
        showToast('Failed to reserve');
      }
    }

    function onSearchInput() {
      clearTimeout(searchTimeout);
      const box = document.getElementById('searchBox');
      const q = box ? box.value.trim() : '';

      if (!q) {
        if (modalAbortController) {
          try { modalAbortController.abort(); } catch (e) {}
        }
        if (initialSongsCache && initialSongsCache.length > 0) {
          renderSongs(initialSongsCache);
        } else {
          fetchInitialModalSongs();
        }
        return;
      }

      const qLower = q.toLowerCase();
      if (searchClientCache.has(qLower) && searchClientCache.get(qLower).length > 0) {
        renderSongs(searchClientCache.get(qLower));
      }

      const container = document.getElementById('songList');
      if (!container.innerHTML || container.innerHTML.indexOf('song-card') === -1) {
        container.innerHTML = '<div style="text-align:center; color:#8F9CAE; padding:16px;">Searching...</div>';
      } else {
        container.style.opacity = '0.7';
      }

      searchTimeout = setTimeout(async () => {
        if (modalAbortController) {
          try { modalAbortController.abort(); } catch (e) {}
        }
        modalAbortController = new AbortController();
        const reqId = ++modalSearchReqId;

        try {
          const res = await fetch('/api/songs?q=' + encodeURIComponent(q) + '&limit=50&_t=' + Date.now(), { signal: modalAbortController.signal, cache: 'no-store' });
          if (!res.ok) throw new Error('HTTP ' + res.status);
          const songs = await res.json();
          if (songs && songs.length > 0) {
            searchClientCache.set(qLower, songs);
            if (searchClientCache.size > 200) {
              const firstKey = searchClientCache.keys().next().value;
              searchClientCache.delete(firstKey);
            }
          }
          if (reqId === modalSearchReqId && container) {
            container.style.opacity = '1.0';
            renderSongs(songs);
          }
        } catch (e) {
          if (reqId === modalSearchReqId && e.name !== 'AbortError' && container) {
            container.style.opacity = '1.0';
            container.innerHTML = '<div style="text-align:center; color:#FFB300; padding:16px;">Search failed, please retry</div>';
          }
        }
      }, 80);
    }

    function renderSongs(songs) {
      const container = document.getElementById('songList');
      if (!container) return;
      if (songs) {
        lastRenderedSongsList = songs;
      }
      const favs = getFavoriteSet();
      const sourceList = songs || lastRenderedSongsList || [];
      const filtered = (currentSongbookFilter === 'favs')
        ? sourceList.filter(s => favs.has(Number(s.number)))
        : sourceList;

      if (!filtered || filtered.length === 0) {
        const emptyMsg = (currentSongbookFilter === 'favs')
          ? 'No favorite songs yet. Tap 🤍 on any song to save it!'
          : 'No songs found';
        container.innerHTML = '<div style="text-align:center; color:#8F9CAE; padding:16px;">' + emptyMsg + '</div>';
        return;
      }
      let html = '';
      for (const s of filtered) {
        const isFav = favs.has(Number(s.number));
        const heartIcon = isFav ? '❤️' : '🤍';
        const numBadge = s.number ? '<span style="display:inline-block; background:#0A2E24; color:#00F5A0; border:1px solid #00F5A044; border-radius:5px; padding:1px 5px; font-family:monospace; font-size:0.72rem; font-weight:800; margin-right:5px; vertical-align:middle;">#' + String(s.number).padStart(6, '0') + '</span>' : '';
        html += '<div class="song-card" style="background:#111726; border:1px solid #222F48; border-radius:12px; padding:8px 10px; display:flex; align-items:center; gap:8px;">' +
          '<div class="song-info" style="min-width:0; flex:1;">' +
            '<div class="song-title" style="font-weight:700; font-size:0.88rem; color:#E8EDF5; line-height:1.25; word-break:break-word; white-space:normal;">' + numBadge + escapeHtml(s.title) + '</div>' +
            '<div class="song-artist" style="margin-top:2px; color:#8F9CAE; font-size:0.74rem; overflow:hidden; text-overflow:ellipsis; white-space:nowrap;">' + escapeHtml(s.artist || 'Unknown Artist') + '</div>' +
          '</div>' +
          '<div class="song-actions" style="display:flex; align-items:center; gap:4px; flex-shrink:0;">' +
            '<button type="button" class="btn-fav-heart" onclick="toggleWebFav(' + s.number + ', event)" title="Favorite" style="background:none; border:none; font-size:0.92rem; padding:3px; cursor:pointer;">' + heartIcon + '</button>' +
            '<button class="btn-play-sm" style="background:#00BFFF; color:#080B12; border:none; border-radius:7px; padding:5px 8px; font-weight:800; font-size:0.72rem !important;" onclick="playDirectSong(' + s.number + ')">▶ Sing</button>' +
            '<button class="btn-action-sm" style="background:#00E676; color:#080B12; border:none; border-radius:7px; padding:5px 8px; font-weight:800; font-size:0.72rem !important;" onclick="reserveSong(' + s.number + ', false)">+ RSV</button>' +
            '<button class="btn-first-sm" style="border-radius:7px; padding:5px 6px; font-size:0.70rem !important;" onclick="reserveSong(' + s.number + ', true)" title="Priority 1st">1st</button>' +
          '</div>' +
        '</div>';
      }
      container.innerHTML = html;
    }

    let failedPolls = 0;
    let isPollingInProgress = false;

    async function updateStatus(isManual) {
      if (document.hidden && !isManual) return;
      if (isPollingInProgress && !isManual) return;
      isPollingInProgress = true;
      const startTime = performance.now();
      const controller = new AbortController();
      const timeoutId = setTimeout(() => controller.abort(), 3500);
      try {
        const mySingerParam = encodeURIComponent(getStoredSingerName() || '');
        const res = await fetch('/api/status?singer=' + mySingerParam, { cache: 'no-store', signal: controller.signal });
        clearTimeout(timeoutId);
        if (!res.ok) throw new Error('HTTP ' + res.status);
        const data = await res.json();
        const pingMs = Math.round(performance.now() - startTime);
        failedPolls = 0;
        currentServerStatus = data;

        if (data.isAppForeground === false) {
          setConnectionStatus('disconnected');
          setOverlay('appOfflineOverlay', true);
          updateRemoteLockState();
          return;
        }

        setConnectionStatus('connected', pingMs);

        // TV session validation: if TV app restarts with a new session ID, wipe out stale guest logins and admin privileges immediately
        if (data.sessionId) {
          const storedSession = sessionStorage.getItem('bossing_singer_session_id') || sessionStorage.getItem('bossing_server_session_id');
          if ((activeServerSessionId && activeServerSessionId !== data.sessionId) || (storedSession && storedSession !== data.sessionId)) {
            clearStoredSingerProfile();
            if (isAdmin || adminKey) {
              logoutAdmin(false);
            }
            showToast('🔄 TV Session Restarted: Please register your name!');
          }
          activeServerSessionId = data.sessionId;
          try {
            sessionStorage.setItem('bossing_server_session_id', data.sessionId);
            if (getStoredSingerName()) {
              sessionStorage.setItem('bossing_singer_session_id', data.sessionId);
            }
          } catch (e) {}
        }

        renderRouletteContestants(data.activeSingers);

        if (data.guestPresence) {
          const onlineCount = data.guestPresence.filter(g => g.isOnline).length;
          const guestsText = document.getElementById('guestsCountText');
          if (guestsText) guestsText.innerText = String(onlineCount);

          const rosterList = document.getElementById('guestRosterList');
          if (rosterList) {
            if (data.guestPresence.length === 0) {
              rosterList.innerHTML = '<div style="color:#8F9CAE; text-align:center; padding:12px; font-size:0.8rem;">No connected guests yet.</div>';
            } else {
              rosterList.innerHTML = data.guestPresence.map(g => {
                const dot = g.isOnline ? '🟢' : '🔴';
                const statusText = g.isOnline ? 'Online' : 'Offline';
                const statusColor = g.isOnline ? '#00F5A0' : '#8F9CAE';
                const unregLabel = (g.isRegistered === false) ? ' <span style="font-size:0.7rem; color:#FFB300; font-weight:600;">(Unregistered)</span>' : '';
                return '<div style="display:flex; justify-content:space-between; align-items:center; background:#101524; border:1px solid #23304A; border-radius:10px; padding:8px 12px; margin-bottom:6px;">' +
                  '<div style="font-size:0.85rem; font-weight:700; color:#E8EDF5;">' + escapeHtml(g.name) + unregLabel + '</div>' +
                  '<div style="font-size:0.72rem; font-weight:700; color:' + statusColor + ';">' + dot + ' ' + statusText + '</div>' +
                '</div>';
              }).join('');
            }
          }
        }

        // Auto re-register my singer if not present in server active roster (prevent during profile rename)
        const myName = getStoredSingerName();
        if (!isSavingProfile && myName && data.activeSingers) {
          const normMy = myName.replace(/^[^a-zA-Z0-9]+/, '').replace(/[^a-zA-Z0-9]+$/, '').trim().toLowerCase();
          const found = data.activeSingers.some(s => {
            const sNorm = s.replace(/^[^a-zA-Z0-9]+/, '').replace(/[^a-zA-Z0-9]+$/, '').trim().toLowerCase();
            return sNorm === normMy;
          });
          if (!found) {
            sendCheckInApi(myName, getStoredSingerAvatar(), true, myName);
          }
        }

        document.getElementById('nowSong').innerText = data.currentSong || 'SELECT A SONG';
        const artist = (data.currentArtist && data.currentArtist.trim()) ? data.currentArtist : 'Unknown Artist';
        document.getElementById('nowArtist').innerText = 'Artist: ' + artist;

        const singerRow = document.getElementById('nowSingerRow');
        const singerSpan = document.getElementById('nowSingerName');
        if (data.currentSinger && data.currentSinger.trim().length > 0) {
          singerSpan.innerText = data.currentSinger;
          singerRow.style.display = 'block';
        } else {
          singerRow.style.display = 'none';
        }

        const keyVal = (data.currentKey > 0 ? '+' : '') + (data.currentKey || 0);
        const temVal = (data.currentTempo > 0 ? '+' : '') + (data.currentTempo || 0);
        document.getElementById('keyLabel').innerText = 'KEY: ' + keyVal;
        document.getElementById('temLabel').innerText = 'TEM: ' + temVal;

        const melBtn = document.getElementById('btnMelody');
        const mode = (data.melodyGuideMode || (data.isMelodyGuideOn ? 'FULL' : 'OFF')).toUpperCase();
        if (melBtn) {
          melBtn.innerText = 'MEL: ' + mode;
          melBtn.className = 'btn-mel mel-' + mode.toLowerCase();
        }
        const deckGuideBtn = document.getElementById('btnDeckGuide');
        if (deckGuideBtn) {
          deckGuideBtn.innerText = '🎵 Guide: ' + mode;
        }
        const progFill = document.getElementById('nowProgressFill');
        if (progFill) {
          if (data.durationMs && data.durationMs > 0 && data.currentPositionMs !== undefined) {
            const pct = Math.max(0, Math.min(100, (data.currentPositionMs / data.durationMs) * 100));
            progFill.style.width = pct.toFixed(1) + '%';
          } else {
            progFill.style.width = data.isPlaying ? '35%' : '0%';
          }
        }

        const bgvBtn = document.getElementById('btnBgv');
        if (bgvBtn && data.bgvText) {
          bgvBtn.innerHTML = '<span class="btn-ico">📹</span> ' + escapeHtml(data.bgvText);
        }

        const pIcon = document.getElementById('playIcon');
        if (pIcon) {
          pIcon.innerText = data.isPlaying ? '⏸' : '▶';
        }
"""

private const val HTML_PART3_C = """
        const recBtn = document.getElementById('btnRecord');
        const recIcon = document.getElementById('recIcon');
        const recText = document.getElementById('recText');
        if (recBtn) {
          if (data.isRecording) {
            recBtn.classList.add('recording');
            if (recIcon) recIcon.innerText = '⏹';
            if (recText) recText.innerText = 'STOP';
          } else {
            recBtn.classList.remove('recording');
            if (recIcon) recIcon.innerText = '🔴';
            if (recText) recText.innerText = 'REC';
          }
        }

        const liveLyricsBtn = document.getElementById('btnLiveLyricsBanner');
        if (liveLyricsBtn) {
          const isActivelyPlaying = data.isPlaying && data.isSongActive;
          liveLyricsBtn.style.display = isActivelyPlaying ? 'inline-flex' : 'none';
        }

        if (data.currentPositionMs !== undefined) {
          lastServerPositionMs = Number(data.currentPositionMs);
          lastServerSyncTime = performance.now();
          isPlayerActive = Boolean(data.isPlaying && data.isSongActive);
        }
        if (data.highlightColorHex) {
          currentStageHighlightColor = data.highlightColorHex;
        }

        if (isLyricsModalOpen || currentWebTab === 'lyrics') {
          const songChanged = data.currentSong && data.currentSong !== lastLyricsSongTitle;
          const needsReload = (!currentLyricsData || !currentLyricsData.lines || currentLyricsData.lines.length === 0) && data.isSongActive && data.isPlaying;
          if (songChanged || needsReload) {
            fetchLyrics();
          } else if (data.currentPositionMs !== undefined) {
            renderKaraokeFrame(data.currentPositionMs);
          }
          if (!lyricsAnimFrameId) {
            startLyricsAnimationLoop();
          }
        }

        const judgeDeck = document.getElementById('judgeDeck');
        if (judgeDeck) {
          const isActivelyPlaying = data.isPlaying && data.isSongActive;
          if (isActivelyPlaying) {
            judgeDeck.style.display = 'block';
            if (data.currentSong !== lastRatedSong) {
              lastRatedSong = data.currentSong || '';
              hasRatedCurrentSong = false;
              const starBtns = document.querySelectorAll('.btn-star');
              starBtns.forEach(btn => {
                btn.classList.remove('active-star');
                btn.classList.remove('voted');
              });
              const feedbackEl = document.getElementById('judgeFeedback');
              if (feedbackEl) {
                feedbackEl.innerText = 'Tap a star to judge this performance!';
                feedbackEl.style.color = '#00F5A0';
              }
            }

            const judgeSingerEl = document.getElementById('judgeSingerName');
            if (judgeSingerEl) {
              if (data.currentSinger && data.currentSinger.trim().length > 0) {
                judgeSingerEl.innerText = 'Judging ' + data.currentSinger;
              } else {
                judgeSingerEl.innerText = 'Rate Performance';
              }
            }

            const statsEl = document.getElementById('judgeStats');
            if (statsEl) {
              if (data.crowdRatingCount && data.crowdRatingCount > 0) {
                statsEl.style.display = 'block';
                const avgNum = Number(data.crowdRatingAvg) || 0;
                document.getElementById('judgeAvg').innerText = avgNum.toFixed(1);
                document.getElementById('judgeCount').innerText = data.crowdRatingCount;
              } else {
                statsEl.style.display = 'none';
              }
            }
          } else {
            judgeDeck.style.display = 'none';
          }
        }

        const battleDeck = document.getElementById('battleHypeDeck');
        const battleMini = document.getElementById('battleHypeMiniTab');
        if (battleDeck) {
          if (data.isBattle && data.isSongActive) {
            if (!isBattleDeckMinimized) {
              battleDeck.style.display = 'block';
              if (battleMini) battleMini.style.display = 'none';
            } else {
              battleDeck.style.display = 'none';
              if (battleMini) battleMini.style.display = 'block';
            }
            const s1 = document.getElementById('btnBattleSinger1');
            const s2 = document.getElementById('btnBattleSinger2');
            const v1 = document.getElementById('btnBattleVotes1');
            const v2 = document.getElementById('btnBattleVotes2');
            if (s1) s1.innerText = data.battleSinger1 || 'Singer 1';
            if (s2) s2.innerText = data.battleSinger2 || 'Singer 2';
            if (v1) v1.innerText = (data.battleVotes1 || 0);
            if (v2) v2.innerText = (data.battleVotes2 || 0);
          } else {
            battleDeck.style.display = 'none';
            if (battleMini) battleMini.style.display = 'none';
          }
        }

        const qCountVal = data.queueCount || 0;
        const modalQCount = document.getElementById('modalQueueCount');
        if (modalQCount) modalQCount.innerText = qCountVal;
        const navQBadge = document.getElementById('navQueueBadge');
        if (navQBadge) {
          navQBadge.innerText = qCountVal;
          navQBadge.style.display = qCountVal > 0 ? 'inline-block' : 'none';
        }
        const qList = document.getElementById('queueList');
        const mySinger = getStoredSingerName();
        if (data.queuedDetails && data.queuedDetails.length > 0) {
          let qHtml = '';
          data.queuedDetails.forEach((item, idx) => {
            const numStr = item.number ? '#' + String(item.number).padStart(6, '0') + ' • ' : '';
            const rawSinger = (item.singerName || '').trim();
            const isOwner = mySinger && rawSinger && (
              rawSinger.toLowerCase().indexOf(mySinger.toLowerCase()) !== -1 ||
              mySinger.toLowerCase().indexOf(rawSinger.toLowerCase()) !== -1
            );

            let singerHtml = '';
            if (rawSinger) {
              const singerLabel = isOwner ? rawSinger + ' (You)' : rawSinger;
              const tagClass = isOwner ? 'is-me' : 'is-other';
              singerHtml = '<div class="queue-singer-tag ' + tagClass + '">' +
                '<span>🎤</span><span>Requested by: <strong>' + escapeHtml(singerLabel) + '</strong></span>' +
              '</div>';
            } else {
              singerHtml = '<div class="queue-singer-tag is-guest">' +
                '<span>📺</span><span>Requested by: <em>TV / Keypad</em></span>' +
              '</div>';
            }

            const delBtn = (isAdmin || isOwner)
              ? '<button class="btn-del-item" onclick="removeQueueItem(' + idx + ')" title="Remove Song">🗑</button>'
              : '<span style="font-size:0.75rem; color:#8F9CAE; padding:4px 8px;" title="Reserved by ' + escapeHtml(rawSinger || 'other singer') + '">🔒</span>';

            const isNowPlaying = (idx === 0 && data.isPlaying);
            const cardStyle = isNowPlaying ? 'style="border: 1.5px solid #00F5A0; background: rgba(0, 245, 160, 0.12);"' : '';
            const nowPlayingTag = isNowPlaying ? '<div style="font-size:0.68rem; font-weight:800; color:#00F5A0; letter-spacing:0.8px; margin-bottom:3px;">🎤 NOW PLAYING ON TV</div>' : '';

            qHtml += '<div class="queue-item" ' + cardStyle + '>' +
              '<div class="queue-item-info">' +
                nowPlayingTag +
                '<div class="queue-item-title">#' + (idx + 1) + ' ' + escapeHtml(item.title) + '</div>' +
                '<div class="queue-item-meta">' + numStr + escapeHtml(item.artist || 'Unknown Artist') + '</div>' +
                singerHtml +
              '</div>' +
              '<div style="margin-top:2px;">' + delBtn + '</div>' +
            '</div>';
          });
          qList.innerHTML = qHtml;
        } else if (data.queue && data.queue.length > 0) {
          let qHtml = '';
          data.queue.forEach((item, idx) => {
            const delBtn = isAdmin
              ? '<button class="btn-del-item" onclick="removeQueueItem(' + idx + ')" title="Remove Song">🗑</button>'
              : '<span style="font-size:0.75rem; color:#8F9CAE; padding:4px 8px;">🔒</span>';
            qHtml += '<div class="queue-item">' +
              '<div class="queue-item-info">' +
                '<div class="queue-item-title">#' + (idx + 1) + ' ' + escapeHtml(item) + '</div>' +
                '<div class="queue-singer-tag is-guest"><span>📺</span><span>Requested by: <em>TV / Keypad</em></span></div>' +
              '</div>' +
              '<div style="margin-top:2px;">' + delBtn + '</div>' +
            '</div>';
          });
          qList.innerHTML = qHtml;
        } else {
          qList.innerHTML = '<div style="color:#8F9CAE; text-align:center; padding:16px;">No songs currently reserved</div>';
        }

        // Master Volume sync
        if (data.musicVolume !== undefined) {
          const v = Math.round(data.musicVolume * 100);
          const slider = document.getElementById('volSlider');
          if (slider && document.activeElement !== slider) {
            slider.value = v;
          }
          const vPct = document.getElementById('volPercent');
          if (vPct) vPct.innerText = v + '%';
          const btnM = document.getElementById('btnVolMute');
          if (btnM) btnM.innerText = data.isMuted ? '🔇' : '🔊';
        }

        // Vocal & Mic Engine sync
        if (data.isMicEnabled !== undefined) {
          const micDot = document.getElementById('micDeckDot');
          const badge = document.getElementById('micDeckStatusBadge');
          const quickText = document.getElementById('quickMicText');
          const btnQuick = document.getElementById('btnQuickMicToggle');
          if (data.isMicEnabled) {
            if (micDot) micDot.classList.add('active');
            if (badge) {
              badge.classList.add('active');
              badge.innerText = 'LIVE MIC';
            }
            if (quickText) quickText.innerText = 'MUTE MIC';
            if (btnQuick) btnQuick.classList.remove('muted');
          } else {
            if (micDot) micDot.classList.remove('active');
            if (badge) {
              badge.classList.remove('active');
              badge.innerText = 'MUTED';
            }
            if (quickText) quickText.innerText = 'MIC ON';
            if (btnQuick) btnQuick.classList.add('muted');
          }
        }

        if (data.micVolume !== undefined) {
          const micV = Math.round(data.micVolume * 100);
          const micSlider = document.getElementById('micVolSlider');
          if (micSlider && document.activeElement !== micSlider) {
            micSlider.value = micV;
          }
          const micPct = document.getElementById('micVolPercent');
          if (micPct) micPct.innerText = micV + '%';
        }

        if (data.echoLevel !== undefined) {
          const echoV = Math.round(data.echoLevel * 100);
          const echoSlider = document.getElementById('echoSlider');
          if (echoSlider && document.activeElement !== echoSlider) {
            echoSlider.value = echoV;
          }
          const echoPct = document.getElementById('echoPercent');
          if (echoPct) echoPct.innerText = echoV + '%';
        }

        if (data.vocalPreset) {
          const presets = ['classic', 'concert', 'studio', 'cathedral', 'dry'];
          presets.forEach(p => {
            const btn = document.getElementById('preset' + p.charAt(0).toUpperCase() + p.slice(1));
            if (btn) {
              if (p === data.vocalPreset) btn.classList.add('selected');
              else btn.classList.remove('selected');
            }
          });
        }

        if (data.isNoiseGateEnabled !== undefined) {
          const gateBtn = document.getElementById('btnNoiseGate');
          const gateState = document.getElementById('noiseGateState');
          if (data.isNoiseGateEnabled) {
            if (gateBtn) gateBtn.classList.add('active');
            if (gateState) gateState.innerText = 'ON';
          } else {
            if (gateBtn) gateBtn.classList.remove('active');
            if (gateState) gateState.innerText = 'OFF';
          }
        }

        if (data.isTonePresenceEnabled !== undefined) {
          const toneBtn = document.getElementById('btnTonePresence');
          const toneState = document.getElementById('tonePresenceState');
          if (data.isTonePresenceEnabled) {
            if (toneBtn) toneBtn.classList.add('active');
            if (toneState) toneState.innerText = 'ON';
          } else {
            if (toneBtn) toneBtn.classList.remove('active');
            if (toneState) toneState.innerText = 'OFF';
          }
        }

        setOverlay('appOfflineOverlay', false);
      } catch (e) {
        clearTimeout(timeoutId);
        failedPolls++;
        if (failedPolls < 3) {
          setConnectionStatus('reconnecting');
        } else {
          setConnectionStatus('disconnected');
          setOverlay('appOfflineOverlay', true);
          if (isAdmin || adminKey) {
            logoutAdmin(false, 'App offline: Admin logged out');
          }
        }
      } finally {
        isPollingInProgress = false;
      }
    }

    // Device Network & Lifecycle Listeners (Smooth Auto-Recovery on Phone Unlock / Tab Switch)
    window.addEventListener('offline', () => {
      setConnectionStatus('disconnected');
    });

    window.addEventListener('online', () => {
      forceReconnect();
    });

    document.addEventListener('visibilitychange', () => {
      if (!document.hidden) {
        failedPolls = 0;
        setConnectionStatus('reconnecting');
        updateStatus(true);
      }
    });

    window.addEventListener('pageshow', () => {
      failedPolls = 0;
      setConnectionStatus('reconnecting');
      updateStatus(true);
    });

    window.addEventListener('focus', () => {
      if (failedPolls > 0) {
        updateStatus(true);
      }
    });

    // Single-Tab Enforcement (Prevents multiple remote tabs on same phone browser)
    const remoteTabId = 'tab_' + Math.random().toString(36).substring(2);
    let tabChannel = null;

    function initSingleTabLock() {
      try {
        if (typeof BroadcastChannel !== 'undefined') {
          tabChannel = new BroadcastChannel('bossing_remote_tab_channel');
          tabChannel.postMessage({ type: 'CLAIM_PRIMARY_TAB', tabId: remoteTabId });
          tabChannel.onmessage = function(event) {
            if (event.data && event.data.type === 'CLAIM_PRIMARY_TAB' && event.data.tabId !== remoteTabId) {
              setOverlay('duplicateTabOverlay', true);
            }
          };
        }
      } catch(e) {}
    }

    function useThisTabInstead() {
      setOverlay('duplicateTabOverlay', false);
      try {
        if (tabChannel) {
          tabChannel.postMessage({ type: 'CLAIM_PRIMARY_TAB', tabId: remoteTabId });
        }
      } catch(e) {}
    }

    // Initialize singer profile, host admin mode, single tab lock, initial songbook, and auto-refresh status every 2.0 seconds
    initSingerProfile();
    initAdminMode();
    initSingleTabLock();
    refreshSoundboardList();
    fetchInitialModalSongs();
    setInterval(updateStatus, 2000);
    updateStatus();

  </script>
</body>
</html>
"""
