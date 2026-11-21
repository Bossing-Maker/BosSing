package com.example.midikaraokeplayer.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.midikaraokeplayer.model.SongItem
import com.example.midikaraokeplayer.ui.theme.ElectricBlue
import com.example.midikaraokeplayer.ui.theme.NeonCyan
import com.example.midikaraokeplayer.ui.theme.NeonGold
import com.example.midikaraokeplayer.ui.theme.NeonGreen
import com.example.midikaraokeplayer.ui.theme.NeonPink
import com.example.midikaraokeplayer.ui.theme.PoppinsFontFamily
import com.example.midikaraokeplayer.ui.theme.TextMuted
import com.example.midikaraokeplayer.ui.theme.TextWhite
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.random.Random

/**
 * Party Game Modes available in the BosSing Party Arcade Hub.
 */
enum class PartyGameMode(
    val title: String,
    val subtitle: String,
    val badge: String,
    val emoji: String,
    val accentColor: Color,
    val description: String,
    val tagalogHowToPlay: List<String>
) {
    MENU(
        title = "Party Arcade",
        subtitle = "Pumili ng Game Mode",
        badge = "ARCADE HUB",
        emoji = "🎉",
        accentColor = NeonCyan,
        description = "Select a party game mode for tonight's session.",
        tagalogHowToPlay = listOf("Pumili ng game mode sa ibaba para magsimula ang saya sa party!")
    ),
    SINGER_PICKER(
        title = "Singer Picker",
        subtitle = "Sino ang Taya sa Mic?",
        badge = "QUICK MIC PICK",
        emoji = "👤",
        accentColor = NeonGold,
        description = "Pumili kung sinong susunod na kakanta sa active players. Malaya kang pumili ng sariling kanta!",
        tagalogHowToPlay = listOf(
            "1. PAANO LALAROIN: Iikot ang wheel para pumili kung sinong registered singer ang susunod na sasabak sa mic.",
            "2. KANTA REGISTRATION: Pagkatapos pumili ng singer, malaya siyang makakapili ng anumang paboritong kanta sa Songbook Catalog.",
            "3. TIP: I-tap ang 'Pumili sa Songbook' para mabilis na ma-search at ma-reserve ang napiling kanta sa pangalan ng nanalo!"
        )
    ),
    MYSTERY_SONG(
        title = "BosSing Got Talent",
        subtitle = "3+ Judges & Live Buzzers",
        badge = "GOT TALENT",
        emoji = "🌟",
        accentColor = NeonGreen,
        description = "1 Singer, 3+ Smartphone Judges! May ❌ Buzzer at 🌟 Golden Buzzer ang audience habang kumakanta ka!",
        tagalogHowToPlay = listOf(
            "1. PAANO LALAROIN: 1 Singer ang sasabak sa stage habang ang 3 o higit pang audience gamit ang smartphone ang tatayong Celebrity Judges!",
            "2. LIVE ❌ BUZZER & 🌟 GOLDEN BUZZER: Habang kumakanta, pwedeng mag-press ng ❌ Red Buzzer ang judges kung sumasablay sa tono, o 🌟 Golden Buzzer para sa instant 100 PTS!",
            "3. JUDGES' VERDICT: Pagkatapos ng kanta, magpapakita sa TV screen ang score ng bawat judge at ang 3-YESES Final Verdict!"
        )
    ),
    PARTY_DARE(
        title = "Tagay o Birit",
        subtitle = "Dares & Score Stakes",
        badge = "SHOT & DARE",
        emoji = "🍺",
        accentColor = Color(0xFFFF5252),
        description = "Kantahin ang paborito mong kanta na may kasamang nakakatawang dare, dance moves, o penalty shot!",
        tagalogHowToPlay = listOf(
            "1. PAANO LALAROIN: Bawat kanta ay magkakaroon ng Target Score (halimbawa: 80 PTS) at nakakatawang barkada dare o penalty shot.",
            "2. LIGTAS O PENALTY: Kapag naabot ng singer ang target score, LIGTAS siya sa penalty!",
            "3. TAGAY TIME: Kapag mababa sa target score ang nakuha, kailangang inumin ng singer ang 1 penalty shot (Tagay na Bossing) o gawin ang dare!"
        )
    ),
    BATTLE_1V1(
        title = "Duet Battle Mode",
        subtitle = "2 Singers, 1 Song Duet",
        badge = "DUET BATTLE",
        emoji = "🎤",
        accentColor = Color(0xFFFF9100),
        description = "2 Singers, 1 Song! Magkasamang kakanta ang 2 singers na may 2-color lyric line highlights at dual scorecard!",
        tagalogHowToPlay = listOf(
            "1. PAANO LALAROIN: 2 Singers ang sasabak sa iisang kanta para magkasamang kumanta o magtapatan sa stage.",
            "2. 2-COLOR LYRICS: Ang mga linya sa teleprompter ay may 2 magkaibang kulay (🔴 Singer 1 = Cyan / 🔵 Singer 2 = Gold).",
            "3. DUAL SCORECARD: Pagkatapos ng kanta, magpapakita ang system ng 2 magkahiwalay na score card para malaman kung sino ang tunay na Duet Champion!"
        )
    ),
    ALL_IN_ROULETTE(
        title = "All-In Chaos",
        subtitle = "Grand Mystery Roulette",
        badge = "FULL COMBO",
        emoji = "🎰",
        accentColor = Color(0xFFE040FB),
        description = "The Ultimate Videoke Challenge: Singer + Mystery Genre + Song + Barkada Dare in one full spin!",
        tagalogHowToPlay = listOf(
            "1. PAANO LALAROIN: Ang Ultimate Videoke Party Challenge! Sa isang spin lang, pipiliin ng wheel ang: Singer + Mystery Genre + Surprise Song + Barkada Dare!",
            "2. TRIPLE CHALLENGE: Sino ang taya? Anong kanta? At anong dare ang kailangang gawin? Haharapin ng singer ang buong combo!",
            "3. BARKADA VOTING: Ang live audience gamit ang smartphone web remote ay pwedeng mag-cheer, mag-vote, at magbigay ng score!"
        )
    )
}

/**
 * Fun party game categories for the mystery wheel challenge.
 */
data class RouletteChallenge(
    val id: String,
    val emoji: String,
    val title: String,
    val subtitle: String,
    val color: Color,
    val keywords: List<String> = emptyList()
)

val DEFAULT_ROULETTE_CHALLENGES = listOf(
    RouletteChallenge(
        id = "rock90s",
        emoji = "🎸",
        title = "90s Rock / Aegis",
        subtitle = "Belting Rock & High Energy!",
        color = NeonPink,
        keywords = listOf("aegis", "rock", "eraserheads", "rivermaya", "queen", "parokya", "siakol", "scorpions", "journey", "bon jovi", "metallica", "guns")
    ),
    RouletteChallenge(
        id = "opm_love",
        emoji = "💖",
        title = "OPM Classic Love",
        subtitle = "Emotional Pinoy Heartstrings",
        color = Color(0xFFFF4081),
        keywords = listOf("love", "regine", "sharon", "martin", "gary", "ikaw", "mahal", "puso", "kahit", "sana", "forever", "heart", "alone", "miss")
    ),
    RouletteChallenge(
        id = "party_dance",
        emoji = "🕺",
        title = "Party Dance Hits",
        subtitle = "Get Everyone on the Dancefloor!",
        color = NeonGreen,
        keywords = listOf("dance", "disco", "party", "uptown", "abba", "vst", "hagibis", "tala", "bboom", "dynamite", "groove", "shake", "boogie")
    ),
    RouletteChallenge(
        id = "videoke_anthem",
        emoji = "🌟",
        title = "Videoke Anthems",
        subtitle = "All-Time Crowd Favorites",
        color = NeonGold,
        keywords = listOf("my way", "total eclipse", "delilah", "sinister", "careless", "hotel", "touch", "wonderful", "piano", "stand by me", "yesterday", "sweet child")
    ),
    RouletteChallenge(
        id = "bossing_choice",
        emoji = "👑",
        title = "Bossing Challenge",
        subtitle = "VIP Special Performance!",
        color = NeonCyan,
        keywords = emptyList()
    ),
    RouletteChallenge(
        id = "wildcard",
        emoji = "🎲",
        title = "Wildcard Mystery",
        subtitle = "Fate Decides Any Song!",
        color = ElectricBlue,
        keywords = emptyList()
    )
)

private fun normalizeSinger(raw: String): String {
    return raw.trim()
        .replace(Regex("^[^a-zA-Z0-9]+"), "")
        .replace(Regex("[^a-zA-Z0-9]+$"), "")
        .trim()
        .lowercase()
}

data class RouletteDare(
    val title: String,
    val description: String,
    val penaltyDesc: String,
    val targetScore: Int = 80
)

