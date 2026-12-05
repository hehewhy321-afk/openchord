# OpenChord Desktop Milestone 4 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Deliver extended Desktop feature parity (Discord Rich Presence, WebDAV & SMB sources/streaming, Listen Together party sync, GitHub Releases update checker) and full cross-platform distribution packaging + unified GitHub Actions CI/CD release pipeline (`.msi` + `.zip` on Windows; `.AppImage`, `.deb`, `.rpm`, `.tar.gz` across all Linux distros).

**Architecture:** Implement Discord binary socket IPC (`discord-ipc-0..9`), WebDAV PROPFIND + SMB (`smbj` 0.15.0 + local HTTP byte-range `SmbStreamProxy`), Listen Together WebSocket sync, and GitHub Releases updater under `:desktop`, add OS packaging descriptors/scripts/icons (`desktop/packaging/linux` + `desktop/packaging/windows`) wired into `openchord/.github/workflows/release.yml`, and integrate all extended services cleanly into `DesktopViewModel`, `DesktopPlayerHost`, `DesktopSettingsScreen`, and `DesktopShell` with zero edits to `:app`.

**Tech Stack:** Kotlin 2.3.20, Compose Multiplatform, OkHttp, Ktor Client WebSockets (`io.ktor:ktor-client-websockets` already in `:shared`), `com.hierynomus:smbj:0.15.0`, JUnit 4, AppImageTool, nFPM (`.deb`/`.rpm`), WiX/`jpackage`.

**Spec:** [docs/superpowers/specs/2026-12-04-desktop-monorepo-design.md](../specs/2026-12-04-desktop-monorepo-design.md)

---

## Global Constraints

- **Zero Impact on `:app`:** Do NOT edit any file under `app/`, `tv/`, or `wearos/`.
- **`CMP_DESKTOP` Consistency:** Keep `CMP_DESKTOP` (`1.10.3` Windows / `1.12.0` Linux) unchanged in `desktop/build.gradle.kts`.
- **License & Binary Hygiene:** Windows bundles pinned GPLv3 `mpv` archive verified by SHA-256; Linux `.AppImage` & `.tar.gz` bundle static `mpv` (verified by SHA-256) without host glibc/Mesa `.so` scraping; `.deb`/`.rpm` declare system `mpv`.
- **Headless/Offline Safety:** Discord IPC, WebDAV/SMB probes, Listen Together WebSocket, and GitHub release checks fail softly without crashing startup or tests when offline or headless.

## Review Focus

1. **Discord IPC binary framing & disconnected safety:** `DiscordRpcClient` encodes `[op: Int32LE, len: Int32LE, utf8Json]` verbatim and safely degrades when no Discord socket/pipe is open.
2. **WebDAV cleartext/auth & SMB path proxy safety:** `SmbStreamProxy` binds strictly to `127.0.0.1`, generates random per-session path tokens, rejects traversal/unknown tokens with HTTP 403/404, and streams `Range` bytes cleanly to `mpv`.
3. **Semver comparison in `DesktopUpdater`:** Correctly marks `1.11.0 > 1.10.4` and `1.11.0 > 1.11.0-beta1` while selecting OS/package-appropriate assets.
4. **Linux `AppImage` & `.deb`/`.rpm` + Windows CI safety:** `release.yml` validates YAML, uses pinned checksummed `mpv` binaries, preserves Android Phone/Wear/TV jobs intact, and gathers all release files into `SHA256SUMS.txt`.

---

### Task 1: Extended Services (`DiscordRpcClient`, `DesktopWebDavAndSmb`, `DesktopListenTogether`, `DesktopUpdater`)

**Files:**
- Modify: `openchord/desktop/build.gradle.kts` (add `com.hierynomus:smbj:0.15.0`)
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/os/DiscordRpcClient.kt`
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/media/DesktopWebDavAndSmb.kt`
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/platform/DesktopListenTogether.kt`
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/platform/DesktopUpdater.kt`
- Test: `openchord/desktop/src/test/kotlin/com/music/openchord/desktop/DesktopM4FeaturesTest.kt`

**Interfaces:**
- Produces:
  - `class DiscordRpcClient(clientId: String = DiscordApplication.ID, ...)`: `updatePresence(song: Song?, isPlaying: Boolean, positionMs: Long, durationMs: Long)`, `clearPresence()`, `close()`, `encodeFrame(op: Int, json: String): ByteArray`
  - `object DesktopWebDavClient { suspend fun testConnection(...); suspend fun listAudioTracks(url: String, username: String, password: String): Result<List<Song>>; fun basicAuthHeader(username: String, password: String): String }`
  - `class SmbStreamProxy(...)` (`start()`, `registerTarget(...)`, `stop()`, loopback `127.0.0.1` HTTP range serving) + `object DesktopSmbClient { suspend fun testConnection(...); suspend fun listAudioTracks(...) }`
  - `class DesktopListenTogetherClient(...)`: `party: StateFlow<PartyUi>`, `roomCode: StateFlow<String?>`, `serverUrl: StateFlow<String>`, `suspend fun createRoom(...)`, `suspend fun joinRoom(...)`, `suspend fun leaveRoom()`, `suspend fun syncTrack(...)`, `close()`
  - `object DesktopUpdater { fun isNewer(latest: String, current: String): Boolean; suspend fun checkLatest(currentVersion: String = ..., osName: String = ...): DesktopUpdateInfo? }`

