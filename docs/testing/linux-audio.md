# Linux audio verification

Step 4 (`linux-audio-backend`) evidence. Local checks ran in the development container
(`[LOCAL]`, headless, no `/proc/asound`, no sound device, no `libasound` / `aplay`). The Mint and
CachyOS hardware checks are listed under `[HOST]` and remain pending the owner; nothing below
claims playback that was not observed.

## What changed

- `DesktopLinuxAudio.kt` (new): pure `/proc/asound/cards` + `/proc/asound/pcm` parsers and device
  merging, strict `hw:CARD=<id>,DEV=<n>` validator, format mapping for `S16_LE` / `FLOAT_LE`,
  `LinuxPcmClock`, and the JNA `libasound` backend behind a testable `LinuxPcmBackend` interface
  plus the `Handle` lifecycle (open ladder, bounded recover loop, pause/resume, flush, paused
  drain guard, lost-device millis).
- `DesktopPcmConverter.kt` (new): shared float → interleaved little-endian PCM conversion used by
  both the Java Sound and ALSA direct paths, plus frame/byte math.
- `DesktopAudioSink.kt`: opens a selected `hw:` device on Linux through `DesktopLinuxAudio`,
  falls back to the Java Sound system mixer on any failure, exposes
  `directTransportActive` / `directTransportExact` / `transportDescription`, and delegates
  write/clock/pause/resume/flush/drain/close to the direct handle when active.
- `DesktopAudioDevices.kt`: lists `/proc/asound` playback devices on Linux when available;
  `mixerFor()` returns null for direct device ids so fallback uses the system default mixer.
- `DesktopLinuxAudioWatcher.kt`: watches both `/proc/asound/cards` and `/proc/asound/pcm`
  (normalized snapshots); a change in either bumps `DesktopAudioDevices.systemChanged()`.

### Behaviour notes

- The direct path is used only when the persisted selection matches
  `^hw:CARD=[A-Za-z0-9_]+,DEV=\d+$` with device index 0–31. `System default` (`""`),
  `default`, `null`, `plug:...` and paths never reach `snd_pcm_open`.
- Requested format/rate/channels are tried exactly with `soft_resample = 0`. If a
  `FLOAT_LE` request is refused, the ladder retries once as `S16_LE` at the same rate and channel
  count and marks the transport non-exact. No rate or channel forcing occurs.
- On direct open failure (including `EBUSY` while PipeWire/PulseAudio holds the card) the sink
  logs `ALSA direct unavailable: <reason>; using system mixer` and falls through to the Java
  Sound system mixer ladder.
- `DesktopAudioSink.write` converts `count` interleaved samples to
  `count / channels` whole frames and returns `framesWritten * frameBytes`; a failed handle write
  returns 0, matching the engine's existing zero-progress behaviour while `lostMillis` advances
  so the engine's 3 s device-lost pause path can trigger.
- Existing converter arithmetic was preserved bit-for-bit for the Java Sound path: 16-bit output
  clips each scaled sample to `[-1, 1]` then truncates via `* 32_767f` (so `-1.0` maps to
  `-32767`, not `-32768`); 32-bit float output writes raw IEEE-754 bits without clipping. This
  matches the previous `DesktopAudioSink.convert`; the plan's clamp wording is superseded by the
  preserve-existing-math requirement.

## Local checks (`[LOCAL]`)

Environment: Debian GNU/Linux 12 (bookworm) x86_64, headless; `/proc/asound` absent; no
`libasound` loaded by `ldconfig`; no `cmake`/`ninja`/`g++`; user-local Temurin JDK 21 at
`/cc-home/.local/jdk-21.0.13.1+2`; Gradle wrapper 8.11.1; offline container memory flags as
recorded in the port plan mutation log.

### Targeted tests

