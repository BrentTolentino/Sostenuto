package com.music.bitchord.desktop

import com.music.bitchord.data.model.Song
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DesktopLocalAlbumSortTest {

    private fun song(
        title: String,
        artist: String = "Artist",
        album: String? = null,
        track: Int? = null,
        disc: Int? = null,
        year: Int? = null,
        rate: Int? = null,
        bits: Int? = null,
    ) = Song(
        videoId = "local:/music/$title.flac",
        title = title,
        artist = artist,
        thumbnailUrl = null,
        sourceQuality = "FLAC",
        localSampleRateHz = rate,
        localBitsPerSample = bits,
    ).copy(
        albumName = album,
        trackNumber = localTrackNumber(track, disc),
        localDiscNumber = disc,
        localYear = year,
        localPath = "/music/$title.flac",
    )

    @Test
    fun missingDiscTagCountsAsDiscOne() {
        assertNull(localTrackNumber(null, null))
        assertEquals(1003, localTrackNumber(3, null))
        assertEquals(1003, localTrackNumber(3, 1))
        assertEquals(2003, localTrackNumber(3, 2))
    }

    @Test
    fun mixedDiscTagsDoNotScatterAnAlbumInTheSongsTab() {
        val disc1Track1 = song("D1T1", album = "Record", track = 1, disc = 1)
        val untaggedDiscTrack2 = song("D1T2", album = "Record", track = 2, disc = null)
        val disc2Track1 = song("D2T1", album = "Record", track = 1, disc = 2)

        val sorted = listOf(disc2Track1, untaggedDiscTrack2, disc1Track1)
            .sortedForDesktopLibrary(DesktopLibrarySort.ALBUM_ASC)
        assertEquals(listOf("D1T1", "D1T2", "D2T1"), sorted.map(Song::title))
    }

    @Test
    fun albumSortOrdersAlbumsAlphabeticallyThenEachAlbumsTracks() {
        val z2 = song("Zebra 2", album = "Zebra", track = 2)
        val z1 = song("Zebra 1", album = "Zebra", track = 1)
        val a2 = song("alpha 2", album = "alpha", track = 2)
        val a1 = song("alpha 1", album = "alpha", track = 1)
        val loose = song("Loose")

        val sorted = listOf(loose, z2, a2, a1, z1)
            .sortedForDesktopLibrary(DesktopLibrarySort.ALBUM_ASC)
        assertEquals(listOf("alpha 1", "alpha 2", "Zebra 1", "Zebra 2", "Loose"), sorted.map(Song::title))
    }

    @Test
    fun openedAlbumListsTracksInDiscAndTrackOrderWithUntaggedLast() {
        val d2t1 = song("D2T1", album = "Record", track = 1, disc = 2)
        val d1t2 = song("D1T2", album = "Record", track = 2, disc = 1)
        val d1t1 = song("D1T1", album = "Record", track = 1, disc = 1)
        val untaggedB = song("B-side", album = "Record")
        val untaggedA = song("A-side", album = "Record")

        val ordered = listOf(untaggedB, d2t1, untaggedA, d1t2, d1t1).inAlbumTrackOrder()
        assertEquals(listOf("D1T1", "D1T2", "D2T1", "A-side", "B-side"), ordered.map(Song::title))
    }

    @Test
    fun artistSortOrdersArtistsThenAlbumsByReleaseYearThenTracks() {
        val aLate2 = song("Late 2", artist = "Artist A", album = "Late", track = 2, year = 2010)
        val aLate1 = song("Late 1", artist = "Artist A", album = "Late", track = 1, year = 2010)
        val aEarly2 = song("Early 2", artist = "Artist A", album = "Early", track = 2, year = 1995)
        val aEarly1 = song("Early 1", artist = "Artist A", album = "Early", track = 1, year = 1995)
        val bOnly = song("B Only", artist = "Artist B", album = "Only", track = 1, year = 2000)

        val sorted = listOf(bOnly, aLate2, aEarly2, aLate1, aEarly1)
            .sortedForDesktopLibrary(DesktopLibrarySort.ARTIST_ASC)
        assertEquals(
            listOf("Early 1", "Early 2", "Late 1", "Late 2", "B Only"),
            sorted.map(Song::title),
        )
    }

    @Test
    fun yearlessAlbumsComeAfterDatedOnesAlphabetically() {
        val dated = song("Dated", artist = "Artist", album = "Middle", track = 1, year = 2004)
        val undatedZ = song("Undated Z", artist = "Artist", album = "Zulu", track = 1)
        val undatedA = song("Undated A", artist = "Artist", album = "Alpha", track = 1)

        val sorted = listOf(undatedZ, dated, undatedA)
            .sortedForDesktopLibrary(DesktopLibrarySort.ARTIST_ASC)
        assertEquals(listOf("Dated", "Undated A", "Undated Z"), sorted.map(Song::title))
    }

    @Test
    fun openedArtistListFollowsAlbumReleasesThenTrackNumbers() {
        val late2 = song("Late 2", artist = "Artist A", album = "Late", track = 2, year = 2010)
        val earlyDisc2 = song("Early D2T1", artist = "Artist A", album = "Early", track = 1, disc = 2, year = 1995)
        val earlyDisc1 = song("Early D1T2", artist = "Artist A", album = "Early", track = 2, disc = 1, year = 1995)
        val earlyDisc1Track1 = song("Early D1T1", artist = "Artist A", album = "Early", track = 1, disc = 1, year = 1995)
        val late1 = song("Late 1", artist = "Artist A", album = "Late", track = 1, year = 2010)
        val undated = song("Undated", artist = "Artist A", album = "After", track = 1)

        val ordered = listOf(late2, earlyDisc2, undated, late1, earlyDisc1, earlyDisc1Track1).inArtistAlbumOrder()
        assertEquals(
            listOf("Early D1T1", "Early D1T2", "Early D2T1", "Late 1", "Late 2", "Undated"),
            ordered.map(Song::title),
        )
    }

    @Test
    fun albumGroupsAreAlphabeticalWithUnknownLastWhileSampleRateKeepsQualityRanking() {
        val groups = mapOf(
            "Zebra" to listOf(song("z", album = "Zebra", rate = 192_000, bits = 24)),
            "alpha" to listOf(song("a", album = "alpha", rate = 44_100, bits = 16)),
            "Unknown Album" to listOf(song("u", rate = 96_000, bits = 24)),
        )
        assertEquals(
            listOf("alpha", "Zebra", "Unknown Album"),
            sortAlbumGroups(groups, DesktopLibrarySort.ALBUM_ASC).map { it.key },
        )
        assertEquals(
            listOf("alpha", "Zebra", "Unknown Album"),
            sortAlbumGroups(groups, DesktopLibrarySort.TITLE_ASC).map { it.key },
        )
        assertEquals(
            listOf("Zebra", "Unknown Album", "alpha"),
            sortAlbumGroups(groups, DesktopLibrarySort.SAMPLE_RATE_DESC).map { it.key },
        )
        assertEquals(
            listOf("alpha", "Unknown Album", "Zebra"),
            sortAlbumGroups(groups, DesktopLibrarySort.SAMPLE_RATE_ASC).map { it.key },
        )
    }
}
