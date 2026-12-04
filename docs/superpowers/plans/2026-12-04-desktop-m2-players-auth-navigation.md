# OpenChord Desktop Milestone 2 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add OpenJFX WebView Google Sign-In & desktop BotGuard `PoTokenMinter`, Local Music scanning, full `Explore`/`Mixes`/`Library`/`Detail` navigation, Lyrics fetching/display, and full `NowPlayingScreen` (Classic, Landscape, 7 OpenDeck hardware skins, 7 `ui/player/styles/` Modern styles, and `DeckLyricsOverlay`) to `:desktop`.

**Architecture:** Add OpenJFX (`21.0.5`, matching `win`/`linux` classifiers per build OS) to `desktop/build.gradle.kts`, implement `DesktopAuthStore` + `JavaFxRuntime` + `DesktopPoTokenMinter` (`PO_TOKEN_HTML`) + `DesktopSignInDialog` (interactive WebView + cookie-paste fallback), implement `LocalAudioScanner` + `DesktopLyricsController` + `DesktopDetailScreen`, and expand `DesktopViewModel`/`DesktopShell`/`Main.kt` to host `:sharedUi`'s `ExploreScreen`, `MixesScreen`, `LibraryScreen`, and `NowPlayingScreen` cleanly without touching `:app`.

**Tech Stack:** Kotlin 2.3.20, Compose Multiplatform, OpenJFX 21.0.5 (`javafx-base`, `javafx-graphics`, `javafx-controls`, `javafx-web`, `javafx-media`, `javafx-swing`), `:shared` (`YtMusicRepository`, `PoTokenGenerator`, `PO_TOKEN_HTML`, `JavaScriptUtil`, `LyricsRepository`), `:sharedUi` (`ExploreScreen`, `MixesScreen`, `LibraryScreen`, `NowPlayingScreen`, `LandscapePlayer`, `OpenDeck`, `ModernPlayerHost`), JUnit 4.

**Spec:** [docs/superpowers/specs/2026-12-04-desktop-monorepo-design.md](../specs/2026-12-04-desktop-monorepo-design.md)

---

## Global Constraints

- **Zero Impact on `:app`:** Do NOT edit any file under `app/`, `tv/`, or `wearos/`.
- **`CMP_DESKTOP` Consistency:** Keep `CMP_DESKTOP` (`1.10.3` Windows / `1.12.0` Linux) unchanged in `desktop/build.gradle.kts`.
- **Headless / Missing-Display Safety:** `JavaFxRuntime` must fail gracefully (mark unavailable, never crash headless CI or unit tests!) when no GUI display or WebKit shared library exists.
- **File Security:** `DesktopAuthStore` writes `auth.json` with POSIX `0600` owner-only permissions on Linux/macOS and user-scoped AppData on Windows.
- **Mouse-Wheel Safety:** All shared feed screens (`HomeScreen`, `ExploreScreen`, `MixesScreen`, `LibraryScreen`) remain wrapped under `LocalPullToRefreshEnabled provides false`.

## Review Focus

1. **Headless CI / missing JavaFX runtime in unit tests:** `DesktopPoTokenMinter` and `JavaFxRuntime` must never hang or throw uncaught toolkit errors when running under `./gradlew :desktop:test` on headless Linux/Windows runners.
2. **Concurrent `PoTokenMinter` requests & renderer crash recovery:** `requestCounter` unique keys prevent continuation collision; `isDead = true` triggers `PoTokenGenerator` recreation cleanly without hanging caller coroutines.
3. **Malformed or partial cookie paste (`DesktopAuthStore`):** Signing in via pasted Cookie header validates presence of `SAPISID` / `__Secure-3PAPISID` cleanly and syncs `Innertube.cookie` + `YtMusicRepository.account()` without corrupting existing multi-account list.
4. **Local Audio folder scan safety:** `LocalAudioScanner` tolerates non-existent directories, unreadable files, non-audio extensions, and duplicate paths deterministically without crashing or stalling UI.
5. **NowPlayingScreen expansion & Escape / Space / Ctrl+K focus routing:** Pressing `Escape` collapses `NowPlayingScreen` (after closing internal lyrics/queue layers via `PlayerBack.dispatch()`), and clicking `Like` works with zero sign-in gating.

---

### Task 1: OpenJFX Dependencies, `DesktopAuthStore`, `JavaFxRuntime`, `DesktopPoTokenMinter`, & `DesktopSignInDialog`

