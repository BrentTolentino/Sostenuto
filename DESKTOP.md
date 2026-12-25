# Sostenuto Desktop (Linux)

Sostenuto is a Linux desktop music player for **Linux Mint** and **CachyOS**, forked from
[Brio](https://github.com/Dodzminic/Brio) (the Windows desktop port of ReChord, itself a fork of
BitChord). This document describes how the Linux desktop application is put together. For
installation and troubleshooting see [SETUP.md](SETUP.md); for conventions see
[CODING-STANDARDS.md](CODING-STANDARDS.md).

## Modules

- **`:shared`** — Kotlin Multiplatform domain, network and Ktor code shared with the Android app.
  Sostenuto does not modify it; upstream sync happens only through `docs/UPSTREAM-SYNC-POLICY.md`.
- **`:sharedUi`** — Compose Multiplatform shared player UI. Sostenuto changes are limited to
  visible brand assets and string values (keys and placeholders unchanged).
- **`:desktopApp`** — the Linux desktop application: Compose Desktop entry point, window, tray,
  MPRIS, audio sink and Linux backends, persistence, update checker, and packaging.
- **`desktopApp/native/`** — a small C++ Automix analyser built with CMake/Ninja/g++ when those
  tools are installed. Without them Gradle logs "no usable cmake" and builds without the analyser.

The desktop target uses **JDK 21**.

## Entry point and window behavior

- `Main.kt` starts the single-instance check, data-home setup, and the Compose Desktop
  application window (`DesktopApp.kt`).
- **Decorations:** on Linux the window keeps the desktop's own server-side decorations (title bar
  and borders provided by Cinnamon/KDE); Sostenuto does not force an undecorated window.
- **Single instance:** a second launch signals the running instance through a lock/socket under
  `$XDG_STATE_HOME/sostenuto` and asks it to come forward. On X11 the existing window is raised
  and focused; on Wayland focus/placement is best-effort because the compositor may refuse it.
- **Close behavior:** `DesktopWindowVisibility.kt` decides what the close button does with a pure
  `decideClose(closeToTray, trayAvailable, hasNonTrayQuit)` rule:
  - hide to the tray when the user chose "close to tray" **and** a StatusNotifierItem tray icon is
    really registered;
  - otherwise minimize when there is a non-tray way to quit, or exit;
  - a tray is never assumed: with no watcher on the desktop, Sostenuto falls back to minimize/exit
    instead of hiding where the user cannot get it back.
- **Fullscreen** (F11/Esc) works on X11 and Wayland; window size and placement are remembered where
  the session allows it.

## Desktop integration

- **Tray:** StatusNotifierItem over D-Bus (`DesktopStatusNotifier.kt`). If no StatusNotifier
  watcher is present the tray registers as unavailable (see close behavior above). Linux desktop
  notifications are a no-op in 0.1.0; the app does not fake them with popups.
- **MPRIS:** `DesktopMpris.kt` publishes `org.mpris.MediaPlayer2.sostenuto` (desktop entry
  `sostenuto`), so desktop media controls and tools like `playerctl` can play/pause/skip.
- **Desktop entry and icon:** installed packages provide `sostenuto.desktop`, the Sostenuto icon,
  and menu entries (`Audio`/`AudioVideo` category).
- **User folders:** `DesktopXdgDirs.kt` reads `~/.config/user-dirs.dirs` (`XDG_MUSIC_DIR`,
  `XDG_DOWNLOAD_DIR`), rejects relative paths and `..`, treats `$HOME/` as disabled and falls back
  to `~/Music` and `~/Downloads`. Downloads go to `<music dir>/Sostenuto`.
- **Identity:** product name, repository/release URLs, MPRIS bus name, desktop entry, keyring
  application name, and user-agent prefix live in `DesktopIdentity.kt`.

## Audio output on Linux

Playback goes through `DesktopAudioSink`. Linux offers two paths:

1. **System mixer (PipeWire/PulseAudio)** — the existing Java Sound `SourceDataLine` through ALSA
   `default`, handled by the desktop's sound server. Works out of the box and is **never**
   reported as bit-perfect.
