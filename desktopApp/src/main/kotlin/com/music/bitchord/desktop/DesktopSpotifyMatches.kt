package com.music.bitchord.desktop

import com.music.bitchord.data.model.SPOTIFY_MISSING_PREFIX
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.spotify.SpotifyTrack
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/** What a previous search learned about one Spotify track. */
internal data class SpotifyCachedMatch(
    val song: Song? = null,
    val missing: Boolean = false,
)

/** One row: a remembered match, a remembered miss, or still waiting for a search. */
internal fun spotifyRowFor(track: SpotifyTrack, cached: SpotifyCachedMatch?): Song {
    val matched = cached?.song
    return when {
        matched != null -> matched.copy(thumbnailUrl = matched.thumbnailUrl ?: track.imageUrl)
        cached?.missing == true -> track.asPendingSong().copy(videoId = SPOTIFY_MISSING_PREFIX + track.id)
        else -> track.asPendingSong()
    }
}

/** Rows for a playlist, using only remembered results so no search is repeated. */
internal fun spotifyRowsFor(
    tracks: List<SpotifyTrack>,
    lookup: (String) -> SpotifyCachedMatch?,
): List<Song> = tracks.map { track -> spotifyRowFor(track, lookup(track.id)) }

/**
 * Durable cache of Spotify-to-YouTube Music matches under
 * `$XDG_CACHE_HOME/sostenuto`. Matched and genuinely missing tracks are kept;
 * failed or rate-limited searches never are, so those rows stay pending and
 * can be retried. The file is streamed and bounded like the phone's caches.
 */
internal class DesktopSpotifyMatchCache(
    private val file: Path?,
    private val maxEntries: Int = MAX_ENTRIES,
    private val log: (String) -> Unit = DesktopTrackLog::log,
) {
    @Serializable
    private data class StoredEntry(
        val song: Song? = null,
        val missing: Boolean = false,
    ) {
        fun toMatch(): SpotifyCachedMatch? = when {
            song != null -> SpotifyCachedMatch(song = song)
            missing -> SpotifyCachedMatch(missing = true)
            else -> null
        }
    }

    @Serializable
    private data class StoredFile(
        val version: Int = SCHEMA,
        val entries: Map<String, StoredEntry> = emptyMap(),
    )

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }
    private val lock = Any()
    private val writeLock = Any()
    private val entries = LinkedHashMap<String, StoredEntry>()
    private var loaded = false
    private var dirty = false

    fun ensureLoaded() = synchronized(lock) { ensureLoadedLocked() }

    fun get(trackId: String): SpotifyCachedMatch? = synchronized(lock) {
        ensureLoadedLocked()
        entries[trackId]?.toMatch()
    }

    fun putMatch(trackId: String, song: Song) = put(trackId, StoredEntry(song = song))

    fun putMissing(trackId: String) = put(trackId, StoredEntry(missing = true))

    private fun put(trackId: String, entry: StoredEntry) {
        if (trackId.isBlank()) return
        synchronized(lock) {
            ensureLoadedLocked()
            entries.remove(trackId)
            entries[trackId] = entry
            while (entries.size > maxEntries) {
                val oldest = entries.keys.firstOrNull() ?: break
                entries.remove(oldest)
            }
            dirty = true
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    private fun ensureLoadedLocked() {
        if (loaded) return
        loaded = true
        val target = file ?: return
        if (!Files.isRegularFile(target)) return
        val stored = runCatching {
            BufferedInputStream(Files.newInputStream(target)).use { stream ->
                json.decodeFromStream(StoredFile.serializer(), stream)
            }
        }.getOrNull()
        if (stored == null) {
            log("spotify: match cache could not be read; starting fresh")
            return
        }
        if (stored.version != SCHEMA) return
        for ((id, entry) in stored.entries) {
            if (entries.size >= maxEntries) break
            if (id.isNotBlank() && (entry.song != null || entry.missing)) entries[id] = entry
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    fun flush() {
        val target = file ?: return
        synchronized(writeLock) {
            val snapshot: Map<String, StoredEntry>
            synchronized(lock) {
                if (!dirty) return
                snapshot = LinkedHashMap(entries)
                dirty = false
            }
            val written = runCatching {
                val absolute = target.toAbsolutePath()
                val parent = absolute.parent
                if (parent != null) Files.createDirectories(parent)
                val tmp = if (parent != null) {
                    Files.createTempFile(parent, "spotify-matches", ".tmp")
                } else {
                    Files.createTempFile("spotify-matches", ".tmp")
                }
                try {
                    BufferedOutputStream(Files.newOutputStream(tmp)).use { stream ->
                        json.encodeToStream(
                            StoredFile.serializer(),
                            StoredFile(entries = snapshot),
                            stream,
                        )
                    }
                    try {
                        Files.move(
                            tmp,
                            absolute,
                            StandardCopyOption.REPLACE_EXISTING,
                            StandardCopyOption.ATOMIC_MOVE,
                        )
                    } catch (_: AtomicMoveNotSupportedException) {
                        Files.move(tmp, absolute, StandardCopyOption.REPLACE_EXISTING)
                    }
                } finally {
                    runCatching { Files.deleteIfExists(tmp) }
                }
            }.onFailure { failure ->
                log("spotify: match cache not saved: ${failure.message}")
            }.isSuccess
            if (!written) synchronized(lock) { dirty = true }
        }
    }

    internal fun size(): Int = synchronized(lock) {
        ensureLoadedLocked()
        entries.size
    }

    companion object {
        const val MAX_ENTRIES = 10_000
        const val SCHEMA = 1
    }
}

/** The desktop's Spotify match cache, under `$XDG_CACHE_HOME/sostenuto`. */
internal val desktopSpotifyMatchCache: DesktopSpotifyMatchCache by lazy {
    val root = System.getenv("XDG_CACHE_HOME")?.takeIf(String::isNotBlank)
        ?: "${System.getProperty("user.home")}/.cache"
    DesktopSpotifyMatchCache(Path.of(root, DesktopDataHome.FOLDER, "spotify-matches.json"))
}
