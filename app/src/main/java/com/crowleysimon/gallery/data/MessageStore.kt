package com.crowleysimon.gallery.data

import androidx.annotation.StringRes
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * App-wide transient messages. The host owns the surface and duration; view
 * models only name the string resource.
 */
@Singleton
class MessageStore @Inject constructor() {
    private val _messages = MutableSharedFlow<Int>(extraBufferCapacity = 8)
    val messages: SharedFlow<Int> = _messages.asSharedFlow()

    fun show(@StringRes id: Int) {
        _messages.tryEmit(id)
    }
}
