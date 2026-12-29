package app.reelbox

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.inputmethod.InputMethodManager
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import android.speech.RecognizerIntent
import android.view.KeyEvent
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import android.graphics.drawable.ColorDrawable
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.view.View
import android.view.ViewTreeObserver
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import java.security.MessageDigest
import android.app.AlertDialog
import android.widget.EditText
import android.text.InputType
import android.text.InputFilter
import android.text.TextWatcher
import android.text.Editable
import android.view.inputmethod.EditorInfo
import android.view.WindowManager

/**
 * Shows the Reelbox interface (web/Reelbox.html) in a WebView.
 * Playback, the library cache and "open in VLC" go through the ReelboxApp bridge.
 */
class MainActivity : ComponentActivity() {

    private lateinit var web: WebView
    private var imeShown = false
    private var webGone = false
    // the start screen stays up until the page says it's ready (or 2.5 seconds at most)
    @Volatile private var pageReady = false
    private val startedAt = System.currentTimeMillis()
    private var netCb: ConnectivityManager.NetworkCallback? = null
    private var fileCallback: ValueCallback<Array<Uri>>? = null

    /** The player tells the page what was watched (history, "continue watching", current channel). */
    private val onPlayed: (String) -> Unit = { played ->
        if (::web.isInitialized && !webGone) web.post {
            web.evaluateJavascript("window.ReelboxNative && ReelboxNative.onPlayed(${JSONObject.quote(played)})", null)
        }
    }

