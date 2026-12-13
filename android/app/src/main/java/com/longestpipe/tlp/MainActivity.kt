package com.longestpipe.tlp

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.webkit.WebViewAssetLoader
import com.longestpipe.tlp.apps.Essential
import com.longestpipe.tlp.bridge.ActionRouter
import com.longestpipe.tlp.bridge.BridgeProtocol
import com.longestpipe.tlp.bridge.NativeBridge
import com.longestpipe.tlp.bridge.ParseResult

/**
 * Home activity. Hosts prototype/index.html in a WebView and adapts it:
 * Home → central junction, Back → close chamber, Apps → native list.
 * If the WebView is missing or crashes, a native fallback keeps the phone usable.
 */
class MainActivity : ComponentActivity() {

    private var webView: WebView? = null
    private val router by lazy { ActionRouter(this) }

    private val assetLoader by lazy {
        WebViewAssetLoader.Builder()
            .setDomain(ASSET_HOST)
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()
    }

    private val adapterScript by lazy {
        assets.open("tlp/adapter.js").bufferedReader().use { it.readText() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showInstrument()
        onBackPressedDispatcher.addCallback(this) { handleBack() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // Pressing Home while we are the default home app, or returning from another app.
        if (intent.hasCategory(Intent.CATEGORY_HOME)) goToJunction()
    }

    override fun onDestroy() {
        webView?.let { (it.parent as? ViewGroup)?.removeView(it); it.destroy() }
        webView = null
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        webView?.onResume()
    }

    override fun onPause() {
        webView?.onPause()
        super.onPause()
    }

    // --- Instrument (WebView) -------------------------------------------------

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    private fun showInstrument() {
        releaseWebView()
        val wv = try {
            WebView(this)
        } catch (e: RuntimeException) {
            // WebView provider missing, disabled or mid-update.
            Log.e(TAG, "WebView unavailable", e)
            showFallback("WEBVIEW UNAVAILABLE")
            return
        }
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)
        wv.setBackgroundColor(Ui.BLACK)
        wv.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true // the prototype saves notes to localStorage
            allowFileAccess = false
            allowContentAccess = false
            setGeolocationEnabled(false)
            setSupportMultipleWindows(false)
            javaScriptCanOpenWindowsAutomatically = false
        }
        wv.webViewClient = InstrumentClient()
        wv.addJavascriptInterface(NativeBridge(::onBridgeMessage), "TLPNative")
        webView = wv
        setContentView(wv)
        wv.loadUrl(START_URL)
    }

    private inner class InstrumentClient : WebViewClient() {
        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
            assetLoader.shouldInterceptRequest(request.url)

        // Only our bundled origin may load in the instrument. Everything else is refused.
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
            !isOwnOrigin(request.url)

        override fun onPageFinished(view: WebView, url: String) {
            if (isOwnOrigin(Uri.parse(url))) view.evaluateJavascript(adapterScript, null)
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (request.isForMainFrame) showFallback("INSTRUMENT FAILED TO LOAD")
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            Log.e(TAG, "renderer gone, crash=${detail.didCrash()}")
            if (view == webView) showFallback("INSTRUMENT STOPPED")
            return true // never let a renderer crash take the home app down with it
        }
    }

    private fun onBridgeMessage(json: String) {
        // @JavascriptInterface runs on a binder thread; act on the main thread.
        runOnUiThread {
            val current = webView?.url?.let(Uri::parse)
            if (current == null || !isOwnOrigin(current)) {
                Log.w(TAG, "bridge call from unexpected origin ignored")
                return@runOnUiThread
            }
            when (val r = BridgeProtocol.parse(json)) {
                is ParseResult.Accepted -> router.route(r.action)
                is ParseResult.Rejected -> Log.w(TAG, "bridge message rejected: ${r.reason}")
            }
        }
    }

    // --- Home / Back ----------------------------------------------------------

    private fun goToJunction() {
        val wv = webView
        if (wv == null) {
            showInstrument() // a Home press is a natural moment to retry after a failure
            return
        }
        wv.evaluateJavascript("window.TLPHost && TLPHost.home()", null)
    }

    private fun handleBack() {
        val wv = webView ?: return leaveIfNotHome()
        wv.evaluateJavascript("!!(window.TLPHost && TLPHost.back())") { handled ->
            if (handled != "true") leaveIfNotHome()
        }
    }

    /** As the default home app, Back on the pipe does nothing. Opened as a normal app, it leaves. */
    private fun leaveIfNotHome() {
        if (!isDefaultHome()) moveTaskToBack(true)
    }

    private fun isDefaultHome(): Boolean {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        @Suppress("DEPRECATION")
        val resolved = packageManager.resolveActivity(home, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
        return resolved?.activityInfo?.packageName == packageName
    }

    // --- Fallback -------------------------------------------------------------

    private fun releaseWebView() {
        val wv = webView ?: return
        webView = null
        (wv.parent as? ViewGroup)?.removeView(wv)
        // Destroy outside any WebView callback that may still be on the stack.
        window.decorView.post { wv.destroy() }
    }

    private fun showFallback(reason: String) {
        releaseWebView()
        val pad = Ui.dp(this, 12f)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            setBackgroundColor(Ui.BLACK)
        }
        column.addView(Ui.text(this, "TLP / FALLBACK", 10f, Ui.DIM))
        column.addView(Ui.text(this, reason, 16f).apply { setPadding(0, pad, 0, pad) })
        column.addView(Ui.button(this, "▦ APPS") { startActivity(Intent(this, AppsActivity::class.java)) })
        column.addView(Ui.button(this, "↻ RELOAD INSTRUMENT") { showInstrument() })
        Essential.entries.forEach { e -> column.addView(Ui.button(this, e.label) { e.open(this) }) }
        setContentView(ScrollView(this).apply { setBackgroundColor(Ui.BLACK); addView(column) })
    }

    private fun isOwnOrigin(uri: Uri): Boolean =
        uri.scheme == "https" && uri.host == ASSET_HOST

    private companion object {
        const val TAG = "TLP/Main"
        const val ASSET_HOST = WebViewAssetLoader.DEFAULT_DOMAIN
        const val START_URL = "https://$ASSET_HOST/assets/index.html"
    }
}
