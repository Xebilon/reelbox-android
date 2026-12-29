package app.reelbox

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.zip.ZipInputStream

/**
 * Subtitles from the internet (Beta): SubDL first, OpenSubtitles as the backup, each with the user's own free
 * account (the keys are typed into StreamMe's Settings; StreamMe has no account there of its own). Only the
 * title's name, year, TMDB number, season and episode, and those keys, are sent.
 * The page has the same thing for the PC and the LG TV (SubWeb in Reelbox.html). Everything here blocks: call it
 * from a background thread.
 */
object SubSearch {
    data class Cfg(val subdl: String, val osKey: String, val osUser: String, val osPass: String, val langs: List<String>)
    data class Query(val type: String, val tmdb: String, val name: String, val year: String, val s: Int, val e: Int)
    data class Hit(val src: String, val name: String, val lang: String, val hi: Boolean, val ep: Boolean, val url: String, val fileId: Long, val n: Int)
    class Problem(msg: String) : Exception(msg)

    var userAgent = "StreamMe"
    private var osToken: Pair<String, Long>? = null

    fun cfg(o: JSONObject?): Cfg? {
        o ?: return null
        val c = Cfg(o.optString("subdl").trim(), o.optString("osKey").trim(), o.optString("osUser").trim(), o.optString("osPass"),
            o.optString("langs").lowercase().split(Regex("[\\s,;]+")).filter { it.matches(Regex("^[a-z]{2,3}(-[a-z]{2})?$")) }.take(4).ifEmpty { listOf("en") })
        return if (c.subdl.isEmpty() && c.osKey.isEmpty()) null else c
    }

    fun query(o: JSONObject?): Query? {
        o ?: return null
        val q = Query(o.optString("type", "movie"), o.optString("tmdb"), o.optString("name"), o.optString("year"), o.optInt("s", 0), o.optInt("e", 0))
        return if (q.tmdb.isEmpty() && q.name.isBlank()) null else q
    }

    private fun bareName(q: Query) = q.name.replace(Regex("^\\s*[A-Z]{2,4}\\s*[|:-]\\s*"), "").replace(Regex("\\[[^\\]]*]|\\([^)]*\\)"), " ")
        .replace(Regex("\\b(19|20)\\d\\d\\b.*$"), "").replace(Regex("\\s+"), " ").trim()

    private class Res(val status: Int, val bytes: ByteArray) { val text get() = String(bytes, Charsets.UTF_8) }

    private fun req(method: String, url: String, headers: Map<String, String> = emptyMap(), body: String? = null): Res {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 12_000; c.readTimeout = 20_000
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", userAgent)
        headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
        if (body != null) { c.doOutput = true; c.outputStream.use { it.write(body.toByteArray()) } }
        val st = c.responseCode
        val inp = if (st >= 400) c.errorStream else c.inputStream
        val out = ByteArrayOutputStream()
        inp?.use { s -> val b = ByteArray(16_384); var total = 0; while (true) { val n = s.read(b); if (n < 0) break; total += n; if (total > 12 * 1048576) break; out.write(b, 0, n) } }
        c.disconnect()
        return Res(st, out.toByteArray())
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    /** what's there: SubDL first; OpenSubtitles if SubDL has nothing (or no key) */
    fun search(c: Cfg, q: Query): List<Hit> {
        val out = mutableListOf<Hit>(); val errs = mutableListOf<String>()
        if (c.subdl.isNotEmpty()) try { out += subdl(c, q) } catch (e: Exception) { errs += "SubDL: ${e.message}" }
        if (out.isEmpty() && c.osKey.isNotEmpty()) try { out += os(c, q) } catch (e: Exception) { errs += "OpenSubtitles: ${e.message}" }
        if (out.isEmpty() && errs.isNotEmpty()) throw Problem(errs.joinToString(" · "))
        fun rank(h: Hit) = (c.langs.indexOf(h.lang).let { if (it < 0) 9 else it }) * 1000 - (if (h.ep) 500 else 0) - minOf(400, h.n / 100) + (if (h.hi) 50 else 0)
        return out.sortedBy { rank(it) }.take(40)
    }

    private fun subdl(c: Cfg, q: Query): List<Hit> {
        val p = linkedMapOf("api_key" to c.subdl, "subs_per_page" to "30", "languages" to c.langs.joinToString(",") { it.uppercase().replace('-', '_') }, "type" to if (q.type == "tv") "tv" else "movie")
        if (q.tmdb.isNotEmpty()) p["tmdb_id"] = q.tmdb else { p["film_name"] = bareName(q); if (q.year.isNotEmpty()) p["year"] = q.year }
        if (q.type == "tv") { if (q.s > 0) p["season_number"] = "${q.s}"; if (q.e > 0) p["episode_number"] = "${q.e}" }
        val r = req("GET", "https://api.subdl.com/api/v1/subtitles?" + p.entries.joinToString("&") { "${it.key}=${enc(it.value)}" })
        val j = try { JSONObject(r.text) } catch (_: Exception) { JSONObject() }
        if (r.status == 401 || r.status == 403 || j.optString("error").contains(Regex("(?i)api.?key"))) throw Problem("the API key wasn’t accepted")
        if (!j.optBoolean("status")) return emptyList()
        val a = j.optJSONArray("subtitles") ?: return emptyList()
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }.filter { it.optString("url").isNotEmpty() }.map { x ->
            var lang = x.optString("language").ifEmpty { x.optString("lang") }.lowercase().replace('_', '-')
            if (lang.length > 3 && !lang.contains('-')) lang = lang.take(2)
            Hit("subdl", x.optString("release_name").ifEmpty { x.optString("name", "SubDL") }, lang, x.optBoolean("hi"), q.type == "tv" && x.optInt("episode", -1) == q.e,
                "https://dl.subdl.com" + x.optString("url"), 0, 0)
        }
    }

