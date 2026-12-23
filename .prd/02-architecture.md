# 02 Architecture: Fold8 support

Status: in-progress (opened 2026-12-23)

## Who decides what

| Question | Decided by |
| --- | --- |
| Is this a book-style foldable? | `web/src/hooks/useFoldLayout.ts`: shell token `EditionFold/1` in the UA, or Samsung model `SM-F9xx` from the UA or from UA Client Hints (Chrome hides the model in the UA string) |
| Is the inner display in use? | page at least 600 px wide **and** screen at least 600 px high (`min-device-height`). On the panel sizes and display scales tested, the short side is 616 px or more inside and 568 px or less on the covers. Page height must not be used: the open keyboard cuts it to about 300 px, and dropping the layout then hides the search field being typed in |
| What does the page look like? | `data-device="galaxy-fold8"` on the reader shell. All Fold8 CSS hangs off that attribute, not off a width breakpoint |
| One lead + 2 columns, or lead on top? | CSS `orientation` |

A size-only heuristic is rejected: a 4:3 iPad and the Fold8 inner display cannot be told apart by size, and the first version removed the sidebar from iPads.

## Android shell (`android/`)

Platform APIs only, no libraries. The shell owns what a WebView cannot do by itself: server choice, connection failure, system-bar and keyboard insets, external links, the file picker, and keeping the page alive across fold and rotation. It adds `EditionFold/1` to the UA when the device has a hinge-angle sensor. It handles light and dark changes itself and leaves to the background on Back, because a restart loses the reader's place. It saves downloads itself and refuses redirects, because DownloadManager would repeat the session cookie to the redirect's host. It never exposes a JavaScript bridge.

Offline reading belongs to the web app's service worker, which needs a secure origin: HTTPS, or `localhost`.

## Distribution

The APK is a release asset, not a tracked file. `make android-apk` writes the local copy to the ignored `artifacts/` folder.
