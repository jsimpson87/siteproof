package app.siteproof.ui.camera

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.siteproof.data.photo.EncodedPhoto
import app.siteproof.data.photo.PhotoEncoder
import app.siteproof.data.repository.PhotoRepository
import app.siteproof.domain.model.JobNotFoundException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

data class CameraUiState(
    /** Photos saved during this camera visit. */
    val saved: Int = 0,
    /** Shots taken but still being processed and saved. */
    val pending: Int = 0,
    /** The most recent saved photo, for the thumbnail. */
    val lastPhoto: File? = null,
    /** A shot could not be taken or saved (cleared by [CameraViewModel.errorShown]). */
    val failed: Boolean = false,
    /** The job was deleted meanwhile: the screen closes. */
    val jobGone: Boolean = false,
)

/**
 * One camera visit. Every photo of the visit goes into the same timeline
 * entry. Saving runs in [saveScope] (application-wide), so a photo taken just
 * before the user leaves the screen is still saved.
 */
class CameraViewModel(
    private val jobId: String,
    private val repository: PhotoRepository,
    private val saveScope: CoroutineScope,
    private val encodeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val _state = MutableStateFlow(CameraUiState())
    val state: StateFlow<CameraUiState> = _state.asStateFlow()

    /** Shots are saved one at a time, in order, so they share one entry. */
    private val saveLock = Mutex()
    private var entryId: String? = null

    /** A captured frame: rotated, scaled and encoded off the main thread, then saved. */
    fun onCaptured(frame: Bitmap, rotationDegrees: Int) {
        _state.update { it.copy(pending = it.pending + 1) }
        saveScope.launch {
            val encoded = try {
                withContext(encodeDispatcher) { PhotoEncoder.encode(frame, rotationDegrees) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                null
            } finally {
                frame.recycle()
            }
            if (encoded == null) {
                _state.update { it.copy(pending = it.pending - 1, failed = true) }
            } else {
                store(encoded)
            }
        }
    }

    /** The camera reported an error before a frame arrived. */
    fun onCaptureFailed() {
        _state.update { it.copy(failed = true) }
    }

    /** Saves an already-encoded photo (also the entry point for tests). */
    internal fun save(photo: EncodedPhoto) {
        _state.update { it.copy(pending = it.pending + 1) }
        saveScope.launch { store(photo) }
    }

    private suspend fun store(photo: EncodedPhoto) {
        saveLock.withLock {
            try {
                val saved = repository.addPhoto(jobId, entryId, photo)
                entryId = saved.entryId
                _state.update {
                    it.copy(
                        saved = it.saved + 1,
                        pending = it.pending - 1,
                        lastPhoto = repository.fileFor(saved.relativePath),
                    )
                }
            } catch (e: JobNotFoundException) {
                _state.update { it.copy(pending = it.pending - 1, jobGone = true) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _state.update { it.copy(pending = it.pending - 1, failed = true) }
            }
        }
    }

    fun errorShown() {
        _state.update { it.copy(failed = false) }
    }

    companion object {
        fun factory(jobId: String, repository: PhotoRepository, saveScope: CoroutineScope): ViewModelProvider.Factory =
            viewModelFactory { initializer { CameraViewModel(jobId, repository, saveScope) } }
    }
}
