package com.noagenda.archive.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.noagenda.archive.data.model.Chapter
import com.noagenda.archive.data.model.DownloadStatus
import com.noagenda.archive.data.model.Episode
import com.noagenda.archive.data.model.PodcastPerson
import com.noagenda.archive.data.model.PodcastValueInfo
import com.noagenda.archive.data.model.ShownoteNode
import com.noagenda.archive.data.model.ShownotesDocument
import com.noagenda.archive.data.model.TranscriptCue
import com.noagenda.archive.playback.PlaybackUiState
import com.noagenda.archive.playback.SleepTimerOption
import com.noagenda.archive.ui.MainViewModel
import com.noagenda.archive.ui.components.BrowserHelper
import com.noagenda.archive.ui.components.EpisodeArtwork
import com.noagenda.archive.ui.theme.NaCrimson
import com.noagenda.archive.ui.theme.NaGold
import com.noagenda.archive.ui.theme.NaMint
import com.noagenda.archive.ui.theme.NaSteelBlue
import com.noagenda.archive.util.TimeFormat

@Composable
fun FullPlayerOverlay(
    viewModel: MainViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.playbackState.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val episode = state.currentEpisode ?: return

    var selectedTab by remember { mutableIntStateOf(0) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var showBookmarkDialog by remember { mutableStateOf(false) }
    var showArtworkZoom by remember { mutableStateOf(false) }

    val tabs = listOf(
        "Player",
        if (state.chapters.isNotEmpty()) "Chapters (${state.chapters.size})" else "Chapters",
        "Show Notes",
        if (state.transcriptCues.isNotEmpty()) "Transcript" else "Transcript",
        "PC 2.0 & Info"
    )

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            NaSteelBlue.copy(alpha = 0.24f),
                            MaterialTheme.colorScheme.background,
                            MaterialTheme.colorScheme.background
                        )
                    )
                )
                .statusBarsPadding()
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Minimize player", modifier = Modifier.size(30.dp))
                }
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "EPISODE ${episode.code}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = episode.dateDisplay,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                IconButton(onClick = { viewModel.toggleFavorite(episode) }) {
                    Icon(
                        imageVector = if (episode.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = if (episode.isFavorite) NaCrimson else MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(onClick = {
                    BrowserHelper.shareEpisode(context, episode.fullTitle, episode.episodePageUrl, episode.shownotesUrl)
                }) {
                    Icon(Icons.Default.Share, contentDescription = "Share episode")
                }
            }

            // 5-Tab Podcasting 2.0 Bar
            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                edgePadding = 16.dp,
                containerColor = Color.Transparent
            ) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(label) }
                    )
                }
            }

            when (selectedTab) {
                0 -> PlayerMainTab(
                    state = state,
                    episode = episode,
                    skipBackSec = prefs.skipBackSeconds,
                    skipForwardSec = prefs.skipForwardSeconds,
                    onTogglePlay = { viewModel.playerController.togglePlayPause() },
                    onSeek = { viewModel.playerController.seekTo(it) },
                    onSkipBack = { viewModel.playerController.skipBackward() },
                    onSkipForward = { viewModel.playerController.skipForward() },
                    onPrevChapter = { viewModel.playerController.previousChapter() },
                    onNextChapter = { viewModel.playerController.nextChapter() },
                    onOpenSpeed = { showSpeedDialog = true },
                    onToggleSkipSilence = { viewModel.playerController.setSkipSilence(!state.skipSilence) },
                    onToggleVolumeBoost = { viewModel.playerController.setVolumeBoost(!state.volumeBoost) },
                    onOpenSleep = { showSleepDialog = true },
                    onOpenBookmark = { showBookmarkDialog = true },
                    onOpenShownotesTab = { selectedTab = 2 },
                    onOpenShownotesExternal = {
                        val url = state.shownotes?.externalUrl ?: episode.fallbackShownotesUrl
                        BrowserHelper.openUrl(context, url)
                    },
                    onDownload = { viewModel.downloadEpisode(episode) },
                    onZoomArtwork = { showArtworkZoom = true }
                )

                1 -> ChaptersTab(
                    chapters = state.chapters,
                    currentChapterIndex = state.currentChapterIndex,
                    episodeCode = episode.code,
                    onJumpToChapter = { viewModel.playerController.jumpToChapter(it) }
                )

                2 -> ShownotesTab(
                    episode = episode,
                    shownotes = state.shownotes,
                    isLoading = state.isShownotesLoading,
                    onOpenUrl = { BrowserHelper.openUrl(context, it) }
                )

                3 -> TranscriptTab(
                    cues = state.transcriptCues,
                    currentPositionMs = state.positionMs,
                    isLoading = state.isTranscriptLoading,
                    onSeekTo = { viewModel.playerController.seekTo(it) }
                )

                4 -> Podcast20InfoTab(
                    episode = episode,
                    people = state.people,
                    valueInfo = state.valueInfo,
                    errataNotes = state.mcpErrataNotes,
                    onOpenUrl = { BrowserHelper.openUrl(context, it) },
                    onCopyLightning = { label, addr -> BrowserHelper.openLightningOrCopy(context, label, addr) }
                )
            }
        }
    }

    if (showSpeedDialog) {
        val speeds = listOf(0.5f, 0.75f, 0.9f, 1.0f, 1.1f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f)
        AlertDialog(
            onDismissRequest = { showSpeedDialog = false },
            title = { Text("Playback Speed") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    speeds.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            row.forEach { spd ->
                                FilterChip(
                                    selected = kotlin.math.abs(state.playbackSpeed - spd) < 0.01f,
                                    onClick = {
                                        viewModel.playerController.setPlaybackSpeed(spd)
                                        showSpeedDialog = false
                                    },
                                    label = { Text("${spd}x") },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSpeedDialog = false }) { Text("Done") }
            }
        )
    }

    if (showSleepDialog) {
        AlertDialog(
            onDismissRequest = { showSleepDialog = false },
            title = { Text("Sleep Timer") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SleepTimerOption.entries.forEach { opt ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    viewModel.setSleepTimer(opt)
                                    showSleepDialog = false
                                }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(opt.label, style = MaterialTheme.typography.bodyMedium)
                            if (state.sleepTimerOption == opt) {
                                Text("Active", style = MaterialTheme.typography.labelMedium, color = NaMint)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSleepDialog = false }) { Text("Close") }
            }
        )
    }

    if (showBookmarkDialog) {
        var noteText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showBookmarkDialog = false },
            title = { Text("Bookmark at ${TimeFormat.formatMillis(state.positionMs)}") },
            text = {
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Clip or moment note") },
                    placeholder = { Text("e.g. Great deconstruction / funny jingle") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.addBookmarkAtCurrentPosition(noteText)
                    showBookmarkDialog = false
                }) { Text("Save Bookmark") }
            },
            dismissButton = {
                TextButton(onClick = { showBookmarkDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showArtworkZoom) {
        Dialog(
            onDismissRequest = { showArtworkZoom = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.94f))
                    .clickable { showArtworkZoom = false }
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    EpisodeArtwork(
                        artworkUrl = state.activeArtworkUrl,
                        episodeCode = episode.code,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f),
                        cornerRadius = 16.dp,
                        largeBadge = true
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = state.currentChapter?.title ?: episode.fullTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Text(
                        text = "Tap anywhere to close",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.65f)
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerMainTab(
    state: PlaybackUiState,
    episode: Episode,
    skipBackSec: Int,
    skipForwardSec: Int,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onSkipBack: () -> Unit,
    onSkipForward: () -> Unit,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onOpenSpeed: () -> Unit,
    onToggleSkipSilence: () -> Unit,
    onToggleVolumeBoost: () -> Unit,
    onOpenSleep: () -> Unit,
    onOpenBookmark: () -> Unit,
    onOpenShownotesTab: () -> Unit,
    onOpenShownotesExternal: () -> Unit,
    onDownload: () -> Unit,
    onZoomArtwork: () -> Unit
) {
    val scroll = rememberScrollState()
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPosition by remember { mutableFloatStateOf(0f) }

    val durMs = state.durationMs.coerceAtLeast(1L)
    val displayPosMs = if (isScrubbing) scrubPosition.toLong() else state.positionMs

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 22.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Album Art (automatically shows live Podcasting 2.0 Chapter Art!)
        EpisodeArtwork(
            artworkUrl = state.activeArtworkUrl,
            episodeCode = episode.code,
            modifier = Modifier
                .fillMaxWidth(0.76f)
                .aspectRatio(1f)
                .clickable(onClick = onZoomArtwork),
            cornerRadius = 20.dp,
            largeBadge = true
        )

        Spacer(Modifier.height(16.dp))

        Text(
            text = episode.title,
            style = MaterialTheme.typography.headlineSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = "Adam Curry & John C. Dvorak",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Podcasting 2.0 Active Chapter Pill with Prev/Next Chapter Buttons
        val chapter = state.currentChapter
        if (chapter != null) {
            Spacer(Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onPrevChapter, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.SkipPrevious, contentDescription = "Previous chapter")
                    }
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "CHAPTER ${state.currentChapterIndex + 1} OF ${state.chapters.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = NaMint
                        )
                        Text(
                            text = chapter.title,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onNextChapter, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.SkipNext, contentDescription = "Next chapter")
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Seekbar
        Slider(
            value = displayPosMs.toFloat().coerceIn(0f, durMs.toFloat()),
            onValueChange = {
                isScrubbing = true
                scrubPosition = it
            },
            onValueChangeFinished = {
                isScrubbing = false
                onSeek(scrubPosition.toLong())
            },
            valueRange = 0f..durMs.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = NaMint
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(TimeFormat.formatMillis(displayPosMs), style = MaterialTheme.typography.labelSmall)
            Text(
                text = if (state.durationMs > 0L) "-${TimeFormat.formatMillis((state.durationMs - displayPosMs).coerceAtLeast(0L))}" else "--:--",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(12.dp))

        // Main Transport Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = onSkipBack, modifier = Modifier.size(54.dp)) {
                    Icon(Icons.Default.Replay10, contentDescription = "Skip back", modifier = Modifier.size(34.dp))
                }
                Text("-${skipBackSec}s", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Surface(
                onClick = onTogglePlay,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(72.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (state.isBuffering || state.isLoadingEpisode) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(30.dp),
                            strokeWidth = 3.dp
                        )
                    } else {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (state.isPlaying) "Pause" else "Play",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = onSkipForward, modifier = Modifier.size(54.dp)) {
                    Icon(Icons.Default.Forward30, contentDescription = "Skip forward", modifier = Modifier.size(34.dp))
                }
                Text("+${skipForwardSec}s", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Spacer(Modifier.height(18.dp))

        // Pro Podcast Audio Toolbar (Speed | Skip Silence | Voice Boost | Sleep Timer | Bookmark)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            ToolbarPill(
                icon = Icons.Default.Speed,
                label = "${state.playbackSpeed}x",
                active = kotlin.math.abs(state.playbackSpeed - 1.0f) > 0.01f,
                onClick = onOpenSpeed
            )
            ToolbarPill(
                icon = Icons.Default.GraphicEq,
                label = "Trim",
                active = state.skipSilence,
                onClick = onToggleSkipSilence
            )
            ToolbarPill(
                icon = Icons.Default.VolumeUp,
                label = "Boost",
                active = state.volumeBoost,
                onClick = onToggleVolumeBoost
            )
            ToolbarPill(
                icon = Icons.Default.Bedtime,
                label = when {
                    state.sleepTimerRemainingMs > 0L -> TimeFormat.formatMillis(state.sleepTimerRemainingMs)
                    state.sleepTimerOption != SleepTimerOption.OFF -> "End"
                    else -> "Sleep"
                },
                active = state.sleepTimerOption != SleepTimerOption.OFF,
                onClick = onOpenSleep
            )
            ToolbarPill(
                icon = Icons.Default.BookmarkAdd,
                label = "Clip",
                active = false,
                onClick = onOpenBookmark
            )
        }

        Spacer(Modifier.height(14.dp))

        // Show Notes & Offline Download Action Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onOpenShownotesExternal,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Description, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Show Notes Site", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
                onClick = onDownload,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (episode.downloadStatus == DownloadStatus.DOWNLOADED) Icons.Default.CloudDone else Icons.Default.Download,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = if (episode.downloadStatus == DownloadStatus.DOWNLOADED) NaMint else MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    when (episode.downloadStatus) {
                        DownloadStatus.DOWNLOADED -> "Offline Ready"
                        DownloadStatus.DOWNLOADING -> "${episode.downloadProgress}%"
                        else -> "Download"
                    }
                )
            }
        }

        if (state.shownotes?.sections?.isNotEmpty() == true) {
            Spacer(Modifier.height(6.dp))
            TextButton(onClick = onOpenShownotesTab) {
                Text("Read ${state.shownotes.sections.size} Show Notes sections in-app →")
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ToolbarPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ChaptersTab(
    chapters: List<Chapter>,
    currentChapterIndex: Int,
    episodeCode: String,
    onJumpToChapter: (Chapter) -> Unit
) {
    if (chapters.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                "No Podcasting 2.0 or ID3 chapters available for Episode $episodeCode.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(chapters) { idx, ch ->
            val isActive = idx == currentChapterIndex
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onJumpToChapter(ch) },
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                )
            ) {
                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!ch.imgUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = ch.imgUrl,
                            contentDescription = ch.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                        Spacer(Modifier.width(12.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = ch.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = TimeFormat.formatMillis(ch.startTimeMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isActive) NaMint else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isActive) {
                        Icon(Icons.Default.GraphicEq, contentDescription = "Active chapter", tint = NaMint)
                    }
                }
            }
        }
    }
}

