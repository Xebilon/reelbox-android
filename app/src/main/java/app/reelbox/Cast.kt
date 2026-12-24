package app.reelbox

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.HlsSegmentFormat
import com.google.android.gms.cast.HlsVideoSegmentFormat
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaStatus
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastOptions
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.OptionsProvider
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.cast.framework.SessionProvider
import com.google.android.gms.cast.framework.media.CastMediaOptions
import com.google.android.gms.cast.framework.media.NotificationOptions
import com.google.android.gms.cast.framework.media.RemoteMediaClient
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.images.WebImage
import org.json.JSONObject

/** Google's own media receiver on the Chromecast: no account, no app of ours on the TV. */
class CastOptionsProvider : OptionsProvider {
    override fun getCastOptions(context: Context): CastOptions = CastOptions.Builder()
        .setReceiverApplicationId(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID)
        .setCastMediaOptions(
            CastMediaOptions.Builder()
                .setNotificationOptions(NotificationOptions.Builder().setTargetActivityClassName(MainActivity::class.java.name).build())
                .build()
        )
        .build()

    override fun getAdditionalSessionProviders(context: Context): List<SessionProvider>? = null
}

/** What to cast: one film, episode or channel. */
data class CastMedia(val url: String, val ext: String, val title: String, val sub: String, val logo: String, val live: Boolean, val posMs: Long)

/**
 * Casting to a Chromecast on the same Wi-Fi. The Chromecast fetches the stream straight from the provider.
 * Before anything is sent, the format is checked, and anything a Chromecast can't play gets a clear message.
 */
object Cast {
    private val main = Handler(Looper.getMainLooper())
    private var ctx: CastContext? = null
    private var tried = false
    private var pending: CastMedia? = null
    private var pendingAct: java.lang.ref.WeakReference<Activity>? = null
    /** tells the page what's playing on the Chromecast, so it can show a small bar with pause and stop */
    var onState: ((String) -> Unit)? = null

    /** formats a Chromecast can't play at all */
    private val NEVER = setOf("avi", "wmv", "flv", "divx", "xvid", "rmvb", "rm", "vob", "mpg", "mpeg", "asf", "3gp", "ogm", "m2ts", "mts", "mka")

    fun available(c: Context): Boolean {
        if (c.isTvDevice()) return false
        return try { GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(c) == ConnectionResult.SUCCESS && context(c) != null } catch (_: Throwable) { false }
    }

    /** call on the main thread when the app starts (the Cast library insists) */
    fun init(c: Context) { if (!c.isTvDevice()) try { if (GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(c) == ConnectionResult.SUCCESS) context(c) } catch (_: Throwable) {} }

    @Suppress("DEPRECATION")
    private fun context(c: Context): CastContext? {
        if (ctx != null || tried) return ctx
        if (Looper.myLooper() != Looper.getMainLooper()) return null
        tried = true
        ctx = try { CastContext.getSharedInstance(c.applicationContext).also { it.sessionManager.addSessionManagerListener(sessions, CastSession::class.java) } } catch (_: Throwable) { null }
        return ctx
    }

    private fun mime(ext: String) = when (ext) {
        "m3u8" -> "application/x-mpegURL"; "ts" -> "video/mp2t"; "mp4", "m4v", "mov" -> "video/mp4"; "webm" -> "video/webm"; "mkv" -> "video/x-matroska"; "mp3" -> "audio/mpeg"
        else -> "video/mp4"
    }

    /** Check the format, then let you pick the Chromecast. */
    fun start(a: Activity, m: CastMedia) {
        if (!m.url.startsWith("http")) { say(a, L.t("A downloaded file can't be cast. Play it from your provider to cast it.", "En nedladdad fil kan inte castas. Spela den från din leverantör för att casta.")); return }
        val ext = m.ext.lowercase()
        if (ext in NEVER) {
            msg(a, L.t("This can't be cast", "Det här går inte att casta"),
                L.t("A Chromecast can't play ${ext.uppercase()} files. Watch it here instead, or install StreamMe on a Google TV device, which plays everything.",
                    "En Chromecast kan inte spela ${ext.uppercase()}-filer. Titta här i stället, eller installera StreamMe på en Google TV-enhet, som spelar allt."))
            return
        }
        if (ext == "mkv") {
            AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(L.t("MKV usually doesn't cast", "MKV går oftast inte att casta"))
                .setMessage(L.t("Most Chromecasts can't play MKV files. A Chromecast with Google TV sometimes can. Or install StreamMe on a Google TV device, which plays everything.",
                    "De flesta Chromecast kan inte spela MKV-filer. En Chromecast med Google TV kan ibland. Eller installera StreamMe på en Google TV-enhet, som spelar allt."))
                .setPositiveButton(L.t("Try anyway", "Försök ändå")) { _, _ -> pick(a, m) }
                .setNegativeButton(L.t("Cancel", "Avbryt"), null)
                .show()
            return
        }
        pick(a, m)
    }

