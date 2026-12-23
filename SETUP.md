## Setup

### Prerequisites

Sostenuto runs on Linux x86_64; the supported desktops are **Linux Mint** and **CachyOS**.

- **Linux Mint (Ubuntu-based):**

```bash
sudo apt install openjdk-21-jdk git cmake ninja-build g++ fakeroot binutils alsa-utils
```

- **CachyOS / Arch:**

```bash
sudo pacman -S jdk21-openjdk git cmake ninja gcc fakeroot binutils alsa-utils
```

Notes:
- **JDK 21** is required (`java -version` must report 21). OpenJDK and Temurin both work.
- **CMake, Ninja and g++** build the small native Automix analyser under `desktopApp/native/`.
  Without them Gradle skips the analyser and logs "no usable cmake — building without the Automix
  analyser".
- **`fakeroot` and `binutils`** are only needed for `.deb` packaging.
- **Runtime library:** `libasound2` on Mint / `alsa-lib` on Arch (normally already installed).
  `alsa-utils` gives you `aplay` and `amixer` for troubleshooting.
- A working desktop session (GTK 3, X11 or XWayland, OpenGL, ALSA) is expected at run time.

---

### 1. Clone the Repository

```bash
git clone https://github.com/BrentTolentino/Sostenuto.git
cd Sostenuto
git remote add upstream https://github.com/Dodzminic/Brio.git   # read-only, never push
```

`origin` is your Sostenuto fork; `upstream` is Brio, kept read-only for upstream syncs.

### 2. Run from Source

```bash
./gradlew :desktopApp:run
```

The window opens with your desktop's normal decorations. Settings are stored under the
Sostenuto namespace (`com.sostenuto.desktop`), separate from any other player.

### 3. Run the Tests

```bash
# All desktop and shared JVM tests
./gradlew :desktopApp:test :shared:jvmTest :sharedUi:jvmTest --console=plain -q

# Desktop tests only
./gradlew :desktopApp:test --console=plain -q

# A single desktop test
./gradlew :desktopApp:test --tests "com.music.bitchord.desktop.<ClassOrTest>" --console=plain -q
```

Passing JVM tests do not prove on-screen or audio behavior; those checks run on a real Mint or
CachyOS desktop and are recorded in `docs/testing/linux-*.md`.

### 4. Package It Yourself

- **Debian/Ubuntu (Linux Mint):**

```bash
./gradlew :desktopApp:packageDeb
```

Output is under `desktopApp/build/compose/binaries/main/deb/`. The package name is `sostenuto`.

- **AppImage (any distribution, including CachyOS):**

```bash
./gradlew :desktopApp:createDistributable
desktopApp/packaging/appimage.sh \
  desktopApp/build/compose/binaries/main/app/Sostenuto \
  dist/Sostenuto-linux-x86_64.AppImage
```

- **CachyOS / Arch (AUR):** `packaging/aur/PKGBUILD` builds from a release tag with
  `makepkg -si`. Build as your normal user — never run `makepkg` as root. The package files
  `sostenuto.desktop` and `sostenuto.png` sit beside the `PKGBUILD`.

- **CI:** `.github/workflows/desktop-check.yml` runs the JVM tests on pushes and pull requests;
  `.github/workflows/desktop-release.yml` builds and attaches the `.deb` and AppImage when a
  GitHub release is published.

### 5. Environment Variables and Build Overrides

- **Last.fm scrobbling (runtime only):**

```bash
export BITCHORD_LASTFM_API_KEY=<your-key>
export BITCHORD_LASTFM_API_SECRET=<your-secret>
```

  Set them in your shell or desktop session environment; never commit them, and never paste them
  into issues or logs.

- **Build-time values** are read by `localProperty()` in `desktopApp/build.gradle.kts` from
  `local.properties` or the environment: `LASTFM_API_KEY`, `LASTFM_SECRET`,
  `LISTEN_TOGETHER_SERVER`, and `MODULE_INDEX_URL`. Keep `local.properties` out of Git.

- **Version override:** pass `-Pbitchord.version=X.Y.Z` to stamp a version other than the one in
  `desktopApp/build.gradle.kts` (the property name is an internal identifier kept from upstream).

---

### Audio Troubleshooting

Sostenuto offers two Linux outputs:

1. **System mixer (PipeWire/PulseAudio)** — the default. Playback goes through ALSA `default` to
   your desktop's sound server. It works out of the box and is **never** reported as bit-perfect.
2. **ALSA hardware (direct)** — playback opens an `hw:CARD=<id>,DEV=<n>` device directly for
   exact-format output. It needs the device to be free. When PipeWire or PulseAudio is holding the
   card, ALSA returns `EBUSY`; Sostenuto logs the reason and falls back to the system mixer, and
   the Fidelity panel labels the path honestly. No native PipeWire client ships in 0.1.0.

Useful checks:

```bash
aplay -l                 # list playback cards and devices
cat /proc/asound/cards   # card ids and names (the CARD=<id> part)
cat /proc/asound/pcm     # device numbers per card
```

- If direct playback falls back, read the log at `~/.local/state/sostenuto/desktop.log`
  (`$XDG_STATE_HOME/sostenuto/desktop.log` when `XDG_STATE_HOME` is set) for the ALSA error and
  fallback line.
- The Fidelity panel explains why the current path is or is not bit-perfect. On the system mixer
  it always says the system mixer is handling the audio; volume below 100% is listed as a blocker.
- Never paste cookies, session tokens, or addon keys into logs, issues, or screenshots. The log
  contains no secrets.

---

### Environment Security Rules

- Never commit real secrets or credentials (API keys, Last.fm secrets, cookies, addon keys).
- Last.fm keys are supplied locally through the environment or `local.properties`; keep any
  `local.properties` file out of Git.
- Sign-in sessions are stored only in the OS Secret Service (keyring), under the application
  attribute `sostenuto` with the label `Sostenuto — YouTube Music session`.
- Do not bypass Facebook, Google, or Spotify security checks, and do not log cookies or tokens.
- Rotate any key or secret immediately if it was exposed.

---

### Data Locations

- **Preferences:** `~/.java/.userPrefs/com/sostenuto/desktop` (Java Preferences node
  `com.sostenuto.desktop`; statistics live in the `.stats` child node).
- **Logs and state:** `~/.local/state/sostenuto/` (or `$XDG_STATE_HOME/sostenuto/`), including
  `desktop.log` and local crash reports.
- **Downloads:** the XDG music folder plus `/Sostenuto`, e.g. `~/Music/Sostenuto`.
- **Backup:** preferences are plain XML files under the preferences folder (long values are split
  as `name.0`, `name.1`, …). Back them up by copying that folder while Sostenuto is closed.
  Sostenuto uses only its own namespace and never reads or migrates Brio/ReChord data.

---

### Optional: Running on Other Distributions

Other x86_64 distributions work from source if they provide JDK 21 and the equivalent of the
packages above (GTK 3, X11/XWayland, OpenGL, ALSA, CMake/Ninja/g++, `fakeroot`, `binutils`). The
AppImage bundles the runtime and is the most portable option.
