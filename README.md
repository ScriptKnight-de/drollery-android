# Drollery for Android

The Android app for [Drollery](https://github.com/ScriptKnight-de/Drollery), your self-hosted library for everything funny.
**Share** things into it from any app, **browse** your library, and **clip** what you find.

| Library | An item | Dark |
|---|---|---|
| <img src="docs/library.jpg" width="240" alt="The library"> | <img src="docs/item.jpg" width="240" alt="One item"> | <img src="docs/dark.jpg" width="240" alt="The library in dark mode"> |

## What it does

**Share into Drollery.** Choose *Clip to Drollery* in the share sheet of any app:

- a web page: like the browser extension, the app shows the pictures, videos and sounds on it, and you pick one or
  several. Or pick nothing and save the link, and your server downloads what is behind it (best for YouTube and other
  video sites);
- pictures, videos and sounds, one or many. Files Drollery cannot take (documents, SVG) are pointed out before anything
  is sent;
- text: saved as a card picture. In many apps you can also select text and pick *Clip to Drollery* from its menu.

Add a title, description, tags and people before saving.

**Browse.** Search and filter by type. GIFs move in the library, and sounds play with one tap on their card. Pictures,
GIFs and videos go **fullscreen** (pinch to zoom a picture; a wide video turns the screen). A video's controls sit under
the picture and never cover it. For each item: send the **file**
to a messenger, create a **share link**, edit, delete, or open it in the browser.

**Albums and audiobooks** play track after track; tap one to jump to it. This needs Drollery 0.26 or newer on the server.
**Sound plays in the background:** albums, audiobooks and sounds go on when you leave the app or lock the phone, with
controls and cover on the lock screen, in the notification and on your headset. It pauses for calls and when you unplug
headphones. Videos pause when you leave.

**Soundboards.** The button at the top of the library opens your boards. Tap a pad to play its sound, tap again to stop.
Press the pencil to add sounds, drag them into order, rename or delete a board; or add a sound from its own page. Boards
are shared with the web app. This needs Drollery 0.28 or newer on the server.

**Cutting.** A clip or sound has a Cut button: play it, take "start here" and "end here" or drag the two ends, play the cut, and
make it a new item with the same title, tags and people (or let it replace the original). **Card image:** choose the picture an
item shows in the library: a video frame, a square cut from it, or your own picture. **Albums and movies:** several audio files
can be saved as one album or audiobook, a single video as a movie, parody or synchro, each with an online search of its details
afterwards. All of this needs Drollery 0.30 or newer on the server.

**Language.** Settings has a language choice: as the phone, English or Deutsch. The app changes at once. On Android 13 or newer
the phone's own per-app language setting works too.

**Sharing.** Every song of an album has its own share button: send the file itself, or make a link to just that song. The
"Open links" panel on an item's page lists the links that still work, with how often they were opened, and revokes any of
them (this needs Drollery 0.29.3 on the server).

**Several at once.** Press and hold a card to start picking; tap more cards, then tag them, add or remove people, start the
AI steps or delete them (a delete can be undone for a minute). **Tags** are typed as labels with suggestions from your
library, and a tag on an item's page is removed by a tap. **People** are in the menu next to the refresh button, next to
the soundboards, and can be created there or while choosing. **Tasks** on an item's page start tagging, transcribing or the
online search for album and movie details. Pull the library down at the top to refresh it. All of this needs Drollery 0.29
or newer on the server (0.29.2 for the pictures of people, the full person form and editing people).

**Clip from inside the app.** The **+** button: paste from the clipboard, choose files, take a photo, or type a link.

**Make it yours.** Under *Settings*: light, dark or like the phone; the three styles of the web app (Playful, Plain,
Pixel); ten highlight colors; and small, medium or large cards. The app icon follows the phone's light or dark theme and
Android's themed icons.

English and German.

## Set it up

1. Install the APK (Android 8 or newer).
2. In Drollery on the web, open **Settings > API keys** and create a key of the kind *Android app*.
3. In the app, enter your server's address and the key.

A password manager such as Bitwarden can save and fill these: the address as the user name, the key as the password.

The address must use `https://`. Plain `http://` is accepted only for a server in your own network.
What the app may do follows the role of the key's owner: with a viewer's key you can browse but not save.

## Privacy

The app talks to your Drollery server. When you share a web page into it, your phone also loads that page and its pictures,
so you can choose from them. No analytics, no accounts with anyone. The address and key are
kept in the app's private storage, which is left out of Android backups. Its permissions are internet access, and what
playing sound with the screen off needs (a foreground service and keeping the phone awake meanwhile).

## Build

JDK 17 and the Android SDK (platform 34). Point `local.properties` at the SDK (`sdk.dir=...`).

```sh
./gradlew :app:assembleDebug                  # app/build/outputs/apk/debug/
./gradlew :core:test :app:testDebugUnitTest   # tests, no device needed
./gradlew :app:lintDebug
```

For a signed release, set the variables from [.env.example](.env.example) (keep the keystore outside the repository),
then `./gradlew :app:assembleRelease`.

Some tests talk to a real server and are skipped unless `DROLLERY_TEST_URL` and `DROLLERY_TEST_KEY` are set. Use a demo
library: they add items and remove them again. The app tests also write pictures of the screens to `app/build/screens/`.

## How it is built

```
core/   plain Kotlin, no Android: the HTTP API, reading shared text, the server address rules
app/    Jetpack Compose
          MainActivity     setup, library, one item
          PlaybackService  plays sound independently of any screen (Media3 media session)
          ShareActivity    everything that is saved goes through here, shared from outside or picked inside the app
```

MIT licensed, see [LICENSE](LICENSE). The fonts are under the SIL Open Font License:
[Almendra](licenses/Almendra-OFL.txt) and [Pixelify Sans](licenses/PixelifySans-OFL.txt).
