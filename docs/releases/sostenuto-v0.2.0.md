# Sostenuto v0.2.0

Sostenuto 0.2.0 makes it easier to end a listening session on your terms: stop playback after a song you choose, keep liked songs and playlists from your local music, and fold the sidebar into a slim icon rail. It also fixes artist pages and smooths out scrolling, artwork and the Vinyl player.

## What's New

- **Stop after a song you choose.** Pick a song in the queue and playback stops by itself when that song finishes, so the music never cuts off mid-song and you do not have to be at the computer when it ends. Choose the stopping song from the queue header or right-click a song in the queue; change or cancel it from the same place or from the **Stop after** dialog.
  *Where to find it:* the **Queue** button in the player bar → **Stop after…** → choose a song in the **Stop after** dialog; or right-click a song in the queue → **Stop after this track** (**Cancel stop after** clears it).
- **Liked songs and playlists for Local Music.** Give a local song a heart and find it again in the new **Liked** tab, and start a playlist from **Local Music** with **New playlist**. Likes and playlists made this way stay on this computer, even when you are signed in to YouTube Music.
  *Where to find it:* **Local Music** → the heart on a song (then the **Liked** tab); **Local Music** → **New playlist** → type a name in **Playlist name** → **Create playlist**. Local playlists appear in the sidebar and under **On this computer** in a song's **Add to playlist** dialog.
- **A sidebar that folds out of the way.** Fold the sidebar down to a slim icon rail when you want more room for your music, and unfold it whenever you need it. The sidebar glides between the two widths while its rows crossfade in step.
  *Where to find it:* the fold button at the top of the sidebar (**Hide sidebar**); on the slim rail, **Show sidebar** brings the full column back.

## Improvements & Fixes

- **Artist pages open reliably.** Choosing an artist from the full player, or opening an artist from search or your library, now shows the artist page instead of an error.
- **Linux Mint updates through the system updater.** Stable Sostenuto releases are now published to Sostenuto's own signed software source for Linux Mint, so once that source is added, new versions arrive through Mint Update Manager and `sudo apt upgrade` like other system updates.
  *Where to find it:* add the source once using the steps in [docs/APT_REPO.md](https://github.com/BrentTolentino/Sostenuto/blob/main/docs/APT_REPO.md); after that, **Update Manager** or `sudo apt update && sudo apt upgrade` offers 0.2.0 and later versions.
- **The whole record in Vinyl.** The **Vinyl** player style now shows the complete record instead of cutting off its edge in wide windows.
  *Where to find it:* **Settings → Appearance → Player style → Vinyl**.
- **Scrollbars where you need them.** Long pages, shelves, dialogs and the queue now show a slim scrollbar that brightens under the mouse; shelf scrollbars fade away when you stop moving them.
  *Where to find it:* scroll any long page or dialog, such as **Local Music**, **Queue** or **Settings**.
- **Open the full player from the player bar.** Click the player bar to open the full now playing view; its buttons and sliders keep their own actions.
  *Where to find it:* click the player bar.
- **Artwork keeps up with the music.** The cover in the player bar changes straight away when the next song starts, and large Local Music grids stay smooth while their covers load.
- **Discord presence named Sostenuto.** When you share what you are playing on Discord, the activity now shows **Sostenuto**.
  *Where to find it:* **Settings → Account → Account & integrations → Rich presence**.

## Install

- **Linux Mint (Ubuntu-based):** add Sostenuto's signed software source once using the steps in [docs/APT_REPO.md](https://github.com/BrentTolentino/Sostenuto/blob/main/docs/APT_REPO.md), then install and update Sostenuto through **Update Manager** or apt. You can also download `Sostenuto-0.2.0-linux-amd64.deb` from the [Sostenuto releases page](https://github.com/BrentTolentino/Sostenuto/releases) and run `sudo apt install ./Sostenuto-0.2.0-linux-amd64.deb`. It needs `libasound2`, which is normally already installed.
- **CachyOS / Arch:** the `sostenuto` AUR package is not published yet while new AUR accounts are closed; use the AppImage for now. The repository's `packaging/aur/PKGBUILD` is refreshed after this release for building it locally.
- **Any Linux desktop (x86_64):** download `Sostenuto-0.2.0-linux-x86_64.AppImage`, make it executable (`chmod +x`), and run it. If it will not start directly on your system, run it with `--appimage-extract-and-run`.
- **From source:** see [SETUP.md](https://github.com/BrentTolentino/Sostenuto/blob/main/SETUP.md).

## Known limits

- **System mixer vs direct device:** the system mixer is never bit-perfect. A direct hardware device works only while that device is free; if PipeWire or PulseAudio is holding it, Sostenuto falls back to the system mixer and labels the path honestly. There is no native PipeWire output in 0.2.0.
- **Wayland desktops:** window placement, raising and focus are best-effort and depend on your desktop.
- **Tray icon:** the tray icon appears only where your desktop provides a system tray. Without one, closing Sostenuto cannot hide it in the tray; it minimizes instead, and Ctrl+Q quits. If your desktop's tray disappears after the icon appears, Sostenuto notices only when the tray controller restarts.
- **Desktop notifications:** Sostenuto 0.2.0 does not send desktop notifications on Linux.
- **Vinyl on tall windows:** **Vinyl** shows the whole record in a normal wide window; in a tall, narrow window the record is still cropped.
- **AUR submission:** the `sostenuto` package is not in the AUR yet while new AUR accounts are closed; use the AppImage for now.
- **Architecture:** Linux x86_64 only in 0.2.0.

> **Tip:** Already on 0.1.0 on Linux Mint and using Sostenuto's software source? Open **Update Manager** (or run `sudo apt update && sudo apt upgrade`) to receive 0.2.0 through your normal system updates.

## Credits and license

Sostenuto is an independent Linux desktop fork of [Brio](https://github.com/Dodzminic/Brio) by [@Dodzminic](https://github.com/Dodzminic), made with the maintainer's permission. Brio is the Windows desktop version of [ReChord](https://github.com/dabestakoh/ReChord) by [@dabestakoh](https://github.com/dabestakoh), which is itself a fork of [BitChord](https://github.com/kushagrasinghx/BitChord) by Kushagra Singh (@kushagrasinghx). Vinyl and Poster design inspiration comes from [Mochy Music](https://github.com/realidkroo/Mochy-Music); Audio Fidelity UI inspiration comes from [Auris](https://github.com/OreoMuncher45/Auris).

Sostenuto is free software under the **GNU General Public License v3.0 (GPL-3.0)**. You may use, study, share and modify it under the same license. Sostenuto changes © 2026 Brent Tolentino. The full license text and third-party notices are in the repository's `LICENSE` and `NOTICE` files. Sostenuto is not affiliated with YouTube, Google, Spotify or any music service.
