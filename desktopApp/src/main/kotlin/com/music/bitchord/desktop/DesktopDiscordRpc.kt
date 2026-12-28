package com.music.bitchord.desktop

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.my.kizzy.rpc.KizzyRPC
import com.my.kizzy.rpc.RpcImage
import com.my.kizzy.rpc.UserInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.add
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.Locale
import java.util.UUID

/**
 * Publishes what is playing to Discord as a Rich Presence activity.
 *
 * Two routes, and the desktop gets the good one Android cannot have.
 *
 * **The local socket, preferred.** A Discord client running on this machine
 * listens on a named pipe, and an application sets a presence through it with
 * nothing but its own application id — no token, no login, no impersonation.
 * That is Discord's official Rich Presence mechanism and what every desktop
 * application uses. Android has no such client to talk to, which is the whole
 * reason its implementation looks the way it does.
 *
 * **The account gateway, as a fallback.** Android's route, ported: sign in as
 * the account and speak the client's own protocol, because on a phone there is
 * nothing else. It stays here for the case the socket cannot cover — Discord
 * not running locally, or running somewhere else — and it is offered the way
 * Android offers it, as the alternative rather than the front door, because it
 * hands an app full account access and account automation is against Discord's
 * terms.
 */
internal object DesktopDiscordRpc {

    /**
     * Every pipe write, probe and gateway push, one at a time and in the order
     * they were asked for. Concurrent pushes could leave an older track up
     * after a newer one, or open two sockets at once and leak one; and none of
     * it may run on the UI thread, where a Discord that has stopped reading its
     * pipe would stall a frame. [ipc], [rpc], [lastKey] and [lastProbeAt] are
     * only touched from here.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private var rpc: KizzyRPC? = null
    private var ipc: DesktopDiscordIpc? = null
    private var lastKey: String? = null
    private var lastProbeAt = 0L

    private val _localClient = MutableStateFlow(false)

    /** Whether a Discord on this machine is answering, so no token is needed. */
    val localClient: StateFlow<Boolean> = _localClient

    /** Looks for a local Discord. Cheap, and the answer changes when one starts. */
    fun refreshLocalClient() {
        scope.launch {
            lastProbeAt = System.currentTimeMillis()
            val found = DesktopDiscordIpc.connect(APPLICATION_ID)
            if (found != null) {
                ipc?.close()
                ipc = found
                _localClient.value = true
                DesktopTrackLog.log("discord: local client on ${found.label}")
            } else {
                _localClient.value = ipc != null
                DesktopTrackLog.log("discord: no local client answering")
            }
        }
    }

    /**
     * Looks for a local Discord from the push path, so a client started or
     * restarted mid-session is picked up without reopening settings.
     *
     * A miss holds off the next look for [PROBE_BACKOFF_MS] unless [force]d:
     * with presence on and no Discord running, every play, pause and track
     * change would otherwise scan every pipe again.
     */
    private fun reconnect(reason: String, force: Boolean = false): DesktopDiscordIpc? {
        val now = System.currentTimeMillis()
        if (!force && now - lastProbeAt < PROBE_BACKOFF_MS) return null
        lastProbeAt = now
        val found = DesktopDiscordIpc.connect(APPLICATION_ID) ?: return null
        ipc = found
        _localClient.value = true
        DesktopTrackLog.log("discord: reconnect ($reason) on ${found.label}")
        return found
    }

    private enum class LocalPush { SENT, REJECTED, FAILED }

