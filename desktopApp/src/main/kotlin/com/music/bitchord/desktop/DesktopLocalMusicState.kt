package com.music.bitchord.desktop

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.music.bitchord.data.model.Song

/** An artist, album, or folder opened from one of the grouped Local Music tabs. */
internal data class DesktopOpenGroup(val name: String, val songs: List<Song>)

/**
 * What Local Music and Downloads remember while the app stays open: the selected tab, search,
 * quality filter, view, sort, open group per tab, and a scroll position for every surface visited.
 *
 * Held above the page so switching sidebar icons or leaving the page does not dispose it. Only
 * view and sort are written to disk; everything else lives for the session, until the app closes.
 */
internal class DesktopLocalMusicState(
    private val persistenceKey: String,
    initialView: DesktopLibraryView = DesktopLibraryView.LIST,
    initialSort: DesktopLibrarySort = DesktopLibrarySort.TITLE_ASC,
    private val savePreference: (String, String) -> Unit = { _, _ -> },
) {
    var selectedTab by mutableStateOf(DesktopLocalTab.SONGS)
        private set
    var searchQuery by mutableStateOf("")
        private set
    var qualityFilter by mutableStateOf(DesktopQualityFilter.ALL)
        private set
    var view by mutableStateOf(initialView)
        private set
    var sort by mutableStateOf(initialSort)
        private set

    // Each tab remembers which artist, album, or folder was left open in it, so switching away
    // and returning picks that group up again instead of dropping back to the tab's root list.
    private val openGroupsByTab = mutableStateMapOf<DesktopLocalTab, DesktopOpenGroup>()

    /** The group currently open in the selected tab, if any. */
    val openGroup: DesktopOpenGroup?
        get() = openGroupsByTab[selectedTab]

    // Lists and grids scroll differently and a tab can be viewed either way, so each surface gets
    // its own state. Resetting replaces these entries, so the version below subscribes whoever
    // calls [listState]/[gridState] during composition to the reset.
    private val listScrolls = mutableMapOf<String, LazyListState>()
    private val gridScrolls = mutableMapOf<String, LazyGridState>()
    private var scrollRevision by mutableStateOf(0)

    /** The list surface currently on screen: the open group, or the selected tab's main list. */
    val scrollKey: String
        get() = openGroup?.let { "group:${selectedTab.name}:${it.name}" }
            ?: "tab:${selectedTab.name}"

    fun listState(key: String = scrollKey): LazyListState {
        observeScrollRevision()
        return listScrolls.getOrPut(key) { LazyListState() }
    }

    fun gridState(key: String = scrollKey): LazyGridState {
        observeScrollRevision()
        return gridScrolls.getOrPut(key) { LazyGridState() }
    }

    /**
     * Switches to [tab], restoring that tab's own open group and scroll positions. Pressing the
     * already selected tab again returns to that tab's root and scrolls it back to the top.
     */
    fun selectTab(tab: DesktopLocalTab) {
        if (tab == selectedTab) {
            openGroupsByTab.remove(tab)
            resetTabScrolls(tab)
            return
        }
        selectedTab = tab
    }

    fun updateSearchQuery(query: String) {
        if (query == searchQuery) return
        searchQuery = query
        // Open groups hold snapshots of their songs; the search results are elsewhere.
        openGroupsByTab.clear()
        resetScrolls()
    }

    fun updateQualityFilter(filter: DesktopQualityFilter) {
        if (filter == qualityFilter) return
        qualityFilter = filter
        // A group opened before the filter may hold no matching track.
        openGroupsByTab.clear()
        resetScrolls()
    }

    fun selectSort(next: DesktopLibrarySort) {
        if (next == sort) return
        sort = next
        savePreference("${persistenceKey}_sort", next.name)
        // Open groups' snapshots are in the old order; show the newly sorted groups instead.
        openGroupsByTab.clear()
        resetScrolls()
    }

    fun selectView(next: DesktopLibraryView) {
        if (next == view) return
        view = next
        savePreference("${persistenceKey}_view", next.name)
    }

    fun toggleView() {
        selectView(if (view == DesktopLibraryView.LIST) DesktopLibraryView.GRID else DesktopLibraryView.LIST)
    }

    fun open(group: DesktopOpenGroup) {
        openGroupsByTab[selectedTab] = group
    }

    fun closeGroup() {
        openGroupsByTab.remove(selectedTab)
    }

    @Suppress("UNUSED_EXPRESSION")
    private fun observeScrollRevision() {
        scrollRevision
    }

    private fun resetScrolls() {
        listScrolls.clear()
        gridScrolls.clear()
        scrollRevision++
    }

    private fun resetTabScrolls(tab: DesktopLocalTab) {
        val tabKey = "tab:${tab.name}"
        val groupPrefix = "group:${tab.name}:"
        listScrolls.keys.filter { it == tabKey || it.startsWith(groupPrefix) }.forEach(listScrolls::remove)
        gridScrolls.keys.filter { it == tabKey || it.startsWith(groupPrefix) }.forEach(gridScrolls::remove)
        scrollRevision++
    }

    companion object {
        fun restore(
            persistenceKey: String,
            savedView: String?,
            savedSort: String?,
            savePreference: (String, String) -> Unit,
        ): DesktopLocalMusicState = DesktopLocalMusicState(
            persistenceKey = persistenceKey,
            initialView = parseView(savedView),
            initialSort = parseSort(savedSort),
            savePreference = savePreference,
        )

        internal fun parseView(saved: String?): DesktopLibraryView =
            if (saved == DesktopLibraryView.GRID.name) DesktopLibraryView.GRID else DesktopLibraryView.LIST

        internal fun parseSort(saved: String?): DesktopLibrarySort =
            runCatching { DesktopLibrarySort.valueOf(saved.orEmpty()) }
                .getOrDefault(DesktopLibrarySort.TITLE_ASC)
    }
}
