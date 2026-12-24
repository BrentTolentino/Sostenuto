package com.music.bitchord.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import java.awt.Dimension
import kotlin.math.roundToInt

/** The interface size setting, and the conversions that apply it to Compose content and windows. */
internal object DesktopUiScale {
    const val MIN = 0.8f
    const val MAX = 2.0f
    const val STEP = 0.05f
    const val DEFAULT = 1.0f

    /** Keeps a stored or dragged value sensible, including a corrupt value read from disk. */
    fun clamp(value: Float): Float =
        if (!value.isFinite()) DEFAULT else value.coerceIn(MIN, MAX)

    /** Rounds to the slider's 5% steps. */
    fun snap(value: Float): Float {
        val clamped = clamp(value)
        val stepsPerUnit = (1f / STEP).roundToInt()
        return clamp((clamped * stepsPerUnit).roundToInt() / stepsPerUnit.toFloat())
    }

    /** The setting as a whole percentage, e.g. 1.05 → 105. */
    fun percent(scale: Float): Int = (clamp(scale) * 100f).roundToInt()

    /** Compose density at the chosen interface size, keeping the display's own density as the base. */
    fun density(baseDensity: Float, scale: Float): Float = baseDensity * clamp(scale)

    /** AWT window size in the same user units Compose's dp uses at 100%. */
    fun windowSize(
        widthDp: Float,
        heightDp: Float,
        scale: Float,
        work: Dimension? = null,
    ): Dimension {
        val factor = clamp(scale)
        val width = (widthDp * factor).roundToInt()
        val height = (heightDp * factor).roundToInt()
        return Dimension(
            work?.let { width.coerceAtMost(it.width.coerceAtLeast(1)) } ?: width,
            work?.let { height.coerceAtMost(it.height.coerceAtLeast(1)) } ?: height,
        )
    }

    /** The requested scale, reduced if a window of [widthDp]×[heightDp] would not fit [work]. */
    fun fitScale(requested: Float, widthDp: Float, heightDp: Float, work: Dimension?): Float {
        val wanted = clamp(requested)
        if (work == null) return wanted
        val fit = minOf(
            wanted,
            work.width.toFloat() / widthDp.coerceAtLeast(1f),
            work.height.toFloat() / heightDp.coerceAtLeast(1f),
        )
        return fit.coerceAtLeast(MIN)
    }

    /** Minimum window size for the chosen scale, never larger than the monitor's usable area. */
    fun minimumSize(widthDp: Double, heightDp: Double, scale: Float, usable: Dimension?): Dimension {
        val factor = clamp(scale)
        val width = (widthDp * factor).roundToInt().coerceAtLeast(1)
        val height = (heightDp * factor).roundToInt().coerceAtLeast(1)
        return Dimension(
            usable?.let { width.coerceAtMost(it.width.coerceAtLeast(1)) } ?: width,
            usable?.let { height.coerceAtMost(it.height.coerceAtLeast(1)) } ?: height,
        )
    }

    /** A window size kept at least at [minimum] and never larger than the monitor's [limit]. */
    fun fittedSize(width: Int, height: Int, minimum: Dimension, limit: Dimension): Dimension {
        val maxWidth = limit.width.coerceAtLeast(minimum.width)
        val maxHeight = limit.height.coerceAtLeast(minimum.height)
        return Dimension(
            width.coerceIn(minimum.width, maxWidth),
            height.coerceIn(minimum.height, maxHeight),
        )
    }
}

/** Draws [content] at the chosen interface size over the window's own density and font scale. */
@Composable
internal fun ScaledInterface(scale: Float, content: @Composable () -> Unit) {
    val base = LocalDensity.current
    val scaled = remember(base, scale) {
        Density(DesktopUiScale.density(base.density, scale), base.fontScale)
    }
    CompositionLocalProvider(LocalDensity provides scaled, content = content)
}