enum class RouletteState {
    IDLE,
    SPINNING_SINGER,
    SPINNING_CHALLENGE,
    REVEALED
}

val BARKADA_DARES = listOf(
    RouletteDare(
        title = "🍺 Shot on the Line!",
        description = "Sing with all your heart! Score 80+ to stay safe.",
        penaltyDesc = "Take 1 Penalty Shot (Tagay na Bossing!)",
        targetScore = 80
    ),
    RouletteDare(
        title = "🙈 Eyes Closed Verse!",
        description = "Sing Verse 1 with eyes closed without looking at lyrics!",
        penaltyDesc = "Take 1 Penalty Shot & sing next chorus acapella!",
        targetScore = 80
    ),
    RouletteDare(
        title = "🎭 Teleserye Drama Mode!",
        description = "Exaggerated Pinoy soap opera drama and crying gestures!",
        penaltyDesc = "Take 1 Penalty Shot!",
        targetScore = 80
    ),
    RouletteDare(
        title = "💃 Dance Machine!",
        description = "Cannot stand still! Must dance continuously while singing!",
        penaltyDesc = "Take 1 Penalty Shot & do the next dare!",
        targetScore = 80
    ),
    RouletteDare(
        title = "🐿️ Falsetto / High Head Voice!",
        description = "Hit the chorus in high falsetto / head voice!",
        penaltyDesc = "Take 1 Penalty Shot!",
        targetScore = 75
    ),
    RouletteDare(
        title = "👑 Bossing Extreme Challenge!",
        description = "Target 85+ points for ultimate bragging rights!",
        penaltyDesc = "Take 2 Penalty Shots!",
        targetScore = 85
    )
)

