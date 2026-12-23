package com.noagenda.archive.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.noagenda.archive.AppContainer
import com.noagenda.archive.data.NoAgendaRepository
import com.noagenda.archive.data.model.BingItSearchResponse
import com.noagenda.archive.data.model.Bookmark
import com.noagenda.archive.data.model.DownloadStatus
import com.noagenda.archive.data.model.Episode
import com.noagenda.archive.data.model.McpListeningEntry
import com.noagenda.archive.data.model.McpRecommendation
import com.noagenda.archive.data.model.McpSearchHit
import com.noagenda.archive.data.prefs.AppThemeMode
import com.noagenda.archive.data.prefs.AutoAdvanceMode
import com.noagenda.archive.data.prefs.UserPreferences
import com.noagenda.archive.data.remote.RssChannelMetadata
import com.noagenda.archive.playback.EpisodeDownloadManager
import com.noagenda.archive.playback.PlaybackUiState
import com.noagenda.archive.playback.PlayerController
import com.noagenda.archive.playback.SleepTimerOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ArchiveFilter(val label: String) {
    ALL("All"),
    IN_PROGRESS("In Progress"),
    UNPLAYED("Unplayed"),
    DOWNLOADED("Downloaded"),
    FAVORITES("Favorites")
}

enum class SearchMode(val label: String) {
    BINGIT("BingIt.io"),
    ADAM_MCP("Adam MCP"),
    ARCHIVE("Archive")
}

enum class McpQueryKind(val label: String) {
    SEARCH("Search Quotes"),
    ASK("Ask Adam's Archive"),
    THREAD("Topic Timeline")
}

data class SyncUiState(
    val isSyncingArchive: Boolean = false,
    val isSyncingRss: Boolean = false,
    val statusBanner: String? = null,
    val errorMessage: String? = null
)

data class SearchUiState(
    val mode: SearchMode = SearchMode.BINGIT,
    val mcpKind: McpQueryKind = McpQueryKind.SEARCH,
    val query: String = "",
    val isSearching: Boolean = false,
    val bingItResponse: BingItSearchResponse? = null,
    val mcpHits: List<McpSearchHit> = emptyList(),
    val errorMessage: String? = null
)

data class UniverseUiState(
    val isLoadingMcp: Boolean = false,
    val adamRecommends: List<McpRecommendation> = emptyList(),
    val adamListening: List<McpListeningEntry> = emptyList(),
    val mcpError: String? = null
)

