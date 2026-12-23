# Sostenuto v0.1.0

Sostenuto 0.1.0 is the first Linux desktop release: a music player for Linux Mint and CachyOS, forked from Brio, with YouTube Music, local Hi-Res files, lyrics, AutoMix and Listen Together. Playback goes through your desktop's sound mixer or straight to a free audio device, and the Fidelity screen always tells you plainly whether the music stayed bit-perfect.

## What's New

- **Sostenuto arrives on Linux Mint and CachyOS.** A native desktop window with its own icon, menu entry, full screen, a single-instance window that raises when launched again, and your desktop's media controls and media keys.
- **Your music in one place.** Stream YouTube Music and play local Hi-Res files, CUE sheets and M3U8/PLS playlists. Downloads go to a `Sostenuto` folder inside your Music folder (by default `~/Music/Sostenuto`), and your existing music files are only read, never changed.
  *Where to find it:* **Settings → Local Music → Local music folder** (also **Use all audio folders** and **Filter non-music audio**); **Settings → Downloads** chooses **Standard**, **High** or **Lossless** quality.
- **Sound you can trust.** Choose **System default** for your desktop's sound mixer, or pick a direct output device to send the song straight to that hardware. The **Fidelity & audio pipeline** screen gives a plain **BIT-PERFECT Yes** or **No** and shows the sound path plus what changes the sound when the answer is No: volume below 100%, the equalizer or other effects switched on, volume leveling, or a lossy source. The system mixer is never reported as bit-perfect.
  *Where to find it:* **Settings → Audio output → Output device**; then **Fidelity & audio pipeline** in that dialog.
- **Output precision.** Choose **16-bit PCM** or **32-bit float**; the subtitle says what is actually playing.
  *Where to find it:* **Settings → Output precision**.
- **Shape the sound.** Equalizer, ReplayGain, Normalize volume, Prevent clipping, Crossfade, Automix [BETA], Skip silence, Spatial audio, plus desktop playback choices such as Autoplay, Shuffle, Repeat, Playback speed and Sleep timer.
  *Where to find it:* **Settings → Playback** (Equalizer, ReplayGain, Normalize volume, Prevent clipping, Crossfade, Automix [BETA], Skip silence, Spatial audio) and **Settings → Desktop playback** (Autoplay, Shuffle, Repeat, Playback speed, Sleep timer).
- **Lyrics and player styles.** Synced lyrics with translation, and player looks including **Classic**, **Vinyl** and **Poster**, each with a **Lyrics effect** choice.
  *Where to find it:* **Settings → Lyrics → Synced lyrics** and **Settings → Lyrics → Translation language**; **Settings → Appearance → Player style**.
- **Listen Together.** Start a party, share a **Party code** of six letters or digits with friends, join one with a code, and leave whenever you like.
  *Where to find it:* **Settings → Listen together → Listen together** → **Create a party** or **Join a party**; **Party code** (**Six letters or digits**); **Leave the party** ends it.
- **Desktop life built for Linux.** A system tray icon with playback controls where your desktop provides a tray, a mini player with **Glass**, **Card** and **Vinyl** looks, and your choice of what closing the window does. The close prompt "Keep the music playing?" offers **Keep playing**, **Quit** and **Remember my choice (change it in Settings)**. Press **?** for the full **Keyboard shortcuts** list (Space for Play / pause, F11 for Full screen, Ctrl+Q to Quit Sostenuto, and more).
  *Where to find it:* **Settings → Miscellaneous → Tray icon**, **Mini player**, **Mini player look** and **When you close the window**.
- **Account and integrations.** Discord rich presence, Last.fm and ListenBrainz.
  *Where to find it:* **Settings → Account → Account & integrations**.
