<div align="center">
  <img src="docs/sostenuto-icon.png" alt="Sostenuto" width="120" />
  <h1>Sostenuto</h1>
  <p><b>A Linux desktop music player for Linux Mint and CachyOS, forked from Brio (itself a fork of ReChord, which forked BitChord).</b></p>
  <p>
    <a href="https://github.com/BrentTolentino/Sostenuto/releases"><img src="https://img.shields.io/github/v/release/BrentTolentino/Sostenuto?include_prereleases&style=flat-square&color=1B1F3A&label=Sostenuto" alt="Latest Sostenuto release" /></a>
    <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-F43F5E?style=flat-square" alt="License GPL-3.0" /></a>
    <img src="https://img.shields.io/badge/Linux-x86__64%20(deb%20%C2%B7%20AppImage%20%C2%B7%20AUR)-1F2937?style=flat-square" alt="Linux x86_64" />
  </p>
  <p>
    <a href="#install">Install</a> · <a href="https://github.com/BrentTolentino/Sostenuto/issues">Report a bug</a> · <a href="#credits">Credits</a> · <a href="#license">License</a>
  </p>
</div>

> [!NOTE]
> **Sostenuto is a Linux desktop music player forked from [Brio](https://github.com/Dodzminic/Brio)**, the Windows port of [ReChord](https://github.com/dabestakoh/ReChord), which is itself a fork of [BitChord](https://github.com/kushagrasinghx/BitChord). Sostenuto is an independent GPL-3.0 fork, made with the permission of Brio's maintainer [@Dodzminic](https://github.com/Dodzminic). Please report Sostenuto bugs [here](https://github.com/BrentTolentino/Sostenuto/issues), not to Brio or ReChord.

Sostenuto brings Brio's feature set to **Linux Mint** and **CachyOS**: YouTube Music, local Hi-Res files, bit-perfect-capable ALSA playback, lyrics, AutoMix, skins, and Listen Together.

## Highlights

- **Linux audio, honestly labelled** — plays through your desktop's system mixer (PipeWire or PulseAudio) out of the box, or directly to a free ALSA `hw:` device for exact-format output. The Fidelity panel only says bit-perfect when the path really is: direct exact transport, no DSP, volume at 100%, and a known PCM format.
- **YouTube Music & local Hi-Res** — streaming through YouTube Music, local music folders with `.cue` splitting and `.m3u8`/`.pls` playlists, and Hi-Res file playback.
- **Skins, lyrics & AutoMix** — **Default**, **Vinyl** and **Poster** Now Playing styles, synced lyrics, and AutoMix transitions.
- **Sound shaping** — 12-band equalizer, ReplayGain/Normalize, and an Audio Pipeline view that explains what the active path is doing and why it is (or is not) bit-perfect.
- **Desktop integration** — system window decorations, a StatusNotifierItem tray where the desktop provides one, MPRIS media controls, single-instance window raising, and a mini player.
- **Listen Together** — host or join a listening party with friends.
- **Free & open** — no ads, no paywalls, and complete source under **GNU GPL-3.0**.

<a id="install"></a>
## Install

Sostenuto targets **Linux x86_64** (Mint and CachyOS are the supported desktops).

| Distribution | What to use | How |
| --- | --- | --- |
| **Linux Mint** (Ubuntu-based) | APT repository (recommended), or `.deb` | Add the signed Sostenuto repository using [docs/APT_REPO.md](docs/APT_REPO.md); Mint Update Manager then keeps Sostenuto updated. Or download `Sostenuto-<version>-linux-amd64.deb` from [Releases](https://github.com/BrentTolentino/Sostenuto/releases) and run `sudo apt install ./Sostenuto-*.deb` (dependency libraries are declared by the package) |
| **CachyOS / Arch** | AUR / `PKGBUILD` | Build [`packaging/aur/PKGBUILD`](packaging/aur/PKGBUILD) with `makepkg -si` (the package name will be `sostenuto`; AUR submission is on hold while AUR new-account registration is temporarily closed, and the checksum is pinned to the `v0.1.0` tag) |
| **Any Linux desktop** | AppImage | Download `Sostenuto-<version>-linux-x86_64.AppImage`, `chmod +x` it, and run it (or run it with `--appimage-extract-and-run` if FUSE is unavailable) |
| **From source** | Gradle + JDK 21 | Follow [SETUP.md](SETUP.md) |

Sostenuto 0.1.0 is the first release. Linux Mint users with the [APT repository](docs/APT_REPO.md) get new versions through normal system updates; CachyOS users can build the PKGBUILD from this repository (or use the AppImage) until the AUR package is published. The in-app **Download** button opens the GitHub release page.

**Audio notes:**
- The default **System default** output uses your system mixer (PipeWire/PulseAudio through ALSA `default`) and works out of the box. It is never reported as bit-perfect.
- The direct **ALSA hardware (direct)** path uses an `hw:` device for exact-format playback. It needs the device to be free; when PipeWire or PulseAudio is holding the card, ALSA returns EBUSY and Sostenuto falls back to the system mixer with an honest label. No native PipeWire client ships in 0.1.0.
- Desktop notifications are a no-op on Linux in 0.1.0; Wayland window placement is best-effort.

## Build from Source

Requires JDK 21 and the desktop prerequisites for your distribution (listed in [SETUP.md](SETUP.md)).

```bash
./gradlew :desktopApp:run
```

```bash
# All desktop and shared JVM tests
./gradlew :desktopApp:test :shared:jvmTest :sharedUi:jvmTest --console=plain -q
```

See [DESKTOP.md](DESKTOP.md) for how the desktop app is put together, [SETUP.md](SETUP.md) for installation and troubleshooting, and [CODING-STANDARDS.md](CODING-STANDARDS.md) for the project standards.

### Upstream

Sostenuto is a fork of [Brio](https://github.com/Dodzminic/Brio), the Windows desktop port of ReChord. Brio's Windows-specific build and installer instructions (Visual Studio tools, PowerShell, `packageExe`) live in the Brio repository and are not used by Sostenuto.

## Credits

- **[Brio](https://github.com/Dodzminic/Brio)** by **[@Dodzminic](https://github.com/Dodzminic)** *(GPL-3.0)* — **Sostenuto is forked from Brio**, the Windows desktop version of ReChord. Made with its maintainer's permission.
- **[ReChord](https://github.com/dabestakoh/ReChord)** by **[@dabestakoh](https://github.com/dabestakoh)** *(GPL-3.0)* — **Brio is the PC version of ReChord**, made with its author's permission.
- **[BitChord](https://github.com/kushagrasinghx/BitChord)** by **[Kushagra Singh (`@kushagrasinghx`)](https://github.com/kushagrasinghx)** and [contributors](MAINTAINERS.md) *(GPL-3.0)* — **Code foundation of ReChord** (core architecture, playback, lyrics, AutoMix, Listen Together, and upstream releases).
- **[Mochy Music](https://github.com/realidkroo/Mochy-Music)** by **[@realidkroo](https://github.com/realidkroo)** *(GPL-3.0)* — **Original design inspiration** for the **Vinyl (black)** and **Poster** skin concepts. Upstream credit stays intact.
- **[Auris](https://github.com/OreoMuncher45/Auris)** by **[@OreoMuncher45](https://github.com/OreoMuncher45)** *(GPL-3.0)* — **Behavioral inspiration & adapted components** for the **Audio Fidelity UI & score**, **skeleton loading**, and **startup optimization**.
- **Third-Party Components** — Full third-party copyrights and licenses live in **[NOTICE](NOTICE)**.

## License

Licensed as a whole under **GNU General Public License v3.0 (GPL-3.0)** — see [LICENSE](LICENSE) and [NOTICE](NOTICE).

- **Derivative Work:** Modified from [BitChord](https://github.com/kushagrasinghx/BitChord) (© BitChord / Kushagra Singh & contributors); ReChord changes © 2026 [@dabestakoh](https://github.com/dabestakoh) & contributors; Brio changes © 2026 [@Dodzminic](https://github.com/Dodzminic).
- **Sostenuto:** the Linux desktop fork, modified from Brio; Sostenuto changes © 2026 Brent Tolentino. Modification details are in [NOTICE](NOTICE).
- **Copyleft:** Free to use, study, share, and modify under GPL-3.0 while preserving credits, marking changes, and sharing Corresponding Source under GPL-3.0.
- **No Warranty:** Provided **"as is"**, without warranty of any kind.
- **Independence:** Not affiliated with YouTube, Google, Spotify, Apple, Qobuz, or any music service. Hosts no copyrighted media; users are responsible for local laws and service terms.

## Support

Sostenuto is free and open-source, with no ads and no paywalls. Report bugs or ask questions in the [Sostenuto issue tracker](https://github.com/BrentTolentino/Sostenuto/issues). The upstream projects it builds on also welcome support: [Brio](https://github.com/Dodzminic/Brio) · [ReChord](https://buymeacoffee.com/dabestakoh) · [BitChord](https://github.com/kushagrasinghx/BitChord#support).