/**
 * BosSing Karaoke Party Game Hub & Mystery Wheel (Phase 26).
 *
 * Supports choosing an individual single game or the full combo:
 * 1. 👤 Singer Picker ("Sino ang Taya?")
 * 2. 🎵 Mystery Song ("Blind Pick Challenge")
 * 3. 🍺 Tagay o Birit ("Party Dares & Score Stakes")
 * 4. ⚔️ 1v1 Sing-Off ("Versus Battle")
 * 5. 🎰 All-In Chaos ("Full Combo Roulette")
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KaraokeRouletteDialog(
    allSongs: List<SongItem>,
    initialParticipants: List<String> = emptyList(),
    initialGameMode: PartyGameMode = PartyGameMode.MENU,
    autoSpinTrigger: Long = 0L,
    onReserveSongForSinger: (song: SongItem, singerName: String, dare: RouletteDare?) -> Unit,
    onPlaySongNow: (song: SongItem, singerName: String, dare: RouletteDare?) -> Unit,
    onPlayCheerSound: () -> Unit = {},
    onAddParticipant: ((String) -> Unit)? = null,
    onRemoveParticipant: ((String) -> Unit)? = null,
    onStartBattle: ((singer1: String, singer2: String) -> Unit)? = null,
    onDismissRequest: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.screenWidthDp >= configuration.screenHeightDp

    var currentMode by remember { mutableStateOf(initialGameMode) }
    var showHowToPlayDialog by remember { mutableStateOf(false) }
    var howToPlayMode by remember { mutableStateOf(PartyGameMode.SINGER_PICKER) }
    var showAddPlayerDialog by remember { mutableStateOf(false) }
    var newPlayerInput by remember { mutableStateOf("") }
    var addPlayerError by remember { mutableStateOf<String?>(null) }

    // Participants list (strictly only registered / checked-in players, no bot padding)
    val participants = remember(initialParticipants) {
        mutableStateListOf<String>().apply {
            val cleanInitial = initialParticipants.map { it.trim() }.filter { it.isNotBlank() }
            val activeList = cleanInitial.distinctBy { normalizeSinger(it).ifBlank { it.lowercase() } }.take(8)
            addAll(activeList)
        }
    }

    LaunchedEffect(initialParticipants) {
        val cleanInitial = initialParticipants.map { it.trim() }.filter { it.isNotBlank() }
        val activeList = cleanInitial.distinctBy { normalizeSinger(it).ifBlank { it.lowercase() } }.take(8)
        if (participants.toList() != activeList) {
            participants.clear()
            participants.addAll(activeList)
        }
    }

    var rouletteState by remember { mutableStateOf(RouletteState.IDLE) }
    var selectedSinger by remember { mutableStateOf("") }
    var selectedChallenge by remember { mutableStateOf<RouletteChallenge?>(null) }
    var selectedSong by remember { mutableStateOf<SongItem?>(null) }
    var selectedDare by remember { mutableStateOf<RouletteDare?>(null) }
    var battlePair by remember { mutableStateOf<Pair<String, String>?>(null) }

    // Wheel rotation animation (Singer Wheel)
    val singerRotation = remember { Animatable(0f) }
    // Wheel rotation animation (Challenge / Dare Wheel)
    val challengeRotation = remember { Animatable(0f) }

    val spinButtonFocusRequester = remember { FocusRequester() }
    val actionButtonFocusRequester = remember { FocusRequester() }

    // Reset state on game mode change
    fun selectGameMode(mode: PartyGameMode) {
        currentMode = mode
        rouletteState = RouletteState.IDLE
        selectedSinger = ""
        selectedChallenge = null
        selectedSong = null
        selectedDare = null
        battlePair = null
    }

    LaunchedEffect(initialGameMode) {
        if (initialGameMode != PartyGameMode.MENU && currentMode != initialGameMode) {
            selectGameMode(initialGameMode)
        }
    }

    // 1. Singer Picker Spin
    fun spinSingerPicker() {
        if (participants.isEmpty()) {
            showAddPlayerDialog = true
            return
        }
        if (rouletteState == RouletteState.SPINNING_SINGER) return
        coroutineScope.launch {
            rouletteState = RouletteState.SPINNING_SINGER
            val singerIndex = Random.nextInt(participants.size)
            selectedSinger = participants[singerIndex]

            val sliceDeg = 360f / participants.size
            val targetAngle = (360f * 6) + (360f - (singerIndex * sliceDeg) - (sliceDeg / 2f))

            singerRotation.snapTo(0f)
            singerRotation.animateTo(
                targetValue = targetAngle,
                animationSpec = tween(durationMillis = 2600, easing = FastOutSlowInEasing)
            )

            rouletteState = RouletteState.REVEALED
            onPlayCheerSound()
            delay(100L)
            try { actionButtonFocusRequester.requestFocus() } catch (_: Exception) {}
        }
    }

    // 2. Mystery Song Spin
    fun spinMysterySong() {
        if (rouletteState == RouletteState.SPINNING_CHALLENGE) return
        coroutineScope.launch {
            rouletteState = RouletteState.SPINNING_CHALLENGE
            val challenges = DEFAULT_ROULETTE_CHALLENGES
            val challengeIndex = Random.nextInt(challenges.size)
            val challenge = challenges[challengeIndex]
            selectedChallenge = challenge

            val challengeSliceDeg = 360f / challenges.size
            val targetAngle = (360f * 5) + (360f - (challengeIndex * challengeSliceDeg) - (challengeSliceDeg / 2f))

            challengeRotation.snapTo(0f)
            challengeRotation.animateTo(
                targetValue = targetAngle,
                animationSpec = tween(durationMillis = 2400, easing = FastOutSlowInEasing)
            )

            val candidateSongs = if (challenge.keywords.isNotEmpty() && allSongs.isNotEmpty()) {
                val matches = allSongs.filter { s ->
                    val t = s.title.lowercase(Locale.ROOT)
                    val a = s.artist.lowercase(Locale.ROOT)
                    challenge.keywords.any { kw -> t.contains(kw) || a.contains(kw) }
                }
                if (matches.isNotEmpty()) matches else allSongs
            } else {
                allSongs
            }

            selectedSong = if (candidateSongs.isNotEmpty()) {
                candidateSongs.random()
            } else {
                SongItem(
                    id = "roulette_fallback",
                    title = "Mystery Videoke Hit",
                    artist = "Popular Artist",
                    uriString = "",
                    songNumber = 1001
                )
            }
            rouletteState = RouletteState.REVEALED
            onPlayCheerSound()
            delay(100L)
            try { actionButtonFocusRequester.requestFocus() } catch (_: Exception) {}
        }
    }

    // 3. Tagay o Birit (Dare Spin)
    fun spinPartyDare() {
        if (rouletteState == RouletteState.SPINNING_CHALLENGE) return
        coroutineScope.launch {
            rouletteState = RouletteState.SPINNING_CHALLENGE
            val dareIndex = Random.nextInt(BARKADA_DARES.size)
            selectedDare = BARKADA_DARES[dareIndex]

            val sliceDeg = 360f / BARKADA_DARES.size
            val targetAngle = (360f * 5) + (360f - (dareIndex * sliceDeg) - (sliceDeg / 2f))

            challengeRotation.snapTo(0f)
            challengeRotation.animateTo(
                targetValue = targetAngle,
                animationSpec = tween(durationMillis = 2400, easing = FastOutSlowInEasing)
            )

            rouletteState = RouletteState.REVEALED
            onPlayCheerSound()
            delay(100L)
            try { actionButtonFocusRequester.requestFocus() } catch (_: Exception) {}
        }
    }

    // 4. 1v1 Battle Spin
    fun spinBattlePair() {
        if (participants.size < 2) {
            showAddPlayerDialog = true
            return
        }
        if (rouletteState == RouletteState.SPINNING_SINGER) return
        coroutineScope.launch {
            rouletteState = RouletteState.SPINNING_SINGER
            val shuffled = participants.shuffled()
            val s1 = shuffled[0]
            val s2 = shuffled[1]
            battlePair = s1 to s2

            singerRotation.snapTo(0f)
            singerRotation.animateTo(
                targetValue = 360f * 6 + 180f,
                animationSpec = tween(durationMillis = 2600, easing = FastOutSlowInEasing)
            )

            rouletteState = RouletteState.REVEALED
            onPlayCheerSound()
            delay(100L)
            try { actionButtonFocusRequester.requestFocus() } catch (_: Exception) {}
        }
    }

    // 5. All-In Grand Roulette Spin
    fun spinAllInRoulette() {
        if (participants.isEmpty()) {
            showAddPlayerDialog = true
            return
        }
        if (rouletteState != RouletteState.IDLE && rouletteState != RouletteState.REVEALED) return
        coroutineScope.launch {
            rouletteState = RouletteState.SPINNING_SINGER
            selectedSong = null
            selectedChallenge = null
            selectedDare = null

            val singerIndex = Random.nextInt(participants.size)
            selectedSinger = participants[singerIndex]

            val sliceDeg = 360f / participants.size
            val targetSingerAngle = (360f * 6) + (360f - (singerIndex * sliceDeg) - (sliceDeg / 2f))

            singerRotation.snapTo(0f)
            singerRotation.animateTo(
                targetValue = targetSingerAngle,
                animationSpec = tween(durationMillis = 2600, easing = FastOutSlowInEasing)
            )

            rouletteState = RouletteState.SPINNING_CHALLENGE
            val challenges = DEFAULT_ROULETTE_CHALLENGES
            val challengeIndex = Random.nextInt(challenges.size)
            val challenge = challenges[challengeIndex]
            selectedChallenge = challenge

            val challengeSliceDeg = 360f / challenges.size
            val targetChallengeAngle = (360f * 5) + (360f - (challengeIndex * challengeSliceDeg) - (challengeSliceDeg / 2f))

            challengeRotation.snapTo(0f)
            challengeRotation.animateTo(
                targetValue = targetChallengeAngle,
                animationSpec = tween(durationMillis = 2400, easing = FastOutSlowInEasing)
            )

            val candidateSongs = if (challenge.keywords.isNotEmpty() && allSongs.isNotEmpty()) {
                val matches = allSongs.filter { s ->
                    val t = s.title.lowercase(Locale.ROOT)
                    val a = s.artist.lowercase(Locale.ROOT)
                    challenge.keywords.any { kw -> t.contains(kw) || a.contains(kw) }
                }
                if (matches.isNotEmpty()) matches else allSongs
            } else {
                allSongs
            }

            selectedSong = if (candidateSongs.isNotEmpty()) {
                candidateSongs.random()
            } else {
                SongItem(
                    id = "roulette_fallback",
                    title = "Mystery Videoke Hit",
                    artist = "Popular Artist",
                    uriString = "",
                    songNumber = 1001
                )
            }
            selectedDare = BARKADA_DARES.random()

            rouletteState = RouletteState.REVEALED
            onPlayCheerSound()
            delay(100L)
            try { actionButtonFocusRequester.requestFocus() } catch (_: Exception) {}
        }
    }

    fun triggerCurrentModeSpin() {
        when (currentMode) {
            PartyGameMode.MENU -> {}
            PartyGameMode.SINGER_PICKER, PartyGameMode.MYSTERY_SONG -> spinSingerPicker()
            PartyGameMode.PARTY_DARE -> spinPartyDare()
            PartyGameMode.BATTLE_1V1 -> spinBattlePair()
            PartyGameMode.ALL_IN_ROULETTE -> spinAllInRoulette()
        }
    }

    LaunchedEffect(autoSpinTrigger) {
        if (autoSpinTrigger > 0L) {
            delay(180L)
            triggerCurrentModeSpin()
        }
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false
        )
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xE6080B14))
                .padding(if (isLandscape) 14.dp else 10.dp)
                .onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.type == KeyEventType.KeyDown &&
                        (keyEvent.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_BACK ||
                         keyEvent.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_ESCAPE)) {
                        onDismissRequest()
                        true
                    } else false
                },
            contentAlignment = Alignment.Center
        ) {
            val maxW = maxWidth

            Box(
                modifier = Modifier
                    .width(if (isLandscape) minOf(maxW * 0.92f, 880.dp) else minOf(maxW * 0.96f, 440.dp))
                    .wrapContentHeight()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF0F1424))
                    .border(1.5.dp, currentMode.accentColor.copy(alpha = 0.8f), RoundedCornerShape(20.dp))
                    .shadow(24.dp, RoundedCornerShape(20.dp), spotColor = currentMode.accentColor)
            ) {
                Column(modifier = Modifier.wrapContentHeight()) {
                    // Top Header Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color(0xFF131A2F),
                                        Color(0xFF1E2640),
                                        Color(0xFF131A2F)
                                    )
                                )
                            )
                            .border(BorderStroke(1.dp, Color(0xFF283750)))
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (currentMode != PartyGameMode.MENU) {
                                // Back to Game Menu Button
                                val backInteraction = remember { MutableInteractionSource() }
                                val isBackFocused by backInteraction.collectIsFocusedAsState()
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isBackFocused) NeonCyan.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.08f))
                                        .border(1.dp, if (isBackFocused) NeonCyan else Color(0xFF334155), RoundedCornerShape(8.dp))
                                        .clickable(interactionSource = backInteraction, indication = null) {
                                            selectGameMode(PartyGameMode.MENU)
                                        }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = if (isBackFocused) NeonCyan else TextWhite, modifier = Modifier.size(16.dp))
                                        Text(text = "GAME MENU", color = if (isBackFocused) NeonCyan else TextWhite, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            Text(text = currentMode.emoji, fontSize = 18.sp)
                            Text(
                                text = if (currentMode == PartyGameMode.MENU) "BOS-SING PARTY ARCADE" else currentMode.title.uppercase(),
                                color = currentMode.accentColor,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Black,
                                fontFamily = PoppinsFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // How to Play Tagalog button
                            val howToPlayInteraction = remember { MutableInteractionSource() }
                            val isHowToPlayFocused by howToPlayInteraction.collectIsFocusedAsState()
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isHowToPlayFocused) NeonCyan.copy(alpha = 0.25f) else Color(0x2200E5FF))
                                    .border(1.dp, if (isHowToPlayFocused) NeonCyan else Color(0xFF00E5FF), RoundedCornerShape(8.dp))
                                    .clickable(interactionSource = howToPlayInteraction, indication = null) {
                                        howToPlayMode = if (currentMode == PartyGameMode.MENU) PartyGameMode.SINGER_PICKER else currentMode
                                        showHowToPlayDialog = true
                                    }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text(text = "❓ PAANO LARUIN", color = NeonCyan, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            }

                            // Close button
                            val closeInteraction = remember { MutableInteractionSource() }
                            val isCloseFocused by closeInteraction.collectIsFocusedAsState()
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(if (isCloseFocused) Color.White.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.08f))
                                    .border(1.dp, if (isCloseFocused) NeonCyan else Color.Transparent, CircleShape)
                                    .clickable(interactionSource = closeInteraction, indication = null) { onDismissRequest() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Close",
                                    tint = if (isCloseFocused) NeonCyan else TextWhite,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // Main Content: Hub Menu OR Specific Game Mode
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        if (currentMode == PartyGameMode.MENU) {
                            PartyGameHubMenu(
                                isLandscape = isLandscape,
                                participantsCount = participants.size,
                                onSelectMode = { mode -> selectGameMode(mode) },
                                onHowToPlay = { mode ->
                                    howToPlayMode = mode
                                    showHowToPlayDialog = true
                                },
                                onAddPlayerClick = { showAddPlayerDialog = true }
                            )
                        } else {
                            // Game Arena (Wheel on Left, Details & Actions on Right)
                            GameArenaView(
                                mode = currentMode,
                                isLandscape = isLandscape,
                                state = rouletteState,
                                participants = participants,
                                challenges = DEFAULT_ROULETTE_CHALLENGES,
                                selectedSinger = selectedSinger,
                                selectedChallenge = selectedChallenge,
                                selectedSong = selectedSong,
                                selectedDare = selectedDare,
                                battlePair = battlePair,
                                singerRotation = singerRotation.value,
                                challengeRotation = challengeRotation.value,
                                spinFocusRequester = spinButtonFocusRequester,
                                actionFocusRequester = actionButtonFocusRequester,
                                onSpin = { triggerCurrentModeSpin() },
                                onHowToPlay = { mode ->
                                    howToPlayMode = mode
                                    showHowToPlayDialog = true
                                },
                                onAddPlayerClick = { showAddPlayerDialog = true },
                                onRemoveParticipant = { nameToRemove ->
                                    participants.removeAll { normalizeSinger(it) == normalizeSinger(nameToRemove) }
                                    onRemoveParticipant?.invoke(nameToRemove)
                                },
                                onReserveSong = { song, singer, dare ->
                                    onReserveSongForSinger(song, singer, dare)
                                    onDismissRequest()
                                },
                                onPlaySongNow = { song, singer, dare ->
                                    onPlaySongNow(song, singer, dare)
                                    onDismissRequest()
                                },
                                onStartBattle = { s1, s2 ->
                                    onStartBattle?.invoke(s1, s2)
                                    onDismissRequest()
                                },
                                onDismissRequest = onDismissRequest
                            )
                        }
                    }
                }
            }
        }
    }

    if (showHowToPlayDialog) {
        HowToPlayTagalogModal(
            mode = howToPlayMode,
            onDismiss = { showHowToPlayDialog = false }
        )
    }

    // Modal to manually add contestant
    if (showAddPlayerDialog) {
        AlertDialog(
            onDismissRequest = {
                showAddPlayerDialog = false
                newPlayerInput = ""
                addPlayerError = null
            },
            title = {
                Text("➕ Add Active Contestant", color = NeonCyan, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Enter the player or singer name to add to the party roster:",
                        color = TextMuted,
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = newPlayerInput,
                        onValueChange = {
                            newPlayerInput = it
                            addPlayerError = null
                        },
                        placeholder = { Text("e.g. Mike, Queen Diva, Bossing...") },
                        singleLine = true,
                        isError = addPlayerError != null,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (addPlayerError != null) {
                        Text(
                            text = addPlayerError!!,
                            color = Color(0xFFFF5252),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = newPlayerInput.trim()
                    if (clean.isBlank()) {
                        addPlayerError = "Singer name cannot be empty!"
                        return@TextButton
                    }
                    val norm = normalizeSinger(clean)
                    participants.removeAll { normalizeSinger(it) == norm }
                    val tag = if (clean.startsWith("🎤")) clean else "🎤 $clean"
                    participants.add(tag)
                    onAddParticipant?.invoke(clean)
                    showAddPlayerDialog = false
                    newPlayerInput = ""
                    addPlayerError = null
                }) {
                    Text("ADD PLAYER", color = NeonGold, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showAddPlayerDialog = false
                    newPlayerInput = ""
                    addPlayerError = null
                }) {
                    Text("CANCEL", color = TextMuted)
                }
            }
        )
    }
}

/**
 * Game Selection Hub Window Panel.
 */
