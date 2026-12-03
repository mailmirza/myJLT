# myJLT — what's on in JLT, on your Android TV

A big-screen, remote-friendly TV app for people who live or work in **Jumeirah Lakes Towers (JLT), Dubai**. It shows:

- **Coming up in JLT** – the next 5 community events from the JLT calendar
- **Cinema Under the Stars** – the next 2 open-air films at JLT Park
- **Top 5 JLT news** – the latest JLT stories from official UAE sources only (WAM, Dubai Media Office, DMCC, RTA, Dubai Municipality, Dubai Police and other `.gov.ae` sites)

Move with the remote and the big preview at the top follows you. Press **OK** on any card for details and a **QR code** to open the original page on your phone.

![myJLT home screen on Android TV](screenshots/01-home.png)

| | |
|---|---|
| ![Browsing upcoming events](screenshots/02-events.png) <br> **Events:** the preview follows the card you select | ![Cinema Under the Stars row](screenshots/03-cinema.png) <br> **Cinema:** the next open-air films at JLT Park |
| ![Top 5 JLT news](screenshots/04-news.png) <br> **News:** latest JLT stories from official sources | ![Event details with QR code](screenshots/05-details.png) <br> **Details:** press OK, scan the QR to open on your phone |

> **Unofficial community app.** myJLT is not affiliated with, endorsed by or connected to DMCC or JLT. Event, cinema and news content belongs to its publishers; the app shows titles, dates and short descriptions with links back to the source.

---

## Install on your TV

Works on Android TV and Google TV (Android 5.0 or newer), including TCL, Sony, Philips, Hisense, Chromecast with Google TV and Fire TV.

### Easiest way: the Downloader app

1. On your TV, open the **Play Store** (Fire TV: Appstore), search for **Downloader** by AFTVnews and install it.
2. Open Downloader. When the TV asks, allow it to **install unknown apps** (Settings → Apps → Security & restrictions → Unknown sources → Downloader → On).
3. In Downloader's address box, type:
   ```
   https://github.com/mailmirza/myJLT/releases/latest/download/myJLT.apk
   ```
4. Press **Go**, then **Install**. myJLT appears in your TV's apps row.

### For developers: adb

```
adb connect <tv-ip>:5555
adb install -r myJLT.apk
```

### Updating

Download the newest APK from [Releases](https://github.com/mailmirza/myJLT/releases) the same way and install it over the old one. You don't need to uninstall first.

---

## How it works

- Everything is fetched by the TV itself. There's no server, account, tracking or API key.
- Events and films are read from the public pages at [jlt.ae/calendar](https://jlt.ae/calendar) and [Cinema Under the Stars](https://jlt.ae/calendar/cinema-under-the-stars).
- News comes from Google News and Bing News search feeds and keeps only stories from official UAE government sources.
- The app refreshes when you open it, every 3 hours while it's open, and when you come back after an hour. If a site is down, it keeps showing the last saved copy.
- If jlt.ae changes its page design, a row may go empty until the app is updated. Please [open an issue](https://github.com/mailmirza/myJLT/issues) if you see that.

**Permissions:** Internet only.

---

## Build from source

No Android Studio or Gradle needed, just the command-line SDK tools (Ubuntu/Debian or WSL on Windows):

```
sudo apt install aapt dalvik-exchange apksigner zipalign android-sdk-platform-23 default-jdk
./build.sh                                                    # test build, debug key
KEYSTORE=~/keys/myjlt-release.jks KEYSTORE_PASS=... ./build.sh   # release build
```

| What | Where |
|---|---|
| Number of items per row | `Repo.N_EVENTS / N_MOVIES / N_NEWS` |
| Official news domains | `Parsers.OFFICIAL` |
| Colours | top of `MainActivity` |
| Version | `AndroidManifest.xml` and `BuildConfig.java` |
| Parser tests (desktop JVM) | `test/T.java`, with sample pages in `test/` |

## Licence

[MIT](LICENSE) © 2026 Kashif Mirza
