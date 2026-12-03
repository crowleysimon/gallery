package com.crowleysimon.gallery.data

import com.crowleysimon.gallery.domain.LibraryQuery
import com.crowleysimon.gallery.domain.MediaType
import java.nio.charset.StandardCharsets
import java.util.Base64

data class ExternalViewerMeta(
    val type: MediaType,
    val mimeType: String = "",
    val displayName: String = "",
)

/**
 * The raw description of the sequence a viewer was opened from.
 *
 * The raw form is the only field because it is what [com.crowleysimon.gallery.ui.nav.Screen.Viewer]
 * round-trips through the navigator. Sort and filter deliberately stay out of
 * it: photos and album sequences read the grid's current settings when the
 * viewer starts, exactly like the grid itself.
 */
data class ViewerSource(val raw: String) {
    /** True when the viewer was opened for a single external URI via ACTION_VIEW. */
    val isExternal: Boolean
        get() = externalMeta() != null

    /** Photos/albums resolve to a windowed [LibraryQuery]; the other forms do not. */
    fun query(): LibraryQuery? = when {
        raw == PHOTOS -> LibraryQuery()
        raw.startsWith(ALBUM_PREFIX) -> {
            decode(raw.removePrefix(ALBUM_PREFIX))?.let { LibraryQuery(bucketId = it) }
        }
        else -> null
    }

    /** The decoded text for a search sequence, null for every other form. */
    fun searchText(): String? = when {
        raw.startsWith(SEARCH_PREFIX) -> decode(raw.removePrefix(SEARCH_PREFIX))
        else -> null
    }

    /** Metadata for an external ACTION_VIEW item, null for library sequences. */
    fun externalMeta(): ExternalViewerMeta? {
        if (!raw.startsWith(EXTERNAL_PREFIX)) return null
        val parts = raw.removePrefix(EXTERNAL_PREFIX).split(':')
        val type = when (parts.firstOrNull()) {
            EXTERNAL_IMAGE_TOKEN -> MediaType.IMAGE
            EXTERNAL_VIDEO_TOKEN -> MediaType.VIDEO
            else -> return null
        }
        return when (parts.size) {
            1 -> ExternalViewerMeta(type = type)
            3 -> {
                val mimeType = decodeOptional(parts[1]) ?: return null
                val displayName = decodeOptional(parts[2]) ?: return null
                ExternalViewerMeta(
                    type = type,
                    mimeType = mimeType,
                    displayName = displayName,
                )
            }
            else -> null
        }
    }

    companion object {
        private const val PHOTOS = "photos"
        private const val FAVORITES = "favorites"
        private const val ALBUM_PREFIX = "album:"
        private const val SEARCH_PREFIX = "search:"
        private const val EXTERNAL_PREFIX = "external:"
        private const val EXTERNAL_IMAGE_TOKEN = "image"
        private const val EXTERNAL_VIDEO_TOKEN = "video"

        fun photos(): ViewerSource = ViewerSource(PHOTOS)

        fun album(bucketId: String): ViewerSource = ViewerSource(ALBUM_PREFIX + encode(bucketId))

        fun favorites(): ViewerSource = ViewerSource(FAVORITES)

        fun search(text: String): ViewerSource = ViewerSource(SEARCH_PREFIX + encode(text))

        fun external(
            type: MediaType,
            mimeType: String = "",
            displayName: String = "",
        ): ViewerSource {
            val token = if (type == MediaType.VIDEO) EXTERNAL_VIDEO_TOKEN else EXTERNAL_IMAGE_TOKEN
            return if (mimeType.isEmpty() && displayName.isEmpty()) {
                ViewerSource("$EXTERNAL_PREFIX$token")
            } else {
                ViewerSource("$EXTERNAL_PREFIX$token:${encode(mimeType)}:${encode(displayName)}")
            }
        }

        /**
         * Rebuilds a source from its saved raw form. Unknown or malformed raws
         * degrade to the whole photos sequence rather than leaving the viewer
         * without a sequence to walk.
         */
        fun parse(raw: String): ViewerSource = when {
            raw == PHOTOS -> photos()
            raw == FAVORITES -> favorites()
            raw.startsWith(ALBUM_PREFIX) -> {
                val bucketId = decode(raw.removePrefix(ALBUM_PREFIX))
                if (bucketId.isNullOrEmpty()) photos() else album(bucketId)
            }
            raw.startsWith(SEARCH_PREFIX) -> {
                val text = decode(raw.removePrefix(SEARCH_PREFIX))
                if (text.isNullOrEmpty()) photos() else search(text)
            }
            raw.startsWith(EXTERNAL_PREFIX) -> {
                val candidate = ViewerSource(raw)
                if (candidate.externalMeta() != null) candidate else photos()
            }
            else -> photos()
        }

        private fun encode(value: String): String =
            Base64.getUrlEncoder().withoutPadding()
                .encodeToString(value.toByteArray(StandardCharsets.UTF_8))

        private fun decode(value: String): String? {
            if (value.isEmpty()) return null
            return runCatching {
                String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8)
            }.getOrNull()?.takeIf { it.isNotEmpty() }
        }

        private fun decodeOptional(value: String): String? {
            if (value.isEmpty()) return ""
            return runCatching {
                String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8)
            }.getOrNull()
        }
    }
}