@Composable
private fun PartyGameHubMenu(
    isLandscape: Boolean,
    participantsCount: Int,
    onSelectMode: (PartyGameMode) -> Unit,
    onHowToPlay: (PartyGameMode) -> Unit,
    onAddPlayerClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "🎮 CHOOSE YOUR PARTY GAME MODE 🎤",
                color = NeonGold,
                fontSize = 15.sp,
                fontWeight = FontWeight.Black,
                fontFamily = PoppinsFontFamily,
                letterSpacing = 0.8.sp,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Pick a single game for tonight's fun, or challenge the full grand combo!",
                color = TextMuted,
                fontSize = 11.5.sp,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(4.dp))

            if (isLandscape) {
                // Top Row: 3 single games
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        GameModeCard(mode = PartyGameMode.SINGER_PICKER, isLandscape = true, onHowToPlay = onHowToPlay) { onSelectMode(PartyGameMode.SINGER_PICKER) }
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        GameModeCard(mode = PartyGameMode.MYSTERY_SONG, isLandscape = true, onHowToPlay = onHowToPlay) { onSelectMode(PartyGameMode.MYSTERY_SONG) }
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        GameModeCard(mode = PartyGameMode.PARTY_DARE, isLandscape = true, onHowToPlay = onHowToPlay) { onSelectMode(PartyGameMode.PARTY_DARE) }
                    }
                }

                // Bottom Row: 1v1 Battle & All-In Chaos
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        GameModeCard(mode = PartyGameMode.BATTLE_1V1, isLandscape = true, onHowToPlay = onHowToPlay) { onSelectMode(PartyGameMode.BATTLE_1V1) }
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        GameModeCard(mode = PartyGameMode.ALL_IN_ROULETTE, isLandscape = true, onHowToPlay = onHowToPlay) { onSelectMode(PartyGameMode.ALL_IN_ROULETTE) }
                    }
                }
            } else {
                // Portrait Vertical Cards
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PartyGameMode.entries.filter { it != PartyGameMode.MENU }.forEach { mode ->
                        GameModeCard(mode = mode, isLandscape = false, onHowToPlay = onHowToPlay) { onSelectMode(mode) }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Contestants status bar at bottom
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF131A2F))
                .border(1.dp, Color(0xFF283750), RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(text = "👥 Active Contestants:", color = NeonCyan, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                Text(text = "$participantsCount registered", color = TextWhite, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF1E2842))
                    .border(1.dp, NeonCyan.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                    .clickable { onAddPlayerClick() }
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(text = "➕ Add Contestant", color = NeonCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * Interactive D-Pad Focusable Game Mode Card.
 */
@Composable
private fun GameModeCard(
    mode: PartyGameMode,
    isLandscape: Boolean,
    onHowToPlay: (PartyGameMode) -> Unit,
    onSelect: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val isFocused by interaction.collectIsFocusedAsState()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (isLandscape) 175.dp else 145.dp)
            .scale(if (isFocused) 1.03f else 1.0f)
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.verticalGradient(
                    listOf(
                        mode.accentColor.copy(alpha = if (isFocused) 0.35f else 0.16f),
                        Color(0xFF101626)
                    )
                )
            )
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) NeonCyan else mode.accentColor.copy(alpha = 0.5f),
                shape = RoundedCornerShape(16.dp)
            )
            .shadow(if (isFocused) 18.dp else 6.dp, RoundedCornerShape(16.dp), spotColor = mode.accentColor)
            .focusable(interactionSource = interaction)
            .clickable(interactionSource = interaction, indication = null) { onSelect() }
            .padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(mode.accentColor.copy(alpha = 0.22f))
                    .border(0.8.dp, mode.accentColor.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = mode.badge,
                    color = mode.accentColor,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
            }
            Text(text = mode.emoji, fontSize = 24.sp)
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = mode.title,
                color = TextWhite,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Black,
                fontFamily = PoppinsFontFamily
            )
            Text(
                text = mode.subtitle,
                color = mode.accentColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = mode.description,
                color = TextMuted,
                fontSize = 10.sp,
                lineHeight = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0x2200E5FF))
                    .border(0.8.dp, NeonCyan, RoundedCornerShape(6.dp))
                    .clickable { onHowToPlay(mode) }
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "❓ PAANO LARUIN",
                    color = NeonCyan,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = "PLAY NOW ▶",
                color = if (isFocused) NeonGold else mode.accentColor,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.5.sp
            )
        }
    }
}

/**
 * Game Arena layout rendering the wheel on left and details/actions on right.
 */
