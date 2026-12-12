### What's New
- **Live Song & Voice Recognition (Android)**: Added audio fingerprinting recognition and one-tap Voice Search right from the Home bar and Search pill, complete with pulsing audio-reactive orb, match details card, instant YouTube Music playback, and local identification history.
- **8 Creative Player Progress Bar Styles (Android & Desktop)**: Choose between *Classic*, *Wavy*, *Equalizer*, *Neon Glow*, *VU Meter*, *Dot Matrix*, *Segmented*, and *Dual Ribbon* scrubbers with live animated previews inside Android and Desktop Settings.
- **Android Home Fanned Song Stack**: Added an interactive 3D fanned stack of directly playable recommended songs at the top of Android Home with working Previous, Play/Pause, and Next track controls.
- **Sculpted OpenChord Like Icons (Android & Desktop)**: Introduced custom OpenChord Like icons with spring toggle feedback across players, bars, track lists, and menus.

### Improvements
- **Faster Desktop Install & Instant Launch**: Trimmed unused `jpackage` runtime modules, enabled Windows Desktop installer shortcuts and Start Menu integration by default (`shortcut`, `menu`, `perUserInstall`, `dirChooser`), and moved disk cache/library hydration asynchronously after the first window frame opens.
- **Desktop Shelf Left/Right Sliding**: Added smooth `<` and `>` navigation controls, Shift+wheel / horizontal touchpad scrolling, and pointer click-drag panning across Desktop shelves on Home, Explore, Library, and Detail screens.
- **Cleaner Android Home & App Icon Settings**: Removed legacy alternate launcher icons so only the primary OpenChord icon remains in **Settings → Miscellaneous → App icon**, and limited the Home YouTube Music sign-in prompt banner to appear only once after fresh install.

### Fixes
- **Desktop Video Lag & Freeze Fix**: Fixed concurrent audio and video `mpv` IPC pipe collisions with separate `-audio-` / `-video-` endpoints, configured hardware-friendly D3D11/GPU decoding and readahead buffering, prioritized smooth `<= 1080p` streams, and replaced jarring periodic hard seeks with smooth speed drift alignment.
