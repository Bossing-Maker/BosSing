package com.example.midikaraokeplayer.ui

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.isActive
import com.example.midikaraokeplayer.model.LiveReaction
import com.example.midikaraokeplayer.model.LiveGreeting
import com.example.midikaraokeplayer.model.LiveGreetingType
import com.example.midikaraokeplayer.ui.component.BosSingAutoDownloaderDialog
import com.example.midikaraokeplayer.ui.component.KaraokeDuetBattleMinimalOverlay
import com.example.midikaraokeplayer.ui.component.KaraokeDuetBattleScoreBarOverlay
import com.example.midikaraokeplayer.ui.component.KaraokeLiveReactionsOverlay
import com.example.midikaraokeplayer.ui.component.KaraokeLiveGreetingMarqueeBanner
import com.example.midikaraokeplayer.ui.component.KaraokeUpNextAlertBanner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.midikaraokeplayer.model.MelodyGuideMode
import com.example.midikaraokeplayer.model.MidiFileMetadata
import com.example.midikaraokeplayer.model.RustAudioBufferProfile
import com.example.midikaraokeplayer.model.RustAudioTelemetry
import com.example.midikaraokeplayer.model.SoundFontInfo
import com.example.midikaraokeplayer.model.SoundFontSource
import com.example.midikaraokeplayer.player.DjSoundboardManager
import com.example.midikaraokeplayer.player.MidiAudioPlayer
import com.example.midikaraokeplayer.player.PlaybackState
import com.example.midikaraokeplayer.player.SoundFontManager
import com.example.midikaraokeplayer.ui.theme.DeviceType
import com.example.midikaraokeplayer.ui.theme.KaraokeBorderNeon
import com.example.midikaraokeplayer.ui.theme.KaraokeDarkBackground
import com.example.midikaraokeplayer.ui.theme.KaraokeSurfaceDark
import com.example.midikaraokeplayer.ui.theme.KaraokeSurfaceVariant
import com.example.midikaraokeplayer.ui.theme.LyricActiveCyan
import com.example.midikaraokeplayer.ui.theme.LyricActivePink
import com.example.midikaraokeplayer.ui.theme.LyricInactive
import com.example.midikaraokeplayer.ui.theme.CoolGray
import com.example.midikaraokeplayer.ui.theme.KaraokeTheme
import com.example.midikaraokeplayer.ui.theme.ElectricBlue
import com.example.midikaraokeplayer.ui.theme.MidnightNavyBackground
import com.example.midikaraokeplayer.ui.theme.MidnightNavyButton
import com.example.midikaraokeplayer.ui.theme.MidnightNavyPanel
import com.example.midikaraokeplayer.ui.theme.MidiKaraokePlayerTheme
import com.example.midikaraokeplayer.ui.theme.MutedBorder
import com.example.midikaraokeplayer.ui.theme.NeonBlue
import com.example.midikaraokeplayer.ui.theme.NeonCyan
import com.example.midikaraokeplayer.ui.theme.NeonGold
import com.example.midikaraokeplayer.ui.theme.NeonGreen
import com.example.midikaraokeplayer.ui.theme.NeonPink
import com.example.midikaraokeplayer.ui.theme.NeonPurple
import com.example.midikaraokeplayer.ui.theme.PoppinsFontFamily
import com.example.midikaraokeplayer.ui.theme.SoftWhite
import com.example.midikaraokeplayer.ui.theme.TextMuted
import com.example.midikaraokeplayer.ui.theme.TextWhite
import com.example.midikaraokeplayer.ui.theme.VividNeonGreen
import android.net.Uri
import android.view.LayoutInflater
import androidx.annotation.OptIn
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.midikaraokeplayer.R
import com.example.midikaraokeplayer.library.SongLibraryManager
import com.example.midikaraokeplayer.library.SongbookExporter
import com.example.midikaraokeplayer.model.LyricLine
import com.example.midikaraokeplayer.model.SongItem
import com.example.midikaraokeplayer.model.SongMediaType
import com.example.midikaraokeplayer.model.VideoBackgroundInfo
import com.example.midikaraokeplayer.lyrics.LyricsManager
import com.example.midikaraokeplayer.model.LyricsData
import com.example.midikaraokeplayer.model.LyricsSource
import com.example.midikaraokeplayer.model.SongLibraryTab
import com.example.midikaraokeplayer.ui.component.BackgroundVideoDialog
import com.example.midikaraokeplayer.ui.component.KaraokeLyricLineView
import com.example.midikaraokeplayer.ui.component.KaraokeRollingLyricsView
import com.example.midikaraokeplayer.ui.component.KaraokeSongIntroSplash
import com.example.midikaraokeplayer.ui.component.SongIntroTimingHelper
import com.example.midikaraokeplayer.ui.component.KaraokeDialOverlay
import com.example.midikaraokeplayer.ui.component.KaraokeKeypadDeck
import com.example.midikaraokeplayer.player.BgvManager
import com.example.midikaraokeplayer.player.KaraokeMicEngine
import com.example.midikaraokeplayer.player.VocalReverbPreset
import com.example.midikaraokeplayer.player.MelodyNote
import com.example.midikaraokeplayer.player.MidiMelodyExtractor
import com.example.midikaraokeplayer.player.PitchDetector
import com.example.midikaraokeplayer.player.PitchResult
import com.example.midikaraokeplayer.player.ScoreSoundManager
import com.example.midikaraokeplayer.player.KaraokePerformanceRecorder
import com.example.midikaraokeplayer.player.ButtonVoiceSoundManager
import com.example.midikaraokeplayer.player.KaraokeCountdownManager
import com.example.midikaraokeplayer.player.InstrumentalCountdownTimingHelper
import com.example.midikaraokeplayer.player.InstrumentalCountdownState
import com.example.midikaraokeplayer.ui.component.KaraokeCountdownOverlay
import com.example.midikaraokeplayer.ui.component.KaraokeInstrumentalBadge
import com.example.midikaraokeplayer.server.KaraokeHttpServer
import com.example.midikaraokeplayer.player.LeaderboardManager
import com.example.midikaraokeplayer.player.CrowdRatingManager
import com.example.midikaraokeplayer.ui.component.KaraokeLeaderboardDialog
import com.example.midikaraokeplayer.ui.component.KaraokeRouletteDialog
import com.example.midikaraokeplayer.ui.component.PartyGameMode
import com.example.midikaraokeplayer.ui.component.RouletteDare
import androidx.compose.material.icons.filled.Casino
import com.example.midikaraokeplayer.ui.component.KaraokePitchGuide
import com.example.midikaraokeplayer.ui.component.KaraokeQrRemoteDialog
import com.example.midikaraokeplayer.ui.component.KaraokeScoreDialog
import com.example.midikaraokeplayer.model.BattleHelper
import com.example.midikaraokeplayer.model.BattleMatch
import com.example.midikaraokeplayer.ui.component.KaraokeSideDrawer
import com.example.midikaraokeplayer.ui.component.LyricsDialog
import com.example.midikaraokeplayer.ui.component.SongLibraryDialog
import com.example.midikaraokeplayer.util.MidiFileHelper
import com.example.midikaraokeplayer.util.MidiTransposer
import com.example.midikaraokeplayer.util.VideoFileHelper
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import com.example.midikaraokeplayer.model.LyricSettings
import com.example.midikaraokeplayer.model.ScoringDifficulty
import com.example.midikaraokeplayer.model.SynthesizerEngineType
import com.example.midikaraokeplayer.player.LyricSettingsManager
import com.example.midikaraokeplayer.ui.component.LyricFontSizeDialog
import com.example.midikaraokeplayer.ui.component.LyricFontSelectionDialog
import com.example.midikaraokeplayer.ui.component.LyricHighlightColorDialog
import com.example.midikaraokeplayer.ui.component.LyricOutlineThicknessDialog
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

private fun normalizeSinger(raw: String): String {
    return raw.trim()
        .replace(Regex("^[^a-zA-Z0-9]+"), "")
        .replace(Regex("[^a-zA-Z0-9]+$"), "")
        .trim()
        .lowercase()
}

/**
 * Phase 7 — Karaoke Screen with Synchronized Lyrics System (.lrc & embedded MIDI)
 * Supports:
 * - Real-time MIDI synthesizer playback
 * - Embedded MIDI lyric event extraction (Meta 0x05 / 0x01)
 * - External .LRC file loading with multi-language Unicode & timing fine-tuning
 * - Looping background MP4 video playback (muted during MIDI playback)
 * - SoundFont bank inspection and selection (.sf2/.sf3)
 * - Dynamic SoundFont, BGV, and Lyrics header chips & dialogs
 */
@OptIn(UnstableApi::class)
@Composable
fun KaraokeScreen(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var partyReservationBanner by remember { mutableStateOf<String?>(null) }
    var reservationBannerJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    // SoundFont Bank Manager
    val soundFontManager = remember { SoundFontManager(context) }

    LaunchedEffect(Unit) {
        coroutineScope.launch(Dispatchers.IO) {
            com.example.midikaraokeplayer.util.BosSingDirectoryManager.ensureAllDirectoriesAndReadmesExist(context)
        }
    }
    var activeSoundFont by remember { mutableStateOf(soundFontManager.getActiveSoundFont()) }
    var showSoundFontDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }

    // Lyric Display Settings Manager & States
    val lyricSettingsManager = remember { LyricSettingsManager(context) }
    val lyricSettings by lyricSettingsManager.settings.collectAsState()
    val lyricFontFamily = remember(lyricSettings) { lyricSettingsManager.resolveFontFamily(lyricSettings) }

    var showHighlightColorDialog by remember { mutableStateOf(false) }
    var showOutlineThicknessDialog by remember { mutableStateOf(false) }
    var showFontSizeDialog by remember { mutableStateOf(false) }
    var showFontSelectionDialog by remember { mutableStateOf(false) }
    var showChangePassDialog by remember { mutableStateOf(false) }

    // Phase 15: Score & Cheer Sound Manager
    val scoreSoundManager = remember { ScoreSoundManager(context) }
    var scoringDifficulty by remember { mutableStateOf(scoreSoundManager.difficulty) }
    var showScoreDialog by remember { mutableStateOf(false) }
    var currentSongScore by remember { mutableIntStateOf(0) }
    var scoredSongTitle by remember { mutableStateOf("") }
    var userErrorMessage by remember { mutableStateOf<String?>(null) }

    // Numeric Keypad Button Voice Sound Manager (0-9)
    val buttonVoiceSoundManager = remember { ButtonVoiceSoundManager(context) }

    // Phase 33: DJ Soundboard Deck Manager for Wireless Mobile Remote
    val djSoundboardManager = remember { DjSoundboardManager(context, scoreSoundManager) }

    // BosSing Custom Countdown Image Manager (/sdcard/BosSing/CountDown/ or drawables fallback)
    val countdownManager = remember { KaraokeCountdownManager(context) }

    // Phase 16: Live Karaoke Microphone Engine with Digital Echo DSP
    val micEngine = remember { KaraokeMicEngine() }
    val micLifecycleExecutor = remember {
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "KaraokeMicLifecycle").apply { isDaemon = true }
        }
    }
    val micLifecycleDispatcher = remember(micLifecycleExecutor) { micLifecycleExecutor.asCoroutineDispatcher() }
    val performanceRecorder = remember { KaraokePerformanceRecorder(context) }
    var isRecordingActive by remember { mutableStateOf(false) }
    micEngine.performanceRecorder = performanceRecorder

    // Phase 17: Real-Time Pitch Detection & Singing Pitch Visualizer
    val karaokePrefs = remember { context.getSharedPreferences("KaraokeSettings", Context.MODE_PRIVATE) }
    var isMicEnabled by remember { mutableStateOf(false) }
    var wasMicEnabledBeforePause by remember { mutableStateOf(false) }
    var micVolume by remember { mutableFloatStateOf(karaokePrefs.getFloat("mic_volume", 1.0f)) }
    var echoLevel by remember { mutableFloatStateOf(karaokePrefs.getFloat("mic_echo_level", 0.40f)) }
    var vocalPreset by remember { mutableStateOf(micEngine.vocalPreset) }
    var isNoiseGateEnabled by remember { mutableStateOf(micEngine.isNoiseGateEnabled) }
    var isTonePresenceEnabled by remember { mutableStateOf(micEngine.isTonePresenceEnabled) }
    var midiReverbLevel by remember { mutableFloatStateOf(karaokePrefs.getFloat("midi_reverb_level", 0.35f)) }
    var isVocalDuckingEnabled by remember { mutableStateOf(karaokePrefs.getBoolean("is_vocal_ducking_enabled", true)) }
    var synthEngineType by remember {
        mutableStateOf(
            SynthesizerEngineType.fromId(
                karaokePrefs.getString("synth_engine_type", SynthesizerEngineType.BASSMIDI_HD.id)
            )
        )
    }
    var bassMidiGain by remember {
        mutableFloatStateOf(karaokePrefs.getFloat("bassmidi_gain_multiplier", 1.45f))
    }

    // Option E: Background Video Dimmer & Contrast Scrim Engine
    var bgvDimmerLevel by remember {
        mutableFloatStateOf(karaokePrefs.getFloat("bgv_dimmer_level", 0.40f))
    }
    val onBgvDimmerLevelChange: (Float) -> Unit = { level ->
        val clamped = level.coerceIn(0.0f, 0.80f)
        bgvDimmerLevel = clamped
        karaokePrefs.edit().putFloat("bgv_dimmer_level", clamped).apply()
    }
    var isPitchGuideEnabled by remember {
        mutableStateOf(karaokePrefs.getBoolean("is_pitch_guide_enabled", true))
    }
    var melodyNotes by remember { mutableStateOf<List<MelodyNote>>(emptyList()) }
    var pitchMatchedFrames by remember { mutableIntStateOf(0) }
    var totalVoicedFrames by remember { mutableIntStateOf(0) }
    var battleS1VoicedFrames by remember { mutableIntStateOf(0) }
    var battleS1MatchedFrames by remember { mutableIntStateOf(0) }
    var battleS2VoicedFrames by remember { mutableIntStateOf(0) }
    var battleS2MatchedFrames by remember { mutableIntStateOf(0) }
    val lastActivePlaybackPositionMs = remember { AtomicLong(0L) }
    var hasStoragePermission by remember {
        mutableStateOf(com.example.midikaraokeplayer.util.GDriveDownloaderManager.hasAllFilesAccess(context))
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            coroutineScope.launch(micLifecycleDispatcher) {
                if (!micEngine.isRunning.get()) {
                    micEngine.start(context)
                }
            }
            coroutineScope.launch {
                snackbarHostState.showSnackbar("🎤 Live Pitch Guide Microphone Ready")
            }
        } else {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Microphone permission needed for Live Pitch Guide & Scoring.")
            }
        }
    }

    LaunchedEffect(isMicEnabled) {
        if (isMicEnabled && micEngine.hasPermission(context)) {
            val res = withContext(micLifecycleDispatcher) {
                if (!micEngine.isRunning.get()) micEngine.start(context) else Result.success(Unit)
            }
            if (res.isSuccess && isMicEnabled) {
                micEngine.isMicEnabled = true
            }
        }
    }

    // MIDI synthesizer audio player instance
    val midiPlayer = remember { MidiAudioPlayer(context, coroutineScope) }
    val playbackState by midiPlayer.state.collectAsState()
    val rustTelemetry by midiPlayer.rustTelemetry.collectAsState()
    val audioRouteInfo by midiPlayer.audioRouteInfo.collectAsState()

    LaunchedEffect(micEngine, midiPlayer) {
        micEngine.micVolume = micVolume
        micEngine.echoLevel = echoLevel
        midiPlayer.midiReverbLevel = midiReverbLevel
        midiPlayer.isVocalDuckingEnabled = isVocalDuckingEnabled
        midiPlayer.bassMidiGainMultiplier = bassMidiGain
        midiPlayer.synthEngineType = synthEngineType
        midiPlayer.soundFontManager = soundFontManager
    }

    val onToggleMic: (Boolean) -> Unit = { enable ->
        if (enable) {
            if (micEngine.hasPermission(context)) {
                coroutineScope.launch {
                    val startRes = withContext(micLifecycleDispatcher) {
                        if (!micEngine.isRunning.get()) micEngine.start(context) else Result.success(Unit)
                    }
                    if (startRes.isSuccess) {
                        micEngine.isMicEnabled = true
                        isMicEnabled = true
                        karaokePrefs.edit().putBoolean("is_mic_enabled", true).apply()
                        val currentRoute = audioRouteInfo
                        if (currentRoute.isBluetoothOutput) {
                            val btName = currentRoute.deviceName?.takeIf { it.isNotBlank() } ?: "BT Audio"
                            snackbarHostState.showSnackbar("🎧 Bluetooth speaker detected ($btName) — watch for echo if mic monitor is high")
                        } else {
                            snackbarHostState.showSnackbar("🎤 Karaoke Microphone & Echo ON")
                        }
                    } else {
                        userErrorMessage = startRes.exceptionOrNull()?.localizedMessage ?: "Failed to start microphone."
                    }
                }
            } else {
                micPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
            }
        } else {
            micEngine.isMicEnabled = false
            isMicEnabled = false
            karaokePrefs.edit().putBoolean("is_mic_enabled", false).apply()
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Microphone Muted")
            }
        }
    }

    val onMicVolumeChange: (Float) -> Unit = { vol ->
        micVolume = vol
        micEngine.micVolume = vol
        karaokePrefs.edit().putFloat("mic_volume", vol).apply()
    }

    val onEchoLevelChange: (Float) -> Unit = { echo ->
        echoLevel = echo
        micEngine.echoLevel = echo
        karaokePrefs.edit().putFloat("mic_echo_level", echo).apply()
    }

    val onVocalPresetChange: (VocalReverbPreset) -> Unit = { preset ->
        vocalPreset = preset
        micEngine.vocalPreset = preset
    }

    val onNoiseGateToggle: (Boolean) -> Unit = { enabled ->
        isNoiseGateEnabled = enabled
        micEngine.isNoiseGateEnabled = enabled
    }

    val onTonePresenceToggle: (Boolean) -> Unit = { enabled ->
        isTonePresenceEnabled = enabled
        micEngine.isTonePresenceEnabled = enabled
    }

    val onBassMidiGainChange: (Float) -> Unit = { newGain ->
        val clamped = newGain.coerceIn(0.80f, 2.50f)
        bassMidiGain = clamped
        karaokePrefs.edit().putFloat("bassmidi_gain_multiplier", clamped).apply()
        midiPlayer.bassMidiGainMultiplier = clamped
    }

    val onRustMaxPolyphonyChange: (Int) -> Unit = { voices ->
        midiPlayer.setRustMaxPolyphony(voices)
    }

    val onRustBufferProfileChange: (RustAudioBufferProfile) -> Unit = { profile ->
        midiPlayer.setRustBufferProfile(profile)
    }

    val onRustSampleRateChange: (Int) -> Unit = { rateHz ->
        midiPlayer.setRustSampleRate(rateHz)
    }

    val onRustAudioPanic: () -> Unit = {
        midiPlayer.triggerAudioPanic()
        coroutineScope.launch {
            snackbarHostState.showSnackbar("🔇 Audio Panic sent (All Notes Off)")
        }
    }

    // Start real-time vocal pitch engine on startup if permission is already granted
    LaunchedEffect(Unit) {
        if (micEngine.hasPermission(context)) {
            withContext(micLifecycleDispatcher) {
                if (!micEngine.isRunning.get()) {
                    micEngine.start(context)
                }
            }
        } else {
            micPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(midiPlayer) {
        midiPlayer.positionMsFlow.collect { pos ->
            if (pos > 0L) {
                lastActivePlaybackPositionMs.set(pos)
            }
        }
    }

    // Song Library & Karaoke Reservation Queue (Phase 9)
    val songLibraryManager = remember { SongLibraryManager(context) }

    // Phase 11: Lifecycle-aware MIDI synthesizer resource management
    val lifecycleOwner = LocalLifecycleOwner.current
    var isAppInForeground by remember { mutableStateOf(true) }
    val isAppForegroundAtomic = remember { AtomicBoolean(true) }
    val songLoadGeneration = remember { AtomicLong(0L) }
    val playbackModGeneration = remember { AtomicLong(0L) }

    DisposableEffect(lifecycleOwner, midiPlayer, scoreSoundManager, micEngine, buttonVoiceSoundManager, djSoundboardManager, songLibraryManager) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> {
                    isAppInForeground = true
                    isAppForegroundAtomic.set(true)
                    hasStoragePermission = com.example.midikaraokeplayer.util.GDriveDownloaderManager.hasAllFilesAccess(context)
                    coroutineScope.launch(Dispatchers.IO) {
                        djSoundboardManager.loadSounds()
                    }
                    val shouldRestoreMic = (event == Lifecycle.Event.ON_RESUME && wasMicEnabledBeforePause)
                    if (shouldRestoreMic) {
                        wasMicEnabledBeforePause = false
                    }
                    runCatching {
                        if (!micLifecycleExecutor.isShutdown) {
                            micLifecycleExecutor.execute {
                                if (micEngine.hasPermission(context) && !micEngine.isRunning.get()) {
                                    micEngine.start(context)
                                }
                                if (shouldRestoreMic && micEngine.isRunning.get()) {
                                    micEngine.isMicEnabled = true
                                    coroutineScope.launch(Dispatchers.Main) {
                                        isMicEnabled = true
                                    }
                                }
                            }
                        }
                    }
                    if (hasStoragePermission) {
                        coroutineScope.launch(Dispatchers.IO) {
                            val migrated = com.example.midikaraokeplayer.util.GDriveDownloaderManager.migrateSandboxFilesToPublicStorage(context)
                            if (migrated) {
                                songLibraryManager.autoScanCustomLibrary()
                            }
                        }
                    }
                }
                Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_PAUSE -> {
                    isAppInForeground = false
                    isAppForegroundAtomic.set(false)
                    songLoadGeneration.incrementAndGet()
                    playbackModGeneration.incrementAndGet()
                    // Pause playback when screen turns off or app is sent to background
                    if (midiPlayer.isEngineActivelyPlaying() || midiPlayer.state.value.isPlaying) {
                        midiPlayer.pause()
                    }
                    isRecordingActive = false
                    scoreSoundManager.stopSound()
                    buttonVoiceSoundManager.stopCurrentVoice()
                    djSoundboardManager.stopSound()
                    if (isMicEnabled) {
                        wasMicEnabledBeforePause = true
                    }
                    micEngine.isMicEnabled = false
                    isMicEnabled = false
                    runCatching {
                        if (!micLifecycleExecutor.isShutdown) {
                            micLifecycleExecutor.execute {
                                if (performanceRecorder.isRecording.get()) {
                                    performanceRecorder.stopRecording()
                                }
                                micEngine.stop()
                            }
                        }
                    }
                }
                Lifecycle.Event.ON_DESTROY -> {
                    isAppInForeground = false
                    isAppForegroundAtomic.set(false)
                    songLoadGeneration.incrementAndGet()
                    playbackModGeneration.incrementAndGet()
                    isRecordingActive = false
                    midiPlayer.release()
                    scoreSoundManager.release()
                    buttonVoiceSoundManager.release()
                    djSoundboardManager.release()
                    runCatching {
                        if (!micLifecycleExecutor.isShutdown) {
                            micLifecycleExecutor.execute {
                                if (performanceRecorder.isRecording.get()) {
                                    performanceRecorder.stopRecording()
                                }
                                micEngine.stop()
                            }
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            isAppInForeground = false
            isAppForegroundAtomic.set(false)
            songLoadGeneration.incrementAndGet()
            playbackModGeneration.incrementAndGet()
            lifecycleOwner.lifecycle.removeObserver(observer)
            isRecordingActive = false
            midiPlayer.release()
            scoreSoundManager.release()
            buttonVoiceSoundManager.release()
            djSoundboardManager.release()
            songLibraryManager.release()
            runCatching {
                if (!micLifecycleExecutor.isShutdown) {
                    micLifecycleExecutor.execute {
                        if (performanceRecorder.isRecording.get()) {
                            performanceRecorder.stopRecording()
                        }
                        micEngine.release()
                    }
                    micLifecycleExecutor.shutdown()
                }
            }
        }
    }

    // Selected MIDI file metadata state
    var selectedMidi by remember { mutableStateOf<MidiFileMetadata?>(null) }
    var currentPlayingArtist by remember { mutableStateOf("") }
    var currentPlayingSingerName by remember { mutableStateOf<String?>(null) }
    var currentLyricIndex by remember { mutableIntStateOf(0) }

    val activeError = userErrorMessage ?: playbackState.error

    // SoundFont (.sf2 / .sf3) Document Picker
    val soundFontPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val result = soundFontManager.validateAndLoadSoundFont(uri)
            result.onSuccess { info ->
                activeSoundFont = info
            }.onFailure { err ->
                userErrorMessage = err.localizedMessage ?: "Invalid SoundFont (.sf2) file."
            }
        }
    }

    // Lyrics (.lrc & embedded MIDI) Manager & State (Phase 7)
    val lyricsManager = remember { LyricsManager(context) }
    val lyricsData by lyricsManager.lyricsState.collectAsState()
    val firstLyricStartMs = remember(lyricsData) {
        if (lyricsData.hasLyrics) {
            lyricsData.lines.firstOrNull { it.text.trim().isNotEmpty() }?.timestampMs ?: Long.MAX_VALUE
        } else {
            Long.MAX_VALUE
        }
    }
    var showLyricsDialog by remember { mutableStateOf(false) }

    val lrcPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val result = lyricsManager.loadExternalLrc(uri)
            result.onSuccess { data ->
                coroutineScope.launch {
                    snackbarHostState.showSnackbar("Loaded .LRC Lyrics: ${data.lines.size} lines")
                }
            }.onFailure { err ->
                userErrorMessage = err.localizedMessage ?: "Failed to load .lrc file."
            }
        }
    }

    // Background Video (BGV) State & Document Picker (Phase 6 & Canonical BGV)
    val bgvManager = remember { BgvManager(context) }
    var defaultIdleBgv by remember { mutableStateOf(bgvManager.getDefaultIdleBgv()) }
    var songSelectedBgv by remember { mutableStateOf<VideoBackgroundInfo?>(null) }
    var bgvButtonText by remember { mutableStateOf(bgvManager.getBgvButtonLabel()) }
    var showVideoDialog by remember { mutableStateOf(false) }

    // Ensure microphone engine is started whenever permission is granted
    val isDuetBattleActive = remember(currentPlayingSingerName) {
        BattleHelper.parseBattleSingers(currentPlayingSingerName) != null
    }

    val configuration = LocalConfiguration.current
    val isLandscapeOrientation = configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE

    // Auto-load default idle BGV (Landscape for TV/landscape phone, Portrait for phone) on startup and orientation change
    LaunchedEffect(isLandscapeOrientation) {
        val idle = bgvManager.getDefaultIdleBgv(isLandscape = isLandscapeOrientation)
        defaultIdleBgv = idle
        if (songSelectedBgv == null) {
            val (initialBgv, label) = withContext(Dispatchers.IO) {
                bgvManager.refreshVideoList()
                bgvManager.getInitialBgv() to bgvManager.getBgvButtonLabel()
            }
            songSelectedBgv = initialBgv
            bgvButtonText = label
        }
    }

    // Dynamic Active BGV Resolver:
    // - Idle state, song stopped, or score card: loops default idle BGV (BosSingKaraoke.mp4)
    // - Active song playing / paused: displays recent selected BGV from BosSing/BGV directory
    val isSongActive = !showScoreDialog && (selectedMidi != null || playbackState.isPlaying || songSelectedBgv?.isMp4KaraokeMode == true)

    // Synchronized Lyric Line Resolution (Phase 7 & 8)
    val activeLyricIndex = remember(lyricsData, playbackState.currentPositionMs, currentLyricIndex) {
        if (lyricsData.hasLyrics) {
            LyricsManager.findActiveIndex(lyricsData.lines, playbackState.currentPositionMs)
        } else {
            currentLyricIndex
        }
    }

    val displayLyricLines = remember(lyricsData, selectedMidi) {
        if (lyricsData.hasLyrics) {
            lyricsData.lines
        } else if (selectedMidi != null) {
            listOf(
                LyricLine(0L, "No embedded lyrics found in this MIDI file."),
                LyricLine(0L, "Tap 'LRC' in Settings to load external lyrics,"),
                LyricLine(0L, "or enjoy instrumental MIDI playback!"),
                LyricLine(0L, "♪ ♪ ♪")
            )
        } else {
            emptyList()
        }
    }

    // Instrumental Gap Detection & Custom Lead-in Countdown State (4, 3, 2, 1, GO!)
    val instrumentalCountdownState = remember(
        playbackState.currentPositionMs,
        lyricsData,
        activeLyricIndex,
        firstLyricStartMs,
        isSongActive
    ) {
        InstrumentalCountdownTimingHelper.resolve(
            currentPositionMs = playbackState.currentPositionMs,
            lines = if (lyricsData.hasLyrics) lyricsData.lines else emptyList(),
            activeLyricIndex = activeLyricIndex,
            firstLyricStartMs = firstLyricStartMs,
            isSongActive = isSongActive
        )
    }

    // Vocal voice countdown trigger ("4, 3, 2, 1") on beat transitions
    LaunchedEffect(instrumentalCountdownState.countdownStep, instrumentalCountdownState.isCountingDown) {
        val step = instrumentalCountdownState.countdownStep
        if (instrumentalCountdownState.isCountingDown && step in 1..4) {
            buttonVoiceSoundManager.playDigit(('0' + step))
        }
    }

    val onCycleBgv: () -> Unit = {
        val next = bgvManager.cycleNextBgvMode()
        bgvButtonText = bgvManager.getBgvButtonLabel()
        if (next != null) {
            songSelectedBgv = next
        }
    }

    val onAutoRotateBgvOnClipEnd: () -> Unit = {
        if (isSongActive && bgvManager.isAutoMode && (songSelectedBgv?.isMp4KaraokeMode != true)) {
            val next = bgvManager.advanceAutoBgvOnClipEnd()
            if (next != null) {
                songSelectedBgv = next
                bgvButtonText = bgvManager.getBgvButtonLabel()
            }
        }
    }

    // Song Library & Karaoke Reservation Queue (Phase 9)
    val librarySongs by songLibraryManager.songs.collectAsState()
    val libraryQueue by songLibraryManager.queue.collectAsState()
    val customBlobSongs by songLibraryManager.customBlobSongs.collectAsState()
    var showSongLibraryDialog by remember { mutableStateOf(false) }

    // Phase 10 & 11: TV Remote Numeric Keypad Dialing Buffer & Real-time Song Preview
    var dialBuffer by remember { mutableStateOf("") }
    var dialSongPreview by remember { mutableStateOf<SongItem?>(null) }
    var dialCountdownSeconds by remember { mutableIntStateOf(5) }

    // Phase 14 & Arcade Keypad Controls (Key, Tempo, Melody Guide)
    var currentKey by remember { mutableStateOf(0) }
    var currentTempo by remember { mutableStateOf(0) }
    var melodyGuideMode by remember { mutableStateOf(MelodyGuideMode.FULL) }
    var customMelodyVolume by remember { mutableStateOf(0.35f) }
    val isMelodyGuideOn = melodyGuideMode != MelodyGuideMode.OFF
    var is10FootStageModeEnabled by remember {
        mutableStateOf(karaokePrefs.getBoolean("is_10ft_stage_mode_enabled", true))
    }
    var concertFontScale by remember {
        mutableFloatStateOf(karaokePrefs.getFloat("concert_stage_font_scale", 1.20f))
    }
    var isLyricScrimEnabled by remember {
        mutableStateOf(karaokePrefs.getBoolean("is_lyric_scrim_enabled", false))
    }
    var songLibraryInitialTab by remember { mutableStateOf(SongLibraryTab.ALL) }
    var currentRawMidiBytes by remember { mutableStateOf<ByteArray?>(null) }

    // Phase 23 Option D: Party Battle Leaderboard & Hall of Fame
    val leaderboardManager = remember { LeaderboardManager(context) }
    val leaderboardEntries by leaderboardManager.entries.collectAsState()
    var showLeaderboardDialog by remember { mutableStateOf(false) }

    // Phase 26: 🎡 Song Roulette / Mystery Wheel Game Modal
    var showRouletteDialog by remember { mutableStateOf(false) }
    var rouletteSpinTrigger by remember { mutableLongStateOf(0L) }
    var rouletteInitialGameMode by remember { mutableStateOf(PartyGameMode.MENU) }
    var currentActivePartyDare by remember { mutableStateOf<RouletteDare?>(null) }
    val queuedSongDares = remember { mutableStateMapOf<String, RouletteDare>() }

    // Phase 24: Real-time Live Crowd Reactions & TV Screen Floating Emojis
    val liveReactions = remember { mutableStateListOf<LiveReaction>() }
    var activeReactionCombo by remember { mutableIntStateOf(0) }
    var reactionComboResetJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    // Phase 25: Live Crowd Rating & Audience Choice Award (Guest Judges)
    val crowdRatingManager = remember { CrowdRatingManager() }

    // Phase 50: 🎤 "Get Ready / On-Deck" Next Singer Stage Alert (Arcade Videoke Style)
    var isUpNextAlertVisible by remember { mutableStateOf(false) }
    var upNextAlertSong by remember { mutableStateOf<SongItem?>(null) }
    var hasTriggeredUpNextForCurrentSong by remember { mutableStateOf(false) }

    LaunchedEffect(playbackState.isPlaying, playbackState.durationMs, midiPlayer, songLibraryManager) {
        if (!playbackState.isPlaying) {
            hasTriggeredUpNextForCurrentSong = false
            isUpNextAlertVisible = false
            return@LaunchedEffect
        }
        var hideAlertJob: Job? = null
        val totalDur = playbackState.durationMs
        midiPlayer.positionMsFlow.collect { curPos ->
            if (curPos < 3000L) {
                hasTriggeredUpNextForCurrentSong = false
                if (isUpNextAlertVisible) {
                    hideAlertJob?.cancel()
                    isUpNextAlertVisible = false
                }
            }
            if (totalDur > 10000L && !hasTriggeredUpNextForCurrentSong) {
                val progress = curPos.toFloat() / totalDur.coerceAtLeast(1L)
                val remainingMs = totalDur - curPos
                val nextSong = songLibraryManager.queue.value.firstOrNull()
                if (nextSong != null && (progress >= 0.85f || remainingMs in 1L..30000L)) {
                    hasTriggeredUpNextForCurrentSong = true
                    upNextAlertSong = nextSong
                    isUpNextAlertVisible = true
                    hideAlertJob?.cancel()
                    hideAlertJob = launch {
                        delay(6500L)
                        isUpNextAlertVisible = false
                    }
                }
            }
        }
    }

    LaunchedEffect(isVocalDuckingEnabled, playbackState.isPlaying) {
        if (isVocalDuckingEnabled && playbackState.isPlaying) {
            var currentlyDucked = false
            micEngine.micLevelFlow.collect { peak ->
                if (!currentlyDucked && peak > 0.30f) {
                    currentlyDucked = true
                    midiPlayer.isVocalDucked = true
                } else if (currentlyDucked && peak < 0.18f) {
                    currentlyDucked = false
                    midiPlayer.isVocalDucked = false
                }
            }
        } else {
            midiPlayer.isVocalDucked = false
        }
    }

    // Phase 28: 👑 Singing Battle / Versus Mode (Duet Face-Off)
    var battleVotes1 by remember { mutableIntStateOf(0) }
    var battleVotes2 by remember { mutableIntStateOf(0) }
    val liveBattleScore1 = remember(battleS1VoicedFrames, battleS1MatchedFrames, scoringDifficulty) {
        BattleHelper.computeLiveSingerScore(battleS1VoicedFrames, battleS1MatchedFrames, scoringDifficulty)
    }
    val liveBattleScore2 = remember(battleS2VoicedFrames, battleS2MatchedFrames, scoringDifficulty) {
        BattleHelper.computeLiveSingerScore(battleS2VoicedFrames, battleS2MatchedFrames, scoringDifficulty)
    }
    var showAutoDownloadModal by remember { mutableStateOf(false) }
    var activeDownloadId by remember { mutableLongStateOf(-1L) }
    var isDownloadInProgress by remember { mutableStateOf(false) }
    var isZipExtracting by remember { mutableStateOf(false) }
    var isExtractionComplete by remember { mutableStateOf(false) }
    var isDownloadFailed by remember { mutableStateOf(false) }
    var downloadErrorMessage by remember { mutableStateOf("") }
    var extractingCurrentFile by remember { mutableStateOf("") }
    var extractingProgressPct by remember { mutableIntStateOf(0) }
    var extractedSongsCount by remember { mutableIntStateOf(0) }
    var isDownloadingOrUnpacking by remember {
        mutableStateOf(karaokePrefs.getBoolean("is_downloading_active", false))
    }
    var downloadStartTimeMs by remember { mutableLongStateOf(0L) }
    var directDownloadPct by remember { mutableIntStateOf(0) }
    var directDownloadedMbStr by remember { mutableStateOf("0 MB") }
    var directTotalMbStr by remember { mutableStateOf("-- MB") }

    val isDownloadActiveInStore = com.example.midikaraokeplayer.util.DownloadStateStore.isDownloading(context)
    val persistentDownloadId = com.example.midikaraokeplayer.util.DownloadStateStore.getDownloadId(context)
    val effectiveDownloadId = if (activeDownloadId > 0L) activeDownloadId else persistentDownloadId

    val shouldShowModal = showAutoDownloadModal || isDownloadInProgress || isZipExtracting || isDownloadingOrUnpacking || isDownloadActiveInStore || isExtractionComplete || isDownloadFailed

    val executeExtraction: (java.io.File?) -> Unit = { zipFile ->
        if (zipFile == null || !zipFile.exists() || zipFile.length() < 1_000_000L) {
            isZipExtracting = false
            isDownloadFailed = true
            downloadErrorMessage = "Downloaded file is incomplete or missing. Please tap Retry."
        } else {
            isZipExtracting = true
            isDownloadFailed = false
            extractingProgressPct = 0
            extractingCurrentFile = "Validating archive..."

            coroutineScope.launch(Dispatchers.IO) {
                val success = com.example.midikaraokeplayer.util.GDriveDownloaderManager.autoExtractDownloadedZip(
                    context = context,
                    onProgress = { currentEntry, count, pct ->
                        extractingCurrentFile = currentEntry
                        extractingProgressPct = pct
                    }
                )

                isZipExtracting = false
                isDownloadingOrUnpacking = false
                com.example.midikaraokeplayer.util.DownloadStateStore.clear(context)
                karaokePrefs.edit().putBoolean("is_downloading_active", false).apply()

                if (success) {
                    com.example.midikaraokeplayer.util.GDriveDownloaderManager.migrateSandboxFilesToPublicStorage(context)
                    val loadedCount = songLibraryManager.autoScanCustomLibrary()
                    val allCount = songLibraryManager.getAllSongs().size
                    extractedSongsCount = if (allCount > 0) allCount else loadedCount
                    isExtractionComplete = true
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar("🎉 BosSing Master Pack Loaded! $extractedSongsCount songs ready!")
                    }
                } else {
                    isDownloadFailed = true
                    downloadErrorMessage = "Extraction failed. The download may have been interrupted or storage is full. Please tap Retry."
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        val customCount = withContext(Dispatchers.IO) {
            com.example.midikaraokeplayer.util.GDriveDownloaderManager.migrateSandboxFilesToPublicStorage(context)
            songLibraryManager.autoScanCustomLibrary()
        }
        if (customCount == 0 && songLibraryManager.getAllSongs().isEmpty()) {
            showAutoDownloadModal = true
        }
        if (isDownloadActiveInStore) {
            isDownloadInProgress = true
            if (persistentDownloadId > 0L) {
                activeDownloadId = persistentDownloadId
            }
        }
    }

    LaunchedEffect(effectiveDownloadId, isDownloadInProgress) {
        val targetId = if (activeDownloadId > 0L) activeDownloadId else persistentDownloadId
        if ((isDownloadInProgress || isDownloadActiveInStore) && targetId > 0L) {
            while (isActive && (isDownloadInProgress || isDownloadActiveInStore)) {
                val prog = com.example.midikaraokeplayer.util.GDriveDownloaderManager.getDownloadProgress(context, targetId)

                if (prog.status == android.app.DownloadManager.STATUS_SUCCESSFUL) {
                    isDownloadInProgress = false
                    val downloadedFile = com.example.midikaraokeplayer.util.GDriveDownloaderManager.findDownloadedZipFile(context)
                    executeExtraction(downloadedFile)
                    break
                } else if (prog.status == android.app.DownloadManager.STATUS_FAILED) {
                    isDownloadInProgress = false
                    isDownloadingOrUnpacking = false
                    isDownloadFailed = true
                    downloadErrorMessage = "Android DownloadManager reported download failed. Tap Retry to download directly."
                    com.example.midikaraokeplayer.util.DownloadStateStore.clear(context)
                    break
                }
                delay(500L)
            }
        }
    }

    // Phase 29: 💌 Live On-Screen TV Greetings / Marquee Banner (Classic Videoke Feature)
    val liveGreetings = remember { mutableStateListOf<LiveGreeting>() }
    val checkedInSingers = remember {
        mutableStateListOf<String>().apply {
            val saved = karaokePrefs.getStringSet("registered_singers", null)
            if (!saved.isNullOrEmpty()) {
                addAll(saved)
            }
        }
    }

    val transposedMelodyNotes = remember(melodyNotes, currentKey) {
        if (currentKey == 0) melodyNotes else melodyNotes.map {
            it.copy(
                noteNumber = it.noteNumber + currentKey,
                noteName = PitchDetector.midiToNoteName(it.noteNumber + currentKey)
            )
        }
    }

    LaunchedEffect(transposedMelodyNotes, midiPlayer, micEngine) {
        midiPlayer.positionMsFlow.collect { currentPos ->
            val activeTargetNote = transposedMelodyNotes.firstOrNull { currentPos in it.startMs..it.endMs }
            val guideFreqHz = activeTargetNote?.let { note ->
                (440.0f * Math.pow(2.0, (note.noteNumber - 69) / 12.0)).toFloat()
            } ?: 0.0f
            micEngine.targetGuideFrequencyHz = guideFreqHz
        }
    }

    val tempMidiFileSeq = remember { AtomicLong(0L) }
    val prevTempMidiFile = remember { java.util.concurrent.atomic.AtomicReference<java.io.File?>(null) }
    val lastBakedMidiConfig = remember { java.util.concurrent.atomic.AtomicReference<Triple<Int, MelodyGuideMode, Float>?>(null) }
    val cleanupOldTempMidi: (java.io.File) -> Unit = { newFile ->
        val prev = prevTempMidiFile.getAndSet(newFile)
        if (prev != null && prev.absolutePath != newFile.absolutePath) {
            runCatching { prev.delete() }
        }
    }

    val applyPlaybackModifications: (newKey: Int, newTempo: Int, mode: MelodyGuideMode, customVolume: Float) -> Unit = { newKey, newTempo, mode, customVolume ->
        currentKey = newKey
        currentTempo = newTempo
        melodyGuideMode = mode
        customMelodyVolume = customVolume
        val speedMultiplier = 1.0f + (newTempo * 0.05f)

        // Real-time adjustment on active player (never combine with MidiTransposer tempoMultiplier)
        midiPlayer.setPlaybackSpeed(speedMultiplier)
        midiPlayer.setMelodyGuideMode(mode, customVolume)

        if (midiPlayer.isUsingRustAudioEngine()) {
            midiPlayer.setKeyTranspose(newKey)
            lastBakedMidiConfig.set(null)
        } else {
            val baked = lastBakedMidiConfig.get()
            val needsVolumeBake = mode == MelodyGuideMode.SOFT || mode == MelodyGuideMode.AUTO
            val needsMidiRebake = baked == null ||
                baked.first != newKey ||
                baked.second != mode ||
                (needsVolumeBake && kotlin.math.abs(baked.third - customVolume) >= 0.005f)

            val rawBytes = currentRawMidiBytes
            val selectedMeta = selectedMidi
            if (needsMidiRebake && rawBytes != null && selectedMeta != null) {
                val modGen = playbackModGeneration.incrementAndGet()
                val volumeMultiplier = when (mode) {
                    MelodyGuideMode.OFF -> 0.0f
                    MelodyGuideMode.SOFT -> customVolume.coerceIn(0.1f, 0.7f)
                    MelodyGuideMode.FULL -> 1.0f
                    MelodyGuideMode.AUTO -> customVolume.coerceIn(0.1f, 0.7f)
                }
                val shouldModify = newKey != 0 || mode != MelodyGuideMode.FULL
                coroutineScope.launch(Dispatchers.IO) {
                    val fileSeq = tempMidiFileSeq.incrementAndGet()
                    val cacheFile = java.io.File(context.cacheDir, "active_transposed_song_${fileSeq}.mid")
                    val uriToLoad = if (shouldModify) {
                        val processedBytes = MidiTransposer.processMidi(
                            midiBytes = rawBytes,
                            semitones = newKey,
                            tempoMultiplier = 1.0f,
                            muteMelody = mode == MelodyGuideMode.OFF,
                            melodyVolumeMultiplier = volumeMultiplier
                        )
                        cacheFile.writeBytes(processedBytes)
                        cleanupOldTempMidi(cacheFile)
                        Uri.fromFile(cacheFile)
                    } else {
                        val origUri = selectedMeta.uri
                        if (origUri != Uri.EMPTY && origUri.scheme == "file" && java.io.File(origUri.path ?: "").exists()) {
                            origUri
                        } else {
                            cacheFile.writeBytes(rawBytes)
                            cleanupOldTempMidi(cacheFile)
                            Uri.fromFile(cacheFile)
                        }
                    }

                    if (playbackModGeneration.get() != modGen || !isAppForegroundAtomic.get()) {
                        return@launch
                    }

                    val normGain = MidiMelodyExtractor.calculateMidiVolumeNormalizationGain(rawBytes)
                    val currentPlayState = midiPlayer.state.value
                    val currentProgress = currentPlayState.progress
                    val wasPlaying = currentPlayState.isPlaying

                    midiPlayer.songNormalizationGain = normGain
                    val loadResult = midiPlayer.loadMidi(uriToLoad, autoPlay = wasPlaying)
                    loadResult.onSuccess {
                        if (playbackModGeneration.get() == modGen) {
                            lastBakedMidiConfig.set(Triple(newKey, mode, customVolume))
                            if (currentProgress > 0f) {
                                midiPlayer.seekTo(currentProgress)
                            }
                            if (speedMultiplier !in 0.999f..1.001f) {
                                midiPlayer.setPlaybackSpeed(speedMultiplier)
                            }
                        }
                    }.onFailure { err ->
                        android.util.Log.e("KaraokeScreen", "applyPlaybackModifications loadMidi failed: ${err.message}")
                    }
                }
            }
        }
    }

    val applyKeyOrTempoChange: (newKey: Int, newTempo: Int) -> Unit = { newKey, newTempo ->
        applyPlaybackModifications(newKey, newTempo, melodyGuideMode, customMelodyVolume)
    }

    val prepareMidiPlayUri: (rawBytes: ByteArray?, originalUri: Uri) -> Uri = { rawBytes, originalUri ->
        if (rawBytes != null && (originalUri == Uri.EMPTY || originalUri.scheme != "file")) {
            val cacheFile = java.io.File(context.cacheDir, "active_transposed_song_${tempMidiFileSeq.incrementAndGet()}.mid")
            cacheFile.writeBytes(rawBytes)
            cleanupOldTempMidi(cacheFile)
            Uri.fromFile(cacheFile)
        } else {
            originalUri
        }
    }

    val onSynthEngineChange: (SynthesizerEngineType) -> Unit = { newEngine ->
        val previousEngine = synthEngineType
        synthEngineType = newEngine
        karaokePrefs.edit().putString("synth_engine_type", newEngine.id).apply()
        val speedMultiplier = 1.0f + (currentTempo * 0.05f)
        val rawBytes = currentRawMidiBytes
        val selectedMeta = selectedMidi

        if (rawBytes == null || selectedMeta == null || previousEngine == newEngine) {
            midiPlayer.switchSynthesizerEngine(newEngine, speedMultiplier)
        } else {
            val switchingToRust = newEngine == SynthesizerEngineType.RUSTYSYNTH_BETA
            val baked = lastBakedMidiConfig.get()
            val needsUriRebuild = if (switchingToRust) {
                baked != null && (baked.first != 0 || baked.second != MelodyGuideMode.FULL)
            } else {
                baked == null ||
                    baked.first != currentKey ||
                    baked.second != melodyGuideMode ||
                    ((melodyGuideMode == MelodyGuideMode.SOFT || melodyGuideMode == MelodyGuideMode.AUTO) &&
                        kotlin.math.abs(baked.third - customMelodyVolume) >= 0.005f)
            }

            if (!needsUriRebuild) {
                if (switchingToRust) {
                    midiPlayer.setKeyTranspose(currentKey)
                    midiPlayer.setMelodyGuideMode(melodyGuideMode, customMelodyVolume)
                    lastBakedMidiConfig.set(null)
                }
                midiPlayer.switchSynthesizerEngine(newEngine, speedMultiplier)
            } else {
                val modGen = playbackModGeneration.incrementAndGet()
                val keySnapshot = currentKey
                val modeSnapshot = melodyGuideMode
                val volSnapshot = customMelodyVolume
                val currentPlayState = midiPlayer.state.value
                val currentProgress = currentPlayState.progress
                val wasPlaying = currentPlayState.isPlaying || midiPlayer.isEngineActivelyPlaying()

                coroutineScope.launch(Dispatchers.IO) {
                    val fileSeq = tempMidiFileSeq.incrementAndGet()
                    val cacheFile = java.io.File(context.cacheDir, "active_transposed_song_${fileSeq}.mid")
                    val uriToLoad = if (switchingToRust || (keySnapshot == 0 && modeSnapshot == MelodyGuideMode.FULL)) {
                        val origUri = selectedMeta.uri
                        if (origUri != Uri.EMPTY && origUri.scheme == "file" && java.io.File(origUri.path ?: "").exists()) {
                            origUri
                        } else {
                            cacheFile.writeBytes(rawBytes)
                            cleanupOldTempMidi(cacheFile)
                            Uri.fromFile(cacheFile)
                        }
                    } else {
                        val volumeMultiplier = when (modeSnapshot) {
                            MelodyGuideMode.OFF -> 0.0f
                            MelodyGuideMode.SOFT -> volSnapshot.coerceIn(0.1f, 0.7f)
                            MelodyGuideMode.FULL -> 1.0f
                            MelodyGuideMode.AUTO -> volSnapshot.coerceIn(0.1f, 0.7f)
                        }
                        val processedBytes = MidiTransposer.processMidi(
                            midiBytes = rawBytes,
                            semitones = keySnapshot,
                            tempoMultiplier = 1.0f,
                            muteMelody = modeSnapshot == MelodyGuideMode.OFF,
                            melodyVolumeMultiplier = volumeMultiplier
                        )
                        cacheFile.writeBytes(processedBytes)
                        cleanupOldTempMidi(cacheFile)
                        Uri.fromFile(cacheFile)
                    }

                    midiPlayer.synthEngineType = newEngine
                    midiPlayer.refreshSoundFontsSync()

                    if (playbackModGeneration.get() != modGen || !isAppForegroundAtomic.get() || synthEngineType != newEngine) {
                        return@launch
                    }

                    midiPlayer.songNormalizationGain = MidiMelodyExtractor.calculateMidiVolumeNormalizationGain(rawBytes)
                    if (switchingToRust) {
                        midiPlayer.setKeyTranspose(keySnapshot)
                        midiPlayer.setMelodyGuideMode(modeSnapshot, volSnapshot)
                        lastBakedMidiConfig.set(null)
                    } else {
                        lastBakedMidiConfig.set(Triple(keySnapshot, modeSnapshot, volSnapshot))
                    }
                    midiPlayer.loadMidi(uriToLoad, autoPlay = wasPlaying).onSuccess {
                        if (playbackModGeneration.get() == modGen) {
                            if (currentProgress > 0f) {
                                midiPlayer.seekTo(currentProgress)
                            }
                            midiPlayer.setPlaybackSpeed(speedMultiplier)
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(midiPlayer, soundFontManager, synthEngineType) {
        midiPlayer.synthEngineType = synthEngineType
        midiPlayer.soundFontManager = soundFontManager
        midiPlayer.bassMidiGainMultiplier = bassMidiGain
        midiPlayer.midiReverbLevel = midiReverbLevel
        midiPlayer.isVocalDuckingEnabled = isVocalDuckingEnabled
        if (synthEngineType == SynthesizerEngineType.RUSTYSYNTH_BETA) {
            midiPlayer.refreshSoundFonts()
        }
        soundFontManager.onSoundFontChangedListener = {
            val primary = soundFontManager.getActiveSoundFont()
            val secondary = soundFontManager.getSecondarySoundFont()
            activeSoundFont = primary
            midiPlayer.secondarySoundFont = secondary
            if (synthEngineType == SynthesizerEngineType.SONIVOX_NATIVE) {
                onSynthEngineChange(SynthesizerEngineType.BASSMIDI_HD)
                coroutineScope.launch {
                    snackbarHostState.showSnackbar("⚡ Switched to BASSMIDI: ${secondary?.name ?: primary.name}")
                }
            } else {
                if (synthEngineType == SynthesizerEngineType.RUSTYSYNTH_BETA) {
                    coroutineScope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar("⏳ Loading SoundFont: ${primary.name}...")
                    }
                }
                midiPlayer.refreshSoundFonts { ok, sfName ->
                    coroutineScope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        if (ok) {
                            snackbarHostState.showSnackbar("🔊 Active SoundFont: $sfName${if (secondary != null) " + ${secondary.name}" else ""}")
                        } else {
                            snackbarHostState.showSnackbar("⚠️ Failed to load SoundFont '$sfName' (ensure valid .sf2)")
                        }
                    }
                }
            }
        }
    }

    // Asynchronously index BosSing catalog, auto-detect custom library, and auto-scan local directories on startup
    LaunchedEffect(Unit) {
        songLibraryManager.autoScanCustomLibrary()
        songLibraryManager.loadBosSingCatalog()
        songLibraryManager.autoScanBosSingDirectories()
    }

    val playSongItem: (SongItem) -> Unit = { song ->
        val loadGen = songLoadGeneration.incrementAndGet()
        playbackModGeneration.incrementAndGet()
        currentPlayingArtist = song.artist
        currentPlayingSingerName = song.reservedBy
        if (!song.reservedBy.isNullOrBlank()) {
            val singer = song.reservedBy.trim()
            val existingIdx = checkedInSingers.indexOfFirst { normalizeSinger(it) == normalizeSinger(singer) }
            if (existingIdx < 0) {
                checkedInSingers.add(0, singer)
                karaokePrefs.edit().putStringSet("registered_singers", checkedInSingers.toSet()).apply()
            }
        }
        currentActivePartyDare = queuedSongDares.remove(song.title) ?: currentActivePartyDare?.takeIf { it.title.isNotBlank() }
        crowdRatingManager.resetForNewSong()
        battleVotes1 = 0
        battleVotes2 = 0
        currentSongScore = 0
        pitchMatchedFrames = 0
        totalVoicedFrames = 0
        battleS1VoicedFrames = 0
        battleS1MatchedFrames = 0
        battleS2VoicedFrames = 0
        battleS2MatchedFrames = 0
        buttonVoiceSoundManager.stopCurrentVoice()
        songLibraryManager.markAsPlayed(song.id)
        songLibraryManager.removeFromQueueById(song.id)
        when (song.mediaType) {
            SongMediaType.MIDI -> {
                // Ensure MP4 karaoke video stops, and auto-rotate BGV if in Auto mode (Option A)
                if (bgvManager.isAutoMode) {
                    val autoBgv = bgvManager.pickBgvForNewSong()
                    if (autoBgv != null) {
                        songSelectedBgv = autoBgv
                    }
                } else {
                    if (songSelectedBgv?.isMp4KaraokeMode == true) {
                        songSelectedBgv = bgvManager.lastSelectedSongBgv?.takeIf { !it.isMp4KaraokeMode } ?: bgvManager.getInitialBgv()
                    } else if (songSelectedBgv != null) {
                        songSelectedBgv = songSelectedBgv?.copy(isMuted = true)
                    }
                }
                bgvButtonText = bgvManager.getBgvButtonLabel()

                coroutineScope.launch(Dispatchers.IO) {
                    val rawBytes = try {
                        if (song.uri.scheme == "file") {
                            val path = song.uri.path
                            if (path != null && java.io.File(path).exists()) {
                                java.io.File(path).readBytes()
                            } else {
                                context.contentResolver.openInputStream(song.uri)?.use { it.readBytes() }
                            }
                        } else {
                            context.contentResolver.openInputStream(song.uri)?.use { it.readBytes() }
                        }
                    } catch (_: Exception) {
                        try {
                            if (song.uriString.isNotEmpty()) {
                                val f = java.io.File(song.uriString)
                                if (f.exists()) f.readBytes() else null
                            } else null
                        } catch (_: Exception) {
                            null
                        }
                    }

                    if (songLoadGeneration.get() != loadGen || !isAppInForeground) {
                        return@launch
                    }

                    if (rawBytes == null) {
                        withContext(Dispatchers.Main) {
                            if (songLoadGeneration.get() == loadGen) {
                                userErrorMessage = "Could not read '${song.title}'. If it is stored on a USB drive, please check that the USB drive is connected."
                            }
                        }
                        return@launch
                    }

                    val parseResult = com.example.midikaraokeplayer.util.MidiFileHelper.parseMidiBytes(rawBytes, song.uri, song.title)
                    val metadata = (parseResult.getOrNull() ?: MidiFileMetadata(
                        uri = song.uri,
                        fileName = song.title,
                        fileSizeFormatted = "${rawBytes.size / 1024} KB",
                        format = com.example.midikaraokeplayer.model.MidiFormat.UNKNOWN,
                        trackCount = 1,
                        durationFormatted = song.durationFormatted,
                        title = song.title
                    )).let {
                        if (song.title.isNotBlank() && song.title != "Unknown") it.copy(title = song.title) else it
                    }

                    val extractedMelody = MidiMelodyExtractor.extractMelodyNotes(rawBytes)
                    val normGain = MidiMelodyExtractor.calculateMidiVolumeNormalizationGain(rawBytes)
                    val lyrics = lyricsManager.onMidiLoaded(rawBytes, song.uri)
                    val playUri = prepareMidiPlayUri(rawBytes, song.uri)
                    if (synthEngineType == SynthesizerEngineType.RUSTYSYNTH_BETA) {
                        midiPlayer.refreshSoundFontsSync()
                    }

                    withContext(Dispatchers.Main) {
                        if (songLoadGeneration.get() != loadGen || !isAppInForeground) {
                            return@withContext
                        }
                        selectedMidi = metadata
                        currentLyricIndex = 0
                        currentKey = 0
                        currentTempo = 0
                        currentRawMidiBytes = rawBytes
                        melodyNotes = extractedMelody
                        midiPlayer.songNormalizationGain = normGain
                        midiPlayer.setKeyTranspose(0)
                        midiPlayer.setPlaybackSpeed(1.0f)
                        midiPlayer.setMelodyGuideMode(melodyGuideMode, customMelodyVolume)
                        currentSongScore = 0
                        pitchMatchedFrames = 0
                        totalVoicedFrames = 0
                        battleS1VoicedFrames = 0
                        battleS1MatchedFrames = 0
                        battleS2VoicedFrames = 0
                        battleS2MatchedFrames = 0
                        lastActivePlaybackPositionMs.set(0L)

                        val loadResult = midiPlayer.loadMidi(playUri, autoPlay = true)
                        loadResult.onSuccess {
                            // Seamless playback without bottom popup
                        }.onFailure { err ->
                            userErrorMessage = err.localizedMessage ?: "Failed to play MIDI file."
                        }
                    }
                }
            }
            SongMediaType.MP4 -> {
                // MP4 Karaoke Video: Play video in background player with audio
                midiPlayer.stop()
                currentRawMidiBytes = null
                melodyNotes = emptyList()
                currentSongScore = 0
                pitchMatchedFrames = 0
                totalVoicedFrames = 0
                battleS1VoicedFrames = 0
                battleS1MatchedFrames = 0
                battleS2VoicedFrames = 0
                battleS2MatchedFrames = 0
                lastActivePlaybackPositionMs.set(0L)
                val videoResult = VideoFileHelper.parseVideoDetails(context, song.uri)
                videoResult.onSuccess { info ->
                    songSelectedBgv = info.copy(isMuted = false, isMp4KaraokeMode = true)
                    selectedMidi = MidiFileMetadata(
                        uri = song.uri,
                        fileName = info.fileName,
                        fileSizeFormatted = info.fileSizeFormatted,
                        format = com.example.midikaraokeplayer.model.MidiFormat.UNKNOWN,
                        trackCount = 1,
                        durationFormatted = "--:--",
                        title = song.title
                    )
                }.onFailure { err ->
                    userErrorMessage = err.localizedMessage ?: "Failed to play video karaoke."
                }
            }
            SongMediaType.BOS_SING -> {
                coroutineScope.launch {
                    val sNum = if (song.songNumber != null) "#${song.songNumber} " else ""
                    snackbarHostState.showSnackbar(
                        "Songbook Entry: $sNum'${song.title}' by ${song.artist}. Select a local MIDI file to play."
                    )
                }
            }
            SongMediaType.CUSTOM_BLOB -> {
                // Ensure MP4 karaoke video stops, and auto-rotate BGV if in Auto mode (Option A)
                if (bgvManager.isAutoMode) {
                    val autoBgv = bgvManager.pickBgvForNewSong()
                    if (autoBgv != null) {
                        songSelectedBgv = autoBgv
                    }
                } else {
                    if (songSelectedBgv?.isMp4KaraokeMode == true) {
                        songSelectedBgv = bgvManager.lastSelectedSongBgv?.takeIf { !it.isMp4KaraokeMode } ?: bgvManager.getInitialBgv()
                    } else if (songSelectedBgv != null) {
                        songSelectedBgv = songSelectedBgv?.copy(isMuted = true)
                    }
                }
                bgvButtonText = bgvManager.getBgvButtonLabel()

                coroutineScope.launch(Dispatchers.IO) {
                    val t0 = android.os.SystemClock.elapsedRealtime()

                    // t1: Looking up offset / compressed_length
                    val t1Start = android.os.SystemClock.elapsedRealtime()
                    val isContentUri = song.uriString.startsWith("content://", ignoreCase = true)
                    val resolvedFilePath = if (song.uriString.startsWith("file://", ignoreCase = true)) {
                        song.uri.path
                    } else if (!isContentUri && !song.uriString.startsWith("blob://", ignoreCase = true)) {
                        song.uriString
                    } else {
                        null
                    }
                    val blobFile = resolvedFilePath?.takeIf { it.isNotBlank() }?.let { java.io.File(it) }?.takeIf { it.exists() && it.canRead() }
                        ?: songLibraryManager.customBlobFile.value?.takeIf { it.exists() && it.canRead() }
                    var targetOffset = song.blobOffset
                    var targetLength = song.blobLength
                    if (targetLength <= 0 && song.songNumber != null) {
                        val fallbackSong = songLibraryManager.findSongByNumber(song.songNumber)
                        if (fallbackSong != null) {
                            targetOffset = fallbackSong.blobOffset
                            targetLength = fallbackSong.blobLength
                        }
                    }
                    val t1Ms = android.os.SystemClock.elapsedRealtime() - t1Start

                    // t2: Seeking and unpacking the zlib entry from .blob (supports both File and Android 11+ SAF content:// Uri)
                    val t2Start = android.os.SystemClock.elapsedRealtime()
                    val extractResult = when {
                        isContentUri -> {
                            com.example.midikaraokeplayer.library.CustomBlobLibraryReader.extractSongBytes(
                                contentResolver = context.contentResolver,
                                uri = song.uri,
                                offset = targetOffset,
                                length = targetLength
                            )
                        }
                        blobFile != null && blobFile.exists() -> {
                            com.example.midikaraokeplayer.library.CustomBlobLibraryReader.extractSongBytes(
                                blobFile = blobFile,
                                offset = targetOffset,
                                length = targetLength
                            )
                        }
                        !songLibraryManager.isCustomBlobAccessible(song.uriString) -> {
                            Result.failure(
                                IllegalStateException(
                                    "USB drive or song archive is disconnected or inaccessible (${song.uriString}). Please reconnect your USB drive and tap 'Scan USB Storage'."
                                )
                            )
                        }
                        else -> {
                            Result.failure(IllegalArgumentException("Blob file not found at ${song.uriString}"))
                        }
                    }
                    val t2Ms = android.os.SystemClock.elapsedRealtime() - t2Start

                    extractResult.onSuccess { rawBytes ->
                        if (songLoadGeneration.get() != loadGen || !isAppInForeground) {
                            return@launch
                        }

                        // t3: Parsing MIDI/KAR bytes
                        val t3Start = android.os.SystemClock.elapsedRealtime()
                        val first4Hex = rawBytes.take(4).joinToString(" ") { "%02X".format(it) }
                        val first4Ascii = if (rawBytes.size >= 4) String(rawBytes.take(4).toByteArray(), java.nio.charset.StandardCharsets.US_ASCII) else ""
                        android.util.Log.d(
                            "MidiDebug",
                            "Unpacked song_id=${song.songNumber ?: song.id}, offset=$targetOffset, compressed_length=$targetLength, size=${rawBytes.size}, first4=[$first4Hex] ('$first4Ascii')"
                        )

                        val parseResult = com.example.midikaraokeplayer.util.MidiFileHelper.parseMidiBytes(rawBytes, Uri.EMPTY, song.title)
                        val metadata = (parseResult.getOrNull() ?: MidiFileMetadata(
                            uri = Uri.EMPTY,
                            fileName = song.title,
                            fileSizeFormatted = "${rawBytes.size / 1024} KB",
                            format = com.example.midikaraokeplayer.model.MidiFormat.UNKNOWN,
                            trackCount = 1,
                            durationFormatted = song.durationFormatted,
                            title = song.title
                        )).copy(title = song.title)

                        val extractedMelody = MidiMelodyExtractor.extractMelodyNotes(rawBytes)
                        val normGain = MidiMelodyExtractor.calculateMidiVolumeNormalizationGain(rawBytes)
                        val lyrics = lyricsManager.onMidiLoaded(rawBytes, null)
                        val playUri = prepareMidiPlayUri(rawBytes, Uri.EMPTY)
                        if (synthEngineType == SynthesizerEngineType.RUSTYSYNTH_BETA) {
                            midiPlayer.refreshSoundFontsSync()
                        }
                        val t3Ms = android.os.SystemClock.elapsedRealtime() - t3Start

                        withContext(Dispatchers.Main) {
                            if (songLoadGeneration.get() != loadGen || !isAppInForeground) {
                                return@withContext
                            }

                            // t4: Initializing/loading the .sf2 SoundFont and starting playback
                            val t4Start = android.os.SystemClock.elapsedRealtime()
                            selectedMidi = metadata
                            currentLyricIndex = 0
                            currentKey = 0
                            currentTempo = 0
                            currentRawMidiBytes = rawBytes
                            melodyNotes = extractedMelody
                            midiPlayer.songNormalizationGain = normGain
                            midiPlayer.setKeyTranspose(0)
                            midiPlayer.setPlaybackSpeed(1.0f)
                            midiPlayer.setMelodyGuideMode(melodyGuideMode, customMelodyVolume)
                            currentSongScore = 0
                            pitchMatchedFrames = 0
                            totalVoicedFrames = 0
                            battleS1VoicedFrames = 0
                            battleS1MatchedFrames = 0
                            battleS2VoicedFrames = 0
                            battleS2MatchedFrames = 0
                            lastActivePlaybackPositionMs.set(0L)

                            val loadResult = midiPlayer.loadMidi(playUri, autoPlay = true)
                            val t4Ms = android.os.SystemClock.elapsedRealtime() - t4Start
                            val totalMs = android.os.SystemClock.elapsedRealtime() - t0

                            android.util.Log.d("SongStartupPerf", "t1 [Lookup]: ${t1Ms}ms - offset=$targetOffset, len=$targetLength for '${song.title}' (#${song.songNumber ?: song.id})")
                            android.util.Log.d("SongStartupPerf", "t2 [Unpack]: ${t2Ms}ms - ${rawBytes.size} bytes unpacked from ${blobFile?.name}")
                            android.util.Log.d("SongStartupPerf", "t3 [Parse]:  ${t3Ms}ms - tracks=${metadata.trackCount}, lyrics=${lyrics.lines.size} lines")
                            android.util.Log.d("SongStartupPerf", "t4 [Synth]:  ${t4Ms}ms - engine=${midiPlayer.synthEngineType}, playback started")
                            android.util.Log.i("SongStartupPerf", "=== SONG STARTUP BREAKDOWN for '${song.title}' (#${song.songNumber ?: song.id}) ===")
                            android.util.Log.i("SongStartupPerf", "  t1 (Lookup Offset/Length):      ${t1Ms} ms")
                            android.util.Log.i("SongStartupPerf", "  t2 (Seek & Unpack ZLIB):        ${t2Ms} ms")
                            android.util.Log.i("SongStartupPerf", "  t3 (Parse MIDI/KAR & Prepare):  ${t3Ms} ms")
                            android.util.Log.i("SongStartupPerf", "  t4 (SoundFont & Start Play):    ${t4Ms} ms")
                            android.util.Log.i("SongStartupPerf", "  Total Song Startup:             ${totalMs} ms")
                            android.util.Log.i("SongStartupPerf", "==================================================")

                            loadResult.onSuccess {
                                // Clean immediate playback
                            }.onFailure { err ->
                                userErrorMessage = err.localizedMessage ?: "Failed to play MIDI from custom library."
                            }
                        }
                    }.onFailure { err ->
                        withContext(Dispatchers.Main) {
                            if (songLoadGeneration.get() == loadGen) {
                                userErrorMessage = err.localizedMessage ?: "Failed to extract song from library blob."
                            }
                        }
                    }
                }
            }
        }
    }

    // Real-time lookup of dialed song number (NO auto-play / NO auto-reserve on pause)
    LaunchedEffect(dialBuffer) {
        if (dialBuffer.isNotEmpty()) {
            val num = dialBuffer.toIntOrNull()
            dialSongPreview = if (num != null) songLibraryManager.findSongByNumber(num) else null
        } else {
            dialSongPreview = null
        }
    }

    val commitDialAction: (forcePlay: Boolean) -> Unit = { forcePlay ->
        val num = dialBuffer.toIntOrNull()
        val song = dialSongPreview ?: if (num != null) songLibraryManager.findSongByNumber(num) else null
        if (song != null) {
            val curPlaying = midiPlayer.state.value.isPlaying
            val isIdle = !curPlaying && selectedMidi == null
            if (forcePlay && !curPlaying || isIdle) {
                // If forcePlay OR player is completely idle, start playing immediately as the active song
                playSongItem(song)
            } else {
                // Song is actively playing: reserve into queue without interrupting the current singer
                songLibraryManager.addToQueue(song)
                coroutineScope.launch {
                    val sNum = if (song.songNumber != null) "#${song.songNumber} " else ""
                    snackbarHostState.showSnackbar(
                        "Reserved $sNum'${song.title}' in Queue (${songLibraryManager.queue.value.size})"
                    )
                }
            }
        } else if (dialBuffer.isNotEmpty()) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Song #$dialBuffer not found in songbook")
            }
        }
        dialBuffer = ""
        dialSongPreview = null
    }

    val handleDigitInput: (Char) -> Unit = { digit ->
        // Play digit voice audio feedback on every button tap
        buttonVoiceSoundManager.playDigit(digit)
        if (dialBuffer.length < 6) {
            dialBuffer += digit
            val num = dialBuffer.toIntOrNull()
            dialSongPreview = if (num != null) songLibraryManager.findSongByNumber(num) else null
        }
    }

    val triggerSongScore: () -> Unit = {
        val completedSongTitle = selectedMidi?.title ?: "Karaoke Song"
        scoredSongTitle = completedSongTitle
        if (songSelectedBgv?.isMp4KaraokeMode == true) {
            songSelectedBgv = bgvManager.lastSelectedSongBgv?.takeIf { !it.isMp4KaraokeMode } ?: bgvManager.getInitialBgv()
        }

        val curPosMs = midiPlayer.state.value.currentPositionMs
        val playedMs = if (curPosMs > 0L) curPosMs else lastActivePlaybackPositionMs.get()

        // If stopped very early in the first 3 seconds without singing, or singer hasn't sung (totalVoicedFrames < 2):
        // score automatically becomes ZERO (00)!
        val stoppedEarlyWithoutSinging = playedMs < 3000L && totalVoicedFrames < 2
        val noSingingDetected = totalVoicedFrames < 2
        val parsedBattle = BattleHelper.parseBattleSingers(currentPlayingSingerName)

        val score = if (stoppedEarlyWithoutSinging || noSingingDetected) {
            0
        } else if (parsedBattle != null) {
            val s1Final = BattleHelper.computeFinalSingerScore(battleS1VoicedFrames, battleS1MatchedFrames, scoringDifficulty)
            val s2Final = BattleHelper.computeFinalSingerScore(battleS2VoicedFrames, battleS2MatchedFrames, scoringDifficulty)
            val match = BattleHelper.calculateBattleMatch(
                singer1 = parsedBattle.first,
                singer2 = parsedBattle.second,
                baseScore = BattleHelper.computeFinalSingerScore(totalVoicedFrames, pitchMatchedFrames, scoringDifficulty),
                votes1 = battleVotes1,
                votes2 = battleVotes2,
                score1Base = s1Final,
                score2Base = s2Final
            )
            maxOf(match.score1, match.score2)
        } else {
            BattleHelper.computeFinalSingerScore(totalVoicedFrames, pitchMatchedFrames, scoringDifficulty)
        }
        currentSongScore = score

        // Only record score to Hall of Fame if user actively sang and achieved score > 0
        if (score > 0) {
            val singerToSave = currentPlayingSingerName?.trim()?.ifBlank { null } ?: "Guest Singer"
            val crowdAvg = crowdRatingManager.averageRating.takeIf { crowdRatingManager.voteCount > 0 }
            val crowdCount = crowdRatingManager.voteCount
            leaderboardManager.addScore(
                singerName = singerToSave,
                songTitle = completedSongTitle,
                songArtist = currentPlayingArtist,
                score = score,
                difficulty = scoringDifficulty,
                crowdRating = crowdAvg,
                crowdRatingCount = crowdCount
            )
        }

        showScoreDialog = true
        // Play our score audio effect (score 0 plays score_50_60.mp3!)
        scoreSoundManager.playScoreSound(score)
    }

    // Real-time singing frame accumulator for pitch scoring (calibrated to scoringDifficulty tolerance)
    // Runs on a steady 100ms ticker during active playback so score bars rise smoothly even when StateFlow
    // values saturate or when using external TV audio mixers, and suppresses scoring during intro/instrumental breaks.
    val currentDifficultyState by androidx.compose.runtime.rememberUpdatedState(scoringDifficulty)
    val currentMelodyNotesState by androidx.compose.runtime.rememberUpdatedState(transposedMelodyNotes)
    val currentActiveLyricIdxState by androidx.compose.runtime.rememberUpdatedState(activeLyricIndex)
    val currentDisplayLyricsState by androidx.compose.runtime.rememberUpdatedState(displayLyricLines)
    val currentHasRealLyricsState by androidx.compose.runtime.rememberUpdatedState(lyricsData.hasLyrics)
    val currentFirstLyricStartMsState by androidx.compose.runtime.rememberUpdatedState(firstLyricStartMs)
    val currentInstrumentalState by androidx.compose.runtime.rememberUpdatedState(instrumentalCountdownState.isInstrumental)

    LaunchedEffect(playbackState.isPlaying, songSelectedBgv?.isMp4KaraokeMode) {
        val isSongActivelyPlaying = playbackState.isPlaying || songSelectedBgv?.isMp4KaraokeMode == true
        if (!isSongActivelyPlaying) return@LaunchedEffect

        while (kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]?.isActive != false) {
            delay(100L)

            val curPosMs = midiPlayer.state.value.currentPositionMs
            val pos = if (curPosMs > 0L) curPosMs else lastActivePlaybackPositionMs.get()
            val introCutoff = SongIntroTimingHelper.calculateCutoffMs(currentFirstLyricStartMsState)
            val isIntroActive = SongIntroTimingHelper.shouldShowIntro(
                isSongActive = true,
                currentPositionMs = pos,
                cutoffMs = introCutoff
            )
            if (pos < 1500L || isIntroActive || currentInstrumentalState) {
                continue
            }

            val pitch = micEngine.pitchFlow.value
            val diff = currentDifficultyState
            val notes = currentMelodyNotesState
            val lines = currentDisplayLyricsState
            val actIdx = currentActiveLyricIdxState

            val activeNote = if (notes.isNotEmpty()) {
                MidiMelodyExtractor.getActiveNoteWithTolerance(
                    notes,
                    pos,
                    toleranceBeforeMs = 500L,
                    toleranceAfterMs = 600L
                )
            } else null

            val scoringTargetIdx = if (actIdx in lines.indices) {
                actIdx
            } else if (lines.isNotEmpty()) {
                val effPos = pos + 250L
                lines.indexOfLast { it.timestampMs <= effPos }.coerceAtLeast(0).coerceIn(0, lines.lastIndex)
            } else -1

            val activeLine = if (currentHasRealLyricsState && scoringTargetIdx in lines.indices) {
                lines[scoringTargetIdx]
            } else null

            val isInsideLyricWindow = if (activeLine != null) {
                val lineEnd = if (activeLine.endTimestampMs > activeLine.timestampMs) {
                    activeLine.endTimestampMs + 1200L
                } else {
                    activeLine.timestampMs + 6000L
                }
                pos >= (activeLine.timestampMs - 400L) && pos <= lineEnd
            } else {
                pos >= 3000L
            }

            val hasValidDetectedPitch = pitch != null && pitch.frequencyHz in 45f..1300f && pitch.clarity >= 0.35f

            if (hasValidDetectedPitch && pitch != null) {
                totalVoicedFrames++
                var isFrameMatched = false

                if (activeNote != null) {
                    val rawDiff = kotlin.math.abs(pitch.midiNote - activeNote.noteNumber)
                    val noteDiff = rawDiff % 12f
                    val effectiveDiff = minOf(noteDiff, 12f - noteDiff)
                    if (effectiveDiff <= (diff.pitchToleranceSemitones + 1.5f)) {
                        pitchMatchedFrames++
                        isFrameMatched = true
                    }
                } else if (isInsideLyricWindow && pitch.clarity >= 0.45f) {
                    // MP3/MP4 karaoke songs without MIDI melody notes: score voiced vocal clarity inside lyric phrase
                    pitchMatchedFrames++
                    isFrameMatched = true
                }

                val resolvedIdx = scoringTargetIdx.coerceAtLeast(0)
                val turn = com.example.midikaraokeplayer.ui.component.DuetStanzaResolver.resolveTurn(lines, resolvedIdx, pos)

                if (turn == com.example.midikaraokeplayer.ui.component.DuetSingerTurn.SINGER_1 || turn == com.example.midikaraokeplayer.ui.component.DuetSingerTurn.BOTH) {
                    battleS1VoicedFrames++
                    if (isFrameMatched) {
                        battleS1MatchedFrames++
                    }
                }
                if (turn == com.example.midikaraokeplayer.ui.component.DuetSingerTurn.SINGER_2 || turn == com.example.midikaraokeplayer.ui.component.DuetSingerTurn.BOTH) {
                    battleS2VoicedFrames++
                    if (isFrameMatched) {
                        battleS2MatchedFrames++
                    }
                }

                currentSongScore = BattleHelper.computeLiveSingerScore(totalVoicedFrames, pitchMatchedFrames, diff)
            }
        }
    }

    val handleRecordToggle: () -> Unit = {
        if (performanceRecorder.isRecording.get()) {
            isRecordingActive = false
            coroutineScope.launch {
                val savedFile = withContext(Dispatchers.IO) {
                    performanceRecorder.stopRecording()
                }
                val msg = if (savedFile != null) {
                    "💾 Performance saved: ${savedFile.name} (BosSing/Recordings)"
                } else {
                    "⏹ Recording stopped."
                }
                snackbarHostState.showSnackbar(msg)
            }
        } else {
            if (!micEngine.hasPermission(context)) {
                micPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                coroutineScope.launch {
                    snackbarHostState.showSnackbar("Microphone permission required for recording.")
                }
            } else {
                val currentTitle = selectedMidi?.title ?: dialSongPreview?.title ?: "Singing"
                coroutineScope.launch {
                    val file = withContext(Dispatchers.IO) {
                        if (!micEngine.isRunning.get()) {
                            micEngine.start(context)
                        }
                        micEngine.performanceRecorder = performanceRecorder
                        performanceRecorder.startRecording(currentTitle)
                    }
                    isRecordingActive = performanceRecorder.isRecording.get()
                    if (isRecordingActive && file != null) {
                        snackbarHostState.showSnackbar("🔴 Recording Started: ${file.name}")
                    } else {
                        snackbarHostState.showSnackbar("⚠️ Could not start recording.")
                    }
                }
            }
        }
    }

    val handleStopAction: () -> Unit = {
        songLoadGeneration.incrementAndGet()
        if (performanceRecorder.isRecording.get()) {
            isRecordingActive = false
            coroutineScope.launch {
                val savedFile = withContext(Dispatchers.IO) {
                    performanceRecorder.stopRecording()
                }
                if (savedFile != null) {
                    snackbarHostState.showSnackbar("💾 Performance saved: ${savedFile.name}")
                }
            }
        }
        val curPlaying = midiPlayer.state.value.isPlaying
        if (selectedMidi != null || curPlaying || songSelectedBgv?.isMp4KaraokeMode == true) {
            val isActivelyPlaying = curPlaying && songSelectedBgv?.isMp4KaraokeMode != true

            val finishStop = {
                midiPlayer.stop()
                if (songSelectedBgv?.isMp4KaraokeMode == true) {
                    songSelectedBgv = bgvManager.lastSelectedSongBgv?.takeIf { !it.isMp4KaraokeMode } ?: bgvManager.getInitialBgv()
                }

                // Stop action always triggers the score banner with automatic 00 score & sound for early stop
                triggerSongScore()
            }

            if (isActivelyPlaying) {
                midiPlayer.fadeOutAndStop(durationMs = 600L) {
                    finishStop()
                }
            } else {
                finishStop()
            }
        } else {
            // Idle
            dialBuffer = ""
            dialSongPreview = null
        }
    }

    val handleNextAction: () -> Unit = {
        midiPlayer.triggerAudioPanic()
        if (performanceRecorder.isRecording.get()) {
            isRecordingActive = false
            coroutineScope.launch {
                val savedFile = withContext(Dispatchers.IO) {
                    performanceRecorder.stopRecording()
                }
                if (savedFile != null) {
                    snackbarHostState.showSnackbar("💾 Performance saved: ${savedFile.name}")
                }
            }
        }
        val next = songLibraryManager.popNextQueuedSong()
        if (next != null) {
            if (midiPlayer.state.value.isPlaying && songSelectedBgv?.isMp4KaraokeMode != true) {
                midiPlayer.fadeOutAndStop(durationMs = 600L) {
                    playSongItem(next)
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar("Playing Next Reserved: ${next.title}")
                    }
                }
            } else {
                playSongItem(next)
                coroutineScope.launch {
                    snackbarHostState.showSnackbar("Playing Next Reserved: ${next.title}")
                }
            }
        } else {
            handleStopAction()
        }
    }

    DisposableEffect(midiPlayer) {
        midiPlayer.onCompletionListener = {
            if (performanceRecorder.isRecording.get()) {
                isRecordingActive = false
                coroutineScope.launch {
                    val savedFile = withContext(Dispatchers.IO) {
                        performanceRecorder.stopRecording()
                    }
                    if (savedFile != null) {
                        snackbarHostState.showSnackbar("💾 Performance saved: ${savedFile.name}")
                    }
                }
            }
            triggerSongScore()
        }
        onDispose {
            midiPlayer.onCompletionListener = null
        }
    }

    // Phase 18: Wireless Smartphone Web Remote HTTP Server & QR Code State
    var showQrRemoteDialog by remember { mutableStateOf(false) }
    var cachedQrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    val isQrDialogShowingState by rememberUpdatedState(showQrRemoteDialog)

    DisposableEffect(context, songLibraryManager, countdownManager) {
        val appContext = context.applicationContext
        val memoryCallbacks = object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                songLibraryManager.trimMemory(level)
                if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
                    countdownManager.clearCache()
                    SongbookExporter.invalidateCache(appContext)
                    if (!isQrDialogShowingState) {
                        val oldBmp = cachedQrBitmap
                        cachedQrBitmap = null
                        if (oldBmp != null && !oldBmp.isRecycled) {
                            oldBmp.recycle()
                        }
                    }
                }
            }

            override fun onConfigurationChanged(newConfig: Configuration) = Unit

            @Deprecated("Deprecated in Java")
            override fun onLowMemory() {
                songLibraryManager.trimMemory(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND)
                countdownManager.clearCache()
                SongbookExporter.invalidateCache(appContext)
                if (!isQrDialogShowingState) {
                    val oldBmp = cachedQrBitmap
                    cachedQrBitmap = null
                    if (oldBmp != null && !oldBmp.isRecycled) {
                        oldBmp.recycle()
                    }
                }
            }
        }
        appContext.registerComponentCallbacks(memoryCallbacks)
        onDispose {
            appContext.unregisterComponentCallbacks(memoryCallbacks)
        }
    }
    var isHttpServerEnabled by remember { mutableStateOf(true) }
    var adminPassword by remember {
        mutableStateOf(karaokePrefs.getString("admin_password", "BosSingAdmin") ?: "BosSingAdmin")
    }

    val httpServer = remember {
        KaraokeHttpServer(
            port = 8080,
            context = context,
            getStatus = {
                val currentPlayState = midiPlayer.state.value
                val hasActiveSong = selectedMidi != null || currentPlayState.isPlaying || songSelectedBgv?.isMp4KaraokeMode == true
                val curLyrics = lyricsManager.lyricsState.value
                val curIdx = if (curLyrics.hasLyrics) {
                    LyricsManager.findActiveIndex(curLyrics.lines, currentPlayState.currentPositionMs)
                } else {
                    currentLyricIndex
                }
                KaraokeHttpServer.ServerStatus(
                    isPlaying = currentPlayState.isPlaying || songSelectedBgv?.isMp4KaraokeMode == true,
                    currentSongTitle = selectedMidi?.title ?: "Select a Song",
                    currentArtist = currentPlayingArtist,
                    currentKey = currentKey,
                    currentTempo = currentTempo,
                    queueCount = libraryQueue.size,
                    queuedSongTitles = libraryQueue.map { it.title },
                    isMelodyGuideOn = isMelodyGuideOn,
                    melodyGuideMode = melodyGuideMode.name,
                    queuedSongs = libraryQueue.mapIndexed { idx, s ->
                        KaraokeHttpServer.QueuedSongInfo(
                            index = idx,
                            songNumber = s.songNumber,
                            title = s.title,
                            artist = s.artist,
                            singerName = s.reservedBy
                        )
                    },
                    isSongActive = hasActiveSong,
                    isRecording = isRecordingActive,
                    crowdRatingAvg = crowdRatingManager.averageRating,
                    crowdRatingCount = crowdRatingManager.voteCount,
                    currentSinger = currentPlayingSingerName ?: "",
                    isBattle = BattleHelper.parseBattleSingers(currentPlayingSingerName) != null,
                    battleSinger1 = BattleHelper.parseBattleSingers(currentPlayingSingerName)?.first ?: "",
                    battleSinger2 = BattleHelper.parseBattleSingers(currentPlayingSingerName)?.second ?: "",
                    battleVotes1 = battleVotes1,
                    battleVotes2 = battleVotes2,
                    musicVolume = currentPlayState.volume,
                    isMuted = currentPlayState.isMuted,
                    bgvText = bgvButtonText,
                    isMicEnabled = isMicEnabled,
                    micVolume = micVolume,
                    echoLevel = echoLevel,
                    vocalPreset = vocalPreset.id,
                    isNoiseGateEnabled = isNoiseGateEnabled,
                    isTonePresenceEnabled = isTonePresenceEnabled,
                    bgvDimmer = bgvDimmerLevel,
                    currentPositionMs = currentPlayState.currentPositionMs,
                    activeLyricIndex = curIdx,
                    totalDurationMs = currentPlayState.durationMs,
                    highlightColorHex = lyricSettingsManager.settings.value.highlightColorHex,
                    outlineThickness = lyricSettingsManager.settings.value.outlineThickness,
                    fontDisplayName = lyricSettingsManager.settings.value.fontDisplayName,
                    isAppForeground = isAppForegroundAtomic.get()
                )
            },
            searchSongs = { query ->
                songLibraryManager.searchSongs(query)
            },
            onReserveSong = { num, isFirst, singerName ->
                if (!isAppForegroundAtomic.get()) return@KaraokeHttpServer false
                val found = songLibraryManager.findSongByNumber(num)
                if (found != null) {
                    val cleanSinger = singerName?.trim()?.ifBlank { null }
                    val song = if (cleanSinger != null) {
                        found.copy(reservedBy = cleanSinger)
                    } else {
                        found
                    }
                    if (isFirst) {
                        songLibraryManager.addToQueueFirst(song)
                    } else {
                        songLibraryManager.addToQueue(song)
                    }
                    coroutineScope.launch(Dispatchers.Main) {
                        if (cleanSinger != null) {
                            val existingIdx = checkedInSingers.indexOfFirst { normalizeSinger(it) == normalizeSinger(cleanSinger) }
                            if (existingIdx < 0) {
                                checkedInSingers.add(0, cleanSinger)
                                karaokePrefs.edit().putStringSet("registered_singers", checkedInSingers.toSet()).apply()
                            }
                        }
                        dialBuffer = ""
                        dialSongPreview = null
                        val singerTag = if (cleanSinger != null) " ($cleanSinger 🎤)" else ""
                        val sNum = if (song.songNumber != null) "#${song.songNumber.toString().padStart(6, '0')} " else ""
                        val bannerText = if (cleanSinger != null) {
                            "📱 🎤 $cleanSinger reserved: $sNum${song.title}"
                        } else {
                            "📱 Reserved: $sNum${song.title}"
                        }
                        partyReservationBanner = bannerText
                        reservationBannerJob?.cancel()
                        reservationBannerJob = coroutineScope.launch {
                            delay(4500L)
                            partyReservationBanner = null
                        }
                        snackbarHostState.showSnackbar("📱 Phone Remote Reserved: ${song.title}$singerTag")
                    }
                    true
                } else false
            },
            onControlAction = { action ->
                if (!isAppForegroundAtomic.get()) return@KaraokeHttpServer
                coroutineScope.launch(Dispatchers.Main) {
                    when {
                        action.startsWith("digit_") -> {
                            val digitChar = action.removePrefix("digit_").firstOrNull()
                            if (digitChar != null && digitChar in '0'..'9') {
                                handleDigitInput(digitChar)
                            }
                        }
                        action == "cancel_digit" -> {
                            if (dialBuffer.isNotEmpty()) {
                                dialBuffer = dialBuffer.dropLast(1)
                                val num = dialBuffer.toIntOrNull()
                                dialSongPreview = if (num != null) songLibraryManager.findSongByNumber(num) else null
                            }
                        }
                        action == "clear_dial" -> {
                            dialBuffer = ""
                            dialSongPreview = null
                        }
                        action.startsWith("play_song:") -> {
                            dialBuffer = ""
                            dialSongPreview = null
                            val rest = action.removePrefix("play_song:")
                            val parts = rest.split(":", limit = 2)
                            val numStr = parts[0]
                            val singer = parts.getOrNull(1)?.trim()?.ifBlank { null }
                            val num = numStr.toIntOrNull()
                            val song = if (num != null) songLibraryManager.findSongByNumber(num) else null
                            if (song != null) {
                                val songToPlay = if (!singer.isNullOrBlank()) song.copy(reservedBy = singer) else song
                                if (!singer.isNullOrBlank()) {
                                    val cleanSinger = singer.trim()
                                    val existingIdx = checkedInSingers.indexOfFirst { normalizeSinger(it) == normalizeSinger(cleanSinger) }
                                    if (existingIdx < 0) {
                                        checkedInSingers.add(0, cleanSinger)
                                        karaokePrefs.edit().putStringSet("registered_singers", checkedInSingers.toSet()).apply()
                                    }
                                }
                                val sNum = if (song.songNumber != null) "#${song.songNumber.toString().padStart(6, '0')} " else ""
                                val bannerText = if (!singer.isNullOrBlank()) {
                                    "📱 🎤 ${singer.trim()} playing: $sNum${song.title}"
                                } else {
                                    "📱 Playing: $sNum${song.title}"
                                }
                                partyReservationBanner = bannerText
                                reservationBannerJob?.cancel()
                                reservationBannerJob = coroutineScope.launch {
                                    delay(4500L)
                                    partyReservationBanner = null
                                }
                                playSongItem(songToPlay)
                            }
                        }
                        action.startsWith("remove_queue:") -> {
                            val idxStr = action.removePrefix("remove_queue:")
                            val idx = idxStr.toIntOrNull()
                            if (idx != null && idx in libraryQueue.indices) {
                                val removedTitle = libraryQueue[idx].title
                                songLibraryManager.removeFromQueue(idx)
                                snackbarHostState.showSnackbar("Removed: $removedTitle")
                            }
                        }
                        action.startsWith("remove_singer:") -> {
                            val singerToRemove = action.removePrefix("remove_singer:").trim()
                            val norm = normalizeSinger(singerToRemove)
                            if (norm.isNotBlank()) {
                                checkedInSingers.removeAll { normalizeSinger(it) == norm }
                                karaokePrefs.edit().putStringSet("registered_singers", checkedInSingers.toSet()).apply()
                                if (normalizeSinger(currentPlayingSingerName ?: "") == norm) {
                                    currentPlayingSingerName = null
                                }
                                snackbarHostState.showSnackbar("Removed player: $singerToRemove")
                            }
                        }
                        action == "clear_queue" -> {
                            songLibraryManager.clearQueue()
                            snackbarHostState.showSnackbar("Cleared reserved queue")
                        }
                        action == "play_pause" -> {
                            if (selectedMidi == null && !midiPlayer.state.value.isPlaying) {
                                val next = songLibraryManager.popNextQueuedSong()
                                if (next != null) {
                                    playSongItem(next)
                                }
                            } else {
                                midiPlayer.togglePlayPause()
                            }
                        }
                        action == "stop" -> handleStopAction()
                        action == "next" -> handleNextAction()
                        action == "prev" -> {
                            if (midiPlayer.state.value.isPlaying) {
                                midiPlayer.seekTo(0f)
                            } else {
                                handleStopAction()
                            }
                        }
                        action == "record" || action == "cheer" -> {
                            handleRecordToggle()
                        }
                        action == "reset_leaderboard" -> {
                            leaderboardManager.clearLeaderboard()
                            snackbarHostState.showSnackbar("🏆 Hall of Fame scores reset")
                        }
                        action == "roulette" || action == "open_roulette" -> {
                            rouletteSpinTrigger = 0L
                            rouletteInitialGameMode = PartyGameMode.MENU
                            showRouletteDialog = true
                        }
                        action.startsWith("open_roulette:") -> {
                            val modeStr = action.removePrefix("open_roulette:").trim()
                            rouletteSpinTrigger = 0L
                            rouletteInitialGameMode = when (modeStr) {
                                "singer" -> PartyGameMode.SINGER_PICKER
                                "song" -> PartyGameMode.MYSTERY_SONG
                                "dare" -> PartyGameMode.PARTY_DARE
                                "battle" -> PartyGameMode.BATTLE_1V1
                                "all" -> PartyGameMode.ALL_IN_ROULETTE
                                else -> PartyGameMode.MENU
                            }
                            showRouletteDialog = true
                        }
                        action == "roulette_spin" -> {
                            showRouletteDialog = true
                            rouletteSpinTrigger = System.currentTimeMillis()
                        }
                        action == "close_roulette" -> {
                            showRouletteDialog = false
                            rouletteSpinTrigger = 0L
                        }
                        action.startsWith("start_duet_battle:") -> {
                            val pairRaw = action.removePrefix("start_duet_battle:").trim()
                            val parsed = BattleHelper.parseBattleSingers(pairRaw)
                            val cleanPair = if (parsed != null) {
                                "${parsed.first} vs ${parsed.second}"
                            } else if (pairRaw.isNotBlank()) {
                                "$pairRaw vs Singer 2"
                            } else {
                                "Singer 1 vs Singer 2"
                            }
                            currentPlayingSingerName = cleanPair
                            battleVotes1 = 0
                            battleVotes2 = 0
                            val b = BattleHelper.parseBattleSingers(cleanPair)
                            val bannerText = if (b != null) {
                                "⚔️ BATTLE DUET: 🩵 ${b.first} ⚡VS⚡ 🔴 ${b.second}!"
                            } else {
                                "⚔️ BATTLE DUET ACTIVATED: $cleanPair"
                            }
                            partyReservationBanner = bannerText
                            reservationBannerJob?.cancel()
                            reservationBannerJob = coroutineScope.launch {
                                delay(4500L)
                                partyReservationBanner = null
                            }
                        }
                        action.startsWith("stop_duet_battle:") -> {
                            val soloRaw = action.removePrefix("stop_duet_battle:").trim()
                            val cleanSolo = soloRaw.substringBefore(" vs ").substringBefore(" VS ").trim().ifBlank { null }
                            currentPlayingSingerName = cleanSolo
                            battleVotes1 = 0
                            battleVotes2 = 0
                            partyReservationBanner = "🎤 SOLO STAGE: ${cleanSolo ?: "Solo Singer"}"
                            reservationBannerJob?.cancel()
                            reservationBannerJob = coroutineScope.launch {
                                delay(3500L)
                                partyReservationBanner = null
                            }
                        }
                        action == "vote_battle:1" -> {
                            battleVotes1++
                            val battle = BattleHelper.parseBattleSingers(currentPlayingSingerName)
                            val name = battle?.first ?: "Red Team"
                            val reaction = LiveReaction(
                                emoji = "🔥",
                                label = "Cheered for $name! (Team Red)",
                                senderName = "Duel Vote"
                            )
                            coroutineScope.launch {
                                liveReactions.add(reaction)
                                activeReactionCombo++
                                reactionComboResetJob?.cancel()
                                reactionComboResetJob = coroutineScope.launch {
                                    delay(2800L)
                                    activeReactionCombo = 0
                                }
                                delay(2600L)
                                liveReactions.remove(reaction)
                            }
                        }
                        action == "vote_battle:2" -> {
                            battleVotes2++
                            val battle = BattleHelper.parseBattleSingers(currentPlayingSingerName)
                            val name = battle?.second ?: "Blue Team"
                            val reaction = LiveReaction(
                                emoji = "⚡",
                                label = "Cheered for $name! (Team Blue)",
                                senderName = "Duel Vote"
                            )
                            coroutineScope.launch {
                                liveReactions.add(reaction)
                                activeReactionCombo++
                                reactionComboResetJob?.cancel()
                                reactionComboResetJob = coroutineScope.launch {
                                    delay(2800L)
                                    activeReactionCombo = 0
                                }
                                delay(2600L)
                                liveReactions.remove(reaction)
                            }
                        }
                        action == "key_up" -> {
                            val newKey = (currentKey + 1).coerceIn(-6, 6)
                            applyKeyOrTempoChange(newKey, currentTempo)
                        }
                        action == "key_down" -> {
                            val newKey = (currentKey - 1).coerceIn(-6, 6)
                            applyKeyOrTempoChange(newKey, currentTempo)
                        }
                        action == "tempo_up" -> {
                            val newTempo = (currentTempo + 1).coerceIn(-5, 5)
                            applyKeyOrTempoChange(currentKey, newTempo)
                        }
                        action == "tempo_down" -> {
                            val newTempo = (currentTempo - 1).coerceIn(-5, 5)
                            applyKeyOrTempoChange(currentKey, newTempo)
                        }
                        action == "melody_toggle" -> {
                            val nextMode = melodyGuideMode.next()
                            applyPlaybackModifications(currentKey, currentTempo, nextMode, customMelodyVolume)
                            val msg = when (nextMode) {
                                MelodyGuideMode.OFF -> "📱 Remote: Melody Guide OFF (Solo Vocals)"
                                MelodyGuideMode.SOFT -> "📱 Remote: Melody Guide SOFT (~35% subtle)"
                                MelodyGuideMode.FULL -> "📱 Remote: Melody Guide FULL (100% lead)"
                                MelodyGuideMode.AUTO -> "📱 Remote: Melody Guide AUTO (Smart Mic Sense)"
                            }
                            snackbarHostState.showSnackbar(msg)
                        }
                        action == "bgv" -> {
                            onCycleBgv()
                        }
                        action.startsWith("bgv_dimmer:") -> {
                            val level = action.removePrefix("bgv_dimmer:").toFloatOrNull()
                            if (level != null) onBgvDimmerLevelChange(level)
                        }
                        action == "vol_up" -> {
                            val newVol = (midiPlayer.state.value.volume + 0.05f).coerceIn(0f, 1f)
                            midiPlayer.setVolume(newVol)
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Master Volume: ${(newVol * 100).toInt()}%")
                            }
                        }
                        action == "vol_down" -> {
                            val newVol = (midiPlayer.state.value.volume - 0.05f).coerceIn(0f, 1f)
                            midiPlayer.setVolume(newVol)
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Master Volume: ${(newVol * 100).toInt()}%")
                            }
                        }
                        action.startsWith("vol_set:") -> {
                            val volVal = action.removePrefix("vol_set:").toFloatOrNull()?.coerceIn(0f, 1f) ?: 1f
                            midiPlayer.setVolume(volVal)
                        }
                        action == "vol_mute" -> {
                            midiPlayer.toggleMute()
                            coroutineScope.launch {
                                val state = if (midiPlayer.state.value.isMuted) "Unmuted" else "Muted"
                                snackbarHostState.showSnackbar("Master Volume: $state")
                            }
                        }
                        action == "mic_toggle" -> {
                            onToggleMic(!isMicEnabled)
                        }
                        action.startsWith("mic_volume:") -> {
                            val v = action.removePrefix("mic_volume:").toFloatOrNull()?.coerceIn(0f, 1.5f)
                            if (v != null) onMicVolumeChange(v)
                        }
                        action.startsWith("echo_level:") -> {
                            val e = action.removePrefix("echo_level:").toFloatOrNull()?.coerceIn(0f, 1f)
                            if (e != null) onEchoLevelChange(e)
                        }
                        action.startsWith("vocal_preset:") -> {
                            val id = action.removePrefix("vocal_preset:").trim()
                            val preset = VocalReverbPreset.fromId(id)
                            onVocalPresetChange(preset)
                            snackbarHostState.showSnackbar("Vocal Preset: ${preset.displayName}")
                        }
                        action == "noise_gate_toggle" -> {
                            val next = !isNoiseGateEnabled
                            onNoiseGateToggle(next)
                            snackbarHostState.showSnackbar("Anti-Hum Noise Gate: ${if (next) "ON" else "OFF"}")
                        }
                        action == "tone_presence_toggle" -> {
                            val next = !isTonePresenceEnabled
                            onTonePresenceToggle(next)
                            snackbarHostState.showSnackbar("Vocal Clarity Boost: ${if (next) "ON" else "OFF"}")
                        }
                    }
                }
            },
            getSongbookBytes = {
                com.example.midikaraokeplayer.library.SongbookExporter.getOrGenerateHtmlSongbookBytes(
                    context,
                    songLibraryManager.getAllSongs()
                )
            },
            getSoundBytes = { fileName ->
                val digit = fileName.removePrefix("n").substringBefore(".").firstOrNull()
                if (digit != null && digit in '0'..'9') {
                    buttonVoiceSoundManager.getVoiceBytes(digit)
                } else null
            },
            getLeaderboard = {
                leaderboardManager.getTopScores(15)
            },
            getCatalogPage = { query, letter, page, limit ->
                songLibraryManager.getCatalogPage(query, letter, page, limit)
            },
            getCategorySongs = { category, query, page, limit ->
                songLibraryManager.getCategorySongs(category, query, page, limit)
            },
            getAdminPassword = { adminPassword.ifBlank { "BosSingAdmin" } },
            onResetLeaderboard = {
                leaderboardManager.clearLeaderboard()
                coroutineScope.launch {
                    snackbarHostState.showSnackbar("🏆 Hall of Fame scores reset")
                }
            },
            onReaction = { emoji, label, senderName ->
                // Phase 24: Real-time Live Crowd Reaction from mobile remote
                val reaction = LiveReaction(
                    emoji = emoji,
                    label = label,
                    senderName = senderName
                )
                coroutineScope.launch(Dispatchers.Main) {
                    liveReactions.add(reaction)
                    activeReactionCombo++
                    reactionComboResetJob?.cancel()
                    reactionComboResetJob = coroutineScope.launch {
                        delay(2800L)
                        activeReactionCombo = 0
                    }
                    delay(2600L)
                    liveReactions.remove(reaction)
                }
            },
            onSoundboard = { soundId, senderName ->
                val cleanSender = senderName?.trim()?.ifBlank { "Guest DJ" } ?: "Guest DJ"
                val soundTitle = soundId.trim().removeSuffix(".mp3")
                val emoji = when (soundTitle.lowercase()) {
                    "2beses" -> "✌️"
                    "buseng" -> "👑"
                    "buzzer" -> "🚨"
                    "fahhh" -> "💨"
                    "horn" -> "📢"
                    "iyot" -> "🤪"
                    "kupal" -> "💣"
                    "laugh" -> "😂"
                    else -> "🔊"
                }
                coroutineScope.launch(Dispatchers.Main) {
                    val reaction = LiveReaction(
                        emoji = emoji,
                        label = "$soundTitle ($cleanSender)",
                        senderName = cleanSender
                    )
                    liveReactions.add(reaction)
                    activeReactionCombo++
                    reactionComboResetJob?.cancel()
                    reactionComboResetJob = coroutineScope.launch {
                        delay(2800L)
                        activeReactionCombo = 0
                    }
                    djSoundboardManager.playSound(soundId)
                    delay(2600L)
                    liveReactions.remove(reaction)
                }
                true
            },
            getSoundboardList = {
                djSoundboardManager.getAvailableSounds()
            },
            onRateSong = { rating, guestName ->
                val accepted = crowdRatingManager.submitRating(guestId = guestName ?: "Judge", rating = rating)
                if (accepted) {
                    val judge = guestName?.trim()?.ifBlank { "Guest Judge" } ?: "Guest Judge"
                    val reaction = LiveReaction(
                        emoji = "⭐",
                        label = "$rating Stars! (Judge)",
                        senderName = judge
                    )
                    coroutineScope.launch(Dispatchers.Main) {
                        liveReactions.add(reaction)
                        activeReactionCombo++
                        reactionComboResetJob?.cancel()
                        reactionComboResetJob = coroutineScope.launch {
                            delay(2800L)
                            activeReactionCombo = 0
                        }
                        delay(2800L)
                        liveReactions.remove(reaction)
                    }
                }
                accepted
            },
            onSendGreeting = { message, senderName ->
                val greeting = LiveGreeting(
                    message = message,
                    senderName = senderName
                )
                coroutineScope.launch(Dispatchers.Main) {
                    liveGreetings.add(greeting)
                    val senderStr = if (!senderName.isNullOrBlank()) "from ${senderName.trim()}" else ""
                    val snackbarJob = coroutineScope.launch {
                        snackbarHostState.showSnackbar("💌 New TV Greeting $senderStr: $message")
                    }
                    // Snappy 5.5-second display on TV marquee banner
                    delay(5500L)
                    liveGreetings.remove(greeting)
                    snackbarJob.cancel()
                }
                true
            },
            onCheckInWithOld = { singerName, avatar, oldName ->
                val cleanName = singerName.trim()
                val cleanAvatar = avatar.trim().ifBlank { "🎤" }
                val displayTag = if (cleanName.startsWith(cleanAvatar)) cleanName else "$cleanAvatar $cleanName"

                coroutineScope.launch(Dispatchers.Main) {
                    if (!oldName.isNullOrBlank()) {
                        val oldNorm = normalizeSinger(oldName)
                        checkedInSingers.removeAll {
                            val norm = normalizeSinger(it)
                            norm == oldNorm
                        }
                        if (normalizeSinger(currentPlayingSingerName ?: "") == oldNorm) {
                            currentPlayingSingerName = displayTag
                        }
                        songLibraryManager.updateSingerNameInQueue(oldNorm, displayTag)
                    }
                    val existingIdx = checkedInSingers.indexOfFirst { normalizeSinger(it) == normalizeSinger(cleanName) }
                    if (existingIdx >= 0) {
                        checkedInSingers[existingIdx] = displayTag
                    } else {
                        checkedInSingers.add(0, displayTag)
                    }
                    karaokePrefs.edit().putStringSet("registered_singers", checkedInSingers.toSet()).apply()

                    val isRename = !oldName.isNullOrBlank() && normalizeSinger(oldName) != normalizeSinger(cleanName)
                    if (isRename) {
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar("✏️ ${oldName.trim()} renamed to $displayTag")
                        }
                    }
                }
                true
            },
            getAllSongs = {
                songLibraryManager.getAllSongs()
            },
            getCurrentLyrics = {
                val cur = lyricsManager.lyricsState.value
                if (cur.hasLyrics) {
                    cur.lines
                } else if (selectedMidi != null) {
                    listOf(
                        LyricLine(0L, "No embedded lyrics found in this MIDI file."),
                        LyricLine(0L, "Tap 'LRC' in Settings to load external lyrics,"),
                        LyricLine(0L, "or enjoy instrumental MIDI playback!"),
                        LyricLine(0L, "♪ ♪ ♪")
                    )
                } else {
                    emptyList()
                }
            }
        )
    }

    LaunchedEffect(isHttpServerEnabled) {
        if (isHttpServerEnabled) {
            val currentUrl = withContext(Dispatchers.IO) {
                httpServer.start()
                httpServer.serverUrl
            }
            if (currentUrl.isNotEmpty()) {
                val bmp = withContext(Dispatchers.Default) {
                    val qrContent = if (currentUrl.contains("?")) "$currentUrl&qr=1" else if (currentUrl.endsWith("/")) "${currentUrl}?qr=1" else "$currentUrl/?qr=1"
                    try {
                        com.example.midikaraokeplayer.util.QrCodeHelper.generateQrBitmap(
                            content = qrContent,
                            width = 512,
                            height = 512,
                            darkColor = android.graphics.Color.BLACK,
                            lightColor = android.graphics.Color.WHITE
                        )
                    } catch (_: Exception) {
                        null
                    }
                }
                cachedQrBitmap = bmp
            }
        } else {
            withContext(Dispatchers.IO) {
                httpServer.stop()
            }
        }
    }

    DisposableEffect(httpServer) {
        onDispose {
            httpServer.stop()
        }
    }

    val librarySongPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch(Dispatchers.IO) {
                val fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "song"
                val lower = fileName.lowercase()
                if (lower.endsWith(".mp4") || lower.endsWith(".m4v") || lower.endsWith(".webm") || lower.endsWith(".mkv")) {
                    val result = VideoFileHelper.parseVideoDetails(context, uri)
                    withContext(Dispatchers.Main) {
                        result.onSuccess { info ->
                            songLibraryManager.addSong(
                                uri = uri,
                                fileName = info.fileName,
                                fileSizeFormatted = info.fileSizeFormatted,
                                mediaType = SongMediaType.MP4
                            )
                            snackbarHostState.showSnackbar("Added to Songbook: ${info.fileName}")
                        }.onFailure { err ->
                            userErrorMessage = err.localizedMessage ?: "Failed to add video file."
                        }
                    }
                } else {
                    val result = MidiFileHelper.parseMidiHeader(context, uri)
                    withContext(Dispatchers.Main) {
                        result.onSuccess { metadata ->
                            songLibraryManager.addSong(
                                uri = uri,
                                fileName = metadata.fileName,
                                fileSizeFormatted = metadata.fileSizeFormatted,
                                mediaType = SongMediaType.MIDI,
                                customTitle = metadata.title
                            )
                            snackbarHostState.showSnackbar("Added to Songbook: ${metadata.fileName}")
                        }.onFailure { err ->
                            userErrorMessage = err.localizedMessage ?: "Failed to add MIDI file."
                        }
                    }
                }
            }
        }
    }

    // Folder Scanner Launcher (BosSing folder and recursive subfolders)
    val scanFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Scanning selected folder & subfolders for karaoke songs...")
                val added = songLibraryManager.scanDocumentTree(context, treeUri)
                snackbarHostState.showSnackbar("Scan complete! Added $added songs to Songbook.")
            }
        }
    }

    // Storage Access Framework MIDI Document Picker
    val midiPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val loadGen = songLoadGeneration.incrementAndGet()
            playbackModGeneration.incrementAndGet()
            // Ensure MP4 karaoke video stops, and auto-rotate BGV if in Auto mode (Option A)
            if (bgvManager.isAutoMode) {
                val autoBgv = bgvManager.pickBgvForNewSong()
                if (autoBgv != null) {
                    songSelectedBgv = autoBgv
                }
            } else {
                if (songSelectedBgv?.isMp4KaraokeMode == true) {
                    songSelectedBgv = bgvManager.lastSelectedSongBgv?.takeIf { !it.isMp4KaraokeMode } ?: bgvManager.getInitialBgv()
                } else if (songSelectedBgv != null) {
                    songSelectedBgv = songSelectedBgv?.copy(isMuted = true)
                }
            }
            bgvButtonText = bgvManager.getBgvButtonLabel()

            coroutineScope.launch(Dispatchers.IO) {
                val parseResult = MidiFileHelper.parseMidiHeader(context, uri)
                parseResult.onSuccess { metadata ->
                    val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    val extractedMelody = if (rawBytes != null) MidiMelodyExtractor.extractMelodyNotes(rawBytes) else emptyList()
                    val normGain = if (rawBytes != null) MidiMelodyExtractor.calculateMidiVolumeNormalizationGain(rawBytes) else 1.0f
                    val lyrics = lyricsManager.onMidiLoaded(uri)
                    val playUri = prepareMidiPlayUri(rawBytes, uri)

                    withContext(Dispatchers.Main) {
                        if (songLoadGeneration.get() != loadGen || !isAppForegroundAtomic.get()) {
                            return@withContext
                        }
                        selectedMidi = metadata
                        currentPlayingArtist = ""
                        currentLyricIndex = 0
                        currentKey = 0
                        currentTempo = 0
                        currentRawMidiBytes = rawBytes
                        melodyNotes = extractedMelody
                        currentSongScore = 0
                        pitchMatchedFrames = 0
                        totalVoicedFrames = 0
                        battleS1VoicedFrames = 0
                        battleS1MatchedFrames = 0
                        battleS2VoicedFrames = 0
                        battleS2MatchedFrames = 0

                        // Automatically add to Song Library catalog
                        songLibraryManager.addSong(
                            uri = uri,
                            fileName = metadata.fileName,
                            fileSizeFormatted = metadata.fileSizeFormatted,
                            mediaType = SongMediaType.MIDI,
                            customTitle = metadata.title
                        )

                        midiPlayer.songNormalizationGain = normGain
                        midiPlayer.setKeyTranspose(0)
                        midiPlayer.setPlaybackSpeed(1.0f)
                        midiPlayer.setMelodyGuideMode(melodyGuideMode, customMelodyVolume)
                        val loadResult = midiPlayer.loadMidi(playUri, autoPlay = true)
                        loadResult.onSuccess {
                            val lyricStatus = if (lyrics.hasLyrics) {
                                "${lyrics.lines.size} embedded lyrics"
                            } else {
                                "No embedded lyrics (Tap LRC to load)"
                            }
                            snackbarHostState.showSnackbar(
                                message = "Playing: ${metadata.fileName} [$lyricStatus]"
                            )
                        }.onFailure { error ->
                            userErrorMessage = error.localizedMessage ?: "Failed to play MIDI file."
                        }
                    }
                }.onFailure { error ->
                    withContext(Dispatchers.Main) {
                        if (songLoadGeneration.get() == loadGen) {
                            userErrorMessage = error.localizedMessage ?: "Failed to validate selected MIDI file."
                        }
                    }
                }
            }
        }
    }



    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val result = VideoFileHelper.parseVideoDetails(context, uri)
            result.onSuccess { info ->
                songSelectedBgv = info
                bgvManager.setSelectedBgv(info)
                coroutineScope.launch {
                    snackbarHostState.showSnackbar("Background Video: ${info.fileName}")
                }
            }.onFailure { err ->
                userErrorMessage = err.localizedMessage ?: "Invalid video file selected."
            }
        }
    }



    // Song Intro Title & Artist Splash timing (calculates when intro ends and lyrics start)
    val introCutoffMs = remember(firstLyricStartMs) {
        SongIntroTimingHelper.calculateCutoffMs(firstLyricStartMs)
    }

    val isSongIntroSplashVisible = remember(isSongActive, playbackState.currentPositionMs, introCutoffMs) {
        SongIntroTimingHelper.shouldShowIntro(
            isSongActive = isSongActive,
            currentPositionMs = playbackState.currentPositionMs,
            cutoffMs = introCutoffMs
        )
    }

    val lyricsVisibilityAlpha by animateFloatAsState(
        targetValue = if (isSongIntroSplashVisible || instrumentalCountdownState.isInstrumental) 0f else 1f,
        animationSpec = tween(350),
        label = "LyricsFadeTransition"
    )

    val currentSongArtist = remember(currentPlayingArtist, selectedMidi) {
        if (currentPlayingArtist.isNotBlank()) {
            currentPlayingArtist
        } else if (selectedMidi != null) {
            val parsed = com.example.midikaraokeplayer.library.SongNameParser.parse(selectedMidi!!.fileName)
            if (parsed.artist.isNotBlank() && !parsed.artist.equals("Unknown Artist", ignoreCase = true)) {
                parsed.artist
            } else ""
        } else ""
    }

    val lrcActive = lyricsData.hasLyrics
    val lrcLabel = when (lyricsData.source) {
        LyricsSource.EMBEDDED_MIDI -> "MIDI LYRICS"
        LyricsSource.EXTERNAL_LRC -> "LRC: ON"
        LyricsSource.NONE -> "LRC: OFF"
    }

    val onNextLyricAction: () -> Unit = {
        val nextSong = songLibraryManager.popNextQueuedSong()
        if (nextSong != null) {
            midiPlayer.triggerAudioPanic()
            if (midiPlayer.state.value.isPlaying && songSelectedBgv?.isMp4KaraokeMode != true) {
                midiPlayer.fadeOutAndStop(durationMs = 600L) {
                    playSongItem(nextSong)
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar("Playing Next Reserved Song: ${nextSong.title}")
                    }
                }
            } else {
                playSongItem(nextSong)
                coroutineScope.launch {
                    snackbarHostState.showSnackbar("Playing Next Reserved Song: ${nextSong.title}")
                }
            }
        } else if (lyricsData.hasLyrics) {
            val next = (activeLyricIndex + 1).coerceAtMost(lyricsData.lines.lastIndex)
            val targetMs = lyricsData.lines[next].timestampMs
            val duration = midiPlayer.state.value.durationMs.coerceAtLeast(1L)
            midiPlayer.seekTo((targetMs.toFloat() / duration).coerceIn(0f, 1f))
        } else {
            currentLyricIndex = (currentLyricIndex + 1) % displayLyricLines.size
        }
    }

    val onPreviousLyricAction = {
        if (lyricsData.hasLyrics) {
            val prev = (activeLyricIndex - 1).coerceAtLeast(0)
            val targetMs = lyricsData.lines[prev].timestampMs
            val duration = midiPlayer.state.value.durationMs.coerceAtLeast(1L)
            midiPlayer.seekTo((targetMs.toFloat() / duration).coerceIn(0f, 1f))
        } else {
            currentLyricIndex = (currentLyricIndex - 1 + displayLyricLines.size) % displayLyricLines.size
        }
    }

    val onSeekToLineAction: (LyricLine) -> Unit = { line ->
        val dur = midiPlayer.state.value.durationMs
        if (dur > 0) {
            val fraction = (line.timestampMs.toFloat() / dur).coerceIn(0f, 1f)
            midiPlayer.seekTo(fraction)
        }
    }

    // Android TV / D-pad Initial & Dialog Restoration Focus Requesters
    val playPauseFocusRequester = remember { FocusRequester() }
    val headerSettingsFocusRequester = remember { FocusRequester() }

    val isAnyDialogOpen = showSongLibraryDialog ||
            showSoundFontDialog ||
            showVideoDialog ||
            showLyricsDialog ||
            showSettingsDialog ||
            showQrRemoteDialog ||
            showLeaderboardDialog ||
            showRouletteDialog ||
            showScoreDialog ||
            showHighlightColorDialog ||
            showOutlineThicknessDialog ||
            showFontSizeDialog ||
            showFontSelectionDialog

    LaunchedEffect(isAnyDialogOpen) {
        if (!isAnyDialogOpen) {
            delay(180L)
            try {
                headerSettingsFocusRequester.requestFocus()
            } catch (_: Exception) {}
        }
    }

    LaunchedEffect(Unit) {
        // Automatically request initial focus on startup for Android TV remote compatibility
        try {
            playPauseFocusRequester.requestFocus()
        } catch (_: Exception) {}
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .onKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown) {
                    val keyCode = keyEvent.nativeKeyEvent.keyCode
                    val isDialogOpen = isAnyDialogOpen

                    // Remote & Keyboard Numeric Dialing (0-9, Numpad, Del, Clear, Back, Enter)
                    if (!isDialogOpen) {
                        when {
                            keyCode in android.view.KeyEvent.KEYCODE_0..android.view.KeyEvent.KEYCODE_9 -> {
                                val digitChar = ('0' + (keyCode - android.view.KeyEvent.KEYCODE_0))
                                handleDigitInput(digitChar)
                                return@onKeyEvent true
                            }
                            keyCode in android.view.KeyEvent.KEYCODE_NUMPAD_0..android.view.KeyEvent.KEYCODE_NUMPAD_9 -> {
                                val digitChar = ('0' + (keyCode - android.view.KeyEvent.KEYCODE_NUMPAD_0))
                                handleDigitInput(digitChar)
                                return@onKeyEvent true
                            }
                            keyCode == android.view.KeyEvent.KEYCODE_DEL -> {
                                if (dialBuffer.isNotEmpty()) {
                                    dialBuffer = dialBuffer.dropLast(1)
                                    return@onKeyEvent true
                                }
                            }
                            keyCode == android.view.KeyEvent.KEYCODE_CLEAR ||
                            keyCode == android.view.KeyEvent.KEYCODE_ESCAPE -> {
                                if (dialBuffer.isNotEmpty()) {
                                    dialBuffer = ""
                                    dialSongPreview = null
                                    return@onKeyEvent true
                                }
                            }
                            keyCode == android.view.KeyEvent.KEYCODE_BACK -> {
                                if (dialBuffer.isNotEmpty()) {
                                    dialBuffer = ""
                                    dialSongPreview = null
                                    return@onKeyEvent true
                                }
                            }
                            (keyCode == android.view.KeyEvent.KEYCODE_ENTER ||
                             keyCode == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER ||
                             keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER) && dialBuffer.isNotEmpty() -> {
                                commitDialAction(false)
                                return@onKeyEvent true
                            }
                            keyCode == android.view.KeyEvent.KEYCODE_MEDIA_PLAY && dialBuffer.isNotEmpty() -> {
                                commitDialAction(true)
                                return@onKeyEvent true
                            }
                        }
                    }

                    when (keyCode) {
                        android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                        android.view.KeyEvent.KEYCODE_SPACE -> {
                            if (dialBuffer.isNotEmpty()) {
                                commitDialAction(true)
                            } else if (selectedMidi == null && !midiPlayer.state.value.isPlaying) {
                                val next = songLibraryManager.popNextQueuedSong()
                                if (next != null) {
                                    playSongItem(next)
                                } else {
                                    songLibraryInitialTab = SongLibraryTab.ALL
                                    showSongLibraryDialog = true
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("Select a song to play or dial a number")
                                    }
                                }
                            } else {
                                midiPlayer.togglePlayPause()
                            }
                            true
                        }
                        android.view.KeyEvent.KEYCODE_MEDIA_PLAY -> {
                            if (dialBuffer.isNotEmpty()) {
                                commitDialAction(true)
                                true
                            } else if (selectedMidi != null && !midiPlayer.state.value.isPlaying) {
                                midiPlayer.togglePlayPause()
                                true
                            } else false
                        }
                        android.view.KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                            if (midiPlayer.state.value.isPlaying) {
                                midiPlayer.togglePlayPause()
                                true
                            } else false
                        }
                        android.view.KeyEvent.KEYCODE_MEDIA_STOP -> {
                            handleStopAction()
                            true
                        }
                        android.view.KeyEvent.KEYCODE_MEDIA_NEXT,
                        android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
                        android.view.KeyEvent.KEYCODE_PAGE_DOWN -> {
                            onNextLyricAction()
                            true
                        }
                        android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS,
                        android.view.KeyEvent.KEYCODE_MEDIA_REWIND,
                        android.view.KeyEvent.KEYCODE_PAGE_UP -> {
                            onPreviousLyricAction()
                            true
                        }
                        android.view.KeyEvent.KEYCODE_MENU,
                        android.view.KeyEvent.KEYCODE_GUIDE,
                        android.view.KeyEvent.KEYCODE_BOOKMARK,
                        android.view.KeyEvent.KEYCODE_SEARCH,
                        android.view.KeyEvent.KEYCODE_PROG_RED,
                        android.view.KeyEvent.KEYCODE_PROG_BLUE -> {
                            showSongLibraryDialog = true
                            true
                        }
                        android.view.KeyEvent.KEYCODE_PROG_GREEN -> {
                            showVideoDialog = true
                            true
                        }
                        android.view.KeyEvent.KEYCODE_PROG_YELLOW -> {
                            showSoundFontDialog = true
                            true
                        }
                        android.view.KeyEvent.KEYCODE_VOLUME_MUTE -> {
                            midiPlayer.toggleMute()
                            true
                        }
                        else -> false
                    }
                } else false
            },
        color = MidnightNavyBackground
    ) {
        var isScanningUsb by remember { mutableStateOf(false) }
        var isExportingSongbook by remember { mutableStateOf(false) }
        var usbScanStatusText by remember { mutableStateOf<String?>(null) }

        val handleScanUsbStorage: () -> Unit = {
            if (!isScanningUsb && !isExportingSongbook) {
                coroutineScope.launch {
                    isScanningUsb = true
                    usbScanStatusText = "⏳ Scanning USB Storage & Removable Drives..."
                    val summary = songLibraryManager.scanUsbStorage()
                    val msg = when {
                        summary.customSongsLoaded > 0 && summary.userSongsAdded > 0 ->
                            "✅ USB Scan: Loaded ${summary.customSongsLoaded} custom songs (.blob) + ${summary.userSongsAdded} songs from USB!"
                        summary.customSongsLoaded > 0 ->
                            "✅ USB Scan: Loaded ${summary.customSongsLoaded} custom songs from USB (${summary.blobLocation?.substringAfterLast('/') ?: "songs.blob"})!"
                        summary.userSongsAdded > 0 ->
                            "✅ USB Scan Complete: ${summary.userSongsAdded} new songs imported from USB!"
                        summary.drivesCount > 0 ->
                            "✅ USB Scan Complete: Checked ${summary.drivesCount} drive(s). All songs up to date."
                        else ->
                            "⚠️ USB Scan: No USB flash drive detected. Please check TV USB port."
                    }
                    isScanningUsb = false
                    usbScanStatusText = msg
                    snackbarHostState.showSnackbar(msg)
                }
            }
        }

        val handleExportSongbook: () -> Unit = {
            if (!isScanningUsb && !isExportingSongbook) {
                coroutineScope.launch {
                    isExportingSongbook = true
                    usbScanStatusText = "⏳ Exporting Printable Songbook Catalog..."
                    val result = songLibraryManager.exportSongbook()
                    val msg = result.fold(
                        onSuccess = { exp -> "✅ Songbook Exported! ${exp.totalSongCount} songs saved to ${exp.htmlFile.parentFile?.name}/" },
                        onFailure = { err -> "❌ Export failed: ${err.message}" }
                    )
                    isExportingSongbook = false
                    usbScanStatusText = msg
                    snackbarHostState.showSnackbar(msg)
                }
            }
        }

        val stageShared = KaraokeStageSharedParams(
            selectedMidi = selectedMidi,
            playbackState = playbackState,
            libraryQueue = libraryQueue,
            dialBuffer = dialBuffer,
            dialSongPreview = dialSongPreview,
            isPitchGuideEnabled = isPitchGuideEnabled,
            transposedMelodyNotes = transposedMelodyNotes,
            currentKey = currentKey,
            currentTempo = currentTempo,
            battleVotes1 = battleVotes1,
            battleVotes2 = battleVotes2,
            currentSongScore = currentSongScore,
            liveBattleScore1 = liveBattleScore1,
            liveBattleScore2 = liveBattleScore2,
            pitchFlow = micEngine.pitchFlow,
            micLevelFlow = micEngine.micLevelFlow,
            micRmsFlow = micEngine.micRmsFlow,
            isMicRunningProvider = { micEngine.isRunning.get() },
            battleS1VoicedFrames = battleS1VoicedFrames,
            battleS1MatchedFrames = battleS1MatchedFrames,
            battleS2VoicedFrames = battleS2VoicedFrames,
            battleS2MatchedFrames = battleS2MatchedFrames,
            isMelodyGuideOn = isMelodyGuideOn,
            melodyGuideMode = melodyGuideMode,
            customMelodyVolume = customMelodyVolume,
            scoringDifficulty = scoringDifficulty,
            playbackVolume = playbackState.volume,
            onEchoLevelChange = onEchoLevelChange,
            onMicVolumeChange = onMicVolumeChange,
            onToggleMic = onToggleMic,
            isMicEnabled = isMicEnabled,
            micVolume = micVolume,
            echoLevel = echoLevel,
            isVocalDuckingEnabled = isVocalDuckingEnabled,
            onToggleVocalDucking = { newDuck ->
                isVocalDuckingEnabled = newDuck
                midiPlayer.isVocalDuckingEnabled = newDuck
                karaokePrefs.edit().putBoolean("is_vocal_ducking_enabled", newDuck).apply()
            },
            allSongs = songLibraryManager.getAllSongs(),
            onSearchSongs = { q -> songLibraryManager.searchSongs(q, 50) },
            soundFontManager = soundFontManager,
            synthEngineType = synthEngineType,
            onSynthEngineChange = onSynthEngineChange,
            bassMidiGain = bassMidiGain,
            onBassMidiGainChange = onBassMidiGainChange,
            rustTelemetry = rustTelemetry,
            onRustMaxPolyphonyChange = onRustMaxPolyphonyChange,
            onRustBufferProfileChange = onRustBufferProfileChange,
            onRustSampleRateChange = onRustSampleRateChange,
            onRustAudioPanic = onRustAudioPanic,
            lyricSettingsManager = lyricSettingsManager,
            serverUrl = httpServer.serverUrl,
            isScanningUsb = isScanningUsb,
            isExportingSongbook = isExportingSongbook,
            usbScanStatusText = usbScanStatusText,
            onScanUsbStorage = handleScanUsbStorage,
            onExportSongbook = handleExportSongbook,
            onLyricSettingsChange = { newSet ->
                lyricSettingsManager.updateHighlightColor(newSet.highlightColorHex)
                lyricSettingsManager.updateOutlineThickness(newSet.outlineThickness)
            },
            onCycleBgv = onCycleBgv,
            onDigitPress = handleDigitInput,
            onRecordPress = handleRecordToggle,
            isRecording = isRecordingActive,
            bgvButtonText = bgvButtonText,
            onStop = handleStopAction,
            lyrics = displayLyricLines,
            activeLyricIndex = activeLyricIndex,
            onSeekToLine = onSeekToLineAction,
            onNextLyric = onNextLyricAction,
            onPreviousLyric = onPreviousLyricAction,
            lyricSettings = lyricSettings,
            lyricFontFamily = lyricFontFamily,
            isSongIntroSplashVisible = isSongIntroSplashVisible,
            lyricsVisibilityAlpha = lyricsVisibilityAlpha,
            songArtist = currentSongArtist,
            currentSingerName = currentPlayingSingerName,
            is10FootStageModeEnabled = is10FootStageModeEnabled,
            concertFontScale = concertFontScale,
            bgvDimmerLevel = bgvDimmerLevel,
            onBgvDimmerLevelChange = onBgvDimmerLevelChange,
            instrumentalCountdownState = instrumentalCountdownState,
            countdownManager = countdownManager,
            activeDare = currentActivePartyDare,
            isLyricScrimEnabled = isLyricScrimEnabled,
            songLibraryManager = songLibraryManager,
            midiPlayer = midiPlayer,
            playSongItem = playSongItem,
            applyPlaybackModifications = applyPlaybackModifications,
            applyKeyOrTempoChange = applyKeyOrTempoChange,
            commitDialAction = commitDialAction,
            onOpenSettings = { showSettingsDialog = true },
            onOpenRsvList = {
                songLibraryInitialTab = SongLibraryTab.QUEUE
                showSongLibraryDialog = true
            },
            onOpenAllSongs = {
                songLibraryInitialTab = SongLibraryTab.ALL
                showSongLibraryDialog = true
            },
            onOpenQr = { showQrRemoteDialog = true },
            onAdminPasswordClick = { showChangePassDialog = true },
            onOpenLeaderboard = { showLeaderboardDialog = true },
            onOpenRoulette = {
                rouletteSpinTrigger = 0L
                showRouletteDialog = true
            },
            onTogglePitchGuide = { enabled ->
                isPitchGuideEnabled = enabled
                karaokePrefs.edit().putBoolean("is_pitch_guide_enabled", enabled).apply()
            },
            onCustomMelodyVolumeChangeLandscape = { newVol ->
                customMelodyVolume = newVol
                if (melodyGuideMode == MelodyGuideMode.SOFT || melodyGuideMode == MelodyGuideMode.AUTO) {
                    applyPlaybackModifications(currentKey, currentTempo, melodyGuideMode, newVol)
                }
            },
            onScoringDifficultyChangeLandscape = { newDiff ->
                scoringDifficulty = newDiff
                scoreSoundManager.difficulty = newDiff
            },
            onScoringDifficultyChangePortrait = { newDiff ->
                scoringDifficulty = newDiff
                karaokePrefs.edit().putString("scoring_difficulty", newDiff.name).apply()
            },
            onCancelDial = {
                if (dialBuffer.isNotEmpty()) {
                    dialBuffer = dialBuffer.dropLast(1)
                    val num = dialBuffer.toIntOrNull()
                    dialSongPreview = if (num != null) songLibraryManager.findSongByNumber(num) else null
                }
            },
            onPlayPauseToggle = { showSnackbarWhenEmpty ->
                if (dialBuffer.isNotEmpty()) {
                    commitDialAction(true)
                } else if (selectedMidi == null && !midiPlayer.state.value.isPlaying) {
                    val next = songLibraryManager.popNextQueuedSong()
                    if (next != null) {
                        playSongItem(next)
                    } else {
                        songLibraryInitialTab = SongLibraryTab.ALL
                        showSongLibraryDialog = true
                        if (showSnackbarWhenEmpty) {
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Select a song to play or dial a number")
                            }
                        }
                    }
                } else {
                    midiPlayer.togglePlayPause()
                }
            },
            onToggle10FootStageMode = { showSnackbar ->
                val newMode = !is10FootStageModeEnabled
                is10FootStageModeEnabled = newMode
                karaokePrefs.edit().putBoolean("is_10ft_stage_mode_enabled", newMode).apply()
                if (showSnackbar) {
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar(
                            if (newMode) "10-Foot Stage: ON (Auto-hides HUD for 100% full screen)"
                            else "10-Foot Stage: OFF (Controls pinned)"
                        )
                    }
                }
            },
            onConcertFontScaleChange = { newScale ->
                concertFontScale = newScale
                karaokePrefs.edit().putFloat("concert_font_scale", newScale).apply()
            },
            onPlayFirstReservedPortrait = {
                val next = songLibraryManager.popNextQueuedSong()
                if (next != null) {
                    playSongItem(next)
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar("Playing 1st Reserved: ${next.title}")
                    }
                } else {
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar("Reserved queue is empty!")
                    }
                }
            }
        )

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isLandscape = maxWidth > maxHeight

            // Idle mode: uses official bundled BGV (cyber_punk.mp4)
            // Active song mode: uses recent/active user BGV from BosSing/BGV/ directory or bundled cyber_punk.mp4
            val activeVideoBackground = if (isSongActive) {
                songSelectedBgv ?: bgvManager.lastSelectedSongBgv ?: bgvManager.getDefaultSongBgv() ?: defaultIdleBgv
            } else {
                defaultIdleBgv ?: bgvManager.getDefaultIdleBgv() ?: songSelectedBgv
            }
            // Full-screen background video surface in TV / Landscape mode (fits entire phone / TV without distortion)
            if (isLandscape) {
                BackgroundVideoSurface(
                    videoUri = activeVideoBackground?.uri,
                    isPlaying = !isAnyDialogOpen,
                    isMuted = activeVideoBackground?.isMuted ?: true,
                    dimmerAlpha = if (isSongActive) bgvDimmerLevel else 0.25f,
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
                    onVideoLoopEnded = onAutoRotateBgvOnClipEnd
                )
            }

            // Foreground UI layer containing lyrics and playback controls
            Box(modifier = Modifier.fillMaxSize()) {
                if (isLandscape) {
                    KaraokeLandscapeStageHost(
                        stage = stageShared,
                        headerFocusRequester = headerSettingsFocusRequester,
                        midiReverbLevel = midiReverbLevel,
                        onMidiReverbLevelChange = { newRev ->
                            midiReverbLevel = newRev
                            midiPlayer.midiReverbLevel = newRev
                            karaokePrefs.edit().putFloat("midi_reverb_level", newRev).apply()
                        }
                    )
                } else {
                    KaraokePortraitStageHost(
                        stage = stageShared,
                        activeVideoBackground = activeVideoBackground,
                        isAnyDialogOpen = isAnyDialogOpen,
                        onBgvAutoLoopEnded = onAutoRotateBgvOnClipEnd,
                        onProgressChange = { fraction -> midiPlayer.seekTo(fraction) },
                        onMuteToggle = { midiPlayer.toggleMute() },
                        playPauseFocusRequester = playPauseFocusRequester,
                        onOpenFilePicker = {
                            midiPickerLauncher.launch(
                                arrayOf(
                                    "audio/midi",
                                    "audio/mid",
                                    "audio/x-midi",
                                    "application/x-midi",
                                    "*/*"
                                )
                            )
                        }
                    )
                }

                // Phase 24: Real-time Live Crowd Reactions TV & Mobile Screen Overlay
                KaraokeLiveReactionsOverlay(
                    reactions = liveReactions,
                    comboCount = activeReactionCombo
                )

                // Phase 29: 💌 Live On-Screen TV Greeting / Marquee Banner (Classic Videoke Feature)
                KaraokeLiveGreetingMarqueeBanner(
                    activeGreetings = liveGreetings,
                    isLandscape = isLandscape
                )

                // Phase 50: 🎤 "Get Ready / On-Deck" Next Singer Stage Alert (Arcade Videoke Style)
                KaraokeUpNextAlertBanner(
                    nextSong = upNextAlertSong,
                    isVisible = isUpNextAlertVisible && playbackState.isPlaying,
                    isLandscape = isLandscape
                )

                if (showSettingsDialog) {
                    KaraokeSettingsModal(
                        activeSoundFont = activeSoundFont,
                        synthEngineType = synthEngineType,
                        onSynthEngineChange = onSynthEngineChange,
                        bassMidiGain = bassMidiGain,
                        onBassMidiGainChange = onBassMidiGainChange,
                        rustTelemetry = rustTelemetry,
                        onRustMaxPolyphonyChange = onRustMaxPolyphonyChange,
                        onRustBufferProfileChange = onRustBufferProfileChange,
                        onRustSampleRateChange = onRustSampleRateChange,
                        onRustAudioPanic = onRustAudioPanic,
                        soundFontManager = soundFontManager,
                        lrcLabel = lrcLabel,
                        lyricsData = lyricsData,
                        lyricSettings = lyricSettings,
                        lyricFontFamily = lyricFontFamily,
                        isMicEnabled = isMicEnabled,
                        micVolume = micVolume,
                        echoLevel = echoLevel,
                        vocalPreset = vocalPreset,
                        onVocalPresetChange = onVocalPresetChange,
                        isNoiseGateEnabled = isNoiseGateEnabled,
                        onNoiseGateToggle = onNoiseGateToggle,
                        isTonePresenceEnabled = isTonePresenceEnabled,
                        onTonePresenceToggle = onTonePresenceToggle,
                        micLevelFlow = micEngine.micLevelFlow,
                        isPitchGuideEnabled = isPitchGuideEnabled,
                        onTogglePitchGuide = stageShared.onTogglePitchGuide,
                        onToggleMic = onToggleMic,
                        onMicVolumeChange = onMicVolumeChange,
                        onEchoLevelChange = onEchoLevelChange,
                        melodyGuideMode = melodyGuideMode,
                        customMelodyVolume = customMelodyVolume,
                        playbackVolume = playbackState.volume,
                        currentKey = currentKey,
                        currentTempo = currentTempo,
                        applyPlaybackModifications = applyPlaybackModifications,
                        onCustomMelodyVolumeChange = { customMelodyVolume = it },
                        midiPlayer = midiPlayer,
                        scoringDifficulty = scoringDifficulty,
                        onScoringDifficultyChange = { newDiff ->
                            scoringDifficulty = newDiff
                            scoreSoundManager.difficulty = newDiff
                        },
                        isScanningUsb = isScanningUsb,
                        isExportingSongbook = isExportingSongbook,
                        usbScanStatusText = usbScanStatusText,
                        onScanUsbStorage = handleScanUsbStorage,
                        onExportSongbook = handleExportSongbook,
                        songLibraryManager = songLibraryManager,
                        is10FootStageModeEnabled = is10FootStageModeEnabled,
                        onToggle10FootStageMode = { enabled ->
                            is10FootStageModeEnabled = enabled
                            karaokePrefs.edit().putBoolean("is_10ft_stage_mode_enabled", enabled).apply()
                        },
                        concertFontScale = concertFontScale,
                        onConcertFontScaleChange = { scale ->
                            concertFontScale = scale
                            karaokePrefs.edit().putFloat("concert_stage_font_scale", scale).apply()
                        },
                        bgvDimmerLevel = bgvDimmerLevel,
                        onBgvDimmerLevelChange = onBgvDimmerLevelChange,
                        isLyricScrimEnabled = isLyricScrimEnabled,
                        onToggleLyricScrim = { enabled ->
                            isLyricScrimEnabled = enabled
                            karaokePrefs.edit().putBoolean("is_lyric_scrim_enabled", enabled).apply()
                        },
                        adminPassword = adminPassword,
                        onAdminPasswordChange = { newPass ->
                            adminPassword = newPass
                            karaokePrefs.edit().putString("admin_password", newPass).apply()
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("👑 Host Admin Password updated to: $newPass")
                            }
                        },
                        coroutineScope = coroutineScope,
                        snackbarHostState = snackbarHostState,
                        onOpenSoundFontBankList = {
                            showSettingsDialog = false
                            showSoundFontDialog = true
                        },
                        onOpenLrcPicker = {
                            showSettingsDialog = false
                            lrcPickerLauncher.launch(arrayOf("text/*", "application/x-subrip", "application/*", "*/*"))
                        },
                        onOpenLyricsDialog = {
                            showSettingsDialog = false
                            showLyricsDialog = true
                        },
                        onOpenHighlightColorDialog = {
                            showSettingsDialog = false
                            showHighlightColorDialog = true
                        },
                        onOpenOutlineThicknessDialog = {
                            showSettingsDialog = false
                            showOutlineThicknessDialog = true
                        },
                        onOpenFontSizeDialog = {
                            showSettingsDialog = false
                            showFontSizeDialog = true
                        },
                        onOpenFontSelectionDialog = {
                            showSettingsDialog = false
                            showFontSelectionDialog = true
                        },
                        onOpenLeaderboard = {
                            showSettingsDialog = false
                            showLeaderboardDialog = true
                        },
                        onDismissRequest = { showSettingsDialog = false }
                    )
                }

                if (shouldShowModal) {
                    BosSingAutoDownloaderModal(
                        context = context,
                        coroutineScope = coroutineScope,
                        karaokePrefs = karaokePrefs,
                        activeDownloadId = activeDownloadId,
                        onActiveDownloadIdChange = { activeDownloadId = it },
                        isDownloadInProgress = isDownloadInProgress,
                        onIsDownloadInProgressChange = { isDownloadInProgress = it },
                        isZipExtracting = isZipExtracting,
                        isExtractionComplete = isExtractionComplete,
                        onIsExtractionCompleteChange = { isExtractionComplete = it },
                        isDownloadFailed = isDownloadFailed,
                        onIsDownloadFailedChange = { isDownloadFailed = it },
                        downloadErrorMessage = downloadErrorMessage,
                        onDownloadErrorMessageChange = { downloadErrorMessage = it },
                        extractingCurrentFile = extractingCurrentFile,
                        extractingProgressPct = extractingProgressPct,
                        extractedSongsCount = extractedSongsCount,
                        isDownloadingOrUnpacking = isDownloadingOrUnpacking,
                        onIsDownloadingOrUnpackingChange = { isDownloadingOrUnpacking = it },
                        onDownloadStartTimeMsChange = { downloadStartTimeMs = it },
                        directDownloadPct = directDownloadPct,
                        onDirectDownloadPctChange = { directDownloadPct = it },
                        directDownloadedMbStr = directDownloadedMbStr,
                        onDirectDownloadedMbStrChange = { directDownloadedMbStr = it },
                        directTotalMbStr = directTotalMbStr,
                        onDirectTotalMbStrChange = { directTotalMbStr = it },
                        hasStoragePermission = hasStoragePermission,
                        executeExtraction = executeExtraction,
                        onSelectLocalZip = {
                            isDownloadingOrUnpacking = false
                            isDownloadInProgress = false
                            isDownloadFailed = false
                            showAutoDownloadModal = false
                            showSongLibraryDialog = true
                        },
                        onDismiss = {
                            if (!isDownloadInProgress && !isZipExtracting && !isDownloadingOrUnpacking) {
                                showAutoDownloadModal = false
                                isExtractionComplete = false
                                isDownloadFailed = false
                                isDownloadingOrUnpacking = false
                            }
                        }
                    )
                }

                KaraokeSecondaryDialogs(
                    showChangePassDialog = showChangePassDialog,
                    onDismissChangePass = { showChangePassDialog = false },
                    adminPassword = adminPassword,
                    onAdminPasswordSaved = { trimmed ->
                        adminPassword = trimmed
                        karaokePrefs.edit().putString("admin_password", trimmed).apply()
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar("👑 Host Admin Password updated to: $trimmed")
                        }
                    },
                    showHighlightColorDialog = showHighlightColorDialog,
                    onDismissHighlightColor = { showHighlightColorDialog = false },
                    showOutlineThicknessDialog = showOutlineThicknessDialog,
                    onDismissOutlineThickness = { showOutlineThicknessDialog = false },
                    showFontSizeDialog = showFontSizeDialog,
                    onDismissFontSize = { showFontSizeDialog = false },
                    showFontSelectionDialog = showFontSelectionDialog,
                    onDismissFontSelection = { showFontSelectionDialog = false },
                    lyricSettings = lyricSettings,
                    lyricFontFamily = lyricFontFamily,
                    lyricSettingsManager = lyricSettingsManager,
                    onShowSnackbar = { msg ->
                        coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                    },
                    showQrRemoteDialog = showQrRemoteDialog,
                    onDismissQrRemote = { showQrRemoteDialog = false },
                    serverUrl = httpServer.serverUrl,
                    cachedQrBitmap = cachedQrBitmap,
                    showSoundFontDialog = showSoundFontDialog,
                    onDismissSoundFont = { showSoundFontDialog = false },
                    soundFontManager = soundFontManager,
                    activeSoundFont = activeSoundFont,
                    onActiveSoundFontChanged = { activeSoundFont = it },
                    rustTelemetry = rustTelemetry,
                    midiPlayer = midiPlayer,
                    showVideoDialog = showVideoDialog,
                    onDismissVideo = { showVideoDialog = false },
                    activeVideoBackground = activeVideoBackground,
                    onOpenVideoPicker = {
                        showVideoDialog = false
                        videoPickerLauncher.launch(
                            arrayOf(
                                "video/mp4",
                                "video/x-matroska",
                                "video/webm",
                                "video/3gpp",
                                "video/*",
                                "*/*"
                            )
                        )
                    },
                    onToggleVideoMute = { muted ->
                        songSelectedBgv = songSelectedBgv?.copy(isMuted = muted)
                    },
                    onClearVideo = {
                        songSelectedBgv = null
                        showVideoDialog = false
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar("Custom video removed. Default BGV restored.")
                        }
                    },
                    showLyricsDialog = showLyricsDialog,
                    onDismissLyrics = { showLyricsDialog = false },
                    lyricsData = lyricsData,
                    onOpenLrcPicker = {
                        showLyricsDialog = false
                        lrcPickerLauncher.launch(
                            arrayOf(
                                "text/*",
                                "application/x-subrip",
                                "application/*",
                                "*/*"
                            )
                        )
                    },
                    lyricsManager = lyricsManager,
                    showScoreDialog = showScoreDialog,
                    libraryQueue = libraryQueue,
                    currentPlayingSingerName = currentPlayingSingerName,
                    currentSongScore = currentSongScore,
                    battleS1VoicedFrames = battleS1VoicedFrames,
                    battleS1MatchedFrames = battleS1MatchedFrames,
                    battleS2VoicedFrames = battleS2VoicedFrames,
                    battleS2MatchedFrames = battleS2MatchedFrames,
                    scoringDifficulty = scoringDifficulty,
                    battleVotes1 = battleVotes1,
                    battleVotes2 = battleVotes2,
                    liveBattleScore1 = liveBattleScore1,
                    liveBattleScore2 = liveBattleScore2,
                    scoredSongTitle = scoredSongTitle,
                    currentPlayingArtist = currentPlayingArtist,
                    leaderboardManager = leaderboardManager,
                    crowdRatingManager = crowdRatingManager,
                    currentActivePartyDare = currentActivePartyDare,
                    onOpenLeaderboardFromScore = { showLeaderboardDialog = true },
                    onFinishScoreAndAdvance = {
                        currentActivePartyDare = null
                        crowdRatingManager.resetForNewSong()
                        battleVotes1 = 0
                        battleVotes2 = 0
                        showScoreDialog = false
                        scoreSoundManager.stopSound()
                        selectedMidi = null
                        currentPlayingArtist = ""
                        currentPlayingSingerName = null
                        lyricsManager.clearLyrics()
                        currentRawMidiBytes = null
                        val nextSong = songLibraryManager.popNextQueuedSong()
                        if (nextSong != null) {
                            playSongItem(nextSong)
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Now Playing Reserved Song: ${nextSong.title}")
                            }
                        }
                    },
                    showLeaderboardDialog = showLeaderboardDialog,
                    onDismissLeaderboard = { showLeaderboardDialog = false },
                    leaderboardEntries = leaderboardEntries,
                    selectedMidiTitle = selectedMidi?.title,
                    showSongLibraryDialog = showSongLibraryDialog,
                    onDismissSongLibrary = {
                        showSongLibraryDialog = false
                        songLibraryInitialTab = SongLibraryTab.ALL
                    },
                    songLibraryManager = songLibraryManager,
                    songLibraryInitialTab = songLibraryInitialTab,
                    onSelectSongToPlay = playSongItem,
                    onAddNewSongClick = {
                        librarySongPickerLauncher.launch(
                            arrayOf(
                                "audio/midi",
                                "audio/mid",
                                "audio/x-midi",
                                "video/mp4",
                                "video/*",
                                "audio/*",
                                "*/*"
                            )
                        )
                    },
                    onScanFolderClick = { scanFolderLauncher.launch(null) },
                    activeError = activeError,
                    onDismissActiveError = {
                        userErrorMessage = null
                        midiPlayer.clearError()
                    }
                )

                // Real-Time Animated TV Reservation Banner (Bossing Party Remote Check-In)
                AnimatedVisibility(
                    visible = !partyReservationBanner.isNullOrBlank(),
                    enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
                    exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 18.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color(0xF00A101D))
                            .border(
                                BorderStroke(
                                    2.dp,
                                    Brush.horizontalGradient(listOf(NeonCyan, NeonGold, NeonGreen))
                                ),
                                RoundedCornerShape(24.dp)
                            )
                            .shadow(20.dp, RoundedCornerShape(24.dp), spotColor = NeonGold)
                            .padding(horizontal = 24.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = partyReservationBanner ?: "",
                            color = Color.White,
                            fontSize = if (isLandscape) 18.sp else 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = PoppinsFontFamily
                        )
                    }
                }

                // Global Host Snackbar removed to prevent intrusive popups/banners during live karaoke/BGV
            }
        }
    }
}

@Stable
private class KaraokeStageSharedParams(
    val selectedMidi: MidiFileMetadata?,
    val playbackState: PlaybackState,
    val libraryQueue: List<SongItem>,
    val dialBuffer: String,
    val dialSongPreview: SongItem?,
    val isPitchGuideEnabled: Boolean,
    val transposedMelodyNotes: List<MelodyNote>,
    val currentKey: Int,
    val currentTempo: Int,
    val battleVotes1: Int,
    val battleVotes2: Int,
    val currentSongScore: Int,
    val liveBattleScore1: Int,
    val liveBattleScore2: Int,
    val singerPitch: PitchResult? = null,
    val micPeakLevel: Float = 0f,
    val micRmsLevel: Float = 0f,
    val micStatus: String = "ACTIVE",
    val pitchFlow: StateFlow<PitchResult?>? = null,
    val micLevelFlow: StateFlow<Float>? = null,
    val micRmsFlow: StateFlow<Float>? = null,
    val isMicRunningProvider: (() -> Boolean)? = null,
    val battleS1VoicedFrames: Int,
    val battleS1MatchedFrames: Int,
    val battleS2VoicedFrames: Int,
    val battleS2MatchedFrames: Int,
    val isMelodyGuideOn: Boolean,
    val melodyGuideMode: MelodyGuideMode,
    val customMelodyVolume: Float,
    val scoringDifficulty: ScoringDifficulty,
    val playbackVolume: Float,
    val onEchoLevelChange: (Float) -> Unit,
    val onMicVolumeChange: (Float) -> Unit,
    val onToggleMic: (Boolean) -> Unit,
    val isMicEnabled: Boolean,
    val micVolume: Float,
    val echoLevel: Float,
    val isVocalDuckingEnabled: Boolean,
    val onToggleVocalDucking: (Boolean) -> Unit,
    val allSongs: List<SongItem>,
    val onSearchSongs: (String) -> List<SongItem>,
    val soundFontManager: SoundFontManager,
    val synthEngineType: SynthesizerEngineType,
    val onSynthEngineChange: (SynthesizerEngineType) -> Unit,
    val bassMidiGain: Float,
    val onBassMidiGainChange: (Float) -> Unit,
    val rustTelemetry: RustAudioTelemetry,
    val onRustMaxPolyphonyChange: (Int) -> Unit,
    val onRustBufferProfileChange: (RustAudioBufferProfile) -> Unit,
    val onRustSampleRateChange: (Int) -> Unit,
    val onRustAudioPanic: () -> Unit,
    val lyricSettingsManager: LyricSettingsManager,
    val serverUrl: String,
    val isScanningUsb: Boolean,
    val isExportingSongbook: Boolean,
    val usbScanStatusText: String?,
    val onScanUsbStorage: () -> Unit,
    val onExportSongbook: () -> Unit,
    val onLyricSettingsChange: (LyricSettings) -> Unit,
    val onCycleBgv: () -> Unit,
    val onDigitPress: (Char) -> Unit,
    val onRecordPress: () -> Unit,
    val isRecording: Boolean,
    val bgvButtonText: String,
    val onStop: () -> Unit,
    val lyrics: List<LyricLine>,
    val activeLyricIndex: Int,
    val onSeekToLine: (LyricLine) -> Unit,
    val onNextLyric: () -> Unit,
    val onPreviousLyric: () -> Unit,
    val lyricSettings: LyricSettings,
    val lyricFontFamily: FontFamily,
    val isSongIntroSplashVisible: Boolean,
    val lyricsVisibilityAlpha: Float,
    val songArtist: String,
    val currentSingerName: String?,
    val is10FootStageModeEnabled: Boolean,
    val concertFontScale: Float,
    val bgvDimmerLevel: Float,
    val onBgvDimmerLevelChange: (Float) -> Unit,
    val instrumentalCountdownState: InstrumentalCountdownState,
    val countdownManager: KaraokeCountdownManager,
    val activeDare: RouletteDare?,
    val isLyricScrimEnabled: Boolean,
    val songLibraryManager: SongLibraryManager,
    val midiPlayer: MidiAudioPlayer,
    val playSongItem: (SongItem) -> Unit,
    val applyPlaybackModifications: (Int, Int, MelodyGuideMode, Float) -> Unit,
    val applyKeyOrTempoChange: (Int, Int) -> Unit,
    val commitDialAction: (Boolean) -> Unit,
    val onOpenSettings: () -> Unit,
    val onOpenRsvList: () -> Unit,
    val onOpenAllSongs: () -> Unit,
    val onOpenQr: () -> Unit,
    val onAdminPasswordClick: () -> Unit,
    val onOpenLeaderboard: () -> Unit,
    val onOpenRoulette: () -> Unit,
    val onTogglePitchGuide: (Boolean) -> Unit,
    val onCustomMelodyVolumeChangeLandscape: (Float) -> Unit,
    val onScoringDifficultyChangeLandscape: (ScoringDifficulty) -> Unit,
    val onScoringDifficultyChangePortrait: (ScoringDifficulty) -> Unit,
    val onCancelDial: () -> Unit,
    val onPlayPauseToggle: (Boolean) -> Unit,
    val onToggle10FootStageMode: (Boolean) -> Unit,
    val onConcertFontScaleChange: (Float) -> Unit,
    val onPlayFirstReservedPortrait: () -> Unit
)

@Composable
private fun KaraokeLandscapeStageHost(
    stage: KaraokeStageSharedParams,
    headerFocusRequester: FocusRequester,
    midiReverbLevel: Float,
    onMidiReverbLevelChange: (Float) -> Unit
) {
    KaraokeLandscapeLayout(
        midiMetadata = stage.selectedMidi,
        playbackState = stage.playbackState,
        onSettingsClick = stage.onOpenSettings,
        headerFocusRequester = headerFocusRequester,
        queueCount = stage.libraryQueue.size,
        nextQueuedSong = stage.libraryQueue.firstOrNull(),
        dialBuffer = stage.dialBuffer,
        dialSongPreview = stage.dialSongPreview,
        onOpenRsvList = stage.onOpenRsvList,
        isPitchGuideEnabled = stage.isPitchGuideEnabled,
        onTogglePitchGuide = stage.onTogglePitchGuide,
        melodyNotes = stage.transposedMelodyNotes,
        singerPitch = stage.singerPitch,
        pitchFlow = stage.pitchFlow,
        onQrClick = stage.onOpenQr,
        currentKey = stage.currentKey,
        currentTempo = stage.currentTempo,
        battleVotes1 = stage.battleVotes1,
        battleVotes2 = stage.battleVotes2,
        currentSongScore = stage.currentSongScore,
        battleScore1 = stage.liveBattleScore1,
        battleScore2 = stage.liveBattleScore2,
        micPeakLevel = stage.micPeakLevel,
        micRmsLevel = stage.micRmsLevel,
        micStatus = stage.micStatus,
        micLevelFlow = stage.micLevelFlow,
        micRmsFlow = stage.micRmsFlow,
        isMicRunningProvider = stage.isMicRunningProvider,
        battleS1VoicedFrames = stage.battleS1VoicedFrames,
        battleS1MatchedFrames = stage.battleS1MatchedFrames,
        battleS2VoicedFrames = stage.battleS2VoicedFrames,
        battleS2MatchedFrames = stage.battleS2MatchedFrames,
        isMelodyGuideOn = stage.isMelodyGuideOn,
        melodyGuideMode = stage.melodyGuideMode,
        customMelodyVolume = stage.customMelodyVolume,
        onCustomMelodyVolumeChange = stage.onCustomMelodyVolumeChangeLandscape,
        onMelodyGuideModeChange = { newMode ->
            stage.applyPlaybackModifications(stage.currentKey, stage.currentTempo, newMode, stage.customMelodyVolume)
        },
        scoringDifficulty = stage.scoringDifficulty,
        onScoringDifficultyChange = stage.onScoringDifficultyChangeLandscape,
        accompanimentVolume = stage.playbackVolume,
        onAccompanimentVolumeChange = { newVol -> stage.midiPlayer.setVolume(newVol) },
        onEchoLevelChange = stage.onEchoLevelChange,
        onMicVolumeChange = stage.onMicVolumeChange,
        onToggleMic = stage.onToggleMic,
        isMicEnabled = stage.isMicEnabled,
        micVolume = stage.micVolume,
        echoLevel = stage.echoLevel,
        midiReverbLevel = midiReverbLevel,
        onMidiReverbLevelChange = onMidiReverbLevelChange,
        isVocalDuckingEnabled = stage.isVocalDuckingEnabled,
        onToggleVocalDucking = stage.onToggleVocalDucking,
        reservedQueue = stage.libraryQueue,
        allSongs = stage.allSongs,
        onSearchSongs = stage.onSearchSongs,
        soundFontManager = stage.soundFontManager,
        synthEngineType = stage.synthEngineType,
        onSynthEngineChange = stage.onSynthEngineChange,
        bassMidiGain = stage.bassMidiGain,
        onBassMidiGainChange = stage.onBassMidiGainChange,
        rustTelemetry = stage.rustTelemetry,
        onRustMaxPolyphonyChange = stage.onRustMaxPolyphonyChange,
        onRustBufferProfileChange = stage.onRustBufferProfileChange,
        onRustSampleRateChange = stage.onRustSampleRateChange,
        onRustAudioPanic = stage.onRustAudioPanic,
        lyricSettingsManager = stage.lyricSettingsManager,
        serverUrl = stage.serverUrl,
        onAdminPasswordClick = stage.onAdminPasswordClick,
        isScanningUsb = stage.isScanningUsb,
        isExportingSongbook = stage.isExportingSongbook,
        usbScanStatusText = stage.usbScanStatusText,
        onScanUsbStorage = stage.onScanUsbStorage,
        onExportSongbook = stage.onExportSongbook,
        onLyricSettingsChange = stage.onLyricSettingsChange,
        onPlayQueueSong = { song ->
            stage.songLibraryManager.removeFromQueueById(song.id)
            stage.playSongItem(song)
        },
        onRemoveQueueIndex = { idx -> stage.songLibraryManager.removeFromQueue(idx) },
        onClearQueue = { stage.songLibraryManager.clearQueue() },
        onCycleBgv = stage.onCycleBgv,
        onDigitPress = stage.onDigitPress,
        onPlayEnterPress = {
            if (stage.dialBuffer.isNotEmpty()) {
                stage.commitDialAction(true)
            } else if (stage.selectedMidi == null) {
                val next = stage.songLibraryManager.popNextQueuedSong()
                if (next != null) {
                    stage.playSongItem(next)
                } else {
                    stage.onOpenAllSongs()
                }
            } else {
                stage.midiPlayer.togglePlayPause()
            }
        },
        onRecordPress = stage.onRecordPress,
        isRecording = stage.isRecording,
        onCheerPress = stage.onRecordPress,
        onReservePress = {
            if (stage.dialBuffer.isNotEmpty()) {
                stage.commitDialAction(false)
            } else {
                stage.onOpenRsvList()
            }
        },
        onCancelPress = stage.onCancelDial,
        onPlayFirstReserved = {
            val next = stage.songLibraryManager.popNextQueuedSong()
            if (next != null) {
                stage.playSongItem(next)
            }
        },
        onBgvPress = stage.onCycleBgv,
        bgvButtonText = stage.bgvButtonText,
        onSearchPress = stage.onOpenAllSongs,
        onKeyChange = { delta ->
            val newKey = (stage.currentKey + delta).coerceIn(-6, 6)
            stage.applyKeyOrTempoChange(newKey, stage.currentTempo)
        },
        onTempoChange = { delta ->
            val newTempo = (stage.currentTempo + delta).coerceIn(-5, 5)
            stage.applyKeyOrTempoChange(stage.currentKey, newTempo)
        },
        onMelodyToggle = {
            val nextMode = stage.melodyGuideMode.next()
            stage.applyPlaybackModifications(stage.currentKey, stage.currentTempo, nextMode, stage.customMelodyVolume)
        },
        onPlayPauseToggle = { stage.onPlayPauseToggle(true) },
        onStop = stage.onStop,
        lyrics = stage.lyrics,
        activeLyricIndex = stage.activeLyricIndex,
        currentPositionMs = stage.playbackState.currentPositionMs,
        onSeekToLine = stage.onSeekToLine,
        onNextLyric = stage.onNextLyric,
        onPreviousLyric = stage.onPreviousLyric,
        lyricSettings = stage.lyricSettings,
        lyricFontFamily = stage.lyricFontFamily,
        isSongIntroSplashVisible = stage.isSongIntroSplashVisible,
        lyricsVisibilityAlpha = stage.lyricsVisibilityAlpha,
        songArtist = stage.songArtist,
        currentSingerName = stage.currentSingerName,
        is10FootStageModeEnabled = stage.is10FootStageModeEnabled,
        onToggle10FootStageMode = { stage.onToggle10FootStageMode(true) },
        concertFontScale = stage.concertFontScale,
        onConcertFontScaleChange = stage.onConcertFontScaleChange,
        bgvDimmerLevel = stage.bgvDimmerLevel,
        onBgvDimmerLevelChange = stage.onBgvDimmerLevelChange,
        instrumentalCountdownState = stage.instrumentalCountdownState,
        countdownManager = stage.countdownManager,
        onLeaderboardClick = stage.onOpenLeaderboard,
        onRouletteClick = stage.onOpenRoulette,
        activeDare = stage.activeDare,
        isLyricScrimEnabled = stage.isLyricScrimEnabled
    )
}

@Composable
private fun KaraokePortraitStageHost(
    stage: KaraokeStageSharedParams,
    activeVideoBackground: VideoBackgroundInfo?,
    isAnyDialogOpen: Boolean,
    onBgvAutoLoopEnded: () -> Unit,
    onProgressChange: (Float) -> Unit,
    onMuteToggle: () -> Unit,
    playPauseFocusRequester: FocusRequester,
    onOpenFilePicker: () -> Unit
) {
    KaraokePortraitLayout(
        midiMetadata = stage.selectedMidi,
        playbackState = stage.playbackState,
        videoUri = activeVideoBackground?.uri,
        isVideoMuted = activeVideoBackground?.isMuted ?: true,
        bgvDimmerLevel = stage.bgvDimmerLevel,
        onBgvDimmerLevelChange = stage.onBgvDimmerLevelChange,
        isAnyDialogOpen = isAnyDialogOpen,
        allSongs = stage.allSongs,
        onSearchSongs = stage.onSearchSongs,
        soundFontManager = stage.soundFontManager,
        synthEngineType = stage.synthEngineType,
        onSynthEngineChange = stage.onSynthEngineChange,
        bassMidiGain = stage.bassMidiGain,
        onBassMidiGainChange = stage.onBassMidiGainChange,
        rustTelemetry = stage.rustTelemetry,
        onRustMaxPolyphonyChange = stage.onRustMaxPolyphonyChange,
        onRustBufferProfileChange = stage.onRustBufferProfileChange,
        onRustSampleRateChange = stage.onRustSampleRateChange,
        onRustAudioPanic = stage.onRustAudioPanic,
        lyricSettingsManager = stage.lyricSettingsManager,
        serverUrl = stage.serverUrl,
        onAdminPasswordClick = stage.onAdminPasswordClick,
        isScanningUsb = stage.isScanningUsb,
        isExportingSongbook = stage.isExportingSongbook,
        usbScanStatusText = stage.usbScanStatusText,
        onScanUsbStorage = stage.onScanUsbStorage,
        onExportSongbook = stage.onExportSongbook,
        onLyricSettingsChange = stage.onLyricSettingsChange,
        onSettingsClick = stage.onOpenSettings,
        queueCount = stage.libraryQueue.size,
        nextQueuedSong = stage.libraryQueue.firstOrNull(),
        dialBuffer = stage.dialBuffer,
        dialSongPreview = stage.dialSongPreview,
        currentKey = stage.currentKey,
        currentTempo = stage.currentTempo,
        battleVotes1 = stage.battleVotes1,
        battleVotes2 = stage.battleVotes2,
        currentSongScore = stage.currentSongScore,
        battleScore1 = stage.liveBattleScore1,
        battleScore2 = stage.liveBattleScore2,
        micPeakLevel = stage.micPeakLevel,
        micRmsLevel = stage.micRmsLevel,
        micStatus = stage.micStatus,
        micLevelFlow = stage.micLevelFlow,
        micRmsFlow = stage.micRmsFlow,
        isMicRunningProvider = stage.isMicRunningProvider,
        battleS1VoicedFrames = stage.battleS1VoicedFrames,
        battleS1MatchedFrames = stage.battleS1MatchedFrames,
        battleS2VoicedFrames = stage.battleS2VoicedFrames,
        battleS2MatchedFrames = stage.battleS2MatchedFrames,
        isMelodyGuideOn = stage.isMelodyGuideOn,
        melodyGuideMode = stage.melodyGuideMode,
        isPitchGuideEnabled = stage.isPitchGuideEnabled,
        onTogglePitchGuide = { stage.onTogglePitchGuide(!stage.isPitchGuideEnabled) },
        onEchoLevelChange = stage.onEchoLevelChange,
        onMicVolumeChange = stage.onMicVolumeChange,
        onToggleMic = stage.onToggleMic,
        isMicEnabled = stage.isMicEnabled,
        micVolume = stage.micVolume,
        echoLevel = stage.echoLevel,
        isVocalDuckingEnabled = stage.isVocalDuckingEnabled,
        onToggleVocalDucking = stage.onToggleVocalDucking,
        customMelodyVolume = stage.customMelodyVolume,
        onCustomMelodyVolumeChange = { newVol ->
            stage.applyPlaybackModifications(stage.currentKey, stage.currentTempo, stage.melodyGuideMode, newVol)
        },
        onMelodyGuideModeChange = { newMode ->
            stage.applyPlaybackModifications(stage.currentKey, stage.currentTempo, newMode, stage.customMelodyVolume)
        },
        scoringDifficulty = stage.scoringDifficulty,
        onScoringDifficultyChange = stage.onScoringDifficultyChangePortrait,
        accompanimentVolume = stage.playbackVolume,
        onAccompanimentVolumeChange = { newVol -> stage.midiPlayer.setVolume(newVol) },
        is10FootStageModeEnabled = stage.is10FootStageModeEnabled,
        onToggle10FootStageMode = { stage.onToggle10FootStageMode(false) },
        concertFontScale = stage.concertFontScale,
        onConcertFontScaleChange = stage.onConcertFontScaleChange,
        onCycleBgv = stage.onCycleBgv,
        onOpenLeaderboard = stage.onOpenLeaderboard,
        reservedQueue = stage.libraryQueue,
        onPlayQueueSong = { song -> stage.playSongItem(song) },
        onRemoveQueueIndex = { idx ->
            val song = stage.libraryQueue.getOrNull(idx)
            if (song != null) {
                stage.songLibraryManager.removeFromQueueById(song.id)
            }
        },
        onClearQueue = { stage.songLibraryManager.clearQueue() },
        melodyNotes = stage.transposedMelodyNotes,
        singerPitch = stage.singerPitch,
        pitchFlow = stage.pitchFlow,
        onQrClick = stage.onOpenQr,
        onDigitPress = stage.onDigitPress,
        onPlayEnterPress = {
            if (stage.dialBuffer.isNotEmpty()) {
                stage.commitDialAction(true)
            } else if (stage.selectedMidi == null) {
                val next = stage.songLibraryManager.popNextQueuedSong()
                if (next != null) {
                    stage.playSongItem(next)
                } else {
                    stage.onOpenAllSongs()
                }
            } else {
                stage.midiPlayer.togglePlayPause()
            }
        },
        onRecordPress = stage.onRecordPress,
        isRecording = stage.isRecording,
        onCheerPress = stage.onRecordPress,
        onReservePress = {
            if (stage.dialBuffer.isNotEmpty()) {
                stage.commitDialAction(false)
            } else {
                stage.onOpenRsvList()
            }
        },
        onCancelPress = stage.onCancelDial,
        onPlayFirstReserved = stage.onPlayFirstReservedPortrait,
        onOpenRsvList = stage.onOpenRsvList,
        onBgvPress = stage.onCycleBgv,
        onBgvAutoLoopEnded = onBgvAutoLoopEnded,
        bgvButtonText = stage.bgvButtonText,
        onSearchPress = stage.onOpenAllSongs,
        onKeyChange = { delta ->
            val newKey = (stage.currentKey + delta).coerceIn(-6, 6)
            stage.applyKeyOrTempoChange(newKey, stage.currentTempo)
        },
        onTempoChange = { delta ->
            val newTempo = (stage.currentTempo + delta).coerceIn(-5, 5)
            stage.applyKeyOrTempoChange(stage.currentKey, newTempo)
        },
        onMelodyToggle = {
            val nextMode = stage.melodyGuideMode.next()
            stage.applyPlaybackModifications(stage.currentKey, stage.currentTempo, nextMode, stage.customMelodyVolume)
        },
        onPlayPauseToggle = { stage.onPlayPauseToggle(false) },
        onProgressChange = onProgressChange,
        onMuteToggle = onMuteToggle,
        onStop = stage.onStop,
        lyrics = stage.lyrics,
        activeLyricIndex = stage.activeLyricIndex,
        currentPositionMs = stage.playbackState.currentPositionMs,
        onSeekToLine = stage.onSeekToLine,
        onNextLyric = stage.onNextLyric,
        onPreviousLyric = stage.onPreviousLyric,
        playPauseFocusRequester = playPauseFocusRequester,
        onOpenFilePicker = onOpenFilePicker,
        lyricSettings = stage.lyricSettings,
        lyricFontFamily = stage.lyricFontFamily,
        isSongIntroSplashVisible = stage.isSongIntroSplashVisible,
        lyricsVisibilityAlpha = stage.lyricsVisibilityAlpha,
        songArtist = stage.songArtist,
        currentSingerName = stage.currentSingerName,
        instrumentalCountdownState = stage.instrumentalCountdownState,
        countdownManager = stage.countdownManager,
        onLeaderboardClick = stage.onOpenLeaderboard,
        onRouletteClick = stage.onOpenRoulette,
        activeDare = stage.activeDare,
        isLyricScrimEnabled = stage.isLyricScrimEnabled
    )
}

@Composable
private fun KaraokeSettingsModal(
    activeSoundFont: SoundFontInfo,
    synthEngineType: SynthesizerEngineType,
    onSynthEngineChange: (SynthesizerEngineType) -> Unit,
    bassMidiGain: Float,
    onBassMidiGainChange: (Float) -> Unit,
    rustTelemetry: RustAudioTelemetry,
    onRustMaxPolyphonyChange: (Int) -> Unit,
    onRustBufferProfileChange: (RustAudioBufferProfile) -> Unit,
    onRustSampleRateChange: (Int) -> Unit,
    onRustAudioPanic: () -> Unit,
    soundFontManager: SoundFontManager,
    lrcLabel: String,
    lyricsData: LyricsData,
    lyricSettings: LyricSettings,
    lyricFontFamily: FontFamily,
    isMicEnabled: Boolean,
    micVolume: Float,
    echoLevel: Float,
    vocalPreset: VocalReverbPreset,
    onVocalPresetChange: (VocalReverbPreset) -> Unit,
    isNoiseGateEnabled: Boolean,
    onNoiseGateToggle: (Boolean) -> Unit,
    isTonePresenceEnabled: Boolean,
    onTonePresenceToggle: (Boolean) -> Unit,
    micPeakLevel: Float = 0f,
    micLevelFlow: StateFlow<Float>? = null,
    isPitchGuideEnabled: Boolean,
    onTogglePitchGuide: (Boolean) -> Unit,
    onToggleMic: (Boolean) -> Unit,
    onMicVolumeChange: (Float) -> Unit,
    onEchoLevelChange: (Float) -> Unit,
    melodyGuideMode: MelodyGuideMode,
    customMelodyVolume: Float,
    playbackVolume: Float,
    currentKey: Int,
    currentTempo: Int,
    applyPlaybackModifications: (Int, Int, MelodyGuideMode, Float) -> Unit,
    onCustomMelodyVolumeChange: (Float) -> Unit,
    midiPlayer: MidiAudioPlayer,
    scoringDifficulty: ScoringDifficulty,
    onScoringDifficultyChange: (ScoringDifficulty) -> Unit,
    isScanningUsb: Boolean,
    isExportingSongbook: Boolean,
    usbScanStatusText: String?,
    onScanUsbStorage: () -> Unit,
    onExportSongbook: () -> Unit,
    songLibraryManager: SongLibraryManager,
    is10FootStageModeEnabled: Boolean,
    onToggle10FootStageMode: (Boolean) -> Unit,
    concertFontScale: Float,
    onConcertFontScaleChange: (Float) -> Unit,
    bgvDimmerLevel: Float,
    onBgvDimmerLevelChange: (Float) -> Unit,
    isLyricScrimEnabled: Boolean,
    onToggleLyricScrim: (Boolean) -> Unit,
    adminPassword: String,
    onAdminPasswordChange: (String) -> Unit,
    coroutineScope: CoroutineScope,
    snackbarHostState: SnackbarHostState,
    onOpenSoundFontBankList: () -> Unit,
    onOpenLrcPicker: () -> Unit,
    onOpenLyricsDialog: () -> Unit,
    onOpenHighlightColorDialog: () -> Unit,
    onOpenOutlineThicknessDialog: () -> Unit,
    onOpenFontSizeDialog: () -> Unit,
    onOpenFontSelectionDialog: () -> Unit,
    onOpenLeaderboard: () -> Unit,
    onDismissRequest: () -> Unit
) {
    KaraokeSettingsDialog(
        activeSoundFont = activeSoundFont,
        synthEngineType = synthEngineType,
        onSynthEngineChange = onSynthEngineChange,
        bassMidiGain = bassMidiGain,
        onBassMidiGainChange = onBassMidiGainChange,
        rustTelemetry = rustTelemetry,
        onRustMaxPolyphonyChange = onRustMaxPolyphonyChange,
        onRustBufferProfileChange = onRustBufferProfileChange,
        onRustSampleRateChange = onRustSampleRateChange,
        onRustAudioPanic = onRustAudioPanic,
        onOpenSoundFontBankList = onOpenSoundFontBankList,
        onRescanSoundFonts = {
            val scanned = soundFontManager.scanBosSingSoundFonts()
            coroutineScope.launch {
                snackbarHostState.showSnackbar("SoundFonts rescanned (${scanned.size} .sf2 found in BosSing/SoundFonts)")
            }
        },
        lrcLabel = lrcLabel,
        hasLyrics = lyricsData.hasLyrics,
        lyricsSource = lyricsData.source,
        lyricCount = lyricsData.lines.size,
        onOpenLrcPicker = onOpenLrcPicker,
        onOpenLyricsDialog = onOpenLyricsDialog,
        lyricSettings = lyricSettings,
        lyricFontFamily = lyricFontFamily,
        onOpenHighlightColorDialog = onOpenHighlightColorDialog,
        onOpenOutlineThicknessDialog = onOpenOutlineThicknessDialog,
        onOpenFontSizeDialog = onOpenFontSizeDialog,
        onOpenFontSelectionDialog = onOpenFontSelectionDialog,
        isMicEnabled = isMicEnabled,
        micVolume = micVolume,
        echoLevel = echoLevel,
        vocalPreset = vocalPreset,
        onVocalPresetChange = onVocalPresetChange,
        isNoiseGateEnabled = isNoiseGateEnabled,
        onNoiseGateToggle = onNoiseGateToggle,
        isTonePresenceEnabled = isTonePresenceEnabled,
        onTonePresenceToggle = onTonePresenceToggle,
        micPeakLevel = micPeakLevel,
        micLevelFlow = micLevelFlow,
        isPitchGuideEnabled = isPitchGuideEnabled,
        onTogglePitchGuide = onTogglePitchGuide,
        onToggleMic = onToggleMic,
        onMicVolumeChange = onMicVolumeChange,
        onEchoLevelChange = onEchoLevelChange,
        melodyGuideMode = melodyGuideMode,
        customMelodyVolume = customMelodyVolume,
        accompanimentVolume = playbackVolume,
        onMelodyGuideModeChange = { newMode ->
            applyPlaybackModifications(currentKey, currentTempo, newMode, customMelodyVolume)
        },
        onCustomMelodyVolumeChange = onCustomMelodyVolumeChange,
        onCustomMelodyVolumeChangeFinished = {
            if (melodyGuideMode == MelodyGuideMode.SOFT || melodyGuideMode == MelodyGuideMode.AUTO) {
                applyPlaybackModifications(currentKey, currentTempo, melodyGuideMode, customMelodyVolume)
            }
        },
        onAccompanimentVolumeChange = { newVol -> midiPlayer.setVolume(newVol) },
        scoringDifficulty = scoringDifficulty,
        onScoringDifficultyChange = onScoringDifficultyChange,
        isScanningUsb = isScanningUsb,
        isExportingSongbook = isExportingSongbook,
        usbScanStatusText = usbScanStatusText,
        onScanUsbStorage = onScanUsbStorage,
        onExportSongbook = onExportSongbook,
        onSyncUserSongs = {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Scanning /sdcard/BosSing/Songs & User folders...")
                val result = songLibraryManager.syncUserSongs(cleanOrphaned = true)
                val msg = if (result.addedCount > 0) {
                    "User Songs Synced: +${result.addedCount} new songs added (${result.totalUserSongs} total)!"
                } else if (result.removedCount > 0) {
                    "User Songs Synced: ${result.removedCount} deleted songs cleaned (${result.totalUserSongs} total)."
                } else {
                    "User Songs Synced: ${result.totalUserSongs} songs up to date in /sdcard/BosSing/Songs."
                }
                snackbarHostState.showSnackbar(msg)
            }
        },
        is10FootStageModeEnabled = is10FootStageModeEnabled,
        onToggle10FootStageMode = onToggle10FootStageMode,
        concertFontScale = concertFontScale,
        onConcertFontScaleChange = onConcertFontScaleChange,
        bgvDimmerLevel = bgvDimmerLevel,
        onBgvDimmerLevelChange = onBgvDimmerLevelChange,
        isLyricScrimEnabled = isLyricScrimEnabled,
        onToggleLyricScrim = onToggleLyricScrim,
        onOpenLeaderboard = onOpenLeaderboard,
        adminPassword = adminPassword,
        onAdminPasswordChange = onAdminPasswordChange,
        onDismissRequest = onDismissRequest
    )
}

@Composable
private fun BosSingAutoDownloaderModal(
    context: Context,
    coroutineScope: CoroutineScope,
    karaokePrefs: SharedPreferences,
    activeDownloadId: Long,
    onActiveDownloadIdChange: (Long) -> Unit,
    isDownloadInProgress: Boolean,
    onIsDownloadInProgressChange: (Boolean) -> Unit,
    isZipExtracting: Boolean,
    isExtractionComplete: Boolean,
    onIsExtractionCompleteChange: (Boolean) -> Unit,
    isDownloadFailed: Boolean,
    onIsDownloadFailedChange: (Boolean) -> Unit,
    downloadErrorMessage: String,
    onDownloadErrorMessageChange: (String) -> Unit,
    extractingCurrentFile: String,
    extractingProgressPct: Int,
    extractedSongsCount: Int,
    isDownloadingOrUnpacking: Boolean,
    onIsDownloadingOrUnpackingChange: (Boolean) -> Unit,
    onDownloadStartTimeMsChange: (Long) -> Unit,
    directDownloadPct: Int,
    onDirectDownloadPctChange: (Int) -> Unit,
    directDownloadedMbStr: String,
    onDirectDownloadedMbStrChange: (String) -> Unit,
    directTotalMbStr: String,
    onDirectTotalMbStrChange: (String) -> Unit,
    hasStoragePermission: Boolean,
    executeExtraction: (java.io.File?) -> Unit,
    onSelectLocalZip: () -> Unit,
    onDismiss: () -> Unit
) {
    BosSingAutoDownloaderDialog(
        downloadId = activeDownloadId,
        isDownloading = isDownloadInProgress || isDownloadingOrUnpacking,
        isExtracting = isZipExtracting,
        isComplete = isExtractionComplete,
        isFailed = isDownloadFailed,
        errorMessage = downloadErrorMessage,
        extractingFileName = extractingCurrentFile,
        extractingProgressPct = extractingProgressPct,
        extractedSongsCount = extractedSongsCount,
        targetStoragePath = com.example.midikaraokeplayer.util.GDriveDownloaderManager.getTargetStorageDisplayPath(context),
        directProgressPct = directDownloadPct,
        directDownloadedMbStr = directDownloadedMbStr,
        directTotalMbStr = directTotalMbStr,
        hasStoragePermission = hasStoragePermission,
        onRequestPermission = {
            com.example.midikaraokeplayer.util.GDriveDownloaderManager.requestAllFilesAccess(context)
        },
        onStartDownload = {
            onIsDownloadingOrUnpackingChange(true)
            onIsDownloadInProgressChange(true)
            onIsDownloadFailedChange(false)
            onIsExtractionCompleteChange(false)
            onDownloadErrorMessageChange("")
            onDirectDownloadPctChange(0)
            onDirectDownloadedMbStrChange("0 MB")
            onDirectTotalMbStrChange("-- MB")
            karaokePrefs.edit().putBoolean("is_downloading_active", true).apply()
            onDownloadStartTimeMsChange(System.currentTimeMillis() - 2000L)

            coroutineScope.launch(Dispatchers.IO) {
                val downloadedFile = com.example.midikaraokeplayer.util.GDriveDownloaderManager.downloadDirectWithProgress(
                    context = context,
                    onProgress = { bytesRead, totalBytes, pct ->
                        onDirectDownloadPctChange(pct)
                        val dMb = (bytesRead / (1024.0 * 1024.0))
                        val tMb = (totalBytes / (1024.0 * 1024.0))
                        onDirectDownloadedMbStrChange(String.format(java.util.Locale.US, "%.1f MB", dMb))
                        if (tMb > 0) onDirectTotalMbStrChange(String.format(java.util.Locale.US, "%.1f MB", tMb))
                    }
                )

                onIsDownloadInProgressChange(false)
                if (downloadedFile != null && downloadedFile.exists() && downloadedFile.length() > 50_000_000L) {
                    executeExtraction(downloadedFile)
                } else {
                    coroutineScope.launch(Dispatchers.Main) {
                        val sysId = com.example.midikaraokeplayer.util.GDriveDownloaderManager.startNativeDownload(context)
                        if (sysId > 0L) {
                            onActiveDownloadIdChange(sysId)
                            onIsDownloadInProgressChange(true)
                            com.example.midikaraokeplayer.util.DownloadStateStore.setDownloading(context, sysId, true)
                        } else {
                            onIsDownloadingOrUnpackingChange(false)
                            onIsDownloadFailedChange(true)
                            onDownloadErrorMessageChange("Could not complete download from Google Drive. Please check your network connection.")
                        }
                    }
                }
            }
        },
        onSelectLocalZip = onSelectLocalZip,
        onRetry = {
            onIsDownloadFailedChange(false)
            onDownloadErrorMessageChange("")
            onIsDownloadingOrUnpackingChange(true)
            onIsDownloadInProgressChange(true)
            onDirectDownloadPctChange(0)
            onDirectDownloadedMbStrChange("0 MB")
            onDirectTotalMbStrChange("-- MB")
            karaokePrefs.edit().putBoolean("is_downloading_active", true).apply()
            onDownloadStartTimeMsChange(System.currentTimeMillis() - 2000L)

            coroutineScope.launch(Dispatchers.IO) {
                val downloadedFile = com.example.midikaraokeplayer.util.GDriveDownloaderManager.downloadDirectWithProgress(
                    context = context,
                    onProgress = { bytesRead, totalBytes, pct ->
                        onDirectDownloadPctChange(pct)
                        val dMb = (bytesRead / (1024.0 * 1024.0))
                        val tMb = (totalBytes / (1024.0 * 1024.0))
                        onDirectDownloadedMbStrChange(String.format(java.util.Locale.US, "%.1f MB", dMb))
                        if (tMb > 0) onDirectTotalMbStrChange(String.format(java.util.Locale.US, "%.1f MB", tMb))
                    }
                )

                onIsDownloadInProgressChange(false)
                if (downloadedFile != null && downloadedFile.exists() && downloadedFile.length() > 50_000_000L) {
                    executeExtraction(downloadedFile)
                } else {
                    onIsDownloadingOrUnpackingChange(false)
                    onIsDownloadFailedChange(true)
                    onDownloadErrorMessageChange("Retry download failed. Please verify internet connectivity or import local BosSing.zip.")
                }
            }
        },
        onDismiss = onDismiss
    )
}

@Composable
private fun KaraokeSecondaryDialogs(
    showChangePassDialog: Boolean,
    onDismissChangePass: () -> Unit,
    adminPassword: String,
    onAdminPasswordSaved: (String) -> Unit,
    showHighlightColorDialog: Boolean,
    onDismissHighlightColor: () -> Unit,
    showOutlineThicknessDialog: Boolean,
    onDismissOutlineThickness: () -> Unit,
    showFontSizeDialog: Boolean,
    onDismissFontSize: () -> Unit,
    showFontSelectionDialog: Boolean,
    onDismissFontSelection: () -> Unit,
    lyricSettings: LyricSettings,
    lyricFontFamily: FontFamily,
    lyricSettingsManager: LyricSettingsManager,
    onShowSnackbar: (String) -> Unit,
    showQrRemoteDialog: Boolean,
    onDismissQrRemote: () -> Unit,
    serverUrl: String,
    cachedQrBitmap: Bitmap?,
    showSoundFontDialog: Boolean,
    onDismissSoundFont: () -> Unit,
    soundFontManager: SoundFontManager,
    activeSoundFont: SoundFontInfo,
    onActiveSoundFontChanged: (SoundFontInfo) -> Unit,
    rustTelemetry: RustAudioTelemetry,
    midiPlayer: MidiAudioPlayer,
    showVideoDialog: Boolean,
    onDismissVideo: () -> Unit,
    activeVideoBackground: VideoBackgroundInfo?,
    onOpenVideoPicker: () -> Unit,
    onToggleVideoMute: (Boolean) -> Unit,
    onClearVideo: () -> Unit,
    showLyricsDialog: Boolean,
    onDismissLyrics: () -> Unit,
    lyricsData: LyricsData,
    onOpenLrcPicker: () -> Unit,
    lyricsManager: LyricsManager,
    showScoreDialog: Boolean,
    libraryQueue: List<SongItem>,
    currentPlayingSingerName: String?,
    currentSongScore: Int,
    battleS1VoicedFrames: Int,
    battleS1MatchedFrames: Int,
    battleS2VoicedFrames: Int,
    battleS2MatchedFrames: Int,
    scoringDifficulty: ScoringDifficulty,
    battleVotes1: Int,
    battleVotes2: Int,
    liveBattleScore1: Int,
    liveBattleScore2: Int,
    scoredSongTitle: String,
    currentPlayingArtist: String,
    leaderboardManager: LeaderboardManager,
    crowdRatingManager: CrowdRatingManager,
    currentActivePartyDare: RouletteDare?,
    onOpenLeaderboardFromScore: () -> Unit,
    onFinishScoreAndAdvance: () -> Unit,
    showLeaderboardDialog: Boolean,
    onDismissLeaderboard: () -> Unit,
    leaderboardEntries: List<com.example.midikaraokeplayer.model.LeaderboardEntry>,
    selectedMidiTitle: String?,
    showSongLibraryDialog: Boolean,
    onDismissSongLibrary: () -> Unit,
    songLibraryManager: SongLibraryManager,
    songLibraryInitialTab: SongLibraryTab,
    onSelectSongToPlay: (SongItem) -> Unit,
    onAddNewSongClick: () -> Unit,
    onScanFolderClick: () -> Unit,
    activeError: String?,
    onDismissActiveError: () -> Unit
) {
    if (showChangePassDialog) {
        var newPassInput by remember { mutableStateOf(adminPassword) }
        var passErrorMsg by remember { mutableStateOf("") }
        val inputFocusRequester = remember { FocusRequester() }

        LaunchedEffect(Unit) {
            delay(150)
            try { inputFocusRequester.requestFocus() } catch (_: Exception) {}
        }

        AlertDialog(
            onDismissRequest = onDismissChangePass,
            containerColor = KaraokeSurfaceVariant,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .widthIn(max = 380.dp)
                .border(1.5.dp, NeonGold, RoundedCornerShape(18.dp)),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = NeonGold, modifier = Modifier.size(22.dp))
                    Text(
                        text = "Change Host Admin Password",
                        color = NeonGold,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Set a new password for full web remote host access (Master Volume, Clear Queue, Skip, Stop):",
                        color = SoftWhite.copy(alpha = 0.8f),
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )

                    OutlinedTextField(
                        value = newPassInput,
                        onValueChange = {
                            newPassInput = it
                            passErrorMsg = ""
                        },
                        label = { Text("Host Password", color = CoolGray) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = NeonGold,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                            cursorColor = NeonGold
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(inputFocusRequester)
                    )

                    if (passErrorMsg.isNotEmpty()) {
                        Text(
                            text = passErrorMsg,
                            color = NeonPink,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Text(
                        text = "Default password: BosSingAdmin",
                        color = TextMuted,
                        fontSize = 11.sp
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = newPassInput.trim()
                        if (trimmed.length < 4) {
                            passErrorMsg = "Password must be at least 4 characters"
                        } else {
                            onAdminPasswordSaved(trimmed)
                            onDismissChangePass()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonGold,
                        contentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("SAVE", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissChangePass) {
                    Text("CANCEL", color = TextMuted, fontSize = 12.sp)
                }
            }
        )
    }

    if (showHighlightColorDialog) {
        LyricHighlightColorDialog(
            initialColorHex = lyricSettings.highlightColorHex,
            outlineThickness = lyricSettings.outlineThickness,
            fontFamily = lyricFontFamily,
            fontSize = lyricSettings.fontSizePortrait,
            onColorSelected = { newHex ->
                lyricSettingsManager.updateHighlightColor(newHex)
                onShowSnackbar("Highlight Color: $newHex")
            },
            onDismissRequest = onDismissHighlightColor
        )
    }

    if (showOutlineThicknessDialog) {
        LyricOutlineThicknessDialog(
            initialThickness = lyricSettings.outlineThickness,
            highlightColor = lyricSettings.highlightColor,
            fontFamily = lyricFontFamily,
            fontSize = lyricSettings.fontSizePortrait,
            onThicknessSaved = { newThickness ->
                lyricSettingsManager.updateOutlineThickness(newThickness)
                onShowSnackbar("Outline: $newThickness px")
            },
            onDismissRequest = onDismissOutlineThickness
        )
    }

    if (showFontSizeDialog) {
        LyricFontSizeDialog(
            initialPortraitSize = lyricSettings.fontSizePortrait,
            initialLandscapeSize = lyricSettings.fontSizeLandscape,
            fontFamily = lyricFontFamily,
            outlineThickness = lyricSettings.outlineThickness,
            highlightColor = lyricSettings.highlightColor,
            onSizesSaved = { pSize, lSize ->
                lyricSettingsManager.updateFontSizes(pSize, lSize)
                onShowSnackbar("Font Sizes: Portrait $pSize / Landscape $lSize")
            },
            onDismissRequest = onDismissFontSize
        )
    }

    if (showFontSelectionDialog) {
        LyricFontSelectionDialog(
            currentFontId = lyricSettings.fontId,
            availableFonts = remember { lyricSettingsManager.scanAvailableFonts() },
            onRescanRequested = { lyricSettingsManager.scanAvailableFonts() },
            outlineThickness = lyricSettings.outlineThickness,
            highlightColor = lyricSettings.highlightColor,
            fontSize = lyricSettings.fontSizePortrait,
            fontResolver = { fontOption -> lyricSettingsManager.resolveFontFamilyForOption(fontOption) },
            onFontSelected = { selectedFont ->
                lyricSettingsManager.updateFont(selectedFont)
                onShowSnackbar("Lyric Font: ${selectedFont.displayName}")
            },
            onDismissRequest = onDismissFontSelection
        )
    }

    if (showQrRemoteDialog) {
        KaraokeQrRemoteDialog(
            serverUrl = serverUrl,
            adminPassword = adminPassword,
            cachedBitmap = cachedQrBitmap,
            onDismissRequest = onDismissQrRemote
        )
    }

    if (showSoundFontDialog) {
        var sfList by remember { mutableStateOf(soundFontManager.getAvailableSoundFonts()) }
        var secSf by remember { mutableStateOf(soundFontManager.getSecondarySoundFont()) }
        SoundFontSelectionDialog(
            availableSoundFonts = sfList,
            activeSoundFont = activeSoundFont,
            secondarySoundFont = secSf,
            isLoadingSoundFont = rustTelemetry.isSoundFontLoading,
            loadingSoundFontName = rustTelemetry.loadingSoundFontName,
            onRescan = {
                sfList = soundFontManager.getAvailableSoundFonts()
                val count = sfList.count { it.source == SoundFontSource.CUSTOM_EXTERNAL }
                onShowSnackbar("SoundFonts rescanned ($count .sf2 found)")
            },
            onSelectSoundFont = { selected ->
                soundFontManager.setActiveSoundFont(selected)
                onActiveSoundFontChanged(selected)
                onShowSnackbar("Primary .sf2: ${selected.name}")
            },
            onSelectSecondarySoundFont = { selectedSec ->
                soundFontManager.setSecondarySoundFont(selectedSec)
                secSf = selectedSec
                midiPlayer.secondarySoundFont = selectedSec
                onShowSnackbar(
                    if (selectedSec != null) "HD Layer: ${selectedSec.name}" else "HD Layer disabled"
                )
            },
            onDismiss = onDismissSoundFont
        )
    }

    if (showVideoDialog) {
        BackgroundVideoDialog(
            activeVideo = activeVideoBackground,
            onSelectVideoClick = onOpenVideoPicker,
            onToggleMute = onToggleVideoMute,
            onClearVideo = onClearVideo,
            onDismiss = onDismissVideo
        )
    }

    if (showLyricsDialog) {
        LyricsDialog(
            lyricsData = lyricsData,
            onLoadLrcClick = onOpenLrcPicker,
            onAdjustOffset = { deltaMs -> lyricsManager.adjustOffset(deltaMs) },
            onClearLyrics = {
                lyricsManager.clearLyrics()
                onDismissLyrics()
                onShowSnackbar("Lyrics cleared.")
            },
            onDismiss = onDismissLyrics
        )
    }

    if (showScoreDialog) {
        val nextInQueue = libraryQueue.firstOrNull()
        val activeBattle = BattleHelper.parseBattleSingers(currentPlayingSingerName)?.let {
            val finalS1 = if (currentSongScore == 0) 0 else BattleHelper.computeFinalSingerScore(battleS1VoicedFrames, battleS1MatchedFrames, scoringDifficulty).let { s -> if (s > 0) s else liveBattleScore1 }
            val finalS2 = if (currentSongScore == 0) 0 else BattleHelper.computeFinalSingerScore(battleS2VoicedFrames, battleS2MatchedFrames, scoringDifficulty).let { s -> if (s > 0) s else liveBattleScore2 }
            BattleHelper.calculateBattleMatch(
                singer1 = it.first,
                singer2 = it.second,
                baseScore = currentSongScore,
                votes1 = battleVotes1,
                votes2 = battleVotes2,
                score1Base = finalS1,
                score2Base = finalS2
            )
        }
        KaraokeScoreDialog(
            score = currentSongScore,
            songTitle = scoredSongTitle,
            hasNextSong = nextInQueue != null,
            nextSongTitle = nextInQueue?.title,
            nextSingerName = nextInQueue?.reservedBy,
            isHighScore = leaderboardManager.isHighScore(currentSongScore),
            initialSingerName = currentPlayingSingerName,
            crowdRatingAverage = crowdRatingManager.averageRating.takeIf { crowdRatingManager.voteCount > 0 },
            crowdRatingCount = crowdRatingManager.voteCount,
            crowdRatingPraise = crowdRatingManager.audiencePraiseLabel,
            rouletteChallengeTitle = currentActivePartyDare?.title,
            rouletteDare = currentActivePartyDare?.penaltyDesc,
            rouletteTargetScore = currentActivePartyDare?.targetScore,
            battleMatch = activeBattle,
            isDuetBattle = activeBattle != null,
            duetSinger1Name = activeBattle?.singer1 ?: "Singer 1",
            duetSinger2Name = activeBattle?.singer2 ?: "Singer 2",
            duetScore1 = activeBattle?.score1 ?: currentSongScore,
            duetScore2 = activeBattle?.score2 ?: currentSongScore,
            onSaveScore = { singerName ->
                val nameToSave = if (activeBattle != null) {
                    "${activeBattle.winnerName} 👑 (vs ${activeBattle.loserName})"
                } else singerName
                val scoreToSave = if (activeBattle != null) activeBattle.winnerScore else currentSongScore
                leaderboardManager.addScore(
                    singerName = nameToSave,
                    songTitle = scoredSongTitle,
                    songArtist = currentPlayingArtist,
                    score = scoreToSave,
                    difficulty = scoringDifficulty,
                    crowdRating = crowdRatingManager.averageRating.takeIf { crowdRatingManager.voteCount > 0 },
                    crowdRatingCount = crowdRatingManager.voteCount
                )
                onShowSnackbar("Saved $nameToSave ($scoreToSave pts) to Hall of Fame!")
            },
            onOpenLeaderboard = onOpenLeaderboardFromScore,
            onNextSong = onFinishScoreAndAdvance,
            onDismiss = onFinishScoreAndAdvance
        )
    }

    if (showLeaderboardDialog) {
        KaraokeLeaderboardDialog(
            entries = leaderboardEntries,
            currentSongTitle = selectedMidiTitle ?: scoredSongTitle,
            onResetAll = { leaderboardManager.clearLeaderboard() },
            onDismissRequest = onDismissLeaderboard
        )
    }

    if (showSongLibraryDialog) {
        SongLibraryDialog(
            libraryManager = songLibraryManager,
            initialTab = songLibraryInitialTab,
            onDismissRequest = onDismissSongLibrary,
            onSelectSongToPlay = onSelectSongToPlay,
            onAddNewSongClick = onAddNewSongClick,
            onScanFolderClick = onScanFolderClick
        )
    }

    if (activeError != null) {
        AlertDialog(
            onDismissRequest = onDismissActiveError,
            icon = {
                Icon(
                    imageVector = Icons.Filled.ErrorOutline,
                    contentDescription = "Error",
                    tint = NeonPink,
                    modifier = Modifier.size(36.dp)
                )
            },
            title = {
                Text(
                    text = "MIDI Notice",
                    color = TextWhite,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = activeError,
                    color = TextMuted,
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                TextButton(onClick = onDismissActiveError) {
                    Text(
                        text = "Dismiss",
                        color = NeonCyan,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            containerColor = KaraokeSurfaceVariant,
            shape = RoundedCornerShape(16.dp)
        )
    }
}

private fun computeStanzaIndex(
    lines: List<com.example.midikaraokeplayer.model.LyricLine>,
    positionMs: Long,
    activeIndex: Int,
    preRollMs: Long = 3000L
): Int {
    if (lines.isEmpty()) return 0
    val effectivePosMs = positionMs + preRollMs
    val targetIndex = lines.indexOfLast { it.timestampMs <= effectivePosMs }.coerceAtLeast(activeIndex.coerceAtLeast(0))
    val clampedIndex = targetIndex.coerceIn(0, lines.lastIndex)
    return com.example.midikaraokeplayer.ui.component.DuetStanzaResolver.getStanzaIndex(lines, clampedIndex)
}

/**
 * Portrait Layout (Android Phones) - Transparent Rolling Teleprompter Stage
 */
@OptIn(UnstableApi::class)
@Composable
private fun KaraokePortraitLayout(
    midiMetadata: MidiFileMetadata?,
    playbackState: PlaybackState,
    videoUri: Uri? = null,
    isVideoMuted: Boolean = true,
    bgvDimmerLevel: Float = 0.40f,
    onBgvDimmerLevelChange: (Float) -> Unit = {},
    sideDrawerTab: Int = 0,
    isAnyDialogOpen: Boolean = false,
    onSettingsClick: () -> Unit,
    queueCount: Int = 0,
    nextQueuedSong: SongItem? = null,
    dialBuffer: String = "",
    dialSongPreview: SongItem? = null,
    currentKey: Int = 0,
    currentTempo: Int = 0,
    isMelodyGuideOn: Boolean = false,
    melodyGuideMode: MelodyGuideMode = MelodyGuideMode.OFF,
    isPitchGuideEnabled: Boolean = false,
    onEchoLevelChange: (Float) -> Unit = {},
    onMicVolumeChange: (Float) -> Unit = {},
    onToggleMic: (Boolean) -> Unit = {},
    isMicEnabled: Boolean = false,
    micVolume: Float = 1.0f,
    echoLevel: Float = 0.40f,
    isVocalDuckingEnabled: Boolean = true,
    onToggleVocalDucking: (Boolean) -> Unit = {},
    midiReverbLevel: Float = 0.35f,
    onMidiReverbLevelChange: (Float) -> Unit = {},
    melodyNotes: List<MelodyNote> = emptyList(),
    singerPitch: PitchResult? = null,
    pitchFlow: StateFlow<PitchResult?>? = null,
    battleVotes1: Int = 0,
    battleVotes2: Int = 0,
    currentSongScore: Int = 0,
    battleScore1: Int = currentSongScore,
    battleScore2: Int = currentSongScore,
    micPeakLevel: Float = 0f,
    micRmsLevel: Float = 0f,
    micStatus: String = "ACTIVE",
    micLevelFlow: StateFlow<Float>? = null,
    micRmsFlow: StateFlow<Float>? = null,
    isMicRunningProvider: (() -> Boolean)? = null,
    battleS1VoicedFrames: Int = 0,
    battleS1MatchedFrames: Int = 0,
    battleS2VoicedFrames: Int = 0,
    battleS2MatchedFrames: Int = 0,
    onQrClick: () -> Unit = {},
    onAdminPasswordClick: () -> Unit = {},
    isScanningUsb: Boolean = false,
    isExportingSongbook: Boolean = false,
    usbScanStatusText: String? = null,
    onScanUsbStorage: () -> Unit = {},
    onExportSongbook: () -> Unit = {},
    onDigitPress: (Char) -> Unit = {},
    onPlayEnterPress: () -> Unit = {},
    onRecordPress: () -> Unit = {},
    isRecording: Boolean = false,
    onCheerPress: () -> Unit = onRecordPress,
    onReservePress: () -> Unit = {},
    onCancelPress: () -> Unit = {},
    onPlayFirstReserved: () -> Unit = {},
    onOpenRsvList: () -> Unit = {},
    onBgvPress: () -> Unit = {},
    onBgvAutoLoopEnded: () -> Unit = {},
    bgvButtonText: String = "BGV",
    onSearchPress: () -> Unit = {},
    serverUrl: String? = null,
    allSongs: List<SongItem> = emptyList(),
    onSearchSongs: ((String) -> List<SongItem>)? = null,
    soundFontManager: SoundFontManager? = null,
    synthEngineType: SynthesizerEngineType = SynthesizerEngineType.BASSMIDI_HD,
    onSynthEngineChange: (SynthesizerEngineType) -> Unit = {},
    bassMidiGain: Float = 1.45f,
    onBassMidiGainChange: (Float) -> Unit = {},
    rustTelemetry: RustAudioTelemetry = RustAudioTelemetry(),
    onRustMaxPolyphonyChange: (Int) -> Unit = {},
    onRustBufferProfileChange: (RustAudioBufferProfile) -> Unit = {},
    onRustSampleRateChange: (Int) -> Unit = {},
    onRustAudioPanic: () -> Unit = {},
    lyricSettingsManager: LyricSettingsManager? = null,
    onLyricSettingsChange: (LyricSettings) -> Unit = {},
    onKeyChange: (Int) -> Unit = {},
    onTempoChange: (Int) -> Unit = {},
    onMelodyToggle: () -> Unit = {},
    onPlayPauseToggle: () -> Unit,
    progress: Float = playbackState.progress,
    onProgressChange: (Float) -> Unit,
    isMuted: Boolean = playbackState.isMuted,
    onMuteToggle: () -> Unit,
    onStop: () -> Unit,
    lyrics: List<LyricLine>,
    activeLyricIndex: Int,
    currentPositionMs: Long = playbackState.currentPositionMs,
    onSeekToLine: (LyricLine) -> Unit = {},
    onNextLyric: () -> Unit,
    onPreviousLyric: () -> Unit,
    playPauseFocusRequester: FocusRequester? = null,
    onOpenFilePicker: () -> Unit,
    lyricSettings: LyricSettings = LyricSettings(),
    lyricFontFamily: FontFamily = FontFamily.Default,
    isSongIntroSplashVisible: Boolean = false,
    lyricsVisibilityAlpha: Float = 1f,
    songArtist: String = "",
    currentSingerName: String? = null,
    instrumentalCountdownState: InstrumentalCountdownState = InstrumentalCountdownState(),
    countdownManager: KaraokeCountdownManager? = null,
    onLeaderboardClick: () -> Unit = {},
    onRouletteClick: () -> Unit = {},
    activeDare: RouletteDare? = null,
    customMelodyVolume: Float = 0.35f,
    onCustomMelodyVolumeChange: (Float) -> Unit = {},
    onMelodyGuideModeChange: (MelodyGuideMode) -> Unit = {},
    scoringDifficulty: ScoringDifficulty = ScoringDifficulty.NORMAL,
    onScoringDifficultyChange: (ScoringDifficulty) -> Unit = {},
    accompanimentVolume: Float = 1.0f,
    onAccompanimentVolumeChange: (Float) -> Unit = {},
    is10FootStageModeEnabled: Boolean = true,
    onToggle10FootStageMode: (Boolean) -> Unit = {},
    concertFontScale: Float = 1.20f,
    onConcertFontScaleChange: (Float) -> Unit = {},
    onCycleBgv: () -> Unit = {},
    onOpenLeaderboard: () -> Unit = {},
    reservedQueue: List<SongItem> = emptyList(),
    onPlayQueueSong: (SongItem) -> Unit = {},
    onRemoveQueueIndex: (Int) -> Unit = {},
    onClearQueue: () -> Unit = {},
    onTogglePitchGuide: (Boolean) -> Unit = {},
    isLyricScrimEnabled: Boolean = false
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // TOP 53% KARAOKE SCREEN AREA (Header + Lyrics/Idle Stage + Fitted Stage Background)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.53f)
                .clip(RoundedCornerShape(14.dp))
                .background(MidnightNavyBackground)
                .border(BorderStroke(1.5.dp, MutedBorder), RoundedCornerShape(14.dp))
        ) {
            val isSongActive = midiMetadata != null || playbackState.isPlaying
            // Stage background & video strictly fitted to top 53% of the screen
            BackgroundVideoSurface(
                videoUri = videoUri,
                isPlaying = !isAnyDialogOpen,
                isMuted = isVideoMuted,
                dimmerAlpha = if (isSongActive) bgvDimmerLevel else 0.25f,
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
                onVideoLoopEnded = onBgvAutoLoopEnded
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // 1. Top Header Bar (Settings on left, Reserve / Dial window on right)
                TopHeaderBar(
                    queueCount = queueCount,
                    nextQueuedSong = nextQueuedSong,
                    currentSingerName = currentSingerName,
                    dialBuffer = dialBuffer,
                    dialSongPreview = dialSongPreview,
                    onQueueClick = onOpenRsvList,
                    onSettingsClick = onSettingsClick,
                    onQrClick = onQrClick,
                    onLeaderboardClick = onLeaderboardClick,
                    onRouletteClick = onRouletteClick,
                    activeDare = activeDare,
                    isLandscape = false
                )

                // 2. Karaoke Stage (Idle: "Select a Song" & "000000", or Active: 4-Liner Rolling Lyrics)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (midiMetadata == null && !playbackState.isPlaying) {
                        val typo = KaraokeTheme.typography
                        // IDLE SELECTION DISPLAY: SELECT A SONG & 000000 (Centered on stage)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.Center)
                                .offset(y = (-14).dp)
                                .padding(horizontal = 12.dp)
                        ) {
                            val isDialing = dialBuffer.isNotEmpty()
                            val digitColor = if (isDialing) NeonGold else VividNeonGreen
                            val formattedDigits = if (dialBuffer.isEmpty()) "000000" else dialBuffer.padStart(6, '0')

                            SelectASongStageBanner(
                                isLandscape = false,
                                isTv = false,
                                hasDialPreview = (dialSongPreview != null)
                            )
                            Spacer(modifier = Modifier.height(4.dp))

                            OutlinedKaraokeText(
                                text = formattedDigits,
                                textColor = digitColor,
                                outlineColor = Color.Black,
                                strokeWidth = 10f,
                                fontSize = if (dialSongPreview != null) 36.sp else 44.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 8.sp
                            )

                            if (dialSongPreview != null) {
                                Spacer(modifier = Modifier.height(4.dp))
                                OutlinedKaraokeText(
                                    text = dialSongPreview.title,
                                    textColor = TextWhite,
                                    outlineColor = Color.Black,
                                    strokeWidth = 6f,
                                    fontSize = typo.songTitle.fontSize,
                                    fontWeight = FontWeight.Bold
                                )
                                OutlinedKaraokeText(
                                    text = dialSongPreview.artist,
                                    textColor = NeonCyan,
                                    outlineColor = Color.Black,
                                    strokeWidth = 5f,
                                    fontSize = typo.artistName.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    } else {
                        val parsedBattlePortrait = remember(currentSingerName) {
                            currentSingerName?.let { BattleHelper.parseBattleSingers(it) }
                        }
                        val portraitTargetIdx = if (lyrics.isNotEmpty()) {
                            val effPos = currentPositionMs + 3000L
                            lyrics.indexOfLast { it.timestampMs <= effPos }.coerceAtLeast(activeLyricIndex.coerceAtLeast(0)).coerceIn(0, lyrics.lastIndex)
                        } else 0
                        val portraitTurn = com.example.midikaraokeplayer.ui.component.DuetStanzaResolver.resolveTurn(lyrics, portraitTargetIdx, currentPositionMs)
                        val activeMatchPortrait = if (parsedBattlePortrait != null) {
                            BattleHelper.calculateBattleMatch(
                                singer1 = parsedBattlePortrait.first,
                                singer2 = parsedBattlePortrait.second,
                                baseScore = currentSongScore,
                                votes1 = battleVotes1,
                                votes2 = battleVotes2,
                                score1Base = battleScore1,
                                score2Base = battleScore2
                            )
                        } else null

                        if (parsedBattlePortrait != null && activeMatchPortrait != null) {
                            val isS1Active = (portraitTurn == com.example.midikaraokeplayer.ui.component.DuetSingerTurn.SINGER_1 || portraitTurn == com.example.midikaraokeplayer.ui.component.DuetSingerTurn.BOTH)
                            val isS2Active = (portraitTurn == com.example.midikaraokeplayer.ui.component.DuetSingerTurn.SINGER_2 || portraitTurn == com.example.midikaraokeplayer.ui.component.DuetSingerTurn.BOTH)
                            KaraokeDuetBattleScoreBarOverlay(
                                singer1Name = parsedBattlePortrait.first,
                                singer2Name = parsedBattlePortrait.second,
                                singer1Score = activeMatchPortrait.score1,
                                singer2Score = activeMatchPortrait.score2,
                                isSinger1Active = isS1Active,
                                isSinger2Active = isS2Active,
                                isLandscape = false,
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 4.dp)
                            )
                        }

                        KaraokeRollingLyricsView(
                            lines = lyrics,
                            activeLyricIndex = activeLyricIndex,
                            currentPositionMs = currentPositionMs,
                            onSeekToLine = onSeekToLine,
                            isLandscape = false,
                            lyricSettings = lyricSettings,
                            lyricFontFamily = lyricFontFamily,
                            countdownStep = instrumentalCountdownState.countdownStep,
                            countdownManager = countdownManager,
                            upcomingLyricIndex = instrumentalCountdownState.upcomingLyricIndex,
                            isDuetBattle = parsedBattlePortrait != null,
                            duetSinger1Name = parsedBattlePortrait?.first ?: "Singer 1",
                            duetSinger2Name = parsedBattlePortrait?.second ?: "Singer 2",
                            isLyricScrimEnabled = isLyricScrimEnabled,
                            modifier = Modifier
                                .padding(top = 38.dp)
                                .alpha(lyricsVisibilityAlpha)
                        )

                        // Real-time Vocal Pitch Guide Overlay (Portrait)
                        if (isPitchGuideEnabled) {
                            KaraokePitchGuide(
                                melodyNotes = melodyNotes,
                                currentPositionMs = currentPositionMs,
                                singerPitch = singerPitch,
                                isPlaying = playbackState.isPlaying,
                                isDuetBattle = parsedBattlePortrait != null,
                                duetSinger1Name = parsedBattlePortrait?.first ?: "Singer 1",
                                duetSinger2Name = parsedBattlePortrait?.second ?: "Singer 2",
                                micPeakLevel = micPeakLevel,
                                micRmsLevel = micRmsLevel,
                                micStatus = micStatus,
                                battleS1VoicedFrames = battleS1VoicedFrames,
                                battleS1MatchedFrames = battleS1MatchedFrames,
                                battleS1Score = activeMatchPortrait?.score1 ?: 0,
                                battleS2VoicedFrames = battleS2VoicedFrames,
                                battleS2MatchedFrames = battleS2MatchedFrames,
                                battleS2Score = activeMatchPortrait?.score2 ?: 0,
                                currentSingerTurn = portraitTurn.name,
                                pitchFlow = pitchFlow,
                                micLevelFlow = micLevelFlow,
                                micRmsFlow = micRmsFlow,
                                isMicRunningProvider = isMicRunningProvider,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }

                        // Centered Song Title & Artist Intro Splash
                        if (midiMetadata != null) {
                            KaraokeSongIntroSplash(
                                title = midiMetadata.title,
                                artist = songArtist,
                                singerName = currentSingerName,
                                isVisible = isSongIntroSplashVisible,
                                isLandscape = false,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }

                        // Instrumental Break Badge (Only shown during instrumental break, hides when near lyrics sing)
                        if (instrumentalCountdownState.isInstrumental && !isSongIntroSplashVisible) {
                            KaraokeInstrumentalBadge(
                                isLandscape = false,
                                nextLyricPreview = instrumentalCountdownState.nextLyricPreview,
                                currentSinger = currentSingerName,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                    }
                }
            }
        }

        // BOTTOM 47% CONTROLS AREA (Unified 4-Tab Control Dock: KEYPAD, SEARCH, QUEUE, SETTINGS)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.47f)
                .background(KaraokeDarkBackground),
            contentAlignment = Alignment.Center
        ) {
            KaraokeSideDrawer(
                initialTab = sideDrawerTab,
                allSongs = allSongs,
                onSearchSongs = onSearchSongs,
                soundFontManager = soundFontManager,
                synthEngineType = synthEngineType,
                onSynthEngineChange = onSynthEngineChange,
                bassMidiGain = bassMidiGain,
                onBassMidiGainChange = onBassMidiGainChange,
                rustTelemetry = rustTelemetry,
                onRustMaxPolyphonyChange = onRustMaxPolyphonyChange,
                onRustBufferProfileChange = onRustBufferProfileChange,
                onRustSampleRateChange = onRustSampleRateChange,
                onRustAudioPanic = onRustAudioPanic,
                lyricSettings = lyricSettings,
                onLyricSettingsChange = onLyricSettingsChange,
                lyricSettingsManager = lyricSettingsManager,
                lyrics = lyrics,
                activeLyricIndex = activeLyricIndex,
                onQrClick = onQrClick,
                onAdminPasswordClick = onAdminPasswordClick,
                isScanningUsb = isScanningUsb,
                isExportingSongbook = isExportingSongbook,
                usbScanStatusText = usbScanStatusText,
                onScanUsbStorage = onScanUsbStorage,
                onExportSongbook = onExportSongbook,
                melodyGuideMode = melodyGuideMode,
                onMelodyGuideModeChange = onMelodyGuideModeChange,
                customMelodyVolume = customMelodyVolume,
                onCustomMelodyVolumeChange = onCustomMelodyVolumeChange,
                scoringDifficulty = scoringDifficulty,
                onScoringDifficultyChange = onScoringDifficultyChange,
                isPitchGuideEnabled = isPitchGuideEnabled,
                onTogglePitchGuide = onTogglePitchGuide,
                accompanimentVolume = accompanimentVolume,
                onAccompanimentVolumeChange = onAccompanimentVolumeChange,
                onEchoLevelChange = onEchoLevelChange,
                onMicVolumeChange = onMicVolumeChange,
                onToggleMic = onToggleMic,
                isMicEnabled = isMicEnabled,
                micVolume = micVolume,
                echoLevel = echoLevel,
                midiReverbLevel = midiReverbLevel,
                onMidiReverbLevelChange = onMidiReverbLevelChange,
                isVocalDuckingEnabled = isVocalDuckingEnabled,
                onToggleVocalDucking = onToggleVocalDucking,
                is10FootStageModeEnabled = is10FootStageModeEnabled,
                onToggle10FootStageMode = onToggle10FootStageMode,
                concertFontScale = concertFontScale,
                onConcertFontScaleChange = onConcertFontScaleChange,
                bgvDimmerLevel = bgvDimmerLevel,
                onBgvDimmerLevelChange = onBgvDimmerLevelChange,
                onCycleBgv = onCycleBgv,
                onMoreSettingsClick = onSettingsClick,
                onOpenLeaderboard = onOpenLeaderboard,
                onOpenRoulette = onRouletteClick,
                reservedQueue = reservedQueue,
                onPlayQueueSong = onPlayQueueSong,
                onRemoveQueueIndex = onRemoveQueueIndex,
                onClearQueue = onClearQueue,
                dialBuffer = dialBuffer,
                dialSongPreview = dialSongPreview,
                currentKey = currentKey,
                currentTempo = currentTempo,
                isPlaying = playbackState.isPlaying,
                onDigitPress = onDigitPress,
                onPlayEnterPress = onPlayEnterPress,
                onRecordPress = onRecordPress,
                isRecording = isRecording,
                onCheerPress = onRecordPress,
                onReservePress = onReservePress,
                onCancelPress = onCancelPress,
                onPlayFirstReserved = onPlayFirstReserved,
                onBgvPress = onBgvPress,
                bgvButtonText = bgvButtonText,
                onSearchPress = onSearchPress,
                onKeyChange = onKeyChange,
                onTempoChange = onTempoChange,
                onPreviousSong = onPreviousLyric,
                onPlayPauseToggle = onPlayPauseToggle,
                onNextSong = onNextLyric,
                onStop = onStop,
                showCloseButton = false,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/**
 * Landscape Layout (Android TV and Landscape Phones) - Clean Teleprompter Stage with Retractable Left Console
 */
@Composable
private fun KaraokeLandscapeLayout(
    midiMetadata: MidiFileMetadata?,
    playbackState: PlaybackState,
    onSettingsClick: () -> Unit,
    queueCount: Int = 0,
    nextQueuedSong: SongItem? = null,
    dialBuffer: String = "",
    dialSongPreview: SongItem? = null,
    onOpenRsvList: () -> Unit = {},
    isPitchGuideEnabled: Boolean = false,
    onEchoLevelChange: (Float) -> Unit = {},
    onMicVolumeChange: (Float) -> Unit = {},
    onToggleMic: (Boolean) -> Unit = {},
    isMicEnabled: Boolean = false,
    micVolume: Float = 1.0f,
    echoLevel: Float = 0.40f,
    isVocalDuckingEnabled: Boolean = true,
    onToggleVocalDucking: (Boolean) -> Unit = {},
    midiReverbLevel: Float = 0.35f,
    onMidiReverbLevelChange: (Float) -> Unit = {},
    onTogglePitchGuide: (Boolean) -> Unit = {},
    melodyNotes: List<MelodyNote> = emptyList(),
    singerPitch: PitchResult? = null,
    pitchFlow: StateFlow<PitchResult?>? = null,
    battleVotes1: Int = 0,
    battleVotes2: Int = 0,
    currentSongScore: Int = 0,
    battleScore1: Int = currentSongScore,
    battleScore2: Int = currentSongScore,
    micPeakLevel: Float = 0f,
    micRmsLevel: Float = 0f,
    micStatus: String = "ACTIVE",
    micLevelFlow: StateFlow<Float>? = null,
    micRmsFlow: StateFlow<Float>? = null,
    isMicRunningProvider: (() -> Boolean)? = null,
    battleS1VoicedFrames: Int = 0,
    battleS1MatchedFrames: Int = 0,
    battleS2VoicedFrames: Int = 0,
    battleS2MatchedFrames: Int = 0,
    onQrClick: () -> Unit = {},
    onAdminPasswordClick: () -> Unit = {},
    isScanningUsb: Boolean = false,
    isExportingSongbook: Boolean = false,
    usbScanStatusText: String? = null,
    onScanUsbStorage: () -> Unit = {},
    onExportSongbook: () -> Unit = {},
    currentKey: Int = 0,
    currentTempo: Int = 0,
    isMelodyGuideOn: Boolean = false,
    melodyGuideMode: MelodyGuideMode = MelodyGuideMode.OFF,
    customMelodyVolume: Float = 0.35f,
    onCustomMelodyVolumeChange: (Float) -> Unit = {},
    onMelodyGuideModeChange: (MelodyGuideMode) -> Unit = {},
    scoringDifficulty: ScoringDifficulty = ScoringDifficulty.NORMAL,
    onScoringDifficultyChange: (ScoringDifficulty) -> Unit = {},
    accompanimentVolume: Float = 1.0f,
    onAccompanimentVolumeChange: (Float) -> Unit = {},
    reservedQueue: List<SongItem> = emptyList(),
    allSongs: List<SongItem> = emptyList(),
    onSearchSongs: ((String) -> List<SongItem>)? = null,
    serverUrl: String? = null,
    soundFontManager: SoundFontManager? = null,
    synthEngineType: SynthesizerEngineType = SynthesizerEngineType.BASSMIDI_HD,
    onSynthEngineChange: (SynthesizerEngineType) -> Unit = {},
    bassMidiGain: Float = 1.45f,
    onBassMidiGainChange: (Float) -> Unit = {},
    rustTelemetry: RustAudioTelemetry = RustAudioTelemetry(),
    onRustMaxPolyphonyChange: (Int) -> Unit = {},
    onRustBufferProfileChange: (RustAudioBufferProfile) -> Unit = {},
    onRustSampleRateChange: (Int) -> Unit = {},
    onRustAudioPanic: () -> Unit = {},
    lyricSettingsManager: LyricSettingsManager? = null,
    onLyricSettingsChange: (LyricSettings) -> Unit = {},
    onPlayQueueSong: (SongItem) -> Unit = {},
    onRemoveQueueIndex: (Int) -> Unit = {},
    onClearQueue: () -> Unit = {},
    onCycleBgv: () -> Unit = {},
    onDigitPress: (Char) -> Unit = {},
    onPlayEnterPress: () -> Unit = {},
    onRecordPress: () -> Unit = {},
    isRecording: Boolean = false,
    onCheerPress: () -> Unit = onRecordPress,
    onReservePress: () -> Unit = {},
    onCancelPress: () -> Unit = {},
    onPlayFirstReserved: () -> Unit = {},
    onBgvPress: () -> Unit = {},
    bgvButtonText: String = "BGV",
    onSearchPress: () -> Unit = {},
    onKeyChange: (Int) -> Unit = {},
    onTempoChange: (Int) -> Unit = {},
    onMelodyToggle: () -> Unit = {},
    onPlayPauseToggle: () -> Unit,
    onStop: () -> Unit,
    lyrics: List<LyricLine>,
    activeLyricIndex: Int,
    currentPositionMs: Long = playbackState.currentPositionMs,
    onSeekToLine: (LyricLine) -> Unit = {},
    onNextLyric: () -> Unit,
    onPreviousLyric: () -> Unit,
    lyricSettings: LyricSettings = LyricSettings(),
    lyricFontFamily: FontFamily = FontFamily.Default,
    isSongIntroSplashVisible: Boolean = false,
    lyricsVisibilityAlpha: Float = 1f,
    songArtist: String = "",
    currentSingerName: String? = null,
    is10FootStageModeEnabled: Boolean = true,
    onToggle10FootStageMode: () -> Unit = {},
    concertFontScale: Float = 1.20f,
    onConcertFontScaleChange: (Float) -> Unit = {},
    bgvDimmerLevel: Float = 0.40f,
    onBgvDimmerLevelChange: (Float) -> Unit = {},
    instrumentalCountdownState: InstrumentalCountdownState = InstrumentalCountdownState(),
    countdownManager: KaraokeCountdownManager? = null,
    onLeaderboardClick: () -> Unit = {},
    onRouletteClick: () -> Unit = {},
    activeDare: RouletteDare? = null,
    headerFocusRequester: FocusRequester? = null,
    isLyricScrimEnabled: Boolean = false
) {
    var isConsoleOpen by remember { mutableStateOf(false) }
    var sideDrawerTab by remember { mutableIntStateOf(0) }
    var isHudVisible by remember { mutableStateOf(true) }
    var userTouchTimestamp by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val effectiveHeaderFocusRequester = headerFocusRequester ?: remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(300L)
        try {
            effectiveHeaderFocusRequester.requestFocus()
        } catch (_: Exception) {}
    }

    fun resetHudTimer() {
        userTouchTimestamp = System.currentTimeMillis()
        isHudVisible = true
    }

    LaunchedEffect(playbackState.isPlaying, is10FootStageModeEnabled, userTouchTimestamp, dialBuffer.isNotEmpty(), isConsoleOpen) {
        if (playbackState.isPlaying && is10FootStageModeEnabled && dialBuffer.isEmpty() && !isConsoleOpen) {
            delay(4000L)
            isHudVisible = false
            isConsoleOpen = false
        } else {
            isHudVisible = true
        }
    }

    val hudAlpha by animateFloatAsState(
        targetValue = if (isHudVisible || !playbackState.isPlaying || !is10FootStageModeEnabled || dialBuffer.isNotEmpty() || isConsoleOpen) 1f else 0f,
        animationSpec = tween(durationMillis = 280),
        label = "stageHudAlpha"
    )

    val effectiveLyricSettings = remember(lyricSettings, is10FootStageModeEnabled, concertFontScale) {
        if (is10FootStageModeEnabled && concertFontScale > 1.0f) {
            lyricSettings.copy(
                fontSizeLandscape = (lyricSettings.fontSizeLandscape * concertFontScale).toInt().coerceIn(24, 150),
                outlineThickness = (lyricSettings.outlineThickness * 1.15f).coerceIn(2.5f, 16f)
            )
        } else {
            lyricSettings
        }
    }

    val backgroundTapSource = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(interactionSource = backgroundTapSource, indication = null) {
                resetHudTimer()
            }
    ) {
        // 1. Transparent Rolling Lyrics Stage (Full height, 100% unobstructed)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 24.dp, end = 24.dp, top = 56.dp, bottom = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            if (midiMetadata == null && !playbackState.isPlaying) {
                val configuration = LocalConfiguration.current
                val isTv = KaraokeTheme.deviceType == DeviceType.TV || configuration.screenHeightDp >= 500 || configuration.smallestScreenWidthDp >= 600
                val selectSongFontSize = if (isTv) 38.sp else 24.sp
                val selectSongStroke = if (isTv) 10f else 7f
                val songNumberFontSize = if (isTv) 72.sp else 46.sp
                val songNumberStroke = if (isTv) 15f else 10f
                val songNumberLetterSpacing = if (isTv) 8.sp else 6.sp
                val previewTitleFontSize = if (isTv) 30.sp else 20.sp
                val previewArtistFontSize = if (isTv) 22.sp else 16.sp

                // IDLE SELECTION DISPLAY: SELECT A SONG & 000000 (Centered on stage)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.Center)
                        .offset(y = if (isTv) (-22).dp else (-14).dp)
                        .padding(horizontal = 24.dp)
                ) {
                    val isDialing = dialBuffer.isNotEmpty()
                    val digitColor = if (isDialing) NeonGold else VividNeonGreen
                    val formattedDigits = if (dialBuffer.isEmpty()) "000000" else dialBuffer.padStart(6, '0')

                    SelectASongStageBanner(
                        isLandscape = true,
                        isTv = isTv,
                        hasDialPreview = (dialSongPreview != null)
                    )
                    Spacer(modifier = Modifier.height(if (isTv) 12.dp else 6.dp))

                    OutlinedKaraokeText(
                        text = formattedDigits,
                        textColor = digitColor,
                        outlineColor = Color.Black,
                        strokeWidth = if (isTv) 16f else 10f,
                        fontSize = if (dialSongPreview != null) (if (isTv) 58.sp else 38.sp) else songNumberFontSize,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = songNumberLetterSpacing
                    )

                    if (dialSongPreview != null) {
                        Spacer(modifier = Modifier.height(if (isTv) 8.dp else 4.dp))
                        OutlinedKaraokeText(
                            text = dialSongPreview.title,
                            textColor = TextWhite,
                            outlineColor = Color.Black,
                            strokeWidth = if (isTv) 8f else 6f,
                            fontSize = previewTitleFontSize,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedKaraokeText(
                            text = dialSongPreview.artist,
                            textColor = NeonCyan,
                            outlineColor = Color.Black,
                            strokeWidth = if (isTv) 6f else 5f,
                            fontSize = previewArtistFontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            } else {
                val parsedBattleLandscape = remember(currentSingerName) {
                    currentSingerName?.let { BattleHelper.parseBattleSingers(it) }
                }
                val landscapeTargetIdx = if (lyrics.isNotEmpty()) {
                    val effPos = currentPositionMs + 3000L
                    lyrics.indexOfLast { it.timestampMs <= effPos }.coerceAtLeast(activeLyricIndex.coerceAtLeast(0)).coerceIn(0, lyrics.lastIndex)
                } else 0
                val landscapeTurn = com.example.midikaraokeplayer.ui.component.DuetStanzaResolver.resolveTurn(lyrics, landscapeTargetIdx, currentPositionMs)
                val activeMatchLandscape = if (parsedBattleLandscape != null) {
                    BattleHelper.calculateBattleMatch(
                        singer1 = parsedBattleLandscape.first,
                        singer2 = parsedBattleLandscape.second,
                        baseScore = currentSongScore,
                        votes1 = battleVotes1,
                        votes2 = battleVotes2,
                        score1Base = battleScore1,
                        score2Base = battleScore2
                    )
                } else null

                if (parsedBattleLandscape != null && activeMatchLandscape != null) {
                    val isS1Active = (landscapeTurn == com.example.midikaraokeplayer.ui.component.DuetSingerTurn.SINGER_1 || landscapeTurn == com.example.midikaraokeplayer.ui.component.DuetSingerTurn.BOTH)
                    val isS2Active = (landscapeTurn == com.example.midikaraokeplayer.ui.component.DuetSingerTurn.SINGER_2 || landscapeTurn == com.example.midikaraokeplayer.ui.component.DuetSingerTurn.BOTH)
                    KaraokeDuetBattleScoreBarOverlay(
                        singer1Name = parsedBattleLandscape.first,
                        singer2Name = parsedBattleLandscape.second,
                        singer1Score = activeMatchLandscape.score1,
                        singer2Score = activeMatchLandscape.score2,
                        isSinger1Active = isS1Active,
                        isSinger2Active = isS2Active,
                        isLandscape = true,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 2.dp)
                    )
                }

                KaraokeRollingLyricsView(
                    lines = lyrics,
                    activeLyricIndex = activeLyricIndex,
                    currentPositionMs = currentPositionMs,
                    onSeekToLine = onSeekToLine,
                    isLandscape = true,
                    lyricSettings = effectiveLyricSettings,
                    lyricFontFamily = lyricFontFamily,
                    countdownStep = instrumentalCountdownState.countdownStep,
                    countdownManager = countdownManager,
                    upcomingLyricIndex = instrumentalCountdownState.upcomingLyricIndex,
                    isDuetBattle = parsedBattleLandscape != null,
                    duetSinger1Name = parsedBattleLandscape?.first ?: "Singer 1",
                    duetSinger2Name = parsedBattleLandscape?.second ?: "Singer 2",
                    isLyricScrimEnabled = isLyricScrimEnabled,
                    modifier = Modifier.alpha(lyricsVisibilityAlpha)
                )

                // Real-time Vocal Pitch Guide Overlay (Landscape)
                if (isPitchGuideEnabled) {
                    KaraokePitchGuide(
                        melodyNotes = melodyNotes,
                        currentPositionMs = currentPositionMs,
                        singerPitch = singerPitch,
                        isPlaying = playbackState.isPlaying,
                        isDuetBattle = parsedBattleLandscape != null,
                        duetSinger1Name = parsedBattleLandscape?.first ?: "Singer 1",
                        duetSinger2Name = parsedBattleLandscape?.second ?: "Singer 2",
                        micPeakLevel = micPeakLevel,
                        micRmsLevel = micRmsLevel,
                        micStatus = micStatus,
                        battleS1VoicedFrames = battleS1VoicedFrames,
                        battleS1MatchedFrames = battleS1MatchedFrames,
                        battleS1Score = activeMatchLandscape?.score1 ?: 0,
                        battleS2VoicedFrames = battleS2VoicedFrames,
                        battleS2MatchedFrames = battleS2MatchedFrames,
                        battleS2Score = activeMatchLandscape?.score2 ?: 0,
                        currentSingerTurn = landscapeTurn.name,
                        pitchFlow = pitchFlow,
                        micLevelFlow = micLevelFlow,
                        micRmsFlow = micRmsFlow,
                        isMicRunningProvider = isMicRunningProvider,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 24.dp, vertical = 8.dp)
                    )
                }

                // Centered Song Title & Artist Intro Splash
                if (midiMetadata != null) {
                    KaraokeSongIntroSplash(
                        title = midiMetadata.title,
                        artist = songArtist,
                        singerName = currentSingerName,
                        isVisible = isSongIntroSplashVisible,
                        isLandscape = true,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                // Instrumental Break Badge (Only shown during instrumental break, hides when near lyrics sing)
                if (instrumentalCountdownState.isInstrumental && !isSongIntroSplashVisible) {
                    KaraokeInstrumentalBadge(
                        isLandscape = true,
                        nextLyricPreview = instrumentalCountdownState.nextLyricPreview,
                        currentSinger = currentSingerName,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }
        }

        // Phase 22 Option C: Floating Concert Stage Capsule (Appears when full HUD is auto-hidden during TV playback)
        if (playbackState.isPlaying && is10FootStageModeEnabled && midiMetadata != null) {
            val floatingHudAlpha by animateFloatAsState(
                targetValue = if (hudAlpha < 0.15f) 1f else 0f,
                animationSpec = tween(280),
                label = "floatingHudAlpha"
            )
            if (floatingHudAlpha > 0.01f) {
                FloatingConcertStageHud(
                    songTitle = midiMetadata.title,
                    artist = songArtist,
                    currentPositionFormatted = playbackState.currentPositionFormatted,
                    durationFormatted = playbackState.durationFormatted,
                    progress = playbackState.progress,
                    currentKey = currentKey,
                    currentTempo = currentTempo,
                    melodyGuideMode = melodyGuideMode,
                    nextSong = nextQueuedSong,
                    currentSinger = currentSingerName,
                    onTap = { resetHudTimer() },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 10.dp, end = 24.dp)
                        .alpha(floatingHudAlpha)
                )
            }
        }

        BackHandler(enabled = isConsoleOpen) {
            resetHudTimer()
            isConsoleOpen = false
        }

        // 2. Top Minimal Header with Reserve status (Smart Auto-Hide on TV)
        if (hudAlpha > 0.01f) {
            TopHeaderBar(
                queueCount = queueCount,
                nextQueuedSong = nextQueuedSong,
                currentSingerName = currentSingerName,
                dialBuffer = dialBuffer,
                dialSongPreview = dialSongPreview,
                onQueueClick = {
                    resetHudTimer()
                    if (isConsoleOpen && sideDrawerTab == 2) {
                        isConsoleOpen = false
                    } else {
                        sideDrawerTab = 2
                        isConsoleOpen = true
                    }
                },
                onDeckClick = {
                    resetHudTimer()
                    if (isConsoleOpen && sideDrawerTab == 0) {
                        isConsoleOpen = false
                    } else {
                        sideDrawerTab = 0
                        isConsoleOpen = true
                    }
                },
                onSettingsClick = {
                    resetHudTimer()
                    onSettingsClick()
                },
                onQrClick = { resetHudTimer(); onQrClick() },
                onLeaderboardClick = { resetHudTimer(); onLeaderboardClick() },
                onRouletteClick = { resetHudTimer(); onRouletteClick() },
                activeDare = activeDare,
                isLandscape = true,
                deckFocusRequester = effectiveHeaderFocusRequester,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 24.dp, vertical = 8.dp)
                    .alpha(hudAlpha)
            )
        }

        val consoleBtnInteraction = remember { MutableInteractionSource() }
        val isConsoleBtnFocused by consoleBtnInteraction.collectIsFocusedAsState()

        // 3. Toggled Collapse Arrow when Left Sidebar Drawer is Open (TV D-Pad Focusable)
        if (isConsoleOpen) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 324.dp, top = 58.dp)
                    .graphicsLayer {
                        scaleX = if (isConsoleBtnFocused) 1.15f else 1.0f
                        scaleY = if (isConsoleBtnFocused) 1.15f else 1.0f
                    }
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (isConsoleBtnFocused) NeonGold.copy(alpha = 0.35f) else MidnightNavyButton.copy(alpha = 0.95f))
                    .border(
                        if (isConsoleBtnFocused) BorderStroke(2.5.dp, NeonGold) else BorderStroke(1.5.dp, NeonCyan),
                        CircleShape
                    )
                    .shadow(if (isConsoleBtnFocused) 14.dp else 0.dp, CircleShape, spotColor = NeonGold)
                    .clickable(interactionSource = consoleBtnInteraction, indication = null) {
                        resetHudTimer()
                        isConsoleOpen = false
                    }
                    .onPreviewKeyEvent { keyEvent ->
                        if (keyEvent.type == KeyEventType.KeyDown) {
                            when (keyEvent.nativeKeyEvent.keyCode) {
                                android.view.KeyEvent.KEYCODE_ENTER,
                                android.view.KeyEvent.KEYCODE_NUMPAD_ENTER,
                                android.view.KeyEvent.KEYCODE_DPAD_CENTER -> {
                                    resetHudTimer()
                                    isConsoleOpen = false
                                    return@onPreviewKeyEvent true
                                }
                            }
                        }
                        false
                    }
                    .focusable(interactionSource = consoleBtnInteraction),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "Hide Controls",
                    tint = if (isConsoleBtnFocused) NeonGold else NeonCyan,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        // 4. Retractable Arcade Left Sidebar Drawer (Docked on Left)
        AnimatedVisibility(
            visible = isConsoleOpen,
            enter = slideInHorizontally(initialOffsetX = { -it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { -it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .padding(start = 4.dp, top = 6.dp, bottom = 6.dp)
        ) {
            KaraokeSideDrawer(
                modifier = Modifier.width(316.dp).fillMaxHeight(),
                initialTab = sideDrawerTab,
                allSongs = allSongs,
                onSearchSongs = onSearchSongs,
                soundFontManager = soundFontManager,
                synthEngineType = synthEngineType,
                onSynthEngineChange = onSynthEngineChange,
                bassMidiGain = bassMidiGain,
                onBassMidiGainChange = onBassMidiGainChange,
                rustTelemetry = rustTelemetry,
                onRustMaxPolyphonyChange = onRustMaxPolyphonyChange,
                onRustBufferProfileChange = onRustBufferProfileChange,
                onRustSampleRateChange = onRustSampleRateChange,
                onRustAudioPanic = onRustAudioPanic,
                onQrClick = onQrClick,
                onAdminPasswordClick = onAdminPasswordClick,
                isScanningUsb = isScanningUsb,
                isExportingSongbook = isExportingSongbook,
                usbScanStatusText = usbScanStatusText,
                onScanUsbStorage = onScanUsbStorage,
                onExportSongbook = onExportSongbook,
                lyricSettings = lyricSettings,
                onLyricSettingsChange = onLyricSettingsChange,
                lyricSettingsManager = lyricSettingsManager,
                lyrics = lyrics,
                activeLyricIndex = activeLyricIndex,
                melodyGuideMode = melodyGuideMode,
                onMelodyGuideModeChange = { newMode ->
                    resetHudTimer()
                    onMelodyGuideModeChange(newMode)
                },
                customMelodyVolume = customMelodyVolume,
                onCustomMelodyVolumeChange = { newVol ->
                    resetHudTimer()
                    onCustomMelodyVolumeChange(newVol)
                },
                scoringDifficulty = scoringDifficulty,
                onScoringDifficultyChange = { newDiff ->
                    resetHudTimer()
                    onScoringDifficultyChange(newDiff)
                },
                isPitchGuideEnabled = isPitchGuideEnabled,
                onTogglePitchGuide = {
                    resetHudTimer()
                    onTogglePitchGuide(it)
                },
                accompanimentVolume = accompanimentVolume,
                onAccompanimentVolumeChange = { newVol ->
                    resetHudTimer()
                    onAccompanimentVolumeChange(newVol)
                },
                onEchoLevelChange = onEchoLevelChange,
                onMicVolumeChange = onMicVolumeChange,
                onToggleMic = onToggleMic,
                isMicEnabled = isMicEnabled,
                micVolume = micVolume,
                echoLevel = echoLevel,
                midiReverbLevel = midiReverbLevel,
                onMidiReverbLevelChange = { newRev ->
                    resetHudTimer()
                    onMidiReverbLevelChange(newRev)
                },
                isVocalDuckingEnabled = isVocalDuckingEnabled,
                onToggleVocalDucking = { newDuck ->
                    resetHudTimer()
                    onToggleVocalDucking(newDuck)
                },
                is10FootStageModeEnabled = is10FootStageModeEnabled,
                onToggle10FootStageMode = {
                    resetHudTimer()
                    onToggle10FootStageMode()
                },
                concertFontScale = concertFontScale,
                onConcertFontScaleChange = { newScale ->
                    resetHudTimer()
                    onConcertFontScaleChange(newScale)
                },
                bgvDimmerLevel = bgvDimmerLevel,
                onBgvDimmerLevelChange = onBgvDimmerLevelChange,
                onCycleBgv = {
                    resetHudTimer()
                    onCycleBgv()
                },
                onMoreSettingsClick = {
                    resetHudTimer()
                    onSettingsClick()
                },
                onOpenLeaderboard = {
                    resetHudTimer()
                    onLeaderboardClick()
                },
                onOpenRoulette = {
                    resetHudTimer()
                    onRouletteClick()
                },
                reservedQueue = reservedQueue,
                onPlayQueueSong = { song ->
                    resetHudTimer()
                    onPlayQueueSong(song)
                },
                onRemoveQueueIndex = { idx ->
                    resetHudTimer()
                    onRemoveQueueIndex(idx)
                },
                onClearQueue = {
                    resetHudTimer()
                    onClearQueue()
                },
                dialBuffer = dialBuffer,
                dialSongPreview = dialSongPreview,
                currentKey = currentKey,
                currentTempo = currentTempo,
                isPlaying = playbackState.isPlaying,
                onDigitPress = { resetHudTimer(); onDigitPress(it) },
                onPlayEnterPress = { resetHudTimer(); onPlayEnterPress() },
                onRecordPress = { resetHudTimer(); onRecordPress() },
                isRecording = isRecording,
                onCheerPress = { resetHudTimer(); onRecordPress() },
                onReservePress = { resetHudTimer(); onReservePress() },
                onCancelPress = { resetHudTimer(); onCancelPress() },
                onPlayFirstReserved = { resetHudTimer(); onPlayFirstReserved() },
                onBgvPress = { resetHudTimer(); onBgvPress() },
                bgvButtonText = bgvButtonText,
                onSearchPress = { resetHudTimer(); onSearchPress() },
                onKeyChange = { resetHudTimer(); onKeyChange(it) },
                onTempoChange = { resetHudTimer(); onTempoChange(it) },
                onPreviousSong = { resetHudTimer(); onPreviousLyric() },
                onPlayPauseToggle = { resetHudTimer(); onPlayPauseToggle() },
                onNextSong = { resetHudTimer(); onNextLyric() },
                onStop = { resetHudTimer(); onStop() },
                onCloseDrawer = {
                    resetHudTimer()
                    isConsoleOpen = false
                }
            )
        }
    }
}

/**
 * Minimalist Idle Stage QR Code Card (No IP Text, Wi-Fi & Bluetooth Badges only).
 * Displays high-resolution QR Code image during idle state (selectedMidi == null).
 * Automatically disappears 100% when a song starts playing.
 */
@Composable
private fun KaraokeIdleMinimalQrCard(
    serverUrl: String?,
    isLandscape: Boolean = false,
    modifier: Modifier = Modifier
) {
    val configuration = LocalConfiguration.current
    val context = LocalContext.current
    val isTv = KaraokeTheme.deviceType == DeviceType.TV ||
            configuration.smallestScreenWidthDp >= 600

    val qrDimension = if (isTv) 120.dp else if (isLandscape) 95.dp else 75.dp

    val effectiveUrl = remember(serverUrl) {
        if (!serverUrl.isNullOrBlank()) {
            serverUrl
        } else {
            "http://192.168.1.17:8080"
        }
    }

    val qrBitmap = remember(effectiveUrl) {
        try {
            com.example.midikaraokeplayer.util.QrCodeHelper.generateQrBitmap(
                content = effectiveUrl,
                width = 240,
                height = 240
            )
        } catch (_: Exception) {
            null
        }
    }

    if (qrBitmap != null) {
        Column(
            modifier = modifier
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xCC0D1322))
                .border(1.dp, NeonCyan.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Top Connectivity Icons: Wi-Fi (📶) & Bluetooth (📡)
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Wifi,
                    contentDescription = "Wi-Fi",
                    tint = VividNeonGreen,
                    modifier = Modifier.size(13.dp)
                )
                Icon(
                    imageVector = Icons.Default.Bluetooth,
                    contentDescription = "Bluetooth",
                    tint = NeonCyan,
                    modifier = Modifier.size(13.dp)
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Pure QR Code Image ONLY (Zero IP Text)
            Image(
                bitmap = qrBitmap.asImageBitmap(),
                contentDescription = "Minimalist QR Code",
                modifier = Modifier
                    .size(qrDimension)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White)
                    .padding(4.dp)
            )
        }
    }
}

/**
 * Phase 21 Option C: Floating Concert Stage Minimal HUD for 10-Foot Living Room Display.
 * Appears seamlessly when full controls auto-hide during playback on TV / landscape.
 * Displays song title, artist, live time/progress, tuning status, and next queued song.
 */
@Composable
private fun FloatingConcertStageHud(
    songTitle: String,
    artist: String,
    currentPositionFormatted: String,
    durationFormatted: String,
    progress: Float,
    currentKey: Int,
    currentTempo: Int,
    melodyGuideMode: MelodyGuideMode,
    nextSong: SongItem?,
    currentSinger: String? = null,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.55f))
            .border(
                BorderStroke(
                    if (isFocused) 2.dp else 1.dp,
                    if (isFocused) NeonGold else NeonCyan.copy(alpha = 0.5f)
                ),
                RoundedCornerShape(12.dp)
            )
            .clickable(interactionSource = interactionSource, indication = null) { onTap() }
            .focusable(interactionSource = interactionSource)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Live Stage Dot
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF00E676))
            )

            // Current Singer Badge (Displays who is singing throughout the song)
            if (!currentSinger.isNullOrBlank()) {
                val cleanSinger = currentSinger.trim()
                val formattedSinger = if (cleanSinger.startsWith("🎤 ")) cleanSinger.removePrefix("🎤 ") else cleanSinger
                Text(
                    text = "🎤 $formattedSinger",
                    color = NeonGold,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = PoppinsFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = "•",
                    color = Color.White.copy(alpha = 0.4f),
                    fontSize = 11.sp
                )
            }

            // Song Title & Artist
            Text(
                text = if (artist.isNotBlank() && artist != "Unknown") "$songTitle • $artist" else songTitle,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = PoppinsFontFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = "•",
                color = Color.White.copy(alpha = 0.4f),
                fontSize = 11.sp
            )

            // Live Time
            Text(
                text = "$currentPositionFormatted / $durationFormatted",
                color = NeonCyan,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold
            )

            Text(
                text = "•",
                color = Color.White.copy(alpha = 0.4f),
                fontSize = 11.sp
            )

            // Key & Tempo & Melody Badges
            val keyStr = if (currentKey > 0) "+$currentKey" else "$currentKey"
            Text(
                text = "KEY: $keyStr",
                color = if (currentKey != 0) NeonGold else Color.White.copy(alpha = 0.7f),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold
            )

            val melColor = when (melodyGuideMode) {
                MelodyGuideMode.OFF -> Color.White.copy(alpha = 0.6f)
                MelodyGuideMode.SOFT -> Color(0xFF29B6F6)
                MelodyGuideMode.FULL -> Color(0xFF00E676)
                MelodyGuideMode.AUTO -> Color(0xFFFFB300)
            }
            Text(
                text = melodyGuideMode.shortLabel,
                color = melColor,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold
            )

            if (nextSong != null) {
                Text(
                    text = "•",
                    color = Color.White.copy(alpha = 0.4f),
                    fontSize = 11.sp
                )
                val singerTag = if (!nextSong.reservedBy.isNullOrBlank()) " (${nextSong.reservedBy} 🎤)" else ""
                Text(
                    text = "NEXT: ${nextSong.title}$singerTag",
                    color = NeonGold,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Micro Progress Bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.5.dp)
                .clip(RoundedCornerShape(1.5.dp))
                .background(Color.White.copy(alpha = 0.15f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .fillMaxHeight()
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF00E676), NeonCyan)
                        )
                    )
            )
        }
    }
}

/**
 * Top Header Bar with Smart Auto-Hide HUD & Non-Destructive Translucent Glass Pill.
 *
 * Behavior:
 * - When Idle (0 Reserves & Not Dialing): The status bar completely auto-hides so the background
 *   video / neon logo is 100% clean and unobstructed.
 * - When Active (Dialing or Reserves > 0): A sleek, compact translucent glass pill (alpha 0.45f)
 *   smoothly expands in place with delicate neon border, keeping the background visible through it.
 * - Applies cleanly to both Portrait and Landscape orientations.
 */
@Composable
private fun TopHeaderBar(
    queueCount: Int = 0,
    nextQueuedSong: SongItem? = null,
    currentSingerName: String? = null,
    dialBuffer: String = "",
    dialSongPreview: SongItem? = null,
    onQueueClick: () -> Unit = {},
    onDeckClick: (() -> Unit)? = null,
    onSettingsClick: () -> Unit,
    onQrClick: () -> Unit = {},
    onLeaderboardClick: () -> Unit = {},
    onRouletteClick: () -> Unit = {},
    activeDare: RouletteDare? = null,
    isLandscape: Boolean = false,
    deckFocusRequester: FocusRequester? = null,
    settingsFocusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier
) {
    val hasContent = dialBuffer.isNotEmpty() || queueCount > 0 || !currentSingerName.isNullOrBlank()
    val typo = KaraokeTheme.typography
    val headerFontSize = typo.buttonLabel.fontSize

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Dedicated Keypad Deck Button on Landscape (TV D-Pad Focusable Floating Circle)
        if (isLandscape && onDeckClick != null) {
            TopHeaderCircleButton(
                icon = Icons.Filled.Dialpad,
                contentDescription = "Keypad Deck",
                onClick = onDeckClick,
                isLandscape = true,
                tint = NeonGreen,
                focusRequester = deckFocusRequester ?: settingsFocusRequester
            )
        }

        // QR Code Web Remote Button (Top-Left Floating Circle Button)
        TopHeaderCircleButton(
            icon = Icons.Filled.QrCode2,
            contentDescription = "QR Code Remote",
            onClick = onQrClick,
            isLandscape = isLandscape,
            tint = NeonCyan
        )

        // Current Singer Badge in Top Header Bar (Duet Battles use KaraokeDuetBattleScoreBarOverlay instead to avoid double bars)
        if (!currentSingerName.isNullOrBlank()) {
            val cleanSinger = currentSingerName.trim()
            val formattedSinger = if (cleanSinger.startsWith("🎤 ")) cleanSinger.removePrefix("🎤 ") else cleanSinger
            val battlePair = BattleHelper.parseBattleSingers(formattedSinger)
            if (battlePair == null) {
                Box(
                    modifier = Modifier
                        .height(if (isLandscape) 40.dp else 36.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.Black.copy(alpha = 0.55f))
                        .border(BorderStroke(1.5.dp, NeonGold), RoundedCornerShape(20.dp))
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "🎤 SINGER:",
                            color = NeonGold,
                            fontSize = headerFontSize,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = PoppinsFontFamily
                        )
                        Text(
                            text = formattedSinger,
                            color = TextWhite,
                            fontSize = headerFontSize,
                            fontWeight = FontWeight.Bold,
                            fontFamily = PoppinsFontFamily
                        )
                    }
                }
            }
        }

        // Active Party Dare & Penalty Stakes Badge in Top Header Bar
        if (activeDare != null) {
            Box(
                modifier = Modifier
                    .height(if (isLandscape) 40.dp else 36.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF261204).copy(alpha = 0.85f))
                    .border(BorderStroke(1.5.dp, Color(0xFFFF9100)), RoundedCornerShape(20.dp))
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "🎯 TARGET ${activeDare.targetScore} PTS",
                        color = NeonGold,
                        fontSize = headerFontSize,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = PoppinsFontFamily
                    )
                    Text(
                        text = "• ${activeDare.title}",
                        color = TextWhite,
                        fontSize = headerFontSize,
                        fontWeight = FontWeight.Bold,
                        fontFamily = PoppinsFontFamily
                    )
                }
            }
        }

        // Top Reserve & Dial Status Window (Smart Auto-Hide + Translucent Glass Pill)
        AnimatedVisibility(
            visible = dialBuffer.isNotEmpty() || queueCount > 0,
            enter = fadeIn(animationSpec = tween(220)) + expandHorizontally(),
            exit = fadeOut(animationSpec = tween(180)) + shrinkHorizontally()
        ) {
            val pillBorderColor = if (dialBuffer.isNotEmpty()) NeonGreen.copy(alpha = 0.85f) else ElectricBlue.copy(alpha = 0.75f)
            Box(
                modifier = Modifier
                    .height(if (isLandscape) 40.dp else 36.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .border(BorderStroke(1.2.dp, pillBorderColor), RoundedCornerShape(20.dp))
                    .clickable { onQueueClick() }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (dialBuffer.isNotEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (queueCount > 0) {
                            Text(
                                text = "R: $queueCount",
                                color = ElectricBlue,
                                fontSize = headerFontSize,
                                fontWeight = FontWeight.Bold,
                                fontFamily = PoppinsFontFamily
                            )
                            Text(
                                text = "•",
                                color = SoftWhite.copy(alpha = 0.6f),
                                fontSize = headerFontSize,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "DIAL: ${dialBuffer.padStart(6, '0')}",
                            color = NeonGreen,
                            fontSize = headerFontSize,
                            fontWeight = FontWeight.Bold,
                            fontFamily = PoppinsFontFamily
                        )
                        if (dialSongPreview != null) {
                            Text(
                                text = "•",
                                color = SoftWhite.copy(alpha = 0.6f),
                                fontSize = headerFontSize,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = dialSongPreview.title,
                                color = SoftWhite,
                                fontSize = headerFontSize,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = PoppinsFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else if (queueCount > 0) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "R: $queueCount",
                            color = ElectricBlue,
                            fontSize = headerFontSize,
                            fontWeight = FontWeight.Bold,
                            fontFamily = PoppinsFontFamily
                        )
                        if (nextQueuedSong != null && !nextQueuedSong.reservedBy.isNullOrBlank()) {
                            Text(
                                text = "•",
                                color = SoftWhite.copy(alpha = 0.6f),
                                fontSize = headerFontSize,
                                fontWeight = FontWeight.Bold
                            )
                            val cleanNextSinger = nextQueuedSong.reservedBy.trim()
                            val formattedNextSinger = if (cleanNextSinger.startsWith("🎤 ")) cleanNextSinger.removePrefix("🎤 ") else cleanNextSinger
                            Text(
                                text = "Next: $formattedNextSinger 🎤",
                                color = NeonGold,
                                fontSize = headerFontSize,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = PoppinsFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * TV D-Pad Focusable Circular Floating Action Button for Header Bar.
 * Scales up by 1.15x, turns vibrant Neon Cyan, and illuminates white when focused by remote control.
 */
@Composable
private fun TopHeaderCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    isLandscape: Boolean,
    tint: Color = NeonCyan,
    focusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    val currentBorder = if (isFocused) {
        BorderStroke(2.dp, if (tint == NeonGold) NeonGold else NeonCyan)
    } else {
        BorderStroke(1.2.dp, tint.copy(alpha = 0.65f))
    }

    val bgAlpha = if (isFocused) 0.95f else 0.65f

    Box(
        modifier = modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .graphicsLayer {
                scaleX = if (isFocused) 1.15f else 1.0f
                scaleY = if (isFocused) 1.15f else 1.0f
            }
            .size(if (isLandscape) 40.dp else 36.dp)
            .clip(CircleShape)
            .background(MidnightNavyButton.copy(alpha = bgAlpha))
            .border(currentBorder, CircleShape)
            .clickable(interactionSource = interactionSource, indication = null) { onClick() }
            .focusable(interactionSource = interactionSource),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (isFocused) Color.White else tint,
            modifier = Modifier.size(if (isLandscape) 24.dp else 20.dp)
        )
    }
}

private data class SettingsTutorialInfo(
    val title: String,
    val icon: ImageVector,
    val accentColor: Color,
    val description: String,
    val tips: List<String> = emptyList()
)

@Composable
private fun SettingsTutorialDialog(
    info: SettingsTutorialInfo,
    onDismissRequest: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        containerColor = KaraokeSurfaceVariant,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth(0.92f)
            .border(1.5.dp, info.accentColor.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
            .shadow(16.dp, RoundedCornerShape(18.dp), spotColor = info.accentColor),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(info.accentColor.copy(alpha = 0.2f))
                        .border(1.dp, info.accentColor, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = info.icon,
                        contentDescription = null,
                        tint = info.accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = info.title,
                    color = TextWhite,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = info.description,
                    color = TextWhite.copy(alpha = 0.9f),
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
                if (info.tips.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "HOW IT WORKS & TIPS:",
                        color = info.accentColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                    info.tips.forEach { tip ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = "•",
                                color = info.accentColor,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = tip,
                                color = TextWhite.copy(alpha = 0.85f),
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismissRequest
            ) {
                Text(
                    text = "GOT IT",
                    color = NeonCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    )
}

/**
 * Karaoke Settings & Audio Configuration Dialog
 * Super-compact centralized hub with dedicated [ℹ️] tutorial & help buttons on every card.
 */
@Composable
private fun KaraokeSettingsDialog(
    activeSoundFont: SoundFontInfo,
    onOpenSoundFontBankList: () -> Unit,
    onRescanSoundFonts: () -> Unit = {},
    lrcLabel: String,
    hasLyrics: Boolean,
    lyricsSource: LyricsSource,
    lyricCount: Int,
    onOpenLrcPicker: () -> Unit,
    onOpenLyricsDialog: () -> Unit,
    lyricSettings: LyricSettings = LyricSettings(),
    lyricFontFamily: FontFamily = PoppinsFontFamily,
    onOpenHighlightColorDialog: () -> Unit = {},
    onOpenOutlineThicknessDialog: () -> Unit = {},
    onOpenFontSizeDialog: () -> Unit = {},
    onOpenFontSelectionDialog: () -> Unit = {},
    isMicEnabled: Boolean = false,
    micVolume: Float = 1.0f,
    echoLevel: Float = 0.40f,
    vocalPreset: VocalReverbPreset = VocalReverbPreset.CLASSIC_VIDEOKE,
    onVocalPresetChange: (VocalReverbPreset) -> Unit = {},
    isNoiseGateEnabled: Boolean = true,
    onNoiseGateToggle: (Boolean) -> Unit = {},
    isTonePresenceEnabled: Boolean = true,
    onTonePresenceToggle: (Boolean) -> Unit = {},
    micPeakLevel: Float = 0f,
    micLevelFlow: StateFlow<Float>? = null,
    isPitchGuideEnabled: Boolean = false,
    onTogglePitchGuide: (Boolean) -> Unit = {},
    onToggleMic: (Boolean) -> Unit = {},
    onMicVolumeChange: (Float) -> Unit = {},
    onEchoLevelChange: (Float) -> Unit = {},
    melodyGuideMode: MelodyGuideMode = MelodyGuideMode.OFF,
    customMelodyVolume: Float = 0.35f,
    accompanimentVolume: Float = 1.0f,
    onMelodyGuideModeChange: (MelodyGuideMode) -> Unit = {},
    onCustomMelodyVolumeChange: (Float) -> Unit = {},
    onCustomMelodyVolumeChangeFinished: (() -> Unit)? = null,
    onAccompanimentVolumeChange: (Float) -> Unit = {},
    scoringDifficulty: ScoringDifficulty = ScoringDifficulty.NORMAL,
    onScoringDifficultyChange: (ScoringDifficulty) -> Unit = {},
    onScanUsbStorage: () -> Unit = {},
    onExportSongbook: () -> Unit = {},
    isScanningUsb: Boolean = false,
    isExportingSongbook: Boolean = false,
    usbScanStatusText: String? = null,
    onSyncUserSongs: () -> Unit = {},
    is10FootStageModeEnabled: Boolean = true,
    onToggle10FootStageMode: (Boolean) -> Unit = {},
    concertFontScale: Float = 1.20f,
    onConcertFontScaleChange: (Float) -> Unit = {},
    bgvDimmerLevel: Float = 0.40f,
    onBgvDimmerLevelChange: (Float) -> Unit = {},
    isLyricScrimEnabled: Boolean = false,
    onToggleLyricScrim: (Boolean) -> Unit = {},
    onOpenLeaderboard: () -> Unit = {},
    adminPassword: String = "BosSingAdmin",
    onAdminPasswordChange: (String) -> Unit = {},
    synthEngineType: SynthesizerEngineType = SynthesizerEngineType.BASSMIDI_HD,
    onSynthEngineChange: (SynthesizerEngineType) -> Unit = {},
    bassMidiGain: Float = 1.45f,
    onBassMidiGainChange: (Float) -> Unit = {},
    rustTelemetry: RustAudioTelemetry = RustAudioTelemetry(),
    onRustMaxPolyphonyChange: (Int) -> Unit = {},
    onRustBufferProfileChange: (RustAudioBufferProfile) -> Unit = {},
    onRustSampleRateChange: (Int) -> Unit = {},
    onRustAudioPanic: () -> Unit = {},
    onDismissRequest: () -> Unit
) {
    var activeTutorial by remember { mutableStateOf<SettingsTutorialInfo?>(null) }

    if (activeTutorial != null) {
        SettingsTutorialDialog(
            info = activeTutorial!!,
            onDismissRequest = { activeTutorial = null }
        )
    }

    val soundFontTutorial = remember(activeSoundFont) {
        SettingsTutorialInfo(
            title = "MIDI SoundFont (.SF2)",
            icon = Icons.Filled.GraphicEq,
            accentColor = NeonPurple,
            description = "SoundFonts contain the digital instrument samples (pianos, drums, guitars, synths, strings) used by the MIDI synthesizer to render songs in studio-quality sound.",
            tips = listOf(
                "Current Active: ${activeSoundFont.name} (${activeSoundFont.sizeFormatted}).",
                "Place custom .sf2 soundfont files in /sdcard/BosSing/SoundFonts/.",
                "Tap 'Choose SoundFonts' anytime to switch between soundbanks."
            )
        )
    }

    val lrcTutorial = remember(lyricsSource, lyricCount, lrcLabel) {
        val lrcStatus = when (lyricsSource) {
            LyricsSource.EMBEDDED_MIDI -> "Embedded MIDI Lyrics ($lyricCount lines)"
            LyricsSource.EXTERNAL_LRC -> "External .LRC Loaded ($lyricCount lines)"
            LyricsSource.NONE -> "No Lyrics Loaded"
        }
        SettingsTutorialInfo(
            title = "Synchronized Lyrics (.LRC)",
            icon = Icons.Filled.Lyrics,
            accentColor = NeonPink,
            description = "Synchronized .lrc files provide line-by-line and syllable-level rolling lyrics on stage for songs without embedded MIDI lyrics.",
            tips = listOf(
                "Status: $lrcLabel • $lrcStatus.",
                "Tap 'Load .LRC' to manually pick a lyric file from storage.",
                "Tap 'Sync & Adjust' to tweak vocal timing offset (+/- ms) so words light up in sync.",
                "Lyrics files matching the song title are automatically loaded."
            )
        )
    }

    val lyricsDisplayTutorial = remember(lyricSettings, bgvDimmerLevel, is10FootStageModeEnabled) {
        SettingsTutorialInfo(
            title = "Display, BGV & Lyrics Settings",
            icon = Icons.Filled.Tv,
            accentColor = NeonCyan,
            description = "Personalize TV display scale, video background contrast dimming, and lyric styling for maximum visual pop.",
            tips = listOf(
                "Video Background Dimmer: Currently at ${(bgvDimmerLevel * 100).toInt()}%. Dims bright video scenes so lyrics pop with 100% legibility.",
                "10-Foot Concert Stage: " + (if (is10FootStageModeEnabled) "Active (HUD auto-hides after 4s for full-screen TV)" else "OFF (HUD controls pinned)") + ".",
                "Highlight Color: Pick from 20 presets or enter a custom hex color (Current: ${lyricSettings.highlightColorHex}).",
                "Outline & Font: Thickness ${lyricSettings.outlineThickness}px • Font: ${lyricSettings.fontDisplayName}."
            )
        )
    }

    val micTutorial = remember(isMicEnabled, micVolume, echoLevel) {
        SettingsTutorialInfo(
            title = "Karaoke Microphone & Echo",
            icon = Icons.Filled.Mic,
            accentColor = Color(0xFF00E676),
            description = "Real-time vocal monitoring engine with digital reverb echo effect and vocal pitch guidance.",
            tips = listOf(
                "Status: " + (if (isMicEnabled) "Mic Live (Vol ${(micVolume * 100).toInt()}%, Echo ${(echoLevel * 100).toInt()}%)" else "Microphone Muted / OFF") + ".",
                "Connect external speakers, headphones, or a karaoke microphone before enabling to prevent audio feedback.",
                "Adjust Mic Volume and Echo Reverb to achieve a live concert singing experience.",
                "Enable 'Live Pitch Guide Ribbon' to view vocal pitch notes in real time."
            )
        )
    }

    val currentContext = LocalContext.current
    val usbDrives by produceState<List<com.example.midikaraokeplayer.library.UsbStorageScanner.UsbDriveInfo>>(
        initialValue = emptyList(),
        currentContext
    ) {
        value = com.example.midikaraokeplayer.library.UsbStorageScanner.findRemovableUsbDrivesAsync(currentContext)
    }
    val usbTutorial = remember(usbDrives) {
        val usbDetail = if (usbDrives.isNotEmpty()) {
            "Found ${usbDrives.size} drive(s): ${usbDrives.first().label} (${usbDrives.first().freeSpaceFormatted} free)"
        } else {
            "No External USB Drive Connected"
        }
        SettingsTutorialInfo(
            title = "USB Storage & Songbook Sync",
            icon = Icons.Filled.FolderOpen,
            accentColor = NeonGreen,
            description = "Import songs directly from USB thumb drives and generate printable songbook catalogs for singer requests.",
            tips = listOf(
                "Status: $usbDetail.",
                "Plug any USB OTG flash drive containing .mid, .kar, or .mp4 files.",
                "Tap 'Scan USB Storage' to auto-import songs into the catalog with assigned 6-digit numbers.",
                "Tap 'Export Songbook' to generate printable HTML and plain text catalogs saved to /sdcard/BosSing/Songbook/."
            )
        )
    }

    val scoringTutorial = remember(scoringDifficulty) {
        SettingsTutorialInfo(
            title = "Karaoke Scoring System",
            icon = Icons.Filled.EmojiEvents,
            accentColor = Color(0xFFFFD700),
            description = "Tunes the BosSing real-time pitch detection engine and party scoring difficulty.",
            tips = listOf(
                "🟢 Easy: Forgiving pitch window (±2.0 semitones). High scores (85-100) — great for parties and kids.",
                "🔵 Normal: Standard arcade balance (±1.25 semitones) — balanced commercial scoring.",
                "🔴 Hard: Strict studio vocal accuracy (±0.65 semitones) — pro singing competition."
            )
        )
    }

    var selectedTabIndex by remember { mutableIntStateOf(0) } // 0: Audio & Mic, 1: Lyrics, 2: System & USB
    var focusedTabIndex by remember { mutableStateOf<Int?>(0) }
    val tabFocusRequesters = remember { List(3) { FocusRequester() } }
    val tab0FirstFocusRequester = remember { FocusRequester() }
    val tab1FirstFocusRequester = remember { FocusRequester() }
    val tab2FirstFocusRequester = remember { FocusRequester() }
    val doneFocusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(Unit) {
        delay(120L)
        try {
            tabFocusRequesters[selectedTabIndex].requestFocus()
        } catch (_: Exception) {}
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        containerColor = KaraokeSurfaceVariant,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth(0.95f)
            .border(1.5.dp, KaraokeBorderNeon, RoundedCornerShape(20.dp))
            .shadow(16.dp, RoundedCornerShape(20.dp), spotColor = NeonCyan),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(NeonCyan.copy(alpha = 0.2f))
                            .border(1.dp, NeonCyan, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = null,
                            tint = NeonCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = "SETTINGS & AUDIO",
                        color = TextWhite,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                }

                // Header Info Button - Contextual to active tab
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(NeonCyan.copy(alpha = 0.15f))
                        .clickable {
                            activeTutorial = when (selectedTabIndex) {
                                0 -> micTutorial
                                1 -> lyricsDisplayTutorial
                                else -> scoringTutorial
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = "Help & Tutorial",
                        tint = NeonCyan,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Clean Segmented 3-Tab Pill Bar (with Full Android TV & USB Keyboard D-Pad Focus Highlighting)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.35f))
                        .padding(3.dp)
                ) {
                    val tabs = listOf("🎙️ Audio & Mic", "📺 Display & Lyrics", "🏆 System")
                    tabs.forEachIndexed { index, title ->
                        val isSelected = selectedTabIndex == index
                        val isTabFocused = focusedTabIndex == index

                        val tabBorderColor = when {
                            isTabFocused -> NeonGold
                            isSelected -> NeonCyan
                            else -> Color.Transparent
                        }
                        val tabBorderWidth = when {
                            isTabFocused -> 2.5.dp
                            isSelected -> 2.dp
                            else -> 0.dp
                        }
                        val tabBgColor = when {
                            isTabFocused && isSelected -> NeonCyan.copy(alpha = 0.50f)
                            isTabFocused -> Color.White.copy(alpha = 0.15f)
                            isSelected -> NeonCyan.copy(alpha = 0.35f)
                            else -> Color.Transparent
                        }
                        val tabTextColor = when {
                            isTabFocused -> Color.White
                            isSelected -> Color.White
                            else -> TextWhite.copy(alpha = 0.65f)
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(tabFocusRequesters[index])
                                .scale(if (isTabFocused) 1.05f else 1.0f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(tabBgColor)
                                .border(
                                    width = tabBorderWidth,
                                    color = tabBorderColor,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .onPreviewKeyEvent { keyEvent ->
                                    if (keyEvent.type == KeyEventType.KeyDown) {
                                        when (keyEvent.nativeKeyEvent.keyCode) {
                                            android.view.KeyEvent.KEYCODE_DPAD_LEFT -> {
                                                if (index > 0) {
                                                    selectedTabIndex = index - 1
                                                    focusedTabIndex = index - 1
                                                    try { tabFocusRequesters[index - 1].requestFocus() } catch (_: Exception) {}
                                                    return@onPreviewKeyEvent true
                                                }
                                            }
                                            android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                                if (index < tabs.size - 1) {
                                                    selectedTabIndex = index + 1
                                                    focusedTabIndex = index + 1
                                                    try { tabFocusRequesters[index + 1].requestFocus() } catch (_: Exception) {}
                                                    return@onPreviewKeyEvent true
                                                }
                                            }
                                            android.view.KeyEvent.KEYCODE_DPAD_DOWN -> {
                                                try {
                                                    when (selectedTabIndex) {
                                                        0 -> tab0FirstFocusRequester.requestFocus()
                                                        1 -> tab1FirstFocusRequester.requestFocus()
                                                        2 -> tab2FirstFocusRequester.requestFocus()
                                                    }
                                                } catch (_: Exception) {
                                                    if (!focusManager.moveFocus(FocusDirection.Down)) {
                                                        focusManager.moveFocus(FocusDirection.Next)
                                                    }
                                                }
                                                return@onPreviewKeyEvent true
                                            }
                                        }
                                    }
                                    false
                                }
                                .onFocusChanged { focusState ->
                                    val hasFocus = focusState.isFocused || focusState.hasFocus
                                    if (hasFocus) {
                                        focusedTabIndex = index
                                        selectedTabIndex = index
                                    } else if (focusedTabIndex == index) {
                                        focusedTabIndex = null
                                    }
                                }
                                .clickable {
                                    selectedTabIndex = index
                                    focusedTabIndex = index
                                    try { tabFocusRequesters[index].requestFocus() } catch (_: Exception) {}
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = title,
                                color = tabTextColor,
                                fontWeight = if (isSelected || isTabFocused) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Tab Content Panel (Compact, scroll-safe for all screen heights)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    when (selectedTabIndex) {
                        0 -> {
                            // TAB 0: Audio & Mic
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Audio Engine Card (BASSMIDI Default vs RustySynth Beta vs Sonivox)
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = Color.Black.copy(alpha = 0.25f)),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(
                                        0.5.dp,
                                        when (synthEngineType) {
                                            SynthesizerEngineType.BASSMIDI_HD -> NeonGold.copy(alpha = 0.5f)
                                            SynthesizerEngineType.RUSTYSYNTH_BETA -> VividNeonGreen.copy(alpha = 0.55f)
                                            SynthesizerEngineType.SONIVOX_NATIVE -> Color.White.copy(alpha = 0.08f)
                                        }
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.GraphicEq,
                                                    contentDescription = null,
                                                    tint = when (synthEngineType) {
                                                        SynthesizerEngineType.BASSMIDI_HD -> NeonGold
                                                        SynthesizerEngineType.RUSTYSYNTH_BETA -> VividNeonGreen
                                                        SynthesizerEngineType.SONIVOX_NATIVE -> NeonCyan
                                                    },
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Column {
                                                    Text(
                                                        text = "Audio Engine",
                                                        color = TextWhite,
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Text(
                                                        text = when (synthEngineType) {
                                                            SynthesizerEngineType.BASSMIDI_HD -> "BASSMIDI [Default] (High-Definition SoundFonts)"
                                                            SynthesizerEngineType.RUSTYSYNTH_BETA -> "RustySynth (Beta) (Rust SoundFont + PCM AudioTrack)"
                                                            SynthesizerEngineType.SONIVOX_NATIVE -> "Android Sonivox (<1% CPU, hardware-tuned for TV)"
                                                        },
                                                        color = when (synthEngineType) {
                                                            SynthesizerEngineType.BASSMIDI_HD -> NeonGold
                                                            SynthesizerEngineType.RUSTYSYNTH_BETA -> VividNeonGreen
                                                            SynthesizerEngineType.SONIVOX_NATIVE -> TextMuted
                                                        },
                                                        fontSize = 11.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            var isBassFocused by remember { mutableStateOf(false) }
                                            var isRustFocused by remember { mutableStateOf(false) }
                                            var isNativeFocused by remember { mutableStateOf(false) }

                                            OutlinedButton(
                                                onClick = { onSynthEngineChange(SynthesizerEngineType.BASSMIDI_HD) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .onFocusChanged { isBassFocused = it.isFocused },
                                                colors = ButtonDefaults.outlinedButtonColors(
                                                    containerColor = if (synthEngineType == SynthesizerEngineType.BASSMIDI_HD)
                                                        NeonGold.copy(alpha = 0.25f)
                                                    else if (isBassFocused)
                                                        NeonGold.copy(alpha = 0.15f)
                                                    else Color.Transparent,
                                                    contentColor = if (synthEngineType == SynthesizerEngineType.BASSMIDI_HD || isBassFocused)
                                                        Color.White
                                                    else TextMuted
                                                ),
                                                border = BorderStroke(
                                                    if (isBassFocused) 2.dp else if (synthEngineType == SynthesizerEngineType.BASSMIDI_HD) 1.5.dp else 1.dp,
                                                    if (isBassFocused) NeonCyan else if (synthEngineType == SynthesizerEngineType.BASSMIDI_HD) NeonGold else Color.White.copy(alpha = 0.15f)
                                                ),
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                                            ) {
                                                Text(
                                                    text = "🎛️ BASSMIDI",
                                                    fontSize = 11.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    fontWeight = if (synthEngineType == SynthesizerEngineType.BASSMIDI_HD) FontWeight.Bold else FontWeight.Normal
                                                )
                                            }

                                            OutlinedButton(
                                                onClick = { onSynthEngineChange(SynthesizerEngineType.RUSTYSYNTH_BETA) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .onFocusChanged { isRustFocused = it.isFocused },
                                                colors = ButtonDefaults.outlinedButtonColors(
                                                    containerColor = if (synthEngineType == SynthesizerEngineType.RUSTYSYNTH_BETA)
                                                        VividNeonGreen.copy(alpha = 0.22f)
                                                    else if (isRustFocused)
                                                        VividNeonGreen.copy(alpha = 0.14f)
                                                    else Color.Transparent,
                                                    contentColor = if (synthEngineType == SynthesizerEngineType.RUSTYSYNTH_BETA || isRustFocused)
                                                        Color.White
                                                    else TextMuted
                                                ),
                                                border = BorderStroke(
                                                    if (isRustFocused) 2.dp else if (synthEngineType == SynthesizerEngineType.RUSTYSYNTH_BETA) 1.5.dp else 1.dp,
                                                    if (isRustFocused) NeonGold else if (synthEngineType == SynthesizerEngineType.RUSTYSYNTH_BETA) VividNeonGreen else Color.White.copy(alpha = 0.15f)
                                                ),
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                                            ) {
                                                Text(
                                                    text = "🦀 RustySynth (Beta)",
                                                    fontSize = 11.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    fontWeight = if (synthEngineType == SynthesizerEngineType.RUSTYSYNTH_BETA) FontWeight.Bold else FontWeight.Normal
                                                )
                                            }

                                            OutlinedButton(
                                                onClick = { onSynthEngineChange(SynthesizerEngineType.SONIVOX_NATIVE) },
                                                modifier = Modifier
                                                    .weight(0.85f)
                                                    .onFocusChanged { isNativeFocused = it.isFocused },
                                                colors = ButtonDefaults.outlinedButtonColors(
                                                    containerColor = if (synthEngineType == SynthesizerEngineType.SONIVOX_NATIVE)
                                                        NeonCyan.copy(alpha = 0.25f)
                                                    else if (isNativeFocused)
                                                        NeonCyan.copy(alpha = 0.15f)
                                                    else Color.Transparent,
                                                    contentColor = if (synthEngineType == SynthesizerEngineType.SONIVOX_NATIVE || isNativeFocused)
                                                        Color.White
                                                    else TextMuted
                                                ),
                                                border = BorderStroke(
                                                    if (isNativeFocused) 2.dp else if (synthEngineType == SynthesizerEngineType.SONIVOX_NATIVE) 1.5.dp else 1.dp,
                                                    if (isNativeFocused) NeonGold else if (synthEngineType == SynthesizerEngineType.SONIVOX_NATIVE) NeonCyan else Color.White.copy(alpha = 0.15f)
                                                ),
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                                            ) {
                                                Text(
                                                    text = "🤖 Sonivox",
                                                    fontSize = 11.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    fontWeight = if (synthEngineType == SynthesizerEngineType.SONIVOX_NATIVE) FontWeight.Bold else FontWeight.Normal
                                                )
                                            }
                                        }

                                        // SoundFont Engine Output Gain / Boost Level Slider (Shows when BASSMIDI or RustySynth is active)
                                        if (synthEngineType == SynthesizerEngineType.BASSMIDI_HD || synthEngineType == SynthesizerEngineType.RUSTYSYNTH_BETA) {
                                            var isBassBoostSliderFocused by remember { mutableStateOf(false) }
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = 4.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "🔊 BASS Output Boost",
                                                        color = if (isBassBoostSliderFocused) NeonGold else NeonCyan,
                                                        fontSize = 11.5.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Text(
                                                        text = "${(bassMidiGain * 100).toInt()}%${if (bassMidiGain >= 2.0f) " (MAX)" else ""}",
                                                        color = if (bassMidiGain >= 2.0f) NeonCyan else Color.White,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                                Slider(
                                                    value = bassMidiGain,
                                                    onValueChange = { onBassMidiGainChange(it) },
                                                    valueRange = 0.80f..2.50f,
                                                    colors = SliderDefaults.colors(
                                                        thumbColor = if (isBassBoostSliderFocused) NeonGold else NeonCyan,
                                                        activeTrackColor = if (isBassBoostSliderFocused) NeonGold else NeonCyan,
                                                        inactiveTrackColor = Color.White.copy(alpha = 0.15f)
                                                    ),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(28.dp)
                                                        .onFocusChanged { isBassBoostSliderFocused = it.isFocused || it.hasFocus }
                                                        .onPreviewKeyEvent { keyEvent ->
                                                            if (keyEvent.type == KeyEventType.KeyDown) {
                                                                when (keyEvent.nativeKeyEvent.keyCode) {
                                                                    android.view.KeyEvent.KEYCODE_DPAD_LEFT -> {
                                                                        val next = (bassMidiGain - 0.10f).coerceIn(0.80f, 2.50f)
                                                                        onBassMidiGainChange(next)
                                                                        return@onPreviewKeyEvent true
                                                                    }
                                                                    android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                                                        val next = (bassMidiGain + 0.10f).coerceIn(0.80f, 2.50f)
                                                                        onBassMidiGainChange(next)
                                                                        return@onPreviewKeyEvent true
                                                                    }
                                                                }
                                                            }
                                                            false
                                                        }
                                                )
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = "80% (Soft)",
                                                        color = TextMuted,
                                                        fontSize = 9.5.sp
                                                    )
                                                    Text(
                                                        text = "145% (Match Sonivox)",
                                                        color = TextMuted,
                                                        fontSize = 9.5.sp
                                                    )
                                                    Text(
                                                        text = "250% (Max Power)",
                                                        color = NeonCyan,
                                                        fontSize = 9.5.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                        }

                                        if (synthEngineType == SynthesizerEngineType.RUSTYSYNTH_BETA) {
                                            val sfLabel = rustTelemetry.activeSoundFontName.ifBlank { activeSoundFont.name }
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(VividNeonGreen.copy(alpha = 0.10f))
                                                    .border(1.dp, VividNeonGreen.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = "Telemetry: SF $sfLabel • ${rustTelemetry.sampleRateHz} Hz • ${rustTelemetry.maxPolyphony} Voices • ${rustTelemetry.bufferProfile.displayName}",
                                                    color = VividNeonGreen,
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (rustTelemetry.isSoundFontLoading) {
                                                    Text(
                                                        text = "⏳ Loading SoundFont: ${rustTelemetry.loadingSoundFontName ?: "..."}",
                                                        color = NeonGold,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    LinearProgressIndicator(
                                                        color = NeonGold,
                                                        trackColor = Color.White.copy(alpha = 0.12f),
                                                        modifier = Modifier.fillMaxWidth().height(3.dp)
                                                    )
                                                }

                                                // Polyphony selector (32 / 64 / 128 / 256)
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text("Polyphony:", color = TextMuted, fontSize = 10.5.sp, modifier = Modifier.width(66.dp))
                                                    RustAudioBufferProfile.SUPPORTED_POLYPHONY_OPTIONS.forEach { voices ->
                                                        val selected = rustTelemetry.maxPolyphony == voices
                                                        OutlinedButton(
                                                            onClick = { onRustMaxPolyphonyChange(voices) },
                                                            modifier = Modifier.weight(1f),
                                                            colors = ButtonDefaults.outlinedButtonColors(
                                                                containerColor = if (selected) VividNeonGreen.copy(alpha = 0.25f) else Color.Transparent,
                                                                contentColor = if (selected) Color.White else TextMuted
                                                            ),
                                                            border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) VividNeonGreen else Color.White.copy(alpha = 0.15f)),
                                                            shape = RoundedCornerShape(6.dp),
                                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                                                        ) {
                                                            Text("${voices}v", fontSize = 10.5.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                                                        }
                                                    }
                                                }

                                                // Buffer Profile selector (LOW_LATENCY / BALANCED / TV_BOX_SAFE)
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text("Buffer:", color = TextMuted, fontSize = 10.5.sp, modifier = Modifier.width(66.dp))
                                                    RustAudioBufferProfile.entries.forEach { profile ->
                                                        val selected = rustTelemetry.bufferProfile == profile
                                                        OutlinedButton(
                                                            onClick = { onRustBufferProfileChange(profile) },
                                                            modifier = Modifier.weight(1f),
                                                            colors = ButtonDefaults.outlinedButtonColors(
                                                                containerColor = if (selected) NeonCyan.copy(alpha = 0.25f) else Color.Transparent,
                                                                contentColor = if (selected) Color.White else TextMuted
                                                            ),
                                                            border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) NeonCyan else Color.White.copy(alpha = 0.15f)),
                                                            shape = RoundedCornerShape(6.dp),
                                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                                                        ) {
                                                            Text(profile.shortLabel, fontSize = 9.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                                                        }
                                                    }
                                                }

                                                // Sample Rate selector (44100 Hz vs 48000 Hz) + Manual Audio Panic
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text("Rate:", color = TextMuted, fontSize = 10.5.sp, modifier = Modifier.width(66.dp))
                                                    RustAudioBufferProfile.SUPPORTED_SAMPLE_RATES.forEach { sr ->
                                                        val selected = rustTelemetry.sampleRateHz == sr
                                                        OutlinedButton(
                                                            onClick = { onRustSampleRateChange(sr) },
                                                            modifier = Modifier.weight(1f),
                                                            colors = ButtonDefaults.outlinedButtonColors(
                                                                containerColor = if (selected) NeonGold.copy(alpha = 0.22f) else Color.Transparent,
                                                                contentColor = if (selected) Color.White else TextMuted
                                                            ),
                                                            border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) NeonGold else Color.White.copy(alpha = 0.15f)),
                                                            shape = RoundedCornerShape(6.dp),
                                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                                                        ) {
                                                            Text("${sr / 1000.0}k", fontSize = 10.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                                                        }
                                                    }
                                                }

                                                OutlinedButton(
                                                    onClick = onRustAudioPanic,
                                                    modifier = Modifier.fillMaxWidth(),
                                                    colors = ButtonDefaults.outlinedButtonColors(
                                                        containerColor = NeonPink.copy(alpha = 0.16f),
                                                        contentColor = NeonPink
                                                    ),
                                                    border = BorderStroke(1.dp, NeonPink.copy(alpha = 0.6f)),
                                                    shape = RoundedCornerShape(8.dp),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                                ) {
                                                    Text(
                                                        text = "🔇 Audio Panic (Silence Stuck Notes)",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // SoundFont Tile
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = Color.Black.copy(alpha = 0.25f)),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.08f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.GraphicEq,
                                                contentDescription = null,
                                                tint = NeonPurple,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                                Text(
                                                    text = "SoundFont (.SF2)",
                                                    color = TextWhite,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${activeSoundFont.name} (${activeSoundFont.sizeFormatted})",
                                                    color = TextMuted,
                                                    fontSize = 11.5.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }

                                        var isChangeSfFocused by remember { mutableStateOf(false) }
                                        OutlinedButton(
                                            onClick = onOpenSoundFontBankList,
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = if (isChangeSfFocused) Color.White else NeonPurple,
                                                containerColor = if (isChangeSfFocused) NeonPurple.copy(alpha = 0.35f) else Color.Transparent
                                            ),
                                            border = BorderStroke(if (isChangeSfFocused) 2.5.dp else 1.dp, if (isChangeSfFocused) NeonGold else NeonPurple.copy(alpha = 0.5f)),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier
                                                .focusRequester(tab0FirstFocusRequester)
                                                .scale(if (isChangeSfFocused) 1.05f else 1.0f)
                                                .onFocusChanged { isChangeSfFocused = it.isFocused }
                                                .onPreviewKeyEvent { keyEvent ->
                                                    if (keyEvent.type == KeyEventType.KeyDown && keyEvent.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_DPAD_UP) {
                                                        try { tabFocusRequesters[selectedTabIndex].requestFocus() } catch (_: Exception) {}
                                                        return@onPreviewKeyEvent true
                                                    }
                                                    false
                                                },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp)
                                        ) {
                                            Text(text = "Change", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }

                                // Vocal & Pitch Engine Unified Card
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = Color.Black.copy(alpha = 0.25f)),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.08f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        // 1. Microphone Live Monitor Row
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Mic,
                                                    contentDescription = null,
                                                    tint = Color(0xFF00E676),
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Column(modifier = Modifier.weight(1f, fill = false)) {
                                                    Text(
                                                        text = "Microphone Live Monitor",
                                                        color = TextWhite,
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = if (isMicEnabled) "Vocal & Echo Engine Active" else "Muted / Inactive",
                                                        color = if (isMicEnabled) Color(0xFF00E676) else TextMuted,
                                                        fontSize = 11.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            var isMicSwitchFocused by remember { mutableStateOf(false) }
                                            Box(
                                                modifier = Modifier
                                                    .scale(if (isMicSwitchFocused) 1.1f else 1.0f)
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .border(
                                                        width = if (isMicSwitchFocused) 2.5.dp else 0.dp,
                                                        color = if (isMicSwitchFocused) NeonGold else Color.Transparent,
                                                        shape = RoundedCornerShape(16.dp)
                                                    )
                                                    .padding(2.dp)
                                            ) {
                                                Switch(
                                                    checked = isMicEnabled,
                                                    onCheckedChange = onToggleMic,
                                                    colors = SwitchDefaults.colors(
                                                        checkedThumbColor = if (isMicSwitchFocused) Color.White else Color(0xFF00E676),
                                                        checkedTrackColor = if (isMicSwitchFocused) Color(0xFF00E676) else Color(0xFF00E676).copy(alpha = 0.35f),
                                                        uncheckedThumbColor = if (isMicSwitchFocused) Color.White else Color.Gray,
                                                        uncheckedTrackColor = Color.DarkGray
                                                    ),
                                                    modifier = Modifier.onFocusChanged { isMicSwitchFocused = it.isFocused || it.hasFocus }
                                                )
                                            }
                                        }

                                        if (isMicEnabled) {
                                            Spacer(modifier = Modifier.height(2.dp))

                                            // Mic Volume Slider
                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(text = "Mic Volume", color = TextWhite.copy(alpha = 0.85f), fontSize = 12.sp)
                                                    Text(
                                                        text = "${(micVolume * 100).toInt()}%",
                                                        color = Color(0xFF00E676),
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                                var isMicVolumeFocused by remember { mutableStateOf(false) }
                                                Slider(
                                                    value = micVolume,
                                                    onValueChange = onMicVolumeChange,
                                                    valueRange = 0.0f..1.5f,
                                                    colors = SliderDefaults.colors(
                                                        thumbColor = if (isMicVolumeFocused) NeonGold else Color(0xFF00E676),
                                                        activeTrackColor = if (isMicVolumeFocused) NeonGold else Color(0xFF00E676),
                                                        inactiveTrackColor = Color.White.copy(alpha = 0.15f)
                                                    ),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(28.dp)
                                                        .onFocusChanged { isMicVolumeFocused = it.isFocused || it.hasFocus }
                                                )
                                            }

                                            // Echo Reverb Slider
                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(text = "Digital Echo Reverb", color = TextWhite.copy(alpha = 0.85f), fontSize = 12.sp)
                                                    Text(
                                                        text = "${(echoLevel * 100).toInt()}%",
                                                        color = NeonCyan,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                                var isEchoFocused by remember { mutableStateOf(false) }
                                                Slider(
                                                    value = echoLevel,
                                                    onValueChange = onEchoLevelChange,
                                                    valueRange = 0.0f..1.0f,
                                                    colors = SliderDefaults.colors(
                                                        thumbColor = if (isEchoFocused) NeonGold else NeonCyan,
                                                        activeTrackColor = if (isEchoFocused) NeonGold else NeonCyan,
                                                        inactiveTrackColor = Color.White.copy(alpha = 0.15f)
                                                    ),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(28.dp)
                                                        .onFocusChanged { isEchoFocused = it.isFocused || it.hasFocus }
                                                )
                                            }

                                            // Live Vocal VU Meter
                                            LiveVocalVuMeterRow(
                                                micLevelFlow = micLevelFlow,
                                                fallbackPeak = micPeakLevel
                                            )

                                            // Vocal Reverb Style Presets
                                            Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                                                Text(
                                                    text = "Vocal Reverb Style",
                                                    color = TextWhite.copy(alpha = 0.85f),
                                                    fontSize = 12.sp
                                                )
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    VocalReverbPreset.entries.forEach { p ->
                                                        val isSelected = vocalPreset == p
                                                        var isFocused by remember { mutableStateOf(false) }
                                                        val borderCol = if (isFocused) NeonGold else if (isSelected) NeonCyan else Color(0xFF283750)
                                                        val bgCol = if (isSelected) NeonCyan.copy(alpha = 0.25f) else Color(0xFF131A2C)
                                                        val textCol = if (isSelected) Color.White else TextMuted

                                                        Box(
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .clip(RoundedCornerShape(8.dp))
                                                                .background(bgCol)
                                                                .border(if (isFocused) 2.dp else 1.dp, borderCol, RoundedCornerShape(8.dp))
                                                                .clickable { onVocalPresetChange(p) }
                                                                .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
                                                                .padding(vertical = 6.dp),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Text(
                                                                text = p.displayName.substringBefore(" "),
                                                                color = textCol,
                                                                fontSize = 10.sp,
                                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                                textAlign = TextAlign.Center
                                                            )
                                                        }
                                                    }
                                                }
                                            }

                                            // Anti-Hum Noise Gate Switch
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(text = "Anti-Hum Noise Gate", color = TextWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                                    Text(text = "Mutes fan hum & feedback when idle", color = TextMuted, fontSize = 10.sp)
                                                }
                                                var isGateFocused by remember { mutableStateOf(false) }
                                                Switch(
                                                    checked = isNoiseGateEnabled,
                                                    onCheckedChange = onNoiseGateToggle,
                                                    colors = SwitchDefaults.colors(
                                                        checkedThumbColor = if (isGateFocused) Color.White else Color(0xFF00E676),
                                                        checkedTrackColor = Color(0xFF00E676).copy(alpha = 0.4f),
                                                        uncheckedThumbColor = Color.Gray,
                                                        uncheckedTrackColor = Color.DarkGray
                                                    ),
                                                    modifier = Modifier.scale(0.85f).onFocusChanged { isGateFocused = it.isFocused || it.hasFocus }
                                                )
                                            }

                                            // Vocal Clarity Shimmer Switch
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(text = "Vocal Clarity Shimmer", color = TextWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                                    Text(text = "High-presence boost for crisp vocal lyrics", color = TextMuted, fontSize = 10.sp)
                                                }
                                                var isShimmerFocused by remember { mutableStateOf(false) }
                                                Switch(
                                                    checked = isTonePresenceEnabled,
                                                    onCheckedChange = onTonePresenceToggle,
                                                    colors = SwitchDefaults.colors(
                                                        checkedThumbColor = if (isShimmerFocused) Color.White else NeonCyan,
                                                        checkedTrackColor = NeonCyan.copy(alpha = 0.4f),
                                                        uncheckedThumbColor = Color.Gray,
                                                        uncheckedTrackColor = Color.DarkGray
                                                    ),
                                                    modifier = Modifier.scale(0.85f).onFocusChanged { isShimmerFocused = it.isFocused || it.hasFocus }
                                                )
                                            }
                                        }

                                        // Subtle divider separating Mic & Pitch
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 2.dp)
                                                .height(0.5.dp)
                                                .background(Color.White.copy(alpha = 0.08f))
                                        )

                                        // 2. Live Pitch Guide Ribbon Row
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.MusicNote,
                                                    contentDescription = null,
                                                    tint = NeonCyan,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Column(modifier = Modifier.weight(1f, fill = false)) {
                                                    Text(
                                                        text = "Live Pitch Guide Ribbon",
                                                        color = TextWhite,
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = if (isPitchGuideEnabled) "Stage Pitch Guide Active" else "Off / Hidden",
                                                        color = if (isPitchGuideEnabled) NeonCyan else TextMuted,
                                                        fontSize = 11.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            var isPitchSwitchFocused by remember { mutableStateOf(false) }
                                            Box(
                                                modifier = Modifier
                                                    .scale(if (isPitchSwitchFocused) 1.1f else 1.0f)
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .border(
                                                        width = if (isPitchSwitchFocused) 2.5.dp else 0.dp,
                                                        color = if (isPitchSwitchFocused) NeonGold else Color.Transparent,
                                                        shape = RoundedCornerShape(16.dp)
                                                    )
                                                    .padding(2.dp)
                                            ) {
                                                Switch(
                                                    checked = isPitchGuideEnabled,
                                                    onCheckedChange = onTogglePitchGuide,
                                                    colors = SwitchDefaults.colors(
                                                        checkedThumbColor = if (isPitchSwitchFocused) Color.White else NeonCyan,
                                                        checkedTrackColor = if (isPitchSwitchFocused) NeonCyan else NeonCyan.copy(alpha = 0.35f),
                                                        uncheckedThumbColor = if (isPitchSwitchFocused) Color.White else Color.Gray,
                                                        uncheckedTrackColor = Color.DarkGray
                                                    ),
                                                    modifier = Modifier.onFocusChanged { isPitchSwitchFocused = it.isFocused || it.hasFocus }
                                                )
                                            }
                                        }
                                    }
                                }

                                // Phase 21 Option A: Instrument & Vocal Guide Mixer Card
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = Color.Black.copy(alpha = 0.25f)),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.08f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        // Header
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.GraphicEq,
                                                contentDescription = null,
                                                tint = NeonCyan,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "Instrument & Vocal Guide Mixer",
                                                    color = TextWhite,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = "Multi-level guide pitch, accompaniment & studio balance",
                                                    color = TextMuted,
                                                    fontSize = 11.sp
                                                )
                                            }
                                        }

                                        // 1. Multi-Level Melody Guide Mode Pill Bar
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = "Vocal Melody Guide Mode",
                                                color = TextWhite.copy(alpha = 0.85f),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium
                                            )

                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color.Black.copy(alpha = 0.35f))
                                                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(8.dp))
                                                    .padding(3.dp),
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                MelodyGuideMode.entries.forEach { mode ->
                                                    val isSelected = melodyGuideMode == mode
                                                    var isModeFocused by remember { mutableStateOf(false) }

                                                    val modeBorderColor = when {
                                                        isModeFocused -> NeonGold
                                                        isSelected -> when (mode) {
                                                            MelodyGuideMode.OFF -> Color.White.copy(alpha = 0.85f)
                                                            MelodyGuideMode.SOFT -> Color(0xFF29B6F6)
                                                            MelodyGuideMode.FULL -> Color(0xFF00E676)
                                                            MelodyGuideMode.AUTO -> Color(0xFFFFB300)
                                                        }
                                                        else -> Color.White.copy(alpha = 0.15f)
                                                    }

                                                    val modeBgColor = when {
                                                        isModeFocused -> NeonCyan.copy(alpha = 0.35f)
                                                        isSelected -> when (mode) {
                                                            MelodyGuideMode.OFF -> Color.White.copy(alpha = 0.20f)
                                                            MelodyGuideMode.SOFT -> Color(0xFF29B6F6).copy(alpha = 0.25f)
                                                            MelodyGuideMode.FULL -> Color(0xFF00E676).copy(alpha = 0.25f)
                                                            MelodyGuideMode.AUTO -> Color(0xFFFFB300).copy(alpha = 0.25f)
                                                        }
                                                        else -> Color(0xFF191E2E)
                                                    }

                                                    val modeTextColor = when {
                                                        isModeFocused -> Color.White
                                                        isSelected -> when (mode) {
                                                            MelodyGuideMode.OFF -> Color.White
                                                            MelodyGuideMode.SOFT -> Color(0xFF29B6F6)
                                                            MelodyGuideMode.FULL -> Color(0xFF00E676)
                                                            MelodyGuideMode.AUTO -> Color(0xFFFFB300)
                                                        }
                                                        else -> TextWhite.copy(alpha = 0.70f)
                                                    }

                                                    Box(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .scale(if (isModeFocused) 1.05f else 1.0f)
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .background(modeBgColor)
                                                            .border(
                                                                width = if (isModeFocused) 2.5.dp else if (isSelected) 1.5.dp else 1.dp,
                                                                color = modeBorderColor,
                                                                shape = RoundedCornerShape(6.dp)
                                                            )
                                                            .onFocusChanged { focusState ->
                                                                isModeFocused = focusState.isFocused || focusState.hasFocus
                                                            }
                                                            .clickable { onMelodyGuideModeChange(mode) }
                                                            .padding(vertical = 7.dp),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            text = mode.name,
                                                            color = modeTextColor,
                                                            fontWeight = if (isSelected || isModeFocused) FontWeight.Bold else FontWeight.SemiBold,
                                                            fontSize = 11.5.sp,
                                                            maxLines = 1
                                                        )
                                                    }
                                                }
                                            }

                                            // Description of the active mode
                                            Text(
                                                text = melodyGuideMode.description,
                                                color = when (melodyGuideMode) {
                                                    MelodyGuideMode.OFF -> TextMuted
                                                    MelodyGuideMode.SOFT -> Color(0xFF29B6F6)
                                                    MelodyGuideMode.FULL -> Color(0xFF00E676)
                                                    MelodyGuideMode.AUTO -> Color(0xFFFFB300)
                                                },
                                                fontSize = 10.5.sp,
                                                lineHeight = 13.sp
                                            )
                                        }

                                        // 2. Guide Volume Slider (When in SOFT or AUTO mode)
                                        if (melodyGuideMode == MelodyGuideMode.SOFT || melodyGuideMode == MelodyGuideMode.AUTO) {
                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "Soft Guide Volume",
                                                        color = TextWhite.copy(alpha = 0.85f),
                                                        fontSize = 12.sp
                                                    )
                                                    Text(
                                                        text = "${(customMelodyVolume * 100).toInt()}%",
                                                        color = Color(0xFF29B6F6),
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                                var isGuideSliderFocused by remember { mutableStateOf(false) }
                                                Slider(
                                                    value = customMelodyVolume,
                                                    onValueChange = onCustomMelodyVolumeChange,
                                                    onValueChangeFinished = onCustomMelodyVolumeChangeFinished,
                                                    valueRange = 0.10f..0.70f,
                                                    colors = SliderDefaults.colors(
                                                        thumbColor = if (isGuideSliderFocused) NeonGold else Color(0xFF29B6F6),
                                                        activeTrackColor = if (isGuideSliderFocused) NeonGold else Color(0xFF29B6F6),
                                                        inactiveTrackColor = Color.White.copy(alpha = 0.15f)
                                                    ),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(28.dp)
                                                        .onFocusChanged { isGuideSliderFocused = it.isFocused }
                                                        .onPreviewKeyEvent { keyEvent ->
                                                            if (keyEvent.type == KeyEventType.KeyDown) {
                                                                when (keyEvent.nativeKeyEvent.keyCode) {
                                                                    android.view.KeyEvent.KEYCODE_ENTER,
                                                                    android.view.KeyEvent.KEYCODE_NUMPAD_ENTER,
                                                                    android.view.KeyEvent.KEYCODE_DPAD_CENTER -> {
                                                                        try { doneFocusRequester.requestFocus() } catch (_: Exception) { onDismissRequest() }
                                                                        return@onPreviewKeyEvent true
                                                                    }
                                                                    android.view.KeyEvent.KEYCODE_ESCAPE,
                                                                    android.view.KeyEvent.KEYCODE_BACK -> {
                                                                        onDismissRequest()
                                                                        return@onPreviewKeyEvent true
                                                                    }
                                                                }
                                                            }
                                                            false
                                                        }
                                                )
                                            }
                                        }

                                        // 3. Master Accompaniment Volume Slider
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "Master Accompaniment Track",
                                                    color = TextWhite.copy(alpha = 0.85f),
                                                    fontSize = 12.sp
                                                )
                                                Text(
                                                    text = "${(accompanimentVolume * 100).toInt()}%",
                                                    color = Color(0xFF00E676),
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            var isMasterSliderFocused by remember { mutableStateOf(false) }
                                            Slider(
                                                value = accompanimentVolume,
                                                onValueChange = onAccompanimentVolumeChange,
                                                valueRange = 0.0f..1.0f,
                                                colors = SliderDefaults.colors(
                                                    thumbColor = if (isMasterSliderFocused) NeonGold else Color(0xFF00E676),
                                                    activeTrackColor = if (isMasterSliderFocused) NeonGold else Color(0xFF00E676),
                                                    inactiveTrackColor = Color.White.copy(alpha = 0.15f)
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(28.dp)
                                                    .onFocusChanged { isMasterSliderFocused = it.isFocused }
                                                    .onPreviewKeyEvent { keyEvent ->
                                                        if (keyEvent.type == KeyEventType.KeyDown) {
                                                            when (keyEvent.nativeKeyEvent.keyCode) {
                                                                android.view.KeyEvent.KEYCODE_ENTER,
                                                                android.view.KeyEvent.KEYCODE_NUMPAD_ENTER,
                                                                android.view.KeyEvent.KEYCODE_DPAD_CENTER -> {
                                                                    // Return / Enter pressed on USB keyboard: navigate smoothly to DONE button
                                                                    try { doneFocusRequester.requestFocus() } catch (_: Exception) { onDismissRequest() }
                                                                    return@onPreviewKeyEvent true
                                                                }
                                                                android.view.KeyEvent.KEYCODE_DPAD_DOWN -> {
                                                                    // Down arrow from master slider: navigate directly to DONE button
                                                                    try { doneFocusRequester.requestFocus() } catch (_: Exception) {}
                                                                    return@onPreviewKeyEvent true
                                                                }
                                                                android.view.KeyEvent.KEYCODE_DPAD_UP -> {
                                                                    focusManager.moveFocus(FocusDirection.Up)
                                                                    return@onPreviewKeyEvent true
                                                                }
                                                                android.view.KeyEvent.KEYCODE_ESCAPE,
                                                                android.view.KeyEvent.KEYCODE_BACK -> {
                                                                    onDismissRequest()
                                                                    return@onPreviewKeyEvent true
                                                                }
                                                            }
                                                        }
                                                        false
                                                    }
                                            )
                                        }

                                        // 4. Studio Vocal vs Music Balance Meter
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "Studio Live Balance",
                                                    color = TextWhite.copy(alpha = 0.75f),
                                                    fontSize = 11.sp
                                                )
                                                Text(
                                                    text = "Music ${(accompanimentVolume * 100).toInt()}% | Mic ${(micVolume * 100).toInt()}%",
                                                    color = NeonCyan,
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }

                                            // Dual-color progress bar
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(6.dp)
                                                    .clip(RoundedCornerShape(3.dp))
                                                    .background(Color.White.copy(alpha = 0.1f))
                                            ) {
                                                val musicWeight = accompanimentVolume.coerceIn(0.01f, 1.5f)
                                                val micWeight = if (isMicEnabled) micVolume.coerceIn(0.01f, 1.5f) else 0.01f
                                                Box(
                                                    modifier = Modifier
                                                        .weight(musicWeight)
                                                        .fillMaxHeight()
                                                        .background(Color(0xFF00E676))
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .weight(micWeight)
                                                        .fillMaxHeight()
                                                        .background(NeonCyan)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        1 -> {
                            // TAB 1: Lyrics Display & Sync
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Live Outlined Stage Preview Banner
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color.Black.copy(alpha = 0.50f))
                                        .border(0.5.dp, NeonCyan.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val dropShadow = Shadow(
                                        color = Color.Black.copy(alpha = 0.95f),
                                        offset = Offset(2f, 3f),
                                        blurRadius = 6f
                                    )
                                    val previewSize = (lyricSettings.fontSizePortrait.toFloat() * 0.70f).coerceIn(16f, 28f).sp
                                    val strokeWidthOuter = lyricSettings.outlineThickness
                                    val strokeWidthInner = strokeWidthOuter * 0.5f

                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "Sample Lyrics • Aa 123",
                                            color = Color.Black,
                                            fontSize = previewSize,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = lyricFontFamily,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = TextStyle(
                                                color = Color.Black,
                                                drawStyle = Stroke(width = strokeWidthOuter, join = StrokeJoin.Round),
                                                shadow = dropShadow
                                            )
                                        )
                                        Text(
                                            text = "Sample Lyrics • Aa 123",
                                            color = Color.White,
                                            fontSize = previewSize,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = lyricFontFamily,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = TextStyle(
                                                color = Color.White,
                                                drawStyle = Stroke(width = strokeWidthInner, join = StrokeJoin.Round)
                                            )
                                        )
                                        Text(
                                            text = "Sample Lyrics • Aa 123",
                                            color = lyricSettings.highlightColor,
                                            fontSize = previewSize,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = lyricFontFamily,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = TextStyle(
                                                color = lyricSettings.highlightColor,
                                                drawStyle = Fill,
                                                shadow = dropShadow
                                            )
                                        )
                                    }
                                }

                                // 4 Sleek Setting Tiles (2x2 Grid)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    MinimalistSettingTile(
                                        title = "Highlight Color",
                                        valueText = lyricSettings.highlightColorHex,
                                        indicatorColor = lyricSettings.highlightColor,
                                        modifier = Modifier
                                            .weight(1f)
                                            .focusRequester(tab1FirstFocusRequester)
                                            .onPreviewKeyEvent { keyEvent ->
                                                if (keyEvent.type == KeyEventType.KeyDown && keyEvent.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_DPAD_UP) {
                                                    try { tabFocusRequesters[selectedTabIndex].requestFocus() } catch (_: Exception) {}
                                                    return@onPreviewKeyEvent true
                                                }
                                                false
                                            },
                                        onClick = onOpenHighlightColorDialog
                                    )
                                    MinimalistSettingTile(
                                        title = "Outline Thickness",
                                        valueText = "${lyricSettings.outlineThickness} px",
                                        accentColor = Color(0xFFFFD54F),
                                        modifier = Modifier
                                            .weight(1f)
                                            .onPreviewKeyEvent { keyEvent ->
                                                if (keyEvent.type == KeyEventType.KeyDown && keyEvent.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_DPAD_UP) {
                                                    try { tabFocusRequesters[selectedTabIndex].requestFocus() } catch (_: Exception) {}
                                                    return@onPreviewKeyEvent true
                                                }
                                                false
                                            },
                                        onClick = onOpenOutlineThicknessDialog
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    MinimalistSettingTile(
                                        title = "Font Size",
                                        valueText = "P:${lyricSettings.fontSizePortrait} / L:${lyricSettings.fontSizeLandscape}",
                                        accentColor = NeonPink,
                                        modifier = Modifier.weight(1f),
                                        onClick = onOpenFontSizeDialog
                                    )
                                    MinimalistSettingTile(
                                        title = "Lyric Font",
                                        valueText = lyricSettings.fontDisplayName,
                                        accentColor = NeonGreen,
                                        modifier = Modifier.weight(1f),
                                        onClick = onOpenFontSelectionDialog
                                    )
                                }

                                // Synchronized Lyrics (.LRC) File Bar
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color.Black.copy(alpha = 0.25f))
                                        .border(0.5.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Synchronized .LRC",
                                            color = TextWhite,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = if (hasLyrics) "$lrcLabel • $lyricCount lines" else "No external .lrc loaded",
                                            color = TextMuted,
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        var isLoadFocused by remember { mutableStateOf(false) }
                                        var isSyncFocused by remember { mutableStateOf(false) }
                                        OutlinedButton(
                                            onClick = onOpenLrcPicker,
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = if (isLoadFocused) Color.White else NeonPink,
                                                containerColor = if (isLoadFocused) NeonPink.copy(alpha = 0.35f) else Color.Transparent
                                            ),
                                            border = BorderStroke(if (isLoadFocused) 2.dp else 1.dp, if (isLoadFocused) NeonGold else NeonPink.copy(alpha = 0.5f)),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier
                                                .scale(if (isLoadFocused) 1.05f else 1.0f)
                                                .onFocusChanged { isLoadFocused = it.isFocused },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text(text = "Load", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                        OutlinedButton(
                                            onClick = onOpenLyricsDialog,
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = if (isSyncFocused) Color.White else NeonCyan,
                                                containerColor = if (isSyncFocused) NeonCyan.copy(alpha = 0.35f) else Color.Transparent
                                            ),
                                            border = BorderStroke(if (isSyncFocused) 2.dp else 1.dp, if (isSyncFocused) NeonGold else NeonCyan.copy(alpha = 0.5f)),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier
                                                .scale(if (isSyncFocused) 1.05f else 1.0f)
                                                .onFocusChanged { isSyncFocused = it.isFocused },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text(text = "Sync", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }

                                // 📺 Dedicated Display & Video Background (BGV) Card (Tab 1)
                                DisplayAndVideoBackgroundCard(
                                    is10FootStageModeEnabled = is10FootStageModeEnabled,
                                    onToggle10FootStageMode = onToggle10FootStageMode,
                                    concertFontScale = concertFontScale,
                                    onConcertFontScaleChange = onConcertFontScaleChange,
                                    bgvDimmerLevel = bgvDimmerLevel,
                                    onBgvDimmerLevelChange = onBgvDimmerLevelChange,
                                    isLyricScrimEnabled = isLyricScrimEnabled,
                                    onToggleLyricScrim = onToggleLyricScrim
                                )
                            }
                        }

                        2 -> {
                            // TAB 2: System & Party
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // 📺 Dedicated Display & Video Background (BGV) Card (Tab 2)
                                DisplayAndVideoBackgroundCard(
                                    is10FootStageModeEnabled = is10FootStageModeEnabled,
                                    onToggle10FootStageMode = onToggle10FootStageMode,
                                    concertFontScale = concertFontScale,
                                    onConcertFontScaleChange = onConcertFontScaleChange,
                                    bgvDimmerLevel = bgvDimmerLevel,
                                    onBgvDimmerLevelChange = onBgvDimmerLevelChange,
                                    isLyricScrimEnabled = isLyricScrimEnabled,
                                    onToggleLyricScrim = onToggleLyricScrim
                                )

                                // Host Admin Password Card (Web Remote Security)
                                var showChangePassDialog by remember { mutableStateOf(false) }
                                var isPassVisible by remember { mutableStateOf(false) }

                                Card(
                                    colors = CardDefaults.cardColors(containerColor = Color.Black.copy(alpha = 0.25f)),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.08f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Lock,
                                                    contentDescription = null,
                                                    tint = NeonGold,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Column {
                                                    Text(
                                                        text = "Web Remote Host Admin Password",
                                                        color = TextWhite,
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Text(
                                                        text = if (isPassVisible) "Password: $adminPassword (tap to hide)" else "Password: •••••••• (tap to view)",
                                                        color = if (isPassVisible) NeonGold else TextMuted,
                                                        fontSize = 11.sp,
                                                        fontFamily = if (isPassVisible) FontFamily.Monospace else FontFamily.Default,
                                                        modifier = Modifier.clickable { isPassVisible = !isPassVisible }
                                                    )
                                                }
                                            }

                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                var isChangePassFocused by remember { mutableStateOf(false) }
                                                OutlinedButton(
                                                    onClick = { showChangePassDialog = true },
                                                    colors = ButtonDefaults.outlinedButtonColors(
                                                        contentColor = if (isChangePassFocused) Color.White else NeonGold,
                                                        containerColor = if (isChangePassFocused) NeonGold.copy(alpha = 0.35f) else Color.Transparent
                                                    ),
                                                    border = BorderStroke(
                                                        if (isChangePassFocused) 2.dp else 1.dp,
                                                        if (isChangePassFocused) Color.White else NeonGold.copy(alpha = 0.6f)
                                                    ),
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier
                                                        .scale(if (isChangePassFocused) 1.05f else 1.0f)
                                                        .onFocusChanged { isChangePassFocused = it.isFocused },
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                                ) {
                                                    Text(text = "Change ✏️", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                                }

                                                if (adminPassword != "BosSingAdmin") {
                                                    var isResetFocused by remember { mutableStateOf(false) }
                                                    OutlinedButton(
                                                        onClick = { onAdminPasswordChange("BosSingAdmin") },
                                                        colors = ButtonDefaults.outlinedButtonColors(
                                                            contentColor = if (isResetFocused) Color.White else SoftWhite,
                                                            containerColor = if (isResetFocused) Color.White.copy(alpha = 0.2f) else Color.Transparent
                                                        ),
                                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                                                        shape = RoundedCornerShape(8.dp),
                                                        modifier = Modifier
                                                            .scale(if (isResetFocused) 1.05f else 1.0f)
                                                            .onFocusChanged { isResetFocused = it.isFocused },
                                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                                    ) {
                                                        Text(text = "Reset ↺", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                if (showChangePassDialog) {
                                    var newPassInput by remember { mutableStateOf(adminPassword) }
                                    var passErrorMsg by remember { mutableStateOf("") }
                                    val inputFocusRequester = remember { FocusRequester() }

                                    LaunchedEffect(Unit) {
                                        delay(150)
                                        try { inputFocusRequester.requestFocus() } catch (_: Exception) {}
                                    }

                                    AlertDialog(
                                        onDismissRequest = { showChangePassDialog = false },
                                        containerColor = KaraokeSurfaceVariant,
                                        shape = RoundedCornerShape(18.dp),
                                        modifier = Modifier
                                            .widthIn(max = 380.dp)
                                            .border(1.5.dp, NeonGold, RoundedCornerShape(18.dp)),
                                        title = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(Icons.Filled.Lock, contentDescription = null, tint = NeonGold, modifier = Modifier.size(22.dp))
                                                Text(
                                                    text = "Change Host Admin Password",
                                                    color = NeonGold,
                                                    fontSize = 16.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        },
                                        text = {
                                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                                Text(
                                                    text = "Set a new password for full web remote host access (Master Volume, Clear Queue, Skip, Stop):",
                                                    color = SoftWhite.copy(alpha = 0.8f),
                                                    fontSize = 12.sp,
                                                    lineHeight = 16.sp
                                                )

                                                OutlinedTextField(
                                                    value = newPassInput,
                                                    onValueChange = {
                                                        newPassInput = it
                                                        passErrorMsg = ""
                                                    },
                                                    label = { Text("Host Password", color = CoolGray) },
                                                    singleLine = true,
                                                    colors = OutlinedTextFieldDefaults.colors(
                                                        focusedTextColor = Color.White,
                                                        unfocusedTextColor = Color.White,
                                                        focusedBorderColor = NeonGold,
                                                        unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                                                        cursorColor = NeonGold
                                                    ),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .focusRequester(inputFocusRequester)
                                                )

                                                if (passErrorMsg.isNotEmpty()) {
                                                    Text(
                                                        text = passErrorMsg,
                                                        color = NeonPink,
                                                        fontSize = 11.5.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }

                                                Text(
                                                    text = "Default password: BosSingAdmin",
                                                    color = TextMuted,
                                                    fontSize = 11.sp
                                                )
                                            }
                                        },
                                        confirmButton = {
                                            Button(
                                                onClick = {
                                                    val trimmed = newPassInput.trim()
                                                    if (trimmed.length < 4) {
                                                        passErrorMsg = "Password must be at least 4 characters"
                                                    } else {
                                                        onAdminPasswordChange(trimmed)
                                                        showChangePassDialog = false
                                                    }
                                                },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = NeonGold,
                                                    contentColor = Color.Black
                                                ),
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text("SAVE", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                            }
                                        },
                                        dismissButton = {
                                            OutlinedButton(
                                                onClick = { showChangePassDialog = false },
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = SoftWhite),
                                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text("CANCEL", fontSize = 13.sp)
                                            }
                                        }
                                    )
                                }

                                // Scoring Difficulty Card
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = Color.Black.copy(alpha = 0.25f)),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.08f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.EmojiEvents,
                                                contentDescription = null,
                                                tint = Color(0xFFFFD700),
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = "Scoring Difficulty",
                                                color = TextWhite,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }

                                        // 3-Segment Difficulty Row (with TV Focus Glow)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            ScoringDifficulty.entries.forEach { diff ->
                                                val isSelected = diff == scoringDifficulty
                                                var isDiffFocused by remember { mutableStateOf(false) }
                                                val diffColor = when (diff) {
                                                    ScoringDifficulty.EASY -> NeonGreen
                                                    ScoringDifficulty.NORMAL -> NeonCyan
                                                    ScoringDifficulty.HARD -> NeonPink
                                                }
                                                val diffBorderColor = when {
                                                    isDiffFocused -> NeonGold
                                                    isSelected -> diffColor
                                                    else -> Color.White.copy(alpha = 0.12f)
                                                }
                                                val diffBorderWidth = if (isDiffFocused) 2.5.dp else if (isSelected) 1.5.dp else 0.5.dp
                                                val diffBgColor = when {
                                                    isDiffFocused -> diffColor.copy(alpha = 0.40f)
                                                    isSelected -> diffColor.copy(alpha = 0.22f)
                                                    else -> Color.White.copy(alpha = 0.05f)
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(34.dp)
                                                        .then(
                                                            if (diff == ScoringDifficulty.EASY) Modifier.focusRequester(tab2FirstFocusRequester)
                                                            else Modifier
                                                        )
                                                        .scale(if (isDiffFocused) 1.05f else 1.0f)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(diffBgColor)
                                                        .border(
                                                            width = diffBorderWidth,
                                                            color = diffBorderColor,
                                                            shape = RoundedCornerShape(8.dp)
                                                        )
                                                        .onPreviewKeyEvent { keyEvent ->
                                                            if (keyEvent.type == KeyEventType.KeyDown && keyEvent.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_DPAD_UP) {
                                                                try { tabFocusRequesters[selectedTabIndex].requestFocus() } catch (_: Exception) {}
                                                                return@onPreviewKeyEvent true
                                                            }
                                                            false
                                                        }
                                                        .onFocusChanged { isDiffFocused = it.isFocused || it.hasFocus }
                                                        .clickable { onScoringDifficultyChange(diff) },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = when (diff) {
                                                            ScoringDifficulty.EASY -> "🟢 "
                                                            ScoringDifficulty.NORMAL -> "🔵 "
                                                            ScoringDifficulty.HARD -> "🔴 "
                                                        } + diff.displayName,
                                                        color = if (isDiffFocused) Color.White else if (isSelected) diffColor else TextWhite.copy(alpha = 0.8f),
                                                        fontSize = 12.sp,
                                                        fontWeight = if (isSelected || isDiffFocused) FontWeight.Bold else FontWeight.Medium
                                                    )
                                                }
                                            }
                                        }

                                        Text(
                                            text = scoringDifficulty.description,
                                            color = CoolGray,
                                            fontSize = 11.sp
                                        )
                                    }
                                }

                                // Phase 20: User Songs Folder (/sdcard/BosSing/Songs) Card
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = Color.Black.copy(alpha = 0.25f)),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.08f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.FolderOpen,
                                                contentDescription = null,
                                                tint = NeonCyan,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Column {
                                                Text(
                                                    text = "User Songs Folder",
                                                    color = TextWhite,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = "Drop .mid, .kar, .mp4 files into /sdcard/BosSing/Songs/",
                                                    color = TextMuted,
                                                    fontSize = 11.sp
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            var isSyncUserBtnFocused by remember { mutableStateOf(false) }
                                            OutlinedButton(
                                                onClick = onSyncUserSongs,
                                                colors = ButtonDefaults.outlinedButtonColors(
                                                    contentColor = if (isSyncUserBtnFocused) Color.White else NeonCyan,
                                                    containerColor = if (isSyncUserBtnFocused) NeonCyan.copy(alpha = 0.35f) else Color.Transparent
                                                ),
                                                border = BorderStroke(if (isSyncUserBtnFocused) 2.dp else 1.dp, if (isSyncUserBtnFocused) NeonGold else NeonCyan.copy(alpha = 0.5f)),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .scale(if (isSyncUserBtnFocused) 1.04f else 1.0f)
                                                    .onFocusChanged { isSyncUserBtnFocused = it.isFocused },
                                                contentPadding = PaddingValues(vertical = 8.dp)
                                            ) {
                                                Text(text = "🔄 Sync User Songs", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }

                                // USB Storage & Catalogs Card
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = Color.Black.copy(alpha = 0.25f)),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.08f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.FolderOpen,
                                                contentDescription = null,
                                                tint = NeonGreen,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Column {
                                                Text(
                                                    text = "USB Storage & Catalogs",
                                                    color = TextWhite,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = if (usbDrives.isNotEmpty()) "Connected: ${usbDrives.first().label}" else "No USB OTG drive connected",
                                                    color = TextMuted,
                                                    fontSize = 11.sp
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            var isScanUsbFocused by remember { mutableStateOf(false) }
                                            var isExportFocused by remember { mutableStateOf(false) }
                                            OutlinedButton(
                                                onClick = onScanUsbStorage,
                                                enabled = !isScanningUsb && !isExportingSongbook,
                                                colors = ButtonDefaults.outlinedButtonColors(
                                                    contentColor = if (isScanUsbFocused) Color.White else NeonGreen,
                                                    containerColor = if (isScanUsbFocused) NeonGreen.copy(alpha = 0.35f) else Color.Transparent
                                                ),
                                                border = BorderStroke(if (isScanUsbFocused) 2.dp else 1.dp, if (isScanUsbFocused) NeonGold else NeonGreen.copy(alpha = 0.5f)),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .scale(if (isScanUsbFocused) 1.04f else 1.0f)
                                                    .onFocusChanged { isScanUsbFocused = it.isFocused },
                                                contentPadding = PaddingValues(vertical = 8.dp)
                                            ) {
                                                Text(
                                                    text = if (isScanningUsb) "⏳ Scanning..." else "🔍 Scan USB",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                            OutlinedButton(
                                                onClick = onExportSongbook,
                                                enabled = !isScanningUsb && !isExportingSongbook,
                                                colors = ButtonDefaults.outlinedButtonColors(
                                                    contentColor = if (isExportFocused) Color.White else NeonCyan,
                                                    containerColor = if (isExportFocused) NeonCyan.copy(alpha = 0.35f) else Color.Transparent
                                                ),
                                                border = BorderStroke(if (isExportFocused) 2.dp else 1.dp, if (isExportFocused) NeonGold else NeonCyan.copy(alpha = 0.5f)),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .scale(if (isExportFocused) 1.04f else 1.0f)
                                                    .onFocusChanged { isExportFocused = it.isFocused },
                                                contentPadding = PaddingValues(vertical = 8.dp)
                                            ) {
                                                Text(
                                                    text = if (isExportingSongbook) "⏳ Exporting..." else "📖 Export Book",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                        if (isScanningUsb || isExportingSongbook) {
                                            androidx.compose.material3.LinearProgressIndicator(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(4.dp)
                                                    .clip(RoundedCornerShape(2.dp)),
                                                color = if (isScanningUsb) NeonGreen else NeonCyan,
                                                trackColor = Color(0xFF1A283B)
                                            )
                                        }
                                        if (!usbScanStatusText.isNullOrBlank()) {
                                            Text(
                                                text = usbScanStatusText,
                                                color = NeonCyan,
                                                fontSize = 11.sp,
                                                lineHeight = 14.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            var isDoneFocused by remember { mutableStateOf(false) }
            Button(
                onClick = onDismissRequest,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isDoneFocused) NeonCyan else Color(0xFF1E2640),
                    contentColor = if (isDoneFocused) Color.Black else NeonCyan
                ),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(if (isDoneFocused) 2.5.dp else 1.dp, if (isDoneFocused) NeonGold else NeonCyan),
                modifier = Modifier
                    .fillMaxWidth()
                    .scale(if (isDoneFocused) 1.03f else 1.0f)
                    .focusRequester(doneFocusRequester)
                    .onFocusChanged { isDoneFocused = it.isFocused }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onPress = { onDismissRequest() },
                            onTap = { onDismissRequest() }
                        )
                    }
                    .onPreviewKeyEvent { keyEvent ->
                        if (keyEvent.type == KeyEventType.KeyDown) {
                            when (keyEvent.nativeKeyEvent.keyCode) {
                                android.view.KeyEvent.KEYCODE_ENTER,
                                android.view.KeyEvent.KEYCODE_NUMPAD_ENTER,
                                android.view.KeyEvent.KEYCODE_DPAD_CENTER -> {
                                    onDismissRequest()
                                    return@onPreviewKeyEvent true
                                }
                                android.view.KeyEvent.KEYCODE_DPAD_UP -> {
                                    focusManager.moveFocus(FocusDirection.Up)
                                    return@onPreviewKeyEvent true
                                }
                            }
                        }
                        false
                    }
            ) {
                Text(
                    text = "DONE",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
            }
        }
    )
}

@Composable
private fun LiveVocalVuMeterRow(
    micLevelFlow: StateFlow<Float>?,
    fallbackPeak: Float = 0f
) {
    val currentPeak = if (micLevelFlow != null) micLevelFlow.collectAsState().value else fallbackPeak
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Live Vocal Level",
            color = TextWhite.copy(alpha = 0.85f),
            fontSize = 12.sp,
            modifier = Modifier.width(96.dp)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color(0xFF131A2C))
                .border(1.dp, Color(0xFF283750), RoundedCornerShape(4.dp))
        ) {
            val animatedLevel by animateFloatAsState(
                targetValue = currentPeak.coerceIn(0f, 1f),
                animationSpec = tween(durationMillis = 60),
                label = "micVuAnim"
            )
            val barColor = when {
                animatedLevel > 0.80f -> Color(0xFFFF1744)
                animatedLevel > 0.40f -> Color(0xFFFFD700)
                else -> Color(0xFF00E676)
            }
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(animatedLevel.coerceIn(0.01f, 1f))
                    .background(barColor)
            )
        }
        Text(
            text = "${(currentPeak * 100).toInt()}%",
            color = if (currentPeak > 0.05f) Color(0xFF00E676) else TextMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(36.dp),
            textAlign = TextAlign.End
        )
    }
}

@Composable
private fun DisplayAndVideoBackgroundCard(
    is10FootStageModeEnabled: Boolean,
    onToggle10FootStageMode: (Boolean) -> Unit,
    concertFontScale: Float,
    onConcertFontScaleChange: (Float) -> Unit,
    bgvDimmerLevel: Float,
    onBgvDimmerLevelChange: (Float) -> Unit,
    isLyricScrimEnabled: Boolean = false,
    onToggleLyricScrim: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.Black.copy(alpha = 0.35f)),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.45f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Header Banner
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(NeonCyan.copy(alpha = 0.20f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Tv,
                            contentDescription = "Display & Video",
                            tint = NeonCyan,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "📺 DISPLAY & VIDEO (BGV)",
                            color = TextWhite,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        )
                        Text(
                            text = "Background video dimmer & 10-foot TV stage",
                            color = CoolGray,
                            fontSize = 10.5.sp
                        )
                    }
                }

                // Quick Dimmer % Pill
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(NeonCyan.copy(alpha = 0.15f))
                        .border(0.5.dp, NeonCyan.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "Dim: ${(bgvDimmerLevel * 100).toInt()}%",
                        color = NeonCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // 1. Video Background Dimmer Slider
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Videocam,
                            contentDescription = null,
                            tint = NeonPink,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Video Background Dimmer",
                            color = TextWhite,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = when {
                            bgvDimmerLevel <= 0.05f -> "0% (Crisp Video)"
                            bgvDimmerLevel in 0.35f..0.45f -> "${(bgvDimmerLevel * 100).toInt()}% (Balanced)"
                            else -> "${(bgvDimmerLevel * 100).toInt()}% (Dark)"
                        },
                        color = if (bgvDimmerLevel in 0.35f..0.45f) NeonGold else NeonCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Text(
                    text = "Darkens bright background videos so lyrics pop with 100% legibility.",
                    color = TextMuted,
                    fontSize = 10.5.sp
                )

                Slider(
                    value = bgvDimmerLevel,
                    onValueChange = onBgvDimmerLevelChange,
                    valueRange = 0.0f..0.80f,
                    steps = 7,
                    colors = SliderDefaults.colors(
                        thumbColor = NeonCyan,
                        activeTrackColor = NeonCyan,
                        inactiveTrackColor = Color.White.copy(alpha = 0.15f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                )
            }

            // 2. 10-Foot Concert Stage (TV / Living Room) Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tv,
                        contentDescription = null,
                        tint = NeonGold,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = "10-Foot Concert Stage (TV)",
                            color = TextWhite,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (is10FootStageModeEnabled) "Auto-hides HUD after 4s for full-screen stage" else "HUD controls remain pinned on screen",
                            color = TextMuted,
                            fontSize = 10.5.sp
                        )
                    }
                }

                var isStageSwitchFocused by remember { mutableStateOf(false) }
                Switch(
                    checked = is10FootStageModeEnabled,
                    onCheckedChange = { onToggle10FootStageMode(it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = NeonGold,
                        uncheckedThumbColor = TextMuted,
                        uncheckedTrackColor = Color.White.copy(alpha = 0.1f)
                    ),
                    modifier = Modifier
                        .scale(if (isStageSwitchFocused) 1.1f else 1.0f)
                        .onFocusChanged { isStageSwitchFocused = it.isFocused }
                )
            }

            if (is10FootStageModeEnabled) {
                Text(
                    text = "Stage Lyrics Scale (55\"–85\" TV Teleprompter):",
                    color = CoolGray,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val fontScaleOptions = listOf(
                        1.00f to "100% Normal",
                        1.20f to "120% Concert",
                        1.35f to "135% Huge TV"
                    )
                    fontScaleOptions.forEach { (scale, label) ->
                        val isSelected = kotlin.math.abs(concertFontScale - scale) < 0.05f
                        var isScaleFocused by remember { mutableStateOf(false) }
                        val pillColor = if (scale > 1.25f) NeonPink else if (scale > 1.10f) NeonGold else NeonCyan
                        val pillBorderColor = when {
                            isScaleFocused -> NeonGold
                            isSelected -> pillColor
                            else -> Color.White.copy(alpha = 0.12f)
                        }
                        val pillBg = when {
                            isScaleFocused -> pillColor.copy(alpha = 0.45f)
                            isSelected -> pillColor.copy(alpha = 0.25f)
                            else -> Color.White.copy(alpha = 0.05f)
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(32.dp)
                                .scale(if (isScaleFocused) 1.05f else 1.0f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(pillBg)
                                .border(
                                    width = if (isScaleFocused) 2.5.dp else if (isSelected) 1.5.dp else 0.5.dp,
                                    color = pillBorderColor,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .onFocusChanged { isScaleFocused = it.isFocused || it.hasFocus }
                                .clickable { onConcertFontScaleChange(scale) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (isScaleFocused) Color.White else if (isSelected) pillColor else TextWhite.copy(alpha = 0.8f),
                                fontSize = 11.sp,
                                fontWeight = if (isSelected || isScaleFocused) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // 3. Lyric Contrast Scrim Band Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tv,
                        contentDescription = null,
                        tint = NeonCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = "Lyric Contrast Scrim Band",
                            color = TextWhite,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (isLyricScrimEnabled) "Soft gradient backing active behind lyrics" else "Off (100% pure video background, no dark band)",
                            color = TextMuted,
                            fontSize = 10.5.sp
                        )
                    }
                }

                var isScrimSwitchFocused by remember { mutableStateOf(false) }
                Switch(
                    checked = isLyricScrimEnabled,
                    onCheckedChange = { onToggleLyricScrim(it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = NeonCyan,
                        uncheckedThumbColor = TextMuted,
                        uncheckedTrackColor = Color.White.copy(alpha = 0.1f)
                    ),
                    modifier = Modifier
                        .scale(if (isScrimSwitchFocused) 1.1f else 1.0f)
                        .onFocusChanged { isScrimSwitchFocused = it.isFocused }
                )
            }
        }
    }
}

@Composable
private fun MinimalistSettingTile(
    title: String,
    valueText: String,
    modifier: Modifier = Modifier,
    indicatorColor: Color? = null,
    accentColor: Color = NeonCyan,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .scale(if (isFocused) 1.05f else 1.0f)
            .clip(RoundedCornerShape(10.dp))
            .background(if (isFocused) accentColor.copy(alpha = 0.35f) else Color.Black.copy(alpha = 0.25f))
            .border(
                width = if (isFocused) 2.5.dp else 0.5.dp,
                color = if (isFocused) NeonGold else Color.White.copy(alpha = 0.08f),
                shape = RoundedCornerShape(10.dp)
            )
            .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = title,
                color = if (isFocused) TextWhite else TextMuted,
                fontSize = 10.sp,
                fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (indicatorColor != null) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(indicatorColor)
                            .border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape)
                    )
                }
                Text(
                    text = valueText,
                    color = if (isFocused) Color.White else accentColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SettingsCategoryCard(
    title: String,
    icon: ImageVector,
    accentColor: Color,
    subtitle: String? = null,
    onInfoClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = KaraokeSurfaceDark
        ),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = title,
                        color = accentColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    )
                }
                if (onInfoClick != null) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.15f))
                            .clickable { onInfoClick() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = "Help & Tutorial",
                            tint = accentColor,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = TextMuted,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            content()
        }
    }
}

@Composable
private fun SettingsActionButton(
    label: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(accentColor.copy(alpha = 0.15f))
            .border(1.dp, accentColor.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

/**
 * TV D-Pad Focusable Chip Button.
 * Animates scale and reveals a vibrant glowing Neon Cyan border on D-pad navigation.
 */
@Composable
private fun TvFocusableChip(
    label: String,
    icon: ImageVector,
    accentColor: Color,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    val borderColor = if (isFocused) NeonCyan else if (isActive) accentColor.copy(alpha = 0.7f) else accentColor.copy(alpha = 0.35f)
    val backgroundColor = when {
        isFocused -> NeonCyan.copy(alpha = 0.28f)
        isActive -> accentColor.copy(alpha = 0.18f)
        else -> KaraokeSurfaceDark.copy(alpha = 0.6f)
    }
    val contentColor = if (isFocused) NeonCyan else if (isActive) accentColor else TextMuted

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = if (isFocused) 1.10f else 1.0f
                scaleY = if (isFocused) 1.10f else 1.0f
            }
            .clip(RoundedCornerShape(8.dp))
            .background(backgroundColor)
            .border(
                BorderStroke(if (isFocused) 2.dp else 1.dp, borderColor),
                RoundedCornerShape(8.dp)
            )
            .focusable(interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) { onClick() }
            .padding(horizontal = 9.dp, vertical = 5.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                color = contentColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

/**
 * SoundFont Bank Selection Dialog (.sf2 files from BosSing/ & BosSing/SoundFonts/)
 */
@Composable
private fun SoundFontSelectionDialog(
    availableSoundFonts: List<SoundFontInfo>,
    activeSoundFont: SoundFontInfo,
    secondarySoundFont: SoundFontInfo? = null,
    isLoadingSoundFont: Boolean = false,
    loadingSoundFontName: String? = null,
    onRescan: () -> Unit = {},
    onSelectSoundFont: (SoundFontInfo) -> Unit,
    onSelectSecondarySoundFont: (SoundFontInfo?) -> Unit = {},
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.GraphicEq,
                            contentDescription = null,
                            tint = NeonPurple,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "Select Active SoundFont Bank",
                            color = TextWhite,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.5.sp
                        )
                    }
                    OutlinedButton(
                        onClick = onRescan,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonCyan),
                        border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text("🔄 Rescan", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (isLoadingSoundFont) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "⏳ Loading SoundFont: ${loadingSoundFontName ?: "..."}",
                        color = VividNeonGreen,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    LinearProgressIndicator(
                        color = VividNeonGreen,
                        trackColor = Color.White.copy(alpha = 0.12f),
                        modifier = Modifier.fillMaxWidth().height(3.dp)
                    )
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (availableSoundFonts.isEmpty()) {
                    Text(
                        text = "No soundfont files found in BosSing/SoundFonts",
                        color = TextMuted,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 240.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(
                            items = availableSoundFonts,
                            key = { it.id },
                            contentType = { "soundfont" }
                        ) { sf ->
                            val isSelected = sf.id == activeSoundFont.id
                            val itemInteractionSource = remember { MutableInteractionSource() }
                            val isItemFocused by itemInteractionSource.collectIsFocusedAsState()

                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusable(interactionSource = itemInteractionSource)
                                    .clickable(
                                        interactionSource = itemInteractionSource,
                                        indication = null
                                    ) {
                                        onSelectSoundFont(sf)
                                    },
                                shape = RoundedCornerShape(8.dp),
                                border = when {
                                    isItemFocused -> BorderStroke(2.dp, NeonCyan)
                                    isSelected -> BorderStroke(1.5.dp, NeonPurple)
                                    else -> BorderStroke(0.5.dp, Color.DarkGray)
                                },
                                colors = CardDefaults.cardColors(
                                    containerColor = when {
                                        isItemFocused -> NeonCyan.copy(alpha = 0.25f)
                                        isSelected -> NeonPurple.copy(alpha = 0.18f)
                                        else -> KaraokeSurfaceDark
                                    }
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = isSelected,
                                        onClick = { onSelectSoundFont(sf) },
                                        colors = RadioButtonDefaults.colors(selectedColor = NeonCyan)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = sf.name,
                                        color = if (isSelected) NeonCyan else TextWhite,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (sf.sizeFormatted.isNotEmpty()) {
                                        Text(
                                            text = sf.sizeFormatted,
                                            color = TextMuted,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Normal
                                        )
                                    }
                                    if (isSelected) {
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = NeonCyan,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = NeonCyan, fontWeight = FontWeight.Bold)
            }
        },
        containerColor = KaraokeSurfaceVariant,
        shape = RoundedCornerShape(14.dp)
    )
}

/**
 * Playback Control Deck with Seek Scrubber and Controls
 */
@Composable
private fun PlaybackControlDeck(
    isPlaying: Boolean,
    onPlayPauseToggle: () -> Unit,
    progress: Float,
    onProgressChange: (Float) -> Unit,
    isMuted: Boolean,
    onMuteToggle: () -> Unit,
    onStop: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onOpenFilePicker: () -> Unit,
    currentTimeText: String,
    totalTimeText: String,
    playPauseFocusRequester: FocusRequester? = null
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(BorderStroke(1.dp, KaraokeBorderNeon.copy(alpha = 0.35f)), RoundedCornerShape(18.dp)),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = KaraokeSurfaceVariant.copy(alpha = 0.9f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            // Scrubber Slider with Android TV D-Pad Focus and Step Seeking
            val sliderInteractionSource = remember { MutableInteractionSource() }
            val isSliderFocused by sliderInteractionSource.collectIsFocusedAsState()

            val sliderScale by animateFloatAsState(
                targetValue = if (isSliderFocused) 1.02f else 1.0f,
                animationSpec = tween(150),
                label = "sliderScale"
            )

            val sliderBorderColor by animateColorAsState(
                targetValue = if (isSliderFocused) NeonCyan else Color.Transparent,
                animationSpec = tween(150),
                label = "sliderBorder"
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .scale(sliderScale)
                    .border(BorderStroke(1.5.dp, sliderBorderColor), RoundedCornerShape(12.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = currentTimeText,
                    color = if (isSliderFocused) NeonCyan else NeonCyan.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium
                )

                Slider(
                    value = progress,
                    onValueChange = onProgressChange,
                    interactionSource = sliderInteractionSource,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                        .onKeyEvent { keyEvent ->
                            if (keyEvent.type == KeyEventType.KeyDown) {
                                when (keyEvent.nativeKeyEvent.keyCode) {
                                    android.view.KeyEvent.KEYCODE_DPAD_LEFT -> {
                                        onProgressChange((progress - 0.05f).coerceIn(0f, 1f))
                                        true
                                    }
                                    android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                        onProgressChange((progress + 0.05f).coerceIn(0f, 1f))
                                        true
                                    }
                                    else -> false
                                }
                            } else false
                        },
                    colors = SliderDefaults.colors(
                        thumbColor = if (isSliderFocused) NeonCyan else NeonPink,
                        activeTrackColor = NeonCyan,
                        inactiveTrackColor = KaraokeBorderNeon.copy(alpha = 0.25f)
                    )
                )

                Text(
                    text = totalTimeText,
                    color = TextMuted,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            // Controls Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Folder / File Picker Button
                TvFocusableIconButton(
                    icon = Icons.Filled.FolderOpen,
                    contentDescription = "Open MIDI File",
                    onClick = onOpenFilePicker,
                    tint = NeonCyan
                )

                // Previous
                TvFocusableIconButton(
                    icon = Icons.Filled.SkipPrevious,
                    contentDescription = "Previous Song",
                    onClick = onPrevious
                )

                // Stop
                TvFocusableIconButton(
                    icon = Icons.Filled.Stop,
                    contentDescription = "Stop",
                    onClick = onStop
                )

                // Prominent Glowing Play/Pause Button with initial focus support
                PlayPauseNeonButton(
                    isPlaying = isPlaying,
                    onClick = onPlayPauseToggle,
                    focusRequester = playPauseFocusRequester
                )

                // Next
                TvFocusableIconButton(
                    icon = Icons.Filled.SkipNext,
                    contentDescription = "Next Song",
                    onClick = onNext
                )

                // Volume / Mute
                TvFocusableIconButton(
                    icon = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = if (isMuted) "Unmute" else "Mute",
                    onClick = onMuteToggle,
                    tint = if (isMuted) NeonPink else NeonCyan
                )
            }
        }
    }
}

/**
 * TV D-Pad Focusable Icon Button
 */
@Composable
private fun TvFocusableIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = TextWhite
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    val borderColor = if (isFocused) NeonCyan else Color.Transparent
    val containerColor = if (isFocused) NeonCyan.copy(alpha = 0.2f) else Color.Transparent

    IconButton(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = modifier
            .graphicsLayer {
                scaleX = if (isFocused) 1.2f else 1.0f
                scaleY = if (isFocused) 1.2f else 1.0f
            }
            .focusable(interactionSource = interactionSource)
            .border(BorderStroke(2.dp, borderColor), CircleShape),
        colors = IconButtonDefaults.iconButtonColors(containerColor = containerColor)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (isFocused) NeonCyan else tint,
            modifier = Modifier.size(24.dp)
        )
    }
}

/**
 * Primary Play/Pause Glowing Neon Button with TV initial focus
 */
@Composable
private fun PlayPauseNeonButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    focusRequester: FocusRequester? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    IconButton(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = Modifier
            .size(54.dp)
            .graphicsLayer {
                scaleX = if (isFocused) 1.18f else 1.0f
                scaleY = if (isFocused) 1.18f else 1.0f
            }
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .focusable(interactionSource = interactionSource)
            .shadow(elevation = if (isFocused) 16.dp else 8.dp, shape = CircleShape)
            .background(
                brush = Brush.horizontalGradient(
                    colors = listOf(NeonPink, NeonPurple, NeonBlue)
                ),
                shape = CircleShape
            )
            .border(
                BorderStroke(
                    width = if (isFocused) 3.dp else 1.5.dp,
                    color = if (isFocused) NeonCyan else Color.White.copy(alpha = 0.6f)
                ),
                shape = CircleShape
            )
    ) {
        Icon(
            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            contentDescription = if (isPlaying) "Pause" else "Play",
            tint = Color.White,
            modifier = Modifier.size(30.dp)
        )
    }
}

/**
 * Renders bold high-contrast text with a 360-degree dark stroke border.
 * Guarantees 100% legibility across bright background videos, flashing stage spotlights, and laser sweeps.
 */
@Composable
private fun OutlinedKaraokeText(
    text: String,
    textColor: Color,
    outlineColor: Color = Color.Black,
    strokeWidth: Float = 6f,
    fontSize: TextUnit,
    fontWeight: FontWeight,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textAlign: TextAlign = TextAlign.Center,
    modifier: Modifier = Modifier
) {
    Box(contentAlignment = Alignment.Center, modifier = modifier) {
        // 1. Solid Outer Stroke (Border)
        Text(
            text = text,
            fontSize = fontSize,
            fontWeight = fontWeight,
            fontFamily = PoppinsFontFamily,
            letterSpacing = letterSpacing,
            textAlign = textAlign,
            style = TextStyle(
                color = outlineColor,
                drawStyle = Stroke(width = strokeWidth, join = StrokeJoin.Round)
            )
        )
        // 2. Inner Fill + Soft Drop Shadow for ambient glow
        Text(
            text = text,
            color = textColor,
            fontSize = fontSize,
            fontWeight = fontWeight,
            fontFamily = PoppinsFontFamily,
            letterSpacing = letterSpacing,
            textAlign = textAlign,
            style = TextStyle(
                drawStyle = Fill,
                shadow = Shadow(
                    color = outlineColor.copy(alpha = 0.95f),
                    offset = Offset(2f, 2f),
                    blurRadius = 6f
                )
            )
        )
    }
}

private object SelectASongBannerLoader {
    private var cachedFileKey: String? = null
    private var cachedCustomBitmap: ImageBitmap? = null
    private val supportedExts = setOf("gif", "png", "webp", "jpg", "jpeg")

    fun findCustomGifFile(context: Context): java.io.File? {
        val file = findCustomBannerFile(context) ?: return null
        return if (file.extension.equals("gif", ignoreCase = true)) file else null
    }

    fun loadCustomOrNull(context: Context): ImageBitmap? {
        val customFile = findCustomBannerFile(context)
        if (customFile != null && !customFile.extension.equals("gif", ignoreCase = true)) {
            val key = "${customFile.absolutePath}:${customFile.lastModified()}:${customFile.length()}"
            if (key == cachedFileKey && cachedCustomBitmap != null) {
                return cachedCustomBitmap
            }
            return runCatching<ImageBitmap?> {
                val opts = android.graphics.BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val raw = android.graphics.BitmapFactory.decodeFile(customFile.absolutePath, opts) ?: return@runCatching null
                val processed = removeSolidBlackBackgroundIfOpaque(raw)
                val imgBmp = processed.asImageBitmap()
                cachedFileKey = key
                cachedCustomBitmap = imgBmp
                imgBmp
            }.getOrNull()
        }

        // Bundled fallback: check assets/selectasong/SelectASong.png
        val assetKey = "asset_bundled_selectasong"
        if (cachedFileKey == assetKey && cachedCustomBitmap != null) {
            return cachedCustomBitmap
        }

        return runCatching<ImageBitmap?> {
            val assetNames = listOf(
                "selectasong/SelectASong.png",
                "selectasong/select_a_song.png",
                "selectasong/SelectASong.webp",
                "selectasong/SelectASong.jpg"
            )
            for (assetPath in assetNames) {
                val raw = try {
                    context.assets.open(assetPath).use { stream ->
                        android.graphics.BitmapFactory.decodeStream(stream)
                    }
                } catch (_: Exception) {
                    null
                }
                if (raw != null) {
                    val processed = removeSolidBlackBackgroundIfOpaque(raw)
                    val imgBmp = processed.asImageBitmap()
                    cachedFileKey = assetKey
                    cachedCustomBitmap = imgBmp
                    return@runCatching imgBmp
                }
            }
            null
        }.getOrNull()
    }

    /**
     * Prevents allocating a secondary ExoPlayer / video decoder instance concurrently
     * with the primary background video player (critical for low-RAM Android TV boxes).
     */
    fun findBannerVideoFile(context: Context): java.io.File? = null

    private fun findCustomBannerFile(context: Context): java.io.File? {
        val dirs = mutableListOf(
            java.io.File("/storage/emulated/0/BosSing/SelectASong"),
            java.io.File("/sdcard/BosSing/SelectASong"),
            java.io.File("/storage/emulated/0/BosSing/SelectaSong"),
            java.io.File("/sdcard/BosSing/SelectaSong"),
            java.io.File("/storage/emulated/0/BosSing/selectasong"),
            java.io.File("/sdcard/BosSing/selectasong")
        )
        runCatching {
            android.os.Environment.getExternalStorageDirectory()?.let { root ->
                dirs.add(java.io.File(root, "BosSing/SelectASong"))
                dirs.add(java.io.File(root, "BosSing/selectasong"))
            }
            com.example.midikaraokeplayer.library.UsbStorageScanner.findRemovableUsbDrives(context).forEach { drive ->
                dirs.add(java.io.File(drive.rootDirectory, "BosSing/SelectASong"))
            }
            context.getExternalFilesDirs(null).filterNotNull().forEach { extDir ->
                val rootPath = extDir.absolutePath.substringBefore("/Android/data")
                if (rootPath.isNotEmpty()) {
                    dirs.add(java.io.File(rootPath, "BosSing/SelectASong"))
                }
            }
        }

        val preferredNames = listOf(
            "SelectASong.gif", "select_a_song.gif",
            "SelectASong.png", "select_a_song.png", "SelectASong.webp", "select_a_song.webp",
            "SelectASong.jpg", "select_a_song.jpg", "SelectASong.jpeg", "select_a_song.jpeg"
        )

        for (dir in dirs) {
            if (dir.exists() && dir.isDirectory) {
                for (name in preferredNames) {
                    val f = java.io.File(dir, name)
                    if (f.exists() && f.isFile && f.length() > 100L) return f
                }
                val anyImg = dir.listFiles()?.firstOrNull { f ->
                    f.isFile && f.length() > 100L && f.extension.lowercase() in supportedExts
                }
                if (anyImg != null) return anyImg
            }
        }
        return null
    }

    /**
     * If the user places an image with an opaque background (solid black or navy blue studio background) into
     * /sdcard/BosSing/SelectASong/, automatically samples the 4 outer corners, extracts the background color,
     * converts it to smooth alpha transparency with feathering, and trims outer empty margins so it floats cleanly over the stage video.
     */
    private fun removeSolidBlackBackgroundIfOpaque(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        if (w < 8 || h < 8) return src

        // Check corner pixels
        val c00 = src.getPixel(0, 0)
        val c10 = src.getPixel(w - 1, 0)
        val c01 = src.getPixel(0, h - 1)
        val c11 = src.getPixel(w - 1, h - 1)

        val a00 = (c00 ushr 24) and 0xFF
        val a10 = (c10 ushr 24) and 0xFF
        val a01 = (c01 ushr 24) and 0xFF
        val a11 = (c11 ushr 24) and 0xFF

        // If image already has alpha transparency in any corner, use as-is
        if (a00 < 230 || a10 < 230 || a01 < 230 || a11 < 230) return src

        // Average corner background RGB
        val bgR = (((c00 ushr 16) and 0xFF) + ((c10 ushr 16) and 0xFF) + ((c01 ushr 16) and 0xFF) + ((c11 ushr 16) and 0xFF)) / 4.0
        val bgG = (((c00 ushr 8) and 0xFF) + ((c10 ushr 8) and 0xFF) + ((c01 ushr 8) and 0xFF) + ((c11 ushr 8) and 0xFF)) / 4.0
        val bgB = ((c00 and 0xFF) + (c10 and 0xFF) + (c01 and 0xFF) + (c11 and 0xFF)) / 4.0

        // Only auto-key if corners are dark (black or dark navy/midnight background)
        val maxBg = maxOf(bgR, bgG, bgB)
        if (maxBg > 65.0) return src

        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        var minX = w
        var minY = h
        var maxX = 0
        var maxY = 0

        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                val idx = rowOffset + x
                val c = pixels[idx]
                val r = (c ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = c and 0xFF
                val dr = r - bgR
                val dg = g - bgG
                val db = b - bgB
                val dist = Math.sqrt(dr * dr + dg * dg + db * db)

                if (dist <= 7.0) {
                    pixels[idx] = 0x00000000
                } else {
                    val alpha = if (dist < 24.0) ((dist - 7.0) * 255.0 / 17.0).toInt().coerceIn(0, 255) else 255
                    val fr = if (alpha < 255) ((r - bgR * (1.0 - alpha / 255.0)) * 255.0 / Math.max(1, alpha)).toInt().coerceIn(0, 255) else r
                    val fg = if (alpha < 255) ((g - bgG * (1.0 - alpha / 255.0)) * 255.0 / Math.max(1, alpha)).toInt().coerceIn(0, 255) else g
                    val fb = if (alpha < 255) ((b - bgB * (1.0 - alpha / 255.0)) * 255.0 / Math.max(1, alpha)).toInt().coerceIn(0, 255) else b
                    pixels[idx] = (alpha shl 24) or (fr shl 16) or (fg shl 8) or fb
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        if (maxX <= minX || maxY <= minY) return out

        val pad = 6
        val cropX = (minX - pad).coerceAtLeast(0)
        val cropY = (minY - pad).coerceAtLeast(0)
        val cropW = ((maxX + pad).coerceAtMost(w - 1) - cropX + 1).coerceAtLeast(1)
        val cropH = ((maxY + pad).coerceAtMost(h - 1) - cropY + 1).coerceAtLeast(1)
        return Bitmap.createBitmap(out, cropX, cropY, cropW, cropH)
    }
}

/**
 * Renders the "Select A Song" 3D stage banner:
 * - The "Select A Song" banner itself is completely STEADY (no floating, bobbing, pulsing, or tilting).
 * - Animated elements moving independently:
 *   1. Glass: Holographic light reflection sweep gliding across the 3D banner surface.
 *   2. Stars: Twinkling, rotating, and pulsing starburst glints on the stars.
 *   3. Notes: Expanding rhythm sonic wave ripples around noteheads and floating musical notes rising up.
 *   4. Confetti: Multi-colored party confetti ribbons and golden sparkles drifting around the stage.
 *   5. Effect: Softly breathing neon cyan/gold stage backlight aura behind the banner.
 */
@OptIn(UnstableApi::class)
@Composable
private fun SelectASongVideoBanner(
    videoFile: java.io.File,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val exoPlayer = remember(context, videoFile.absolutePath) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ALL
            volume = 0f
            videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
            setMediaItem(MediaItem.fromUri(Uri.fromFile(videoFile)))
            prepare()
            play()
        }
    }

    val bannerLifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(bannerLifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> exoPlayer.pause()
                Lifecycle.Event.ON_RESUME -> exoPlayer.play()
                else -> Unit
            }
        }
        bannerLifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            bannerLifecycleOwner.lifecycle.removeObserver(observer)
            exoPlayer.release()
        }
    }

    AndroidView(
        factory = { ctx ->
            // Custom ViewGroup that:
            // 1) Composites the video in hardware with PorterDuff.Mode.SCREEN to dissolve solid black background.
            // 2) Clamps and smoothly feathers the outer edges (DST_IN) so zero black borders/edges can ever appear.
            // 3) Clips corners to a smooth rounded rectangle outline.
            val container = object : android.widget.FrameLayout(ctx) {
                private val screenPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SCREEN)
                }
                private val dstInPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
                }
                private var hShader: android.graphics.LinearGradient? = null
                private var vShader: android.graphics.LinearGradient? = null
                private var cachedW = 0
                private var cachedH = 0

                init {
                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    setLayerType(LAYER_TYPE_HARDWARE, screenPaint)
                    outlineProvider = object : android.view.ViewOutlineProvider() {
                        override fun getOutline(view: android.view.View, outline: android.graphics.Outline) {
                            val r = 24f * view.resources.displayMetrics.density
                            outline.setRoundRect(0, 0, view.width, view.height, r)
                        }
                    }
                    clipToOutline = true
                }

                override fun dispatchDraw(canvas: android.graphics.Canvas) {
                    val w = width.toFloat()
                    val h = height.toFloat()
                    if (w <= 0f || h <= 0f) {
                        super.dispatchDraw(canvas)
                        return
                    }

                    val saveCount = canvas.saveLayer(0f, 0f, w, h, null)
                    super.dispatchDraw(canvas)

                    if (width != cachedW || height != cachedH) {
                        cachedW = width
                        cachedH = height
                        hShader = android.graphics.LinearGradient(
                            0f, 0f, w, 0f,
                            intArrayOf(0x00000000, 0xFF000000.toInt(), 0xFF000000.toInt(), 0x00000000),
                            floatArrayOf(0.00f, 0.07f, 0.93f, 1.00f),
                            android.graphics.Shader.TileMode.CLAMP
                        )
                        vShader = android.graphics.LinearGradient(
                            0f, 0f, 0f, h,
                            intArrayOf(0x00000000, 0xFF000000.toInt(), 0xFF000000.toInt(), 0x00000000),
                            floatArrayOf(0.00f, 0.09f, 0.91f, 1.00f),
                            android.graphics.Shader.TileMode.CLAMP
                        )
                    }

                    hShader?.let {
                        dstInPaint.shader = it
                        canvas.drawRect(0f, 0f, w, h, dstInPaint)
                    }
                    vShader?.let {
                        dstInPaint.shader = it
                        canvas.drawRect(0f, 0f, w, h, dstInPaint)
                    }

                    canvas.restoreToCount(saveCount)
                }
            }

            val playerView = (LayoutInflater.from(ctx).inflate(R.layout.karaoke_player_view, container, false) as PlayerView).apply {
                this.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                findViewById<android.view.View>(androidx.media3.ui.R.id.exo_content_frame)?.setBackgroundColor(android.graphics.Color.TRANSPARENT)
                findViewById<android.view.View>(androidx.media3.ui.R.id.exo_shutter)?.setBackgroundColor(android.graphics.Color.TRANSPARENT)
                (videoSurfaceView as? android.view.TextureView)?.apply {
                    isOpaque = false
                }
                player = exoPlayer
            }

            container.addView(
                playerView,
                android.widget.FrameLayout.LayoutParams(
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
            container
        },
        update = { container ->
            val playerView = container.getChildAt(0) as? PlayerView
            if (playerView != null) {
                if (playerView.player != exoPlayer) {
                    playerView.player = exoPlayer
                }
                (playerView.videoSurfaceView as? android.view.TextureView)?.apply {
                    if (isOpaque) isOpaque = false
                }
            }
        },
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
    )
}

/**
 * Renders the "Select A Song" 3D stage banner:
 * - When select_a_song.mp4 is available (bundled or in /sdcard/BosSing/SelectASong/), plays the animated video banner.
 * - Otherwise falls back to custom GIF/image or static 3D banner with independent particles.
 */
@Composable
private fun SelectASongStageBanner(
    isLandscape: Boolean,
    isTv: Boolean,
    hasDialPreview: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val customGifFile = remember(context) {
        SelectASongBannerLoader.findCustomGifFile(context)
    }
    val customBitmap = remember(context) {
        SelectASongBannerLoader.loadCustomOrNull(context)
    }
    val bannerVideoFile = remember(context) {
        SelectASongBannerLoader.findBannerVideoFile(context)
    }

    // 60fps Infinite Aesthetic Animation Engine
    val infiniteTransition = androidx.compose.animation.core.rememberInfiniteTransition(label = "SelectASongAesthetic")

    // 1. Holographic gleaming glass light sheen sweep across the 3D banner (-0.45 to +1.45)
    val shimmerProgress by infiniteTransition.animateFloat(
        initialValue = -0.45f,
        targetValue = 1.45f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Restart
        ),
        label = "BannerShimmer"
    )

    // 2. Continuous rotating star flare animation (0 to 360 deg)
    val starRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = tween(durationMillis = 5000, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Restart
        ),
        label = "StarRotation"
    )

    // 3. Twinkling star & neon aura breathing phase (0.40 to 1.0)
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.40f,
        targetValue = 1.0f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
        ),
        label = "BannerGlowAlpha"
    )

    // 4. Musical note sonic wave ripple phase (0.0f to 1.0f)
    val noteWaveProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Restart
        ),
        label = "NoteWaveProgress"
    )

    // 5. Floating musical notes rising phase (0.0f to 1.0f)
    val noteFloatProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = tween(durationMillis = 3000, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Restart
        ),
        label = "NoteFloatProgress"
    )

    // 6. Confetti particle cycle (0.0f to 1.0f continuous loop)
    val confettiProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Restart
        ),
        label = "BannerConfetti"
    )

    val bannerSizeModifier = when {
        !isLandscape -> {
            // Phone Portrait: bold banner filling 88% of stage width above 000000 (native 1080:262 ratio)
            modifier
                .fillMaxWidth(0.88f)
                .aspectRatio(1080f / 262f)
        }
        isTv -> {
            // Android TV / 10-Foot Stage: large centerpiece banner (native 1080:262 ratio)
            modifier
                .fillMaxWidth(0.65f)
                .aspectRatio(1080f / 262f)
        }
        else -> {
            // Phone Landscape: large, prominent stage banner (native 1080:262 ratio)
            modifier
                .fillMaxWidth(0.58f)
                .aspectRatio(1080f / 262f)
        }
    }

    Box(
        modifier = bannerSizeModifier,
        contentAlignment = Alignment.Center
    ) {
        // LAYER 1: Background Neon Aura & Stage Confetti (Behind the Banner)
        androidx.compose.foundation.Canvas(
            modifier = Modifier.fillMaxSize()
        ) {
            val cw = size.width
            val ch = size.height

            // Soft pulsing neon stage backlight aura behind the banner
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF00E5FF).copy(alpha = 0.35f * glowAlpha),
                        Color(0xFFFFD700).copy(alpha = 0.20f * glowAlpha),
                        Color.Transparent
                    ),
                    center = Offset(cw * 0.5f, ch * 0.5f),
                    radius = (cw * 0.54f).coerceAtLeast(1f)
                ),
                topLeft = Offset(cw * 0.02f, ch * 0.04f),
                size = androidx.compose.ui.geometry.Size(cw * 0.96f, ch * 0.92f)
            )

            // 18 multi-colored party confetti ribbons floating around the banner
            val confettiDefs = listOf(
                Triple(0.08f, 0.15f, 0.9f) to (Color(0xFFFF1744) to Pair(9f, 5f)),
                Triple(0.18f, 0.65f, 1.2f) to (Color(0xFF00E5FF) to Pair(8f, 6f)),
                Triple(0.28f, 0.05f, 0.7f) to (Color(0xFFFFD700) to Pair(7f, 7f)),
                Triple(0.38f, 0.45f, 1.1f) to (Color(0xFFE040FB) to Pair(10f, 5f)),
                Triple(0.50f, 0.80f, 0.85f) to (Color(0xFF00E676) to Pair(8f, 5f)),
                Triple(0.62f, 0.25f, 1.3f) to (Color(0xFFFF9100) to Pair(9f, 6f)),
                Triple(0.72f, 0.55f, 0.95f) to (Color(0xFF00E5FF) to Pair(7f, 7f)),
                Triple(0.84f, 0.10f, 1.15f) to (Color(0xFFFFD700) to Pair(9f, 5f)),
                Triple(0.92f, 0.70f, 0.8f) to (Color(0xFFFF4081) to Pair(8f, 6f)),
                Triple(0.12f, 0.90f, 1.05f) to (Color(0xFFFFEA00) to Pair(6f, 6f)),
                Triple(0.24f, 0.35f, 0.75f) to (Color(0xFF76FF03) to Pair(9f, 4f)),
                Triple(0.44f, 0.18f, 1.25f) to (Color(0xFFFF5252) to Pair(8f, 5f)),
                Triple(0.58f, 0.60f, 0.9f) to (Color(0xFF18FFFF) to Pair(7f, 7f)),
                Triple(0.68f, 0.88f, 1.1f) to (Color(0xFFFFD700) to Pair(8f, 6f)),
                Triple(0.78f, 0.40f, 0.85f) to (Color(0xFFD500F9) to Pair(9f, 5f)),
                Triple(0.88f, 0.30f, 1.35f) to (Color(0xFF00E676) to Pair(8f, 5f)),
                Triple(0.04f, 0.50f, 1.0f) to (Color(0xFFFFD700) to Pair(7f, 7f)),
                Triple(0.96f, 0.42f, 0.95f) to (Color(0xFF00E5FF) to Pair(8f, 6f))
            )

            confettiDefs.forEachIndexed { idx, (posTriple, stylePair) ->
                val (baseX, startY, speedMult) = posTriple
                val (confettiColor, dimPair) = stylePair
                val (cwPx, chPx) = dimPair

                val progress = (confettiProgress * speedMult + startY) % 1.0f
                val py = ch * progress
                val sway = kotlin.math.sin((confettiProgress * 6.283f * speedMult) + idx) * 14f
                val px = cw * baseX + sway

                val rot = (progress * 360f * (if (idx % 2 == 0) 1f else -1f)) + (idx * 35f)
                val alpha = when {
                    progress < 0.15f -> progress / 0.15f
                    progress > 0.85f -> (1.0f - progress) / 0.15f
                    else -> 1.0f
                }.coerceIn(0f, 1f)

                drawContext.canvas.save()
                drawContext.canvas.translate(px.toFloat(), py.toFloat())
                drawContext.canvas.rotate(rot)
                drawRect(
                    color = confettiColor.copy(alpha = alpha * 0.90f),
                    topLeft = Offset(-cwPx * 0.5f, -chPx * 0.5f),
                    size = androidx.compose.ui.geometry.Size(cwPx, chPx)
                )
                drawContext.canvas.restore()
            }
        }

        // LAYER 2: STEADY 3D Banner with Moving Glass Sheen Reflection clipped strictly to the logo silhouette (SrcAtop)
        val steadyBannerModifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .graphicsLayer {
                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
            }
            .drawWithContent {
                val w = size.width
                val h = size.height

                // Draw the steady 3D Banner Image
                drawContent()

                // Paint the moving sheen sweep strictly over the opaque banner pixels (SrcAtop)
                val sweepCenterX = w * shimmerProgress
                val bandHalfWidth = w * 0.16f
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0x18FFFFFF),
                            Color(0x3CFFFFFF),
                            Color(0x1A00E5FF),
                            Color.Transparent
                        ),
                        start = Offset(sweepCenterX - bandHalfWidth, 0f),
                        end = Offset(sweepCenterX + bandHalfWidth, h)
                    ),
                    blendMode = androidx.compose.ui.graphics.BlendMode.SrcAtop
                )
            }

        val decodedGifDrawable by produceState<android.graphics.drawable.Drawable?>(
            initialValue = null,
            key1 = customGifFile
        ) {
            value = if (customGifFile != null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                        val src = android.graphics.ImageDecoder.createSource(customGifFile)
                        android.graphics.ImageDecoder.decodeDrawable(src)
                    }.getOrNull()
                }
            } else {
                null
            }
        }

        DisposableEffect(decodedGifDrawable) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                (decodedGifDrawable as? android.graphics.drawable.AnimatedImageDrawable)?.start()
            }
            onDispose {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                    (decodedGifDrawable as? android.graphics.drawable.AnimatedImageDrawable)?.stop()
                }
            }
        }

        when {
            customGifFile != null -> {
                AndroidView(
                    factory = { ctx ->
                        android.widget.ImageView(ctx).apply {
                            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                            if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.P) {
                                setImageURI(Uri.fromFile(customGifFile))
                            }
                        }
                    },
                    update = { imageView ->
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                            if (imageView.drawable !== decodedGifDrawable) {
                                imageView.setImageDrawable(decodedGifDrawable)
                                (decodedGifDrawable as? android.graphics.drawable.AnimatedImageDrawable)?.start()
                            }
                        } else {
                            imageView.setImageURI(Uri.fromFile(customGifFile))
                        }
                    },
                    modifier = steadyBannerModifier
                )
            }
            customBitmap != null -> {
                Image(
                    bitmap = customBitmap,
                    contentDescription = "SELECT A SONG",
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    modifier = steadyBannerModifier
                )
            }
            bannerVideoFile != null -> {
                SelectASongVideoBanner(
                    videoFile = bannerVideoFile,
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                Image(
                    painter = androidx.compose.ui.res.painterResource(id = R.drawable.select_a_song),
                    contentDescription = "SELECT A SONG",
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    modifier = steadyBannerModifier
                )
            }
        }

        // LAYER 3: Animated Moving Stars, Notes & Foreground Sparkles (only for static fallback)
        if (bannerVideoFile == null && customGifFile == null) {
            androidx.compose.foundation.Canvas(
                modifier = Modifier.fillMaxSize()
            ) {
            val w = size.width
            val h = size.height

            // A. Animated Moving Notes: Pulsing Sonic Rhythm Ripples around noteheads
            val noteCenters = listOf(
                Offset(w * 0.11f, h * 0.73f) to Color(0xFFE040FB), // Left Purple Note
                Offset(w * 0.83f, h * 0.73f) to Color(0xFFD500F9), // Right Purple Single Note
                Offset(w * 0.93f, h * 0.73f) to Color(0xFF00E5FF)  // Right Cyan Double Notes
            )
            noteCenters.forEach { (center, noteColor) ->
                for (waveOffset in listOf(0f, 0.5f)) {
                    val wp = (noteWaveProgress + waveOffset) % 1.0f
                    val wr = (h * 0.05f) + (wp * h * 0.14f)
                    val wa = ((1.0f - wp) * 0.75f).coerceIn(0f, 1f)
                    drawCircle(
                        color = noteColor.copy(alpha = wa),
                        radius = wr,
                        center = center,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.2f)
                    )
                }
            }

            // B. Animated Moving Notes: Floating Musical Notes Rising Gently
            val floatingNotesDefs = listOf(
                Triple(0.12f, 0.0f, Color(0xFFE040FB)) to 1,  // Left: Purple eighth note
                Triple(0.84f, 0.35f, Color(0xFFFFD700)) to 2, // Right: Gold beamed note
                Triple(0.93f, 0.70f, Color(0xFF00E5FF)) to 1  // Right: Cyan eighth note
            )
            floatingNotesDefs.forEach { (posTriple, noteType) ->
                val (baseX, timeOffset, noteColor) = posTriple
                val progress = (noteFloatProgress + timeOffset) % 1.0f
                val sway = kotlin.math.sin(progress * 6.283f) * (w * 0.015f)
                val px = w * baseX + sway
                val py = h * (0.75f - progress * 0.55f)
                val alpha = kotlin.math.sin(progress * 3.14159f).coerceIn(0f, 1f)

                if (noteType == 1) {
                    drawEighthNoteIcon(
                        center = Offset(px.toFloat(), py),
                        noteColor = noteColor,
                        scale = (h / 120f).coerceIn(0.6f, 1.4f),
                        alpha = alpha * 0.85f
                    )
                } else {
                    drawBeamedNoteIcon(
                        center = Offset(px.toFloat(), py),
                        noteColor = noteColor,
                        scale = (h / 120f).coerceIn(0.6f, 1.4f),
                        alpha = alpha * 0.85f
                    )
                }
            }

            // C. Animated Moving Stars: Twinkling, Rotating Starbursts & Diamond Flares
            val starFlares = listOf(
                // (nx, ny, color, rayCount, sizeFrac, rotDir)
                Triple(0.08f, 0.38f, Color(0xFFFF4081)) to Triple(4, 0.09f, 1f),  // Pink Star (far left)
                Triple(0.15f, 0.22f, Color(0xFF00E5FF)) to Triple(4, 0.11f, -1f), // Cyan Star (top left)
                Triple(0.88f, 0.22f, Color(0xFFFFD700)) to Triple(8, 0.13f, 1f),  // Gold Star (top right)
                Triple(0.50f, 0.08f, Color(0xFF00E5FF)) to Triple(4, 0.07f, 1f)   // Center neon crest
            )
            starFlares.forEach { (posTriple, flareTriple) ->
                val (nx, ny, flareColor) = posTriple
                val (rayCount, sizeFrac, rotDir) = flareTriple
                val cx = w * nx
                val cy = h * ny
                val r = (h * sizeFrac) * (0.65f + 0.35f * glowAlpha)
                val currentRot = starRotation * rotDir

                drawContext.canvas.save()
                drawContext.canvas.translate(cx, cy)
                drawContext.canvas.rotate(currentRot)

                // Luminous core
                drawCircle(
                    color = Color.White.copy(alpha = glowAlpha * 0.95f),
                    radius = r * 0.35f,
                    center = Offset.Zero
                )
                drawCircle(
                    color = flareColor.copy(alpha = glowAlpha * 0.65f),
                    radius = r * 0.65f,
                    center = Offset.Zero
                )

                // Starburst ray lines
                val stepAngle = 180f / rayCount
                for (i in 0 until rayCount) {
                    val angle = i * stepAngle
                    val rad = angle * 0.017453292f
                    val cosA = kotlin.math.cos(rad).toFloat()
                    val sinA = kotlin.math.sin(rad).toFloat()
                    val rayLen = if (i % 2 == 0) r else r * 0.55f
                    drawLine(
                        color = Color.White.copy(alpha = glowAlpha * 0.95f),
                        start = Offset(-cosA * rayLen, -sinA * rayLen),
                        end = Offset(cosA * rayLen, sinA * rayLen),
                        strokeWidth = 2.2f
                    )
                }
                drawContext.canvas.restore()
            }
        }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawEighthNoteIcon(
    center: Offset,
    noteColor: Color,
    scale: Float = 1f,
    alpha: Float = 1f
) {
    val headRadiusX = 5f * scale
    val headRadiusY = 3.8f * scale
    val stemHeight = 16f * scale
    val stemWidth = 2.2f * scale
    val c = noteColor.copy(alpha = alpha.coerceIn(0f, 1f))

    drawContext.canvas.save()
    drawContext.canvas.translate(center.x, center.y)
    drawContext.canvas.rotate(-25f)
    drawOval(
        color = c,
        topLeft = Offset(-headRadiusX, -headRadiusY),
        size = androidx.compose.ui.geometry.Size(headRadiusX * 2, headRadiusY * 2)
    )
    drawContext.canvas.restore()

    val stemX = center.x + headRadiusX * 0.65f
    val stemTopY = center.y - stemHeight
    drawLine(
        color = c,
        start = Offset(stemX, center.y),
        end = Offset(stemX, stemTopY),
        strokeWidth = stemWidth
    )

    val flagPath = androidx.compose.ui.graphics.Path().apply {
        moveTo(stemX, stemTopY)
        quadraticBezierTo(stemX + 7f * scale, stemTopY + 4f * scale, stemX + 5f * scale, stemTopY + 10f * scale)
    }
    drawPath(flagPath, color = c, style = androidx.compose.ui.graphics.drawscope.Stroke(width = stemWidth))
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBeamedNoteIcon(
    center: Offset,
    noteColor: Color,
    scale: Float = 1f,
    alpha: Float = 1f
) {
    val headRadiusX = 4.5f * scale
    val headRadiusY = 3.5f * scale
    val stemHeight = 15f * scale
    val stemWidth = 2.2f * scale
    val spacing = 11f * scale
    val c = noteColor.copy(alpha = alpha.coerceIn(0f, 1f))

    val leftX = center.x - spacing * 0.5f
    val rightX = center.x + spacing * 0.5f
    val stemTopY = center.y - stemHeight

    for (nx in listOf(leftX, rightX)) {
        drawContext.canvas.save()
        drawContext.canvas.translate(nx, center.y)
        drawContext.canvas.rotate(-25f)
        drawOval(
            color = c,
            topLeft = Offset(-headRadiusX, -headRadiusY),
            size = androidx.compose.ui.geometry.Size(headRadiusX * 2, headRadiusY * 2)
        )
        drawContext.canvas.restore()

        val sx = nx + headRadiusX * 0.65f
        drawLine(
            color = c,
            start = Offset(sx, center.y),
            end = Offset(sx, stemTopY),
            strokeWidth = stemWidth
        )
    }

    drawLine(
        color = c,
        start = Offset(leftX + headRadiusX * 0.65f, stemTopY),
        end = Offset(rightX + headRadiusX * 0.65f, stemTopY - 2f * scale),
        strokeWidth = 3.2f * scale
    )
}

/**
 * Full-screen background video surface for karaoke playback.
 * Automatically falls back to ambient neon vignette in Preview mode or when no video is loaded.
 */
@OptIn(UnstableApi::class)
@Composable
private fun BackgroundVideoSurface(
    videoUri: Uri?,
    isPlaying: Boolean,
    isMuted: Boolean,
    dimmerAlpha: Float = 0.40f,
    resizeMode: Int = AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
    onVideoLoopEnded: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isInspectionMode = LocalInspectionMode.current

    Box(modifier = modifier.fillMaxSize()) {
        if (!isInspectionMode && (videoUri != null)) {
            RealExoPlayerView(
                videoUri = videoUri,
                isPlaying = isPlaying,
                isMuted = isMuted,
                resizeMode = resizeMode,
                onVideoLoopEnded = onVideoLoopEnded
            )

            // High-contrast karaoke scrim over video (darkens based on bgvDimmerLevel so lyrics pop)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = dimmerAlpha.coerceIn(0.0f, 0.85f)))
            )
        } else {
            // Ambient Midnight Navy & subtle cyan gradient vignette when no video
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color(0x1800D9FF),
                                MidnightNavyBackground,
                                MidnightNavyBackground
                            ),
                            radius = 1600f
                        )
                    )
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun RealExoPlayerView(
    videoUri: Uri,
    isPlaying: Boolean,
    isMuted: Boolean,
    resizeMode: Int = AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
    onVideoLoopEnded: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnVideoLoopEnded by androidx.compose.runtime.rememberUpdatedState(onVideoLoopEnded)
    var hasRotatedForCurrentUri by remember(videoUri) { mutableStateOf(false) }
    var lastLoadedUri by remember { mutableStateOf<Uri?>(null) }
    val errorRetryCount = remember { AtomicInteger(0) }

    // Persistent single ExoPlayer instance kept alive across songs without recreating/releasing
    val player = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ALL
            volume = if (isMuted) 0f else 1f
            videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
            playWhenReady = isPlaying
            addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_READY) {
                        errorRetryCount.set(0)
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    val retry = errorRetryCount.incrementAndGet()
                    android.util.Log.w("RealExoPlayerView", "ExoPlayer error (attempt=$retry): ${error.message}", error)
                    if (retry <= 2) {
                        prepare()
                        play()
                    }
                }
            })
        }
    }

    DisposableEffect(player) {
        onDispose {
            player.stop()
            player.release()
        }
    }

    // Detect when the active BGV clip reaches its end or loops
    DisposableEffect(player, videoUri) {
        val loopListener = object : Player.Listener {
            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION && !hasRotatedForCurrentUri) {
                    hasRotatedForCurrentUri = true
                    currentOnVideoLoopEnded()
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if ((reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT || reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) && !hasRotatedForCurrentUri) {
                    hasRotatedForCurrentUri = true
                    currentOnVideoLoopEnded()
                }
            }
        }
        player.addListener(loopListener)
        onDispose {
            player.removeListener(loopListener)
        }
    }

    LaunchedEffect(isMuted) {
        player.volume = if (isMuted) 0f else 1f
    }

    LaunchedEffect(videoUri) {
        hasRotatedForCurrentUri = false
        if (lastLoadedUri != videoUri) {
            lastLoadedUri = videoUri
            errorRetryCount.set(0)
            player.setMediaItem(MediaItem.fromUri(videoUri))
            player.prepare()
            player.playWhenReady = isPlaying
        }
    }

    LaunchedEffect(isPlaying) {
        if (player.playWhenReady != isPlaying) {
            player.playWhenReady = isPlaying
        }
    }

    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> player.pause()
                Lifecycle.Event.ON_RESUME -> if (isPlaying) player.play()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                (LayoutInflater.from(ctx).inflate(R.layout.karaoke_player_view, null) as PlayerView).apply {
                    this.resizeMode = resizeMode
                    this.useController = false
                    this.player = player
                }
            },
            update = { playerView ->
                if (playerView.player != player) {
                    playerView.player = player
                }
                if (playerView.resizeMode != resizeMode) {
                    playerView.resizeMode = resizeMode
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

// -------------------------------------------------------------
// PREVIEWS
// -------------------------------------------------------------

@Preview(name = "Phone Portrait", widthDp = 380, heightDp = 780, showBackground = true)
@Composable
fun KaraokeScreenPortraitPreview() {
    MidiKaraokePlayerTheme {
        KaraokeScreen()
    }
}

@Preview(name = "Phone Landscape", widthDp = 780, heightDp = 380, showBackground = true)
@Composable
fun KaraokeScreenLandscapePreview() {
    MidiKaraokePlayerTheme {
        KaraokeScreen()
    }
}

@Preview(name = "Android TV 1080p", widthDp = 960, heightDp = 540, showBackground = true)
@Composable
fun KaraokeScreenTvPreview() {
    MidiKaraokePlayerTheme {
        KaraokeScreen()
    }
}
