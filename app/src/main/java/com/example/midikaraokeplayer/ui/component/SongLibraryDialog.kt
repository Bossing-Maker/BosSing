package com.example.midikaraokeplayer.ui.component

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.midikaraokeplayer.library.SongLibraryManager
import com.example.midikaraokeplayer.model.SongItem
import com.example.midikaraokeplayer.model.SongLibraryTab
import com.example.midikaraokeplayer.model.SongMediaType
import com.example.midikaraokeplayer.model.SongSortOption
import com.example.midikaraokeplayer.ui.theme.CoolGray
import com.example.midikaraokeplayer.ui.theme.KaraokeBorderNeon
import com.example.midikaraokeplayer.ui.theme.KaraokeDarkBackground
import com.example.midikaraokeplayer.ui.theme.KaraokeSurfaceDark
import com.example.midikaraokeplayer.ui.theme.KaraokeSurfaceVariant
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

/**
 * Full-featured Karaoke Songbook & Library Dialog for Android Phone & TV.
 *
 * Supports:
 * - Tabbed browsing: All Songs, Favorites, Recently Played, and Queue (Reserved Songs).
 * - Instant live search across title, artist, and official song number.
 * - Sorting by Title (A-Z, Z-A), Artist, Date Added, or Song Number.
 * - One-touch "Reserve" (Queue) and "Play Now".
 * - File picker launcher for adding individual songs and Folder Scanner for bulk folders (BosSing).
 * - Safe removal without deleting the underlying storage files.
 * - Full D-Pad / TV remote navigation with high-visibility neon focus rings.
 */
