// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.opendeck

import androidx.compose.runtime.Composable

@Composable
internal actual fun rememberDeckSkinFilePicker(
    onJsonLoaded: (String) -> Unit,
    onError: (String) -> Unit,
): (() -> Unit)? = null
