package com.noagenda.archive.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.noagenda.archive.data.model.Bookmark
import com.noagenda.archive.data.model.DownloadStatus
import com.noagenda.archive.data.model.Episode
import com.noagenda.archive.data.model.QueueItem
import kotlinx.coroutines.flow.Flow

@Dao
interface EpisodeDao {
    @Query("SELECT * FROM episodes ORDER BY numericCode DESC")
    fun observeAllNewestFirst(): Flow<List<Episode>>

    @Query("SELECT * FROM episodes ORDER BY numericCode ASC")
    fun observeAllOldestFirst(): Flow<List<Episode>>

    @Query("SELECT * FROM episodes WHERE code = :code LIMIT 1")
    fun observeByCode(code: String): Flow<Episode?>

    @Query("SELECT * FROM episodes WHERE code = :code LIMIT 1")
    suspend fun getByCode(code: String): Episode?

    @Query("SELECT COUNT(*) FROM episodes")
    suspend fun count(): Int

    @Query("SELECT DISTINCT year FROM episodes WHERE year > 0 ORDER BY year DESC")
    fun observeYears(): Flow<List<Int>>

    @Query("SELECT * FROM episodes WHERE lastPlayedAt > 0 ORDER BY lastPlayedAt DESC LIMIT 1")
    fun observeMostRecentlyPlayed(): Flow<Episode?>

    @Query("SELECT * FROM episodes WHERE lastPlayedAt > 0 ORDER BY lastPlayedAt DESC LIMIT 1")
    suspend fun getMostRecentlyPlayed(): Episode?

    @Query("SELECT * FROM episodes WHERE isPlayed = 0 AND positionMs > 10000 ORDER BY lastPlayedAt DESC")
    fun observeInProgress(): Flow<List<Episode>>

    @Query("SELECT * FROM episodes WHERE isFavorite = 1 ORDER BY numericCode DESC")
    fun observeFavorites(): Flow<List<Episode>>

    @Query("SELECT * FROM episodes WHERE downloadStatus IN (${DownloadStatus.DOWNLOADING}, ${DownloadStatus.DOWNLOADED}) ORDER BY numericCode DESC")
    fun observeDownloaded(): Flow<List<Episode>>

    @Query("SELECT * FROM episodes WHERE lastPlayedAt > 0 ORDER BY lastPlayedAt DESC LIMIT 40")
    fun observeRecentlyPlayed(): Flow<List<Episode>>

    @Query("SELECT * FROM episodes WHERE numericCode > :currentNumeric ORDER BY numericCode ASC LIMIT 1")
    suspend fun getNextChronological(currentNumeric: Double): Episode?

    @Query("SELECT * FROM episodes WHERE numericCode < :currentNumeric ORDER BY numericCode DESC LIMIT 1")
    suspend fun getPreviousChronological(currentNumeric: Double): Episode?

    // Android Auto MediaLibraryService browse tree & voice search queries
    @Query("SELECT * FROM episodes ORDER BY numericCode DESC LIMIT :limit")
    suspend fun getLatestEpisodes(limit: Int = 50): List<Episode>

    @Query("SELECT DISTINCT year FROM episodes WHERE year > 0 ORDER BY year DESC")
    suspend fun getDistinctYears(): List<Int>

    @Query("SELECT * FROM episodes WHERE year = :year ORDER BY numericCode DESC")
    suspend fun getEpisodesByYear(year: Int): List<Episode>

    @Query("SELECT * FROM episodes WHERE downloadStatus = ${DownloadStatus.DOWNLOADED} ORDER BY numericCode DESC")
    suspend fun getDownloadedEpisodesList(): List<Episode>

    @Query("SELECT * FROM episodes WHERE lastPlayedAt > 0 ORDER BY lastPlayedAt DESC LIMIT :limit")
    suspend fun getRecentlyPlayedList(limit: Int = 25): List<Episode>

    @Query("SELECT * FROM episodes WHERE isFavorite = 1 ORDER BY numericCode DESC")
    suspend fun getFavoritesList(): List<Episode>

    @Query(
        """
        SELECT * FROM episodes
        WHERE code LIKE '%' || :query || '%'
           OR title LIKE '%' || :query || '%'
           OR fullTitle LIKE '%' || :query || '%'
           OR dateDisplay LIKE '%' || :query || '%'
        ORDER BY numericCode DESC
        LIMIT :limit
        """
    )
    suspend fun searchLocal(query: String, limit: Int = 30): List<Episode>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(episodes: List<Episode>)

    @Query(
        """
        UPDATE episodes SET
            title = :title,
            fullTitle = :fullTitle,
            dateDisplay = :dateDisplay,
            year = CASE WHEN :year > 0 THEN :year ELSE year END,
            coverThumbUrl = :coverThumbUrl
        WHERE code = :code
        """
    )
    suspend fun updateArchiveMetadata(
        code: String,
        title: String,
        fullTitle: String,
        dateDisplay: String,
        year: Int,
        coverThumbUrl: String
    )

