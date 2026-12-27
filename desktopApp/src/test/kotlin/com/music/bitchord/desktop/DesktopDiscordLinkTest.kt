package com.music.bitchord.desktop

import com.music.bitchord.data.model.Song
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DesktopDiscordLinkTest {

    private fun song(
        videoId: String,
        title: String = "Song",
        artist: String = "Artist",
    ) = Song(
        videoId = videoId,
        title = title,
        artist = artist,
        thumbnailUrl = null,
        fromAutoplay = false,
    )

    @Test
    fun onlineYouTubeSongsKeepTheirWatchLink() {
        assertEquals(
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ",
            DesktopDiscordRpc.discordWatchUrl(song("dQw4w9WgXcQ")),
        )
    }

    @Test
    fun localSongsGetAnEncodedYouTubeMusicSearchLink() {
        val url = DesktopDiscordRpc.discordWatchUrl(
            song(
                videoId = "local:/home/me/Music/Artist - Song.flac",
                title = "Song Name",
                artist = "Artist Name",
            ),
        )
        assertEquals("https://music.youtube.com/search?q=Song%20Name%20Artist%20Name", url)
    }

    @Test
    fun localSongsWithNoArtistSkipThePlaceholderAndEncodeAccents() {
        val url = DesktopDiscordRpc.discordWatchUrl(
            song(
                videoId = "local:/home/me/Music/Café.flac",
                title = "Café",
                artist = "On This Computer",
            ),
        )
        assertEquals("https://music.youtube.com/search?q=Caf%C3%A9", url)
    }

    @Test
    fun aLocalSongWithNoTitleHasNoLink() {
        assertNull(
            DesktopDiscordRpc.discordWatchUrl(
                song(videoId = "local:/home/me/Music/untitled.flac", title = "  ", artist = "Artist"),
            ),
        )
    }
}
