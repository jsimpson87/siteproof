package app.siteproof.ui.photo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.siteproof.data.files.PhotoLoader
import app.siteproof.data.repository.PhotoRepository
import app.siteproof.domain.model.Photo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PhotoViewerViewModel(
    jobId: String,
    private val repository: PhotoRepository,
    private val loader: PhotoLoader,
) : ViewModel() {

    /** The job's photos, oldest first; null while loading. */
    val photos: StateFlow<List<Photo>?> = repository.observePhotos(jobId)
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _deleteFailed = MutableStateFlow(false)
    val deleteFailed: StateFlow<Boolean> = _deleteFailed.asStateFlow()

    fun delete(photo: Photo) {
        viewModelScope.launch {
            runCatching { repository.delete(photo.id) }
                .onSuccess { loader.evict(photo.relativePath) }
                .onFailure { _deleteFailed.value = true }
        }
    }

    fun deleteFailedShown() {
        _deleteFailed.value = false
    }

    companion object {
        fun factory(jobId: String, repository: PhotoRepository, loader: PhotoLoader): ViewModelProvider.Factory =
            viewModelFactory { initializer { PhotoViewerViewModel(jobId, repository, loader) } }
    }
}
