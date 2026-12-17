package com.tsumugi.app.data.workers

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.tsumugi.app.platform.activeAndroidContainer
import kotlinx.coroutines.CancellationException

class LibraryUpdateWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val container = activeAndroidContainer ?: return Result.failure()
        return try {
            LibraryUpdateRunner.run(applicationContext, container, isStopped = { isStopped })
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.retry()
        }
    }
}

class SnapshotWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!LocalSnapshots.enabled(applicationContext)) return Result.success()
        val container = activeAndroidContainer ?: return Result.failure()
        return try {
            LocalSnapshots.create(applicationContext, container)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}
