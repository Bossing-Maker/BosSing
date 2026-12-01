package com.example.midikaraokeplayer.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.midikaraokeplayer.model.LeaderboardEntry
import com.example.midikaraokeplayer.model.ScoringDifficulty
import com.example.midikaraokeplayer.ui.theme.KaraokeSurfaceVariant
import com.example.midikaraokeplayer.ui.theme.NeonCyan
import com.example.midikaraokeplayer.ui.theme.NeonGold
import com.example.midikaraokeplayer.ui.theme.NeonGreen
import com.example.midikaraokeplayer.ui.theme.NeonPink
import com.example.midikaraokeplayer.ui.theme.PoppinsFontFamily
import com.example.midikaraokeplayer.ui.theme.TextMuted
import com.example.midikaraokeplayer.ui.theme.TextWhite
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * BosSing Party Battle Leaderboard & Vocalist Hall of Fame Dialog.
 *
 * Displays:
 * - 🏆 Top 10 All-Time Highest Scoring Singers
 * - 🥇🥈🥉 Podium presentation for Top 3 with Gold, Silver, and Bronze neon badges
 * - Rank, Singer Nickname, Song Title, Score, Difficulty, and Date
 * - Full Android TV D-Pad navigation with focus glow & scale animations
 */
@Composable
fun KaraokeLeaderboardDialog(
    entries: List<LeaderboardEntry>,
    currentSongTitle: String? = null,
    onResetAll: () -> Unit = {},
    onDismissRequest: () -> Unit
) {
    var selectedFilterIndex by remember { mutableIntStateOf(0) } // 0: Top 10 All-Time, 1: Current Song
    var showResetConfirmDialog by remember { mutableStateOf(false) }

    val filteredEntries = remember(entries, selectedFilterIndex, currentSongTitle) {
        if (selectedFilterIndex == 1 && !currentSongTitle.isNullOrBlank()) {
            val q = currentSongTitle.trim().lowercase()
            entries.filter { it.songTitle.trim().lowercase() == q }.take(10)
        } else {
            entries.take(10)
        }
    }

    val top3 = filteredEntries.take(3)
    val ranks4to10 = if (filteredEntries.size > 3) filteredEntries.drop(3) else emptyList()

    if (showResetConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showResetConfirmDialog = false },
            containerColor = KaraokeSurfaceVariant,
            shape = RoundedCornerShape(16.dp),
            title = {
                Text(
                    text = "Reset All Scores?",
                    color = TextWhite,
                    fontWeight = FontWeight.Bold,
                    fontFamily = PoppinsFontFamily
                )
            },
            text = {
                Text(
                    text = "This will permanently clear and reset all recorded party battle and vocalist scores in the Hall of Fame.",
                    color = TextMuted,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onResetAll()
                        showResetConfirmDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonPink)
                ) {
                    Text("Reset All", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showResetConfirmDialog = false }) {
                    Text("Cancel", color = TextWhite)
                }
            }
        )
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.90f)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF0F121C))
                .border(
                    BorderStroke(
                        2.dp,
                        Brush.linearGradient(listOf(NeonGold, NeonCyan, NeonPink, NeonGold))
                    ),
                    RoundedCornerShape(20.dp)
                )
                .shadow(24.dp, RoundedCornerShape(20.dp), spotColor = NeonGold)
                .padding(20.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header Row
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
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(NeonGold.copy(alpha = 0.2f))
                                .border(1.5.dp, NeonGold, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.EmojiEvents,
                                contentDescription = null,
                                tint = NeonGold,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        Column {
                            Text(
                                text = "BOS-SING HALL OF FAME",
                                color = NeonGold,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Black,
                                fontFamily = PoppinsFontFamily,
                                letterSpacing = 1.sp
                            )
                            Text(
                                text = "Party Battle Leaderboard & Vocalist Records",
                                color = TextWhite.copy(alpha = 0.7f),
                                fontSize = 11.5.sp,
                                fontFamily = PoppinsFontFamily
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismissRequest,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Filter Tabs (All-Time vs Current Song)
                if (!currentSongTitle.isNullOrBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val filterOptions = listOf("🏆 All-Time Top 10", "🎵 \"$currentSongTitle\"")
                        filterOptions.forEachIndexed { index, title ->
                            val isSelected = selectedFilterIndex == index
                            var isTabFocused by remember { mutableStateOf(false) }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .scale(if (isTabFocused) 1.04f else 1.0f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        when {
                                            isTabFocused -> NeonCyan.copy(alpha = 0.40f)
                                            isSelected -> NeonGold.copy(alpha = 0.25f)
                                            else -> Color.White.copy(alpha = 0.05f)
                                        }
                                    )
                                    .border(
                                        if (isTabFocused) 2.dp else if (isSelected) 1.2.dp else 0.5.dp,
                                        if (isTabFocused) Color.White else if (isSelected) NeonGold else Color.White.copy(alpha = 0.12f),
                                        RoundedCornerShape(8.dp)
                                    )
                                    .onFocusChanged { isTabFocused = it.isFocused }
                                    .focusable()
                                    .clickable { selectedFilterIndex = index },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = title,
                                    color = if (isSelected) NeonGold else TextWhite.copy(alpha = 0.8f),
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Scrollable Content
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Top 3 Podium
                    if (top3.isNotEmpty()) {
                        item(key = "podium_section", contentType = "podium") {
                            PodiumSection(top3 = top3)
                        }
                    }

                    // Remaining Ranks 4 to 10
                    if (ranks4to10.isNotEmpty()) {
                        item(key = "runners_up_header", contentType = "header") {
                            Text(
                                text = "RUNNERS-UP (RANKS 4 - 10)",
                                color = NeonCyan,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                            )
                        }

                        itemsIndexed(
                            items = ranks4to10,
                            key = { index, entry -> "${entry.dateEpochMs}_${entry.singerName}_${entry.songTitle}_$index" },
                            contentType = { _, _ -> "rank_row" }
                        ) { index, entry ->
                            RankRowItem(rank = index + 4, entry = entry)
                        }
                    }

                    if (filteredEntries.isEmpty()) {
                        item(key = "empty_leaderboard", contentType = "empty_state") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No party scores recorded yet.\nSing a song to claim your spot in the Hall of Fame!",
                                    color = TextMuted,
                                    textAlign = TextAlign.Center,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }

                // Bottom Footer Action Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    var isResetFocused by remember { mutableStateOf(false) }
                    OutlinedButton(
                        onClick = { showResetConfirmDialog = true },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = if (isResetFocused) Color.White else TextMuted
                        ),
                        border = BorderStroke(
                            if (isResetFocused) 2.dp else 1.dp,
                            if (isResetFocused) NeonPink else Color(0xFF334155)
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .scale(if (isResetFocused) 1.05f else 1.0f)
                            .onFocusChanged { isResetFocused = it.isFocused },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text("🔄", fontSize = 12.sp)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reset All", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    }

                    var isDoneFocused by remember { mutableStateOf(false) }
                    Button(
                        onClick = onDismissRequest,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isDoneFocused) NeonGold else Color(0xFF00B4D8),
                            contentColor = if (isDoneFocused) Color.Black else Color(0xFF0A0E17)
                        ),
                        border = BorderStroke(1.2.dp, if (isDoneFocused) Color.White else Color(0xFF00E5FF)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .scale(if (isDoneFocused) 1.05f else 1.0f)
                            .onFocusChanged { isDoneFocused = it.isFocused }
                    ) {
                        Text("CLOSE", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, letterSpacing = 1.sp)
                    }
                }
            }
        }
    }
}

/**
 * Top 3 Podium Display (1st Center/Elevated, 2nd Left, 3rd Right)
 */
@Composable
private fun PodiumSection(top3: List<LeaderboardEntry>) {
    val first = top3.getOrNull(0)
    val second = top3.getOrNull(1)
    val third = top3.getOrNull(2)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        // 2nd Place (Silver)
        if (second != null) {
            PodiumCard(
                rank = 2,
                entry = second,
                badgeEmoji = "🥈",
                badgeColor = Color(0xFFC0C0C0), // Silver
                modifier = Modifier.weight(1f)
            )
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }

        // 1st Place (Gold Champion)
        if (first != null) {
            PodiumCard(
                rank = 1,
                entry = first,
                badgeEmoji = "👑",
                badgeColor = NeonGold,
                isChampion = true,
                modifier = Modifier.weight(1.15f)
            )
        }

        // 3rd Place (Bronze)
        if (third != null) {
            PodiumCard(
                rank = 3,
                entry = third,
                badgeEmoji = "🥉",
                badgeColor = Color(0xFFCD7F32), // Bronze
                modifier = Modifier.weight(1f)
            )
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun PodiumCard(
    rank: Int,
    entry: LeaderboardEntry,
    badgeEmoji: String,
    badgeColor: Color,
    isChampion: Boolean = false,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.06f else 1.0f,
        animationSpec = tween(120),
        label = "podiumScale"
    )

    Column(
        modifier = modifier
            .scale(scale)
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(
                    listOf(
                        badgeColor.copy(alpha = if (isChampion) 0.35f else 0.18f),
                        Color(0xFF141724)
                    )
                )
            )
            .border(
                BorderStroke(
                    if (isFocused) 2.5.dp else if (isChampion) 1.8.dp else 1.dp,
                    if (isFocused) Color.White else badgeColor.copy(alpha = if (isChampion) 0.9f else 0.5f)
                ),
                RoundedCornerShape(14.dp)
            )
            .shadow(if (isChampion) 16.dp else 8.dp, RoundedCornerShape(14.dp), spotColor = badgeColor)
            .focusable(interactionSource = interactionSource)
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Rank & Crown/Medal Emoji
        Text(text = badgeEmoji, fontSize = if (isChampion) 26.sp else 22.sp)

        val rankLabel = when (rank) {
            1 -> "1ST PLACE"
            2 -> "2ND PLACE"
            3 -> "3RD PLACE"
            else -> "${rank}TH PLACE"
        }

        Text(
            text = rankLabel,
            color = badgeColor,
            fontSize = if (isChampion) 11.5.sp else 10.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.sp
        )

        // Singer Name
        Text(
            text = entry.singerName,
            color = Color.White,
            fontSize = if (isChampion) 14.sp else 12.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = PoppinsFontFamily,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        // Score Badge
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(badgeColor.copy(alpha = 0.25f))
                .border(1.dp, badgeColor, RoundedCornerShape(10.dp))
                .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            Text(
                text = "${entry.score} PTS",
                color = if (isChampion) Color.White else badgeColor,
                fontSize = if (isChampion) 15.sp else 13.sp,
                fontWeight = FontWeight.Black,
                fontFamily = PoppinsFontFamily
            )
        }

        if (entry.crowdRating != null && entry.crowdRatingCount > 0) {
            Text(
                text = "⭐ ${String.format(java.util.Locale.US, "%.1f", entry.crowdRating)}",
                color = NeonGold,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = PoppinsFontFamily
            )
        }

        // Song Title
        Text(
            text = entry.songTitle,
            color = TextWhite.copy(alpha = 0.7f),
            fontSize = 10.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RankRowItem(rank: Int, entry: LeaderboardEntry) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.03f else 1.0f,
        animationSpec = tween(120),
        label = "rankRowScale"
    )

    val dateFormat = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }
    val formattedDate = remember(entry.dateEpochMs) { dateFormat.format(Date(entry.dateEpochMs)) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .clip(RoundedCornerShape(10.dp))
            .background(if (isFocused) NeonCyan.copy(alpha = 0.15f) else Color.White.copy(alpha = 0.04f))
            .border(
                BorderStroke(
                    if (isFocused) 2.dp else 0.5.dp,
                    if (isFocused) NeonCyan else Color.White.copy(alpha = 0.08f)
                ),
                RoundedCornerShape(10.dp)
            )
            .focusable(interactionSource = interactionSource)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Rank Number Pill
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.5f))
                .border(1.dp, NeonCyan.copy(alpha = 0.5f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "#$rank",
                color = NeonCyan,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // Singer Name & Song Info
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = entry.singerName,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = PoppinsFontFamily
                )
                // Difficulty Tag
                Text(
                    text = "• ${entry.difficulty.displayName}",
                    color = when (entry.difficulty) {
                        ScoringDifficulty.EASY -> NeonGreen
                        ScoringDifficulty.NORMAL -> NeonCyan
                        ScoringDifficulty.HARD -> NeonPink
                    },
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = if (entry.songArtist.isNotBlank()) "${entry.songTitle} - ${entry.songArtist} • $formattedDate" else "${entry.songTitle} • $formattedDate",
                color = TextMuted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Score & Optional Crowd Rating
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (entry.crowdRating != null && entry.crowdRatingCount > 0) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF261D07))
                        .border(1.dp, NeonGold.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "⭐ ${String.format(Locale.US, "%.1f", entry.crowdRating)}",
                        color = NeonGold,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = PoppinsFontFamily
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(NeonGold.copy(alpha = 0.18f))
                    .border(1.dp, NeonGold.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "${entry.score} pts",
                    color = NeonGold,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = PoppinsFontFamily
                )
            }
        }
    }
}
