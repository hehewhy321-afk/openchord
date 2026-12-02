// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.opendeck

import androidx.compose.runtime.Composable

/**
 * Returns a platform file-picker trigger for importing `.deckskin.json` v1 skins,
 * or null on targets without a native document picker (paste JSON still works everywhere).
 */
@Composable
internal expect fun rememberDeckSkinFilePicker(
    onJsonLoaded: (String) -> Unit,
    onError: (String) -> Unit,
): (() -> Unit)?
