package app.siteproof.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.siteproof.data.location.AddressLookup
import app.siteproof.data.location.LocateResult
import app.siteproof.data.repository.JobRepository
import app.siteproof.domain.model.InvalidJobInputException
import app.siteproof.domain.model.JobInput
import app.siteproof.domain.model.JobInputError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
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

/** "Use current location": idle, working, or a result waiting for the screen to apply. */
sealed interface LocateState {
    data object Idle : LocateState
    data object Locating : LocateState
    data class Done(val result: LocateResult) : LocateState
}

/**
 * Creates or edits a job. The fields themselves live in the screen
 * (rememberSaveable) so typing survives process death; this ViewModel loads
 * the starting values and performs the save, which outlives the screen.
 */
class JobEditorViewModel(
    private val jobId: String?,
    private val repository: JobRepository,
    private val addressLookup: AddressLookup,
) : ViewModel() {

    val isNew: Boolean get() = jobId == null

    private val _load = MutableStateFlow<EditorLoad>(
        if (jobId == null) EditorLoad.Ready(JobInput(title = "")) else EditorLoad.Loading,
    )
    val load: StateFlow<EditorLoad> = _load.asStateFlow()

    private val _save = MutableStateFlow<SaveState>(SaveState.Idle)
    val save: StateFlow<SaveState> = _save.asStateFlow()

    /** Addresses from earlier jobs, for suggestions; empty if they cannot be read. */
    val recentAddresses: StateFlow<List<String>> = repository.observeRecentAddresses()
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _locate = MutableStateFlow<LocateState>(LocateState.Idle)
    val locate: StateFlow<LocateState> = _locate.asStateFlow()

    init {
        if (jobId != null) {
            viewModelScope.launch {
                _load.value = runCatching { repository.observeJob(jobId).first() }.fold(
                    onSuccess = { job ->
                        if (job == null) EditorLoad.NotFound
                        else EditorLoad.Ready(JobInput(job.title, job.siteAddress.orEmpty(), job.notes.orEmpty(), job.clientId))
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

    /** Call once location permission is granted (the screen asks for it). */
    fun useCurrentLocation() {
        if (_locate.value == LocateState.Locating) return
        _locate.value = LocateState.Locating
        viewModelScope.launch {
            val result = try {
                addressLookup.currentAddress()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                LocateResult.LookupFailed
            }
            _locate.value = LocateState.Done(result)
        }
    }

    /** The screen has applied the last result. */
    fun locateHandled() {
        if (_locate.value is LocateState.Done) _locate.value = LocateState.Idle
    }

    /** Clears a shown error so the next attempt starts fresh. */
    fun acknowledgeFailure() {
        if (_save.value == SaveState.Failed) _save.value = SaveState.Idle
    }

    companion object {
        fun factory(jobId: String?, repository: JobRepository, addressLookup: AddressLookup): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { JobEditorViewModel(jobId, repository, addressLookup) }
            }
    }
}
