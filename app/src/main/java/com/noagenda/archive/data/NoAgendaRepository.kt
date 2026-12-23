package com.noagenda.archive.data

import com.noagenda.archive.data.local.NoAgendaDatabase
import com.noagenda.archive.data.model.Bookmark
import com.noagenda.archive.data.model.Chapter
import com.noagenda.archive.data.model.DownloadStatus
import com.noagenda.archive.data.model.Episode
import com.noagenda.archive.data.model.PodcastPerson
import com.noagenda.archive.data.model.PodcastValueInfo
import com.noagenda.archive.data.model.PodrollShow
import com.noagenda.archive.data.model.QueueItem
import com.noagenda.archive.data.model.ShownotesDocument
import com.noagenda.archive.data.model.TranscriptCue
import com.noagenda.archive.data.prefs.AutoAdvanceMode
import com.noagenda.archive.data.prefs.UserPreferencesRepository
import com.noagenda.archive.data.remote.AdamCurryMcpClient
import com.noagenda.archive.data.remote.ArchiveHtmlParser
import com.noagenda.archive.data.remote.BingItClient
import com.noagenda.archive.data.remote.ChaptersAndTranscriptParser
import com.noagenda.archive.data.remote.RssChannelMetadata
import com.noagenda.archive.data.remote.RssPodcast20Parser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.ConcurrentHashMap

