# Sostenuto Coding Standards

Purpose:
- Define the baseline rules contributors follow when changing Sostenuto.
- Give human developers and code-generating agents a shared source of truth.
- Protect audio honesty, user data boundaries, secrets, and GPL-3.0 credit obligations.

Scope:
- Applies to `desktopApp/`, `sharedUi/`, `shared/`, `packaging/`, `tools/`, `docs/`,
  `.github/workflows/`, Gradle build files, and related configuration.
- Applies to pull requests, direct coding sessions, and AI-assisted code generation.
- The Android-only modules (`app/`, `tv/`, `wearos/`, `backend/`, `web/`, `native/`) are
  upstream background; their standards remain `docs/RECHORD-STANDARDS.md`.

Status:
- This is the active baseline for the repository.
- These standards are intentionally practical, not idealized.

## 1. Core Principles

1. Build for correctness before cleverness — especially in the audio path and in saved state.
2. Prefer simple, explicit code over abstraction that hides behavior.
3. Keep changes small and reviewable; do not mix bug fixes, refactors, and features unless they
   are directly related.
4. Honesty over polish: never claim bit-perfect, lossless, or exact-format output unless the
   running path verifies it (Section 4).
5. Every failure path recovers or falls back safely; when unsure, take the safe default, and
   never silently lose saved data or quality.
6. Fix root causes directly; no band-aid workarounds or symptom suppression.
7. Code should be easy for another contributor to debug without asking the original author.
8. GPL-3.0 and upstream credit obligations are part of correctness, not paperwork.

## 2. Architecture Rules

1. Respect module boundaries:
   - `:shared` — shared KMP domain/network code. **Do not modify for Sostenuto-only features**;
     shared fixes belong to upstream-sync work only.
   - `:sharedUi` — Compose Multiplatform UI shared with Android. Sostenuto changes there are
     limited to visible brand assets and strings (keys and placeholders unchanged).
   - `:desktopApp` — the Linux desktop layer: entry point (`Main.kt`), window/tray/MPRIS, audio
     sink and backends, persistence, updater, packaging.
2. Keep business logic out of composables. Prefer small composables and state holders; do not add
   new locals, parameters, or `collectAsStateWithLifecycle()` calls inside giant composables.
3. Keep platform and hardware code behind interfaces. `DesktopAudioSink` abstracts playback; the
   system mixer and the direct ALSA backend share the same sink contract and fall back cleanly.
4. Keep pure decisions pure and testable: `decideClose`, `parseUserDirs`, `/proc/asound` parsers,
   the PCM converter, and the fidelity rules must not touch AWT, D-Bus, Skia, or ALSA in tests.
5. Centralize identity constants in `DesktopIdentity.kt` (app name, repo URL, releases URL, MPRIS
   bus name, desktop entry, keyring application, user-agent prefix). Do not scatter literals.
6. Validate every external boundary: ALSA device ids
   (`^hw:CARD=[A-Za-z0-9_]+,DEV=\d+$`), XDG directories (absolute, no `..`), preference keys, and
   downloaded URLs.
7. Native boundary safety: JNA `libasound` handles are guarded by one lock and always closed; ALSA
   error codes are turned into messages via `snd_strerror` and logged, never swallowed. A missing
   CMake analyser degrades gracefully instead of breaking the build.
8. Storage namespace is Sostenuto-only: preferences `com.sostenuto.desktop` (and `.stats`), state
   and cache folders `sostenuto`. Never read or write Brio/ReChord namespaces; there is no legacy
   migration.
9. Internal identifiers are frozen (kept from upstream): package `com.music.bitchord.desktop`,
   JNI/CMake names (`bitchord_*`), Gradle properties (`bitchord.version`, `bitchord.target`, …),
   runtime property `-Dbitchord.version`, environment variables `BITCHORD_LASTFM_*`, Compose
   resource packages, and `rootProject.name`. Do not rename them casually.
10. Do not grow `DesktopAudioEngine.kt` beyond minimal wiring; new audio logic lives in dedicated
    files with their own tests.

## 3. Naming and Readability

1. Use descriptive names; avoid one-letter variables except trivial loop indexes.
2. Match the domain language and the existing `Desktop*` naming convention.
3. Booleans read as claims (`trayAvailable`, `directTransportExact`).
4. Use named constants for thresholds, delays, names, format ids, and paths instead of magic
   numbers.
5. Prefer small functions (<50 lines) and focused files (200–400 lines typical; 800 lines is a
   soft ceiling). Extract helpers instead of growing a monolith.
6. Comments explain why and non-obvious constraints, not what the code does. Never use comments to
   excuse confusing code.
7. User-facing text lives in the string catalogs under the existing keys; never change key names
   or placeholders (`%1$s`).

## 4. UI and Frontend Standards (Compose Multiplatform Desktop)

