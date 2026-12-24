package com.music.bitchord.desktop

/**
 * Picks how the mini player's window is drawn.
 *
 * On Linux the main window uses Skia's OpenGL backend. Opening a second, transparent
 * always-on-top Compose window while that backend is active crashed the whole process inside
 * NVIDIA's 535 driver (SIGSEGV in Skia's OpenGL flush) as soon as the mini player appeared. A
 * small panel does not need the GPU, so the mini player is built with Skia's software X11
 * renderer instead. Skia reads the setting while the window is constructed, so the temporary
 * value is restored before any other window is built; an explicit `SKIKO_RENDER_API` environment
 * variable or `skiko.renderApi` system property is always left alone.
 */
internal object DesktopRenderApi {
    const val PROPERTY = "skiko.renderApi"
    const val ENV = "SKIKO_RENDER_API"
    const val SOFTWARE_FAST = "SOFTWARE_FAST"
    private const val LOG_TAG = "graphics"

    /** The renderer to force while building the mini player, or null to leave an explicit choice. */
    fun miniPlayerOverride(isLinux: Boolean, env: String?, property: String?): String? =
        SOFTWARE_FAST.takeIf { isLinux && env == null && property == null }

    /**
     * Runs [create] with the mini player's renderer selected, then puts the system property back
     * so the main window and every later window keep their own backend.
     */
    fun <T> withMiniPlayerWindow(
        isLinux: Boolean = DesktopPlatform.isLinux,
        env: () -> String? = { System.getenv(ENV) },
        property: () -> String? = { System.getProperty(PROPERTY) },
        setProperty: (String?) -> Unit = { value ->
            if (value == null) System.clearProperty(PROPERTY) else System.setProperty(PROPERTY, value)
        },
        create: () -> T,
    ): T = synchronized(this) {
        val previous = property()
        val override = miniPlayerOverride(isLinux, env(), previous)
        if (override == null) {
            if (isLinux) DesktopTrackLog.log("$LOG_TAG: mini player keeps the renderer explicitly chosen")
            return create()
        }
        setProperty(override)
        DesktopTrackLog.log("$LOG_TAG: mini player drawn in software")
        try {
            create()
        } finally {
            setProperty(previous)
        }
    }
}
