package com.music.bitchord.desktop

import java.awt.Dimension
import kotlin.test.Test
import kotlin.test.assertEquals

class DesktopUiScaleTest {

    @Test fun clampKeepsValuesInRange() {
        assertEquals(DesktopUiScale.MIN, DesktopUiScale.clamp(0.1f), 0f)
        assertEquals(DesktopUiScale.MAX, DesktopUiScale.clamp(5f), 0f)
        assertEquals(1.25f, DesktopUiScale.clamp(1.25f), 0f)
        assertEquals(DesktopUiScale.DEFAULT, DesktopUiScale.clamp(Float.NaN), 0f)
        assertEquals(DesktopUiScale.DEFAULT, DesktopUiScale.clamp(Float.POSITIVE_INFINITY), 0f)
        assertEquals(DesktopUiScale.DEFAULT, DesktopUiScale.clamp(Float.NEGATIVE_INFINITY), 0f)
    }

    @Test fun snapRoundsToFivePercentStepsWithinRange() {
        assertEquals(1.05f, DesktopUiScale.snap(1.04f), 0f)
        assertEquals(1.10f, DesktopUiScale.snap(1.08f), 0f)
        assertEquals(DesktopUiScale.MIN, DesktopUiScale.snap(0.1f), 0f)
        assertEquals(DesktopUiScale.MAX, DesktopUiScale.snap(2.4f), 0f)
        assertEquals(1.50f, DesktopUiScale.snap(1.50f), 0f)
    }

    @Test fun percentIsWholePercentage() {
        assertEquals(100, DesktopUiScale.percent(1f))
        assertEquals(105, DesktopUiScale.percent(1.05f))
        assertEquals(150, DesktopUiScale.percent(1.5f))
        assertEquals(200, DesktopUiScale.percent(2f))
        assertEquals(100, DesktopUiScale.percent(Float.NaN))
    }

    @Test fun densityKeepsDisplayDensityAsBase() {
        assertEquals(3f, DesktopUiScale.density(baseDensity = 2f, scale = 1.5f), 0f)
        assertEquals(1.6f, DesktopUiScale.density(baseDensity = 2f, scale = 0.8f), 0f)
        assertEquals(2f, DesktopUiScale.density(baseDensity = 2f, scale = Float.NaN), 0f)
    }

    @Test fun windowSizeScalesTheMiniPlayerDimensions() {
        assertEquals(Dimension(672, 234), DesktopUiScale.windowSize(448f, 156f, 1.5f))
        assertEquals(Dimension(448, 156), DesktopUiScale.windowSize(448f, 156f, 1f))
        assertEquals(Dimension(358, 125), DesktopUiScale.windowSize(448f, 156f, 0.8f))
    }

    @Test fun fittedSizeGrowsToMinimumAndStaysInsideTheScreen() {
        val minimum = Dimension(1350, 900)
        val usable = Dimension(1920, 1040)
        assertEquals(Dimension(1350, 900), DesktopUiScale.fittedSize(1000, 700, minimum, usable))
        assertEquals(Dimension(1600, 1000), DesktopUiScale.fittedSize(1600, 1000, minimum, usable))
        assertEquals(Dimension(1920, 1040), DesktopUiScale.fittedSize(2400, 1200, minimum, usable))
        assertEquals(
            Dimension(1000, 700),
            DesktopUiScale.fittedSize(1000, 700, Dimension(900, 600), Dimension(1000, 700)),
        )
    }

    @Test fun fitScaleShrinksToKeepAWindowOnScreen() {
        val work = Dimension(1366, 728)
        assertEquals(2f, DesktopUiScale.fitScale(2f, 328f, 156f, work), 0f)
        assertEquals(728f / 484f, DesktopUiScale.fitScale(2f, 328f, 484f, work), 0.0001f)
        assertEquals(1366f / 1000f, DesktopUiScale.fitScale(2f, 1000f, 100f, work), 0.0001f)
        assertEquals(1.25f, DesktopUiScale.fitScale(1.25f, 328f, 484f, work), 0.0001f)
        assertEquals(2f, DesktopUiScale.fitScale(2f, 328f, 484f, null), 0f)
        assertEquals(DesktopUiScale.MIN, DesktopUiScale.fitScale(2f, 328f, 484f, Dimension(100, 100)), 0f)
    }

    @Test fun windowSizeClampsToTheWorkArea() {
        assertEquals(Dimension(656, 728), DesktopUiScale.windowSize(328f, 484f, 2f, Dimension(1366, 728)))
        assertEquals(Dimension(328, 484), DesktopUiScale.windowSize(328f, 484f, 1f, Dimension(1366, 728)))
    }

    @Test fun miniPlayerCornerStaysInsideTheWorkArea() {
        val work = java.awt.Rectangle(100, 50, 1366, 728)
        assertEquals(
            java.awt.Point(570, 110),
            DesktopMiniPlayer.cornerFor(1466, 778, Dimension(896, 668), work),
        )
        assertEquals(
            java.awt.Point(100, 50),
            DesktopMiniPlayer.cornerFor(100, 100, Dimension(896, 968), work),
        )
    }

    @Test fun minimumSizeScalesAndNeverExceedsUsableArea() {
        assertEquals(
            Dimension(1350, 900),
            DesktopUiScale.minimumSize(900.0, 600.0, 1.5f, usable = Dimension(1920, 1040)),
        )
        assertEquals(
            Dimension(1000, 700),
            DesktopUiScale.minimumSize(900.0, 600.0, 1.5f, usable = Dimension(1000, 700)),
        )
        assertEquals(
            Dimension(720, 480),
            DesktopUiScale.minimumSize(900.0, 600.0, 0.8f, usable = null),
        )
    }
}
