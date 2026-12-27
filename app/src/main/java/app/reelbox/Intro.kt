package app.reelbox

import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Skip intro and recap, and the next episode at the credits: community timestamps from TheIntroDB
 * (theintrodb.org), looked up by the series' TMDB id and the season and episode number. No key, no account;
 * an episode that isn't in it simply gets no button.
 */
object Intro {
    /** a part of the episode, in milliseconds; end = -1 means "to the end" */
    data class Seg(val start: Long, val end: Long)
    data class Segs(val intro: List<Seg>, val recap: List<Seg>, val credits: List<Seg>)

    private val cache = HashMap<String, Segs?>()
    private val main = Handler(Looper.getMainLooper())

    fun get(tmdb: String, season: Int, episode: Int, durationMs: Long, cb: (Segs?) -> Unit) {
        if (tmdb.isEmpty() || season <= 0 || episode <= 0) { cb(null); return }
        val key = "$tmdb:$season:$episode"
        synchronized(cache) { if (cache.containsKey(key)) { val v = cache[key]; cb(v); return } }
        Thread {
            val segs = try {
                val q = "tmdb_id=$tmdb&season=$season&episode=$episode" + if (durationMs > 0) "&duration_ms=$durationMs" else ""
                val c = URL("https://api.theintrodb.org/v4/media?$q").openConnection() as HttpURLConnection
                c.connectTimeout = 6000; c.readTimeout = 6000
                c.setRequestProperty("Accept", "application/json")
                if (c.responseCode != 200) null else parse(JSONObject(c.inputStream.bufferedReader().use { it.readText() }))
            } catch (_: Exception) { null }
            synchronized(cache) { cache[key] = segs }
            main.post { cb(segs) }
        }.start()
    }

    private fun parse(j: JSONObject): Segs? {
        val src = j.optJSONObject("media") ?: j
        fun list(name: String): List<Seg> {
            val a = src.optJSONArray(name) ?: return emptyList()
            return (0 until a.length()).mapNotNull { i -> a.optJSONObject(i) }.mapNotNull { o ->
                val s = if (o.isNull("start_ms")) 0L else o.optLong("start_ms", -1)
                val e = if (o.isNull("end_ms")) -1L else o.optLong("end_ms", -1)
                if (s < 0 || (e >= 0 && e <= s)) null else Seg(s, e)
            }
        }
        val segs = Segs(list("intro"), list("recap"), list("credits"))
        return if (segs.intro.isEmpty() && segs.recap.isEmpty() && segs.credits.isEmpty()) null else segs
    }
}
