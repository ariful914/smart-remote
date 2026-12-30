# Smart Remote

A native Android remote built with Kotlin and Jetpack Compose. It discovers Android TVs over local Wi-Fi, supports manual IP entry, pairs with Android TV Remote Protocol v2, and provides navigation, volume, playback, voice commands, and TV power controls.

## One APK for phone and Android TV

Install the same APK on both devices. The launcher chooses the controls on a phone and the receiver on a TV. For a local debug APK, run `.\gradlew.bat :app:assembleDebug` with JDK 17 and Android SDK 36. The output is `app/build/outputs/apk/debug/app-debug.apk`.

- **Remote and devices** — Connect to the same local network, choose Find TV, and enter the six characters shown by Android TV. The TV must support Android TV Remote v2. Disconnect stops retries. Forget also removes the saved pairing from this phone.
- **Keyboard** — Focus an editable TV field before sending text. TV backspace and enter act directly on that field. Remote input support varies by app.
- **Air mouse** — Open Smart Remote on the TV, enable Smart Remote Touchpad in Accessibility and scan the QR from the phone or enter the separate six-digit PIN. Only use this on a trusted private network. The touchpad uses a separate, unencrypted LAN connection. Tap to select, hold to long press and use two fingers to scroll.
- **Apps** — Use Browse apps on TV, or open TV apps on the receiver if the TV cannot open app links. Navigate with the directional pad. Manage opens Android settings for that app. Only installed TV launcher apps are listed.
- **Media** — Use TV playback and number keys, or play a direct HTTPS media URL and select a Google Cast receiver. Web pages and subscription links may require the provider's app. Screen sharing opens the phone's Android casting settings where available.
- **Protection** — Use the shield on the phone or Ad & tracker filtering on TV. Each device needs its own VPN consent. DNS filtering can miss in-stream ads. Under Lists, full YouTube blocking is optional and remains enabled for previous AdShield users. Phone call screening is optional on supported Android 10+ devices. Android 11+ can also block incoming calls that fail carrier verification. Unverified calls alone do not trigger that rule.

## Build a release APK

Use Android Studio's signed APK flow or configure release signing, then place the installable APK at `app/release/app-release.apk`.

## Publish a GitHub release

Install GitHub CLI and authenticate once with `gh auth login`. From the project root, preview the APK and release tag:

```powershell
.\Publish-Release.ps1 -Apk app/release/app-release.apk
```

Publish the release:

```powershell
.\Publish-Release.ps1 -Apk app/release/app-release.apk -Publish
```

The tag defaults to the app's `versionName` with a `v` prefix, for example `v1.0`. If the release exists, the script replaces the APK asset with the same filename. You can override the release metadata:

```powershell
.\Publish-Release.ps1 -Apk app/release/app-release.apk -Tag v1.1 -Title "Smart Remote 1.1" -Notes "Voice search and remote improvements" -Publish
```

For a test release, add `-Prerelease`.

The APK must be signed for installation. Keep keystores and signing passwords out of Git.
