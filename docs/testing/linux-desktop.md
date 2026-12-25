# Linux desktop verification

Step 6 (`linux-window`) evidence. Local checks ran in the development container (`[LOCAL]`,
headless, no display/window manager, no D-Bus session bus). The Mint Cinnamon X11 and CachyOS KDE
Wayland checks are listed under `[HOST]` and remain pending the owner; nothing below claims
behavior that was not observed.

## What changed

- `DesktopStatusNotifier.kt`: `DesktopStatusNotifierController.isRegistered` (`@Volatile`,
  false by default) becomes true only after `RegisterStatusNotifierItem` succeeds with a running
  watcher, and is cleared on failure, stop, or when the controller was stopped before the
  registration completed. No new D-Bus signal watchers were added: the controller has no
  `NameOwnerChanged` subscription, so a watcher that disappears after registration is not
  observed until the controller is stopped/restarted (recorded limitation).
- `DesktopWindowVisibility.kt` (extended in place):
  - pure `decideClose(closeToTray, trayAvailable, hasNonTrayQuit)` and
    `CloseDecision { HIDE_TO_TRAY, MINIMIZE, EXIT }`;
  - `closeOutcome(...)` mapping `CloseAction { ASK, BACKGROUND, QUIT }`, Linux vs non-Linux,
    tray availability, mini-player takeover, and non-tray quit into
    `CloseOutcome { EXIT, PROMPT, HIDE_TO_TRAY, MINIMIZE }`; Windows/macOS behavior is unchanged;
  - `trayAvailable: () -> Boolean` provider (default false; read defensively through
    `readTrayAvailable`, failures count as no tray);
  - Linux with close-to-tray on and no registered tray: close minimizes instead of hiding; if
    even the non-tray quit flag is false it exits (never hides into an unreachable state).
    `hasNonTrayQuit = true` because Ctrl+Q (`Main.kt:179-180`) and the mini player's Quit button
    already exist. No new popups or wording;
  - the ASK prompt flow is preserved when a tray or mini-player takeover keeps the app alive;
    `answerClosePrompt(keepPlaying = true)` falls back to minimize if the tray vanished and there
    is no mini player;
  - `minimizeWindow()` leaves fullscreen (`DesktopWindowMode.exit()`) and sets AWT
    `Frame.ICONIFIED` on the EDT; pure `minimizeExtendedState` / `restoreExtendedState` /
    `isIconified` helpers;
  - `show()` now calls `raiseWindow(window)`: restores `ICONIFIED`, makes the window visible,
    calls `toFront()` and `requestFocus()`, and on Linux X11 (not Wayland, via pure
    `isWaylandSession(env)`) briefly toggles `isAlwaysOnTop` true and back to its previous value,
    wrapped in `runCatching`.
- `DesktopApp.kt`: the tray `DisposableEffect` points `DesktopWindowVisibility.trayAvailable`
  at `{ trayIconEnabled && tray.isRegistered }` and resets it on dispose.
  `keepRunningWhenClosed = trayIconEnabled` is unchanged.
- `DesktopXdgDirs.kt` (new): `parseUserDirs(content, userHome)`,
  `musicDir(userHome, configHome)`, `downloadDir(userHome, configHome)`,
  `userDirs(userHome, configHome)`; reads
  `$XDG_CONFIG_HOME/user-dirs.dirs` (when absolute) or `userHome/.config/user-dirs.dirs`;
  defaults to `~/Music` and `~/Downloads`. Only `XDG_MUSIC_DIR` and `XDG_DOWNLOAD_DIR` are read;
  values must be double-quoted, absolute after `$HOME` expansion, inside `userHome`, without
  `..` segments; `$HOME` / `$HOME/` / empty mean disabled and fall back to the default; unknown
  keys, malformed lines, other variables/tilde, and paths the JVM filesystem encoding cannot
  represent are ignored safely (no throw).
- `DesktopLocalMusic.roots()` uses `DesktopXdgDirs.musicDir()` / `downloadDir()` when the
  Windows known folders are unavailable; a manually chosen local music folder still wins
  (`folder()` is checked first). `DesktopDownloadManager` saves to
  `DesktopXdgDirs.musicDir().resolve("Sostenuto")`.