@Composable
private fun GameArenaView(
    mode: PartyGameMode,
    isLandscape: Boolean,
    state: RouletteState,
    participants: List<String>,
    challenges: List<RouletteChallenge>,
    selectedSinger: String,
    selectedChallenge: RouletteChallenge?,
    selectedSong: SongItem?,
    selectedDare: RouletteDare?,
    battlePair: Pair<String, String>?,
    singerRotation: Float,
    challengeRotation: Float,
    spinFocusRequester: FocusRequester,
    actionFocusRequester: FocusRequester,
    onSpin: () -> Unit,
    onHowToPlay: (PartyGameMode) -> Unit,
    onAddPlayerClick: () -> Unit,
    onRemoveParticipant: (String) -> Unit,
    onReserveSong: (SongItem, String, RouletteDare?) -> Unit,
    onPlaySongNow: (SongItem, String, RouletteDare?) -> Unit,
    onStartBattle: (String, String) -> Unit,
    onDismissRequest: () -> Unit
) {
    if (isLandscape) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Wheel Zone (Centered Wheel)
            Box(
                modifier = Modifier
                    .weight(1.0f)
                    .wrapContentHeight(),
                contentAlignment = Alignment.Center
            ) {
                RouletteWheelView(
                    mode = mode,
                    isLandscape = true,
                    state = state,
                    participants = participants,
                    challenges = challenges,
                    singerRotation = singerRotation,
                    challengeRotation = challengeRotation
                )
            }

            // Right Details & Action Zone (Centered)
            Column(
                modifier = Modifier
                    .weight(1.15f)
                    .wrapContentHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (mode == PartyGameMode.SINGER_PICKER || mode == PartyGameMode.BATTLE_1V1 || mode == PartyGameMode.ALL_IN_ROULETTE) {
                    ParticipantChipsRow(
                        participants = participants,
                        selectedSinger = selectedSinger,
                        isSpinning = state == RouletteState.SPINNING_SINGER,
                        onAddPlayerClick = onAddPlayerClick,
                        onRemoveParticipant = onRemoveParticipant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }

                if (state == RouletteState.REVEALED) {
                    when (mode) {
                        PartyGameMode.SINGER_PICKER, PartyGameMode.MYSTERY_SONG -> {
                            SingerPickerRevealCard(
                                singer = selectedSinger,
                                onPickSongbook = onDismissRequest,
                                onSpinAgain = onSpin,
                                actionFocusRequester = actionFocusRequester
                            )
                        }
                        PartyGameMode.PARTY_DARE -> {
                            PartyDareRevealCard(
                                dare = selectedDare ?: BARKADA_DARES.first(),
                                onAccept = onDismissRequest,
                                onSpinAgain = onSpin,
                                actionFocusRequester = actionFocusRequester
                            )
                        }
                        PartyGameMode.BATTLE_1V1 -> {
                            BattlePairRevealCard(
                                s1 = battlePair?.first ?: "Singer 1",
                                s2 = battlePair?.second ?: "Singer 2",
                                onStartBattle = { onStartBattle(battlePair?.first ?: "Singer 1", battlePair?.second ?: "Singer 2") },
                                onSpinAgain = onSpin,
                                actionFocusRequester = actionFocusRequester
                            )
                        }
                        PartyGameMode.ALL_IN_ROULETTE -> {
                            WinnerRevealCard(
                                singer = selectedSinger,
                                challenge = selectedChallenge ?: DEFAULT_ROULETTE_CHALLENGES.first(),
                                song = selectedSong ?: SongItem(id = "fb", title = "Mystery Hit", artist = "Popular Artist", uriString = ""),
                                dare = selectedDare,
                                onReserve = { onReserveSong(selectedSong!!, selectedSinger, selectedDare) },
                                onPlayNow = { onPlaySongNow(selectedSong!!, selectedSinger, selectedDare) },
                                onSpinAgain = onSpin,
                                reserveFocusRequester = actionFocusRequester
                            )
                        }
                        PartyGameMode.MENU -> {}
                    }
                } else {
                    ModeIdleCard(
                        mode = mode,
                        state = state,
                        hasParticipants = participants.isNotEmpty(),
                        participantsCount = participants.size,
                        onSpin = onSpin,
                        onAddParticipant = onAddPlayerClick,
                        spinFocusRequester = spinFocusRequester,
                        onHowToPlay = onHowToPlay
                    )
                }
            }
        }
    } else {
        // Portrait Layout
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                RouletteWheelView(
                    mode = mode,
                    isLandscape = false,
                    state = state,
                    participants = participants,
                    challenges = challenges,
                    singerRotation = singerRotation,
                    challengeRotation = challengeRotation
                )
            }

            if (mode == PartyGameMode.SINGER_PICKER || mode == PartyGameMode.BATTLE_1V1 || mode == PartyGameMode.ALL_IN_ROULETTE) {
                ParticipantChipsRow(
                    participants = participants,
                    selectedSinger = selectedSinger,
                    isSpinning = state == RouletteState.SPINNING_SINGER,
                    onAddPlayerClick = onAddPlayerClick,
                    onRemoveParticipant = onRemoveParticipant
                )
            }

            if (state == RouletteState.REVEALED) {
                when (mode) {
                    PartyGameMode.SINGER_PICKER, PartyGameMode.MYSTERY_SONG -> {
                        SingerPickerRevealCard(
                            singer = selectedSinger,
                            onPickSongbook = onDismissRequest,
                            onSpinAgain = onSpin,
                            actionFocusRequester = actionFocusRequester
                        )
                    }
                    PartyGameMode.PARTY_DARE -> {
                        PartyDareRevealCard(
                            dare = selectedDare ?: BARKADA_DARES.first(),
                            onAccept = onDismissRequest,
                            onSpinAgain = onSpin,
                            actionFocusRequester = actionFocusRequester
                        )
                    }
                    PartyGameMode.BATTLE_1V1 -> {
                        BattlePairRevealCard(
                            s1 = battlePair?.first ?: "Singer 1",
                            s2 = battlePair?.second ?: "Singer 2",
                            onStartBattle = { onStartBattle(battlePair?.first ?: "Singer 1", battlePair?.second ?: "Singer 2") },
                            onSpinAgain = onSpin,
                            actionFocusRequester = actionFocusRequester
                        )
                    }
                    PartyGameMode.ALL_IN_ROULETTE -> {
                        WinnerRevealCard(
                            singer = selectedSinger,
                            challenge = selectedChallenge ?: DEFAULT_ROULETTE_CHALLENGES.first(),
                            song = selectedSong ?: SongItem(id = "fb", title = "Mystery Hit", artist = "Popular Artist", uriString = ""),
                            dare = selectedDare,
                            onReserve = { onReserveSong(selectedSong!!, selectedSinger, selectedDare) },
                            onPlayNow = { onPlaySongNow(selectedSong!!, selectedSinger, selectedDare) },
                            onSpinAgain = onSpin,
                            reserveFocusRequester = actionFocusRequester
                        )
                    }
                    PartyGameMode.MENU -> {}
                }
            } else {
                ModeIdleCard(
                    mode = mode,
                    state = state,
                    hasParticipants = participants.isNotEmpty(),
                    participantsCount = participants.size,
                    onSpin = onSpin,
                    onAddParticipant = onAddPlayerClick,
                    spinFocusRequester = spinFocusRequester,
                    onHowToPlay = onHowToPlay
                )
            }
        }
    }
}

/**
 * Visual Canvas rendering the spinning neon roulette wheel.
 */
@Composable
private fun RouletteWheelView(
    mode: PartyGameMode,
    isLandscape: Boolean = false,
    state: RouletteState,
    participants: List<String>,
    challenges: List<RouletteChallenge>,
    singerRotation: Float,
    challengeRotation: Float
) {
    val isSingerSpin = when (mode) {
        PartyGameMode.SINGER_PICKER, PartyGameMode.BATTLE_1V1 -> true
        PartyGameMode.MYSTERY_SONG, PartyGameMode.PARTY_DARE -> false
        PartyGameMode.ALL_IN_ROULETTE -> state == RouletteState.IDLE || state == RouletteState.SPINNING_SINGER
        PartyGameMode.MENU -> true
    }

    val rotation = if (isSingerSpin) singerRotation else challengeRotation
    val itemCount = when {
        isSingerSpin -> participants.size
        mode == PartyGameMode.PARTY_DARE -> BARKADA_DARES.size
        else -> challenges.size
    }

    val sliceColors = remember {
        listOf(
            NeonCyan,
            NeonPink,
            NeonGold,
            NeonGreen,
            Color(0xFFFF9100),
            ElectricBlue,
            Color(0xFFB388FF),
            Color(0xFFFF5252)
        )
    }

    val wheelDp = if (isLandscape) 240.dp else 220.dp
    val centerHubSize = if (isLandscape) 64.dp else 56.dp
    val pointerSize = if (isLandscape) 26.dp else 22.dp
    val emojiSize = if (isLandscape) 24.sp else 18.sp

    Box(
        modifier = Modifier.size(wheelDp),
        contentAlignment = Alignment.Center
    ) {
        // Outer Glowing Ring
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(
                            mode.accentColor.copy(alpha = 0.35f),
                            Color(0x00FFD700)
                        )
                    )
                )
        )

        // The Spinning Wheel Canvas
        Canvas(
            modifier = Modifier
                .fillMaxSize(0.92f)
                .rotate(rotation)
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension / 2f
            val safeCount = itemCount.coerceAtLeast(1)
            val sweepAngle = 360f / safeCount

            if (itemCount == 0) {
                drawCircle(color = Color(0xFF161E33), radius = radius)
                drawCircle(color = mode.accentColor.copy(alpha = 0.5f), radius = radius, style = Stroke(width = 3.dp.toPx()))
            } else {
                for (i in 0 until itemCount) {
                    val startAngle = i * sweepAngle
                    val color = sliceColors[i % sliceColors.size]

                    drawArc(
                        color = color.copy(alpha = 0.88f),
                        startAngle = startAngle,
                        sweepAngle = sweepAngle,
                        useCenter = true,
                        size = Size(radius * 2, radius * 2),
                        topLeft = Offset(center.x - radius, center.y - radius)
                    )

                    drawArc(
                        color = Color.White.copy(alpha = 0.4f),
                        startAngle = startAngle,
                        sweepAngle = sweepAngle,
                        useCenter = true,
                        style = Stroke(width = 2.dp.toPx()),
                        size = Size(radius * 2, radius * 2),
                        topLeft = Offset(center.x - radius, center.y - radius)
                    )
                }

                // Outer Wheel Border
                drawCircle(color = mode.accentColor, radius = radius, style = Stroke(width = 5.dp.toPx()))
            }
        }

        // Center Hub
        Box(
            modifier = Modifier
                .size(centerHubSize)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(
                            mode.accentColor,
                            Color(0xFF201608),
                            Color(0xFF0F1424)
                        )
                    )
                )
                .border(3.dp, Color.White, CircleShape)
                .shadow(16.dp, CircleShape, spotColor = mode.accentColor),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = mode.emoji,
                fontSize = emojiSize
            )
        }

        // Top Fixed Pointer Arrow
        Canvas(
            modifier = Modifier
                .size(pointerSize)
                .align(Alignment.TopCenter)
        ) {
            val path = Path().apply {
                moveTo(size.width / 2f, size.height)
                lineTo(0f, 0f)
                lineTo(size.width, 0f)
                close()
            }
            drawPath(path = path, color = mode.accentColor)
            drawPath(path = path, color = Color.White, style = Stroke(width = 2.dp.toPx()))
        }
    }
}

