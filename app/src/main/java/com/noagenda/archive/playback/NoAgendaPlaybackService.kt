package com.noagenda.archive.playback

import android.app.PendingIntent
import android.content.Intent
import android.media.audiofx.LoudnessEnhancer
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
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
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.noagenda.archive.MainActivity
import com.noagenda.archive.NoAgendaApp
import com.noagenda.archive.data.model.Chapter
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

@OptIn(UnstableApi::class)
class NoAgendaPlaybackService : MediaSessionService() {

    companion object {
        const val CMD_SET_SKIP_SILENCE = "com.noagenda.archive.SET_SKIP_SILENCE"
        const val CMD_SET_VOLUME_BOOST = "com.noagenda.archive.SET_VOLUME_BOOST"
        const val ARG_ENABLED = "enabled"

        private val _id3Chapters = MutableStateFlow<Pair<String, List<Chapter>>?>(null)
        val id3Chapters: StateFlow<Pair<String, List<Chapter>>?> = _id3Chapters.asStateFlow()
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var player: ExoPlayer
    private var mediaSession: MediaSession? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var progressJob: Job? = null
    private var volumeBoostEnabled: Boolean = false

    override fun onCreate() {
        super.onCreate()
        val app = application as NoAgendaApp
        val repo = app.container.repository

        val okHttpFactory = OkHttpDataSource.Factory(app.container.okHttpClient)
            .setUserAgent("NoAgendaArchiveAndroid/1.0")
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
            .build()

        serviceScope.launch {
            val prefs = repo.prefs.getSnapshot()
            player.skipSilenceEnabled = prefs.skipSilence
            player.playbackParameters = PlaybackParameters(prefs.playbackSpeed)
            volumeBoostEnabled = prefs.volumeBoost
            applyVolumeBoost(prefs.volumeBoost)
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

            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                collectedId3Chapters.clear()
                id3ChapterEpisodeCode = mediaItem?.mediaId
                _id3Chapters.value = null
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

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(openAppIntent)
            .setCallback(object : MediaSession.Callback {
                override fun onConnect(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo
                ): MediaSession.ConnectionResult {
                    val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                        .buildUpon()
                        .add(SessionCommand(CMD_SET_SKIP_SILENCE, Bundle.EMPTY))
                        .add(SessionCommand(CMD_SET_VOLUME_BOOST, Bundle.EMPTY))
                        .build()
                    return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                        .setAvailableSessionCommands(sessionCommands)
                        .build()
                }

                override fun onCustomCommand(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    customCommand: SessionCommand,
                    args: Bundle
                ): ListenableFuture<SessionResult> {
                    val enabled = args.getBoolean(ARG_ENABLED, false)
                    when (customCommand.customAction) {
                        CMD_SET_SKIP_SILENCE -> player.skipSilenceEnabled = enabled
                        CMD_SET_VOLUME_BOOST -> {
                            volumeBoostEnabled = enabled
                            applyVolumeBoost(enabled)
                        }
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
            })
            .build()
    }

    private fun attachLoudnessEnhancer(audioSessionId: Int) {
        if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId <= 0) return
        runCatching {
            loudnessEnhancer?.release()
            loudnessEnhancer = LoudnessEnhancer(audioSessionId).apply {
                setTargetGain(650) // +6.5 dB vocal clarity boost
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
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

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
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        serviceScope.cancel()
        super.onDestroy()
    }
}