@Composable
fun SongLibraryDialog(
    libraryManager: SongLibraryManager,
    onDismissRequest: () -> Unit,
    onSelectSongToPlay: (SongItem) -> Unit,
    onAddNewSongClick: () -> Unit,
    onScanFolderClick: () -> Unit = {},
    initialTab: SongLibraryTab = SongLibraryTab.ALL
) {
    var selectedTab by remember(initialTab) { mutableStateOf(initialTab) }
    var searchQuery by remember { mutableStateOf("") }
    var debouncedSearchQuery by remember { mutableStateOf("") }
    var sortOption by remember { mutableStateOf(SongSortOption.TITLE_ASC) }
    var showSortMenu by remember { mutableStateOf(false) }
    var songToDelete by remember { mutableStateOf<SongItem?>(null) }

    val focusManager = LocalFocusManager.current
    val searchFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        try {
            searchFocusRequester.requestFocus()
        } catch (_: Exception) {}
    }

    LaunchedEffect(searchQuery) {
        if (searchQuery.isBlank()) {
            debouncedSearchQuery = searchQuery
        } else {
            kotlinx.coroutines.delay(130L)
            debouncedSearchQuery = searchQuery
        }
    }

    // Observe library StateFlows so any additions, deletions, queue changes, or favorites immediately trigger recomposition
    val songs by libraryManager.songs.collectAsState()
    val queue by libraryManager.queue.collectAsState()
    val customBlobSongs by libraryManager.customBlobSongs.collectAsState()
    val bosSingSongs by libraryManager.bosSingSongs.collectAsState()
    val hiddenSongIds by libraryManager.hiddenSongIds.collectAsState()
    val customFavorites by libraryManager.customFavorites.collectAsState()
    val customPlayed by libraryManager.customPlayed.collectAsState()

    val displayedSongs by produceState<List<SongItem>>(
        initialValue = emptyList(),
        debouncedSearchQuery,
        selectedTab,
        sortOption,
        songs,
        queue,
        customBlobSongs,
        bosSingSongs,
        hiddenSongIds,
        customFavorites,
        customPlayed
    ) {
        value = withContext(Dispatchers.Default) {
            libraryManager.getFilteredSongs(
                query = debouncedSearchQuery,
                tab = selectedTab,
                sort = sortOption
            )
        }
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.92f)
                .border(BorderStroke(1.5.dp, KaraokeBorderNeon), RoundedCornerShape(20.dp))
                .onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.type == KeyEventType.KeyDown &&
                        (keyEvent.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_BACK ||
                         keyEvent.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_ESCAPE)) {
                        onDismissRequest()
                        true
                    } else false
                },
            shape = RoundedCornerShape(20.dp),
            color = KaraokeSurfaceDark
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp)
            ) {
                val isCompact = maxWidth < 560.dp

                Column(modifier = Modifier.fillMaxSize()) {
                    // 1. TOP HEADER (Responsive: 2 rows on Portrait Phone, single row on Landscape/TV)
                    if (isCompact) {
                        // Portrait Phone: Title on row 1, Action Buttons on row 2
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(NeonBlue.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.LibraryMusic,
                                        contentDescription = null,
                                        tint = NeonCyan,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "Karaoke Songbook",
                                        color = TextWhite,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Browse, search & reserve",
                                        color = TextMuted,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                // Sort Button & Dropdown
                                Box {
                                    IconButton(
                                        onClick = { showSortMenu = true },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Sort,
                                            contentDescription = "Sort Songs",
                                            tint = NeonCyan
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showSortMenu,
                                        onDismissRequest = { showSortMenu = false },
                                        modifier = Modifier.background(KaraokeSurfaceVariant)
                                    ) {
                                        SongSortOption.entries.forEach { option ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = option.label,
                                                        color = if (sortOption == option) NeonCyan else TextWhite,
                                                        fontWeight = if (sortOption == option) FontWeight.Bold else FontWeight.Normal
                                                    )
                                                },
                                                onClick = {
                                                    sortOption = option
                                                    showSortMenu = false
                                                }
                                            )
                                        }
                                    }
                                }

                                // Close Dialog Button
                                IconButton(
                                    onClick = onDismissRequest,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Close",
                                        tint = TextMuted
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Row 2: Add Song and Scan Folder action buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onAddNewSongClick,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = NeonCyan.copy(alpha = 0.2f),
                                    contentColor = NeonCyan
                                ),
                                border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.6f)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = "Add Song",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(text = "Add Song", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }

                            Button(
                                onClick = onScanFolderClick,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = NeonPurple.copy(alpha = 0.2f),
                                    contentColor = NeonPurple
                                ),
                                border = BorderStroke(1.dp, NeonPurple.copy(alpha = 0.6f)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Folder,
                                    contentDescription = "Scan Folder",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(text = "Scan Folder", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    } else {
                        // Landscape / TV Wide Layout (Single Row)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(NeonBlue.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.LibraryMusic,
                                        contentDescription = null,
                                        tint = NeonCyan,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "Karaoke Songbook",
                                        color = TextWhite,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Browse, search, reserve songs, and manage library",
                                        color = TextMuted,
                                        fontSize = 12.sp
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Button(
                                    onClick = onAddNewSongClick,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = NeonCyan.copy(alpha = 0.2f),
                                        contentColor = NeonCyan
                                    ),
                                    border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.6f)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.height(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = "Add Song",
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(text = "Add Song", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                Button(
                                    onClick = onScanFolderClick,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = NeonPurple.copy(alpha = 0.2f),
                                        contentColor = NeonPurple
                                    ),
                                    border = BorderStroke(1.dp, NeonPurple.copy(alpha = 0.6f)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.height(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Folder,
                                        contentDescription = "Scan Folder",
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(text = "Scan Folder", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                Box {
                                    IconButton(
                                        onClick = { showSortMenu = true },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Sort,
                                            contentDescription = "Sort Songs",
                                            tint = NeonCyan
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showSortMenu,
                                        onDismissRequest = { showSortMenu = false },
                                        modifier = Modifier.background(KaraokeSurfaceVariant)
                                    ) {
                                        SongSortOption.entries.forEach { option ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = option.label,
                                                        color = if (sortOption == option) NeonCyan else TextWhite,
                                                        fontWeight = if (sortOption == option) FontWeight.Bold else FontWeight.Normal
                                                    )
                                                },
                                                onClick = {
                                                    sortOption = option
                                                    showSortMenu = false
                                                }
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.width(4.dp))

                                IconButton(
                                    onClick = onDismissRequest,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Close",
                                        tint = TextMuted
                                    )
                                }
                            }
                        }
                    }

                Spacer(modifier = Modifier.height(12.dp))

                // 2. SEARCH BAR
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(searchFocusRequester),
                    placeholder = {
                        Text(
                            text = "Search song title or artist...",
                            color = TextMuted,
                            fontSize = 14.sp
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = NeonCyan
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = "Clear",
                                    tint = TextMuted
                                )
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NeonCyan,
                        unfocusedBorderColor = KaraokeBorderNeon,
                        focusedTextColor = TextWhite,
                        unfocusedTextColor = TextWhite,
                        focusedContainerColor = KaraokeDarkBackground,
                        unfocusedContainerColor = KaraokeDarkBackground
                    ),
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(10.dp))

                // 3. TABS (All Songs, Favorites, Recent, Queue, Songbook)
                ScrollableTabRow(
                    selectedTabIndex = selectedTab.ordinal,
                    edgePadding = 0.dp,
                    containerColor = Color.Transparent,
                    contentColor = NeonCyan,
                    indicator = { tabPositions ->
                        TabRowDefaults.SecondaryIndicator(
                            Modifier.tabIndicatorOffset(tabPositions[selectedTab.ordinal]),
                            color = if (selectedTab == SongLibraryTab.QUEUE) NeonPink else NeonCyan,
                            height = 3.dp
                        )
                    },
                    divider = {}
                ) {
                    SongLibraryTab.entries.forEach { tab ->
                        val isSelected = selectedTab == tab
                        val isQueue = tab == SongLibraryTab.QUEUE
                        Tab(
                            selected = isSelected,
                            onClick = { selectedTab = tab },
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = when (tab) {
                                            SongLibraryTab.ALL -> Icons.Default.LibraryMusic
                                            SongLibraryTab.FAVORITES -> Icons.Default.Star
                                            SongLibraryTab.RECENT -> Icons.Default.History
                                            SongLibraryTab.QUEUE -> Icons.AutoMirrored.Filled.QueueMusic
                                            SongLibraryTab.SONGBOOK -> Icons.Default.LibraryMusic
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = when {
                                            isSelected && isQueue -> NeonPink
                                            isSelected -> NeonCyan
                                            else -> TextMuted
                                        }
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = tab.label,
                                        color = when {
                                            isSelected && isQueue -> NeonPink
                                            isSelected -> NeonCyan
                                            else -> TextMuted
                                        },
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 4. SONGS LIST / EMPTY STATE
                if (displayedSongs.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = when (selectedTab) {
                                    SongLibraryTab.ALL -> Icons.Default.LibraryMusic
                                    SongLibraryTab.FAVORITES -> Icons.Default.StarBorder
                                    SongLibraryTab.RECENT -> Icons.Default.History
                                    SongLibraryTab.QUEUE -> Icons.AutoMirrored.Filled.QueueMusic
                                    SongLibraryTab.SONGBOOK -> Icons.Default.LibraryMusic
                                },
                                contentDescription = null,
                                tint = TextMuted.copy(alpha = 0.5f),
                                modifier = Modifier.size(56.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = when (selectedTab) {
                                    SongLibraryTab.ALL -> if (searchQuery.isNotEmpty()) "No songs match \"$searchQuery\"" else "Song library is empty"
                                    SongLibraryTab.FAVORITES -> "No favorite songs yet"
                                    SongLibraryTab.RECENT -> "No recently played songs"
                                    SongLibraryTab.QUEUE -> "Queue is empty. Reserve songs to queue!"
                                    SongLibraryTab.SONGBOOK -> if (searchQuery.isNotEmpty()) "No songbook entries match \"$searchQuery\"" else "Songbook is empty"
                                },
                                color = TextMuted,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                            if (selectedTab == SongLibraryTab.ALL && searchQuery.isEmpty()) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(
                                    onClick = onAddNewSongClick,
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = Color.Black),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Add Your First Song", fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        itemsIndexed(
                            displayedSongs,
                            key = { index, song -> if (selectedTab == SongLibraryTab.QUEUE) "${song.id}_$index" else song.id },
                            contentType = { _, _ -> if (selectedTab == SongLibraryTab.QUEUE) "queue_song" else "song" }
                        ) { index, song ->
                            SongListItem(
                                index = index,
                                song = song,
                                isQueueTab = selectedTab == SongLibraryTab.QUEUE,
                                onPlayClick = {
                                    if (selectedTab == SongLibraryTab.QUEUE) {
                                        libraryManager.removeFromQueueById(song.id)
                                    }
                                    libraryManager.markAsPlayed(song.id)
                                    onSelectSongToPlay(song)
                                    onDismissRequest()
                                },
                                onReserveClick = {
                                    libraryManager.addToQueue(song)
                                },
                                onFavoriteToggle = {
                                    libraryManager.toggleFavorite(song.id)
                                },
                                onDeleteClick = {
                                    songToDelete = song
                                },
                                onRemoveFromQueue = {
                                    libraryManager.removeFromQueueById(song.id)
                                }
                            )
                        }
                    }
                }

                // 5. QUEUE FOOTER ACTIONS (when on Queue tab and has items)
                if (selectedTab == SongLibraryTab.QUEUE && displayedSongs.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(KaraokeSurfaceVariant.copy(alpha = 0.7f))
                            .border(BorderStroke(1.dp, KaraokeBorderNeon.copy(alpha = 0.35f)), RoundedCornerShape(10.dp))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Left: Compact Reserve Count Pill (R: X)
                        Box(
                            modifier = Modifier
                                .height(28.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(NeonPink.copy(alpha = 0.18f))
                                .border(1.dp, NeonPink.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "R: ${displayedSongs.size}",
                                color = NeonPink,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = PoppinsFontFamily
                            )
                        }

                        // Right: Actions Row (Clear Queue & Play Next) - Perfectly Aligned
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Compact "Clear Queue" Button
                            Box(
                                modifier = Modifier
                                    .height(28.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .border(1.dp, TextMuted.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                                    .clickable { libraryManager.clearQueue() }
                                    .padding(horizontal = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Clear Queue",
                                    color = TextMuted,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFamily = PoppinsFontFamily
                                )
                            }

                            // Compact "Play Next" Pill Button
                            Button(
                                onClick = {
                                    val next = libraryManager.popNextQueuedSong()
                                    if (next != null) {
                                        libraryManager.markAsPlayed(next.id)
                                        onSelectSongToPlay(next)
                                        onDismissRequest()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = NeonPink, contentColor = Color.White),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SkipNext,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "Play Next",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = PoppinsFontFamily,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

    // Confirmation dialog before removing song from library catalog
    songToDelete?.let { song ->
        AlertDialog(
            onDismissRequest = { songToDelete = null },
            containerColor = KaraokeSurfaceVariant,
            title = {
                Text("Remove from Songbook?", color = TextWhite, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "\"${song.title}\" will be removed from your songbook catalog. The file on your device storage will NOT be deleted.",
                    color = TextMuted,
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        libraryManager.removeSong(song.id)
                        songToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F), contentColor = Color.White),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Remove", fontWeight = FontWeight.Medium)
                }
            },
            dismissButton = {
                TextButton(onClick = { songToDelete = null }) {
                    Text("Cancel", color = TextWhite, fontWeight = FontWeight.Medium)
                }
            }
        )
    }
}

/**
 * A single song item card in the songbook list, with D-pad navigation and quick action buttons.
 *
 * Super compact design:
 * - Reduced vertical & horizontal padding to maximize visible screen real estate and song title length.
 * - Distinct, compact action buttons with clear 8.dp separation between Reserve (pink) and Play (cyan).
 * - Direct queue removal and catalog removal triggers.
 */
@Composable
private fun SongListItem(
    index: Int,
    song: SongItem,
    isQueueTab: Boolean,
    onPlayClick: () -> Unit,
    onReserveClick: () -> Unit,
    onFavoriteToggle: () -> Unit,
    onDeleteClick: () -> Unit,
    onRemoveFromQueue: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .focusable(interactionSource = interactionSource)
            .border(
                border = if (isFocused) BorderStroke(1.5.dp, NeonCyan) else BorderStroke(0.5.dp, KaraokeBorderNeon.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(interactionSource = interactionSource, indication = null) {
                onPlayClick()
            },
        colors = CardDefaults.cardColors(
            containerColor = if (isFocused) KaraokeSurfaceVariant else KaraokeDarkBackground.copy(alpha = 0.75f)
        ),
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 1. LEADING BADGE (# Queue number OR Media type / Song number badge)
            if (isQueueTab) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(NeonPink.copy(alpha = 0.18f))
                        .border(1.dp, NeonPink, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "#${index + 1}",
                        color = NeonPink,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        fontFamily = PoppinsFontFamily
                    )
                }
            } else {
                val badgeColor = if (song.songNumber != null) {
                    NeonGreen
                } else {
                    when (song.mediaType) {
                        SongMediaType.MIDI -> NeonCyan
                        SongMediaType.MP4 -> NeonPurple
                        SongMediaType.BOS_SING -> NeonBlue
                        SongMediaType.CUSTOM_BLOB -> NeonCyan
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(badgeColor.copy(alpha = 0.15f))
                        .border(
                            1.dp,
                            badgeColor.copy(alpha = 0.6f),
                            RoundedCornerShape(5.dp)
                        )
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (song.songNumber != null) "#${song.songNumber}" else song.mediaType.label,
                        color = badgeColor,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = PoppinsFontFamily
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            // 2. SONG TITLE & ARTIST (Expanded space & crisp typography, wraps to 2 lines for full readability)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 6.dp)
            ) {
                Text(
                    text = song.title,
                    color = SoftWhite,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.5.sp,
                    lineHeight = 17.sp,
                    fontFamily = PoppinsFontFamily,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = song.artist,
                        color = CoolGray,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Normal,
                        fontFamily = PoppinsFontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (song.fileSizeFormatted.isNotEmpty()) {
                        Text(
                            text = " • ${song.fileSizeFormatted}",
                            color = TextMuted.copy(alpha = 0.65f),
                            fontSize = 10.sp,
                            fontFamily = PoppinsFontFamily
                        )
                    }
                    if (song.mediaType == SongMediaType.MIDI && (song.uriString.startsWith("file://") || (song.songNumber ?: 0) >= 100000)) {
                        Text(
                            text = " • USER",
                            color = NeonCyan.copy(alpha = 0.9f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = PoppinsFontFamily
                        )
                    }
                    if (!song.isAvailable) {
                        Text(
                            text = " • Index",
                            color = NeonPink.copy(alpha = 0.8f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = PoppinsFontFamily
                        )
                    }
                    if (isQueueTab && !song.reservedBy.isNullOrBlank()) {
                        Text(
                            text = " • 🎤 ${song.reservedBy}",
                            color = NeonGold,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = PoppinsFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 3. ACTION BUTTONS (Super compact, clearly spaced)
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isQueueTab) {
                    // Favorite Star Button
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .clickable { onFavoriteToggle() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (song.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = "Favorite",
                            tint = if (song.isFavorite) Color(0xFFFFD700) else TextMuted.copy(alpha = 0.7f),
                            modifier = Modifier.size(17.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    // Reserve Button (Add to Queue)
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(NeonPink.copy(alpha = 0.16f))
                            .border(1.dp, NeonPink.copy(alpha = 0.65f), RoundedCornerShape(7.dp))
                            .clickable { onReserveClick() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                            contentDescription = "Reserve Song",
                            tint = NeonPink,
                            modifier = Modifier.size(17.dp)
                        )
                    }

                    // Explicit spacer between Reserve and Play so they are NEVER touching!
                    Spacer(modifier = Modifier.width(8.dp))
                }

                // Play Button
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(NeonCyan.copy(alpha = 0.22f))
                        .border(1.2.dp, NeonCyan.copy(alpha = 0.9f), CircleShape)
                        .clickable { onPlayClick() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Play",
                        tint = NeonCyan,
                        modifier = Modifier.size(17.dp)
                    )
                }

                Spacer(modifier = Modifier.width(if (isQueueTab) 8.dp else 5.dp))

                // Delete / Remove Button
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            if (isQueueTab) onRemoveFromQueue() else onDeleteClick()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = if (isQueueTab) "Remove from queue" else "Remove from library",
                        tint = TextMuted.copy(alpha = 0.8f),
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}
