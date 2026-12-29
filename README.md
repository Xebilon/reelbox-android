<div align="center">

<img src="docs/screenshots/login.jpg" alt="StreamMe sign-in screen" width="260">

# StreamMe

**Your world. Your next obsession.**

A fast, good-looking IPTV player for Android phones, tablets and TV boxes, and for the desktop browser.<br>
It works with any provider that uses the **Xtream Codes API**, or with a plain **M3U playlist**.

[![Build](https://github.com/Xebilon/reelbox-android/actions/workflows/build.yml/badge.svg)](https://github.com/Xebilon/reelbox-android/actions/workflows/build.yml)
[![Latest release](https://img.shields.io/github/v/release/Xebilon/reelbox-android?label=download&display_name=release&color=ef2d56)](https://github.com/Xebilon/reelbox-android/releases/latest)
![Android 6.0+](https://img.shields.io/badge/Android-6.0%2B-3ddc84)
![Android TV](https://img.shields.io/badge/Android%20TV-ready-555)

</div>

> [!IMPORTANT]
> **StreamMe is a player only.** It has no channels, films, series, playlists or guides of its own. It doesn't host, sell, link to or recommend any content or provider, and it isn't linked to any provider.
> You sign in with a subscription or playlist you already have. Only play content you have the right to watch, and follow the law where you live. See the [Terms of use](TERMS.md).

---

## Contents

- [Screenshots](#screenshots)
- [Features](#features)
- [Works with any provider](#works-with-any-provider)
- [Install](#install)
- [First start](#first-start)
- [Remote control and touch](#remote-control-and-touch)
- [Settings](#settings)
- [Versions](#versions)
- [Privacy](#privacy)
- [Terms of use and licence](#terms-of-use-and-licence)
- [Known bugs and beta features](#known-bugs-and-beta-features)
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

<p align="center"><img src="docs/screenshots/phone.jpg" alt="StreamMe on a phone" width="240">&nbsp;&nbsp;<img src="docs/screenshots/phone-panel.jpg" alt="The profile panel on a phone" width="240">&nbsp;&nbsp;<img src="docs/screenshots/phone-features.jpg" alt="Settings → Features on a phone: a switch for every feature" width="240"><br><sub>On a phone: bottom tabs, your profile as the last tab, and a switch for every feature</sub></p>

<sub>Screenshots use a demo server with made-up titles and channel names.</sub>

## Features

### Make it yours
- **Every feature has its own switch** (Settings → Features). If something doesn't work on your device or with your provider, turn that one feature off and the rest of StreamMe keeps working. A *Show me* button takes you to each feature.
- **Settings in sections:** Player, picture and sound · Live TV and guide · Films and series · Home and search · Downloads and data · Profiles and parental lock · Features · App.
- **Picture on screen:** Fit, Zoom, Stretch, or a forced 16:9 or 4:3 shape for channels that send the wrong one. Change it in the player and it's remembered for that channel, film or series.
- **A short tour** for new users, a **tip** the first time you open a page, and **About StreamMe** in Settings → App.
- **Beta tags** on features that are new or not yet tried on enough devices, and *Turn off all beta features* in one go.
- **Themes:** Dark, **True black** (for OLED screens) or **Light**, with one of 8 colours. Each profile keeps its own, and StreamMe makes sure the colour stands out and button text stays readable.
- **Report a problem** (Settings → App) opens a GitHub issue with the diagnostics filled in. On a TV it shows a QR code for your phone.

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
- **Advanced filters** on Movies and Series: **genre** (pick several, or rule one out), **released** (a quick span like *1980s* or *last 2 years*, or any years *from* and *to*), **length**, **with an actor or director**, language (Swedish speech, Swedish subtitles, Nordic, English), quality, rating, streaming service and *not watched yet*. They use each title's own details at your provider (what a film's page shows), not the names of its categories. Series have them in the list; for films StreamMe looks them up in the background, the films on the page you're on first, and keeps them on the device.
- **Ask StreamMe:** say or type what you'd like to watch, like *"a funny film from the 90s"*, *"films like Alien"*, *"with Tom Cruise"*, *"by Ridley Scott"*, *"thrillers between 1985 and 1995"*, *"short comedies"* or *"films about sharks"*, then narrow it down: *only series*, *newer*, *something else*, *not scary*. *Like* a title finds titles with the same genres first (it looks the title up if it has to), then the same director and actors, about the same years. It understands genres, moods, years and spans, languages, ratings, length, people, story words and titles in your library. No AI and nothing sent anywhere.
- **Surprise me** picks a well-rated title you haven't seen, leaning towards the genres you watch most.
- **Search** that tolerates typos and spaces (*tv4* finds both *TV4* and *TV 4*), remembers recent searches, matches original titles and supports **voice search** on remotes with a microphone. It also finds **programmes in the TV guide** of your channels.
- Hold or right-click any poster for **My List**, **Mark as watched**, **Hide this title** and more.

### Live TV
- **One row per channel:** "TV 6", "TV 6 HD" and "TV 6 HEVC" become one row that plays the best version (HEVC first on devices that decode it in hardware). Pick another version from the channel's menu, and StreamMe remembers it.
- **A guide for every version:** a version without guide info uses the guide of whichever other version really has listings, in the channel list, the TV guide and the player. StreamMe remembers which version worked, and the version list shows which ones have their own guide.
- **Your own guide (XMLTV)** as a backup (off unless you turn it on): for channels where your provider has no guide, or ones you pick. Up to five guide addresses: a channel takes its guide from the first one that has it. A setup guide walks you through it; StreamMe matches your channels, keeps two days and updates it daily.
- **A second provider** (off unless you turn it on): another subscription you have. Its channels and films become extra versions of the same channels and films in yours, after your own, to fall back on when one doesn't play. What only it has isn't added.
- **Keeps itself up to date:** what's on now and next moves on by itself while you look, and when you come back to the app.
- **Divider "channels"** from the provider (`##### SPORTS #####`) are shown as headings and skipped when you change channel.
- **Your own channel lists** (Sport, News…) next to Favorites, in your own order. Inside a list, the number keys and channel up/down follow the list.
- **Now and next** under every channel, plus a full **TV Guide** (grid or list) that you can scroll back three days and forward a day.
- **The channel's programmes** beside the list: now and next, then the rest of the day and tomorrow to scroll through, with *Remind me*; on channels with catch-up, what was on earlier, to watch again.
- **Search the guide** ("football") across your favourite channels and the category you are in.
- **Replay and Start over** on channels your provider records (timeshift). A **Catch-up** list next to Favorites shows only those channels, each with a clock-going-backwards mark and how many days back it goes. If one version of a channel has no catch-up but another one has, StreamMe uses that one by itself.
- **The live TV bar:** on a channel with catch-up, the player's bar is the programme that's on. Drag it, or press Left and Right, to go back in the programme; while you move, the time and the programme show above the bar. The end of the bar is live.
- **Recordings** on a TV box, phone or tablet (off unless you turn it on): *Record* on a programme in the guide or the channel's list. On a channel your provider records, it's copied from catch-up once it has ended; on any other channel the stream is saved while it's on. On a USB drive when one is plugged in, or on the device; they play from Live TV → *Recordings*.
- **Multi-view:** two to four channels at once, when your account allows that many streams at once (a second provider's count too). The remote moves the frame from picture to picture, and that one has the sound.
- **Reminders:** a notification a minute before a programme starts, and (if you like) a 10-second countdown that switches to it. While StreamMe is open: on a TV a window with *Watch now* and *Close*, on a phone a message with *Watch*.
- In the player: a channel list, number keys to jump to a channel, and a button to go back to the last channel.
- **Choose your countries:** with a big provider (tens of thousands of channels), pick the countries you watch once, and the rest stays out of Live TV, the guide and search. The app reads countries from category names such as "SWEDEN HD", "UK | News" or "|DE| Sport", and from channel names such as "SWE| TV4".
- Categories with search, country groups, pins and hidden categories.

### A proper player
- **Switches version by itself** when a channel or film won't play: a clear error switches at once, no picture switches after 5, 8 or 15 seconds (you choose *Quick*, *Normal* or *Patient*), and a freeze gets one reconnect first. A short message says which version it switched to.
- **Pictures while you drag** the bar (films, episodes and live TV with catch-up): a small picture of that spot, on accounts that allow two or more streams at once (it uses a second one). Downloads always get them.
- **Subtitles from the internet** (off unless you turn it on): *Find subtitles* in the player's subtitle menu looks on **SubDL**, then **OpenSubtitles** if SubDL has nothing, in your languages, for films and episodes. You add your own free accounts in Settings; StreamMe has none there. The right episode is picked out of a season's pack.
- **Skip intro** and **Skip recap** buttons, with times per episode from [TheIntroDB](https://theintrodb.org), a free shared database. The next episode's countdown starts when the credits do.
- **Pause live TV** on channels with catch-up from your provider: pause and carry on from there, or go back about 30 seconds with Rewind. Back returns to live.
- The **sleep timer** can stop at the end of the episode or film, and turns the sound down over its last 45 seconds.
- Two engines: **ExoPlayer** (Media3, with FFmpeg audio) for Dolby Digital, Dolby Digital Plus, DTS and TrueHD, and **VLC** for AVI, WMV, FLV and anything else. If one engine fails, the app switches to the other by itself.
- **Picture-in-picture**, picture (fit, zoom, stretch, 16:9 or 4:3), speed, sleep timer and subtitle size and background.
- **Match the frame rate** (on by default on TV boxes): the screen switches to the video's own rate, such as 50 Hz for European TV or 24 Hz for films, so movement is smooth.
- **Dolby and DTS passthrough** (off by default) sends the sound untouched to a soundbar or receiver. Off, StreamMe decodes it, so TV speakers always get sound.
- **Cast to a Chromecast** from the player and from films, on phones and tablets. No account is needed: the Chromecast plays the stream from your provider over your Wi-Fi. MKV and AVI can't be cast, and the app says so before trying.
- **Sound and subtitle sync** in 0.1-second steps, remembered per channel, film and series.
- **Touch lock** so pockets and kids can't pause or skip, and **stream info** (picture size, codecs, sound, bitrate).
- Remembers your **audio and subtitle language**.
- Sound and picture badges on details pages: *4K*, *HDR*, *HEVC*, *5.1*, *Dolby*.
- On phones: double-tap to skip, and swipe for volume and brightness.
- **Even sound between channels** and a **night mode** (off unless you turn them on): quiet channels come up and loud ones come down.
- **Sound with the screen off** (off unless you turn it on): the sound keeps playing with the screen off or in another app, with lock-screen and Bluetooth headphone controls.

### Downloads (phones and tablets)
- Save films and episodes to watch without a connection, with progress on a Downloads page and in Android's notifications.
- One download at a time, because most accounts allow one stream. Wi-Fi only unless you allow mobile data.
- A downloaded title plays from the file, even when you start it from its normal page.

### Phones, tablets and TVs together
- **Play on your TV:** send what you're watching on your phone to StreamMe on an Android TV box on the same home network, and carry on there. The first time, you type a 4-digit code the TV shows.
- **Continue watching on the TV home screen:** films and episodes you stopped part of the way through show in the Android TV / Google TV home screen's row and open where you left off.
- **Set up a TV from your phone:** on the TV, choose *Set up from your phone*. It shows a QR code and a code. Scan it with the phone, sign in there, or send your profiles, My List and settings from StreamMe on the phone. Only over your home network, and the TV stops listening when it's done.
- **Sync through your own WebDAV** (off unless you turn it on): My List, favourites, channel lists, history and where you stopped follow you between your phone, TV box and LG TV. Encrypted with your passphrase on the device, so your storage only holds a locked file. Works with Nextcloud, ownCloud, Synology, QNAP, Koofr and other WebDAV storage.
- **Home-screen widget** on phones and tablets: Continue watching and your channels.
- **Start with the TV box** (off unless you turn it on) opens StreamMe, on your last channel, when the box starts.
- **Dim the screen on menus** on TVs after a few quiet minutes, never while you watch.
- **App shortcuts:** hold the StreamMe icon for Search, Live TV, TV Guide and your last channel.
- **Offline notice:** when the network is gone, StreamMe says so and points you to your downloads.

### For the whole household
- **Profiles** with their own My List, history and categories. **Kids profiles** show children's categories only; you can choose exactly which, and settings in a kids profile need your PIN.
- **Parental PIN** for adult and other locked categories. Adult categories are found automatically.
- **New-episode notifications** for series you follow or have watched.
- **Backup and restore** of profiles, lists, history and settings to a file.
- The interface is in **English**. Dates and times follow your device's region (a 24-hour clock in Sweden), and StreamMe still understands Swedish in your provider's lists, such as *Svenskt tal* or a *Komedi* category.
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
- **The library refreshes by itself** every 1, 3 (the default), 6 or 12 hours, or only when you ask. Never while you're watching, and on mobile data only without the data saver.
- **Copy diagnostics:** a short report for when something doesn't work, without passwords, user names or server addresses.

## Works with any provider

Providers fill in the Xtream API in very different ways. StreamMe reads what is there and does not depend on any one layout:

| What the app looks for | How it copes |
|---|---|
| TMDB ID | Reads `tmdb`, `tmdb_id`, `tmdbId` and similar fields, or a themoviedb.org link. Without one, titles are grouped by cleaned-up name and year. |
| Lists such as genres, cast and backdrops | Accepts real lists, JSON text, `"['a', 'b']"` text or comma-separated text. |
| Language and quality | Read from prefixes (`EN -`, `SE -`, `NF -`, `4K-SC -`), brackets and notes such as *(Svenskt Tal)* or *(Svensk Text)*, and from category names. |
| Genres | Each title's own genres: for series from the list, for films from their details, looked up quietly in the background (the films on the page you're on first) and remembered. The names of the provider's categories aren't used as genres in the filter. |
| Clock and time zone | Taken from `server_info`, so the guide does not drift. |
| Missing fields | Everything is optional. Missing posters, plots or guides simply aren't shown. |

Plain M3U playlists work too (*Open an M3U file* on the sign-in screen). Categories come from the playlist's groups.

## Install

Every change to `main` builds a new APK automatically.
Download the newest `StreamMe-<version>.apk` (for example `StreamMe-2.0.apk`) from **[Releases](https://github.com/Xebilon/reelbox-android/releases/latest)**.

**Phone or tablet**
1. Open the Releases page on the device and download the APK.
2. Open it. When Android asks, allow your browser to *install unknown apps*.

**Android TV, Google TV or Fire TV**
1. Install the free **Downloader** app on the box (from the Play Store or Amazon Appstore).
2. Enter the APK's download link from the Releases page and install it.
3. If asked, allow installs from Downloader: *Settings → Device Preferences → Security → Unknown sources* (Android TV) or *Settings → My Fire TV → Developer options → Install unknown apps* (Fire TV).

You can also copy the APK to the box with a USB stick or an app such as *Send Files to TV*.

**Updating:** the app checks for a new version every time you open it and shows what's new, with *Install now* or *Later*. You can also use Settings → App → *Check for updates*. A new version installs over the old one and keeps your sign-in, lists and history.

**What's new:** every release lists its changes, and the full history is in [CHANGELOG.md](CHANGELOG.md).

## First start

1. The first time, StreamMe says what it is: a player only, with no content of its own. Press *I understand* (or *Read the terms* first).
2. Enter the **server address**, **username** and **password** from your provider.<br>
   Tip: you can paste your full playlist link (the one with `get.php?username=…`) into *Server*, and the rest fills in by itself.
3. The first sign-in builds your library. Big libraries (50,000+ titles) take a few seconds. After that the app opens straight away and refreshes in the background.
4. With a very big channel list, the app asks once which countries you watch.
5. A short tour shows where things are. You can take it again from Settings → App.
6. Optional: in **Settings → Films and series**, choose your preferred language and quality, and whether the app should ask or just play.

**On a TV box:** a box you can write in is first just selected; press **OK** on it to type, in a small window with the keyboard (the keyboard's *Next* goes on to the next box). Or skip typing with the remote: choose *Set up from your phone* on the sign-in screen and sign in on your phone.

**Where things are:** Settings is the gear at the bottom of the menu on the left (on a phone held upright, the gear at the top). Your profile is the last tab at the bottom on a phone, and the round button at the top right everywhere else: it opens a panel with your profiles, account and Downloads, and Settings too.

**On a TV** (2.4): a film's or series' page fills the screen, and so does Settings, with its sections on the left and the one you're in on the right. Back takes you back to where you were. The menu on the left stays a narrow strip of icons, and the one you're on shows its name.

## Remote control and touch

| Where | Key | What it does |
|---|---|---|
| Anywhere | ↑ ↓ ← → / OK | Move / open or play |
| Anywhere | Back | Close a film's or series' page, Settings or a pop-up (you're back where you were); on a page, go to the menu on the left; in the menu, go Home, then exit |
| Menu on the left | ↑ ↓ / OK / → | Pick a page / open it / back to where you were |
| A box you can write in | OK | Type in StreamMe's typing window, with the keyboard; the keyboard's *Next* goes on to the next box, Back cancels |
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

Settings open from the gear in the menu on the left (on a phone, at the top), or from the profile panel. They are in sections:

| Section | What you can change |
|---|---|
| Player, picture and sound | Picture on screen (fit, zoom, stretch, 16:9, 4:3) and whether it's remembered per title; Play on your TV; switching version by itself and how quickly (Quick, Normal, Patient); skip intro; pause live TV; frame rate matching; subtitle size and background; remembered languages; Dolby/DTS passthrough; sound with the screen off; and the buttons in the player (next episode, picture-in-picture, Cast, gestures, touch lock, sleep timer, speed, sync, stream info) |
| Live TV and guide | Stream format (automatic, HLS or MPEG-TS); channel countries; channel versions (automatic, HD first, HEVC first, or off); your channel lists; channel numbers; the TV guide, start over and reminders |
| Films and series | Ask or play your preferred version; preferred language and quality; one card per title; hidden titles; More like this; badges; new-episode alerts |
| Home and search | Home rows; featured banner; follow what you're on; Surprise me; voice search; programmes in search; where StreamMe starts |
| Downloads and data | Downloads and whether they may use mobile data; how often the library refreshes (off, 1, 3, 6 or 12 hours); mobile data saver; storage used, and clearing the picture cache |
| Profiles and parental lock | Sync through your own WebDAV; manage profiles; what kids profiles show; set, change or remove the PIN |
| Features | A switch for every feature, with *Show me*, *Beta* tags, *Turn off all beta features* and *Turn everything back to normal* |
| App | Theme (Dark, True black, Light) and colour; text size; dim the screen on menus (TV); start with the TV box; home-screen widget; updates; report a problem; secure connection; backup server addresses; set up a TV / copy from a phone; backup and restore; watch history; diagnostics; About StreamMe |

## Versions

StreamMe has version numbers: **2.3** is the current version. Smaller updates are **2.1**, **2.2** and so on, and bug fixes get a letter, like **2.1a**. Every build also has a build number that goes up by one; it's shown in brackets in Settings → App and in each release.

## Privacy

- Your sign-in, lists, history and settings are stored **only on your device**.
- The app talks to **your provider's server**, loads the poster and backdrop images that the provider's data points to, asks **GitHub** whether there's a new version, and loads the player and QR code parts of the page from **jsDelivr**. For *Skip intro* it asks **TheIntroDB** about the episode you're watching (the series' TMDB number, season and episode only). *Play on your TV* stays on your home network. Nothing else.
- No accounts, no analytics, no ads, no tracking.
- *Backup* writes a file that you control. It contains your sign-in details, so keep it private.
- Downloads are stored in the app's own folder on the device and are deleted with the app.
- **Casting** needs no account: the Chromecast plays the stream straight from your provider. It uses Google's own media receiver on the Chromecast and Google Play services on the phone.
- **Set up from your phone** runs a small page on the TV only while that screen is open. It's protected by a one-time code, only works on your home network, and stops after use, after 10 minutes, or after five wrong codes.
- **Sync** (off unless you turn it on) sends one file to *your own* WebDAV storage, and nowhere else. It's encrypted on the device with your passphrase (AES-256), so the storage can't read it. Your passphrase and WebDAV password are kept on the device only.
- **Your own guide (XMLTV)** is downloaded from the addresses you enter, and nothing is sent to them.
- **A second provider** (off unless you add one) is asked the same things as your main provider. Its address, username and password stay on the device and are sent only to it.
- **Subtitles from the internet** (off unless you turn it on) asks **SubDL** and **OpenSubtitles** with your own keys, sending only the title's name, year, TMDB number, season and episode. Your keys and OpenSubtitles password stay on the device and are sent only to that site.
- **Recordings** are saved in the app's own folder (on a USB drive when one is in) and are deleted with the app.
- **Report a problem** only opens a page on GitHub with the diagnostics filled in; nothing is sent until you send it yourself.
- *Copy diagnostics* only copies text to your clipboard. Nothing is sent anywhere, and stream links lose their user name, password and server address.

## Terms of use and licence

Using StreamMe means accepting its **[Terms of use](TERMS.md)**. In short:

- StreamMe is a player only. It has no content of its own, and it doesn't host, sell, link to or recommend any content or provider.
- You bring your own subscription or playlist, and you're responsible for having the right to watch what you play.
- It's free and comes as it is, without any warranty.

The app shows a short notice once on each device before you sign in (and once to everyone who updates to 2.1a). *Terms of use*, *Privacy* and *Open-source licences* are in **Settings → App → About**.

**Licence.** StreamMe is free software under the [GNU General Public License version 3](LICENSE). You may use, study, share and change it. If you share a changed version, it has to stay under the same licence, with its source code. The FFmpeg decoder StreamMe uses is under the same licence.

**Additional permission (GPL section 7).** You may combine StreamMe with the Google Play services libraries it uses for casting (`com.google.android.gms`) and share the result, even though those libraries are not under the GPL.

**Open-source parts**

| Part | Licence |
|---|---|
| AndroidX Media3 (ExoPlayer) and other AndroidX libraries | Apache 2.0 |
| Jellyfin Media3 FFmpeg decoder, with FFmpeg | GPL 3.0 (FFmpeg: LGPL 2.1 or later) |
| libVLC (VideoLAN) | LGPL 2.1 or later |
| ZXing | Apache 2.0 |
| hls.js, mpegts.js | Apache 2.0 |
| qrcode-generator | MIT |
| Google Play services (Cast) | Google's own terms |

**In this repository**, issues, pull requests and discussions that name, link to or recommend providers, playlists or other sources are closed. Screenshots and examples only use made-up titles.

## Known bugs and beta features

StreamMe is tested a lot, but not on every device. This list shows what's known to be wrong right now, what you can do until it's fixed, and which features are still new enough to count as beta. Found something else? [Open an issue](https://github.com/Xebilon/reelbox-android/issues) and add *Copy diagnostics* (Settings → App).

### Known bugs

None known right now. Fixed in 2.3: on an Android TV box, OK in the search box didn't open the keyboard. (The remote-control problems found while testing 2.2 on a TV were fixed in 2.2a.)

### Beta features

These are new, or depend on your device or provider, and haven't been tried on enough real devices yet, so they may have bugs. They have a **Beta** tag in **Settings → Features**, where each one can be turned off, and the rest of StreamMe keeps working. *Turn off all beta features* at the top of that page turns them all off at once.

Confirmed on real devices, and no longer beta: **sound with the screen off**, **downloads**, **TV programmes in search**, **voice search**, since 2.3 **switch version by itself**, **themes**, **set up a TV from a phone**, **match the frame rate** and **Dolby and DTS passthrough**, and since 3.0 **skip intro and recap**, **pause live TV**, **start over and replay**, **even sound between channels** and **night mode for sound**.

New in 3.0, still beta:

| Feature | Where it may go wrong | If it does |
|---|---|---|
| **The live TV bar** | Needs catch-up from your provider for that channel, and a guide for the programme's times (without one, the bar is the hour). Moving along it starts a new catch-up stream, which takes a moment. | Turn off *Live TV bar*; Rewind still goes back 30 seconds. |
| **Pictures while you drag** | Uses a second stream, so only on accounts that allow two or more at once; a provider that counts strictly may say no, and then there's only the time. Not on LG TVs. | Turn off *Pictures while you drag*. |
| **Subtitles from the internet** | Not every film or episode has subtitles there, and a provider's copy can be a little out of step with them (the subtitle menu can move them, and on a TV box *Sound and subtitle sync* too). Free accounts have a daily limit. | Turn it off. |
| **A second provider** | Channels and films are matched by name (and TMDB number); a few may not match, or match the wrong one. Its guide comes from your provider's channel. | Pick another version, or turn it off and *Refresh library*. |
| **Recordings** (Android only) | Needs the box to be on at the time (it can be in standby). With an account that allows one stream, watching something else while a channel without catch-up records can stop the recording. Not yet tried on a real TV box. | Remove the recording; turn the feature off. |
| **Multi-view** | Each picture is a stream: the account's limit counts, and some TV boxes can't decode four videos at once (that picture says it won't play). Not on LG TVs. | Use fewer pictures, or turn it off. |
| **Several guide addresses** | A guide that can't be read is skipped (the setup says which). | Remove that address. |

New in 2.2, still beta:

| Feature | Where it may go wrong | If it does |
|---|---|---|
| **Play on your TV** | StreamMe has to be open on the TV box, and the phone and TV on the same home network; some routers keep devices apart (guest networks, "AP isolation"). If StreamMe is in the background, newer Android versions may not let it come to the front by itself. | Open StreamMe on the TV, or turn the feature off. |
| **Continue watching on the TV home screen** | Google TV decides which apps' rows it shows, and may not show apps from outside the Play Store. | Turn it off; StreamMe's own Continue watching row is unaffected. |
| **Advanced filters** | Each film's own genres are looked up from its details in the background, the films on the page you're on first. Until a film's are known, a genre filter leaves it out (the panel says how many are known so far). | Turn off *Genre filter*. |
| **Ask StreamMe** | It understands set words and phrases in English, not everything; it says when it doesn't. People, length and story words only work for films whose details StreamMe has looked up so far. | Turn off *Ask StreamMe*. |

| Feature | Where it may go wrong | If it does |
|---|---|---|
| **Cast to a Chromecast** | Not yet tried with a real Chromecast. Some files can't be cast (a Chromecast doesn't play AVI, and most can't play MKV), and StreamMe says so. | Turn off *Cast to a Chromecast* to hide the button. |
| **Picture modes 16:9 and 4:3**, and **Remember the picture per title** | New in the TV box player, so far only tested on a computer. | Pick *Fit* again in the player, or turn off *Remember the picture per title*. |
| **Offline notice** | It could show by mistake on some networks, such as wired TV boxes or hotel Wi-Fi. | Turn off *Offline notice*. |
| **Programme reminders** and **New-episode alerts** | Battery saving on some phones (Samsung, Xiaomi, Huawei and others) can delay or block the notifications. | Let StreamMe run without battery limits in Android's settings (Apps → StreamMe → Battery), or turn the feature off. |
| **Sound and subtitle sync** | It works a little differently in the two playback engines. | Set it back to 0, or switch the player engine in the player's options. |
| **Switch to the programme when it starts** (new in 2.1) | Counts down 10 seconds when a programme with a reminder starts, while StreamMe is open. | Press *Stay here*, or turn the feature off. |
| **Your own guide (XMLTV)** (new in 2.1, off unless you turn it on) | Matching your channels to a guide by name can pick the wrong channel, and a very big guide takes a while on a TV box. | Fix a match from the channel's menu (*Guide*), or turn it off. |
| **Choose what kids profiles show** (new in 2.1) | You pick the categories; providers with many similar categories need some ticking. | Turn it off, and StreamMe picks children's categories by itself again. |
| **Sync with your own WebDAV** (new in 2.1, off unless you turn it on) | Tested with a standard WebDAV server; Nextcloud, Synology and others can differ a little. If two devices change the same list at once, the newest change wins. | *Sync now* in Settings → Profiles, or turn it off; every device keeps its own lists. |
| **Dim the screen on menus** (new in 2.1, TV boxes) | Android TV boxes usually have their own screensaver too. | Turn it off. |
| **Start with the TV box** (new in 2.1, off unless you turn it on) | Android 10 and newer need *Display over other apps*, which some boxes (many Google TV devices) don't let you turn on. StreamMe says so. | Turn it off. |
| **Home-screen widget** (new in 2.1, phones and tablets) | Home-screen apps show widgets a little differently; it updates when you leave StreamMe. | Remove it from the home screen, or turn off *Home-screen widget*. |
| **[StreamMe for LG TVs](https://github.com/Xebilon/streamme-lg)** | A separate app, first released with 2.0 and not yet confirmed on a real LG TV. | See its own page for its known bugs. |

## Troubleshooting

<details>
<summary><b>A feature doesn't work on my device</b></summary>

Turn that feature off in *Settings → Features*. The rest of StreamMe keeps working. *Turn everything back to normal* at the bottom resets every switch. Please also send *Copy diagnostics* (Settings → App) so it can be fixed.
</details>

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

Open the title and press *Not the same movie?* to split it, or *Same movie as…* to join it with another. Your fix is remembered. To turn merging off completely, turn off *One card per title* in Settings → Films and series.
</details>

<details>
<summary><b>The sound or the subtitles are out of sync</b></summary>

In the player, open the options and choose *Sound sync* or *Subtitle sync*. Each step moves it 0.1 seconds. The setting is remembered for that channel, film or series.
</details>

<details>
<summary><b>Casting doesn't start, or the Chromecast shows an error</b></summary>

The phone and the Chromecast must be on the same Wi-Fi. MKV, AVI and similar files can't be cast. Live channels only cast if your provider allows it; if they don't, StreamMe says so and the channel still plays on the phone. A Chromecast with Google TV or a Google TV Streamer can run StreamMe itself, which plays everything.
</details>

<details>
<summary><b>The screen goes black for a moment when a video starts</b></summary>

That's the TV switching to the video's frame rate (for example 50 Hz). Turn off *Match the frame rate* in Settings → Player, picture and sound if you'd rather it didn't.
</details>

<details>
<summary><b>No sound from a film with Dolby or DTS</b></summary>

Turn off *Dolby and DTS passthrough* in Settings → Player, picture and sound. StreamMe then decodes the sound itself.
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

Downloads use Wi-Fi unless you allow mobile data in Settings → Downloads and data. If your account allows one stream, a download and streaming can't run at the same time.
</details>

<details>
<summary><b>Something else doesn't work</b></summary>

Open Settings → App → *Copy diagnostics* and send the report along with a description or a screenshot.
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

GitHub Actions builds every push to `main` (`.github/workflows/build.yml`) and publishes it as a release named after `version.txt` (for example *StreamMe 2.0*, with `StreamMe-2.0.apk`), with the text from `RELEASE_NOTES.md` as its "What's new". The build stops if `version.txt` wasn't raised since the last release. Tags stay `build-N`, and the build number is the Android version code, so each build installs over the previous one. Pushes to `dev` only check that the code compiles (`check.yml`).

> [!NOTE]
> The signing key is in the repository on purpose, so that every build, whoever builds it, can update an installed copy. It is only suitable for a sideloaded app. Use your own key if you publish a fork.

## How it is built

```
web/Reelbox.html          The interface: one HTML file (library, Home, guide, settings, profiles).
                          Also runs on its own in a desktop browser.
app/src/main/java/app/reelbox/
  MainActivity.kt         WebView that shows the interface, plus the bridge the page calls
                          (play, voice search, files, reminders, updates, episodes, Play on your TV,
                          shortcuts, network, casting, TV setup), and the start screen
  PlayerActivity.kt       Full-screen player: controls, channel list, guide card, PiP, gestures
  Engines.kt              ExoPlayer and VLC behind one interface, with automatic fallback
  Epg.kt                  Programme guide for the player, and the provider's clock
  Episodes.kt             Background check for new episodes (JobScheduler, every 12 hours)
  Reminders.kt            Programme reminders (AlarmManager + notification)
  Downloads.kt            Downloads to watch offline (Android's DownloadManager, one at a time)
  PlaybackService.kt      Sound with the screen off: media notification, lock-screen and headphone controls
  Cast.kt                 Casting to a Chromecast (Google's media receiver), with format checks
  SetupServer.kt          "Set up from your phone": a small page on the TV, protected by a one-time code
  Diag.kt                 Device facts and a short error log for "Copy diagnostics"
  Accent.kt               the theme colour for the player's buttons and bars
  Intro.kt                skip intro and recap times from TheIntroDB
  Remote.kt               Play on your TV: the TV listens, the phone finds and sends
  WatchNext.kt            Continue watching on the Android TV home screen
  Util.kt                 Small helpers (open in another app, etc.)
```

| Part | Technology |
|---|---|
| Interface | Plain HTML, CSS and JavaScript in one file, no framework. Library cached in IndexedDB. Lazy-loaded rows for libraries with 50,000+ titles. |
| Native app | Kotlin, minSdk 23 (Android 6.0), targetSdk 35 |
| Playback | AndroidX Media3 ExoPlayer 1.9 with the Jellyfin FFmpeg audio decoder, and libVLC 3.7. MediaSession from AndroidX Media for lock-screen controls. Google Cast framework for casting, ZXing for the setup QR code |
| Build | Gradle 8.14, Android Gradle Plugin 8.13, Kotlin 2.2, GitHub Actions |

The app ID is still `app.reelbox` from the project's first name. That keeps updates working for everyone who installed an early build.
