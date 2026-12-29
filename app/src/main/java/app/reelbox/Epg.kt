package app.reelbox

import android.os.Handler
import android.os.Looper
import android.util.Base64
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.LinkedBlockingDeque
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** One programme in the guide. Times in ms since 1970. */
data class Prog(val title: String, val desc: String, val start: Long, val end: Long, val raw: String = "") {
    fun pct(now: Long = Epg.now()): Int =
        if (end <= start) 0 else (((now - start) * 1000) / (end - start)).toInt().coerceIn(0, 1000)
}

/**
 * Programme guide (EPG) from the provider's `get_short_epg`, fetched per channel only when it's on screen.
 * At most 3 requests at a time, newest first, and each channel is kept for 10 minutes.
 */
object Epg {
    private const val TTL = 10 * 60_000L
    private class Entry(val at: Long, val list: List<Prog>)

    var api: String? = null          // ".../player_api.php?username=..&password=..", or null with a playlist file
    var userAgent: String = "Reelbox"
    /** server clock minus device clock (cheap TV boxes are often off) */
    var skew: Long = 0
    fun now(): Long = System.currentTimeMillis() + skew

    /** your own guide (XMLTV), from the page: for channels your provider has nothing for, and ones you chose it for */
    @Volatile var backup: Map<String, List<Prog>> = emptyMap()
    @Volatile var forced: Set<String> = emptySet()
    fun hasBackup(ch: String) = backup.containsKey(ch)

    private val cache = HashMap<String, Entry>()
    private val waiting = HashMap<String, MutableList<(List<Prog>) -> Unit>>()
    private val main = Handler(Looper.getMainLooper())

    /** Newest request first: the rows on screen now matter more than ones scrolled past. Old ones are dropped. */
    private class Lifo : LinkedBlockingDeque<Runnable>() {
        override fun offer(e: Runnable): Boolean = offerFirst(e)
    }
    private val queue = Lifo()
    private val pool = ThreadPoolExecutor(3, 3, 30, TimeUnit.SECONDS, queue).apply { allowCoreThreadTimeOut(true) }

    fun peek(sid: String): List<Prog>? {
        val e = synchronized(cache) { cache[sid] } ?: return null
        return if (System.currentTimeMillis() - e.at < TTL) e.list else null
    }

    /** For each channel: the version whose guide really had listings, so the next look goes straight there. */
    private val picked = HashMap<String, String>()

    /**
     * The guide of a channel that comes in several versions: [ids] are the versions to ask, best first.
     * Returns what is already known, or null when some version still has to be asked.
     */
    fun peekAny(ch: String, ids: List<String>): List<Prog>? {
        if (ch in forced) return backup[ch] ?: emptyList()
        synchronized(picked) { picked[ch] }?.let { p -> peek(p)?.let { if (it.isNotEmpty()) return it } }
        if (ids.isEmpty() || api == null) return backup[ch]
        var all = true
        for (id in ids) { val l = peek(id); if (l == null) all = false else if (l.isNotEmpty()) return l }
        return if (all) backup[ch] ?: emptyList() else null   // the provider has nothing: your own guide, if it has the channel
    }

    /** Asks the versions in turn until one has listings, and remembers it. Calls [cb] once (empty if none has a guide). */
    fun getAny(ch: String, ids: List<String>, cb: (List<Prog>) -> Unit) {
        if (ch in forced) { cb(backup[ch] ?: emptyList()); return }
        val list = (listOfNotNull(synchronized(picked) { picked[ch] }) + ids).distinct()
        if (list.isEmpty() || api == null) { backup[ch]?.let { cb(it) }; return }
        fun step(i: Int) {
            if (i >= list.size) { cb(backup[ch] ?: emptyList()); return }
            get(list[i]) { l ->
                if (l.isNotEmpty()) { synchronized(picked) { picked[ch] = list[i] }; cb(l) } else step(i + 1)
            }
        }
        step(0)
    }

    /** Calls [cb] on the main thread with the channel's programmes (empty if there's no guide). */
    fun get(sid: String, cb: (List<Prog>) -> Unit) {
        val base = api ?: return
        if (sid.isEmpty()) return
        peek(sid)?.let { cb(it); return }
        synchronized(waiting) {
            val w = waiting[sid]
            if (w != null) { w.add(cb); return }
            waiting[sid] = mutableListOf(cb)
        }
        while (queue.size > 40) {            // scrolled far: forget the oldest requests
            val old = queue.pollLast() as? Job ?: break
            synchronized(waiting) { waiting.remove(old.sid) }
        }
        pool.execute(Job(sid, base))
    }

    private class Job(val sid: String, val base: String) : Runnable {
        override fun run() {
            val list = try { fetch("$base&action=get_short_epg&stream_id=$sid&limit=4") } catch (_: Exception) { null }
            if (list != null) synchronized(cache) { cache[sid] = Entry(System.currentTimeMillis(), list) }
            val cbs = synchronized(waiting) { waiting.remove(sid) } ?: return
            main.post { cbs.forEach { it(list ?: emptyList()) } }
        }
    }

    private fun fetch(url: String): List<Prog> {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 10000
        c.setRequestProperty("User-Agent", userAgent)
        try {
            if (c.responseCode !in 200..299) throw RuntimeException("HTTP ${c.responseCode}")
            val body = c.inputStream.bufferedReader().use { it.readText() }
            return parse(body)
        } finally { c.disconnect() }
    }

    private val fmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    }

    fun parse(body: String): List<Prog> {
        val arr = JSONObject(body).optJSONArray("epg_listings") ?: return emptyList()
        val out = ArrayList<Prog>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            var s = o.optString("start_timestamp").toLongOrNull()?.times(1000) ?: 0L
            var e = (o.optString("stop_timestamp").ifEmpty { o.optString("end_timestamp") }).toLongOrNull()?.times(1000) ?: 0L
            if (s <= 0) s = time(o.optString("start"))
            if (e <= 0) e = time(o.optString("end").ifEmpty { o.optString("stop") })
            if (s <= 0 || e <= s) continue
            out.add(Prog(b64(o.optString("title")), b64(o.optString("description")), s, e, o.optString("start")))
        }
        return out.sortedBy { it.start }
    }

    private fun time(s: String): Long = try { fmt.get()!!.parse(s)?.time ?: 0L } catch (_: Exception) { 0L }

    private fun b64(s: String): String {
        if (s.isEmpty()) return ""
        return try { String(Base64.decode(s, Base64.DEFAULT), Charsets.UTF_8).trim() } catch (_: Exception) { s }
    }

    /** What's on now, what's next, and later, from a channel's list. */
    fun nowNext(list: List<Prog>, now: Long = Epg.now()): Triple<Prog?, Prog?, List<Prog>> {
        val rest = list.filter { it.end > now }
        val cur = rest.firstOrNull()?.takeIf { it.start <= now }
        val next = if (cur != null) rest.getOrNull(1) else rest.firstOrNull()
        return Triple(cur, next, rest.drop(if (cur != null) 2 else 1))
    }
}
