package com.noagenda.archive.playback

import android.app.PendingIntent
import android.content.Intent
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Metadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.metadata.id3.ChapterFrame
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.noagenda.archive.MainActivity
import com.noagenda.archive.NoAgendaApp
import com.noagenda.archive.R
import com.noagenda.archive.data.model.Chapter
import com.noagenda.archive.data.model.DownloadStatus
import com.noagenda.archive.widget.NoAgendaWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

/**
 * Background podcast playback service built on Media3 MediaLibraryService.
 * Supports:
 * - Android Auto car browse tree, Now Playing controls (Play/Pause, Skip Back, Skip Forward, Speed),
 *   playback resumption, voice search, and steering-wheel skip intervals
 * - Home Screen Widget cold-start resume & transport buttons
 * - Lock screen & Bluetooth media controls
 * - Skip Silence, Voice Boost (LoudnessEnhancer), ID3 CHAP fallback, and continuous progress persistence
 */
@OptIn(UnstableApi::class)
class NoAgendaPlaybackService : MediaLibraryService() {

    companion object {
        const val CMD_SET_SKIP_SILENCE = "com.noagenda.archive.SET_SKIP_SILENCE"
        const val CMD_SET_VOLUME_BOOST = "com.noagenda.archive.SET_VOLUME_BOOST"
        const val CMD_SKIP_BACK = "com.noagenda.archive.CMD_SKIP_BACK"
        const val CMD_SKIP_FORWARD = "com.noagenda.archive.CMD_SKIP_FORWARD"
        const val CMD_CYCLE_SPEED = "com.noagenda.archive.CMD_CYCLE_SPEED"
        const val ARG_ENABLED = "enabled"

        const val ACTION_WIDGET_PLAY_PAUSE = "com.noagenda.archive.SERVICE_WIDGET_PLAY_PAUSE"
        const val ACTION_WIDGET_SKIP_BACK = "com.noagenda.archive.SERVICE_WIDGET_SKIP_BACK"
        const val ACTION_WIDGET_SKIP_FORWARD = "com.noagenda.archive.SERVICE_WIDGET_SKIP_FORWARD"

        private val SPEED_CYCLE = listOf(1.0f, 1.25f, 1.5f, 1.75f, 2.0f)

        private val _id3Chapters = MutableStateFlow<Pair<String, List<Chapter>>?>(null)
        val id3Chapters: StateFlow<Pair<String, List<Chapter>>?> = _id3Chapters.asStateFlow()
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var player: ExoPlayer
    private var mediaLibrarySession: MediaLibrarySession? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var progressJob: Job? = null
    private var volumeBoostEnabled: Boolean = false
    private var skipBackMs: Long = 15_000L
    private var skipForwardMs: Long = 30_000L

    override fun onCreate() {
        super.onCreate()
        val app = application as NoAgendaApp
        val repo = app.container.repository

        // Explicit MediaNotificationProvider with crisp monochrome small icon for Android Auto & lock screen
        val notificationProvider = DefaultMediaNotificationProvider(this).apply {
            setSmallIcon(R.drawable.ic_notification_na)
        }
        setMediaNotificationProvider(notificationProvider)

        val okHttpFactory = OkHttpDataSource.Factory(app.container.okHttpClient)
            .setUserAgent("NoAgendaArchiveAndroid/1.1.1")
        val dataSourceFactory = DefaultDataSource.Factory(this, okHttpFactory)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
            .build()

        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(skipBackMs)
            .setSeekForwardIncrementMs(skipForwardMs)
            .build()

        serviceScope.launch {
            repo.prefs.preferencesFlow.collect { prefs ->
                skipBackMs = prefs.skipBackSeconds * 1000L
                skipForwardMs = prefs.skipForwardSeconds * 1000L
                player.skipSilenceEnabled = prefs.skipSilence
                player.playbackParameters = PlaybackParameters(prefs.playbackSpeed)
                volumeBoostEnabled = prefs.volumeBoost
                applyVolumeBoost(prefs.volumeBoost)
            }
        }

        val collectedId3Chapters = mutableListOf<Chapter>()
        var id3ChapterEpisodeCode: String? = null

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                attachLoudnessEnhancer(audioSessionId)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    startProgressSaver()
                } else {
                    stopProgressSaver()
                    saveCurrentPosition(isPaused = true)
                }
                pushServiceWidgetUpdate()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    val finishedCode = player.currentMediaItem?.mediaId
                    if (!finishedCode.isNullOrBlank()) {
                        serviceScope.launch {
                            val dur = player.duration.coerceAtLeast(0L)
                            repo.savePlaybackProgress(finishedCode, dur, dur, isPaused = true)
                            repo.markPlayed(finishedCode, true)
                            app.container.playerController.onEpisodeEnded(finishedCode)
                        }
                    }
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                collectedId3Chapters.clear()
                id3ChapterEpisodeCode = mediaItem?.mediaId
                _id3Chapters.value = null
                pushServiceWidgetUpdate()
            }

