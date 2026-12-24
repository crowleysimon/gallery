package com.crowleysimon.gallery.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.gallery.runDeleteConsentLaunch
import com.crowleysimon.gallery.testing.FakeMediaDeleter
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DeleteLaunchFailureTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun senderLaunchExceptionReleasesSingleFlightAndReportsFailed() = runBlocking {
        val sender = PendingIntent.getActivity(
            context, 0, Intent("gallery.test.delete"), PendingIntent.FLAG_IMMUTABLE,
        ).intentSender
        val coordinator = DeleteCoordinator(FakeMediaDeleter(sender))
        val uris = listOf("content://media/external/images/media/1")
        coordinator.request(uris)
        val result = async(start = CoroutineStart.UNDISPATCHED) { coordinator.results.first() }

        assertFalse(runDeleteConsentLaunch { throw IllegalStateException("sender rejected") })
        coordinator.onLaunchFailure()
        assertEquals(DeleteResult.Failed(uris), result.await())

        val nextRequest = async(start = CoroutineStart.UNDISPATCHED) { coordinator.requests.first() }
        coordinator.request(listOf("content://media/external/images/media/2"))
        assertEquals(listOf("content://media/external/images/media/2"), nextRequest.await().uris)
        assertTrue(runDeleteConsentLaunch { })
        coordinator.onConsentResult(false)
    }
}
