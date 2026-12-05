package app.siteproof.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.siteproof.data.repository.JobRepository
import app.siteproof.domain.model.InvalidJobInputException
import app.siteproof.domain.model.JobInput
import app.siteproof.domain.model.JobInputError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Loading the existing values to edit. */
sealed interface EditorLoad {
    data object Loading : EditorLoad
    data class Ready(val initial: JobInput) : EditorLoad
    data object NotFound : EditorLoad
    data object Failed : EditorLoad
}

sealed interface SaveState {
    data object Idle : SaveState
    data object Saving : SaveState
    data class Saved(val jobId: String) : SaveState
    data class Invalid(val errors: Set<JobInputError>) : SaveState
    data object Failed : SaveState
}

/**
 * Creates or edits a job. The fields themselves live in the screen
 * (rememberSaveable) so typing survives process death; this ViewModel loads
 * the starting values and performs the save, which outlives the screen.
 */
class JobEditorViewModel(
    private val jobId: String?,
    private val repository: JobRepository,
) : ViewModel() {

    val isNew: Boolean get() = jobId == null

    private val _load = MutableStateFlow<EditorLoad>(
        if (jobId == null) EditorLoad.Ready(JobInput(title = "")) else EditorLoad.Loading,
    )
    val load: StateFlow<EditorLoad> = _load.asStateFlow()

    private val _save = MutableStateFlow<SaveState>(SaveState.Idle)
    val save: StateFlow<SaveState> = _save.asStateFlow()

    init {
        if (jobId != null) {
            viewModelScope.launch {
                _load.value = runCatching { repository.observeJob(jobId).first() }.fold(
                    onSuccess = { job ->
                        if (job == null) EditorLoad.NotFound
                        else EditorLoad.Ready(JobInput(job.title, job.siteAddress.orEmpty(), job.notes.orEmpty()))
                    },
                    onFailure = { EditorLoad.Failed },
                )
            }
        }
    }

    fun save(input: JobInput) {
        if (_save.value == SaveState.Saving) return
        val errors = input.validate()
        if (errors.isNotEmpty()) {
            _save.value = SaveState.Invalid(errors)
            return
        }
        _save.value = SaveState.Saving
        viewModelScope.launch {
            _save.value = try {
                val id = jobId?.also { repository.update(it, input) } ?: repository.create(input)
                SaveState.Saved(id)
            } catch (e: InvalidJobInputException) {
                SaveState.Invalid(e.errors)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                SaveState.Failed
            }
        }
    }

    /** Clears a shown error so the next attempt starts fresh. */
    fun acknowledgeFailure() {
        if (_save.value == SaveState.Failed) _save.value = SaveState.Idle
    }

    companion object {
        fun factory(jobId: String?, repository: JobRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { JobEditorViewModel(jobId, repository) }
        }
    }
}
