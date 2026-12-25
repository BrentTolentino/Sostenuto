package com.music.bitchord.desktop

/**
 * The product identity shared by the window, tray, MPRIS, keyring entries and update check.
 *
 * Internal identifiers kept from upstream (package, JNI names, Gradle properties, shared service
 * endpoints) stay as they are so existing installs and native code keep working; only names a
 * person sees, or that name Sostenuto's own files and services, live here. The shared Android
 * build keeps its own Discord application id; Sostenuto's desktop presence has its own
 * registered Discord application in [DISCORD_APPLICATION_ID].
 */
internal object DesktopIdentity {
    const val APP_NAME = "Sostenuto"
    const val REPO_URL = "https://github.com/BrentTolentino/Sostenuto"
    const val RELEASES_URL = "https://api.github.com/repos/BrentTolentino/Sostenuto/releases?per_page=10"
    const val MPRIS_BUS_NAME = "org.mpris.MediaPlayer2.sostenuto"
    const val DESKTOP_ENTRY = "sostenuto"
    const val KEYRING_APPLICATION = "sostenuto"
    const val UA_PREFIX = "Sostenuto"
    const val DISCORD_APPLICATION_ID = "1586020093748580494"
}
