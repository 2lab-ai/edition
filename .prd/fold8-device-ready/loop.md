# Loop: fold8-device-ready

Status: in-progress. Round 1 is closed, see `loop.done.md`. One row is left, and it needs the owner's phone.

## Round 2: physical Fold8

Plug the phone in with USB debugging on, then:

```sh
make android-apk
scripts/fold8-device-check.sh --fresh
```

The script installs the app, connects it to a throwaway demo server over USB, captures both displays both ways, tests offline reading, and lists what to try by hand. `--fresh` clears this app's data first.

| ID | Gap | Evidence | Status |
| --- | --- | --- | --- |
| G14 | Physical Fold8 never checked (A15) | no phone connected on 2026-12-23 | 🚪 |

After the run: put the real CSS sizes from `summary.txt` into "Device facts" in `01-spec.md`, change the "not been checked yet" line in `README.md`, and set the numbered documents to shipped.

## Build facts

- `npm --prefix web run typecheck`, `npm --prefix web test -- --run`, `npm --prefix web run build`
- `go vet ./...`, `go test -race -count=1 ./...`
- `CGO_ENABLED=0 go build -tags embed -o <out> ./cmd/edition`, run with `serve`
- `make android-apk` (JDK 17) writes `artifacts/Edition-Fold8.apk`. Build release assets on the machine that built the earlier ones: another debug key blocks the update
- Emulator: image `android-36/google_apis`, 1848 x 2448 at 420 dpi. Act out a fold with `wm size` and `wm density`

## Known limits

- AI briefings were not run: no provider is configured.
- A server that only offers Google sign-in cannot be used in a WebView. `android/README.md` says so.
- Android 8 to 15 were not run. The app has separate code paths there.
