package app.reelbox

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.webkit.WebSettings
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Films and episodes saved on the phone or tablet, to watch without a connection.
 * Android's own download service does the work (with its progress notification), one file at a time,
 * because most accounts allow only one stream at once. Files live in the app's own folder and go away with the app.
 */
object Downloads {
    private const val PREFS = "downloads"

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun load(c: Context): JSONArray = try { JSONArray(prefs(c).getString("items", "[]")) } catch (_: Exception) { JSONArray() }
    private fun save(c: Context, a: JSONArray) { prefs(c).edit().putString("items", a.toString()).apply() }
    private fun dm(c: Context) = c.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    private fun dir(c: Context): File = File(c.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: c.filesDir, "streamme").apply { mkdirs() }

    fun count(c: Context) = load(c).length()

    /** json: key, title, sub, url, ext, logo, hist, mobile (allowed over mobile data) */
    @Synchronized fun add(c: Context, json: String): Boolean {
        val o = JSONObject(json)
        val key = o.optString("key"); if (key.isEmpty() || !o.optString("url").startsWith("http")) return false
        val a = load(c)
        for (i in 0 until a.length()) if (a.getJSONObject(i).optString("key") == key) return true   // already there
        o.put("state", "queued"); o.put("added", System.currentTimeMillis()); o.put("dm", -1L)
        a.put(o); save(c, a)
        next(c)
        return true
    }

    /** start the next waiting download when nothing else is downloading */
    @Synchronized fun next(c: Context) {
        val a = load(c)
        refresh(c, a)
        for (i in 0 until a.length()) if (a.getJSONObject(i).optString("state") == "running") { save(c, a); return }
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            if (o.optString("state") != "queued") continue
            try {
                val safe = o.optString("key").replace(Regex("[^A-Za-z0-9_-]"), "_")
                val ext = o.optString("ext").ifEmpty { "mp4" }.lowercase().replace(Regex("[^a-z0-9]"), "")
                val file = File(dir(c), "$safe.$ext"); if (file.exists()) file.delete()
                val r = DownloadManager.Request(Uri.parse(o.getString("url")))
                    .setTitle(o.optString("title").ifEmpty { "StreamMe" })
                    .setDescription(o.optString("sub").ifEmpty { "StreamMe" })
                    .setDestinationInExternalFilesDir(c, Environment.DIRECTORY_MOVIES, "streamme/${file.name}")
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setAllowedOverMetered(o.optBoolean("mobile", false))
                    .setAllowedOverRoaming(false)
                try { r.addRequestHeader("User-Agent", WebSettings.getDefaultUserAgent(c)) } catch (_: Exception) {}
                o.put("dm", dm(c).enqueue(r)); o.put("state", "running"); o.put("file", file.absolutePath)
            } catch (e: Exception) {
                o.put("state", "failed"); o.put("error", e.message ?: "error")
                Diag.log(c, "download failed to start: ${e.message}")
                continue
            }
            break
        }
        save(c, a)
    }

    /** read progress from Android's download service */
    private fun refresh(c: Context, a: JSONArray) {
        val ids = (0 until a.length()).map { a.getJSONObject(it) }.filter { it.optLong("dm", -1) >= 0 && it.optString("state") == "running" }
        if (ids.isEmpty()) return
        val q = DownloadManager.Query().setFilterById(*ids.map { it.getLong("dm") }.toLongArray())
        val seen = HashSet<Long>()
        try {
            dm(c).query(q)?.use { cur ->
                val iId = cur.getColumnIndex(DownloadManager.COLUMN_ID)
                val iSt = cur.getColumnIndex(DownloadManager.COLUMN_STATUS)
                val iSo = cur.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                val iTo = cur.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                val iRe = cur.getColumnIndex(DownloadManager.COLUMN_REASON)
                while (cur.moveToNext()) {
                    val id = cur.getLong(iId); seen += id
                    val o = ids.firstOrNull { it.getLong("dm") == id } ?: continue
                    o.put("done", cur.getLong(iSo)); o.put("total", cur.getLong(iTo))
                    when (cur.getInt(iSt)) {
                        DownloadManager.STATUS_SUCCESSFUL -> { o.put("state", "done"); o.put("finished", System.currentTimeMillis()) }
                        DownloadManager.STATUS_FAILED -> { o.put("state", "failed"); o.put("error", "reason ${cur.getInt(iRe)}"); Diag.log(c, "download failed: reason ${cur.getInt(iRe)}") }
                        DownloadManager.STATUS_PAUSED -> o.put("paused", cur.getInt(iRe))
                        else -> o.remove("paused")
                    }
                }
            }
        } catch (_: Exception) {}
        // removed from Android's list (for example cleared by the user): treat as failed
        for (o in ids) if (o.getLong("dm") !in seen && o.optString("state") == "running") { o.put("state", "failed"); o.put("error", "cancelled") }
    }

    @Synchronized fun list(c: Context): String {
        val a = load(c); val before = a.toString()
        refresh(c, a)
        val after = a.toString()
        if (after != before) { save(c, a); if (after.contains("\"state\":\"queued\"")) next(c) }
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            val f = File(o.optString("file"))
            if (o.optString("state") == "done") { if (f.exists()) { o.put("uri", Uri.fromFile(f).toString()); o.put("size", f.length()) } else o.put("state", "missing") }
        }
        return a.toString()
    }

    @Synchronized fun remove(c: Context, key: String) {
        val a = load(c); val out = JSONArray()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            if (o.optString("key") != key) { out.put(o); continue }
            val id = o.optLong("dm", -1)
            try { if (id >= 0) dm(c).remove(id) } catch (_: Exception) {}
            try { File(o.optString("file")).takeIf { it.path.isNotEmpty() }?.delete() } catch (_: Exception) {}
        }
        save(c, out)
        next(c)
    }

    @Synchronized fun retry(c: Context, key: String) {
        val a = load(c)
        for (i in 0 until a.length()) { val o = a.getJSONObject(i); if (o.optString("key") == key && o.optString("state") in setOf("failed", "missing")) { o.put("state", "queued"); o.put("dm", -1L); o.remove("error") } }
        save(c, a); next(c)
    }

    fun usedBytes(c: Context): Long = try { dir(c).listFiles()?.sumOf { it.length() } ?: 0 } catch (_: Exception) { 0 }

    fun freeBytes(c: Context): Long = try { android.os.StatFs(dir(c).path).availableBytes } catch (_: Exception) { -1 }
}

/** Android tells us when a download finished: start the next one */
class DownloadReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == DownloadManager.ACTION_DOWNLOAD_COMPLETE) {
            val r = goAsync()
            Thread { try { Downloads.list(context); Downloads.next(context) } finally { r.finish() } }.start()
        }
    }
}
