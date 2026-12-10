package komiyomi.tracking

import android.app.Application
import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkerParameters
import eu.kanade.tachiyomi.util.system.toast
import eu.kanade.tachiyomi.util.system.workManager
import komiyomi.catalog.CatalogProvider
import komiyomi.catalog.CatalogUserEntry
import komiyomi.catalog.KomiCatalogPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import logcat.LogPriority
import tachiyomi.core.common.util.lang.withUIContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.komiyomi.KMR
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Offline list edits: when a status / progress / score change can't reach AniList or MAL because
 * there is no internet, keep it and send it once the phone is online again. Newest edit per title
 * wins. (Episode / chapter progress from the player and reader already retries on its own.)
 */
object KomiPendingEdits {

    @Serializable
    data class Edit(
        val trackerId: Long,
        val id: Long,
        val isManga: Boolean,
        val status: String,
        val progress: Int,
        val score: Double?,
    ) {
        val key get() = "$trackerId-$isManga-$id"
        val entry get() = CatalogUserEntry(status, progress, score)
    }

    sealed interface Outcome {
        data class Saved(val entry: CatalogUserEntry) : Outcome
        data object Queued : Outcome
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val pref get() = KomiCatalogPreferences().pendingEdits()

    /** Saves now, or queues the edit when offline. Throws for other errors (expired login, …). */
    suspend fun save(trackerId: Long, id: Long, isManga: Boolean, entry: CatalogUserEntry): Outcome {
        return try {
            Outcome.Saved(CatalogProvider.forTracker(trackerId).saveUserEntry(id, isManga, entry))
        } catch (e: IOException) {
            logcat(LogPriority.INFO, e) { "Offline: list edit for $id queued" }
            add(Edit(trackerId, id, isManga, entry.status, entry.progress, entry.score))
            val app = Injekt.get<Application>()
            withUIContext { app.toast(KMR.strings.edit_queued_offline) }
            Outcome.Queued
        }
    }

    @Synchronized
    private fun read(): List<Edit> = runCatching {
        json.decodeFromString<List<Edit>>(pref.get())
    }.getOrDefault(emptyList())

    @Synchronized
    private fun write(edits: List<Edit>) = pref.set(json.encodeToString(edits))

    @Synchronized
    private fun add(edit: Edit) {
        write(read().filterNot { it.key == edit.key } + edit)
        Job.schedule(Injekt.get<Application>())
    }

    @Synchronized
    private fun remove(edit: Edit) = write(read().filterNot { it == edit })

    class Job(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result {
            for (edit in read()) {
                try {
                    CatalogProvider.forTracker(edit.trackerId).saveUserEntry(edit.id, edit.isManga, edit.entry)
                    remove(edit)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: IOException) {
                    return Result.retry() // still offline: try again later
                } catch (e: Exception) {
                    logcat(LogPriority.WARN, e) { "Dropping queued list edit for ${edit.id}" }
                    remove(edit)
                }
            }
            return Result.success()
        }

        companion object {
            private const val TAG = "KomiPendingEdits"

            fun schedule(context: Context) {
                val request = OneTimeWorkRequestBuilder<Job>()
                    .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5, TimeUnit.MINUTES)
                    .addTag(TAG)
                    .build()
                context.workManager.enqueueUniqueWork(TAG, ExistingWorkPolicy.KEEP, request)
            }
        }
    }
}
