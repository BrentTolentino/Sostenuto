package com.music.bitchord.data.innertube

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class ChannelSelectionReconcileTest {

    @Test
    fun signedOutShell_dropsStaleSelection() {
        val selected = Innertube.ChannelSelection(null, "old-sync", "0")
        assertNull(reconcileChannelSelection(selected, null, null, "0"))
    }

    @Test
    fun matchingPersonalSelection_takesFreshIdentity() {
        val selected = Innertube.ChannelSelection(null, "old-sync", "0")
        val fresh = reconcileChannelSelection(selected, null, "new-sync", "0")
        assertEquals("new-sync", fresh?.dataSyncId)
        assertEquals("0", fresh?.authUser)
        assertNull(fresh?.pageId)
    }

    @Test
    fun personalSelectionWithoutAuthUser_takesFreshIdentity() {
        val selected = Innertube.ChannelSelection(null, "old-sync", null)
        val fresh = reconcileChannelSelection(selected, null, "new-sync", "2")
        assertEquals("new-sync", fresh?.dataSyncId)
        assertEquals("2", fresh?.authUser)
    }

    @Test
    fun differentPersonalAccount_keepsSelection() {
        val selected = Innertube.ChannelSelection(null, "account-one", "0")
        assertSame(selected, reconcileChannelSelection(selected, null, "account-two", "1"))
    }

    @Test
    fun sameBrandPage_takesFreshIdentity() {
        val selected = Innertube.ChannelSelection("page-1", "page-1", null)
        val fresh = reconcileChannelSelection(selected, "page-1", "fresh-page-1", "3")
        assertEquals("page-1", fresh?.pageId)
        assertEquals("fresh-page-1", fresh?.dataSyncId)
        assertEquals("3", fresh?.authUser)
    }

    @Test
    fun differentBrandPage_keepsSelection() {
        val selected = Innertube.ChannelSelection("page-1", "page-1", "0")
        assertSame(selected, reconcileChannelSelection(selected, "page-2", "page-2", "0"))
    }

    @Test
    fun unchangedIdentity_returnsSameSelection() {
        val selected = Innertube.ChannelSelection(null, "sync", "0")
        assertSame(selected, reconcileChannelSelection(selected, null, "sync", "0"))
    }
}
