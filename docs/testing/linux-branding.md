# Sostenuto branding and identity verification

Step 3 (`rebrand-identity`) evidence. Local checks ran in the development container
(`[LOCAL]`, headless, no display or audio device); the Mint and CachyOS on-screen checks are
listed under `[HOST]` and remain pending the owner.

## Local checks (`[LOCAL]`)

Base commit: `25bcbf9d`. JDK 21 (user-local Temurin), offline Gradle, constrained container memory
flags as recorded in the port plan's mutation log.

### Branding assets

- `node tools/branding/render-icons.mjs --check` passed:
  - `tray @16px: 144 inked pixels (must exceed 42)`
  - `tray @32px: 644 inked pixels (must exceed 170)`
- Generated PNG dimensions:
  - `desktopApp/src/main/composeResources/drawable/logo.png` — 256×256
  - `desktopApp/src/main/composeResources/drawable/tray_icon.png` — 64×64
  - `desktopApp/src/main/composeResources/drawable/wordmark.png` — 386×144
  - `desktopApp/packaging/icons/AppIcon.png` — 512×512
  - `docs/sostenuto-icon.png` — 256×256
- `AppIcon.ico` carries 16/32/48/256 PNG entries and `AppIcon.icns` carries 11 PNG chunks from
  the same master design.
- The generated logo, tray icon, wordmark and documentation icon were visually inspected.
  The wordmark is a lowercase geometric "sostenuto" logotype in deep emerald `#047857` beside
  the deep indigo `#1B1F3A` tile, sized to the existing 386×144 image box; every UI label still
  spells the app name "Sostenuto".
- Upstream branding files removed: `Banner.png`, `Logo.png`, `ReChordIcon.svg`,
  `desktopApp/packaging/icons/brio-source.png`,
  `desktopApp/packaging/icons/brio-wordmark.webp`, `docs/brio-icon.png`.
- `sharedUi/src/commonMain/composeResources/drawable/ic_logo.xml` now contains the original
  Sostenuto vector mark under the existing `ic_logo` resource name.

### Brand-text and catalogue audit

- `rg -n '\bBrio\b' desktopApp/src/main/kotlin` leaves only upstream-credit/lineage text:
  `DesktopApp.kt` About credits (link to Brio) and comments explaining that bug reports go to
  Sostenuto, not Brio.
- `rg -n '\bBrio\b' desktopApp/src/main/resources sharedUi/src/commonMain/composeResources`
  returns no matches.
- `rg -n 'Dodzminic/Brio' desktopApp/src/main` returns only the intentional Brio credit link
  in the About section.
- All 33 desktop catalogues and 19 sharedUi catalogues parse as well-formed XML. 428 string
  values across 30 keys were updated to Sostenuto; placeholders and XML escapes were verified
  unchanged. `app_name` is `Sostenuto` in every catalogue that defines it.
- `auto_login_subtitle` keeps "ReChord" in `en.xml` and `it.xml` deliberately: it names the
  external Android ReChord phone app used to finish sign-in, not this app. The
  `SostenutoBrandTest` allowlist names that key and its reason, and fails on any other brand
  word in a `<string>` value.
- Internal package/class/JNI/resource identifiers and Gradle properties remain unchanged per
  decision D1. Packaging script renames remain deferred to Step 7 as planned (`appimage.sh`,
  packaging comments).

### Data home, update source and version

- Storage names use Sostenuto only: `DesktopDataHome.FOLDER = "sostenuto"`,
  `PREFS_NODE = "com.sostenuto.desktop"`, `STATS_NODE = "com.sostenuto.desktop.stats"`.
  The log resolves to `$XDG_STATE_HOME/sostenuto/desktop.log` (default
  `~/.local/state/sostenuto/desktop.log`). No migration reads, writes or deletes upstream
  preferences nodes.
- Update checking reads `DesktopIdentity.RELEASES_URL` and trusted downloads are restricted to
  `https://github.com/BrentTolentino/Sostenuto/releases/download/` with normalized paths.
