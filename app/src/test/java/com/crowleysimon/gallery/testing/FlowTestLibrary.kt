package com.crowleysimon.gallery.testing

import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaType

/**
 * The singleton fake library a flow test boots with.
 *
 * The Hilt test modules provide exactly these instances. A rule replaces them
 * before `MainActivity` launches (the Compose rule starts the activity during
 * rule application, before `@Before`), so the first Photos page already sees
 * the seeded library instead of a racing empty frame.
 */
object FlowTestLibrary {
    @Volatile
    var source = FakeMediaStoreSource()

    @Volatile
    var videoPlayers = FakeVideoPlayerFactory()

    fun reset(seed: List<MediaItem> = defaultSeed()) {
        source = FakeMediaStoreSource(seed)
        videoPlayers = FakeVideoPlayerFactory()
    }

    /**
     * Newest first: index 0 is the first tile and the first viewer item.
     * Names are unique so a search or viewer assertion names one row and no
     * other screen can satisfy it.
     */
    fun defaultSeed(): List<MediaItem> = listOf(
        galleryItem(0, name = "alpaca.jpg"),
        galleryItem(1, name = "banana.jpg"),
        galleryItem(2, name = "cactus.jpg"),
        galleryItem(3, name = "dolphin.jpg"),
        galleryItem(4, name = "eagle.jpg"),
        galleryItem(
            5,
            name = "flamingo.mp4",
            type = MediaType.VIDEO,
            durationMs = 65_000,
        ),
        galleryItem(
            6,
            name = "giraffe.jpg",
            bucketId = "screenshots",
            bucketName = "Screenshots",
        ),
        galleryItem(
            7,
            name = "unicorn.jpg",
            bucketId = "screenshots",
            bucketName = "Screenshots",
        ),
    )

    /** The item at [index] in the newest-first Photos sequence. */
    fun item(index: Int): MediaItem = defaultSeed()[index]
}
