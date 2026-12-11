package app.siteproof.ui.camera

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.siteproof.data.repository.PhotoRepository
import app.siteproof.domain.model.JobNotFoundException
import app.siteproof.domain.model.Photo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.time.Clock
import java.util.UUID

/** Problems the camera screen tells the user about. */
enum class CameraProblem {
    /** The shot failed or could not be stored (often a full phone). */
    SAVE_FAILED,

    /** The job was deleted while the camera was open. */
    JOB_GONE,
}

data class CameraUiState(
    val status: CameraStatus = CameraStatus.OPENING,
    /** A photo is being taken; the shutter waits. */
    val shutterBusy: Boolean = false,
    /** Photos added to the job since the camera opened. */
    val addedThisVisit: Int = 0,
    /** The job's newest photo, shown as a thumbnail. */
    val latest: Photo? = null,
    val problem: CameraProblem? = null,
)

class CameraViewModel(
    private val jobId: String,
    val camera: PhotoCamera,
    private val photos: PhotoRepository,
    private val captureDir: File,
    private val clock: Clock,
) : ViewModel() {

    private val local = MutableStateFlow(CameraUiState())

    val state: StateFlow<CameraUiState> = combine(
        local,
        photos.observePhotos(jobId).map { it.lastOrNull() }.catch { emit(null) },
    ) { s, latest -> s.copy(latest = latest) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CameraUiState())

    fun onStatus(status: CameraStatus) = local.update { it.copy(status = status) }

    /** Takes a photo and adds it to the job. Ignored while a shot is in progress. */
    fun capture() {
        if (local.value.shutterBusy || local.value.status != CameraStatus.READY) return
        local.update { it.copy(shutterBusy = true, problem = null) }
        viewModelScope.launch {
            val file = File(captureDir, "${UUID.randomUUID()}.jpg")
            val capturedAt = clock.instant()
            try {
                if (!captureDir.isDirectory) captureDir.mkdirs()
                camera.takePicture(file)
                local.update { it.copy(shutterBusy = false) } // ready for the next shot while this one is stored
                photos.addPhoto(jobId, file, capturedAt)
                local.update { it.copy(addedThisVisit = it.addedThisVisit + 1) }
            } catch (e: CancellationException) {
                file.delete()
                throw e
            } catch (_: JobNotFoundException) {
                local.update { it.copy(problem = CameraProblem.JOB_GONE) }
            } catch (_: Exception) {
                local.update { it.copy(problem = CameraProblem.SAVE_FAILED) }
            } finally {
                file.delete() // already gone when stored; removes a partial shot otherwise
                local.update { it.copy(shutterBusy = false) }
            }
        }
    }

    fun problemShown() = local.update { it.copy(problem = null) }

    companion object {
        fun factory(
            jobId: String,
            camera: () -> PhotoCamera,
            photos: PhotoRepository,
            captureDir: File,
            clock: Clock,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { CameraViewModel(jobId, camera(), photos, captureDir, clock) }
        }
    }
}
