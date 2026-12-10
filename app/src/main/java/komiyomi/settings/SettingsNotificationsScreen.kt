package komiyomi.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import dev.icerock.moko.resources.StringResource
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.screen.SearchableSettings
import komiyomi.notifications.EpisodeAiredJob
import komiyomi.notifications.KomiNotificationPreferences
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.stringResource

/** D2: Settings → Notifications. */
object SettingsNotificationsScreen : SearchableSettings {

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes(): StringResource = KMR.strings.pref_category_notifications

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current
        val prefs = remember { KomiNotificationPreferences() }
        return listOf(
            Preference.PreferenceItem.SwitchPreference(
                preference = prefs.episodeNotifications(),
                title = stringResource(KMR.strings.pref_episode_notifications),
                subtitle = stringResource(KMR.strings.pref_episode_notifications_summary),
                onValueChanged = {
                    EpisodeAiredJob.setupTask(context, it)
                    true
                },
            ),
        )
    }
}