- **Updates straight from Sostenuto's own releases.** At launch Sostenuto checks its own GitHub releases. When a newer version is out, the **Update available** dialog shows what's new with **Download**, **Skip this version** and **Remind me later**. On Linux, **Download** opens the Sostenuto release page in your browser; it never downloads or runs an installer in place, so updates arrive through your package manager or by downloading the new AppImage.
  *Where to find it:* the **Update available** dialog at launch; the version and links (**GitHub**, **Report a bug**, **Buy me a coffee**, **Licenses**) sit at the foot of **Settings**.

## Improvements & Fixes

- **Linux audio labels match reality.** The output screen names the sound path actually in use, and the system mixer never claims to be bit-perfect.
- **Your desktop folders are respected.** Sostenuto follows your desktop's Music and Downloads folder settings (falling back to `~/Music` and `~/Downloads`), never modifies existing music files, and keeps downloads inside `<Music folder>/Sostenuto`.
- **First release.** Sostenuto 0.1.0 brings the desktop player to Linux Mint and CachyOS with Linux-specific sound, window, tray, media-control and folder behavior.

## Install

- **Linux Mint (Ubuntu-based):** download `Sostenuto-0.1.0-linux-amd64.deb` from the [Sostenuto releases page](https://github.com/BrentTolentino/Sostenuto/releases) and run `sudo apt install ./Sostenuto-0.1.0-linux-amd64.deb`. It needs `libasound2`, which is normally already installed.
- **CachyOS / Arch:** the `sostenuto` package is being submitted to the AUR after this release; once available, install it from the AUR, or use the AppImage now. The repository includes `packaging/aur/PKGBUILD` for building it locally.
- **Any Linux desktop (x86_64):** download `Sostenuto-0.1.0-linux-x86_64.AppImage`, make it executable (`chmod +x`), and run it. If it will not start directly on your system, run it with `--appimage-extract-and-run`.
- **From source:** see [SETUP.md](../../SETUP.md).

## Known limits

- **System mixer vs direct device:** the system mixer is never bit-perfect. A direct hardware device works only while that device is free; if PipeWire or PulseAudio is holding it, Sostenuto falls back to the system mixer and labels the path honestly. There is no native PipeWire output in 0.1.0.
- **Wayland desktops:** window placement, raising and focus are best-effort and depend on your desktop.
- **Tray icon:** the tray icon appears only where your desktop provides a system tray. Without one, closing Sostenuto cannot hide it in the tray; it minimizes instead, and Ctrl+Q quits. If your desktop's tray disappears after the icon appears, Sostenuto notices only when the tray controller restarts.
- **Desktop notifications:** Sostenuto 0.1.0 does not send desktop notifications on Linux.
- **AUR submission:** the AUR package `sostenuto` is submitted after the GitHub release; until then use the AppImage, `.deb`, or build from source.
- **Architecture:** Linux x86_64 only in 0.1.0.

> **Tip:** While a song is playing, open **Settings → Audio output → Output device → Fidelity & audio pipeline** to see the exact path your sound is taking and why it is (or is not) bit-perfect.

## Credits and license

Sostenuto is an independent Linux desktop fork of [Brio](https://github.com/Dodzminic/Brio) by [@Dodzminic](https://github.com/Dodzminic), made with the maintainer's permission. Brio is the Windows desktop version of [ReChord](https://github.com/dabestakoh/ReChord) by [@dabestakoh](https://github.com/dabestakoh), which is itself a fork of [BitChord](https://github.com/kushagrasinghx/BitChord) by Kushagra Singh (@kushagrasinghx). Vinyl and Poster design inspiration comes from [Mochy Music](https://github.com/realidkroo/Mochy-Music); Audio Fidelity UI inspiration comes from [Auris](https://github.com/OreoMuncher45/Auris).

Sostenuto is free software under the **GNU General Public License v3.0 (GPL-3.0)**. You may use, study, share and modify it under the same license. Sostenuto changes © 2026 Brent Tolentino. The full license text and third-party notices are in the repository's `LICENSE` and `NOTICE` files. Sostenuto is not affiliated with YouTube, Google, Spotify or any music service.
