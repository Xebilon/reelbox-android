package app.reelbox

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.content.ContextCompat

/**
 * The theme colour (Settings → App → Theme) for the player's own buttons, lists and bars.
 * StreamMe pink is what the layouts already use, so then nothing is changed.
 */
object Accent {
    /** 0 = StreamMe pink */
    var color = 0
        private set
    private var ink = Color.WHITE
    /** text on a coloured button */
    val inkColor get() = if (color == 0) Color.WHITE else ink

    fun set(c: String?, inkHex: String?, isDefault: Boolean) {
        color = if (isDefault || c.isNullOrEmpty()) 0 else try { Color.parseColor(c) } catch (_: Exception) { 0 }
        ink = try { Color.parseColor(inkHex?.ifEmpty { null } ?: "#FFFFFF") } catch (_: Exception) { Color.WHITE }
    }

    private fun dp(v: View, x: Float) = x * v.resources.displayMetrics.density
    private fun alpha(c: Int, a: Int) = (c and 0x00FFFFFF) or (a shl 24)
    private fun shape(v: View, fill: Int, radius: Float, stroke: Int = 0, strokeDp: Float = 2f, oval: Boolean = false) = GradientDrawable().apply {
        if (oval) shape = GradientDrawable.OVAL else cornerRadius = dp(v, radius)
        setColor(fill)
        if (stroke != 0) setStroke(dp(v, strokeDp).toInt(), stroke)
    }
    private val FOCUSED = intArrayOf(android.R.attr.state_focused)
    private val PRESSED = intArrayOf(android.R.attr.state_pressed)
    private val SELECTED = intArrayOf(android.R.attr.state_selected)
    private val ACTIVATED = intArrayOf(android.R.attr.state_activated)
    private val ANY = intArrayOf()

    private fun pill(v: View) = StateListDrawable().apply {
        addState(FOCUSED, shape(v, color, 22f)); addState(PRESSED, shape(v, color, 22f)); addState(ANY, shape(v, 0x33FFFFFF, 22f))
    }
    private fun icon(v: View) = StateListDrawable().apply {
        addState(FOCUSED, shape(v, color, 0f, oval = true)); addState(PRESSED, shape(v, color, 0f, oval = true)); addState(ANY, shape(v, 0, 0f, oval = true))
    }
    private fun row(v: View) = StateListDrawable().apply {
        addState(FOCUSED, shape(v, alpha(color, 0x33), 10f, color)); addState(SELECTED, shape(v, alpha(color, 0x33), 10f, color))
        addState(PRESSED, shape(v, 0x22FFFFFF, 10f)); addState(ACTIVATED, shape(v, alpha(color, 0x26), 10f)); addState(ANY, shape(v, 0, 10f))
    }
    private fun seekFocus(v: View) = StateListDrawable().apply { addState(FOCUSED, shape(v, alpha(color, 0x26), 18f, color)); addState(ANY, shape(v, 0, 0f)) }
    private fun primary(v: View) = StateListDrawable().apply { addState(FOCUSED, shape(v, 0xFFFFD37A.toInt(), 22f, Color.WHITE, 3f)); addState(ANY, shape(v, color, 22f)) }

    /** what was changed, so StreamMe pink can be put back when the theme changes while the player is open */
    private val undo = ArrayList<() -> Unit>()

    /** walks the views and swaps the pink for the theme colour; [whole] = the player screen (pink is put back when chosen again) */
    fun apply(root: View, whole: Boolean = false) {
        val c = root.context
        if (whole) { undo.forEach { it() }; undo.clear() }
        if (color == 0) return
        fun cs(id: Int) = ContextCompat.getDrawable(c, id)?.constantState
        val kinds = listOf(cs(R.drawable.bg_pill_btn) to ::pill, cs(R.drawable.bg_icon_btn) to ::icon, cs(R.drawable.bg_chan_row) to ::row,
            cs(R.drawable.bg_seek_focus) to ::seekFocus, cs(R.drawable.bg_pill_primary) to ::primary)
        val pink = ContextCompat.getColor(c, R.color.accent)
        val tint = ColorStateList.valueOf(color)
        val iconTint = ColorStateList(arrayOf(FOCUSED, PRESSED, ANY), intArrayOf(ink, ink, Color.WHITE))
        fun walk(v: View) {
            val bg: Drawable? = v.background
            val make = kinds.firstOrNull { (s, _) -> s != null && bg?.constantState === s }?.second
            if (make != null) { v.background = make(v); undo += { v.background = bg } }
            when (v) {
                is SeekBar -> { val p = v.progressTintList; val t = v.thumbTintList; v.progressTintList = tint; v.thumbTintList = tint; undo += { v.progressTintList = p; v.thumbTintList = t } }
                is ProgressBar -> { val i = v.indeterminateTintList; val p = v.progressTintList; v.indeterminateTintList = tint; v.progressTintList = tint; undo += { v.indeterminateTintList = i; v.progressTintList = p } }
                is TextView -> if (v.currentTextColor == pink) { v.setTextColor(color); undo += { v.setTextColor(pink) } }
                is ImageView -> {
                    val t = v.imageTintList
                    if (t != null && t.defaultColor == pink) { v.imageTintList = tint; undo += { v.imageTintList = t } }
                    else if (t != null && ink != Color.WHITE && make != null && t.getColorForState(FOCUSED, 0) == Color.WHITE) { v.imageTintList = iconTint; undo += { v.imageTintList = t } }
                }
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
    }
}
