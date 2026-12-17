package com.tsumugi.app.data.downloads

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.tsumugi.app.platform.activeAndroidContainer

/**
 * Foreground service (dataSync) that keeps Tsumugi's download queue alive when the user
 * switches apps or locks the screen, preventing Android / HyperOS background freezing.
 */
class DownloadForegroundService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    companion object {
        const val NOTIF_ID = 3001
        const val ACTION_SYNC = "com.tsumugi.app.downloads.SYNC"
        const val ACTION_PAUSE_ALL = "com.tsumugi.app.downloads.PAUSE_ALL"
        const val ACTION_STOP = "com.tsumugi.app.downloads.STOP"

        fun start(context: Context) {
            val intent = Intent(context, DownloadForegroundService::class.java).setAction(ACTION_SYNC)
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context, DownloadForegroundService::class.java).setAction(ACTION_STOP)
            runCatching { context.stopService(intent) }
        }

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.createNotificationChannel(
                    NotificationChannel(
                        TsumugiDownloadManager.CHANNEL_ID,
                        "Downloads",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        setShowBadge(false)
                    }
                )
            }
        }

        fun buildNotification(
            context: Context,
            title: String,
            text: String,
            progress: Int,
            indeterminate: Boolean
        ): Notification {
            ensureChannel(context)
            val launchIntent = (context.packageManager.getLaunchIntentForPackage(context.packageName) ?: Intent()).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openIntent = PendingIntent.getActivity(
                context,
                10,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val pauseIntent = PendingIntent.getService(
                context,
                11,
                Intent(context, DownloadForegroundService::class.java).setAction(ACTION_PAUSE_ALL),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            return NotificationCompat.Builder(context, TsumugiDownloadManager.CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .setContentText(text)
                .setProgress(100, progress.coerceIn(0, 100), indeterminate)
                .setContentIntent(openIntent)
                .addAction(android.R.drawable.ic_media_pause, "Pausar tudo", pauseIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .build()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        acquireLocks()
        val mgr = activeAndroidContainer?.downloadManager
        val initial = mgr?.currentNotificationSnapshot()
        val promoted = promoteForeground(
            buildNotification(
                context = this,
                title = initial?.title ?: "Downloads em andamento",
                text = initial?.text ?: "Mantendo fila ativa em segundo plano...",
                progress = initial?.progress ?: 0,
                indeterminate = initial?.indeterminate ?: true
            )
        )
        if (promoted) {
            mgr?.setForegroundServiceRunning(true)
        } else {
            stopSelfSafely()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val mgr = activeAndroidContainer?.downloadManager
        when (intent?.action) {
            ACTION_PAUSE_ALL -> {
                mgr?.pauseAll()
                stopSelfSafely()
                return START_NOT_STICKY
            }
            ACTION_STOP -> {
                stopSelfSafely()
                return START_NOT_STICKY
            }
            else -> {
                val snap = mgr?.currentNotificationSnapshot()
                if (snap == null) {
                    promoteForeground(
                        buildNotification(this, "Downloads", "Verificando fila...", 0, true)
                    )
                    stopSelfSafely()
                    return START_NOT_STICKY
                }
                refreshWakeLock()
                val promoted = promoteForeground(
                    buildNotification(this, snap.title, snap.text, snap.progress, snap.indeterminate)
                )
                if (!promoted) {
                    stopSelfSafely()
                }
                return START_NOT_STICKY
            }
        }
    }

    override fun onDestroy() {
        activeAndroidContainer?.downloadManager?.setForegroundServiceRunning(false)
        releaseLocks()
        super.onDestroy()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        activeAndroidContainer?.downloadManager?.pauseAll()
        stopSelfSafely()
    }

    private fun promoteForeground(notification: Notification): Boolean {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        return runCatching { ServiceCompat.startForeground(this, NOTIF_ID, notification, type) }.isSuccess
    }

    private fun refreshWakeLock() {
        runCatching { wakeLock?.acquire(30L * 60L * 1000L) }
    }

    private fun stopSelfSafely() {
        releaseLocks()
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    @Suppress("DEPRECATION")
    private fun acquireLocks() {
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "tsumugi:downloads").apply {
                setReferenceCounted(false)
                acquire(30L * 60L * 1000L)
            }
        }
        runCatching {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            wifiLock = wm.createWifiLock(mode, "tsumugi:downloads_wifi").apply {
                setReferenceCounted(false)
                acquire()
            }
        }
    }

    private fun releaseLocks() {
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        wakeLock = null
        runCatching { if (wifiLock?.isHeld == true) wifiLock?.release() }
        wifiLock = null
    }
}
