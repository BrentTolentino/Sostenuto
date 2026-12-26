# Sostenuto — handoff for the next machine or assistant

Paste this whole file to the assistant (Claude, GPT or anyone) at the start of a new chat.

## What Sostenuto is

- **Sostenuto** is a Linux desktop music player for **Linux Mint** and **CachyOS** (and other
  x86_64 Linux desktops). It is forked from **Brio**, the Windows desktop port of **ReChord**
  (Android), made with the permission of Brio's maintainer Dominic (@Dodzminic). ReChord itself
  is a fork of **BitChord** by Kushagra Singh (@kushagrasinghx). Sostenuto, Brio, ReChord and
  BitChord are all GPL-3.0; keep their credits and notices.
- Code: Kotlin + Compose Multiplatform desktop, JDK 21. Desktop module is `:desktopApp`, package
  `com.music.bitchord.desktop` (internal package name kept from upstream for compatibility).
  Shared domain/network code is `:shared`; shared player UI is `sharedUi/`. A small C++ analyser
  lives under `desktopApp/native/`.
- Repos and remotes:
  - `origin` = `https://github.com/BrentTolentino/Sostenuto` (this fork).
  - `upstream` = `https://github.com/Dodzminic/Brio` (**read only, never push**).
  - Lineage only (not remotes): `dabestakoh/ReChord`, `kushagrasinghx/BitChord`.

## Getting started on Linux Mint and CachyOS

1. Install JDK 21, Git, CMake, Ninja and g++ (the exact `apt`/`pacman` commands are in
   [SETUP.md](../SETUP.md)).
2. `git clone https://github.com/BrentTolentino/Sostenuto.git`, `cd Sostenuto`, then
   `git remote add upstream https://github.com/Dodzminic/Brio.git` (read-only).
3. Run from source: `./gradlew :desktopApp:run`
4. Tests: `./gradlew :desktopApp:test :shared:jvmTest :sharedUi:jvmTest --console=plain -q`
5. Packaging:
   - Linux Mint: `./gradlew :desktopApp:packageDeb` (needs `fakeroot`) produces the `.deb` under
     `desktopApp/build/compose/binaries/main/deb/`; install with
     `sudo apt install ./desktopApp/build/compose/binaries/main/deb/sostenuto_0.1.0_amd64.deb`.
   - Any distro / CachyOS: `./gradlew :desktopApp:createDistributable` (needs `objcopy` from
     `binutils`) then
     `desktopApp/packaging/appimage.sh <app-image-dir> <out.AppImage> <appimagetool>`
     (or `APPIMAGETOOL=<path>`) produces the AppImage; run it with
     `--appimage-extract-and-run` if FUSE is unavailable. CI builds both; see
     `.github/workflows/desktop-release.yml`.
   - CachyOS / Arch: `packaging/aur/PKGBUILD` (with `sostenuto.desktop`, `sostenuto.png`, and
     `.SRCINFO` beside it) builds with `makepkg -si` from the `v0.1.0` release tag. Never run
     `makepkg` as root. The tarball checksum is pinned to the `v0.1.0` tag archive; after a new
     tag run `updpkgsums` and `makepkg --printsrcinfo > .SRCINFO` in `packaging/aur/`. Phase 1
     validation passed on CachyOS (2026-12-26); AUR submission (Phase 2) is on the backlog while
     AUR new-account registration is temporarily closed (monitor Arch news and aur-general).
   - CI: `.github/workflows/desktop-check.yml` runs the JVM tests on pushes and pull requests;
     `.github/workflows/desktop-release.yml` runs on a published release (or manual tag input) and
     attaches `Sostenuto-<ver>-linux-amd64.deb` and `Sostenuto-<ver>-linux-x86_64.AppImage`.
     `.github/workflows/desktop-apt-repo.yml` publishes stable releases into the signed APT
     repository on GitHub Pages using `packaging/apt/publish-repo.sh`; one-time GPG/Pages setup
     and Mint client commands are in [APT_REPO.md](APT_REPO.md).

## Rules the owner set

- Plain English in chat. The owner knows general IT terms, not Kotlin or Jetpack/Compose.
- Test on screen before committing. Passing tests do not prove hardware or on-screen behaviour;
  say honestly what was not checked. On Linux Mint and CachyOS this means actually launching the
  app and checking the window, tray, audio and fidelity screens.
- Fix the root cause, not the symptom. Every failure path must recover or fall back safely; when
  unsure, take the safe default.