- [ ] **Step 1:** Write `DesktopM4FeaturesTest.kt` (Discord IPC frame encoding & missing pipe safety, WebDAV PROPFIND XML parsing + Basic auth headers, SMB loopback proxy token/404 test, Updater semver + OS asset selection, Listen Together state transitions). Verify Red failure.
- [ ] **Step 2:** Implement `DiscordRpcClient.kt`, `DesktopWebDavAndSmb.kt`, `DesktopListenTogether.kt`, `DesktopUpdater.kt`, and add `smbj:0.15.0` to `desktop/build.gradle.kts`.
- [ ] **Step 3:** Run `.\gradlew.bat :desktop:test --no-daemon`, verify green, commit.

---

### Task 2: Windows & Cross-Distro Linux Packaging Assets + Unified `release.yml` CI/CD

**Files:**
- Create: `openchord/desktop/packaging/linux/openchord.desktop`
- Create: `openchord/desktop/packaging/linux/AppRun`
- Create: `openchord/desktop/packaging/linux/nfpm.yaml`
- Create: `openchord/desktop/packaging/linux/build-linux-packages.sh`
- Create: `openchord/desktop/packaging/windows/stage-mpv.ps1`
- Create: `openchord/desktop/packaging/linux/openchord.png` (generated from `openchord/Logo.png`)
- Create: `openchord/desktop/packaging/windows/openchord.ico` (generated from `openchord/Logo.png`)
- Modify: `openchord/.github/workflows/release.yml` (add `build-desktop-windows`, `build-desktop-linux`, and attach desktop installers + `SHA256SUMS.txt` in `publish`)
- Test: `openchord/desktop/src/test/kotlin/com/music/openchord/desktop/DesktopPackagingMetadataTest.kt`

- [ ] **Step 1:** Generate crisp `openchord.png` and `openchord.ico` from `openchord/Logo.png` cleanly.
- [ ] **Step 2:** Write `DesktopPackagingMetadataTest.kt` asserting existence/validity of `.desktop`, `AppRun`, `nfpm.yaml`, shell/PowerShell packaging scripts, icons, and `release.yml` job structure. Verify Red failure.
- [ ] **Step 3:** Implement Linux packaging metadata/scripts, Windows `mpv` SHA-256 staging script, and update `openchord/.github/workflows/release.yml` cleanly (without breaking Phone/Wear/TV Android jobs), validating YAML cleanly via Python `yaml.safe_load`.
- [ ] **Step 4:** Run `.\gradlew.bat :desktop:test --no-daemon`, verify green, commit.

---

### Task 3: Full Parity Integration & Monorepo Verification

**Files:**
- Modify: `openchord/desktop/build.gradle.kts` (wire `windows.iconFile` and `linux.iconFile` cleanly)
- Modify: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/audio/MpvProcess.kt` (`MpvBinaryResolver` also searches `compose.application.resources.dir` and AppImage `<appDir>/../usr/bin` for bundled `mpv`)
- Modify: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/platform/DesktopSettings.kt` (add Discord RPC enabled, Listen Together server URL, WebDAV/SMB source credentials cleanly)
- Modify: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/platform/DesktopPlayerHost.kt` (wire live `party` StateFlow)
- Modify: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/DesktopViewModel.kt`
- Modify: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/ui/DesktopSettingsScreen.kt`
- Modify: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/ui/DesktopShell.kt`
- Modify: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/Main.kt`
- Create: `openchord/desktop/src/main/kotlin/com/music/openchord/desktop/ui/DesktopNetworkAndPartyUi.kt` (Sources WebDAV/SMB + Listen Together party panel cleanly)
- Test: `openchord/desktop/src/test/kotlin/com/music/openchord/desktop/DesktopM4WiringTest.kt`

- [ ] **Step 1:** Write `DesktopM4WiringTest.kt` testing `MpvBinaryResolver` AppImage/bundled resource paths, Discord/WebDAV/SMB settings persistence, updater banner surfacing, and Sources/Listen Together actions in `DesktopViewModel`. Confirm Red failure.
- [ ] **Step 2:** Update `MpvProcess.kt`, `desktop/build.gradle.kts`, `DesktopSettings.kt`, `DesktopPlayerHost.kt`, `DesktopViewModel.kt`, `DesktopNetworkAndPartyUi.kt`, `DesktopSettingsScreen.kt`, `DesktopShell.kt`, and `Main.kt`.
- [ ] **Step 3:** Run full monorepo verification on JDK 21:
  `.\gradlew.bat :shared:jvmTest :sharedUi:jvmTest :desktop:test :desktop:assemble :app:testDevDebugUnitTest :tv:testDevDebugUnitTest :app:assembleDevDebug --no-daemon`
  plus verify zero edits under `app/`, `tv/`, `wearos/`, and commit!
