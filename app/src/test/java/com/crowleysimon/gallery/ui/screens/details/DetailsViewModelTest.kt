package com.crowleysimon.gallery.ui.screens.details

import com.crowleysimon.gallery.R
import com.crowleysimon.gallery.data.ExifSummary
import com.crowleysimon.gallery.domain.Formatters
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.testing.FakeExifReader
import com.crowleysimon.gallery.testing.FakeMediaRepository
import com.crowleysimon.gallery.testing.MainDispatcherRule
import com.crowleysimon.gallery.testing.galleryItem
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DetailsViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val clock = Clock.fixed(Instant.parse("2026-10-20T12:00:00Z"), ZoneOffset.UTC)

    private fun TestScope.awaitUntil(
        message: String = "details did not settle",
        predicate: () -> Boolean,
    ) {
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            advanceUntilIdle()
            if (predicate()) return
            Thread.sleep(5)
        }
        advanceUntilIdle()
        assertTrue(message, predicate())
    }

    private fun newViewModel(
        repository: FakeMediaRepository,
        exif: FakeExifReader = FakeExifReader(),
    ) = DetailsViewModel(
        repository = repository,
        exifReader = exif,
        clock = clock,
        ioDispatcher = main.testDispatcher,
    )

    @Test
    fun anImageListsEveryFieldAndTheExifSubset() = runTest(main.testDispatcher) {
        val item = galleryItem(
            index = 0,
            name = "Beach.jpg",
            timelineAtEpochSec = 1_792_490_400L,
        ).copy(
            sizeBytes = 2_500_000,
            width = 4000,
            height = 3000,
            mimeType = "image/jpeg",
            bucketName = "Camera",
        )
        val exif = ExifSummary(
            make = "Apple",
            model = "iPhone 15",
            fNumber = "f/1.8",
            exposure = "1/125 s",
            iso = "100",
            focalLength = "4.2 mm",
        )
        val reader = FakeExifReader(summary = exif)
        val viewModel = newViewModel(FakeMediaRepository(listOf(item)), reader)

        viewModel.start(item.uri)
        awaitUntil { !viewModel.state.value.loading }

        val rows = viewModel.state.value.rows.associate { it.label to it.value }
        assertEquals("Beach.jpg", viewModel.state.value.title)
        assertEquals("Beach.jpg", rows[R.string.details_label_name])
        assertEquals(Formatters.dateTime(item.takenAtEpochSec, clock), rows[R.string.details_label_taken])
        assertEquals(Formatters.dateTime(item.addedAtEpochSec, clock), rows[R.string.details_label_added])
        assertEquals(Formatters.size(item.sizeBytes), rows[R.string.details_label_size])
        assertEquals("4000 × 3000", rows[R.string.details_label_dimensions])
        assertEquals("image/jpeg", rows[R.string.details_label_mime])
        assertEquals("Camera", rows[R.string.details_label_album])
        assertEquals("Apple", rows[R.string.details_label_make])
        assertEquals("iPhone 15", rows[R.string.details_label_model])
        assertEquals("f/1.8", rows[R.string.details_label_f_number])
        assertEquals("1/125 s", rows[R.string.details_label_exposure])
        assertEquals("100", rows[R.string.details_label_iso])
        assertEquals("4.2 mm", rows[R.string.details_label_focal_length])
        assertNull(rows[R.string.details_label_duration])
        assertEquals(listOf(item.uri), reader.requested)
    }

    @Test
    fun aVideoShowsDurationAndNeverReadsExif() = runTest(main.testDispatcher) {
        val item = galleryItem(
            index = 1,
            name = "Clip.mp4",
            type = MediaType.VIDEO,
            durationMs = 65_000,
        )
        val reader = FakeExifReader(summary = ExifSummary("Nope", null, null, null, null, null))
        val viewModel = newViewModel(FakeMediaRepository(listOf(item)), reader)

        viewModel.start(item.uri)
        awaitUntil { !viewModel.state.value.loading }

        val rows = viewModel.state.value.rows.associate { it.label to it.value }
        assertEquals("1:05", rows[R.string.details_label_duration])
        assertTrue(rows.keys.none { it == R.string.details_label_make })
        assertTrue(reader.requested.isEmpty())
    }

    @Test
    fun absentExifAndUnknownDatesAreOmittedRatherThanShownBlank() = runTest(main.testDispatcher) {
        val item = galleryItem(2).copy(
            takenAtEpochSec = 0,
            addedAtEpochSec = 0,
            sizeBytes = 0,
        )
        val viewModel = newViewModel(FakeMediaRepository(listOf(item)), FakeExifReader(summary = null))

        viewModel.start(item.uri)
        awaitUntil { !viewModel.state.value.loading }

        val labels = viewModel.state.value.rows.map { it.label }
        assertFalse(labels.contains(R.string.details_label_taken))
        assertFalse(labels.contains(R.string.details_label_added))
        assertFalse(labels.contains(R.string.details_label_size))
        assertFalse(labels.contains(R.string.details_label_make))
        assertFalse(labels.contains(R.string.details_label_exposure))
    }

    @Test
    fun startingAgainResetsThePreviousRows() = runTest(main.testDispatcher) {
        val first = galleryItem(0, name = "First.jpg")
        val second = galleryItem(1, name = "Second.jpg")
        val viewModel = newViewModel(FakeMediaRepository(listOf(first, second)))

        viewModel.start(first.uri)
        awaitUntil { viewModel.state.value.title == "First.jpg" }

        viewModel.start(second.uri)
        assertTrue(viewModel.state.value.loading)
        assertTrue(viewModel.state.value.rows.isEmpty())
        awaitUntil { viewModel.state.value.title == "Second.jpg" }

        assertEquals(
            "Second.jpg",
            viewModel.state.value.rows.first { it.label == R.string.details_label_name }.value,
        )
    }

    @Test
    fun providerFailureIsRetryableAndNotReportedAsConfirmedMissing() = runTest(main.testDispatcher) {
        val item = galleryItem(3)
        val repository = FakeMediaRepository(listOf(item)).apply { unavailable = true }
        val viewModel = newViewModel(repository)

        viewModel.start(item.uri)
        awaitUntil { viewModel.state.value.unavailable }
        assertTrue(viewModel.state.value.rows.isEmpty())

        repository.unavailable = false
        viewModel.retry()
        awaitUntil { viewModel.state.value.title == item.name }

        assertFalse(viewModel.state.value.unavailable)
        assertTrue(viewModel.state.value.rows.isNotEmpty())
    }

    @Test
    fun aVanishedItemStillProducesAReadableTitleAndNoRows() = runTest(main.testDispatcher) {
        val viewModel = newViewModel(FakeMediaRepository())

        viewModel.start("content://media/external/images/media/99")
        awaitUntil { !viewModel.state.value.loading }

        assertEquals("99", viewModel.state.value.title)
        assertTrue(viewModel.state.value.rows.isEmpty())
    }
}