- Add no popups or screen wording unless asked. Keep wording positive unless something is really
  wrong.
- No AI attribution in commits or PRs (no `Co-Authored-By`, no "Generated with" line).
- Never mention the upstream app's name ("BitChord") in branch names, commit messages or PR
  titles. Upstream credits belong only in `README.md`, `NOTICE`,
  `docs/UPSTREAM-SYNC-POLICY.md`, and the About credits.
- Never push to `upstream`. The owner pushes `main` and tags to `origin`, publishes GitHub
  releases, and submits the AUR package. Assistants commit locally and report.
- Ask before creating or switching branches. Merge to `main` only when the owner says so, by
  fast-forward.
- Never read, store or log passwords; keep cookies and tokens out of logs; on Linux sign-in
  sessions live in the OS Secret Service. Don't bypass Facebook/Google/Spotify security checks.
  Never print secret values (cookies, addon keys).
- Never show "bit-perfect" unless it really is: direct exact ALSA transport, no DSP, volume at
  100%, and a known PCM format. The system mixer is never bit-perfect. Never touch the user's
  music files.
- When testing changes a setting, put back only that one setting afterwards, never a whole backup.
- Evidence first: check logs, code or device output before naming a cause, and mark anything
  unproven.

## Linux paths and integration

- Log: `~/.local/state/sostenuto/desktop.log` (`$XDG_STATE_HOME/sostenuto`)
- Preferences: `~/.java/.userPrefs/com/sostenuto/desktop` (Java Preferences node
  `com.sostenuto.desktop`)
- Downloads: the XDG music folder (default `~/Music`) + `/Sostenuto`
- Sessions: OS Secret Service (keyring), keyed under `application = "sostenuto"`
- Tray: StatusNotifierItem over D-Bus (no tray icon where no watcher exists; close falls back to
  minimize/exit)
- MPRIS: bus name `org.mpris.MediaPlayer2.sostenuto`, desktop entry `sostenuto`
- Supported architecture: x86_64 only in 0.1.0
- Sostenuto reads and writes only its own prefs/log/keyring namespace; it never migrates or
  touches Brio/ReChord data.

## How a release works

1. Bump the version in `desktopApp/build.gradle.kts`: `sostenutoMajorMinor` (for example `"0.1"`)
   and `desktopVersionCode`; the package version is `major.minor.code` (first release `0.1.0`).
   The `-Pbitchord.version=X.Y.Z` override and `bitchord.version` runtime property are internal
   names kept from upstream.
2. Commit locally; after the release audit passes, tag `vX.Y.Z` locally. The owner pushes `main`
   and the tag to `origin`.
3. The owner publishes a GitHub release for the tag with the body from
   `docs/releases/sostenuto-v<ver>.md`. Publishing triggers
   `.github/workflows/desktop-release.yml`, which builds and attaches
   `Sostenuto-<ver>-linux-amd64.deb` and `Sostenuto-<ver>-linux-x86_64.AppImage`, and for stable
   releases `.github/workflows/desktop-apt-repo.yml`, which signs and deploys the APT repository
   to GitHub Pages (one-time setup and Mint client steps: [APT_REPO.md](APT_REPO.md)).
4. AUR (owner, on CachyOS): for a new version run `updpkgsums` and
   `makepkg --printsrcinfo > .SRCINFO` in `packaging/aur/`, validate with `makepkg -si` and
   `namcap`, push the updated packaging and submit the `sostenuto` package to the AUR. The
   `v0.1.0` checksum is already pinned and Phase 1 validation passed on CachyOS on 2026-12-26;
   AUR submission (Phase 2) is on the backlog until AUR new-account registration reopens.

## Where things stand (26 Dec 2026)

- Sostenuto is a fresh fork based on Brio v1.22.3 (base commit `4565d173`). Steps 1–8 are
  implemented and the **0.1.0 release is tagged and published**: tag `v0.1.0` (`74d2dbc3`),
  GitHub release **Sostenuto 0.1.0**, and Desktop release (Linux) run `51734117877` succeeded
  with both assets (`Sostenuto-0.1.0-linux-amd64.deb` 321,849,196 bytes and
  `Sostenuto-0.1.0-linux-x86_64.AppImage` 346,464,232 bytes). The owner verified source runs on
  Mint and CachyOS and installed the `.deb` on Mint. The approved construction plan lives at
  `plans/sostenuto-linux-port.md` in the working folder (untracked, not committed).
