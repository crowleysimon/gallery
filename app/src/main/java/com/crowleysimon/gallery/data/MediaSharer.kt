package com.crowleysimon.gallery.data

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.crowleysimon.gallery.R
import java.io.File
import java.util.UUID

/** Content URIs retain their provider grants; file inputs are staged privately. */
object MediaSharer {
    fun intentFor(context: Context, uris: List<String>, mimeType: String = "*/*"): Intent {
        val parsed = uris.map { shareableUri(context, it) }
        val intent = Intent(if (parsed.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).apply {
            type = mimeType
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (parsed.isEmpty()) return intent
        if (parsed.size == 1) {
            @Suppress("DEPRECATION")
            intent.putExtra(Intent.EXTRA_STREAM, parsed.first())
        } else {
            @Suppress("DEPRECATION")
            intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(parsed))
        }
        intent.clipData = ClipData.newRawUri("media", parsed.first()).apply {
            parsed.drop(1).forEach { addItem(ClipData.Item(it)) }
        }
        return intent
    }

    /** Only the dedicated gallery_share cache directory is provider-readable. */
    internal fun shareableUri(context: Context, raw: String): Uri {
        val uri = raw.toUri()
        if (uri.scheme != "file") return uri
        val directory = File(context.cacheDir, "gallery_share").apply { mkdirs() }
        val extension = uri.lastPathSegment?.substringAfterLast('.', "")?.let {
            it.filter(Char::isLetterOrDigit).take(10)
        }.orEmpty()
        val suffix = if (extension.isEmpty()) "" else ".$extension"
        val staged = File(directory, UUID.randomUUID().toString() + suffix)
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalArgumentException("Cannot read shared file")
        input.use { source -> staged.outputStream().use { source.copyTo(it) } }
        return FileProvider.getUriForFile(context, "${context.packageName}.gallery-share", staged)
    }

    fun mimeType(context: Context, uris: List<String>): String {
        if (uris.isEmpty()) return "*/*"
        val types = uris.map { raw ->
            val uri = raw.toUri()
            context.contentResolver.getType(uri) ?: if (uri.scheme != "file") null else when (File(uri.path.orEmpty()).extension.lowercase()) {
                "jpg", "jpeg" -> "image/jpeg"
                "png" -> "image/png"
                "gif" -> "image/gif"
                "mp4" -> "video/mp4"
                "webm" -> "video/webm"
                else -> null
            }
        }
        if (types.any { it == null }) return "*/*"
        return types.filterNotNull().distinct().singleOrNull() ?: "*/*"
    }

    fun share(context: Context, uris: List<String>) {
        if (uris.isEmpty()) return
        val intent = intentFor(context, uris, mimeType(context, uris))
        try {
            context.startActivity(Intent.createChooser(intent, context.getString(R.string.share_with)))
        } catch (_: ActivityNotFoundException) {
            // Devices without a share target keep the viewer open.
        }
    }
}
