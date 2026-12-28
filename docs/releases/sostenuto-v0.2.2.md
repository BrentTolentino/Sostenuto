# Sostenuto v0.2.2

Sostenuto 0.2.2 makes Local Music easier to browse and keeps Discord up to date with local files. Albums and artists now sort the way you expect, quality is visible at a glance, and your place in Local Music is kept while you look around.

## What's New

- **Quality controls for Local Music.** Sostenuto now reads each local file's actual format, sample rate and bit depth. Use the **Hi-Res** tab or the **All / Lossless / Hi-Res** filter to narrow a view, sort by **Sample rate (highest)** or **Sample rate (lowest)**, and see quality badges in grid view as well as list rows. Artists, albums and folders are grouped by their best or lowest-quality track when you sort by sample rate.
  *Where to find it:* **Local Music** → **Hi-Res** tab, the **All / Lossless / Hi-Res** filter above the list, or the sort menu → **Sample rate (highest)** / **Sample rate (lowest)**. Quality badges appear on song rows and grid tiles under **Local Music** and **Downloads**.
- **Albums and artists in order.** Local songs sorted by **Album** now list albums A–Z and each album's songs in disc and track order, so albums no longer scatter when some files lack a disc tag. **Artists** lists artists A–Z, each artist's albums by release year (undated albums after dated ones, A–Z), and each album's songs in disc and track order. Opened albums and artists use the same order.
  *Where to find it:* **Local Music → Songs** → sort menu → **Album** or **Artist**; **Local Music → Albums**; **Local Music → Artists**; then open any album or artist.
- **Discord presence for every Local Music tab.** Discord Rich Presence now shows the local song you are playing from **Songs**, **Albums**, **Artists**, **Folders**, **Liked** and **Hi-Res**, and stays reliable when Discord briefly rejects an update. Local tracks also include a **Listen on YouTube Music** link when a title is available.
  *Where to find it:* **Settings → Account → Account & integrations → Rich presence**.
- **Your place in Local Music stays put.** Switching tabs, opening an artist, album or folder, or visiting another section and coming back keeps your tab, search, filter and scroll position. Clicking the Local Music tab you are already on returns to its top level.
  *Where to find it:* **Local Music** → switch tabs or leave and return; click the selected tab again to go back to its top level.

## Improvements & Fixes

- **Settings opens compact.** Settings groups start folded each time Settings opens, so the page is quicker to scan. Open a group when you need it, or search to jump straight to a match.
  *Where to find it:* **Settings** → click a group header to open it.
- **One highlighted sidebar row.** Only the page you are actually viewing is highlighted in the sidebar, including Settings and detail pages.
  *Where to find it:* the sidebar on the left.
- **Home starts at the top.** Opening Home or refreshing the feed scrolls back to the top instead of leaving you partway down the page.
  *Where to find it:* the sidebar → **Home**.
- **Saved songs and downloads keep their quality.** Playlists and downloads save each local file's quality details, and existing download records are checked once at startup, so the new sorts and quality filters keep working after a restart.
  *Where to find it:* **Local Music** and **Downloads** → the quality filter and sort menu.

## Install

- **Linux Mint (Ubuntu-based):** add Sostenuto's signed software source once using the steps in [docs/APT_REPO.md](https://github.com/BrentTolentino/Sostenuto/blob/main/docs/APT_REPO.md), then install and update Sostenuto through **Update Manager** or apt. You can also download `Sostenuto-0.2.2-linux-amd64.deb` from the [Sostenuto releases page](https://github.com/BrentTolentino/Sostenuto/releases) and run `sudo apt install ./Sostenuto-0.2.2-linux-amd64.deb`. It needs `libasound2`, which is normally already installed.
- **CachyOS / Arch:** the `sostenuto` AUR package is not published yet while new AUR accounts are closed; use the AppImage for now. The repository's `packaging/aur/PKGBUILD` is refreshed after this release for building it locally.
- **Any Linux desktop (x86_64):** download `Sostenuto-0.2.2-linux-x86_64.AppImage`, make it executable (`chmod +x`), and run it. If it will not start directly on your system, run it with `--appimage-extract-and-run`.
- **From source:** see [SETUP.md](https://github.com/BrentTolentino/Sostenuto/blob/main/SETUP.md).

## Known limits

- **System mixer vs direct device:** the system mixer is never bit-perfect. A direct hardware device works only while that device is free; if PipeWire or PulseAudio is holding it, Sostenuto falls back to the system mixer and labels the path honestly. There is no native PipeWire output in 0.2.2.
- **Wayland desktops:** window placement, raising and focus are best-effort and depend on your desktop.
- **Tray icon:** the tray icon appears only where your desktop provides a system tray. Without one, closing Sostenuto cannot hide it in the tray; it minimizes instead, and Ctrl+Q quits. If your desktop's tray disappears after the icon appears, Sostenuto notices only when the tray controller restarts.
- **Desktop notifications:** Sostenuto 0.2.2 does not send desktop notifications on Linux.
- **Vinyl on tall windows:** **Vinyl** shows the whole record in a normal wide window; in a tall, narrow window the record is still cropped.
- **AUR submission:** the `sostenuto` package is not in the AUR yet while new AUR accounts are closed; use the AppImage for now.
- **Architecture:** Linux x86_64 only in 0.2.2.

> **Tip:** Already using Sostenuto on Linux Mint with the software source? Open **Update Manager** (or run `sudo apt update && sudo apt upgrade`) to receive 0.2.2 through your normal system updates.

## Credits and license

Sostenuto is an independent Linux desktop fork of [Brio](https://github.com/Dodzminic/Brio) by [@Dodzminic](https://github.com/Dodzminic), made with the maintainer's permission. Brio is the Windows desktop version of [ReChord](https://github.com/dabestakoh/ReChord) by [@dabestakoh](https://github.com/dabestakoh), which is itself a fork of [BitChord](https://github.com/kushagrasinghx/BitChord) by Kushagra Singh (@kushagrasinghx). Vinyl and Poster design inspiration comes from [Mochy Music](https://github.com/realidkroo/Mochy-Music); Audio Fidelity UI inspiration comes from [Auris](https://github.com/OreoMuncher45/Auris).

Sostenuto is free software under the **GNU General Public License v3.0 (GPL-3.0)**. You may use, study, share and modify it under the same license. Sostenuto changes © 2026 Brent Tolentino. The full license text and third-party notices are in the repository's `LICENSE` and `NOTICE` files. Sostenuto is not affiliated with YouTube, Google, Spotify or any music service.
