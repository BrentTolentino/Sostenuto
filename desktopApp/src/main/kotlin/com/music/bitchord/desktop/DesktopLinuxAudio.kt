package com.music.bitchord.desktop

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.LongByReference
import com.sun.jna.ptr.PointerByReference
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/** A card row parsed from `/proc/asound/cards`. */
internal data class LinuxSoundCard(
    val index: Int,
    val cardId: String,
    val driver: String,
    val name: String,
)

/** A playback device row parsed from `/proc/asound/pcm`. */
internal data class LinuxPcmEntry(
    val cardIndex: Int,
    val device: Int,
    val name: String,
)

/** Outcome of opening and configuring one ALSA PCM. */
internal sealed interface LinuxPcmOpenResult {
    data class Opened(val pcm: Any) : LinuxPcmOpenResult
    data class Failed(val code: Int, val message: String) : LinuxPcmOpenResult
}

/**
 * The small ALSA surface the direct backend uses. Keeping it behind an interface lets the
 * lifecycle, recovery and paused-drain rules be unit-tested without a sound card or libasound.
 */
internal interface LinuxPcmBackend {
    fun open(deviceId: String, format: Int, channels: Int, rate: Int): LinuxPcmOpenResult
    fun write(pcm: Any, buffer: ByteArray, frames: Long): Long
    fun recover(pcm: Any, err: Int, silent: Int): Int
    fun prepare(pcm: Any): Int
    fun start(pcm: Any): Int
    fun drop(pcm: Any): Int
    fun drain(pcm: Any): Int
    fun pause(pcm: Any, enable: Int): Int
    fun delay(pcm: Any): Long
    fun availUpdate(pcm: Any): Long
    fun close(pcm: Any): Int
    fun strerror(err: Int): String
}

/**
 * Pure playback clock for one ALSA PCM handle.
 *
 * [renderedBase] counts frames from previous epochs, [writtenFrames] counts frames queued in the
 * current epoch and `snd_pcm_delay` says how many of those are still in the ring. Not
 * thread-safe: [DesktopLinuxAudio.Handle] serialises every access.
 */
internal class LinuxPcmClock {
    private var renderedBase = 0L
    private var writtenFrames = 0L

    fun onWritten(frames: Long) {
        if (frames > 0) writtenFrames += frames
    }

    fun framesPlayed(delay: Long): Long {
        val pending = delay.coerceAtLeast(0L)
        return renderedBase + (writtenFrames - pending).coerceIn(0L, writtenFrames)
    }

    fun onUnderrunRecover() {
        renderedBase = framesPlayed(0L)
        writtenFrames = 0L
    }

    fun onFlush(delay: Long = 0L) {
        renderedBase = framesPlayed(delay)
        writtenFrames = 0L
    }
}

/** Successful direct open, with the handle the sink writes to. */
internal data class OpenedDirect(
    val handle: DesktopLinuxAudio.Handle,
    val format: DesktopPcmFormat,
    val exact: Boolean,
)

/**
 * Linux direct ALSA playback over JNA, plus the pure `/proc/asound` device enumeration used by
 * the output picker. The system mixer (Java Sound) remains the default and the fallback.
 */
internal object DesktopLinuxAudio {

    internal const val SND_PCM_FORMAT_S16_LE = 2
    internal const val SND_PCM_FORMAT_FLOAT_LE = 14
    internal const val SND_PCM_ACCESS_RW_INTERLEAVED = 3
    internal const val LATENCY_US = 200_000
    internal const val MAX_DEVICE_INDEX = 31

    private const val STREAM_PLAYBACK = 0
    private const val MODE_BLOCKING = 0
    private const val MAX_DEVICE_ID_LENGTH = 160
    private const val MAX_RECOVER_ATTEMPTS = 4
    private const val CARDS = "/proc/asound/cards"
    private const val PCMS = "/proc/asound/pcm"

    private val directDeviceId = Regex("hw:CARD=[A-Za-z0-9_]+,DEV=(\\d+)")
    private val cardLine = Regex("""^\s*(\d+)\s+\[([^\]]*)]\s*:\s*(.*)$""")
    private val cardIdPattern = Regex("[A-Za-z0-9_]+")
    private val pcmLine = Regex("""^\s*(\d+)-(\d+)\s*:\s*(.*)$""")
    private val playbackSegment = Regex("""playback\s+([1-9]\d*)""")

