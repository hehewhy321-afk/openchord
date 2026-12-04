# OpenChord Desktop Milestone 1 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Stand up the `:desktop` Compose Multiplatform module inside the OpenChord monorepo with `DesktopPaths`, Android-compatible `DesktopSettings`, `mpv` JSON-IPC audio streaming, `AppUiHost`/`PlayerHost` bindings, a runnable Home + Search + Playback shell, and cross-platform Ubuntu + Windows GitHub Actions CI (`check.yml`).

**Architecture:** Add `:desktop` (`org.jetbrains.kotlin.jvm` + `org.jetbrains.compose`) directly to `openchord/settings.gradle.kts`, reusing `:shared` (`YtMusicRepository`, `StreamResolver`, `InnerTubeXResolver`, `LyricsRepository`) and `:sharedUi` (`HomeScreen`, `SearchScreen`, `AppUi`, `PlayerPlatform`, `PlayerBack`). Drive `mpv` in idle mode over JSON-IPC (Windows Named Pipes and Linux Unix domain sockets) with bundled-then-`PATH` binary discovery and clean separation so `:app` remains completely untouched.

**Tech Stack:** Kotlin 2.3.20 (JVM 17 bytecode, JDK 21 runtime), Compose Multiplatform (`1.10.3` Windows / `1.12.0` Linux via `CMP_DESKTOP`), Coroutines `1.10.2`, Kotlinx Serialization JSON `1.11.0`, NewPipeExtractor `v0.26.3`, `mpv` JSON-IPC, JUnit 4 / `kotlin.test`.

**Spec:** [docs/superpowers/specs/2026-12-04-desktop-monorepo-design.md](../specs/2026-12-04-desktop-monorepo-design.md) *(Milestone 1 of 4; M2–M4 follow sequentially after M1 is verified green).*

---

## Global Constraints

- **Compose Desktop Version Pin (`CMP_DESKTOP`):** Honor the exact OS split from `sharedUi/build.gradle.kts` (`1.10.3` on Windows for Haze `1.3.1` Skia compatibility; `1.12.0` on Linux).
- **Zero Impact on `:app`:** Do not modify `:app` source code or `app/build.gradle.kts` in Milestone 1; desktop uses upstream `NewPipeExtractor:v0.26.3` cleanly on Java 17/21 without stripping `Utils.class`.
- **Single Android-Less Build Compatibility:** `./gradlew :desktop:test` and `./gradlew :desktop:createDistributable` must succeed cleanly even when Android SDK is absent (matches `settings.gradle.kts` desktop-only mode).
- **Cross-Platform Storage Paths:** Config/auth/settings under XDG (`$XDG_CONFIG_HOME/OpenChord`, `$XDG_DATA_HOME/OpenChord`, `$XDG_CACHE_HOME/OpenChord`) on Linux and `%APPDATA%\OpenChord` / `%LOCALAPPDATA%\OpenChord\Cache` on Windows.
- **Settings Key Compatibility:** `DesktopSettings` stores values using exact Android `AppSettings` key strings (`Map<String, PrefValue>`) and preserves unknown Android-only keys across load/save cycles.
- **Local UI Overrides:** Desktop UI wraps root content with `LocalPullToRefreshEnabled provides false` so mouse wheel scrolling never triggers mobile pull-to-refresh.

## Review Focus

1. **Missing `mpv` binary on startup:** When neither bundled `app.dir/bin/mpv(.exe)` nor `PATH` `mpv` exists, app launches cleanly, exposes an actionable `MissingMpv` status banner in UI, and never crashes with an uncaught exception (test in Task 4).
2. **Fragmented or multi-line JSON-IPC frames & CRLF:** IPC reader handles partial socket reads, multiple `\n`-delimited JSON objects in one chunk, and non-matching unsolicited `event` notifications interleaved between request replies (test in Task 4).
3. **Rapid consecutive track changes / stale `eof-reached` events:** Loading Track B while Track A is buffering or finishing must ignore Track A's stale `eof-reached` / `end-file` events and apply Track B's per-track HTTP headers without leaking Track A's headers (test in Task 5).
4. **Windows vs Linux file/pipe path & quote escaping in IPC JSON:** Paths/URLs containing spaces, non-ASCII characters, backslashes, or quotes serialize cleanly as JSON strings without command injection (test in Task 4 & Task 5).
5. **Android↔Desktop settings & unknown-key preservation:** Importing or loading a `DesktopSettings` JSON snapshot containing unknown Android keys (e.g. `bit_perfect_mode`, `hide_nav_bar_in_player`) and updating a desktop key must preserve all unknown keys verbatim on write (test in Task 2).

