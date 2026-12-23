package com.noagenda.archive.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.noagenda.archive.data.NoAgendaRepository
import com.noagenda.archive.data.model.Chapter
import com.noagenda.archive.data.model.DownloadStatus
import com.noagenda.archive.data.model.Episode
import com.noagenda.archive.data.model.PodcastPerson
import com.noagenda.archive.data.model.PodcastValueInfo
import com.noagenda.archive.data.model.ShownotesDocument
import com.noagenda.archive.data.model.TranscriptCue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

enum class SleepTimerOption(val label: String, val durationMs: Long?) {
    OFF("Off", null),
    MIN_10("10 minutes", 10 * 60_000L),
    MIN_15("15 minutes", 15 * 60_000L),
    MIN_30("30 minutes", 30 * 60_000L),
    MIN_45("45 minutes", 45 * 60_000L),
    MIN_60("60 minutes", 60 * 60_000L),
    END_OF_CHAPTER("End of Chapter", -1L),
    END_OF_EPISODE("End of Episode", -2L)
}

data class PlaybackUiState(
    val currentEpisode: Episode? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isLoadingEpisode: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val skipSilence: Boolean = false,
    val volumeBoost: Boolean = false,
    val chapters: List<Chapter> = emptyList(),
    val currentChapterIndex: Int = -1,
    val transcriptCues: List<TranscriptCue> = emptyList(),
    val isTranscriptLoading: Boolean = false,
    val shownotes: ShownotesDocument? = null,
    val isShownotesLoading: Boolean = false,
    val people: List<PodcastPerson> = emptyList(),
    val valueInfo: PodcastValueInfo? = null,
    val mcpErrataNotes: List<String> = emptyList(),
    val sleepTimerOption: SleepTimerOption = SleepTimerOption.OFF,
    val sleepTimerRemainingMs: Long = 0L,
    val errorMessage: String? = null
) {
    val currentChapter: Chapter?
        get() = chapters.getOrNull(currentChapterIndex)

    val activeArtworkUrl: String?
        get() = currentChapter?.imgUrl?.takeIf { it.isNotBlank() }
            ?: currentEpisode?.bestArtworkUrl
}

