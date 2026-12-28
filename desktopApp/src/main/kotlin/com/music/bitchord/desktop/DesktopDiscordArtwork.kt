package com.music.bitchord.desktop

import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.text.Normalizer
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * A cover Discord can show for a song whose own art isn't on the web (a local file): Discord only
 * takes http links. Looked up by artist and title on Apple Music, then Deezer, and only taken when
 * the artist and title match, so a wrong album never goes up on someone's profile.
 */
internal object DesktopDiscordArtwork {
    /** A cover lookup must never hold up a presence update for long. */
    private const val LOOKUP_TIMEOUT_MS = 2_000L

    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build()
    private val json = Json { ignoreUnknownKeys = true }
    /** Misses are kept too (as ""), so a song with no match is asked about once per run. */
    private val found = ConcurrentHashMap<String, String>()

    private sealed interface Lookup {
        data class Hit(val url: String) : Lookup
        data object Miss : Lookup
        /** Timeout or transport error: not definitive, so nothing is cached. */
        data object Failed : Lookup
    }

    /** [own] when it is already a web link, else a looked-up cover, else null (Discord's app icon). */
    suspend fun forSong(own: String?, title: String, artist: String, source: String): String? {
        if (own != null && own.startsWith("http")) return own
        if (source == "off" || title.isBlank()) return null
        val key = "$source|${fold(artist)}|${fold(title)}"
        found[key]?.let { return it.ifEmpty { null } }
        val outcome = withContext(Dispatchers.IO) {
            val deadline = System.nanoTime() + LOOKUP_TIMEOUT_MS * 1_000_000L
            val order = when (source) {
                "apple" -> listOf(::apple)
                "deezer" -> listOf(::deezer)
                else -> listOf(::apple, ::deezer)
            }
            var failed = false
            for (lookup in order) {
                val remaining = (deadline - System.nanoTime()) / 1_000_000L
                if (remaining <= 0L) {
                    failed = true
                    break
                }
                val result = try {
                    lookup(title, artist, remaining)
                } catch (_: Exception) {
                    Lookup.Failed
                }
                when (result) {
                    is Lookup.Hit -> return@withContext result
                    Lookup.Miss -> Unit
                    Lookup.Failed -> failed = true
                }
            }
            if (failed) Lookup.Failed else Lookup.Miss
        }
        return when (outcome) {
            is Lookup.Hit -> outcome.url.also { found[key] = it }
            Lookup.Miss -> null.also { found[key] = "" }
            Lookup.Failed -> null
        }
    }

    private fun apple(title: String, artist: String, timeoutMs: Long): Lookup {
        val body = get("https://itunes.apple.com/search?entity=song&limit=10&term=" + enc("$artist $title"), timeoutMs)
        val results = json.parseToJsonElement(body).let { (it as JsonObject)["results"] as? JsonArray }
            ?: return Lookup.Failed
        val url = results.asSequence().mapNotNull { it as? JsonObject }
            .firstOrNull { matches(it.text("trackName"), it.text("artistName"), title, artist) }
            ?.text("artworkUrl100")?.takeIf(String::isNotBlank)
            ?.replace("100x100bb", "600x600bb")
        return url?.let(Lookup::Hit) ?: Lookup.Miss
    }

    private fun deezer(title: String, artist: String, timeoutMs: Long): Lookup {
        val body = get("https://api.deezer.com/search/track?limit=10&q=" + enc("$artist $title"), timeoutMs)
        val results = json.parseToJsonElement(body).let { (it as JsonObject)["data"] as? JsonArray }
            ?: return Lookup.Failed
        val url = results.asSequence().mapNotNull { it as? JsonObject }
            .firstOrNull { matches(it.text("title"), (it["artist"] as? JsonObject)?.text("name"), title, artist) }
            ?.let { (it["album"] as? JsonObject)?.text("cover_xl") }
            ?.takeIf(String::isNotBlank)
        return url?.let(Lookup::Hit) ?: Lookup.Miss
    }

    private fun get(url: String, timeoutMs: Long): String {
        val budget = timeoutMs.coerceAtLeast(1L)
        val request = HttpRequest.newBuilder(URI(url)).timeout(Duration.ofMillis(budget))
            .header("User-Agent", DesktopIdentity.UA_PREFIX).GET().build()
        val future = http.sendAsync(request, HttpResponse.BodyHandlers.ofString())
        val response = try {
            future.get(budget, TimeUnit.MILLISECONDS)
        } catch (timeout: TimeoutException) {
            future.cancel(true)
            throw timeout
        }
        if (response.statusCode() != 200) throw IOException("HTTP ${response.statusCode()}")
        return response.body().orEmpty()
    }

    private fun JsonObject.text(name: String): String? = runCatching { this[name]?.jsonPrimitive?.content }.getOrNull()

    private fun enc(text: String) = URLEncoder.encode(text, Charsets.UTF_8)

    /** Same song when the titles agree up to "(feat. …)" / " - Remastered" tails and the artists overlap. */
    internal fun matches(foundTitle: String?, foundArtist: String?, title: String, artist: String): Boolean {
        val t1 = fold(core(foundTitle ?: return false))
        val t2 = fold(core(title))
        if (t1.isEmpty() || t2.isEmpty() || !(t1 == t2 || t1.startsWith(t2) || t2.startsWith(t1))) return false
        val a1 = fold(foundArtist ?: return false)
        val a2 = fold(artist)
        return a2.isEmpty() || a1.contains(a2) || a2.contains(a1)
    }

    private fun core(title: String) = title.substringBefore(" (").substringBefore(" [").substringBefore(" - ")

    private fun fold(text: String) = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .replace(Regex("[^\\p{L}\\p{N}]+"), "")
}
