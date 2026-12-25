package com.music.bitchord.desktop

import com.music.bitchord.data.settings.NowPlayingLayout
import com.music.bitchord.data.settings.VinylAppearance
import com.music.bitchord.data.settings.VinylColorMode
import com.music.bitchord.data.settings.VinylFinish
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopPlayerStyleTest {

    @Test
    fun vinylShowsTheWholeRecord() {
        val style = DesktopPlayerStyle.VINYL
        assertEquals(NowPlayingLayout.VINYL, style.layout)
        assertTrue(style.fullDisc)
        assertEquals(true, style.look.vinylFullDisc)
    }

    @Test
    fun vinylKeepsItsBlackRecordAppearance() {
        val vinyl = DesktopPlayerStyle.VINYL
        assertEquals(VinylAppearance(), vinyl.vinyl)
        assertEquals(VinylColorMode.BLACK, vinyl.vinyl.colorMode)
        assertEquals(VinylAppearance(), vinyl.look.vinylAppearance)
    }

    @Test
    fun turntableStillShowsTheWholePictureDisc() {
        val turntable = DesktopPlayerStyle.TURNTABLE
        assertTrue(turntable.fullDisc)
        assertEquals(
            VinylAppearance(colorMode = VinylColorMode.ALBUM, finish = VinylFinish.PICTURE_DISC),
            turntable.vinyl,
        )
    }

    @Test
    fun otherStylesKeepTheirLayoutsAndDiscBehaviour() {
        assertEquals(NowPlayingLayout.DEFAULT, DesktopPlayerStyle.CLASSIC.layout)
        assertFalse(DesktopPlayerStyle.CLASSIC.fullDisc)
        assertEquals(false, DesktopPlayerStyle.CLASSIC.look.vinylFullDisc)

        assertEquals(NowPlayingLayout.POSTER, DesktopPlayerStyle.POSTER.layout)
        assertFalse(DesktopPlayerStyle.POSTER.fullDisc)
        assertEquals(false, DesktopPlayerStyle.POSTER.look.vinylFullDisc)

        assertEquals(NowPlayingLayout.POSTER, DesktopPlayerStyle.PULSE.layout)
        assertFalse(DesktopPlayerStyle.PULSE.fullDisc)
        assertEquals(false, DesktopPlayerStyle.PULSE.look.vinylFullDisc)
    }
}
