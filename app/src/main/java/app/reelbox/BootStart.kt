package app.reelbox

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

/**
 * Start with the TV box (beta, off unless you turn it on). Android 10 and newer only let an app open
 * itself at start-up when it may "display over other apps", so StreamMe asks for that first. Some TV boxes
 * have no screen for that permission at all; then this can't work, and the page says so.
 */
object BootStart {
    private fun prefs(c: Context) = c.getSharedPreferences("boot", Context.MODE_PRIVATE)
    fun isOn(c: Context) = prefs(c).getBoolean("on", false)

    /** "ok", "askOverlay" (allow it on the next screen) or "unavailable" (this box has no such setting) */
    fun set(c: Context, on: Boolean): String {
        prefs(c).edit().putBoolean("on", on).apply()
        if (!on) return "ok"
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || Settings.canDrawOverlays(c)) return "ok"
        return if (overlayIntent(c).resolveActivity(c.packageManager) != null) "askOverlay" else "unavailable"
    }

    fun overlayIntent(c: Context) =
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + c.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val a = intent.action ?: return
        if (a != Intent.ACTION_BOOT_COMPLETED && a != "android.intent.action.QUICKBOOT_POWERON") return
        try { Recorder.restore(context) } catch (_: Exception) {}   // recordings: their alarms again
        if (!BootStart.isOn(context)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !Settings.canDrawOverlays(context)) return
        try {
            context.startActivity(Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra("open", "view:last"))
        } catch (_: Exception) {}
    }
}
