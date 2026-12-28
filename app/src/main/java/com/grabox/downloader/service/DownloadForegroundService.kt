package com.grabox.downloader.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.grabox.downloader.MainActivity
import com.grabox.downloader.R
import com.grabox.downloader.domain.AppLanguage

class DownloadForegroundService : Service() {

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this, AppLanguage.ID)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val lang = intent?.getStringExtra(EXTRA_LANGUAGE)?.let { raw ->
            runCatching { AppLanguage.valueOf(raw) }.getOrNull()
        } ?: AppLanguage.ID
        ensureChannel(this, lang)
        val title = intent?.getStringExtra(EXTRA_TITLE)
            ?: if (lang == AppLanguage.ENG) "Processing GrabOx download" else "Memproses unduhan GrabOx"
        val detail = intent?.getStringExtra(EXTRA_DETAIL)
            ?: if (lang == AppLanguage.ENG) "Running on device" else "Sedang berjalan di perangkat"
        val progress = intent?.getIntExtra(EXTRA_PROGRESS, -1) ?: -1
        val notification = buildNotification(this, title, detail, progress)

        val startedForeground = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }.isSuccess

        if (!startedForeground) {
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int) {
        stopForegroundSafely()
        stopSelf(startId)
    }

    override fun onDestroy() {
        stopForegroundSafely()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun stopForegroundSafely() {
        runCatching {
            stopForeground(STOP_FOREGROUND_REMOVE)
        }
    }

    companion object {
        private const val CHANNEL_ID = "grabox_downloads"
        private const val NOTIFICATION_ID = 4101
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_DETAIL = "extra_detail"
        private const val EXTRA_PROGRESS = "extra_progress"
        private const val EXTRA_LANGUAGE = "extra_language"

        fun startOrUpdate(
            context: Context,
            title: String,
            detail: String,
            progressPercent: Int,
            language: AppLanguage = AppLanguage.ID
        ) {
            val intent = Intent(context, DownloadForegroundService::class.java).apply {
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_DETAIL, detail)
                putExtra(EXTRA_PROGRESS, progressPercent)
                putExtra(EXTRA_LANGUAGE, language.name)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, DownloadForegroundService::class.java))
            }
        }

        private fun ensureChannel(context: Context, language: AppLanguage) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val channelName = if (language == AppLanguage.ENG) "GrabOx Downloads" else "Unduhan GrabOx"
            val channelDesc = if (language == AppLanguage.ENG) {
                "Shows background download progress for MP3, MP4, and photos"
            } else {
                "Menampilkan progres unduhan MP3, MP4, dan foto di latar belakang"
            }
            val channel = NotificationChannel(
                CHANNEL_ID,
                channelName,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = channelDesc
            }
            manager.createNotificationChannel(channel)
        }

        private fun buildNotification(
            context: Context,
            title: String,
            detail: String,
            progressPercent: Int
        ): Notification {
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_download)
                .setContentTitle(title)
                .setContentText(detail)
                .setContentIntent(pendingIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .apply {
                    if (progressPercent in 0..100) {
                        setProgress(100, progressPercent, false)
                    } else {
                        setProgress(0, 0, true)
                    }
                }
                .build()
        }
    }
}
