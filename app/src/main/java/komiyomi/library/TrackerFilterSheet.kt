package komiyomi.library

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.data.track.Tracker
import eu.kanade.tachiyomi.data.track.TrackerManager
import komiyomi.library.profile.TrackerProfileSheet
import komiyomi.ui.KomiBottomSheet
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.TriState
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Library tracker filter (D4), opened from one top-bar button instead of a row of chips.
 * Pick a tracker = show only entries tracked there (applies to Anime and Manga);
 * "All titles" clears it. The person icon opens that tracker's profile sheet.
 * Uses the library's existing "Tracked" filter preferences, so the filter sheet stays in sync.
 */
private fun filterPref(prefs: LibraryPreferences, tracker: Tracker, manga: Boolean): Preference<TriState> {
    val id = tracker.id.toInt()
    return if (manga) prefs.filterTrackedManga(id) else prefs.filterTrackedAnime(id)
}

/** Logged-in trackers, and which one (if any) the library is filtered by. */
@Composable
fun rememberTrackerFilterState(isManga: Boolean): Pair<List<Tracker>, Tracker?> {
    val trackerManager = remember { Injekt.get<TrackerManager>() }
    val prefs = remember { Injekt.get<LibraryPreferences>() }
    val trackers by trackerManager.loggedInTrackersFlow().collectAsState(trackerManager.loggedInTrackers())
    val active by remember(trackers, isManga) {
        if (trackers.isEmpty()) {
            flowOf(null)
        } else {
            combine(trackers.map { t -> filterPref(prefs, t, isManga).changes() }) { states ->
                trackers.getOrNull(states.indexOfFirst { it == TriState.ENABLED_IS })
            }
        }
    }.collectAsState(null)
    return trackers to active
}

@Composable
fun TrackerFilterSheet(isManga: Boolean, onDismissRequest: () -> Unit) {
    val prefs = remember { Injekt.get<LibraryPreferences>() }
    val (trackers, active) = rememberTrackerFilterState(isManga)
    var profileTracker by remember { mutableStateOf<Tracker?>(null) }

    fun select(tracker: Tracker?) {
        trackers.forEach { other ->
            val value = if (other == tracker) TriState.ENABLED_IS else TriState.DISABLED
            filterPref(prefs, other, manga = false).set(value)
            filterPref(prefs, other, manga = true).set(value)
        }
    }

    KomiBottomSheet(onDismissRequest = onDismissRequest) {
        Text(
            text = stringResource(KMR.strings.library_tracker_filter),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
        )
        FilterRow(
            selected = active == null,
            label = stringResource(KMR.strings.library_tracker_all),
            icon = {
                Icon(Icons.Outlined.LibraryBooks, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            },
            onClick = { select(null) },
        )
        trackers.forEach { tracker ->
            FilterRow(
                selected = active == tracker,
                label = tracker.name,
                icon = {
                    Image(
                        painter = painterResource(tracker.getLogo()),
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                    )
                },
                iconBackground = Color(tracker.getLogoColor()),
                onClick = { select(tracker) },
                trailing = {
                    IconButton(onClick = { profileTracker = tracker }) {
                        Icon(
                            Icons.Outlined.AccountCircle,
                            contentDescription = stringResource(KMR.strings.library_tracker_profile),
                        )
                    }
                },
            )
        }
        Box(Modifier.padding(bottom = 16.dp))
    }

    profileTracker?.let { tracker ->
        TrackerProfileSheet(tracker = tracker, onDismissRequest = { profileTracker = null })
    }
}

@Composable
private fun FilterRow(
    selected: Boolean,
    label: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    iconBackground: Color = MaterialTheme.colorScheme.secondaryContainer,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconBackground),
        ) { icon() }
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f),
        )
        trailing()
    }
}
