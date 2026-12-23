package com.noagenda.archive.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noagenda.archive.data.model.DownloadStatus
import com.noagenda.archive.data.model.Episode
import com.noagenda.archive.ui.ArchiveFilter
import com.noagenda.archive.ui.MainViewModel
import com.noagenda.archive.ui.components.BrowserHelper
import com.noagenda.archive.ui.components.EpisodeArtwork
import com.noagenda.archive.ui.theme.NaCrimson
import com.noagenda.archive.ui.theme.NaMint
import com.noagenda.archive.ui.theme.NaSteelBlue
import com.noagenda.archive.util.TimeFormat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchiveScreen(
    viewModel: MainViewModel,
    onOpenSettings: () -> Unit,
    onOpenFullPlayer: () -> Unit,
    contentBottomPadding: androidx.compose.ui.unit.Dp
) {
    val context = LocalContext.current
    val episodes by viewModel.filteredArchiveEpisodes.collectAsStateWithLifecycle()
    val allCount by viewModel.allEpisodesNewest.collectAsStateWithLifecycle()
    val years by viewModel.years.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
    val selectedYear by viewModel.selectedYear.collectAsStateWithLifecycle()
    val sortOldestFirst by viewModel.sortOldestFirst.collectAsStateWithLifecycle()
    val syncState by viewModel.syncState.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val recentEpisode by viewModel.mostRecentlyPlayed.collectAsStateWithLifecycle()

    var showJumpDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = "NO AGENDA ARCHIVE",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black)
                    )
                    Text(
                        text = if (allCount.isNotEmpty()) {
                            "${allCount.size} episodes • 2007–2026 • In The Morning!"
                        } else if (syncState.isSyncingArchive) {
                            "Syncing complete archive from noagendashow.net…"
                        } else {
                            "Complete No Agenda Show Archive"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            actions = {
                IconButton(onClick = { showJumpDialog = true }) {
                    Icon(Icons.Default.Tag, contentDescription = "Jump to episode number")
                }
                IconButton(onClick = { viewModel.toggleSortOrder() }) {
                    Icon(Icons.Default.SwapVert, contentDescription = "Sort order")
                }
                IconButton(onClick = { viewModel.refreshArchiveAndRss() }) {
                    if (syncState.isSyncingArchive || syncState.isSyncingRss) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = "Sync archive")
                    }
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Default.Settings, contentDescription = "Player settings")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background
            )
        )

        if (syncState.errorMessage != null) {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = syncState.errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { viewModel.refreshArchiveAndRss() }) {
                        Text("Retry")
                    }
                }
            }
        }

        // Primary Filter Chips + Sort Label
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(vertical = 4.dp)
        ) {
            items(ArchiveFilter.entries) { filter ->
                FilterChip(
                    selected = selectedFilter == filter,
                    onClick = { viewModel.setFilter(filter) },
                    label = { Text(filter.label) }
                )
            }
            item {
                FilterChip(
                    selected = sortOldestFirst,
                    onClick = { viewModel.toggleSortOrder() },
                    label = { Text(if (sortOldestFirst) "Order: 1 → 1916" else "Order: 1916 → 1") }
                )
            }
        }

        // Year Era Scrubber
        if (years.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(bottom = 6.dp)
            ) {
                item {
                    FilterChip(
                        selected = selectedYear == null,
                        onClick = { viewModel.setYearFilter(null) },
                        label = { Text("All Years") }
                    )
                }
                items(years) { year ->
                    FilterChip(
                        selected = selectedYear == year,
                        onClick = { viewModel.setYearFilter(if (selectedYear == year) null else year) },
                        label = { Text(year.toString()) }
                    )
                }
            }
        }

        if (episodes.isEmpty() && syncState.isSyncingArchive) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("Loading 1,917 No Agenda episodes…", style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 4.dp,
                    bottom = contentBottomPadding + 16.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Continue Listening Hero Card
                val resumeCandidate = playbackState.currentEpisode ?: recentEpisode
                if (resumeCandidate != null && selectedFilter == ArchiveFilter.ALL && selectedYear == null) {
                    item(key = "continue_listening_hero") {
                        ContinueListeningCard(
                            episode = resumeCandidate,
                            isCurrentlyPlaying = playbackState.currentEpisode?.code == resumeCandidate.code && playbackState.isPlaying,
                            livePositionMs = if (playbackState.currentEpisode?.code == resumeCandidate.code) {
                                playbackState.positionMs
                            } else resumeCandidate.positionMs,
                            liveDurationMs = if (playbackState.currentEpisode?.code == resumeCandidate.code && playbackState.durationMs > 0L) {
                                playbackState.durationMs
                            } else resumeCandidate.effectiveDurationMs,
                            activeArtworkUrl = if (playbackState.currentEpisode?.code == resumeCandidate.code) {
                                playbackState.activeArtworkUrl
                            } else resumeCandidate.bestArtworkUrl,
                            onResume = {
                                if (playbackState.currentEpisode?.code == resumeCandidate.code) {
                                    viewModel.playerController.togglePlayPause()
                                } else {
                                    viewModel.playEpisode(resumeCandidate.code)
                                }
                            },
                            onOpenPlayer = {
                                if (playbackState.currentEpisode?.code != resumeCandidate.code) {
                                    viewModel.playEpisode(resumeCandidate.code, autoPlay = false)
                                }
                                onOpenFullPlayer()
                            }
                        )
                    }
                }

                items(episodes, key = { it.code }) { ep ->
                    val isCurrent = playbackState.currentEpisode?.code == ep.code
                    EpisodeListCard(
                        episode = ep,
                        isCurrent = isCurrent,
                        isPlaying = isCurrent && playbackState.isPlaying,
                        livePositionMs = if (isCurrent) playbackState.positionMs else ep.positionMs,
                        onPlayOrToggle = {
                            if (isCurrent) {
                                viewModel.playerController.togglePlayPause()
                            } else {
                                viewModel.playEpisode(ep.code)
                            }
                        },
                        onPlayFromStart = { viewModel.playEpisode(ep.code, startPositionMs = 0L, autoPlay = true) },
                        onOpenPlayer = {
                            if (!isCurrent) {
                                viewModel.playEpisode(ep.code, autoPlay = false)
                            }
                            onOpenFullPlayer()
                        },
                        onOpenShownotes = {
                            BrowserHelper.openUrl(context, ep.fallbackShownotesUrl)
                        },
                        onToggleFavorite = { viewModel.toggleFavorite(ep) },
                        onTogglePlayed = { viewModel.togglePlayed(ep) },
                        onQueueNext = { viewModel.addToQueue(ep.code, playNext = true) },
                        onQueueEnd = { viewModel.addToQueue(ep.code, playNext = false) },
                        onDownload = { viewModel.downloadEpisode(ep) },
                        onShare = {
                            BrowserHelper.shareEpisode(context, ep.fullTitle, ep.episodePageUrl, ep.shownotesUrl)
                        }
                    )
                }
            }
        }
    }

    if (showJumpDialog) {
        var input by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showJumpDialog = false },
            title = { Text("Jump to Episode #") },
            text = {
                Column {
                    Text(
                        "Enter any episode number from 1 to 1916 (including specials like 776.5 or 200.6).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        singleLine = true,
                        label = { Text("Episode number") },
                        placeholder = { Text("e.g. 1000") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = input.trim()
                        if (trimmed.isNotBlank()) {
                            viewModel.playEpisode(trimmed)
                            showJumpDialog = false
                            onOpenFullPlayer()
                        }
                    }
                ) { Text("Play Episode") }
            },
            dismissButton = {
                TextButton(onClick = { showJumpDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ContinueListeningCard(
    episode: Episode,
    isCurrentlyPlaying: Boolean,
    livePositionMs: Long,
    liveDurationMs: Long,
    activeArtworkUrl: String?,
    onResume: () -> Unit,
    onOpenPlayer: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenPlayer),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            NaSteelBlue.copy(alpha = 0.30f),
                            MaterialTheme.colorScheme.surface
                        )
                    )
                )
                .padding(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EpisodeArtwork(
                    artworkUrl = activeArtworkUrl,
                    episodeCode = episode.code,
                    modifier = Modifier.size(72.dp),
                    cornerRadius = 12.dp
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (isCurrentlyPlaying) NaMint else NaCrimson)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isCurrentlyPlaying) "NOW PLAYING" else "CONTINUE LISTENING",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isCurrentlyPlaying) NaMint else MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = episode.fullTitle,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append("At ${TimeFormat.formatMillis(livePositionMs)}")
                            if (liveDurationMs > 0L) {
                                append(" • ")
                                append(TimeFormat.formatRemainingHuman(livePositionMs, liveDurationMs))
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (liveDurationMs > 0L) {
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { (livePositionMs.toFloat() / liveDurationMs.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = NaMint,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Surface(
                    onClick = onResume,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isCurrentlyPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isCurrentlyPlaying) "Pause" else "Resume",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EpisodeListCard(
    episode: Episode,
    isCurrent: Boolean,
    isPlaying: Boolean,
    livePositionMs: Long,
    onPlayOrToggle: () -> Unit,
    onPlayFromStart: () -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenShownotes: () -> Unit,
    onToggleFavorite: () -> Unit,
    onTogglePlayed: () -> Unit,
    onQueueNext: () -> Unit,
    onQueueEnd: () -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenPlayer),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isCurrent) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EpisodeArtwork(
                    artworkUrl = episode.coverLargeUrl ?: episode.coverThumbUrl,
                    episodeCode = episode.code,
                    modifier = Modifier.size(58.dp),
                    cornerRadius = 10.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "#${episode.code}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = episode.dateDisplay,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (episode.isPlayed) {
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = "Played",
                                tint = NaMint,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        if (episode.downloadStatus == DownloadStatus.DOWNLOADED) {
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                Icons.Default.CloudDone,
                                contentDescription = "Downloaded offline",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = episode.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val metaLine = buildList {
                        if (episode.durationSeconds > 0) add(TimeFormat.formatDurationHuman(episode.durationSeconds))
                        if (livePositionMs > 10_000L && !episode.isPlayed) {
                            add("Resume ${TimeFormat.formatMillis(livePositionMs)}")
                        }
                        if (episode.downloadStatus == DownloadStatus.DOWNLOADING) {
                            add("Downloading ${episode.downloadProgress}%")
                        }
                    }.joinToString(" • ")
                    if (metaLine.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = metaLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (livePositionMs > 10_000L && !episode.isPlayed) {
                                NaMint
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }

                // Quick Show Notes Link Button
                IconButton(onClick = onOpenShownotes, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Default.Description,
                        contentDescription = "Open Show Notes website",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }

                // Play / Pause Button
                Surface(
                    onClick = onPlayOrToggle,
                    shape = CircleShape,
                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = if (isCurrent) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Box {
                    IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.MoreVert, contentDescription = "More actions", modifier = Modifier.size(19.dp))
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text("Open Show Notes Website") },
                            leadingIcon = { Icon(Icons.Default.Description, null) },
                            onClick = { menuExpanded = false; onOpenShownotes() }
                        )
                        DropdownMenuItem(
                            text = { Text("Play from Beginning") },
                            leadingIcon = { Icon(Icons.Default.PlayArrow, null) },
                            onClick = { menuExpanded = false; onPlayFromStart() }
                        )
                        DropdownMenuItem(
                            text = { Text("Play Next in Queue") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, null) },
                            onClick = { menuExpanded = false; onQueueNext() }
                        )
                        DropdownMenuItem(
                            text = { Text("Add to End of Queue") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, null) },
                            onClick = { menuExpanded = false; onQueueEnd() }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    when (episode.downloadStatus) {
                                        DownloadStatus.DOWNLOADED -> "Delete Offline Download"
                                        DownloadStatus.DOWNLOADING -> "Cancel Download"
                                        else -> "Download for Offline"
                                    }
                                )
                            },
                            leadingIcon = { Icon(Icons.Default.Download, null) },
                            onClick = { menuExpanded = false; onDownload() }
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(if (episode.isFavorite) "Remove Favorite" else "Add to Favorites") },
                            leadingIcon = {
                                Icon(if (episode.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, null)
                            },
                            onClick = { menuExpanded = false; onToggleFavorite() }
                        )
                        DropdownMenuItem(
                            text = { Text(if (episode.isPlayed) "Mark Unplayed" else "Mark Played") },
                            leadingIcon = { Icon(Icons.Default.CheckCircle, null) },
                            onClick = { menuExpanded = false; onTogglePlayed() }
                        )
                        DropdownMenuItem(
                            text = { Text("Share Episode & Notes") },
                            leadingIcon = { Icon(Icons.Default.Share, null) },
                            onClick = { menuExpanded = false; onShare() }
                        )
                    }
                }
            }

            // Inline progress bar for in-progress episodes
            val dur = episode.effectiveDurationMs
            if (dur > 0L && livePositionMs > 10_000L && !episode.isPlayed) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { (livePositionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = NaMint,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }
        }
    }
}
