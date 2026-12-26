package com.music.bitchord.desktop

import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.EntityType
import com.music.bitchord.data.model.SearchHistoryEntity
import java.nio.charset.StandardCharsets
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals

class ArtistBrowseIdDesktopTest {

    @Test
    fun libraryArtistBrowseId_isClassifiedAsArtist() {
        assertEquals(BrowseType.ARTIST, browseTypeOf("MPLAUCr_iyUANcn9OX_yy9piYoLw"))
        assertEquals(BrowseType.ARTIST, browseTypeOf("UCr_iyUANcn9OX_yy9piYoLw"))
        assertEquals(BrowseType.ALBUM, browseTypeOf("MPREb_album"))
        assertEquals(BrowseType.PLAYLIST, browseTypeOf("VLPLplaylist"))
    }

    @Test
    fun legacySavedSong_normalisesArtistIdOnRead() {
        val line = playbackSongLine("MPLAUCr_iyUANcn9OX_yy9piYoLw")
        assertEquals("UCr_iyUANcn9OX_yy9piYoLw", DesktopPersistence().decodeSong(line)?.artistId)
    }

    @Test
    fun savedSongWithChannelId_staysUnchanged() {
        val line = playbackSongLine("UCr_iyUANcn9OX_yy9piYoLw")
        assertEquals("UCr_iyUANcn9OX_yy9piYoLw", DesktopPersistence().decodeSong(line)?.artistId)
    }

    @Test
    fun legacySearchHistoryArtist_isCanonicalised() {
        val artist = SearchHistoryEntity(
            id = "MPLAUCr_iyUANcn9OX_yy9piYoLw",
            title = "Radiohead",
            subtitle = "Artist",
            artworkUrl = null,
            entityType = EntityType.ARTIST,
        )
        assertEquals("UCr_iyUANcn9OX_yy9piYoLw", canonicalSearchHistoryEntity(artist).id)

        val album = artist.copy(id = "MPREb_album", entityType = EntityType.ALBUM)
        assertEquals("MPREb_album", canonicalSearchHistoryEntity(album).id)
    }

    private fun playbackSongLine(artistId: String): String =
        listOf(
            "video-id",
            "Title",
            "Radiohead",
            "",
            "",
            artistId,
            "",
            "",
            "",
            "",
        ).joinToString("|", transform = ::encode)

    private fun encode(value: String): String =
        Base64.getUrlEncoder().withoutPadding()
            .encodeToString(value.toByteArray(StandardCharsets.UTF_8))
}
