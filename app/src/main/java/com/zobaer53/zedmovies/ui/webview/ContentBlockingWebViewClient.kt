package com.zobaer53.zedmovies.ui.webview

import android.graphics.Bitmap
import android.util.Log
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.zobaer53.zedmovies.BuildConfig
import com.zobaer53.zedmovies.domain.model.settings.StreamServer
import io.github.edsuns.adfilter.AdFilter

class MyWebClient(
    private val server: StreamServer = StreamServer.Primary,
    private val pageAccess: (String) -> StreamPageAccess = { StreamPageAccess.Allowed },
    private val onUrlChange: (WebView, String) -> Unit = { _, _ -> },
    private val onPageLoaded: (WebView, String) -> Unit = { _, _ -> },
    private val onRendererGone: (WebView) -> Unit = {},
    private val onLoadStarted: () -> Unit = {},
    private val onMainFrameError: (errorCode: Int) -> Unit = {},
    private val onMainFrameHttpError: (status: Int) -> Unit = {},
    // Server 2 only: one of its own pages that the player doesn't show was requested.
    private val onSitePageBlocked: (WebView, String) -> Unit = { _, _ -> }
) : WebViewClient() {

    private val filter = AdFilter.get()

    override fun shouldInterceptRequest(
        view: WebView?,
        request: WebResourceRequest?
    ): WebResourceResponse? {
        val result = filter.shouldIntercept(view!!, request!!)
        // Debug builds log blocked requests; .maestro/run.sh counts them.
        if (result.shouldBlock && BuildConfig.DEBUG) Log.d("NoFlixAdBlock", "blocked ${result.resourceUrl}")
        return result.resourceResponse
    }

    // The site's ad scripts send the whole page to other domains ("click-under" redirects on a
    // tap). The player only ever needs the title it was opened for, so top-level navigations
    // elsewhere are dropped, and the site's watch page is swapped for the bare player (see
    // streamPageAccess). The site's in-page (pushState) route changes don't come through here:
    // the URL-change callback handles those. The first loadUrl() doesn't either.
    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
        if (request == null || !request.isForMainFrame) return false
        val url = request.url.toString()
        if (server.isSiteUrl(url)) {
            when (val access = pageAccess(url)) {
                StreamPageAccess.Allowed -> return false
                is StreamPageAccess.Redirect -> {
                    // From a site page, go through its saved progress to keep the resume position.
                    if (server.isSiteUrl(view?.url)) {
                        view?.evaluateJavascript(streamOpenPlayerScript(url, access.url, replace = false), null)
                    } else {
                        view?.loadUrl(access.url)
                    }
                    return true
                }
                StreamPageAccess.Blocked ->
                    if (server == StreamServer.Alt && view != null) onSitePageBlocked(view, url)
            }
        }
        if (BuildConfig.DEBUG) Log.d("NoFlixAdBlock", "blocked navigation to $url")
        return true
    }

    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
        onLoadStarted()
        filter.performScript(view, url)
    }

    override fun onPageCommitVisible(view: WebView?, url: String?) {
        injectStreamPageStyle(view, url)
    }

    override fun onPageFinished(view: WebView?, url: String?) {
        injectStreamPageStyle(view, url)
        if (view != null && url != null) onPageLoaded(view, url)
    }

    // Only the page itself: failed images, trackers and blocked ad requests are no reason to hide it.
    override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
        if (request?.isForMainFrame == true && error != null) onMainFrameError(error.errorCode)
    }

    override fun onReceivedHttpError(
        view: WebView?,
        request: WebResourceRequest?,
        errorResponse: WebResourceResponse?
    ) {
        if (request?.isForMainFrame == true && errorResponse != null) {
            onMainFrameHttpError(errorResponse.statusCode)
        }
    }

    override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
        if (view != null && url != null) onUrlChange(view, url)
    }

    // The renderer can die (a Chromium crash, or the system reclaiming its memory). Returning
    // false kills the whole app; returning true keeps it alive, but this WebView is unusable
    // from now on and must be removed and destroyed, which onRendererGone arranges.
    override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
        Log.w("NoFlixWebView", "renderer gone, crashed=${detail?.didCrash()}")
        view?.let(onRendererGone)
        return true
    }

    private fun injectStreamPageStyle(view: WebView?, url: String?) {
        if (server.isSiteUrl(url)) view?.evaluateJavascript(server.pageScript, null)
    }
}

