package com.crowleysimon.gallery.ui.nav

import com.crowleysimon.gallery.data.ViewerSource
import java.nio.charset.StandardCharsets
import java.util.Base64

enum class RootTab { PHOTOS, ALBUMS, FAVORITES }

sealed interface Screen {
    fun saveKey(): String

    data class Root(val tab: RootTab) : Screen {
        override fun saveKey(): String = "root:${tab.name.lowercase()}"
    }

    data class Album(
        val bucketId: String,
        val bucketName: String? = null,
    ) : Screen {
        override fun saveKey(): String {
            val base = "album:${enc(bucketId)}"
            return if (bucketName == null) base else "$base:${enc(bucketName)}"
        }
    }

    data class Viewer(
        val uri: String,
        val source: ViewerSource,
        val autoplayVideo: Boolean = false,
        val startSlideshow: Boolean = false,
    ) : Screen {
        override fun saveKey(): String {
            val base = "viewer:${enc(uri)}:${enc(source.raw)}"
            val tokens = buildList {
                if (autoplayVideo) add(PLAY)
                if (startSlideshow) add(SLIDESHOW)
            }
            return if (tokens.isEmpty()) base else "$base:${tokens.joinToString(":")}"
        }
    }

    data object Search : Screen {
        override fun saveKey(): String = "search"
    }

    data class Details(val uri: String) : Screen {
        override fun saveKey(): String = "details:${enc(uri)}"
    }

    data class Actions(val source: ActionsSource) : Screen {
        override fun saveKey(): String = "actions:${enc(source.encode())}"
    }

    data object SortFilter : Screen {
        override fun saveKey(): String = "sort-filter"
    }

    data object Settings : Screen {
        override fun saveKey(): String = "settings"
    }

    data object Permission : Screen {
        override fun saveKey(): String = "permission"
    }
}

private fun enc(value: String): String =
    Base64.getUrlEncoder().withoutPadding()
        .encodeToString(value.toByteArray(StandardCharsets.UTF_8))

private fun dec(value: String): String =
    String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8)

private const val PLAY = "play"
private const val SLIDESHOW = "slideshow"

fun screenForKey(key: String): Screen? = when {
    key == "search" -> Screen.Search
    key == "sort-filter" -> Screen.SortFilter
    key == "settings" -> Screen.Settings
    key == "permission" -> Screen.Permission
    key.startsWith("root:") -> {
        val name = key.removePrefix("root:")
        RootTab.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }?.let(Screen::Root)
    }
    key.startsWith("album:") -> {
        val parts = key.removePrefix("album:").split(':')
        if (parts.isEmpty() || parts[0].isEmpty() || parts.size > 2) return null
        runCatching {
            Screen.Album(
                bucketId = dec(parts[0]),
                bucketName = parts.getOrNull(1)?.takeIf { it.isNotEmpty() }?.let(::dec),
            )
        }.getOrNull()
    }
    key.startsWith("viewer:") -> {
        val parts = key.removePrefix("viewer:").split(':')
        if (parts.size !in 2..4) return null
        val tokens = parts.drop(2)
        // Each launch mode may appear at most once, only known tokens are
        // accepted, and autoplay and slideshow are mutually exclusive media
        // modes (a slideshow is photos-only; autoplay is video-only).
        if (tokens.any { it != PLAY && it != SLIDESHOW }) return null
        if (tokens.distinct().size != tokens.size) return null
        if (tokens.size > 1) return null
        runCatching {
            Screen.Viewer(
                uri = dec(parts[0]),
                source = ViewerSource(dec(parts[1])),
                autoplayVideo = PLAY in tokens,
                startSlideshow = SLIDESHOW in tokens,
            )
        }.getOrNull()
    }
    key.startsWith("details:") -> {
        val encoded = key.removePrefix("details:")
        if (encoded.isEmpty()) return null
        runCatching { Screen.Details(dec(encoded)) }.getOrNull()
    }
    key.startsWith("actions:") -> {
        val encoded = key.removePrefix("actions:")
        if (encoded.isEmpty()) return null
        runCatching { dec(encoded) }.getOrNull()?.let(ActionsSource::decode)?.let(Screen::Actions)
    }
    else -> null
}