@Composable
private fun ShownotesTab(
    episode: Episode,
    shownotes: ShownotesDocument?,
    isLoading: Boolean,
    onOpenUrl: (String) -> Unit
) {
    val externalUrl = shownotes?.externalUrl ?: episode.fallbackShownotesUrl
    val noAgendaNetUrl = shownotes?.noAgendaNetUrl ?: "${com.noagenda.archive.data.remote.ArchiveHtmlParser.BASE_URL}/listen/${episode.code}/shownotes"

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("No Agenda Show Notes Website", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = externalUrl,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onOpenUrl(externalUrl) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open Show Notes")
                        }
                        OutlinedButton(
                            onClick = { onOpenUrl(noAgendaNetUrl) },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Web Mirror")
                        }
                    }
                }
            }
        }

        if (isLoading) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        } else if (shownotes == null || shownotes.sections.isEmpty()) {
            item {
                Text(
                    "In-app collapsible show notes start around Episode 620. Use the button above to visit the historical Shownotes Archive.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(shownotes.sections) { node ->
                ShownoteAccordionCard(node = node, depth = 0, onOpenUrl = onOpenUrl)
            }
        }
    }
}

@Composable
private fun ShownoteAccordionCard(
    node: ShownoteNode,
    depth: Int,
    onOpenUrl: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(depth == 0) }
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (depth == 0) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = node.title,
                    style = if (depth == 0) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    node.textLines.forEach { line ->
                        Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    node.links.forEach { link ->
                        TextButton(
                            onClick = { onOpenUrl(link.url) },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(link.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    node.children.forEach { child ->
                        ShownoteAccordionCard(node = child, depth = depth + 1, onOpenUrl = onOpenUrl)
                    }
                }
            }
        }
    }
}

