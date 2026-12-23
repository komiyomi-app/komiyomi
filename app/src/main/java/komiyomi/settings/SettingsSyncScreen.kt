// Ported (in part) from TachiyomiSY app/src/main/java/eu/kanade/presentation/more/settings/screen/data/SyncSettingsSelector.kt
// and SettingsDataScreen sync sections @ c66aa22. Komiyomi: its own screen under Data and storage → Advanced → Sync.
package komiyomi.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import dev.icerock.moko.resources.StringResource
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.screen.SearchableSettings
import eu.kanade.presentation.util.relativeTimeSpanString
import eu.kanade.tachiyomi.util.system.toast
import komiyomi.KomiyomiLinks
import komiyomi.sync.SyncDataJob
import komiyomi.sync.SyncPreferences
import komiyomi.sync.SyncService
import komiyomi.sync.service.GoogleDriveService
import komiyomi.sync.service.GoogleDriveSyncService
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.lang.withUIContext
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** C25: Settings → Data and storage → Advanced → Sync. Off (service = None) by default. */
object SettingsSyncScreen : SearchableSettings {

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes(): StringResource = KMR.strings.pref_sync

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current
        val prefs = remember { SyncPreferences() }
        val service by prefs.syncService.collectAsState()
        val clientId by prefs.googleDriveClientId.collectAsState()
        val driveClientSet = clientId.isNotBlank() || KomiyomiLinks.GOOGLE_DRIVE_CLIENT_ID.isNotBlank()

        val driveLabel = if (driveClientSet) {
            stringResource(KMR.strings.sync_service_google_drive)
        } else {
            stringResource(KMR.strings.sync_service_google_drive) +
                " — " +
                stringResource(KMR.strings.sync_google_drive_client_not_set)
        }

        val items = mutableListOf<Preference>(
            Preference.PreferenceItem.ListPreference(
                preference = prefs.syncService,
                entries = persistentMapOf(
                    SyncService.NONE.value to stringResource(KMR.strings.sync_service_none),
                    SyncService.SYNCYOMI.value to stringResource(KMR.strings.sync_service_syncyomi),
                    SyncService.GOOGLE_DRIVE.value to driveLabel,
                ),
                title = stringResource(KMR.strings.pref_sync_service),
                onValueChanged = { value ->
                    // Drive stays disabled until a client ID exists.
                    if (value == SyncService.GOOGLE_DRIVE.value && !prefs.isGoogleClientSet()) {
                        context.toast(KMR.strings.sync_google_drive_client_not_set)
                        false
                    } else {
                        if (value == SyncService.NONE.value) SyncDataJob.stop(context)
                        // the periodic job reads the service, so reschedule after the change lands
                        prefs.syncService.set(value)
                        SyncDataJob.setupTask(context)
                        true
                    }
                },
            ),
        )

        when (SyncService.fromInt(service)) {
            SyncService.NONE -> items += Preference.PreferenceItem.InfoPreference(
                stringResource(KMR.strings.pref_sync_off_info),
            )
            SyncService.SYNCYOMI -> items += syncYomiGroup(prefs)
            SyncService.GOOGLE_DRIVE -> items += googleDriveGroup(prefs)
        }

