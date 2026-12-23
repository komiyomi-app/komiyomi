package komiyomi.webview

import android.graphics.Bitmap
import android.net.Uri
import android.os.Message
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.ByteArrayInputStream

/**
 * Ad and redirect blocking for one open WebView page. Both switches are remembered for all sites.
 *
 * - Ads: requests to services in [KomiAdHosts] get an empty answer.
 * - Redirects: pop-ups to other sites, and jumps to another site that didn't come from a tap, are
 *   stopped. The user can still open them from the message ([blockedUrl]).
 *
 * The first page may redirect freely, since manga and anime sites often move to a new address.
 */
@Stable
class KomiWebBlocker(startUrl: String, private val headers: Map<String, String>) {

    private val preferenceStore: PreferenceStore = Injekt.get()
    private val blockAdsPref = preferenceStore.getBoolean("komi_webview_block_ads", true)
    private val blockRedirectsPref = preferenceStore.getBoolean("komi_webview_block_redirects", true)

    var blockAds by mutableStateOf(blockAdsPref.get())
        private set
    var blockRedirects by mutableStateOf(blockRedirectsPref.get())
        private set

    /** Ad requests stopped on the page being shown. */
    var adsBlocked by mutableIntStateOf(0)
        private set

    /** The last address that was stopped, until the message about it is gone. */
    var blockedUrl by mutableStateOf<String?>(null)
        private set

    private val sourceHost = startUrl.toUri().host

    // Read on the WebView's network thread too
    @Volatile
    private var pageSite = siteOf(startUrl.toUri())

    /** True while a page the user asked for is still finding its final address. */
    private var allowRedirects = true

    private var popup: WebView? = null

    /** Reload the page afterwards, so ads disappear or come back. */
    fun toggleAds() {
        blockAds = !blockAds
        blockAdsPref.set(blockAds)
    }

    fun toggleRedirects() {
        blockRedirects = !blockRedirects
        blockRedirectsPref.set(blockRedirects)
    }

    fun onPageStarted(url: String) {
        pageSite = siteOf(url.toUri())
        synchronized(this) { adsBlocked = 0 }
    }

    /** The page is on screen: from here on, leaving the site needs a tap. */
    fun onPageShown() {
        allowRedirects = false
    }

    /** An empty answer for an ad request, or null to load it normally. Called off the main thread. */
    fun interceptRequest(request: WebResourceRequest): WebResourceResponse? {
        if (!blockAds || request.isForMainFrame) return null
        if (!KomiAdHosts.matches(request.url.host) || siteOf(request.url) == pageSite) return null
        synchronized(this) { adsBlocked++ }
        return WebResourceResponse(
            "text/plain",
            "utf-8",
            204,
            "Blocked",
            emptyMap(),
            ByteArrayInputStream(ByteArray(0)),
        )
    }

    /** Decides about a page change. True = handled here, the WebView must not load it itself. */
    fun onNavigate(view: WebView, request: WebResourceRequest): Boolean {
        val url = request.url
        when (url.scheme?.lowercase()) {
            "http", "https" -> Unit
            "intent" -> return true
            "about", "blob", "data", "javascript" -> return false
            // market://, tg:// and other app links
            else -> return blockRedirects
        }
        if (!request.isForMainFrame) return false

        val leavesSite = siteOf(url) != pageSite
        if (leavesSite && !allowRedirects) {
            val tapped = request.hasGesture() && !request.isRedirect
            if ((blockRedirects && !tapped) || isAd(url)) {
                blockedUrl = url.toString()
                return true
            }
            allowRedirects = true
        }

        // Source headers may hold login data: only send them to the source itself
        if (isSource(url) && url.toString() != view.url) {
            view.loadUrl(url.toString(), headers)
            return true
        }
        return false
    }

    /**
     * A page wants a new window (`window.open`, `target="_blank"`). The WebView only tells the address
     * once a window exists, so a hidden one catches it. Allowed pages then open in [main].
     */
    fun onCreateWindow(main: WebView, resultMsg: Message): Boolean {
        val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
        closePopup()
        val hidden = WebView(main.context)
        popup = hidden
        hidden.webViewClient = object : WebViewClient() {
            private var done = false

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                handle(request.url)
                return true
            }

            // Forms sent to a new window skip the call above
            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                url?.let { handle(it.toUri()) }
            }

            private fun handle(url: Uri) {
                if (done || (url.scheme != "http" && url.scheme != "https")) return
                done = true
                hidden.stopLoading()
                // Not from inside its own callback
                main.post { if (popup === hidden) closePopup() }

                if (siteOf(url) != pageSite && (blockRedirects || isAd(url))) {
                    blockedUrl = url.toString()
                } else {
                    open(main, url.toString())
                }
            }
        }
        transport.webView = hidden
        resultMsg.sendToTarget()
        return true
    }

    /** Opens [url] because the user wants it, even if it was blocked before. */
    fun open(view: WebView, url: String) {
        allowRedirects = true
        if (isSource(url.toUri())) view.loadUrl(url, headers) else view.loadUrl(url)
    }

    fun onMessageGone(url: String) {
        if (blockedUrl == url) blockedUrl = null
    }

    fun closePopup() {
        popup?.destroy()
        popup = null
    }

    private fun isAd(url: Uri) = blockAds && KomiAdHosts.matches(url.host)

    private fun isSource(url: Uri) = url.host.equals(sourceHost, ignoreCase = true)

    /** "example.co.uk" for "https://www.example.co.uk/page", so subdomains count as the same site. */
    private fun siteOf(url: Uri): String? =
        // The domain list is read from a file: without it, compare full addresses
        runCatching { url.toString().toHttpUrlOrNull()?.topPrivateDomain() }.getOrNull() ?: url.host
}