    private fun osHeaders(c: Cfg) = mapOf("Api-Key" to c.osKey, "Accept" to "application/json")

    private fun osLogin(c: Cfg): String {
        if (c.osUser.isEmpty() || c.osPass.isEmpty()) return ""
        osToken?.let { if (System.currentTimeMillis() - it.second < 20 * 3_600_000L) return it.first }
        val r = req("POST", "https://api.opensubtitles.com/api/v1/login", osHeaders(c) + ("Content-Type" to "application/json"),
            JSONObject().put("username", c.osUser).put("password", c.osPass).toString())
        val t = try { JSONObject(r.text).optString("token") } catch (_: Exception) { "" }
        if (t.isEmpty()) return ""
        osToken = t to System.currentTimeMillis()
        return t
    }

    private fun os(c: Cfg, q: Query): List<Hit> {
        val p = sortedMapOf<String, String>()
        if (q.type == "tv") {
            if (q.tmdb.isNotEmpty()) p["parent_tmdb_id"] = q.tmdb else p["query"] = bareName(q).lowercase()
            if (q.s > 0) p["season_number"] = "${q.s}"; if (q.e > 0) p["episode_number"] = "${q.e}"
            p["type"] = "episode"
        } else {
            if (q.tmdb.isNotEmpty()) p["tmdb_id"] = q.tmdb else { p["query"] = bareName(q).lowercase(); if (q.year.isNotEmpty()) p["year"] = q.year }
            p["type"] = "movie"
        }
        p["languages"] = c.langs.sorted().joinToString(",")
        val r = req("GET", "https://api.opensubtitles.com/api/v1/subtitles?" + p.entries.joinToString("&") { "${it.key}=${enc(it.value)}" }, osHeaders(c))
        if (r.status == 401 || r.status == 403) throw Problem("the API key wasn’t accepted")
        val d = try { JSONObject(r.text).optJSONArray("data") } catch (_: Exception) { null } ?: return emptyList()
        return (0 until d.length()).mapNotNull { d.optJSONObject(it)?.optJSONObject("attributes") }.mapNotNull { a ->
            val f = a.optJSONArray("files")?.optJSONObject(0) ?: return@mapNotNull null
            if (a.optBoolean("machine_translated")) return@mapNotNull null
            Hit("os", a.optString("release").ifEmpty { f.optString("file_name", "OpenSubtitles") }, a.optString("language").lowercase(), a.optBoolean("hearing_impaired"), q.type == "tv", "", f.optLong("file_id"), a.optInt("download_count"))
        }
    }

