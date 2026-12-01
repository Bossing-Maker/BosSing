package com.example.midikaraokeplayer.desktop.ui

import com.example.midikaraokeplayer.desktop.audio.DesktopAudioEngine
import com.example.midikaraokeplayer.desktop.audio.DesktopPitchScorer
import com.example.midikaraokeplayer.desktop.audio.YinPitchDetector
import com.example.midikaraokeplayer.desktop.library.DesktopBlobSongLibraryRepository
import com.example.midikaraokeplayer.desktop.library.SongbookExporter
import com.example.midikaraokeplayer.desktop.library.SongbookGrouping
import com.example.midikaraokeplayer.desktop.lyrics.DesktopLyricFontManager
import com.example.midikaraokeplayer.desktop.lyrics.DesktopLyricFontOption
import com.example.midikaraokeplayer.desktop.lyrics.LyricSentenceCaseFormatter
import com.example.midikaraokeplayer.desktop.model.DesktopLiveGreeting
import com.example.midikaraokeplayer.desktop.model.DesktopLiveGreetingType
import com.example.midikaraokeplayer.desktop.model.DesktopLiveReaction
import com.example.midikaraokeplayer.desktop.model.DesktopLiveReactionType
import com.example.midikaraokeplayer.desktop.model.DesktopLyricLine
import com.example.midikaraokeplayer.desktop.model.DesktopPartyGameMode
import com.example.midikaraokeplayer.desktop.model.DesktopRouletteDare
import com.example.midikaraokeplayer.desktop.model.DesktopRouletteSpinResult
import com.example.midikaraokeplayer.desktop.model.DesktopScoreResult
import com.example.midikaraokeplayer.desktop.model.DesktopSongIntroTimingHelper
import com.example.midikaraokeplayer.desktop.model.DesktopSongItem
import com.example.midikaraokeplayer.desktop.model.DesktopStageSettings
import com.example.midikaraokeplayer.desktop.model.DesktopStageSettingsManager
import com.example.midikaraokeplayer.desktop.model.DesktopUpNextHelper
import com.example.midikaraokeplayer.desktop.model.LyricStylePreset
import com.example.midikaraokeplayer.desktop.model.QueuedSong
import com.example.midikaraokeplayer.desktop.player.DesktopMidiPlayer
import com.example.midikaraokeplayer.desktop.score.DuetBattleState
import com.example.midikaraokeplayer.desktop.score.DuetSingerTurn
import com.example.midikaraokeplayer.desktop.score.DuetTurnResolver
import com.example.midikaraokeplayer.desktop.server.DesktopKaraokeHttpServer
import javafx.animation.AnimationTimer
import javafx.animation.FadeTransition
import javafx.animation.PauseTransition
import javafx.animation.ScaleTransition
import javafx.application.Platform
import javafx.beans.property.SimpleDoubleProperty
import javafx.embed.swing.JFXPanel
import javafx.embed.swing.SwingFXUtils
import javafx.geometry.Insets
import javafx.geometry.Pos
import javafx.geometry.Rectangle2D
import javafx.scene.CacheHint
import javafx.scene.Group
import javafx.scene.Scene
import javafx.scene.canvas.Canvas as FxCanvas
import javafx.scene.control.Label as FxLabel
import javafx.scene.effect.BlurType
import javafx.scene.effect.DropShadow
import javafx.scene.image.Image as FxImage
import javafx.scene.image.ImageView
import javafx.scene.image.PixelFormat
import javafx.scene.image.WritableImage
import javafx.scene.input.KeyCode as FxKeyCode
import javafx.scene.input.KeyCombination as FxKeyCombination
import javafx.scene.input.KeyEvent as FxKeyEvent
import javafx.scene.layout.HBox
import javafx.scene.layout.Pane
import javafx.scene.layout.Priority
import javafx.scene.layout.Region
import javafx.scene.layout.StackPane
import javafx.scene.layout.VBox
import javafx.scene.media.Media
import javafx.scene.media.MediaPlayer
import javafx.scene.media.MediaView
import javafx.scene.paint.Color as FxColor
import javafx.scene.paint.CycleMethod
import javafx.scene.paint.LinearGradient
import javafx.scene.paint.Stop
import javafx.scene.shape.Circle as FxCircle
import javafx.scene.shape.Rectangle as FxRectangle
import javafx.scene.shape.StrokeLineJoin
import javafx.scene.shape.StrokeType
import javafx.scene.text.Font as FxFont
import javafx.scene.text.FontWeight as FxFontWeight
import javafx.scene.text.Text as FxText
import javafx.scene.text.TextAlignment
import javafx.stage.Screen as FxScreen
import javafx.stage.Stage as FxStage
import javafx.util.Duration
import kotlin.math.PI
import kotlin.math.sin
import java.awt.*
import java.awt.event.*
import java.awt.font.TextLayout
import java.awt.geom.AffineTransform
import java.awt.geom.Ellipse2D
import java.awt.geom.Line2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.awt.image.DataBufferInt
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
) : JFrame("BosSingKaraokePC - Master Videoke Console (F11 Fullscreen)") {

    private var isFullScreen = false
    private var fxToolkitReady = false
    private var isFxStageVisible = false
    private var fxStage: FxStage? = null
    private var fxScene: Scene? = null
    private var resolvedIconFile: File? = null
    @Volatile private var fxViewportW: Int = 0
    @Volatile private var fxViewportH: Int = 0
    private var fxRoot: StackPane? = null
    private var fxBgCanvas: FxCanvas? = null
    private var fxMediaView: MediaView? = null
    private var fxDimmerRect: FxRectangle? = null
    private var fxTeleprompterLayer: StackPane? = null
    private var fxOverlayImageView: ImageView? = null
    private var fxStageOverlayController: FxStageOverlayController? = null
    private var fxLyricAnimationTimer: AnimationTimer? = null
    private var fxBgHue: Float = 0.6f
    private var uiBuffer: BufferedImage? = null
    private var fxImage: WritableImage? = null
    private var fxUploadScratch: IntArray? = null
    private var lastOverlayDirtyBottom: Int = 0
    private var lastFxUploadedBottom: Int = 0
    private var lastFxDimmerAlpha: Double = -1.0
    @Volatile private var isFxFrameRendering = false
    private val stageCanvas = StageCanvas()
    private var syncTimer: Timer? = null
    @Volatile private var lastSyncRenderMs = 0L
    private var lastSyncStateKey = ""
    private var lastMicSampleBucket = -1L
    private var cachedMicBars = -1
    private var lastBgvWatchdogCheckMs = 0L
    @Volatile private var lastFxBackdropDrawMs = 0L
    private var lastFxBackdropW = 0.0
    private var lastFxBackdropH = 0.0

    private val stageViewportWidth: Int
        get() = fxViewportW.takeIf { it > 0 } ?: contentPane.width.coerceAtLeast(320)

    private val stageViewportHeight: Int
        get() = fxViewportH.takeIf { it > 0 } ?: contentPane.height.coerceAtLeast(240)

    private val swingDialogOwner: Component?
        get() = if (super.isVisible()) this else null

    // Real-time Dial & Search State
    var dialBuffer = ""
    var searchQuery = ""
    var searchFilterMode = "ALL" // ALL, FAVORITES, RECENT
    var searchCategory = ""      // "", popular, opm, rock90s, duet, hugot
    var searchLetter = "ALL"     // ALL, A..Z, #
    var searchResults: List<DesktopSongItem> = emptyList()
    var searchScrollOffset = 0
    var queueScrollOffset = 0
    var settingsScrollOffset = 0
    private var settingsMaxScroll = 0
    private var activeSettingsSlider: String? = null

    // Persistent Stage & Console Settings
    var stageSettings: DesktopStageSettings = DesktopStageSettingsManager.loadSettings()
    var onStageSettingsChanged: ((DesktopStageSettings) -> Unit)? = null
    internal var textPromptProvider: ((title: String, message: String, initialValue: String, isPassword: Boolean) -> String?)? = null
    var activeSingerName: String? = null
    var isDrawerOpen = false
    var drawerTab = 0 // 0: KEYPAD, 1: SEARCH, 2: QUEUE, 3: SETTINGS
    var drawerAnimProgress = 0.0f
    var lastUserInteractionTime = System.currentTimeMillis()
    var hudAlpha = 1.0f

    // Lyric Font & BGV Picker State
    var availableLyricFonts: List<DesktopLyricFontOption> =
        DesktopLyricFontManager.scanAvailableFonts(repository.findLyricFontDirectories())

    // Full Lyrics Preview Modal State
    var isLyricsPreviewModalOpen = false
    var lyricsPreviewScrollOffset = 0
    var lyricsPreviewModalBounds: Rectangle? = null
    var lyricsPreviewCloseBounds: Rectangle? = null
    private val lyricsPreviewLineBounds = mutableListOf<Pair<Rectangle, Long>>()
    private var nowPlayingPillBounds: Rectangle? = null

    fun refreshLyricFonts(): List<DesktopLyricFontOption> {
        val scanned = DesktopLyricFontManager.scanAvailableFonts(repository.findLyricFontDirectories())
        availableLyricFonts = scanned
        renderStageFrame()
        return scanned
    }

    fun selectLyricFont(option: DesktopLyricFontOption) {
        if (!option.filePath.isNullOrBlank()) {
            DesktopLyricFontManager.loadCustomFxFontFamily(option.filePath)
        }
        updateStageSettings {
            it.copy(
                lyricFontId = option.id,
                lyricFontDisplayName = option.displayName,
                customLyricFontPath = option.filePath ?: ""
            )
        }
        midiPlayer.showHudMessage("LYRIC FONT: ${option.displayName}")
    }

    fun openLyricsPreviewModal() {
        lyricsPreviewScrollOffset = 0
        isLyricsPreviewModalOpen = true
        renderStageFrame()
    }

    fun closeLyricsPreviewModal() {
        isLyricsPreviewModalOpen = false
        renderStageFrame()
    }

    fun scrollLyricsPreview(deltaRows: Int) {
        val lineCount = midiPlayer.playbackState.value.lyricsData.lines.size
        val maxOffset = (lineCount - 10).coerceAtLeast(0)
        lyricsPreviewScrollOffset = (lyricsPreviewScrollOffset + deltaRows).coerceIn(0, maxOffset)
        renderStageFrame()
    }

    fun exportSongbookFromSettings(groupBy: SongbookGrouping = SongbookGrouping.ALPHABETICAL): SongbookExporter.ExportResult? {
        val songs = repository.getAllSongs()
        val res = SongbookExporter.exportSongbook(songs, SongbookExporter.getDefaultExportDirectory(), groupBy)
        val out = res.getOrNull()
        if (out != null) {
            midiPlayer.showHudMessage("SONGBOOK EXPORTED (${out.totalSongCount}): ${out.htmlFile.name}")
        } else {
            midiPlayer.showHudMessage("SONGBOOK EXPORT FAILED")
        }
        renderStageFrame()
        return out
    }

    // Wireless Smartphone QR Remote Dialog State (Matches APK KaraokeQrRemoteDialog)
    var isQrModalOpen = false
    var qrCloseBounds: Rectangle? = null
    var qrDoneBounds: Rectangle? = null
    var qrSwitchIpBounds: Rectangle? = null
    var qrCopyBounds: Rectangle? = null
    var qrOpenBrowserBounds: Rectangle? = null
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

    // Song Roulette / Mystery Wheel State
    val rouletteController = DesktopRouletteController()
    private val rouletteRenderer = DesktopRouletteOverlayRenderer()

    // Click Bounds for Top-Left Floating Circular Buttons & Drawer Edge Toggle Tab
    private var keypadCircleBounds = Rectangle(20, 16, 42, 42)
    private var qrCircleBounds = Rectangle(72, 16, 42, 42)
    private var hallOfFameCircleBounds = Rectangle(124, 16, 42, 42)
    private var rouletteCircleBounds = Rectangle(176, 16, 42, 42)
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
    private var currentBgvFilePath: String? = null
    private var pendingBgvPlayer: MediaPlayer? = null
    private var prewarmedBgvPlayer: MediaPlayer? = null
    private var prewarmedBgvFilePath: String? = null
    private var prewarmedBgvReady: Boolean = false
    private var consecutiveBgvErrors: Int = 0
    private var prewarmTimer: PauseTransition? = null
    private val bgvLoadGeneration = java.util.concurrent.atomic.AtomicLong(0L)
    private val bgvDisposeExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "BosSing-BgvDispose").apply { isDaemon = true }
    }
    var bgvVideos: List<File> = emptyList()
        private set
    var activeBgvIndex = 0
        private set
    var hasActiveVideo = false
        private set
    private var lastObservedSongNumber = -1
    @Volatile private var lastBgvLoadTime = 0L
    @Volatile private var lastBgvObservedMillis = 0.0
    @Volatile private var lastBgvTimeProgressMs = 0L

    // Queue Advancement, Background Playback Executor & Lifecycle Guards
    private val isWindowDisposed = java.util.concurrent.atomic.AtomicBoolean(false)
    private val isAdvancingQueue = java.util.concurrent.atomic.AtomicBoolean(false)
    private val queueScanGeneration = java.util.concurrent.atomic.AtomicLong(0L)
    private val playbackExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "BosSing-StagePlayback").apply { isDaemon = true }
    }
    private val lyricBakerExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "BosSing-LyricBaker").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY - 1
        }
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

    private var prevRecorderStateCallback: (() -> Unit)? = null
    private val recorderStateCallback: () -> Unit = {
        prevRecorderStateCallback?.invoke()
        runOnEdtAndRequestRender()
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
                    if (queue.isEmpty()) null else queue.removeAt(0).also {
                        queue.forEachIndexed { idx, qSong -> qSong.index = idx }
                    }
                }

                if (entry == null) {
                    activeSingerName = null
                    if (stopIfEmpty) midiPlayer.stop()
                    runOnEdtAndRequestRender()
                    return false
                }

                val song = repository.findSongByNumber(entry.number)
                if (song == null) {
                    midiPlayer.showHudMessage("PLAYBACK FAILED: Song #${"%06d".format(entry.number)} ${entry.title} not found")
                    try { Thread.sleep(1) } catch (_: InterruptedException) {}
                    continue
                }

                val bytes = repository.extractMidiBytes(song)
                val isMp3 = song.filePath.endsWith(".mp3", ignoreCase = true)
                if (bytes == null || !DesktopBlobSongLibraryRepository.isValidMidiHeader(bytes) || isMp3) {
                    val tag = if (isMp3) "UNSUPPORTED FORMAT" else "PLAYBACK FAILED"
                    midiPlayer.showHudMessage("$tag: Invalid or missing MIDI data for #${"%06d".format(song.songNumber)} ${song.title}")
                    try { Thread.sleep(1) } catch (_: InterruptedException) {}
                    continue
                }

                val pair = entry.resolvedBattlePair()
                val started = midiPlayer.playMidi(bytes, song, entry.singerName, pair?.first, pair?.second, entry.dare)
                if (!started) {
                    midiPlayer.showHudMessage("PLAYBACK FAILED: Could not play #${"%06d".format(song.songNumber)} ${song.title}")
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
                        if (queue.isEmpty()) null else queue.removeAt(0).also {
                            queue.forEachIndexed { idx, qSong -> qSong.index = idx }
                        }
                    }

                    if (entry == null) {
                        activeSingerName = null
                        if (stopIfEmpty) midiPlayer.stop()
                        runOnEdtAndRequestRender()
                        return@submitPlaybackTask
                    }

                    val song = repository.findSongByNumber(entry.number)
                    if (song == null) {
                        midiPlayer.showHudMessage("PLAYBACK FAILED: Song #${"%06d".format(entry.number)} ${entry.title} not found")
                        try { Thread.sleep(1) } catch (_: InterruptedException) {}
                        continue
                    }

                    val bytes = repository.extractMidiBytes(song)
                    val isMp3 = song.filePath.endsWith(".mp3", ignoreCase = true)
                    if (bytes == null || !DesktopBlobSongLibraryRepository.isValidMidiHeader(bytes) || isMp3) {
                        val tag = if (isMp3) "UNSUPPORTED FORMAT" else "PLAYBACK FAILED"
                        midiPlayer.showHudMessage("$tag: Invalid or missing MIDI data for #${"%06d".format(song.songNumber)} ${song.title}")
                        try { Thread.sleep(1) } catch (_: InterruptedException) {}
                        continue
                    }

                    val pair = entry.resolvedBattlePair()
                    val started = midiPlayer.playMidi(bytes, song, entry.singerName, pair?.first, pair?.second, entry.dare)
                    if (!started) {
                        midiPlayer.showHudMessage("PLAYBACK FAILED: Could not play #${"%06d".format(song.songNumber)} ${song.title}")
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

    @JvmOverloads
    fun playOrReserveSong(
        song: DesktopSongItem,
        playNow: Boolean = false,
        singerName: String? = null,
        battleP1: String? = null,
        battleP2: String? = null,
        dare: DesktopRouletteDare? = null
    ): Boolean {
        if (SwingUtilities.isEventDispatchThread() && playNow) {
            submitPlaybackTask {
                lastPlaybackWorkOnEdt = SwingUtilities.isEventDispatchThread()
                lastPlaybackWorkThreadName = Thread.currentThread().name
                playOrReserveSong(song, playNow = true, singerName = singerName, battleP1 = battleP1, battleP2 = battleP2, dare = dare)
            }
            return false
        }
        val cleanP1 = battleP1?.trim()?.takeIf { it.isNotBlank() }
        val cleanP2 = battleP2?.trim()?.takeIf { it.isNotBlank() }
        val cleanSinger = when {
            !singerName.isNullOrBlank() -> singerName.trim()
            cleanP1 != null && cleanP2 != null -> "$cleanP1 vs $cleanP2"
            else -> "Guest"
        }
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
                midiPlayer.showHudMessage("$tag: Invalid or missing MIDI data for #${"%06d".format(song.songNumber)} ${song.title}")
                return false
            }
            midiPlayer.consumeCreditIfRequired()
            activeSingerName = cleanSinger
            val started = midiPlayer.playMidi(bytes, song, cleanSinger, cleanP1, cleanP2, dare)
            if (started) {
                midiPlayer.showHudMessage("▶ PLAYING #${"%06d".format(song.songNumber)} ${song.title} ($cleanSinger)")
            } else {
                midiPlayer.showHudMessage("PLAYBACK FAILED: Invalid or missing MIDI data for #${"%06d".format(song.songNumber)} ${song.title}")
            }
            return started
        } else {
            if (queue == null) {
                midiPlayer.showHudMessage("CANNOT RESERVE: Reservation queue unavailable")
                return false
            }
            if (!midiPlayer.canPlayOrReserve()) {
                return false
            }
            val bytes = repository.extractMidiBytes(song)
            if (bytes == null || !DesktopBlobSongLibraryRepository.isValidMidiHeader(bytes)) {
                midiPlayer.showHudMessage("CANNOT RESERVE: Invalid or missing MIDI data for #${"%06d".format(song.songNumber)} ${song.title}")
                return false
            }
            midiPlayer.consumeCreditIfRequired()
            synchronized(queue) {
                queue.add(
                    QueuedSong(
                        index = queue.size,
                        number = song.songNumber,
                        title = song.title,
                        artist = song.artist,
                        singerName = cleanSinger,
                        battleP1 = cleanP1,
                        battleP2 = cleanP2,
                        dare = dare
                    )
                )
            }
            midiPlayer.showHudMessage("RESERVED #${"%06d".format(song.songNumber)} ${song.title} ($cleanSinger)")
            runOnEdtAndRequestRender()
            return true
        }
    }

    fun queueOrPlayRouletteResult(result: DesktopRouletteSpinResult, playNow: Boolean): Boolean {
        return playOrReserveSong(
            song = result.song,
            playNow = playNow,
            singerName = result.singer,
            battleP1 = result.battleP1,
            battleP2 = result.battleP2,
            dare = result.dare
        )
    }

    fun promptQueueBattleTrack(presetSong: DesktopSongItem? = null) {
        val p1 = promptTextSetting(
            title = "Reserve Duet Battle - Player 1",
            message = "Enter Player 1 (Cyan) name:",
            initialValue = stageSettings.duetPlayer1Name,
            isPassword = false
        )?.trim()?.ifBlank { null } ?: return
        val p2 = promptTextSetting(
            title = "Reserve Duet Battle - Player 2",
            message = "Enter Player 2 (Red) name:",
            initialValue = stageSettings.duetPlayer2Name,
            isPassword = false
        )?.trim()?.ifBlank { null } ?: return
        val song = presetSong ?: run {
            val numStr = promptTextSetting(
                title = "Battle Song Number",
                message = "Enter Song # (or leave blank for first song):",
                initialValue = dialBuffer,
                isPassword = false
            )?.trim() ?: return
            val parsedNum = numStr.toIntOrNull()
            if (parsedNum != null && parsedNum > 0) {
                repository.findSongByNumber(parsedNum)
            } else {
                repository.searchSongs("", limit = 1).firstOrNull()
            }
        }
        if (song == null) {
            midiPlayer.showHudMessage("BATTLE RESERVE FAILED: Song not found")
            return
        }
        submitPlaybackTask {
            playOrReserveSong(
                song = song,
                playNow = false,
                singerName = "$p1 vs $p2",
                battleP1 = p1,
                battleP2 = p2
            )
        }
    }

    fun importSongFile(file: File, playImmediately: Boolean = false, singerName: String? = null): DesktopSongItem? {
        val result = repository.importSingleSongFile(file)
        val song = result.getOrNull()
        if (song == null) {
            val errMsg = result.exceptionOrNull()?.message ?: "Import failed for ${file.name}"
            midiPlayer.showHudMessage("UNSUPPORTED FORMAT - $errMsg")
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
        isFxStageVisible = false
        try {
            Platform.runLater {
                try {
                    fxLyricAnimationTimer?.stop()
                    fxLyricAnimationTimer = null
                } catch (_: Throwable) {}
                try {
                    fxMediaView?.mediaPlayer = null
                } catch (_: Throwable) {}
                try {
                    fxStage?.close()
                    fxStage = null
                } catch (_: Throwable) {}
            }
        } catch (_: Throwable) {}
        if (midiPlayer.onSongFinished === songFinishedCallback) {
            midiPlayer.onSongFinished = null
        }
        try {
            midiPlayer.performanceRecorder.close()
        } catch (_: Throwable) {}
        if (midiPlayer.performanceRecorder.onStateChanged === recorderStateCallback) {
            midiPlayer.performanceRecorder.onStateChanged = prevRecorderStateCallback
        }
        prevRecorderStateCallback = null
        playbackExecutor.shutdownNow()
        bgvLoadGeneration.incrementAndGet()
        val bgv = currentBgvPlayer
        val pendingBgv = pendingBgvPlayer
        val prewarmBgv = prewarmedBgvPlayer
        currentBgvPlayer = null
        currentBgvFilePath = null
        pendingBgvPlayer = null
        prewarmedBgvPlayer = null
        prewarmedBgvFilePath = null
        prewarmedBgvReady = false
        hasActiveVideo = false
        if (bgv != null || pendingBgv != null || prewarmBgv != null) {
            try {
                Platform.runLater {
                    prewarmTimer?.stop()
                    prewarmTimer = null
                    disposeBgvPlayerAsync(bgv)
                    disposeBgvPlayerAsync(pendingBgv)
                    disposeBgvPlayerAsync(prewarmBgv)
                }
            } catch (_: Throwable) {}
        }
        bgvDisposeExecutor.shutdownNow()
        lyricBakerExecutor.shutdownNow()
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

        // Auto-load custom SoundFont asynchronously if saved in persistent stage settings
        val savedSfPath = stageSettings.effectiveSoundFontPath
        if (savedSfPath.isNotEmpty()) {
            val sfFile = File(savedSfPath)
            if (sfFile.exists() && sfFile.isFile) {
                midiPlayer.loadSoundFontAsync(sfFile, showHud = false) {
                    javax.swing.SwingUtilities.invokeLater {
                        renderStageFrame()
                        if (!fxToolkitReady) repaint()
                    }
                }
            }
        }

        // Apply persistent audio, volume, reverb, guide, and coin mode settings to player
        midiPlayer.applyStageSettings(stageSettings)

        // Wire external .lrc lyrics directory resolver & play count/history tracker
        midiPlayer.onResolveLyricsDirs = { repository.findLyricsDirectories() }
        midiPlayer.onSongStarted = { song ->
            repository.recordSongPlayed(song.songNumber)
            if (isDrawerOpen && drawerTab == 1 && searchFilterMode == "RECENT") {
                SwingUtilities.invokeLater { updateSearch() }
            }
        }

        // Register end-of-song queue auto-advance callback
        midiPlayer.onSongFinished = songFinishedCallback

        // Wire server callbacks when hosted via DesktopStageWindow
        server?.let { srv ->
            if (srv.onCycleBgvRequested == null) srv.onCycleBgvRequested = { nextBgvVideo() }
            if (srv.onGetCurrentBgvName == null) srv.onGetCurrentBgvName = { currentBgvName }
            if (srv.onGetStageSettings == null) srv.onGetStageSettings = { stageSettings }
            if (srv.onUpdateStageSettings == null) {
                srv.onUpdateStageSettings = { transform ->
                    val updated = updateStageSettings(transform = transform)
                    midiPlayer.applyStageSettings(updated)
                }
            }
            if (srv.onPlayTrackWithDetails == null) {
                srv.onPlayTrackWithDetails = { song, singer, p1, p2, dare ->
                    val bytes = repository.extractMidiBytes(song)
                    if (bytes != null && DesktopBlobSongLibraryRepository.isValidMidiHeader(bytes)) {
                        val cleanSinger = singer?.trim()?.ifBlank { null }
                        if (cleanSinger != null) activeSingerName = cleanSinger
                        midiPlayer.playMidi(bytes, song, cleanSinger, p1, p2, dare)
                    } else false
                }
            }
            if (srv.onPlaySongWithSinger == null) {
                srv.onPlaySongWithSinger = { song, singer ->
                    val bytes = repository.extractMidiBytes(song)
                    if (bytes != null && DesktopBlobSongLibraryRepository.isValidMidiHeader(bytes)) {
                        val cleanSinger = singer?.trim()?.ifBlank { null }
                        if (cleanSinger != null) activeSingerName = cleanSinger
                        midiPlayer.playMidi(bytes, song, cleanSinger)
                    } else false
                }
            }
            if (srv.onPlaySongDirect == null) {
                srv.onPlaySongDirect = { song ->
                    val bytes = repository.extractMidiBytes(song)
                    if (bytes != null && DesktopBlobSongLibraryRepository.isValidMidiHeader(bytes)) {
                        midiPlayer.playMidi(bytes, song, activeSingerName)
                    } else false
                }
            }
            if (srv.onGetRouletteSnapshot == null) {
                srv.onGetRouletteSnapshot = {
                    DesktopKaraokeHttpServer.DesktopRouletteSnapshot(
                        isOpen = rouletteController.isOpen,
                        mode = rouletteController.mode,
                        isSpinning = rouletteController.isSpinning,
                        lastResult = rouletteController.lastResult
                    )
                }
            }
            if (srv.onRouletteAction == null) {
                srv.onRouletteAction = { act, mode ->
                    when (act) {
                        "open_roulette" -> rouletteController.open(mode)
                        "close_roulette" -> rouletteController.close()
                        "roulette_spin" -> {
                            rouletteController.open(mode)
                            rouletteController.startSpin(repository.searchSongs("", limit = 1000), mode)
                        }
                    }
                    runOnEdtAndRequestRender()
                    DesktopKaraokeHttpServer.DesktopRouletteSnapshot(
                        isOpen = rouletteController.isOpen,
                        mode = rouletteController.mode,
                        isSpinning = rouletteController.isSpinning,
                        lastResult = rouletteController.lastResult
                    )
                }
            }
            if (srv.onRouletteSpin == null) {
                srv.onRouletteSpin = { mode, dareTitle, darePenalty, targetScore ->
                    rouletteController.open(mode)
                    val res = rouletteController.startSpin(
                        songs = repository.searchSongs("", limit = 1000),
                        modeOverride = mode,
                        customTitle = dareTitle,
                        customPenalty = darePenalty,
                        customTarget = targetScore
                    )
                    runOnEdtAndRequestRender()
                    res
                }
            }
            if (srv.onReactionReceived == null) {
                srv.onReactionReceived = { _, _ -> runOnEdtAndRequestRender() }
            }
            if (srv.onGreetingReceived == null) {
                srv.onGreetingReceived = { _ -> runOnEdtAndRequestRender() }
            }
        }

        // Wire Performance Recorder live state refresh
        prevRecorderStateCallback = midiPlayer.performanceRecorder.onStateChanged
        midiPlayer.performanceRecorder.onStateChanged = recorderStateCallback

        // Wire Hall of Fame callbacks
        midiPlayer.onGetActiveSingerName = { midiPlayer.playbackState.value.currentSinger ?: activeSingerName }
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
                    resolvedIconFile = ico
                    break
                } catch (_: Exception) {}
            }
        }

        try {
            // Idempotent JavaFX toolkit bootstrap (keeps JFXPanel unattached to avoid GPU->CPU pixel readback)
            JFXPanel()
            Platform.setImplicitExit(false)
            fxToolkitReady = true

            Platform.runLater {
                val root = StackPane().apply {
                    style = "-fx-background-color: #000000;"
                }
                val bgCanvas = FxCanvas().apply {
                    isMouseTransparent = true
                }
                val mediaView = MediaView().apply {
                    isPreserveRatio = false
                    isSmooth = false
                }
                val dimmerRect = FxRectangle().apply {
                    fill = FxColor.rgb(0, 0, 0, 0.35)
                    isVisible = false
                    isMouseTransparent = true
                }
                val overlayController = FxStageOverlayController()
                val teleprompterLayer = overlayController.root.apply {
                    isMouseTransparent = true
                }
                val overlayView = ImageView().apply {
                    isMouseTransparent = true
                    isPreserveRatio = false
                    isSmooth = false
                    isVisible = false
                }
                StackPane.setAlignment(overlayView, Pos.TOP_LEFT)

                bgCanvas.widthProperty().bind(root.widthProperty())
                bgCanvas.heightProperty().bind(root.heightProperty())
                mediaView.fitWidthProperty().bind(root.widthProperty())
                mediaView.fitHeightProperty().bind(root.heightProperty())
                dimmerRect.widthProperty().bind(root.widthProperty())
                dimmerRect.heightProperty().bind(root.heightProperty())
                teleprompterLayer.prefWidthProperty().bind(root.widthProperty())
                teleprompterLayer.prefHeightProperty().bind(root.heightProperty())

                root.children.addAll(bgCanvas, mediaView, dimmerRect, teleprompterLayer, overlayView)
                fxRoot = root
                fxBgCanvas = bgCanvas
                fxMediaView = mediaView
                fxDimmerRect = dimmerRect
                fxTeleprompterLayer = teleprompterLayer
                fxStageOverlayController = overlayController
                fxOverlayImageView = overlayView

                val scene = Scene(root, 1280.0, 720.0, FxColor.BLACK)
                fxScene = scene
                installFxSceneInputHandlers(scene)

                val updateViewportSize = {
                    val sw = scene.width.toInt()
                    val sh = scene.height.toInt()
                    if (sw > 0 && sh > 0 && (sw != fxViewportW || sh != fxViewportH)) {
                        fxViewportW = sw
                        fxViewportH = sh
                        SwingUtilities.invokeLater {
                            if (!isWindowDisposed.get()) renderStageFrame()
                        }
                    }
                }
                scene.widthProperty().addListener { _, _, _ -> updateViewportSize() }
                scene.heightProperty().addListener { _, _, _ -> updateViewportSize() }

                var lastFxUpdateNs = 0L
                val activeMinIntervalNs = 24_000_000L // ~41 FPS cap so 60-165 Hz displays don't starve MediaView
                val idleMinIntervalNs = 100_000_000L
                val lyricTimer = object : AnimationTimer() {
                    override fun handle(now: Long) {
                        if (isWindowDisposed.get()) {
                            stop()
                            return
                        }
                        if (fxStage?.isShowing != true) return
                        val controller = fxStageOverlayController ?: return
                        val stateSnap = midiPlayer.playbackState.value
                        val hasActiveActivity = stateSnap.isPlaying || controller.hasActiveVisualActivity()
                        val minIntervalNs = if (hasActiveActivity) activeMinIntervalNs else idleMinIntervalNs
                        if ((now - lastFxUpdateNs) < minIntervalNs) {
                            return
                        }
                        lastFxUpdateNs = now
                        val w = fxViewportW.takeIf { it > 0 } ?: scene.width.toInt().coerceAtLeast(320)
                        val h = fxViewportH.takeIf { it > 0 } ?: scene.height.toInt().coerceAtLeast(240)
                        val settingsSnap = stageSettings
                        val duetSnap = midiPlayer.scoreEngine.duetBattleState.value
                        val livePosMs = if (stateSnap.isPlaying) {
                            DesktopAudioEngine.getPlaybackPositionMs(stateSnap.currentPositionMs)
                        } else {
                            stateSnap.currentPositionMs
                        }
                        controller.update(w, h, stateSnap, settingsSnap, duetSnap, livePosMs)
                    }
                }
                fxLyricAnimationTimer?.stop()
                fxLyricAnimationTimer = lyricTimer
                lyricTimer.start()
            }
        } catch (t: Throwable) {
            println("JavaFX Media stage unavailable, fallback to procedural canvas: ${t.message}")
            fxToolkitReady = false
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

    override fun setVisible(b: Boolean) {
        if (!fxToolkitReady) {
            super.setVisible(b)
            return
        }
        isFxStageVisible = b
        super.setVisible(false)
        Platform.runLater {
            if (isWindowDisposed.get()) return@runLater
            val stage = ensureFxStageOnFxThread() ?: return@runLater
            if (b) {
                applyFxDisplayRouteOnFxThread(stage, currentScreenIndex, isFullScreen)
                if (!stage.isShowing) {
                    stage.show()
                }
                stage.toFront()
                stage.requestFocus()
                val sc = fxScene
                if (sc != null && sc.width > 0 && sc.height > 0) {
                    fxViewportW = sc.width.toInt().coerceAtLeast(320)
                    fxViewportH = sc.height.toInt().coerceAtLeast(240)
                }
                SwingUtilities.invokeLater {
                    if (!isWindowDisposed.get()) renderStageFrame()
                }
            } else if (stage.isShowing) {
                stage.hide()
            }
        }
    }

    private fun ensureFxStageOnFxThread(): FxStage? {
        fxStage?.let { return it }
        val scene = fxScene ?: return null
        val stage = FxStage().apply {
            title = this@DesktopStageWindow.title
            minWidth = 960.0
            minHeight = 540.0
            fullScreenExitHint = ""
            fullScreenExitKeyCombination = FxKeyCombination.NO_MATCH
            this.scene = scene
            isMaximized = true
            setOnCloseRequest { ev ->
                ev.consume()
                SwingUtilities.invokeLater {
                    dispose()
                    System.exit(0)
                }
            }
        }
        val ico = resolvedIconFile
        if (ico != null && ico.name.endsWith(".png", ignoreCase = true)) {
            runCatching { stage.icons.add(FxImage(ico.toURI().toString())) }
        } else {
            val img = iconImage
            if (img != null) {
                runCatching {
                    val bw = img.getWidth(null).coerceAtLeast(32)
                    val bh = img.getHeight(null).coerceAtLeast(32)
                    val bimg = BufferedImage(bw, bh, BufferedImage.TYPE_INT_ARGB)
                    val g2 = bimg.createGraphics()
                    g2.drawImage(img, 0, 0, bw, bh, null)
                    g2.dispose()
                    stage.icons.add(SwingFXUtils.toFXImage(bimg, null))
                }
            }
        }
        fxStage = stage
        return stage
    }

    private fun applyFxDisplayRouteOnFxThread(stage: FxStage, screenIndex: Int, fullScreen: Boolean) {
        val screens = FxScreen.getScreens()
        val targetScreen = if (screens.isNotEmpty()) {
            screens.getOrElse(screenIndex.coerceIn(0, screens.lastIndex)) { FxScreen.getPrimary() }
        } else {
            FxScreen.getPrimary()
        }
        val bounds = targetScreen.visualBounds
        if (fullScreen) {
            stage.x = bounds.minX
            stage.y = bounds.minY
            stage.isFullScreen = true
        } else {
            stage.isFullScreen = false
            stage.x = bounds.minX
            stage.y = bounds.minY
            stage.isMaximized = true
        }
    }

    private fun handleWheelScroll(rot: Int) {
        lastUserInteractionTime = System.currentTimeMillis()
        if (isLyricsPreviewModalOpen) {
            scrollLyricsPreview(rot * 2)
        } else if (isDrawerOpen) {
            when (drawerTab) {
                1 -> scrollSearch(rot * 2)
                2 -> scrollQueue(rot)
                3 -> scrollSettings(rot * 28)
            }
        }
    }

    private fun installFxSceneInputHandlers(scene: Scene) {
        scene.setOnMouseMoved {
            lastUserInteractionTime = System.currentTimeMillis()
        }
        scene.setOnMouseDragged { ev ->
            val mx = ev.x.toInt()
            SwingUtilities.invokeLater {
                lastUserInteractionTime = System.currentTimeMillis()
                if (isDrawerOpen && drawerTab == 3 && activeSettingsSlider != null) {
                    handleSettingsSliderDrag(mx)
                }
            }
        }
        scene.setOnMousePressed { ev ->
            val mx = ev.x.toInt()
            val my = ev.y.toInt()
            SwingUtilities.invokeLater {
                lastUserInteractionTime = System.currentTimeMillis()
                handleCanvasClick(mx, my)
            }
        }
        scene.setOnMouseReleased {
            SwingUtilities.invokeLater {
                activeSettingsSlider = null
            }
        }
        scene.setOnScroll { ev ->
            val rot = when {
                ev.deltaY < 0.0 -> 1
                ev.deltaY > 0.0 -> -1
                else -> 0
            }
            if (rot != 0) {
                SwingUtilities.invokeLater { handleWheelScroll(rot) }
            }
        }
        scene.setOnKeyPressed { ev ->
            val code = ev.code
            if (code == FxKeyCode.TAB || code == FxKeyCode.SPACE || code == FxKeyCode.UP ||
                code == FxKeyCode.DOWN || code == FxKeyCode.PAGE_UP || code == FxKeyCode.PAGE_DOWN ||
                code == FxKeyCode.F11
            ) {
                ev.consume()
            }
            val mappedKeyCode = when (code) {
                FxKeyCode.F11 -> KeyEvent.VK_F11
                FxKeyCode.TAB -> KeyEvent.VK_TAB
                FxKeyCode.ESCAPE -> KeyEvent.VK_ESCAPE
                FxKeyCode.BACK_SPACE -> KeyEvent.VK_BACK_SPACE
                FxKeyCode.DELETE -> KeyEvent.VK_DELETE
                FxKeyCode.UP -> KeyEvent.VK_UP
                FxKeyCode.DOWN -> KeyEvent.VK_DOWN
                FxKeyCode.PAGE_UP -> KeyEvent.VK_PAGE_UP
                FxKeyCode.PAGE_DOWN -> KeyEvent.VK_PAGE_DOWN
                FxKeyCode.ENTER -> KeyEvent.VK_ENTER
                FxKeyCode.SPACE -> KeyEvent.VK_SPACE
                FxKeyCode.R -> KeyEvent.VK_R
                FxKeyCode.N -> KeyEvent.VK_N
                FxKeyCode.C -> KeyEvent.VK_C
                FxKeyCode.M -> KeyEvent.VK_M
                FxKeyCode.OPEN_BRACKET -> KeyEvent.VK_OPEN_BRACKET
                FxKeyCode.CLOSE_BRACKET -> KeyEvent.VK_CLOSE_BRACKET
                FxKeyCode.EQUALS -> KeyEvent.VK_EQUALS
                FxKeyCode.PLUS -> KeyEvent.VK_PLUS
                FxKeyCode.ADD -> KeyEvent.VK_ADD
                FxKeyCode.MINUS -> KeyEvent.VK_MINUS
                FxKeyCode.SUBTRACT -> KeyEvent.VK_SUBTRACT
                FxKeyCode.DIGIT0, FxKeyCode.NUMPAD0 -> KeyEvent.VK_0
                FxKeyCode.DIGIT1, FxKeyCode.NUMPAD1 -> KeyEvent.VK_1
                FxKeyCode.DIGIT2, FxKeyCode.NUMPAD2 -> KeyEvent.VK_2
                FxKeyCode.DIGIT3, FxKeyCode.NUMPAD3 -> KeyEvent.VK_3
                FxKeyCode.DIGIT4, FxKeyCode.NUMPAD4 -> KeyEvent.VK_4
                FxKeyCode.DIGIT5, FxKeyCode.NUMPAD5 -> KeyEvent.VK_5
                FxKeyCode.DIGIT6, FxKeyCode.NUMPAD6 -> KeyEvent.VK_6
                FxKeyCode.DIGIT7, FxKeyCode.NUMPAD7 -> KeyEvent.VK_7
                FxKeyCode.DIGIT8, FxKeyCode.NUMPAD8 -> KeyEvent.VK_8
                FxKeyCode.DIGIT9, FxKeyCode.NUMPAD9 -> KeyEvent.VK_9
                else -> KeyEvent.VK_UNDEFINED
            }
            val mappedChar: Char = when (code) {
                FxKeyCode.DIGIT0, FxKeyCode.NUMPAD0 -> '0'
                FxKeyCode.DIGIT1, FxKeyCode.NUMPAD1 -> '1'
                FxKeyCode.DIGIT2, FxKeyCode.NUMPAD2 -> '2'
                FxKeyCode.DIGIT3, FxKeyCode.NUMPAD3 -> '3'
                FxKeyCode.DIGIT4, FxKeyCode.NUMPAD4 -> '4'
                FxKeyCode.DIGIT5, FxKeyCode.NUMPAD5 -> '5'
                FxKeyCode.DIGIT6, FxKeyCode.NUMPAD6 -> '6'
                FxKeyCode.DIGIT7, FxKeyCode.NUMPAD7 -> '7'
                FxKeyCode.DIGIT8, FxKeyCode.NUMPAD8 -> '8'
                FxKeyCode.DIGIT9, FxKeyCode.NUMPAD9 -> '9'
                FxKeyCode.N -> 'n'
                else -> KeyEvent.CHAR_UNDEFINED
            }
            if (isDrawerOpen && drawerTab == 1) {
                if (mappedKeyCode in setOf(
                        KeyEvent.VK_ESCAPE,
                        KeyEvent.VK_BACK_SPACE,
                        KeyEvent.VK_UP,
                        KeyEvent.VK_DOWN,
                        KeyEvent.VK_PAGE_UP,
                        KeyEvent.VK_PAGE_DOWN,
                        KeyEvent.VK_ENTER,
                        KeyEvent.VK_F11
                    )
                ) {
                    SwingUtilities.invokeLater { handleKeyPressed(mappedKeyCode, mappedChar) }
                }
            } else if (mappedKeyCode != KeyEvent.VK_UNDEFINED) {
                SwingUtilities.invokeLater { handleKeyPressed(mappedKeyCode, mappedChar) }
            }
        }
        scene.setOnKeyTyped { ev ->
            val ch = ev.character?.firstOrNull() ?: KeyEvent.CHAR_UNDEFINED
            if (ch != KeyEvent.CHAR_UNDEFINED && ch.code in 32..126) {
                SwingUtilities.invokeLater {
                    if (isDrawerOpen && drawerTab == 1) {
                        handleSearchTypedChar(ch)
                    }
                }
            }
        }
    }

    private fun initMouseListeners() {
        val targets = listOf(stageCanvas)
        for (target in targets) {
            target.addMouseMotionListener(object : MouseMotionAdapter() {
                override fun mouseMoved(e: MouseEvent) {
                    lastUserInteractionTime = System.currentTimeMillis()
                }

                override fun mouseDragged(e: MouseEvent) {
                    lastUserInteractionTime = System.currentTimeMillis()
                    if (isDrawerOpen && drawerTab == 3 && activeSettingsSlider != null) {
                        handleSettingsSliderDrag(e.x)
                    }
                }
            })

            target.addMouseListener(object : MouseAdapter() {
                override fun mousePressed(e: MouseEvent) {
                    requestFocusInWindow()
                    lastUserInteractionTime = System.currentTimeMillis()
                    handleCanvasClick(e.x, e.y)
                }

                override fun mouseReleased(e: MouseEvent) {
                    activeSettingsSlider = null
                }
            })

            target.addMouseWheelListener { e ->
                handleWheelScroll(e.wheelRotation)
            }
        }
    }

    fun scrollSettings(deltaPx: Int) {
        settingsScrollOffset = (settingsScrollOffset + deltaPx).coerceIn(0, settingsMaxScroll.coerceAtLeast(0))
        renderStageFrame()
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

    private fun handleSearchTypedChar(ch: Char) {
        lastUserInteractionTime = System.currentTimeMillis()
        if (isDrawerOpen && drawerTab == 1 && ch != KeyEvent.CHAR_UNDEFINED && ch.code in 32..126) {
            searchQuery += ch
            searchScrollOffset = 0
            updateSearch()
        }
    }

    internal fun handleKeyPressed(keyCode: Int, keyChar: Char = KeyEvent.CHAR_UNDEFINED) {
        lastUserInteractionTime = System.currentTimeMillis()

        // Route to Search Query if Search tab is active
        if (isDrawerOpen && drawerTab == 1) {
            when (keyCode) {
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
                    if (keyChar != KeyEvent.CHAR_UNDEFINED && keyChar.code in 32..126 && keyCode != KeyEvent.VK_TAB && keyCode != KeyEvent.VK_F11) {
                        searchQuery += keyChar
                        searchScrollOffset = 0
                        updateSearch()
                        return
                    }
                }
            }
        }

        when {
            keyCode == KeyEvent.VK_F11 -> toggleFullScreen()
            keyCode == KeyEvent.VK_TAB -> {
                isDrawerOpen = !isDrawerOpen
                renderStageFrame()
            }
            keyCode == KeyEvent.VK_ESCAPE -> {
                if (isLyricsPreviewModalOpen) {
                    closeLyricsPreviewModal()
                } else if (rouletteController.isOpen) {
                    rouletteController.close()
                    renderStageFrame()
                } else if (isQrModalOpen) {
                    isQrModalOpen = false
                    renderStageFrame()
                } else if (isDrawerOpen) {
                    isDrawerOpen = false
                    renderStageFrame()
                } else if (isFullScreen) {
                    toggleFullScreen()
                }
            }
            keyCode == KeyEvent.VK_R -> {
                if (rouletteController.isOpen) rouletteController.close() else rouletteController.open()
                renderStageFrame()
            }
            keyChar in '0'..'9' -> {
                isDrawerOpen = true
                if (dialBuffer.length < 6) {
                    dialBuffer += keyChar
                    midiPlayer.playDigitVoice(keyChar)
                    renderStageFrame()
                }
            }
            keyCode == KeyEvent.VK_BACK_SPACE || keyCode == KeyEvent.VK_DELETE -> {
                if (dialBuffer.isNotEmpty()) {
                    dialBuffer = dialBuffer.substring(0, dialBuffer.length - 1)
                    renderStageFrame()
                }
            }
            keyCode == KeyEvent.VK_N || keyChar == 'n' || keyChar == 'N' -> {
                playNextInQueue(stopIfEmpty = true)
            }
            keyCode == KeyEvent.VK_ENTER -> {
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
            keyCode == KeyEvent.VK_C -> {
                midiPlayer.insertCoin(1)
            }
            keyCode == KeyEvent.VK_M -> {
                midiPlayer.toggleMelodyMute()
            }
            keyCode == KeyEvent.VK_OPEN_BRACKET -> {
                midiPlayer.setTempo(midiPlayer.playbackState.value.currentTempo - 1)
            }
            keyCode == KeyEvent.VK_CLOSE_BRACKET -> {
                midiPlayer.setTempo(midiPlayer.playbackState.value.currentTempo + 1)
            }
            keyCode == KeyEvent.VK_SPACE -> {
                val state = midiPlayer.playbackState.value
                if (state.isPlaying) {
                    if (!midiPlayer.isFadingOut) {
                        submitPlaybackTask {
                            midiPlayer.pause()
                            runOnEdtAndRequestRender()
                        }
                    }
                } else {
                    val num = dialBuffer.toIntOrNull()
                    if (num != null && num > 0) {
                        val song = repository.findSongByNumber(num)
                        if (song != null) {
                            playSongDirect(song)
                            dialBuffer = ""
                            isDrawerOpen = false
                        } else {
                            submitPlaybackTask {
                                midiPlayer.resume()
                                runOnEdtAndRequestRender()
                            }
                        }
                    } else if (state.currentSong != null) {
                        submitPlaybackTask {
                            midiPlayer.resume()
                            runOnEdtAndRequestRender()
                        }
                    } else {
                        val hasQueued = server?.reservationQueue?.let {
                            synchronized(it) { it.isNotEmpty() }
                        } == true
                        if (hasQueued) {
                            playNextInQueue(stopIfEmpty = false)
                        } else {
                            submitPlaybackTask {
                                midiPlayer.resume()
                                runOnEdtAndRequestRender()
                            }
                        }
                    }
                }
            }
            keyCode == KeyEvent.VK_EQUALS || keyCode == KeyEvent.VK_PLUS || keyCode == KeyEvent.VK_ADD -> {
                midiPlayer.setKey(midiPlayer.playbackState.value.currentKey + 1)
            }
            keyCode == KeyEvent.VK_MINUS || keyCode == KeyEvent.VK_SUBTRACT -> {
                midiPlayer.setKey(midiPlayer.playbackState.value.currentKey - 1)
            }
        }
    }

    private fun initKeyListeners() {
        addKeyListener(object : KeyAdapter() {
            override fun keyPressed(e: KeyEvent) {
                handleKeyPressed(e.keyCode, e.keyChar)
            }
        })
    }

    private fun updateSearch() {
        searchResults = repository.getCatalogPage(
            query = searchQuery,
            letter = searchLetter,
            category = searchCategory,
            filterMode = searchFilterMode,
            page = 0,
            limit = 300
        )
        val maxOffset = (searchResults.size - 7).coerceAtLeast(0)
        searchScrollOffset = searchScrollOffset.coerceIn(0, maxOffset)
        renderStageFrame()
    }

    @JvmOverloads
    private fun playSongDirect(
        song: DesktopSongItem,
        singerName: String? = null,
        battleP1: String? = null,
        battleP2: String? = null,
        dare: DesktopRouletteDare? = null
    ) {
        if (SwingUtilities.isEventDispatchThread()) {
            submitPlaybackTask {
                lastPlaybackWorkOnEdt = false
                lastPlaybackWorkThreadName = Thread.currentThread().name
                playSongDirect(song, singerName, battleP1, battleP2, dare)
                runOnEdtAndRequestRender()
            }
            return
        }
        if (midiPlayer.consumeCreditIfRequired()) {
            val bytes = repository.extractMidiBytes(song)
            if (bytes != null) {
                val effSinger = singerName?.trim()?.ifBlank { null } ?: activeSingerName
                activeSingerName = effSinger
                midiPlayer.playMidi(bytes, song, effSinger, battleP1, battleP2, dare)
            }
        }
    }

    internal fun handleCanvasClick(x: Int, y: Int) {
        lastUserInteractionTime = System.currentTimeMillis()
        stageCanvas.requestFocusInWindow()

        // 00. If Song Roulette / Mystery Wheel Overlay is Open
        if (rouletteController.isOpen) {
            when (val act = rouletteRenderer.handleClick(x, y, rouletteController)) {
                DesktopRouletteClickAction.Close -> rouletteController.close()
                DesktopRouletteClickAction.Spin -> {
                    rouletteController.startSpin(repository.searchSongs("", limit = 1000))
                }
                DesktopRouletteClickAction.Queue -> {
                    rouletteController.activeRevealResult()?.let { res ->
                        queueOrPlayRouletteResult(res, playNow = false)
                        rouletteController.close()
                    }
                }
                DesktopRouletteClickAction.PlayNow -> {
                    rouletteController.activeRevealResult()?.let { res ->
                        rouletteController.close()
                        submitPlaybackTask {
                            queueOrPlayRouletteResult(res, playNow = true)
                        }
                    }
                }
                DesktopRouletteClickAction.EditContestants -> {
                    val entered = promptTextSetting(
                        title = "Roulette Contestants",
                        message = "Enter contestant names (comma-separated):",
                        initialValue = rouletteController.contestants.joinToString(", "),
                        isPassword = false
                    )
                    if (entered != null) {
                        rouletteController.setContestantsCsv(entered)
                    }
                }
                DesktopRouletteClickAction.EditDare -> {
                    val title = promptTextSetting(
                        title = "Custom 1v1 Dare Title",
                        message = "Enter dare challenge (blank = random):",
                        initialValue = rouletteController.customDareTitle,
                        isPassword = false
                    )
                    if (title != null) {
                        rouletteController.customDareTitle = title.trim()
                        val penalty = promptTextSetting(
                            title = "Custom Dare Penalty",
                            message = "Enter fail penalty (blank = default):",
                            initialValue = rouletteController.customDarePenalty,
                            isPassword = false
                        )
                        if (penalty != null) rouletteController.customDarePenalty = penalty.trim()
                        val targetStr = promptTextSetting(
                            title = "Dare Target Score",
                            message = "Target score (50 - 100):",
                            initialValue = rouletteController.customTargetScore.toString(),
                            isPassword = false
                        )
                        targetStr?.trim()?.toIntOrNull()?.let {
                            rouletteController.customTargetScore = it.coerceIn(50, 100)
                        }
                    }
                }
                is DesktopRouletteClickAction.SelectMode -> {
                    rouletteController.mode = act.mode
                }
                DesktopRouletteClickAction.None -> Unit
            }
            renderStageFrame()
            return
        }

        // 0. If QR Remote Dialog is Open
        if (isQrModalOpen) {
            if (qrCloseBounds?.contains(x, y) == true || qrDoneBounds?.contains(x, y) == true) {
                isQrModalOpen = false
                renderStageFrame()
                return
            }
            if (qrSwitchIpBounds?.contains(x, y) == true) {
                val srv = server
                if (srv != null) {
                    val nextIp = if (srv.getAvailableLanCandidates().size > 1) {
                        srv.cyclePreferredLanIp()
                    } else {
                        srv.refreshNetworkIp()
                    }
                    midiPlayer.showHudMessage("WEB REMOTE IP: $nextIp:${srv.activePort}")
                }
                renderStageFrame()
                return
            }
            if (qrCopyBounds?.contains(x, y) == true) {
                val url = server?.serverUrl ?: "http://127.0.0.1:8080"
                try {
                    val sel = java.awt.datatransfer.StringSelection(url)
                    Toolkit.getDefaultToolkit().systemClipboard.setContents(sel, sel)
                    midiPlayer.showHudMessage("COPIED: $url")
                } catch (_: Exception) {
                    midiPlayer.showHudMessage("COPY FAILED: $url")
                }
                renderStageFrame()
                return
            }
            if (qrOpenBrowserBounds?.contains(x, y) == true) {
                val url = server?.serverUrl ?: "http://127.0.0.1:8080"
                try {
                    if (java.awt.Desktop.isDesktopSupported()) {
                        java.awt.Desktop.getDesktop().browse(java.net.URI(url))
                    }
                } catch (_: Exception) {
                    midiPlayer.showHudMessage("OPEN IN BROWSER: $url")
                }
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

        // 0c. If Full Lyrics Preview Dialog is Open
        if (isLyricsPreviewModalOpen) {
            if (lyricsPreviewCloseBounds?.contains(x, y) == true) {
                closeLyricsPreviewModal()
                return
            }
            val lineHit = lyricsPreviewLineBounds.firstOrNull { (rect, _) -> rect.contains(x, y) }
            if (lineHit != null) {
                val targetMs = lineHit.second.coerceAtLeast(0L)
                midiPlayer.seek(targetMs)
                val secs = (targetMs / 1000L).toInt()
                midiPlayer.showHudMessage(String.format("SEEKED TO %02d:%02d", secs / 60, secs % 60))
                renderStageFrame()
                return
            }
            val mb = lyricsPreviewModalBounds
            if (mb != null && !mb.contains(x, y)) {
                closeLyricsPreviewModal()
                return
            }
            return
        }

        val drawerW = 400

        // 1. Check Drawer Edge Collapse Tab (<) - only active when drawer is open
        if (drawerToggleBounds?.contains(x, y) == true) {
            isDrawerOpen = !isDrawerOpen
            renderStageFrame()
            return
        }

        // 2. Check Top-Left Floating Circle Buttons (Keypad / QR Remote / Hall of Fame / Roulette)
        if (keypadCircleBounds.contains(x, y)) {
            isDrawerOpen = !isDrawerOpen
            if (isDrawerOpen) drawerTab = 0
            renderStageFrame()
            return
        }

        if (qrCircleBounds.contains(x, y)) {
            isQrModalOpen = !isQrModalOpen
            if (isQrModalOpen) server?.refreshNetworkIp()
            renderStageFrame()
            return
        }

        if (hallOfFameCircleBounds.contains(x, y)) {
            isHallOfFameModalOpen = !isHallOfFameModalOpen
            if (isHallOfFameModalOpen) refreshHallOfFameRecordsAsync()
            renderStageFrame()
            return
        }

        if (rouletteCircleBounds.contains(x, y)) {
            if (rouletteController.isOpen) rouletteController.close() else rouletteController.open()
            renderStageFrame()
            return
        }

        // 2b. Clicking the Now Playing Pill opens the Full Lyrics Preview & Seek modal
        if (!isDrawerOpen && nowPlayingPillBounds?.contains(x, y) == true && midiPlayer.playbackState.value.isPlaying) {
            openLyricsPreviewModal()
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
        val vpW = stageViewportWidth
        if (!midiPlayer.playbackState.value.isPlaying && y in 180..380 && x in (vpW / 3)..(2 * vpW / 3)) {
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
                        if (!midiPlayer.isFadingOut) {
                            submitPlaybackTask {
                                midiPlayer.pause()
                                runOnEdtAndRequestRender()
                            }
                        }
                    } else {
                        val num = dialBuffer.toIntOrNull()
                        if (num != null && num > 0) {
                            val song = repository.findSongByNumber(num)
                            if (song != null) {
                                playSongDirect(song)
                                dialBuffer = ""
                                isDrawerOpen = false
                            } else {
                                submitPlaybackTask {
                                    midiPlayer.resume()
                                    runOnEdtAndRequestRender()
                                }
                            }
                        } else if (st.currentSong != null) {
                            submitPlaybackTask {
                                midiPlayer.resume()
                                runOnEdtAndRequestRender()
                            }
                        } else {
                            val next = server?.reservationQueue?.firstOrNull()
                            if (next != null) {
                                server.reservationQueue.removeAt(0)
                                val s = repository.findSongByNumber(next.number)
                                if (s != null) {
                                    playSongDirect(s)
                                    isDrawerOpen = false
                                } else {
                                    submitPlaybackTask {
                                        midiPlayer.resume()
                                        runOnEdtAndRequestRender()
                                    }
                                }
                            } else {
                                submitPlaybackTask {
                                    midiPlayer.resume()
                                    runOnEdtAndRequestRender()
                                }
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
                        submitPlaybackTask {
                            midiPlayer.stop()
                            runOnEdtAndRequestRender()
                        }
                    }
                }
                x in 314..382 -> submitPlaybackTask {
                    midiPlayer.stop()
                    runOnEdtAndRequestRender()
                }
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
                                                    singerName = "Stage"
                                                )
                                            )
                                        }
                                    }
                                    dialBuffer = ""
                                }
                            }
                            "CANCEL" -> {
                                if (dialBuffer.isNotEmpty()) {
                                    dialBuffer = dialBuffer.substring(0, dialBuffer.length - 1)
                                } else if (midiPlayer.playbackState.value.isPlaying || midiPlayer.playbackState.value.currentSong != null) {
                                    submitPlaybackTask {
                                        midiPlayer.cancelSong()
                                        runOnEdtAndRequestRender()
                                    }
                                }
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
                                                singerName = "Priority"
                                            )
                                        )
                                    }
                                    dialBuffer = ""
                                }
                            }
                            else -> {
                                if (dialBuffer.length < 6 && lbl.length == 1 && lbl[0] in '0'..'9') {
                                    dialBuffer += lbl
                                    midiPlayer.playDigitVoice(lbl[0])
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

    internal fun handleSearchClick(x: Int, y: Int) {
        // 1. Search Bar at Y ~ 58..92
        if (y in 58..92) {
            stageCanvas.requestFocusInWindow()
            // Click [ X ] Clear Button inside search bar
            if (x in 345..380 && searchQuery.isNotEmpty()) {
                searchQuery = ""
                searchScrollOffset = 0
                updateSearch()
            }
            return
        }

        // 2. Quick Filter & Category Chips at Y ~ 96..118 (8 chips: ALL, FAV, REC, POP, OPM, ROCK, DUET, BLLD)
        if (y in 96..118) {
            for (i in 0 until 8) {
                val cx1 = 18 + (i * 46)
                val cx2 = cx1 + 43
                if (x in cx1..cx2) {
                    when (i) {
                        0 -> {
                            searchFilterMode = "ALL"
                            searchCategory = ""
                        }
                        1 -> {
                            searchFilterMode = if (searchFilterMode == "FAVORITES") "ALL" else "FAVORITES"
                        }
                        2 -> {
                            searchFilterMode = if (searchFilterMode == "RECENT") "ALL" else "RECENT"
                        }
                        3 -> {
                            searchCategory = if (searchCategory == "popular") "" else "popular"
                        }
                        4 -> {
                            searchCategory = if (searchCategory == "opm") "" else "opm"
                        }
                        5 -> {
                            searchCategory = if (searchCategory == "rock90s") "" else "rock90s"
                        }
                        6 -> {
                            searchCategory = if (searchCategory == "duet") "" else "duet"
                        }
                        7 -> {
                            searchCategory = if (searchCategory == "hugot") "" else "hugot"
                        }
                    }
                    searchScrollOffset = 0
                    updateSearch()
                    return
                }
            }
        }

        // 3. A-Z + # Letter Paging Strip at Y ~ 122..158
        if (y in 122..158) {
            val row1Letters = listOf("ALL", "A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L", "M")
            val row2Letters = listOf("N", "O", "P", "Q", "R", "S", "T", "U", "V", "W", "X", "Y", "Z", "#")
            val targetRow = if (y <= 139) row1Letters else row2Letters
            for (col in targetRow.indices) {
                val lx1 = 18 + (col * 26)
                val lx2 = lx1 + 24
                if (x in lx1..lx2) {
                    searchLetter = targetRow[col]
                    searchScrollOffset = 0
                    updateSearch()
                    return
                }
            }
        }

        // 4. Pagination Controls at Y ~ 162..186: [ Up ] and [ Down ] (7 items per page)
        if (y in 162..186) {
            if (x in 280..325) {
                scrollSearch(-7)
                return
            } else if (x in 335..380) {
                scrollSearch(7)
                return
            }
        }

        // 5. Song item rows at Y ~ 190 onwards (7 items visible per page)
        val startY = 190
        val rowH = 48
        val visibleResults = searchResults.drop(searchScrollOffset).take(7)
        for (i in visibleResults.indices) {
            val ry = startY + (i * rowH)
            if (y in ry..(ry + rowH - 4)) {
                val song = visibleResults[i]
                // Favorite Star Toggle: x in 20..44
                if (x in 20..44) {
                    val nowFav = repository.toggleFavorite(song.songNumber)
                    midiPlayer.showHudMessage(
                        if (nowFav) "FAVORITED: ${song.title}" else "UNFAVORITED: ${song.title}"
                    )
                    if (searchFilterMode == "FAVORITES") {
                        updateSearch()
                    } else {
                        renderStageFrame()
                    }
                    return
                }
                // EDT (Edit Title/Artist Metadata): x in 212..246
                if (x in 212..246) {
                    val newTitle = promptTextSetting(
                        title = "Edit Song Title (#${song.songNumber})",
                        message = "Enter custom song title:",
                        initialValue = song.title,
                        isPassword = false
                    )
                    if (newTitle != null && newTitle.isNotBlank()) {
                        val newArtist = promptTextSetting(
                            title = "Edit Song Artist (#${song.songNumber})",
                            message = "Enter custom artist name:",
                            initialValue = song.artist,
                            isPassword = false
                        ) ?: song.artist
                        repository.updateSongMetadata(
                            songNumber = song.songNumber,
                            customTitle = newTitle.trim(),
                            customArtist = newArtist.trim().ifBlank { song.artist }
                        )
                        midiPlayer.showHudMessage("UPDATED #${song.songNumber}")
                        updateSearch()
                    }
                    return
                }
                // HID (Hide Song from Library): x in 248..280
                if (x in 248..280) {
                    repository.setHidden(song.songNumber, true)
                    midiPlayer.showHudMessage("HIDDEN: ${song.title}")
                    updateSearch()
                    return
                }
                // +RSV Button: x in 284..332
                if (x in 284..332) {
                    if (midiPlayer.consumeCreditIfRequired()) {
                        server?.reservationQueue?.add(
                            com.example.midikaraokeplayer.desktop.model.QueuedSong(
                                index = server.reservationQueue.size,
                                number = song.songNumber,
                                title = song.title,
                                artist = song.artist,
                                singerName = "Search"
                            )
                        )
                    }
                    renderStageFrame()
                    return
                }
                // Sing Button: x in 336..382
                if (x in 336..382) {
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
                        val pair = item.resolvedBattlePair()
                        if (song != null) playSongDirect(song, item.singerName, pair?.first, pair?.second, item.dare)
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

    internal fun updateStageSettings(
        notifyListener: Boolean = true,
        persist: Boolean = true,
        transform: (DesktopStageSettings) -> DesktopStageSettings
    ): DesktopStageSettings {
        val prevBgvEnabled = stageSettings.isBgvEnabled
        val prevSelectedBgv = stageSettings.selectedBgvName
        val updated = transform(stageSettings)
        stageSettings = updated
        if (fxToolkitReady && updated.isBgvEnabled != prevBgvEnabled) {
            syncBgvPlayerPlayState(updated.isBgvEnabled)
        }
        if (fxToolkitReady && updated.selectedBgvName != prevSelectedBgv && updated.isBgvEnabled) {
            Platform.runLater {
                val cur = currentBgvPlayer
                val curFile = currentBgvFilePath?.let { File(it) }
                if (cur != null && curFile != null) {
                    val singleLoop = shouldLoopSingleBgv()
                    attachActiveBgvCallbacks(cur, curFile, singleLoop, bgvLoadGeneration.get())
                    if (!singleLoop) {
                        schedulePrewarmNextBgvOnFxThread(4000.0)
                    } else {
                        prewarmTimer?.stop()
                        disposeBgvPlayerAsync(prewarmedBgvPlayer)
                        prewarmedBgvPlayer = null
                        prewarmedBgvFilePath = null
                        prewarmedBgvReady = false
                    }
                }
            }
        }
        if (persist) {
            DesktopStageSettingsManager.saveSettings(updated)
        }
        if (notifyListener) {
            onStageSettingsChanged?.invoke(updated)
        }
        renderStageFrame()
        return updated
    }

    private fun promptTextSetting(
        title: String,
        message: String,
        initialValue: String,
        isPassword: Boolean
    ): String? {
        val provider = textPromptProvider
        if (provider != null) {
            return provider(title, message, initialValue, isPassword)
        }
        val panel = JPanel(BorderLayout(8, 8))
        val msgLabel = JLabel(message)
        val field: JTextField = if (isPassword) {
            JPasswordField(initialValue, 22)
        } else {
            JTextField(initialValue, 22)
        }
        panel.add(msgLabel, BorderLayout.NORTH)
        panel.add(field, BorderLayout.CENTER)
        val result = JOptionPane.showConfirmDialog(
            swingDialogOwner,
            panel,
            title,
            JOptionPane.OK_CANCEL_OPTION,
            JOptionPane.PLAIN_MESSAGE
        )
        return if (result == JOptionPane.OK_OPTION) {
            if (field is JPasswordField) String(field.password) else field.text
        } else {
            null
        }
    }

    internal fun handleSettingsSliderDrag(x: Int) {
        val sliderId = activeSettingsSlider ?: return
        val frac = ((x - 32f) / (366f - 32f)).coerceIn(0f, 1f)
        when (sliderId) {
            "LYRIC_SIZE" -> {
                val rawPct = (60 + kotlin.math.round(frac * 140f).toInt()).coerceIn(60, 200)
                val snappedScale = if (rawPct in 98..102) 1.0f else (rawPct / 100f)
                updateStageSettings { it.copy(lyricFontScale = snappedScale) }
                return
            }
            "LYRIC_POS" -> {
                val rawPct = kotlin.math.round(frac * 100f).toInt().coerceIn(0, 100)
                val snappedPos = if (rawPct in 23..27) 0.25f else (rawPct / 100f)
                updateStageSettings { it.copy(lyricVerticalPos = snappedPos) }
                return
            }
            "LYRIC_SYNC" -> {
                val rawMs = kotlin.math.round(((frac - 0.5f) * 500f) / 5f).toInt() * 5
                val snappedMs = if (kotlin.math.abs(rawMs) <= 8) 0 else rawMs.coerceIn(-250, 250)
                updateStageSettings { it.copy(lyricSyncOffsetMs = snappedMs) }
                return
            }
            "LYRIC_SCRIM" -> {
                val level = if (frac <= 0.015f) 0.0f else frac.coerceIn(0f, 1f)
                updateStageSettings {
                    it.copy(
                        lyricScrimLevel = level,
                        isLyricScrimEnabled = level > 0.01f
                    )
                }
                return
            }
            "OUTLINE_GLOW" -> {
                val intensity = (frac * 2.0f).coerceIn(0f, 2.0f)
                updateStageSettings {
                    it.copy(
                        lyricOutlineGlowIntensity = intensity,
                        lyricOutlineThickness = (6.0f * intensity).coerceIn(1.0f, 16.0f)
                    )
                }
                return
            }
            "MASTER_VOL" -> {
                val gain = (frac * 1.5f).coerceIn(0f, 1.5f)
                midiPlayer.setMasterMusicVolume(gain)
                updateStageSettings { it.copy(masterVolume = gain) }
                return
            }
            "GUIDE_VOL" -> {
                val gain = frac.coerceIn(0f, 1.0f)
                midiPlayer.setGuideMelodyVolume(gain)
                updateStageSettings { it.copy(guideMelodyVolume = gain) }
                return
            }
            "REVERB" -> {
                val amount = frac.coerceIn(0f, 1.0f)
                midiPlayer.setReverbLevel(amount)
                updateStageSettings { it.copy(midiReverbLevel = amount) }
                return
            }
            "BASS_BOOST" -> {
                val db = (frac * 12.0f).coerceIn(0f, 12.0f)
                midiPlayer.setBassBoostDb(db)
                updateStageSettings { it.copy(bassBoostDb = db) }
                return
            }
            "MIC_VOL" -> {
                val vol = (frac * 1.5f).coerceIn(0f, 1.5f)
                midiPlayer.setMicVolume(vol)
                updateStageSettings { it.copy(micVolume = vol) }
                return
            }
            "ECHO_LEVEL" -> {
                val echo = frac.coerceIn(0f, 1.0f)
                midiPlayer.setEchoLevel(echo)
                updateStageSettings { it.copy(echoLevel = echo) }
                return
            }
            "VOCAL_EQ_LOW", "VOCAL_EQ_MID", "VOCAL_EQ_HIGH" -> {
                val rawDb = ((frac - 0.5f) * 24.0f).coerceIn(-12.0f, 12.0f)
                val rounded = kotlin.math.round(rawDb * 2.0f) / 2.0f
                val snappedDb = if (kotlin.math.abs(rounded) <= 0.4f) 0.0f else rounded
                when (sliderId) {
                    "VOCAL_EQ_LOW" -> midiPlayer.setVocalEqLowDb(snappedDb)
                    "VOCAL_EQ_MID" -> midiPlayer.setVocalEqMidDb(snappedDb)
                    "VOCAL_EQ_HIGH" -> midiPlayer.setVocalEqHighDb(snappedDb)
                }
                val fx = midiPlayer.micFxEngine
                updateStageSettings {
                    it.copy(
                        vocalEqPreset = fx.vocalEqPreset.name,
                        vocalEqLowDb = fx.vocalEqLowDb,
                        vocalEqMidDb = fx.vocalEqMidDb,
                        vocalEqHighDb = fx.vocalEqHighDb
                    )
                }
                return
            }
        }
    }

    internal fun isMicInputActive(): Boolean =
        midiPlayer.pitchScorer.micCapture.isActive || midiPlayer.pitchScorer.scoreState.value.isMicEnabled

    internal data class Tab0SettingsLayout(
        val bgvCardY: Float,
        val bgvCardH: Float,
        val bgvAutoRowY: Float,
        val bgvListStartY: Float,
        val fontCardY: Float,
        val fontCardH: Float,
        val fontListStartY: Float,
        val toolsCardY: Float,
        val toolsCardH: Float,
        val toolsPreviewRowY: Float,
        val toolsSongbookAzRowY: Float,
        val toolsSongbookCatRowY: Float,
        val totalBottom: Int
    )

    internal fun computeTab0Layout(): Tab0SettingsLayout {
        val bgvCardY = 750f
        val bgvAutoRowY = bgvCardY + 34f
        val bgvListStartY = bgvAutoRowY + 38f
        val bgvCount = bgvVideos.size.coerceAtLeast(1)
        val bgvCardH = 34f + 38f + (bgvCount * 36f) + 8f

        val fontCardY = bgvCardY + bgvCardH + 10f
        val fontListStartY = fontCardY + 34f
        val fontCount = availableLyricFonts.size.coerceAtLeast(1)
        val fontCardH = 34f + (fontCount * 36f) + 8f

        val toolsCardY = fontCardY + fontCardH + 10f
        val toolsPreviewRowY = toolsCardY + 34f
        val toolsSongbookAzRowY = toolsPreviewRowY + 44f
        val toolsSongbookCatRowY = toolsSongbookAzRowY + 44f
        val toolsCardH = 34f + 44f + 44f + 46f
        val totalBottom = (toolsCardY + toolsCardH + 10f).toInt()

        return Tab0SettingsLayout(
            bgvCardY = bgvCardY,
            bgvCardH = bgvCardH,
            bgvAutoRowY = bgvAutoRowY,
            bgvListStartY = bgvListStartY,
            fontCardY = fontCardY,
            fontCardH = fontCardH,
            fontListStartY = fontListStartY,
            toolsCardY = toolsCardY,
            toolsCardH = toolsCardH,
            toolsPreviewRowY = toolsPreviewRowY,
            toolsSongbookAzRowY = toolsSongbookAzRowY,
            toolsSongbookCatRowY = toolsSongbookCatRowY,
            totalBottom = totalBottom
        )
    }

    internal fun handleSettingsClick(x: Int, y: Int) {
        // 1. Category Sub-Nav Chips at Y ~ 56..88: [ Display ] [ Audio ] [ Party ]
        if (y in 56..88) {
            val nextTab = when {
                x in 16..134 -> 0
                x in 140..258 -> 1
                x in 264..382 -> 2
                else -> stageSettings.settingsCategoryTab
            }
            settingsScrollOffset = 0
            updateStageSettings { it.copy(settingsCategoryTab = nextTab) }
            return
        }

        if (y < 94) return
        val cy = y + settingsScrollOffset
        val catTab = stageSettings.settingsCategoryTab
        val isLeft = x in 240..266
        val isRight = x in 358..384
        val isAction = x in 240..384

        when (catTab) {
            0 -> { // DISPLAY & VIDEO (BGV) + LYRICS ADJUSTER & STYLE
                // Card 1: DISPLAY & STAGE VIDEO (98..310)
                // Row 0: Video BGV Toggle (Y ~ 132..170)
                if (cy in 132..170 && (isLeft || isRight || isAction)) {
                    updateStageSettings { it.copy(isBgvEnabled = !it.isBgvEnabled) }
                    return
                }
                // Row 1: BGV Dimmer (Y ~ 176..214)
                if (cy in 176..214 && (isLeft || isRight)) {
                    val steps = listOf(0.0f, 0.15f, 0.30f, 0.40f, 0.55f, 0.70f, 0.80f)
                    val curIdx = steps.indexOfFirst { kotlin.math.abs(it - stageSettings.bgvDimmerLevel) < 0.08f }.coerceAtLeast(0)
                    val newIdx = if (isLeft) (curIdx - 1 + steps.size) % steps.size else (curIdx + 1) % steps.size
                    updateStageSettings { it.copy(bgvDimmerLevel = steps[newIdx]) }
                    return
                }
                // Row 2: 10-Foot Stage Mode (Y ~ 220..258)
                if (cy in 220..258 && (isLeft || isRight || isAction)) {
                    updateStageSettings { it.copy(is10FootStageModeEnabled = !it.is10FootStageModeEnabled) }
                    return
                }
                // Row 3: Background Video Selector (Y ~ 264..302)
                if (cy in 264..302 && isAction) {
                    nextBgvVideo()
                    onStageSettingsChanged?.invoke(stageSettings)
                    renderStageFrame()
                    return
                }

                // Card 2: LYRICS ADJUSTER & STYLE (320..740)
                // Header Reset button (Y ~ 320..350, X ~ 300..384)
                if (cy in 320..350 && x in 300..384) {
                    updateStageSettings {
                        it.copy(
                            lyricFontScale = 1.0f,
                            lyricVerticalPos = 0.25f,
                            lyricSyncOffsetMs = 0,
                            isLyricScrimEnabled = false,
                            lyricScrimLevel = 0.0f,
                            lyricOutlineGlowIntensity = 1.0f,
                            lyricOutlineThickness = 6.0f
                        )
                    }
                    midiPlayer.showHudMessage("LYRICS ADJUSTER RESET TO DEFAULT")
                    return
                }
                // Row 4: Lyric Size % Slider (Y ~ 354..398)
                if (cy in 354..398 && x in 24..376) {
                    activeSettingsSlider = "LYRIC_SIZE"
                    handleSettingsSliderDrag(x)
                    return
                }
                // Row 5: Lyric Vertical Position Slider (Y ~ 404..448)
                if (cy in 404..448 && x in 24..376) {
                    activeSettingsSlider = "LYRIC_POS"
                    handleSettingsSliderDrag(x)
                    return
                }
                // Row 6: Lyric Sync Offset ms Slider (Y ~ 454..498)
                if (cy in 454..498 && x in 24..376) {
                    activeSettingsSlider = "LYRIC_SYNC"
                    handleSettingsSliderDrag(x)
                    return
                }
                // Row 7: Lyric Contrast Scrim % Slider (Y ~ 504..548)
                if (cy in 504..548 && x in 24..376) {
                    activeSettingsSlider = "LYRIC_SCRIM"
                    handleSettingsSliderDrag(x)
                    return
                }
                // Row 8: Lyric Style Preset (Y ~ 554..592)
                if (cy in 554..592 && (isLeft || isRight)) {
                    val presets = LyricStylePreset.entries
                    val curIdx = presets.indexOf(stageSettings.resolvedStylePreset).coerceAtLeast(0)
                    val newIdx = if (isLeft) (curIdx - 1 + presets.size) % presets.size else (curIdx + 1) % presets.size
                    val nextPreset = presets[newIdx]
                    updateStageSettings {
                        it.copy(
                            lyricStylePreset = nextPreset.displayName,
                            lyricHighlightColorHex = nextPreset.activeHex
                        )
                    }
                    return
                }
                // Row 9: Lyric Palette Swatches (Y ~ 598..636)
                if (cy in 598..636) {
                    for (i in DesktopStageSettingsManager.PALETTE.indices) {
                        val cx = 200 + (i * 36)
                        if (x in (cx - 15)..(cx + 15)) {
                            val p = DesktopStageSettingsManager.PALETTE[i]
                            updateStageSettings { it.copy(lyricHighlightColorHex = p.hex) }
                            return
                        }
                    }
                }
                // Row 10: Outline / Glow Slider (Y ~ 642..686)
                if (cy in 642..686 && x in 24..376) {
                    activeSettingsSlider = "OUTLINE_GLOW"
                    handleSettingsSliderDrag(x)
                    return
                }
                // Row 11: Pre-Lyric Countdown (Y ~ 692..730)
                if (cy in 692..730 && (isLeft || isRight || isAction)) {
                    val nextEnabled = !stageSettings.isCountdownEnabled
                    midiPlayer.setCountdownEnabled(nextEnabled)
                    updateStageSettings { it.copy(isCountdownEnabled = nextEnabled) }
                    return
                }

                // Card 3: BGV VIDEO PICKER
                val t0 = computeTab0Layout()
                val bgvHeaderY1 = t0.bgvCardY.toInt()
                val bgvHeaderY2 = (t0.bgvCardY + 30f).toInt()
                if (cy in bgvHeaderY1..bgvHeaderY2 && x in 300..384) {
                    refreshBgvVideos(autoLoad = fxToolkitReady)
                    midiPlayer.showHudMessage("BGV LIST REFRESHED (${bgvVideos.size})")
                    return
                }
                if (cy in t0.bgvAutoRowY.toInt()..(t0.bgvAutoRowY + 34f).toInt() && x in 16..384) {
                    updateStageSettings { it.copy(selectedBgvName = "") }
                    midiPlayer.showHudMessage("BGV: AUTO-CYCLE ON SONG")
                    return
                }
                for (i in bgvVideos.indices) {
                    val ry = (t0.bgvListStartY + i * 36f).toInt()
                    if (cy in ry..(ry + 32) && x in 16..384) {
                        selectBgvVideo(i)
                        return
                    }
                }

                // Card 4: LYRIC FONT SELECTOR
                val fontHeaderY1 = t0.fontCardY.toInt()
                val fontHeaderY2 = (t0.fontCardY + 30f).toInt()
                if (cy in fontHeaderY1..fontHeaderY2 && x in 300..384) {
                    val scanned = refreshLyricFonts()
                    midiPlayer.showHudMessage("LYRIC FONTS SCANNED (${scanned.size})")
                    return
                }
                for (i in availableLyricFonts.indices) {
                    val ry = (t0.fontListStartY + i * 36f).toInt()
                    if (cy in ry..(ry + 32) && x in 16..384) {
                        selectLyricFont(availableLyricFonts[i])
                        return
                    }
                }

                // Card 5: STAGE TOOLS & SONGBOOK
                if (cy in t0.toolsPreviewRowY.toInt()..(t0.toolsPreviewRowY + 38f).toInt() && isAction) {
                    openLyricsPreviewModal()
                    isDrawerOpen = false
                    renderStageFrame()
                    return
                }
                if (cy in t0.toolsSongbookAzRowY.toInt()..(t0.toolsSongbookAzRowY + 38f).toInt() && isAction) {
                    exportSongbookFromSettings(SongbookGrouping.ALPHABETICAL)
                    return
                }
                if (cy in t0.toolsSongbookCatRowY.toInt()..(t0.toolsSongbookCatRowY + 38f).toInt() && isAction) {
                    exportSongbookFromSettings(SongbookGrouping.CATEGORY)
                    return
                }
            }
            1 -> { // AUDIO & VOCALS
                // Section Card 1: AUDIO MIXER & DSP (98..422)
                // Slider 0: Master Music Track (0%..150%) at Y ~ 132..176
                if (cy in 132..176 && x in 24..376) {
                    activeSettingsSlider = "MASTER_VOL"
                    handleSettingsSliderDrag(x)
                    return
                }
                // Slider 1: Guide Melody Voice (0%..100%) at Y ~ 182..226
                if (cy in 182..226 && x in 24..376) {
                    activeSettingsSlider = "GUIDE_VOL"
                    handleSettingsSliderDrag(x)
                    return
                }
                // Slider 2: MIDI Music Reverb (0%..100%) at Y ~ 232..276
                if (cy in 232..276 && x in 24..376) {
                    activeSettingsSlider = "REVERB"
                    handleSettingsSliderDrag(x)
                    return
                }
                // Slider 3: Bass Output Boost (0..+12 dB) at Y ~ 282..326
                if (cy in 282..326 && x in 24..376) {
                    activeSettingsSlider = "BASS_BOOST"
                    handleSettingsSliderDrag(x)
                    return
                }
                // Toggle 4: Vocal Auto-Ducking (ON / OFF) at Y ~ 332..370
                if (cy in 332..370 && (isLeft || isRight || isAction)) {
                    val newEnabled = !stageSettings.isVocalDuckingEnabled
                    midiPlayer.setVocalDuckingEnabled(newEnabled)
                    updateStageSettings { it.copy(isVocalDuckingEnabled = newEnabled) }
                    return
                }
                // Toggle 5: Mic Input (Scoring & FX) (LIVE / OFF) at Y ~ 376..414
                if (cy in 376..414 && (isLeft || isRight || isAction)) {
                    val wantOn = !isMicInputActive()
                    val actualOn = if (wantOn) {
                        midiPlayer.pitchScorer.start()
                    } else {
                        midiPlayer.pitchScorer.stop()
                        false
                    }
                    updateStageSettings { it.copy(isMicEnabled = actualOn) }
                    midiPlayer.showHudMessage(
                        if (actualOn) "MICROPHONE: LIVE"
                        else if (wantOn) "MICROPHONE UNAVAILABLE"
                        else "MICROPHONE: OFF"
                    )
                    return
                }

                // Section Card 2: GUIDE MODE & SYNTH ENGINE (432..644)
                // Row 6: Guide Mode (Y ~ 466..504)
                if (cy in 466..504 && (isLeft || isRight)) {
                    val modes = listOf("OFF", "SOFT", "FULL", "AUTO")
                    val curIdx = modes.indexOf(stageSettings.melodyGuideMode).coerceAtLeast(0)
                    val newIdx = if (isLeft) (curIdx - 1 + modes.size) % modes.size else (curIdx + 1) % modes.size
                    val newMode = modes[newIdx]
                    midiPlayer.setMelodyGuideMode(newMode, stageSettings.softGuideVolume)
                    updateStageSettings { it.copy(melodyGuideMode = newMode) }
                    return
                }
                // Row 7: Soft Guide Volume (Y ~ 510..548)
                if (cy in 510..548 && (isLeft || isRight)) {
                    val volumes = listOf(0.15f, 0.25f, 0.35f, 0.50f, 0.65f)
                    val curIdx = volumes.indexOfFirst { kotlin.math.abs(it - stageSettings.softGuideVolume) < 0.06f }.coerceAtLeast(0)
                    val newIdx = if (isLeft) (curIdx - 1 + volumes.size) % volumes.size else (curIdx + 1) % volumes.size
                    midiPlayer.setSoftGuideVolume(volumes[newIdx])
                    updateStageSettings { it.copy(softGuideVolume = volumes[newIdx]) }
                    return
                }
                // Row 8: Synthesizer Engine Toggle (Y ~ 554..592) — RUSTYSYNTH <-> BASSMIDI (click anywhere on row)
                if (cy in 554..592 && x in 16..384) {
                    val nextEngine = midiPlayer.toggleSynthEngine()
                    updateStageSettings { it.copy(synthEngine = nextEngine) }
                    return
                }
                // Row 9: SoundFont (.sf2) Bank Picker & Actions (Y ~ 598..636)
                if (cy in 598..636 && isAction) {
                    if (x in 288..332) {
                        midiPlayer.resetToDefaultSoundFont()
                        updateStageSettings { it.copy(customSoundFontPath = "", selectedSoundFontPath = "") }
                    } else if (x in 336..380) {
                        openSoundFontsFolder()
                    } else {
                        showSoundFontChooserDialog()
                    }
                    return
                }
                // Section Card 3: SYNTHESIZER ENGINE (654..826)
                // Row 10: Max Polyphony (Y ~ 688..726)
                if (cy in 688..726 && (isLeft || isRight || isAction)) {
                    val options = listOf(32, 64, 128, 256)
                    val curIdx = options.indexOf(stageSettings.maxPolyphony).let { if (it >= 0) it else 1 }
                    val newIdx = if (isLeft) (curIdx - 1 + options.size) % options.size else (curIdx + 1) % options.size
                    val nextVoices = options[newIdx]
                    midiPlayer.setMaxPolyphony(nextVoices)
                    updateStageSettings { it.copy(maxPolyphony = nextVoices) }
                    return
                }
                // Row 11: Audio Panic (Y ~ 732..770)
                if (cy in 732..770 && isAction) {
                    midiPlayer.triggerAudioPanic()
                    renderStageFrame()
                    return
                }
                // Row 12: Restart Audio Stream (Y ~ 776..814)
                if (cy in 776..814 && isAction) {
                    java.util.concurrent.CompletableFuture.runAsync {
                        midiPlayer.restartAudioStream()
                        javax.swing.SwingUtilities.invokeLater { renderStageFrame() }
                    }
                    return
                }
                if (DesktopStageAudioExtrasDrawer.handleAudioExtrasClick(
                        x = x,
                        cy = cy,
                        isLeft = isLeft,
                        isRight = isRight,
                        isAction = isAction,
                        stageSettings = stageSettings,
                        midiPlayer = midiPlayer,
                        updateSettings = { transform -> updateStageSettings(transform = transform) },
                        onStartSliderDrag = { sliderId, dragX ->
                            activeSettingsSlider = sliderId
                            handleSettingsSliderDrag(dragX)
                        },
                        onRenderNeeded = { renderStageFrame() }
                    )
                ) {
                    return
                }
            }
            2 -> { // PARTY & SYSTEM
                // Card 1: DUET BATTLE & SCORING (98..398)
                // Row 0: Duet Battle Mode (Y ~ 132..170)
                if (cy in 132..170 && (isLeft || isRight || isAction)) {
                    val enabled = !stageSettings.isDuetBattleEnabled
                    midiPlayer.setDuetBattleEnabled(enabled)
                    updateStageSettings { it.copy(isDuetBattleEnabled = enabled) }
                    return
                }
                // Row 1: P1 Player Name (Y ~ 176..214)
                if (cy in 176..214 && isAction) {
                    val entered = promptTextSetting(
                        title = "Duet Player 1",
                        message = "Enter Player 1 (Cyan) name:",
                        initialValue = stageSettings.duetPlayer1Name,
                        isPassword = false
                    )
                    if (entered != null) {
                        val cleanP1 = entered.trim().ifBlank { "Player 1" }
                        midiPlayer.setDuetPlayerNames(cleanP1, stageSettings.duetPlayer2Name)
                        updateStageSettings { it.copy(duetPlayer1Name = cleanP1) }
                    }
                    return
                }
                // Row 2: P2 Player Name (Y ~ 220..258)
                if (cy in 220..258 && isAction) {
                    val entered = promptTextSetting(
                        title = "Duet Player 2",
                        message = "Enter Player 2 (Red) name:",
                        initialValue = stageSettings.duetPlayer2Name,
                        isPassword = false
                    )
                    if (entered != null) {
                        val cleanP2 = entered.trim().ifBlank { "Player 2" }
                        midiPlayer.setDuetPlayerNames(stageSettings.duetPlayer1Name, cleanP2)
                        updateStageSettings { it.copy(duetPlayer2Name = cleanP2) }
                    }
                    return
                }
                // Row 3: Reset Duet Battle Scores (Y ~ 264..302)
                if (cy in 264..302 && isAction) {
                    midiPlayer.resetDuetBattleScores()
                    renderStageFrame()
                    return
                }
                // Row 4: Scoring Difficulty (Y ~ 308..346)
                if (cy in 308..346 && (isLeft || isRight)) {
                    val diffs = listOf("EASY", "NORMAL", "HARD")
                    val curIdx = diffs.indexOf(stageSettings.scoringDifficulty).coerceAtLeast(0)
                    val newIdx = if (isLeft) (curIdx - 1 + diffs.size) % diffs.size else (curIdx + 1) % diffs.size
                    val nextDiff = diffs[newIdx]
                    midiPlayer.setScoringDifficulty(nextDiff)
                    updateStageSettings { it.copy(scoringDifficulty = nextDiff) }
                    return
                }
                // Row 5: Live Pitch Ribbon (Y ~ 352..390)
                if (cy in 352..390 && (isLeft || isRight || isAction)) {
                    updateStageSettings { it.copy(isPitchGuideEnabled = !it.isPitchGuideEnabled) }
                    return
                }

                // Card 2: PARTY SYSTEM & WEB ADMIN (408..664)
                // Row 6: Commercial Billing (Y ~ 442..480)
                if (cy in 442..480 && (isLeft || isRight || isAction)) {
                    val newCoin = !stageSettings.isCoinMode
                    midiPlayer.setCoinMode(newCoin)
                    updateStageSettings { it.copy(isCoinMode = newCoin) }
                    return
                }
                // Row 7: Insert Coin Credit (Y ~ 486..524)
                if (cy in 486..524 && isAction) {
                    midiPlayer.insertCoin(1)
                    renderStageFrame()
                    return
                }
                // Row 8: Remote Host Admin Password (Y ~ 530..568)
                if (cy in 530..568 && isAction) {
                    val entered = promptTextSetting(
                        title = "Remote Host Admin Password",
                        message = "Enter Host Admin password for Web Remote:",
                        initialValue = stageSettings.remoteAdminPassword,
                        isPassword = true
                    )
                    if (entered != null) {
                        val cleanPass = entered.trim().ifBlank { "BosSingAdmin" }
                        updateStageSettings { it.copy(remoteAdminPassword = cleanPass) }
                        midiPlayer.showHudMessage("HOST ADMIN PASSWORD UPDATED")
                    }
                    return
                }
                // Row 9: Wireless Phone Remote (Y ~ 574..612)
                if (cy in 574..612 && isAction) {
                    server?.refreshNetworkIp()
                    isQrModalOpen = true
                    renderStageFrame()
                    return
                }
                // Row 10: Hall of Fame Records (Y ~ 618..656)
                if (cy in 618..656 && isAction) {
                    isHallOfFameModalOpen = true
                    refreshHallOfFameRecordsAsync()
                    renderStageFrame()
                    return
                }
                // Row 11: Song Roulette / Mystery Wheel (Y ~ 662..700)
                if (cy in 662..700 && isAction) {
                    rouletteController.open()
                    isDrawerOpen = false
                    renderStageFrame()
                    return
                }
                // Row 12: Reserve P1 vs P2 Battle Track (Y ~ 706..744)
                if (cy in 706..744 && isAction) {
                    promptQueueBattleTrack()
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

        val res = chooser.showOpenDialog(swingDialogOwner)
        if (res == JFileChooser.APPROVE_OPTION) {
            val selected = chooser.selectedFile
            if (selected != null && selected.exists()) {
                renderStageFrame()
                midiPlayer.loadSoundFontAsync(selected) { ok ->
                    val applyUiUpdate = {
                        if (ok) {
                            val existingImports = stageSettings.importedSoundFontPaths.toMutableList()
                            if (existingImports.none { it.equals(selected.absolutePath, ignoreCase = true) }) {
                                existingImports.add(selected.absolutePath)
                            }
                            stageSettings = stageSettings.copy(
                                customSoundFontPath = selected.absolutePath,
                                selectedSoundFontPath = selected.absolutePath,
                                importedSoundFontPaths = existingImports
                            )
                            DesktopStageSettingsManager.saveSettings(stageSettings)
                            renderStageFrame()
                            JOptionPane.showMessageDialog(
                                swingDialogOwner,
                                "SoundFont Loaded Successfully!\nBank: ${selected.name}\nInstruments: ${midiPlayer.activeSoundFontInstrumentCount}\nLocation: ${selected.absolutePath}",
                                "SoundFont Active - BosSingKaraokePC",
                                JOptionPane.INFORMATION_MESSAGE
                            )
                        } else {
                            renderStageFrame()
                            JOptionPane.showMessageDialog(
                                swingDialogOwner,
                                "Could not load SoundFont bank: ${selected.name}",
                                "SoundFont Error",
                                JOptionPane.ERROR_MESSAGE
                            )
                        }
                    }
                    javax.swing.SwingUtilities.invokeLater { applyUiUpdate() }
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
                JOptionPane.showMessageDialog(swingDialogOwner, "SoundFonts Directory: ${sfFolder.absolutePath}", "SoundFonts Location", JOptionPane.INFORMATION_MESSAGE)
            }
        } catch (e: Exception) {
            JOptionPane.showMessageDialog(swingDialogOwner, "SoundFonts Directory: ${sfFolder.absolutePath}", "SoundFonts Location", JOptionPane.INFORMATION_MESSAGE)
        }
    }

    var currentScreenIndex = if (DesktopDisplayManager.hasMultipleScreens) 1 else 0
        private set

    fun autoRouteDualDisplay() {
        if (DesktopDisplayManager.hasMultipleScreens) {
            currentScreenIndex = 1
            isFullScreen = true
            routeToCurrentDisplay()
            val desc = DesktopDisplayManager.getScreenDescription(1)
            println("📺 Dual-Display Auto-Routed: Stage Screen sent to $desc")
        } else {
            currentScreenIndex = 0
            routeToCurrentDisplay()
        }
        renderStageFrame()
    }

    fun toggleScreenRoute() {
        val count = DesktopDisplayManager.screenCount
        if (count > 1) {
            currentScreenIndex = if (currentScreenIndex == 0) 1 else 0
            isFullScreen = (currentScreenIndex == 1)
            routeToCurrentDisplay()
        } else {
            toggleFullScreen()
        }
        renderStageFrame()
    }

    fun toggleFullScreen() {
        isFullScreen = !isFullScreen
        routeToCurrentDisplay()
        renderStageFrame()
    }

    private fun routeToCurrentDisplay() {
        if (fxToolkitReady) {
            val targetScreen = currentScreenIndex
            val fs = isFullScreen
            Platform.runLater {
                fxStage?.let { st ->
                    applyFxDisplayRouteOnFxThread(st, targetScreen, fs)
                }
            }
        } else {
            DesktopDisplayManager.routeWindowToScreen(this, currentScreenIndex, fullScreen = isFullScreen)
        }
    }

    fun refreshBgvVideos(autoLoad: Boolean = false): List<File> {
        val found = repository.findBgvVideos().filter { it.exists() }
        bgvVideos = found
        if (found.isNotEmpty()) {
            val savedName = stageSettings.selectedBgvName.trim()
            val matchedIdx = if (savedName.isNotBlank()) {
                found.indexOfFirst { it.name.equals(savedName, ignoreCase = true) }
            } else -1
            activeBgvIndex = if (matchedIdx >= 0) matchedIdx else activeBgvIndex.coerceIn(0, found.lastIndex)
            repository.activeBgvIndex = activeBgvIndex
            if (autoLoad && fxToolkitReady) {
                val playable = found[activeBgvIndex]
                if (playable.length() > 1000) {
                    Platform.runLater { loadVideoAtIndex(activeBgvIndex) }
                }
            }
        } else {
            activeBgvIndex = 0
        }
        renderStageFrame()
        return found
    }

    fun selectBgvVideo(index: Int): String {
        if (bgvVideos.isEmpty()) {
            refreshBgvVideos(autoLoad = false)
        }
        if (bgvVideos.isEmpty()) return "None"
        val safeIdx = index.coerceIn(0, bgvVideos.lastIndex)
        val file = bgvVideos[safeIdx]
        activeBgvIndex = safeIdx
        repository.activeBgvIndex = safeIdx
        updateStageSettings { it.copy(selectedBgvName = file.name) }
        if (fxToolkitReady && file.length() > 1000) {
            Platform.runLater {
                loadVideoAtIndex(safeIdx)
            }
        }
        val cleanName = file.nameWithoutExtension.replace(".BGV", "")
        midiPlayer.showHudMessage("BGV SELECTED: $cleanName")
        return cleanName
    }

    fun initBgvPlayer() {
        refreshBgvVideos(autoLoad = fxToolkitReady)
    }

    private fun syncBgvPlayerPlayState(enabled: Boolean) {
        Platform.runLater {
            val player = currentBgvPlayer
            if (!enabled) {
                try {
                    player?.pause()
                } catch (_: Throwable) {}
                fxMediaView?.isVisible = false
            } else {
                lastBgvTimeProgressMs = System.currentTimeMillis()
                if (player != null) {
                    try {
                        player.play()
                        fxMediaView?.isVisible = hasActiveVideo
                    } catch (_: Throwable) {}
                } else if (bgvVideos.isNotEmpty()) {
                    loadVideoAtIndex(activeBgvIndex)
                }
            }
        }
    }

    private fun shouldLoopSingleBgv(): Boolean {
        return bgvVideos.size <= 1 || stageSettings.selectedBgvName.isNotBlank()
    }

    private fun disposeBgvPlayerAsync(player: MediaPlayer?) {
        if (player == null) return
        runCatching {
            player.onReady = null
            player.onEndOfMedia = null
            player.onHalted = null
            player.onError = null
            player.onStalled = null
            player.pause()
        }
        if (!bgvDisposeExecutor.isShutdown) {
            runCatching {
                bgvDisposeExecutor.execute {
                    runCatching { player.stop() }
                    runCatching { player.dispose() }
                }
            }.onFailure {
                runCatching { player.stop() }
                runCatching { player.dispose() }
            }
        } else {
            runCatching { player.stop() }
            runCatching { player.dispose() }
        }
    }

    private fun schedulePrewarmNextBgvOnFxThread(delayMs: Double = 4000.0) {
        prewarmTimer?.stop()
        if (isWindowDisposed.get() || !stageSettings.isBgvEnabled || shouldLoopSingleBgv() || bgvVideos.size <= 1) {
            return
        }
        prewarmTimer = PauseTransition(Duration.millis(delayMs)).apply {
            setOnFinished { prewarmNextBgvOnFxThread() }
            play()
        }
    }

    private fun prewarmNextBgvOnFxThread() {
        if (isWindowDisposed.get() || !stageSettings.isBgvEnabled || shouldLoopSingleBgv() || bgvVideos.size <= 1) {
            return
        }
        val nextIdx = (activeBgvIndex + 1) % bgvVideos.size
        val nextFile = bgvVideos[nextIdx]
        if (!nextFile.exists() || nextFile.length() <= 1000) return
        if (nextFile.absolutePath == currentBgvFilePath) return

        val existing = prewarmedBgvPlayer
        if (existing != null && prewarmedBgvFilePath == nextFile.absolutePath) {
            val st = existing.status
            if (st != MediaPlayer.Status.HALTED && st != MediaPlayer.Status.STOPPED && st != MediaPlayer.Status.DISPOSED) {
                return
            }
        }

        disposeBgvPlayerAsync(existing)
        prewarmedBgvPlayer = null
        prewarmedBgvFilePath = null
        prewarmedBgvReady = false

        try {
            val preMedia = Media(nextFile.toURI().toString())
            val prePlayer = MediaPlayer(preMedia).apply {
                cycleCount = 1
                isMute = true
                isAutoPlay = false
            }
            prewarmedBgvPlayer = prePlayer
            prewarmedBgvFilePath = nextFile.absolutePath
            prewarmedBgvReady = false

            prePlayer.setOnReady {
                if (isWindowDisposed.get() || prewarmedBgvPlayer !== prePlayer) {
                    if (prewarmedBgvPlayer !== prePlayer && currentBgvPlayer !== prePlayer && pendingBgvPlayer !== prePlayer) {
                        disposeBgvPlayerAsync(prePlayer)
                    }
                    return@setOnReady
                }
                prewarmedBgvReady = true
            }
            prePlayer.setOnError {
                if (prewarmedBgvPlayer === prePlayer) {
                    prewarmedBgvPlayer = null
                    prewarmedBgvFilePath = null
                    prewarmedBgvReady = false
                    disposeBgvPlayerAsync(prePlayer)
                }
            }
        } catch (_: Exception) {
            prewarmedBgvPlayer = null
            prewarmedBgvFilePath = null
            prewarmedBgvReady = false
        }
    }

    private fun attachActiveBgvCallbacks(
        player: MediaPlayer,
        file: File,
        singleVideoLoop: Boolean,
        expectedGen: Long
    ) {
        player.cycleCount = if (singleVideoLoop) MediaPlayer.INDEFINITE else 1
        if (!singleVideoLoop) {
            // Continuous seamless playback: rotate through BGV collection dynamically
            player.setOnEndOfMedia {
                Platform.runLater {
                    try {
                        if (!isWindowDisposed.get() && stageSettings.isBgvEnabled && bgvLoadGeneration.get() == expectedGen) {
                            loadVideoAtIndex((activeBgvIndex + 1) % bgvVideos.size)
                        }
                    } catch (_: Exception) {}
                }
            }
        } else {
            player.onEndOfMedia = null
        }

        player.setOnHalted {
            Platform.runLater {
                println("⚠️ BGV Video halted on ${file.name}. Transitioning to next...")
                try {
                    if (!isWindowDisposed.get() && bgvLoadGeneration.get() == expectedGen) {
                        consecutiveBgvErrors++
                        if (consecutiveBgvErrors <= bgvVideos.size) {
                            loadVideoAtIndex((activeBgvIndex + 1) % bgvVideos.size)
                        }
                    }
                } catch (_: Exception) {}
            }
        }

        player.setOnError {
            println("Notice: BGV error on ${file.name}: ${player.error?.message}.")
            Platform.runLater {
                try {
                    if (!isWindowDisposed.get() && bgvLoadGeneration.get() == expectedGen) {
                        consecutiveBgvErrors++
                        if (consecutiveBgvErrors <= bgvVideos.size) {
                            loadVideoAtIndex((activeBgvIndex + 1) % bgvVideos.size)
                        }
                    }
                } catch (_: Exception) {}
            }
        }
    }

    private fun activateReadyBgvPlayer(player: MediaPlayer, file: File) {
        val oldPlayer = currentBgvPlayer
        currentBgvPlayer = player
        currentBgvFilePath = file.absolutePath
        hasActiveVideo = true
        consecutiveBgvErrors = 0
        val now = System.currentTimeMillis()
        lastBgvLoadTime = now
        lastBgvTimeProgressMs = now
        lastBgvObservedMillis = -1.0

        val bgvActive = stageSettings.isBgvEnabled
        if (bgvActive) {
            player.play()
            println("🎬 Stage Screen BGV Active: ${file.name} (${player.totalDuration.toSeconds().toInt()}s)")
        } else {
            player.pause()
        }
        fxMediaView?.mediaPlayer = player
        fxMediaView?.isVisible = bgvActive
        if (oldPlayer != null && oldPlayer !== player) {
            disposeBgvPlayerAsync(oldPlayer)
        }
        schedulePrewarmNextBgvOnFxThread(4000.0)
    }

    private fun loadVideoAtIndex(index: Int) {
        if (isWindowDisposed.get() || bgvVideos.isEmpty()) {
            hasActiveVideo = false
            return
        }
        activeBgvIndex = (index % bgvVideos.size).coerceAtLeast(0)
        val file = bgvVideos[activeBgvIndex]
        if (!file.exists() || file.length() <= 1000) {
            hasActiveVideo = false
            return
        }
        repository.activeBgvIndex = activeBgvIndex

        val singleVideoLoop = shouldLoopSingleBgv()
        val existingCurrent = currentBgvPlayer
        if (singleVideoLoop &&
            existingCurrent != null &&
            currentBgvFilePath == file.absolutePath &&
            existingCurrent.status != MediaPlayer.Status.HALTED &&
            existingCurrent.status != MediaPlayer.Status.STOPPED &&
            existingCurrent.status != MediaPlayer.Status.DISPOSED
        ) {
            existingCurrent.cycleCount = MediaPlayer.INDEFINITE
            existingCurrent.onEndOfMedia = null
            if (stageSettings.isBgvEnabled) {
                existingCurrent.play()
                fxMediaView?.mediaPlayer = existingCurrent
                fxMediaView?.isVisible = true
            }
            return
        }

        val loadGen = bgvLoadGeneration.incrementAndGet()
        lastBgvLoadTime = System.currentTimeMillis()
        lastBgvTimeProgressMs = lastBgvLoadTime
        lastBgvObservedMillis = -1.0

        try {
            // 1. Check if pre-warmed player already matches the requested video
            val prePlayer = prewarmedBgvPlayer
            if (prePlayer != null && prewarmedBgvFilePath == file.absolutePath) {
                val isPreReady = prewarmedBgvReady ||
                    prePlayer.status == MediaPlayer.Status.READY ||
                    prePlayer.status == MediaPlayer.Status.PAUSED
                prewarmedBgvPlayer = null
                prewarmedBgvFilePath = null
                prewarmedBgvReady = false
                disposeBgvPlayerAsync(pendingBgvPlayer)
                pendingBgvPlayer = null

                attachActiveBgvCallbacks(prePlayer, file, singleVideoLoop, loadGen)
                if (isPreReady) {
                    activateReadyBgvPlayer(prePlayer, file)
                    return
                }
                pendingBgvPlayer = prePlayer
                prePlayer.setOnReady {
                    if (isWindowDisposed.get() || bgvLoadGeneration.get() != loadGen) {
                        if (pendingBgvPlayer === prePlayer) pendingBgvPlayer = null
                        disposeBgvPlayerAsync(prePlayer)
                        return@setOnReady
                    }
                    pendingBgvPlayer = null
                    activateReadyBgvPlayer(prePlayer, file)
                }
                return
            }

            // 2. Cold preparation while keeping the previous video frame visible until READY
            disposeBgvPlayerAsync(pendingBgvPlayer)
            pendingBgvPlayer = null

            val media = Media(file.toURI().toString())
            val player = MediaPlayer(media).apply {
                isMute = true
                isAutoPlay = false
            }
            attachActiveBgvCallbacks(player, file, singleVideoLoop, loadGen)
            pendingBgvPlayer = player

            player.setOnReady {
                if (isWindowDisposed.get() || bgvLoadGeneration.get() != loadGen) {
                    if (pendingBgvPlayer === player) pendingBgvPlayer = null
                    disposeBgvPlayerAsync(player)
                    return@setOnReady
                }
                pendingBgvPlayer = null
                activateReadyBgvPlayer(player, file)
            }
        } catch (e: Exception) {
            println("Notice: Could not play BGV video ${file.name}: ${e.message}")
            hasActiveVideo = currentBgvPlayer != null
        }
    }

    private fun checkBgvWatchdogOnFxThread() {
        if (isWindowDisposed.get() || !hasActiveVideo || !stageSettings.isBgvEnabled) return
        val now = System.currentTimeMillis()
        if (pendingBgvPlayer != null && (now - lastBgvLoadTime) < 5000L) {
            return
        }
        val p = currentBgvPlayer ?: return
        val status = p.status
        val isSingleVideoLoop = shouldLoopSingleBgv()
        if ((status == MediaPlayer.Status.UNKNOWN || status == MediaPlayer.Status.READY) &&
            (now - lastBgvLoadTime) < 5000L
        ) {
            return
        }
        val curMs = try { p.currentTime.toMillis() } catch (_: Exception) { 0.0 }
        val totMs = try { p.totalDuration.toMillis() } catch (_: Exception) { 0.0 }

        if (curMs != lastBgvObservedMillis) {
            lastBgvObservedMillis = curMs
            lastBgvTimeProgressMs = now
        }
        val isAtEndStalled = !isSingleVideoLoop && totMs > 500.0 && curMs >= (totMs - 80.0) && (now - lastBgvTimeProgressMs > 1200L)
        val isStoppedOrHalted = status == MediaPlayer.Status.STOPPED ||
            status == MediaPlayer.Status.HALTED ||
            (!isSingleVideoLoop && status == MediaPlayer.Status.PAUSED)

        val frozenThresholdMs = 5000L
        val isFrozen = (now - lastBgvTimeProgressMs > frozenThresholdMs)

        if ((isStoppedOrHalted || isAtEndStalled || isFrozen) && (now - lastBgvLoadTime > 4000L)) {
            lastBgvLoadTime = now
            lastBgvTimeProgressMs = now
            loadVideoAtIndex((activeBgvIndex + 1) % bgvVideos.size)
        }
    }

    fun nextBgvVideo(): String {
        if (bgvVideos.isEmpty()) return "None"
        val nextIdx = (activeBgvIndex + 1) % bgvVideos.size
        activeBgvIndex = nextIdx
        repository.activeBgvIndex = nextIdx
        if (fxToolkitReady) {
            Platform.runLater {
                loadVideoAtIndex(nextIdx)
            }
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
                if (bgvVideos.size > 1 && stageSettings.selectedBgvName.isBlank()) {
                    nextBgvVideo()
                }
            }

            // Continuous BGV Watchdog on JavaFX Application Thread at 1 Hz (avoids 30 Hz Swing-EDT MediaPlayer lock contention)
            val now = System.currentTimeMillis()
            if (fxToolkitReady && hasActiveVideo && stageSettings.isBgvEnabled && (now - lastBgvWatchdogCheckMs >= 1000L)) {
                lastBgvWatchdogCheckMs = now
                Platform.runLater { checkBgvWatchdogOnFxThread() }
            }

            val prevHudAlpha = hudAlpha
            val prevDrawerAnim = drawerAnimProgress

            // 10-Foot Stage Mode Inactivity Auto-Fade (4 seconds)
            if (stageSettings.is10FootStageModeEnabled && state.isPlaying && dialBuffer.isEmpty() && !isDrawerOpen) {
                if (now - lastUserInteractionTime > 4000L) {
                    hudAlpha = (hudAlpha - 0.08f).coerceAtLeast(0f)
                } else {
                    hudAlpha = (hudAlpha + 0.15f).coerceAtMost(1f)
                }
            } else {
                hudAlpha = 1.0f
            }

            // Smooth drawer slide animation & Roulette Wheel spin tick
            val targetAnim = if (isDrawerOpen) 1.0f else 0.0f
            if (drawerAnimProgress < targetAnim) {
                drawerAnimProgress = (drawerAnimProgress + 0.22f).coerceAtMost(1.0f)
            } else if (drawerAnimProgress > targetAnim) {
                drawerAnimProgress = (drawerAnimProgress - 0.22f).coerceAtLeast(0.0f)
            }
            rouletteController.tickAnimation()

            val scoreState = midiPlayer.pitchScorer.scoreState.value
            val isRecording = midiPlayer.performanceRecorder.isRecording.get()
            val hudVisible = hudAlpha > 0.02f
            val micBucket = if (hudVisible) (now / 125L) else -1L
            if (!hudVisible) {
                cachedMicBars = -1
                lastMicSampleBucket = -1L
            } else if (micBucket != lastMicSampleBucket) {
                lastMicSampleBucket = micBucket
                cachedMicBars = if (scoreState.isMicEnabled && scoreState.micLevel > 0.05f) {
                    (scoreState.micLevel.coerceIn(0f, 1f) * 4f).toInt()
                } else {
                    -1
                }
            }
            val micBars = cachedMicBars
            val needsAnimRepaint =
                (drawerAnimProgress in 0.005f..0.995f || prevDrawerAnim != drawerAnimProgress) ||
                (hudAlpha in 0.005f..0.995f || prevHudAlpha != hudAlpha) ||
                (rouletteController.isOpen && rouletteController.isSpinning) ||
                (!fxToolkitReady && state.isPlaying && !state.isScoreVisible) ||
                (stageSettings.isPitchGuideEnabled && state.isPlaying && !state.isScoreVisible) ||
                activePitchParticles.isNotEmpty()

            val blinkBucket = if (state.isCoinMode && state.coinCredits <= 0 && hudVisible) (now / 500L) else 0L
            val recBucket = if (isRecording && hudVisible) (now / 1000L) else 0L
            val syncStateKey = buildString {
                append(state.isPlaying).append('|')
                append(state.isScoreVisible).append('|')
                append(state.scoreResult?.score ?: -1).append('|')
                append(midiPlayer.crowdRatingManager.voteCount).append('|')
                append(state.isSoundFontLoading).append('|')
                append(state.currentSong?.songNumber ?: -1).append('|')
                append(state.currentKey).append('|')
                append(state.currentTempo).append('|')
                append(state.volume).append('|')
                append(state.isMuted).append('|')
                append(state.isMelodyMuted).append('|')
                append(state.isCoinMode).append('|')
                append(state.coinCredits).append('|')
                append(state.currentSinger ?: "").append('|')
                append(state.activePartyDare?.title ?: "").append('|')
                append(midiPlayer.hudMessage.value ?: "").append('|')
                append(dialBuffer).append('|')
                append(hudVisible).append('|').append(micBars).append('|')
                append(isDrawerOpen).append('|').append(drawerTab).append('|')
                append(searchScrollOffset).append('|').append(queueScrollOffset).append('|').append(settingsScrollOffset).append('|')
                append(isQrModalOpen).append('|').append(isHallOfFameModalOpen).append('|')
                append(isLyricsPreviewModalOpen).append('|').append(rouletteController.isOpen).append('|')
                append(server?.reservationQueue?.size ?: 0).append('|')
                append(server?.serverUrl ?: "").append('|')
                append(hasActiveVideo).append('|').append(stageSettings.isBgvEnabled).append('|')
                append(stageSettings.bgvDimmerLevel).append('|').append(stageSettings.scoringDifficulty).append('|')
                append(stageSettings.is10FootStageModeEnabled).append('|').append(stageSettings.isPitchGuideEnabled).append('|')
                append(stageSettings.lyricFontScale).append('|').append(stageSettings.lyricVerticalPos).append('|')
                append(stageSettings.lyricSyncOffsetMs).append('|').append(stageSettings.effectiveLyricScrimLevel).append('|')
                append(stageSettings.lyricOutlineGlowIntensity).append('|').append(stageSettings.lyricStylePreset).append('|')
                append(stageSettings.lyricHighlightColorHex).append('|').append(stageSettings.isCountdownEnabled).append('|')
                append(scoreState.isMicEnabled).append('|').append(scoreState.runningScore).append('|')
                append(isRecording).append('|').append(blinkBucket).append('|').append(recBucket)
            }

            if (needsAnimRepaint || syncStateKey != lastSyncStateKey || lastSyncRenderMs == 0L) {
                lastSyncStateKey = syncStateKey
                lastSyncRenderMs = now
                renderStageFrame()
            } else if (fxToolkitReady && isFxStageVisible && !(hasActiveVideo && stageSettings.isBgvEnabled) && (now - lastFxBackdropDrawMs >= 350L)) {
                lastFxBackdropDrawMs = now
                Platform.runLater {
                    fxBgCanvas?.let { canvas ->
                        if (canvas.isVisible) {
                            drawFxStageBackdrop(canvas)
                        }
                    }
                }
            }
        }
        syncTimer?.start()
    }

    private fun computeOverlayDirtyBottom(
        w: Int,
        h: Int,
        state: DesktopMidiPlayer.State,
        hudMessage: String?
    ): Int {
        if (!fxToolkitReady ||
            (!state.isPlaying && state.activeLine == null) ||
            state.isScoreVisible ||
            (stageSettings.isPitchGuideEnabled && state.isPlaying) ||
            activePitchParticles.isNotEmpty() ||
            (state.isPlaying && dialBuffer.isNotEmpty()) ||
            drawerAnimProgress > 0.01f ||
            isQrModalOpen ||
            isHallOfFameModalOpen ||
            rouletteController.isOpen ||
            isLyricsPreviewModalOpen
        ) {
            return h
        }
        if (!hudMessage.isNullOrBlank()) {
            return 140.coerceAtMost(h)
        }
        if (hudAlpha > 0.02f) {
            return 72.coerceAtMost(h)
        }
        if (stageSettings.is10FootStageModeEnabled && state.isPlaying) {
            return 58.coerceAtMost(h)
        }
        return 0
    }

    fun renderStageFrame() {
        val sc = try { stageCanvas } catch (_: Throwable) { null } ?: return
        val w = stageViewportWidth
        val h = stageViewportHeight
        val stateSnap = midiPlayer.playbackState.value
        val hudMsgSnap = midiPlayer.hudMessage.value

        val currentBuf = uiBuffer
        val resized = (currentBuf == null || currentBuf.width != w || currentBuf.height != h)
        val buf = if (resized) {
            lastOverlayDirtyBottom = 0
            lastFxUploadedBottom = 0
            BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE).also { uiBuffer = it }
        } else {
            currentBuf!!
        }

        val neededOverlayH = if (fxToolkitReady) computeOverlayDirtyBottom(w, h, stateSnap, hudMsgSnap) else h
        val clearH = if (fxToolkitReady) maxOf(neededOverlayH, lastOverlayDirtyBottom).coerceIn(0, h) else h

        if (clearH > 0) {
            val g2 = buf.createGraphics()
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)

                if (fxToolkitReady || hasActiveVideo) {
                    // Clear only the previously occupied overlay region so JavaFX BGV/lyrics stay unobstructed
                    g2.composite = AlphaComposite.Clear
                    g2.fillRect(0, 0, w, clearH)
                    g2.composite = AlphaComposite.SrcOver
                } else {
                    sc.drawBackground(g2, w, h)
                }

                if (neededOverlayH > 0) {
                    sc.paintStage(g2, w, h)
                }
            } finally {
                g2.dispose()
            }
        }
        lastOverlayDirtyBottom = neededOverlayH

        if (fxToolkitReady) {
            if (!isFxFrameRendering) {
                isFxFrameRendering = true
                val uploadH = maxOf(neededOverlayH, lastFxUploadedBottom).coerceIn(0, h)
                lastFxUploadedBottom = neededOverlayH
                val rasterData = (buf.raster.dataBuffer as? DataBufferInt)?.data
                val pixelCopy: IntArray? = if (rasterData != null && uploadH > 0) {
                    val count = (w * uploadH).coerceAtMost(rasterData.size)
                    val scratch = fxUploadScratch?.takeIf { it.size >= count }
                        ?: IntArray(count).also { fxUploadScratch = it }
                    System.arraycopy(rasterData, 0, scratch, 0, count)
                    scratch
                } else {
                    null
                }
                val fallbackConverted: WritableImage? = if (pixelCopy == null && uploadH > 0) {
                    val reusableFxImg = fxImage?.takeIf { it.width.toInt() == w && it.height.toInt() == h }
                    SwingFXUtils.toFXImage(buf, reusableFxImg).also { fxImage = it }
                } else {
                    null
                }

                val settingsSnap = stageSettings
                val duetSnap = midiPlayer.scoreEngine.duetBattleState.value
                val videoActiveSnap = hasActiveVideo && settingsSnap.isBgvEnabled
                val nowMs = System.currentTimeMillis()
                Platform.runLater {
                    try {
                        if (pixelCopy != null && uploadH > 0) {
                            val targetImg = fxImage?.takeIf { it.width.toInt() == w && it.height.toInt() == h }
                                ?: WritableImage(w, h).also { fxImage = it }
                            targetImg.pixelWriter.setPixels(
                                0, 0, w, uploadH,
                                PixelFormat.getIntArgbPreInstance(),
                                pixelCopy, 0, w
                            )
                            fxOverlayImageView?.let { iv ->
                                if (iv.image !== targetImg) iv.image = targetImg
                                if (neededOverlayH > 0) {
                                    val vp = iv.viewport
                                    val wD = w.toDouble()
                                    val hD = neededOverlayH.toDouble()
                                    if (vp == null || vp.width != wD || vp.height != hD) {
                                        iv.viewport = Rectangle2D(0.0, 0.0, wD, hD)
                                    }
                                    if (iv.fitWidth != wD) iv.fitWidth = wD
                                    if (iv.fitHeight != hD) iv.fitHeight = hD
                                    if (!iv.isVisible) iv.isVisible = true
                                } else if (iv.isVisible) {
                                    iv.isVisible = false
                                }
                            }
                        } else if (fallbackConverted != null) {
                            fxOverlayImageView?.let { iv ->
                                if (iv.image !== fallbackConverted) iv.image = fallbackConverted
                                if (neededOverlayH > 0) {
                                    val wD = w.toDouble()
                                    val hD = neededOverlayH.toDouble()
                                    iv.viewport = Rectangle2D(0.0, 0.0, wD, hD)
                                    iv.fitWidth = wD
                                    iv.fitHeight = hD
                                    if (!iv.isVisible) iv.isVisible = true
                                } else if (iv.isVisible) {
                                    iv.isVisible = false
                                }
                            }
                        } else {
                            fxOverlayImageView?.let { iv ->
                                if (iv.isVisible) iv.isVisible = false
                            }
                        }

                        fxMediaView?.let { mv ->
                            if (mv.isVisible != videoActiveSnap) mv.isVisible = videoActiveSnap
                        }
                        fxBgCanvas?.let { canvas ->
                            val becameVisible = !canvas.isVisible
                            if (canvas.isVisible != !videoActiveSnap) {
                                canvas.isVisible = !videoActiveSnap
                            }
                            if (!videoActiveSnap && (becameVisible ||
                                    canvas.width != lastFxBackdropW ||
                                    canvas.height != lastFxBackdropH ||
                                    (nowMs - lastFxBackdropDrawMs >= 250L))
                            ) {
                                lastFxBackdropDrawMs = nowMs
                                drawFxStageBackdrop(canvas)
                            }
                        }
                        fxDimmerRect?.let { rect ->
                            if (videoActiveSnap) {
                                val dimmer = settingsSnap.bgvDimmerLevel.coerceIn(0.0f, 0.85f).toDouble()
                                if (kotlin.math.abs(dimmer - lastFxDimmerAlpha) > 0.002) {
                                    lastFxDimmerAlpha = dimmer
                                    rect.fill = FxColor.rgb(0, 0, 0, dimmer)
                                }
                                val showDimmer = dimmer > 0.005
                                if (rect.isVisible != showDimmer) rect.isVisible = showDimmer
                            } else {
                                if (rect.isVisible) rect.isVisible = false
                            }
                        }
                        if (fxLyricAnimationTimer == null) {
                            val livePosMs = if (stateSnap.isPlaying) {
                                DesktopAudioEngine.getPlaybackPositionMs(stateSnap.currentPositionMs)
                            } else {
                                stateSnap.currentPositionMs
                            }
                            fxStageOverlayController?.update(w, h, stateSnap, settingsSnap, duetSnap, livePosMs)
                        }
                    } finally {
                        isFxFrameRendering = false
                    }
                }
            }
        } else {
            sc.repaint()
        }
    }

    private fun drawFxStageBackdrop(canvas: FxCanvas) {
        val cw = canvas.width
        val ch = canvas.height
        if (cw <= 1.0 || ch <= 1.0) return
        lastFxBackdropW = cw
        lastFxBackdropH = ch
        val gc = canvas.graphicsContext2D
        fxBgHue = (fxBgHue + 0.002f) % 1.0f
        val awtC1 = Color.getHSBColor(fxBgHue, 0.85f, 0.12f)
        val awtC2 = Color.getHSBColor((fxBgHue + 0.2f) % 1.0f, 0.9f, 0.05f)
        val c1 = FxColor.rgb(awtC1.red, awtC1.green, awtC1.blue)
        val c2 = FxColor.rgb(awtC2.red, awtC2.green, awtC2.blue)
        gc.fill = LinearGradient(
            0.0, 0.0, 1.0, 1.0, true, CycleMethod.NO_CYCLE,
            Stop(0.0, c1), Stop(1.0, c2)
        )
        gc.fillRect(0.0, 0.0, cw, ch)
        gc.fill = FxColor.rgb(255, 255, 255, 0.047)
        for (i in 0 until 5) {
            val x = (cw / 6.0) * (i + 1)
            gc.fillPolygon(
                doubleArrayOf(x - 40.0, x + 40.0, x + 160.0, x - 160.0),
                doubleArrayOf(0.0, 0.0, ch, ch),
                4
            )
        }
    }

    private data class BakedLyricPair(
        val unsungImage: WritableImage,
        val activeImage: WritableImage,
        val logicalWidth: Double,
        val logicalHeight: Double,
        val padX: Double,
        val textSpanW: Double,
        val cumulativeWidths: DoubleArray,
        val dpiScale: Double
    )

    private data class LyricSlotNodes(
        val container: Pane,
        val unsungView: ImageView,
        val activeSweepView: ImageView,
        var lastLineKey: String = "",
        var lastContainerKey: String = "",
        var lastStaticRenderKey: String = "",
        var lastFillState: Int = -1,
        var lastAppliedClipW: Double = -1.0
    )

    internal fun computeCharProgress(
        line: DesktopLyricLine,
        text: String,
        effectivePositionMs: Long
    ): Float {
        val charCount = text.length
        if (charCount == 0) return 0f
        val lineStartMs = if (line.syllables.isNotEmpty()) {
            minOf(line.timestampMs, line.syllables.first().startMs)
        } else {
            line.timestampMs
        }
        if (effectivePositionMs <= lineStartMs) return 0f
        val effectiveLineEndMs = line.endTimestampMs
        if (effectivePositionMs >= effectiveLineEndMs) return charCount.toFloat()

        if (line.syllables.isNotEmpty()) {
            var progress = 0f
            var prevEndChar = 0
            var prevEndMs = lineStartMs
            var matched = false

            for (i in line.syllables.indices) {
                val syl = line.syllables[i]
                val sylEndMs = line.resolveSyllableEndMs(i)
                val sylDurMs = (sylEndMs - syl.startMs).coerceAtLeast(1L)

                val directIdx = text.indexOf(syl.text, prevEndChar, ignoreCase = true)
                val trimmedSyl = syl.text.trim()
                val trimmedIdx = if (directIdx < 0 && trimmedSyl.isNotEmpty()) {
                    text.indexOf(trimmedSyl, prevEndChar, ignoreCase = true)
                } else {
                    -1
                }
                val sStartChar = when {
                    directIdx >= 0 -> directIdx
                    trimmedIdx >= 0 -> trimmedIdx
                    else -> prevEndChar
                }
                val matchLen = when {
                    directIdx >= 0 -> syl.text.length
                    trimmedIdx >= 0 -> trimmedSyl.length
                    else -> syl.text.length
                }
                val sEndChar = (sStartChar + matchLen).coerceAtMost(charCount)

                if (sStartChar > prevEndChar && effectivePositionMs < syl.startMs) {
                    if (effectivePositionMs >= prevEndMs) {
                        val gapDuration = (syl.startMs - prevEndMs).coerceAtLeast(1L)
                        val gapFraction = ((effectivePositionMs - prevEndMs).toFloat() / gapDuration).coerceIn(0f, 1f)
                        progress = prevEndChar + gapFraction * (sStartChar - prevEndChar)
                        matched = true
                        break
                    }
                }

                if (effectivePositionMs < syl.startMs) {
                    progress = prevEndChar.toFloat()
                    matched = true
                    break
                } else if (effectivePositionMs >= sylEndMs) {
                    progress = sEndChar.toFloat()
                    prevEndChar = sEndChar
                    prevEndMs = sylEndMs
                } else {
                    val fraction = ((effectivePositionMs - syl.startMs).toFloat() / sylDurMs).coerceIn(0f, 1f)
                    progress = sStartChar + fraction * (sEndChar - sStartChar)
                    matched = true
                    break
                }
            }
            if (!matched && effectivePositionMs >= lineStartMs) {
                progress = charCount.toFloat()
            }
            return progress.coerceIn(0f, charCount.toFloat())
        }

        val totalLineDur = (effectiveLineEndMs - line.timestampMs).coerceAtLeast(1L)
        val fraction = ((effectivePositionMs - line.timestampMs).toFloat() / totalLineDur).coerceIn(0f, 1f)
        return (fraction * charCount).coerceIn(0f, charCount.toFloat())
    }

    private inner class FxStageOverlayController {

        private inner class ReactionNodeEntry(
            val node: VBox,
            val reaction: DesktopLiveReaction,
            val startMs: Long
        )

        val root = StackPane()
        private val duetBox = VBox(5.0)
        private val p1Pill = HBox(6.0)
        private val p1Label = FxLabel("Player 1")
        private val p2Pill = HBox(6.0)
        private val p2Label = FxLabel("Player 2")
        private val p1ProgressProp = SimpleDoubleProperty(0.02)
        private val p2ProgressProp = SimpleDoubleProperty(0.02)
        private val p1VotesLabel = FxLabel("P1 VOTES: 0")
        private val p2VotesLabel = FxLabel("P2 VOTES: 0")
        private val battlePitchOrb = FxCircle(6.5)
        private val battleOrbNoteLabel = FxLabel("MIC READY")

        // Active Party Dare Badge (1v1 Dare / All-In Chaos)
        private val dareBadgeBox = HBox(8.0)
        private val dareBadgeLabel = FxLabel("")

        // Stage Intro Banner (Next On Stage / Now Singing)
        private val introBannerBox = VBox(5.0)
        private val introTagLabel = FxLabel("GIVE IT UP FOR THE SINGER!")
        private val introSingerLabel = FxLabel("NOW SINGING")
        private val introSongLabel = FxLabel("")
        private var lastIntroSongKey: String = ""
        private var wasIntroVisible: Boolean = false

        // Up Next Alert Banner (last ~25s / >=85% of song)
        private val upNextBannerBox = HBox(10.0)
        private val upNextDetailLabel = FxLabel("")
        private var wasUpNextVisible: Boolean = false

        // Live Crowd Reactions Overlay & Combo Pill
        private val reactionPane = Pane()
        private val activeReactionNodes = LinkedHashMap<String, ReactionNodeEntry>()
        private val comboBadgeBox = HBox(7.0)
        private val comboIconHolder = StackPane()
        private val comboTextLabel = FxLabel("3x HYPE!")
        private var lastComboCount: Int = 0

        // Live TV Greeting Marquee Banner
        private val greetingBannerBox = HBox(12.0)
        private val greetingBadgeBox = HBox(6.0)
        private val greetingBadgeIconHolder = StackPane()
        private val greetingBadgeLabel = FxLabel("GREETING")
        private val greetingClipPane = Pane()
        private val greetingClipRect = FxRectangle()
        private val greetingMarqueeText = FxText("")
        private var lastGreetingId: String = ""

        private val teleprompterContainer = VBox(10.0)
        private val countdownBar = HBox()
        private val countdownRow = HBox(10.0)
        private val countdownCircle = StackPane()
        private val countdownNumText = FxText("3")
        private val countdownHintLabel = FxLabel("GET READY")
        private var lastCountdownStep: Int = 0

        private val lyricsVBox = VBox(14.0)
        private val slot1 = createLyricSlotNodes()
        private val slot2 = createLyricSlotNodes()

        // Cached layout, CSS, and off-FX baked lyric image state (zero StrokeType.OUTSIDE/DropShadow on Prism thread)
        private val bakedCacheLock = Any()
        private val bakedLineCache = object : LinkedHashMap<String, BakedLyricPair>(24, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, BakedLyricPair>?): Boolean {
                return size > 20
            }
        }
        private val inFlightBakeKeys = HashSet<String>()
        private var cachedLayoutW: Int = -1
        private var cachedLayoutH: Int = -1
        private var cachedFontScale: Float = -1f
        private var cachedFontId: String = ""
        private var cachedCustomFontPath: String = ""
        private var cachedHasScrim: Boolean? = null
        private var cachedIsCountingDown: Boolean? = null
        private var cachedSlot1Scale: Double = -1.0
        private var cachedSlot2Scale: Double = -1.0
        private var cachedSlot1Text: String = ""
        private var cachedSlot2Text: String = ""
        private var cachedFontPx: Double = 40.0
        private var cachedSlot1FontPx: Double = 40.0
        private var cachedSlot2FontPx: Double = 34.0
        private var cachedCountdownLeftOffset: Double = 0.0
        private var cachedLyricsVBoxSpacing: Double = 14.0
        private var lastLyricsVBoxStyle: String = ""
        private var lastLyricsVBoxHasScrim: Boolean? = null
        private var lastTeleprompterMarginW: Int = -1
        private var lastTeleprompterMarginH: Int = -1
        private var lastTeleprompterVerticalPos: Float = -1f
        private var lastP1LabelStyle: String = ""
        private var lastP1PillStyle: String = ""
        private var lastP2LabelStyle: String = ""
        private var lastP2PillStyle: String = ""
        private var lastBattleOrbStyle: String = ""

        fun hasActiveVisualActivity(): Boolean =
            activeReactionNodes.isNotEmpty() || lastGreetingId.isNotEmpty() || wasIntroVisible || wasUpNextVisible

        init {
            // 1. Duet Battle Score Bar Overlay (Top Center below HUD pills)
            p1Pill.apply {
                alignment = Pos.CENTER_LEFT
                padding = Insets(3.0, 8.0, 3.0, 8.0)
                children.addAll(DesktopIcons.createMicIcon(11.0, FxColor.web("#00F5FF")), p1Label)
            }
            p2Pill.apply {
                alignment = Pos.CENTER_RIGHT
                padding = Insets(3.0, 8.0, 3.0, 8.0)
                children.addAll(p2Label, DesktopIcons.createMicIcon(11.0, FxColor.web("#FF1744")))
            }
            val namesRow = HBox(8.0).apply {
                alignment = Pos.CENTER_LEFT
                val spacer = Region().apply { HBox.setHgrow(this, Priority.ALWAYS) }
                children.addAll(p1Pill, spacer, p2Pill)
            }

            val p1Track = StackPane().apply {
                prefHeight = 11.0
                minHeight = 11.0
                maxHeight = 11.0
                alignment = Pos.CENTER_LEFT
                HBox.setHgrow(this, Priority.ALWAYS)
                style = "-fx-background-color: #161E2E; -fx-background-radius: 6; -fx-border-color: #00F5FF; -fx-border-radius: 6; -fx-border-width: 1.2;"
            }
            val p1Fill = Region().apply {
                prefHeight = 9.0
                maxHeight = 9.0
                prefWidthProperty().bind(p1Track.widthProperty().multiply(p1ProgressProp))
                maxWidthProperty().bind(p1Track.widthProperty().multiply(p1ProgressProp))
                style = "-fx-background-color: linear-gradient(to right, #00B4D8, #00F5FF); -fx-background-radius: 5;"
            }
            p1Track.children.add(p1Fill)

            val vsBadge = StackPane().apply {
                padding = Insets(2.0, 10.0, 2.0, 10.0)
                style = "-fx-background-color: #1E283C; -fx-background-radius: 999; -fx-border-color: #FFD700; -fx-border-radius: 999; -fx-border-width: 1.5;"
                children.add(
                    FxLabel("VS").apply {
                        style = "-fx-text-fill: #FFD700; -fx-font-size: 11px; -fx-font-weight: bold;"
                    }
                )
            }

            val p2Track = StackPane().apply {
                prefHeight = 11.0
                minHeight = 11.0
                maxHeight = 11.0
                alignment = Pos.CENTER_RIGHT
                HBox.setHgrow(this, Priority.ALWAYS)
                style = "-fx-background-color: #161E2E; -fx-background-radius: 6; -fx-border-color: #FF1744; -fx-border-radius: 6; -fx-border-width: 1.2;"
            }
            val p2Fill = Region().apply {
                prefHeight = 9.0
                maxHeight = 9.0
                prefWidthProperty().bind(p2Track.widthProperty().multiply(p2ProgressProp))
                maxWidthProperty().bind(p2Track.widthProperty().multiply(p2ProgressProp))
                style = "-fx-background-color: linear-gradient(to right, #FF5252, #FF1744); -fx-background-radius: 5;"
            }
            p2Track.children.add(p2Fill)

            val barsRow = HBox(8.0).apply {
                alignment = Pos.CENTER
                children.addAll(p1Track, vsBadge, p2Track)
            }

            p1VotesLabel.apply {
                padding = Insets(1.0, 8.0, 1.0, 8.0)
                style = "-fx-background-color: rgba(0, 245, 255, 0.14); -fx-text-fill: #00F5FF; -fx-font-size: 10px; -fx-font-weight: bold; -fx-background-radius: 999; -fx-border-color: #00F5FF; -fx-border-radius: 999; -fx-border-width: 1;"
            }
            p2VotesLabel.apply {
                padding = Insets(1.0, 8.0, 1.0, 8.0)
                style = "-fx-background-color: rgba(255, 23, 68, 0.14); -fx-text-fill: #FF8A80; -fx-font-size: 10px; -fx-font-weight: bold; -fx-background-radius: 999; -fx-border-color: #FF5252; -fx-border-radius: 999; -fx-border-width: 1;"
            }
            battlePitchOrb.fill = FxColor.web("#37474F")
            battleOrbNoteLabel.style = "-fx-text-fill: #90A4AE; -fx-font-size: 10px; -fx-font-weight: bold;"
            val orbPill = HBox(5.0).apply {
                alignment = Pos.CENTER
                padding = Insets(1.0, 9.0, 1.0, 9.0)
                style = "-fx-background-color: rgba(20, 30, 50, 0.9); -fx-background-radius: 999; -fx-border-color: #2E4266; -fx-border-radius: 999; -fx-border-width: 1;"
                children.addAll(battlePitchOrb, battleOrbNoteLabel)
            }
            val crowdPitchRow = HBox(8.0).apply {
                alignment = Pos.CENTER
                val leftSpacer = Region().apply { HBox.setHgrow(this, Priority.ALWAYS) }
                val rightSpacer = Region().apply { HBox.setHgrow(this, Priority.ALWAYS) }
                children.addAll(p1VotesLabel, leftSpacer, orbPill, rightSpacer, p2VotesLabel)
            }

            duetBox.apply {
                maxWidth = 640.0
                maxHeight = Region.USE_PREF_SIZE
                padding = Insets(7.0, 14.0, 8.0, 14.0)
                style = "-fx-background-color: rgba(13, 19, 34, 0.88); -fx-background-radius: 12; -fx-border-color: #283750; -fx-border-radius: 12; -fx-border-width: 1.2;"
                children.addAll(namesRow, barsRow, crowdPitchRow)
                isVisible = false
                isManaged = false
            }
            StackPane.setAlignment(duetBox, Pos.TOP_CENTER)
            StackPane.setMargin(duetBox, Insets(72.0, 24.0, 0.0, 24.0))

            // 1a. Active Party Dare Badge (Top Right below status pills)
            dareBadgeLabel.style = "-fx-text-fill: #FFE082; -fx-font-size: 11px; -fx-font-weight: bold;"
            dareBadgeBox.apply {
                alignment = Pos.CENTER
                maxWidth = Region.USE_PREF_SIZE
                maxHeight = Region.USE_PREF_SIZE
                padding = Insets(5.0, 12.0, 5.0, 12.0)
                style = "-fx-background-color: rgba(42, 12, 22, 0.92); -fx-background-radius: 999; -fx-border-color: #FF5252; -fx-border-radius: 999; -fx-border-width: 1.5;"
                effect = DropShadow(BlurType.ONE_PASS_BOX, FxColor.rgb(255, 82, 82, 0.45), 10.0, 0.2, 0.0, 2.0)
                isCache = true
                cacheHint = CacheHint.SPEED
                children.addAll(DesktopIcons.createShieldIcon(13.0, FxColor.web("#FF5252")), dareBadgeLabel)
                isVisible = false
                isManaged = false
            }
            StackPane.setAlignment(dareBadgeBox, Pos.TOP_RIGHT)
            StackPane.setMargin(dareBadgeBox, Insets(72.0, 24.0, 0.0, 24.0))

            // 1b. Stage Intro Banner (Compact Singer Panel — Next On Stage / Song Intro Splash)
            val introPill = HBox(5.0).apply {
                alignment = Pos.CENTER
                padding = Insets(2.0, 8.0, 2.0, 8.0)
                style = "-fx-background-color: linear-gradient(to right, #FF9100, #FFD700); -fx-background-radius: 999;"
                children.addAll(
                    DesktopIcons.createMusicNoteIcon(10.0, FxColor.web("#080B12")),
                    FxLabel("NEXT ON STAGE").apply {
                        style = "-fx-text-fill: #080B12; -fx-font-size: 10px; -fx-font-weight: bold;"
                    }
                )
            }
            introTagLabel.style = "-fx-text-fill: #00E5FF; -fx-font-size: 10.5px; -fx-font-weight: bold;"
            val introTopRow = HBox(8.0).apply {
                alignment = Pos.CENTER
                children.addAll(introPill, introTagLabel)
            }
            introSingerLabel.apply {
                style = "-fx-text-fill: #FFD700; -fx-font-size: 17px; -fx-font-weight: bold;"
                maxWidth = 376.0
            }
            val introSingerRow = HBox(6.0).apply {
                alignment = Pos.CENTER
                children.addAll(DesktopIcons.createMicIcon(14.0, FxColor.web("#FFD700")), introSingerLabel)
            }
            introSongLabel.apply {
                style = "-fx-text-fill: #FFFFFF; -fx-font-size: 12.5px; -fx-font-weight: bold;"
                maxWidth = 408.0
            }
            introBannerBox.apply {
                alignment = Pos.CENTER
                spacing = 2.5
                maxWidth = 440.0
                maxHeight = Region.USE_PREF_SIZE
                padding = Insets(7.0, 16.0, 8.0, 16.0)
                style = "-fx-background-color: rgba(12, 18, 34, 0.94); -fx-background-radius: 14; -fx-border-color: #FFD700; -fx-border-radius: 14; -fx-border-width: 1.6;"
                effect = DropShadow(BlurType.ONE_PASS_BOX, FxColor.rgb(255, 215, 0, 0.40), 12.0, 0.2, 0.0, 3.0)
                isCache = true
                cacheHint = CacheHint.SPEED
                children.addAll(introTopRow, introSingerRow, introSongLabel)
                isVisible = false
                isManaged = false
            }
            StackPane.setAlignment(introBannerBox, Pos.TOP_CENTER)
            StackPane.setMargin(introBannerBox, Insets(68.0, 24.0, 0.0, 24.0))

            // 1c. Up Next Alert Banner (End of track teaser)
            val upNextPill = HBox(5.0).apply {
                alignment = Pos.CENTER
                padding = Insets(3.0, 10.0, 3.0, 10.0)
                style = "-fx-background-color: linear-gradient(to right, #FFD700, #FF9100); -fx-background-radius: 999;"
                children.addAll(
                    DesktopIcons.createMicIcon(11.0, FxColor.web("#0B101C")),
                    FxLabel("UP NEXT").apply {
                        style = "-fx-text-fill: #0B101C; -fx-font-size: 11px; -fx-font-weight: bold;"
                    }
                )
            }
            upNextDetailLabel.style = "-fx-text-fill: #FFFFFF; -fx-font-size: 14px; -fx-font-weight: bold;"
            val upNextCtaPill = HBox(5.0).apply {
                alignment = Pos.CENTER
                padding = Insets(3.0, 9.0, 3.0, 9.0)
                style = "-fx-background-color: #102A24; -fx-background-radius: 999; -fx-border-color: #00E676; -fx-border-radius: 999; -fx-border-width: 1.0;"
                children.addAll(
                    DesktopIcons.createStarIcon(11.0, FxColor.web("#00E676")),
                    FxLabel("GRAB THE MIC!").apply {
                        style = "-fx-text-fill: #00E676; -fx-font-size: 11px; -fx-font-weight: bold;"
                    }
                )
            }
            upNextBannerBox.apply {
                alignment = Pos.CENTER
                maxWidth = 760.0
                maxHeight = Region.USE_PREF_SIZE
                padding = Insets(8.0, 18.0, 8.0, 18.0)
                style = "-fx-background-color: rgba(11, 19, 38, 0.94); -fx-background-radius: 22; -fx-border-color: #00E5FF; -fx-border-radius: 22; -fx-border-width: 1.6;"
                effect = DropShadow(BlurType.ONE_PASS_BOX, FxColor.rgb(0, 229, 255, 0.4), 12.0, 0.2, 0.0, 2.0)
                isCache = true
                cacheHint = CacheHint.SPEED
                children.addAll(upNextPill, upNextDetailLabel, upNextCtaPill)
                isVisible = false
                isManaged = false
            }
            StackPane.setAlignment(upNextBannerBox, Pos.TOP_CENTER)
            StackPane.setMargin(upNextBannerBox, Insets(76.0, 24.0, 0.0, 24.0))

            // 1d. Live Crowd Reactions Layer + Combo Multiplier Pill
            reactionPane.isMouseTransparent = true
            comboIconHolder.children.add(DesktopIcons.createFireIcon(16.0, FxColor.WHITE))
            comboTextLabel.style = "-fx-text-fill: #FFFFFF; -fx-font-size: 15px; -fx-font-weight: bold;"
            comboBadgeBox.apply {
                alignment = Pos.CENTER
                maxWidth = Region.USE_PREF_SIZE
                maxHeight = Region.USE_PREF_SIZE
                padding = Insets(7.0, 14.0, 7.0, 14.0)
                style = "-fx-background-color: linear-gradient(to right, #D50000, #FF6D00, #FFB300); -fx-background-radius: 16; -fx-border-color: #FFFFFF; -fx-border-radius: 16; -fx-border-width: 1.5;"
                effect = DropShadow(BlurType.ONE_PASS_BOX, FxColor.rgb(255, 145, 0, 0.7), 12.0, 0.25, 0.0, 2.0)
                isCache = true
                cacheHint = CacheHint.SPEED
                children.addAll(comboIconHolder, comboTextLabel)
                isVisible = false
                isManaged = false
            }
            StackPane.setAlignment(comboBadgeBox, Pos.BOTTOM_RIGHT)
            StackPane.setMargin(comboBadgeBox, Insets(0.0, 28.0, 72.0, 0.0))

            // 1e. Live TV Greeting Marquee Banner
            greetingBadgeLabel.style = "-fx-text-fill: #080B12; -fx-font-size: 12px; -fx-font-weight: bold;"
            greetingBadgeIconHolder.children.add(DesktopIcons.createEnvelopeIcon(13.0, FxColor.web("#080B12")))
            greetingBadgeBox.apply {
                alignment = Pos.CENTER
                padding = Insets(4.0, 10.0, 4.0, 10.0)
                style = "-fx-background-color: linear-gradient(to right, #FFB300, #FF6D00); -fx-background-radius: 10;"
                children.addAll(greetingBadgeIconHolder, greetingBadgeLabel)
            }
            greetingMarqueeText.apply {
                font = FxFont.font("Segoe UI", FxFontWeight.BOLD, 16.0)
                fill = FxColor.WHITE
            }
            greetingClipRect.widthProperty().bind(greetingClipPane.widthProperty())
            greetingClipRect.heightProperty().bind(greetingClipPane.heightProperty())
            greetingClipPane.apply {
                prefHeight = 32.0
                minHeight = 32.0
                maxHeight = 32.0
                clip = greetingClipRect
                HBox.setHgrow(this, Priority.ALWAYS)
                children.add(greetingMarqueeText)
            }
            greetingMarqueeText.layoutY = 22.0
            greetingBannerBox.apply {
                alignment = Pos.CENTER_LEFT
                prefHeight = 46.0
                minHeight = 46.0
                maxHeight = 46.0
                maxWidth = 1080.0
                padding = Insets(0.0, 16.0, 0.0, 14.0)
                style = "-fx-background-color: rgba(15, 23, 42, 0.94); -fx-background-radius: 23; -fx-border-color: #FFD700; -fx-border-radius: 23; -fx-border-width: 1.8;"
                effect = DropShadow(BlurType.ONE_PASS_BOX, FxColor.rgb(255, 215, 0, 0.45), 12.0, 0.2, 0.0, 2.0)
                children.addAll(greetingBadgeBox, greetingClipPane)
                isVisible = false
                isManaged = false
            }
            StackPane.setAlignment(greetingBannerBox, Pos.BOTTOM_CENTER)
            StackPane.setMargin(greetingBannerBox, Insets(0.0, 32.0, 16.0, 32.0))

            // 2. Pre-Lyric 3 - 2 - 1 Countdown Indicator (Floats cleanly above the upper-start of the first lyric line)
            countdownNumText.apply {
                font = FxFont.font("Segoe UI", FxFontWeight.EXTRA_BOLD, 26.0)
                fill = FxColor.web("#FFD700")
                stroke = FxColor.BLACK
                strokeWidth = 1.4
            }
            countdownCircle.apply {
                prefSize(52.0, 52.0)
                minSize(52.0, 52.0)
                maxSize(52.0, 52.0)
                style = "-fx-background-color: rgba(15, 23, 42, 0.94); -fx-background-radius: 999; -fx-border-color: #00F5FF; -fx-border-radius: 999; -fx-border-width: 2.8;"
                isCache = true
                cacheHint = CacheHint.SPEED
                children.add(countdownNumText)
            }
            countdownHintLabel.apply {
                padding = Insets(5.0, 14.0, 5.0, 14.0)
                style = "-fx-background-color: rgba(13, 25, 42, 0.92); -fx-text-fill: #00F5FF; -fx-font-size: 13px; -fx-font-weight: bold; -fx-background-radius: 999; -fx-border-color: #00F5FF; -fx-border-radius: 999; -fx-border-width: 1.4;"
            }
            countdownRow.apply {
                alignment = Pos.CENTER_LEFT
                children.addAll(countdownCircle, countdownHintLabel)
            }
            countdownBar.apply {
                alignment = Pos.CENTER_LEFT
                maxWidth = Double.MAX_VALUE
                maxHeight = Region.USE_PREF_SIZE
                viewOrder = -2.0
                children.add(countdownRow)
                isVisible = false
                isManaged = false
            }

            // 3. Rolling Teleprompter VBox (lyric lines only — countdown sits above inside teleprompterContainer)
            lyricsVBox.apply {
                alignment = Pos.CENTER
                maxWidth = Region.USE_PREF_SIZE
                maxHeight = Region.USE_PREF_SIZE
                viewOrder = 0.0
                children.addAll(slot1.container, slot2.container)
            }

            teleprompterContainer.apply {
                alignment = Pos.BOTTOM_CENTER
                maxHeight = Region.USE_PREF_SIZE
                children.addAll(countdownBar, lyricsVBox)
                isVisible = false
            }
            StackPane.setAlignment(teleprompterContainer, Pos.BOTTOM_CENTER)
            StackPane.setMargin(teleprompterContainer, Insets(0.0, 28.0, 120.0, 28.0))

            root.children.addAll(
                duetBox,
                dareBadgeBox,
                introBannerBox,
                upNextBannerBox,
                teleprompterContainer,
                reactionPane,
                comboBadgeBox,
                greetingBannerBox
            )
        }

        private fun Region.prefSize(w: Double, h: Double) {
            prefWidth = w; prefHeight = h
        }

        private fun Region.minSize(w: Double, h: Double) {
            minWidth = w; minHeight = h
        }

        private fun Region.maxSize(w: Double, h: Double) {
            maxWidth = w; maxHeight = h
        }

        private val awtMeasureG2: Graphics2D by lazy {
            BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics().apply {
                setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON)
                setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            }
        }

        private val bakerMeasureG2: Graphics2D by lazy {
            BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics().apply {
                setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON)
                setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            }
        }

        private fun parseAwtColor(hex: String, fallback: Color = Color.WHITE): Color {
            return try {
                val clean = hex.removePrefix("#").trim()
                Color(clean.toLong(16).toInt(), clean.length == 8)
            } catch (_: Exception) {
                fallback
            }
        }

        private fun bakeLyricPairOffFx(
            displayText: String,
            settings: DesktopStageSettings,
            fontPx: Double,
            preset: LyricStylePreset,
            glowIntensity: Double,
            activeHex: String,
            dpiScale: Double
        ): BakedLyricPair {
            val awtFont = DesktopLyricFontManager.resolveAwtFont(settings, Font.BOLD, fontPx.toFloat().coerceAtLeast(10f))
            val fm = bakerMeasureG2.getFontMetrics(awtFont)
            val frc = bakerMeasureG2.fontRenderContext
            val tl = TextLayout(displayText, awtFont, frc)
            val chars = displayText.toCharArray()
            val cumulativeWidths = DoubleArray(chars.size + 1)
            for (idx in 1..chars.size) {
                cumulativeWidths[idx] = fm.charsWidth(chars, 0, idx).toDouble()
            }

            val outerStrokeW = ((fontPx * 0.085).coerceIn(2.5, 8.5) * glowIntensity).toFloat().coerceAtLeast(0f)
            val innerStrokeW = if (glowIntensity > 0.15) (fontPx * 0.022 * glowIntensity).toFloat().coerceIn(0.6f, 1.8f) else 0f
            val padX = kotlin.math.ceil(outerStrokeW.toDouble() + 10.0).toInt().coerceAtLeast(10)
            val padTop = kotlin.math.ceil(outerStrokeW.toDouble() + 8.0).toInt().coerceAtLeast(8)
            val padBottom = kotlin.math.ceil(outerStrokeW.toDouble() + 14.0).toInt().coerceAtLeast(14)

            val textSpanW = maxOf(cumulativeWidths.lastOrNull() ?: 0.0, tl.advance.toDouble()).coerceAtLeast(1.0)
            val logicalW = kotlin.math.ceil(textSpanW + (padX * 2.0)).toDouble().coerceAtLeast(16.0)
            val logicalH = kotlin.math.ceil(fm.ascent.toDouble() + fm.descent.toDouble() + padTop + padBottom).toDouble().coerceAtLeast(24.0)

            val pxW = kotlin.math.ceil(logicalW * dpiScale).toInt().coerceAtLeast(16)
            val pxH = kotlin.math.ceil(logicalH * dpiScale).toInt().coerceAtLeast(24)

            val shape = tl.getOutline(AffineTransform.getTranslateInstance(padX.toDouble(), (padTop + fm.ascent).toDouble()))
            val outlineColor = parseAwtColor(preset.outlineHex, Color.BLACK)
            val unsungColor = parseAwtColor(preset.unsungHex, Color.WHITE)
            val activeColor = parseAwtColor(activeHex, Color.YELLOW)

            fun renderBuffered(drawShadow: Boolean, fillColor: Color): WritableImage {
                val img = BufferedImage(pxW, pxH, BufferedImage.TYPE_INT_ARGB_PRE)
                val g2 = img.createGraphics()
                try {
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                    g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
                    g2.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON)
                    g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
                    g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
                    if (dpiScale > 1.01) {
                        g2.scale(dpiScale, dpiScale)
                    }

                    if (drawShadow && glowIntensity > 0.1) {
                        val shadowAlpha = (0.65 * glowIntensity.coerceIn(0.35, 1.0)).coerceIn(0.0, 0.90)
                        val oldTx = g2.transform
                        g2.translate(0.0, 2.2)
                        g2.color = Color(0, 0, 0, (shadowAlpha * 255.0).toInt().coerceIn(0, 255))
                        if (outerStrokeW > 0.2f) {
                            g2.stroke = BasicStroke((outerStrokeW * 2.35f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                            g2.draw(shape)
                        }
                        g2.fill(shape)
                        g2.transform = oldTx
                    }

                    if (outerStrokeW > 0.2f) {
                        g2.color = outlineColor
                        g2.stroke = BasicStroke(outerStrokeW * 2.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                        g2.draw(shape)
                    }
                    if (innerStrokeW > 0.2f) {
                        g2.color = Color.WHITE
                        g2.stroke = BasicStroke(innerStrokeW * 2.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                        g2.draw(shape)
                    }
                    g2.color = fillColor
                    g2.fill(shape)
                } finally {
                    g2.dispose()
                }
                val fxImg = WritableImage(pxW, pxH)
                val data = (img.raster.dataBuffer as DataBufferInt).data
                fxImg.pixelWriter.setPixels(0, 0, pxW, pxH, PixelFormat.getIntArgbPreInstance(), data, 0, pxW)
                return fxImg
            }

            val unsungFx = renderBuffered(drawShadow = true, fillColor = unsungColor)
            val activeFx = renderBuffered(drawShadow = false, fillColor = activeColor)
            return BakedLyricPair(
                unsungImage = unsungFx,
                activeImage = activeFx,
                logicalWidth = logicalW,
                logicalHeight = logicalH,
                padX = padX.toDouble(),
                textSpanW = textSpanW,
                cumulativeWidths = cumulativeWidths,
                dpiScale = dpiScale
            )
        }

        private fun requestBakeAsync(
            cacheKey: String,
            displayText: String,
            settings: DesktopStageSettings,
            fontPx: Double,
            preset: LyricStylePreset,
            glowIntensity: Double,
            activeHex: String,
            dpiScale: Double
        ) {
            synchronized(bakedCacheLock) {
                if (bakedLineCache.containsKey(cacheKey) || !inFlightBakeKeys.add(cacheKey)) {
                    return
                }
            }
            if (lyricBakerExecutor.isShutdown) return
            lyricBakerExecutor.execute {
                try {
                    if (isWindowDisposed.get()) return@execute
                    val baked = bakeLyricPairOffFx(
                        displayText = displayText,
                        settings = settings,
                        fontPx = fontPx,
                        preset = preset,
                        glowIntensity = glowIntensity,
                        activeHex = activeHex,
                        dpiScale = dpiScale
                    )
                    synchronized(bakedCacheLock) {
                        bakedLineCache[cacheKey] = baked
                    }
                } catch (_: Throwable) {
                } finally {
                    synchronized(bakedCacheLock) {
                        inFlightBakeKeys.remove(cacheKey)
                    }
                }
            }
        }

        private fun buildBakeKey(
            displayText: String,
            fontPx: Double,
            settings: DesktopStageSettings,
            preset: LyricStylePreset,
            glowIntensity: Double,
            activeHex: String,
            dpiScale: Double
        ): String {
            return buildString(96) {
                append(displayText).append('|')
                append(String.format(java.util.Locale.US, "%.1f", fontPx)).append('|')
                append(settings.lyricFontId).append('|')
                append(settings.customLyricFontPath).append('|')
                append(preset.name).append('|')
                append(String.format(java.util.Locale.US, "%.2f", glowIntensity)).append('|')
                append(activeHex).append('|')
                append(preset.unsungHex).append('|')
                append(String.format(java.util.Locale.US, "%.2f", dpiScale))
            }
        }

        private fun createLyricSlotNodes(): LyricSlotNodes {
            val unsung = ImageView().apply {
                isManaged = false
                isSmooth = true
                isPreserveRatio = false
                isVisible = false
            }
            val activeSweep = ImageView().apply {
                isManaged = false
                isSmooth = true
                isPreserveRatio = false
                isVisible = false
            }
            val container = Pane(unsung, activeSweep).apply {
                prefSize(1.0, 32.0)
                minSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE)
                maxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE)
            }
            return LyricSlotNodes(container, unsung, activeSweep)
        }

        private fun buildReactionNode(reaction: DesktopLiveReaction): VBox {
            val (accentHex, vectorIcon) = when (reaction.type) {
                DesktopLiveReactionType.FIRE -> "#FF6D00" to DesktopIcons.createFireIcon(22.0, FxColor.web("#FF9100"))
                DesktopLiveReactionType.CLAP -> "#00E5FF" to DesktopIcons.createClapIcon(22.0, FxColor.web("#00F5FF"))
                DesktopLiveReactionType.HEART -> "#FF4081" to DesktopIcons.createHeartIcon(22.0, FxColor.web("#FF4081"))
                DesktopLiveReactionType.STAR -> "#FFD700" to DesktopIcons.createStarIcon(22.0, FxColor.web("#FFD700"))
                DesktopLiveReactionType.LAUGH -> "#00E676" to DesktopIcons.createLaughIcon(22.0, FxColor.web("#00F5A0"))
                DesktopLiveReactionType.HORN -> "#FFAB00" to DesktopIcons.createHornIcon(22.0, FxColor.web("#FFD700"))
                DesktopLiveReactionType.PARTY -> "#E040FB" to DesktopIcons.createPartyIcon(22.0, FxColor.web("#E040FB"))
                DesktopLiveReactionType.CROWN -> "#FFD700" to DesktopIcons.createCrownIcon(22.0, FxColor.web("#FFD700"))
                DesktopLiveReactionType.BOO -> "#EF5350" to DesktopIcons.createThumbsDownIcon(20.0, FxColor.web("#FF5252"))
                DesktopLiveReactionType.CUSTOM -> "#00F5A0" to DesktopIcons.createStarIcon(22.0, FxColor.web("#00F5A0"))
            }
            val orb = StackPane().apply {
                prefSize(48.0, 48.0)
                minSize(48.0, 48.0)
                maxSize(48.0, 48.0)
                style = "-fx-background-color: rgba(14, 20, 36, 0.90); -fx-background-radius: 999; -fx-border-color: $accentHex; -fx-border-radius: 999; -fx-border-width: 2.0;"
                effect = DropShadow(BlurType.ONE_PASS_BOX, FxColor.web(accentHex, 0.65), 10.0, 0.2, 0.0, 0.0)
                isCache = true
                cacheHint = CacheHint.SPEED
                children.add(vectorIcon)
            }
            val box = VBox(3.0).apply {
                alignment = Pos.CENTER
                children.add(orb)
            }
            val sender = reaction.senderName?.trim()?.takeIf { it.isNotBlank() }
            if (sender != null) {
                box.children.add(
                    FxLabel(sender.take(16)).apply {
                        padding = Insets(2.0, 7.0, 2.0, 7.0)
                        style = "-fx-background-color: rgba(14, 20, 36, 0.90); -fx-text-fill: #00F5A0; -fx-font-size: 11px; -fx-font-weight: bold; -fx-background-radius: 10; -fx-border-color: #00BFFF; -fx-border-radius: 10; -fx-border-width: 1;"
                        isCache = true
                        cacheHint = CacheHint.SPEED
                    }
                )
            }
            return box
        }

        private fun updateIntroAndUpNext(state: DesktopMidiPlayer.State, livePosMs: Long) {
            val song = state.currentSong
            val firstLyricMs = state.lyricsData.lines.firstOrNull()?.timestampMs ?: Long.MAX_VALUE
            val introCutoffMs = DesktopSongIntroTimingHelper.calculateCutoffMs(firstLyricMs)
            val showIntro = DesktopSongIntroTimingHelper.shouldShowIntro(
                isSongActive = state.isPlaying && song != null && !state.isScoreVisible,
                currentPositionMs = livePosMs,
                cutoffMs = introCutoffMs
            )

            if (showIntro && song != null) {
                val songKey = "${song.songNumber}|${song.title}|${state.currentSinger ?: ""}"
                if (!wasIntroVisible || lastIntroSongKey != songKey) {
                    lastIntroSongKey = songKey
                    val cleanSinger = state.currentSinger?.trim()?.takeIf { it.isNotBlank() }
                    introSingerLabel.text = cleanSinger ?: "NOW SINGING"
                    introTagLabel.text = if (cleanSinger != null) "GIVE IT UP FOR THE SINGER!" else "NOW PERFORMING"
                    introSongLabel.text = if (song.artist.isNotBlank()) "${song.title}  -  ${song.artist}" else song.title
                    introBannerBox.opacity = 1.0
                }
                introBannerBox.isVisible = true
                introBannerBox.isManaged = true
            } else {
                introBannerBox.isVisible = false
                introBannerBox.isManaged = false
            }
            wasIntroVisible = showIntro

            val nextQueued = server?.reservationQueue?.firstOrNull()
            val showUpNext = DesktopUpNextHelper.shouldShowUpNext(
                isPlaying = state.isPlaying,
                isScoreVisible = state.isScoreVisible,
                currentPositionMs = livePosMs,
                durationMs = state.durationMs,
                hasNextSong = nextQueued != null,
                isIntroVisible = showIntro
            )
            if (showUpNext && nextQueued != null) {
                val singerPrefix = nextQueued.singerName.trim().takeIf { it.isNotBlank() }?.let { "$it  -  " } ?: ""
                upNextDetailLabel.text = "$singerPrefix'${nextQueued.title}'"
                upNextBannerBox.opacity = 1.0
                upNextBannerBox.isVisible = true
                upNextBannerBox.isManaged = true
            } else {
                upNextBannerBox.isVisible = false
                upNextBannerBox.isManaged = false
            }
            wasUpNextVisible = showUpNext
        }

        private fun updateLiveReactionsAndGreetings(w: Int, h: Int, nowMs: Long) {
            val srv = server
            val (reactions, combo) = srv?.getActiveLiveReactions(nowMs) ?: (emptyList<DesktopLiveReaction>() to 0)

            for (r in reactions) {
                if (!activeReactionNodes.containsKey(r.id)) {
                    val node = buildReactionNode(r)
                    reactionPane.children.add(node)
                    activeReactionNodes[r.id] = ReactionNodeEntry(node, r, nowMs)
                }
            }

            val iter = activeReactionNodes.entries.iterator()
            while (iter.hasNext()) {
                val entry = iter.next().value
                val ageMs = (nowMs - entry.startMs).coerceAtLeast(0L)
                val frac = (ageMs / 2500.0).coerceIn(0.0, 1.0)
                if (frac >= 1.0) {
                    reactionPane.children.remove(entry.node)
                    iter.remove()
                    continue
                }
                val alpha = when {
                    frac < 0.15 -> (frac / 0.15).coerceIn(0.0, 1.0)
                    frac > 0.70 -> (1.0 - (frac - 0.70) / 0.30).coerceIn(0.0, 1.0)
                    else -> 1.0
                }
                val scale = when {
                    frac < 0.15 -> 0.45 + (frac / 0.15) * 0.78
                    frac < 0.30 -> 1.23 - ((frac - 0.15) / 0.15) * 0.23
                    else -> 1.0 + (frac - 0.30) * 0.16
                }
                val baseX = w * entry.reaction.startXFraction.toDouble()
                val swayX = sin(frac * 3.0 * PI) * 26.0
                entry.node.layoutX = (baseX + swayX).coerceIn(40.0, (w - 96.0).coerceAtLeast(40.0))
                entry.node.layoutY = (h * 0.84) - (frac * h * 0.60)
                entry.node.opacity = alpha
                entry.node.scaleX = scale
                entry.node.scaleY = scale
            }

            if (combo >= 3) {
                comboBadgeBox.isVisible = true
                comboBadgeBox.isManaged = true
                comboTextLabel.text = "${combo}x HYPE!"
                if (combo != lastComboCount) {
                    lastComboCount = combo
                    comboIconHolder.children.setAll(
                        if (combo >= 15) DesktopIcons.createStarIcon(16.0, FxColor.WHITE)
                        else DesktopIcons.createFireIcon(16.0, FxColor.WHITE)
                    )
                    ScaleTransition(Duration.millis(140.0), comboBadgeBox).apply {
                        fromX = 1.0; fromY = 1.0
                        toX = 1.12; toY = 1.12
                        isAutoReverse = true
                        cycleCount = 2
                    }.play()
                }
            } else {
                lastComboCount = 0
                comboBadgeBox.isVisible = false
                comboBadgeBox.isManaged = false
            }

            val (activeGreeting, _) = srv?.getActiveGreetingState(nowMs) ?: (null to emptyList())
            if (activeGreeting != null) {
                val isCheckIn = activeGreeting.type == DesktopLiveGreetingType.CHECK_IN
                if (lastGreetingId != activeGreeting.id) {
                    lastGreetingId = activeGreeting.id
                    val senderSuffix = if (!activeGreeting.senderName.isNullOrBlank() && !isCheckIn) {
                        "  -- from ${activeGreeting.senderName.trim()}"
                    } else ""
                    greetingBadgeLabel.text = if (isCheckIn) "WELCOME" else "GREETING"
                    greetingBadgeIconHolder.children.setAll(
                        if (isCheckIn) DesktopIcons.createUserIcon(13.0, FxColor.web("#080B12"))
                        else DesktopIcons.createEnvelopeIcon(13.0, FxColor.web("#080B12"))
                    )
                    greetingBadgeBox.style = if (isCheckIn) {
                        "-fx-background-color: linear-gradient(to right, #00E676, #00B0FF); -fx-background-radius: 10;"
                    } else {
                        "-fx-background-color: linear-gradient(to right, #FFB300, #FF6D00); -fx-background-radius: 10;"
                    }
                    greetingBannerBox.style = if (isCheckIn) {
                        "-fx-background-color: rgba(6, 26, 20, 0.94); -fx-background-radius: 23; -fx-border-color: #00E676; -fx-border-radius: 23; -fx-border-width: 1.8;"
                    } else {
                        "-fx-background-color: rgba(15, 23, 42, 0.94); -fx-background-radius: 23; -fx-border-color: #FFD700; -fx-border-radius: 23; -fx-border-width: 1.8;"
                    }
                    greetingMarqueeText.text = "${activeGreeting.message.trim()}$senderSuffix"
                }

                val elapsed = (nowMs - activeGreeting.timestampMs).coerceAtLeast(0L)
                val dur = activeGreeting.durationMs.coerceAtLeast(2000L)
                val fadeAlpha = when {
                    elapsed < 300L -> (elapsed / 300.0).coerceIn(0.0, 1.0)
                    elapsed > (dur - 450L) -> ((dur - elapsed) / 450.0).coerceIn(0.0, 1.0)
                    else -> 1.0
                }
                greetingBannerBox.opacity = fadeAlpha
                greetingBannerBox.maxWidth = (w - 64.0).coerceAtLeast(280.0)
                val trackW = greetingClipPane.width.takeIf { it > 10.0 } ?: (w - 220.0).coerceAtLeast(160.0)
                val textW = greetingMarqueeText.layoutBounds.width
                val speedPxPerSec = 105.0
                val totalSpan = trackW + textW + 48.0
                val xPos = trackW - (((elapsed / 1000.0) * speedPxPerSec) % totalSpan)
                greetingMarqueeText.layoutX = xPos
                greetingBannerBox.isVisible = true
                greetingBannerBox.isManaged = true
            } else {
                lastGreetingId = ""
                greetingBannerBox.isVisible = false
                greetingBannerBox.isManaged = false
            }
        }

        fun update(
            w: Int,
            h: Int,
            state: DesktopMidiPlayer.State,
            settings: DesktopStageSettings,
            duet: DuetBattleState,
            livePosMs: Long = state.currentPositionMs
        ) {
            val nowMs = System.currentTimeMillis()

            // A. Update Stage Intro & Up-Next Alert Banners
            updateIntroAndUpNext(state, livePosMs)

            // B. Update Live Crowd Reactions & TV Greeting Marquee
            updateLiveReactionsAndGreetings(w, h, nowMs)

            // B2. Update Active Party Dare Badge
            val activeDare = state.activePartyDare
            val showDare = activeDare != null && state.isPlaying && !state.isScoreVisible
            dareBadgeBox.isVisible = showDare
            dareBadgeBox.isManaged = showDare
            if (showDare && activeDare != null) {
                val dareTxt = "[TARGET ${activeDare.targetScore}+ PTS] ${activeDare.title.take(26)} | Fail: ${activeDare.penaltyDesc.take(28)}"
                if (dareBadgeLabel.text != dareTxt) dareBadgeLabel.text = dareTxt
            }

            // C. Update Duet Battle Score Bar Overlay + Live Crowd Votes + Pitch Orb
            val showDuet = (settings.isDuetBattleEnabled || duet.isTrackBattleOverride) && duet.isEnabled && !state.isScoreVisible
            if (duetBox.isVisible != showDuet) duetBox.isVisible = showDuet
            if (duetBox.isManaged != showDuet) duetBox.isManaged = showDuet
            if (showDuet) {
                val p1Active = duet.activeTurn == DuetSingerTurn.PLAYER_1 || duet.activeTurn == DuetSingerTurn.BOTH
                val p2Active = duet.activeTurn == DuetSingerTurn.PLAYER_2 || duet.activeTurn == DuetSingerTurn.BOTH
                val p1ScoreText = if (duet.player1Score > 0) " | ${duet.player1Score}" else ""
                val p2ScoreText = if (duet.player2Score > 0) "${duet.player2Score} | " else ""

                val newP1Text = if (p1Active) "${duet.player1Name} (SINGING)$p1ScoreText" else "${duet.player1Name}$p1ScoreText"
                if (p1Label.text != newP1Text) p1Label.text = newP1Text
                val newP1LabelStyle = if (p1Active) {
                    "-fx-text-fill: #00F5FF; -fx-font-size: 12px; -fx-font-weight: bold;"
                } else {
                    "-fx-text-fill: #CFD8DC; -fx-font-size: 11px; -fx-font-weight: bold;"
                }
                if (newP1LabelStyle != lastP1LabelStyle) {
                    lastP1LabelStyle = newP1LabelStyle
                    p1Label.style = newP1LabelStyle
                }
                val newP1PillStyle = if (p1Active) {
                    "-fx-background-color: rgba(0, 245, 255, 0.18); -fx-background-radius: 6; -fx-border-color: #00F5FF; -fx-border-radius: 6; -fx-border-width: 1;"
                } else {
                    "-fx-background-color: transparent;"
                }
                if (newP1PillStyle != lastP1PillStyle) {
                    lastP1PillStyle = newP1PillStyle
                    p1Pill.style = newP1PillStyle
                }

                val newP2Text = if (p2Active) "$p2ScoreText${duet.player2Name} (SINGING)" else "$p2ScoreText${duet.player2Name}"
                if (p2Label.text != newP2Text) p2Label.text = newP2Text
                val newP2LabelStyle = if (p2Active) {
                    "-fx-text-fill: #FF1744; -fx-font-size: 12px; -fx-font-weight: bold;"
                } else {
                    "-fx-text-fill: #CFD8DC; -fx-font-size: 11px; -fx-font-weight: bold;"
                }
                if (newP2LabelStyle != lastP2LabelStyle) {
                    lastP2LabelStyle = newP2LabelStyle
                    p2Label.style = newP2LabelStyle
                }
                val newP2PillStyle = if (p2Active) {
                    "-fx-background-color: rgba(255, 23, 68, 0.18); -fx-background-radius: 6; -fx-border-color: #FF1744; -fx-border-radius: 6; -fx-border-width: 1;"
                } else {
                    "-fx-background-color: transparent;"
                }
                if (newP2PillStyle != lastP2PillStyle) {
                    lastP2PillStyle = newP2PillStyle
                    p2Pill.style = newP2PillStyle
                }

                val p1VotesTxt = "P1 VOTES: ${midiPlayer.battleVoteManager.votes1}"
                if (p1VotesLabel.text != p1VotesTxt) p1VotesLabel.text = p1VotesTxt
                val p2VotesTxt = "P2 VOTES: ${midiPlayer.battleVoteManager.votes2}"
                if (p2VotesLabel.text != p2VotesTxt) p2VotesLabel.text = p2VotesTxt

                val pitchState = midiPlayer.pitchScorer.scoreState.value
                if (pitchState.isSinging) {
                    val isGood = pitchState.rating == "PERFECT" || pitchState.rating == "GOOD"
                    battlePitchOrb.fill = when {
                        pitchState.rating == "PERFECT" -> FxColor.web("#FFD700")
                        isGood -> FxColor.web("#00E676")
                        else -> FxColor.web("#00F5FF")
                    }
                    battlePitchOrb.radius = if (pitchState.rating == "PERFECT") 8.0 else 6.5
                    val orbNoteTxt = if (pitchState.singerNoteName != "--") "VOICE ${pitchState.singerNoteName}" else "SINGING"
                    if (battleOrbNoteLabel.text != orbNoteTxt) battleOrbNoteLabel.text = orbNoteTxt
                    val orbStyle = "-fx-text-fill: #00F5A0; -fx-font-size: 10px; -fx-font-weight: bold;"
                    if (orbStyle != lastBattleOrbStyle) {
                        lastBattleOrbStyle = orbStyle
                        battleOrbNoteLabel.style = orbStyle
                    }
                } else {
                    battlePitchOrb.fill = FxColor.web("#37474F")
                    battlePitchOrb.radius = 6.0
                    if (battleOrbNoteLabel.text != "MIC READY") battleOrbNoteLabel.text = "MIC READY"
                    val orbStyle = "-fx-text-fill: #90A4AE; -fx-font-size: 10px; -fx-font-weight: bold;"
                    if (orbStyle != lastBattleOrbStyle) {
                        lastBattleOrbStyle = orbStyle
                        battleOrbNoteLabel.style = orbStyle
                    }
                }

                val targetP1 = (duet.player1Score.coerceIn(0, 100) / 100.0).coerceIn(0.02, 1.0)
                val targetP2 = (duet.player2Score.coerceIn(0, 100) / 100.0).coerceIn(0.02, 1.0)
                val nextP1 = p1ProgressProp.get() + (targetP1 - p1ProgressProp.get()) * 0.28
                val nextP2 = p2ProgressProp.get() + (targetP2 - p2ProgressProp.get()) * 0.28
                if (kotlin.math.abs(nextP1 - p1ProgressProp.get()) > 0.002) p1ProgressProp.set(nextP1)
                if (kotlin.math.abs(nextP2 - p2ProgressProp.get()) > 0.002) p2ProgressProp.set(nextP2)
            }

            // D. Update Teleprompter Lyrics & Pre-Lyric 3-2-1 Countdown
            val showLyrics = state.isPlaying && !state.isScoreVisible
            teleprompterContainer.isVisible = showLyrics
            if (!showLyrics) {
                lastCountdownStep = 0
                countdownBar.isVisible = false
                countdownBar.isManaged = false
                return
            }

            // Position lyrics in the lower-middle stage with wide horizontal freedom to fill the TV screen boldly
            if (w != lastTeleprompterMarginW || h != lastTeleprompterMarginH || settings.lyricVerticalPos != lastTeleprompterVerticalPos) {
                lastTeleprompterMarginW = w
                lastTeleprompterMarginH = h
                lastTeleprompterVerticalPos = settings.lyricVerticalPos
                val posFrac = settings.lyricVerticalPos.coerceIn(0.0f, 1.0f).toDouble()
                val bottomMarginFrac = 0.05 + (posFrac * 0.34)
                val bottomMargin = (h * bottomMarginFrac).coerceIn(32.0, (h * 0.48).coerceAtLeast(120.0))
                val lyricsAreaW = (w.toDouble() - 56.0).coerceAtLeast(300.0)
                teleprompterContainer.prefWidth = lyricsAreaW
                teleprompterContainer.maxWidth = lyricsAreaW
                StackPane.setMargin(teleprompterContainer, Insets(0.0, 28.0, bottomMargin, 28.0))
            }
            val lyricsAreaW = (w.toDouble() - 56.0).coerceAtLeast(300.0)

            val lines = state.lyricsData.lines
            val (resolvedActiveLine, resolvedNextLine) = if (lines.isNotEmpty()) {
                state.lyricsData.getActiveAndNextLines(livePosMs)
            } else {
                state.activeLine to state.nextLine
            }
            val (resolvedCountdown, resolvedUpcomingIdx) = if (lines.isNotEmpty()) {
                DesktopMidiPlayer.computePreLyricCountdown(livePosMs, state.lyricsData, settings.isCountdownEnabled)
            } else {
                state.countdownRemaining to state.upcomingLineIndex
            }
            val isCountingDown = settings.isCountdownEnabled && resolvedCountdown in 1..3

            // Alternating Rolling Ping-Pong Resolution (mirrors :app AlternatingLyricsResolver)
            val slot1Line: DesktopLyricLine?
            val slot1Active: Boolean
            val slot1Index: Int
            val slot2Line: DesktopLyricLine?
            val slot2Active: Boolean
            val slot2Index: Int

            if (lines.isEmpty()) {
                slot1Line = resolvedActiveLine
                slot1Active = resolvedActiveLine != null
                slot1Index = 0
                slot2Line = resolvedNextLine
                slot2Active = false
                slot2Index = 1
            } else if (isCountingDown && resolvedUpcomingIdx in lines.indices) {
                slot1Line = lines[resolvedUpcomingIdx]
                slot1Active = false
                slot1Index = resolvedUpcomingIdx
                slot2Line = lines.getOrNull(resolvedUpcomingIdx + 1)
                slot2Active = false
                slot2Index = resolvedUpcomingIdx + 1
            } else {
                val activeIdx = if (resolvedActiveLine != null) lines.indexOf(resolvedActiveLine).coerceAtLeast(0) else 0
                if (activeIdx % 2 == 0) {
                    slot1Line = lines.getOrNull(activeIdx)
                    slot1Active = true
                    slot1Index = activeIdx
                    slot2Line = lines.getOrNull(activeIdx + 1)
                    slot2Active = false
                    slot2Index = activeIdx + 1
                } else {
                    slot1Line = lines.getOrNull(activeIdx + 1)
                    slot1Active = false
                    slot1Index = activeIdx + 1
                    slot2Line = lines.getOrNull(activeIdx)
                    slot2Active = true
                    slot2Index = activeIdx
                }
            }

            // Auto-fit font sizing to boldly fill screen width/height while sizing active line prominently above upcoming line
            val rawSlot1Text = slot1Line?.text?.takeIf { it.isNotBlank() } ?: if (slot2Line == null) "~ ~ ~" else " "
            val rawSlot2Text = slot2Line?.text?.takeIf { it.isNotBlank() } ?: " "
            val slot1Text = if (rawSlot1Text == "~ ~ ~" || rawSlot1Text == " ") rawSlot1Text else LyricSentenceCaseFormatter.formatText(rawSlot1Text)
            val slot2Text = if (rawSlot2Text == "~ ~ ~" || rawSlot2Text == " ") rawSlot2Text else LyricSentenceCaseFormatter.formatText(rawSlot2Text)

            val slot1Scale = if (slot1Active) 1.0 else if (isCountingDown) 0.94 else 0.84
            val slot2Scale = if (slot2Active) 1.0 else if (isCountingDown) 0.82 else 0.84

            val scrimAlpha = (settings.effectiveLyricScrimLevel.toDouble() * 0.90).coerceIn(0.0, 0.90)
            val hasScrim = scrimAlpha > 0.01

            if (w != cachedLayoutW ||
                h != cachedLayoutH ||
                settings.lyricFontScale != cachedFontScale ||
                settings.lyricFontId != cachedFontId ||
                settings.customLyricFontPath != cachedCustomFontPath ||
                hasScrim != cachedHasScrim ||
                isCountingDown != cachedIsCountingDown ||
                slot1Scale != cachedSlot1Scale ||
                slot2Scale != cachedSlot2Scale ||
                slot1Text != cachedSlot1Text ||
                slot2Text != cachedSlot2Text
            ) {
                cachedLayoutW = w
                cachedLayoutH = h
                cachedFontScale = settings.lyricFontScale
                cachedFontId = settings.lyricFontId
                cachedCustomFontPath = settings.customLyricFontPath
                cachedHasScrim = hasScrim
                cachedIsCountingDown = isCountingDown
                cachedSlot1Scale = slot1Scale
                cachedSlot2Scale = slot2Scale
                cachedSlot1Text = slot1Text
                cachedSlot2Text = slot2Text

                val computedPx = computeAutoFitLyricFontSize(
                    stageWidth = w.toDouble(),
                    stageHeight = h.toDouble(),
                    fontScale = settings.lyricFontScale,
                    isCountingDown = isCountingDown,
                    hasScrim = hasScrim
                ) { candidatePx ->
                    val awtFont1 = DesktopLyricFontManager.resolveAwtFont(settings, Font.BOLD, (candidatePx * slot1Scale).toFloat().coerceAtLeast(10f))
                    val w1 = awtMeasureG2.getFontMetrics(awtFont1).stringWidth(slot1Text).toDouble() * 1.03
                    val awtFont2 = DesktopLyricFontManager.resolveAwtFont(settings, Font.BOLD, (candidatePx * slot2Scale).toFloat().coerceAtLeast(10f))
                    val w2 = awtMeasureG2.getFontMetrics(awtFont2).stringWidth(slot2Text).toDouble() * 1.03
                    maxOf(w1, w2)
                }

                cachedFontPx = computedPx
                cachedSlot1FontPx = (computedPx * slot1Scale).coerceAtLeast(20.0)
                cachedSlot2FontPx = (computedPx * slot2Scale).coerceAtLeast(20.0)
                cachedLyricsVBoxSpacing = (computedPx * 0.22).coerceIn(10.0, 24.0)

                if (isCountingDown) {
                    val awtFont1 = DesktopLyricFontManager.resolveAwtFont(settings, Font.BOLD, cachedSlot1FontPx.toFloat().coerceAtLeast(10f))
                    val slot1MeasuredW = awtMeasureG2.getFontMetrics(awtFont1).stringWidth(slot1Text).toDouble()
                    cachedCountdownLeftOffset = ((lyricsAreaW - slot1MeasuredW) / 2.0)
                        .coerceIn(0.0, (lyricsAreaW - 220.0).coerceAtLeast(0.0))
                }
            }

            val slot1FontPx = cachedSlot1FontPx
            val slot2FontPx = cachedSlot2FontPx

            // Countdown UI — positioned upper-left directly above the start of the first lyric line
            if (isCountingDown) {
                if (countdownBar.padding.left != cachedCountdownLeftOffset) {
                    countdownBar.padding = Insets(0.0, 0.0, 2.0, cachedCountdownLeftOffset)
                }
                countdownBar.isVisible = true
                countdownBar.isManaged = true
                val step = resolvedCountdown
                if (step != lastCountdownStep) {
                    countdownNumText.text = step.toString()
                    lastCountdownStep = step
                }
            } else {
                lastCountdownStep = 0
                countdownBar.isVisible = false
                countdownBar.isManaged = false
            }

            if (lyricsVBox.spacing != cachedLyricsVBoxSpacing) {
                lyricsVBox.spacing = cachedLyricsVBoxSpacing
            }
            if (hasScrim) {
                if (lastLyricsVBoxHasScrim != true) {
                    lastLyricsVBoxHasScrim = true
                    lyricsVBox.padding = Insets(12.0, 28.0, 12.0, 28.0)
                }
                val alphaStr = String.format(java.util.Locale.US, "%.2f", scrimAlpha)
                val newStyle = "-fx-background-color: rgba(8, 11, 18, $alphaStr); -fx-background-radius: 18;"
                if (newStyle != lastLyricsVBoxStyle) {
                    lastLyricsVBoxStyle = newStyle
                    lyricsVBox.style = newStyle
                }
            } else {
                if (lastLyricsVBoxHasScrim != false) {
                    lastLyricsVBoxHasScrim = false
                    lyricsVBox.padding = Insets.EMPTY
                }
                val newStyle = "-fx-background-color: transparent;"
                if (newStyle != lastLyricsVBoxStyle) {
                    lastLyricsVBoxStyle = newStyle
                    lyricsVBox.style = newStyle
                }
            }

            renderLyricSlot(
                slot = slot1,
                line = slot1Line,
                displayText = slot1Text,
                isActive = slot1Active,
                lineIndex = slot1Index,
                allLines = lines,
                fontPx = slot1FontPx,
                baseFontPx = cachedFontPx,
                posMs = livePosMs,
                settings = settings
            )
            renderLyricSlot(
                slot = slot2,
                line = slot2Line,
                displayText = slot2Text,
                isActive = slot2Active,
                lineIndex = slot2Index,
                allLines = lines,
                fontPx = slot2FontPx,
                baseFontPx = cachedFontPx,
                posMs = livePosMs,
                settings = settings
            )
        }

        private fun prebakeUpcomingLines(
            allLines: List<DesktopLyricLine>,
            fromIndex: Int,
            baseFontPx: Double,
            settings: DesktopStageSettings,
            preset: LyricStylePreset,
            glowIntensity: Double,
            dpiScale: Double,
            posMs: Long
        ) {
            if (allLines.isEmpty()) return
            val maxLookahead = minOf(allLines.lastIndex, fromIndex + 3)
            for (idx in (fromIndex + 1)..maxLookahead) {
                if (idx !in allLines.indices) continue
                val raw = allLines[idx].text.takeIf { it.isNotBlank() } ?: continue
                val formatted = LyricSentenceCaseFormatter.formatText(raw)
                val activeHex = if (settings.isDuetBattleEnabled) {
                    when (DuetTurnResolver.resolveTurn(allLines, idx, posMs)) {
                        DuetSingerTurn.PLAYER_1 -> "#00F5FF"
                        DuetSingerTurn.PLAYER_2 -> "#FF1744"
                        DuetSingerTurn.BOTH -> "#FFD700"
                    }
                } else {
                    settings.resolvedHighlightColorHex
                }
                val activePx = baseFontPx.coerceAtLeast(20.0)
                val kActive = buildBakeKey(formatted, activePx, settings, preset, glowIntensity, activeHex, dpiScale)
                requestBakeAsync(kActive, formatted, settings, activePx, preset, glowIntensity, activeHex, dpiScale)
                val nextPx = (baseFontPx * 0.84).coerceAtLeast(20.0)
                val kNext = buildBakeKey(formatted, nextPx, settings, preset, glowIntensity, activeHex, dpiScale)
                requestBakeAsync(kNext, formatted, settings, nextPx, preset, glowIntensity, activeHex, dpiScale)
            }
        }

        private fun renderLyricSlot(
            slot: LyricSlotNodes,
            line: DesktopLyricLine?,
            displayText: String,
            isActive: Boolean,
            lineIndex: Int,
            allLines: List<DesktopLyricLine>,
            fontPx: Double,
            baseFontPx: Double,
            posMs: Long,
            settings: DesktopStageSettings
        ) {
            val lineKey = "${line?.timestampMs ?: -1L}|$displayText"
            if (slot.lastLineKey != lineKey) {
                slot.lastLineKey = lineKey
                slot.container.opacity = 1.0
            }

            if (displayText.isBlank()) {
                val emptyH = (fontPx * 1.4).coerceAtLeast(24.0)
                val emptyKey = "EMPTY|${emptyH.toInt()}"
                if (slot.lastContainerKey != emptyKey) {
                    slot.lastContainerKey = emptyKey
                    slot.container.prefSize(1.0, emptyH)
                }
                if (slot.unsungView.isVisible) slot.unsungView.isVisible = false
                if (slot.activeSweepView.isVisible) slot.activeSweepView.isVisible = false
                slot.lastStaticRenderKey = ""
                slot.lastFillState = 0
                return
            }

            val preset = settings.resolvedStylePreset
            val glowIntensity = settings.lyricOutlineGlowIntensity.toDouble().coerceIn(0.0, 2.0)
            val activeHex = if (settings.isDuetBattleEnabled) {
                val turn = if (allLines.isNotEmpty() && lineIndex in allLines.indices) {
                    DuetTurnResolver.resolveTurn(allLines, lineIndex, posMs)
                } else {
                    DuetSingerTurn.PLAYER_1
                }
                when (turn) {
                    DuetSingerTurn.PLAYER_1 -> "#00F5FF"
                    DuetSingerTurn.PLAYER_2 -> "#FF1744"
                    DuetSingerTurn.BOTH -> "#FFD700"
                }
            } else {
                settings.resolvedHighlightColorHex
            }

            val dpiScale = (fxStage?.renderScaleX ?: 1.0).coerceIn(1.0, 2.0)
            val bakeKey = buildBakeKey(displayText, fontPx, settings, preset, glowIntensity, activeHex, dpiScale)
            val baked = synchronized(bakedCacheLock) { bakedLineCache[bakeKey] }
            if (baked == null) {
                requestBakeAsync(bakeKey, displayText, settings, fontPx, preset, glowIntensity, activeHex, dpiScale)
                if (slot.unsungView.isVisible) slot.unsungView.isVisible = false
                if (slot.activeSweepView.isVisible) slot.activeSweepView.isVisible = false
                slot.lastStaticRenderKey = ""
                slot.lastFillState = -1
                if (isActive) {
                    prebakeUpcomingLines(allLines, lineIndex, baseFontPx, settings, preset, glowIntensity, dpiScale, posMs)
                }
                return
            }

            if (slot.lastStaticRenderKey != bakeKey) {
                slot.lastStaticRenderKey = bakeKey
                slot.lastFillState = -1
                slot.lastAppliedClipW = -1.0

                val containerKey = "${baked.logicalWidth.toInt()}x${baked.logicalHeight.toInt()}"
                if (slot.lastContainerKey != containerKey) {
                    slot.lastContainerKey = containerKey
                    slot.container.prefSize(baked.logicalWidth, baked.logicalHeight)
                }
                slot.unsungView.apply {
                    image = baked.unsungImage
                    viewport = null
                    fitWidth = baked.logicalWidth
                    fitHeight = baked.logicalHeight
                    isVisible = true
                }
                slot.activeSweepView.apply {
                    image = baked.activeImage
                    fitHeight = baked.logicalHeight
                }
                if (isActive) {
                    prebakeUpcomingLines(allLines, lineIndex, baseFontPx, settings, preset, glowIntensity, dpiScale, posMs)
                }
            }

            if (!isActive || line == null) {
                if (slot.lastFillState != 0) {
                    slot.lastFillState = 0
                    slot.lastAppliedClipW = 0.0
                    slot.activeSweepView.isVisible = false
                }
                return
            }

            val effectivePosMs = posMs + VOCAL_ATTACK_LEAD_MS + settings.lyricSyncOffsetMs
            val charProg = computeCharProgress(line, displayText, effectivePosMs)
            val frac = computePixelSweepFraction(charProg, baked.cumulativeWidths)
            val imgPxW = baked.activeImage.width
            val imgPxH = baked.activeImage.height

            when {
                frac <= 0.001 -> {
                    if (slot.lastFillState != 0) {
                        slot.lastFillState = 0
                        slot.lastAppliedClipW = 0.0
                        slot.activeSweepView.isVisible = false
                    }
                }
                frac >= 0.999 -> {
                    if (slot.lastFillState != 2) {
                        slot.lastFillState = 2
                        slot.lastAppliedClipW = baked.logicalWidth
                        slot.activeSweepView.viewport = Rectangle2D(0.0, 0.0, imgPxW, imgPxH)
                        slot.activeSweepView.fitWidth = baked.logicalWidth
                        slot.activeSweepView.fitHeight = baked.logicalHeight
                        slot.activeSweepView.isVisible = true
                    }
                }
                else -> {
                    val targetLogicalW = (baked.padX + (frac * baked.textSpanW)).coerceIn(0.0, baked.logicalWidth)
                    if (slot.lastFillState != 1 || kotlin.math.abs(targetLogicalW - slot.lastAppliedClipW) >= 1.0) {
                        slot.lastFillState = 1
                        slot.lastAppliedClipW = targetLogicalW
                        val srcW = (targetLogicalW * baked.dpiScale).coerceIn(1.0, imgPxW)
                        slot.activeSweepView.viewport = Rectangle2D(0.0, 0.0, srcW, imgPxH)
                        slot.activeSweepView.fitWidth = targetLogicalW
                        slot.activeSweepView.fitHeight = baked.logicalHeight
                        if (!slot.activeSweepView.isVisible) {
                            slot.activeSweepView.isVisible = true
                        }
                    }
                }
            }
        }
    }

    inner class StageCanvas : JPanel() {
        private var bgHue = 0.6f
        private var smoothedRibbonCenterNote = -1f
        private var smoothedSingerOrbNote = -1f
        private var lastObservedRibbonSongNum = -1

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
                val topRightLeftEdge = drawTopRightStatusPills(g2, w, state)
                drawTopFloatingControls(g2, w, h, state, topRightLeftEdge)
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

            // 4. REAL-TIME VOCAL PITCH & ACCURACY GUIDE (If enabled in settings)
            if (!state.isScoreVisible && state.isPlaying && stageSettings.isPitchGuideEnabled) {
                drawLivePitchGuide(g2, w, h)
            }

            // 5. 2-LINE SWEEPING LYRICS (Fallback Swing rendering when JavaFX is unavailable)
            if (!fxToolkitReady && state.isPlaying && !state.isScoreVisible) {
                drawLyrics(g2, w, h, state)
                // 6. PRE-LYRIC COUNTDOWN drawn after & above the first lyric line so it is never obscured
                if (stageSettings.isCountdownEnabled && state.countdownRemaining in 1..3) {
                    drawCountdown(g2, w, h, state.countdownRemaining)
                }
            }

            // 6b. SWING FALLBACK STAGE BANNERS, REACTIONS, DARE BADGE, BATTLE BAR & GREETING MARQUEE
            if (!fxToolkitReady) {
                drawBattleAndDareSwing(g2, w, state)
                drawStageIntroAndUpNextSwing(g2, w, h, state)
                drawLiveReactionsSwing(g2, w, h)
                drawGreetingMarqueeSwing(g2, w, h)
            }

            // 7. CELEBRATORY ARCADE SCORE CARD (Always includes Crowd Rating badge when voted)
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

            // 13. SONG ROULETTE / MYSTERY WHEEL MODAL
            if (rouletteController.isOpen) {
                rouletteRenderer.draw(g2, w, h, rouletteController, state.isPlaying)
            }

            // 14. FULL LYRICS PREVIEW & CLICK-TO-SEEK MODAL
            if (isLyricsPreviewModalOpen) {
                drawLyricsPreviewDialog(g2, w, h, state)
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
                val pText = "${song.title} - ${song.artist}"
                val pw = fmp.stringWidth(pText)
                val px = ((w - pw) / 2).toInt()
                val py = counterY + 38
                drawOutlinedText(g2, pText, px, py, Color.WHITE, Color.BLACK)

                val hintFont = Font("Segoe UI", Font.BOLD, 14)
                g2.font = hintFont
                val fmh = g2.fontMetrics
                val hText = "Press ENTER or PLAY on Keypad to Sing!"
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
        private fun drawTopFloatingControls(
            g2: Graphics2D,
            w: Int,
            h: Int,
            state: DesktopMidiPlayer.State,
            topRightLeftEdge: Float = w - 530f
        ) {
            // Circle 1: [ Keypad Dialpad ] (Top-Left, 3D Raised Bevel Circle, matches APK TopHeaderCircleButton)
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

            // Circle 2: [ QR Code Remote ] (Top-Left, 3D Raised Bevel Circle, matches APK TopHeaderCircleButton)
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

            // Circle 3: [ Hall of Fame ] (Top-Left 3D Button)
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

            // Circle 4: [ Song Roulette / Mystery Wheel ] (Top-Left 3D Button)
            rouletteCircleBounds = Rectangle(176, 16, 42, 42)
            draw3DCircleButton(
                g2, 176f, 16f, 42f,
                topColor = Color(0x2A, 0x3D, 0x5E),
                bottomColor = Color(0x11, 0x1A, 0x2C),
                rimColor = if (rouletteController.isOpen) Color(0xFF, 0xE6, 0x00) else Color(0xE0, 0x40, 0xFB),
                isPressed = rouletteController.isOpen
            ) { cx, cy ->
                val tint = if (rouletteController.isOpen) Color(0xFF, 0xE6, 0x00) else Color(0xE0, 0x40, 0xFB)
                DesktopIcons.drawRouletteWheelIcon(g2, cx, cy, 22f, tint)
            }

            // Current Playing Song Marquee Pill (If song is active — click to open Full Lyrics Preview)
            if (state.isPlaying) {
                val song = state.currentSong
                val title = song?.title ?: "BOS-SING ARCADIA KARAOKE"
                val artist = song?.artist ?: ""
                val numStr = if (song != null) String.format("%06d", song.songNumber) else ""

                val pillX = 230f
                val pillY = 16f
                val maxAllowedW = (topRightLeftEdge - 12f - pillX).coerceAtLeast(160f)
                val pillW = maxAllowedW.coerceAtMost(480f)
                val pillH = 46f
                nowPlayingPillBounds = Rectangle(pillX.toInt(), pillY.toInt(), pillW.toInt(), pillH.toInt())

                // 3D Glass Pill Container
                g2.color = Color(0, 0, 0, 100)
                g2.fill(RoundRectangle2D.Float(pillX, pillY + 2f, pillW, pillH, 22f, 22f))
                g2.paint = GradientPaint(pillX, pillY, Color(0x1F, 0x2A, 0x40, 220), pillX, pillY + pillH, Color(0x0D, 0x14, 0x24, 240))
                g2.fill(RoundRectangle2D.Float(pillX, pillY, pillW, pillH, 22f, 22f))
                g2.color = if (isLyricsPreviewModalOpen) Color(0xFF, 0xE6, 0x00) else Color(0x00, 0xBF, 0xFF)
                g2.stroke = BasicStroke(1.8f)
                g2.draw(RoundRectangle2D.Float(pillX, pillY, pillW, pillH, 22f, 22f))

                g2.font = Font("Segoe UI", Font.BOLD, 15)
                g2.color = Color(0x00, 0xF5, 0xA0)
                val numW = g2.fontMetrics.stringWidth("[$numStr] ")
                g2.drawString("[$numStr] ", pillX + 16, pillY + 29)

                g2.color = Color.WHITE
                val fullTitle = "$title - $artist"
                val clipped = if (g2.fontMetrics.stringWidth(fullTitle) > pillW - numW - 28) fullTitle.take(30) + "..." else fullTitle
                g2.drawString(clipped, pillX + 16 + numW, pillY + 29)
            } else {
                nowPlayingPillBounds = null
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
            val cardW = 360f
            val cardH = 478f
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
            val iconX = cardX + 28f
            val iconY = cardY + 28f
            drawQrIcon(g2, iconX, iconY, Color(0x00, 0xF5, 0xFF))

            g2.font = Font("Segoe UI", Font.BOLD, 18)
            g2.color = Color.WHITE
            g2.drawString("Scan with Phone", cardX + 50f, cardY + 34f)

            val isServerLive = server?.isRunning?.get() == true
            val statusTxt = if (isServerLive) "ONLINE" else "OFFLINE"
            val statusClr = if (isServerLive) Color(0x00, 0xE6, 0x76) else Color(0xFF, 0x52, 0x52)
            g2.font = Font("Segoe UI", Font.BOLD, 10)
            g2.color = statusClr
            g2.drawString(statusTxt, cardX + cardW - 92f, cardY + 32f)

            // Close button [ ✕ ]
            val closeX = cardX + cardW - 38f
            val closeY = cardY + 16f
            qrCloseBounds = Rectangle(closeX.toInt(), closeY.toInt(), 24, 24)
            draw3DCircleButton(g2, closeX, closeY, 24f, Color(0xEF, 0x53, 0x50), Color(0xC6, 0x28, 0x28), Color(0xFF, 0x8A, 0x80)) { cx, cy ->
                DesktopIcons.drawCloseIcon(g2, cx, cy, 6f, Color.WHITE)
            }

            // High-contrast QR Code Image
            val url = server?.serverUrl ?: "http://127.0.0.1:8080"
            val fullQrUrl = if (url.contains("?")) "$url&qr=1" else "$url/?qr=1"
            val qrImg = getOrCreateQrCodeImage(fullQrUrl, size = 200)

            val qrCardX = cardX + (cardW - 216f) / 2f
            val qrCardY = cardY + 54f
            g2.color = Color.WHITE
            g2.fill(RoundRectangle2D.Float(qrCardX, qrCardY, 216f, 216f, 16f, 16f))
            if (qrImg != null) {
                g2.drawImage(qrImg, (qrCardX + 8).toInt(), (qrCardY + 8).toInt(), 200, 200, null)
            }

            // IP Address Badge & Active Adapter Subtitle
            val badgeY = qrCardY + 234f
            g2.font = Font("Courier New", Font.BOLD, 15)
            g2.color = if (isServerLive) Color(0x00, 0xF5, 0xA0) else Color(0xFF, 0x8A, 0x80)
            val urlW = g2.fontMetrics.stringWidth(url)
            g2.drawString(url, cardX + (cardW - urlW) / 2f, badgeY)

            val adapterCount = server?.getAvailableLanCandidates()?.size ?: 0
            val adapterName = server?.getActiveAdapterLabel()?.take(36) ?: "Server Not Started"
            val adapterLine = if (adapterCount > 1) "$adapterName ($adapterCount NICs)" else adapterName
            g2.font = Font("Segoe UI", Font.BOLD, 11)
            g2.color = Color(0x00, 0xE5, 0xFF)
            val adW = g2.fontMetrics.stringWidth(adapterLine)
            g2.drawString(adapterLine, cardX + (cardW - adW) / 2f, badgeY + 18f)

            // Instructions
            g2.font = Font("Segoe UI", Font.PLAIN, 11)
            g2.color = Color(180, 195, 215)
            val inst1 = if (isServerLive) {
                "Same Wi-Fi required • Allow TCP 8080 in Firewall"
            } else {
                "HTTP server offline — check if port 8080 is blocked"
            }
            val w1 = g2.fontMetrics.stringWidth(inst1)
            g2.drawString(inst1, cardX + (cardW - w1) / 2f, badgeY + 36f)

            // Row of 3 Quick Action Buttons: [ Switch/Refresh IP ] [ Copy URL ] [ Open Browser ]
            val actY = badgeY + 48f
            val actH = 30f
            val actW = 102f
            val gap = 8f
            val startX = cardX + (cardW - (actW * 3 + gap * 2)) / 2f

            val switchLabel = if (adapterCount > 1) "Switch IP" else "Refresh IP"
            qrSwitchIpBounds = Rectangle(startX.toInt(), actY.toInt(), actW.toInt(), actH.toInt())
            draw3DButton(
                g2, text = switchLabel, x = startX, y = actY, w = actW, h = actH,
                topColor = Color(0x28, 0x38, 0x54), bottomColor = Color(0x14, 0x1E, 0x30),
                rimColor = Color(0xFF, 0xD7, 0x00), textColor = Color(0xFF, 0xD7, 0x00),
                fontSize = 11, cornerRadius = 7f
            )

            val copyX = startX + actW + gap
            qrCopyBounds = Rectangle(copyX.toInt(), actY.toInt(), actW.toInt(), actH.toInt())
            draw3DButton(
                g2, text = "Copy URL", x = copyX, y = actY, w = actW, h = actH,
                topColor = Color(0x28, 0x38, 0x54), bottomColor = Color(0x14, 0x1E, 0x30),
                rimColor = Color(0x00, 0xF5, 0xA0), textColor = Color(0x00, 0xF5, 0xA0),
                fontSize = 11, cornerRadius = 7f
            )

            val openX = copyX + actW + gap
            qrOpenBrowserBounds = Rectangle(openX.toInt(), actY.toInt(), actW.toInt(), actH.toInt())
            draw3DButton(
                g2, text = "Open PC", x = openX, y = actY, w = actW, h = actH,
                topColor = Color(0x1E, 0x88, 0xE5), bottomColor = Color(0x0D, 0x47, 0xA1),
                rimColor = Color(0x64, 0xB5, 0xF6), textColor = Color.WHITE,
                fontSize = 11, cornerRadius = 7f
            )

            // [ Done ] Button at Bottom
            val doneW = 124f
            val doneH = 34f
            val doneX = cardX + (cardW - doneW) / 2f
            val doneY = cardY + cardH - 46f
            qrDoneBounds = Rectangle(doneX.toInt(), doneY.toInt(), doneW.toInt(), doneH.toInt())

            draw3DButton(
                g2, text = "Done", x = doneX, y = doneY, w = doneW, h = doneH,
                topColor = Color(0x00, 0xAC, 0xC1), bottomColor = Color(0x00, 0x60, 0x64),
                rimColor = Color(0x00, 0xF5, 0xFF), fontSize = 13, cornerRadius = 8f
            )
        }

        private fun drawTopRightStatusPills(g2: Graphics2D, w: Int, state: DesktopMidiPlayer.State): Float {
            val pillSpacing = 8f
            val pillY = 16f
            val pillH = 46f

            // 1. Rightmost: MIC / Score Badge
            val micPillW = 200f
            val micPillX = w - 24f - micPillW
            drawLiveMicAndScoreBadge(g2, micPillX, pillY, micPillW, pillH)

            // 2. Middle: FREEPLAY / Coin Credits Badge
            val credits = state.coinCredits
            val isBlinking = (System.currentTimeMillis() / 500) % 2 == 0L
            val badgeText = if (!state.isCoinMode) {
                "FREEPLAY MODE"
            } else if (credits > 0) {
                "CREDITS: ${String.format("%02d", credits)}"
            } else {
                if (isBlinking) "INSERT COIN" else "0 CREDITS"
            }
            g2.font = Font("Segoe UI", Font.BOLD, 12)
            val coinTextW = g2.fontMetrics.stringWidth(badgeText)
            val coinPillW = maxOf(160f, coinTextW + 32f)
            val coinPillX = micPillX - pillSpacing - coinPillW
            drawCoinCreditsBadge(g2, coinPillX, pillY, coinPillW, pillH, state, badgeText, isBlinking)

            // 3. Leftmost of top-right pills: Scoring Difficulty Badge
            val difficulty = stageSettings.scoringDifficulty
            val (label, starCount) = when (difficulty) {
                "EASY" -> "EASY" to 1
                "HARD" -> "HARD" to 3
                else -> "NORMAL" to 2
            }
            val diffTextW = g2.fontMetrics.stringWidth(label)
            val starSize = 10f
            val starGap = 2f
            val starsW = (starCount * starSize) + ((starCount - 1) * starGap)
            val iconTextGap = 6f
            val diffContentW = starsW + iconTextGap + diffTextW
            val diffPillW = maxOf(108f, diffContentW + 24f)
            val diffPillX = coinPillX - pillSpacing - diffPillW
            drawDifficultyBadge(g2, diffPillX, pillY, diffPillW, pillH, difficulty, label, starCount, starSize, starGap, iconTextGap)

            return DesktopStageAudioExtrasDrawer.drawRecStatusPill(
                g2 = g2,
                rightAnchorX = diffPillX,
                pillY = pillY,
                pillH = pillH,
                recorder = midiPlayer.performanceRecorder
            )
        }

        private fun drawDifficultyBadge(
            g2: Graphics2D,
            pillX: Float,
            pillY: Float,
            pillW: Float,
            pillH: Float,
            difficulty: String,
            label: String,
            starCount: Int,
            starSize: Float,
            starGap: Float,
            iconTextGap: Float
        ) {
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

            g2.color = Color(0, 0, 0, 100)
            g2.fill(RoundRectangle2D.Float(pillX, pillY + 2f, pillW, pillH, 22f, 22f))
            g2.paint = GradientPaint(pillX, pillY, pillTop, pillX, pillY + pillH, pillBot)
            g2.fill(RoundRectangle2D.Float(pillX, pillY, pillW, pillH, 22f, 22f))
            g2.color = textClr
            g2.stroke = BasicStroke(1.8f)
            g2.draw(RoundRectangle2D.Float(pillX, pillY, pillW, pillH, 22f, 22f))

            g2.font = Font("Segoe UI", Font.BOLD, 12)
            val tw = g2.fontMetrics.stringWidth(label)
            val starsW = (starCount * starSize) + ((starCount - 1) * starGap)
            val totalW = starsW + iconTextGap + tw
            val startX = pillX + (pillW - totalW) / 2f
            val centerY = pillY + pillH / 2f

            for (i in 0 until starCount) {
                val cx = startX + (i * (starSize + starGap)) + (starSize / 2f)
                DesktopIcons.drawStarIcon(g2, cx, centerY - 0.5f, starSize, textClr)
            }

            g2.color = textClr
            g2.drawString(label, startX + starsW + iconTextGap, pillY + 28f)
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

            // Header: HALL OF FAME LEADERBOARD
            g2.font = Font("Segoe UI", Font.BOLD, 20)
            drawOutlinedText(g2, "HALL OF FAME LEADERBOARD", (cardX + 24f).toInt(), (cardY + 38f).toInt(), Color(255, 215, 0), Color.BLACK)

            // Close button [ ✕ ]
            val closeX = cardX + cardW - 38f
            val closeY = cardY + 16f
            hallOfFameCloseBounds = Rectangle(closeX.toInt(), closeY.toInt(), 24, 24)
            draw3DCircleButton(g2, closeX, closeY, 24f, Color(0xEF, 0x53, 0x50), Color(0xC6, 0x28, 0x28), Color(0xFF, 0x8A, 0x80)) { cx, cy ->
                DesktopIcons.drawCloseIcon(g2, cx, cy, 6f, Color.WHITE)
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
                val emptyStr = "No Hall of Fame records yet! Sing a song to rank #1!"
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
                        1 -> Quadruple("#1", Color(255, 215, 0, 220), Color(255, 143, 0, 240), Color(255, 235, 130))
                        2 -> Quadruple("#2", Color(207, 216, 220, 220), Color(144, 164, 174, 240), Color(245, 245, 245))
                        3 -> Quadruple("#3", Color(255, 171, 64, 220), Color(230, 81, 0, 240), Color(255, 209, 128))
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

        private fun drawLyricsPreviewDialog(g2: Graphics2D, w: Int, h: Int, state: DesktopMidiPlayer.State) {
            val cardW = (w * 0.62f).coerceIn(460f, 680f)
            val cardH = (h * 0.78f).coerceIn(380f, 580f)
            val cardX = (w - cardW) / 2f
            val cardY = (h - cardH) / 2f
            lyricsPreviewModalBounds = Rectangle(cardX.toInt(), cardY.toInt(), cardW.toInt(), cardH.toInt())
            lyricsPreviewLineBounds.clear()

            // Dark backdrop scrim
            g2.color = Color(0, 0, 0, 185)
            g2.fillRect(0, 0, w, h)

            // Rounded Neon Console Dialog
            g2.color = Color(10, 15, 28, 252)
            g2.fill(RoundRectangle2D.Float(cardX, cardY, cardW, cardH, 22f, 22f))
            g2.color = Color(0x00, 0xF5, 0xFF)
            g2.stroke = BasicStroke(2.2f)
            g2.draw(RoundRectangle2D.Float(cardX, cardY, cardW, cardH, 22f, 22f))

            // Header Title + Source Badge
            val song = state.currentSong
            val headerTitle = if (song != null) "LYRICS PREVIEW: ${song.title.take(28)}" else "FULL LYRICS PREVIEW"
            g2.font = Font("Segoe UI", Font.BOLD, 17)
            drawOutlinedText(g2, headerTitle, (cardX + 22f).toInt(), (cardY + 32f).toInt(), Color(0x00, 0xF5, 0xFF), Color.BLACK)

            val sourceTag = when (state.lyricsData.source) {
                com.example.midikaraokeplayer.desktop.model.DesktopLyricsSource.EXTERNAL_LRC -> "SOURCE: EXTERNAL .LRC | CLICK A LINE TO SEEK"
                com.example.midikaraokeplayer.desktop.model.DesktopLyricsSource.EMBEDDED_MIDI -> "SOURCE: EMBEDDED MIDI | CLICK A LINE TO SEEK"
                else -> "CLICK A LINE TO SEEK | ESC OR X TO CLOSE"
            }
            g2.font = Font("Segoe UI", Font.BOLD, 10)
            g2.color = Color(0x00, 0xF5, 0xA0)
            g2.drawString(sourceTag, cardX + 22f, cardY + 50f)

            // Close Button
            val closeX = cardX + cardW - 38f
            val closeY = cardY + 14f
            lyricsPreviewCloseBounds = Rectangle(closeX.toInt(), closeY.toInt(), 24, 24)
            draw3DCircleButton(g2, closeX, closeY, 24f, Color(0xEF, 0x53, 0x50), Color(0xC6, 0x28, 0x28), Color(0xFF, 0x8A, 0x80)) { cx, cy ->
                DesktopIcons.drawCloseIcon(g2, cx, cy, 6f, Color.WHITE)
            }

            val lines = state.lyricsData.lines
            val listTop = cardY + 62f
            val listH = cardH - 80f
            if (lines.isEmpty()) {
                g2.font = Font("Segoe UI", Font.BOLD, 14)
                g2.color = Color(150, 168, 195)
                val emptyMsg = "No timed lyrics loaded for this track yet."
                val ew = g2.fontMetrics.stringWidth(emptyMsg)
                g2.drawString(emptyMsg, cardX + (cardW - ew) / 2f, cardY + cardH / 2f)
                return
            }

            val livePosMs = if (state.isPlaying) {
                DesktopAudioEngine.getPlaybackPositionMs(state.currentPositionMs)
            } else {
                state.currentPositionMs
            }
            val activeLine = state.lyricsData.getActiveAndNextLines(livePosMs).first

            val rowH = 38f
            val maxVisible = (listH / rowH).toInt().coerceAtLeast(1)
            val maxScroll = (lines.size - maxVisible).coerceAtLeast(0)
            lyricsPreviewScrollOffset = lyricsPreviewScrollOffset.coerceIn(0, maxScroll)

            val visible = lines.drop(lyricsPreviewScrollOffset).take(maxVisible)
            for (i in visible.indices) {
                val line = visible[i]
                val ry = listTop + (i * rowH)
                val rx = cardX + 16f
                val rw = cardW - 32f
                val rh = rowH - 5f
                val isCurrent = (activeLine != null && line.timestampMs == activeLine.timestampMs && line.text == activeLine.text)

                g2.color = if (isCurrent) Color(0x00, 0x60, 0x64, 220) else Color(18, 26, 44, 225)
                g2.fill(RoundRectangle2D.Float(rx, ry, rw, rh, 8f, 8f))
                g2.color = if (isCurrent) Color(0x00, 0xF5, 0xFF) else Color(40, 56, 82)
                g2.stroke = BasicStroke(if (isCurrent) 1.6f else 1f)
                g2.draw(RoundRectangle2D.Float(rx, ry, rw, rh, 8f, 8f))

                val secs = (line.timestampMs / 1000L).toInt().coerceAtLeast(0)
                val tsLabel = String.format("%02d:%02d", secs / 60, secs % 60)
                g2.font = Font("Courier New", Font.BOLD, 12)
                g2.color = if (isCurrent) Color(0xFF, 0xE6, 0x00) else Color(0x00, 0xF5, 0xA0)
                g2.drawString(tsLabel, rx + 12f, ry + 21f)

                val formattedText = LyricSentenceCaseFormatter.formatText(line.text).ifBlank { "~ ~ ~" }
                g2.font = Font("Segoe UI", if (isCurrent) Font.BOLD else Font.PLAIN, 13)
                g2.color = if (isCurrent) Color.WHITE else Color(210, 224, 242)
                val maxChars = ((rw - 92f) / 7.5f).toInt().coerceAtLeast(24)
                val clipped = if (formattedText.length > maxChars) formattedText.take(maxChars - 3) + "..." else formattedText
                g2.drawString(clipped, rx + 68f, ry + 21f)

                lyricsPreviewLineBounds.add(Rectangle(rx.toInt(), ry.toInt(), rw.toInt(), rh.toInt()) to line.timestampMs)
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
            val nextStr = if (nextSong != null) " | Next: #${String.format("%06d", nextSong.number)} ${nextSong.title.take(14)}" else ""
            val label = "$title - $artist$keyStr$nextStr"

            g2.font = Font("Segoe UI", Font.BOLD, 13)
            val strW = g2.fontMetrics.stringWidth(label)
            val iconSize = 14f
            val pillW = (strW + 48f).coerceIn(240f, 560f)
            val pillH = 36f
            val pillX = w - pillW - 24f
            val pillY = 16f

            g2.color = Color(8, 11, 18, 190)
            g2.fill(RoundRectangle2D.Float(pillX, pillY, pillW, pillH, 18f, 18f))
            g2.color = Color(0x00, 0xBF, 0xFF, 180)
            g2.stroke = BasicStroke(1.5f)
            g2.draw(RoundRectangle2D.Float(pillX, pillY, pillW, pillH, 18f, 18f))

            DesktopIcons.drawMusicNoteIcon(g2, pillX + 12f, pillY + 11f, iconSize, Color(0xFF, 0xD7, 0x00))
            g2.color = Color(0xFF, 0xD7, 0x00)
            val clipped = if (g2.fontMetrics.stringWidth(label) > pillW - 44) label.take(45) + "..." else label
            g2.drawString(clipped, pillX + 32f, pillY + 23f)

            g2.composite = oldComp
        }

        private fun drawCoinCreditsBadge(
            g2: Graphics2D,
            pillX: Float,
            pillY: Float,
            pillW: Float,
            pillH: Float,
            state: DesktopMidiPlayer.State,
            badgeText: String,
            isBlinking: Boolean
        ) {
            val credits = state.coinCredits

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
            val isPlayBanner = text.startsWith("▶ ")
            val cleanText = text
                .removePrefix("▶ ")
                .removePrefix("⚠️ ")
                .replace("—", "-")
                .trim()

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
            val tw = g2.fontMetrics.stringWidth(cleanText)
            val iconSize = if (isPlayBanner) 14f else 0f
            val gap = if (isPlayBanner) 8f else 0f
            val totalW = iconSize + gap + tw
            val startX = bannerX + (bannerW - totalW) / 2f
            val ty = bannerY + 31f
            if (isPlayBanner) {
                DesktopIcons.drawPlayIcon(g2, startX, bannerY + (bannerH - iconSize) / 2f, iconSize, Color(0x00, 0xF5, 0xA0))
            }
            drawOutlinedText(g2, cleanText, (startX + iconSize + gap).toInt(), ty.toInt(), Color(0xFF, 0xD7, 0x00), Color(0x33, 0x1A, 0x00))
        }

        private fun drawLiveMicAndScoreBadge(
            g2: Graphics2D,
            pillX: Float,
            pillY: Float,
            pillW: Float,
            pillH: Float
        ) {
            val scoreState = midiPlayer.pitchScorer.scoreState.value

            g2.color = Color(0, 0, 0, 100)
            g2.fill(RoundRectangle2D.Float(pillX, pillY + 2f, pillW, pillH, 22f, 22f))
            g2.paint = GradientPaint(pillX, pillY, Color(0x1F, 0x2A, 0x40, 220), pillX, pillY + pillH, Color(0x0D, 0x14, 0x24, 240))
            g2.fill(RoundRectangle2D.Float(pillX, pillY, pillW, pillH, 22f, 22f))
            g2.color = if (scoreState.isMicEnabled) Color(0x00, 0xF5, 0xA0) else Color(0x54, 0x6E, 0x7A)
            g2.stroke = BasicStroke(2f)
            g2.draw(RoundRectangle2D.Float(pillX, pillY, pillW, pillH, 22f, 22f))

            if (scoreState.isMicEnabled) {
                val micColor = Color(0x00, 0xF5, 0xA0)
                DesktopIcons.drawMicIcon(g2, pillX + 12f, pillY + 15f, 15f, micColor)

                g2.font = Font("Segoe UI", Font.BOLD, 13)
                g2.color = micColor
                g2.drawString("MIC", pillX + 34f, pillY + 28f)

                val vuX = pillX + 70f
                val vuY = pillY + 16f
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
                g2.drawString(scoreStr, pillX + 145f, pillY + 29f)
            } else {
                val offColor = Color(0x8F, 0x9C, 0xAE)
                g2.font = Font("Segoe UI", Font.BOLD, 12)
                val offText = "MIC OFF"
                val tw = g2.fontMetrics.stringWidth(offText)
                val iconSize = 14f
                val gap = 7f
                val totalW = iconSize + gap + tw
                val startX = pillX + (pillW - totalW) / 2f

                DesktopIcons.drawMicIcon(g2, startX, pillY + 15f, iconSize, offColor)
                g2.color = offColor
                g2.drawString(offText, startX + iconSize + gap, pillY + 28f)
            }
        }

        private fun drawLivePitchRibbon(g2: Graphics2D, w: Int, h: Int) {
            val state = midiPlayer.playbackState.value
            val scoreState = midiPlayer.pitchScorer.scoreState.value
            val lyricsData = state.lyricsData
            val livePosMs = if (state.isPlaying) {
                DesktopAudioEngine.getPlaybackPositionMs(state.currentPositionMs)
            } else {
                state.currentPositionMs
            }
            val keyTranspose = state.currentKey

            val songNum = state.currentSong?.songNumber ?: -1
            if (songNum != lastObservedRibbonSongNum) {
                lastObservedRibbonSongNum = songNum
                smoothedRibbonCenterNote = -1f
                smoothedSingerOrbNote = -1f
            }

            // Avoid colliding with Intro Banner, Duet Battle HUD, Up Next Banner, or Arcade HUD Toast
            val firstLyricMs = lyricsData.lines.firstOrNull()?.timestampMs ?: Long.MAX_VALUE
            val introVisible = DesktopSongIntroTimingHelper.shouldShowIntro(
                isSongActive = state.isPlaying && state.currentSong != null && !state.isScoreVisible,
                currentPositionMs = livePosMs,
                cutoffMs = DesktopSongIntroTimingHelper.calculateCutoffMs(firstLyricMs)
            )
            val duet = midiPlayer.scoreEngine.duetBattleState.value
            val duetVisible = (stageSettings.isDuetBattleEnabled || duet.isTrackBattleOverride) &&
                duet.isEnabled && !state.isScoreVisible
            val nextQueued = server?.reservationQueue?.firstOrNull()
            val upNextVisible = DesktopUpNextHelper.shouldShowUpNext(
                isPlaying = state.isPlaying,
                isScoreVisible = state.isScoreVisible,
                currentPositionMs = livePosMs,
                durationMs = state.durationMs,
                hasNextSong = nextQueued != null,
                isIntroVisible = introVisible
            )
            val hudBannerVisible = !midiPlayer.hudMessage.value.isNullOrBlank()
            val topBannerActive = introVisible || duetVisible || upNextVisible || hudBannerVisible

            val bounds = computePitchRibbonBounds(w, h, topBannerActive)
            val ribbonX = bounds.x
            val ribbonY = bounds.y
            val ribbonW = bounds.width
            val ribbonH = bounds.height
            val headerH = 24f
            val laneY = ribbonY + headerH
            val laneH = ribbonH - headerH

            // Calibrated linear scrolling timeline: 1000ms past + 2500ms lookahead = 3500ms total
            val totalWindowMs = 3500f
            val pastWindowMs = 1000f
            val playheadX = ribbonX + (ribbonW * (pastWindowMs / totalWindowMs))

            val windowStart = livePosMs - 1100L
            val windowEnd = livePosMs + 2600L
            val visibleNotes = if (lyricsData.hasMelody) {
                lyricsData.melodyNotes.filter { it.endMs >= windowStart && it.startMs <= windowEnd }
            } else {
                emptyList()
            }

            // Center Y range smoothly around active or nearest melody note
            val activeNote = lyricsData.getActiveMelodyNote(livePosMs)
            val refNote = activeNote
                ?: lyricsData.getNearestMelodyNote(livePosMs, maxGapMs = 650L)
                ?: visibleNotes.minByOrNull { kotlin.math.abs(((it.startMs + it.endMs) / 2L) - livePosMs) }
            val targetCenterNote = when {
                refNote != null -> (refNote.noteNumber + keyTranspose).coerceIn(24, 108).toFloat()
                smoothedRibbonCenterNote > 0f -> smoothedRibbonCenterNote
                else -> 60f
            }
            smoothedRibbonCenterNote = if (
                smoothedRibbonCenterNote < 0f ||
                kotlin.math.abs(targetCenterNote - smoothedRibbonCenterNote) > 18f
            ) {
                targetCenterNote
            } else {
                smoothedRibbonCenterNote + (targetCenterNote - smoothedRibbonCenterNote) * 0.16f
            }

            val halfRange = 9.0f
            val minNote = smoothedRibbonCenterNote - halfRange
            val maxNote = smoothedRibbonCenterNote + halfRange
            val noteSpan = (maxNote - minNote).coerceAtLeast(1f)

            fun pitchToY(midiPitch: Float): Float {
                val clamped = midiPitch.coerceIn(minNote, maxNote)
                val frac = (clamped - minNote) / noteSpan
                return (laneY + laneH - 9f) - (frac * (laneH - 18f))
            }

            val accentColor = when {
                !scoreState.isMicEnabled -> Color(0x64, 0x74, 0x8B)
                scoreState.isSinging && scoreState.rating == "PERFECT" -> Color(0xFF, 0xD7, 0x00)
                scoreState.isSinging && scoreState.rating == "GOOD" -> Color(0x00, 0xF5, 0xA0)
                scoreState.isSinging && scoreState.rating == "MISS" -> Color(0xFF, 0x70, 0x43)
                else -> Color(0x00, 0xE5, 0xFF)
            }

            val ribbonG2 = g2.create() as Graphics2D
            try {
                ribbonG2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                ribbonG2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)

                // 1. Soft Outer Drop Shadow + Glassmorphic Studio Chassis
                ribbonG2.color = Color(0, 0, 0, 125)
                ribbonG2.fill(RoundRectangle2D.Float(ribbonX, ribbonY + 3f, ribbonW, ribbonH, 16f, 16f))

                ribbonG2.paint = GradientPaint(
                    ribbonX, ribbonY, Color(11, 18, 34, 224),
                    ribbonX, ribbonY + ribbonH, Color(6, 10, 20, 238)
                )
                ribbonG2.fill(RoundRectangle2D.Float(ribbonX, ribbonY, ribbonW, ribbonH, 16f, 16f))

                // Top specular glass sheen
                ribbonG2.color = Color(255, 255, 255, 22)
                ribbonG2.fill(RoundRectangle2D.Float(ribbonX + 2f, ribbonY + 1f, ribbonW - 4f, headerH - 2f, 14f, 14f))

                // Header divider line
                ribbonG2.color = Color(255, 255, 255, 28)
                ribbonG2.stroke = BasicStroke(1f)
                ribbonG2.draw(Line2D.Float(ribbonX + 10f, laneY, ribbonX + ribbonW - 10f, laneY))

                // 2. Integrated Studio Telemetry Header (Left: Mic/VU, Center: Voice->Target & Tuning, Right: Rating/Score)
                val hdrBaselineY = ribbonY + 15.5f
                val ledColor = when {
                    !scoreState.isMicEnabled -> Color(0x64, 0x74, 0x8B)
                    scoreState.isSinging -> Color(0x00, 0xF5, 0xA0)
                    else -> Color(0x00, 0xE5, 0xFF)
                }
                if (scoreState.isMicEnabled) {
                    ribbonG2.color = Color(ledColor.red, ledColor.green, ledColor.blue, 70)
                    ribbonG2.fill(Ellipse2D.Float(ribbonX + 9f, ribbonY + 6.5f, 11f, 11f))
                }
                ribbonG2.color = ledColor
                ribbonG2.fill(Ellipse2D.Float(ribbonX + 11.5f, ribbonY + 9f, 6f, 6f))

                ribbonG2.font = Font("Segoe UI", Font.BOLD, 10)
                ribbonG2.color = Color(205, 222, 245)
                val titleStr = "PITCH GUIDE"
                ribbonG2.drawString(titleStr, ribbonX + 24f, hdrBaselineY)
                val titleEndX = ribbonX + 24f + ribbonG2.fontMetrics.stringWidth(titleStr)

                if (!scoreState.isMicEnabled) {
                    ribbonG2.font = Font("Segoe UI", Font.BOLD, 9)
                    ribbonG2.color = Color(148, 163, 184)
                    ribbonG2.drawString("MIC OFF (Audio Mixer)", titleEndX + 10f, hdrBaselineY)
                } else {
                    val vuX = titleEndX + 9f
                    val vuLevel = scoreState.micLevel.coerceIn(0f, 1f)
                    val activeBars = (vuLevel * 4f).toInt()
                    for (b in 0 until 4) {
                        val barH = 4f + (b * 2f)
                        val barY = ribbonY + 17f - barH
                        ribbonG2.color = if (b <= activeBars && vuLevel > 0.04f) {
                            when (b) {
                                0 -> Color(0x00, 0xF5, 0xA0)
                                1 -> Color(0x00, 0xE5, 0xFF)
                                2 -> Color(0xFF, 0xD7, 0x00)
                                else -> Color(0xFF, 0x52, 0x52)
                            }
                        } else {
                            Color(42, 56, 80)
                        }
                        ribbonG2.fill(RoundRectangle2D.Float(vuX + (b * 5f), barY, 3.2f, barH, 1.5f, 1.5f))
                    }
                }

                // Center Pitch Readout & Cents Calibration Pill
                val dispTargetMidi = (activeNote ?: lyricsData.getNearestMelodyNote(livePosMs, 350L))
                    ?.let { (it.noteNumber + keyTranspose).coerceIn(0, 127) }
                    ?: scoreState.targetMidiNote.takeIf { it > 0 }
                val dispTargetName = if (dispTargetMidi != null) YinPitchDetector.midiNoteToName(dispTargetMidi.toFloat()) else "--"

                ribbonG2.font = Font("Segoe UI", Font.BOLD, 10)
                val centerX = ribbonX + ribbonW * 0.50f
                if (scoreState.isMicEnabled && scoreState.isSinging && scoreState.singerNoteName != "--") {
                    val signedDiff = if (dispTargetMidi != null) {
                        DesktopPitchScorer.computeSignedOctaveDiffSemitones(scoreState.singerMidiNote, dispTargetMidi.toFloat())
                    } else 0f
                    val cents = kotlin.math.round(signedDiff * 100f).toInt()
                    val tuningLabel = when {
                        dispTargetMidi == null -> "FREE VOCAL"
                        kotlin.math.abs(cents) <= 22 -> "IN TUNE"
                        cents < -22 -> "FLAT ${cents}c"
                        else -> "SHARP +${cents}c"
                    }
                    val tuningColor = when {
                        dispTargetMidi == null -> Color(0x38, 0xBD, 0xF8)
                        kotlin.math.abs(cents) <= 22 -> Color(0xFF, 0xD7, 0x00)
                        kotlin.math.abs(cents) <= 75 -> Color(0x00, 0xF5, 0xA0)
                        cents < 0 -> Color(0x38, 0xBD, 0xF8)
                        else -> Color(0xFF, 0x8A, 0x65)
                    }
                    val telemetry = if (dispTargetMidi != null) {
                        "VOICE ${scoreState.singerNoteName}  ->  $dispTargetName   |   $tuningLabel"
                    } else {
                        "VOICE ${scoreState.singerNoteName}   |   $tuningLabel"
                    }
                    val tw = ribbonG2.fontMetrics.stringWidth(telemetry)
                    ribbonG2.color = tuningColor
                    ribbonG2.drawString(telemetry, centerX - tw / 2f, hdrBaselineY)
                } else if (dispTargetMidi != null) {
                    val readyTxt = "TARGET NOTE: $dispTargetName"
                    val tw = ribbonG2.fontMetrics.stringWidth(readyTxt)
                    ribbonG2.color = Color(0x67, 0xE8, 0xF9)
                    ribbonG2.drawString(readyTxt, centerX - tw / 2f, hdrBaselineY)
                } else if (scoreState.isMicEnabled) {
                    val waitTxt = if (lyricsData.hasMelody) "VOCAL GUIDE ACTIVE" else "FREE VOCAL MONITOR"
                    val tw = ribbonG2.fontMetrics.stringWidth(waitTxt)
                    ribbonG2.color = Color(148, 163, 184)
                    ribbonG2.drawString(waitTxt, centerX - tw / 2f, hdrBaselineY)
                }

                // Right Cluster: Live Rating Chip + Running Score Pill
                var rightCursorX = ribbonX + ribbonW - 10f
                if (scoreState.runningScore > 0) {
                    val scoreChip = "SCORE ${scoreState.runningScore}"
                    ribbonG2.font = Font("Segoe UI", Font.BOLD, 10)
                    val sw = ribbonG2.fontMetrics.stringWidth(scoreChip) + 14f
                    val sx = rightCursorX - sw
                    ribbonG2.color = Color(255, 215, 0, 32)
                    ribbonG2.fill(RoundRectangle2D.Float(sx, ribbonY + 4f, sw, 16f, 8f, 8f))
                    ribbonG2.color = Color(0xFF, 0xD7, 0x00, 170)
                    ribbonG2.stroke = BasicStroke(1f)
                    ribbonG2.draw(RoundRectangle2D.Float(sx, ribbonY + 4f, sw, 16f, 8f, 8f))
                    ribbonG2.color = Color(0xFF, 0xD7, 0x00)
                    ribbonG2.drawString(scoreChip, sx + 7f, hdrBaselineY)
                    rightCursorX = sx - 6f
                }

                if (scoreState.isSinging && scoreState.rating != null) {
                    val (rLabel, rColor) = when (scoreState.rating) {
                        "PERFECT" -> "PERFECT" to Color(0xFF, 0xD7, 0x00)
                        "GOOD" -> "GOOD" to Color(0x00, 0xF5, 0xA0)
                        else -> "CLOSE" to Color(0xFF, 0x8A, 0x65)
                    }
                    ribbonG2.font = Font("Segoe UI", Font.BOLD, 10)
                    val rw = ribbonG2.fontMetrics.stringWidth(rLabel) + 14f
                    val rx = rightCursorX - rw
                    ribbonG2.color = Color(rColor.red, rColor.green, rColor.blue, 36)
                    ribbonG2.fill(RoundRectangle2D.Float(rx, ribbonY + 4f, rw, 16f, 8f, 8f))
                    ribbonG2.color = Color(rColor.red, rColor.green, rColor.blue, 190)
                    ribbonG2.stroke = BasicStroke(1f)
                    ribbonG2.draw(RoundRectangle2D.Float(rx, ribbonY + 4f, rw, 16f, 8f, 8f))
                    ribbonG2.color = rColor
                    ribbonG2.drawString(rLabel, rx + 7f, hdrBaselineY)
                }

                // 3. Pitch Lane Clipping & Musical Staff Guide Lines
                val laneClip = RoundRectangle2D.Float(ribbonX + 1.5f, laneY + 1f, ribbonW - 3f, laneH - 2f, 14f, 14f)
                ribbonG2.clip(laneClip)

                val staffDash = BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, floatArrayOf(4f, 6f), 0f)
                for (step in 0..4) {
                    val staffY = laneY + 10f + (step / 4f) * (laneH - 20f)
                    val isCenterRail = (step == 2)
                    ribbonG2.color = if (isCenterRail) Color(0, 229, 255, 42) else Color(255, 255, 255, 18)
                    ribbonG2.stroke = if (isCenterRail) BasicStroke(1f) else staffDash
                    ribbonG2.draw(Line2D.Float(ribbonX + 8f, staffY, ribbonX + ribbonW - 8f, staffY))
                }

                // 4. Target Melody Note Capsules (Scrolling smoothly into Playhead)
                for (note in visibleNotes) {
                    val transposed = (note.noteNumber + keyTranspose).coerceIn(0, 127)
                    val nx = playheadX + (((note.startMs - livePosMs) / totalWindowMs) * ribbonW)
                    val nw = ((note.durationMs / totalWindowMs) * ribbonW).coerceAtLeast(14f)
                    val capH = 13f
                    val ny = pitchToY(transposed.toFloat()) - (capH / 2f)

                    val isCurrentTarget = (livePosMs in (note.startMs - 60L)..(note.endMs + 60L))
                    val isHitMatch = isCurrentTarget && scoreState.isSinging &&
                        (scoreState.rating == "PERFECT" || scoreState.rating == "GOOD")

                    if (isCurrentTarget) {
                        val auraColor = when {
                            isHitMatch && scoreState.rating == "PERFECT" -> Color(255, 215, 0, 75)
                            isHitMatch -> Color(0, 245, 160, 70)
                            else -> Color(0, 245, 255, 55)
                        }
                        ribbonG2.color = auraColor
                        ribbonG2.fill(RoundRectangle2D.Float(nx - 3f, ny - 3f, nw + 6f, capH + 6f, 10f, 10f))
                    }

                    val (topFill, botFill, rimColor) = when {
                        isHitMatch && scoreState.rating == "PERFECT" ->
                            Triple(Color(0xFF, 0xEA, 0x70, 240), Color(0xFF, 0x9E, 0x00, 235), Color(0xFF, 0xF5, 0x9D))
                        isHitMatch ->
                            Triple(Color(0x69, 0xF0, 0xAE, 235), Color(0x00, 0xC8, 0x53, 230), Color(0xB9, 0xF6, 0xCA))
                        isCurrentTarget ->
                            Triple(Color(0x40, 0xF8, 0xFF, 225), Color(0x00, 0x97, 0xA7, 225), Color(0x80, 0xFF, 0xFF))
                        else ->
                            Triple(Color(0x00, 0xB8, 0xD4, 145), Color(0x00, 0x60, 0x7A, 165), Color(0x00, 0xE5, 0xFF, 190))
                    }

                    ribbonG2.paint = GradientPaint(nx, ny, topFill, nx, ny + capH, botFill)
                    ribbonG2.fill(RoundRectangle2D.Float(nx, ny, nw, capH, 7f, 7f))

                    // Subtle top highlight inside note capsule
                    if (nw > 16f) {
                        ribbonG2.color = Color(255, 255, 255, if (isCurrentTarget) 115 else 55)
                        ribbonG2.stroke = BasicStroke(1f)
                        ribbonG2.draw(Line2D.Float(nx + 4f, ny + 2f, nx + nw - 4f, ny + 2f))
                    }

                    ribbonG2.color = rimColor
                    ribbonG2.stroke = BasicStroke(if (isCurrentTarget) 1.5f else 1.0f)
                    ribbonG2.draw(RoundRectangle2D.Float(nx, ny, nw, capH, 7f, 7f))
                }

                // 5. Laser Playhead Vertical Cursor
                ribbonG2.color = Color(accentColor.red, accentColor.green, accentColor.blue, 45)
                ribbonG2.fill(RoundRectangle2D.Float(playheadX - 3.5f, laneY + 2f, 7f, laneH - 4f, 4f, 4f))
                ribbonG2.color = Color(accentColor.red, accentColor.green, accentColor.blue, 220)
                ribbonG2.stroke = BasicStroke(2.0f)
                ribbonG2.draw(Line2D.Float(playheadX, laneY + 2f, playheadX, laneY + laneH - 2f))

                // 6. Calibrated Octave-Aligned Singer Pitch Trail
                val pitchHistory = midiPlayer.pitchScorer.getPitchHistorySnapshot()
                if (pitchHistory.isNotEmpty()) {
                    var prevX = -1f
                    var prevY = -1f
                    var prevTs = -1L

                    for (pt in pitchHistory) {
                        val ageMs = livePosMs - pt.timestampMs
                        if (ageMs in 0L..1050L) {
                            val alignedNote = DesktopPitchScorer.alignPitchOctaveToReference(
                                pt.midiNote,
                                smoothedRibbonCenterNote
                            )
                            val px = playheadX - ((ageMs / totalWindowMs) * ribbonW)
                            val py = pitchToY(alignedNote)
                            val alphaFade = (1f - (ageMs / 1100f)).coerceIn(0.22f, 1.0f)

                            val baseSegColor = when (pt.rating) {
                                "PERFECT" -> Color(0xFF, 0xD7, 0x00)
                                "GOOD" -> Color(0x00, 0xF5, 0xA0)
                                "MISS" -> Color(0xFF, 0x70, 0x43)
                                else -> Color(0x38, 0xBD, 0xF8)
                            }

                            if (prevX > 0f && prevY > 0f &&
                                kotlin.math.abs(px - prevX) < 75f &&
                                kotlin.math.abs(pt.timestampMs - prevTs) <= 220L
                            ) {
                                ribbonG2.color = Color(
                                    baseSegColor.red, baseSegColor.green, baseSegColor.blue,
                                    (alphaFade * 68f).toInt().coerceIn(0, 255)
                                )
                                ribbonG2.stroke = BasicStroke(6.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                                ribbonG2.draw(Line2D.Float(prevX, prevY, px, py))

                                ribbonG2.color = Color(
                                    baseSegColor.red, baseSegColor.green, baseSegColor.blue,
                                    (alphaFade * 235f).toInt().coerceIn(0, 255)
                                )
                                ribbonG2.stroke = BasicStroke(2.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                                ribbonG2.draw(Line2D.Float(prevX, prevY, px, py))
                            }

                            prevX = px
                            prevY = py
                            prevTs = pt.timestampMs
                        }
                    }
                }

                // 7. Real-Time Singer Orb & Pitch Deviation Vector at Playhead
                if (scoreState.isMicEnabled && scoreState.isSinging && scoreState.singerMidiNote > 0f) {
                    val rawAligned = DesktopPitchScorer.alignPitchOctaveToReference(
                        scoreState.singerMidiNote,
                        smoothedRibbonCenterNote
                    )
                    smoothedSingerOrbNote = if (
                        smoothedSingerOrbNote < 0f ||
                        kotlin.math.abs(rawAligned - smoothedSingerOrbNote) > 6f
                    ) {
                        rawAligned
                    } else {
                        smoothedSingerOrbNote + (rawAligned - smoothedSingerOrbNote) * 0.38f
                    }

                    val orbY = pitchToY(smoothedSingerOrbNote)
                    val orbColor = when (scoreState.rating) {
                        "PERFECT" -> Color(0xFF, 0xD7, 0x00)
                        "GOOD" -> Color(0x00, 0xF5, 0xA0)
                        "MISS" -> Color(0xFF, 0x70, 0x43)
                        else -> Color(0x38, 0xBD, 0xF8)
                    }

                    // Show vertical tuning vector if off-pitch from active melody note
                    if (activeNote != null && scoreState.pitchDiffSemitones > 0.55f) {
                        val targetY = pitchToY((activeNote.noteNumber + keyTranspose).coerceIn(0, 127).toFloat())
                        ribbonG2.color = Color(orbColor.red, orbColor.green, orbColor.blue, 140)
                        ribbonG2.stroke = BasicStroke(1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10f, floatArrayOf(3f, 3f), 0f)
                        ribbonG2.draw(Line2D.Float(playheadX, targetY, playheadX, orbY))
                    }

                    if (scoreState.rating == "PERFECT" || scoreState.rating == "GOOD") {
                        spawnPitchSparkles(playheadX, orbY, scoreState.rating == "PERFECT")
                    }

                    // 3-layer luminous orb
                    ribbonG2.color = Color(orbColor.red, orbColor.green, orbColor.blue, 65)
                    ribbonG2.fill(Ellipse2D.Float(playheadX - 10f, orbY - 10f, 20f, 20f))
                    ribbonG2.color = orbColor
                    ribbonG2.fill(Ellipse2D.Float(playheadX - 5.2f, orbY - 5.2f, 10.4f, 10.4f))
                    ribbonG2.color = Color.WHITE
                    ribbonG2.fill(Ellipse2D.Float(playheadX - 2.0f, orbY - 2.0f, 4.0f, 4.0f))
                } else {
                    smoothedSingerOrbNote = -1f
                }

                // 8. 60 FPS Hit Particle Sparkles inside Pitch Lane
                updateAndDrawPitchParticles(ribbonG2)

                // Re-stroke crisp outer glass border cleanly over lane clip
                ribbonG2.clip = null
                ribbonG2.color = Color(accentColor.red, accentColor.green, accentColor.blue, 185)
                ribbonG2.stroke = BasicStroke(1.4f)
                ribbonG2.draw(RoundRectangle2D.Float(ribbonX, ribbonY, ribbonW, ribbonH, 16f, 16f))
            } finally {
                ribbonG2.dispose() // 100% clean restoration of parent g2 context
            }
        }

        private fun drawLivePitchGuide(g2: Graphics2D, w: Int, h: Int) {
            drawLivePitchRibbon(g2, w, h)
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

        private var lastFallbackTopLyricX: Int = -1
        private var lastFallbackTopLyricTopY: Int = -1

        private fun drawCountdown(g2: Graphics2D, w: Int, h: Int, count: Int) {
            val anchorY = if (lastFallbackTopLyricTopY > 70) lastFallbackTopLyricTopY - 16 else (h * 0.42f).toInt()
            val anchorX = if (lastFallbackTopLyricX >= 24) lastFallbackTopLyricX.coerceAtMost(w - 220) else (w * 0.25f).toInt()

            val img = countdownImages[count]
            if (img != null) {
                val origH = img.getHeight(null).coerceAtLeast(1)
                val origW = img.getWidth(null).coerceAtLeast(1)
                val targetH = (h * 0.12f).toInt().coerceIn(48, 84)
                val targetW = (origW * (targetH.toFloat() / origH)).toInt()
                val x = anchorX.coerceIn(16, (w - targetW - 16).coerceAtLeast(16))
                val y = (anchorY - targetH).coerceAtLeast(64)
                g2.drawImage(img, x, y, targetW, targetH, null)
                return
            }

            val ballSize = 52
            val x = anchorX
            val y = (anchorY - ballSize).coerceAtLeast(64)

            g2.color = Color(0, 245, 255, 70)
            g2.fillOval(x - 5, y - 5, ballSize + 10, ballSize + 10)
            g2.color = Color(15, 23, 42, 240)
            g2.fillOval(x, y, ballSize, ballSize)
            g2.color = Color(0x00, 0xF5, 0xFF)
            g2.stroke = BasicStroke(2.6f)
            g2.drawOval(x, y, ballSize, ballSize)

            g2.font = Font("Segoe UI", Font.BOLD, 26)
            val numStr = count.toString()
            val sw = g2.fontMetrics.stringWidth(numStr)
            drawOutlinedText(g2, numStr, x + (ballSize - sw) / 2, y + 36, Color(0xFF, 0xD7, 0x00), Color.BLACK)

            val pillX = x + ballSize + 10
            val pillY = y + 11
            val pillW = 104
            val pillH = 30
            g2.color = Color(13, 25, 42, 230)
            g2.fillRoundRect(pillX, pillY, pillW, pillH, 28, 28)
            g2.color = Color(0x00, 0xF5, 0xFF)
            g2.stroke = BasicStroke(1.4f)
            g2.drawRoundRect(pillX, pillY, pillW, pillH, 28, 28)
            g2.font = Font("Segoe UI", Font.BOLD, 13)
            g2.drawString("GET READY", pillX + 16, pillY + 20)
        }

        private fun drawLyrics(g2: Graphics2D, w: Int, h: Int, state: DesktopMidiPlayer.State) {
            val lyricsData = state.lyricsData
            val livePosMs = if (state.isPlaying) {
                DesktopAudioEngine.getPlaybackPositionMs(state.currentPositionMs)
            } else {
                state.currentPositionMs
            }
            val (resolvedActive, resolvedNext) = if (lyricsData.hasLyrics) {
                lyricsData.getActiveAndNextLines(livePosMs)
            } else {
                state.activeLine to state.nextLine
            }
            val activeLine = resolvedActive
            val nextLine = resolvedNext

            val isCountingDown = stageSettings.isCountdownEnabled &&
                (if (lyricsData.hasLyrics) {
                    DesktopMidiPlayer.computePreLyricCountdown(livePosMs, lyricsData, stageSettings.isCountdownEnabled).first
                } else {
                    state.countdownRemaining
                }) in 1..3
            val activeIdx = if (activeLine != null && lyricsData.lines.isNotEmpty()) {
                lyricsData.lines.indexOf(activeLine).coerceAtLeast(0)
            } else 0
            val isEvenActive = (activeIdx % 2 == 0)

            val activeText = activeLine?.text ?: "~ ~ ~"
            val nextText = nextLine?.text ?: ""

            val topTextRaw = if (isEvenActive) activeText else if (nextText.isNotBlank()) nextText else "~ ~ ~"
            val botTextRaw = if (!isEvenActive) activeText else if (nextText.isNotBlank()) nextText else "~ ~ ~"

            val topText = if (topTextRaw.isBlank() || topTextRaw == "~ ~ ~") "~ ~ ~" else LyricSentenceCaseFormatter.formatText(topTextRaw)
            val botText = if (botTextRaw.isBlank() || botTextRaw == "~ ~ ~") "~ ~ ~" else LyricSentenceCaseFormatter.formatText(botTextRaw)

            val topScale = if (isEvenActive) 1.0 else if (isCountingDown) 0.94 else 0.84
            val botScale = if (!isEvenActive) 1.0 else if (isCountingDown) 0.82 else 0.84

            val scrimAlpha = (stageSettings.effectiveLyricScrimLevel * 0.90f).coerceIn(0.0f, 0.90f)
            val resolvedPx = computeAutoFitLyricFontSize(
                stageWidth = w.toDouble(),
                stageHeight = h.toDouble(),
                fontScale = stageSettings.lyricFontScale,
                isCountingDown = isCountingDown,
                hasScrim = scrimAlpha > 0.01f
            ) { candidatePx ->
                val f1 = DesktopLyricFontManager.resolveAwtFont(stageSettings, Font.BOLD, (candidatePx * topScale).toFloat())
                val f2 = DesktopLyricFontManager.resolveAwtFont(stageSettings, Font.BOLD, (candidatePx * botScale).toFloat())
                maxOf(g2.getFontMetrics(f1).stringWidth(topText), g2.getFontMetrics(f2).stringWidth(botText)).toDouble()
            }

            val topFont = DesktopLyricFontManager.resolveAwtFont(stageSettings, Font.BOLD, (resolvedPx * topScale).toFloat())
            val botFont = DesktopLyricFontManager.resolveAwtFont(stageSettings, Font.BOLD, (resolvedPx * botScale).toFloat())
            val topFm = g2.getFontMetrics(topFont)
            val botFm = g2.getFontMetrics(botFont)

            val topW = topFm.stringWidth(topText)
            val botW = botFm.stringWidth(botText)

            val lineSpacing = (topFm.height * 1.18f).toInt().coerceAtLeast(38)
            val topX = (w - topW) / 2
            val topYFrac = 0.68f - (stageSettings.lyricVerticalPos.coerceIn(0.0f, 1.0f) * 0.40f)
            val topY = (h * topYFrac).toInt().coerceIn(topFm.ascent + 24, (h - lineSpacing - 32).coerceAtLeast(topFm.ascent + 24))
            val botX = (w - botW) / 2
            val botY = topY + lineSpacing

            lastFallbackTopLyricX = topX
            lastFallbackTopLyricTopY = topY - topFm.ascent

            if (scrimAlpha > 0.01f) {
                val boxW = (maxOf(topW, botW) + 56).coerceIn(220, w - 48).toFloat()
                val boxX = (w - boxW) / 2f
                val boxY = (topY - topFm.ascent - 14).toFloat()
                val boxH = (lineSpacing + botFm.height + 24).toFloat()
                g2.color = Color(8, 11, 18, (scrimAlpha * 255f).toInt().coerceIn(0, 230))
                g2.fill(RoundRectangle2D.Float(boxX, boxY, boxW, boxH, 18f, 18f))
            }

            val preset = stageSettings.resolvedStylePreset
            val presetActive = try { Color.decode(stageSettings.resolvedHighlightColorHex) } catch (_: Exception) { stageSettings.highlightColor }
            val presetUnsung = try { Color.decode(preset.unsungHex) } catch (_: Exception) { Color.WHITE }
            val presetOutline = try { Color.decode(preset.outlineHex) } catch (_: Exception) { Color.BLACK }

            fun drawSinglePassSweptLine(
                text: String,
                lineFont: Font,
                fm: FontMetrics,
                x: Int,
                y: Int,
                width: Int,
                active: Boolean
            ) {
                g2.font = lineFont
                val outlineStroke = (lineFont.size / 22.0).toInt().coerceIn(2, 4)
                drawTextOutlineOnly(g2, text, x, y, presetOutline, outlineStroke)
                val baseFill = if (active) presetUnsung else Color(0xCF, 0xD8, 0xDC)
                g2.color = baseFill
                g2.drawString(text, x, y)
                if (active && activeLine != null && width > 0 && text.isNotEmpty()) {
                    val charProg = computeCharProgress(
                        activeLine,
                        text,
                        livePosMs + VOCAL_ATTACK_LEAD_MS + stageSettings.lyricSyncOffsetMs
                    )
                    val whole = charProg.toInt().coerceIn(0, text.length)
                    val sub = (charProg - whole).coerceIn(0f, 1f)
                    val prefixW = if (whole > 0) fm.stringWidth(text.substring(0, whole)) else 0
                    val extraW = if (whole < text.length) {
                        val nextW = fm.stringWidth(text.substring(0, whole + 1)) - prefixW
                        (nextW * sub).toInt()
                    } else 0
                    val clipW = (prefixW + extraW).coerceIn(0, width)
                    if (clipW > 0) {
                        val oldClip = g2.clip
                        g2.clipRect(x - 2, y - fm.ascent - 4, clipW + 2, fm.height + 10)
                        g2.color = presetActive
                        g2.drawString(text, x, y)
                        g2.clip = oldClip
                    }
                }
            }

            drawSinglePassSweptLine(topText, topFont, topFm, topX, topY, topW, isEvenActive)
            drawSinglePassSweptLine(botText, botFont, botFm, botX, botY, botW, !isEvenActive)
        }

        private fun drawTextOutlineOnly(g2: Graphics2D, text: String, x: Int, y: Int, outline: Color, stroke: Int) {
            g2.color = outline
            for (dx in -stroke..stroke) {
                for (dy in -stroke..stroke) {
                    if (dx != 0 || dy != 0) {
                        g2.drawString(text, x + dx, y + dy)
                    }
                }
            }
        }

        private fun drawDialOverlay(g2: Graphics2D, w: Int, h: Int) {
            val num = dialBuffer.toIntOrNull()
            val song = if (num != null) repository.findSongByNumber(num) else null
            val dialStr = dialBuffer.padStart(6, '0')
            val label = if (song != null) "${song.title} - ${song.artist}  (ENTER to Sing)" else "Song #$dialBuffer  (ENTER to Sing)"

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
            val crowdMgr = midiPlayer.crowdRatingManager
            val hasCrowdVotes = crowdMgr.voteCount > 0
            val battle = score.battleMatch
            val dareEval = score.dareEvaluation
            val hasExtras = battle != null || dareEval != null

            val cardW = (w * if (battle != null) 0.68f else 0.58f).coerceIn(480f, 820f)
            val baseH = if (hasExtras) h * 0.78f else h * 0.64f
            val cardH = baseH.coerceIn(400f, 640f)
            val cardX = (w - cardW) / 2f
            val cardY = (h - cardH) / 2f

            g2.color = Color(0, 0, 0, 228)
            g2.fill(RoundRectangle2D.Float(cardX, cardY, cardW, cardH, 32f, 32f))
            g2.color = if (battle != null) Color(0xFF, 0x91, 0x00) else Color(0xFF, 0xD7, 0x00)
            g2.stroke = BasicStroke(3f)
            g2.draw(RoundRectangle2D.Float(cardX, cardY, cardW, cardH, 32f, 32f))

            g2.font = Font("Segoe UI", Font.BOLD, 21)
            g2.color = Color(0x00, 0xBF, 0xFF)
            val headerLabel = if (battle != null) "DUET BATTLE RESULT" else "BOS-SING ARCADIA SCORE"
            val headerW = g2.fontMetrics.stringWidth(headerLabel)
            val headerX = (w - headerW) / 2
            val headerY = (cardY + 46).toInt()
            if (battle != null) {
                DesktopIcons.drawSwordsIcon(g2, headerX - 18f, headerY - 7f, 16f, Color(0xFF, 0xD7, 0x00))
                g2.drawString(headerLabel, headerX, headerY)
                DesktopIcons.drawSwordsIcon(g2, headerX + headerW + 18f, headerY - 7f, 16f, Color(0xFF, 0xD7, 0x00))
            } else {
                DesktopIcons.drawStarIcon(g2, headerX - 18f, headerY - 7f, 14f, Color(0xFF, 0xD7, 0x00))
                g2.drawString(headerLabel, headerX, headerY)
                DesktopIcons.drawStarIcon(g2, headerX + headerW + 18f, headerY - 7f, 14f, Color(0xFF, 0xD7, 0x00))
            }

            if (battle != null) {
                // Winner Match Breakdown
                val winnerText = when (battle.winnerIndex) {
                    1 -> "WINNER: ${battle.singer1.uppercase()} (${battle.score1} PTS)"
                    2 -> "WINNER: ${battle.singer2.uppercase()} (${battle.score2} PTS)"
                    else -> "IT'S A DRAW! (${battle.score1} - ${battle.score2})"
                }
                val winAccent = when (battle.winnerIndex) {
                    1 -> Color(0x00, 0xF5, 0xFF)
                    2 -> Color(0xFF, 0x52, 0x52)
                    else -> Color(0xFF, 0xD7, 0x00)
                }
                g2.font = Font("Segoe UI", Font.BOLD, 24)
                val winW = g2.fontMetrics.stringWidth(winnerText)
                drawOutlinedText(g2, winnerText, (w - winW) / 2, (cardY + 88f).toInt(), winAccent, Color.BLACK)

                val colGap = 18f
                val boxW = (cardW - 56f - colGap) / 2f
                val boxH = 128f
                val boxY = cardY + 106f
                val p1BoxX = cardX + 28f
                val p2BoxX = p1BoxX + boxW + colGap

                fun drawFighterCard(
                    bx: Float,
                    name: String,
                    finalScore: Int,
                    baseScore: Int,
                    votes: Int,
                    bonus: Int,
                    isWinner: Boolean,
                    accent: Color
                ) {
                    g2.color = if (isWinner) Color(accent.red, accent.green, accent.blue, 36) else Color(16, 24, 42, 220)
                    g2.fill(RoundRectangle2D.Float(bx, boxY, boxW, boxH, 16f, 16f))
                    g2.color = if (isWinner) accent else Color(accent.red, accent.green, accent.blue, 130)
                    g2.stroke = BasicStroke(if (isWinner) 2.2f else 1.4f)
                    g2.draw(RoundRectangle2D.Float(bx, boxY, boxW, boxH, 16f, 16f))

                    g2.font = Font("Segoe UI", Font.BOLD, 14)
                    g2.color = accent
                    val tag = if (isWinner) "${name.take(14)} [WIN]" else name.take(18)
                    val tw = g2.fontMetrics.stringWidth(tag)
                    g2.drawString(tag, bx + (boxW - tw) / 2f, boxY + 24f)

                    g2.font = Font("Courier New", Font.BOLD, 40)
                    g2.color = Color.WHITE
                    val fs = finalScore.toString()
                    val fsw = g2.fontMetrics.stringWidth(fs)
                    g2.drawString(fs, bx + (boxW - fsw) / 2f, boxY + 68f)

                    g2.font = Font("Segoe UI", Font.BOLD, 12)
                    g2.color = Color(200, 215, 235)
                    val bText = "Pitch: $baseScore  |  +$bonus Crowd"
                    val bw = g2.fontMetrics.stringWidth(bText)
                    g2.drawString(bText, bx + (boxW - bw) / 2f, boxY + 94f)

                    g2.font = Font("Segoe UI", Font.BOLD, 12)
                    g2.color = Color(0xFF, 0xD7, 0x00)
                    val vText = "CROWD VOTES: $votes"
                    val vw = g2.fontMetrics.stringWidth(vText)
                    g2.drawString(vText, bx + (boxW - vw) / 2f, boxY + 114f)
                }

                drawFighterCard(
                    bx = p1BoxX,
                    name = battle.singer1,
                    finalScore = battle.score1,
                    baseScore = battle.baseScore1,
                    votes = battle.votes1,
                    bonus = battle.bonus1,
                    isWinner = battle.winnerIndex == 1,
                    accent = Color(0x00, 0xF5, 0xFF)
                )
                drawFighterCard(
                    bx = p2BoxX,
                    name = battle.singer2,
                    finalScore = battle.score2,
                    baseScore = battle.baseScore2,
                    votes = battle.votes2,
                    bonus = battle.bonus2,
                    isWinner = battle.winnerIndex == 2,
                    accent = Color(0xFF, 0x52, 0x52)
                )

                val starCount = score.trophyCount.coerceAtLeast(1)
                val starSize = 20f
                val starGap = 8f
                val totalStarsW = (starCount * starSize) + ((starCount - 1) * starGap)
                val startStarX = (w - totalStarsW) / 2f
                val starCenterY = boxY + boxH + 22f
                for (i in 0 until starCount) {
                    val scx = startStarX + (i * (starSize + starGap)) + (starSize / 2f)
                    DesktopIcons.drawStarIcon(g2, scx, starCenterY, starSize, Color(0x00, 0xF5, 0xA0))
                }
                g2.font = Font("Segoe UI", Font.BOLD, 17)
                g2.color = Color.WHITE
                val greetW = g2.fontMetrics.stringWidth(score.greeting)
                g2.drawString(score.greeting, (w - greetW) / 2, (starCenterY + 34f).toInt())
            } else {
                val scoreFontPx = if (dareEval != null) (cardH * 0.23f).toInt() else (cardH * 0.30f).toInt()
                g2.font = Font("Courier New", Font.BOLD, scoreFontPx)
                val scoreStr = score.score.toString()
                val scoreW = g2.fontMetrics.stringWidth(scoreStr)
                val scoreY = (cardY + (cardH * (if (dareEval != null) 0.40f else 0.50f))).toInt()
                drawOutlinedText(g2, scoreStr, (w - scoreW) / 2, scoreY, Color(0xFF, 0xD7, 0x00), Color(0x44, 0x22, 0x00))

                val starCount = score.trophyCount.coerceAtLeast(1)
                val starSize = 24f
                val starGap = 10f
                val totalStarsW = (starCount * starSize) + ((starCount - 1) * starGap)
                val startStarX = (w - totalStarsW) / 2f
                val starYFrac = when {
                    dareEval != null -> 0.51f
                    hasCrowdVotes -> 0.63f
                    else -> 0.68f
                }
                val starCenterY = cardY + (cardH * starYFrac)
                for (i in 0 until starCount) {
                    val scx = startStarX + (i * (starSize + starGap)) + (starSize / 2f)
                    DesktopIcons.drawStarIcon(g2, scx, starCenterY, starSize, Color(0x00, 0xF5, 0xA0))
                }

                g2.font = Font("Segoe UI", Font.BOLD, 19)
                g2.color = Color.WHITE
                val greetW = g2.fontMetrics.stringWidth(score.greeting)
                val greetYFrac = when {
                    dareEval != null -> 0.61f
                    hasCrowdVotes -> 0.77f
                    else -> 0.85f
                }
                g2.drawString(score.greeting, (w - greetW) / 2, (cardY + (cardH * greetYFrac)).toInt())
            }

            if (dareEval != null) {
                val dareY = cardY + cardH - (if (hasCrowdVotes) 114f else 74f)
                val dareW = cardW - 56f
                val dareX = cardX + 28f
                val dareH = 54f
                val dareAccent = when {
                    dareEval.immunity -> Color(0xFF, 0xD7, 0x00)
                    dareEval.passed -> Color(0x00, 0xE6, 0x76)
                    else -> Color(0xFF, 0x52, 0x52)
                }
                g2.color = Color(dareAccent.red, dareAccent.green, dareAccent.blue, 34)
                g2.fill(RoundRectangle2D.Float(dareX, dareY, dareW, dareH, 14f, 14f))
                g2.color = dareAccent
                g2.stroke = BasicStroke(1.8f)
                g2.draw(RoundRectangle2D.Float(dareX, dareY, dareW, dareH, 14f, 14f))

                DesktopIcons.drawShieldIcon(g2, dareX + 22f, dareY + dareH / 2f, 20f, dareAccent)
                g2.font = Font("Segoe UI", Font.BOLD, 14)
                g2.color = dareAccent
                g2.drawString(dareEval.verdictTitle, dareX + 42f, dareY + 22f)
                g2.font = Font("Segoe UI", Font.PLAIN, 12)
                g2.color = Color.WHITE
                g2.drawString(dareEval.verdictDetail.take(72), dareX + 42f, dareY + 42f)
            }

            if (hasCrowdVotes) {
                val avgStr = String.format(java.util.Locale.US, "%.1f", crowdMgr.averageRating)
                val votesLabel = if (crowdMgr.voteCount == 1) "1 VOTE" else "${crowdMgr.voteCount} VOTES"
                val praisePart = if (crowdMgr.audiencePraiseLabel.isNotBlank()) " - ${crowdMgr.audiencePraiseLabel}" else ""
                val crowdText = "CROWD RATING: $avgStr / 5.0 ($votesLabel)$praisePart"
                g2.font = Font("Segoe UI", Font.BOLD, 14)
                val cw = g2.fontMetrics.stringWidth(crowdText)
                val pillW = (cw + 44f).coerceAtMost(cardW - 36f)
                val pillH = 30f
                val pillX = (w - pillW) / 2f
                val pillY = cardY + cardH - 44f

                g2.color = Color(255, 215, 0, 35)
                g2.fill(RoundRectangle2D.Float(pillX, pillY, pillW, pillH, 15f, 15f))
                g2.color = Color(0xFF, 0xD7, 0x00)
                g2.stroke = BasicStroke(1.5f)
                g2.draw(RoundRectangle2D.Float(pillX, pillY, pillW, pillH, 15f, 15f))
                DesktopIcons.drawStarIcon(g2, pillX + 18f, pillY + pillH / 2f, 13f, Color(0xFF, 0xD7, 0x00))
                g2.drawString(crowdText, pillX + 32f, pillY + 20f)
            }
        }

        private fun drawBattleAndDareSwing(g2: Graphics2D, w: Int, state: DesktopMidiPlayer.State) {
            val activeDare = state.activePartyDare
            if (activeDare != null && state.isPlaying && !state.isScoreVisible) {
                val msg = "[TARGET ${activeDare.targetScore}+ PTS] ${activeDare.title.take(24)} | Fail: ${activeDare.penaltyDesc.take(22)}"
                g2.font = Font("Segoe UI", Font.BOLD, 11)
                val mw = g2.fontMetrics.stringWidth(msg)
                val pillW = (mw + 40f).coerceAtMost((w - 48f).coerceAtLeast(240f))
                val pillH = 26f
                val pillX = w - pillW - 24f
                val pillY = 72f
                g2.color = Color(42, 12, 22, 235)
                g2.fill(RoundRectangle2D.Float(pillX, pillY, pillW, pillH, 13f, 13f))
                g2.color = Color(0xFF, 0x52, 0x52)
                g2.stroke = BasicStroke(1.5f)
                g2.draw(RoundRectangle2D.Float(pillX, pillY, pillW, pillH, 13f, 13f))
                DesktopIcons.drawShieldIcon(g2, pillX + 15f, pillY + pillH / 2f, 13f, Color(0xFF, 0x52, 0x52))
                g2.color = Color(0xFF, 0xE0, 0x82)
                g2.drawString(msg, pillX + 28f, pillY + 17f)
            }

            val duet = midiPlayer.scoreEngine.duetBattleState.value
            val showDuet = (stageSettings.isDuetBattleEnabled || duet.isTrackBattleOverride) && duet.isEnabled && !state.isScoreVisible
            if (showDuet) {
                val boxW = (w * 0.50f).coerceIn(380f, 620f)
                val boxH = 56f
                val boxX = (w - boxW) / 2f
                val boxY = 72f
                g2.color = Color(13, 19, 34, 228)
                g2.fill(RoundRectangle2D.Float(boxX, boxY, boxW, boxH, 12f, 12f))
                g2.color = Color(40, 55, 80)
                g2.stroke = BasicStroke(1.4f)
                g2.draw(RoundRectangle2D.Float(boxX, boxY, boxW, boxH, 12f, 12f))

                g2.font = Font("Segoe UI", Font.BOLD, 12)
                g2.color = Color(0x00, 0xF5, 0xFF)
                g2.drawString("${duet.player1Name} (${duet.player1Score})", boxX + 14f, boxY + 20f)

                val p2Txt = "(${duet.player2Score}) ${duet.player2Name}"
                val p2w = g2.fontMetrics.stringWidth(p2Txt)
                g2.color = Color(0xFF, 0x52, 0x52)
                g2.drawString(p2Txt, boxX + boxW - p2w - 14f, boxY + 20f)

                g2.font = Font("Segoe UI", Font.BOLD, 10)
                g2.color = Color(0x00, 0xF5, 0xFF)
                g2.drawString("P1 VOTES: ${midiPlayer.battleVoteManager.votes1}", boxX + 14f, boxY + 42f)

                val p2v = "P2 VOTES: ${midiPlayer.battleVoteManager.votes2}"
                val p2vw = g2.fontMetrics.stringWidth(p2v)
                g2.color = Color(0xFF, 0x8A, 0x80)
                g2.drawString(p2v, boxX + boxW - p2vw - 14f, boxY + 42f)

                val pitchState = midiPlayer.pitchScorer.scoreState.value
                val orbColor = when {
                    !pitchState.isSinging -> Color(0x37, 0x47, 0x4F)
                    pitchState.rating == "PERFECT" -> Color(0xFF, 0xD7, 0x00)
                    pitchState.rating == "GOOD" -> Color(0x00, 0xE6, 0x76)
                    else -> Color(0x00, 0xF5, 0xFF)
                }
                val orbX = boxX + (boxW / 2f) - 34f
                val orbY = boxY + 32f
                g2.color = orbColor
                g2.fill(Ellipse2D.Float(orbX, orbY, 10f, 10f))
                g2.color = Color(200, 215, 235)
                val orbLabel = if (pitchState.isSinging && pitchState.singerNoteName != "--") "VOICE ${pitchState.singerNoteName}" else "MIC READY"
                g2.drawString(orbLabel, orbX + 15f, boxY + 41f)
            }
        }

        private fun drawStageIntroAndUpNextSwing(g2: Graphics2D, w: Int, h: Int, state: DesktopMidiPlayer.State) {
            val song = state.currentSong
            val livePosMs = if (state.isPlaying) {
                DesktopAudioEngine.getPlaybackPositionMs(state.currentPositionMs)
            } else {
                state.currentPositionMs
            }
            val firstLyricMs = state.lyricsData.lines.firstOrNull()?.timestampMs ?: Long.MAX_VALUE
            val introCutoffMs = DesktopSongIntroTimingHelper.calculateCutoffMs(firstLyricMs)
            val showIntro = DesktopSongIntroTimingHelper.shouldShowIntro(
                isSongActive = state.isPlaying && song != null && !state.isScoreVisible,
                currentPositionMs = livePosMs,
                cutoffMs = introCutoffMs
            )

            if (showIntro && song != null) {
                val boxW = (w * 0.36f).coerceIn(290f, 440f)
                val boxH = 66f
                val boxX = (w - boxW) / 2f
                val boxY = 68f
                g2.color = Color(12, 18, 34, 240)
                g2.fill(RoundRectangle2D.Float(boxX, boxY, boxW, boxH, 14f, 14f))
                g2.color = Color(0xFF, 0xD7, 0x00)
                g2.stroke = BasicStroke(1.6f)
                g2.draw(RoundRectangle2D.Float(boxX, boxY, boxW, boxH, 14f, 14f))

                g2.font = Font("Segoe UI", Font.BOLD, 10)
                g2.color = Color(0x00, 0xE5, 0xFF)
                val hdr = "NEXT ON STAGE"
                val hw = g2.fontMetrics.stringWidth(hdr)
                g2.drawString(hdr, boxX + (boxW - hw) / 2f, boxY + 17f)

                val rawSinger = state.currentSinger?.trim()?.takeIf { it.isNotBlank() } ?: "NOW SINGING"
                g2.font = Font("Segoe UI", Font.BOLD, 16)
                g2.color = Color(0xFF, 0xD7, 0x00)
                val singerLine = clipTextToWidth(rawSinger, g2.fontMetrics, boxW - 44f)
                val sw = g2.fontMetrics.stringWidth(singerLine)
                DesktopIcons.drawMicIcon(g2, boxX + (boxW - sw) / 2f - 18f, boxY + 25f, 13f, Color(0xFF, 0xD7, 0x00))
                g2.drawString(singerLine, boxX + (boxW - sw) / 2f, boxY + 38f)

                val rawSongLine = if (song.artist.isNotBlank()) "${song.title} - ${song.artist}" else song.title
                g2.font = Font("Segoe UI", Font.BOLD, 12)
                g2.color = Color.WHITE
                val songLine = clipTextToWidth(rawSongLine, g2.fontMetrics, boxW - 28f)
                val lw = g2.fontMetrics.stringWidth(songLine)
                g2.drawString(songLine, boxX + (boxW - lw) / 2f, boxY + 57f)
                return
            }

            val nextQueued = server?.reservationQueue?.firstOrNull()
            val showUpNext = DesktopUpNextHelper.shouldShowUpNext(
                isPlaying = state.isPlaying,
                isScoreVisible = state.isScoreVisible,
                currentPositionMs = livePosMs,
                durationMs = state.durationMs,
                hasNextSong = nextQueued != null,
                isIntroVisible = showIntro
            )
            if (showUpNext && nextQueued != null) {
                val singerPrefix = nextQueued.singerName.trim().takeIf { it.isNotBlank() }?.let { "$it - " } ?: ""
                val msg = "UP NEXT: $singerPrefix'${nextQueued.title}' - GRAB THE MIC!"
                g2.font = Font("Segoe UI", Font.BOLD, 14)
                val mw = g2.fontMetrics.stringWidth(msg)
                val pillW = (mw + 52f).coerceIn(280f, (w - 64f).coerceAtLeast(280f))
                val pillH = 38f
                val pillX = (w - pillW) / 2f
                val pillY = 76f
                g2.color = Color(11, 19, 38, 240)
                g2.fill(RoundRectangle2D.Float(pillX, pillY, pillW, pillH, 19f, 19f))
                g2.color = Color(0x00, 0xE5, 0xFF)
                g2.stroke = BasicStroke(1.8f)
                g2.draw(RoundRectangle2D.Float(pillX, pillY, pillW, pillH, 19f, 19f))
                DesktopIcons.drawMicIcon(g2, pillX + 14f, pillY + 11f, 15f, Color(0xFF, 0xD7, 0x00))
                g2.color = Color.WHITE
                g2.drawString(msg, pillX + 36f, pillY + 24f)
            }
        }

        private fun drawLiveReactionsSwing(g2: Graphics2D, w: Int, h: Int) {
            val srv = server ?: return
            val nowMs = System.currentTimeMillis()
            val (reactions, combo) = srv.getActiveLiveReactions(nowMs)
            val oldComp = g2.composite
            for (r in reactions) {
                val ageMs = (nowMs - r.timestampMs).coerceAtLeast(0L)
                val frac = (ageMs / 2500f).coerceIn(0f, 1f)
                if (frac >= 1f) continue
                val alpha = when {
                    frac < 0.15f -> (frac / 0.15f).coerceIn(0f, 1f)
                    frac > 0.70f -> (1f - (frac - 0.70f) / 0.30f).coerceIn(0f, 1f)
                    else -> 1f
                }
                g2.composite = AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha)
                val rx = ((w * r.startXFraction) + (sin(frac * 3.0 * PI) * 26.0).toFloat()).coerceIn(40f, (w - 84f).coerceAtLeast(40f))
                val ry = (h * 0.84f) - (frac * h * 0.60f)

                g2.color = Color(14, 20, 36, 230)
                g2.fill(Ellipse2D.Float(rx - 22f, ry - 22f, 44f, 44f))
                g2.color = Color(0xFF, 0xD7, 0x00)
                g2.stroke = BasicStroke(2f)
                g2.draw(Ellipse2D.Float(rx - 22f, ry - 22f, 44f, 44f))

                when (r.type) {
                    DesktopLiveReactionType.FIRE, DesktopLiveReactionType.PARTY ->
                        DesktopIcons.drawFireIcon(g2, rx, ry, 20f, Color(0xFF, 0x91, 0x00))
                    DesktopLiveReactionType.HEART ->
                        DesktopIcons.drawHeartIcon(g2, rx, ry, 20f, Color(0xFF, 0x40, 0x81))
                    DesktopLiveReactionType.CROWN ->
                        DesktopIcons.drawCrownIcon(g2, rx, ry, 20f, Color(0xFF, 0xD7, 0x00))
                    else ->
                        DesktopIcons.drawStarIcon(g2, rx, ry, 20f, Color(0x00, 0xF5, 0xA0))
                }
                val sender = r.senderName?.trim()?.takeIf { it.isNotBlank() }
                if (sender != null) {
                    g2.font = Font("Segoe UI", Font.BOLD, 11)
                    val sw = g2.fontMetrics.stringWidth(sender)
                    g2.color = Color(0x00, 0xF5, 0xA0)
                    g2.drawString(sender, rx - sw / 2f, ry + 36f)
                }
            }
            g2.composite = oldComp

            if (combo >= 3) {
                val text = "${combo}x HYPE!"
                g2.font = Font("Segoe UI", Font.BOLD, 15)
                val tw = g2.fontMetrics.stringWidth(text)
                val pillW = tw + 44f
                val pillH = 34f
                val pillX = w - pillW - 28f
                val pillY = h - pillH - 72f
                g2.paint = GradientPaint(pillX, pillY, Color(0xD5, 0x00, 0x00), pillX + pillW, pillY, Color(0xFF, 0xB3, 0x00))
                g2.fill(RoundRectangle2D.Float(pillX, pillY, pillW, pillH, 16f, 16f))
                g2.color = Color.WHITE
                g2.stroke = BasicStroke(1.5f)
                g2.draw(RoundRectangle2D.Float(pillX, pillY, pillW, pillH, 16f, 16f))
                DesktopIcons.drawFireIcon(g2, pillX + 18f, pillY + pillH / 2f, 15f, Color.WHITE)
                g2.drawString(text, pillX + 32f, pillY + 22f)
            }
        }

        private fun drawGreetingMarqueeSwing(g2: Graphics2D, w: Int, h: Int) {
            val srv = server ?: return
            val nowMs = System.currentTimeMillis()
            val (greeting, _) = srv.getActiveGreetingState(nowMs)
            if (greeting == null) return

            val isCheckIn = greeting.type == DesktopLiveGreetingType.CHECK_IN
            val barX = 32f
            val barW = (w - 64f).coerceAtLeast(280f)
            val barH = 44f
            val barY = h - barH - 16f

            g2.color = Color(15, 23, 42, 240)
            g2.fill(RoundRectangle2D.Float(barX, barY, barW, barH, 22f, 22f))
            g2.color = if (isCheckIn) Color(0x00, 0xE6, 0x76) else Color(0xFF, 0xD7, 0x00)
            g2.stroke = BasicStroke(1.8f)
            g2.draw(RoundRectangle2D.Float(barX, barY, barW, barH, 22f, 22f))

            val badgeW = 104f
            g2.color = if (isCheckIn) Color(0x00, 0xE6, 0x76) else Color(0xFF, 0xB3, 0x00)
            g2.fill(RoundRectangle2D.Float(barX + 8f, barY + 8f, badgeW, barH - 16f, 10f, 10f))
            DesktopIcons.drawEnvelopeIcon(g2, barX + 16f, barY + 14f, 14f, Color.BLACK)
            g2.font = Font("Segoe UI", Font.BOLD, 11)
            g2.color = Color.BLACK
            g2.drawString(if (isCheckIn) "WELCOME" else "GREETING", barX + 34f, barY + 26f)

            val senderSuffix = if (!greeting.senderName.isNullOrBlank() && !isCheckIn) {
                " -- from ${greeting.senderName.trim()}"
            } else ""
            val msg = "${greeting.message.trim()}$senderSuffix"
            val clipX = (barX + badgeW + 18f).toInt()
            val clipW = (barW - badgeW - 30f).toInt().coerceAtLeast(80)
            val oldClip = g2.clip
            g2.clipRect(clipX, barY.toInt(), clipW, barH.toInt())
            g2.font = Font("Segoe UI", Font.BOLD, 15)
            g2.color = Color.WHITE
            val textW = g2.fontMetrics.stringWidth(msg)
            val elapsed = (nowMs - greeting.timestampMs).coerceAtLeast(0L)
            val totalSpan = clipW + textW + 48
            val tx = clipX + clipW - (((elapsed / 1000.0) * 105.0) % totalSpan).toInt()
            g2.drawString(msg, tx, (barY + 28f).toInt())
            g2.clip = oldClip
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
                DesktopIcons.drawCloseIcon(g2, cx, cy, 7f, Color.WHITE)
            }

            // Horizontal Accent Separator
            g2.color = Color(40, 55, 80)
            g2.drawLine(drawerX.toInt() + 10, 52, (drawerX + drawerW - 10).toInt(), 52)

            // Render Active Tab
            when (drawerTab) {
                0 -> drawTabKeypad(g2, drawerX, drawerW, state)
                1 -> drawTabSearch(g2, drawerX, drawerW)
                2 -> drawTabQueue(g2, drawerX, drawerW)
                3 -> drawTabSettings(g2, drawerX, drawerW, drawerH, state)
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
                arrayOf("1", "2", "3", "CHEER"),
                arrayOf("4", "5", "6", "RSV LIST"),
                arrayOf("7", "8", "9", "BGV"),
                arrayOf("RESERVE", "0", "CANCEL", "PRIORITY")
            )

            for (r in 0..3) {
                for (c in 0..3) {
                    val bx = dx + 18 + c * (btnW + gapX)
                    val by = startGridY + r * (btnH + gapY)
                    val lbl = labels[r][c]

                    val (topClr, botClr, rimClr) = when (lbl) {
                        "RESERVE" -> Triple(Color(0x2E, 0x8B, 0x57), Color(0x14, 0x52, 0x2A), Color(0x00, 0xF5, 0xA0))
                        "CANCEL" -> Triple(Color(0xF5, 0x7C, 0x00), Color(0xA0, 0x40, 0x00), Color(0xFF, 0xB7, 0x4D))
                        "CHEER" -> Triple(Color(0xD8, 0x1B, 0x60), Color(0x88, 0x0E, 0x4F), Color(0xFF, 0x40, 0x81))
                        "RSV LIST" -> Triple(Color(0x8E, 0x24, 0xAA), Color(0x4A, 0x14, 0x8C), Color(0xBA, 0x68, 0xC8))
                        "BGV" -> Triple(Color(0x00, 0xAC, 0xC1), Color(0x00, 0x60, 0x64), Color(0x00, 0xF5, 0xFF))
                        "PRIORITY" -> Triple(Color(0x1E, 0x88, 0xE5), Color(0x0D, 0x47, 0xA1), Color(0x64, 0xB5, 0xF6))
                        else -> Triple(Color(0x26, 0x35, 0x50), Color(0x12, 0x1A, 0x28), Color(0x45, 0x5A, 0x7E))
                    }

                    val iconLeading = (lbl == "RESERVE")
                    val iconDrawer: ((Float, Float, Float, Color) -> Unit)? = when (lbl) {
                        "CHEER" -> { ix, iy, sz, clr -> DesktopIcons.drawMusicNoteIcon(g2, ix, iy, sz, clr) }
                        "RSV LIST" -> { ix, iy, sz, clr -> DesktopIcons.drawListIcon(g2, ix, iy, sz, clr) }
                        "BGV" -> { ix, iy, sz, clr -> DesktopIcons.drawFilmIcon(g2, ix, iy, sz, clr) }
                        "RESERVE" -> { ix, iy, sz, clr -> DesktopIcons.drawPlusIcon(g2, ix + sz / 2f, iy + sz / 2f, sz / 2f, clr) }
                        "CANCEL" -> { ix, iy, sz, clr -> DesktopIcons.drawCloseIcon(g2, ix + sz / 2f, iy + sz / 2f, sz / 2f, clr) }
                        "PRIORITY" -> { ix, iy, sz, clr -> DesktopIcons.drawStarIcon(g2, ix + sz / 2f, iy + sz / 2f, sz, clr) }
                        else -> null
                    }

                    draw3DButton(
                        g2, text = lbl, x = bx, y = by, w = btnW, h = btnH,
                        topColor = topClr, bottomColor = botClr, rimColor = rimClr,
                        textColor = Color.WHITE,
                        fontSize = if (lbl.length > 2) 11 else 20,
                        iconSize = 11f,
                        iconLeading = iconLeading,
                        iconDrawer = iconDrawer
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
            val previewText = song?.let { "${it.title.take(20)} - ${it.artist.take(14)}" } ?: "Dial 6-digit song #"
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
                    g2.fillRect((dx + 46 + cw + 3).toInt(), (sy + 10).toInt(), 2, 16)
                }
            } else {
                g2.color = Color.WHITE
                val displayQuery = if (searchQuery.length > 28) searchQuery.takeLast(28) else searchQuery
                g2.drawString(displayQuery, dx + 46, sy + 23)
                if (isCursorOn) {
                    val cw = g2.fontMetrics.stringWidth(displayQuery)
                    g2.color = Color(0xFF, 0xE6, 0x00)
                    g2.fillRect((dx + 46 + cw + 3).toInt(), (sy + 10).toInt(), 2, 16)
                }

                // Clear Button [ X ] on Right Side of Search Bar
                draw3DCircleButton(
                    g2, dx + 350, sy + 6, 24f,
                    topColor = Color(0xEF, 0x53, 0x50),
                    bottomColor = Color(0xC6, 0x28, 0x28),
                    rimColor = Color(0xFF, 0x8A, 0x80)
                ) { cx, cy ->
                    DesktopIcons.drawCloseIcon(g2, cx, cy, 6f, Color.WHITE)
                }
            }

            // 2. Quick Filter & Category Chips at Y = 96..118
            val chipSpecs = listOf(
                Triple("ALL", searchFilterMode == "ALL" && searchCategory.isEmpty(), Color(0x00, 0xF5, 0xFF)),
                Triple("FAV", searchFilterMode == "FAVORITES", Color(0xFF, 0xD7, 0x00)),
                Triple("REC", searchFilterMode == "RECENT", Color(0x00, 0xF5, 0xA0)),
                Triple("POP", searchCategory == "popular", Color(0x00, 0xBF, 0xFF)),
                Triple("OPM", searchCategory == "opm", Color(0xFF, 0x91, 0x00)),
                Triple("ROCK", searchCategory == "rock90s", Color(0xFF, 0x52, 0x52)),
                Triple("DUET", searchCategory == "duet", Color(0xE0, 0x40, 0xFB)),
                Triple("BLLD", searchCategory == "hugot", Color(0x64, 0xB5, 0xF6))
            )
            for (i in chipSpecs.indices) {
                val (label, isActive, accent) = chipSpecs[i]
                val cx = dx + 18f + (i * 46f)
                draw3DButton(
                    g2, text = label, x = cx, y = 96f, w = 43f, h = 22f,
                    topColor = if (isActive) Color(accent.red / 3, accent.green / 3, accent.blue / 3) else Color(0x1E, 0x28, 0x3D),
                    bottomColor = Color(0x10, 0x16, 0x24),
                    rimColor = if (isActive) accent else Color(0x32, 0x44, 0x62),
                    textColor = if (isActive) accent else Color(175, 190, 210),
                    fontSize = 9, isPressed = isActive, cornerRadius = 5f
                )
            }

            // 3. A-Z + # Letter Paging Strip at Y = 122..158 (2 rows x 14 buttons)
            val row1Letters = listOf("ALL", "A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L", "M")
            val row2Letters = listOf("N", "O", "P", "Q", "R", "S", "T", "U", "V", "W", "X", "Y", "Z", "#")
            for (col in row1Letters.indices) {
                val lt = row1Letters[col]
                val sel = searchLetter == lt
                draw3DButton(
                    g2, text = lt, x = dx + 18f + (col * 26f), y = 122f, w = 24f, h = 17f,
                    topColor = if (sel) Color(0x00, 0x60, 0x64) else Color(0x1A, 0x23, 0x36),
                    bottomColor = Color(0x0E, 0x14, 0x20),
                    rimColor = if (sel) Color(0x00, 0xF5, 0xFF) else Color(0x2B, 0x3B, 0x56),
                    textColor = if (sel) Color(0x00, 0xF5, 0xFF) else Color(165, 180, 200),
                    fontSize = 8, isPressed = sel, cornerRadius = 4f
                )
            }
            for (col in row2Letters.indices) {
                val lt = row2Letters[col]
                val sel = searchLetter == lt
                draw3DButton(
                    g2, text = lt, x = dx + 18f + (col * 26f), y = 141f, w = 24f, h = 17f,
                    topColor = if (sel) Color(0x00, 0x60, 0x64) else Color(0x1A, 0x23, 0x36),
                    bottomColor = Color(0x0E, 0x14, 0x20),
                    rimColor = if (sel) Color(0x00, 0xF5, 0xFF) else Color(0x2B, 0x3B, 0x56),
                    textColor = if (sel) Color(0x00, 0xF5, 0xFF) else Color(165, 180, 200),
                    fontSize = 8, isPressed = sel, cornerRadius = 4f
                )
            }

            // 4. Status & Paging Control Bar at y = 162f (7 items per page)
            val totalCount = searchResults.size
            val startIdx = if (totalCount == 0) 0 else searchScrollOffset + 1
            val endIdx = (searchScrollOffset + 7).coerceAtMost(totalCount)
            val counterText = if (totalCount == 0) "NO MATCHES FOUND" else "SONGS: $startIdx-$endIdx OF $totalCount"

            g2.font = Font("Segoe UI", Font.BOLD, 11)
            g2.color = Color(0xFF, 0xE6, 0x00)
            g2.drawString(counterText, dx + 22, 178f)

            // Paging Buttons [ Up ] and [ Down ]
            val canScrollUp = searchScrollOffset > 0
            val canScrollDown = searchScrollOffset + 7 < totalCount
            draw3DButton(
                g2, text = "", x = dx + 280, y = 162f, w = 45f, h = 24f,
                topColor = if (canScrollUp) Color(0x28, 0x38, 0x54) else Color(0x18, 0x20, 0x2E),
                bottomColor = if (canScrollUp) Color(0x14, 0x1E, 0x30) else Color(0x0E, 0x14, 0x20),
                rimColor = if (canScrollUp) Color(0x00, 0xF5, 0xFF) else Color(0x26, 0x33, 0x48),
                textColor = if (canScrollUp) Color.WHITE else Color(90, 105, 125),
                fontSize = 11, cornerRadius = 5f,
                iconSize = 10f
            ) { ix, iy, sz, clr ->
                DesktopIcons.drawArrowUpIcon(g2, ix + sz / 2f, iy + sz / 2f, sz, clr)
            }
            draw3DButton(
                g2, text = "", x = dx + 335, y = 162f, w = 45f, h = 24f,
                topColor = if (canScrollDown) Color(0x28, 0x38, 0x54) else Color(0x18, 0x20, 0x2E),
                bottomColor = if (canScrollDown) Color(0x14, 0x1E, 0x30) else Color(0x0E, 0x14, 0x20),
                rimColor = if (canScrollDown) Color(0x00, 0xF5, 0xFF) else Color(0x26, 0x33, 0x48),
                textColor = if (canScrollDown) Color.WHITE else Color(90, 105, 125),
                fontSize = 11, cornerRadius = 5f,
                iconSize = 10f
            ) { ix, iy, sz, clr ->
                DesktopIcons.drawArrowDownIcon(g2, ix + sz / 2f, iy + sz / 2f, sz, clr)
            }

            // 5. Results List with 3D Row Cards (7 items visible per page)
            val startY = 190
            val rowH = 48
            val visibleResults = searchResults.drop(searchScrollOffset).take(7)
            for (i in visibleResults.indices) {
                val ry = startY + (i * rowH)
                val s = visibleResults[i]
                val isFav = repository.isFavorite(s.songNumber)

                g2.color = Color(0, 0, 0, 80)
                g2.fill(RoundRectangle2D.Float(dx + 18, ry.toFloat() + 2f, 364f, 44f, 8f, 8f))
                g2.paint = GradientPaint(dx + 18, ry.toFloat(), Color(0x1F, 0x2A, 0x40), dx + 18, (ry + 44).toFloat(), Color(0x11, 0x18, 0x28))
                g2.fill(RoundRectangle2D.Float(dx + 18, ry.toFloat(), 364f, 44f, 8f, 8f))
                g2.color = Color(40, 55, 80)
                g2.stroke = BasicStroke(1f)
                g2.draw(RoundRectangle2D.Float(dx + 18, ry.toFloat(), 364f, 44f, 8f, 8f))

                // Favorite Star Toggle
                DesktopIcons.drawStarIcon(
                    g2, dx + 32f, ry + 22f, 13f,
                    if (isFav) Color(0xFF, 0xD7, 0x00) else Color(75, 92, 118)
                )

                g2.font = Font("Courier New", Font.BOLD, 10)
                g2.color = Color(0x00, 0xF5, 0xA0)
                g2.drawString("#${String.format("%06d", s.songNumber)}", dx + 46, ry + 16f)

                g2.font = Font("Segoe UI", Font.BOLD, 11)
                g2.color = Color.WHITE
                g2.drawString(s.title.take(15), dx + 100, ry + 16f)

                g2.font = Font("Segoe UI", Font.PLAIN, 10)
                g2.color = Color(160, 175, 195)
                g2.drawString(s.artist.take(18), dx + 46, ry + 32f)

                // EDT Button
                draw3DButton(
                    g2, text = "EDT", x = dx + 212f, y = ry + 9f, w = 32f, h = 26f,
                    topColor = Color(0x28, 0x38, 0x54), bottomColor = Color(0x14, 0x1E, 0x30),
                    rimColor = Color(0x64, 0xB5, 0xF6), textColor = Color(0x64, 0xB5, 0xF6),
                    fontSize = 9, cornerRadius = 5f
                )

                // HID Button
                draw3DButton(
                    g2, text = "HID", x = dx + 248f, y = ry + 9f, w = 32f, h = 26f,
                    topColor = Color(0x42, 0x22, 0x2E), bottomColor = Color(0x26, 0x12, 0x1A),
                    rimColor = Color(0xFF, 0x8A, 0x80), textColor = Color(0xFF, 0x8A, 0x80),
                    fontSize = 9, cornerRadius = 5f
                )

                // 3D +RSV Button
                draw3DButton(
                    g2, text = "+RSV", x = dx + 284f, y = ry + 9f, w = 48f, h = 26f,
                    topColor = Color(0x2E, 0x8B, 0x57), bottomColor = Color(0x14, 0x52, 0x2A),
                    rimColor = Color(0x00, 0xF5, 0xA0), fontSize = 10, cornerRadius = 5f
                )

                // 3D Sing Button
                draw3DButton(
                    g2, text = "Sing", x = dx + 336f, y = ry + 9f, w = 46f, h = 26f,
                    topColor = Color(0x00, 0xAC, 0xC1), bottomColor = Color(0x00, 0x60, 0x64),
                    rimColor = Color(0x00, 0xF5, 0xFF), fontSize = 10, cornerRadius = 5f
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
                    g2, text = "", x = dx + 280, y = 58f, w = 45f, h = 26f,
                    topColor = if (canUp) Color(0x28, 0x38, 0x54) else Color(0x18, 0x20, 0x2E),
                    bottomColor = if (canUp) Color(0x14, 0x1E, 0x30) else Color(0x0E, 0x14, 0x20),
                    rimColor = if (canUp) Color(0x00, 0xF5, 0xFF) else Color(0x26, 0x33, 0x48),
                    textColor = if (canUp) Color.WHITE else Color(90, 105, 125),
                    fontSize = 11, cornerRadius = 5f,
                    iconSize = 10f
                ) { ix, iy, sz, clr ->
                    DesktopIcons.drawArrowUpIcon(g2, ix + sz / 2f, iy + sz / 2f, sz, clr)
                }
                draw3DButton(
                    g2, text = "", x = dx + 335, y = 58f, w = 45f, h = 26f,
                    topColor = if (canDown) Color(0x28, 0x38, 0x54) else Color(0x18, 0x20, 0x2E),
                    bottomColor = if (canDown) Color(0x14, 0x1E, 0x30) else Color(0x0E, 0x14, 0x20),
                    rimColor = if (canDown) Color(0x00, 0xF5, 0xFF) else Color(0x26, 0x33, 0x48),
                    textColor = if (canDown) Color.WHITE else Color(90, 105, 125),
                    fontSize = 11, cornerRadius = 5f,
                    iconSize = 10f
                ) { ix, iy, sz, clr ->
                    DesktopIcons.drawArrowDownIcon(g2, ix + sz / 2f, iy + sz / 2f, sz, clr)
                }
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
                    val displayTitle = if (q.title.length > 15) q.title.take(13) + "..." else q.title
                    g2.drawString(displayTitle, dx + 54, ry + 18f)

                    // Subtitle: Artist & Singer Attribution Badge
                    g2.font = Font("Segoe UI", Font.PLAIN, 10)
                    val displayArtist = if (q.artist.isNotBlank() && q.artist != "Unknown") q.artist.take(12) else ""
                    val subtitle = if (displayArtist.isNotEmpty()) "$displayArtist | Singer: ${q.singerName.take(10)}" else "Singer: ${q.singerName.take(14)}"
                    g2.color = Color(160, 180, 205)
                    g2.drawString(subtitle, dx + 54, ry + 34f)

                    // 3D Play / Sing Now Button (Exact click bounds x in 250..292)
                    draw3DButton(
                        g2, text = "", x = dx + 250, y = ry + 8, w = 40f, h = 28f,
                        topColor = Color(0x00, 0xAC, 0xC1), bottomColor = Color(0x00, 0x60, 0x64),
                        rimColor = Color(0x00, 0xF5, 0xFF), fontSize = 12, cornerRadius = 6f,
                        iconSize = 11f
                    ) { ix, iy, sz, clr ->
                        DesktopIcons.drawPlayIcon(g2, ix, iy, sz, clr)
                    }

                    // 3D Remove Button (Exact click bounds x in 298..340)
                    draw3DButton(
                        g2, text = "", x = dx + 298, y = ry + 8, w = 40f, h = 28f,
                        topColor = Color(0xD8, 0x1B, 0x60), bottomColor = Color(0x88, 0x0E, 0x4F),
                        rimColor = Color(0xFF, 0x40, 0x81), fontSize = 12, cornerRadius = 6f,
                        iconSize = 11f
                    ) { ix, iy, sz, clr ->
                        DesktopIcons.drawCloseIcon(g2, ix + sz / 2f, iy + sz / 2f, sz / 2f, clr)
                    }

                    // 3D Priority Up Button (Exact click bounds x in 346..382)
                    draw3DButton(
                        g2, text = "", x = dx + 346, y = ry + 8, w = 34f, h = 28f,
                        topColor = Color(0xF5, 0x7C, 0x00), bottomColor = Color(0xA0, 0x40, 0x00),
                        rimColor = Color(0xFF, 0xB7, 0x4D), fontSize = 12, cornerRadius = 6f,
                        iconSize = 10f
                    ) { ix, iy, sz, clr ->
                        DesktopIcons.drawArrowUpIcon(g2, ix + sz / 2f, iy + sz / 2f, sz, clr)
                    }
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
        private fun drawTabSettings(g2: Graphics2D, dx: Float, dw: Float, dh: Float, state: DesktopMidiPlayer.State) {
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

            val viewTop = 94
            val viewH = (dh - viewTop - 12f).toInt().coerceAtLeast(180)
            val t0Layout = computeTab0Layout()
            val contentTotalBottom = when (catTab) {
                0 -> t0Layout.totalBottom
                1 -> DesktopStageAudioExtrasDrawer.computeAudioTabTotalBottom(midiPlayer.performanceRecorder)
                else -> 764
            }
            settingsMaxScroll = (contentTotalBottom - (viewTop + viewH)).coerceAtLeast(0)
            if (settingsScrollOffset > settingsMaxScroll) {
                settingsScrollOffset = settingsMaxScroll
            }

            val scrollG2 = g2.create() as Graphics2D
            try {
                scrollG2.clipRect(dx.toInt(), viewTop, dw.toInt(), viewH)
                scrollG2.translate(0, -settingsScrollOffset)

                when (catTab) {
                    0 -> { // DISPLAY & VIDEO (BGV) + LYRICS ADJUSTER & STYLE
                        drawSettingsSectionCard(scrollG2, dx + 10f, 98f, 380f, 212f, "DISPLAY & STAGE VIDEO", Color(0x00, 0xF5, 0xFF)) { ix, iy ->
                            DesktopIcons.drawFilmIcon(scrollG2, ix, iy, 12f, Color(0x00, 0xF5, 0xFF))
                        }

                        val bgvLabel = if (stageSettings.isBgvEnabled) "ON" else "OFF"
                        val bgvColor = if (stageSettings.isBgvEnabled) Color(0x00, 0xE6, 0x76) else Color(140, 155, 175)
                        draw3DCompactSettingRow(scrollG2, dx, 132f, "Background Video", bgvLabel, bgvColor)

                        val dimPct = (stageSettings.bgvDimmerLevel * 100).toInt()
                        val dimLabel = if (dimPct <= 5) "0% (Crisp)" else if (dimPct in 35..45) "$dimPct% (Balanced)" else "$dimPct% (Dark)"
                        val dimColor = if (dimPct in 35..45) Color(0xFF, 0xE6, 0x00) else Color(0x00, 0xF5, 0xFF)
                        draw3DCompactSettingRow(scrollG2, dx, 176f, "Video BGV Dimmer", dimLabel, dimColor)

                        val stageLabel = if (stageSettings.is10FootStageModeEnabled) "ON (Auto-Hide)" else "OFF (Fixed)"
                        val stageColor = if (stageSettings.is10FootStageModeEnabled) Color(0x00, 0xF5, 0xFF) else Color(140, 155, 175)
                        draw3DCompactSettingRow(scrollG2, dx, 220f, "10-Foot Stage Mode", stageLabel, stageColor)

                        val bgvShort = currentBgvName.take(12)
                        draw3DActionSettingRow(scrollG2, dx, 264f, "BGV: $bgvShort", "Next Video >", Color(0x00, 0xF5, 0xFF))

                        // Section Card 2: LYRICS ADJUSTER & STYLE
                        drawSettingsSectionCard(scrollG2, dx + 10f, 320f, 380f, 420f, "LYRICS ADJUSTER & STYLE", Color(0x00, 0xBF, 0xFF)) { ix, iy ->
                            DesktopIcons.drawStarIcon(scrollG2, ix + 6f, iy + 6f, 12f, Color(0x00, 0xBF, 0xFF))
                        }
                        draw3DButton(
                            scrollG2, text = "Reset", x = dx + 306f, y = 326f, w = 72f, h = 22f,
                            topColor = Color(0x28, 0x38, 0x54), bottomColor = Color(0x14, 0x1E, 0x30),
                            rimColor = Color(0x00, 0xBF, 0xFF), textColor = Color(0x00, 0xBF, 0xFF),
                            fontSize = 10, cornerRadius = 5f
                        )

                        val lyricScale = stageSettings.lyricFontScale.coerceIn(0.60f, 2.00f)
                        draw3DSliderSettingRow(
                            scrollG2, dx, 354f,
                            title = "Lyric Size",
                            valueText = DesktopStageSettingsManager.formatLyricSizeLabel(lyricScale),
                            fraction = ((lyricScale - 0.60f) / 1.40f).coerceIn(0f, 1f),
                            accentColor = Color(0x29, 0xB6, 0xF6)
                        )

                        val lyricPos = stageSettings.lyricVerticalPos.coerceIn(0.0f, 1.0f)
                        draw3DSliderSettingRow(
                            scrollG2, dx, 404f,
                            title = "Lyric Vertical Position",
                            valueText = DesktopStageSettingsManager.formatLyricVerticalPosLabel(lyricPos),
                            fraction = lyricPos,
                            accentColor = Color(0xFF, 0xD7, 0x00)
                        )

                        val syncOffsetMs = stageSettings.lyricSyncOffsetMs.coerceIn(-250, 250)
                        draw3DSliderSettingRow(
                            scrollG2, dx, 454f,
                            title = "Lyric Sync Offset",
                            valueText = DesktopStageSettingsManager.formatLyricSyncOffsetLabel(syncOffsetMs),
                            fraction = ((syncOffsetMs + 250f) / 500f).coerceIn(0f, 1f),
                            accentColor = Color(0x00, 0xF5, 0xFF)
                        )

                        val scrimLevel = stageSettings.effectiveLyricScrimLevel.coerceIn(0f, 1f)
                        val scrimLabel = DesktopStageSettingsManager.formatLyricScrimLabel(scrimLevel)
                        draw3DSliderSettingRow(
                            scrollG2, dx, 504f,
                            title = "Lyric Contrast Scrim",
                            valueText = scrimLabel,
                            fraction = scrimLevel,
                            accentColor = Color(0x00, 0xE6, 0x76)
                        )

                        val activePreset = stageSettings.resolvedStylePreset
                        val presetColor = try {
                            Color.decode(if (activePreset == LyricStylePreset.BOSSING_CLASSIC) "#2979FF" else activePreset.activeHex)
                        } catch (_: Exception) {
                            Color(0x00, 0xF5, 0xFF)
                        }
                        draw3DCompactSettingRow(scrollG2, dx, 554f, "Lyric Style Preset", activePreset.displayName, presetColor)

                        val paletteY = 598f
                        scrollG2.color = Color(16, 24, 40)
                        scrollG2.fill(RoundRectangle2D.Float(dx + 16f, paletteY, 368f, 38f, 8f, 8f))
                        scrollG2.color = Color(35, 50, 75)
                        scrollG2.stroke = BasicStroke(1.2f)
                        scrollG2.draw(RoundRectangle2D.Float(dx + 16f, paletteY, 368f, 38f, 8f, 8f))

                        scrollG2.font = Font("Segoe UI", Font.BOLD, 12)
                        scrollG2.color = Color(225, 235, 250)
                        scrollG2.drawString("Lyric Palette", dx + 26f, paletteY + 24f)

                        for (i in DesktopStageSettingsManager.PALETTE.indices) {
                            val p = DesktopStageSettingsManager.PALETTE[i]
                            val cx = dx + 200f + (i * 36f)
                            val cy = paletteY + 19f
                            val isSel = p.hex.equals(stageSettings.lyricHighlightColorHex, ignoreCase = true)

                            draw3DCircleButton(
                                scrollG2, cx - 13f, cy - 13f, 26f,
                                topColor = p.color,
                                bottomColor = p.color.darker(),
                                rimColor = if (isSel) Color.WHITE else p.color.brighter(),
                                isPressed = isSel
                            ) { ccx, ccy ->
                                if (isSel) {
                                    DesktopIcons.drawCheckIcon(scrollG2, ccx, ccy, 5f, Color.WHITE)
                                }
                            }
                        }

                        val glowPct = (stageSettings.lyricOutlineGlowIntensity.coerceIn(0f, 2.0f) * 100f).toInt()
                        draw3DSliderSettingRow(
                            scrollG2, dx, 642f,
                            title = "Outline / Glow Intensity",
                            valueText = "$glowPct%",
                            fraction = (stageSettings.lyricOutlineGlowIntensity / 2.0f).coerceIn(0f, 1f),
                            accentColor = Color(0x00, 0xBF, 0xFF)
                        )

                        val cdLabel = if (stageSettings.isCountdownEnabled) "ON" else "OFF"
                        val cdColor = if (stageSettings.isCountdownEnabled) Color(0x00, 0xE6, 0x76) else Color(140, 155, 175)
                        draw3DCompactSettingRow(scrollG2, dx, 692f, "Pre-Lyric Countdown", cdLabel, cdColor)

                        // Section Card 3: BGV VIDEO PICKER
                        drawSettingsSectionCard(
                            scrollG2, dx + 10f, t0Layout.bgvCardY, 380f, t0Layout.bgvCardH,
                            "BGV VIDEO PICKER (${bgvVideos.size})", Color(0x00, 0xF5, 0xFF)
                        ) { ix, iy ->
                            DesktopIcons.drawFilmIcon(scrollG2, ix, iy, 12f, Color(0x00, 0xF5, 0xFF))
                        }
                        draw3DButton(
                            scrollG2, text = "Refresh", x = dx + 306f, y = t0Layout.bgvCardY + 6f, w = 72f, h = 22f,
                            topColor = Color(0x28, 0x38, 0x54), bottomColor = Color(0x14, 0x1E, 0x30),
                            rimColor = Color(0x00, 0xF5, 0xFF), textColor = Color(0x00, 0xF5, 0xFF),
                            fontSize = 10, cornerRadius = 5f
                        )

                        val isAutoCycle = stageSettings.selectedBgvName.isBlank()
                        draw3DActionSettingRow(
                            scrollG2, dx, t0Layout.bgvAutoRowY,
                            "Auto-Cycle on Song",
                            if (isAutoCycle) "ACTIVE" else "USE AUTO >",
                            if (isAutoCycle) Color(0x00, 0xE6, 0x76) else Color(160, 175, 195)
                        )

                        if (bgvVideos.isEmpty()) {
                            scrollG2.font = Font("Segoe UI", Font.PLAIN, 11)
                            scrollG2.color = Color(145, 160, 185)
                            scrollG2.drawString("Drop .mp4 videos into Assets/BGV/ folder", dx + 24f, t0Layout.bgvListStartY + 20f)
                        } else {
                            for (i in bgvVideos.indices) {
                                val file = bgvVideos[i]
                                val ry = t0Layout.bgvListStartY + (i * 36f)
                                val isSel = if (stageSettings.selectedBgvName.isNotBlank()) {
                                    file.name.equals(stageSettings.selectedBgvName, ignoreCase = true)
                                } else {
                                    i == activeBgvIndex
                                }
                                val cleanTitle = file.nameWithoutExtension.replace(".BGV", "").take(22)
                                draw3DActionSettingRow(
                                    scrollG2, dx, ry,
                                    cleanTitle,
                                    if (isSel) "ACTIVE" else "SELECT",
                                    if (isSel) Color(0x00, 0xF5, 0xFF) else Color(180, 195, 215)
                                )
                            }
                        }

                        // Section Card 4: LYRIC FONT SELECTOR
                        drawSettingsSectionCard(
                            scrollG2, dx + 10f, t0Layout.fontCardY, 380f, t0Layout.fontCardH,
                            "LYRIC FONT (${availableLyricFonts.size})", Color(0xFF, 0xD7, 0x00)
                        ) { ix, iy ->
                            DesktopIcons.drawStarIcon(scrollG2, ix + 6f, iy + 6f, 12f, Color(0xFF, 0xD7, 0x00))
                        }
                        draw3DButton(
                            scrollG2, text = "Rescan", x = dx + 306f, y = t0Layout.fontCardY + 6f, w = 72f, h = 22f,
                            topColor = Color(0x28, 0x38, 0x54), bottomColor = Color(0x14, 0x1E, 0x30),
                            rimColor = Color(0xFF, 0xD7, 0x00), textColor = Color(0xFF, 0xD7, 0x00),
                            fontSize = 10, cornerRadius = 5f
                        )

                        for (i in availableLyricFonts.indices) {
                            val opt = availableLyricFonts[i]
                            val ry = t0Layout.fontListStartY + (i * 36f)
                            val isSel = stageSettings.lyricFontId == opt.id
                            val tag = if (opt.isCustom) "[TTF]" else "[SYS]"
                            draw3DActionSettingRow(
                                scrollG2, dx, ry,
                                "$tag ${opt.displayName.take(20)}",
                                if (isSel) "ACTIVE" else "USE FONT",
                                if (isSel) Color(0x00, 0xE6, 0x76) else Color(180, 195, 215)
                            )
                        }

                        // Section Card 5: STAGE TOOLS & SONGBOOK
                        drawSettingsSectionCard(
                            scrollG2, dx + 10f, t0Layout.toolsCardY, 380f, t0Layout.toolsCardH,
                            "STAGE TOOLS & SONGBOOK", Color(0x00, 0xF5, 0xA0)
                        ) { ix, iy ->
                            DesktopIcons.drawListIcon(scrollG2, ix, iy, 12f, Color(0x00, 0xF5, 0xA0))
                        }
                        draw3DActionSettingRow(scrollG2, dx, t0Layout.toolsPreviewRowY, "Full Lyrics Preview", "OPEN LYRICS >", Color(0x00, 0xF5, 0xFF))
                        draw3DActionSettingRow(scrollG2, dx, t0Layout.toolsSongbookAzRowY, "Songbook (A-Z HTML)", "EXPORT A-Z >", Color(0x00, 0xF5, 0xA0))
                        draw3DActionSettingRow(scrollG2, dx, t0Layout.toolsSongbookCatRowY, "Songbook (Category)", "EXPORT CAT >", Color(0xFF, 0xD7, 0x00))
                    }
                    1 -> { // AUDIO MIXER, DSP & VOCALS
                        // Section Card 1: AUDIO MIXER & DSP
                        drawSettingsSectionCard(scrollG2, dx + 10f, 98f, 380f, 324f, "AUDIO MIXER & DSP", Color(0x00, 0xF5, 0xA0)) { ix, iy ->
                            DesktopIcons.drawMusicNoteIcon(scrollG2, ix, iy, 12f, Color(0x00, 0xF5, 0xA0))
                        }

                        val trackPct = (stageSettings.masterVolume.coerceIn(0f, 1.5f) * 100f).toInt()
                        draw3DSliderSettingRow(
                            scrollG2, dx, 132f,
                            title = "Master Music Track",
                            valueText = "$trackPct%",
                            fraction = (stageSettings.masterVolume / 1.5f).coerceIn(0f, 1f),
                            accentColor = Color(0x00, 0xF5, 0xA0)
                        )

                        val guidePct = (stageSettings.guideMelodyVolume.coerceIn(0f, 1.0f) * 100f).toInt()
                        draw3DSliderSettingRow(
                            scrollG2, dx, 182f,
                            title = "Guide Melody Voice",
                            valueText = "$guidePct%",
                            fraction = stageSettings.guideMelodyVolume.coerceIn(0f, 1f),
                            accentColor = Color(0x00, 0xBF, 0xFF)
                        )

                        val revPct = (stageSettings.midiReverbLevel.coerceIn(0f, 1.0f) * 100f).toInt()
                        draw3DSliderSettingRow(
                            scrollG2, dx, 232f,
                            title = "MIDI Music Reverb",
                            valueText = "$revPct%",
                            fraction = stageSettings.midiReverbLevel.coerceIn(0f, 1f),
                            accentColor = Color(0x00, 0xF5, 0xFF)
                        )

                        val bassDb = stageSettings.bassBoostDb.coerceIn(0f, 12f)
                        draw3DSliderSettingRow(
                            scrollG2, dx, 282f,
                            title = "Bass Output Boost",
                            valueText = "+${String.format(java.util.Locale.US, "%.1f", bassDb)} dB",
                            fraction = (bassDb / 12f).coerceIn(0f, 1f),
                            accentColor = Color(0xFF, 0xD7, 0x00)
                        )

                        val duckLabel = if (stageSettings.isVocalDuckingEnabled) "ON (Auto-Duck)" else "OFF"
                        val duckColor = if (stageSettings.isVocalDuckingEnabled) Color(0x00, 0xE6, 0x76) else Color(140, 155, 175)
                        draw3DActionSettingRow(scrollG2, dx, 332f, "Vocal Auto-Ducking", duckLabel, duckColor)

                        val micLive = isMicInputActive()
                        val micLabel = if (micLive) "LIVE (ON)" else "OFF"
                        val micColor = if (micLive) Color(0x00, 0xE6, 0x76) else Color(140, 155, 175)
                        draw3DActionSettingRow(scrollG2, dx, 376f, "Mic Input (Scoring & FX)", micLabel, micColor)

                        // Section Card 2: GUIDE MODE & SYNTH ENGINE
                        drawSettingsSectionCard(scrollG2, dx + 10f, 432f, 380f, 212f, "GUIDE MODE & SYNTH ENGINE", Color(0x00, 0xBF, 0xFF)) { ix, iy ->
                            DesktopIcons.drawMicIcon(scrollG2, ix, iy, 12f, Color(0x00, 0xBF, 0xFF))
                        }

                        val mode = stageSettings.melodyGuideMode
                        val modeColor = when (mode) {
                            "OFF" -> Color(140, 155, 175)
                            "SOFT" -> Color(0x29, 0xB6, 0xF6)
                            "FULL" -> Color(0x00, 0xE6, 0x76)
                            else -> Color(0xFF, 0xB3, 0x00)
                        }
                        draw3DCompactSettingRow(scrollG2, dx, 466f, "Guide Mode", mode, modeColor)

                        val volPct = (stageSettings.softGuideVolume * 100).toInt()
                        draw3DCompactSettingRow(scrollG2, dx, 510f, "Soft Guide Volume", "$volPct%", Color(0x29, 0xB6, 0xF6))

                        val isBassSelected = midiPlayer.synthEngine == "BASSMIDI"
                        val bassReady = midiPlayer.isBassMidiAvailable
                        val engValueText = when {
                            isBassSelected && bassReady -> "BASSMIDI HD"
                            isBassSelected && !bassReady -> "BASS (NO DLL)"
                            DesktopAudioEngine.isRustAvailable -> "RUSTYSYNTH"
                            else -> "OFFLINE"
                        }
                        val engValueColor = when {
                            isBassSelected && bassReady -> Color(0xFF, 0xD7, 0x00)
                            isBassSelected && !bassReady -> Color(0xFF, 0x8A, 0x80)
                            DesktopAudioEngine.isRustAvailable -> Color(0x00, 0xF5, 0xA0)
                            else -> Color(0xFF, 0x52, 0x52)
                        }
                        draw3DCompactSettingRow(scrollG2, dx, 554f, "Synthesizer Engine", engValueText, engValueColor)

                        val sfY = 598f
                        val sfH = 38f
                        val sfName = midiPlayer.activeSoundFontName?.take(15) ?: "Default GM"
                        val isSfLoading = midiPlayer.playbackState.value.isSoundFontLoading || DesktopAudioEngine.isSoundFontLoading
                        val isSfActive = midiPlayer.isSoundFontActive
                        val statusText = when {
                            isSfLoading -> "LOADING..."
                            isSfActive -> "LOADED"
                            else -> "DEFAULT"
                        }
                        val statusColor = when {
                            isSfLoading -> Color(0x00, 0xE5, 0xFF)
                            isSfActive -> Color(0x00, 0xF5, 0xA0)
                            else -> Color(0xFF, 0xD7, 0x00)
                        }

                        scrollG2.color = Color(16, 24, 40)
                        scrollG2.fill(RoundRectangle2D.Float(dx + 16f, sfY, 368f, sfH, 8f, 8f))
                        scrollG2.color = Color(35, 50, 75)
                        scrollG2.stroke = BasicStroke(1.2f)
                        scrollG2.draw(RoundRectangle2D.Float(dx + 16f, sfY, 368f, sfH, 8f, 8f))

                        scrollG2.font = Font("Segoe UI", Font.BOLD, 11)
                        scrollG2.color = statusColor
                        scrollG2.drawString("[$statusText] $sfName", dx + 24f, sfY + 23f)

                        draw3DButton(
                            scrollG2, text = "", x = dx + 240f, y = sfY + 5f, w = 42f, h = 28f,
                            topColor = Color(0x00, 0xAC, 0xC1), bottomColor = Color(0x00, 0x60, 0x64),
                            rimColor = Color(0x00, 0xF5, 0xFF), fontSize = 12, cornerRadius = 5f,
                            iconSize = 14f
                        ) { ix, iy, sz, clr ->
                            DesktopIcons.drawFolderIcon(scrollG2, ix, iy, sz, clr)
                        }

                        draw3DButton(
                            scrollG2, text = "", x = dx + 288f, y = sfY + 5f, w = 42f, h = 28f,
                            topColor = Color(0xF5, 0x7C, 0x00), bottomColor = Color(0xA0, 0x40, 0x00),
                            rimColor = Color(0xFF, 0xB7, 0x4D), fontSize = 12, cornerRadius = 5f,
                            iconSize = 12f
                        ) { ix, iy, sz, clr ->
                            DesktopIcons.drawRefreshIcon(scrollG2, ix + sz / 2f, iy + sz / 2f, sz / 2f, clr)
                        }

                        draw3DButton(
                            scrollG2, text = "", x = dx + 336f, y = sfY + 5f, w = 42f, h = 28f,
                            topColor = Color(0x1E, 0x88, 0xE5), bottomColor = Color(0x0D, 0x47, 0xA1),
                            rimColor = Color(0x64, 0xB5, 0xF6), fontSize = 12, cornerRadius = 5f,
                            iconSize = 14f
                        ) { ix, iy, sz, clr ->
                            DesktopIcons.drawFolderIcon(scrollG2, ix, iy, sz, clr)
                        }

                        // Section Card 3: SYNTHESIZER ENGINE
                        drawSettingsSectionCard(scrollG2, dx + 10f, 654f, 380f, 172f, "SYNTHESIZER ENGINE", Color(0xFF, 0xD7, 0x00)) { ix, iy ->
                            DesktopIcons.drawMusicNoteIcon(scrollG2, ix, iy, 12f, Color(0xFF, 0xD7, 0x00))
                        }

                        val telemetry = DesktopAudioEngine.getEngineTelemetry()
                        draw3DCompactSettingRow(scrollG2, dx, 688f, "Max Polyphony", "${stageSettings.maxPolyphony} Voices", Color(0x00, 0xF5, 0xA0))
                        draw3DActionSettingRow(scrollG2, dx, 732f, "Audio Panic", "ALL NOTES OFF", Color(0xFF, 0x8A, 0x80))
                        val streamLabel = if (midiPlayer.isUsingBassMidi) "BASSMIDI Stream" else "WASAPI Stream"
                        val streamText = when {
                            midiPlayer.isUsingBassMidi -> "ACTIVE (44.1kHz)"
                            midiPlayer.synthEngine == "BASSMIDI" && !midiPlayer.isBassMidiAvailable -> "NO bass.dll (RUST)"
                            telemetry.isStreamRunning -> "RESTART (${telemetry.sampleRateHz}Hz)"
                            else -> "START STREAM"
                        }
                        val streamClr = when {
                            midiPlayer.isUsingBassMidi -> Color(0xFF, 0xD7, 0x00)
                            midiPlayer.synthEngine == "BASSMIDI" && !midiPlayer.isBassMidiAvailable -> Color(0xFF, 0xB3, 0x00)
                            telemetry.isStreamRunning -> Color(0x00, 0xF5, 0xFF)
                            else -> Color(0xFF, 0xB3, 0x00)
                        }
                        draw3DActionSettingRow(scrollG2, dx, 776f, streamLabel, streamText, streamClr)

                        DesktopStageAudioExtrasDrawer.drawAudioExtrasCards(
                            g2 = scrollG2,
                            dx = dx,
                            stageSettings = stageSettings,
                            midiPlayer = midiPlayer,
                            drawSectionCard = { x, y, w, h, title, accent, iconDrawer ->
                                drawSettingsSectionCard(scrollG2, x, y, w, h, title, accent, iconDrawer)
                            },
                            drawSliderRow = { y, title, valueText, fraction, accent ->
                                draw3DSliderSettingRow(scrollG2, dx, y, title, valueText, fraction, accent)
                            },
                            drawCompactRow = { y, title, valueText, valueColor ->
                                draw3DCompactSettingRow(scrollG2, dx, y, title, valueText, valueColor)
                            },
                            drawActionRow = { y, title, actionText, accent ->
                                draw3DActionSettingRow(scrollG2, dx, y, title, actionText, accent)
                            },
                            drawButton = { text, x, y, w, h, topColor, bottomColor, rimColor, textColor, fontSize, cornerRadius, iconSize, iconDrawer ->
                                draw3DButton(
                                    scrollG2,
                                    text = text,
                                    x = x,
                                    y = y,
                                    w = w,
                                    h = h,
                                    topColor = topColor,
                                    bottomColor = bottomColor,
                                    rimColor = rimColor,
                                    textColor = textColor,
                                    fontSize = fontSize,
                                    cornerRadius = cornerRadius,
                                    iconSize = iconSize,
                                    iconDrawer = iconDrawer
                                )
                            }
                        )
                    }
                    2 -> { // PARTY & SYSTEM
                        drawSettingsSectionCard(scrollG2, dx + 10f, 98f, 380f, 300f, "DUET BATTLE & SCORING", Color(0xFF, 0x52, 0x52)) { ix, iy ->
                            DesktopIcons.drawStarIcon(scrollG2, ix + 6f, iy + 6f, 12f, Color(0xFF, 0x52, 0x52))
                        }

                        val isDuetOn = stageSettings.isDuetBattleEnabled
                        val duetLabel = if (isDuetOn) "DUET (P1 vs P2)" else "SOLO (Default)"
                        val duetColor = if (isDuetOn) Color(0xFF, 0x8A, 0x80) else Color(0x00, 0xE6, 0x76)
                        draw3DCompactSettingRow(scrollG2, dx, 132f, "Sing Mode", duetLabel, duetColor)

                        val p1Color = if (isDuetOn) Color(0x00, 0xF5, 0xFF) else Color(115, 130, 150)
                        val p2Color = if (isDuetOn) Color(0xFF, 0x8A, 0x80) else Color(115, 130, 150)
                        val resetColor = if (isDuetOn) Color(0xFF, 0xD7, 0x00) else Color(115, 130, 150)
                        draw3DActionSettingRow(scrollG2, dx, 176f, "P1: ${stageSettings.duetPlayer1Name.take(14)}", "Edit P1 >", p1Color)
                        draw3DActionSettingRow(scrollG2, dx, 220f, "P2: ${stageSettings.duetPlayer2Name.take(14)}", "Edit P2 >", p2Color)
                        draw3DActionSettingRow(scrollG2, dx, 264f, "Duet Battle Scores", "Reset (0 vs 0)", resetColor)

                        val diff = stageSettings.scoringDifficulty
                        val diffColor = when (diff) {
                            "EASY" -> Color(0x00, 0xE6, 0x76)
                            "NORMAL" -> Color(0x29, 0xB6, 0xF6)
                            else -> Color(0xFF, 0xB3, 0x00)
                        }
                        draw3DCompactSettingRow(scrollG2, dx, 308f, "Scoring Difficulty", diff, diffColor)

                        val pitchLabel = if (stageSettings.isPitchGuideEnabled) "ON" else "OFF"
                        val pitchColor = if (stageSettings.isPitchGuideEnabled) Color(0x00, 0xE6, 0x76) else Color(140, 155, 175)
                        draw3DCompactSettingRow(scrollG2, dx, 352f, "Live Pitch Ribbon", pitchLabel, pitchColor)

                        // Section Card 2: PARTY SYSTEM & WEB ADMIN
                        drawSettingsSectionCard(scrollG2, dx + 10f, 408f, 380f, 344f, "PARTY SYSTEM & WEB ADMIN", Color(0xFF, 0xE6, 0x00)) { ix, iy ->
                            DesktopIcons.drawStarIcon(scrollG2, ix + 6f, iy + 6f, 12f, Color(0xFF, 0xE6, 0x00))
                        }

                        val coinLabel = if (stageSettings.isCoinMode) "COIN MODE" else "FREEPLAY"
                        val coinColor = if (stageSettings.isCoinMode) Color(0xFF, 0xE6, 0x00) else Color(0x00, 0xF5, 0xFF)
                        draw3DCompactSettingRow(scrollG2, dx, 442f, "Commercial Billing", coinLabel, coinColor)

                        draw3DActionSettingRow(scrollG2, dx, 486f, "Credits: ${state.coinCredits}", "+1 Credit (C)", Color(0x00, 0xF5, 0xA0))

                        val passMasked = "*".repeat(stageSettings.remoteAdminPassword.length.coerceIn(4, 12))
                        draw3DActionSettingRow(scrollG2, dx, 530f, "Admin Pass ($passMasked)", "Change Pass >", Color(0xFF, 0xD7, 0x00))

                        draw3DActionSettingRow(scrollG2, dx, 574f, "Phone Web Remote", "OPEN QR REMOTE >", Color(0x00, 0xF5, 0xFF))

                        draw3DActionSettingRow(scrollG2, dx, 618f, "Hall of Fame", "TOP SINGERS >", Color(0xFF, 0xE6, 0x00))

                        draw3DActionSettingRow(scrollG2, dx, 662f, "Song Roulette / Wheel", "OPEN WHEEL >", Color(0xE0, 0x40, 0xFB))

                        draw3DActionSettingRow(scrollG2, dx, 706f, "Reserve Battle Track", "QUEUE P1 VS P2 >", Color(0xFF, 0x91, 0x00))
                    }
                }
            } finally {
                scrollG2.dispose()
            }

            // Sleek Scrollbar Indicator when Settings content overflows viewport
            if (settingsMaxScroll > 0) {
                val trackX = dx + dw - 7f
                val trackY = viewTop.toFloat() + 4f
                val trackH = viewH.toFloat() - 8f
                val contentSpan = (viewH + settingsMaxScroll).toFloat().coerceAtLeast(1f)
                val thumbH = (trackH * (viewH / contentSpan)).coerceIn(24f, trackH)
                val thumbY = trackY + ((settingsScrollOffset.toFloat() / settingsMaxScroll.toFloat()) * (trackH - thumbH))
                g2.color = Color(25, 36, 56, 180)
                g2.fill(RoundRectangle2D.Float(trackX, trackY, 4f, trackH, 4f, 4f))
                g2.color = Color(0x00, 0xF5, 0xFF, 190)
                g2.fill(RoundRectangle2D.Float(trackX, thumbY, 4f, thumbH, 4f, 4f))
            }
        }

        private fun drawSettingsSectionCard(
            g2: Graphics2D,
            x: Float,
            y: Float,
            w: Float,
            h: Float,
            title: String,
            accentColor: Color,
            iconDrawer: (Float, Float) -> Unit
        ) {
            g2.color = Color(11, 17, 30, 235)
            g2.fill(RoundRectangle2D.Float(x, y, w, h, 12f, 12f))
            g2.color = Color(accentColor.red, accentColor.green, accentColor.blue, 110)
            g2.stroke = BasicStroke(1.3f)
            g2.draw(RoundRectangle2D.Float(x, y, w, h, 12f, 12f))

            iconDrawer(x + 12f, y + 10f)
            g2.font = Font("Segoe UI", Font.BOLD, 11)
            g2.color = accentColor
            g2.drawString(title, x + 30f, y + 20f)
        }

        private fun draw3DSliderSettingRow(
            g2: Graphics2D,
            dx: Float,
            y: Float,
            title: String,
            valueText: String,
            fraction: Float,
            accentColor: Color
        ) {
            val x = dx + 16f
            val w = 368f
            val h = 44f
            val frac = fraction.coerceIn(0f, 1f)

            g2.color = Color(16, 24, 40)
            g2.fill(RoundRectangle2D.Float(x, y, w, h, 8f, 8f))
            g2.color = Color(35, 50, 75)
            g2.stroke = BasicStroke(1.1f)
            g2.draw(RoundRectangle2D.Float(x, y, w, h, 8f, 8f))

            g2.font = Font("Segoe UI", Font.BOLD, 11)
            g2.color = Color(225, 235, 250)
            g2.drawString(title, x + 10f, y + 18f)

            val vw = g2.fontMetrics.stringWidth(valueText)
            g2.color = accentColor
            g2.drawString(valueText, x + w - 12f - vw, y + 18f)

            val trackX = dx + 32f
            val trackW = 366f - 32f
            val trackY = y + 28f
            val trackH = 7f
            g2.color = Color(8, 12, 22)
            g2.fill(RoundRectangle2D.Float(trackX, trackY, trackW, trackH, 6f, 6f))
            g2.color = Color(30, 44, 68)
            g2.draw(RoundRectangle2D.Float(trackX, trackY, trackW, trackH, 6f, 6f))

            val fillW = (trackW * frac).coerceAtLeast(4f)
            g2.color = accentColor
            g2.fill(RoundRectangle2D.Float(trackX, trackY, fillW, trackH, 6f, 6f))

            val thumbX = (trackX + trackW * frac).coerceIn(trackX, trackX + trackW)
            val thumbY = trackY + trackH / 2f
            g2.color = Color.WHITE
            g2.fill(Ellipse2D.Float(thumbX - 6f, thumbY - 6f, 12f, 12f))
            g2.color = accentColor
            g2.stroke = BasicStroke(1.8f)
            g2.draw(Ellipse2D.Float(thumbX - 6f, thumbY - 6f, 12f, 12f))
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

            // 3. Stepper on right: [ < ] [  Value  ] [ > ]
            val leftBtnX = x + 224f
            val valX = x + 252f
            val valW = 88f
            val rightBtnX = x + 342f
            val btnH = 28f
            val btnY = y + 5f

            // Left Arrow Button
            draw3DButton(
                g2, text = "", x = leftBtnX, y = btnY, w = 26f, h = btnH,
                topColor = Color(0x28, 0x38, 0x54), bottomColor = Color(0x14, 0x1E, 0x30),
                rimColor = Color(0x00, 0xF5, 0xFF), textColor = Color(0x00, 0xF5, 0xFF),
                fontSize = 10, cornerRadius = 5f, iconSize = 9f
            ) { ix, iy, sz, clr ->
                DesktopIcons.drawArrowLeftIcon(g2, ix + sz / 2f, iy + sz / 2f, sz, clr)
            }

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

            // Right Arrow Button
            draw3DButton(
                g2, text = "", x = rightBtnX, y = btnY, w = 26f, h = btnH,
                topColor = Color(0x28, 0x38, 0x54), bottomColor = Color(0x14, 0x1E, 0x30),
                rimColor = Color(0x00, 0xF5, 0xFF), textColor = Color(0x00, 0xF5, 0xFF),
                fontSize = 10, cornerRadius = 5f, iconSize = 9f
            ) { ix, iy, sz, clr ->
                DesktopIcons.drawArrowRightIcon(g2, ix + sz / 2f, iy + sz / 2f, sz, clr)
            }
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
            cornerRadius: Float = 10f,
            iconSize: Float = 11f,
            iconLeading: Boolean = true,
            iconDrawer: ((ix: Float, iy: Float, size: Float, color: Color) -> Unit)? = null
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

            // 6. Embossed Typography / Vector Icon
            g2.font = Font("Segoe UI", Font.BOLD, fontSize)
            val fm = g2.fontMetrics
            val sw = if (text.isNotEmpty()) fm.stringWidth(text) else 0
            val ty = effY + (effH / 2f) + (fm.ascent / 2f) - 2f
            val iy = effY + (effH - iconSize) / 2f

            if (iconDrawer == null) {
                val tx = x + (w - sw) / 2f
                g2.color = Color(0, 0, 0, 160)
                g2.drawString(text, (tx + 1f).toInt(), (ty + 1f).toInt())
                g2.color = textColor
                g2.drawString(text, tx.toInt(), ty.toInt())
            } else if (text.isEmpty()) {
                val ix = x + (w - iconSize) / 2f
                iconDrawer(ix + 1f, iy + 1f, iconSize, Color(0, 0, 0, 160))
                iconDrawer(ix, iy, iconSize, textColor)
            } else {
                val gap = 5f
                val totalW = iconSize + gap + sw
                val startX = x + (w - totalW) / 2f
                val ix = if (iconLeading) startX else startX + sw + gap
                val tx = if (iconLeading) startX + iconSize + gap else startX

                // Drop Shadow
                iconDrawer(ix + 1f, iy + 1f, iconSize, Color(0, 0, 0, 160))
                g2.color = Color(0, 0, 0, 160)
                g2.drawString(text, (tx + 1f).toInt(), (ty + 1f).toInt())

                // Crisp Vector Icon + Text Fill
                iconDrawer(ix, iy, iconSize, textColor)
                g2.color = textColor
                g2.drawString(text, tx.toInt(), ty.toInt())
            }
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

    companion object {
        // Negative offset compensates for Rust audio ring-buffer (~46ms) + WASAPI (~15ms) - display (~16ms)
        internal const val VOCAL_ATTACK_LEAD_MS = -35L

        internal fun stepLyricScrimLevel(currentLevel: Float, isLeft: Boolean): Float {
            val steps = DesktopStageSettingsManager.LYRIC_SCRIM_STEPS
            val curIdx = steps.indices.minByOrNull { kotlin.math.abs(steps[it] - currentLevel) } ?: 0
            val newIdx = if (isLeft) (curIdx - 1 + steps.size) % steps.size else (curIdx + 1) % steps.size
            return steps[newIdx]
        }

        internal fun computePixelSweepFraction(charProg: Float, cumulativeWidths: DoubleArray): Double {
            if (cumulativeWidths.size < 2) return 0.0
            val totalW = cumulativeWidths.last()
            if (totalW <= 0.0) return 0.0
            val maxIdx = cumulativeWidths.size - 1
            val clamped = charProg.toDouble().coerceIn(0.0, maxIdx.toDouble())
            val whole = clamped.toInt().coerceIn(0, maxIdx)
            if (whole >= maxIdx) return 1.0
            val sub = clamped - whole
            val w0 = cumulativeWidths[whole]
            val w1 = cumulativeWidths[whole + 1]
            return ((w0 + (w1 - w0) * sub) / totalW).coerceIn(0.0, 1.0)
        }

        internal fun computeAutoFitLyricFontSize(
            stageWidth: Double,
            stageHeight: Double,
            fontScale: Float,
            isCountingDown: Boolean,
            hasScrim: Boolean,
            measureMaxWidth: (candidatePx: Double) -> Double
        ): Double {
            val w = stageWidth.coerceAtLeast(320.0)
            val h = stageHeight.coerceAtLeast(240.0)
            val scale = fontScale.toDouble().coerceIn(0.60, 2.00)

            val baseCeiling = kotlin.math.min(w * 0.095, h * 0.155).coerceIn(54.0, 160.0)
            val maxFontPx = (baseCeiling * scale).coerceIn(28.0, 224.0)

            val maxLineWidth = (w - 96.0).coerceAtLeast(300.0)
            val scrimVPad = if (hasScrim) 24.0 else 0.0
            val heightShare = if (scale > 1.0) (0.46 + ((scale - 1.0) * 0.14)).coerceAtMost(0.60) else 0.46
            val maxLyricsH = (h * heightShare - scrimVPad).coerceAtLeast(150.0)

            val maxHeightCapPx = ((maxLyricsH - 12.0) / 2.38).coerceIn(22.0, maxFontPx)
            var loStep = 11 // 22.0 px
            var hiStep = (maxHeightCapPx / 2.0).toInt().coerceAtLeast(loStep)
            var bestPx = 22.0
            while (loStep <= hiStep) {
                val midStep = (loStep + hiStep) ushr 1
                val candidatePx = (midStep * 2.0).coerceAtLeast(22.0)
                val measuredW = measureMaxWidth(candidatePx) + (candidatePx * 0.22)
                val estTotalH = (candidatePx * 2.38) + 12.0
                if (measuredW <= maxLineWidth && estTotalH <= maxLyricsH) {
                    bestPx = candidatePx
                    loStep = midStep + 1
                } else {
                    hiStep = midStep - 1
                }
            }
            return bestPx.coerceAtLeast(22.0)
        }

        internal fun computePitchRibbonBounds(stageW: Int, stageH: Int, topBannerActive: Boolean): RoundRectangle2D.Float {
            val w = stageW.coerceAtLeast(480)
            val h = stageH.coerceAtLeast(360)
            val ribbonW = (w * 0.64f).coerceIn(440f, 840f)
            val ribbonH = 92f
            val ribbonX = (w - ribbonW) / 2f
            val ribbonY = if (topBannerActive) {
                (h * 0.21f).coerceIn(140f, 166f)
            } else {
                (h * 0.095f).coerceIn(66f, 82f)
            }
            return RoundRectangle2D.Float(ribbonX, ribbonY, ribbonW, ribbonH, 16f, 16f)
        }

        internal fun clipTextToWidth(text: String, fm: java.awt.FontMetrics, maxWidthPx: Float): String {
            if (maxWidthPx <= 12f || fm.stringWidth(text) <= maxWidthPx) return text
            val ellipsis = "..."
            val ellipsisW = fm.stringWidth(ellipsis)
            val targetW = (maxWidthPx - ellipsisW).coerceAtLeast(0f)
            var end = text.length
            while (end > 0 && fm.stringWidth(text.substring(0, end)) > targetW) {
                end--
            }
            return if (end <= 0) ellipsis else text.substring(0, end).trimEnd() + ellipsis
        }
    }
}

private data class Tuple4<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
