package com.example.midikaraokeplayer.desktop.ui

import com.example.midikaraokeplayer.desktop.library.DesktopBlobSongLibraryRepository
import com.example.midikaraokeplayer.desktop.model.DesktopScoreResult
import com.example.midikaraokeplayer.desktop.model.DesktopSongItem
import com.example.midikaraokeplayer.desktop.model.DesktopStageSettings
import com.example.midikaraokeplayer.desktop.model.DesktopStageSettingsManager
import com.example.midikaraokeplayer.desktop.player.DesktopMidiPlayer
import com.example.midikaraokeplayer.desktop.server.DesktopKaraokeHttpServer
import javafx.application.Platform
import javafx.embed.swing.JFXPanel
import javafx.embed.swing.SwingFXUtils
import javafx.scene.Scene
import javafx.scene.image.ImageView
import javafx.scene.image.WritableImage
import javafx.scene.layout.StackPane
import javafx.scene.media.Media
import javafx.scene.media.MediaPlayer
import javafx.scene.media.MediaView
import javafx.scene.shape.Rectangle as FxRectangle
import javafx.util.Duration
import java.awt.*
import java.awt.event.*
import java.awt.geom.Ellipse2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.io.File
import java.util.EnumMap
import javax.swing.*
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

/**
 * BosSingKaraokePC — Master Videoke Console (Single Unified Window).
 * Exact 1:1 Replica of the Android APK Landscape Experience:
 * - Single Unified Window: Opens directly in Fullscreen Videoke Stage.
 * - Clean Fullscreen Idle Stage (Photo 2):
 *   - Bold 3D Amber Gold "SELECT A SONG" + Glowing Neon Green "000000" digital counter (permanently centered).
 *   - Top-Left 3D Floating Circle Buttons: [ 🎛️ Keypad ] and [ 📱 QR Remote ].
 * - Toggable Left Arcade Console (Photo 1):
 *   - Slides in/out on tap, mouse click, or TAB key.
 *   - 4-Tab Header: [ KEYPAD ] [ SEARCH ] [ QUEUE ] [ SETTINGS ] + [ ✕ ] close.
 *   - Real 3D Tactile Arcade Push-Buttons (Metallic/Acrylic Gradients, Specular Caps, Embossed Icons).
 *   - Tab 0: Tuning Deck, Transport Bar, 4x4 3D Matrix (CHEER, RSV List, BGV, Priority, RESERVE, CANCEL).
 *   - Tab 1: Instant Search with 3D +RSV and ▶Sing buttons.
 *   - Tab 2: Live Queue with Play, Remove, Priority Up, and Clear All.
 *   - Tab 3: Master Studio Settings (Palette, Font Scale, Dimmer, Pitch Guide, Coin Mode).
 * - Full 10-Foot Concert Mode with 4-second auto-fade leaving sleek Floating Capsule.
 */
