package com.grabox.downloader

import android.app.Application
import com.grabox.downloader.data.DownloadHistoryStore
import com.grabox.downloader.data.YoutubeDlMediaEngine

class GrabOxApplication : Application() {

    val mediaEngine: YoutubeDlMediaEngine by lazy {
        YoutubeDlMediaEngine(applicationContext)
    }

    val historyStore: DownloadHistoryStore by lazy {
        DownloadHistoryStore(applicationContext)
    }
}
