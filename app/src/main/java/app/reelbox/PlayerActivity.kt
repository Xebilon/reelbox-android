package app.reelbox

import android.app.AlertDialog
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.webkit.WebSettings
import android.widget.Button
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.media3.ui.PlayerView
import org.json.JSONArray
import org.json.JSONObject
import org.videolan.libvlc.util.VLCVideoLayout

/**
 * Full-screen native player. Plays one movie, an episode queue (auto "next episode"),
 * or a list of live channels (up/down = change channel). Starts with ExoPlayer, or VLC for AVI & co,
 * and switches engine by itself if one can't play the stream.
 */
class PlayerActivity : ComponentActivity(), EngineListener {

    companion object {
        const val EXTRA_PLAYED = "played"
        /** formats that go straight to the VLC engine */
        private val VLC_FIRST = setOf("avi", "wmv", "flv", "divx", "xvid", "rmvb", "rm", "vob", "mpg", "mpeg", "asf", "3gp", "ogm")
    }

    private data class Item(val key: String, val title: String, val sub: String, val urls: List<Pair<String, String>>, val resumeMs: Long, val hist: JSONObject?)

    private lateinit var exoView: PlayerView
    private lateinit var vlcView: VLCVideoLayout
    private lateinit var spinner: ProgressBar
    private lateinit var controls: View
    private lateinit var seek: SeekBar
    private lateinit var tPos: TextView
    private lateinit var tDur: TextView
    private lateinit var title: TextView
    private lateinit var subtitle: TextView
    private lateinit var liveBadge: TextView
    private lateinit var banner: TextView
    private lateinit var btnPlay: ImageButton
    private lateinit var btnPrev: ImageButton
    private lateinit var btnNext: ImageButton
    private lateinit var btnRew: ImageButton
    private lateinit var btnFf: ImageButton
    private lateinit var btnEngine: Button
    private lateinit var errorPanel: View
    private lateinit var errTitle: TextView
    private lateinit var errMsg: TextView

    private var engine: Engine? = null
    private var engineKind = "exo"          // "exo" or "vlc"
    private var items = listOf<Item>()
    private var index = 0
    private var kind = "movie"              // "movie", "ep" or "live"
    private var urlIdx = 0
    private var triedOther = false
    private var retries = 0
    private var wasPlaying = false
    private var userSeeking = false
    private var remoteSeekUntil = 0L
    private var lastSave = 0L
    private var nextIn = 0
    private val records = LinkedHashMap<String, JSONObject>()
    private val ui = Handler(Looper.getMainLooper())
    private val isTv by lazy { isTvDevice() }
    private val userAgent by lazy { try { WebSettings.getDefaultUserAgent(this) } catch (_: Exception) { "Reelbox/1.0 (Android)" } }
    private val isLive get() = kind == "live"

