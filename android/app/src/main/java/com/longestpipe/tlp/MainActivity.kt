package com.longestpipe.tlp

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import androidx.activity.result.contract.ActivityResultContracts
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.longestpipe.tlp.apps.Essential
import com.longestpipe.tlp.backup.Backup
import com.longestpipe.tlp.safety.CrashGuard
import com.longestpipe.tlp.bridge.ActionRouter
import com.longestpipe.tlp.bridge.BridgeProtocol
import com.longestpipe.tlp.bridge.NativeBridge
import com.longestpipe.tlp.bridge.ParseResult
import com.longestpipe.tlp.inspiration.Inspiration
import com.longestpipe.tlp.capture.PageNoteImport
import com.longestpipe.tlp.sensors.OrientationSource
import com.longestpipe.tlp.sensors.Tilt
import com.longestpipe.tlp.sensors.TiltSettings
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Home activity. Hosts a page from prototype/ in a WebView and adapts it:
 * Home → central junction, Back → close chamber, Apps → native list.
 *
 * The page is chosen by [InterfaceMode]: the classic pipe (default) or an opt-in
 * experiment such as First Metre, which also receives screen-relative tilt and
 * real unlock events through window.TLP.
 *
 * If the WebView is missing or crashes, a native fallback keeps the phone usable.
 */
class MainActivity : ComponentActivity() {

    private var webView: WebView? = null
    private var diag: android.widget.TextView? = null // optional tilt readout (Apps → TILT DIAGNOSTIC)
    private var loadedMode: InterfaceMode? = null
    private var pageReady = false

    // One-shot access to recordings deliberately selected by the user.
    // No folder grant, microphone permission or general WebView file access.
    private var audioSelection: ValueCallback<Array<Uri>>? = null
    private fun answerAudioPicker(files: Array<Uri>? = null) {
        val callback = audioSelection
        audioSelection = null
        callback?.onReceiveValue(files)
    }
    private val audioPicker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { files ->
        val selected = files.filter { it.scheme == "content" }.toTypedArray()
        answerAudioPicker(selected.takeIf { it.isNotEmpty() })
    }
    private inner class AudioChooser : WebChromeClient() {
        override fun onShowFileChooser(
            view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams
        ): Boolean {
            val url = view.url?.let(Uri::parse) ?: return false
            val review = params.mode == FileChooserParams.MODE_OPEN &&
                params.acceptTypes.toList() == listOf("application/json")
            val audio = params.mode == FileChooserParams.MODE_OPEN_MULTIPLE &&
                params.acceptTypes.toList() == listOf("audio/*")
            if (view !== webView || !pageReady || !isOwnOrigin(url) ||
                (!review && !audio) || audioSelection != null) return false
            audioSelection = callback
            try {
                audioPicker.launch(if (review) arrayOf("application/json") else arrayOf("audio/*"))
            } catch (_: android.content.ActivityNotFoundException) {
                answerAudioPicker()
            }
            return true
        }
    }
    private var resumed = false
    private var pendingUnlock = false
    private val airFiles = com.longestpipe.tlp.airs.AirFiles(this) { state ->
        if (pageReady) webView?.evaluateJavascript("window.TLPAirLibrary && TLPAirLibrary.status($state)", null)
    }
    fun importAirs() = airFiles.pick()
    fun exportAirMidi(path: String, title: String) = airFiles.export(path, title)

    private val router by lazy { ActionRouter(this) }
    private val io = Executors.newSingleThreadExecutor()
    private val tiltSource by lazy { OrientationSource(this, ::onTilt) }

    private val assetLoader by lazy {
        WebViewAssetLoader.Builder()
            .setDomain(ASSET_HOST)
            .addPathHandler("/airs/", airFiles)
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            // Today's wallet preview, rendered natively into app-private storage.
            .addPathHandler("/local/", WebViewAssetLoader.InternalStoragePathHandler(this, Inspiration.previewDir(this)))
            .build()
    }

    private val adapterScript by lazy {
        assets.open("tlp/adapter.js").bufferedReader().use { it.readText() }
    }

    // Raw motion for Gyre (MobMuPlat conventions); independent of the landscape tilt.
    private val gyreFeed by lazy {
        com.longestpipe.tlp.sensors.GyreFeed(this) { js -> if (pageReady) webView?.evaluateJavascript(js, null) }
    }

