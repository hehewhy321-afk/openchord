# OpenChord FAQ & Feature Setup Guide

Welcome to the complete **OpenChord** FAQ and setup guide covering Android, Android TV, Wear OS, Windows, and Linux.

- **Official Website:** https://hehewhy321-afk.github.io/openchord/
- **Releases & Installers:** https://github.com/hehewhy321-afk/openchord/releases
- **Issue Tracker:** https://github.com/hehewhy321-afk/openchord/issues

---

## 1. General & Getting Started

### Is OpenChord free, ad-free, and open source?
Yes. OpenChord is licensed under **GNU GPL-3.0** with zero ads, subscriptions, or telemetry. You can browse the complete source code on GitHub.

### Which APK or Desktop installer should I download?
| Platform | Recommended File | Notes |
| --- | --- | --- |
| **Android (most modern phones)** | `OpenChord-vX.Y.Z_arm64-v8a.apk` | Fastest native C++ Oboe DSP performance |
| **Android (older 32-bit)** | `OpenChord-vX.Y.Z_armeabi-v7a.apk` | For 32-bit phones |
| **Android (any device)** | `OpenChord-vX.Y.Z.apk` | Universal APK (`arm64`, `armv7`, `x86_64`) |
| **Android TV / Google TV** | `OpenChordTV-vX.Y.Z.apk` | Leanback 10-foot UI with D-pad navigation |
| **Wear OS** | `OpenChordWear-vX.Y.Z.apk` | Watch companion (also bundled in Phone Settings) |
| **Windows (`x64`)** | `OpenChord-vX.Y.Z-windows-x64-setup.exe` | Installer with bundled runtime & `mpv` (Portable `.zip` also provided) |
| **Linux (`x86_64`)** | `OpenChord-vX.Y.Z-linux-x86_64.AppImage` | Run `chmod +x` and launch (`.deb` also provided) |

### Do I need to sign in to use OpenChord?
No. You can listen, search, download, use local files, and enjoy Audio Lab immediately. Sign in with Google only if you want synced YouTube Music playlists, Likes, history, and cross-device Home sync.

---

## 2. Audio, Hi-Res Sources & Mochy Audio Lab

### How do I enable Hi-Res / Lossless sources (including Wioland & Wiochord Lossless)?
1. Open **Settings → Sources → Module Catalog**.
2. Tap any built-in module (**Monochrome**, **Apple Music**, **JioSaavn**, or **Wioland & Wiochord Lossless**).
3. Drag sources to set fallback priority and run **Health Check** to verify active relays.

**Manual Wioland URL (if needed):**
`https://raw.githubusercontent.com/Wiojelt/WioLand/main/bitchord/manifest.json`

*Use case:* Automatic cascading failover from fastest lossless FLAC/Hi-Res relays down to standard YouTube streams.

### How does Mochy Audio Lab work?
- **Android:** `Settings → Playback → Audio Lab`
- **Desktop:** `Settings → Audio Lab`

Includes 10-band & Parametric EQ, 21 presets, AutoEQ headphone profiles, 13-effect Mixer, Reverb, 3D Stage, 8D Audio, Loudness normalization, nonlinear Volume Curve, and live `lavfi` DSP on Desktop `mpv`.

### How do I enable Bit-Perfect USB DAC output on Android?
1. Connect your USB DAC/dongle.
2. Go to **Settings → Playback → Bit-perfect output** and pick your mode.
3. Note: Bit-perfect mode bypasses software EQ, AutoMix, and crossfade to send samples unmodified to your DAC.

---

## 3. Downloads, Playlist Folders & Offline Canvas

### Where are exported downloads saved?
All exported downloads save to **`Music/OpenChord/`** (not `Music/BitChord/`).

### How do I organize exported playlists into separate folders?
1. Open **Settings → Downloads & Storage**.
2. Turn on **Export compatible downloads**.
3. Turn on **Organize exports by playlist folder**.
4. Playlist tracks now export into `Music/OpenChord/<Playlist Name>/`.

*Use case:* Keep downloaded playlists cleanly separated in Android file managers and external players.

### How do I save Canvas animations for offline listening?
1. Open **Settings → Downloads & Storage → Storage**.
2. Turn on **Download Canvas animations**.
3. OpenChord saves looping Canvas clips locally so they play even offline or over restricted mobile data. Use **Clear offline canvases** in the same section to reclaim storage at any time.

### Where is the interactive Liquid Download button?
It appears right beside **Like** in Now Playing and on Album/Playlist headers.
- **Android toggle:** `Settings → Appearance → Download button in player`
- **Desktop toggle:** `Settings → Appearance → Download button in player`

---

## 4. Manual AutoMix Studio & Smart Fade

### How does Manual Spotify-style AutoMix Studio work?
- **From a playlist:** Tap the **Mix** pill on the playlist page (Android).
- **From Now Playing:** Open **Queue** → tap **Mix** (Android & Desktop).
- Customize **Bars**, **Volume / EQ / Effects** curves, and pick from 6 presets (*Auto*, *Fade*, *Rise*, *Blend*, *Drop*, *Overlap*).

