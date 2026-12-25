package app.reelbox

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import org.json.JSONObject

/**
 * The home-screen widget (beta): Continue watching and your channels. The page sends what to show
 * (titles and keys only) whenever you leave the app; tapping a row opens that film, series or channel.
 */
object WidgetData {
    private fun prefs(c: Context) = c.getSharedPreferences("widget", Context.MODE_PRIVATE)
    fun save(c: Context, json: String) {
        prefs(c).edit().putString("data", json).apply()
        val m = AppWidgetManager.getInstance(c)
        val ids = m.getAppWidgetIds(ComponentName(c, StreamMeWidget::class.java))
        if (ids.isNotEmpty()) StreamMeWidget.draw(c, m, ids)
    }
    fun load(c: Context): JSONObject = try { JSONObject(prefs(c).getString("data", "{}") ?: "{}") } catch (_: Exception) { JSONObject() }
}

class StreamMeWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = draw(context, manager, ids)

    companion object {
        private val CONT = intArrayOf(R.id.w_c1, R.id.w_c2, R.id.w_c3)
        private val CHAN = intArrayOf(R.id.w_h1, R.id.w_h2, R.id.w_h3, R.id.w_h4)

        private fun open(c: Context, key: String, req: Int): PendingIntent =
            PendingIntent.getActivity(c, req, Intent(c, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra("open", key),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        fun draw(c: Context, manager: AppWidgetManager, ids: IntArray) {
            val d = WidgetData.load(c)
            val lab = d.optJSONObject("labels") ?: JSONObject()
            val cont = d.optJSONArray("cont"); val chans = d.optJSONArray("chans")
            val on = d.optBoolean("on", true)
            for (id in ids) {
                val v = RemoteViews(c.packageName, R.layout.widget)
                v.setOnClickPendingIntent(R.id.w_head, open(c, "view:home", 9000))
                v.setTextViewText(R.id.w_cont_t, lab.optString("cont", "Continue watching"))
                v.setTextViewText(R.id.w_chan_t, lab.optString("chans", "Your channels"))
                v.setTextViewText(R.id.w_empty, lab.optString("empty", "Open StreamMe"))
                val nc = if (on && cont != null) cont.length() else 0
                val nh = if (on && chans != null) chans.length() else 0
                CONT.forEachIndexed { i, rid ->
                    if (i < nc) {
                        val o = cont!!.getJSONObject(i)
                        val sub = o.optString("sub"); val pct = o.optInt("pct", 0)
                        v.setTextViewText(rid, o.optString("title") + (if (sub.isNotEmpty()) "  ·  $sub" else "") + (if (pct in 1..99) "  ·  $pct%" else ""))
                        v.setOnClickPendingIntent(rid, open(c, o.optString("key"), 9100 + i))
                        v.setViewVisibility(rid, View.VISIBLE)
                    } else v.setViewVisibility(rid, View.GONE)
                }
                CHAN.forEachIndexed { i, rid ->
                    if (i < nh) {
                        val o = chans!!.getJSONObject(i)
                        val sub = o.optString("sub")
                        v.setTextViewText(rid, o.optString("title") + (if (sub.isNotEmpty()) "  ·  $sub" else ""))
                        v.setOnClickPendingIntent(rid, open(c, o.optString("key"), 9200 + i))
                        v.setViewVisibility(rid, View.VISIBLE)
                    } else v.setViewVisibility(rid, View.GONE)
                }
                v.setViewVisibility(R.id.w_cont_t, if (nc > 0) View.VISIBLE else View.GONE)
                v.setViewVisibility(R.id.w_chan_t, if (nh > 0) View.VISIBLE else View.GONE)
                v.setViewVisibility(R.id.w_empty, if (nc + nh == 0) View.VISIBLE else View.GONE)
                v.setOnClickPendingIntent(R.id.w_empty, open(c, "view:home", 9001))
                manager.updateAppWidget(id, v)
            }
        }
    }
}
