package com.crowleysimon.gallery.ui.screens.viewer

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Restartable slideshow ticker. The interval flow is collected with
 * [collectLatest], so changing the Settings interval while the show runs
 * cancels the pending delay and starts a fresh one immediately.
 *
 * Ticks are delivered on the scope's dispatcher; the owner decides what a tick
 * means (advance, or stop at the end of the sequence).
 */
class SlideshowController(private val intervalMillis: Flow<Long>) {
    private var job: Job? = null

    fun start(scope: CoroutineScope, onTick: () -> Unit) {
        if (isRunning()) return
        job = scope.launch {
            intervalMillis.collectLatest { interval ->
                while (true) {
                    delay(interval.coerceAtLeast(1L))
                    onTick()
                }
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    fun isRunning(): Boolean = job?.isActive == true
}