- Visible version fallback and package version are `0.1.0`; the `-Pbitchord.version` override
  property name is unchanged per D1.

### JVM tests

Command (run offline in the container):

```bash
./gradlew :desktopApp:test :shared:jvmTest :sharedUi:jvmTest \
  --console=plain --offline --max-workers=2 \
  -Dorg.gradle.jvmargs="-Xmx2200m -XX:MaxMetaspaceSize=512m -Dfile.encoding=UTF-8" \
  -Pkotlin.compiler.execution.strategy=in-process
```

Result: `BUILD SUCCESSFUL`.

| Module | Tests | Suites | Result |
|--------|------:|-------:|--------|
| `:desktopApp:test` | 421 | 77 | 0 failures, 0 errors, 0 skipped |
| `:shared:jvmTest` | 240 | 40 | 0 failures (up-to-date from green run) |
| `:sharedUi:jvmTest` | 142 | 22 | 0 failures (up-to-date from green run) |

New and updated tests include `SostenutoBrandTest` (3 tests), rewritten `DesktopDataHomeTest`,
updated `DesktopUpdateCheckerTest` (4 tests), `DesktopStringsTest`, and
`DesktopTrayIconTest`. The two pre-existing Step 2 failures are now resolved:
`DesktopUpdateCheckerTest.offersTheNewestBetaWithAnInstaller` uses Linux release assets, and
`DesktopTrayIconTest.theTrayIconIsLegibleAtSixteenPixels` passes after the tray PNG decoder fix
described below.

### Deviations recorded

1. **macOS target formats removed:** Compose Gradle plugin 1.10.3 validates `TargetFormat.Dmg`
   and `TargetFormat.Pkg` against a macOS version rule that requires a major version above 0,
   so it rejects `0.1.0` even when building on Linux. Those two formats were removed from
   `targetFormats`; `Exe`, `Msi`, `Deb` and `Rpm` remain. The plan's `0.1.1` fallback would not
   satisfy the macOS rule because its major is still 0. macOS packaging is not part of 0.1.x.
2. **Tray PNG decoding without Skia:** In the headless container, `renderSvg` swallowed a
   Skiko native-library load failure (missing `libGL`, `libX11`, `libfontconfig`), returning
   null for valid PNGs. Raster PNG tray art now decodes with JDK `ImageIO` and an area-averaging
   premultiplied-alpha filter in `DesktopStatusNotifier.kt`; SVG input still uses Skia for the
   Windows taskbar buttons. Output byte layout for `TrayPixmap` is unchanged.
3. **Other recorded choices:** Windows `upgradeUuid` kept deliberately with an explanatory
   comment so existing Windows installs update in place; installer hardening now uses
   `Software\Sostenuto` / product name `Sostenuto`; the "Buy me a coffee" support link was left
   intact; icon master rendering uses 16× supersampling; and the wordmark uses the lowercase
   geometric logotype noted above.

### Post-audit accent update (2026-12-23)

After the owner validated the app on i3 and requested an emerald logo, the accent changed from
amber `#F2A93B` to deep emerald `#047857` in `tools/branding/render-icons.mjs` and
`docs/branding/sostenuto-icon.svg`. The deep indigo field `#1B1F3A` is unchanged. The wordmark
tile mark and lettering both use the shared accent, and the in-app
`sharedUi/src/commonMain/composeResources/drawable/ic_logo.xml` vector stays white as requested.
`node tools/branding/render-icons.mjs` regenerated all raster assets, `--check` still reports the
same 144/644 tray ink counts, the emerald-on-indigo icon and wordmark were visually inspected,
and `packaging/aur/sostenuto.png` was replaced with the new `AppIcon.png` (sha256
`9739d85053ebb6d80b57559062da8ce359c248bb2bd305304ffcc864067c1380`), with the PKGBUILD,
`.SRCINFO`, and packaging/release testing docs updated to match.

### Post-audit wordmark and centring update (2026-12-24)

The owner kept the current deep-emerald mark and asked for a new wordmark and centring. Changes
in `tools/branding/render-icons.mjs` and its new `fredoka-wordmark.mjs` data module:

