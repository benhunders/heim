# Home (Kanso fork) for Google TV

Calm, large-tile home screen for Google TV / Android TV, adapted for older users and remote support.

Forked from [navadeepnaidu7/kanso-tv](https://github.com/navadeepnaidu7/kanso-tv) (itself based on teja2495/my-toolkit-tv).

## Senior / caregiver changes

- Higher-contrast colors and larger type
- Fewer columns → larger tiles
- Caregiver PIN (stored in prefs; empty = unlocked) ready for gating Customize / Settings
- HomeHealthReceiver re-asserts the accessibility home takeover after boot or package replace (when WRITE_SECURE_SETTINGS is granted)

## Install on Google TV Streamer 4K

```bash
./gradlew assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
adb shell pm grant com.navadeep.kanso.tv android.permission.WRITE_SECURE_SETTINGS
```

Then open the app → Customize → Home Screen to take over Home, or grant the accessibility service.

Package remains `com.navadeep.kanso.tv` for now.

## Build

Open in Android Studio or:

```bash
./gradlew assembleRelease
```

Release is signed with the debug key for easy sideload. minSdk 28.

## License

MIT (see LICENSE).
