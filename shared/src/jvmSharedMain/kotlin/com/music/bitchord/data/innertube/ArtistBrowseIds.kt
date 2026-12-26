package com.music.bitchord.data.innertube

/**
 * The channel id an artist browse should use.
 *
 * YouTube Music's library hands out artist rows and song credits under
 * `MPLAUC…`, the library's own view of the `UC…` channel. `/browse` only
 * accepts the channel id and answers `MPLAUC…` with 401, so library artist
 * links and credits are normalised before they reach the network or the UI
 * (the web client strips the same `MPLA` prefix).
 */
fun canonicalArtistBrowseId(browseId: String): String =
    if (browseId.startsWith("MPLAUC")) browseId.removePrefix("MPLA") else browseId
