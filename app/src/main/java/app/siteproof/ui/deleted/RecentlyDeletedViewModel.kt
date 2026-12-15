package app.siteproof.ui.deleted

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.siteproof.data.repository.RecentlyDeletedRepository
import app.siteproof.domain.model.DeletedJob
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RecentlyDeletedUiState(
    val jobs: List<DeletedJob> = emptyList(),
    val loading: Boolean = true,
    val error: Boolean = false,
    /** A job or "all" waiting for the user to confirm deleting forever. */
    val confirm: ConfirmDelete? = null,
    val working: Boolean = false,
)

sealed interface ConfirmDelete {
    data class One(val job: DeletedJob) : ConfirmDelete
    data class All(val count: Int) : ConfirmDelete
}

sealed interface RecentlyDeletedEvent {
    data class Restored(val title: String) : RecentlyDeletedEvent
    data class Removed(val title: String) : RecentlyDeletedEvent
    data class RemovedAll(val count: Int) : RecentlyDeletedEvent
    data object Failed : RecentlyDeletedEvent
}

class RecentlyDeletedViewModel(private val repository: RecentlyDeletedRepository) : ViewModel() {

    private val confirm = MutableStateFlow<ConfirmDelete?>(null)
    private val working = MutableStateFlow(false)
    private val _event = MutableStateFlow<RecentlyDeletedEvent?>(null)
    val event: StateFlow<RecentlyDeletedEvent?> = _event.asStateFlow()

    val state: StateFlow<RecentlyDeletedUiState> = combine(
        repository.observeJobs().map { Result.success(it) }.catch { emit(Result.failure(it)) },
        confirm,
        working,
    ) { jobs, confirm, working ->
        RecentlyDeletedUiState(
            jobs = jobs.getOrDefault(emptyList()),
            loading = false,
            error = jobs.isFailure,
            confirm = confirm,
            working = working,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecentlyDeletedUiState())

    init {
        // Anything past its 30 days goes now, so the list never shows a job "removed today" for long.
        viewModelScope.launch { runCatching { repository.purgeExpired() } }
    }

    fun restore(job: DeletedJob) = run(RecentlyDeletedEvent.Restored(job.job.title)) { repository.restore(job.job.id) }

    fun askDelete(job: DeletedJob) {
        confirm.value = ConfirmDelete.One(job)
    }

    fun askDeleteAll() {
        val count = state.value.jobs.size
        if (count > 0) confirm.value = ConfirmDelete.All(count)
    }

    fun cancelDelete() {
        confirm.value = null
    }

    fun confirmDelete() {
        when (val pending = confirm.value ?: return) {
            is ConfirmDelete.One -> run(RecentlyDeletedEvent.Removed(pending.job.job.title)) { repository.deleteForever(pending.job.job.id) }
            is ConfirmDelete.All -> {
                confirm.value = null
                working.value = true
                viewModelScope.launch {
                    _event.value = try {
                        RecentlyDeletedEvent.RemovedAll(repository.deleteAllForever())
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        RecentlyDeletedEvent.Failed
                    } finally {
                        working.value = false
                    }
                }
            }
        }
    }

    fun eventHandled() {
        _event.value = null
    }

    private fun run(success: RecentlyDeletedEvent, action: suspend () -> Unit) {
        if (working.value) return
        confirm.value = null
        working.value = true
        viewModelScope.launch {
            _event.value = try {
                action()
                success
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                RecentlyDeletedEvent.Failed
            } finally {
                working.value = false
            }
        }
    }

    companion object {
        fun factory(repository: RecentlyDeletedRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { RecentlyDeletedViewModel(repository) }
        }
    }
}