    @Transaction
    suspend fun upsertArchiveList(episodes: List<Episode>) {
        insertIgnore(episodes)
        for (ep in episodes) {
            updateArchiveMetadata(
                code = ep.code,
                title = ep.title,
                fullTitle = ep.fullTitle,
                dateDisplay = ep.dateDisplay,
                year = ep.year,
                coverThumbUrl = ep.coverThumbUrl
            )
        }
    }

    @Query(
        """
        UPDATE episodes SET
            audioUrl = COALESCE(:audioUrl, audioUrl),
            coverLargeUrl = COALESCE(:coverLargeUrl, coverLargeUrl),
            durationSeconds = CASE WHEN :durationSeconds > 0 THEN :durationSeconds ELSE durationSeconds END,
            publishedDateIso = COALESCE(:publishedDateIso, publishedDateIso),
            shownotesUrl = COALESCE(:shownotesUrl, shownotesUrl),
            shownotesPageUrl = COALESCE(:shownotesPageUrl, shownotesPageUrl),
            chaptersUrl = COALESCE(:chaptersUrl, chaptersUrl),
            transcriptUrl = COALESCE(:transcriptUrl, transcriptUrl),
            peopleJson = COALESCE(:peopleJson, peopleJson),
            valueSplitsJson = COALESCE(:valueSplitsJson, valueSplitsJson),
            fundingUrl = COALESCE(:fundingUrl, fundingUrl),
            creditsSummary = COALESCE(:creditsSummary, creditsSummary),
            detailLoaded = CASE WHEN :markDetailLoaded = 1 THEN 1 ELSE detailLoaded END
        WHERE code = :code
        """
    )
    suspend fun updateEnrichment(
        code: String,
        audioUrl: String?,
        coverLargeUrl: String?,
        durationSeconds: Int,
        publishedDateIso: String?,
        shownotesUrl: String?,
        shownotesPageUrl: String?,
        chaptersUrl: String?,
        transcriptUrl: String?,
        peopleJson: String?,
        valueSplitsJson: String?,
        fundingUrl: String?,
        creditsSummary: String?,
        markDetailLoaded: Int
    )

    @Query(
        """
        UPDATE episodes SET
            positionMs = :positionMs,
            durationMs = CASE WHEN :durationMs > 0 THEN :durationMs ELSE durationMs END,
            lastPlayedAt = :lastPlayedAt,
            isPlayed = CASE WHEN :isPlayed = 1 THEN 1 ELSE isPlayed END
        WHERE code = :code
        """
    )
    suspend fun updatePlaybackProgress(
        code: String,
        positionMs: Long,
        durationMs: Long,
        lastPlayedAt: Long,
        isPlayed: Int
    )

    @Query("UPDATE episodes SET isPlayed = :played, positionMs = CASE WHEN :played = 1 THEN 0 ELSE positionMs END WHERE code = :code")
    suspend fun setPlayed(code: String, played: Boolean)

    @Query("UPDATE episodes SET isFavorite = :favorite WHERE code = :code")
    suspend fun setFavorite(code: String, favorite: Boolean)

    @Query(
        """
        UPDATE episodes SET
            downloadStatus = :status,
            downloadProgress = :progress,
            localFilePath = :localFilePath
        WHERE code = :code
        """
    )
    suspend fun updateDownloadState(
        code: String,
        status: Int,
        progress: Int,
        localFilePath: String?
    )
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<Bookmark>>

    @Query("SELECT * FROM bookmarks WHERE episodeCode = :episodeCode ORDER BY positionMs ASC")
    fun observeForEpisode(episodeCode: String): Flow<List<Bookmark>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(bookmark: Bookmark): Long

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface QueueDao {
    @Query(
        """
        SELECT e.* FROM episodes e
        INNER JOIN queue_items q ON e.code = q.episodeCode
        ORDER BY q.sortOrder ASC, q.addedAt ASC
        """
    )
    fun observeQueueEpisodes(): Flow<List<Episode>>

    @Query("SELECT * FROM queue_items ORDER BY sortOrder ASC, addedAt ASC")
    suspend fun getAllQueueItems(): List<QueueItem>

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM queue_items")
    suspend fun getMaxOrder(): Int

    @Query("SELECT COALESCE(MIN(sortOrder), 0) FROM queue_items")
    suspend fun getMinOrder(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: QueueItem)

    @Query("DELETE FROM queue_items WHERE episodeCode = :episodeCode")
    suspend fun remove(episodeCode: String)

    @Query("DELETE FROM queue_items")
    suspend fun clear()
}
