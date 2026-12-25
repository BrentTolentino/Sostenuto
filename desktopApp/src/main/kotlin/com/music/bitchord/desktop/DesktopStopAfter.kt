package com.music.bitchord.desktop

import com.music.bitchord.data.model.Song

/**
 * "Stop after this track": the queue row chosen as the stopping point, read against the live queue.
 *
 * A row is followed by its stable queue-entry key rather than its position, so reordering, history
 * trimming or removing an unrelated row does not move the stopping point to another song.
 */
internal object DesktopStopAfter {

    fun key(song: Song): String = DesktopQueue.orderKey(song)

    /** Where the chosen row stands when it is still at or ahead of [currentIndex]. */
    fun targetIndex(songs: List<Song>, currentIndex: Int, targetKey: String?): Int? {
        if (targetKey == null || currentIndex !in songs.indices) return null
        val at = songs.indexOfFirst { key(it) == targetKey }
        return at.takeIf { it >= currentIndex }
    }

    /** The chosen stopping track while it is still upcoming or playing, otherwise null. */
    fun target(songs: List<Song>, currentIndex: Int, targetKey: String?): Song? =
        targetIndex(songs, currentIndex, targetKey)?.let(songs::get)

    /** True while the track that just played is the chosen stopping point. */
    fun isStopTrack(songs: List<Song>, currentIndex: Int, targetKey: String?): Boolean =
        targetKey != null && songs.getOrNull(currentIndex)?.let(::key) == targetKey

    /**
     * The next track the audio engine may prepare ahead of [currentIndex], or null when none may be
     * prepared. Nothing is prepared while the stopping track plays: a prepared track would blend
     * into it or take its place at the end, carrying playback straight past the chosen point.
     * Repeat-one prepares nothing either, as it replays the same track rather than moving on.
     */
    fun nextToPrepare(
        songs: List<Song>,
        currentIndex: Int,
        currentVideoId: String?,
        repeatOne: Boolean,
        repeatAll: Boolean,
        targetKey: String?,
    ): Song? {
        if (repeatOne || isStopTrack(songs, currentIndex, targetKey)) return null
        if (currentVideoId == null || currentIndex !in songs.indices) return null
        val at = if (songs[currentIndex].videoId == currentVideoId) {
            currentIndex
        } else {
            songs.indexOfFirst { it.videoId == currentVideoId }
        }
        if (at < 0) return null
        return songs.getOrNull(at + 1) ?: if (repeatAll) songs.firstOrNull() else null
    }
}
