package com.music.openchord.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.icons.OpenChordLikeIcon
import com.music.bitchord.ui.player.LiveJamReactionBar
import com.music.bitchord.ui.player.PartyUi
import com.music.bitchord.ui.player.PlayerPlatform
import com.music.openchord.desktop.platform.ListenTogetherConnectionState

/**
 * Desktop Sources & Listen Together screen exposing WebDAV & SMB media sources
 * alongside live Listen Together party controls.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopSourcesScreen(
    webdavUrl: String,
    webdavUsername: String,
    webdavPassword: String,
    webdavSongs: List<Song>,
    webdavLoading: Boolean,
    webdavError: String?,
    smbHost: String,
    smbShare: String,
    smbBasePath: String,
    smbUsername: String,
    smbPassword: String,
    smbSongs: List<Song>,
    smbLoading: Boolean,
    smbError: String?,
    party: PartyUi,
    partyConnectionState: ListenTogetherConnectionState,
    partyServerUrl: String,
    partyLastError: String?,
    partyClockSynced: Boolean,
    partyRoundTripMs: Long,
    currentSong: Song?,
    isPlaying: Boolean,
    likedOverrides: Map<String, LikeStatus>,
    onSaveWebDav: (url: String, username: String, password: String) -> Unit,
    onTestWebDav: (url: String, username: String, password: String) -> Unit,
    onRefreshWebDav: () -> Unit,
    onSaveSmb: (host: String, share: String, basePath: String, username: String, password: String) -> Unit,
    onTestSmb: (host: String, share: String, basePath: String, username: String, password: String) -> Unit,
    onRefreshSmb: () -> Unit,
    onSavePartyServerUrl: (String) -> Unit,
    onCreateParty: (String) -> Unit,
    onJoinParty: (code: String, displayName: String) -> Unit,
    onLeaveParty: () -> Unit,
    onPlayAll: (List<Song>) -> Unit,
    onShuffleAll: (List<Song>) -> Unit,
    onPlayAt: (List<Song>, Int) -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onToggleLike: (Song) -> Unit,
    onTextInputFocusChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var davUrlInput by remember(webdavUrl) { mutableStateOf(webdavUrl) }
    var davUserInput by remember(webdavUsername) { mutableStateOf(webdavUsername) }
    var davPassInput by remember(webdavPassword) { mutableStateOf(webdavPassword) }

    var smbHostInput by remember(smbHost) { mutableStateOf(smbHost) }
    var smbShareInput by remember(smbShare) { mutableStateOf(smbShare) }
    var smbBaseInput by remember(smbBasePath) { mutableStateOf(smbBasePath) }
    var smbUserInput by remember(smbUsername) { mutableStateOf(smbUsername) }
    var smbPassInput by remember(smbPassword) { mutableStateOf(smbPassword) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = PAGE_GUTTER, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth().widthIn(max = 1040.dp)) {
            Text(
                text = "Network Sources & Listen Together",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "Stream music from WebDAV or SMB shares and listen in sync with friends",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // ── Listen Together Party Card ──────────────────────────────────────
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth().widthIn(max = 1040.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.Groups, contentDescription = null, modifier = Modifier.size(20.dp))
                    Text(
                        text = "Listen Together",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                DesktopListenTogetherSection(
                    party = party,
                    connectionState = partyConnectionState,
                    serverUrl = partyServerUrl,
                    lastError = partyLastError,
                    clockSynced = partyClockSynced,
                    roundTripMs = partyRoundTripMs,
                    onSaveServerUrl = onSavePartyServerUrl,
                    onCreateRoom = onCreateParty,
                    onJoinRoom = onJoinParty,
                    onLeaveRoom = onLeaveParty,
                    onTextInputFocusChanged = onTextInputFocusChanged,
                )
            }
        }

        // ── WebDAV Source Card ──────────────────────────────────────────────
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth().widthIn(max = 1040.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.Cloud, contentDescription = null, modifier = Modifier.size(20.dp))
                        Text(
                            text = "WebDAV Server (${webdavSongs.size} tracks)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (webdavLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    }
                }

                OutlinedTextField(
                    value = davUrlInput,
                    onValueChange = { davUrlInput = it },
                    singleLine = true,
                    label = { Text("WebDAV URL") },
                    placeholder = { Text("https://nas.example.com/dav/Music") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { onTextInputFocusChanged(it.hasFocus) },
                )

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val stackCreds = maxWidth < 520.dp
                    val userField: @Composable (Modifier) -> Unit = { fieldMod ->
                        OutlinedTextField(
                            value = davUserInput,
                            onValueChange = { davUserInput = it },
                            singleLine = true,
                            label = { Text("Username") },
                            modifier = fieldMod.onFocusChanged { onTextInputFocusChanged(it.hasFocus) },
                        )
                    }
                    val passField: @Composable (Modifier) -> Unit = { fieldMod ->
                        OutlinedTextField(
                            value = davPassInput,
                            onValueChange = { davPassInput = it },
                            singleLine = true,
                            label = { Text("Password") },
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = fieldMod.onFocusChanged { onTextInputFocusChanged(it.hasFocus) },
                        )
                    }
                    if (stackCreds) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            userField(Modifier.fillMaxWidth())
                            passField(Modifier.fillMaxWidth())
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            userField(Modifier.weight(1f))
                            passField(Modifier.weight(1f))
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            onSaveWebDav(davUrlInput, davUserInput, davPassInput)
                            onRefreshWebDav()
                        },
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save & Scan")
                    }
                    OutlinedButton(
                        onClick = { onTestWebDav(davUrlInput, davUserInput, davPassInput) },
                    ) {
                        Text("Test Connection")
                    }
                    OutlinedButton(onClick = onRefreshWebDav, enabled = !webdavLoading) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Reload")
                    }
                    if (webdavSongs.isNotEmpty()) {
                        OutlinedButton(onClick = { onPlayAll(webdavSongs) }) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Play All")
                        }
                        OutlinedButton(onClick = { onShuffleAll(webdavSongs) }) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Shuffle")
                        }
                    }
                }

                if (!webdavError.isNullOrBlank()) {
                    Text(
                        text = webdavError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                if (webdavSongs.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    SourceTrackList(
                        songs = webdavSongs,
                        currentSong = currentSong,
                        isPlaying = isPlaying,
                        likedOverrides = likedOverrides,
                        onPlayAt = onPlayAt,
                        onPlayNext = onPlayNext,
                        onAddToQueue = onAddToQueue,
                        onToggleLike = onToggleLike,
                    )
                }
            }
        }

        // ── SMB / Windows Share Card ────────────────────────────────────────
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth().widthIn(max = 1040.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.Storage, contentDescription = null, modifier = Modifier.size(20.dp))
                        Text(
                            text = "SMB / Windows Share (${smbSongs.size} tracks)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (smbLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    }
                }

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val stackTargets = maxWidth < 620.dp
                    val hostField: @Composable (Modifier) -> Unit = { fieldMod ->
                        OutlinedTextField(
                            value = smbHostInput,
                            onValueChange = { smbHostInput = it },
                            singleLine = true,
                            label = { Text("Host") },
                            placeholder = { Text("nas.local") },
                            modifier = fieldMod.onFocusChanged { onTextInputFocusChanged(it.hasFocus) },
                        )
                    }
                    val shareField: @Composable (Modifier) -> Unit = { fieldMod ->
                        OutlinedTextField(
                            value = smbShareInput,
                            onValueChange = { smbShareInput = it },
                            singleLine = true,
                            label = { Text("Share") },
                            placeholder = { Text("music") },
                            modifier = fieldMod.onFocusChanged { onTextInputFocusChanged(it.hasFocus) },
                        )
                    }
                    val baseField: @Composable (Modifier) -> Unit = { fieldMod ->
                        OutlinedTextField(
                            value = smbBaseInput,
                            onValueChange = { smbBaseInput = it },
                            singleLine = true,
                            label = { Text("Subfolder (optional)") },
                            modifier = fieldMod.onFocusChanged { onTextInputFocusChanged(it.hasFocus) },
                        )
                    }
                    if (stackTargets) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                hostField(Modifier.weight(1f))
                                shareField(Modifier.weight(1f))
                            }
                            baseField(Modifier.fillMaxWidth())
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            hostField(Modifier.weight(1f))
                            shareField(Modifier.weight(1f))
                            baseField(Modifier.weight(1f))
                        }
                    }
                }

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val stackCreds = maxWidth < 520.dp
                    val userField: @Composable (Modifier) -> Unit = { fieldMod ->
                        OutlinedTextField(
                            value = smbUserInput,
                            onValueChange = { smbUserInput = it },
                            singleLine = true,
                            label = { Text("Username (blank for guest)") },
                            modifier = fieldMod.onFocusChanged { onTextInputFocusChanged(it.hasFocus) },
                        )
                    }
                    val passField: @Composable (Modifier) -> Unit = { fieldMod ->
                        OutlinedTextField(
                            value = smbPassInput,
                            onValueChange = { smbPassInput = it },
                            singleLine = true,
                            label = { Text("Password") },
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = fieldMod.onFocusChanged { onTextInputFocusChanged(it.hasFocus) },
                        )
                    }
                    if (stackCreds) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            userField(Modifier.fillMaxWidth())
                            passField(Modifier.fillMaxWidth())
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            userField(Modifier.weight(1f))
                            passField(Modifier.weight(1f))
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            onSaveSmb(smbHostInput, smbShareInput, smbBaseInput, smbUserInput, smbPassInput)
                            onRefreshSmb()
                        },
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save & Scan")
                    }
                    OutlinedButton(
                        onClick = { onTestSmb(smbHostInput, smbShareInput, smbBaseInput, smbUserInput, smbPassInput) },
                    ) {
                        Text("Test Connection")
                    }
                    OutlinedButton(onClick = onRefreshSmb, enabled = !smbLoading) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Reload")
                    }
                    if (smbSongs.isNotEmpty()) {
                        OutlinedButton(onClick = { onPlayAll(smbSongs) }) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Play All")
                        }
                        OutlinedButton(onClick = { onShuffleAll(smbSongs) }) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Shuffle")
                        }
                    }
                }

                if (!smbError.isNullOrBlank()) {
                    Text(
                        text = smbError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                if (smbSongs.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    SourceTrackList(
                        songs = smbSongs,
                        currentSong = currentSong,
                        isPlaying = isPlaying,
                        likedOverrides = likedOverrides,
                        onPlayAt = onPlayAt,
                        onPlayNext = onPlayNext,
                        onAddToQueue = onAddToQueue,
                        onToggleLike = onToggleLike,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/**
 * Listen Together party management UI: server URL editor, room creation/join,
 * live status, clock sync telemetry, member list, and leave action.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopListenTogetherSection(
    party: PartyUi,
    connectionState: ListenTogetherConnectionState,
    serverUrl: String,
    lastError: String?,
    clockSynced: Boolean,
    roundTripMs: Long,
    onSaveServerUrl: (String) -> Unit,
    onCreateRoom: (displayName: String) -> Unit,
    onJoinRoom: (code: String, displayName: String) -> Unit,
    onLeaveRoom: () -> Unit,
    onTextInputFocusChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var serverInput by remember(serverUrl) { mutableStateOf(serverUrl) }
    var displayNameInput by remember { mutableStateOf(System.getProperty("user.name").orEmpty()) }
    var joinCodeInput by remember { mutableStateOf("") }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            if (maxWidth < 460.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = serverInput,
                        onValueChange = { serverInput = it },
                        singleLine = true,
                        label = { Text("Party Server URL") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { onTextInputFocusChanged(it.hasFocus) },
                    )
                    OutlinedButton(onClick = { onSaveServerUrl(serverInput) }) {
                        Text("Save URL")
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = serverInput,
                        onValueChange = { serverInput = it },
                        singleLine = true,
                        label = { Text("Party Server URL") },
                        modifier = Modifier
                            .weight(1f)
                            .onFocusChanged { onTextInputFocusChanged(it.hasFocus) },
                    )
                    OutlinedButton(onClick = { onSaveServerUrl(serverInput) }) {
                        Text("Save URL")
                    }
                }
            }
        }

        if (!party.inParty) {
            OutlinedTextField(
                value = displayNameInput,
                onValueChange = { displayNameInput = it },
                singleLine = true,
                label = { Text("Display Name") },
                placeholder = { Text("Desktop Listener") },
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { onTextInputFocusChanged(it.hasFocus) },
            )
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isCompact = maxWidth < 460.dp
                if (isCompact) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onCreateRoom(displayNameInput) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Create Room")
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = joinCodeInput,
                                onValueChange = { joinCodeInput = it.uppercase().filter { ch -> ch.isLetterOrDigit() }.take(6) },
                                singleLine = true,
                                label = { Text("6-char Room Code") },
                                modifier = Modifier
                                    .weight(1f)
                                    .onFocusChanged { onTextInputFocusChanged(it.hasFocus) },
                            )
                            OutlinedButton(
                                onClick = { onJoinRoom(joinCodeInput, displayNameInput) },
                                enabled = joinCodeInput.length == 6,
                            ) {
                                Text("Join")
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(onClick = { onCreateRoom(displayNameInput) }) {
                            Text("Create Room")
                        }
                        OutlinedTextField(
                            value = joinCodeInput,
                            onValueChange = { joinCodeInput = it.uppercase().filter { ch -> ch.isLetterOrDigit() }.take(6) },
                            singleLine = true,
                            label = { Text("6-char Room Code") },
                            modifier = Modifier
                                .weight(1f)
                                .onFocusChanged { onTextInputFocusChanged(it.hasFocus) },
                        )
                        OutlinedButton(
                            onClick = { onJoinRoom(joinCodeInput, displayNameInput) },
                            enabled = joinCodeInput.length == 6,
                        ) {
                            Text("Join")
                        }
                    }
                }
            }
        } else {
            val statusLabel = when (connectionState) {
                ListenTogetherConnectionState.LIVE -> if (clockSynced) "Live · ${roundTripMs} ms" else "Live"
                ListenTogetherConnectionState.CONNECTING -> "Connecting…"
                ListenTogetherConnectionState.OFFLINE -> "Offline"
            }
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Room ${party.code.orEmpty()}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "$statusLabel · ${party.members.size} member(s)" +
                            if (party.controlsLocked) " · Host-only controls" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(onClick = onLeaveRoom) {
                    Text("Leave Room", color = MaterialTheme.colorScheme.error)
                }
            }

            if (party.members.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    party.members.forEach { member ->
                        val isYou = member.memberId == party.you?.memberId
                        val tag = buildString {
                            append(member.displayName.ifBlank { "Listener" })
                            if (member.isHost) append(" (Host)")
                            if (isYou) append(" · You")
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }

            LiveJamReactionBar(
                onReact = PlayerPlatform.host::sendPartyReaction,
            )
        }

        if (!lastError.isNullOrBlank()) {
            Text(
                text = lastError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
fun DesktopListenTogetherDialog(
    party: PartyUi,
    connectionState: ListenTogetherConnectionState,
    serverUrl: String,
    lastError: String?,
    clockSynced: Boolean,
    roundTripMs: Long,
    onSaveServerUrl: (String) -> Unit,
    onCreateRoom: (String) -> Unit,
    onJoinRoom: (code: String, displayName: String) -> Unit,
    onLeaveRoom: () -> Unit,
    onTextInputFocusChanged: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = {
            onTextInputFocusChanged(false)
            onDismiss()
        },
        title = { Text("Listen Together") },
        text = {
            DesktopListenTogetherSection(
                party = party,
                connectionState = connectionState,
                serverUrl = serverUrl,
                lastError = lastError,
                clockSynced = clockSynced,
                roundTripMs = roundTripMs,
                onSaveServerUrl = onSaveServerUrl,
                onCreateRoom = onCreateRoom,
                onJoinRoom = onJoinRoom,
                onLeaveRoom = onLeaveRoom,
                onTextInputFocusChanged = onTextInputFocusChanged,
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onTextInputFocusChanged(false)
                    onDismiss()
                },
            ) {
                Text("Close")
            }
        },
    )
}

@Composable
private fun SourceTrackList(
    songs: List<Song>,
    currentSong: Song?,
    isPlaying: Boolean,
    likedOverrides: Map<String, LikeStatus>,
    onPlayAt: (List<Song>, Int) -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onToggleLike: (Song) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        songs.forEachIndexed { index, song ->
            val isCurrent = currentSong?.videoId == song.videoId
            val isLiked = likedOverrides[song.videoId] == LikeStatus.LIKE
            var menuExpanded by remember { mutableStateOf(false) }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (isCurrent) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                        else MaterialTheme.colorScheme.surface,
                    )
                    .clickable { onPlayAt(songs, index) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = if (isCurrent && isPlaying) Icons.Rounded.PlayArrow else BitChordIcons.MusicNote,
                    contentDescription = null,
                    tint = if (isCurrent) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isCurrent) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitle = listOfNotNull(
                        song.artist.takeIf { it.isNotBlank() },
                        song.albumName?.takeIf { it.isNotBlank() },
                    ).joinToString(" · ")
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = { onToggleLike(song) }, modifier = Modifier.size(30.dp)) {
                    OpenChordLikeIcon(
                        isLiked = isLiked,
                        contentDescription = if (isLiked) "Unlike" else "Like",
                        tint = if (isLiked) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Track options",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text("Play") },
                            leadingIcon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onPlayAt(songs, index)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Play Next") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onPlayNext(song)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Add to Queue") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onAddToQueue(song)
                            },
                        )
                    }
                }
            }
        }
    }
}
