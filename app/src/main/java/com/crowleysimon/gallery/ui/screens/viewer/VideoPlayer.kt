package com.crowleysimon.gallery.ui.screens.viewer

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

data class VideoPlayerState(
    val isPlaying: Boolean = false,
    val playWhenReady: Boolean = false,
    val ended: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val error: Boolean = false,
    val ready: Boolean = false,
)

/**
 * The viewer's transport seam. Implementations must be used from the main
 * thread: the view model creates and drives them there, and the Exo player
 * binds its listener to that looper.
 */
interface VideoPlayer {
    val state: StateFlow<VideoPlayerState>

    fun setMedia(uri: String)

    fun play()

    fun pause()

    fun toggle()

    fun seekBy(deltaMs: Long)

    fun release()
}

interface VideoPlayerFactory {
    fun create(scope: CoroutineScope): VideoPlayer
}
