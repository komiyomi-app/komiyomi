package komiyomi.notifications

import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkerParameters
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.notification.NotificationReceiver
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.util.system.notify
import eu.kanade.tachiyomi.util.system.workManager
import komiyomi.catalog.CatalogProvider
import komiyomi.catalog.anilist.AnilistCatalogProvider
import komiyomi.domain.link.MediaLinks
import kotlinx.coroutines.CancellationException
import logcat.LogPriority
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.i18n.komiyomi.KMR
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.concurrent.TimeUnit

/**
 * D2: periodic check of AniList's airing schedule for anime in the library.
 * Posts "Episode N of <title> aired"; tapping opens the library entry.
 * Pattern copied from AnimeLibraryUpdateJob.setupTask (periodic, network-only).
 */
class EpisodeAiredJob(private val context: Context, workerParams: WorkerParameters) :
    CoroutineWorker(context, workerParams) {

    private val preferences = KomiNotificationPreferences()
    private val provider: CatalogProvider = CatalogProvider.default
    private val mediaLinks: MediaLinks = Injekt.get()
    private val trackerManager: TrackerManager = Injekt.get()
    private val getLibraryAnime: GetLibraryAnime = Injekt.get()
    private val getAnimeTracks: GetAnimeTracks = Injekt.get()

    override suspend fun doWork(): Result {
        if (!preferences.episodeNotifications().get()) return Result.success()
        return try {
            check()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Episode aired check failed" }
            Result.retry()
        }
    }

    private suspend fun check() {
        val now = System.currentTimeMillis() / 1000
        val lastCheck = preferences.lastCheck().get()
        // First run (or a very old check): only look back one interval, so turning it on doesn't spam.
        val from = maxOf(lastCheck, now - TimeUnit.HOURS.toSeconds(INTERVAL_HOURS * 2))

        // AniList ID -> library anime ID. Komiyomi links first, then AniList tracks.
        val anilistId = trackerManager.aniList.id
        val targets = HashMap<Long, Long>()
        mediaLinks.getFavoriteLinks(isAnime = true, trackerId = anilistId)
            .forEach { targets[it.remoteId] = it.entryId }
        getLibraryAnime.await().map { it.anime.id }.distinct().forEach { animeId ->
            getAnimeTracks.await(animeId)
                .filter { it.trackerId == anilistId && it.remoteId > 0 }
                .forEach { targets.putIfAbsent(it.remoteId, animeId) }
        }
        // MyAnimeList-linked / tracked titles: look up their AniList IDs (AniList knows MAL IDs)
        val malToEntry = HashMap<Long, Long>()
        mediaLinks.getFavoriteLinks(isAnime = true, trackerId = CatalogProvider.MAL)
            .forEach { malToEntry[it.remoteId] = it.entryId }
        getLibraryAnime.await().map { it.anime.id }.distinct().forEach { animeId ->
            getAnimeTracks.await(animeId)
                .filter { it.trackerId == CatalogProvider.MAL && it.remoteId > 0 }
                .forEach { malToEntry.putIfAbsent(it.remoteId, animeId) }
        }
        if (malToEntry.isNotEmpty()) {
            (provider as AnilistCatalogProvider).mapIds(malToEntry.keys.toList(), fromMal = true, isManga = false)
                .forEach { (malId, anilistMediaId) ->
                    malToEntry[malId]?.let { targets.putIfAbsent(anilistMediaId, it) }
                }
        }
        if (targets.isEmpty()) {
            preferences.lastCheck().set(now)
            return
        }

        val aired = provider.airedEpisodes(targets.keys, from, now)
        val last = preferences.lastNotified().get().toLastMap().toMutableMap()
        aired.forEach { airing ->
            val mediaId = airing.media.id
            val entryId = targets[mediaId] ?: return@forEach
            // Never notify twice for the same (or an older) episode.
            if (airing.episode <= (last[mediaId] ?: 0)) return@forEach
            notify(entryId, mediaId, airing.media.title, airing.episode)
            last[mediaId] = airing.episode
        }
        preferences.lastNotified().set(last.map { (id, ep) -> "$id:$ep" }.toSet())
        preferences.lastCheck().set(now)
    }

    private fun notify(animeId: Long, mediaId: Long, title: String, episode: Int) {
        val text = context.stringResource(KMR.strings.notification_episode_aired, episode, title)
        context.notify(
            "komi_aired_$mediaId".hashCode(),
            Notifications.CHANNEL_KOMI_EPISODE_AIRED,
        ) {
            setSmallIcon(R.drawable.ic_ani)
            setContentTitle(title)
            setContentText(text)
            setStyle(NotificationCompat.BigTextStyle().bigText(text))
            setContentIntent(NotificationReceiver.openAnimeEntryPendingActivity(context, animeId))
            setAutoCancel(true)
        }
    }

    private fun Set<String>.toLastMap(): Map<Long, Int> = mapNotNull { entry ->
        val (id, ep) = entry.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
        val mediaId = id.toLongOrNull() ?: return@mapNotNull null
        val episode = ep.toIntOrNull() ?: return@mapNotNull null
        mediaId to episode
    }.toMap()

    companion object {
        private const val WORK_NAME = "KomiEpisodeAired"
        private const val INTERVAL_HOURS = 3L

        /** Schedules or cancels the job to match the setting. Safe to call often. */
        fun setupTask(context: Context, enabled: Boolean = KomiNotificationPreferences().episodeNotifications().get()) {
            if (!enabled) {
                context.workManager.cancelUniqueWork(WORK_NAME)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()
            val request = PeriodicWorkRequestBuilder<EpisodeAiredJob>(
                INTERVAL_HOURS,
                TimeUnit.HOURS,
                30,
                TimeUnit.MINUTES,
            )
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.MINUTES)
                .build()
            context.workManager.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }
    }
}
