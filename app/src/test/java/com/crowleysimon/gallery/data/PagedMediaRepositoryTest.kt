package com.crowleysimon.gallery.data

import com.crowleysimon.gallery.domain.LibraryQuery
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.domain.SortOrder
import com.crowleysimon.gallery.testing.FakeMediaStoreSource
import com.crowleysimon.gallery.testing.galleryItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PagedMediaRepositoryTest {
    @Test
    fun mixedTypePagesVisitEveryItemOnceWithBoundedRowsPerPage() {
        val seed = (0 until 401).map { index ->
            galleryItem(index, name = "%04d.jpg".format(if (index % 2 == 0) 400 - index else index),
                type = if (index % 2 == 0) MediaType.IMAGE else MediaType.VIDEO)
        }
        val source = FakeMediaStoreSource(seed)
        val repository = DefaultMediaRepository(source)
        for (sort in SortOrder.entries) {
            val query = LibraryQuery(sort = sort)
            source.rowsRead.set(0)
            val result = mutableListOf<MediaItem>()
            var after: MediaItem? = null
            while (true) {
                val page = repository.pageAfter(query, after, 23) as MediaResult.Found
                assertEquals(minOf(23, 401 - result.size), page.value.size)
                assertTrue(
                    "Merged candidates are bounded by two source limits",
                    source.rowsRead.getAndSet(0) in 0..page.value.size * 2,
                )
                result += page.value
                after = page.value.lastOrNull()
                if (page.value.size < 23) break
            }
            assertEquals(401, result.size)
            assertEquals(seed.map { it.uri }.toSet(), result.map { it.uri }.toSet())
            assertEquals(result, result.sortedWith(com.crowleysimon.gallery.domain.MediaOrder.comparator(sort)))
        }
    }
}
