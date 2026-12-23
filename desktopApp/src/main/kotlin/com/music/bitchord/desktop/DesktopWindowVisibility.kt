package com.music.bitchord.desktop

import java.awt.Desktop
import java.awt.EventQueue
import java.awt.Frame
import java.awt.Window
import java.awt.desktop.AppReopenedListener
import java.lang.ref.WeakReference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Whether the window is on screen, and what closing it means. */
internal object DesktopWindowVisibility {

    private val _visible = MutableStateFlow(true)

    /** What the window's own `visible` is driven from. */
    val visible: StateFlow<Boolean> = _visible

    /** Whether a close should hide rather than quit. */
    @Volatile
    var keepRunningWhenClosed: Boolean = false

    /**
     * Whether a tray host is actually showing the icon right now.
     *
     * On Linux an icon exists only while a StatusNotifier watcher has accepted it; hiding the
     * window without one would leave no way back. Defaults to false so an unwired session never
     * hides; the app points this at the tray controller's registration state.
     */
    @Volatile
    var trayAvailable: () -> Boolean = { false }

    /** Ctrl+Q and the mini player's Quit button are always present on Linux. */
    const val HAS_NON_TRAY_QUIT: Boolean = true

    /** What closing the window should do once the tray question is answered. */
    enum class CloseDecision { HIDE_TO_TRAY, MINIMIZE, EXIT }

    /** What a close request turns into, including the first-time question. */
    enum class CloseOutcome { EXIT, PROMPT, HIDE_TO_TRAY, MINIMIZE }

    private var windowRef: WeakReference<Window>? = null
    private var isListenerInstalled = false

    /** Attaches the active Compose window so show() can bring it to the foreground. */
    fun attachWindow(window: Window) {
        windowRef = WeakReference(window)
    }

    /**
     * Installs system-level reopen hooks (e.g. macOS Dock click when window is closed).
     */
    fun install() {
        if (isListenerInstalled) return
        isListenerInstalled = true

        if (DesktopPlatform.isMac && Desktop.isDesktopSupported()) {
            runCatching {
                val desktop = Desktop.getDesktop()
                if (desktop.isSupported(Desktop.Action.APP_EVENT_REOPENED)) {
                    desktop.addAppEventListener(AppReopenedListener {
                        EventQueue.invokeLater {
                            DesktopTrackLog.log("AppReopenedEvent received from macOS Dock")
                            show()
                        }
                    })
                    DesktopTrackLog.log("DesktopWindowVisibility: AppReopenedListener registered")
                }
            }.onFailure {
                DesktopTrackLog.log("DesktopWindowVisibility: failed to register AppReopenedListener: ${it.message}")
            }
        }
    }

    /**
     * Pure close decision. Close-to-tray off keeps the old exit behaviour; with a registered tray
     * the window hides; without one it minimizes when there is another way out (Ctrl+Q), and
     * exits when there is not, so a close never leaves an unreachable window behind.
     */
    fun decideClose(closeToTray: Boolean, trayAvailable: Boolean, hasNonTrayQuit: Boolean): CloseDecision = when {
        !closeToTray -> CloseDecision.EXIT
        trayAvailable -> CloseDecision.HIDE_TO_TRAY
        hasNonTrayQuit -> CloseDecision.MINIMIZE
        else -> CloseDecision.EXIT
    }

    /** Maps the close action, tray state and mini-player takeover to what a close does. */
    fun closeOutcome(
        isLinux: Boolean,
        action: CloseAction,
        closeToTray: Boolean,
        trayAvailable: Boolean,
        miniPlayerTakesOver: Boolean,
        hasNonTrayQuit: Boolean,
    ): CloseOutcome {
        if (action == CloseAction.QUIT) return CloseOutcome.EXIT
        if (isLinux) {
            if (closeToTray) {
                if (trayAvailable) {
                    return if (action == CloseAction.ASK) CloseOutcome.PROMPT else CloseOutcome.HIDE_TO_TRAY
                }
                return when (decideClose(closeToTray = true, trayAvailable = false, hasNonTrayQuit = hasNonTrayQuit)) {
                    CloseDecision.HIDE_TO_TRAY -> CloseOutcome.HIDE_TO_TRAY
                    CloseDecision.MINIMIZE -> CloseOutcome.MINIMIZE
                    CloseDecision.EXIT -> CloseOutcome.EXIT
                }
            }
            // Close-to-tray is off: the existing mini-player behaviour stays.
            if (!miniPlayerTakesOver) return CloseOutcome.EXIT
            return if (action == CloseAction.ASK) CloseOutcome.PROMPT else CloseOutcome.HIDE_TO_TRAY
        }
        // Windows and macOS have an AWT tray whenever it is enabled; unchanged behaviour.
        val canStay = closeToTray || miniPlayerTakesOver
        if (!canStay) return CloseOutcome.EXIT
        return if (action == CloseAction.ASK) CloseOutcome.PROMPT else CloseOutcome.HIDE_TO_TRAY
    }

    /** Reads the tray provider defensively: a failing check means "no tray to hide to". */
    fun readTrayAvailable(provider: () -> Boolean = trayAvailable): Boolean =
        runCatching(provider).getOrDefault(false)

