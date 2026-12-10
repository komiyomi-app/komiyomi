package komiyomi.onboarding

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.StringResource
import eu.kanade.presentation.more.onboarding.OnboardingStep
import eu.kanade.presentation.more.settings.screen.SettingsTrackingScreen
import eu.kanade.presentation.track.components.TrackLogoIcon
import eu.kanade.tachiyomi.data.track.Tracker
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.data.track.anilist.AnilistApi
import eu.kanade.tachiyomi.data.track.bangumi.BangumiApi
import eu.kanade.tachiyomi.data.track.myanimelist.MyAnimeListApi
import eu.kanade.tachiyomi.data.track.shikimori.ShikimoriApi
import eu.kanade.tachiyomi.data.track.simkl.SimklApi
import eu.kanade.tachiyomi.util.system.openInBrowser
import komiyomi.trackeronly.AnilistImportDialog
import tachiyomi.i18n.MR
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Step 1: a short hello. */
internal class KomiWelcomeStep : OnboardingStep {
    override val isComplete = true

    @Composable
    override fun Content() {
        StepText(
            title = stringResource(KMR.strings.onboarding_welcome_title),
            body = stringResource(KMR.strings.onboarding_welcome_body),
        ) {
            val colors = MaterialTheme.colorScheme
            FeatureRow(
                Icons.Outlined.Explore,
                stringResource(KMR.strings.onboarding_feature_discover),
                colors.primaryContainer,
                colors.onPrimaryContainer,
            )
            FeatureRow(
                Icons.Outlined.CollectionsBookmark,
                stringResource(KMR.strings.onboarding_feature_track),
                colors.tertiaryContainer,
                colors.onTertiaryContainer,
            )
            FeatureRow(
                Icons.Outlined.PlayCircle,
                stringResource(KMR.strings.onboarding_feature_play),
                colors.secondaryContainer,
                colors.onSecondaryContainer,
            )
        }
    }
}

/** Step 2: one short screen on why trackers matter. */
internal class KomiWhyTrackersStep : OnboardingStep {
    override val isComplete = true

    @Composable
    override fun Content() {
        StepText(
            title = stringResource(KMR.strings.onboarding_why_title),
            body = stringResource(KMR.strings.onboarding_why_body),
        )
    }
}

/**
 * Step 3: pick a tracker and log in, or continue as guest.
 * Login reuses the same flows as Settings → Tracking. Guest mode never needs a login.
 */
