package com.example.midikaraokeplayer.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.midikaraokeplayer.model.MelodyGuideMode
import com.example.midikaraokeplayer.model.RustAudioBufferProfile
import com.example.midikaraokeplayer.model.RustAudioTelemetry
import com.example.midikaraokeplayer.model.ScoringDifficulty
import com.example.midikaraokeplayer.model.SongItem
import com.example.midikaraokeplayer.model.SynthesizerEngineType
import com.example.midikaraokeplayer.model.SoundFontInfo
import com.example.midikaraokeplayer.player.SoundFontManager
import com.example.midikaraokeplayer.player.KaraokeMicEngine
import com.example.midikaraokeplayer.player.VocalReverbPreset
import com.example.midikaraokeplayer.ui.theme.CoolGray
import com.example.midikaraokeplayer.ui.theme.MidnightNavyPanel
import com.example.midikaraokeplayer.ui.theme.NeonCyan
import com.example.midikaraokeplayer.ui.theme.NeonGold
import com.example.midikaraokeplayer.ui.theme.NeonPink
import com.example.midikaraokeplayer.ui.theme.NeonPurple
import com.example.midikaraokeplayer.ui.theme.PoppinsFontFamily
import com.example.midikaraokeplayer.ui.theme.SoftWhite
import com.example.midikaraokeplayer.ui.theme.TextMuted
import com.example.midikaraokeplayer.ui.theme.VividNeonGreen

/**
 * Compact Minimalist Live Arcade Left Sidebar for Landscape and Android TV.
 *
 * Allows real-time adjustments of Settings, Song Queue management, and
 * Keypad dialer directly on the left side of the screen without interrupting
 * live video, lyrics, or the singing stage.
 */
