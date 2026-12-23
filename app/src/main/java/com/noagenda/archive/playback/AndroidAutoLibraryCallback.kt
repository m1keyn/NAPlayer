package com.noagenda.archive.playback

import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaConstants
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.MediaItemsWithStartPosition
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.noagenda.archive.R
import com.noagenda.archive.data.NoAgendaRepository
import com.noagenda.archive.data.model.DownloadStatus
import com.noagenda.archive.data.model.Episode
import com.noagenda.archive.util.TimeFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.guava.future
import java.io.File

/**
 * Full Android Auto & MediaBrowserService browse tree, custom transport buttons,
 * playback resumption, voice search, and auto-resume callback for Media3's MediaLibrarySession.
 */
@OptIn(UnstableApi::class)
class AndroidAutoLibraryCallback(
    private val scope: CoroutineScope,
    private val repository: NoAgendaRepository,
    private val customLayoutButtons: List<CommandButton>,
    private val onCustomCommandAction: (action: String, args: Bundle) -> Unit
) : MediaLibrarySession.Callback {

    companion object {
        const val ROOT_ID = "na_root"
        const val RECENT_ROOT_ID = "na_recent_root"
        const val CAT_CONTINUE = "na_continue"
        const val CAT_QUEUE = "na_queue"
        const val CAT_DOWNLOADS = "na_downloads"
        const val CAT_LATEST = "na_latest"
        const val CAT_YEARS = "na_years"
        const val CAT_FAVORITES = "na_favorites"
        const val YEAR_PREFIX = "na_year_"

        fun buildCarCustomLayout(): List<CommandButton> {
            val skipBackBtn = CommandButton.Builder(CommandButton.ICON_SKIP_BACK_15)
                .setDisplayName("Skip Back")
                .setIconResId(R.drawable.ic_widget_replay)
                .setSessionCommand(SessionCommand(NoAgendaPlaybackService.CMD_SKIP_BACK, Bundle.EMPTY))
                .build()
            val skipForwardBtn = CommandButton.Builder(CommandButton.ICON_SKIP_FORWARD_30)
                .setDisplayName("Skip Forward")
                .setIconResId(R.drawable.ic_widget_forward)
                .setSessionCommand(SessionCommand(NoAgendaPlaybackService.CMD_SKIP_FORWARD, Bundle.EMPTY))
                .build()
            val speedBtn = CommandButton.Builder(CommandButton.ICON_PLAYBACK_SPEED)
                .setDisplayName("Speed")
                .setSessionCommand(SessionCommand(NoAgendaPlaybackService.CMD_CYCLE_SPEED, Bundle.EMPTY))
                .build()
            return listOf(skipBackBtn, skipForwardBtn, speedBtn)
        }

        fun buildSessionExtras(): Bundle = Bundle().apply {
            putBoolean(MediaConstants.EXTRAS_KEY_SLOT_RESERVATION_SEEK_TO_PREV, true)
            putBoolean(MediaConstants.EXTRAS_KEY_SLOT_RESERVATION_SEEK_TO_NEXT, true)
            putInt(
                MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE,
                MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM
            )
            putInt(
                MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE,
                MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM
            )
        }
    }

    override fun onConnect(
        session: MediaSession,
        controller: MediaSession.ControllerInfo
    ): MediaSession.ConnectionResult {
        val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
            .buildUpon()
            .add(SessionCommand(NoAgendaPlaybackService.CMD_SKIP_BACK, Bundle.EMPTY))
            .add(SessionCommand(NoAgendaPlaybackService.CMD_SKIP_FORWARD, Bundle.EMPTY))
            .add(SessionCommand(NoAgendaPlaybackService.CMD_CYCLE_SPEED, Bundle.EMPTY))
            .add(SessionCommand(NoAgendaPlaybackService.CMD_SET_SKIP_SILENCE, Bundle.EMPTY))
            .add(SessionCommand(NoAgendaPlaybackService.CMD_SET_VOLUME_BOOST, Bundle.EMPTY))
            .build()

        val playerCommands = MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS
            .buildUpon()
            .add(Player.COMMAND_PLAY_PAUSE)
            .add(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
            .add(Player.COMMAND_SEEK_BACK)
            .add(Player.COMMAND_SEEK_FORWARD)
            .add(Player.COMMAND_SEEK_TO_PREVIOUS)
            .add(Player.COMMAND_SEEK_TO_NEXT)
            .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
            .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
            .add(Player.COMMAND_SET_SPEED_AND_PITCH)
            .build()

        return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
            .setAvailableSessionCommands(sessionCommands)
            .setAvailablePlayerCommands(playerCommands)
            .setCustomLayout(customLayoutButtons)
            .setSessionExtras(buildSessionExtras())
            .build()
    }

    override fun onCustomCommand(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
        customCommand: SessionCommand,
        args: Bundle
    ): ListenableFuture<SessionResult> {
        onCustomCommandAction(customCommand.customAction, args)
        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
    }

    override fun onGetLibraryRoot(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        params: LibraryParams?
    ): ListenableFuture<LibraryResult<MediaItem>> {
        val rootExtras = buildSessionExtras()
        val isRecent = params?.isRecent == true
        val rootId = if (isRecent) RECENT_ROOT_ID else ROOT_ID

        val rootItem = MediaItem.Builder()
            .setMediaId(rootId)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(if (isRecent) "Continue Listening" else "No Agenda Archive")
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                    .setExtras(rootExtras)
                    .build()
            )
            .build()

        return Futures.immediateFuture(
            LibraryResult.ofItem(
                rootItem,
                LibraryParams.Builder()
                    .setRecent(isRecent)
                    .setExtras(rootExtras)
                    .build()
            )
        )
    }

    override fun onGetChildren(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        parentId: String,
        page: Int,
        pageSize: Int,
        params: LibraryParams?
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
        if (repository.getEpisodeCount() == 0) {
            repository.syncArchive()
        }

        val items: List<MediaItem> = when {
            parentId == RECENT_ROOT_ID -> {
                val prefs = repository.prefs.getSnapshot()
                val ep = prefs.lastEpisodeCode?.let { repository.getEpisode(it) }
                    ?: repository.getRecentlyPlayedForAuto(1).firstOrNull()
                    ?: repository.getLatestForAuto(1).firstOrNull()
                if (ep != null) listOf(episodeToMediaItem(ep)) else emptyList()
            }
            parentId == ROOT_ID -> listOf(
                browsableFolder(CAT_CONTINUE, "Continue Listening", "Resume recent & in-progress shows"),
                browsableFolder(CAT_LATEST, "Latest Episodes", "Newest No Agenda archive shows"),
                browsableFolder(CAT_DOWNLOADS, "Downloads", "Offline episodes ready for driving"),
                browsableFolder(CAT_QUEUE, "Up Next Queue", "Your queued episodes"),
                browsableFolder(CAT_YEARS, "Browse by Year", "Complete 2007–2026 archive"),
                browsableFolder(CAT_FAVORITES, "Favorites", "Starred classic episodes")
            )
            parentId == CAT_CONTINUE -> {
                val recent = repository.getRecentlyPlayedForAuto(15)
                if (recent.isNotEmpty()) recent.map { episodeToMediaItem(it) }
                else repository.getLatestForAuto(10).map { episodeToMediaItem(it) }
            }
            parentId == CAT_LATEST -> repository.getLatestForAuto(25).map { episodeToMediaItem(it) }
            parentId == CAT_DOWNLOADS -> repository.getDownloadsForAuto().map { episodeToMediaItem(it) }
            parentId == CAT_QUEUE -> repository.getQueueForAuto().map { episodeToMediaItem(it) }
            parentId == CAT_FAVORITES -> repository.getFavoritesForAuto().map { episodeToMediaItem(it) }
            parentId == CAT_YEARS -> repository.getYearsForAuto().map { year ->
                browsableFolder("$YEAR_PREFIX$year", year.toString(), "All episodes from $year")
            }
            parentId.startsWith(YEAR_PREFIX) -> {
                val year = parentId.removePrefix(YEAR_PREFIX).toIntOrNull()
                if (year != null) {
                    repository.getEpisodesByYearForAuto(year).map { episodeToMediaItem(it) }
                } else emptyList()
            }
            else -> emptyList()
        }

        val paged = if (pageSize > 0 && page >= 0 && items.size > pageSize) {
            val from = (page * pageSize).coerceAtMost(items.size)
            val to = (from + pageSize).coerceAtMost(items.size)
            items.subList(from, to)
        } else items

        LibraryResult.ofItemList(ImmutableList.copyOf(paged), params)
    }

    override fun onGetItem(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        mediaId: String
    ): ListenableFuture<LibraryResult<MediaItem>> = scope.future {
        val ep = repository.getEpisode(mediaId)
            ?: return@future LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE)
        LibraryResult.ofItem(episodeToMediaItem(ep), null)
    }

    override fun onSearch(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        query: String,
        params: LibraryParams?
    ): ListenableFuture<LibraryResult<Void>> = scope.future {
        val matches = repository.searchLocalForAuto(query, 20)
        session.notifySearchResultChanged(browser, query, matches.size, params)
        LibraryResult.ofVoid()
    }

    override fun onGetSearchResult(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        query: String,
        page: Int,
        pageSize: Int,
        params: LibraryParams?
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
        val matches = repository.searchLocalForAuto(query, 20).map { episodeToMediaItem(it) }
        LibraryResult.ofItemList(ImmutableList.copyOf(matches), params)
    }

    /**
     * Enables Android Auto & System Media Resumption when starting the car or pressing play on Bluetooth!
     */
    override fun onPlaybackResumption(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo
    ): ListenableFuture<MediaItemsWithStartPosition> = scope.future {
        val prefs = repository.prefs.getSnapshot()
        val code = prefs.lastEpisodeCode
            ?: repository.getRecentlyPlayedForAuto(1).firstOrNull()?.code
            ?: repository.getLatestForAuto(1).firstOrNull()?.code
            ?: "1916"
        val resolved = resolveEpisodeMediaItem(code)
            ?: return@future MediaItemsWithStartPosition(emptyList(), 0, 0L)
        val (item, ep) = resolved
        val savedPos = when {
            prefs.lastEpisodeCode == ep.code && prefs.lastPositionMs > 0L -> prefs.lastPositionMs
            ep.positionMs > 0L -> ep.positionMs
            else -> 0L
        }
        val elapsed = System.currentTimeMillis() - prefs.lastPausedAtMs
        val rewind = if (savedPos > 10_000L && elapsed > 120_000L) prefs.smartRewindSeconds * 1000L else 0L
        MediaItemsWithStartPosition(listOf(item), 0, (savedPos - rewind).coerceAtLeast(0L))
    }

    /**
     * Resolves lazy episode audio URLs AND restores exact saved playback position
     * whenever Android Auto or Google Assistant taps/requests an episode!
     */
    override fun onSetMediaItems(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaItems: MutableList<MediaItem>,
        startIndex: Int,
        startPositionMs: Long
    ): ListenableFuture<MediaItemsWithStartPosition> = scope.future {
        val resolved = mutableListOf<MediaItem>()
        var effectiveStartPos = startPositionMs
        val prefs = repository.prefs.getSnapshot()

        for ((idx, item) in mediaItems.withIndex()) {
            if (item.localConfiguration?.uri != null) {
                resolved.add(item)
                continue
            }

            val code = item.mediaId.takeIf { it.isNotBlank() }
                ?: item.requestMetadata.searchQuery?.let { q ->
                    Regex("""\b(\d+(?:\.\d+)?)\b""").find(q)?.groupValues?.getOrNull(1)
                        ?: repository.searchLocalForAuto(q, 1).firstOrNull()?.code
                }
                ?: prefs.lastEpisodeCode
                ?: "1916"

            val pair = resolveEpisodeMediaItem(code) ?: continue
            val (playableItem, ep) = pair

            if (idx == startIndex.coerceAtLeast(0) && effectiveStartPos <= 0L && prefs.rememberPosition && !ep.isPlayed && ep.positionMs > 0L) {
                val elapsed = System.currentTimeMillis() - prefs.lastPausedAtMs
                val rewind = if (ep.positionMs > 10_000L && elapsed > 120_000L) prefs.smartRewindSeconds * 1000L else 0L
                effectiveStartPos = (ep.positionMs - rewind).coerceAtLeast(0L)
            }

            resolved.add(playableItem)
        }

        val safeIndex = startIndex.coerceIn(0, (resolved.size - 1).coerceAtLeast(0))
        MediaItemsWithStartPosition(resolved, safeIndex, effectiveStartPos.coerceAtLeast(0L))
    }

    override fun onAddMediaItems(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaItems: MutableList<MediaItem>
    ): ListenableFuture<MutableList<MediaItem>> = scope.future {
        val out = mutableListOf<MediaItem>()
        for (item in mediaItems) {
            if (item.localConfiguration?.uri != null) {
                out.add(item)
                continue
            }
            val code = item.mediaId.takeIf { it.isNotBlank() } ?: continue
            val pair = resolveEpisodeMediaItem(code) ?: continue
            out.add(pair.first)
        }
        out
    }

    private suspend fun resolveEpisodeMediaItem(code: String): Pair<MediaItem, Episode>? {
        val ep = repository.ensureEpisodeDetails(code).getOrNull() ?: return null
        val localFile = ep.localFilePath?.let { File(it) }
        val uri = when {
            ep.downloadStatus == DownloadStatus.DOWNLOADED && localFile != null && localFile.exists() -> {
                Uri.fromFile(localFile)
            }
            !ep.audioUrl.isNullOrBlank() -> Uri.parse(ep.audioUrl)
            else -> return null
        }
        val item = MediaItem.Builder()
            .setMediaId(ep.code)
            .setUri(uri)
            .setMediaMetadata(buildEpisodeMetadata(ep))
            .build()
        return item to ep
    }

    private fun browsableFolder(id: String, title: String, subtitle: String): MediaItem {
        return MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setSubtitle(subtitle)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_PODCASTS)
                    .build()
            )
            .build()
    }

    private fun episodeToMediaItem(ep: Episode): MediaItem {
        return MediaItem.Builder()
            .setMediaId(ep.code)
            .setMediaMetadata(buildEpisodeMetadata(ep))
            .build()
    }

    private fun buildEpisodeMetadata(ep: Episode): MediaMetadata {
        val extras = Bundle().apply {
            val status = when {
                ep.isPlayed -> MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_FULLY_PLAYED
                ep.positionMs > 10_000L -> MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_PARTIALLY_PLAYED
                else -> MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_NOT_PLAYED
            }
            putInt(MediaConstants.EXTRAS_KEY_COMPLETION_STATUS, status)
            if (ep.progressFraction > 0f && !ep.isPlayed) {
                putDouble(MediaConstants.EXTRAS_KEY_COMPLETION_PERCENTAGE, ep.progressFraction.toDouble())
            }
            val dlStatus = when (ep.downloadStatus) {
                DownloadStatus.DOWNLOADED -> MediaConstants.EXTRAS_VALUE_STATUS_DOWNLOADED
                DownloadStatus.DOWNLOADING -> MediaConstants.EXTRAS_VALUE_STATUS_DOWNLOADING
                else -> MediaConstants.EXTRAS_VALUE_STATUS_NOT_DOWNLOADED
            }
            putLong(MediaConstants.EXTRAS_KEY_DOWNLOAD_STATUS, dlStatus)
        }
        val subtitle = buildString {
            append(ep.dateDisplay)
            if (ep.positionMs > 10_000L && !ep.isPlayed) {
                append(" • Resume ${TimeFormat.formatMillis(ep.positionMs)}")
            } else if (ep.durationSeconds > 0) {
                append(" • ${TimeFormat.formatDurationHuman(ep.durationSeconds)}")
            }
        }
        return MediaMetadata.Builder()
            .setTitle(ep.fullTitle)
            .setDisplayTitle(ep.fullTitle)
            .setSubtitle(subtitle)
            .setArtist("Adam Curry & John C. Dvorak")
            .setAlbumTitle("No Agenda Show")
            .setArtworkUri(Uri.parse(ep.bestArtworkUrl))
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE)
            .setExtras(extras)
            .build()
    }
}
