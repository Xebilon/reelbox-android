package app.reelbox

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * New episodes: twice a day, while the app is closed, look up the series in My List / Continue watching
 * and send a notification when one has more episodes than last time.
 */
object Episodes {
    private const val JOB_ID = 4711
    private const val CHANNEL = "episodes"
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("episodes", Context.MODE_PRIVATE)

    /** From the page: {"api": ".../player_api.php?username=..&password=..", "items": [{"id","name","count"}]} */
    fun watch(ctx: Context, json: String) {
        val o = JSONObject(json)
        val p = prefs(ctx)
        val known = JSONObject(p.getString("counts", "{}") ?: "{}")
        val items = o.optJSONArray("items") ?: JSONArray()
        for (i in 0 until items.length()) {
            val it = items.getJSONObject(i)
            val c = it.optInt("count", 0)
            if (c > known.optInt(it.getString("id"), 0)) known.put(it.getString("id"), c)   // what you've seen in the app
        }
        val hours = o.optInt("hours", 12).coerceIn(1, 12)
        val was = p.getInt("hours", 12)
        p.edit().putString("api", o.optString("api")).putString("items", items.toString()).putString("counts", known.toString()).putInt("hours", hours).apply()
        if (hours != was) (ctx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler)?.cancel(JOB_ID)   // a new interval: schedule again
        schedule(ctx, items.length() > 0)
    }

    private fun schedule(ctx: Context, on: Boolean) {
        val js = ctx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        if (!on) { js.cancel(JOB_ID); return }
        if (js.getPendingJob(JOB_ID) != null) return
        val job = JobInfo.Builder(JOB_ID, ComponentName(ctx, EpisodeJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(prefs(ctx).getInt("hours", 12) * 60 * 60 * 1000L)
            .setPersisted(true)
            .build()
        try { js.schedule(job) } catch (_: Exception) {}
    }

    /** Runs on a background thread. */
    fun check(ctx: Context) {
        val p = prefs(ctx)
        val api = p.getString("api", null) ?: return
        val items = JSONArray(p.getString("items", "[]") ?: "[]")
        val counts = JSONObject(p.getString("counts", "{}") ?: "{}")
        val news = mutableListOf<Pair<String, String>>()
        for (i in 0 until items.length()) {
            val it = items.getJSONObject(i)
            val id = it.getString("id")
            val n = try { episodeCount("$api&action=get_series_info&series_id=$id") } catch (_: Exception) { -1 }
            if (n <= 0) continue
            val before = counts.optInt(id, 0)
            if (before in 1 until n) news += id to it.optString("name")
            counts.put(id, maxOf(n, before))
        }
        p.edit().putString("counts", counts.toString()).apply()
        for ((id, name) in news) notify(ctx, id, name)
    }

    private fun episodeCount(url: String): Int {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 20_000
        try {
            val eps = JSONObject(c.inputStream.bufferedReader().use { it.readText() }).opt("episodes")
            var n = 0
            when (eps) {
                is JSONObject -> eps.keys().forEach { k -> n += (eps.optJSONArray(k)?.length() ?: 0) }
                is JSONArray -> for (i in 0 until eps.length()) n += (eps.optJSONArray(i)?.length() ?: 1)
            }
            return n
        } finally { c.disconnect() }
    }

    private fun notify(ctx: Context, id: String, name: String) {
        L.init(ctx)
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (nm?.getNotificationChannel(CHANNEL) == null)
                nm?.createNotificationChannel(NotificationChannel(CHANNEL, L.t("New episodes", "Nya avsnitt"), NotificationManager.IMPORTANCE_DEFAULT))
        }
        val open = Intent(ctx, MainActivity::class.java).putExtra("open", "series:$id").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi = PendingIntent.getActivity(ctx, ("ep$id").hashCode(), open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(L.t("New episodes", "Nya avsnitt"))
            .setContentText(L.t("$name has new episodes · tap to watch", "$name har nya avsnitt · tryck för att titta"))
            .setContentIntent(pi).setAutoCancel(true).build()
        try { NotificationManagerCompat.from(ctx).notify(("ep$id").hashCode(), n) } catch (_: SecurityException) {}
    }
}

class EpisodeJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        Thread { try { Episodes.check(applicationContext) } catch (_: Exception) {}; jobFinished(params, false) }.start()
        return true
    }
    override fun onStopJob(params: JobParameters) = true
}
