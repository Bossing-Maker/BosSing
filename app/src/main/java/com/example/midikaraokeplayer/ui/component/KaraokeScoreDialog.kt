package com.example.midikaraokeplayer.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.midikaraokeplayer.R
import com.example.midikaraokeplayer.model.BattleMatch
import com.example.midikaraokeplayer.ui.theme.DeviceType
import com.example.midikaraokeplayer.ui.theme.KaraokeTheme
import com.example.midikaraokeplayer.ui.theme.NeonCyan
import com.example.midikaraokeplayer.ui.theme.NeonGold
import com.example.midikaraokeplayer.ui.theme.NeonGreen
import com.example.midikaraokeplayer.ui.theme.NeonOrange
import com.example.midikaraokeplayer.ui.theme.NeonPink
import com.example.midikaraokeplayer.ui.theme.PoppinsFontFamily
import kotlinx.coroutines.delay

/**
 * BosSing Karaoke End-of-Song Celebration & Score Screen.
 *
 * Features:
 * - High-energy full BosSing celebration artwork with concert stage & host character.
 * - Floating 3D glowing neon score badge positioned in the upper-right spotlight zone.
 * - Current singer alias highlight badge.
 * - Smooth rolling digit counter animation (0 -> target score).
 * - Two-stage dynamic timer: 6s celebration, then 4s "Up Next" song and singer teaser.
 * - Instant dismiss/advance on tap or Back button.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun KaraokeScoreDialog(
    score: Int,
    songTitle: String,
    initialSingerName: String? = null,
    crowdRatingAverage: Float? = null,
    crowdRatingCount: Int = 0,
    crowdRatingPraise: String = "",
    rouletteChallengeTitle: String? = null,
    rouletteDare: String? = null,
    rouletteTargetScore: Int? = null,
    battleMatch: BattleMatch? = null,
    isDuetBattle: Boolean = false,
    duetSinger1Name: String = "Singer 1",
    duetSinger2Name: String = "Singer 2",
    duetScore1: Int = 0,
    duetScore2: Int = 0,
    hasNextSong: Boolean = false,
    nextSongTitle: String? = null,
    nextSingerName: String? = null,
    isHighScore: Boolean = false,
    onSaveScore: (singerName: String) -> Unit = {},
    onOpenLeaderboard: () -> Unit = {},
    onNextSong: () -> Unit,
    onDismiss: () -> Unit
) {
    // Determine grade details and corresponding BosSing artwork based on score
    val (gradeTitle, gradeColor, scoreDrawableRes) = when {
        score >= 100 -> Triple(
            "PERFECT SCORE!",
            Color(0xFFFFD700), // Golden Yellow
            R.drawable.score_100
        )
        score in 91..99 -> Triple(
            "SUPER SINGER!",
            NeonCyan,
            R.drawable.score_91_99
        )
        score in 81..90 -> Triple(
            "GOOD SINGER!",
            NeonPink,
            R.drawable.score_81_90
        )
        score in 75..80 -> Triple(
            "NICE TRY!",
            NeonOrange,
            R.drawable.score_75_80
        )
        else -> Triple(
            "PRACTICE PA MORE!",
            Color(0xFFFF5252), // Bright Red
            R.drawable.score_00_74
        )
    }

    // Animated score counter: rolls up smoothly to target score (starts at 00)
    val animatedScore = remember { Animatable(0f) }
    LaunchedEffect(score) {
        animatedScore.animateTo(
            targetValue = score.toFloat(),
            animationSpec = tween(durationMillis = 1800, easing = FastOutSlowInEasing)
        )
    }

    // Format score as 2-digit minimum (e.g. "00" for instrumental/zero score, "95", "100")
    val formattedScore = remember(animatedScore.value) {
        val curr = animatedScore.value.toInt().coerceAtLeast(0)
        if (curr < 100) String.format(java.util.Locale.US, "%02d", curr) else "100"
    }

    // Two-stage transition state: revealed at 6 seconds
    var showUpNext by remember { mutableStateOf(false) }

    // 10-second two-stage timer: 6s celebration, then reveal "Up Next" teaser for 4s before advancing
    LaunchedEffect(Unit) {
        delay(6000L)
        showUpNext = true
        delay(4000L)
        onNextSong()
    }

    Dialog(
        onDismissRequest = onNextSong,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false
        )
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF080B14))
                .onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.type == KeyEventType.KeyDown &&
                        (keyEvent.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_BACK ||
                         keyEvent.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_ESCAPE ||
                         keyEvent.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_ENTER ||
                         keyEvent.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER)) {
                        onNextSong()
                        true
                    } else false
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onNextSong() }
        ) {
            val isPortrait = maxHeight > maxWidth

            if (isPortrait) {
                // ==========================================
                // PORTRAIT PHONE MODE (Framed 16:9 Stage)
                // ==========================================
                // 1. Full-screen Ambient Background Glow (Zero Black Bars)
                Image(
                    painter = painterResource(id = scoreDrawableRes),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    alpha = 0.25f
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xFF0A0E1A).copy(alpha = 0.88f),
                                    Color(0xFF0F172A).copy(alpha = 0.55f),
                                    Color(0xFF0A0E1A).copy(alpha = 0.95f)
                                )
                            )
                        )
                )

                // 2. Centered Grand Concert Stage: Praise Ribbon, Framed Stage with Boy & Girl, Singer Tag
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 6.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    // Top Praise Ribbon
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color.Black.copy(alpha = 0.85f),
                                        gradeColor.copy(alpha = 0.40f),
                                        Color.Black.copy(alpha = 0.85f)
                                    )
                                )
                            )
                            .border(1.5.dp, gradeColor, RoundedCornerShape(14.dp))
                            .shadow(16.dp, RoundedCornerShape(14.dp), spotColor = gradeColor)
                            .padding(horizontal = 24.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = gradeTitle,
                            color = gradeColor,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = PoppinsFontFamily,
                            letterSpacing = 1.2.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // 16:9 Stage Window (Wide, prominent hero display, Boy on left, Girl on right, 100% visible)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.98f)
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(18.dp))
                            .border(2.dp, gradeColor.copy(alpha = 0.85f), RoundedCornerShape(18.dp))
                            .shadow(22.dp, RoundedCornerShape(18.dp), spotColor = gradeColor)
                    ) {
                        Image(
                            painter = painterResource(id = scoreDrawableRes),
                            contentDescription = "BosSing Stage Celebration",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )

                        // Center Score Orb between Boy & Girl
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(112.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        listOf(
                                            gradeColor.copy(alpha = 0.75f),
                                            Color(0xFF161928).copy(alpha = 0.94f),
                                            Color(0xFF0A0B12).copy(alpha = 0.98f)
                                        )
                                    )
                                )
                                .border(BorderStroke(3.dp, gradeColor), CircleShape)
                                .shadow(24.dp, CircleShape, spotColor = gradeColor),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = formattedScore,
                                    color = Color.White,
                                    fontSize = 44.sp,
                                    fontWeight = FontWeight.Black,
                                    fontFamily = PoppinsFontFamily,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "POINTS",
                                    color = gradeColor,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    fontFamily = PoppinsFontFamily,
                                    letterSpacing = 2.sp
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Bottom Singer Tag & Up Next Banner
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (battleMatch != null) {
                            BattlePodiumView(battleMatch = battleMatch, isLandscape = false)
                        } else if (!initialSingerName.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.Black.copy(alpha = 0.85f))
                                    .border(1.2.dp, NeonGold.copy(alpha = 0.9f), RoundedCornerShape(10.dp))
                                    .shadow(8.dp, RoundedCornerShape(10.dp), spotColor = NeonGold)
                                    .padding(horizontal = 18.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = "🎤 $initialSingerName",
                                    color = NeonGold,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = PoppinsFontFamily
                                )
                            }
                        }

                        if (crowdRatingCount > 0 && crowdRatingAverage != null) {
                            val formattedRating = String.format(java.util.Locale.US, "%.1f", crowdRatingAverage)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF1E1704).copy(alpha = 0.90f))
                                    .border(1.2.dp, NeonGold, RoundedCornerShape(10.dp))
                                    .shadow(8.dp, RoundedCornerShape(10.dp), spotColor = NeonGold)
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "⭐ $formattedRating / 5.0",
                                        color = NeonGold,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Black,
                                        fontFamily = PoppinsFontFamily
                                    )
                                    Text(
                                        text = "• ($crowdRatingCount Judges) $crowdRatingPraise",
                                        color = Color.White.copy(alpha = 0.92f),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = PoppinsFontFamily
                                    )
                                }
                            }

                            if (crowdRatingAverage >= 3.5f) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF042416).copy(alpha = 0.92f))
                                        .border(1.dp, Color(0xFF00E676), RoundedCornerShape(8.dp))
                                        .padding(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "🌟 3 YESES! YOU'RE GOING TO THE FINALS! 🚀",
                                        color = Color(0xFF00E676),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Black,
                                        fontFamily = PoppinsFontFamily
                                    )
                                }
                            }
                        }

                        if (rouletteTargetScore != null) {
                            val target = rouletteTargetScore
                            val isImmunity = score >= 90
                            val isPassed = score >= target

                            val badgeBg = when {
                                isImmunity -> Color(0xFF2E2004).copy(alpha = 0.95f)
                                isPassed -> Color(0xFF042416).copy(alpha = 0.95f)
                                else -> Color(0xFF2A0808).copy(alpha = 0.95f)
                            }
                            val borderCol = when {
                                isImmunity -> Color(0xFFFFD700)
                                isPassed -> Color(0xFF00E676)
                                else -> Color(0xFFFF1744)
                            }
                            val titleText = when {
                                isImmunity -> "👑 BOSSING IMMUNITY ACHIEVED! ($score pts) 🌟"
                                isPassed -> "🎉 TARGET BEATEN! ($score pts) • LIGTAS KA! 🛡️"
                                else -> "😂 TARGET MISSED! ($score / $target pts)"
                            }
                            val descText = when {
                                isImmunity -> "Master Vocalist! You are safe & choose who drinks or spins next!"
                                isPassed -> "Beat the $target pts target! Safe from the penalty dare!"
                                else -> rouletteDare ?: "Tagay Time! Take 1 penalty shot!"
                            }

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(badgeBg)
                                    .border(1.2.dp, borderCol, RoundedCornerShape(10.dp))
                                    .shadow(8.dp, RoundedCornerShape(10.dp), spotColor = borderCol)
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = titleText,
                                        color = borderCol,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Black,
                                        fontFamily = PoppinsFontFamily,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = descText,
                                        color = Color.White.copy(alpha = 0.92f),
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = PoppinsFontFamily,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }

                        if (isDuetBattle) {
                            Spacer(modifier = Modifier.height(8.dp))
                            DuetBattleScoreCard(
                                s1Name = duetSinger1Name,
                                s2Name = duetSinger2Name,
                                s1Score = duetScore1,
                                s2Score = duetScore2,
                                isLandscape = false
                            )
                        }

                        AnimatedVisibility(
                            visible = showUpNext,
                            enter = fadeIn(tween(500)) + slideInVertically(
                                initialOffsetY = { it / 2 },
                                animationSpec = tween(500)
                            )
                        ) {
                            UpNextBanner(hasNextSong, nextSongTitle, nextSingerName)
                        }
                    }
                }
            } else {
                // ==========================================
                // LANDSCAPE MODE (TV & Horizontal Phone)
                // ==========================================
                val configuration = LocalConfiguration.current
                val isTv = KaraokeTheme.deviceType == DeviceType.TV ||
                    configuration.screenHeightDp >= 520 ||
                    configuration.screenWidthDp >= 960

                val orbSize = if (isTv) 260.dp else 140.dp
                val scoreFontSize = if (isTv) 110.sp else 58.sp
                val pointsFontSize = if (isTv) 22.sp else 12.sp
                val pointsLetterSpacing = if (isTv) 3.5.sp else 2.5.sp
                val gradeTitleFontSize = if (isTv) 24.sp else 15.sp
                val gradeTitlePaddingH = if (isTv) 28.dp else 18.dp
                val gradeTitlePaddingV = if (isTv) 10.dp else 6.dp
                val gradeTitleCorner = if (isTv) 16.dp else 12.dp
                val gradeTitleBorder = if (isTv) 2.5.dp else 1.5.dp
                val orbBorderWidth = if (isTv) 6.dp else 3.5.dp
                val orbShadowElevation = if (isTv) 42.dp else 24.dp
                val singerFontSize = if (isTv) 20.sp else 13.sp
                val singerPaddingH = if (isTv) 22.dp else 14.dp
                val singerPaddingV = if (isTv) 8.dp else 5.dp
                val itemSpacing = if (isTv) 14.dp else 10.dp

                // 1. Ambient Backdrop Glow (Fills 100% of screen -> Zero black side bars!)
                Image(
                    painter = painterResource(id = scoreDrawableRes),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    alpha = 0.25f
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xFF0A0E1A).copy(alpha = 0.85f),
                                    Color(0xFF0F172A).copy(alpha = 0.50f),
                                    Color(0xFF0A0E1A).copy(alpha = 0.90f)
                                )
                            )
                        )
                )

                // 2. Responsive Celebration Artwork (100% Fit without cropping)
                Image(
                    painter = painterResource(id = scoreDrawableRes),
                    contentDescription = "BosSing Karaoke Celebration",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxHeight(0.94f)
                        .fillMaxWidth(0.96f)
                        .align(Alignment.Center)
                )

                // 2. Centered Floating 3D Glowing Score Badge (Between Boy & Girl)
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(gradeTitleCorner))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color.Black.copy(alpha = 0.85f),
                                        gradeColor.copy(alpha = 0.40f),
                                        Color.Black.copy(alpha = 0.85f)
                                    )
                                )
                            )
                            .border(gradeTitleBorder, gradeColor, RoundedCornerShape(gradeTitleCorner))
                            .shadow(if (isTv) 22.dp else 14.dp, RoundedCornerShape(gradeTitleCorner), spotColor = gradeColor)
                            .padding(horizontal = gradeTitlePaddingH, vertical = gradeTitlePaddingV)
                    ) {
                        Text(
                            text = gradeTitle,
                            color = gradeColor,
                            fontSize = gradeTitleFontSize,
                            fontWeight = FontWeight.Black,
                            fontFamily = PoppinsFontFamily,
                            letterSpacing = 1.2.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(itemSpacing))

                    Box(
                        modifier = Modifier
                            .size(orbSize)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    listOf(
                                        gradeColor.copy(alpha = 0.65f),
                                        Color(0xFF161928).copy(alpha = 0.94f),
                                        Color(0xFF0A0B12).copy(alpha = 0.98f)
                                    )
                                )
                            )
                            .border(BorderStroke(orbBorderWidth, gradeColor), CircleShape)
                            .shadow(orbShadowElevation, CircleShape, spotColor = gradeColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = formattedScore,
                                color = Color.White,
                                fontSize = scoreFontSize,
                                fontWeight = FontWeight.Black,
                                fontFamily = PoppinsFontFamily,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "POINTS",
                                color = gradeColor,
                                fontSize = pointsFontSize,
                                fontWeight = FontWeight.Black,
                                fontFamily = PoppinsFontFamily,
                                letterSpacing = pointsLetterSpacing
                            )
                        }
                    }

                    if (isDuetBattle) {
                        Spacer(modifier = Modifier.height(itemSpacing))
                        DuetBattleScoreCard(
                            s1Name = duetSinger1Name,
                            s2Name = duetSinger2Name,
                            s1Score = duetScore1,
                            s2Score = duetScore2,
                            isLandscape = true
                        )
                    } else if (battleMatch != null) {
                        Spacer(modifier = Modifier.height(itemSpacing))
                        BattlePodiumView(battleMatch = battleMatch, isLandscape = true)
                    } else if (!initialSingerName.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(itemSpacing))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(if (isTv) 14.dp else 10.dp))
                                .background(Color.Black.copy(alpha = 0.88f))
                                .border(if (isTv) 2.dp else 1.2.dp, NeonGold.copy(alpha = 0.9f), RoundedCornerShape(if (isTv) 14.dp else 10.dp))
                                .shadow(if (isTv) 12.dp else 8.dp, RoundedCornerShape(if (isTv) 14.dp else 10.dp), spotColor = NeonGold)
                                .padding(horizontal = singerPaddingH, vertical = singerPaddingV)
                        ) {
                            Text(
                                text = "🎤 $initialSingerName",
                                color = NeonGold,
                                fontSize = singerFontSize,
                                fontWeight = FontWeight.Bold,
                                fontFamily = PoppinsFontFamily
                            )
                        }
                    }

                    if (crowdRatingCount > 0 && crowdRatingAverage != null) {
                        Spacer(modifier = Modifier.height(itemSpacing / 2))
                        val formattedRating = String.format(java.util.Locale.US, "%.1f", crowdRatingAverage)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(if (isTv) 14.dp else 10.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            Color(0xFF2E2005).copy(alpha = 0.92f),
                                            Color(0xFF4A3408).copy(alpha = 0.95f),
                                            Color(0xFF2E2005).copy(alpha = 0.92f)
                                        )
                                    )
                                )
                                .border(if (isTv) 2.dp else 1.2.dp, NeonGold, RoundedCornerShape(if (isTv) 14.dp else 10.dp))
                                .shadow(if (isTv) 14.dp else 8.dp, RoundedCornerShape(if (isTv) 14.dp else 10.dp), spotColor = NeonGold)
                                .padding(horizontal = singerPaddingH + 4.dp, vertical = singerPaddingV)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "⭐ $formattedRating / 5.0",
                                    color = NeonGold,
                                    fontSize = singerFontSize,
                                    fontWeight = FontWeight.Black,
                                    fontFamily = PoppinsFontFamily
                                )
                                Text(
                                    text = "• ($crowdRatingCount Judges) $crowdRatingPraise",
                                    color = Color.White.copy(alpha = 0.92f),
                                    fontSize = (singerFontSize.value - 2).sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = PoppinsFontFamily
                                )
                            }
                        }
                    }

                    if (rouletteTargetScore != null) {
                        Spacer(modifier = Modifier.height(itemSpacing / 2))
                        val target = rouletteTargetScore
                        val isImmunity = score >= 90
                        val isPassed = score >= target

                        val badgeBg = when {
                            isImmunity -> Color(0xFF2E2004).copy(alpha = 0.95f)
                            isPassed -> Color(0xFF042416).copy(alpha = 0.95f)
                            else -> Color(0xFF2A0808).copy(alpha = 0.95f)
                        }
                        val borderCol = when {
                            isImmunity -> Color(0xFFFFD700)
                            isPassed -> Color(0xFF00E676)
                            else -> Color(0xFFFF1744)
                        }
                        val titleText = when {
                            isImmunity -> "👑 BOSSING IMMUNITY ACHIEVED! ($score pts) 🌟"
                            isPassed -> "🎉 TARGET BEATEN! ($score pts) • LIGTAS KA! 🛡️"
                            else -> "😂 TARGET MISSED! ($score / $target pts)"
                        }
                        val descText = when {
                            isImmunity -> "Master Vocalist! You are safe & choose who drinks or spins next!"
                            isPassed -> "Beat the $target pts target! Safe from the penalty dare!"
                            else -> rouletteDare ?: "Tagay Time! Take 1 penalty shot!"
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(if (isTv) 14.dp else 10.dp))
                                .background(badgeBg)
                                .border(if (isTv) 2.dp else 1.2.dp, borderCol, RoundedCornerShape(if (isTv) 14.dp else 10.dp))
                                .shadow(if (isTv) 14.dp else 8.dp, RoundedCornerShape(if (isTv) 14.dp else 10.dp), spotColor = borderCol)
                                .padding(horizontal = singerPaddingH + 4.dp, vertical = singerPaddingV)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = titleText,
                                    color = borderCol,
                                    fontSize = singerFontSize,
                                    fontWeight = FontWeight.Black,
                                    fontFamily = PoppinsFontFamily,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = descText,
                                    color = Color.White.copy(alpha = 0.92f),
                                    fontSize = (singerFontSize.value - 2).sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = PoppinsFontFamily,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                // 3. Up Next Teaser Banner (Bottom Center)
                AnimatedVisibility(
                    visible = showUpNext,
                    enter = fadeIn(tween(500)) + slideInVertically(
                        initialOffsetY = { it / 2 },
                        animationSpec = tween(500)
                    ),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 20.dp, start = 16.dp, end = 16.dp)
                ) {
                    UpNextBanner(hasNextSong, nextSongTitle, nextSingerName)
                }
            }
        }
    }
}

@Composable
private fun UpNextBanner(
    hasNextSong: Boolean,
    nextSongTitle: String?,
    nextSingerName: String?
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF0F172A).copy(alpha = 0.95f),
                        Color(0xFF080C16).copy(alpha = 0.98f)
                    )
                )
            )
            .border(
                BorderStroke(1.5.dp, NeonCyan.copy(alpha = 0.85f)),
                RoundedCornerShape(14.dp)
            )
            .shadow(16.dp, RoundedCornerShape(14.dp), spotColor = NeonCyan)
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        if (hasNextSong && !nextSongTitle.isNullOrBlank()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "⏭️ UP NEXT:",
                        color = NeonCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = PoppinsFontFamily,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "\"$nextSongTitle\"",
                        color = Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = PoppinsFontFamily,
                        maxLines = 1
                    )
                }
                if (!nextSingerName.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "🎤 Singer: $nextSingerName  •  Get Ready!",
                        color = NeonGold,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = PoppinsFontFamily
                    )
                } else {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Starting in a few seconds... Get Ready!",
                        color = Color(0xFF8F9CAE),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = PoppinsFontFamily
                    )
                }
            }
        } else {
            Text(
                text = "🎶 QUEUE EMPTY • Scan QR or Dial a Song to Sing Next!",
                color = NeonCyan,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = PoppinsFontFamily
            )
        }
    }
}

/**
 * Grand Vocal Battle Podium showing Singer 1 vs Singer 2 scores and crowd votes.
 */
