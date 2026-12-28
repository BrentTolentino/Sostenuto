package com.music.bitchord.desktop

import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import org.bytedeco.ffmpeg.avformat.AVFormatContext
import org.bytedeco.ffmpeg.avutil.AVDictionary
import org.bytedeco.ffmpeg.global.avcodec.avcodec_get_name
import org.bytedeco.ffmpeg.global.avformat.avformat_close_input
import org.bytedeco.ffmpeg.global.avformat.avformat_open_input
import org.bytedeco.ffmpeg.global.avutil.AVMEDIA_TYPE_AUDIO
import org.bytedeco.ffmpeg.global.avutil.AV_DICT_IGNORE_SUFFIX
import org.bytedeco.ffmpeg.global.avutil.AV_LOG_ERROR
import org.bytedeco.ffmpeg.global.avutil.av_dict_get
import org.bytedeco.ffmpeg.global.avutil.av_log_set_level

/** What a local file's own tags and audio header say about it. Any field may be missing. */
internal data class DesktopLocalTagSet(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val track: Int? = null,
    val disc: Int? = null,
    val sampleRateHz: Int? = null,
    val bitsPerSample: Int? = null,
    val channels: Int? = null,
    val codec: String? = null,
    /** Release year from the file's date/year tag, for ordering an artist's albums by release. */
    val year: Int? = null,
)

/**
 * Reads a local file's tags and audio stream header with FFmpeg (the header only, no audio
 * decoded) and keeps them in a small cache file keyed by path, size and date, so a rescan opens
 * only new or changed files.
 */
internal object DesktopLocalTags {
    private val directory: Path by lazy {
        val cache = System.getenv("XDG_CACHE_HOME")?.takeIf(String::isNotBlank)
            ?: "${System.getProperty("user.home")}/.cache"
        Path.of(cache, DesktopDataHome.FOLDER, "local-tags").also { runCatching { Files.createDirectories(it) } }
    }

    private val fields = listOf("title", "artist", "album", "track", "disc")
    private val yearFields = listOf("date", "year", "originaldate", "original_year")

    /** Bumped when the cache gains fields, so old entries are read again instead of looking blank. */
    private const val CACHE_VERSION = "v3"

    /**
     * Never throws: a file FFmpeg can't open has no tags. [fresh] reads the file again rather than
     * trusting what was saved for it, for a full scan; only the saved copy is replaced.
     */
    fun forFile(audio: Path, size: Long, modified: Long, fresh: Boolean = false): DesktopLocalTagSet = runCatching {
        val cached = directory.resolve(key("$CACHE_VERSION|$audio|$size|$modified") + ".tags")
        val lines = if (!fresh && Files.isRegularFile(cached)) {
            Files.readAllLines(cached)
        } else {
            // A failed open is not cached: a transient unreadable file should be tried again.
            val values = read(audio) ?: return@runCatching DesktopLocalTagSet()
            save(cached, values)
            values
        }
        parse(lines)
    }.getOrDefault(DesktopLocalTagSet())

    private fun save(cached: Path, values: List<String>) {
        val temporary = runCatching { Files.createTempFile(directory, "tags", ".part") }.getOrNull() ?: return
        runCatching {
            Files.write(temporary, values)
            Files.move(temporary, cached, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        }.onFailure { runCatching { Files.deleteIfExists(temporary) } }
    }

    /**
     * One line per field in [fields] order, then sample rate, bit depth, channels, codec and
     * release year. Tabs and newlines can't occur in a line. Null when the file cannot be opened.
     */
    private fun read(audio: Path): List<String>? {
        av_log_set_level(AV_LOG_ERROR)
        val context = AVFormatContext(null)
        if (avformat_open_input(context, audio.toString(), null, null as AVDictionary?) < 0) return null
        try {
            // Tags sit on the container (MP3, FLAC, M4A) or, for Ogg/Opus, on the audio stream.
            val dictionaries = buildList {
                context.metadata()?.let(::add)
                for (i in 0 until context.nb_streams()) context.streams(i).metadata()?.let(::add)
            }
            val tagValues = fields.map { name ->
                dictionaries.firstNotNullOfOrNull { dictionary ->
                    av_dict_get(dictionary, name, null, AV_DICT_IGNORE_SUFFIX)
                        ?.takeIf { it.key()?.string?.equals(name, ignoreCase = true) == true }
                        ?.value()?.string?.trim()?.takeIf(String::isNotEmpty)
                }?.replace(Regex("[\\r\\n]+"), " ").orEmpty()
            }
            val audioStream = (0 until context.nb_streams())
                .map { context.streams(it).codecpar() }
                .firstOrNull { it.codec_type() == AVMEDIA_TYPE_AUDIO }
            val sampleRate = audioStream?.sample_rate()?.takeIf { it > 0 }
            val bits = audioStream?.bits_per_raw_sample()?.takeIf { it > 0 }
                ?: audioStream?.bits_per_coded_sample()?.takeIf { it > 0 }
            val channels = audioStream?.ch_layout()?.nb_channels()?.takeIf { it > 0 }
            val codec = audioStream?.let { avcodec_get_name(it.codec_id())?.string?.trim()?.lowercase() }
            val year = yearFields.firstNotNullOfOrNull { name ->
                dictionaries.firstNotNullOfOrNull { dictionary ->
                    av_dict_get(dictionary, name, null, AV_DICT_IGNORE_SUFFIX)
                        ?.takeIf { it.key()?.string?.equals(name, ignoreCase = true) == true }
                        ?.value()?.string?.trim()?.takeIf(String::isNotEmpty)
                }?.let(::parseYear)
            }
            return tagValues + listOf(
                sampleRate?.toString().orEmpty(),
                bits?.toString().orEmpty(),
                channels?.toString().orEmpty(),
                codec.orEmpty(),
                year?.toString().orEmpty(),
            )
        } finally {
            avformat_close_input(context)
        }
    }

    internal fun parse(lines: List<String>): DesktopLocalTagSet {
        fun at(i: Int) = lines.getOrNull(i)?.trim()?.takeIf(String::isNotEmpty)
        // "3/12" and "03" are both track 3.
        fun number(i: Int) = at(i)?.substringBefore('/')?.trim()?.toIntOrNull()?.takeIf { it > 0 }
        fun positive(i: Int) = at(i)?.toIntOrNull()?.takeIf { it > 0 }
        return DesktopLocalTagSet(
            title = at(0),
            artist = at(1),
            album = at(2),
            track = number(3),
            disc = number(4),
            sampleRateHz = positive(5),
            bitsPerSample = positive(6),
            channels = positive(7),
            codec = at(8)?.lowercase(),
            year = parseYear(at(9)),
        )
    }

    /** The first four-digit year in a date tag ("2001", "2001-05-15") within a sane range. */
    internal fun parseYear(text: String?): Int? = text
        ?.let { Regex("\\d{4}").find(it)?.value?.toIntOrNull() }
        ?.takeIf { it in 1000..2999 }

    private fun key(text: String): String =
        MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }.take(32)
}
