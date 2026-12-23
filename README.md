# Reelbox for Android

Private IPTV player for Android phones, tablets and TV boxes. Not for the Play Store: you install it yourself.

* The interface is the same Reelbox page you use on a PC (`web/Reelbox.html`), shown inside the app.
* Videos and live TV play in a native full-screen player with two engines:
  * **ExoPlayer** (Google's Media3) with FFmpeg audio decoders: Dolby Digital (AC-3), Dolby Digital Plus (E-AC-3), DTS and TrueHD work on every device.
  * **VLC** (libVLC): used for AVI, WMV, FLV and as an automatic fallback when ExoPlayer can't play something.
  The player switches engine by itself if one fails, and the **ExoPlayer / VLC** button switches it by hand.
* No CORS or `http://` limits: the app talks to your provider's server directly.

## Getting the APK

Every push to `main` builds the app on GitHub (Actions tab, about 5–10 minutes).
The finished APK appears under **Releases** → newest "Reelbox build N" → `Reelbox-N.apk`.

## Installing

**Phone / tablet:** open the Releases page on the device (signed in to GitHub), download the APK, tap it,
and allow "Install unknown apps" for your browser when Android asks.

**TV box / Fire TV:**
* Easiest: install the free **Downloader** app (by AFTVnews) on the box, enter the APK's download link, install.
  For a private repository, first download the APK on a phone or PC and send it with **Send Files to TV**, a USB stick,
  or a shared folder.
* Allow installing from that app: Settings → Device Preferences → Security → Unknown sources (Android TV) or
  Settings → My Fire TV → Developer options → Install unknown apps (Fire TV).

New builds install over the old one and keep your login, favorites and history (same signing key every build).

## Remote control

| Where | Key | Does |
|---|---|---|
| Browsing | ↑ ↓ ← → | move between menus, posters and buttons |
| Browsing | OK | open / play |
| Browsing | Back | close pop-up → go back a page → exit |
| Player (movies) | ← / → | back / forward 10 s |
| Player (live TV) | ↑ / ↓, CH+ / CH− | previous / next channel |
| Player | OK | show controls |
| Player | Play/Pause, ⏪ ⏩ | as labeled (⏪ ⏩ jump 30 s) |

## Debugging

The app allows remote debugging of its web page: connect the device with USB debugging on, open
`chrome://inspect` in Chrome on a PC, and pick "Reelbox". The console shows the same `[player]` messages as on a PC.
