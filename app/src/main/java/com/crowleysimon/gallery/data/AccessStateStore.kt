package com.crowleysimon.gallery.data

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The live media access state, shared by the activity (which checks Android's
 * live grants) and the roots' view models (which only need to know whether the
 * partial-access banner applies). Starting at [AccessState.NotRequested] keeps
 * the first frame honest until the activity has re-read the permissions.
 */
@Singleton
class AccessStateStore @Inject constructor() {
    private val _state = MutableStateFlow<AccessState>(AccessState.NotRequested)

    val state: StateFlow<AccessState> = _state.asStateFlow()

    fun update(state: AccessState) {
        _state.value = state
    }
}
