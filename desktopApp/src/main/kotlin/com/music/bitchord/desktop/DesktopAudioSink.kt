package com.music.bitchord.desktop

import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine

/** The speakers, and the negotiation to reach them. */
internal class DesktopAudioSink {

    private var line: SourceDataLine? = null

    /** Direct ALSA handle on Linux, when a hardware device opened instead of the mixer. */
    @Volatile
    private var linuxHandle: DesktopLinuxAudio.Handle? = null
    @Volatile
    private var linuxExact = false
    @Volatile
    private var linuxDeviceId: String? = null

    /** True while the Windows shared-mode sink owns the output instead of Java Sound. */
    private var windowsOutput = false

    private var windowsBufferBytes = 0

    /** The native rebuild count last logged; see [DesktopWindowsAudio.rebuilds]. */
    private var rebuildsSeen = 0

    /** Underruns last logged, and when; see [DesktopWindowsAudio.underruns]. */
    private var underrunsSeen = 0
    private var underrunLoggedAt = 0L

    /** The selection for which [line] was opened, including the blank system-default choice. */
    private var openedForSelection: String? = null

    /** Reused conversion buffer; only the playback thread touches it. */
    private var staging = ByteArray(0)

    /** Kept short: enough to distinguish real samples from a pipeline producing silence. */
    private var diagnosticBlocks = 0

    /** The format the mixer accepted, valid once [open] has succeeded. */
    var format: DesktopPcmFormat = DesktopPcmFormat(44_100, 2, 2)
        private set

    /** Playback gain, applied to the samples rather than to a mixer control. */
    @Volatile
    var gain: Float = 1f

    val isOpen: Boolean get() = windowsOutput || linuxHandle != null || line != null

    /** Which output path the samples take, for the pipeline readout. */
    val outputApi: String? get() = when {
        // Shared mode: Windows mixes this with every other app and may convert or process it.
        windowsOutput -> "Windows mixer (shared)"
        linuxHandle != null -> "ALSA hardware (direct)"
        line != null -> if (DesktopPlatform.isLinux) "System mixer (PipeWire/PulseAudio)" else "Java Sound"
        else -> null
    }

    /** True while a Linux hw: device owns the output rather than the system mixer. */
    val directTransportActive: Boolean get() = linuxHandle != null

    /** True when the direct device accepted the exact requested format, rate and channels. */
    val directTransportExact: Boolean get() = linuxHandle != null && linuxExact

    /** Friendly name of the direct transport for the pipeline readout, if any. */
    val transportDescription: String? get() = if (linuxHandle != null) "ALSA Direct" else null

    /** Whether the live line already belongs to the choice currently shown in the player. */
    fun isUsingSelection(id: String): Boolean = isOpen && openedForSelection == id

