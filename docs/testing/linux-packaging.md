# Linux packaging verification

Step 7 (`linux-packaging`) evidence. Local checks ran in the development container (Debian 12
x86_64, headless, 4 GB RAM, no display/D-Bus/audio, no system-wide installs; user-local JDK 21 at
`/cc-home/.local/jdk-21.0.13.1+2`). The container lacked `objcopy` and `fakeroot`, so local
packaging checks used Debian bookworm `.deb` files extracted under `/tmp/step7-tools` (binutils
2.40 and fakeroot 1.31) on `PATH`/`LD_LIBRARY_PATH` only; nothing was installed system-wide. Mint
Cinnamon X11 and CachyOS KDE Wayland checks and the GitHub Actions run are listed under `[HOST]`
and remain pending the owner; nothing below claims behavior that was not observed.

## What changed

- `desktopApp/build.gradle.kts`: added `packageName = "sostenuto"` inside `linux { ... }` so the
  Debian package is `sostenuto` while the launcher and app directory stay `Sostenuto` (Compose
  1.10.3 `LinuxPlatformSettings.packageName`). Existing `iconFile`, `menuGroup = "Audio"`,
  `appCategory = "AudioVideo;Audio;Player"`, `debMaintainer`, and `rpmLicenseType` are unchanged.
- `desktopApp/packaging/appimage.sh`: Sostenuto names throughout (`bin/Sostenuto`,
  `Sostenuto.AppDir`, `AppRun` exec `usr/bin/Sostenuto`, `sostenuto.desktop` with
  `Name=Sostenuto`, `Exec=Sostenuto`, `Icon=sostenuto`,
  `StartupWMClass=com-music-bitchord-desktop-MainKt`, and `sostenuto.png`/`.DirIcon` copied from
  `desktopApp/packaging/icons/AppIcon.png`); `set -euo pipefail`, quoted paths, third argument or
  `APPIMAGETOOL` environment variable for the pinned tool, deterministic output path supplied by
  the caller, and `ARCH=x86_64 APPIMAGE_EXTRACT_AND_RUN=1` so CI works without FUSE.
- `packaging/aur/PKGBUILD`, `packaging/aur/.SRCINFO`, `packaging/aur/sostenuto.desktop`,
  and `packaging/aur/sostenuto.png` (512×512 copy of `desktopApp/packaging/icons/AppIcon.png`):
  `pkgver=0.1.0`, 22 `depends`, `makedepends`, `options=('!strip')`, build with
  `./gradlew :desktopApp:createDistributable -Pbitchord.version="${pkgver}"`, install the app
  image under `/opt/sostenuto`, `/usr/bin/sostenuto` symlink, desktop entry, hicolor icon, and
  `LICENSE`/`NOTICE` under `/usr/share/licenses/sostenuto/`. Local file checksums are real; the
  source tarball checksum is now pinned to the `v0.1.0` tag archive (it was the documented
  placeholder `TODO` at Step 7; see the 2026-12-25 addendum).
- `.github/workflows/desktop-release.yml`: rewritten as a Linux-only release workflow. Triggers on
  `release: types: [published]` and `workflow_dispatch` with a required `tag` input; permissions
  `contents: write`; concurrency per tag with `cancel-in-progress: false`; job on `ubuntu-22.04`
  with timeout 60 minutes. Steps: checkout the tag, Temurin 21, Gradle setup, apt prerequisites
  (`cmake ninja-build g++ dpkg-dev fakeroot binutils libasound2 libgtk-3-0 libgl1 file`), tag
  format and version match against `sostenutoMajorMinor`/`desktopVersionCode`, JVM tests,
  `:desktopApp:packageDeb :desktopApp:createDistributable`, deb rename and `Package`/`Version`
  checks, pinned AppImageKit release 12 `appimagetool` download with SHA-256 verification,
  AppImage build via `desktopApp/packaging/appimage.sh`, artifact verification, and
  `gh release upload "$TAG" ... --clobber` with `GH_TOKEN: ${{ github.token }}`. On failure it
  uploads `desktop-test-reports`. No Windows job remains; `desktop-check.yml` is untouched.
