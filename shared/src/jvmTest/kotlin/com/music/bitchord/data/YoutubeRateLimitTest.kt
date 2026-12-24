package com.music.bitchord.data

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class YoutubeRateLimitTest {

    @Test
    fun automatedQueriesPageIsRateLimited() {
        val message = "Client request(POST https://music.youtube.com/youtubei/v1/search) invalid: " +
            "403 . Text: \"Our systems have detected unusual traffic from your computer network... " +
            "but your computer or network may be sending automated queries\""
        assertTrue(isYoutubeRateLimited(403, listOf(message)))
        assertTrue(isYoutubeRateLimited(null, listOf(message)))
    }

    @Test
    fun tooManyRequestsStatusAndMessageAreRateLimited() {
        assertTrue(isYoutubeRateLimited(429, emptyList()))
        assertTrue(isYoutubeRateLimited(null, listOf("invalid: 429 Too Many Requests")))
        assertTrue(isYoutubeRateLimited(null, listOf("https://www.google.com/sorry/index?continue=...")))
    }

    @Test
    fun ordinaryAuthRejectionsAreNotRateLimits() {
        assertFalse(isYoutubeRateLimited(401, listOf("Unauthorized")))
        assertFalse(
            isYoutubeRateLimited(
                403,
                listOf("Client request(POST https://music.youtube.com/youtubei/v1/search) invalid: 403 rejected"),
            ),
        )
        assertFalse(isYoutubeRateLimited(null, listOf("HTTP 500 internal error")))
    }

    @Test
    fun publicCheckLooksThroughWrappedCauses() {
        val wrapped = IllegalStateException(
            "outer",
            RuntimeException("... but your computer or network may be sending automated queries ..."),
        )
        assertTrue(isYoutubeRateLimited(wrapped))
        assertTrue(isYoutubeRateLimited(RuntimeException("invalid: 429")))
        assertFalse(isYoutubeRateLimited(RuntimeException("HTTP 403 rejected")))
    }
}
