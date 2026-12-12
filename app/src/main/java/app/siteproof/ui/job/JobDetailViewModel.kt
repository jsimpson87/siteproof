package app.siteproof.ui.job

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.siteproof.data.repository.EntryRepository
import app.siteproof.data.repository.JobRepository
import app.siteproof.data.repository.PhotoRepository
import app.siteproof.domain.model.Job
import app.siteproof.domain.model.JobEntry
import app.siteproof.domain.model.JobStatus
import app.siteproof.domain.model.Photo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class JobDetailUiState(
    val loading: Boolean = true,
    val job: Job? = null,
    /** The job's photos, oldest first. */
    val photos: List<Photo> = emptyList(),
    /** The job's notes and measurements, oldest first. */
    val entries: List<JobEntry> = emptyList(),
    val error: Boolean = false,
) {
    val notFound: Boolean get() = !loading && !error && job == null
}

/** One-off outcomes the screen reacts to. */
sealed interface JobDetailEvent {
    data class Deleted(val jobId: String) : JobDetailEvent
    data object ActionFailed : JobDetailEvent
}

class JobDetailViewModel(
    private val jobId: String,
    private val repository: JobRepository,
    photoRepository: PhotoRepository,
    entryRepository: EntryRepository,
) : ViewModel() {

    val state: StateFlow<JobDetailUiState> = combine(
        repository.observeJob(jobId),
        photoRepository.observePhotos(jobId),
        entryRepository.observeEntries(jobId),
    ) { job, photos, entries -> JobDetailUiState(loading = false, job = job, photos = photos, entries = entries) }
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
        fun factory(
            jobId: String,
            repository: JobRepository,
            photos: PhotoRepository,
            entries: EntryRepository,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { JobDetailViewModel(jobId, repository, photos, entries) }
        }
    }
}
