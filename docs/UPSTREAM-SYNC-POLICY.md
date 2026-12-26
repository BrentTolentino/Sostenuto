# Sostenuto Upstream Sync Policy (Brio)

Sostenuto is an independent GPL-3.0 Linux desktop fork of **Brio**
([`Dodzminic/Brio`](https://github.com/Dodzminic/Brio)), the Windows desktop port of ReChord, which
itself forked BitChord. Brio's maintainer Dominic (@Dodzminic) gave permission to fork and to keep
following Brio's desktop fixes and features. This document is the canonical procedure for syncing
upstream Brio work into Sostenuto without losing Sostenuto's identity, Linux behavior, or data
boundaries.

Read it before assessing, planning, or porting any upstream Brio change. Related docs:
[DESKTOP.md](../DESKTOP.md), [CODING-STANDARDS.md](../CODING-STANDARDS.md), and
[DESKTOP_RELEASES.md](DESKTOP_RELEASES.md).

## Purpose and scope

- Track upstream Brio for general desktop fixes and features (playback, lyrics, AutoMix, UI
  polish, network robustness) while keeping Sostenuto's Linux desktop identity and behavior.
- Sostenuto is a fork, not a mirror: upstream is a source of changes to evaluate, not a branch to
  overwrite.
- `origin` is `https://github.com/BrentTolentino/Sostenuto`; `upstream` is
  `https://github.com/Dodzminic/Brio.git` and is **read-only**. **Never push to `upstream`**;
  never force-push.
- The owner decides whether any Sostenuto fix is offered back to Brio (for example as an issue or
  pull request from the owner's account). Assistants do not open upstream issues or PRs.

## Remote setup

```bash
git remote -v
# origin   https://github.com/BrentTolentino/Sostenuto (fetch/push)
# upstream https://github.com/Dodzminic/Brio.git (fetch/push)
# If upstream is missing:
git remote add upstream https://github.com/Dodzminic/Brio.git
git remote set-url --push upstream DISABLED   # optional safety: block accidental pushes
```

Use `git fetch upstream --tags` only; never push upstream.

## Cadence

- Check upstream **before every Sostenuto release** (before tagging, so release notes and the
  sync log are current).
- Check upstream **monthly**, or when the owner reports a Brio update.
- Record the check date, upstream head, and result in the [sync log](#sync-log) even when nothing
  is taken. "Checked, nothing relevant" is a valid entry.

## Procedure

1. Fetch read-only and review the range since the last synced base:

   ```bash
   git fetch upstream --tags
   git log --oneline <last-synced>..upstream/main
   git tag --sort=-v:refname -l 'v*' | head
   ```

   `<last-synced>` is the base recorded in the latest sync-log row (currently `4565d173`).

2. Review the commits and their diffs (`git show --stat <sha>`,
   `git diff <last-synced>..upstream/main --stat`). List every candidate commit and the files it
   touches.

3. Check every touched file against the
   [protected-file map](#protected-file-map-protected--do-not-overwrite). If a commit touches a
   protected file, either skip it or port only its non-protected parts by hand; never resolve a
   conflict by replacing Sostenuto's version with upstream's.

4. Take changes **one commit at a time** (`git cherry-pick -x <sha>` for clean commits; manual
   porting with the upstream SHA noted in the commit message when files have diverged). A release
   tag may be fast-forwarded/merged only with explicit owner approval, and still only after every
   protected-file conflict is resolved by hand.

5. Resolve conflicts using the conflict rules below. Preserve Sostenuto branding and all Linux
   backend, window, and packaging behavior.

6. Run the post-sync verification below. If upstream changed a contract the Linux backend relies
   on (sink API, pipeline fields, update-checker shape), update the Linux side in the same commit
   and add or update tests.

7. Update the sync log with the date, new synced head (or "none taken"), and a short summary.
   Commit locally; the owner pushes.

8. Never merge upstream branches wholesale and never copy an upstream release branch over `main`.

## Protected-file map (PROTECTED — do not overwrite)

These paths carry Sostenuto identity, Linux behavior, packaging, or legal notices. Upstream
changes to them must be reviewed hunk by hunk and re-applied on top of Sostenuto, not overwritten.

**License, credits, docs:**

- `LICENSE` — must stay byte-identical to base `4565d173`
  (`git diff --exit-code 4565d173 -- LICENSE` must stay empty).
- `NOTICE` — keep all upstream sections plus the Sostenuto notices.
- `README.md`, `AGENTS.md`, `CODING-STANDARDS.md`, `SETUP.md`, `DESKTOP.md`,
  `docs/HANDOFF.md`, `docs/DESKTOP_RELEASES.md`, `docs/UPSTREAM-SYNC-POLICY.md`,
  `docs/releases/sostenuto-*`, `docs/testing/linux-*` — Sostenuto documentation takes precedence;
  upstream doc changes are only a source of facts to reconcile manually.

**Branding, identity, assets:**

- `desktopApp/src/main/kotlin/com/music/bitchord/desktop/DesktopIdentity.kt`
- All 33 desktop string catalogs under `desktopApp/src/main/resources/strings/` and all 19
  sharedUi string catalogs under `sharedUi/src/commonMain/composeResources/values*/strings.xml`
  (brand values stay Sostenuto; upstream may add keys, which must be re-branded before commit).
- `sharedUi/src/commonMain/composeResources/drawable/ic_logo.xml`
- `desktopApp/src/main/composeResources/drawable/{logo,tray_icon,wordmark}.png`
- `desktopApp/packaging/icons/AppIcon.*`, `docs/sostenuto-icon.png`, `tools/branding/**`
- `desktopApp/src/test/kotlin/com/music/bitchord/desktop/SostenutoBrandTest.kt`

**Linux behavior:**

- `desktopApp/src/main/kotlin/com/music/bitchord/desktop/`: `DesktopLinuxAudio.kt`,
  `DesktopPcmConverter.kt`, `DesktopAudioSink.kt`, `DesktopAudioDevices.kt`,
  `DesktopLinuxAudioWatcher.kt`, `DesktopAudioPipeline.kt`, `DesktopAudioFidelity.kt`,
  `DesktopAudioPipelineUi.kt` (Linux wording), `DesktopAudioEngine.kt` (pipeline wiring only),
  `DesktopDataHome.kt`, `DesktopMpris.kt`, `DesktopStatusNotifier.kt`, `DesktopAwtTray.kt`,
  `DesktopWindowVisibility.kt`, `DesktopXdgDirs.kt`, and tray/window/XDG files (`Main.kt`,
  `DesktopApp.kt` where Linux behavior lives).

**Packaging, build, CI:**

- `desktopApp/build.gradle.kts` metadata, version, and packaging blocks (`sostenutoMajorMinor`,
  `desktopVersionCode`, `nativeDistributions`, `linux { ... }`)
- `desktopApp/packaging/**`, `packaging/**`
- `.github/workflows/desktop-check.yml`, `.github/workflows/desktop-release.yml`
- `settings.gradle.kts` — keep `rootProject.name` frozen per D1 (internal identifiers stay).

**Files that may usually be taken mostly cleanly** (still review and test):

- `shared/**`, `sharedUi` non-brand UI and logic (no brand literals; keys and placeholders keep
  working)
- `DesktopAudioEngine.kt` playback logic (excluding pipeline wiring), `DesktopDecodeAhead.kt`,
  `DesktopSourceRegistry.kt`, `DesktopAddon.kt` logic (except user-agent/brand literals),
  `DesktopUpdateChecker.kt` parsing logic (keep the Sostenuto repo URL and trust scope), UI
  styles, lyrics, AutoMix, and network robustness.

## Conflict rules

- Re-apply Sostenuto brand values to any upstream string/catalog changes; keys and placeholders
  follow the string rules in [CODING-STANDARDS.md](../CODING-STANDARDS.md).
- Never re-introduce Brio/ReChord/BitChord data homes, preference namespaces, or legacy
  migration; Sostenuto uses `com.sostenuto.desktop` / `sostenuto` only.
- Never replace Linux audio, window, or XDG code with Windows-only assumptions (WASAPI, `.exe`
  installers, Windows paths or wording). Platform gates must keep Linux labels honest.
- Keep internal identifiers frozen: package `com.music.bitchord.desktop`, JNI/CMake names,
  Gradle properties (`bitchord.*`), runtime property `-Dbitchord.version`, environment variables
  `BITCHORD_LASTFM_*`, resource package `com.music.bitchord`, and the root project name. Visible
  product names are Sostenuto.
- If upstream changes a contract Sostenuto's Linux backend relies on (sink API, pipeline fields,
  preferences), adapt both sides and add or update tests in the same commit.
- Never overwrite Sostenuto's `LICENSE` or `NOTICE`; reconcile credits manually if upstream adds
  a third-party notice.

## Post-sync verification

Run from the repository root after every sync (even a single cherry-pick):

```bash
git diff --check
rg -n '\bBrio\b' desktopApp/src/main/kotlin                                      # credits only
rg -n '\bBrio\b' desktopApp/src/main/resources sharedUi/src/commonMain/composeResources  # must be empty
./gradlew :desktopApp:test --tests "com.music.bitchord.desktop.SostenutoBrandTest" --console=plain -q
./gradlew :desktopApp:test :shared:jvmTest :sharedUi:jvmTest --console=plain -q
git diff <last-synced>..HEAD -- LICENSE                                         # must be empty
git diff --exit-code 4565d173 -- LICENSE                                        # invariant: byte-identical
git diff --name-only                                                            # only intended files
```

Manual smoke on a real desktop (Mint Cinnamon X11 and CachyOS KDE Wayland) before the release that
includes the sync: window decorations and title, tray/close/restore, system mixer playback, direct
ALSA `hw:` playback (or the honest EBUSY fallback to the system mixer), Fidelity panel honesty,
MPRIS (`playerctl`), menu entry/icon, and XDG folders. Record results in the relevant
`docs/testing/linux-*.md` file.

## Sync log

| Date checked | Last synced base | Upstream head checked | Items taken | Owner informed / notes |
| --- | --- | --- | --- | --- |
| 2026-12-16 | `4565d173` (Brio v1.22.3 + upstream handoff commits) | `a772c76d` (`Brio 1.22.10`; tags through `v1.22.10`; 28 commits ahead; 181 files changed, +14,259/−799; inspected read-only 2026-12-23) | None | Pending report — initial policy; no merge or cherry-pick performed. Upstream commits touch many Sostenuto-modified files (desktop audio/window/update/packaging/docs and sharedUi strings); each must be evaluated against the protected-file map before any future sync. |
| 2026-12-26 | `4565d173` (Brio v1.22.3 + upstream handoff commits) | `a5efe7c5` (`Brio 1.22.24`; tags through `v1.22.24`; 106 commits ahead; 1,108 files changed, +69,916/−3,738; inspected read-only) | None | Pre-0.2.0 release check; no merge or cherry-pick performed. Upstream adds large areas (Brio Connect, equalizer faces, Signature styles, metadata/resolve, smart downloads) that touch Sostenuto-modified files; evaluate each against the protected-file map before any future sync. |

> Part of the Sostenuto docs: see the [Documentation Map](../AGENTS.md#documentation-map).
