package com.noagenda.archive.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.util.SizeF
import android.widget.RemoteViews
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.noagenda.archive.MainActivity
import com.noagenda.archive.NoAgendaApp
import com.noagenda.archive.R
import com.noagenda.archive.data.model.Episode
import com.noagenda.archive.util.TimeFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

data class WidgetSnapshot(
    val episodeCode: String? = null,
    val title: String = "Tap to browse 1,917 episodes",
    val subtitle: String = "In The Morning!",
    val artworkUrl: String? = null,
    val shownotesUrl: String = "http://archive.noagendanotes.com",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isPlaying: Boolean = false
)

object NoAgendaWidgetUpdater {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var cachedArtUrl: String? = null

    @Volatile
    private var cachedArtBitmap: Bitmap? = null

    fun updateFromSnapshot(context: Context, snapshot: WidgetSnapshot) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        val ids = manager.getAppWidgetIds(ComponentName(appContext, NoAgendaWidgetProvider::class.java))
        if (ids.isEmpty()) return

        scope.launch {
            val artBitmap = loadRoundedArtwork(appContext, snapshot.artworkUrl)
            pushToWidgetIds(appContext, manager, ids, snapshot, artBitmap)
        }
    }

    fun refreshFromStorage(context: Context, specificIds: IntArray? = null) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        val ids = specificIds ?: manager.getAppWidgetIds(
            ComponentName(appContext, NoAgendaWidgetProvider::class.java)
        )
        if (ids.isEmpty()) return

        scope.launch {
            val app = appContext as? NoAgendaApp
            val snapshot = if (app != null) {
                val playerState = app.container.playerController.state.value
                val liveEp = playerState.currentEpisode
                if (liveEp != null) {
                    snapshotFromEpisode(
                        episode = liveEp,
                        isPlaying = playerState.isPlaying,
                        positionMs = playerState.positionMs,
                        durationMs = playerState.durationMs.takeIf { it > 0L } ?: liveEp.effectiveDurationMs,
                        chapterTitle = playerState.currentChapter?.title,
                        artworkUrl = playerState.activeArtworkUrl
                    )
                } else {
                    val repo = app.container.repository
                    val prefs = repo.prefs.getSnapshot()
                    val ep = prefs.lastEpisodeCode?.let { repo.getEpisode(it) }
                        ?: repo.getEpisode("1916")
                    if (ep != null) {
                        val pos = if (prefs.lastEpisodeCode == ep.code && prefs.lastPositionMs > 0L) {
                            prefs.lastPositionMs
                        } else ep.positionMs
                        snapshotFromEpisode(
                            episode = ep,
                            isPlaying = false,
                            positionMs = pos,
                            durationMs = ep.effectiveDurationMs,
                            chapterTitle = null,
                            artworkUrl = ep.bestArtworkUrl
                        )
                    } else {
                        WidgetSnapshot()
                    }
                }
            } else {
                WidgetSnapshot()
            }

            val artBitmap = loadRoundedArtwork(appContext, snapshot.artworkUrl)
            pushToWidgetIds(appContext, manager, ids, snapshot, artBitmap)
        }
    }

    private fun pushToWidgetIds(
        context: Context,
        manager: AppWidgetManager,
        ids: IntArray,
        snapshot: WidgetSnapshot,
        artworkBitmap: Bitmap?
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val compactViews = buildCompactRemoteViews(context, snapshot, artworkBitmap)
            val expandedViews = buildExpandedRemoteViews(context, snapshot, artworkBitmap)
            val responsiveViews = RemoteViews(
                mapOf(
                    SizeF(180f, 40f) to compactViews,
                    SizeF(250f, 100f) to expandedViews
                )
            )
            manager.updateAppWidget(ids, responsiveViews)
        } else {
            for (id in ids) {
                val options = manager.getAppWidgetOptions(id)
                val minHeightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 60)
                val views = if (minHeightDp < 95) {
                    buildCompactRemoteViews(context, snapshot, artworkBitmap)
                } else {
                    buildExpandedRemoteViews(context, snapshot, artworkBitmap)
                }
                manager.updateAppWidget(id, views)
            }
        }
    }

    fun snapshotFromEpisode(
        episode: Episode,
        isPlaying: Boolean,
        positionMs: Long,
        durationMs: Long,
        chapterTitle: String?,
        artworkUrl: String?
    ): WidgetSnapshot {
        return WidgetSnapshot(
            episodeCode = episode.code,
            title = episode.title,
            subtitle = chapterTitle?.takeIf { it.isNotBlank() } ?: episode.dateDisplay.ifBlank { "No Agenda Show" },
            artworkUrl = artworkUrl ?: episode.bestArtworkUrl,
            shownotesUrl = episode.fallbackShownotesUrl,
            positionMs = positionMs.coerceAtLeast(0L),
            durationMs = durationMs.coerceAtLeast(0L),
            isPlaying = isPlaying
        )
    }

    private suspend fun loadRoundedArtwork(context: Context, url: String?): Bitmap? {
        if (url.isNullOrBlank()) return null
        if (url == cachedArtUrl && cachedArtBitmap != null && cachedArtBitmap?.isRecycled == false) {
            return cachedArtBitmap
        }
        val req = ImageRequest.Builder(context)
            .data(url)
            .size(168, 168)
            .allowHardware(false)
            .build()
        val result = runCatching { context.imageLoader.execute(req) }.getOrNull()
        val raw = (result as? SuccessResult)?.drawable?.toBitmap(168, 168, Bitmap.Config.ARGB_8888)
            ?: return null
        val rounded = roundCorners(raw, 24f)
        cachedArtUrl = url
        cachedArtBitmap = rounded
        return rounded
    }

    private fun roundCorners(source: Bitmap, radiusPx: Float): Bitmap {
        val output = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = Rect(0, 0, source.width, source.height)
        val rectF = RectF(rect)
        canvas.drawARGB(0, 0, 0, 0)
        paint.color = Color.WHITE
        canvas.drawRoundRect(rectF, radiusPx, radiusPx, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(source, rect, rect, paint)
        return output
    }

    private fun buildCompactRemoteViews(
        context: Context,
        snapshot: WidgetSnapshot,
        artworkBitmap: Bitmap?
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_no_agenda_player_compact)

        val compactTitle = if (snapshot.episodeCode != null) {
            "#${snapshot.episodeCode}: ${snapshot.title}"
        } else {
            snapshot.title
        }
        views.setTextViewText(R.id.widget_title, compactTitle)

        val compactMeta = when {
            snapshot.durationMs > 0L -> "${TimeFormat.formatMillis(snapshot.positionMs)} / ${TimeFormat.formatMillis(snapshot.durationMs)}"
            snapshot.positionMs > 0L -> TimeFormat.formatMillis(snapshot.positionMs)
            else -> snapshot.subtitle
        }
        views.setTextViewText(R.id.widget_time, compactMeta)
        views.setTextColor(
            R.id.widget_time,
            if (snapshot.isPlaying) Color.parseColor("#FF51D4A3") else Color.parseColor("#FF9FB0C2")
        )

        bindCommonViews(context, views, snapshot, artworkBitmap)
        return views
    }

    private fun buildExpandedRemoteViews(
        context: Context,
        snapshot: WidgetSnapshot,
        artworkBitmap: Bitmap?
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_no_agenda_player)

        val statusText = when {
            snapshot.episodeCode == null -> "NO AGENDA ARCHIVE"
            snapshot.isPlaying -> "NOW PLAYING • #${snapshot.episodeCode}"
            snapshot.positionMs > 10_000L -> "RESUME • #${snapshot.episodeCode}"
            else -> "EPISODE #${snapshot.episodeCode}"
        }
        views.setTextViewText(R.id.widget_status_label, statusText)
        views.setTextColor(
            R.id.widget_status_label,
            if (snapshot.isPlaying) Color.parseColor("#FF51D4A3") else Color.parseColor("#FF6CB4E0")
        )
        views.setTextViewText(R.id.widget_title, snapshot.title)
        views.setTextViewText(R.id.widget_subtitle, snapshot.subtitle)

        val timeText = if (snapshot.durationMs > 0L) {
            "${TimeFormat.formatMillis(snapshot.positionMs)} / ${TimeFormat.formatMillis(snapshot.durationMs)}"
        } else if (snapshot.positionMs > 0L) {
            TimeFormat.formatMillis(snapshot.positionMs)
        } else {
            "Ready"
        }
        views.setTextViewText(R.id.widget_time, timeText)

        bindCommonViews(context, views, snapshot, artworkBitmap)

        // Direct Show Notes Website button (present in expanded 2-row layout)
        val notesIntent = Intent(Intent.ACTION_VIEW, Uri.parse(snapshot.shownotesUrl)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val notesPi = PendingIntent.getActivity(
            context,
            104,
            notesIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_btn_shownotes, notesPi)

        return views
    }

    private fun bindCommonViews(
        context: Context,
        views: RemoteViews,
        snapshot: WidgetSnapshot,
        artworkBitmap: Bitmap?
    ) {
        val progress = if (snapshot.durationMs > 0L) {
            ((snapshot.positionMs * 1000L) / snapshot.durationMs).toInt().coerceIn(0, 1000)
        } else 0
        views.setProgressBar(R.id.widget_progress, 1000, progress, false)

        if (artworkBitmap != null) {
            views.setImageViewBitmap(R.id.widget_artwork, artworkBitmap)
        } else {
            views.setImageViewResource(R.id.widget_artwork, R.mipmap.ic_launcher)
        }

        views.setImageViewResource(
            R.id.widget_btn_play_pause,
            if (snapshot.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
        )

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_PLAYER, snapshot.episodeCode != null)
        }
        val openAppPi = PendingIntent.getActivity(
            context,
            100,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_root, openAppPi)
        views.setOnClickPendingIntent(R.id.widget_artwork, openAppPi)
        views.setOnClickPendingIntent(R.id.widget_text_container, openAppPi)

        views.setOnClickPendingIntent(
            R.id.widget_btn_play_pause,
            broadcastActionPendingIntent(context, NoAgendaWidgetProvider.ACTION_PLAY_PAUSE, 101)
        )
        views.setOnClickPendingIntent(
            R.id.widget_btn_skip_back,
            broadcastActionPendingIntent(context, NoAgendaWidgetProvider.ACTION_SKIP_BACK, 102)
        )
        views.setOnClickPendingIntent(
            R.id.widget_btn_skip_forward,
            broadcastActionPendingIntent(context, NoAgendaWidgetProvider.ACTION_SKIP_FORWARD, 103)
        )
    }

    private fun broadcastActionPendingIntent(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, NoAgendaWidgetProvider::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