---

### Task 1: `:desktop` Gradle Module & Shared Smoke Linkage

**Files:**
- Modify: `openchord/settings.gradle.kts:18-42`
- Create: `openchord/desktop/build.gradle.kts`
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/DesktopAppInfo.kt`
- Test: `openchord/desktop/src/test/kotlin/com/music/openchord/desktop/DesktopSmokeTest.kt`

**Interfaces:**
- Consumes: `:shared`, `:sharedUi`, `rootProject.extra["bitchordVersionName"]`
- Produces: `DesktopAppInfo` (`APP_NAME`, `versionName(): String`) and working Gradle tasks `:desktop:test`, `:desktop:run`, `:desktop:createDistributable`

- [ ] **Step 1: Add `include(":desktop")` in `openchord/settings.gradle.kts` right alongside `:shared` and `:sharedUi` (outside the Android-SDK `if` block so headless desktop builds always include `:desktop`)**
- [ ] **Step 2: Create `openchord/desktop/build.gradle.kts`**

Configure plugins `org.jetbrains.kotlin.jvm`, `org.jetbrains.compose`, `org.jetbrains.kotlin.plugin.compose`, `org.jetbrains.kotlin.plugin.serialization`; apply `CMP_DESKTOP` (`"1.10.3"` on Windows, `"1.12.0"` otherwise); depend on `project(":shared")`, `project(":sharedUi")`, `compose.desktop.currentOs` (using explicit `org.jetbrains.compose.desktop:desktop-jvm-*:$CMP_DESKTOP` or `compose.desktop.currentOs` aligned cleanly), `com.github.TeamNewPipe:NewPipeExtractor:v0.26.3`, `kotlinx-coroutines-swing`, `junit:junit:4.13.2`; configure `compose.desktop.application { mainClass = "com.music.openchord.desktop.MainKt" ... }` with `nativeDistributions` (`Msi`, `Deb`, `Rpm`).

- [ ] **Step 3: Write failing smoke test**

```kotlin
package com.music.openchord.desktop

import com.music.bitchord.data.model.Song
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopSmokeTest {
    @Test
    fun `shared models and app info resolve cleanly on desktop jvm`() {
        val song = Song(videoId = "abc", title = "Test", artist = "Artist", thumbnailUrl = null)
        assertTrue(song.videoId == "abc" && DesktopAppInfo.APP_NAME == "OpenChord")
    }
}
```

- [ ] **Step 4: Run test to verify it fails (`DesktopAppInfo` missing)**

Run: `.\gradlew.bat :desktop:test --no-daemon`
Expected: FAIL compilation due to unresolved `DesktopAppInfo`.

- [ ] **Step 5: Implement `DesktopAppInfo` in `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/DesktopAppInfo.kt`**

Expose `object DesktopAppInfo` with `const val APP_NAME = "OpenChord"` and `fun versionName(): String`.

- [ ] **Step 6: Run test to verify it passes**

Run: `.\gradlew.bat :desktop:test --no-daemon`
Expected: PASS (`1 test, 0 failures`).

- [ ] **Step 7: Commit**

```bash
git add settings.gradle.kts desktop/build.gradle.kts desktop/src/
git commit -m "feat(desktop): scaffold :desktop Compose Multiplatform Gradle module"
```

---

### Task 2: `DesktopPaths` & Android-Compatible `DesktopSettings`

**Files:**
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/platform/DesktopPaths.kt`
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/platform/DesktopSettings.kt` (package `com.music.openchord.desktop.platform`)
- Test: `openchord/desktop/src/test/kotlin/com/music/openchord/desktop/platform/DesktopSettingsTest.kt`

**Interfaces:**
- Consumes: `com.music.bitchord.data.appearance.*`, `com.music.bitchord.data.settings.*`, `com.music.bitchord.ui.player.PlayerSettingsSource`
- Produces:
  - `object DesktopPaths { fun resolve(osName: String, env: Map<String, String>, userHome: String): Directories }` (`data class Directories(val configDir: Path, val dataDir: Path, val cacheDir: Path)`) + `fun current(): Directories`
  - `@Serializable data class StoredPrefValue(val type: String, val value: String? = null, val values: List<String> = emptyList())`
  - `class DesktopSettingsStore(private val file: Path) : PlayerSettingsSource` with `exportPrefs(): Map<String, StoredPrefValue>`, `importPrefs(incoming: Map<String, StoredPrefValue>)`, setters matching `AppSettings` (`setAudioQualityWifi`, `setPlayerTheme`, `setDeckLayout`, `setDeckThemeId`, `setAutoplay`, `setRepeatMode`, `setShuffleEnabled`, `setDesktopVolume`, `setMpvPathOverride`, `setPinnedPlaylists`, `setLibrarySort`, `setSwipeToPlayNext`, `addSearchHistory`, etc.).

- [ ] **Step 1: Write failing tests covering XDG/Windows path resolution, persistence, and unknown Android key round-trip preservation (Review Focus #5)**

```kotlin
package com.music.openchord.desktop.platform

