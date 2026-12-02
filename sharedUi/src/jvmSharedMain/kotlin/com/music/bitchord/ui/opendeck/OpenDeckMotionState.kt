// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.opendeck

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlin.math.PI

/**
 * Shared 60 fps motion driver for OpenDeck VU needles, spinning tape/disc reels, and bass pulse.
 *
 * Pauses completely when:
 * - the app is in the background or screen is off (Lifecycle below RESUMED),
 * - the deck is not visible (e.g., lyrics/queue overlay open), or
 * - playback is paused/stopped and the VU springs have settled back to zero.
 */
@Stable
internal class OpenDeckMotionState {
    var leftLevel by mutableFloatStateOf(0f)
        internal set
    var rightLevel by mutableFloatStateOf(0f)
        internal set
    var reelAngleRad by mutableFloatStateOf(0f)
        internal set
    var bassPulse by mutableFloatStateOf(0f)
        internal set

    internal val leftSpring = VuSpring()
    internal val rightSpring = VuSpring()
    internal val simLevels = SimulatedLevelEngine()
}

@Composable
internal fun rememberOpenDeckMotionState(
    title: String,
    artist: String,
    isPlaying: Boolean,
    isScanning: Boolean,
    visible: Boolean,
    reduceMotion: Boolean,
): OpenDeckMotionState {
    val state = remember { OpenDeckMotionState() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateAsState()
    val isResumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)

    val currentTitle by rememberUpdatedState(title)
    val currentArtist by rememberUpdatedState(artist)
    val currentPlaying by rememberUpdatedState(isPlaying)
    val currentScanning by rememberUpdatedState(isScanning)
    val currentReduceMotion by rememberUpdatedState(reduceMotion)

    val active = visible && isResumed && (isPlaying || isScanning ||
        !state.leftSpring.isSettledAt(0.0) || !state.rightSpring.isSettledAt(0.0))

    LaunchedEffect(active, isPlaying, isScanning, visible, isResumed) {
        if (!active) {
            if (!visible || !isResumed) {
                state.leftSpring.snapTo(0.0)
                state.rightSpring.snapTo(0.0)
                state.leftLevel = 0f
                state.rightLevel = 0f
                state.bassPulse = 0f
            }
            return@LaunchedEffect
        }

        var lastNanos = 0L
        while (true) {
            withFrameNanos { nowNanos ->
                val dt = if (lastNanos == 0L) {
                    1.0 / 60.0
                } else {
                    ((nowNanos - lastNanos) / 1_000_000_000.0).coerceIn(0.0, 0.1)
                }
                lastNanos = nowNanos
                if (dt <= 0.0) return@withFrameNanos

                val playingNow = currentPlaying
                val scanningNow = currentScanning
                val reduced = currentReduceMotion

                if (playingNow || scanningNow) {
                    val secondsPerTurn = when {
                        scanningNow -> 0.3
                        reduced -> 6.0
                        else -> 1.7
                    }
                    val deltaRad = (2.0 * PI / secondsPerTurn) * dt
                    state.reelAngleRad = ((state.reelAngleRad - deltaRad) % (2.0 * PI)).toFloat()
                }

                val (targetL, targetR) = if (playingNow) {
                    state.simLevels.sample(
                        title = currentTitle,
                        artist = currentArtist,
                        dtSeconds = dt,
                        isPlaying = true,
                    )
                } else {
                    0.0 to 0.0
                }

                if (reduced) {
                    state.leftSpring.step(targetL * 0.5, dt)
                    state.rightSpring.step(targetR * 0.5, dt)
                } else {
                    state.leftSpring.step(targetL, dt)
                    state.rightSpring.step(targetR, dt)
                }

                state.leftLevel = state.leftSpring.position.toFloat()
                state.rightLevel = state.rightSpring.position.toFloat()
                state.bassPulse = ((targetL + targetR) * 0.5).coerceIn(0.0, 1.0).toFloat()
            }

            if (!currentPlaying && !currentScanning &&
                state.leftSpring.isSettledAt(0.0) && state.rightSpring.isSettledAt(0.0)
            ) {
                state.leftSpring.snapTo(0.0)
                state.rightSpring.snapTo(0.0)
                state.leftLevel = 0f
                state.rightLevel = 0f
                state.bassPulse = 0f
                break
            }
        }
    }

    return state
}
