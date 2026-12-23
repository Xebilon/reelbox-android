package app.reelbox

import android.content.Context
import java.util.Locale

/** Interface language for the native screens. The web page tells us which one the person picked (English or Swedish). */
object L {
    @Volatile var sv = false
        private set

    fun init(c: Context) {
        val saved = c.getSharedPreferences("ui", Context.MODE_PRIVATE).getString("lang", "") ?: ""
        sv = if (saved.isEmpty()) Locale.getDefault().language == "sv" else saved == "sv"
    }

    fun set(c: Context, lang: String) {
        if (lang != "sv" && lang != "en") return
        c.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putString("lang", lang).apply()
        sv = lang == "sv"
    }

    /** English text, or the Swedish one when the interface is Swedish */
    fun t(en: String, svText: String) = if (sv) svText else en
}