        if (service != SyncService.NONE.value) {
            items += whatToSyncGroup(prefs)
            items += triggersGroup(prefs)
        }
        items += googleClientGroup(prefs)
        return items
    }

    @Composable
    private fun syncYomiGroup(prefs: SyncPreferences): Preference.PreferenceGroup {
        val apiKey by prefs.clientAPIKey.collectAsState()
        val host by prefs.clientHost.collectAsState()
        // http still works: home servers often have nothing else
        val notEncrypted = host.trim().startsWith("http://", ignoreCase = true)
        return Preference.PreferenceGroup(
            title = stringResource(KMR.strings.sync_service_syncyomi),
            preferenceItems = listOfNotNull(
                Preference.PreferenceItem.EditTextPreference(
                    preference = prefs.clientHost,
                    title = stringResource(KMR.strings.pref_sync_server),
                ),
                if (notEncrypted) {
                    Preference.PreferenceItem.InfoPreference(stringResource(KMR.strings.pref_sync_server_http_warning))
                } else {
                    null
                },
                Preference.PreferenceItem.EditTextPreference(
                    preference = prefs.clientAPIKey,
                    title = stringResource(KMR.strings.pref_sync_api_key),
                    // never show the key itself
                    subtitle = if (apiKey.isBlank()) null else "••••••••",
                ),
            ).toImmutableList(),
        )
    }

    @Composable
    private fun googleDriveGroup(prefs: SyncPreferences): Preference.PreferenceGroup {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val refreshToken by prefs.googleDriveRefreshToken.collectAsState()
        val signedIn = refreshToken.isNotBlank()
        return Preference.PreferenceGroup(
            title = stringResource(KMR.strings.pref_sync_google_drive),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(
                        if (signedIn) KMR.strings.sync_google_drive_sign_out else KMR.strings.sync_google_drive_sign_in,
                    ),
                    subtitle = if (signedIn) stringResource(KMR.strings.sync_google_drive_signed_in) else null,
                    enabled = prefs.isGoogleClientSet(),
                    onClick = {
                        val drive = GoogleDriveService(context, prefs)
                        if (signedIn) drive.signOut() else context.startActivity(drive.getSignInIntent())
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(KMR.strings.sync_google_drive_purge),
                    enabled = signedIn,
                    onClick = {
                        scope.launchIO {
                            val status = GoogleDriveSyncService(
                                context,
                                Injekt.get<Json>(),
                                prefs,
                                Injekt.get<ProtoBuf>(),
                            ).deleteSyncDataFromGoogleDrive()
                            withUIContext {
                                context.toast(
                                    when (status) {
                                        GoogleDriveSyncService.DeleteSyncDataStatus.SUCCESS ->
                                            KMR.strings.sync_google_drive_purge_done
                                        GoogleDriveSyncService.DeleteSyncDataStatus.NO_FILES ->
                                            KMR.strings.sync_google_drive_purge_none
                                        GoogleDriveSyncService.DeleteSyncDataStatus.NOT_INITIALIZED ->
                                            KMR.strings.sync_google_drive_not_signed_in
                                        GoogleDriveSyncService.DeleteSyncDataStatus.ERROR ->
                                            KMR.strings.sync_google_drive_purge_error
                                    },
                                )
                            }
                        }
                    },
                ),
            ),
        )
    }

    @Composable
    private fun whatToSyncGroup(prefs: SyncPreferences): Preference.PreferenceGroup {
        return Preference.PreferenceGroup(
            title = stringResource(KMR.strings.pref_sync_what),
            preferenceItems = persistentListOf(
                switch(prefs.syncLibrary, KMR.strings.pref_sync_library),
                switch(prefs.syncCategories, KMR.strings.pref_sync_categories),
                switch(prefs.syncChapters, KMR.strings.pref_sync_chapters),
                switch(prefs.syncTracking, KMR.strings.pref_sync_tracking),
                switch(prefs.syncHistory, KMR.strings.pref_sync_history),
            ),
        )
    }

    @Composable
    private fun triggersGroup(prefs: SyncPreferences): Preference.PreferenceGroup {
        val context = LocalContext.current
        val lastSync by prefs.lastSyncTimestamp.collectAsState()
        return Preference.PreferenceGroup(
            title = stringResource(KMR.strings.pref_sync_triggers),
            preferenceItems = listOf(
                Preference.PreferenceItem.ListPreference(
                    preference = prefs.syncInterval,
                    entries = persistentMapOf(
                        0 to stringResource(KMR.strings.sync_interval_off),
                        30 to stringResource(KMR.strings.sync_interval_30m),
                        60 to stringResource(KMR.strings.sync_interval_1h),
                        180 to stringResource(KMR.strings.sync_interval_3h),
                        360 to stringResource(KMR.strings.sync_interval_6h),
                        720 to stringResource(KMR.strings.sync_interval_12h),
                        1440 to stringResource(KMR.strings.sync_interval_24h),
                    ),
                    title = stringResource(KMR.strings.pref_sync_interval),
                    onValueChanged = {
                        SyncDataJob.setupTask(context, it)
                        true
                    },
                ),
                switch(prefs.syncOnAppStart, KMR.strings.pref_sync_on_app_start),
                switch(prefs.syncOnAppResume, KMR.strings.pref_sync_on_app_resume),
                switch(prefs.syncOnAppClose, KMR.strings.pref_sync_on_app_close),
                switch(prefs.syncOnChapterRead, KMR.strings.pref_sync_on_chapter_read),
                switch(prefs.syncOnEpisodeSeen, KMR.strings.pref_sync_on_episode_seen),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(KMR.strings.pref_sync_now),
                    subtitle = stringResource(
                        KMR.strings.pref_sync_last,
                        if (lastSync > 0L) relativeTimeSpanString(lastSync) else stringResource(KMR.strings.sync_never),
                    ),
                    onClick = {
                        if (SyncDataJob.isRunning(context)) {
                            context.toast(KMR.strings.sync_already_running)
                        } else {
                            SyncDataJob.startNow(context, manual = true)
                            context.toast(KMR.strings.sync_started)
                        }
                    },
                ),
            ).toImmutableList(),
        )
    }

    @Composable
    private fun googleClientGroup(prefs: SyncPreferences): Preference.PreferenceGroup {
        return Preference.PreferenceGroup(
            title = stringResource(KMR.strings.pref_sync_google_client),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.EditTextPreference(
                    preference = prefs.googleDriveClientId,
                    title = stringResource(KMR.strings.pref_sync_google_client_id),
                ),
                Preference.PreferenceItem.EditTextPreference(
                    preference = prefs.googleDriveClientSecret,
                    title = stringResource(KMR.strings.pref_sync_google_client_secret),
                    subtitle = null,
                ),
                Preference.PreferenceItem.InfoPreference(
                    stringResource(KMR.strings.pref_sync_google_client_info, KomiyomiLinks.GOOGLE_DRIVE_REDIRECT_URI),
                ),
            ),
        )
    }

    /** The "Advanced → Sync" entry shown at the end of Settings → Data and storage. */
    @Composable
    fun advancedGroup(): Preference.PreferenceGroup {
        val navigator = LocalNavigator.currentOrThrow
        val prefs = remember { SyncPreferences() }
        val service by prefs.syncService.collectAsState()
        return Preference.PreferenceGroup(
            title = stringResource(KMR.strings.pref_category_advanced),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(KMR.strings.pref_sync),
                    subtitle = when (SyncService.fromInt(service)) {
                        SyncService.NONE -> stringResource(KMR.strings.pref_sync_summary)
                        SyncService.SYNCYOMI -> stringResource(KMR.strings.sync_service_syncyomi)
                        SyncService.GOOGLE_DRIVE -> stringResource(KMR.strings.sync_service_google_drive)
                    },
                    onClick = { navigator.push(SettingsSyncScreen) },
                ),
            ),
        )
    }

    @Composable
    private fun switch(pref: tachiyomi.core.common.preference.Preference<Boolean>, title: StringResource) =
        Preference.PreferenceItem.SwitchPreference(preference = pref, title = stringResource(title))
}
