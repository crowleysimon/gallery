package com.crowleysimon.gallery.data

import android.content.IntentSender
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

data class DeleteRequest(
    val uris: List<String>,
    val sender: IntentSender,
)

sealed interface DeleteResult {
    val uris: List<String>

    data class Deleted(override val uris: List<String>) : DeleteResult
    data class Denied(override val uris: List<String>) : DeleteResult
    data class Failed(override val uris: List<String>) : DeleteResult
}

/**
 * Single-flight bridge between the view models and the system delete-consent
 * dialog. A second request while consent is pending fails honestly rather than
 * losing the first request's URIs; [onConsentResult] and [onLaunchFailure]
 * each complete the pending request with their distinct outcomes.
 */
@Singleton
class DeleteCoordinator @Inject constructor(
    private val deleter: MediaDeleter,
) {
    private val _requests = MutableSharedFlow<DeleteRequest>(extraBufferCapacity = 8)
    val requests: SharedFlow<DeleteRequest> = _requests.asSharedFlow()

    private val _results = MutableSharedFlow<DeleteResult>(extraBufferCapacity = 16)
    val results: SharedFlow<DeleteResult> = _results.asSharedFlow()

    private var pending: List<String>? = null

    @Synchronized
    fun request(uris: List<String>) {
        if (uris.isEmpty()) {
            emitResult(DeleteResult.Failed(uris))
            return
        }
        if (pending != null) {
            // One system dialog at a time: do not overwrite the request whose
            // result is still owed to the originating screen.
            emitResult(DeleteResult.Failed(uris))
            return
        }

        val sender = deleter.requestDelete(uris)
        if (sender == null) {
            emitResult(DeleteResult.Failed(uris))
            return
        }

        pending = uris
        if (!_requests.tryEmit(DeleteRequest(uris, sender))) {
            pending = null
            emitResult(DeleteResult.Failed(uris))
        }
    }

    @Synchronized
    fun onConsentResult(approved: Boolean) {
        val uris = pending ?: return
        pending = null
        emitResult(
            if (approved) DeleteResult.Deleted(uris) else DeleteResult.Denied(uris),
        )
    }

    /** A sender/provider launch failure is not a choice made by the user. */
    @Synchronized
    fun onLaunchFailure() {
        val uris = pending ?: return
        pending = null
        emitResult(DeleteResult.Failed(uris))
    }

    private fun emitResult(result: DeleteResult) {
        _results.tryEmit(result)
    }

    /**
     * True while the system consent dialog still owns [uri]. Screens that also
     * observe MediaStore changes use this to let the approved-delete path
     * (which advances the viewer) win over the raw content-observer event.
     */
    fun isDeletePending(uri: String): Boolean = pending?.contains(uri) == true

    /** Visible for tests that need to prove single-flight ownership. */
    internal fun pendingUrisForTest(): List<String>? = pending
}