    /** Opens the best line the mixer will give for [requested]. */
    fun open(requested: DesktopPcmFormat): Result<DesktopPcmFormat> = runCatching {
        val selectedDevice = DesktopAudioDevices.selected.value
        if (DesktopPlatform.isWindows) {
            val native = DesktopWindowsAudio.open(selectedDevice, requested)
            if (native.isSuccess) {
                val previous = line
                line = null
                windowsOutput = true
                windowsBufferBytes = native.getOrThrow()
                // Read live from the native side instead: it moves the stream itself when the
                // Windows default changes or a chosen device is unplugged.
                openedOn = null
                openedForSelection = selectedDevice
                format = requested
                diagnosticBlocks = 0
                closeLine(previous)
                DesktopTrackLog.log(
                    "audio output opened: ${deviceName ?: "Windows system default"} · " +
                        "${requested.sampleRate} Hz · ${requested.channels} ch · WASAPI shared",
                )
                return@runCatching requested
            }
            DesktopTrackLog.log("WASAPI output unavailable; trying Java Sound: ${native.exceptionOrNull()?.message}")
        }

        if (DesktopPlatform.isLinux && DesktopLinuxAudio.isDirectDeviceId(selectedDevice)) {
            // ALSA hw: cannot be opened twice by the same stream, so a re-open for the same
            // device releases the old handle before asking for the replacement.
            if (linuxHandle != null && linuxDeviceId == selectedDevice) {
                closeDirectHandle()
            }
            val direct = DesktopLinuxAudio.openHandle(selectedDevice, requested)
            if (direct.isSuccess) {
                val opened = direct.getOrThrow()
                val previousLine = line
                val previousHandle = linuxHandle
                line = null
                openedOn = null
                linuxHandle = opened.handle
                linuxExact = opened.exact
                linuxDeviceId = selectedDevice
                format = opened.format
                openedForSelection = selectedDevice
                diagnosticBlocks = 0
                if (previousHandle != null && previousHandle !== opened.handle) previousHandle.close()
                closeLine(previousLine)
                DesktopTrackLog.log(
                    "audio output opened: ${deviceName ?: selectedDevice} · " +
                        "${opened.format.sampleRate} Hz · ${opened.format.channels} ch · " +
                        "ALSA hardware (direct)" +
                        (if (opened.exact) "" else " (16-bit fallback)"),
                )
                return@runCatching opened.format
            }
            DesktopTrackLog.log(
                "ALSA direct unavailable: ${direct.exceptionOrNull()?.message ?: "unknown error"}; " +
                    "using system mixer",
            )
        }

        if (windowsOutput) {
            DesktopWindowsAudio.close()
            windowsOutput = false
            windowsBufferBytes = 0
        }
        val ladder = buildList {
            add(requested)
            if (requested.isFloat) add(requested.copy(bytesPerSample = 2, isFloat = false))
            // A device that will not take the source's own rate is rare, but a 44.1k-only or
            // 48k-only card does exist and silence is not the right answer for it.
            for (rate in intArrayOf(48_000, 44_100)) {
                if (rate != requested.sampleRate) {
                    add(requested.copy(sampleRate = rate))
                    add(requested.copy(sampleRate = rate, bytesPerSample = 2, isFloat = false))
                }
            }
            if (requested.channels != 2) add(requested.copy(channels = 2, bytesPerSample = 2, isFloat = false))
        }

        // The chosen device, when there is one and it is still plugged in; otherwise whatever the
        // system calls the default.
        val mixer = DesktopAudioDevices.mixerFor(selectedDevice)
        val supports: (DesktopPcmFormat) -> Boolean = { candidate ->
            if (mixer == null) {
                AudioSystem.isLineSupported(infoFor(candidate))
            } else {
                runCatching { mixer.isLineSupported(infoFor(candidate)) }.getOrDefault(false)
            }
        }
        val accepted = ladder.firstOrNull(supports)
            ?: error("no audio line for any supported format")

        val opened = if (mixer == null) {
            AudioSystem.getLine(infoFor(accepted)) as SourceDataLine
        } else {
            mixer.getLine(infoFor(accepted)) as SourceDataLine
        }
        try {
            // Roughly a fifth of a second in the device's hands.
            opened.open(accepted.toAudioFormat(), accepted.byteRate / 5)
            opened.start()
        } catch (failure: Throwable) {
            runCatching { opened.close() }
            throw failure
        }

        // Do not tear down the working route until its replacement is known to have opened. A
        // Bluetooth device can disappear between enumeration and this call; that must not turn a
        // failed switch into silent playback on every other device too.
        val previous = line
        val previousHandle = linuxHandle
        line = opened
        linuxHandle = null
        linuxExact = false
        linuxDeviceId = null
        openedOn = mixer?.mixerInfo?.name
        openedForSelection = selectedDevice
        format = accepted
        diagnosticBlocks = 0
        closeLine(previous)
        previousHandle?.close()
        DesktopTrackLog.log(
            "audio output opened: ${deviceName ?: "system default"} · " +
                "${accepted.sampleRate} Hz · ${accepted.channels} ch · " +
                (if (accepted.isFloat) "32-bit float" else "${accepted.bytesPerSample * 8}-bit PCM"),
        )
        accepted
    }