## Local checks (`[LOCAL]`)

Local container results (2026-12-23): targeted classes 37/37 pass; full JVM suite 867/867 pass.

### Targeted tests

```bash
./gradlew :desktopApp:test \
  --tests "com.music.bitchord.desktop.DesktopWindowVisibilityTest" \
  --tests "com.music.bitchord.desktop.DesktopXdgDirsTest" \
  --tests "com.music.bitchord.desktop.DesktopMacFrameTest" \
  --tests "com.music.bitchord.desktop.DesktopStatusNotifierRestartTest" \
  --tests "com.music.bitchord.desktop.DesktopLocalFoldersTest" \
  --console=plain --offline --max-workers=2 \
  -Dorg.gradle.jvmargs="-Xmx2200m -XX:MaxMetaspaceSize=512m -Dfile.encoding=UTF-8 -Djava.net.preferIPv4Stack=true" \
  -Pkotlin.compiler.execution.strategy=in-process
```

- Result (default container locale, POSIX): 37 tests, 0 failed, 0 skipped —
  `DesktopWindowVisibilityTest` 13, `DesktopXdgDirsTest` 13, `DesktopMacFrameTest` 6,
  `DesktopStatusNotifierRestartTest` 2, `DesktopLocalFoldersTest` 3.
- `DesktopXdgDirsTest` was re-run with `LC_ALL=C.UTF-8 LANG=C.UTF-8` and
  `--rerun-tasks --no-daemon`: 13/13 pass, so `resolvesLocalizedFolderName` took its
  equality branch (`$HOME/Música` resolved). Under the container's default POSIX locale
  (`sun.jnu.encoding=ANSI_X3.4-1968`) the same test takes the other branch: the parser catches
  `InvalidPathException`, drops the unrepresentable entry and falls back to `~/Music` instead of
  throwing.
- Full suite: `./gradlew :desktopApp:test :shared:jvmTest :sharedUi:jvmTest --rerun-tasks`
  passed: 867 tests, 0 failed, 0 skipped (`:desktopApp:test` 485, `:shared:jvmTest` 240,
  `:sharedUi:jvmTest` 142).

### Static audits

- `git diff --check` — clean.
- `rg -n 'Music|Downloads' desktopApp/src/main/kotlin/com/music/bitchord/desktop/DesktopLocalMusic.kt desktopApp/src/main/kotlin/com/music/bitchord/desktop/DesktopDownloadManager.kt`
  shows the Windows known-folder fallbacks plus `DesktopXdgDirs.musicDir()` /
  `DesktopXdgDirs.downloadDir()`; the download path ends in `Sostenuto`.
- `DesktopWindowVisibility.kt` 259 lines, `DesktopXdgDirs.kt` 99 lines (under the 800-line soft
  ceiling).

## Host verification (`[HOST]` — PENDING owner)

Run on both **Linux Mint (Cinnamon/X11)** and **CachyOS (KDE Wayland, plus X11 if available)**.
Record exact commands and summarized output; never record cookies, tokens, or passwords.

### 0. Build and test

```bash
java -version
./gradlew :desktopApp:test :shared:jvmTest :sharedUi:jvmTest --console=plain -q
./gradlew :desktopApp:run
```

Record distro/session (`echo $XDG_SESSION_TYPE; echo $XDG_CURRENT_DESKTOP`), JDK/Gradle versions,
per-module test totals, and the log path `~/.local/state/sostenuto/desktop.log`.

### 1. Window, tray, fullscreen, raise matrix

Record "before" (if tested on the unmodified baseline build) and "after" (this commit) on each
distro. Where the baseline was not run, write "not tested" rather than assuming.

