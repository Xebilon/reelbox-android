package app.reelbox

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/**
 * Recording programmes (Beta, Android only). Two ways:
 *  - a channel your provider records (catch-up): once the programme has ended, its recording is copied from the
 *    provider's catch-up. Nothing has to happen at the exact time, and it waits while you're watching something
 *    on an account that allows one stream at a time.
 *  - any other channel: the stream is saved from a minute before the start to three minutes after the end.
 * The files go in StreamMe's own folder, on a USB drive when one is plugged in (unless you choose this device), and
 * play in StreamMe like downloads. They go away when StreamMe is removed.
 */
object Recorder {
    private const val PREFS = "recordings"
    private const val CHANNEL = "recordings"
    const val PRE = 60_000L
    const val POST = 180_000L
    private val running = ConcurrentHashMap<String, Thread>()
    private val stopped = ConcurrentHashMap.newKeySet<String>()
    @Volatile var watching = false          // the player is open (an account with one stream: catch-up copies wait)

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    @Synchronized private fun load(c: Context): JSONArray = try { JSONArray(prefs(c).getString("items", "[]")) } catch (_: Exception) { JSONArray() }
    @Synchronized private fun save(c: Context, a: JSONArray) { prefs(c).edit().putString("items", a.toString()).apply() }
    @Synchronized private fun update(c: Context, id: String, f: (JSONObject) -> Unit) {
        val a = load(c)
        for (i in 0 until a.length()) { val o = a.getJSONObject(i); if (o.optString("id") == id) { f(o); break } }
        save(c, a)
    }
    private fun get(c: Context, id: String): JSONObject? {
        val a = load(c)
        for (i in 0 until a.length()) { val o = a.getJSONObject(i); if (o.optString("id") == id) return o }
        return null
    }

    /** where recordings go: a USB drive (or SD card) when there is one, unless "device"; else the device itself */
    fun dir(c: Context, where: String): File {
        val vols = c.getExternalFilesDirs(Environment.DIRECTORY_MOVIES).toList()
        val usb = if (where == "device") null else vols.drop(1).filterNotNull().firstOrNull { v ->
            try { Environment.getExternalStorageState(v) == Environment.MEDIA_MOUNTED && Environment.isExternalStorageRemovable(v) && v.canWrite() } catch (_: Exception) { false }
        }
        val base = usb ?: vols.firstOrNull() ?: c.filesDir
        return File(base, "streamme/rec").apply { mkdirs() }
    }
    fun hasUsb(c: Context): Boolean = try {
        c.getExternalFilesDirs(Environment.DIRECTORY_MOVIES).drop(1).filterNotNull().any { v -> Environment.getExternalStorageState(v) == Environment.MEDIA_MOUNTED && Environment.isExternalStorageRemovable(v) }
    } catch (_: Exception) { false }

    /** json: id, key, title, ch, start, end, live (the stream), arc (the catch-up address, or ""), where, maxCons */
    fun add(c: Context, json: String): Boolean {
        val o = JSONObject(json)
        val id = o.optString("id"); if (id.isEmpty()) return false
        val end = o.optLong("end"); if (end <= o.optLong("start") || (o.optString("arc").isEmpty() && end < System.currentTimeMillis())) return false
        if (!o.optString("live").startsWith("http") && !o.optString("arc").startsWith("http")) return false
        synchronized(this) {
            val a = load(c)
            for (i in 0 until a.length()) if (a.getJSONObject(i).optString("id") == id) return true
            o.put("state", "scheduled"); o.put("added", System.currentTimeMillis())
            a.put(o); save(c, a)
        }
        schedule(c, o)
        return true
    }

