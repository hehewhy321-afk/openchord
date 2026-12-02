// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.opendeck

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext

private const val MAX_DECKSKIN_BYTES = 256 * 1024

@Composable
internal actual fun rememberDeckSkinFilePicker(
    onJsonLoaded: (String) -> Unit,
    onError: (String) -> Unit,
): (() -> Unit)? {
    val context = LocalContext.current
    val latestLoaded = rememberUpdatedState(onJsonLoaded)
    val latestError = rememberUpdatedState(onError)

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bytes = stream.readNBytes(MAX_DECKSKIN_BYTES + 1)
                if (bytes.size > MAX_DECKSKIN_BYTES) {
                    latestError.value("Skin file is too large (limit 256 KB).")
                    return@runCatching
                }
                latestLoaded.value(bytes.decodeToString())
            } ?: latestError.value("Could not open the selected file.")
        }.onFailure { err ->
            latestError.value(err.message ?: "Failed to read skin file.")
        }
    }

    return {
        launcher.launch(arrayOf("application/json", "text/plain", "*/*"))
    }
}
