package com.music.bitchord.data

import io.ktor.client.plugins.ResponseException
import io.ktor.http.HttpStatusCode

/**
 * True when YouTube answered with its anti-automation page or a 429 rate-limit
 * response. That is not an expired session: refreshing cookies and retrying
 * cannot fix it and only adds to the request burst, so callers leave the work
 * pending and pause matching instead.
 */
fun isYoutubeRateLimited(failure: Throwable): Boolean {
    val chain = generateSequence(failure) { it.cause }.toList()
    val status = chain.filterIsInstance<ResponseException>()
        .firstNotNullOfOrNull { it.response.status.value }
    return isYoutubeRateLimited(status, chain.mapNotNull { it.message })
}

internal fun isYoutubeRateLimited(status: Int?, messages: List<String>): Boolean {
    if (status == HttpStatusCode.TooManyRequests.value) return true
    return messages.any { message ->
        message.contains("automated queries", ignoreCase = true) ||
            message.contains("unusual traffic", ignoreCase = true) ||
            message.contains("/sorry/index", ignoreCase = true) ||
            message.contains("too many requests", ignoreCase = true) ||
            HTTP_429.containsMatchIn(message)
    }
}

private val HTTP_429 = Regex("""\binvalid:\s*429\b""")