    private val tick = object : Runnable {
        override fun run() { updateProgress(); ui.postDelayed(this, 500) }
    }
    private val hideControlsTask = Runnable { if (engine?.isPlaying == true && errorPanel.visibility != View.VISIBLE) showControls(false) }
    private val hideBannerTask = Runnable { if (nextIn <= 0) banner.isVisible = false }
    private val nextTask = object : Runnable {
        override fun run() {
            if (nextIn <= 0) return
            nextIn--
            if (nextIn == 0) { banner.isVisible = false; startItem(index + 1, resume = true); return }
            banner.text = "Next: ${items[index + 1].sub.ifEmpty { items[index + 1].title }} in ${nextIn}s   ·   Back to cancel"
            banner.isVisible = true
            ui.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_player)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()

        exoView = findViewById(R.id.exoView)
        vlcView = findViewById(R.id.vlcView)
        spinner = findViewById(R.id.spinner)
        controls = findViewById(R.id.controls)
        seek = findViewById(R.id.seek)
        tPos = findViewById(R.id.timePos)
        tDur = findViewById(R.id.timeDur)
        title = findViewById(R.id.title)
        subtitle = findViewById(R.id.subtitle)
        liveBadge = findViewById(R.id.liveBadge)
        banner = findViewById(R.id.banner)
        btnPlay = findViewById(R.id.btnPlay)
        btnPrev = findViewById(R.id.btnPrev)
        btnNext = findViewById(R.id.btnNext)
        btnRew = findViewById(R.id.btnRew)
        btnFf = findViewById(R.id.btnFf)
        btnEngine = findViewById(R.id.btnEngine)
        errorPanel = findViewById(R.id.errorPanel)
        errTitle = findViewById(R.id.errTitle)
        errMsg = findViewById(R.id.errMsg)

        val payload = PlaySession.payload
        PlaySession.payload = null
        try {
            parse(payload ?: "")
        } catch (e: Exception) {
            Toast.makeText(this, "Couldn't start playback", Toast.LENGTH_LONG).show(); finish(); return
        }
        if (items.isEmpty()) { finish(); return }

        wireControls()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    nextIn > 0 -> cancelNext()
                    errorPanel.isVisible -> finishWithResult()
                    isTv && controls.isVisible && engine?.isPlaying == true -> showControls(false)
                    else -> finishWithResult()
                }
            }
        })
        startItem(index.coerceIn(0, items.lastIndex), resume = true)
        ui.post(tick)
    }

    private fun parse(json: String) {
        val o = JSONObject(json)
        kind = o.optString("kind", "movie")
        index = o.optInt("index", 0)
        val arr = o.getJSONArray("items")
        items = (0 until arr.length()).map { i ->
            val it = arr.getJSONObject(i)
            val us = it.getJSONArray("urls")
            Item(
                key = it.optString("key"),
                title = it.optString("title"),
                sub = it.optString("sub"),
                urls = (0 until us.length()).map { j -> us.getJSONObject(j).let { u -> u.getString("url") to u.optString("ext", "").lowercase() } },
                resumeMs = it.optLong("resume", 0),
                hist = it.optJSONObject("hist")
            )
        }.filter { it.urls.isNotEmpty() }
    }

    private fun wireControls() {
        btnPlay.setOnClickListener { togglePlay() }
        btnRew.setOnClickListener { seekBy(-10_000) }
        btnFf.setOnClickListener { seekBy(10_000) }
        btnPrev.setOnClickListener { step(-1) }
        btnNext.setOnClickListener { step(1) }
        findViewById<ImageButton>(R.id.btnBack).setOnClickListener { finishWithResult() }
        findViewById<ImageButton>(R.id.btnAudio).setOnClickListener { pickTrack(audio = true) }
        findViewById<ImageButton>(R.id.btnSubs).setOnClickListener { pickTrack(audio = false) }
        findViewById<ImageButton>(R.id.btnExternal).setOnClickListener { openExternal() }
        btnEngine.setOnClickListener { switchEngine(manual = true) }
        findViewById<Button>(R.id.btnRetry).setOnClickListener { triedOther = false; urlIdx = 0; retries = 0; play(currentPos()) }
        findViewById<Button>(R.id.btnOtherEngine).setOnClickListener { switchEngine(manual = true) }
        findViewById<Button>(R.id.btnErrExternal).setOnClickListener { openExternal() }
        findViewById<Button>(R.id.btnClose).setOnClickListener { finishWithResult() }

        findViewById<View>(R.id.root).setOnClickListener { showControls(!controls.isVisible) }
        controls.setOnClickListener { showControls(false) }

        seek.max = 1000
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val d = engine?.duration ?: -1
                if (d > 0) tPos.text = formatTime(progress * d / 1000)
                if (!userSeeking) { // moved with the remote: seek shortly after the last press
                    remoteSeekUntil = System.currentTimeMillis() + 900
                    ui.removeCallbacks(seekFromBar); ui.postDelayed(seekFromBar, 350)
                }
                scheduleHide()
            }
            override fun onStartTrackingTouch(sb: SeekBar) { userSeeking = true; ui.removeCallbacks(hideControlsTask) }
            override fun onStopTrackingTouch(sb: SeekBar) { userSeeking = false; seekFromBar.run(); scheduleHide() }
        })
    }

    private val seekFromBar = Runnable {
        val d = engine?.duration ?: -1
        if (d > 0) engine?.seekTo(seek.progress * d / 1000)
    }

    /* ---------------- playback ---------------- */

    private fun startItem(i: Int, resume: Boolean) {
        cancelNext()
        saveRecord()
        index = i
        urlIdx = 0; triedOther = false; retries = 0; wasPlaying = false
        val it = items[i]
        title.text = it.title
        subtitle.text = it.sub
        subtitle.isVisible = it.sub.isNotEmpty()
        liveBadge.isVisible = isLive
        seek.isVisible = !isLive; tPos.isVisible = !isLive; tDur.isVisible = !isLive
        btnRew.isVisible = !isLive; btnFf.isVisible = !isLive
        btnPrev.isVisible = items.size > 1 && (isLive || i > 0)
        btnNext.isVisible = items.size > 1 && (isLive || i < items.lastIndex)
        touchRecord(it)
        engineKind = if (it.urls[0].second in VLC_FIRST) "vlc" else "exo"
        play(if (resume) it.resumeMs else 0L)
        if (isLive) flashBanner(it.title)
    }

    private fun play(startMs: Long) {
        hideError()
        spinner.isVisible = true
        val (url, ext) = items[index].urls[urlIdx]
        ensureEngine()
        engine?.load(url, ext, startMs)
        btnEngine.text = engine?.name ?: ""
        if (!isLive) showControls(true)
    }

    private fun ensureEngine() {
        val want = engineKind
        val have = when (engine) { is VlcEngine -> "vlc"; is ExoEngine -> "exo"; else -> "" }
        if (want == have) return
        engine?.release(); engine = null
        exoView.isVisible = want == "exo"
        vlcView.isVisible = want == "vlc"
        engine = if (want == "vlc") VlcEngine(this, vlcView, this) else ExoEngine(this, exoView, this, userAgent)
    }

    private fun switchEngine(manual: Boolean) {
        val pos = if (isLive) 0 else currentPos()
        engineKind = if (engineKind == "vlc") "exo" else "vlc"
        if (manual) triedOther = true
        Toast.makeText(this, "Using the ${if (engineKind == "vlc") "VLC" else "ExoPlayer"} engine", Toast.LENGTH_SHORT).show()
        play(pos)
    }

    private fun currentPos(): Long = engine?.position?.takeIf { it > 0 } ?: 0L

    private fun togglePlay() {
        val e = engine ?: return
        if (e.isPlaying) { e.pause(); showControls(true) } else e.play()
    }

    private fun seekBy(delta: Long) {
        if (isLive) return
        val e = engine ?: return
        val d = e.duration
        var t = e.position + delta
        if (d > 0) t = t.coerceAtMost(d - 1000)
        e.seekTo(t.coerceAtLeast(0))
        showControls(true)
    }

    private fun step(d: Int) {
        if (items.size <= 1) return
        val n = if (isLive) (index + d + items.size) % items.size else index + d
        if (n !in items.indices) return
        startItem(n, resume = true)
    }

    /* ---------------- engine callbacks ---------------- */

    override fun onState(buffering: Boolean, playing: Boolean) {
        spinner.isVisible = buffering
        btnPlay.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
        if (playing) {
            wasPlaying = true; retries = 0
            hideError()
            scheduleHide()
        }
    }

    override fun onEnded() {
        if (isLive) { onError("The stream ended", false); return }
        saveRecord(ended = true)
        if (index < items.lastIndex) { nextIn = 6; nextTask.run() } else finishWithResult()
    }

    override fun onError(message: String, decode: Boolean) {
        val pos = if (isLive) 0L else currentPos()
        val it = items.getOrNull(index) ?: return
        // live channel dropped after playing: reconnect a couple of times
        if (!decode && isLive && wasPlaying && retries < 2) {
            retries++; wasPlaying = false
            flashBanner("Reconnecting… ($retries/2)")
            ui.postDelayed({ play(0) }, 1500L * retries)
            return
        }
        // the other stream format (.m3u8 / .ts) for live channels
        if (!decode && urlIdx < it.urls.lastIndex) { urlIdx++; play(pos); return }
        // the other engine
        if (!triedOther) {
            triedOther = true
            engineKind = if (engineKind == "vlc") "exo" else "vlc"
            flashBanner("Trying the ${if (engineKind == "vlc") "VLC" else "ExoPlayer"} engine…")
            play(pos)
            return
        }
        showError(message)
    }

    override fun onTracksChanged() {}

    /* ---------------- UI ---------------- */

    private fun showControls(show: Boolean) {
        controls.isVisible = show
        ui.removeCallbacks(hideControlsTask)
        if (show) {
            scheduleHide()
            if (isTv && currentFocus?.let { isInside(it, controls) } != true) btnPlay.requestFocus()
        }
    }

    private fun isInside(v: View, parent: View): Boolean {
        var p: Any? = v
        while (p is View) { if (p === parent) return true; p = p.parent }
        return false
    }

    private fun scheduleHide() {
        ui.removeCallbacks(hideControlsTask)
        ui.postDelayed(hideControlsTask, 4500)
    }

    private fun flashBanner(text: String) {
        banner.text = text
        banner.isVisible = true
        ui.removeCallbacks(hideBannerTask)
        ui.postDelayed(hideBannerTask, 2500)
    }

    private fun cancelNext() {
        if (nextIn > 0) { nextIn = 0; banner.isVisible = false }
        ui.removeCallbacks(nextTask)
    }

    private fun updateProgress() {
        val e = engine ?: return
        if (isLive) return
        val d = e.duration
        val p = e.position
        if (d > 0) {
            if (!userSeeking && System.currentTimeMillis() > remoteSeekUntil) seek.progress = (p * 1000 / d).toInt().coerceIn(0, 1000)
            seek.keyProgressIncrement = (10_000L * 1000 / d).toInt().coerceAtLeast(1)   // remote left/right = 10 s
            tDur.text = formatTime(d)
        } else tDur.text = "--:--"
        if (!userSeeking) tPos.text = formatTime(p)
        val now = System.currentTimeMillis()
        if (p > 0 && d > 0 && now - lastSave > 5000) { lastSave = now; saveRecord() }
    }

    private fun showError(message: String) {
        spinner.isVisible = false
        errTitle.text = if (isLive) "This channel won't play" else "This video won't play"
        errMsg.text = "Both players (ExoPlayer and VLC) failed. The stream may be offline, or your provider refused the connection.\n\n$message"
        errorPanel.isVisible = true
        controls.isVisible = false
        findViewById<Button>(R.id.btnRetry).requestFocus()
    }

    private fun hideError() { errorPanel.isVisible = false }

    private fun pickTrack(audio: Boolean) {
        val e = engine ?: return
        val list = if (audio) e.audioTracks() else e.subtitleTracks()
        if (list.isEmpty() || (audio && list.size < 2)) {
            Toast.makeText(this, if (audio) "This video has only one audio track" else "This video has no subtitles", Toast.LENGTH_SHORT).show()
            return
        }
        ui.removeCallbacks(hideControlsTask)
        val labels = (if (audio) list.map { it.label } else listOf("Off") + list.map { it.label }).toTypedArray()
        val checked = if (audio) list.indexOfFirst { it.selected } else list.indexOfFirst { it.selected }.let { if (it < 0) 0 else it + 1 }
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(if (audio) "Audio" else "Subtitles")
            .setSingleChoiceItems(labels, checked) { d, w ->
                if (audio) e.selectAudio(list[w]) else e.selectSubtitle(if (w == 0) null else list[w - 1])
                d.dismiss(); scheduleHide()
            }
            .setOnCancelListener { scheduleHide() }
            .show()
    }

    private fun openExternal() {
        val it = items.getOrNull(index) ?: return
        engine?.pause()
        openInExternalPlayer(it.urls[urlIdx].first, it.title + if (it.sub.isNotEmpty()) " · ${it.sub}" else "")
    }

    /* ---------------- remote control ---------------- */

    override fun dispatchKeyEvent(ev: KeyEvent): Boolean {
        if (ev.action == KeyEvent.ACTION_DOWN) {
            when (ev.keyCode) {
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK, KeyEvent.KEYCODE_SPACE -> { togglePlay(); return true }
                KeyEvent.KEYCODE_MEDIA_PLAY -> { engine?.play(); return true }
                KeyEvent.KEYCODE_MEDIA_PAUSE -> { engine?.pause(); showControls(true); return true }
                KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { seekBy(30_000); return true }
                KeyEvent.KEYCODE_MEDIA_REWIND -> { seekBy(-30_000); return true }
                KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_MEDIA_NEXT -> { step(1); return true }
                KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_MEDIA_PREVIOUS -> { step(-1); return true }
            }
            if (!controls.isVisible && !errorPanel.isVisible) {
                when (ev.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> { if (!isLive) seekBy(-10_000); return true }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> { if (!isLive) seekBy(10_000); return true }
                    KeyEvent.KEYCODE_DPAD_UP -> { if (isLive) step(-1) else showControls(true); return true }
                    KeyEvent.KEYCODE_DPAD_DOWN -> { if (isLive) step(1) else showControls(true); return true }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                        showControls(true); btnPlay.requestFocus(); return true
                    }
                }
            } else if (controls.isVisible) {
                scheduleHide()
            }
        }
        return super.dispatchKeyEvent(ev)
    }

    /* ---------------- results for the web page ---------------- */

    private fun touchRecord(it: Item) {
        val h = it.hist ?: return
        val r = records.remove(it.key) ?: JSONObject().put("hist", h).put("pos", 0).put("dur", 0)
        records[it.key] = r   // most recent last
    }

    private fun saveRecord(ended: Boolean = false) {
        val e = engine ?: return
        val it = items.getOrNull(index) ?: return
        val r = records[it.key] ?: return
        if (isLive) return
        val d = e.duration
        if (d > 0) {
            r.put("pos", if (ended) d else e.position)
            r.put("dur", d)
        }
    }

    private fun resultIntent(): Intent {
        val arr = JSONArray()
        records.values.forEach { arr.put(it) }
        return Intent().putExtra(EXTRA_PLAYED, arr.toString())
    }

    private fun finishWithResult() {
        saveRecord()
        setResult(RESULT_OK, resultIntent())
        finish()
    }

    /* ---------------- lifecycle ---------------- */

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onPause() {
        super.onPause()
        saveRecord()
        setResult(RESULT_OK, resultIntent())
    }

    override fun onStop() {
        super.onStop()
        if (!isFinishing) engine?.pause()
    }

    override fun onDestroy() {
        ui.removeCallbacksAndMessages(null)
        engine?.release()
        engine = null
        super.onDestroy()
    }
}
