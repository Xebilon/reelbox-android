package app.reelbox

import android.app.UiModeManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.widget.Toast

/**
 * Hands a playback request from the web page to the native player, and what was watched back again.
 * The player runs as its own task (so it can shrink to picture-in-picture), so it reports through
 * this listener instead of an activity result.
 */
object PlaySession {
    @Volatile var payload: String? = null
    @Volatile var onPlayed: ((String) -> Unit)? = null
    fun reportPlayed(json: String) { onPlayed?.invoke(json) }
}

fun Context.isTvDevice(): Boolean {
    val ui = getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
    if (ui?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION) return true
    val pm = packageManager
    return pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
        !pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
}

/** Opens a stream in VLC if it's installed, otherwise lets the user pick a video app. */
fun Context.openInExternalPlayer(url: String, title: String) {
    val uri = Uri.parse(url)
    val vlc = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "video/*")
        setPackage("org.videolan.vlc")
        putExtra("title", title)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        startActivity(vlc)
        return
    } catch (_: ActivityNotFoundException) {
    } catch (_: SecurityException) {
    }
    val any = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "video/*")
        putExtra("title", title)
    }
    try {
        startActivity(Intent.createChooser(any, L.t("Open with", "Öppna med")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        Toast.makeText(this, L.t("No other video app found. Install VLC to use this.", "Ingen annan videoapp hittades. Installera VLC för att använda detta."), Toast.LENGTH_LONG).show()
    }
}

fun formatTime(ms: Long): String {
    if (ms < 0) return "--:--"
    val s = ms / 1000
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) String.format("%d:%02d:%02d", h, m, sec) else String.format("%d:%02d", m, sec)
}
