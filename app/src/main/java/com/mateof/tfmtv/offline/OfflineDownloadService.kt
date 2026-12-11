package com.mateof.tfmtv.offline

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
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.mateof.tfmtv.MainActivity
import com.mateof.tfmtv.R
import com.mateof.tfmtv.core.Format
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Keeps the downloads going with the app in the background (and the screen
 * of a phone or tablet off), with a notification that says how they go.
 * It stops by itself when the queue is empty.
 */
@AndroidEntryPoint
class OfflineDownloadService : Service() {

    @Inject lateinit var downloads: OfflineDownloads

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var runner: Job? = null
    private var lastNotified = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        enterForeground()
        if (runner?.isActive != true) {
            runner = scope.launch {
                // Started again while finishing: one more pass picks up what was queued meanwhile.
                do {
                    downloads.runQueue { refresh() }
                } while (downloads.activity().second > 0)
                stopForegroundCompat()
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun enterForeground() {
        val notification = notification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun refresh() {
        val now = System.currentTimeMillis()
        if (now - lastNotified < 1_000) return
        lastNotified = now
        runCatching { getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, notification()) }
    }

    private fun stopForegroundCompat() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    private fun notification(): Notification {
        ensureChannel(this)
        val (current, waiting) = downloads.activity()
        val title = current?.let { f ->
            val name = downloads.titleName(f.itemId).ifBlank { f.fileName }
            if (f.episode != null) "$name · T${f.season ?: 1} E${f.episode}" else name
        } ?: "Preparando descargas"
        val percent = current?.let { (it.progress * 100).toInt() } ?: 0
        val text = listOfNotNull(
            current?.let { "${Format.bytes(it.downloaded)} de ${Format.bytes(it.size)}" },
            if (waiting > 0) "$waiting en cola" else null
        ).joinToString(" · ")
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setProgress(100, percent, current == null)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(
                PendingIntent.getActivity(
                    this, 0,
                    Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            )
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "tfmtv_downloads"
        private const val NOTIFICATION_ID = 4820

        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, OfflineDownloadService::class.java)) }
        }

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) != null) return
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Descargas", NotificationManager.IMPORTANCE_LOW))
        }
    }
}