@Composable
private fun BattlePodiumView(
    battleMatch: BattleMatch,
    isLandscape: Boolean
) {
    val singer1Win = battleMatch.winnerIndex == 1
    val singer2Win = battleMatch.winnerIndex == 2

    Column(
        modifier = Modifier.fillMaxWidth(if (isLandscape) 0.88f else 0.98f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        val winnerTitle = when {
            singer1Win -> "👑 WINNER: ${battleMatch.singer1.uppercase()}! 🏆"
            singer2Win -> "👑 WINNER: ${battleMatch.singer2.uppercase()}! 🏆"
            else -> "🤝 EPIC DUEL! IT'S A TIE!"
        }
        val winnerColor = when {
            singer1Win -> Color(0xFFFF5252)
            singer2Win -> Color(0xFF00B0FF)
            else -> NeonGold
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF141926).copy(alpha = 0.95f))
                .border(1.5.dp, winnerColor, RoundedCornerShape(12.dp))
                .shadow(12.dp, RoundedCornerShape(12.dp), spotColor = winnerColor)
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Text(
                text = winnerTitle,
                color = winnerColor,
                fontSize = if (isLandscape) 14.sp else 12.sp,
                fontWeight = FontWeight.Black,
                fontFamily = PoppinsFontFamily,
                letterSpacing = 0.5.sp
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF260D12).copy(alpha = 0.9f))
                    .border(
                        if (singer1Win) 2.dp else 1.dp,
                        if (singer1Win) Color(0xFFFF5252) else Color(0xFF5A1E26),
                        RoundedCornerShape(10.dp)
                    )
                    .padding(8.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "🔴 ${battleMatch.singer1}",
                        color = Color(0xFFFF8A80),
                        fontSize = if (isLandscape) 13.sp else 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = PoppinsFontFamily,
                        maxLines = 1
                    )
                    Text(
                        text = "${battleMatch.score1} PTS",
                        color = if (singer1Win) Color(0xFFFFD700) else Color.White,
                        fontSize = if (isLandscape) 18.sp else 15.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = PoppinsFontFamily
                    )
                    Text(
                        text = "🔥 ${battleMatch.votes1} Votes",
                        color = Color(0xFF8F9CAE),
                        fontSize = 10.sp
                    )
                }
            }

            Text(
                text = "VS",
                color = NeonGold,
                fontSize = if (isLandscape) 16.sp else 13.sp,
                fontWeight = FontWeight.Black,
                fontFamily = PoppinsFontFamily
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF091C2E).copy(alpha = 0.9f))
                    .border(
                        if (singer2Win) 2.dp else 1.dp,
                        if (singer2Win) Color(0xFF00B0FF) else Color(0xFF1E3A5A),
                        RoundedCornerShape(10.dp)
                    )
                    .padding(8.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "🔵 ${battleMatch.singer2}",
                        color = Color(0xFF80D8FF),
                        fontSize = if (isLandscape) 13.sp else 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = PoppinsFontFamily,
                        maxLines = 1
                    )
                    Text(
                        text = "${battleMatch.score2} PTS",
                        color = if (singer2Win) Color(0xFFFFD700) else Color.White,
                        fontSize = if (isLandscape) 18.sp else 15.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = PoppinsFontFamily
                    )
                    Text(
                        text = "🔥 ${battleMatch.votes2} Votes",
                        color = Color(0xFF8F9CAE),
                        fontSize = 10.sp
                    )
                }
            }
        }
    }
}

