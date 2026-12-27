package com.music.bitchord.desktop

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopSettingsFoldTest {

    @Test
    fun everyGroupStartsCollapsedWhenNothingIsExpanded() {
        val expanded = mutableListOf<String>()
        assertTrue(settingsGroupCollapsed("", "Playback", expanded))
        assertTrue(settingsGroupCollapsed("", "Appearance", expanded))
        assertTrue(settingsGroupCollapsed("", "Audio output", expanded))
    }

    @Test
    fun groupsOpenedDuringThisVisitStayOpen() {
        val expanded = listOf("Playback")
        assertFalse(settingsGroupCollapsed("", "Playback", expanded))
        assertTrue(settingsGroupCollapsed("", "Appearance", expanded))
    }

    @Test
    fun searchingOpensGroupsRegardlessOfTheOpenSet() {
        assertFalse(settingsGroupCollapsed("lyrics", "Playback", emptyList()))
        assertFalse(settingsGroupCollapsed("output", "Audio output", emptyList()))
    }
}