    private val cardsReadLogged = AtomicBoolean(false)
    private val pcmsReadLogged = AtomicBoolean(false)

    private interface LibAsound : Library {
        fun snd_pcm_open(ppcm: PointerByReference, name: String, stream: Int, mode: Int): Int
        fun snd_pcm_set_params(
            pcm: Pointer,
            format: Int,
            access: Int,
            channels: Int,
            rate: Int,
            softResample: Int,
            latencyUs: Int,
        ): Int
        fun snd_pcm_writei(pcm: Pointer, buffer: ByteArray, frames: Long): Long
        fun snd_pcm_recover(pcm: Pointer, err: Int, silent: Int): Int
        fun snd_pcm_prepare(pcm: Pointer): Int
        fun snd_pcm_start(pcm: Pointer): Int
        fun snd_pcm_drop(pcm: Pointer): Int
        fun snd_pcm_drain(pcm: Pointer): Int
        fun snd_pcm_pause(pcm: Pointer, enable: Int): Int
        fun snd_pcm_delay(pcm: Pointer, delayp: LongByReference): Int
        fun snd_pcm_avail_update(pcm: Pointer): Long
        fun snd_pcm_close(pcm: Pointer): Int
        fun snd_strerror(errnum: Int): String
    }

    private object JnaLinuxPcmBackend : LinuxPcmBackend {
        private val lib: LibAsound? by lazy {
            runCatching { Native.load("asound", LibAsound::class.java) }.getOrNull()
        }

        override fun open(
            deviceId: String,
            format: Int,
            channels: Int,
            rate: Int,
        ): LinuxPcmOpenResult {
            val alsa = lib ?: return LinuxPcmOpenResult.Failed(-1, "libasound unavailable")
            return runCatching<LinuxPcmOpenResult> {
                val reference = PointerByReference()
                val opened = alsa.snd_pcm_open(reference, deviceId, STREAM_PLAYBACK, MODE_BLOCKING)
                if (opened < 0) {
                    return@runCatching LinuxPcmOpenResult.Failed(opened, errorText(alsa, opened))
                }
                val pcm = reference.value
                    ?: return@runCatching LinuxPcmOpenResult.Failed(-1, "ALSA returned no handle")
                val configured = alsa.snd_pcm_set_params(
                    pcm,
                    format,
                    SND_PCM_ACCESS_RW_INTERLEAVED,
                    channels,
                    rate,
                    0,
                    LATENCY_US,
                )
                if (configured < 0) {
                    runCatching { alsa.snd_pcm_close(pcm) }
                    return@runCatching LinuxPcmOpenResult.Failed(configured, errorText(alsa, configured))
                }
                LinuxPcmOpenResult.Opened(pcm)
            }.getOrElse { failure ->
                LinuxPcmOpenResult.Failed(-1, failure.message ?: failure::class.java.simpleName)
            }
        }

        override fun write(pcm: Any, buffer: ByteArray, frames: Long): Long {
            val alsa = lib ?: return -1L
            return runCatching { alsa.snd_pcm_writei(pointer(pcm), buffer, frames) }.getOrDefault(-1L)
        }

        override fun recover(pcm: Any, err: Int, silent: Int): Int {
            val alsa = lib ?: return -1
            return runCatching { alsa.snd_pcm_recover(pointer(pcm), err, silent) }.getOrDefault(-1)
        }

        override fun prepare(pcm: Any): Int = intCall { it.snd_pcm_prepare(pointer(pcm)) }

        override fun start(pcm: Any): Int = intCall { it.snd_pcm_start(pointer(pcm)) }

        override fun drop(pcm: Any): Int = intCall { it.snd_pcm_drop(pointer(pcm)) }

        override fun drain(pcm: Any): Int = intCall { it.snd_pcm_drain(pointer(pcm)) }

        override fun pause(pcm: Any, enable: Int): Int =
            intCall { it.snd_pcm_pause(pointer(pcm), enable) }

        override fun delay(pcm: Any): Long {
            val alsa = lib ?: return -1L
            return runCatching {
                val reference = LongByReference()
                val result = alsa.snd_pcm_delay(pointer(pcm), reference)
                if (result < 0) -1L else reference.value
            }.getOrDefault(-1L)
        }

        override fun availUpdate(pcm: Any): Long {
            val alsa = lib ?: return -1L
            return runCatching { alsa.snd_pcm_avail_update(pointer(pcm)) }.getOrDefault(-1L)
        }

