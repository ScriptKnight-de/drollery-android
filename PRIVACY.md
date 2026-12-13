# Privacy: Drollery for Android

The app is a client for a Drollery server that you, or someone you trust, run. Its developer runs no service for it and
receives no data from it. There are no analytics, no advertising and no tracking.

## What leaves your phone, and where it goes

- **To your Drollery server:** the API key, and everything you save, change, search for or share from the app.
- **To the site of a web page you share into the app:** your phone loads that page and the pictures on it so that you can
  choose from them. That site, and the hosts its pictures come from, see your IP address and the address of the shared page.
- **To Ko-fi:** only if you tap "Support on Ko-fi", which opens ko-fi.com in your browser.
- **To the download site** (GitHub): when you download the app or an update there. The app itself does not check for updates.

## AI features

"Tag and describe (AI)" and "Transcribe (AI)" ask your server to process the item. Which model does that, on the server
itself or at an outside provider, is set up on the server. Ask whoever runs it where your files go.

## What stays on the phone

The server address and the API key are kept in the app's private storage and are left out of cloud backups and
phone-to-phone transfers. Copies of files you send to other apps and photos taken from the app stay in the app's cache until
the next one replaces them, you disconnect, or Android clears the cache. "Disconnect" removes the address, the key and the
cache.

## Permissions

Internet access and seeing whether there is a network connection; a foreground service and keeping the phone awake, so
that sound goes on with the screen off.

## Who is responsible for your library

Whoever runs the Drollery server you connect to. Ask them about access to your data, correction and deletion.

## Contact

Open an issue at <https://github.com/ScriptKnight-de/drollery-android/issues>.
