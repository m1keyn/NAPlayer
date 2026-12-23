package com.noagenda.archive.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noagenda.archive.data.model.BingItEpisodeResult
import com.noagenda.archive.data.model.McpSearchHit
import com.noagenda.archive.data.remote.BingItClient
import com.noagenda.archive.ui.MainViewModel
import com.noagenda.archive.ui.McpQueryKind
import com.noagenda.archive.ui.SearchMode
import com.noagenda.archive.ui.components.BrowserHelper
import com.noagenda.archive.ui.components.EpisodeArtwork
import com.noagenda.archive.ui.theme.NaMint
import com.noagenda.archive.util.TimeFormat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    viewModel: MainViewModel,
    onOpenFullPlayer: () -> Unit,
    contentBottomPadding: Dp
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val allEpisodes by viewModel.allEpisodesNewest.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()

    val localMatches = remember(searchState.query, searchState.mode, allEpisodes) {
        if (searchState.mode != SearchMode.ARCHIVE || searchState.query.isBlank()) {
            emptyList()
        } else {
            val q = searchState.query.trim().lowercase()
            allEpisodes.filter { ep ->
                ep.code.lowercase().contains(q) ||
                    ep.title.lowercase().contains(q) ||
                    ep.dateDisplay.lowercase().contains(q)
            }.take(100)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        "SEARCH ARCHIVE",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black)
                    )
                    Text(
                        text = when (searchState.mode) {
                            SearchMode.BINGIT -> "Built-in BingIt.io • Tap any timestamp to jump in player"
                            SearchMode.ADAM_MCP -> "Adam Curry MCP (askmyclanker.com/adam) • Live quotes & threads"
                            SearchMode.ARCHIVE -> "Instant filter across all ${allEpisodes.size} episode titles"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )

        // 3-way Mode Switcher: BingIt.io | Adam MCP | Archive
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            SearchMode.entries.forEachIndexed { idx, mode ->
                SegmentedButton(
                    selected = searchState.mode == mode,
                    onClick = { viewModel.setSearchMode(mode) },
                    shape = SegmentedButtonDefaults.itemShape(idx, SearchMode.entries.size)
                ) {
                    Text(mode.label, maxLines = 1)
                }
            }
        }

        if (searchState.mode == SearchMode.ADAM_MCP) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                items(McpQueryKind.entries) { kind ->
                    FilterChip(
                        selected = searchState.mcpKind == kind,
                        onClick = { viewModel.setMcpQueryKind(kind) },
                        label = { Text(kind.label) }
                    )
                }
            }
        }

        // Search input row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = searchState.query,
                onValueChange = { viewModel.updateSearchQuery(it) },
                modifier = Modifier.weight(1f),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                placeholder = {
                    Text(
                        when (searchState.mode) {
                            SearchMode.BINGIT -> "Search clips & transcripts on BingIt.io…"
                            SearchMode.ADAM_MCP -> when (searchState.mcpKind) {
                                McpQueryKind.SEARCH -> "Search Adam Curry's MCP transcripts…"
                                McpQueryKind.ASK -> "Ask a question across Adam's shows…"
                                McpQueryKind.THREAD -> "Trace a topic across 19 years…"
                            }
                            SearchMode.ARCHIVE -> "Filter by episode #, title, or year…"
                        }
                    )
                },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchState.query.isNotBlank()) {
                        IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear")
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        focusManager.clearFocus()
                        viewModel.executeRemoteSearch()
                    }
                )
            )
            if (searchState.mode != SearchMode.ARCHIVE) {
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        focusManager.clearFocus()
                        viewModel.executeRemoteSearch()
                    },
                    enabled = searchState.query.isNotBlank() && !searchState.isSearching,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(54.dp)
                ) {
                    Text("Go")
                }
            }
        }

        // Quick suggested searches when empty
        if (searchState.query.isBlank()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val suggestions = listOf(
                    "In the morning",
                    "M5M",
                    "Value 4 Value",
                    "boots on the ground",
                    "Podcasting 2.0",
                    "formula"
                )
                items(suggestions) { chip ->
                    AssistChip(
                        onClick = {
                            viewModel.updateSearchQuery(chip)
                            viewModel.executeRemoteSearch()
                        },
                        label = { Text(chip) }
                    )
                }
            }
        }

        if (searchState.isSearching) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(10.dp))
                    Text(
                        if (searchState.mode == SearchMode.BINGIT) "Querying BingIt.io transcript index…"
                        else "Querying Adam Curry's MCP server…",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            return
        }

        if (searchState.errorMessage != null) {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Text(
                    text = searchState.errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 6.dp,
                bottom = contentBottomPadding + 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (searchState.mode) {
                SearchMode.BINGIT -> {
                    val resp = searchState.bingItResponse
                    if (resp == null) {
                        item {
                            EmptySearchHint(
                                title = "Built-in BingIt.io Search",
                                subtitle = "Search every spoken word across 19 years of No Agenda transcripts via search.noagendashow.net (bingit.io). Tap any timestamp pill to immediately play that exact moment in the native player."
                            )
                        }
                    } else {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = resp.summaryText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                OutlinedButton(
                                    onClick = { BrowserHelper.openUrl(context, resp.searchUrl) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("BingIt Web", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        items(resp.results, key = { "${it.episodeCode}_${it.bingItEpisodeUrl}" }) { result ->
                            BingItResultCard(
                                result = result,
                                onJumpToMoment = { startMs ->
                                    viewModel.playEpisode(result.episodeCode, startPositionMs = startMs, autoPlay = true)
                                    onOpenFullPlayer()
                                },
                                onOpenOnBingIt = { url -> BrowserHelper.openUrl(context, url) }
                            )
                        }
                    }
                }

                SearchMode.ADAM_MCP -> {
                    if (searchState.mcpHits.isEmpty()) {
                        item {
                            EmptySearchHint(
                                title = "Adam Curry's Personal MCP Server",
                                subtitle = "Connected directly to https://askmyclanker.com/adam over Streamable HTTP JSON-RPC. Search quotes, ask natural-language questions, or trace a topic thread across the archive and jump straight to the timestamp!"
                            )
                        }
                    } else {
                        item {
                            Text(
                                text = "${searchState.mcpHits.size} citations from askmyclanker.com/adam",
                                style = MaterialTheme.typography.labelMedium,
                                color = NaMint
                            )
                        }
                        items(searchState.mcpHits) { hit ->
                            McpHitCard(
                                hit = hit,
                                onJumpToNoAgenda = { code, startMs ->
                                    viewModel.playEpisode(code, startPositionMs = startMs, autoPlay = true)
                                    onOpenFullPlayer()
                                },
                                onOpenSource = { url -> BrowserHelper.openUrl(context, url) }
                            )
                        }
                    }
                }

                SearchMode.ARCHIVE -> {
                    if (searchState.query.isBlank()) {
                        item {
                            EmptySearchHint(
                                title = "Instant Local Archive Search",
                                subtitle = "Type an episode number (e.g. 1000), title keyword, or year to instantaneously filter all ${allEpisodes.size} stored episodes offline."
                            )
                        }
                    } else {
                        items(localMatches, key = { it.code }) { ep ->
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
                                onShare = {
                                    BrowserHelper.shareEpisode(context, ep.fullTitle, ep.episodePageUrl, ep.shownotesUrl)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BingItResultCard(
    result: BingItEpisodeResult,
    onJumpToMoment: (Long) -> Unit,
    onOpenOnBingIt: (String) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EpisodeArtwork(
                    artworkUrl = result.artworkUrl,
                    episodeCode = result.episodeCode,
                    modifier = Modifier.size(52.dp),
                    cornerRadius = 10.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = result.episodeTitle,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = listOf(result.dateDisplay, result.durationDisplay, "${result.matches.size} matches")
                            .filter { it.isNotBlank() }
                            .joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { onOpenOnBingIt(result.bingItEpisodeUrl) }) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "View on BingIt.io", modifier = Modifier.size(18.dp))
                }
            }

            if (result.matches.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    result.matches.take(5).forEach { match ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onJumpToMoment(match.startTimeMs) },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Default.PlayArrow,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = match.timestampDisplay,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = match.snippet,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun McpHitCard(
    hit: McpSearchHit,
    onJumpToNoAgenda: (String, Long?) -> Unit,
    onOpenSource: (String) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                val code = hit.episodeCode
                if (code != null) {
                    onJumpToNoAgenda(code, hit.startTimeMs)
                } else if (!hit.originalUrl.isNullOrBlank()) {
                    onOpenSource(hit.originalUrl)
                }
            },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = hit.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (hit.startTimeMs != null) {
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        color = if (hit.episodeCode != null) NaMint.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = TimeFormat.formatMillis(hit.startTimeMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hit.episodeCode != null) NaMint else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            if (!hit.dateIso.isNullOrBlank()) {
                Text(
                    text = "${hit.dateIso} • ${if (hit.episodeCode != null) "Tap to play in app" else hit.sourceType}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (hit.snippet.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "“${hit.snippet}”",
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun EmptySearchHint(title: String, subtitle: String) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
