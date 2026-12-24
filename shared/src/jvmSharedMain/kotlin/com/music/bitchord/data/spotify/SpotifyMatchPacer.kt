package com.music.bitchord.data.spotify

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps Spotify-to-YouTube matching gentle: one search start at a time with a
 * small pause between starts, and a longer pause after YouTube's
 * anti-automation page. One instance per process, so two open pages cannot add
 * their searches together.
 */
internal class SpotifyMatchPacer(
    private val minSpacingMs: Long = DEFAULT_MIN_SPACING_MS,
    private val cooldownMs: Long = DEFAULT_COOLDOWN_MS,
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val sleep: suspend (Long) -> Unit = { delay(it) },
) {
    private val mutex = Mutex()
    private var nextStartAt = 0L
    private var blockedUntil = 0L

    /** Waits its turn, then reserves the next start slot. */
    suspend fun awaitTurn() {
        while (true) {
            val waitMs = mutex.withLock {
                val now = nowMs()
                val readyAt = maxOf(nextStartAt, blockedUntil)
                if (now >= readyAt) {
                    nextStartAt = now + minSpacingMs
                    null
                } else {
                    readyAt - now
                }
            }
            if (waitMs == null) return
            sleep(waitMs)
        }
    }

    /** YouTube answered with its anti-automation page; pause all matching briefly. */
    suspend fun rateLimited() {
        mutex.withLock {
            val until = nowMs() + cooldownMs
            if (until > blockedUntil) blockedUntil = until
        }
    }

    companion object {
        const val DEFAULT_MIN_SPACING_MS = 500L
        const val DEFAULT_COOLDOWN_MS = 30_000L
    }
}
