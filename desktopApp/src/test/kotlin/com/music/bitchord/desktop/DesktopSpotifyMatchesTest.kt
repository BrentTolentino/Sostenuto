package com.music.bitchord.desktop

import com.music.bitchord.data.model.SPOTIFY_MISSING_PREFIX
import com.music.bitchord.data.model.SPOTIFY_PENDING_PREFIX
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.isMatchMissing
import com.music.bitchord.data.model.isMatchPending
import com.music.bitchord.data.spotify.SpotifyTrack
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopSpotifyMatchesTest {

    private val dir: Path = Files.createTempDirectory("spotify-match-cache-test")

    @AfterTest
    fun cleanup() {
        dir.toFile().deleteRecursively()
    }

    private fun track(id: String = "t1") = SpotifyTrack(
        id = id,
        title = "Song",
        artist = "Artist",
        album = "Album",
        durationMs = 180_000,
        imageUrl = "https://img.spotify.test/$id.jpg",
    )

    private fun song(videoId: String = "yt1", thumbnailUrl: String? = "https://img.yt.test/1.jpg") = Song(
        videoId = videoId,
        title = "Song",
        artist = "Artist",
        thumbnailUrl = thumbnailUrl,
    )

    private fun newCache(file: Path = dir.resolve("spotify-matches.json"), maxEntries: Int = 10) =
        DesktopSpotifyMatchCache(file = file, maxEntries = maxEntries, log = {})

    @Test
    fun rowsUseRememberedMatchMissingAndPendingStates() {
        val track = track()

        val matched = spotifyRowFor(track, SpotifyCachedMatch(song = song()))
        assertEquals("yt1", matched.videoId)

        val matchedWithoutArt = spotifyRowFor(track, SpotifyCachedMatch(song = song(thumbnailUrl = null)))
        assertEquals(track.imageUrl, matchedWithoutArt.thumbnailUrl)

        val matchedWithOwnArt = spotifyRowFor(track, SpotifyCachedMatch(song = song(thumbnailUrl = "https://yt")))
        assertEquals("https://yt", matchedWithOwnArt.thumbnailUrl)

        val missing = spotifyRowFor(track, SpotifyCachedMatch(missing = true))
        assertTrue(missing.isMatchMissing)
        assertEquals(SPOTIFY_MISSING_PREFIX + track.id, missing.videoId)

        val pending = spotifyRowFor(track, null)
        assertTrue(pending.isMatchPending)
        assertEquals(SPOTIFY_PENDING_PREFIX + track.id, pending.videoId)
    }

    @Test
    fun rowsForOnlyUsesRememberedResults() {
        val first = track("a")
        val second = track("b")
        val lookup = mapOf("a" to SpotifyCachedMatch(song = song("yt-a")))

        val rows = spotifyRowsFor(listOf(first, second)) { lookup[it] }

        assertEquals("yt-a", rows[0].videoId)
        assertTrue(rows[1].isMatchPending)
    }

    @Test
    fun cacheSurvivesAFreshInstanceWithMatchesAndMisses() {
        val file = dir.resolve("cache.json")
        val first = newCache(file)
        first.ensureLoaded()
        first.putMatch("t1", song("yt1"))
        first.putMissing("t2")
        first.flush()

        val second = newCache(file)
        second.ensureLoaded()
        val match = assertNotNull(second.get("t1"))
        assertEquals("yt1", match.song?.videoId)
        assertFalse(match.missing)
        assertTrue(second.get("t2")?.missing == true)
        assertNull(second.get("unknown"))
    }

    @Test
    fun failedSearchesAreNotStoredAsMissing() {
        val file = dir.resolve("cache.json")
        val cache = newCache(file)
        cache.ensureLoaded()
        cache.flush()

        assertNull(cache.get("failed"))
        val reloaded = newCache(file)
        reloaded.ensureLoaded()
        assertNull(reloaded.get("failed"))
    }

    @Test
    fun cacheIsBoundedAndDropsTheOldestEntry() {
        val file = dir.resolve("bounded.json")
        val cache = newCache(file, maxEntries = 2)
        cache.ensureLoaded()
        cache.putMatch("a", song("yt-a"))
        cache.putMissing("b")
        cache.putMatch("c", song("yt-c"))

        assertEquals(2, cache.size())
        assertNull(cache.get("a"))
        assertNotNull(cache.get("b"))
        assertNotNull(cache.get("c"))
        cache.flush()

        val reloaded = newCache(file, maxEntries = 2)
        reloaded.ensureLoaded()
        assertEquals(2, reloaded.size())
        assertNull(reloaded.get("a"))
        assertNotNull(reloaded.get("c"))
    }

    @Test
    fun blankTrackIdsAreIgnored() {
        val cache = newCache(dir.resolve("blank.json"))
        cache.putMatch(" ", song())
        cache.putMissing("")
        assertEquals(0, cache.size())
    }

    @Test
    fun corruptCacheStartsEmptyAndCanBeRewritten() {
        val file = dir.resolve("corrupt.json")
        Files.writeString(file, "{not valid json")
        val logs = mutableListOf<String>()
        val cache = DesktopSpotifyMatchCache(file = file, log = logs::add)
        cache.ensureLoaded()
        assertNull(cache.get("t1"))
        assertTrue(logs.isNotEmpty())

        cache.putMatch("t1", song("yt1"))
        cache.flush()

        val reloaded = newCache(file)
        reloaded.ensureLoaded()
        assertEquals("yt1", reloaded.get("t1")?.song?.videoId)
    }
}
