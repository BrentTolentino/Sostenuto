package com.music.bitchord.desktop

import java.nio.file.Files
import java.nio.file.InvalidPathException
import java.nio.file.Path

/**
 * The user's configured music and download folders from `user-dirs.dirs`, with the XDG defaults
 * when the file is missing or an entry is disabled.
 */
internal object DesktopXdgDirs {
    private const val MUSIC_KEY = "XDG_MUSIC_DIR"
    private const val DOWNLOAD_KEY = "XDG_DOWNLOAD_DIR"
    private const val HOME_PREFIX = "\$HOME"
    private const val DIRS_FILE = "user-dirs.dirs"

    /** Parses `XDG_MUSIC_DIR="$HOME/Music"`-style lines into absolute paths inside [userHome]. */
    fun parseUserDirs(content: String, userHome: Path): Map<String, Path> {
        val home = userHome.toAbsolutePath().normalize()
        val result = linkedMapOf<String, Path>()
        for (rawLine in content.lineSequence()) {
            val line = rawLine.trimEnd('\r').trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val equals = line.indexOf('=')
            if (equals <= 0) continue
            val key = line.substring(0, equals).trim()
            if (key != MUSIC_KEY && key != DOWNLOAD_KEY) continue
            val rawValue = line.substring(equals + 1).trim()
            if (rawValue.length < 2 || !rawValue.startsWith('"') || !rawValue.endsWith('"')) continue
            val inner = rawValue.substring(1, rawValue.length - 1)
            if (inner.isEmpty()) {
                result.remove(key)
                continue
            }
            if (inner == HOME_PREFIX || inner == "$HOME_PREFIX/") {
                // The XDG convention for "disabled": fall back to the default folder.
                result.remove(key)
                continue
            }
            val resolved = resolveInsideHome(inner, home) ?: continue
            result[key] = resolved
        }
        return result.toMap()
    }

    /** The configured music folder, or `~/Music` when none is set. */
    fun musicDir(
        userHome: Path = defaultHome(),
        configHome: Path = defaultConfigHome(userHome),
    ): Path = userDirs(userHome, configHome)[MUSIC_KEY] ?: userHome.resolve("Music")

    /** The configured download folder, or `~/Downloads` when none is set. */
    fun downloadDir(
        userHome: Path = defaultHome(),
        configHome: Path = defaultConfigHome(userHome),
    ): Path = userDirs(userHome, configHome)[DOWNLOAD_KEY] ?: userHome.resolve("Downloads")

    /** Reads and parses `<configHome>/user-dirs.dirs`; missing or unreadable means defaults. */
    fun userDirs(userHome: Path, configHome: Path): Map<String, Path> {
        val content = runCatching { Files.readString(configHome.resolve(DIRS_FILE)) }.getOrNull() ?: return emptyMap()
        return parseUserDirs(content, userHome)
    }

    /** `$XDG_CONFIG_HOME` when set, otherwise `~/.config`. */
    fun defaultConfigHome(userHome: Path = defaultHome()): Path =
        System.getenv("XDG_CONFIG_HOME")?.takeIf { it.isNotBlank() }
            ?.let { runCatching { Path.of(it) }.getOrNull() }
            ?.takeIf { it.isAbsolute }
            ?: userHome.resolve(".config")

    private fun defaultHome(): Path = Path.of(System.getProperty("user.home"))

    private fun resolveInsideHome(raw: String, home: Path): Path? {
        if (raw.split('/').any { it == ".." }) return null
        val candidate = when {
            raw.startsWith("$HOME_PREFIX/") -> try {
                home.resolve(raw.removePrefix("$HOME_PREFIX/"))
            } catch (_: InvalidPathException) {
                // A folder name the JVM's filesystem encoding cannot represent (for example a
                // localized name under a non-UTF-8 locale) falls back to the default folder.
                return null
            }
            raw.contains('$') || raw.startsWith("~") -> return null
            else -> try {
                Path.of(raw)
            } catch (_: InvalidPathException) {
                return null
            }
        }
        if (!candidate.isAbsolute) return null
        val normalized = try {
            candidate.normalize()
        } catch (_: InvalidPathException) {
            return null
        }
        if (normalized == home || !normalized.startsWith(home)) return null
        return normalized
    }
}
