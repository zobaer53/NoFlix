package com.zobaer53.zedmovies.ui.webview

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.zobaer53.zedmovies.BuildConfig
import com.zobaer53.zedmovies.R
import com.zobaer53.zedmovies.domain.model.settings.StreamServer
import io.github.edsuns.adfilter.AdFilter
import kotlinx.coroutines.delay

// RestrictedApi: addDocumentStartJavaScript is still marked internal in androidx.webkit 1.4.0;
// the public version needs webkit 1.9+, which requires compileSdk 34.
@SuppressLint("SetJavaScriptEnabled", "RequiresFeature", "RestrictedApi")
@Composable
fun VideoWebView(
    url: String,
    tmdbId: Int,
    lifecycleOwner: LifecycleOwner,
    server: StreamServer = StreamServer.Primary,
    // Restarts the player on the other server; null when there is no other one.
    onSwitchServer: (() -> Unit)? = null,
    onEpisodeOpened: (StreamEpisode) -> Unit = {},
    onWatchProgress: (String) -> Unit = {}
) {
    val filter = AdFilter.get()
    val filterViewModel = filter.viewModel
    var isFullScreen by remember { mutableStateOf(false) }
    val activity = LocalActivity.current
    var webView by remember { mutableStateOf<WebView?>(null) }
    var customView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var pageUrl by remember { mutableStateOf(url) }
    // Whether pageUrl has been shown, rather than only being the URL the player started with.
    var pageShown by remember { mutableStateOf(false) }
    var clearHistoryOnShowPage by remember { mutableStateOf<Int?>(null) }
    var fileChooserCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    // The brightness and volume buttons over the player, added to the window by an effect below.
    var levelOverlay by remember { mutableStateOf<PlayerLevelOverlay?>(null) }
    val currentOnEpisodeOpened by rememberUpdatedState(onEpisodeOpened)
    val currentOnWatchProgress by rememberUpdatedState(onWatchProgress)
    // Bumped to replace a WebView whose renderer died; see onRendererGone below.
    var webViewGeneration by remember { mutableIntStateOf(0) }
    var rendererCrashes by remember { mutableIntStateOf(0) }
    // The site's own id for this title when it is an anime (see streamAnimeId), and when the
    // title's show page last opened, to tell the site's redirect from a later tap on a link.
    var animeId by remember { mutableStateOf<Int?>(null) }
    var showPageOpenedAt by remember { mutableStateOf(0L) }
    // When pages were last blocked, to stop a site redirect that comes back on every reload.
    val recentBlocks = remember { ArrayDeque<Long>() }
    // Why the page can't be used (no internet, site down, too slow), shown instead of it. The
    // site's own pages say "Not Found" for a plain network failure, and its buttons browse the site.
    val online by rememberIsOnline()
    val currentOnline by rememberUpdatedState(online)
    var loadError by remember { mutableStateOf<PlayerLoadError?>(null) }
    var pageLoading by remember { mutableStateOf(false) }
    // Bumped by every page load, to restart the time limit for it.
    var loadToken by remember { mutableIntStateOf(0) }
    // The stall prompt: offered once, when a loaded player page never reports a playing video.
    var playerPageLoads by remember { mutableIntStateOf(0) }
    var playbackStarted by remember { mutableStateOf(false) }
    var stallPromptDone by remember { mutableStateOf(false) }
    var showStallPrompt by remember { mutableStateOf(false) }

    // The player's "Upload .srt / .vtt" button is an <input type="file">, which a WebView only
    // opens through onShowFileChooser. Any file type is offered: Android has no MIME type for
    // .srt/.ass, so the input's accept list would grey out the files it asks for. The callback
    // must always be answered (null on cancel), or the input stops responding.
    val fileChooser = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        fileChooserCallback?.onReceiveValue(uri?.let { arrayOf(it) })
        fileChooserCallback = null
    }

    // Whether a player page or full-screen video is shown (not the TV show page).
    fun playerShown() = customView != null || server.isWatchUrl(pageUrl)

    // Videos (watch pages and full-screen players) play in landscape; every other page is
    // a phone layout, so it's locked to portrait. Unlocking instead would leave the app
    // sideways after Back while the phone is still held that way from watching.
    // The brightness and volume buttons follow the same condition. The overlay is only told
    // about a change: assigning the same value again would show the buttons again, and the
    // site's in-page routes call this on every URL change.
    fun updatePlayerChrome() {
        val playerShown = playerShown()
        activity?.requestedOrientation = if (playerShown) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        val showLevels = playerShown && loadError == null
        levelOverlay?.let { if (it.playerPage != showLevels) it.playerPage = showLevels }
    }

    // Starts the page again, from the last page that was shown.
    fun retryLoad() {
        loadError = null
        webView?.loadUrl(pageUrl)
    }

    // The brightness and volume buttons live in the window's decorView, above the Compose
    // content and above a full-screen custom view (see onShowCustomView). They sit outside
    // key(webViewGeneration), so a WebView replaced after a renderer crash keeps them. This
    // effect runs after the first composition, so a page callback can have called
    // updatePlayerChrome() while there was no overlay yet: the initial value is read here.
    DisposableEffect(activity) {
        val decor = activity?.window?.decorView as? FrameLayout
        if (activity == null || decor == null) return@DisposableEffect onDispose { }
        val overlay = PlayerLevelOverlay(activity, PlayerLevelController(activity))
        decor.addView(
            overlay,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        overlay.playerPage = playerShown() && loadError == null
        levelOverlay = overlay
        onDispose {
            // A player restarted on the other server must not leave its full-screen video behind.
            customView?.let(decor::removeView)
            if (levelOverlay === overlay) levelOverlay = null
            overlay.release()
            decor.removeView(overlay)
        }
    }

    fun hideCustomView() {
        (activity?.window?.decorView as? FrameLayout)?.removeView(customView)
        customView = null
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
        isFullScreen = false
        updatePlayerChrome()
    }

    // Back from an episode goes to its show page. Playback can start straight on an episode,
    // and auto-advance adds a history entry per episode, so plain goBack() would step through
    // earlier episodes first. A freshly loaded show page drops the history behind it.
    fun openShowPage(view: WebView, episode: StreamEpisode) {
        val history = view.copyBackForwardList()
        val previousUrl = history.getItemAtIndex(history.currentIndex - 1)?.url
        if (isStreamShowUrl(previousUrl, episode.tvShowId)) {
            view.goBack()
        } else {
            clearHistoryOnShowPage = episode.tvShowId
            view.loadUrl(buildStreamShowUrl(episode.tvShowId, episode.season))
        }
    }

    // A page the player doesn't show (see streamPageAccess) was opened in place, most likely
    // through the site's own links: step back to the page before it. The history only lists the
    // new entry after the URL-change callback, so this runs a frame later. With no page shown
    // yet, the site sent the start page somewhere else, so there's nothing to play.
    fun leaveBlockedPage(view: WebView, blockedUrl: String) {
        if (BuildConfig.DEBUG) Log.d("NoFlixAdBlock", "blocked page $blockedUrl")
        // Already given up on the page: emptying it below is reported here as well.
        if (loadError == PlayerLoadError.Unavailable) return
        val now = SystemClock.elapsedRealtime()
        while (recentBlocks.isNotEmpty() && now - recentBlocks.first() > BLOCK_LOOP_WINDOW_MS) {
            recentBlocks.removeFirst()
        }
        recentBlocks.addLast(now)
        // The site sends the page back to the blocked route every time: going back or reloading
        // would only repeat it, so close the player instead of reloading forever.
        val isLooping = recentBlocks.size > MAX_BLOCKS_IN_WINDOW
        view.post {
            if (webView !== view) return@post
            if (server == StreamServer.Alt) {
                if (pageShown && isAltStreamTitlePage(blockedUrl, tmdbId)) {
                    // Its Back button: close the player, without showing the title page.
                    view.visibility = View.INVISIBLE
                    activity?.finish()
                } else {
                    // The site sent the player elsewhere (home, "not found"), as for a title it
                    // doesn't have. Say so, and don't leave that page running behind the message.
                    loadError = PlayerLoadError.Unavailable
                    view.stopLoading()
                    view.loadUrl("about:blank")
                }
                return@post
            }
            when {
                isLooping -> activity?.let {
                    Log.w("NoFlixWebView", "player page keeps leaving for a blocked page")
                    Toast.makeText(it, R.string.player_page_unavailable, Toast.LENGTH_LONG).show()
                    it.finish()
                }
                view.canGoBack() -> view.goBack()
                pageShown -> view.loadUrl(pageUrl)
                else -> activity?.let {
                    Toast.makeText(it, R.string.player_page_unavailable, Toast.LENGTH_LONG).show()
                    it.finish()
                }
            }
        }
    }

    BackHandler {
        val view = webView
        val episode = parseStreamEpisode(pageUrl)
        when {
            loadError != null -> activity?.finish()
            customView != null -> hideCustomView()
            // Server 2 has no show page, and its history only steps back through episodes.
            server == StreamServer.Alt -> activity?.finish()
            view != null && episode != null -> openShowPage(view, episode)
            view?.canGoBack() == true -> view.goBack()
            else -> activity?.finish()
        }
    }

    // An anime's show page is moved by the site itself to its anime route, under an id of its
    // own. Only that first move, made right after the title's show page opened, is accepted.
    fun adoptAnimeRoute(url: String) {
        if (animeId != null || !isStreamShowUrl(pageUrl, tmdbId)) return
        val id = streamAnimeId(url) ?: return
        if (SystemClock.elapsedRealtime() - showPageOpenedAt > ANIME_REDIRECT_WINDOW_MS) return
        animeId = id
    }

    fun pageAccess(url: String): StreamPageAccess {
        adoptAnimeRoute(url)
        return server.pageAccess(url, tmdbId, animeId)
    }

    // A dead renderer leaves its WebView unusable: drop it and build a new one on the page
    // that was open. A page that keeps crashing the renderer closes the player instead.
    fun onRendererGone() {
        if (customView != null) hideCustomView()
        rendererCrashes++
        if (rendererCrashes > MAX_RENDERER_RECOVERIES) {
            activity?.let {
                Toast.makeText(it, R.string.player_renderer_crashed, Toast.LENGTH_LONG).show()
                it.finish()
            }
        } else {
            webViewGeneration++
        }
    }

    // The brightness and volume buttons are hidden behind an error.
    LaunchedEffect(loadError) { updatePlayerChrome() }

    // A page that starts loading and never finishes gets a way out; if it finishes later, the
    // error goes away by itself (see onPageLoaded).
    LaunchedEffect(loadToken, pageLoading) {
        if (!pageLoading) return@LaunchedEffect
        delay(PAGE_LOAD_LIMIT_MS)
        if (loadError == null) loadError = PlayerLoadError.Slow
    }

    // No video 25 s after a player page loaded: suggest the other server, once per playback.
    // The banner can't be seen over full-screen video, so the wait starts again on leaving it.
    LaunchedEffect(playerPageLoads, customView != null) {
        if (playerPageLoads == 0 || onSwitchServer == null || customView != null) return@LaunchedEffect
        delay(STALL_LIMIT_MS)
        if (playbackStarted || stallPromptDone || loadError != null || !server.isWatchUrl(pageUrl)) {
            return@LaunchedEffect
        }
        // Server 1's embedded players (another company's frame) can't report playback.
        webView?.evaluateJavascript(EMBEDDED_PLAYER_CHECK) { embedded ->
            if (embedded != "true" && !playbackStarted && !stallPromptDone && customView == null) {
                stallPromptDone = true
                showStallPrompt = true
            }
        }
    }

    // Back online after a failed load: try again without making the user press the button.
    var wasOffline by remember { mutableStateOf(false) }
    LaunchedEffect(online) {
        if (!online) {
            wasOffline = true
        } else if (wasOffline) {
            wasOffline = false
            if (loadError != null) retryLoad()
        }
    }

    // Add filter list subscriptions on first installation (once, not per WebView).
    LaunchedEffect(Unit) {
        if (!filter.hasInstallation) {
            val map = mapOf(
                "AdGuard Base" to "https://filters.adtidy.org/extension/chromium/filters/2.txt",
                "EasyPrivacy Lite" to "https://filters.adtidy.org/extension/chromium/filters/118_optimized.txt",
                "AdGuard Tracking Protection" to "https://filters.adtidy.org/extension/chromium/filters/3.txt",
                "AdGuard Annoyances" to "https://filters.adtidy.org/extension/chromium/filters/14.txt",
                "AdGuard Chinese" to "https://filters.adtidy.org/extension/chromium/filters/224.txt",
                "NoCoin Filter List" to "https://filters.adtidy.org/extension/chromium/filters/242.txt"
            )
            for ((key, value) in map) {
                val subscription = filterViewModel.addFilter(key, value)
                filterViewModel.download(subscription.id)
            }
        }
    }

    // Clear the cache when the filters change; the page has to be reloaded to apply them.
    DisposableEffect(lifecycleOwner) {
        val observer = Observer<Any> { webView?.clearCache(false) }
        filterViewModel.onDirty.observe(lifecycleOwner, observer)
        onDispose { filterViewModel.onDirty.removeObserver(observer) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    key(webViewGeneration) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
                    WebView.setWebContentsDebuggingEnabled(true)
                }
                WebView(context).apply {
                    // AndroidView's default is wrap-content, for which Chromium resolves CSS
                    // viewport units (vh, dvh) to 0: Server 2's menus then collapse to nothing.
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )

                    // Setup AdblockAndroid for this WebView.
                    filter.setupWebView(this)

                    // Enable JavaScript and other settings
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        mediaPlaybackRequiresUserGesture = false
                        // Never auto-darken the site (setForceDark is a no-op from targetSdk 33).
                        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                            WebSettingsCompat.setAlgorithmicDarkeningAllowed(this, false)
                        }
                        cacheMode =WebSettings.LOAD_DEFAULT
                    }
                    if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                        WebViewCompat.addDocumentStartJavaScript(
                            this, server.documentStartScript, server.originRules
                        )
                        // Keeps ad scripts out of the other players the site embeds.
                        WebViewCompat.addDocumentStartJavaScript(
                            this, server.frameDocumentStartScript, setOf("*")
                        )
                    }
                    // Only the stream site's own origin gets the bridge object.
                    if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
                        WebViewCompat.addWebMessageListener(
                            this, STREAM_BRIDGE_NAME, server.originRules
                        ) { _, message, _, isMainFrame, _ ->
                            if (isMainFrame) {
                                message.data?.let {
                                    if (parsePlaybackActiveSignal(it) != null) {
                                        playbackStarted = true
                                        showStallPrompt = false
                                    }
                                    currentOnWatchProgress(it)
                                }
                            }
                        }
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                            val decor = activity?.window?.decorView as? FrameLayout
                            if (view == null || decor == null || customView != null) {
                                callback?.onCustomViewHidden()
                                return
                            }
                            // Enter fullscreen mode here. The video goes just below the
                            // brightness and volume buttons, which stay on top of it.
                            val overlayIndex = levelOverlay?.let { decor.indexOfChild(it) } ?: -1
                            decor.addView(
                                view,
                                overlayIndex,
                                FrameLayout.LayoutParams(
                                    FrameLayout.LayoutParams.MATCH_PARENT,
                                    FrameLayout.LayoutParams.MATCH_PARENT
                                )
                            )
                            customView = view
                            customViewCallback = callback
                            isFullScreen = true
                            updatePlayerChrome()
                        }

                        override fun onHideCustomView() {
                            // Exit fullscreen mode here
                            hideCustomView()
                        }

                        override fun onShowFileChooser(
                            webView: WebView?,
                            filePathCallback: ValueCallback<Array<Uri>>?,
                            fileChooserParams: FileChooserParams?
                        ): Boolean {
                            // Only one picker at a time: cancel a request that is still open.
                            fileChooserCallback?.onReceiveValue(null)
                            fileChooserCallback = filePathCallback
                            return try {
                                fileChooser.launch("*/*")
                                true
                            } catch (e: ActivityNotFoundException) {
                                fileChooserCallback = null
                                false
                            }
                        }
                    }

                    webViewClient = MyWebClient(
                        server = server,
                        onSitePageBlocked = { view, blockedUrl -> leaveBlockedPage(view, blockedUrl) },
                        pageAccess = { pageAccess(it) },
                        onUrlChange = onUrlChange@{ view, newUrl ->
                            when (val access = pageAccess(newUrl)) {
                                StreamPageAccess.Allowed -> Unit
                                // The document-start script turns the site's links to its watch
                                // page into the bare player before they open; this catches any
                                // that slip through, replacing the watch page in the history.
                                is StreamPageAccess.Redirect -> {
                                    view.evaluateJavascript(
                                        streamOpenPlayerScript(newUrl, access.url, replace = true), null
                                    )
                                    return@onUrlChange
                                }
                                StreamPageAccess.Blocked -> {
                                    leaveBlockedPage(view, newUrl)
                                    return@onUrlChange
                                }
                            }
                            if (isStreamShowUrl(newUrl, tmdbId) && (!pageShown || !isStreamShowUrl(pageUrl, tmdbId))) {
                                showPageOpenedAt = SystemClock.elapsedRealtime()
                            }
                            pageUrl = newUrl
                            pageShown = true
                            updatePlayerChrome()
                            parseStreamEpisode(newUrl)?.let { currentOnEpisodeOpened(it) }
                        },
                        onPageLoaded = { view, loadedUrl ->
                            pageLoading = false
                            if (server.isWatchUrl(loadedUrl)) playerPageLoads++
                            // The page can come from the cache while the device is offline: its
                            // own requests then fail and it shows a misleading "not found".
                            if (!currentOnline) {
                                loadError = PlayerLoadError.NoInternet
                            } else if (loadError == PlayerLoadError.Slow) {
                                loadError = null
                            }
                            val showId = clearHistoryOnShowPage
                            if (showId != null && isStreamShowUrl(loadedUrl, showId)) {
                                view.clearHistory()
                                clearHistoryOnShowPage = null
                            }
                        },
                        onRendererGone = { onRendererGone() },
                        onLoadStarted = {
                            pageLoading = true
                            loadToken++
                        },
                        onMainFrameError = { code ->
                            pageLoading = false
                            playerLoadError(code, currentOnline)?.let { loadError = it }
                        },
                        onMainFrameHttpError = { status ->
                            playerHttpError(status, currentOnline)?.let { loadError = it }
                        }
                    )
                    webView = this

                    // The current page: the start URL, or where a crashed WebView was.
                    loadUrl(pageUrl)
                }
            },
            onRelease = { view ->
                if (webView === view) webView = null
                view.destroy()
            }
        )
    }
    if (showStallPrompt && loadError == null && onSwitchServer != null && server.isWatchUrl(pageUrl)) {
        PlayerStallPrompt(
            server = server,
            onSwitch = { onSwitchServer() },
            onDismiss = { showStallPrompt = false },
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
    loadError?.let { error ->
        PlayerLoadErrorScreen(
            error = error,
            server = server,
            onSwitchServer = onSwitchServer,
            onRetry = { retryLoad() },
            onClose = { activity?.finish() }
        )
    }
    }
}

private const val MAX_RENDERER_RECOVERIES = 3
private const val MAX_BLOCKS_IN_WINDOW = 3
private const val BLOCK_LOOP_WINDOW_MS = 15_000L
private const val ANIME_REDIRECT_WINDOW_MS = 10_000L
private const val PAGE_LOAD_LIMIT_MS = 30_000L
private const val STALL_LIMIT_MS = 25_000L
private const val EMBEDDED_PLAYER_CHECK = "!!document.querySelector('iframe[data-testid=player-iframe]')"
