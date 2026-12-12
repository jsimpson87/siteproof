package app.siteproof.ui.voice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.siteproof.data.repository.VoiceRepository
import app.siteproof.domain.model.JobNotFoundException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.time.Clock
import java.time.Instant
import java.util.UUID

enum class RecordStatus {
    /** Waiting for microphone access or the first start. */
    IDLE,
    RECORDING,
    SAVING,

    /** The microphone could not be opened (another app may be recording). */
    UNAVAILABLE,

    /** Saved, discarded or failed: the screen closes (after showing any problem). */
    FINISHED,
}

enum class RecordProblem {
    /** Nothing usable was recorded, or it could not be stored (often a full phone). */
    SAVE_FAILED,

    /** The job was deleted while recording. */
    JOB_GONE,
}

data class RecordUiState(
    val status: RecordStatus = RecordStatus.IDLE,
    val elapsedMs: Long = 0L,
    /** Recent loudness, oldest first, 0..1; at most [RecordViewModel.LEVEL_HISTORY] values. */
    val levels: List<Float> = emptyList(),
    /** True when the recording was stopped because it reached [RecordViewModel.MAX_DURATION_MS]. */
    val stoppedAtLimit: Boolean = false,
    val problem: RecordProblem? = null,
)

/**
 * Records one voice note for a job. Recording starts as soon as the screen has
 * microphone access; Stop saves it to the job, Cancel discards it, and leaving
 * the app saves it (Android stops background apps from using the microphone).
 */
class RecordViewModel(
    private val jobId: String,
    private val recorder: VoiceRecorder,
    private val voice: VoiceRepository,
    private val recordDir: File,
    private val clock: Clock,
) : ViewModel() {

    private val _state = MutableStateFlow(RecordUiState())
    val state: StateFlow<RecordUiState> = _state.asStateFlow()

    private var file: File? = null
    private var startedAt: Instant? = null
    private var ticker: Job? = null

    /** Starts recording; ignored unless idle. Call once microphone access is granted. */
    fun start() {
        if (_state.value.status != RecordStatus.IDLE) return
        val target = File(recordDir, "${UUID.randomUUID()}.m4a")
        try {
            if (!recordDir.isDirectory) recordDir.mkdirs()
            recorder.start(target)
        } catch (e: Exception) {
            target.delete()
            _state.update { it.copy(status = RecordStatus.UNAVAILABLE) }
            return
        }
        file = target
        startedAt = clock.instant()
        _state.update { it.copy(status = RecordStatus.RECORDING) }
        ticker = viewModelScope.launch {
            while (isActive) {
                val elapsed = recorder.elapsedMs()
                val level = recorder.level()
                _state.update { it.copy(elapsedMs = elapsed, levels = (it.levels + level).takeLast(LEVEL_HISTORY)) }
                if (elapsed >= MAX_DURATION_MS) {
                    save(atLimit = true)
                    break
                }
                delay(TICK_MS)
            }
        }
    }

    /** Stops and adds the recording to the job. Ignored unless recording. */
    fun save(atLimit: Boolean = false) {
        if (_state.value.status != RecordStatus.RECORDING) return
        ticker?.cancel()
        val target = file ?: return
        _state.update { it.copy(status = RecordStatus.SAVING, stoppedAtLimit = atLimit) }
        val duration = try {
            recorder.stop()
        } catch (e: Exception) {
            target.delete()
            finish(RecordProblem.SAVE_FAILED)
            return
        }
        viewModelScope.launch {
            try {
                voice.addVoiceNote(jobId, target, duration, startedAt)
                finish(null)
            } catch (e: CancellationException) {
                target.delete()
                throw e
            } catch (_: JobNotFoundException) {
                finish(RecordProblem.JOB_GONE)
            } catch (_: Exception) {
                finish(RecordProblem.SAVE_FAILED)
            } finally {
                target.delete() // already gone once stored
            }
        }
    }

    /** Stops and throws the recording away. */
    fun discard() {
        if (_state.value.status == RecordStatus.SAVING || _state.value.status == RecordStatus.FINISHED) return
        releaseAndDelete()
        finish(null)
    }

    private fun finish(problem: RecordProblem?) {
        file = null
        _state.update { it.copy(status = RecordStatus.FINISHED, problem = problem) }
    }

    private fun releaseAndDelete() {
        ticker?.cancel()
        recorder.release()
        file?.delete()
        file = null
    }

    override fun onCleared() {
        // The screen went away without Stop or Cancel (e.g. the system closed it): keep nothing half-written.
        if (_state.value.status == RecordStatus.RECORDING) releaseAndDelete()
        recorder.release()
    }

    companion object {
        /** Ten minutes: about 5 MB. Longer recordings stop and are saved. */
        const val MAX_DURATION_MS = 10 * 60 * 1000L
        const val LEVEL_HISTORY = 36
        private const val TICK_MS = 100L

        fun factory(
            jobId: String,
            recorder: () -> VoiceRecorder,
            voice: VoiceRepository,
            recordDir: File,
            clock: Clock,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { RecordViewModel(jobId, recorder(), voice, recordDir, clock) }
        }
    }
}
