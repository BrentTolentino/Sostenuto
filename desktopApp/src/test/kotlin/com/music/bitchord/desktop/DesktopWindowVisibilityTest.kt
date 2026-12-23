package com.music.bitchord.desktop

import com.music.bitchord.desktop.DesktopWindowVisibility.CloseAction
import com.music.bitchord.desktop.DesktopWindowVisibility.CloseDecision
import com.music.bitchord.desktop.DesktopWindowVisibility.CloseOutcome
import java.awt.Frame
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopWindowVisibilityTest {

    @Test fun decideCloseKeepsExistingExitWhenCloseToTrayIsOff() {
        for (tray in listOf(true, false)) {
            for (quit in listOf(true, false)) {
                assertEquals(
                    CloseDecision.EXIT,
                    DesktopWindowVisibility.decideClose(closeToTray = false, trayAvailable = tray, hasNonTrayQuit = quit),
                    "tray=$tray quit=$quit",
                )
            }
        }
    }

    @Test fun decideCloseHidesWhenTrayIsRegistered() {
        for (quit in listOf(true, false)) {
            assertEquals(CloseDecision.HIDE_TO_TRAY, DesktopWindowVisibility.decideClose(true, true, quit))
        }
    }

    @Test fun decideCloseNeverStrandsTheWindowWithoutATray() {
        assertEquals(
            CloseDecision.MINIMIZE,
            DesktopWindowVisibility.decideClose(closeToTray = true, trayAvailable = false, hasNonTrayQuit = true),
        )
        assertEquals(
            CloseDecision.EXIT,
            DesktopWindowVisibility.decideClose(closeToTray = true, trayAvailable = false, hasNonTrayQuit = false),
        )
    }

    @Test fun quitPreferenceAlwaysExits() {
        for (isLinux in listOf(true, false)) {
            for (closeToTray in listOf(true, false)) {
                for (tray in listOf(true, false)) {
                    for (mini in listOf(true, false)) {
                        for (quit in listOf(true, false)) {
                            assertEquals(
                                CloseOutcome.EXIT,
                                DesktopWindowVisibility.closeOutcome(
                                    isLinux = isLinux,
                                    action = CloseAction.QUIT,
                                    closeToTray = closeToTray,
                                    trayAvailable = tray,
                                    miniPlayerTakesOver = mini,
                                    hasNonTrayQuit = quit,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }

    @Test fun linuxTrayPresentAsksOrHides() {
        assertEquals(
            CloseOutcome.PROMPT,
            DesktopWindowVisibility.closeOutcome(true, CloseAction.ASK, true, true, false, true),
        )
        assertEquals(
            CloseOutcome.HIDE_TO_TRAY,
            DesktopWindowVisibility.closeOutcome(true, CloseAction.BACKGROUND, true, true, false, true),
        )
        // A playing mini player does not change a tray-backed close.
        assertEquals(
            CloseOutcome.HIDE_TO_TRAY,
            DesktopWindowVisibility.closeOutcome(true, CloseAction.BACKGROUND, true, true, true, true),
        )
    }

    @Test fun linuxWithoutTrayMinimizesOrExitsInsteadOfHiding() {
        assertEquals(
            CloseOutcome.MINIMIZE,
            DesktopWindowVisibility.closeOutcome(true, CloseAction.ASK, true, false, false, true),
        )
        assertEquals(
            CloseOutcome.MINIMIZE,
            DesktopWindowVisibility.closeOutcome(true, CloseAction.BACKGROUND, true, false, false, true),
        )
        assertEquals(
            CloseOutcome.MINIMIZE,
            DesktopWindowVisibility.closeOutcome(true, CloseAction.ASK, true, false, true, true),
        )
        assertEquals(
            CloseOutcome.EXIT,
            DesktopWindowVisibility.closeOutcome(true, CloseAction.BACKGROUND, true, false, false, false),
        )
        assertEquals(
            CloseOutcome.EXIT,
            DesktopWindowVisibility.closeOutcome(true, CloseAction.ASK, true, false, false, false),
        )
    }

    @Test fun linuxCloseToTrayOffKeepsExistingMiniPlayerBehaviour() {
        for (action in listOf(CloseAction.ASK, CloseAction.BACKGROUND)) {
            assertEquals(
                CloseOutcome.EXIT,
                DesktopWindowVisibility.closeOutcome(true, action, false, true, false, true),
            )
            assertEquals(
                CloseOutcome.EXIT,
                DesktopWindowVisibility.closeOutcome(true, action, false, false, false, true),
            )
        }
        assertEquals(
            CloseOutcome.PROMPT,
            DesktopWindowVisibility.closeOutcome(true, CloseAction.ASK, false, false, true, true),
        )
        assertEquals(
            CloseOutcome.HIDE_TO_TRAY,
            DesktopWindowVisibility.closeOutcome(true, CloseAction.BACKGROUND, false, false, true, true),
        )
    }

    @Test fun nonLinuxBehaviourIsUnchanged() {
        for (tray in listOf(true, false)) {
            for (action in listOf(CloseAction.ASK, CloseAction.BACKGROUND)) {
                assertEquals(
                    CloseOutcome.EXIT,
                    DesktopWindowVisibility.closeOutcome(false, action, false, tray, false, true),
                )
            }
            assertEquals(
                CloseOutcome.PROMPT,
                DesktopWindowVisibility.closeOutcome(false, CloseAction.ASK, true, tray, false, true),
            )
            assertEquals(
                CloseOutcome.HIDE_TO_TRAY,
                DesktopWindowVisibility.closeOutcome(false, CloseAction.BACKGROUND, true, tray, false, true),
            )
            assertEquals(
                CloseOutcome.PROMPT,
                DesktopWindowVisibility.closeOutcome(false, CloseAction.ASK, false, tray, true, true),
            )
            assertEquals(
                CloseOutcome.HIDE_TO_TRAY,
                DesktopWindowVisibility.closeOutcome(false, CloseAction.BACKGROUND, false, tray, true, true),
            )
        }
    }

    @Test fun trayProviderFailuresCountAsNoTray() {
        assertTrue(DesktopWindowVisibility.readTrayAvailable { true })
        assertFalse(DesktopWindowVisibility.readTrayAvailable { false })
        assertFalse(DesktopWindowVisibility.readTrayAvailable { error("watcher went away") })
    }

    @Test fun extendedStateHelpersTrackOnlyIconified() {
        val minimized = DesktopWindowVisibility.minimizeExtendedState(Frame.MAXIMIZED_BOTH)
        assertTrue(DesktopWindowVisibility.isIconified(minimized))
        assertEquals(Frame.MAXIMIZED_BOTH, minimized and Frame.MAXIMIZED_BOTH)

        val restored = DesktopWindowVisibility.restoreExtendedState(minimized)
        assertFalse(DesktopWindowVisibility.isIconified(restored))
        assertEquals(Frame.MAXIMIZED_BOTH, restored)
        assertEquals(Frame.NORMAL, DesktopWindowVisibility.restoreExtendedState(Frame.ICONIFIED))
    }

    @Test fun waylandSessionDetection() {
        assertFalse(DesktopWindowVisibility.isWaylandSession(emptyMap()))
        assertFalse(DesktopWindowVisibility.isWaylandSession(mapOf("XDG_SESSION_TYPE" to "x11")))
        assertTrue(DesktopWindowVisibility.isWaylandSession(mapOf("XDG_SESSION_TYPE" to "wayland")))
        assertTrue(DesktopWindowVisibility.isWaylandSession(mapOf("WAYLAND_DISPLAY" to "wayland-0")))
        assertFalse(DesktopWindowVisibility.isWaylandSession(mapOf("WAYLAND_DISPLAY" to "")))
    }

    @Test fun onCloseRequestAsksOnlyWhenThereIsAWayToKeepPlaying() {
        val savedAction = DesktopWindowVisibility.closeAction.value
        val savedKeep = DesktopWindowVisibility.keepRunningWhenClosed
        val savedTray = DesktopWindowVisibility.trayAvailable
        val savedPrompt = DesktopWindowVisibility.closePrompt.value
        val savedVisible = DesktopWindowVisibility.visible.value
        try {
            DesktopWindowVisibility.closeAction.value = CloseAction.ASK
            DesktopWindowVisibility.keepRunningWhenClosed = true
            DesktopWindowVisibility.closePrompt.value = false

            DesktopWindowVisibility.trayAvailable = { true }
            assertFalse(DesktopWindowVisibility.onCloseRequest())
            assertTrue(DesktopWindowVisibility.closePrompt.value, "a registered tray can keep the app running")
            assertTrue(DesktopWindowVisibility.visible.value, "the window stays up while it asks")
            DesktopWindowVisibility.closePrompt.value = false

            DesktopWindowVisibility.trayAvailable = { false }
            assertFalse(DesktopWindowVisibility.onCloseRequest())
            assertFalse(DesktopWindowVisibility.closePrompt.value, "no tray means nothing to ask about")
            assertTrue(DesktopWindowVisibility.visible.value, "minimizing keeps the window available")
        } finally {
            DesktopWindowVisibility.closePrompt.value = savedPrompt
            DesktopWindowVisibility.trayAvailable = savedTray
            DesktopWindowVisibility.keepRunningWhenClosed = savedKeep
            DesktopWindowVisibility.closeAction.value = savedAction
            if (!savedVisible) DesktopWindowVisibility.show()
        }
    }

    @Test fun linuxHasANonTrayQuit() {
        assertTrue(DesktopWindowVisibility.HAS_NON_TRAY_QUIT)
    }
}
