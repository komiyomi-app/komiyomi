package eu.kanade.presentation.webview

import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.os.Message
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.core.net.toUri
import com.kevinnzou.web.AccompanistWebChromeClient
import com.kevinnzou.web.AccompanistWebViewClient
import com.kevinnzou.web.LoadingState
import com.kevinnzou.web.WebView
import com.kevinnzou.web.rememberWebViewNavigator
import com.kevinnzou.web.rememberWebViewState
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.util.system.getHtml
import eu.kanade.tachiyomi.util.system.setDefaultSettings
import komiyomi.webview.KomiWebBlocker
import komiyomi.webview.KomiWebViewFrame
import komiyomi.webview.readSiteColor
import kotlinx.coroutines.launch
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun WebViewScreenContent(
    onNavigateUp: () -> Unit,
    initialTitle: String?,
    url: String,
    onShare: (String) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onClearCookies: (String) -> Unit,
    headers: Map<String, String> = emptyMap(),
    onUrlChange: (String) -> Unit = {},
) {
    val state = rememberWebViewState(url = url, additionalHttpHeaders = headers)
    val navigator = rememberWebViewNavigator()
    val scope = rememberCoroutineScope()

    var currentUrl by remember { mutableStateOf(url) }
    var showCloudflareHelp by remember { mutableStateOf(false) }

    // KOMI --> ad and redirect blocking (also keeps source headers on the source's own site)
    val blocker = remember { KomiWebBlocker(url, headers) }
    val snackbarHostState = remember { SnackbarHostState() }
    var pageShown by remember { mutableStateOf(false) }
    var siteColor by remember { mutableStateOf<Color?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val blockedUrl = blocker.blockedUrl
    if (blockedUrl != null) {
        val message = stringResource(KMR.strings.webview_blocked, blockedUrl.toUri().host ?: blockedUrl)
        val open = stringResource(KMR.strings.webview_blocked_open)
        LaunchedEffect(blockedUrl) {
            val result = snackbarHostState.showSnackbar(message, open, duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) webViewRef?.let { blocker.open(it, blockedUrl) }
            blocker.onMessageGone(blockedUrl)
        }
    }

    val chromeClient = remember {
        object : AccompanistWebChromeClient() {
            override fun onCreateWindow(
                view: WebView,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message,
            ): Boolean = blocker.onCreateWindow(view, resultMsg)
        }
    }
    // KOMI <--

    val webClient = remember {
        object : AccompanistWebViewClient() {
            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                url?.let {
                    blocker.onPageStarted(it) // KOMI
                    currentUrl = it
                    onUrlChange(it)
                }
            }

            override fun onPageFinished(view: WebView, url: String?) {
                super.onPageFinished(view, url)
                // KOMI -->
                blocker.onPageShown()
                // Also called for an address that only redirects, before the real page has loaded
                if (view.progress == 100) pageShown = true
                view.readSiteColor { siteColor = it }
                // KOMI <--
                scope.launch {
                    val html = view.getHtml()
                    showCloudflareHelp = "window._cf_chl_opt" in html || "Ray ID is" in html
                }
            }

            override fun doUpdateVisitedHistory(
                view: WebView,
                url: String?,
                isReload: Boolean,
            ) {
                super.doUpdateVisitedHistory(view, url, isReload)
                url?.let {
                    currentUrl = it
                    onUrlChange(it)
                }
            }

            // KOMI --> see KomiWebBlocker
            override fun onPageCommitVisible(view: WebView, url: String?) {
                super.onPageCommitVisible(view, url)
                blocker.onPageShown()
                pageShown = true
                view.readSiteColor { siteColor = it }
            }

            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest,
            ): WebResourceResponse? = blocker.interceptRequest(request)

            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest,
            ): Boolean = blocker.onNavigate(view, request)
            // KOMI <--
        }
    }

    // KOMI --> the site fills the screen, Komiyomi's controls are in a bottom panel
    KomiWebViewFrame(
        title = state.pageTitle ?: initialTitle,
        currentUrl = currentUrl,
        pageShown = pageShown,
        siteColor = siteColor,
        progress = when (val loadingState = state.loadingState) {
            is LoadingState.Initializing -> 0f
            is LoadingState.Loading -> loadingState.progress
            is LoadingState.Finished -> null
        },
        showCloudflareHelp = showCloudflareHelp,
        navigator = navigator,
        blocker = blocker,
        snackbarHostState = snackbarHostState,
        onClose = onNavigateUp,
        onShare = { onShare(currentUrl) },
        onOpenInBrowser = { onOpenInBrowser(currentUrl) },
        onClearCookies = { onClearCookies(currentUrl) },
    ) { modifier ->
        // KOMI <--
        WebView(
            state = state,
            modifier = modifier, // KOMI
            navigator = navigator,
            onCreated = { webView ->
                webView.setDefaultSettings()
                // KOMI --> report pop-ups to onCreateWindow instead of replacing the page
                webView.settings.setSupportMultipleWindows(true)
                webViewRef = webView
                // KOMI <--

                // Debug mode (chrome://inspect/#devices)
                if (BuildConfig.DEBUG &&
                    0 != webView.context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE
                ) {
                    WebView.setWebContentsDebuggingEnabled(true)
                }

                headers["user-agent"]?.let {
                    webView.settings.userAgentString = it
                }
            },
            // KOMI -->
            onDispose = {
                webViewRef = null
                blocker.closePopup()
            },
            chromeClient = chromeClient,
            // KOMI <--
            client = webClient,
        )
    }
}
