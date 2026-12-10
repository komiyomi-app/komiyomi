// Ported from TachiyomiSY app/src/main/java/eu/kanade/tachiyomi/data/sync/SyncDataJob.kt @ c66aa22
// Komiyomi: Metro DI -> SyncManager's Injekt defaults; trigger helpers for app start/close and reading.
package komiyomi.sync

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkerParameters
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.util.system.cancelNotification
import eu.kanade.tachiyomi.util.system.isOnline
import eu.kanade.tachiyomi.util.system.isRunning
import eu.kanade.tachiyomi.util.system.setForegroundSafely
import eu.kanade.tachiyomi.util.system.workManager
import kotlinx.coroutines.CancellationException
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import java.util.concurrent.TimeUnit

class SyncDataJob(private val context: Context, workerParams: WorkerParameters) :
    CoroutineWorker(context, workerParams) {

    private val notifier = SyncNotifier(context)

    override suspend fun doWork(): Result {
        if (!SyncPreferences().isSyncEnabled()) return Result.success()

        val automatic = tags.contains(TAG_AUTO)
        if (automatic) {
            if (!context.isOnline()) return Result.retry()
            // A manual sync is running: try again later.
            if (context.workManager.isRunning(TAG_MANUAL)) return Result.retry()
        }

        setForegroundSafely()

        return try {
            val ok = SyncManager(context, notifier = notifier).syncData()
            if (!ok && automatic && runAttemptCount < MAX_AUTO_RETRIES) Result.retry() else Result.success()
        } catch (e: OutOfMemoryError) {
            logcat(LogPriority.ERROR, e)
            notifier.showSyncError("Not enough memory to sync this library")
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e)
            notifier.showSyncError(e.message)
            Result.success()
        } finally {
            context.cancelNotification(Notifications.ID_RESTORE_PROGRESS)
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        return ForegroundInfo(
            Notifications.ID_RESTORE_PROGRESS,
            notifier.showSyncProgress().build(),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            },
        )
    }

    companion object {
        const val TAG_JOB = "KomiSyncDataJob"
        private const val TAG_AUTO = "$TAG_JOB:auto"
        const val TAG_MANUAL = "$TAG_JOB:manual"
        private const val MAX_AUTO_RETRIES = 3

        private fun retryConstraints() = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        fun isRunning(context: Context): Boolean = context.workManager.isRunning(TAG_JOB)

        /** Schedules or cancels the periodic sync to match the settings. Safe to call often. */
        fun setupTask(context: Context, prefInterval: Int? = null) {
            val prefs = SyncPreferences()
            val interval = prefInterval ?: prefs.syncInterval.get()

            if (interval > 0 && prefs.isSyncEnabled()) {
                val request = PeriodicWorkRequestBuilder<SyncDataJob>(
                    interval.toLong(),
                    TimeUnit.MINUTES,
                    10,
                    TimeUnit.MINUTES,
                )
                    .setConstraints(retryConstraints())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                    .addTag(TAG_JOB)
                    .addTag(TAG_AUTO)
                    .build()
                context.workManager.enqueueUniquePeriodicWork(TAG_AUTO, ExistingPeriodicWorkPolicy.UPDATE, request)
            } else {
                context.workManager.cancelUniqueWork(TAG_AUTO)
            }
        }

        /** Starts one sync now. A sync already running wins (KEEP). */
        fun startNow(context: Context, manual: Boolean = false) {
            if (!SyncPreferences().isSyncEnabled()) return
            val tag = if (manual) TAG_MANUAL else "$TAG_AUTO:once"
            val builder = OneTimeWorkRequestBuilder<SyncDataJob>()
                .addTag(TAG_JOB)
                .addTag(if (manual) TAG_MANUAL else TAG_AUTO)
            if (!manual) {
                builder.setConstraints(retryConstraints())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            }
            context.workManager.enqueueUniqueWork(tag, ExistingWorkPolicy.KEEP, builder.build())
        }

        fun stop(context: Context) {
            context.workManager.cancelAllWorkByTag(TAG_JOB)
        }
    }
}

/** C25: the sync triggers from Settings. Each call checks its own switch. */
object SyncTriggers {
    fun onAppStart(context: Context) {
        if (SyncPreferences().syncOnAppStart.get()) SyncDataJob.startNow(context)
    }

    fun onAppResume(context: Context) {
        if (SyncPreferences().syncOnAppResume.get()) SyncDataJob.startNow(context)
    }

    fun onAppClose(context: Context) {
        if (SyncPreferences().syncOnAppClose.get()) SyncDataJob.startNow(context)
    }

    fun onChapterRead(context: Context) {
        if (SyncPreferences().syncOnChapterRead.get()) SyncDataJob.startNow(context)
    }

    fun onEpisodeSeen(context: Context) {
        if (SyncPreferences().syncOnEpisodeSeen.get()) SyncDataJob.startNow(context)
    }
}
