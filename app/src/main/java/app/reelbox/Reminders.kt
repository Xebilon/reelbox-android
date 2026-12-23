package app.reelbox

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import org.json.JSONObject

/** Programme reminders from the TV Guide: a notification a minute before it starts, even when the app is closed. */
object Reminders {
    private const val CHANNEL = "reminders"

    private fun pending(ctx: Context, id: String, json: String?): PendingIntent {
        val i = Intent(ctx, ReminderReceiver::class.java).setAction("app.reelbox.REMIND:$id")
        if (json != null) i.putExtra("r", json)
        return PendingIntent.getBroadcast(ctx, id.hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun set(ctx: Context, json: String) {
        val o = JSONObject(json)
        val id = o.getString("id")
        val at = o.optLong("at", 0)
        if (at <= System.currentTimeMillis() - 60_000) return
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        // not an exact alarm (that needs a special permission); Android may deliver it a little late in deep sleep
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(ctx, id, json))
    }

    fun cancel(ctx: Context, id: String) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        am.cancel(pending(ctx, id, null))
    }

    fun notify(ctx: Context, json: String) {
        val o = JSONObject(json)
        L.init(ctx)
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (nm?.getNotificationChannel(CHANNEL) == null)
                nm?.createNotificationChannel(NotificationChannel(CHANNEL, L.t("Programme reminders", "Programpåminnelser"), NotificationManager.IMPORTANCE_HIGH))
        }
        val open = Intent(ctx, MainActivity::class.java).putExtra("open", o.optString("key")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi = PendingIntent.getActivity(ctx, o.optString("id").hashCode(), open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(o.optString("title"))
            .setContentText(o.optString("text") + L.t(" · tap to watch", " · tryck för att titta"))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        try { NotificationManagerCompat.from(ctx).notify(o.optString("id").hashCode(), n) } catch (_: SecurityException) {}
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val json = intent.getStringExtra("r") ?: return
        Reminders.notify(context, json)
    }
}