| Area | Check | Baseline code expectation (`4565d173`, not a host run) | After (record observed result) |
|------|-------|--------------------------------------------------------|--------------------------------|
| Startup | Size/position restored, including after a restart | `DesktopWindowMemory` saves bounds unless minimized/fullscreen; Wayland may ignore position | |
| Minimize | System/taskbar minimize and restore; mini player appears/disappears | AWT `ICONIFIED` updates `DesktopMiniPlayer.mainIconified` | |
| Maximize | Maximize/restore from decorations and app control | Uses `WindowPlacement.Maximized` | |
| Fullscreen | F11 toggles fullscreen, Esc exits; closing while fullscreen leaves fullscreen | `fillsScreen = Fullscreen` on Linux; `putAway()` exits fullscreen | |
| Close with tray present | Close (X) follows the chosen close action (Ask / Keep playing / Quit); hide-to-tray; tray Show restores | Ask prompt, hide to tray when allowed | |
| Close with tray absent | Close minimizes (Ctrl+Q and taskbar restore still work); Ask prompt is not shown; no lost window | Previously could hide with no tray to restore from | |
| Second launch | With first instance minimized, hidden to tray, or behind other windows, launch again | Second instance sends loopback "show" and exits; `show()` restores/raises | |
| Single-instance lock | Only one process; lock under `$XDG_STATE_HOME/sostenuto` | `DesktopSingleInstance` loopback | |
| Tray actions | Show, Play/Pause, Next/Previous, Quit; icon is the Sostenuto mark | StatusNotifierItem over D-Bus | |
| MPRIS | `playerctl -l`, `status`, `play-pause`, `next`, `previous`, `metadata`; bus name `org.mpris.MediaPlayer2.sostenuto`; Identity `Sostenuto`; DesktopEntry `sostenuto` | `DesktopMprisController` | |
| Media keys | Play/pause/next/previous if the desktop forwards them | If testable; record otherwise | |
| Mini player | Always-on-top, drag, close; mini player Quit exits | undecorated transparent always-on-top window | |
| Show in folder | Opens the file manager at the local file's folder | AWT `Desktop.open(parent)`; record if no file manager | |
| Version/menu labels | Version string and menu labels show Sostenuto | `DesktopIdentity.APP_NAME` | |
| Taskbar grouping | Record `xprop WM_CLASS` (or `StartupWMClass`) for Step 7 packaging | May need desktop-file/StartupWMClass fix in Step 7 | |

#### Exact method for a tray-absent session

Close any running Sostenuto first (the single-instance lock is shared). Start the app on a private
D-Bus session bus with no StatusNotifier watcher:

```bash
dbus-run-session -- ./gradlew :desktopApp:run
```

(Or against a built distributable: `dbus-run-session -- path/to/Sostenuto/bin/Sostenuto`.)
Confirm the absence by checking `~/.local/state/sostenuto/desktop.log` for a `tray unavailable:`
line, then verify close minimizes (not hides), Ctrl+Q quits, and restoring from the taskbar works.
Restore any preference changed during testing back to its original value.

#### MPRIS commands

```bash
playerctl -l
playerctl status
playerctl play-pause
playerctl next
playerctl previous
playerctl metadata
gdbus call --session --dest org.freedesktop.DBus --object-path /org/freedesktop/DBus \
  --method org.freedesktop.DBus.NameHasOwner org.mpris.MediaPlayer2.sostenuto
```

### 2. XDG user dirs

Do not move or modify the user's real folders. Run:

```bash
xdg-user-dir MUSIC
xdg-user-dir DOWNLOAD
cat "${XDG_CONFIG_HOME:-$HOME/.config}/user-dirs.dirs"
```

- Compare the resolved paths with the Local Music scan roots and with the download destination
  (`<music dir>/Sostenuto`). A manually configured Local Music folder must stay untouched and
  take precedence for the library scan.
- Record the `show in folder` result for a local file on both distros (or note that no desktop
  file manager is installed).

### 3. Remaining integration checks

- Tray icon is the new Sostenuto mark; taskbar title/icon grouping recorded (any `StartupWMClass`
  mismatch noted for Step 7 packaging).
- Mini-player decorations/always-on-top; notifications are intentionally a no-op on Linux (D14),
  recorded here as a known limitation.
- Wayland window position not restored by the compositor → record observed behavior.
- Fullscreen plus multi-monitor if available.

## Known limitations (0.1.0)

