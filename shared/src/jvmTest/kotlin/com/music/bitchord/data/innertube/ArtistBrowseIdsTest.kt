package com.music.bitchord.data.innertube

import kotlin.test.Test
import kotlin.test.assertEquals

class ArtistBrowseIdsTest {
    @Test
    fun stripsLibraryPrefixFromArtistIds() {
        assertEquals("UCr_iyUANcn9OX_yy9piYoLw", canonicalArtistBrowseId("MPLAUCr_iyUANcn9OX_yy9piYoLw"))
    }

    @Test
    fun leavesOtherIdsUntouched() {
        listOf(
            "UCr_iyUANcn9OX_yy9piYoLw",
            "MPREb_album",
            "VLPLplaylist",
            "OLAK5uy_album",
            "MPEDvideo",
            "",
        ).forEach { id ->
            assertEquals(id, canonicalArtistBrowseId(id))
        }
    }
}