class MainViewModel(
    private val repository: NoAgendaRepository,
    val playerController: PlayerController,
    private val downloadManager: EpisodeDownloadManager
) : ViewModel() {

    val playbackState: StateFlow<PlaybackUiState> = playerController.state
    val preferences: StateFlow<UserPreferences> = repository.prefs.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences())

    val channelMetadata: StateFlow<RssChannelMetadata?> = repository.channelMetadata

    val allEpisodesNewest: StateFlow<List<Episode>> = repository.allEpisodesNewest
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val years: StateFlow<List<Int>> = repository.yearsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val mostRecentlyPlayed: StateFlow<Episode?> = repository.mostRecentlyPlayedFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val inProgressEpisodes: StateFlow<List<Episode>> = repository.inProgressFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloadedEpisodes: StateFlow<List<Episode>> = repository.downloadedFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteEpisodes: StateFlow<List<Episode>> = repository.favoritesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val queueEpisodes: StateFlow<List<Episode>> = repository.queueEpisodesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allBookmarks: StateFlow<List<Bookmark>> = repository.allBookmarksFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedFilter = MutableStateFlow(ArchiveFilter.ALL)
    val selectedFilter: StateFlow<ArchiveFilter> = _selectedFilter.asStateFlow()

    private val _selectedYear = MutableStateFlow<Int?>(null)
    val selectedYear: StateFlow<Int?> = _selectedYear.asStateFlow()

    private val _sortOldestFirst = MutableStateFlow(false)
    val sortOldestFirst: StateFlow<Boolean> = _sortOldestFirst.asStateFlow()

    private val _syncState = MutableStateFlow(SyncUiState())
    val syncState: StateFlow<SyncUiState> = _syncState.asStateFlow()

    private val _searchState = MutableStateFlow(SearchUiState())
    val searchState: StateFlow<SearchUiState> = _searchState.asStateFlow()

    private val _universeState = MutableStateFlow(UniverseUiState())
    val universeState: StateFlow<UniverseUiState> = _universeState.asStateFlow()

    val filteredArchiveEpisodes: StateFlow<List<Episode>> = combine(
        allEpisodesNewest,
        _selectedFilter,
        _selectedYear,
        _sortOldestFirst
    ) { episodes, filter, year, oldestFirst ->
        val filtered = episodes.filter { ep ->
            val yearOk = year == null || ep.year == year
            val filterOk = when (filter) {
                ArchiveFilter.ALL -> true
                ArchiveFilter.IN_PROGRESS -> ep.isInProgress
                ArchiveFilter.UNPLAYED -> !ep.isPlayed
                ArchiveFilter.DOWNLOADED -> ep.downloadStatus == DownloadStatus.DOWNLOADED ||
                    ep.downloadStatus == DownloadStatus.DOWNLOADING
                ArchiveFilter.FAVORITES -> ep.isFavorite
            }
            yearOk && filterOk
        }
        if (oldestFirst) filtered.reversed() else filtered
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        initialSync()
    }

    private fun initialSync() {
        viewModelScope.launch {
            val existingCount = repository.getEpisodeCount()
            val lastSync = repository.prefs.getSnapshot().lastArchiveSyncAt
            val stale = System.currentTimeMillis() - lastSync > 6 * 3600_000L

            if (existingCount == 0 || stale) {
                refreshArchiveAndRss()
            } else {
                // Still load RSS channel metadata (V4V splits, podroll) quietly in background
                launch { repository.syncPodcast20Rss() }
                playerController.maybeRestoreLastSessionOnLaunch()
            }
        }
    }

    fun refreshArchiveAndRss() {
        viewModelScope.launch {
            _syncState.update { it.copy(isSyncingArchive = true, errorMessage = null) }
            val archiveResult = repository.syncArchive()
            archiveResult.onSuccess { count ->
                _syncState.update {
                    it.copy(
                        isSyncingArchive = false,
                        isSyncingRss = true,
                        statusBanner = "Synced $count episodes from noagendashow.net"
                    )
                }
                playerController.maybeRestoreLastSessionOnLaunch()
            }.onFailure { err ->
                _syncState.update {
                    it.copy(
                        isSyncingArchive = false,
                        errorMessage = "Archive sync failed: ${err.message}"
                    )
                }
            }

            repository.syncPodcast20Rss()
            _syncState.update { it.copy(isSyncingRss = false) }
        }
    }

    fun setFilter(filter: ArchiveFilter) {
        _selectedFilter.value = filter
    }

    fun setYearFilter(year: Int?) {
        _selectedYear.value = year
    }

    fun toggleSortOrder() {
        _sortOldestFirst.value = !_sortOldestFirst.value
    }

    fun playEpisode(code: String, startPositionMs: Long? = null, autoPlay: Boolean = true) {
        playerController.playEpisode(code, overrideStartPositionMs = startPositionMs, autoPlay = autoPlay)
    }

    fun toggleFavorite(episode: Episode) {
        viewModelScope.launch { repository.toggleFavorite(episode.code, !episode.isFavorite) }
    }

    fun togglePlayed(episode: Episode) {
        viewModelScope.launch { repository.markPlayed(episode.code, !episode.isPlayed) }
    }

    fun addToQueue(episodeCode: String, playNext: Boolean = false) {
        viewModelScope.launch { repository.addToQueue(episodeCode, playNext) }
    }

    fun removeFromQueue(episodeCode: String) {
        viewModelScope.launch { repository.removeFromQueue(episodeCode) }
    }

    fun clearQueue() {
        viewModelScope.launch { repository.clearQueue() }
    }

    fun downloadEpisode(episode: Episode) {
        if (episode.downloadStatus == DownloadStatus.DOWNLOADING) {
            downloadManager.cancelDownload(episode.code)
            viewModelScope.launch { repository.updateDownloadState(episode.code, DownloadStatus.NONE, 0, null) }
        } else if (episode.downloadStatus == DownloadStatus.DOWNLOADED) {
            viewModelScope.launch { repository.deleteDownload(episode) }
        } else {
            downloadManager.enqueueDownload(episode.code)
        }
    }

    fun addBookmarkAtCurrentPosition(note: String) {
        val state = playbackState.value
        val ep = state.currentEpisode ?: return
        viewModelScope.launch {
            repository.addBookmark(ep, state.positionMs, note, state.currentChapter?.title)
        }
    }

    fun deleteBookmark(id: Long) {
        viewModelScope.launch { repository.deleteBookmark(id) }
    }

    // Search (BingIt.io + Adam Curry MCP + Local Archive)
    fun setSearchMode(mode: SearchMode) {
        _searchState.update { it.copy(mode = mode, errorMessage = null) }
    }

    fun setMcpQueryKind(kind: McpQueryKind) {
        _searchState.update { it.copy(mcpKind = kind, errorMessage = null) }
    }

    fun updateSearchQuery(query: String) {
        _searchState.update { it.copy(query = query) }
    }

    fun executeRemoteSearch() {
        val current = _searchState.value
        val q = current.query.trim()
        if (q.isBlank()) return
        if (current.mode == SearchMode.ARCHIVE) return

        viewModelScope.launch {
            _searchState.update { it.copy(isSearching = true, errorMessage = null) }
            when (current.mode) {
                SearchMode.BINGIT -> {
                    repository.bingItClient.search(q).onSuccess { resp ->
                        _searchState.update { it.copy(isSearching = false, bingItResponse = resp) }
                    }.onFailure { err ->
                        _searchState.update {
                            it.copy(isSearching = false, errorMessage = "BingIt.io search failed: ${err.message}")
                        }
                    }
                }
                SearchMode.ADAM_MCP -> {
                    val res = when (current.mcpKind) {
                        McpQueryKind.SEARCH -> repository.mcpClient.search(q)
                        McpQueryKind.ASK -> repository.mcpClient.ask(q)
                        McpQueryKind.THREAD -> repository.mcpClient.thread(q)
                    }
                    res.onSuccess { hits ->
                        _searchState.update { it.copy(isSearching = false, mcpHits = hits) }
                    }.onFailure { err ->
                        _searchState.update {
                            it.copy(isSearching = false, errorMessage = "Adam Curry MCP error: ${err.message}")
                        }
                    }
                }
                SearchMode.ARCHIVE -> {
                    _searchState.update { it.copy(isSearching = false) }
                }
            }
        }
    }

    // Universe / Adam Curry MCP live feed
    fun loadUniverseMcpDataIfNeeded(force: Boolean = false) {
        val current = _universeState.value
        if (!force && (current.isLoadingMcp || current.adamRecommends.isNotEmpty())) return
        viewModelScope.launch {
            _universeState.update { it.copy(isLoadingMcp = true, mcpError = null) }
            val recs = repository.mcpClient.getRecommends(walk = 1)
            val listening = repository.mcpClient.getListening(limit = 12)
            _universeState.update {
                it.copy(
                    isLoadingMcp = false,
                    adamRecommends = recs.getOrDefault(emptyList()),
                    adamListening = listening.getOrDefault(emptyList()),
                    mcpError = recs.exceptionOrNull()?.message
                )
            }
        }
    }

    // Settings mutations
    fun setRememberPosition(enabled: Boolean) = viewModelScope.launch { repository.prefs.setRememberPosition(enabled) }
    fun setRestoreOnLaunch(enabled: Boolean) = viewModelScope.launch { repository.prefs.setRestoreOnLaunch(enabled) }
    fun setAutoPlayOnLaunch(enabled: Boolean) = viewModelScope.launch { repository.prefs.setAutoPlayOnLaunch(enabled) }
    fun setSmartRewindSeconds(sec: Int) = viewModelScope.launch { repository.prefs.setSmartRewindSeconds(sec) }
    fun setSkipBackSeconds(sec: Int) = viewModelScope.launch { repository.prefs.setSkipBackSeconds(sec) }
    fun setSkipForwardSeconds(sec: Int) = viewModelScope.launch { repository.prefs.setSkipForwardSeconds(sec) }
    fun setAutoAdvanceMode(mode: AutoAdvanceMode) = viewModelScope.launch { repository.prefs.setAutoAdvanceMode(mode) }
    fun setThemeMode(mode: AppThemeMode) = viewModelScope.launch { repository.prefs.setThemeMode(mode) }
    fun setSleepTimer(option: SleepTimerOption) = playerController.setSleepTimer(option)

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(
                repository = container.repository,
                playerController = container.playerController,
                downloadManager = container.downloadManager
            ) as T
        }
    }
}
