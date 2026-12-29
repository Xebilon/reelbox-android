package app.reelbox

import android.app.AlertDialog
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.AudioManager
import android.view.GestureDetector
import android.view.MotionEvent
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.abs
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.os.Handler
import android.os.Looper
import android.text.format.DateFormat
import android.util.Rational
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.WebSettings
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.media3.ui.PlayerView
import org.json.JSONArray
import org.json.JSONObject
import org.videolan.libvlc.util.VLCVideoLayout
import java.util.Date

/**
 * Full-screen native player. Plays one movie, an episode queue (auto "next episode"),
 * or a list of live channels (up/down = change channel, OK = channel list, digits = jump to a number).
 * Starts with ExoPlayer, or VLC for AVI & co, and switches engine by itself if one can't play the stream.
 * Can shrink to picture-in-picture and keep playing while you use the app or other apps.
 */
/** Versions that failed lately: skipped for 10 minutes when a channel or film starts, then they get another chance. */
private object VerFail {
    private val at = HashMap<String, Long>()
    @Synchronized fun mark(sid: String) { at[sid] = SystemClock.elapsedRealtime() }
    @Synchronized fun bad(sid: String) = at[sid]?.let { SystemClock.elapsedRealtime() - it < 600_000 } ?: false
}

class PlayerActivity : ComponentActivity(), EngineListener {

    companion object {
        /** formats that go straight to the VLC engine */
        private val VLC_FIRST = setOf("avi", "wmv", "flv", "divx", "xvid", "rmvb", "rm", "vob", "mpg", "mpeg", "asf", "3gp", "ogm")
        private const val ACTION_PIP = "app.reelbox.PIP_CONTROL"
        private const val EXTRA_CMD = "cmd"
        private const val CMD_TOGGLE = 1
        private const val CMD_NEXT = 2
        private const val CMD_PREV = 3
    }

    private data class Item(
        val key: String, val title: String, val sub: String, val urls: List<Pair<String, String>>,
        val resumeMs: Long, val hist: JSONObject?, val sid: String, val num: Int, val arc: Boolean,
        val gsid: String = "", val logo: String = "", val galt: List<String> = emptyList(),
        /** the versions to switch between when this one won't play: this one first (it plays [urls]), then the others */
        val vers: List<Ver> = emptyList(),
        /** skip intro: the series' TMDB id, season and episode, for TheIntroDB */
        val skipTmdb: String = "", val skipS: Int = 0, val skipE: Int = 0,
        /** the version of this channel to watch back from (some versions of a channel have no catch-up) */
        val asid: String = "",
        /** how many days back the provider keeps it */
        val arcDays: Int = 0,
        /** the catch-up address of the version asid is on, when that's a second provider's */
        val ats: String = "",
        /** what to look for when you search subtitles on the internet (films and episodes) */
        val subq: SubSearch.Query? = null
    ) {
        /** the channel whose guide this one shows (another version of the same channel when this one has none) */
        val esid get() = gsid.ifEmpty { sid }
        /** every version worth asking for the guide, best first */
        val eids get() = (listOf(esid) + galt).filter { it.isNotEmpty() }.distinct()
    }

    /** rid and ats: a second provider's version has its own id and catch-up address there */
    private data class Ver(val name: String, val sid: String, val urls: List<Pair<String, String>>, val arc: Boolean, val rid: String = "", val ats: String = "")

    private lateinit var root: View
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
    private lateinit var btnPip: ImageButton
    private lateinit var btnChannels: ImageButton
    private lateinit var btnLast: ImageButton
    private lateinit var btnMore: ImageButton
    private lateinit var btnLock: ImageButton
    private lateinit var btnCast: ImageButton
    private val castOk by lazy { !isTv && Cast.available(this) }
    private lateinit var lockBadge: ImageButton
    private var locked = false
    private var syncA = 0L                   // sound sync, ms (later = positive)
    private var syncS = 0L                   // subtitle sync, ms
    private lateinit var btnStartOver: ImageButton
    private lateinit var errorPanel: View
    private lateinit var errTitle: TextView
    private lateinit var errMsg: TextView
    private lateinit var chanPanel: View
    private lateinit var chanHead: TextView
    private lateinit var chanList: ListView
    private lateinit var infoCard: View
    private lateinit var icNum: TextView
    private lateinit var icName: TextView
    private lateinit var icClock: TextView
    private lateinit var icNow: TextView
    private lateinit var icBar: ProgressBar
    private lateinit var icNext: TextView
    // the live bar: on a channel with catch-up the bar is the programme on at that moment, in clock time
    private lateinit var seekPv: View
    private lateinit var pvFrame: FrameLayout
    private lateinit var pvTime: TextView
    private lateinit var pvTitle: TextView
    private var scene: ScenePreview? = null
    private var tlAt = 0L                   // where the catch-up playing now starts (clock time); 0 = live
    private var tlPend = 0L                 // the spot moved to with the remote, not gone to yet
    private val tlGoTask = Runnable { val t = tlPend; tlPend = 0; if (t > 0) tlGo(t) }
    private val hidePreviewTask = Runnable { hidePreview() }
    private lateinit var numOverlay: TextView