    /**
     * What the samples are actually being written to.
     *
     * The mixer's own name, not `lineInfo`, which describes the line's capabilities — "interface
     * SourceDataLine supporting 36 audio formats" is not a device.
     */
    val deviceName: String?
        get() = runCatching {
            when {
                windowsOutput -> DesktopWindowsAudio.deviceName()
                linuxHandle != null -> directDevice()?.name
                else -> line?.let {
                    openedOn ?: AudioSystem.getMixer(null).mixerInfo?.name?.takeIf(String::isNotBlank)
                }
            }
        }.getOrNull()

    /** How Windows reaches the device; see [DesktopWindowsAudio.deviceBus]. */
    val deviceBus: String?
        get() = when {
            windowsOutput -> DesktopWindowsAudio.deviceBus()
            linuxHandle != null -> directDevice()?.let { DesktopLinuxAudio.busForDriver(it.description) }
            else -> null
        }

    /** The device's own format, past the Windows mixer; see [DesktopWindowsAudio.deviceFormat]. */
    val deviceFormat: DesktopWindowsAudio.DeviceFormat?
        get() = if (windowsOutput) runCatching { DesktopWindowsAudio.deviceFormat() }.getOrNull() else null

    /** The mixer this line was actually opened on, when it was not the system default. */
    private var openedOn: String? = null

    /** How much audio the device is holding, in bytes; 0 before the line is open. */
    val bufferBytes: Int
        get() = when {
            windowsOutput -> windowsBufferBytes
            linuxHandle != null -> format.byteRate / 5
            else -> runCatching { line?.bufferSize ?: 0 }.getOrDefault(0)
        }

    /** Writes [count] interleaved samples, blocking until the device takes them. */
    fun write(samples: FloatArray, count: Int): Int {
        val direct = linuxHandle
        if (direct != null) {
            if (count <= 0) return 0
            val current = format
            val bytes = count * current.bytesPerSample
            if (staging.size < bytes) staging = ByteArray(bytes)
            val out = staging
            DesktopPcmConverter.fill(samples, count, gain, out, current)
            val frames = DesktopPcmConverter.framesForSamples(count, current.channels)
            val writtenFrames = direct.write(out, frames)
            // The engine advances its own frame count and watches lostMillis; 0 is its
            // zero-progress return for a write the backend could not accept.
            if (writtenFrames < 0) return 0
            val written = DesktopPcmConverter.bytesForFrames(writtenFrames, current)
            diagnose(samples, count, written)
            return written
        }
        if (windowsOutput) {
            val written = DesktopWindowsAudio.write(samples, count, gain)
            val rebuilt = DesktopWindowsAudio.rebuilds()
            if (rebuilt != rebuildsSeen) {
                rebuildsSeen = rebuilt
                DesktopTrackLog.log("audio output rebuilt after the device or its format changed ($rebuilt so far)")
            }
            val dry = DesktopWindowsAudio.underruns()
            // At most once a second, so a long stall is one line with its count, not hundreds.
            val now = System.nanoTime()
            if (dry != underrunsSeen && now - underrunLoggedAt >= 1_000_000_000L) {
                DesktopTrackLog.log("audio output ran dry ${dry - underrunsSeen}x — heard as a stutter ($dry so far)")
                underrunsSeen = dry
                underrunLoggedAt = now
            }
            diagnose(samples, count, written)
            return written
        }
        val target = line ?: return 0
        if (count <= 0) return 0
        val bytes = convert(samples, count)
        val written = target.write(bytes, 0, count * format.bytesPerSample)
        diagnose(samples, count, written)
        return written
    }

    private fun diagnose(samples: FloatArray, count: Int, written: Int) {
        if (diagnosticBlocks < DIAGNOSTIC_BLOCK_LIMIT) {
            diagnosticBlocks++
            val peak = (0 until minOf(count, samples.size)).maxOfOrNull { kotlin.math.abs(samples[it]) } ?: 0f
            if (peak > AUDIBLE_SIGNAL_FLOOR || diagnosticBlocks == DIAGNOSTIC_BLOCK_LIMIT) {
                DesktopTrackLog.log(
                    "audio output signal: peak=${"%.4f".format(java.util.Locale.ROOT, peak)} " +
                        "gain=${"%.2f".format(java.util.Locale.ROOT, gain)} wrote=$written bytes",
                )
                diagnosticBlocks = DIAGNOSTIC_BLOCK_LIMIT
            }
        }
    }

