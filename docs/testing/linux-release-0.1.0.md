# Sostenuto 0.1.0 release audit and checklist

Audit date: **2026-12-23**. Branch: `main`. Audit commit: `2e9a9c30` (16 local commits ahead of
`origin/main` before the release-prep documentation commit). Container: Debian 12 x86_64,
headless, 4 GB RAM, no display, D-Bus or audio device; user-local Temurin JDK 21 at
`/cc-home/.local/jdk-21.0.13.1+2` (no system-wide install); Node v22.23.4; no `gh` credentials.
`[LOCAL]` checks ran in this container. `[HOST]` checks (Mint, CachyOS, CI and published
artifacts, AUR) are **PENDING owner**; nothing below claims they were observed.

**Status: no FAIL in the local audit; owner-gated release steps remain.** Release `v0.1.0` is not
tagged or published yet, and the AUR package is not submitted yet. Release notes live at
[docs/releases/sostenuto-v0.1.0.md](../releases/sostenuto-v0.1.0.md). Later progress (the tag,
published release, AUR checksum pin, APT repository deployment, and AUR Phase 1 validation) is
recorded in the
[2026-12-25 addendum](#post-audit-addendum-2026-12-25-v010-release-aur-checksum-apt-repository) and
the [2026-12-26 addendum](#post-audit-addendum-2026-12-26-aur-phase-one-validation-phase-two-backlog)
below; the rows and checklists above remain the original 2026-12-23 audit record.

## Local audit results (`[LOCAL]`)

| Checklist item | Result | Evidence summary |
| --- | --- | --- |
| Git state | PASS | `main` at `2e9a9c30`, 2169 tracked files; working tree clean except intentional untracked `plans/` and `reference/`; `git diff --check 4565d173..HEAD` clean; no `v0.1.0` tag yet |
| Secrets and privacy | PASS | No private-key pattern; assignment scan classified as env names, placeholders, test fixtures and pre-existing upstream public constants; no real secret values in repo/docs; see note below |
| License and credits | PASS | `LICENSE` byte-identical to `4565d173`; `NOTICE` adds only the 34-line Sostenuto section and preserves all base text; README and About credits name Brio, ReChord and BitChord |
| Brand audit | PASS | `SostenutoBrandTest` 3/3; value-only XML audit finds only the allowlisted external phone-app key; brand words in Kotlin/packaging are credits or frozen internal identifiers; no upstream icon assets |
| Internal identifiers (D1) | PASS | Package, JNI/CMake names, Gradle properties, runtime property, resource package, env vars and Discord ID remain; Sostenuto identity constants and endpoints point at Sostenuto |
| Version consistency | PASS | Build version `0.1.0`; AUR `pkgver=0.1.0`; workflow tag check simulates MATCH; built deb/app image report `0.1.0`; update checker/footer fallback `0.1.0` |
| Tests and CI | PASS `[LOCAL]` / PENDING owner CI | Full JVM suite 869/869 (desktop 487, shared 240, sharedUi 142), 0 failures/errors/skipped; `SostenutoBrandTest` 3/3; named tests cover every new pure Linux helper (no coverage plugin configured; no numeric percentage produced) |
| Packaging sanity | PASS `[LOCAL]` | `bash -n` passes for `appimage.sh` and `PKGBUILD`; Linux metadata and pinned AppImageKit checksum verified; local file checksums match PKGBUILD; AUR tarball checksum remains the documented tag-time `TODO` |
| Documentation | PASS | Notes follow Release Notes Standard; relative links resolve (0 broken); no stray placeholders except documented AUR tarball `TODO`; sync log current; update-button label corrected in docs; no template leftovers |
| Host end-to-end checks | PENDING owner | Mint and CachyOS checklists below; no display, D-Bus, audio device, `gh` login or `makepkg` in the container |

### 1. Git audit

- `git branch --show-current` → `main`; `git rev-parse --short HEAD` → `2e9a9c30`;
  `git status -sb` → `main...origin/main [ahead 16]`.
- `git status --porcelain=v1` → only `?? plans/` and `?? reference/` (intentional untracked
  working folders; not committed). No stray tracked or untracked build files.
- `git ls-files | wc -l` → 2169 tracked files. `git diff --check 4565d173..HEAD` → no whitespace
  errors. `git tag -l 'v0.1.0'` → empty (tag is an owner action after this audit).

### 2. Secrets and privacy audit

- `git grep -n -I -E 'BEGIN (RSA|OPENSSH|EC|DSA|PGP) PRIVATE KEY' -- .` → no hits.
- Broad assignment scan `(api[_-]?key|secret|password|token|cookie)\s*[:=]` over tracked files →
  692 hits, all in upstream Android source/tests/workflows (environment-variable reads, variable
  names, `${{ secrets.* }}` placeholders and obsolete upstream test fixtures); no real value
  introduced by Sostenuto.
- Sostenuto-scoped scan (`desktopApp`, `sharedUi`, `packaging`, Sostenuto docs, workflows) → 118
  hits, all classified:
  - Workflow uses ephemeral `GH_TOKEN: ${{ github.token }}`; no plaintext secrets.
  - `SETUP.md` shows placeholder names only (`BITCHORD_LASTFM_API_KEY=<your-key>` and
    `BITCHORD_LASTFM_API_SECRET=<your-secret>`).
  - Gradle reads `LASTFM_API_KEY` / `LASTFM_SECRET` from local properties or environment and
    passes them at build time; no values stored in the repository.
  - Remaining hits are preference/setting names or user-input variables for integrations.
  - Test fixtures use dummy URLs such as `?secret=yes`, `?token=1` and `?token=a`.
- Pre-existing upstream public constants were found in inherited desktop code; they are not
  private credentials, were not introduced by Sostenuto, and their values are not copied into
  this audit or any doc. They are recorded by symbol for awareness:
  - `DesktopPoTokenWebView.kt:354` `GOOGLE_API_KEY` (public upstream web-client key)
  - `DesktopCanvasSources.kt:411` `EMBED_TOKEN` (public upstream web embed token)
  - `DesktopBrowserCookies.kt:225` `FALLBACK_PASSWORD` (legacy Chromium Linux keyring fallback)
- No cookies, tokens, passwords, session data or private keys appear in docs, release notes or
  evidence. No login flows were run in the container.

### 3. License and credits audit

- `git diff --exit-code 4565d173 -- LICENSE` → exit 0 (byte-identical to upstream base).
- `git diff --stat 4565d173 -- NOTICE` → `NOTICE | 34 ++++++++++++++++++++++++++++++++++`
  (34 insertions, 0 deletions). All 132 nonblank lines of `4565d173:NOTICE` are present in order
  in current `NOTICE`; the new "Sostenuto — GNU GPL-3.0 (Fork and Linux Desktop Modifications)"
  and GPL-3.0 §5(a) Modification Notice sections are appended.
- `README.md` Credits section lists Brio, ReChord, BitChord, Mochy Music and Auris with links.
  The About block in `DesktopApp.kt:7185-7226` names Brio, ReChord and BitChord, and links the
  Brio repository. No upstream section was removed or rewritten.

### 4. Brand audit

- Value-only XML audit of all 33 desktop catalogs and 19 sharedUi catalogs found only two hits,
  both the allowlisted `auto_login_subtitle` key naming the real external Android phone app:
  - `desktopApp/src/main/resources/strings/en.xml`: "Open ReChord on your phone to sign in"
  - `desktopApp/src/main/resources/strings/it.xml`: "Apri ReChord sul telefono per accedere"
  `SostenutoBrandTest` enforces this single-key allowlist and asserts `app_name` is `Sostenuto`
  in every catalog (3/3 tests pass).
- `rg -n '\bBrio\b' desktopApp/src/main/kotlin` → 3 hits, all credits/lineage in
  `DesktopApp.kt`: line 7185 comment ("bugs come here, not to Brio"), line 7211 About link text
  "Brio", line 7232 comment ("bug reports go here rather than to Brio").
- Packaging/workflow scan for `bitchord|rechord`:
  - `desktopApp/packaging/appimage.sh:35,46` — comment and `StartupWMClass=com-music-bitchord-desktop-MainKt`
    frozen package class.
  - `desktopApp/packaging/proguard-rules.pro` — `com.music.bitchord` keep rules.
  - `desktopApp/packaging/windows/harden-installer.ps1` — upstream Windows script comments about
    ReChord/BitChord lineage (not used by Linux packaging).
  - `packaging/aur/sostenuto.desktop:10` — `StartupWMClass=com-music-bitchord-desktop-MainKt`.
  - `packaging/aur/PKGBUILD:54-55` — internal `-Pbitchord.version` property and comment.
  No user-visible product name is an upstream brand.
- `rg --files | rg -i 'brio'` → only upstream reference/history docs:
  `docs/brio-design-plan.md`, `docs/brio-karaoke-lyrics-plan.md`, `docs/brio-next-plan.md`,
  `docs/brio-virtual-dac-plan.md`, `docs/releases/brio-v1.22.0.md` and
  `docs/releases/brio-v1.22.1.md`. No Brio icon or packaging image remains. Sostenuto originals
  are `desktopApp/packaging/icons/AppIcon.{icns,ico,png}`,
  `desktopApp/src/main/composeResources/drawable/{logo,tray_icon,wordmark}.png`,
  `sharedUi/src/commonMain/composeResources/drawable/ic_logo.xml`,
  `docs/branding/sostenuto-icon.svg`, `tools/branding/render-icons.mjs`, and
  `packaging/aur/sostenuto.{desktop,png}`.
- Checksums: `packaging/aur/sostenuto.png` matches the PKGBUILD entry
  (`63eac2c43ad9469792071ac992e41c473ba810211c3fb4d0c365d64a8422ce16`), as does
  `desktopApp/packaging/icons/AppIcon.png`; `sostenuto.desktop` matches its PKGBUILD entry
  (`c1ac35f4a5285c8119cfb610be795f9321385e8c6704e8d016811e11bd91809e`).

### 5. Internal identifiers (D1) audit

- `desktopApp/src/main/kotlin/com/music/bitchord/desktop/DesktopIdentity.kt` carries the
  Sostenuto values: `APP_NAME = "Sostenuto"`,
  `REPO_URL = "https://github.com/BrentTolentino/Sostenuto"`,
  `RELEASES_URL = "https://api.github.com/repos/BrentTolentino/Sostenuto/releases?per_page=10"`,
  `MPRIS_BUS_NAME = "org.mpris.MediaPlayer2.sostenuto"`, `DESKTOP_ENTRY = "sostenuto"`,
  `KEYRING_APPLICATION = "sostenuto"` and `UA_PREFIX = "Sostenuto"`.
- Frozen internal identifiers remain intact: package `com.music.bitchord.desktop`;
  `settings.gradle.kts:18 rootProject.name = "BitChord"`; JNI/CMake names
  `bitchord_analysis`, `bitchord_smtc`, `bitchord_desktop_DesktopWindowsMedia_native*`; Gradle
  properties `bitchord.version`, `bitchord.target`; runtime property `-Dbitchord.version`;
  resource package `com.music.bitchord`; environment variables `BITCHORD_LASTFM_*`; Discord
  application ID in unchanged `shared/.../DiscordApplication.kt` (`DiscordApplication.ID`).

### 6. Version consistency audit

- `desktopApp/build.gradle.kts:9-11`: `sostenutoMajorMinor = "0.1"`,
  `desktopVersionCode = 0`, `nativePackageVersion = "$sostenutoMajorMinor.$desktopVersionCode"`
  → `0.1.0`; `:14` uses `-Pbitchord.version` (leading `v` stripped) or else
  `nativePackageVersion`; `:552` passes `-Dbitchord.version=$nativePackageVersion`.
- `DesktopUpdateChecker.currentVersion`, the Settings footer fallback and
  `DesktopAddon.USER_AGENT` default all use `0.1.0` when the runtime property is absent.
- `packaging/aur/PKGBUILD` has `pkgver=0.1.0` and `pkgrel=1`; its source URL is the `v0.1.0`
  tag archive.
- Workflow tag simulation with `TAG=v0.1.0` using the exact lines 52–65 logic from
  `.github/workflows/desktop-release.yml` → `MATCH tag=v0.1.0 version=0.1.0 expected=0.1.0`.
- Step 7 local artifacts inspected: `sostenuto_0.1.0_amd64.deb` (317,433,976 bytes) reports
  `Package: sostenuto`, `Version: 0.1.0`, `Architecture: amd64`,
  `Depends: libc6, libgcc-s1, libstdc++6, xdg-utils`, `Section: AudioVideo;Audio;Player`; the
  app image's `lib/app/*.cfg:155` contains `java-options=-Dbitchord.version=0.1.0`. CI-built
  artifacts still need the owner's post-publish inspection.

### 7. Tests and CI audit

Command run through `gradle-ci-scout` (with user-local JDK 21 and container memory flags):

```bash
export JAVA_HOME=/cc-home/.local/jdk-21.0.13.1+2
export PATH="$JAVA_HOME/bin:$PATH"
./gradlew :desktopApp:test :shared:jvmTest :sharedUi:jvmTest --console=plain --offline \
  --max-workers=2 \
  -Dorg.gradle.jvmargs="-Xmx2200m -XX:MaxMetaspaceSize=512m -Dfile.encoding=UTF-8 -Djava.net.preferIPv4Stack=true" \
  -Pkotlin.compiler.execution.strategy=in-process
```

Result: **BUILD SUCCESSFUL**; test tasks up-to-date (inputs unchanged since the last green run).
Parsed from Gradle test-result XML:

| Suite | Test classes | Tests | Failures | Errors | Skipped |
| --- | --- | --- | --- | --- | --- |
| `:desktopApp:test` | 81 | 487 | 0 | 0 | 0 |
| `:shared:jvmTest` | 40 | 240 | 0 | 0 | 0 |
| `:sharedUi:jvmTest` | 22 | 142 | 0 | 0 | 0 |
| **Total** | **143** | **869** | **0** | **0** | **0** |

`SostenutoBrandTest`: 3 tests, 0 failures/errors.

New pure Linux logic has explicit named tests (0 failures): `DesktopAudioFidelityTest` (27),
`DesktopAudioPipelineTest` (8), `DesktopDataHomeTest` (2), `DesktopLinuxAudioTest` (25),
`DesktopMprisTest` (2), `DesktopTrayIconTest` (1), `DesktopUpdateCheckerTest` (6),
`DesktopXdgDirsTest` (13), `SostenutoBrandTest` (3). No JaCoCo/Kover/coverage plugin is
configured in the build, so no numeric line-coverage percentage exists to report; coverage was
audited by mapping every new pure helper (parsers, device-id validator, PCM clock, converter,
open/handle ladder, fidelity/blockers, XDG parser/resolver, window/tray decisions, update URL
trust, brand catalogues) to its test class above. No untested new pure helper was found.

CI (`desktop-check.yml`) and the release workflow are **PENDING owner**; the container has no
`gh` credentials. Owner check commands:

```bash
gh run list --workflow=desktop-check.yml --limit 5
gh run view <run-id> --exit-status
```

### 8. Packaging sanity audit

- `bash -n desktopApp/packaging/appimage.sh` → exit 0.
- `bash -n packaging/aur/PKGBUILD` → exit 0.
- `desktopApp/build.gradle.kts` Linux metadata: package name `sostenuto`, menu group `Audio`,
  category `AudioVideo;Audio;Player`, maintainer `BrentTolentino@users.noreply.github.com`,
  RPM license `GPL-3.0`, version through `appVersion` / `nativePackageVersion`.
- `.github/workflows/desktop-release.yml` uses the pinned AppImageKit release 12 URL
  `https://github.com/AppImage/AppImageKit/releases/download/12/appimagetool-x86_64.AppImage`
  with SHA-256 `d918b4df547b388ef253f3c9e7f6529ca81a885395c31f619d9aaf7030499a13`; the
  workflow version check matches `0.1.0` (simulated above) and uploads
  `Sostenuto-0.1.0-linux-amd64.deb` and `Sostenuto-0.1.0-linux-x86_64.AppImage`.
- PKGBUILD local file checksums match (see brand audit section). The tarball checksum is the
  documented `TODO` until the `v0.1.0` tag exists; the owner fills it with `updpkgsums` and
  regenerates `.SRCINFO` after tagging (see owner actions).
- Step 7 local builds passed in-container with user-local `objcopy`/`fakeroot`; the real
  `appimagetool` wrapper build and host `namcap` are `[HOST]` checks below.

### 9. Documentation audit

- `docs/releases/sostenuto-v0.1.0.md` follows the Release Notes Standard in
  `docs/RECHORD-STANDARDS.md`: plain listener language, short intro, `## What's New` with
  `*Where to find it:*` paths using exact on-screen labels, `## Improvements & Fixes`,
  `## Install`, `## Known limits`, and an explicit GPL-3.0/credits footer written manually
  because the Linux desktop release workflow does not append one.
- Relative Markdown link check over all tracked Markdown files: **PASS, 0 broken** after creating
  this audit file and the release notes (the previously pending `AGENTS.md` link to this file
  now resolves).
- Placeholder scan (`TODO|FIXME|TBD|PLACEHOLDER`) over Sostenuto docs/packaging/workflows finds
  only the documented AUR source-tarball checksum placeholder (`TODO`) that the owner replaces
  after `v0.1.0` is tagged; no other unresolved placeholders.
- `docs/UPSTREAM-SYNC-POLICY.md` sync log is current: first row dated 2026-12-16, base
  `4565d173` (Brio v1.22.3 + upstream handoff commits), upstream head `a772c76d`
  (`Brio 1.22.10`, tags through `v1.22.10`), 28 commits ahead, 181 files changed, +14,259/−799,
  inspected read-only 2026-12-23, items taken: none. No merge or cherry-pick was performed.
- During the audit, docs that said "Update now" for Linux were corrected: the Linux dialog's
  confirm button is **Download** (`DesktopUpdateDialog.kt:48-49,131`; `canInstall` is Windows-only)
  and still calls `manualUpdateUrl(update, isLinux)` to open the release page.
  `DESKTOP.md`, `docs/DESKTOP_RELEASES.md`, `CODING-STANDARDS.md` and
  `docs/testing/linux-packaging.md` now say **Download**; release notes and this audit use the
  exact label. No code changed.
- No "Bahay"/"Bills" template references remain in Sostenuto docs.

## Host end-to-end verification (`[HOST]` — PENDING owner)

None of the following was possible in the container (no display, D-Bus, audio device, package
manager or `gh` login). Record exact output, dates, distro/session and results in this file as
each item is done. Use a throwaway test folder/file for playback and never write into the
owner's real music library; restore each changed setting individually afterwards.

### Linux Mint (Cinnamon X11)

- [ ] Install the CI-built `.deb` (`Sostenuto-0.1.0-linux-amd64.deb`, preferred over a local
      build): `sudo apt install ./Sostenuto-0.1.0-linux-amd64.deb`. Confirm `libasound2` is
      present (normally installed). Record `dpkg-deb -I` / `-c` output, menu entry, icon and
      launch with `sostenuto`.
- [ ] Window opens with system title bar and icon; title shows Sostenuto; record `xprop WM_CLASS`
      and compare with `StartupWMClass=com-music-bitchord-desktop-MainKt` (the generated deb entry
      has no `StartupWMClass`; AppImage/AUR entries do).
- [ ] With a test local audio file playing: **System default** uses the desktop sound mixer and
      the Fidelity panel says **BIT-PERFECT No** (system mixer is never bit-perfect). Check the
      output labels in **Settings → Audio output → Output device** and
      **Fidelity & audio pipeline**.
- [ ] If a free `hw:` device exists: select it, confirm playback and exact `hw_params` readback
      (format/rate); **BIT-PERFECT Yes** only when direct exact transport, no DSP, volume 100%
      and a known format. If PipeWire/PulseAudio holds the card, confirm logged EBUSY and honest
      fallback to the system mixer.
- [ ] Deductions: set volume below 100% and confirm the blocker "Application volume is not at
      100%"; enable the equalizer and confirm the blocker/deduction; restore each setting
      individually afterwards.
- [ ] Tray and close behavior: enable **Settings → Miscellaneous → Tray icon**, check tray
      playback controls / **Open Sostenuto** / **Settings** / **Quit Sostenuto**; test **Mini
      player** and **Mini player look** (**Glass**, **Card**, **Vinyl**); test **When you close
      the window** (**Ask**, **Keep playing**, **Quit**) and the "Keep the music playing?" prompt.
      Without a tray watcher/session, confirm close minimizes (or exits on Quit) and Ctrl+Q
      quits, never hides unreachably.
- [ ] A second launch raises the existing window; **F11** enters/exits full screen; media keys /
      desktop media controls work (`playerctl metadata`, `playerctl play-pause`, skip); press
      **?** to check **Keyboard shortcuts**.
- [ ] Local folders: point **Settings → Local Music → Local music folder** at a test folder;
      confirm default/custom Music and Downloads folders are read and downloads go to
      `<music folder>/Sostenuto`; existing files are untouched.
- [ ] Update check after the release is published: launch installed 0.1.0 → no false update
      prompt. With a newer release (or `./gradlew :desktopApp:run "-Pbitchord.version=0.0.1"`
      only if a real newer release exists), the **Update available** dialog appears and
      **Download** opens `https://github.com/BrentTolentino/Sostenuto/releases` in the browser;
      no installer is downloaded or run on Linux. Live test with a temporary newer release only
      if the owner approves it; otherwise record unit-test evidence and mark live check pending
      the next release.
- [ ] `sudo apt remove sostenuto`; confirm user data remains under
      `~/.java/.userPrefs/com/sostenuto/desktop`, `~/.local/state/sostenuto`,
      `~/.cache/sostenuto` and `~/Music/Sostenuto`.

### CachyOS (KDE Wayland)

- [ ] Download the CI-built or locally built
      `Sostenuto-0.1.0-linux-x86_64.AppImage`; `chmod +x` and run it. If FUSE is unavailable run
      `./Sostenuto-0.1.0-linux-x86_64.AppImage --appimage-extract-and-run`. Record whether FUSE
      or extract-and-run was needed.
- [ ] Repeat the functional checklist above on KDE Wayland: window/title/icon, system mixer
      playback and honest labels, direct `hw:` device (`hw_params` readback) or EBUSY fallback
      when PipeWire holds the card, volume/EQ deductions, output/fidelity labels, tray and close
      behavior, second-launch raise, full-screen, media controls, shortcuts, local folders and
      download destination. Note Wayland placement/focus behavior (best-effort).
- [ ] Update check: installed 0.1.0 sees no false update; newer release shows **Update
      available** and **Download** opens the Sostenuto release page.
- [ ] After the `v0.1.0` tag exists, from `packaging/aur/` as a normal user run `updpkgsums`,
      `makepkg --printsrcinfo > .SRCINFO`, `makepkg -si` (never as root), `namcap PKGBUILD` and
      `namcap sostenuto-0.1.0-1-x86_64.pkg.tar.zst`. Back up the original `TODO` checksum first
      if needed. Confirm installed files (`/opt/sostenuto`, `/usr/bin/sostenuto`,
      `/usr/share/applications/sostenuto.desktop`,
      `/usr/share/icons/hicolor/512x512/apps/sostenuto.png`,
      `/usr/share/licenses/sostenuto/{LICENSE,NOTICE}`), launch `sostenuto` from menu and
      `/usr/bin/sostenuto`, repeat the smoke checks, then `sudo pacman -Rns sostenuto` and
      confirm user data remains.
- [ ] Commit the updated `packaging/aur/PKGBUILD` and `packaging/aur/.SRCINFO` to `main` (a
      post-release packaging commit; **do not move the tag**) and push `main`.

## Owner release actions (owner only)

The assistant has not pushed, tagged or published anything and cannot do so (no credentials).
Ordered steps:

1. **Confirm clean `main` and push all local commits** (the earlier local commits plus this
   release-prep commit):
   ```bash
   git status --short
   git push origin main
   ```
2. **Create and push tag `v0.1.0`** after the audit and push:
   ```bash
   git tag v0.1.0 && git push origin v0.1.0
   ```
   An annotated tag is optional. Never force-push or rewrite a pushed tag.
3. **Publish the GitHub release** for tag `v0.1.0`, title **Sostenuto 0.1.0**, body from
   [docs/releases/sostenuto-v0.1.0.md](../releases/sostenuto-v0.1.0.md), and tick **latest**.
   Publishing triggers `.github/workflows/desktop-release.yml`. Verify the run succeeds and the
   release has both assets:
   `Sostenuto-0.1.0-linux-amd64.deb` and `Sostenuto-0.1.0-linux-x86_64.AppImage`. Record the run
   URL and asset sizes in this file.
   ```bash
   gh run list --workflow=desktop-release.yml --limit 5
   gh run view <run-id> --exit-status
   gh release view v0.1.0
   ```
   If the workflow fails because of CI infrastructure, re-run it. If the tagged source has a
   defect, do **not** move the tag: fix on `main` in a new commit and ship a patch release
   `0.1.1` (`desktopVersionCode = 1` in `desktopApp/build.gradle.kts`, plus updated notes and
   AUR `pkgver`).
4. **Install and verify the CI artifacts** on Mint and CachyOS using the host checklists above
   (not just local builds). Record results here.
5. **Verify the update flow from an installed 0.1.0 build:** no false prompt while 0.1.0 is
   latest. When a newer release exists (or with a temporary newer test release only if the owner
   approves it), **Update available** → **Download** opens
   `https://github.com/BrentTolentino/Sostenuto/releases` in the browser. Unit tests cover the
   choice and URL trust while no newer release exists (`DesktopUpdateCheckerTest` 6/6).
6. **AUR (CachyOS owner):** after the tag exists, run as a normal user in `packaging/aur/`:
   ```bash
   updpkgsums                              # downloads the tag tarball; replaces the TODO sha256
   makepkg --printsrcinfo > .SRCINFO       # regenerate the SRCINFO stub
   makepkg -si                             # never run makepkg as root
   namcap PKGBUILD
   namcap sostenuto-0.1.0-1-x86_64.pkg.tar.zst
   ```
   Verify install, launch, and uninstall as above. Then commit and push the updated packaging
   files to `main` without moving the tag:
   ```bash
   git add packaging/aur/PKGBUILD packaging/aur/.SRCINFO
   git commit -m "build: pin AUR checksums and generate SRCINFO for 0.1.0"
   git push origin main
   ```
   Submit to the AUR (first push to an empty repository):
   ```bash
   git clone ssh://aur@aur.archlinux.org/sostenuto.git /tmp/aur-sostenuto
   cp packaging/aur/PKGBUILD packaging/aur/.SRCINFO \
      packaging/aur/sostenuto.desktop packaging/aur/sostenuto.png /tmp/aur-sostenuto/
   cd /tmp/aur-sostenuto
   git add PKGBUILD .SRCINFO sostenuto.desktop sostenuto.png
   git commit -m "sostenuto 0.1.0-1"
   git push
   ```
   Finally verify a fresh public clone installs on CachyOS:
   ```bash
   git clone https://aur.archlinux.org/sostenuto.git /tmp/aur-sostenuto-check
   cd /tmp/aur-sostenuto-check && makepkg -si   # as a normal user
   ```
   Record AUR submission/verification output and `namcap` results here.
7. **Update this audit file and `docs/HANDOFF.md`** with the pushed tag/release/AUR links and
   any owner host results, commit locally, and push `main` again if a post-release docs commit
   is made.

## Post-audit addendum (2026-12-23): emerald logo accent

After the audit and a live validation on i3, the owner asked for an emerald green logo for now,
choosing option A (S/dot accent only), shade `#047857`, with the in-app `ic_logo.xml` vector
staying white.

- `tools/branding/render-icons.mjs` `COLORS.mark` changed from amber `[0xf2, 0xa9, 0x3b]`
  (`#F2A93B`) to deep emerald `[0x04, 0x78, 0x57]` (`#047857`); the deep indigo field
  `#1B1F3A` is unchanged, and `docs/branding/sostenuto-icon.svg` was updated to match. The
  wordmark uses `COLORS.mark` for both the tile S/dot and its lettering, so both are emerald.
- Regenerated `desktopApp/src/main/composeResources/drawable/{logo,tray_icon,wordmark}.png`,
  `desktopApp/packaging/icons/AppIcon.{png,ico,icns}`, and `docs/sostenuto-icon.png`; copied the
  new `AppIcon.png` to `packaging/aur/sostenuto.png`.
- `node tools/branding/render-icons.mjs --check` passed with unchanged tray ink counts
  (`144`/`644`); the logo, tray icon, wordmark and documentation icon were visually inspected.
  `sharedUi/src/commonMain/composeResources/drawable/ic_logo.xml` remains white and unchanged.
- Updated the `sostenuto.png` sha256 to
  `9739d85053ebb6d80b57559062da8ce359c248bb2bd305304ffcc864067c1380` in `packaging/aur/PKGBUILD`,
  `packaging/aur/.SRCINFO`, `docs/testing/linux-packaging.md` and this file; both PKGBUILD
  checksums now match their files (`sostenuto.desktop` unchanged at
  `c1ac35f4a5285c8119cfb610be795f9321385e8c6704e8d016811e11bd91809e`).
- `docs/testing/linux-branding.md` records the recolor; all 127 relative Markdown links
  still resolve.
- Full JVM suite after the recolor: `BUILD SUCCESSFUL` — `:desktopApp:test` 487/487 executed
  (0 failures/errors, 81 classes), `:shared:jvmTest` 240 and `:sharedUi:jvmTest` 142 up-to-date
  from green cached runs (869/869 total, 0 failures).

## Rollback and known limits during release

- Before the owner pushes the tag/release: fix on `main` and repeat the audit; do not tag until
  no FAIL remains.
- After the owner pushes a tag/release: never rewrite or delete a pushed tag/release; ship a
  patch release `0.1.1` (`desktopVersionCode = 1`) for a critical bug.
- Known 0.1.0 limitations (also in release notes): system mixer is never bit-perfect; a
  PipeWire-held `hw:` device returns EBUSY and falls back to the system mixer honestly; no
  native PipeWire client; Wayland placement/focus is best-effort; desktop notifications are a
  no-op; without a tray watcher there is no tray icon and close minimizes; x86_64 only; AUR
  submission follows the GitHub release.

## Post-audit addendum (2026-12-25): v0.1.0 release, AUR checksum, APT repository

- **Release:** tag `v0.1.0` was created at `74d2dbc3` and GitHub release **Sostenuto 0.1.0** was
  published; Desktop release (Linux) run `51734117877` succeeded with
  `Sostenuto-0.1.0-linux-amd64.deb` (321,849,196 bytes) and
  `Sostenuto-0.1.0-linux-x86_64.AppImage` (346,464,232 bytes). The owner installed the `.deb` on
  Mint. `dpkg-deb --field` on the released `.deb` shows `Depends` including `libasound2`,
  `xdg-utils`, and the desktop libraries (the earlier four-package `Depends` row came from the
  local container build, not the release asset). The owner-side source runs on Mint and CachyOS
  were reported working; remaining host checks (AUR build/`namcap`/submission, live update prompt
  for a newer release, `xprop WM_CLASS`) are still pending the owner.
- **AUR:** the `v0.1.0` tag tarball SHA-256
  `fd635ea34a0f5873fd748d69d212a1329ac291ec46c689c489051581c34b9afa` is pinned in
  `packaging/aur/PKGBUILD` and `.SRCINFO`; `sostenuto.desktop`
  `c1ac35f4a5285c8119cfb610be795f9321385e8c6704e8d016811e11bd91809e` and `sostenuto.png`
  `63eac2c43ad9469792071ac992e41c473ba810211c3fb4d0c365d64a8422ce16` match the committed
  files. (The `9739d850...` png checksum in the 2026-12-23 emerald addendum is stale; the current
  committed `sostenuto.png` matches `PKGBUILD`/`.SRCINFO` at `63eac2c4...`.) The owner still
  validates with `makepkg -si`/`namcap` and submits to the AUR.
- **APT repository:** added `packaging/apt/publish-repo.sh` and
  `.github/workflows/desktop-apt-repo.yml`; owner setup and Mint client commands are in
  [APT_REPO.md](../APT_REPO.md). Local `[LOCAL]` tests with Debian 12 `gpg` 2.2.40 and `apt`
  2.6.2 against the real 0.1.0 deb: no-passphrase key, passphrase-protected key, multi-key
  selection via `APT_GPG_KEY_ID`, wrong/missing passphrase, version mismatch, non-empty site dir,
  and missing secret all behaved as expected; `apt-get update`, `apt-cache policy` (Candidate
  `0.1.0`), and `apt-get download --print-uris` resolved the pool deb.
- **APT deployment and Mint client (owner, 2026-12-25):** signing secret and Pages Source
  "GitHub Actions" configured; manual dispatch for `tag=v0.1.0` created run `51752146168` and
  published `InRelease`, `Release.gpg`, `Packages(.gz)`, the pool `.deb`, `repo-version.txt`, and
  `sostenuto-archive-keyring.gpg` (public fingerprint
  `4EBE24324EEECC84D9514900C3F0B1370D1798A3`, expires 2028-12-24). On Mint, `apt update`
  accepted the signed Sostenuto `InRelease`; `sudo apt install sostenuto` reported `sostenuto is
  already the newest version (0.1.0)` and `apt-cache policy sostenuto` showed `Installed: 0.1.0`,
  `Candidate: 0.1.0`, and `500 https://brenttolentino.github.io/Sostenuto stable/main amd64
  Packages`. The only Sostenuto notice was the harmless i386 skip on an i386-enabled system;
  `docs/APT_REPO.md` now sets `arch=amd64` in the source line. The `repository.spotify.com`
  `NO_PUBKEY` warning was unrelated/pre-existing. The first live upgrade through apt/Mint Update
  Manager remains pending the next release.

## Post-audit addendum (2026-12-26): AUR phase-one validation, phase-two backlog

- **AUR Phase 1 (owner, CachyOS, 2026-12-26):** ran as a normal user in `packaging/aur/`.
  `updpkgsums` recomputed the tarball checksum identically
  (`fd635ea34a0f5873fd748d69d212a1329ac291ec46c689c489051581c34b9afa`), `.SRCINFO` had no diff,
  and only `PKGBUILD` array formatting changed from `updpkgsums`. `makepkg -si` built and
  installed `sostenuto 0.1.0-1` (468.22 MiB installed). `namcap PKGBUILD` was clean; the
  `namcap sostenuto-0.1.0-1-x86_64.pkg.tar.zst` output (2 errors, warnings) was reviewed as
  expected for the self-contained jpackage app under `/opt` with its bundled Java runtime, and no
  `PKGBUILD` change was needed: accepted `/opt` ELF path, `java-runtime` false positive (bundled
  JRE), unstripped `!strip` runtime, empty `lib/app/resources`, bundled `libjvm.so`,
  runtime-loaded X11/GTK/GL dependencies, and implicitly satisfied libraries. The launch check
  from the application menu and terminal passed. Full detail is in
  [linux-packaging.md](linux-packaging.md).
- **AUR Phase 2 (submission) is on the backlog:** new AUR account registration is temporarily
  closed (HTTP 503, 2026-12-26: "New account registration is temporarily closed", paused while
  they deal with a wave of automated account creation; updates on aur-general and the Arch news
  feed; no manual queue). There is no AUR account yet. The owner monitors for reopening; then
  register, add the SSH public key, push `PKGBUILD`, `.SRCINFO`, `sostenuto.desktop`, and
  `sostenuto.png` to `ssh://aur@aur.archlinux.org/sostenuto.git`, and record the push output
  here.

*Part of the Sostenuto docs: see the [Documentation Map](../../AGENTS.md#documentation-map).*