    private var engine: Engine? = null
    private var engineKind = "exo"          // "exo" or "vlc"
    private var items = listOf<Item>()
    private var index = 0
    private var started = false
    private var prevIndex = -1              // last channel, for the "back to previous channel" key
    private var kind = "movie"              // "movie", "ep" or "live"
    private var urlIdx = 0
    private var triedOther = false
    /* switch version by itself */
    private var verIdx = 0                  // the version playing now (0 = the item itself)
    private var verTried = mutableSetOf(0)
    private var verWait = "normal"          // Settings: quick 5 s, normal 8 s, patient 15 s for a picture
    private var attemptAt = 0L              // when this try started (0 = not watching)
    private var gotPicture = false
    private var buffering = false
    private var freezeSince = 0L
    private var goodSince = 0L
    private var reconnected = false         // a freeze gets one reconnect of the same version before switching
    private var lastStartMs = 0L
    /* skip intro, pause live TV, the sleep timer's fade */
    private var segs: Intro.Segs? = null
    private var creditsDone = false
    private var pausedLiveAt = 0L
    private var shiftMode = false           // carrying on from a pause (or back 30 s) through catch-up
    private var faded = false
    /** Play on your TV: the TV this phone was paired with (from Settings) */
    private var tvTarget: JSONObject? = null
    private val btnSkip by lazy { findViewById<Button>(R.id.btnSkip) }
    private var retries = 0
    private var wasPlaying = false
    private var lastPlaying = false
    private var bgAudio = false             // Settings: sound with the screen off
    private var backgrounded = false
    private val bgControls = object : PlaybackService.Controls {
        override val isPlaying get() = engine?.isPlaying == true
        override val title get() = items.getOrNull(index)?.title?.ifEmpty { null } ?: "StreamMe"
        override val sub get() = items.getOrNull(index)?.sub ?: ""
        override val canSkip get() = items.size > 1
        override fun play() { ui.post { engine?.play() } }
        override fun pause() { ui.post { engine?.pause() } }
        override fun next() { ui.post { step(1) } }
        override fun prev() { ui.post { step(-1) } }
        override fun stopAll() { ui.post { finishSession() } }
    }
    private var userSeeking = false
    private var remoteSeekUntil = 0L
    private var lastSave = 0L
    private var nextIn = 0
    private var digits = ""
    private var inPip = false
    private var pipReceiver: BroadcastReceiver? = null
    private val records = LinkedHashMap<String, JSONObject>()
    private val ui = Handler(Looper.getMainLooper())
    private val isTv by lazy { isTvDevice() }
    private val userAgent by lazy { try { WebSettings.getDefaultUserAgent(this) } catch (_: Exception) { "Reelbox/1.0 (Android)" } }
    private val pipSupported by lazy { Build.VERSION.SDK_INT >= 26 && packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) }
    private val isLive get() = kind == "live" && !replay
    // "Start over": the current programme from its beginning, from the provider's recordings
    private var replay = false
    private var maxCons = 0
    private var subCfg: SubSearch.Cfg? = null           // subtitles from the internet: your own accounts (Beta)
    private val subHits = HashMap<String, List<SubSearch.Hit>>()
    private var lastLoad = 0L
    private var replayUrl: String? = null
    private var tsBase: String? = null
    // preferences from the app's Settings and from what you picked before
    private var subScale = 1f
    private var subBg = "shadow"
    private var webAudioLang = ""
    private var webSubLang = ""
    private var speed = 1f
    private var langApplied = false
    private var sleepAtEnd = false
    private var sleepUntil = 0L
    private var volAcc = 0f
    private val sp by lazy { getSharedPreferences("player", MODE_PRIVATE) }
    // picture on screen: the default from the app's Settings, or what you picked for this channel, film or series
    private var defScale = SCALE_FIT
    private var scaleMode = SCALE_FIT
    // the app's feature switches (Settings → Features): anything turned off isn't offered here
    private var feat: JSONObject? = null
    private fun feat(id: String, def: Boolean = true) = feat?.optBoolean(id, def) ?: def
    private var loadTask: Runnable = Runnable {}
    private val sleepTask = Runnable { engine?.pause(); Toast.makeText(this, "Sleep timer — good night!", Toast.LENGTH_LONG).show(); finishSession() }

    private val tick = object : Runnable {
        override fun run() { updateProgress(); updateSkip(); fadeSleep(); ui.postDelayed(this, 500) }
    }
    private val hideControlsTask = Runnable { if (engine?.isPlaying == true && errorPanel.visibility != View.VISIBLE) showControls(false) }
    private val hideBannerTask = Runnable { if (nextIn <= 0) banner.isVisible = false }
    private val hideInfoTask: Runnable = Runnable { infoCard.isVisible = false }
    private val digitTask: Runnable = Runnable { jumpToNumber() }
    private val refreshListTask: Runnable = Runnable { if (chanPanel.isVisible) chanAdapter.notifyDataSetChanged() }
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

        root = findViewById(R.id.root)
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
        btnPip = findViewById(R.id.btnPip)
        btnChannels = findViewById(R.id.btnChannels)
        btnLast = findViewById(R.id.btnLast)
        btnMore = findViewById(R.id.btnMore)
        btnLock = findViewById(R.id.btnLock)
        btnCast = findViewById(R.id.btnCast)
        lockBadge = findViewById(R.id.lockBadge)
        btnStartOver = findViewById(R.id.btnStartOver)
        errorPanel = findViewById(R.id.errorPanel)
        errTitle = findViewById(R.id.errTitle)
        errMsg = findViewById(R.id.errMsg)
        chanPanel = findViewById(R.id.chanPanel)
        chanHead = findViewById(R.id.chanHead)
        chanList = findViewById(R.id.chanList)
        infoCard = findViewById(R.id.infoCard)
        icNum = findViewById(R.id.icNum)
        icName = findViewById(R.id.icName)
        icClock = findViewById(R.id.icClock)
        icNow = findViewById(R.id.icNow)
        icBar = findViewById(R.id.icBar)
        icNext = findViewById(R.id.icNext)
        numOverlay = findViewById(R.id.numOverlay)
        seekPv = findViewById(R.id.seekPv)
        pvFrame = findViewById(R.id.pvFrame)
        pvTime = findViewById(R.id.pvTime)
        pvTitle = findViewById(R.id.pvTitle)
        Epg.userAgent = userAgent
        sizePanels()

        if (!loadPayload()) { finish(); return }
        Recorder.watching = true
        // subtitles from the internet are kept a week
        Thread { try { java.io.File(cacheDir, "subs").listFiles()?.filter { f -> System.currentTimeMillis() - f.lastModified() > 7 * 86_400_000L }?.forEach { f -> f.delete() } } catch (_: Exception) {} }.start()
        Accent.apply(root, whole = true)

        wireControls()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    locked -> { flashBanner("Hold the lock to unlock"); showLockBadge() }
                    nextIn > 0 -> cancelNext()
                    chanPanel.isVisible -> closeChannels()
                    replay -> { flashBanner("Back to live"); startItem(index, resume = true) }
                    digits.isNotEmpty() -> { digits = ""; ui.removeCallbacks(digitTask); numOverlay.isVisible = false }
                    errorPanel.isVisible -> finishSession()
                    isTv && controls.isVisible && engine?.isPlaying == true -> showControls(false)
                    else -> finishSession()
                }
            }
        })
        registerPipReceiver()
        startItem(index.coerceIn(0, items.lastIndex), resume = true)
        ui.post(tick)
        ui.post(verWatch)
    }

    /** A new title was chosen in the app while this player is open (for example in picture-in-picture). */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (PlaySession.payload == null) return
        saveRecord(); report()
        records.clear()
        closeChannels(); cancelNext()
        if (!loadPayload()) return
        Accent.apply(root, whole = true)
        startItem(index.coerceIn(0, items.lastIndex), resume = true)
    }

    private fun loadPayload(): Boolean {
        val payload = PlaySession.payload
        PlaySession.payload = null
        try {
            parse(payload ?: "")
        } catch (e: Exception) {
            Toast.makeText(this, "Couldn't start playback", Toast.LENGTH_LONG).show(); return false
        }
        return items.isNotEmpty()
    }

    private fun parseItem(it: JSONObject): Item {
        val us = it.getJSONArray("urls")
        return Item(
            key = it.optString("key"),
            title = it.optString("title"),
            sub = it.optString("sub"),
            urls = (0 until us.length()).map { j -> us.getJSONObject(j).let { u -> u.getString("url") to u.optString("ext", "").lowercase() } },
            resumeMs = it.optLong("resume", 0),
            hist = it.optJSONObject("hist"),
            sid = it.optString("sid", ""),
            gsid = it.optString("gsid", ""),
            galt = it.optJSONArray("galt")?.let { a -> (0 until a.length()).map { j -> a.optString(j) }.filter { x -> x.isNotEmpty() } } ?: emptyList(),
            num = it.optInt("num", 0),
            skipTmdb = it.optJSONObject("skip")?.optString("tmdb", "") ?: "",
            skipS = it.optJSONObject("skip")?.optInt("s", 0) ?: 0,
            skipE = it.optJSONObject("skip")?.optInt("e", 0) ?: 0,
            vers = it.optJSONArray("vers")?.let { a -> (0 until a.length()).mapNotNull { j -> a.optJSONObject(j) }.map { v ->
                val vu = v.optJSONArray("urls")
                Ver(v.optString("name"), v.optString("sid"), if (vu == null) emptyList() else (0 until vu.length()).map { k -> vu.getJSONObject(k).let { u -> u.getString("url") to u.optString("ext", "").lowercase() } }, v.optInt("arc", 0) == 1,
                    v.optString("rid", ""), v.optString("ats", ""))
            }.filter { v -> v.urls.isNotEmpty() || v.sid.isNotEmpty() } } ?: emptyList(),
            arc = it.optInt("arc", 0) == 1,
            asid = it.optString("asid", ""),
            arcDays = it.optInt("adays", 0),
            ats = it.optString("ats", ""),
            subq = SubSearch.query(it.optJSONObject("subq")),
            logo = it.optString("logo", "").ifEmpty { it.optJSONObject("hist")?.optString("logo", "") ?: "" }
        )
    }

    private fun parse(json: String) {
        val o = JSONObject(json)
        kind = o.optString("kind", "movie")
        index = o.optInt("index", 0)
        val arr = o.getJSONArray("items")
        val list = (0 until arr.length()).map { i -> parseItem(arr.getJSONObject(i)) }.filter { it.urls.isNotEmpty() }.toMutableList()
        Epg.api = if (o.isNull("epgApi")) null else o.optString("epgApi").takeIf { it.startsWith("http") }
        tsBase = if (o.isNull("tsBase")) null else o.optString("tsBase").takeIf { it.startsWith("http") }
        Epg.skew = o.optLong("skew", 0)
        // your own guide (XMLTV) for these channels, from the page
        val xm = o.optJSONObject("xmltv")
        Epg.backup = if (xm == null) emptyMap() else xm.keys().asSequence().associateWith { k ->
            val a = xm.optJSONArray(k)
            if (a == null) emptyList() else (0 until a.length()).mapNotNull { j -> a.optJSONArray(j) }.map { r -> Prog(r.optString(2), r.optString(3), r.optLong(0), r.optLong(1)) }
        }
        val xf = o.optJSONArray("xmltvForced")
        Epg.forced = if (xf == null) emptySet() else (0 until xf.length()).map { j -> xf.optString(j) }.toSet()
        maxCons = o.optInt("maxCons", 0)
        subCfg = if (o.isNull("subweb")) null else SubSearch.cfg(o.optJSONObject("subweb"))
        SubSearch.userAgent = "StreamMe v${BuildConfig.VERSION_NAME} (Android)"
        val pr = o.optJSONObject("prefs")
        val newScale = when (pr?.optString("subSize")) { "s" -> 0.8f; "l" -> 1.3f; "xl" -> 1.65f; else -> 1f }
        val newBg = pr?.optString("subBg")?.ifEmpty { null } ?: "shadow"
        if (newScale != subScale || newBg != subBg) { engine?.release(); engine = null }   // subtitle look is set when an engine starts
        subScale = newScale; subBg = newBg
        webAudioLang = pr?.optString("audioLang") ?: ""; webSubLang = pr?.optString("subLang") ?: ""
        verWait = pr?.optString("verWait")?.ifEmpty { null } ?: "normal"
        tvTarget = o.optJSONObject("tv")?.takeIf { it.optString("host").isNotEmpty() && it.optString("token").isNotEmpty() }
        o.optJSONObject("accent").let { a -> Accent.set(a?.optString("c"), a?.optString("ink"), a == null || a.optInt("def", 0) == 1) }
        feat = o.optJSONObject("feat")
        bgAudio = feat?.optBoolean("bgAudio", pr?.optString("bgAudio") == "on") ?: (pr?.optString("bgAudio") == "on")
        if (!bgAudio) PlaybackService.stop(this)
        defScale = pr?.optString("picMode")?.takeIf { it.isNotEmpty() }?.let { scaleOf(it) } ?: sp.getInt("scale", SCALE_FIT)
        prevIndex = -1
        started = false
        // the channel you watched before this one (it may be in another category)
        if (kind == "live" && !o.isNull("prev")) {
            try {
                val p = parseItem(o.getJSONObject("prev"))
                if (p.urls.isNotEmpty()) {
                    prevIndex = list.indexOfFirst { it.key == p.key }
                    if (prevIndex < 0) { list.add(p); prevIndex = list.lastIndex }
                }
            } catch (_: Exception) {}
        }
        items = list
    }

    private fun wireControls() {
        btnPlay.setOnClickListener { togglePlay() }
        btnRew.setOnClickListener { seekBy(-10_000) }
        btnSkip.setOnClickListener { (btnSkip.tag as? Long)?.let { to -> engine?.seekTo(to + 300) }; btnSkip.isVisible = false }
        btnSkip.setTextColor(Accent.inkColor)
        btnFf.setOnClickListener { seekBy(10_000) }
        btnPrev.setOnClickListener { step(-1) }
        btnNext.setOnClickListener { step(1) }
        btnChannels.setOnClickListener { openChannels() }
        btnLast.setOnClickListener { goLast() }
        btnPip.setOnClickListener { enterPip() }
        btnPip.isVisible = pipSupported && feat("pip")
        findViewById<ImageButton>(R.id.btnBack).setOnClickListener { finishSession() }
        findViewById<ImageButton>(R.id.btnAudio).setOnClickListener { pickTrack(audio = true) }
        findViewById<ImageButton>(R.id.btnSubs).setOnClickListener { pickTrack(audio = false) }
        btnMore.setOnClickListener { showMore() }
        // touch lock (phones and tablets): nothing reacts to touches until you hold the lock
        btnLock.isVisible = !isTv && feat("touchLock")
        btnLock.setOnClickListener { setLocked(true) }
        lockBadge.setOnClickListener { flashBanner("Hold the lock to unlock"); showLockBadge() }
        lockBadge.setOnLongClickListener { setLocked(false); true }
        btnStartOver.setOnClickListener { startOver() }
        btnCast.setOnClickListener { castNow() }
        findViewById<Button>(R.id.btnRetry).setOnClickListener { triedOther = false; urlIdx = 0; retries = 0; verTried = mutableSetOf(verIdx); play(currentPos()) }
        findViewById<Button>(R.id.btnOtherEngine).setOnClickListener { switchEngine(manual = true) }
        findViewById<Button>(R.id.btnErrExternal).setOnClickListener { openExternal() }
        findViewById<Button>(R.id.btnClose).setOnClickListener { finishSession() }

        if (isTv) root.setOnClickListener {
            if (chanPanel.isVisible) closeChannels() else showControls(!controls.isVisible)
        } else setupGestures()
        controls.setOnClickListener { showControls(false) }

        chanList.adapter = chanAdapter
        chanList.setOnItemClickListener { _, _, pos, _ -> closeChannels(); if (pos != index) startItem(pos, resume = true) else showInfo(items[pos]) }

        seek.max = 1000
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                if (tlOn()) { tlMoved(progress); scheduleHide(); return }
                val d = engine?.duration ?: -1
                if (d > 0) { tPos.text = formatTime(progress * d / 1000); showPreview(progress * d / 1000, progress, file = true) }
                if (!userSeeking) { // moved with the remote: seek shortly after the last press
                    remoteSeekUntil = System.currentTimeMillis() + 900
                    ui.removeCallbacks(seekFromBar); ui.postDelayed(seekFromBar, 350)
                }
                scheduleHide()
            }
            override fun onStartTrackingTouch(sb: SeekBar) { userSeeking = true; ui.removeCallbacks(hideControlsTask) }
            override fun onStopTrackingTouch(sb: SeekBar) {
                userSeeking = false
                if (tlOn()) { ui.removeCallbacks(tlGoTask); tlGoTask.run() } else { seekFromBar.run(); hidePreview() }
                scheduleHide()
            }
        })
    }

    private fun sizePanels() {
        val dp = resources.displayMetrics.density
        val w = resources.configuration.screenWidthDp
        (chanPanel.layoutParams as FrameLayout.LayoutParams).width = (minOf(420, (w * 0.82f).toInt()) * dp).toInt()
        (infoCard.layoutParams as FrameLayout.LayoutParams).width =
            if (w > 820) (720 * dp).toInt() else ViewGroup.LayoutParams.MATCH_PARENT
        chanPanel.requestLayout(); infoCard.requestLayout()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!inPip) sizePanels()
    }

    private val seekFromBar = Runnable {
        val d = engine?.duration ?: -1
        if (d > 0) engine?.seekTo(seek.progress * d / 1000)
        ui.removeCallbacks(hidePreviewTask); ui.postDelayed(hidePreviewTask, 700)
    }

    /* ---------------- the live bar ---------------- */

    private fun tlOn(): Boolean {
        val it = items.getOrNull(index) ?: return false
        return kind == "live" && it.arc && tsBase != null && feat("liveBar") && feat("pauseLive") && (!replay || tlAt > 0)
    }
    /** the clock time playing now */
    private fun tlNow(): Long = if (tlAt == 0L) Epg.now() else tlAt + (engine?.position ?: 0L).coerceAtLeast(0)
    /** as far back as the provider keeps it */
    private fun tlFloor(): Long = Epg.now() - (items.getOrNull(index)?.arcDays ?: 0).coerceAtLeast(1) * 86_400_000L
    /** the programme on at that time (or the hour, if the guide has nothing) */
    private fun tlWin(t: Long): Triple<Long, Long, Prog?> {
        val it = items.getOrNull(index)
        val p = it?.let { x -> Epg.peekAny(x.sid, x.eids) }?.lastOrNull { x -> x.start <= t && x.end > t }   // (overlapping: the one that started last)
        if (p != null && p.end > p.start) return Triple(p.start, p.end, p)
        val h = 3_600_000L
        val a = t - t % h
        return Triple(a, a + h, null)
    }
    private fun tlProgress(t: Long, a: Long, b: Long) = ((t - a) * 1000 / (b - a).coerceAtLeast(60_000)).toInt().coerceIn(0, 1000)
    private fun tlDraw() {
        val pos = if (tlPend > 0) tlPend else tlNow()
        val (a, b, _) = tlWin(pos)
        if (!userSeeking && tlPend == 0L) seek.progress = tlProgress(pos, a, b)
        seek.secondaryProgress = tlProgress(Epg.now(), a, b)   // as far as the programme has been on
        seek.keyProgressIncrement = (30_000L * 1000 / (b - a).coerceAtLeast(60_000)).toInt().coerceAtLeast(1)   // the remote: 30 s a press
        tPos.text = clock(a); tDur.text = clock(b)
        val behind = (Epg.now() - pos) / 60_000
        liveBadge.isVisible = tlAt == 0L && tlPend == 0L
        if (tlAt > 0) { subtitle.text = "${clock(pos)}${if (behind > 0) " · $behind min behind live" else ""} · Back returns to live"; subtitle.isVisible = true }
    }
    /** the bar moved (the remote, or a finger): show the spot; the remote goes there a second after the last press */
    private fun tlMoved(progress: Int) {
        val (a, b, _) = tlWin(if (tlPend > 0) tlPend else tlNow())
        val t = (a + (b - a) * progress / 1000).coerceAtMost(Epg.now()).coerceAtLeast(tlFloor())
        tlPend = t
        showPreview(t, progress)
        ui.removeCallbacks(tlGoTask)
        if (!userSeeking) ui.postDelayed(tlGoTask, 1000)
    }
    /** rewind / forward on the live bar */
    private fun tlStep(delta: Long) {
        val t = ((if (tlPend > 0) tlPend else tlNow()) + delta).coerceAtMost(Epg.now()).coerceAtLeast(tlFloor())
        tlPend = t
        val (a, b, _) = tlWin(t)
        seek.progress = tlProgress(t, a, b)
        showControls(true)
        showPreview(t, seek.progress)
        ui.removeCallbacks(tlGoTask); ui.postDelayed(tlGoTask, 1000)
    }
    /** go there: the end of the bar is live, anything before it plays from there through catch-up */
    private fun tlGo(t: Long) {
        hidePreview()
        if (t >= Epg.now() - 20_000) {
            if (replay) { flashBanner("Back to live"); startItem(index, resume = true) } else tlDraw()
            return
        }
        if (replay && kotlin.math.abs(t - tlNow()) < 4000) { tlDraw(); return }
        timeshiftFrom(t, "From")
    }

    /* ---------------- what's at the spot: the time, the programme, and a picture where the account allows ---------------- */

    private fun showPreview(t: Long, progress: Int, file: Boolean = false) {
        if (inPip) return
        ui.removeCallbacks(hidePreviewTask)
        pvTime.text = if (file) formatTime(t) else clock(t)
        val name = if (file) "" else tlWin(t).third?.title.orEmpty()
        pvTitle.text = name; pvTitle.isVisible = name.isNotEmpty()
        seekPv.isVisible = true
        seekPv.post { placePreview(progress) }
        val it = items.getOrNull(index) ?: return
        val fileUrl = if (file) curUrls().getOrNull(urlIdx)?.first ?: return else ""
        val local = file && fileUrl.startsWith("file:")
        if (!feat("scenePreview") || !(maxCons >= 2 || local)) return
        val sc = scene ?: ScenePreview(this, pvFrame, userAgent) { shown -> pvFrame.isVisible = shown; seekPv.post { placePreview(seek.progress) } }.also { scene = it }
        if (file) sc.showFile(fileUrl, t) else arcUrlAt(it, t, 2)?.let { u -> sc.showStream(u) }
    }
    private fun placePreview(progress: Int) {
        if (!seekPv.isVisible || root.width == 0) return
        val sl = IntArray(2); val rl = IntArray(2)
        seek.getLocationInWindow(sl); root.getLocationInWindow(rl)
        val usable = seek.width - seek.paddingLeft - seek.paddingRight
        val x = sl[0] - rl[0] + seek.paddingLeft + usable * progress / 1000
        val lp = seekPv.layoutParams as FrameLayout.LayoutParams
        val bottom = root.height - (sl[1] - rl[1]) + (4 * resources.displayMetrics.density).toInt()
        if (lp.bottomMargin != bottom) { lp.bottomMargin = bottom; seekPv.layoutParams = lp }
        seekPv.translationX = (x - seekPv.width / 2f).coerceIn(8f, (root.width - seekPv.width - 8).toFloat().coerceAtLeast(8f))
    }
    private fun hidePreview() {
        ui.removeCallbacks(hidePreviewTask)
        seekPv.isVisible = false; pvFrame.isVisible = false
        scene?.stop()
    }

    /* ---------------- playback ---------------- */

    private fun startItem(i: Int, resume: Boolean) {
        cancelNext()
        fpsChecked = false; ui.removeCallbacks(fpsTask)
        saveRecord()
        if (bgAudio) ui.post { PlaybackService.update(this, bgControls) }
        replay = false; replayUrl = null
        tlAt = 0; tlPend = 0; ui.removeCallbacks(tlGoTask); hidePreview()
        if (isLive && started && i != index) prevIndex = index
        if (started && i != index) watchNextNow()
        index = i
        if (isLive) speed = 1f
        started = true
        urlIdx = 0; triedOther = false; retries = 0; wasPlaying = false; reconnected = false
        val it = items[i]
        // a version that failed in the last 10 minutes: start with one that didn't
        verIdx = if (canSwitch(it) && VerFail.bad(it.vers[0].sid)) it.vers.indices.firstOrNull { j -> !VerFail.bad(it.vers[j].sid) } ?: 0 else 0
        verTried = mutableSetOf(verIdx)
        segs = null; creditsDone = false; pausedLiveAt = 0; shiftMode = false; btnSkip.isVisible = false
        if (feat("skipIntro") && it.skipTmdb.isNotEmpty() && !isLive) {
            val key = it.key
            Intro.get(it.skipTmdb, it.skipS, it.skipE, 0) { r -> if (items.getOrNull(index)?.key == key) segs = r }
        }
        val name = if (verIdx > 0) it.vers[verIdx].name else it.title
        title.text = if (isLive && it.num > 0) "${it.num}  $name" else name
        subtitle.text = it.sub
        subtitle.isVisible = it.sub.isNotEmpty()
        liveBadge.isVisible = isLive
        val bar = !isLive || tlOn()
        seek.isVisible = bar; tPos.isVisible = bar; tDur.isVisible = bar
        btnRew.isVisible = !isLive || canPauseLive(it); btnFf.isVisible = !isLive
        btnPrev.isVisible = items.size > 1 && (isLive || i > 0)
        btnNext.isVisible = items.size > 1 && (isLive || i < items.lastIndex)
        btnChannels.isVisible = isLive && items.size > 1
        btnLast.isVisible = isLive && prevIndex in items.indices && prevIndex != i
        btnStartOver.isVisible = isLive && it.arc && tsBase != null && Epg.api != null
        btnPip.isVisible = pipSupported && feat("pip")
        btnLock.isVisible = !isTv && feat("touchLock")
        btnCast.isVisible = castOk && feat("cast")
        loadScale(it)
        touchRecord(it)
        engineKind = if (curUrls()[0].second in VLC_FIRST) "vlc" else "exo"
        loadSync(it)
        if (syncA != 0L || syncS != 0L) engineKind = "vlc"   // only VLC can shift sound and subtitles
        play(if (resume) it.resumeMs else 0L)
        if (isLive) showInfo(it)
        updatePipParams()
    }

    private fun play(startMs: Long) {
        hideError()
        spinner.isVisible = true
        val (url, ext) = replayUrl?.let { it to "ts" } ?: curUrls()[urlIdx.coerceAtMost(curUrls().lastIndex)]
        attemptAt = SystemClock.elapsedRealtime(); gotPicture = false; freezeSince = 0; goodSince = 0; lastStartMs = startMs
        ensureEngine()
        langApplied = false
        engine?.preferLanguages(audioPref(), subPref())
        val go = {
            lastLoad = System.currentTimeMillis()
            engine?.load(url, ext, startMs)
            engine?.setScale(scaleMode)
            engine?.setSpeed(if (isLive) 1f else speed)
        }
        // one connection allowed: close the old stream first and give the server a moment, so zapping doesn't hit the limit
        if (maxCons == 1 && lastLoad > 0) { engine?.stop(); ui.removeCallbacks(loadTask); loadTask = Runnable { go() }; ui.postDelayed(loadTask, 400) } else go()
        if (!isLive && !inPip) showControls(true)
    }

    /** skip intro / recap: a button while one is on; the next episode's countdown when the credits start */
    private fun updateSkip() {
        val sg = segs; val e = engine
        if (sg == null || e == null || isLive || replay || !feat("skipIntro")) { if (btnSkip.isVisible) btnSkip.isVisible = false; return }
        val pos = e.position; val dur = e.duration
        var hit: Pair<String, Long>? = null
        for ((kind, list) in listOf("recap" to sg.recap, "intro" to sg.intro)) for (s in list) {
            val end = if (s.end < 0) dur else s.end
            if (end > 0 && pos >= s.start - 1000 && pos < end - 1500) hit = kind to end
        }
        if (hit != null) {
            val label = if (hit.first == "intro") "Skip intro" else "Skip recap"
            btnSkip.tag = hit.second
            if (!btnSkip.isVisible || btnSkip.text != label) { btnSkip.text = label; btnSkip.isVisible = true; if (isTv && !controls.isVisible) btnSkip.requestFocus() }
        } else if (btnSkip.isVisible) btnSkip.isVisible = false
        if (!creditsDone && dur > 0 && index < items.lastIndex && feat("autoNext") && nextIn <= 0 && !sleepAtEnd) {
            val cs = sg.credits.filter { c -> c.start >= dur * 0.6 }.minOfOrNull { c -> c.start }
            if (cs != null && pos >= cs && pos < dur - 2000) { creditsDone = true; nextIn = 11; nextTask.run() }
        }
    }

    /** the sleep timer turns the sound down over its last 45 seconds */
    private fun fadeSleep() {
        val e = engine ?: return
        val left = when {
            sleepUntil > 0 -> sleepUntil - System.currentTimeMillis()
            sleepAtEnd && !isLive && e.duration > 0 -> e.duration - e.position
            else -> Long.MAX_VALUE
        }
        if (left in 0..45_000 && e.isPlaying) { e.setVolume((left / 45_000f).coerceIn(0.03f, 1f)); faded = true }
        else if (faded && left > 45_000) { e.setVolume(1f); faded = false }
    }

    /** the stream links of the version playing now */
    private fun curUrls(): List<Pair<String, String>> {
        val it = items[index]
        return if (verIdx > 0 && verIdx in it.vers.indices && it.vers[verIdx].urls.isNotEmpty()) it.vers[verIdx].urls else it.urls
    }
    private fun canSwitch(it: Item) = feat("verSwitch") && it.vers.size > 1
    /** how long to wait for a picture, and how long a frozen picture is allowed */
    private fun verWaits(): Pair<Long, Long> = when (verWait) { "quick" -> 5000L to 4000L; "patient" -> 15000L to 10000L; else -> 8000L to 6000L }

    /** the next version: not tried in this go, and not failed lately if there's a choice; false when none is left */
    private fun switchVersion(why: String): Boolean {
        val it = items.getOrNull(index) ?: return false
        if (!canSwitch(it)) return false
        val from = it.vers.getOrNull(verIdx) ?: return false
        VerFail.mark(from.sid)
        val left = it.vers.indices.filter { j -> j !in verTried && (!replay || it.vers[j].arc) }
        val nx = left.firstOrNull { j -> !VerFail.bad(it.vers[j].sid) } ?: left.firstOrNull() ?: return false
        val v = it.vers[nx]
        Diag.log(this, "switch version ($why): ${from.name} -> ${v.name}")
        val pos = if (isLive) 0L else currentPos().takeIf { p -> p > 5000 } ?: lastStartMs
        verIdx = nx; verTried.add(nx); urlIdx = 0; retries = 0; reconnected = false; triedOther = false
        if (replay) replayUrl = replayUrl?.replace(Regex("/[^/]+\\.ts$"), "/${v.sid}.ts")
        engineKind = if (curUrls().firstOrNull()?.second in VLC_FIRST || syncA != 0L || syncS != 0L) "vlc" else "exo"
        title.text = if (isLive && it.num > 0) "${it.num}  ${v.name}" else v.name
        flashBanner("${from.name} isn't working — switched to ${v.name}")
        play(pos)
        return true
    }

    /** every second: no picture in time, or a picture that froze */
    private val verWatch = object : Runnable {
        override fun run() {
            ui.postDelayed(this, 1000)
            val it = items.getOrNull(index) ?: return
            if (!started || attemptAt == 0L || !canSwitch(it) || errorPanel.isVisible) return
            val now = SystemClock.elapsedRealtime()
            val (startW, frzW) = verWaits()
            if (!gotPicture) {
                if (now - attemptAt > startW) { attemptAt = 0; switchVersion("no picture") }
                return
            }
            if (buffering && freezeSince == 0L) freezeSince = now
            if (freezeSince > 0 && now - freezeSince > frzW) {
                freezeSince = 0
                if (!reconnected) { reconnected = true; flashBanner("Reconnecting…"); play(if (isLive) 0L else currentPos()) }
                else switchVersion("freeze")
            } else if (reconnected && goodSince > 0 && now - goodSince > 30_000) reconnected = false
        }
    }

    private var enginePass = false
    private var engineSound = 0
    /** even sound between channels: 0 off, 1 even, 2 night mode; never with passthrough */
    private fun soundLevel() = if (feat("passthrough", false) || !feat("evenSound", false)) 0 else if (feat("nightSound", false)) 2 else 1
    private fun ensureEngine() {
        val want = engineKind
        val have = when (engine) { is VlcEngine -> "vlc"; is ExoEngine -> "exo"; else -> "" }
        val snd = soundLevel()
        if (want == have && enginePass == feat("passthrough", false) && engineSound == snd) return
        engine?.release(); engine = null
        exoView.isVisible = want == "exo"
        vlcView.isVisible = want == "vlc"
        val pass = feat("passthrough", false)
        engine = if (want == "vlc") VlcEngine(this, vlcView, this, subScale, subBg, pass, snd) else ExoEngine(this, exoView, this, userAgent, subScale, subBg, pass, snd)
        enginePass = pass; engineSound = snd
        engine?.setSync(syncA, syncS)
    }

    private fun switchEngine(manual: Boolean) {
        val pos = if (isLive) 0 else currentPos()
        engineKind = if (engineKind == "vlc") "exo" else "vlc"
        if (manual) triedOther = true
        Toast.makeText(this, "Using the " + (if (engineKind == "vlc") "VLC" else "ExoPlayer") + " engine", Toast.LENGTH_SHORT).show()
        play(pos)
    }

    private fun currentPos(): Long = engine?.position?.takeIf { it > 0 } ?: 0L

    /** catch-up comes from the version playing if the provider records it, otherwise from a version of the same channel
     *  that has it: that provider's catch-up address and the channel's id there */
    private fun arcSrc(it: Item): Pair<String, String>? {
        val v = it.vers.getOrNull(verIdx)?.takeIf { v -> v.arc }
        if (v != null) return (v.ats.ifEmpty { tsBase ?: return null }) to v.rid.ifEmpty { v.sid }
        return (it.ats.ifEmpty { tsBase ?: return null }) to it.asid.ifEmpty { it.sid }
    }
    private fun canPauseLive(it: Item?) = it != null && isLive && !replay && it.arc && tsBase != null && feat("pauseLive")
    private fun togglePlay() {
        val e = engine ?: return
        val it = items.getOrNull(index)
        if (e.isPlaying) {
            e.pause()
            if (canPauseLive(it)) { pausedLiveAt = System.currentTimeMillis(); flashBanner("Paused · Play carries on from here") }
            if (!inPip) showControls(true)
        } else if (pausedLiveAt > 0 && canPauseLive(it) && System.currentTimeMillis() - pausedLiveAt > 4000) {
            val at = pausedLiveAt; pausedLiveAt = 0; timeshiftFrom(at, "Paused at")
        } else { pausedLiveAt = 0; e.play() }
    }

    /** the provider's own clock, worked out from its guide: the guide's times are in it */
    private fun serverOffset(it: Item): Long {
        val cur = Epg.peekAny(it.sid, it.eids)?.let { Epg.nowNext(it).first } ?: return 0L
        val m = Regex("^(\\d{4})-(\\d{2})-(\\d{2})[ T](\\d{2}):(\\d{2})").find(cur.raw) ?: return 0L
        val local = java.util.Calendar.getInstance().apply {
            set(m.groupValues[1].toInt(), m.groupValues[2].toInt() - 1, m.groupValues[3].toInt(), m.groupValues[4].toInt(), m.groupValues[5].toInt(), 0); set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        return Math.round((local - cur.start) / 900_000.0) * 900_000L
    }

    /** the provider's catch-up address from a moment on, in its own clock */
    private fun arcUrlAt(it: Item, atMs: Long, mins: Int): String? {
        val (base, sid) = arcSrc(it) ?: return null
        val t = atMs + serverOffset(it)
        val start = SimpleDateFormat("yyyy-MM-dd:HH-mm", Locale.US).format(Date(t - t % 60_000L))
        return "$base$mins/$start/$sid.ts"
    }

    /** carry on from a moment in the past through the provider's catch-up; Back returns to live */
    private fun timeshiftFrom(atMs: Long, label: String) {
        val it = items.getOrNull(index) ?: return
        replayUrl = arcUrlAt(it, atMs, 240) ?: return
        val t = atMs + serverOffset(it)
        tlAt = atMs - t % 60_000L; tlPend = 0
        replay = true; shiftMode = true
        urlIdx = 0; triedOther = false; retries = 0; wasPlaying = false
        engineKind = "exo"
        subtitle.text = "$label ${SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(atMs))} · Back returns to live"; subtitle.isVisible = true
        liveBadge.isVisible = false; btnStartOver.isVisible = false
        seek.isVisible = true; tPos.isVisible = true; tDur.isVisible = true; btnRew.isVisible = true; btnFf.isVisible = true
        infoCard.isVisible = false
        play(0)
    }

    private fun seekBy(delta: Long) {
        if (tlOn()) { tlStep(if (delta < 0) -maxOf(30_000L, -delta) else maxOf(30_000L, delta)); return }
        if (isLive && !replay) { if (delta < 0 && canPauseLive(items.getOrNull(index))) { flashBanner("Back about 30 seconds"); timeshiftFrom(System.currentTimeMillis() - 30_000, "From") }; return }
        if (isLive && replay && engine?.duration?.let { d -> d <= 0 } == true) return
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

    private fun goLast() {
        if (!isLive) return
        if (prevIndex in items.indices && prevIndex != index) startItem(prevIndex, resume = true)
        else if (!inPip) Toast.makeText(this, "No previous channel yet", Toast.LENGTH_SHORT).show()
    }

    /* ---------------- engine callbacks ---------------- */

    override fun onState(buffering: Boolean, playing: Boolean) {
        spinner.isVisible = buffering
        this.buffering = buffering
        if (!buffering) freezeSince = 0
        if (playing) { gotPicture = true; if (goodSince == 0L) goodSince = SystemClock.elapsedRealtime() }
        btnPlay.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
        if (playing) {
            wasPlaying = true; retries = 0
            hideError()
            scheduleHide()
            if (!fpsChecked) { fpsChecked = true; ui.removeCallbacks(fpsTask); fpsTries = 0; fpsFrames = -1; ui.postDelayed(fpsTask, 1200) }
        }
        if (playing != lastPlaying) { lastPlaying = playing; updatePipParams(); if (bgAudio) PlaybackService.update(this, bgControls) }
    }

    override fun onEnded() {
        if (isLive) { onError("The stream ended", false); return }
        if (replay) { flashBanner("Back to live"); startItem(index, resume = true); return }
        saveRecord(ended = true)
        if (sleepAtEnd) { sleepAtEnd = false; Toast.makeText(this, "Sleep timer — good night!", Toast.LENGTH_LONG).show(); finishSession(); return }
        if (index < items.lastIndex) {
            if (feat("autoNext")) { nextIn = 6; nextTask.run() }
            else { showControls(true); btnNext.requestFocus(); flashBanner("Press Next for the next episode") }
        } else finishSession()
    }

    override fun onError(message: String, decode: Boolean) {
        Diag.log(this, "${engine?.name ?: "player"}${if (decode) " (format)" else ""}: $message")
        val pos = if (isLive) 0L else currentPos()
        val it = items.getOrNull(index) ?: return
        // live channel dropped after playing: reconnect a couple of times
        if (!decode && isLive && wasPlaying && retries < (if (canSwitch(it)) 1 else 2)) {
            retries++; wasPlaying = false
            flashBanner("Reconnecting…" + " ($retries/2)")
            ui.postDelayed({ play(0) }, 1500L * retries)
            return
        }
        // the other stream format (.m3u8 / .ts) for live channels
        // carrying on from a pause didn't work (the provider's catch-up may not have the last minutes yet): back to live
        if (shiftMode && replay) { shiftMode = false; flashBanner("Couldn't carry on from there — back to live"); startItem(index, resume = true); return }
        // a clear error: the next version at once (a quick refusal first tries this version's other format)
        val quickAlt = !decode && !replay && attemptAt > 0 && SystemClock.elapsedRealtime() - attemptAt < 2500 && urlIdx < curUrls().lastIndex
        if (canSwitch(it) && !quickAlt && switchVersion(if (decode) "format" else "error")) return
        if (!decode && !replay && urlIdx < curUrls().lastIndex) { urlIdx++; play(pos); return }
        // the other engine
        if (!triedOther) {
            triedOther = true
            engineKind = if (engineKind == "vlc") "exo" else "vlc"
            flashBanner("Trying the " + (if (engineKind == "vlc") "VLC" else "ExoPlayer") + " engine…")
            play(pos)
            return
        }
        showError(if (verTried.size > 1) "$message\n\nTried: " + verTried.mapNotNull { j -> it.vers.getOrNull(j)?.name }.joinToString(", ") else message)
    }

    override fun onTracksChanged() {
        updatePipParams()
        if (!langApplied) applyLangs()
    }

    /* ---------------- remembered languages ---------------- */

    private fun audioPref() = if (!feat("langMemory")) "" else sp.getString("audioLang", null) ?: webAudioLang
    private fun subPref() = if (!feat("langMemory")) "" else sp.getString("subLang", null) ?: webSubLang

    private fun applyLangs() {
        val e = engine ?: return
        if (e !is VlcEngine) { langApplied = true; return }   // ExoPlayer picks them itself (preferLanguages)
        val at = e.audioTracks()
        if (at.isEmpty()) return
        langApplied = true
        at.firstOrNull { langMatches(it, audioPref()) }?.let { if (!it.selected) e.selectAudio(it) }
        val sl = subPref()
        if (sl.isNotEmpty() && sl != "off") e.subtitleTracks().firstOrNull { langMatches(it, sl) }?.let { if (!it.selected) e.selectSubtitle(it) }
    }

    /* ---------------- UI ---------------- */

    private fun showControls(show: Boolean) {
        if (inPip) { controls.isVisible = false; return }
        if (locked && show) return
        controls.isVisible = show
        ui.removeCallbacks(hideControlsTask)
        if (show) {
            infoCard.isVisible = false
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
        if (inPip) return
        banner.text = text
        banner.isVisible = true
        ui.removeCallbacks(hideBannerTask)
        ui.postDelayed(hideBannerTask, 2500)
    }

    private fun cancelNext() {
        if (nextIn > 0) { nextIn = 0; banner.isVisible = false }
        ui.removeCallbacks(nextTask)
    }

    private fun clock(ms: Long): String = DateFormat.getTimeFormat(this).format(Date(ms))

    /** The now / next card shown when the channel changes. */
    private fun showInfo(it: Item) {
        if (inPip) return
        icNum.text = if (it.num > 0) it.num.toString() else ""
        icNum.isVisible = it.num > 0
        icName.text = it.title
        icClock.text = clock(Epg.now())
        val guide = (Epg.api != null && it.esid.isNotEmpty()) || Epg.hasBackup(it.sid)
        icNow.isVisible = guide; icBar.isVisible = false; icNext.isVisible = false
        if (guide) {
            val cached = Epg.peekAny(it.sid, it.eids)
            if (cached != null) fillInfo(cached) else {
                icNow.text = "Loading the programme guide…"
                Epg.getAny(it.sid, it.eids) { list -> if (items.getOrNull(index)?.sid == it.sid) fillInfo(list) }
            }
        }
        if (!controls.isVisible && !chanPanel.isVisible) infoCard.isVisible = true
        ui.removeCallbacks(hideInfoTask)
        ui.postDelayed(hideInfoTask, 5000)
    }

    private fun fillInfo(list: List<Prog>) {
        val (cur, next, _) = Epg.nowNext(list)
        if (cur == null && next == null) { icNow.text = "No programme guide for this channel"; icBar.isVisible = false; icNext.isVisible = false; return }
        icNow.text = if (cur != null) "Now   ${cur.title.ifEmpty { "Untitled" }}   ·   ${clock(cur.start)} – ${clock(cur.end)}" else "Nothing listed right now"
        icBar.isVisible = cur != null
        if (cur != null) icBar.progress = cur.pct()
        icNext.isVisible = next != null
        if (next != null) icNext.text = "Next   ${clock(next.start)}   ${next.title.ifEmpty { "Untitled" }}"
    }

    /* ---------------- channel list ---------------- */

    private val chanAdapter: BaseAdapter = object : BaseAdapter() {
        override fun getCount() = items.size
        override fun getItem(position: Int): Any = items[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val v = convertView ?: LayoutInflater.from(parent.context).inflate(R.layout.item_channel, parent, false).also { n -> Accent.apply(n) }
            val it = items[position]
            v.findViewById<TextView>(R.id.chNum).text = (if (it.num > 0) it.num else position + 1).toString()
            v.findViewById<TextView>(R.id.chName).text = it.title
            v.findViewById<View>(R.id.chArc).isVisible = it.arc
            val now = v.findViewById<TextView>(R.id.chNow)
            val bar = v.findViewById<ProgressBar>(R.id.chBar)
            val guide = if ((Epg.api != null && it.esid.isNotEmpty()) || Epg.hasBackup(it.sid)) Epg.peekAny(it.sid, it.eids) else null
            if (guide != null) {
                val (cur, next, _) = Epg.nowNext(guide)
                now.text = cur?.title?.ifEmpty { "Untitled" } ?: next?.let { n -> "${clock(n.start)}  ${n.title}" } ?: "No guide info"
                bar.isVisible = cur != null
                if (cur != null) bar.progress = cur.pct()
            } else {
                now.text = if (position == index) "Playing now" else ""
                bar.isVisible = false
                if (Epg.api != null && it.esid.isNotEmpty()) Epg.getAny(it.sid, it.eids) { _ -> ui.removeCallbacks(refreshListTask); ui.postDelayed(refreshListTask, 200) }
            }
            now.isVisible = now.text.isNotEmpty()
            v.isActivated = position == index
            return v
        }
    }

    private fun openChannels() {
        if (!isLive || items.size <= 1 || inPip) return
        showControls(false)
        infoCard.isVisible = false
        chanHead.text = "Channels · ${items.size}"
        chanPanel.isVisible = true
        chanAdapter.notifyDataSetChanged()
        chanList.requestFocus()
        chanList.setSelectionFromTop(index, (chanList.height / 3).coerceAtLeast(0))
        chanList.post { chanList.setSelectionFromTop(index, chanList.height / 3) }
    }

    private fun closeChannels() {
        if (!chanPanel.isVisible) return
        chanPanel.isVisible = false
        root.requestFocus()
    }

    /* ---------------- number keys ---------------- */

    private fun pressDigit(d: Int) {
        digits = (digits + d).takeLast(4)
        numOverlay.text = digits
        numOverlay.isVisible = !inPip
        ui.removeCallbacks(digitTask)
        ui.postDelayed(digitTask, 1500)
    }

    private fun jumpToNumber() {
        val n = digits.toIntOrNull(); digits = ""
        numOverlay.isVisible = false
        if (n == null || n <= 0) return
        var i = items.indexOfFirst { it.num == n }
        if (i < 0 && items.all { it.num == 0 } && n <= items.size) i = n - 1
        if (i < 0) { Toast.makeText(this, "Channel $n isn't in this list", Toast.LENGTH_SHORT).show(); return }
        closeChannels()
        if (i != index) startItem(i, resume = true) else showInfo(items[i])
    }

    private fun digitOf(code: Int): Int = when (code) {
        in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> code - KeyEvent.KEYCODE_0
        in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> code - KeyEvent.KEYCODE_NUMPAD_0
        else -> -1
    }

    /* ---------------- updateProgress / errors / tracks ---------------- */

    private fun updateProgress() {
        val e = engine ?: return
        if (tlOn()) { tlDraw(); return }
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
        Diag.log(this, "could not play ${if (isLive) "channel" else kind}: $message")
        spinner.isVisible = false
        errTitle.text = if (isLive) "This channel won't play" else "This video won't play"
        errMsg.text = "Both players (ExoPlayer and VLC) failed. The stream may be offline, or your provider refused the connection." + "\n\n$message"
        errorPanel.isVisible = true
        controls.isVisible = false
        infoCard.isVisible = false
        // the real reason is often the account's connection limit: ask the provider
        Epg.api?.let { base ->
            Thread {
                try {
                    val c = java.net.URL(base).openConnection() as java.net.HttpURLConnection
                    c.connectTimeout = 8000; c.readTimeout = 8000
                    val ui = JSONObject(c.inputStream.bufferedReader().use { it.readText() }).optJSONObject("user_info")
                    c.disconnect()
                    val max = ui?.optString("max_connections")?.toIntOrNull() ?: 0
                    val act = ui?.optString("active_cons")?.toIntOrNull() ?: 0
                    if (max > 0 && act >= max) ui?.let {
                        this.ui.post {
                            if (errorPanel.isVisible) {
                                errTitle.text = "Your account is busy"
                                errMsg.text = "Too many connections: your account allows $max at a time and $act ${if (act == 1) "is" else "are"} in use. Stop playback on another device or app, then press Try again."
                            }
                        }
                    }
                } catch (_: Exception) {}
            }.start()
        }
        findViewById<Button>(R.id.btnRetry).requestFocus()
    }

    private fun hideError() { errorPanel.isVisible = false }

    private fun pickTrack(audio: Boolean) {
        val e = engine ?: return
        val list = if (audio) e.audioTracks() else e.subtitleTracks()
        val web = !audio && canFindSubs()
        if (web) {   // with Find subtitles… at the end
            ui.removeCallbacks(hideControlsTask)
            val labels = (listOf("Off") + list.map { it.label } + listOf("Find subtitles…")).toTypedArray()
            val checked = list.indexOfFirst { it.selected }.let { if (it < 0) 0 else it + 1 }
            AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Subtitles")
                .setSingleChoiceItems(labels, checked) { d, w ->
                    d.dismiss()
                    when {
                        w == labels.lastIndex -> findSubs()
                        else -> {
                            e.selectSubtitle(if (w == 0) null else list[w - 1])
                            if (feat("langMemory")) sp.edit().putString("subLang", if (w == 0) "off" else list[w - 1].lang.ifEmpty { list[w - 1].label }).apply()
                            scheduleHide()
                        }
                    }
                }
                .setOnCancelListener { scheduleHide() }
                .show()
            return
        }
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
                // remember the language for next time
                if (feat("langMemory")) {
                    if (audio) sp.edit().putString("audioLang", list[w].lang.ifEmpty { list[w].label }).apply()
                    else sp.edit().putString("subLang", if (w == 0) "off" else list[w - 1].lang.ifEmpty { list[w - 1].label }).apply()
                }
                d.dismiss(); scheduleHide()
            }
            .setOnCancelListener { scheduleHide() }
            .show()
    }

    /* ---------------- subtitles from the internet (Beta): SubDL, then OpenSubtitles ---------------- */

    private fun canFindSubs() = feat("subSearch", false) && subCfg != null && items.getOrNull(index)?.subq != null && !isLive && replayUrl == null

    private fun findSubs() {
        val c = subCfg ?: return
        val it = items.getOrNull(index) ?: return
        val q = it.subq ?: return
        val key = it.key
        if (subHits.containsKey(key)) { showSubHits(c, q, key); return }
        flashBanner("Looking for subtitles…")
        Thread {
            val res = try { Result.success(SubSearch.search(c, q)) } catch (e: Exception) { Result.failure(e) }
            ui.post {
                if (isFinishing || items.getOrNull(index)?.key != key) return@post
                banner.isVisible = false
                res.onSuccess { l -> subHits[key] = l; showSubHits(c, q, key) }
                    .onFailure { e -> Toast.makeText(this, "Couldn’t search: ${e.message}", Toast.LENGTH_LONG).show(); scheduleHide() }
            }
        }.start()
    }

    private fun showSubHits(c: SubSearch.Cfg, q: SubSearch.Query, key: String) {
        val l = subHits[key].orEmpty()
        if (l.isEmpty()) { Toast.makeText(this, "Nothing found in your languages", Toast.LENGTH_LONG).show(); scheduleHide(); return }
        val names = l.map { h -> "${langLabel(h.lang)} · ${h.name}${if (h.hi) " · HI" else ""}" }.toTypedArray()
        dialog("Subtitles on the internet", names, -1) { w ->
            val h = l[w]
            flashBanner("Getting the subtitles…")
            Thread {
                val res = try { Result.success(SubSearch.fetch(c, h, q, java.io.File(cacheDir, "subs"))) } catch (e: Exception) { Result.failure(e) }
                ui.post {
                    if (isFinishing || items.getOrNull(index)?.key != key) return@post
                    banner.isVisible = false
                    res.onSuccess { f ->
                        engine?.addSubtitle(f, h.lang, "${langLabel(h.lang)} · ${if (h.src == "subdl") "SubDL" else "OpenSubtitles"}")
                        Toast.makeText(this, "Subtitles added", Toast.LENGTH_SHORT).show()
                    }.onFailure { e -> Toast.makeText(this, "Couldn’t get the subtitles: ${e.message}", Toast.LENGTH_LONG).show() }
                }
            }.start()
        }
    }

    private fun langLabel(code: String): String = try { Locale.forLanguageTag(code).getDisplayLanguage(Locale.getDefault()).ifEmpty { code.uppercase() } } catch (_: Exception) { code.uppercase() }

    /** Only offered when both engines failed: hand the stream to VLC or another installed video app. */
    private fun openExternal() {
        val it = items.getOrNull(index) ?: return
        engine?.pause()
        openInExternalPlayer(curUrls()[urlIdx.coerceAtMost(curUrls().lastIndex)].first, it.title + if (it.sub.isNotEmpty()) " · ${it.sub}" else "")
    }

    /* ---------------- more: picture fit, speed, sleep timer, engine ---------------- */

    private val scaleNames get() = arrayOf("Fit", "Zoom (fill the screen)", "Stretch", "16:9", "4:3")
    private fun scaleOf(s: String) = when (s) { "zoom" -> SCALE_ZOOM; "stretch" -> SCALE_STRETCH; "16:9" -> SCALE_169; "4:3" -> SCALE_43; else -> SCALE_FIT }
    private val picSp by lazy { getSharedPreferences("picture", MODE_PRIVATE) }
    private fun loadScale(it: Item) {
        scaleMode = (if (feat("picMemory")) picSp.getInt(syncKey(it), -1) else -1).takeIf { m -> m in 0..4 } ?: defScale
    }
    private val speeds = floatArrayOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
    private fun speedName(f: Float) = if (f == 1f) "Normal" else (if (f % 1f == 0f) f.toInt().toString() else f.toString()) + "×"
    private fun sleepName(): String = when {
        sleepAtEnd -> "end of this " + if (kind == "ep") "episode" else "movie"
        sleepUntil > System.currentTimeMillis() -> "${((sleepUntil - System.currentTimeMillis()) / 60000) + 1} " + "min left"
        else -> "off"
    }

    private fun dialog(title: String, items: Array<String>, checked: Int, pick: (Int) -> Unit) {
        ui.removeCallbacks(hideControlsTask)
        val b = AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle(title)
        if (checked >= 0) b.setSingleChoiceItems(items, checked) { d, w -> d.dismiss(); pick(w); scheduleHide() }
        else b.setItems(items) { d, w -> d.dismiss(); pick(w); scheduleHide() }
        b.setOnCancelListener { scheduleHide() }.show()
    }

    private fun showMore() {
        val opts = mutableListOf<Pair<String, () -> Unit>>()
        opts += "Picture: ${scaleNames[scaleMode]}" to { pickScale() }
        if (!isLive && feat("speed")) opts += "Speed: ${speedName(speed)}" to { pickSpeed() }
        if (feat("sleep")) opts += "Sleep timer: ${sleepName()}" to { pickSleep() }
        if (feat("sync")) {
            opts += "Sound sync: ${syncName(syncA)}" to { pickSync(true) }
            opts += "Subtitle sync: ${syncName(syncS)}" to { pickSync(false) }
        }
        if (feat("streamInfo")) opts += "Stream info" to { showStreamInfo() }
        tvTarget?.let { t -> if (!isTv && feat("playOnTv")) opts += "Play on ${t.optString("name").ifEmpty { "your TV" }}" to { sendToTv(t) } }
        if (!isTv && feat("touchLock")) opts += "Lock the screen" to { setLocked(true) }
        opts += "Player engine: ${engine?.name ?: ""} (switch)" to { switchEngine(manual = true) }
        dialog("Options", opts.map { it.first }.toTypedArray(), -1) { opts[it].second() }
    }

    /** Play on your TV: the TV takes over from here, and the phone stops */
    private fun sendToTv(t: JSONObject) {
        val it = items.getOrNull(index) ?: return
        val pos = if (isLive) 0L else currentPos()
        val body = JSONObject().put("key", it.key).put("title", it.title).put("sub", it.sub).put("pos", pos / 1000.0)
            .put("dur", (engine?.duration ?: 0L) / 1000.0).put("hist", it.hist ?: JSONObject()).put("from", Remote.deviceName(this)).toString()
        flashBanner("Sending to ${t.optString("name").ifEmpty { "your TV" }}…")
        Remote.post("http://${t.optString("host")}:${t.optInt("port")}/play", body, t.optString("token")) { st, _ ->
            when (st) {
                200 -> { Toast.makeText(this, "Playing on ${t.optString("name").ifEmpty { "your TV" }}", Toast.LENGTH_SHORT).show(); finishSession() }
                403 -> flashBanner("The TV doesn't know this phone any more. Pair it again in Settings → Player.")
                else -> flashBanner("The TV didn't answer. Is StreamMe open on it, on the same network?")
            }
        }
    }

    /** the home screen's Continue watching row (Android TV / Google TV) */
    private fun watchNextNow() {
        if (!isTv || isLive || replay || !feat("watchNext")) return
        val it = items.getOrNull(index) ?: return
        val e = engine ?: return
        val pos = e.position; val dur = e.duration
        val h = it.hist
        val poster = h?.optString("img")?.ifEmpty { null } ?: h?.optString("logo")?.ifEmpty { null } ?: it.logo
        val title = if (kind == "ep") it.title else it.title
        val ctx = applicationContext
        Thread { WatchNext.update(ctx, it.key, title, it.sub, poster, pos, dur, kind == "ep") }.start()
    }

    /* ---------- sound and subtitle sync: remembered per channel, per film and per series ---------- */
    private fun syncKey(it: Item): String = if (kind == "ep") "series:" + it.title else it.key
    private fun loadSync(it: Item) {
        if (!feat("sync")) { syncA = 0L; syncS = 0L; return }
        val v = getSharedPreferences("sync", MODE_PRIVATE).getString(syncKey(it), null)?.split(",")
        syncA = v?.getOrNull(0)?.toLongOrNull() ?: 0L; syncS = v?.getOrNull(1)?.toLongOrNull() ?: 0L
    }
    private fun saveSync() {
        val it = items.getOrNull(index) ?: return
        val p = getSharedPreferences("sync", MODE_PRIVATE).edit()
        if (syncA == 0L && syncS == 0L) p.remove(syncKey(it)) else p.putString(syncKey(it), "$syncA,$syncS")
        p.apply()
    }
    private fun syncName(ms: Long) = if (ms == 0L) "off" else (if (ms > 0) "+" else "−") + "%.1f s".format(kotlin.math.abs(ms) / 1000.0)

    private fun pickSync(audio: Boolean) {
        ui.removeCallbacks(hideControlsTask)
        val d = resources.displayMetrics.density
        val value = TextView(this).apply { textSize = 22f; setTextColor(android.graphics.Color.WHITE); gravity = android.view.Gravity.CENTER; minWidth = (110 * d).toInt() }
        val hint = TextView(this).apply {
            textSize = 13.5f; setTextColor(0xFFB8B8C4.toInt())
            text = (if (audio) "Plus: the sound comes later. Minus: earlier." else "Plus: subtitles come later. Minus: earlier.")
                .plus(if (engine?.canSync != true) "\n" + "The player switches to the VLC engine for this." else "")
            setPadding(0, (10 * d).toInt(), 0, 0)
        }
        fun show() { value.text = syncName(if (audio) syncA else syncS).let { if (it == "off") "0.0 s" else it } }
        fun change(step: Long) {
            if (step == 0L) { if (audio) syncA = 0 else syncS = 0 } else if (audio) syncA = (syncA + step).coerceIn(-10_000, 10_000) else syncS = (syncS + step).coerceIn(-30_000, 30_000)
            show(); saveSync()
            if (engine?.canSync == true) engine?.setSync(syncA, syncS)
            else if (syncA != 0L || syncS != 0L) { engineKind = "vlc"; triedOther = true; play(currentPos()) }   // VLC picks up the sync when it starts
        }
        fun btn(label: String, step: Long) = android.widget.Button(this).apply { text = label; isAllCaps = false; setOnClickListener { change(step) } }
        val row = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER
            addView(btn("−1 s", -1000)); addView(btn("−0.1", -100)); addView(value); addView(btn("+0.1", 100)); addView(btn("+1 s", 1000))
        }
        val box = android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.VERTICAL; setPadding((20 * d).toInt(), (12 * d).toInt(), (20 * d).toInt(), 0); addView(row); addView(hint) }
        show()
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(if (audio) "Sound sync" else "Subtitle sync")
            .setView(box)
            .setNeutralButton("Reset") { _, _ -> change(0) }
            .setPositiveButton("Done") { _, _ -> scheduleHide() }
            .setOnCancelListener { scheduleHide() }
            .show()
    }

    private fun showStreamInfo() {
        val it = items.getOrNull(index)
        val rows = mutableListOf<Pair<String, String>>()
        rows += "Engine" to (engine?.name ?: "?")
        rows += engine?.info().orEmpty()
        val ext = replayUrl?.let { "ts" } ?: it?.let { _ -> curUrls().getOrNull(urlIdx)?.second }
        if (!ext.isNullOrEmpty()) rows += "Stream" to ext.uppercase() + if (replay) " · " + "replay" else ""
        if (syncA != 0L || syncS != 0L) rows += "Sync" to "sound ${syncName(syncA)} · subtitles ${syncName(syncS)}"
        try { rows += "Network estimate" to "${androidx.media3.exoplayer.upstream.DefaultBandwidthMeter.getSingletonInstance(this).bitrateEstimate / 1000} kbit/s" } catch (_: Exception) {}
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Stream info")
            .setMessage(rows.joinToString("\n") { (k, v) -> "$k: $v" })
            .setPositiveButton("OK") { _, _ -> scheduleHide() }
            .setOnCancelListener { scheduleHide() }
            .show()
    }

    /* ---------- touch lock ---------- */
    private val hideLockTask = Runnable { if (locked) lockBadge.isVisible = false }
    private fun showLockBadge() { lockBadge.isVisible = true; ui.removeCallbacks(hideLockTask); ui.postDelayed(hideLockTask, 2500) }
    private fun setLocked(on: Boolean) {
        locked = on
        if (on) { showControls(false); chanPanel.isVisible = false; infoCard.isVisible = false; showLockBadge(); flashBanner("Screen locked · hold the lock to unlock") }
        else { ui.removeCallbacks(hideLockTask); lockBadge.isVisible = false; flashBanner("Unlocked"); showControls(true) }
    }

    private fun pickScale() = dialog("Picture", scaleNames, scaleMode) { m ->
        scaleMode = m; engine?.setScale(m)
        val it = items.getOrNull(index)
        if (feat("picMemory") && it != null) {
            if (m == defScale) picSp.edit().remove(syncKey(it)).apply() else picSp.edit().putInt(syncKey(it), m).apply()
            val what = when { isLive -> "this channel"; kind == "ep" -> "this series"; else -> "this film" }
            flashBanner("${scaleNames[m]} · remembered for $what")
        } else flashBanner(scaleNames[m])
    }

    private fun pickSpeed() = dialog("Speed", speeds.map { speedName(it) }.toTypedArray(), speeds.indexOfFirst { it == speed }) {
        speed = speeds[it]; engine?.setSpeed(speed); flashBanner("Speed: ${speedName(speed)}")
    }

    private fun pickSleep() {
        val mins = intArrayOf(0, 15, 30, 45, 60, 90, -1)
        val names = arrayOf("Off", "15 minutes", "30 minutes", "45 minutes", "60 minutes", "90 minutes", "At the end of this " + if (kind == "ep") "episode" else "movie")
        val shown = if (isLive) names.copyOf(6).requireNoNulls() else names
        dialog("Sleep timer", shown, -1) { w ->
            ui.removeCallbacks(sleepTask); sleepAtEnd = false; sleepUntil = 0
            when (val m = mins[w]) {
                0 -> flashBanner("Sleep timer off")
                -1 -> { sleepAtEnd = true; flashBanner("Stops at the end of this one") }
                else -> { sleepUntil = System.currentTimeMillis() + m * 60_000L; ui.postDelayed(sleepTask, m * 60_000L); flashBanner("Sleep timer: $m minutes") }
            }
        }
    }

    /* ---------------- start over (live channels your provider records) ---------------- */

    private fun startOver() {
        val it = items.getOrNull(index) ?: return
        val base = tsBase ?: return
        val list = Epg.peekAny(it.sid, it.eids)
        if (list == null) { Epg.getAny(it.sid, it.eids) { l -> if (l.isNotEmpty()) startOver() else Toast.makeText(this, "No programme info for this channel right now", Toast.LENGTH_SHORT).show() }; return }
        val cur = Epg.nowNext(list).first ?: run { Toast.makeText(this, "No programme info for this channel right now", Toast.LENGTH_SHORT).show(); return }
        val m = Regex("^(\\d{4}-\\d{2}-\\d{2})[ T](\\d{2}):(\\d{2})").find(cur.raw)
        val start = m?.let { g -> "${g.groupValues[1]}:${g.groupValues[2]}-${g.groupValues[3]}" }
            ?: SimpleDateFormat("yyyy-MM-dd:HH-mm", Locale.US).format(Date(cur.start))
        val dur = ((cur.end - cur.start) / 60_000L).coerceAtLeast(1)
        val (abase, asid) = arcSrc(it) ?: (base to it.sid)
        replayUrl = "$abase$dur/$start/$asid.ts"
        tlAt = cur.start; tlPend = 0
        replay = true
        urlIdx = 0; triedOther = false; retries = 0; wasPlaying = false
        engineKind = "exo"
        subtitle.text = "${cur.title.ifEmpty { "This programme" }} · from the start"; subtitle.isVisible = true
        liveBadge.isVisible = false; btnStartOver.isVisible = false
        seek.isVisible = true; tPos.isVisible = true; tDur.isVisible = true; btnRew.isVisible = true; btnFf.isVisible = true
        infoCard.isVisible = false
        play(0)
        flashBanner("From the start · Back returns to live")
    }

    /* ---------------- touch gestures (phones and tablets) ---------------- */

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun setupGestures() {
        val gd = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                if (chanPanel.isVisible) closeChannels() else showControls(!controls.isVisible)
                return true
            }
            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (!feat("gestures")) { showControls(!controls.isVisible); return true }
                val w = root.width
                when {
                    isLive -> showControls(!controls.isVisible)
                    e.x < w / 3f -> { seekBy(-10_000); flashBanner("« 10 s") }
                    e.x > w * 2 / 3f -> { seekBy(10_000); flashBanner("10 s »") }
                    else -> togglePlay()
                }
                return true
            }
            override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
                val start = e1 ?: return false
                if (!feat("gestures")) return false
                if (abs(e2.y - start.y) < abs(e2.x - start.x) || root.height == 0) return false
                val frac = distanceY / root.height   // finger up = positive
                if (start.x > root.width / 2f) changeVolume(frac) else changeBrightness(frac)
                return true
            }
        })
        root.setOnTouchListener { _, ev -> if (locked) { if (ev.action == MotionEvent.ACTION_DOWN) showLockBadge() } else gd.onTouchEvent(ev); true }
    }

    private fun changeVolume(frac: Float) {
        val am = getSystemService(AUDIO_SERVICE) as? AudioManager ?: return
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        volAcc += frac * max * 1.4f
        val step = volAcc.toInt()
        if (step != 0) {
            volAcc -= step
            val v = (am.getStreamVolume(AudioManager.STREAM_MUSIC) + step).coerceIn(0, max)
            am.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0)
        }
        flashBanner("Volume ${am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / max.coerceAtLeast(1)}%")
    }

    private fun changeBrightness(frac: Float) {
        val lp = window.attributes
        val cur = if (lp.screenBrightness < 0) 0.5f else lp.screenBrightness
        lp.screenBrightness = (cur + frac * 1.2f).coerceIn(0.02f, 1f)
        window.attributes = lp
        flashBanner("Brightness ${(lp.screenBrightness * 100).toInt()}%")
    }

    /* ---------------- frame rate: the screen follows the video (50 Hz for European TV, 24 Hz for films) ---------------- */

    private var fpsChecked = false
    private var fpsTries = 0
    private var fpsFrames = -1
    private var fpsAt = 0L
    private val fpsTask: Runnable = Runnable { checkFrameRate() }

    private fun snapFps(f: Float): Float {
        val std = floatArrayOf(23.976f, 24f, 25f, 29.97f, 30f, 50f, 59.94f, 60f)
        val s = std.minByOrNull { abs(it - f) } ?: return 0f
        return if (abs(s - f) / s < 0.04f) s else 0f
    }

    private fun checkFrameRate() {
        if (!feat("frameRate", isTv) || inPip || Build.VERSION.SDK_INT < 23) return
        val e = engine ?: return
        var fps = e.frameRate
        if (fps <= 0f) {
            // the stream doesn't say: count the frames shown over three seconds
            val n = e.shownFrames
            if (n >= 0 && fpsFrames < 0) { fpsFrames = n; fpsAt = System.currentTimeMillis(); ui.postDelayed(fpsTask, 3000); return }
            if (n >= 0 && fpsFrames >= 0) {
                val dt = (System.currentTimeMillis() - fpsAt) / 1000f
                if (dt > 1.5f) fps = snapFps((n - fpsFrames) / dt)
            }
            if (fps <= 0f) { if (++fpsTries < 4) { fpsFrames = -1; ui.postDelayed(fpsTask, 1500) }; return }
        }
        matchDisplay(fps)
    }

    private fun matchDisplay(fps: Float) {
        try {
            @Suppress("DEPRECATION") val d = if (Build.VERSION.SDK_INT >= 30) display ?: return else windowManager.defaultDisplay
            val cur = d.mode
            // same picture size, a refresh rate that's a whole multiple of the video's frame rate; the closest match, then the highest
            val best = d.supportedModes.filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }
                .mapNotNull { m -> val k = m.refreshRate / fps; val n = Math.round(k); val err = abs(k - n) / n.coerceAtLeast(1); if (n >= 1 && err < 0.0015f) Triple(m, (err * 10000).toInt(), m.refreshRate) else null }
                .sortedWith(compareBy<Triple<android.view.Display.Mode, Int, Float>> { it.second }.thenByDescending { it.third })
                .firstOrNull()?.first ?: return
            if (best.modeId == cur.modeId) return
            window.attributes = window.attributes.apply { preferredDisplayModeId = best.modeId }
            flashBanner("Screen: " + "%.2f".format(best.refreshRate).trimEnd('0').trimEnd('.', ',') + " Hz")
        } catch (_: Exception) {}
    }

    /* ---------------- casting to a Chromecast ---------------- */

    private fun castNow() {
        val it = items.getOrNull(index) ?: return
        // a downloaded file can't be reached by the Chromecast: use the provider's address
        val (url, ext) = replayUrl?.let { u -> u to "ts" } ?: run {
            val remote = curUrls().filter { u -> u.first.startsWith("http") }
            (if (isLive) remote.firstOrNull { u -> u.second == "m3u8" } ?: remote.firstOrNull() else remote.firstOrNull()) ?: curUrls()[urlIdx.coerceAtMost(curUrls().lastIndex)]
        }
        Cast.start(this, CastMedia(url, ext, it.title, it.sub, it.logo, isLive, if (isLive) 0 else currentPos()))
    }

    /** the Chromecast took over: stop here (the position is kept) */
    fun castStarted() { engine?.pause(); finishSession() }

    /* ---------------- picture-in-picture ---------------- */

    @RequiresApi(26)
    private fun pipParams(): PictureInPictureParams {
        val a = (engine?.aspect ?: 0f).takeIf { it > 0f } ?: (16f / 9f)
        val clamped = a.coerceIn(1f / 2.39f + 0.01f, 2.39f - 0.01f)
        val b = PictureInPictureParams.Builder().setAspectRatio(Rational((clamped * 1000).toInt(), 1000))
        val acts = ArrayList<RemoteAction>()
        if (isLive && items.size > 1) acts.add(pipAction(CMD_PREV, R.drawable.ic_prev, "Previous channel"))
        val playing = engine?.isPlaying == true
        acts.add(pipAction(CMD_TOGGLE, if (playing) R.drawable.ic_pause else R.drawable.ic_play, if (playing) "Pause" else "Play"))
        if (isLive && items.size > 1) acts.add(pipAction(CMD_NEXT, R.drawable.ic_next, "Next channel"))
        b.setActions(acts)
        // phones and tablets: going to the home screen while something plays keeps it in a small window
        if (Build.VERSION.SDK_INT >= 31) b.setAutoEnterEnabled(!isTv && playing && feat("pip"))
        return b.build()
    }

    @RequiresApi(26)
    private fun pipAction(cmd: Int, icon: Int, label: String): RemoteAction {
        val pi = PendingIntent.getBroadcast(
            this, cmd, Intent(ACTION_PIP).setPackage(packageName).putExtra(EXTRA_CMD, cmd),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return RemoteAction(Icon.createWithResource(this, icon), label, label, pi)
    }

    private fun updatePipParams() {
        if (!pipSupported || Build.VERSION.SDK_INT < 26) return
        try { setPictureInPictureParams(pipParams()) } catch (_: Exception) {}
    }

    private fun enterPip() {
        if (!pipSupported || Build.VERSION.SDK_INT < 26 || !feat("pip")) return
        try {
            controls.isVisible = false; chanPanel.isVisible = false; infoCard.isVisible = false
            enterPictureInPictureMode(pipParams())
        } catch (_: Exception) {
            Toast.makeText(this, "Picture-in-picture isn't available on this device", Toast.LENGTH_SHORT).show()
        }
    }

    private fun registerPipReceiver() {
        if (!pipSupported) return
        val r = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.getIntExtra(EXTRA_CMD, 0)) {
                    CMD_TOGGLE -> togglePlay()
                    CMD_NEXT -> step(1)
                    CMD_PREV -> step(-1)
                }
                updatePipParams()
            }
        }
        ContextCompat.registerReceiver(this, r, IntentFilter(ACTION_PIP), ContextCompat.RECEIVER_NOT_EXPORTED)
        pipReceiver = r
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Android 8–11: no automatic picture-in-picture, so start it when the user leaves with Home
        if (Build.VERSION.SDK_INT in 26..30 && !isTv && feat("pip") && engine?.isPlaying == true && !isFinishing) enterPip()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip = isInPictureInPictureMode
        if (inPip) {
            hidePreview()
            controls.isVisible = false; chanPanel.isVisible = false; infoCard.isVisible = false
            banner.isVisible = false; numOverlay.isVisible = false
            report()
        } else if (lifecycle.currentState == Lifecycle.State.CREATED) {
            finishSession()   // the small window was closed
        } else {
            sizePanels()
            if (isLive) items.getOrNull(index)?.let { showInfo(it) }
        }
    }

    /* ---------------- remote control ---------------- */

    override fun dispatchKeyEvent(ev: KeyEvent): Boolean {
        if (inPip) return super.dispatchKeyEvent(ev)
        if (ev.action == KeyEvent.ACTION_DOWN) {
            val d = digitOf(ev.keyCode)
            if (d >= 0 && isLive && feat("numKeys")) { pressDigit(d); return true }
            when (ev.keyCode) {
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK, KeyEvent.KEYCODE_SPACE -> { togglePlay(); return true }
                KeyEvent.KEYCODE_MEDIA_PLAY -> { if (engine?.isPlaying != true) togglePlay(); return true }
                KeyEvent.KEYCODE_MEDIA_PAUSE -> { if (engine?.isPlaying == true) togglePlay() else showControls(true); return true }
                KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { seekBy(30_000); return true }
                KeyEvent.KEYCODE_MEDIA_REWIND -> { seekBy(-30_000); return true }
                KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_MEDIA_NEXT -> { step(1); return true }
                KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_MEDIA_PREVIOUS -> { step(-1); return true }
                KeyEvent.KEYCODE_LAST_CHANNEL -> { goLast(); return true }
                KeyEvent.KEYCODE_GUIDE, KeyEvent.KEYCODE_TV_INPUT -> { if (isLive) { if (chanPanel.isVisible) closeChannels() else openChannels(); return true } }
                KeyEvent.KEYCODE_INFO -> { if (isLive) { items.getOrNull(index)?.let { showInfo(it) }; return true } }
            }
            if (chanPanel.isVisible) {
                when (ev.keyCode) {
                    KeyEvent.KEYCODE_DPAD_RIGHT -> { closeChannels(); return true }
                    KeyEvent.KEYCODE_DPAD_LEFT -> return true
                }
            } else if (!controls.isVisible && !errorPanel.isVisible) {
                when (ev.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> { if (isLive) openChannels() else seekBy(-10_000); return true }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> { if (isLive) showControls(true) else seekBy(10_000); return true }
                    KeyEvent.KEYCODE_DPAD_UP -> { if (isLive) step(-1) else showControls(true); return true }
                    KeyEvent.KEYCODE_DPAD_DOWN -> { if (isLive) step(1) else showControls(true); return true }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                        if (isLive && items.size > 1) openChannels() else { showControls(true); btnPlay.requestFocus() }
                        return true
                    }
                }
            } else if (controls.isVisible) {
                scheduleHide()
            }
        }
        return super.dispatchKeyEvent(ev)
    }

    /* ---------------- what was watched, for the app's history ---------------- */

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

    private fun report() {
        if (records.isEmpty()) return
        val arr = JSONArray()
        records.values.forEach { arr.put(it) }
        PlaySession.reportPlayed(arr.toString())
    }

    private fun finishSession() {
        PlaybackService.stop(this)
        saveRecord()
        report()
        finishAndRemoveTask()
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
        if (hasFocus && !inPip) hideSystemBars()
    }

    override fun onPause() {
        super.onPause()
        saveRecord()
        report()
    }

    override fun onStop() {
        watchNextNow()
        super.onStop()
        if (inPip && !isFinishing) { finishSession(); return }   // picture-in-picture window was dismissed
        if (isFinishing) return
        if (bgAudio && engine?.isPlaying == true) {   // keep the sound going
            backgrounded = true; engine?.setBackground(true); PlaybackService.update(this, bgControls)
        } else engine?.pause()
    }

    override fun onStart() {
        super.onStart()
        if (backgrounded) { backgrounded = false; engine?.setBackground(false) }
    }

    override fun onDestroy() {
        ui.removeCallbacksAndMessages(null)   // also stops a sleep timer
        pipReceiver?.let { try { unregisterReceiver(it) } catch (_: Exception) {} }
        pipReceiver = null
        PlaybackService.stop(this)
        Recorder.watching = false
        scene?.release(); scene = null
        engine?.release()
        engine = null
        super.onDestroy()
    }
}
