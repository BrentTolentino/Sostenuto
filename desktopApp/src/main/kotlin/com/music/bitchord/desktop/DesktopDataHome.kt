package com.music.bitchord.desktop

/**
 * Sostenuto's own storage names. Sostenuto keeps its settings, stats, caches and log under its
 * own folder and preferences node, apart from every upstream app's; nothing is read from or
 * written to their storage.
 */
internal object DesktopDataHome {
    /** Folder name under the cache, state and data roots. */
    const val FOLDER = "sostenuto"
    const val PREFS_NODE = "com.sostenuto.desktop"
    const val STATS_NODE = "$PREFS_NODE.stats"
}
