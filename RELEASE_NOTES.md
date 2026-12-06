### What's New
- **Mochy Audio Lab (Android & Desktop)**: Added the full **Audio Lab** studio inside Settings with a 10-band and interactive Parametric EQ (with 21 built-in presets and AutoEQ headphone profiles), 13-effect **Mixer** & multi-bus routing, **3D Stage** interactive spatializer room, **Reverb**, **8D Audio**, **Loudness** normalization, **Speed & Pitch**, **Volume Curve**, and live FFT spectrum visualization — powered by real-time Android DSP processors and a compiled `mpv` `lavfi` filtergraph on Desktop.
- **JS & Source Modules (Monochrome, Apple Music, JioSaavn)**: Added built-in **Monochrome** (Hi-Res FLAC with editable Streamer/Relay servers), **Apple Music** (HLS/Widevine with WebView sign-in, quality, and storefront selection), and upgraded **JioSaavn** (up to 320 kbps), alongside **Spine JS** plugin modules, catalog import, unified drag-to-reorder source priority, and interactive live Health Check across Android and Desktop.
- **Floating Lyrics Overlay (Android & Desktop)**: Added the always-on-top **Floating Lyrics** pill featuring a circular artwork progress ring, word/syllable-synced lyrics with translation companion, expandable transport and scrub controls, lock mode, and automatic display when minimizing the app.
- **Redesigned Desktop Player Layouts**: Redesigned all 16 non-classic player layouts on Desktop (7 Mochy styles and 9 OpenDeck hardware decks) with responsive window proportions, split-stage views, click-and-drag seekbars, and groove-accurate tonearms.

### Improvements
- **Cross-Platform Source & DSP Parity**: Unified source resolution and Audio Lab preferences so configured modules and DSP profiles persist seamlessly across Android and Desktop backups.
- **Desktop Player Bar & Settings Integration**: Added quick Floating Lyrics toggles directly in the Desktop player bar and Now Playing menu, plus dedicated **Sources** and **Audio Lab** categories inside Desktop Settings.

### Fixes
- **Desktop Layout Scaling & Clipping**: Fixed aspect ratios, clipped media bays, and unanchored tonearms across compact, standard, and wide Desktop window sizes.
- **Overlay & Playback Guardrails**: Preserved bit-exact USB DAC bypass when Audio Lab effects are idle on Android, and gated Floating Lyrics visibility cleanly on overlay permissions, lifecycle state, and screen state.
