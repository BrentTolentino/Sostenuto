# Linux baseline evidence

Date: 2026-12-23

Code tested: base commit `4565d173` (Brio v1.22.3). The Step 1 documentation commit
(`798f8f1b`) changes docs only; no code files were modified before this baseline ran.

This file records what works and what fails on Linux **before** any Sostenuto Linux changes, so
later steps can tell pre-existing failures from regressions.

## Container baseline `[LOCAL]`

- OS: Debian GNU/Linux 12 (bookworm), x86_64.
- Session: headless — `DISPLAY`, `WAYLAND_DISPLAY`, and `XDG_SESSION_TYPE` are unset; no
  `/proc/asound` device tree; no audio device.
- Memory: 4,008,028 kB total (4 GB).
- JDK: Temurin `openjdk version "21.0.13.1" 2026-11-17 LTS` (`OpenJDK Runtime Environment
  Temurin-21.0.13.1+2`), installed user-locally at `/cc-home/.local/jdk-21.0.13.1+2` (nothing was
  installed system-wide).
- Gradle: wrapper `8.11.1`.
- Node: `v22.23.4`.
- Not installed in the container: `cmake`, `ninja`, `g++`, `aplay`.

### Gradle memory note

The project sets `org.gradle.jvmargs=-Xmx4096m` in `gradle.properties`. In the 4 GB container that
daemon was OOM-killed (`/sys/fs/cgroup/memory.events`: `oom_kill 2`) and Gradle stopped with
"Gradle build daemon disappeared unexpectedly". The suite was re-run with constrained settings:

```bash
export JAVA_HOME=/cc-home/.local/jdk-21.0.13.1+2
export PATH="$JAVA_HOME/bin:$PATH"
./gradlew :desktopApp:test :shared:jvmTest :sharedUi:jvmTest \
  --console=plain --stacktrace --max-workers=2 \
  -Dorg.gradle.jvmargs="-Xmx2200m -XX:MaxMetaspaceSize=512m -Dfile.encoding=UTF-8 -Djava.net.preferIPv4Stack=true" \
  -Pkotlin.compiler.execution.strategy=in-process
```

### Results

| Module | Suites | Tests | Failures | Errors | Skipped | Result |
|---|---:|---:|---:|---:|---:|---|
| `:shared:jvmTest` | 40 | 240 | 0 | 0 | 0 | PASS |
| `:sharedUi:jvmTest` | 22 | 142 | 0 | 0 | 0 | PASS |
| `:desktopApp:test` | 76 | 418 | 2 | 0 | 0 | FAIL (2 pre-existing) |

Total: 800 tests, 2 failed. The build exits 1 solely because of the two desktop tests below.

### Pre-existing failures

1. `DesktopUpdateCheckerTest > offersTheNewestBetaWithAnInstaller` — `NullPointerException` at
   `DesktopUpdateCheckerTest.kt:22`.
   - Cause: the test fixture names installer assets `ReChord-1.21.35.exe`, while
     `DesktopUpdateChecker.installerUrl()` on Linux (`DesktopPlatform.isLinux`) only matches
     `.AppImage` and then `-linux-amd64.deb`. `newestInstallable(...)` therefore returns null and
     the test's `!!` throws. This is a pre-existing Linux-host test bug, not a regression.
   - Owning step: Step 3 (`rebrand-identity`) rewrites the update checker and its tests.
2. `DesktopTrayIconTest > theTrayIconIsLegibleAtSixteenPixels` — `NullPointerException` at
   `DesktopTrayIconTest.kt:14`.
   - Cause: `renderSvg(svg, size)` returned null. `renderSvg()` in `DesktopStatusNotifier.kt`
     wraps its Skia rendering in `runCatching` and swallows the underlying exception, so the root
     exception is unproven (possibly a headless Skiko/native-library limitation in the container;
     the input `desktopApp/src/main/composeResources/drawable/tray_icon.png` is a valid PNG).
   - Owning step: Step 3 replaces the tray icon with the generated Sostenuto asset and validates
     it with the deterministic Node generator check (`render-icons.mjs --check`).

### Native analyser

The container log shows:

- `:desktopApp:buildAnalysisNative SKIPPED`
- `no usable cmake — building without the Automix analyser. If cmake is installed, a Gradle daemon started before it was on PATH may be in use: ./gradlew --stop`
- `:desktopApp:buildWindowNative SKIPPED`
- `No Android SDK found — building the desktop targets only.`

Skipped in the container only because `cmake`, `ninja`, and `g++` are not installed here; these
should build on Linux Mint/CachyOS and in CI where the prerequisites are installed.

### Smoke observations

None in the container: `:desktopApp:run` needs a display session and an audio device, neither of
which exists here. Audio output label observed: none. Window/tray/MPRIS observations: none.

## Linux Mint baseline `[HOST]` — PENDING (owner)

Not yet run on a Linux Mint desktop; this section must be filled with the owner's output before
the host baseline is marked complete.

Commands to run (Linux Mint, Cinnamon/X11):

```bash
java -version                     # must be 21 (OpenJDK/Temurin)
cmake --version
ninja --version
g++ --version
./gradlew :desktopApp:test :shared:jvmTest :sharedUi:jvmTest --console=plain -q --stacktrace
./gradlew :desktopApp:run
```

Record:
- distro/desktop/session (`echo $XDG_SESSION_TYPE`), JDK/Gradle versions, per-module test counts
  and any failures (names + first stack line only; no secrets);
- smoke: does the window open, its title, whether it is decorated, whether a tray icon appears in
  Cinnamon (StatusNotifierItem), whether audio plays (system mixer, and direct `hw:` if free);
- startup log lines from `~/.local/state/rechord/desktop.log` (the folder is still `rechord` at
  baseline);
- native analyser: whether the Gradle log shows the CMake configure/build for the Automix
  analyser, or why it was skipped.

## CachyOS baseline `[HOST]` — PENDING (owner)

Not yet run on a CachyOS desktop; this section must be filled with the owner's output before the
host baseline is marked complete.

Commands to run (CachyOS, KDE Wayland and X11 if available):

```bash
java -version                     # must be 21
cmake --version
ninja --version
g++ --version
./gradlew :desktopApp:test :shared:jvmTest :sharedUi:jvmTest --console=plain -q --stacktrace
./gradlew :desktopApp:run
```

Record: the same items as Mint, plus Wayland differences for titlebar/decorations, tray
(StatusNotifierItem), fullscreen, window placement/raise, audio playback through PipeWire, and log
lines. Never record cookies, tokens, or secrets.

## CI baseline

`.github/workflows/desktop-check.yml` (added in Step 2) runs the same JVM test command on
`ubuntu-22.04` with Temurin JDK 21 and uploads test reports on failure. The first run on GitHub
will show whether the two pre-existing failures above reproduce there.