        override fun close(pcm: Any): Int = intCall { it.snd_pcm_close(pointer(pcm)) }

        override fun strerror(err: Int): String {
            val alsa = lib ?: return "error $err"
            return errorText(alsa, err)
        }

        private fun intCall(call: (LibAsound) -> Int): Int {
            val alsa = lib ?: return -1
            return runCatching { call(alsa) }.getOrDefault(-1)
        }

        private fun pointer(pcm: Any): Pointer = pcm as Pointer

        private fun errorText(alsa: LibAsound, err: Int): String =
            runCatching { alsa.snd_strerror(err) }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: "error $err"
    }

    /** One open ALSA PCM with its clock, recovery and pause state. */
    internal class Handle internal constructor(
        initialPcm: Any,
        private val backend: LinuxPcmBackend,
        val format: DesktopPcmFormat,
        val exact: Boolean,
        val deviceId: String,
        private val clock: LinuxPcmClock = LinuxPcmClock(),
        private val nowNanos: () -> Long = System::nanoTime,
    ) {
        /**
         * One lock serialises every native ALSA call on this handle. A blocking write can hold
         * it for at most one buffer (about the 200 ms latency requested at open), so [close]
         * waits no longer than that before dropping and closing the PCM.
         */
        private val lock = Any()
        private var pcm: Any? = initialPcm
        private var paused = false
        private var pauseUnsupported = false
        private var lostSince: Long? = null

        val isOpen: Boolean get() = synchronized(lock) { pcm != null }

        /**
         * Writes [frames] whole interleaved frames from [buffer]. Returns the number of frames
         * written, or -1 when the device has failed and the engine should see it as lost.
         */
        fun write(buffer: ByteArray, frames: Int): Int = synchronized(lock) {
            val active = pcm ?: return@synchronized -1
            if (frames <= 0) return@synchronized 0
            val frameBytes = format.frameBytes
            val totalBytes = frames * frameBytes
            if (frameBytes <= 0 || buffer.size < totalBytes) {
                DesktopTrackLog.log("ALSA direct write rejected: buffer too small")
                return@synchronized -1
            }
            var written = 0
            var recoveries = 0
            while (written < frames) {
                val remaining = frames - written
                val offsetBytes = written * frameBytes
                val slice = if (offsetBytes == 0 && buffer.size >= totalBytes) {
                    buffer
                } else {
                    buffer.copyOfRange(offsetBytes, totalBytes)
                }
                val accepted = runCatching {
                    backend.write(active, slice, remaining.toLong())
                }.getOrDefault(-1L)
                if (accepted < 0) {
                    val error = accepted.toInt()
                    if (recoveries >= MAX_RECOVER_ATTEMPTS) {
                        markLostLocked()
                        DesktopTrackLog.log(
                            "ALSA direct write failed after $MAX_RECOVER_ATTEMPTS recoveries: " +
                                safeError(error),
                        )
                        return@synchronized -1
                    }
                    val recovered = runCatching { backend.recover(active, error, 1) }.getOrDefault(-1)
                    if (recovered != 0) {
                        markLostLocked()
                        DesktopTrackLog.log(
                            "ALSA direct write failed: ${safeError(error)}; " +
                                "recover: ${safeError(recovered)}",
                        )
                        return@synchronized -1
                    }
                    recoveries++
                    clock.onUnderrunRecover()
                    continue
                }
                if (accepted == 0L) {
                    if (recoveries >= MAX_RECOVER_ATTEMPTS) {
                        markLostLocked()
                        DesktopTrackLog.log(
                            "ALSA direct write made no progress after $MAX_RECOVER_ATTEMPTS retries",
                        )
                        return@synchronized -1
                    }
                    recoveries++
                    runCatching { backend.prepare(active) }
                    runCatching { backend.start(active) }
                    clock.onUnderrunRecover()
                    continue
                }
                val take = accepted.coerceAtMost(remaining.toLong()).toInt()
                written += take
                clock.onWritten(take.toLong())
                clearLostLocked()
            }
            written
        }

        fun framesPlayed(): Long = synchronized(lock) {
            val active = pcm ?: return@synchronized clock.framesPlayed(0L)
            clock.framesPlayed(readDelayLocked(active))
        }

        /** 0 while healthy; elapsed milliseconds since the first write failure while lost. */
        fun lostMillis(): Long = synchronized(lock) {
            val since = lostSince ?: return@synchronized 0L
            (nowNanos() - since).coerceAtLeast(0L) / 1_000_000L
        }

        fun pause() {
            synchronized(lock) {
                val active = pcm ?: return
                if (paused) return
                paused = true
                if (pauseUnsupported) return
                val result = runCatching { backend.pause(active, 1) }.getOrDefault(-1)
                if (result < 0) {
                    pauseUnsupported = true
                    DesktopTrackLog.log(
                        "ALSA pause unavailable (${safeError(result)}); stopping writes while paused",
                    )
                }
            }
        }

        fun resume() {
            synchronized(lock) {
                val active = pcm ?: return
                if (!paused) return
                if (pauseUnsupported) {
                    val prepared = runCatching { backend.prepare(active) }.getOrDefault(-1)
                    if (prepared >= 0) {
                        runCatching { backend.start(active) }
                    } else {
                        DesktopTrackLog.log("ALSA resume prepare failed: ${safeError(prepared)}")
                    }
                } else {
                    val result = runCatching { backend.pause(active, 0) }.getOrDefault(-1)
                    if (result < 0) {
                        DesktopTrackLog.log("ALSA resume failed: ${safeError(result)}")
                    }
                }
                paused = false
            }
        }

        fun flush() {
            synchronized(lock) {
                val active = pcm ?: return
                clock.onFlush(readDelayLocked(active))
                val dropped = runCatching { backend.drop(active) }.getOrDefault(-1)
                if (dropped < 0) {
                    DesktopTrackLog.log("ALSA flush drop failed: ${safeError(dropped)}")
                }
                val prepared = runCatching { backend.prepare(active) }.getOrDefault(-1)
                if (prepared < 0) {
                    DesktopTrackLog.log("ALSA flush prepare failed: ${safeError(prepared)}")
                } else {
                    runCatching { backend.start(active) }
                }
            }
        }

        fun drain() {
            synchronized(lock) {
                val active = pcm ?: return
                if (paused) {
                    // snd_pcm_drain blocks until the ring empties, which cannot happen while the
                    // stream is paused (including the natural-underrun pause fallback).
                    clock.onFlush(readDelayLocked(active))
                    runCatching { backend.drop(active) }
                    DesktopTrackLog.log("ALSA drain skipped while paused; dropped queued audio")
                    return
                }
                val drained = runCatching { backend.drain(active) }.getOrDefault(-1)
                if (drained < 0) {
                    DesktopTrackLog.log("ALSA drain failed: ${safeError(drained)}")
                }
                val prepared = runCatching { backend.prepare(active) }.getOrDefault(-1)
                if (prepared < 0) {
                    DesktopTrackLog.log("ALSA drain prepare failed: ${safeError(prepared)}")
                }
            }
        }

        fun close() {
            synchronized(lock) {
                val active = pcm ?: return
                pcm = null
                paused = false
                pauseUnsupported = false
                lostSince = null
                runCatching { backend.drop(active) }
                runCatching { backend.close(active) }
            }
        }

        private fun readDelayLocked(active: Any): Long =
            runCatching { backend.delay(active) }.getOrDefault(-1L).coerceAtLeast(0L)

        private fun markLostLocked() {
            if (lostSince == null) lostSince = nowNanos()
        }

        private fun clearLostLocked() {
            lostSince = null
        }

        private fun safeError(code: Int): String =
            runCatching { backend.strerror(code) }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: "error $code"
    }