    /**
     * Sends over [local] and reports what Discord did with it.
     *
     * A rejection leaves the socket alive, so the activity is retried once without its optional
     * fields (artwork, buttons, custom name); only a transport failure closes and forgets it.
     */
    private fun pushLocal(local: DesktopDiscordIpc, activity: JsonObject): LocalPush {
        val rejection = try {
            local.setActivity(activity)
        } catch (failure: Exception) {
            return transportFailed(local, failure)
        }
        if (rejection == null) return LocalPush.SENT
        DesktopTrackLog.log("discord: local activity rejected: $rejection")
        val minimal = minimalActivity(activity) ?: return LocalPush.REJECTED
        val retryRejection = try {
            local.setActivity(minimal)
        } catch (failure: Exception) {
            return transportFailed(local, failure)
        }
        if (retryRejection == null) return LocalPush.SENT
        DesktopTrackLog.log("discord: local retry rejected: $retryRejection")
        return LocalPush.REJECTED
    }

    private fun transportFailed(local: DesktopDiscordIpc, failure: Throwable): LocalPush {
        DesktopTrackLog.log("discord: local push failed: ${failure.message}")
        // A client that has quit takes its socket with it.
        runCatching { local.close() }
        if (ipc === local) ipc = null
        _localClient.value = false
        return LocalPush.FAILED
    }

    /** The bare activity: what Discord needs to draw a card, with nothing that can be refused. */
    private fun minimalActivity(activity: JsonObject): JsonObject? {
        val type = activity["type"] ?: return null
        val details = activity["details"] ?: return null
        val state = activity["state"] ?: return null
        return buildJsonObject {
            put("type", type)
            put("details", details)
            put("state", state)
        }
    }

    private val _username = MutableStateFlow(DesktopPersistence().string(KEY_USERNAME, ""))

    /** Who the stored token belongs to, for the settings row to name. */
    val username: StateFlow<String> = _username

    private val _enabled = MutableStateFlow(DesktopPersistence().boolean(KEY_ENABLED, false))
    val enabled: StateFlow<Boolean> = _enabled

    private val _token = MutableStateFlow(DesktopPersistence().string(KEY_TOKEN, ""))
    val token: StateFlow<String> = _token

    /** Checks a token by asking Discord who it belongs to, then keeps it. */
    suspend fun signIn(candidate: String): Result<UserInfo> =
        KizzyRPC.getUserInfo(candidate, USER_AGENT, superProperties())
            .onSuccess { user ->
                DesktopPersistence().saveString(KEY_TOKEN, candidate)
                DesktopPersistence().saveString(KEY_USERNAME, user.name)
                _token.value = candidate
                _username.value = user.name
                setEnabled(true)
            }

    fun signOut() {
        setEnabled(false)
        DesktopPersistence().saveString(KEY_TOKEN, "")
        DesktopPersistence().saveString(KEY_USERNAME, "")
        _token.value = ""
        _username.value = ""
    }

    fun setEnabled(value: Boolean) {
        DesktopPersistence().saveBoolean(KEY_ENABLED, value)
        _enabled.value = value
        if (!value) clear()
    }

