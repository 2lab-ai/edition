# Loop: fold8-device-ready

Status: in-progress

## Round 1: make it work at real sizes

WU rows (branch `feat/galaxy-fold8-editorial`, main checkout):

| ID | Scope | Status |
| --- | --- | --- |
| WU-A | `web/` layout, detection, dark theme, tests | 🔴 |
| WU-B | `android/` shell | 🔴 |
| WU-C | device script, workflow guards, docs, demo media, PR text | 🔴 |

## Build facts

- `npm --prefix web run typecheck`, `npm --prefix web test -- --run`, `npm --prefix web run build`
- `go vet ./...`, `go test -race -count=1 ./...`
- `CGO_ENABLED=0 go build -tags embed -o <out> ./cmd/edition`, run with `serve`
- Android: JDK 17, `cd android && ./gradlew assembleDebug assembleRelease`
- Emulator: image `android-36/google_apis`, panel 1848 x 2448 at 420 dpi gives 704 x 933 CSS px

## Open gaps (baseline 2026-12-23, HEAD 3c2d0fb, released APK 5f617b04)

| ID | Gap | Evidence | Status |
| --- | --- | --- | --- |
| G1 | Newspaper layout never turns on | WebView 704 x 933 portrait and 933 x 704 landscape, `data-device` null | 🔴 |
| G2 | First launch blank for about 157 s when `10.0.2.2` drops packets | timed on emulator with an iptables DROP rule | 🔴 |
| G3 | Library tab shows nothing when the Fold8 rules are on | `styles.css:884` `display:none !important`; Codex P1 on PR #1 | 🔴 |
| G4 | Dark theme unreadable on the Fold8 Front Page | `styles.css:688` fixed light paper; Codex P2 on PR #1 | 🔴 |
| G5 | Unstyled "Edition" line above the Front Page on every other device | `.edition-wordmark` has no default rule; seen at 704 and 933 px | 🔴 |
| G6 | iPads lose their sidebar | trigger is any coarse pointer at 760 x 900 or more | 🔴 |
| G7 | Status bar covers header controls in landscape, gesture bar covers tab labels in portrait | baseline captures | 🔴 |
| G8 | A failed script load leaves a blank page with no way out | `ERR_CONNECTION_ABORTED` on the JS bundle, `#root` empty, no prompt | 🔴 |
| G9 | Mark read and More/Less hidden on Fold8; custom topic names unstyled | `.edition-topic-card > div:last-child`, `span:first-of-type` | 🔴 |
| G10 | Import OPML does nothing in the APK | no `onShowFileChooser` | 🔴 |
| G11 | External links replace Edition inside the shell | `shouldOverrideUrlLoading` always false | 🔴 |
| G12 | Demo media and README show a viewport no Fold8 has | 1768 x 2208 CSS px, Fold7-style UA `SM-F966N` | 🔴 |
| G13 | PR title says docs only, body says 11.4 s | PR #1 | 🔴 |
| G14 | Physical Fold8 never checked | phone not connected | 🚪 |
