package app.siteproof.ui.jobs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.siteproof.data.repository.JobRepository
import app.siteproof.data.repository.RecentlyDeletedRepository
import app.siteproof.domain.model.Job
import app.siteproof.domain.model.JobStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class JobsUiState(
    val selected: JobStatus = JobStatus.ACTIVE,
    val counts: Map<JobStatus, Int> = emptyMap(),
    /** Most recently updated active job, shown as the hero card on the Active tab. */
    val current: Job? = null,
    /** Jobs for the selected tab, excluding [current]. */
    val jobs: List<Job> = emptyList(),
    val loading: Boolean = true,
    val error: Boolean = false,
    /** Jobs in "Recently deleted"; the list links there when there are any. */
    val deletedCount: Int = 0,
) {
    val isEmpty: Boolean get() = !loading && current == null && jobs.isEmpty()
}

@OptIn(ExperimentalCoroutinesApi::class)
class JobsViewModel(
    private val repository: JobRepository,
    private val recentlyDeleted: RecentlyDeletedRepository,
) : ViewModel() {

    private val selected = MutableStateFlow(JobStatus.ACTIVE)

    val state: StateFlow<JobsUiState> = combine(
        selected.flatMapLatest { tab -> repository.observeJobs(tab).map { tab to it } },
        repository.observeStatusCounts(),
        recentlyDeleted.observeCount(),
    ) { (tab, jobs), counts, deletedCount ->
        val current = if (tab == JobStatus.ACTIVE) jobs.firstOrNull() else null
        JobsUiState(
            selected = tab,
            counts = counts,
            current = current,
            jobs = if (current == null) jobs else jobs.drop(1),
            loading = false,
            deletedCount = deletedCount,
        )
    }
        .catch { emit(JobsUiState(selected = selected.value, loading = false, error = true)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), JobsUiState())

    fun select(status: JobStatus) {
        selected.value = status
    }

    companion object {
        fun factory(repository: JobRepository, recentlyDeleted: RecentlyDeletedRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { JobsViewModel(repository, recentlyDeleted) }
        }
    }
}
