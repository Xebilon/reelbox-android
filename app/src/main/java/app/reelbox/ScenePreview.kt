package app.reelbox

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.TextureView
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory

/**
 * Pictures while you move along the player's bar (Beta): a second, silent player jumps to that spot and shows
 * its picture. It needs a second connection to the provider, so the player only uses it on accounts that allow
 * two or more streams at once (or for a download, which needs no connection). If it fails once (the account said
 * no, or the box can't decode two videos), it isn't tried again until the player closes.
 */
@OptIn(UnstableApi::class)
class ScenePreview(
    private val ctx: Context,
    private val frame: FrameLayout,
    private val userAgent: String,
    private val onPicture: (Boolean) -> Unit
) {
    private var player: ExoPlayer? = null
    private var url = ""
    private var stream = false
    private var failed = false
    private val ui = Handler(Looper.getMainLooper())
    private var pending: Runnable? = null

    private fun ensure(): ExoPlayer? {
        if (failed) return null
        player?.let { return it }
        return try {
            val http = DefaultHttpDataSource.Factory()
                .setUserAgent(userAgent)
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(8_000)
                .setReadTimeoutMs(10_000)
            val extractors = DefaultExtractorsFactory()
                .setConstantBitrateSeekingEnabled(true)
                .setTsExtractorFlags(DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS)
            val p = ExoPlayer.Builder(ctx)
                .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(ctx, http), extractors))
                .build()
            p.volume = 0f
            p.setSeekParameters(SeekParameters.CLOSEST_SYNC)   // the nearest whole picture: quick
            // only the picture: no sound or subtitles, and no more than HD
            p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .setMaxVideoSize(1280, 720)
                .build()
            val tv = TextureView(ctx)
            frame.removeAllViews()
            frame.addView(tv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            p.setVideoTextureView(tv)
            p.addListener(object : Player.Listener {
                override fun onRenderedFirstFrame() {
                    onPicture(true)
                    // a catch-up stream: one picture is enough, stop downloading (the picture stays on the view)
                    if (stream) ui.post { try { player?.pause(); player?.stop() } catch (_: Throwable) {} }
                }
                override fun onPlayerError(error: PlaybackException) {
                    failed = true
                    onPicture(false)
                    ui.post { release() }
                }
            })
            player = p
            p
        } catch (_: Throwable) {
            failed = true
            null
        }
    }

    /** a film or an episode: the same file, at ms */
    fun showFile(u: String, ms: Long) = later(120) {
        val p = ensure() ?: return@later
        stream = false
        if (u != url) {
            url = u
            p.setMediaItem(MediaItem.fromUri(u), ms)
            p.prepare()
            p.playWhenReady = false
        } else p.seekTo(ms)
    }

    /** catch-up: a short copy from that moment, once the spot stops moving */
    fun showStream(u: String) = later(650) {
        if (u == url) return@later
        val p = ensure() ?: return@later
        stream = true
        url = u
        p.setMediaItem(MediaItem.fromUri(u))
        p.prepare()
        p.playWhenReady = false
    }

    private fun later(ms: Long, f: () -> Unit) {
        pending?.let { ui.removeCallbacks(it) }
        pending = Runnable(f).also { ui.postDelayed(it, ms) }
    }

    /** the bubble closed: stop downloading, keep the player for next time */
    fun stop() {
        pending?.let { ui.removeCallbacks(it) }
        pending = null
        try { player?.stop(); player?.clearMediaItems() } catch (_: Throwable) {}
        url = ""
        onPicture(false)
    }

    fun release() {
        pending?.let { ui.removeCallbacks(it) }
        pending = null
        try { player?.release() } catch (_: Throwable) {}
        player = null
        frame.removeAllViews()
        url = ""
    }
}
