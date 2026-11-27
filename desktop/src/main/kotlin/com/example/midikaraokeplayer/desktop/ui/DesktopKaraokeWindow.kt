package com.example.midikaraokeplayer.desktop.ui

import com.example.midikaraokeplayer.desktop.library.DesktopBlobSongLibraryRepository
import com.example.midikaraokeplayer.desktop.model.DesktopSongItem
import com.example.midikaraokeplayer.desktop.player.DesktopMidiPlayer
import com.example.midikaraokeplayer.desktop.server.DesktopKaraokeHttpServer
import java.awt.*
import java.awt.event.KeyAdapter
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.io.File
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
) : JFrame("BosSingKaraokePC — Host Edition") {

    private val dialDisplay = JLabel("000000", SwingConstants.CENTER)
    private val dialPreview = JLabel("Enter 6-digit song number", SwingConstants.CENTER)
    private val nowPlayingLabel = JLabel("SELECT A SONG", SwingConstants.CENTER)
    private val teleprompterLabel = JLabel("🎤 [Lyrics will sweep here as you sing]", SwingConstants.CENTER)
    private val nowArtistLabel = JLabel("Host Standby", SwingConstants.CENTER)
    private val keyLabel = JLabel("KEY: 0", SwingConstants.CENTER)
    private val tempoLabel = JLabel("TEM: 0", SwingConstants.CENTER)
    private val serverUrlLabel = JLabel("📱 Web Remote: ${server.serverUrl}", SwingConstants.CENTER)
    private val searchField = JTextField()
    private val songListModel = DefaultListModel<String>()
    private val songList = JList(songListModel)

    private val statusFooter = JLabel("", SwingConstants.LEFT)
    private val btnSoundFont = JButton("🎹 SoundFont")
    private val btnMic = JButton("🎤 Mic: LIVE")
    private val btnMelody = JButton("🎵 Guide: ON")
    private val btnCoinMode = JButton("🪙 Freeplay")
    private val btnAddCoin = JButton("🪙 +Coin (C)")

    private val searchResults = mutableListOf<DesktopSongItem>()
    private var dialBuffer = ""
    private val playbackExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "BosSing-HostPlayback").apply { isDaemon = true }
    }

    val stageWindow = DesktopStageWindow(repository, midiPlayer, server)

    init {
        defaultCloseOperation = EXIT_ON_CLOSE
        setSize(960, 740)
        minimumSize = Dimension(820, 600)
        setLocationRelativeTo(null)
        contentPane.background = Color(0x08, 0x0B, 0x12)
        layout = BorderLayout(10, 10)

        // Ensure SoundFont is loaded into MidiPlayer if not already active
        if (!midiPlayer.isSoundFontActive) {
            val sf = repository.findSoundFontFile()
            if (sf != null) {
                midiPlayer.loadSoundFont(sf)
            }
        }

        // Auto-start microphone input for real-time vocal scoring
        try {
            midiPlayer.pitchScorer.start(-1)
        } catch (_: Exception) {}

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

        initQueueAutoAdvance()
        initViews()
        initKeyListeners()
        startSyncTimer()

        // Display the Stage View (Singing Screen) automatically
        SwingUtilities.invokeLater {
            stageWindow.isVisible = true
            stageWindow.toFront()
        }
    }

    private fun initQueueAutoAdvance() {
        midiPlayer.onSongFinished = {
            if (!playbackExecutor.isShutdown) {
                playbackExecutor.execute {
                    val next = synchronized(server.reservationQueue) {
                        if (server.reservationQueue.isNotEmpty()) {
                            server.reservationQueue.removeAt(0)
                        } else {
                            null
                        }
                    }
                    if (next != null) {
                        val song = repository.findSongByNumber(next.number)
                        if (song != null) {
                            val bytes = repository.extractMidiBytes(song)
                            if (bytes != null && DesktopBlobSongLibraryRepository.isValidMidiHeader(bytes)) {
                                if (midiPlayer.playMidi(bytes, song)) {
                                    showStageWindow()
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun initViews() {
        val rootPanel = JPanel(BorderLayout(12, 12))
        rootPanel.background = Color(0x08, 0x0B, 0x12)
        rootPanel.border = EmptyBorder(14, 14, 14, 14)

        // TOP HEADER PANEL: Title, Now Playing, Live Teleprompter, and Web Remote URL
        val headerPanel = JPanel(GridLayout(4, 1, 3, 3))
        headerPanel.background = Color(0x0E, 0x13, 0x20)
        headerPanel.border = LineBorder(Color(0x00, 0xBF, 0xFF), 2, true)

        val titleLabel = JLabel("🎤 BOS-SING KARAOKE PLAYER (PC EDITION)", SwingConstants.CENTER)
        titleLabel.foreground = Color(0x00, 0xBF, 0xFF)
        titleLabel.font = Font("Segoe UI", Font.BOLD, 17)

        nowPlayingLabel.foreground = Color(0xE8, 0xED, 0xF5)
        nowPlayingLabel.font = Font("Segoe UI", Font.BOLD, 15)

        teleprompterLabel.foreground = Color(0xFF, 0xD7, 0x00)
        teleprompterLabel.font = Font("Segoe UI", Font.BOLD, 14)

        serverUrlLabel.foreground = Color(0x00, 0xF5, 0xA0)
        serverUrlLabel.font = Font("Segoe UI", Font.BOLD, 13)

        headerPanel.add(titleLabel)
        headerPanel.add(nowPlayingLabel)
        headerPanel.add(teleprompterLabel)
        headerPanel.add(serverUrlLabel)
        rootPanel.add(headerPanel, BorderLayout.NORTH)

        // CENTER PANEL: Left (Keypad Deck & Transport) + Right (Search & Songbook)
        val centerSplit = JPanel(GridLayout(1, 2, 14, 14))
        centerSplit.background = Color(0x08, 0x0B, 0x12)

        // LEFT: Keypad Deck
        val deckPanel = JPanel(BorderLayout(8, 8))
        deckPanel.background = Color(0x0E, 0x13, 0x20)
        deckPanel.border = LineBorder(Color(0x23, 0x30, 0x4A), 1, true)

        val dialPanel = JPanel(GridLayout(2, 1, 2, 2))
        dialPanel.background = Color(0x07, 0x0B, 0x14)
        dialPanel.border = EmptyBorder(8, 8, 8, 8)

        dialDisplay.foreground = Color(0x00, 0xF5, 0xA0)
        dialDisplay.font = Font("Courier New", Font.BOLD, 28)

        dialPreview.foreground = Color(0x8F, 0x9C, 0xAE)
        dialPreview.font = Font("Segoe UI", Font.PLAIN, 12)

        dialPanel.add(dialDisplay)
        dialPanel.add(dialPreview)
        deckPanel.add(dialPanel, BorderLayout.NORTH)

        // 4x4 Numeric Pad
        val gridPanel = JPanel(GridLayout(4, 4, 6, 6))
        gridPanel.background = Color(0x0E, 0x13, 0x20)
        gridPanel.border = EmptyBorder(8, 8, 8, 8)

        val btnLabels = arrayOf(
            "1", "2", "3", "REC",
            "4", "5", "6", "RSV",
            "7", "8", "9", "PLAY",
            "RSV", "0", "DEL", "STOP"
        )

        for (lbl in btnLabels) {
            val btn = JButton(lbl)
            btn.font = Font("Segoe UI", Font.BOLD, 15)
            btn.isFocusable = false
            btn.isFocusPainted = false

            when (lbl) {
                "PLAY" -> {
                    btn.background = Color(0x00, 0xBF, 0xFF)
                    btn.foreground = Color(0x08, 0x0B, 0x12)
                    btn.addActionListener { handlePlayPause() }
                }
                "STOP" -> {
                    btn.background = Color(0xE5, 0x39, 0x35)
                    btn.foreground = Color.WHITE
                    btn.addActionListener { midiPlayer.stop() }
                }
                "RSV" -> {
                    btn.background = Color(0x00, 0xF5, 0xA0)
                    btn.foreground = Color(0x08, 0x0B, 0x12)
                    btn.addActionListener { commitReserve() }
                }
                "DEL" -> {
                    btn.background = Color(0x45, 0x5A, 0x64)
                    btn.foreground = Color.WHITE
                    btn.addActionListener { deleteDigit() }
                }
                else -> {
                    btn.background = Color(0x16, 0x1D, 0x2E)
                    btn.foreground = Color.WHITE
                    btn.addActionListener { pressDigit(lbl) }
                }
            }
            gridPanel.add(btn)
        }
        deckPanel.add(gridPanel, BorderLayout.CENTER)
        centerSplit.add(deckPanel)

        // RIGHT: Search Catalog
        val catalogPanel = JPanel(BorderLayout(6, 6))
        catalogPanel.background = Color(0x0E, 0x13, 0x20)
        catalogPanel.border = LineBorder(Color(0x23, 0x30, 0x4A), 1, true)

        searchField.background = Color(0x08, 0x0B, 0x12)
        searchField.foreground = Color.WHITE
        searchField.caretColor = Color(0x00, 0xF5, 0xA0)
        searchField.border = LineBorder(Color(0x00, 0xBF, 0xFF), 1)
        searchField.font = Font("Segoe UI", Font.PLAIN, 14)
        searchField.toolTipText = "Search by song title, artist, or number..."

        searchField.addKeyListener(object : KeyAdapter() {
            override fun keyReleased(e: KeyEvent) {
                performSearch(searchField.text)
            }
        })

        songList.background = Color(0x08, 0x0B, 0x12)
        songList.foreground = Color(0xE8, 0xED, 0xF5)
        songList.selectionBackground = Color(0x00, 0xBF, 0xFF)
        songList.selectionForeground = Color(0x08, 0x0B, 0x12)
        songList.font = Font("Segoe UI", Font.PLAIN, 13)

        songList.addListSelectionListener {
            val idx = songList.selectedIndex
            if (idx in searchResults.indices) {
                val song = searchResults[idx]
                dialBuffer = song.songNumber.toString()
                updateDialDisplay()
            }
        }

        songList.addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                if (e.clickCount == 2) {
                    val idx = songList.selectedIndex
                    if (idx in searchResults.indices) {
                        playSong(searchResults[idx])
                    }
                }
            }
        })

        val scrollPane = JScrollPane(songList)
        scrollPane.border = EmptyBorder(0, 0, 0, 0)

        val topSearchBox = JPanel(BorderLayout(4, 4))
        topSearchBox.background = Color(0x0E, 0x13, 0x20)
        topSearchBox.add(searchField, BorderLayout.CENTER)

        val toolbar = JPanel(FlowLayout(FlowLayout.RIGHT, 6, 0))
        toolbar.background = Color(0x0E, 0x13, 0x20)

        val btnStage = JButton(getScreenRouteButtonText())
        btnStage.background = Color(0x00, 0xBF, 0xFF)
        btnStage.foreground = Color(0x08, 0x0B, 0x12)
        btnStage.isFocusable = false
        btnStage.isFocusPainted = false
        btnStage.font = Font("Segoe UI", Font.BOLD, 12)
        btnStage.toolTipText = "Toggle Stage Screen between TV (Screen 2) and Host Screen (Screen 1)"
        btnStage.addActionListener {
            stageWindow.isVisible = true
            stageWindow.toggleScreenRoute()
            btnStage.text = getScreenRouteButtonText()
            stageWindow.toFront()
            stageWindow.requestFocus()
        }

        val activeDir = repository.activeBosSingDirectory ?: repository.resolveBosSingDirectory()
        val btnOpenBosSing = JButton("📂 Master Assets Folder")
        btnOpenBosSing.background = Color(0x16, 0x1D, 0x2E)
        btnOpenBosSing.foreground = Color(0xFF, 0xD7, 0x00)
        btnOpenBosSing.isFocusable = false
        btnOpenBosSing.isFocusPainted = false
        btnOpenBosSing.font = Font("Segoe UI", Font.BOLD, 12)
        btnOpenBosSing.toolTipText = "Open BosSing Assets master folder in Windows Explorer"
        btnOpenBosSing.addActionListener {
            try { Desktop.getDesktop().open(activeDir) } catch (_: Exception) {}
        }

        val btnOpenFolder = JButton("📁 Songs Folder")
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

        val btnRefresh = JButton("🔄 Refresh")
        btnRefresh.background = Color(0x16, 0x1D, 0x2E)
        btnRefresh.foreground = Color(0x00, 0xBF, 0xFF)
        btnRefresh.isFocusable = false
        btnRefresh.isFocusPainted = false
        btnRefresh.font = Font("Segoe UI", Font.BOLD, 12)
        btnRefresh.toolTipText = "Rescan ${activeAssetsDir.absolutePath} for songs and SoundFonts"
        btnRefresh.addActionListener {
            repository.initialize()
            if (!midiPlayer.isSoundFontActive) {
                repository.findSoundFontFile()?.let { midiPlayer.loadSoundFont(it) }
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

        val btnSwitchBgv = JButton("🎥 BGV: ${stageWindow.currentBgvName}")
        btnSwitchBgv.background = Color(0x16, 0x1D, 0x2E)
        btnSwitchBgv.foreground = Color(0x00, 0xBF, 0xFF)
        btnSwitchBgv.isFocusable = false
        btnSwitchBgv.isFocusPainted = false
        btnSwitchBgv.font = Font("Segoe UI", Font.BOLD, 12)
        btnSwitchBgv.toolTipText = "Switch background video (Falls, Sand, SpaceMan, Trees)"
        btnSwitchBgv.addActionListener {
            val nextName = stageWindow.nextBgvVideo()
            btnSwitchBgv.text = "🎥 BGV: $nextName"
        }

        val btnKiosk = JButton("📺 TV Kiosk")
        btnKiosk.background = Color(0x16, 0x1D, 0x2E)
        btnKiosk.foreground = Color(0xFF, 0xD7, 0x00)
        btnKiosk.isFocusable = false
        btnKiosk.isFocusPainted = false
        btnKiosk.toolTipText = "Launch Fullscreen Stage View on TV via Microsoft Edge / Chrome"
        btnKiosk.addActionListener {
            val url = "${server.serverUrl}/stage"
            val edgePath = "C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe"
            val chromePath = "C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe"
            val secondaryBounds = if (DesktopDisplayManager.hasMultipleScreens) DesktopDisplayManager.getScreenBounds(1) else null
            val posArg = if (secondaryBounds != null) "--window-position=${secondaryBounds.x},${secondaryBounds.y}" else ""

            try {
                val args = mutableListOf<String>()
                val exe = if (File(edgePath).exists()) edgePath else if (File(chromePath).exists()) chromePath else null
                if (exe != null) {
                    args.add(exe)
                    args.add("--app=$url")
                    args.add("--start-fullscreen")
                    if (posArg.isNotEmpty()) args.add(posArg)
                    ProcessBuilder(args).start()
                } else if (Desktop.isDesktopSupported()) {
                    Desktop.getDesktop().browse(java.net.URI(url))
                }
            } catch (_: Exception) {
                try { Desktop.getDesktop().browse(java.net.URI(url)) } catch (_: Exception) {}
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
                btnMic.text = "🎤 Mic: OFF"
                btnMic.foreground = Color(0xCF, 0xD8, 0xDC)
            } else {
                val ok = midiPlayer.pitchScorer.start()
                btnMic.text = if (ok) "🎤 Mic: LIVE" else "🎤 Mic: ERR"
                btnMic.foreground = if (ok) Color(0x00, 0xF5, 0xA0) else Color(0xE5, 0x39, 0x35)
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
        btnMelody.toolTipText = "Toggle Melody Guide track Mute/Solo (M)"
        btnMelody.addActionListener {
            val muted = midiPlayer.toggleMelodyMute()
            btnMelody.text = if (muted) "🎵 Guide: MUTED" else "🎵 Guide: ON"
            btnMelody.foreground = if (muted) Color(0xFF, 0x98, 0x00) else Color(0x00, 0xF5, 0xA0)
        }

        btnCoinMode.background = Color(0x16, 0x1D, 0x2E)
        btnCoinMode.foreground = Color(0x00, 0xBF, 0xFF)
        btnCoinMode.isFocusable = false
        btnCoinMode.font = Font("Segoe UI", Font.BOLD, 12)
        btnCoinMode.toolTipText = "Toggle Commercial Coin / Freeplay mode"
        btnCoinMode.addActionListener {
            val newMode = !midiPlayer.playbackState.value.isCoinMode
            midiPlayer.setCoinMode(newMode)
            btnCoinMode.text = if (newMode) "🪙 Mode: COIN" else "🪙 Freeplay"
            btnCoinMode.foreground = if (newMode) Color(0xFF, 0xD7, 0x00) else Color(0x00, 0xBF, 0xFF)
        }

        btnAddCoin.background = Color(0x16, 0x1D, 0x2E)
        btnAddCoin.foreground = Color(0xFF, 0xD7, 0x00)
        btnAddCoin.isFocusable = false
        btnAddCoin.font = Font("Segoe UI", Font.BOLD, 12)
        btnAddCoin.toolTipText = "Insert arcade coin credit (C)"
        btnAddCoin.addActionListener {
            midiPlayer.insertCoin(1)
        }

        toolbar.add(btnStage)
        toolbar.add(btnMelody)
        toolbar.add(btnCoinMode)
        toolbar.add(btnAddCoin)
        toolbar.add(btnMic)
        toolbar.add(btnSwitchBgv)
        toolbar.add(btnKiosk)
        toolbar.add(btnSoundFont)
        toolbar.add(btnOpenBosSing)
        toolbar.add(btnOpenFolder)
        toolbar.add(btnRefresh)
        topSearchBox.add(toolbar, BorderLayout.SOUTH)

        catalogPanel.add(topSearchBox, BorderLayout.NORTH)
        catalogPanel.add(scrollPane, BorderLayout.CENTER)
        centerSplit.add(catalogPanel)

        rootPanel.add(centerSplit, BorderLayout.CENTER)

        statusFooter.foreground = Color(0x8F, 0x9C, 0xAE)
        statusFooter.font = Font("Segoe UI", Font.PLAIN, 12)
        statusFooter.border = EmptyBorder(6, 4, 0, 4)
        updateStatusFooter()
        rootPanel.add(statusFooter, BorderLayout.SOUTH)

        add(rootPanel)

        performSearch("")

        // Auto-route Stage Window to TV (Screen 2) if dual monitors are detected
        stageWindow.autoRouteDualDisplay()
        stageWindow.isVisible = true
        stageWindow.toFront()
    }

    private fun showMicDeviceMenu(invoker: Component, x: Int, y: Int) {
        val popup = JPopupMenu()
        val defaultItem = JMenuItem("Default System Microphone")
        defaultItem.addActionListener {
            val ok = midiPlayer.pitchScorer.start(-1)
            btnMic.text = if (ok) "🎤 Mic: LIVE" else "🎤 Mic: ERR"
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
                    btnMic.text = if (ok) "🎤 Mic: ${dev.name.take(12)}" else "🎤 Mic: ERR"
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
            if (stageWindow.currentScreenIndex == 1) "📺 Stage: TV (Screen 2)" else "💻 Stage: Host (Screen 1)"
        } else {
            "📺 Stage View (F11)"
        }
    }

    private fun updateStatusFooter() {
        val micStatus = if (midiPlayer.pitchScorer.micCapture.isActive) "🎤 Mic: Live" else "🎤 Mic: Off"
        val sfName = midiPlayer.activeSoundFontName
        val sfStatus = if (midiPlayer.isSoundFontActive) {
            "🎹 SoundFont: $sfName (${midiPlayer.activeInstrumentCount} inst)"
        } else {
            val candidate = repository.findSoundFontFile()
            if (candidate != null) "⚠️ SoundFont: ${candidate.name} (Not Loaded)" else "⚠️ SoundFont: None"
        }
        val winStatus = if (midiPlayer.isWindowsSynthActive) "🔊 Windows GS Synth: Active" else "🔊 Windows Audio: Active"
        btnSoundFont.foreground = if (midiPlayer.isSoundFontActive || midiPlayer.isWindowsSynthActive) Color(0x00, 0xF5, 0xA0) else Color(0xFF, 0xD7, 0x00)
        statusFooter.text = "📁 Library: ${repository.totalSongCount} songs  •  $micStatus  •  $sfStatus  •  $winStatus  •  F11 for Stage View"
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
            🎹 BosSingKaraokePC Dual Audio & SoundFont Status:
            • SoundFont Engine: ${if (isActive) "ACTIVE ($sfName - $count instruments) ✅" else "INACTIVE ⚠️"}
            • Windows Native MIDI Synth: ${if (midiPlayer.isWindowsSynthActive) "CONNECTED (Microsoft GS Wavetable) ✅" else "STANDBY"}
            • Discovered SoundFont: ${sfFile?.absolutePath ?: "None found in ${resolvedSfDir.absolutePath}"}
            • Audio Output: Dual-piped to Windows Speakers, HDMI TV & Bluetooth Headphones

            Select an action:
        """.trimIndent()

        val options = arrayOf("Reload SoundFonts (${resolvedSfDir.name})", "Browse Custom .sf2...", "Close")
        val choice = JOptionPane.showOptionDialog(
            this,
            msg,
            "BosSingKaraokePC SoundFont Configuration",
            JOptionPane.DEFAULT_OPTION,
            if (isActive) JOptionPane.INFORMATION_MESSAGE else JOptionPane.WARNING_MESSAGE,
            null,
            options,
            options[0]
        )

        when (choice) {
            0 -> {
                val targetSf = repository.findSoundFontFile()
                if (targetSf != null && targetSf.exists()) {
                    val ok = midiPlayer.loadSoundFont(targetSf)
                    updateStatusFooter()
                    if (ok) {
                        JOptionPane.showMessageDialog(
                            this,
                            "✅ SoundFont Loaded Successfully!\nName: ${targetSf.name}\nSize: ${targetSf.length() / 1024 / 1024} MB\nInstruments: ${midiPlayer.activeInstrumentCount}",
                            "SoundFont Active",
                            JOptionPane.INFORMATION_MESSAGE
                        )
                    } else {
                        JOptionPane.showMessageDialog(
                            this,
                            "⚠️ Could not load SoundFont: ${targetSf.name}",
                            "Load Error",
                            JOptionPane.ERROR_MESSAGE
                        )
                    }
                } else {
                    JOptionPane.showMessageDialog(
                        this,
                        "No .sf2 SoundFont files found in ${resolvedSfDir.absolutePath}.",
                        "Notice",
                        JOptionPane.WARNING_MESSAGE
                    )
                }
            }
            1 -> {
                val chooser = JFileChooser(sfFile?.parentFile ?: resolvedSfDir)
                chooser.dialogTitle = "Select .sf2 SoundFont File"
                chooser.fileFilter = javax.swing.filechooser.FileNameExtensionFilter("SoundFont Files (*.sf2)", "sf2", "SF2")
                val res = chooser.showOpenDialog(this)
                if (res == JFileChooser.APPROVE_OPTION) {
                    val selected = chooser.selectedFile
                    val ok = midiPlayer.loadSoundFont(selected)
                    updateStatusFooter()
                    if (ok) {
                        JOptionPane.showMessageDialog(
                            this,
                            "✅ Custom SoundFont Active!\nFile: ${selected.name}\nInstruments: ${midiPlayer.activeInstrumentCount}",
                            "SoundFont Active",
                            JOptionPane.INFORMATION_MESSAGE
                        )
                    } else {
                        JOptionPane.showMessageDialog(
                            this,
                            "⚠️ Failed to load SoundFont: ${selected.name}",
                            "Load Error",
                            JOptionPane.ERROR_MESSAGE
                        )
                    }
                }
            }
        }
    }

    private fun initKeyListeners() {
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher { e ->
            if (e.id == KeyEvent.KEY_PRESSED && !searchField.hasFocus()) {
                when {
                    e.keyCode == KeyEvent.VK_F11 -> {
                        stageWindow.isVisible = true
                        stageWindow.toggleFullScreen()
                        true
                    }
                    e.keyChar in '0'..'9' -> {
                        pressDigit(e.keyChar.toString())
                        true
                    }
                    e.keyCode == KeyEvent.VK_C -> {
                        midiPlayer.insertCoin(1)
                        true
                    }
                    e.keyCode == KeyEvent.VK_M -> {
                        midiPlayer.toggleMelodyMute()
                        true
                    }
                    e.keyCode == KeyEvent.VK_OPEN_BRACKET -> {
                        midiPlayer.setTempo(midiPlayer.playbackState.value.currentTempo - 1)
                        true
                    }
                    e.keyCode == KeyEvent.VK_CLOSE_BRACKET -> {
                        midiPlayer.setTempo(midiPlayer.playbackState.value.currentTempo + 1)
                        true
                    }
                    e.keyCode == KeyEvent.VK_SPACE -> {
                        handlePlayPause()
                        true
                    }
                    e.keyCode == KeyEvent.VK_ENTER -> {
                        commitReserve()
                        true
                    }
                    e.keyCode == KeyEvent.VK_BACK_SPACE || e.keyCode == KeyEvent.VK_DELETE -> {
                        deleteDigit()
                        true
                    }
                    e.keyCode == KeyEvent.VK_EQUALS || e.keyCode == KeyEvent.VK_PLUS || e.keyCode == KeyEvent.VK_ADD -> {
                        midiPlayer.setKey(midiPlayer.playbackState.value.currentKey + 1)
                        true
                    }
                    e.keyCode == KeyEvent.VK_MINUS || e.keyCode == KeyEvent.VK_SUBTRACT -> {
                        midiPlayer.setKey(midiPlayer.playbackState.value.currentKey - 1)
                        true
                    }
                    else -> false
                }
            } else false
        }
    }

    private fun pressDigit(d: String) {
        if (dialBuffer.length < 6) {
            dialBuffer += d
            if (d.isNotEmpty() && d[0] in '0'..'9') {
                midiPlayer.scoreEngine.playDigitVoice(d[0])
            }
            updateDialDisplay()
        }
    }

    private fun deleteDigit() {
        if (dialBuffer.isNotEmpty()) {
            dialBuffer = dialBuffer.substring(0, dialBuffer.length - 1)
            updateDialDisplay()
        }
    }

    private fun updateDialDisplay() {
        if (dialBuffer.isEmpty()) {
            dialDisplay.text = "000000"
            dialPreview.text = "Enter 6-digit song number"
        } else {
            dialDisplay.text = dialBuffer.padStart(6, '0')
            val num = dialBuffer.toIntOrNull() ?: 0
            val song = repository.findSongByNumber(num)
            if (song != null) {
                dialPreview.text = "🎵 ${song.title} - ${song.artist}"
                dialPreview.foreground = Color(0x00, 0xF5, 0xA0)
            } else {
                dialPreview.text = "Song #$dialBuffer (Press RSV to queue)"
                dialPreview.foreground = Color(0xFF, 0xD7, 0x00)
            }
        }
    }

    private fun handlePlayPause() {
        val num = dialBuffer.toIntOrNull()
        if (num != null && num > 0) {
            dialBuffer = ""
            updateDialDisplay()
            if (!playbackExecutor.isShutdown) {
                playbackExecutor.execute {
                    val song = repository.findSongByNumber(num)
                    if (song != null && DesktopBlobSongLibraryRepository.isSupportedSongItem(song)) {
                        if (!midiPlayer.canPlayOrReserve()) {
                            midiPlayer.consumeCreditIfRequired()
                            return@execute
                        }
                        val bytes = repository.extractMidiBytes(song)
                        if (bytes != null && DesktopBlobSongLibraryRepository.isValidMidiHeader(bytes)) {
                            if (midiPlayer.playMidi(bytes, song)) {
                                midiPlayer.consumeCreditIfRequired()
                                showStageWindow()
                            }
                        }
                    }
                }
            }
            return
        }

        val state = midiPlayer.playbackState.value
        if (state.isPlaying) {
            midiPlayer.pause()
        } else {
            midiPlayer.resume()
            showStageWindow()
        }
    }

    fun playSong(song: DesktopSongItem) {
        dialBuffer = ""
        updateDialDisplay()
        if (playbackExecutor.isShutdown) return
        playbackExecutor.execute {
            if (!DesktopBlobSongLibraryRepository.isSupportedSongItem(song)) return@execute
            if (!midiPlayer.canPlayOrReserve()) {
                midiPlayer.consumeCreditIfRequired()
                return@execute
            }
            val bytes = repository.extractMidiBytes(song)
            if (bytes != null && DesktopBlobSongLibraryRepository.isValidMidiHeader(bytes)) {
                if (midiPlayer.playMidi(bytes, song)) {
                    midiPlayer.consumeCreditIfRequired()
                    showStageWindow()
                }
            }
        }
    }

    fun showStageWindow() {
        SwingUtilities.invokeLater {
            stageWindow.isVisible = true
            stageWindow.toFront()
            stageWindow.requestFocus()
        }
    }

    private fun commitReserve() {
        val num = dialBuffer.toIntOrNull() ?: return
        dialBuffer = ""
        updateDialDisplay()
        if (playbackExecutor.isShutdown) return
        playbackExecutor.execute {
            val song = repository.findSongByNumber(num) ?: return@execute
            if (!DesktopBlobSongLibraryRepository.isSupportedSongItem(song)) return@execute
            if (!midiPlayer.canPlayOrReserve()) {
                midiPlayer.consumeCreditIfRequired()
                return@execute
            }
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
                        singerName = "PC Host 💻"
                    )
                )
            }
        }
    }

    private fun performSearch(query: String) {
        searchResults.clear()
        songListModel.clear()
        val songs = repository.searchSongs(query, 50)
        searchResults.addAll(songs)
        for (s in songs) {
            songListModel.addElement("#${s.songNumber.toString().padStart(6, '0')}  ${s.title}  —  ${s.artist}")
        }
    }

    private fun startSyncTimer() {
        Timer(200) {
            val state = midiPlayer.playbackState.value
            val song = state.currentSong
            if (song != null && state.isPlaying) {
                nowPlayingLabel.text = "▶ ${song.title} — ${song.artist}"
                nowPlayingLabel.foreground = Color(0x00, 0xF5, 0xA0)

                val line = state.activeLine?.text
                if (!line.isNullOrEmpty()) {
                    teleprompterLabel.text = "🎤 $line"
                    teleprompterLabel.foreground = Color(0xFF, 0xD7, 0x00)
                } else {
                    teleprompterLabel.text = "🎤 [Instrumental / Interlude]"
                    teleprompterLabel.foreground = Color(0x8F, 0x9C, 0xAE)
                }
            } else if (song != null) {
                nowPlayingLabel.text = "⏸ ${song.title} — ${song.artist}"
                nowPlayingLabel.foreground = Color(0xFF, 0xD7, 0x00)
                teleprompterLabel.text = "🎤 [Paused]"
                teleprompterLabel.foreground = Color(0x8F, 0x9C, 0xAE)
            } else {
                nowPlayingLabel.text = "SELECT A SONG"
                nowPlayingLabel.foreground = Color(0xE8, 0xED, 0xF5)
                teleprompterLabel.text = "🎤 [Lyrics will sweep here as you sing]"
                teleprompterLabel.foreground = Color(0x8F, 0x9C, 0xAE)
            }

            btnMelody.text = if (state.isMelodyMuted) "🎵 Guide: MUTED" else "🎵 Guide: ON"
            btnMelody.foreground = if (state.isMelodyMuted) Color(0xFF, 0x98, 0x00) else Color(0x00, 0xF5, 0xA0)

            if (state.isCoinMode) {
                btnCoinMode.text = "🪙 Credits: ${state.coinCredits}"
                btnCoinMode.foreground = if (state.coinCredits > 0) Color(0xFF, 0xD7, 0x00) else Color(0xE5, 0x39, 0x35)
            } else {
                btnCoinMode.text = "🪙 Freeplay"
                btnCoinMode.foreground = Color(0x00, 0xBF, 0xFF)
            }
        }.start()
    }

    override fun dispose() {
        playbackExecutor.shutdownNow()
        stageWindow.dispose()
        super.dispose()
    }
}
