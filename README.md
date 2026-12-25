# Heim

Calm, large-tile home screen for Google TV / Android TV, for older users and the person who looks after them.

Forked from [navadeepnaidu7/kanso-tv](https://github.com/navadeepnaidu7/kanso-tv). The Android package is still `com.navadeep.kanso.tv`, so an update installs over the app already on the box.

Current version: 1.5.

> **This project builds on [navadeepnaidu7/kanso-tv](https://github.com/navadeepnaidu7/kanso-tv), which was only possible because of [teja2495/my-toolkit-tv](https://github.com/teja2495/my-toolkit-tv)** by Teja Karlapudi.
> The original launcher (app loading, the app menu, hidden apps, the Accessibility-based Home button takeover and one-click force stop) is their work. Thank you.

## Shipped

- High-contrast theme, larger type, 4-column tiles
- Dock of favorite apps (YouTube, Netflix, Prime Video, Disney+, Spotify, YouTube Music, ambient mode, Chrome when installed)
- Caregiver PIN. Empty means unlocked. When set, Customize and Settings ask for it
- "Caregiver lock on" under the clock while a PIN is set
- Caregiver phone, set in Customize. Call button appears on the clock only when a number is saved
- First-run hint
- Home button takeover, plus a boot/update check that puts Heim back if it was already chosen
- A few stock system packages hidden on first launch
- Customize pages for last status and About
- Status log on each open (`RemoteAgent` in logcat, also stored for the status page)

## Not in this build

Live remote control (a caregiver phone changing the box over the network) needs an endpoint you choose. The app only records local status today. It does not open a server, MQTT broker, or cloud account.

## Install on Google TV Streamer 4K

```bash
./gradlew assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
adb shell pm grant com.navadeep.kanso.tv android.permission.WRITE_SECURE_SETTINGS
```

Open the app, then Customize, then Home Screen, and choose Heim. Or turn on the Heim accessibility service.

## Build

```bash
./gradlew assembleRelease
```

Release is signed with the debug key. minSdk 28.

## License

MIT

## Credits

- Original launcher: [teja2495/my-toolkit-tv](https://github.com/teja2495/my-toolkit-tv) by Teja Karlapudi, redesigned by [navadeepnaidu7/kanso-tv](https://github.com/navadeepnaidu7/kanso-tv).
- Woodblock prints: [The Metropolitan Museum of Art](https://www.metmuseum.org/about-the-met/policies-and-documents/open-access) Open Access collection (CC0).
- Weather: [Open-Meteo](https://open-meteo.com/) (CC BY 4.0); location from [ipwho.is](https://ipwho.is/) and [ipapi.co](https://ipapi.co/).
- Earth photography: [NASA Image and Video Library](https://images.nasa.gov/), courtesy of the International Space Station crews.
- Bundled nature photos: Wikimedia Commons, see [ATTRIBUTION.md](ATTRIBUTION.md).
- Custom URL tiles and channel lists: see [sample-config/README.md](sample-config/README.md).
