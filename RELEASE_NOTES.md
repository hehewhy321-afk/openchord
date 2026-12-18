### What's New
- **Multi-Format Playlist Import & Missing-Song Auto-Find (Android & Desktop)**: Import playlists from **CSV**, **TSV**, **M3U / M3U8**, **PLS**, **XSPF**, **JSON**, and **TXT** files (or pasted text) from **Library → Import Playlist** alongside Spotify links. Tracks that fail initial matching can be recovered with one-tap **Auto-find & add missing** multi-query resolution or per-track **Find & Add** candidate picking directly into YouTube Music or local playlists.
- **Persistent Local Playlists on Desktop**: Desktop now persists locally imported playlists in `local_playlists.json` and merges them into **Library → Playlists** whether signed in or signed out.
- **Live Song & Voice Recognition (Android)**: Audio fingerprinting and one-tap Voice Search right from the Home bar and Search pill, complete with audio-reactive orb, match details card, instant playback, and local identification history.
- **8 Creative Player Progress Bar Styles & Sculpted OpenChord Like Icons (Android & Desktop)**: Choose between *Classic*, *Wavy*, *Equalizer*, *Neon Glow*, *VU Meter*, *Dot Matrix*, *Segmented*, and *Dual Ribbon* scrubbers with live animated previews.

### Improvements
- **InnerTubeX 0.14.0 & Account-First Playback (Android & Desktop)**: Upgraded YouTube stream engine so expired links are avoided, signed-in accounts resolve first without requiring Premium, and slow starts automatically hedge a second source alongside the first.
- **IPv4 Network Fallback & Extra Audio/Video Fallbacks (Android & Desktop)**: Networks where YouTube refuses streams now automatically trial IPv4 and remember per-network preference, plus extra `VISIONOS_0_1` / `v1.9` and NewPipe fallbacks for refused tracks and music videos.
- **Enhanced Lyrics Parsing & Playability Logs**: LRC `[bg:]` background vocal rows and dual-end timed syllables now render cleanly without breaking apart, and Copy Log includes YouTube's playability refusal reasons.
- **Clearer Addon Verification Feedback**: Addons gated by official BitChord hardware attestation (`bitchordAuth`) now report a clear explanation immediately on OpenChord instead of misleading verification-service outage messages.

### Fixes
- **Restored Now Playing Bottom Action Bar (Lyrics, Audio Output / This Phone & Queue `∞` Badge)**: Fixed an issue where toggling **Hide navigation bar / Immersive Player Bar** hid the player's Lyrics, Audio Output (`This phone` / device label), and Queue buttons instead of Android's system navigation bar, and restored the `∞` AutoPlay / Repeat / Shuffle corner badges on the Queue icon.
- **OkHttp Dispatcher Lifetime Fix**: Fixed Ktor client teardown (e.g., Discord RPC sign-in) closing the shared OkHttp dispatcher and breaking subsequent requests, and moved connection pool eviction off the main thread.
