package com.crowleysimon.gallery.data

import com.crowleysimon.gallery.domain.Bucket
import com.crowleysimon.gallery.domain.LibraryQuery
import com.crowleysimon.gallery.domain.MediaFilter
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.domain.SortOrder
import com.crowleysimon.gallery.testing.*
import com.crowleysimon.gallery.testing.FakeMediaStoreSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultMediaRepositoryTest {

    @Test
    fun newestMergesBothTypesByTimelineWithAddedAtFallback() {
        val repository = repositoryOf(
            item(1, MediaType.IMAGE, "old.jpg", taken = 100),
            item(2, MediaType.IMAGE, "new.jpg", taken = 300),
            item(3, MediaType.VIDEO, "added-only.mp4", added = 200),
            item(4, MediaType.VIDEO, "middle.mp4", taken = 150),
        )

        val page = repository.page(LibraryQuery(sort = SortOrder.NEWEST), 0, 10)

        assertEquals(
            listOf("new.jpg", "added-only.mp4", "middle.mp4", "old.jpg"),
            page.map { it.name },
        )
    }

    @Test
    fun oldestReversesTheMergedTimeline() {
        val repository = repositoryOf(
            item(1, MediaType.IMAGE, "old.jpg", taken = 100),
            item(2, MediaType.IMAGE, "new.jpg", taken = 300),
            item(3, MediaType.VIDEO, "added-only.mp4", added = 200),
            item(4, MediaType.VIDEO, "middle.mp4", taken = 150),
        )

        val page = repository.page(LibraryQuery(sort = SortOrder.OLDEST), 0, 10)

        assertEquals(
            listOf("old.jpg", "middle.mp4", "added-only.mp4", "new.jpg"),
            page.map { it.name },
        )
    }

    @Test
    fun nameSortIgnoresDatesAndFallsBackToNewest() {
        val repository = repositoryOf(
            item(1, MediaType.IMAGE, "Zebra.jpg", taken = 9_000),
            item(2, MediaType.IMAGE, "apple.jpg", taken = 10),
            item(3, MediaType.VIDEO, "APPLE.JPG", taken = 500),
            item(4, MediaType.VIDEO, "banana.mp4", taken = 1),
        )

        val page = repository.page(LibraryQuery(sort = SortOrder.NAME), 0, 10)

        assertEquals(
            "raw names are ordered before timeline; identical names fall back to newest first",
            listOf(3L, 1L, 2L, 4L),
            page.map { it.id },
        )
    }

    @Test
    fun imagesOnlyFiltersPagesCountsBucketsAndSearch() {
        val repository = repositoryOf(
            item(1, MediaType.IMAGE, "beach.jpg", taken = 300, bucketId = "photos"),
            item(2, MediaType.IMAGE, "mountain.jpg", taken = 200, bucketId = "photos"),
            item(3, MediaType.VIDEO, "beach.mp4", taken = 100, bucketId = "clips"),
        )

        val images = repository.page(LibraryQuery(filter = MediaFilter.IMAGES), 0, 10)
        assertEquals(listOf("beach.jpg", "mountain.jpg"), images.map { it.name })
        assertEquals(2, repository.count(LibraryQuery(filter = MediaFilter.IMAGES)))
        assertEquals(listOf("photos"), repository.buckets(MediaFilter.IMAGES).map { it.id })
        assertEquals(
            listOf("beach.jpg"),
            repository.search("beach", MediaFilter.IMAGES, 10).map { it.name },
        )
    }

    @Test
    fun windowsAcrossTheMergeNeverDuplicateOrSkip() {
        val seed = (1..11).map { index ->
            item(
                id = index.toLong(),
                type = if (index % 2 == 0) MediaType.IMAGE else MediaType.VIDEO,
                name = "item-%02d".format(index),
                taken = 1_000L + index,
            )
        }.shuffled(java.util.Random(7))
        val repository = repositoryOf(*seed.toTypedArray())

        SortOrder.entries.forEach { sort ->
            val query = LibraryQuery(sort = sort)
            val full = repository.page(query, 0, 100)
            assertEquals(11, full.size)
            assertEquals(
                "offset 0 must be the head of the full list",
                full.take(4),
                repository.page(query, 0, 4),
            )

            val walked = mutableListOf<MediaItem>()
            var offset = 0
            while (true) {
                val window = repository.page(query, offset, 4)
                if (window.isEmpty()) break
                walked += window
                offset += 4
            }

            assertEquals("$sort paging changed the sequence", full, walked)
            assertEquals("$sort paging duplicated items", full.size, walked.map { it.uri }.toSet().size)
        }

        val newest = LibraryQuery(sort = SortOrder.NEWEST)
        assertEquals(fullList(repository, newest).drop(4).take(4), repository.page(newest, 4, 4))
        assertTrue(repository.page(newest, 11, 4).isEmpty())
        assertTrue(repository.page(newest, 1_000, 4).isEmpty())
    }

    @Test
    fun windowsAcrossAddedAtFallbackAndSameSecondTiesNeverDuplicateOrSkip() {
        val seed = listOf(
            // A same-second image group larger than the window, with ids whose
            // text order differs from numeric order (10, 11, 12 vs 2, 3, 4).
            item(2, MediaType.IMAGE, "tie-2.jpg", taken = 2_000),
            item(3, MediaType.IMAGE, "tie-3.jpg", taken = 2_000),
            item(4, MediaType.IMAGE, "tie-4.jpg", taken = 2_000),
            item(10, MediaType.IMAGE, "tie-10.jpg", taken = 2_000),
            item(11, MediaType.IMAGE, "tie-11.jpg", taken = 2_000),
            item(12, MediaType.IMAGE, "tie-12.jpg", taken = 2_000),
            item(5, MediaType.VIDEO, "tie-v5.mp4", taken = 2_000),
            item(13, MediaType.VIDEO, "tie-v13.mp4", taken = 2_000),
            // Same-second ties across types and with added-at-only rows.
            item(6, MediaType.IMAGE, "f.jpg", taken = 1_500),
            item(7, MediaType.VIDEO, "g.mp4", taken = 1_500),
            item(14, MediaType.IMAGE, "k.jpg", added = 1_500),
            item(8, MediaType.IMAGE, "d.jpg", added = 1_200),
            item(9, MediaType.VIDEO, "e.mp4", added = 1_200),
            item(1, MediaType.IMAGE, "a.jpg", added = 1_200),
            item(16, MediaType.IMAGE, "j.jpg", taken = 1_100),
            item(15, MediaType.VIDEO, "i.mp4", added = 1_100),
            item(17, MediaType.IMAGE, "m.jpg", taken = 900),
            item(18, MediaType.VIDEO, "n.mp4", taken = 900),
            // NAME ties within and across types.
            item(19, MediaType.IMAGE, "twin.jpg", added = 1_300),
            item(21, MediaType.IMAGE, "Twin.jpg", added = 1_300),
            item(20, MediaType.VIDEO, "TWIN.JPG", added = 1_300),
        ).shuffled(java.util.Random(11))
        val repository = repositoryOf(*seed.toTypedArray())

        SortOrder.entries.forEach { sort ->
            val query = LibraryQuery(sort = sort)
            val full = repository.page(query, 0, 100)
            assertEquals("$sort full list must contain every row", seed.size, full.size)
            assertEquals(
                "$sort full list must not contain duplicates",
                full.size,
                full.map { it.uri }.toSet().size,
            )

            val walked = mutableListOf<MediaItem>()
            var offset = 0
            while (true) {
                val window = repository.page(query, offset, 3)
                if (window.isEmpty()) break
                walked += window
                offset += 3
            }

            assertEquals("$sort paging changed the sequence", full, walked)
            assertEquals(
                "$sort paging skipped or duplicated rows",
                full.map { it.uri },
                walked.map { it.uri },
            )
        }
    }

    @Test
    fun bucketRecencyUsesAddedAtWhenTheNewestRowHasNoCaptureDate() {
        val repository = repositoryOf(
            item(
                1,
                MediaType.IMAGE,
                "trip.jpg",
                taken = 900,
                bucketId = "trips",
                bucketName = "Trips",
            ),
            item(
                2,
                MediaType.VIDEO,
                "new-clip.mp4",
                added = 1_700,
                bucketId = "clips",
                bucketName = "Clips",
            ),
        )

        val buckets = repository.buckets(MediaFilter.ALL)

        assertEquals(
            "addedAt-only buckets sort by their real recency",
            listOf("clips", "trips"),
            buckets.map { it.id },
        )
        assertEquals(1_700L, buckets.first { it.id == "clips" }.latestAtEpochSec)
        assertEquals(900L, buckets.first { it.id == "trips" }.latestAtEpochSec)
    }

    @Test
    fun searchIsCaseInsensitiveBoundedAndFilterAware() {
        val repository = repositoryOf(
            item(1, MediaType.IMAGE, "Beach Day.jpg", taken = 400),
            item(2, MediaType.VIDEO, "beach video.mp4", taken = 300),
            item(3, MediaType.IMAGE, "Mountain.jpg", taken = 200),
            item(4, MediaType.VIDEO, "BEACH old.mp4", taken = 100),
        )

        assertEquals(
            listOf("Beach Day.jpg", "beach video.mp4", "BEACH old.mp4"),
            repository.search("bEaCh", MediaFilter.ALL, 10).map { it.name },
        )
        assertEquals(
            listOf("Beach Day.jpg", "beach video.mp4"),
            repository.search("beach", MediaFilter.ALL, 2).map { it.name },
        )
        assertEquals(
            listOf("beach video.mp4", "BEACH old.mp4"),
            repository.search("beach", MediaFilter.VIDEOS, 10).map { it.name },
        )
        assertEquals(
            listOf("Beach Day.jpg"),
            repository.search("beach", MediaFilter.IMAGES, 10).map { it.name },
        )
        assertTrue(repository.search("beach", MediaFilter.ALL, 0).isEmpty())
        assertTrue(repository.search("   ", MediaFilter.ALL, 10).isEmpty())
    }

    @Test
    fun bucketsMergeCountsAndKeepTheNewerCover() {
        val repository = repositoryOf(
            item(10, MediaType.IMAGE, "trip-a.jpg", taken = 900, bucketId = "trips", bucketName = "Trips"),
            item(11, MediaType.IMAGE, "trip-b.jpg", taken = 800, bucketId = "trips", bucketName = "Trips"),
            item(99, MediaType.VIDEO, "trip-video-a.mp4", taken = 700, bucketId = "trips", bucketName = "Trips"),
            item(100, MediaType.VIDEO, "trip-video-b.mp4", taken = 600, bucketId = "trips", bucketName = "Trips"),
            item(20, MediaType.IMAGE, "screen.jpg", taken = 500, bucketId = "screens", bucketName = "Screens"),
            item(30, MediaType.VIDEO, "clip.mp4", taken = 950, bucketId = "clips", bucketName = "Clips"),
        )

        val merged = repository.buckets(MediaFilter.ALL)

        assertEquals(listOf("clips", "trips", "screens"), merged.map { it.id })
        assertEquals(
            Bucket(
                id = "trips",
                name = "Trips",
                count = 4,
                coverUri = "content://media/external/images/media/11",
                latestAtEpochSec = 900,
            ),
            merged.first { it.id == "trips" },
        )

        val videos = repository.buckets(MediaFilter.VIDEOS)
        assertEquals(listOf("clips", "trips"), videos.map { it.id })
        assertEquals(
            Bucket(
                id = "trips",
                name = "Trips",
                count = 2,
                coverUri = "content://media/external/video/media/100",
                latestAtEpochSec = 700,
            ),
            videos.first { it.id == "trips" },
        )
    }

    @Test
    fun bucketIdScopesPagesAndCounts() {
        val repository = repositoryOf(
            item(1, MediaType.IMAGE, "a-one.jpg", taken = 300, bucketId = "a", bucketName = "A"),
            item(2, MediaType.VIDEO, "a-two.mp4", taken = 200, bucketId = "a", bucketName = "A"),
            item(3, MediaType.IMAGE, "b-one.jpg", taken = 100, bucketId = "b", bucketName = "B"),
        )
        val query = LibraryQuery(sort = SortOrder.NEWEST, bucketId = "a")

        assertEquals(listOf("a-one.jpg", "a-two.mp4"), repository.page(query, 0, 10).map { it.name })
        assertEquals(2, repository.count(query))
        assertEquals(1, repository.count(query.copy(filter = MediaFilter.IMAGES)))
        assertTrue(repository.page(query, 2, 10).isEmpty())
    }

    @Test
    fun itemLookupUsesContentUrisAndItemsPreserveInputOrder() {
        val image = item(1, MediaType.IMAGE, "photo.jpg")
        val video = item(2, MediaType.VIDEO, "clip.mp4")
        val repository = repositoryOf(image, video)

        assertEquals(image, repository.item(image.uri))
        assertEquals(video, repository.item(video.uri))
        assertNull(repository.item("content://media/external/images/media/999"))
        assertNull(repository.item("not-a-content-uri"))

        assertEquals(
            listOf(video, image),
            repository.items(listOf(video.uri, "missing", image.uri)),
        )
    }

    @Test
    fun countFiltersAndSumsBothTypes() {
        val repository = repositoryOf(
            item(1, MediaType.IMAGE, "one.jpg", bucketId = "a"),
            item(2, MediaType.IMAGE, "two.jpg", bucketId = "b"),
            item(3, MediaType.VIDEO, "three.mp4", bucketId = "a"),
        )

        assertEquals(3, repository.count(LibraryQuery()))
        assertEquals(2, repository.count(LibraryQuery(filter = MediaFilter.IMAGES)))
        assertEquals(1, repository.count(LibraryQuery(filter = MediaFilter.VIDEOS)))
        assertEquals(2, repository.count(LibraryQuery(bucketId = "a")))
        assertEquals(0, repository.count(LibraryQuery(bucketId = "missing")))
    }

    @Test
    fun changesDebounceABurstToOneEmission() = runTest {
        val source = FakeMediaStoreSource(listOf(item(1, MediaType.IMAGE, "photo.jpg")))
        val repository = DefaultMediaRepository(source)
        val seen = mutableListOf<Unit>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            repository.changes.collect { seen += it }
        }
        runCurrent()

        source.emitChanges(3)
        runCurrent()
        assertEquals(0, seen.size)

        advanceTimeBy(199)
        runCurrent()
        assertEquals(0, seen.size)

        advanceTimeBy(1)
        runCurrent()
        assertEquals(1, seen.size)

        advanceTimeBy(10_000)
        runCurrent()
        assertEquals(1, seen.size)

        source.emitChange()
        advanceTimeBy(200)
        runCurrent()
        assertEquals(2, seen.size)

        job.cancel()
    }

    private fun fullList(repository: MediaRepository, query: LibraryQuery): List<MediaItem> =
        repository.page(query, 0, 100)

    private fun repositoryOf(vararg items: MediaItem): DefaultMediaRepository =
        DefaultMediaRepository(FakeMediaStoreSource(items.toList()))

    private fun item(
        id: Long,
        type: MediaType,
        name: String,
        taken: Long = 0,
        added: Long = 0,
        bucketId: String = "bucket-$id",
        bucketName: String = "Bucket $id",
    ): MediaItem = MediaItem(
        id = id,
        uri = when (type) {
            MediaType.IMAGE -> "content://media/external/images/media/$id"
            MediaType.VIDEO -> "content://media/external/video/media/$id"
        },
        type = type,
        name = name,
        sizeBytes = 1_000,
        width = 100,
        height = 100,
        durationMs = if (type == MediaType.VIDEO) 5_000 else 0,
        takenAtEpochSec = taken,
        addedAtEpochSec = added,
        bucketId = bucketId,
        bucketName = bucketName,
        mimeType = if (type == MediaType.IMAGE) "image/jpeg" else "video/mp4",
    )
}
