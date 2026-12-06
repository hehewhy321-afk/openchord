package com.music.openchord.desktop.ui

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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.music.bitchord.data.sources.builtin.SharedSourceConfig
import com.music.bitchord.data.sources.builtin.SharedSourceKind
import com.music.bitchord.data.sources.builtin.SharedSourceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val DesktopStatusGreen = Color(0xFF34C759)
private val DesktopStatusAmber = Color(0xFFFF9F0A)
private val DesktopStatusMuted = Color(0xFF8E8E93)

/**
 * Mochy-styled **Sources & JS Modules** section inside [DesktopSettingsScreen].
 *
 * Manages unified priority order across Monochrome, Apple Music, JioSaavn,
 * sandboxed QuickJS JVM modules, and YouTube fallback, with per-module setup,
 * catalog/URL module import, and interactive live Health Checks (`ModuleTest`).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DesktopSourcesSection(
    sourceManager: SharedSourceManager,
    onShowMessage: (String) -> Unit,
    onTextInputFocusChanged: (Boolean) -> Unit,
) {
    val configs by sourceManager.configs.collectAsStateWithLifecycle()
    var expandedId by remember { mutableStateOf<String?>(configs.firstOrNull()?.id) }
    var showAddModule by remember { mutableStateOf(false) }
    var stateTick by remember { mutableStateOf(0) }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Header + Priority Order Card
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Extension,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Sources & JS Modules",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Tried top to bottom before falling back to YouTube. Click any source to configure servers, quality, region, or run a Health Check.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(
                        onClick = { showAddModule = !showAddModule },
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (showAddModule) "Close Catalog" else "Add JS Module")
                    }
                }

                // Active pipeline summary pill
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Text(
                        text = remember(configs, stateTick) { sourceManager.activeSourcesLine() },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }

                // Ordered Module Cards
                configs.forEachIndexed { index, config ->
                    val isExpanded = expandedId == config.id
                    DesktopModuleCard(
                        position = index + 1,
                        total = configs.size,
                        config = config,
                        sourceManager = sourceManager,
                        expanded = isExpanded,
                        stateTick = stateTick,
                        onToggleExpand = {
                            expandedId = if (isExpanded) null else config.id
                        },
                        onMoveUp = { sourceManager.moveBy(config.id, -1) },
                        onMoveDown = { sourceManager.moveBy(config.id, +1) },
                        onToggleEnabled = { enabled ->
                            sourceManager.setEnabled(config.id, enabled)
                            stateTick++
                        },
                        onStateChanged = { stateTick++ },
                        onShowMessage = onShowMessage,
                        onTextInputFocusChanged = onTextInputFocusChanged,
                    )
                }
            }
        }

        // Find / Import JS Modules panel
        AnimatedVisibility(
            visible = showAddModule,
            enter = fadeIn() + expandVertically(spring(dampingRatio = Spring.DampingRatioNoBouncy)),
            exit = fadeOut() + shrinkVertically(),
        ) {
            DesktopFindModulesCard(
                sourceManager = sourceManager,
                onInstalled = { name ->
                    onShowMessage("Added module \"$name\"")
                    showAddModule = false
                    stateTick++
                },
                onTextInputFocusChanged = onTextInputFocusChanged,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopModuleCard(
    position: Int,
    total: Int,
    config: SharedSourceConfig,
    sourceManager: SharedSourceManager,
    expanded: Boolean,
    stateTick: Int,
    onToggleExpand: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onStateChanged: () -> Unit,
    onShowMessage: (String) -> Unit,
    onTextInputFocusChanged: (Boolean) -> Unit,
) {
    val (accent, _, _) = desktopModuleBrand(config.kind)
    val accountState = remember(config, stateTick) { sourceManager.accountStateFor(config) }
    val needsAttention = config.enabled && accountState !is ModuleAccountState.SignedIn && config.kind == SharedSourceKind.APPLE_MUSIC
    val borderColor by animateColorAsState(
        targetValue = if (expanded) accent.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "desktop_mod_border",
    )
    val borderWidth by animateDpAsState(
        targetValue = if (expanded) 1.5.dp else 1.dp,
        label = "desktop_mod_bw",
    )

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(borderWidth, borderColor),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Card Header Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                accent.copy(alpha = if (expanded) 0.13f else 0.05f),
                                Color.Transparent,
                            ),
                        ),
                    )
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Priority Rank Badge
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Text(
                        text = "#$position",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                    )
                }

                DesktopModuleBadge(kind = config.kind, size = 36.dp, dimmed = !config.enabled)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .alpha(if (config.enabled) 1f else 0.55f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Text(
                            text = config.name,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        DesktopStatusDot(active = config.enabled, needsAttention = needsAttention)
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                        ) {
                            Text(
                                text = "v${config.version}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                    }
                    Text(
                        text = desktopStatusSummary(config, sourceManager, accountState),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (needsAttention) DesktopStatusAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Reorder Controls
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onMoveUp,
                        enabled = position > 1,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            Icons.Rounded.ArrowUpward,
                            contentDescription = "Move up",
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    IconButton(
                        onClick = onMoveDown,
                        enabled = position < total,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            Icons.Rounded.ArrowDownward,
                            contentDescription = "Move down",
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                if (config.kind == SharedSourceKind.YOUTUBE) {
                    Text(
                        text = "Fallback",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                } else {
                    Switch(
                        checked = config.enabled,
                        onCheckedChange = onToggleEnabled,
                    )
                }
            }

            // Expandable Detail Drawer
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(spring(dampingRatio = Spring.DampingRatioNoBouncy)),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                    Text(
                        text = config.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    when (config.kind) {
                        SharedSourceKind.MONOCHROME -> {
                            DesktopMonochromeServersEditor(
                                sourceManager = sourceManager,
                                stateTick = stateTick,
                                onChanged = onStateChanged,
                                onShowMessage = onShowMessage,
                                onTextInputFocusChanged = onTextInputFocusChanged,
                            )
                        }
                        SharedSourceKind.APPLE_MUSIC -> {
                            DesktopAppleMusicAccountPanel(
                                sourceManager = sourceManager,
                                stateTick = stateTick,
                                onChanged = onStateChanged,
                                onShowMessage = onShowMessage,
                                onTextInputFocusChanged = onTextInputFocusChanged,
                            )
                            sourceManager.choicesFor(config).forEach { spec ->
                                val selected = if (spec.id == AppleMusicClient.CHOICE_QUALITY) {
                                    config.pickedQuality ?: AppleMusicClient.OPTION_AAC_256
                                } else {
                                    config.pickedRegion ?: AppleMusicClient.REGION_AUTO
                                }
                                DesktopChoiceGroup(
                                    spec = spec,
                                    selectedOptionId = selected,
                                    onSelect = { optionId ->
                                        sourceManager.setPick(config.id, spec.id, optionId)
                                        onStateChanged()
                                    },
                                )
                            }
                        }
                        SharedSourceKind.JIOSAAVN -> {
                            sourceManager.choicesFor(config).forEach { spec ->
                                DesktopChoiceGroup(
                                    spec = spec,
                                    selectedOptionId = config.pickedQuality ?: JioSaavnClient.OPTION_320,
                                    onSelect = { optionId ->
                                        sourceManager.setPick(config.id, spec.id, optionId)
                                        onStateChanged()
                                    },
                                )
                            }
                        }
                        SharedSourceKind.JS_MODULE -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = "Index: ${config.baseUrl}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                OutlinedButton(
                                    onClick = {
                                        sourceManager.removeSource(config.id)
                                        onShowMessage("Removed \"${config.name}\"")
                                        onStateChanged()
                                    },
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error,
                                    ),
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Remove")
                                }
                            }
                        }
                        SharedSourceKind.YOUTUBE -> Unit
                    }

                    DesktopHealthCheckPanel(
                        config = config,
                        sourceManager = sourceManager,
                        onTextInputFocusChanged = onTextInputFocusChanged,
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopMonochromeServersEditor(
    sourceManager: SharedSourceManager,
    stateTick: Int,
    onChanged: () -> Unit,
    onShowMessage: (String) -> Unit,
    onTextInputFocusChanged: (Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val servers = remember(stateTick) { sourceManager.monochrome.servers }
    var serverInput by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Dns, contentDescription = null, modifier = Modifier.size(17.dp))
                Text("Monochrome Servers", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }

            servers.forEachIndexed { idx, entry ->
                if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(entry.name.ifBlank { entry.url }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            if (entry.builtIn) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                ) {
                                    Text(
                                        text = "Default",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                    )
                                }
                            }
                        }
                        Text(
                            text = entry.url,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (!entry.builtIn) {
                        IconButton(
                            onClick = {
                                sourceManager.monochrome.removeServer(entry.url)
                                onChanged()
                            },
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Remove server", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = serverInput,
                    onValueChange = {
                        serverInput = it
                        errorText = null
                    },
                    label = { Text("Add server URL") },
                    placeholder = { Text("https://tracks.monochrome.st") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .onFocusChanged { onTextInputFocusChanged(it.isFocused) },
                    shape = RoundedCornerShape(12.dp),
                )
                Button(
                    onClick = {
                        val candidate = serverInput.trim()
                        if (candidate.isEmpty() || busy) return@Button
                        busy = true
                        errorText = null
                        scope.launch {
                            val problem = withContext(Dispatchers.IO) {
                                sourceManager.monochrome.addServer(candidate)
                            }
                            busy = false
                            if (problem == null) {
                                serverInput = ""
                                onChanged()
                                onShowMessage("Added Monochrome server")
                            } else {
                                errorText = when (problem) {
                                    ModuleServerProblem.NOT_A_LINK -> "Enter a valid website address."
                                    ModuleServerProblem.UNREACHABLE -> "Couldn't reach that server."
                                    ModuleServerProblem.NOT_A_SERVER -> "No Monochrome streamer or relay found there."
                                    ModuleServerProblem.ALREADY_ADDED -> "Server already in list."
                                }
                            }
                        }
                    },
                    enabled = serverInput.isNotBlank() && !busy,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    if (busy) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Add")
                    }
                }
            }

            errorText?.let { err ->
                Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun DesktopAppleMusicAccountPanel(
    sourceManager: SharedSourceManager,
    stateTick: Int,
    onChanged: () -> Unit,
    onShowMessage: (String) -> Unit,
    onTextInputFocusChanged: (Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val state = remember(stateTick) { sourceManager.appleMusic.accountState() }
    var mediaToken by remember { mutableStateOf("") }
    var devToken by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DesktopStatusDot(
                    active = state is ModuleAccountState.SignedIn,
                    needsAttention = state is ModuleAccountState.Expired,
                )
                Text(
                    text = when (state) {
                        is ModuleAccountState.SignedIn -> state.label
                        is ModuleAccountState.Expired -> "Expired · ${state.reason}"
                        ModuleAccountState.SignedOut -> "Not signed in — paste Media-User-Token from music.apple.com"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (state !is ModuleAccountState.SignedOut) {
                    TextButton(
                        onClick = {
                            busy = true
                            scope.launch {
                                val verified = withContext(Dispatchers.IO) { sourceManager.appleMusic.verifyAccount() }
                                busy = false
                                onChanged()
                                onShowMessage(
                                    when (verified) {
                                        is ModuleAccountState.SignedIn -> "Apple Music verified: ${verified.label}"
                                        is ModuleAccountState.Expired -> "Apple Music expired: ${verified.reason}"
                                        ModuleAccountState.SignedOut -> "Signed out"
                                    },
                                )
                            }
                        },
                        enabled = !busy,
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Verify")
                    }
                    TextButton(
                        onClick = {
                            sourceManager.appleMusic.signOut()
                            onChanged()
                            onShowMessage("Signed out of Apple Music")
                        },
                    ) {
                        Icon(Icons.Rounded.Logout, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Sign out")
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = mediaToken,
                    onValueChange = { mediaToken = it },
                    label = { Text("Media-User-Token") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .onFocusChanged { onTextInputFocusChanged(it.isFocused) },
                    shape = RoundedCornerShape(12.dp),
                )
                OutlinedTextField(
                    value = devToken,
                    onValueChange = { devToken = it },
                    label = { Text("Developer JWT (optional)") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .onFocusChanged { onTextInputFocusChanged(it.isFocused) },
                    shape = RoundedCornerShape(12.dp),
                )
            }

            Button(
                onClick = {
                    if (mediaToken.isBlank() || busy) return@Button
                    busy = true
                    scope.launch {
                        sourceManager.appleMusic.setManualTokens(mediaToken, devToken.ifBlank { null })
                        val verified = withContext(Dispatchers.IO) { sourceManager.appleMusic.verifyAccount() }
                        busy = false
                        mediaToken = ""
                        devToken = ""
                        onChanged()
                        onShowMessage(
                            when (verified) {
                                is ModuleAccountState.SignedIn -> "Signed in: ${verified.label}"
                                is ModuleAccountState.Expired -> verified.reason
                                ModuleAccountState.SignedOut -> "Token rejected"
                            },
                        )
                    }
                },
                enabled = mediaToken.isNotBlank() && !busy,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFA243C)),
            ) {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(Modifier.width(6.dp))
                    Text("Verifying…")
                } else {
                    Text("Save & Verify Token")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopChoiceGroup(
    spec: ModuleChoiceSpec,
    selectedOptionId: String,
    onSelect: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(
                imageVector = if (spec.id == AppleMusicClient.CHOICE_REGION) Icons.Rounded.Language else Icons.Rounded.Tune,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = spec.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            spec.options.forEach { option ->
                val selected = option.id == selectedOptionId
                val bg by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                    label = "choice_bg",
                )
                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = bg,
                    border = BorderStroke(
                        if (selected) 1.5.dp else 1.dp,
                        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    ),
                    modifier = Modifier.clickable { onSelect(option.id) },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (selected) {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopHealthCheckPanel(
    config: SharedSourceConfig,
    sourceManager: SharedSourceManager,
    onTextInputFocusChanged: (Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var trackTitle by remember { mutableStateOf("Blinding Lights") }
    var trackArtist by remember { mutableStateOf("The Weeknd") }
    var running by remember { mutableStateOf(false) }
    val steps = remember { mutableStateListOf<ModuleDiagnosticStep>() }
    var foundStream by remember { mutableStateOf<BuiltInStream?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Health Check",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        if (running) return@Button
                        running = true
                        steps.clear()
                        foundStream = null
                        message = null
                        scope.launch {
                            val result = sourceManager.diagnose(
                                id = config.id,
                                query = BuiltInTrackQuery(
                                    title = trackTitle.ifBlank { "Blinding Lights" },
                                    artists = listOf(trackArtist.ifBlank { "The Weeknd" }),
                                ),
                                onStep = { step ->
                                    scope.launch(Dispatchers.Main) {
                                        val idx = steps.indexOfLast { it.name == step.name }
                                        if (idx >= 0) steps[idx] = step else steps.add(step)
                                    }
                                },
                            )
                            running = false
                            when (result) {
                                is BuiltInResolveResult.Found -> foundStream = result.stream
                                is BuiltInResolveResult.NotFound -> message = result.reason
                                is BuiltInResolveResult.Unavailable -> message = result.reason
                            }
                        }
                    },
                    enabled = !running,
                    shape = RoundedCornerShape(999.dp),
                ) {
                    if (running) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("Testing…")
                    } else {
                        Text("Run Test")
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = trackTitle,
                    onValueChange = { trackTitle = it },
                    label = { Text("Track") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .onFocusChanged { onTextInputFocusChanged(it.isFocused) },
                    shape = RoundedCornerShape(10.dp),
                )
                OutlinedTextField(
                    value = trackArtist,
                    onValueChange = { trackArtist = it },
                    label = { Text("Artist") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .onFocusChanged { onTextInputFocusChanged(it.isFocused) },
                    shape = RoundedCornerShape(10.dp),
                )
            }

            steps.forEach { step ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    when (step.ok) {
                        null -> CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                        true -> Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = DesktopStatusGreen, modifier = Modifier.size(16.dp))
                        false -> Icon(Icons.Rounded.Error, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                    }
                    Text(
                        text = "${step.name}: ${step.detail}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            foundStream?.let { stream ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = DesktopStatusGreen.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, DesktopStatusGreen.copy(alpha = 0.4f)),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = "Pass · ${stream.qualityLabel} (${stream.matched.title} — ${stream.matched.artist})",
                            style = MaterialTheme.typography.labelMedium,
                            color = DesktopStatusGreen,
                            fontWeight = FontWeight.SemiBold,
                        )
                        val meta = buildList {
                            stream.format.codec?.let { add(it.uppercase()) }
                            stream.format.bitDepth?.let { add("${it}-bit") }
                            stream.format.sampleRateHz?.let { add("${it / 1000.0} kHz") }
                            stream.format.kbps?.let { add("$it kbps") }
                            add(stream.delivery.name)
                        }.joinToString(" · ")
                        if (meta.isNotBlank()) {
                            Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            message?.let { note ->
                if (foundStream == null) {
                    Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopFindModulesCard(
    sourceManager: SharedSourceManager,
    onInstalled: (String) -> Unit,
    onTextInputFocusChanged: (Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var urlInput by remember { mutableStateOf("") }
    var inspecting by remember { mutableStateOf(false) }
    var inspectError by remember { mutableStateOf<String?>(null) }
    var inspected by remember { mutableStateOf<ModuleCatalogClient.InspectedLink?>(null) }
    var catalog by remember { mutableStateOf(ModuleCatalogClient.builtInCatalogSuggestions) }
    var loadingCatalog by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        val remote = ModuleCatalogClient.fetchCatalog().getOrNull().orEmpty()
        if (remote.isNotEmpty()) catalog = remote
        loadingCatalog = false
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Import JS Module or Browse Catalog",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Paste a Spine JS module index URL to inspect and run in the sandboxed QuickJS JVM engine.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = {
                        urlInput = it
                        inspectError = null
                        inspected = null
                    },
                    label = { Text("Spine JS index or manifest URL") },
                    placeholder = { Text("https://example.com/index.json") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .onFocusChanged { onTextInputFocusChanged(it.isFocused) },
                    shape = RoundedCornerShape(12.dp),
                )
                Button(
                    onClick = {
                        val candidate = urlInput.trim()
                        if (candidate.isEmpty() || inspecting) return@Button
                        inspecting = true
                        inspectError = null
                        inspected = null
                        scope.launch {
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
                    } else {
                        Text("Inspect")
                    }
                }
            }

            inspectError?.let { err ->
                Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            inspected?.let { link ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            when (link) {
                                is ModuleCatalogClient.InspectedLink.SpineIndex -> {
                                    Text(link.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text("${link.modules.size} module(s): ${link.modules.joinToString { it.name }}", style = MaterialTheme.typography.bodySmall)
                                }
                                is ModuleCatalogClient.InspectedLink.WebManifest -> {
                                    Text(link.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(link.description, style = MaterialTheme.typography.bodySmall)
                                }
                                is ModuleCatalogClient.InspectedLink.Invalid -> Unit
                            }
                        }
                        Button(
                            onClick = {
                                when (link) {
                                    is ModuleCatalogClient.InspectedLink.SpineIndex -> {
                                        sourceManager.addJsModule(link.label, link.indexUrl)
                                        onInstalled(link.label)
                                    }
                                    is ModuleCatalogClient.InspectedLink.WebManifest -> {
                                        sourceManager.addJsModule(link.name, link.baseUrl, link.description)
                                        onInstalled(link.name)
                                    }
                                    is ModuleCatalogClient.InspectedLink.Invalid -> Unit
                                }
                            },
                        ) { Text("Install") }
                    }
                }
            }

            HorizontalDivider()

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Module Catalog", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (loadingCatalog) CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
            }

            catalog.forEach { entry ->
                val alreadyInstalled = sourceManager.configs.value.any { it.baseUrl.equals(entry.url, ignoreCase = true) }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        DesktopModuleBadge(kind = SharedSourceKind.JS_MODULE, size = 34.dp)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(entry.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            if (entry.description.isNotBlank()) {
                                Text(entry.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (alreadyInstalled) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = "Installed", tint = DesktopStatusGreen)
                        } else {
                            OutlinedButton(
                                onClick = {
                                    sourceManager.addJsModule(entry.name, entry.url, entry.description)
                                    onInstalled(entry.name)
                                },
                                shape = RoundedCornerShape(999.dp),
                            ) { Text("Add") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopModuleBadge(
    kind: SharedSourceKind,
    size: Dp,
    dimmed: Boolean = false,
) {
    val (bg, fg, icon) = desktopModuleBrand(kind)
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
            tint = fg.copy(alpha = if (dimmed) 0.45f else 1f),
            modifier = Modifier.size(size * 0.54f),
        )
    }
}

@Composable
private fun DesktopStatusDot(
    active: Boolean,
    needsAttention: Boolean,
) {
    val target = when {
        !active -> DesktopStatusMuted.copy(alpha = 0.45f)
        needsAttention -> DesktopStatusAmber
        else -> DesktopStatusGreen
    }
    val color by animateColorAsState(
        targetValue = target,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "desktop_dot",
    )
    val scale by animateFloatAsState(
        targetValue = if (active) 1f else 0.78f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "desktop_dot_scale",
    )
    Box(
        modifier = Modifier
            .size(8.dp)
            .scale(scale)
            .clip(CircleShape)
            .background(color),
    )
}

private fun desktopModuleBrand(kind: SharedSourceKind): Triple<Color, Color, ImageVector> = when (kind) {
    SharedSourceKind.MONOCHROME -> Triple(Color(0xFF1E2430), Color(0xFFF4F7FF), Icons.Rounded.GraphicEq)
    SharedSourceKind.APPLE_MUSIC -> Triple(Color(0xFFFA243C), Color.White, Icons.Rounded.MusicNote)
    SharedSourceKind.JIOSAAVN -> Triple(Color(0xFF199D8E), Color.White, Icons.Rounded.GraphicEq)
    SharedSourceKind.JS_MODULE -> Triple(Color(0xFF5856D6), Color.White, Icons.Rounded.Extension)
    SharedSourceKind.YOUTUBE -> Triple(Color(0xFFE52D27), Color.White, Icons.Rounded.PlayCircle)
}

private fun desktopStatusSummary(
    config: SharedSourceConfig,
    sourceManager: SharedSourceManager,
    accountState: ModuleAccountState,
): String {
    if (!config.enabled) return "Disabled"
    return when (config.kind) {
        SharedSourceKind.MONOCHROME -> {
            val count = sourceManager.monochrome.servers.size
            "Lossless FLAC · $count server${if (count == 1) "" else "s"}"
        }
        SharedSourceKind.APPLE_MUSIC -> when (accountState) {
            is ModuleAccountState.SignedIn -> {
                val q = if (config.pickedQuality == AppleMusicClient.OPTION_HE_64) "HE-AAC 64" else "AAC 256"
                "${accountState.label} · $q"
            }
            is ModuleAccountState.Expired -> "Session expired · ${accountState.reason}"
            ModuleAccountState.SignedOut -> "Not signed in (click to add token)"
        }
        SharedSourceKind.JIOSAAVN -> "AAC ${config.pickedQuality ?: JioSaavnClient.OPTION_320} kbps"
        SharedSourceKind.JS_MODULE -> "QuickJS Sandbox · ${config.baseUrl.removePrefix("https://").removePrefix("http://").substringBefore("/")}"
        SharedSourceKind.YOUTUBE -> "Default fallback · Opus"
    }
}
