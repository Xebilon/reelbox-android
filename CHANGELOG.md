# Changelog

Every build on `main` is published under [Releases](https://github.com/Xebilon/reelbox-android/releases) with its own "What's new" text, and the app shows that text before you install an update.

From 2.0 on, releases have version numbers: a new main version is 2.0, 3.0…; smaller changes are 2.1, 2.2…; fixes get a letter, like 2.1a. Each release also keeps its build number. Build 16 was version 1.9.

## 3.0a · 29 Dec 2026 · build 25

StreamMe **3.0a** fixes your own guide (XMLTV): it was read and matched, but its programmes didn't show.

### Fixed
- **Your own guide now shows:** for channels your provider has no guide for, its programmes are in the channel list, the TV guide, beside the list and on the live TV bar. Before, the guide was loaded and its channels matched, but only a few places showed it. A channel you chose your own guide for shows it everywhere too. A channel your provider has a guide for still uses your provider's.
- **More channels match:** channel names with the country written as |SE|, SE ▎ or ┃SE┃ in front now match the guide's channels, as SE: and SE | already did. To match more of yours, open the guide setup again and choose Load.
- **In the Android app's player** (Android only), the channel list and the programme info use your own guide too.
- **The live TV bar** picks the right programme when a guide's programmes overlap.

## 3.0 · 29 Dec 2026 · build 24

StreamMe **3.0** lets you drag back through live TV, find subtitles on the internet, record programmes, watch up to four channels at once, and use a second provider as a backup. The trailer button is gone. Five features you tried on a TV are no longer beta.

### New
- **The live TV bar:** on a channel with catch-up, the player's bar is the programme that's on, from its start to its end. Drag it, or press Left and Right on the remote (holding moves faster), to go back in the programme; about a second after you stop, it plays from there. The end of the bar is live, and *Back* returns to live too.
- **Pictures while you drag:** while you move along the bar, the time (and on live TV the programme) shows above it, with a small picture of that spot on accounts that allow two or more streams at once (it uses a second one). Films, episodes and live TV with catch-up; downloads always get the picture. Not on LG TVs, which play one video at a time.
- **Subtitles from the internet:** *Find subtitles* in the player's subtitle menu looks on SubDL, then OpenSubtitles if SubDL has nothing, in your languages. For films and episodes: from a season's pack, the right episode is picked out. You add your own free accounts in **Settings → Player, picture and sound → Subtitles**; StreamMe has none there. On a computer and an LG TV, the subtitle menu can then move them half a second earlier or later.
- **Recordings** (Android): *Record* on a programme in the guide or in the channel's list, or on what's on now beside the channel list. On a channel your provider records, it's copied from catch-up once it has ended, so nothing has to happen at the time. On any other channel the stream is saved from a minute before to three minutes after. They go on a USB drive when one is plugged in (or on the device, if you choose) and play from Live TV → **Recordings**.
- **Multi-view:** two to four channels at once, from *Multi-view* beside the channel list, when your account allows that many streams at once. The remote moves the white frame from picture to picture, and that one has the sound; OK on a picture: watch it on its own, change it or remove it. Android and the computer page; not LG TVs.
- **A second provider:** another subscription you have, in **Settings → Live TV and guide**. Its channels and films become extra versions of the same channels and films in yours, after your own, so *Switch version by itself* falls back on it when one doesn't play. What only it has isn't added.
- **Several guide addresses (XMLTV):** up to five, one on each line. A channel takes its guide from the first one that has it.
- **Catch-up made easy to find:** a **Catch-up** list next to Favorites with only the channels you can watch back, a clear mark on those channels (a clock going backwards, and how many days), *Catch-up* beside the channel list, and *Catch-up: earlier programmes* with *All recorded programmes* in the channel's list.
- **Catch-up from the right version:** when the version of a channel you watch has no catch-up but another version of it has, Start over, the live TV bar and replays use that one.
- **Reminders you can answer:** on a TV, a window with *Watch now* and *Close*; on a phone or computer, a message with *Watch*.

### Removed
- **Watch trailer:** it had to open YouTube, and often didn't find the provider's trailer.

### No longer beta
Confirmed on a real TV: **Skip intro and recap**, **Pause live TV**, **Start over and replay** (LG too), **Even sound between channels** and **Night mode for sound**.

### Also
- The terms and privacy text name the new optional services (SubDL, OpenSubtitles, a second provider), so StreamMe shows them once more.

## 2.4 · 28 Dec 2026 · build 23

StreamMe **2.4** gives a TV full-screen pages for films, series and Settings, puts Settings on a gear in the menu, and turns the panel beside the channel list into that channel's programmes. Tonight is gone: each channel's evening is now in its own list.

### New
- **Full-screen pages on a TV:** a film's or series' page fills the screen, and so does Settings: its sections on the left, the one you're in on the right (moving down the sections shows each one). Back takes you back to where you were, on the same poster.
- **Settings on a gear** at the bottom of the menu on the left (TV, tablet, computer), and at the top on a phone held upright. The profile button still has it too.
- **The menu on the left on a TV** stays a narrow strip of icons, and the one you're on shows its name beside it. It no longer widens over the page.
- **The channel's programmes in Live TV:** beside the channel list, now and next, then the rest of the day and tomorrow, with a heading where the day changes. Move down through them with the remote; OK on one shows it, with *Remind me*. On channels with catch-up, *Earlier* lists what was on, to watch again. Left goes back to the same channel.

### Removed
- **Tonight**, the page and the Home row: what's on this evening is now in each channel's own list, and the TV Guide shows many channels side by side. An old link to Tonight opens the TV Guide.

### Fixed
- **Back from a film's or series' page on a TV** lands on the poster you came from again; it could land somewhere else.

## 2.3 · 28 Dec 2026 · build 22

StreamMe **2.3** brings advanced filters and a smarter Ask StreamMe, fixes typing with the remote on an Android TV box, and opens the exact trailer. Five features you confirmed on a TV are no longer beta.

### New
- **Advanced filters** on Movies and Series: genres (several at once, or rule one out), **released** (a quick span such as *1980s* or *last 2 years*, or *From* and *To* any year), **length**, and **with an actor or director**, next to language, quality, rating (now also 6+), service and *not watched*.
  They use each title's own details at your provider, the same ones a film's page shows, not the names of your provider's categories. Films' details are looked up quietly in the background (the films on the page you're on first), never while something plays, and kept on the device. Until a film's are known, these filters leave it out; the panel says how many are known so far.
- **Ask StreamMe understands more:** *films like Alien* finds films with the same genres first (it looks Alien up if it has to), then the same director and actors, about the same years. Also *with Tom Cruise*, *by Ridley Scott*, *Nolan films*, *between 1985 and 1995*, *the 80s and 90s*, *short*, *over two hours*, *about sharks*, *like Alien but funnier*. A word it doesn't know is looked for in the titles and stories before it says it didn't catch it.
- Fantasy, Mystery and History are genres of their own (Sci-Fi & Fantasy counts as both).

### Fixed
- **Typing on an Android TV box:** OK on the search box (or any box you can write in: sign-in, PIN, names, Ask StreamMe) now opens a small typing window with the keyboard. On some boxes the keyboard didn't open and the remote jumped to the logo. What you type shows as you go; the keyboard's *Next* goes on to the next box (server → username → password → *Sign in*), Back cancels.
- **Down from the top bar** goes into the page, not into the menu on the left.
- **Watch trailer:** opens your provider's own trailer, that exact video, in the YouTube app (Android TV, phone, LG), instead of a YouTube search by name. Films and series without a trailer from the provider get no button.

### No longer beta
Confirmed on a real TV box: **Switch version by itself**, **Themes**, **Set up a TV from a phone**, **Match the frame rate** and **Dolby and DTS passthrough**.

## 2.2a · 27 Dec 2026 · build 21

StreamMe **2.2a** makes the remote much easier to use on an Android TV box: the arrows move where you expect, text boxes open the keyboard only when you press OK, and Back takes you to the menu. Fixes found while testing 2.2 on a TV.

### Fixed
- **Up goes back up again** through films and series, one row at a time, instead of jumping to the search bar. The poster you're on stays below the top bar.
- **The arrows stay on the page:** they go to the top bar or the menu only when there's nothing more on the page that way. Down from the big banner on Home goes to the rows, not into the menu.
- **No keyboard until you press OK** (Android TV): every box you can write in, also on the sign-in screen (server, username, password), the search box, PINs and names, is first just selected. A small *Press OK to type* shows beside it. Press OK to open the keyboard; the keyboard's *Next* goes on to the next box. When you're done, OK or Back closes it and the arrows move on again. A real keyboard types straight away.
- **Back goes to the menu** (Android TV): on any page, Back opens the side menu with its names, on the page you're on. Up and Down pick a page, OK opens it, → goes back to where you were. Back in the menu goes Home, and on Home leaves StreamMe.
- Moving up to the big banner on Home shows it whole, from the top of the page.

## 2.2 · 27 Dec 2026 · build 20

StreamMe **2.2** switches to another version by itself when something won't play, skips intros, pauses live TV, plays on your TV from your phone, and adds themes, a genre filter and Ask StreamMe. The app is now in English only. Everything new has a **Beta** tag and its own switch in Settings → Features.

### New
- **Switch version by itself:** when a channel or film won't start, freezes or gives an error, StreamMe tries another version of it and tells you which. Choose how quickly in Settings → Player: *Quick* (5 s), *Normal* (8 s) or *Patient* (15 s). A clear error switches at once; a freeze gets one reconnect first. A version that failed is skipped for 10 minutes.
- **Skip intro** and **Skip recap**, with times per episode from TheIntroDB, a free shared database. The next episode's countdown starts when the credits do. Episodes it doesn't know get no button.
- **Pause live TV** on channels with catch-up: pause and carry on from there, or go back about 30 seconds with Rewind. Back returns to live.
- **Play on your TV:** send what you're watching on your phone to StreamMe on an Android TV box on the same home network. Pair once with a code the TV shows; then use the player's options or long-press a film or channel.
- **Continue watching on the TV home screen** (Android TV / Google TV): films and episodes you stopped part of the way through, opening where you left off.
- **Themes:** Dark, True black (for OLED screens) or Light, with one of 8 colours, for each profile. Settings → App.
- **Genre filter** in Filters: pick several genres, or tap twice to rule one out. StreamMe learns films' genres a bit faster while you use it.
- **Ask StreamMe** (✦ in the search bar): say or type what you'd like to watch — "a funny film from the 90s", "something like Interstellar" — then "only series", "newer", "something else". No AI; nothing is sent anywhere.
- **Sleep timer:** the sound fades out over the last 45 seconds.

### Changed
- **English only.** The Swedish language pack is gone. Dates and times still follow your device's region, and Swedish in your provider's lists (such as *Svenskt tal*) is still understood.

## 2.1a · 26 Dec 2026 · build 19

The bugs found while testing 2.1 on real devices, guides from whichever version of a channel has one, and terms of use. StreamMe is now open source under the GNU GPL version 3.

### Fixed
- **Search finds channels however the name is written:** *tv4* finds both *TV4* and *TV 4*. Spaces, dashes and dots don't count, which helps a lot with voice search.
- **Watch trailer** no longer opens the wrong video. YouTube searches for the title, the year and "trailer", and every film and series has the button.
- **No more "You're offline" while you're online.** StreamMe first checks that your provider really can't be reached, and takes the notice away as soon as anything gets through.
- **The guide for every version of a channel:** an HD, HEVC or SD version without its own guide asks the other versions in turn until one has listings, in the channel list, the TV guide and the player. StreamMe remembers which version worked, so next time it goes straight there.
- **The version list shows which versions really have a guide**, and StreamMe tells you once when channels have no guide at all: you can add a guide of your own (XMLTV). StreamMe doesn't provide one.

### Changed
- **Terms of use:** the first time, StreamMe says what it is: a player only, with no channels, films or series of its own and no link to any provider. You press *I understand* once on each device. *Terms of use*, *Privacy* and *Open-source licences* are in Settings → App → About.
- **No longer beta**, confirmed on real devices: sound with the screen off, downloads, TV programmes in search and voice search.

## 2.1 · 25 Dec 2026 · build 18

The fixes found in 2.0, and ten new features, all marked Beta until they've been tried on more devices.

### Fixed
- **The guide keeps itself up to date.** What's on now and next, the progress bars, On now and Tonight move on by themselves, also when you come back to the app after a while.
- **The library refreshes by itself** every 1, 3, 6 or 12 hours, or never: your choice in Settings → Downloads and data (3 hours to start). Never while you're watching, and on mobile data only without the data saver. Update notices come along at the same pace.
- **Phone held sideways:** the channel's info sits beside the channel list instead of over it, and the TV guide shows as a grid.
- **Channels with several versions** take the guide from whichever version has one.
- **Provider divider "channels"** (`##### SPORTS #####`) are shown as headings and skipped when you change channel.

### New (Beta)
- **Your own guide (XMLTV)** as a backup, off unless you turn it on: for channels where your provider has no guide, or ones you choose. Turning it on opens a setup guide.
- **Sync through your own WebDAV**, off unless you turn it on: My List, favourites, channel lists, history and where you stopped follow you between your devices, encrypted with your passphrase.
- **Kids profiles:** choose exactly which categories they show; settings in a kids profile need your PIN.
- **Reminders that switch channel:** when the programme starts, a 10-second countdown takes you there (it asks first if you're watching something else).
- **Even sound between channels**, with a night mode. Off unless you turn it on.
- **Watch trailer** opens a film's trailer in YouTube.
- **Home-screen widget** on phones and tablets: Continue watching and your channels.
- **Start with the TV box** (off unless you turn it on), and **dim the screen on menus** on TVs.
- **Report a problem** in Settings → App: a GitHub issue with the diagnostics filled in (a QR code on TVs).

## 2.0 · 24 Dec 2026 · build 17

### Settings and switches
- **Settings in sections:** Player, picture and sound · Live TV and guide · Films and series · Home and search · Downloads and data · Profiles and parental lock · Features · App. Each opens on its own page, easier with a remote and less scrolling on a phone.
- **A switch for every feature** in Settings → Features. If something doesn't work, turn that feature off and the rest keeps working. *Show me* takes you to each one.
- **Picture on screen:** Fit, Zoom, Stretch, or force 16:9 or 4:3. Change it in the player and it's remembered for that channel, film or series.

### Getting started
- **A short tour** for new users. Take it any time from What's new or Settings → App.
- **A tip the first time** you open a page, and **About StreamMe** in Settings → App.

### Live TV
- **Tonight:** what's on this evening on your favourite and recent channels, next to the TV Guide and as a row on Home.
- **Search finds TV programmes** on your channels too.

### Player (Android app)
- **Match the frame rate** (on by default on TV boxes): the screen switches to 50 Hz, 24 Hz… to match the video. Phones and tablets can turn it on.
- **Dolby and DTS passthrough** (off by default) for soundbars and receivers. Off, StreamMe decodes the sound itself.
- **Cast to a Chromecast** from the player and from films (phones and tablets). No account needed. MKV and AVI can't be cast, and StreamMe says so before trying.

### Phones and TVs
- **Set up a TV from your phone:** the TV shows a QR code and a code; your phone sends the sign-in, and from StreamMe on the phone also your profiles, My List and settings.
- **App shortcuts:** hold the StreamMe icon for Search, Live TV, TV Guide and your last channel.
- **Offline notice** that points you to your downloads, and a **start screen** while the app opens.

## 1.9 · 24 Dec 2026 · build 16

### Live TV
- **One row per channel:** versions like "TV 6", "TV 6 HD" and "TV 6 HEVC" become one row that plays the best version: HD first, or HEVC first on devices that decode HEVC in hardware. Tap the small number on the row (or use the channel's menu) to pick a version, and StreamMe remembers it. Change or turn this off in Settings → Channel versions.
- **A guide for every version:** a version without guide info shows the guide of a version that has it, in the lists, the TV Guide and the player.
- **Your own channel lists:** make lists such as *Sport* or *News* with **+ New list**, add channels from their menu (hold a channel, right-click it or press Menu), and put them in your own order with **Edit**. Favorites can be put in order too. Inside a list, the number keys and channel up/down follow the list.

### Player (Android app)
- **Sound and subtitle sync** in steps of 0.1 seconds, from the player's options. It's remembered for each channel, film and series, and uses the VLC engine.
- **Touch lock:** lock the screen so taps don't pause or skip. Hold the lock to unlock.
- **Stream info:** picture size, video and sound format, and bitrate.

### Faster
- Big libraries open faster: worked-out titles are saved with the library, so opening skips most of the work (about a third faster on slow TV boxes).
- Background updates run in small steps, so the screen no longer freezes while the library updates.

### Settings
- **Storage:** how much space the library, pictures and downloads use, with a button to clear the picture cache.

## Build 15 · 23 Dec 2026

### New layout
- **Phones:** your profile is now a tab at the bottom, next to My List. It opens a panel from the bottom with your profiles, account, Downloads and Settings.
- **Landscape, tablets and TV:** profile and Settings open in a panel on the right that scrolls, so everything can be reached.
- **Phones on their side:** the side menu always fits (My List included), the banner fits the screen, and the search field has the microphone at its end.
- The side menu no longer pops open when you tap it on a touch screen.

### New
- **Downloads** (phones and tablets): save films and episodes to watch without a connection. Wi-Fi only, unless you allow mobile data in Settings.
- **Choose your channel countries:** big channel lists are trimmed to the countries you watch, in Live TV, the TV Guide and search. Change it any time in Settings.
- **Customize Home:** hide rows and change their order, for each profile (button at the bottom of Home).
- **Mobile data saver:** on mobile data, Full HD comes before 4K, you're asked before a 4K film, and pictures are smaller.
- **Sound with the screen off** (off unless you turn it on in Settings): the sound keeps playing, with play and pause on the lock screen and from Bluetooth headphones.
- **Copy diagnostics** (Settings → Help): a short report to send along when something doesn't work. It has no passwords or account names.
- **Update check every time you open the app**, with this list of what's new before you install.

### Faster
- Posters and backgrounds load in the size each spot needs instead of full-size originals: less data, faster pages and smoother scrolling on TV boxes.

## Build 13 · 23 Dec 2026

- The page no longer turns wider than a phone screen while the library updates.
- The channel list reaches the bottom of the screen on every phone and tablet.
- TV Guide list: the Replay button no longer covers the replay icon, and times stay on one line.
- Provider heading channels such as "##### FAVORITES #####" stay out of On now.

## Build 12 · 23 Dec 2026

- Titles are merged by their TMDB ID first, so the same film in several languages becomes one card, with *Not the same movie?* and *Same movie as…* to fix it by hand.
- Cleaner titles, working backdrops, preferred version (language and quality), collections and a varied *More like this*.
- Filters, *Surprise me*, long-press menu, *Mark as watched*, *Hide this title*, service rows, people rows, original titles and a New episodes row.
- TV Guide search, three days back, the provider's clock, one stream at a time, sound and picture badges, secure connection and new-episode notifications.
- Swedish interface and a new README.

## Earlier builds

The StreamMe design, profiles, parental PIN, programme reminders, backup and restore, backup servers, picture-in-picture, the TV Guide with replay, and the ExoPlayer and VLC player.