1. Compose Desktop with Material 3; no XML screen layouts; no new dependency without a concrete
   need.
2. Linux window behavior: keep system/server decorations; close-to-tray only when a tray icon is
   really available (otherwise minimize, or exit when no background option exists); a second
   launch raises the existing window; fullscreen works; Wayland placement and focus are
   best-effort.
3. Dialogs and sheets scroll on short windows; labels stay single-line where needed; respect light
   and dark themes and existing Liquid Glass conventions. Do not introduce stock Material tonal
   purple ("AI") colors.
4. **Audio honesty (hard rule):**
   - The Fidelity panel may say bit-perfect only when the direct exact ALSA transport is active,
     no DSP is applied, application volume is 100%, and the PCM format is a known exact format.
   - The system mixer path is **never** bit-perfect.
   - Volume below 100% is reported as a blocker ("Application volume is not at 100%").
   - `ORIGINAL_DETAIL` is platform-aware on Linux ("Original quality · Handled by the system
     mixer"); Windows wording stays for Windows.
   - Never add wording that overstates quality.
5. Add no new popups or screen wording unless asked; keep wording positive unless something is
   really wrong.
6. Desktop notifications are a no-op on Linux in 0.1.0; do not fake them with popups.
7. Read the scoped rule (`.agents/rules/ui-compose.md`) before editing matching Compose files,
   and never read giant UI files in full without a symbol outline or targeted range.

## 5. Data and Backend Standards

1. Preferences are Java `Preferences` under `com.sostenuto.desktop` (and `.stats`); long values
   are split as `name.0`, `name.1`, … . When testing a setting, restore only that one setting
   afterwards, never a whole backup.
2. State, caches, and logs live under `$XDG_STATE_HOME/sostenuto` (default
   `~/.local/state/sostenuto`) and the cache root; the log is `desktop.log`; crash reports are
   written beside it and never leave the machine.
3. User folders come from `~/.config/user-dirs.dirs`: parse `XDG_MUSIC_DIR` and `XDG_DOWNLOAD_DIR`,
   reject relative paths and `..`, treat `$HOME/` as disabled and fall back to `~/Music` or
   `~/Downloads`. Downloads go to `<music dir>/Sostenuto`. Never modify or touch existing user
   music files.
4. Network calls use clients with timeouts; failures return safe fallbacks and never crash the
   app. Never cache offline short-circuits, timeouts, or network errors as real results.
5. Secrets never appear in the repository, logs, crash reports, docs, or test fixtures. Last.fm
   keys come from build-time `local.properties`/environment or runtime environment variables. Sign-in
   sessions are stored only in the OS Secret Service, under `application = "sostenuto"` with the
   label `Sostenuto — YouTube Music session`. Never print cookies, tokens, or addon keys.
6. Logging goes through `DesktopTrackLog` into `desktop.log` with enough context to debug, no
   secrets, and no user paths beyond home-directory names.
7. Updates point at Sostenuto releases. `isTrustedReleaseUrl(url)` accepts only
   `https://github.com/BrentTolentino/Sostenuto/releases` pages below that path (no `..`), parsed
   with `java.net.URI`; installer downloads additionally require `/releases/download/` and a
   `.exe` suffix. Linux cannot install in place (`canInstall = false`) and the **Download**
   button opens only the release page via `manualUpdateUrl(update, isLinux)`; temporary
   downloads use the `sostenuto-update-` prefix; the rejection message is "Not a Sostenuto
   release file".
8. Linux audio backends:
   - System mixer: existing Java Sound `SourceDataLine` through ALSA `default`
     (PipeWire/PulseAudio); label "System mixer (PipeWire/PulseAudio)".
   - Direct ALSA: `hw:CARD=<id>,DEV=<n>` via JNA `libasound`, only `S16_LE` (2) or `FLOAT_LE` (14),
     `softResample = 0`, `latencyUs = 200_000`, access 3 (RW_INTERLEAVED); retry `S16_LE` only
     when `FLOAT_LE` was requested (same rate and channels); fall back to the system mixer on any
     failure (including EBUSY when PipeWire/PulseAudio holds the card). No native PipeWire client
     in 0.1.0.

## 6. API and Contract Discipline

1. `DesktopAudioSink.write(samples: FloatArray, count: Int): Int` receives interleaved sample
   **values**; frames = `count / format.channels`; it returns bytes = `count * format.bytesPerSample`.
   The engine advances `framesWritten += count / sink.format.channels`. Keep this frame math exact
   and tested for mono and stereo.
2. Sink lifecycle: `open`, `write`, `flush`, `close`. Closing and reopening the same `hw:` device
   closes the old handle first; switching resources closes the old resource only after the new
   one opens.
3. Pure helpers with pinned contracts and tests: `parseCards`, `parsePcms`, `mergeDevices`,
   `directDevices`, `isDirectDeviceId`, `LinuxPcmClock`, `directTransportActive`,
   `directTransportExact`, `transportDescription`, `decideClose`, `parseUserDirs`.
4. Pipeline and fidelity contract: `DesktopAudioPipeline` passes `verifiedTransportActive`,
   `verifiedTransportExact`, `transportDescription`, and `appliedGain = appVolume` into
   `fidelity()`; `bitPerfectBlockers()` is platform-aware with an injectable platform for tests.
5. Update contract: `DesktopUpdateChecker.UpdateInfo(version, releaseUrl, downloadUrl, notes)`;
   `newestInstallable` is platform-aware; `manualUpdateUrl(update, isLinux)` selects the release
   page on Linux; `isTrustedReleaseUrl(url)` validates release pages/downloads with
   `java.net.URI`, not string prefix matches alone (Section 5.7).
6. If a contract changes, update implementation, tests, docs, and evidence in the same commit or
   PR. Do not rename frozen internal identifiers (Section 2.9).

## 7. Language Discipline (Kotlin)

1. Kotlin on JVM 21 with Compose Multiplatform; prefer immutability — never mutate shared state
   in place; update `StateFlow` with new values.
2. Model nullability explicitly; avoid `!!` outside tests or guaranteed protocol values. Prefer
   early returns over nesting deeper than four levels.
3. Coroutine hygiene: structured concurrency, correct dispatchers and scopes (IO for disk and
   network, main for UI), no blocking work on the UI thread, cancellation respected.
4. Handle errors explicitly at boundaries. `runCatching` is allowed only with a safe fallback
   and/or logging; it must never turn a failure into silent success. Do not catch `Throwable`
   except at recovery boundaries, and log there.
5. Keep the established singleton holder/repository pattern; no new global mutable state.
6. Prefer named constants, data classes, and sealed decisions (`CloseDecision`, `UpdateInfo`).
7. Do not suppress compiler warnings without a short comment explaining why.

## 8. Testing and Verification

1. Every bug fix includes a verification step; every new pure component gets unit tests.
2. Test parsers, decision functions, error codes (including EBUSY), mono/stereo frame math, and
   bit-exact converter equivalence.
3. Run the JVM suites before committing:
   - `./gradlew :desktopApp:test :shared:jvmTest :sharedUi:jvmTest --console=plain -q`
   - Targeted: `./gradlew :desktopApp:test --tests "com.music.bitchord.desktop.<ClassOrTest>" --console=plain -q`
4. Passing tests do not prove hardware or on-screen behavior. Whole user-facing features need
   live checks on Linux Mint and CachyOS where applicable; state clearly what was not checked.
5. Tag tasks as `[LOCAL]` (runs in the container/CI with the JVM) or `[HOST]` (needs a real
   Mint/CachyOS desktop, window session, or audio device). Never mark a `[HOST]` item done without
   recorded output.
6. Record evidence in `docs/testing/linux-*.md`: date, commit, distro/desktop/session, tool
   versions, exact commands, per-suite counts, pre-existing failures, and observations — never
   cookies, tokens, or secrets.
7. Record baseline failures before changing code so regressions stay distinguishable.

## 9. Git and Pull Request Discipline

1. Commit format `<type>: <description>` using `feat`, `fix`, `refactor`, `docs`, `test`, `chore`,
   `perf`, `ci`. One coherent unit per commit; docs-only commits use `[skip ci]`.
2. No AI attribution: no `Co-Authored-By` trailer for any model and no "Generated with" line.
   Never mention the upstream project name (`BitChord`/`bitchord`) in branch names, commit
   messages, or PR titles; keep upstream credits in `README.md`, `NOTICE`,
   `docs/UPSTREAM-SYNC-POLICY.md`, and About credits.
3. Owner-only actions: pushing to `origin` (`main`, tags), publishing GitHub releases,
   configuring GitHub Pages/APT signing secrets, running the APT repository workflow, and AUR
   submission. Assistants commit locally and report. Never push to `upstream`; no force-push. Ask
   before creating or switching branches; fast-forward `main` only when the owner says so.
4. PR descriptions state what changed, why, which modules were touched, how it was verified, and
   known limitations. Call out contract, persistence, or audio-honesty changes explicitly.
5. Report every difference from the approved plan; keep the plan status ledger current.
6. Avoid unrelated formatting churn and large rewrites mixed into a focused change.

## 10. AI Agent Guidance

1. Read `docs/HANDOFF.md` first, then `AGENTS.md` and this file.
2. A question is not approval to edit. Keep plans read-only until the user explicitly approves
   coding.
3. Before presenting any plan, run the silent 5-check Gap Audit (callers and sibling surfaces,
   track/mode edge cases, offline/error/cache hygiene, persistence/backup/localization, safety and
   budgets) and include `Gap Audit: passed (5/5 checks)` in the plan.
4. Plans are technical (files, functions, `file:line`, exact edits, tests); chat replies are plain
   English.
5. Follow the mutation protocol: record baseline, make the minimal change, verify, record evidence,
   update the ledger, and report differences.
6. Follow existing architecture before introducing new patterns; reuse canonical constants and
   types (`DesktopIdentity`, `DesktopDataHome`, `DesktopAudioFidelity`).
7. Never perform owner-only actions (push, release, APT repo setup/deploy, AUR), never print
   secrets, and never bypass
   provider security checks.
8. Preserve `LICENSE`, upstream `NOTICE` sections, Sostenuto notices, and frozen internal
   identifiers.

## 11. Definition of Done

A change is not done just because it compiles.

Done means:
1. The intended behavior works and is verified at the right level (unit tests for logic; `[HOST]`
   on-screen/audio checks where required; state what was not checked).
2. Failure paths recover or fall back safely; no silent data loss; audio-honesty rules hold.
3. Tests were added or updated and the relevant suites are green, or pre-existing failures are
   documented with an owning step.
4. Documentation and evidence files were updated when behavior, commands, or contracts changed.
5. No secrets were introduced; no new popups or wording beyond the approved plan; no unrelated
   churn.
6. A commit exists with the proper message; the plan ledger is current; differences are reported.

## 12. Anti-Patterns to Avoid

1. Claiming bit-perfect or exact output on the system mixer, with DSP active, or below 100%
   volume.
2. Swallowing ALSA or native errors silently or hiding a fallback from the user and the log.
3. Editing `:shared` for a Sostenuto-only change, or renaming frozen internal identifiers.
4. Growing `DesktopAudioEngine.kt` with new logic instead of wiring a dedicated helper.
5. Hardcoding device paths, URLs, or product names instead of validating inputs and using
   `DesktopIdentity`.
6. Writing or logging secrets, cookies, tokens, or addon keys, or storing sessions outside the OS
   Secret Service.
7. Modifying user music files or writing outside the download destination.
8. Reading or writing Brio/ReChord preference or state namespaces, or adding legacy migration.
9. Adding new popups or screen wording, or introducing stock purple Material tones and
   inconsistent Liquid Glass styling.
10. Assuming tests prove on-screen or audio behavior, or marking `[HOST]` items done without
    evidence.
11. Mixing wide unrelated refactors or formatting churn into a focused fix.
12. Using comments to explain confusing code instead of simplifying it, or adding magic numbers.

## 13. Release Readiness Checklist

The project is ready for a Sostenuto release when these are true:

- version is set in `desktopApp/build.gradle.kts` (`sostenutoMajorMinor`, `desktopVersionCode`),
  the tag `vX.Y.Z` matches the stamped version, and `-Pbitchord.version` was used consistently;
- `./gradlew :desktopApp:test :shared:jvmTest :sharedUi:jvmTest --console=plain -q` is green, or
  remaining failures are documented as pre-existing with an owning step;
- grep audits pass: no "Brio" used as the product name, `SostenutoBrandTest` passes, no hardcoded
  secrets, `LICENSE` is byte-identical, `NOTICE` keeps all upstream sections plus the Sostenuto
  sections;
- Linux Mint: the `.deb` installs, launches with system decorations, tray behavior matches
  availability, both audio paths are checked, and labels are truthful;
- CachyOS: the AppImage runs; the AUR `PKGBUILD` has its tarball checksum pinned or updated and
  `.SRCINFO` regenerated, builds with `makepkg -si`, passes `namcap`; Wayland behavior is noted.
- Linux Mint APT repository: `desktop-apt-repo.yml` succeeds, `apt` accepts the signed
  `InRelease`, `apt-cache policy sostenuto` shows the release version, and a Mint client upgrades
  from the previous release through apt/Mint Update Manager (0.1.0 initial deployment and client
  setup were verified on 2026-12-25; the first live apt/Mint Update Manager upgrade will be
  verified on the next release);
- the update check points at Sostenuto releases, and **Download** on Linux opens the release page;
- docs, `docs/HANDOFF.md`, and `docs/testing/linux-*.md` evidence are current; release notes at
  `docs/releases/sostenuto-v<ver>.md` follow the Release Notes Standard;
- the owner pushes `main` and the tag, publishes the GitHub release with the `.deb` and AppImage
  assets, deploys the APT repository (one-time setup in `docs/APT_REPO.md`), and updates and
  submits the AUR package.

## 14. Team Rule of Thumb

If a decision trades clarity for cleverness, choose clarity.

If a decision trades delivery for a broad refactor, choose delivery unless the refactor removes a
real blocker.

If a user-facing claim (bit-perfect, quality, privacy) cannot be proven by the running code, do
not ship the claim.
