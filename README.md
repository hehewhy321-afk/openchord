<div align="center">

<br/>
<br/>

<img src="Logo.png" alt="OpenChord app icon" width="160" />

# OpenChord

### Tactile Hardware-Deck & Hi-Res YouTube Music Client

<br/>

[![Check](https://github.com/hehewhy321-afk/openchord/actions/workflows/check.yml/badge.svg)](https://github.com/hehewhy321-afk/openchord/actions/workflows/check.yml)
[![Latest release](https://img.shields.io/github/v/release/hehewhy321-afk/openchord?style=for-the-badge&labelColor=0d1117)](https://github.com/hehewhy321-afk/openchord/releases)
[![License](https://img.shields.io/github/license/hehewhy321-afk/openchord?style=for-the-badge&labelColor=0d1117)](https://github.com/hehewhy321-afk/openchord/blob/main/LICENSE)
[![Downloads](https://img.shields.io/github/downloads/hehewhy321-afk/openchord/total?style=for-the-badge&labelColor=0d1117)](https://github.com/hehewhy321-afk/openchord/releases)

<br/>

[**Download**](#download) · [**Hardware Decks**](#hardware-decks) · [**Modern Styles & Customise Studio**](#customise-studio) · [**Features**](#features) · [**Attributions**](#attributions) · [**Contributing**](#contributing) · [**Disclaimer**](#disclaimer)

</div>

> [!IMPORTANT]
> OpenChord is not affiliated with, endorsed by, or connected to YouTube or Google in any way. Use it at your own discretion.

---

<div align="center">

<img src="Banner.jpg" alt="OpenChord banner" width="100%" />

OpenChord combines **BitChord's** Hi-Res Android, Android TV, and Wear OS music engine, **OpenDeck's** 9 tactile hardware Now Playing players (42 verified colorways, `.deckskin.json` v1 skin support, and Album Art color matching), and [**Mochy-Music's**](https://github.com/realidkroo/Mochy-Music) **Customise Studio & 7 Modern Player Styles** — all drawn natively in Jetpack Compose.

<h1><a id="features"></a>Features</h1>

<table>
  <tr>
    <td width="50%" valign="top">

#### Playback & Audio
- **Search, browse and play** anything available on YouTube Music.
- **Hi-Res lossless audio** — FLAC/ALAC from configured module sources, with YouTube Music as fallback.
- **Gapless playback with true crossfade**, adjustable 0–12s.
- **Automix [Beta]** — DJ-style transitions with beat-matching and tempo-stretching.
- **Bit-perfect USB exclusive output** — sends lossless tracks to a USB DAC unchanged at each track's own sample rate and bit depth. Thanks to [Mornye](https://github.com/mornyeapp/Mornye) for the reference.
- **Offline downloads** — save tracks with embedded metadata and synced lyrics.
- **Local music library**, WebDAV & SMB support, Android TV app, and Wear OS companion.

#### Connectivity & Accounts
- **Sign in with your Google account** for personalized shelves and playlists.
- **Spotify integration** — connect your account to play your playlists and Liked Songs.
- **Discord Rich Presence** — in-app login, live track/artist/album and progress.
- **Scrobbling** to Last.fm and ListenBrainz.
- **Pluggable sources** — add, edit, test and health-check module sources.

    </td>
    <td width="50%" valign="top">

#### Appearance, OpenDeck & Mochy UI
- **9 Hardware Decks + 7 Modern Player Styles** — switch live on the Now Playing screen or in Settings between *OpenChord Classic*, 9 tactile OpenDeck hardware players, and 7 Mochy-inspired modern styles (*Turntable*, *Poster*, *Timeline*, *Lyrics Stage*, *Bedside Clock*, *Bedside Tiles*, *iPod Classic*).
- **Customise Studio (Mochy UI)** — OLED `#000000` customization studio with search, **App Icons**, **Built-in & Custom `.TTF` / `.OTF` Font Import**, **Cover Rounding**, **Home Styles** (*Listen Now*, *Hero Showcase*, *Hop In*), and **Playlist Styles** (*Classic*, *Flow*, *Minimal*).
- **Shaders, Blur & Motion Controls** — API 33+ AGSL liquid artwork backdrop, progressive blur quality & strength sliders, element blur softening, animation speed scaling, lyrics motion styles (*Motion*, *Legacy*, *Calm*, *Plain*), top/bottom bar toggles, and swipe gestures.
- **42 Verified Themes + `.deckskin.json` (v1)** — built-in colorways across all decks plus custom `.deckskin.json` skin file import, validation, and dynamic Material album-art color matching.
- **Animated album canvas & VU meters** — motion artwork and smooth physics-driven meters (pauses on background/screen off and respects Reduced Motion).
- **Word-synced lyrics** — word/syllable-level highlighting on double-tap artwork across multiple providers ([lrc.red](https://lrc.red), [BiniLyrics](https://github.com/binimum), [BetterLyrics](https://github.com/better-lyrics/better-lyrics), [LyricsPlus](https://github.com/ibratabian17/YouLyPlus), [SimpMusic](https://github.com/maxrave-dev/SimpMusic), [Unison](https://unison.boidu.dev), [Megalobiz](https://www.megalobiz.com), [KuGou](https://www.kugou.com), [LRCLIB](https://lrclib.net), [Genius](https://genius.com)), plus Apple-style motion credit to [binimum](https://github.com/binimum/am-lyrics).
- **Frosted-glass UI** — translucent bars via Haze, Material 3 theming, sleep timer, playback speed (0.5x–2.0x), Replay cards, and Stats for Nerds.

    </td>
  </tr>
</table>

</div>

---

<div align="center">

<h1><a id="hardware-decks"></a>Hardware Now Playing Layouts</h1>

Open **Appearance** directly from Now Playing (or **Settings → Appearance → Now Playing deck**) to switch between **OpenChord Classic** and any of the 9 hardware decks:

</div>

| Layout | Description |
| --- | --- |
| **OpenChord Classic** | Default album-art screen with dynamic Material colors, Haze glass bars, and full-screen canvas support. |
| **Classic Walkman** | Tactile speaker grille, dual analog VU meters with smooth needle movement, spinning cassette bay, DSEG7 chronometer, mechanical transport keys, and cylinder volume dial. |
| **SoundMan III** | Vertical anodized portable chassis with rotated smoked door, perforated dot mesh, vertical transport stack, thumb volume fader, and quick accent swatches. |
| **CompactDeck** | Top-loading portable CD player with hinged clear lid, corner screws, spinning optical disc, LCD timer, micro-buttons, and piano transport keys. |
| **VinylDeck** | Direct-drive turntable with rotating vinyl platter, artwork center label, interactive pivoted tonearm synced to track progress, and pitch/volume fader. |
| **FloppyDeck** | Retro phosphor CRT display (`A:\>` terminal header, dithered artwork, 32-block seek bar), 3.5" 1.44 MB floppy drive bay with activity LED, and tactile function keys. |
| **ReelDeck** | Studio open-reel tape deck with twin 3-spoke aluminum NAB reels, moving magnetic tape headblock, twin analog VU meters, and brushed aluminum transport keys. |
| **BoomBox** | Stereo blaster chassis with carry handle, dual bass-pulsing woofers flanking the smoked cassette bay, 10-band LED equalizer, and wide transport keys. |
| **HiFi Rack** | Brushed component MiniDisc deck with wide VFD spectrum and dB peak display, slot-loading bay, metallic keys, and stepped volume fader. |
| **DeckShell** | Three-pane retro desktop shell featuring **Player** (artwork, 7-segment timer, spectrum display, transport), **Config** (volume/quick toggles), and **Playlist** views. |

---

<div align="center">

<h1><a id="customise-studio"></a>Modern Player Styles & Customise Studio (Mochy UI)</h1>

Open **Settings → Appearance → Customise Studio** for the full Mochy-inspired visual studio, or pick any of the **7 Modern Player Styles** from **Now Playing → Appearance**:

</div>

| Style | Description |
| --- | --- |
| **Turntable** | Procedural vinyl grooves spun at 26°/s, articulated aluminium tonearm (`TurntableArmView`) with scrub arc, pill transport row, and HQ badge. |
| **Poster** | Editorial layout with circular artwork, expandable radial ring visualizer & rim seekbar, and kinetic expressive typography. |
| **Timeline** | Full-height split canvas (`56–96sp` oversized elapsed/remaining timestamps) with live lyrics strip over an AGSL liquid artwork backdrop. |
| **Lyrics Stage** | Full-stage word-by-word kinetic lyrics with optical glow, RTL/duet alignment, RenderEffect entrance/exit blur, and interlude dots. |
| **Bedside Clock** | OLED nightstand clock with **Big**, **Stacked**, **Analog**, and **Cover** faces, automatic 15s burn-in pixel drift, dimmable lockable controls, and vertical pager. |
| **Bedside Tiles** | Split two-pane nightstand layout combining live artwork, kinetic lyrics, spectrum bars, and clock pages. |
| **iPod Classic** | Nostalgic iPod chassis (*Silver*, *Black*, *U2*, *TrueDark*) with 3D perspective Cover Flow, LCD menus, and an interactive 24-notch accelerated **Click Wheel**. |

> **Customise Studio sections:** **Icons** (23 launcher packs including Monochrome, Liquid Glass, Samsung Glass, Pixel Glass & Neon) · **Typography** (System, SF Pro Rounded, Legacy, Outfit, Space Mono, IBM Plex Sans, Bellota + custom `.ttf`/`.otf` import) · **Cover Rounding** · **Playlist Styles** (*Classic*, *Flow*, *Minimal*) · **Home Styles** (*Listen Now*, *Hero Showcase*, *Hop In*) · **Blur & Element Blur** · **Animation Speed** · **Lyrics Animation** · **Top/Bottom Bars** · **Gestures**.

---

<div align="center">

<h1><a id="download"></a>Download</h1>

<a href="https://github.com/hehewhy321-afk/openchord/releases" target="_blank" rel="noopener noreferrer"><img src="https://cdn.jsdelivr.net/gh/JMcrafter26/badges@main/src/assets/supported/android/cozy.svg" alt="Download for Android" height="55"/></a>

Grab the latest signed **Phone**, **Android TV**, or **Wear OS** APK from the [Releases](https://github.com/hehewhy321-afk/openchord/releases) page. Sideloading requires enabling *"Install unknown apps"* for your browser or file manager.

### Automated CI/CD & Auto-Release
Every push and pull request runs unit tests (`shared`, `sharedUi`, `app`, `tv`) and builds dev APKs via GitHub Actions. Pushing a version tag (`v*.*.*`) or triggering **OpenChord Release** builds signed `OpenChord`, `OpenChordTV`, and `OpenChordWear` APKs, generates `SHA256SUMS.txt`, and publishes a GitHub Release automatically.

</div>

---

<div align="center">

<h1><a id="attributions"></a>Credits & Attributions</h1>

OpenChord builds upon [**BitChord**](https://github.com/kushagrasinghx/BitChord) (GPLv3), [**OpenDeck**](https://github.com/hehewhy321-afk/opendeck) (GPL-3.0-or-later), and [**Mochy-Music**](https://github.com/realidkroo/Mochy-Music) (GPL-3.0-or-later, Customise Studio, modern player styles, shaders & expressive lyrics).  
Fonts (`DSEG7 Classic`, `Space Mono`, `Bellota Text`, `Outfit`, `IBM Plex Sans` under **SIL OFL 1.1**) and open hardware visual design credits are documented in [OPENDECK_ATTRIBUTIONS.md](OPENDECK_ATTRIBUTIONS.md).

</div>

---

<div align="center">

<h1><a id="contributing"></a>Contributing</h1>

Contributions are welcome! Please review [CONTRIBUTING.md](CONTRIBUTING.md) and [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md) before opening a pull request.

[**Contributing Guide**](CONTRIBUTING.md) · [**Code of Conduct**](CODE_OF_CONDUCT.md) · [**OpenDeck Attributions**](OPENDECK_ATTRIBUTIONS.md) · [**Additional Docs**](ADDITIONAL.md)

</div>

---

<div align="center">

<h1><a id="disclaimer"></a>Disclaimer & Legal Notice</h1>

OpenChord is an independent, community-driven third-party audio player and client. It is **not** associated with Google LLC, YouTube Music, Deezer, Spotify, Telegram, or any of their parent companies.

* **No Media Hosting:** OpenChord does not host, upload, or store copyrighted music files. It operates strictly as an interface to play local device storage or stream media directly from public or user-authenticated APIs.
* **Fair Use & API Usage:** Provided for personal, educational, and fair-use listening. Users are responsible for complying with applicable copyright laws and service terms.
* **Copyleft:** OpenChord is free software under the **GNU General Public License v3.0 (GPLv3)**. Any redistribution of modified binaries must include the corresponding source code under the same license.

</div>

---

<div align="center">

<h1><a id="license"></a>License</h1>

This project is licensed under the **GNU General Public License v3.0 (GPLv3)**. See the [LICENSE](LICENSE) file for full license text.

</div>
