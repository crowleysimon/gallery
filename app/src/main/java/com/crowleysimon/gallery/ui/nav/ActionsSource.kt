package com.crowleysimon.gallery.ui.nav

import com.crowleysimon.gallery.data.ViewerSource
import java.nio.charset.StandardCharsets
import java.util.Base64

/**
 * The media an Actions menu acts on. URIs are individually URL-safe base64
 * encoded and comma-joined so the route survives process death without relying
 * on commas being absent from a content URI.
 *
 * [allowSelect] is encoded as an optional leading marker, so old saved routes
 * (no marker) still decode with the Photos behaviour and still offer Select.
 * [viewerSource] is encoded as another optional marker; old routes decode to the
 * photos sequence, matching how a grid without an explicit source behaved.
 * [allowSortFilter] is a third optional marker: Favorites fixes its order to
 * favorited time and therefore hides the otherwise-dead Sort & filter row.
 *
 * An empty [uris] list is the empty-library menu. It has its own body marker so
 * a saved route can reopen the global-only menu after process death.
 */
data class ActionsSource(
    val uris: List<String>,
    val allowSelect: Boolean = true,
    val viewerSource: ViewerSource = ViewerSource.photos(),
    val allowSortFilter: Boolean = true,
) {
    fun encode(): String {
        val body = if (uris.isEmpty()) {
            EMPTY_BODY
        } else {
            uris.joinToString(",") { encode(it) }
        }
        val noSelect = if (allowSelect) "" else NO_SELECT_PREFIX
        val noSortFilter = if (allowSortFilter) "" else NO_SORT_FILTER_PREFIX
        val source = if (viewerSource == ViewerSource.photos()) {
            ""
        } else {
            SOURCE_PREFIX + encode(viewerSource.raw) + SOURCE_PREFIX
        }
        return noSelect + noSortFilter + source + body
    }

    companion object {
        private const val NO_SELECT_PREFIX = "~"
        private const val NO_SORT_FILTER_PREFIX = "@"
        private const val SOURCE_PREFIX = "!"
        private const val EMPTY_BODY = "."

        fun decode(value: String): ActionsSource? {
            if (value.isEmpty()) return null
            var rest = value

            val allowSelect = !rest.startsWith(NO_SELECT_PREFIX)
            if (!allowSelect) rest = rest.removePrefix(NO_SELECT_PREFIX)

            val allowSortFilter = !rest.startsWith(NO_SORT_FILTER_PREFIX)
            if (!allowSortFilter) rest = rest.removePrefix(NO_SORT_FILTER_PREFIX)

            var viewerSource = ViewerSource.photos()
            if (rest.startsWith(SOURCE_PREFIX)) {
                val end = rest.indexOf(SOURCE_PREFIX, startIndex = 1)
                if (end <= 1) return null
                val raw = decodeValue(rest.substring(1, end)) ?: return null
                val parsed = ViewerSource.parse(raw)
                if (parsed.raw != raw) return null
                viewerSource = parsed
                rest = rest.substring(end + 1)
            }

            if (rest.isEmpty()) return null
            if (rest == EMPTY_BODY) {
                return ActionsSource(
                    uris = emptyList(),
                    allowSelect = allowSelect,
                    viewerSource = viewerSource,
                    allowSortFilter = allowSortFilter,
                )
            }
            val uris = rest.split(',').map { part ->
                if (part.isEmpty()) return null
                decodeValue(part) ?: return null
            }
            if (uris.isEmpty()) return null
            return ActionsSource(uris, allowSelect, viewerSource, allowSortFilter)
        }

        private fun decodeValue(part: String): String? =
            runCatching { String(Base64.getUrlDecoder().decode(part), StandardCharsets.UTF_8) }
                .getOrNull()
                ?.takeIf { it.isNotEmpty() }

        private fun encode(value: String): String =
            Base64.getUrlEncoder().withoutPadding()
                .encodeToString(value.toByteArray(StandardCharsets.UTF_8))
    }
}
