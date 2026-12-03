package com.crowleysimon.gallery.data

import androidx.core.net.toUri

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import com.crowleysimon.gallery.R

/**
 * Shares MediaStore content URIs directly. There is deliberately no
 * FileProvider: the system chooser gets read-granted content:// URIs, which is
 * both cheaper and preserves the original item.
 */
object MediaSharer {
    fun intentFor(uris: List<String>, mimeType: String = "*/*"): Intent {
        val parsed = uris.map { it.toUri() }
        val intent = Intent(
            if (parsed.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE,
        ).apply {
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

        val clip = ClipData.newRawUri("media", parsed.first())
        parsed.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
        intent.clipData = clip
        return intent
    }

    /**
     * The chooser type. Mixed content (or a URI whose type cannot be resolved)
     * is shared as an any-type wildcard rather than lying about the first
     * item's type.
     */
    fun mimeType(context: Context, uris: List<String>): String {
        if (uris.isEmpty()) return "*/*"
        val types = uris.map { context.contentResolver.getType(it.toUri()) }
        if (types.any { it == null }) return "*/*"
        return types.filterNotNull().distinct().singleOrNull() ?: "*/*"
    }

    fun share(context: Context, uris: List<String>) {
        if (uris.isEmpty()) return
        val intent = intentFor(uris, mimeType(context, uris))
        try {
            context.startActivity(
                Intent.createChooser(intent, context.getString(R.string.share_with)),
            )
        } catch (_: ActivityNotFoundException) {
            // No chooser target on this build; the hint is not a crash path.
        }
    }
}
