package com.crowleysimon.gallery.data

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.crowleysimon.gallery.R
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID

/** Content URIs retain their provider grants; file inputs are staged privately. */
object MediaSharer {
    /**
     * Builds a self-contained share intent. Successfully returned intents own
     * their staged files: deleting them now could revoke a receiver's read.
     */
    fun intentFor(context: Context, uris: List<String>, mimeType: String = "*/*"): Intent =
        prepare(context, uris, mimeType).intent

    internal fun prepare(
        context: Context,
        uris: List<String>,
        mimeType: String = "*/*",
        uriForFile: (Context, String, File) -> Uri = FileProvider::getUriForFile,
        openInput: (Uri) -> InputStream? = { context.contentResolver.openInputStream(it) },
    ): PreparedShare {
        val staged = mutableListOf<File>()
        try {
            val parsed = uris.map { shareableUri(context, it, staged, uriForFile, openInput) }
            val intent = Intent(
                if (parsed.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE,
            ).apply {
                type = mimeType
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            if (parsed.isEmpty()) return PreparedShare(intent, staged)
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
            return PreparedShare(intent, staged)
        } catch (error: Throwable) {
            // No receiver obtained a grant: earlier members and this partial
            // file are all artifacts of this attempt, not the user's media.
            staged.asReversed().forEach(File::delete)
            throw error
        }
    }

    /** Only the dedicated gallery_share cache directory is provider-readable. */
    internal fun shareableUri(
        context: Context,
        raw: String,
        stagedFiles: MutableList<File> = mutableListOf(),
        uriForFile: (Context, String, File) -> Uri = FileProvider::getUriForFile,
        openInput: (Uri) -> InputStream? = { context.contentResolver.openInputStream(it) },
    ): Uri {
        val parsed = raw.toUri()
        if (parsed.scheme != "file") return parsed
        // Accept both canonical file:/ paths and the file:// form emitted by
        // legacy media rows, while handing ContentResolver a normal file Uri.
        val uri = Uri.fromFile(File(parsed.path ?: throw IllegalArgumentException("File URI lacks a path")))
        val directory = File(context.cacheDir, "gallery_share").apply {
            if (!isDirectory && !mkdirs()) throw IOException("Cannot create share staging")
        }
        val extension = uri.lastPathSegment?.substringAfterLast('.', "")?.let {
            it.filter(Char::isLetterOrDigit).take(10)
        }.orEmpty()
        val suffix = if (extension.isEmpty()) "" else ".$extension"
        val staged = File(directory, UUID.randomUUID().toString() + suffix)
        if (!staged.createNewFile()) throw IOException("Share staging destination already exists")
        stagedFiles += staged
        try {
            val input = openInput(uri)
                ?: throw IllegalArgumentException("Cannot read shared file")
            input.use { source -> staged.outputStream().use { source.copyTo(it) } }
            return uriForFile(context, "${context.packageName}.gallery-share", staged)
        } catch (error: Throwable) {
            staged.delete()
            stagedFiles.remove(staged)
            throw error
        }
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

    fun share(
        context: Context,
        uris: List<String>,
        uriForFile: (Context, String, File) -> Uri = FileProvider::getUriForFile,
    ) {
        if (uris.isEmpty()) return
        var prepared: PreparedShare? = null
        try {
            prepared = prepare(context, uris, mimeType(context, uris), uriForFile)
            context.startActivity(Intent.createChooser(prepared.intent, context.getString(R.string.share_with)))
        } catch (_: Exception) {
            // Failed staging and unavailable/cancelled Activity launches never
            // handed these files to an outside receiver, and keep the viewer open.
            prepared?.stagedFiles?.asReversed()?.forEach(File::delete)
        }
        // On success, ownership is delegated to the chooser and its receiver.
        // Do not eagerly delete a live grant. Ordinary cache eviction and OS
        // cache pressure provide the later bounded storage policy.
    }

    internal data class PreparedShare(val intent: Intent, val stagedFiles: List<File>)
}
