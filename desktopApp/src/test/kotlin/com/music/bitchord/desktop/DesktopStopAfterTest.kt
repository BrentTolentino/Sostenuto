package com.music.bitchord.desktop

import com.music.bitchord.data.model.Song
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopStopAfterTest {

    private fun songs(vararg ids: String) = ids.map { Song(it, it.uppercase(), "Artist", null) }

    @Test
    fun noSelectionHasNoTarget() {
        val queue = songs("a", "b", "c")

        assertNull(DesktopStopAfter.targetIndex(queue, 0, null))
        assertNull(DesktopStopAfter.target(queue, 1, null))
        assertFalse(DesktopStopAfter.isStopTrack(queue, 1, null))
    }

    @Test
    fun aTargetAtOrAheadOfTheCurrentRowIsValid() {
        val queue = songs("a", "b", "c")

        assertEquals(1, DesktopStopAfter.targetIndex(queue, 0, "b"))
        assertEquals(0, DesktopStopAfter.targetIndex(queue, 0, "a"))
        assertEquals("b", DesktopStopAfter.target(queue, 0, "b")?.videoId)
        assertNull(DesktopStopAfter.targetIndex(queue, 2, "b"))
    }

    @Test
    fun aRemovedOrBehindTargetIsNoLongerAStoppingPoint() {
        val queue = songs("a", "c")

        assertNull(DesktopStopAfter.targetIndex(queue, 0, "b"))
        assertNull(DesktopStopAfter.targetIndex(queue, 1, "a"))
        assertEquals(1, DesktopStopAfter.targetIndex(queue, 1, "c"))
        assertNull(DesktopStopAfter.targetIndex(emptyList(), 0, "a"))
        assertNull(DesktopStopAfter.targetIndex(queue, -1, "a"))
    }

    @Test
    fun duplicateSongsAreToldApartByQueueEntry() {
        val first = Song("a", "A", "Artist", null, queueEntryId = "entry-1")
        val second = Song("a", "A", "Artist", null, queueEntryId = "entry-2")
        val queue = listOf(first, second)

        assertEquals("entry-1", DesktopStopAfter.key(first))
        assertEquals(1, DesktopStopAfter.targetIndex(queue, 0, "entry-2"))
        assertFalse(DesktopStopAfter.isStopTrack(queue, 0, "entry-2"))
        assertTrue(DesktopStopAfter.isStopTrack(queue, 1, "entry-2"))
    }

    @Test
    fun nothingIsPreparedOnTheStoppingTrack() {
        val queue = songs("a", "b", "c")

        assertNull(
            DesktopStopAfter.nextToPrepare(
                songs = queue,
                currentIndex = 1,
                currentVideoId = "b",
                repeatOne = false,
                repeatAll = true,
                targetKey = "b",
            ),
        )
    }

    @Test
    fun theNextTrackIsPreparedUntilTheStoppingTrackIsReached() {
        val queue = songs("a", "b", "c")

        assertEquals(
            "b",
            DesktopStopAfter.nextToPrepare(
                songs = queue,
                currentIndex = 0,
                currentVideoId = "a",
                repeatOne = false,
                repeatAll = false,
                targetKey = "c",
            )?.videoId,
        )
        assertEquals(
            "c",
            DesktopStopAfter.nextToPrepare(
                songs = queue,
                currentIndex = 1,
                currentVideoId = "b",
                repeatOne = false,
                repeatAll = false,
                targetKey = "c",
            )?.videoId,
        )
    }

    @Test
    fun repeatOneAndQueueEndsPrepareNothingUnlessRepeatAllWraps() {
        val queue = songs("a", "b")

        assertNull(
            DesktopStopAfter.nextToPrepare(
                songs = queue,
                currentIndex = 0,
                currentVideoId = "a",
                repeatOne = true,
                repeatAll = false,
                targetKey = null,
            ),
        )
        assertNull(
            DesktopStopAfter.nextToPrepare(
                songs = queue,
                currentIndex = 1,
                currentVideoId = "b",
                repeatOne = false,
                repeatAll = false,
                targetKey = null,
            ),
        )
        assertEquals(
            "a",
            DesktopStopAfter.nextToPrepare(
                songs = queue,
                currentIndex = 1,
                currentVideoId = "b",
                repeatOne = false,
                repeatAll = true,
                targetKey = null,
            )?.videoId,
        )
    }

    @Test
    fun anUnknownCurrentTrackPreparesNothing() {
        val queue = songs("a", "b")

        assertNull(
            DesktopStopAfter.nextToPrepare(
                songs = queue,
                currentIndex = 0,
                currentVideoId = "missing",
                repeatOne = false,
                repeatAll = true,
                targetKey = null,
            ),
        )
        assertNull(
            DesktopStopAfter.nextToPrepare(
                songs = emptyList(),
                currentIndex = 0,
                currentVideoId = "a",
                repeatOne = false,
                repeatAll = true,
                targetKey = null,
            ),
        )
        assertNull(
            DesktopStopAfter.nextToPrepare(
                songs = queue,
                currentIndex = 0,
                currentVideoId = null,
                repeatOne = false,
                repeatAll = true,
                targetKey = null,
            ),
        )
    }
}
