<div align="center">

<img src="docs/screenshots/login.jpg" alt="StreamMe sign-in screen" width="260">

# StreamMe

**Your world. Your next obsession.**

A fast, good-looking IPTV player for Android phones, tablets and TV boxes, and for the desktop browser.<br>
It works with any provider that uses the **Xtream Codes API**, or with a plain **M3U playlist**.

[![Build](https://github.com/Xebilon/reelbox-android/actions/workflows/build.yml/badge.svg)](https://github.com/Xebilon/reelbox-android/actions/workflows/build.yml)
[![Latest release](https://img.shields.io/github/v/release/Xebilon/reelbox-android?label=download&color=ef2d56)](https://github.com/Xebilon/reelbox-android/releases/latest)
![Android 6.0+](https://img.shields.io/badge/Android-6.0%2B-3ddc84)
![Android TV](https://img.shields.io/badge/Android%20TV-ready-555)

</div>

> [!IMPORTANT]
> StreamMe is a player only. It contains no channels, films or series, and it is not linked to any provider.
> You sign in with a subscription you already have. Only use it with content you have the right to watch.

---

## Contents

- [Screenshots](#screenshots)
- [Features](#features)
- [Works with any provider](#works-with-any-provider)
- [Install](#install)
- [First start](#first-start)
- [Remote control and touch](#remote-control-and-touch)
- [Settings](#settings)
- [Privacy](#privacy)
- [Troubleshooting](#troubleshooting)
- [Desktop version](#desktop-version)
- [Building from source](#building-from-source)
- [How it is built](#how-it-is-built)

## Screenshots

| Home | Details |
|---|---|
| ![Home with a featured title and Continue watching](docs/screenshots/home.jpg) | ![Series details with seasons and episodes](docs/screenshots/details.jpg) |
| **TV Guide** | **Live TV** |
| ![TV Guide grid with programmes and recordings](docs/screenshots/guide.jpg) | ![Live TV with channel list, now and next](docs/screenshots/live.jpg) |

<p align="center"><img src="docs/screenshots/phone.jpg" alt="StreamMe on a phone" width="240">&nbsp;&nbsp;<img src="docs/screenshots/phone-panel.jpg" alt="The profile panel on a phone" width="240"><br><sub>On a phone: bottom tabs, with your profile as the last tab</sub></p>

<sub>Screenshots use a demo server with made-up titles and channel names.</sub>

## Features

### A tidy library
- **One card per title.** The same film in several languages or qualities becomes one card. The app groups versions by their TMDB ID first and by cleaned-up title and year second, so a Swedish and an English upload of the same film end up together, and two different films with the same name stay apart.
- **Full names kept.** When you press Play you choose the version, and each one shows the provider's full name with badges such as *4K*, *Swedish speech*, *Swedish subtitles*, *Cinema recording* or *Netflix*. You can also play your preferred version straight away.
- **Fix it yourself.** If two titles were joined by mistake, press *Not the same movie?*. If one was missed, press *Same movie as…*.
- **Clean titles.** Provider clutter such as `SE -`, `[4K]`, `(FHD)`, `MULTI-SUB` or names in capitals after the year moves out of the title and into badges.
- **Collections and "More like this".** Film series (*Alien*, *Toy Story*…) get their own row, in order. *More like this* uses genres, categories and year, and shows something different each time.
- **People.** Details pages show *More with…* rows for the director and the cast, and search finds titles by actor or director.

### Finding something to watch
- **Customize Home:** hide rows or change their order, for each profile.
- Home with a rotating banner, **Continue watching** (including the next episode), **On now**, **Because you watched…**, **New episodes**, **Top rated**, **From Netflix / Disney+ / Apple TV+…** and genre rows.
- **Filters** on Movies and Series: language (Swedish speech, Swedish subtitles, Nordic, English), quality, decade, rating, streaming service and *not watched yet*.
- **Surprise me** picks a well-rated title you haven't seen, leaning towards the genres you watch most.
- **Search** that tolerates typos, remembers recent searches, matches original titles and supports **voice search** on remotes with a microphone.
- Hold or right-click any poster for **My List**, **Mark as watched**, **Hide this title** and more.

### Live TV
- **One row per channel:** "TV 6", "TV 6 HD" and "TV 6 HEVC" become one row that plays the best version (HEVC first on devices that decode it in hardware). Pick another version from the channel's menu, and StreamMe remembers it.
- **A guide for every version:** a version without guide info borrows the guide of a version that has it.
- **Your own channel lists** (Sport, News…) next to Favorites, in your own order. Inside a list, the number keys and channel up/down follow the list.
- **Now and next** under every channel, plus a full **TV Guide** (grid or list) that you can scroll back three days and forward a day.
- **Search the guide** ("football") across your favourite channels and the category you are in.
- **Replay and Start over** on channels your provider records (timeshift).
- **Reminders:** a notification a minute before a programme starts.
- In the player: a channel list, number keys to jump to a channel, and a button to go back to the last channel.
- **Choose your countries:** with a big provider (tens of thousands of channels), pick the countries you watch once, and the rest stays out of Live TV, the guide and search. The app reads countries from category names such as "SWEDEN HD", "UK | News" or "|DE| Sport", and from channel names such as "SWE| TV4".
- Categories with search, country groups, pins and hidden categories.

### A proper player
- Two engines: **ExoPlayer** (Media3, with FFmpeg audio) for Dolby Digital, Dolby Digital Plus, DTS and TrueHD, and **VLC** for AVI, WMV, FLV and anything else. If one engine fails, the app switches to the other by itself.
- **Picture-in-picture**, picture fit (fit, zoom or stretch), speed, sleep timer and subtitle size and background.
- **Sound and subtitle sync** in 0.1-second steps, remembered per channel, film and series.
- **Touch lock** so pockets and kids can't pause or skip, and **stream info** (picture size, codecs, sound, bitrate).
- Remembers your **audio and subtitle language**.
- Sound and picture badges on details pages: *4K*, *HDR*, *HEVC*, *5.1*, *Dolby*.
- On phones: double-tap to skip, and swipe for volume and brightness.
- **Sound with the screen off** (off unless you turn it on): the sound keeps playing with the screen off or in another app, with lock-screen and Bluetooth headphone controls.

### Downloads (phones and tablets)
- Save films and episodes to watch without a connection, with progress on a Downloads page and in Android's notifications.
- One download at a time, because most accounts allow one stream. Wi-Fi only unless you allow mobile data.
- A downloaded title plays from the file, even when you start it from its normal page.

### For the whole household
- **Profiles** with their own My List, history and categories. **Kids profiles** show children's categories only.
- **Parental PIN** for adult and other locked categories. Adult categories are found automatically.
- **New-episode notifications** for series you follow or have watched.
- **Backup and restore** of profiles, lists, history and settings to a file.
- **English and Swedish** interface (follows the device language, or choose in Settings).
- **Text size** for TV screens across the room.

### Light on data
- Posters and backgrounds load in the size each spot needs, not the full-size originals many providers link to.
- **Mobile data saver:** on mobile data, Full HD comes before 4K, you're asked before a 4K film, and pictures get smaller still.

### Fast with big libraries
- Tested with 18,000+ channels and 50,000 films and series. Worked-out titles are saved with the library, so the app opens quickly, and background updates run in small steps so the screen never freezes.

### Built for real-world providers
- **Backup server addresses:** if the main address stops answering, the app switches by itself.
- **One stream at a time:** on accounts with a single connection, the app closes the old stream before opening the next, so zapping does not trigger "too many connections".
- A clear message when your account is busy on another device, and a note a few days before your subscription ends.
- **Secure connection (https)** when your server offers it.
- Uses the provider's **clock**, so the guide and progress bars are right even when the server's time zone is off.
- **Updates from inside the app:** it checks every time you open it and shows what's new before you install.
- **Copy diagnostics:** a short report for when something doesn't work, without passwords, user names or server addresses.

## Works with any provider

Providers fill in the Xtream API in very different ways. StreamMe reads what is there and does not depend on any one layout:

| What the app looks for | How it copes |
|---|---|
| TMDB ID | Reads `tmdb`, `tmdb_id`, `tmdbId` and similar fields, or a themoviedb.org link. Without one, titles are grouped by cleaned-up name and year. |
| Lists such as genres, cast and backdrops | Accepts real lists, JSON text, `"['a', 'b']"` text or comma-separated text. |
| Language and quality | Read from prefixes (`EN -`, `SE -`, `NF -`, `4K-SC -`), brackets and notes such as *(Svenskt Tal)* or *(Svensk Text)*, and from category names. |
| Genres | Taken from the list when present. Otherwise the app learns them quietly in the background, one title at a time. |
| Clock and time zone | Taken from `server_info`, so the guide does not drift. |
| Missing fields | Everything is optional. Missing posters, plots or guides simply aren't shown. |

Plain M3U playlists work too (*Open an M3U file* on the sign-in screen). Categories come from the playlist's groups.

## Install

Every change to `main` builds a new APK automatically.
Download the newest `StreamMe-N.apk` from **[Releases](https://github.com/Xebilon/reelbox-android/releases/latest)**.

**Phone or tablet**
1. Open the Releases page on the device and download the APK.
2. Open it. When Android asks, allow your browser to *install unknown apps*.

**Android TV, Google TV or Fire TV**
1. Install the free **Downloader** app on the box (from the Play Store or Amazon Appstore).
2. Enter the APK's download link from the Releases page and install it.
3. If asked, allow installs from Downloader: *Settings → Device Preferences → Security → Unknown sources* (Android TV) or *Settings → My Fire TV → Developer options → Install unknown apps* (Fire TV).

You can also copy the APK to the box with a USB stick or an app such as *Send Files to TV*.

**Updating:** the app checks for a new build every time you open it and shows what's new, with *Install now* or *Later*. You can also use Settings → *Check for updates*. New builds install over the old one and keep your sign-in, lists and history.

**What's new:** every release lists its changes, and the full history is in [CHANGELOG.md](CHANGELOG.md).

## First start

1. Enter the **server address**, **username** and **password** from your provider.<br>
   Tip: you can paste your full playlist link (the one with `get.php?username=…`) into *Server*, and the rest fills in by itself.
2. The first sign-in builds your library. Big libraries (50,000+ titles) take a few seconds. After that the app opens straight away and refreshes in the background.
3. With a very big channel list, the app asks once which countries you watch.
4. Optional: in **Settings → Versions**, choose your preferred language and quality, and whether the app should ask or just play.

**Where things are:** on a phone held upright, your profile is the last tab at the bottom. Everywhere else it's the round button at the top right. Both open a panel with your profiles, account, Downloads and Settings.

## Remote control and touch

| Where | Key | What it does |
|---|---|---|
| Anywhere | ↑ ↓ ← → / OK | Move / open or play |
| Anywhere | Back | Close a pop-up, go back a page, then exit |
| Posters | Menu key | My List, Mark as watched, Hide, Versions |
| Channels | Menu key | Watch, Favorites, Add to a list, Versions |
| Browsing | 0–9 | Jump to that channel number |
| Film or episode | ← / → | Back / forward 10 seconds |
| Film or episode | ⏪ / ⏩ | Back / forward 30 seconds |
| Live TV | ↑ ↓ or CH+ / CH− | Previous / next channel |
| Live TV | OK or ← | Channel list with what's on now |
| Live TV | → | Player controls (picture-in-picture, audio, subtitles, options) |
| Live TV | 0–9 | Jump to a channel number |
| Live TV | Last / Recall | Back to the previous channel |
| Live TV | Guide / Info | Channel list / now and next |

**Touch:** tap to show the controls, double-tap left or right to skip, swipe on the left half for brightness and on the right half for volume. Long-press a poster or a channel for its menu. The lock button in the player locks the screen; hold the lock to unlock.

## Settings

| Section | What you can change |
|---|---|
| Live TV stream format | Automatic (HLS with MPEG-TS fallback), HLS or MPEG-TS |
| Subtitles | Size and background |
| Versions | Ask or play my preferred version; preferred language and quality; one card per title or every version separately; show hidden titles again |
| When StreamMe starts | Home, last channel or Continue watching |
| Channel countries | The countries whose channels you see |
| Channel versions | Automatic, HD first, HEVC first, or every version separately |
| Home screen | Show, hide and order the rows on Home |
| Sound with the screen off | Off or on (phones and tablets) |
| Downloads | Allow downloads over mobile data |
| Mobile data saver | On or off |
| Interface language | Automatic, English or Svenska |
| Text size | Small to extra large |
| Backup server addresses | Extra addresses from your provider, one per line |
| Secure connection | Shown when your server offers https |
| Backup | Save to a file or restore from one |
| Parental lock | Set, change or remove the PIN |
| Storage | Space used by the library, pictures and downloads; clear the picture cache |
| Help | Copy diagnostics |
| Watch history | Clear it |

Settings open from the profile panel. Profiles (and each profile's preferred version) are managed there too.

## Privacy

- Your sign-in, lists, history and settings are stored **only on your device**.
- The app talks to **your provider's server** and loads the poster and backdrop images that the provider's data points to. Nothing else.
- No accounts, no analytics, no ads, no tracking.
- *Backup* writes a file that you control. It contains your sign-in details, so keep it private.
- Downloads are stored in the app's own folder on the device and are deleted with the app.
- *Copy diagnostics* only copies text to your clipboard. Nothing is sent anywhere, and stream links lose their user name, password and server address.

## Troubleshooting

<details>
<summary><b>"Your account is busy" / too many connections</b></summary>

Your subscription allows a limited number of streams at once (often one). Stop playback on other devices or apps, wait a few seconds and press *Try again*.
</details>

<details>
<summary><b>A channel or film won't start</b></summary>

The player tries the other engine by itself. You can also switch engine yourself (the player's options button → *Player engine*) or choose *Open in VLC*. If nothing plays, the stream may be offline at the provider.
</details>

<details>
<summary><b>Two different titles were merged, or one wasn't</b></summary>

Open the title and press *Not the same movie?* to split it, or *Same movie as…* to join it with another. Your fix is remembered. To turn merging off completely: *Settings → Versions → Every version separately*.
</details>

<details>
<summary><b>The sound or the subtitles are out of sync</b></summary>

In the player, open the options and choose *Sound sync* or *Subtitle sync*. Each step moves it 0.1 seconds. The setting is remembered for that channel, film or series.
</details>

<details>
<summary><b>The TV Guide is empty for some channels</b></summary>

The guide comes from your provider. Channels without guide data show *No programme info*, and can still be watched.
</details>

<details>
<summary><b>New-episode notifications don't arrive</b></summary>

Allow notifications for StreamMe in Android's settings, and keep battery optimisation off for the app on boxes that close background apps aggressively.
</details>

<details>
<summary><b>A download doesn't start</b></summary>

Downloads use Wi-Fi unless you allow mobile data in Settings → Downloads. If your account allows one stream, a download and streaming can't run at the same time.
</details>

<details>
<summary><b>Something else doesn't work</b></summary>

Open Settings → Help → *Copy diagnostics* and send the report along with a description or a screenshot.
</details>

<details>
<summary><b>Debugging the interface</b></summary>

The app allows remote debugging of its web page. Connect the device with USB debugging on, open `chrome://inspect` in Chrome on a computer and choose *StreamMe*.
</details>

## Desktop version

`web/Reelbox.html` is the whole interface in one file. Open it in **Chrome** or **Edge** on a computer and sign in. Browsers have some limits that the Android app doesn't:

- Many providers block requests from web pages (CORS). If sign-in fails, use *Open an M3U file*.
- Browsers can't play every format. AVI and some Dolby or DTS sound need *Open in VLC* (Edge on Windows plays more than Chrome).
- `http://` streams can't be played from an `https://` page, so open the file locally.

## Building from source

Requirements: **JDK 17** and the **Android SDK** (or Android Studio).

```bash
git clone https://github.com/Xebilon/reelbox-android.git
cd reelbox-android
gradle :app:assembleRelease        # Gradle 8.14
# → app/build/outputs/apk/release/app-release.apk
```

GitHub Actions builds every push to `main` (`.github/workflows/build.yml`) and publishes it as a release, with the text from `RELEASE_NOTES.md` as its "What's new". Pushes to `dev` only check that the code compiles (`check.yml`). The version number is the build number, so each build installs over the previous one.

> [!NOTE]
> The signing key is in the repository on purpose, so that every build, whoever builds it, can update an installed copy. It is only suitable for a sideloaded app. Use your own key if you publish a fork.

## How it is built

```
web/Reelbox.html          The interface: one HTML file (library, Home, guide, settings, profiles).
                          Also runs on its own in a desktop browser.
app/src/main/java/app/reelbox/
  MainActivity.kt         WebView that shows the interface, plus the bridge the page calls
                          (play, voice search, files, reminders, updates, episodes, language)
  PlayerActivity.kt       Full-screen player: controls, channel list, guide card, PiP, gestures
  Engines.kt              ExoPlayer and VLC behind one interface, with automatic fallback
  Epg.kt                  Programme guide for the player, and the provider's clock
  Episodes.kt             Background check for new episodes (JobScheduler, every 12 hours)
  Reminders.kt            Programme reminders (AlarmManager + notification)
  Downloads.kt            Downloads to watch offline (Android's DownloadManager, one at a time)
  PlaybackService.kt      Sound with the screen off: media notification, lock-screen and headphone controls
  Diag.kt                 Device facts and a short error log for "Copy diagnostics"
  Lang.kt                 English / Swedish texts for the native screens
  Util.kt                 Small helpers (open in another app, etc.)
```

| Part | Technology |
|---|---|
| Interface | Plain HTML, CSS and JavaScript in one file, no framework. Library cached in IndexedDB. Lazy-loaded rows for libraries with 50,000+ titles. |
| Native app | Kotlin, minSdk 23 (Android 6.0), targetSdk 35 |
| Playback | AndroidX Media3 ExoPlayer 1.9 with the Jellyfin FFmpeg audio decoder, and libVLC 3.7. MediaSession from AndroidX Media for lock-screen controls |
| Build | Gradle 8.14, Android Gradle Plugin 8.13, Kotlin 2.2, GitHub Actions |

The app ID is still `app.reelbox` from the project's first name. That keeps updates working for everyone who installed an early build.