    /** the list for the page: newest first */
    fun list(c: Context): String {
        val a = load(c)
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            val f = o.optString("file")
            if (f.isNotEmpty()) { val file = File(f); o.put("size", if (file.exists()) file.length() else 0); if (!file.exists() && o.optString("state") == "done") o.put("state", "gone") }
        }
        return a.toString()
    }

    fun remove(c: Context, id: String) {
        stopped += id
        running[id]?.interrupt()
        cancelAlarm(c, id)
        val o = get(c, id)
        o?.optString("file")?.takeIf { it.isNotEmpty() }?.let { try { File(it).delete() } catch (_: Exception) {} }
        synchronized(this) {
            val a = load(c); val b = JSONArray()
            for (i in 0 until a.length()) if (a.getJSONObject(i).optString("id") != id) b.put(a.getJSONObject(i))
            save(c, b)
        }
    }

    /** stop one that's recording now: what's saved so far is kept */
    fun stop(c: Context, id: String) { stopped += id; running[id]?.interrupt() }

    /* ---------------- when ---------------- */

    private fun whenToStart(o: JSONObject): Long =
        if (o.optString("arc").isNotEmpty()) o.optLong("end") + 3 * 60_000L     // a copy from catch-up, once it has ended
        else o.optLong("start") - PRE

    private fun pending(c: Context, id: String): PendingIntent =
        PendingIntent.getBroadcast(c, ("rec:$id").hashCode(), Intent(c, RecordReceiver::class.java).setAction("app.reelbox.RECORD:$id").putExtra("id", id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun schedule(c: Context, o: JSONObject, at0: Long = whenToStart(o)) {
        val id = o.optString("id")
        val at = maxOf(at0, System.currentTimeMillis() + 1000)
        if (at - System.currentTimeMillis() < 5000) { start(c, id); return }
        val am = c.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = pending(c, id)
        try {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)   // (the box may start it a little late)
        } catch (_: SecurityException) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) }
    }
    private fun cancelAlarm(c: Context, id: String) { (c.getSystemService(Context.ALARM_SERVICE) as? AlarmManager)?.cancel(pending(c, id)) }

    /** after a restart: set the alarms again, and pick up one that should be recording now */
    fun restore(c: Context) {
        val a = load(c)
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            when (o.optString("state")) {
                "scheduled" -> schedule(c, o)
                "recording" -> if (o.optString("arc").isNotEmpty() || o.optLong("end") + POST > System.currentTimeMillis()) { o.put("state", "scheduled"); schedule(c, o, 0) } else o.put("state", "done")
            }
        }
        save(c, a)
    }

    fun start(c: Context, id: String) {
        val i = Intent(c, RecordService::class.java).putExtra("id", id)
        try { if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i) else c.startService(i) } catch (e: Exception) { Diag.log(c, "record: ${e.message}") }
    }

    /* ---------------- the recording itself (on its own thread, in RecordService) ---------------- */

    fun run(c: Context, id: String, done: () -> Unit) {
        val o = get(c, id) ?: return done()
        if (running.containsKey(id)) return done()
        stopped -= id
        val arc = o.optString("arc")
        // catch-up copy on an account with one stream, while you watch: try again in 10 minutes
        if (arc.isNotEmpty() && watching && o.optInt("maxCons", 0) == 1 && System.currentTimeMillis() - o.optLong("end") < 2 * 86_400_000L) {
            schedule(c, o, System.currentTimeMillis() + 10 * 60_000L); return done()
        }
        val t = Thread {
            val name = o.optString("id").replace(Regex("[^A-Za-z0-9_-]"), "_")
            val file = File(dir(c, o.optString("where", "auto")), "$name.ts")
            update(c, id) { x -> x.put("state", "recording"); x.put("file", file.absolutePath); x.put("began", System.currentTimeMillis()) }
            val ok = try { if (arc.isNotEmpty()) copy(arc, file, id) else live(o.optString("live"), file, o.optLong("end") + POST, id) } catch (e: Exception) { Diag.log(c, "record ${o.optString("title")}: ${e.message}"); false }
            val size = if (file.exists()) file.length() else 0L
            val state = when { ok && size > 512 * 1024 -> "done"; stopped.contains(id) && size > 512 * 1024 -> "done"; stopped.contains(id) -> "cancelled"; else -> "failed" }
            if (state == "cancelled" || state == "failed") { if (size < 512 * 1024) file.delete() }
            update(c, id) { x -> x.put("state", state); x.put("size", size); x.put("ended", System.currentTimeMillis()) }
            running.remove(id)
            if (state == "done") notifyDone(c, o.optString("title"), o.optString("ch"))
            else if (state == "failed") notifyFailed(c, o.optString("title"))
            done()
        }
        running[id] = t
        t.start()
    }

    private fun open(u: String): HttpURLConnection {
        val c = URL(u).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000; c.readTimeout = 30_000; c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", "StreamMe (Android)")
        return c
    }

    /** a live stream: until the end time, connecting again after a drop */
    private fun live(u: String, file: File, until: Long, id: String): Boolean {
        var fails = 0; var got = 0L
        FileOutputStream(file, true).use { out ->
            val buf = ByteArray(64 * 1024)
            while (System.currentTimeMillis() < until && !stopped.contains(id) && fails < 30) {
                try {
                    val c = open(u)
                    if (c.responseCode !in 200..299) { c.disconnect(); fails++; Thread.sleep(4000); continue }
                    c.inputStream.use { inp ->
                        while (System.currentTimeMillis() < until && !stopped.contains(id)) {
                            val n = inp.read(buf); if (n < 0) break
                            out.write(buf, 0, n); got += n; fails = 0
                        }
                    }
                    c.disconnect()
                } catch (_: InterruptedException) { break } catch (_: Exception) { fails++; try { Thread.sleep(3000) } catch (_: InterruptedException) { break } }
            }
        }
        return got > 0
    }

    /** a catch-up copy: the whole programme, from the start (three tries) */
    private fun copy(u: String, file: File, id: String): Boolean {
        repeat(3) { attempt ->
            if (stopped.contains(id)) return false
            try {
                val c = open(u)
                if (c.responseCode in 200..299) {
                    FileOutputStream(file, false).use { out -> c.inputStream.use { inp ->
                        val buf = ByteArray(64 * 1024)
                        while (!stopped.contains(id)) { val n = inp.read(buf); if (n < 0) break; out.write(buf, 0, n) }
                    } }
                    c.disconnect()
                    if (file.length() > 512 * 1024) return true
                } else c.disconnect()
            } catch (_: InterruptedException) { return false } catch (_: Exception) {}
            try { Thread.sleep(10_000L * (attempt + 1)) } catch (_: InterruptedException) { return false }
        }
        return false
    }

    /* ---------------- notifications ---------------- */

    fun channel(c: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = c.getSystemService(NotificationManager::class.java)
            if (nm?.getNotificationChannel(CHANNEL) == null) nm?.createNotificationChannel(NotificationChannel(CHANNEL, "Recordings", NotificationManager.IMPORTANCE_LOW))
        }
    }
    fun ongoing(c: Context, text: String): android.app.Notification {
        channel(c)
        val open = PendingIntent.getActivity(c, 7101, Intent(c, MainActivity::class.java).putExtra("open", "view:recordings").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("Recording")
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(open)
            .build()
    }
    private fun notifyDone(c: Context, title: String, ch: String) = post(c, "Recorded: $title", "$ch · in Live TV → Recordings")
    private fun notifyFailed(c: Context, title: String) = post(c, "Couldn’t record $title", "The stream didn’t answer. Your account may be busy with another stream.")
    private fun post(c: Context, title: String, text: String) {
        channel(c)
        val n = NotificationCompat.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_launcher_monochrome).setContentTitle(title).setContentText(text).setAutoCancel(true).build()
        try { NotificationManagerCompat.from(c).notify(title.hashCode(), n) } catch (_: SecurityException) {}
    }
    fun activeTitles(c: Context): String {
        val a = load(c); val out = mutableListOf<String>()
        for (i in 0 until a.length()) { val o = a.getJSONObject(i); if (running.containsKey(o.optString("id"))) out += o.optString("title") }
        return out.joinToString(", ").ifEmpty { "Starting…" }
    }
}

class RecordReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("id") ?: return
        Recorder.start(context, id)
    }
}

/** keeps the box awake (and on Wi-Fi) while something records, with a notification saying what */
class RecordService : Service() {
    private var jobs = 0
    private var wake: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val n = Recorder.ongoing(this, Recorder.activeTitles(this))
        if (Build.VERSION.SDK_INT >= 29) startForeground(7100, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(7100, n)
        if (wake == null) try {
            wake = (getSystemService(POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "StreamMe:record").apply { setReferenceCounted(false); acquire(8 * 3_600_000L) }
            @Suppress("DEPRECATION")
            wifi = (applicationContext.getSystemService(WIFI_SERVICE) as? WifiManager)?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "StreamMe:record")?.apply { setReferenceCounted(false); acquire() }
        } catch (_: Exception) {}
        val id = intent?.getStringExtra("id")
        if (id == null) { if (jobs == 0) finish(); return START_NOT_STICKY }
        jobs++
        Recorder.run(this, id) {
            android.os.Handler(mainLooper).post {
                jobs--
                if (jobs <= 0) finish() else try { NotificationManagerCompat.from(this).notify(7100, Recorder.ongoing(this, Recorder.activeTitles(this))) } catch (_: SecurityException) {}
            }
        }
        try { NotificationManagerCompat.from(this).notify(7100, Recorder.ongoing(this, Recorder.activeTitles(this))) } catch (_: SecurityException) {}
        return START_NOT_STICKY
    }

    private fun finish() {
        try { wake?.release() } catch (_: Exception) {}
        try { wifi?.release() } catch (_: Exception) {}
        wake = null; wifi = null
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else @Suppress("DEPRECATION") stopForeground(true)
        stopSelf()
    }

    override fun onDestroy() {
        try { wake?.release() } catch (_: Exception) {}
        try { wifi?.release() } catch (_: Exception) {}
        super.onDestroy()
    }
}
