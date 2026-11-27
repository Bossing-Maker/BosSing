package com.example.midikaraokeplayer.desktop.ui

import com.example.midikaraokeplayer.desktop.audio.DesktopAudioEngine
import com.example.midikaraokeplayer.desktop.audio.DesktopSoundFontManager
import com.example.midikaraokeplayer.desktop.audio.DesktopVocalPreset
import com.example.midikaraokeplayer.desktop.library.DesktopBlobSongLibraryRepository
import com.example.midikaraokeplayer.desktop.model.DesktopSongItem
import com.example.midikaraokeplayer.desktop.model.DesktopStageSettings
import com.example.midikaraokeplayer.desktop.model.DesktopStageSettingsManager
import com.example.midikaraokeplayer.desktop.model.LyricStylePreset
import com.example.midikaraokeplayer.desktop.player.DesktopMidiPlayer
import com.example.midikaraokeplayer.desktop.server.DesktopKaraokeHttpServer
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import javafx.application.Platform
import javafx.embed.swing.JFXPanel
import javafx.geometry.Insets
import javafx.geometry.Pos
import javafx.scene.Scene
import javafx.scene.control.Button as FxButton
import javafx.scene.control.Label as FxLabel
import javafx.scene.control.PasswordField as FxPasswordField
import javafx.scene.control.ScrollPane
import javafx.scene.control.Slider
import javafx.scene.control.TextField as FxTextField
import javafx.scene.control.ToggleButton
import javafx.scene.image.ImageView
import javafx.scene.image.WritableImage
import javafx.scene.input.Clipboard
import javafx.scene.input.ClipboardContent
import javafx.scene.layout.HBox
import javafx.scene.layout.Priority
import javafx.scene.layout.Region
import javafx.scene.layout.StackPane
import javafx.scene.layout.VBox
import javafx.scene.paint.Color as FxColor
import javafx.stage.FileChooser
import java.awt.*
import java.awt.event.KeyAdapter
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.io.File
import java.util.EnumMap
import java.util.Locale
import java.util.concurrent.CompletableFuture
import javax.swing.*
import javax.swing.border.EmptyBorder
import javax.swing.border.LineBorder

/**
 * Desktop Host Window for BosSing Karaoke Player.
 * Styled with BosSing Arcade Theme: Deep Black (#080B12), Electric Blue (#00BFFF),
 * Neon Green (#00F5A0), and Gold (#FFD700).
 *
 * Supports direct PC keyboard controls:
 * - Number keys (0-9 / Numpad): Enter 6-digit song number
 * - Spacebar: Play / Pause
 * - Enter: Commit Reservation
 * - Backspace / Escape: Clear Dialed Digits
 * - +/-: Pitch Transposition
 */
