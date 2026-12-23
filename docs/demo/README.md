# Fold8 demo

| File | What it shows |
| --- | --- |
| `edition-fold8-front-page.png` | Front Page, unfolded, portrait |
| `edition-fold8-landscape.png` | Front Page, unfolded, landscape |
| `edition-fold8-demo.mp4` | 15 seconds, silent: portrait, landscape, Library drawer, dark theme, folded |
| `seed.sql` | The demo data |

## How it was captured

- The Android app from this branch, connected to the real Edition server from this branch.
- An Android 16 emulator with the Galaxy Z Fold8 panels: 1848 x 2448 px inside at 420 dpi, which gives the page 704 x 862 CSS px, and 1248 x 1972 px outside at 480 dpi. **No physical Fold8 was used.** The scale a real Fold8 reports has not been measured, so the layout is checked for 616 to 860 CSS px in portrait.
- The pictures are the page itself, without the system status bar. The film is made of the same still pictures.
- Every publisher, headline, and article is invented. Links use `example.com`, and the feeds are paused, so nothing is fetched.

To check a phone that you have, plug it in and run `scripts/fold8-device-check.sh`.