```bash
./gradlew :desktopApp:test --tests "com.music.bitchord.desktop.DesktopLinuxAudioTest" \
  --console=plain --offline --max-workers=2 \
  -Dorg.gradle.jvmargs="-Xmx2200m -XX:MaxMetaspaceSize=512m -Dfile.encoding=UTF-8 -Djava.net.preferIPv4Stack=true" \
  -Pkotlin.compiler.execution.strategy=in-process
```

Result: `BUILD SUCCESSFUL`, `DesktopLinuxAudioTest` — 25 tests, 0 failures, 0 errors, 0 skipped.
The tests exercise the production parsers, device-id validator, bus mapping, format mapping,
`LinuxPcmClock`, both PCM converters, frame/byte math, open ladder (exact, float→S16 same-rate
fallback, both-fail message, thrown backend error), partial writes, recovered underruns with
remaining-slice copying, bounded recover/zero-progress loops, `lostMillis` growth/clear, flush
and pause/resume clock epochs, paused-drain guard (native drain never called, drop used),
pause-unsupported fallback, closed-handle inertness, and watcher snapshot comparison. The JNA
handle tests use an injected `FakePcmBackend`; no real `libasound` or device was opened.

### Full JVM suite

```bash
./gradlew :desktopApp:test :shared:jvmTest :sharedUi:jvmTest \
  --console=plain --offline --max-workers=2 \
  -Dorg.gradle.jvmargs="-Xmx2200m -XX:MaxMetaspaceSize=512m -Dfile.encoding=UTF-8 -Djava.net.preferIPv4Stack=true" \
  -Pkotlin.compiler.execution.strategy=in-process
```

Result: `BUILD SUCCESSFUL` — `:desktopApp:test` 78 suites / 446 tests, `:shared:jvmTest`
40 suites / 240 tests, `:sharedUi:jvmTest` 22 suites / 142 tests; 828 tests total, 0 failures,
0 errors, 0 skipped. `shared`/`sharedUi` were up-to-date from the same working tree state.

### Static audits

- `git diff --check` — clean.
- `rg -n 'snd_pcm_|LibAsound' desktopApp/src/main/kotlin` — matches only in
  `DesktopLinuxAudio.kt` (JNA interface, `JnaLinuxPcmBackend`, comments) as planned.
- File sizes: `DesktopAudioSink.kt` 423 lines, `DesktopLinuxAudio.kt` 693 lines,
  `DesktopPcmConverter.kt` 83 lines, `DesktopLinuxAudioTest.kt` 678 lines; all under the 800-line
  soft ceiling.

## Known limitation (0.1.0)

When PipeWire/PulseAudio holds the sound card, selecting a `hw:` device yields `EBUSY` and
Sostenuto plays through the system mixer with the honest label
`System mixer (PipeWire/PulseAudio)`. True direct playback requires the `hw:` device to be free
(for example a DAC or second card not claimed by the sound server) or PipeWire not holding that
card. There is no native PipeWire client in 0.1.0 (D4).

## Host verification checklist (`[HOST]` — PENDING owner)

Run on both **Linux Mint (Cinnamon/X11)** and **CachyOS (KDE Wayland, plus X11 if available)**.
Record exact commands and summarized output; never record cookies, tokens, or passwords.

### 1. Build and test

```bash
java -version
./gradlew :desktopApp:test :shared:jvmTest :sharedUi:jvmTest --console=plain -q
./gradlew :desktopApp:run
```

Record distro/session (`echo $XDG_SESSION_TYPE`), JDK/Gradle versions, per-module test totals, and
the log path `~/.local/state/sostenuto/desktop.log`.

### 2. Device list

- Open the Output selection dialog and compare entries with `aplay -l` / `/proc/asound/cards`
  and `/proc/asound/pcm`. Expected names follow `"<card name> — <PCM name>"`, e.g.
  `"HDA Intel PCH — ALC892 Analog"`.
- Note whether USB, HDMI, Bluetooth and built-in devices appear; record any missing row and the
  exact `/proc/asound/*` contents for it.

