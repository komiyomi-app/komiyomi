// Ported from TachiyomiSY app/src/main/java/eu/kanade/domain/sync/SyncPreferences.kt @ c66aa22
// Komiyomi: protocol v1 only (no server-side merge state), komi_ keys, user-supplied Google client ID.
package komiyomi.sync

import komiyomi.KomiyomiLinks
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.UUID

/** C25: two-way device sync settings. Cheap to create: it only wraps the shared PreferenceStore. */
class SyncPreferences(
    private val preferenceStore: PreferenceStore = Injekt.get(),
) {
    /** Which service to sync with, see [SyncService]. Off (NONE) by default. */
    val syncService: Preference<Int> = preferenceStore.getInt("komi_sync_service", SyncService.NONE.value)

    /** Minutes between automatic syncs; 0 = off. */
    val syncInterval: Preference<Int> = preferenceStore.getInt("komi_sync_interval", 0)

    // SyncYomi server. No default URL (no-suggested-servers policy).
    val clientHost: Preference<String> = preferenceStore.getString("komi_sync_client_host", "")
    val clientAPIKey: Preference<String> = preferenceStore.getString(
        Preference.privateKey("komi_sync_client_api_key"),
        "",
    )

    // What to sync (all on; the master switch is [syncService]).
    val syncLibrary: Preference<Boolean> = preferenceStore.getBoolean("komi_sync_library", true)
    val syncCategories: Preference<Boolean> = preferenceStore.getBoolean("komi_sync_categories", true)
    val syncChapters: Preference<Boolean> = preferenceStore.getBoolean("komi_sync_chapters", true)
    val syncTracking: Preference<Boolean> = preferenceStore.getBoolean("komi_sync_tracking", true)
    val syncHistory: Preference<Boolean> = preferenceStore.getBoolean("komi_sync_history", true)

    // Triggers
    val syncOnAppStart: Preference<Boolean> = preferenceStore.getBoolean("komi_sync_on_app_start", false)
    val syncOnAppResume: Preference<Boolean> = preferenceStore.getBoolean("komi_sync_on_app_resume", false)
    val syncOnAppClose: Preference<Boolean> = preferenceStore.getBoolean("komi_sync_on_app_close", false)
    val syncOnChapterRead: Preference<Boolean> = preferenceStore.getBoolean("komi_sync_on_chapter_read", false)
    val syncOnEpisodeSeen: Preference<Boolean> = preferenceStore.getBoolean("komi_sync_on_episode_seen", false)

    val lastSyncTimestamp: Preference<Long> = preferenceStore.getLong(
        Preference.appStateKey("komi_last_sync_timestamp"),
        0L,
    )
    val lastSyncEtag: Preference<String> = preferenceStore.getString(Preference.appStateKey("komi_sync_etag"), "")

    // Google Drive
    val googleDriveAccessToken: Preference<String> = preferenceStore.getString(
        Preference.privateKey("komi_google_drive_access_token"),
        "",
    )
    val googleDriveRefreshToken: Preference<String> = preferenceStore.getString(
        Preference.privateKey("komi_google_drive_refresh_token"),
        "",
    )

    /** One-time secret of a sign-in in progress, see GoogleDriveService.getSignInIntent. */
    val googleDriveCodeVerifier: Preference<String> = preferenceStore.getString(
        Preference.appStateKey("komi_google_drive_code_verifier"),
        "",
    )

    /** Advanced: a user's own Google OAuth client. Overrides [KomiyomiLinks.GOOGLE_DRIVE_CLIENT_ID]. */
    val googleDriveClientId: Preference<String> = preferenceStore.getString("komi_google_drive_client_id", "")
    val googleDriveClientSecret: Preference<String> = preferenceStore.getString(
        Preference.privateKey("komi_google_drive_client_secret"),
        "",
    )

    /** The Google client ID in use: the user's own, else the built-in one, else blank (Drive unavailable). */
    fun effectiveGoogleClientId(): String =
        googleDriveClientId.get().trim().ifBlank { KomiyomiLinks.GOOGLE_DRIVE_CLIENT_ID }

    fun effectiveGoogleClientSecret(): String =
        if (googleDriveClientId.get().isNotBlank()) {
            googleDriveClientSecret.get().trim()
        } else {
            KomiyomiLinks.GOOGLE_DRIVE_CLIENT_SECRET
        }

    fun isGoogleClientSet(): Boolean = effectiveGoogleClientId().isNotBlank()

    fun uniqueDeviceID(): String {
        val pref = preferenceStore.getString(Preference.appStateKey("komi_unique_device_id"), "")
        return pref.get().ifBlank { UUID.randomUUID().toString().also { pref.set(it) } }
    }

    fun isSyncEnabled(): Boolean = SyncService.fromInt(syncService.get()) != SyncService.NONE

    fun getSyncSettings() = SyncSettings(
        libraryEntries = syncLibrary.get(),
        categories = syncCategories.get(),
        chapters = syncChapters.get(),
        tracking = syncTracking.get(),
        history = syncHistory.get(),
    )
}

/** Which service syncs the devices. Numbers match TachiyomiSY. */
enum class SyncService(val value: Int) {
    NONE(0),
    SYNCYOMI(1),
    GOOGLE_DRIVE(2),
    ;

    companion object {
        fun fromInt(value: Int) = entries.firstOrNull { it.value == value } ?: NONE
    }
}

/** What a sync carries. Ported from SY eu/kanade/domain/sync/models/SyncSettings.kt (subset). */
data class SyncSettings(
    val libraryEntries: Boolean = true,
    val categories: Boolean = true,
    val chapters: Boolean = true,
    val tracking: Boolean = true,
    val history: Boolean = true,
)
