package app.reelbox

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.View
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.ui.PlayerView
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout
import java.util.Locale

/** An audio or subtitle track the user can pick. */
data class Track(val id: Any, val label: String, val selected: Boolean, val lang: String = "")

/** Picture on screen: fit, zoom (fill the screen, crop the edges), stretch, or a forced 16:9 / 4:3 shape */
const val SCALE_FIT = 0
const val SCALE_ZOOM = 1
const val SCALE_STRETCH = 2
const val SCALE_169 = 3
const val SCALE_43 = 4

interface EngineListener {
    fun onState(buffering: Boolean, playing: Boolean)
    fun onEnded()
    /** decode = the stream loaded but its format can't be played by this engine */
    fun onError(message: String, decode: Boolean)
    fun onTracksChanged()
}

/** One playback engine. ExoPlayer and VLC both implement this, so the player screen works the same with either. */
interface Engine {
    val name: String
    fun load(url: String, ext: String, startMs: Long)
    fun play()
    fun pause()
    val isPlaying: Boolean
    val position: Long
    /** total length in ms, or -1 for live / unknown */
    val duration: Long
    fun seekTo(ms: Long)
    fun audioTracks(): List<Track>
    fun subtitleTracks(): List<Track>
    fun selectAudio(t: Track)
    fun selectSubtitle(t: Track?)
    /** width / height of the picture, or 0 if not known yet */
    val aspect: Float get() = 0f
    fun setSpeed(f: Float) {}
    /** 0..1, for the sleep timer's fade */
    fun setVolume(v: Float) {}
    /** close the current stream right away (accounts that allow one connection) */
    fun stop() {}
    /** the screen went off or another app is in front: keep the sound going without a picture */
    fun setBackground(on: Boolean) {}
    /** shift the sound and the subtitles, in ms (positive = later). Only the VLC engine can. */
    val canSync: Boolean get() = false
    fun setSync(audioMs: Long, subMs: Long) {}
    /** what's playing: picture size, codecs, sound, bitrate */
    fun info(): List<Pair<String, String>> = emptyList()
    fun setScale(mode: Int) {}
    /** the video's frames per second, or 0 if not known */
    val frameRate: Float get() = 0f
    /** frames shown so far (to measure the frame rate when the stream doesn't say), or -1 */
    val shownFrames: Int get() = -1
    /** language codes or names to pick automatically ("" = no preference, "off" = no subtitles) */
    fun preferLanguages(audio: String, sub: String) {}
    /** a subtitle file from the internet (srt, ass or vtt on this device): add it and show it */
    fun addSubtitle(file: java.io.File, lang: String, label: String) {}
    fun release()
}

private fun languageName(code: String?): String? {
    if (code.isNullOrBlank() || code == "und") return null
    val name = Locale.forLanguageTag(code).getDisplayLanguage(Locale.getDefault())
    return name.takeIf { it.isNotBlank() && !it.equals(code, true) } ?: code
}

private fun videoCodec(mime: String?): String = when (mime) {
    "video/avc" -> "H.264"; "video/hevc" -> "HEVC (H.265)"; "video/av01" -> "AV1"; "video/x-vnd.on2.vp9" -> "VP9"; "video/mpeg2" -> "MPEG-2"; null -> "?"; else -> mime.removePrefix("video/")
}

internal fun channelsName(n: Int): String? = when (n) { 0 -> null; 1 -> "mono"; 2 -> "stereo"; 6 -> "5.1"; 8 -> "7.1"; else -> "$n ch" }

private fun codecName(mime: String?): String? = when {
    mime == null -> null
    mime.contains("eac3") || mime.contains("ec-3") -> "Dolby Digital Plus"
    mime.contains("ac3") || mime.contains("ac-3") -> "Dolby Digital"
    mime.contains("true-hd") -> "Dolby TrueHD"
    mime.contains("dts") -> "DTS"
    mime.contains("mp4a") -> "AAC"
    mime.contains("mpeg") -> "MP3"
    mime.contains("opus") -> "Opus"
    mime.contains("flac") -> "FLAC"
    else -> null
}