- `DesktopUpdateChecker.kt` / `DesktopUpdateDialog.kt`: added `manualUpdateUrl(update, isLinux)`
  and `isTrustedReleaseUrl(url)`. Linux opens only the HTML `releaseUrl`; Windows keeps
  `downloadUrl ?: releaseUrl`; both choices must be `https://github.com/BrentTolentino/Sostenuto/releases`
  (or a path below it, with no `..`). `canInstall` remains Windows-only. Tests were added to
  `DesktopUpdateCheckerTest.kt`.

## Local checks (`[LOCAL]`)

| Check | Command | Result |
|-------|---------|--------|
| Shell syntax | `bash -n desktopApp/packaging/appimage.sh packaging/aur/PKGBUILD` | PASS (exit 0) |
| Workflow sanity | Node check for tabs, `ubuntu-22.04`, `temurin`, `tags`, `--clobber`, asset names, pinned SHA | PASS (14 checks) |
| Whitespace / license | `git diff --check`; `git diff --exit-code 4565d173 -- LICENSE` | PASS (clean; LICENSE unchanged) |
| Brand grep | `rg -n 'BitChord\|bitchord\|Brio\|ReChord' desktopApp/packaging packaging .github/workflows/desktop-release.yml` | Only internal identifiers and intentional lineage; classified below |
| Update helper tests | `./gradlew :desktopApp:test --tests "com.music.bitchord.desktop.DesktopUpdateCheckerTest"` | PASS (6 tests, 0 failures/errors/skipped) |
| Full JVM suite | `./gradlew :desktopApp:test :shared:jvmTest :sharedUi:jvmTest --rerun-tasks` | PASS (869/869: desktop 487, shared 240, sharedUi 142; 0 failures/errors/skipped) |
| App image build | `./gradlew :desktopApp:createDistributable` | PASS with user-local `objcopy` (see below) |
| Deb build | `./gradlew :desktopApp:packageDeb` | PASS with user-local `fakeroot` (see below) |
| AppImage staging | `desktopApp/packaging/appimage.sh` with a stub `appimagetool` | PASS (staging checks; real appimagetool not executed) |

### Brand grep classification

- `StartupWMClass=com-music-bitchord-desktop-MainKt` in `desktopApp/packaging/appimage.sh` and
  `packaging/aur/sostenuto.desktop`, plus the comment naming
  `com.music.bitchord.desktop.MainKt`: retained main class (D1); the exact `WM_CLASS` still needs
  Mint `xprop` confirmation.
- `desktopApp/packaging/proguard-rules.pro` `com.music.bitchord.*` keeps: retained internal
  package (D1), untouched.
- `desktopApp/packaging/windows/harden-installer.ps1` comments mentioning ReChord/BitChord:
  pre-existing upstream Windows packaging, untouched.
- `packaging/aur/PKGBUILD`: `-Pbitchord.version` is the retained internal version property (D1);
  `pkgdesc` says "forked from Brio" per the plan's exact template (lineage credit).

### App image and deb build details

- `:desktopApp:createDistributable` first failed offline at `:desktopApp:checkRuntime` because
  `org.jetbrains.compose:gradle-plugin-internal-jdk-version-probe:1.10.3` was not cached. A retry
  without `--offline` fetched the probe, then failed at `:desktopApp:createRuntimeImage` because
  `jlink --strip-native-commands` could not find `objcopy`. With the extracted binutils 2.40
  `objcopy` on `PATH` and its libraries on `LD_LIBRARY_PATH`, the task succeeded:
  - output: `desktopApp/build/compose/binaries/main/app/Sostenuto/` (471 MB);
  - `bin/Sostenuto` is executable (22,008 bytes);
  - `lib/app/Sostenuto.cfg` has `app.mainclass=com.music.bitchord.desktop.MainKt`,
    `java-options=-Xmx512m`, and `java-options=-Dbitchord.version=0.1.0`;
  - `lib/runtime/` holds the bundled JDK runtime; `lib/Sostenuto.png` is the app icon.