internal class KomiChooseTrackerStep(
    private val onContinueAsGuest: () -> Unit,
) : OnboardingStep {
    // Guest is always allowed, so "Next" is never blocked.
    override val isComplete = true

    @Composable
    override fun Content() {
        val context = LocalContext.current
        val trackerManager = remember { Injekt.get<TrackerManager>() }
        var loginDialog by remember { mutableStateOf<Pair<Tracker, StringResource>?>(null) }
        // K13: offer the AniList list import once logged in.
        val anilistLoggedIn by trackerManager.aniList.isLoggedInFlow.collectAsState(trackerManager.aniList.isLoggedIn)
        var showAnilistImport by remember { mutableStateOf(false) }
        if (showAnilistImport) AnilistImportDialog(onDismissRequest = { showAnilistImport = false })

        // Only public services that cover anime and/or manga (see BLUEPRINT §4.1).
        val options = remember {
            listOf<Pair<Tracker, () -> Unit>>(
                trackerManager.aniList to {
                    context.openInBrowser(AnilistApi.authUrl(), forceDefaultBrowser = true)
                },
                trackerManager.myAnimeList to {
                    context.openInBrowser(MyAnimeListApi.authUrl(), forceDefaultBrowser = true)
                },
                trackerManager.kitsu to { loginDialog = trackerManager.kitsu to MR.strings.email },
                trackerManager.shikimori to {
                    context.openInBrowser(ShikimoriApi.authUrl(), forceDefaultBrowser = true)
                },
                trackerManager.bangumi to {
                    context.openInBrowser(BangumiApi.authUrl(), forceDefaultBrowser = true)
                },
                trackerManager.simkl to {
                    context.openInBrowser(SimklApi.authUrl(), forceDefaultBrowser = true)
                },
                trackerManager.mangaUpdates to {
                    loginDialog = trackerManager.mangaUpdates to MR.strings.username
                },
            )
        }

        loginDialog?.let { (tracker, uNameRes) ->
            SettingsTrackingScreen.TrackingLoginDialog(
                tracker = tracker,
                uNameStringRes = uNameRes,
                onDismissRequest = { loginDialog = null },
            )
        }

        var showOthers by rememberSaveable { mutableStateOf(false) }
        val (spotlight, spotlightLogin) = options.first()
        val others = options.drop(1)

        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(KMR.strings.onboarding_track_headline),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
            )
            Text(
                text = stringResource(KMR.strings.onboarding_track_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SpotlightCard(tracker = spotlight, onLogin = spotlightLogin)
            OtherTrackersCard(
                others = others,
                expanded = showOthers,
                onToggle = { showOthers = !showOthers },
            )
            if (anilistLoggedIn) {
                FilledTonalButton(
                    onClick = { showAnilistImport = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(KMR.strings.import_anilist_title))
                }
            }
            TextButton(
                onClick = onContinueAsGuest,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(KMR.strings.onboarding_continue_as_guest))
            }
            Text(
                text = stringResource(KMR.strings.onboarding_guest_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 2A: AniList on its own in a coloured card with one big login button. */
@Composable
private fun SpotlightCard(tracker: Tracker, onLogin: () -> Unit) {
    val loggedIn by tracker.isLoggedInFlow.collectAsState(tracker.isLoggedIn)
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                TrackLogoIcon(tracker)
                Column(Modifier.weight(1f)) {
                    Text(
                        text = tracker.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(KMR.strings.onboarding_recommended) +
                            " · " +
                            stringResource(KMR.strings.onboarding_anilist_scope),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            if (loggedIn) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null)
                    Text(stringResource(KMR.strings.onboarding_logged_in), fontWeight = FontWeight.SemiBold)
                }
            } else {
                Button(
                    onClick = onLogin,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                ) {
                    Text(
                        stringResource(KMR.strings.onboarding_login_with, tracker.name),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
            }
        }
    }
}

/** The other trackers, folded behind a stack of their logos until tapped. */
@Composable
private fun OtherTrackersCard(
    others: List<Pair<Tracker, () -> Unit>>,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy((-12).dp)) {
                    others.take(3).forEach { (tracker, _) ->
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color(tracker.getLogoColor()))
                                .padding(4.dp),
                        ) {
                            Image(painterResource(tracker.getLogo()), contentDescription = null)
                        }
                    }
                }
                Text(
                    text = stringResource(KMR.strings.onboarding_more_trackers, others.size),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 12.dp),
                )
                Icon(
                    Icons.Filled.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.rotate(rotation),
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    others.forEach { (tracker, login) ->
                        TrackerRow(tracker = tracker, onLogin = login)
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackerRow(tracker: Tracker, onLogin: () -> Unit) {
    val loggedIn by tracker.isLoggedInFlow.collectAsState(tracker.isLoggedIn)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TrackLogoIcon(tracker)
        Column(modifier = Modifier.weight(1f)) {
            Text(text = tracker.name, style = MaterialTheme.typography.titleSmall)
        }
        if (loggedIn) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = stringResource(KMR.strings.onboarding_logged_in),
                tint = MaterialTheme.colorScheme.primary,
            )
        } else {
            OutlinedButton(onClick = onLogin, contentPadding = PaddingValues(horizontal = 14.dp)) {
                Text(stringResource(MR.strings.login))
            }
        }
    }
}

@Composable
private fun StepText(title: String, body: String, extra: @Composable ColumnScope.() -> Unit = {}) {
    Column(
        modifier = Modifier.padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(text = title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(
            text = body,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        extra()
    }
}

/** An icon in a rounded coloured square, then one short line. */
@Composable
private fun FeatureRow(icon: ImageVector, text: String, container: Color, content: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(container),
        ) {
            Icon(icon, contentDescription = null, tint = content)
        }
        Text(text = text, style = MaterialTheme.typography.titleSmall)
    }
}
