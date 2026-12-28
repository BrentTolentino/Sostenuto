package com.music.bitchord.desktop

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.attribute.BasicFileAttributes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopLocalTagsTest {
    @Test
    fun readsNumbersInEitherForm() {
        val tags = DesktopLocalTags.parse(listOf("Iris", "Goo Goo Dolls", "Dizzy Up the Girl", "11/13", "01"))
        assertEquals(DesktopLocalTagSet("Iris", "Goo Goo Dolls", "Dizzy Up the Girl", 11, 1), tags)
    }

    @Test
    fun blankOrMissingLinesAreAbsent() {
        assertEquals(DesktopLocalTagSet(), DesktopLocalTags.parse(listOf("", " ", "", "0")))
    }

    @Test
    fun readsQualityMetadataAfterTheTags() {
        val tags = DesktopLocalTags.parse(
            listOf("Iris", "Goo Goo Dolls", "Dizzy Up the Girl", "11/13", "2", "96000", "24", "2", "FLAC"),
        )
        assertEquals(
            DesktopLocalTagSet(
                title = "Iris",
                artist = "Goo Goo Dolls",
                album = "Dizzy Up the Girl",
                track = 11,
                disc = 2,
                sampleRateHz = 96_000,
                bitsPerSample = 24,
                channels = 2,
                codec = "flac",
            ),
            tags,
        )
    }

    @Test
    fun oldTagCacheFilesStillParseAndInvalidMetadataIsIgnored() {
        val old = DesktopLocalTags.parse(listOf("Iris", "Goo Goo Dolls", "Dizzy Up the Girl", "11", "1"))
        assertEquals("Iris", old.title)
        assertNull(old.sampleRateHz)
        assertNull(old.codec)

        val bad = DesktopLocalTags.parse(listOf("", "", "", "", "", "0", "-24", "nope", "  "))
        assertNull(bad.sampleRateHz)
        assertNull(bad.bitsPerSample)
        assertNull(bad.channels)
        assertNull(bad.codec)
        assertNull(bad.year)
    }

    @Test
    fun releaseYearIsReadFromTheDateOrYearField() {
        val fullDate = DesktopLocalTags.parse(
            listOf("Iris", "Goo Goo Dolls", "Dizzy Up the Girl", "11", "1", "44100", "16", "2", "flac", "2001-05-15"),
        )
        assertEquals(2001, fullDate.year)
        assertEquals(2001, DesktopLocalTags.parse(listOf("", "", "", "", "", "", "", "", "", "2001")).year)
        assertNull(DesktopLocalTags.parse(listOf("", "", "", "", "", "", "", "", "", "unknown")).year)

        assertEquals(1997, DesktopLocalTags.parseYear("1997"))
        assertEquals(2011, DesktopLocalTags.parseYear("2011-03-01T00:00:00Z"))
        assertNull(DesktopLocalTags.parseYear(null))
        assertNull(DesktopLocalTags.parseYear("99"))
        assertNull(DesktopLocalTags.parseYear("0000"))
        assertNull(DesktopLocalTags.parseYear("99999"))
    }

    @Test
    fun aRealWaveHeaderIsReadIntoQualityFields() {
        val directory = Files.createTempDirectory("local-tags")
        val file = directory.resolve("Artist - Tone.wav")
        try {
            Files.write(file, waveFile(sampleRate = 96_000, bitsPerSample = 24))
            val attributes = Files.readAttributes(file, BasicFileAttributes::class.java)
            val tags = DesktopLocalTags.forFile(
                file,
                attributes.size(),
                attributes.lastModifiedTime().toInstant().toEpochMilli(),
                fresh = true,
            )
            assertEquals(96_000, tags.sampleRateHz)
            assertEquals(24, tags.bitsPerSample)
            assertEquals(2, tags.channels)
            assertTrue(tags.codec?.startsWith("pcm") == true, "unexpected codec ${tags.codec}")

            val inspected = DesktopLocalMusic.inspectQuality(file, fresh = true)
            assertEquals("WAV", inspected.codec)
            assertTrue(inspected.hiRes)

            val song = DesktopLocalMusic.songsFrom(listOf(file)).single()
            assertEquals("Artist", song.artist)
            assertEquals("Tone", song.title)
            assertEquals("WAV", song.sourceQuality)
            assertTrue(song.sourceHiRes)
            assertEquals(96_000, song.localSampleRateHz)
            assertEquals(24, song.localBitsPerSample)
            assertEquals(2, song.localChannels)
            assertEquals("WAV", song.localFormat)
            assertEquals(Files.size(file), song.localFileSizeBytes)
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    private fun waveFile(sampleRate: Int, bitsPerSample: Int, channels: Int = 2): ByteArray {
        val bytesPerSample = bitsPerSample / 8
        val blockAlign = bytesPerSample * channels
        val dataSize = blockAlign * 1024
        val buffer = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray())
        buffer.putInt(36 + dataSize)
        buffer.put("WAVE".toByteArray())
        buffer.put("fmt ".toByteArray())
        buffer.putInt(16)
        buffer.putShort(1)
        buffer.putShort(channels.toShort())
        buffer.putInt(sampleRate)
        buffer.putInt(sampleRate * blockAlign)
        buffer.putShort(blockAlign.toShort())
        buffer.putShort(bitsPerSample.toShort())
        buffer.put("data".toByteArray())
        buffer.putInt(dataSize)
        buffer.put(ByteArray(dataSize))
        return buffer.array()
    }
}