/**
 * Contestant Chips Row.
 */
@Composable
private fun ParticipantChipsRow(
    participants: List<String>,
    selectedSinger: String,
    isSpinning: Boolean,
    onAddPlayerClick: () -> Unit,
    onRemoveParticipant: ((String) -> Unit)? = null
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = "👥 ACTIVE CONTESTANTS (${participants.size})",
                color = NeonCyan,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF1E2842))
                    .border(1.dp, NeonCyan.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                    .clickable { onAddPlayerClick() }
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "➕ Add",
                    color = NeonCyan,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (participants.isEmpty()) {
            Text(
                text = "No players registered yet. Scan QR or tap '➕ Add' to join!",
                color = TextMuted,
                fontSize = 11.sp,
                fontStyle = FontStyle.Italic
            )
        } else {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                participants.forEach { name ->
                    val isChosen = selectedSinger.equals(name, ignoreCase = true)
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                when {
                                    isChosen -> NeonGold.copy(alpha = 0.35f)
                                    isSpinning -> Color.White.copy(alpha = 0.06f)
                                    else -> Color(0xFF161E33)
                                }
                            )
                            .border(
                                width = if (isChosen) 1.5.dp else 0.8.dp,
                                color = if (isChosen) NeonGold else Color(0xFF283750),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = name,
                            color = if (isChosen) NeonGold else TextWhite.copy(alpha = 0.85f),
                            fontSize = 11.sp,
                            fontWeight = if (isChosen) FontWeight.Black else FontWeight.Medium
                        )
                        if (!isSpinning && onRemoveParticipant != null) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.12f))
                                    .clickable { onRemoveParticipant(name) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "✕",
                                    color = Color(0xFFFF5252),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Idle card tailored for each game mode.
 */
@Composable
private fun ModeIdleCard(
    mode: PartyGameMode,
    state: RouletteState,
    hasParticipants: Boolean,
    participantsCount: Int,
    onSpin: () -> Unit,
    onAddParticipant: () -> Unit,
    spinFocusRequester: FocusRequester,
    onHowToPlay: (PartyGameMode) -> Unit
) {
    val isSpinning = state == RouletteState.SPINNING_SINGER || state == RouletteState.SPINNING_CHALLENGE
    val spinInteraction = remember { MutableInteractionSource() }
    val isSpinFocused by spinInteraction.collectIsFocusedAsState()

    val needsSingers = mode == PartyGameMode.SINGER_PICKER || mode == PartyGameMode.ALL_IN_ROULETTE
    val needsBattlePair = mode == PartyGameMode.BATTLE_1V1

    val isReady = when {
        needsBattlePair -> participantsCount >= 2
        needsSingers -> hasParticipants
        else -> true
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF131A2F))
            .border(1.2.dp, mode.accentColor.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = when {
                isSpinning -> "SPINNING THE WHEEL OF FATE... 🌪️"
                needsBattlePair && participantsCount < 2 -> "NEED 2+ ACTIVE CONTESTANTS FOR 1V1 ⚔️"
                needsSingers && !hasParticipants -> "NO CONTESTANTS REGISTERED YET 🎤"
                mode == PartyGameMode.SINGER_PICKER -> "SINO ANG TAYA SA MIC? 🎤"
                mode == PartyGameMode.MYSTERY_SONG -> "BLIND PICK SONG CHALLENGE 🎵"
                mode == PartyGameMode.PARTY_DARE -> "TAGAY O BIRIT: PARTY DARES 🍺"
                mode == PartyGameMode.BATTLE_1V1 -> "1V1 KARAOKE BATTLE FACE-OFF ⚔️"
                else -> "ALL-IN GRAND ROULETTE 🎰"
            },
            color = if (isSpinning) NeonGold else TextWhite,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Text(
            text = when {
                isSpinning -> "Deciding fate for tonight's party..."
                needsBattlePair && participantsCount < 2 -> "Scan QR code on your phone or tap below to register at least 2 singers!"
                needsSingers && !hasParticipants -> "Scan QR on your smartphone or tap '➕ Add' to register players!"
                mode == PartyGameMode.SINGER_PICKER -> "Spin to pick who performs next! The winner gets to pick their own song freely."
                mode == PartyGameMode.MYSTERY_SONG -> "Spin for a surprise category and receive a random hit song from catalog!"
                mode == PartyGameMode.PARTY_DARE -> "Spin for a fun barkada dare, funny performance condition, or penalty shot!"
                mode == PartyGameMode.BATTLE_1V1 -> "Randomly select 2 active players to sing head-to-head for audience votes!"
                else -> "Full party combo: Singer + Genre Category + Surprise Song + Barkada Dare!"
            },
            color = TextMuted,
            fontSize = 11.5.sp,
            textAlign = TextAlign.Center
        )

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0x2200E5FF))
                .border(1.dp, NeonCyan, RoundedCornerShape(8.dp))
                .clickable { onHowToPlay(mode) }
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                text = "❓ PAANO LARUIN (Tagalog Guide)",
                color = NeonCyan,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // Spin Button
        Box(
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .height(48.dp)
                .scale(if (isSpinFocused) 1.05f else 1.0f)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    Brush.horizontalGradient(
                        when {
                            isSpinning -> listOf(Color(0xFF283750), Color(0xFF283750))
                            !isReady -> listOf(Color(0xFF1E2842), Color(0xFF2B3A5A))
                            else -> listOf(mode.accentColor.copy(alpha = 0.85f), mode.accentColor)
                        }
                    )
                )
                .border(
                    if (isSpinFocused) 2.dp else 1.2.dp,
                    if (isSpinFocused) Color.White else mode.accentColor,
                    RoundedCornerShape(14.dp)
                )
                .shadow(16.dp, RoundedCornerShape(14.dp), spotColor = mode.accentColor)
                .focusRequester(spinFocusRequester)
                .focusable(enabled = !isSpinning, interactionSource = spinInteraction)
                .clickable(enabled = !isSpinning, interactionSource = spinInteraction, indication = null) {
                    if (!isReady) onAddParticipant() else onSpin()
                },
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Casino,
                    contentDescription = "Spin",
                    tint = if (isSpinning || !isReady) TextMuted else Color(0xFF0F1424),
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = when {
                        isSpinning -> "SPINNING..."
                        !isReady -> "➕ ADD CONTESTANT"
                        mode == PartyGameMode.SINGER_PICKER -> "SPIN FOR SINGER! 👤"
                        mode == PartyGameMode.MYSTERY_SONG -> "SPIN FOR SONG! 🎵"
                        mode == PartyGameMode.PARTY_DARE -> "SPIN FOR DARE! 🍺"
                        mode == PartyGameMode.BATTLE_1V1 -> "ROLL BATTLE PAIR! ⚔️"
                        else -> "SPIN THE ROULETTE! 🎡"
                    },
                    color = if (isSpinning || !isReady) TextMuted else Color(0xFF0F1424),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = PoppinsFontFamily,
                    letterSpacing = 0.8.sp
                )
            }
        }
    }
}

/**
 * 1. Singer Picker Reveal Card.
 */