- Wayland compositors may refuse programmatic focus/raise without user activation; `raiseWindow`
  skips the X11 always-on-top toggle on Wayland and does not crash.
- Wayland compositors may not restore window position.
- Notifications are intentionally no-ops on Linux (D14).
- A StatusNotifier watcher that disappears after successful registration is not noticed until
  the tray controller is stopped/restarted (no `NameOwnerChanged` subscription in the existing
  controller).
- Without a StatusNotifier watcher there is no tray icon; closing with close-to-tray enabled
  minimizes instead of hiding (Ctrl+Q still quits).
- On a monitor too small for the chosen interface size (for example 200% on 1366×768), the
  main window's floor is capped to the screen, so fixed-height dialogs can clip; lowering the
  interface size resolves it. The mini player scales itself down to fit its monitor.

## Linux Mint mini-player crash and interface size (24 Dec 2026)

Owner report on Linux Mint Cinnamon: the mini player did not appear and the process died with
`SIGSEGV` (`exit 134`) about 68 seconds into playback. Both `hs_err_pid*.log` files from the
owner's host (untracked, not committed) show the crash on the AWT event thread inside Skia's
OpenGL flush on NVIDIA driver `535.309.01`, right as the mini player's second transparent
Compose window was being created. The main window had been drawing with OpenGL without trouble.

What changed:

- `DesktopRenderApi.kt` (new): the mini player's `ComposeWindow` is built with
  `skiko.renderApi=SOFTWARE_FAST` for the duration of its construction, then the previous
  property value is restored (including when construction fails). Skiko maps `SOFTWARE_FAST` on
  Linux to `LinuxSoftwareRedrawer` (a raster X11 surface that supports transparent windows); the
  main window keeps OpenGL. An explicit `SKIKO_RENDER_API` environment variable or
  `skiko.renderApi` system property is respected and never overwritten. The choice is logged as
  `graphics: mini player drawn in software`.
- `DesktopUiScale.kt` (new) and `DesktopAppearanceSettings.kt`: a persisted `ui_scale`
  preference (80%–200%, 5% steps, default 100%, out-of-range/corrupt values clamped) with live
  preview and reset.
- `Main.kt` and `DesktopMiniPlayer.kt`: both Compose surfaces are wrapped in `ScaledInterface`,
  which scales `LocalDensity` over the window's own density/font scale. The main window's
  minimum size scales with the setting and is capped to the monitor's usable area; the window
  is fitted to that minimum (and to the screen) and Compose's recorded size is updated with it,
  so a larger interface size does not leave a stale surface size. The mini player's window size
  and remembered corner scale with it, kept anchored to its bottom-right; its window is clamped
  to the monitor's work area and its scale is reduced if the chosen size would not fit.
- `DesktopApp.kt`: Appearance now has an **Interface size** slider with a percentage readout and
  a **Reset interface size** button when it is not 100%; `SettingsSlider` accepts its own
  save-on-release callback instead of always saving the glass values.

Local checks (`[LOCAL]`, headless container; no display or window manager):

- Unit tests `DesktopRenderApiTest` (8) and `DesktopUiScaleTest` (10) — 18/18 pass in the
  container (`./gradlew :desktopApp:test --tests "com.music.bitchord.desktop.DesktopRenderApiTest"
  --tests "com.music.bitchord.desktop.DesktopUiScaleTest" --console=plain --max-workers=2
  -Dorg.gradle.jvmargs="-Xmx2200m -XX:MaxMetaspaceSize=512m -Dfile.encoding=UTF-8"
  -Pkotlin.compiler.execution.strategy=in-process`; run without `--offline` because the Android
  Gradle plugin is not cached here).
