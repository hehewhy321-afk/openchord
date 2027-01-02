<div align="center">

<br/>

<img src="Logo.png" alt="OpenChord logo — Open-source Hi-Res YouTube Music client for Windows, Linux, and Android" width="152" />

# OpenChord

### Open-Source Hi-Res YouTube Music Client, Desktop Player & Tactile Hardware Decks

An open-source, ad-free Hi-Res YouTube Music client for **Windows**, **Linux**, **Android**, **Android TV**, and **Wear OS** featuring **lossless FLAC playback**, **bit-perfect USB DAC** output, and the **Audio Lab DSP/EQ** studio. Switch live between **9 retro hardware decks**, **7 modern player styles**, **word-synced & floating lyrics**, and built-in **Shazam-compatible song recognition**.

<br/>

[![Official Website](https://img.shields.io/badge/Official_Website-OpenChord-F4A91E?style=for-the-badge&logo=googlechrome&logoColor=black)](https://hehewhy321-afk.github.io/openchord/)
[![Latest release](https://img.shields.io/github/v/release/hehewhy321-afk/openchord?style=for-the-badge&labelColor=0d1117)](https://github.com/hehewhy321-afk/openchord/releases)
[![License](https://img.shields.io/github/license/hehewhy321-afk/openchord?style=for-the-badge&labelColor=0d1117)](https://github.com/hehewhy321-afk/openchord/blob/main/LICENSE)
[![Downloads](https://img.shields.io/github/downloads/hehewhy321-afk/openchord/total?style=for-the-badge&labelColor=0d1117)](https://github.com/hehewhy321-afk/openchord/releases)
[![Check](https://github.com/hehewhy321-afk/openchord/actions/workflows/check.yml/badge.svg)](https://github.com/hehewhy321-afk/openchord/actions/workflows/check.yml)

<br/>

[**Official Website**](https://hehewhy321-afk.github.io/openchord/) · [**Download**](#download) · [**Showcase**](#showcase) · [**Platforms**](#platforms) · [**Features**](#features) · [**Hardware Decks**](#hardware-decks) · [**Modern Styles**](#customise-studio) · [**FAQ & Guide**](FAQ.md) · [**Setup & Build**](#setup) · [**Disclaimer**](#disclaimer)

</div>

> [!IMPORTANT]
> OpenChord is not affiliated with, endorsed by, or connected to YouTube or Google in any way. Use it at your own discretion.

---

<div align="center">

<h1><a id="showcase"></a>Mobile &amp; Desktop Showcase</h1>

<a href="https://hehewhy321-afk.github.io/openchord/">
  <img src="Banner.jpg" alt="OpenChord Mobile Showcase Banner — Tactile Hardware Decks for Android, Android TV, and Wear OS" width="100%" />
</a>

<br/><br/>

<table>
  <tr>
    <td width="33.3%" align="center" valign="top">
      <img src="assets/screenshots/mobile-home.png" alt="OpenChord Mobile Home screen showing 3D fanned card stack, shelves, and glass bottom bar" width="100%" />
      <br/>
      <sub><b>Mobile Home &amp; 3D Card Stack</b><br/>Fanned playable song deck, personalized shelves &amp; frosted bottom bar</sub>
    </td>
    <td width="33.3%" align="center" valign="top">
      <img src="assets/screenshots/mobile-new.png" alt="OpenChord Mobile New discovery tab with spotlight hero carousel, 16:9 videos, and Best New Songs" width="100%" />
      <br/>
      <sub><b>New Discovery Tab</b><br/>Spotlight hero carousel, 16:9 video highlights &amp; Best New Songs</sub>
    </td>
    <td width="33.3%" align="center" valign="top">
      <img src="assets/screenshots/mobile-search.png" alt="OpenChord Mobile Search merged with Browse mood and genre categories" width="100%" />
      <br/>
      <sub><b>Merged Search &amp; Categories</b><br/>Compact recent history above vibrant mood &amp; genre browse cards</sub>
    </td>
  </tr>
</table>

<br/>

<a href="https://hehewhy321-afk.github.io/openchord/">
  <img src="Banner-Desktop.png" alt="OpenChord Desktop Hi-Res YouTube Music Client for Windows and Linux — Visit the Official Website" width="100%" />
</a>

<br/><br/>

<table>
  <tr>
    <td width="33.3%" align="center" valign="top">
      <img src="assets/screenshots/desktop-home.png" alt="OpenChord Desktop Home screen showing music discovery shelves, left navigation sidebar, wavy progress bar mini-player, and OpenChord Like icon" width="100%" />
      <br/>
      <sub><b>Desktop Home &amp; Discovery</b><br/>Apple-style translucent sidebar, floating glass player bar &amp; Mixing ripple</sub>
    </td>
    <td width="33.3%" align="center" valign="top">
      <img src="assets/screenshots/desktop-player.png" alt="OpenChord Desktop Now Playing screen in VinylDeck hardware layout with rotating vinyl platter, pivoted tonearm, DSEG7 timer, and lyrics toggle" width="100%" />
      <br/>
      <sub><b>Hardware &amp; Modern Now Playing</b><br/>16 switchable layouts including VinylDeck, 9 OpenDeck players &amp; 7 modern styles</sub>
    </td>
    <td width="33.3%" align="center" valign="top">
      <img src="assets/screenshots/desktop-audiolab.png" alt="OpenChord Desktop Audio Lab EQ and DSP Studio featuring interactive Parametric EQ frequency response graph, AutoEQ headphone profiles, and presets" width="100%" />
      <br/>
      <sub><b>Audio Lab EQ &amp; DSP Studio</b><br/>Parametric &amp; 10-band EQ, AutoEQ headphone curves, 3D Stage, 8D Audio &amp; FX</sub>
    </td>
  </tr>
</table>

<br/>

OpenChord combines **BitChord's** Hi-Res **Android**, **Android TV**, **Wear OS**, and **Windows / Linux Desktop** music engine, **OpenDeck's** 9 tactile hardware Now Playing players (42 verified colorways, `.deckskin.json` v1 skin support, and Album Art color matching), and [**Mochy-Music's**](https://github.com/realidkroo/Mochy-Music) **Customise Studio &amp; 7 Modern Player Styles** — all drawn natively in Jetpack Compose / Compose Multiplatform. Visit the [**Official OpenChord Website**](https://hehewhy321-afk.github.io/openchord/) for an interactive tour of the decks, Audio Lab, and live releases.

</div>

---

<div align="center">

<h1><a id="platforms"></a>Supported Platforms</h1>

</div>

| Platform | Target Module | Playback Engine | Distribution Formats |
| --- | --- | --- | --- |
| **Windows (`x64`)** | `:desktop` | `mpv` JSON-IPC + 10-band EQ + SMTC hotkeys | `.exe` Setup Installer, Portable `.zip` |
| **Linux (`x86_64`)** | `:desktop` | `mpv` JSON-IPC + 10-band EQ + MPRIS2 D-Bus | `.AppImage`, `.deb` |
| **Android Phone & Tablet** | `:app` | ExoPlayer + native C++ Oboe/USB DAC DSP | `arm64-v8a`, `armeabi-v7a`, Universal APK |
| **Android TV** | `:tv` | Leanback Compose UI + native audio engine | Universal TV APK |
| **Wear OS** | `:wearos` | Standalone & Phone-synced watch companion | `OpenChordWear` APK (also bundled in Phone app) |
| **Listen Together Server** | `backend/` | Go WebSocket clock-sync party server | Single Go binary / Render web service |

---

<div align="center">

<h1><a id="features"></a>Features</h1>

</div>

<table>
  <tr>
    <td width="50%" valign="top">

#### Playback, Hi-Res Audio &amp; DSP
- **Song &amp; Voice Recognition** — identify tracks playing around you with built-in Shazam-compatible audio fingerprinting and one-tap voice search from Search or Home, complete with match details and local identification history.
- **Hi-Res Lossless Audio &amp; Mochy Audio Lab** — stream FLAC/ALAC from configured modules (**Monochrome**, **Apple Music**, **JioSaavn**) and shape sound in the **Audio Lab** studio: 10-band &amp; Parametric EQ with AutoEQ headphone profiles, 13-effect Mixer, 3D Stage spatializer, Reverb, 8D Audio, Loudness normalization, Speed &amp; Pitch, Volume Curve, and live FFT spectrum meters across Android DSP and Desktop `mpv` `lavfi`.
- **Bit-Perfect USB Exclusive DAC Output** — routes lossless tracks to external USB DACs unchanged at each track's native sample rate and bit depth. Thanks to [Mornye](https://github.com/mornyeapp/Mornye) for the reference.
- **Gapless Playback, Crossfade &amp; Automix [Beta]** — true 0–12s adjustable crossfade plus DJ-style Automix transitions with beat-matching and tempo-stretching.
- **Offline Downloads &amp; Network Storage** — save tracks with embedded metadata and synced lyrics, or browse your **Local Music Library**, **WebDAV**, and **SMB** shares.
- **Native Desktop &amp; TV Experience** — embedded YouTube Music sign-in + PoToken minting, system tray controls, MPRIS2 (Linux), SMTC media keys (Windows), global shortcuts (`Ctrl/Cmd+K`/`F`, `Space`), smooth `<` / `>` horizontal shelf sliding with drag/wheel panning, and hardware-accelerated D3D11/GPU `mpv` Video Mode.

#### Connectivity, Party Sync &amp; Source Modules
- **Google &amp; Spotify Accounts** — sign in with your Google account for personalized YouTube Music shelves, or connect Spotify to play your playlists and Liked Songs.
- **Listen Together** — real-time synchronized group listening rooms powered by the Go WebSocket clock-sync server (`backend/`).
- **Discord Rich Presence &amp; Scrobbling** — in-app Discord login with live track/artist/album progress plus automatic scrobbling to **Last.fm** and **ListenBrainz**.
- **JS &amp; Source Modules** — built-in **Monochrome** (Hi-Res FLAC with editable Streamer/Relay servers), **Apple Music** (HLS/Widevine with WebView auth &amp; storefront selection), **JioSaavn** (up to 320 kbps), and **Wioland &amp; Wiochord Lossless** (cascading Hi-Res failover) right inside the Module Catalog, plus **Spine JS** plugin modules, drag-to-reorder source priority, and live Health Check.
- **OpenChord Connect (Phone ↔ PC)** — encrypted P-256 ECDH / AES-256-GCM LAN pairing over Wi-Fi, hotspot, or USB tethering with one-tap **Play on PC / Play on Phone** handoff and auto-resume pills.
- **Playlist Folder Exports &amp; Offline Canvas** — optionally export downloaded playlists into separate `Music/OpenChord/<Playlist Name>/` folders and cache animated Canvas clips locally for offline aesthetics.
- **Manual Spotify-Style AutoMix Studio** — craft dual-waveform transitions with customizable Volume, EQ, and Effects curves, bar selector, and 6 DJ presets right from playlists or the queue **Mix** pill.

    </td>
    <td width="50%" valign="top">

#### Appearance, OpenDeck &amp; Mochy UI
- **16 Switchable Player Layouts (9 OpenDeck + 7 Modern)** — switch live on Now Playing or in Settings between *OpenChord Classic*, 9 tactile OpenDeck hardware players, and 7 Mochy-inspired modern styles (*Turntable*, *Poster*, *Timeline*, *Lyrics Stage*, *Bedside Clock*, *Bedside Tiles*, *iPod Classic*) with responsive Desktop split-stage proportions and groove-accurate tonearms.
- **8 Creative Player Progress Bar Styles** — customize scrubbers across Android and Desktop between *Classic*, *Wavy*, *Equalizer*, *Neon Glow*, *Segmented*, *Dot Matrix*, *Dual Ribbon*, and *Stepped VU* with live animated preview cards.
- **Sculpted OpenChord Like Icons &amp; Home 3D Card Stack** — custom OpenChord Like icons with spring toggle pop across players and track lists, plus an interactive fanned 3D song stack at the top of Android Home.
- **Customise Studio, 5 App Icons &amp; 3D Artwork Tilt** — OLED `#000000` customization studio with search, **5 selectable App Icons** (featuring the default *Iridescent Glass Cassette*), **Built-in &amp; Custom `.TTF` / `.OTF` Font Import**, **Cover Rounding**, **Home Styles** (*Listen Now*, *Hero Showcase*, *Hop In*, *Speed Dial*), **Playlist Styles**, **3D gyroscope artwork tilt** with glass sheen, and **Custom Photo / GIF / Video Artwork** for songs, albums, singles, and playlists.
- **New Discovery Tab, Merged Search &amp; Liquid Download Button** — Apple Music-style **New** tab (spotlight carousel, 16:9 videos, Best New Songs), **Search** merged with Browse Categories beneath compact recent history, **Resume album/playlist banner**, and an interactive liquid-glass **Download** button beside Like and on collection headers.
- **Poster Studio, Lyric Video Studio &amp; 18 Lyric Motion Styles** — create offline shareable song posters and dynamic-duration MP4 lyric videos powered by 18 live word/character animations across Android &amp; Desktop, plus **Vibe Mix DJ** prompt playlists and real-time FFT **Audio Visualizers**.
- **Lock Screen Player &amp; Apple-Style Desktop Shell** — full-screen Android lock screen player (with optional live video &amp; word-by-word lyrics) and a redesigned translucent Apple-style Desktop sidebar, floating glass player bar with live **Mixing** ripple indicator, and clickable version release notes.
- **Shaders, Blur &amp; Motion Controls** — API 33+ AGSL liquid artwork backdrop, progressive blur quality &amp; strength sliders, element blur softening, animation speed scaling, lyrics motion styles (*Motion*, *Legacy*, *Calm*, *Plain*), top/bottom bar toggles, and swipe gestures.
- **42 Verified Themes + `.deckskin.json` (v1)** — built-in colorways across all decks plus custom `.deckskin.json` skin file import, validation, and dynamic Material album-art color matching.
- **Floating Lyrics (Desktop &amp; Android)** — always-on-top Mochy Floating Lyrics pill on both **Android** (drag-to-move, edge snap, drop targets) and **Desktop** (transparent always-on-top window) with circular artwork progress ring, word/syllable sweep, translation companion, expandable transport/scrub controls, lock mode, and auto-show on minimize.
- **Word-Synced Lyrics (10+ Providers)** — syllable-level highlighting on double-tap artwork across [lrc.red](https://lrc.red), [BiniLyrics](https://github.com/binimum), [BetterLyrics](https://github.com/better-lyrics/better-lyrics), [LyricsPlus](https://github.com/ibratabian17/YouLyPlus), [SimpMusic](https://github.com/maxrave-dev/SimpMusic), [Unison](https://unison.boidu.dev), [Megalobiz](https://www.megalobiz.com), [KuGou](https://www.kugou.com), [LRCLIB](https://lrclib.net), and [Genius](https://genius.com), with Apple-style motion credit to [binimum](https://github.com/binimum/am-lyrics).
- **Frosted-Glass UI &amp; Analytics** — translucent bars via Haze, Material 3 theming, animated album canvas &amp; VU meters, sleep timer, playback speed (0.5x–2.0x), Replay cards, and Stats for Nerds.

    </td>
  </tr>
</table>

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

<h1><a id="customise-studio"></a>Modern Player Styles &amp; Customise Studio (Mochy UI)</h1>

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

> **Customise Studio sections:** **8 Player Progress Bar Styles** (*Classic*, *Wavy*, *Equalizer*, *Neon Glow*, *Segmented*, *Dot Matrix*, *Dual Ribbon*, *Stepped VU*) · **Sculpted Like Icons** · **Typography** (System, SF Pro Rounded, Legacy, Outfit, Space Mono, IBM Plex Sans, Bellota + custom `.ttf`/`.otf` import) · **Cover Rounding** · **Playlist Styles** (*Classic*, *Flow*, *Minimal*) · **Home Styles** (*Listen Now*, *Hero Showcase*, *Hop In*) · **Blur & Element Blur** · **Animation Speed** · **Lyrics Animation** · **Top/Bottom Bars** · **Gestures**.

---

<div align="center">

<h1><a id="download"></a>Download</h1>

Grab the latest installers, portable archives, or APKs directly from the [**v1.14.0 Release**](https://github.com/hehewhy321-afk/openchord/releases/tag/v1.14.0), [**All Releases**](https://github.com/hehewhy321-afk/openchord/releases), or the [**Official Website Download Hub**](https://hehewhy321-afk.github.io/openchord/#download):

<p>
  <a href="https://github.com/hehewhy321-afk/openchord/releases/download/v1.14.0/OpenChord-v1.14.0-windows-x64-setup.exe"><img src="https://img.shields.io/badge/Windows_.exe_Setup-v1.14.0-0078D4?style=for-the-badge&logo=windows&logoColor=white" alt="Download Windows .exe Setup" height="40"/></a>
  <a href="https://github.com/hehewhy321-afk/openchord/releases/download/v1.14.0/OpenChord-v1.14.0-windows-x64-portable.zip"><img src="https://img.shields.io/badge/Windows_Portable-.zip-2B579A?style=for-the-badge&logo=windows&logoColor=white" alt="Download Windows Portable" height="40"/></a>
  <a href="https://github.com/hehewhy321-afk/openchord/releases/download/v1.14.0/OpenChord-v1.14.0-linux-x86_64.AppImage"><img src="https://img.shields.io/badge/Linux_AppImage-x86__64-FCC624?style=for-the-badge&logo=linux&logoColor=black" alt="Download Linux AppImage" height="40"/></a>
  <a href="https://github.com/hehewhy321-afk/openchord/releases/download/v1.14.0/openchord_1.14.0_amd64.deb"><img src="https://img.shields.io/badge/Linux_.deb-Debian%2FUbuntu-A81D33?style=for-the-badge&logo=ubuntu&logoColor=white" alt="Download Linux .deb" height="40"/></a>
  <a href="https://github.com/hehewhy321-afk/openchord/releases/download/v1.14.0/OpenChord-v1.14.0_arm64-v8a.apk"><img src="https://img.shields.io/badge/Android-APK-3DDC84?style=for-the-badge&logo=android&logoColor=black" alt="Download Android APK" height="40"/></a>
  <a href="https://github.com/hehewhy321-afk/openchord/releases/download/v1.14.0/OpenChordTV-v1.14.0.apk"><img src="https://img.shields.io/badge/Android_TV-APK-0F9D58?style=for-the-badge&logo=android&logoColor=white" alt="Download Android TV APK" height="40"/></a>
  <a href="https://github.com/hehewhy321-afk/openchord/releases/download/v1.14.0/OpenChordWear-v1.14.0.apk"><img src="https://img.shields.io/badge/Wear_OS-APK-4285F4?style=for-the-badge&logo=wearos&logoColor=white" alt="Download Wear OS APK" height="40"/></a>
</p>

</div>

| Platform | File | Direct Download | Notes |
| --- | --- | --- | --- |
| **Windows (`x64` `.exe` Setup)** | `OpenChord-v1.14.0-windows-x64-setup.exe` | [Download `.exe`](https://github.com/hehewhy321-afk/openchord/releases/download/v1.14.0/OpenChord-v1.14.0-windows-x64-setup.exe) | Recommended Windows installer (bundles JRE, JavaFX & `mpv`) |
| **Windows (`x64` Portable)** | `OpenChord-v1.14.0-windows-x64-portable.zip` | [Download `.zip`](https://github.com/hehewhy321-afk/openchord/releases/download/v1.14.0/OpenChord-v1.14.0-windows-x64-portable.zip) | Extract & run `OpenChord.exe` directly (`mpv` included) |
| **Linux (`x86_64` AppImage)** | `OpenChord-v1.14.0-linux-x86_64.AppImage` | [Download `AppImage`](https://github.com/hehewhy321-afk/openchord/releases/download/v1.14.0/OpenChord-v1.14.0-linux-x86_64.AppImage) | `chmod +x` and run; bundles portable `mpv` |
| **Linux (Debian / Ubuntu)** | `openchord_1.14.0_amd64.deb` | [Download `.deb`](https://github.com/hehewhy321-afk/openchord/releases/download/v1.14.0/openchord_1.14.0_amd64.deb) | Installs `/opt/openchord` (uses system `mpv`) |
| **Android (`arm64-v8a`)** | `OpenChord-v1.14.0_arm64-v8a.apk` | [Download `arm64`](https://github.com/hehewhy321-afk/openchord/releases/download/v1.14.0/OpenChord-v1.14.0_arm64-v8a.apk) | Recommended for modern Android phones & tablets |
| **Android (Universal)** | `OpenChord-v1.14.0.apk` | [Download Universal](https://github.com/hehewhy321-afk/openchord/releases/download/v1.14.0/OpenChord-v1.14.0.apk) | Works on all Android ABIs (`arm64`, `armv7`, `x86_64`) |
| **Android (`armeabi-v7a`)** | `OpenChord-v1.14.0_armeabi-v7a.apk` | [Download `armv7`](https://github.com/hehewhy321-afk/openchord/releases/download/v1.14.0/OpenChord-v1.14.0_armeabi-v7a.apk) | Older 32-bit Android phones |
| **Android TV** | `OpenChordTV-v1.14.0.apk` | [Download TV APK](https://github.com/hehewhy321-afk/openchord/releases/download/v1.14.0/OpenChordTV-v1.14.0.apk) | Leanback TV interface |
| **Wear OS** | `OpenChordWear-v1.14.0.apk` | [Download Wear APK](https://github.com/hehewhy321-afk/openchord/releases/download/v1.14.0/OpenChordWear-v1.14.0.apk) | Standalone or installed from Phone app Settings |

> Note: Direct versioned links track [`v1.14.0`](https://github.com/hehewhy321-afk/openchord/releases/tag/v1.14.0); browse [Releases](https://github.com/hehewhy321-afk/openchord/releases) for newer tags and release notes. On Android, enable *"Install unknown apps"* when sideloading.

---

<div align="center">

<h1><a id="faq"></a>Frequently Asked Questions</h1>

</div>

<details>
<summary><b>Is OpenChord completely free and ad-free?</b></summary>

Yes. OpenChord is 100% free, open-source software licensed under **GPLv3** with zero ads, zero paywalls, and no telemetry. All source code is publicly auditable in this repository.
</details>

<details>
<summary><b>Does OpenChord run natively on Windows and Linux desktops?</b></summary>

Yes. OpenChord Desktop (`:desktop`) runs natively on **Windows (`x64`)** and **Linux (`x86_64`)** via Compose Multiplatform and `mpv`. You get a system tray icon, SMTC / MPRIS2 media key integration, global keyboard shortcuts, Discord Rich Presence, transparent always-on-top Floating Lyrics, and full support for all 16 player layouts and Audio Lab DSP.
</details>

<details>
<summary><b>Does OpenChord support lossless FLAC playback and bit-perfect USB DACs?</b></summary>

Yes. When paired with supported JS & Source Modules (**Monochrome**, **Apple Music**, **JioSaavn**, or **Spine JS** modules) or local/WebDAV/SMB libraries, OpenChord plays Hi-Res FLAC/ALAC audio. On Android, enabling **USB Exclusive Output** routes lossless streams directly to external USB DACs at each track's native sample rate and bit depth.
</details>

<details>
<summary><b>How do OpenDeck hardware skins (<code>.deckskin.json</code>) work?</b></summary>

OpenChord ships with 9 tactile hardware Now Playing decks and 42 built-in verified colorways. You can also import, validate, and share custom `.deckskin.json` (v1) skin files in **Settings → Appearance**, or enable dynamic Material album-art color matching.
</details>

<details>
<summary><b>How do Offline Canvas, playlist folder exports, and <code>Music/OpenChord/</code> work?</b></summary>

All exported downloads save directly into **`Music/OpenChord/`**. Turn on **Settings → Downloads & Storage → Organize exports by playlist folder** to sort playlist downloads into `Music/OpenChord/<Playlist Name>/`. Turn on **Settings → Downloads & Storage → Storage → Download Canvas animations** to keep looping Canvas clips saved offline (with MB usage and a Clear button).
</details>

<details>
<summary><b>How do I use Manual AutoMix Studio, Custom Artwork, Wioland Lossless &amp; Studios?</b></summary>

- **Manual AutoMix Studio:** Tap **Mix** on any playlist or inside **Now Playing → Queue → Mix** to customize bars, Volume/EQ/Effects curves, and 6 DJ presets.
- **Custom Artwork / Canvas:** Open any song, local file, album, single, or playlist `⋮` menu → **Custom artwork / Canvas** to attach a photo, GIF, or looping video.
- **Wioland & Wiochord Lossless:** Enable it inside **Settings → Sources → Module Catalog** for automatic cascading Hi-Res failover.
- **Poster & Lyric Video Studios:** Open from **Player `⋮`** or **Share Lyrics → Make a lyric video** (powered by all 18 live lyric motion styles).

👉 Read the complete setup & troubleshooting guide in **[FAQ.md](FAQ.md)** (also built into Android & Desktop **Settings → FAQ**).
</details>

<details>
<summary><b>Which Android, Android TV, or Wear OS APK should I install?</b></summary>

- **Modern Android phones & tablets (2017+):** `OpenChord-v1.14.0_arm64-v8a.apk`
- **Unsure of your device CPU or older 32-bit devices:** `OpenChord-v1.14.0.apk` (Universal) or `OpenChord-v1.14.0_armeabi-v7a.apk`
- **Android TV / Google TV:** `OpenChordTV-v1.14.0.apk`
- **Wear OS smartwatches:** `OpenChordWear-v1.14.0.apk` (can also be pushed directly from the Phone app's Settings)
</details>

---

<h1><a id="setup"></a>Setup &amp; Building from Source</h1>

> **Note:** [settings.gradle.kts](settings.gradle.kts) automatically detects your Android SDK (`local.properties` or `ANDROID_HOME`). If no Android SDK is present, Gradle configures `:shared`, `:sharedUi`, and `:desktop` cleanly on their own.

### Windows Desktop
**Prerequisites:** **JDK 21** (e.g., Eclipse Temurin 21 or Android Studio JBR 21) and **7-Zip** (`7z.exe`) if staging the bundled `mpv` binary (or place `mpv.exe` on `PATH` / set it in **Settings**).

1. *(Optional, recommended)* Download and SHA-256-verify the pinned `mpv` Windows binary into `desktop/build/mpv-stage/bin`:
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\desktop\packaging\windows\stage-mpv.ps1
   ```
2. Run the Desktop app directly:
   ```powershell
   .\gradlew.bat :desktop:run
   ```
3. Run Desktop tests or build Windows distributables/installers (WiX Toolset required on `PATH` for `.exe`):
   ```powershell
   .\gradlew.bat :desktop:test :desktop:createReleaseDistributable :desktop:packageReleaseExe
   ```

### Linux Desktop
**Prerequisites:** **JDK 21** (Temurin 21 or OpenJDK 21) and **`mpv`** on `PATH` (for runtime audio playback):

```bash
# Debian / Ubuntu
sudo apt update && sudo apt install -y mpv openjdk-21-jdk

# Fedora
sudo dnf install -y mpv java-21-openjdk-devel

# Arch Linux
sudo pacman -S mpv jdk21-openjdk
```

1. Run the Desktop app directly:
   ```bash
   ./gradlew :desktop:run
   ```
2. Run Desktop tests and build distributables:
   ```bash
   ./gradlew :desktop:test :desktop:createReleaseDistributable
   ```
   To generate `.AppImage` and `.deb` artifacts, run `./desktop/packaging/linux/build-linux-packages.sh` with `appimagetool` and `nfpm` on `PATH` (as done in `.github/workflows/release.yml`).

### Android (Phone, Wear OS & Android TV)
**Prerequisites:** **JDK 17 or 21**, **Android SDK** (`compileSdk = 36`, `minSdk = 26`), **CMake 3.22.1+**, and **Android NDK** (for native C++ audio DSP in `:app` / `:tv`). See [CONTRIBUTING.md](CONTRIBUTING.md) for full contributor guidelines.

```bash
# Build Phone, TV, and Wear debug APKs
./gradlew :app:assembleDevDebug :tv:assembleDevDebug :wearos:assembleDevDebug

# Run all Android & shared Kotlin/Compose unit tests
./gradlew :shared:jvmTest :sharedUi:jvmTest :app:testDevDebugUnitTest :tv:testDevDebugUnitTest
```

### Listen Together Backend (Optional)
Requires **Go 1.22+**. See [backend/README.md](backend/README.md) for deployment and synchronization details:

```bash
cd backend
go run .
go test -v ./...
```

### Automated CI/CD, Auto-Release & Official Website
- **Continuous Integration ([check.yml](.github/workflows/check.yml)):** Every push to `main` and pull request runs unit tests across `:shared`, `:sharedUi`, `:app`, and `:tv`, builds the Android dev APK, tests and builds `:desktop:createDistributable` on both `ubuntu-latest` and `windows-latest`, and runs Go backend build/vet/tests.
- **Auto-Release ([release.yml](.github/workflows/release.yml)):** Pushing a version tag (`v*.*.*`) or triggering **OpenChord Release** manually runs the full test suite, builds signed `OpenChord` (`arm64-v8a`, `armeabi-v7a`, `Universal`), `OpenChordTV` (`Universal`), and `OpenChordWear` APKs, builds Windows (`.exe` setup installer and portable `.zip` with bundled `mpv`) and Linux (`.AppImage` and `.deb`) packages, and publishes a GitHub Release with `RELEASE_NOTES.md`.
- **Official Showcase Website ([site/](site/) & [pages.yml](.github/workflows/pages.yml)):** Static showcase site deployed automatically to GitHub Pages at [**https://hehewhy321-afk.github.io/openchord/**](https://hehewhy321-afk.github.io/openchord/).

---

<div align="center">

<h1><a id="attributions"></a>Credits &amp; Attributions</h1>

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

<h1><a id="disclaimer"></a>Disclaimer &amp; Legal Notice</h1>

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