- The lowercase "sostenuto" lettering now uses Fredoka SemiBold outlines (SIL OFL 1.1; license
  in `tools/branding/Fredoka-OFL.txt`), in the shared deep emerald `#047857` on the unchanged
  indigo tile. The wordmark canvas is 425×144 with equal 7 px side margins; tile and lettering
  share the vertical centre.
- The S and its dot are shifted +2 px vertically (`MARK_Y_SHIFT`) so the green mark is centred
  on the indigo field in the logo, tray, app icon (PNG/ICO/ICNS), documentation icon and the
  wordmark tile. `docs/branding/sostenuto-icon.svg` was updated to the same geometry.
- `--check` now also verifies centring and reports:
  `centred: wordmark (212, 71.5) on 425x144; logo mark (127, 127.5) on field (127.5, 127.5)`.
  The 144/644 tray ink counts still pass.
- Regenerated `logo.png` (256×256), `tray_icon.png` (64×64), `wordmark.png` (425×144, sha256
  `cfd19f836d14790b0fea70c8a9b44b98bc6b5e5aa53e7384d3d278ba6467bbca`), `AppIcon.png` (512×512,
  sha256 `63eac2c43ad9469792071ac992e41c473ba810211c3fb4d0c365d64a8422ce16`), `AppIcon.ico`,
  `AppIcon.icns`, and `docs/sostenuto-icon.png`. `packaging/aur/sostenuto.png` matches the new
  `AppIcon.png`, and the PKGBUILD, `.SRCINFO`, packaging and release testing docs carry that
  checksum. The desktop launcher checksum is unchanged.
- The sidebar loads `wordmark.png` at 42 dp height, left-aligned with the search bar below it
  (start-aligned, with `SIDEBAR_WORDMARK_INK_INSET` offsetting the 7 px transparent canvas
  margin); Settings, window and tray still use `logo.png`. `:desktopApp:test` passed in the
  container after the asset regeneration and layout changes: 505 tests in 83 suites, 0 failed,
  0 errors, 0 skipped. On-screen Mint/Cinnamon and CachyOS verification of the sidebar wordmark,
  Settings footer icon, tray and launcher icon is pending the owner.

### Not verified in the container

The container has no display session, no sound device, and no CMake/Ninja/g++ toolchain. No
window, tray, MPRIS, audio or native-analyser smoke test ran here. Nothing in this file claims
those observations; they are pending on the host checklist below.

## Host smoke checklist (`[HOST]` — PENDING owner)

Run on both Linux Mint (Cinnamon/X11) and CachyOS (KDE Wayland and X11 if available):

```bash
./gradlew :desktopApp:test :shared:jvmTest :sharedUi:jvmTest --console=plain -q
./gradlew :desktopApp:run
```

Check and record:

- Window title reads "Sostenuto"; the taskbar/window icon is the new mark.
- Tray icon shows the new mark and the tray menu says "Quit Sostenuto".
- Home and Mixes screens show the new vector logo.
- About shows Sostenuto with Brio/ReChord/BitChord credits and links to
  `https://github.com/BrentTolentino/Sostenuto` (issues/releases), not upstream links for
  Sostenuto bugs.
- MPRIS bus is `org.mpris.MediaPlayer2.sostenuto`:
  `playerctl -l` and `playerctl -p sostenuto metadata` (also check `busctl --user list`).
- Mini-player title uses Sostenuto.
- Log appears at `~/.local/state/sostenuto/desktop.log`.
- Preferences use the `com.sostenuto.desktop` node; no upstream
  `com.music.bitchord.desktop` or `com.music.rechord.desktop` node is created, read, migrated
  or deleted.
- Version shown in the app/update dialog is `0.1.0`; no visible "Brio", "ReChord" or
  "BitChord" product text remains (except the allowed external ReChord phone-app sign-in
  subtitle).
- Record any Wayland/X11 differences in tray, window placement or MPRIS, without including
  cookies, tokens or other secrets.

This section is incomplete until the owner fills in both distro results.