class DesktopStageWindow(
    private val repository: DesktopBlobSongLibraryRepository,
    private val midiPlayer: DesktopMidiPlayer,
    val server: DesktopKaraokeHttpServer? = null
) : JFrame("BosSingKaraokePC — Master Videoke Console (F11 Fullscreen)") {

    private var isFullScreen = false
    private var jfxPanel: JFXPanel? = null
    private var fxRoot: StackPane? = null
    private var fxMediaView: MediaView? = null
    private var fxDimmerRect: FxRectangle? = null
    private var fxOverlayImageView: ImageView? = null
    private var uiBuffer: BufferedImage? = null
    private var fxImage: WritableImage? = null
    private var isFxFrameRendering = false
    private val stageCanvas = StageCanvas()
    private var syncTimer: Timer? = null

    // Real-time Dial & Search State
    var dialBuffer = ""
    var searchQuery = ""
    var searchResults: List<DesktopSongItem> = emptyList()
    var searchScrollOffset = 0
    var queueScrollOffset = 0

    // Persistent Stage & Console Settings
    var stageSettings: DesktopStageSettings = DesktopStageSettingsManager.loadSettings()
    var activeSingerName: String? = null
    var isDrawerOpen = false
    var drawerTab = 0 // 0: KEYPAD, 1: SEARCH, 2: QUEUE, 3: SETTINGS
    var drawerAnimProgress = 0.0f
    var lastUserInteractionTime = System.currentTimeMillis()
    var hudAlpha = 1.0f

    // Wireless Smartphone QR Remote Dialog State (Matches APK KaraokeQrRemoteDialog)
    var isQrModalOpen = false
    var qrCloseBounds: Rectangle? = null
    var qrDoneBounds: Rectangle? = null
    var qrModalBounds: Rectangle? = null
    private var qrCodeImage: BufferedImage? = null
    private var lastQrUrl: String = ""

    // Persistent Hall of Fame Leaderboard Modal State
    var isHallOfFameModalOpen = false
    var hallOfFameCloseBounds: Rectangle? = null
    var hallOfFameModalBounds: Rectangle? = null
    var cachedHallOfFameRecords: List<com.example.midikaraokeplayer.desktop.model.HallOfFameRecord> = emptyList()

    fun refreshHallOfFameRecordsAsync() {
        Thread {
            val records = com.example.midikaraokeplayer.desktop.model.DesktopHallOfFameManager.getTopRecords(50)
            SwingUtilities.invokeLater {
                cachedHallOfFameRecords = records
                renderStageFrame()
            }
        }.apply {
            isDaemon = true
            name = "BosSing-HallOfFameLoader"
            start()
        }
    }

    // Click Bounds for Top-Left Floating Circular Buttons & Drawer Edge Toggle Tab
    private var keypadCircleBounds = Rectangle(20, 16, 42, 42)
    private var qrCircleBounds = Rectangle(72, 16, 42, 42)
    private var hallOfFameCircleBounds = Rectangle(124, 16, 42, 42)
    private var drawerToggleBounds: Rectangle? = null

    // Real-Time Pitch Guide Particle Physics Engine
    internal data class StageNoteParticle(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var color: Color,
        var alpha: Float,
        var size: Float,
        var lifeMs: Long,
        val maxLifeMs: Long
    )

    private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    internal val activePitchParticles = java.util.Collections.synchronizedList(mutableListOf<StageNoteParticle>())
    @Volatile private var lastParticleSpawnTime = 0L

    fun spawnPitchSparkles(x: Float, y: Float, isPerfect: Boolean) {
        val now = System.currentTimeMillis()
        if (now - lastParticleSpawnTime < 60L) return
        lastParticleSpawnTime = now

        val count = if (isPerfect) 8 else 4
        val baseColor = if (isPerfect) Color(255, 215, 0) else Color(0, 245, 160)
        val rnd = java.util.Random()

        synchronized(activePitchParticles) {
            for (i in 0 until count) {
                val angle = rnd.nextDouble() * Math.PI * 2.0
                val speed = 1.2f + rnd.nextFloat() * 2.8f
                val vx = (Math.cos(angle) * speed).toFloat()
                val vy = (Math.sin(angle) * speed - 1.2).toFloat()
                val pSize = 3.5f + rnd.nextFloat() * 4.5f
                val life = 350L + rnd.nextInt(350).toLong()

                activePitchParticles.add(
                    StageNoteParticle(
                        x = x,
                        y = y,
                        vx = vx,
                        vy = vy,
                        color = baseColor,
                        alpha = 1.0f,
                        size = pSize,
                        lifeMs = life,
                        maxLifeMs = life
                    )
                )
            }
            if (activePitchParticles.size > 250) {
                activePitchParticles.subList(0, activePitchParticles.size - 250).clear()
            }
        }
    }

    fun updateAndDrawPitchParticles(g2: Graphics2D) {
        val particleG2 = g2.create() as Graphics2D
        try {
            particleG2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            synchronized(activePitchParticles) {
                val iterator = activePitchParticles.iterator()
                val frameDeltaMs = 16L
                while (iterator.hasNext()) {
                    val p = iterator.next()
                    p.lifeMs -= frameDeltaMs
                    if (p.lifeMs <= 0L || p.alpha <= 0.01f) {
                        iterator.remove()
                        continue
                    }
                    p.x += p.vx
                    p.y += p.vy
                    p.vy += 0.07f
                    p.alpha = (p.lifeMs.toFloat() / p.maxLifeMs.toFloat()).coerceIn(0f, 1f)

                    val pColor = Color(
                        p.color.red,
                        p.color.green,
                        p.color.blue,
                        (p.alpha * 255f).toInt().coerceIn(0, 255)
                    )
                    particleG2.color = pColor
                    particleG2.fill(java.awt.geom.Ellipse2D.Float(p.x - p.size / 2f, p.y - p.size / 2f, p.size, p.size))
                }
            }
        } finally {
            particleG2.dispose()
        }
    }

    // BGV Video Management
    private var currentBgvPlayer: MediaPlayer? = null
    private var bgvVideos: List<File> = emptyList()
    private var activeBgvIndex = 0
    var hasActiveVideo = false
        private set
    private var lastObservedSongNumber = -1
    private var lastBgvLoadTime = 0L
    private var lastBgvObservedMillis = 0.0
    private var lastBgvTimeProgressMs = 0L

    // Queue Advancement, Background Playback Executor & Lifecycle Guards
    private val isWindowDisposed = java.util.concurrent.atomic.AtomicBoolean(false)
    private val isAdvancingQueue = java.util.concurrent.atomic.AtomicBoolean(false)
    private val queueScanGeneration = java.util.concurrent.atomic.AtomicLong(0L)
    private val playbackExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "BosSing-StagePlayback").apply { isDaemon = true }
    }

    @Volatile
    internal var lastPlaybackWorkOnEdt: Boolean? = null
        private set

    @Volatile
    internal var lastPlaybackWorkThreadName: String? = null
        private set

    private val songFinishedCallback: () -> Unit = {
        if (!isWindowDisposed.get()) {
            playNextInQueue(stopIfEmpty = false)
        }
    }

    private fun submitPlaybackTask(task: () -> Unit): Boolean {
        if (isWindowDisposed.get() || playbackExecutor.isShutdown) return false
        return try {
            playbackExecutor.execute {
                if (!isWindowDisposed.get()) {
                    task()
                }
            }
            true
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            false
        }
    }

    private fun runOnEdtAndRequestRender(uiStateAction: () -> Unit = {}) {
        if (isWindowDisposed.get()) return
        if (SwingUtilities.isEventDispatchThread()) {
            uiStateAction()
            if (isDisplayable) {
                renderStageFrame()
            }
        } else {
            SwingUtilities.invokeLater {
                if (!isWindowDisposed.get()) {
                    uiStateAction()
                    if (isDisplayable) {
                        renderStageFrame()
                    }
                }
            }
        }
    }

    fun playNextInQueue(stopIfEmpty: Boolean = false): Boolean {
        if (SwingUtilities.isEventDispatchThread()) {
            playNextInQueueAsync(stopIfEmpty)
            return false
        }
        if (!isAdvancingQueue.compareAndSet(false, true)) return false
        try {
            lastPlaybackWorkOnEdt = false
            lastPlaybackWorkThreadName = Thread.currentThread().name

            val queue = server?.reservationQueue ?: run {
                if (stopIfEmpty) midiPlayer.stop()
                return false
            }

            var batchCount = 0
            val scanGen = queueScanGeneration.incrementAndGet()
            while (!isWindowDisposed.get() && queueScanGeneration.get() == scanGen) {
                batchCount++
                val entry = synchronized(queue) {
                    if (queue.isEmpty()) null else queue.removeAt(0)
                }

                if (entry == null) {
                    activeSingerName = null
                    if (stopIfEmpty) midiPlayer.stop()
                    runOnEdtAndRequestRender()
                    return false
                }

                val song = repository.findSongByNumber(entry.number)
                if (song == null) {
                    midiPlayer.showHudMessage("⚠️ PLAYBACK FAILED: Song #${"%06d".format(entry.number)} ${entry.title} not found")
                    try { Thread.sleep(1) } catch (_: InterruptedException) {}
                    continue
                }

                val bytes = repository.extractMidiBytes(song)
                val isMp3 = song.filePath.endsWith(".mp3", ignoreCase = true)
                if (bytes == null || !DesktopBlobSongLibraryRepository.isValidMidiHeader(bytes) || isMp3) {
                    val tag = if (isMp3) "UNSUPPORTED FORMAT" else "PLAYBACK FAILED"
                    midiPlayer.showHudMessage("⚠️ $tag: Invalid or missing MIDI data for #${"%06d".format(song.songNumber)} ${song.title}")
                    try { Thread.sleep(1) } catch (_: InterruptedException) {}
                    continue
                }

                val started = midiPlayer.playMidi(bytes, song)
                if (!started) {
                    midiPlayer.showHudMessage("⚠️ PLAYBACK FAILED: Could not play #${"%06d".format(song.songNumber)} ${song.title}")
                    try { Thread.sleep(1) } catch (_: InterruptedException) {}
                    continue
                }

                activeSingerName = entry.singerName
                synchronized(queue) {
                    queue.forEachIndexed { idx, qSong -> qSong.index = idx }
                }
                midiPlayer.showHudMessage("▶ PLAYING #${"%06d".format(song.songNumber)} ${song.title} (${entry.singerName})")
                runOnEdtAndRequestRender()
                return true
            }
            return false
        } finally {
            isAdvancingQueue.set(false)
        }
    }

    fun playNextInQueueAsync(stopIfEmpty: Boolean = false): Boolean {
        if (!isAdvancingQueue.compareAndSet(false, true)) return false
        val queue = server?.reservationQueue
        if (queue == null || synchronized(queue) { queue.isEmpty() }) {
            isAdvancingQueue.set(false)
            if (stopIfEmpty) midiPlayer.stop()
            activeSingerName = null
            runOnEdtAndRequestRender()
            return false
        }
        val scanGen = queueScanGeneration.incrementAndGet()
        val taskAccepted = submitPlaybackTask {
            try {
                lastPlaybackWorkOnEdt = SwingUtilities.isEventDispatchThread()
                lastPlaybackWorkThreadName = Thread.currentThread().name

                val queue = server?.reservationQueue ?: run {
                    if (stopIfEmpty) midiPlayer.stop()
                    return@submitPlaybackTask
                }

                var batchCount = 0
                while (!isWindowDisposed.get() && queueScanGeneration.get() == scanGen) {
                    batchCount++
                    val entry = synchronized(queue) {
                        if (queue.isEmpty()) null else queue.removeAt(0)
                    }

                    if (entry == null) {
                        activeSingerName = null
                        if (stopIfEmpty) midiPlayer.stop()
                        runOnEdtAndRequestRender()
                        return@submitPlaybackTask
                    }

                    val song = repository.findSongByNumber(entry.number)
                    if (song == null) {
                        midiPlayer.showHudMessage("⚠️ PLAYBACK FAILED: Song #${"%06d".format(entry.number)} ${entry.title} not found")
                        try { Thread.sleep(1) } catch (_: InterruptedException) {}
                        continue
                    }

                    val bytes = repository.extractMidiBytes(song)
                    val isMp3 = song.filePath.endsWith(".mp3", ignoreCase = true)
                    if (bytes == null || !DesktopBlobSongLibraryRepository.isValidMidiHeader(bytes) || isMp3) {
                        val tag = if (isMp3) "UNSUPPORTED FORMAT" else "PLAYBACK FAILED"
                        midiPlayer.showHudMessage("⚠️ $tag: Invalid or missing MIDI data for #${"%06d".format(song.songNumber)} ${song.title}")
                        try { Thread.sleep(1) } catch (_: InterruptedException) {}
                        continue
                    }

                    val started = midiPlayer.playMidi(bytes, song)
                    if (!started) {
                        midiPlayer.showHudMessage("⚠️ PLAYBACK FAILED: Could not play #${"%06d".format(song.songNumber)} ${song.title}")
                        try { Thread.sleep(1) } catch (_: InterruptedException) {}
                        continue
                    }

                    activeSingerName = entry.singerName
                    synchronized(queue) {
                        queue.forEachIndexed { idx, qSong -> qSong.index = idx }
                    }
                    midiPlayer.showHudMessage("▶ PLAYING #${"%06d".format(song.songNumber)} ${song.title} (${entry.singerName})")
                    runOnEdtAndRequestRender()
                    return@submitPlaybackTask
                }
            } finally {
                isAdvancingQueue.set(false)
            }
        }
        if (!taskAccepted) {
            isAdvancingQueue.set(false)
        }
        return taskAccepted
    }

    fun playOrReserveSong(song: DesktopSongItem, playNow: Boolean = false, singerName: String? = null): Boolean {
        if (SwingUtilities.isEventDispatchThread() && playNow) {
            submitPlaybackTask {
                lastPlaybackWorkOnEdt = SwingUtilities.isEventDispatchThread()
                lastPlaybackWorkThreadName = Thread.currentThread().name
                playOrReserveSong(song, playNow = true, singerName = singerName)
            }
            return false
        }
        val cleanSinger = singerName?.trim()?.ifBlank { "Guest" } ?: "Guest"
        val queue = server?.reservationQueue
        if (playNow || (queue != null && synchronized(queue) { queue.isEmpty() } && !midiPlayer.playbackState.value.isPlaying)) {
            if (!midiPlayer.canPlayOrReserve()) {
                return false
            }
            val bytes = repository.extractMidiBytes(song)
            val isMp3 = song.filePath.endsWith(".mp3", ignoreCase = true)
            if (bytes == null || !DesktopBlobSongLibraryRepository.isValidMidiHeader(bytes) || isMp3) {
                val tag = when {
                    isMp3 -> "UNSUPPORTED FORMAT"
                    !playNow -> "CANNOT RESERVE"
                    else -> "PLAYBACK FAILED"
                }
                midiPlayer.showHudMessage("⚠️ $tag: Invalid or missing MIDI data for #${"%06d".format(song.songNumber)} ${song.title}")
                return false
            }
            midiPlayer.consumeCreditIfRequired()
            activeSingerName = cleanSinger
            val started = midiPlayer.playMidi(bytes, song)
            if (started) {
                midiPlayer.showHudMessage("▶ PLAYING #${"%06d".format(song.songNumber)} ${song.title} ($cleanSinger)")
            } else {
                midiPlayer.showHudMessage("⚠️ PLAYBACK FAILED: Invalid or missing MIDI data for #${"%06d".format(song.songNumber)} ${song.title}")
            }
            return started
        } else {
            if (queue == null) {
                midiPlayer.showHudMessage("⚠️ CANNOT RESERVE: Reservation queue unavailable")
                return false
            }
            if (!midiPlayer.canPlayOrReserve()) {
                return false
            }
            val bytes = repository.extractMidiBytes(song)
            if (bytes == null || !DesktopBlobSongLibraryRepository.isValidMidiHeader(bytes)) {
                midiPlayer.showHudMessage("⚠️ CANNOT RESERVE: Invalid or missing MIDI data for #${"%06d".format(song.songNumber)} ${song.title}")
                return false
            }
            midiPlayer.consumeCreditIfRequired()
            synchronized(queue) {
                queue.add(
                    com.example.midikaraokeplayer.desktop.model.QueuedSong(
                        index = queue.size,
                        number = song.songNumber,
                        title = song.title,
                        artist = song.artist,
                        singerName = cleanSinger
                    )
                )
            }
            midiPlayer.showHudMessage("RESERVED #${"%06d".format(song.songNumber)} ${song.title} ($cleanSinger)")
            runOnEdtAndRequestRender()
            return true
        }
    }

    fun importSongFile(file: File, playImmediately: Boolean = false, singerName: String? = null): DesktopSongItem? {
        val result = repository.importSingleSongFile(file)
        val song = result.getOrNull()
        if (song == null) {
            val errMsg = result.exceptionOrNull()?.message ?: "Import failed for ${file.name}"
            midiPlayer.showHudMessage("UNSUPPORTED FORMAT — $errMsg")
            return null
        }
        midiPlayer.showHudMessage("IMPORTED #${"%06d".format(song.songNumber)} ${song.title}")
        if (playImmediately) {
            playOrReserveSong(song, playNow = true, singerName = singerName)
        }
        return song
    }

    fun createSongFileFilter(): javax.swing.filechooser.FileNameExtensionFilter {
        return javax.swing.filechooser.FileNameExtensionFilter("MIDI & KAR Songs (*.mid, *.kar)", "mid", "kar")
    }

    override fun dispose() {
        if (!isWindowDisposed.compareAndSet(false, true)) {
            super.dispose()
            return
        }
        queueScanGeneration.incrementAndGet()
        syncTimer?.stop()
        syncTimer = null
        if (midiPlayer.onSongFinished === songFinishedCallback) {
            midiPlayer.onSongFinished = null
        }
        playbackExecutor.shutdownNow()
        val bgv = currentBgvPlayer
        currentBgvPlayer = null
        hasActiveVideo = false
        if (bgv != null) {
            try {
                Platform.runLater {
                    try {
                        bgv.stop()
                        bgv.dispose()
                    } catch (_: Throwable) {}
                }
            } catch (_: Throwable) {}
        }
        super.dispose()
    }

    init {
        // Global Swing UIManager Configuration: Remove focus square borders from all buttons
        try {
            UIManager.put("Button.focus", Color(0, 0, 0, 0))
            UIManager.put("Button.focusPainted", false)
            UIManager.put("Button.select", Color(0, 0, 0, 0))
            UIManager.put("ToggleButton.focus", Color(0, 0, 0, 0))
            UIManager.put("RadioButton.focus", Color(0, 0, 0, 0))
            UIManager.put("CheckBox.focus", Color(0, 0, 0, 0))
        } catch (_: Exception) {}

        // Auto-load custom SoundFont if saved in persistent stage settings
        if (stageSettings.customSoundFontPath.isNotEmpty()) {
            val sfFile = File(stageSettings.customSoundFontPath)
            if (sfFile.exists() && sfFile.isFile) {
                midiPlayer.loadSoundFont(sfFile)
            }
        }

        // Apply persistent audio, volume, reverb, guide, and coin mode settings to player
        midiPlayer.applyStageSettings(stageSettings)

        // Register end-of-song queue auto-advance callback
        midiPlayer.onSongFinished = songFinishedCallback

        // Wire Hall of Fame callbacks
        midiPlayer.onGetActiveSingerName = { activeSingerName }
        midiPlayer.onPerformanceCompleted = { _, _, _, _ -> refreshHallOfFameRecordsAsync() }
        refreshHallOfFameRecordsAsync()

        defaultCloseOperation = EXIT_ON_CLOSE
        setSize(1280, 720)
        minimumSize = Dimension(960, 540)
        setLocationRelativeTo(null)
        contentPane.background = Color(0x05, 0x08, 0x11)
        layout = BorderLayout()

        addWindowListener(object : WindowAdapter() {
            override fun windowClosing(e: WindowEvent?) {
                dispose()
            }
        })

        // Application Icon Resolution
        val iconCandidates = listOf(
            File("kara.ico"),
            File("E:/BosSingKaraokePC/Assets/Icon/BosSing.Icon.png"),
            File("E:/BosSingKaraokePC/Assets/Icon/kara.ico"),
            File("E:/BosSingKaraokePC/Icon/kara.ico"),
            File("E:/BosSingKaraokePC/assets/icons/kara.ico"),
            File("E:/BosSing/Icon/kara.ico")
        )
        for (ico in iconCandidates) {
            if (ico.exists()) {
                try {
                    iconImage = ImageIcon(ico.absolutePath).image
                    break
                } catch (_: Exception) {}
            }
        }

        try {
            val panel = JFXPanel()
            jfxPanel = panel
            contentPane.add(panel, BorderLayout.CENTER)

            Platform.runLater {
                val root = StackPane()
                val mediaView = MediaView().apply {
                    isPreserveRatio = false
                }
                val dimmerRect = FxRectangle().apply {
                    fill = javafx.scene.paint.Color.rgb(0, 0, 0, 0.35)
                    isVisible = false
                }
                val overlayView = ImageView()

                mediaView.fitWidthProperty().bind(root.widthProperty())
                mediaView.fitHeightProperty().bind(root.heightProperty())
                dimmerRect.widthProperty().bind(root.widthProperty())
                dimmerRect.heightProperty().bind(root.heightProperty())
                overlayView.fitWidthProperty().bind(root.widthProperty())
                overlayView.fitHeightProperty().bind(root.heightProperty())

                root.children.addAll(mediaView, dimmerRect, overlayView)
                fxRoot = root
                fxMediaView = mediaView
                fxDimmerRect = dimmerRect
                fxOverlayImageView = overlayView

                val scene = Scene(root, javafx.scene.paint.Color.BLACK)
                panel.scene = scene
            }
        } catch (t: Throwable) {
            println("JavaFX Media panel unavailable, fallback to procedural canvas: ${t.message}")
            contentPane.add(stageCanvas, BorderLayout.CENTER)
        }

        addComponentListener(object : ComponentAdapter() {
            override fun componentResized(e: ComponentEvent) {
                renderStageFrame()
            }
        })

        initKeyListeners()
        initMouseListeners()
        initBgvPlayer()
        startSyncTimer()

        // Start maximized for immediate immersive 16:9 videoke experience
        try {
            extendedState = MAXIMIZED_BOTH
        } catch (_: Exception) {}
    }

    private fun initMouseListeners() {
        val targets = listOfNotNull(jfxPanel, stageCanvas)
        for (target in targets) {
            target.addMouseMotionListener(object : MouseMotionAdapter() {
                override fun mouseMoved(e: MouseEvent) {
                    lastUserInteractionTime = System.currentTimeMillis()
                }
            })

            target.addMouseListener(object : MouseAdapter() {
                override fun mousePressed(e: MouseEvent) {
                    requestFocusInWindow()
                    lastUserInteractionTime = System.currentTimeMillis()
                    handleCanvasClick(e.x, e.y)
                }
            })

            target.addMouseWheelListener { e ->
                lastUserInteractionTime = System.currentTimeMillis()
                if (isDrawerOpen) {
                    val rot = e.wheelRotation
                    if (drawerTab == 1) {
                        scrollSearch(rot * 2)
                    } else if (drawerTab == 2) {
                        scrollQueue(rot)
                    }
                }
            }
        }
    }

    fun scrollSearch(direction: Int) {
        val maxOffset = (searchResults.size - 7).coerceAtLeast(0)
        searchScrollOffset = (searchScrollOffset + direction).coerceIn(0, maxOffset)
        renderStageFrame()
    }

    fun scrollQueue(direction: Int) {
        val qSize = server?.reservationQueue?.size ?: 0
        val maxOffset = (qSize - 6).coerceAtLeast(0)
        queueScrollOffset = (queueScrollOffset + direction).coerceIn(0, maxOffset)
        renderStageFrame()
    }

    private fun initKeyListeners() {
        addKeyListener(object : KeyAdapter() {
            override fun keyPressed(e: KeyEvent) {
                lastUserInteractionTime = System.currentTimeMillis()

                // Route to Search Query if Search tab is active
                if (isDrawerOpen && drawerTab == 1) {
                    when (e.keyCode) {
                        KeyEvent.VK_ESCAPE -> {
                            isDrawerOpen = false
                            renderStageFrame()
                            return
                        }
                        KeyEvent.VK_BACK_SPACE -> {
                            if (searchQuery.isNotEmpty()) {
                                searchQuery = searchQuery.substring(0, searchQuery.length - 1)
                                searchScrollOffset = 0
                                updateSearch()
                            }
                            return
                        }
                        KeyEvent.VK_UP -> {
                            scrollSearch(-1)
                            return
                        }
                        KeyEvent.VK_DOWN -> {
                            scrollSearch(1)
                            return
                        }
                        KeyEvent.VK_PAGE_UP -> {
                            scrollSearch(-8)
                            return
                        }
                        KeyEvent.VK_PAGE_DOWN -> {
                            scrollSearch(8)
                            return
                        }
                        KeyEvent.VK_ENTER -> {
                            val first = searchResults.drop(searchScrollOffset).firstOrNull()
                            if (first != null) {
                                playSongDirect(first)
                                isDrawerOpen = false
                            }
                            return
                        }
                        else -> {
                            if (e.keyChar != KeyEvent.CHAR_UNDEFINED && e.keyChar.code in 32..126 && e.keyCode != KeyEvent.VK_TAB && e.keyCode != KeyEvent.VK_F11) {
                                searchQuery += e.keyChar
                                searchScrollOffset = 0
                                updateSearch()
                                return
                            }
                        }
                    }
                }

                when {
                    e.keyCode == KeyEvent.VK_F11 -> toggleFullScreen()
                    e.keyCode == KeyEvent.VK_TAB -> {
                        isDrawerOpen = !isDrawerOpen
                        stageCanvas.repaint()
                    }
                    e.keyCode == KeyEvent.VK_ESCAPE -> {
                        if (isQrModalOpen) {
                            isQrModalOpen = false
                            renderStageFrame()
                        } else if (isDrawerOpen) {
                            isDrawerOpen = false
                            renderStageFrame()
                        } else if (isFullScreen) {
                            toggleFullScreen()
                        }
                    }
                    e.keyChar in '0'..'9' -> {
                        isDrawerOpen = true
                        if (dialBuffer.length < 6) {
                            dialBuffer += e.keyChar
                            midiPlayer.scoreEngine.playDigitVoice(e.keyChar)
                            stageCanvas.repaint()
                        }
                    }
                    e.keyCode == KeyEvent.VK_BACK_SPACE || e.keyCode == KeyEvent.VK_DELETE -> {
                        if (dialBuffer.isNotEmpty()) {
                            dialBuffer = dialBuffer.substring(0, dialBuffer.length - 1)
                            stageCanvas.repaint()
                        }
                    }
                    e.keyCode == KeyEvent.VK_N || e.keyChar == 'n' || e.keyChar == 'N' -> {
                        playNextInQueue(stopIfEmpty = true)
                    }
                    e.keyCode == KeyEvent.VK_ENTER -> {
                        val num = dialBuffer.toIntOrNull()
                        if (num != null && num > 0) {
                            dialBuffer = ""
                            renderStageFrame()
                            val song = repository.findSongByNumber(num)
                            if (song != null) {
                                submitPlaybackTask {
                                    lastPlaybackWorkOnEdt = SwingUtilities.isEventDispatchThread()
                                    lastPlaybackWorkThreadName = Thread.currentThread().name
                                    playOrReserveSong(song, playNow = true)
                                }
                            }
                        } else {
                            val st = midiPlayer.playbackState.value
                            if (!st.isPlaying) {
                                if (st.currentSong != null) {
                                    midiPlayer.resume()
                                } else {
                                    playNextInQueue(stopIfEmpty = false)
                                }
                            }
                        }
                    }
                    e.keyCode == KeyEvent.VK_C -> {
                        midiPlayer.insertCoin(1)
                    }
                    e.keyCode == KeyEvent.VK_M -> {
                        midiPlayer.toggleMelodyMute()
                    }
                    e.keyCode == KeyEvent.VK_OPEN_BRACKET -> {
                        midiPlayer.setTempo(midiPlayer.playbackState.value.currentTempo - 1)
                    }
                    e.keyCode == KeyEvent.VK_CLOSE_BRACKET -> {
                        midiPlayer.setTempo(midiPlayer.playbackState.value.currentTempo + 1)
                    }
                    e.keyCode == KeyEvent.VK_SPACE -> {
                        val state = midiPlayer.playbackState.value
                        if (state.isPlaying) {
                            midiPlayer.pause()
                        } else {
                            val num = dialBuffer.toIntOrNull()
                            if (num != null && num > 0) {
                                val song = repository.findSongByNumber(num)
                                if (song != null) {
                                    playSongDirect(song)
                                    dialBuffer = ""
                                    isDrawerOpen = false
                                } else {
                                    midiPlayer.resume()
                                }
                            } else if (state.currentSong != null) {
                                midiPlayer.resume()
                            } else {
                                val next = server?.reservationQueue?.firstOrNull()
                                if (next != null) {
                                    server.reservationQueue.removeAt(0)
                                    val s = repository.findSongByNumber(next.number)
                                    if (s != null) playSongDirect(s) else midiPlayer.resume()
                                } else {
                                    midiPlayer.resume()
                                }
                            }
                        }
                    }
                    e.keyCode == KeyEvent.VK_EQUALS || e.keyCode == KeyEvent.VK_PLUS || e.keyCode == KeyEvent.VK_ADD -> {
                        midiPlayer.setKey(midiPlayer.playbackState.value.currentKey + 1)
                    }
                    e.keyCode == KeyEvent.VK_MINUS || e.keyCode == KeyEvent.VK_SUBTRACT -> {
                        midiPlayer.setKey(midiPlayer.playbackState.value.currentKey - 1)
                    }
                }
            }
        })
    }

    private fun updateSearch() {
        searchResults = if (searchQuery.isBlank()) {
            repository.searchSongs("", limit = 200)
        } else {
            repository.searchSongs(searchQuery, limit = 200)
        }
        val maxOffset = (searchResults.size - 7).coerceAtLeast(0)
        searchScrollOffset = searchScrollOffset.coerceIn(0, maxOffset)
        renderStageFrame()
    }

    private fun playSongDirect(song: DesktopSongItem) {
        if (midiPlayer.consumeCreditIfRequired()) {
            val bytes = repository.extractMidiBytes(song)
            if (bytes != null) {
                midiPlayer.playMidi(bytes, song)
            }
        }
    }

    private fun handleCanvasClick(x: Int, y: Int) {
        lastUserInteractionTime = System.currentTimeMillis()
        stageCanvas.requestFocusInWindow()

        // 0. If QR Remote Dialog is Open
        if (isQrModalOpen) {
            if (qrCloseBounds?.contains(x, y) == true || qrDoneBounds?.contains(x, y) == true) {
                isQrModalOpen = false
                renderStageFrame()
                return
            }
            val mb = qrModalBounds
            if (mb != null && !mb.contains(x, y)) {
                // Clicked outside modal -> dismiss
                isQrModalOpen = false
                renderStageFrame()
                return
            }
            // Click inside modal -> consumed
            return
        }

        // 0b. If Hall of Fame Leaderboard Dialog is Open
        if (isHallOfFameModalOpen) {
            if (hallOfFameCloseBounds?.contains(x, y) == true) {
                isHallOfFameModalOpen = false
                renderStageFrame()
                return
            }
            val mb = hallOfFameModalBounds
            if (mb != null && !mb.contains(x, y)) {
                // Clicked outside modal -> dismiss
                isHallOfFameModalOpen = false
                renderStageFrame()
                return
            }
            // Click inside modal -> consumed
            return
        }

        val drawerW = 400

        // 1. Check Drawer Edge Collapse Tab (<) - only active when drawer is open
        if (drawerToggleBounds?.contains(x, y) == true) {
            isDrawerOpen = !isDrawerOpen
            renderStageFrame()
            return
        }

        // 2. Check Top-Left Floating Circle Buttons (Keypad / QR Remote / Hall of Fame)
        if (keypadCircleBounds.contains(x, y)) {
            isDrawerOpen = !isDrawerOpen
            if (isDrawerOpen) drawerTab = 0
            renderStageFrame()
            return
        }

        if (qrCircleBounds.contains(x, y)) {
            isQrModalOpen = !isQrModalOpen
            renderStageFrame()
            return
        }

        if (hallOfFameCircleBounds.contains(x, y)) {
            isHallOfFameModalOpen = !isHallOfFameModalOpen
            if (isHallOfFameModalOpen) refreshHallOfFameRecordsAsync()
            renderStageFrame()
            return
        }

        // 3. If Drawer is open: check click inside drawer
        if (isDrawerOpen) {
            if (x in 0..drawerW) {
                // Top Tab Bar: [ KEYPAD ] [ SEARCH ] [ QUEUE ] [ SETTINGS ] [ ✕ ]
                if (y in 10..48) {
                    when {
                        x in 10..98 -> drawerTab = 0
                        x in 102..188 -> {
                            drawerTab = 1
                            if (searchResults.isEmpty()) updateSearch()
                        }
                        x in 192..288 -> drawerTab = 2
                        x in 292..358 -> drawerTab = 3
                        x in 362..395 -> isDrawerOpen = false
                    }
                    renderStageFrame()
                    return
                }

                when (drawerTab) {
                    0 -> handleKeypadClick(x, y)
                    1 -> handleSearchClick(x, y)
                    2 -> handleQueueClick(x, y)
                    3 -> handleSettingsClick(x, y)
                }
            } else {
                // Click outside drawer -> close drawer
                isDrawerOpen = false
                renderStageFrame()
            }
            return
        }

        // 4. Drawer is closed: Click on center stage when idle to expand deck
        if (!midiPlayer.playbackState.value.isPlaying && y in 180..380 && x in (width / 3)..(2 * width / 3)) {
            isDrawerOpen = true
            drawerTab = 0
            renderStageFrame()
        }
    }

    private fun handleKeypadClick(x: Int, y: Int) {
        // Tuning Row: KEY [-/+] (18..118), TEM [-/+] (126..226), MEL (234..382) at Y ~ 58..92
        if (y in 58..92) {
            // Key Transpose
            if (x in 18..50) {
                midiPlayer.setKey(midiPlayer.playbackState.value.currentKey - 1)
                renderStageFrame()
                return
            } else if (x in 88..118) {
                midiPlayer.setKey(midiPlayer.playbackState.value.currentKey + 1)
                renderStageFrame()
                return
            }
            // Tempo Factor
            if (x in 126..158) {
                midiPlayer.setTempo(midiPlayer.playbackState.value.currentTempo - 1)
                renderStageFrame()
                return
            } else if (x in 196..226) {
                midiPlayer.setTempo(midiPlayer.playbackState.value.currentTempo + 1)
                renderStageFrame()
                return
            }
            // Melody Guide Toggle
            if (x in 234..382) {
                midiPlayer.toggleMelodyMute()
                renderStageFrame()
                return
            }
        }

        // Quick Transport Row: 🔍 (18..84), |◀ (92..158), ▶ (166..232), ▶| (240..306), ⏹ (314..382) at Y ~ 98..132
        if (y in 98..132) {
            when {
                x in 18..84 -> {
                    drawerTab = 1
                    if (searchResults.isEmpty()) updateSearch()
                }
                x in 92..158 -> {
                    val song = midiPlayer.playbackState.value.currentSong
                    if (song != null) playSongDirect(song)
                }
                x in 166..232 -> {
                    val st = midiPlayer.playbackState.value
                    if (st.isPlaying) {
                        midiPlayer.pause()
                    } else {
                        val num = dialBuffer.toIntOrNull()
                        if (num != null && num > 0) {
                            val song = repository.findSongByNumber(num)
                            if (song != null) {
                                playSongDirect(song)
                                dialBuffer = ""
                                isDrawerOpen = false
                            } else {
                                midiPlayer.resume()
                            }
                        } else if (st.currentSong != null) {
                            midiPlayer.resume()
                        } else {
                            val next = server?.reservationQueue?.firstOrNull()
                            if (next != null) {
                                server.reservationQueue.removeAt(0)
                                val s = repository.findSongByNumber(next.number)
                                if (s != null) {
                                    playSongDirect(s)
                                    isDrawerOpen = false
                                } else {
                                    midiPlayer.resume()
                                }
                            } else {
                                midiPlayer.resume()
                            }
                        }
                    }
                }
                x in 240..306 -> {
                    val next = server?.reservationQueue?.firstOrNull()
                    if (next != null) {
                        server.reservationQueue.removeAt(0)
                        val s = repository.findSongByNumber(next.number)
                        if (s != null) playSongDirect(s)
                    } else {
                        midiPlayer.stop()
                    }
                }
                x in 314..382 -> midiPlayer.stop()
            }
            renderStageFrame()
            return
        }

        // 4x4 Keypad Grid at Y ~ 140..340
        // Col 0: 18..102, Col 1: 110..194, Col 2: 202..286, Col 3: 294..382
        // Row 0: 140..184, Row 1: 190..234, Row 2: 240..284, Row 3: 290..334
        val grid = arrayOf(
            arrayOf("1", "2", "3", "CHEER"),
            arrayOf("4", "5", "6", "RSV_LIST"),
            arrayOf("7", "8", "9", "BGV"),
            arrayOf("RESERVE", "0", "CANCEL", "PRIORITY")
        )

        for (r in 0..3) {
            val by1 = 140 + (r * 50)
            val by2 = by1 + 44
            if (y in by1..by2) {
                for (c in 0..3) {
                    val bx1 = 18 + (c * 92)
                    val bx2 = bx1 + 86
                    if (x in bx1..bx2) {
                        val lbl = grid[r][c]
                        when (lbl) {
                            "CHEER" -> {
                                midiPlayer.scoreEngine.playSoundFx("cheer")
                            }
                            "RSV_LIST" -> {
                                drawerTab = 2
                            }
                            "BGV" -> {
                                nextBgvVideo()
                            }
                            "RESERVE" -> {
                                val num = dialBuffer.toIntOrNull()
                                if (num != null && num > 0) {
                                    val song = repository.findSongByNumber(num)
                                    val st = midiPlayer.playbackState.value
                                    if (song != null) {
                                        if (!st.isPlaying && st.currentSong == null && (server?.reservationQueue?.isEmpty() == true)) {
                                            playSongDirect(song)
                                            isDrawerOpen = false
                                        } else if (midiPlayer.consumeCreditIfRequired()) {
                                            server?.reservationQueue?.add(
                                                com.example.midikaraokeplayer.desktop.model.QueuedSong(
                                                    index = server.reservationQueue.size,
                                                    number = song.songNumber,
                                                    title = song.title,
                                                    artist = song.artist,
                                                    singerName = "Stage 📺"
                                                )
                                            )
                                        }
                                    }
                                    dialBuffer = ""
                                }
                            }
                            "CANCEL" -> {
                                if (dialBuffer.isNotEmpty()) dialBuffer = dialBuffer.substring(0, dialBuffer.length - 1)
                            }
                            "PRIORITY" -> {
                                val num = dialBuffer.toIntOrNull()
                                if (num != null && num > 0) {
                                    val song = repository.findSongByNumber(num)
                                    if (song != null && midiPlayer.consumeCreditIfRequired()) {
                                        server?.reservationQueue?.add(
                                            0,
                                            com.example.midikaraokeplayer.desktop.model.QueuedSong(
                                                index = 0,
                                                number = song.songNumber,
                                                title = song.title,
                                                artist = song.artist,
                                                singerName = "★ Priority 📺"
                                            )
                                        )
                                    }
                                    dialBuffer = ""
                                }
                            }
                            else -> {
                                if (dialBuffer.length < 6 && lbl.length == 1 && lbl[0] in '0'..'9') {
                                    dialBuffer += lbl
                                    midiPlayer.scoreEngine.playDigitVoice(lbl[0])
                                }
                            }
                        }
                        renderStageFrame()
                        return
                    }
                }
            }
        }
    }

    private fun handleSearchClick(x: Int, y: Int) {
        // 1. Search Bar at Y ~ 58..92
        if (y in 58..92) {
            stageCanvas.requestFocusInWindow()
            // Click [ ✕ ] Clear Button inside search bar
            if (x in 345..380 && searchQuery.isNotEmpty()) {
                searchQuery = ""
                searchScrollOffset = 0
                updateSearch()
            }
            return
        }

        // 2. Pagination Controls at Y ~ 96..124: [ ▲ ] and [ ▼ ] (8 items per page)
        if (y in 96..124) {
            if (x in 280..325) {
                scrollSearch(-8)
                return
            } else if (x in 335..380) {
                scrollSearch(8)
                return
            }
        }

        // 3. Song item rows at Y ~ 126 onwards (8 items visible per page)
        val startY = 126
        val rowH = 46
        val visibleResults = searchResults.drop(searchScrollOffset).take(8)
        for (i in visibleResults.indices) {
            val ry = startY + (i * rowH)
            if (y in ry..(ry + rowH - 4)) {
                val song = visibleResults[i]
                // +RSV Button: x in 250..312
                if (x in 250..312) {
                    if (midiPlayer.consumeCreditIfRequired()) {
                        server?.reservationQueue?.add(
                            com.example.midikaraokeplayer.desktop.model.QueuedSong(
                                index = server.reservationQueue.size,
                                number = song.songNumber,
                                title = song.title,
                                artist = song.artist,
                                singerName = "Search 📺"
                            )
                        )
                    }
                    renderStageFrame()
                    return
                }
                // ▶ Sing Button: x in 314..382
                if (x in 314..382) {
                    playSongDirect(song)
                    isDrawerOpen = false
                    renderStageFrame()
                    return
                }
                // Clicked on row: dials song and brings up Keypad tab
                dialBuffer = song.songNumber.toString()
                drawerTab = 0
                renderStageFrame()
                return
            }
        }
    }

    private fun handleQueueClick(x: Int, y: Int) {
        val queue = server?.reservationQueue ?: return

        // Scroll Bar at Y ~ 58..86 if queue > 6: [ ▲ ] and [ ▼ ]
        if (y in 56..86 && queue.size > 6) {
            if (x in 280..325) {
                scrollQueue(-1)
                return
            } else if (x in 335..380) {
                scrollQueue(1)
                return
            }
        }

        val startY = 96
        val rowH = 50

        synchronized(queue) {
            val visibleQueue = queue.drop(queueScrollOffset).take(6)
            for (i in visibleQueue.indices) {
                val realIdx = queueScrollOffset + i
                val ry = startY + (i * rowH)
                if (y in ry..(ry + rowH - 6)) {
                    // Play button: x in 250..292
                    if (x in 250..292) {
                        val item = queue.removeAt(realIdx)
                        val song = repository.findSongByNumber(item.number)
                        if (song != null) playSongDirect(song)
                        renderStageFrame()
                        return
                    }
                    // Remove button: x in 298..340
                    if (x in 298..340) {
                        queue.removeAt(realIdx)
                        renderStageFrame()
                        return
                    }
                    // Move Up button: x in 346..382
                    if (x in 346..382 && realIdx > 0) {
                        val item = queue.removeAt(realIdx)
                        queue.add(realIdx - 1, item)
                        renderStageFrame()
                        return
                    }
                }
            }

            // Clear all button at Y ~ 415..450
            if (y in 415..450 && x in 18..382) {
                queue.clear()
                renderStageFrame()
            }
        }
    }

    private fun handleSettingsClick(x: Int, y: Int) {
        // 1. Category Sub-Nav Chips at Y ~ 56..88: [ 📺 Display ] [ 🎙️ Audio ] [ 📱 Party ]
        if (y in 56..88) {
            when {
                x in 16..134 -> stageSettings = stageSettings.copy(settingsCategoryTab = 0)
                x in 140..258 -> stageSettings = stageSettings.copy(settingsCategoryTab = 1)
                x in 264..382 -> stageSettings = stageSettings.copy(settingsCategoryTab = 2)
            }
            DesktopStageSettingsManager.saveSettings(stageSettings)
            renderStageFrame()
            return
        }

        val catTab = stageSettings.settingsCategoryTab
        val isLeft = x in 240..266
        val isRight = x in 358..384
        val isAction = x in 240..384

        when (catTab) {
            0 -> { // 📺 DISPLAY & VIDEO (BGV)
                // Row 0: BGV Dimmer (Y ~ 96..134)
                if (y in 96..134 && (isLeft || isRight)) {
                    val steps = listOf(0.0f, 0.15f, 0.30f, 0.40f, 0.55f, 0.70f, 0.80f)
                    val curIdx = steps.indexOfFirst { kotlin.math.abs(it - stageSettings.bgvDimmerLevel) < 0.08f }.coerceAtLeast(0)
                    val newIdx = if (isLeft) (curIdx - 1 + steps.size) % steps.size else (curIdx + 1) % steps.size
                    stageSettings = stageSettings.copy(bgvDimmerLevel = steps[newIdx])
                    DesktopStageSettingsManager.saveSettings(stageSettings)
                    renderStageFrame()
                    return
                }
                // Row 1: 10-Foot Stage Mode (Y ~ 140..178)
                if (y in 140..178 && (isLeft || isRight)) {
                    stageSettings = stageSettings.copy(is10FootStageModeEnabled = !stageSettings.is10FootStageModeEnabled)
                    DesktopStageSettingsManager.saveSettings(stageSettings)
                    renderStageFrame()
                    return
                }
                // Row 2: Stage Display Scale (Y ~ 184..222)
                if (y in 184..222 && (isLeft || isRight)) {
                    val scales = listOf(1.0f, 1.20f, 1.35f, 1.50f)
                    val curIdx = scales.indexOfFirst { kotlin.math.abs(it - stageSettings.lyricFontScale) < 0.08f }.coerceAtLeast(0)
                    val newIdx = if (isLeft) (curIdx - 1 + scales.size) % scales.size else (curIdx + 1) % scales.size
                    stageSettings = stageSettings.copy(lyricFontScale = scales[newIdx])
                    DesktopStageSettingsManager.saveSettings(stageSettings)
                    renderStageFrame()
                    return
                }
                // Row 3: Lyric Palette Swatches (Y ~ 228..266)
                if (y in 228..266) {
                    for (i in DesktopStageSettingsManager.PALETTE.indices) {
                        val cx = 200 + (i * 36)
                        if (x in (cx - 15)..(cx + 15)) {
                            val p = DesktopStageSettingsManager.PALETTE[i]
                            stageSettings = stageSettings.copy(lyricHighlightColorHex = p.hex)
                            DesktopStageSettingsManager.saveSettings(stageSettings)
                            renderStageFrame()
                            return
                        }
                    }
                }
                // Row 4: Background Video Selector (Y ~ 272..310)
                if (y in 272..310 && isAction) {
                    nextBgvVideo()
                    renderStageFrame()
                    return
                }
            }
            1 -> { // 🎙️ AUDIO & VOCALS
                // Row 0: Guide Melody Voice (Y ~ 96..134)
                if (y in 96..134 && (isLeft || isRight)) {
                    val modes = listOf("OFF", "SOFT", "FULL", "AUTO")
                    val curIdx = modes.indexOf(stageSettings.melodyGuideMode).coerceAtLeast(0)
                    val newIdx = if (isLeft) (curIdx - 1 + modes.size) % modes.size else (curIdx + 1) % modes.size
                    val newMode = modes[newIdx]
                    stageSettings = stageSettings.copy(melodyGuideMode = newMode)
                    if (newMode == "OFF") {
                        if (!midiPlayer.playbackState.value.isMelodyMuted) midiPlayer.toggleMelodyMute()
                    } else {
                        if (midiPlayer.playbackState.value.isMelodyMuted) midiPlayer.toggleMelodyMute()
                        val vol = if (newMode == "SOFT") stageSettings.softGuideVolume else 1.0f
                        midiPlayer.setMelodyChannelVolume(vol)
                    }
                    DesktopStageSettingsManager.saveSettings(stageSettings)
                    renderStageFrame()
                    return
                }
                // Row 1: Soft Guide Volume (Y ~ 140..178)
                if (y in 140..178 && (isLeft || isRight)) {
                    val volumes = listOf(0.15f, 0.25f, 0.35f, 0.50f, 0.65f)
                    val curIdx = volumes.indexOfFirst { kotlin.math.abs(it - stageSettings.softGuideVolume) < 0.06f }.coerceAtLeast(0)
                    val newIdx = if (isLeft) (curIdx - 1 + volumes.size) % volumes.size else (curIdx + 1) % volumes.size
                    stageSettings = stageSettings.copy(softGuideVolume = volumes[newIdx])
                    midiPlayer.setMelodyChannelVolume(volumes[newIdx])
                    DesktopStageSettingsManager.saveSettings(stageSettings)
                    renderStageFrame()
                    return
                }
                // Row 2: Master Music Track Volume (Y ~ 184..222)
                if (y in 184..222 && (isLeft || isRight)) {
                    val vols = listOf(0.40f, 0.50f, 0.60f, 0.70f, 0.80f, 0.90f, 1.0f)
                    val curIdx = vols.indexOfFirst { kotlin.math.abs(it - stageSettings.masterVolume) < 0.06f }.coerceAtLeast(0)
                    val newIdx = if (isLeft) (curIdx - 1 + vols.size) % vols.size else (curIdx + 1) % vols.size
                    stageSettings = stageSettings.copy(masterVolume = vols[newIdx])
                    midiPlayer.setVolume(vols[newIdx])
                    DesktopStageSettingsManager.saveSettings(stageSettings)
                    renderStageFrame()
                    return
                }
                // Row 3: MIDI Music Reverb (Y ~ 228..266)
                if (y in 228..266 && (isLeft || isRight)) {
                    val revs = listOf(0.0f, 0.15f, 0.35f, 0.55f, 0.75f)
                    val curIdx = revs.indexOfFirst { kotlin.math.abs(it - stageSettings.midiReverbLevel) < 0.08f }.coerceAtLeast(0)
                    val newIdx = if (isLeft) (curIdx - 1 + revs.size) % revs.size else (curIdx + 1) % revs.size
                    stageSettings = stageSettings.copy(midiReverbLevel = revs[newIdx])
                    midiPlayer.setReverbLevel(revs[newIdx])
                    DesktopStageSettingsManager.saveSettings(stageSettings)
                    renderStageFrame()
                    return
                }
                // Row 4: Vocal Auto Ducking (Y ~ 272..310)
                if (y in 272..310 && (isLeft || isRight)) {
                    stageSettings = stageSettings.copy(isVocalDuckingEnabled = !stageSettings.isVocalDuckingEnabled)
                    DesktopStageSettingsManager.saveSettings(stageSettings)
                    renderStageFrame()
                    return
                }
                // Row 5: Synthesizer Engine (Y ~ 316..354)
                if (y in 316..354 && (isLeft || isRight)) {
                    val engines = listOf("GERVILL", "BASSMIDI", "FLUIDSYNTH")
                    val curIdx = engines.indexOf(stageSettings.synthEngine).coerceAtLeast(0)
                    val newIdx = if (isLeft) (curIdx - 1 + engines.size) % engines.size else (curIdx + 1) % engines.size
                    val newEngine = engines[newIdx]
                    stageSettings = stageSettings.copy(synthEngine = newEngine)
                    midiPlayer.setSynthEngine(newEngine)
                    DesktopStageSettingsManager.saveSettings(stageSettings)
                    renderStageFrame()
                    return
                }
                // Row 6: SoundFont (.sf2) Bank Picker & Actions (Y ~ 360..398)
                if (y in 360..398 && isAction) {
                    if (x in 288..332) {
                        // Reset SoundFont to default GM soundbank
                        stageSettings = stageSettings.copy(customSoundFontPath = "")
                        DesktopStageSettingsManager.saveSettings(stageSettings)
                        midiPlayer.resetToDefaultSoundFont()
                    } else if (x in 336..380) {
                        // Open SoundFonts directory in Windows Explorer
                        openSoundFontsFolder()
                    } else {
                        // Browse file chooser for .sf2 / .sf3 SoundFont
                        showSoundFontChooserDialog()
                    }
                    renderStageFrame()
                    return
                }
            }
            2 -> { // 📱 PARTY & SYSTEM
                // Row 0: Scoring Difficulty (Y ~ 96..134)
                if (y in 96..134 && (isLeft || isRight)) {
                    val diffs = listOf("EASY", "NORMAL", "HARD")
                    val curIdx = diffs.indexOf(stageSettings.scoringDifficulty).coerceAtLeast(0)
                    val newIdx = if (isLeft) (curIdx - 1 + diffs.size) % diffs.size else (curIdx + 1) % diffs.size
                    stageSettings = stageSettings.copy(scoringDifficulty = diffs[newIdx])
                    DesktopStageSettingsManager.saveSettings(stageSettings)
                    renderStageFrame()
                    return
                }
                // Row 1: Live Pitch Ribbon (Y ~ 140..178)
                if (y in 140..178 && (isLeft || isRight)) {
                    stageSettings = stageSettings.copy(isPitchGuideEnabled = !stageSettings.isPitchGuideEnabled)
                    DesktopStageSettingsManager.saveSettings(stageSettings)
                    renderStageFrame()
                    return
                }
                // Row 2: Commercial Billing (Y ~ 184..222)
                if (y in 184..222 && (isLeft || isRight)) {
                    val newCoin = !stageSettings.isCoinMode
                    stageSettings = stageSettings.copy(isCoinMode = newCoin)
                    midiPlayer.setCoinMode(newCoin)
                    DesktopStageSettingsManager.saveSettings(stageSettings)
                    renderStageFrame()
                    return
                }
                // Row 3: Insert Coin Credit (Y ~ 228..266)
                if (y in 228..266 && isAction) {
                    midiPlayer.insertCoin(1)
                    renderStageFrame()
                    return
                }
                // Row 4: Wireless Phone Remote (Y ~ 272..310)
                if (y in 272..310 && isAction) {
                    isQrModalOpen = true
                    renderStageFrame()
                    return
                }
                // Row 5: Hall of Fame Records (Y ~ 316..354)
                if (y in 316..354 && isAction) {
                    isHallOfFameModalOpen = true
                    refreshHallOfFameRecordsAsync()
                    renderStageFrame()
                    return
                }
            }
        }
    }

    fun showSoundFontChooserDialog() {
        val initialDir = if (stageSettings.customSoundFontPath.isNotEmpty() && File(stageSettings.customSoundFontPath).exists()) {
            File(stageSettings.customSoundFontPath).parentFile
        } else {
            val assetsSf = File("E:/BosSingKaraokePC/Assets/SoundFonts")
            if (assetsSf.exists()) assetsSf else File("E:/BosSingKaraokePC")
        }

        val chooser = JFileChooser(initialDir)
        chooser.dialogTitle = "Select SoundFont (.sf2, .sf3) Bank for BosSingKaraokePC"
        chooser.fileFilter = javax.swing.filechooser.FileNameExtensionFilter("SoundFont Files (*.sf2, *.sf3)", "sf2", "sf3")

        val res = chooser.showOpenDialog(this)
        if (res == JFileChooser.APPROVE_OPTION) {
            val selected = chooser.selectedFile
            if (selected != null && selected.exists()) {
                val ok = midiPlayer.loadSoundFont(selected)
                if (ok) {
                    stageSettings = stageSettings.copy(customSoundFontPath = selected.absolutePath)
                    DesktopStageSettingsManager.saveSettings(stageSettings)
                    JOptionPane.showMessageDialog(
                        this,
                        "✅ SoundFont Loaded Successfully!\nBank: ${selected.name}\nInstruments: ${midiPlayer.activeSoundFontInstrumentCount}\nLocation: ${selected.absolutePath}",
                        "SoundFont Active — BosSingKaraokePC",
                        JOptionPane.INFORMATION_MESSAGE
                    )
                } else {
                    JOptionPane.showMessageDialog(
                        this,
                        "⚠️ Could not load SoundFont bank: ${selected.name}",
                        "SoundFont Error",
                        JOptionPane.ERROR_MESSAGE
                    )
                }
            }
        }
    }

    fun openSoundFontsFolder() {
        val sfFolder = repository.findSoundFontFile()?.parentFile
            ?: File(System.getProperty("user.home"), "Documents/BosSing/SoundFonts")
        if (!sfFolder.exists()) sfFolder.mkdirs()
        try {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().open(sfFolder)
            } else {
                JOptionPane.showMessageDialog(this, "SoundFonts Directory: ${sfFolder.absolutePath}", "SoundFonts Location", JOptionPane.INFORMATION_MESSAGE)
            }
        } catch (e: Exception) {
            JOptionPane.showMessageDialog(this, "SoundFonts Directory: ${sfFolder.absolutePath}", "SoundFonts Location", JOptionPane.INFORMATION_MESSAGE)
        }
    }

    var currentScreenIndex = if (DesktopDisplayManager.hasMultipleScreens) 1 else 0
        private set

    fun autoRouteDualDisplay() {
        if (DesktopDisplayManager.hasMultipleScreens) {
            currentScreenIndex = 1
            isFullScreen = true
            DesktopDisplayManager.routeWindowToScreen(this, screenIndex = 1, fullScreen = true)
            val desc = DesktopDisplayManager.getScreenDescription(1)
            println("📺 Dual-Display Auto-Routed: Stage Screen sent to $desc")
        } else {
            currentScreenIndex = 0
            DesktopDisplayManager.routeWindowToScreen(this, screenIndex = 0, fullScreen = false)
        }
        renderStageFrame()
    }

    fun toggleScreenRoute() {
        val count = DesktopDisplayManager.screenCount
        if (count > 1) {
            currentScreenIndex = if (currentScreenIndex == 0) 1 else 0
            isFullScreen = (currentScreenIndex == 1)
            DesktopDisplayManager.routeWindowToScreen(this, currentScreenIndex, fullScreen = isFullScreen)
        } else {
            toggleFullScreen()
        }
        renderStageFrame()
    }

    fun toggleFullScreen() {
        isFullScreen = !isFullScreen
        DesktopDisplayManager.routeWindowToScreen(this, currentScreenIndex, fullScreen = isFullScreen)
        renderStageFrame()
    }

    fun initBgvPlayer() {
        if (jfxPanel == null) return
        bgvVideos = repository.findBgvVideos().filter { it.exists() && it.length() > 1000 }
        if (bgvVideos.isEmpty()) return

        Platform.runLater {
            loadVideoAtIndex(0)
        }
    }

    private fun loadVideoAtIndex(index: Int) {
        if (bgvVideos.isEmpty()) {
            hasActiveVideo = false
            return
        }
        activeBgvIndex = (index % bgvVideos.size).coerceAtLeast(0)
        val file = bgvVideos[activeBgvIndex]
        repository.activeBgvIndex = activeBgvIndex

        lastBgvLoadTime = System.currentTimeMillis()
        lastBgvTimeProgressMs = System.currentTimeMillis()
        lastBgvObservedMillis = -1.0

        try {
            currentBgvPlayer?.stop()
            currentBgvPlayer?.dispose()

            val media = Media(file.toURI().toString())
            val player = MediaPlayer(media).apply {
                cycleCount = 1
                isMute = true
                isAutoPlay = true
            }

            // Continuous seamless playback: loop through BGV collection dynamically
            player.setOnEndOfMedia {
                Platform.runLater {
                    try {
                        loadVideoAtIndex((activeBgvIndex + 1) % bgvVideos.size)
                    } catch (_: Exception) {}
                }
            }

            player.setOnHalted {
                Platform.runLater {
                    println("⚠️ BGV Video halted on ${file.name}. Transitioning to next...")
                    try {
                        loadVideoAtIndex((activeBgvIndex + 1) % bgvVideos.size)
                    } catch (_: Exception) {}
                }
            }

            player.setOnError {
                println("Notice: BGV error on ${file.name}: ${player.error?.message}.")
                Platform.runLater {
                    try {
                        loadVideoAtIndex((activeBgvIndex + 1) % bgvVideos.size)
                    } catch (_: Exception) {}
                }
            }

            player.setOnReady {
                player.play()
                hasActiveVideo = true
                println("🎬 Stage Screen BGV Active: ${file.name} (${player.totalDuration.toSeconds().toInt()}s)")
            }

            currentBgvPlayer = player
            Platform.runLater {
                fxMediaView?.mediaPlayer = player
            }
        } catch (e: Exception) {
            println("Notice: Could not play BGV video ${file.name}: ${e.message}")
            hasActiveVideo = false
        }
    }

    fun nextBgvVideo(): String {
        if (bgvVideos.isEmpty()) return "None"
        val nextIdx = (activeBgvIndex + 1) % bgvVideos.size
        Platform.runLater {
            loadVideoAtIndex(nextIdx)
        }
        return bgvVideos[nextIdx].nameWithoutExtension.replace(".BGV", "")
    }

    val currentBgvName: String
        get() = if (bgvVideos.isNotEmpty()) {
            bgvVideos[activeBgvIndex % bgvVideos.size].nameWithoutExtension.replace(".BGV", "")
        } else "None"

    private fun startSyncTimer() {
        syncTimer = Timer(33) {
            val state = midiPlayer.playbackState.value
            val currentNum = state.currentSong?.songNumber ?: -1
            if (state.isPlaying && currentNum != lastObservedSongNumber && currentNum != -1) {
                lastObservedSongNumber = currentNum
                if (bgvVideos.size > 1) {
                    nextBgvVideo()
                }
            }

            // Continuous BGV Watchdog: Prevents idle video freeze / halt on Windows Media Foundation
            val p = currentBgvPlayer
            if (p != null && hasActiveVideo) {
                val status = p.status
                val curMs = try { p.currentTime.toMillis() } catch (_: Exception) { 0.0 }
                val totMs = try { p.totalDuration.toMillis() } catch (_: Exception) { 0.0 }
                val now = System.currentTimeMillis()

                val isNearEnd = totMs > 500.0 && curMs >= (totMs - 300.0)
                val isStoppedOrHalted = status == MediaPlayer.Status.STOPPED || 
                                        status == MediaPlayer.Status.HALTED || 
                                        status == MediaPlayer.Status.PAUSED

                if (curMs != lastBgvObservedMillis) {
                    lastBgvObservedMillis = curMs
                    lastBgvTimeProgressMs = now
                }
                val isFrozen = (now - lastBgvTimeProgressMs > 3500L)

                if (isStoppedOrHalted || isNearEnd || isFrozen) {
                    if (now - lastBgvLoadTime > 4000L) {
                        lastBgvLoadTime = now
                        lastBgvTimeProgressMs = now
                        Platform.runLater {
                            loadVideoAtIndex((activeBgvIndex + 1) % bgvVideos.size)
                        }
                    }
                }
            }

            // 10-Foot Stage Mode Inactivity Auto-Fade (4 seconds)
            if (stageSettings.is10FootStageModeEnabled && state.isPlaying && dialBuffer.isEmpty() && !isDrawerOpen) {
                if (System.currentTimeMillis() - lastUserInteractionTime > 4000L) {
                    hudAlpha = (hudAlpha - 0.08f).coerceAtLeast(0f)
                } else {
                    hudAlpha = (hudAlpha + 0.15f).coerceAtMost(1f)
                }
            } else {
                hudAlpha = 1.0f
            }

            // Smooth drawer slide animation
            val targetAnim = if (isDrawerOpen) 1.0f else 0.0f
            if (drawerAnimProgress < targetAnim) {
                drawerAnimProgress = (drawerAnimProgress + 0.22f).coerceAtMost(1.0f)
            } else if (drawerAnimProgress > targetAnim) {
                drawerAnimProgress = (drawerAnimProgress - 0.22f).coerceAtLeast(0.0f)
            }

            renderStageFrame()
        }
        syncTimer?.start()
    }

    fun renderStageFrame() {
        val sc = try { stageCanvas } catch (_: Throwable) { null } ?: return
        val w = contentPane.width.coerceAtLeast(320)
        val h = contentPane.height.coerceAtLeast(240)

        val currentBuf = uiBuffer
        val buf = if (currentBuf == null || currentBuf.width != w || currentBuf.height != h) {
            val newBuf = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
            uiBuffer = newBuf
            newBuf
        } else {
            currentBuf
        }

        val g2 = buf.createGraphics()
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)

            if (hasActiveVideo) {
                g2.composite = AlphaComposite.Clear
                g2.fillRect(0, 0, w, h)
                g2.composite = AlphaComposite.SrcOver
            } else {
                sc.drawBackground(g2, w, h)
            }

            sc.paintStage(g2, w, h)
        } finally {
            g2.dispose()
        }

        if (jfxPanel != null) {
            if (!isFxFrameRendering) {
                isFxFrameRendering = true
                val converted = SwingFXUtils.toFXImage(buf, fxImage)
                fxImage = converted
                Platform.runLater {
                    try {
                        fxOverlayImageView?.image = converted
                        fxDimmerRect?.let { rect ->
                            if (hasActiveVideo) {
                                val dimmer = stageSettings.bgvDimmerLevel.coerceIn(0.1f, 0.85f).toDouble()
                                rect.fill = javafx.scene.paint.Color.rgb(0, 0, 0, dimmer)
                                rect.isVisible = true
                            } else {
                                rect.isVisible = false
                            }
                        }
                    } finally {
                        isFxFrameRendering = false
                    }
                }
            }
        }
    }

    inner class StageCanvas : JPanel() {
        private var bgHue = 0.6f

        init {
            background = Color(0x05, 0x08, 0x11)
            isDoubleBuffered = true
        }

        override fun paintComponent(g: Graphics) {
            super.paintComponent(g)
            val g2 = g as Graphics2D
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)

            val w = width
            val h = height
            drawBackground(g2, w, h)
            paintStage(g2, w, h)
        }

        fun paintStage(g2: Graphics2D, w: Int, h: Int) {
            val state = midiPlayer.playbackState.value

            // 1. TOP HUD LAYER (Modulated by hudAlpha for 10-Foot Stage Mode)
            if (hudAlpha > 0.02f) {
                val oldComp = g2.composite
                g2.composite = AlphaComposite.getInstance(AlphaComposite.SRC_OVER, hudAlpha)
                drawTopFloatingControls(g2, w, h, state)
                drawCoinCreditsBadge(g2, w, h, state)
                drawDifficultyBadge(g2, w, h, state.isCoinMode)
                drawLiveMicAndScoreBadge(g2, w, h)
                g2.composite = oldComp
            } else if (stageSettings.is10FootStageModeEnabled && state.isPlaying) {
                // Floating Concert Stage Capsule
                drawFloatingConcertCapsule(g2, w, h, state, 1f - hudAlpha)
            }

            // 2. IDLE CENTER STAGE DISPLAY: "SELECT A SONG" + "000000" (Photo 2 & Photo 1 right area)
            if (!state.isPlaying && state.activeLine == null) {
                drawIdleSelectSongStage(g2, w, h)
            }

            // 3. FLOATING ARCADE HUD TOAST NOTIFICATION
            val hud = midiPlayer.hudMessage.value
            if (!hud.isNullOrBlank()) {
                drawArcadeHudBanner(g2, w, h, hud)
            }

            // 4. FLOATING ARCADE HUD TOAST NOTIFICATION (Countdown images removed for instant lyric start)

            // 5. REAL-TIME VOCAL PITCH & ACCURACY GUIDE (If enabled in settings)
            if (!state.isScoreVisible && state.isPlaying && stageSettings.isPitchGuideEnabled) {
                drawLivePitchGuide(g2, w, h)
            }

            // 6. 2-LINE SWEEPING LYRICS (During Active Song Playback)
            if (state.isPlaying && !state.isScoreVisible) {
                drawLyrics(g2, w, h, state)
            }

            // 7. CELEBRATORY ARCADE SCORE CARD
            if (state.isScoreVisible && state.scoreResult != null) {
                drawScoreCard(g2, w, h, state.scoreResult)
            }

            // 8. DIAL OVERLAY (when user is typing on Stage Screen)
            if (state.isPlaying && dialBuffer.isNotEmpty()) {
                drawDialOverlay(g2, w, h)
            }

            // 9. SLIDE-OUT 3D ARCADE LEFT CONSOLE (Photo 1)
            if (drawerAnimProgress > 0.01f) {
                drawArcadeSideDrawer(g2, w, h, state)
            }

            // 10. 3D DRAWER EDGE TOGGLE TAB (Only when drawer is open, docked right beside drawer)
            drawDrawerToggleTab(g2, w, h)

            // 11. WIRELESS SMARTPHONE QR CODE REMOTE DIALOG (Matches KaraokeQrRemoteDialog.kt)
            if (isQrModalOpen) {
                drawQrRemoteDialog(g2, w, h)
            }

            // 12. PERSISTENT HALL OF FAME LEADERBOARD DIALOG
            if (isHallOfFameModalOpen) {
                drawHallOfFameDialog(g2, w, h)
            }
        }

        private fun drawDrawerToggleTab(g2: Graphics2D, w: Int, h: Int) {
            val drawerW = 400f
            val drawerX = (drawerAnimProgress - 1f) * drawerW
            val toggleY = 58
            val toggleSize = 36f

            if (drawerAnimProgress > 0.15f) {
                // Drawer is visible: draw collapse tab on the right border of the drawer (matching APK KaraokeScreen.kt line 4543)
                val toggleX = (drawerX + drawerW + 4f).toInt()
                drawerToggleBounds = Rectangle(toggleX, toggleY, toggleSize.toInt(), toggleSize.toInt())

                draw3DCircleButton(
                    g2, toggleX.toFloat(), toggleY.toFloat(), toggleSize,
                    topColor = Color(0x2A, 0x42, 0x68),
                    bottomColor = Color(0x11, 0x1A, 0x2C),
                    rimColor = Color(0x00, 0xF5, 0xFF)
                ) { cx, cy ->
                    // Drop shadow
                    g2.color = Color(0, 0, 0, 160)
                    g2.fillPolygon(
                        intArrayOf((cx + 5f).toInt() + 1, (cx + 5f).toInt() + 1, (cx - 5f).toInt() + 1),
                        intArrayOf((cy - 7f).toInt() + 1, (cy + 7f).toInt() + 1, cy.toInt() + 1),
                        3
                    )
                    // Crisp Neon Cyan Vector Left Arrow (◀)
                    g2.color = Color(0x00, 0xF5, 0xFF)
                    g2.fillPolygon(
                        intArrayOf((cx + 5f).toInt(), (cx + 5f).toInt(), (cx - 5f).toInt()),
                        intArrayOf((cy - 7f).toInt(), (cy + 7f).toInt(), cy.toInt()),
                        3
                    )
                }
            } else {
                // Drawer is collapsed: NO EDGE BUTTON ON SCREEN! 100% clean video!
                drawerToggleBounds = null
            }
        }

        fun drawBackground(g2: Graphics2D, w: Int, h: Int) {
            if (hasActiveVideo) {
                val dimmer = stageSettings.bgvDimmerLevel.coerceIn(0.1f, 0.85f)
                val alpha1 = (dimmer * 180).toInt().coerceIn(0, 255)
                val alpha2 = (dimmer * 255).toInt().coerceIn(0, 255)
                val c1 = Color(0, 0, 0, alpha1)
                val c2 = Color(0, 0, 0, alpha2)
                g2.paint = GradientPaint(0f, 0f, c1, 0f, h.toFloat(), c2)
                g2.fillRect(0, 0, w, h)
            } else {
                bgHue = (bgHue + 0.0005f) % 1.0f
                val c1 = Color.getHSBColor(bgHue, 0.85f, 0.12f)
                val c2 = Color.getHSBColor((bgHue + 0.2f) % 1.0f, 0.9f, 0.05f)
                val gp = GradientPaint(0f, 0f, c1, w.toFloat(), h.toFloat(), c2)
                g2.paint = gp
                g2.fillRect(0, 0, w, h)

                // Ambient stage light rays
                g2.color = Color(255, 255, 255, 12)
                for (i in 0 until 5) {
                    val x = (w / 6) * (i + 1)
                    g2.fillPolygon(intArrayOf(x - 40, x + 40, x + 160, x - 160), intArrayOf(0, 0, h, h), 4)
                }
            }
        }

        // ====================================================================================
        // IDLE CENTER STAGE: "SELECT A SONG" + "000000" (Permanently Centered on Screen)
        // ====================================================================================
        private fun drawIdleSelectSongStage(g2: Graphics2D, w: Int, h: Int) {
            val centerY = (h * 0.48f).toInt()

            // 1. "SELECT A SONG" Title in Vivid Amber Gold permanently centered
            val titleText = "SELECT A SONG"
            val titleFont = Font("Segoe UI", Font.BOLD, (h * 0.055f).toInt().coerceIn(24, 46))
            g2.font = titleFont
            val fmTitle = g2.fontMetrics
            val titleW = fmTitle.stringWidth(titleText)
            val titleX = ((w - titleW) / 2).toInt()
            val titleY = centerY - 14

            drawThickOutlinedText(g2, titleText, titleX, titleY, Color(0xFF, 0xE6, 0x00), Color.BLACK, stroke = 6)

            // 2. 6-Digit Counter "000000" in Glowing Digital 3D Font permanently centered
            val isDialing = dialBuffer.isNotEmpty()
            val counterText = if (isDialing) dialBuffer.padStart(6, '0') else "000000"
            val digitColor = if (isDialing) Color(0xFF, 0xE6, 0x00) else Color(0x00, 0xF5, 0xA0)

            val counterFont = Font("Courier New", Font.BOLD, (h * 0.085f).toInt().coerceIn(36, 72))
            g2.font = counterFont
            val fmCounter = g2.fontMetrics
            val counterW = fmCounter.stringWidth(counterText)
            val counterX = ((w - counterW) / 2).toInt()
            val counterY = titleY + fmTitle.height + 26

            drawThickOutlinedText(g2, counterText, counterX, counterY, digitColor, Color.BLACK, stroke = 8)

            // 3. Dialed Song Title & Artist Preview permanently centered
            val num = dialBuffer.toIntOrNull()
            val song = if (num != null) repository.findSongByNumber(num) else null
            if (song != null) {
                val previewFont = Font("Segoe UI", Font.BOLD, 22)
                g2.font = previewFont
                val fmp = g2.fontMetrics
                val pText = "${song.title} — ${song.artist}"
                val pw = fmp.stringWidth(pText)
                val px = ((w - pw) / 2).toInt()
                val py = counterY + 38
                drawOutlinedText(g2, pText, px, py, Color.WHITE, Color.BLACK)

                val hintFont = Font("Segoe UI", Font.BOLD, 14)
                g2.font = hintFont
                val fmh = g2.fontMetrics
                val hText = "Press ENTER or ▶ on Keypad to Sing!"
                val hw = fmh.stringWidth(hText)
                val hx = ((w - hw) / 2).toInt()
                val hy = py + 26
                drawOutlinedText(g2, hText, hx, hy, Color(0x00, 0xF5, 0xA0), Color.BLACK)
            } else if (isDialing) {
                val hintFont = Font("Segoe UI", Font.PLAIN, 15)
                g2.font = hintFont
                val fmh = g2.fontMetrics
                val hText = "Song not found. Keep dialing 6 digits..."
                val hw = fmh.stringWidth(hText)
                val hx = ((w - hw) / 2).toInt()
                val hy = counterY + 36
                drawOutlinedText(g2, hText, hx, hy, Color(0xEF, 0x9A, 0x9A), Color.BLACK)
            }
        }

        // ====================================================================================
        // TOP 3D FLOATING CIRCLE BUTTONS (Matches APK TopHeaderBar: Keypad & QrCode2)
        // ====================================================================================
        private fun drawTopFloatingControls(g2: Graphics2D, w: Int, h: Int, state: DesktopMidiPlayer.State) {
            // Circle 1: [ 🎛️ Keypad Dialpad ] (Top-Left, 3D Raised Bevel Circle, matches APK TopHeaderCircleButton)
            keypadCircleBounds = Rectangle(20, 16, 42, 42)
            draw3DCircleButton(
                g2, 20f, 16f, 42f,
                topColor = Color(0x2A, 0x3D, 0x5E),
                bottomColor = Color(0x11, 0x1A, 0x2C),
                rimColor = if (isDrawerOpen) Color(0xFF, 0xE6, 0x00) else Color(0x00, 0xF5, 0xA0),
                isPressed = isDrawerOpen
            ) { cx, cy ->
                // 3x3 dialpad icon dots with 3D drop shadow
                g2.color = Color(0, 0, 0, 120)
                for (dr in 0..2) {
                    for (dc in 0..2) {
                        g2.fillRect((cx - 9 + (dc * 7)).toInt() + 1, (cy - 9 + (dr * 7)).toInt() + 1, 5, 5)
                    }
                }
                g2.color = if (isDrawerOpen) Color(0xFF, 0xE6, 0x00) else Color(0x00, 0xF5, 0xA0)
                for (dr in 0..2) {
                    for (dc in 0..2) {
                        g2.fillRect((cx - 9 + (dc * 7)).toInt(), (cy - 9 + (dr * 7)).toInt(), 5, 5)
                    }
                }
            }

            // Circle 2: [ 📱 QR Code Remote ] (Top-Left, 3D Raised Bevel Circle, matches APK TopHeaderCircleButton)
            qrCircleBounds = Rectangle(72, 16, 42, 42)
            draw3DCircleButton(
                g2, 72f, 16f, 42f,
                topColor = Color(0x2A, 0x3D, 0x5E),
                bottomColor = Color(0x11, 0x1A, 0x2C),
                rimColor = if (isQrModalOpen) Color(0xFF, 0xE6, 0x00) else Color(0x00, 0xF5, 0xFF),
                isPressed = isQrModalOpen
            ) { cx, cy ->
                val tint = if (isQrModalOpen) Color(0xFF, 0xE6, 0x00) else Color(0x00, 0xF5, 0xFF)
                // 3D Drop shadow
                drawQrIcon(g2, cx + 1f, cy + 1f, Color(0, 0, 0, 140))
                // Crisp Neon Cyan QrCode2 Icon
                drawQrIcon(g2, cx, cy, tint)
            }

            // Circle 3: [ 🏆 Hall of Fame ] (Top-Left 3D Button)
            hallOfFameCircleBounds = Rectangle(124, 16, 42, 42)
            draw3DCircleButton(
                g2, 124f, 16f, 42f,
                topColor = Color(0x2A, 0x3D, 0x5E),
                bottomColor = Color(0x11, 0x1A, 0x2C),
                rimColor = if (isHallOfFameModalOpen) Color(0xFF, 0xE6, 0x00) else Color(0xFF, 0xD7, 0x00),
                isPressed = isHallOfFameModalOpen
            ) { cx, cy ->
                val tint = if (isHallOfFameModalOpen) Color(0xFF, 0xE6, 0x00) else Color(0xFF, 0xD7, 0x00)
                drawTrophyIcon(g2, cx, cy, tint)
            }

            // Current Playing Song Marquee Pill (If song is active)
            if (state.isPlaying) {
                val song = state.currentSong
                val title = song?.title ?: "BOS-SING ARCADIA KARAOKE"
                val artist = song?.artist ?: ""
                val numStr = if (song != null) String.format("%06d", song.songNumber) else ""

                val pillX = 178f
                val pillY = 16f
                val rightOffset = if (state.isCoinMode) 530f else 360f
                val pillW = (w - 178f - rightOffset).coerceIn(160f, 480f)
                val pillH = 46f

                // 3D Glass Pill Container
                g2.color = Color(0, 0, 0, 100)
                g2.fill(RoundRectangle2D.Float(pillX, pillY + 2f, pillW, pillH, 22f, 22f))
                g2.paint = GradientPaint(pillX, pillY, Color(0x1F, 0x2A, 0x40, 220), pillX, pillY + pillH, Color(0x0D, 0x14, 0x24, 240))
                g2.fill(RoundRectangle2D.Float(pillX, pillY, pillW, pillH, 22f, 22f))
                g2.color = Color(0x00, 0xBF, 0xFF)
                g2.stroke = BasicStroke(1.8f)
                g2.draw(RoundRectangle2D.Float(pillX, pillY, pillW, pillH, 22f, 22f))

                g2.font = Font("Segoe UI", Font.BOLD, 15)
                g2.color = Color(0x00, 0xF5, 0xA0)
                val numW = g2.fontMetrics.stringWidth("[$numStr] ")
                g2.drawString("[$numStr] ", pillX + 16, pillY + 29)

                g2.color = Color.WHITE
                val fullTitle = "$title — $artist"
                val clipped = if (g2.fontMetrics.stringWidth(fullTitle) > pillW - numW - 28) fullTitle.take(30) + "..." else fullTitle
                g2.drawString(clipped, pillX + 16 + numW, pillY + 29)
            }
        }

        private fun drawQrIcon(g2: Graphics2D, cx: Float, cy: Float, color: Color) {
            g2.color = color
            g2.stroke = BasicStroke(1.8f)

            // Top-Left Finder Square
            g2.drawRect((cx - 9f).toInt(), (cy - 9f).toInt(), 7, 7)
            g2.fillRect((cx - 7f).toInt(), (cy - 7f).toInt(), 3, 3)

            // Top-Right Finder Square
            g2.drawRect((cx + 2f).toInt(), (cy - 9f).toInt(), 7, 7)
            g2.fillRect((cx + 4f).toInt(), (cy - 7f).toInt(), 3, 3)

            // Bottom-Left Finder Square
            g2.drawRect((cx - 9f).toInt(), (cy + 2f).toInt(), 7, 7)
            g2.fillRect((cx - 7f).toInt(), (cy + 4f).toInt(), 3, 3)

            // Data modules
            g2.fillRect((cx + 3f).toInt(), (cy + 3f).toInt(), 3, 3)
            g2.fillRect((cx + 7f).toInt(), (cy + 3f).toInt(), 2, 2)
            g2.fillRect((cx + 3f).toInt(), (cy + 7f).toInt(), 2, 2)
            g2.fillRect((cx + 6f).toInt(), (cy + 6f).toInt(), 3, 3)
            g2.fillRect((cx - 1f).toInt(), (cy - 1f).toInt(), 2, 2)
        }

        private fun drawTrophyIcon(g2: Graphics2D, cx: Float, cy: Float, color: Color) {
            val dropG2 = g2.create() as Graphics2D
            try {
                dropG2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                
                // 3D Drop Shadow
                dropG2.color = Color(0, 0, 0, 140)
                val shadowX = cx + 1f
                val shadowY = cy + 1f
                dropG2.fillRect((shadowX - 6).toInt(), (shadowY + 5).toInt(), 12, 3)
                dropG2.fillRect((shadowX - 2).toInt(), (shadowY + 2).toInt(), 4, 4)
                dropG2.fillPolygon(
                    intArrayOf((shadowX - 8).toInt(), (shadowX + 8).toInt(), (shadowX + 5).toInt(), (shadowX - 5).toInt()),
                    intArrayOf((shadowY - 8).toInt(), (shadowY - 8).toInt(), (shadowY + 2).toInt(), (shadowY + 2).toInt()),
                    4
                )

                // Main Icon
                dropG2.color = color
                dropG2.fillRect((cx - 6).toInt(), (cy + 5).toInt(), 12, 3)
                dropG2.fillRect((cx - 2).toInt(), (cy + 2).toInt(), 4, 4)
                dropG2.fillPolygon(
                    intArrayOf((cx - 8).toInt(), (cx + 8).toInt(), (cx + 5).toInt(), (cx - 5).toInt()),
                    intArrayOf((cy - 8).toInt(), (cy - 8).toInt(), (cy + 2).toInt(), (cy + 2).toInt()),
                    4
                )
                dropG2.stroke = BasicStroke(1.5f)
                dropG2.drawArc((cx - 10).toInt(), (cy - 7).toInt(), 5, 6, 90, 180)
                dropG2.drawArc((cx + 5).toInt(), (cy - 7).toInt(), 5, 6, 270, 180)
            } finally {
                dropG2.dispose()
            }
        }

        private fun getOrCreateQrCodeImage(url: String, size: Int = 210): BufferedImage? {
            if (qrCodeImage != null && lastQrUrl == url) return qrCodeImage
            return try {
                val hints = EnumMap<EncodeHintType, Any>(EncodeHintType::class.java)
                hints[EncodeHintType.MARGIN] = 1
                val bitMatrix = QRCodeWriter().encode(url, BarcodeFormat.QR_CODE, size, size, hints)
                val img = BufferedImage(size, size, BufferedImage.TYPE_INT_RGB)
                for (y in 0 until size) {
                    for (x in 0 until size) {
                        img.setRGB(x, y, if (bitMatrix.get(x, y)) java.awt.Color.BLACK.rgb else java.awt.Color.WHITE.rgb)
                    }
                }
                qrCodeImage = img
                lastQrUrl = url
                img
            } catch (_: Exception) {
                null
            }
        }

        private fun drawQrRemoteDialog(g2: Graphics2D, w: Int, h: Int) {
            val cardW = 340f
            val cardH = 430f
            val cardX = (w - cardW) / 2f
            val cardY = (h - cardH) / 2f
            qrModalBounds = Rectangle(cardX.toInt(), cardY.toInt(), cardW.toInt(), cardH.toInt())

            // Dark backdrop scrim
            g2.color = Color(0, 0, 0, 160)
            g2.fillRect(0, 0, w, h)

            // 3D Rounded Dialog Container
            g2.color = Color(16, 24, 40, 250)
            g2.fill(RoundRectangle2D.Float(cardX, cardY, cardW, cardH, 24f, 24f))
            g2.color = Color(0x00, 0xF5, 0xFF)
            g2.stroke = BasicStroke(2.2f)
            g2.draw(RoundRectangle2D.Float(cardX, cardY, cardW, cardH, 24f, 24f))

            // Header: [ ⛶ ] Scan with Phone
            val iconX = cardX + 32f
            val iconY = cardY + 28f
            drawQrIcon(g2, iconX, iconY, Color(0x00, 0xF5, 0xFF))

            g2.font = Font("Segoe UI", Font.BOLD, 18)
            g2.color = Color.WHITE
            g2.drawString("Scan with Phone", cardX + 54f, cardY + 34f)

            // Close button [ ✕ ]
            val closeX = cardX + cardW - 38f
            val closeY = cardY + 16f
            qrCloseBounds = Rectangle(closeX.toInt(), closeY.toInt(), 24, 24)
            draw3DCircleButton(g2, closeX, closeY, 24f, Color(0xEF, 0x53, 0x50), Color(0xC6, 0x28, 0x28), Color(0xFF, 0x8A, 0x80)) { cx, cy ->
                g2.font = Font("Segoe UI", Font.BOLD, 12)
                g2.color = Color.WHITE
                g2.drawString("✕", (cx - 4f).toInt(), (cy + 4f).toInt())
            }

            // High-contrast QR Code Image
            val url = server?.serverUrl ?: "http://127.0.0.1:8080"
            val fullQrUrl = if (url.contains("?")) "$url&qr=1" else "$url/?qr=1"
            val qrImg = getOrCreateQrCodeImage(fullQrUrl, size = 210)

            val qrCardX = cardX + (cardW - 226f) / 2f
            val qrCardY = cardY + 58f
            g2.color = Color.WHITE
            g2.fill(RoundRectangle2D.Float(qrCardX, qrCardY, 226f, 226f, 16f, 16f))
            if (qrImg != null) {
                g2.drawImage(qrImg, (qrCardX + 8).toInt(), (qrCardY + 8).toInt(), 210, 210, null)
            }

            // IP Address Badge
            val badgeY = qrCardY + 242f
            g2.font = Font("Courier New", Font.BOLD, 15)
            g2.color = Color(0x00, 0xF5, 0xA0)
            val urlW = g2.fontMetrics.stringWidth(url)
            g2.drawString(url, cardX + (cardW - urlW) / 2f, badgeY)

            // Instructions
            g2.font = Font("Segoe UI", Font.PLAIN, 12)
            g2.color = Color(180, 195, 215)
            val inst1 = "Connect phone to Wi-Fi, open camera"
            val inst2 = "and scan to search & reserve songs!"
            val w1 = g2.fontMetrics.stringWidth(inst1)
            val w2 = g2.fontMetrics.stringWidth(inst2)
            g2.drawString(inst1, cardX + (cardW - w1) / 2f, badgeY + 22f)
            g2.drawString(inst2, cardX + (cardW - w2) / 2f, badgeY + 38f)

            // [ Done ] Button at Bottom
            val doneW = 120f
            val doneH = 34f
            val doneX = cardX + (cardW - doneW) / 2f
            val doneY = cardY + cardH - 50f
            qrDoneBounds = Rectangle(doneX.toInt(), doneY.toInt(), doneW.toInt(), doneH.toInt())

            draw3DButton(
                g2, text = "Done", x = doneX, y = doneY, w = doneW, h = doneH,
                topColor = Color(0x00, 0xAC, 0xC1), bottomColor = Color(0x00, 0x60, 0x64),
                rimColor = Color(0x00, 0xF5, 0xFF), fontSize = 13, cornerRadius = 8f
            )
        }

        private fun drawDifficultyBadge(g2: Graphics2D, w: Int, h: Int, isCoinMode: Boolean) {
            val difficulty = stageSettings.scoringDifficulty
            val label = when (difficulty) {
                "EASY" -> "★ EASY"
                "HARD" -> "★★★ HARD"
                else -> "★★ NORMAL"
            }
            val pillTop = when (difficulty) {
                "EASY" -> Color(0x1B, 0x5E, 0x20, 220)
                "HARD" -> Color(0x64, 0x1E, 0x16, 220)
                else -> Color(0x15, 0x43, 0x60, 220)
            }
            val pillBot = when (difficulty) {
                "EASY" -> Color(0x0C, 0x33, 0x10, 240)
                "HARD" -> Color(0x32, 0x0F, 0x0B, 240)
                else -> Color(0x0A, 0x21, 0x30, 240)
            }
            val textClr = when (difficulty) {
                "EASY" -> Color(0x00, 0xF5, 0xA0)
                "HARD" -> Color(0xFF, 0x52, 0x52)
                else -> Color(0x00, 0xF5, 0xFF)
            }

            val pillW = 106f
            val pillH = 46f
            val offsetRight = if (isCoinMode) (200f + 24f + 160f + 12f) else (200f + 24f)
            val pillX = w - offsetRight - pillW
            val pillY = 16f

            g2.color = Color(0, 0, 0, 100)
            g2.fill(RoundRectangle2D.Float(pillX, pillY + 2f, pillW, pillH, 22f, 22f))
            g2.paint = GradientPaint(pillX, pillY, pillTop, pillX, pillY + pillH, pillBot)
            g2.fill(RoundRectangle2D.Float(pillX, pillY, pillW, pillH, 22f, 22f))
            g2.color = textClr
            g2.stroke = BasicStroke(1.8f)
            g2.draw(RoundRectangle2D.Float(pillX, pillY, pillW, pillH, 22f, 22f))

            g2.font = Font("Segoe UI", Font.BOLD, 12)
            g2.color = textClr
            val tw = g2.fontMetrics.stringWidth(label)
            g2.drawString(label, pillX + (pillW - tw) / 2f, pillY + 28f)
        }

        private fun drawHallOfFameDialog(g2: Graphics2D, w: Int, h: Int) {
            val cardW = 540f
            val cardH = 500f
            val cardX = (w - cardW) / 2f
            val cardY = (h - cardH) / 2f
            hallOfFameModalBounds = Rectangle(cardX.toInt(), cardY.toInt(), cardW.toInt(), cardH.toInt())

            // Dark backdrop scrim
            g2.color = Color(0, 0, 0, 180)
            g2.fillRect(0, 0, w, h)

            // 3D Rounded Metallic Container
            g2.color = Color(10, 15, 26, 252)
            g2.fill(RoundRectangle2D.Float(cardX, cardY, cardW, cardH, 24f, 24f))
            g2.paint = GradientPaint(cardX, cardY, Color(255, 215, 0, 180), cardX + cardW, cardY + cardH, Color(255, 143, 0, 120))
            g2.stroke = BasicStroke(2.5f)
            g2.draw(RoundRectangle2D.Float(cardX, cardY, cardW, cardH, 24f, 24f))

            // Header: [ 🏆 ] HALL OF FAME LEADERBOARD
            g2.font = Font("Segoe UI", Font.BOLD, 20)
            drawOutlinedText(g2, "🏆 HALL OF FAME LEADERBOARD", (cardX + 24f).toInt(), (cardY + 38f).toInt(), Color(255, 215, 0), Color.BLACK)

            // Close button [ ✕ ]
            val closeX = cardX + cardW - 38f
            val closeY = cardY + 16f
            hallOfFameCloseBounds = Rectangle(closeX.toInt(), closeY.toInt(), 24, 24)
            draw3DCircleButton(g2, closeX, closeY, 24f, Color(0xEF, 0x53, 0x50), Color(0xC6, 0x28, 0x28), Color(0xFF, 0x8A, 0x80)) { cx, cy ->
                g2.font = Font("Segoe UI", Font.BOLD, 12)
                g2.color = Color.WHITE
                g2.drawString("✕", (cx - 4f).toInt(), (cy + 4f).toInt())
            }

            // Table Header Row: RANK | SINGER | SONG | SCORE
            val tableY = cardY + 56f
            g2.color = Color(20, 30, 48)
            g2.fill(RoundRectangle2D.Float(cardX + 16f, tableY, cardW - 32f, 28f, 6f, 6f))

            g2.font = Font("Segoe UI", Font.BOLD, 11)
            g2.color = Color(160, 180, 210)
            g2.drawString("RANK", cardX + 28f, tableY + 18f)
            g2.drawString("SINGER", cardX + 90f, tableY + 18f)
            g2.drawString("SONG TITLE", cardX + 220f, tableY + 18f)
            g2.drawString("SCORE", cardX + 450f, tableY + 18f)

            // Record Rows (Top 10 display inside scroll card)
            val records = cachedHallOfFameRecords
            if (records.isEmpty()) {
                g2.font = Font("Segoe UI", Font.BOLD, 14)
                g2.color = Color(140, 160, 190)
                val emptyStr = "🏆 No Hall of Fame records yet! Sing a song to rank #1!"
                val ew = g2.fontMetrics.stringWidth(emptyStr)
                g2.drawString(emptyStr, cardX + (cardW - ew) / 2f, cardY + 240f)
            } else {
                val rowH = 38f
                var ry = tableY + 34f
                val maxVisible = 10.coerceAtMost(records.size)

                for (i in 0 until maxVisible) {
                    val rec = records[i]
                    val rank = i + 1

                    // Metallic Gradient Color Badge for Top 3 vs Standard Ranks
                    val (rankBadge, rankBgTop, rankBgBot, rankBorder) = when (rank) {
                        1 -> Quadruple("🥇 #1", Color(255, 215, 0, 220), Color(255, 143, 0, 240), Color(255, 235, 130))
                        2 -> Quadruple("🥈 #2", Color(207, 216, 220, 220), Color(144, 164, 174, 240), Color(245, 245, 245))
                        3 -> Quadruple("🥉 #3", Color(255, 171, 64, 220), Color(230, 81, 0, 240), Color(255, 209, 128))
                        else -> Quadruple("#$rank", Color(25, 35, 55, 200), Color(15, 22, 35, 220), Color(45, 60, 90))
                    }

                    // Row Background Card
                    g2.paint = GradientPaint(cardX + 16f, ry, rankBgTop, cardX + 16f, ry + rowH, rankBgBot)
                    g2.fill(RoundRectangle2D.Float(cardX + 16f, ry, cardW - 32f, rowH - 4f, 8f, 8f))
                    g2.color = rankBorder
                    g2.stroke = BasicStroke(1.2f)
                    g2.draw(RoundRectangle2D.Float(cardX + 16f, ry, cardW - 32f, rowH - 4f, 8f, 8f))

                    // Rank Label
                    g2.font = Font("Segoe UI", Font.BOLD, 12)
                    g2.color = if (rank <= 3) Color.BLACK else Color(0x00, 0xF5, 0xFF)
                    g2.drawString(rankBadge, cardX + 26f, ry + 22f)

                    // Singer Name
                    g2.font = Font("Segoe UI", Font.BOLD, 13)
                    g2.color = Color.WHITE
                    val singerStr = rec.singerName.take(14)
                    g2.drawString(singerStr, cardX + 90f, ry + 22f)

                    // Song Title
                    g2.font = Font("Segoe UI", Font.PLAIN, 12)
                    g2.color = Color(220, 230, 245)
                    val titleStr = rec.songTitle.take(22)
                    g2.drawString(titleStr, cardX + 220f, ry + 22f)

                    // Score Badge
                    g2.font = Font("Segoe UI", Font.BOLD, 15)
                    g2.color = if (rec.score >= 95) Color(0xFF, 0xD7, 0x00) else if (rec.score >= 85) Color(0x00, 0xF5, 0xA0) else Color(0x00, 0xF5, 0xFF)
                    g2.drawString("${rec.score} PTS", cardX + 440f, ry + 23f)

                    ry += rowH
                }
            }
        }

        private fun drawFloatingConcertCapsule(g2: Graphics2D, w: Int, h: Int, state: DesktopMidiPlayer.State, alpha: Float) {
            if (alpha <= 0.02f) return
            val oldComp = g2.composite
            g2.composite = AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha)

            val song = state.currentSong
            val title = song?.title ?: "BOS-SING ARCADIA"
            val artist = song?.artist ?: ""
            val keyStr = if (state.currentKey != 0) " [Key: ${if (state.currentKey > 0) "+" else ""}${state.currentKey}]" else ""
            val nextSong = server?.reservationQueue?.firstOrNull()
            val nextStr = if (nextSong != null) " • Next: #${String.format("%06d", nextSong.number)} ${nextSong.title.take(14)}" else ""
            val label = "🎵 $title — $artist$keyStr$nextStr"

            g2.font = Font("Segoe UI", Font.BOLD, 13)
            val strW = g2.fontMetrics.stringWidth(label)
            val pillW = (strW + 36f).coerceIn(240f, 540f)
            val pillH = 36f
            val pillX = w - pillW - 24f
            val pillY = 16f

            g2.color = Color(8, 11, 18, 190)
            g2.fill(RoundRectangle2D.Float(pillX, pillY, pillW, pillH, 18f, 18f))
            g2.color = Color(0x00, 0xBF, 0xFF, 180)
            g2.stroke = BasicStroke(1.5f)
            g2.draw(RoundRectangle2D.Float(pillX, pillY, pillW, pillH, 18f, 18f))

            g2.color = Color(0xFF, 0xD7, 0x00)
            val clipped = if (g2.fontMetrics.stringWidth(label) > pillW - 24) label.take(45) + "..." else label
            g2.drawString(clipped, pillX + 16, pillY + 23)

            g2.composite = oldComp
        }

        private fun drawCoinCreditsBadge(g2: Graphics2D, w: Int, h: Int, state: DesktopMidiPlayer.State) {
            val credits = state.coinCredits
            val isBlinking = (System.currentTimeMillis() / 500) % 2 == 0L
            val badgeText = if (!state.isCoinMode) {
                "FREEPLAY MODE"
            } else if (credits > 0) {
                "CREDITS: ${String.format("%02d", credits)}"
            } else {
                if (isBlinking) "INSERT COIN" else "0 CREDITS"
            }
            val pillW = 160f
            val pillH = 46f
            val pillX = w - 200f - 24f - pillW - 12f
            val pillY = 16f

            g2.color = Color(0, 0, 0, 100)
            g2.fill(RoundRectangle2D.Float(pillX, pillY + 2f, pillW, pillH, 22f, 22f))
            g2.paint = GradientPaint(pillX, pillY, Color(0x1F, 0x2A, 0x40, 220), pillX, pillY + pillH, Color(0x0D, 0x14, 0x24, 240))
            g2.fill(RoundRectangle2D.Float(pillX, pillY, pillW, pillH, 22f, 22f))
            val borderColor = if (!state.isCoinMode) Color(0x00, 0xF5, 0xFF) else if (credits > 0) Color(0xFF, 0xD7, 0x00) else if (isBlinking) Color(0xE5, 0x39, 0x35) else Color(0xFF, 0x98, 0x00)
            g2.color = borderColor
            g2.stroke = BasicStroke(2f)
            g2.draw(RoundRectangle2D.Float(pillX, pillY, pillW, pillH, 22f, 22f))

            g2.font = Font("Segoe UI", Font.BOLD, 12)
            g2.color = if (!state.isCoinMode) Color(0x00, 0xF5, 0xFF) else if (credits > 0) Color(0xFF, 0xD7, 0x00) else Color.WHITE
            val tw = g2.fontMetrics.stringWidth(badgeText)
            g2.drawString(badgeText, pillX + (pillW - tw) / 2, pillY + 28)
        }

        private fun drawArcadeHudBanner(g2: Graphics2D, w: Int, h: Int, text: String) {
            val bannerW = (w * 0.48f).coerceIn(360f, 620f)
            val bannerH = 48f
            val bannerX = (w - bannerW) / 2f
            val bannerY = 78f

            g2.color = Color(0, 0, 0, 220)
            g2.fill(RoundRectangle2D.Float(bannerX, bannerY, bannerW, bannerH, 24f, 24f))
            g2.color = Color(0xFF, 0xD7, 0x00)
            g2.stroke = BasicStroke(2.5f)
            g2.draw(RoundRectangle2D.Float(bannerX, bannerY, bannerW, bannerH, 24f, 24f))

            g2.font = Font("Segoe UI", Font.BOLD, 18)
            val tw = g2.fontMetrics.stringWidth(text)
            val tx = bannerX + (bannerW - tw) / 2f
            val ty = bannerY + 31f
            drawOutlinedText(g2, text, tx.toInt(), ty.toInt(), Color(0xFF, 0xD7, 0x00), Color(0x33, 0x1A, 0x00))
        }

        private fun drawLiveMicAndScoreBadge(g2: Graphics2D, w: Int, h: Int) {
            val scoreState = midiPlayer.pitchScorer.scoreState.value
            val pillW = 200f
            val pillH = 46f
            val pillX = w - pillW - 24f
            val pillY = 16f

            g2.color = Color(0, 0, 0, 100)
            g2.fill(RoundRectangle2D.Float(pillX, pillY + 2f, pillW, pillH, 22f, 22f))
            g2.paint = GradientPaint(pillX, pillY, Color(0x1F, 0x2A, 0x40, 220), pillX, pillY + pillH, Color(0x0D, 0x14, 0x24, 240))
            g2.fill(RoundRectangle2D.Float(pillX, pillY, pillW, pillH, 22f, 22f))
            g2.color = if (scoreState.isMicEnabled) Color(0x00, 0xF5, 0xA0) else Color(0x54, 0x6E, 0x7A)
            g2.stroke = BasicStroke(2f)
            g2.draw(RoundRectangle2D.Float(pillX, pillY, pillW, pillH, 22f, 22f))

            if (scoreState.isMicEnabled) {
                g2.font = Font("Segoe UI", Font.BOLD, 13)
                g2.color = Color(0x00, 0xF5, 0xA0)
                g2.drawString("🎤 MIC", pillX + 14, pillY + 28)

                val vuX = pillX + 66
                val vuY = pillY + 16
                val level = scoreState.micLevel.coerceIn(0f, 1f)
                val activeSegments = (level * 4).toInt()

                for (s in 0 until 4) {
                    val segColor = when (s) {
                        0 -> Color(0x00, 0xF5, 0xA0)
                        1 -> Color(0x00, 0xBF, 0xFF)
                        2 -> Color(0xFF, 0xD7, 0x00)
                        else -> Color(0xE5, 0x39, 0x35)
                    }
                    g2.color = if (s <= activeSegments && level > 0.05f) segColor else Color(0x23, 0x30, 0x4A)
                    g2.fill(RoundRectangle2D.Float(vuX + (s * 8f), vuY, 5f, 14f, 2f, 2f))
                }

                val scoreStr = if (scoreState.runningScore > 0) "${scoreState.runningScore}" else "--"
                g2.font = Font("Courier New", Font.BOLD, 16)
                g2.color = Color(0xFF, 0xD7, 0x00)
                g2.drawString(scoreStr, pillX + 145, pillY + 29)
            } else {
                g2.font = Font("Segoe UI", Font.BOLD, 12)
                g2.color = Color(0x8F, 0x9C, 0xAE)
                g2.drawString("🎤 MIC OFF", pillX + 55, pillY + 28)
            }
        }

        private fun drawLivePitchRibbon(g2: Graphics2D, w: Int, h: Int) {
            val lyricsData = midiPlayer.playbackState.value.lyricsData
            val posMs = midiPlayer.playbackState.value.currentPositionMs
            val keyTranspose = midiPlayer.playbackState.value.currentKey

            val ribbonW = (w * 0.70f).coerceIn(400f, 900f)
            val ribbonH = 64f
            val ribbonX = (w - ribbonW) / 2f
            val ribbonY = (h * 0.38f)

            // Create isolated child graphics context to guarantee parent g2 state protection
            val ribbonG2 = g2.create() as Graphics2D
            try {
                ribbonG2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)

                // 1. Translucent Dark Acrylic Ribbon Container
                ribbonG2.color = Color(8, 12, 22, 190)
                ribbonG2.fill(RoundRectangle2D.Float(ribbonX, ribbonY, ribbonW, ribbonH, 12f, 12f))
                ribbonG2.color = Color(0x00, 0xBF, 0xFF, 120)
                ribbonG2.stroke = BasicStroke(1.2f)
                ribbonG2.draw(RoundRectangle2D.Float(ribbonX, ribbonY, ribbonW, ribbonH, 12f, 12f))

                // Playhead position at 33.33% from left
                val playheadX = ribbonX + (ribbonW * 0.3333f)

                // Safe rectangular clip inside ribbon bounds
                ribbonG2.clipRect(ribbonX.toInt() + 1, ribbonY.toInt() + 1, ribbonW.toInt() - 2, ribbonH.toInt() - 2)

                // 2. Draw Target Melody Note Pills (Cyan #00F5FF)
                val windowStart = posMs - 1000L
                val windowEnd = posMs + 2000L
                val visibleNotes = if (lyricsData.hasMelody) lyricsData.melodyNotes.filter { it.endMs >= windowStart && it.startMs <= windowEnd } else emptyList()

                // Center Y pitch range dynamically around active or upcoming melody note
                val activeNote = lyricsData.getActiveMelodyNote(posMs)
                val refNote = activeNote ?: visibleNotes.firstOrNull()
                val centerNote = if (refNote != null) (refNote.noteNumber + keyTranspose) else 60 // Middle C
                val minNote = centerNote - 8
                val maxNote = centerNote + 8
                val noteRange = (maxNote - minNote).coerceAtLeast(1)

                fun pitchToY(midiPitch: Float): Float {
                    val clamped = midiPitch.coerceIn(minNote.toFloat(), maxNote.toFloat())
                    val frac = (clamped - minNote) / noteRange.toFloat()
                    return (ribbonY + ribbonH - 10f) - (frac * (ribbonH - 20f))
                }

                if (visibleNotes.isNotEmpty()) {
                    for (note in visibleNotes) {
                        val transposed = (note.noteNumber + keyTranspose).coerceIn(0, 127)
                        val nx = playheadX + (((note.startMs - posMs) / 3000.0f) * ribbonW)
                        val nw = ((note.durationMs / 3000.0f) * ribbonW).coerceAtLeast(10f)
                        val ny = pitchToY(transposed.toFloat()) - 6f

                        ribbonG2.color = Color(0x00, 0xAC, 0xC1, 180)
                        ribbonG2.fill(RoundRectangle2D.Float(nx, ny, nw, 12f, 6f, 6f))
                        ribbonG2.color = Color(0x00, 0xF5, 0xFF)
                        ribbonG2.stroke = BasicStroke(1.2f)
                        ribbonG2.draw(RoundRectangle2D.Float(nx, ny, nw, 12f, 6f, 6f))
                    }
                }

                // 3. Draw Playhead Vertical Guide Line (Glowing Neon Cyan)
                ribbonG2.color = Color(0x00, 0xF5, 0xFF, 200)
                ribbonG2.stroke = BasicStroke(2f)
                ribbonG2.draw(java.awt.geom.Line2D.Float(playheadX, ribbonY, playheadX, ribbonY + ribbonH))

                // 4. Draw Singer Pitch Trajectory Points (Neon Green / Gold / Amber)
                val pitchHistory = midiPlayer.pitchScorer.getPitchHistorySnapshot()
                if (pitchHistory.isNotEmpty()) {
                    var prevX = -1f
                    var prevY = -1f

                    for (pt in pitchHistory) {
                        val ageMs = posMs - pt.timestampMs
                        if (ageMs in 0L..1000L) {
                            val px = playheadX - ((ageMs / 3000.0f) * ribbonW)
                            val py = pitchToY(pt.midiNote)

                            val ptColor = when (pt.rating) {
                                "PERFECT" -> Color(0xFF, 0xD7, 0x00)
                                "GOOD" -> Color(0x00, 0xF5, 0xA0)
                                else -> Color(0xFF, 0x98, 0x00)
                            }

                            if (ageMs < 50L && (pt.rating == "PERFECT" || pt.rating == "GOOD")) {
                                spawnPitchSparkles(playheadX, py, pt.rating == "PERFECT")
                            }

                            ribbonG2.color = ptColor
                            ribbonG2.fill(Ellipse2D.Float(px - 3f, py - 3f, 6f, 6f))

                            if (prevX > 0f && prevY > 0f && kotlin.math.abs(px - prevX) < 60f) {
                                ribbonG2.stroke = BasicStroke(2.5f)
                                ribbonG2.draw(java.awt.geom.Line2D.Float(prevX, prevY, px, py))
                            }

                            prevX = px
                            prevY = py
                        }
                    }
                }

                // 5. Draw 60 FPS Pitch Note Particle Sparkles
                updateAndDrawPitchParticles(ribbonG2)
            } finally {
                ribbonG2.dispose() // 100% clean restoration of parent g2 context
            }
        }

        private fun drawLivePitchGuide(g2: Graphics2D, w: Int, h: Int) {
            drawLivePitchRibbon(g2, w, h)

            val scoreState = midiPlayer.pitchScorer.scoreState.value
            if (!scoreState.isSinging || scoreState.rating == null) return

            val rating = scoreState.rating
            val badgeText = when (rating) {
                "PERFECT" -> "★ PERFECT ★"
                "GOOD" -> "★ GOOD ★"
                else -> "TRY AGAIN"
            }
            val badgeColor = when (rating) {
                "PERFECT" -> Color(0xFF, 0xD7, 0x00)
                "GOOD" -> Color(0x00, 0xF5, 0xA0)
                else -> Color(0xFF, 0x98, 0x00)
            }

            val badgeY = (h * 0.48f).toInt()
            g2.font = Font("Segoe UI", Font.BOLD, 22)
            val badgeW = g2.fontMetrics.stringWidth(badgeText)
            drawOutlinedText(g2, badgeText, (w - badgeW) / 2, badgeY, badgeColor, Color.BLACK)

            if (scoreState.targetNoteName != "--") {
                val guideY = badgeY + 24
                g2.font = Font("Segoe UI", Font.BOLD, 14)
                val guideText = "Voice: ${scoreState.singerNoteName}  |  Target: ${scoreState.targetNoteName}"
                val guideW = g2.fontMetrics.stringWidth(guideText)
                drawOutlinedText(g2, guideText, (w - guideW) / 2, guideY, Color.WHITE, Color.BLACK)
            }
        }

        private val countdownImages: Map<Int, Image> by lazy {
            val map = mutableMapOf<Int, Image>()
            val candidates = listOf(
                File("E:/BosSingKaraokePC/Assets/CountDown"),
                File("E:/BosSingKaraokePC/CountDown"),
                File(repository.activeBosSingDirectory ?: repository.resolveBosSingDirectory(), "Assets/CountDown"),
                File(repository.activeBosSingDirectory ?: repository.resolveBosSingDirectory(), "CountDown")
            )
            for (dir in candidates) {
                if (dir.exists()) {
                    for (i in 0..4) {
                        val file = File(dir, "Countdown_$i.png")
                        if (file.exists() && i !in map) {
                            try {
                                map[i] = ImageIcon(file.absolutePath).image
                            } catch (_: Exception) {}
                        }
                    }
                }
            }
            map
        }

        private fun drawCountdown(g2: Graphics2D, w: Int, h: Int, count: Int) {
            val img = countdownImages[count]
            if (img != null) {
                val origH = img.getHeight(null).coerceAtLeast(1)
                val origW = img.getWidth(null).coerceAtLeast(1)
                val targetH = (h * 0.22f).toInt().coerceAtLeast(64)
                val targetW = (origW * (targetH.toFloat() / origH)).toInt()
                val x = (w - targetW) / 2
                val y = (h * 0.24f).toInt()
                g2.drawImage(img, x, y, targetW, targetH, null)
                return
            }

            val ballSize = 56
            val gap = 18
            val totalW = (4 * ballSize) + (3 * gap)
            val startX = (w - totalW) / 2
            val y = (h * 0.28f).toInt()

            for (i in 4 downTo 1) {
                val idx = 4 - i
                val x = startX + (idx * (ballSize + gap))
                val isActive = (i == count)

                if (isActive) {
                    g2.color = Color(0xFF, 0xD7, 0x00, 100)
                    g2.fillOval(x - 6, y - 6, ballSize + 12, ballSize + 12)
                    g2.color = Color(0xFF, 0xD7, 0x00)
                } else if (i < count) {
                    g2.color = Color(0x00, 0xF5, 0xA0, 80)
                } else {
                    g2.color = Color(0x23, 0x30, 0x4A)
                }

                g2.fillOval(x, y, ballSize, ballSize)
                g2.color = Color.WHITE
                g2.font = Font("Segoe UI", Font.BOLD, 26)
                val sw = g2.fontMetrics.stringWidth(i.toString())
                g2.drawString(i.toString(), x + (ballSize - sw) / 2, y + 38)
            }
        }

        private fun drawLyrics(g2: Graphics2D, w: Int, h: Int, state: DesktopMidiPlayer.State) {
            val lyricsData = state.lyricsData
            val activeLine = state.activeLine
            val nextLine = state.nextLine

            // Determine active line's chronological index in song lyrics list
            val activeIdx = if (activeLine != null && lyricsData.lines.isNotEmpty()) {
                lyricsData.lines.indexOf(activeLine).coerceAtLeast(0)
            } else 0

            val isEvenActive = (activeIdx % 2 == 0)

            // Determine Top Line (Line 1) and Bottom Line (Line 2) text
            val activeText = activeLine?.text ?: "~ ~ ~"
            val nextText = nextLine?.text ?: ""

            val topTextRaw = if (isEvenActive) activeText else if (nextText.isNotBlank()) nextText else "~ ~ ~"
            val botTextRaw = if (!isEvenActive) activeText else if (nextText.isNotBlank()) nextText else "~ ~ ~"

            val topText = if (topTextRaw.isBlank()) "~ ~ ~" else topTextRaw
            val botText = if (botTextRaw.isBlank()) "~ ~ ~" else botTextRaw

            val baseSize = (h * 0.055f).coerceIn(20f, 44f)
            val desiredSize = (baseSize * stageSettings.lyricFontScale).coerceIn(18f, 62f)

            // Dynamic Font Bounds Protection to prevent overlapping or clipping
            val maxSpaceH = (h * 0.28f).toInt()
            val maxLineWidth = (w - 90f).coerceAtLeast(300f)
            var font = Font("Segoe UI", Font.BOLD, desiredSize.toInt())
            g2.font = font
            var fm = g2.fontMetrics

            while ((fm.stringWidth(topText) > maxLineWidth || fm.stringWidth(botText) > maxLineWidth || fm.height * 2 + 28 > maxSpaceH) && font.size > 16) {
                font = Font("Segoe UI", Font.BOLD, font.size - 2)
                g2.font = font
                fm = g2.fontMetrics
            }

            val topW = fm.stringWidth(topText)
            val botW = fm.stringWidth(botText)

            val topX = (w - topW) / 2
            val topY = (h * 0.64f).toInt()

            val lineSpacing = (fm.height * 1.32f).toInt().coerceAtLeast(38)
            val botX = (w - botW) / 2
            val botY = topY + lineSpacing

            val sweep = state.sweepProgress.coerceIn(0f, 1f)

            if (isEvenActive) {
                // Top Line is Active & Sweeping, Bottom Line is Subdued Next
                drawOutlinedText(g2, topText, topX, topY, Color(0x00, 0xBF, 0xFF), Color.BLACK)
                if (sweep > 0f) {
                    val clipW = (topW * sweep).toInt()
                    val oldClip = g2.clip
                    g2.clipRect(topX, topY - fm.ascent, clipW, fm.height + 8)
                    drawOutlinedText(g2, topText, topX, topY, stageSettings.highlightColor, stageSettings.outlineColor)
                    g2.clip = oldClip
                }
                drawOutlinedText(g2, botText, botX, botY, Color(0xCF, 0xD8, 0xDC), Color.BLACK)
            } else {
                // Bottom Line is Active & Sweeping, Top Line is Subdued Next
                drawOutlinedText(g2, topText, topX, topY, Color(0xCF, 0xD8, 0xDC), Color.BLACK)
                drawOutlinedText(g2, botText, botX, botY, Color(0x00, 0xBF, 0xFF), Color.BLACK)
                if (sweep > 0f) {
                    val clipW = (botW * sweep).toInt()
                    val oldClip = g2.clip
                    g2.clipRect(botX, botY - fm.ascent, clipW, fm.height + 8)
                    drawOutlinedText(g2, botText, botX, botY, stageSettings.highlightColor, stageSettings.outlineColor)
                    g2.clip = oldClip
                }
            }
        }

        private fun drawDialOverlay(g2: Graphics2D, w: Int, h: Int) {
            val num = dialBuffer.toIntOrNull()
            val song = if (num != null) repository.findSongByNumber(num) else null
            val dialStr = dialBuffer.padStart(6, '0')
            val label = if (song != null) "🎵 ${song.title} — ${song.artist}  (ENTER to Sing)" else "Song #$dialBuffer  (ENTER to Sing)"

            val boxW = (w * 0.55f).coerceIn(480f, 680f)
            val boxH = 50f
            val boxX = (w - boxW) / 2f
            val boxY = h - 72f

            g2.color = Color(0, 0, 0, 210)
            g2.fill(RoundRectangle2D.Float(boxX, boxY, boxW, boxH, 18f, 18f))
            g2.color = Color(0x00, 0xF5, 0xA0)
            g2.stroke = BasicStroke(2f)
            g2.draw(RoundRectangle2D.Float(boxX, boxY, boxW, boxH, 18f, 18f))

            g2.font = Font("Courier New", Font.BOLD, 22)
            g2.color = Color(0x00, 0xF5, 0xA0)
            g2.drawString("[$dialStr]", boxX + 16, boxY + 32)

            g2.font = Font("Segoe UI", Font.BOLD, 14)
            g2.color = Color.WHITE
            val maxLabel = if (label.length > 40) label.take(38) + "..." else label
            g2.drawString(maxLabel, boxX + 140, boxY + 31)
        }

        private fun drawOutlinedText(g2: Graphics2D, text: String, x: Int, y: Int, fill: Color, outline: Color) {
            g2.color = outline
            for (dx in -3..3) {
                for (dy in -3..3) {
                    if (dx != 0 || dy != 0) {
                        g2.drawString(text, x + dx, y + dy)
                    }
                }
            }
            g2.color = fill
            g2.drawString(text, x, y)
        }

        private fun drawThickOutlinedText(g2: Graphics2D, text: String, x: Int, y: Int, fill: Color, outline: Color, stroke: Int) {
            g2.color = outline
            for (dx in -stroke..stroke) {
                for (dy in -stroke..stroke) {
                    if (dx != 0 || dy != 0) {
                        g2.drawString(text, x + dx, y + dy)
                    }
                }
            }
            g2.color = fill
            g2.drawString(text, x, y)
        }

        private fun drawScoreCard(g2: Graphics2D, w: Int, h: Int, score: DesktopScoreResult) {
            val cardW = (w * 0.58f).coerceIn(460f, 720f)
            val cardH = (h * 0.62f).coerceIn(360f, 520f)
            val cardX = (w - cardW) / 2f
            val cardY = (h - cardH) / 2f

            g2.color = Color(0, 0, 0, 220)
            g2.fill(RoundRectangle2D.Float(cardX, cardY, cardW, cardH, 32f, 32f))
            g2.color = Color(0xFF, 0xD7, 0x00)
            g2.stroke = BasicStroke(3f)
            g2.draw(RoundRectangle2D.Float(cardX, cardY, cardW, cardH, 32f, 32f))

            g2.font = Font("Segoe UI", Font.BOLD, 22)
            g2.color = Color(0x00, 0xBF, 0xFF)
            val headerW = g2.fontMetrics.stringWidth("★ BOS-SING ARCADIA SCORE ★")
            g2.drawString("★ BOS-SING ARCADIA SCORE ★", (w - headerW) / 2, (cardY + 54).toInt())

            g2.font = Font("Courier New", Font.BOLD, (cardH * 0.32f).toInt())
            val scoreStr = score.score.toString()
            val scoreW = g2.fontMetrics.stringWidth(scoreStr)
            val scoreY = (cardY + (cardH * 0.55f)).toInt()
            drawOutlinedText(g2, scoreStr, (w - scoreW) / 2, scoreY, Color(0xFF, 0xD7, 0x00), Color(0x44, 0x22, 0x00))

            val starStr = "★".repeat(score.trophyCount)
            g2.font = Font("Segoe UI", Font.BOLD, 30)
            g2.color = Color(0x00, 0xF5, 0xA0)
            val starW = g2.fontMetrics.stringWidth(starStr)
            g2.drawString(starStr, (w - starW) / 2, (cardY + (cardH * 0.72f)).toInt())

            g2.font = Font("Segoe UI", Font.BOLD, 20)
            g2.color = Color.WHITE
            val greetW = g2.fontMetrics.stringWidth(score.greeting)
            g2.drawString(score.greeting, (w - greetW) / 2, (cardY + (cardH * 0.86f)).toInt())
        }

        // ====================================================================================
        // SLIDE-OUT 3D ARCADE LEFT CONSOLE (Matches Photo 1)
        // ====================================================================================
        private fun drawArcadeSideDrawer(g2: Graphics2D, w: Int, h: Int, state: DesktopMidiPlayer.State) {
            val drawerW = 400f
            val drawerX = (drawerAnimProgress - 1f) * drawerW
            val drawerH = h.toFloat()

            // 1. Frosted Midnight Navy Panel & Glowing Neon Border
            g2.color = Color(15, 22, 38, 250)
            g2.fill(RoundRectangle2D.Float(drawerX, 0f, drawerW, drawerH, 16f, 16f))
            g2.color = Color(0x00, 0xF5, 0xFF)
            g2.stroke = BasicStroke(2.0f)
            g2.draw(RoundRectangle2D.Float(drawerX, 0f, drawerW, drawerH, 16f, 16f))

            // 2. Top 4-Tab Header Bar: [ KEYPAD ] [ SEARCH ] [ QUEUE ] [ SETTINGS ] [ ✕ ]
            val tabs = arrayOf(
                "KEYPAD",
                "SEARCH",
                "QUEUE (${server?.reservationQueue?.size ?: 0})",
                "SETTINGS"
            )

            val tabW = 84f
            val tabH = 34f
            val startTabX = drawerX + 12f
            val tabY = 12f

            for (i in tabs.indices) {
                val isSel = (drawerTab == i)
                val tx = startTabX + (i * 88f)

                if (isSel) {
                    // Bright Yellow/Gold Highlight Pill (Matching Photo 1)
                    draw3DButton(
                        g2, text = tabs[i], x = tx, y = tabY, w = tabW, h = tabH,
                        topColor = Color(0xFF, 0xE6, 0x00, 70),
                        bottomColor = Color(0xB2, 0x96, 0x00, 120),
                        rimColor = Color(0xFF, 0xE6, 0x00),
                        textColor = Color(0xFF, 0xE6, 0x00),
                        fontSize = 11,
                        isPressed = true,
                        cornerRadius = 8f
                    )
                } else {
                    draw3DButton(
                        g2, text = tabs[i], x = tx, y = tabY, w = tabW, h = tabH,
                        topColor = Color(0x24, 0x33, 0x4E),
                        bottomColor = Color(0x13, 0x1B, 0x2C),
                        rimColor = Color(0x3B, 0x51, 0x78),
                        textColor = Color(160, 175, 195),
                        fontSize = 11,
                        cornerRadius = 8f
                    )
                }
            }

            // Close Button [ ✕ ]
            val closeX = drawerX + drawerW - 36f
            val closeY = 14f
            draw3DCircleButton(
                g2, closeX, closeY, 30f,
                topColor = Color(0xEF, 0x53, 0x50),
                bottomColor = Color(0xC6, 0x28, 0x28),
                rimColor = Color(0xFF, 0x8A, 0x80)
            ) { cx, cy ->
                g2.font = Font("Segoe UI", Font.BOLD, 14)
                g2.color = Color.WHITE
                g2.drawString("✕", (cx - 5f).toInt(), (cy + 5f).toInt())
            }

            // Horizontal Accent Separator
            g2.color = Color(40, 55, 80)
            g2.drawLine(drawerX.toInt() + 10, 52, (drawerX + drawerW - 10).toInt(), 52)

            // Render Active Tab
            when (drawerTab) {
                0 -> drawTabKeypad(g2, drawerX, drawerW, state)
                1 -> drawTabSearch(g2, drawerX, drawerW)
                2 -> drawTabQueue(g2, drawerX, drawerW)
                3 -> drawTabSettings(g2, drawerX, drawerW, state)
            }
        }

        // ══════════════════════════════════════════════════════════════════════════════════
        // TAB 0: KEYPAD (Exact Layout with 3D Tactile Arcade Buttons - Photo 1)
        // ══════════════════════════════════════════════════════════════════════════════════
        private fun drawTabKeypad(g2: Graphics2D, dx: Float, dw: Float, state: DesktopMidiPlayer.State) {
            // Row 1: Tuning Row: [ - KEY 0 + ] [ - TEM 0 + ] [ MEL: OFF ]
            val ty = 58f

            // Key Transpose Pill: [-] KEY +0 [+]
            val keyStr = if (state.currentKey > 0) "+${state.currentKey}" else "${state.currentKey}"
            draw3DTuningCapsule(g2, dx + 18, ty, 100f, 32f, "-", "KEY $keyStr", "+")

            // Tempo Pill: [-] TEM 0 [+]
            val temStr = if (state.currentTempo > 0) "+${state.currentTempo}" else "${state.currentTempo}"
            draw3DTuningCapsule(g2, dx + 126, ty, 100f, 32f, "-", "TEM $temStr", "+")

            // Melody Pill: [ MEL: OFF / ON ]
            val melStr = if (state.isMelodyMuted) "MEL: OFF" else "MEL: ON"
            val (melTop, melBot, melRim, melText) = if (state.isMelodyMuted) {
                Tuple4(Color(0x2A, 0x33, 0x44), Color(0x15, 0x1A, 0x24), Color(0x3B, 0x48, 0x5C), Color(160, 175, 195))
            } else {
                Tuple4(Color(0x1B, 0x5E, 0x20), Color(0x0C, 0x33, 0x10), Color(0x00, 0xE6, 0x76), Color(0x00, 0xF5, 0xA0))
            }
            draw3DButton(
                g2, text = melStr, x = dx + 234, y = ty, w = 148f, h = 32f,
                topColor = melTop, bottomColor = melBot, rimColor = melRim, textColor = melText, fontSize = 12
            )

            // Row 2: Quick Transport Controls: Vector-drawn 3D Arcade Buttons
            val ry = 98f
            val transW = 66f
            val transH = 32f
            draw3DTransportButton(g2, "SEARCH", dx + 18, ry, transW, transH)
            draw3DTransportButton(g2, "PREV", dx + 18 + 74, ry, transW, transH)
            draw3DTransportButton(g2, "PLAY_PAUSE", dx + 18 + 148, ry, transW, transH, state.isPlaying)
            draw3DTransportButton(g2, "NEXT", dx + 18 + 222, ry, transW, transH)
            draw3DTransportButton(g2, "STOP", dx + 18 + 296, ry, transW, transH)

            // Rows 3-6: 4x4 Keypad Grid (Matches Photo 1 with 3D Bevels)
            val startGridY = 140f
            val btnW = 86f
            val btnH = 44f
            val gapX = 6f
            val gapY = 6f

            val labels = arrayOf(
                arrayOf("1", "2", "3", "CHEER ♪"),
                arrayOf("4", "5", "6", "RSV LIST ≡"),
                arrayOf("7", "8", "9", "BGV 🎬"),
                arrayOf("▶ RESERVE", "0", "CANCEL ✕", "PRIORITY ★")
            )

            for (r in 0..3) {
                for (c in 0..3) {
                    val bx = dx + 18 + c * (btnW + gapX)
                    val by = startGridY + r * (btnH + gapY)
                    val lbl = labels[r][c]

                    val (topClr, botClr, rimClr) = when (lbl) {
                        "▶ RESERVE" -> Triple(Color(0x2E, 0x8B, 0x57), Color(0x14, 0x52, 0x2A), Color(0x00, 0xF5, 0xA0))
                        "CANCEL ✕" -> Triple(Color(0xF5, 0x7C, 0x00), Color(0xA0, 0x40, 0x00), Color(0xFF, 0xB7, 0x4D))
                        "CHEER ♪" -> Triple(Color(0xD8, 0x1B, 0x60), Color(0x88, 0x0E, 0x4F), Color(0xFF, 0x40, 0x81))
                        "RSV LIST ≡" -> Triple(Color(0x8E, 0x24, 0xAA), Color(0x4A, 0x14, 0x8C), Color(0xBA, 0x68, 0xC8))
                        "BGV 🎬" -> Triple(Color(0x00, 0xAC, 0xC1), Color(0x00, 0x60, 0x64), Color(0x00, 0xF5, 0xFF))
                        "PRIORITY ★" -> Triple(Color(0x1E, 0x88, 0xE5), Color(0x0D, 0x47, 0xA1), Color(0x64, 0xB5, 0xF6))
                        else -> Triple(Color(0x26, 0x35, 0x50), Color(0x12, 0x1A, 0x28), Color(0x45, 0x5A, 0x7E))
                    }

                    draw3DButton(
                        g2, text = lbl, x = bx, y = by, w = btnW, h = btnH,
                        topColor = topClr, bottomColor = botClr, rimColor = rimClr,
                        textColor = Color.WHITE,
                        fontSize = if (lbl.length > 2) 11 else 20
                    )
                }
            }

            // Row 7: Bottom Status / Dial Display Box (3D Inset Container)
            val boxY = 346f
            val boxW = 364f
            val boxH = 56f

            // Inset 3D Dark Well
            g2.color = Color(7, 10, 18)
            g2.fill(RoundRectangle2D.Float(dx + 18, boxY, boxW, boxH, 10f, 10f))
            g2.color = Color(0, 0, 0, 180)
            g2.stroke = BasicStroke(2f)
            g2.draw(RoundRectangle2D.Float(dx + 18, boxY, boxW, boxH, 10f, 10f))
            g2.color = Color(0x00, 0xF5, 0xA0)
            g2.stroke = BasicStroke(1.2f)
            g2.draw(RoundRectangle2D.Float(dx + 18, boxY, boxW, boxH, 10f, 10f))

            val dialStr = if (dialBuffer.isEmpty()) "000000" else dialBuffer.padStart(6, '0')
            val num = dialBuffer.toIntOrNull()
            val song = if (num != null) repository.findSongByNumber(num) else null

            g2.font = Font("Courier New", Font.BOLD, 24)
            g2.color = if (dialBuffer.isNotEmpty()) Color(0xFF, 0xE6, 0x00) else Color(0x00, 0xF5, 0xA0)
            g2.drawString(dialStr, dx + 32, boxY + 36)

            g2.font = Font("Segoe UI", Font.BOLD, 12)
            g2.color = Color.WHITE
            val previewText = song?.let { "${it.title.take(20)} — ${it.artist.take(14)}" } ?: "Dial 6-digit song #"
            g2.drawString(previewText, dx + 140, boxY + 34)
        }

        // ══════════════════════════════════════════════════════════════════════════════════
        // TAB 1: INSTANT SONGBOOK SEARCH (3D Search Deck with Active In-Line Search Bar)
        // ══════════════════════════════════════════════════════════════════════════════════
        private fun drawTabSearch(g2: Graphics2D, dx: Float, dw: Float) {
            // 1. In-Line Active Search Bar at sy = 58f, h = 36f
            val sy = 58f
            val searchBarW = 364f
            val searchBarH = 36f

            // Inset Dark Typing Well
            g2.color = Color(8, 12, 22)
            g2.fill(RoundRectangle2D.Float(dx + 18, sy, searchBarW, searchBarH, 8f, 8f))
            g2.color = if (searchQuery.isNotEmpty()) Color(0xFF, 0xE6, 0x00) else Color(0x00, 0xF5, 0xFF)
            g2.stroke = BasicStroke(1.6f)
            g2.draw(RoundRectangle2D.Float(dx + 18, sy, searchBarW, searchBarH, 8f, 8f))

            // Search Vector Icon on Left
            g2.color = Color(0x00, 0xF5, 0xFF)
            g2.stroke = BasicStroke(2f)
            g2.drawOval((dx + 28).toInt(), (sy + 11).toInt(), 9, 9)
            g2.drawLine((dx + 35).toInt(), (sy + 18).toInt(), (dx + 40).toInt(), (sy + 23).toInt())

            // Live Typing Text with Blinking Cursor
            g2.font = Font("Segoe UI", Font.BOLD, 13)
            val isCursorOn = (System.currentTimeMillis() / 450) % 2 == 0L
            if (searchQuery.isEmpty()) {
                g2.color = Color(140, 160, 185)
                val placeholder = "Type to search title, artist, or #..."
                g2.drawString(placeholder, dx + 46, sy + 23)
                if (isCursorOn) {
                    val cw = g2.fontMetrics.stringWidth(placeholder)
                    g2.color = Color(0x00, 0xF5, 0xFF)
                    g2.drawString("│", dx + 46 + cw + 2, sy + 23)
                }
            } else {
                g2.color = Color.WHITE
                val displayQuery = if (searchQuery.length > 28) searchQuery.takeLast(28) else searchQuery
                g2.drawString(displayQuery, dx + 46, sy + 23)
                if (isCursorOn) {
                    val cw = g2.fontMetrics.stringWidth(displayQuery)
                    g2.color = Color(0xFF, 0xE6, 0x00)
                    g2.drawString("│", dx + 46 + cw + 2, sy + 23)
                }

                // Clear Button [ ✕ ] on Right Side of Search Bar
                draw3DCircleButton(
                    g2, dx + 350, sy + 6, 24f,
                    topColor = Color(0xEF, 0x53, 0x50),
                    bottomColor = Color(0xC6, 0x28, 0x28),
                    rimColor = Color(0xFF, 0x8A, 0x80)
                ) { cx, cy ->
                    g2.font = Font("Segoe UI", Font.BOLD, 12)
                    g2.color = Color.WHITE
                    g2.drawString("✕", (cx - 4f).toInt(), (cy + 4f).toInt())
                }
            }

            // 2. Status & Paging Control Bar at y = 98f (8 items per page)
            val totalCount = searchResults.size
            val startIdx = if (totalCount == 0) 0 else searchScrollOffset + 1
            val endIdx = (searchScrollOffset + 8).coerceAtMost(totalCount)
            val counterText = if (totalCount == 0) "NO MATCHES FOUND" else "SONGS: $startIdx–$endIdx OF $totalCount"

            g2.font = Font("Segoe UI", Font.BOLD, 11)
            g2.color = Color(0xFF, 0xE6, 0x00)
            g2.drawString(counterText, dx + 22, 114f)

            // Paging Buttons [ ▲ ] and [ ▼ ]
            val canScrollUp = searchScrollOffset > 0
            val canScrollDown = searchScrollOffset + 8 < totalCount
            draw3DButton(
                g2, text = "▲", x = dx + 280, y = 98f, w = 45f, h = 24f,
                topColor = if (canScrollUp) Color(0x28, 0x38, 0x54) else Color(0x18, 0x20, 0x2E),
                bottomColor = if (canScrollUp) Color(0x14, 0x1E, 0x30) else Color(0x0E, 0x14, 0x20),
                rimColor = if (canScrollUp) Color(0x00, 0xF5, 0xFF) else Color(0x26, 0x33, 0x48),
                textColor = if (canScrollUp) Color.WHITE else Color(90, 105, 125),
                fontSize = 11, cornerRadius = 5f
            )
            draw3DButton(
                g2, text = "▼", x = dx + 335, y = 98f, w = 45f, h = 24f,
                topColor = if (canScrollDown) Color(0x28, 0x38, 0x54) else Color(0x18, 0x20, 0x2E),
                bottomColor = if (canScrollDown) Color(0x14, 0x1E, 0x30) else Color(0x0E, 0x14, 0x20),
                rimColor = if (canScrollDown) Color(0x00, 0xF5, 0xFF) else Color(0x26, 0x33, 0x48),
                textColor = if (canScrollDown) Color.WHITE else Color(90, 105, 125),
                fontSize = 11, cornerRadius = 5f
            )

            // 3. Results List with 3D Row Cards (8 items visible per page)
            val startY = 126
            val rowH = 46
            val visibleResults = searchResults.drop(searchScrollOffset).take(8)
            for (i in visibleResults.indices) {
                val ry = startY + (i * rowH)
                val s = visibleResults[i]

                g2.color = Color(0, 0, 0, 80)
                g2.fill(RoundRectangle2D.Float(dx + 18, ry.toFloat() + 2f, 364f, 42f, 8f, 8f))
                g2.paint = GradientPaint(dx + 18, ry.toFloat(), Color(0x1F, 0x2A, 0x40), dx + 18, (ry + 42).toFloat(), Color(0x11, 0x18, 0x28))
                g2.fill(RoundRectangle2D.Float(dx + 18, ry.toFloat(), 364f, 42f, 8f, 8f))
                g2.color = Color(40, 55, 80)
                g2.stroke = BasicStroke(1f)
                g2.draw(RoundRectangle2D.Float(dx + 18, ry.toFloat(), 364f, 42f, 8f, 8f))

                g2.font = Font("Courier New", Font.BOLD, 12)
                g2.color = Color(0x00, 0xF5, 0xA0)
                g2.drawString("#${String.format("%06d", s.songNumber)}", dx + 26, ry + 18f)

                g2.font = Font("Segoe UI", Font.BOLD, 12)
                g2.color = Color.WHITE
                g2.drawString(s.title.take(17), dx + 90, ry + 18f)

                g2.font = Font("Segoe UI", Font.PLAIN, 10)
                g2.color = Color(160, 175, 195)
                g2.drawString(s.artist.take(22), dx + 90, ry + 32f)

                // 3D +RSV Button
                draw3DButton(
                    g2, text = "+RSV", x = dx + 250, y = ry + 7f, w = 58f, h = 28f,
                    topColor = Color(0x2E, 0x8B, 0x57), bottomColor = Color(0x14, 0x52, 0x2A),
                    rimColor = Color(0x00, 0xF5, 0xA0), fontSize = 11, cornerRadius = 6f
                )

                // 3D ▶ Sing Button
                draw3DButton(
                    g2, text = "▶ Sing", x = dx + 316, y = ry + 7f, w = 62f, h = 28f,
                    topColor = Color(0x00, 0xAC, 0xC1), bottomColor = Color(0x00, 0x60, 0x64),
                    rimColor = Color(0x00, 0xF5, 0xFF), fontSize = 11, cornerRadius = 6f
                )
            }
        }

        // ══════════════════════════════════════════════════════════════════════════════════
        // TAB 2: LIVE RESERVED QUEUE (3D Playlist Cards with Paging)
        // ══════════════════════════════════════════════════════════════════════════════════
        private fun drawTabQueue(g2: Graphics2D, dx: Float, dw: Float) {
            val queue = server?.reservationQueue
            val count = queue?.size ?: 0

            g2.font = Font("Segoe UI", Font.BOLD, 13)
            g2.color = Color(0xFF, 0xE6, 0x00)
            g2.drawString("RESERVED PLAYLIST ($count Songs)", dx + 18, 76f)

            if (count > 6) {
                val canUp = queueScrollOffset > 0
                val canDown = queueScrollOffset + 6 < count
                draw3DButton(
                    g2, text = "▲", x = dx + 280, y = 58f, w = 45f, h = 26f,
                    topColor = if (canUp) Color(0x28, 0x38, 0x54) else Color(0x18, 0x20, 0x2E),
                    bottomColor = if (canUp) Color(0x14, 0x1E, 0x30) else Color(0x0E, 0x14, 0x20),
                    rimColor = if (canUp) Color(0x00, 0xF5, 0xFF) else Color(0x26, 0x33, 0x48),
                    textColor = if (canUp) Color.WHITE else Color(90, 105, 125),
                    fontSize = 11, cornerRadius = 5f
                )
                draw3DButton(
                    g2, text = "▼", x = dx + 335, y = 58f, w = 45f, h = 26f,
                    topColor = if (canDown) Color(0x28, 0x38, 0x54) else Color(0x18, 0x20, 0x2E),
                    bottomColor = if (canDown) Color(0x14, 0x1E, 0x30) else Color(0x0E, 0x14, 0x20),
                    rimColor = if (canDown) Color(0x00, 0xF5, 0xFF) else Color(0x26, 0x33, 0x48),
                    textColor = if (canDown) Color.WHITE else Color(90, 105, 125),
                    fontSize = 11, cornerRadius = 5f
                )
            }

            if (queue == null || queue.isEmpty()) {
                g2.font = Font("Segoe UI", Font.PLAIN, 13)
                g2.color = Color(160, 175, 195)
                g2.drawString("No songs reserved yet.", dx + 18, 120f)
                g2.drawString("Dial a number or search to add songs!", dx + 18, 142f)
                return
            }

            val startY = 96
            val rowH = 50
            synchronized(queue) {
                val visibleQueue = queue.drop(queueScrollOffset).take(6)
                for (i in visibleQueue.indices) {
                    val realIdx = queueScrollOffset + i
                    val ry = (startY + (i * rowH)).toFloat()
                    val q = visibleQueue[i]
                    val isNextSong = (realIdx == 0)

                    // Card Background Drop-Shadow & Metallic Dark Acrylic Fill
                    g2.color = Color(0, 0, 0, 90)
                    g2.fill(RoundRectangle2D.Float(dx + 18, ry + 2f, 364f, 44f, 8f, 8f))

                    val topCardColor = if (isNextSong) Color(0x26, 0x33, 0x4D) else Color(0x1F, 0x2A, 0x40)
                    val botCardColor = if (isNextSong) Color(0x15, 0x20, 0x33) else Color(0x11, 0x18, 0x28)
                    g2.paint = GradientPaint(dx + 18, ry, topCardColor, dx + 18, ry + 44f, botCardColor)
                    g2.fill(RoundRectangle2D.Float(dx + 18, ry, 364f, 44f, 8f, 8f))

                    // Border Rim: Gold highlight for #1 UP NEXT song, deep navy for subsequent songs
                    g2.color = if (isNextSong) Color(0xFF, 0xD7, 0x00) else Color(40, 58, 85)
                    g2.stroke = BasicStroke(if (isNextSong) 1.5f else 1f)
                    g2.draw(RoundRectangle2D.Float(dx + 18, ry, 364f, 44f, 8f, 8f))

                    // Index Badge / Rank Number
                    g2.font = Font("Segoe UI", Font.BOLD, 13)
                    g2.color = if (isNextSong) Color(0xFF, 0xD7, 0x00) else Color(0x00, 0xF5, 0xA0)
                    g2.drawString("#${realIdx + 1}", dx + 24, ry + 20f)

                    // Song Title
                    g2.font = Font("Segoe UI", Font.BOLD, 12)
                    g2.color = Color.WHITE
                    val displayTitle = if (q.title.length > 15) q.title.take(14) + "…" else q.title
                    g2.drawString(displayTitle, dx + 54, ry + 18f)

                    // Subtitle: Artist & Singer Attribution Badge
                    g2.font = Font("Segoe UI", Font.PLAIN, 10)
                    val displayArtist = if (q.artist.isNotBlank() && q.artist != "Unknown") q.artist.take(12) else ""
                    val subtitle = if (displayArtist.isNotEmpty()) "${displayArtist} • Singer: ${q.singerName.take(10)}" else "Singer: ${q.singerName.take(14)}"
                    g2.color = Color(160, 180, 205)
                    g2.drawString(subtitle, dx + 54, ry + 34f)

                    // 3D Play / Sing Now Button [▶] (Exact click bounds x in 250..292)
                    draw3DButton(
                        g2, text = "▶", x = dx + 250, y = ry + 8, w = 40f, h = 28f,
                        topColor = Color(0x00, 0xAC, 0xC1), bottomColor = Color(0x00, 0x60, 0x64),
                        rimColor = Color(0x00, 0xF5, 0xFF), fontSize = 12, cornerRadius = 6f
                    )

                    // 3D Remove Button [✕] (Exact click bounds x in 298..340)
                    draw3DButton(
                        g2, text = "✕", x = dx + 298, y = ry + 8, w = 40f, h = 28f,
                        topColor = Color(0xD8, 0x1B, 0x60), bottomColor = Color(0x88, 0x0E, 0x4F),
                        rimColor = Color(0xFF, 0x40, 0x81), fontSize = 12, cornerRadius = 6f
                    )

                    // 3D Priority Up Button [▲] (Exact click bounds x in 346..382)
                    draw3DButton(
                        g2, text = "▲", x = dx + 346, y = ry + 8, w = 34f, h = 28f,
                        topColor = Color(0xF5, 0x7C, 0x00), bottomColor = Color(0xA0, 0x40, 0x00),
                        rimColor = Color(0xFF, 0xB7, 0x4D), fontSize = 12, cornerRadius = 6f
                    )
                }

                // 3D Clear All Button at bottom
                val clearY = 415f
                draw3DButton(
                    g2, text = "CLEAR ALL RESERVED SONGS", x = dx + 18, y = clearY, w = 364f, h = 34f,
                    topColor = Color(0xB7, 0x1C, 0x1C), bottomColor = Color(0x5F, 0x09, 0x09),
                    rimColor = Color(0xEF, 0x53, 0x50), textColor = Color(0xFF, 0xCD, 0xD2), fontSize = 12, cornerRadius = 8f
                )
            }
        }

        // ══════════════════════════════════════════════════════════════════════════════════
        // TAB 3: MASTER STUDIO SETTINGS (3D Toggles & Stepper Cards - Matches APK)
        // ══════════════════════════════════════════════════════════════════════════════════
        private fun drawTabSettings(g2: Graphics2D, dx: Float, dw: Float, state: DesktopMidiPlayer.State) {
            val catTab = stageSettings.settingsCategoryTab

            // 1. Top Sub-Navigation Category Chips at Y = 56f, H = 30f
            val chipW = 118f
            val chipH = 30f
            val chipY = 56f

            // Chip 0: DISPLAY
            val isChip0 = (catTab == 0)
            draw3DButton(
                g2, text = "DISPLAY", x = dx + 16f, y = chipY, w = chipW, h = chipH,
                topColor = if (isChip0) Color(0x00, 0x60, 0x64) else Color(0x20, 0x2D, 0x44),
                bottomColor = if (isChip0) Color(0x00, 0x36, 0x3A) else Color(0x12, 0x1A, 0x28),
                rimColor = if (isChip0) Color(0x00, 0xF5, 0xFF) else Color(0x35, 0x48, 0x6A),
                textColor = if (isChip0) Color(0x00, 0xF5, 0xFF) else Color(160, 175, 195),
                fontSize = 11, isPressed = isChip0, cornerRadius = 6f
            )

            // Chip 1: AUDIO
            val isChip1 = (catTab == 1)
            draw3DButton(
                g2, text = "AUDIO", x = dx + 140f, y = chipY, w = chipW, h = chipH,
                topColor = if (isChip1) Color(0x1B, 0x5E, 0x20) else Color(0x20, 0x2D, 0x44),
                bottomColor = if (isChip1) Color(0x0C, 0x33, 0x10) else Color(0x12, 0x1A, 0x28),
                rimColor = if (isChip1) Color(0x00, 0xE6, 0x76) else Color(0x35, 0x48, 0x6A),
                textColor = if (isChip1) Color(0x00, 0xE6, 0x76) else Color(160, 175, 195),
                fontSize = 11, isPressed = isChip1, cornerRadius = 6f
            )

            // Chip 2: PARTY
            val isChip2 = (catTab == 2)
            draw3DButton(
                g2, text = "PARTY", x = dx + 264f, y = chipY, w = chipW, h = chipH,
                topColor = if (isChip2) Color(0x7F, 0x6A, 0x00) else Color(0x20, 0x2D, 0x44),
                bottomColor = if (isChip2) Color(0x4A, 0x3E, 0x00) else Color(0x12, 0x1A, 0x28),
                rimColor = if (isChip2) Color(0xFF, 0xE6, 0x00) else Color(0x35, 0x48, 0x6A),
                textColor = if (isChip2) Color(0xFF, 0xE6, 0x00) else Color(160, 175, 195),
                fontSize = 11, isPressed = isChip2, cornerRadius = 6f
            )

            // Thin Horizontal Separator
            g2.color = Color(35, 50, 75)
            g2.drawLine((dx + 16).toInt(), 92, (dx + 384).toInt(), 92)

            // 2. Active Category Rows (Direct Steppers with [ ◀ ] Value [ ▶ ])
            when (catTab) {
                0 -> { // 📺 DISPLAY & VIDEO (BGV)
                    // Row 0: Video BGV Dimmer (Y = 96f)
                    val dimPct = (stageSettings.bgvDimmerLevel * 100).toInt()
                    val dimLabel = if (dimPct <= 5) "0% (Crisp)" else if (dimPct in 35..45) "$dimPct% (Balanced)" else "$dimPct% (Dark)"
                    val dimColor = if (dimPct in 35..45) Color(0xFF, 0xE6, 0x00) else Color(0x00, 0xF5, 0xFF)
                    draw3DCompactSettingRow(g2, dx, 96f, "Video BGV Dimmer", dimLabel, dimColor)

                    // Row 1: 10-Foot Stage Mode (Y = 140f)
                    val stageLabel = if (stageSettings.is10FootStageModeEnabled) "ON (Auto-Hide)" else "OFF (Fixed)"
                    val stageColor = if (stageSettings.is10FootStageModeEnabled) Color(0x00, 0xF5, 0xFF) else Color(140, 155, 175)
                    draw3DCompactSettingRow(g2, dx, 140f, "10-Foot Stage Mode", stageLabel, stageColor)

                    // Row 2: Stage Display Scale (Y = 184f)
                    val scale = stageSettings.lyricFontScale
                    val scaleLabel = if (scale <= 1.05f) "100% Normal" else if (scale <= 1.25f) "120% Concert" else if (scale <= 1.40f) "135% Huge TV" else "150% Giant"
                    draw3DCompactSettingRow(g2, dx, 184f, "Stage Display Scale", scaleLabel, Color(0x29, 0xB6, 0xF6))

                    // Row 3: Lyric Palette Color Swatches (Y = 228f)
                    val paletteY = 228f
                    g2.color = Color(16, 24, 40)
                    g2.fill(RoundRectangle2D.Float(dx + 16f, paletteY, 368f, 38f, 8f, 8f))
                    g2.color = Color(35, 50, 75)
                    g2.stroke = BasicStroke(1.2f)
                    g2.draw(RoundRectangle2D.Float(dx + 16f, paletteY, 368f, 38f, 8f, 8f))

                    g2.font = Font("Segoe UI", Font.BOLD, 12)
                    g2.color = Color(225, 235, 250)
                    g2.drawString("🎨 Lyric Palette", dx + 26f, paletteY + 24f)

                    for (i in DesktopStageSettingsManager.PALETTE.indices) {
                        val p = DesktopStageSettingsManager.PALETTE[i]
                        val cx = dx + 200f + (i * 36f)
                        val cy = paletteY + 19f
                        val isSel = p.hex.equals(stageSettings.lyricHighlightColorHex, ignoreCase = true)

                        draw3DCircleButton(
                            g2, cx - 13f, cy - 13f, 26f,
                            topColor = p.color,
                            bottomColor = p.color.darker(),
                            rimColor = if (isSel) Color.WHITE else p.color.brighter(),
                            isPressed = isSel
                        ) { ccx, ccy ->
                            if (isSel) {
                                g2.font = Font("Segoe UI", Font.BOLD, 11)
                                g2.color = Color.WHITE
                                g2.drawString("✓", (ccx - 4f).toInt(), (ccy + 4f).toInt())
                            }
                        }
                    }

                    // Row 4: Background Video Selector (Y = 272f)
                    val bgvShort = currentBgvName.take(12)
                    draw3DActionSettingRow(g2, dx, 272f, "🎥 BGV: $bgvShort", "Next Video ›", Color(0x00, 0xF5, 0xFF))
                }
                1 -> { // 🎙️ AUDIO & VOCALS
                    // Row 0: Guide Melody Voice (Y = 96f)
                    val mode = stageSettings.melodyGuideMode
                    val modeColor = when (mode) {
                        "OFF" -> Color(140, 155, 175)
                        "SOFT" -> Color(0x29, 0xB6, 0xF6)
                        "FULL" -> Color(0x00, 0xE6, 0x76)
                        else -> Color(0xFF, 0xB3, 0x00)
                    }
                    draw3DCompactSettingRow(g2, dx, 96f, "Guide Melody Voice", mode, modeColor)

                    // Row 1: Soft Guide Volume (Y = 140f)
                    val volPct = (stageSettings.softGuideVolume * 100).toInt()
                    draw3DCompactSettingRow(g2, dx, 140f, "Soft Guide Volume", "$volPct%", Color(0x29, 0xB6, 0xF6))

                    // Row 2: Master Music Track (Y = 184f)
                    val trackPct = (stageSettings.masterVolume * 100).toInt()
                    draw3DCompactSettingRow(g2, dx, 184f, "Master Music Track", "$trackPct%", Color(0x00, 0xF5, 0xA0))

                    // Row 3: MIDI Music Reverb (Y = 228f)
                    val rev = stageSettings.midiReverbLevel
                    val revLabel = if (rev <= 0.05f) "OFF (0%)" else if (rev <= 0.20f) "Light (15%)" else if (rev <= 0.45f) "Concert (35%)" else if (rev <= 0.65f) "Hall (55%)" else "Deep (75%)"
                    draw3DCompactSettingRow(g2, dx, 228f, "MIDI Music Reverb", revLabel, Color(0x00, 0xF5, 0xFF))

                    // Row 4: Vocal Auto Ducking (Y = 272f)
                    val duckLabel = if (stageSettings.isVocalDuckingEnabled) "ON (-12%)" else "OFF"
                    val duckColor = if (stageSettings.isVocalDuckingEnabled) Color(0x00, 0xE6, 0x76) else Color(140, 155, 175)
                    draw3DCompactSettingRow(g2, dx, 272f, "Vocal Auto Ducking", duckLabel, duckColor)

                    // Row 5: Synthesizer Engine (Y = 316f)
                    draw3DCompactSettingRow(g2, dx, 316f, "Synthesizer Engine", stageSettings.synthEngine, Color(0xFF, 0xE6, 0x00))

                    // Row 6: Active SoundFont (.sf2) Card & Quick Actions (Y = 360f)
                    val sfY = 360f
                    val sfH = 38f
                    val sfName = midiPlayer.activeSoundFontName?.take(15) ?: "Default GM"
                    val isSfActive = midiPlayer.isSoundFontActive
                    val statusText = if (isSfActive) "LOADED" else "DEFAULT"
                    val statusColor = if (isSfActive) Color(0x00, 0xF5, 0xA0) else Color(0xFF, 0xD7, 0x00)

                    g2.color = Color(16, 24, 40)
                    g2.fill(RoundRectangle2D.Float(dx + 16f, sfY, 368f, sfH, 8f, 8f))
                    g2.color = Color(35, 50, 75)
                    g2.stroke = BasicStroke(1.2f)
                    g2.draw(RoundRectangle2D.Float(dx + 16f, sfY, 368f, sfH, 8f, 8f))

                    g2.font = Font("Segoe UI", Font.BOLD, 11)
                    g2.color = statusColor
                    g2.drawString("🎹 [$statusText] $sfName", dx + 24f, sfY + 23f)

                    // 3D Browse Button [📁]
                    draw3DButton(
                        g2, text = "📁", x = dx + 240f, y = sfY + 5f, w = 42f, h = 28f,
                        topColor = Color(0x00, 0xAC, 0xC1), bottomColor = Color(0x00, 0x60, 0x64),
                        rimColor = Color(0x00, 0xF5, 0xFF), fontSize = 12, cornerRadius = 5f
                    )

                    // 3D Reset Button [🔄]
                    draw3DButton(
                        g2, text = "🔄", x = dx + 288f, y = sfY + 5f, w = 42f, h = 28f,
                        topColor = Color(0xF5, 0x7C, 0x00), bottomColor = Color(0xA0, 0x40, 0x00),
                        rimColor = Color(0xFF, 0xB7, 0x4D), fontSize = 12, cornerRadius = 5f
                    )

                    // 3D Open Folder Button [📂]
                    draw3DButton(
                        g2, text = "📂", x = dx + 336f, y = sfY + 5f, w = 42f, h = 28f,
                        topColor = Color(0x1E, 0x88, 0xE5), bottomColor = Color(0x0D, 0x47, 0xA1),
                        rimColor = Color(0x64, 0xB5, 0xF6), fontSize = 12, cornerRadius = 5f
                    )
                }
                2 -> { // 📱 PARTY & SYSTEM
                    // Row 0: Scoring Difficulty (Y = 96f)
                    val diff = stageSettings.scoringDifficulty
                    val diffColor = when (diff) {
                        "EASY" -> Color(0x00, 0xE6, 0x76)
                        "NORMAL" -> Color(0x29, 0xB6, 0xF6)
                        else -> Color(0xFF, 0xB3, 0x00)
                    }
                    draw3DCompactSettingRow(g2, dx, 96f, "Scoring Difficulty", diff, diffColor)

                    // Row 1: Live Pitch Ribbon (Y = 140f)
                    val pitchLabel = if (stageSettings.isPitchGuideEnabled) "ON" else "OFF"
                    val pitchColor = if (stageSettings.isPitchGuideEnabled) Color(0x00, 0xE6, 0x76) else Color(140, 155, 175)
                    draw3DCompactSettingRow(g2, dx, 140f, "Live Pitch Ribbon", pitchLabel, pitchColor)

                    // Row 2: Commercial Billing (Y = 184f)
                    val coinLabel = if (stageSettings.isCoinMode) "COIN MODE" else "FREEPLAY"
                    val coinColor = if (stageSettings.isCoinMode) Color(0xFF, 0xE6, 0x00) else Color(0x00, 0xF5, 0xFF)
                    draw3DCompactSettingRow(g2, dx, 184f, "Commercial Billing", coinLabel, coinColor)

                    // Row 3: Insert Coin Credit (Y = 228f)
                    draw3DActionSettingRow(g2, dx, 228f, "🪙 Credits: ${state.coinCredits}", "+1 Credit (C)", Color(0x00, 0xF5, 0xA0))

                    // Row 4: Wireless Phone Remote (Y = 272f)
                    draw3DActionSettingRow(g2, dx, 272f, "📱 Phone Web Remote", "OPEN QR REMOTE ›", Color(0x00, 0xF5, 0xFF))

                    // Row 5: Hall of Fame Records (Y = 316f)
                    draw3DActionSettingRow(g2, dx, 316f, "🏆 Hall of Fame", "TOP SINGERS ›", Color(0xFF, 0xE6, 0x00))
                }
            }
        }

        private fun draw3DCompactSettingRow(
            g2: Graphics2D,
            dx: Float,
            y: Float,
            title: String,
            valueText: String,
            valueColor: Color
        ) {
            val x = dx + 16f
            val w = 368f
            val h = 38f

            // 1. Container background with subtle border
            g2.color = Color(16, 24, 40)
            g2.fill(RoundRectangle2D.Float(x, y, w, h, 8f, 8f))
            g2.color = Color(35, 50, 75)
            g2.stroke = BasicStroke(1.2f)
            g2.draw(RoundRectangle2D.Float(x, y, w, h, 8f, 8f))

            // 2. Title label on left
            g2.font = Font("Segoe UI", Font.BOLD, 12)
            g2.color = Color(225, 235, 250)
            g2.drawString(title, x + 10f, y + 24f)

            // 3. Stepper on right: [ ◀ ] [  Value  ] [ ▶ ]
            val leftBtnX = x + 224f
            val valX = x + 252f
            val valW = 88f
            val rightBtnX = x + 342f
            val btnH = 28f
            val btnY = y + 5f

            // Left Arrow Button [ ◀ ]
            draw3DButton(
                g2, text = "◀", x = leftBtnX, y = btnY, w = 26f, h = btnH,
                topColor = Color(0x28, 0x38, 0x54), bottomColor = Color(0x14, 0x1E, 0x30),
                rimColor = Color(0x00, 0xF5, 0xFF), textColor = Color(0x00, 0xF5, 0xFF),
                fontSize = 10, cornerRadius = 5f
            )

            // Center Value Inset Well
            g2.color = Color(9, 13, 22)
            g2.fill(RoundRectangle2D.Float(valX, btnY, valW, btnH, 5f, 5f))
            g2.color = Color(30, 42, 64)
            g2.stroke = BasicStroke(1f)
            g2.draw(RoundRectangle2D.Float(valX, btnY, valW, btnH, 5f, 5f))

            g2.font = Font("Segoe UI", Font.BOLD, 11)
            val vw = g2.fontMetrics.stringWidth(valueText)
            val vx = valX + (valW - vw) / 2f
            g2.color = valueColor
            g2.drawString(valueText, vx, btnY + 18f)

            // Right Arrow Button [ ▶ ]
            draw3DButton(
                g2, text = "▶", x = rightBtnX, y = btnY, w = 26f, h = btnH,
                topColor = Color(0x28, 0x38, 0x54), bottomColor = Color(0x14, 0x1E, 0x30),
                rimColor = Color(0x00, 0xF5, 0xFF), textColor = Color(0x00, 0xF5, 0xFF),
                fontSize = 10, cornerRadius = 5f
            )
        }

        private fun draw3DActionSettingRow(
            g2: Graphics2D,
            dx: Float,
            y: Float,
            title: String,
            actionText: String,
            accentColor: Color
        ) {
            val x = dx + 16f
            val w = 368f
            val h = 38f

            // Container
            g2.color = Color(16, 24, 40)
            g2.fill(RoundRectangle2D.Float(x, y, w, h, 8f, 8f))
            g2.color = Color(35, 50, 75)
            g2.stroke = BasicStroke(1.2f)
            g2.draw(RoundRectangle2D.Float(x, y, w, h, 8f, 8f))

            // Title
            g2.font = Font("Segoe UI", Font.BOLD, 12)
            g2.color = Color(225, 235, 250)
            g2.drawString(title, x + 10f, y + 24f)

            // Action Button on right
            val btnX = x + 224f
            val btnW = 144f
            val btnH = 28f
            val btnY = y + 5f
            draw3DButton(
                g2, text = actionText, x = btnX, y = btnY, w = btnW, h = btnH,
                topColor = Color(accentColor.red / 4, accentColor.green / 4, accentColor.blue / 4),
                bottomColor = Color(14, 20, 32),
                rimColor = accentColor,
                textColor = accentColor,
                fontSize = 11, cornerRadius = 6f
            )
        }

        // ====================================================================================
        // 3D BUTTON RENDERING ENGINE (Tactile Arcade Push-Buttons)
        // ====================================================================================
        private fun draw3DTransportButton(
            g2: Graphics2D,
            action: String,
            x: Float,
            y: Float,
            w: Float,
            h: Float,
            isPlaying: Boolean = false
        ) {
            draw3DButton(
                g2, text = "", x = x, y = y, w = w, h = h,
                topColor = Color(0x28, 0x38, 0x54),
                bottomColor = Color(0x14, 0x1E, 0x30),
                rimColor = Color(0x3B, 0x55, 0x82),
                cornerRadius = 6f
            )

            val cx = x + w / 2f
            val cy = y + h / 2f

            when (action) {
                "SEARCH" -> {
                    // Drop shadow
                    g2.color = Color(0, 0, 0, 160)
                    g2.stroke = BasicStroke(2.4f)
                    g2.drawOval((cx - 8f).toInt() + 1, (cy - 8f).toInt() + 1, 10, 10)
                    g2.drawLine((cx + 1f).toInt() + 1, (cy + 1f).toInt() + 1, (cx + 7f).toInt() + 1, (cy + 7f).toInt() + 1)

                    // Crisp Cyan Vector Magnifying Glass
                    g2.color = Color(0x00, 0xF5, 0xFF)
                    g2.stroke = BasicStroke(2.2f)
                    g2.drawOval((cx - 8f).toInt(), (cy - 8f).toInt(), 10, 10)
                    g2.drawLine((cx + 1f).toInt(), (cy + 1f).toInt(), (cx + 7f).toInt(), (cy + 7f).toInt())
                }
                "PREV" -> {
                    // Drop shadow
                    g2.color = Color(0, 0, 0, 160)
                    g2.fillRect((cx - 7f).toInt() + 1, (cy - 6f).toInt() + 1, 2, 12)
                    g2.fillPolygon(
                        intArrayOf((cx + 6f).toInt() + 1, (cx + 6f).toInt() + 1, (cx - 4f).toInt() + 1),
                        intArrayOf((cy - 6f).toInt() + 1, (cy + 6f).toInt() + 1, cy.toInt() + 1),
                        3
                    )

                    // Brilliant Cyan Vector Prev (|◀)
                    g2.color = Color(0x00, 0xF5, 0xFF)
                    g2.fillRect((cx - 7f).toInt(), (cy - 6f).toInt(), 2, 12)
                    g2.fillPolygon(
                        intArrayOf((cx + 6f).toInt(), (cx + 6f).toInt(), (cx - 4f).toInt()),
                        intArrayOf((cy - 6f).toInt(), (cy + 6f).toInt(), cy.toInt()),
                        3
                    )
                }
                "PLAY_PAUSE" -> {
                    if (isPlaying) {
                        // Pause (❚❚) in Vivid Gold
                        g2.color = Color(0, 0, 0, 160)
                        g2.fillRect((cx - 6f).toInt() + 1, (cy - 6f).toInt() + 1, 4, 12)
                        g2.fillRect((cx + 2f).toInt() + 1, (cy - 6f).toInt() + 1, 4, 12)

                        g2.color = Color(0xFF, 0xE6, 0x00)
                        g2.fillRect((cx - 6f).toInt(), (cy - 6f).toInt(), 4, 12)
                        g2.fillRect((cx + 2f).toInt(), (cy - 6f).toInt(), 4, 12)
                    } else {
                        // Play (▶) in Emerald Green
                        g2.color = Color(0, 0, 0, 160)
                        g2.fillPolygon(
                            intArrayOf((cx - 5f).toInt() + 1, (cx - 5f).toInt() + 1, (cx + 7f).toInt() + 1),
                            intArrayOf((cy - 7f).toInt() + 1, (cy + 7f).toInt() + 1, cy.toInt() + 1),
                            3
                        )

                        g2.color = Color(0x00, 0xF5, 0xA0)
                        g2.fillPolygon(
                            intArrayOf((cx - 5f).toInt(), (cx - 5f).toInt(), (cx + 7f).toInt()),
                            intArrayOf((cy - 7f).toInt(), (cy + 7f).toInt(), cy.toInt()),
                            3
                        )
                    }
                }
                "NEXT" -> {
                    // Drop shadow
                    g2.color = Color(0, 0, 0, 160)
                    g2.fillPolygon(
                        intArrayOf((cx - 6f).toInt() + 1, (cx - 6f).toInt() + 1, (cx + 4f).toInt() + 1),
                        intArrayOf((cy - 6f).toInt() + 1, (cy + 6f).toInt() + 1, cy.toInt() + 1),
                        3
                    )
                    g2.fillRect((cx + 5f).toInt() + 1, (cy - 6f).toInt() + 1, 2, 12)

                    // Brilliant Cyan Vector Next (▶|)
                    g2.color = Color(0x00, 0xF5, 0xFF)
                    g2.fillPolygon(
                        intArrayOf((cx - 6f).toInt(), (cx - 6f).toInt(), (cx + 4f).toInt()),
                        intArrayOf((cy - 6f).toInt(), (cy + 6f).toInt(), cy.toInt()),
                        3
                    )
                    g2.fillRect((cx + 5f).toInt(), (cy - 6f).toInt(), 2, 12)
                }
                "STOP" -> {
                    // Stop (⏹) in Crimson Red
                    g2.color = Color(0, 0, 0, 160)
                    g2.fillRoundRect((cx - 5.5f).toInt() + 1, (cy - 5.5f).toInt() + 1, 11, 11, 2, 2)

                    g2.color = Color(0xFF, 0x52, 0x52)
                    g2.fillRoundRect((cx - 5.5f).toInt(), (cy - 5.5f).toInt(), 11, 11, 2, 2)
                }
            }
        }

        private fun draw3DButton(
            g2: Graphics2D,
            text: String,
            x: Float,
            y: Float,
            w: Float,
            h: Float,
            topColor: Color,
            bottomColor: Color,
            rimColor: Color,
            textColor: Color = Color.WHITE,
            fontSize: Int = 14,
            isPressed: Boolean = false,
            cornerRadius: Float = 10f
        ) {
            val effY = if (isPressed) y + 2f else y
            val effH = if (isPressed) h - 1f else h

            // 1. Bottom 3D Drop Shadow
            if (!isPressed) {
                g2.color = Color(0, 0, 0, 110)
                g2.fill(RoundRectangle2D.Float(x, y + 3f, w, h, cornerRadius, cornerRadius))
            }

            // 2. Dual-Tone Gradient Base
            g2.paint = GradientPaint(x, effY, topColor, x, effY + effH, bottomColor)
            g2.fill(RoundRectangle2D.Float(x, effY, w, effH, cornerRadius, cornerRadius))

            // 3. Glossy Specular Reflection Cap (Upper 38%)
            if (!isPressed) {
                val capH = effH * 0.38f
                g2.paint = GradientPaint(x, effY + 2f, Color(255, 255, 255, 65), x, effY + capH, Color(255, 255, 255, 0))
                g2.fill(RoundRectangle2D.Float(x + 2f, effY + 2f, w - 4f, capH, cornerRadius * 0.7f, cornerRadius * 0.7f))
            }

            // 4. Inner 3D Bevel Highlights & Shadows
            g2.color = if (isPressed) Color(0, 0, 0, 80) else Color(255, 255, 255, 45)
            g2.stroke = BasicStroke(1.2f)
            g2.draw(RoundRectangle2D.Float(x + 1f, effY + 1f, w - 2f, effH - 2f, cornerRadius - 1f, cornerRadius - 1f))

            // 5. Outer Rim Border
            g2.color = rimColor
            g2.stroke = BasicStroke(if (isPressed) 2f else 1.2f)
            g2.draw(RoundRectangle2D.Float(x, effY, w, effH, cornerRadius, cornerRadius))

            // 6. Embossed Typography / Icon
            g2.font = Font("Segoe UI", Font.BOLD, fontSize)
            val fm = g2.fontMetrics
            val sw = fm.stringWidth(text)
            val tx = x + (w - sw) / 2f
            val ty = effY + (effH / 2f) + (fm.ascent / 2f) - 2f

            // Text Drop Shadow
            g2.color = Color(0, 0, 0, 160)
            g2.drawString(text, (tx + 1f).toInt(), (ty + 1f).toInt())

            // Crisp Text Fill
            g2.color = textColor
            g2.drawString(text, tx.toInt(), ty.toInt())
        }

        private fun draw3DCircleButton(
            g2: Graphics2D,
            x: Float,
            y: Float,
            size: Float,
            topColor: Color,
            bottomColor: Color,
            rimColor: Color,
            isPressed: Boolean = false,
            content: ((cx: Float, cy: Float) -> Unit)? = null
        ) {
            val effY = if (isPressed) y + 2f else y

            // 1. Bottom Shadow
            if (!isPressed) {
                g2.color = Color(0, 0, 0, 120)
                g2.fill(Ellipse2D.Float(x, y + 3f, size, size))
            }

            // 2. Gradient Base
            g2.paint = GradientPaint(x, effY, topColor, x, effY + size, bottomColor)
            g2.fill(Ellipse2D.Float(x, effY, size, size))

            // 3. Glossy Specular Cap
            if (!isPressed) {
                g2.paint = GradientPaint(x, effY + 2f, Color(255, 255, 255, 75), x, effY + (size * 0.45f), Color(255, 255, 255, 0))
                g2.fill(Ellipse2D.Float(x + 4f, effY + 2f, size - 8f, size * 0.42f))
            }

            // 4. Outer Glowing Rim
            g2.color = rimColor
            g2.stroke = BasicStroke(if (isPressed) 2.4f else 1.8f)
            g2.draw(Ellipse2D.Float(x, effY, size, size))

            content?.invoke(x + (size / 2f), effY + (size / 2f))
        }

        private fun draw3DTuningCapsule(
            g2: Graphics2D,
            x: Float,
            y: Float,
            w: Float,
            h: Float,
            minusText: String,
            labelText: String,
            plusText: String
        ) {
            // Container Base
            g2.color = Color(0, 0, 0, 90)
            g2.fill(RoundRectangle2D.Float(x, y + 2f, w, h, 8f, 8f))
            g2.paint = GradientPaint(x, y, Color(0x24, 0x33, 0x4E), x, y + h, Color(0x13, 0x1B, 0x2C))
            g2.fill(RoundRectangle2D.Float(x, y, w, h, 8f, 8f))
            g2.color = Color(0x3B, 0x51, 0x78)
            g2.stroke = BasicStroke(1.2f)
            g2.draw(RoundRectangle2D.Float(x, y, w, h, 8f, 8f))

            g2.font = Font("Segoe UI", Font.BOLD, 13)
            g2.color = Color(0x00, 0xF5, 0xFF)
            g2.drawString(minusText, x + 8f, y + 21f)

            g2.font = Font("Segoe UI", Font.BOLD, 11)
            g2.color = Color.WHITE
            val fm = g2.fontMetrics
            val sw = fm.stringWidth(labelText)
            g2.drawString(labelText, x + (w - sw) / 2f, y + 20f)

            g2.font = Font("Segoe UI", Font.BOLD, 13)
            g2.color = Color(0x00, 0xF5, 0xFF)
            g2.drawString(plusText, x + w - 16f, y + 21f)
        }
    }
}

private data class Tuple4<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