### 3. System mixer path

- Select **System default**, play a local 44.1 kHz / 16-bit FLAC.
- Expected: audible playback; Output API label `System mixer (PipeWire/PulseAudio)`; no crash;
  `~/.local/state/sostenuto/desktop.log` shows the opened output line.
- Repeat with `Output precision` = `PCM_16` and `FLOAT_32`.

### 4. Direct ALSA path

- Select a free `hw:` device (second card, USB DAC not held by PipeWire, or temporarily released
  device — record the exact setup).
- Play the same local FLAC and capture while playing:

```bash
cat /proc/asound/card<CIDX>/pcm<D>p/sub0/hw_params
```

- Expected: audible playback; Output API label `ALSA hardware (direct)`; `hw_params` shows the
  exact requested `format` (`S16_LE` or `FLOAT_LE` per precision setting), `rate`, and
  `channels`, with no `plug`/software conversion. Paste before/after output (redact nothing
  sensitive needed — these are hardware params).

### 5. EBUSY fallback

- Select a `hw:` device currently held by PipeWire/PulseAudio (usually the built-in card).
- Expected: audible playback through the system mixer; log contains
  `ALSA direct unavailable: ... using system mixer`; Output API label is the system mixer, never
  `ALSA hardware (direct)` when the direct handle is not active.

### 6. Precision, rate, and transport controls

- Switch Settings → Output precision `PCM_16` ↔ `FLOAT_32`: direct path requests `S16_LE` /
  `FLOAT_LE`; if the device refuses `FLOAT_LE`, the ladder retries `S16_LE` at the same
  rate/channels and the pipeline reports non-exact honestly. Verify no rate/channel forcing.
- Play 44.1 kHz then 48 kHz / 96 kHz files on the direct path: device reopens cleanly,
  `hw_params` shows the new rate, old handle closes without `EBUSY`.
- Seek/flush updates progress correctly; pause/resume works (or natural-underrun fallback);
  track end drains; device unplug pauses via device-lost and recovers on replug without crash;
  output-dialog switch while playing works; closing the app leaves no runaway process.

### 7. Step 5 fidelity checks (once Step 5 is applied)

- System default: pipeline dialog shows `System mixer (PipeWire/PulseAudio)`; verdict never
  "Bit-Perfect"; blockers show the system-mixer reason with no "Windows" wording.
- Direct exact path (free `hw:` device, local 16-bit/44.1 kHz FLAC, volume 100%, EQ/spatial/
  skip-silence/leveling off): shows `ALSA hardware (direct)`; Bit-Perfect/Original Quality only
  when `hw_params` confirms exact format+rate+channels; record exact screen result.
- Set app volume to 50% → verdict drops with the volume reason; restore 100% → eligible again.
- Enable equalizer or spatial audio → not bit-perfect with DSP reason; disable → restore.
- Force a non-exact direct open (device refusing `FLOAT_LE` under `FLOAT_32` if available;
  otherwise record unit-test evidence only) → not verified with direct-not-exact reason.
- Bluetooth/USB route labels remain correct.

## Step 5 — Linux fidelity verdicts (`linux-fidelity`)

### What changed

- `DesktopAudioFidelity.kt`: `assess(inputs, isWindows = DesktopPlatform.isWindows)`.
  - Platform-aware original-quality detail: `Original quality · Handled by Windows` on Windows,
    `Original quality · Handled by the system mixer` on Linux (no Windows mention on Linux).
  - Shared `volumeBlocker(appliedGain)` (`< 0.999f` → `Application volume is not at 100%`) used by
    both `assess()` (4-point deduction) and `DesktopAudioPipeline.bitPerfectBlockers()`. Muted USB
    software volume keeps its single 100-point deduction instead of adding a second volume row.
  - `verified` still requires the exact verified transport, a known PCM format and no deductions;
    system mixer, non-exact direct transport, active DSP, or volume below 100% can never show
    Bit-Perfect.