- `:desktopApp:packageDeb` succeeded with the extracted fakeroot wrapper:
  - output: `desktopApp/build/compose/binaries/main/deb/sostenuto_0.1.0_amd64.deb`
    (317,433,976 bytes);
  - `dpkg-deb -f`: `Package: sostenuto`, `Version: 0.1.0`, `Architecture: amd64`,
    `Maintainer: Sostenuto <BrentTolentino@users.noreply.github.com>`,
    `Depends: libc6, libgcc-s1, libstdc++6, xdg-utils`;
  - `dpkg-deb -I`: `Section: AudioVideo;Audio;Player`, `Priority: optional`,
    `Provides: sostenuto`, `Description: Sostenuto — a Linux desktop music player`,
    `Installed-Size: 480548`, with `postinst`, `prerm`, `preinst`, and `postrm` scripts;
  - `dpkg-deb -c`: everything lives under `/opt/sostenuto` (`bin/Sostenuto`,
    `lib/Sostenuto.png`, `lib/sostenuto-Sostenuto.desktop`, `lib/app`, `lib/runtime`, and
    `share/doc/copyright`);
  - `share/doc/copyright` contains the GPL-3.0 text and the lineage credit
    ("Copyright © 2026 Brent Tolentino. Based on Brio by Dodzminic, ReChord by dabestakoh, and
    BitChord by kushagrasinghx."). There are no separate project `LICENSE`/`NOTICE` files in the
    deb (only the JDK runtime legal files);
  - the jpackage desktop entry at `/opt/sostenuto/lib/sostenuto-Sostenuto.desktop` is:

```ini
[Desktop Entry]
Name=Sostenuto
Comment=Sostenuto — a Linux desktop music player
Exec=/opt/sostenuto/bin/Sostenuto
Icon=/opt/sostenuto/lib/Sostenuto.png
Terminal=false
Type=Application
Categories=Audio
MimeType=
```

  `postinst` runs `xdg-desktop-menu install /opt/sostenuto/lib/sostenuto-Sostenuto.desktop`;
  `prerm` uninstalls it. The generated entry has no `StartupWMClass` and no `StartupNotify`, and
  `Depends` does not include `libasound2` or the desktop libraries (GTK 3, GL, X11). Compose
  1.10.3 `LinuxPlatformSettings` exposes `packageName`, `appRelease`, `appCategory`,
  `debMaintainer`, `menuGroup`, `rpmLicenseType`, `debPackageVersion`, and `rpmPackageVersion`,
  but no dependency list; the deb was not hand-patched. Mint/Ubuntu users need `libasound2`
  (normally already installed) and the normal desktop libraries; the AUR package declares
  `alsa-lib` and the desktop libraries explicitly.

### AppImage staging validation

The downloaded `appimagetool` binary was not executed in the container (no FUSE and it is an
untrusted download); its release 12 asset SHA-256 is pinned in the workflow
(`d918b4df547b388ef253f3c9e7f6529ca81a885395c31f619d9aaf7030499a13`). The script was exercised
with a stub tool and a fake app image directory; the stub confirmed `AppRun` is executable and
execs `$HERE/usr/bin/Sostenuto`, `sostenuto.desktop` has the expected `Name`/`Exec`/`Icon`/
`StartupWMClass`, `sostenuto.png` and `.DirIcon` exist, `usr/bin/Sostenuto` is executable,
`ARCH=x86_64` and `APPIMAGE_EXTRACT_AND_RUN=1` are passed, and the output file is written. A
missing tool path exits 1 with `appimagetool is not executable: ...`. The real AppImage build and
launch remain `[HOST]`/CI checks.

### Dependency derivation

- `ldd` on the built `libskiko-linux-x64.so`: `libGL.so.1`, `libX11.so.6`, `libfontconfig.so.1`,
  `libgcc_s.so.1`, `libstdc++.so.6`, `libc.so.6`, `libm.so.6`.
- `ldd` on `lib/runtime/lib/libawt_xawt.so`: `libX11.so.6`, `libXext.so.6`, `libXi.so.6`,
  `libXrender.so.1`, `libXtst.so.6`, plus the bundled `libawt`/`libjava`/`libjvm`.
- `ldd` on `lib/runtime/lib/libfontmanager.so`: `libfreetype.so` (bundled in the runtime).
- `ldd` on `lib/libapplauncher.so`: `libc.so.6`, `libdl.so.2`, `libm.so.6`.
- ALSA is loaded at runtime through JNA `libasound`, so the AUR package includes `alsa-lib`
  (Mint/Ubuntu equivalent: `libasound2`).
- The PKGBUILD `depends` list contains the plan's expected Arch package set plus `alsa-lib`;
  the owner's CachyOS Phase 1 run on 2026-12-26 confirmed it installs and runs (see the CachyOS
  PKGBUILD result below).