### Why is the Crossfade slider greyed out on Desktop?
When **Smart Fade (Automix)** is enabled, it manages track transitions automatically. Turn off **Smart Fade (Automix)** in `Settings → Playback` if you want to adjust a fixed manual crossfade length.

---

## 5. Custom Artwork, 5 App Icons & 3D Tilt

### How do I set custom photo, GIF, or looping video artwork?
- **On a song or local file:** Open the track's `⋮` menu → **Custom artwork / Canvas**.
- **On an album, single, or playlist:** Open its `⋮` menu → **Custom artwork / Canvas**.
- Pick any image, GIF, or short MP4/video. Choose **Reset custom artwork** to restore the original cover.

### How do I switch between the 5 new App Icons?
Open **Settings → Appearance → App Icon** on Android and pick from *Default (Iridescent Glass Cassette)*, *Futuristic*, *Glossy*, *Crystal*, or *Retro*. Desktop uses the new *Iridescent Glass Cassette* logo everywhere automatically.

### How does 3D Artwork Tilt work?
- **Android:** Uses your phone's gyroscope to subtly tilt the actual cover art sleeve with a glass sheen highlight (never tilting overlaid stats text).
- **Toggle:** `Settings → Appearance → 3D Artwork Tilt`.

---

## 6. Lyrics, Studios & Visualizers

### Where are the 18 Lyric Motion Styles?
Open **Now Playing → Lyrics** and tap the 3rd circular floating button beside **Translate** and **Romanize** (Android & Desktop), or open `Settings → Lyrics & Karaoke`.

### How do I make a Poster or Lyric Video?
- **Poster Studio:** `Player ⋮ → Poster Studio` (up to 5 songs, 5 layouts, 6 card styles, 6 backdrops, PNG/MP4 export).
- **Lyric Video Studio:** `Player ⋮ → Lyric Video Studio` OR from **Share lyrics → Make a lyric video** (dynamic duration based on picked lines, 18 motion styles, `1:1 | 4:5 | 9:16 | 16:9` export).

### How do I enable Real-Time Audio Visualizers?
Open **Settings → Appearance → Live Audio Visualizer** (choose *Spectrum Bars*, *Liquid Waveform*, *Circular Vinyl Pulse*, or *Retro VU Meters*). On Android Lock Screen, toggle the visualizer inside `Settings → Lock Screen`.

---

## 7. New Tab, Merged Search, Resume Banner & Vibe Mix DJ

- **New Tab (replaces Explore):** Shows a snapping Spotlight hero carousel, 16:9 video highlights, and paged *Best New Songs*.
- **Search Tab:** Displays compact recent history at the top and Explore mood/genre **Browse Categories** directly below when the query is blank.
- **Resume Album / Playlist Banner:** Appears under album/playlist action buttons showing where you left off. Toggle in `Settings → Playback → Resume album & playlist banner` (Android) or `Settings → Appearance` (Desktop).
- **Save My Supermix:** Open **My Supermix** and tap the **`+`** icon to save it directly to your Library as a playlist.
- **Vibe Mix DJ:** From **Home**, describe a mood, era, tempo, or language (e.g., *"Late-night rainy drive Urdu indie"*) to build a smart mix locally with zero external AI server required.

---

## 8. OpenChord Connect, Listen Together & Lock Screen Player

### How do I pair Android with OpenChord Desktop?
1. Connect both devices to the same Wi-Fi, Ethernet, hotspot, or USB tether.
2. On Android: **Settings → Connect to PC** → enable **Visible to your PC**.
3. On Desktop: Click the **Devices** icon in the player bar (or `Settings → Integrations → Devices`) → **Pair a phone**.
4. Confirm the matching 6-digit code. Sessions are encrypted end-to-end (P-256 ECDH + AES-256-GCM).

### How does the Auto-Resume Handoff pill work?
Pause a song on one paired device and open the other while idle — a subtle **"Continue 'Song' from 1:42 on PC / Phone?"** pill appears above the player bar for one-tap continuity.

### How do I set up the Lock Screen Player on Android?
1. Open **Settings → Lock Screen** and enable **Lock Screen Player**.
2. Grant **Display over other apps** when prompted.
3. Optional: turn on **Play music video on lock screen** to show video frames on the lock screen while keeping Audio mode inside the app.

---

## 9. Desktop Setup & Troubleshooting

### Browser Sign-In on Desktop
OpenChord uses your installed system Chromium browser (`Chrome`, `Edge`, `Brave`, or `Chromium`) with an isolated temporary profile so **Passkeys and 2FA** work properly. DevTools cURL / cookie paste remains available as a fallback.

### Linux AppImage won't launch
```bash
chmod +x OpenChord-*-linux-x86_64.AppImage
./OpenChord-*-linux-x86_64.AppImage
```

### Playback fails or `mpv` is missing on Desktop
The `.exe` installer and `.AppImage` bundle `mpv`. On `.deb` or source builds, install `mpv` (`sudo apt install mpv`) or point to a custom binary under `Settings → Playback`.

### Still stuck?
Open an issue with your OS/device, app version, and steps to reproduce at:
https://github.com/hehewhy321-afk/openchord/issues
