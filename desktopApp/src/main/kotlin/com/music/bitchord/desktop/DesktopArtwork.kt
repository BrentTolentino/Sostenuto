package com.music.bitchord.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.music.bitchord.data.model.artworkAt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image as SkiaImage
import org.jetbrains.skia.Rect as SkiaRect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import java.net.URI
import kotlin.math.roundToInt

/**
 * Decoded artwork, kept to a budget.
 *
 * It used to be an unbounded map. Every distinct URL a session ever loaded stayed decoded for the
 * life of the process, so browsing Explore and Search for a while was hundreds of megabytes of
 * bitmaps nothing would ever ask for again — which is where the gigabyte people reported was going.
 *
 * Decoding is held to two at once and covers are shrunk to the size the surface asks for before
 * caching. Without that, a grid of local covers decoded every full-resolution image per tile and
 * evicted its own cache while scrolling, which made the Local Music grid lag.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal object DesktopArtworkCache {

    /**
     * A sixth of the heap, within reason.
     *
     * Derived rather than fixed so the budget still makes sense against whatever `-Xmx` the
     * launcher was given, and clamped at both ends so a small heap still caches something and a
     * large one does not decide it may hold half a gigabyte of thumbnails.
     */
    internal val budgetBytes: Long =
        (Runtime.getRuntime().maxMemory() / 6).coerceIn(32L * 1024 * 1024, 128L * 1024 * 1024)

    /** Four bytes a pixel, which is what every format here decodes to. */
    private val images = DesktopByteBudgetLru<ImageBitmap>(budgetBytes) {
        it.width.toLong() * it.height.toLong() * 4L
    }

    /**
     * Fetches and decodes wait here together. A grid can ask for dozens of covers in one frame;
     * letting them all decode at once starves the UI thread, while two keeps the next visible row
     * filling in while leaving the desktop responsive. Cancelled scroll requests leave the queue
     * before they start.
     */
    private val loadDispatcher = Dispatchers.IO.limitedParallelism(2)

    /** A cache key that separates the same cover requested at different pixel sizes. */
    fun cacheKey(url: String?, maxPx: Int?): String? =
        url?.takeIf(String::isNotBlank)?.let { "${maxPx ?: 0}|$it" }

    /** An already decoded cover, without suspending or touching the network. */
    fun cached(cacheKey: String?): ImageBitmap? = cacheKey?.let(images::get)

    /** Everything held, dropped — what the Storage settings' "Clear image cache" does. */
    fun clear() = images.clear()

    /**
     * [maxPx] is the longest side the image will be drawn at. When given, the cover is shrunk to
     * fit before it is cached, so a 3000px local cover becomes a thumbnail once instead of a
     * full-size bitmap every time a tile scrolls back into view.
     */
    suspend fun load(url: String?, maxPx: Int? = null): ImageBitmap? {
        val source = url?.takeIf(String::isNotBlank) ?: return null
        val key = cacheKey(source, maxPx) ?: return null
        images.get(key)?.let { return it }
        return withContext(loadDispatcher) {
            images.get(key)?.let { return@withContext it }
            runCatching {
                URI(source).toURL().openConnection().apply {
                    connectTimeout = 10_000
                    readTimeout = 10_000
                }.getInputStream().use { stream -> stream.readBytes() }
                    .let { bytes -> decodeArtwork(bytes, maxPx) }
            }.getOrNull()?.also { images.put(key, it) }
        }
    }

    private fun decodeArtwork(bytes: ByteArray, maxPx: Int?): ImageBitmap {
        val image = SkiaImage.makeFromEncoded(bytes) ?: error("Could not decode artwork")
        return try {
            if (maxPx == null || maxPx <= 0) {
                image.toComposeImageBitmap()
            } else {
                val (width, height) = scaledArtworkSize(image.width, image.height, maxPx)
                if (width == image.width && height == image.height) {
                    image.toComposeImageBitmap()
                } else {
                    val surface = Surface.makeRasterN32Premul(width, height)
                    try {
                        surface.canvas.drawImageRect(
                            image,
                            SkiaRect.makeWH(image.width.toFloat(), image.height.toFloat()),
                            SkiaRect.makeWH(width.toFloat(), height.toFloat()),
                            SamplingMode.LINEAR,
                            null,
                            true,
                        )
                        val snapshot = surface.makeImageSnapshot()
                        try {
                            snapshot.toComposeImageBitmap()
                        } finally {
                            snapshot.close()
                        }
                    } finally {
                        surface.close()
                    }
                }
            }
        } finally {
            image.close()
        }
    }
}

/** The largest size [width] x [height] becomes while staying within [maxPx] on its longest side. */
internal fun scaledArtworkSize(width: Int, height: Int, maxPx: Int): Pair<Int, Int> {
    if (width <= 0 || height <= 0 || maxPx <= 0) return width to height
    val longest = maxOf(width, height)
    if (longest <= maxPx) return width to height
    val scale = maxPx.toDouble() / longest.toDouble()
    return (width * scale).roundToInt().coerceIn(1, maxPx) to
        (height * scale).roundToInt().coerceIn(1, maxPx)
}

private val ArtworkPlaceholder = Color(0xFF2B2B35)

/** Artwork, fetched at the size the surface drawing it actually needs. */
@Composable
fun DesktopArtwork(
    url: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    contentDescription: String? = null,
    px: Int? = null,
) {
    if (url.isNullOrBlank()) {
        Box(modifier.background(ArtworkPlaceholder))
        return
    }
    val sized = remember(url, px) { if (px != null) url.artworkAt(px) else url }
    val cacheKey = remember(sized, px) { DesktopArtworkCache.cacheKey(sized, px) }
    // Keyed on the cover: when the song changes, start from that cover's cached copy (or the
    // placeholder) rather than keeping the previous song's bitmap while the new one loads.
    var bitmap by remember(cacheKey) { mutableStateOf(DesktopArtworkCache.cached(cacheKey)) }
    LaunchedEffect(cacheKey) {
        if (bitmap == null) bitmap = DesktopArtworkCache.load(sized, px)
    }
    val painter = remember(bitmap) { bitmap?.let(::BitmapPainter) }
    if (painter == null) {
        Box(modifier.background(ArtworkPlaceholder))
    } else {
        Image(
            painter = painter,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier,
        )
    }
}
