package com.music.bitchord.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopAudioPipelineTest {
    private val flac24At44k = DesktopStreamFormat(codec = "flac", sampleRateHz = 44_100, bitDepth = 24)

    private val linuxMixer = DesktopAudioPipeline(
        sourceFormat = flac24At44k,
        decodedSampleRateHz = 44_100,
        outputSampleRateHz = 44_100,
        outputIsFloat = true,
        outputBytesPerSample = 4,
        deviceName = "Built-in Audio Analog Stereo",
        outputApi = "System mixer (PipeWire/PulseAudio)",
    )

    private val linuxDirect = DesktopAudioPipeline(
        sourceFormat = flac24At44k,
        decodedSampleRateHz = 44_100,
        outputSampleRateHz = 44_100,
        outputIsFloat = true,
        outputBytesPerSample = 4,
        deviceName = "USB Audio DAC",
        deviceBus = "USB",
        outputApi = "ALSA hardware (direct)",
        verifiedTransportActive = true,
        verifiedTransportExact = true,
        transportDescription = "ALSA Direct",
    )

    private val windowsMixer = DesktopAudioPipeline(
        sourceFormat = flac24At44k,
        decodedSampleRateHz = 44_100,
        outputSampleRateHz = 44_100,
        outputIsFloat = true,
        outputBytesPerSample = 4,
        deviceName = "Speakers (Realtek(R) Audio)",
        outputApi = "Windows mixer (shared)",
    )

    private fun allText(assessment: DesktopAudioFidelity.Assessment): String =
        buildString {
            append(assessment.grade).append(' ')
            append(assessment.verificationDetail).append(' ')
            append(assessment.outputLabel).append(' ')
            assessment.deductions.forEach { append(it.label).append(' ') }
        }

    @Test fun linuxSystemMixerCleanPathBlocksOnlyOnTheMixer() {
        val blockers = linuxMixer.bitPerfectBlockers(isWindows = false)
        assertEquals(listOf("The system mixer (PipeWire/PulseAudio) mixes the audio"), blockers)

        val a = linuxMixer.fidelity(isWindows = false)
        assertEquals(100, a.score)
        assertEquals(DesktopAudioFidelity.GRADE_ORIGINAL, a.grade)
        assertEquals("Standard Output", a.outputLabel)
        assertEquals(DesktopAudioFidelity.Verification.UNVERIFIED, a.verification)
        assertEquals("Original quality · Handled by the system mixer", a.verificationDetail)
        assertFalse(a.bitPerfectVerified)
        assertFalse(allText(a).contains("Windows"), allText(a))
    }

    @Test fun linuxSystemMixerListsEveryChangeItMakes() {
        val busy = linuxMixer.copy(
            outputSampleRateHz = 48_000,
            outputIsFloat = false,
            outputBytesPerSample = 2,
            appVolume = 0.5f,
            equalizerEnabled = true,
            spatialAudio = true,
        )
        assertEquals(
            listOf(
                "The system mixer (PipeWire/PulseAudio) mixes the audio",
                "Application volume is not at 100%",
                "The system mixer resamples the audio",
                "The system mixer converts the output format",
                "Equalizer is on",
                "Spatial audio is on",
            ),
            busy.bitPerfectBlockers(isWindows = false),
        )
        val a = busy.fidelity(isWindows = false)
        assertFalse(a.bitPerfectVerified)
        assertEquals(DesktopAudioFidelity.Verification.MODIFIED, a.verification)
        assertTrue(a.deductions.isNotEmpty())
        assertFalse(allText(a).contains("Windows"), allText(a))
    }

    @Test fun linuxDirectExactPathIsBitPerfect() {
        assertEquals(emptyList(), linuxDirect.bitPerfectBlockers(isWindows = false))

        val a = linuxDirect.fidelity(isWindows = false)
        assertEquals(100, a.score)
        assertEquals("Bit-Perfect", a.grade)
        assertEquals("ALSA Direct", a.outputLabel)
        assertEquals(DesktopAudioFidelity.Verification.VERIFIED, a.verification)
        assertEquals("Exact audio sent to DAC", a.verificationDetail)
        assertTrue(a.bitPerfectVerified)
        assertFalse(allText(a).contains("Windows"), allText(a))
    }

    @Test fun linuxDirectNonExactPathIsReportedAsModified() {
        val s16Fallback = linuxDirect.copy(
            outputIsFloat = false,
            outputBytesPerSample = 2,
            verifiedTransportExact = false,
        )
        assertEquals(
            listOf(
                "The direct ALSA device could not play the requested format and rate",
                "Sostenuto converts the output to 16-bit",
            ),
            s16Fallback.bitPerfectBlockers(isWindows = false),
        )

        val a = s16Fallback.fidelity(isWindows = false)
        assertEquals(DesktopAudioFidelity.Verification.MODIFIED, a.verification)
        assertEquals("Modified", a.outputLabel)
        assertFalse(a.bitPerfectVerified)
        assertTrue(a.deductions.any { it.label == "Transport reports altered PCM samples" })
        assertTrue(a.score < 100)
    }

    @Test fun linuxDirectExactTransportStillReportsPrecisionNarrowing() {
        val s16 = linuxDirect.copy(outputIsFloat = false, outputBytesPerSample = 2)
        assertEquals(
            listOf("Sostenuto converts the output to 16-bit"),
            s16.bitPerfectBlockers(isWindows = false),
        )
        val a = s16.fidelity(isWindows = false)
        assertFalse(a.bitPerfectVerified)
        assertEquals(DesktopAudioFidelity.Verification.MODIFIED, a.verification)
        assertTrue(a.deductions.any { it.label == "DAC output precision is narrower than decoded PCM" })
    }

    @Test fun linuxDirectVolumeBelowFullBlocksBitPerfect() {
        val attenuated = linuxDirect.copy(appVolume = 0.5f)
        assertEquals(
            listOf("Application volume is not at 100%"),
            attenuated.bitPerfectBlockers(isWindows = false),
        )
        val a = attenuated.fidelity(isWindows = false)
        assertFalse(a.bitPerfectVerified)
        assertEquals(DesktopAudioFidelity.Verification.MODIFIED, a.verification)
        assertEquals(96, a.score)
        assertEquals(listOf("Application volume is not at 100%"), a.deductions.map { it.label })
    }

    @Test fun linuxFidelityNeverUsesWindowsWording() {
        val a = linuxMixer.fidelity(isWindows = false)
        assertEquals("Original quality · Handled by the system mixer", a.verificationDetail)
        assertFalse(allText(a).contains("Windows"), allText(a))
        val direct = linuxDirect.fidelity(isWindows = false)
        assertFalse(allText(direct).contains("Windows"), allText(direct))
    }

    @Test fun windowsSharedMixerUsesWindowsWordingAndListsEveryChange() {
        val clean = windowsMixer.bitPerfectBlockers(isWindows = true)
        assertEquals(listOf("Windows mixes the audio (shared mode)"), clean)
        val cleanAssessment = windowsMixer.fidelity(isWindows = true)
        assertEquals(DesktopAudioFidelity.GRADE_ORIGINAL, cleanAssessment.grade)
        assertEquals("Original quality · Handled by Windows", cleanAssessment.verificationDetail)
        assertFalse(cleanAssessment.bitPerfectVerified)

        val busy = windowsMixer.copy(
            outputSampleRateHz = 48_000,
            outputIsFloat = false,
            outputBytesPerSample = 2,
            device = DesktopWindowsAudio.DeviceFormat(48_000, 16, isFloat = false),
            appVolume = 0.6f,
            equalizerEnabled = true,
        )
        assertEquals(
            listOf(
                "Windows mixes the audio (shared mode)",
                "Application volume is not at 100%",
                "Sostenuto resamples 44.1 kHz → 48.0 kHz",
                "Windows converts it to 16-bit for the device",
                "Equalizer is on",
            ),
            busy.bitPerfectBlockers(isWindows = true),
        )
    }
}