@Composable
fun KaraokeSideDrawer(
    initialTab: Int = 2, // 0: Keypad, 1: Queue, 2: Settings
    modifier: Modifier = Modifier,
    // Settings Tab State & Callbacks
    melodyGuideMode: MelodyGuideMode = MelodyGuideMode.OFF,
    onMelodyGuideModeChange: (MelodyGuideMode) -> Unit = {},
    customMelodyVolume: Float = 0.35f,
    onCustomMelodyVolumeChange: (Float) -> Unit = {},
    scoringDifficulty: ScoringDifficulty = ScoringDifficulty.NORMAL,
    onScoringDifficultyChange: (ScoringDifficulty) -> Unit = {},
    isPitchGuideEnabled: Boolean = false,
    onTogglePitchGuide: (Boolean) -> Unit = {},
    accompanimentVolume: Float = 1.0f,
    onAccompanimentVolumeChange: (Float) -> Unit = {},
    onEchoLevelChange: (Float) -> Unit = {},
    onMicVolumeChange: (Float) -> Unit = {},
    onToggleMic: (Boolean) -> Unit = {},
    isMicEnabled: Boolean = false,
    micVolume: Float = 1.0f,
    echoLevel: Float = 0.40f,
    midiReverbLevel: Float = 0.35f,
    onMidiReverbLevelChange: (Float) -> Unit = {},
    isVocalDuckingEnabled: Boolean = true,
    onToggleVocalDucking: (Boolean) -> Unit = {},
    synthEngineType: SynthesizerEngineType = SynthesizerEngineType.BASSMIDI_HD,
    onSynthEngineChange: (SynthesizerEngineType) -> Unit = {},
    bassMidiGain: Float = 1.45f,
    onBassMidiGainChange: (Float) -> Unit = {},
    rustTelemetry: RustAudioTelemetry = RustAudioTelemetry(),
    onRustMaxPolyphonyChange: (Int) -> Unit = {},
    onRustBufferProfileChange: (RustAudioBufferProfile) -> Unit = {},
    onRustSampleRateChange: (Int) -> Unit = {},
    onRustAudioPanic: () -> Unit = {},
    is10FootStageModeEnabled: Boolean = true,
    onToggle10FootStageMode: (Boolean) -> Unit = {},
    concertFontScale: Float = 1.20f,
    onConcertFontScaleChange: (Float) -> Unit = {},
    bgvDimmerLevel: Float = 0.40f,
    onBgvDimmerLevelChange: (Float) -> Unit = {},
    onCycleBgv: () -> Unit = {},
    onMoreSettingsClick: () -> Unit = {},
    onOpenLeaderboard: () -> Unit = {},
    onOpenRoulette: () -> Unit = {},
    onQrClick: () -> Unit = {},
    onAdminPasswordClick: () -> Unit = {},
    allSongs: List<SongItem> = emptyList(),
    onSearchSongs: ((String) -> List<SongItem>)? = null,
    soundFontManager: SoundFontManager? = null,
    micEngine: KaraokeMicEngine? = null,
    onScanUsbStorage: () -> Unit = {},
    onExportSongbook: () -> Unit = {},
    isScanningUsb: Boolean = false,
    isExportingSongbook: Boolean = false,
    usbScanStatusText: String? = null,
    lyricSettings: com.example.midikaraokeplayer.model.LyricSettings = com.example.midikaraokeplayer.model.LyricSettings(),
    onLyricSettingsChange: (com.example.midikaraokeplayer.model.LyricSettings) -> Unit = {},
    lyricSettingsManager: com.example.midikaraokeplayer.player.LyricSettingsManager? = null,
    onOpenFilePicker: () -> Unit = {},
    lyrics: List<com.example.midikaraokeplayer.model.LyricLine> = emptyList(),
    activeLyricIndex: Int = 0,
    // Queue Tab State & Callbacks
    reservedQueue: List<SongItem> = emptyList(),
    onPlayQueueSong: (SongItem) -> Unit = {},
    onRemoveQueueIndex: (Int) -> Unit = {},
    onClearQueue: () -> Unit = {},
    // Keypad Tab State & Callbacks
    dialBuffer: String = "",
    dialSongPreview: SongItem? = null,
    currentKey: Int = 0,
    currentTempo: Int = 0,
    isPlaying: Boolean = false,
    onDigitPress: (Char) -> Unit = {},
    onPlayEnterPress: () -> Unit = {},
    onRecordPress: () -> Unit = {},
    onCheerPress: () -> Unit = onRecordPress,
    isRecording: Boolean = false,
    onReservePress: () -> Unit = {},
    onCancelPress: () -> Unit = {},
    onPlayFirstReserved: () -> Unit = {},
    onBgvPress: () -> Unit = {},
    bgvButtonText: String = "BGV",
    onSearchPress: () -> Unit = {},
    onKeyChange: (Int) -> Unit = {},
    onTempoChange: (Int) -> Unit = {},
    onPreviousSong: () -> Unit = {},
    onPlayPauseToggle: () -> Unit = {},
    onNextSong: () -> Unit = {},
    onStop: () -> Unit = {},
    // General
    showCloseButton: Boolean = true,
    onCloseDrawer: (() -> Unit)? = null
) {
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    val tabFocusRequesters = remember { List(4) { FocusRequester() } }
    var focusedTabIndex by remember { mutableIntStateOf(-1) }

    LaunchedEffect(initialTab) {
        selectedTab = initialTab
        try {
            tabFocusRequesters[initialTab.coerceIn(0, 3)].requestFocus()
        } catch (_: Exception) {}
    }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xF20F1626))
            .border(
                width = 1.5.dp,
                color = Color(0xFF283750),
                shape = RoundedCornerShape(16.dp)
            )
            .shadow(24.dp, RoundedCornerShape(16.dp), spotColor = NeonCyan)
            .padding(10.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Tab Header: [ KEYPAD ] [ SEARCH ] [ QUEUE ] [ SETTINGS ] + Close
            val tabs = listOf(
                Triple(0, "KEYPAD", Icons.Default.Dialpad),
                Triple(1, "SEARCH", Icons.Default.Search),
                Triple(2, "QUEUE (${reservedQueue.size})", Icons.AutoMirrored.Filled.QueueMusic),
                Triple(3, "SETTINGS", Icons.Default.Settings)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MidnightNavyPanel)
                        .border(1.dp, Color(0xFF283750), RoundedCornerShape(10.dp))
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    tabs.forEach { (index, title, _) ->
                        val isSelected = selectedTab == index
                        val isTabFocused = focusedTabIndex == index

                        val tabBg = when {
                            isTabFocused -> NeonGold.copy(alpha = 0.35f)
                            isSelected -> NeonCyan.copy(alpha = 0.28f)
                            else -> Color.Transparent
                        }
                        val tabBorderColor = when {
                            isTabFocused -> NeonGold
                            isSelected -> NeonCyan
                            else -> Color(0xFF283750)
                        }
                        val tabBorderWidth = when {
                            isTabFocused -> 2.5.dp
                            isSelected -> 1.5.dp
                            else -> 1.dp
                        }
                        val tabTextColor = when {
                            isTabFocused -> NeonGold
                            isSelected -> NeonCyan
                            else -> SoftWhite.copy(alpha = 0.7f)
                        }

                        Box(
                            modifier = Modifier
                                .weight(if (index == 1) 1.25f else 1.0f)
                                .focusRequester(tabFocusRequesters[index])
                                .onFocusChanged {
                                    if (it.isFocused) {
                                        focusedTabIndex = index
                                        selectedTab = index
                                    } else if (focusedTabIndex == index) {
                                        focusedTabIndex = -1
                                    }
                                }
                                .focusable()
                                .scale(if (isTabFocused) 1.05f else 1.0f)
                                .clip(RoundedCornerShape(7.dp))
                                .background(tabBg)
                                .border(
                                    width = tabBorderWidth,
                                    color = tabBorderColor,
                                    shape = RoundedCornerShape(7.dp)
                                )
                                .clickable {
                                    if (index == 1) {
                                        onSearchPress()
                                    } else {
                                        selectedTab = index
                                        focusedTabIndex = index
                                    }
                                }
                                .onPreviewKeyEvent { keyEvent ->
                                    if (keyEvent.type == KeyEventType.KeyDown) {
                                        when (keyEvent.nativeKeyEvent.keyCode) {
                                            android.view.KeyEvent.KEYCODE_DPAD_LEFT -> {
                                                if (index > 0) {
                                                    val target = if (index - 1 == 1) 0 else index - 1
                                                    selectedTab = target
                                                    focusedTabIndex = target
                                                    try { tabFocusRequesters[target].requestFocus() } catch (_: Exception) {}
                                                    return@onPreviewKeyEvent true
                                                }
                                            }
                                            android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                                if (index < tabs.size - 1) {
                                                    val target = if (index + 1 == 1) 2 else index + 1
                                                    selectedTab = target
                                                    focusedTabIndex = target
                                                    try { tabFocusRequesters[target].requestFocus() } catch (_: Exception) {}
                                                    return@onPreviewKeyEvent true
                                                }
                                            }
                                            android.view.KeyEvent.KEYCODE_ENTER,
                                            android.view.KeyEvent.KEYCODE_NUMPAD_ENTER,
                                            android.view.KeyEvent.KEYCODE_DPAD_CENTER -> {
                                                if (index == 1) {
                                                    onSearchPress()
                                                } else {
                                                    selectedTab = index
                                                }
                                                return@onPreviewKeyEvent true
                                            }
                                        }
                                    }
                                    false
                                }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = title,
                                color = tabTextColor,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = PoppinsFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (showCloseButton && onCloseDrawer != null) {
                    Spacer(modifier = Modifier.width(6.dp))

                    var isCloseFocused by remember { mutableStateOf(false) }
                    // Close Button
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(if (isCloseFocused) NeonPink.copy(alpha = 0.35f) else Color(0xFF1E2638))
                            .border(if (isCloseFocused) 2.dp else 1.dp, if (isCloseFocused) NeonPink else Color(0xFF33425E), CircleShape)
                            .onFocusChanged { isCloseFocused = it.isFocused }
                            .focusable()
                            .clickable { onCloseDrawer() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close Sidebar",
                            tint = if (isCloseFocused) Color.White else SoftWhite,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Body Area based on selected tab
            when (selectedTab) {
                0 -> {
                    // TAB 0: KEYPAD DECK (Top-aligned, natural height, does not stretch downwards on TV)
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        KaraokeKeypadDeck(
                            dialBuffer = dialBuffer,
                            dialSongPreview = dialSongPreview,
                            queueCount = reservedQueue.size,
                            nextQueuedSong = reservedQueue.firstOrNull(),
                            currentKey = currentKey,
                            currentTempo = currentTempo,
                            isMelodyGuideOn = melodyGuideMode != MelodyGuideMode.OFF,
                            melodyGuideMode = melodyGuideMode,
                            isPlaying = isPlaying,
                            onDigitPress = onDigitPress,
                            onPlayEnterPress = onPlayEnterPress,
                            onRecordPress = onRecordPress,
                            isRecording = isRecording,
                            onReservePress = onReservePress,
                            onCancelPress = onCancelPress,
                            onPlayFirstReserved = onPlayFirstReserved,
                            onOpenRsvList = { selectedTab = 1 },
                            onBgvPress = onBgvPress,
                            bgvButtonText = bgvButtonText,
                            onSearchPress = onSearchPress,
                            onKeyChange = onKeyChange,
                            onTempoChange = onTempoChange,
                            onMelodyToggle = {
                                val next = melodyGuideMode.next()
                                onMelodyGuideModeChange(next)
                            },
                            onPreviousSong = onPreviousSong,
                            onPlayPauseToggle = onPlayPauseToggle,
                            onNextSong = onNextSong,
                            onStop = onStop,
                            isCompact = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .wrapContentHeight()
                        )
                    }
                }

                1 -> {
                    // TAB 1: INSTANT SONGBOOK SEARCH (Matches SongLibraryDialog.kt Styling)
                    var searchQuery by remember { mutableStateOf("") }
                    val filteredSongs by androidx.compose.runtime.produceState(
                        initialValue = emptyList<SongItem>(),
                        allSongs,
                        searchQuery,
                        onSearchSongs
                    ) {
                        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                            if (onSearchSongs != null) {
                                onSearchSongs(searchQuery)
                            } else {
                                if (searchQuery.isBlank()) {
                                    allSongs.take(50)
                                } else {
                                    val q = searchQuery.trim().lowercase(java.util.Locale.ROOT)
                                    allSongs.filter { s ->
                                        s.title.lowercase(java.util.Locale.ROOT).contains(q) ||
                                        s.artist.lowercase(java.util.Locale.ROOT).contains(q) ||
                                        (s.songNumber != null && s.songNumber.toString().contains(q))
                                    }.take(50)
                                }
                            }
                        }
                    }

                    Column(modifier = Modifier.fillMaxSize()) {
                        // High-contrast Search Bar matching SongLibraryDialog.kt
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            placeholder = {
                                Text("Search title, artist, or song number...", color = TextMuted, fontSize = 11.5.sp)
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    tint = NeonCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { searchQuery = "" },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Clear,
                                            contentDescription = "Clear",
                                            tint = TextMuted,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = NeonCyan,
                                unfocusedBorderColor = Color(0xFF283750),
                                focusedTextColor = SoftWhite,
                                unfocusedTextColor = SoftWhite,
                                focusedContainerColor = Color(0xFF080B12),
                                unfocusedContainerColor = Color(0xFF080B12)
                            ),
                            shape = RoundedCornerShape(10.dp)
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        if (filteredSongs.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (searchQuery.isBlank()) "Type above to search 48,000+ songs" else "No songs found for '$searchQuery'",
                                    color = TextMuted,
                                    fontSize = 11.5.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                itemsIndexed(filteredSongs) { _, song ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFF161E2E))
                                            .border(1.dp, Color(0xFF283750), RoundedCornerShape(8.dp))
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = song.title,
                                                color = SoftWhite,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val sNum = if (song.songNumber != null) "#${String.format(java.util.Locale.ROOT, "%06d", song.songNumber)} • " else ""
                                            Text(
                                                text = "$sNum${song.artist}",
                                                color = CoolGray,
                                                fontSize = 9.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "+ RSV",
                                                color = VividNeonGreen,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(VividNeonGreen.copy(alpha = 0.18f))
                                                    .border(1.dp, VividNeonGreen.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                                                    .clickable { onPlayQueueSong(song) }
                                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    // TAB 2: RESERVED QUEUE
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Reserved Queue (${reservedQueue.size})",
                                color = SoftWhite,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = PoppinsFontFamily
                            )

                            if (reservedQueue.isNotEmpty()) {
                                Text(
                                    text = "Clear All",
                                    color = NeonPink,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .clickable { onClearQueue() }
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        if (reservedQueue.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No songs reserved yet.\nDial a number or search to add songs!",
                                    color = TextMuted,
                                    fontSize = 11.5.sp,
                                    textAlign = TextAlign.Center,
                                    lineHeight = 16.sp
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                itemsIndexed(reservedQueue) { idx, song ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFF161E2E))
                                            .border(1.dp, Color(0xFF222D42), RoundedCornerShape(8.dp))
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "#${idx + 1}",
                                            color = NeonGold,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            modifier = Modifier.width(22.dp)
                                        )

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = song.title,
                                                color = SoftWhite,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 11.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val sNum = if (song.songNumber != null) "#${song.songNumber} • " else ""
                                            val singerTag = if (!song.reservedBy.isNullOrBlank()) " • 🎤 ${song.reservedBy}" else ""
                                            Text(
                                                text = "$sNum${song.artist}$singerTag",
                                                color = CoolGray,
                                                fontSize = 9.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        IconButton(
                                            onClick = { onPlayQueueSong(song) },
                                            modifier = Modifier.size(26.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PlayArrow,
                                                contentDescription = "Play Now",
                                                tint = VividNeonGreen,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }

                                        IconButton(
                                            onClick = { onRemoveQueueIndex(idx) },
                                            modifier = Modifier.size(26.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = "Remove",
                                                tint = NeonPink,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                3 -> {
                    // TAB 3: UNIFIED MASTER SETTINGS WITH IN-DECK COVER SUB-PANELS
                    var activeSettingsCover by remember { mutableStateOf<String?>(null) }

                    when (activeSettingsCover) {
                        "LYRICS" -> {
                            // IN-DECK COVER SUB-PANEL: TELEPROMPTER LYRICS & REAL-TIME PREVIEW
                            var currentSettings by remember(lyricSettings) { mutableStateOf(lyricSettings) }

                            val activeLyricText = remember(lyrics, activeLyricIndex) {
                                if (lyrics.isNotEmpty() && activeLyricIndex in lyrics.indices) {
                                    lyrics[activeLyricIndex].text.trim().ifBlank { "I've been waiting for a girl like you..." }
                                } else {
                                    "I've been waiting for a girl like you..."
                                }
                            }

                            Column(modifier = Modifier.fillMaxSize()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "< BACK",
                                        color = NeonCyan,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { activeSettingsCover = null }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "🎨 TELEPROMPTER LYRICS & STYLES",
                                        color = SoftWhite,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                // Live Sample Lyric Box
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF0D1322))
                                        .border(1.5.dp, currentSettings.highlightColor, RoundedCornerShape(8.dp))
                                        .padding(10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = if (lyrics.isNotEmpty()) "LIVE SONG LYRIC PREVIEW:" else "LIVE SAMPLE LYRIC PREVIEW:",
                                            color = TextMuted,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = activeLyricText,
                                            color = currentSettings.highlightColor,
                                            fontSize = (14f * concertFontScale).sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                LazyColumn(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    item {
                                        // ITEM 1: Syllable Highlight Color Spectrum Slider (Switched to Item 1!)
                                        val rainbowColors = listOf(
                                            Color(0xFFFF0000), Color(0xFFFF7F00), Color(0xFFFFFF00),
                                            Color(0xFF00FF00), Color(0xFF00F5FF), Color(0xFF0000FF),
                                            Color(0xFF8B00FF), Color(0xFFFF4081), Color(0xFFFF0000)
                                        )

                                        var currentHue by remember(currentSettings.highlightColorHex) {
                                            val hsv = FloatArray(3)
                                            try {
                                                android.graphics.Color.colorToHSV(android.graphics.Color.parseColor(currentSettings.highlightColorHex), hsv)
                                            } catch (_: Exception) {
                                                hsv[0] = 180f
                                            }
                                            mutableFloatStateOf(hsv[0])
                                        }

                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(MidnightNavyPanel)
                                                .padding(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text("Syllable Highlight Color", color = SoftWhite, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                                Box(
                                                    modifier = Modifier
                                                        .size(16.dp)
                                                        .clip(CircleShape)
                                                        .background(currentSettings.highlightColor)
                                                        .border(1.dp, SoftWhite, CircleShape)
                                                )
                                            }

                                            Spacer(modifier = Modifier.height(4.dp))

                                            // Rainbow Color Spectrum Slider Track
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(10.dp)
                                                    .clip(RoundedCornerShape(5.dp))
                                                    .background(Brush.horizontalGradient(rainbowColors))
                                            )

                                            Slider(
                                                value = currentHue,
                                                onValueChange = { newHue ->
                                                    currentHue = newHue
                                                    val hsv = floatArrayOf(newHue, 0.95f, 1.0f)
                                                    val cInt = android.graphics.Color.HSVToColor(hsv)
                                                    val r = android.graphics.Color.red(cInt)
                                                    val g = android.graphics.Color.green(cInt)
                                                    val b = android.graphics.Color.blue(cInt)
                                                    val hex = String.format(java.util.Locale.ROOT, "#%02X%02X%02X", r, g, b)
                                                    val updated = currentSettings.copy(highlightColorHex = hex)
                                                    currentSettings = updated
                                                    onLyricSettingsChange(updated)
                                                },
                                                valueRange = 0f..360f,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(24.dp),
                                                colors = SliderDefaults.colors(
                                                    thumbColor = currentSettings.highlightColor,
                                                    activeTrackColor = Color.Transparent,
                                                    inactiveTrackColor = Color.Transparent
                                                )
                                            )
                                        }
                                    }

                                    item {
                                        // ITEM 2: Lyric Font Selector Card
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(MidnightNavyPanel)
                                                .border(1.dp, Color(0xFF283750), RoundedCornerShape(8.dp))
                                                .clickable { activeSettingsCover = "LYRIC_FONTS" }
                                                .padding(10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Text("🔤 Lyric Font Selection", color = SoftWhite, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                Text(currentSettings.fontDisplayName, color = NeonCyan, fontSize = 9.5.sp)
                                            }
                                            Text("CHOOSE >", color = NeonCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    item {
                                        // ITEM 4: Lyrics Font Scale Stepper
                                        val fontScales = listOf(1.0f, 1.20f, 1.35f, 1.50f)
                                        val scaleLabel = when {
                                            concertFontScale <= 1.05f -> "1.0x (Normal)"
                                            concertFontScale <= 1.25f -> "1.2x (Large)"
                                            concertFontScale <= 1.40f -> "1.35x (Concert)"
                                            else -> "1.5x (Giant)"
                                        }
                                        CompactSettingRow(
                                            title = "Lyrics Font Scale",
                                            valueText = scaleLabel,
                                            valueColor = Color(0xFF29B6F6),
                                            onPrevious = {
                                                val curIdx = fontScales.indexOfFirst { kotlin.math.abs(it - concertFontScale) < 0.08f }.coerceAtLeast(0)
                                                val newIdx = (curIdx - 1 + fontScales.size) % fontScales.size
                                                onConcertFontScaleChange(fontScales[newIdx])
                                            },
                                            onNext = {
                                                val curIdx = fontScales.indexOfFirst { kotlin.math.abs(it - concertFontScale) < 0.08f }.coerceAtLeast(0)
                                                val newIdx = (curIdx + 1) % fontScales.size
                                                onConcertFontScaleChange(fontScales[newIdx])
                                            }
                                        )
                                    }

                                    item {
                                        // ITEM 5: Outline Thickness Stepper
                                        val outlineSteps = listOf(4.0f, 6.0f, 8.0f, 10.0f)
                                        val curStroke = currentSettings.outlineThickness
                                        CompactSettingRow(
                                            title = "Outline Stroke",
                                            valueText = "${curStroke.toInt()} px",
                                            valueColor = NeonCyan,
                                            onPrevious = {
                                                val curIdx = outlineSteps.indexOfFirst { kotlin.math.abs(it - curStroke) < 0.5f }.coerceAtLeast(0)
                                                val newIdx = (curIdx - 1 + outlineSteps.size) % outlineSteps.size
                                                val updated = currentSettings.copy(outlineThickness = outlineSteps[newIdx])
                                                currentSettings = updated
                                                onLyricSettingsChange(updated)
                                            },
                                            onNext = {
                                                val curIdx = outlineSteps.indexOfFirst { kotlin.math.abs(it - curStroke) < 0.5f }.coerceAtLeast(0)
                                                val newIdx = (curIdx + 1) % outlineSteps.size
                                                val updated = currentSettings.copy(outlineThickness = outlineSteps[newIdx])
                                                currentSettings = updated
                                                onLyricSettingsChange(updated)
                                            }
                                        )
                                    }

                                    item {
                                        // ITEM 6: External .LRC File Loader Button
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(MidnightNavyPanel)
                                                .border(1.dp, Color(0xFF283750), RoundedCornerShape(8.dp))
                                                .clickable { onOpenFilePicker() }
                                                .padding(10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("📁 Load External .LRC Lyrics File", color = NeonCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    item {
                                        // ITEM 7: Save Lyrics Styles Button
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(36.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Brush.horizontalGradient(listOf(Color(0xFF00B4D8), Color(0xFF0077B6))))
                                                .clickable {
                                                    onLyricSettingsChange(currentSettings)
                                                    activeSettingsCover = null
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "💾 SAVE LYRIC STYLES",
                                                color = Color.White,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = PoppinsFontFamily
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        "LYRIC_FONTS" -> {
                            // IN-DECK COVER SUB-PANEL: LYRIC FONT SELECTION WITH LIVE SAMPLE OUTCOME BOX
                            var currentSettings by remember(lyricSettings) { mutableStateOf(lyricSettings) }
                            val fontOptions = remember(lyricSettingsManager) {
                                lyricSettingsManager?.scanAvailableFonts() ?: listOf(
                                    com.example.midikaraokeplayer.model.LyricFontOption("RADIO_CANADA", "Radio Canada (Broadcast)"),
                                    com.example.midikaraokeplayer.model.LyricFontOption("POPPINS", "Poppins Bold (Modern)"),
                                    com.example.midikaraokeplayer.model.LyricFontOption("NUNITO", "Nunito Bold (Soft)"),
                                    com.example.midikaraokeplayer.model.LyricFontOption("COMIC_SANS", "Comic Sans (Classic)"),
                                    com.example.midikaraokeplayer.model.LyricFontOption("SYSTEM", "System Default")
                                )
                            }
                            val activeFontFamily = remember(currentSettings) {
                                lyricSettingsManager?.resolveFontFamily(currentSettings) ?: androidx.compose.ui.text.font.FontFamily.Default
                            }

                            Column(modifier = Modifier.fillMaxSize()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "< BACK",
                                        color = NeonCyan,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { activeSettingsCover = "LYRICS" }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "🔤 LYRIC FONT SELECTION",
                                        color = SoftWhite,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                // Live Sample Font Outcome Box
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF0D1322))
                                        .border(1.5.dp, currentSettings.highlightColor, RoundedCornerShape(8.dp))
                                        .padding(10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = "LIVE SAMPLE FONT OUTCOME:",
                                            color = TextMuted,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "I've been waiting for a girl like you...",
                                            color = currentSettings.highlightColor,
                                            fontSize = (14f * concertFontScale).sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = activeFontFamily,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                LazyColumn(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    itemsIndexed(fontOptions) { _, opt ->
                                        val isSelected = currentSettings.fontId == opt.id || currentSettings.fontDisplayName == opt.displayName

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0xFF161E2E))
                                                .border(1.dp, if (isSelected) NeonCyan else Color(0xFF222D42), RoundedCornerShape(8.dp))
                                                .padding(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = opt.displayName,
                                                    color = if (isSelected) NeonCyan else SoftWhite,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 11.sp
                                                )
                                                if (opt.isCustom) {
                                                    Text("Custom Font • /sdcard/BosSing/LyricFont/", color = NeonGold, fontSize = 9.5.sp)
                                                }
                                            }

                                            Text(
                                                text = if (isSelected) "ACTIVE" else "SELECT",
                                                color = if (isSelected) NeonGold else NeonCyan,
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(if (isSelected) NeonCyan.copy(alpha = 0.25f) else Color(0xFF1E283C))
                                                    .border(1.dp, if (isSelected) NeonCyan else Color(0xFF334563), RoundedCornerShape(4.dp))
                                                    .clickable {
                                                        val updated = currentSettings.copy(fontId = opt.id, fontDisplayName = opt.displayName, customFontPath = opt.filePath)
                                                        currentSettings = updated
                                                        lyricSettingsManager?.updateFont(opt)
                                                        onLyricSettingsChange(updated)
                                                    }
                                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                                            )
                                        }
                                    }

                                    item {
                                        // Rescan LyricFont Folder Button
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(MidnightNavyPanel)
                                                .border(1.dp, Color(0xFF283750), RoundedCornerShape(8.dp))
                                                .clickable { lyricSettingsManager?.scanAvailableFonts() }
                                                .padding(10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("🔄 Rescan /sdcard/BosSing/LyricFont/ Folder", color = NeonCyan, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }

                        "WEBREMOTE" -> {
                            // IN-DECK COVER SUB-PANEL: WIRELESS WEB REMOTE & ADMIN SECURITY
                            Column(modifier = Modifier.fillMaxSize()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "< BACK",
                                        color = NeonCyan,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { activeSettingsCover = null }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "📱 WEB REMOTE & ADMIN SECURITY",
                                        color = SoftWhite,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                LazyColumn(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    item {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(MidnightNavyPanel)
                                                .border(1.dp, Color(0xFF283750), RoundedCornerShape(8.dp))
                                                .clickable { onQrClick() }
                                                .padding(10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("📱 Display TV Pairing QR Code", color = NeonCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    item {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(MidnightNavyPanel)
                                                .border(1.dp, Color(0xFF283750), RoundedCornerShape(8.dp))
                                                .clickable { onAdminPasswordClick() }
                                                .padding(10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("🔑 Change Host Admin Password", color = NeonGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }

                        "SOUNDFONTS" -> {
                            // IN-DECK COVER SUB-PANEL: DUAL SOUNDFONT BANKS MANAGER (2 SUB-TABS)
                            val availableSFs = remember(soundFontManager) { soundFontManager?.getAvailableSoundFonts() ?: emptyList() }
                            var currentPrimarySF by remember(soundFontManager) { mutableStateOf(soundFontManager?.getActiveSoundFont()) }
                            var currentSecondarySF by remember(soundFontManager) { mutableStateOf(soundFontManager?.getSecondarySoundFont()) }
                            var sfSubTab by remember { mutableIntStateOf(0) }

                            Column(modifier = Modifier.fillMaxSize()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "< BACK",
                                        color = NeonCyan,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { activeSettingsCover = null }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "🔊 SOUNDFONT BANKS",
                                        color = SoftWhite,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                // 2 Compact Sub-Tabs: [ 🟢 Primary GM Bank ] | [ ⚡ HD Sound Layer ]
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MidnightNavyPanel)
                                        .border(1.dp, Color(0xFF283750), RoundedCornerShape(8.dp))
                                        .padding(2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (sfSubTab == 0) NeonCyan.copy(alpha = 0.25f) else Color.Transparent)
                                            .border(1.dp, if (sfSubTab == 0) NeonCyan else Color.Transparent, RoundedCornerShape(6.dp))
                                            .clickable { sfSubTab = 0 }
                                            .padding(vertical = 5.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "🟢 Primary GM Bank",
                                            color = if (sfSubTab == 0) NeonCyan else SoftWhite.copy(alpha = 0.7f),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (sfSubTab == 1) NeonGold.copy(alpha = 0.25f) else Color.Transparent)
                                            .border(1.dp, if (sfSubTab == 1) NeonGold else Color.Transparent, RoundedCornerShape(6.dp))
                                            .clickable { sfSubTab = 1 }
                                            .padding(vertical = 5.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "⚡ HD Sound Layer",
                                            color = if (sfSubTab == 1) NeonGold else SoftWhite.copy(alpha = 0.7f),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                if (rustTelemetry.isSoundFontLoading) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(VividNeonGreen.copy(alpha = 0.14f))
                                            .border(1.dp, VividNeonGreen.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "⏳ Loading SoundFont: ${rustTelemetry.loadingSoundFontName ?: "..."}",
                                            color = VividNeonGreen,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        LinearProgressIndicator(
                                            color = VividNeonGreen,
                                            trackColor = Color.White.copy(alpha = 0.12f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(3.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                }

                                LazyColumn(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (sfSubTab == 1) {
                                        item {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color(0xFF161E2E))
                                                    .border(1.dp, if (currentSecondarySF == null) NeonPink else Color(0xFF222D42), RoundedCornerShape(8.dp))
                                                    .clickable {
                                                        soundFontManager?.setSecondarySoundFont(null)
                                                        currentSecondarySF = null
                                                    }
                                                    .padding(8.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column {
                                                    Text("🚫 Disable Secondary HD Layer", color = SoftWhite, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                    Text("Plays single Primary GM Soundbank", color = TextMuted, fontSize = 9.5.sp)
                                                }
                                                Text(
                                                    text = if (currentSecondarySF == null) "OFF" else "DISABLE",
                                                    color = NeonPink,
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }

                                    itemsIndexed(availableSFs) { _, sf ->
                                        val isPrimary = currentPrimarySF?.id == sf.id
                                        val isSecondary = currentSecondarySF?.id == sf.id

                                        val cardBorder = when {
                                            isPrimary -> NeonCyan
                                            isSecondary -> NeonGold
                                            else -> Color(0xFF222D42)
                                        }

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0xFF161E2E))
                                                .border(1.dp, cardBorder, RoundedCornerShape(8.dp))
                                                .padding(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = sf.name,
                                                    color = when {
                                                        isPrimary -> NeonCyan
                                                        isSecondary -> NeonGold
                                                        else -> SoftWhite
                                                    },
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 11.sp
                                                )
                                                Text(
                                                    text = "${sf.description} • ${sf.sizeFormatted}",
                                                    color = TextMuted,
                                                    fontSize = 9.5.sp
                                                )
                                            }

                                            if (sfSubTab == 0) {
                                                Text(
                                                    text = if (isPrimary) "🟢 ACTIVE GM" else "SELECT PRIMARY",
                                                    color = if (isPrimary) NeonGold else NeonCyan,
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(if (isPrimary) NeonCyan.copy(alpha = 0.25f) else Color(0xFF1E283C))
                                                        .border(1.dp, if (isPrimary) NeonCyan else Color(0xFF334563), RoundedCornerShape(4.dp))
                                                        .clickable {
                                                            soundFontManager?.setActiveSoundFont(sf)
                                                            currentPrimarySF = soundFontManager?.getActiveSoundFont()
                                                        }
                                                        .padding(horizontal = 6.dp, vertical = 3.dp)
                                                )
                                            } else {
                                                if (sf.id != "system_default") {
                                                    Text(
                                                        text = if (isSecondary) "⚡ ACTIVE HD" else "SET HD LAYER",
                                                        color = if (isSecondary) VividNeonGreen else NeonGold,
                                                        fontSize = 9.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(4.dp))
                                                            .background(if (isSecondary) NeonGold.copy(alpha = 0.25f) else Color(0xFF1E283C))
                                                            .border(1.dp, if (isSecondary) NeonGold else Color(0xFF334563), RoundedCornerShape(4.dp))
                                                            .clickable {
                                                                if (isSecondary) {
                                                                    soundFontManager?.setSecondarySoundFont(null)
                                                                    currentSecondarySF = null
                                                                } else {
                                                                    soundFontManager?.setSecondarySoundFont(sf)
                                                                    currentSecondarySF = soundFontManager?.getSecondarySoundFont()
                                                                }
                                                            }
                                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    item {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(MidnightNavyPanel)
                                                .border(1.dp, Color(0xFF283750), RoundedCornerShape(8.dp))
                                                .clickable { soundFontManager?.scanBosSingSoundFonts() }
                                                .padding(10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("🔄 Rescan /sdcard/BosSing/SoundFonts/ Folder", color = NeonCyan, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }

                        "MIC" -> {
                            // IN-DECK COVER SUB-PANEL: MICROPHONE & VOCAL REVERB ENGINE
                            var isMicOn by remember(activeSettingsCover, isMicEnabled) { mutableStateOf(isMicEnabled) }
                            var micVol by remember(activeSettingsCover, micVolume) { mutableFloatStateOf(micVolume) }
                            var echoVol by remember(activeSettingsCover, echoLevel) { mutableFloatStateOf(echoLevel) }

                            Column(modifier = Modifier.fillMaxSize()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "< BACK",
                                        color = NeonCyan,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { activeSettingsCover = null }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "🎤 MIC & VOCAL REVERB FX",
                                        color = SoftWhite,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                LazyColumn(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    item {
                                        // Mic Toggle
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (isMicOn) Color(0xFF0E291E) else Color(0xFF1E283C))
                                                .border(1.dp, if (isMicOn) VividNeonGreen else Color(0xFF334563), RoundedCornerShape(8.dp))
                                                .clickable {
                                                    val newState = !isMicOn
                                                    isMicOn = newState
                                                    micEngine?.isMicEnabled = newState
                                                    onToggleMic(newState)
                                                }
                                                .padding(10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = if (isMicOn) "🎙️ MICROPHONE: ON" else "🎤 MICROPHONE: MUTED (Tap to Enable)",
                                                color = if (isMicOn) VividNeonGreen else TextMuted,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }

                                    item {
                                        // Mic Volume
                                        val micVolPct = (micVol * 100).toInt()
                                        val volSteps = listOf(0.50f, 0.75f, 1.0f, 1.25f, 1.50f)
                                        CompactSettingRow(
                                            title = "Mic Volume",
                                            valueText = "$micVolPct%",
                                            valueColor = VividNeonGreen,
                                            onPrevious = {
                                                val curIdx = volSteps.indexOfFirst { kotlin.math.abs(it - micVol) < 0.08f }.coerceAtLeast(0)
                                                val newIdx = (curIdx - 1 + volSteps.size) % volSteps.size
                                                val newV = volSteps[newIdx]
                                                micEngine?.micVolume = newV
                                                micVol = newV
                                                onMicVolumeChange(newV)
                                            },
                                            onNext = {
                                                val curIdx = volSteps.indexOfFirst { kotlin.math.abs(it - micVol) < 0.08f }.coerceAtLeast(0)
                                                val newIdx = (curIdx + 1) % volSteps.size
                                                val newV = volSteps[newIdx]
                                                micEngine?.micVolume = newV
                                                micVol = newV
                                                onMicVolumeChange(newV)
                                            }
                                        )
                                    }

                                    item {
                                        // Echo Level
                                        val echoPct = (echoVol * 100).toInt()
                                        val echoSteps = listOf(0.0f, 0.20f, 0.40f, 0.60f, 0.80f, 1.0f)
                                        CompactSettingRow(
                                            title = "Echo Reverb",
                                            valueText = "$echoPct%",
                                            valueColor = NeonCyan,
                                            onPrevious = {
                                                val curIdx = echoSteps.indexOfFirst { kotlin.math.abs(it - echoVol) < 0.08f }.coerceAtLeast(0)
                                                val newIdx = (curIdx - 1 + echoSteps.size) % echoSteps.size
                                                val newE = echoSteps[newIdx]
                                                micEngine?.echoLevel = newE
                                                echoVol = newE
                                                onEchoLevelChange(newE)
                                            },
                                            onNext = {
                                                val curIdx = echoSteps.indexOfFirst { kotlin.math.abs(it - echoVol) < 0.08f }.coerceAtLeast(0)
                                                val newIdx = (curIdx + 1) % echoSteps.size
                                                val newE = echoSteps[newIdx]
                                                micEngine?.echoLevel = newE
                                                echoVol = newE
                                                onEchoLevelChange(newE)
                                            }
                                        )
                                    }

                                    item {
                                        // Vocal Reverb Style Presets (Classic, Concert, Studio, Church, Dry)
                                        var activePreset by remember(micEngine) { mutableStateOf(micEngine?.vocalPreset ?: VocalReverbPreset.CLASSIC_VIDEOKE) }

                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(MidnightNavyPanel)
                                                .padding(8.dp)
                                        ) {
                                            Text("Vocal Reverb Style Preset", color = SoftWhite, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                val presets = listOf(
                                                    VocalReverbPreset.CLASSIC_VIDEOKE to "Classic",
                                                    VocalReverbPreset.CONCERT_ARENA to "Concert",
                                                    VocalReverbPreset.STUDIO_PRO to "Studio",
                                                    VocalReverbPreset.CATHEDRAL_HALL to "Church",
                                                    VocalReverbPreset.DRY_CLEAN to "Dry"
                                                )
                                                presets.forEach { (preset, label) ->
                                                    val isSel = activePreset == preset
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(26.dp)
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .background(if (isSel) NeonCyan.copy(alpha = 0.25f) else Color(0xFF1E283C))
                                                            .border(1.dp, if (isSel) NeonCyan else Color(0xFF334563), RoundedCornerShape(6.dp))
                                                            .clickable {
                                                                micEngine?.vocalPreset = preset
                                                                activePreset = preset
                                                            },
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            text = label,
                                                            color = if (isSel) NeonCyan else SoftWhite.copy(alpha = 0.8f),
                                                            fontSize = 9.5.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    item {
                                        // Save Mic & Vocal FX Button
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(36.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Brush.horizontalGradient(listOf(Color(0xFF00B4D8), Color(0xFF0077B6))))
                                                .clickable {
                                                    onToggleMic(isMicOn)
                                                    onEchoLevelChange(echoVol)
                                                    onMicVolumeChange(micVol)
                                                    activeSettingsCover = null
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "💾 SAVE MIC & VOCAL FX",
                                                color = Color.White,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = PoppinsFontFamily
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        "USB" -> {
                            // IN-DECK COVER SUB-PANEL: USB STORAGE & SONGBOOK EXPORTER
                            Column(modifier = Modifier.fillMaxSize()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "< BACK",
                                        color = NeonCyan,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { activeSettingsCover = null }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "💾 USB STORAGE & SONGBOOK",
                                        color = SoftWhite,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                LazyColumn(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    item {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (isScanningUsb) Color(0xFF102838) else MidnightNavyPanel)
                                                .border(
                                                    1.dp,
                                                    if (isScanningUsb) NeonCyan else Color(0xFF283750),
                                                    RoundedCornerShape(8.dp)
                                                )
                                                .clickable(enabled = !isScanningUsb && !isExportingSongbook) { onScanUsbStorage() }
                                                .padding(10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(
                                                    text = if (isScanningUsb) "⏳ Scanning USB OTG Storage Drives..." else "💾 Scan USB OTG Storage Drives",
                                                    color = NeonCyan,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                if (isScanningUsb) {
                                                    LinearProgressIndicator(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(4.dp)
                                                            .clip(RoundedCornerShape(2.dp)),
                                                        color = NeonCyan,
                                                        trackColor = Color(0xFF1A283B)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    item {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (isExportingSongbook) Color(0xFF282010) else MidnightNavyPanel)
                                                .border(
                                                    1.dp,
                                                    if (isExportingSongbook) NeonGold else Color(0xFF283750),
                                                    RoundedCornerShape(8.dp)
                                                )
                                                .clickable(enabled = !isScanningUsb && !isExportingSongbook) { onExportSongbook() }
                                                .padding(10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(
                                                    text = if (isExportingSongbook) "⏳ Exporting Printable Songbook..." else "📖 Export Printable Songbook Catalog",
                                                    color = NeonGold,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                if (isExportingSongbook) {
                                                    LinearProgressIndicator(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(4.dp)
                                                            .clip(RoundedCornerShape(2.dp)),
                                                        color = NeonGold,
                                                        trackColor = Color(0xFF2B2314)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (!usbScanStatusText.isNullOrBlank()) {
                                        item {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color(0xFF0E1B2A))
                                                    .border(1.dp, NeonCyan.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                                                    .padding(8.dp)
                                            ) {
                                                Text(
                                                    text = usbScanStatusText,
                                                    color = SoftWhite,
                                                    fontSize = 10.5.sp,
                                                    lineHeight = 14.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        else -> {
                            // MAIN UNIFIED MASTER SETTINGS LIST (Clean 3-Card Studio Hierarchy)
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // ═══════════════════════════════════════════
                                // CARD 1: 📺 DISPLAY & VIDEO (BGV)
                                // ═══════════════════════════════════════════
                                item {
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = Color.Black.copy(alpha = 0.30f)),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.40f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                            ) {
                                                Icon(Icons.Filled.Tv, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(14.dp))
                                                Text(
                                                    text = "📺 DISPLAY & VIDEO (BGV)",
                                                    color = NeonCyan,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = 0.5.sp
                                                )
                                            }

                                            // 1. Video Background Dimmer Direct Stepper
                                            val dimmerSteps = listOf(0.0f, 0.15f, 0.30f, 0.40f, 0.55f, 0.70f, 0.80f)
                                            val dimLabel = when {
                                                bgvDimmerLevel <= 0.05f -> "0% (Crisp Video)"
                                                bgvDimmerLevel in 0.35f..0.45f -> "${(bgvDimmerLevel * 100).toInt()}% (Balanced)"
                                                else -> "${(bgvDimmerLevel * 100).toInt()}% (Dark)"
                                            }
                                            CompactSettingRow(
                                                title = "Video BGV Dimmer",
                                                valueText = dimLabel,
                                                valueColor = if (bgvDimmerLevel in 0.35f..0.45f) NeonGold else NeonCyan,
                                                onPrevious = {
                                                    val curIdx = dimmerSteps.indexOfFirst { kotlin.math.abs(it - bgvDimmerLevel) < 0.08f }.coerceAtLeast(0)
                                                    val newIdx = (curIdx - 1 + dimmerSteps.size) % dimmerSteps.size
                                                    onBgvDimmerLevelChange(dimmerSteps[newIdx])
                                                },
                                                onNext = {
                                                    val curIdx = dimmerSteps.indexOfFirst { kotlin.math.abs(it - bgvDimmerLevel) < 0.08f }.coerceAtLeast(0)
                                                    val newIdx = (curIdx + 1) % dimmerSteps.size
                                                    onBgvDimmerLevelChange(dimmerSteps[newIdx])
                                                }
                                            )

                                            // 2. 10-Foot Stage Mode Direct Stepper
                                            CompactSettingRow(
                                                title = "10-Foot Stage Mode",
                                                valueText = if (is10FootStageModeEnabled) "ON (Auto-Hide)" else "OFF (Fixed)",
                                                valueColor = if (is10FootStageModeEnabled) NeonCyan else TextMuted,
                                                onPrevious = { onToggle10FootStageMode(!is10FootStageModeEnabled) },
                                                onNext = { onToggle10FootStageMode(!is10FootStageModeEnabled) }
                                            )

                                            // 3. Stage Font Scale Direct Stepper
                                            val fontScales = listOf(1.0f, 1.20f, 1.35f, 1.50f)
                                            val scaleLabel = when {
                                                concertFontScale <= 1.05f -> "100% Normal"
                                                concertFontScale <= 1.25f -> "120% Concert"
                                                concertFontScale <= 1.40f -> "135% Huge TV"
                                                else -> "150% Giant"
                                            }
                                            CompactSettingRow(
                                                title = "Stage Display Scale",
                                                valueText = scaleLabel,
                                                valueColor = Color(0xFF29B6F6),
                                                onPrevious = {
                                                    val curIdx = fontScales.indexOfFirst { kotlin.math.abs(it - concertFontScale) < 0.08f }.coerceAtLeast(0)
                                                    val newIdx = (curIdx - 1 + fontScales.size) % fontScales.size
                                                    onConcertFontScaleChange(fontScales[newIdx])
                                                },
                                                onNext = {
                                                    val curIdx = fontScales.indexOfFirst { kotlin.math.abs(it - concertFontScale) < 0.08f }.coerceAtLeast(0)
                                                    val newIdx = (curIdx + 1) % fontScales.size
                                                    onConcertFontScaleChange(fontScales[newIdx])
                                                }
                                            )

                                            // 4. Teleprompter Lyrics Sub-Panel Action
                                            DrawerActionRow(
                                                title = "🎨 Teleprompter Lyric Styling",
                                                actionText = "CUSTOMIZE ›",
                                                accentColor = NeonPink,
                                                onClick = { activeSettingsCover = "LYRICS" }
                                            )
                                        }
                                    }
                                }

                                // ═══════════════════════════════════════════
                                // CARD 2: 🎙️ AUDIO & VOCALS
                                // ═══════════════════════════════════════════
                                item {
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = Color.Black.copy(alpha = 0.30f)),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, Color(0xFF00E676).copy(alpha = 0.40f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                            ) {
                                                Icon(Icons.Filled.Mic, contentDescription = null, tint = Color(0xFF00E676), modifier = Modifier.size(14.dp))
                                                Text(
                                                    text = "🎙️ AUDIO & VOCALS",
                                                    color = Color(0xFF00E676),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = 0.5.sp
                                                )
                                            }

                                            // 1. Microphone & Vocal Reverb Sub-Panel Action
                                            DrawerActionRow(
                                                title = "🎤 Mic & Reverb FX Engine",
                                                actionText = if (isMicEnabled) "LIVE (100%) ›" else "MUTED ›",
                                                accentColor = if (isMicEnabled) VividNeonGreen else TextMuted,
                                                onClick = { activeSettingsCover = "MIC" }
                                            )

                                            // 2. Melody Guide Mode Stepper
                                            val melodyColor = when (melodyGuideMode) {
                                                MelodyGuideMode.OFF -> TextMuted
                                                MelodyGuideMode.SOFT -> Color(0xFF29B6F6)
                                                MelodyGuideMode.FULL -> Color(0xFF00E676)
                                                MelodyGuideMode.AUTO -> Color(0xFFFFB300)
                                            }
                                            CompactSettingRow(
                                                title = "Guide Melody Voice",
                                                valueText = melodyGuideMode.name,
                                                valueColor = melodyColor,
                                                onPrevious = {
                                                    val prev = when (melodyGuideMode) {
                                                        MelodyGuideMode.OFF -> MelodyGuideMode.AUTO
                                                        MelodyGuideMode.SOFT -> MelodyGuideMode.OFF
                                                        MelodyGuideMode.FULL -> MelodyGuideMode.SOFT
                                                        MelodyGuideMode.AUTO -> MelodyGuideMode.FULL
                                                    }
                                                    onMelodyGuideModeChange(prev)
                                                },
                                                onNext = {
                                                    val next = melodyGuideMode.next()
                                                    onMelodyGuideModeChange(next)
                                                }
                                            )

                                            // 3. Soft Guide Volume Stepper (Conditional)
                                            if (melodyGuideMode == MelodyGuideMode.SOFT || melodyGuideMode == MelodyGuideMode.AUTO) {
                                                val volumeSteps = listOf(0.15f, 0.25f, 0.35f, 0.50f, 0.65f)
                                                val currentPct = (customMelodyVolume * 100).toInt()
                                                CompactSettingRow(
                                                    title = "Soft Guide Volume",
                                                    valueText = "$currentPct%",
                                                    valueColor = Color(0xFF29B6F6),
                                                    onPrevious = {
                                                        val curIdx = volumeSteps.indexOfFirst { kotlin.math.abs(it - customMelodyVolume) < 0.06f }.coerceAtLeast(0)
                                                        val newIdx = (curIdx - 1 + volumeSteps.size) % volumeSteps.size
                                                        onCustomMelodyVolumeChange(volumeSteps[newIdx])
                                                    },
                                                    onNext = {
                                                        val curIdx = volumeSteps.indexOfFirst { kotlin.math.abs(it - customMelodyVolume) < 0.06f }.coerceAtLeast(0)
                                                        val newIdx = (curIdx + 1) % volumeSteps.size
                                                        onCustomMelodyVolumeChange(volumeSteps[newIdx])
                                                    }
                                                )
                                            }

                                            // 4. Accompaniment Master Volume Stepper
                                            val volSteps = listOf(0.40f, 0.50f, 0.60f, 0.70f, 0.80f, 0.90f, 1.0f)
                                            val volPct = (accompanimentVolume * 100).toInt()
                                            CompactSettingRow(
                                                title = "Master Music Track",
                                                valueText = "$volPct%",
                                                valueColor = VividNeonGreen,
                                                onPrevious = {
                                                    val curIdx = volSteps.indexOfFirst { kotlin.math.abs(it - accompanimentVolume) < 0.06f }.coerceAtLeast(0)
                                                    val newIdx = (curIdx - 1 + volSteps.size) % volSteps.size
                                                    onAccompanimentVolumeChange(volSteps[newIdx])
                                                },
                                                onNext = {
                                                    val curIdx = volSteps.indexOfFirst { kotlin.math.abs(it - accompanimentVolume) < 0.06f }.coerceAtLeast(0)
                                                    val newIdx = (curIdx + 1) % volSteps.size
                                                    onAccompanimentVolumeChange(volSteps[newIdx])
                                                }
                                            )

                                            // 5. MIDI Music Reverb Stepper
                                            val revSteps = listOf(0.0f, 0.15f, 0.35f, 0.55f, 0.75f)
                                            val revLabel = when {
                                                midiReverbLevel <= 0.05f -> "OFF (0%)"
                                                midiReverbLevel <= 0.20f -> "Light (15%)"
                                                midiReverbLevel <= 0.45f -> "Concert (35%)"
                                                midiReverbLevel <= 0.65f -> "Hall (55%)"
                                                else -> "Deep (75%)"
                                            }
                                            CompactSettingRow(
                                                title = "MIDI Music Reverb",
                                                valueText = revLabel,
                                                valueColor = NeonCyan,
                                                onPrevious = {
                                                    val curIdx = revSteps.indexOfFirst { kotlin.math.abs(it - midiReverbLevel) < 0.08f }.coerceAtLeast(0)
                                                    val newIdx = (curIdx - 1 + revSteps.size) % revSteps.size
                                                    onMidiReverbLevelChange(revSteps[newIdx])
                                                },
                                                onNext = {
                                                    val curIdx = revSteps.indexOfFirst { kotlin.math.abs(it - midiReverbLevel) < 0.08f }.coerceAtLeast(0)
                                                    val newIdx = (curIdx + 1) % revSteps.size
                                                    onMidiReverbLevelChange(revSteps[newIdx])
                                                }
                                            )

                                            // 6. Smart Vocal Music Ducking Stepper
                                            CompactSettingRow(
                                                title = "Vocal Auto Ducking",
                                                valueText = if (isVocalDuckingEnabled) "ON (-12%)" else "OFF",
                                                valueColor = if (isVocalDuckingEnabled) VividNeonGreen else TextMuted,
                                                onPrevious = { onToggleVocalDucking(!isVocalDuckingEnabled) },
                                                onNext = { onToggleVocalDucking(!isVocalDuckingEnabled) }
                                            )

                                            // 7. Audio Engine Selector (BASSMIDI Default vs RustySynth Beta vs Native Sonivox)
                                            CompactSettingRow(
                                                title = "Audio Engine",
                                                valueText = when (synthEngineType) {
                                                    SynthesizerEngineType.BASSMIDI_HD -> "BASSMIDI"
                                                    SynthesizerEngineType.RUSTYSYNTH_BETA -> "RUSTY SYNTH (BETA)"
                                                    SynthesizerEngineType.SONIVOX_NATIVE -> "NATIVE (Sonivox)"
                                                },
                                                valueColor = when (synthEngineType) {
                                                    SynthesizerEngineType.BASSMIDI_HD -> NeonGold
                                                    SynthesizerEngineType.RUSTYSYNTH_BETA -> VividNeonGreen
                                                    SynthesizerEngineType.SONIVOX_NATIVE -> Color(0xFF29B6F6)
                                                },
                                                onPrevious = {
                                                    val all = SynthesizerEngineType.entries
                                                    val idx = all.indexOf(synthEngineType).coerceAtLeast(0)
                                                    val next = all[(idx - 1 + all.size) % all.size]
                                                    onSynthEngineChange(next)
                                                },
                                                onNext = {
                                                    val all = SynthesizerEngineType.entries
                                                    val idx = all.indexOf(synthEngineType).coerceAtLeast(0)
                                                    val next = all[(idx + 1) % all.size]
                                                    onSynthEngineChange(next)
                                                }
                                            )

                                            // 8. Output Volume Booster (When BASSMIDI or RustySynth is active)
                                            if (synthEngineType == SynthesizerEngineType.BASSMIDI_HD || synthEngineType == SynthesizerEngineType.RUSTYSYNTH_BETA) {
                                                CompactSettingRow(
                                                    title = "BASS Output Boost",
                                                    valueText = "${(bassMidiGain * 100).toInt()}%${if (bassMidiGain >= 2.0f) " (MAX)" else ""}",
                                                    valueColor = if (bassMidiGain >= 2.0f) NeonCyan else NeonGold,
                                                    onPrevious = {
                                                        val next = (bassMidiGain - 0.15f).coerceIn(0.80f, 2.50f)
                                                        onBassMidiGainChange(next)
                                                    },
                                                    onNext = {
                                                        val next = (bassMidiGain + 0.15f).coerceIn(0.80f, 2.50f)
                                                        onBassMidiGainChange(next)
                                                    }
                                                )
                                            }

                                            // 9. RustySynth (Beta) Telemetry, Polyphony, Buffer Profile & Audio Panic
                                            if (synthEngineType == SynthesizerEngineType.RUSTYSYNTH_BETA) {
                                                val activeSfLabel = rustTelemetry.activeSoundFontName
                                                    .ifBlank { soundFontManager?.getActiveSoundFont()?.name ?: "Default" }
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(VividNeonGreen.copy(alpha = 0.10f))
                                                        .border(1.dp, VividNeonGreen.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Text(
                                                        text = "SF: $activeSfLabel • ${rustTelemetry.sampleRateHz} Hz • ${rustTelemetry.maxPolyphony}v • ${rustTelemetry.bufferProfile.shortLabel}",
                                                        color = VividNeonGreen,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    if (rustTelemetry.isSoundFontLoading) {
                                                        Text(
                                                            text = "⏳ Loading ${rustTelemetry.loadingSoundFontName ?: "SoundFont"}...",
                                                            color = NeonGold,
                                                            fontSize = 9.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        LinearProgressIndicator(
                                                            color = NeonGold,
                                                            trackColor = Color.White.copy(alpha = 0.12f),
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .height(2.dp)
                                                        )
                                                    }
                                                }

                                                val polyOptions = RustAudioBufferProfile.SUPPORTED_POLYPHONY_OPTIONS
                                                CompactSettingRow(
                                                    title = "Rust Polyphony",
                                                    valueText = "${rustTelemetry.maxPolyphony} Voices",
                                                    valueColor = VividNeonGreen,
                                                    onPrevious = {
                                                        val idx = polyOptions.indexOf(rustTelemetry.maxPolyphony).coerceAtLeast(0)
                                                        val prev = polyOptions[(idx - 1 + polyOptions.size) % polyOptions.size]
                                                        onRustMaxPolyphonyChange(prev)
                                                    },
                                                    onNext = {
                                                        val idx = polyOptions.indexOf(rustTelemetry.maxPolyphony).coerceAtLeast(0)
                                                        val next = polyOptions[(idx + 1) % polyOptions.size]
                                                        onRustMaxPolyphonyChange(next)
                                                    }
                                                )

                                                CompactSettingRow(
                                                    title = "Rust Buffer Profile",
                                                    valueText = rustTelemetry.bufferProfile.shortLabel,
                                                    valueColor = NeonCyan,
                                                    onPrevious = {
                                                        onRustBufferProfileChange(rustTelemetry.bufferProfile.previous())
                                                    },
                                                    onNext = {
                                                        onRustBufferProfileChange(rustTelemetry.bufferProfile.next())
                                                    }
                                                )

                                                CompactSettingRow(
                                                    title = "Rust Sample Rate",
                                                    valueText = "${rustTelemetry.sampleRateHz} Hz",
                                                    valueColor = NeonGold,
                                                    onPrevious = {
                                                        val nextRate = if (rustTelemetry.sampleRateHz == 48000) 44100 else 48000
                                                        onRustSampleRateChange(nextRate)
                                                    },
                                                    onNext = {
                                                        val nextRate = if (rustTelemetry.sampleRateHz == 48000) 44100 else 48000
                                                        onRustSampleRateChange(nextRate)
                                                    }
                                                )

                                                DrawerActionRow(
                                                    title = "🔇 Audio Panic (Silence Stuck Notes)",
                                                    actionText = "PANIC ›",
                                                    accentColor = NeonPink,
                                                    onClick = onRustAudioPanic
                                                )
                                            }
                                        }
                                    }
                                }

                                // ═══════════════════════════════════════════
                                // CARD 3: 📱 PARTY & SYSTEM
                                // ═══════════════════════════════════════════
                                item {
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = Color.Black.copy(alpha = 0.30f)),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, NeonGold.copy(alpha = 0.40f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                            ) {
                                                Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = NeonGold, modifier = Modifier.size(14.dp))
                                                Text(
                                                    text = "📱 PARTY & SYSTEM",
                                                    color = NeonGold,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = 0.5.sp
                                                )
                                            }

                                            // 1. Scoring Difficulty Stepper
                                            CompactSettingRow(
                                                title = "Scoring Difficulty",
                                                valueText = scoringDifficulty.name,
                                                valueColor = when (scoringDifficulty) {
                                                    ScoringDifficulty.EASY -> Color(0xFF00E676)
                                                    ScoringDifficulty.NORMAL -> Color(0xFF29B6F6)
                                                    ScoringDifficulty.HARD -> Color(0xFFFFB300)
                                                },
                                                onPrevious = {
                                                    val entries = ScoringDifficulty.entries
                                                    val newIdx = (scoringDifficulty.ordinal - 1 + entries.size) % entries.size
                                                    onScoringDifficultyChange(entries[newIdx])
                                                },
                                                onNext = {
                                                    val entries = ScoringDifficulty.entries
                                                    val newIdx = (scoringDifficulty.ordinal + 1) % entries.size
                                                    onScoringDifficultyChange(entries[newIdx])
                                                }
                                            )

                                            // 2. Live Pitch Guide Ribbon Stepper
                                            CompactSettingRow(
                                                title = "Live Pitch Ribbon",
                                                valueText = if (isPitchGuideEnabled) "ON" else "OFF",
                                                valueColor = if (isPitchGuideEnabled) VividNeonGreen else TextMuted,
                                                onPrevious = { onTogglePitchGuide(!isPitchGuideEnabled) },
                                                onNext = { onTogglePitchGuide(!isPitchGuideEnabled) }
                                            )

                                            // 3. Wireless Web Remote Sub-Panel Action
                                            DrawerActionRow(
                                                title = "📱 Web Remote & Admin Pass",
                                                actionText = "SECURITY ›",
                                                accentColor = NeonCyan,
                                                onClick = { activeSettingsCover = "WEBREMOTE" }
                                            )

                                            // 4. SoundFonts Manager Sub-Panel Action
                                            DrawerActionRow(
                                                title = "🔊 SoundFont Banks (.SF2)",
                                                actionText = "MANAGE ›",
                                                accentColor = NeonPurple,
                                                onClick = { activeSettingsCover = "SOUNDFONTS" }
                                            )

                                            // 5. USB Storage & Catalogs Action
                                            DrawerActionRow(
                                                title = "💾 USB Storage & Catalogs",
                                                actionText = "SONGBOOK ›",
                                                accentColor = VividNeonGreen,
                                                onClick = { activeSettingsCover = "USB" }
                                            )

                                            // 6. Hall of Fame Leaderboard Action
                                            DrawerActionRow(
                                                title = "🏆 Hall of Fame Best Singers",
                                                actionText = "LEADERBOARD ›",
                                                accentColor = NeonGold,
                                                onClick = { onOpenLeaderboard() }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Single Compact Arcade Setting Row with < Value > Stepper.
 * Fully navigable via D-Pad Left/Right and clickable.
 */
@Composable
fun CompactSettingRow(
    title: String,
    valueText: String,
    modifier: Modifier = Modifier,
    valueColor: Color = NeonCyan,
    onPrevious: () -> Unit,
    onNext: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (isFocused) Color(0xFF283750) else Color(0xFF161E2E))
            .border(
                width = if (isFocused) 1.5.dp else 1.dp,
                color = if (isFocused) NeonCyan else Color(0xFF222D42),
                shape = RoundedCornerShape(8.dp)
            )
            .onKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    when (event.key) {
                        Key.DirectionLeft -> {
                            onPrevious()
                            true
                        }
                        Key.DirectionRight, Key.DirectionCenter, Key.Enter -> {
                            onNext()
                            true
                        }
                        else -> false
                    }
                } else false
            }
            .focusable(interactionSource = interactionSource)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            color = SoftWhite,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = PoppinsFontFamily,
            modifier = Modifier.weight(1f, fill = false),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Left Chevron Arrow
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .clickable { onPrevious() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "‹",
                    color = valueColor.copy(alpha = 0.85f),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = valueText,
                color = valueColor,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = PoppinsFontFamily,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(min = 60.dp)
            )

            // Right Chevron Arrow
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .clickable { onNext() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "›",
                    color = valueColor.copy(alpha = 0.85f),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Single Action Row with clickable arrow for sub-panels and dialogs.
 */
@Composable
fun DrawerActionRow(
    title: String,
    actionText: String = "OPEN ›",
    modifier: Modifier = Modifier,
    accentColor: Color = NeonCyan,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (isFocused) accentColor.copy(alpha = 0.30f) else Color(0xFF161E2E))
            .border(
                width = if (isFocused) 1.5.dp else 1.dp,
                color = if (isFocused) NeonGold else Color(0xFF222D42),
                shape = RoundedCornerShape(8.dp)
            )
            .onKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && (event.key == Key.DirectionRight || event.key == Key.DirectionCenter || event.key == Key.Enter)) {
                    onClick()
                    true
                } else false
            }
            .clickable(interactionSource = interactionSource, indication = null) { onClick() }
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = if (isFocused) Color.White else SoftWhite,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = PoppinsFontFamily,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = actionText,
            color = if (isFocused) NeonGold else accentColor,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = PoppinsFontFamily
        )
    }
}