- APT repository (Mint updates): `packaging/apt/publish-repo.sh` and
  `.github/workflows/desktop-apt-repo.yml` are live. The owner configured the signing secrets
  (public key fingerprint `4EBE24324EEECC84D9514900C3F0B1370D1798A3`, expires 2028-12-24) and
  Pages Source "GitHub Actions"; manual run `51752146168` for `v0.1.0` succeeded and published
  the signed `InRelease` and keyring. On Mint, `apt update` accepted the signed repository and
  `apt-cache policy sostenuto` showed `0.1.0` from it, with the installed `.deb` now tracked by
  apt. The first live upgrade through apt/Mint Update Manager is pending the next release.
  Setup and client commands are in [docs/APT_REPO.md](APT_REPO.md).
- AUR (CachyOS updates): the `v0.1.0` tarball SHA-256 is pinned in `packaging/aur/PKGBUILD` and
  `.SRCINFO`, and Phase 1 validation passed on CachyOS on 2026-12-26: `updpkgsums`/`.SRCINFO`
  checks left the checksum unchanged (only `PKGBUILD` array formatting reflowed), `makepkg -si`
  built and installed `sostenuto 0.1.0-1` (468.22 MiB), `namcap PKGBUILD` was clean, the package
  `namcap` output was reviewed as expected for the bundled runtime with no `PKGBUILD` change
  (accepted `/opt` ELF path, bundled-JRE `java-runtime` false positive, unstripped `!strip`
  runtime, empty resources directory, bundled `libjvm.so`, runtime-loaded X11/GTK/GL
  dependencies), and the launch check from the application menu and terminal passed. AUR
  submission (Phase 2) is on the backlog: new AUR account registration is temporarily closed
  (HTTP 503, 2026-12-26) and there is no AUR account yet. The owner monitors Arch news and
  aur-general; once registration reopens, register, add the SSH public key, and push the four
  files in `packaging/aur/` to `ssh://aur@aur.archlinux.org/sostenuto.git`. Details:
  [docs/testing/linux-packaging.md](testing/linux-packaging.md).
- Discord presence: Sostenuto's desktop presence uses its own Discord application,
  `DISCORD_APPLICATION_ID = "1586020093748580494"` in `DesktopIdentity.kt`, registered in the
  Discord Developer Portal as **Sostenuto** (public RPC metadata verified 2026-12-25). The
  shared Android `DiscordApplication.ID` is unchanged; on-screen verification with the Discord
  app running is pending the owner.
- Local verification: full JVM suite 901/901 passing (desktop 513 fresh, shared 246 and sharedUi
  142 up-to-date from green cached runs); `createDistributable` and `packageDeb` build locally
  with host tools. The Step 9 audit has no
  FAIL; its checklist and owner actions are in
  [docs/testing/linux-release-0.1.0.md](testing/linux-release-0.1.0.md). Release notes are at
  [docs/releases/sostenuto-v0.1.0.md](releases/sostenuto-v0.1.0.md). Remaining `[HOST]` checks
  (live update prompt for a newer release, `xprop WM_CLASS`) and the first live APT upgrade are
  pending; AUR submission (Phase 2) is backlogged pending AUR registration reopening. The APT
  deployment, Mint 0.1.0 verification, and CachyOS AUR Phase 1 validation are recorded in
  `docs/testing/linux-*.md`.
- Known limits (0.1.0):
  - A direct `hw:` ALSA device may return EBUSY when PipeWire/PulseAudio holds the card;
    Sostenuto falls back to the system mixer and labels it honestly. No native PipeWire client
    ships in 0.1.0.
  - The system mixer is never bit-perfect; bit-perfect is shown only for direct exact ALSA
    transport (`S16_LE`/`FLOAT_LE`, no soft resampling), no DSP, volume at 100%, and a known PCM
    format. Volume below 100% is a blocker on both platforms.
  - Wayland window placement/focus is best-effort (the compositor may refuse to raise).
  - Desktop notifications are a no-op on Linux in 0.1.0.
  - Without a StatusNotifier watcher there is no tray icon; close-to-tray then minimizes instead
    of hiding (Ctrl+Q quits). A watcher that disappears after registration is not noticed until
    the tray controller restarts.
  - The 0.1.0 release `.deb` `Depends` includes `libasound2`, `xdg-utils`, and the desktop
    libraries. Its desktop entry has `Categories=Audio` and no `StartupWMClass`; the
    AppImage/AUR entries set `StartupWMClass=com-music-bitchord-desktop-MainKt` pending Mint
    `xprop WM_CLASS` confirmation.
  - AppImage requires FUSE unless run with `--appimage-extract-and-run`.
  - AUR pipeline: the `PKGBUILD`/`.SRCINFO` checksum is pinned to the `v0.1.0` tag archive;
    after a new tag run `updpkgsums` and `makepkg --printsrcinfo > .SRCINFO`. Phase 1 validation
    passed on CachyOS (2026-12-26); the package is not submitted to the AUR yet — submission is
    backlogged while new AUR account registration is temporarily closed.
  - In the **Update available** dialog on Linux the confirm button reads **Download** and
    opens the Sostenuto release page; it never installs in place. An installed 0.1.0 build
    should show no false prompt while 0.1.0 is latest; live verification of a newer release is
    pending the next release.
  - x86_64 only.