@Composable
private fun TranscriptTab(
    cues: List<TranscriptCue>,
    currentPositionMs: Long,
    isLoading: Boolean,
    onSeekTo: (Long) -> Unit
) {
    var filter by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val filteredCues = remember(cues, filter) {
        if (filter.isBlank()) cues
        else {
            val q = filter.trim().lowercase()
            cues.filter { it.text.lowercase().contains(q) }
        }
    }

    val activeCueIndex = remember(filteredCues, currentPositionMs) {
        if (filter.isNotBlank()) -1
        else filteredCues.indexOfLast { currentPositionMs >= it.startTimeMs }
    }

    LaunchedEffect(activeCueIndex) {
        if (activeCueIndex >= 0 && filter.isBlank()) {
            listState.animateScrollToItem((activeCueIndex - 2).coerceAtLeast(0))
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = filter,
            onValueChange = { filter = it },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            leadingIcon = { Icon(Icons.Default.Search, null) },
            placeholder = { Text("Search inside this episode's transcript…") },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        )

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(8.dp))
                    Text("Loading Podcasting 2.0 / MCP transcript…", style = MaterialTheme.typography.bodySmall)
                }
            }
        } else if (filteredCues.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    if (cues.isEmpty()) "No transcript available for this episode." else "No transcript lines match \"$filter\".",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                itemsIndexed(filteredCues, key = { _, c -> c.index }) { idx, cue ->
                    val isActive = idx == activeCueIndex
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSeekTo(cue.startTimeMs) },
                        color = if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f) else Color.Transparent
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                            Text(
                                text = TimeFormat.formatMillis(cue.startTimeMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isActive) NaMint else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.width(62.dp)
                            )
                            Text(
                                text = cue.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Podcast20InfoTab(
    episode: Episode,
    people: List<PodcastPerson>,
    valueInfo: PodcastValueInfo?,
    errataNotes: List<String>,
    onOpenUrl: (String) -> Unit,
    onCopyLightning: (String, String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Podcasting 2.0 Cast (podcast:person)
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Hosts & Cast (podcast:person)", style = MaterialTheme.typography.titleMedium)
                    people.forEach { person ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !person.href.isNullOrBlank()) {
                                    person.href?.let(onOpenUrl)
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!person.img.isNullOrBlank()) {
                                AsyncImage(
                                    model = person.img,
                                    contentDescription = person.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(38.dp).clip(CircleShape)
                                )
                            } else {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Person, null, modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(person.name, style = MaterialTheme.typography.titleSmall)
                                Text(person.role.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (!person.href.isNullOrBlank()) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, null, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }

        // Podcasting 2.0 Value 4 Value Splits (podcast:value)
        if (valueInfo != null && valueInfo.recipients.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Bolt, null, tint = NaGold)
                            Spacer(Modifier.width(6.dp))
                            Text("Value 4 Value Splits (podcast:value)", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            "Tap any recipient to copy their Lightning address / node key for streaming sats or boostagrams.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        valueInfo.recipients.forEach { rec ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onCopyLightning(rec.name, rec.address) }
                                    .padding(vertical = 4.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(rec.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                    Text("${rec.split}%", style = MaterialTheme.typography.labelMedium, color = NaGold)
                                    Spacer(Modifier.width(6.dp))
                                    Icon(Icons.Default.ContentCopy, null, modifier = Modifier.size(14.dp))
                                }
                                Spacer(Modifier.height(3.dp))
                                LinearProgressIndicator(
                                    progress = { (rec.split / 100f).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                                    color = NaGold,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Button(
                            onClick = { onOpenUrl(episode.fundingUrl ?: "https://www.noagendadonations.com/") },
                            colors = ButtonDefaults.buttonColors(containerColor = NaCrimson),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Donate at noagendadonations.com")
                        }
                    }
                }
            }
        }

        // Adam Curry MCP Errata Notes
        if (errataNotes.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Community Corrections & Notes (Adam MCP)", style = MaterialTheme.typography.titleMedium)
                        errataNotes.forEach { note ->
                            Text("• $note", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        // Executive Producer Credits
        if (!episode.creditsSummary.isNullOrBlank()) {
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Episode Credits", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            episode.creditsSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
