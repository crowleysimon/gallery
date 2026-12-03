package com.crowleysimon.gallery.testing

import com.crowleysimon.gallery.ui.screens.viewer.VideoPlayer
import com.crowleysimon.gallery.ui.screens.viewer.VideoPlayerFactory
import com.crowleysimon.gallery.ui.screens.viewer.VideoPlayerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Records every transport call and keeps a state flow the view model can
 * collect. It models the intent (`playWhenReady`) separately from actual
 * playback (`isPlaying`), so tests can hold the player in buffering or ended.
 */
class FakeVideoPlayer(
    durationMs: Long = 60_000,
) : VideoPlayer {
    private val _state = MutableStateFlow(VideoPlayerState(durationMs = durationMs))
    override val state: StateFlow<VideoPlayerState> = _state.asStateFlow()

    private val _calls = mutableListOf<String>()

    /** Ordered call log, e.g. `setMedia:content://…`, `toggle`, `seekBy:-10000`. */
    val calls: List<String> get() = _calls.toList()

    var mediaUri: String? = null
        private set

    var releaseCount: Int = 0
        private set

    val released: Boolean get() = releaseCount > 0

    override fun setMedia(uri: String) {
        _calls += "setMedia:$uri"
        mediaUri = uri
        _state.update {
            it.copy(
                ready = true,
                ended = false,
                playWhenReady = false,
                isPlaying = false,
            )
        }
    }

    override fun play() {
        _calls += "play"
        _state.update {
            it.copy(
                playWhenReady = true,
                isPlaying = it.ready && !it.ended,
            )
        }
    }

    override fun pause() {
        _calls += "pause"
        _state.update { it.copy(playWhenReady = false, isPlaying = false) }
    }

    override fun toggle() {
        _calls += "toggle"
        _state.update {
            when {
                // Replay from the beginning after ENDED, exactly like the
                // Exo path's seekToDefaultPosition() + play().
                it.ended -> it.copy(
                    ended = false,
                    playWhenReady = true,
                    isPlaying = it.ready,
                    positionMs = 0,
                )

                // While buffering, playWhenReady is the only honest intent.
                it.playWhenReady -> it.copy(playWhenReady = false, isPlaying = false)
                else -> it.copy(
                    playWhenReady = true,
                    isPlaying = it.ready && !it.ended,
                )
            }
        }
    }

    override fun seekBy(deltaMs: Long) {
        _calls += "seekBy:$deltaMs"
        _state.update {
            val target = (it.positionMs + deltaMs).coerceAtLeast(0)
            it.copy(
                // A zero duration means "not known yet"; only the lower bound
                // applies, mirroring Exo forwarding the seek before preparation.
                positionMs = if (it.durationMs > 0) {
                    target.coerceAtMost(it.durationMs)
                } else {
                    target
                },
            )
        }
    }

    override fun release() {
        _calls += "release"
        releaseCount++
        _state.update { it.copy(isPlaying = false, playWhenReady = false) }
    }

    fun emitError() {
        _state.update { it.copy(error = true) }
    }

    fun setPosition(positionMs: Long) {
        _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0)) }
    }

    /** Simulates a prepared-but-buffering player: intent is play, sound is not. */
    fun setBuffering() {
        _state.update {
            it.copy(ready = false, playWhenReady = true, isPlaying = false)
        }
    }

    /** Simulates STATE_ENDED, which leaves playWhenReady true but silent. */
    fun end() {
        _state.update {
            it.copy(ended = true, isPlaying = false, positionMs = it.durationMs)
        }
    }
}

class FakeVideoPlayerFactory(
    private val playerProvider: () -> FakeVideoPlayer = { FakeVideoPlayer() },
) : VideoPlayerFactory {
    private val _created = mutableListOf<FakeVideoPlayer>()

    val created: List<FakeVideoPlayer> get() = _created.toList()

    val latest: FakeVideoPlayer? get() = _created.lastOrNull()

    val createCount: Int get() = _created.size

    override fun create(scope: CoroutineScope): VideoPlayer =
        playerProvider().also { _created += it }
}
