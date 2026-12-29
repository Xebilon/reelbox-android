package app.reelbox

import android.app.AlertDialog
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.WebSettings
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import org.json.JSONObject

/** what the page hands to multi-view, and where "watch it on its own" goes back to */
object MultiSession {
    @Volatile var payload: String? = null
    @Volatile var onWatch: ((String) -> Unit)? = null
}

/**
 * Multi-view (Beta): two to four channels at once, each in its own player. The remote moves the white frame from
 * picture to picture, and that picture has the sound; OK on a picture: watch it on its own, change it or remove it;
 * OK on an empty one: pick a channel. Back closes. Each picture is a stream of its own (the account's limit counts).
 */
@OptIn(UnstableApi::class)
class MultiViewActivity : ComponentActivity() {
    private data class Ch(val key: String, val name: String, val num: Int, val urls: List<Pair<String, String>>)
    private inner class Tile(val box: FrameLayout, val view: PlayerView, val label: TextView, val hint: TextView) {
        var player: ExoPlayer? = null
        var ch: Ch? = null
    }

    private var chans = listOf<Ch>()
    private val tiles = mutableListOf<Tile>()
    private var at = 0
    private val userAgent by lazy { try { WebSettings.getDefaultUserAgent(this) } catch (_: Exception) { "StreamMe (Android)" } }
    private val dp by lazy { resources.displayMetrics.density }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val o = try { JSONObject(MultiSession.payload ?: "{}") } catch (_: Exception) { JSONObject() }
        val a = o.optJSONArray("chans")
        chans = if (a == null) emptyList() else (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { c ->
            val us = c.optJSONArray("urls")
            Ch(c.optString("key"), c.optString("name"), c.optInt("num"), if (us == null) emptyList() else (0 until us.length()).mapNotNull { us.optJSONObject(it) }.map { u -> u.optString("url") to u.optString("ext").lowercase() })
        }.filter { it.urls.isNotEmpty() }
        val n = o.optInt("n", 4).coerceIn(2, 4)

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.BLACK); setPadding((3 * dp).toInt(), (3 * dp).toInt(), (3 * dp).toInt(), (3 * dp).toInt()) }
        val rows = if (n == 2) 1 else 2
        for (r in 0 until rows) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            root.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            for (cIdx in 0 until 2) {
                val i = r * 2 + cIdx
                if (i >= n) { row.addView(View(this), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)); continue }
                row.addView(tile(i), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { setMargins((3 * dp).toInt(), (3 * dp).toInt(), (3 * dp).toInt(), (3 * dp).toInt()) })
            }
        }
        setContentView(root)
        o.optString("first").takeIf { it.isNotEmpty() }?.let { k -> chans.firstOrNull { it.key == k }?.let { set(0, it) } }
        tiles.firstOrNull()?.box?.requestFocus()
    }

    private fun tile(i: Int): FrameLayout {
        val box = FrameLayout(this)
        box.isFocusable = true; box.isFocusableInTouchMode = true
        val view = PlayerView(this).apply { useController = false; setShutterBackgroundColor(Color.BLACK); isFocusable = false }
        box.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val hint = TextView(this).apply { text = "＋  Add a channel"; setTextColor(0xCCFFFFFF.toInt()); textSize = 18f; gravity = Gravity.CENTER }
        box.addView(hint, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val label = TextView(this).apply { setTextColor(Color.WHITE); textSize = 14f; setShadowLayer(4f, 0f, 1f, Color.BLACK); setPadding((10 * dp).toInt(), 0, (10 * dp).toInt(), (8 * dp).toInt()); maxLines = 1 }
        box.addView(label, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.START))
        val t = Tile(box, view, label, hint)
        tiles += t
        box.setOnFocusChangeListener { _, has -> if (has) focusTile(i) }
        box.setOnClickListener { focusTile(i); act(i) }
        frame(t, false)
        return box
    }

    private fun frame(t: Tile, on: Boolean) {
        t.box.foreground = GradientDrawable().apply { setColor(Color.TRANSPARENT); cornerRadius = 8 * dp; if (on) setStroke((3 * dp).toInt(), Color.WHITE) }
        t.box.background = GradientDrawable().apply { setColor(0xFF0B0B0E.toInt()); cornerRadius = 8 * dp }
    }

    /** the framed picture has the sound */
    private fun focusTile(i: Int) {
        at = i
        tiles.forEachIndexed { j, t -> frame(t, j == i); t.player?.volume = if (j == i) 1f else 0f }
    }

    private fun set(i: Int, ch: Ch) {
        val t = tiles.getOrNull(i) ?: return
        stop(i)
        t.ch = ch; t.hint.visibility = View.GONE
        t.label.text = if (ch.num > 0) "${ch.num}  ${ch.name}" else ch.name
        t.label.setTextColor(Color.WHITE)
        val http = DefaultHttpDataSource.Factory().setUserAgent(userAgent).setAllowCrossProtocolRedirects(true).setConnectTimeoutMs(15_000).setReadTimeoutMs(30_000)
        val p = ExoPlayer.Builder(this, DefaultRenderersFactory(this).setEnableDecoderFallback(true).setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON))
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(this, http))).build()
        t.player = p
        t.view.player = p
        p.volume = if (i == at) 1f else 0f
        var urlAt = 0
        fun load() {
            val (u, ext) = ch.urls[urlAt]
            val b = MediaItem.Builder().setUri(u); if (ext == "m3u8") b.setMimeType(MimeTypes.APPLICATION_M3U8)
            p.setMediaItem(b.build()); p.prepare(); p.playWhenReady = true
        }
        p.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                if (t.player !== p) return
                if (urlAt < ch.urls.lastIndex) { urlAt++; load(); return }   // the other format first
                t.label.text = "${ch.name} · won’t play (the account may be busy)"
                t.label.setTextColor(0xFFFFB4AB.toInt())
            }
        })
        load()
    }

    private fun stop(i: Int) {
        val t = tiles.getOrNull(i) ?: return
        t.view.player = null
        try { t.player?.release() } catch (_: Exception) {}
        t.player = null; t.ch = null
        t.label.text = ""; t.hint.visibility = View.VISIBLE
    }

    private fun act(i: Int) {
        val t = tiles.getOrNull(i) ?: return
        val ch = t.ch ?: return pick(i)
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(ch.name)
            .setItems(arrayOf("Watch it on its own", "Change channel", "Remove")) { d, w ->
                d.dismiss()
                when (w) {
                    0 -> { val k = ch.key; finish(); MultiSession.onWatch?.invoke(k) }
                    1 -> pick(i)
                    else -> stop(i)
                }
            }.show()
    }

    private fun pick(i: Int) {
        if (chans.isEmpty()) return
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Add a channel")
            .setItems(chans.map { c -> if (c.num > 0) "${c.num}  ${c.name}" else c.name }.toTypedArray()) { d, w -> d.dismiss(); set(i, chans[w]); tiles.getOrNull(i)?.box?.requestFocus() }
            .show()
    }

    override fun dispatchKeyEvent(ev: KeyEvent): Boolean {
        if (ev.action == KeyEvent.ACTION_DOWN && (ev.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || ev.keyCode == KeyEvent.KEYCODE_ENTER || ev.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER)) {
            act(at); return true
        }
        return super.dispatchKeyEvent(ev)
    }

    override fun onStop() {
        super.onStop()
        if (!isFinishing) finish()   // nothing plays in the background
    }

    override fun onDestroy() {
        for (i in tiles.indices) stop(i)
        Recorder.watching = false
        super.onDestroy()
    }

    override fun onStart() {
        super.onStart()
        Recorder.watching = true
    }
}