class NoAgendaRepository(
    private val db: NoAgendaDatabase,
    val prefs: UserPreferencesRepository,
    val okHttpClient: OkHttpClient,
    val bingItClient: BingItClient,
    val mcpClient: AdamCurryMcpClient
) {
    private val episodeDao = db.episodeDao()
    private val bookmarkDao = db.bookmarkDao()
    private val queueDao = db.queueDao()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val chaptersCache = ConcurrentHashMap<String, List<Chapter>>()
    private val transcriptCache = ConcurrentHashMap<String, List<TranscriptCue>>()
    private val shownotesCache = ConcurrentHashMap<String, ShownotesDocument>()

    private val _channelMetadata = MutableStateFlow<RssChannelMetadata?>(null)
    val channelMetadata: StateFlow<RssChannelMetadata?> = _channelMetadata.asStateFlow()

    val allEpisodesNewest: Flow<List<Episode>> = episodeDao.observeAllNewestFirst()
    val allEpisodesOldest: Flow<List<Episode>> = episodeDao.observeAllOldestFirst()
    val yearsFlow: Flow<List<Int>> = episodeDao.observeYears()
    val mostRecentlyPlayedFlow: Flow<Episode?> = episodeDao.observeMostRecentlyPlayed()
    val inProgressFlow: Flow<List<Episode>> = episodeDao.observeInProgress()
    val favoritesFlow: Flow<List<Episode>> = episodeDao.observeFavorites()
    val downloadedFlow: Flow<List<Episode>> = episodeDao.observeDownloaded()
    val recentlyPlayedFlow: Flow<List<Episode>> = episodeDao.observeRecentlyPlayed()
    val queueEpisodesFlow: Flow<List<Episode>> = queueDao.observeQueueEpisodes()
    val allBookmarksFlow: Flow<List<Bookmark>> = bookmarkDao.observeAll()

    fun observeEpisode(code: String): Flow<Episode?> = episodeDao.observeByCode(code)
    fun observeBookmarksForEpisode(code: String): Flow<List<Bookmark>> = bookmarkDao.observeForEpisode(code)
    suspend fun getEpisode(code: String): Episode? = episodeDao.getByCode(code)
    suspend fun getEpisodeCount(): Int = episodeDao.count()

    // Android Auto MediaLibraryService helpers
    suspend fun getRecentlyPlayedForAuto(limit: Int = 25): List<Episode> = episodeDao.getRecentlyPlayedList(limit)
    suspend fun getLatestForAuto(limit: Int = 50): List<Episode> = episodeDao.getLatestEpisodes(limit)
    suspend fun getDownloadsForAuto(): List<Episode> = episodeDao.getDownloadedEpisodesList()
    suspend fun getFavoritesForAuto(): List<Episode> = episodeDao.getFavoritesList()
    suspend fun getYearsForAuto(): List<Int> = episodeDao.getDistinctYears()
    suspend fun getEpisodesByYearForAuto(year: Int): List<Episode> = episodeDao.getEpisodesByYear(year)
    suspend fun searchLocalForAuto(query: String, limit: Int = 30): List<Episode> = episodeDao.searchLocal(query.trim(), limit)
    suspend fun getQueueForAuto(): List<Episode> {
        val items = queueDao.getAllQueueItems()
        return items.mapNotNull { episodeDao.getByCode(it.episodeCode) }
    }

    private suspend fun fetchString(url: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "NoAgendaArchiveAndroid/1.0")
            .build()
        okHttpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code} fetching $url")
            resp.body?.string().orEmpty()
        }
    }

    /**
     * Fetches the complete archive list from https://noagendashow.net/podcast/all/
     * and upserts all 1,917 episodes into Room without losing local playback positions.
     */
    suspend fun syncArchive(): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val html = fetchString("${ArchiveHtmlParser.BASE_URL}/podcast/all/")
            val episodes = ArchiveHtmlParser.parseArchiveHtml(html)
            if (episodes.isNotEmpty()) {
                episodeDao.upsertArchiveList(episodes)
                prefs.setLastArchiveSyncAt(System.currentTimeMillis())
            }
            episodes.size
        }
    }

    /**
     * Fetches the official Podcasting 2.0 RSS feed (http://feed.nashownotes.com/rss.xml)
     * to enrich the latest 250 episodes with chapters, transcripts, people, V4V splits,
     * high-res album art, and show notes links.
     */
    suspend fun syncPodcast20Rss(): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val xml = fetchString(RssPodcast20Parser.RSS_FEED_URL)
            val channel = RssPodcast20Parser.parseFeed(xml)
            _channelMetadata.value = channel
            for (item in channel.items) {
                val peopleJson = item.people.takeIf { it.isNotEmpty() }?.let { json.encodeToString(it) }
                val valueJson = item.valueInfo?.let { json.encodeToString(it) }
                episodeDao.updateEnrichment(
                    code = item.code,
                    audioUrl = item.audioUrl,
                    coverLargeUrl = item.coverLargeUrl,
                    durationSeconds = item.durationSeconds,
                    publishedDateIso = null,
                    shownotesUrl = item.shownotesUrl,
                    shownotesPageUrl = "${ArchiveHtmlParser.BASE_URL}/listen/${item.code}/shownotes",
                    chaptersUrl = item.chaptersUrl,
                    transcriptUrl = item.transcriptUrl,
                    peopleJson = peopleJson,
                    valueSplitsJson = valueJson,
                    fundingUrl = item.fundingUrl,
                    creditsSummary = null,
                    markDetailLoaded = 0
                )
            }
            channel.items.size
        }
    }

    /**
     * Ensures an episode has its exact audioUrl, coverLargeUrl, duration, shownotes link,
     * and Podcasting 2.0 metadata resolved from https://noagendashow.net/listen/<code>.
     */
    suspend fun ensureEpisodeDetails(code: String, forceRefresh: Boolean = false): Result<Episode> =
        withContext(Dispatchers.IO) {
            runCatching {
                val existing = episodeDao.getByCode(code)
                if (existing != null && existing.detailLoaded && !existing.audioUrl.isNullOrBlank() && !forceRefresh) {
                    return@runCatching existing
                }

                val html = fetchString("${ArchiveHtmlParser.BASE_URL}/listen/$code")
                val details = ArchiveHtmlParser.parseEpisodePage(code, html)

                // If episode isn't in DB yet (e.g. deep link before first sync), create it
                if (existing == null) {
                    val numeric = code.toDoubleOrNull() ?: 0.0
                    episodeDao.insertIgnore(
                        listOf(
                            Episode(
                                code = code,
                                numericCode = numeric,
                                title = "No Agenda $code",
                                fullTitle = "$code: No Agenda $code",
                                dateDisplay = details.publishedDateIso.orEmpty(),
                                publishedDateIso = details.publishedDateIso,
                                year = details.publishedDateIso?.take(4)?.toIntOrNull() ?: 0,
                                episodePageUrl = "${ArchiveHtmlParser.BASE_URL}/listen/$code",
                                audioUrl = details.audioUrl,
                                coverThumbUrl = "${ArchiveHtmlParser.BASE_URL}/media/cache/cover_small/$code.png",
                                coverLargeUrl = details.coverLargeUrl,
                                durationSeconds = details.durationSeconds,
                                shownotesUrl = if (details.hasShownotesPage) "http://$code.noagendanotes.com" else null,
                                shownotesPageUrl = details.shownotesPageUrl,
                                chaptersUrl = details.chaptersUrl,
                                transcriptUrl = details.transcriptUrl,
                                creditsSummary = details.creditsSummary,
                                detailLoaded = true
                            )
                        )
                    )
                } else {
                    episodeDao.updateEnrichment(
                        code = code,
                        audioUrl = details.audioUrl,
                        coverLargeUrl = details.coverLargeUrl,
                        durationSeconds = details.durationSeconds,
                        publishedDateIso = details.publishedDateIso,
                        shownotesUrl = if (details.hasShownotesPage && existing.shownotesUrl.isNullOrBlank()) {
                            "http://$code.noagendanotes.com"
                        } else null,
                        shownotesPageUrl = details.shownotesPageUrl,
                        chaptersUrl = details.chaptersUrl,
                        transcriptUrl = details.transcriptUrl,
                        peopleJson = null,
                        valueSplitsJson = null,
                        fundingUrl = null,
                        creditsSummary = details.creditsSummary,
                        markDetailLoaded = 1
                    )
                }

                episodeDao.getByCode(code) ?: error("Episode $code not found after enrichment")
            }
        }

    suspend fun loadChapters(episode: Episode): List<Chapter> = withContext(Dispatchers.IO) {
        chaptersCache[episode.code]?.let { return@withContext it }

        val candidateUrls = buildList {
            episode.chaptersUrl?.takeIf { it.isNotBlank() }?.let { add(it) }
            if (episode.numericCode >= 1650.0) {
                add("https://mp3s.nashownotes.com/NA-${episode.code}-Chapters.json")
            }
        }.distinct()

        for (url in candidateUrls) {
            val parsed = runCatching {
                val raw = fetchString(url)
                ChaptersAndTranscriptParser.parseChaptersJson(raw)
            }.getOrNull()
            if (!parsed.isNullOrEmpty()) {
                chaptersCache[episode.code] = parsed
                return@withContext parsed
            }
        }
        emptyList()
    }

    suspend fun loadTranscript(episode: Episode): List<TranscriptCue> = withContext(Dispatchers.IO) {
        transcriptCache[episode.code]?.let { return@withContext it }

        // 1. Try official Podcasting 2.0 SRT transcript first
        val srtCandidates = buildList {
            episode.transcriptUrl?.takeIf { it.isNotBlank() }?.let { add(it) }
            if (episode.numericCode >= 1450.0) {
                add("https://mp3s.nashownotes.com/NA-${episode.code}-Captions.srt")
            }
        }.distinct()

        for (url in srtCandidates) {
            val cues = runCatching {
                ChaptersAndTranscriptParser.parseSrt(fetchString(url))
            }.getOrNull()
            if (!cues.isNullOrEmpty()) {
                transcriptCache[episode.code] = cues
                return@withContext cues
            }
        }

        // 2. Fallback to Adam Curry's MCP server (has transcripts for 1,915 episodes back to 2007!)
        val mcpCues = mcpClient.getEpisodeTranscriptCues(episode.code).getOrNull()
        if (!mcpCues.isNullOrEmpty()) {
            transcriptCache[episode.code] = mcpCues
            return@withContext mcpCues
        }

        emptyList()
    }

    suspend fun loadShownotes(episode: Episode): ShownotesDocument = withContext(Dispatchers.IO) {
        shownotesCache[episode.code]?.let { return@withContext it }

        val pageUrl = episode.shownotesPageUrl ?: "${ArchiveHtmlParser.BASE_URL}/listen/${episode.code}/shownotes"
        val doc = runCatching {
            val html = fetchString(pageUrl)
            ArchiveHtmlParser.parseShownotesPage(episode.code, html)
        }.getOrElse {
            ShownotesDocument(
                episodeCode = episode.code,
                externalUrl = episode.shownotesUrl,
                noAgendaNetUrl = pageUrl,
                sections = emptyList(),
                available = !episode.shownotesUrl.isNullOrBlank()
            )
        }

        // Persist canonical adam.curry.com shownotes link if discovered
        if (!doc.externalUrl.isNullOrBlank() && doc.externalUrl != episode.shownotesUrl) {
            episodeDao.updateEnrichment(
                code = episode.code,
                audioUrl = null,
                coverLargeUrl = null,
                durationSeconds = 0,
                publishedDateIso = null,
                shownotesUrl = doc.externalUrl,
                shownotesPageUrl = pageUrl,
                chaptersUrl = null,
                transcriptUrl = null,
                peopleJson = null,
                valueSplitsJson = null,
                fundingUrl = null,
                creditsSummary = null,
                markDetailLoaded = 0
            )
        }

        shownotesCache[episode.code] = doc
        doc
    }

    fun parsePeople(episode: Episode): List<PodcastPerson> {
        val raw = episode.peopleJson ?: return defaultHosts()
        return runCatching { json.decodeFromString<List<PodcastPerson>>(raw) }
            .getOrNull()?.takeIf { it.isNotEmpty() } ?: defaultHosts()
    }

    fun parseValueInfo(episode: Episode): PodcastValueInfo? {
        val raw = episode.valueSplitsJson
        if (!raw.isNullOrBlank()) {
            runCatching { json.decodeFromString<PodcastValueInfo>(raw) }.getOrNull()?.let { return it }
        }
        return _channelMetadata.value?.channelValue
    }

    fun getPodrollShows(): List<PodrollShow> = _channelMetadata.value?.podroll ?: emptyList()

    private fun defaultHosts() = listOf(
        PodcastPerson(name = "Adam Curry", role = "host", href = "https://noagendashow.net/adam-curry"),
        PodcastPerson(name = "John C. Dvorak", role = "host", href = "https://noagendashow.net/john-c-dvorak")
    )

    suspend fun savePlaybackProgress(code: String, positionMs: Long, durationMs: Long, isPaused: Boolean = false) {
        val prefSnapshot = prefs.getSnapshot()
        if (!prefSnapshot.rememberPosition) return
        val now = System.currentTimeMillis()
        val markPlayed = durationMs > 60_000L && positionMs >= (durationMs - 30_000L)
        episodeDao.updatePlaybackProgress(
            code = code,
            positionMs = if (markPlayed) 0L else positionMs.coerceAtLeast(0L),
            durationMs = durationMs,
            lastPlayedAt = now,
            isPlayed = if (markPlayed) 1 else 0
        )
        prefs.saveLastPlayback(
            episodeCode = code,
            positionMs = if (markPlayed) 0L else positionMs.coerceAtLeast(0L),
            pausedAtMs = if (isPaused) now else prefSnapshot.lastPausedAtMs
        )
    }

    suspend fun markPlayed(code: String, played: Boolean) {
        episodeDao.setPlayed(code, played)
    }

    suspend fun toggleFavorite(code: String, favorite: Boolean) {
        episodeDao.setFavorite(code, favorite)
    }

    suspend fun addBookmark(episode: Episode, positionMs: Long, note: String, chapterTitle: String?) {
        bookmarkDao.insert(
            Bookmark(
                episodeCode = episode.code,
                episodeTitle = episode.fullTitle,
                positionMs = positionMs,
                note = note.trim().ifBlank { "Saved moment" },
                chapterTitle = chapterTitle
            )
        )
    }

    suspend fun deleteBookmark(id: Long) {
        bookmarkDao.deleteById(id)
    }

    suspend fun addToQueue(episodeCode: String, playNext: Boolean = false) {
        val order = if (playNext) queueDao.getMinOrder() - 1 else queueDao.getMaxOrder() + 1
        queueDao.insert(QueueItem(episodeCode = episodeCode, sortOrder = order))
    }

    suspend fun removeFromQueue(episodeCode: String) {
        queueDao.remove(episodeCode)
    }

    suspend fun clearQueue() {
        queueDao.clear()
    }

    suspend fun resolveNextEpisode(currentCode: String): Episode? {
        // 1. Check queue first
        val queueItems = queueDao.getAllQueueItems().filter { it.episodeCode != currentCode }
        if (queueItems.isNotEmpty()) {
            val nextCode = queueItems.first().episodeCode
            queueDao.remove(nextCode)
            return episodeDao.getByCode(nextCode)
        }

        // 2. Follow user's auto-advance preference
        val current = episodeDao.getByCode(currentCode) ?: return null
        return when (prefs.getSnapshot().autoAdvanceMode) {
            AutoAdvanceMode.QUEUE_ONLY -> null
            AutoAdvanceMode.CHRONOLOGICAL_NEXT -> episodeDao.getNextChronological(current.numericCode)
            AutoAdvanceMode.NEWEST_NEXT -> episodeDao.getPreviousChronological(current.numericCode)
        }
    }

    suspend fun updateDownloadState(code: String, status: Int, progress: Int, localFilePath: String?) {
        episodeDao.updateDownloadState(code, status, progress, localFilePath)
    }

    suspend fun deleteDownload(episode: Episode) = withContext(Dispatchers.IO) {
        episode.localFilePath?.let { path ->
            runCatching { File(path).delete() }
        }
        episodeDao.updateDownloadState(episode.code, DownloadStatus.NONE, 0, null)
    }
}