    /**
     * Pushes the current track, or takes the presence down.
     *
     * Discord counts the progress bar down on its own clock from the start and
     * end instants, so a presence set once stays correct for the rest of the
     * track and only a real change is worth sending — which is what [lastKey]
     * decides. Playback speed is divided out of both instants: at 1.5x the
     * wall-clock time left is not the media time left, and a presence that
     * ignored that would finish its countdown mid-song.
     */
    fun onPlaybackStateChanged(state: DesktopPlaybackState, speed: Float) {
        if (!_enabled.value) return
        val song = state.song
        if (song == null || !state.isPlaying) {
            clear()
            return
        }
        // Read off the state handed in rather than NerdStats.current: the effect
        // that fills that in runs after this one in the same frame, so it would
        // still hold the previous track's format.
        val quality = qualityLine(state)
        val key = "${song.videoId}|${state.durationMs}|$speed|$quality"
        val position = state.positionMs
        val duration = state.durationMs.takeIf { it > 0 } ?: 0L
        scope.launch {
            // Only marked sent once a push lands, so a failed one is tried again
            // on the next change instead of being skipped as a duplicate.
            if (key == lastKey) return@launch
            val now = System.currentTimeMillis()
            val elapsed = (position / speed).toLong()
            val remaining = ((duration - position).coerceAtLeast(0L) / speed).toLong()
            val title = if (speed != 1.0f) {
                "${song.title} [${String.format(Locale.ROOT, "%.2fx", speed)}]"
            } else {
                song.title
            }
            // The socket first, and the gateway only if there is no socket:
            // publishing through both would put the same presence up twice.
            val art = DesktopDiscordArtwork.forSong(
                song.artworkAt(ART_PX), song.title, song.artist, DesktopDiscordSettings.artworkSource.value,
            )
            val settings = activitySettings()
            val activity = desktopDiscordActivity(
                song, title, now - elapsed, now + remaining, quality, art, settings,
            )
            val held = ipc
            val local = held ?: reconnect("track")
            if (local != null) {
                when (pushLocal(local, activity)) {
                    LocalPush.SENT -> {
                        lastKey = key
                        return@launch
                    }
                    LocalPush.FAILED -> if (held != null) {
                        // A socket that had been working died under us: Discord may
                        // have restarted, so look once more straight away.
                        val retry = reconnect("retry", force = true)
                        if (retry != null && pushLocal(retry, activity) == LocalPush.SENT) {
                            lastKey = key
                            return@launch
                        }
                    }
                    LocalPush.REJECTED -> Unit
                }
            }
            if (_token.value.isBlank()) return@launch
            val gatewayFailure = runCatching {
                val client = rpc ?: KizzyRPC(
                    token = _token.value,
                    os = if (DesktopPlatform.isWindows) "Windows" else "Linux",
                    browser = "Discord Client",
                    device = "desktop",
                    userAgent = USER_AGENT,
                    superPropertiesBase64 = superProperties(),
                ).also { rpc = it }

                client.setActivity(
                    name = settings.activityName.ifBlank { DesktopDiscordSettings.APP_NAME },
                    details = clampActivityText(title, UNKNOWN_TITLE),
                    state = clampActivityText(song.artist, UNKNOWN_ARTIST),
                    detailsUrl = discordWatchUrl(song),
                    // No usable artwork sends none, and Discord draws the
                    // Sostenuto application's icon instead.
                    largeImage = art?.let(RpcImage::ExternalImage),
                    smallImage = null,
                    largeText = quality,
                    buttons = buttonLabels(song, settings).takeIf { it.isNotEmpty() },
                    type = when (settings.activityType) {
                        "playing" -> KizzyRPC.Type.PLAYING
                        "watching" -> KizzyRPC.Type.WATCHING
                        "competing" -> KizzyRPC.Type.COMPETING
                        else -> KizzyRPC.Type.LISTENING
                    },
                    statusDisplayType = if (settings.useDetails) {
                        KizzyRPC.StatusDisplayType.DETAILS
                    } else {
                        KizzyRPC.StatusDisplayType.STATE
                    },
                    since = now,
                    startTime = now - elapsed,
                    endTime = now + remaining,
                    applicationId = APPLICATION_ID,
                    status = DesktopDiscordSettings.status.value,
                )
            }.exceptionOrNull()
            if (gatewayFailure == null) lastKey = key
        }
    }

    fun clear() {
        scope.launch {
            lastKey = null
            runCatching { ipc?.setActivity(null) }
            rpc?.closeRPC()
            rpc = null
        }
    }

    private fun activitySettings() = DesktopDiscordActivitySettings(
        activityType = DesktopDiscordSettings.activityType.value,
        activityName = DesktopDiscordSettings.activityName.value,
        useDetails = DesktopDiscordSettings.useDetails.value,
        button1Visible = DesktopDiscordSettings.button1Visible.value,
        button1Text = DesktopDiscordSettings.button1Text.value,
        button2Visible = DesktopDiscordSettings.button2Visible.value,
        button2Text = DesktopDiscordSettings.button2Text.value,
    )

