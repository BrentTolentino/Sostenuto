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

## Status summary

| Item | `[LOCAL]` | `[HOST]` |
|------|-----------|----------|
| Close-decision and prompt unit tests (`DesktopWindowVisibilityTest`) | PASS (13/13) | PENDING owner |
| XDG parser/resolver unit tests (`DesktopXdgDirsTest`) | PASS (13/13 POSIX; 13/13 under `C.UTF-8`) | PENDING owner |
| Existing lifecycle/notifier/folder tests unchanged | PASS (`DesktopMacFrameTest` 6, `DesktopStatusNotifierRestartTest` 2, `DesktopLocalFoldersTest` 3) | PENDING owner |
| Full JVM suite | PASS (867/867: desktop 485, shared 240, sharedUi 142) | PENDING owner |
| Window/tray/fullscreen/raise/MPRIS matrix | NOT POSSIBLE (no display/D-Bus) | PENDING owner |
| XDG user dirs on screen/filesystem | PASS (parsers, temp dirs) | PENDING owner |