2. **ALSA hardware (direct)** — `DesktopLinuxAudio.kt` opens an `hw:CARD=<id>,DEV=<n>` device
   directly through JNA `libasound` (`snd_pcm_*`). Devices come from `/proc/asound/cards` and
   `/proc/asound/pcm` (`DesktopAudioDevices.kt`), with ids validated as
   `^hw:CARD=[A-Za-z0-9_]+,DEV=\d+$`. Only `S16_LE` (2) and `FLOAT_LE` (14) formats are used, with
   no soft resampling (`softResample = 0`) and 200 ms latency; sample conversion is in
   `DesktopPcmConverter.kt`, pacing in `LinuxPcmClock`, and device availability/hotplug in
   `DesktopLinuxAudioWatcher.kt`. A single lock guards the native handle, error recovery retries a
   bounded number of times, and the handle is always closed deterministically.
   - If PipeWire or PulseAudio holds the card, opening `hw:` returns `EBUSY`. Sostenuto logs the
     reason and falls back to the system mixer; the Fidelity panel shows the path that actually
     ran. No native PipeWire client ships in 0.1.0.

### Fidelity and honesty

- `DesktopAudioPipeline.kt` passes the verified transport state (`verifiedTransportActive`,
  `verifiedTransportExact`, `transportDescription`) and `appliedGain = appVolume` into
  `DesktopAudioFidelity.kt`.
- `bitPerfectBlockers()` is platform-aware (with an injectable platform for tests). On Linux the
  system mixer is always a blocker; volume below 100% adds "Application volume is not at 100%".
- `ORIGINAL_DETAIL` on Linux reads "Original quality · Handled by the system mixer".
- A bit-perfect verdict is shown only when the direct exact ALSA transport is active, no DSP is
  applied, volume is 100%, and the PCM format is known and exact.
- `DesktopAudioPipelineUi.kt` displays the active path and the reasons for the verdict.

## Data locations

- **Preferences:** Java `Preferences` node `com.sostenuto.desktop` under
  `~/.java/.userPrefs/com/sostenuto/desktop` (statistics in `com.sostenuto.desktop.stats`). Long
  values are split as `name.0`, `name.1`, … .
- **State and logs:** `$XDG_STATE_HOME/sostenuto` (default `~/.local/state/sostenuto`) —
  `desktop.log`, local crash reports, single-instance files, media/analysis caches.
- **Cache:** `$XDG_CACHE_HOME/sostenuto` (default `~/.cache/sostenuto`) — local tags and artwork.
- **Downloads:** `<XDG music dir>/Sostenuto` (default `~/Music/Sostenuto`).
- **Sign-in sessions:** stored in the OS Secret Service (keyring) under the application attribute
  `sostenuto`, with the label `Sostenuto — YouTube Music session`.
- Sostenuto reads and writes only its own namespace; it never touches Brio/ReChord data and there
  is no legacy migration.

## Updates

- `DesktopUpdateChecker.kt` reads
  `https://api.github.com/repos/BrentTolentino/Sostenuto/releases?per_page=10`, ignores drafts,
  and compares the newest release with the running version (`-Dbitchord.version`, fallback
  `0.1.0`).
- On Linux an update is not installed in place (`canInstall = false`): the confirm button reads
  **Download** and calls `manualUpdateUrl(update, isLinux)`, which returns only the release page
  URL on Linux, so the user upgrades through their package manager (`.deb`, AUR) or by
  downloading the AppImage. Other platforms keep `downloadUrl ?: releaseUrl`. Linux Mint users
  who added the signed APT repository ([docs/APT_REPO.md](docs/APT_REPO.md)) get updates through
  Mint Update Manager/apt; CachyOS users get updates through the AUR package.
- Every URL goes through `isTrustedReleaseUrl(url)` (`java.net.URI`; `https`, host `github.com`,
  port `-1`, path exactly `/BrentTolentino/Sostenuto/releases` or below it, no `..`). The Windows
  installer path additionally requires `/releases/download/` and a `.exe` suffix. Rejected pages
  do not open (logged as `update: release page URL rejected`); rejected downloads report "Not a
  Sostenuto release file". Temp downloads use the `sostenuto-update-` prefix.

## Packaging

- `desktopApp/build.gradle.kts` `nativeDistributions` holds the Sostenuto package metadata
  (`packageName = "sostenuto"` inside `linux { ... }`, version from
  `sostenutoMajorMinor`/`desktopVersionCode`, Linux icon, category, maintainer, license).