    /**
     * The activity as the local socket wants it.
     *
     * The same fields the gateway payload carries, in the shape SET_ACTIVITY
     * takes. Artwork goes over as a plain URL: mirroring it onto Discord's CDN
     * is what needs an account token, and the client resolves an http asset by
     * itself. Local files carry their path in the song id, so no path ever goes
     * into the payload.
     */
    internal fun desktopDiscordActivity(
        song: Song,
        title: String,
        startMs: Long,
        endMs: Long,
        quality: String?,
        art: String?,
        settings: DesktopDiscordActivitySettings = DesktopDiscordActivitySettings(),
    ): JsonObject = buildJsonObject {
        put("type", DesktopDiscordSettings.activityNumber(settings.activityType))
        settings.activityName.trim().takeIf(String::isNotEmpty)?.let {
            put("name", it.take(ACTIVITY_FIELD_MAX))
        }
        put("details", clampActivityText(title, UNKNOWN_TITLE))
        put("state", clampActivityText(song.artist, UNKNOWN_ARTIST))
        // Which line Discord bolds, and repeats beside the name in a member
        // list — the whole point of "Lead with the song".
        put("status_display_type", if (settings.useDetails) 1 else 2)
        putJsonObject("timestamps") {
            put("start", startMs)
            put("end", endMs)
        }
        val safeArt = art?.trim()?.takeIf(::isWebUrl)
        val safeQuality = quality?.trim()?.takeIf(String::isNotEmpty)?.take(ACTIVITY_FIELD_MAX)
        if (safeArt != null || safeQuality != null) {
            putJsonObject("assets") {
                safeArt?.let { put("large_image", it) }
                safeQuality?.let { put("large_text", it) }
            }
        }
        val labels = buttonLabels(song, settings)
        if (labels.isNotEmpty()) {
            putJsonArray("buttons") {
                labels.forEach { (label, url) ->
                    add(buildJsonObject { put("label", label); put("url", url) })
                }
            }
        }
    }

    /** Measured premium line, or null when the toggle is off or the stream is lossy. */
    private fun qualityLine(state: DesktopPlaybackState): String? {
        if (!DesktopDiscordSettings.showAudioQuality.value) return null
        return desktopAudioQualityLine(state.streamFormat?.nerdSnapshot(state.streamSourceId))
    }

    /** The buttons as configured: filled in, dropped when blank or not a web link, labels capped. */
    private fun buttonLabels(song: Song, settings: DesktopDiscordActivitySettings): List<Pair<String, String>> =
        buildList {
            if (settings.button1Visible) {
                addButton(
                    resolveButtonText(settings.button1Text, DesktopDiscordSettings.DEFAULT_BUTTON_1, song),
                    discordWatchUrl(song),
                )
            }
            if (settings.button2Visible) {
                addButton(
                    resolveButtonText(settings.button2Text, DesktopDiscordSettings.DEFAULT_BUTTON_2, song),
                    PROJECT_URL,
                )
            }
        }

    private fun MutableList<Pair<String, String>>.addButton(label: String, url: String?) {
        val cleanLabel = label.trim().take(ACTIVITY_LABEL_MAX).trim()
        if (cleanLabel.isEmpty() || url == null || !isWebUrl(url)) return
        add(cleanLabel to url)
    }

    private fun resolveButtonText(text: String, fallback: String, song: Song): String {
        val template = text.ifBlank { fallback }
        return DesktopDiscordSettings.resolveVariables(template, song.title, song.artist, song.albumName)
    }

