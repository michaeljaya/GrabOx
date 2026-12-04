package com.grabox.downloader

import android.app.Application
import com.grabox.downloader.data.DownloadHistoryStore
import com.grabox.downloader.data.YoutubeDlMediaEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class GrabOxApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val mediaEngine: YoutubeDlMediaEngine by lazy {
        YoutubeDlMediaEngine(applicationContext)
    }

    val historyStore: DownloadHistoryStore by lazy {
        DownloadHistoryStore(applicationContext)
    }

    override fun onCreate() {
        super.onCreate()
        // Pre-initialize local yt-dlp & FFmpeg binaries during cold startup
        appScope.launch {
            mediaEngine.ensureInitialized()
        }
    }
}
