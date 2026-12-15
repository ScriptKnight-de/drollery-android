# Drollery for Android

The Android app for [Drollery](https://github.com/ScriptKnight-de/Drollery), your self-hosted library for everything funny.
**Share** things into it from any app, **browse** and **play** your library, **organise** it, and **clip** what you find.

| Library | An item | Dark |
|---|---|---|
| <img src="docs/library.jpg" width="240" alt="The library"> | <img src="docs/item.jpg" width="240" alt="One item"> | <img src="docs/dark.jpg" width="240" alt="The library in dark mode"> |

## What it does

### Share and clip

Choose *Clip to Drollery* in the share sheet of any app:

- a web page: like the browser extension, the app shows the pictures, videos and sounds on it (a Google Images link shows the
  full picture and what is on the page it came from), and you pick one or several. Or pick nothing and save the link, and
  your server downloads what is behind it (best for YouTube and other video sites);
- pictures, videos and sounds, one or many. Files Drollery cannot take (documents, SVG) are pointed out before anything
  is sent;
- a post on X or Twitter, TikTok, Instagram, Vimeo or Reddit: your server downloads the video or pictures of the post itself (the page
  does not show them to a phone), so there is nothing to pick;
- text: saved as a card picture. In many apps you can also select text and pick *Clip to Drollery* from its menu.

Add a title, description, tags and people before saving. The **+** button in the app clips from inside it: paste from the
clipboard, choose files, take a photo, or type a link.

Several audio files can be saved as one **album or audiobook** (artist and cover included), one video as a **movie, parody
or synchro** (with its original title). Afterwards the app offers the online search of the details (MusicBrainz for albums,
TMDB or IMDb for movies).

| The + button | Pick from a page | Add the details |
|---|---|---|
| <img src="docs/add.jpg" width="240" alt="The ways to clip from inside the app"> | <img src="docs/share-page.jpg" width="240" alt="Pictures of a shared web page, two of them picked"> | <img src="docs/share-details.jpg" width="240" alt="Saving a text with title, tags, description and people"> |

### Browse and play

Search and filter by type. GIFs move in the library, and sounds play with one tap on their card. Pictures, GIFs and videos
go **fullscreen** (pinch to zoom a picture; a wide video turns the screen). A video's controls sit under the picture and
never cover it. Pull the library down at the top to refresh it.

Albums and audiobooks play track after track, with previous and next. Sound plays in the background: albums, audiobooks and
sounds go on when you leave the app or lock the phone, with controls and cover on the lock screen, in the notification and
on your headset. It pauses for calls and when you unplug headphones. Videos pause when you leave.

While something plays, a small bar at the bottom of every other screen pauses, skips and stops it; a tap on its title
opens where it comes from. (On the soundboards it only shows for an album: their pads control single sounds.)

**Soundboards** are in the menu at the top of the library. Tap a pad to play its sound, tap again to stop. Press the pencil
to add sounds, drag them into order, rename or delete a board; or add a sound from its own page. Boards are shared with the
web app.

| An album | A sound | A soundboard |
|---|---|---|
| <img src="docs/album.jpg" width="240" alt="An album with its player and tracks"> | <img src="docs/sound.jpg" width="240" alt="The page of a sound with its big button"> | <img src="docs/soundboard.jpg" width="240" alt="A soundboard with six pads, one playing"> |

### Organise

- **Tags** are typed as labels, with suggestions from your library. On an item's page, tap one of yours to take it off, or
  one of the AI's to keep it.
- **People** are in the same menu as the soundboards. Create them with every field the web form has (alias, name, birthday,
  gender, link, picture), edit them later, and add them to items. People show with a small portrait wherever they appear.
- **Several at once:** press and hold a card to start picking, tap more cards, then tag them, add or remove people, start
  the AI steps or delete them. A delete can be undone for a minute.
- **Jobs**, in the same menu, lists what your server is working on. Cancel a waiting job or a long one that is running,
  run a failed one again or take it off the list, one by one or all failed ones at once.
- **Tasks** on an item's page start tagging and describing, transcribing, or the online search of an album's or movie's
  details.

| Several at once | Tags and people | A person |
|---|---|---|
| <img src="docs/select.jpg" width="240" alt="Three cards picked in the library"> | <img src="docs/tags.jpg" width="240" alt="Tags and people on the page of an item"> | <img src="docs/people.jpg" width="240" alt="The form of a person with picture"> |

### Cut, card image, share

- **Cut** a clip or sound down to the part that matters: play it, take "start here" and "end here" or drag the two ends,
  play the cut, and make it a new item with the same title, tags and people. Or let it replace the original.
- **Card image:** choose the picture an item shows in the library: a video frame (a slider picks the moment), a square cut
  from it, or your own picture. A picture that is not good enough is reset to automatic with one tap.
- **Share** the file itself to a messenger, or make a share link for a time you choose. Every song of an album has its own
  share button. The "Open links" panel on an item's page lists the links that still work, with how often they were opened,
  and revokes any of them.

| Cut | Card image | Open links |
|---|---|---|
| <img src="docs/cut.jpg" width="240" alt="Choosing the part of a sound to keep"> | <img src="docs/card-image.jpg" width="240" alt="Choosing the square an item shows in the library"> | <img src="docs/open-links.jpg" width="240" alt="The open links of an item"> |

### Make it yours

Under *Settings*: the language (as the phone, English or Deutsch), light, dark or like the phone, the three styles of the web
app (Playful, Plain, Pixel), ten highlight colors, and small, medium or large cards. The app icon follows the phone's light
or dark theme and Android's themed icons. On Android 13 or newer the phone's own per-app language setting works too.

| Settings | Pixel style | Plain, small cards |
|---|---|---|
| <img src="docs/settings.jpg" width="240" alt="Language and appearance settings"> | <img src="docs/pixel.jpg" width="240" alt="The library in the Pixel style"> | <img src="docs/plain.jpg" width="240" alt="The library in the Plain style with small cards"> |

## Which Drollery server it needs

Some features need a newer server than the basics:

| Feature | Drollery |
|---|---|
| Albums and audiobooks, with their tracks | 0.26 |
| Soundboards | 0.28 |
| Several at once, tags, people, tasks, online search | 0.29 |
| Portraits of people, the full person form | 0.29.1 |
| Editing people | 0.29.2 |
| The list of open links, with the song a link is for | 0.29.3 |
| Cut, card image, making albums and movies | 0.30 |
| Cancelling and deleting jobs (the list and running a failed one again work before) | 0.33 |

The app says so when the server is too old for something you try.

Two safeguards need a server newer than 0.30.1. With one, a soundboard that was changed somewhere else in the meantime is
not overwritten: the app says so and shows it as it is now. And title, tags and people travel with the file itself, so they
are not lost when the answer to an upload is. Older servers work as before. Before 0.29 a deleted item cannot be brought
back, and the app says that when it asks.

## Set it up

1. Download the APK from the releases page ([GitHub](https://github.com/ScriptKnight-de/drollery-android/releases)) and install it (Android 8 or newer). An update installs over the old version and keeps your settings.
2. In Drollery on the web, open **Settings > API keys** and create a key of the kind *Android app*.
3. In the app, enter your server's address and the key.

A password manager such as Bitwarden can save and fill these: the address as the user name, the key as the password.

The address must use `https://`. Plain `http://` is accepted only for a server in your own network.
What the app may do follows the role of the key's owner: with a viewer's key you can browse but not save.

## Privacy

The app talks to your Drollery server. When you share a web page into it, your phone also loads that page and its pictures,
so you can choose from them. No analytics, no accounts with anyone. The address and key are kept in the app's private
storage, which is left out of backups and phone-to-phone transfers. [PRIVACY.md](PRIVACY.md) ([Deutsch](PRIVACY.de.md)) says it in full, also about
the AI steps and permissions; the app shows it under *Settings*.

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
The pictures in `docs/` are scaled-down copies of what `ScreensTest` and `DocsPicturesTest` write there. The second runs only
with `DROLLERY_DOCS_PICTURES=1` as well, against a demo library with the titles it looks for.

## How it is built

```
core/   plain Kotlin, no Android: the HTTP API, reading shared text, the server address rules
app/    Jetpack Compose
          MainActivity     setup, library, one item
          PlaybackService  plays sound independently of any screen (Media3 media session)
          ShareActivity    everything that is saved goes through here, shared from outside or picked inside the app
```

MIT licensed, see [LICENSE](LICENSE). The fonts are under the SIL Open Font License:
[Almendra](licenses/Almendra-OFL.txt) and [Pixelify Sans](licenses/PixelifySans-OFL.txt). The libraries in the app and their
licences are listed in [licenses/THIRD-PARTY.txt](licenses/THIRD-PARTY.txt).

---

<p align="center">
  <sub>Free and open source. If it saves you time, you can say thanks on Ko-fi.</sub><br>
  <a href="https://ko-fi.com/scriptknight"><img src="docs/kofi_logo.png" alt="Support me on Ko-fi" height="36"></a>
</p>