### Checksums

- `packaging/aur/sostenuto.desktop`:
  `c1ac35f4a5285c8119cfb610be795f9321385e8c6704e8d016811e11bd91809e`.
- `packaging/aur/sostenuto.png`:
  `63eac2c43ad9469792071ac992e41c473ba810211c3fb4d0c365d64a8422ce16` (identical to
  `desktopApp/packaging/icons/AppIcon.png`).
- Source tarball `sostenuto-0.1.0.tar.gz` (tag `v0.1.0` archive):
  `fd635ea34a0f5873fd748d69d212a1329ac291ec46c689c489051581c34b9afa`, verified twice from
  `https://github.com/BrentTolentino/Sostenuto/archive/refs/tags/v0.1.0.tar.gz` and pinned in
  `packaging/aur/PKGBUILD` and `.SRCINFO`. (At Step 7 the tag did not exist yet, so the value
  was a documented `TODO`.)

## Host verification (`[HOST]` — pending owner)

### Linux Mint (Cinnamon X11)

```bash
./gradlew :desktopApp:packageDeb --console=plain -q
ls desktopApp/build/compose/binaries/main/deb/
dpkg-deb -I desktopApp/build/compose/binaries/main/deb/sostenuto_0.1.0_amd64.deb
dpkg-deb -c desktopApp/build/compose/binaries/main/deb/sostenuto_0.1.0_amd64.deb | head -40
sudo apt install ./desktopApp/build/compose/binaries/main/deb/sostenuto_0.1.0_amd64.deb
# or the CI asset: sudo apt install ./Sostenuto-0.1.0-linux-amd64.deb
sostenuto
xprop WM_CLASS   # click the Sostenuto window and record the exact class
# check menu entry, window title/icon, tray/close/restore, system-mixer playback,
# direct hw: playback if a free device exists, MPRIS with playerctl, and XDG folders
sudo apt remove sostenuto
# confirm user data remains under ~/.java/.userPrefs/com/sostenuto/desktop,
# ~/.local/state/sostenuto, ~/.cache/sostenuto, and ~/Music/Sostenuto
```

Record: `dpkg-deb -I/-c` output; install, launch, and remove results; the exact `WM_CLASS` versus
`StartupWMClass=com-music-bitchord-desktop-MainKt` in the AppImage/AUR desktop files (the
jpackage deb entry has no `StartupWMClass`; if grouping fails, record the limitation or owner
decision); upgrade reinstall (`sudo apt install --reinstall ./...deb`) preserving user data; and
whether `libasound2` is present by default (if not, `sudo apt install libasound2`).

### CachyOS (KDE Wayland)

AppImage:

```bash
./gradlew :desktopApp:createDistributable --console=plain -q
# download pinned appimagetool release 12 and verify its SHA-256 (or use the CI artifact)
APPIMAGETOOL=/path/to/appimagetool-x86_64.AppImage ./desktopApp/packaging/appimage.sh \
  desktopApp/build/compose/binaries/main/app/Sostenuto \
  dist/Sostenuto-0.1.0-linux-x86_64.AppImage "$APPIMAGETOOL"
chmod +x dist/Sostenuto-0.1.0-linux-x86_64.AppImage
./dist/Sostenuto-0.1.0-linux-x86_64.AppImage
# if FUSE is unavailable:
./dist/Sostenuto-0.1.0-linux-x86_64.AppImage --appimage-extract-and-run
```

Record launch, window/tray/audio/MPRIS behavior, Wayland placement/focus notes, and whether FUSE
or `--appimage-extract-and-run` was needed. The AppImage does not install a menu entry by itself.

PKGBUILD:

```bash
bash -n packaging/aur/PKGBUILD
cd packaging/aur
# tag v0.1.0 exists; checksum is already pinned for 0.1.0
updpkgsums
makepkg --printsrcinfo > .SRCINFO
makepkg -si          # as a normal user, never root
namcap PKGBUILD
namcap sostenuto-0.1.0-1-x86_64.pkg.tar.zst
sostenuto
sudo pacman -Rns sostenuto
```

