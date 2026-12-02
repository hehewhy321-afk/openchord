# OpenDeck Appearance — Attributions & Licenses

OpenChord's optional Now Playing hardware deck skins, layouts, and colorways were ported natively to Jetpack Compose from **OpenDeck**.

## Upstream Source Code & Theme Data
- **BitChord**: GNU General Public License v3.0 (`GPL-3.0`). See [LICENSE](LICENSE).
- **OpenDeck** (`https://github.com/hehewhy321-afk/opendeck`): GNU General Public License v3.0 or later (`GPL-3.0-or-later`).
  - All ported Kotlin hardware deck layouts, theme reader/importer logic, and simulated VU physics retain `SPDX-License-Identifier: GPL-3.0-or-later`.
  - Ported hardware artwork (cassette hubs, NAB reels, vinyl platter & tonearm, floppy bay, CD optics, MiniDisc caddy, CRT/VFD meters, keys, dials) is rendered natively via Jetpack Compose `Canvas` without introducing any third-party rendering runtime or SVG library (`CC0-1.0` / `GPL-3.0-or-later`).
  - All 42 built-in `.deckskin.json` (version 1) theme definitions and `manifest.json` live in `sharedUi/src/commonMain/composeResources/files/opendeck/themes/`.
- **Mochy-Music** (`https://github.com/realidkroo/Mochy-Music`): GNU General Public License v3.0 (`GPL-3.0-or-later`).
  - OpenChord's 7 Modern Player styles (`Turntable`, `Poster`, `Timeline`, `Lyrics Stage`, `Bedside Clock`, `Bedside Tiles`, `iPod Classic`), Home & Playlist styles, custom `.ttf`/`.otf` font importer, cover corner rounding, blur strength/quality/element blur controls, animation speed, lyrics motion styles, and swipe customization were inspired by and ported cleanly in Compose from Mochy-Music.

## Bundled Fonts (SIL Open Font License 1.1)
Every bundled font is licensed under **SIL OFL 1.1**, and full license texts are included in `sharedUi/src/commonMain/composeResources/files/`:

| Font Family | Bundled Files (`sharedUi/.../font/`) | License Text (`sharedUi/.../files/`) |
| --- | --- | --- |
| **Outfit** | `outfit_variable.ttf` | `OFL-Outfit.txt` |
| **Space Mono** | `space_mono_regular.ttf`, `space_mono_bold.ttf` | `OFL-SpaceMono.txt` |
| **IBM Plex Sans** | `ibm_plex_sans_variable.ttf`, `ibm_plex_sans_italic_variable.ttf` | `OFL-IBMPlexSans.txt` |
| **Bellota Text** | `bellota_text_regular.ttf`, `bellota_text_italic.ttf`, `bellota_text_bold.ttf`, `bellota_text_bold_italic.ttf` | `OFL-BellotaText.txt` |
| **DSEG7 Classic** (keshikan/DSEG) | `dseg7_classic_regular.ttf`, `dseg7_classic_italic.ttf`, `dseg7_classic_bold.ttf`, `dseg7_classic_bold_italic.ttf` | `OFL-DSEG.txt` |
