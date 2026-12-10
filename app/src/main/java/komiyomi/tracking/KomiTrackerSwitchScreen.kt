package komiyomi.tracking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.ui.setting.SettingsScreen
import komiyomi.catalog.KomiCatalogPreferences
import tachiyomi.i18n.MR
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Settings → Quick settings → Move library to another tracker. Logic in [KomiTrackerSwitch]. */
class KomiTrackerSwitchScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val catalogPreferences = remember { KomiCatalogPreferences() }
        val trackerManager = remember { Injekt.get<TrackerManager>() }
        val loggedIn by trackerManager.loggedInTrackersFlow().collectAsState(trackerManager.loggedInTrackers())
        val state by KomiTrackerSwitch.state.collectAsStateWithLifecycle()

        // Default target: the tracker you're not using for title info
        var to by rememberSaveable {
            mutableLongStateOf(
                if (catalogPreferences.dataSource().get() == KomiTrackerSwitch.MAL) {
                    KomiTrackerSwitch.ANILIST
                } else {
                    KomiTrackerSwitch.MAL
                },
            )
        }
        var useForInfo by rememberSaveable { mutableStateOf(true) }
        val names = mapOf(KomiTrackerSwitch.ANILIST to "AniList", KomiTrackerSwitch.MAL to "MyAnimeList")
        val toName = names.getValue(to)
        val fromName = names.getValue(
            if (to ==
                KomiTrackerSwitch.MAL
            ) {
                KomiTrackerSwitch.ANILIST
            } else {
                KomiTrackerSwitch.MAL
            },
        )
        val toLoggedIn = loggedIn.any { it.id == to }

        LaunchedEffect(to) {
            if (!KomiTrackerSwitch.isRunning()) KomiTrackerSwitch.prepare(to)
        }

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(KMR.strings.tracker_switch_title),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { paddingValues ->
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .padding(paddingValues)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            ) {
                Text(
                    text = stringResource(KMR.strings.tracker_switch_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                val busy = state is KomiTrackerSwitch.State.Running
                Text(stringResource(KMR.strings.tracker_switch_move_to), style = MaterialTheme.typography.titleSmall)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    names.keys.forEachIndexed { index, id ->
                        SegmentedButton(
                            selected = to == id,
                            onClick = { to = id },
                            enabled = !busy,
                            shape = SegmentedButtonDefaults.itemShape(index, names.size),
                        ) { Text(names.getValue(id)) }
                    }
                }

                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(20.dp),
                    ) {
                        when (val s = state) {
                            KomiTrackerSwitch.State.Idle, KomiTrackerSwitch.State.Preparing -> {
                                LoadingIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                            }
                            KomiTrackerSwitch.State.Failed -> {
                                Text(stringResource(KMR.strings.tracker_switch_failed))
                                Button(onClick = { KomiTrackerSwitch.prepare(to) }) {
                                    Text(stringResource(MR.strings.action_retry))
                                }
                            }
                            is KomiTrackerSwitch.State.Ready -> when {
                                s.plan.to != to -> {
                                    LoadingIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                                }
                                !toLoggedIn -> {
                                    Text(stringResource(KMR.strings.tracker_switch_login, toName))
                                    Button(
                                        onClick = {
                                            navigator.push(SettingsScreen(SettingsScreen.Destination.Tracking))
                                        },
                                    ) { Text(stringResource(KMR.strings.quick_trackers)) }
                                }
                                s.plan.toMove.isEmpty() -> {
                                    Text(stringResource(KMR.strings.tracker_switch_nothing, fromName, toName))
                                }
                                else -> {
                                    Text(
                                        text = stringResource(
                                            KMR.strings.tracker_switch_summary,
                                            s.plan.toMove.size,
                                            fromName,
                                            toName,
                                        ),
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                    if (s.plan.alreadyThere > 0) {
                                        Text(
                                            text = stringResource(
                                                KMR.strings.tracker_switch_already,
                                                s.plan.alreadyThere,
                                                toName,
                                            ),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = stringResource(KMR.strings.tracker_switch_use_for_info, toName),
                                            modifier = Modifier.weight(1f),
                                        )
                                        Switch(checked = useForInfo, onCheckedChange = { useForInfo = it })
                                    }
                                    Button(
                                        onClick = {
                                            if (useForInfo) catalogPreferences.dataSource().set(to)
                                            KomiTrackerSwitch.start(s.plan)
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) { Text(stringResource(KMR.strings.tracker_switch_start)) }
                                }
                            }
                            is KomiTrackerSwitch.State.Running -> {
                                Text(
                                    text = stringResource(KMR.strings.tracker_switch_running, s.done, s.total),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                LinearWavyProgressIndicator(
                                    progress = { if (s.total == 0) 0f else s.done.toFloat() / s.total },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Text(
                                    text = stringResource(KMR.strings.tracker_switch_leave),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            is KomiTrackerSwitch.State.Finished -> {
                                Text(
                                    text = stringResource(KMR.strings.tracker_switch_done, s.moved),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                if (s.alreadyThere > 0) {
                                    Text(stringResource(KMR.strings.tracker_switch_already, s.alreadyThere, toName))
                                }
                                if (s.noMatch > 0) Text(stringResource(KMR.strings.tracker_switch_no_match, s.noMatch))
                                if (s.failed > 0) Text(stringResource(KMR.strings.tracker_switch_some_failed, s.failed))
                                Button(
                                    onClick = {
                                        KomiTrackerSwitch.reset()
                                        navigator.pop()
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text(stringResource(MR.strings.action_ok)) }
                            }
                        }
                    }
                }
            }
        }
    }
}
