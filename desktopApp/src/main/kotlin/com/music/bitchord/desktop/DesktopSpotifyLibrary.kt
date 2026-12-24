package com.music.bitchord.desktop

import com.music.bitchord.data.isYoutubeRateLimited
import com.music.bitchord.data.model.SPOTIFY_PENDING_PREFIX
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.isMatchPending
import com.music.bitchord.data.spotify.SPOTIFY_PAGE_PREFIX
import com.music.bitchord.data.spotify.SpotifyImporter
import com.music.bitchord.data.spotify.SpotifyLibrary
import com.music.bitchord.data.spotify.SpotifyPlaylist
import com.music.bitchord.data.spotify.SpotifyTrack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/** The Library row that opens the Spotify account's playlists; the phone's browse id. */
internal const val SPOTIFY_LIBRARY_ID = "app:spotify"

/** The Library grid's title for those playlists, which is also how the grid is told apart. */
internal const val SPOTIFY_SHELF = "Spotify"

/** Matches looked up at once; paired with the shared pacing so searches stay gentle. */
private const val MATCH_PARALLELISM = 2

/** A card on the Spotify grid, opening a [DesktopCollection] of its tracks. */
internal fun SpotifyPlaylist.toShelfItem() = ShelfItem(
    title = name,
    subtitle = owner ?: SPOTIFY_SHELF,
    thumbnailUrl = imageUrl,
    videoId = null,
    browseId = SPOTIFY_PAGE_PREFIX + id,
)

/** A row for a Spotify track whose YouTube Music version has not been found yet. */
internal fun SpotifyTrack.asPendingSong() = Song(
    videoId = SPOTIFY_PENDING_PREFIX + id,
    title = title,
    artist = artist,
    thumbnailUrl = imageUrl,
    durationText = durationMs.takeIf { it > 0 }?.let { ms -> "%d:%02d".format(ms / 60000, ms / 1000 % 60) },
    albumName = album,
)

/**
 * Fills a Spotify playlist page the way the phone's `MainViewModel` does: Spotify's tracks as each
 * page of them arrives, remembered matches or misses straight from the cache, then only the still
 * unmatched rows searched with spacing between requests. A failed search stays pending for retry;
 * only a successful search with no result marks a row missing. [update] applies a change to the
 * page if it is still the one open.
 */
internal suspend fun loadSpotifyPlaylist(
    playlistId: String,
    update: ((DesktopCollection) -> DesktopCollection) -> Unit,
    cache: DesktopSpotifyMatchCache = desktopSpotifyMatchCache,
) = coroutineScope {
    launch {
        // The library card only had a thumbnail.
        runCatching { SpotifyLibrary.cover(playlistId) }.getOrNull()
            ?.let { cover -> update { it.copy(thumbnailUrl = cover) } }
    }
    withContext(Dispatchers.IO) { cache.ensureLoaded() }
    val tracks = SpotifyLibrary.tracks(playlistId) { soFar ->
        update { it.copy(songs = spotifyRowsFor(soFar, cache::get), loading = false) }
    }
    check(tracks.isNotEmpty()) { "This Spotify playlist has no tracks." }
    val rows = spotifyRowsFor(tracks, cache::get)
    update { it.copy(songs = rows, loading = false) }

    val pendingById = LinkedHashMap<String, MutableList<Int>>()
    tracks.forEachIndexed { index, track ->
        if (rows[index].isMatchPending) {
            val key = track.id.ifBlank { "index:$index" }
            pendingById.getOrPut(key) { mutableListOf() } += index
        }
    }
    if (pendingById.isEmpty()) return@coroutineScope

    fun applyRow(indices: List<Int>, track: SpotifyTrack, row: Song) {
        val pendingVideoId = SPOTIFY_PENDING_PREFIX + track.id
        update { page ->
            var changed: MutableList<Song>? = null
            for (index in indices) {
                val current = page.songs.getOrNull(index) ?: continue
                if (!current.isMatchPending || current.videoId != pendingVideoId) continue
                if (changed == null) changed = page.songs.toMutableList()
                changed[index] = row
            }
            if (changed == null) page else page.copy(songs = changed)
        }
    }

    val gate = Semaphore(MATCH_PARALLELISM)
    val paused = AtomicBoolean(false)
    try {
        coroutineScope {
            for ((_, indices) in pendingById) {
                val track = tracks[indices.first()]
                launch {
                    gate.withPermit {
                        if (paused.get()) return@withPermit
                        val result = try {
                            SpotifyImporter.matchTrack(track)
                        } catch (cancel: CancellationException) {
                            throw cancel
                        } catch (failure: Exception) {
                            Result.failure(failure)
                        }
                        val failure = result.exceptionOrNull()
                        if (failure != null) {
                            val detail = failure.message?.take(160).orEmpty()
                            DesktopTrackLog.log("spotify: matching '${track.title}' failed: $detail")
                            if (isYoutubeRateLimited(failure)) paused.set(true)
                            return@withPermit
                        }
                        val match = result.getOrNull()
                        if (match != null) {
                            if (track.id.isNotBlank()) {
                                withContext(Dispatchers.IO) { cache.putMatch(track.id, match) }
                            }
                            applyRow(indices, track, spotifyRowFor(track, SpotifyCachedMatch(song = match)))
                        } else {
                            if (track.id.isNotBlank()) {
                                withContext(Dispatchers.IO) { cache.putMissing(track.id) }
                            }
                            applyRow(indices, track, spotifyRowFor(track, SpotifyCachedMatch(missing = true)))
                        }
                    }
                }
            }
        }
    } finally {
        withContext(NonCancellable + Dispatchers.IO) { cache.flush() }
    }
}