Record `makepkg`/`namcap` output, installed files (`/opt/sostenuto`, `/usr/bin/sostenuto`,
`/usr/share/applications/sostenuto.desktop`,
`/usr/share/icons/hicolor/512x512/apps/sostenuto.png`,
`/usr/share/licenses/sostenuto/{LICENSE,NOTICE}`), launch, and that uninstall leaves user data.
`makepkg`/`namcap` are not available in the container (no Arch tools); only `bash -n` was run
locally. The `v0.1.0` tarball checksum is pinned in the committed files.

**Result (2026-12-26): Phase 1 passed on CachyOS (KDE Wayland), run as a normal user.**

- `updpkgsums` / `makepkg --printsrcinfo > .SRCINFO`: the tarball checksum recomputed identically
  (`fd635ea34a0f5873fd748d69d212a1329ac291ec46c689c489051581c34b9afa`), `.SRCINFO` had no diff,
  and the only `PKGBUILD` diff was `updpkgsums` reflowing the `sha256sums` array formatting.
- `makepkg -si` built and installed `sostenuto 0.1.0-1` (468.22 MiB installed; source validation
  passed; icon and desktop MIME cache hooks ran normally). No source or checksum changes were
  needed.
- `namcap PKGBUILD` printed no findings.
- `namcap sostenuto-0.1.0-1-x86_64.pkg.tar.zst` reported 2 errors and warnings; all were
  reviewed as expected for a self-contained jpackage app that bundles its own Java runtime under
  `/opt`, and no `PKGBUILD` change was needed:
  - `E: ELF files outside of a valid path ('opt/')` — accepted exception: `/opt/<app>` is the
    standard place for self-contained apps that bundle their own runtime (for example `code` and
    `discord`).
  - `E: Dependency java-runtime detected and not included` — false positive: the class files run
    on the bundled runtime in `/opt/sostenuto/lib/runtime`, so a system `java-runtime` would be
    redundant and is correctly omitted.
  - `W: ELF file ... is unstripped` — intentional: `options=('!strip')` protects the bundled
    runtime and native libraries.
  - `W: Directory (opt/sostenuto/lib/app/resources) is empty` — jpackage artifact.
  - `W: Referenced library 'libjvm.so' is an uninstalled dependency` — `libjvm.so` is bundled in
    `/opt/sostenuto/lib/runtime/lib/server/`, not missing from the system.
  - `W: Unused shared library ...` — harmless namcap noise from bundled runtime libraries.
  - `W: Dependency ... detected and implicitly satisfied` — informational; the declared
    dependency closure already provides them.
  - `W: Dependency included, but may not be needed` (13 X11/GTK/GL libraries) — false alarm:
    those libraries are loaded at runtime rather than linked directly and must stay in `depends`.
- The launch check from the application menu and terminal passed.
- AUR submission (Phase 2) is on the backlog: new AUR account registration is temporarily closed
  (HTTP 503, 2026-12-26). The owner monitors Arch news and aur-general; once registration reopens,
  register the account, add the SSH public key, and push the four files in `packaging/aur/` to
  `ssh://aur@aur.archlinux.org/sostenuto.git`.

### GitHub Actions release workflow

Expected: publishing release tag `v0.1.0` (or `workflow_dispatch` with tag `v0.1.0`) runs
`Desktop release (Linux)` on `ubuntu-22.04`, verifies the tag against the build version, runs the
JVM tests, builds the deb and app image, verifies `Package: sostenuto` and the version, downloads
the pinned `appimagetool` with SHA-256 verification, builds the AppImage, and uploads
`Sostenuto-0.1.0-linux-amd64.deb` and `Sostenuto-0.1.0-linux-x86_64.AppImage` with `--clobber`.

**Result (2026-12-25):** the owner published release `v0.1.0` (`74d2dbc3`); run `51734117877`
succeeded with `Sostenuto-0.1.0-linux-amd64.deb` (321,849,196 bytes) and
`Sostenuto-0.1.0-linux-x86_64.AppImage` (346,464,232 bytes). The owner installed the `.deb` on
Mint.