    /** Voice search: Android's speech input, the result goes to the page's search */
    private val voiceLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val t = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() ?: return@registerForActivityResult
        if (!webGone) web.evaluateJavascript("window.ReelboxNative && ReelboxNative.onVoice && ReelboxNative.onVoice(${JSONObject.quote(t)})", null)
    }
    private fun voiceIntent(lang: String? = null, prompt: String = "Search StreamMe") = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
        .also { i -> if (!lang.isNullOrEmpty()) { i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang); i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang) } }
    private fun hasVoice(): Boolean = try {
        @Suppress("DEPRECATION") packageManager.queryIntentActivities(voiceIntent(), 0).isNotEmpty()
    } catch (_: Exception) { false }
    private fun startVoice(lang: String? = null, prompt: String = "Search StreamMe") {
        try { voiceLauncher.launch(voiceIntent(lang, prompt)) } catch (_: Exception) {
            Toast.makeText(this, "Voice search isn't available on this device", Toast.LENGTH_SHORT).show()
        }
    }

    // the Search / microphone key on TV remotes
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && (event.keyCode == KeyEvent.KEYCODE_SEARCH || event.keyCode == KeyEvent.KEYCODE_VOICE_ASSIST) && hasVoice()) {
            startVoice(); return true
        }
        return super.dispatchKeyEvent(event)
    }

    /* ---------- backup files ---------- */
    private var pendingSave: String? = null
    private val saveLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val text = pendingSave; pendingSave = null
        if (uri == null || text == null) return@registerForActivityResult
        try {
            contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }
            Toast.makeText(this, "Backup saved", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) { Toast.makeText(this, "Couldn't save the backup", Toast.LENGTH_LONG).show() }
    }

    /* ---------- reminders need notifications (asked once, Android 13+) ---------- */
    private var askedNotif = false
    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    private fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && !askedNotif && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            askedNotif = true; notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun js(code: String) { if (::web.isInitialized && !webGone) web.post { if (!webGone) web.evaluateJavascript(code, null) } }

    /* ---------- Android TV: typing into the page's boxes ---------- */
    private var textDlg: AlertDialog? = null
    /** the page gets every change as you type ("live"), then how it ended: done / next / search / go, or cancel (Back) */
    private fun textDialog(o: JSONObject) {
        if (textDlg?.isShowing == true) return
        val id = o.optString("id"); val orig = o.optString("value"); val action = o.optString("action", "done")
        val multi = o.optBoolean("multi")
        fun send(v: String, state: String) =
            js("window.ReelboxNative && ReelboxNative.onTextEdit && ReelboxNative.onTextEdit(${JSONObject.quote(id)}, ${JSONObject.quote(v)}, ${JSONObject.quote(state)})")
        val d = resources.displayMetrics.density
        val edit = EditText(this).apply {
            val cls = when (o.optString("type")) {
                "password" -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                "number" -> InputType.TYPE_CLASS_NUMBER
                "url" -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
                "email" -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                else -> InputType.TYPE_CLASS_TEXT
            }
            inputType = if (multi) cls or InputType.TYPE_TEXT_FLAG_MULTI_LINE else cls
            if (multi) { minLines = 3; maxLines = 6 }
            imeOptions = when (action) {
                "next" -> EditorInfo.IME_ACTION_NEXT; "search" -> EditorInfo.IME_ACTION_SEARCH; "go" -> EditorInfo.IME_ACTION_GO
                else -> EditorInfo.IME_ACTION_DONE
            }
            val max = o.optInt("max"); if (max > 0) filters = arrayOf(InputFilter.LengthFilter(max))
            hint = o.optString("hint")
            setText(orig); setSelection(text.length)
            minWidth = (440 * d).toInt()
        }
        val box = FrameLayout(this).apply { val p = (22 * d).toInt(); setPadding(p, (6 * d).toInt(), p, 0); addView(edit) }
        var ended = false
        fun end(state: String) { if (ended) return; ended = true; send(if (state == "cancel") orig else edit.text.toString(), state) }
        val dlg = AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(o.optString("label").ifEmpty { "Type" })
            .setView(box)
            .setPositiveButton(when (action) { "next" -> "Next"; "search" -> "Search"; "go" -> "Go"; else -> "OK" }) { _, _ -> end(action) }
            .setNegativeButton("Cancel") { _, _ -> end("cancel") }
            .create()
        dlg.setOnDismissListener { end("cancel"); textDlg = null }
        edit.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) { if (!ended) send(s?.toString() ?: "", "live") }
        })
        edit.setOnEditorActionListener { _, actionId, ev ->
            val enter = ev != null && ev.keyCode == KeyEvent.KEYCODE_ENTER && ev.action == KeyEvent.ACTION_DOWN
            if (multi && enter) false
            else if (actionId != EditorInfo.IME_NULL || enter) { end(action); dlg.dismiss(); true }
            else false
        }
        dlg.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        dlg.setOnShowListener {
            edit.requestFocus()
            edit.postDelayed({ (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(edit, 0) }, 150)
        }
        textDlg = dlg
        dlg.show()
    }

    /* ---------- updates: download the new APK from GitHub and hand it to Android's installer ---------- */
    private fun downloadAndInstall(url: String, name: String) {
        try {
            if (Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
                js("window.ReelboxNative && ReelboxNative.onUpdate && ReelboxNative.onUpdate('permission', 0)")
                runOnUiThread { try { startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))) } catch (_: Exception) {} }
                return
            }
            val dir = File(cacheDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
            val f = File(dir, name.replace(Regex("[^\\w.-]"), "_"))
            var u = URL(url)
            var c: HttpURLConnection
            var hops = 0
            while (true) {
                c = u.openConnection() as HttpURLConnection
                c.instanceFollowRedirects = false; c.connectTimeout = 15_000; c.readTimeout = 30_000
                val code = c.responseCode
                if (code in 300..399 && hops++ < 6) { u = URL(u, c.getHeaderField("Location")); c.disconnect(); continue }
                if (code !in 200..299) throw IOException("HTTP $code")
                break
            }
            val total = c.contentLengthLong
            var got = 0L; var last = -1
            c.inputStream.use { inp ->
                f.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = inp.read(buf); if (n < 0) break
                        out.write(buf, 0, n); got += n
                        if (total > 0) { val pct = (got * 100 / total).toInt(); if (pct != last && pct % 5 == 0) { last = pct; js("window.ReelboxNative && ReelboxNative.onUpdate && ReelboxNative.onUpdate('progress', $pct)") } }
                    }
                }
            }
            c.disconnect()
            val uri = FileProvider.getUriForFile(this, "$packageName.files", f)
            runOnUiThread {
                startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        } catch (_: Exception) {
            js("window.ReelboxNative && ReelboxNative.onUpdate && ReelboxNative.onUpdate('failed', 0)")
        }
    }

    // a reminder notification was tapped while the app was open
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val open = openKeyOf(intent) ?: return
        js("window.ReelboxNative && ReelboxNative.openKey && ReelboxNative.openKey(${JSONObject.quote(open)})")
    }

    /** what to open: a channel or title from a notification, a page from a shortcut, or the TV's setup link (streamme://setup?h=…&c=…) */
    private fun openKeyOf(i: Intent?): String? {
        i ?: return null
        i.getStringExtra("open")?.let { return it }
        val d = i.data ?: return null
        // the home screen's Continue watching row: straight back into a film or episode
        if (d.scheme == "streamme" && d.host == "play") return d.getQueryParameter("key")?.let { k -> "play:$k" }
        if (d.scheme == "streamme" && d.host == "setup") {
            val h = d.getQueryParameter("h") ?: return null; val c = d.getQueryParameter("c") ?: ""
            return "setup:$h|$c"
        }
        return null
    }

    /* ---------- set up a TV from a phone ---------- */
    private var setup: SetupServer? = null
    override fun onStop() { super.onStop(); if (isFinishing) { setup?.stop(); setup = null } }

    private val filePicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        fileCallback?.onReceiveValue(if (uri != null) arrayOf(uri) else null)
        fileCallback = null
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        WebView.setWebContentsDebuggingEnabled(true) // lets you inspect the page from a PC (chrome://inspect)

        val root = FrameLayout(this).apply { setBackgroundColor(Color.parseColor("#0A0A0D")) }
        web = WebView(this).apply {
            setBackgroundColor(Color.parseColor("#0A0A0D"))
            isFocusable = true
            isFocusableInTouchMode = true
        }
        root.addView(web, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        setContentView(root)
        keepStartScreen()
        watchNetwork()
        Cast.init(this)
        Cast.onState = { json -> js("window.ReelboxNative && ReelboxNative.onCast && ReelboxNative.onCast(${JSONObject.quote(json)})") }

        // keep the page clear of the status bar, navigation bar and camera cut-outs
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            // tell the page when the on-screen keyboard opens or closes (on a TV, Back closes it without the page knowing)
            val ime = insets.isVisible(WindowInsetsCompat.Type.ime())
            if (ime != imeShown) { imeShown = ime; js("window.ReelboxNative && ReelboxNative.onKeyboard && ReelboxNative.onKeyboard($ime)") }
            WindowInsetsCompat.CONSUMED
        }

        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            allowFileAccess = true
            allowFileAccessFromFileURLs = true
            // The page is a local file: this lets it read your provider's server directly (no CORS limits)
            allowUniversalAccessFromFileURLs = true
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            mediaPlaybackRequiresUserGesture = false
            loadWithOverviewMode = true
            useWideViewPort = true
            setSupportZoom(false)
            builtInZoomControls = false
            textZoom = 100
        }
        web.addJavascriptInterface(Bridge(), "ReelboxApp")

        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url
                if (url.scheme == "file") return false
                return try {
                    startActivity(Intent(Intent.ACTION_VIEW, url)); true
                } catch (_: Exception) {
                    true
                }
            }

            // Android closed the page's process to free memory while the app was in the background
            // (or it crashed): build the page again instead of letting the whole app close
            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                if (webGone) return true
                webGone = true
                try { (view.parent as? ViewGroup)?.removeView(view); view.destroy() } catch (_: Throwable) {}
                recreate()
                return true
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(view: WebView, callback: ValueCallback<Array<Uri>>, params: WebChromeClient.FileChooserParams): Boolean {
                fileCallback?.onReceiveValue(null)
                fileCallback = callback
                return try {
                    filePicker.launch("*/*"); true
                } catch (_: Exception) {
                    fileCallback = null; false
                }
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                web.evaluateJavascript("(window.ReelboxBack && ReelboxBack()) ? 'yes' : 'no'") { r ->
                    if (r == null || !r.contains("yes")) finish()
                }
            }
        })

        val open = openKeyOf(intent)
        web.loadUrl("file:///android_asset/Reelbox.html" + if (open != null) "#open=" + Uri.encode(open) else "")
        web.requestFocus()
        PlaySession.onPlayed = onPlayed
    }

    override fun onResume() {
        super.onResume()
        if (!webGone) { web.onResume(); web.removeCallbacks(tellNetwork); web.postDelayed(tellNetwork, 600) }   // back in the app: tell the page how the network is now
    }

    override fun onPause() {
        if (!webGone) web.onPause()
        super.onPause()
    }

    /** Keeps the start screen (the StreamMe sun) up until the page is ready, instead of an empty dark screen. */
    private fun keepStartScreen() {
        val content = findViewById<View>(android.R.id.content)
        content.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (!pageReady && System.currentTimeMillis() - startedAt < 2500) return false
                content.viewTreeObserver.removeOnPreDrawListener(this)
                window.setBackgroundDrawable(ColorDrawable(Color.parseColor("#0A0A0D")))
                return true
            }
        })
    }

    /** Tells the page when the network comes and goes, so it can say you're offline. */
    private fun online(): Boolean = try {
        val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    } catch (_: Exception) { true }
    private val tellNetwork = Runnable { js("window.ReelboxNative && ReelboxNative.onNetwork && ReelboxNative.onNetwork(${online()})") }
    private fun watchNetwork() {
        val cm = getSystemService(CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            // wait a moment: switching from Wi-Fi to mobile data loses one network just before the other arrives
            override fun onAvailable(network: Network) { web.removeCallbacks(tellNetwork); web.postDelayed(tellNetwork, 1500) }
            override fun onLost(network: Network) { web.removeCallbacks(tellNetwork); web.postDelayed(tellNetwork, 1500) }
            override fun onBlockedStatusChanged(network: Network, blocked: Boolean) { web.removeCallbacks(tellNetwork); web.postDelayed(tellNetwork, 800) }
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) { web.removeCallbacks(tellNetwork); web.postDelayed(tellNetwork, 800) }
        }
        try {
            if (Build.VERSION.SDK_INT >= 24) cm.registerDefaultNetworkCallback(cb)
            else cm.registerNetworkCallback(NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), cb)
            netCb = cb
        } catch (_: Exception) {}
    }

    override fun onDestroy() {
        setup?.stop(); setup = null
        if (Cast.onState != null) Cast.onState = null
        netCb?.let { try { (getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager).unregisterNetworkCallback(it) } catch (_: Exception) {} }
        netCb = null
        if (PlaySession.onPlayed === onPlayed) PlaySession.onPlayed = null
        if (!webGone) {
            (web.parent as? ViewGroup)?.removeView(web)
            web.destroy()
        }
        super.onDestroy()
    }

    private fun cacheFile(key: String): File {
        val hash = MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(File(filesDir, "cache").apply { mkdirs() }, "$hash.json")
    }

    /** Methods the web page can call (window.ReelboxApp.*) */
    inner class Bridge {
        @JavascriptInterface
        fun isTv(): Boolean = this@MainActivity.isTvDevice()

        @JavascriptInterface
        fun hasVoice(): Boolean = this@MainActivity.hasVoice()

        @JavascriptInterface
        fun saveFile(name: String, text: String) {
            runOnUiThread { pendingSave = text; try { saveLauncher.launch(name) } catch (_: Exception) { pendingSave = null } }
        }

        @JavascriptInterface
        fun remind(json: String) {
            try { Reminders.set(this@MainActivity, json) } catch (_: Exception) {}
            runOnUiThread { askNotifications() }
        }

        /** a link (a trailer on YouTube, a bug report on GitHub) in the app that opens it */
        @JavascriptInterface
        fun openLink(url: String): Boolean {
            if (!url.startsWith("https://")) return false
            val i = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return try { startActivity(i); true } catch (_: Exception) { false }
        }

        /** a trailer: that exact video (the provider's YouTube ID) in the YouTube app (TV or phone), else on youtube.com */
        /** Start with the TV box: "ok", "askOverlay" or "unavailable" */
        @JavascriptInterface
        fun setBootStart(on: Boolean): String = BootStart.set(this@MainActivity, on)

        @JavascriptInterface
        fun askOverlay() { runOnUiThread { try { startActivity(BootStart.overlayIntent(this@MainActivity)) } catch (_: Exception) {} } }

        /** what the home-screen widget shows */
        @JavascriptInterface
        fun setWidget(json: String) { try { WidgetData.save(this@MainActivity, json) } catch (_: Exception) {} }

        @JavascriptInterface
        fun isMetered(): Boolean = Diag.isMetered(this@MainActivity)

        /** a hardware HEVC (H.265) decoder: HEVC channel versions can go first */
        @JavascriptInterface
        fun hevc(): Boolean = try {
            android.media.MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS).codecInfos.any { ci ->
                !ci.isEncoder && ci.supportedTypes.any { it.equals("video/hevc", true) } &&
                    (if (Build.VERSION.SDK_INT >= 29) ci.isHardwareAccelerated else !ci.name.startsWith("OMX.google.") && !ci.name.startsWith("c2.android."))
            }
        } catch (_: Exception) { false }

        @JavascriptInterface
        fun diag(): String = try { Diag.report(this@MainActivity) } catch (_: Exception) { "{}" }

        @JavascriptInterface
        fun copyText(text: String) {
            runOnUiThread {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("StreamMe", text))
                Toast.makeText(this@MainActivity, "Copied", Toast.LENGTH_SHORT).show()
            }
        }

        /* downloads to watch without a connection (phones and tablets) */
        @JavascriptInterface
        fun download(json: String): Boolean = try { Downloads.add(this@MainActivity, json).also { if (it) runOnUiThread { askNotifications() } } } catch (e: Exception) { Diag.log(this@MainActivity, "download: ${e.message}"); false }

        /** multi-view (Beta): two to four channels at once, in the app's own screen */
        @JavascriptInterface
        fun multiView(json: String) {
            MultiSession.payload = json
            MultiSession.onWatch = { key -> runOnUiThread { js("window.ReelboxNative && ReelboxNative.openKey && ReelboxNative.openKey(${JSONObject.quote(key)})") } }
            runOnUiThread { try { startActivity(Intent(this@MainActivity, MultiViewActivity::class.java)) } catch (e: Exception) { Diag.log(this@MainActivity, "multiview: ${e.message}") } }
        }

        /** recordings (Beta): see Recorder */
        @JavascriptInterface
        fun record(json: String): Boolean = try { Recorder.add(this@MainActivity, json).also { if (it) runOnUiThread { askNotifications() } } } catch (e: Exception) { Diag.log(this@MainActivity, "record: ${e.message}"); false }

        @JavascriptInterface
        fun recordings(): String = try { Recorder.list(this@MainActivity) } catch (_: Exception) { "[]" }

        @JavascriptInterface
        fun removeRecording(id: String) { try { Recorder.remove(this@MainActivity, id) } catch (_: Exception) {} }

        @JavascriptInterface
        fun stopRecording(id: String) { try { Recorder.stop(this@MainActivity, id) } catch (_: Exception) {} }

        @JavascriptInterface
        fun recUsb(): Boolean = Recorder.hasUsb(this@MainActivity)

        @JavascriptInterface
        fun downloads(): String = try { Downloads.list(this@MainActivity) } catch (_: Exception) { "[]" }

        @JavascriptInterface
        fun removeDownload(key: String) { try { Downloads.remove(this@MainActivity, key) } catch (_: Exception) {} }

        @JavascriptInterface
        fun retryDownload(key: String) { try { Downloads.retry(this@MainActivity, key) } catch (_: Exception) {} }

        @JavascriptInterface
        fun freeSpace(): Long = Downloads.freeBytes(this@MainActivity)

        /** what StreamMe keeps on the device, in bytes */
        @JavascriptInterface
        fun storage(): String = try {
            fun size(f: java.io.File): Long = if (!f.exists()) 0 else if (f.isFile) f.length() else (f.listFiles()?.sumOf { size(it) } ?: 0)
            org.json.JSONObject()
                .put("library", size(File(filesDir, "cache")))
                .put("pictures", size(cacheDir) - size(File(cacheDir, "updates")))
                .put("downloads", Downloads.usedBytes(this@MainActivity))
                .put("free", Downloads.freeBytes(this@MainActivity))
                .toString()
        } catch (_: Exception) { "{}" }

        /** pictures and other files the web page has kept; they come back as you browse */
        @JavascriptInterface
        fun clearPictures() {
            runOnUiThread {
                try { web.clearCache(true) } catch (_: Exception) {}
                Thread { try { cacheDir.listFiles()?.forEach { f -> if (!f.name.startsWith("update")) f.deleteRecursively() } } catch (_: Exception) {} }.start()
            }
        }

        @JavascriptInterface
        fun watchSeries(json: String) { try { Episodes.watch(this@MainActivity, json) } catch (_: Exception) {}; if (json.contains("\"id\"")) runOnUiThread { askNotifications() } }

        @JavascriptInterface
        fun cancelRemind(id: String) { try { Reminders.cancel(this@MainActivity, id) } catch (_: Exception) {} }

        @JavascriptInterface
        fun installUpdate(url: String, name: String) { Thread { downloadAndInstall(url, name) }.start() }

        @JavascriptInterface
        fun voice() { runOnUiThread { startVoice() } }

        /** Play on your TV, the TV side: listen on the home network while the feature is on */
        @JavascriptInterface
        fun remoteTv(on: Boolean): String {
            if (!on) { Remote.stopTv(); return "off" }
            Remote.onPlay = { json ->
                js("window.ReelboxNative && ReelboxNative.onRemotePlay && ReelboxNative.onRemotePlay(${JSONObject.quote(json)})")
                if (!hasWindowFocus()) try { startActivity(Intent(this@MainActivity, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
            }
            Remote.onCode = { code -> js("window.ReelboxNative && ReelboxNative.onPairCode && ReelboxNative.onPairCode(${JSONObject.quote(code)})") }
            return if (Remote.startTv(this@MainActivity)) Remote.deviceName(this@MainActivity) else ""
        }

        /** Play on your TV, the phone side: StreamMe on TVs on the home network */
        @JavascriptInterface
        fun findTvs() { runOnUiThread { Remote.discover(this@MainActivity, 4500) { list -> js("window.ReelboxNative && ReelboxNative.onTvs && ReelboxNative.onTvs(${JSONObject.quote(list.toString())})") } } }

        /** a request to StreamMe on a TV (the page can't reach the home network itself) */
        @JavascriptInterface
        fun lanPost(id: String, url: String, body: String, token: String) {
            if (!url.startsWith("http://")) return
            Remote.post(url, body, token) { st, txt -> js("window.ReelboxNative && ReelboxNative.onLan && ReelboxNative.onLan(${JSONObject.quote(id)}, $st, ${JSONObject.quote(txt)})") }
        }

        /** Android TV: a text box opens the on-screen keyboard only when you press OK on it */
        @JavascriptInterface
        fun showKeyboard() {
            runOnUiThread {
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                if (!web.hasFocus()) web.requestFocus()
                web.postDelayed({ imm.restartInput(web); imm.showSoftInput(web, 0) }, 120)   // the box was read-only a moment ago
            }
        }

        @JavascriptInterface
        fun hideKeyboard() {
            runOnUiThread { (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(web.windowToken, 0) }
        }

        /** Android TV: OK on a text box of the page: type in a small window of its own, with the keyboard.
         *  (The page's own boxes don't reliably get the keyboard on every TV box.) */
        @JavascriptInterface
        fun editText(json: String) { val o = try { JSONObject(json) } catch (_: Exception) { return }; runOnUiThread { textDialog(o) } }

        /** Ask StreamMe listens in English: it understands English words */
        @JavascriptInterface
        fun voiceIn(lang: String) { runOnUiThread { startVoice(lang, "Ask StreamMe") } }

        @JavascriptInterface
        fun play(json: String) {
            runOnUiThread {
                PlaySession.payload = json
                // the player is its own task, so it can carry on in picture-in-picture while you browse
                startActivity(Intent(this@MainActivity, PlayerActivity::class.java))
            }
        }

        @JavascriptInterface
        fun openExternal(url: String, title: String) {
            runOnUiThread { openInExternalPlayer(url, title) }
        }

        @JavascriptInterface
        fun copy(text: String) {
            runOnUiThread {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Stream link", text))
                Toast.makeText(this@MainActivity, "Link copied", Toast.LENGTH_SHORT).show()
            }
        }

        @JavascriptInterface
        fun cacheGet(key: String): String? = try {
            cacheFile(key).takeIf { it.exists() && it.length() > 0 }?.readText()
        } catch (_: Throwable) {
            null
        }

        @JavascriptInterface
        fun cacheSet(key: String, value: String) {
            val f = cacheFile(key)
            val tmp = File(f.path + ".tmp")
            try {
                tmp.writeText(value)
                if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
            } catch (_: Throwable) {
                tmp.delete()   // keep the old saved library rather than a half-written one
            }
        }

        @JavascriptInterface
        fun cacheDel(key: String) {
            cacheFile(key).delete()
        }

        @JavascriptInterface
        fun appVersion(): String = BuildConfig.VERSION_NAME

        /** the build number (goes up with every build; updates compare it) */
        @JavascriptInterface
        fun appBuild(): Int = BuildConfig.VERSION_CODE

        /* ---------- casting ---------- */
        @JavascriptInterface
        fun castAvailable(): Boolean = Cast.available(this@MainActivity)

        @JavascriptInterface
        fun cast(json: String) {
            runOnUiThread {
                try {
                    val o = JSONObject(json)
                    Cast.start(this@MainActivity, CastMedia(o.optString("url"), o.optString("ext"), o.optString("title"), o.optString("sub"), o.optString("logo"), o.optBoolean("live"), o.optLong("pos")))
                } catch (_: Exception) {}
            }
        }

        @JavascriptInterface
        fun castControl(what: String) { runOnUiThread { Cast.control(this@MainActivity, what) } }

        /* ---------- "Set up from your phone" (on the TV) ---------- */
        @JavascriptInterface
        fun setupStart(): String {
            setup?.stop()
            val s = SetupServer { json -> js("window.ReelboxNative && ReelboxNative.onSetup && ReelboxNative.onSetup(${JSONObject.quote(json)})") }
            if (!s.start()) return "{}"
            setup = s
            val addr = SetupServer.address()
            if (addr.isEmpty()) { s.stop(); setup = null; return "{\"noNetwork\":true}" }
            val url = "http://$addr:${s.port}/?c=${s.code}"
            return JSONObject().put("url", url).put("addr", "$addr:${s.port}").put("code", s.code).put("qr", try { SetupServer.qrSvg(url) } catch (_: Throwable) { "" }).toString()
        }

        @JavascriptInterface
        fun setupStop() { setup?.stop(); setup = null }

        /** the page has drawn its first screen: the start screen can go */
        @JavascriptInterface
        fun ready() { pageReady = true }

        /** shortcuts on the app icon (hold it): [{"id":"live","label":"Live TV"}, …]; an empty list removes them */
        @JavascriptInterface
        fun setShortcuts(json: String) {
            try {
                val arr = JSONArray(json)
                val list = (0 until arr.length()).mapNotNull { i ->
                    val o = arr.getJSONObject(i); val id = o.optString("id")
                    val icon = when (id) { "search" -> R.drawable.sc_search; "live" -> R.drawable.sc_live; "guide" -> R.drawable.sc_guide; "last" -> R.drawable.sc_last; "downloads" -> R.drawable.sc_downloads; else -> return@mapNotNull null }
                    ShortcutInfoCompat.Builder(this@MainActivity, id)
                        .setShortLabel(o.optString("label").ifEmpty { id })
                        .setIcon(IconCompat.createWithResource(this@MainActivity, icon))
                        .setIntent(Intent(this@MainActivity, MainActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra("open", "view:$id"))
                        .setRank(i)
                        .build()
                }
                if (list.isEmpty()) ShortcutManagerCompat.removeAllDynamicShortcuts(this@MainActivity)
                else ShortcutManagerCompat.setDynamicShortcuts(this@MainActivity, list)
            } catch (_: Exception) {}
        }
    }
}
