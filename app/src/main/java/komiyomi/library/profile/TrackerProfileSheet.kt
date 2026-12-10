package komiyomi.library.profile

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import eu.kanade.presentation.components.AdaptiveSheet
import eu.kanade.tachiyomi.data.track.Tracker
import eu.kanade.tachiyomi.util.system.openInBrowser
import kotlinx.coroutines.CancellationException
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.MR
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.stringResource

/**
 * D4: long-press a tracker chip in the Library. AniList shows avatar, name, counts and
 * mean scores; other trackers show their name and Log out.
 */
@Composable
fun TrackerProfileSheet(
    tracker: Tracker,
    onDismissRequest: () -> Unit,
) {
    val context = LocalContext.current
    var profile by remember { mutableStateOf<TrackerProfile?>(null) }
    var loading by remember { mutableStateOf(TrackerProfileLoader.supportsProfile(tracker)) }
    var confirmLogout by remember { mutableStateOf(false) }

    LaunchedEffect(tracker.id) {
        if (!TrackerProfileLoader.supportsProfile(tracker)) return@LaunchedEffect
        profile = try {
            TrackerProfileLoader.load(tracker)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Tracker profile failed" }
            null
        }
        loading = false
    }

    AdaptiveSheet(onDismissRequest = onDismissRequest) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                val p = profile
                if (p?.avatarUrl != null) {
                    AsyncImage(
                        model = p.avatarUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                } else {
                    Image(
                        painter = painterResource(tracker.getLogo()),
                        contentDescription = null,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(tracker.getLogoColor()))
                            .padding(8.dp),
                    )
                }
                Column {
                    Text(text = p?.name ?: tracker.name, style = MaterialTheme.typography.titleLarge)
                    if (p != null) {
                        Text(
                            text = tracker.name,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            val p = profile
            when {
                loading -> LoadingIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                p != null -> Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Stat(
                        label = stringResource(KMR.strings.profile_anime),
                        count = p.animeCount,
                        meanScore = p.animeMeanScore,
                        modifier = Modifier.weight(1f),
                    )
                    Stat(
                        label = stringResource(KMR.strings.profile_manga),
                        count = p.mangaCount,
                        meanScore = p.mangaMeanScore,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { confirmLogout = true }) {
                    Text(stringResource(MR.strings.logout))
                }
                val url = profile?.url
                if (url != null) {
                    TextButton(onClick = { context.openInBrowser(url) }) {
                        Text(stringResource(KMR.strings.profile_open_on_site))
                    }
                }
            }
        }
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text(stringResource(MR.strings.logout_title, tracker.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        tracker.logout()
                        confirmLogout = false
                        onDismissRequest()
                    },
                ) {
                    Text(stringResource(MR.strings.logout))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmLogout = false }) {
                    Text(stringResource(MR.strings.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun Stat(label: String, count: Int?, meanScore: Double?, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(text = label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Text(
            text = stringResource(KMR.strings.profile_entries, count ?: 0),
            style = MaterialTheme.typography.bodyLarge,
        )
        if (meanScore != null) {
            Text(
                text = stringResource(KMR.strings.profile_mean_score, "%.1f".format(meanScore)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
