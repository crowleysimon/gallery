package com.crowleysimon.gallery

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.crowleysimon.gallery.data.ViewerSource
import com.crowleysimon.gallery.domain.MediaType
import com.crowleysimon.gallery.ui.nav.Screen

/**
 * Parses an incoming [Intent.ACTION_VIEW] intent for a single external image or
 * video URI (for example a `FileProvider` `content://` URI from sibling apps
 * like Files, a MediaStore URI, or a `file://` URI).
 *
 * Returns `null` for non-VIEW intents, missing/unsupported URIs, or non-media
 * MIME types so the caller can fall back cleanly to the library root.
 */
internal fun parseExternalViewIntent(
    intent: Intent?,
    contentResolver: ContentResolver,
): Screen.Viewer? = parseExternalViewIntent(
    intent = intent,
    resolveMimeType = { uri ->
        runCatching { contentResolver.getType(uri) }.getOrNull()
    },
    resolveDisplayName = { uri ->
        if (uri.scheme.equals("content", ignoreCase = true)) {
            runCatching {
                contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
            }.getOrNull()
        } else {
            null
        }
    },
)

internal fun parseExternalViewIntent(
    intent: Intent?,
    resolveMimeType: (Uri) -> String? = { null },
    resolveDisplayName: (Uri) -> String? = { null },
): Screen.Viewer? {
    if (intent?.action != Intent.ACTION_VIEW) return null
    val uri = intent.data ?: return null
    val scheme = uri.scheme?.lowercase()
    if (scheme != "content" && scheme != "file") return null

    val uriString = uri.toString()
    if (uriString.isBlank()) return null

    val mimeType = intent.type.usableMimeType()
        ?: resolveMimeType(uri).usableMimeType()
        ?: inferMimeTypeFromUri(uri)
        ?: return null

    val mediaType = when {
        mimeType.startsWith("image/", ignoreCase = true) -> MediaType.IMAGE
        mimeType.startsWith("video/", ignoreCase = true) -> MediaType.VIDEO
        else -> return null
    }

    val displayName = resolveDisplayName(uri)
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?: uri.lastPathSegment
            ?.substringAfterLast('/')
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        ?: ""

    return Screen.Viewer(
        uri = uriString,
        source = ViewerSource.external(
            type = mediaType,
            mimeType = mimeType,
            displayName = displayName,
        ),
        autoplayVideo = mediaType == MediaType.VIDEO,
    )
}

private fun String?.usableMimeType(): String? =
    this?.trim()?.takeIf { it.isNotEmpty() && it != "*/*" }

private fun inferMimeTypeFromUri(uri: Uri): String? {
    val candidate = uri.lastPathSegment ?: uri.path ?: return null
    val ext = candidate.substringAfterLast('.', "").lowercase()
    if (ext.isEmpty()) return null
    return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        ?: FALLBACK_MIME_TYPES[ext]
}

private val FALLBACK_MIME_TYPES = mapOf(
    "jpg" to "image/jpeg",
    "jpeg" to "image/jpeg",
    "png" to "image/png",
    "webp" to "image/webp",
    "gif" to "image/gif",
    "bmp" to "image/bmp",
    "heic" to "image/heic",
    "heif" to "image/heif",
    "avif" to "image/avif",
    "mp4" to "video/mp4",
    "m4v" to "video/mp4",
    "mkv" to "video/x-matroska",
    "webm" to "video/webm",
    "mov" to "video/quicktime",
    "3gp" to "video/3gpp",
    "avi" to "video/x-msvideo",
)