    /** Maps the two formats the engine requests onto ALSA's format ids; rejects the rest. */
    internal fun alsaFormatFor(format: DesktopPcmFormat): Int? = when {
        !format.isFloat && format.bytesPerSample == 2 -> SND_PCM_FORMAT_S16_LE
        format.isFloat && format.bytesPerSample == 4 -> SND_PCM_FORMAT_FLOAT_LE
        else -> null
    }

    /**
     * Validates the persisted selection before it becomes an ALSA PCM name. Only hardware device
     * names generated by [directDevices] are accepted; `default`, `null`, `plug:...`, paths and
     * shell metacharacters never reach libasound.
     */
    fun isDirectDeviceId(id: String): Boolean {
        if (id.isEmpty() || id.length > MAX_DEVICE_ID_LENGTH) return false
        if (id.any { it.isWhitespace() }) return false
        val match = directDeviceId.matchEntire(id) ?: return false
        val device = match.groupValues[1].toIntOrNull() ?: return false
        return device in 0..MAX_DEVICE_INDEX
    }

    /**
     * Opens a direct PCM for [requested]. Only the requested format/rate/channels are tried with
     * soft resampling off; a refused `FLOAT_LE` request gets one retry as `S16_LE` at the same
     * rate and channel count and is marked non-exact.
     */
    internal fun openHandle(
        deviceId: String,
        requested: DesktopPcmFormat,
        backend: LinuxPcmBackend = JnaLinuxPcmBackend,
        nowNanos: () -> Long = System::nanoTime,
    ): Result<OpenedDirect> {
        if (!isDirectDeviceId(deviceId)) {
            DesktopTrackLog.log("ALSA direct rejected: invalid device id")
            return Result.failure(IllegalArgumentException("invalid ALSA device id"))
        }
        val requestedAlsa = alsaFormatFor(requested)
        if (requestedAlsa == null || requested.sampleRate <= 0 || requested.channels <= 0) {
            DesktopTrackLog.log("ALSA direct rejected: unsupported format")
            return Result.failure(IllegalArgumentException("unsupported format"))
        }
        val first = attemptOpen(
            backend,
            deviceId,
            requestedAlsa,
            requested.channels,
            requested.sampleRate,
        )
        if (first is LinuxPcmOpenResult.Opened) {
            return Result.success(
                openedDirect(first.pcm, backend, requested, exact = true, deviceId, requested, nowNanos),
            )
        }
        val firstFailure = first as LinuxPcmOpenResult.Failed
        if (requested.isFloat && requested.bytesPerSample == 4) {
            val fallback = requested.copy(bytesPerSample = 2, isFloat = false)
            val second = attemptOpen(
                backend,
                deviceId,
                SND_PCM_FORMAT_S16_LE,
                requested.channels,
                requested.sampleRate,
            )
            if (second is LinuxPcmOpenResult.Opened) {
                DesktopTrackLog.log(
                    "ALSA direct opened $deviceId as 16-bit PCM at the same rate after float was " +
                        "refused: ${firstFailure.message}",
                )
                return Result.success(
                    openedDirect(second.pcm, backend, fallback, exact = false, deviceId, requested, nowNanos),
                )
            }
            val secondFailure = second as LinuxPcmOpenResult.Failed
            val message = "${firstFailure.message}; S16 retry failed: ${secondFailure.message}"
            DesktopTrackLog.log("ALSA direct open failed for $deviceId: $message")
            return Result.failure(IllegalStateException(message))
        }
        DesktopTrackLog.log("ALSA direct open failed for $deviceId: ${firstFailure.message}")
        return Result.failure(IllegalStateException(firstFailure.message))
    }

