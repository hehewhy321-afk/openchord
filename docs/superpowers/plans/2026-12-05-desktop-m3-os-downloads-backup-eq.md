# OpenChord Desktop Milestone 3 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add Desktop OS integrations (System Tray, Linux MPRIS2 D-Bus, Windows media keys/SMTC hook, native file/folder pickers), persistent offline-first Likes & "Download Liked Songs" downloader, Android-compatible `openchord-backup-YYYY-MM-DD.json` import/export + Listening Stats, and `mpv` 7-band Equalizer + Desktop Settings/Downloads UI.

**Architecture:** Isolate OS transports cleanly under `desktop/.../os/` using `dbus-java` 5.2.0 (pure-JVM UnixDomainSocket MPRIS2 on Linux) and `jna-platform` 5.19.1 (Windows global media hotkeys), build offline-first `DesktopLikesStore`, `DesktopDownloads`, and `DesktopBackup` under `desktop/.../platform/` reusing exact Android `AppSettings` keys & `BackupFile` schema, map `:shared`'s `EqLayout.MANUAL_BANDS_HZ` & `EqualizerPreset` to `mpv af=lavfi=[...]` filters, and wire everything into `DesktopViewModel`, `DesktopShell`, `DesktopSettingsScreen`, `DesktopDownloadsScreen`, and `Main.kt` with zero edits to `:app`.

**Tech Stack:** Kotlin 2.3.20, Compose Multiplatform, `com.github.hypfvieh:dbus-java-core:5.2.0`, `com.github.hypfvieh:dbus-java-transport-native-unixsocket:5.2.0`, `net.java.dev.jna:jna-platform:5.19.1`, OkHttp (`Http.client`), `:shared` (`EqualizerPreset`, `EqLayout`, `YtMusicRepository`), JUnit 4.

**Spec:** [docs/superpowers/specs/2026-12-04-desktop-monorepo-design.md](../specs/2026-12-04-desktop-monorepo-design.md)

---

## Global Constraints

- **Zero Impact on `:app`:** Do NOT edit any file under `app/`, `tv/`, or `wearos/`.
- **`CMP_DESKTOP` Consistency:** Keep `CMP_DESKTOP` (`1.10.3` Windows / `1.12.0` Linux) unchanged in `desktop/build.gradle.kts`.
- **Headless / Wayland Guarding:** `MprisService`, `SmtcBridge`, `TrayController`, and `FilePicker` must guard cleanly against headless CI (`GraphicsEnvironment.isHeadless()`, missing `SystemTray`, absent D-Bus session bus, non-Windows OS) and never throw during unit tests or startup.
- **Backup Compatibility:** `DesktopBackup.suggestedName()` must produce `openchord-backup-yyyy-MM-dd.json`; `BackupFile` (`app = "bitchord"`, `version = 1`) preserves unknown Android settings keys and `listening` buckets losslessly.
- **Offline-First Likes & Downloads:** Liking/unliking always persists locally immediately (without sign-in, never rolling back on offline network errors), queues pending sync, flushes automatically when signed in + online, and feeds "Download liked songs".

## Review Focus

1. **Headless Linux/Windows CI safety for Tray, MPRIS, SMTC, FilePicker:** Instantiating or closing OS bridges on headless CI or non-target OS must succeed cleanly as no-op without `HeadlessException`, `UnsatisfiedLinkError`, or `DBusException` escaping.
2. **Offline-first Likes + "Download liked songs" without login:** Liking a song while signed out persists across `DesktopLikesStore` reloads, triggers local download when `downloadLikedSongs = true`, and flushes cleanly once `canSyncRemote()` becomes true and `rateRemote` succeeds (while staying queued if `rateRemote` fails).
3. **Android ↔ Desktop Backup JSON round-trip:** Importing an Android `BackupFile` containing Android-only prefs (`bit_perfect_mode`) + `listening` `StoredBucket` entries, changing a desktop setting, and re-exporting must retain both unknown Android keys and unmodified listening buckets verbatim.
4. **Equalizer `mpv af=` filter formatting & cleanup:** `FLAT` / disabled produces an empty `""` filter string; active bands from `EqLayout.MANUAL_BANDS_HZ` produce deterministic valid `lavfi=[equalizer=...]` filter graphs clamped within `[-12f, 12f]` dB.
5. **Downloads concurrency, cancellation & missing/partial file cleanup:** Partial `.part` files are cleaned up on HTTP failure and never marked downloaded.

---

