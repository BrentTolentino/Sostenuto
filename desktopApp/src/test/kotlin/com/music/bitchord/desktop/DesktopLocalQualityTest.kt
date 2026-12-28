package com.music.bitchord.desktop

import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.components.SourceQuality
import com.music.bitchord.ui.components.sourceQualityBadge
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopLocalQualityTest {

    private fun song(
        title: String,
        rate: Int? = null,
        bits: Int? = null,
        hiRes: Boolean = false,
        sourceQuality: String? = null,
        localFormat: String? = null,
        id: String = "local:$title",
    ) = Song(
        videoId = id,
        title = title,
        artist = "Artist",
        thumbnailUrl = null,
        sourceQuality = sourceQuality,
        sourceHiRes = hiRes,
        localSampleRateHz = rate,
        localBitsPerSample = bits,
        localFormat = localFormat,
    )

    @Test
    fun codecNamePrefersTheProbedStreamOverTheExtension() {
        assertEquals("ALAC", DesktopLocalQuality.codecName("alac", "m4a"))
        assertEquals("AAC", DesktopLocalQuality.codecName("aac", "m4a"))
        assertEquals("FLAC", DesktopLocalQuality.codecName("flac", ".flac"))
        assertEquals("WAV", DesktopLocalQuality.codecName("pcm_s24le", "wav"))
        assertEquals("AIFF", DesktopLocalQuality.codecName("pcm_s16be", "aiff"))
        assertEquals("MP3", DesktopLocalQuality.codecName("mp3float", "mp3"))
        assertEquals("OPUS", DesktopLocalQuality.codecName("opus", "opus"))
        assertEquals("OGG", DesktopLocalQuality.codecName("vorbis", "ogg"))
        assertEquals("WV", DesktopLocalQuality.codecName("wavpack", "wv"))
        assertEquals("DSD", DesktopLocalQuality.codecName("dsd_lsbf", "dsf"))
    }

    @Test
    fun codecNameFallsBackToTheExtensionWhenTheHeaderIsUnreadable() {
        assertEquals("AAC", DesktopLocalQuality.codecName(null, "m4a"))
        assertEquals("OPUS", DesktopLocalQuality.codecName(null, "webm"))
        assertEquals("AIFF", DesktopLocalQuality.codecName(null, "aif"))
        assertEquals("FLAC", DesktopLocalQuality.codecName(null, "FLAC"))
        assertEquals("", DesktopLocalQuality.codecName(null, ""))
    }

    @Test
    fun onlyLosslessCodecsCanBeLosslessOrHiRes() {
        listOf("FLAC", "ALAC", "WAV", "AIFF", "APE", "WV", "DSD").forEach { codec ->
            assertTrue(DesktopLocalQuality.isLossless(codec), codec)
        }
        listOf("MP3", "AAC", "OGG", "OPUS", "WMA", "", null).forEach { codec ->
            assertFalse(DesktopLocalQuality.isLossless(codec), codec.toString())
        }
        assertFalse(DesktopLocalQuality.isHiRes("AAC", 96_000, 24))
        assertFalse(DesktopLocalQuality.isHiRes("MP3", 48_000, 32))
    }

    @Test
    fun losslessIsHiResPastCdDepthOrRate() {
        assertFalse(DesktopLocalQuality.isHiRes("FLAC", 44_100, 16))
        assertTrue(DesktopLocalQuality.isHiRes("FLAC", 44_100, 24))
        assertTrue(DesktopLocalQuality.isHiRes("FLAC", 48_000, 16))
        assertTrue(DesktopLocalQuality.isHiRes("FLAC", 96_000, 24))
        assertTrue(DesktopLocalQuality.isHiRes("ALAC", 192_000, 32))
        assertTrue(DesktopLocalQuality.isHiRes("DSD", null, null))
    }

    @Test
    fun unknownMetadataNeverClaimsHiRes() {
        assertFalse(DesktopLocalQuality.isHiRes("FLAC", null, null))
        assertFalse(DesktopLocalQuality.isHiRes("FLAC", 0, 0))
        assertFalse(DesktopLocalQuality.isHiRes(null, 192_000, 24))
    }

    @Test
    fun sampleRateSortPutsHighestFirstThenDeeperBitsAndMissingLast() {
        val cd = song("CD", 44_100, 16)
        val hiRes = song("HiRes", 96_000, 24)
        val deeper = song("Deeper", 96_000, 32)
        val unknown = song("Unknown")

        val descending = listOf(unknown, cd, hiRes, deeper)
            .sortedForDesktopLibrary(DesktopLibrarySort.SAMPLE_RATE_DESC)
        assertEquals(listOf("Deeper", "HiRes", "CD", "Unknown"), descending.map(Song::title))

        val ascending = listOf(unknown, deeper, hiRes, cd)
            .sortedForDesktopLibrary(DesktopLibrarySort.SAMPLE_RATE_ASC)
        assertEquals(listOf("CD", "HiRes", "Deeper", "Unknown"), ascending.map(Song::title))
    }

    @Test
    fun sampleRateSortTreatsNonPositiveReadingsAsMissing() {
        assertNull(song("Zero", 0, 0).normalizedSampleRateHz())
        assertNull(song("Zero", 0, 0).normalizedBitsPerSample())
        val zero = song("Zero", 0, 0)
        val real = song("Real", 44_100, 16)
        assertEquals(
            listOf("Real", "Zero"),
            listOf(zero, real).sortedForDesktopLibrary(DesktopLibrarySort.SAMPLE_RATE_DESC).map(Song::title),
        )
    }

    @Test
    fun groupedViewsRankGroupsByBestOrLowestQualityTrack() {
        val groups = mapOf(
            "Alpha" to listOf(song("a", 44_100, 16)),
            "Beta" to listOf(song("b1", 48_000, 16), song("b2", 96_000, 24)),
            "Gamma" to listOf(song("g", 192_000, 24)),
        )
        assertEquals(
            listOf("Gamma", "Beta", "Alpha"),
            sortLibraryGroups(groups, DesktopLibrarySort.SAMPLE_RATE_DESC).map { it.key },
        )
        assertEquals(
            listOf("Alpha", "Beta", "Gamma"),
            sortLibraryGroups(groups, DesktopLibrarySort.SAMPLE_RATE_ASC).map { it.key },
        )
        assertEquals(
            listOf("Alpha", "Beta", "Gamma"),
            sortLibraryGroups(groups, DesktopLibrarySort.TITLE_ASC).map { it.key },
        )
    }

    @Test
    fun localSongsGetTheSameQualityBadgeAsListRowsInGridTiles() {
        assertEquals(SourceQuality.LOSSLESS, song("CD FLAC", 44_100, 16, sourceQuality = "FLAC").sourceQualityBadge())
        assertEquals(SourceQuality.LOSSLESS, song("ALAC", 44_100, 16, sourceQuality = "ALAC").sourceQualityBadge())
        assertEquals(
            SourceQuality.HI_RES_LOSSLESS,
            song("Hi-Res FLAC", 96_000, 24, hiRes = true, sourceQuality = "FLAC").sourceQualityBadge(),
        )
        assertEquals(
            SourceQuality.HI_RES_LOSSLESS,
            song("Hi-Res WAV", 96_000, 24, hiRes = true, sourceQuality = "WAV").sourceQualityBadge(),
        )
        assertEquals(SourceQuality.HIGH_QUALITY, song("HQ", sourceQuality = "HIGH").sourceQualityBadge())
        assertEquals(SourceQuality.DOLBY_ATMOS, song("Atmos", sourceQuality = "DOLBY").sourceQualityBadge())
        assertNull(song("MP3", sourceQuality = "MP3").sourceQualityBadge())
        assertNull(song("AAC", sourceQuality = "AAC", localFormat = "AAC").sourceQualityBadge())
        assertNull(song("Unlabelled", localFormat = "FLAC").sourceQualityBadge())
    }

    @Test
    fun qualityFilterAllKeepsEverything() {
        val mp3 = song("Lossy", sourceQuality = "MP3")
        assertTrue(mp3.matchesQualityFilter(DesktopQualityFilter.ALL))
    }

    @Test
    fun losslessFilterIncludesCdQualityAndHiResButNotLossy() {
        val cdFlac = song("CD FLAC", 44_100, 16, sourceQuality = "FLAC")
        val hiResFlac = song("Hi-Res FLAC", 96_000, 24, hiRes = true, sourceQuality = "FLAC")
        val cdWav = song("CD WAV", 44_100, 16, sourceQuality = "WAV")
        val alacByFormat = song("ALAC", 44_100, 16, localFormat = "ALAC")
        val onlineLossless = song("Online lossless", sourceQuality = "LOSSLESS")
        val onlineHiRes = song("Online hi-res", sourceQuality = "HI-RES")
        val mp3 = song("MP3", sourceQuality = "MP3")
        val aacM4a = song("AAC", sourceQuality = "AAC", localFormat = "AAC")

        listOf(cdFlac, hiResFlac, cdWav, alacByFormat, onlineLossless, onlineHiRes).forEach { lossless ->
            assertTrue(lossless.isLosslessQuality(), lossless.title)
            assertTrue(lossless.matchesQualityFilter(DesktopQualityFilter.LOSSLESS), lossless.title)
            assertTrue(lossless.matchesQualityFilter(DesktopQualityFilter.ALL), lossless.title)
        }
        assertFalse(mp3.isLosslessQuality())
        assertFalse(aacM4a.isLosslessQuality())
        assertFalse(mp3.matchesQualityFilter(DesktopQualityFilter.LOSSLESS))
        assertFalse(aacM4a.matchesQualityFilter(DesktopQualityFilter.LOSSLESS))
    }

    @Test
    fun hiResFilterKeepsOnlyHiRes() {
        val cdFlac = song("CD FLAC", 44_100, 16, sourceQuality = "FLAC")
        val hiResFlac = song("Hi-Res FLAC", 96_000, 24, hiRes = true, sourceQuality = "FLAC")
        val mp3 = song("MP3", sourceQuality = "MP3")

        assertFalse(cdFlac.matchesQualityFilter(DesktopQualityFilter.HI_RES))
        assertFalse(mp3.matchesQualityFilter(DesktopQualityFilter.HI_RES))
        assertTrue(hiResFlac.matchesQualityFilter(DesktopQualityFilter.HI_RES))
    }

    @Test
    fun inspectionCopiesProbedQualityOntoTheSong() {
        val online = song("Online", hiRes = true, sourceQuality = "LOSSLESS")
        val probed = DesktopLocalInspection(
            codec = "FLAC",
            sampleRateHz = 96_000,
            bitsPerSample = 24,
            channels = 2,
            fileSizeBytes = 456L,
            hiRes = true,
        ).applyTo(online)
        assertEquals("FLAC", probed.sourceQuality)
        assertTrue(probed.sourceHiRes)
        assertEquals(96_000, probed.localSampleRateHz)
        assertEquals(24, probed.localBitsPerSample)
        assertEquals(2, probed.localChannels)
        assertEquals("FLAC", probed.localFormat)
        assertEquals(456L, probed.localFileSizeBytes)

        val unreadable = DesktopLocalInspection(fileSizeBytes = 123L).applyTo(online)
        assertEquals("LOSSLESS", unreadable.sourceQuality)
        assertTrue(unreadable.sourceHiRes)
        assertNull(unreadable.localFormat)
        assertEquals(123L, unreadable.localFileSizeBytes)
    }
}
