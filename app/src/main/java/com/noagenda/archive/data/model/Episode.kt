package com.noagenda.archive.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

object DownloadStatus {
    const val NONE = 0
    const val DOWNLOADING = 1
    const val DOWNLOADED = 2
    const val FAILED = 3
}

@Entity(
    tableName = "episodes",
    indices = [
        Index(value = ["numericCode"]),
        Index(value = ["year"]),
        Index(value = ["lastPlayedAt"]),
        Index(value = ["downloadStatus"])
    ]
)
data class Episode(
    @PrimaryKey val code: String,
    val numericCode: Double,
    val title: String,
    val fullTitle: String,
    val dateDisplay: String,
    val publishedDateIso: String? = null,
    val year: Int = 0,
    val episodePageUrl: String,
    val audioUrl: String? = null,
    val coverThumbUrl: String,
    val coverLargeUrl: String? = null,
    val durationSeconds: Int = 0,
    val shownotesUrl: String? = null,
    val shownotesPageUrl: String? = null,
    val chaptersUrl: String? = null,
    val transcriptUrl: String? = null,
    val peopleJson: String? = null,
    val valueSplitsJson: String? = null,
    val fundingUrl: String? = null,
    val creditsSummary: String? = null,
    val detailLoaded: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isPlayed: Boolean = false,
    val isFavorite: Boolean = false,
    val lastPlayedAt: Long = 0L,
    val downloadStatus: Int = DownloadStatus.NONE,
    val downloadProgress: Int = 0,
    val localFilePath: String? = null
) {
    val effectiveDurationMs: Long
        get() = when {
            durationMs > 0L -> durationMs
            durationSeconds > 0 -> durationSeconds * 1000L
            else -> 0L
        }

    val progressFraction: Float
        get() {
            val dur = effectiveDurationMs
            if (dur <= 0L || positionMs <= 0L) return 0f
            return (positionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
        }

    val isInProgress: Boolean
        get() = !isPlayed && positionMs > 10_000L

    val bestArtworkUrl: String
        get() = coverLargeUrl?.takeIf { it.isNotBlank() } ?: coverThumbUrl

    val fallbackShownotesUrl: String
        get() = shownotesUrl?.takeIf { it.isNotBlank() }
            ?: if (numericCode >= 620.0) "http://$code.noagendanotes.com" else "http://archive.noagendanotes.com"
}
