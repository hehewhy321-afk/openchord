package com.music.bitchord.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.music.bitchord.data.sources.AndroidBuiltInClients
import com.music.bitchord.data.sources.SourceConfig
import com.music.bitchord.data.sources.SourceKind
import com.music.bitchord.data.sources.SourceRegistry
import com.music.bitchord.data.sources.builtin.AppleMusicClient
import com.music.bitchord.data.sources.builtin.BuiltInResolveResult
import com.music.bitchord.data.sources.builtin.BuiltInStream
import com.music.bitchord.data.sources.builtin.BuiltInTrackQuery
import com.music.bitchord.data.sources.builtin.JioSaavnClient
import com.music.bitchord.data.sources.builtin.ModuleAccountState
import com.music.bitchord.data.sources.builtin.ModuleCatalogClient
import com.music.bitchord.data.sources.builtin.ModuleChoiceSpec
import com.music.bitchord.data.sources.builtin.ModuleDiagnosticStep
import com.music.bitchord.data.sources.builtin.ModuleServerProblem
import com.music.bitchord.ui.components.IosSwitch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val StatusGreen = Color(0xFF34C759)
private val StatusAmber = Color(0xFFFF9F0A)
private val StatusMuted = Color(0xFF8E8E93)

/**
 * Mochy-style colored squircle icon for each source kind.
 */
@Composable
internal fun ModuleBadgeIcon(
    kind: SourceKind,
    size: Dp = 36.dp,
    dimmed: Boolean = false,
) {
    val (bg, fg, icon) = moduleBrandStyle(kind)
    val alpha = if (dimmed) 0.42f else 1f
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(bg.copy(alpha = if (dimmed) 0.35f else 1f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg.copy(alpha = alpha),
            modifier = Modifier.size(size * 0.54f),
        )
    }
}

private fun moduleBrandStyle(kind: SourceKind): Triple<Color, Color, ImageVector> = when (kind) {
    SourceKind.MONOCHROME -> Triple(Color(0xFF1E2430), Color(0xFFF4F7FF), Icons.Rounded.GraphicEq)
    SourceKind.APPLE_MUSIC -> Triple(Color(0xFFFA243C), Color.White, Icons.Rounded.MusicNote)
    SourceKind.JIOSAAVN -> Triple(Color(0xFF199D8E), Color.White, Icons.Rounded.GraphicEq)
    SourceKind.YOUTUBE -> Triple(Color(0xFFE52D27), Color.White, Icons.Rounded.PlayCircle)
    SourceKind.ADDON, SourceKind.CUSTOM_MODULE, SourceKind.MODULE ->
        Triple(Color(0xFF5856D6), Color.White, Icons.Rounded.Extension)
}

@Composable
internal fun ModuleStatusDot(
    active: Boolean,
    needsAttention: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val targetColor = when {
        !active -> StatusMuted.copy(alpha = 0.45f)
        needsAttention -> StatusAmber
        else -> StatusGreen
    }
    val color by animateColorAsState(
        targetValue = targetColor,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "module_dot_color",
    )
    val scale by animateFloatAsState(
        targetValue = if (active) 1f else 0.78f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "module_dot_scale",
    )
    Box(
        modifier = modifier
            .size(8.dp)
            .scale(scale)
            .clip(CircleShape)
            .background(color),
    )
}

internal fun moduleStatusSummary(config: SourceConfig): Pair<String, Boolean> {
    if (!config.enabled) return "Off" to false
    return when (config.kind) {
        SourceKind.MONOCHROME -> {
            val count = AndroidBuiltInClients.monochrome.servers.size
            val state = AndroidBuiltInClients.monochrome.accountState()
            if (state is ModuleAccountState.Expired) {
                state.reason to true
            } else {
                "FLAC · $count server${if (count == 1) "" else "s"}" to false
            }
        }
        SourceKind.APPLE_MUSIC -> {
            when (val state = AndroidBuiltInClients.appleMusic.accountState()) {
                is ModuleAccountState.SignedIn -> {
                    val q = if (config.pickedQuality == AppleMusicClient.OPTION_HE_64) "HE-AAC 64" else "AAC 256"
                    val r = config.pickedRegion?.takeIf { it != AppleMusicClient.REGION_AUTO }?.uppercase()
                    val regionPart = if (r != null) " · $r" else ""
                    "${state.label} · $q$regionPart" to false
                }
                is ModuleAccountState.Expired -> "${state.reason} — sign in again" to true
                ModuleAccountState.SignedOut -> "Sign in required" to true
            }
        }
        SourceKind.JIOSAAVN -> {
            val kbps = config.pickedQuality ?: JioSaavnClient.OPTION_320
            "AAC $kbps kbps" to false
        }
        SourceKind.YOUTUBE -> "Built-in fallback · Opus" to false
        SourceKind.ADDON, SourceKind.CUSTOM_MODULE, SourceKind.MODULE -> {
            val label = if (config.kind == SourceKind.CUSTOM_MODULE) "JS module" else "Addon"
            val host = config.baseUrl
                .removePrefix("https://")
                .removePrefix("http://")
                .substringBefore("/")
                .ifBlank { "Configured" }
            "$label · $host" to false
        }
    }
}