/* ================================================================== */
/*  ExoPlayer (Media3) with FFmpeg audio decoders                      */
/* ================================================================== */
@OptIn(UnstableApi::class)
class ExoEngine(ctx: Context, private val view: PlayerView, private val l: EngineListener, userAgent: String, subScale: Float = 1f, subBg: String = "shadow", passthrough: Boolean = false, private val sound: Int = 0) : Engine {
    override val name = "ExoPlayer"
    private val player: ExoPlayer
    private var soundFx: Any? = null

    init {
        // EXTENSION_RENDERER_MODE_ON: use the device's own decoders, fall back to FFmpeg for
        // Dolby (AC-3 / E-AC-3), DTS and TrueHD audio when the device can't decode them
        // Dolby / DTS passthrough (Settings): on = the sound goes untouched to a soundbar or receiver that says it can
        // decode it; off = always decoded here, so TV speakers get sound too
        val renderers = object : DefaultRenderersFactory(ctx) {
            override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioOutputPlaybackParams: Boolean): AudioSink? =
                if (passthrough) super.buildAudioSink(context, enableFloatOutput, enableAudioOutputPlaybackParams)
                else @Suppress("DEPRECATION") DefaultAudioSink.Builder()
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
                    .build()
        }
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true)
        val extractors = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setTsExtractorFlags(DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS)
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(userAgent)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(30_000)
        player = ExoPlayer.Builder(ctx, renderers)
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(ctx, http), extractors))
            .build()
        player.setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
            true
        )
        player.setHandleAudioBecomingNoisy(true)   // headphones unplugged: pause
        // even sound between channels (Settings → Features), on the player's own audio session
        if (sound > 0 && !passthrough) soundFx = Sound.attach(player.audioSessionId, sound)
        view.useController = false
        view.player = player
        // subtitle look: size and background from Settings
        view.subtitleView?.let { sv ->
            val bg = if (subBg == "box") 0xC8000000.toInt() else android.graphics.Color.TRANSPARENT
            val edge = when (subBg) { "none" -> androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_OUTLINE; "box" -> androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_NONE; else -> androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW }
            sv.setStyle(androidx.media3.ui.CaptionStyleCompat(android.graphics.Color.WHITE, bg, android.graphics.Color.TRANSPARENT, edge, android.graphics.Color.BLACK, null))
            sv.setFractionalTextSize(androidx.media3.ui.SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * subScale)
        }
        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (sound > 0 && !passthrough) { Sound.release(soundFx); soundFx = Sound.attach(audioSessionId, sound) }
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) l.onEnded()
                notifyState()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) = notifyState()

            override fun onPlayerError(error: PlaybackException) {
                // 3xxx = container can't be parsed, 4xxx = decoder problems -> worth trying the VLC engine
                val decode = error.errorCode in 3000..4999
                l.onError("${error.errorCodeName}: ${error.message ?: ""}", decode)
            }

            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                if (forced > 0f) view.post { applyShape() }   // the view sets the stream's own shape first; put ours back
            }

            override fun onTracksChanged(tracks: Tracks) {
                // a subtitle just added: show it
                wantSub?.let { want -> subtitleTracks().firstOrNull { t -> t.label.startsWith(want) }?.let { t -> wantSub = null; selectSubtitle(t) } }
                l.onTracksChanged()
                // the file loaded but nothing in it can be decoded (e.g. a rare audio codec): let VLC try
                val audio = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
                val video = tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
                if ((audio.isNotEmpty() && audio.none { it.isSupported }) || (video.isNotEmpty() && video.none { it.isSupported })) {
                    l.onError("This file's ${if (video.isNotEmpty() && video.none { it.isSupported }) "video" else "audio"} format isn't supported by ExoPlayer", true)
                }
            }
        })
    }

    private fun notifyState() {
        val s = player.playbackState
        l.onState(s == Player.STATE_BUFFERING, player.isPlaying)
    }

    private var curUrl = ""
    private var curExt = ""
    private val extraSubs = mutableListOf<MediaItem.SubtitleConfiguration>()
    private var wantSub: String? = null
    private fun item(): MediaItem {
        val b = MediaItem.Builder().setUri(curUrl)
        if (curExt == "m3u8") b.setMimeType(MimeTypes.APPLICATION_M3U8)
        if (extraSubs.isNotEmpty()) b.setSubtitleConfigurations(extraSubs.toList())
        return b.build()
    }
    override fun load(url: String, ext: String, startMs: Long) {
        if (url != curUrl) { extraSubs.clear(); wantSub = null }
        curUrl = url; curExt = ext
        if (startMs > 0) player.setMediaItem(item(), startMs) else player.setMediaItem(item())
        player.prepare()
        player.playWhenReady = true
    }
    override fun addSubtitle(file: java.io.File, lang: String, label: String) {
        if (curUrl.isEmpty()) return
        val mime = when (file.extension.lowercase()) { "vtt" -> MimeTypes.TEXT_VTT; "ass", "ssa" -> MimeTypes.TEXT_SSA; else -> MimeTypes.APPLICATION_SUBRIP }
        extraSubs.removeAll { it.label == label }
        extraSubs += MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(file)).setMimeType(mime).setLanguage(lang.ifEmpty { null }).setLabel(label)
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build()
        wantSub = label
        // ExoPlayer adds a subtitle file by loading the video again, from where it was
        val pos = player.currentPosition; val playing = player.playWhenReady
        player.setMediaItem(item(), pos)
        player.prepare()
        player.playWhenReady = playing
    }

    override fun play() = player.play()
    override fun pause() = player.pause()
    override val isPlaying get() = player.isPlaying
    override val position get() = player.currentPosition
    override val duration: Long
        get() = if (player.isCurrentMediaItemLive || player.duration == C.TIME_UNSET) -1 else player.duration

    override fun seekTo(ms: Long) = player.seekTo(ms.coerceAtLeast(0))
    override val aspect: Float
        get() = player.videoSize.let { if (it.width > 0 && it.height > 0) it.width * it.pixelWidthHeightRatio / it.height else 0f }
    override fun setSpeed(f: Float) = player.setPlaybackSpeed(f)
    override fun setVolume(v: Float) { player.volume = v.coerceIn(0f, 1f) }
    override val frameRate: Float get() = player.videoFormat?.frameRate?.takeIf { it > 0f } ?: 0f
    override val shownFrames: Int get() = player.videoDecoderCounters?.renderedOutputBufferCount ?: -1
    override fun stop() { player.stop(); player.clearMediaItems() }
    override fun info(): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        try {
            player.videoFormat?.let { f ->
                out += "Picture" to buildString {
                    append("${f.width}×${f.height}"); if (f.frameRate > 0) append(" · ${"%.0f".format(f.frameRate)} fps")
                }
                out += "Video" to (videoCodec(f.sampleMimeType) + (f.codecs?.let { " ($it)" } ?: ""))
                if (f.bitrate > 0) out += "Video bitrate" to "${f.bitrate / 1000} kbit/s"
            }
            player.audioFormat?.let { f ->
                out += "Sound" to listOfNotNull(codecName(f.sampleMimeType) ?: f.sampleMimeType, channelsName(f.channelCount), if (f.sampleRate > 0) "${f.sampleRate / 1000} kHz" else null).joinToString(" · ")
            }
            out += "Buffered" to "${player.totalBufferedDuration / 1000} s"
            player.videoDecoderCounters?.let { if (it.droppedBufferCount > 0) out += "Dropped frames" to "${it.droppedBufferCount}" }
        } catch (_: Exception) {}
        return out
    }
    private var forced = 0f
    private val frame: androidx.media3.ui.AspectRatioFrameLayout? by lazy { findFrame(view) }
    private fun findFrame(v: View): androidx.media3.ui.AspectRatioFrameLayout? {
        if (v is androidx.media3.ui.AspectRatioFrameLayout) return v
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findFrame(v.getChildAt(i))?.let { return it }
        return null
    }
    private fun applyShape() {
        val f = frame ?: return
        if (forced > 0f) f.setAspectRatio(forced)
        else player.videoSize.let { if (it.width > 0 && it.height > 0) f.setAspectRatio(it.width * it.pixelWidthHeightRatio / it.height) }
    }
    override fun setScale(mode: Int) {
        forced = when (mode) { SCALE_169 -> 16f / 9f; SCALE_43 -> 4f / 3f; else -> 0f }
        view.resizeMode = when (mode) {
            SCALE_ZOOM -> androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            SCALE_STRETCH -> androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FILL
            else -> androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
        applyShape()
    }
    override fun preferLanguages(audio: String, sub: String) {
        val code = { s: String -> s.takeIf { it.length in 2..3 && it.all { c -> c.isLetter() } } ?: langCode(s) }
        val b = player.trackSelectionParameters.buildUpon()
        b.setPreferredAudioLanguage(code(audio))
        if (sub == "off" || sub.isEmpty()) b.setPreferredTextLanguage(null) else b.setPreferredTextLanguage(code(sub))
        player.trackSelectionParameters = b.build()
    }

    private fun tracksOf(type: Int): List<Track> {
        val out = mutableListOf<Track>()
        for (g in player.currentTracks.groups) {
            if (g.type != type) continue
            for (i in 0 until g.length) {
                if (!g.isTrackSupported(i)) continue
                out += Track(Pair(g.mediaTrackGroup, i), label(g.getTrackFormat(i), out.size, type), g.isTrackSelected(i), g.getTrackFormat(i).language ?: "")
            }
        }
        return out
    }

    private fun label(f: Format, n: Int, type: Int): String {
        val parts = mutableListOf<String>()
        f.label?.let { parts += it }
        languageName(f.language)?.let { if (parts.none { p -> p.contains(it, true) }) parts += it }
        if (type == C.TRACK_TYPE_AUDIO) {
            codecName(f.sampleMimeType)?.let { parts += it }
            if (f.channelCount > 2) parts += if (f.channelCount == 6) "5.1" else if (f.channelCount == 8) "7.1" else "${f.channelCount} ch"
        }
        return parts.distinct().joinToString(" · ").ifEmpty { "Track" + " ${n + 1}" }
    }

    override fun audioTracks() = tracksOf(C.TRACK_TYPE_AUDIO)
    override fun subtitleTracks() = tracksOf(C.TRACK_TYPE_TEXT)

    @Suppress("UNCHECKED_CAST")
    override fun selectAudio(t: Track) {
        val (g, i) = t.id as Pair<TrackGroup, Int>
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setOverrideForType(TrackSelectionOverride(g, i)).build()
    }

    @Suppress("UNCHECKED_CAST")
    override fun selectSubtitle(t: Track?) {
        val p = player.trackSelectionParameters.buildUpon()
        if (t == null) {
            p.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else {
            val (g, i) = t.id as Pair<TrackGroup, Int>
            p.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).setOverrideForType(TrackSelectionOverride(g, i))
        }
        player.trackSelectionParameters = p.build()
    }

    override fun release() {
        Sound.release(soundFx); soundFx = null
        view.player = null
        player.release()
    }
}

