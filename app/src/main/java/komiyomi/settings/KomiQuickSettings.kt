package komiyomi.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.domain.ui.model.ThemeMode
import eu.kanade.domain.ui.model.setAppCompatDelegateThemeMode
import eu.kanade.presentation.more.settings.screen.data.CreateBackupScreen
import eu.kanade.presentation.more.settings.widget.SwitchPreferenceWidget
import eu.kanade.presentation.more.settings.widget.TextPreferenceWidget
import eu.kanade.presentation.util.relativeTimeSpanString
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.ui.setting.SettingsScreen
import komiyomi.catalog.CatalogProvider
import komiyomi.catalog.KomiCatalogPreferences
import komiyomi.ui.KomiPickerSheet
import tachiyomi.domain.backup.service.BackupPreferences
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.i18n.MR
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Settings tab → Quick settings: the few settings people change most, one tap away.
 * Everything else stays under "Settings".
 */
@Composable
fun KomiQuickSettings() {
    val navigator = LocalNavigator.currentOrThrow
    val uiPreferences = remember { Injekt.get<UiPreferences>() }
    val catalogPreferences = remember { KomiCatalogPreferences() }
    val downloadPreferences = remember { Injekt.get<DownloadPreferences>() }
    val backupPreferences = remember { Injekt.get<BackupPreferences>() }
    val trackerManager = remember { Injekt.get<TrackerManager>() }

    val themeMode by uiPreferences.themeMode().changes().collectAsState(uiPreferences.themeMode().get())
    val dataSource by catalogPreferences.dataSource().changes().collectAsState(catalogPreferences.dataSource().get())
    val autoDownload by downloadPreferences.downloadNewEpisodes().changes()
        .collectAsState(downloadPreferences.downloadNewEpisodes().get())
    val lastBackup by backupPreferences.lastAutoBackupTimestamp().changes()
        .collectAsState(backupPreferences.lastAutoBackupTimestamp().get())
    val spoilerGuard by catalogPreferences.spoilerGuard().collectAsState()
    val coverColors by catalogPreferences.coverColors().collectAsState()
    val keepAhead by catalogPreferences.keepAhead().collectAsState()
    val linkedTrackers by trackerManager.loggedInTrackersFlow().collectAsState(trackerManager.loggedInTrackers())

    var picker by rememberSaveable { mutableStateOf<String?>(null) }

    val themes = mapOf(
        ThemeMode.SYSTEM to stringResource(MR.strings.theme_system),
        ThemeMode.LIGHT to stringResource(MR.strings.theme_light),
        ThemeMode.DARK to stringResource(MR.strings.theme_dark),
    )
    val sources = mapOf(
        TrackerManager.ANILIST to "AniList",
        CatalogProvider.MAL to "MyAnimeList",
    )

    KomiSettingsGroup(stringResource(KMR.strings.quick_settings)) {
        TextPreferenceWidget(
            title = stringResource(KMR.strings.quick_theme),
            subtitle = themes[themeMode],
            icon = Icons.Outlined.DarkMode,
            onPreferenceClick = { picker = "theme" },
        )
        TextPreferenceWidget(
            title = stringResource(KMR.strings.quick_info_from),
            subtitle = sources[dataSource],
            icon = Icons.Outlined.Info,
            onPreferenceClick = { picker = "source" },
        )
        TextPreferenceWidget(
            title = stringResource(KMR.strings.tracker_switch_title),
            subtitle = stringResource(KMR.strings.tracker_switch_quick_summary),
            icon = Icons.Outlined.SwapHoriz,
            onPreferenceClick = { navigator.push(komiyomi.tracking.KomiTrackerSwitchScreen()) },
        )
        TextPreferenceWidget(
            title = stringResource(KMR.strings.quick_trackers),
            subtitle = if (linkedTrackers.isEmpty()) {
                stringResource(KMR.strings.quick_trackers_none)
            } else {
                stringResource(KMR.strings.quick_trackers_linked, linkedTrackers.size)
            },
            icon = Icons.Outlined.Sync,
            onPreferenceClick = { navigator.push(SettingsScreen(SettingsScreen.Destination.Tracking)) },
        )
        SwitchPreferenceWidget(
            title = stringResource(KMR.strings.cover_colors),
            subtitle = stringResource(KMR.strings.cover_colors_summary),
            icon = Icons.Outlined.Palette,
            checked = coverColors,
            onCheckedChanged = { catalogPreferences.coverColors().set(it) },
        )
        SwitchPreferenceWidget(
            title = stringResource(KMR.strings.spoiler_guard),
            subtitle = stringResource(KMR.strings.spoiler_guard_summary),
            icon = Icons.Outlined.VisibilityOff,
            checked = spoilerGuard,
            onCheckedChanged = { catalogPreferences.spoilerGuard().set(it) },
        )
        SwitchPreferenceWidget(
            title = stringResource(KMR.strings.quick_auto_download),
            subtitle = stringResource(KMR.strings.quick_auto_download_summary),
            icon = Icons.Outlined.Download,
            checked = autoDownload,
            onCheckedChanged = {
                downloadPreferences.downloadNewEpisodes().set(it)
                downloadPreferences.downloadNewChapters().set(it)
            },
        )
        SwitchPreferenceWidget(
            title = stringResource(KMR.strings.keep_ahead),
            subtitle = stringResource(KMR.strings.keep_ahead_summary),
            icon = Icons.Outlined.DownloadForOffline,
            checked = keepAhead > 0,
            onCheckedChanged = { catalogPreferences.keepAhead().set(if (it) 2 else 0) },
        )
        TextPreferenceWidget(
            title = stringResource(KMR.strings.quick_back_up),
            subtitle = stringResource(MR.strings.last_auto_backup_info, relativeTimeSpanString(lastBackup)),
            icon = Icons.Outlined.CloudUpload,
            onPreferenceClick = { navigator.push(CreateBackupScreen()) },
        )
    }

    when (picker) {
        "theme" -> KomiPickerSheet(
            title = stringResource(KMR.strings.quick_theme),
            entries = themes,
            selected = themeMode,
            onSelect = {
                uiPreferences.themeMode().set(it)
                setAppCompatDelegateThemeMode(it)
            },
            onDismissRequest = { picker = null },
        )
        "source" -> KomiPickerSheet(
            title = stringResource(KMR.strings.quick_info_from),
            entries = sources,
            selected = dataSource,
            onSelect = { catalogPreferences.dataSource().set(it) },
            onDismissRequest = { picker = null },
        )
    }
}