@Composable
private fun SingerPickerRevealCard(
    singer: String,
    onPickSongbook: () -> Unit,
    onSpinAgain: () -> Unit,
    actionFocusRequester: FocusRequester
) {
    val pickInteraction = remember { MutableInteractionSource() }
    val isPickFocused by pickInteraction.collectIsFocusedAsState()

    val spinAgainInteraction = remember { MutableInteractionSource() }
    val isSpinAgainFocused by spinAgainInteraction.collectIsFocusedAsState()

    AnimatedVisibility(
        visible = true,
        enter = fadeIn(tween(400)) + scaleIn(tween(400))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF2A2007), Color(0xFF141A29))))
                .border(1.5.dp, NeonGold, RoundedCornerShape(18.dp))
                .shadow(24.dp, RoundedCornerShape(18.dp), spotColor = NeonGold)
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(NeonGold.copy(alpha = 0.25f))
                    .border(1.dp, NeonGold, RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 3.dp)
            ) {
                Text(text = "👑 SINGER OF FATE! 🎤", color = NeonGold, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
            }

            Text(
                text = singer,
                color = TextWhite,
                fontSize = 24.sp,
                fontWeight = FontWeight.Black,
                fontFamily = PoppinsFontFamily,
                textAlign = TextAlign.Center
            )

            Text(
                text = "Ikaw na ang susunod na taya sa microphone! Pumili ka na ng paborito mong kanta sa songbook. 🏆",
                color = Color(0xFFFFD700),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .scale(if (isPickFocused) 1.05f else 1.0f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFFFF9100), Color(0xFFFFD700))))
                        .border(if (isPickFocused) 2.dp else 1.dp, if (isPickFocused) Color.White else NeonGold, RoundedCornerShape(10.dp))
                        .focusRequester(actionFocusRequester)
                        .focusable(interactionSource = pickInteraction)
                        .clickable(interactionSource = pickInteraction, indication = null) { onPickSongbook() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "📖 PUMILI SA SONGBOOK", color = Color(0xFF0F1424), fontSize = 12.5.sp, fontWeight = FontWeight.Black)
                }

                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .scale(if (isSpinAgainFocused) 1.08f else 1.0f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF161E33))
                        .border(if (isSpinAgainFocused) 2.dp else 1.dp, if (isSpinAgainFocused) NeonGold else Color(0xFF334155), RoundedCornerShape(10.dp))
                        .focusable(interactionSource = spinAgainInteraction)
                        .clickable(interactionSource = spinAgainInteraction, indication = null) { onSpinAgain() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(imageVector = Icons.Filled.Refresh, contentDescription = "Spin Again", tint = NeonGold, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

/**
 * 2. Mystery Song Reveal Card.
 */
@Composable
private fun MysterySongRevealCard(
    challenge: RouletteChallenge,
    song: SongItem,
    onReserve: () -> Unit,
    onPlayNow: () -> Unit,
    onSpinAgain: () -> Unit,
    actionFocusRequester: FocusRequester
) {
    val reserveInteraction = remember { MutableInteractionSource() }
    val isReserveFocused by reserveInteraction.collectIsFocusedAsState()

    val playInteraction = remember { MutableInteractionSource() }
    val isPlayFocused by playInteraction.collectIsFocusedAsState()

    val spinAgainInteraction = remember { MutableInteractionSource() }
    val isSpinAgainFocused by spinAgainInteraction.collectIsFocusedAsState()

    AnimatedVisibility(
        visible = true,
        enter = fadeIn(tween(400)) + scaleIn(tween(400))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF082218), Color(0xFF141A29))))
                .border(1.5.dp, NeonGreen, RoundedCornerShape(18.dp))
                .shadow(24.dp, RoundedCornerShape(18.dp), spotColor = NeonGreen)
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(NeonGreen.copy(alpha = 0.25f))
                    .border(1.dp, NeonGreen, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                Text(text = "🌟 BOSSING GOT TALENT 🎤 • ${challenge.title.uppercase()}", color = NeonGreen, fontSize = 11.sp, fontWeight = FontWeight.Black)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF0C1322))
                    .border(1.dp, Color(0xFF24324D), RoundedCornerShape(12.dp))
                    .padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (song.songNumber != null) {
                    Text(text = "#${song.songNumber.toString().padStart(6, '0')}", color = NeonCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Text(text = song.title, color = TextWhite, fontSize = 16.sp, fontWeight = FontWeight.Black, fontFamily = PoppinsFontFamily, textAlign = TextAlign.Center)
                Text(text = song.artist, color = TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
            }

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .scale(if (isReserveFocused) 1.05f else 1.0f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFF00796B), Color(0xFF00B4D8))))
                        .border(if (isReserveFocused) 2.dp else 1.dp, if (isReserveFocused) Color.White else NeonCyan, RoundedCornerShape(10.dp))
                        .focusRequester(actionFocusRequester)
                        .focusable(interactionSource = reserveInteraction)
                        .clickable(interactionSource = reserveInteraction, indication = null) { onReserve() },
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Text(text = "RESERVE", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .scale(if (isPlayFocused) 1.05f else 1.0f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFFC2185B), Color(0xFFE91E63))))
                        .border(if (isPlayFocused) 2.dp else 1.dp, if (isPlayFocused) Color.White else NeonPink, RoundedCornerShape(10.dp))
                        .focusable(interactionSource = playInteraction)
                        .clickable(interactionSource = playInteraction, indication = null) { onPlayNow() },
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(imageVector = Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Text(text = "SING NOW!", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .scale(if (isSpinAgainFocused) 1.08f else 1.0f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF161E33))
                        .border(if (isSpinAgainFocused) 2.dp else 1.dp, if (isSpinAgainFocused) NeonGreen else Color(0xFF334155), RoundedCornerShape(10.dp))
                        .focusable(interactionSource = spinAgainInteraction)
                        .clickable(interactionSource = spinAgainInteraction, indication = null) { onSpinAgain() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(imageVector = Icons.Filled.Refresh, contentDescription = "Spin Again", tint = NeonGreen, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/**
 * 3. Party Dare Reveal Card.
 */
@Composable
private fun PartyDareRevealCard(
    dare: RouletteDare,
    onAccept: () -> Unit,
    onSpinAgain: () -> Unit,
    actionFocusRequester: FocusRequester
) {
    val acceptInteraction = remember { MutableInteractionSource() }
    val isAcceptFocused by acceptInteraction.collectIsFocusedAsState()

    val spinAgainInteraction = remember { MutableInteractionSource() }
    val isSpinAgainFocused by spinAgainInteraction.collectIsFocusedAsState()

    AnimatedVisibility(
        visible = true,
        enter = fadeIn(tween(400)) + scaleIn(tween(400))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF2C0A0A), Color(0xFF141A29))))
                .border(1.5.dp, Color(0xFFFF5252), RoundedCornerShape(18.dp))
                .shadow(24.dp, RoundedCornerShape(18.dp), spotColor = Color(0xFFFF5252))
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFFFF5252).copy(alpha = 0.25f))
                    .border(1.dp, Color(0xFFFF5252), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 3.dp)
            ) {
                Text(text = "🍺 BARKADA DARE & PENALTY 🎯", color = Color(0xFFFF5252), fontSize = 11.sp, fontWeight = FontWeight.Black)
            }

            Text(
                text = dare.title,
                color = Color(0xFFFFD700),
                fontSize = 18.sp,
                fontWeight = FontWeight.Black,
                fontFamily = PoppinsFontFamily,
                textAlign = TextAlign.Center
            )

            Text(
                text = dare.description,
                color = TextWhite,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF200C0C))
                    .border(1.dp, Color(0xFF4A1818), RoundedCornerShape(10.dp))
                    .padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(text = "🎯 TARGET SCORE: ${dare.targetScore} PTS", color = Color(0xFFFFD700), fontSize = 11.sp, fontWeight = FontWeight.Black)
                Text(text = "🍺 Below ${dare.targetScore} pts: ${dare.penaltyDesc}", color = Color(0xFFFF8A80), fontSize = 10.5.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .scale(if (isAcceptFocused) 1.05f else 1.0f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFFFF5252), Color(0xFFFF9100))))
                        .border(if (isAcceptFocused) 2.dp else 1.dp, if (isAcceptFocused) Color.White else Color(0xFFFF5252), RoundedCornerShape(10.dp))
                        .focusRequester(actionFocusRequester)
                        .focusable(interactionSource = acceptInteraction)
                        .clickable(interactionSource = acceptInteraction, indication = null) { onAccept() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "🔥 ACCEPT DARE & SING!", color = Color(0xFF0F1424), fontSize = 12.5.sp, fontWeight = FontWeight.Black)
                }

                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .scale(if (isSpinAgainFocused) 1.08f else 1.0f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF161E33))
                        .border(if (isSpinAgainFocused) 2.dp else 1.dp, if (isSpinAgainFocused) Color(0xFFFF5252) else Color(0xFF334155), RoundedCornerShape(10.dp))
                        .focusable(interactionSource = spinAgainInteraction)
                        .clickable(interactionSource = spinAgainInteraction, indication = null) { onSpinAgain() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(imageVector = Icons.Filled.Refresh, contentDescription = "Spin Again", tint = Color(0xFFFF5252), modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

/**
 * 4. 1v1 Battle Pair Reveal Card.
 */
@Composable
private fun BattlePairRevealCard(
    s1: String,
    s2: String,
    onStartBattle: () -> Unit,
    onSpinAgain: () -> Unit,
    actionFocusRequester: FocusRequester
) {
    val battleInteraction = remember { MutableInteractionSource() }
    val isBattleFocused by battleInteraction.collectIsFocusedAsState()

    val spinAgainInteraction = remember { MutableInteractionSource() }
    val isSpinAgainFocused by spinAgainInteraction.collectIsFocusedAsState()

    AnimatedVisibility(
        visible = true,
        enter = fadeIn(tween(400)) + scaleIn(tween(400))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF2C1605), Color(0xFF141A29))))
                .border(1.5.dp, Color(0xFFFF9100), RoundedCornerShape(18.dp))
                .shadow(24.dp, RoundedCornerShape(18.dp), spotColor = Color(0xFFFF9100))
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFFFF9100).copy(alpha = 0.25f))
                    .border(1.dp, Color(0xFFFF9100), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 3.dp)
            ) {
                Text(text = "⚔️ 1V1 KARAOKE BATTLE! 🥊", color = Color(0xFFFF9100), fontSize = 11.sp, fontWeight = FontWeight.Black)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = s1, color = NeonGold, fontSize = 18.sp, fontWeight = FontWeight.Black)
                Text(text = "⚡ VS ⚡", color = Color(0xFFFF5252), fontSize = 16.sp, fontWeight = FontWeight.Black)
                Text(text = s2, color = NeonCyan, fontSize = 18.sp, fontWeight = FontWeight.Black)
            }

            Text(
                text = "Magtapatan sa stage! Ang live audience sa smartphone ang boboto kung sinong nagwagi!",
                color = TextMuted,
                fontSize = 11.5.sp,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .scale(if (isBattleFocused) 1.05f else 1.0f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFFFF9100), Color(0xFFFF5252))))
                        .border(if (isBattleFocused) 2.dp else 1.dp, if (isBattleFocused) Color.White else Color(0xFFFF9100), RoundedCornerShape(10.dp))
                        .focusRequester(actionFocusRequester)
                        .focusable(interactionSource = battleInteraction)
                        .clickable(interactionSource = battleInteraction, indication = null) { onStartBattle() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "⚔️ START 1V1 BATTLE!", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Black)
                }

                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .scale(if (isSpinAgainFocused) 1.08f else 1.0f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF161E33))
                        .border(if (isSpinAgainFocused) 2.dp else 1.dp, if (isSpinAgainFocused) Color(0xFFFF9100) else Color(0xFF334155), RoundedCornerShape(10.dp))
                        .focusable(interactionSource = spinAgainInteraction)
                        .clickable(interactionSource = spinAgainInteraction, indication = null) { onSpinAgain() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(imageVector = Icons.Filled.Refresh, contentDescription = "Spin Again", tint = Color(0xFFFF9100), modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

/**
 * 5. Grand Reveal Card (All-In Combo).
 */
@Composable
private fun WinnerRevealCard(
    singer: String,
    challenge: RouletteChallenge,
    song: SongItem,
    dare: RouletteDare? = null,
    onReserve: () -> Unit,
    onPlayNow: () -> Unit,
    onSpinAgain: () -> Unit,
    reserveFocusRequester: FocusRequester
) {
    val reserveInteraction = remember { MutableInteractionSource() }
    val isReserveFocused by reserveInteraction.collectIsFocusedAsState()

    val playInteraction = remember { MutableInteractionSource() }
    val isPlayFocused by playInteraction.collectIsFocusedAsState()

    val spinAgainInteraction = remember { MutableInteractionSource() }
    val isSpinAgainFocused by spinAgainInteraction.collectIsFocusedAsState()

    AnimatedVisibility(
        visible = true,
        enter = fadeIn(tween(400)) + scaleIn(tween(400))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF261D07), Color(0xFF171B2B))))
                .border(1.5.dp, NeonGold, RoundedCornerShape(18.dp))
                .shadow(24.dp, RoundedCornerShape(18.dp), spotColor = NeonGold)
                .padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(NeonGold.copy(alpha = 0.25f))
                    .border(1.dp, NeonGold, RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 3.dp)
            ) {
                Text(text = "👑 CHOSEN SINGER: $singer", color = NeonGold, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 0.8.sp)
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(challenge.color.copy(alpha = 0.2f))
                    .border(1.dp, challenge.color, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(text = "${challenge.emoji} ${challenge.title.uppercase()}", color = challenge.color, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0F1424))
                    .border(1.dp, Color(0xFF283750), RoundedCornerShape(10.dp))
                    .padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (song.songNumber != null) {
                    Text(text = "#${song.songNumber.toString().padStart(6, '0')}", color = NeonCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Text(text = song.title, color = TextWhite, fontSize = 15.sp, fontWeight = FontWeight.Black, fontFamily = PoppinsFontFamily, textAlign = TextAlign.Center)
                Text(text = song.artist, color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
            }

            if (dare != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x33FF9100))
                        .border(1.dp, Color(0xFFFF9100), RoundedCornerShape(10.dp))
                        .padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(text = "🎯 TARGET: ${dare.targetScore} PTS • ${dare.title}", color = Color(0xFFFFD700), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    Text(text = "🍺 Below ${dare.targetScore} pts: ${dare.penaltyDesc}", color = Color(0xFFFF8A80), fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .scale(if (isReserveFocused) 1.05f else 1.0f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFF00796B), Color(0xFF00B4D8))))
                        .border(if (isReserveFocused) 2.dp else 1.dp, if (isReserveFocused) Color.White else NeonCyan, RoundedCornerShape(10.dp))
                        .focusRequester(reserveFocusRequester)
                        .focusable(interactionSource = reserveInteraction)
                        .clickable(interactionSource = reserveInteraction, indication = null) { onReserve() },
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Text(text = "RESERVE", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .scale(if (isPlayFocused) 1.05f else 1.0f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFFC2185B), Color(0xFFE91E63))))
                        .border(if (isPlayFocused) 2.dp else 1.dp, if (isPlayFocused) Color.White else NeonPink, RoundedCornerShape(10.dp))
                        .focusable(interactionSource = playInteraction)
                        .clickable(interactionSource = playInteraction, indication = null) { onPlayNow() },
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(imageVector = Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Text(text = "SING NOW!", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .scale(if (isSpinAgainFocused) 1.08f else 1.0f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF161E33))
                        .border(if (isSpinAgainFocused) 2.dp else 1.dp, if (isSpinAgainFocused) NeonGold else Color(0xFF334155), RoundedCornerShape(10.dp))
                        .focusable(interactionSource = spinAgainInteraction)
                        .clickable(interactionSource = spinAgainInteraction, indication = null) { onSpinAgain() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(imageVector = Icons.Filled.Refresh, contentDescription = "Spin Again", tint = NeonGold, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/**
 * Interactive Tagalog How-To-Play Guide Modal for Party Games.
 */
@Composable
private fun HowToPlayTagalogModal(
    mode: PartyGameMode,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(18.dp))
                .border(1.5.dp, mode.accentColor, RoundedCornerShape(18.dp))
                .onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.type == KeyEventType.KeyDown &&
                        (keyEvent.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_BACK ||
                         keyEvent.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_ESCAPE ||
                         keyEvent.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_ENTER ||
                         keyEvent.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER)) {
                        onDismiss()
                        true
                    } else false
                },
            color = Color(0xFF0F172A)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(text = mode.emoji, fontSize = 22.sp)
                        Text(
                            text = "PAANO LARUIN: ${mode.title.uppercase()}",
                            color = mode.accentColor,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = PoppinsFontFamily
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .clickable { onDismiss() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(imageVector = Icons.Filled.Close, contentDescription = "Close", tint = TextWhite, modifier = Modifier.size(16.dp))
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    mode.tagalogHowToPlay.forEach { step ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF1E293B))
                                .border(1.dp, mode.accentColor.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                .padding(10.dp)
                        ) {
                            Text(
                                text = step,
                                color = TextWhite,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = PoppinsFontFamily,
                                lineHeight = 17.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(mode.accentColor)
                        .clickable { onDismiss() }
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                ) {
                    Text(text = "NAGETS KO NA! 👍", color = Color(0xFF080B12), fontSize = 12.5.sp, fontWeight = FontWeight.Black, fontFamily = PoppinsFontFamily)
                }
            }
        }
    }
}