- Full `:desktopApp:test` module: 505 tests, 0 failed, 0 errors, 0 skipped (a first attempt was
  stopped by the container's memory limit and the same command passed on retry).
- On-screen Mint Cinnamon verification is still required (`[HOST]` — PENDING owner):
  1. Start `./gradlew :desktopApp:run`, play a song, then minimize or close the main window.
     Confirm the mini player appears and stays on screen with no `SIGSEGV`, and that
     `~/.local/state/sostenuto/desktop.log` contains `graphics: mini player drawn in software`.
  2. Check the mini player's transparency, drag, hover buttons, look switch, restore and quit.
  3. Open Settings → Appearance, set **Interface size** to 125%, 150% and 175%; confirm text,
     buttons, panels and dialogs scale live, the main window minimum size keeps controls usable,
     and the mini player scales too. Restart once to confirm the choice is remembered, then use
     **Reset interface size** to return to 100%.
  4. Try a smaller window and a maximized window at 150%, and confirm the **Ctrl+Q** / close /
     tray behaviour is unchanged.

## Discord presence application name (25 Dec 2026)

Owner report: Discord showed "Listening to ReChord" because the desktop presence used the shared
ReChord Discord application id. `desktopApp/.../DesktopIdentity.kt` now defines
`DISCORD_APPLICATION_ID = "1586020093748580494"`, and `DesktopDiscordRpc.kt` uses it for the
local IPC handshake/activity and the account-gateway fallback. `shared/.../DiscordApplication.kt`
is unchanged, so Android keeps its own id. The optional **Name** setting under **Rich presence →
Customize card** still overrides the card text when set; leaving it empty uses Sostenuto.

Local checks (`[LOCAL]`):

- Discord public RPC metadata for application `1586020093748580494` reports `name: "Sostenuto"`
  and an application icon hash (checked 2026-12-25).
- Targeted Discord tests in the container: `DesktopDiscordIdentityTest` (1),
  `DesktopDiscordIpcTest` (4), `DesktopDiscordArtworkTest` (2) and
  `DesktopDiscordAudioQualityTest` (2): 9/9 pass.
- Full JVM suite (`./gradlew :desktopApp:test :shared:jvmTest :sharedUi:jvmTest
  --console=plain -q` with the container-safe JDK 21 and memory flags): `BUILD SUCCESSFUL` —
  `:desktopApp:test` 513/513 fresh, `:shared:jvmTest` 246/246 and `:sharedUi:jvmTest` 142/142
  up-to-date from green cached runs; 901/901 total, 0 failures, 0 errors, 0 skipped.

Host verification (`[HOST]` — PENDING owner):

1. Rebuild and open Sostenuto on Linux Mint or CachyOS with Discord running. Open **Settings →
   Account & integrations**, enable Rich presence, play a song, and confirm Discord shows
   "Listening to Sostenuto" and uses the Sostenuto app icon when album artwork is off or
   unavailable.
2. If **Customize card → Name** has a value, clear it so Sostenuto's name is used; toggle Rich
   presence off and on to clear the old ReChord card, then restore any setting you changed.
3. If using the token fallback, confirm it also shows Sostenuto.

## Status summary

| Item | `[LOCAL]` | `[HOST]` |
|------|-----------|----------|
| Close-decision and prompt unit tests (`DesktopWindowVisibilityTest`) | PASS (13/13) | PENDING owner |
| XDG parser/resolver unit tests (`DesktopXdgDirsTest`) | PASS (13/13 POSIX; 13/13 under `C.UTF-8`) | PENDING owner |
| Existing lifecycle/notifier/folder tests unchanged | PASS (`DesktopMacFrameTest` 6, `DesktopStatusNotifierRestartTest` 2, `DesktopLocalFoldersTest` 3) | PENDING owner |
| Full JVM suite | PASS (901/901: desktop 513, shared 246, sharedUi 142) | PENDING owner |
| Mini-player renderer and interface-size unit tests | PASS (18/18: `DesktopRenderApiTest` 8, `DesktopUiScaleTest` 10) | PENDING owner on screen |
| Full `:desktopApp:test` module | PASS (513/513, 0 skipped) | PENDING owner on screen |
| Discord presence identity + IPC/artwork/quality tests | PASS (9/9) | PENDING owner with Discord running |
| Window/tray/fullscreen/raise/MPRIS matrix | NOT POSSIBLE (no display/D-Bus) | PENDING owner |
| XDG user dirs on screen/filesystem | PASS (parsers, temp dirs) | PENDING owner |
