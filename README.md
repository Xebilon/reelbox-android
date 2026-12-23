# StreamMe for Android

*Your world. Your next obsession.*

Private IPTV player for Android phones, tablets and TV boxes. Not for the Play Store: you install it yourself.

* The interface is the same StreamMe page you use on a PC (`web/Reelbox.html`), shown inside the app.
* Videos and live TV play in a native full-screen player with two engines:
  * **ExoPlayer** (Google's Media3) with FFmpeg audio decoders: Dolby Digital (AC-3), Dolby Digital Plus (E-AC-3), DTS and TrueHD work on every device.
  * **VLC** (libVLC): used for AVI, WMV, FLV and as an automatic fallback when ExoPlayer can't play something.
  The player switches engine by itself if one fails, and the **ExoPlayer / VLC** button switches it by hand.
* No CORS or `http://` limits: the app talks to your provider's server directly.
* **Picture-in-picture**: the PiP button in the player (or the Home button on a phone/tablet while something plays)
  shrinks the video to a small window that keeps playing. Close the small window to stop.
* **Live TV**: programme guide (now / next) under every channel, a **TV Guide** page, a channel list inside the player,
  number keys jump to a channel, a key/button to go back to the previous channel, and **Replay** of past programmes
  on channels your provider records.
* **Categories**: one Categories button with search, country groups, pinned favorites and hidden categories.
  An optional PIN (Settings) locks adult categories.
* **Tidy library**: provider clutter ("SE - ", "[4K]", "MULTI-SUB") is moved out of titles into small badges, and the same
  title in several languages/qualities becomes one card; you pick the version (shown with its full provider name) when you play.
* **Home**: rotating banner, Continue watching (with the next episode), On now, Because you watched…, Top rated, genre rows
  that join the same genre across languages, and the background follows the poster you're on.
* **Details**: trailer button, cast, versions, More like this.
* **Search**: filters (Movies / Series / Channels), recent searches, tolerant of typos, voice search on remotes with a microphone.
* **Player**: picture fit (fit / zoom / stretch), speed, sleep timer, Start over on recorded channels, remembers your audio and
  subtitle language, subtitle size and background, double-tap to skip and swipe for volume / brightness on phones.
* **Profiles** (kids profiles show only children's categories), **backup & restore** to a file, **programme reminders**
  (a notification a minute before), **backup server addresses**, a note before your subscription ends,
  a clear "too many connections" message, **text size** for TV screens, and **updates from inside the app**
  (Settings → Check for updates, or the note on Home).

## Getting the APK

Every push to `main` builds the app on GitHub (Actions tab, about 5–10 minutes).
The finished APK appears under **Releases** → newest "StreamMe build N" → `StreamMe-N.apk`.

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
The app was called Reelbox before; StreamMe installs over it and keeps everything (same app ID, `app.reelbox`).

## Remote control

| Where | Key | Does |
|---|---|---|
| Browsing | ↑ ↓ ← → | move between menus, posters and buttons |
| Browsing | OK | open / play |
| Browsing | Back | close pop-up → go back a page → exit |
| Player (movies) | ← / → | back / forward 10 s |
| Player (movies) | OK | show controls |
| Player (live TV) | ↑ / ↓, CH+ / CH− | previous / next channel |
| Player (live TV) | OK or ← | channel list (with what's on now); → or Back closes it |
| Player (live TV) | → | show controls (PiP, audio, subtitles, engine) |
| Player (live TV) | 0–9 | jump to that channel number |
| Player (live TV) | Last / Recall key | back to the previous channel (also a button in the controls) |
| Player (live TV) | Guide / Info | channel list / what's on now and next |
| Browsing | 0–9 | jump to that channel number |
| Player | Play/Pause, ⏪ ⏩ | as labeled (⏪ ⏩ jump 30 s) |

## Debugging

The app allows remote debugging of its web page: connect the device with USB debugging on, open
`chrome://inspect` in Chrome on a PC, and pick "StreamMe". The console shows the same `[player]` messages as on a PC.