    /** Pure minimize/restore state transitions, kept here so they can be unit-tested. */
    fun minimizeExtendedState(state: Int): Int = state or Frame.ICONIFIED
    fun restoreExtendedState(state: Int): Int = state and Frame.ICONIFIED.inv()
    fun isIconified(state: Int): Boolean = (state and Frame.ICONIFIED) != 0

    /** Wayland compositors refuse programmatic focus and placement more often than X11. */
    fun isWaylandSession(env: Map<String, String>): Boolean =
        env["XDG_SESSION_TYPE"].equals("wayland", ignoreCase = true) ||
            !env["WAYLAND_DISPLAY"].isNullOrBlank()

    /** Brings the window back — from the Dock, tray menu, or the icon itself. */
    fun show() {
        _visible.value = true
        EventQueue.invokeLater {
            windowRef?.get()?.let(::raiseWindow)
            if (DesktopPlatform.isMac) {
                runCatching {
                    if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.APP_REQUEST_FOREGROUND)) {
                        Desktop.getDesktop().requestForeground(true)
                    }
                }
                DesktopMacFrame.activateApp()
            }
        }
    }

    /**
     * Restores a minimized window, makes it visible and asks the window manager to raise it.
     * On X11 a brief always-on-top flip makes Cinnamon/KDE raise a window from another process;
     * Wayland compositors may refuse focus without user activation, which is a recorded limitation.
     */
    fun raiseWindow(window: Window) {
        if (window is Frame) {
            val restored = restoreExtendedState(window.extendedState)
            if (restored != window.extendedState) window.extendedState = restored
        }
        window.isVisible = true
        window.toFront()
        window.requestFocus()
        if (DesktopPlatform.isLinux && !isWaylandSession(System.getenv())) {
            runCatching {
                val wasOnTop = window.isAlwaysOnTop
                window.isAlwaysOnTop = true
                window.isAlwaysOnTop = wasOnTop
            }
        }
    }

    /**
     * Handles the window's close request.
     * @return true when the caller should end the application; false when the window stays up
     *   (possibly minimized or hidden to the tray).
     */
    fun onCloseRequest(): Boolean {
        val outcome = closeOutcome(
            isLinux = DesktopPlatform.isLinux,
            action = closeAction.value,
            closeToTray = keepRunningWhenClosed,
            trayAvailable = readTrayAvailable(),
            miniPlayerTakesOver = DesktopMiniPlayer.takesOverOnClose(),
            hasNonTrayQuit = HAS_NON_TRAY_QUIT,
        )
        return when (outcome) {
            CloseOutcome.EXIT -> true
            CloseOutcome.PROMPT -> {
                closePrompt.value = true
                false
            }
            CloseOutcome.MINIMIZE -> {
                minimizeWindow()
                false
            }
            CloseOutcome.HIDE_TO_TRAY -> {
                putAway()
                false
            }
        }
    }

    /** Hides the window in the taskbar without exiting or hiding it to a tray. */
    fun minimizeWindow() {
        DesktopWindowMode.exit()
        _visible.value = true
        EventQueue.invokeLater {
            val win = windowRef?.get() ?: return@invokeLater
            if (win is Frame) {
                win.extendedState = minimizeExtendedState(win.extendedState)
            }
        }
        DesktopTrackLog.log("window minimized on close; no tray icon is available")
    }

    /** What the close button does: asked the first time, until the listener says to remember. */
    enum class CloseAction { ASK, BACKGROUND, QUIT }

    val closeAction = MutableStateFlow(
        runCatching { CloseAction.valueOf(DesktopPersistence().string(CLOSE_ACTION_KEY, CloseAction.ASK.name)) }
            .getOrDefault(CloseAction.ASK),
    )

    fun setCloseAction(value: CloseAction) {
        DesktopPersistence().saveString(CLOSE_ACTION_KEY, value.name)
        closeAction.value = value
    }

    /** Whether the window is asking "keep playing or quit?". */
    val closePrompt = MutableStateFlow(false)

    fun answerClosePrompt(keepPlaying: Boolean, remember: Boolean) {
        closePrompt.value = false
        if (remember) setCloseAction(if (keepPlaying) CloseAction.BACKGROUND else CloseAction.QUIT)
        if (!keepPlaying) {
            quit()
            return
        }
        // The tray may have disappeared between asking and answering; minimize rather than
        // hiding into a state with no way back.
        val hasWayBack = readTrayAvailable() || DesktopMiniPlayer.takesOverOnClose()
        if (DesktopPlatform.isLinux && keepRunningWhenClosed && !hasWayBack) minimizeWindow() else putAway()
    }

    /** Ends Sostenuto; set by the app to shut its audio down first. */
    var quit: () -> Unit = { kotlin.system.exitProcess(0) }

    private const val CLOSE_ACTION_KEY = "close_action"

    private fun putAway() {
        // The mini player shows where the music went; without it, the tray says so.
        if (!DesktopMiniPlayer.takesOverOnClose()) DesktopTrayNotice.stillPlaying()
        DesktopMiniPlayer.mainPutAway()
        // A window put away full-screen comes back full-screen with nothing on it, which reads as
        // the app having broken rather than as it having been hidden.
        DesktopWindowMode.exit()
        _visible.value = false
        DesktopTrackLog.log("window closed to the tray; playback continues")
    }
}