import com.music.bitchord.data.settings.AudioQuality
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopSettingsTest {
    @Test
    fun `paths respect XDG variables on linux and AppData on windows`() {
        val linux = DesktopPaths.resolve(
            osName = "Linux",
            env = mapOf("XDG_CONFIG_HOME" to "/tmp/cfg", "XDG_DATA_HOME" to "/tmp/data", "XDG_CACHE_HOME" to "/tmp/cache"),
            userHome = "/home/user",
        )
        assertEquals("/tmp/cfg/OpenChord", linux.configDir.toString().replace('\\', '/'))
        assertEquals("/tmp/data/OpenChord", linux.dataDir.toString().replace('\\', '/'))
        assertEquals("/tmp/cache/OpenChord", linux.cacheDir.toString().replace('\\', '/'))

        val win = DesktopPaths.resolve(
            osName = "Windows 11",
            env = mapOf("APPDATA" to "C:/Users/U/AppData/Roaming", "LOCALAPPDATA" to "C:/Users/U/AppData/Local"),
            userHome = "C:/Users/U",
        )
        assertTrue(win.configDir.toString().replace('\\', '/').endsWith("Roaming/OpenChord"))
        assertTrue(win.cacheDir.toString().replace('\\', '/').endsWith("Local/OpenChord/Cache"))
    }

    @Test
    fun `preserves unrecognized android keys when updating desktop settings`() {
        val tempFile = Files.createTempFile("openchord-settings", ".json")
        try {
            val first = DesktopSettingsStore(tempFile)
            first.importPrefs(
                mapOf(
                    "bit_perfect_mode" to StoredPrefValue("bool", "true"),
                    "audio_quality_wifi" to StoredPrefValue("string", "MAX"),
                ),
            )
            first.setDesktopVolume(0.65f)

            val reloaded = DesktopSettingsStore(tempFile)
            val exported = reloaded.exportPrefs()
            assertEquals("true", exported["bit_perfect_mode"]?.value)
            assertEquals(AudioQuality.MAX, reloaded.audioQualityWifi.value)
            assertEquals(0.65f, reloaded.desktopVolume.value, 0.001f)
        } finally {
            Files.deleteIfExists(tempFile)
        }
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `.\gradlew.bat :desktop:test --tests "*DesktopSettingsTest" --no-daemon`
Expected: FAIL with missing `DesktopPaths` and `DesktopSettingsStore`.

- [ ] **Step 3: Implement `DesktopPaths.kt` (`Directories`, `resolve`, `current`)**

- [ ] **Step 4: Implement `DesktopSettings.kt` (`StoredPrefValue`, `DesktopSettingsStore : PlayerSettingsSource` backed by atomic temp-file-and-move JSON under exact Android `AppSettings` key strings)**

Inspect exact `AppSettings` key strings from `openchord/app/src/main/java/com/music/bitchord/data/settings/AppSettings.kt` (`KEY_*` constants) during implementation so key names (`audio_quality_wifi`, `audio_quality_cellular`, `player_theme`, `deck_layout`, etc.) match 100% verbatim.

- [ ] **Step 5: Run test to verify it passes**

Run: `.\gradlew.bat :desktop:test --tests "*DesktopSettingsTest" --no-daemon`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add desktop/src/main/kotlin/com/music/openchord/desktop/platform/ desktop/src/test/kotlin/com/music/openchord/desktop/platform/
git commit -m "feat(desktop): add XDG/Windows paths and Android-compatible DesktopSettings"
```

---

### Task 3: `DesktopStreamHooks` (Shared Stream Resolution Wiring)

**Files:**
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/platform/DesktopStreamHooks.kt`
- Test: `openchord/desktop/src/test/kotlin/com/music/openchord/desktop/platform/DesktopStreamHooksTest.kt`

**Interfaces:**
- Consumes: `MonotonicClock`, `TrackLog`, `StreamResolver`, `InnerTubeXResolver`, `InnerTubeXResolver.ConfigStore`, `DesktopSettingsStore`, `DesktopPaths`
- Produces: `object DesktopStreamHooks { fun install(dirs: DesktopPaths.Directories, settings: DesktopSettingsStore) }` + `FileBackedInnerTubeConfigStore(file: Path)`

- [ ] **Step 1: Write failing test verifying `InnerTubeXResolver.ConfigStore` persists string/long entries cleanly across reloads and hooks wire quality/premium settings**

- [ ] **Step 2: Run test to verify it fails**

Run: `.\gradlew.bat :desktop:test --tests "*DesktopStreamHooksTest" --no-daemon`
Expected: FAIL compilation.

- [ ] **Step 3: Implement `DesktopStreamHooks.kt`**

Mirror [AndroidStreamHooks.kt](file:///d:/projects/community/openchord_music/openchord/app/src/main/java/com/music/bitchord/data/innertube/AndroidStreamHooks.kt) using `System.nanoTime() / 1_000_000L` for `MonotonicClock.nowMs`, `StreamResolver.maxKbps` / `premiumAudio` reading `DesktopSettingsStore`, JSON-backed `InnerTubeXResolver.ConfigStore` in `dirs.dataDir/innertubex_config.json`, `Innertube.appLanguage`, and `InnerTubeXResolver.init(filesDir = dirs.dataDir.toFile(), store = ..., poTokenProvider = null)` (cleanly ready for M2's JavaFX `PoTokenMinter`).

- [ ] **Step 4: Run test to verify it passes**

Run: `.\gradlew.bat :desktop:test --tests "*DesktopStreamHooksTest" --no-daemon`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add desktop/src/main/kotlin/com/music/openchord/desktop/platform/DesktopStreamHooks.kt desktop/src/test/kotlin/com/music/openchord/desktop/platform/DesktopStreamHooksTest.kt
git commit -m "feat(desktop): wire DesktopStreamHooks and InnerTubeX config persistence"
```

---

### Task 4: `MpvProcess` & Cross-Platform `MpvIpcClient`

**Files:**
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/audio/MpvProcess.kt`
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/audio/MpvIpcClient.kt`
- Test: `openchord/desktop/src/test/kotlin/com/music/openchord/desktop/audio/MpvIpcClientTest.kt`

**Interfaces:**
- Produces:
  - `class MissingMpvException(searchedPaths: List<String>) : RuntimeException(...)`
  - `object MpvBinaryResolver { fun findBinary(overridePath: String?, appDir: Path?, pathEnv: String, isWindows: Boolean): Path? }`
  - `class MpvIpcClient` with `connect(...)`, `sendCommand(vararg args: JsonElement): JsonElement`, `observeProperty(id: Int, name: String)`, `events: SharedFlow<MpvEvent>`, `close()`
  - `sealed interface MpvEvent { data class PropertyChange(val id: Int, val name: String, val data: JsonElement?); data class EndFile(val reason: String); object Shutdown }`
  - `class MpvProcessSupervisor(dirs: DesktopPaths.Directories, overridePath: () -> String?)` managing `mpv --no-video --no-terminal --idle=yes --force-window=no --audio-display=no --prefetch-playlist=yes --gapless-audio=weak --input-ipc-server=<endpoint>`

- [ ] **Step 1: Write failing tests for binary discovery (bundled -> PATH -> missing without crash, Review Focus #1), fragmented JSON/CRLF IPC parsing + event correlation (Review Focus #2), and special-char JSON escaping (Review Focus #4)**

Write JUnit tests spinning up an in-process mock `ServerSocketChannel` (`StandardProtocolFamily.UNIX` on Linux/Windows 10+ or loopback/stream adapter passed to `MpvIpcSession(reader, writer)`) so IPC protocol framing, concurrent `request_id` responses interleaved with unsolicited `property-change`/`end-file` lines, and special characters (`"Song \"Test\" [Live] \\ C:/a"`, spaces/Unicode) are 100% verified offline without `mpv` installed!

- [ ] **Step 2: Run tests to verify failure**

Run: `.\gradlew.bat :desktop:test --tests "*MpvIpcClientTest" --no-daemon`
Expected: FAIL compilation.

- [ ] **Step 3: Implement `MpvProcess.kt` and `MpvIpcClient.kt`**

Ensure Windows Named Pipe uses `RandomAccessFile(pipePath, "rw")` with clean retry backoff (mpv creates `\\.\pipe\openchord-mpv-<pid>` slightly asynchronously after launch) and Linux uses `UnixDomainSocketAddress.of(sockPath)` (`SocketChannel`) + cleanup of stale socket file before/after process exit. Ensure single-writer mutex & structured `CoroutineScope` cleanup.

- [ ] **Step 4: Run tests to verify pass**

Run: `.\gradlew.bat :desktop:test --tests "*MpvIpcClientTest" --no-daemon`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add desktop/src/main/kotlin/com/music/openchord/desktop/audio/ desktop/src/test/kotlin/com/music/openchord/desktop/audio/
git commit -m "feat(desktop): add MpvBinaryResolver, MpvProcess supervisor, and JSON-IPC client"
```

---

### Task 5: `MpvAudioEngine` (Playback, Headers, Seek, Volume, Devices, Gapless)

**Files:**
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/audio/MpvAudioEngine.kt`
- Test: `openchord/desktop/src/test/kotlin/com/music/openchord/desktop/audio/MpvAudioEngineTest.kt`

**Interfaces:**
- Consumes: `MpvIpcClient`, `MpvProcessSupervisor`, `Song`
- Produces:
  - `data class PlaybackStateSnapshot(val isPlaying: Boolean, val isLoading: Boolean, val positionMs: Long, val durationMs: Long, val volume: Float, val speed: Float, val error: String?, val mpvMissing: Boolean)`
  - `data class AudioDeviceInfo(val name: String, val description: String)`
  - `class MpvAudioEngine(transportFactory: ...)` with `state: StateFlow<PlaybackStateSnapshot>`, `devices: StateFlow<List<AudioDeviceInfo>>`, `activeSampleRateHz: StateFlow<Int?>`, `suspend fun loadTrack(generation: Long, url: String, headers: Map<String, String>, startPlaying: Boolean = true)`, `suspend fun queueNext(url: String?, headers: Map<String, String>)`, `fun togglePlayPause()`, `fun setPlaying(playing: Boolean)`, `fun seekMs(ms: Long)`, `fun setVolume(fraction: Float)`, `fun selectAudioDevice(name: String)`, `val trackEnded: SharedFlow<Long>` (emitting generation of ended track), `fun shutdown()`

- [ ] **Step 1: Write failing tests covering per-track header formatting (`http-header-fields`), seek clamping, volume scaling (`0f..1f` -> `0..100`), gapless `append` reset, and ignoring stale `EndFile` after track generation increments (Review Focus #3)**

- [ ] **Step 2: Run tests to verify failure**

Run: `.\gradlew.bat :desktop:test --tests "*MpvAudioEngineTest" --no-daemon`
Expected: FAIL compilation.

- [ ] **Step 3: Implement `MpvAudioEngine.kt`**

Issue per-file options in `mpv` `loadfile <url> replace 0 http-header-fields="..."` (or `set_property file-local-options/http-header-fields` cleanly—verify `mpv` IPC syntax cleanly so headers reset cleanly per track!), track monotonic `loadGeneration: AtomicLong`, emit `trackEnded(generation)` only on `"eof"` when matching active generation (never on `"stop"` / `"redirect"` from loading a new song), and update `positionMs` cleanly without causing full-tree Compose recomposition issues.

- [ ] **Step 4: Run tests to verify pass**

Run: `.\gradlew.bat :desktop:test --tests "*MpvAudioEngineTest" --no-daemon`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add desktop/src/main/kotlin/com/music/openchord/desktop/audio/MpvAudioEngine.kt desktop/src/test/kotlin/com/music/openchord/desktop/audio/MpvAudioEngineTest.kt
git commit -m "feat(desktop): implement MpvAudioEngine with generation guard and gapless pre-queue"
```

---

### Task 6: `DesktopAppUiHost` & `DesktopPlayerHost` (`:sharedUi` Bridge)

**Files:**
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/platform/DesktopAppUiHost.kt`
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/platform/DesktopPlayerHost.kt`
- Test: `openchord/desktop/src/test/kotlin/com/music/openchord/desktop/platform/DesktopHostsTest.kt`

**Interfaces:**
- Consumes: `AppUi`, `AppUiHost`, `PlayerPlatform`, `PlayerHost`, `DesktopSettingsStore`, `MpvAudioEngine`, `LyricsTranslation`
- Produces:
  - `class DesktopAppUiHost(settings: DesktopSettingsStore, downloadedIdsFlow: StateFlow<Set<String>>) : AppUiHost`
  - `class DesktopPlayerHost(settings: DesktopSettingsStore, engine: MpvAudioEngine, onBannerMessage: (String) -> Unit) : PlayerHost`
  - Install function verifying both `AppUi.host` and `PlayerPlatform.host` resolve cleanly.

- [ ] **Step 1: Write failing test calling `AppUi.install(DesktopAppUiHost(...))` and `PlayerPlatform.install(DesktopPlayerHost(...))` and verifying `swipeToPlayNext`, `settings`, `volume`, `musicVideoSupported == false`, `lyricsShareAvailable == false`, and `outputFormat` updates cleanly**

- [ ] **Step 2: Run test to verify failure**

Run: `.\gradlew.bat :desktop:test --tests "*DesktopHostsTest" --no-daemon`
Expected: FAIL compilation.

- [ ] **Step 3: Implement `DesktopAppUiHost.kt` and `DesktopPlayerHost.kt`**

Delegate `translateLyrics` and `romanizeLyrics` cleanly to `:shared`'s `LyricsTranslation` (`LyricsRepository` helpers), `SystemVolume` directly to `MpvAudioEngine` volume `StateFlow` + `setVolume`, `rememberAudioOutputs` to `MpvAudioEngine.devices`, and `selectAudioOutput` to `MpvAudioEngine.selectAudioDevice(...)`.

- [ ] **Step 4: Run test to verify pass**

Run: `.\gradlew.bat :desktop:test --tests "*DesktopHostsTest" --no-daemon`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add desktop/src/main/kotlin/com/music/openchord/desktop/platform/ desktop/src/test/kotlin/com/music/openchord/desktop/platform/
git commit -m "feat(desktop): implement DesktopAppUiHost and DesktopPlayerHost"
```

---

### Task 7: `DesktopViewModel`, `AppShell` & `Main.kt` (Runnable Core App)

**Files:**
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/DesktopViewModel.kt`
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/ui/DesktopShell.kt`
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/ui/DesktopPlayerBar.kt`
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/Main.kt`
- Test: `openchord/desktop/src/test/kotlin/com/music/openchord/desktop/DesktopViewModelTest.kt`

**Interfaces:**
- Consumes: `YtMusicRepository`, `StreamResolver`, `MpvAudioEngine`, `DesktopSettingsStore`, `HomeScreen`, `SearchScreen`, `LocalPullToRefreshEnabled`, `PlayerBack`, `LikeState`
- Produces:
  - `enum class DesktopTab { HOME, SEARCH }` (extensible for M2 Explore/Library/Downloads/Settings)
  - `class DesktopViewModel(settings: DesktopSettingsStore, engine: MpvAudioEngine, ...)` handling Home load, debounced search + suggestions, queue play/next/prev/auto-advance via `QueueWindow` / queue list, stream resolution (`StreamResolver.resolve`), local `LikeState` toggle, and banner/error state (`mpv` missing / stream errors).
  - Runnable Compose Desktop `Window` in `Main.kt` with keyboard shortcuts (`Escape` -> `PlayerBack.dispatch()`, `Space` when not typing -> toggle play/pause, `Ctrl+K` / `Ctrl+F` -> focus search), `CompositionLocalProvider(LocalPullToRefreshEnabled provides false)`, left navigation rail, `HomeScreen`/`SearchScreen` from `:sharedUi`, bottom `DesktopPlayerBar` (art, title/artist, play/pause, next/prev, seek slider, volume slider, duration), and missing-`mpv` banner.

- [ ] **Step 1: Write failing unit tests for `DesktopViewModel` queue navigation (`playQueue`, `next`, `previous`, auto-advance on `trackEnded`), local `LikeState` toggle without sign-in, and search filter state**

- [ ] **Step 2: Run tests to verify failure**

Run: `.\gradlew.bat :desktop:test --tests "*DesktopViewModelTest" --no-daemon`
Expected: FAIL compilation.

- [ ] **Step 3: Implement `DesktopViewModel.kt`, `DesktopPlayerBar.kt`, `DesktopShell.kt`, and `Main.kt`**

Verify `:sharedUi` `HomeScreen` and `SearchScreen` signatures directly before wiring parameters so all callbacks (`onSongClick`, `onAlbumClick`, `onArtistClick`, `onPlaylistClick`, etc.) match cleanly with helpful placeholder/toast notices for M2 pages (`Detail` opens cleanly or queues track immediately for `Song`).

- [ ] **Step 4: Run unit tests + verify runnable `:desktop:jvmClasses` / `:desktop:createDistributable`**

Run: `.\gradlew.bat :desktop:test :desktop:createDistributable --no-daemon`
Expected: PASS (`tests > 0`, `0` failures, distributable image created in `desktop/build/compose/binaries/`).

- [ ] **Step 5: Commit**

```bash
git add desktop/src/
git commit -m "feat(desktop): add DesktopViewModel, Home/Search shell, player bar, and Main window"
```

---

### Task 8: GitHub Actions Desktop CI Matrix (`openchord/.github/workflows/check.yml`)

**Files:**
- Modify: `openchord/.github/workflows/check.yml`

**Interfaces:**
- Produces: `desktop` job running matrix `[ubuntu-latest, windows-latest]` on JDK 21 with Gradle caching executing `./gradlew :desktop:test :desktop:createDistributable --build-cache --parallel --no-daemon`.

- [ ] **Step 1: Inspect `openchord/.github/workflows/check.yml` and add `desktop` matrix job cleanly beside `android` and `backend`**

Configure `strategy: fail-fast: false`, `matrix: os: [ubuntu-latest, windows-latest]`, `actions/setup-java@v4` with `java-version: '21'` and `distribution: 'temurin'`, `gradle/actions/setup-gradle@v4`, `chmod +x gradlew` (bash shell or cross-platform step gated by `runner.os == 'Linux'`), `./gradlew :desktop:test :desktop:createDistributable --build-cache --parallel --no-daemon`, and `actions/upload-artifact@v4` for test reports on failure.

- [ ] **Step 2: Run full monorepo check locally (Android + Shared + SharedUi + TV + Desktop tests)**

Run: `.\gradlew.bat :shared:jvmTest :sharedUi:jvmTest :desktop:test :app:testDevDebugUnitTest :tv:testDevDebugUnitTest :desktop:createDistributable --no-daemon`
Expected: PASS across all modules (zero Android or Desktop regressions).

- [ ] **Step 3: Commit Milestone 1**

```bash
git add .github/workflows/check.yml
git commit -m "ci(desktop): add Windows and Linux desktop CI checks"
```

---

## Subsequent Milestones (Separate Plans Written After M1 Green)
- **Plan 2 (M2):** `DetailScreen` desktop port + `Library`/`Explore`/`Mixes`, Classic/Landscape + 7 OpenDeck hardware decks + `:sharedUi/player/styles/` Modern styles + `DeckLyricsOverlay`, JavaFX `DesktopPoTokenMinter` + `DesktopSignInDialog`, Local Media scanner, keyboard/mouse polish.
- **Plan 3 (M3):** System Tray, Linux `MprisService` (`dbus-java`), Windows `SmtcBridge`, `mpv af=` Equalizer, `DesktopLikesStore` + `DesktopDownloads` (Download Liked Songs), `openchord-backup-*.json` import/export.
- **Plan 4 (M4):** Discord Rich Presence, WebDAV/SMB sources, Listen Together desktop integration, GitHub Releases updater, and `.github/workflows/release.yml` packaging Windows (`.msi`, `.zip`, `.sha256`) & Linux (`.AppImage`, `.deb`, `.rpm`, `.tar.gz`).
