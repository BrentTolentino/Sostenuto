package com.music.bitchord.desktop

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopUpdateCheckerTest {
    private fun releases(vararg entries: String) =
        Json.parseToJsonElement("[" + entries.joinToString(",") + "]") as JsonArray

    private fun release(tag: String, asset: String?, prerelease: Boolean = true, draft: Boolean = false) = """
        {"tag_name":"$tag","html_url":"https://github.com/x/$tag","draft":$draft,"prerelease":$prerelease,
         "assets":[${asset?.let { """{"name":"$it","state":"uploaded","browser_download_url":"https://dl/$it"}""" } ?: ""}]}
    """

    @Test
    fun offersTheNewestBetaWithAnInstaller() {
        val info = DesktopUpdateChecker.newestInstallable(
            releases(
                release("v0.1.2", "Sostenuto-0.1.2-linux-x86_64.AppImage"),
                release("v0.1.3", null),
                release("v0.1.4", "Sostenuto-0.1.4-linux-x86_64.AppImage", draft = true),
            ),
            current = "0.1.0",
        )!!
        assertEquals("0.1.2", info.version)
        assertEquals("https://dl/Sostenuto-0.1.2-linux-x86_64.AppImage", info.downloadUrl)
    }

    @Test
    fun saysNothingWhenAlreadyUpToDate() {
        assertNull(
            DesktopUpdateChecker.newestInstallable(
                releases(release("v0.1.0", "Sostenuto-0.1.0-linux-x86_64.AppImage")),
                "0.1.0",
            ),
        )
        assertNull(DesktopUpdateChecker.newestInstallable(releases(), "0.1.0"))
    }

    @Test
    fun updatesNowOnlyFromGitHubReleaseInstallers() {
        val release = "https://github.com/BrentTolentino/Sostenuto/releases/download/v0.1.0"
        assertTrue(DesktopUpdateChecker.isTrustedInstaller("$release/Sostenuto-0.1.0-windows-x64-setup.exe"))
        assertFalse(
            DesktopUpdateChecker.isTrustedInstaller(
                "https://github.com/Dodzminic/Brio/releases/download/v0.1.0/Sostenuto-0.1.0-windows-x64-setup.exe",
            ),
        )
        assertFalse(
            DesktopUpdateChecker.isTrustedInstaller(
                "https://github.com/BrentTolentino/Sostenuto-evil/releases/download/v0.1.0/Sostenuto.exe",
            ),
        )
        assertFalse(
            DesktopUpdateChecker.isTrustedInstaller(
                "http://github.com/BrentTolentino/Sostenuto/releases/download/v0.1.0/Sostenuto.exe",
            ),
        )
        assertFalse(
            DesktopUpdateChecker.isTrustedInstaller(
                "https://github.com.evil.example/BrentTolentino/Sostenuto/releases/download/v0.1.0/Sostenuto.exe",
            ),
        )
        assertFalse(
            DesktopUpdateChecker.isTrustedInstaller(
                "$release/../../Other/releases/download/v1/Sostenuto.exe",
            ),
        )
        assertFalse(DesktopUpdateChecker.isTrustedInstaller("$release/Sostenuto-0.1.0-windows-x64-setup.zip"))
        assertFalse(DesktopUpdateChecker.isTrustedInstaller("not a url"))
    }

    @Test
    fun releaseNotesReadAsPlainLines() {
        val notes = DesktopUpdateChecker.readableNotes(
            "## What's new\n\n- **Faster** sign-in\n* Settings `icons`\n\n\n\nSee [the release](https://x)",
        )
        assertEquals("What's new\n\n• Faster sign-in\n• Settings icons\n\nSee the release", notes)
    }
}
