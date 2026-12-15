package app.siteproof.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.siteproof.data.files.LogoException
import app.siteproof.data.files.LogoProblem
import app.siteproof.data.repository.BusinessProfileRepository
import app.siteproof.domain.model.BusinessDetails
import app.siteproof.domain.model.BusinessField
import app.siteproof.domain.model.BusinessFieldError
import app.siteproof.domain.model.BusinessProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.InputStream

sealed interface ProfileSave {
    data object Idle : ProfileSave
    data class Invalid(val errors: Map<BusinessField, BusinessFieldError>) : ProfileSave
    data object Saving : ProfileSave
    data object Saved : ProfileSave
    data object Failed : ProfileSave
}

sealed interface LogoTask {
    data object Idle : LogoTask
    data object Working : LogoTask
    data class Failed(val problem: LogoProblem) : LogoTask
}

data class BusinessProfileUiState(
    /** False until the stored profile has been read once (the form starts from it). */
    val loaded: Boolean = false,
    val profile: BusinessProfile = BusinessProfile(),
    val save: ProfileSave = ProfileSave.Idle,
    val logo: LogoTask = LogoTask.Idle,
)

/**
 * The business profile form (S-1). The words are saved with Save; a logo is
 * saved as soon as it is chosen or removed, because a picture cannot be
 * half-typed.
 */
class BusinessProfileViewModel(
    private val repository: BusinessProfileRepository,
    private val openInput: (Uri) -> InputStream?,
) : ViewModel() {

    private val _state = MutableStateFlow(BusinessProfileUiState())
    val state: StateFlow<BusinessProfileUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                repository.profile.collect { profile -> _state.update { it.copy(loaded = true, profile = profile) } }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.update { it.copy(loaded = true) }
            }
        }
    }

    fun save(details: BusinessDetails) {
        if (_state.value.save == ProfileSave.Saving) return
        val errors = details.validate()
        if (errors.isNotEmpty()) {
            _state.update { it.copy(save = ProfileSave.Invalid(errors)) }
            return
        }
        _state.update { it.copy(save = ProfileSave.Saving) }
        viewModelScope.launch {
            val result = try {
                repository.saveDetails(details)
                ProfileSave.Saved
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ProfileSave.Failed
            }
            _state.update { it.copy(save = result) }
        }
    }

    fun acknowledgeFailure() = _state.update { it.copy(save = ProfileSave.Idle) }

    /** Clears an error shown under a field once the user edits it. */
    fun clearErrors() = _state.update { if (it.save is ProfileSave.Invalid) it.copy(save = ProfileSave.Idle) else it }

    fun chooseLogo(uri: Uri) {
        if (_state.value.logo == LogoTask.Working) return
        _state.update { it.copy(logo = LogoTask.Working) }
        viewModelScope.launch {
            val result = try {
                val input = openInput(uri) ?: throw LogoException(LogoProblem.UNREADABLE)
                input.use { repository.setLogo(it) }
                LogoTask.Idle
            } catch (e: CancellationException) {
                throw e
            } catch (e: LogoException) {
                LogoTask.Failed(e.problem)
            } catch (_: Exception) {
                LogoTask.Failed(LogoProblem.UNREADABLE)
            }
            _state.update { it.copy(logo = result) }
        }
    }

    fun removeLogo() {
        if (_state.value.logo == LogoTask.Working) return
        _state.update { it.copy(logo = LogoTask.Working) }
        viewModelScope.launch {
            val result = try {
                repository.removeLogo()
                LogoTask.Idle
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                LogoTask.Failed(LogoProblem.UNREADABLE)
            }
            _state.update { it.copy(logo = result) }
        }
    }

    companion object {
        fun factory(repository: BusinessProfileRepository, openInput: (Uri) -> InputStream?): ViewModelProvider.Factory =
            viewModelFactory { initializer { BusinessProfileViewModel(repository, openInput) } }
    }
}