    /** Contract-shaped form returning only the accepted format. */
    fun openDirect(deviceId: String, requested: DesktopPcmFormat): Result<DesktopPcmFormat> =
        openHandle(deviceId, requested).map { it.format }

    private fun attemptOpen(
        backend: LinuxPcmBackend,
        deviceId: String,
        format: Int,
        channels: Int,
        rate: Int,
    ): LinuxPcmOpenResult = runCatching {
        backend.open(deviceId, format, channels, rate)
    }.getOrElse { failure ->
        LinuxPcmOpenResult.Failed(-1, failure.message ?: failure::class.java.simpleName)
    }

    private fun openedDirect(
        pcm: Any,
        backend: LinuxPcmBackend,
        accepted: DesktopPcmFormat,
        exact: Boolean,
        deviceId: String,
        requested: DesktopPcmFormat,
        nowNanos: () -> Long,
    ): OpenedDirect {
        val trulyExact = exact && accepted == requested
        val handle = Handle(
            initialPcm = pcm,
            backend = backend,
            format = accepted,
            exact = trulyExact,
            deviceId = deviceId,
            clock = LinuxPcmClock(),
            nowNanos = nowNanos,
        )
        return OpenedDirect(handle, accepted, trulyExact)
    }

    /** Parses `/proc/asound/cards`, tolerating continuation lines and rejecting malformed rows. */
    internal fun parseCards(text: String): List<LinuxSoundCard> {
        val cards = mutableListOf<LinuxSoundCard>()
        var pending: CardDraft? = null
        fun finish() {
            val draft = pending ?: return
            val name = draft.name.ifBlank { draft.cardId }
            cards.add(LinuxSoundCard(draft.index, draft.cardId, draft.driver, name))
            pending = null
        }
        for (raw in text.lineSequence()) {
            val line = raw.trimEnd()
            val match = cardLine.matchEntire(line)
            if (match != null) {
                finish()
                val index = match.groupValues[1].toIntOrNull() ?: continue
                val cardId = match.groupValues[2].trim()
                if (!cardIdPattern.matches(cardId)) continue
                val rest = match.groupValues[3].trim()
                val dash = rest.indexOf(" - ")
                val driver: String
                val name: String
                if (dash >= 0) {
                    driver = rest.substring(0, dash).trim()
                    name = rest.substring(dash + 3).trim()
                } else {
                    driver = rest
                    name = ""
                }
                pending = CardDraft(index, cardId, driver, name)
            } else if (pending != null && line.isNotBlank() && raw.firstOrNull()?.isWhitespace() == true) {
                val continuation = line.trim()
                val draft = pending
                if (draft != null && draft.name.isEmpty()) draft.name = continuation
            }
        }
        finish()
        return cards
    }