**Files:**
- Modify: `openchord/desktop/build.gradle.kts` (add OS-classified OpenJFX `21.0.5` dependencies: `base`, `graphics`, `controls`, `web`, `media`, `swing`)
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/auth/DesktopAuthStore.kt`
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/auth/JavaFxRuntime.kt`
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/auth/DesktopPoTokenMinter.kt`
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/auth/DesktopSignInDialog.kt`
- Modify: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/platform/DesktopStreamHooks.kt` (pass `PoTokenGenerator` backed by `DesktopPoTokenMinter`)
- Test: `openchord/desktop/src/test/kotlin/com/music/openchord/desktop/auth/DesktopAuthStoreTest.kt`
- Test: `openchord/desktop/src/test/kotlin/com/music/openchord/desktop/auth/DesktopPoTokenUtilsTest.kt`

**Interfaces:**
- Produces:
  - `@Serializable data class DesktopAccountSession(val accountId: String, val name: String, val email: String? = null, val handle: String? = null, val cookie: String, val pageId: String? = null, val dataSyncId: String? = null, val authUser: String? = null)`
  - `class DesktopAuthStore(private val file: Path)` (`sessions: StateFlow<List<DesktopAccountSession>>`, `activeSession: StateFlow<DesktopAccountSession?>`, `signedIn: StateFlow<Boolean>`, `saveAndActivate(session: DesktopAccountSession)`, `switchAccount(accountId: String)`, `signOut()`, `applyToInnertube()`, helper `hasRequiredYoutubeAuthCookies(cookie: String): Boolean`)
  - `object JavaFxRuntime { fun isSupported(): Boolean; suspend fun <T> onFxThread(block: () -> T): T }`
  - `class DesktopPoTokenMinter : PoTokenMinter` driving `PO_TOKEN_HTML`, `createPoTokenMinter`, `obtainPoToken` via `JSObject` window bridge
  - `@Composable fun DesktopSignInDialog(onCookieCaptured: (cookie: String) -> Unit, onDismiss: () -> Unit)` (embeds SwingNode + JavaFX WebView pointing at `https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fmusic.youtube.com` with `java.net.CookieManager` capturing `music.youtube.com` cookies including `SAPISID`, PLUS a clean Cookie-Paste tab/fallback)

- [ ] **Step 1:** Update `openchord/desktop/build.gradle.kts` with OpenJFX `21.0.5` OS-classifier dependencies (`win` on Windows, `linux` on Linux; note `org.openjfx` works cleanly without the JavaFX plugin on Gradle).
- [ ] **Step 2:** Write `DesktopAuthStoreTest.kt` (JSON multi-account persistence, switch/signOut, POSIX 0600 file mode on non-Windows, `hasRequiredYoutubeAuthCookies` rejecting empty/junk strings and accepting `SAPISID=...` / `__Secure-3PAPISID=...`) + `DesktopPoTokenUtilsTest.kt` (cookie-string normalization & PoToken bridge request key correlation / headless guard). Verify tests fail before implementation.
- [ ] **Step 3:** Implement `DesktopAuthStore.kt`, `JavaFxRuntime.kt`, `DesktopPoTokenMinter.kt`, `DesktopSignInDialog.kt`, and update `DesktopStreamHooks.kt` to wire `PoTokenGenerator(createMinter = { DesktopPoTokenMinter.create() }, available = { JavaFxRuntime.isSupported() })`.
- [ ] **Step 4:** Run `:desktop:test --no-daemon`, verify green, commit.

---

### Task 2: `LocalAudioScanner`, `DesktopLyricsController`, & `DesktopAppearanceDialog`

**Files:**
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/media/LocalAudioScanner.kt`
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/media/DesktopLyricsController.kt`
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/ui/DesktopAppearanceDialog.kt`
- Test: `openchord/desktop/src/test/kotlin/com/music/openchord/desktop/media/LocalAudioScannerTest.kt`
- Test: `openchord/desktop/src/test/kotlin/com/music/openchord/desktop/media/DesktopLyricsControllerTest.kt`

