package com.music.bitchord.data.spotify

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

class SpotifyMatchPacerTest {

    private class FakeClock(var now: Long = 1_000L) {
        val waits = mutableListOf<Long>()
        suspend fun sleep(ms: Long) {
            waits += ms
            now += ms
        }
    }

    @Test
    fun searchStartsAreSpacedApart() = runBlocking {
        val clock = FakeClock()
        val pacer = SpotifyMatchPacer(
            minSpacingMs = 500,
            cooldownMs = 30_000,
            nowMs = { clock.now },
            sleep = clock::sleep,
        )

        pacer.awaitTurn()
        pacer.awaitTurn()
        pacer.awaitTurn()

        assertEquals(listOf(500L, 500L), clock.waits)
        assertEquals(2_000L, clock.now)
    }

    @Test
    fun rateLimitEnforcesCooldownBeforeTheNextSearch() = runBlocking {
        val clock = FakeClock()
        val pacer = SpotifyMatchPacer(
            minSpacingMs = 500,
            cooldownMs = 30_000,
            nowMs = { clock.now },
            sleep = clock::sleep,
        )

        pacer.awaitTurn()
        pacer.rateLimited()
        pacer.awaitTurn()
        pacer.awaitTurn()

        assertEquals(listOf(30_000L, 500L), clock.waits)
    }
}