    /**
     * The `X-Super-Properties` header Discord's own client sends.
     *
     * The gateway accepts a presence without it, but the endpoint that mirrors
     * external artwork onto Discord's CDN starts refusing a request with no
     * client fingerprint — so the cover art quietly stops appearing while
     * everything else keeps working. Built once, because rotating the ids per
     * request is what a real client never does.
     */
    private val superProperties: String by lazy {
        val fields = mapOf(
            "os" to if (DesktopPlatform.isWindows) "Windows" else "Linux",
            "browser" to "Discord Client",
            "device" to "",
            "system_locale" to Locale.getDefault().toString(),
            "client_version" to CLIENT_VERSION,
            "release_channel" to "stable",
            "client_build_number" to CLIENT_BUILD,
            "device_vendor_id" to UUID.randomUUID().toString(),
            "client_uuid" to UUID.randomUUID().toString(),
            "client_launch_id" to UUID.randomUUID().toString(),
        )
        val json = JsonObject(
            fields.mapValues { (key, value) ->
                if (key == "client_build_number") JsonPrimitive(value.toInt()) else JsonPrimitive(value)
            },
        )
        Base64.getEncoder().encodeToString(Json.encodeToString(JsonObject.serializer(), json).toByteArray())
    }

    private fun superProperties(): String = superProperties

    private const val KEY_TOKEN = "discord_token"
    private const val KEY_USERNAME = "discord_username"
    private const val KEY_ENABLED = "discord_rpc_enabled"

    /** How long a scan that found no local Discord holds off the next one. */
    private const val PROBE_BACKOFF_MS = 10_000L
    private const val PROJECT_URL = DesktopIdentity.REPO_URL
    private const val ACTIVITY_FIELD_MIN = 2
    private const val ACTIVITY_FIELD_MAX = 128
    private const val ACTIVITY_LABEL_MAX = 32
    private const val UNKNOWN_TITLE = "Unknown title"
    private const val UNKNOWN_ARTIST = "Unknown artist"

    /** Discord refuses an activity whose text is shorter than 2 or longer than 128 characters. */
    internal fun clampActivityText(text: String, fallback: String): String {
        val clean = text.trim().ifEmpty { fallback }
        return when {
            clean.length < ACTIVITY_FIELD_MIN -> clean.padEnd(ACTIVITY_FIELD_MIN, ' ')
            clean.length > ACTIVITY_FIELD_MAX -> clean.take(ACTIVITY_FIELD_MAX - 1).trimEnd() + "…"
            else -> clean
        }
    }

    private fun isWebUrl(url: String): Boolean = url.startsWith("http://") || url.startsWith("https://")
    private val YOUTUBE_VIDEO_ID = Regex("^[A-Za-z0-9_-]{11}$")

    internal fun discordWatchUrl(song: Song): String? {
        if (YOUTUBE_VIDEO_ID.matches(song.videoId)) {
            return "https://music.youtube.com/watch?v=${song.videoId}"
        }
        // Local files carry "local:<path>" as their id. Discord rejects a
        // presence whose link is not a valid URL, so link to a YouTube Music
        // search for the track instead — or leave the button out.
        val title = song.title.trim()
        if (title.isEmpty()) return null
        val query = listOf(
            title,
            song.artist.trim().takeUnless { it.equals("On This Computer", ignoreCase = true) }.orEmpty(),
        ).filter(String::isNotEmpty).joinToString(" ")
        if (query.isEmpty()) return null
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8).replace("+", "%20")
        return "https://music.youtube.com/search?q=$encoded"
    }
    private const val APPLICATION_ID = DesktopIdentity.DISCORD_APPLICATION_ID
    private const val ART_PX = 480
    private const val CLIENT_VERSION = "0.0.83"
    private const val CLIENT_BUILD = "352675"
    private const val USER_AGENT =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) discord/0.0.83 Chrome/120.0.0.0 Electron/28.2.10 Safari/537.36"
}

/** The wording settings an activity is built from, read once so one push is self-consistent. */
internal data class DesktopDiscordActivitySettings(
    val activityType: String = "listening",
    val activityName: String = "",
    val useDetails: Boolean = false,
    val button1Visible: Boolean = true,
    val button1Text: String = "",
    val button2Visible: Boolean = true,
    val button2Text: String = "",
)
