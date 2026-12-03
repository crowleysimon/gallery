package com.crowleysimon.gallery.data

import androidx.core.net.toUri

import android.content.Context
import androidx.exifinterface.media.ExifInterface
import com.crowleysimon.gallery.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * The camera details worth showing. Values are display-ready strings; GPS is
 * deliberately never read.
 */
data class ExifSummary(
    val make: String?,
    val model: String?,
    val fNumber: String?,
    val exposure: String?,
    val iso: String?,
    val focalLength: String?,
)

interface ExifReader {
    suspend fun read(uri: String): ExifSummary?
}

class AndroidExifReader @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ExifReader {
    @Suppress("DEPRECATION")
    override suspend fun read(uri: String): ExifSummary? = withContext(ioDispatcher) {
        try {
            context.contentResolver.openInputStream(uri.toUri())?.use { stream ->
                val exif = ExifInterface(stream)
                val iso = exif.getAttributeInt(
                    ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
                    0,
                ).takeIf { it > 0 } ?: exif.getAttributeInt(
                    ExifInterface.TAG_ISO_SPEED_RATINGS,
                    0,
                )
                val summary = ExifSummary(
                    make = exif.text(ExifInterface.TAG_MAKE),
                    model = exif.text(ExifInterface.TAG_MODEL),
                    fNumber = ExifFormat.fNumber(
                        exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, Double.NaN),
                    ),
                    exposure = ExifFormat.exposure(
                        exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, Double.NaN),
                    ),
                    iso = ExifFormat.iso(iso),
                    focalLength = ExifFormat.focalLength(
                        exif.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, Double.NaN),
                    ),
                )
                summary.takeIf {
                    it.make != null || it.model != null || it.fNumber != null ||
                        it.exposure != null || it.iso != null || it.focalLength != null
                }
            }
        } catch (_: Exception) {
            // Missing row, unreadable file, or a provider failure: Details is
            // still useful from MediaStore alone.
            null
        }
    }

    private fun ExifInterface.text(tag: String): String? =
        getAttribute(tag)?.trim()?.takeIf { it.isNotEmpty() }
}

/** Pure display formatting, kept separate so the rules are JVM-testable. */
internal object ExifFormat {
    fun fNumber(value: Double?): String? {
        val valid = value?.takeIf { it.isFinite() && it > 0 } ?: return null
        return "f/" + String.format(Locale.US, "%.1f", valid)
    }

    fun exposure(seconds: Double?): String? {
        val valid = seconds?.takeIf { it.isFinite() && it > 0 } ?: return null
        if (valid < 1.0) {
            val denominator = (1.0 / valid).roundToInt().coerceAtLeast(1)
            return "1/$denominator s"
        }
        val rounded = (valid * 10.0).roundToInt() / 10.0
        return if (rounded == rounded.toLong().toDouble()) {
            "${rounded.toLong()} s"
        } else {
            String.format(Locale.US, "%.1f s", rounded)
        }
    }

    fun iso(value: Int?): String? = value?.takeIf { it > 0 }?.toString()

    fun focalLength(millimetres: Double?): String? {
        val valid = millimetres?.takeIf { it.isFinite() && it > 0 } ?: return null
        return String.format(Locale.US, "%.1f mm", valid)
    }
}
