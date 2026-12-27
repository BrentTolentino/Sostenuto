package com.music.bitchord.desktop

import com.music.bitchord.data.model.Song
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class DesktopLocalMusicStateTest {

    private fun song(title: String) = Song(
        videoId = "local:$title",
        title = title,
        artist = "Artist",
        thumbnailUrl = null,
    )

    @Test
    fun eachTabKeepsItsOwnScrollPosition() {
        val state = DesktopLocalMusicState("local")
        val songs = state.listState()

        state.selectTab(DesktopLocalTab.ARTISTS)
        val artists = state.listState()

        assertNotSame(songs, artists)
        assertSame(songs, state.listState("tab:SONGS"))
        state.selectTab(DesktopLocalTab.SONGS)
        assertSame(songs, state.listState())
    }

    @Test
    fun listAndGridKeepSeparateScrollPositionsPerTab() {
        val state = DesktopLocalMusicState("local")
        val songsList = state.listState()
        val songsGrid = state.gridState()
        val artistsList = state.listState("tab:ARTISTS")

        assertNotSame(songsList as Any, songsGrid as Any)
        state.selectTab(DesktopLocalTab.ARTISTS)
        assertSame(artistsList, state.listState())
        state.selectTab(DesktopLocalTab.SONGS)
        assertSame(songsList, state.listState())
        assertSame(songsGrid, state.gridState())

        state.selectView(DesktopLibraryView.GRID)
        assertSame(songsGrid, state.gridState())
        state.selectView(DesktopLibraryView.LIST)
        assertSame(songsList, state.listState())
    }

    @Test
    fun openingAndClosingAGroupPreservesParentAndGroupScrollPositions() {
        val state = DesktopLocalMusicState("local")
        state.selectTab(DesktopLocalTab.ARTISTS)
        val parentList = state.listState()
        val parentGrid = state.gridState()

        val group = DesktopOpenGroup("Artist", listOf(song("A")))
        state.open(group)
        val groupList = state.listState()
        val groupGrid = state.gridState()
        assertNotSame(parentList, groupList)
        assertNotSame(parentGrid, groupGrid)

        state.closeGroup()
        assertSame(parentList, state.listState())
        assertSame(parentGrid, state.gridState())

        state.open(group)
        assertSame(groupList, state.listState())
        assertSame(groupGrid, state.gridState())
    }

    @Test
    fun eachTabReopensItsOwnGroupAfterSwitchingTabs() {
        val state = DesktopLocalMusicState("local")
        state.selectTab(DesktopLocalTab.ARTISTS)
        val artistsList = state.listState()
        val artistGroup = DesktopOpenGroup("Artist A", listOf(song("A")))
        state.open(artistGroup)
        val artistGroupList = state.listState()

        state.selectTab(DesktopLocalTab.ALBUMS)
        assertNull(state.openGroup)
        val albumGroup = DesktopOpenGroup("Album B", listOf(song("B")))
        state.open(albumGroup)
        val albumGroupList = state.listState()

        state.selectTab(DesktopLocalTab.ARTISTS)
        assertEquals(artistGroup, state.openGroup)
        assertSame(artistGroupList, state.listState())
        assertSame(artistsList, state.listState("tab:ARTISTS"))

        state.selectTab(DesktopLocalTab.ALBUMS)
        assertEquals(albumGroup, state.openGroup)
        assertSame(albumGroupList, state.listState())

        state.selectTab(DesktopLocalTab.SONGS)
        assertNull(state.openGroup)

        state.selectTab(DesktopLocalTab.ARTISTS)
        assertEquals(artistGroup, state.openGroup)
    }

    @Test
    fun pressingActiveTabAgainResetsThatTabsScrollPositionsOnly() {
        val state = DesktopLocalMusicState("local")
        val songsList = state.listState()
        val songsGrid = state.gridState()
        state.selectTab(DesktopLocalTab.ARTISTS)
        val artistsList = state.listState()
        val artistsGrid = state.gridState()

        state.selectTab(DesktopLocalTab.ARTISTS)

        assertEquals(DesktopLocalTab.ARTISTS, state.selectedTab)
        assertNull(state.openGroup)
        assertNotSame(artistsList, state.listState())
        assertNotSame(artistsGrid, state.gridState())
        assertSame(songsList, state.listState("tab:SONGS"))
        assertSame(songsGrid, state.gridState("tab:SONGS"))
    }

    @Test
    fun pressingActiveTabInsideAGroupReturnsToRootAtTheTop() {
        val state = DesktopLocalMusicState("local")
        state.selectTab(DesktopLocalTab.ARTISTS)
        val artistsList = state.listState()
        val group = DesktopOpenGroup("Artist", listOf(song("A")))
        state.open(group)
        val groupList = state.listState()

        state.selectTab(DesktopLocalTab.ARTISTS)

        assertNull(state.openGroup)
        assertNotSame(artistsList, state.listState())
        state.open(group)
        assertNotSame(groupList, state.listState())
    }

    @Test
    fun changingSearchClearsOpenGroupsInEveryTab() {
        val state = DesktopLocalMusicState("local")
        state.selectTab(DesktopLocalTab.ARTISTS)
        state.open(DesktopOpenGroup("Artist", listOf(song("A"))))
        state.selectTab(DesktopLocalTab.ALBUMS)
        state.open(DesktopOpenGroup("Album", listOf(song("B"))))

        state.updateSearchQuery("blue")

        assertNull(state.openGroup)
        state.selectTab(DesktopLocalTab.ARTISTS)
        assertNull(state.openGroup)
    }

    @Test
    fun changingSearchResetsScrollPositionsAndRepeatingItDoesNot() {
        val state = DesktopLocalMusicState("local")
        val beforeList = state.listState()
        val beforeGrid = state.gridState()

        state.updateSearchQuery("blue")
        val afterList = state.listState()
        val afterGrid = state.gridState()
        assertNotSame(beforeList, afterList)
        assertNotSame(beforeGrid, afterGrid)

        state.updateSearchQuery("blue")
        assertSame(afterList, state.listState())
        assertSame(afterGrid, state.gridState())
    }

    @Test
    fun searchAndSortCloseAnOpenGroup() {
        val state = DesktopLocalMusicState("local")
        state.selectTab(DesktopLocalTab.ARTISTS)
        val group = DesktopOpenGroup("Artist", listOf(song("A")))

        state.open(group)
        state.updateSearchQuery("blue")
        assertNull(state.openGroup)

        state.open(group)
        state.selectSort(DesktopLibrarySort.SAMPLE_RATE_DESC)
        assertNull(state.openGroup)
    }

    @Test
    fun changingFilterClosesTheGroupAndResetsOnlyWhenChanged() {
        val state = DesktopLocalMusicState("local")
        state.selectTab(DesktopLocalTab.ARTISTS)
        val parentList = state.listState()
        val group = DesktopOpenGroup("Artist", listOf(song("A")))
        state.open(group)
        val groupList = state.listState()

        state.updateQualityFilter(DesktopQualityFilter.ALL)
        assertNotNull(state.openGroup)
        assertSame(groupList, state.listState())

        state.updateQualityFilter(DesktopQualityFilter.LOSSLESS)
        assertNull(state.openGroup)
        assertNotSame(parentList, state.listState())
    }

    @Test
    fun sortIsSavedAndResetsScrollPositionsOnlyWhenChanged() {
        val saved = mutableMapOf<String, String>()
        val state = DesktopLocalMusicState(
            persistenceKey = "local",
            savePreference = { key, value -> saved[key] = value },
        )
        val before = state.listState()

        state.selectSort(DesktopLibrarySort.TITLE_ASC)
        assertTrue(saved.isEmpty())
        assertSame(before, state.listState())

        state.selectSort(DesktopLibrarySort.SAMPLE_RATE_DESC)
        assertEquals(mapOf("local_sort" to "SAMPLE_RATE_DESC"), saved)
        assertNotSame(before, state.listState())
    }

    @Test
    fun viewIsSavedWithoutResettingScrollPositions() {
        val saved = mutableMapOf<String, String>()
        val state = DesktopLocalMusicState(
            persistenceKey = "downloaded",
            savePreference = { key, value -> saved[key] = value },
        )
        val list = state.listState()
        val grid = state.gridState()

        state.selectView(DesktopLibraryView.GRID)
        assertEquals(mapOf("downloaded_view" to "GRID"), saved)
        assertSame(list, state.listState())
        assertSame(grid, state.gridState())

        state.toggleView()
        assertEquals(DesktopLibraryView.LIST, state.view)
        assertEquals("LIST", saved["downloaded_view"])
    }

    @Test
    fun restoreReadsSavedViewAndSortWithSafeFallbacks() {
        val restored = DesktopLocalMusicState.restore(
            persistenceKey = "local",
            savedView = "GRID",
            savedSort = "SAMPLE_RATE_DESC",
            savePreference = { _, _ -> },
        )
        assertEquals(DesktopLibraryView.GRID, restored.view)
        assertEquals(DesktopLibrarySort.SAMPLE_RATE_DESC, restored.sort)

        assertEquals(DesktopLibraryView.LIST, DesktopLocalMusicState.parseView("bogus"))
        assertEquals(DesktopLibraryView.LIST, DesktopLocalMusicState.parseView(null))
        assertEquals(DesktopLibrarySort.TITLE_ASC, DesktopLocalMusicState.parseSort("bogus"))
        assertEquals(DesktopLibrarySort.TITLE_ASC, DesktopLocalMusicState.parseSort(null))
    }
}
