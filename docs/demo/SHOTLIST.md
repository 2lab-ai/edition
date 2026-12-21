# Edition Fold8 product demo

## Audience

The first viewer is someone deciding whether Edition feels like a calm daily reader on a large foldable phone.

## Questions in order

1. What does the unfolded Front Page look like?
2. How does the layout prioritize one lead story while keeping other topics visible?
3. Can I tune or create a topic without leaving the reader?

## One line

**A dated Front Page for a foldable screen.**

## Beats

| Beat | Artifact | What is real |
| --- | --- | --- |
| Front Page | `edition-fold8-front-page.gif` | Live Front Page from the modified Edition binary at 1768 × 2208 with Fold8 UA and touch emulation. |
| Topic workflow | `edition-fold8-topics.gif` | Live **Manage topics** dialog opened from the same running reader, cropped to the modal for readable labels and controls. |
| Final film | `edition-fold8-demo.mp4` | The two live captures use a clean hard cut and a restrained zoom for readability. |

## Privacy and provenance

- The server used an isolated SQLite database under `/private/tmp/edition-demo`.
- Feed names and article text were curated public-style demo data. No personal feeds, private hosts, credentials, or tokens were present.
- The browser used a Galaxy Fold8-like UA (`SM-F966N`), 1768 × 2208 viewport, touch points, and light theme.
- The topic workflow in the MP4 and GIF uses a crop of the live screenshot so the modal's labels, fields, buttons, and topic rows remain readable at demo size. The full-screen source remains `edition-fold8-manage-topics.png`; the crop is `edition-fold8-manage-topics-macro.png`.
- No topic was submitted or changed during capture. The Manage topics dialog was opened read-only.
- No music or sound effects are included. The film is silent and has a CREDITS file beside it.

## Review

The final frame review checked the Front Page, the modal transition, the Fold8 newspaper grid, and the bottom navigation. No readable private identifiers were found. Physical-device acceptance remains separate from browser emulation.