- `DesktopAudioPipeline.kt`:
  - new fields `verifiedTransportActive`, `verifiedTransportExact`, `transportDescription`, wired
    from the sink's direct ALSA state in `DesktopAudioEngine.pipeline()` (three lines only);
  - `bitPerfectBlockers(isWindows = DesktopPlatform.isWindows)`:
    - Windows wording and conditions preserved (`Windows mixes the audio (shared mode)`,
      `Sostenuto resamples …`, `Windows resamples …`, `Windows converts it to N-bit for the device`)
      plus the shared volume blocker;
    - Linux system mixer: `The system mixer (PipeWire/PulseAudio) mixes the audio`, with resample
      and output-format reasons when detected;
    - Linux direct ALSA: `The direct ALSA device could not play the requested format and rate`
      when the transport is not exact, with resample and precision-narrowing reasons;
    - existing equalizer, spatial audio, volume leveling and Bluetooth checks unchanged;
  - `fidelity(isWindows = …)` passes the verified transport fields and `appliedGain = appVolume`.
- `DesktopAudioPipelineUi.kt`: the Windows-only device format row is hidden when `device` is null
  (always on Linux); the resampler comment is platform-neutral. No new strings or popups.

### Local checks (`[LOCAL]`)

- Targeted tests: `DesktopAudioFidelityTest` 27/27, `DesktopAudioPipelineFidelityTest` 9/9,
  `DesktopAudioPipelineTest` 8/8 — 44/44 passed, 0 failed/skipped.
- Full JVM suite (container, user-local JDK 21): `:desktopApp:test` 459/459,
  `:shared:jvmTest` 240/240, `:sharedUi:jvmTest` 142/142 — 841 passed, 0 failed, 0 skipped.
- `rg -n 'Handled by Windows|Windows mixes|Windows resamples|Windows converts'
  desktopApp/src/main/kotlin` matches only the Windows branch/constants in
  `DesktopAudioPipeline.kt` and `DesktopAudioFidelity.kt`, never a Linux path.
- `DeviceFormat` is only populated when the Windows sink is active, so the Windows device row in
  the pipeline dialog cannot appear on Linux.
- `git diff --check` clean.

### Host verification (`[HOST]`, pending owner)

Complete the checklist in section 7 above on Mint Cinnamon X11 and CachyOS KDE Wayland and record
the on-screen results here.

| Item | `[LOCAL]` | `[HOST]` |
|------|-----------|----------|
| Fidelity/pipeline unit tests (platform-injected) | PASS (44/44; full JVM 841/841) | PENDING owner |
| System mixer verdict/blockers on screen | NOT POSSIBLE (no display/device) | PENDING owner |
| Direct exact Bit-Perfect/ALSA Direct on screen | NOT POSSIBLE (no display/device) | PENDING owner |
| Volume 50% → 100% recovery on screen | NOT POSSIBLE (no display/device) | PENDING owner |
| DSP on/off verdict recovery on screen | NOT POSSIBLE (no display/device) | PENDING owner |
| Non-exact direct open | PASS (unit tests) | PENDING owner (hardware if available) |

## Status summary

| Item | `[LOCAL]` | `[HOST]` |
|------|-----------|----------|
| Unit tests (parsers, validator, clock, converter, handle fake backend) | PASS (25/25) | PENDING owner (real-device smoke) |
| Direct ALSA audible playback + `hw_params` readback | NOT POSSIBLE (no device) | PENDING owner |
| System mixer playback + label | NOT POSSIBLE (no device/display) | PENDING owner |
| EBUSY fallback | NOT POSSIBLE (no device) | PENDING owner |
| Rate/precision/seek/pause/unplug matrix | NOT POSSIBLE (no device) | PENDING owner |
| Step 5 fidelity unit tests | PASS (44/44; full JVM 841/841) | PENDING owner (on-screen checks) |
