package com.example.midikaraokeplayer.desktop.server

import com.example.midikaraokeplayer.desktop.library.DesktopBlobSongLibraryRepository
import com.example.midikaraokeplayer.desktop.model.DesktopSongItem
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
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Desktop PC / Laptop Web Remote Server.
 * Serves the mobile-optimized BosSing Smartphone Web Remote on port 8080.
 * Guests connect via PC local Wi-Fi / LAN IP to search songs, reserve, and cheer.
 */
class DesktopKaraokeHttpServer(
    val port: Int = 8080,
    private val repository: DesktopBlobSongLibraryRepository,
    private val midiPlayer: DesktopMidiPlayer
) {
    companion object {
        const val MAX_REQUEST_BODY_BYTES = 2 * 1024 * 1024 // 2 MB safety cap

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
    val guestDeviceSessions = ConcurrentHashMap<String, Long>()

    val localIpAddress: String
        get() = detectLocalIpAddress()

    val serverUrl: String
        get() = "http://$localIpAddress:$activePort"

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
            guestDeviceSessions[clientIp] = System.currentTimeMillis()

            when {
                method == "OPTIONS" -> writeResponse(output, "204 No Content", "text/plain", ByteArray(0))
                path == "/" || path == "/index.html" -> serveRemoteHtml(output)
                path == "/stage" || path == "/stage.html" -> serveStageHtml(output)
                path == "/api/status" -> serveStatus(output)
                path == "/api/songs" -> serveSongs(output, query)
                path == "/api/bgv" || path == "/bgv.mp4" -> serveBgvVideo(output)
                path == "/api/reserve" && method == "POST" -> handleReserve(output, body)
                path == "/api/play_now" && method == "POST" -> handlePlayNow(output, body)
                path == "/api/control" && method == "POST" -> handleControl(output, body)
                path == "/api/soundfx" && method == "POST" -> handleSoundFx(output, body)
                path == "/api/queue/remove" && method == "POST" -> handleQueueRemove(output, body)
                path == "/api/queue/move" && method == "POST" -> handleQueueMove(output, body)
                path == "/api/queue/clear" && method == "POST" -> handleQueueClear(output)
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
    .search-box { width: 100%; background: var(--card-bg); border: 1.5px solid var(--accent-blue); border-radius: 10px; padding: 10px 14px; color: #FFF; font-size: 15px; outline: none; margin-bottom: 10px; }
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
        <div class="host-pill" id="coinStatusPill" onclick="sendCtrl('insert_coin')" style="cursor:pointer; border-color:var(--accent-gold); color:var(--accent-gold);">🪙 Freeplay</div>
        <div class="host-pill"><div class="pulse-dot"></div> CONNECTED</div>
      </div>
    </div>
    <div class="deck-card">
      <div class="now-title" id="nowPlayingTitle">SELECT A SONG</div>
      <div class="now-meta" id="nowPlayingArtist">Host: Standby</div>
      <div class="progress-bar-bg"><div class="progress-bar-fill" id="nowProgress"></div></div>
      <div class="deck-controls">
        <button class="btn-deck" onclick="sendCtrl('play_pause')">⏯ PLAY</button>
        <button class="btn-deck btn-stop" onclick="sendCtrl('stop')">⏹ STOP</button>
        <button class="btn-deck" onclick="sendCtrl('key_down')">- KEY</button>
        <button class="btn-deck" onclick="sendCtrl('key_up')">+ KEY</button>
      </div>
      <div class="deck-controls" style="margin-top:6px;">
        <button class="btn-deck" id="btnMelodyRemote" onclick="sendCtrl('toggle_melody')">🎵 Guide: ON</button>
        <button class="btn-deck" onclick="sendCtrl('tempo_down')">TEM -</button>
        <button class="btn-deck" onclick="sendCtrl('tempo_up')">TEM +</button>
        <button class="btn-deck" id="btnCoinRemote" onclick="sendCtrl('insert_coin')" style="border-color:var(--accent-gold); color:var(--accent-gold);">🪙 +Coin</button>
      </div>
    </div>
  </header>

  <div class="container">
    <!-- TAB 1: SONGBOOK -->
    <div class="tab-content active" id="tab-songs">
      <div class="singer-bar">
        <span>👤 Singer:</span>
        <input type="text" class="singer-input" id="singerNameInput" placeholder="Enter your name..." value="Guest 📱" onchange="saveSingerName()">
      </div>
      <input type="text" class="search-box" id="searchBox" placeholder="Search 47,000+ songs, artists, or #..." oninput="onSearch()">
      <div id="songsList"></div>
    </div>

    <!-- TAB 2: LIVE QUEUE -->
    <div class="tab-content" id="tab-queue">
      <div style="display:flex; justify-content:space-between; align-items:center; margin-bottom:10px;">
        <span style="font-size:0.9rem; font-weight:800; color:var(--accent-gold);">📋 RESERVATION PLAYLIST</span>
        <button class="btn-act" style="background:#26161C; color:#FF8A80;" onclick="clearAllQueue()">Clear All</button>
      </div>
      <div id="queueList"></div>
    </div>

    <!-- TAB 3: DJ SOUNDBOARD -->
    <div class="tab-content" id="tab-drops">
      <div style="font-size:0.85rem; font-weight:800; color:var(--accent-blue); margin-bottom:6px; text-align:center;">
        🎛️ PARTY DJ SOUNDBOARD (LIVE PC FX)
      </div>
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
    <button class="nav-btn" id="btn-tab-drops" onclick="switchTab('drops')"><span>🎛️</span>DJ Drops</button>
    <button class="nav-btn" id="btn-tab-lyrics" onclick="switchTab('lyrics')"><span>🎤</span>Lyrics</button>
    <button class="nav-btn" id="btn-tab-numpad" onclick="switchTab('numpad')"><span>🔢</span>Numpad</button>
    <button class="nav-btn" id="btn-tab-favs" onclick="switchTab('favs')"><span>❤️</span>Favs</button>
  </nav>

  <div class="toast" id="toast">Song Reserved!</div>

  <script>
    let searchTimer = null;
    let numpadBuffer = '';
    let currentQueue = [];
    let favorites = JSON.parse(localStorage.getItem('bossing_favs') || '[]');

    function saveSingerName() {
      const name = document.getElementById('singerNameInput').value.trim() || 'Guest 📱';
      localStorage.setItem('bossing_singer', name);
    }
    const savedSinger = localStorage.getItem('bossing_singer');
    if (savedSinger) document.getElementById('singerNameInput').value = savedSinger;

    function switchTab(tabId) {
      document.querySelectorAll('.tab-content').forEach(el => el.classList.remove('active'));
      document.querySelectorAll('.nav-btn').forEach(el => el.classList.remove('active'));
      const content = document.getElementById('tab-' + tabId);
      const btn = document.getElementById('btn-tab-' + tabId);
      if (content) content.classList.add('active');
      if (btn) btn.classList.add('active');
      if (tabId === 'queue') renderQueue();
      if (tabId === 'favs') renderFavorites();
    }

    function onSearch() {
      clearTimeout(searchTimer);
      searchTimer = setTimeout(async () => {
        const q = document.getElementById('searchBox').value.trim();
        const res = await fetch('/api/songs?q=' + encodeURIComponent(q) + '&limit=40');
        const list = await res.json();
        const container = document.getElementById('songsList');
        if (!list || list.length === 0) {
          container.innerHTML = '<div style="text-align:center; color:var(--text-dim); padding:16px;">No songs found</div>';
          return;
        }
        container.innerHTML = list.map(s => {
          const isFav = favorites.some(f => f.number === s.number);
          return '<div class="song-card">' +
            '<div class="song-info">' +
              '<div class="song-name"><span class="song-num-pill">#' + String(s.number).padStart(6, '0') + '</span>' + escapeHtml(s.title) + '</div>' +
              '<div class="song-artist">' + escapeHtml(s.artist) + '</div>' +
            '</div>' +
            '<div class="song-actions">' +
              '<button class="btn-fav ' + (isFav ? 'active' : '') + '" onclick="toggleFav(' + s.number + ', \'' + escapeJs(s.title) + '\', \'' + escapeJs(s.artist) + '\')">' + (isFav ? '❤️' : '🤍') + '</button>' +
              '<button class="btn-act btn-act-play" onclick="playNow(' + s.number + ', \'' + escapeJs(s.title) + '\')">▶ Sing</button>' +
              '<button class="btn-act btn-act-rsv" onclick="reserve(' + s.number + ', \'' + escapeJs(s.title) + '\')">＋ RSV</button>' +
            '</div>' +
          '</div>';
        }).join('');
      }, 100);
    }

    async function reserve(num, title) {
      const singer = document.getElementById('singerNameInput').value.trim() || 'Guest 📱';
      const res = await fetch('/api/reserve', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ songNumber: num, singerName: singer })
      });
      const data = await res.json().catch(() => ({}));
      if (res.ok) {
        showToast('Reserved #' + num + ' ' + title);
        vibrate([30]);
      } else {
        showToast(data.message || '⚠️ Insert coin to reserve!');
        vibrate([60, 40, 60]);
      }
    }

    async function playNow(num, title) {
      const res = await fetch('/api/play_now', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ songNumber: num })
      });
      const data = await res.json().catch(() => ({}));
      if (res.ok) {
        showToast('Playing #' + num + ' ' + title);
        vibrate([40, 30, 40]);
      } else {
        showToast(data.message || '⚠️ Insert coin to play!');
        vibrate([60, 40, 60]);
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

    function toggleFav(num, title, artist) {
      const idx = favorites.findIndex(f => f.number === num);
      if (idx >= 0) {
        favorites.splice(idx, 1);
        showToast('Removed from Favorites');
      } else {
        favorites.push({ number: num, title: title, artist: artist });
        showToast('Added to Favorites ❤️');
      }
      localStorage.setItem('bossing_favs', JSON.stringify(favorites));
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
      container.innerHTML = currentQueue.map((q, idx) => 
        '<div class="queue-item">' +
          '<div class="queue-rank">#' + (idx + 1) + '</div>' +
          '<div class="queue-meta">' +
            '<div class="song-name">#' + String(q.number).padStart(6, '0') + ' ' + escapeHtml(q.title) + '</div>' +
            '<div class="song-artist">' + escapeHtml(q.artist) + '</div>' +
            '<div class="queue-singer">👤 ' + escapeHtml(q.singerName || 'Guest') + '</div>' +
          '</div>' +
          '<div>' +
            (idx > 0 ? '<button class="btn-queue-ctrl" onclick="moveQueue(' + idx + ',' + (idx - 1) + ')">▲</button>' : '') +
            (idx < currentQueue.length - 1 ? '<button class="btn-queue-ctrl" onclick="moveQueue(' + idx + ',' + (idx + 1) + ')">▼</button>' : '') +
            '<button class="btn-queue-ctrl btn-del" onclick="removeQueue(' + idx + ')">✕</button>' +
          '</div>' +
        '</div>'
      ).join('');
    }

    async function removeQueue(idx) {
      await fetch('/api/queue/remove', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ index: idx })
      });
      showToast('Removed from queue');
      updateStatus();
    }

    async function moveQueue(from, to) {
      await fetch('/api/queue/move', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ fromIndex: from, toIndex: to })
      });
      updateStatus();
    }

    async function clearAllQueue() {
      if (!confirm('Clear all queued songs?')) return;
      await fetch('/api/queue/clear', { method: 'POST' });
      showToast('Queue cleared');
      updateStatus();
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
      vibrate([25]);
      await fetch('/api/control', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ action: action })
      });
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
        const res = await fetch('/api/status');
        const d = await res.json();

        // Header Deck
        if (d.currentSong) {
          document.getElementById('nowPlayingTitle').innerText = d.currentSong;
          const kStr = d.currentKey ? ' [Key ' + (d.currentKey > 0 ? '+' : '') + d.currentKey + ']' : '';
          const tStr = d.currentTempo ? ' [Tempo ' + (d.currentTempo > 0 ? '+' : '') + (d.currentTempo * 2) + '%]' : '';
          document.getElementById('nowPlayingArtist').innerText = (d.currentArtist || 'Playing') + kStr + tStr;
        }

        // Deck Melody Guide & Coin Mode
        if (d.isMelodyMuted) {
          document.getElementById('btnMelodyRemote').innerText = '🎵 Guide: MUTED';
          document.getElementById('btnMelodyRemote').style.color = 'var(--accent-gold)';
          document.getElementById('btnMelodyRemote').style.borderColor = 'var(--accent-gold)';
        } else {
          document.getElementById('btnMelodyRemote').innerText = '🎵 Guide: ON';
          document.getElementById('btnMelodyRemote').style.color = 'var(--accent-blue)';
          document.getElementById('btnMelodyRemote').style.borderColor = 'var(--accent-blue)';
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
        val state = midiPlayer.playbackState.value
        val json = JSONObject()
        json.put("sessionId", serverSessionId)
        json.put("isPlaying", state.isPlaying)
        json.put("currentPositionMs", state.currentPositionMs)
        json.put("durationMs", state.durationMs)
        json.put("currentKey", state.currentKey)
        json.put("currentTempo", state.currentTempo)
        json.put("currentSong", state.currentSong?.title ?: "SELECT A SONG")
        json.put("currentArtist", state.currentSong?.artist ?: "Artist: Standby")
        json.put("currentNumber", state.currentSong?.songNumber ?: 0)
        json.put("activeLine", state.activeLine?.text ?: "")
        json.put("nextLine", state.nextLine?.text ?: "")
        json.put("sweepProgress", state.sweepProgress)
        json.put("countdownRemaining", state.countdownRemaining)
        json.put("isScoreVisible", state.isScoreVisible)
        json.put("volume", state.volume)
        json.put("isMelodyMuted", state.isMelodyMuted)
        json.put("isCoinMode", state.isCoinMode)
        json.put("coinCredits", state.coinCredits)
        json.put("hudMessage", midiPlayer.hudMessage.value ?: "")

        val scoreState = midiPlayer.pitchScorer.scoreState.value
        json.put("isMicEnabled", scoreState.isMicEnabled)
        json.put("micLevel", scoreState.micLevel)
        json.put("isSinging", scoreState.isSinging)
        json.put("singerNoteName", scoreState.singerNoteName)
        json.put("targetNoteName", scoreState.targetNoteName)
        json.put("rating", scoreState.rating ?: "")
        json.put("runningScore", scoreState.runningScore)

        val score = state.scoreResult
        if (score != null) {
            val scoreObj = JSONObject()
            scoreObj.put("score", score.score)
            scoreObj.put("title", score.title)
            scoreObj.put("greeting", score.greeting)
            scoreObj.put("trophyCount", score.trophyCount)
            json.put("scoreResult", scoreObj)
        }

        val qArr = JSONArray()
        synchronized(reservationQueue) {
            json.put("queueCount", reservationQueue.size)
            reservationQueue.forEach { q ->
                val o = JSONObject()
                o.put("index", q.index)
                o.put("number", q.number)
                o.put("title", q.title)
                o.put("artist", q.artist)
                o.put("singerName", q.singerName)
                qArr.put(o)
            }
        }
        json.put("queuedSongs", qArr)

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
    body { background: #000; overflow: hidden; width: 100vw; height: 100vh; font-family: "Segoe UI", sans-serif; }
    #bgv { position: absolute; width: 100%; height: 100%; object-fit: cover; z-index: 1; filter: brightness(0.7); }
    .stage-overlay { position: absolute; top: 0; left: 0; width: 100%; height: 100%; z-index: 10; display: flex; flex-direction: column; justify-content: space-between; padding: 28px 48px; pointer-events: none; }
    .marquee-pill { align-self: center; background: rgba(0,0,0,0.75); border: 2px solid #00BFFF; border-radius: 30px; padding: 8px 32px; color: #FFF; font-size: 1.25rem; font-weight: 700; box-shadow: 0 4px 20px rgba(0,191,255,0.4); }
    .countdown-box { align-self: center; display: flex; gap: 18px; margin-top: 20px; }
    .countdown-ball { width: 64px; height: 64px; border-radius: 50%; background: #162035; color: #FFF; font-size: 1.8rem; font-weight: 900; display: flex; align-items: center; justify-content: center; border: 3px solid #23304A; transition: 0.2s; }
    .countdown-ball.active { background: #FFD700; color: #080B12; border-color: #FFF; transform: scale(1.18); box-shadow: 0 0 24px #FFD700; }
    .lyrics-container { width: 100%; text-align: center; margin-bottom: 48px; }
    .lyric-line-1 { font-size: 3.2rem; font-weight: 900; position: relative; display: inline-block; color: #00BFFF; text-shadow: -3px -3px 0 #000, 3px -3px 0 #000, -3px 3px 0 #000, 3px 3px 0 #000; letter-spacing: 1px; }
    .lyric-swept { position: absolute; top: 0; left: 0; color: #FFD700; overflow: hidden; white-space: nowrap; width: 0%; text-shadow: -3px -3px 0 #442200, 3px -3px 0 #442200, -3px 3px 0 #442200, 3px 3px 0 #442200; }
    .lyric-line-2 { font-size: 2.1rem; font-weight: 700; color: #CFD8DC; margin-top: 14px; text-shadow: -2px -2px 0 #000, 2px -2px 0 #000, -2px 2px 0 #000, 2px 2px 0 #000; }
    .score-card { position: absolute; top: 50%; left: 50%; transform: translate(-50%, -50%); background: rgba(8, 11, 18, 0.92); border: 3px solid #FFD700; border-radius: 28px; padding: 36px 64px; text-align: center; box-shadow: 0 0 40px rgba(255,215,0,0.6); display: none; }
    .score-title { color: #00BFFF; font-size: 1.6rem; font-weight: 800; margin-bottom: 8px; letter-spacing: 2px; }
    .score-digits { font-family: "Courier New", monospace; font-size: 6.5rem; font-weight: 900; color: #FFD700; text-shadow: 0 0 30px #FFD700; margin: 4px 0; }
    .score-stars { color: #00F5A0; font-size: 2.4rem; margin-bottom: 12px; }
    .score-greet { color: #FFF; font-size: 1.5rem; font-weight: 700; }
  </style>
</head>
<body>
  <video id="bgv" autoplay loop muted playsinline src="/api/bgv"></video>

  <div class="stage-overlay">
    <div class="marquee-pill" id="marqueeText">🎤 BOS-SING ARCADIA KARAOKE</div>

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

  <div class="score-card" id="scoreCard">
    <div class="score-title">★ BOS-SING ARCADIA SCORE ★</div>
    <div class="score-digits" id="scoreVal">98</div>
    <div class="score-stars" id="scoreStars">★★★★★</div>
    <div class="score-greet" id="scoreGreet">WHAT A NICE VOICE!</div>
  </div>

  <script>
    async function poll() {
      try {
        const res = await fetch('/api/status');
        const d = await res.json();

        // Marquee
        if (d.currentSong && d.currentSong !== 'SELECT A SONG') {
          const num = String(d.currentNumber).padStart(6, '0');
          document.getElementById('marqueeText').innerText = '[' + num + '] ' + d.currentSong + ' — ' + d.currentArtist;
        } else {
          document.getElementById('marqueeText').innerText = '🎤 BOS-SING ARCADIA KARAOKE';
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

        // Score Card
        const sc = document.getElementById('scoreCard');
        if (d.isScoreVisible && d.scoreResult) {
          sc.style.display = 'block';
          document.getElementById('scoreVal').innerText = d.scoreResult.score;
          document.getElementById('scoreStars').innerText = '★'.repeat(d.scoreResult.trophyCount || 5);
          document.getElementById('scoreGreet').innerText = d.scoreResult.greeting;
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

    private fun serveSongs(output: OutputStream, queryStr: String) {
        val q = queryStr.substringAfter("q=", "").substringBefore("&").let {
            try { URLDecoder.decode(it, "UTF-8") } catch (_: Exception) { it }
        }
        val limit = queryStr.substringAfter("limit=", "50").substringBefore("&").toIntOrNull() ?: 50
        val results = repository.searchSongs(q, limit)

        val arr = JSONArray()
        results.forEach { s ->
            val obj = JSONObject()
            obj.put("number", s.songNumber)
            obj.put("title", s.title)
            obj.put("artist", s.artist)
            arr.put(obj)
        }
        writeResponse(output, "200 OK", "application/json", arr.toString().toByteArray(StandardCharsets.UTF_8))
    }

    private fun handleReserve(output: OutputStream, body: String) {
        val json = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
        val num = json.optInt("songNumber", -1)
        val singer = json.optString("singerName", "Guest 📱").ifBlank { "Guest 📱" }

        val song = repository.findSongByNumber(num)
        if (song != null) {
            if (!DesktopBlobSongLibraryRepository.isSupportedSongItem(song)) {
                val ext = File(song.filePath).extension.uppercase().ifEmpty { "UNKNOWN" }
                midiPlayer.showHudMessage("⚠️ UNSUPPORTED FORMAT (.$ext): #${"%06d".format(song.songNumber)} ${song.title}")
                writeResponse(
                    output,
                    "400 Bad Request",
                    "application/json",
                    """{"success":false,"message":"⚠️ Unsupported format (.$ext): Only MIDI/KAR (.mid, .kar) supported"}""".toByteArray()
                )
                return
            }
            if (!midiPlayer.canPlayOrReserve()) {
                midiPlayer.consumeCreditIfRequired()
                writeResponse(output, "400 Bad Request", "application/json", """{"success":false,"message":"⚠️ Insert coin to reserve!"}""".toByteArray())
                return
            }
            val bytes = repository.extractMidiBytes(song)
            if (bytes == null || !DesktopBlobSongLibraryRepository.isValidMidiHeader(bytes)) {
                midiPlayer.showHudMessage("⚠️ CANNOT RESERVE: Invalid or missing MIDI data for #${"%06d".format(song.songNumber)} ${song.title}")
                writeResponse(
                    output,
                    "400 Bad Request",
                    "application/json",
                    """{"success":false,"message":"⚠️ Cannot reserve: Invalid or unreadable MIDI data"}""".toByteArray()
                )
                return
            }
            if (!midiPlayer.consumeCreditIfRequired()) {
                writeResponse(output, "400 Bad Request", "application/json", """{"success":false,"message":"⚠️ Insert coin to reserve!"}""".toByteArray())
                return
            }
            synchronized(reservationQueue) {
                reservationQueue.add(
                    QueuedSong(
                        index = reservationQueue.size,
                        number = song.songNumber,
                        title = song.title,
                        artist = song.artist,
                        singerName = singer
                    )
                )
            }
            writeResponse(output, "200 OK", "application/json", """{"success":true,"message":"Song reserved"}""".toByteArray())
        } else {
            writeResponse(output, "400 Bad Request", "application/json", """{"success":false,"message":"Song not found"}""".toByteArray())
        }
    }

    private fun handlePlayNow(output: OutputStream, body: String) {
        val num = try { JSONObject(body).optInt("songNumber", -1) } catch (_: Exception) { -1 }
        if (num > 0) {
            val song = repository.findSongByNumber(num)
            if (song != null) {
                if (!DesktopBlobSongLibraryRepository.isSupportedSongItem(song)) {
                    val ext = File(song.filePath).extension.uppercase().ifEmpty { "UNKNOWN" }
                    midiPlayer.showHudMessage("⚠️ UNSUPPORTED FORMAT (.$ext): #${"%06d".format(song.songNumber)} ${song.title}")
                    writeResponse(
                        output,
                        "400 Bad Request",
                        "application/json",
                        """{"success":false,"message":"⚠️ Unsupported format (.$ext): Only MIDI/KAR (.mid, .kar) supported"}""".toByteArray()
                    )
                    return
                }
                if (!midiPlayer.canPlayOrReserve()) {
                    midiPlayer.consumeCreditIfRequired()
                    writeResponse(output, "400 Bad Request", "application/json", """{"success":false,"message":"⚠️ Insert coin to sing!"}""".toByteArray())
                    return
                }
                val bytes = repository.extractMidiBytes(song)
                if (bytes != null && DesktopBlobSongLibraryRepository.isValidMidiHeader(bytes)) {
                    val ok = midiPlayer.playMidi(bytes, song)
                    if (ok) {
                        midiPlayer.consumeCreditIfRequired()
                        midiPlayer.showHudMessage("▶ PLAYING #${"%06d".format(song.songNumber)} ${song.title}")
                        writeResponse(output, "200 OK", "application/json", """{"success":true,"title":"${song.title.replace("\"", "\\\"")}"}""".toByteArray())
                        return
                    }
                }
                midiPlayer.showHudMessage("⚠️ PLAYBACK FAILED: #${"%06d".format(song.songNumber)} ${song.title}")
                writeResponse(output, "400 Bad Request", "application/json", """{"success":false,"message":"⚠️ Playback failed: Invalid or unreadable MIDI data"}""".toByteArray())
                return
            }
        }
        writeResponse(output, "400 Bad Request", "application/json", """{"success":false}""".toByteArray())
    }

    private fun handleSoundFx(output: OutputStream, body: String) {
        val sound = try { JSONObject(body).optString("sound", "horn") } catch (_: Exception) { "horn" }
        val ok = midiPlayer.scoreEngine.playSoundFx(sound)
        writeResponse(output, "200 OK", "application/json", """{"success":$ok,"sound":"$sound"}""".toByteArray())
    }

    private fun normalizeQueueIndicesLocked() {
        for (i in reservationQueue.indices) {
            val cur = reservationQueue[i]
            if (cur.index != i) {
                reservationQueue[i] = cur.copy(index = i)
            }
        }
    }

    private fun handleQueueRemove(output: OutputStream, body: String) {
        val json = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
        val idx = json.optInt("index", -1)
        val num = json.optInt("number", -1)

        synchronized(reservationQueue) {
            if (idx in 0 until reservationQueue.size) {
                reservationQueue.removeAt(idx)
                normalizeQueueIndicesLocked()
            } else if (num > 0) {
                if (reservationQueue.removeIf { it.number == num }) {
                    normalizeQueueIndicesLocked()
                }
            }
        }
        writeResponse(output, "200 OK", "application/json", """{"success":true}""".toByteArray())
    }

    private fun handleQueueMove(output: OutputStream, body: String) {
        val json = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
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

    private fun handleQueueClear(output: OutputStream) {
        synchronized(reservationQueue) {
            reservationQueue.clear()
        }
        writeResponse(output, "200 OK", "application/json", """{"success":true}""".toByteArray())
    }

    private fun handleControl(output: OutputStream, body: String) {
        val json = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
        val action = json.optString("action", "")
        when (action) {
            "play_pause" -> {
                val state = midiPlayer.playbackState.value
                if (state.isPlaying) midiPlayer.pause() else midiPlayer.resume()
            }
            "play" -> midiPlayer.resume()
            "pause" -> midiPlayer.pause()
            "stop" -> midiPlayer.stop()
            "seek", "seek_ms" -> {
                val posMs = json.optLong("positionMs", json.optLong("seekMs", 0L))
                midiPlayer.seek(posMs)
            }
            "key_up" -> midiPlayer.setKey(midiPlayer.playbackState.value.currentKey + 1)
            "key_down" -> midiPlayer.setKey(midiPlayer.playbackState.value.currentKey - 1)
            "transpose" -> {
                val semitones = json.optInt("semitones", 0)
                midiPlayer.setKey(semitones)
            }
            "tempo_up" -> midiPlayer.setTempo(midiPlayer.playbackState.value.currentTempo + 1)
            "tempo_down" -> midiPlayer.setTempo(midiPlayer.playbackState.value.currentTempo - 1)
            "tempo" -> {
                val offset = json.optInt("tempoOffset", 0)
                midiPlayer.setTempo(offset)
            }
            "toggle_melody" -> midiPlayer.toggleMelodyMute()
            "melody_mute" -> {
                val muted = json.optBoolean("muted", !midiPlayer.playbackState.value.isMelodyMuted)
                midiPlayer.setMelodyMute(muted)
            }
            "volume" -> {
                val vol = json.optDouble("volume", 1.0).toFloat()
                midiPlayer.setVolume(vol)
            }
            "insert_coin" -> midiPlayer.insertCoin(1)
            "toggle_coin_mode" -> midiPlayer.setCoinMode(!midiPlayer.playbackState.value.isCoinMode)
        }
        writeResponse(output, "200 OK", "application/json", """{"success":true}""".toByteArray())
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
            val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            for (intf in interfaces) {
                if (intf.isLoopback || !intf.isUp) continue
                for (addr in Collections.list(intf.inetAddresses)) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        return addr.hostAddress
                    }
                }
            }
            "127.0.0.1"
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
