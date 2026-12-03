# myJLT — Android TV

Netflix-style home for Jumeirah Lakes Towers on Android TV / Google TV (built for a TCL BeyondTV, Android 9, 1080p).

## On screen
- **Hero** at the top follows the focused card: big title, green "In 6 days", date · time, price chip, description, venue. The backdrop fades in and slowly pushes in (Ken Burns).
- **Coming up in JLT** – next 5 events from https://jlt.ae/calendar (title | date).
- **Cinema Under the Stars** – next 2 films from https://jlt.ae/calendar/cinema-under-the-stars (poster, date, 7:30 PM). The hero shows the poster over the JLT Park cinema backdrop.
- **Top 5 JLT news** – newest 5 stories about JLT from official UAE sources only (WAM, Dubai Media Office, DMCC/JLT, RTA, Dubai Municipality, Dubai Police, DEWA, u.ae, any *.gov.ae). Netflix "Top 10" style numerals.
- **OK** on any card opens a detail screen with a QR code for the original page. **BACK** closes it.
- **Up** from the first row reaches **Refresh**.

## Data
- Everything is fetched on the TV itself; no backend or API keys.
- jlt.ae pages are parsed by text pattern (dates like `09 Mar`, `Nov 07`, `<h3>` titles, `alt="… poster"`), not CSS class names.
- News: Google News RSS (with `site:` filters, plus a broad query filtered by source domain) and Bing News RSS, merged, de-duplicated, newest first. Non-official outlets are dropped.
- Refreshes on launch, every 3 hours while open, and on return if older than 1 hour. The last good copy is cached; if a source fails or parses empty, the saved copy is kept.

## Build & install
```
./build.sh                      # needs: aapt dalvik-exchange apksigner zipalign android-sdk-platform-23 default-jdk libzxing-core-java
adb connect <tv-ip>:5555
adb install -r myJLT.apk
```

## Where to tweak
- Number of items: `Repo.N_EVENTS / N_MOVIES / N_NEWS`
- Official news domains: `Parsers.OFFICIAL`
- Colours: top of `MainActivity`
- Parser tests (desktop JVM): `test/T.java` with sample pages in `test/`