    /** Parses `/proc/asound/pcm`, keeping only rows that offer playback. */
    internal fun parsePcms(text: String): List<LinuxPcmEntry> {
        val entries = mutableListOf<LinuxPcmEntry>()
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            val match = pcmLine.matchEntire(line) ?: continue
            val cardIndex = match.groupValues[1].toIntOrNull() ?: continue
            val device = match.groupValues[2].toIntOrNull() ?: continue
            if (device !in 0..MAX_DEVICE_INDEX) continue
            val segments = match.groupValues[3].split(':').map { it.trim() }
            val pcmName = segments.firstOrNull().orEmpty()
            val plays = segments.drop(1).any { playbackSegment.matches(it) }
            if (!plays) continue
            entries.add(LinuxPcmEntry(cardIndex, device, pcmName))
        }
        return entries
    }

    /** Joins cards and their playback PCMs into picker entries, synthesizing DEV=0 when absent. */
    internal fun mergeDevices(
        cards: List<LinuxSoundCard>,
        pcms: List<LinuxPcmEntry>,
    ): List<DesktopAudioDevice> {
        val devices = mutableListOf<DesktopAudioDevice>()
        val seen = mutableSetOf<String>()
        for (card in cards) {
            val playback = pcms.filter { it.cardIndex == card.index }
            if (playback.isEmpty()) {
                val id = "hw:CARD=${card.cardId},DEV=0"
                if (seen.add(id)) {
                    devices.add(DesktopAudioDevice(id, card.name, card.driver))
                }
                continue
            }
            for (pcm in playback) {
                val id = "hw:CARD=${card.cardId},DEV=${pcm.device}"
                if (!seen.add(id)) continue
                val label = if (pcm.name.isBlank()) card.name else "${card.name} — ${pcm.name}"
                devices.add(DesktopAudioDevice(id, label, card.driver))
            }
        }
        return devices
    }

    /** Maps an ALSA driver name onto the bus vocabulary the pipeline already understands. */
    internal fun busForDriver(driver: String): String? {
        val trimmed = driver.trim()
        if (trimmed.isEmpty()) return null
        val lower = trimmed.lowercase()
        return when {
            trimmed.startsWith("USB-Audio", ignoreCase = true) -> "USB"
            lower.contains("bluetooth") || lower.contains("bt") -> "BTH"
            trimmed.startsWith("HDA-Intel", ignoreCase = true) -> "HDAUDIO"
            else -> null
        }
    }

    /** Reads both proc files and returns the hardware devices; never throws. */
    fun directDevices(): List<DesktopAudioDevice> = runCatching {
        val cards = readProc(CARDS, "cards", cardsReadLogged)
        if (cards.isBlank()) return@runCatching emptyList()
        val pcms = readProc(PCMS, "pcm", pcmsReadLogged)
        mergeDevices(parseCards(cards), parsePcms(pcms))
    }.getOrElse { failure ->
        DesktopTrackLog.log(
            "ALSA device enumeration failed: ${failure.message ?: failure::class.java.simpleName}",
        )
        emptyList()
    }

    private fun readProc(path: String, label: String, logged: AtomicBoolean): String =
        runCatching { File(path).readText() }.getOrElse { failure ->
            if (logged.compareAndSet(false, true)) {
                DesktopTrackLog.log(
                    "ALSA $label unreadable ($path): " +
                        (failure.message ?: failure::class.java.simpleName),
                )
            }
            ""
        }

    private class CardDraft(
        val index: Int,
        val cardId: String,
        val driver: String,
        var name: String,
    )
}