/* ================================================================== */
/*  VLC engine (libVLC) — plays AVI, WMV, FLV and anything else        */
/* ================================================================== */
class VlcEngine(ctx: Context, private val layout: VLCVideoLayout, private val l: EngineListener, subScale: Float = 1f, subBg: String = "shadow", passthrough: Boolean = false, sound: Int = 0) : Engine {
    override val name = "VLC"
    private val main = Handler(Looper.getMainLooper())
    private val vlc = LibVLC(ctx, arrayListOf("--network-caching=2000", "--http-reconnect", "--audio-time-stretch",
        "--sub-text-scale=${(subScale * 100).toInt()}") + (if (passthrough) listOf("--spdif") else Sound.vlcOptions(sound)) + when (subBg) {
            "box" -> listOf("--freetype-background-opacity=200", "--freetype-background-color=0")
            "none" -> listOf("--freetype-outline-thickness=2")
            else -> listOf("--freetype-shadow-opacity=200")
        })
    private val mp = MediaPlayer(vlc)
    private var buffering = true
    private var length = -1L
    private var released = false

    private var syncA = 0L
    private var syncS = 0L
    override val canSync get() = true
    override fun setSync(audioMs: Long, subMs: Long) {
        syncA = audioMs; syncS = subMs
        try { mp.setAudioDelay(audioMs * 1000); mp.setSpuDelay(subMs * 1000) } catch (_: Exception) {}
    }
    override fun info(): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        try {
            mp.currentVideoTrack?.let { v ->
                out += "Picture" to buildString {
                    append("${v.width}×${v.height}"); if (v.frameRateNum > 0 && v.frameRateDen > 0) append(" · ${"%.0f".format(v.frameRateNum.toDouble() / v.frameRateDen)} fps")
                }
                out += "Video" to (v.codec ?: "?")
                if (v.bitrate > 0) out += "Video bitrate" to "${v.bitrate / 1000} kbit/s"
            }
            val m = mp.media
            if (m != null) {
                try {
                    val aid = mp.audioTrack
                    for (i in 0 until m.trackCount) {
                        val t = m.getTrack(i)
                        if (t is org.videolan.libvlc.interfaces.IMedia.AudioTrack && t.id == aid)
                            out += "Sound" to listOfNotNull(t.codec, channelsName(t.channels), if (t.rate > 0) "${t.rate / 1000} kHz" else null).joinToString(" · ")
                    }
                } finally { m.release() }
            }
        } catch (_: Throwable) {}
        return out
    }

    private var detached = false
    override fun setBackground(on: Boolean) {
        try {
            if (on && !detached) { mp.detachViews(); mp.setVideoTrackEnabled(false); detached = true }
            else if (!on && detached) { mp.attachViews(layout, null, true, false); mp.setVideoTrackEnabled(true); detached = false }
        } catch (_: Exception) {}
    }

    init {
        mp.attachViews(layout, null, true, false)
        mp.setEventListener(object : MediaPlayer.EventListener {
            override fun onEvent(e: MediaPlayer.Event) {
                main.post { if (!released) handle(e) }
            }
        })
    }

    private fun handle(e: MediaPlayer.Event) {
        when (e.type) {
            MediaPlayer.Event.Opening -> { buffering = true; l.onState(true, false) }
            MediaPlayer.Event.Buffering -> { buffering = e.buffering < 100f; l.onState(buffering, mp.isPlaying) }
            MediaPlayer.Event.Playing -> { buffering = false; if (syncA != 0L || syncS != 0L) setSync(syncA, syncS); l.onState(false, true) }
            MediaPlayer.Event.Paused, MediaPlayer.Event.Stopped -> l.onState(false, false)
            MediaPlayer.Event.LengthChanged -> length = e.lengthChanged
            MediaPlayer.Event.EndReached -> l.onEnded()
            MediaPlayer.Event.EncounteredError -> l.onError("VLC couldn't play this stream", false)
            MediaPlayer.Event.ESAdded, MediaPlayer.Event.ESDeleted, MediaPlayer.Event.ESSelected -> l.onTracksChanged()
        }
    }

    override fun load(url: String, ext: String, startMs: Long) {
        length = -1
        val m = Media(vlc, Uri.parse(url))
        m.setHWDecoderEnabled(true, false)
        m.addOption(":network-caching=2000")
        if (startMs > 0) m.addOption(":start-time=${startMs / 1000.0}")
        mp.setMedia(m)
        m.release()
        mp.play()
    }

    override fun play() { mp.play() }
    override fun pause() { mp.pause() }
    override fun addSubtitle(file: java.io.File, lang: String, label: String) {
        try { mp.addSlave(org.videolan.libvlc.interfaces.IMedia.Slave.Type.Subtitle, Uri.fromFile(file), true) } catch (_: Throwable) {}
    }
    override val isPlaying get() = mp.isPlaying
    override val position get() = mp.getTime()
    override val duration: Long
        get() {
            val d = if (length > 0) length else mp.getLength()
            return if (d > 0) d else -1
        }

    override fun seekTo(ms: Long) { mp.setTime(ms.coerceAtLeast(0)) }

    override fun audioTracks(): List<Track> {
        val cur = mp.getAudioTrack()
        return (mp.getAudioTracks() ?: emptyArray()).filter { it.id >= 0 }
            .mapIndexed { i, t -> Track(t.id, t.name?.takeIf { it.isNotBlank() } ?: ("Track" + " ${i + 1}"), t.id == cur, t.name ?: "") }
    }

    override fun subtitleTracks(): List<Track> {
        val cur = mp.getSpuTrack()
        return (mp.getSpuTracks() ?: emptyArray()).filter { it.id >= 0 }
            .mapIndexed { i, t -> Track(t.id, t.name?.takeIf { it.isNotBlank() } ?: ("Subtitle" + " ${i + 1}"), t.id == cur, t.name ?: "") }
    }

    override fun selectAudio(t: Track) { mp.setAudioTrack(t.id as Int) }
    override fun setSpeed(f: Float) { mp.rate = f }
    override fun setVolume(v: Float) { mp.volume = (v.coerceIn(0f, 1f) * 100).toInt() }
    override val frameRate: Float get() = try { mp.currentVideoTrack?.let { if (it.frameRateDen > 0) it.frameRateNum.toFloat() / it.frameRateDen else 0f } ?: 0f } catch (_: Throwable) { 0f }
    override fun stop() { try { mp.stop() } catch (_: Exception) {} }
    override fun setScale(mode: Int) {
        mp.videoScale = when (mode) {
            SCALE_ZOOM -> MediaPlayer.ScaleType.SURFACE_FIT_SCREEN
            SCALE_STRETCH -> MediaPlayer.ScaleType.SURFACE_FILL
            SCALE_169 -> MediaPlayer.ScaleType.SURFACE_16_9
            SCALE_43 -> MediaPlayer.ScaleType.SURFACE_4_3
            else -> MediaPlayer.ScaleType.SURFACE_BEST_FIT
        }
    }
    override fun selectSubtitle(t: Track?) { mp.setSpuTrack(if (t == null) -1 else t.id as Int) }

    override fun release() {
        released = true
        main.removeCallbacksAndMessages(null)
        try { mp.setEventListener(null) } catch (_: Exception) {}
        try { mp.stop() } catch (_: Exception) {}
        try { mp.detachViews() } catch (_: Exception) {}
        mp.release()
        vlc.release()
        layout.visibility = View.GONE
    }
}

/** "Swedish" / "svenska" / "sv" -> "sv" (best effort) */
fun langCode(s: String): String? {
    val t = s.trim().lowercase()
    if (t.isEmpty() || t == "off") return null
    if (t.length in 2..3 && t.all { it.isLetter() }) return t
    for (l in Locale.getAvailableLocales()) {
        if (l.language.isEmpty()) continue
        if (t.contains(l.getDisplayLanguage(Locale.ENGLISH).lowercase()) || t.contains(l.getDisplayLanguage(l).lowercase())) return l.language
    }
    return null
}

/** Does a track (code or label) match a remembered language? */
fun langMatches(track: Track, pref: String): Boolean {
    if (pref.isEmpty() || pref == "off") return false
    val want = langCode(pref) ?: return track.label.contains(pref, true)
    val have = (track.lang.takeIf { it.length in 2..3 }?.let { Locale(it).language }) ?: langCode(track.label) ?: return false
    if (have.equals(want, true)) return true
    return try { Locale(have).isO3Language.equals(Locale(want).isO3Language, true) } catch (_: Exception) { false }
}
