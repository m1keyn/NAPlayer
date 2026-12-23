package com.noagenda.archive.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noagenda.archive.data.model.Bookmark
import com.noagenda.archive.data.model.Episode
import com.noagenda.archive.ui.MainViewModel
import com.noagenda.archive.ui.components.BrowserHelper
import com.noagenda.archive.ui.theme.NaMint
import com.noagenda.archive.util.TimeFormat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    viewModel: MainViewModel,
    onOpenFullPlayer: () -> Unit,
    contentBottomPadding: Dp
) {
    val context = LocalContext.current
    val queue by viewModel.queueEpisodes.collectAsStateWithLifecycle()
    val downloads by viewModel.downloadedEpisodes.collectAsStateWithLifecycle()
    val inProgress by viewModel.inProgressEpisodes.collectAsStateWithLifecycle()
    val bookmarks by viewModel.allBookmarks.collectAsStateWithLifecycle()
    val favorites by viewModel.favoriteEpisodes.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        "Up Next (${queue.size})",
        "Downloads (${downloads.size})",
        "In Progress (${inProgress.size})",
        "Bookmarks (${bookmarks.size})",
        "Favorites (${favorites.size})"
    )

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    "YOUR LIBRARY",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black)
                )
            },
            actions = {
                if (selectedTab == 0 && queue.isNotEmpty()) {
                    TextButton(onClick = { viewModel.clearQueue() }) { Text("Clear Queue") }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )

        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 16.dp,
            containerColor = MaterialTheme.colorScheme.background
        ) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(label) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = contentBottomPadding + 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (selectedTab) {
                0 -> {
                    if (queue.isEmpty()) {
                        item { LibraryEmptyCard("Your Up Next queue is empty", "Use the overflow menu on any episode to Play Next or Add to Queue.") }
                    } else {
                        items(queue, key = { "q_${it.code}" }) { ep ->
                            QueueEpisodeRow(
                                episode = ep,
                                onPlay = {
                                    viewModel.removeFromQueue(ep.code)
                                    viewModel.playEpisode(ep.code)
                                    onOpenFullPlayer()
                                },
                                onRemove = { viewModel.removeFromQueue(ep.code) }
                            )
                        }
                    }
                }
                1 -> renderEpisodeSection(downloads, "No offline downloads yet", "Download episodes from the Archive or Player to listen completely offline.", playbackState, viewModel, context, onOpenFullPlayer)
                2 -> renderEpisodeSection(inProgress, "No episodes in progress", "Start playing any episode and your exact position will be remembered automatically.", playbackState, viewModel, context, onOpenFullPlayer)
                3 -> {
                    if (bookmarks.isEmpty()) {
                        item { LibraryEmptyCard("No saved timestamp bookmarks", "Tap the Bookmark icon in the Full Player to save favorite clips, jingles, or quotes.") }
                    } else {
                        items(bookmarks, key = { it.id }) { bm ->
                            BookmarkCard(
                                bookmark = bm,
                                onJump = {
                                    viewModel.playEpisode(bm.episodeCode, startPositionMs = bm.positionMs, autoPlay = true)
                                    onOpenFullPlayer()
                                },
                                onDelete = { viewModel.deleteBookmark(bm.id) }
                            )
                        }
                    }
                }
                4 -> renderEpisodeSection(favorites, "No favorite episodes yet", "Star your favorite classic shows from the Archive or Player.", playbackState, viewModel, context, onOpenFullPlayer)
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.renderEpisodeSection(
    list: List<Episode>,
    emptyTitle: String,
    emptySub: String,
    playbackState: com.noagenda.archive.playback.PlaybackUiState,
    viewModel: MainViewModel,
    context: android.content.Context,
    onOpenFullPlayer: () -> Unit
) {
    if (list.isEmpty()) {
        item { LibraryEmptyCard(emptyTitle, emptySub) }
    } else {
        items(list, key = { it.code }) { ep ->
            val isCurrent = playbackState.currentEpisode?.code == ep.code
            EpisodeListCard(
                episode = ep,
                isCurrent = isCurrent,
                isPlaying = isCurrent && playbackState.isPlaying,
                livePositionMs = if (isCurrent) playbackState.positionMs else ep.positionMs,
                onPlayOrToggle = {
                    if (isCurrent) viewModel.playerController.togglePlayPause()
                    else viewModel.playEpisode(ep.code)
                },
                onPlayFromStart = { viewModel.playEpisode(ep.code, 0L, true) },
                onOpenPlayer = {
                    if (!isCurrent) viewModel.playEpisode(ep.code, autoPlay = false)
                    onOpenFullPlayer()
                },
                onOpenShownotes = { BrowserHelper.openUrl(context, ep.fallbackShownotesUrl) },
                onToggleFavorite = { viewModel.toggleFavorite(ep) },
                onTogglePlayed = { viewModel.togglePlayed(ep) },
                onQueueNext = { viewModel.addToQueue(ep.code, playNext = true) },
                onQueueEnd = { viewModel.addToQueue(ep.code, playNext = false) },
                onDownload = { viewModel.downloadEpisode(ep) },
                onShare = { BrowserHelper.shareEpisode(context, ep.fullTitle, ep.episodePageUrl, ep.shownotesUrl) }
            )
        }
    }
}

@Composable
private fun QueueEpisodeRow(episode: Episode, onPlay: () -> Unit, onRemove: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(episode.fullTitle, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(episode.dateDisplay, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Default.Delete, contentDescription = "Remove from queue")
            }
        }
    }
}

@Composable
private fun BookmarkCard(bookmark: Bookmark, onJump: () -> Unit, onDelete: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onJump),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Bookmark, contentDescription = null, tint = NaMint)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = bookmark.episodeTitle,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.width(8.dp))
                    Surface(color = NaMint.copy(alpha = 0.2f), shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = TimeFormat.formatMillis(bookmark.positionMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = NaMint,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(bookmark.note, style = MaterialTheme.typography.bodyMedium)
                if (!bookmark.chapterTitle.isNullOrBlank()) {
                    Text(
                        text = "Chapter: ${bookmark.chapterTitle}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Delete bookmark", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun LibraryEmptyCard(title: String, subtitle: String) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