### Task 1: OS Integrations (`MprisService`, `SmtcBridge`, `TrayController`, `FilePicker`)

**Files:**
- Modify: `openchord/desktop/build.gradle.kts` (add `dbus-java-core:5.2.0`, `dbus-java-transport-native-unixsocket:5.2.0`, `jna-platform:5.19.1`)
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/os/MediaKeysBridge.kt`
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/os/MprisService.kt`
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/os/SmtcBridge.kt`
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/os/TrayController.kt`
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/os/FilePicker.kt`
- Test: `openchord/desktop/src/test/kotlin/com/music/openchord/desktop/os/DesktopOsIntegrationTest.kt`

**Interfaces:**
- Produces:
  - `data class MediaTransportCallbacks(val onPlay: () -> Unit, val onPause: () -> Unit, val onPlayPause: () -> Unit, val onNext: () -> Unit, val onPrevious: () -> Unit, val onStop: () -> Unit = {}, val onSeekOffsetUs: (Long) -> Unit = {})`
  - `interface MediaKeysBridge { fun start(callbacks: MediaTransportCallbacks); fun updateNowPlaying(title: String, artist: String, album: String?, artUrl: String?, trackId: String, durationUs: Long, isPlaying: Boolean); fun updatePosition(positionUs: Long); fun close() }`
  - `object PlatformMediaKeysBridge { fun create(osName: String = ...): MediaKeysBridge }`
  - `object TrayController { fun isSupported(): Boolean; ... }`
  - `object DesktopFilePicker { fun pickDirectory(title: String, initialDir: Path? = null): Path?; fun pickOpenFile(...): Path?; fun pickSaveFile(title: String, defaultName: String, initialDir: Path? = null): Path? }`

- [ ] **Step 1:** Add `dbus-java-core:5.2.0`, `dbus-java-transport-native-unixsocket:5.2.0`, and `jna-platform:5.19.1` to `desktop/build.gradle.kts` (keeping `CMP_DESKTOP` intact).
- [ ] **Step 2:** Write `DesktopOsIntegrationTest.kt` testing `MediaKeysBridge` no-op/headless safety on current OS, MPRIS D-Bus object path/metadata map formatting, Windows hotkey ID dispatch mapping, and `TrayController.isSupported()` safety. Confirm Red failure.
- [ ] **Step 3:** Implement `MediaKeysBridge.kt`, `MprisService.kt`, `SmtcBridge.kt`, `TrayController.kt`, and `FilePicker.kt`.
- [ ] **Step 4:** Run `.\gradlew.bat :desktop:test --no-daemon` on JDK 21, verify green, commit on branch.

---

### Task 2: Offline-First `DesktopLikesStore`, `DesktopDownloads`, & `DesktopBackup`

**Files:**
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/platform/DesktopLikesStore.kt`
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/platform/DesktopDownloads.kt`
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/platform/DesktopBackup.kt`
- Test: `openchord/desktop/src/test/kotlin/com/music/openchord/desktop/platform/DesktopLikesAndDownloadsTest.kt`
- Test: `openchord/desktop/src/test/kotlin/com/music/openchord/desktop/platform/DesktopBackupAndStatsTest.kt`

**Interfaces:**
- Produces:
  - `class DesktopLikesStore(private val file: Path)`: `likedSongs: StateFlow<List<Song>>`, `localRatings: StateFlow<Map<String, LikeStatus>>`, `pendingSync: StateFlow<Map<String, LikeStatus>>`, `recordRating(videoId: String, status: LikeStatus, song: Song? = null, queueForAccountSync: Boolean = true)`, `markSynced(...)`, `clearSyncedOnAccountChange()`, `suspend fun flushPending(canSyncRemote: () -> Boolean, rateRemote: suspend (String, LikeStatus) -> Result<Unit>): Int`.
  - `@Serializable data class DownloadedTrackEntry(val videoId: String, val title: String, val artist: String, val thumbnailUrl: String? = null, val durationText: String? = null, val albumName: String? = null, val filePath: String, val addedAtMs: Long)`
  - `class DesktopDownloadsManager(private val downloadsDir: Path, private val indexFile: Path, private val resolver: suspend (Song) -> ResolvedDownload?, ...)` with `entries: StateFlow<Map<String, DownloadedTrackEntry>>`, `downloadedIds: StateFlow<Set<String>>`, `activeProgress: StateFlow<Map<String, Float>>`, `suspend fun downloadSong(song: Song): Result<DownloadedTrackEntry>`, `suspend fun syncLikedSongs(likedSongs: List<Song>)`, `fun deleteDownload(videoId: String)`, `fun localFileUriFor(videoId: String): String?`.
  - `object DesktopBackup`: `suggestedName(): String` (`openchord-backup-yyyy-MM-dd.json`), `exportTo(file: Path, settings: DesktopSettingsStore, stats: DesktopListeningStats)`, `importFrom(file: Path, settings: DesktopSettingsStore, stats: DesktopListeningStats): DesktopBackupSummary`.
  - `class DesktopListeningStats(private val dir: Path)` recording monthly JSON buckets matching Android `StoredBucket` + lossless JSON import/export!

