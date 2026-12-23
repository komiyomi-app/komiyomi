package komiyomi.webview

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.kevinnzou.web.WebViewNavigator
import eu.kanade.presentation.components.DropdownMenu
import eu.kanade.presentation.components.WarningBanner
import eu.kanade.tachiyomi.R
import kotlinx.coroutines.delay
import tachiyomi.i18n.MR
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.math.roundToInt

private const val COVER_TIMEOUT_MS = 10_000L
private val BUTTON_SIZE = 56.dp
private val BUTTON_MARGIN = 16.dp

/**
 * Shows a website like an app of its own: the page fills the screen, and everything of Komiyomi's is
 * in a bottom panel behind a floating button. A cover hides the page until it first appears.
 *
 * @param pageShown the first page is on screen, so the cover can go.
 * @param siteColor colour for the status bar, or null while unknown.
 * @param progress loading progress, or null when nothing is loading.
 * @param webView the page itself; must use the given modifier.
 */
@Composable
fun KomiWebViewFrame(
    title: String?,
    currentUrl: String,
    pageShown: Boolean,
    siteColor: Color?,
    progress: Float?,
    showCloudflareHelp: Boolean,
    navigator: WebViewNavigator,
    blocker: KomiWebBlocker,
    snackbarHostState: SnackbarHostState,
    onClose: () -> Unit,
    onShare: () -> Unit,
    onOpenInBrowser: () -> Unit,
    onClearCookies: () -> Unit,
    webView: @Composable (Modifier) -> Unit,
) {
    var panelOpen by rememberSaveable { mutableStateOf(false) }
    var coverTimedOut by remember { mutableStateOf(false) }
    val covered = !pageShown && !coverTimedOut
    // A slow or broken site must not leave the user stuck behind the cover
    LaunchedEffect(Unit) {
        delay(COVER_TIMEOUT_MS)
        coverTimedOut = true
    }

    val background = MaterialTheme.colorScheme.background
    Box(Modifier.fillMaxSize().background(background)) {
        KomiStatusBarStrip(color = siteColor?.takeUnless { covered } ?: background)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            webView(Modifier.fillMaxSize())

            if (progress != null && !covered) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .align(Alignment.TopCenter),
                )
            }

            if (panelOpen) {
                // Registered only while open, so it comes after (and wins over) the WebView's own handler
                BackHandler { panelOpen = false }
                Box(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) { detectTapGestures { panelOpen = false } },
                )
            }

            ControlsButton(
                visible = !panelOpen && !covered,
                badge = showCloudflareHelp,
                onClick = { panelOpen = true },
            )

            Column(Modifier.align(Alignment.BottomCenter)) {
                SnackbarHost(
                    hostState = snackbarHostState,
                    // Leave room for the button in its usual place
                    modifier = Modifier.padding(bottom = if (panelOpen) 0.dp else BUTTON_SIZE + BUTTON_MARGIN),
                )
                AnimatedVisibility(
                    visible = panelOpen,
                    enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                    exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
                ) {
                    ControlsPanel(
                        title = title,
                        currentUrl = currentUrl,
                        showCloudflareHelp = showCloudflareHelp,
                        navigator = navigator,
                        blocker = blocker,
                        onClose = onClose,
                        onShare = onShare,
                        onOpenInBrowser = onOpenInBrowser,
                        onClearCookies = onClearCookies,
                    )
                }
            }

            AnimatedVisibility(visible = covered, enter = EnterTransition.None, exit = fadeOut()) {
                LoadingCover(url = currentUrl, onClose = onClose)
            }
        }
    }
}

