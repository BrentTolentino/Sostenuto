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
- **`binutils`** supplies `objcopy`, which `jlink` uses while building the app image
  (`:desktopApp:createDistributable`, and therefore the AppImage). **`fakeroot`** is only needed
  for `.deb` packaging.
- **Runtime library:** `libasound2` on Mint / `alsa-lib` on Arch (normally already installed).
  The published `.deb` declares `libasound2`, `xdg-utils`, and its desktop libraries in
  `Depends`, so `apt` installs any missing ones automatically. `alsa-utils` gives you `aplay` and
  `amixer` for troubleshooting.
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

Output is under `desktopApp/build/compose/binaries/main/deb/`. The package name is `sostenuto`;
install it with
`sudo apt install ./desktopApp/build/compose/binaries/main/deb/sostenuto_0.1.0_amd64.deb` and
remove it with `sudo apt remove sostenuto` (your preferences, log, and downloads stay). The
published 0.1.0 package declares `libasound2`, `xdg-utils`, and its desktop libraries in
`Depends`; if you build a local package on a minimal system, check its `Depends` with
`dpkg-deb -f <file>.deb Depends` and install `libasound2` if it is not already present. The
generated desktop entry has `Categories=Audio` and no `StartupWMClass`.

- **AppImage (any distribution, including CachyOS):**

```bash
./gradlew :desktopApp:createDistributable
desktopApp/packaging/appimage.sh \
  desktopApp/build/compose/binaries/main/app/Sostenuto \
  dist/Sostenuto-linux-x86_64.AppImage \
  /path/to/appimagetool-x86_64.AppImage
```

`appimage.sh` takes the `appimagetool` path as its third argument (or in the `APPIMAGETOOL`
environment variable). CI downloads AppImageKit release 12 and verifies its SHA-256
(`d918b4df547b388ef253f3c9e7f6529ca81a885395c31f619d9aaf7030499a13`). The AppImage mounts through
FUSE; on a system without FUSE, run it with `--appimage-extract-and-run`. The AppImage does not
install a menu entry by itself.

- **CachyOS / Arch (AUR):** `packaging/aur/PKGBUILD` builds from the `v0.1.0` release tag with
  `makepkg -si`. Build as your normal user — never run `makepkg` as root. The package files
  `sostenuto.desktop` and `sostenuto.png` sit beside the `PKGBUILD`. The source tarball checksum
  is pinned to the `v0.1.0` tag archive. After a new release tag is pushed, run `updpkgsums` in
  `packaging/aur/` and regenerate `.SRCINFO` with `makepkg --printsrcinfo > .SRCINFO`. The package
  depends on `alsa-lib` and the desktop libraries; Phase 1 validation passed on CachyOS, and it is
  not yet submitted to the AUR (submission is backlogged while AUR account registration is
  temporarily closed).

- **CI:** `.github/workflows/desktop-check.yml` runs the JVM tests on pushes and pull requests;
  `.github/workflows/desktop-release.yml` runs on a published GitHub release (or manually with a
  tag input), checks that the tag matches the build version, builds and attaches
  `Sostenuto-<version>-linux-amd64.deb` and `Sostenuto-<version>-linux-x86_64.AppImage`;
  `.github/workflows/desktop-apt-repo.yml` publishes stable releases into the signed APT
  repository on GitHub Pages (one-time setup and Mint client steps: [docs/APT_REPO.md](docs/APT_REPO.md)).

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
