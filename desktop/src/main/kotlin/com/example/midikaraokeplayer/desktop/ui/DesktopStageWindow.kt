package com.example.midikaraokeplayer.desktop.ui

import com.example.midikaraokeplayer.desktop.audio.DesktopAudioEngine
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
import javafx.animation.ScaleTransition
import javafx.application.Platform
import javafx.beans.property.SimpleDoubleProperty
import javafx.embed.swing.JFXPanel
import javafx.embed.swing.SwingFXUtils
import javafx.geometry.Insets
import javafx.geometry.Pos
import javafx.scene.Scene
import javafx.scene.canvas.Canvas as FxCanvas
import javafx.scene.control.Label as FxLabel
import javafx.scene.effect.BlurType
import javafx.scene.effect.DropShadow
import javafx.scene.image.ImageView
import javafx.scene.image.WritableImage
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
import javafx.scene.text.Font as FxFont
import javafx.scene.text.FontWeight as FxFontWeight
import javafx.scene.text.Text as FxText
import javafx.scene.text.TextAlignment
import javafx.util.Duration
import kotlin.math.PI
import kotlin.math.sin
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
) : JFrame("BosSingKaraokePC - Master Videoke Console (F11 Fullscreen)") {

    private var isFullScreen = false
    private var jfxPanel: JFXPanel? = null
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
    private var isFxFrameRendering = false
    private val stageCanvas = StageCanvas()
    private var syncTimer: Timer? = null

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
    var bgvVideos: List<File> = emptyList()
        private set
    var activeBgvIndex = 0
        private set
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
        try {
            Platform.runLater {
                try {
                    fxLyricAnimationTimer?.stop()
                    fxLyricAnimationTimer = null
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

        // Auto-load custom SoundFont asynchronously if saved in persistent stage settings
        val savedSfPath = stageSettings.effectiveSoundFontPath
        if (savedSfPath.isNotEmpty()) {
            val sfFile = File(savedSfPath)
            if (sfFile.exists() && sfFile.isFile) {
                midiPlayer.loadSoundFontAsync(sfFile, showHud = false) {
                    if (jfxPanel != null) {
                        Platform.runLater {
                            javax.swing.SwingUtilities.invokeLater {
                                renderStageFrame()
                                repaint()
                            }
                        }
                    } else {
                        javax.swing.SwingUtilities.invokeLater {
                            renderStageFrame()
                            repaint()
                        }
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
                val bgCanvas = FxCanvas().apply {
                    isMouseTransparent = true
                }
                val mediaView = MediaView().apply {
                    isPreserveRatio = false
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
                }

                bgCanvas.widthProperty().bind(root.widthProperty())
                bgCanvas.heightProperty().bind(root.heightProperty())
                mediaView.fitWidthProperty().bind(root.widthProperty())
                mediaView.fitHeightProperty().bind(root.heightProperty())
                dimmerRect.widthProperty().bind(root.widthProperty())
                dimmerRect.heightProperty().bind(root.heightProperty())
                teleprompterLayer.prefWidthProperty().bind(root.widthProperty())
                teleprompterLayer.prefHeightProperty().bind(root.heightProperty())
                overlayView.fitWidthProperty().bind(root.widthProperty())
                overlayView.fitHeightProperty().bind(root.heightProperty())

                root.children.addAll(bgCanvas, mediaView, dimmerRect, teleprompterLayer, overlayView)
                fxRoot = root
                fxBgCanvas = bgCanvas
                fxMediaView = mediaView
                fxDimmerRect = dimmerRect
                fxTeleprompterLayer = teleprompterLayer
                fxStageOverlayController = overlayController
                fxOverlayImageView = overlayView

                val scene = Scene(root, FxColor.BLACK)
                panel.scene = scene

                val lyricTimer = object : AnimationTimer() {
                    override fun handle(now: Long) {
                        if (isWindowDisposed.get()) {
                            stop()
                            return
                        }
                        val controller = fxStageOverlayController ?: return
                        val w = panel.width.takeIf { it > 0 } ?: contentPane.width.coerceAtLeast(320)
                        val h = panel.height.takeIf { it > 0 } ?: contentPane.height.coerceAtLeast(240)
                        val stateSnap = midiPlayer.playbackState.value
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
                lastUserInteractionTime = System.currentTimeMillis()
                val rot = e.wheelRotation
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
                    e.keyCode == KeyEvent.VK_R -> {
                        if (rouletteController.isOpen) rouletteController.close() else rouletteController.open()
                        renderStageFrame()
                    }
                    e.keyChar in '0'..'9' -> {
                        isDrawerOpen = true
                        if (dialBuffer.length < 6) {
                            dialBuffer += e.keyChar
                            midiPlayer.playDigitVoice(e.keyChar)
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
                                                    singerName = "Stage"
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
        val updated = transform(stageSettings)
        stageSettings = updated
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
            this,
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
        }
    }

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
        val bgvCardY = 646f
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
            0 -> { // DISPLAY & VIDEO (BGV) + STAGE & LYRICS
                // Card 1: DISPLAY & STAGE VIDEO (98..398)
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
                // Row 3: Stage Display Scale (Y ~ 264..302)
                if (cy in 264..302 && (isLeft || isRight)) {
                    val scales = listOf(0.85f, 1.0f, 1.20f, 1.35f, 1.50f)
                    val curIdx = scales.indexOfFirst { kotlin.math.abs(it - stageSettings.lyricFontScale) < 0.08f }.coerceAtLeast(1)
                    val newIdx = if (isLeft) (curIdx - 1 + scales.size) % scales.size else (curIdx + 1) % scales.size
                    updateStageSettings { it.copy(lyricFontScale = scales[newIdx]) }
                    return
                }
                // Row 4: Lyric Contrast Scrim (Y ~ 308..346)
                if (cy in 308..346 && (isLeft || isRight || isAction)) {
                    updateStageSettings { it.copy(isLyricScrimEnabled = !it.isLyricScrimEnabled) }
                    return
                }
                // Row 5: Background Video Selector (Y ~ 352..390)
                if (cy in 352..390 && isAction) {
                    nextBgvVideo()
                    onStageSettingsChanged?.invoke(stageSettings)
                    renderStageFrame()
                    return
                }

                // Card 2: STAGE & LYRICS (408..636)
                // Row 6: Lyric Style Preset (Y ~ 442..480)
                if (cy in 442..480 && (isLeft || isRight)) {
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
                // Row 7: Lyric Palette Swatches (Y ~ 486..524)
                if (cy in 486..524) {
                    for (i in DesktopStageSettingsManager.PALETTE.indices) {
                        val cx = 200 + (i * 36)
                        if (x in (cx - 15)..(cx + 15)) {
                            val p = DesktopStageSettingsManager.PALETTE[i]
                            updateStageSettings { it.copy(lyricHighlightColorHex = p.hex) }
                            return
                        }
                    }
                }
                // Row 8: Outline / Glow Slider (Y ~ 530..574)
                if (cy in 530..574 && x in 24..376) {
                    activeSettingsSlider = "OUTLINE_GLOW"
                    handleSettingsSliderDrag(x)
                    return
                }
                // Row 9: Pre-Lyric Countdown (Y ~ 582..620)
                if (cy in 582..620 && (isLeft || isRight || isAction)) {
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
                    refreshBgvVideos(autoLoad = jfxPanel != null)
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
                // Toggle 5: Mic Live Monitor (LIVE / OFF) at Y ~ 376..414
                if (cy in 376..414 && (isLeft || isRight || isAction)) {
                    val wantOn = !stageSettings.isMicEnabled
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
                // Row 8: Synthesizer Engine (Y ~ 554..592)
                if (cy in 554..592 && (isLeft || isRight)) {
                    val engines = listOf("GERVILL", "BASSMIDI", "FLUIDSYNTH")
                    val curIdx = engines.indexOf(stageSettings.synthEngine).coerceAtLeast(0)
                    val newIdx = if (isLeft) (curIdx - 1 + engines.size) % engines.size else (curIdx + 1) % engines.size
                    val newEngine = engines[newIdx]
                    midiPlayer.setSynthEngine(newEngine)
                    updateStageSettings { it.copy(synthEngine = newEngine) }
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
                // Row 13: Export Printable Songbook (Y ~ 750..788)
                if (cy in 750..788 && isAction) {
                    exportSongbookFromSettings(SongbookGrouping.ALPHABETICAL)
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
                                this,
                                "SoundFont Loaded Successfully!\nBank: ${selected.name}\nInstruments: ${midiPlayer.activeSoundFontInstrumentCount}\nLocation: ${selected.absolutePath}",
                                "SoundFont Active - BosSingKaraokePC",
                                JOptionPane.INFORMATION_MESSAGE
                            )
                        } else {
                            renderStageFrame()
                            JOptionPane.showMessageDialog(
                                this,
                                "Could not load SoundFont bank: ${selected.name}",
                                "SoundFont Error",
                                JOptionPane.ERROR_MESSAGE
                            )
                        }
                    }
                    if (jfxPanel != null) {
                        Platform.runLater {
                            javax.swing.SwingUtilities.invokeLater { applyUiUpdate() }
                        }
                    } else {
                        javax.swing.SwingUtilities.invokeLater { applyUiUpdate() }
                    }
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
            if (autoLoad && jfxPanel != null) {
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
        if (jfxPanel != null && file.length() > 1000) {
            Platform.runLater {
                loadVideoAtIndex(safeIdx)
            }
        }
        val cleanName = file.nameWithoutExtension.replace(".BGV", "")
        midiPlayer.showHudMessage("BGV SELECTED: $cleanName")
        return cleanName
    }

    fun initBgvPlayer() {
        refreshBgvVideos(autoLoad = jfxPanel != null)
    }

    private fun loadVideoAtIndex(index: Int) {
        if (bgvVideos.isEmpty()) {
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
        activeBgvIndex = nextIdx
        repository.activeBgvIndex = nextIdx
        if (jfxPanel != null) {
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

            // Smooth drawer slide animation & Roulette Wheel spin tick
            val targetAnim = if (isDrawerOpen) 1.0f else 0.0f
            if (drawerAnimProgress < targetAnim) {
                drawerAnimProgress = (drawerAnimProgress + 0.22f).coerceAtMost(1.0f)
            } else if (drawerAnimProgress > targetAnim) {
                drawerAnimProgress = (drawerAnimProgress - 0.22f).coerceAtLeast(0.0f)
            }
            rouletteController.tickAnimation()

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

            if (jfxPanel != null || hasActiveVideo) {
                // Keep Swing overlay transparent so JavaFX backdrop/BGV + Teleprompter + Duet bar show cleanly beneath HUD/drawer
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
                val stateSnap = midiPlayer.playbackState.value
                val settingsSnap = stageSettings
                val duetSnap = midiPlayer.scoreEngine.duetBattleState.value
                val videoActiveSnap = hasActiveVideo && settingsSnap.isBgvEnabled
                Platform.runLater {
                    try {
                        fxOverlayImageView?.image = converted
                        fxMediaView?.isVisible = videoActiveSnap
                        fxBgCanvas?.let { canvas ->
                            canvas.isVisible = !videoActiveSnap
                            if (!videoActiveSnap) {
                                drawFxStageBackdrop(canvas)
                            }
                        }
                        fxDimmerRect?.let { rect ->
                            if (videoActiveSnap) {
                                val dimmer = settingsSnap.bgvDimmerLevel.coerceIn(0.0f, 0.85f).toDouble()
                                rect.fill = FxColor.rgb(0, 0, 0, dimmer)
                                rect.isVisible = dimmer > 0.005
                            } else {
                                rect.isVisible = false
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
        }
    }

    private fun drawFxStageBackdrop(canvas: FxCanvas) {
        val cw = canvas.width
        val ch = canvas.height
        if (cw <= 1.0 || ch <= 1.0) return
        val gc = canvas.graphicsContext2D
        fxBgHue = (fxBgHue + 0.0005f) % 1.0f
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

    private data class LyricSlotNodes(
        val container: StackPane,
        val outerStrokeText: FxText,
        val innerContourText: FxText,
        val foregroundText: FxText,
        var lastLineKey: String = ""
    )

    private fun computeCharProgress(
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
                val sStartChar = text.indexOf(syl.text, prevEndChar).takeIf { it >= 0 } ?: prevEndChar
                val sEndChar = (sStartChar + syl.text.length).coerceAtMost(charCount)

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

        private val countdownRow = HBox(10.0)
        private val countdownCircle = StackPane()
        private val countdownNumText = FxText("3")
        private val countdownHintLabel = FxLabel("GET READY")
        private var lastCountdownStep: Int = 0

        private val lyricsVBox = VBox(14.0)
        private val slot1 = createLyricSlotNodes()
        private val slot2 = createLyricSlotNodes()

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
                effect = DropShadow(BlurType.GAUSSIAN, FxColor.rgb(255, 82, 82, 0.45), 12.0, 0.2, 0.0, 2.0)
                children.addAll(DesktopIcons.createShieldIcon(13.0, FxColor.web("#FF5252")), dareBadgeLabel)
                isVisible = false
                isManaged = false
            }
            StackPane.setAlignment(dareBadgeBox, Pos.TOP_RIGHT)
            StackPane.setMargin(dareBadgeBox, Insets(72.0, 24.0, 0.0, 24.0))

            // 1b. Stage Intro Banner (Next On Stage / Song Intro Splash)
            val introPill = HBox(6.0).apply {
                alignment = Pos.CENTER
                padding = Insets(3.0, 11.0, 3.0, 11.0)
                style = "-fx-background-color: linear-gradient(to right, #FF9100, #FFD700); -fx-background-radius: 999;"
                children.addAll(
                    DesktopIcons.createMusicNoteIcon(12.0, FxColor.web("#080B12")),
                    FxLabel("NEXT ON STAGE").apply {
                        style = "-fx-text-fill: #080B12; -fx-font-size: 11px; -fx-font-weight: bold;"
                    }
                )
            }
            introTagLabel.style = "-fx-text-fill: #00E5FF; -fx-font-size: 12px; -fx-font-weight: bold;"
            val introTopRow = HBox(10.0).apply {
                alignment = Pos.CENTER
                children.addAll(introPill, introTagLabel)
            }
            introSingerLabel.style = "-fx-text-fill: #FFD700; -fx-font-size: 23px; -fx-font-weight: bold;"
            val introSingerRow = HBox(8.0).apply {
                alignment = Pos.CENTER
                children.addAll(DesktopIcons.createMicIcon(18.0, FxColor.web("#FFD700")), introSingerLabel)
            }
            introSongLabel.style = "-fx-text-fill: #FFFFFF; -fx-font-size: 15px; -fx-font-weight: bold;"
            introBannerBox.apply {
                alignment = Pos.CENTER
                maxWidth = 680.0
                maxHeight = Region.USE_PREF_SIZE
                padding = Insets(13.0, 26.0, 13.0, 26.0)
                style = "-fx-background-color: rgba(12, 18, 34, 0.94); -fx-background-radius: 20; -fx-border-color: #FFD700; -fx-border-radius: 20; -fx-border-width: 2.0;"
                effect = DropShadow(BlurType.GAUSSIAN, FxColor.rgb(255, 215, 0, 0.45), 22.0, 0.2, 0.0, 4.0)
                children.addAll(introTopRow, introSingerRow, introSongLabel)
                isVisible = false
                isManaged = false
            }
            StackPane.setAlignment(introBannerBox, Pos.TOP_CENTER)
            StackPane.setMargin(introBannerBox, Insets(76.0, 24.0, 0.0, 24.0))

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
                effect = DropShadow(BlurType.GAUSSIAN, FxColor.rgb(0, 229, 255, 0.4), 16.0, 0.2, 0.0, 2.0)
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
                effect = DropShadow(BlurType.GAUSSIAN, FxColor.rgb(255, 145, 0, 0.7), 16.0, 0.25, 0.0, 2.0)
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
                effect = DropShadow(BlurType.GAUSSIAN, FxColor.rgb(255, 215, 0, 0.45), 16.0, 0.2, 0.0, 2.0)
                children.addAll(greetingBadgeBox, greetingClipPane)
                isVisible = false
                isManaged = false
            }
            StackPane.setAlignment(greetingBannerBox, Pos.BOTTOM_CENTER)
            StackPane.setMargin(greetingBannerBox, Insets(0.0, 32.0, 16.0, 32.0))

            // 2. Pre-Lyric 3 - 2 - 1 Countdown Indicator
            countdownNumText.apply {
                font = FxFont.font("Segoe UI", FxFontWeight.EXTRA_BOLD, 24.0)
                fill = FxColor.web("#FFD700")
                stroke = FxColor.BLACK
                strokeWidth = 1.5
                effect = DropShadow(BlurType.GAUSSIAN, FxColor.rgb(255, 215, 0, 0.75), 12.0, 0.3, 0.0, 0.0)
            }
            countdownCircle.apply {
                prefSize(46.0, 46.0)
                minSize(46.0, 46.0)
                maxSize(46.0, 46.0)
                style = "-fx-background-color: rgba(15, 23, 42, 0.92); -fx-background-radius: 999; -fx-border-color: #00F5FF; -fx-border-radius: 999; -fx-border-width: 2.5;"
                effect = DropShadow(BlurType.GAUSSIAN, FxColor.rgb(0, 245, 255, 0.65), 14.0, 0.2, 0.0, 0.0)
                children.add(countdownNumText)
            }
            countdownHintLabel.apply {
                padding = Insets(4.0, 12.0, 4.0, 12.0)
                style = "-fx-background-color: rgba(13, 25, 42, 0.88); -fx-text-fill: #00F5FF; -fx-font-size: 12px; -fx-font-weight: bold; -fx-background-radius: 999; -fx-border-color: #00F5FF; -fx-border-radius: 999; -fx-border-width: 1.2;"
            }
            countdownRow.apply {
                alignment = Pos.CENTER
                children.addAll(countdownCircle, countdownHintLabel)
                isVisible = false
                isManaged = false
            }

            // 3. Rolling Teleprompter VBox
            lyricsVBox.apply {
                alignment = Pos.CENTER
                maxHeight = Region.USE_PREF_SIZE
                children.addAll(countdownRow, slot1.container, slot2.container)
                isVisible = false
            }
            StackPane.setAlignment(lyricsVBox, Pos.BOTTOM_CENTER)
            StackPane.setMargin(lyricsVBox, Insets(0.0, 44.0, 170.0, 44.0))

            root.children.addAll(
                duetBox,
                dareBadgeBox,
                introBannerBox,
                upNextBannerBox,
                lyricsVBox,
                reactionPane,
                comboBadgeBox,
                greetingBannerBox
            )
        }

        private fun StackPane.prefSize(w: Double, h: Double) {
            prefWidth = w; prefHeight = h
        }

        private fun StackPane.minSize(w: Double, h: Double) {
            minWidth = w; minHeight = h
        }

        private fun StackPane.maxSize(w: Double, h: Double) {
            maxWidth = w; maxHeight = h
        }

        private fun createLyricSlotNodes(): LyricSlotNodes {
            val outer = FxText("").apply {
                textAlignment = TextAlignment.CENTER
                strokeLineJoin = StrokeLineJoin.ROUND
                fill = FxColor.BLACK
            }
            val inner = FxText("").apply {
                textAlignment = TextAlignment.CENTER
                strokeLineJoin = StrokeLineJoin.ROUND
                fill = FxColor.WHITE
                stroke = FxColor.WHITE
            }
            val fg = FxText("").apply {
                textAlignment = TextAlignment.CENTER
                fill = FxColor.WHITE
            }
            val container = StackPane(outer, inner, fg).apply {
                alignment = Pos.CENTER
            }
            return LyricSlotNodes(container, outer, inner, fg)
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
                effect = DropShadow(BlurType.GAUSSIAN, FxColor.web(accentHex, 0.65), 12.0, 0.2, 0.0, 0.0)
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
                    FadeTransition(Duration.millis(280.0), introBannerBox).apply {
                        fromValue = 0.0
                        toValue = 1.0
                    }.play()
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
                if (!wasUpNextVisible) {
                    FadeTransition(Duration.millis(260.0), upNextBannerBox).apply {
                        fromValue = 0.0
                        toValue = 1.0
                    }.play()
                }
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
                dareBadgeLabel.text = "[TARGET ${activeDare.targetScore}+ PTS] ${activeDare.title.take(26)} | Fail: ${activeDare.penaltyDesc.take(28)}"
            }

            // C. Update Duet Battle Score Bar Overlay + Live Crowd Votes + Pitch Orb
            val showDuet = (settings.isDuetBattleEnabled || duet.isTrackBattleOverride) && duet.isEnabled && !state.isScoreVisible
            duetBox.isVisible = showDuet
            duetBox.isManaged = showDuet
            if (showDuet) {
                val p1Active = duet.activeTurn == DuetSingerTurn.PLAYER_1 || duet.activeTurn == DuetSingerTurn.BOTH
                val p2Active = duet.activeTurn == DuetSingerTurn.PLAYER_2 || duet.activeTurn == DuetSingerTurn.BOTH
                val p1ScoreText = if (duet.player1Score > 0) " | ${duet.player1Score}" else ""
                val p2ScoreText = if (duet.player2Score > 0) "${duet.player2Score} | " else ""

                p1Label.text = if (p1Active) "${duet.player1Name} (SINGING)$p1ScoreText" else "${duet.player1Name}$p1ScoreText"
                p1Label.style = if (p1Active) {
                    "-fx-text-fill: #00F5FF; -fx-font-size: 12px; -fx-font-weight: bold;"
                } else {
                    "-fx-text-fill: #CFD8DC; -fx-font-size: 11px; -fx-font-weight: bold;"
                }
                p1Pill.style = if (p1Active) {
                    "-fx-background-color: rgba(0, 245, 255, 0.18); -fx-background-radius: 6; -fx-border-color: #00F5FF; -fx-border-radius: 6; -fx-border-width: 1;"
                } else {
                    "-fx-background-color: transparent;"
                }

                p2Label.text = if (p2Active) "$p2ScoreText${duet.player2Name} (SINGING)" else "$p2ScoreText${duet.player2Name}"
                p2Label.style = if (p2Active) {
                    "-fx-text-fill: #FF1744; -fx-font-size: 12px; -fx-font-weight: bold;"
                } else {
                    "-fx-text-fill: #CFD8DC; -fx-font-size: 11px; -fx-font-weight: bold;"
                }
                p2Pill.style = if (p2Active) {
                    "-fx-background-color: rgba(255, 23, 68, 0.18); -fx-background-radius: 6; -fx-border-color: #FF1744; -fx-border-radius: 6; -fx-border-width: 1;"
                } else {
                    "-fx-background-color: transparent;"
                }

                p1VotesLabel.text = "P1 VOTES: ${midiPlayer.battleVoteManager.votes1}"
                p2VotesLabel.text = "P2 VOTES: ${midiPlayer.battleVoteManager.votes2}"

                val pitchState = midiPlayer.pitchScorer.scoreState.value
                if (pitchState.isSinging) {
                    val isGood = pitchState.rating == "PERFECT" || pitchState.rating == "GOOD"
                    battlePitchOrb.fill = when {
                        pitchState.rating == "PERFECT" -> FxColor.web("#FFD700")
                        isGood -> FxColor.web("#00E676")
                        else -> FxColor.web("#00F5FF")
                    }
                    battlePitchOrb.radius = if (pitchState.rating == "PERFECT") 8.0 else 6.5
                    battleOrbNoteLabel.text = if (pitchState.singerNoteName != "--") "VOICE ${pitchState.singerNoteName}" else "SINGING"
                    battleOrbNoteLabel.style = "-fx-text-fill: #00F5A0; -fx-font-size: 10px; -fx-font-weight: bold;"
                } else {
                    battlePitchOrb.fill = FxColor.web("#37474F")
                    battlePitchOrb.radius = 6.0
                    battleOrbNoteLabel.text = "MIC READY"
                    battleOrbNoteLabel.style = "-fx-text-fill: #90A4AE; -fx-font-size: 10px; -fx-font-weight: bold;"
                }

                val targetP1 = (duet.player1Score.coerceIn(0, 100) / 100.0).coerceIn(0.02, 1.0)
                val targetP2 = (duet.player2Score.coerceIn(0, 100) / 100.0).coerceIn(0.02, 1.0)
                p1ProgressProp.set(p1ProgressProp.get() + (targetP1 - p1ProgressProp.get()) * 0.28)
                p2ProgressProp.set(p2ProgressProp.get() + (targetP2 - p2ProgressProp.get()) * 0.28)
            }

            // D. Update Teleprompter Lyrics & Pre-Lyric 3-2-1 Countdown
            val showLyrics = state.isPlaying && !state.isScoreVisible
            lyricsVBox.isVisible = showLyrics
            if (!showLyrics) {
                lastCountdownStep = 0
                countdownRow.isVisible = false
                countdownRow.isManaged = false
                return
            }

            // Position lyrics in the lower-middle third, comfortably above bottom edge/controls
            // and responsive to window resizing and F11 fullscreen
            val bottomMargin = (h * 0.24).coerceIn(130.0, 260.0)
            StackPane.setMargin(lyricsVBox, Insets(0.0, 44.0, bottomMargin, 44.0))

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

            // Countdown UI + Pulse Animation
            if (isCountingDown) {
                countdownRow.isVisible = true
                countdownRow.isManaged = true
                val step = resolvedCountdown
                countdownNumText.text = step.toString()
                if (step != lastCountdownStep) {
                    lastCountdownStep = step
                    ScaleTransition(Duration.millis(220.0), countdownCircle).apply {
                        fromX = 0.72
                        fromY = 0.72
                        toX = 1.12
                        toY = 1.12
                        isAutoReverse = true
                        cycleCount = 2
                    }.play()
                }
            } else {
                lastCountdownStep = 0
                countdownRow.isVisible = false
                countdownRow.isManaged = false
            }

            // Font sizing with bounds protection matching :app (sentence-case formatted + selected LyricFont)
            val rawSlot1Text = slot1Line?.text?.takeIf { it.isNotBlank() } ?: if (slot2Line == null) "~ ~ ~" else " "
            val rawSlot2Text = slot2Line?.text?.takeIf { it.isNotBlank() } ?: " "
            val slot1Text = if (rawSlot1Text == "~ ~ ~" || rawSlot1Text == " ") rawSlot1Text else LyricSentenceCaseFormatter.formatText(rawSlot1Text)
            val slot2Text = if (rawSlot2Text == "~ ~ ~" || rawSlot2Text == " ") rawSlot2Text else LyricSentenceCaseFormatter.formatText(rawSlot2Text)

            val basePx = (h * 0.056).coerceIn(22.0, 46.0)
            var fontPx = (basePx * settings.lyricFontScale.toDouble().coerceIn(0.75, 1.75)).coerceIn(18.0, 74.0)
            val maxLineWidth = (w - 108.0).coerceAtLeast(300.0)
            val maxLyricsH = (h * 0.30).coerceAtLeast(110.0)
            val probeText = FxText()
            while (fontPx > 18.0) {
                val fxFont = DesktopLyricFontManager.resolveFxFont(settings, fontPx, FxFontWeight.BOLD)
                probeText.font = fxFont
                probeText.text = slot1Text
                val w1 = probeText.layoutBounds.width
                probeText.text = slot2Text
                val w2 = probeText.layoutBounds.width
                val estTotalH = (fontPx * 2.7) + 20.0
                if (w1 <= maxLineWidth && w2 <= maxLineWidth && estTotalH <= maxLyricsH) {
                    break
                }
                fontPx -= 2.0
            }

            lyricsVBox.spacing = (fontPx * 0.34).coerceIn(10.0, 26.0)
            if (settings.isLyricScrimEnabled) {
                lyricsVBox.padding = Insets(10.0, 24.0, 10.0, 24.0)
                lyricsVBox.style = "-fx-background-color: rgba(8, 11, 18, 0.62); -fx-background-radius: 16;"
            } else {
                lyricsVBox.padding = Insets.EMPTY
                lyricsVBox.style = "-fx-background-color: transparent;"
            }
            val fxFont = DesktopLyricFontManager.resolveFxFont(settings, fontPx, FxFontWeight.BOLD)

            renderLyricSlot(
                slot = slot1,
                line = slot1Line,
                displayText = slot1Text,
                isActive = slot1Active,
                lineIndex = slot1Index,
                allLines = lines,
                fxFont = fxFont,
                fontPx = fontPx,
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
                fxFont = fxFont,
                fontPx = fontPx,
                posMs = livePosMs,
                settings = settings
            )
        }

        private fun renderLyricSlot(
            slot: LyricSlotNodes,
            line: DesktopLyricLine?,
            displayText: String,
            isActive: Boolean,
            lineIndex: Int,
            allLines: List<DesktopLyricLine>,
            fxFont: FxFont,
            fontPx: Double,
            posMs: Long,
            settings: DesktopStageSettings
        ) {
            val lineKey = "${line?.timestampMs ?: -1L}|$displayText"
            if (slot.lastLineKey != lineKey) {
                slot.lastLineKey = lineKey
                if (displayText.isNotBlank()) {
                    FadeTransition(Duration.millis(150.0), slot.container).apply {
                        fromValue = 0.35
                        toValue = 1.0
                    }.play()
                }
            }

            val preset = settings.resolvedStylePreset
            val glowIntensity = settings.lyricOutlineGlowIntensity.toDouble().coerceIn(0.0, 2.0)
            val outerStrokeW = ((fontPx * 0.16).coerceIn(3.5, 11.0) * glowIntensity).coerceAtLeast(0.0)
            val innerStrokeW = (outerStrokeW * 0.45).coerceAtLeast(0.0)

            val outlineColor = FxColor.web(preset.outlineHex)
            val deepShadow = DropShadow(
                BlurType.GAUSSIAN,
                FxColor.rgb(0, 0, 0, (0.95 * glowIntensity.coerceIn(0.4, 1.0))),
                8.0 * glowIntensity.coerceIn(0.4, 1.8),
                0.15,
                3.0,
                4.0
            )

            slot.outerStrokeText.apply {
                text = displayText
                font = fxFont
                fill = outlineColor
                stroke = outlineColor
                strokeWidth = outerStrokeW
                isVisible = displayText.isNotBlank() && outerStrokeW > 0.2
                effect = deepShadow
            }

            slot.innerContourText.apply {
                text = displayText
                font = fxFont
                fill = FxColor.WHITE
                stroke = FxColor.WHITE
                strokeWidth = innerStrokeW
                isVisible = displayText.isNotBlank() && innerStrokeW > 0.2
            }

            val (activeColor, singingColor) = if (settings.isDuetBattleEnabled) {
                val turn = if (allLines.isNotEmpty() && lineIndex in allLines.indices) {
                    DuetTurnResolver.resolveTurn(allLines, lineIndex, posMs)
                } else {
                    DuetSingerTurn.PLAYER_1
                }
                when (turn) {
                    DuetSingerTurn.PLAYER_1 -> FxColor.web("#00F5FF") to FxColor.web("#80FFFF")
                    DuetSingerTurn.PLAYER_2 -> FxColor.web("#FF1744") to FxColor.web("#FF8A80")
                    DuetSingerTurn.BOTH -> FxColor.web("#FFD700") to FxColor.web("#FFF59D")
                }
            } else {
                FxColor.web(preset.activeHex) to FxColor.web(preset.singingHex)
            }
            val unsungColor = FxColor.web(preset.unsungHex)

            slot.foregroundText.apply {
                text = displayText
                font = fxFont
                if (!isActive || line == null || displayText.isBlank()) {
                    fill = unsungColor
                    effect = if (glowIntensity > 0.1) deepShadow else null
                } else {
                    val charProg = computeCharProgress(line, displayText, posMs)
                    val charCount = displayText.length.coerceAtLeast(1)
                    val frac = (charProg / charCount.toFloat()).toDouble().coerceIn(0.0, 1.0)
                    val glowSpan = (1.0 / charCount).coerceIn(0.015, 0.08)

                    fill = when {
                        frac <= 0.001 -> unsungColor
                        frac >= 0.999 -> activeColor
                        else -> {
                            val s1 = (frac - 0.004).coerceIn(0.0, 1.0)
                            val s2 = frac.coerceIn(s1, 1.0)
                            val s3 = (frac + glowSpan).coerceIn(s2, 1.0)
                            val s4 = (s3 + 0.005).coerceIn(s3, 1.0)
                            LinearGradient(
                                0.0, 0.0, 1.0, 0.0, true, CycleMethod.NO_CYCLE,
                                Stop(0.0, activeColor),
                                Stop(s1, activeColor),
                                Stop(s2, singingColor),
                                Stop(s3, singingColor),
                                Stop(s4, unsungColor),
                                Stop(1.0, unsungColor)
                            )
                        }
                    }
                    effect = if (glowIntensity > 0.1) {
                        DropShadow(
                            BlurType.GAUSSIAN,
                            FxColor.web(preset.glowHex, (0.55 * glowIntensity).coerceIn(0.0, 0.95)),
                            10.0 * glowIntensity,
                            0.15,
                            2.0,
                            3.0
                        )
                    } else null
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

            // 4. PRE-LYRIC COUNTDOWN (Fallback Swing rendering when JavaFX is unavailable)
            if (jfxPanel == null && stageSettings.isCountdownEnabled && state.isPlaying && !state.isScoreVisible && state.countdownRemaining in 1..3) {
                drawCountdown(g2, w, h, state.countdownRemaining)
            }

            // 5. REAL-TIME VOCAL PITCH & ACCURACY GUIDE (If enabled in settings)
            if (!state.isScoreVisible && state.isPlaying && stageSettings.isPitchGuideEnabled) {
                drawLivePitchGuide(g2, w, h)
            }

            // 6. 2-LINE SWEEPING LYRICS (Fallback Swing rendering when JavaFX is unavailable)
            if (jfxPanel == null && state.isPlaying && !state.isScoreVisible) {
                drawLyrics(g2, w, h, state)
            }

            // 6b. SWING FALLBACK STAGE BANNERS, REACTIONS, DARE BADGE, BATTLE BAR & GREETING MARQUEE
            if (jfxPanel == null) {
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
                DesktopIcons.drawCloseIcon(g2, cx, cy, 6f, Color.WHITE)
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
                "PERFECT" -> "PERFECT"
                "GOOD" -> "GOOD"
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

            val topText = if (topTextRaw.isBlank() || topTextRaw == "~ ~ ~") "~ ~ ~" else LyricSentenceCaseFormatter.formatText(topTextRaw)
            val botText = if (botTextRaw.isBlank() || botTextRaw == "~ ~ ~") "~ ~ ~" else LyricSentenceCaseFormatter.formatText(botTextRaw)

            val baseSize = (h * 0.055f).coerceIn(20f, 44f)
            val desiredSize = (baseSize * stageSettings.lyricFontScale).coerceIn(18f, 62f)

            // Dynamic Font Bounds Protection to prevent overlapping or clipping
            val maxSpaceH = (h * 0.28f).toInt()
            val maxLineWidth = (w - 90f).coerceAtLeast(300f)
            var font = DesktopLyricFontManager.resolveAwtFont(stageSettings, Font.BOLD, desiredSize)
            g2.font = font
            var fm = g2.fontMetrics

            while ((fm.stringWidth(topText) > maxLineWidth || fm.stringWidth(botText) > maxLineWidth || fm.height * 2 + 28 > maxSpaceH) && font.size > 16) {
                font = font.deriveFont(Font.BOLD, (font.size - 2).toFloat())
                g2.font = font
                fm = g2.fontMetrics
            }

            val topW = fm.stringWidth(topText)
            val botW = fm.stringWidth(botText)

            val topX = (w - topW) / 2
            val topY = (h * 0.56f).toInt()

            val lineSpacing = (fm.height * 1.32f).toInt().coerceAtLeast(38)
            val botX = (w - botW) / 2
            val botY = topY + lineSpacing

            val sweep = (activeLine?.getSweepProgress(livePosMs) ?: state.sweepProgress).coerceIn(0f, 1f)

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
                val boxW = (w * 0.56f).coerceIn(380f, 680f)
                val boxH = 92f
                val boxX = (w - boxW) / 2f
                val boxY = 76f
                g2.color = Color(12, 18, 34, 240)
                g2.fill(RoundRectangle2D.Float(boxX, boxY, boxW, boxH, 20f, 20f))
                g2.color = Color(0xFF, 0xD7, 0x00)
                g2.stroke = BasicStroke(2f)
                g2.draw(RoundRectangle2D.Float(boxX, boxY, boxW, boxH, 20f, 20f))

                g2.font = Font("Segoe UI", Font.BOLD, 11)
                g2.color = Color(0x00, 0xE5, 0xFF)
                val hdr = "NEXT ON STAGE"
                val hw = g2.fontMetrics.stringWidth(hdr)
                g2.drawString(hdr, boxX + (boxW - hw) / 2f, boxY + 22f)

                val singerLine = state.currentSinger?.trim()?.takeIf { it.isNotBlank() } ?: "NOW SINGING"
                g2.font = Font("Segoe UI", Font.BOLD, 20)
                g2.color = Color(0xFF, 0xD7, 0x00)
                val sw = g2.fontMetrics.stringWidth(singerLine)
                DesktopIcons.drawMicIcon(g2, boxX + (boxW - sw) / 2f - 22f, boxY + 34f, 16f, Color(0xFF, 0xD7, 0x00))
                g2.drawString(singerLine, boxX + (boxW - sw) / 2f, boxY + 50f)

                val songLine = if (song.artist.isNotBlank()) "${song.title} - ${song.artist}" else song.title
                g2.font = Font("Segoe UI", Font.BOLD, 14)
                g2.color = Color.WHITE
                val lw = g2.fontMetrics.stringWidth(songLine)
                g2.drawString(songLine, boxX + (boxW - lw) / 2f, boxY + 74f)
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
                else -> 808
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
                    0 -> { // DISPLAY & VIDEO (BGV) + STAGE & LYRICS
                        drawSettingsSectionCard(scrollG2, dx + 10f, 98f, 380f, 300f, "DISPLAY & STAGE VIDEO", Color(0x00, 0xF5, 0xFF)) { ix, iy ->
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

                        val scale = stageSettings.lyricFontScale
                        val scaleLabel = if (scale <= 0.92f) "85% Small" else if (scale <= 1.05f) "100% Normal" else if (scale <= 1.25f) "120% Concert" else if (scale <= 1.40f) "135% Huge TV" else "150% Giant"
                        draw3DCompactSettingRow(scrollG2, dx, 264f, "Stage Display Scale", scaleLabel, Color(0x29, 0xB6, 0xF6))

                        val scrimLabel = if (stageSettings.isLyricScrimEnabled) "ON" else "OFF"
                        val scrimColor = if (stageSettings.isLyricScrimEnabled) Color(0x00, 0xE6, 0x76) else Color(140, 155, 175)
                        draw3DCompactSettingRow(scrollG2, dx, 308f, "Lyric Contrast Scrim", scrimLabel, scrimColor)

                        val bgvShort = currentBgvName.take(12)
                        draw3DActionSettingRow(scrollG2, dx, 352f, "BGV: $bgvShort", "Next Video >", Color(0x00, 0xF5, 0xFF))

                        // Section Card 2: STAGE & LYRICS
                        drawSettingsSectionCard(scrollG2, dx + 10f, 408f, 380f, 226f, "STAGE & LYRICS", Color(0x00, 0xBF, 0xFF)) { ix, iy ->
                            DesktopIcons.drawStarIcon(scrollG2, ix + 6f, iy + 6f, 12f, Color(0x00, 0xBF, 0xFF))
                        }

                        val activePreset = stageSettings.resolvedStylePreset
                        val presetColor = try {
                            Color.decode(if (activePreset == LyricStylePreset.BOSSING_CLASSIC) "#2979FF" else activePreset.activeHex)
                        } catch (_: Exception) {
                            Color(0x00, 0xF5, 0xFF)
                        }
                        draw3DCompactSettingRow(scrollG2, dx, 442f, "Lyric Style Preset", activePreset.displayName, presetColor)

                        val paletteY = 486f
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
                            scrollG2, dx, 530f,
                            title = "Outline / Glow Intensity",
                            valueText = "$glowPct%",
                            fraction = (stageSettings.lyricOutlineGlowIntensity / 2.0f).coerceIn(0f, 1f),
                            accentColor = Color(0x00, 0xBF, 0xFF)
                        )

                        val cdLabel = if (stageSettings.isCountdownEnabled) "ON" else "OFF"
                        val cdColor = if (stageSettings.isCountdownEnabled) Color(0x00, 0xE6, 0x76) else Color(140, 155, 175)
                        draw3DCompactSettingRow(scrollG2, dx, 582f, "Pre-Lyric Countdown", cdLabel, cdColor)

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

                        val micLive = midiPlayer.pitchScorer.micCapture.isActive || stageSettings.isMicEnabled
                        val micLabel = if (micLive) "LIVE (ON)" else "OFF"
                        val micColor = if (micLive) Color(0x00, 0xE6, 0x76) else Color(140, 155, 175)
                        draw3DActionSettingRow(scrollG2, dx, 376f, "Microphone Monitor", micLabel, micColor)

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

                        draw3DCompactSettingRow(scrollG2, dx, 554f, "Synthesizer Engine", stageSettings.synthEngine, Color(0xFF, 0xE6, 0x00))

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
                        val streamText = if (telemetry.isStreamRunning) "RESTART (${telemetry.sampleRateHz}Hz)" else "START STREAM"
                        val streamClr = if (telemetry.isStreamRunning) Color(0x00, 0xF5, 0xFF) else Color(0xFF, 0xB3, 0x00)
                        draw3DActionSettingRow(scrollG2, dx, 776f, "WASAPI Stream", streamText, streamClr)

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

                        val duetLabel = if (stageSettings.isDuetBattleEnabled) "ON (P1 vs P2)" else "OFF (Solo)"
                        val duetColor = if (stageSettings.isDuetBattleEnabled) Color(0xFF, 0x8A, 0x80) else Color(140, 155, 175)
                        draw3DCompactSettingRow(scrollG2, dx, 132f, "Duet Battle Mode", duetLabel, duetColor)

                        draw3DActionSettingRow(scrollG2, dx, 176f, "P1: ${stageSettings.duetPlayer1Name.take(14)}", "Edit P1 >", Color(0x00, 0xF5, 0xFF))
                        draw3DActionSettingRow(scrollG2, dx, 220f, "P2: ${stageSettings.duetPlayer2Name.take(14)}", "Edit P2 >", Color(0xFF, 0x8A, 0x80))
                        draw3DActionSettingRow(scrollG2, dx, 264f, "Duet Battle Scores", "Reset (0 vs 0)", Color(0xFF, 0xD7, 0x00))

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
                        drawSettingsSectionCard(scrollG2, dx + 10f, 408f, 380f, 388f, "PARTY SYSTEM & WEB ADMIN", Color(0xFF, 0xE6, 0x00)) { ix, iy ->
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

                        draw3DActionSettingRow(scrollG2, dx, 750f, "Printable Songbook", "EXPORT HTML >", Color(0x00, 0xF5, 0xA0))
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
}

private data class Tuple4<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
