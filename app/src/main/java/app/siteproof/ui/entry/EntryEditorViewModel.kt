package app.siteproof.ui.entry

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.siteproof.data.repository.EntryRepository
import app.siteproof.domain.model.EntryInputError
import app.siteproof.domain.model.EntryNotFoundException
import app.siteproof.domain.model.InvalidEntryInputException
import app.siteproof.domain.model.MeasurementInput
import app.siteproof.domain.model.NoteInput
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface EntrySaveState {
    data object Idle : EntrySaveState
    data object Working : EntrySaveState

    /** Saved or deleted: the editor closes. */
    data object Done : EntrySaveState
    data class Invalid(val errors: Set<EntryInputError>) : EntrySaveState

    /** The entry was deleted elsewhere meanwhile. */
    data object Gone : EntrySaveState
    data object Failed : EntrySaveState
}

/** Saves and deletes notes and measurements for one job. */
class EntryEditorViewModel(
    private val jobId: String,
    private val repository: EntryRepository,
) : ViewModel() {

    private val _save = MutableStateFlow<EntrySaveState>(EntrySaveState.Idle)
    val save: StateFlow<EntrySaveState> = _save.asStateFlow()

    private val _recentLabels = MutableStateFlow<List<String>>(emptyList())
    /** Labels of recent measurements (any job), offered as one-tap choices. */
    val recentLabels: StateFlow<List<String>> = _recentLabels.asStateFlow()

    init {
        refreshLabels()
    }

    /** [entryId] null adds a new note. */
    fun saveNote(entryId: String?, input: NoteInput) {
        val errors = input.validate()
        if (errors.isNotEmpty()) {
            _save.value = EntrySaveState.Invalid(errors)
            return
        }
        perform {
            if (entryId == null) repository.addNote(jobId, input) else repository.updateNote(entryId, input)
        }
    }

    /** [entryId] null adds a new measurement. */
    fun saveMeasurement(entryId: String?, input: MeasurementInput) {
        val errors = input.validate()
        if (errors.isNotEmpty()) {
            _save.value = EntrySaveState.Invalid(errors)
            return
        }
        perform {
            if (entryId == null) repository.addMeasurement(jobId, input) else repository.updateMeasurement(entryId, input)
            refreshLabels()
        }
    }

    fun delete(entryId: String) {
        perform { repository.deleteEntry(entryId) }
    }

    /** Back to idle: when an editor opens, or after a result was shown. */
    fun reset() {
        if (_save.value != EntrySaveState.Working) _save.value = EntrySaveState.Idle
    }

    private fun perform(block: suspend () -> Unit) {
        if (_save.value == EntrySaveState.Working) return
        _save.value = EntrySaveState.Working
        viewModelScope.launch {
            _save.value = try {
                block()
                EntrySaveState.Done
            } catch (e: InvalidEntryInputException) {
                EntrySaveState.Invalid(e.errors)
            } catch (e: EntryNotFoundException) {
                EntrySaveState.Gone
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                EntrySaveState.Failed
            }
        }
    }

    private fun refreshLabels() {
        viewModelScope.launch {
            _recentLabels.value = runCatching { repository.recentMeasurementLabels() }.getOrDefault(emptyList())
        }
    }

    companion object {
        fun factory(jobId: String, repository: EntryRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { EntryEditorViewModel(jobId, repository) }
        }
    }
}
