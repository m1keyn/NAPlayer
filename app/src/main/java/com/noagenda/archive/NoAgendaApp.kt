package com.noagenda.archive

import android.app.Application
import android.content.Context
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.noagenda.archive.data.NoAgendaRepository
import com.noagenda.archive.data.local.NoAgendaDatabase
import com.noagenda.archive.data.prefs.UserPreferencesRepository
import com.noagenda.archive.data.remote.AdamCurryMcpClient
import com.noagenda.archive.data.remote.BingItClient
import com.noagenda.archive.playback.EpisodeDownloadManager
import com.noagenda.archive.playback.PlayerController
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {
    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    val database: NoAgendaDatabase = NoAgendaDatabase.getInstance(context)
    val prefs: UserPreferencesRepository = UserPreferencesRepository(context)
    val bingItClient: BingItClient = BingItClient(okHttpClient)
    val mcpClient: AdamCurryMcpClient = AdamCurryMcpClient(okHttpClient)

    val repository: NoAgendaRepository = NoAgendaRepository(
        db = database,
        prefs = prefs,
        okHttpClient = okHttpClient,
        bingItClient = bingItClient,
        mcpClient = mcpClient
    )

    val downloadManager: EpisodeDownloadManager = EpisodeDownloadManager(context)
    val playerController: PlayerController = PlayerController(context, repository)
}

class NoAgendaApp : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(applicationContext)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient(container.okHttpClient)
            .crossfade(true)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("artwork_cache"))
                    .maxSizeBytes(128L * 1024L * 1024L)
                    .build()
            }
            .build()
    }
}
