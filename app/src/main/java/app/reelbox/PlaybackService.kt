package app.reelbox

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.media.app.NotificationCompat.MediaStyle

/**
 * "Sound with the screen off" (Settings, off unless you turn it on): while the player plays, this keeps StreamMe
 * running with a media notification, so the sound goes on when the screen is off or you use another app.
 * It also gives lock-screen controls and lets headphone buttons play, pause and skip.
 */
class PlaybackService : Service() {

    /** what the player screen lets the notification and headphone buttons do */
    interface Controls {
        val isPlaying: Boolean
        val title: String
        val sub: String
        val canSkip: Boolean
        fun play()
        fun pause()
        fun next()
        fun prev()
        fun stopAll()
    }

    companion object {
        private const val CHANNEL = "playback"
        private const val NOTE_ID = 4801
        private const val ACT_PLAY = "app.reelbox.play"
        private const val ACT_PAUSE = "app.reelbox.pause"
        private const val ACT_NEXT = "app.reelbox.next"
        private const val ACT_PREV = "app.reelbox.prev"
        private const val ACT_STOP = "app.reelbox.stop"
        private const val ACT_UPDATE = "app.reelbox.update"
        @Volatile var controls: Controls? = null
        @Volatile private var running = false

        /** start (or refresh) the notification */
        fun update(c: Context, ctl: Controls) {
            controls = ctl
            try { ContextCompat.startForegroundService(c, Intent(c, PlaybackService::class.java).setAction(ACT_UPDATE)) } catch (e: Exception) { Diag.log(c, "sound with screen off: ${e.message}") }
        }

        fun stop(c: Context) {
            controls = null
            if (running) try { c.stopService(Intent(c, PlaybackService::class.java)) } catch (_: Exception) {}
        }
    }

    private var session: MediaSessionCompat? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
        L.init(this)
        session = MediaSessionCompat(this, "StreamMe").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() { controls?.play(); refresh() }
                override fun onPause() { controls?.pause(); refresh() }
                override fun onSkipToNext() { controls?.next(); refresh() }
                override fun onSkipToPrevious() { controls?.prev(); refresh() }
                override fun onStop() { controls?.stopAll() }
            })
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val ctl = controls
        when (intent?.action) {
            ACT_PLAY -> ctl?.play()
            ACT_PAUSE -> ctl?.pause()
            ACT_NEXT -> ctl?.next()
            ACT_PREV -> ctl?.prev()
            ACT_STOP -> { ctl?.stopAll(); stopSelfNow(); return START_NOT_STICKY }
        }
        if (ctl == null) { startForegroundNow(build(null)); stopSelfNow(); return START_NOT_STICKY }
        refresh()
        return START_NOT_STICKY
    }

    private fun refresh() {
        val ctl = controls ?: return
        val playing = ctl.isPlaying
        session?.setMetadata(MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, ctl.title)
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, ctl.sub)
            .build())
        var actions = PlaybackStateCompat.ACTION_PLAY or PlaybackStateCompat.ACTION_PAUSE or PlaybackStateCompat.ACTION_PLAY_PAUSE or PlaybackStateCompat.ACTION_STOP
        if (ctl.canSkip) actions = actions or PlaybackStateCompat.ACTION_SKIP_TO_NEXT or PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS
        session?.setPlaybackState(PlaybackStateCompat.Builder()
            .setActions(actions)
            .setState(if (playing) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED, PlaybackStateCompat.PLAYBACK_POSITION_UNKNOWN, 1f)
            .build())
        startForegroundNow(build(ctl))
    }

    private fun pi(action: String, code: Int): PendingIntent =
        PendingIntent.getService(this, code, Intent(this, PlaybackService::class.java).setAction(action), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun build(ctl: Controls?): Notification {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(NotificationManager::class.java)
            if (nm?.getNotificationChannel(CHANNEL) == null)
                nm?.createNotificationChannel(NotificationChannel(CHANNEL, L.t("Playing", "Spelas"), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
        }
        val open = PendingIntent.getActivity(this, 1, Intent(this, PlayerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val b = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_play)
            .setContentTitle(ctl?.title ?: "StreamMe")
            .setContentText(ctl?.sub ?: "")
            .setContentIntent(open)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setOngoing(ctl?.isPlaying == true)
            .setDeleteIntent(pi(ACT_STOP, 15))
        var compact = intArrayOf()
        if (ctl != null) {
            if (ctl.canSkip) b.addAction(R.drawable.ic_prev, L.t("Previous", "Föregående"), pi(ACT_PREV, 11))
            if (ctl.isPlaying) b.addAction(R.drawable.ic_pause, L.t("Pause", "Paus"), pi(ACT_PAUSE, 12))
            else b.addAction(R.drawable.ic_play, L.t("Play", "Spela"), pi(ACT_PLAY, 13))
            if (ctl.canSkip) b.addAction(R.drawable.ic_next, L.t("Next", "Nästa"), pi(ACT_NEXT, 14))
            b.addAction(R.drawable.ic_close, L.t("Stop", "Stoppa"), pi(ACT_STOP, 15))
            compact = if (ctl.canSkip) intArrayOf(0, 1, 2) else intArrayOf(0)
        }
        b.setStyle(MediaStyle().setMediaSession(session?.sessionToken).setShowActionsInCompactView(*compact))
        return b.build()
    }

    private fun startForegroundNow(n: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(NOTE_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            else startForeground(NOTE_ID, n)
        } catch (e: Exception) { Diag.log(this, "sound with screen off: ${e.message}") }
    }

    private fun stopSelfNow() {
        try { if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else @Suppress("DEPRECATION") stopForeground(true) } catch (_: Exception) {}
        stopSelf()
    }

    override fun onDestroy() {
        running = false
        session?.run { isActive = false; release() }
        session = null
        super.onDestroy()
    }
}
