package com.music.bitchord.desktop

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DesktopLinuxAudioTest {

    private class FakePcmBackend : LinuxPcmBackend {
        data class OpenCall(val deviceId: String, val format: Int, val channels: Int, val rate: Int)
        data class WriteCall(val buffer: ByteArray, val frames: Long)
        data class PauseCall(val pcm: Any, val enable: Int)

        val openCalls = mutableListOf<OpenCall>()
        val writeCalls = mutableListOf<WriteCall>()
        val recoverCalls = mutableListOf<Pair<Int, Int>>()
        val prepareCalls = mutableListOf<Any>()
        val startCalls = mutableListOf<Any>()
        val dropCalls = mutableListOf<Any>()
        val drainCalls = mutableListOf<Any>()
        val pauseCalls = mutableListOf<PauseCall>()
        val delayCalls = mutableListOf<Any>()
        val closeCalls = mutableListOf<Any>()
        val openedTokens = mutableListOf<Any>()

        val openResults = mutableListOf<LinuxPcmOpenResult>()
        val writeResults = mutableListOf<Long>()
        var defaultWriteResult: Long? = null
        var delayValue = 0L
        var pauseResult = 0
        var recoverResult = 0
        var throwOnOpen: Throwable? = null

        private var nextToken = 0

        override fun open(deviceId: String, format: Int, channels: Int, rate: Int): LinuxPcmOpenResult {
            throwOnOpen?.let { throw it }
            openCalls.add(OpenCall(deviceId, format, channels, rate))
            val result = if (openResults.isNotEmpty()) {
                openResults.removeAt(0)
            } else {
                LinuxPcmOpenResult.Opened("pcm-${nextToken++}")
            }
            if (result is LinuxPcmOpenResult.Opened) openedTokens.add(result.pcm)
            return result
        }

        override fun write(pcm: Any, buffer: ByteArray, frames: Long): Long {
            writeCalls.add(WriteCall(buffer.copyOf(), frames))
            if (writeResults.isNotEmpty()) return writeResults.removeAt(0)
            return defaultWriteResult ?: frames
        }

        override fun recover(pcm: Any, err: Int, silent: Int): Int {
            recoverCalls.add(err to silent)
            return recoverResult
        }

        override fun prepare(pcm: Any): Int {
            prepareCalls.add(pcm)
            return 0
        }

        override fun start(pcm: Any): Int {
            startCalls.add(pcm)
            return 0
        }

        override fun drop(pcm: Any): Int {
            dropCalls.add(pcm)
            return 0
        }

        override fun drain(pcm: Any): Int {
            drainCalls.add(pcm)
            return 0
        }

        override fun pause(pcm: Any, enable: Int): Int {
            pauseCalls.add(PauseCall(pcm, enable))
            return pauseResult
        }

        override fun delay(pcm: Any): Long {
            delayCalls.add(pcm)
            return delayValue
        }

        override fun availUpdate(pcm: Any): Long = 0L

        override fun close(pcm: Any): Int {
            closeCalls.add(pcm)
            return 0
        }

        override fun strerror(err: Int): String = when (err) {
            -16 -> "Device or resource busy"
            -22 -> "Invalid argument"
            -32 -> "Broken pipe"
            else -> "errno $err"
        }
    }

    private fun openFake(
        backend: FakePcmBackend,
        format: DesktopPcmFormat = DesktopPcmFormat(44_100, 2, 2),
        deviceId: String = "hw:CARD=PCH,DEV=0",
        now: () -> Long = { 0L },
    ): OpenedDirect = DesktopLinuxAudio.openHandle(deviceId, format, backend, now).getOrThrow()

    // ---- /proc/asound enumeration ------------------------------------------------

    @Test
    fun parsesCardsIncludingContinuationsAndFallbacks() {
        val text = """
             0 [PCH            ]: HDA-Intel - HDA Intel PCH
                                  HDA Intel PCH at 0xf7f10000 irq 29
             1 [DAC            ]: USB-Audio - FiiO K3
                                  FiiO K3 at usb-0000:00:14.0-2, full speed
             2 [Headset        ]: Bluetooth - WH-1000XM4
             3 [NoDesc         ]: Dummy-Driver
             4 [Cont           ]:
                                  Description From Continuation
             garbage line
             5 [bad-id         ]: HDA-Intel - ignored
        """.trimIndent()

        val cards = DesktopLinuxAudio.parseCards(text)

        assertEquals(listOf(0, 1, 2, 3, 4), cards.map { it.index })
        assertEquals("PCH", cards[0].cardId)
        assertEquals("HDA-Intel", cards[0].driver)
        assertEquals("HDA Intel PCH", cards[0].name)
        assertEquals("FiiO K3", cards[1].name)
        assertEquals("WH-1000XM4", cards[2].name)
        assertEquals("NoDesc", cards[3].name)
        assertEquals("Dummy-Driver", cards[3].driver)
        assertEquals("Description From Continuation", cards[4].name)
    }

    @Test
    fun parsingEmptyOrGarbageCardsYieldsNothing() {
        assertTrue(DesktopLinuxAudio.parseCards("").isEmpty())
        assertTrue(DesktopLinuxAudio.parseCards("not a card\n\n@@@").isEmpty())
    }

    @Test
    fun parsesOnlyPlaybackPcmRows() {
        val text = """
            00-00: ALC892 Analog : ALC892 Analog : playback 1 : capture 1
            00-01: ALC892 Digital : ALC892 Digital : playback 1 : capture 1
            01-00: USB Audio : USB Audio : playback 1 : capture 1
            01-01: USB Audio : USB Audio : capture 1
            02-03: HDMI 0 : HDMI 0 : playback 2
            garbage
            03-00: Silent : Silent : playback 0
            04-99: Too High : Too High : playback 1
        """.trimIndent()

        val entries = DesktopLinuxAudio.parsePcms(text)

        assertEquals(
            listOf(
                LinuxPcmEntry(0, 0, "ALC892 Analog"),
                LinuxPcmEntry(0, 1, "ALC892 Digital"),
                LinuxPcmEntry(1, 0, "USB Audio"),
                LinuxPcmEntry(2, 3, "HDMI 0"),
            ),
            entries,
        )
        assertTrue(DesktopLinuxAudio.parsePcms("garbage\n\n").isEmpty())
    }

    @Test
    fun mergeUsesCardAndPcmNamesAndSynthesizesMissingPcmDevices() {
        val cards = listOf(
            LinuxSoundCard(0, "PCH", "HDA-Intel", "HDA Intel PCH"),
            LinuxSoundCard(1, "DAC", "USB-Audio", "FiiO K3"),
            LinuxSoundCard(2, "Headset", "Bluetooth", "WH-1000XM4"),
        )
        val pcms = listOf(
            LinuxPcmEntry(0, 0, "ALC892 Analog"),
            LinuxPcmEntry(0, 3, "HDMI 0"),
            LinuxPcmEntry(1, 0, "USB Audio"),
        )

        val devices = DesktopLinuxAudio.mergeDevices(cards, pcms)

        assertEquals(
            listOf(
                DesktopAudioDevice("hw:CARD=PCH,DEV=0", "HDA Intel PCH — ALC892 Analog", "HDA-Intel"),
                DesktopAudioDevice("hw:CARD=PCH,DEV=3", "HDA Intel PCH — HDMI 0", "HDA-Intel"),
                DesktopAudioDevice("hw:CARD=DAC,DEV=0", "FiiO K3 — USB Audio", "USB-Audio"),
                DesktopAudioDevice("hw:CARD=Headset,DEV=0", "WH-1000XM4", "Bluetooth"),
            ),
            devices,
        )

        // A missing /proc/asound/pcm still lists each card as DEV=0.
        val synthesized = DesktopLinuxAudio.mergeDevices(cards, emptyList())
        assertEquals(
            listOf(
                DesktopAudioDevice("hw:CARD=PCH,DEV=0", "HDA Intel PCH", "HDA-Intel"),
                DesktopAudioDevice("hw:CARD=DAC,DEV=0", "FiiO K3", "USB-Audio"),
                DesktopAudioDevice("hw:CARD=Headset,DEV=0", "WH-1000XM4", "Bluetooth"),
            ),
            synthesized,
        )
        assertTrue(DesktopLinuxAudio.mergeDevices(emptyList(), pcms).isEmpty())
    }

    @Test
    fun deviceIdValidatorAcceptsOnlyDirectHardwareNames() {
        assertTrue(DesktopLinuxAudio.isDirectDeviceId("hw:CARD=PCH,DEV=0"))
        assertTrue(DesktopLinuxAudio.isDirectDeviceId("hw:CARD=USB_DAC,DEV=12"))
        assertTrue(DesktopLinuxAudio.isDirectDeviceId("hw:CARD=Device_1,DEV=31"))

        val rejected = listOf(
            "",
            "default",
            "null",
            "plug:dmix",
            "hw:CARD=x,DEV=999",
            "hw:CARD=x,DEV=0; rm -rf /",
            "hw:CARD=x,DEV=0 with space",
            " hw:CARD=x,DEV=0",
            "hw:CARD=x,DEV=0\n",
            "hw:CARD=x,DEV=-1",
            "hw:CARD=x,DEV=32",
            "hw:CARD=x,DEV=0x1",
            "hw:CARD=x",
            "hw:0,0",
            "/dev/snd/pcmC0D0p",
            "hw:CARD=bad-id,DEV=0",
        )
        for (id in rejected) {
            assertFalse(DesktopLinuxAudio.isDirectDeviceId(id), "should reject '$id'")
        }
    }

    @Test
    fun mapsOnlyTheTwoEngineFormatsAndRejectsOthersBeforeNativeCalls() {
        assertEquals(
            DesktopLinuxAudio.SND_PCM_FORMAT_S16_LE,
            DesktopLinuxAudio.alsaFormatFor(DesktopPcmFormat(44_100, 2, 2)),
        )
        assertEquals(
            DesktopLinuxAudio.SND_PCM_FORMAT_FLOAT_LE,
            DesktopLinuxAudio.alsaFormatFor(DesktopPcmFormat(48_000, 2, 4, isFloat = true)),
        )
        val unsupported = listOf(
            DesktopPcmFormat(44_100, 2, 1),
            DesktopPcmFormat(44_100, 2, 3),
            DesktopPcmFormat(44_100, 2, 2, isFloat = true),
            DesktopPcmFormat(44_100, 2, 8, isFloat = true),
            DesktopPcmFormat(44_100, 2, 4, isFloat = false),
        )
        for (format in unsupported) {
            assertEquals(null, DesktopLinuxAudio.alsaFormatFor(format), "should reject $format")
            val backend = FakePcmBackend()
            val result = DesktopLinuxAudio.openHandle("hw:CARD=PCH,DEV=0", format, backend)
            assertTrue(result.isFailure)
            assertTrue(backend.openCalls.isEmpty())
        }

        val invalidBackend = FakePcmBackend()
        val invalid = DesktopLinuxAudio.openHandle("default", DesktopPcmFormat(44_100, 2, 2), invalidBackend)
        assertTrue(invalid.isFailure)
        assertTrue(invalidBackend.openCalls.isEmpty())
        assertTrue(DesktopLinuxAudio.openDirect("plug:dmix", DesktopPcmFormat(44_100, 2, 2)).isFailure)
    }

    @Test
    fun busMappingMatchesPipelineVocabulary() {
        assertEquals("USB", DesktopLinuxAudio.busForDriver("USB-Audio"))
        assertEquals("BTH", DesktopLinuxAudio.busForDriver("Bluetooth"))
        assertEquals("BTH", DesktopLinuxAudio.busForDriver("btusb"))
        assertEquals("HDAUDIO", DesktopLinuxAudio.busForDriver("HDA-Intel"))
        assertEquals(null, DesktopLinuxAudio.busForDriver("Dummy-Driver"))
        assertEquals(null, DesktopLinuxAudio.busForDriver(""))
    }

    // ---- pure clock and converter -------------------------------------------------

    @Test
    fun clockTracksWritesDelayFlushAndRecovery() {
        val clock = LinuxPcmClock()
        assertEquals(0L, clock.framesPlayed(0))

        clock.onWritten(100)
        assertEquals(100L, clock.framesPlayed(0))
        assertEquals(75L, clock.framesPlayed(25))
        assertEquals(0L, clock.framesPlayed(200))
        assertEquals(100L, clock.framesPlayed(-10))

        clock.onFlush(25)
        assertEquals(75L, clock.framesPlayed(0))
        clock.onWritten(10)
        assertEquals(80L, clock.framesPlayed(5))
        assertEquals(85L, clock.framesPlayed(0))

        clock.onUnderrunRecover()
        assertEquals(85L, clock.framesPlayed(0))
        clock.onWritten(5)
        assertEquals(88L, clock.framesPlayed(2))
    }

    @Test
    fun converterMatchesExistingPcm16Arithmetic() {
        val samples = floatArrayOf(0f, 1f, -1f, 1.5f, -1.5f)
        assertContentEquals(
            byteArrayOf(0, 0, 0xFF.toByte(), 0x7F, 0x01, 0x80.toByte(), 0xFF.toByte(), 0x7F, 0x01, 0x80.toByte()),
            DesktopPcmConverter.floatToPcm16(samples, samples.size, 1f),
        )

        val gained = floatArrayOf(1f, -1f, 0.5f, -0.5f)
        assertContentEquals(
            byteArrayOf(0xFF.toByte(), 0x3F, 0x01, 0xC0.toByte(), 0xFF.toByte(), 0x1F, 0x01, 0xE0.toByte()),
            DesktopPcmConverter.floatToPcm16(gained, gained.size, 0.5f),
        )

        val clipped = DesktopPcmConverter.floatToPcm16(floatArrayOf(0.75f, -1f), 2, 2f)
        assertContentEquals(
            byteArrayOf(0xFF.toByte(), 0x7F, 0x01, 0x80.toByte()),
            clipped,
        )
    }

    @Test
    fun converterMatchesExistingFloatArithmetic() {
        val samples = floatArrayOf(0f, 1f, -1f, 2f)
        assertContentEquals(
            byteArrayOf(
                0, 0, 0, 0,
                0, 0, 0x80.toByte(), 0x3F,
                0, 0, 0x80.toByte(), 0xBF.toByte(),
                0, 0, 0, 0x40,
            ),
            DesktopPcmConverter.floatToPcmFloat(samples, samples.size, 1f),
        )
        assertContentEquals(
            byteArrayOf(0, 0, 0, 0x3F),
            DesktopPcmConverter.floatToPcmFloat(floatArrayOf(1f), 1, 0.5f),
        )
        // Float output preserves values beyond full scale; it does not clip.
        assertContentEquals(
            byteArrayOf(0, 0, 0x80.toByte(), 0x40),
            DesktopPcmConverter.floatToPcmFloat(floatArrayOf(2f), 1, 2f),
        )
        assertContentEquals(ByteArray(0), DesktopPcmConverter.floatToPcm16(FloatArray(0), 0, 1f))
    }

    @Test
    fun frameMathConvertsSamplesToFramesAndBytes() {
        val stereo = DesktopPcmFormat(48_000, channels = 2, bytesPerSample = 2)
        assertEquals(100, DesktopPcmConverter.framesForSamples(200, stereo.channels))
        assertEquals(400, DesktopPcmConverter.bytesForFrames(100, stereo))

        val mono = DesktopPcmFormat(44_100, channels = 1, bytesPerSample = 4, isFloat = true)
        assertEquals(100, DesktopPcmConverter.framesForSamples(100, mono.channels))
        assertEquals(400, DesktopPcmConverter.bytesForFrames(100, mono))
        assertEquals(3, DesktopPcmConverter.framesForSamples(7, 2))
        assertEquals(5, DesktopPcmConverter.framesForSamples(5, 0))
    }

    // ---- handle lifecycle, open ladder, write/recover ----------------------------

    @Test
    fun exactOpenRequestsRequestedFormatAndLadderRetriesS16AtSameRate() {
        val stereo = DesktopPcmFormat(44_100, 2, 2)
        val exactBackend = FakePcmBackend()
        val exact = openFake(exactBackend, stereo)
        assertTrue(exact.exact)
        assertEquals(stereo, exact.format)
        assertEquals(
            FakePcmBackend.OpenCall("hw:CARD=PCH,DEV=0", DesktopLinuxAudio.SND_PCM_FORMAT_S16_LE, 2, 44_100),
            exactBackend.openCalls.single(),
        )

        val floatFormat = DesktopPcmFormat(48_000, 2, 4, isFloat = true)
        val ladderBackend = FakePcmBackend()
        ladderBackend.openResults.add(LinuxPcmOpenResult.Failed(-22, "Invalid argument"))
        val fallback = openFake(ladderBackend, floatFormat, deviceId = "hw:CARD=DAC,DEV=0")
        assertFalse(fallback.exact)
        assertEquals(DesktopPcmFormat(48_000, 2, 2), fallback.format)
        assertEquals(
            listOf(
                FakePcmBackend.OpenCall("hw:CARD=DAC,DEV=0", DesktopLinuxAudio.SND_PCM_FORMAT_FLOAT_LE, 2, 48_000),
                FakePcmBackend.OpenCall("hw:CARD=DAC,DEV=0", DesktopLinuxAudio.SND_PCM_FORMAT_S16_LE, 2, 48_000),
            ),
            ladderBackend.openCalls,
        )
    }

    @Test
    fun failedOpensReportStrerrorAndDoNotRetryS16ForS16Requests() {
        val backend = FakePcmBackend()
        backend.openResults.add(LinuxPcmOpenResult.Failed(-16, "Device or resource busy"))
        val busy = DesktopLinuxAudio.openHandle("hw:CARD=PCH,DEV=0", DesktopPcmFormat(44_100, 2, 2), backend)
        assertTrue(busy.isFailure)
        assertTrue(busy.exceptionOrNull()?.message?.contains("Device or resource busy") == true)
        assertEquals(1, backend.openCalls.size)

        val floatBackend = FakePcmBackend()
        floatBackend.openResults.add(LinuxPcmOpenResult.Failed(-22, "Invalid argument"))
        floatBackend.openResults.add(LinuxPcmOpenResult.Failed(-16, "Device or resource busy"))
        val both = DesktopLinuxAudio.openHandle(
            "hw:CARD=PCH,DEV=0",
            DesktopPcmFormat(48_000, 2, 4, isFloat = true),
            floatBackend,
        )
        assertTrue(both.isFailure)
        val message = both.exceptionOrNull()?.message.orEmpty()
        assertTrue(message.contains("Invalid argument"))
        assertTrue(message.contains("S16 retry failed"))
        assertTrue(message.contains("Device or resource busy"))
        assertEquals(2, floatBackend.openCalls.size)
        assertEquals(48_000, floatBackend.openCalls.last().rate)
        assertEquals(2, floatBackend.openCalls.last().channels)

        val throwing = FakePcmBackend()
        throwing.throwOnOpen = IllegalStateException("boom")
        val thrown = DesktopLinuxAudio.openHandle("hw:CARD=PCH,DEV=0", DesktopPcmFormat(44_100, 2, 2), throwing)
        assertTrue(thrown.isFailure)
        assertTrue(thrown.exceptionOrNull()?.message?.contains("boom") == true)
    }

    @Test
    fun stereoWriteSendsWholeFramesAndReturnsWholeFramesInBytes() {
        val backend = FakePcmBackend()
        val format = DesktopPcmFormat(48_000, channels = 2, bytesPerSample = 2)
        val opened = openFake(backend, format)
        val samples = FloatArray(200)
        val buffer = DesktopPcmConverter.floatToPcm16(samples, samples.size, 1f)
        val frames = DesktopPcmConverter.framesForSamples(samples.size, format.channels)

        val written = opened.handle.write(buffer, frames)
        val returnedBytes = DesktopPcmConverter.bytesForFrames(written, format)

        assertEquals(100, frames)
        assertEquals(100, written)
        assertEquals(100L, backend.writeCalls.single().frames)
        assertEquals(100 * format.frameBytes, returnedBytes)
        assertEquals(400, returnedBytes)
    }

    @Test
    fun monoWriteSendsOneHundredFramesAndReturnsItsBytes() {
        val backend = FakePcmBackend()
        val format = DesktopPcmFormat(44_100, channels = 1, bytesPerSample = 4, isFloat = true)
        val opened = openFake(backend, format)
        val samples = FloatArray(100)
        val buffer = DesktopPcmConverter.floatToPcmFloat(samples, samples.size, 1f)
        val frames = DesktopPcmConverter.framesForSamples(samples.size, format.channels)

        val written = opened.handle.write(buffer, frames)

        assertEquals(100, frames)
        assertEquals(100, written)
        assertEquals(100L, backend.writeCalls.single().frames)
        assertEquals(100 * format.frameBytes, DesktopPcmConverter.bytesForFrames(written, format))
    }

    @Test
    fun partialWriteLoopsOverTheRemainingSlice() {
        val backend = FakePcmBackend()
        backend.writeResults.addAll(listOf(40L, 60L))
        val format = DesktopPcmFormat(44_100, 2, 2)
        val opened = openFake(backend, format)
        val buffer = ByteArray(100 * format.frameBytes) { (it % 251).toByte() }

        val written = opened.handle.write(buffer, 100)

        assertEquals(100, written)
        assertEquals(2, backend.writeCalls.size)
        assertEquals(100L, backend.writeCalls[0].frames)
        assertEquals(60L, backend.writeCalls[1].frames)
        assertContentEquals(buffer.copyOfRange(40 * format.frameBytes, 100 * format.frameBytes), backend.writeCalls[1].buffer)
        assertEquals(100L, opened.handle.framesPlayed())
    }

    @Test
    fun recoveredUnderrunRewritesRemainingFramesAndFoldsClockEpoch() {
        val backend = FakePcmBackend()
        backend.writeResults.addAll(listOf(30L, -32L, 70L))
        val format = DesktopPcmFormat(44_100, 2, 2)
        val opened = openFake(backend, format)
        val buffer = ByteArray(100 * format.frameBytes) { it.toByte() }

        val written = opened.handle.write(buffer, 100)

        assertEquals(100, written)
        assertEquals(listOf(-32 to 1), backend.recoverCalls)
        assertEquals(listOf(100L, 70L, 70L), backend.writeCalls.map { it.frames })
        assertContentEquals(buffer.copyOfRange(30 * format.frameBytes, 100 * format.frameBytes), backend.writeCalls[1].buffer)
        assertContentEquals(backend.writeCalls[1].buffer, backend.writeCalls[2].buffer)
        assertEquals(100L, opened.handle.framesPlayed())
    }

    @Test
    fun unrecoverableWriteMarksLostThenSuccessfulWriteClearsIt() {
        var now = 1_000_000_000L
        val backend = FakePcmBackend()
        backend.recoverResult = -5
        backend.writeResults.add(-32L)
        val opened = openFake(backend, format = DesktopPcmFormat(44_100, 2, 2), now = { now })

        val failed = opened.handle.write(ByteArray(4), 1)

        assertEquals(-1, failed)
        assertEquals(1, backend.recoverCalls.size)
        assertEquals(0L, opened.handle.lostMillis())
        now += 4_500_000_000L
        assertEquals(4_500L, opened.handle.lostMillis())

        backend.writeResults.add(1L)
        val ok = opened.handle.write(ByteArray(4), 1)
        assertEquals(1, ok)
        assertEquals(0L, opened.handle.lostMillis())
    }

    @Test
    fun recoverAttemptsAreBoundedPerWriteCall() {
        val backend = FakePcmBackend()
        backend.defaultWriteResult = -32L
        val opened = openFake(backend)

        val failed = opened.handle.write(ByteArray(4), 1)

        assertEquals(-1, failed)
        assertEquals(4, backend.recoverCalls.size)
        assertEquals(5, backend.writeCalls.size)
    }

    @Test
    fun zeroProgressWritesAreBoundedAndRecoveredThroughPrepare() {
        val backend = FakePcmBackend()
        backend.defaultWriteResult = 0L
        val opened = openFake(backend)
        val failed = opened.handle.write(ByteArray(4), 1)
        assertEquals(-1, failed)
        assertEquals(4, backend.prepareCalls.size)
        assertEquals(4, backend.startCalls.size)
        assertEquals(5, backend.writeCalls.size)
    }

    // ---- pause, drain, flush, close ---------------------------------------------

    @Test
    fun pausedDrainUsesDropAndNeverCallsNativeDrain() {
        val backend = FakePcmBackend()
        val opened = openFake(backend)
        opened.handle.write(ByteArray(400), 100)
        backend.delayValue = 20

        opened.handle.pause()
        assertEquals(listOf(1), backend.pauseCalls.map { it.enable })
        opened.handle.pause()
        assertEquals(1, backend.pauseCalls.size)

        opened.handle.drain()
        assertTrue(backend.drainCalls.isEmpty())
        assertEquals(1, backend.dropCalls.size)
        assertEquals(80L, opened.handle.framesPlayed())

        opened.handle.resume()
        assertEquals(listOf(1, 0), backend.pauseCalls.map { it.enable })
        opened.handle.resume()
        assertEquals(2, backend.pauseCalls.size)
    }

    @Test
    fun pauseFallbackStillGuardsDrainAndResumePreparesStream() {
        val backend = FakePcmBackend()
        backend.pauseResult = -38
        val opened = openFake(backend)
        opened.handle.pause()
        assertEquals(1, backend.pauseCalls.size)

        opened.handle.drain()
        assertTrue(backend.drainCalls.isEmpty())
        assertEquals(1, backend.dropCalls.size)

        opened.handle.resume()
        assertEquals(1, backend.prepareCalls.size)
        assertEquals(1, backend.startCalls.size)
        opened.handle.resume()
        assertEquals(1, backend.prepareCalls.size)

        opened.handle.drain()
        assertEquals(1, backend.drainCalls.size)
        assertEquals(1, backend.dropCalls.size)
    }

    @Test
    fun flushFoldsPlayedFramesAndRestartsStream() {
        val backend = FakePcmBackend()
        val opened = openFake(backend)
        opened.handle.write(ByteArray(400), 100)
        backend.delayValue = 30

        opened.handle.flush()

        assertEquals(1, backend.dropCalls.size)
        assertEquals(1, backend.prepareCalls.size)
        assertEquals(1, backend.startCalls.size)
        assertEquals(70L, opened.handle.framesPlayed())

        backend.delayValue = 0
        opened.handle.write(ByteArray(80), 20)
        assertEquals(90L, opened.handle.framesPlayed())
    }

    @Test
    fun closedHandleNeverCallsNativeOperationsAgain() {
        val backend = FakePcmBackend()
        val opened = openFake(backend)
        opened.handle.write(ByteArray(4), 1)

        opened.handle.close()
        assertFalse(opened.handle.isOpen)
        assertEquals(1, backend.dropCalls.size)
        assertEquals(1, backend.closeCalls.size)

        val writes = backend.writeCalls.size
        val delays = backend.delayCalls.size
        val drops = backend.dropCalls.size
        val closes = backend.closeCalls.size

        assertEquals(-1, opened.handle.write(ByteArray(4), 1))
        opened.handle.pause()
        opened.handle.resume()
        opened.handle.flush()
        opened.handle.drain()
        opened.handle.framesPlayed()
        assertEquals(0L, opened.handle.lostMillis())
        opened.handle.close()

        assertEquals(writes, backend.writeCalls.size)
        assertEquals(delays, backend.delayCalls.size)
        assertEquals(drops, backend.dropCalls.size)
        assertEquals(closes, backend.closeCalls.size)
        assertTrue(backend.pauseCalls.isEmpty())
        assertTrue(backend.prepareCalls.isEmpty())
        assertTrue(backend.drainCalls.isEmpty())
        assertEquals(0L, opened.handle.lostMillis())
    }

    // ---- watcher snapshot --------------------------------------------------------

    @Test
    fun watcherSnapshotDetectsCardOrPcmChanges() {
        val cards = " 0 [PCH            ]: HDA-Intel - HDA Intel PCH\n"
        val pcms = "00-00: ALC892 Analog : ALC892 Analog : playback 1 : capture 1\n"
        val base = DesktopLinuxAudioWatcher.snapshot(cards, pcms)

        assertEquals(
            base,
            DesktopLinuxAudioWatcher.snapshot(
                " 0 [PCH            ]: HDA-Intel - HDA Intel PCH\r\n\n",
                "00-00: ALC892 Analog : ALC892 Analog : playback 1 : capture 1",
            ),
        )
        assertNotEquals(
            base,
            DesktopLinuxAudioWatcher.snapshot(cards, "00-01: HDMI 0 : HDMI 0 : playback 1\n"),
        )
        assertNotEquals(
            base,
            DesktopLinuxAudioWatcher.snapshot(" 1 [DAC            ]: USB-Audio - FiiO K3\n", pcms),
        )
        assertNotNull(DesktopLinuxAudioWatcher.snapshot("", ""))
    }
}
