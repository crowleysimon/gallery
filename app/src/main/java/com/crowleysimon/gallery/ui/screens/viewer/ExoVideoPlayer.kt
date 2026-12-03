package com.crowleysimon.gallery.ui.screens.viewer

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * In-process Media3 player. The caller supplies the ticker scope; [release]
 * cancels the ticker and removes the listener, so nothing survives disposal.
 */
@OptIn(UnstableApi::class)
class ExoVideoPlayer(
    context: Context,
    private val scope: CoroutineScope,
) : VideoPlayer {
    private val _state = MutableStateFlow(VideoPlayerState())
    override val state: StateFlow<VideoPlayerState> = _state.asStateFlow()

    val player: Player = ExoPlayer.Builder(context)
        .setAudioAttributes(AudioAttributes.DEFAULT, true)
        .setHandleAudioBecomingNoisy(true)
        .build()
        .apply { repeatMode = Player.REPEAT_MODE_OFF }

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            _state.update { it.copy(playWhenReady = playWhenReady) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _state.update {
                it.copy(
                    ready = playbackState == Player.STATE_READY,
                    ended = playbackState == Player.STATE_ENDED,
                )
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.update { it.copy(error = true, ready = false, isPlaying = false) }
        }
    }

    private val ticker = scope.launch {
        while (isActive) {
            updateProgress()
            delay(PROGRESS_TICK_MS)
        }
    }

    init {
        player.addListener(listener)
    }

    override fun setMedia(uri: String) {
        _state.update { it.copy(error = false, ended = false) }
        player.setMediaItem(MediaItem.fromUri(uri))
        player.prepare()
        updateProgress()
    }

    override fun play() {
        player.play()
    }

    override fun pause() {
        player.pause()
    }

    override fun toggle() {
        if (_state.value.ended) {
            player.seekToDefaultPosition()
            player.play()
            _state.update { it.copy(ended = false, playWhenReady = true) }
        } else if (player.playWhenReady) {
            player.pause()
        } else {
            player.play()
        }
    }

    override fun seekBy(deltaMs: Long) {
        // Exo clamps at the known duration; before it is known a positive
        // seek is still forwarded so the transport is not inert.
        player.seekTo((player.currentPosition + deltaMs).coerceAtLeast(0L))
        updateProgress()
    }

    override fun release() {
        ticker.cancel()
        player.removeListener(listener)
        player.release()
    }

    private fun updateProgress() {
        val duration = player.duration
        val knownDuration = duration != C.TIME_UNSET && duration >= 0
        _state.update {
            it.copy(
                positionMs = player.currentPosition.coerceAtLeast(0L),
                durationMs = if (knownDuration) duration else it.durationMs,
            )
        }
    }

    private companion object {
        const val PROGRESS_TICK_MS = 250L
    }
}

@OptIn(UnstableApi::class)
class ExoVideoPlayerFactory @Inject constructor(
    @ApplicationContext private val context: Context,
) : VideoPlayerFactory {
    override fun create(scope: CoroutineScope): VideoPlayer =
        // The caller owns the ticker scope (the viewer passes viewModelScope);
        // release() still cancels the ticker so nothing survives disposal.
        ExoVideoPlayer(context, scope)
}