    /** a list of the Chromecasts on your Wi-Fi, filled in as they're found */
    private fun pick(a: Activity, m: CastMedia) {
        val cc = context(a) ?: run { say(a, L.t("Casting needs Google Play services, which this device doesn't have.", "Casting kräver Google Play-tjänster, som enheten saknar.")); return }
        cc.sessionManager.currentCastSession?.takeIf { it.isConnected }?.let { load(a, it, m); return }
        val selector: MediaRouteSelector = cc.mergedSelector ?: MediaRouteSelector.Builder().addControlCategory(CastMediaControlIntent.categoryForCast(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID)).build()
        val router = MediaRouter.getInstance(a)
        val routes = mutableListOf<MediaRouter.RouteInfo>()
        val adapter = ArrayAdapter<String>(a, android.R.layout.simple_list_item_1)
        var dlg: AlertDialog? = null
        fun refresh() {
            routes.clear(); routes += router.routes.filter { !it.isDefault && it.isEnabled && it.matchesSelector(selector) }
            adapter.clear(); adapter.addAll(routes.map { it.name })
            dlg?.setMessage(if (routes.isEmpty()) L.t("Looking for a Chromecast on your Wi-Fi…", "Letar efter en Chromecast på ditt wifi…") else null)
        }
        val cb = object : MediaRouter.Callback() {
            override fun onRouteAdded(r: MediaRouter, route: MediaRouter.RouteInfo) = refresh()
            override fun onRouteChanged(r: MediaRouter, route: MediaRouter.RouteInfo) = refresh()
            override fun onRouteRemoved(r: MediaRouter, route: MediaRouter.RouteInfo) = refresh()
        }
        router.addCallback(selector, cb, MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY or MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN)
        dlg = AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(L.t("Cast to", "Casta till"))
            .setMessage(L.t("Looking for a Chromecast on your Wi-Fi…", "Letar efter en Chromecast på ditt wifi…"))
            .setAdapter(adapter) { _, w ->
                val r = routes.getOrNull(w) ?: return@setAdapter
                pending = m; pendingAct = java.lang.ref.WeakReference(a)
                router.selectRoute(r)
            }
            .setNegativeButton(L.t("Cancel", "Avbryt"), null)
            .setOnDismissListener { router.removeCallback(cb) }
            .show()
        refresh()
        // nothing found after a while: say what to check
        main.postDelayed({
            if (dlg?.isShowing == true && routes.isEmpty())
                dlg?.setMessage(L.t("No Chromecast found. Check that it's on, and on the same Wi-Fi as this phone.", "Ingen Chromecast hittades. Kontrollera att den är på och på samma wifi som telefonen."))
        }, 8000)
    }

