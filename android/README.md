# Edition for Galaxy Z Fold8

This is a small native WebView shell around the self-hosted Edition reader. It keeps the reader's
PWA behavior, adds a server URL picker on first launch, and declares a resizable full-sensor
activity so the same APK works on the Fold8 cover and unfolded displays.

## Build

```sh
cd android
./gradlew assembleDebug
./gradlew assembleRelease
```

`app/build/outputs/apk/debug/app-debug.apk` is signed with the debug key for direct device QA.
The release output is also debug-signed in this fork so it can be installed without a private
keystore. Replace `signingConfig signingConfigs.debug` in `app/build.gradle` before publishing.

To point the shell at a local or Tailscale Edition server, pass a Gradle property at build time.

```sh
./gradlew assembleRelease -PeditionServerUrl=https://edition.example.com
```

If the server is unreachable, the app opens a URL picker and stores the next URL locally.
