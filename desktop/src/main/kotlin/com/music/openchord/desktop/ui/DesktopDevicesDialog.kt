package com.music.openchord.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.connect.ConnectProtocol
import com.music.bitchord.connect.Control
import com.music.openchord.desktop.connect.DesktopConnectManager

@Composable
fun DesktopDevicesDialog(
    connect: DesktopConnectManager,
    onDismiss: () -> Unit,
) {
    val pcName by connect.pcName.collectAsStateWithLifecycle()
    val discovered by connect.discovery.discovered.collectAsStateWithLifecycle()
    val paired by connect.paired.collectAsStateWithLifecycle()
    val peers by connect.peers.collectAsStateWithLifecycle()
    val pairingPrompt by connect.pairingPrompt.collectAsStateWithLifecycle()
    val status by connect.statusMessage.collectAsStateWithLifecycle()

    var editingName by remember { mutableStateOf(false) }
    var nameInput by remember(pcName) { mutableStateOf(pcName) }
    var manualEndpoint by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            modifier = Modifier.width(520.dp).heightIn(max = 640.dp),
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Devices, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Devices & OpenChord Connect", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Pair your phone on the same Wi-Fi, hotspot, or USB tether.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }

                // PC identity
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Laptop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    if (!editingName) {
                        Text("This PC: $pcName", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = { editingName = true }) { Text("Rename") }
                    } else {
                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it.take(60) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = {
                            connect.renamePc(nameInput)
                            editingName = false
                        }) { Text("Save") }
                    }
                }

                pairingPrompt?.let { prompt ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                            .padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            "Confirm this code on ${prompt.phoneName}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            prompt.code.chunked(3).joinToString(" "),
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 4.sp,
                            ),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                if (!status.isNullOrBlank()) {
                    Text(
                        status.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                HorizontalDivider()

                // Pair a phone (discovered + manual IP)
                Text("Pair a phone", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val unpairedDiscovered = discovered.filter { d -> paired.none { it.id == d.id } }
                if (unpairedDiscovered.isEmpty()) {
                    Text(
                        "Make sure OpenChord on your phone has Settings → Connect to PC → Visible to your PC enabled.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    unpairedDiscovered.forEach { phone ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(phone.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text("${phone.host}:${phone.port}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Button(onClick = { connect.connect(phone.host, phone.port) }) {
                                Text("Pair")
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = manualEndpoint,
                        onValueChange = { manualEndpoint = it },
                        label = { Text("Manual IP (e.g. 192.168.1.20:${ConnectProtocol.DEFAULT_PORT})") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(
                        onClick = {
                            val raw = manualEndpoint.trim()
                            val host = raw.substringBefore(':')
                            val port = raw.substringAfter(':', "").toIntOrNull() ?: ConnectProtocol.DEFAULT_PORT
                            connect.connect(host, port)
                        },
                        enabled = manualEndpoint.isNotBlank(),
                    ) {
                        Text("Connect")
                    }
                }

                HorizontalDivider()

                // Paired phones
                Text("Your phones", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (paired.isEmpty()) {
                    Text(
                        "No phones paired yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    paired.forEach { device ->
                        val peer = peers.firstOrNull { it.id == device.id }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.PhoneAndroid,
                                    contentDescription = null,
                                    tint = if (peer != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(peer?.name ?: device.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    val sub = when {
                                        peer == null -> "Offline" + (device.lastHost?.let { " · $it" } ?: "")
                                        peer.state?.active == true && peer.state.track != null -> "Playing ${peer.state.track!!.title}"
                                        else -> "Connected · ${peer.host}"
                                    }
                                    Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                TextButton(onClick = { connect.forget(device.id) }) { Text("Forget") }
                            }
                            if (peer != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Button(onClick = { connect.handOffToPhone(peer.id) }) {
                                        Text("Play on Phone")
                                    }
                                    if (peer.state?.active == true) {
                                        OutlinedButton(onClick = { connect.takeOverFromPhone(peer.id) }) {
                                            Text("Play on PC")
                                        }
                                    }
                                    Spacer(Modifier.weight(1f))
                                    IconButton(onClick = { connect.sendControl(peer.id, Control("previous")) }) {
                                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous on phone", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = {
                                        val action = if (peer.state?.playing == true) "pause" else "play"
                                        connect.sendControl(peer.id, Control(action))
                                    }) {
                                        Icon(
                                            if (peer.state?.playing == true) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = "Play/Pause on phone",
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    IconButton(onClick = { connect.sendControl(peer.id, Control("next")) }) {
                                        Icon(Icons.Rounded.SkipNext, contentDescription = "Next on phone", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { connect.sendControl(peer.id, Control("mute", muted = true)) }) {
                                        Icon(Icons.AutoMirrored.Rounded.VolumeOff, contentDescription = "Mute phone", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