    private val capabilitiesScript by lazy {
        assets.open("tlp/capabilities.js").bufferedReader().use { it.readText() }
            .replace("/*GYRE*/false", gyreFeed.available.toString())
    }

    private val nativeTiltScript by lazy {
        assets.open("tlp/native-tilt.js").bufferedReader().use { it.readText() }
    }

    /** ACTION_USER_PRESENT: sent by the system only when the user unlocks the keyguard. */
    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != Intent.ACTION_USER_PRESENT) return
            pendingUnlock = true
            if (resumed) deliverUnlock()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val filter = IntentFilter(Intent.ACTION_USER_PRESENT)
        if (Build.VERSION.SDK_INT >= 33) {
            // A protected system broadcast: only the system can send it.
            registerReceiver(unlockReceiver, filter, RECEIVER_EXPORTED)
        } else {
            registerReceiver(unlockReceiver, filter)
        }
        if (CrashGuard.onStart(this)) {
            // The home kept crashing on start: stay native until asked to try again.
            showFallback("SAFE MODE · THE HOME SCREEN STOPPED SEVERAL TIMES IN A ROW")
        } else {
            showInstrument()
        }
        onBackPressedDispatcher.addCallback(this) { handleBack() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // Pressing Home while we are the default home app, returning from another app,
        // or tapping the broadcast "time's up" notification.
        if (intent.hasCategory(Intent.CATEGORY_HOME) || intent.getBooleanExtra(EXTRA_JUNCTION, false)) goToJunction()
    }

    override fun onDestroy() {
        answerAudioPicker()
        airFiles.close()
        io.shutdownNow()
        tiltSource.stop()
        gyreFeed.stop()
        try { unregisterReceiver(unlockReceiver) } catch (_: IllegalArgumentException) { }
        webView?.let { (it.parent as? ViewGroup)?.removeView(it); it.destroy() }
        webView = null
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        // The interface may have been switched from the Apps chamber.
        if (webView != null && (loadedMode != InterfaceMode.get(this) || (diag != null) != TiltSettings.diagnostic(this))) {
            showInstrument()
        } else {
            webView?.onResume()
        }
        updateSensors()
        if (pendingUnlock) deliverUnlock()
        refreshWallet() // the hour may have changed, or a skip happened
        scheduleHourly()
        com.longestpipe.tlp.notices.NoticeListener.onChange = { if (resumed) pushNotices() }
        pushNotices()
        pushMakingApps() // apps may have been installed or added to Making since
        com.longestpipe.tlp.morning.Quiet.sync(this)
        com.longestpipe.tlp.morning.Alarm.schedule(this)
        pushMorning()
    }

    // --- The morning: decided here (not by the page), shown by the page --------------------
    private val morningEnds = Runnable { if (resumed) { com.longestpipe.tlp.morning.Quiet.sync(this); pushMorning() } }

    fun pushMorning() {
        ui.removeCallbacks(morningEnds)
        if (!pageReady) return
        val on = com.longestpipe.tlp.morning.Morning.active(this)
        webView?.evaluateJavascript("window.TLP&&TLP.morning&&TLP.morning(${com.longestpipe.tlp.morning.Morning.json(this)})", null)
        if (on) ui.postDelayed(morningEnds, com.longestpipe.tlp.morning.Morning.msUntilEnd(this))
    }

    fun morningStep(stage: String) {
        if (!com.longestpipe.tlp.morning.Morning.advance(this, stage)) Log.i(TAG, "morning step $stage not accepted yet")
        pushMorning()
    }

    /** Installed music-making apps for the Making room: names, packages and 96 px icons. */
    private fun pushMakingApps() {
        if (!pageReady) return
        io.execute {
            val arr = org.json.JSONArray()
            for (e in com.longestpipe.tlp.apps.MakingApps.installed(this)) {
                val o = org.json.JSONObject().put("name", e.label).put("package", e.component.packageName)
                try {
                    val d = packageManager.getApplicationIcon(e.component.packageName)
                    val bmp = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888)
                    val c = android.graphics.Canvas(bmp); d.setBounds(0, 0, 96, 96); d.draw(c)
                    val bytes = java.io.ByteArrayOutputStream().also { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
                    o.put("icon", "data:image/png;base64," + android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP))
                } catch (_: Exception) { }
                arr.put(o)
            }
            runOnUiThread { if (pageReady) webView?.evaluateJavascript("window.TLPMusicRaster&&TLPMusicRaster.makingApps&&TLPMusicRaster.makingApps($arr)", null) }
        }
    }

    /** Real icons of the installed listening apps, for the pump clips in the pub (images only). */
    private fun pushMusicIcons() {
        if (!pageReady) return
        io.execute {
            val out = org.json.JSONObject()
            for (svc in com.longestpipe.tlp.apps.MusicService.entries) {
                try {
                    val d = packageManager.getApplicationIcon(svc.packageName)
                    val bmp = android.graphics.Bitmap.createBitmap(128, 128, android.graphics.Bitmap.Config.ARGB_8888)
                    val c = android.graphics.Canvas(bmp); d.setBounds(0, 0, 128, 128); d.draw(c)
                    val bytes = java.io.ByteArrayOutputStream().also { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
                    out.put(svc.id, "data:image/png;base64," + android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP))
                } catch (_: Exception) { /* not installed: the pump shows a plain badge */ }
            }
            runOnUiThread { if (pageReady) webView?.evaluateJavascript("window.TLPPub&&TLPPub.icons($out)", null) }
        }
    }

    /** Waiting notifications as bubbles in the home's glass tube: labels and counts only, never content. */
    private fun pushNotices() {
        if (!pageReady) return
        val allowed = com.longestpipe.tlp.notices.NoticeListener.allowed(this)
        val json = if (allowed) com.longestpipe.tlp.notices.NoticeRules.pageJson(com.longestpipe.tlp.notices.NoticeListener.groups(this)) else "[]"
        webView?.evaluateJavascript("window.TLPNotices&&TLPNotices.set($json,$allowed)", null)
    }

    // The archive item changes each minute; refresh the wallet then if the home is in front.
    private val ui = android.os.Handler(android.os.Looper.getMainLooper())
    private val hourly = Runnable { if (resumed) { refreshWallet(); scheduleHourly() } }
    private val healthy = Runnable { if (webView != null && pageReady) CrashGuard.markHealthy(this) }

    private fun scheduleHourly() {
        ui.removeCallbacks(hourly)
        val now = System.currentTimeMillis()
        val next = (now / 60_000L + 1) * 60_000L + 500L   // the wallet turns over each minute
        ui.postDelayed(hourly, next - now)
    }

    override fun onPause() {
        resumed = false
        com.longestpipe.tlp.notices.NoticeListener.onChange = null
        // Gyre Lite and the organ must never play on after Home, an app switch or screen lock.
        webView?.evaluateJavascript("window.TLPHost&&TLPHost.stopInstruments()", null)
        snapshotPageStorage()
        ui.removeCallbacks(hourly)
        ui.removeCallbacks(morningEnds)
        tiltSource.stop() // never listen while the home screen is not in front
        gyreFeed.stop()
        webView?.onPause()
        super.onPause()
        com.longestpipe.tlp.backup.AutoBackup.maybe(this) // a copy in Downloads that survives uninstalling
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
            domStorageEnabled = true // the pages save notes to localStorage
            allowFileAccess = false
            allowContentAccess = false
            setGeolocationEnabled(false)
            setSupportMultipleWindows(false)
            javaScriptCanOpenWindowsAutomatically = false
        }
        wv.webViewClient = InstrumentClient()
        wv.webChromeClient = AudioChooser()
        wv.addJavascriptInterface(NativeBridge(::onBridgeMessage), "TLPNative")
        val mode = InterfaceMode.get(this)
        val docStart = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
        if (docStart) {
            // Capability handshake (window.TLPCapabilities) before any page script runs.
            WebViewCompat.addDocumentStartJavaScript(wv, capabilitiesScript, setOf("https://$ASSET_HOST"))
        }
        if (mode.experimental) {
            // Must run before the page's own scripts, or its deviceorientation
            // listener would also receive browser tilt (verified in a headless test).
            if (docStart) {
                WebViewCompat.addDocumentStartJavaScript(wv, nativeTiltScript, setOf("https://$ASSET_HOST"))
            } else {
                Log.w(TAG, "DOCUMENT_START_SCRIPT unsupported; page may also receive browser tilt")
            }
        }
        loadedMode = mode
        pageReady = false
        webView = wv
        val frame = android.widget.FrameLayout(this)
        frame.addView(wv)
        diag = if (TiltSettings.diagnostic(this)) {
            android.widget.TextView(this).apply {
                setTextColor(Ui.HIGHLIGHT); textSize = 10f; typeface = android.graphics.Typeface.MONOSPACE
                setBackgroundColor(android.graphics.Color.argb(170, 0, 0, 0))
                val p = Ui.dp(context, 6f); setPadding(p, p, p, p)
                text = "TILT ${TiltSettings.mode(context).name}\nwaiting for sensor…"
                isClickable = false
            }.also { frame.addView(it, android.widget.FrameLayout.LayoutParams(-2, -2, android.view.Gravity.TOP or android.view.Gravity.START)) }
        } else null
        setContentView(frame)
        wv.loadUrl("https://$ASSET_HOST/assets/${mode.path}")
    }

    private inner class InstrumentClient : WebViewClient() {
        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
            assetLoader.shouldInterceptRequest(request.url)

        // Only our bundled origin may load in the instrument. Everything else is refused.
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
            !isOwnOrigin(request.url)

        override fun onPageFinished(view: WebView, url: String) {
            if (view != webView || !isOwnOrigin(Uri.parse(url))) return
            // Fallback for WebViews without document-start scripts: capabilities
            // are read when a button is pressed, so late injection still works.
            view.evaluateJavascript(capabilitiesScript, null)
            view.evaluateJavascript(adapterScript, null)
            pageReady = true
            ui.removeCallbacks(healthy)
            ui.postDelayed(healthy, CrashGuard.HEALTHY_AFTER_MS)
            if (applyPendingPageRestore()) return // page reloads with the restored data
            importPageNotes()
            updateSensors()
            refreshWallet()
            pushNotices()
            pushMusicIcons()
            pushMakingApps()
            pushMorning()
            if (pendingUnlock && resumed) deliverUnlock()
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

    // --- Tilt and unlock (experimental interfaces only) -------------------------

    private fun reduceMotion(): Boolean =
        Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

    private fun updateSensors() {
        val want = resumed && pageReady && webView != null &&
            loadedMode?.experimental == true && !reduceMotion()
        if (want) tiltSource.start() else tiltSource.stop()
        // Gyre's feed ignores reduce-motion and tilt modes: it is sound input, not animation.
        val gyre = resumed && pageReady && webView != null && loadedMode?.experimental == true
        if (gyre) gyreFeed.start() else gyreFeed.stop()
    }

    private fun onTilt(raw: Tilt, t: Tilt) {
        val wv = webView ?: return
        if (!pageReady) return
        diag?.text = String.format(
            Locale.US, "TILT %s\nraw  β %6.1f  γ %6.1f\nsent β %6.1f  γ %6.1f",
            TiltSettings.mode(this).name, raw.beta, raw.gamma, t.beta, t.gamma,
        )
        wv.evaluateJavascript(
            String.format(Locale.US, "window.TLP&&TLP.orientation&&TLP.orientation(%.1f,%.1f)", t.beta, t.gamma),
            null,
        )
    }

    private fun deliverUnlock() {
        val wv = webView ?: return
        if (!pageReady) return // delivered from onPageFinished instead
        pendingUnlock = false
        if (loadedMode?.experimental != true) return
        wv.evaluateJavascript("window.TLP&&TLP.unlock&&TLP.unlock()", null)
    }

    // --- Wallet (native private archive) ----------------------------------------

    private fun refreshWallet() {
        if (!pageReady || Inspiration.folder(this) == null) return
        io.execute {
            val name = try { Inspiration.preview(this) } catch (e: Exception) { Log.w(TAG, "wallet preview", e); null }
            if (name != null && name.matches(Regex("[A-Za-z0-9._-]+"))) runOnUiThread {
                webView?.evaluateJavascript(
                    "window.TLPHost&&TLPHost.setWalletPreview('https://$ASSET_HOST/local/$name')",
                    null,
                )
            }
        }
    }

    // --- Page storage: kept in backups (web archive, ritual progress, drafts) ------

    private fun snapshotPageStorage() {
        if (!pageReady) return
        webView?.evaluateJavascript(PAGE_STORAGE_JS) { result ->
            io.execute {
                try {
                    val json = org.json.JSONTokener(result ?: return@execute).nextValue() as? String ?: return@execute
                    if (json.length <= 25 * 1024 * 1024) {
                        org.json.JSONObject(json) // validate
                        val tmp = java.io.File(filesDir, "page-storage.json.tmp")
                        tmp.writeText(json)
                        tmp.renameTo(Backup.pageStorageFile(this))
                    }
                } catch (e: Exception) { Log.w(TAG, "page storage snapshot", e) }
            }
        }
    }

    /**
     * After a restore, writes the backed-up page storage into this page's localStorage
     * (overwriting those keys; the current values are saved first) and reloads once.
     */
    private fun applyPendingPageRestore(): Boolean {
        val f = Backup.pendingPageRestore(this)
        if (!f.isFile) return false
        val json = try { f.readText() } catch (_: Exception) { f.delete(); return false }
        f.delete()
        snapshotPageStorage()
        Backup.pageStorageFile(this).takeIf { it.isFile }?.copyTo(Backup.pageStorageBeforeRestore(this), overwrite = true)
        val js = "(function(s){try{var d=JSON.parse(s);for(var k in d){if(typeof d[k]==='string')localStorage.setItem(k,d[k])}return true}catch(e){return false}})(" +
            org.json.JSONObject.quote(json) + ")"
        webView?.evaluateJavascript(js) { ok ->
            android.widget.Toast.makeText(this, if (ok == "true") "HOME DATA RESTORED" else "HOME DATA COULDN'T BE RESTORED", android.widget.Toast.LENGTH_SHORT).show()
            webView?.reload()
        }
        return true
    }

    // --- Notes written in the page before native capture ------------------------

    private fun importPageNotes() {
        webView?.evaluateJavascript(PageNoteImport.COLLECT_JS) { result ->
            io.execute {
                val added = try { PageNoteImport.import(this, PageNoteImport.parse(result)) } catch (e: Exception) { Log.w(TAG, "note import", e); 0 }
                if (added > 0) runOnUiThread {
                    android.widget.Toast.makeText(this, "$added EARLIER NOTE${if (added == 1) "" else "S"} ADDED TO NOTES", android.widget.Toast.LENGTH_SHORT).show()
                }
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
        answerAudioPicker()
        diag = null
        tiltSource.stop()
        pageReady = false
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
        val mode = InterfaceMode.get(this)
        column.addView(Ui.text(this, "TLP / FALLBACK · ${mode.label}", 10f, Ui.DIM))
        column.addView(Ui.text(this, reason, 16f).apply { setPadding(0, pad, 0, pad) })
        column.addView(Ui.button(this, "▦ APPS") { startActivity(Intent(this, AppsActivity::class.java)) })
        column.addView(Ui.button(this, "↻ RELOAD INSTRUMENT") { CrashGuard.markHealthy(this); showInstrument() })
        // Switch to the other capture home in case one page is the problem.
        val other = if (mode == InterfaceMode.HOME_V04) InterfaceMode.HOME_V03 else InterfaceMode.HOME_V04
        column.addView(Ui.button(this, "↩ USE ${other.label}") {
            InterfaceMode.set(this, other)
            showInstrument()
        })
        Essential.entries.forEach { e -> column.addView(Ui.button(this, e.label) { e.open(this) }) }
        setContentView(ScrollView(this).apply { setBackgroundColor(Ui.BLACK); addView(column) })
    }

    private fun isOwnOrigin(uri: Uri): Boolean =
        uri.scheme == "https" && uri.host == ASSET_HOST

    companion object {
        /** Intent extra: show the central junction (used by the broadcast notification). */
        const val EXTRA_JUNCTION = "tlp.junction"
        private const val PAGE_STORAGE_JS =
            "(function(){try{var o={};for(var i=0;i<localStorage.length;i++){var k=localStorage.key(i);o[k]=localStorage.getItem(k)}return JSON.stringify(o)}catch(e){return null}})()"
        private const val TAG = "TLP/Main"
        private const val ASSET_HOST = WebViewAssetLoader.DEFAULT_DOMAIN
    }
}
