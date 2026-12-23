package app.reelbox

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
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
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * Shows the Reelbox interface (web/Reelbox.html) in a WebView.
 * Playback, the library cache and "open in VLC" go through the ReelboxApp bridge.
 */
class MainActivity : ComponentActivity() {

    private lateinit var web: WebView
    private var webGone = false
    private var fileCallback: ValueCallback<Array<Uri>>? = null

    /** The player tells the page what was watched (history, "continue watching", current channel). */
    private val onPlayed: (String) -> Unit = { played ->
        if (::web.isInitialized && !webGone) web.post {
            web.evaluateJavascript("window.ReelboxNative && ReelboxNative.onPlayed(${JSONObject.quote(played)})", null)
        }
    }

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

        // keep the page clear of the status bar, navigation bar and camera cut-outs
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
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

        web.loadUrl("file:///android_asset/Reelbox.html")
        web.requestFocus()
        PlaySession.onPlayed = onPlayed
    }

    override fun onResume() {
        super.onResume()
        if (!webGone) web.onResume()
    }

    override fun onPause() {
        if (!webGone) web.onPause()
        super.onPause()
    }

    override fun onDestroy() {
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
    }
}
