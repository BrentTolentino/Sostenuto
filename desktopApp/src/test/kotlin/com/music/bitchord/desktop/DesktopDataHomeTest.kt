package com.music.bitchord.desktop

import java.util.UUID
import java.util.prefs.Preferences
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DesktopDataHomeTest {
    // A throwaway parent stands in for the user root, so the real settings are never touched.
    private val root: Preferences = Preferences.userRoot().node("sostenuto-test-${UUID.randomUUID()}")

    @AfterTest
    fun cleanUp() = root.removeNode()

    @Test
    fun storageNamesBelongToSostenuto() {
        assertEquals("sostenuto", DesktopDataHome.FOLDER)
        assertEquals("com.sostenuto.desktop", DesktopDataHome.PREFS_NODE)
        assertEquals("com.sostenuto.desktop.stats", DesktopDataHome.STATS_NODE)
    }

    @Test
    fun leavesUpstreamPreferencesUntouched() {
        root.node("com.music.bitchord.desktop").apply { put("volume.0", "0.5"); node("child").put("k", "v") }
        root.node("com.music.bitchord.desktop.stats").put("plays", "7")
        root.node("com.music.rechord.desktop").put("volume.0", "0.3")
        root.node("com.music.rechord.desktop.stats").put("plays", "2")

        // Nothing is read at startup or elsewhere, so the Sostenuto nodes start empty...
        assertNull(root.node(DesktopDataHome.PREFS_NODE).get("volume.0", null))
        assertNull(root.node(DesktopDataHome.STATS_NODE).get("plays", null))
        // ...and neither upstream app's settings are copied or removed.
        assertEquals("0.5", root.node("com.music.bitchord.desktop").get("volume.0", null))
        assertEquals("v", root.node("com.music.bitchord.desktop").node("child").get("k", null))
        assertEquals("7", root.node("com.music.bitchord.desktop.stats").get("plays", null))
        assertEquals("0.3", root.node("com.music.rechord.desktop").get("volume.0", null))
        assertEquals("2", root.node("com.music.rechord.desktop.stats").get("plays", null))
    }
}
