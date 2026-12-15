package app.siteproof.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.siteproof.data.repository.BusinessProfileRepository
import app.siteproof.data.repository.RecentlyDeletedRepository
import app.siteproof.domain.model.BusinessProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Instant

data class SettingsUiState(
    val profile: BusinessProfile = BusinessProfile(),
    val lastBackupAt: Instant? = null,
    val deletedCount: Int = 0,
)

/** The Settings screen (S-1): a summary line for each place it leads to. */
class SettingsViewModel(
    profile: Flow<BusinessProfile>,
    lastBackupAt: Flow<Instant?>,
    deletedCount: Flow<Int>,
) : ViewModel() {

    val state: StateFlow<SettingsUiState> = combine(
        profile.catch { emit(BusinessProfile()) },
        lastBackupAt,
        deletedCount.catch { emit(0) },
        ::SettingsUiState,
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    companion object {
        fun factory(
            profiles: BusinessProfileRepository,
            lastBackupAt: Flow<Instant?>,
            deleted: RecentlyDeletedRepository,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { SettingsViewModel(profiles.profile, lastBackupAt, deleted.observeCount()) }
        }
    }
}
