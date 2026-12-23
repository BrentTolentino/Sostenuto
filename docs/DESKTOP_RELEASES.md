# Sostenuto desktop releases and the update check

How a Sostenuto Linux desktop build gets its version, how its files are named on the releases
page, how the app finds out a newer one exists, and what to check before publishing. The Windows
release protocol used by Brio is not used by Sostenuto; upstream release notes remain in the Brio
repository and in `docs/releases/` history.

## 1. One version, stamped from one place

- The public version is a plain string such as `0.1.0` (no leading `v`). First release: `0.1.0`.
- `desktopApp/build.gradle.kts` defines:
  - `sostenutoMajorMinor = "0.1"` — the major.minor line;
  - `desktopVersionCode = 0` — the numeric build segment;
  - `nativePackageVersion = "$sostenutoMajorMinor.$desktopVersionCode"` → `0.1.0`;
  - `appVersion` — `-Pbitchord.version=...` when passed (with any leading `v` removed), otherwise
    `nativePackageVersion` (`0.1.0`).
- The `appVersion` is baked into every package by
  `jvmArgs("-Dbitchord.version=$appVersion")` in the `compose.desktop` block of
  `desktopApp/build.gradle.kts`, covering deb and the AppImage (which wraps the same app image).
  Do not remove that line: the app would fall back to its hardcoded `0.1.0` default and the update
  check would compare against the wrong version.
- `-Pbitchord.version=0.1.0` remains the build-time override (the property name is an internal
  identifier kept from upstream).
- A pre-release suffix such as `0.2.0-beta1` is treated as older than `0.2.0`, which is older
  than `0.2.1`.

## 2. Package versions are numeric

Installer formats need a numeric version, so `nativePackageVersion` is `major.minor.code`
(`0.1.0` for the first release).

- Bump `desktopVersionCode` for **every** published build, including betas: `0.1.1`, `0.1.2`, … .
  Package managers and the AUR compare versions numerically; reusing the same version makes an
  upgrade look like "already installed".
- If jpackage rejects a `.0` build segment on the host or CI, use `desktopVersionCode = 1` (giving
  `0.1.1`) and record the deviation in the plan ledger and release notes.
- deb uses the same `nativePackageVersion`; do not hand-edit package versions anywhere else.
- The Linux package name is `sostenuto` and the desktop entry is `sostenuto.desktop`. Do not rename
  them: upgrades and MPRIS/desktop integration depend on them.

## 3. File names on the releases page

`.github/workflows/desktop-release.yml` builds and uploads these exact names, where `<ver>` is the
version from section 1 (`0.1.0`):

| Artifact | File |
|---|---|
| Linux Mint / Debian package | `Sostenuto-<ver>-linux-amd64.deb` |
| Portable Linux AppImage | `Sostenuto-<ver>-linux-x86_64.AppImage` |

Rules:

- Keep the platform tails exactly as above. The update check matches Linux assets on the endings
  `.AppImage`, then `-linux-amd64.deb`; a rename silently stops the check from finding a release
  asset (it then falls back to the release page).
- Both files must be attached to the same GitHub release as the tag.
- Upload built files to the release; do not rely on GitHub's generated source archives. (The AUR
  `PKGBUILD` fetches the tag tarball `v<ver>.tar.gz` separately.)
- Only `x86_64` is supported in 0.1.0. A future architecture gets its own suffix and must be added
  to `installerUrl()` in `DesktopUpdateChecker.kt`.

## 4. How the app finds an update

`desktopApp/src/main/kotlin/com/music/bitchord/desktop/DesktopUpdateChecker.kt`, shown as a dialog
from `DesktopApp.kt`:

1. At launch it calls
   `GET https://api.github.com/repos/BrentTolentino/Sostenuto/releases?per_page=10`. It reads the
   release list rather than GitHub's "latest" so pre-releases can be offered to testers.
2. It strips the `v` from `tag_name` and compares it with `bitchord.version` (numeric, dot by dot;
   drafts are skipped; a `-beta` current version is older than the same release).
3. If a newer release has an asset matching this platform (`Sostenuto-...AppImage` or
   `...-linux-amd64.deb` on Linux), the dialog shows "Update available". On Linux, "Update now"
   opens only the release page (`manualUpdateUrl(update, isLinux)`) and never runs an installer;
   the user upgrades through `.deb`/AUR/AppImage as they installed it. If no asset matches, the
   release page still opens.
4. Network and parse errors are swallowed. No internet means no dialog.
5. URLs are validated by `isTrustedReleaseUrl(url)`:
   `https://github.com/BrentTolentino/Sostenuto/releases` or a path below it, with no `..`, parsed
   with `java.net.URI`. Downloads additionally require `/releases/download/` and a `.exe` suffix
   (the Windows installer path, retained for parity); anything else is rejected with "Not a
   Sostenuto release file". Rejected release pages do not open and are logged as
   `update: release page URL rejected`. Temporary downloads use the `sostenuto-update-` prefix.

What this means for releasing:

- Mark beta releases as pre-release. A release prompts users only once it is published as a normal
  release and is newer than their build.
- The git tag must be `v<version>` (`v0.1.0`). `.github/workflows/desktop-release.yml` validates
  `^v[0-9]+\.[0-9]+\.[0-9]+$` and that the tag matches `nativePackageVersion` from
  `desktopApp/build.gradle.kts`.
- Sostenuto has one release stream: the deb and AppImage are attached to the same release.

