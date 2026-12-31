package com.crowleysimon.gallery.ui.screens.details

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crowleysimon.gallery.R
import com.crowleysimon.gallery.data.ExifReader
import com.crowleysimon.gallery.data.ExifSummary
import com.crowleysimon.gallery.data.MediaRepository
import com.crowleysimon.gallery.data.MediaResult
import com.crowleysimon.gallery.di.IoDispatcher
import com.crowleysimon.gallery.domain.Formatters
import com.crowleysimon.gallery.domain.MediaItem
import com.crowleysimon.gallery.domain.MediaType
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DetailRow(
    @StringRes val label: Int,
    val value: String,
)

data class DetailsUiState(
    val loading: Boolean = true,
    val title: String = "",
    val rows: List<DetailRow> = emptyList(),
    val unavailable: Boolean = false,
)

/**
 * Read-only media facts. One unkeyed instance is reused by the route and
 * [start] resets it, so opening Details for a second item cannot briefly show
 * the first item's rows.
 */
@HiltViewModel
class DetailsViewModel @Inject constructor(
    private val repository: MediaRepository,
    private val exifReader: ExifReader,
    private val clock: Clock,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {
    private val _state = MutableStateFlow(DetailsUiState())
    val state: StateFlow<DetailsUiState> = _state.asStateFlow()

    private var loadJob: Job? = null
    private var generation = 0
    private var currentUri: String? = null

    fun start(uri: String) {
        currentUri = uri
        val requestGeneration = ++generation
        loadJob?.cancel()
        _state.value = DetailsUiState(loading = true)

        loadJob = viewModelScope.launch {
            val result = withContext(ioDispatcher) { repository.itemResult(uri) }
            val item = (result as? MediaResult.Found)?.value
            if (requestGeneration != generation) return@launch
            when (result) {
                is MediaResult.Unavailable -> {
                    _state.value = DetailsUiState(loading = false, unavailable = true)
                    return@launch
                }
                else -> Unit
            }
            val exif = if (item?.type == MediaType.IMAGE) {
                withContext(ioDispatcher) { exifReader.read(uri) }
            } else {
                null
            }
            if (requestGeneration != generation) return@launch

            if (item == null) {
                _state.value = DetailsUiState(
                    loading = false,
                    title = uri.substringAfterLast('/').ifEmpty { uri },
                    rows = emptyList(),
                )
                return@launch
            }
            _state.value = DetailsUiState(
                loading = false,
                title = item.name,
                rows = rows(item, exif),
            )
        }
    }

    fun retry() {
        currentUri?.let(::start)
    }

    private fun rows(item: MediaItem, exif: ExifSummary?): List<DetailRow> = buildList {
        add(DetailRow(R.string.details_label_name, item.name))
        if (item.takenAtEpochSec > 0) {
            add(
                DetailRow(
                    R.string.details_label_taken,
                    Formatters.dateTime(item.takenAtEpochSec, clock),
                ),
            )
        }
        if (item.addedAtEpochSec > 0) {
            add(
                DetailRow(
                    R.string.details_label_added,
                    Formatters.dateTime(item.addedAtEpochSec, clock),
                ),
            )
        }
        if (item.sizeBytes > 0) {
            add(DetailRow(R.string.details_label_size, Formatters.size(item.sizeBytes)))
        }
        if (item.width > 0 && item.height > 0) {
            add(DetailRow(R.string.details_label_dimensions, "${item.width} × ${item.height}"))
        }
        if (item.type == MediaType.VIDEO) {
            add(DetailRow(R.string.details_label_duration, Formatters.duration(item.durationMs)))
        }
        if (item.mimeType.isNotBlank()) {
            add(DetailRow(R.string.details_label_mime, item.mimeType))
        }
        if (item.bucketName.isNotBlank()) {
            add(DetailRow(R.string.details_label_album, item.bucketName))
        }
        exif?.make?.let { add(DetailRow(R.string.details_label_make, it)) }
        exif?.model?.let { add(DetailRow(R.string.details_label_model, it)) }
        exif?.fNumber?.let { add(DetailRow(R.string.details_label_f_number, it)) }
        exif?.exposure?.let { add(DetailRow(R.string.details_label_exposure, it)) }
        exif?.iso?.let { add(DetailRow(R.string.details_label_iso, it)) }
        exif?.focalLength?.let { add(DetailRow(R.string.details_label_focal_length, it)) }
    }
}
