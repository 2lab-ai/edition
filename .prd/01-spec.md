# 01 Spec: Edition on a real Galaxy Z Fold8

Status: in-progress (opened 2026-12-23)

## Problem

The Fold8 layout and APK shipped as prerelease `fold8-demo-2026.12.21` were checked only in a desktop browser at 1768 x 2208 **CSS** pixels. No phone reports that size. Measured on an Android 16 emulator with the Fold8 inner panel (1848 x 2448 px, 420 dpi) the WebView viewport is **704 x 933** CSS px, so:

- the newspaper layout never turns on (it needs 760/768 px and a large height),
- on a network where `10.0.2.2` is unreachable, which is every real phone, the first launch is blank for about 157 s before the server prompt appears.

## Goals

1. Unfolded Fold8, portrait and landscape: the newspaper Front Page is what the reader sees.
2. Folded: the existing phone layout, unchanged.
3. First launch asks for the server at once. A failed load always offers a way out.
4. Nothing the reader could do on a phone is missing on the Fold8 (Library, tuning, mark read, dark theme, OPML import).
5. Other devices look the way they did before the fork.

## Non-goals

- Play Store or production signing. The APK stays debug-signed for device QA.
- A standalone app. The APK is a shell around a self-hosted server.
- Live AI briefing. It needs a paid or local provider and is recorded as not run.
- Pushing anything to upstream `obra/edition`.

## Device facts

| Fact | Value | Source |
| --- | --- | --- |
| Fold8 inner panel | 1848 x 2448 px | Samsung specs page (via search result) |
| Fold8 cover panel | 1248 x 1972 px | same |
| Fold8 Ultra inner / cover | 2256 x 2504 / 1080 x 2520 px | retailer leaflet |
| Models | Fold8 `SM-F971*`, Fold8 Ultra `SM-F976*` | SamMobile, SamDB |
| Inner CSS width, portrait | **not measured on a phone**. Published figures span 616 to 840 | third-party device lists |

Because the CSS width is unknown, every rule must hold for 616 to 860 px portrait and 816 to 1113 px landscape.

## Acceptance (run -> expect)

| # | Run | Expect |
| --- | --- | --- |
| A1 | Foldable, inner display, portrait, widths 616 / 704 / 816 / 860 | `data-device="galaxy-fold8"`; lead story full width, other topics in 2 columns; no horizontal overflow; tab bar visible |
| A2 | Same, landscape, widths 816 / 933 / 1113 | lead + 2 columns; no sidebar column; tab bar visible |
| A3 | Cover display, portrait and landscape | no `data-device`; phone layout |
| A4 | Tap Library on the inner display | drawer opens over the page, a feed or topic can be chosen, tapping outside closes it |
| A5 | Dark theme on the inner display | text contrast at least 4.5:1 on names, summaries and labels |
| A6 | iPad-sized coarse pointer, desktop, phone | no Fold8 rules, no stray "Edition" wordmark |
| A7 | Fresh install, no server saved | server prompt on screen within the launch, no network wait |
| A8 | Server unreachable, or page loads but the app does not start | message names the host, Retry and edit are possible |
| A9 | Plain `http://` to a non-loopback host | the prompt explains that HTTPS is needed |
| A10 | Fold, unfold, rotate while reading | page is not reloaded, scope and scroll survive |
| A11 | Status bar, cutout, gesture bar, keyboard | never cover app controls |
| A12 | Load once over a secure origin, cut the network, relaunch | cached Front Page and articles readable |
| A13 | External article link | opens in the browser; Edition keeps its place |
| A14 | Settings -> Import OPML, Export OPML | the picked file is imported; the export lands in Downloads |
| A16 | Search with the keyboard open, inner display, both orientations | the field keeps focus and the layout stays |
| A17 | Light and dark switch while reading | no reload, same place, system bars follow |
| A15 | **Physical Fold8**: install, both displays, rotation, touch, offline | owner's hand test. Emulator results do not close this row |
