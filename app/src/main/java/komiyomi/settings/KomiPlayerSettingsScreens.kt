package komiyomi.settings

import androidx.compose.runtime.Composable
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.screen.SearchableSettings
import eu.kanade.presentation.more.settings.screen.player.PlayerSettingsAdvancedScreen
import eu.kanade.presentation.more.settings.screen.player.PlayerSettingsAudioScreen
import eu.kanade.presentation.more.settings.screen.player.PlayerSettingsDecoderScreen
import eu.kanade.presentation.more.settings.screen.player.PlayerSettingsGesturesScreen
import eu.kanade.presentation.more.settings.screen.player.PlayerSettingsSubtitleScreen
import eu.kanade.presentation.more.settings.screen.player.PlayerSettingsTorrentScreen
import eu.kanade.presentation.more.settings.screen.player.custombutton.PlayerSettingsCustomButtonScreen
import eu.kanade.presentation.more.settings.screen.player.editor.PlayerSettingsEditorScreen
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.stringResource

/*
 * Player settings in 4 pages instead of 9 (Playback, Controls, Subtitles and audio, Advanced).
 * Each page shows the old pages one after another, each under its own heading.
 */

/** Old page's settings under one heading; pages that already have headings are kept as they are. */
@Composable
private fun section(title: String, prefs: List<Preference>): List<Preference> =
    if (prefs.all { it is Preference.PreferenceItem<*> }) {
        listOf(
            Preference.PreferenceGroup(
                title = title,
                preferenceItems = prefs.map {
                    @Suppress("UNCHECKED_CAST")
                    it as Preference.PreferenceItem<out Any>
                }.toImmutableList(),
            ),
        )
    } else {
        prefs
    }

object KomiPlayerControlsScreen : SearchableSettings {
    @Composable
    override fun getTitleRes() = KMR.strings.player_controls

    @Composable
    override fun getPreferences(): List<Preference> {
        val navigator = LocalNavigator.currentOrThrow
        val gestures = PlayerSettingsGesturesScreen.getPreferences()
        return section(stringResource(AYMR.strings.pref_player_gestures), gestures) +
            Preference.PreferenceGroup(
                title = stringResource(AYMR.strings.pref_player_custom_button),
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.TextPreference(
                        title = stringResource(AYMR.strings.pref_player_custom_button),
                        subtitle = stringResource(AYMR.strings.pref_player_custom_button_summary),
                        onClick = { navigator.push(PlayerSettingsCustomButtonScreen) },
                    ),
                ),
            )
    }
}

object KomiPlayerSubtitlesAudioScreen : SearchableSettings {
    @Composable
    override fun getTitleRes() = KMR.strings.player_subtitles_audio

    @Composable
    override fun getPreferences(): List<Preference> =
        section(stringResource(AYMR.strings.pref_player_subtitle), PlayerSettingsSubtitleScreen.getPreferences()) +
            section(stringResource(AYMR.strings.pref_player_audio), PlayerSettingsAudioScreen.getPreferences())
}

object KomiPlayerAdvancedScreen : SearchableSettings {
    @Composable
    override fun getTitleRes() = AYMR.strings.pref_player_advanced

    @Composable
    override fun getPreferences(): List<Preference> {
        val navigator = LocalNavigator.currentOrThrow
        return section(stringResource(AYMR.strings.pref_player_decoder), PlayerSettingsDecoderScreen.getPreferences()) +
            section(stringResource(AYMR.strings.pref_player_torrents), PlayerSettingsTorrentScreen.getPreferences()) +
            section(stringResource(AYMR.strings.pref_player_advanced), PlayerSettingsAdvancedScreen.getPreferences()) +
            Preference.PreferenceGroup(
                title = stringResource(AYMR.strings.pref_player_editor),
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.TextPreference(
                        title = stringResource(AYMR.strings.pref_player_editor),
                        subtitle = stringResource(AYMR.strings.pref_player_editor_summary),
                        onClick = { navigator.push(PlayerSettingsEditorScreen) },
                    ),
                ),
            )
    }
}