**Interfaces:**
- Produces:
  - `object LocalAudioScanner { val SUPPORTED_EXTENSIONS = setOf("mp3", "flac", "opus", "ogg", "m4a", "aac", "wav", "wv", "alac"); fun scanFolders(folders: List<Path>): List<Song> }` (assigns `videoId = file.toUri().toString()`, `localUri = file.toUri().toString()`, `localPath = file.toAbsolutePath().toString()`, infers artist/title cleanly from `"Artist - Title"` filenames with fallback to filename + parent folder album name, deterministic sort, ignores missing/unreadable dirs).
  - `class DesktopLyricsController(fetchFromProviders: suspend (Song) -> LyricsFetchOutcome = ...)` managing `lyrics: StateFlow<List<LyricLine>?>`, `source: StateFlow<LyricsSource?>`, `providerStates: StateFlow<Map<LyricsSource, LyricsProviderState>>`, `unavailable: StateFlow<Boolean>`, `loadForSong(song: Song)`, `selectProvider(source: LyricsSource)`, delegating cleanly to `:shared`'s `LyricsRepository`.
  - `@Composable fun DesktopAppearanceDialog(settings: DesktopSettingsStore, onDismiss: () -> Unit)` allowing switching `PlayerAppearanceLayout` (`CLASSIC`, all 7 OpenDeck hardware skins, all 7 Modern styles), `PlayerTheme`, `DeckColorMode`, and `LyricsMotionStyle`.

- [ ] **Step 1:** Write `LocalAudioScannerTest.kt` (filename parsing `"Artist - Title.flac"`, non-audio file ignored, missing/duplicate folders handled, Review Focus #4) and `DesktopLyricsControllerTest.kt` (cache/provider switching, unavailable handling). Verify fail.
- [ ] **Step 2:** Implement `LocalAudioScanner.kt`, `DesktopLyricsController.kt`, and `DesktopAppearanceDialog.kt` (inspect exact `LyricsRepository` & `LyricsFetchOutcome` signatures in `shared` first).
- [ ] **Step 3:** Run `:desktop:test --no-daemon`, verify green, commit.

---

### Task 3: Full Desktop Navigation (`Explore`, `Mixes`, `Library`, `Local`, `Detail`), Full `NowPlayingScreen` + Appearance Integration

**Files:**
- Modify: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/DesktopViewModel.kt`
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/ui/DesktopDetailScreen.kt`
- Modify: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/ui/DesktopShell.kt`
- Modify: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/ui/DesktopPlayerBar.kt`
- Modify: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/Main.kt`
- Test: `openchord/desktop/src/test/kotlin/com/music/openchord/desktop/DesktopNavigationAndPlayerTest.kt`

**Interfaces:**
- Consumes: `DesktopAuthStore`, `LocalAudioScanner`, `DesktopLyricsController`, `DesktopAppearanceDialog`, `DesktopSignInDialog`, `ExploreScreen`, `MixesScreen`, `LibraryScreen`, `NowPlayingScreen`
- Produces:
  - Expanded `DesktopTab { HOME, EXPLORE, MIXES, LIBRARY, SEARCH, LOCAL }`
  - `data class DesktopDetailPage(val browseId: String, val title: String, val subtitle: String?, val thumbnailUrl: String?, val songs: UiState<List<Song>>, val continuation: String? = null)` + back-stack (`openBrowse`, `popDetail`, `loadMoreDetail`) supporting albums, playlists, mixes, and artists (`YtMusicRepository.browseSongs`, `artistPage`, `moreSongs`).
  - Full-screen expandable `NowPlayingScreen` (toggled by clicking artwork/title in `DesktopPlayerBar` or keyboard shortcut, collapsed on `Escape` / collapse handle), wiring Classic, Landscape, all 7 OpenDeck skins, all 7 Modern styles (`ui/player/styles/`), `DeckLyricsOverlay`, queue editing (`onMoveInQueue`, `onRemoveFromQueue`, `onJumpTo`, `onClearQueue`), and Like toggle (working with zero sign-in gating).
  - Sign-In / Account menu in rail + `Library`/`Mixes` prompts.

- [ ] **Step 1:** Write `DesktopNavigationAndPlayerTest.kt` covering Detail back-stack push/pop, switching tabs (`EXPLORE`/`MIXES`/`LIBRARY`/`LOCAL`), expanding/collapsing `NowPlayingScreen`, queue reordering/removal, and signed-in feed reload. Verify fail.
- [ ] **Step 2:** Update `DesktopViewModel.kt` (wiring Explore, Mixes, Library, Detail stack, Auth state + `YtMusicRepository.account()`, Local folders scan, `DesktopLyricsController`, queue edits, Appearance sheet state).
- [ ] **Step 3:** Create `DesktopDetailScreen.kt`, update `DesktopShell.kt` / `DesktopPlayerBar.kt` / `Main.kt` matching exact `:sharedUi` `ExploreScreen`, `MixesScreen`, `LibraryScreen`, and `NowPlayingScreen` parameter lists cleanly.
- [ ] **Step 4:** Run full verification `.\gradlew.bat :shared:jvmTest :sharedUi:jvmTest :desktop:test :desktop:assemble :app:testDevDebugUnitTest :tv:testDevDebugUnitTest --no-daemon`, verify green, commit.
