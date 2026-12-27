package com.music.bitchord.desktop

import com.music.bitchord.data.model.Song
import java.util.Locale

/**
 * Lossless and Hi-Res rules for local files, matching ReChord's:
 *
 * - Only a lossless codec can be lossless or Hi-Res.
 * - A lossless file is Hi-Res past 16-bit or past 44.1 kHz (DSD is always Hi-Res).
 * - Unknown header metadata never claims Hi-Res; the safe default is plain lossless or neither.
 */
internal object DesktopLocalQuality {
    private val losslessCodecs = setOf(
        "FLAC", "ALAC", "WAV", "PCM", "AIFF", "AIF", "AIFC", "APE", "WV", "WAVPACK", "DSD", "DSF", "DFF", "TTA",
    )

    /**
     * The short codec name shown and stored for a local file. The probed FFmpeg codec wins, because
     * an `.m4a` can hold either ALAC (lossless) or AAC (lossy); the extension is only the fallback
     * when the header could not be read.
     */
    fun codecName(probedCodec: String?, extension: String): String {
        val probed = probedCodec?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val ext = extension.trim().removePrefix(".").lowercase(Locale.ROOT)
        return when {
            probed == "flac" -> "FLAC"
            probed == "alac" -> "ALAC"
            probed == "ape" -> "APE"
            probed == "wavpack" || probed == "wv" -> "WV"
            probed == "tta" -> "TTA"
            probed.startsWith("dsd") || probed == "dsf" || probed == "dff" -> "DSD"
            probed.startsWith("pcm_") || probed == "pcm" -> when (ext) {
                "aif", "aiff", "aifc" -> "AIFF"
                "wav" -> "WAV"
                else -> "PCM"
            }
            probed.startsWith("mp3") -> "MP3"
            probed == "aac" -> "AAC"
            probed == "opus" -> "OPUS"
            probed == "vorbis" -> "OGG"
            probed.startsWith("wma") -> "WMA"
            probed.isNotEmpty() -> probed.uppercase(Locale.ROOT)
            else -> when (ext) {
                "aif", "aiff", "aifc" -> "AIFF"
                "webm" -> "OPUS"
                "m4a" -> "AAC"
                else -> ext.uppercase(Locale.ROOT)
            }
        }
    }

    fun isLossless(codecName: String?): Boolean = codecName?.uppercase(Locale.ROOT) in losslessCodecs

    fun isHiRes(codecName: String?, sampleRateHz: Int?, bitsPerSample: Int?): Boolean {
        val canonical = codecName?.uppercase(Locale.ROOT) ?: return false
        if (canonical == "DSD") return true
        if (canonical !in losslessCodecs) return false
        val highBitDepth = bitsPerSample != null && bitsPerSample > 16
        val highSampleRate = sampleRateHz != null && sampleRateHz > 44_100
        return highBitDepth || highSampleRate
    }
}

internal fun Song.normalizedSampleRateHz(): Int? = localSampleRateHz?.takeIf { it > 0 }

internal fun Song.normalizedBitsPerSample(): Int? = localBitsPerSample?.takeIf { it > 0 }

/** The local library's quality filter: everything, every lossless file (including Hi-Res), or Hi-Res only. */
internal enum class DesktopQualityFilter { ALL, LOSSLESS, HI_RES }

private val LOSSLESS_QUALITY_LABELS = setOf("LOSSLESS", "HI-RES", "HIRES")

/** True for a lossless file or an online lossless label; Hi-Res is a kind of lossless. */
internal fun Song.isLosslessQuality(): Boolean {
    if (sourceHiRes) return true
    val label = sourceQuality?.trim()?.uppercase(Locale.ROOT)
    if (label in LOSSLESS_QUALITY_LABELS) return true
    return DesktopLocalQuality.isLossless(label) || DesktopLocalQuality.isLossless(localFormat)
}

internal fun Song.matchesQualityFilter(filter: DesktopQualityFilter): Boolean = when (filter) {
    DesktopQualityFilter.ALL -> true
    DesktopQualityFilter.LOSSLESS -> isLosslessQuality()
    DesktopQualityFilter.HI_RES -> sourceHiRes
}