class DesktopKaraokeWindow(
    private val repository: DesktopBlobSongLibraryRepository,
    private val midiPlayer: DesktopMidiPlayer,
    private val server: DesktopKaraokeHttpServer
) : JFrame("BosSingKaraokePC - Host Edition") {

    private val dialDisplay = JLabel("000000", SwingConstants.CENTER)
    private val dialPreview = JLabel("Enter 6-digit song number", SwingConstants.CENTER)
    private val nowPlayingLabel = JLabel("SELECT A SONG", SwingConstants.CENTER)
    private val teleprompterLabel = JLabel("[Lyrics will sweep here as you sing]", SwingConstants.CENTER)
    private val nowArtistLabel = JLabel("Host Standby", SwingConstants.CENTER)
    private val keyLabel = JLabel("KEY: 0", SwingConstants.CENTER)
    private val tempoLabel = JLabel("TEM: 0", SwingConstants.CENTER)
    private val timeLabel = JLabel("00:00 / 00:00", SwingConstants.CENTER)
    private val seekBar = JProgressBar(0, 1000)
    private val serverUrlLabel = JLabel("Web Remote: ${server.serverUrl}", SwingConstants.CENTER)
    private val searchField = JTextField()
    private val songListModel = DefaultListModel<String>()
    private val songList = JList(songListModel)

    private val statusFooter = JLabel("", SwingConstants.LEFT)
    private val btnSoundFont = JButton("SoundFont")
    private val btnMic = JButton("Mic: LIVE")
    private val btnMelody = JButton("Guide: AUTO")
    private val btnCoinMode = JButton("Freeplay")
    private val btnAddCoin = JButton("+Coin (C)")
    private val btnMuteDeck = JButton("MUTE")
    private val volumeSliderDeck = JSlider(0, 150, 80)
    private val volumePctDeck = JLabel("80%", SwingConstants.CENTER)
    private var isUpdatingDeckSlider = false
    private val tabbedPane = JTabbedPane(JTabbedPane.TOP)

    private val searchResults = mutableListOf<DesktopSongItem>()
    private var dialBuffer = ""
    private val playbackExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "BosSing-HostPlayback").apply { isDaemon = true }
    }
    @Volatile
    private var isSyncingSettingsUi = false
    private var refreshJavaFxSettingsUi: ((DesktopStageSettings) -> Unit)? = null

    val stageWindow = DesktopStageWindow(repository, midiPlayer, server)

    init {
        defaultCloseOperation = EXIT_ON_CLOSE
        setSize(980, 760)
        minimumSize = Dimension(840, 620)
        setLocationRelativeTo(null)
        contentPane.background = Color(0x08, 0x0B, 0x12)
        layout = BorderLayout(10, 10)

        // Wire server callbacks so mobile Web Remote mirrors Host Console & Settings
        server.onCycleBgvRequested = {
            val next = stageWindow.nextBgvVideo()
            SwingUtilities.invokeLater { updateStatusFooter() }
            next
        }
        server.onGetCurrentBgvName = { stageWindow.currentBgvName }
        server.onGetStageSettings = { stageWindow.stageSettings }
        server.onUpdateStageSettings = { transform ->
            updateAndPersistStageSettings(transform)
            midiPlayer.applyStageSettings(stageWindow.stageSettings)
        }
        stageWindow.onStageSettingsChanged = { updated ->
            refreshJavaFxSettingsUi?.invoke(updated)
            SwingUtilities.invokeLater { updateStatusFooter() }
        }
        server.onPlaySongDirect = { song ->
            val bytes = repository.extractMidiBytes(song)
            if (bytes != null && DesktopBlobSongLibraryRepository.isValidMidiHeader(bytes)) {
                midiPlayer.playMidi(bytes, song)
            } else {
                false
            }
        }
        if (!stageWindow.stageSettings.isRemoteServerEnabled && server.isRunning.get()) {
            server.stop()
        }

        // Ensure SoundFont is loaded asynchronously into MidiPlayer if not already active
        if (!midiPlayer.isSoundFontActive) {
            val sf = repository.findSoundFontFile()
            if (sf != null) {
                btnSoundFont.text = "Loading SF2..."
                btnSoundFont.isEnabled = false
                midiPlayer.loadSoundFontAsync(sf) {
                    SwingUtilities.invokeLater {
                        btnSoundFont.text = "SoundFont"
                        btnSoundFont.isEnabled = true
                        updateStatusFooter()
                    }
                }
            }
        }

        // Start microphone input if enabled in settings
        if (stageWindow.stageSettings.isMicEnabled) {
            try {
                midiPlayer.pitchScorer.start(-1)
            } catch (_: Exception) {}
        }

        // Set application icon from BosSing.Icon.png or kara.ico if present
        val appDir = com.example.midikaraokeplayer.desktop.DesktopAppDirectoryResolver.resolveAppRootDir()
        val iconCandidates = listOf(
            File(appDir, "Assets/Icon/BosSing.Icon.png"),
            File(appDir, "Assets/Icon/kara.ico"),
            File(appDir, "kara.ico"),
            File("kara.ico"),
            File("E:/BosSingKaraokePC/Assets/Icon/BosSing.Icon.png")
        )
        for (ico in iconCandidates) {
            if (ico.exists()) {
                try {
                    iconImage = ImageIcon(ico.absolutePath).image
                    break
                } catch (_: Exception) {}
            }
        }

        buildUI()
        setupKeyboardInterception()
        startSyncTimer()
    }

    private fun buildUI() {
        val rootPanel = JPanel(BorderLayout(12, 12))
        rootPanel.background = Color(0x08, 0x0B, 0x12)
        rootPanel.border = EmptyBorder(12, 14, 12, 14)

        // Top Marquee / Branding Header
        val headerPanel = JPanel(BorderLayout(8, 4))
        headerPanel.background = Color(0x0F, 0x15, 0x22)
        headerPanel.border = BorderFactory.createCompoundBorder(
            LineBorder(Color(0x00, 0xBF, 0xFF), 1, true),
            EmptyBorder(8, 12, 8, 12)
        )

        val titleLabel = JLabel("BOS-SING KARAOKE PLAYER (PC EDITION)", SwingConstants.CENTER)
        titleLabel.font = Font("Segoe UI", Font.BOLD, 18)
        titleLabel.foreground = Color(0x00, 0xF5, 0xA0)

        serverUrlLabel.font = Font("Segoe UI", Font.BOLD, 12)
        serverUrlLabel.foreground = Color(0xFF, 0xD7, 0x00)

        headerPanel.add(titleLabel, BorderLayout.CENTER)
        headerPanel.add(serverUrlLabel, BorderLayout.SOUTH)

        // Center Content Split: Left Dialpad & Control Deck, Right Song Search & List
        val centerSplit = JPanel(GridLayout(1, 2, 14, 0))
        centerSplit.isOpaque = false

        // Left Panel: Arcade Dialpad & Now Playing Deck
        val leftDeck = JPanel(BorderLayout(8, 8))
        leftDeck.isOpaque = false

        val dialCard = JPanel(GridLayout(6, 1, 4, 4))
        dialCard.background = Color(0x0F, 0x15, 0x22)
        dialCard.border = BorderFactory.createCompoundBorder(
            LineBorder(Color(0xFF, 0xD7, 0x00), 1, true),
            EmptyBorder(10, 10, 10, 10)
        )

        dialDisplay.font = Font("Consolas", Font.BOLD, 36)
        dialDisplay.foreground = Color(0x00, 0xF5, 0xA0)

        dialPreview.font = Font("Segoe UI", Font.PLAIN, 12)
        dialPreview.foreground = Color(0xFF, 0xD7, 0x00)

        nowPlayingLabel.font = Font("Segoe UI", Font.BOLD, 15)
        nowPlayingLabel.foreground = Color(0xE8, 0xED, 0xF5)

        teleprompterLabel.font = Font("Segoe UI", Font.BOLD, 13)
        teleprompterLabel.foreground = Color(0xFF, 0xD7, 0x00)

        nowArtistLabel.font = Font("Segoe UI", Font.PLAIN, 12)
        nowArtistLabel.foreground = Color(0x8F, 0x9C, 0xAE)

        val seekRow = JPanel(BorderLayout(8, 0))
        seekRow.isOpaque = false
        seekBar.background = Color(0x18, 0x22, 0x36)
        seekBar.foreground = Color(0x00, 0xF5, 0xA0)
        seekBar.isBorderPainted = false
        seekBar.cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        seekBar.addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                val dur = midiPlayer.playbackState.value.durationMs
                if (dur > 0 && seekBar.width > 0) {
                    val frac = (e.x.toDouble() / seekBar.width.toDouble()).coerceIn(0.0, 1.0)
                    midiPlayer.seek((dur * frac).toLong())
                }
            }
        })
        timeLabel.font = Font("Consolas", Font.BOLD, 11)
        timeLabel.foreground = Color(0x00, 0xBF, 0xFF)
        seekRow.add(seekBar, BorderLayout.CENTER)
        seekRow.add(timeLabel, BorderLayout.EAST)

        dialCard.add(dialDisplay)
        dialCard.add(dialPreview)
        dialCard.add(nowPlayingLabel)
        dialCard.add(teleprompterLabel)
        dialCard.add(nowArtistLabel)
        dialCard.add(seekRow)

        // Arcade On-Screen Number Keypad
        val numKeypad = JPanel(GridLayout(4, 3, 6, 6))
        numKeypad.isOpaque = false

        val btnLabels = arrayOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "CLR", "0", "OK")
        for (lbl in btnLabels) {
            val btn = JButton(lbl)
            btn.font = Font("Consolas", Font.BOLD, 18)
            btn.isFocusable = false
            btn.isFocusPainted = false

            when (lbl) {
                "CLR" -> {
                    btn.background = Color(0x80, 0x1A, 0x1A)
                    btn.foreground = Color(0xFF, 0x8A, 0x80)
                    btn.addActionListener { clearDialBuffer() }
                }
                "OK" -> {
                    btn.background = Color(0x1B, 0x5E, 0x20)
                    btn.foreground = Color(0x00, 0xF5, 0xA0)
                    btn.addActionListener { commitDialedSong() }
                }
                else -> {
                    btn.background = Color(0x18, 0x22, 0x34)
                    btn.foreground = Color(0xE8, 0xED, 0xF5)
                    btn.addActionListener { appendDialDigit(lbl[0]) }
                }
            }
            numKeypad.add(btn)
        }

        // Live Pitch & Tempo Adjust Row (Mirrors :app Key/Tempo Readouts & Buttons)
        val pitchTempoRow = JPanel(GridLayout(1, 6, 4, 0))
        pitchTempoRow.isOpaque = false

        val btnKeyMinus = JButton("KEY -")
        val btnKeyPlus = JButton("KEY +")
        val btnTemMinus = JButton("TEM -")
        val btnTemPlus = JButton("TEM +")

        keyLabel.font = Font("Consolas", Font.BOLD, 11)
        keyLabel.foreground = Color(0xFF, 0xD7, 0x00)
        tempoLabel.font = Font("Consolas", Font.BOLD, 11)
        tempoLabel.foreground = Color(0x00, 0xF5, 0xA0)

        val ctrlBtns = listOf(btnKeyMinus, btnKeyPlus, btnTemMinus, btnTemPlus)
        for (b in ctrlBtns) {
            b.background = Color(0x16, 0x1D, 0x2E)
            b.foreground = Color(0x00, 0xBF, 0xFF)
            b.font = Font("Segoe UI", Font.BOLD, 11)
            b.isFocusable = false
            b.isFocusPainted = false
        }

        btnKeyMinus.addActionListener { midiPlayer.setKey(midiPlayer.playbackState.value.currentKey - 1) }
        btnKeyPlus.addActionListener { midiPlayer.setKey(midiPlayer.playbackState.value.currentKey + 1) }
        btnTemMinus.addActionListener { midiPlayer.setTempo(midiPlayer.playbackState.value.currentTempo - 1) }
        btnTemPlus.addActionListener { midiPlayer.setTempo(midiPlayer.playbackState.value.currentTempo + 1) }

        pitchTempoRow.add(btnKeyMinus)
        pitchTempoRow.add(keyLabel)
        pitchTempoRow.add(btnKeyPlus)
        pitchTempoRow.add(btnTemMinus)
        pitchTempoRow.add(tempoLabel)
        pitchTempoRow.add(btnTemPlus)

        // Transport Controls Row (Prev, Play, Pause, Stop, Next)
        val transportRow = JPanel(GridLayout(1, 5, 6, 0))
        transportRow.isOpaque = false

        val btnPrev = JButton("PREV")
        val btnPlay = JButton("PLAY")
        val btnPause = JButton("PAUSE")
        val btnStop = JButton("STOP")
        val btnSkip = JButton("NEXT")

        btnPrev.background = Color(0x16, 0x22, 0x38)
        btnPrev.foreground = Color(0x00, 0xBF, 0xFF)
        btnPlay.background = Color(0x1B, 0x5E, 0x20)
        btnPlay.foreground = Color(0x00, 0xF5, 0xA0)
        btnPause.background = Color(0x3E, 0x27, 0x23)
        btnPause.foreground = Color(0xFF, 0xB7, 0x4D)
        btnStop.background = Color(0x80, 0x1A, 0x1A)
        btnStop.foreground = Color(0xFF, 0x8A, 0x80)
        btnSkip.background = Color(0x0D, 0x47, 0xA1)
        btnSkip.foreground = Color(0x40, 0xC4, 0xFF)

        for (tb in listOf(btnPrev, btnPlay, btnPause, btnStop, btnSkip)) {
            tb.font = Font("Segoe UI", Font.BOLD, 11)
            tb.isFocusable = false
            tb.isFocusPainted = false
        }

        btnPrev.addActionListener {
            midiPlayer.seek(0L)
            if (!midiPlayer.playbackState.value.isPlaying && midiPlayer.playbackState.value.currentSong != null) {
                midiPlayer.resume()
            }
            midiPlayer.showHudMessage("REPLAYING TRACK FROM START")
        }
        btnPlay.addActionListener {
            val num = dialBuffer.toIntOrNull()
            if (num != null && num > 0) {
                val song = repository.findSongByNumber(num)
                if (song != null) {
                    playSongDirect(song)
                    clearDialBuffer()
                    return@addActionListener
                }
            }
            if (!midiPlayer.playbackState.value.isPlaying) {
                midiPlayer.resume()
            }
        }
        btnPause.addActionListener { midiPlayer.pause() }
        btnStop.addActionListener { midiPlayer.stop() }
        btnSkip.addActionListener {
            val nextSong = synchronized(server.reservationQueue) {
                if (server.reservationQueue.isNotEmpty()) server.reservationQueue.removeAt(0) else null
            }
            if (nextSong != null) {
                val s = repository.findSongByNumber(nextSong.number)
                if (s != null) playSongDirect(s)
            } else {
                midiPlayer.stop()
            }
        }

        transportRow.add(btnPrev)
        transportRow.add(btnPlay)
        transportRow.add(btnPause)
        transportRow.add(btnStop)
        transportRow.add(btnSkip)

        // Master Volume, Mute & Cheer Deck Strip (Mirrors :app PlaybackControlDeck)
        val deckVolumeRow = JPanel(BorderLayout(6, 0))
        deckVolumeRow.isOpaque = false

        btnMuteDeck.background = Color(0x16, 0x1D, 0x2E)
        btnMuteDeck.foreground = Color(0x00, 0xBF, 0xFF)
        btnMuteDeck.font = Font("Segoe UI", Font.BOLD, 11)
        btnMuteDeck.isFocusable = false
        btnMuteDeck.isFocusPainted = false
        btnMuteDeck.addActionListener {
            midiPlayer.toggleMasterMute()
        }

        val initVolPct = (stageWindow.stageSettings.masterVolume.coerceIn(0f, 1.5f) * 100f).toInt()
        volumeSliderDeck.value = initVolPct
        volumeSliderDeck.background = Color(0x08, 0x0B, 0x12)
        volumeSliderDeck.foreground = Color(0x00, 0xF5, 0xA0)
        volumeSliderDeck.isFocusable = false
        volumeSliderDeck.addChangeListener {
            if (!isUpdatingDeckSlider) {
                val gain = (volumeSliderDeck.value / 100.0f).coerceIn(0f, 1.5f)
                midiPlayer.setMasterMusicVolume(gain)
                volumePctDeck.text = "${volumeSliderDeck.value}%"
                if (!volumeSliderDeck.valueIsAdjusting) {
                    updateAndPersistStageSettings { it.copy(masterVolume = gain) }
                }
            }
        }

        volumePctDeck.text = "$initVolPct%"
        volumePctDeck.font = Font("Consolas", Font.BOLD, 11)
        volumePctDeck.foreground = Color(0x00, 0xF5, 0xA0)
        volumePctDeck.preferredSize = Dimension(42, 22)

        val btnCheerDeck = JButton("CHEER")
        btnCheerDeck.background = Color(0x14, 0x3D, 0x29)
        btnCheerDeck.foreground = Color(0xFF, 0xD7, 0x00)
        btnCheerDeck.font = Font("Segoe UI", Font.BOLD, 11)
        btnCheerDeck.isFocusable = false
        btnCheerDeck.isFocusPainted = false
        btnCheerDeck.toolTipText = "Trigger live party applause/cheer sound effect"
        btnCheerDeck.addActionListener {
            midiPlayer.scoreEngine.playSoundFx("cheer")
        }

        val volRightBox = JPanel(BorderLayout(4, 0))
        volRightBox.isOpaque = false
        volRightBox.add(volumePctDeck, BorderLayout.WEST)
        volRightBox.add(btnCheerDeck, BorderLayout.EAST)

        deckVolumeRow.add(btnMuteDeck, BorderLayout.WEST)
        deckVolumeRow.add(volumeSliderDeck, BorderLayout.CENTER)
        deckVolumeRow.add(volRightBox, BorderLayout.EAST)

        val leftControlStack = JPanel(BorderLayout(0, 6))
        leftControlStack.isOpaque = false
        leftControlStack.add(numKeypad, BorderLayout.CENTER)

        val subControlBar = JPanel(GridLayout(3, 1, 0, 5))
        subControlBar.isOpaque = false
        subControlBar.add(pitchTempoRow)
        subControlBar.add(transportRow)
        subControlBar.add(deckVolumeRow)
        leftControlStack.add(subControlBar, BorderLayout.SOUTH)

        leftDeck.add(dialCard, BorderLayout.NORTH)
        leftDeck.add(leftControlStack, BorderLayout.CENTER)

        // Right Panel: Song Library Search & Result List
        val rightDeck = JPanel(BorderLayout(0, 8))
        rightDeck.isOpaque = false

        val searchPanel = JPanel(BorderLayout(6, 0))
        searchPanel.isOpaque = false

        searchField.background = Color(0x12, 0x19, 0x28)
        searchField.foreground = Color(0xE8, 0xED, 0xF5)
        searchField.caretColor = Color(0x00, 0xF5, 0xA0)
        searchField.font = Font("Segoe UI", Font.PLAIN, 14)
        searchField.border = BorderFactory.createCompoundBorder(
            LineBorder(Color(0x28, 0x38, 0x54), 1, true),
            EmptyBorder(6, 10, 6, 10)
        )

        val searchLabel = JLabel("SEARCH: ", SwingConstants.LEFT)
        searchLabel.foreground = Color(0x00, 0xBF, 0xFF)
        searchLabel.font = Font("Segoe UI", Font.BOLD, 12)

        searchPanel.add(searchLabel, BorderLayout.WEST)
        searchPanel.add(searchField, BorderLayout.CENTER)

        songList.background = Color(0x0D, 0x14, 0x22)
        songList.foreground = Color(0xE8, 0xED, 0xF5)
        songList.selectionBackground = Color(0x00, 0xBF, 0xFF)
        songList.selectionForeground = Color(0x08, 0x0B, 0x12)
        songList.font = Font("Segoe UI", Font.PLAIN, 13)

        val listScroll = JScrollPane(songList)
        listScroll.border = LineBorder(Color(0x28, 0x38, 0x54), 1, true)

        rightDeck.add(searchPanel, BorderLayout.NORTH)
        rightDeck.add(listScroll, BorderLayout.CENTER)

        centerSplit.add(leftDeck)
        centerSplit.add(rightDeck)

        // Bottom Action Bar: SoundFont, Mic, Melody Guide, Coin Mode, Stage Launch
        val bottomBar = JPanel(GridLayout(1, 6, 8, 0))
        bottomBar.isOpaque = false

        val btnStageView = JButton(getScreenRouteButtonText())
        btnStageView.background = Color(0x00, 0xF5, 0xA0)
        btnStageView.foreground = Color(0x08, 0x0B, 0x12)
        btnStageView.font = Font("Segoe UI", Font.BOLD, 12)
        btnStageView.isFocusable = false

        btnStageView.addActionListener {
            launchStageWindow()
        }

        val activeDir = repository.activeBosSingDirectory ?: repository.resolveBosSingDirectory()
        val btnOpenBosSing = JButton("Master Assets Folder")
        btnOpenBosSing.background = Color(0x16, 0x1D, 0x2E)
        btnOpenBosSing.foreground = Color(0xFF, 0xD7, 0x00)
        btnOpenBosSing.isFocusable = false
        btnOpenBosSing.isFocusPainted = false
        btnOpenBosSing.font = Font("Segoe UI", Font.BOLD, 12)
        btnOpenBosSing.toolTipText = "Open BosSing Assets master folder in Windows Explorer"
        btnOpenBosSing.addActionListener {
            try { Desktop.getDesktop().open(activeDir) } catch (_: Exception) {}
        }

        val btnOpenFolder = JButton("Songs Folder")
        btnOpenFolder.background = Color(0x16, 0x1D, 0x2E)
        btnOpenFolder.foreground = Color(0x00, 0xF5, 0xA0)
        btnOpenFolder.isFocusable = false
        btnOpenFolder.isFocusPainted = false
        btnOpenFolder.font = Font("Segoe UI", Font.BOLD, 12)
        btnOpenFolder.toolTipText = "Open Songs in Windows Explorer to drop your MIDI files (.mid)"
        btnOpenFolder.addActionListener {
            val dir = repository.activeBosSingDirectory ?: repository.resolveBosSingDirectory()
            val songsDir = File(dir, "Songs")
            if (!songsDir.exists()) songsDir.mkdirs()
            try {
                Desktop.getDesktop().open(songsDir)
            } catch (_: Exception) {
                try { Desktop.getDesktop().open(dir) } catch (_: Exception) {}
            }
        }

        val activeAssetsDir = repository.activeBosSingDirectory
            ?: File(com.example.midikaraokeplayer.desktop.DesktopAppDirectoryResolver.resolveAppRootDir(), "Assets")
        val activeSfDir = if (File(activeAssetsDir, "SoundFonts").exists()) File(activeAssetsDir, "SoundFonts")
            else File(activeAssetsDir, "Assets/SoundFonts")

        val btnRefresh = JButton("Refresh")
        btnRefresh.background = Color(0x16, 0x1D, 0x2E)
        btnRefresh.foreground = Color(0x00, 0xBF, 0xFF)
        btnRefresh.isFocusable = false
        btnRefresh.isFocusPainted = false
        btnRefresh.font = Font("Segoe UI", Font.BOLD, 12)
        btnRefresh.toolTipText = "Rescan ${activeAssetsDir.absolutePath} for songs and SoundFonts"
        btnRefresh.addActionListener {
            repository.initialize()
            if (!midiPlayer.isSoundFontActive) {
                repository.findSoundFontFile()?.let { sf ->
                    btnSoundFont.text = "Loading SF2..."
                    btnSoundFont.isEnabled = false
                    midiPlayer.loadSoundFontAsync(sf) {
                        SwingUtilities.invokeLater {
                            btnSoundFont.text = "SoundFont"
                            btnSoundFont.isEnabled = true
                            updateStatusFooter()
                        }
                    }
                }
            }
            updateStatusFooter()
            performSearch(searchField.text)
        }

        btnSoundFont.background = Color(0x16, 0x1D, 0x2E)
        btnSoundFont.foreground = if (midiPlayer.isSoundFontActive) Color(0x00, 0xF5, 0xA0) else Color(0xFF, 0xD7, 0x00)
        btnSoundFont.isFocusable = false
        btnSoundFont.isFocusPainted = false
        btnSoundFont.font = Font("Segoe UI", Font.BOLD, 12)
        btnSoundFont.toolTipText = "Configure SoundFont (.sf2) bank or reload ${activeSfDir.absolutePath}"
        btnSoundFont.addActionListener {
            showSoundFontDialog()
        }

        val btnSwitchBgv = JButton("BGV: ${stageWindow.currentBgvName}")
        btnSwitchBgv.background = Color(0x16, 0x1D, 0x2E)
        btnSwitchBgv.foreground = Color(0x00, 0xBF, 0xFF)
        btnSwitchBgv.isFocusable = false
        btnSwitchBgv.isFocusPainted = false
        btnSwitchBgv.font = Font("Segoe UI", Font.BOLD, 12)
        btnSwitchBgv.toolTipText = "Switch background video (Falls, Sand, SpaceMan, Trees)"
        btnSwitchBgv.addActionListener {
            val nextName = stageWindow.nextBgvVideo()
            btnSwitchBgv.text = "BGV: $nextName"
        }

        val btnKiosk = JButton("TV Kiosk")
        btnKiosk.background = Color(0x16, 0x1D, 0x2E)
        btnKiosk.foreground = Color(0xFF, 0xD7, 0x00)
        btnKiosk.isFocusable = false
        btnKiosk.isFocusPainted = false
        btnKiosk.toolTipText = "Launch Fullscreen Stage View on TV via Microsoft Edge / Chrome"
        btnKiosk.addActionListener {
            try {
                val url = server.serverUrl.replace("192.168.", "localhost").replace("127.0.0.1", "localhost") + "/stage.html"
                val msEdge = File("C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe")
                val chrome = File("C:/Program Files/Google/Chrome/Application/chrome.exe")
                when {
                    msEdge.exists() -> ProcessBuilder(msEdge.absolutePath, "--kiosk", url, "--edge-kiosk-type=fullscreen").start()
                    chrome.exists() -> ProcessBuilder(chrome.absolutePath, "--kiosk", url).start()
                    else -> Desktop.getDesktop().browse(java.net.URI(url))
                }
            } catch (e: Exception) {
                try {
                    Desktop.getDesktop().browse(java.net.URI("${server.serverUrl}/stage.html"))
                } catch (_: Exception) {}
            }
        }

        val isMicLive = midiPlayer.pitchScorer.micCapture.isActive
        btnMic.background = Color(0x16, 0x1D, 0x2E)
        btnMic.foreground = if (isMicLive) Color(0x00, 0xF5, 0xA0) else Color(0xCF, 0xD8, 0xDC)
        btnMic.isFocusable = false
        btnMic.font = Font("Segoe UI", Font.BOLD, 12)
        btnMic.toolTipText = "Toggle Live Microphone input & real-time pitch scoring (Right-click to select device)"

        btnMic.addActionListener {
            if (midiPlayer.pitchScorer.micCapture.isActive) {
                midiPlayer.pitchScorer.stop()
                btnMic.text = "Mic: OFF"
                btnMic.foreground = Color(0xCF, 0xD8, 0xDC)
                updateAndPersistStageSettings { it.copy(isMicEnabled = false) }
            } else {
                val ok = midiPlayer.pitchScorer.start()
                btnMic.text = if (ok) "Mic: LIVE" else "Mic: ERR"
                btnMic.foreground = if (ok) Color(0x00, 0xF5, 0xA0) else Color(0xE5, 0x39, 0x35)
                updateAndPersistStageSettings { it.copy(isMicEnabled = ok) }
            }
            updateStatusFooter()
        }

        btnMic.addMouseListener(object : MouseAdapter() {
            override fun mousePressed(e: MouseEvent) {
                if (e.isPopupTrigger || e.button == MouseEvent.BUTTON3) {
                    showMicDeviceMenu(e.component, e.x, e.y)
                }
            }
            override fun mouseReleased(e: MouseEvent) {
                if (e.isPopupTrigger || e.button == MouseEvent.BUTTON3) {
                    showMicDeviceMenu(e.component, e.x, e.y)
                }
            }
        })

        btnMelody.background = Color(0x16, 0x1D, 0x2E)
        btnMelody.foreground = Color(0x00, 0xF5, 0xA0)
        btnMelody.isFocusable = false
        btnMelody.font = Font("Segoe UI", Font.BOLD, 12)
        btnMelody.toolTipText = "Cycle Melody Guide Mode: OFF / SOFT / FULL / AUTO (M)"
        btnMelody.addActionListener {
            val nextMode = midiPlayer.cycleMelodyGuideMode()
            updateAndPersistStageSettings { it.copy(melodyGuideMode = nextMode) }
            btnMelody.text = "Guide: $nextMode"
            btnMelody.foreground = if (nextMode == "OFF") Color(0xFF, 0x98, 0x00) else Color(0x00, 0xF5, 0xA0)
        }

        btnCoinMode.background = Color(0x16, 0x1D, 0x2E)
        btnCoinMode.foreground = Color(0x00, 0xBF, 0xFF)
        btnCoinMode.isFocusable = false
        btnCoinMode.font = Font("Segoe UI", Font.BOLD, 12)
        btnCoinMode.toolTipText = "Toggle Commercial Coin / Freeplay mode"
        btnCoinMode.addActionListener {
            val newMode = !midiPlayer.playbackState.value.isCoinMode
            midiPlayer.setCoinMode(newMode)
            updateAndPersistStageSettings { it.copy(isCoinMode = newMode) }
            btnCoinMode.text = if (newMode) "Mode: COIN" else "Freeplay"
            btnCoinMode.foreground = if (newMode) Color(0xFF, 0xD7, 0x00) else Color(0x00, 0xBF, 0xFF)
        }

        btnAddCoin.background = Color(0x16, 0x1D, 0x2E)
        btnAddCoin.foreground = Color(0xFF, 0xD7, 0x00)
        btnAddCoin.isFocusable = false
        btnAddCoin.font = Font("Segoe UI", Font.BOLD, 12)
        btnAddCoin.toolTipText = "Insert 1 Arcade Coin Credit (Shortcut key: C)"
        btnAddCoin.addActionListener {
            midiPlayer.insertCoin(1)
        }

        bottomBar.add(btnSoundFont)
        bottomBar.add(btnMic)
        bottomBar.add(btnMelody)
        bottomBar.add(btnCoinMode)
        bottomBar.add(btnAddCoin)
        bottomBar.add(btnStageView)

        val assetBar = JPanel(GridLayout(1, 4, 8, 0))
        assetBar.isOpaque = false
        assetBar.add(btnOpenFolder)
        assetBar.add(btnOpenBosSing)
        assetBar.add(btnSwitchBgv)
        assetBar.add(btnRefresh)

        val southStack = JPanel(BorderLayout(0, 6))
        southStack.isOpaque = false

        statusFooter.font = Font("Segoe UI", Font.PLAIN, 12)
        statusFooter.foreground = Color(0x8F, 0x9C, 0xAE)
        statusFooter.border = EmptyBorder(4, 4, 0, 4)

        updateStatusFooter()

        southStack.add(assetBar, BorderLayout.NORTH)
        southStack.add(bottomBar, BorderLayout.CENTER)
        southStack.add(statusFooter, BorderLayout.SOUTH)

        rootPanel.add(headerPanel, BorderLayout.NORTH)
        rootPanel.add(centerSplit, BorderLayout.CENTER)
        rootPanel.add(southStack, BorderLayout.SOUTH)

        tabbedPane.background = Color(0x08, 0x0B, 0x12)
        tabbedPane.foreground = Color(0xE8, 0xED, 0xF5)
        tabbedPane.font = Font("Segoe UI", Font.BOLD, 12)
        tabbedPane.isFocusable = false
        tabbedPane.addTab("HOST CONSOLE", rootPanel)
        tabbedPane.addTab("SETTINGS", createSettingsTabContainer())
        contentPane.add(tabbedPane, BorderLayout.CENTER)

        // Event listeners
        searchField.document.addDocumentListener(object : javax.swing.event.DocumentListener {
            override fun insertUpdate(e: javax.swing.event.DocumentEvent?) { performSearch(searchField.text) }
            override fun removeUpdate(e: javax.swing.event.DocumentEvent?) { performSearch(searchField.text) }
            override fun changedUpdate(e: javax.swing.event.DocumentEvent?) { performSearch(searchField.text) }
        })

        songList.addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                if (e.clickCount == 2) {
                    val index = songList.selectedIndex
                    if (index in searchResults.indices) {
                        playOrReserveSongFromList(searchResults[index])
                    }
                }
            }
        })

        // Auto-populate song search list on startup
        performSearch("")
    }

    private fun createSettingsTabContainer(): JComponent {
        val wrapper = JPanel(BorderLayout())
        wrapper.background = Color(0x08, 0x0B, 0x12)

        return try {
            val jfxSettingsPanel = JFXPanel()
            wrapper.add(jfxSettingsPanel, BorderLayout.CENTER)
            Platform.runLater {
                buildJavaFxSettingsScene(jfxSettingsPanel)
            }
            wrapper
        } catch (_: Throwable) {
            val fallback = JLabel("Settings UI requires JavaFX graphics environment", SwingConstants.CENTER)
            fallback.foreground = Color(0x8F, 0x9C, 0xAE)
            wrapper.add(fallback, BorderLayout.CENTER)
            wrapper
        }
    }

    private fun updateAndPersistStageSettings(transform: (DesktopStageSettings) -> DesktopStageSettings) {
        val updated = transform(stageWindow.stageSettings)
        stageWindow.stageSettings = updated
        DesktopStageSettingsManager.saveSettings(updated)
        refreshJavaFxSettingsUi?.invoke(updated)
        SwingUtilities.invokeLater { stageWindow.renderStageFrame() }
    }

    private fun styleSyncToggle(
        toggle: ToggleButton,
        selected: Boolean,
        onLabel: String = "ON",
        offLabel: String = "OFF",
        activeBgHex: String = "#1B5E20",
        activeFgHex: String = "#00F5A0"
    ) {
        toggle.isSelected = selected
        toggle.text = if (selected) onLabel else offLabel
        toggle.style = if (selected) {
            "-fx-background-color: $activeBgHex; -fx-text-fill: $activeFgHex; -fx-font-weight: bold; -fx-border-color: $activeFgHex; -fx-border-radius: 6; -fx-background-radius: 6;"
        } else {
            "-fx-background-color: #182234; -fx-text-fill: #8F9CAE; -fx-font-weight: bold; -fx-border-color: #35486A; -fx-border-radius: 6; -fx-background-radius: 6;"
        }
    }

    private fun buildJavaFxSettingsScene(jfxPanel: JFXPanel) {
        val currentSettings = stageWindow.stageSettings

        val rootContainer = VBox(16.0).apply {
            padding = Insets(18.0, 22.0, 24.0, 22.0)
            style = "-fx-background-color: #080B12;"
        }

        // Top Page Header
        val titleRow = HBox(10.0).apply {
            alignment = Pos.CENTER_LEFT
            children.addAll(
                DesktopIcons.createSvgIcon(DesktopIcons.PATH_SETTINGS, 18.0, FxColor.web("#00F5FF")),
                FxLabel("STUDIO AUDIO & SYSTEM SETTINGS").apply {
                    style = "-fx-text-fill: #00F5FF; -fx-font-size: 16px; -fx-font-weight: bold;"
                }
            )
        }
        rootContainer.children.add(titleRow)

        // Section Card 0: WIRELESS QR WEB REMOTE (Mirrored from :app KaraokeQrRemoteDialog & Settings)
        val qrRemoteCard = createSettingsSectionCard(
            title = "WIRELESS QR WEB REMOTE",
            accentHex = "#00F5FF",
            icon = DesktopIcons.createQrIcon(16.0, FxColor.web("#00F5FF"))
        )

        val qrImageView = ImageView().apply {
            fitWidth = 156.0
            fitHeight = 156.0
            isPreserveRatio = true
            isSmooth = false
        }
        val qrFrame = StackPane(qrImageView).apply {
            padding = Insets(8.0)
            style = "-fx-background-color: #FFFFFF; -fx-background-radius: 10; -fx-border-color: #00F5FF; -fx-border-radius: 10; -fx-border-width: 1.5;"
            minWidth = 174.0
            minHeight = 174.0
            maxWidth = 174.0
            maxHeight = 174.0
        }

        val remoteStatusPill = FxLabel("").apply {
            padding = Insets(3.0, 10.0, 3.0, 10.0)
        }
        val remoteUrlField = FxTextField(server.serverUrl).apply {
            isEditable = false
            style = "-fx-background-color: #080B12; -fx-text-fill: #00F5A0; -fx-font-family: Consolas; -fx-font-size: 13px; -fx-font-weight: bold; -fx-border-color: #00F5A0; -fx-border-radius: 6; -fx-background-radius: 6;"
        }
        val remoteTelemetryLabel = FxLabel("").apply {
            style = "-fx-text-fill: #8F9CAE; -fx-font-size: 11px;"
        }
        val remoteFeedbackLabel = FxLabel("").apply {
            style = "-fx-text-fill: #00F5FF; -fx-font-size: 11px; -fx-font-weight: bold;"
        }

        val btnServerToggle = FxButton("").apply {
            graphic = DesktopIcons.createPowerIcon(12.0, FxColor.WHITE)
        }
        val refreshQrRemoteCard: (Boolean) -> Unit = { refreshIp ->
            if (refreshIp) {
                server.refreshNetworkIp()
            }
            val running = server.isRunning.get()
            val url = server.serverUrl
            remoteUrlField.text = url
            qrImageView.image = generateQrFxImage(if (url.contains("?")) "$url&qr=1" else "$url/?qr=1", 156)

            remoteStatusPill.text = if (running) "SERVER LIVE" else "SERVER STOPPED"
            remoteStatusPill.style = if (running) {
                "-fx-background-color: #143D29; -fx-text-fill: #00F5A0; -fx-font-size: 11px; -fx-font-weight: bold; -fx-background-radius: 10; -fx-border-color: #00F5A0; -fx-border-radius: 10;"
            } else {
                "-fx-background-color: #3D1919; -fx-text-fill: #FF8A80; -fx-font-size: 11px; -fx-font-weight: bold; -fx-background-radius: 10; -fx-border-color: #FF5252; -fx-border-radius: 10;"
            }

            btnServerToggle.text = if (running) "Stop Server" else "Start Server"
            btnServerToggle.style = if (running) {
                "-fx-background-color: #3A151B; -fx-text-fill: #FF8A80; -fx-font-weight: bold; -fx-border-color: #FF5252; -fx-border-radius: 6; -fx-background-radius: 6;"
            } else {
                "-fx-background-color: #143D29; -fx-text-fill: #00F5A0; -fx-font-weight: bold; -fx-border-color: #00F5A0; -fx-border-radius: 6; -fx-background-radius: 6;"
            }

            val guests = server.getConnectedGuestCount()
            val queued = synchronized(server.reservationQueue) { server.reservationQueue.size }
            remoteTelemetryLabel.text = "LAN IP: ${server.localIpAddress}  |  Port: ${server.activePort}  |  Guests: $guests  |  Queued: $queued"
            SwingUtilities.invokeLater {
                serverUrlLabel.text = if (running) "Web Remote: $url (Guests: $guests)" else "Web Remote: STOPPED"
            }
        }

        btnServerToggle.setOnAction {
            if (server.isRunning.get()) {
                server.stop()
                updateAndPersistStageSettings { it.copy(isRemoteServerEnabled = false) }
                remoteFeedbackLabel.text = "Web Remote stopped"
            } else {
                val res = server.start()
                if (res.isSuccess) {
                    updateAndPersistStageSettings { it.copy(isRemoteServerEnabled = true) }
                    remoteFeedbackLabel.text = "Web Remote started at ${server.serverUrl}"
                } else {
                    remoteFeedbackLabel.text = "Failed to start server: ${res.exceptionOrNull()?.message ?: "port busy"}"
                }
            }
            refreshQrRemoteCard(false)
        }

        val btnRefreshQr = FxButton("Refresh Network & QR").apply {
            graphic = DesktopIcons.createRefreshIcon(12.0, FxColor.web("#00F5FF"))
            style = "-fx-background-color: #12263A; -fx-text-fill: #00F5FF; -fx-font-weight: bold; -fx-border-color: #00BFFF; -fx-border-radius: 6; -fx-background-radius: 6;"
            setOnAction {
                refreshQrRemoteCard(true)
                remoteFeedbackLabel.text = "Network IP & QR refreshed: ${server.serverUrl}"
            }
        }

        val btnCopyRemoteUrl = FxButton("Copy URL").apply {
            graphic = DesktopIcons.createCopyIcon(12.0, FxColor.web("#FFD700"))
            style = "-fx-background-color: #2A2012; -fx-text-fill: #FFD700; -fx-font-weight: bold; -fx-border-color: #FFD700; -fx-border-radius: 6; -fx-background-radius: 6;"
            setOnAction {
                val clip = Clipboard.getSystemClipboard()
                val content = ClipboardContent().apply { putString(server.serverUrl) }
                clip.setContent(content)
                remoteFeedbackLabel.text = "Copied ${server.serverUrl}"
            }
        }

        val adminPassField = FxPasswordField().apply {
            text = currentSettings.remoteAdminPassword
            promptText = "Host Admin Password (BosSingAdmin)"
            prefWidth = 190.0
            style = "-fx-background-color: #080B12; -fx-text-fill: #FFD700; -fx-font-weight: bold; -fx-border-color: #FFD700; -fx-border-radius: 6; -fx-background-radius: 6;"
        }
        val applyAdminPassword: () -> Unit = {
            if (!isSyncingSettingsUi) {
                val cleanPass = adminPassField.text.trim().ifBlank { "BosSingAdmin" }
                adminPassField.text = cleanPass
                updateAndPersistStageSettings { it.copy(remoteAdminPassword = cleanPass) }
                remoteFeedbackLabel.text = "Host Admin password saved"
            }
        }
        adminPassField.setOnAction { applyAdminPassword() }
        val btnSaveAdminPass = FxButton("Save Password").apply {
            graphic = DesktopIcons.createCheckIcon(12.0, FxColor.web("#FFD700"))
            style = "-fx-background-color: #2A2012; -fx-text-fill: #FFD700; -fx-font-weight: bold; -fx-border-color: #FFD700; -fx-border-radius: 6; -fx-background-radius: 6;"
            setOnAction { applyAdminPassword() }
        }
        val adminPassRow = HBox(8.0).apply {
            alignment = Pos.CENTER_LEFT
            children.addAll(
                FxLabel("Host Admin Password:").apply { style = "-fx-text-fill: #FFD700; -fx-font-size: 12px; -fx-font-weight: bold;" },
                adminPassField,
                btnSaveAdminPass
            )
        }

        val qrRightCol = VBox(8.0).apply {
            HBox.setHgrow(this, Priority.ALWAYS)
            val topHeaderRow = HBox(10.0).apply {
                alignment = Pos.CENTER_LEFT
                val title = FxLabel("Scan with Phone Camera on Same Wi-Fi / LAN").apply {
                    style = "-fx-text-fill: #E8EDF5; -fx-font-size: 13px; -fx-font-weight: bold;"
                }
                val spacer = Region().apply { HBox.setHgrow(this, Priority.ALWAYS) }
                children.addAll(title, spacer, remoteStatusPill)
            }
            val hintLbl = FxLabel("Guests can search songs, priority reserve, adjust key/tempo/volume, and trigger DJ FX.").apply {
                isWrapText = true
                style = "-fx-text-fill: #8F9CAE; -fx-font-size: 11px;"
            }
            val urlRow = HBox(8.0).apply {
                alignment = Pos.CENTER_LEFT
                HBox.setHgrow(remoteUrlField, Priority.ALWAYS)
                children.addAll(remoteUrlField, btnCopyRemoteUrl)
            }
            val actionsRow = HBox(8.0).apply {
                alignment = Pos.CENTER_LEFT
                children.addAll(btnServerToggle, btnRefreshQr, remoteFeedbackLabel)
            }
            children.addAll(topHeaderRow, hintLbl, urlRow, adminPassRow, remoteTelemetryLabel, actionsRow)
        }

        val qrLayoutRow = HBox(16.0).apply {
            alignment = Pos.CENTER_LEFT
            padding = Insets(10.0, 12.0, 10.0, 12.0)
            style = "-fx-background-color: #121A2B; -fx-background-radius: 8; -fx-border-color: #25344E; -fx-border-radius: 8;"
            children.addAll(qrFrame, qrRightCol)
        }
        qrRemoteCard.children.add(qrLayoutRow)
        refreshQrRemoteCard(true)

        // Section Card 1: DISPLAY & VIDEO BACKGROUND (BGV) (Mirrored from :app DisplayAndVideoBackgroundCard)
        val displayBgvCard = createSettingsSectionCard(
            title = "DISPLAY & VIDEO BACKGROUND (BGV)",
            accentHex = "#00BFFF",
            icon = DesktopIcons.createFilmIcon(16.0, FxColor.web("#00BFFF"))
        )

        val bgvActiveNameLabel = FxLabel("Active Video: ${stageWindow.currentBgvName}").apply {
            style = "-fx-text-fill: #00F5FF; -fx-font-size: 12px; -fx-font-weight: bold;"
        }

        val bgvToggle = ToggleButton(if (currentSettings.isBgvEnabled) "ON" else "OFF").apply {
            isSelected = currentSettings.isBgvEnabled
            prefWidth = 96.0
            style = if (isSelected) {
                "-fx-background-color: #1B5E20; -fx-text-fill: #00F5A0; -fx-font-weight: bold; -fx-border-color: #00F5A0; -fx-border-radius: 6; -fx-background-radius: 6;"
            } else {
                "-fx-background-color: #182234; -fx-text-fill: #8F9CAE; -fx-font-weight: bold; -fx-border-color: #35486A; -fx-border-radius: 6; -fx-background-radius: 6;"
            }
            setOnAction {
                if (isSyncingSettingsUi) return@setOnAction
                val enabled = isSelected
                styleSyncToggle(this, enabled)
                updateAndPersistStageSettings { it.copy(isBgvEnabled = enabled) }
                SwingUtilities.invokeLater { stageWindow.renderStageFrame() }
            }
        }

        val btnCycleBgvFx = FxButton("Cycle BGV").apply {
            graphic = DesktopIcons.createRefreshIcon(12.0, FxColor.web("#00BFFF"))
            style = "-fx-background-color: #12263A; -fx-text-fill: #00F5FF; -fx-font-weight: bold; -fx-border-color: #00BFFF; -fx-border-radius: 6; -fx-background-radius: 6;"
            setOnAction {
                val next = stageWindow.nextBgvVideo()
                bgvActiveNameLabel.text = "Active Video: $next"
                SwingUtilities.invokeLater { stageWindow.renderStageFrame() }
            }
        }

        val bgvToggleRow = HBox(10.0).apply {
            alignment = Pos.CENTER_LEFT
            padding = Insets(8.0, 12.0, 8.0, 12.0)
            style = "-fx-background-color: #121A2B; -fx-background-radius: 8; -fx-border-color: #25344E; -fx-border-radius: 8;"
            val labelCol = VBox(2.0).apply {
                children.addAll(
                    FxLabel("Background Video (BGV)").apply {
                        style = "-fx-text-fill: #E8EDF5; -fx-font-size: 13px; -fx-font-weight: bold;"
                    },
                    bgvActiveNameLabel
                )
            }
            val spacer = Region().apply { HBox.setHgrow(this, Priority.ALWAYS) }
            children.addAll(labelCol, spacer, btnCycleBgvFx, bgvToggle)
        }

        val (bgvDimmerSliderRow, bgvDimmerSlider) = createSliderSettingRowWithControl(
            label = "BGV Dimmer Overlay",
            min = 0.0,
            max = 80.0,
            initialValue = (currentSettings.bgvDimmerLevel.coerceIn(0f, 0.80f) * 100.0),
            valueFormatter = { v -> "${v.toInt()}%" },
            accentHex = "#00BFFF"
        ) { pct ->
            if (isSyncingSettingsUi) return@createSliderSettingRowWithControl
            val dim = (pct / 100.0).toFloat().coerceIn(0f, 0.80f)
            updateAndPersistStageSettings { it.copy(bgvDimmerLevel = dim) }
            SwingUtilities.invokeLater { stageWindow.renderStageFrame() }
        }

        val stage10FtToggle = ToggleButton(if (currentSettings.is10FootStageModeEnabled) "ON" else "OFF").apply {
            isSelected = currentSettings.is10FootStageModeEnabled
            prefWidth = 96.0
            styleSyncToggle(this, isSelected)
            setOnAction {
                if (isSyncingSettingsUi) return@setOnAction
                val enabled = isSelected
                styleSyncToggle(this, enabled)
                updateAndPersistStageSettings { it.copy(is10FootStageModeEnabled = enabled) }
                SwingUtilities.invokeLater { stageWindow.renderStageFrame() }
            }
        }
        val stage10FtRow = HBox(12.0).apply {
            alignment = Pos.CENTER_LEFT
            padding = Insets(8.0, 12.0, 8.0, 12.0)
            style = "-fx-background-color: #121A2B; -fx-background-radius: 8; -fx-border-color: #25344E; -fx-border-radius: 8;"
            val labelCol = VBox(2.0).apply {
                children.addAll(
                    FxLabel("10-Foot Concert Stage Mode").apply {
                        style = "-fx-text-fill: #E8EDF5; -fx-font-size: 13px; -fx-font-weight: bold;"
                    },
                    FxLabel("Auto-fades top HUD chrome after 4s of inactivity for clean TV/projector viewing").apply {
                        style = "-fx-text-fill: #8F9CAE; -fx-font-size: 11px;"
                    }
                )
            }
            val spacer = Region().apply { HBox.setHgrow(this, Priority.ALWAYS) }
            children.addAll(labelCol, spacer, stage10FtToggle)
        }

        val scrimToggle = ToggleButton(if (currentSettings.isLyricScrimEnabled) "ON" else "OFF").apply {
            isSelected = currentSettings.isLyricScrimEnabled
            prefWidth = 96.0
            styleSyncToggle(this, isSelected)
            setOnAction {
                if (isSyncingSettingsUi) return@setOnAction
                val enabled = isSelected
                styleSyncToggle(this, enabled)
                updateAndPersistStageSettings { it.copy(isLyricScrimEnabled = enabled) }
                SwingUtilities.invokeLater { stageWindow.renderStageFrame() }
            }
        }
        val scrimRow = HBox(12.0).apply {
            alignment = Pos.CENTER_LEFT
            padding = Insets(8.0, 12.0, 8.0, 12.0)
            style = "-fx-background-color: #121A2B; -fx-background-radius: 8; -fx-border-color: #25344E; -fx-border-radius: 8;"
            val labelCol = VBox(2.0).apply {
                children.addAll(
                    FxLabel("Lyric Contrast Scrim Band").apply {
                        style = "-fx-text-fill: #E8EDF5; -fx-font-size: 13px; -fx-font-weight: bold;"
                    },
                    FxLabel("Adds a translucent dark band behind rolling lyrics for bright BGV videos").apply {
                        style = "-fx-text-fill: #8F9CAE; -fx-font-size: 11px;"
                    }
                )
            }
            val spacer = Region().apply { HBox.setHgrow(this, Priority.ALWAYS) }
            children.addAll(labelCol, spacer, scrimToggle)
        }

        displayBgvCard.children.addAll(bgvToggleRow, bgvDimmerSliderRow, stage10FtRow, scrimRow)

        // Section Card 2: AUDIO MIXER & DSP
        val mixerCard = createSettingsSectionCard(
            title = "AUDIO MIXER & DSP",
            accentHex = "#00F5A0",
            icon = DesktopIcons.createMusicNoteIcon(16.0, FxColor.web("#00F5A0"))
        )

        val (masterSliderRow, masterSlider) = createSliderSettingRowWithControl(
            label = "Master Music Track",
            min = 0.0,
            max = 150.0,
            initialValue = (currentSettings.masterVolume.coerceIn(0f, 1.5f) * 100.0),
            valueFormatter = { v -> "${v.toInt()}%" },
            accentHex = "#00F5A0"
        ) { pct ->
            if (isSyncingSettingsUi) return@createSliderSettingRowWithControl
            val gain = (pct / 100.0).toFloat().coerceIn(0f, 1.5f)
            midiPlayer.setMasterMusicVolume(gain)
            updateAndPersistStageSettings { it.copy(masterVolume = gain) }
        }

        val (guideSliderRow, guideSlider) = createSliderSettingRowWithControl(
            label = "Guide Melody Voice",
            min = 0.0,
            max = 100.0,
            initialValue = (currentSettings.guideMelodyVolume.coerceIn(0f, 1.0f) * 100.0),
            valueFormatter = { v -> "${v.toInt()}%" },
            accentHex = "#00BFFF"
        ) { pct ->
            if (isSyncingSettingsUi) return@createSliderSettingRowWithControl
            val gain = (pct / 100.0).toFloat().coerceIn(0f, 1.0f)
            midiPlayer.setGuideMelodyVolume(gain)
            updateAndPersistStageSettings { it.copy(guideMelodyVolume = gain) }
        }

        val (reverbSliderRow, reverbSlider) = createSliderSettingRowWithControl(
            label = "MIDI Music Reverb",
            min = 0.0,
            max = 100.0,
            initialValue = (currentSettings.midiReverbLevel.coerceIn(0f, 1.0f) * 100.0),
            valueFormatter = { v -> "${v.toInt()}%" },
            accentHex = "#00F5FF"
        ) { pct ->
            if (isSyncingSettingsUi) return@createSliderSettingRowWithControl
            val amount = (pct / 100.0).toFloat().coerceIn(0f, 1.0f)
            midiPlayer.setReverbLevel(amount)
            updateAndPersistStageSettings { it.copy(midiReverbLevel = amount) }
        }

        val (bassSliderRow, bassSlider) = createSliderSettingRowWithControl(
            label = "Bass Output Boost",
            min = 0.0,
            max = 12.0,
            initialValue = currentSettings.bassBoostDb.coerceIn(0f, 12f).toDouble(),
            valueFormatter = { v -> "+${String.format(Locale.US, "%.1f", v)} dB" },
            accentHex = "#FFD700"
        ) { dbVal ->
            if (isSyncingSettingsUi) return@createSliderSettingRowWithControl
            val db = dbVal.toFloat().coerceIn(0f, 12f)
            midiPlayer.setBassBoostDb(db)
            updateAndPersistStageSettings { it.copy(bassBoostDb = db) }
        }

        // Vocal Auto-Ducking Toggle Row
        val duckingToggle = ToggleButton(if (currentSettings.isVocalDuckingEnabled) "ON" else "OFF").apply {
            isSelected = currentSettings.isVocalDuckingEnabled
            prefWidth = 96.0
            styleSyncToggle(this, isSelected)
            setOnAction {
                if (isSyncingSettingsUi) return@setOnAction
                val enabled = isSelected
                styleSyncToggle(this, enabled)
                midiPlayer.setVocalDuckingEnabled(enabled)
                updateAndPersistStageSettings { it.copy(isVocalDuckingEnabled = enabled) }
            }
        }

        val duckingRow = HBox(12.0).apply {
            alignment = Pos.CENTER_LEFT
            padding = Insets(8.0, 12.0, 8.0, 12.0)
            style = "-fx-background-color: #121A2B; -fx-background-radius: 8; -fx-border-color: #25344E; -fx-border-radius: 8;"
            val labelCol = VBox(2.0).apply {
                children.addAll(
                    FxLabel("Vocal Auto-Ducking").apply {
                        style = "-fx-text-fill: #E8EDF5; -fx-font-size: 13px; -fx-font-weight: bold;"
                    },
                    FxLabel("Smoothly lowers music and melody guide when singing into microphone").apply {
                        style = "-fx-text-fill: #8F9CAE; -fx-font-size: 11px;"
                    }
                )
            }
            val spacer = Region().apply { HBox.setHgrow(this, Priority.ALWAYS) }
            children.addAll(labelCol, spacer, duckingToggle)
        }

        mixerCard.children.addAll(
            masterSliderRow,
            guideSliderRow,
            reverbSliderRow,
            bassSliderRow,
            duckingRow
        )

        // Section Card 2B: VOCAL FX & MIC STUDIO (Parity Phase 5)
        val vocalFxCard = createSettingsSectionCard(
            title = "VOCAL FX & MIC STUDIO",
            accentHex = "#00F5FF",
            icon = DesktopIcons.createMicIcon(15.0, FxColor.web("#00F5FF"))
        )

        val micMonitorPlaybackToggle = ToggleButton(if (currentSettings.isMicMonitorEnabled) "ON" else "OFF").apply {
            isSelected = currentSettings.isMicMonitorEnabled
            prefWidth = 96.0
            styleSyncToggle(this, isSelected, activeBgHex = "#12263A", activeFgHex = "#00F5FF")
            setOnAction {
                if (isSyncingSettingsUi) return@setOnAction
                val enabled = isSelected
                midiPlayer.setMicMonitorEnabled(enabled)
                styleSyncToggle(this, enabled, activeBgHex = "#12263A", activeFgHex = "#00F5FF")
                updateAndPersistStageSettings { it.copy(isMicMonitorEnabled = enabled) }
                SwingUtilities.invokeLater {
                    if (midiPlayer.pitchScorer.micCapture.isActive) {
                        btnMic.text = "Mic: LIVE"
                        btnMic.foreground = Color(0x00, 0xF5, 0xA0)
                    }
                    updateStatusFooter()
                }
            }
        }
        val micMonitorPlaybackRow = HBox(12.0).apply {
            alignment = Pos.CENTER_LEFT
            padding = Insets(8.0, 12.0, 8.0, 12.0)
            style = "-fx-background-color: #121A2B; -fx-background-radius: 8; -fx-border-color: #25344E; -fx-border-radius: 8;"
            val labelCol = VBox(2.0).apply {
                children.addAll(
                    FxLabel("Live Mic Monitor Playback").apply {
                        style = "-fx-text-fill: #E8EDF5; -fx-font-size: 13px; -fx-font-weight: bold;"
                    },
                    FxLabel("Routes mic vocal FX chain to speakers via low-latency SourceDataLine").apply {
                        style = "-fx-text-fill: #8F9CAE; -fx-font-size: 11px;"
                    }
                )
            }
            val spacer = Region().apply { HBox.setHgrow(this, Priority.ALWAYS) }
            children.addAll(labelCol, spacer, micMonitorPlaybackToggle)
        }

        val (micVolSliderRow, micVolSlider) = createSliderSettingRowWithControl(
            label = "Mic Volume Gain",
            min = 0.0,
            max = 150.0,
            initialValue = (currentSettings.micVolume.coerceIn(0f, 1.5f) * 100.0),
            valueFormatter = { v -> "${v.toInt()}%" },
            accentHex = "#00F5A0"
        ) { pct ->
            if (isSyncingSettingsUi) return@createSliderSettingRowWithControl
            val gain = (pct / 100.0).toFloat().coerceIn(0f, 1.5f)
            midiPlayer.setMicVolume(gain)
            updateAndPersistStageSettings { it.copy(micVolume = gain) }
        }

        val (echoSliderRow, echoSlider) = createSliderSettingRowWithControl(
            label = "Vocal Echo Level",
            min = 0.0,
            max = 100.0,
            initialValue = (currentSettings.echoLevel.coerceIn(0f, 1.0f) * 100.0),
            valueFormatter = { v -> "${v.toInt()}%" },
            accentHex = "#00F5FF"
        ) { pct ->
            if (isSyncingSettingsUi) return@createSliderSettingRowWithControl
            val level = (pct / 100.0).toFloat().coerceIn(0f, 1.0f)
            midiPlayer.setEchoLevel(level)
            updateAndPersistStageSettings { it.copy(echoLevel = level) }
        }

        val vocalPresetButtons = mutableMapOf<DesktopVocalPreset, FxButton>()
        val updateVocalPresetButtons: (DesktopVocalPreset) -> Unit = { selectedPreset ->
            for ((preset, btn) in vocalPresetButtons) {
                val active = (preset == selectedPreset)
                btn.style = if (active) {
                    "-fx-background-color: #12263A; -fx-text-fill: #00F5FF; -fx-font-size: 11px; -fx-font-weight: bold; -fx-border-color: #00F5FF; -fx-border-radius: 6; -fx-background-radius: 6;"
                } else {
                    "-fx-background-color: #182234; -fx-text-fill: #E8EDF5; -fx-font-size: 11px; -fx-font-weight: bold; -fx-border-color: #35486A; -fx-border-radius: 6; -fx-background-radius: 6;"
                }
            }
        }
        val vocalPresetBar = HBox(8.0).apply {
            alignment = Pos.CENTER_RIGHT
            for (preset in DesktopVocalPreset.entries) {
                val btn = FxButton(preset.displayName).apply {
                    setOnAction {
                        midiPlayer.setVocalPreset(preset, applyDefaultEcho = true)
                        isSyncingSettingsUi = true
                        echoSlider.value = (preset.defaultEchoLevel.coerceIn(0f, 1.0f) * 100.0)
                        isSyncingSettingsUi = false
                        updateVocalPresetButtons(preset)
                        updateAndPersistStageSettings {
                            it.copy(
                                vocalPreset = preset.name,
                                echoLevel = preset.defaultEchoLevel
                            )
                        }
                    }
                }
                vocalPresetButtons[preset] = btn
                children.add(btn)
            }
        }
        updateVocalPresetButtons(currentSettings.resolvedVocalPreset)

        val vocalPresetRow = HBox(12.0).apply {
            alignment = Pos.CENTER_LEFT
            padding = Insets(8.0, 12.0, 8.0, 12.0)
            style = "-fx-background-color: #121A2B; -fx-background-radius: 8; -fx-border-color: #25344E; -fx-border-radius: 8;"
            val labelCol = VBox(2.0).apply {
                children.addAll(
                    FxLabel("Vocal DSP Preset").apply {
                        style = "-fx-text-fill: #E8EDF5; -fx-font-size: 13px; -fx-font-weight: bold;"
                    },
                    FxLabel("Echo delay & vocal presence profile (Dry, Karaoke, Concert, Studio Pro)").apply {
                        style = "-fx-text-fill: #8F9CAE; -fx-font-size: 11px;"
                    }
                )
            }
            val spacer = Region().apply { HBox.setHgrow(this, Priority.ALWAYS) }
            children.addAll(labelCol, spacer, vocalPresetBar)
        }

        val noiseGateToggle = ToggleButton(if (currentSettings.isNoiseGateEnabled) "ON" else "OFF").apply {
            isSelected = currentSettings.isNoiseGateEnabled
            prefWidth = 96.0
            styleSyncToggle(this, isSelected)
            setOnAction {
                if (isSyncingSettingsUi) return@setOnAction
                val enabled = isSelected
                styleSyncToggle(this, enabled)
                midiPlayer.setNoiseGateEnabled(enabled)
                updateAndPersistStageSettings { it.copy(isNoiseGateEnabled = enabled) }
            }
        }
        val noiseGateRow = HBox(12.0).apply {
            alignment = Pos.CENTER_LEFT
            padding = Insets(8.0, 12.0, 8.0, 12.0)
            style = "-fx-background-color: #121A2B; -fx-background-radius: 8; -fx-border-color: #25344E; -fx-border-radius: 8;"
            val labelCol = VBox(2.0).apply {
                children.addAll(
                    FxLabel("Mic Noise Gate").apply {
                        style = "-fx-text-fill: #E8EDF5; -fx-font-size: 13px; -fx-font-weight: bold;"
                    },
                    FxLabel("Suppresses room hum & hiss below threshold when not singing").apply {
                        style = "-fx-text-fill: #8F9CAE; -fx-font-size: 11px;"
                    }
                )
            }
            val spacer = Region().apply { HBox.setHgrow(this, Priority.ALWAYS) }
            children.addAll(labelCol, spacer, noiseGateToggle)
        }

        val keypadVoiceToggle = ToggleButton(if (currentSettings.isKeypadVoiceEnabled) "ON" else "OFF").apply {
            isSelected = currentSettings.isKeypadVoiceEnabled
            prefWidth = 96.0
            styleSyncToggle(this, isSelected, activeBgHex = "#2A2012", activeFgHex = "#FFD700")
            setOnAction {
                if (isSyncingSettingsUi) return@setOnAction
                val enabled = isSelected
                styleSyncToggle(this, enabled, activeBgHex = "#2A2012", activeFgHex = "#FFD700")
                midiPlayer.setKeypadVoiceEnabled(enabled)
                updateAndPersistStageSettings { it.copy(isKeypadVoiceEnabled = enabled) }
            }
        }
        val keypadVoiceRow = HBox(12.0).apply {
            alignment = Pos.CENTER_LEFT
            padding = Insets(8.0, 12.0, 8.0, 12.0)
            style = "-fx-background-color: #121A2B; -fx-background-radius: 8; -fx-border-color: #25344E; -fx-border-radius: 8;"
            val labelCol = VBox(2.0).apply {
                children.addAll(
                    FxLabel("Keypad Voice SFX (0-9)").apply {
                        style = "-fx-text-fill: #E8EDF5; -fx-font-size: 13px; -fx-font-weight: bold;"
                    },
                    FxLabel("Speaks dialed digits aloud on background thread without stalling playback").apply {
                        style = "-fx-text-fill: #8F9CAE; -fx-font-size: 11px;"
                    }
                )
            }
            val spacer = Region().apply { HBox.setHgrow(this, Priority.ALWAYS) }
            children.addAll(labelCol, spacer, keypadVoiceToggle)
        }

        vocalFxCard.children.addAll(
            micMonitorPlaybackRow,
            micVolSliderRow,
            echoSliderRow,
            vocalPresetRow,
            noiseGateRow,
            keypadVoiceRow
        )

        // Section Card 2C: PERFORMANCE RECORDER (Parity Phase 5)
        val recorderCard = createSettingsSectionCard(
            title = "PERFORMANCE RECORDER",
            accentHex = "#FF5252",
            icon = DesktopIcons.createRecordIcon(15.0, FxColor.web("#FF5252"))
        )

        val recStatusLabel = FxLabel("Standby — Saves 44.1 kHz WAV to Recordings/").apply {
            style = "-fx-text-fill: #8F9CAE; -fx-font-size: 11px;"
        }
        val btnRecToggle = FxButton("Start Recording").apply {
            graphic = DesktopIcons.createRecordIcon(12.0, FxColor.web("#FF5252"))
        }
        val btnOpenRecFolder = FxButton("Open Folder").apply {
            graphic = DesktopIcons.createFolderIcon(12.0, FxColor.web("#FFD700"))
            style = "-fx-background-color: #2A2012; -fx-text-fill: #FFD700; -fx-font-weight: bold; -fx-border-color: #FFD700; -fx-border-radius: 6; -fx-background-radius: 6;"
            setOnAction {
                midiPlayer.performanceRecorder.openRecordingsFolder()
            }
        }
        val recControlBar = HBox(10.0).apply {
            alignment = Pos.CENTER_LEFT
            padding = Insets(8.0, 12.0, 8.0, 12.0)
            style = "-fx-background-color: #121A2B; -fx-background-radius: 8; -fx-border-color: #25344E; -fx-border-radius: 8;"
            val labelCol = VBox(2.0).apply {
                children.addAll(
                    FxLabel("Vocal Performance Capture (.WAV)").apply {
                        style = "-fx-text-fill: #E8EDF5; -fx-font-size: 13px; -fx-font-weight: bold;"
                    },
                    recStatusLabel
                )
            }
            val spacer = Region().apply { HBox.setHgrow(this, Priority.ALWAYS) }
            children.addAll(labelCol, spacer, btnRecToggle, btnOpenRecFolder)
        }

        val recordingsListBox = VBox(6.0)
        var refreshRecorderSection: () -> Unit = {}

        refreshRecorderSection = {
            val rec = midiPlayer.performanceRecorder
            val recording = rec.isRecording.get()
            if (recording) {
                btnRecToggle.text = "Stop Recording"
                btnRecToggle.graphic = DesktopIcons.createStopIcon(12.0, FxColor.web("#FF8A80"))
                btnRecToggle.style = "-fx-background-color: #4A141A; -fx-text-fill: #FF8A80; -fx-font-weight: bold; -fx-border-color: #FF5252; -fx-border-radius: 6; -fx-background-radius: 6;"
                recStatusLabel.text = "RECORDING LIVE: ${rec.currentRecordingFile?.name ?: "track.wav"}"
                recStatusLabel.style = "-fx-text-fill: #FF8A80; -fx-font-size: 11px; -fx-font-weight: bold;"
            } else {
                btnRecToggle.text = "Start Recording"
                btnRecToggle.graphic = DesktopIcons.createRecordIcon(12.0, FxColor.web("#00F5A0"))
                btnRecToggle.style = "-fx-background-color: #143D29; -fx-text-fill: #00F5A0; -fx-font-weight: bold; -fx-border-color: #00F5A0; -fx-border-radius: 6; -fx-background-radius: 6;"
                recStatusLabel.text = "Folder: ${rec.getRecordingsDir().absolutePath}"
                recStatusLabel.style = "-fx-text-fill: #8F9CAE; -fx-font-size: 11px;"
            }

            val entries = rec.listRecordings()
            recordingsListBox.children.clear()
            if (entries.isEmpty()) {
                recordingsListBox.children.add(
                    FxLabel("No saved recordings yet. Click 'Start Recording' while singing.").apply {
                        padding = Insets(8.0, 12.0, 8.0, 12.0)
                        style = "-fx-text-fill: #8F9CAE; -fx-font-size: 11px; -fx-background-color: #121A2B; -fx-background-radius: 8;"
                    }
                )
            } else {
                for (entry in entries.take(12)) {
                    val isPlayingThis = rec.isPlayingBack.get() && rec.playingFilePath == entry.file.absolutePath
                    val sizeKb = (entry.sizeBytes / 1024L).coerceAtLeast(1L)
                    val durText = formatMmSs((entry.durationSeconds * 1000.0).toLong())
                    val infoCol = VBox(2.0).apply {
                        children.addAll(
                            FxLabel(entry.name).apply {
                                style = if (isPlayingThis) {
                                    "-fx-text-fill: #00F5A0; -fx-font-size: 12px; -fx-font-weight: bold;"
                                } else {
                                    "-fx-text-fill: #E8EDF5; -fx-font-size: 12px; -fx-font-weight: bold;"
                                }
                            },
                            FxLabel("$durText  |  $sizeKb KB").apply {
                                style = "-fx-text-fill: #8F9CAE; -fx-font-size: 11px;"
                            }
                        )
                    }
                    val btnPlayRec = FxButton(if (isPlayingThis) "Stop" else "Play").apply {
                        graphic = if (isPlayingThis) {
                            DesktopIcons.createStopIcon(11.0, FxColor.web("#FF8A80"))
                        } else {
                            DesktopIcons.createPlayIcon(11.0, FxColor.web("#00F5A0"))
                        }
                        style = if (isPlayingThis) {
                            "-fx-background-color: #3A151B; -fx-text-fill: #FF8A80; -fx-font-size: 11px; -fx-font-weight: bold; -fx-border-color: #FF5252; -fx-border-radius: 6; -fx-background-radius: 6;"
                        } else {
                            "-fx-background-color: #143D29; -fx-text-fill: #00F5A0; -fx-font-size: 11px; -fx-font-weight: bold; -fx-border-color: #00F5A0; -fx-border-radius: 6; -fx-background-radius: 6;"
                        }
                        setOnAction {
                            if (isPlayingThis) {
                                rec.stopPlayback()
                            } else {
                                rec.playRecording(entry.file)
                            }
                            refreshRecorderSection()
                        }
                    }
                    val btnDeleteRec = FxButton("Delete").apply {
                        graphic = DesktopIcons.createTrashIcon(11.0, FxColor.web("#FF8A80"))
                        style = "-fx-background-color: #2B1418; -fx-text-fill: #FF8A80; -fx-font-size: 11px; -fx-font-weight: bold; -fx-border-color: #6E2B35; -fx-border-radius: 6; -fx-background-radius: 6;"
                        setOnAction {
                            rec.deleteRecording(entry.file)
                            refreshRecorderSection()
                        }
                    }
                    val spacer = Region().apply { HBox.setHgrow(this, Priority.ALWAYS) }
                    val row = HBox(8.0).apply {
                        alignment = Pos.CENTER_LEFT
                        padding = Insets(6.0, 12.0, 6.0, 12.0)
                        val borderHex = if (isPlayingThis) "#00F5A0" else "#25344E"
                        style = "-fx-background-color: #121A2B; -fx-background-radius: 8; -fx-border-color: $borderHex; -fx-border-radius: 8;"
                        children.addAll(infoCol, spacer, btnPlayRec, btnDeleteRec)
                    }
                    recordingsListBox.children.add(row)
                }
            }
        }

        btnRecToggle.setOnAction {
            midiPlayer.toggleRecording()
            refreshRecorderSection()
        }
        val prevRecCallback = midiPlayer.performanceRecorder.onStateChanged
        midiPlayer.performanceRecorder.onStateChanged = {
            prevRecCallback?.invoke()
            Platform.runLater { refreshRecorderSection() }
        }
        refreshRecorderSection()

        recorderCard.children.addAll(recControlBar, recordingsListBox)

        // Section Card 2: SOUNDFONT BANK MANAGER
        val soundFontCard = createSettingsSectionCard(
            title = "SOUNDFONT BANK MANAGER",
            accentHex = "#00BFFF",
            icon = DesktopIcons.createMusicNoteIcon(15.0, FxColor.web("#00BFFF"))
        )

        val sfStatusTitleLabel = FxLabel("").apply {
            style = "-fx-text-fill: #E8EDF5; -fx-font-size: 12px; -fx-font-weight: bold;"
        }
        val sfStatusSubLabel = FxLabel("").apply {
            style = "-fx-text-fill: #8F9CAE; -fx-font-size: 11px;"
        }
        val sfLoadingPill = FxLabel("Loading SoundFont...").apply {
            isVisible = false
            isManaged = false
            padding = Insets(3.0, 10.0, 3.0, 10.0)
            style = "-fx-background-color: #0D334D; -fx-text-fill: #00F5FF; -fx-font-size: 11px; -fx-font-weight: bold; -fx-background-radius: 10; -fx-border-color: #00F5FF; -fx-border-radius: 10;"
        }

        val sfBannerBox = HBox(10.0).apply {
            alignment = Pos.CENTER_LEFT
            padding = Insets(8.0, 12.0, 8.0, 12.0)
            style = "-fx-background-color: #121A2B; -fx-background-radius: 8; -fx-border-color: #25344E; -fx-border-radius: 8;"
            val textCol = VBox(2.0).apply {
                children.addAll(sfStatusTitleLabel, sfStatusSubLabel)
            }
            val spacer = Region().apply { HBox.setHgrow(this, Priority.ALWAYS) }
            children.addAll(textCol, spacer, sfLoadingPill)
        }

        val bankListContainer = VBox(6.0)
        var refreshSoundFontSection: () -> Unit = {}

        // Section Card 3: SYNTHESIZER ENGINE (declared early so bank switches update telemetry too)
        val engineTelemetryTitle = FxLabel("RustySynth + WASAPI").apply {
            style = "-fx-text-fill: #E8EDF5; -fx-font-size: 12px; -fx-font-weight: bold;"
        }
        val engineTelemetrySub = FxLabel("").apply {
            style = "-fx-text-fill: #8F9CAE; -fx-font-size: 11px;"
        }
        val engineStreamPill = FxLabel("").apply {
            padding = Insets(3.0, 10.0, 3.0, 10.0)
        }
        val refreshTelemetry: () -> Unit = {
            val telemetry = DesktopAudioEngine.getEngineTelemetry()
            engineTelemetryTitle.text = telemetry.engineName
            val sfSummary = if (midiPlayer.isSoundFontActive) {
                "${midiPlayer.activeSoundFontName ?: "Custom"} (${telemetry.instrumentCount} inst)"
            } else {
                "No SoundFont Loaded"
            }
            engineTelemetrySub.text = "Sample Rate: ${telemetry.sampleRateHz} Hz  |  Max Voices: ${telemetry.maxPolyphony}  |  $sfSummary"
            val running = telemetry.isStreamRunning
            engineStreamPill.text = if (running) "WASAPI RUNNING" else "STREAM STOPPED"
            engineStreamPill.style = if (running) {
                "-fx-background-color: #143D29; -fx-text-fill: #00F5A0; -fx-font-size: 11px; -fx-font-weight: bold; -fx-background-radius: 10; -fx-border-color: #00F5A0; -fx-border-radius: 10;"
            } else {
                "-fx-background-color: #3D1919; -fx-text-fill: #FF8A80; -fx-font-size: 11px; -fx-font-weight: bold; -fx-background-radius: 10; -fx-border-color: #FF5252; -fx-border-radius: 10;"
            }
        }

        val updateBannerState: (Boolean, String?) -> Unit = { isLoading, overrideMsg ->
            sfLoadingPill.isVisible = isLoading
            sfLoadingPill.isManaged = isLoading
            val activePath = midiPlayer.activeSoundFontPath.ifBlank { DesktopAudioEngine.getActiveSoundFontPath() }
            val activeFile = if (activePath.isNotBlank() && activePath != "<memory_bytes>") File(activePath) else null
            if (activeFile != null && activeFile.exists()) {
                val sizeMb = activeFile.length() / (1024.0 * 1024.0)
                sfStatusTitleLabel.text = "Active Bank: ${activeFile.name} (${String.format(Locale.US, "%.1f", sizeMb)} MB)"
                sfStatusSubLabel.text = overrideMsg ?: "${midiPlayer.activeInstrumentCount} instruments loaded  |  ${activeFile.parent ?: ""}"
            } else if (midiPlayer.isSoundFontActive) {
                sfStatusTitleLabel.text = "Active Bank: ${midiPlayer.activeSoundFontName ?: "Memory SoundFont"}"
                sfStatusSubLabel.text = overrideMsg ?: "${midiPlayer.activeInstrumentCount} instruments loaded"
            } else {
                sfStatusTitleLabel.text = "Active Bank: Default GM Synth"
                sfStatusSubLabel.text = overrideMsg ?: "Select or import a .SF2 bank below"
            }
        }

        refreshSoundFontSection = {
            val isLoading = DesktopAudioEngine.isSoundFontLoading || midiPlayer.playbackState.value.isSoundFontLoading
            updateBannerState(isLoading, null)

            val banks = DesktopSoundFontManager.scanBanks(
                repository = repository,
                settings = stageWindow.stageSettings,
                activeSoundFontPath = midiPlayer.activeSoundFontPath.ifBlank { DesktopAudioEngine.getActiveSoundFontPath() }
            )

            bankListContainer.children.clear()
            if (banks.isEmpty()) {
                bankListContainer.children.add(
                    FxLabel("No .sf2 / .sf3 banks found. Click 'Import .SF2' to add a SoundFont.").apply {
                        padding = Insets(8.0, 12.0, 8.0, 12.0)
                        style = "-fx-text-fill: #8F9CAE; -fx-font-size: 11px; -fx-background-color: #121A2B; -fx-background-radius: 8;"
                    }
                )
            } else {
                for (bank in banks) {
                    val rowNameLbl = FxLabel(bank.name).apply {
                        style = if (bank.isActive) {
                            "-fx-text-fill: #00F5A0; -fx-font-size: 12px; -fx-font-weight: bold;"
                        } else {
                            "-fx-text-fill: #E8EDF5; -fx-font-size: 12px; -fx-font-weight: bold;"
                        }
                    }
                    val badges = buildList {
                        add("${String.format(Locale.US, "%.1f", bank.sizeMb)} MB")
                        if (bank.isActive) add("ACTIVE")
                        if (bank.isDefault) add("DEFAULT")
                    }.joinToString("  |  ")
                    val rowMetaLbl = FxLabel(badges).apply {
                        style = "-fx-text-fill: #8F9CAE; -fx-font-size: 11px;"
                    }
                    val infoCol = VBox(2.0).apply {
                        children.addAll(rowNameLbl, rowMetaLbl)
                    }

                    val btnActivate = FxButton(if (bank.isActive) "Active" else "Activate").apply {
                        isDisable = bank.isActive
                        graphic = DesktopIcons.createCheckIcon(11.0, FxColor.web(if (bank.isActive) "#00F5A0" else "#00F5FF"))
                        style = if (bank.isActive) {
                            "-fx-background-color: #143D29; -fx-text-fill: #00F5A0; -fx-font-size: 11px; -fx-font-weight: bold; -fx-border-color: #00F5A0; -fx-border-radius: 6; -fx-background-radius: 6;"
                        } else {
                            "-fx-background-color: #12263A; -fx-text-fill: #00F5FF; -fx-font-size: 11px; -fx-font-weight: bold; -fx-border-color: #00BFFF; -fx-border-radius: 6; -fx-background-radius: 6;"
                        }
                        setOnAction {
                            updateBannerState(true, "Loading ${bank.name}...")
                            DesktopSoundFontManager.activateBankAsync(
                                bankPath = bank.path,
                                midiPlayer = midiPlayer,
                                onComplete = { ok ->
                                    Platform.runLater {
                                        if (ok) {
                                            updateAndPersistStageSettings {
                                                it.copy(
                                                    selectedSoundFontPath = bank.path,
                                                    customSoundFontPath = bank.path
                                                )
                                            }
                                        }
                                        refreshSoundFontSection()
                                        refreshTelemetry()
                                        SwingUtilities.invokeLater { updateStatusFooter() }
                                    }
                                }
                            )
                        }
                    }

                    val btnSetDefault = FxButton(if (bank.isDefault) "Default" else "Set Default").apply {
                        isDisable = bank.isDefault
                        graphic = DesktopIcons.createStarIcon(11.0, FxColor.web("#FFD700"))
                        style = if (bank.isDefault) {
                            "-fx-background-color: #2A2012; -fx-text-fill: #FFD700; -fx-font-size: 11px; -fx-font-weight: bold; -fx-border-color: #FFD700; -fx-border-radius: 6; -fx-background-radius: 6;"
                        } else {
                            "-fx-background-color: #1A2233; -fx-text-fill: #FFD700; -fx-font-size: 11px; -fx-font-weight: bold; -fx-border-color: #665214; -fx-border-radius: 6; -fx-background-radius: 6;"
                        }
                        setOnAction {
                            val updated = DesktopSoundFontManager.setDefaultBank(bank.path, stageWindow.stageSettings)
                            stageWindow.stageSettings = updated
                            refreshSoundFontSection()
                        }
                    }

                    val btnRemove = FxButton("Remove").apply {
                        graphic = DesktopIcons.createCloseIcon(10.0, FxColor.web("#FF8A80"))
                        style = "-fx-background-color: #2B1418; -fx-text-fill: #FF8A80; -fx-font-size: 11px; -fx-font-weight: bold; -fx-border-color: #6E2B35; -fx-border-radius: 6; -fx-background-radius: 6;"
                        setOnAction {
                            val updated = DesktopSoundFontManager.removeBank(bank.path, stageWindow.stageSettings)
                            stageWindow.stageSettings = updated
                            if (bank.isActive) {
                                midiPlayer.resetToDefaultSoundFont()
                            }
                            refreshSoundFontSection()
                            refreshTelemetry()
                            SwingUtilities.invokeLater { updateStatusFooter() }
                        }
                    }

                    val spacer = Region().apply { HBox.setHgrow(this, Priority.ALWAYS) }
                    val row = HBox(8.0).apply {
                        alignment = Pos.CENTER_LEFT
                        padding = Insets(8.0, 12.0, 8.0, 12.0)
                        val borderHex = if (bank.isActive) "#00F5A0" else "#25344E"
                        style = "-fx-background-color: #121A2B; -fx-background-radius: 8; -fx-border-color: $borderHex; -fx-border-radius: 8;"
                        children.addAll(infoCol, spacer, btnActivate, btnSetDefault)
                        if (bank.isCustomImported || !bank.isActive) {
                            children.add(btnRemove)
                        }
                    }
                    bankListContainer.children.add(row)
                }
            }
        }

        val btnImportSf = FxButton("Import .SF2").apply {
            graphic = DesktopIcons.createFolderIcon(13.0, FxColor.web("#00F5FF"))
            style = "-fx-background-color: #12263A; -fx-text-fill: #00F5FF; -fx-font-weight: bold; -fx-border-color: #00BFFF; -fx-border-radius: 6; -fx-background-radius: 6;"
            setOnAction {
                val chooser = FileChooser().apply {
                    title = "Import SoundFont (.sf2, .sf3) Bank"
                    extensionFilters.add(FileChooser.ExtensionFilter("SoundFont Files (*.sf2, *.sf3)", "*.sf2", "*.sf3"))
                    val managedDir = DesktopSoundFontManager.getManagedSoundFontDir(repository)
                    if (managedDir.exists() && managedDir.isDirectory) {
                        initialDirectory = managedDir
                    }
                }
                val selected = chooser.showOpenDialog(jfxPanel.scene?.window)
                if (selected != null && selected.exists()) {
                    val (importedFile, updatedSettings) = DesktopSoundFontManager.importSoundFont(
                        sourceFile = selected,
                        settings = stageWindow.stageSettings,
                        repository = repository
                    )
                    stageWindow.stageSettings = updatedSettings
                    if (importedFile != null) {
                        updateBannerState(true, "Loading ${importedFile.name}...")
                        DesktopSoundFontManager.activateBankAsync(
                            bankPath = importedFile.absolutePath,
                            midiPlayer = midiPlayer,
                            onComplete = { ok ->
                                Platform.runLater {
                                    if (ok) {
                                        updateAndPersistStageSettings {
                                            it.copy(
                                                selectedSoundFontPath = importedFile.absolutePath,
                                                customSoundFontPath = importedFile.absolutePath
                                            )
                                        }
                                    }
                                    refreshSoundFontSection()
                                    refreshTelemetry()
                                    SwingUtilities.invokeLater { updateStatusFooter() }
                                }
                            }
                        )
                    } else {
                        refreshSoundFontSection()
                    }
                }
            }
        }

        val btnRescanSf = FxButton("Rescan").apply {
            graphic = DesktopIcons.createRefreshIcon(13.0, FxColor.web("#FFD700"))
            style = "-fx-background-color: #2A2012; -fx-text-fill: #FFD700; -fx-font-weight: bold; -fx-border-color: #FFB300; -fx-border-radius: 6; -fx-background-radius: 6;"
            setOnAction {
                refreshSoundFontSection()
                refreshTelemetry()
            }
        }

        val sfActionsBar = HBox(10.0).apply {
            alignment = Pos.CENTER_LEFT
            children.addAll(btnImportSf, btnRescanSf)
        }

        soundFontCard.children.addAll(sfBannerBox, bankListContainer, sfActionsBar)

        // Section Card 3: SYNTHESIZER ENGINE
        val synthEngineCard = createSettingsSectionCard(
            title = "SYNTHESIZER ENGINE",
            accentHex = "#FFD700",
            icon = DesktopIcons.createSvgIcon(DesktopIcons.PATH_SETTINGS, 15.0, FxColor.web("#FFD700"))
        )

        val telemetryRow = HBox(10.0).apply {
            alignment = Pos.CENTER_LEFT
            padding = Insets(8.0, 12.0, 8.0, 12.0)
            style = "-fx-background-color: #121A2B; -fx-background-radius: 8; -fx-border-color: #25344E; -fx-border-radius: 8;"
            val infoCol = VBox(2.0).apply {
                children.addAll(engineTelemetryTitle, engineTelemetrySub)
            }
            val spacer = Region().apply { HBox.setHgrow(this, Priority.ALWAYS) }
            children.addAll(infoCol, spacer, engineStreamPill)
        }

        val polyphonyOptions = listOf(32, 64, 128, 256)
        val polyButtons = mutableMapOf<Int, FxButton>()
        val updatePolyButtons: (Int) -> Unit = { selectedVoices ->
            for ((voices, btn) in polyButtons) {
                val active = (voices == selectedVoices)
                btn.style = if (active) {
                    "-fx-background-color: #143D29; -fx-text-fill: #00F5A0; -fx-font-size: 12px; -fx-font-weight: bold; -fx-border-color: #00F5A0; -fx-border-radius: 6; -fx-background-radius: 6;"
                } else {
                    "-fx-background-color: #182234; -fx-text-fill: #E8EDF5; -fx-font-size: 12px; -fx-font-weight: bold; -fx-border-color: #35486A; -fx-border-radius: 6; -fx-background-radius: 6;"
                }
            }
        }

        val polyButtonBar = HBox(8.0).apply {
            alignment = Pos.CENTER_RIGHT
            for (voices in polyphonyOptions) {
                val btn = FxButton("$voices").apply {
                    prefWidth = 58.0
                    setOnAction {
                        midiPlayer.setMaxPolyphony(voices)
                        updateAndPersistStageSettings { it.copy(maxPolyphony = voices) }
                        updatePolyButtons(voices)
                        refreshTelemetry()
                    }
                }
                polyButtons[voices] = btn
                children.add(btn)
            }
        }
        updatePolyButtons(currentSettings.maxPolyphony.coerceIn(32, 256))

        val polyphonyRow = HBox(12.0).apply {
            alignment = Pos.CENTER_LEFT
            padding = Insets(8.0, 12.0, 8.0, 12.0)
            style = "-fx-background-color: #121A2B; -fx-background-radius: 8; -fx-border-color: #25344E; -fx-border-radius: 8;"
            val labelCol = VBox(2.0).apply {
                children.addAll(
                    FxLabel("Max Polyphony (Voices)").apply {
                        style = "-fx-text-fill: #E8EDF5; -fx-font-size: 13px; -fx-font-weight: bold;"
                    },
                    FxLabel("Limits simultaneous MIDI voices to balance richness and CPU load").apply {
                        style = "-fx-text-fill: #8F9CAE; -fx-font-size: 11px;"
                    }
                )
            }
            val spacer = Region().apply { HBox.setHgrow(this, Priority.ALWAYS) }
            children.addAll(labelCol, spacer, polyButtonBar)
        }

        val panicStatusLabel = FxLabel("").apply {
            style = "-fx-text-fill: #00F5A0; -fx-font-size: 11px; -fx-font-weight: bold;"
        }

        val btnAudioPanic = FxButton("Audio Panic (All Notes Off)").apply {
            graphic = DesktopIcons.createStopIcon(12.0, FxColor.web("#FF8A80"))
            style = "-fx-background-color: #3A151B; -fx-text-fill: #FF8A80; -fx-font-weight: bold; -fx-border-color: #FF5252; -fx-border-radius: 6; -fx-background-radius: 6;"
            setOnAction {
                val ok = midiPlayer.triggerAudioPanic()
                panicStatusLabel.text = if (ok) "All Notes Off sent across 16 channels" else "Panic failed"
            }
        }

        val btnRestartAudio = FxButton("Restart Audio Stream").apply {
            graphic = DesktopIcons.createRefreshIcon(12.0, FxColor.web("#00F5FF"))
            style = "-fx-background-color: #12263A; -fx-text-fill: #00F5FF; -fx-font-weight: bold; -fx-border-color: #00BFFF; -fx-border-radius: 6; -fx-background-radius: 6;"
            setOnAction {
                isDisable = true
                panicStatusLabel.text = "Restarting WASAPI audio stream..."
                CompletableFuture.supplyAsync {
                    midiPlayer.restartAudioStream()
                }.whenComplete { ok, _ ->
                    Platform.runLater {
                        isDisable = false
                        panicStatusLabel.text = if (ok == true) "Audio stream restarted cleanly" else "Audio stream restart failed"
                        refreshTelemetry()
                    }
                }
            }
        }

        val engineActionsRow = HBox(10.0).apply {
            alignment = Pos.CENTER_LEFT
            padding = Insets(8.0, 12.0, 8.0, 12.0)
            style = "-fx-background-color: #121A2B; -fx-background-radius: 8; -fx-border-color: #25344E; -fx-border-radius: 8;"
            val spacer = Region().apply { HBox.setHgrow(this, Priority.ALWAYS) }
            children.addAll(btnAudioPanic, btnRestartAudio, spacer, panicStatusLabel)
        }

        synthEngineCard.children.addAll(telemetryRow, polyphonyRow, engineActionsRow)

        refreshSoundFontSection()
        refreshTelemetry()

        DesktopAudioEngine.onSoundFontLoadingStateChanged = { loading ->
            Platform.runLater {
                updateBannerState(loading, null)
                if (!loading) {
                    refreshSoundFontSection()
                    refreshTelemetry()
                }
            }
        }

        // Section Card 4: STAGE & LYRICS (Teleprompter Styling & Pre-Lyric Countdown)
        val stageLyricsCard = createSettingsSectionCard(
            title = "STAGE & LYRICS",
            accentHex = "#00F5FF",
            icon = DesktopIcons.createFilmIcon(15.0, FxColor.web("#00F5FF"))
        )

        val presetButtons = mutableMapOf<LyricStylePreset, FxButton>()
        val updatePresetButtons: (LyricStylePreset) -> Unit = { selectedPreset ->
            for ((preset, btn) in presetButtons) {
                val active = (preset == selectedPreset)
                val accent = if (preset == LyricStylePreset.BOSSING_CLASSIC) "#2979FF" else preset.activeHex
                btn.style = if (active) {
                    "-fx-background-color: #132A45; -fx-text-fill: $accent; -fx-font-size: 11px; -fx-font-weight: bold; -fx-border-color: $accent; -fx-border-radius: 6; -fx-background-radius: 6;"
                } else {
                    "-fx-background-color: #182234; -fx-text-fill: #E8EDF5; -fx-font-size: 11px; -fx-font-weight: bold; -fx-border-color: #35486A; -fx-border-radius: 6; -fx-background-radius: 6;"
                }
            }
        }

        val presetButtonsBar = HBox(8.0).apply {
            alignment = Pos.CENTER_RIGHT
            for (preset in LyricStylePreset.entries) {
                val btn = FxButton(preset.displayName).apply {
                    setOnAction {
                        updateAndPersistStageSettings {
                            it.copy(
                                lyricStylePreset = preset.displayName,
                                lyricHighlightColorHex = preset.activeHex
                            )
                        }
                        updatePresetButtons(preset)
                        SwingUtilities.invokeLater { stageWindow.renderStageFrame() }
                    }
                }
                presetButtons[preset] = btn
                children.add(btn)
            }
        }
        updatePresetButtons(currentSettings.resolvedStylePreset)

        val presetRow = HBox(12.0).apply {
            alignment = Pos.CENTER_LEFT
            padding = Insets(8.0, 12.0, 8.0, 12.0)
            style = "-fx-background-color: #121A2B; -fx-background-radius: 8; -fx-border-color: #25344E; -fx-border-radius: 8;"
            val labelCol = VBox(2.0).apply {
                children.addAll(
                    FxLabel("Teleprompter Style Preset").apply {
                        style = "-fx-text-fill: #E8EDF5; -fx-font-size: 13px; -fx-font-weight: bold;"
                    },
                    FxLabel("Broadcast lyric fill, highlight sweep, and contour palette").apply {
                        style = "-fx-text-fill: #8F9CAE; -fx-font-size: 11px;"
                    }
                )
            }
            val spacer = Region().apply { HBox.setHgrow(this, Priority.ALWAYS) }
            children.addAll(labelCol, spacer, presetButtonsBar)
        }

        val (fontSizeRow, fontSizeSlider) = createSliderSettingRowWithControl(
            label = "Lyric Font Size (Small / Medium / Large / XL)",
            min = 0.75,
            max = 1.75,
            initialValue = currentSettings.lyricFontScale.coerceIn(0.75f, 1.75f).toDouble(),
            valueFormatter = { v ->
                val tier = when {
                    v <= 0.88 -> "Small"
                    v <= 1.15 -> "Medium"
                    v <= 1.45 -> "Large"
                    else -> "XL"
                }
                "$tier (${(v * 100.0).toInt()}%)"
            },
            accentHex = "#00F5FF"
        ) { scaleVal ->
            if (isSyncingSettingsUi) return@createSliderSettingRowWithControl
            val scale = scaleVal.toFloat().coerceIn(0.75f, 1.75f)
            updateAndPersistStageSettings { it.copy(lyricFontScale = scale) }
            SwingUtilities.invokeLater { stageWindow.renderStageFrame() }
        }

        val (outlineGlowRow, outlineGlowSlider) = createSliderSettingRowWithControl(
            label = "Outline / Glow Intensity",
            min = 0.0,
            max = 2.0,
            initialValue = currentSettings.lyricOutlineGlowIntensity.coerceIn(0.0f, 2.0f).toDouble(),
            valueFormatter = { v -> "${(v * 100.0).toInt()}%" },
            accentHex = "#00BFFF"
        ) { glowVal ->
            if (isSyncingSettingsUi) return@createSliderSettingRowWithControl
            val intensity = glowVal.toFloat().coerceIn(0.0f, 2.0f)
            updateAndPersistStageSettings {
                it.copy(
                    lyricOutlineGlowIntensity = intensity,
                    lyricOutlineThickness = (6.0f * intensity).coerceIn(1.0f, 16.0f)
                )
            }
            SwingUtilities.invokeLater { stageWindow.renderStageFrame() }
        }

        val countdownToggle = ToggleButton(if (currentSettings.isCountdownEnabled) "ON" else "OFF").apply {
            isSelected = currentSettings.isCountdownEnabled
            prefWidth = 96.0
            styleSyncToggle(this, isSelected)
            setOnAction {
                if (isSyncingSettingsUi) return@setOnAction
                val enabled = isSelected
                styleSyncToggle(this, enabled)
                midiPlayer.setCountdownEnabled(enabled)
                updateAndPersistStageSettings { it.copy(isCountdownEnabled = enabled) }
                SwingUtilities.invokeLater { stageWindow.renderStageFrame() }
            }
        }

        val countdownRow = HBox(12.0).apply {
            alignment = Pos.CENTER_LEFT
            padding = Insets(8.0, 12.0, 8.0, 12.0)
            style = "-fx-background-color: #121A2B; -fx-background-radius: 8; -fx-border-color: #25344E; -fx-border-radius: 8;"
            val labelCol = VBox(2.0).apply {
                children.addAll(
                    FxLabel("Pre-Lyric Countdown (3 - 2 - 1)").apply {
                        style = "-fx-text-fill: #E8EDF5; -fx-font-size: 13px; -fx-font-weight: bold;"
                    },
                    FxLabel("Shows 3-2-1 cue before the first lyric line and after >8s instrumental breaks").apply {
                        style = "-fx-text-fill: #8F9CAE; -fx-font-size: 11px;"
                    }
                )
            }
            val spacer = Region().apply { HBox.setHgrow(this, Priority.ALWAYS) }
            children.addAll(labelCol, spacer, countdownToggle)
        }

        stageLyricsCard.children.addAll(presetRow, fontSizeRow, outlineGlowRow, countdownRow)

        // Section Card 5: PARTY & BATTLE MODES (Duet Battle P1 vs P2)
        val partyBattleCard = createSettingsSectionCard(
            title = "PARTY & BATTLE MODES",
            accentHex = "#FF5252",
            icon = DesktopIcons.createStarIcon(15.0, FxColor.web("#FF5252"))
        )

        val duetBattleToggle = ToggleButton(if (currentSettings.isDuetBattleEnabled) "ON" else "OFF").apply {
            isSelected = currentSettings.isDuetBattleEnabled
            prefWidth = 96.0
            styleSyncToggle(this, isSelected, activeBgHex = "#3A151B", activeFgHex = "#FF8A80")
            setOnAction {
                if (isSyncingSettingsUi) return@setOnAction
                val enabled = isSelected
                styleSyncToggle(this, enabled, activeBgHex = "#3A151B", activeFgHex = "#FF8A80")
                midiPlayer.setDuetBattleEnabled(enabled)
                updateAndPersistStageSettings { it.copy(isDuetBattleEnabled = enabled) }
                SwingUtilities.invokeLater { stageWindow.renderStageFrame() }
            }
        }

        val duetToggleRow = HBox(12.0).apply {
            alignment = Pos.CENTER_LEFT
            padding = Insets(8.0, 12.0, 8.0, 12.0)
            style = "-fx-background-color: #121A2B; -fx-background-radius: 8; -fx-border-color: #25344E; -fx-border-radius: 8;"
            val labelCol = VBox(2.0).apply {
                children.addAll(
                    FxLabel("Duet Battle Mode (P1 vs P2 Live Score Bar)").apply {
                        style = "-fx-text-fill: #E8EDF5; -fx-font-size: 13px; -fx-font-weight: bold;"
                    },
                    FxLabel("Alternates turns by P1:/P2:/Both: tags or stanzas with live Cyan vs Red score bars").apply {
                        style = "-fx-text-fill: #8F9CAE; -fx-font-size: 11px;"
                    }
                )
            }
            val spacer = Region().apply { HBox.setHgrow(this, Priority.ALWAYS) }
            children.addAll(labelCol, spacer, duetBattleToggle)
        }

        val battleStatusLabel = FxLabel("").apply {
            style = "-fx-text-fill: #00F5A0; -fx-font-size: 11px; -fx-font-weight: bold;"
        }

        val p1NameField = FxTextField(currentSettings.duetPlayer1Name).apply {
            promptText = "Player 1"
            prefWidth = 170.0
            style = "-fx-background-color: #080B12; -fx-text-fill: #00F5FF; -fx-font-weight: bold; -fx-border-color: #00F5FF; -fx-border-radius: 6; -fx-background-radius: 6;"
        }
        val p2NameField = FxTextField(currentSettings.duetPlayer2Name).apply {
            promptText = "Player 2"
            prefWidth = 170.0
            style = "-fx-background-color: #080B12; -fx-text-fill: #FF8A80; -fx-font-weight: bold; -fx-border-color: #FF1744; -fx-border-radius: 6; -fx-background-radius: 6;"
        }

        val applyPlayerNames: () -> Unit = {
            val cleanP1 = p1NameField.text.trim().ifBlank { "Player 1" }
            val cleanP2 = p2NameField.text.trim().ifBlank { "Player 2" }
            p1NameField.text = cleanP1
            p2NameField.text = cleanP2
            midiPlayer.setDuetPlayerNames(cleanP1, cleanP2)
            updateAndPersistStageSettings {
                it.copy(duetPlayer1Name = cleanP1, duetPlayer2Name = cleanP2)
            }
            battleStatusLabel.text = "Duet names saved: $cleanP1 vs $cleanP2"
            SwingUtilities.invokeLater { stageWindow.renderStageFrame() }
        }
        p1NameField.setOnAction { applyPlayerNames() }
        p2NameField.setOnAction { applyPlayerNames() }
        p1NameField.focusedProperty().addListener { _, _, focused -> if (!focused) applyPlayerNames() }
        p2NameField.focusedProperty().addListener { _, _, focused -> if (!focused) applyPlayerNames() }

        val btnApplyNames = FxButton("Apply Names").apply {
            graphic = DesktopIcons.createCheckIcon(12.0, FxColor.web("#00F5A0"))
            style = "-fx-background-color: #143D29; -fx-text-fill: #00F5A0; -fx-font-weight: bold; -fx-border-color: #00F5A0; -fx-border-radius: 6; -fx-background-radius: 6;"
            setOnAction { applyPlayerNames() }
        }

        val btnResetBattle = FxButton("Reset Battle Scores").apply {
            graphic = DesktopIcons.createRefreshIcon(12.0, FxColor.web("#FFD700"))
            style = "-fx-background-color: #2A2012; -fx-text-fill: #FFD700; -fx-font-weight: bold; -fx-border-color: #FFD700; -fx-border-radius: 6; -fx-background-radius: 6;"
            setOnAction {
                midiPlayer.resetDuetBattleScores()
                battleStatusLabel.text = "Duet battle scores reset (0 vs 0)"
                SwingUtilities.invokeLater { stageWindow.renderStageFrame() }
            }
        }

        val duetNamesRow = HBox(10.0).apply {
            alignment = Pos.CENTER_LEFT
            padding = Insets(8.0, 12.0, 8.0, 12.0)
            style = "-fx-background-color: #121A2B; -fx-background-radius: 8; -fx-border-color: #25344E; -fx-border-radius: 8;"
            children.addAll(
                FxLabel("P1:").apply { style = "-fx-text-fill: #00F5FF; -fx-font-size: 12px; -fx-font-weight: bold;" },
                p1NameField,
                FxLabel("P2:").apply { style = "-fx-text-fill: #FF8A80; -fx-font-size: 12px; -fx-font-weight: bold;" },
                p2NameField,
                btnApplyNames
            )
        }

        val duetActionsRow = HBox(10.0).apply {
            alignment = Pos.CENTER_LEFT
            padding = Insets(8.0, 12.0, 8.0, 12.0)
            style = "-fx-background-color: #121A2B; -fx-background-radius: 8; -fx-border-color: #25344E; -fx-border-radius: 8;"
            val spacer = Region().apply { HBox.setHgrow(this, Priority.ALWAYS) }
            children.addAll(btnResetBattle, spacer, battleStatusLabel)
        }

        // Commercial Coin Mode & Quick Party SFX inside PARTY & BATTLE MODES
        val coinCreditsLabel = FxLabel("Credits: ${midiPlayer.playbackState.value.coinCredits}").apply {
            style = "-fx-text-fill: #FFD700; -fx-font-size: 12px; -fx-font-weight: bold;"
        }
        val coinModeToggle = ToggleButton(if (currentSettings.isCoinMode) "COIN MODE" else "FREEPLAY").apply {
            isSelected = currentSettings.isCoinMode
            prefWidth = 112.0
            style = if (isSelected) {
                "-fx-background-color: #2A2012; -fx-text-fill: #FFD700; -fx-font-weight: bold; -fx-border-color: #FFD700; -fx-border-radius: 6; -fx-background-radius: 6;"
            } else {
                "-fx-background-color: #12263A; -fx-text-fill: #00F5FF; -fx-font-weight: bold; -fx-border-color: #00BFFF; -fx-border-radius: 6; -fx-background-radius: 6;"
            }
            setOnAction {
                val enabled = isSelected
                text = if (enabled) "COIN MODE" else "FREEPLAY"
                style = if (enabled) {
                    "-fx-background-color: #2A2012; -fx-text-fill: #FFD700; -fx-font-weight: bold; -fx-border-color: #FFD700; -fx-border-radius: 6; -fx-background-radius: 6;"
                } else {
                    "-fx-background-color: #12263A; -fx-text-fill: #00F5FF; -fx-font-weight: bold; -fx-border-color: #00BFFF; -fx-border-radius: 6; -fx-background-radius: 6;"
                }
                midiPlayer.setCoinMode(enabled)
                updateAndPersistStageSettings { it.copy(isCoinMode = enabled) }
                coinCreditsLabel.text = "Credits: ${midiPlayer.playbackState.value.coinCredits}"
            }
        }
        val btnInsertCoinFx = FxButton("+1 Coin").apply {
            graphic = DesktopIcons.createCoinIcon(12.0, FxColor.web("#FFD700"))
            style = "-fx-background-color: #2A2012; -fx-text-fill: #FFD700; -fx-font-weight: bold; -fx-border-color: #FFD700; -fx-border-radius: 6; -fx-background-radius: 6;"
            setOnAction {
                midiPlayer.insertCoin(1)
                coinCreditsLabel.text = "Credits: ${midiPlayer.playbackState.value.coinCredits}"
            }
        }
        val btnCheerFx = FxButton("Cheer FX").apply {
            graphic = DesktopIcons.createStarIcon(12.0, FxColor.web("#00F5A0"))
            style = "-fx-background-color: #143D29; -fx-text-fill: #00F5A0; -fx-font-weight: bold; -fx-border-color: #00F5A0; -fx-border-radius: 6; -fx-background-radius: 6;"
            setOnAction { midiPlayer.scoreEngine.playSoundFx("cheer") }
        }
        val btnHornFx = FxButton("Airhorn FX").apply {
            graphic = DesktopIcons.createVolumeIcon(12.0, FxColor.web("#FF8A80"))
            style = "-fx-background-color: #3A151B; -fx-text-fill: #FF8A80; -fx-font-weight: bold; -fx-border-color: #FF5252; -fx-border-radius: 6; -fx-background-radius: 6;"
            setOnAction { midiPlayer.scoreEngine.playSoundFx("horn") }
        }
        val coinPartyRow = HBox(10.0).apply {
            alignment = Pos.CENTER_LEFT
            padding = Insets(8.0, 12.0, 8.0, 12.0)
            style = "-fx-background-color: #121A2B; -fx-background-radius: 8; -fx-border-color: #25344E; -fx-border-radius: 8;"
            val labelCol = VBox(2.0).apply {
                children.addAll(
                    FxLabel("Commercial Coin Mode & Party SFX").apply {
                        style = "-fx-text-fill: #E8EDF5; -fx-font-size: 13px; -fx-font-weight: bold;"
                    },
                    coinCreditsLabel
                )
            }
            val spacer = Region().apply { HBox.setHgrow(this, Priority.ALWAYS) }
            children.addAll(labelCol, spacer, coinModeToggle, btnInsertCoinFx, btnCheerFx, btnHornFx)
        }

        partyBattleCard.children.addAll(duetToggleRow, duetNamesRow, duetActionsRow, coinPartyRow)

        // Section Card: VOCAL GUIDE & SCORING (Mirrored from :app KaraokeSettingsDialog)
        val vocalScoringCard = createSettingsSectionCard(
            title = "VOCAL GUIDE & SCORING",
            accentHex = "#00F5A0",
            icon = DesktopIcons.createMicIcon(15.0, FxColor.web("#00F5A0"))
        )

        val guideModes = listOf("OFF", "SOFT", "FULL", "AUTO")
        val guideModeButtons = mutableMapOf<String, FxButton>()
        val updateGuideModeButtons: (String) -> Unit = { selectedMode ->
            for ((mode, btn) in guideModeButtons) {
                val active = (mode == selectedMode)
                btn.style = if (active) {
                    "-fx-background-color: #143D29; -fx-text-fill: #00F5A0; -fx-font-size: 11px; -fx-font-weight: bold; -fx-border-color: #00F5A0; -fx-border-radius: 6; -fx-background-radius: 6;"
                } else {
                    "-fx-background-color: #182234; -fx-text-fill: #E8EDF5; -fx-font-size: 11px; -fx-font-weight: bold; -fx-border-color: #35486A; -fx-border-radius: 6; -fx-background-radius: 6;"
                }
            }
        }
        val guideModeBar = HBox(8.0).apply {
            alignment = Pos.CENTER_RIGHT
            for (mode in guideModes) {
                val btn = FxButton(mode).apply {
                    prefWidth = 64.0
                    setOnAction {
                        midiPlayer.setMelodyGuideMode(mode, stageWindow.stageSettings.softGuideVolume)
                        updateAndPersistStageSettings { it.copy(melodyGuideMode = mode) }
                        updateGuideModeButtons(mode)
                    }
                }
                guideModeButtons[mode] = btn
                children.add(btn)
            }
        }
        updateGuideModeButtons(currentSettings.melodyGuideMode)

        val guideModeRow = HBox(12.0).apply {
            alignment = Pos.CENTER_LEFT
            padding = Insets(8.0, 12.0, 8.0, 12.0)
            style = "-fx-background-color: #121A2B; -fx-background-radius: 8; -fx-border-color: #25344E; -fx-border-radius: 8;"
            val labelCol = VBox(2.0).apply {
                children.addAll(
                    FxLabel("Melody Guide Mode").apply {
                        style = "-fx-text-fill: #E8EDF5; -fx-font-size: 13px; -fx-font-weight: bold;"
                    },
                    FxLabel("OFF mutes melody; SOFT attenuates; FULL/AUTO plays active guide channel").apply {
                        style = "-fx-text-fill: #8F9CAE; -fx-font-size: 11px;"
                    }
                )
            }
            val spacer = Region().apply { HBox.setHgrow(this, Priority.ALWAYS) }
            children.addAll(labelCol, spacer, guideModeBar)
        }

        val (softGuideRow, softGuideSlider) = createSliderSettingRowWithControl(
            label = "Soft Guide Volume",
            min = 15.0,
            max = 65.0,
            initialValue = (currentSettings.softGuideVolume.coerceIn(0.15f, 0.65f) * 100.0),
            valueFormatter = { v -> "${v.toInt()}%" },
            accentHex = "#00F5A0"
        ) { pct ->
            if (isSyncingSettingsUi) return@createSliderSettingRowWithControl
            val vol = (pct / 100.0).toFloat().coerceIn(0.15f, 0.65f)
            midiPlayer.setSoftGuideVolume(vol)
            updateAndPersistStageSettings { it.copy(softGuideVolume = vol) }
        }

        val diffOptions = listOf("EASY", "NORMAL", "HARD")
        val diffButtons = mutableMapOf<String, FxButton>()
        val updateDiffButtons: (String) -> Unit = { selectedDiff ->
            for ((diff, btn) in diffButtons) {
                val active = (diff == selectedDiff)
                btn.style = if (active) {
                    "-fx-background-color: #2A2012; -fx-text-fill: #FFD700; -fx-font-size: 11px; -fx-font-weight: bold; -fx-border-color: #FFD700; -fx-border-radius: 6; -fx-background-radius: 6;"
                } else {
                    "-fx-background-color: #182234; -fx-text-fill: #E8EDF5; -fx-font-size: 11px; -fx-font-weight: bold; -fx-border-color: #35486A; -fx-border-radius: 6; -fx-background-radius: 6;"
                }
            }
        }
        val diffBar = HBox(8.0).apply {
            alignment = Pos.CENTER_RIGHT
            for (diff in diffOptions) {
                val btn = FxButton(diff).apply {
                    prefWidth = 74.0
                    setOnAction {
                        midiPlayer.setScoringDifficulty(diff)
                        updateAndPersistStageSettings { it.copy(scoringDifficulty = diff) }
                        updateDiffButtons(diff)
                    }
                }
                diffButtons[diff] = btn
                children.add(btn)
            }
        }
        updateDiffButtons(currentSettings.scoringDifficulty)

        val diffRow = HBox(12.0).apply {
            alignment = Pos.CENTER_LEFT
            padding = Insets(8.0, 12.0, 8.0, 12.0)
            style = "-fx-background-color: #121A2B; -fx-background-radius: 8; -fx-border-color: #25344E; -fx-border-radius: 8;"
            val labelCol = VBox(2.0).apply {
                children.addAll(
                    FxLabel("Scoring Difficulty").apply {
                        style = "-fx-text-fill: #E8EDF5; -fx-font-size: 13px; -fx-font-weight: bold;"
                    },
                    FxLabel("Adjusts pitch matching tolerance during real-time vocal scoring").apply {
                        style = "-fx-text-fill: #8F9CAE; -fx-font-size: 11px;"
                    }
                )
            }
            val spacer = Region().apply { HBox.setHgrow(this, Priority.ALWAYS) }
            children.addAll(labelCol, spacer, diffBar)
        }

        val pitchRibbonToggle = ToggleButton(if (currentSettings.isPitchGuideEnabled) "ON" else "OFF").apply {
            isSelected = currentSettings.isPitchGuideEnabled
            prefWidth = 96.0
            style = if (isSelected) {
                "-fx-background-color: #1B5E20; -fx-text-fill: #00F5A0; -fx-font-weight: bold; -fx-border-color: #00F5A0; -fx-border-radius: 6; -fx-background-radius: 6;"
            } else {
                "-fx-background-color: #182234; -fx-text-fill: #8F9CAE; -fx-font-weight: bold; -fx-border-color: #35486A; -fx-border-radius: 6; -fx-background-radius: 6;"
            }
            setOnAction {
                val enabled = isSelected
                text = if (enabled) "ON" else "OFF"
                style = if (enabled) {
                    "-fx-background-color: #1B5E20; -fx-text-fill: #00F5A0; -fx-font-weight: bold; -fx-border-color: #00F5A0; -fx-border-radius: 6; -fx-background-radius: 6;"
                } else {
                    "-fx-background-color: #182234; -fx-text-fill: #8F9CAE; -fx-font-weight: bold; -fx-border-color: #35486A; -fx-border-radius: 6; -fx-background-radius: 6;"
                }
                updateAndPersistStageSettings { it.copy(isPitchGuideEnabled = enabled) }
                SwingUtilities.invokeLater { stageWindow.renderStageFrame() }
            }
        }
        val pitchRibbonRow = HBox(12.0).apply {
            alignment = Pos.CENTER_LEFT
            padding = Insets(8.0, 12.0, 8.0, 12.0)
            style = "-fx-background-color: #121A2B; -fx-background-radius: 8; -fx-border-color: #25344E; -fx-border-radius: 8;"
            val labelCol = VBox(2.0).apply {
                children.addAll(
                    FxLabel("Live Pitch Guide Ribbon").apply {
                        style = "-fx-text-fill: #E8EDF5; -fx-font-size: 13px; -fx-font-weight: bold;"
                    },
                    FxLabel("Displays note target vs singer pitch bar on the stage window").apply {
                        style = "-fx-text-fill: #8F9CAE; -fx-font-size: 11px;"
                    }
                )
            }
            val spacer = Region().apply { HBox.setHgrow(this, Priority.ALWAYS) }
            children.addAll(labelCol, spacer, pitchRibbonToggle)
        }

        val micLiveInit = midiPlayer.pitchScorer.micCapture.isActive || currentSettings.isMicEnabled
        val micMonitorToggle = ToggleButton(if (micLiveInit) "LIVE" else "OFF").apply {
            isSelected = micLiveInit
            prefWidth = 96.0
            style = if (isSelected) {
                "-fx-background-color: #1B5E20; -fx-text-fill: #00F5A0; -fx-font-weight: bold; -fx-border-color: #00F5A0; -fx-border-radius: 6; -fx-background-radius: 6;"
            } else {
                "-fx-background-color: #182234; -fx-text-fill: #8F9CAE; -fx-font-weight: bold; -fx-border-color: #35486A; -fx-border-radius: 6; -fx-background-radius: 6;"
            }
            setOnAction {
                val wantOn = isSelected
                val actualOn = if (wantOn) {
                    midiPlayer.pitchScorer.start()
                } else {
                    midiPlayer.pitchScorer.stop()
                    false
                }
                isSelected = actualOn
                text = if (actualOn) "LIVE" else "OFF"
                style = if (actualOn) {
                    "-fx-background-color: #1B5E20; -fx-text-fill: #00F5A0; -fx-font-weight: bold; -fx-border-color: #00F5A0; -fx-border-radius: 6; -fx-background-radius: 6;"
                } else {
                    "-fx-background-color: #182234; -fx-text-fill: #8F9CAE; -fx-font-weight: bold; -fx-border-color: #35486A; -fx-border-radius: 6; -fx-background-radius: 6;"
                }
                updateAndPersistStageSettings { it.copy(isMicEnabled = actualOn) }
                SwingUtilities.invokeLater {
                    btnMic.text = if (actualOn) "Mic: LIVE" else "Mic: OFF"
                    btnMic.foreground = if (actualOn) Color(0x00, 0xF5, 0xA0) else Color(0xCF, 0xD8, 0xDC)
                    updateStatusFooter()
                }
            }
        }
        val micMonitorRow = HBox(12.0).apply {
            alignment = Pos.CENTER_LEFT
            padding = Insets(8.0, 12.0, 8.0, 12.0)
            style = "-fx-background-color: #121A2B; -fx-background-radius: 8; -fx-border-color: #25344E; -fx-border-radius: 8;"
            val labelCol = VBox(2.0).apply {
                children.addAll(
                    FxLabel("Microphone Input Capture").apply {
                        style = "-fx-text-fill: #E8EDF5; -fx-font-size: 13px; -fx-font-weight: bold;"
                    },
                    FxLabel("Captures live vocal input for pitch scoring and vocal auto-ducking").apply {
                        style = "-fx-text-fill: #8F9CAE; -fx-font-size: 11px;"
                    }
                )
            }
            val spacer = Region().apply { HBox.setHgrow(this, Priority.ALWAYS) }
            children.addAll(labelCol, spacer, micMonitorToggle)
        }

        vocalScoringCard.children.addAll(guideModeRow, softGuideRow, diffRow, pitchRibbonRow, micMonitorRow)

        rootContainer.children.addAll(
            qrRemoteCard,
            displayBgvCard,
            mixerCard,
            vocalScoringCard,
            vocalFxCard,
            recorderCard,
            soundFontCard,
            synthEngineCard,
            stageLyricsCard,
            partyBattleCard
        )

        val scrollPane = ScrollPane(rootContainer).apply {
            isFitToWidth = true
            hbarPolicy = ScrollPane.ScrollBarPolicy.NEVER
            vbarPolicy = ScrollPane.ScrollBarPolicy.AS_NEEDED
            style = "-fx-background: #080B12; -fx-background-color: #080B12; -fx-border-color: transparent;"
        }

        refreshJavaFxSettingsUi = { updated ->
            Platform.runLater {
                isSyncingSettingsUi = true
                try {
                    bgvActiveNameLabel.text = "Active Video: ${stageWindow.currentBgvName}"
                    styleSyncToggle(bgvToggle, updated.isBgvEnabled)
                    bgvDimmerSlider.value = (updated.bgvDimmerLevel.coerceIn(0f, 0.80f) * 100.0)
                    styleSyncToggle(stage10FtToggle, updated.is10FootStageModeEnabled)
                    styleSyncToggle(scrimToggle, updated.isLyricScrimEnabled)

                    masterSlider.value = (updated.masterVolume.coerceIn(0f, 1.5f) * 100.0)
                    guideSlider.value = (updated.guideMelodyVolume.coerceIn(0f, 1.0f) * 100.0)
                    reverbSlider.value = (updated.midiReverbLevel.coerceIn(0f, 1.0f) * 100.0)
                    bassSlider.value = updated.bassBoostDb.coerceIn(0f, 12f).toDouble()
                    styleSyncToggle(duckingToggle, updated.isVocalDuckingEnabled)

                    updateGuideModeButtons(updated.melodyGuideMode)
                    softGuideSlider.value = (updated.softGuideVolume.coerceIn(0.15f, 0.65f) * 100.0)
                    updateDiffButtons(updated.scoringDifficulty)
                    styleSyncToggle(pitchRibbonToggle, updated.isPitchGuideEnabled)
                    val micActive = midiPlayer.pitchScorer.micCapture.isActive || updated.isMicEnabled
                    styleSyncToggle(micMonitorToggle, micActive, onLabel = "LIVE", offLabel = "OFF")

                    styleSyncToggle(micMonitorPlaybackToggle, updated.isMicMonitorEnabled, activeBgHex = "#12263A", activeFgHex = "#00F5FF")
                    micVolSlider.value = (updated.micVolume.coerceIn(0f, 1.5f) * 100.0)
                    echoSlider.value = (updated.echoLevel.coerceIn(0f, 1.0f) * 100.0)
                    updateVocalPresetButtons(updated.resolvedVocalPreset)
                    styleSyncToggle(noiseGateToggle, updated.isNoiseGateEnabled)
                    styleSyncToggle(keypadVoiceToggle, updated.isKeypadVoiceEnabled, activeBgHex = "#2A2012", activeFgHex = "#FFD700")
                    refreshRecorderSection()

                    refreshSoundFontSection()
                    updatePolyButtons(updated.maxPolyphony.coerceIn(32, 256))
                    refreshTelemetry()

                    updatePresetButtons(updated.resolvedStylePreset)
                    fontSizeSlider.value = updated.lyricFontScale.coerceIn(0.75f, 1.75f).toDouble()
                    outlineGlowSlider.value = updated.lyricOutlineGlowIntensity.coerceIn(0.0f, 2.0f).toDouble()
                    styleSyncToggle(countdownToggle, updated.isCountdownEnabled)

                    styleSyncToggle(duetBattleToggle, updated.isDuetBattleEnabled, activeBgHex = "#3A151B", activeFgHex = "#FF8A80")
                    if (!p1NameField.isFocused) p1NameField.text = updated.duetPlayer1Name
                    if (!p2NameField.isFocused) p2NameField.text = updated.duetPlayer2Name
                    if (!adminPassField.isFocused) adminPassField.text = updated.remoteAdminPassword

                    styleSyncToggle(coinModeToggle, updated.isCoinMode, onLabel = "COIN MODE", offLabel = "FREEPLAY", activeBgHex = "#2A2012", activeFgHex = "#FFD700")
                    coinCreditsLabel.text = "Credits: ${midiPlayer.playbackState.value.coinCredits}"
                } finally {
                    isSyncingSettingsUi = false
                }
            }
        }

        jfxPanel.scene = Scene(scrollPane, FxColor.web("#080B12"))
    }

    private fun createSettingsSectionCard(
        title: String,
        accentHex: String,
        icon: javafx.scene.Node
    ): VBox {
        val header = HBox(8.0).apply {
            alignment = Pos.CENTER_LEFT
            children.addAll(
                icon,
                FxLabel(title).apply {
                    style = "-fx-text-fill: $accentHex; -fx-font-size: 13px; -fx-font-weight: bold;"
                }
            )
        }
        return VBox(10.0).apply {
            padding = Insets(14.0, 16.0, 14.0, 16.0)
            style = "-fx-background-color: #0F1522; -fx-background-radius: 12; -fx-border-color: #23334E; -fx-border-radius: 12; -fx-border-width: 1.5;"
            children.add(header)
        }
    }

    private fun createSliderSettingRowWithControl(
        label: String,
        min: Double,
        max: Double,
        initialValue: Double,
        valueFormatter: (Double) -> String,
        accentHex: String,
        onValueChanged: (Double) -> Unit
    ): Pair<VBox, Slider> {
        val clampedInit = initialValue.coerceIn(min, max)
        val titleLbl = FxLabel(label).apply {
            style = "-fx-text-fill: #E8EDF5; -fx-font-size: 13px; -fx-font-weight: bold;"
        }
        val valueLbl = FxLabel(valueFormatter(clampedInit)).apply {
            style = "-fx-text-fill: $accentHex; -fx-font-size: 13px; -fx-font-weight: bold;"
        }
        val topRow = HBox(8.0).apply {
            alignment = Pos.CENTER_LEFT
            val spacer = Region().apply { HBox.setHgrow(this, Priority.ALWAYS) }
            children.addAll(titleLbl, spacer, valueLbl)
        }
        val slider = Slider(min, max, clampedInit).apply {
            isShowTickLabels = false
            isShowTickMarks = false
            style = "-fx-control-inner-background: #1A2438; -fx-accent: $accentHex;"
            valueProperty().addListener { _, _, newVal ->
                val v = newVal.toDouble()
                valueLbl.text = valueFormatter(v)
                onValueChanged(v)
            }
        }
        val box = VBox(6.0).apply {
            padding = Insets(8.0, 12.0, 8.0, 12.0)
            style = "-fx-background-color: #121A2B; -fx-background-radius: 8; -fx-border-color: #25344E; -fx-border-radius: 8;"
            children.addAll(topRow, slider)
        }
        return box to slider
    }

    private fun generateQrFxImage(url: String, sizePx: Int = 156): WritableImage? {
        return try {
            val hints = EnumMap<EncodeHintType, Any>(EncodeHintType::class.java)
            hints[EncodeHintType.MARGIN] = 1
            val matrix = QRCodeWriter().encode(url, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val img = WritableImage(matrix.width, matrix.height)
            val pw = img.pixelWriter
            val black = FxColor.BLACK
            val white = FxColor.WHITE
            for (y in 0 until matrix.height) {
                for (x in 0 until matrix.width) {
                    pw.setColor(x, y, if (matrix.get(x, y)) black else white)
                }
            }
            img
        } catch (_: Exception) {
            null
        }
    }

    private fun launchStageWindow() {
        stageWindow.toggleFullScreen()
        stageWindow.isVisible = true
        stageWindow.toFront()
    }

    private fun showMicDeviceMenu(invoker: Component, x: Int, y: Int) {
        val popup = JPopupMenu()
        val defaultItem = JMenuItem("Default System Microphone")
        defaultItem.addActionListener {
            val ok = midiPlayer.pitchScorer.start(-1)
            btnMic.text = if (ok) "Mic: LIVE" else "Mic: ERR"
            btnMic.foreground = if (ok) Color(0x00, 0xF5, 0xA0) else Color(0xE5, 0x39, 0x35)
            updateStatusFooter()
        }
        popup.add(defaultItem)
        popup.addSeparator()

        val devices = midiPlayer.pitchScorer.micCapture.getAvailableMicrophones()
        if (devices.isEmpty()) {
            val emptyItem = JMenuItem("No input devices detected")
            emptyItem.isEnabled = false
            popup.add(emptyItem)
        } else {
            for (dev in devices) {
                val item = JMenuItem(dev.name)
                item.addActionListener {
                    val ok = midiPlayer.pitchScorer.start(dev.index)
                    btnMic.text = if (ok) "Mic: ${dev.name.take(12)}" else "Mic: ERR"
                    btnMic.foreground = if (ok) Color(0x00, 0xF5, 0xA0) else Color(0xE5, 0x39, 0x35)
                    updateStatusFooter()
                }
                popup.add(item)
            }
        }
        popup.show(invoker, x, y)
    }

    private fun getScreenRouteButtonText(): String {
        val count = DesktopDisplayManager.screenCount
        return if (count > 1) {
            "Stage View (Screen 2)"
        } else {
            "Stage View (F11)"
        }
    }

    private fun updateStatusFooter() {
        val micStatus = if (midiPlayer.pitchScorer.micCapture.isActive) "Mic: Live" else "Mic: Off"
        val sfName = midiPlayer.activeSoundFontName
        val sfStatus = if (midiPlayer.isSoundFontActive) {
            "SoundFont: $sfName (${midiPlayer.activeInstrumentCount} inst)"
        } else {
            val candidate = repository.findSoundFontFile()
            if (candidate != null) "SoundFont: ${candidate.name} (Not Loaded)" else "SoundFont: None"
        }
        val winStatus = if (midiPlayer.isWindowsSynthActive) "Windows GS Synth: Active" else "Windows Audio: Active"
        btnSoundFont.foreground = if (midiPlayer.isSoundFontActive || midiPlayer.isWindowsSynthActive) Color(0x00, 0xF5, 0xA0) else Color(0xFF, 0xD7, 0x00)
        statusFooter.text = "Library: ${repository.totalSongCount} songs  |  $micStatus  |  $sfStatus  |  $winStatus  |  F11 for Stage View"
    }

    private fun showSoundFontDialog() {
        val isActive = midiPlayer.isSoundFontActive
        val sfName = midiPlayer.activeSoundFontName ?: "None (Using Default GM Synth)"
        val count = midiPlayer.activeInstrumentCount
        val sfFile = repository.findSoundFontFile()
        val appDir = com.example.midikaraokeplayer.desktop.DesktopAppDirectoryResolver.resolveAppRootDir()
        val activeBase = repository.activeBosSingDirectory ?: File(appDir, "Assets")
        val resolvedSfDir = when {
            File(activeBase, "SoundFonts").exists() -> File(activeBase, "SoundFonts")
            File(activeBase, "Assets/SoundFonts").exists() -> File(activeBase, "Assets/SoundFonts")
            File(appDir, "Assets/SoundFonts").exists() -> File(appDir, "Assets/SoundFonts")
            else -> File(activeBase, "SoundFonts")
        }

        val msg = """
            BosSingKaraokePC Dual Audio & SoundFont Status:
            - SoundFont Engine: ${if (isActive) "ACTIVE ($sfName - $count instruments) [OK]" else "INACTIVE [OFF]"}
            - Windows Native MIDI Synth: ${if (midiPlayer.isWindowsSynthActive) "CONNECTED (Microsoft GS Wavetable) [OK]" else "STANDBY"}
            - Discovered SoundFont: ${sfFile?.absolutePath ?: "None found in ${resolvedSfDir.absolutePath}"}
            - Audio Output: Dual-piped to Windows Speakers, HDMI TV & Bluetooth Headphones

            Select an action:
        """.trimIndent()

        val options = arrayOf("Select Custom SoundFont File", "Restore Default GM Synth", "Cancel")
        val choice = JOptionPane.showOptionDialog(
            this,
            msg,
            "SoundFont Configuration - BosSingKaraokePC",
            JOptionPane.DEFAULT_OPTION,
            JOptionPane.INFORMATION_MESSAGE,
            null,
            options,
            options[0]
        )

        when (choice) {
            0 -> {
                val chooser = JFileChooser(resolvedSfDir)
                chooser.dialogTitle = "Select SoundFont (.sf2, .sf3) for BosSingKaraokePC"
                chooser.fileFilter = javax.swing.filechooser.FileNameExtensionFilter("SoundFont Files (*.sf2, *.sf3)", "sf2", "sf3")
                val res = chooser.showOpenDialog(this)
                if (res == JFileChooser.APPROVE_OPTION) {
                    val targetSf = chooser.selectedFile
                    if (targetSf != null && targetSf.exists()) {
                        btnSoundFont.text = "Loading SF2..."
                        btnSoundFont.isEnabled = false
                        midiPlayer.loadSoundFontAsync(targetSf) { ok ->
                            SwingUtilities.invokeLater {
                                btnSoundFont.text = "SoundFont"
                                btnSoundFont.isEnabled = true
                                if (ok) {
                                    updateStatusFooter()
                                    JOptionPane.showMessageDialog(
                                        this,
                                        "SoundFont Loaded Successfully!\nName: ${targetSf.name}\nSize: ${targetSf.length() / 1024 / 1024} MB",
                                        "SoundFont Loaded",
                                        JOptionPane.INFORMATION_MESSAGE
                                    )
                                } else {
                                    JOptionPane.showMessageDialog(
                                        this,
                                        "Could not load SoundFont: ${targetSf.name}",
                                        "Error",
                                        JOptionPane.ERROR_MESSAGE
                                    )
                                }
                            }
                        }
                    }
                }
            }
            1 -> {
                midiPlayer.resetToDefaultSoundFont()
                updateStatusFooter()
            }
        }
    }

    private fun setupKeyboardInterception() {
        val glass = glassPane as JPanel
        glass.isVisible = true
        glass.isOpaque = false

        glass.addKeyListener(object : KeyAdapter() {
            override fun keyPressed(e: KeyEvent) {
                val code = e.keyCode

                if (code == KeyEvent.VK_F11) {
                    launchStageWindow()
                    return
                }

                if (searchField.hasFocus()) {
                    if (code == KeyEvent.VK_ESCAPE) {
                        dialDisplay.requestFocusInWindow()
                    }
                    return
                }

                when (code) {
                    in KeyEvent.VK_0..KeyEvent.VK_9 -> appendDialDigit(('0' + (code - KeyEvent.VK_0)))
                    in KeyEvent.VK_NUMPAD0..KeyEvent.VK_NUMPAD9 -> appendDialDigit(('0' + (code - KeyEvent.VK_NUMPAD0)))
                    KeyEvent.VK_BACK_SPACE, KeyEvent.VK_ESCAPE -> clearDialBuffer()
                    KeyEvent.VK_ENTER -> commitDialedSong()
                    KeyEvent.VK_SPACE -> {
                        val st = midiPlayer.playbackState.value
                        if (st.isPlaying) midiPlayer.pause() else midiPlayer.resume()
                    }
                    KeyEvent.VK_ADD, KeyEvent.VK_EQUALS -> midiPlayer.setKey(midiPlayer.playbackState.value.currentKey + 1)
                    KeyEvent.VK_SUBTRACT, KeyEvent.VK_MINUS -> midiPlayer.setKey(midiPlayer.playbackState.value.currentKey - 1)
                    KeyEvent.VK_M -> midiPlayer.toggleMelodyMute()
                    KeyEvent.VK_C -> midiPlayer.insertCoin(1)
                }
            }
        })
    }

    private fun appendDialDigit(ch: Char) {
        if (dialBuffer.length < 6) {
            dialBuffer += ch
            midiPlayer.playDigitVoice(ch)
            updateDialDisplay()
        }
    }

    private fun clearDialBuffer() {
        dialBuffer = ""
        updateDialDisplay()
    }

    private fun updateDialDisplay() {
        dialDisplay.text = dialBuffer.padStart(6, '0')
        val num = dialBuffer.toIntOrNull()
        if (num != null && num > 0) {
            val song = repository.findSongByNumber(num)
            if (song != null) {
                dialPreview.text = "${song.title} - ${song.artist}"
                dialPreview.foreground = Color(0x00, 0xF5, 0xA0)
            } else {
                dialPreview.text = "Song #$num not found in library"
                dialPreview.foreground = Color(0xFF, 0x8A, 0x80)
            }
        } else {
            dialPreview.text = "Enter 6-digit song number"
            dialPreview.foreground = Color(0xFF, 0xD7, 0x00)
        }
    }

    private fun commitDialedSong() {
        val num = dialBuffer.toIntOrNull() ?: return
        val song = repository.findSongByNumber(num) ?: return
        clearDialBuffer()
        playOrReserveSongFromList(song)
    }

    private fun playOrReserveSongFromList(song: DesktopSongItem) {
        playbackExecutor.execute {
            val bytes = repository.extractMidiBytes(song)
            if (bytes == null || !DesktopBlobSongLibraryRepository.isValidMidiHeader(bytes)) return@execute
            if (!midiPlayer.consumeCreditIfRequired()) return@execute
            synchronized(server.reservationQueue) {
                server.reservationQueue.add(
                    com.example.midikaraokeplayer.desktop.model.QueuedSong(
                        index = server.reservationQueue.size,
                        number = song.songNumber,
                        title = song.title,
                        artist = song.artist,
                        singerName = "PC Host"
                    )
                )
            }
        }
    }

    private fun playSongDirect(song: DesktopSongItem) {
        playbackExecutor.execute {
            val bytes = repository.extractMidiBytes(song)
            if (bytes != null && DesktopBlobSongLibraryRepository.isValidMidiHeader(bytes)) {
                midiPlayer.playMidi(bytes, song)
            }
        }
    }

    private fun performSearch(query: String) {
        searchResults.clear()
        songListModel.clear()
        val songs = repository.searchSongs(query, 50)
        searchResults.addAll(songs)
        for (s in songs) {
            songListModel.addElement("#${s.songNumber.toString().padStart(6, '0')}  ${s.title}  -  ${s.artist}")
        }
    }

    private fun startSyncTimer() {
        Timer(200) {
            val state = midiPlayer.playbackState.value
            val song = state.currentSong
            if (song != null && state.isPlaying) {
                nowPlayingLabel.text = "PLAYING: ${song.title} - ${song.artist}"
                nowPlayingLabel.foreground = Color(0x00, 0xF5, 0xA0)

                val line = state.activeLine?.text
                if (!line.isNullOrEmpty()) {
                    teleprompterLabel.text = "MIC: $line"
                    teleprompterLabel.foreground = Color(0xFF, 0xD7, 0x00)
                } else {
                    teleprompterLabel.text = "MIC: [Instrumental / Interlude]"
                    teleprompterLabel.foreground = Color(0x8F, 0x9C, 0xAE)
                }
            } else if (song != null) {
                nowPlayingLabel.text = "PAUSED: ${song.title} - ${song.artist}"
                nowPlayingLabel.foreground = Color(0xFF, 0xD7, 0x00)
                teleprompterLabel.text = "MIC: [Paused]"
                teleprompterLabel.foreground = Color(0x8F, 0x9C, 0xAE)
            } else {
                nowPlayingLabel.text = "SELECT A SONG"
                nowPlayingLabel.foreground = Color(0xE8, 0xED, 0xF5)
                teleprompterLabel.text = "[Lyrics will sweep here as you sing]"
                teleprompterLabel.foreground = Color(0x8F, 0x9C, 0xAE)
            }

            val k = state.currentKey
            keyLabel.text = "KEY: ${if (k > 0) "+$k" else "$k"}"
            keyLabel.foreground = if (k == 0) Color(0x8F, 0x9C, 0xAE) else Color(0xFF, 0xD7, 0x00)

            val t = state.currentTempo
            val tPct = t * 2
            tempoLabel.text = "TEM: ${if (tPct > 0) "+$tPct%" else "$tPct%"}"
            tempoLabel.foreground = if (t == 0) Color(0x8F, 0x9C, 0xAE) else Color(0x00, 0xF5, 0xA0)

            val durMs = state.durationMs
            val posMs = state.currentPositionMs.coerceAtLeast(0L)
            if (durMs > 0L) {
                seekBar.value = ((posMs.toDouble() / durMs.toDouble()) * 1000.0).toInt().coerceIn(0, 1000)
                timeLabel.text = "${formatMmSs(posMs)} / ${formatMmSs(durMs)}"
            } else {
                seekBar.value = 0
                timeLabel.text = "00:00 / 00:00"
            }

            if (state.isMuted) {
                btnMuteDeck.text = "MUTED"
                btnMuteDeck.background = Color(0x80, 0x1A, 0x1A)
                btnMuteDeck.foreground = Color(0xFF, 0x8A, 0x80)
            } else {
                btnMuteDeck.text = "MUTE"
                btnMuteDeck.background = Color(0x16, 0x1D, 0x2E)
                btnMuteDeck.foreground = Color(0x00, 0xBF, 0xFF)
            }

            val volPct = (state.volume.coerceIn(0f, 1.5f) * 100f).toInt()
            if (!volumeSliderDeck.valueIsAdjusting && volumeSliderDeck.value != volPct) {
                isUpdatingDeckSlider = true
                volumeSliderDeck.value = volPct
                isUpdatingDeckSlider = false
            }
            volumePctDeck.text = if (state.isMuted) "MUTE" else "$volPct%"

            val guideMode = midiPlayer.melodyGuideMode
            btnMelody.text = "Guide: $guideMode"
            btnMelody.foreground = if (guideMode == "OFF") Color(0xFF, 0x98, 0x00) else Color(0x00, 0xF5, 0xA0)

            if (state.isCoinMode) {
                btnCoinMode.text = "Credits: ${state.coinCredits}"
                btnCoinMode.foreground = if (state.coinCredits > 0) Color(0xFF, 0xD7, 0x00) else Color(0xE5, 0x39, 0x35)
            } else {
                btnCoinMode.text = "Freeplay"
                btnCoinMode.foreground = Color(0x00, 0xBF, 0xFF)
            }

            serverUrlLabel.text = if (server.isRunning.get()) {
                "Web Remote: ${server.serverUrl} (Guests: ${server.getConnectedGuestCount()})"
            } else {
                "Web Remote: STOPPED (Enable in SETTINGS)"
            }
        }.start()
    }

    private fun formatMmSs(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val min = totalSec / 60L
        val sec = totalSec % 60L
        return String.format(Locale.US, "%02d:%02d", min, sec)
    }

    override fun dispose() {
        playbackExecutor.shutdownNow()
        stageWindow.dispose()
        super.dispose()
    }
}