## 5. Release notes

Each release notes file lives at `docs/releases/sostenuto-v<ver>.md` (for 0.1.0:
`docs/releases/sostenuto-v0.1.0.md`) and follows the customer-friendly Release Notes Standard in
`docs/RECHORD-STANDARDS.md`: plain listener language (no developer jargon), an explicit
`*Where to find it:*` path using exact on-screen labels for every applicable feature or toggle,
and the GPL-3.0 credit/license footer written manually (the desktop release workflow does not
append it automatically, unlike the Android workflow). Describe Sostenuto's Linux install options
(.deb, AUR `sostenuto`, AppImage) and the honest audio behavior.

## 6. How a release is built and published

1. Bump `desktopVersionCode` (and `sostenutoMajorMinor` when the minor line changes) in
   `desktopApp/build.gradle.kts`; update `packaging/aur/PKGBUILD` `pkgver` (and checksum when the
   tag tarball exists); write `docs/releases/sostenuto-v<ver>.md`; follow the checklist in
   section 7.
2. Commit locally (`chore: release X.Y.Z` or the plan's release commit) and tag `v<version>`
   locally. **The owner** pushes `main` and the tag to `origin`:
   ```bash
   git push origin main
   git tag v0.1.0
   git push origin v0.1.0
   ```
   Never force-push or move a published tag; ship a patch release instead.
3. **The owner** creates and publishes the GitHub release for the tag, titled `Sostenuto 0.1.0`,
   pastes the body from `docs/releases/sostenuto-v<ver>.md`, and ticks "latest".
4. Publishing triggers `.github/workflows/desktop-release.yml` (it can also be started manually
   with `workflow_dispatch` and a tag input). On `ubuntu-22.04` it checks out the tag, sets up
   JDK 21 (Temurin), runs the JVM tests, builds the deb (`:desktopApp:packageDeb`) and the app
   image (`:desktopApp:createDistributable`), wraps the app image into the AppImage with a pinned
   `appimagetool` (SHA-256 verified), and uploads
   `Sostenuto-<ver>-linux-amd64.deb` and `Sostenuto-<ver>-linux-x86_64.AppImage` to the release.
5. Verify the workflow run succeeds and both assets are downloadable, then install them on Mint
   and CachyOS to confirm the CI-built artifacts work (not only local builds).
6. **AUR (owner, on CachyOS):** after the tag exists, download
   `https://github.com/BrentTolentino/Sostenuto/archive/refs/tags/v<ver>.tar.gz`, run
   `updpkgsums` in `packaging/aur/`, regenerate `makepkg --printsrcinfo > .SRCINFO`, validate with
   `makepkg -si` and `namcap PKGBUILD` / `namcap sostenuto-*.pkg.tar.zst`, commit the updated
   `PKGBUILD` + `.SRCINFO` to `main` (a post-release packaging commit; do not move the tag), and
   submit to the AUR at `ssh://aur@aur.archlinux.org/sostenuto.git`. Never run `makepkg` as root.

## 7. Release checklist

Before publishing, confirm each item on the built files, not just in the source:

- [ ] Version is `sostenutoMajorMinor` + `desktopVersionCode` = `nativePackageVersion`; the tag is
      `v<ver>` and matches; the app reports the same version (Settings/About, log, update checker).
- [ ] `./gradlew :desktopApp:test :shared:jvmTest :sharedUi:jvmTest --console=plain -q` is green
      (or remaining failures are documented pre-existing items).
- [ ] `SostenutoBrandTest` and the grep audits pass; `LICENSE` is untouched; `NOTICE` keeps the
      upstream sections and the Sostenuto notices.
- [ ] **Linux Mint:** `.deb` installs with `sudo apt install ./Sostenuto-<ver>-linux-amd64.deb`
      (`libasound2` present; the generated package does not declare it), launches from the menu and
      terminal with system decorations; the system mixer path plays; the direct ALSA path is
      checked when a free `hw:` device exists; the Fidelity panel labels both paths honestly;
      tray/close/restore, second-launch raise, fullscreen, MPRIS (`playerctl`), and XDG folders
      work; `xprop WM_CLASS` is recorded against `StartupWMClass`; uninstalling leaves user data.
- [ ] **CachyOS:** the AppImage is executable and runs (with FUSE or
      `--appimage-extract-and-run`); the AUR `PKGBUILD` has its tarball checksum updated with
      `updpkgsums`, its `.SRCINFO` regenerated, builds with `makepkg -si`, passes `namcap`, and
      launches from `/usr/bin/sostenuto`; Wayland placement/focus behavior is noted; uninstall
      leaves user data.
- [ ] **Both audio paths:** system mixer works out of the box and never claims bit-perfect;
      direct `hw:` falls back honestly with a logged reason when the card is busy (EBUSY).
- [ ] **Update check:** an installed build sees the new release as latest with no false prompt;
      on Linux "Update now" opens the GitHub release page.
- [ ] Release notes at `docs/releases/sostenuto-v<ver>.md` follow the Release Notes Standard.
- [ ] Evidence is recorded in `docs/testing/linux-release-0.1.0.md` (or the matching release file).

## 8. Quick manual test of the check

Run a build with a version forced low against the real latest release:

```bash
./gradlew :desktopApp:run "-Pbitchord.version=0.0.1"
```

The "Update available" dialog should appear and "Update now" should open the Sostenuto release
page. Run it with the current published version and it should not.
