# OpenChord Desktop (Windows & Linux) + Monorepo CI/CD Design Spec

**Date:** 2026-12-04  
**Status:** Ready for Approval  
**Target Module:** `:desktop` inside existing OpenChord KMP Gradle monorepo  

---

## 1. Intent & Why

OpenChord already runs as a Compose Multiplatform / Kotlin Multiplatform repository where `:shared` (`commonMain` + `jvmSharedMain`) and `:sharedUi` (`commonMain` + `jvmSharedMain` + `jvmMain`) compile for Desktop JVM alongside Android (`:app`, `:tv`, `:wearos`), Go (`backend/`), and `web/`. Rather than maintaining a forked repository that drifts behind Android releases, this project adds a first-class `:desktop` application module directly in the OpenChord monorepo delivering desktop parity sequentially across Windows (`x64`) and all major Linux distributions (`AppImage`, `.deb`, `.rpm`, and portable `.tar.gz`), built and released automatically through unified GitHub Actions workflows without destabilizing `:app`.

---

## 2. Goals, Non-Goals & Anti-Goals

### Goals
- **Single-source monorepo:** Add `:desktop` to `openchord/settings.gradle.kts` without breaking headless Linux builds where Android SDK is absent (`settings.gradle.kts` already excludes `:app`, `:tv`, `:wearos` when no Android SDK is configured).
- **Audio excellence with lightweight distribution:** Play YouTube Music (Opus/M4A/HLS/DASH), local files, WebDAV/SMB streams, and downloaded/cached offline audio cleanly via **`mpv`** (`--input-ipc-server` JSON-IPC subprocess) supporting WASAPI (Windows) and PipeWire/PulseAudio/ALSA (Linux), including `mpv af=` Equalizer filters.
- **Full YouTube Music Sign-In & PoToken Playback:** Bundle **JavaFX WebView** (`org.openjfx:javafx-web` + `javafx-swing`, plus manual cookie-paste fallback) to provide interactive Google Sign-In (`accounts.google.com` + `ytcfg` / channel capture) and desktop `PoTokenMinter` ([PoTokenGenerator.kt](file:///d:/projects/community/openchord_music/openchord/shared/src/jvmSharedMain/kotlin/com/music/bitchord/data/innertube/potoken/PoTokenGenerator.kt)) so PoToken-gated & age-restricted tracks work reliably.
- **Zero Regression Risk to Android (`:app`):** Reuse `:shared` and `:sharedUi` directly (including `:sharedUi`'s existing `ui/player/styles/` Modern styles, Classic/Landscape players, and all 7 OpenDeck hardware skins) rather than risking `:app`'s Android-specific AGSL Mochy shaders or KeyStore integrations.
- **Universal Linux & Windows packaging:**
  - **Windows (`x86_64`):** `jpackage` `.msi` installer + portable `.zip` with bundled JRE, JavaFX WebView runtime, and GPLv3 `mpv` runtime (`shinchiro`/`zhongfly` pinned by SHA-256).
  - **All Linux distros (`x86_64`, extensible to `arm64`):** Self-contained **`.AppImage`** (bundling static/self-contained `mpv` so Ubuntu, Arch, Fedora, Debian, openSUSE, NixOS, SteamOS run with zero external deps), plus native **`.deb`**, **`.rpm`**, and portable **`.tar.gz`**.
- **Cross-Platform Backup Compatibility:** Read and write exact Android-compatible `openchord-backup-YYYY-MM-DD.json` (`BackupFile` schema with exact `AppSettings` key strings and preservation of unknown Android keys during round-trips).
- **Seamless Phased Delivery ("One by One"):** Deliver in 4 independently runnable, tested milestones.

### Non-Goals
- macOS `.dmg`/notarization in this project (architecture remains compatible for adding macOS later).
- Porting Android-hardware-attestation `AddonAuth` (`AndroidKeyStore`), QuickJS Android-only addon bindings, or Android AGSL `ui/mochy/` shaders into Desktop (Desktop uses `:sharedUi`'s built-in `ui/player/styles/` Modern player styles and leaves `:app` intact).
- Audio-visual looping `CanvasVideo` or ONNX `Automix` DSP mixing in M1–M3 (`musicVideoSupported = false`, `supportsAutoMixCanvas = false`, and `CanvasVideo` no-op until/unless an optional M4 renderer extension is desired).
- Paid Windows Authenticode EV signing initially (Windows `.msi`/`.zip` ship unsigned with published SHA-256 checksums until a signing cert is added).

### Anti-Goals
- Duplicating YouTube Music API parsing, `InnerTubeXResolver`, `LyricsRepository`, or `:sharedUi` players/screens inside `:desktop`.
- Destabilizing `:app` with invasive refactors—only small, pure-Kotlin helpers with full test coverage (`LikedSongsEngine`, backup serialization helpers, or `NewPipe` `Utils` sharing) are extracted from `:app` when proven safe; Android UI screens (`DetailScreen`, `SettingsSheet`) are backed by clean desktop composables in `:desktop` / `:sharedUi` without altering `:app`.
- Dynamically scraping all host `.so` libraries from `ubuntu-latest` into Linux `.AppImage` (causes glibc/driver crashes across other distros).

---

## 3. Architecture & Approaches Considered

| Approach | Summary | Trade-offs | Decision |
| :--- | :--- | :--- | :--- |
| **A. `:desktop` KMP Compose + `mpv` (JSON-IPC) + JavaFX WebView** | Native Compose Desktop module in `openchord/desktop/`; `mpv` subprocess over pipe/Unix socket; OpenJFX WebView for Google Login & `PoTokenMinter`. | Lightweight, stable DASH/HLS/Opus/FLAC/network streams, gapless pre-loading (`append-play`), OS audio backends cleanly handled by `mpv`, real YouTube PoToken minting & sign-in; requires per-OS `mpv` + OpenJFX staging in CI. | **Chosen** |
| **B. `:desktop` KMP Compose + `vlcj` (`libvlc`)** | Java JNI wrapper around `libvlc`. | Heavy ~80–120 MB plugin tree, gapless & Linux distro `.so` ABI issues. | Rejected |
| **C. Separate repo or Electron/Tauri (`web/`)** | Standalone web/JS app or separate repo. | Throws away `:shared` & `:sharedUi` and fractures releases. | Rejected |

---

## 4. Module & Component Design

### 4.1 Monorepo Layout (`d:\projects\community\openchord_music\openchord`)

```text
openchord/
  settings.gradle.kts           # Include ":desktop" cleanly (always included for desktop & full builds)
  build.gradle.kts              # Shared version metadata (bitchordVersionName / bitchordVersionCode)
  shared/                       # KMP: Innertube, StreamResolver, PoTokenGenerator, LyricsRepository, TopPicks, QueueTimeline
  sharedUi/                     # KMP Compose: Home, Explore, Library, Mixes, Search, NowPlayingScreen, LandscapePlayer, OpenDeck, ui/player/styles/
  app/                          # Android phone (left completely stable; Mochy AGSL + AddonAuth stay Android-only)
  tv/                           # Android TV
  wearos/                       # Wear OS
  desktop/                      # NEW: Compose Desktop application
    build.gradle.kts            # Uses same CMP_DESKTOP rule (1.10.3 Windows / 1.12.0 Linux) + OpenJFX WebView + mpv staging
    packaging/
      linux/                    # openchord.desktop, icon, nfpm.yaml (.deb/.rpm), AppImage AppRun/build script
      windows/                  # openchord.ico, WiX/MSI guidance, mpv staging scripts
    src/
      main/kotlin/com/music/openchord/desktop/
        Main.kt                 # Single-instance lock, Compose Window, shortcuts, Esc -> PlayerBack.dispatch(), tray toggle
        AppShell.kt             # Responsive desktop navigation rail, content frame, mini/full player + Modern/OpenDeck host
        DesktopViewModel.kt     # Feeds, search, library, detail navigation, queue orchestration, like/download sync
        audio/
          MpvProcess.kt         # Bundled/PATH mpv discovery, launch, crash supervision, clean process shutdown on exit
          MpvIpcClient.kt       # Windows Named Pipe (\\.\pipe\...) & Linux Unix Domain Socket JSON-IPC transport
          MpvAudioEngine.kt     # Playback, per-track HTTP headers/cookies, gapless append-play, seek, volume, speed, EQ (af=)
        auth/
          JavaFxRuntime.kt      # Lazy JavaFX Platform toolkit bootstrap & availability check
          DesktopPoTokenMinter.kt # PoTokenMinter driving shared PO_TOKEN_HTML inside JavaFX WebEngine
          DesktopSignInDialog.kt# Embedded JavaFX WebView Google login (captures cookies + ytcfg/DataSyncId) + cookie-paste fallback
          DesktopAuthStore.kt   # Account sessions JSON + POSIX 0600 (Linux) / DPAPI or user-scoped AppData (Windows)
        platform/
          DesktopPaths.kt       # XDG (Linux) & %APPDATA%/%LOCALAPPDATA% (Windows)
          DesktopSettings.kt    # AppSettings-compatible key/PrefValue persistence (preserves unknown Android keys on round-trip)
          DesktopLikesStore.kt  # Offline-first liked tracks + pendingSync account flush (mirrors/shares LikedSongsEngine)
          DesktopDownloads.kt   # Multi-threaded track downloader + offline catalog + Download Liked Songs sync
          DesktopBackup.kt      # Shared-compatible BackupFile export/import (openchord-backup-YYYY-MM-DD.json)
          DesktopAppUiHost.kt   # AppUiHost implementation (LocalPullToRefreshEnabled = false)
          DesktopPlayerHost.kt  # PlayerHost + PlayerSettingsSource (Modern styles, OpenDeck, lyrics translation, output picker)
        os/
          TrayController.kt     # Compose Tray + minimize-to-tray (guarded by SystemTray.isSupported())
          MediaKeysBridge.kt    # Platform router -> MprisService (Linux) / SmtcBridge (Windows)
          MprisService.kt       # Pure-JVM D-Bus org.mpris.MediaPlayer2 & Player via dbus-java
          SmtcBridge.kt         # Lightweight JNA/WinRT Windows 10/11 SMTC media key & overlay integration
          DiscordRpcClient.kt   # Desktop Discord Rich Presence IPC over local Discord pipe/socket
          FilePicker.kt         # Native file/folder picker (XDG Desktop Portal / Swing/AWT fallback)
      test/kotlin/...           # Unit & integration tests (MpvIpcClient, MpvAudioEngine, DesktopSettings/Backup round-trip, DesktopLikesStore, DesktopPaths)
  .github/workflows/
    check.yml                   # Existing Android/Backend + new desktop matrix (ubuntu-latest, windows-latest)
    release.yml                 # Existing Android/TV/Wear + new build-desktop-windows & build-desktop-linux releasing together
```

### 4.2 Contracts & Edge Cases Handled
- **`NewPipeExtractor` Runtime on Desktop:** `shared/build.gradle.kts` marks `NewPipeExtractor` as `compileOnly`. `:desktop` declares `NewPipeExtractor` runtime + its stripped/patched `Utils` cleanly inside `:desktop` (or safely moved to `:shared` `jvmSharedMain`) so fallback stream extraction succeeds without breaking Android's `stripNewPipeExtractorUtils` task.
- **Compose Desktop Version Alignment (`CMP_DESKTOP`):** `:desktop/build.gradle.kts` uses the identical OS check from [sharedUi/build.gradle.kts](file:///d:/projects/community/openchord_music/openchord/sharedUi/build.gradle.kts#L25-L30) (`1.10.3` on Windows for Haze `1.3.1` compatibility; `1.12.0` on Linux).
- **Modern Player Styles:** Desktop mounts `:sharedUi`'s built-in `ui/player/styles/` (`TurntablePlayerStyle`, `IpodPlayerStyle`, `BedsidePlayerStyles`, `PosterTimelineLyricsStyles`) directly inside `NowPlayingScreen` alongside `LandscapePlayer` and all 7 OpenDeck decks + `DeckLyricsOverlay`. `:app/ui/mochy/` remains untouched.
- **Audio Engine (`MpvAudioEngine`):**
  - Launches `mpv --no-video --no-terminal --idle=yes --force-window=no --audio-display=no --input-ipc-server=<endpoint> --prefetch-playlist=yes --gapless-audio=weak`.
  - Attaches track headers (`User-Agent`, `Referer`, `Cookie` / WebDAV Basic auth) per loaded item so credentials never leak across sources.
  - Exposes real audio output devices via `mpv` `audio-device-list` and audio EQ presets via `af=lavfi=[equalizer=...]`.
  - Supports **static/bundled `mpv`** on Windows (`shinchiro`/`zhongfly` GPLv3 build cached by SHA-256 in CI) and Linux AppImage/tarball (statically linked `mpv` build + fallback to `PATH` `mpv` for `.deb`/`.rpm` installs).

---

## 5. Phased Implementation Roadmap ("One by One")

| Milestone | Scope | Exit Criteria |
| :--- | :--- | :--- |
| **M1: `:desktop` Skeleton, `mpv` Engine & CI Matrix** | Add `:desktop` to `settings.gradle.kts`; build `DesktopPaths`, `DesktopSettings` (Android-key compatible), `MpvProcess`, `MpvIpcClient`, `MpvAudioEngine`; basic window with `Home`/`Search`, play/pause/seek/volume/next/prev controls; configure `.github/workflows/check.yml` for Windows + Ubuntu `:desktop:test` & packaging check. | `./gradlew :desktop:test :desktop:run` streams real YouTube audio cleanly on Windows; `check.yml` green on both Ubuntu & Windows. |
| **M2: Full Core Players, OpenDeck, Modern Styles, Lyrics & Auth** | Implement full `AppUiHost` (`DesktopAppUiHost`), `PlayerHost` (`DesktopPlayerHost`), `DesktopViewModel`, `DetailScreen`/`SongActionsMenu` on desktop, Classic/Landscape + OpenDeck + `:sharedUi` Modern styles + `DeckLyricsOverlay`; JavaFX `DesktopPoTokenMinter` + `DesktopSignInDialog` (with cookie-paste fallback); Local Music folder scanner + desktop keyboard shortcuts (`Space`, `Esc`, `Ctrl+K`). | Interactive Google login + PoToken playback + OpenDeck/Modern/Classic players + lyrics/search/library verified on desktop. |
| **M3: OS Integration, Offline Downloads, Likes Sync & Backup** | Add System Tray (`TrayController`), Linux `MprisService` (`dbus-java`), Windows `SmtcBridge`; offline-first `DesktopLikesStore` + `DesktopDownloads` (with Download Liked Songs); `openchord-backup-YYYY-MM-DD.json` export/import round-trip tested against Android `BackupFile` schema; desktop Equalizer (`mpv af=`). | Media keys & tray control playback on Linux/Windows; offline likes persist & sync on reconnect; Android backup JSON imports & re-exports preserving all keys. |
| **M4: Extended Parity & Unified Monorepo Releases** | Add Discord Rich Presence (`DiscordRpcClient`), WebDAV/SMB library browsing & streaming, Listen Together desktop client, GitHub Release update checker; finalize `.github/workflows/release.yml` building Windows (`.msi`, `.zip`, SHA-256) and Linux (`.AppImage`, `.deb`, `.rpm`, `.tar.gz`) into the unified `v*.*.*` release alongside Android & TV APKs. | `:app:assembleDevDebug` & `:desktop` Windows/Linux packages build cleanly in CI and attach to GitHub Releases. |

---

## 6. Monorepo CI/CD Pipeline (`openchord/.github/workflows/`)

- **`check.yml` additions:**
  - `desktop` matrix on `ubuntu-latest` + `windows-latest` running JDK 21: `./gradlew :desktop:test :desktop:createDistributable --no-daemon`.
  - Runs automatically on PRs/pushes without waiting on or blocking Android C++/NDK builds.
- **`release.yml` additions (`v*.*.*` / `workflow_dispatch`):**
  - Reuses single resolved tag (`v<bitchordVersionName>`).
  - **`build-desktop-windows`** (`windows-latest`): downloads & SHA-256 verifies pinned `shinchiro`/`zhongfly` GPLv3 `mpv`, bundles OpenJFX + JRE + `mpv` via Compose `packageMsi` + zip archive -> `OpenChord-<ver>-windows-x64.msi`, `OpenChord-<ver>-windows-x64-portable.zip`, plus `.sha256`.
  - **`build-desktop-linux`** (`ubuntu-latest`): builds Compose app-image + bundles statically linked `mpv` binary (zero host `.so` scraping) -> packages with `appimagetool` & `nfpm` into:
    - `OpenChord-<ver>-linux-x86_64.AppImage`
    - `openchord_<ver>_amd64.deb`
    - `openchord-<ver>-1.x86_64.rpm`
    - `OpenChord-<ver>-linux-x86_64.tar.gz`
  - **`publish-release`:** Attaches Phone APKs, Wear/TV APKs, Windows installers, Linux packages, and checksums to one unified GitHub Release.

---

## 7. Design Decisions Settled (Builder Check Summary)

The following implementation details were explicitly resolved to eliminate ambiguity before planning:
1. **Desktop Auth & PoToken:** JavaFX WebView (`org.openjfx:javafx-web` + `javafx-swing`) handles interactive Google sign-in and `PoTokenMinter`, with cookie-paste fallback.
2. **Android `:app` Safety:** `:app/ui/mochy/` AGSL shaders, `AddonAuth` (`AndroidKeyStore`), and Android-specific `QuickJS` modules stay Android-only; Desktop uses `:sharedUi`'s built-in `ui/player/styles/` Modern player styles and `sharedUi`/`shared` components cleanly without touching `:app`'s behavior.
3. **`BackupFile` Interchangeability:** `DesktopSettings` stores values using Android's exact `AppSettings` key strings (`Map<String, PrefValue>`) and retains unrecognized Android-only keys so Android ↔ Desktop backups round-trip losslessly.
4. **`mpv` Binary Bundling & Licensing:** OpenChord (`GPL-3.0-or-later`) bundles pinned GPLv3 `mpv` binaries on Windows and statically linked `mpv` inside Linux `.AppImage`/`.tar.gz` (while `.deb`/`.rpm` declare system `mpv` dependency), avoiding brittle host library scraping.
5. **Windows Code Signing & Audio Extensions:** Windows `.msi`/`.zip` ship unsigned with SHA-256 checksums initially; `mpv af=` Equalizer is included in M3 while looping `CanvasVideo`/ONNX Automix remain out of initial scope (`supportsAutoMixCanvas = false`).
