package com.crowleysimon.gallery.data

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The Actions screen's Select action asks the grid's view model to enter
 * selection mode without either screen knowing about the other.
 *
 * The request is retained until a collector consumes it. That matters after
 * process death restores an Actions route directly: the Photos view model may
 * not exist yet when Select runs, and a dropped SharedFlow emission would make
 * the action a silent no-op when the grid returns.
 */
@Singleton
class SelectionController @Inject constructor() {
    private val _pending = MutableStateFlow<String?>(null)
    val pending: StateFlow<String?> = _pending.asStateFlow()

    fun requestSelect(uri: String) {
        _pending.value = uri
    }

    /** Clears only the request the caller actually handled. */
    fun consume(uri: String) {
        _pending.compareAndSet(uri, null)
    }
}