    /** Floats to whatever the device accepted, scaled by [gain]. */
    private fun convert(samples: FloatArray, count: Int): ByteArray {
        val current = format
        val volume = gain
        val bytes = count * current.bytesPerSample
        if (staging.size < bytes) staging = ByteArray(bytes)
        val out = staging
        DesktopPcmConverter.fill(samples, count, volume, out, current)
        return out
    }

    /** How long the output has had nowhere to play, in ms; 0 while it is working. */
    val lostMillis: Long
        get() {
            val direct = linuxHandle
            return when {
                windowsOutput -> DesktopWindowsAudio.lostMillis()
                direct != null -> direct.lostMillis()
                else -> 0L
            }
        }

    /** Frames the device has actually rendered — the honest playback position. */
    fun framesPlayed(): Long {
        val direct = linuxHandle
        return when {
            windowsOutput -> DesktopWindowsAudio.framesPlayed()
            direct != null -> direct.framesPlayed()
            else -> line?.longFramePosition ?: 0L
        }
    }

    fun pause() {
        val direct = linuxHandle
        if (direct != null) direct.pause() else if (windowsOutput) DesktopWindowsAudio.pause() else line?.stop()
    }

    fun resume() {
        val direct = linuxHandle
        if (direct != null) direct.resume() else if (windowsOutput) DesktopWindowsAudio.resume() else line?.start()
    }

    /** Throws away what is queued, so a seek is heard at once. */
    fun flush() {
        val direct = linuxHandle
        if (direct != null) direct.flush() else if (windowsOutput) DesktopWindowsAudio.flush() else line?.flush()
    }

    /** Waits for the queue to finish, so the end of a track is not clipped. */
    fun drain() {
        val direct = linuxHandle
        if (direct != null) {
            direct.drain()
        } else if (windowsOutput) {
            DesktopWindowsAudio.drain()
        } else {
            runCatching { line?.drain() }
        }
    }

    fun close() {
        val direct = linuxHandle
        linuxHandle = null
        linuxExact = false
        linuxDeviceId = null
        if (windowsOutput) {
            DesktopWindowsAudio.close()
            windowsOutput = false
            windowsBufferBytes = 0
        }
        val target = line
        line = null
        openedOn = null
        openedForSelection = null
        diagnosticBlocks = 0
        direct?.close()
        closeLine(target)
    }

    private fun closeDirectHandle() {
        val old = linuxHandle
        linuxHandle = null
        linuxExact = false
        linuxDeviceId = null
        old?.close()
    }

    private fun directDevice(): DesktopAudioDevice? {
        val id = linuxDeviceId ?: return null
        return runCatching {
            DesktopLinuxAudio.directDevices().firstOrNull { it.id == id }
        }.getOrNull()
    }

    private fun closeLine(target: SourceDataLine?) {
        if (target == null) return
        runCatching {
            target.stop()
            target.flush()
            target.close()
        }
    }

    private fun infoFor(candidate: DesktopPcmFormat) =
        DataLine.Info(SourceDataLine::class.java, candidate.toAudioFormat())

    private companion object {
        const val DIAGNOSTIC_BLOCK_LIMIT = 50
        const val AUDIBLE_SIGNAL_FLOOR = 0.001f
    }
}

/** The same format in JavaSound's vocabulary. */
internal fun DesktopPcmFormat.toAudioFormat(): AudioFormat = AudioFormat(
    if (isFloat) AudioFormat.Encoding.PCM_FLOAT else AudioFormat.Encoding.PCM_SIGNED,
    sampleRate.toFloat(),
    bytesPerSample * 8,
    channels,
    frameBytes,
    sampleRate.toFloat(),
    false,
)
