package com.noagenda.archive.playback

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.noagenda.archive.NoAgendaApp
import com.noagenda.archive.data.model.DownloadStatus
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

class EpisodeDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    companion object {
        const val KEY_EPISODE_CODE = "episode_code"
    }

    override suspend fun doWork(): Result {
        val code = inputData.getString(KEY_EPISODE_CODE) ?: return Result.failure()
        val app = applicationContext as NoAgendaApp
        val repo = app.container.repository

        repo.updateDownloadState(code, DownloadStatus.DOWNLOADING, 0, null)

        val episode = repo.ensureEpisodeDetails(code).getOrNull()
        val audioUrl = episode?.audioUrl
        if (audioUrl.isNullOrBlank()) {
            repo.updateDownloadState(code, DownloadStatus.FAILED, 0, null)
            return Result.failure()
        }

        val dir = File(applicationContext.filesDir, "episodes").apply { mkdirs() }
        val safeName = code.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val tempFile = File(dir, "na_${safeName}.part")
        val finalFile = File(dir, "na_${safeName}.mp3")

        return try {
            val request = Request.Builder()
                .url(audioUrl)
                .header("User-Agent", "NoAgendaArchiveAndroid/1.0")
                .build()

            app.container.okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    repo.updateDownloadState(code, DownloadStatus.FAILED, 0, null)
                    return Result.retry()
                }
                val body = response.body ?: run {
                    repo.updateDownloadState(code, DownloadStatus.FAILED, 0, null)
                    return Result.failure()
                }
                val totalBytes = body.contentLength()
                var downloadedBytes = 0L
                var lastReportedPct = -1

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            if (isStopped) {
                                tempFile.delete()
                                repo.updateDownloadState(code, DownloadStatus.NONE, 0, null)
                                return Result.failure()
                            }
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloadedBytes += read
                            if (totalBytes > 0L) {
                                val pct = ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 99)
                                if (pct >= lastReportedPct + 2) {
                                    lastReportedPct = pct
                                    repo.updateDownloadState(code, DownloadStatus.DOWNLOADING, pct, null)
                                }
                            }
                        }
                    }
                }
            }

            if (finalFile.exists()) finalFile.delete()
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }
            repo.updateDownloadState(code, DownloadStatus.DOWNLOADED, 100, finalFile.absolutePath)
            Result.success()
        } catch (e: Exception) {
            tempFile.delete()
            repo.updateDownloadState(code, DownloadStatus.FAILED, 0, null)
            Result.failure()
        }
    }
}

class EpisodeDownloadManager(private val context: Context) {
    private val workManager = WorkManager.getInstance(context)

    fun enqueueDownload(episodeCode: String) {
        val data = Data.Builder()
            .putString(EpisodeDownloadWorker.KEY_EPISODE_CODE, episodeCode)
            .build()
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<EpisodeDownloadWorker>()
            .setInputData(data)
            .setConstraints(constraints)
            .addTag("download_$episodeCode")
            .build()
        workManager.enqueueUniqueWork(
            "na_download_$episodeCode",
            ExistingWorkPolicy.KEEP,
            request
        )
    }

    fun cancelDownload(episodeCode: String) {
        workManager.cancelUniqueWork("na_download_$episodeCode")
    }
}
