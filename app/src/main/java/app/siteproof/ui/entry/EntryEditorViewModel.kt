package app.siteproof.ui.entry

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.siteproof.data.repository.EntryRepository
import app.siteproof.domain.model.EntryInput
import app.siteproof.domain.model.EntryInputError
import app.siteproof.domain.model.EntryKind
import app.siteproof.domain.model.EntryNotFoundException
import app.siteproof.domain.model.InvalidEntryInputException
import app.siteproof.domain.model.JobNotFoundException
import app.siteproof.domain.model.Measurement
import app.siteproof.domain.model.MeasurementInput
import app.siteproof.domain.model.Note
import app.siteproof.domain.model.NoteInput
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant

/** Loading the entry to edit. */
sealed interface EntryLoad {
    data object Loading : EntryLoad
    /** [capturedAt] is null for a new entry. */
    data class Ready(val initial: EntryInput, val capturedAt: Instant?) : EntryLoad
    data object NotFound : EntryLoad
    data object Failed : EntryLoad
}

sealed interface EntrySave {
    data object Idle : EntrySave
    data object Working : EntrySave
    /** Saved or deleted: the screen closes. */
    data object Done : EntrySave
    data class Invalid(val errors: Set<EntryInputError>) : EntrySave
    /** The entry or its job was deleted meanwhile. */
    data object Gone : EntrySave
    data object Failed : EntrySave
}

/**
 * Adds or edits one note or measurement. As in the job editor, the fields live
 * in the screen (rememberSaveable); this loads the starting values and runs
 * the save or delete, which outlive the screen.
 */
class EntryEditorViewModel(
    private val jobId: String,
    val kind: EntryKind,
    private val entryId: String?,
    private val repository: EntryRepository,
) : ViewModel() {

    val isNew: Boolean get() = entryId == null

    private val _load = MutableStateFlow<EntryLoad>(
        if (entryId == null) EntryLoad.Ready(blank(kind), null) else EntryLoad.Loading,
    )
    val load: StateFlow<EntryLoad> = _load.asStateFlow()

    private val _save = MutableStateFlow<EntrySave>(EntrySave.Idle)
    val save: StateFlow<EntrySave> = _save.asStateFlow()

    init {
        if (entryId != null) {
            viewModelScope.launch {
                _load.value = runCatching { repository.get(entryId) }.fold(
                    onSuccess = { entry ->
                        when {
                            entry == null || entry.kind != kind -> EntryLoad.NotFound
                            entry is Note -> EntryLoad.Ready(NoteInput(entry.text), entry.capturedAt)
                            entry is Measurement -> EntryLoad.Ready(MeasurementInput(entry.label, entry.value), entry.capturedAt)
                            else -> EntryLoad.NotFound
                        }
                    },
                    onFailure = { if (it is CancellationException) throw it else EntryLoad.Failed },
                )
            }
        }
    }

    fun save(input: EntryInput) {
        if (_save.value == EntrySave.Working || _save.value == EntrySave.Done) return
        val errors = input.validate()
        if (errors.isNotEmpty()) {
            _save.value = EntrySave.Invalid(errors)
            return
        }
        run { if (entryId == null) repository.add(jobId, input) else repository.update(entryId, input) }
    }

    fun delete() {
        val id = entryId ?: return
        if (_save.value == EntrySave.Working || _save.value == EntrySave.Done) return
        run {
            try {
                repository.delete(id)
            } catch (_: EntryNotFoundException) {
                // Already gone: the outcome the user asked for.
            }
        }
    }

    /** Clears a shown problem so the next attempt starts fresh. */
    fun acknowledge() {
        if (_save.value == EntrySave.Failed || _save.value == EntrySave.Gone) _save.value = EntrySave.Idle
    }

    private fun run(action: suspend () -> Unit) {
        _save.value = EntrySave.Working
        viewModelScope.launch {
            _save.value = try {
                action()
                EntrySave.Done
            } catch (e: InvalidEntryInputException) {
                EntrySave.Invalid(e.errors)
            } catch (e: JobNotFoundException) {
                EntrySave.Gone
            } catch (e: EntryNotFoundException) {
                EntrySave.Gone
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                EntrySave.Failed
            }
        }
    }

    companion object {
        fun blank(kind: EntryKind): EntryInput = when (kind) {
            EntryKind.NOTE -> NoteInput("")
            EntryKind.MEASUREMENT -> MeasurementInput("", "")
        }

        fun factory(jobId: String, kind: EntryKind, entryId: String?, repository: EntryRepository): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { EntryEditorViewModel(jobId, kind, entryId, repository) }
            }
    }
}
