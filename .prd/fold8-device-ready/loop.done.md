# Loop done: fold8-device-ready

Append-only. Rows are snapshots of the round that closed them.

## R1 — closed

2026-12-23, commits 0e46327, 90662bd, c924890. All device evidence is from an Android 16 emulator resized to the Fold8 panels. **No physical phone was used**, see G14 in `loop.md`.

The size sweep, the comparison with `main`, all test suites, search, Back and Home, and the device script were run after the last web change. The other rows were measured earlier the same day, and the code they cover did not change afterwards. FileSaver is the only app code changed after the device script run; it was checked on its own.

### Closed rows

| ID | Gap | Evidence when closed | Status |
| --- | --- | --- | --- |
| WU-A | `web/` layout, detection, dark theme, tests | typecheck, 798 tests, build pass | ✅ |
| WU-B | `android/` shell | 13 unit tests pass (addresses and link routing only), lint 0 errors | ✅ |
| WU-C | device script, workflow guards, docs, demo media, PR text | script ran to the end on the emulator; PR checks pass | ✅ |
| G1 | Newspaper layout never turns on | on at 616, 704, 840, 860 px portrait and 816, 933, 1113 px landscape; off on five cover sizes; sideways overflow 0 | ✅ |
| G2 | First launch blank for about 157 s | prompt needs no network. Time to the first frame depended on the load of the Mac: 0.7 s to 10.5 s. A server that drops packets is reported after about 20 s | ✅ |
| G3 | Library tab shows nothing | real taps: opens, topic chosen, tap outside closes | ✅ |
| G4 | Dark theme unreadable | lowest contrast 6.2 dark, 5.0 light | ✅ |
| G5 | Stray "Edition" line on other devices | same pixels as `main` on iPad (both ways), desktop, phone, Android tablet; the only difference was the "updated" minute | ✅ |
| G6 | iPads lose their sidebar | same comparison | ✅ |
| G7 | System bars cover controls | page laid out between the bars in both orientations and above the keyboard | ✅ |
| G8 | Failed script load leaves a blank page | "Edition did not start" with Retry after 14 s | ✅ |
| G9 | Mark read, More, Less hidden | visible, at least 44 px high | ✅ |
| G10 | Import OPML does nothing | file picked and feed found in the database; cancel, then retry works | ✅ |
| G11 | External links replace Edition | opens Chrome, Edition unchanged on return | ✅ |
| G12 | Demo media show a viewport no Fold8 has | recaptured from the app | ✅ |
| G13 | PR title and body wrong | rewritten | ✅ |
| G15 | Search impossible unfolded: the open keyboard switched the layout off | "cinema" typed and found at 933, 616 and 416 px | ✅ |
| G16 | Cards changed style on rotation | same 10 cards and page height both ways | ✅ |
| G17 | Back closed the app and lost the page | page kept after Back and after Home | ✅ |
| G18 | A light or dark switch restarted the app | page and place kept, bars follow | ✅ |
| G19 | Export OPML did nothing in the app | saved to Downloads; a redirect to another host is refused and that host receives nothing | ✅ |
| G20 | Launcher icon cut by round masks | adaptive icon | ✅ |

G15 to G20 were not in the plan. They were found during verification or review.

### External review

Two rounds with `gpt6-reviewer`. The second asked for one change (redirects on download), which c924890 makes; that commit itself was not reviewed again. Not changed: same-origin redirects to articles, and popups filled by script. The server redirects only for OIDC and the web app opens windows only with a real address. An OIDC-shaped redirect was tried and stays in the app.
