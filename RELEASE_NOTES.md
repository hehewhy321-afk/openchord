### What's New
- **Desktop Replay & Listening History**: Added the new **Replay** view on desktop plus a Replay summary card inside **Library**, so imported mobile backups and desktop listening sessions show top tracks, top artists, top albums, play counts, and recently played songs right away.
- **Redesigned Desktop Settings**: Replaced the plain scrollable settings list with a modern two-pane Settings experience featuring live search, categorized navigation, quick visual selectors, collapsible **Mochy Customise Studio**, inline YouTube account status, and an interactive **Live Lyrics Motion Preview**.

### Improvements
- **Faster Startup**: Deferred non-critical background sync, scanning, and update checks until after the first window frame renders, and cached scaled tray icons.
- **Word-by-Word Synced Lyrics Motion**: Upgraded both the full-screen player lyrics view and the Music Video split lyrics pane with smooth center-focused spring bump and word-level karaoke motion (enabled by default).
- **Streamlined Release Packages**: Trimmed GitHub Releases to essential downloads for Android Phone/Tablet (`arm64-v8a`, `Universal`, `armeabi-v7a`), Android TV, Wear OS, Windows (`x64` setup `.exe` & portable `.zip`), and Linux (`AppImage` & `.deb`), with clean user-facing notes.

### Fixes
- **YouTube Video Playback (`mpv` parameter error)**: Formatted `loadfile` start timestamps for `mpv 0.42+` IPC compatibility, added three-stage `loadfile` fallbacks and a silent video-pane configuration, and surfaced a **Retry Video** banner if playback fails.
- **YouTube Music Sign-In**: Updated desktop Google/YouTube Music WebView login with clean Chrome desktop user-agent headers, cookie extraction from JavaFX `CookieHandler` and `document.cookie`, account metadata capture, and a one-click browser + cURL/cookie paste helper.
- **Repeated Open / Close Stability**: Added a single-instance desktop lock (focusing the existing window on relaunch), atomic file write retries with unique temp paths, guarded shutdown hooks, recursive `mpv` child cleanup, and JavaFX toolkit teardown on quit.
