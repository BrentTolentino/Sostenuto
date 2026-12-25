package com.music.bitchord.desktop

import androidx.compose.foundation.HorizontalScrollbar
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The desktop scrollbar the Search and Queue panes already draw: thin, rounded, and white at
 * low opacity until hovered.
 */
private val DesktopScrollbarStyle = ScrollbarStyle(
    minimalHeight = 32.dp,
    thickness = 6.dp,
    shape = RoundedCornerShape(3.dp),
    hoverDurationMillis = 200,
    unhoverColor = Color.White.copy(alpha = 0.18f),
    hoverColor = Color.White.copy(alpha = 0.42f),
)

/** Room a vertical scrollbar needs at the trailing edge of its content. */
internal val DesktopScrollbarGutter = 10.dp

/**
 * The trailing inset a panel's scrolling content needs for its scrollbar: on a page the rows run
 * to the edge of the page column, while on a card the panel's own inset already clears the bar.
 */
@Composable
internal fun panelScrollbarGutter(): Dp =
    if (LocalDesktopPanelIsPage.current) DesktopScrollbarGutter else 0.dp

@Composable
internal fun DesktopVerticalScrollbar(state: ScrollState, modifier: Modifier = Modifier) {
    if (!state.canScrollBackward && !state.canScrollForward) return
    VerticalScrollbar(
        adapter = rememberScrollbarAdapter(state),
        modifier = modifier,
        style = DesktopScrollbarStyle,
    )
}

@Composable
internal fun DesktopVerticalScrollbar(state: LazyListState, modifier: Modifier = Modifier) {
    if (!state.canScrollBackward && !state.canScrollForward) return
    VerticalScrollbar(
        adapter = rememberScrollbarAdapter(state),
        modifier = modifier,
        style = DesktopScrollbarStyle,
    )
}

@Composable
internal fun DesktopVerticalScrollbar(state: LazyGridState, modifier: Modifier = Modifier) {
    if (!state.canScrollBackward && !state.canScrollForward) return
    VerticalScrollbar(
        adapter = rememberScrollbarAdapter(state),
        modifier = modifier,
        style = DesktopScrollbarStyle,
    )
}

@Composable
internal fun DesktopHorizontalScrollbar(state: LazyListState, modifier: Modifier = Modifier) {
    if (!state.canScrollBackward && !state.canScrollForward) return
    HorizontalScrollbar(
        adapter = rememberScrollbarAdapter(state),
        modifier = modifier,
        style = DesktopScrollbarStyle,
    )
}

@Composable
internal fun DesktopLazyColumn(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentModifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    content: LazyListScope.() -> Unit,
) {
    Box(modifier) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().then(contentModifier),
            state = state,
            contentPadding = contentPadding,
            verticalArrangement = verticalArrangement,
            horizontalAlignment = horizontalAlignment,
            content = content,
        )
        Box(Modifier.matchParentSize()) {
            DesktopVerticalScrollbar(state, Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(end = 2.dp))
        }
    }
}

@Composable
internal fun DesktopLazyVerticalGrid(
    columns: GridCells,
    modifier: Modifier = Modifier,
    state: LazyGridState = rememberLazyGridState(),
    contentModifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    content: LazyGridScope.() -> Unit,
) {
    Box(modifier) {
        LazyVerticalGrid(
            columns = columns,
            modifier = Modifier.fillMaxWidth().then(contentModifier),
            state = state,
            contentPadding = contentPadding,
            verticalArrangement = verticalArrangement,
            horizontalArrangement = horizontalArrangement,
            content = content,
        )
        Box(Modifier.matchParentSize()) {
            DesktopVerticalScrollbar(state, Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(end = 2.dp))
        }
    }
}