/**
 * Mochy-style Module Detail Bottom Sheet: brand header, enable toggle, per-module
 * options (Monochrome servers, Apple Music WebView sign-in + quality + region,
 * JioSaavn 320/160/96 quality), and interactive live Health Check (`ModuleTest`).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ModuleDetailSheet(
    config: SourceConfig,
    onDismiss: () -> Unit,
    onEditExternal: (SourceConfig) -> Unit,
    onConfirmJioSaavn: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var showAppleSignIn by remember { mutableStateOf(false) }
    var appleRefreshTick by remember { mutableStateOf(0) }
    var serverRefreshTick by remember { mutableStateOf(0) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        val scroll = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(scroll)
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Hero Header Card
            val (accentBg, _, _) = moduleBrandStyle(config.kind)
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, accentBg.copy(alpha = 0.25f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(accentBg.copy(alpha = 0.14f), Color.Transparent),
                            ),
                        )
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    ModuleBadgeIcon(kind = config.kind, size = 46.dp, dimmed = !config.enabled)
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = config.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val (_, warn) = remember(config, appleRefreshTick, serverRefreshTick) {
                                moduleStatusSummary(config)
                            }
                            ModuleStatusDot(active = config.enabled, needsAttention = warn)
                        }
                        Text(
                            text = config.kind.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (config.kind != SourceKind.YOUTUBE) {
                        IosSwitch(
                            checked = config.enabled,
                            onCheckedChange = { enabled ->
                                if (config.kind == SourceKind.JIOSAAVN && enabled && !config.enabled) {
                                    onConfirmJioSaavn()
                                } else {
                                    SourceRegistry.setEnabled(config.id, enabled)
                                }
                            },
                        )
                    }
                }
            }

            // Feature chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                config.kind.labels.forEach { badge ->
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }

            // Per-module controls
            when (config.kind) {
                SourceKind.MONOCHROME -> {
                    MonochromeServersCard(
                        refreshTick = serverRefreshTick,
                        onServersChanged = { serverRefreshTick++ },
                    )
                }
                SourceKind.APPLE_MUSIC -> {
                    AppleMusicAccountCard(
                        refreshTick = appleRefreshTick,
                        onOpenWebSignIn = { showAppleSignIn = true },
                        onAccountUpdated = { appleRefreshTick++ },
                    )
                    AndroidBuiltInClients.appleMusic.choices.forEach { spec ->
                        val selected = if (spec.id == AppleMusicClient.CHOICE_QUALITY) {
                            config.pickedQuality ?: AppleMusicClient.OPTION_AAC_256
                        } else {
                            config.pickedRegion ?: AppleMusicClient.REGION_AUTO
                        }
                        ModuleChoiceCard(
                            spec = spec,
                            selectedOptionId = selected,
                            onSelect = { optionId ->
                                if (spec.id == AppleMusicClient.CHOICE_QUALITY) {
                                    SourceRegistry.setPickedQuality(config.id, optionId)
                                } else {
                                    SourceRegistry.setPickedRegion(config.id, optionId)
                                }
                            },
                        )
                    }
                }
                SourceKind.JIOSAAVN -> {
                    AndroidBuiltInClients.jioSaavn.choices.forEach { spec ->
                        ModuleChoiceCard(
                            spec = spec,
                            selectedOptionId = config.pickedQuality ?: JioSaavnClient.OPTION_320,
                            onSelect = { optionId ->
                                SourceRegistry.setPickedQuality(config.id, optionId)
                            },
                        )
                    }
                }
                SourceKind.ADDON, SourceKind.CUSTOM_MODULE, SourceKind.MODULE -> {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Endpoint",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = config.baseUrl.ifBlank { "No URL set" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        onDismiss()
                                        onEditExternal(config)
                                    },
                                ) {
                                    Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Edit URL / Delete")
                                }
                            }
                        }
                    }
                }
                SourceKind.YOUTUBE -> Unit
            }

            // Interactive Health Check (ModuleTest)
            ModuleHealthCheckCard(config = config)
        }
    }

    if (showAppleSignIn) {
        AppleMusicSignInDialog(
            onDismiss = { showAppleSignIn = false },
            onCaptured = {
                showAppleSignIn = false
                scope.launch {
                    withContext(Dispatchers.IO) { AndroidBuiltInClients.appleMusic.verifyAccount() }
                    SourceRegistry.setEnabled(config.id, true)
                    appleRefreshTick++
                }
            },
        )
    }
}

@Composable
private fun MonochromeServersCard(
    refreshTick: Int,
    onServersChanged: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val servers = remember(refreshTick) { AndroidBuiltInClients.monochrome.servers }
    var serverInput by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Dns, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    text = "Monochrome Servers",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Text(
                text = "Tried in order. Paste a Monochrome site, streamer, or relay link — APIs are discovered automatically.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            servers.forEachIndexed { idx, entry ->
                if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = entry.name.ifBlank { entry.url },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (entry.builtIn) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                ) {
                                    Text(
                                        text = "Default",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                        Text(
                            text = entry.url,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (!entry.builtIn) {
                        IconButton(
                            onClick = {
                                AndroidBuiltInClients.monochrome.removeServer(entry.url)
                                onServersChanged()
                            },
                        ) {
                            Icon(
                                Icons.Rounded.Delete,
                                contentDescription = "Remove server",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = serverInput,
                onValueChange = {
                    serverInput = it
                    errorMessage = null
                },
                label = { Text("Add server URL") },
                placeholder = { Text("https://tracks.monochrome.st") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            )

            errorMessage?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Button(
                onClick = {
                    val candidate = serverInput.trim()
                    if (candidate.isEmpty() || adding) return@Button
                    adding = true
                    errorMessage = null
                    scope.launch {
                        val problem = withContext(Dispatchers.IO) {
                            AndroidBuiltInClients.monochrome.addServer(candidate)
                        }
                        adding = false
                        if (problem == null) {
                            serverInput = ""
                            onServersChanged()
                        } else {
                            errorMessage = when (problem) {
                                ModuleServerProblem.NOT_A_LINK -> "Enter a valid website address."
                                ModuleServerProblem.UNREACHABLE -> "Couldn't reach that server."
                                ModuleServerProblem.NOT_A_SERVER -> "No Monochrome streamer or relay found there."
                                ModuleServerProblem.ALREADY_ADDED -> "That server is already in your list."
                            }
                        }
                    }
                },
                enabled = serverInput.isNotBlank() && !adding,
                shape = RoundedCornerShape(12.dp),
            ) {
                if (adding) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Checking…")
                } else {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add server")
                }
            }
        }
    }
}

@Composable
private fun AppleMusicAccountCard(
    refreshTick: Int,
    onOpenWebSignIn: () -> Unit,
    onAccountUpdated: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val state = remember(refreshTick) { AndroidBuiltInClients.appleMusic.accountState() }
    var showManual by remember { mutableStateOf(false) }
    var mediaTokenInput by remember { mutableStateOf("") }
    var devTokenInput by remember { mutableStateOf("") }
    var verifying by remember { mutableStateOf(false) }
    var statusNote by remember { mutableStateOf<String?>(null) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ModuleStatusDot(
                    active = state is ModuleAccountState.SignedIn,
                    needsAttention = state is ModuleAccountState.Expired,
                )
                Text(
                    text = when (state) {
                        is ModuleAccountState.SignedIn -> state.label
                        is ModuleAccountState.Expired -> "Session expired · ${state.reason}"
                        ModuleAccountState.SignedOut -> "Not signed in to Apple Music"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onOpenWebSignIn,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFA243C)),
                ) {
                    Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (state is ModuleAccountState.SignedIn) "Re-sign in" else "Sign in with Apple Music")
                }
                if (state !is ModuleAccountState.SignedOut) {
                    OutlinedButton(
                        onClick = {
                            AndroidBuiltInClients.appleMusic.signOut()
                            statusNote = "Signed out"
                            onAccountUpdated()
                        },
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Rounded.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Sign out")
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { showManual = !showManual }) {
                    Text(if (showManual) "Hide manual tokens" else "Paste Media-User-Token")
                }
                if (state !is ModuleAccountState.SignedOut) {
                    TextButton(
                        onClick = {
                            verifying = true
                            scope.launch {
                                val next = withContext(Dispatchers.IO) {
                                    AndroidBuiltInClients.appleMusic.verifyAccount()
                                }
                                verifying = false
                                statusNote = when (next) {
                                    is ModuleAccountState.SignedIn -> "Verified: ${next.label}"
                                    is ModuleAccountState.Expired -> "Expired: ${next.reason}"
                                    ModuleAccountState.SignedOut -> "Signed out"
                                }
                                onAccountUpdated()
                            }
                        },
                        enabled = !verifying,
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (verifying) "Checking…" else "Verify")
                    }
                }
            }

            AnimatedVisibility(
                visible = showManual,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = mediaTokenInput,
                        onValueChange = { mediaTokenInput = it },
                        label = { Text("Media-User-Token") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    )
                    OutlinedTextField(
                        value = devTokenInput,
                        onValueChange = { devTokenInput = it },
                        label = { Text("Developer JWT (optional — auto-fetched if blank)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    )
                    Button(
                        onClick = {
                            if (mediaTokenInput.isBlank()) return@Button
                            verifying = true
                            scope.launch {
                                AndroidBuiltInClients.appleMusic.setManualTokens(
                                    mediaUserToken = mediaTokenInput,
                                    devToken = devTokenInput.ifBlank { null },
                                )
                                val verified = withContext(Dispatchers.IO) {
                                    AndroidBuiltInClients.appleMusic.verifyAccount()
                                }
                                verifying = false
                                statusNote = when (verified) {
                                    is ModuleAccountState.SignedIn -> "Signed in as ${verified.label}"
                                    is ModuleAccountState.Expired -> verified.reason
                                    ModuleAccountState.SignedOut -> "Token rejected"
                                }
                                showManual = false
                                onAccountUpdated()
                            }
                        },
                        enabled = mediaTokenInput.isNotBlank() && !verifying,
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("Save & Verify")
                    }
                }
            }

            statusNote?.let { note ->
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun ModuleChoiceCard(
    spec: ModuleChoiceSpec,
    selectedOptionId: String,
    onSelect: (String) -> Unit,
) {
    var expanded by remember(spec.id) { mutableStateOf(spec.options.size <= 4) }
    val selectedOption = spec.options.firstOrNull { it.id == selectedOptionId } ?: spec.options.firstOrNull()

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = spec.options.size > 4) { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (spec.id == AppleMusicClient.CHOICE_REGION) Icons.Rounded.Language else Icons.Rounded.Tune,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = spec.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (spec.options.size > 4) {
                    Text(
                        text = selectedOption?.label.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    spec.options.forEach { option ->
                        val isSelected = option.id == selectedOptionId
                        val bg by animateColorAsState(
                            targetValue = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            label = "option_bg",
                        )
                        val borderWidth by animateDpAsState(
                            targetValue = if (isSelected) 1.5.dp else 0.5.dp,
                            label = "option_border",
                        )
                        Surface(
                            shape = RoundedCornerShape(13.dp),
                            color = bg,
                            border = BorderStroke(
                                borderWidth,
                                if (isSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelect(option.id)
                                    if (spec.options.size > 4) expanded = false
                                },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = option.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                    if (option.description.isNotBlank()) {
                                        Text(
                                            text = option.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Interactive Health Check (`ModuleTest`) card with live step-by-step progress & stream metadata.
 */
