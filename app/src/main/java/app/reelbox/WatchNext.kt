package app.reelbox

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import androidx.tvprovider.media.tv.TvContractCompat
import androidx.tvprovider.media.tv.WatchNextProgram

/**
 * StreamMe in the Android TV / Google TV home screen's "Continue watching" row: a film or episode you
 * stopped part of the way through, which opens straight where you left off. Finished ones are taken away.
 */
object WatchNext {
    private fun find(c: Context, key: String): Long? {
        try {
            c.contentResolver.query(TvContractCompat.WatchNextPrograms.CONTENT_URI, null, null, null, null)?.use { cur ->
                while (cur.moveToNext()) {
                    val p = WatchNextProgram.fromCursor(cur)
                    if (p.internalProviderId == key) return p.id
                }
            }
        } catch (_: Exception) {}
        return null
    }

    /** call off the main thread */
    fun update(c: Context, key: String, title: String, sub: String, poster: String, posMs: Long, durMs: Long, episode: Boolean) {
        try {
            val id = find(c, key)
            val done = durMs > 0 && posMs >= durMs * 0.95
            if (done || posMs < 60_000) {   // finished, or hardly started: not in the row
                if (id != null && done) c.contentResolver.delete(TvContractCompat.buildWatchNextProgramUri(id), null, null)
                return
            }
            val b = WatchNextProgram.Builder()
                .setType(if (episode) TvContractCompat.PreviewProgramColumns.TYPE_TV_EPISODE else TvContractCompat.PreviewProgramColumns.TYPE_MOVIE)
                .setWatchNextType(TvContractCompat.WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE)
                .setLastEngagementTimeUtcMillis(System.currentTimeMillis())
                .setTitle(title)
                .setDescription(sub)
                .setIntentUri(Uri.parse("streamme://play?key=" + Uri.encode(key)))
                .setInternalProviderId(key)
                .setLastPlaybackPositionMillis(posMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                .setDurationMillis(durMs.coerceIn(0, Int.MAX_VALUE.toLong()).toInt())
            if (poster.startsWith("http")) b.setPosterArtUri(Uri.parse(poster))
            if (episode && sub.isNotEmpty()) b.setEpisodeTitle(sub)
            val values = b.build().toContentValues()
            if (id != null) c.contentResolver.update(TvContractCompat.buildWatchNextProgramUri(id), values, null, null)
            else c.contentResolver.insert(TvContractCompat.WatchNextPrograms.CONTENT_URI, values)
        } catch (_: Exception) {}   // a TV without the home screen's provider: nothing to do
    }

    fun remove(c: Context, key: String) {
        try { find(c, key)?.let { c.contentResolver.delete(TvContractCompat.buildWatchNextProgramUri(it), null, null) } } catch (_: Exception) {}
    }

    @Suppress("unused") private fun uriOf(id: Long) = ContentUris.withAppendedId(TvContractCompat.WatchNextPrograms.CONTENT_URI, id)
}
