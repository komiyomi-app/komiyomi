package komiyomi.notifications

import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** D2: Komiyomi notification settings. Cheap to create: it only wraps the shared PreferenceStore. */
class KomiNotificationPreferences(
    private val preferenceStore: PreferenceStore = Injekt.get(),
) {
    // Off by default (BLUEPRINT §4.6, level 3).
    fun episodeNotifications() = preferenceStore.getBoolean("komi_episode_notifications", false)

    /** Epoch seconds of the last successful check. */
    fun lastCheck() = preferenceStore.getLong("komi_episode_notify_last_check", 0L)

    /** "anilistId:episode" for the last episode notified per title (no double alerts). */
    fun lastNotified() = preferenceStore.getStringSet("komi_episode_notify_last", emptySet())
}
