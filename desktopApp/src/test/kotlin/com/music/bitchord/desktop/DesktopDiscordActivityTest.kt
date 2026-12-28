package com.music.bitchord.desktop

import com.music.bitchord.data.model.Song
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopDiscordActivityTest {

    private fun localSong(
        title: String = "Song Name",
        artist: String = "Artist Name",
        album: String? = "An Album",
    ) = Song(
        videoId = "local:/home/me/Music/Artist Name - Song Name.flac",
        title = title,
        artist = artist,
        thumbnailUrl = null,
        fromAutoplay = false,
        albumName = album,
    ).copy(localPath = "/home/me/Music/Artist Name - Song Name.flac")

    private fun activity(
        song: Song,
        title: String = song.title,
        quality: String? = "FLAC 44.1 kHz",
        art: String? = null,
        settings: DesktopDiscordActivitySettings = DesktopDiscordActivitySettings(),
    ) = DesktopDiscordRpc.desktopDiscordActivity(
        song = song,
        title = title,
        startMs = 1_000L,
        endMs = 61_000L,
        quality = quality,
        art = art,
        settings = settings,
    )

    private fun JsonObject.string(name: String): String = getValue(name).jsonPrimitive.content

    private fun JsonObject.buttons(): List<Pair<String, String>> =
        (this["buttons"] as? JsonArray).orEmpty().map { entry ->
            val button = entry.jsonObject
            button.string("label") to button.string("url")
        }

    @Test
    fun localFilesShareTheSameValidActivityFromEveryList() {
        val song = localSong()
        val fromSongs = activity(song)
        val fromAlbum = activity(song.copy())
        assertEquals(fromSongs, fromAlbum)
        assertEquals("Song Name", fromSongs.string("details"))
        assertEquals("Artist Name", fromSongs.string("state"))
        assertEquals(2, fromSongs.string("type").toInt())
        assertTrue(fromSongs["timestamps"] != null)

        val buttons = fromSongs.buttons()
        assertEquals(2, buttons.size)
        assertEquals("Listen on YouTube Music", buttons[0].first)
        assertTrue(buttons[0].second.startsWith("https://music.youtube.com/search?q="), buttons[0].second)
        assertEquals("Visit Sostenuto", buttons[1].first)
        assertTrue(buttons[1].second.startsWith("https://"), buttons[1].second)
    }

    @Test
    fun noLocalPathEverReachesDiscord() {
        val song = localSong()
        val json = Json.encodeToString(
            JsonObject.serializer(),
            activity(song, art = "local:/home/me/Music/cover.jpg"),
        )
        assertFalse("local:" in json, json)
        assertFalse("/home/me" in json, json)
        // A local artwork path is not a web link, so Discord would refuse it.
        assertNull(activity(song, quality = null, art = "local:/home/me/Music/cover.jpg")["assets"])
    }

    @Test
    fun webArtworkAndQualityGoIntoAssets() {
        val activity = activity(
            localSong(),
            quality = "FLAC 96 kHz · 24-bit",
            art = "https://example.com/cover.jpg",
        )
        val assets = activity.getValue("assets").jsonObject
        assertEquals("https://example.com/cover.jpg", assets.string("large_image"))
        assertEquals("FLAC 96 kHz · 24-bit", assets.string("large_text"))
    }

    @Test
    fun blankQualityAndNoArtworkOmitTheAssetsObject() {
        val activity = activity(localSong(), quality = "   ", art = null)
        assertNull(activity["assets"])
    }

    @Test
    fun discordLengthLimitsAreEnforced() {
        val oneChar = activity(localSong(title = "A", artist = "B"))
        assertEquals(2, oneChar.string("details").length)
        assertEquals(2, oneChar.string("state").length)

        val blank = activity(localSong(title = "  ", artist = ""))
        assertEquals("Unknown title", blank.string("details"))
        assertEquals("Unknown artist", blank.string("state"))

        val longTitle = "T".repeat(200)
        val longArtist = "A".repeat(200)
        val long = activity(localSong(title = longTitle, artist = longArtist))
        assertEquals(128, long.string("details").length)
        assertEquals(128, long.string("state").length)
        assertTrue(long.string("details").endsWith("…"))
        assertEquals(128, DesktopDiscordRpc.clampActivityText("Q".repeat(500), "x").length)
    }

    @Test
    fun buttonLabelsAreFilledClampedAndBlankOnesDropped() {
        val settings = DesktopDiscordActivitySettings(
            button1Text = "{song_name} — " + "very long suffix ".repeat(4),
            button2Text = "   ",
        )
        val buttons = activity(localSong(), settings = settings).buttons()
        assertEquals(2, buttons.size)
        assertTrue(buttons[0].first.startsWith("Song Name"), buttons[0].first)
        assertEquals(32, buttons[0].first.length)
        assertEquals("Visit Sostenuto", buttons[1].first)
        assertTrue(buttons.all { it.second.startsWith("https://") })
    }

    @Test
    fun aBlankResolvedLabelIsDroppedAndHiddenButtonsStayOut() {
        val blankAlbum = localSong(album = null)
        val buttons = activity(
            blankAlbum,
            settings = DesktopDiscordActivitySettings(
                button1Text = "{album_name}",
                button2Visible = false,
            ),
        ).buttons()
        assertTrue(buttons.isEmpty(), buttons.toString())

        val onlySecond = activity(
            localSong(),
            settings = DesktopDiscordActivitySettings(button1Visible = false, button2Text = "{artist_name} Radio"),
        ).buttons()
        assertEquals(listOf("Artist Name Radio" to DesktopIdentity.REPO_URL), onlySecond)
    }

    @Test
    fun activityTypeNameAndLeadLineFollowTheSettings() {
        val activity = activity(
            localSong(),
            settings = DesktopDiscordActivitySettings(
                activityType = "playing",
                activityName = "  Custom Label  ",
                useDetails = true,
            ),
        )
        assertEquals(0, activity.string("type").toInt())
        assertEquals("Custom Label", activity.string("name"))
        assertEquals(1, activity.string("status_display_type").toInt())

        val listening = activity(localSong())
        assertNull(listening["name"])
        assertEquals(2, listening.string("status_display_type").toInt())
    }
}