/** Floating button in the bottom corner. Can be dragged away when it covers something on the site. */
@Composable
private fun ControlsButton(visible: Boolean, badge: Boolean, onClick: () -> Unit) {
    var area by remember { mutableStateOf(IntSize.Zero) }
    // Distance from the bottom right corner, zero or negative
    var x by rememberSaveable { mutableFloatStateOf(0f) }
    var y by rememberSaveable { mutableFloatStateOf(0f) }
    val reserved = with(LocalDensity.current) { (BUTTON_SIZE + BUTTON_MARGIN * 2).toPx() }
    val minX by rememberUpdatedState((reserved - area.width).coerceAtMost(0f))
    val minY by rememberUpdatedState((reserved - area.height).coerceAtMost(0f))

    Box(Modifier.fillMaxSize().onSizeChanged { area = it }) {
        AnimatedVisibility(
            visible = visible,
            enter = scaleIn() + fadeIn(),
            exit = scaleOut() + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                // Limited here too: the screen may have been rotated since the drag
                .offset { IntOffset(x.coerceIn(minX, 0f).roundToInt(), y.coerceIn(minY, 0f).roundToInt()) }
                .padding(BUTTON_MARGIN)
                .pointerInput(Unit) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        x = (x + drag.x).coerceIn(minX, 0f)
                        y = (y + drag.y).coerceIn(minY, 0f)
                    }
                },
        ) {
            BadgedBox(badge = { if (badge) Badge() }) {
                FloatingActionButton(onClick = onClick, modifier = Modifier.size(BUTTON_SIZE)) {
                    Icon(Icons.Outlined.Menu, contentDescription = stringResource(KMR.strings.webview_controls))
                }
            }
        }
    }
}

@Composable
private fun ControlsPanel(
    title: String?,
    currentUrl: String,
    showCloudflareHelp: Boolean,
    navigator: WebViewNavigator,
    blocker: KomiWebBlocker,
    onClose: () -> Unit,
    onShare: () -> Unit,
    onOpenInBrowser: () -> Unit,
    onClearCookies: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        // Taps between the buttons must not reach the website
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        Column(Modifier.padding(top = 16.dp, bottom = 8.dp)) {
            Text(
                text = title?.takeIf { it.isNotBlank() } ?: currentUrl.toUri().host.orEmpty(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Text(
                text = currentUrl,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            if (showCloudflareHelp) {
                WarningBanner(
                    textRes = MR.strings.information_cloudflare_help,
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .clip(MaterialTheme.shapes.small),
                )
            }
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                PanelButton(Icons.Outlined.Close, stringResource(MR.strings.action_close), onClose)
                PanelButton(
                    icon = Icons.AutoMirrored.Outlined.ArrowBack,
                    label = stringResource(MR.strings.action_webview_back),
                    onClick = navigator::navigateBack,
                    enabled = navigator.canGoBack,
                )
                PanelButton(
                    icon = Icons.AutoMirrored.Outlined.ArrowForward,
                    label = stringResource(MR.strings.action_webview_forward),
                    onClick = navigator::navigateForward,
                    enabled = navigator.canGoForward,
                )
                PanelButton(
                    icon = Icons.Outlined.Refresh,
                    label = stringResource(MR.strings.action_webview_refresh),
                    onClick = navigator::reload,
                )
                MoreMenu(
                    stringResource(MR.strings.action_share) to onShare,
                    stringResource(MR.strings.action_open_in_browser) to onOpenInBrowser,
                    stringResource(MR.strings.pref_clear_cookies) to onClearCookies,
                )
            }
            KomiWebBlockerBar(blocker, onReload = navigator::reload)
        }
    }
}

@Composable
private fun PanelButton(icon: ImageVector, label: String, onClick: () -> Unit, enabled: Boolean = true) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(icon, contentDescription = label)
    }
}

@Composable
private fun MoreMenu(vararg actions: Pair<String, () -> Unit>) {
    var open by remember { mutableStateOf(false) }
    Box {
        PanelButton(
            icon = Icons.Outlined.MoreVert,
            label = stringResource(MR.strings.action_menu_overflow_description),
            onClick = { open = true },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            actions.forEach { (label, onClick) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        open = false
                        onClick()
                    },
                )
            }
        }
    }
}

/** Komiyomi's own loading page, shown only for the first page of a visit. */
@Composable
private fun LoadingCover(url: String, onClose: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            // The website below must not get these taps
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 32.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_ani),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(72.dp),
            )
            Text(
                text = stringResource(MR.strings.app_name),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            LoadingIndicator()
            Text(
                text = stringResource(KMR.strings.webview_opening, url.toUri().host ?: url),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(
            onClick = onClose,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(BUTTON_MARGIN),
        ) {
            Icon(Icons.Outlined.Close, contentDescription = stringResource(MR.strings.action_close))
        }
    }
}