    /** the subtitle file, saved in dir: SubRip, SubStation or WebVTT (ExoPlayer and VLC read them all) */
    fun fetch(c: Cfg, h: Hit, q: Query, dir: File): File {
        dir.mkdirs()
        var name: String
        var bytes: ByteArray
        if (h.src == "subdl") {
            val r = req("GET", h.url)
            if (r.status != 200 || r.bytes.isEmpty()) throw Problem("download ${r.status}")
            if (r.bytes.size > 1 && r.bytes[0] == 'P'.code.toByte() && r.bytes[1] == 'K'.code.toByte()) {
                val files = mutableListOf<Pair<String, ByteArray>>()
                ZipInputStream(r.bytes.inputStream()).use { z ->
                    while (true) {
                        val e = z.nextEntry ?: break
                        if (!e.isDirectory && e.name.contains(Regex("(?i)\\.(srt|vtt|ass|ssa)$"))) files += e.name to z.readBytes()
                    }
                }
                if (files.isEmpty()) throw Problem("no subtitle in the download")
                val ep = Regex("(?i)s(\\d{1,2})\\s*[._-]?\\s*e(\\d{1,3})|(\\d{1,2})x(\\d{2,3})")
                val want = if (q.type == "tv" && q.e > 0) files.firstOrNull { f ->
                    ep.find(f.first)?.let { m -> (m.groupValues[2].ifEmpty { m.groupValues[4] }).toIntOrNull() == q.e && (q.s <= 0 || (m.groupValues[1].ifEmpty { m.groupValues[3] }).toIntOrNull() == q.s) } == true
                } else null
                val f = want ?: files.sortedByDescending { if (it.first.endsWith(".srt", true)) 1 else 0 }.first()
                name = f.first; bytes = f.second
            } else { name = "sub.srt"; bytes = r.bytes }
        } else {
            val tok = try { osLogin(c) } catch (_: Exception) { "" }
            val r = req("POST", "https://api.opensubtitles.com/api/v1/download", osHeaders(c) + ("Content-Type" to "application/json") + (if (tok.isNotEmpty()) mapOf("Authorization" to "Bearer $tok") else emptyMap()),
                JSONObject().put("file_id", h.fileId).toString())
            val j = try { JSONObject(r.text) } catch (_: Exception) { JSONObject() }
            val link = j.optString("link")
            if (link.isEmpty()) throw Problem(if (r.status == 406 || j.optString("message").contains(Regex("(?i)quota|limit"))) "You’ve used today’s OpenSubtitles downloads. A free account gives more." else j.optString("message").ifEmpty { "download ${r.status}" })
            val f = req("GET", link)
            name = j.optString("file_name").ifEmpty { "sub.srt" }; bytes = f.bytes
        }
        val ext = Regex("(?i)\\.(srt|vtt|ass|ssa)$").find(name)?.groupValues?.get(1)?.lowercase() ?: "srt"
        val text = decode(bytes, h.lang)
        val out = File(dir, "web-${(h.src + h.url + h.fileId).hashCode().toUInt()}.$ext")
        out.writeText(text, Charsets.UTF_8)
        return out
    }

    /** UTF-8 if it is, otherwise the usual old encoding for that language */
    private fun decode(b: ByteArray, lang: String): String {
        if (b.size >= 2 && b[0] == 0xFF.toByte() && b[1] == 0xFE.toByte()) return String(b, Charsets.UTF_16LE).removePrefix("\uFEFF")
        if (b.size >= 2 && b[0] == 0xFE.toByte() && b[1] == 0xFF.toByte()) return String(b, Charsets.UTF_16BE).removePrefix("\uFEFF")
        try {
            return Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(b)).toString().removePrefix("\uFEFF")
        } catch (_: Exception) {}
        val cs = when (lang.take(2)) {
            "ru", "uk", "bg", "mk", "be" -> "windows-1251"
            "pl", "cs", "sk", "hu", "ro", "hr", "sl", "sr", "bs", "sq" -> "windows-1250"
            "el" -> "windows-1253"; "tr" -> "windows-1254"; "he" -> "windows-1255"; "ar", "fa" -> "windows-1256"
            "et", "lv", "lt" -> "windows-1257"; "vi" -> "windows-1258"; "th" -> "x-windows-874"
            else -> "windows-1252"
        }
        return try { String(b, Charset.forName(cs)) } catch (_: Exception) { String(b, Charsets.ISO_8859_1) }
    }
}