## Upstream sync

See [docs/UPSTREAM-SYNC-POLICY.md](UPSTREAM-SYNC-POLICY.md). Check upstream Brio before each
Sostenuto release and monthly; `upstream` is read-only; never push there. The 2026-12-26 pre-0.2.0
check found Brio `1.22.24` (`a5efe7c5`, 106 commits ahead of base `4565d173`); nothing was merged
or cherry-picked yet — evaluate commits against the policy's protected-file map first.

## Useful places in the code

- Audio sink and backends: `desktopApp/src/main/kotlin/com/music/bitchord/desktop/DesktopAudioSink.kt`,
  `DesktopAudioDevices.kt`, `DesktopLinuxAudioWatcher.kt`; the Linux port adds
  `DesktopLinuxAudio.kt` (JNA libasound binding, device parsing, PCM clock) and
  `DesktopPcmConverter.kt` (float → PCM 16 / float bytes).
- Pipeline, fidelity and honesty rules: `DesktopAudioPipeline.kt`, `DesktopAudioFidelity.kt`,
  `DesktopAudioPipelineUi.kt`, wired from `DesktopAudioEngine.kt` (`pipeline()`, minimal wiring).
- Playback engine and quality upgrades: `DesktopAudioEngine.kt` (`swapStream`, `cueAtPlayhead`).
  Decode buffer: `DesktopDecodeAhead.kt`. Sources and racing: `DesktopSourceRegistry.kt`,
  `DesktopAddon.kt`.
- Window, tray, single instance, XDG folders: `Main.kt`, `DesktopApp.kt`,
  `DesktopWindowVisibility.kt`, `DesktopStatusNotifier.kt`, `DesktopAwtTray.kt`,
  `DesktopXdgDirs.kt`; identity constants in `DesktopIdentity.kt`.
- MPRIS: `DesktopMpris.kt`. Update checker and dialog: `DesktopUpdateChecker.kt`,
  `DesktopUpdateDialog.kt`.
- Discord presence: `DesktopDiscordRpc.kt` (local IPC and gateway fallback),
  `DesktopDiscordIpc.kt`, `DesktopDiscordSettings.kt`; Sostenuto's registered Discord
  application id is `DesktopIdentity.DISCORD_APPLICATION_ID`.
- Settings/data home: `DesktopDataHome.kt` (prefs node `com.sostenuto.desktop`, state folder
  `sostenuto`).
- Branding assets and generator: `tools/branding/render-icons.mjs`,
  `docs/branding/sostenuto-icon.svg`, `desktopApp/src/main/composeResources/drawable/`
  (`logo.png`, `tray_icon.png`, `wordmark.png`), `desktopApp/packaging/icons/`,
  `sharedUi/src/commonMain/composeResources/drawable/ic_logo.xml`.
- Packaging and CI: `desktopApp/build.gradle.kts` (`nativeDistributions`),
  `desktopApp/packaging/appimage.sh`, `packaging/aur/PKGBUILD`,
  `packaging/apt/publish-repo.sh`, `.github/workflows/desktop-check.yml`,
  `.github/workflows/desktop-release.yml`, `.github/workflows/desktop-apt-repo.yml`.
- Linux evidence and release checklist: `docs/testing/linux-baseline.md`,
  `linux-audio.md`, `linux-desktop.md`, `linux-packaging.md`, `linux-release-0.1.0.md`.
- APT repository owner setup and Mint client steps: [docs/APT_REPO.md](APT_REPO.md).
