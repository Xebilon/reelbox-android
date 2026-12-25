package app.reelbox

import android.media.audiofx.DynamicsProcessing
import android.os.Build

/**
 * Even sound between channels (beta, off unless you turn it on): a compressor and a limiter on the
 * player's sound, so quiet channels come up and loud ones come down. Night mode squeezes harder.
 * Android 9 and newer (DynamicsProcessing). Not with Dolby/DTS passthrough, where the sound goes to the
 * TV or soundbar untouched.
 */
object Sound {
    /** level: 0 off, 1 even, 2 night. Returns the effect (keep it, release it later) or null. */
    fun attach(sessionId: Int, level: Int): Any? {
        if (level <= 0 || sessionId <= 0 || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        return try {
            val night = level >= 2
            val cfg = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2,
                false, 0,   // no pre-EQ
                true, 1,    // one compressor band for everything
                false, 0,   // no post-EQ
                true        // a limiter at the end, so nothing clips
            ).build()
            val dp = DynamicsProcessing(0, sessionId, cfg)
            // enabled, cutoff Hz, attack ms, release ms, ratio, threshold dB, knee dB, noise gate dB, expander ratio, pre-gain dB, post-gain dB
            val band = DynamicsProcessing.MbcBand(true, 20000f, if (night) 5f else 12f, if (night) 250f else 400f,
                if (night) 6f else 3f, if (night) -40f else -30f, 8f, -90f, 1f, 0f, if (night) 12f else 8f)
            dp.setMbcBandAllChannelsTo(0, band)
            // in use, enabled, link group, attack ms, release ms, ratio, threshold dB, post-gain dB
            dp.setLimiterAllChannelsTo(DynamicsProcessing.Limiter(true, true, 0, 1f, 60f, 10f, -2f, 0f))
            dp.enabled = true
            dp
        } catch (_: Throwable) { null }
    }

    fun release(fx: Any?) { try { (fx as? DynamicsProcessing)?.release() } catch (_: Throwable) {} }

    /** the same for VLC, which has its own sound filters */
    fun vlcOptions(level: Int): List<String> = when {
        level >= 2 -> listOf("--audio-filter=compressor:normvol")
        level == 1 -> listOf("--audio-filter=compressor")
        else -> emptyList()
    }
}
