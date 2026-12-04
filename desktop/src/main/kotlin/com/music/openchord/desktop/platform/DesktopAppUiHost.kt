package com.music.openchord.desktop.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.LibrarySort
import com.music.bitchord.ui.AppUiHost
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Desktop implementation of [AppUiHost], bridging `:sharedUi` screens to
 * [DesktopSettingsStore] and local downloaded track ids.
 */
class DesktopAppUiHost(
    settings: DesktopSettingsStore,
    private val downloadedIdsFlow: StateFlow<Set<String>> = MutableStateFlow(emptySet()),
) : AppUiHost {
    override val swipeToPlayNext: StateFlow<Boolean> = settings.swipeToPlayNext
    override val pinnedPlaylists: StateFlow<List<String>> = settings.pinnedPlaylists
    override val librarySort: StateFlow<LibrarySort> = settings.librarySort

    @Composable
    override fun downloadedIds(): Set<String> {
        val ids by downloadedIdsFlow.collectAsStateWithLifecycle()
        return ids
    }
}