class PlayerController(
    private val context: Context,
    private val repository: NoAgendaRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private var mediaController: MediaController? = null
    private var tickerJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var enrichmentJob: Job? = null
    private var episodeObserverJob: Job? = null
    private var hasAttemptedLaunchRestore = false

    init {
        scope.launch {
            repository.prefs.preferencesFlow.collect { prefs ->
                _state.update {
                    it.copy(
                        playbackSpeed = prefs.playbackSpeed,
                        skipSilence = prefs.skipSilence,
                        volumeBoost = prefs.volumeBoost
                    )
                }
            }
        }
        scope.launch {
            NoAgendaPlaybackService.id3Chapters.collect { pair ->
                val currentCode = _state.value.currentEpisode?.code
                if (pair != null && pair.first == currentCode && _state.value.chapters.isEmpty() && pair.second.isNotEmpty()) {
                    _state.update { s ->
                        val idx = findChapterIndex(pair.second, s.positionMs)
                        s.copy(chapters = pair.second, currentChapterIndex = idx)
                    }
                }
            }
        }
        connectToService()
    }

    private fun connectToService() {
        scope.launch {
            runCatching {
                val token = SessionToken(context, ComponentName(context, NoAgendaPlaybackService::class.java))
                val controller = MediaController.Builder(context, token).buildAsync().await()
                mediaController = controller
                attachPlayerListener(controller)
                syncFromExistingController(controller)
                startPositionTicker()
                maybeRestoreLastSessionOnLaunch()
            }.onFailure { err ->
                _state.update { it.copy(errorMessage = "Audio engine connection error: ${err.message}") }
            }
        }
    }

    private fun attachPlayerListener(controller: MediaController) {
        controller.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.update { it.copy(isPlaying = isPlaying) }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                _state.update {
                    it.copy(
                        isBuffering = playbackState == Player.STATE_BUFFERING,
                        durationMs = controller.duration.takeIf { d -> d > 0L } ?: it.durationMs
                    )
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        errorMessage = "Playback error: ${error.localizedMessage ?: "Unable to stream audio"}"
                    )
                }
            }
        })
    }

    private suspend fun syncFromExistingController(controller: MediaController) {
        val activeCode = controller.currentMediaItem?.mediaId
        if (!activeCode.isNullOrBlank()) {
            val ep = repository.getEpisode(activeCode)
            if (ep != null) {
                hasAttemptedLaunchRestore = true
                observeCurrentEpisode(ep.code)
                _state.update {
                    it.copy(
                        currentEpisode = ep,
                        isPlaying = controller.isPlaying,
                        positionMs = controller.currentPosition.coerceAtLeast(0L),
                        durationMs = controller.duration.takeIf { d -> d > 0L } ?: ep.effectiveDurationMs
                    )
                }
                loadEpisodeExtras(ep)
            }
        }
    }

    /**
     * Automatically restores the user's last played episode and exact playback position on app launch!
     */
    fun maybeRestoreLastSessionOnLaunch() {
        if (hasAttemptedLaunchRestore) return
        scope.launch {
            val prefs = repository.prefs.getSnapshot()
            if (!prefs.rememberPosition || !prefs.restoreLastEpisodeOnLaunch) return@launch
            if (mediaController?.currentMediaItem != null) {
                hasAttemptedLaunchRestore = true
                return@launch
            }

            val code = prefs.lastEpisodeCode
                ?: repository.getEpisode("1916")?.takeIf { it.lastPlayedAt > 0L }?.code
                ?: return@launch

            val ep = repository.getEpisode(code) ?: return@launch
            hasAttemptedLaunchRestore = true

            val savedPos = when {
                prefs.lastEpisodeCode == code && prefs.lastPositionMs > 0L -> prefs.lastPositionMs
                ep.positionMs > 0L -> ep.positionMs
                else -> 0L
            }
            // Apply subtle smart rewind if paused for more than 2 minutes
            val elapsedSincePause = System.currentTimeMillis() - prefs.lastPausedAtMs
            val rewindMs = if (savedPos > 10_000L && elapsedSincePause > 120_000L) {
                prefs.smartRewindSeconds * 1000L
            } else 0L
            val resumePos = (savedPos - rewindMs).coerceAtLeast(0L)

            playEpisode(
                episodeCode = code,
                overrideStartPositionMs = resumePos,
                autoPlay = prefs.autoPlayOnLaunch
            )
        }
    }

    fun playEpisode(
        episodeCode: String,
        overrideStartPositionMs: Long? = null,
        autoPlay: Boolean = true
    ) {
        scope.launch {
            _state.update { it.copy(isLoadingEpisode = true, errorMessage = null) }
            val result = repository.ensureEpisodeDetails(episodeCode)
            val episode = result.getOrElse { err ->
                _state.update {
                    it.copy(
                        isLoadingEpisode = false,
                        errorMessage = "Could not load episode $episodeCode: ${err.message}"
                    )
                }
                return@launch
            }

            val localFile = episode.localFilePath?.let { File(it) }
            val mediaUri: Uri = when {
                episode.downloadStatus == DownloadStatus.DOWNLOADED && localFile != null && localFile.exists() -> {
                    Uri.fromFile(localFile)
                }
                !episode.audioUrl.isNullOrBlank() -> Uri.parse(episode.audioUrl)
                else -> {
                    _state.update {
                        it.copy(
                            isLoadingEpisode = false,
                            errorMessage = "No audio stream found for Episode ${episode.code}"
                        )
                    }
                    return@launch
                }
            }

            val prefs = repository.prefs.getSnapshot()
            val startPos = when {
                overrideStartPositionMs != null -> overrideStartPositionMs.coerceAtLeast(0L)
                prefs.rememberPosition && !episode.isPlayed && episode.positionMs > 0L -> episode.positionMs
                else -> 0L
            }

            val metadata = MediaMetadata.Builder()
                .setTitle(episode.fullTitle)
                .setArtist("Adam Curry & John C. Dvorak")
                .setAlbumTitle("No Agenda Show")
                .setArtworkUri(Uri.parse(episode.bestArtworkUrl))
                .build()

            val mediaItem = MediaItem.Builder()
                .setMediaId(episode.code)
                .setUri(mediaUri)
                .setMediaMetadata(metadata)
                .build()

            observeCurrentEpisode(episode.code)

            val controller = mediaController
            if (controller != null) {
                controller.setMediaItem(mediaItem, startPos)
                controller.playbackParameters = PlaybackParameters(prefs.playbackSpeed)
                controller.prepare()
                controller.playWhenReady = autoPlay
                sendServiceCommand(NoAgendaPlaybackService.CMD_SET_SKIP_SILENCE, prefs.skipSilence)
                sendServiceCommand(NoAgendaPlaybackService.CMD_SET_VOLUME_BOOST, prefs.volumeBoost)
            }

            _state.update {
                it.copy(
                    currentEpisode = episode,
                    isLoadingEpisode = false,
                    positionMs = startPos,
                    durationMs = episode.effectiveDurationMs,
                    chapters = emptyList(),
                    currentChapterIndex = -1,
                    transcriptCues = emptyList(),
                    shownotes = null,
                    people = repository.parsePeople(episode),
                    valueInfo = repository.parseValueInfo(episode),
                    mcpErrataNotes = emptyList()
                )
            }

            repository.savePlaybackProgress(
                code = episode.code,
                positionMs = startPos,
                durationMs = episode.effectiveDurationMs,
                isPaused = !autoPlay
            )

            loadEpisodeExtras(episode)
        }
    }

    private fun observeCurrentEpisode(code: String) {
        episodeObserverJob?.cancel()
        episodeObserverJob = scope.launch {
            repository.observeEpisode(code).collect { updated ->
                if (updated != null) {
                    _state.update {
                        it.copy(
                            currentEpisode = updated,
                            people = repository.parsePeople(updated),
                            valueInfo = repository.parseValueInfo(updated)
                        )
                    }
                }
            }
        }
    }

    private fun loadEpisodeExtras(episode: Episode) {
        enrichmentJob?.cancel()
        enrichmentJob = scope.launch {
            // Load Podcasting 2.0 JSON chapters
            launch {
                val chapters = repository.loadChapters(episode)
                if (chapters.isNotEmpty() && _state.value.currentEpisode?.code == episode.code) {
                    val idx = findChapterIndex(chapters, _state.value.positionMs)
                    _state.update { it.copy(chapters = chapters, currentChapterIndex = idx) }
                }
            }
            // Load structured Shownotes + canonical adam.curry.com link
            launch {
                _state.update { it.copy(isShownotesLoading = true) }
                val doc = repository.loadShownotes(episode)
                if (_state.value.currentEpisode?.code == episode.code) {
                    _state.update { it.copy(shownotes = doc, isShownotesLoading = false) }
                }
            }
            // Load Podcasting 2.0 SRT transcript (with Adam Curry MCP fallback!)
            launch {
                _state.update { it.copy(isTranscriptLoading = true) }
                val cues = repository.loadTranscript(episode)
                if (_state.value.currentEpisode?.code == episode.code) {
                    _state.update { it.copy(transcriptCues = cues, isTranscriptLoading = false) }
                }
            }
            // Load Adam Curry MCP errata / public notes if available
            launch {
                val notes = repository.mcpClient.getEpisodeNotes(episode.code).getOrDefault(emptyList())
                if (_state.value.currentEpisode?.code == episode.code) {
                    _state.update { it.copy(mcpErrataNotes = notes) }
                }
            }
        }
    }

    fun togglePlayPause() {
        val controller = mediaController ?: return
        if (controller.currentMediaItem == null) {
            val ep = _state.value.currentEpisode
            if (ep != null) {
                playEpisode(ep.code, overrideStartPositionMs = _state.value.positionMs, autoPlay = true)
            }
            return
        }
        if (controller.isPlaying) {
            controller.pause()
        } else {
            controller.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        mediaController?.seekTo(clamped)
        _state.update { s ->
            val idx = findChapterIndex(s.chapters, clamped)
            s.copy(positionMs = clamped, currentChapterIndex = idx)
        }
        val code = _state.value.currentEpisode?.code ?: return
        scope.launch {
            repository.savePlaybackProgress(code, clamped, _state.value.durationMs, isPaused = !_state.value.isPlaying)
        }
    }

    fun skipForward() {
        scope.launch {
            val secs = repository.prefs.getSnapshot().skipForwardSeconds
            val dur = _state.value.durationMs
            val target = (_state.value.positionMs + secs * 1000L).let {
                if (dur > 0L) it.coerceAtMost(dur) else it
            }
            seekTo(target)
        }
    }

    fun skipBackward() {
        scope.launch {
            val secs = repository.prefs.getSnapshot().skipBackSeconds
            seekTo((_state.value.positionMs - secs * 1000L).coerceAtLeast(0L))
        }
    }

    fun jumpToChapter(chapter: Chapter) {
        seekTo(chapter.startTimeMs)
        if (mediaController?.isPlaying == false) {
            mediaController?.play()
        }
    }

    fun nextChapter() {
        val s = _state.value
        val next = s.chapters.getOrNull(s.currentChapterIndex + 1) ?: return
        jumpToChapter(next)
    }

    fun previousChapter() {
        val s = _state.value
        val current = s.currentChapter ?: return
        // If > 5s into current chapter, restart it; otherwise go to previous
        if (s.positionMs - current.startTimeMs > 5_000L) {
            seekTo(current.startTimeMs)
        } else {
            val prev = s.chapters.getOrNull((s.currentChapterIndex - 1).coerceAtLeast(0)) ?: return
            seekTo(prev.startTimeMs)
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.5f)
        mediaController?.playbackParameters = PlaybackParameters(clamped)
        scope.launch { repository.prefs.setPlaybackSpeed(clamped) }
    }

    fun setSkipSilence(enabled: Boolean) {
        sendServiceCommand(NoAgendaPlaybackService.CMD_SET_SKIP_SILENCE, enabled)
        scope.launch { repository.prefs.setSkipSilence(enabled) }
    }

    fun setVolumeBoost(enabled: Boolean) {
        sendServiceCommand(NoAgendaPlaybackService.CMD_SET_VOLUME_BOOST, enabled)
        scope.launch { repository.prefs.setVolumeBoost(enabled) }
    }

    fun setSleepTimer(option: SleepTimerOption) {
        sleepTimerJob?.cancel()
        if (option == SleepTimerOption.OFF) {
            _state.update { it.copy(sleepTimerOption = SleepTimerOption.OFF, sleepTimerRemainingMs = 0L) }
            return
        }
        val fixedMs = option.durationMs
        if (fixedMs != null && fixedMs > 0L) {
            _state.update { it.copy(sleepTimerOption = option, sleepTimerRemainingMs = fixedMs) }
            sleepTimerJob = scope.launch {
                var remaining: Long = fixedMs
                while (isActive && remaining > 0L) {
                    delay(1_000L)
                    if (_state.value.isPlaying) {
                        remaining = (remaining - 1_000L).coerceAtLeast(0L)
                        _state.update { it.copy(sleepTimerRemainingMs = remaining) }
                    }
                }
                if (remaining <= 0L) {
                    mediaController?.pause()
                    _state.update { it.copy(sleepTimerOption = SleepTimerOption.OFF, sleepTimerRemainingMs = 0L) }
                }
            }
        } else {
            // End of chapter or End of episode
            _state.update { it.copy(sleepTimerOption = option, sleepTimerRemainingMs = 0L) }
        }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    suspend fun onEpisodeEnded(finishedCode: String) {
        if (_state.value.sleepTimerOption == SleepTimerOption.END_OF_EPISODE) {
            _state.update { it.copy(sleepTimerOption = SleepTimerOption.OFF, sleepTimerRemainingMs = 0L) }
            return
        }
        val next = repository.resolveNextEpisode(finishedCode) ?: return
        playEpisode(next.code, overrideStartPositionMs = null, autoPlay = true)
    }

    private var lastWidgetPushMs = 0L
    private var lastWidgetPlaying: Boolean? = null
    private var lastWidgetChapterIdx: Int = -99
    private var lastWidgetEpisodeCode: String? = null

    private fun pushWidgetIfNeeded(force: Boolean = false) {
        val s = _state.value
        val ep = s.currentEpisode ?: return
        val now = System.currentTimeMillis()
        val stateChanged = lastWidgetPlaying != s.isPlaying ||
            lastWidgetChapterIdx != s.currentChapterIndex ||
            lastWidgetEpisodeCode != ep.code
        if (!force && !stateChanged && (now - lastWidgetPushMs) < 5_000L) return

        lastWidgetPushMs = now
        lastWidgetPlaying = s.isPlaying
        lastWidgetChapterIdx = s.currentChapterIndex
        lastWidgetEpisodeCode = ep.code

        com.noagenda.archive.widget.NoAgendaWidgetUpdater.updateFromSnapshot(
            context,
            com.noagenda.archive.widget.NoAgendaWidgetUpdater.snapshotFromEpisode(
                episode = ep,
                isPlaying = s.isPlaying,
                positionMs = s.positionMs,
                durationMs = s.durationMs.takeIf { it > 0L } ?: ep.effectiveDurationMs,
                chapterTitle = s.currentChapter?.title,
                artworkUrl = s.activeArtworkUrl
            )
        )
    }

    private fun startPositionTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                val controller = mediaController
                if (controller != null && controller.currentMediaItem != null) {
                    val pos = controller.currentPosition.coerceAtLeast(0L)
                    val dur = controller.duration.takeIf { it > 0L } ?: _state.value.durationMs
                    val prevChapterIdx = _state.value.currentChapterIndex
                    val newChapterIdx = findChapterIndex(_state.value.chapters, pos)

                    // Handle "End of Chapter" sleep timer!
                    if (_state.value.sleepTimerOption == SleepTimerOption.END_OF_CHAPTER &&
                        prevChapterIdx >= 0 && newChapterIdx > prevChapterIdx && controller.isPlaying
                    ) {
                        controller.pause()
                        _state.update { it.copy(sleepTimerOption = SleepTimerOption.OFF) }
                    }

                    _state.update {
                        it.copy(
                            positionMs = pos,
                            durationMs = dur,
                            currentChapterIndex = newChapterIdx,
                            isPlaying = controller.isPlaying
                        )
                    }
                    pushWidgetIfNeeded()
                }
                delay(500L)
            }
        }
    }

    private fun sendServiceCommand(action: String, enabled: Boolean) {
        val controller = mediaController ?: return
        val args = Bundle().apply { putBoolean(NoAgendaPlaybackService.ARG_ENABLED, enabled) }
        controller.sendCustomCommand(SessionCommand(action, Bundle.EMPTY), args)
    }

    private fun findChapterIndex(chapters: List<Chapter>, positionMs: Long): Int {
        if (chapters.isEmpty()) return -1
        var active = 0
        for (i in chapters.indices) {
            if (positionMs >= chapters[i].startTimeMs) {
                active = i
            } else {
                break
            }
        }
        return active
    }
}
