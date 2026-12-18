package com.tsumugi.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.*
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

private const val CHANNEL = "app_updates"
private const val NOTICE = 401

internal fun updateSchedule(context: Context, enabled: Boolean) {
    val work = WorkManager.getInstance(context)
    if (!enabled) {
        work.cancelUniqueWork(CHANNEL)
        clearUpdateNotice(context)
        return
    }
    val request = PeriodicWorkRequestBuilder<AppUpdateWorker>(6, TimeUnit.HOURS)
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .build()
    work.enqueueUniquePeriodicWork(CHANNEL, ExistingPeriodicWorkPolicy.KEEP, request)
}

internal fun clearUpdateNotice(context: Context) {
    context.getSystemService(NotificationManager::class.java).cancel(CHANNEL, NOTICE)
}

class AppUpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences(CHANNEL, Context.MODE_PRIVATE)
        fun enabled() = prefs.getBoolean("automatic", true) && prefs.getBoolean("background", false)
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        if (!enabled() || !manager.areNotificationsEnabled()) return Result.success()
        val code = try {
            latestCode()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
        if (!enabled() || isStopped) return Result.success()
        if (code <= BuildConfig.VERSION_CODE) clearUpdateNotice(applicationContext)
        if (!shouldOffer(code, BuildConfig.VERSION_CODE, prefs.getInt("ignored", 0)) ||
            code == prefs.getInt("notified", 0)) return Result.success()

        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(
                CHANNEL, "Atualizações do Tsumugi", NotificationManager.IMPORTANCE_DEFAULT
            ))
            if (manager.getNotificationChannel(CHANNEL).importance == NotificationManager.IMPORTANCE_NONE)
                return Result.success()
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(releaseUrl(code)))
        val action = PendingIntent.getActivity(applicationContext, code, intent, PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Tsumugi 1.0.${code - 1} disponível")
            .setContentText("Toque para ver as novidades e baixar o APK no GitHub.")
            .setContentIntent(action)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(CHANNEL, NOTICE, notification)
            prefs.edit().putInt("notified", code).apply()
        } catch (_: SecurityException) {
            // Notification permission may have been revoked during the request.
        }
        return Result.success()
    }
}