### Update button

The Linux release-page choice is unit-tested. 0.1.0 is now the latest published release, so an
installed 0.1.0 build should see no false update; with a newer release (or a forced
`-Pbitchord.version=0.0.1` build) **Download** should open the Sostenuto GitHub release page in
the default browser and never download an installer on Linux. Live verification of the dialog
showing a newer release is pending the next release; the choice and URL trust are unit-tested.

## Known limitations and Step 8 doc deltas

- The 0.1.0 release `.deb` declares `Depends` including `libasound2`, `xdg-utils`, and the desktop
  libraries (verified with `dpkg-deb --field` on `Sostenuto-0.1.0-linux-amd64.deb`). Keep
  `alsa-lib` in the AUR package and do not hand-patch the generated deb.
- The jpackage deb desktop entry has `Categories=Audio` and no `StartupWMClass`, and is installed
  by `xdg-desktop-menu` from `/opt/sostenuto/lib/sostenuto-Sostenuto.desktop`; the AppImage and
  AUR desktop files use `StartupWMClass=com-music-bitchord-desktop-MainKt` pending Mint `xprop`
  verification. The deb carries the GPL-3.0 copyright file under
  `/opt/sostenuto/share/doc/copyright`; the AUR package installs `LICENSE` and `NOTICE` under
  `/usr/share/licenses/sostenuto/`.
- AppImage requires FUSE unless run with `--appimage-extract-and-run`; the script sets
  `APPIMAGE_EXTRACT_AND_RUN=1` for the pinned `appimagetool` in CI. AppImageKit release 12 is
  pinned instead of the moving `continuous` tag.
- x86_64 only in 0.1.0.
- The AUR tarball checksum is pinned to the `v0.1.0` tag archive; after a new tag, run
  `updpkgsums` and regenerate `.SRCINFO` with `makepkg --printsrcinfo > .SRCINFO`.
- `pkgdesc` includes "forked from Brio" per the plan template (lineage credit); internal
  `bitchord` identifiers are retained per D1.
- Step 8 doc deltas: `SETUP.md` should show the `appimagetool` argument/`APPIMAGETOOL` and note
  that `binutils` is also needed for `createDistributable`; `DESKTOP.md` and
  `docs/DESKTOP_RELEASES.md` should use the `manualUpdateUrl(update, isLinux)` signature and
  mention release-page URL validation; `README.md`/`SETUP.md` should note the deb's `libasound2`
  runtime dependency and AppImage FUSE/`--appimage-extract-and-run`; `docs/HANDOFF.md` should
  reflect the current status and limits; `docs/UPSTREAM-SYNC-POLICY.md` needs the Sostenuto
  rewrite; `CODING-STANDARDS.md` should mention the release-page URL validation alongside the
  installer trust check.

## Status summary

| Item | `[LOCAL]` | `[HOST]` |
|------|-----------|----------|
| Shell syntax, workflow sanity, whitespace, LICENSE | PASS | — |
| Brand grep classification | PASS (internal identifiers/lineage only) | — |
| `DesktopUpdateCheckerTest` | PASS (6/6) | — |
| Full JVM suite | PASS (869/869: desktop 487, shared 240, sharedUi 142) | PENDING owner |
| `createDistributable` | PASS (user-local `objcopy`; 471 MB app image) | PENDING owner (normal host tools) |
| `packageDeb` | PASS (user-local `fakeroot`; 317 MB deb, metadata inspected) | PENDING owner (install/launch/remove) |
| AppImage staging | PASS with stub tool | PENDING owner/CI (real appimagetool build + launch) |
| Mint deb install/launch/remove/`WM_CLASS` | NOT POSSIBLE (headless container) | PENDING owner |
| CachyOS PKGBUILD/`namcap` (Phase 1) | NOT POSSIBLE (no Arch tools) | PASS (owner, 2026-12-26: `makepkg -si` built/installed; `namcap` reviewed as expected; no PKGBUILD change) |
| CachyOS AppImage | NOT POSSIBLE (no Arch tools) | PENDING owner |
| AUR submission (Phase 2) | — | BACKLOG: AUR new-account registration temporarily closed (2026-12-26); owner monitoring Arch news/aur-general |
| Release workflow run | NOT POSSIBLE (no GitHub credentials) | PASS (owner, run 51734117877, 2026-12-25; both assets) |
| Live Linux update button | NOT POSSIBLE (no published release) | PENDING owner (next release; logic unit-tested) |
| APT repository | PASS (local builder/signer with real deb; owner workflow run 51752146168, 2026-12-25) | PASS (owner Mint client accepted signed InRelease, 0.1.0 listed from repo; next-release upgrade pending) |

