package com.music.bitchord.desktop

/**
 * Floating-point samples to the interleaved little-endian PCM the audio backends take.
 *
 * The arithmetic matches the original sink conversion bit for bit, so Java Sound, the Windows
 * native sink and ALSA direct produce identical bytes for the same samples and gain. Buffers can
 * be reused through [fill] to keep the playback thread allocation-free.
 */
internal object DesktopPcmConverter {

    /** 16-bit signed little-endian bytes for [count] interleaved samples. */
    fun floatToPcm16(samples: FloatArray, count: Int, gain: Float): ByteArray {
        val out = ByteArray(count * 2)
        fillPcm16(samples, count, gain, out)
        return out
    }

    /** 32-bit float little-endian bytes for [count] interleaved samples. */
    fun floatToPcmFloat(samples: FloatArray, count: Int, gain: Float): ByteArray {
        val out = ByteArray(count * 4)
        fillPcmFloat(samples, count, gain, out)
        return out
    }

    /** Fills [out] with 16-bit little-endian samples; it must hold `count * 2` bytes. */
    fun fillPcm16(samples: FloatArray, count: Int, gain: Float, out: ByteArray) =
        fill(samples, count, gain, out, float = false, bytesPerSample = 2)

    /** Fills [out] with 32-bit float samples; it must hold `count * 4` bytes. */
    fun fillPcmFloat(samples: FloatArray, count: Int, gain: Float, out: ByteArray) =
        fill(samples, count, gain, out, float = true, bytesPerSample = 4)

    /** Fills [out] with signed 32-bit integer samples; it must hold `count * 4` bytes. */
    fun fillPcm32(samples: FloatArray, count: Int, gain: Float, out: ByteArray) =
        fill(samples, count, gain, out, float = false, bytesPerSample = 4)

    /** Fills [out] with the encoding described by [format]. */
    fun fill(samples: FloatArray, count: Int, gain: Float, out: ByteArray, format: DesktopPcmFormat) =
        fill(samples, count, gain, out, format.isFloat, format.bytesPerSample)

    private fun fill(
        samples: FloatArray,
        count: Int,
        gain: Float,
        out: ByteArray,
        float: Boolean,
        bytesPerSample: Int,
    ) {
        val needed = count * bytesPerSample
        require(needed >= 0 && out.size >= needed) { "conversion buffer too small" }
        when {
            float -> for (index in 0 until count) {
                writeIntLe(out, index * 4, (samples[index] * gain).toRawBits())
            }
            bytesPerSample == 4 -> for (index in 0 until count) {
                val scaled = (samples[index] * gain).coerceIn(-1f, 1f)
                writeIntLe(out, index * 4, (scaled * Int.MAX_VALUE).toInt())
            }
            else -> for (index in 0 until count) {
                val scaled = (samples[index] * gain).coerceIn(-1f, 1f)
                // Truncate the way the original converter did; -1.0 maps to -32767.
                val value = (scaled * 32_767f).toInt()
                val at = index * 2
                out[at] = value.toByte()
                out[at + 1] = (value shr 8).toByte()
            }
        }
    }

    private fun writeIntLe(buffer: ByteArray, at: Int, value: Int) {
        buffer[at] = value.toByte()
        buffer[at + 1] = (value shr 8).toByte()
        buffer[at + 2] = (value shr 16).toByte()
        buffer[at + 3] = (value shr 24).toByte()
    }

    /** Interleaved sample values to whole frames for [channels]. */
    fun framesForSamples(count: Int, channels: Int): Int = count / channels.coerceAtLeast(1)

    /** Bytes represented by [frames] in [format]. */
    fun bytesForFrames(frames: Int, format: DesktopPcmFormat): Int = frames * format.frameBytes
}
