# Edition for Galaxy Z Fold8

A small native shell around a self-hosted Edition server. The reader itself comes from your server;
the app adds what a web page cannot do alone: choosing the server, saying why a connection failed,
keeping clear of the system bars and keyboard, opening article links in the browser, the file
picker for OPML import, and keeping the page alive while the phone is folded or turned.

It uses platform APIs only and runs on Android 8 and later. It has no JavaScript bridge. On a phone
with a hinge sensor it adds `EditionFold/1` to the user agent, which is how the reader knows it is
on a foldable.

## First launch

The app asks for the address of your Edition server. A bare name such as `edition.example.com` means
`https://edition.example.com`. Only the host and port are kept, because Edition is always served
from the root of a host. The address is saved once Edition has started from it, so a failed attempt
never replaces a server that works.

If a server cannot be reached, answers with an error, or sends a page in which Edition does not
start, the prompt comes back with the host and the reason. You can retry or edit the address.

## HTTPS

The address must be `https://`. Plain `http://` is accepted only for `localhost`, `127.0.0.1` and
`10.0.2.2` (the host machine, as seen from the Android emulator). Offline reading needs HTTPS as
well: the service worker that stores articles only runs on a secure origin.

One way to get HTTPS for a private server is Tailscale. This publishes port 8080 inside your
tailnet and prints the `https://` address to enter in the app:

```sh
tailscale serve --bg 8080
```

## Changing the server later

Long-press the app icon and choose **Change server**. The page you were reading stays open behind
the prompt; Back returns to it.

## Signing in

Password and OIDC sign-in stay inside the app. Google refuses sign-in from embedded web views, so a
server that only offers Google sign-in cannot be used here. Open it in Chrome instead.

## Build

JDK 17 and the Android SDK (platform 36) are required.

```sh
cd android
./gradlew assembleDebug assembleRelease testReleaseUnitTest lint
```

| Output | Application ID |
| --- | --- |
| `app/build/outputs/apk/debug/app-debug.apk` | `ai.twolab.edition.debug` |
| `app/build/outputs/apk/release/app-release.apk` | `ai.twolab.edition` |

Both are signed with the debug key of the machine that built them (`~/.android/debug.keystore`), so
they install without a private keystore. An APK built on another machine has another key. Android
refuses it as an update until the installed app is removed, and removing the app also removes the
saved server, the sign-in and the offline articles. Replace `signingConfig signingConfigs.debug` in
`app/build.gradle` before publishing.

To skip the first-launch question, build the address in. The same HTTPS rule applies to it.

```sh
./gradlew assembleRelease -PeditionServerUrl=https://edition.example.com
```

## Test over USB without HTTPS

`adb reverse` makes a server on the computer appear as `localhost` on the phone. That counts as a
secure origin, so offline reading can be tested too.

```sh
adb install -r app/build/outputs/apk/release/app-release.apk
adb reverse tcp:8080 tcp:8080
```

Then enter `http://localhost:8080` in the app, including the `http://`.
