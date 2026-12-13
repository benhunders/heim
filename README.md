# Home (Kanso fork) for Google TV

Calm, large-tile home screen for Google TV / Android TV, adapted for older users and remote support.

Forked from navadeepnaidu7/kanso-tv (based on teja2495/my-toolkit-tv).

## Current features (v1.3)

- High-contrast theme and larger type
- Larger tiles (4 columns)
- Caregiver PIN (set in Customize; empty = unlocked) gates Customize and Settings
- “Caregiver lock on” label on the clock header when a PIN is set
- Caregiver phone number (set in Customize) + Call button on the clock header (only when a number is set)
- First-run hint pointing at the Call button
- HomeHealthReceiver re-asserts accessibility home takeover after boot / update
- On first launch, a few stock system apps are hidden by default
- RemoteAgentStub logs home-takeover state, version, and package, and stores last status (ready for later remote agent)
- Larger Call button with label

## Install on Google TV Streamer 4K

```bash
./gradlew assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
adb shell pm grant com.navadeep.kanso.tv android.permission.WRITE_SECURE_SETTINGS
```

Open the app → Customize → Home Screen to take over Home, or enable the accessibility service.

Package: `com.navadeep.kanso.tv`

## Build

```bash
./gradlew assembleRelease
```

Release is signed with the debug key. minSdk 28.

## License

MIT

- Last status view in Customize
- About page with version
