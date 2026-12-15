package app.siteproof.ui.job

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.siteproof.data.repository.JobRepository
import app.siteproof.data.repository.PhotoRepository
import app.siteproof.domain.model.Job
import app.siteproof.domain.model.JobStatus
import app.siteproof.domain.model.Photo
import app.siteproof.domain.model.TimelineEntry
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class JobDetailUiState(
    val loading: Boolean = true,
    val job: Job? = null,
    val error: Boolean = false,
) {
    val notFound: Boolean get() = !loading && !error && job == null
}

/** One-off outcomes the screen reacts to. */
sealed interface JobDetailEvent {
    data class Deleted(val jobId: String) : JobDetailEvent
    data object ActionFailed : JobDetailEvent
    data object PhotoDeleteFailed : JobDetailEvent
}

class JobDetailViewModel(
    private val jobId: String,
    private val repository: JobRepository,
    private val photos: PhotoRepository,
) : ViewModel() {

    /** The job's timeline; null while loading, empty if it cannot be read. */
    val timeline: StateFlow<List<TimelineEntry>?> = photos.observeTimeline(jobId)
        .map<List<TimelineEntry>, List<TimelineEntry>?> { it }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun fileFor(photo: Photo): File = photos.fileFor(photo.relativePath)

    fun deletePhoto(photo: Photo) {
        viewModelScope.launch {
            runCatching { photos.deletePhoto(photo.id) }
                .onFailure { _event.value = JobDetailEvent.PhotoDeleteFailed }
        }
    }

    val state: StateFlow<JobDetailUiState> = repository.observeJob(jobId)
        .map { JobDetailUiState(loading = false, job = it) }
        .catch { emit(JobDetailUiState(loading = false, error = true)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), JobDetailUiState())

    private val _event = MutableStateFlow<JobDetailEvent?>(null)
    val event: StateFlow<JobDetailEvent?> = _event.asStateFlow()

    fun setStatus(status: JobStatus) {
        viewModelScope.launch {
            runCatching { repository.setStatus(jobId, status) }
                .onFailure { _event.value = JobDetailEvent.ActionFailed }
        }
    }

    fun delete() {
        viewModelScope.launch {
            runCatching { repository.moveToRecentlyDeleted(jobId) }
                .onSuccess { _event.value = JobDetailEvent.Deleted(jobId) }
                .onFailure { _event.value = JobDetailEvent.ActionFailed }
        }
    }

    fun eventHandled() {
        _event.value = null
    }

    companion object {
        fun factory(jobId: String, repository: JobRepository, photos: PhotoRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { JobDetailViewModel(jobId, repository, photos) }
        }
    }
}
