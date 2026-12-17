package com.tsumugi.app.data.local

import android.content.Context
import androidx.core.content.edit
import com.tsumugi.app.platform.platformCaptureVideoFrame
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.util.Calendar

class HomeActivityLog(context: Context) {
    private val prefs = context.getSharedPreferences("activity_days", Context.MODE_PRIVATE)
    private val directory = File(context.cacheDir, "resume_frames")
    val version = MutableStateFlow(0L)

    @Synchronized fun record(ms: Long = 0) {
        val today = midnight(System.currentTimeMillis()).timeInMillis.toString()
        if (ms <= 0 && prefs.contains(today)) return
        prefs.edit { putLong(today, prefs.getLong(today, 0) + ms.coerceAtLeast(0)) }
        version.value++
    }

    fun summary(history: List<ActivityStamp>, now: Long): Triple<Int, Long, Int> {
        val days = prefs.all
        val dates = mutableSetOf<Long>()
        var boundary = Long.MAX_VALUE
        for (event in history) {
            if (event.openedAt >= boundary) continue
            boundary = midnight(event.openedAt).timeInMillis
            dates.add(boundary)
        }
        dates.addAll(days.keys.mapNotNull { it.toLongOrNull() })
        val day = midnight(now)
        if (day.timeInMillis !in dates) day.add(Calendar.DATE, -1)
        var streak = 0
        while (day.timeInMillis in dates) {
            streak++
            day.add(Calendar.DATE, -1)
        }
        val start = midnight(now).apply { add(Calendar.DATE, -6) }.timeInMillis
        val read = history.count { it.openedAt >= start && it.finished }
        val watch = days.entries.sumOf { if ((it.key.toLongOrNull() ?: 0) >= start) (it.value as? Number)?.toLong() ?: 0L else 0L }
        return Triple(read, watch / 60000, streak)
    }

    private fun midnight(time: Long) = Calendar.getInstance().apply {
        timeInMillis = time
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }

    private fun frame(id: String, episode: String?) =
        File(directory, java.util.UUID.nameUUIDFromBytes("$id|$episode".toByteArray()).toString() + ".jpg")

    fun preview(id: String, episode: String?) = frame(id, episode).takeIf { it.isFile }

    fun snapshot(surface: Any?, id: String, episode: String?) {
        val outFile = frame(id, episode)
        platformCaptureVideoFrame(surface, outFile) { ok ->
            if (ok) {
                directory.listFiles()?.sortedByDescending { it.lastModified() }?.drop(24)?.forEach { it.delete() }
                version.value++
            }
        }
    }
}
