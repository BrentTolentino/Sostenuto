package com.music.bitchord.data.innertube

/**
 * Brings a chosen channel selection in line with the identity the refreshed
 * shell reports.
 *
 * Google answers an `onBehalfOfUser` it cannot tie to the active cookie with
 * 401. When the shell is signed out, a previously chosen selection is stale and
 * must be dropped so a retry does not keep sending it. A personal selection
 * that matches the shell's account (or a brand selection for the same page)
 * takes the shell's fresh pairing. A selection for a different profile stands:
 * the shell only reports its own default identity, and a multi-account or
 * brand-channel choice is deliberate.
 */
internal fun reconcileChannelSelection(
    selected: Innertube.ChannelSelection?,
    freshPageId: String?,
    freshDataSyncId: String?,
    freshAuthUser: String,
): Innertube.ChannelSelection? {
    if (selected == null) return null
    if (freshDataSyncId == null) return null
    val samePersonal = selected.pageId == null && freshPageId == null &&
        (selected.authUser == null || selected.authUser == freshAuthUser)
    val sameBrand = selected.pageId != null && selected.pageId == freshPageId
    if (!samePersonal && !sameBrand) return selected
    val authUser = selected.authUser ?: freshAuthUser
    if (selected.dataSyncId == freshDataSyncId && selected.authUser == authUser) return selected
    return Innertube.ChannelSelection(
        pageId = selected.pageId ?: freshPageId,
        dataSyncId = freshDataSyncId,
        authUser = authUser,
    )
}
