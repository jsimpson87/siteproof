package app.siteproof.ui.client

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.siteproof.data.repository.ClientRepository
import app.siteproof.domain.model.Client
import app.siteproof.domain.model.ClientInput
import app.siteproof.domain.model.ClientInputError
import app.siteproof.domain.model.ClientNotFoundException
import app.siteproof.domain.model.InvalidClientInputException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ClientSaveState {
    data object Idle : ClientSaveState
    data object Saving : ClientSaveState

    /** [created] is true for a new client (the picker then selects it). */
    data class Saved(val clientId: String, val created: Boolean) : ClientSaveState
    data class Invalid(val errors: Set<ClientInputError>) : ClientSaveState
    data object NotFound : ClientSaveState
    data object Failed : ClientSaveState
}

/** Lists clients for the picker and saves the client form. Lives as long as the job editor. */
class ClientsViewModel(private val repository: ClientRepository) : ViewModel() {

    /** Null while loading; empty if none (or if they cannot be read). */
    val clients: StateFlow<List<Client>?> = repository.observeClients()
        .map<List<Client>, List<Client>?> { it }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _save = MutableStateFlow<ClientSaveState>(ClientSaveState.Idle)
    val save: StateFlow<ClientSaveState> = _save.asStateFlow()

    /** [clientId] null creates a new client. */
    fun save(clientId: String?, input: ClientInput) {
        if (_save.value == ClientSaveState.Saving) return
        val errors = input.validate()
        if (errors.isNotEmpty()) {
            _save.value = ClientSaveState.Invalid(errors)
            return
        }
        _save.value = ClientSaveState.Saving
        viewModelScope.launch {
            _save.value = try {
                if (clientId == null) {
                    ClientSaveState.Saved(repository.create(input), created = true)
                } else {
                    repository.update(clientId, input)
                    ClientSaveState.Saved(clientId, created = false)
                }
            } catch (e: InvalidClientInputException) {
                ClientSaveState.Invalid(e.errors)
            } catch (e: ClientNotFoundException) {
                ClientSaveState.NotFound
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                ClientSaveState.Failed
            }
        }
    }

    /** Back to idle: after the screen handled a result, or when a form opens. */
    fun reset() {
        if (_save.value != ClientSaveState.Saving) _save.value = ClientSaveState.Idle
    }

    companion object {
        fun factory(repository: ClientRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { ClientsViewModel(repository) }
        }
    }
}