- [ ] **Step 1:** Write `DesktopLikesAndDownloadsTest.kt` and `DesktopBackupAndStatsTest.kt` covering offline-first likes persistence & retry flush, partial download cleanup on HTTP error, `syncLikedSongs` skipping already-downloaded tracks, `DesktopBackup.suggestedName()`, and Android `BackupFile` unknown-key + `listening` bucket round-trip. Verify Red failure.
- [ ] **Step 2:** Implement `DesktopLikesStore.kt`, `DesktopDownloads.kt`, and `DesktopBackup.kt` reusing `writeTextAtomically` from `DesktopSettings.kt`.
- [ ] **Step 3:** Run `.\gradlew.bat :desktop:test --no-daemon` on JDK 21, verify green, commit on branch.

---

### Task 3: `mpv` Equalizer, Settings/Downloads Screens, & Full Wiring (`DesktopViewModel` / `DesktopShell` / `Main.kt`)

**Files:**
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/audio/MpvEqualizer.kt`
- Modify: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/audio/MpvAudioEngine.kt` (add `setEqualizer(enabled: Boolean, bandsDb: List<Float>)`)
- Modify: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/platform/DesktopSettings.kt` (add `equalizerEnabled`, `equalizerBands`, `equalizerPreset`, `downloadLikedSongs`, `minimizeToTray` using Android `KEY_*` strings)
- Modify: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/platform/DesktopAppUiHost.kt` (live `downloadedIdsFlow`)
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/ui/DesktopSettingsScreen.kt`
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/ui/DesktopDownloadsScreen.kt`
- Modify: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/DesktopViewModel.kt`
- Modify: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/ui/DesktopShell.kt`
- Modify: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/Main.kt`
- Test: `openchord/desktop/src/test/kotlin/com/music/openchord/desktop/DesktopEqAndWiringTest.kt`

**Interfaces:**
- Produces:
  - `object MpvEqualizer { fun buildFilterChain(enabled: Boolean, bandsDb: List<Float>): String }` using `EqLayout.MANUAL_BANDS_HZ` `[60f, 150f, 400f, 1000f, 2500f, 6000f, 14000f]`
  - `DesktopTab { HOME, EXPLORE, MIXES, LIBRARY, DOWNLOADS, SEARCH, LOCAL, SETTINGS }`
  - Full Settings UI (Appearance, Playback & 7-band EQ w/ `EqualizerPreset`, Downloads + Download Liked Songs toggle, Local Music Folders via native picker, Backup Export/Import `openchord-backup-*.json`, Minimize to Tray, mpv path override).

- [ ] **Step 1:** Write `DesktopEqAndWiringTest.kt` testing `MpvEqualizer.buildFilterChain` (disabled/FLAT -> `""`, active clamped `[-12f, 12f]` filters), `DesktopSettings` EQ/downloads/tray persistence, and `DesktopViewModel` offline likes + `Download Liked Songs` + EQ update forwarding to `MpvAudioEngine`. Confirm Red failure.
- [ ] **Step 2:** Implement `MpvEqualizer.kt`, update `MpvAudioEngine.kt`, `DesktopSettings.kt`, `DesktopAppUiHost.kt`, build `DesktopSettingsScreen.kt` & `DesktopDownloadsScreen.kt`, and wire `DesktopLikesStore`, `DesktopDownloadsManager`, `DesktopBackup`, `MediaKeysBridge`, `TrayController`, and EQ cleanly into `DesktopViewModel.kt`, `DesktopShell.kt`, and `Main.kt`.
- [ ] **Step 3:** Run full verification `.\gradlew.bat :shared:jvmTest :sharedUi:jvmTest :desktop:test :desktop:assemble :app:testDevDebugUnitTest :tv:testDevDebugUnitTest --no-daemon` on JDK 21, confirm zero `:app` edits, commit.
