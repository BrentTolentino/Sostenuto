package com.music.bitchord.desktop

import java.nio.charset.Charset
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DesktopXdgDirsTest {

    private fun tempHome(): Path = Files.createTempDirectory("sostenuto-xdg-home").toAbsolutePath().normalize()

    private fun cleanup(vararg dirs: Path) {
        dirs.forEach { runCatching { it.toFile().deleteRecursively() } }
    }

    /** Non-ASCII paths exist as Unicode on the JVM, but the host filesystem encoding must encode them. */
    private fun jnuCanEncode(text: String): Boolean {
        val encoding = System.getProperty("sun.jnu.encoding") ?: return true
        return runCatching { Charset.forName(encoding).newEncoder().canEncode(text) }.getOrDefault(true)
    }

    @Test fun missingFileFallsBackToDefaults() {
        val home = tempHome()
        val config = Files.createTempDirectory("sostenuto-xdg-config")
        try {
            assertEquals(home.resolve("Music"), DesktopXdgDirs.musicDir(home, config))
            assertEquals(home.resolve("Downloads"), DesktopXdgDirs.downloadDir(home, config))
        } finally {
            cleanup(home, config)
        }
    }

    @Test fun parsesStandardHomeRelativeDirs() {
        val home = tempHome()
        try {
            val parsed = DesktopXdgDirs.parseUserDirs(
                "XDG_MUSIC_DIR=\"\$HOME/Music\"\nXDG_DOWNLOAD_DIR=\"\$HOME/Downloads\"\n",
                home,
            )
            assertEquals(home.resolve("Music"), parsed["XDG_MUSIC_DIR"])
            assertEquals(home.resolve("Downloads"), parsed["XDG_DOWNLOAD_DIR"])
        } finally {
            cleanup(home)
        }
    }

    @Test fun resolvesLocalizedFolderName() {
        val home = tempHome()
        try {
            val parsed = DesktopXdgDirs.parseUserDirs("XDG_MUSIC_DIR=\"\$HOME/Música\"\n", home)
            if (jnuCanEncode("Música")) {
                assertEquals(home.resolve("Música"), parsed["XDG_MUSIC_DIR"])
            } else {
                // A non-UTF-8 JVM cannot represent the path; the entry is dropped safely and the
                // default folder is used instead of throwing.
                assertTrue(parsed.isEmpty(), "unmappable localized path must be dropped safely: $parsed")
            }
        } finally {
            cleanup(home)
        }
    }

    @Test fun quotedPathWithSpacesIsAccepted() {
        val home = tempHome()
        try {
            val parsed = DesktopXdgDirs.parseUserDirs("XDG_MUSIC_DIR=\"\$HOME/My Music\"\n", home)
            assertEquals(home.resolve("My Music"), parsed["XDG_MUSIC_DIR"])
        } finally {
            cleanup(home)
        }
    }

    @Test fun downloadDirIsResolvedSeparately() {
        val home = tempHome()
        val config = Files.createTempDirectory("sostenuto-xdg-config")
        try {
            Files.writeString(
                config.resolve("user-dirs.dirs"),
                "XDG_MUSIC_DIR=\"\$HOME/Musique\"\nXDG_DOWNLOAD_DIR=\"\$HOME/Descargas\"\n",
            )
            assertEquals(home.resolve("Musique"), DesktopXdgDirs.musicDir(home, config))
            assertEquals(home.resolve("Descargas"), DesktopXdgDirs.downloadDir(home, config))
        } finally {
            cleanup(home, config)
        }
    }

    @Test fun disabledEntriesFallBackToDefaults() {
        val home = tempHome()
        try {
            for (disabled in listOf("\$HOME/", "\$HOME", "")) {
                val parsed = DesktopXdgDirs.parseUserDirs(
                    "XDG_MUSIC_DIR=\"$disabled\"\nXDG_DOWNLOAD_DIR=\"$disabled\"\n",
                    home,
                )
                assertTrue(parsed.isEmpty(), "disabled=$disabled -> $parsed")
            }
        } finally {
            cleanup(home)
        }
    }

    @Test fun relativePathsAreRejected() {
        val home = tempHome()
        try {
            for (raw in listOf("Music", "./Music")) {
                assertTrue(
                    DesktopXdgDirs.parseUserDirs("XDG_MUSIC_DIR=\"$raw\"\n", home).isEmpty(),
                    "raw=$raw",
                )
            }
        } finally {
            cleanup(home)
        }
    }

    @Test fun parentDirectorySegmentsAndEscapesAreRejected() {
        val home = tempHome()
        try {
            for (raw in listOf("\$HOME/../outside", "\$HOME/Music/../Secret", "/etc/music", "/tmp/not-home")) {
                assertTrue(
                    DesktopXdgDirs.parseUserDirs("XDG_MUSIC_DIR=\"$raw\"\n", home).isEmpty(),
                    "raw=$raw",
                )
            }
        } finally {
            cleanup(home)
        }
    }

    @Test fun absolutePathInsideHomeIsAccepted() {
        val home = tempHome()
        try {
            val parsed = DesktopXdgDirs.parseUserDirs("XDG_MUSIC_DIR=\"${home.resolve("Audio")}\"\n", home)
            assertEquals(home.resolve("Audio"), parsed["XDG_MUSIC_DIR"])
        } finally {
            cleanup(home)
        }
    }

    @Test fun malformedUnknownAndUnquotedLinesAreIgnored() {
        val home = tempHome()
        try {
            val content = listOf(
                "# comment",
                "XDG_DESKTOP_DIR=\"\$HOME/Desktop\"",
                "XDG_MUSIC_DIR=\$HOME/Unquoted",
                "XDG_DOWNLOAD_DIR=\"\$HOME/Down loads\"",
                "XDG_MUSIC_DIR",
                "= \"\$HOME/Music\"",
                "XDG_DOWNLOAD_DIR=\"\$XDG_DATA_HOME/Downloads\"",
                "XDG_MUSIC_DIR=\"\$HOME/Musique\"",
            ).joinToString("\n")
            val parsed = DesktopXdgDirs.parseUserDirs(content, home)
            assertEquals(setOf("XDG_DOWNLOAD_DIR", "XDG_MUSIC_DIR"), parsed.keys)
            assertEquals(home.resolve("Down loads"), parsed["XDG_DOWNLOAD_DIR"])
            assertEquals(home.resolve("Musique"), parsed["XDG_MUSIC_DIR"])
        } finally {
            cleanup(home)
        }
    }

    @Test fun crlfAndSurroundingWhitespaceAreTolerated() {
        val home = tempHome()
        try {
            val parsed = DesktopXdgDirs.parseUserDirs(
                "  XDG_MUSIC_DIR = \"\$HOME/Musique\" \r\n\tXDG_DOWNLOAD_DIR=\"\$HOME/Descargas\"\r\n",
                home,
            )
            assertEquals(home.resolve("Musique"), parsed["XDG_MUSIC_DIR"])
            assertEquals(home.resolve("Descargas"), parsed["XDG_DOWNLOAD_DIR"])
        } finally {
            cleanup(home)
        }
    }

    @Test fun otherVariablesAndTildeAreNotExpanded() {
        val home = tempHome()
        try {
            for (raw in listOf("\$XDG_DATA_HOME/Music", "~/Music")) {
                assertTrue(
                    DesktopXdgDirs.parseUserDirs("XDG_MUSIC_DIR=\"$raw\"\n", home).isEmpty(),
                    "raw=$raw",
                )
            }
        } finally {
            cleanup(home)
        }
    }

    @Test fun userDirsFileIsReadFromConfigDirAndMissingEntriesUseDefaults() {
        val home = tempHome()
        val config = Files.createTempDirectory("sostenuto-xdg-config")
        try {
            Files.writeString(config.resolve("user-dirs.dirs"), "XDG_MUSIC_DIR=\"\$HOME/Sounds\"\r\n")
            assertEquals(
                mapOf("XDG_MUSIC_DIR" to home.resolve("Sounds")),
                DesktopXdgDirs.userDirs(home, config),
            )
            assertEquals(home.resolve("Downloads"), DesktopXdgDirs.downloadDir(home, config))
        } finally {
            cleanup(home, config)
        }
    }
}