- **Debian/Ubuntu (Mint):** `./gradlew :desktopApp:packageDeb` builds the `.deb`; CI renames it to
  `Sostenuto-<version>-linux-amd64.deb`. The generated package installs under `/opt/sostenuto`;
  the 0.1.0 release asset's `Depends` includes `libasound2`, `xdg-utils`, and the desktop
  libraries. Its desktop entry has `Categories=Audio` and no `StartupWMClass`; `postinst`
  installs it with `xdg-desktop-menu` from `/opt/sostenuto/lib/sostenuto-Sostenuto.desktop`.
  The GPL-3.0 text is at `/opt/sostenuto/share/doc/copyright`.
- **AppImage (any distro, CachyOS):** `./gradlew :desktopApp:createDistributable` (needs `objcopy`
  from `binutils`), then
  `desktopApp/packaging/appimage.sh <app-image-dir> <out.AppImage> <appimagetool>` (or
  `APPIMAGETOOL=<path>`) wraps the app image with `Sostenuto.AppDir`, `AppRun`,
  `sostenuto.desktop`, `sostenuto.png`, and `.DirIcon`; CI downloads pinned AppImageKit release 12
  (SHA-256 verified) and uploads `Sostenuto-<version>-linux-x86_64.AppImage`. The AppImage needs
  FUSE to mount; use `--appimage-extract-and-run` where FUSE is unavailable. The desktop entry
  sets `StartupWMClass=com-music-bitchord-desktop-MainKt` pending Mint `xprop WM_CLASS`
  confirmation.
- **AUR (CachyOS/Arch):** `packaging/aur/PKGBUILD`, `sostenuto.desktop`, `sostenuto.png`, and
  `.SRCINFO`; `depends` includes `alsa-lib` plus the desktop libraries, `options=('!strip')`,
  and the package installs into `/opt/sostenuto` with `/usr/bin/sostenuto`, the desktop entry,
  a hicolor 512x512 icon, and `LICENSE`/`NOTICE` under `/usr/share/licenses/sostenuto/`. The
  source tarball checksum is pinned to the `v0.1.0` tag archive; after a new tag run
  `updpkgsums` and `makepkg --printsrcinfo > .SRCINFO`. The package is not yet submitted to the
  AUR.
- **APT repository (Linux Mint):** `packaging/apt/publish-repo.sh` builds and signs the flat
  `stable` repository (`pool/main/s/sostenuto/`, `dists/stable/`, `sostenuto-archive-keyring.gpg`,
  `repo-version.txt`); `.github/workflows/desktop-apt-repo.yml` runs on stable release publication
  or manual tag dispatch and deploys it to GitHub Pages. Setup and Mint client commands:
  [docs/APT_REPO.md](docs/APT_REPO.md).
- **Architecture:** x86_64 only in 0.1.0. Linux packages are built on Ubuntu 22.04 against its
  glibc and require a desktop session (GTK 3, X11 or XWayland, OpenGL, ALSA).
- **CI:** `.github/workflows/desktop-check.yml` runs the JVM tests on push/pull request;
  `.github/workflows/desktop-release.yml` runs on `release: [published]` or `workflow_dispatch`
  with a `tag` input, validates the tag against the build version, runs the JVM tests, builds
  and verifies the `.deb` and AppImage, and uploads both with `gh release upload --clobber`.
  `.github/workflows/desktop-apt-repo.yml` runs on stable `release: [published]` or
  `workflow_dispatch` with a `tag` input, signs the APT repository, verifies it with apt, and
  deploys it to GitHub Pages.

## Tests

- Desktop unit tests live in `desktopApp/src/test/kotlin/com/music/bitchord/desktop/`.
- Run everything with:

```bash
./gradlew :desktopApp:test :shared:jvmTest :sharedUi:jvmTest --console=plain -q
```

- Linux-specific suites include `DesktopLinuxAudioTest`, `DesktopPcmConverter` coverage,
  `DesktopAudioFidelityTest`, `DesktopAudioPipelineTest`, `DesktopWindowVisibilityTest`,
  `DesktopXdgDirsTest`, `SostenutoBrandTest`, and the update-checker tests.
- Hardware and on-screen checks (Mint `.deb`, CachyOS AppImage/AUR, both audio paths, tray/MPRIS,
  Wayland notes) are recorded in `docs/testing/linux-baseline.md`, `linux-audio.md`,
  `linux-desktop.md`, `linux-packaging.md`, and `linux-release-0.1.0.md`.
- See [docs/DESKTOP_RELEASES.md](docs/DESKTOP_RELEASES.md) for the release protocol.