@Composable
private fun ModuleHealthCheckCard(config: SourceConfig) {
    val scope = rememberCoroutineScope()
    var testTitle by remember { mutableStateOf("Blinding Lights") }
    var testArtist by remember { mutableStateOf("The Weeknd") }
    var running by remember { mutableStateOf(false) }
    val steps = remember { mutableStateListOf<ModuleDiagnosticStep>() }
    var resolvedStream by remember { mutableStateOf<BuiltInStream?>(null) }
    var summaryError by remember { mutableStateOf<String?>(null) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    text = "Health Check",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        if (running) return@Button
                        running = true
                        steps.clear()
                        resolvedStream = null
                        summaryError = null
                        scope.launch {
                            val res = SourceRegistry.diagnose(
                                configId = config.id,
                                query = BuiltInTrackQuery(
                                    title = testTitle.ifBlank { "Blinding Lights" },
                                    artists = listOf(testArtist.ifBlank { "The Weeknd" }),
                                ),
                                onStep = { step ->
                                    scope.launch(Dispatchers.Main) {
                                        val idx = steps.indexOfLast { it.name == step.name }
                                        if (idx >= 0) steps[idx] = step else steps.add(step)
                                    }
                                },
                            )
                            running = false
                            when (res) {
                                is BuiltInResolveResult.Found -> resolvedStream = res.stream
                                is BuiltInResolveResult.NotFound -> summaryError = res.reason
                                is BuiltInResolveResult.Unavailable -> summaryError = res.reason
                            }
                        }
                    },
                    enabled = !running,
                    shape = RoundedCornerShape(999.dp),
                ) {
                    if (running) {
                        CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("Testing…")
                    } else {
                        Text("Run Test")
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = testTitle,
                    onValueChange = { testTitle = it },
                    label = { Text("Track") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                )
                OutlinedTextField(
                    value = testArtist,
                    onValueChange = { testArtist = it },
                    label = { Text("Artist") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                )
            }

            if (steps.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    steps.forEach { step ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            when (step.ok) {
                                null -> CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                                true -> Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = "Passed",
                                    tint = StatusGreen,
                                    modifier = Modifier.size(18.dp),
                                )
                                false -> Icon(
                                    Icons.Rounded.Error,
                                    contentDescription = "Failed",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = step.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = step.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            resolvedStream?.let { stream ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StatusGreen.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, StatusGreen.copy(alpha = 0.4f)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Stream ready · ${stream.qualityLabel}",
                            style = MaterialTheme.typography.labelLarge,
                            color = StatusGreen,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "${stream.matched.title} — ${stream.matched.artist}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        val meta = buildList {
                            stream.format.codec?.let { add(it.uppercase()) }
                            stream.format.bitDepth?.let { add("${it}-bit") }
                            stream.format.sampleRateHz?.let { add("${it / 1000.0} kHz") }
                            stream.format.kbps?.let { add("$it kbps") }
                            add(stream.delivery.name)
                        }.joinToString(" · ")
                        if (meta.isNotBlank()) {
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            summaryError?.let { err ->
                if (resolvedStream == null) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * Full-screen Android WebView sign-in dialog for Apple Music mirroring Mochy's
 * header + cookie + page-probe token capture.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun AppleMusicSignInDialog(
    onDismiss: () -> Unit,
    onCaptured: () -> Unit,
) {
    var status by remember { mutableStateOf("Sign in to Apple Music — tokens are captured automatically.") }
    var captured by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Apple Music Sign In",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = status,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                HorizontalDivider()

                var webViewRef by remember { mutableStateOf<WebView?>(null) }

                LaunchedEffect(webViewRef) {
                    val wv = webViewRef ?: return@LaunchedEffect
                    while (!captured) {
                        delay(1_200L)
                        val cookies = CookieManager.getInstance().getCookie("https://music.apple.com")
                        if (AndroidBuiltInClients.appleMusic.onAppleCookies(cookies)) {
                            captured = true
                            onCaptured()
                            break
                        }
                        wv.evaluateJavascript(AppleMusicClient.APPLE_PAGE_PROBE_JS) { raw ->
                            val unquoted = raw?.trim()?.removeSurrounding("\"")
                                ?.replace("\\\"", "\"")
                                ?.replace("\\\\", "\\")
                            if (AndroidBuiltInClients.appleMusic.onApplePageProbe(unquoted)) {
                                captured = true
                                onCaptured()
                            }
                        }
                    }
                }

                AndroidView(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            webViewClient = object : WebViewClient() {
                                override fun shouldInterceptRequest(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): WebResourceResponse? {
                                    val req = request ?: return null
                                    val url = req.url?.toString().orEmpty()
                                    if ("apple.com" in url) {
                                        var ready = false
                                        req.requestHeaders.forEach { (k, v) ->
                                            if (AndroidBuiltInClients.appleMusic.onSignInHeader(k, v, url)) {
                                                ready = true
                                            }
                                        }
                                        if (ready && !captured) {
                                            captured = true
                                            post { onCaptured() }
                                        }
                                    }
                                    return null
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    val cookies = CookieManager.getInstance().getCookie("https://music.apple.com")
                                    if (AndroidBuiltInClients.appleMusic.onAppleCookies(cookies) && !captured) {
                                        captured = true
                                        onCaptured()
                                    }
                                }
                            }
                            loadUrl(AndroidBuiltInClients.appleMusic.signInSpec.startUrl)
                            webViewRef = this
                        }
                    },
                )
            }
        }
    }
}

/**
 * Mochy-style Find / Add Modules bottom sheet:
 * - Paste any Spine JS module index, Web manifest, or Addon URL to inspect & install
 * - Browse live Mochy Module Catalog (`ModuleCatalogClient.fetchCatalog`) with feature badges
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun FindModulesSheet(
    onDismiss: () -> Unit,
    onOpenClassicAddonEditor: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var urlInput by remember { mutableStateOf("") }
    var inspecting by remember { mutableStateOf(false) }
    var inspectError by remember { mutableStateOf<String?>(null) }
    var inspected by remember { mutableStateOf<ModuleCatalogClient.InspectedLink?>(null) }
    var catalog by remember { mutableStateOf(ModuleCatalogClient.builtInCatalogSuggestions) }
    var loadingCatalog by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        val fetched = ModuleCatalogClient.fetchCatalog().getOrNull().orEmpty()
        if (fetched.isNotEmpty()) {
            catalog = fetched
        }
        loadingCatalog = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "Add Source or JS Module",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Paste a Spine JS module index, addon server URL, or pick from the catalog.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = urlInput,
                onValueChange = {
                    urlInput = it
                    inspectError = null
                    inspected = null
                },
                label = { Text("Module or Addon URL") },
                placeholder = { Text("https://example.com/index.json") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        val candidate = urlInput.trim()
                        if (candidate.isEmpty() || inspecting) return@Button
                        inspecting = true
                        inspectError = null
                        inspected = null
                        scope.launch {
                            // First try OpenChord's Addon / Spine identify; fall back to ModuleCatalogClient.inspectUrl
                            val addonOrSpine = withContext(Dispatchers.IO) { SourceRegistry.identify(candidate) }
                            val found = addonOrSpine.getOrNull()
                            if (found != null) {
                                inspecting = false
                                SourceRegistry.add(found)
                                onDismiss()
                                return@launch
                            }
                            val result = ModuleCatalogClient.inspectUrl(candidate)
                            inspecting = false
                            when (result) {
                                is ModuleCatalogClient.InspectedLink.Invalid -> inspectError = result.reason
                                else -> inspected = result
                            }
                        }
                    },
                    enabled = urlInput.isNotBlank() && !inspecting,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    if (inspecting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Inspecting…")
                    } else {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Inspect & Add")
                    }
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenClassicAddonEditor()
                    },
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Manual Addon")
                }
            }

            inspectError?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            inspected?.let { link ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        when (link) {
                            is ModuleCatalogClient.InspectedLink.SpineIndex -> {
                                Text(link.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${link.modules.size} JS module(s): ${link.modules.joinToString { it.name }}",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Button(
                                    onClick = {
                                        SourceRegistry.addCustomModule(link.label, link.indexUrl)
                                        onDismiss()
                                    },
                                ) { Text("Install JS Module") }
                            }
                            is ModuleCatalogClient.InspectedLink.WebManifest -> {
                                Text(link.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                if (link.description.isNotBlank()) {
                                    Text(link.description, style = MaterialTheme.typography.bodySmall)
                                }
                                Button(
                                    onClick = {
                                        SourceRegistry.addCustomModule(link.name, link.baseUrl)
                                        onDismiss()
                                    },
                                ) { Text("Install Module") }
                            }
                            is ModuleCatalogClient.InspectedLink.Invalid -> Unit
                        }
                    }
                }
            }

            HorizontalDivider()

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Module Catalog",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (loadingCatalog) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                }
            }

            catalog.forEach { entry ->
                val alreadyAdded = SourceRegistry.duplicateOf(entry.url) != null
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ModuleBadgeIcon(kind = SourceKind.CUSTOM_MODULE, size = 38.dp)
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = entry.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (entry.description.isNotBlank()) {
                                Text(
                                    text = entry.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (entry.adds.isNotEmpty()) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    entry.adds.forEach { feat ->
                                        Text(
                                            text = feat.name.lowercase().replace('_', ' '),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                        }
                        if (alreadyAdded) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = "Installed",
                                tint = StatusGreen,
                            )
                        } else {
                            OutlinedButton(
                                onClick = {
                                    SourceRegistry.addCustomModule(entry.name, entry.url)
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(999.dp),
                            ) {
                                Text("Add")
                            }
                        }
                    }
                }
            }
        }
    }
}