    private val sessions = object : SessionManagerListener<CastSession> {
        override fun onSessionStarted(session: CastSession, sessionId: String) {
            val m = pending; val a = pendingAct?.get(); pending = null
            watch(session)
            if (m != null && a != null) load(a, session, m)
        }
        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) { watch(session); report(session) }
        override fun onSessionStartFailed(session: CastSession, error: Int) {
            val a = pendingAct?.get(); pending = null
            if (a != null) say(a, L.t("Couldn't connect to the Chromecast. Try again, or restart it.", "Kunde inte ansluta till Chromecast. Försök igen eller starta om den."))
        }
        override fun onSessionEnded(session: CastSession, error: Int) { onState?.invoke("{\"state\":\"ended\"}") }
        override fun onSessionStarting(session: CastSession) {}
        override fun onSessionEnding(session: CastSession) {}
        override fun onSessionResuming(session: CastSession, sessionId: String) {}
        override fun onSessionResumeFailed(session: CastSession, error: Int) {}
        override fun onSessionSuspended(session: CastSession, reason: Int) {}
    }

    private var watched: RemoteMediaClient? = null
    private fun watch(session: CastSession) {
        val c = session.remoteMediaClient ?: return
        if (watched === c) return
        watched = c
        c.registerCallback(object : RemoteMediaClient.Callback() {
            override fun onStatusUpdated() { report(session) }
        })
    }

    private fun report(session: CastSession) {
        val c = session.remoteMediaClient ?: return
        val st = c.mediaStatus
        val state = when (st?.playerState) {
            MediaStatus.PLAYER_STATE_PLAYING -> "playing"; MediaStatus.PLAYER_STATE_PAUSED -> "paused"
            MediaStatus.PLAYER_STATE_BUFFERING, MediaStatus.PLAYER_STATE_LOADING -> "loading"
            else -> if (st?.idleReason == MediaStatus.IDLE_REASON_ERROR) "error" else if (st?.idleReason == MediaStatus.IDLE_REASON_FINISHED) "ended" else "idle"
        }
        val md = c.mediaInfo?.metadata
        onState?.invoke(JSONObject().put("state", state).put("device", session.castDevice?.friendlyName ?: "Chromecast")
            .put("title", md?.getString(MediaMetadata.KEY_TITLE) ?: "").put("sub", md?.getString(MediaMetadata.KEY_SUBTITLE) ?: "").toString())
    }

    private fun load(a: Activity, session: CastSession, m: CastMedia) {
        val client = session.remoteMediaClient ?: return
        val ext = m.ext.lowercase()
        val md = MediaMetadata(MediaMetadata.MEDIA_TYPE_MOVIE).apply {
            putString(MediaMetadata.KEY_TITLE, m.title)
            if (m.sub.isNotEmpty()) putString(MediaMetadata.KEY_SUBTITLE, m.sub)
            if (m.logo.startsWith("http")) addImage(WebImage(Uri.parse(m.logo)))
        }
        val info = MediaInfo.Builder(m.url).setContentUrl(m.url)
            .setStreamType(if (m.live) MediaInfo.STREAM_TYPE_LIVE else MediaInfo.STREAM_TYPE_BUFFERED)
            .setContentType(mime(ext)).setMetadata(md)
            .apply { if (ext == "m3u8") { setHlsSegmentFormat(HlsSegmentFormat.TS); setHlsVideoSegmentFormat(HlsVideoSegmentFormat.MPEG2_TS) } }
            .build()
        val req = MediaLoadRequestData.Builder().setMediaInfo(info).setAutoplay(true).setCurrentTime(if (m.live) 0 else m.posMs).build()
        val device = session.castDevice?.friendlyName ?: "Chromecast"
        client.load(req).setResultCallback { r ->
            if (r.status.isSuccess) {
                Toast.makeText(a, L.t("Playing on $device", "Spelas på $device"), Toast.LENGTH_LONG).show()
                if (a is PlayerActivity) a.castStarted()
            } else {
                Diag.log(a, "cast failed: ${r.status.statusCode} ${r.status.statusMessage ?: ""}")
                msg(a, L.t("The Chromecast couldn't play this", "Chromecast kunde inte spela det här"),
                    L.t("Your provider may not allow casting, or the Chromecast doesn't support this video's format. It still plays here.",
                        "Din leverantör tillåter kanske inte casting, eller så stöder Chromecast inte videons format. Den går fortfarande att spela här."))
            }
        }
    }

    /** from the page's cast bar */
    fun control(c: Context, what: String) {
        val s = context(c)?.sessionManager?.currentCastSession ?: return
        val client = s.remoteMediaClient
        when (what) {
            "toggle" -> client?.togglePlayback()
            "stop" -> context(c)?.sessionManager?.endCurrentSession(true)
        }
    }

    private fun say(a: Activity, text: String) = Toast.makeText(a, text, Toast.LENGTH_LONG).show()
    private fun msg(a: Activity, title: String, text: String) {
        if (a.isFinishing) { say(a, text); return }
        AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle(title).setMessage(text).setPositiveButton("OK", null).show()
    }
}