## Post-audit addendum (2026-12-25): release, pinned AUR checksum, APT repository

- Public release: tag `v0.1.0` on `74d2dbc3`; release workflow run `51734117877` succeeded and
  attached the 0.1.0 `.deb` and AppImage; the owner installed the `.deb` on Mint. `dpkg-deb
  --field` on the released `.deb` shows `Depends` including `libasound2`, `xdg-utils`, and the
  desktop libraries (the four-package `Depends` recorded above came from the local container
  build, not the release asset); `README.md`/`SETUP.md` now describe dependencies as declared by
  the package.
- AUR: tarball SHA-256 `fd635ea34a0f5873fd748d69d212a1329ac291ec46c689c489051581c34b9afa`
  pinned in `packaging/aur/PKGBUILD` and `.SRCINFO`; `sostenuto.desktop`
  (`c1ac35f4a5285c8119cfb610be795f9321385e8c6704e8d016811e11bd91809e`) and `sostenuto.png`
  (`63eac2c43ad9469792071ac992e41c473ba810211c3fb4d0c365d64a8422ce16`) match the committed
  files. (The `9739d850...` value in the 2026-12-23 emerald addendum is stale; the current files
  match `.SRCINFO`.) Owner `makepkg -si`/`namcap` Phase 1 validation passed on CachyOS on
  2026-12-26 (see the CachyOS PKGBUILD result above); AUR submission (Phase 2) is backlogged while
  AUR new-account registration is temporarily closed.
- APT repository: added `packaging/apt/publish-repo.sh` (builds/signs `pool/` and `dists/stable/`
  with `InRelease`, `Release.gpg`, the exported keyring and `repo-version.txt`) and
  `.github/workflows/desktop-apt-repo.yml` (stable release or manual tag, waits for the release
  deb, refuses downgrades, builds/signs, verifies with apt, deploys GitHub Pages). Local
  `[LOCAL]` tests with Debian 12 `gpg` 2.2.40 (`gpg-agent`) and `apt` 2.6.2 against the real
  321,849,196-byte 0.1.0 deb: no-passphrase key, passphrase-protected key, multi-key selection
  via `APT_GPG_KEY_ID`, wrong/missing passphrase, version mismatch, non-empty site dir, and
  missing secret all behaved as expected; `apt-get update` + `apt-cache policy` showed
  `Candidate: 0.1.0` and the pool filename.
- APT deployment and Mint client (owner, 2026-12-25): configured the signing secret (public key
  fingerprint `4EBE24324EEECC84D9514900C3F0B1370D1798A3`, expires 2028-12-24) and Pages Source
  "GitHub Actions"; `gh workflow run desktop-apt-repo.yml -f tag=v0.1.0` created run
  `51752146168`, and the published
  `https://brenttolentino.github.io/Sostenuto/dists/stable/InRelease` and
  `sostenuto-archive-keyring.gpg` were readable. Mint client: `apt update` fetched the signed
  Sostenuto `InRelease` and `Packages` without signature errors; `sudo apt install sostenuto`
  reported `sostenuto is already the newest version (0.1.0)` (the `.deb` install is now tracked
  by apt); `apt-cache policy sostenuto` showed `Installed: 0.1.0`, `Candidate: 0.1.0`, with
  `500 https://brenttolentino.github.io/Sostenuto stable/main amd64 Packages`. Mint emitted a
  harmless `N: Skipping acquire ... doesn't support architecture 'i386'` notice because the
  system has i386 enabled; `docs/APT_REPO.md` now uses `deb [arch=amd64 ...]` to avoid it. A
  `repository.spotify.com ... NO_PUBKEY` warning was unrelated/pre-existing. The first live
  upgrade through apt/Mint Update Manager remains pending the next release.
