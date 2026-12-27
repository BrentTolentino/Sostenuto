package com.music.bitchord.desktop

import com.music.bitchord.data.model.QueueTier
import com.music.bitchord.data.model.Song
import java.nio.charset.StandardCharsets
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class DesktopSongPersistenceTest {
    private val persistence = DesktopPersistence()

    private fun localSong() = Song(
        videoId = "local:/music/Artist - Song.flac",
        title = "Song",
        artist = "Artist",
        thumbnailUrl = null,
        queueTier = QueueTier.CONTEXT,
        localUri = "file:///music/Artist%20-%20Song.flac",
        localPath = "/music/Artist - Song.flac",
        localDateAddedSeconds = 1_700_000_000L,
        localDateModifiedSeconds = 1_700_000_100L,
        sourceQuality = "FLAC",
        sourceHiRes = true,
        localSampleRateHz = 96_000,
        localBitsPerSample = 24,
        localChannels = 2,
        localFormat = "FLAC",
        localFileSizeBytes = 12_345_678L,
    )

    @Test
    fun qualityFieldsSurviveASongRoundTrip() {
        val original = localSong()
        assertEquals(original, persistence.decodeSong(persistence.encodeSong(original)))
    }

    @Test
    fun oldEighteenFieldRowsStillDecodeWithSafeDefaults() {
        val line = listOf(
            "video-id",
            "Title",
            "Radiohead",
            "",
            "",
            "",
            "",
            "",
            "",
            "",
            "false",
            "false",
            "",
            "false",
            "",
            "",
            "FLAC",
            "",
        ).joinToString("|", transform = ::encode)

        val decoded = persistence.decodeSong(line)!!
        assertEquals("video-id", decoded.videoId)
        assertEquals("FLAC", decoded.sourceQuality)
        assertFalse(decoded.sourceHiRes)
        assertNull(decoded.localSampleRateHz)
        assertNull(decoded.localBitsPerSample)
        assertNull(decoded.localChannels)
        assertNull(decoded.localFormat)
        assertNull(decoded.localFileSizeBytes)
    }

    @Test
    fun playlistLinesUseTheSameSongFormatAndRoundTrip() {
        val original = DesktopPlaylist(
            id = "playlist-1",
            title = "Local Favourites",
            songs = listOf(localSong()),
        )
        val line = original.toPreferenceLine(persistence::encodeSong)
        assertEquals(original, persistence.decodePlaylist(line))
    }

    private fun encode(value: String): String =
        Base64.getUrlEncoder().withoutPadding()
            .encodeToString(value.toByteArray(StandardCharsets.UTF_8))
}
