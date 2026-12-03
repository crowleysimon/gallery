package com.crowleysimon.gallery.testing

import android.content.IntentSender
import com.crowleysimon.gallery.data.MediaDeleter

/**
 * Records delete requests and returns a caller-supplied sender. A null sender
 * models the provider refusing to build a consent request (an item that cannot
 * be deleted, or a provider failure).
 */
class FakeMediaDeleter(
    var sender: IntentSender? = null,
) : MediaDeleter {
    val requests = mutableListOf<List<String>>()

    override fun requestDelete(uris: List<String>): IntentSender? {
        requests += uris
        return sender
    }
}
