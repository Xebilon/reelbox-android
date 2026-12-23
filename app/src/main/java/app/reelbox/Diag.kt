package app.reelbox

import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.StatFs
import android.webkit.WebView
import androidx.core.app.NotificationManagerCompat
import org.json.JSONArray
import org.json.JSONObject

/** A short log and device facts for "Copy diagnostics". Stream links lose their user name, password and server. */
object Diag {
    private const val MAX = 30
    private val streamPath = Regex("/(live|movie|series|timeshift)/[^/\\s]+/[^/\\s]+/")
    private val creds = Regex("(username|password)=[^&\\s]+", RegexOption.IGNORE_CASE)
    private val host = Regex("(https?://)([^/\\s:?#]+)(:\\d+)?")

    fun scrub(s: String): String = s.replace(streamPath, "/$1/***/***/").replace(creds, "$1=***")
        .replace(host) { m -> if (m.groupValues[2].endsWith("github.com") || m.groupValues[2] == "image.tmdb.org") m.value else m.groupValues[1] + "server" }

    fun log(c: Context, msg: String) {
        try {
            val p = c.getSharedPreferences("diag", Context.MODE_PRIVATE)
            val arr = JSONArray(p.getString("log", "[]"))
            arr.put(JSONArray().put(System.currentTimeMillis()).put(scrub(msg).take(300)))
            val out = JSONArray()
            for (i in maxOf(0, arr.length() - MAX) until arr.length()) out.put(arr.get(i))
            p.edit().putString("log", out.toString()).apply()
        } catch (_: Exception) {}
    }

    fun isMetered(c: Context): Boolean = try {
        (c.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).isActiveNetworkMetered
    } catch (_: Exception) { false }

    private fun network(c: Context): String = try {
        val cm = c.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        when {
            caps == null -> "offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile"
            else -> "other"
        }
    } catch (_: Exception) { "?" }

    fun report(c: Context): String {
        val o = JSONObject()
        try {
            val pi = c.packageManager.getPackageInfo(c.packageName, 0)
            @Suppress("DEPRECATION")
            o.put("app", "build ${if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else pi.versionCode.toLong()} (${pi.versionName})")
        } catch (_: Exception) {}
        o.put("device", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
        o.put("android", Build.VERSION.RELEASE)
        o.put("sdk", Build.VERSION.SDK_INT)
        try { if (Build.VERSION.SDK_INT >= 26) WebView.getCurrentWebViewPackage()?.let { o.put("webview", it.versionName) } } catch (_: Exception) {}
        o.put("network", network(c) + if (isMetered(c)) " (metered)" else "")
        o.put("tv", c.isTvDevice())
        try { o.put("freeMB", StatFs((c.getExternalFilesDir(null) ?: c.filesDir).path).availableBytes / 1_048_576) } catch (_: Exception) {}
        try { o.put("notifications", NotificationManagerCompat.from(c).areNotificationsEnabled()) } catch (_: Exception) {}
        try { o.put("memoryMB", (c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).largeMemoryClass) } catch (_: Exception) {}
        o.put("downloads", Downloads.count(c))
        try { o.put("log", JSONArray(c.getSharedPreferences("diag", Context.MODE_PRIVATE).getString("log", "[]"))) } catch (_: Exception) {}
        return o.toString()
    }
}