/**
 * Responsive Dual Scorecard Overlay for 2-Singer Duet Battle.
 */
@Composable
private fun DuetBattleScoreCard(
    s1Name: String,
    s2Name: String,
    s1Score: Int,
    s2Score: Int,
    isLandscape: Boolean
) {
    val winnerName = when {
        s1Score > s2Score -> s1Name
        s2Score > s1Score -> s2Name
        else -> "IT'S A TIE!"
    }
    val winnerColor = when {
        s1Score > s2Score -> NeonCyan
        s2Score > s1Score -> NeonGold
        else -> NeonGreen
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF0F172A).copy(alpha = 0.95f))
            .border(1.5.dp, winnerColor, RoundedCornerShape(14.dp))
            .shadow(12.dp, RoundedCornerShape(14.dp), spotColor = winnerColor)
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(winnerColor.copy(alpha = 0.25f))
                .border(1.dp, winnerColor, RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            Text(
                text = if (s1Score == s2Score) "🤝 PERFECT DUET TIE! 🎤" else "👑 BATTLE CHAMPION: ${winnerName.uppercase()}! 🏆",
                color = winnerColor,
                fontSize = if (isLandscape) 14.sp else 11.5.sp,
                fontWeight = FontWeight.Black,
                fontFamily = PoppinsFontFamily
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Singer 1 Card
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF1E293B))
                    .border(1.2.dp, NeonCyan, RoundedCornerShape(10.dp))
                    .padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = "🔴 $s1Name", color = NeonCyan, fontSize = if (isLandscape) 15.sp else 12.sp, fontWeight = FontWeight.Bold, fontFamily = PoppinsFontFamily)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(text = "$s1Score", color = Color.White, fontSize = if (isLandscape) 28.sp else 22.sp, fontWeight = FontWeight.Black, fontFamily = PoppinsFontFamily)
                    Text(text = "POINTS", color = NeonCyan, fontSize = 9.sp, fontWeight = FontWeight.Bold, fontFamily = PoppinsFontFamily)
                }
            }

            // Singer 2 Card
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF1E293B))
                    .border(1.2.dp, NeonGold, RoundedCornerShape(10.dp))
                    .padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = "🔵 $s2Name", color = NeonGold, fontSize = if (isLandscape) 15.sp else 12.sp, fontWeight = FontWeight.Bold, fontFamily = PoppinsFontFamily)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(text = "$s2Score", color = Color.White, fontSize = if (isLandscape) 28.sp else 22.sp, fontWeight = FontWeight.Black, fontFamily = PoppinsFontFamily)
                    Text(text = "POINTS", color = NeonGold, fontSize = 9.sp, fontWeight = FontWeight.Bold, fontFamily = PoppinsFontFamily)
                }
            }
        }
    }
}