            override fun onMetadata(metadata: Metadata) {
                val epCode = player.currentMediaItem?.mediaId ?: return
                var added = false
                for (i in 0 until metadata.length()) {
                    val entry = metadata.get(i)
                    if (entry is ChapterFrame) {
                        var title = entry.chapterId
                        for (j in 0 until entry.subFrameCount) {
                            val sub = entry.getSubFrame(j)
                            if (sub is TextInformationFrame && sub.id == "TIT2") {
                                val v = sub.values.firstOrNull()
                                if (!v.isNullOrBlank()) title = v
                            }
                        }
                        val ch = Chapter(
                            startTimeMs = entry.startTimeMs.toLong().coerceAtLeast(0L),
                            endTimeMs = entry.endTimeMs.toLong().takeIf { it > 0L },
                            title = title.ifBlank { "Chapter" }
                        )
                        if (collectedId3Chapters.none { it.startTimeMs == ch.startTimeMs }) {
                            collectedId3Chapters.add(ch)
                            added = true
                        }
                    }
                }
                if (added && id3ChapterEpisodeCode == epCode) {
                    _id3Chapters.value = epCode to collectedId3Chapters.sortedBy { it.startTimeMs }
                }
            }
        })

        attachLoudnessEnhancer(player.audioSessionId)

        // Wrap ExoPlayer so Android Auto, Bluetooth AVRCP, and steering-wheel buttons always
        // see Prev/Next/SeekBack/SeekForward as enabled and skip cleanly by podcast intervals!
        val carFriendlyPlayer = object : ForwardingPlayer(player) {
            override fun getAvailableCommands(): Player.Commands {
                return super.getAvailableCommands()
                    .buildUpon()
                    .add(Player.COMMAND_PLAY_PAUSE)
                    .add(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_BACK)
                    .add(Player.COMMAND_SEEK_FORWARD)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                    .add(Player.COMMAND_SEEK_TO_NEXT)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                    .build()
            }

            override fun isCommandAvailable(command: Int): Boolean {
                return when (command) {
                    Player.COMMAND_PLAY_PAUSE,
                    Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
                    Player.COMMAND_SEEK_BACK,
                    Player.COMMAND_SEEK_FORWARD,
                    Player.COMMAND_SEEK_TO_PREVIOUS,
                    Player.COMMAND_SEEK_TO_NEXT,
                    Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> true
                    else -> super.isCommandAvailable(command)
                }
            }

            override fun hasPreviousMediaItem(): Boolean = true
            override fun hasNextMediaItem(): Boolean = true
            override fun getSeekBackIncrement(): Long = skipBackMs
            override fun getSeekForwardIncrement(): Long = skipForwardMs

            override fun seekBack() = seekBy(-skipBackMs)
            override fun seekForward() = seekBy(skipForwardMs)
            override fun seekToPrevious() = seekBy(-skipBackMs)
            override fun seekToNext() = seekBy(skipForwardMs)
            override fun seekToPreviousMediaItem() = seekBy(-skipBackMs)
            override fun seekToNextMediaItem() = seekBy(skipForwardMs)
        }

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_PLAYER, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val customButtons = AndroidAutoLibraryCallback.buildCarCustomLayout()

        val autoCallback = AndroidAutoLibraryCallback(
            scope = serviceScope,
            repository = repo,
            customLayoutButtons = customButtons,
            onCustomCommandAction = { action, args ->
                when (action) {
                    CMD_SKIP_BACK -> seekBy(-skipBackMs)
                    CMD_SKIP_FORWARD -> seekBy(skipForwardMs)
                    CMD_CYCLE_SPEED -> cyclePlaybackSpeed()
                    CMD_SET_SKIP_SILENCE -> player.skipSilenceEnabled = args.getBoolean(ARG_ENABLED, false)
                    CMD_SET_VOLUME_BOOST -> {
                        val enabled = args.getBoolean(ARG_ENABLED, false)
                        volumeBoostEnabled = enabled
                        applyVolumeBoost(enabled)
                    }
                }
            }
        )

        mediaLibrarySession = MediaLibrarySession.Builder(this, carFriendlyPlayer, autoCallback)
            .setSessionActivity(openAppIntent)
            .setBitmapLoader(CoilBitmapLoader(this))
            .setCustomLayout(customButtons)
            .setSessionExtras(AndroidAutoLibraryCallback.buildSessionExtras())
            .setShowPlayButtonIfPlaybackIsSuppressed(true)
            .build()
    }

    private fun seekBy(deltaMs: Long) {
        if (player.currentMediaItem == null) return
        val dur = player.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
        val target = (player.currentPosition + deltaMs).coerceIn(0L, dur)
        player.seekTo(target)
        saveCurrentPosition(isPaused = !player.isPlaying)
        pushServiceWidgetUpdate()
    }

    private fun cyclePlaybackSpeed() {
        val current = player.playbackParameters.speed
        val nextIdx = SPEED_CYCLE.indexOfFirst { it > current + 0.05f }.let { if (it < 0) 0 else it }
        val nextSpeed = SPEED_CYCLE[nextIdx]
        player.playbackParameters = PlaybackParameters(nextSpeed)
        val repo = (application as NoAgendaApp).container.repository
        serviceScope.launch {
            repo.prefs.setPlaybackSpeed(nextSpeed)
        }
    }

    private fun attachLoudnessEnhancer(audioSessionId: Int) {
        if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId <= 0) return
        runCatching {
            loudnessEnhancer?.release()
            loudnessEnhancer = LoudnessEnhancer(audioSessionId).apply {
                setTargetGain(650)
                enabled = volumeBoostEnabled
            }
        }
    }

    private fun applyVolumeBoost(enabled: Boolean) {
        runCatching {
            loudnessEnhancer?.enabled = enabled
        }
    }

    private fun startProgressSaver() {
        progressJob?.cancel()
        progressJob = serviceScope.launch {
            while (isActive && player.isPlaying) {
                saveCurrentPosition(isPaused = false)
                delay(2_000L)
            }
        }
    }

    private fun stopProgressSaver() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun saveCurrentPosition(isPaused: Boolean) {
        val code = player.currentMediaItem?.mediaId ?: return
        val pos = player.currentPosition.coerceAtLeast(0L)
        val dur = player.duration.coerceAtLeast(0L)
        val repo = (application as NoAgendaApp).container.repository
        serviceScope.launch {
            repo.savePlaybackProgress(code, pos, dur, isPaused = isPaused)
            if (isPaused) {
                pushServiceWidgetUpdate()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val res = super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_WIDGET_PLAY_PAUSE -> handleWidgetPlayPause()
            ACTION_WIDGET_SKIP_BACK -> handleWidgetSkip(forward = false)
            ACTION_WIDGET_SKIP_FORWARD -> handleWidgetSkip(forward = true)
        }
        return res
    }

    private fun handleWidgetPlayPause() {
        if (player.currentMediaItem != null) {
            if (player.isPlaying) {
                player.pause()
            } else {
                player.play()
            }
            pushServiceWidgetUpdate()
            return
        }

        serviceScope.launch {
            val app = application as NoAgendaApp
            val repo = app.container.repository
            val prefs = repo.prefs.getSnapshot()
            val targetCode = prefs.lastEpisodeCode
                ?: repo.getEpisode("1916")?.code
                ?: return@launch

            val ep = repo.ensureEpisodeDetails(targetCode).getOrNull() ?: return@launch
            val localFile = ep.localFilePath?.let { File(it) }
            val uri: Uri = when {
                ep.downloadStatus == DownloadStatus.DOWNLOADED && localFile != null && localFile.exists() -> {
                    Uri.fromFile(localFile)
                }
                !ep.audioUrl.isNullOrBlank() -> Uri.parse(ep.audioUrl)
                else -> return@launch
            }

            val savedPos = when {
                prefs.lastEpisodeCode == ep.code && prefs.lastPositionMs > 0L -> prefs.lastPositionMs
                ep.positionMs > 0L -> ep.positionMs
                else -> 0L
            }
            val elapsed = System.currentTimeMillis() - prefs.lastPausedAtMs
            val rewindMs = if (savedPos > 10_000L && elapsed > 120_000L) prefs.smartRewindSeconds * 1000L else 0L
            val resumePos = (savedPos - rewindMs).coerceAtLeast(0L)

            val metadata = MediaMetadata.Builder()
                .setTitle(ep.fullTitle)
                .setArtist("Adam Curry & John C. Dvorak")
                .setAlbumTitle("No Agenda Show")
                .setArtworkUri(Uri.parse(ep.bestArtworkUrl))
                .build()

            val mediaItem = MediaItem.Builder()
                .setMediaId(ep.code)
                .setUri(uri)
                .setMediaMetadata(metadata)
                .build()

            player.setMediaItem(mediaItem, resumePos)
            player.playbackParameters = PlaybackParameters(prefs.playbackSpeed)
            player.skipSilenceEnabled = prefs.skipSilence
            player.prepare()
            player.play()
            pushServiceWidgetUpdate()
        }
    }

    private fun handleWidgetSkip(forward: Boolean) {
        if (player.currentMediaItem == null) {
            handleWidgetPlayPause()
            return
        }
        seekBy(if (forward) skipForwardMs else -skipBackMs)
    }

    private fun pushServiceWidgetUpdate() {
        val code = player.currentMediaItem?.mediaId
        if (code.isNullOrBlank()) {
            NoAgendaWidgetUpdater.refreshFromStorage(this)
            return
        }
        val isPlayingNow = player.isPlaying
        val pos = player.currentPosition.coerceAtLeast(0L)
        val dur = player.duration.coerceAtLeast(0L)
        serviceScope.launch {
            val app = application as NoAgendaApp
            val ep = app.container.repository.getEpisode(code)
            if (ep != null) {
                val uiState = app.container.playerController.state.value
                val chapterTitle = if (uiState.currentEpisode?.code == code) uiState.currentChapter?.title else null
                val artUrl = if (uiState.currentEpisode?.code == code) uiState.activeArtworkUrl else ep.bestArtworkUrl
                NoAgendaWidgetUpdater.updateFromSnapshot(
                    this@NoAgendaPlaybackService,
                    NoAgendaWidgetUpdater.snapshotFromEpisode(
                        episode = ep,
                        isPlaying = isPlayingNow,
                        positionMs = pos,
                        durationMs = dur.takeIf { it > 0L } ?: ep.effectiveDurationMs,
                        chapterTitle = chapterTitle,
                        artworkUrl = artUrl
                    )
                )
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = mediaLibrarySession

    override fun onTaskRemoved(rootIntent: Intent?) {
        saveCurrentPosition(isPaused = !player.isPlaying)
        if (!player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        saveCurrentPosition(isPaused = true)
        stopProgressSaver()
        runCatching { loudnessEnhancer?.release() }
        loudnessEnhancer = null
        mediaLibrarySession?.run {
            player.release()
            release()
        }
        mediaLibrarySession = null
        serviceScope.cancel()
        super.onDestroy()
    }
}
