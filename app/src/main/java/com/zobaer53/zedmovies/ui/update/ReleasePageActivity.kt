package com.zobaer53.zedmovies.ui.update

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import com.zobaer53.zedmovies.BuildConfig
import com.zobaer53.zedmovies.R
import com.zobaer53.zedmovies.domain.model.update.AppVersion
import com.zobaer53.zedmovies.domain.model.update.ReleaseLinks
import com.zobaer53.zedmovies.domain.repository.AppUpdateRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * NoFlix's GitHub release page, shown when GitHub limits the update check, so the user can still
 * pick the APK there. Tapping it starts the app's own download (progress and Install are in
 * Settings) and closes the page. No other page can be opened from it.
 */
@AndroidEntryPoint
class ReleasePageActivity : ComponentActivity() {

    @Inject
    lateinit var appUpdateRepository: AppUpdateRepository

    private var webView: WebView? = null

    // JavaScript is what lists the release's files on GitHub's page.
    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)

        val progress = ProgressBar(this)
        val page = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = ReleasePageClient(progress)
        }
        webView = page

        val root = FrameLayout(this).apply {
            addView(page, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(progress, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER))
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.updatePadding(bars.left, bars.top, bars.right, bars.bottom)
            WindowInsetsCompat.CONSUMED
        }
        setContentView(root)

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (page.canGoBack()) page.goBack() else finish()
                }
            }
        )
        page.loadUrl(ReleaseLinks.LATEST)
    }

    override fun onDestroy() {
        webView?.let {
            (it.parent as? FrameLayout)?.removeView(it)
            it.destroy()
        }
        webView = null
        super.onDestroy()
    }

    private fun download(url: String) {
        val release = ReleaseLinks.releaseForApkUrl(url) ?: return
        val installed = AppVersion.parse(BuildConfig.VERSION_NAME)
        // Android refuses to install an older version over a newer one.
        if (installed != null && release.version <= installed) {
            Toast.makeText(this, R.string.update_up_to_date, Toast.LENGTH_LONG).show()
            return
        }
        appUpdateRepository.downloadRelease(release)
        finish()
    }

    private inner class ReleasePageClient(private val progress: View) : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            if (!request.isForMainFrame) return false
            val url = request.url.toString()
            if (ReleaseLinks.isReleasePage(url)) return false
            download(url)
            return true
        }

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            progress.isVisible = true
        }

        override fun onPageFinished(view: WebView, url: String) {
            progress.isVisible = false
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            finish()
            return true
        }
    }
}
