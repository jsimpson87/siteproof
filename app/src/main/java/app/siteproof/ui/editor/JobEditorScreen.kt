package app.siteproof.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.siteproof.AppContainer
import app.siteproof.R
import app.siteproof.data.location.LocateResult
import app.siteproof.domain.model.JobInput
import app.siteproof.domain.model.JobInputError
import app.siteproof.ui.client.ClientField
import app.siteproof.ui.client.ClientsViewModel
import app.siteproof.ui.components.CircleIconButton
import app.siteproof.ui.theme.SiteproofTheme

@Composable
fun JobEditorRoute(
    container: AppContainer,
    jobId: String?,
    onClose: () -> Unit,
    onSaved: (String) -> Unit,
) {
    val viewModel: JobEditorViewModel = viewModel(factory = JobEditorViewModel.factory(jobId, container.jobRepository, container.addressLookup))
    val load by viewModel.load.collectAsStateWithLifecycle()
    val save by viewModel.save.collectAsStateWithLifecycle()
    val recentAddresses by viewModel.recentAddresses.collectAsStateWithLifecycle()
    val locate by viewModel.locate.collectAsStateWithLifecycle()
    val clientsViewModel: ClientsViewModel = viewModel(factory = ClientsViewModel.factory(container.clientRepository))
    val clients by clientsViewModel.clients.collectAsStateWithLifecycle()
    val clientSave by clientsViewModel.save.collectAsStateWithLifecycle()

    LaunchedEffect(save) {
        (save as? SaveState.Saved)?.let { onSaved(it.jobId) }
    }

    when (val l = load) {
        EditorLoad.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        EditorLoad.NotFound -> EditorMessage(stringResource(R.string.job_not_found), onClose)
        EditorLoad.Failed -> EditorMessage(stringResource(R.string.error_generic), onClose)
        is EditorLoad.Ready -> JobEditorScreen(
            isNew = viewModel.isNew,
            initial = l.initial,
            save = save,
            onSave = viewModel::save,
            onAcknowledgeFailure = viewModel::acknowledgeFailure,
            onClose = onClose,
            recentAddresses = recentAddresses,
            locate = locate,
            onUseCurrentLocation = viewModel::useCurrentLocation,
            onLocateHandled = viewModel::locateHandled,
            clientField = { selectedId, onSelect, error ->
                ClientField(
                    selectedId = selectedId,
                    onSelect = onSelect,
                    clients = clients,
                    save = clientSave,
                    onSaveClient = clientsViewModel::save,
                    onResetSave = clientsViewModel::reset,
                    error = error,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
        )
    }
}

@Composable
fun JobEditorScreen(
    isNew: Boolean,
    initial: JobInput,
    save: SaveState,
    onSave: (JobInput) -> Unit,
    onAcknowledgeFailure: () -> Unit,
    onClose: () -> Unit,
    recentAddresses: List<String> = emptyList(),
    locate: LocateState = LocateState.Idle,
    onUseCurrentLocation: () -> Unit = {},
    onLocateHandled: () -> Unit = {},
    /** The client chooser (see ClientField); given the chosen id, a setter and an error. */
    clientField: @Composable (selectedId: String?, onSelect: (String?) -> Unit, error: String?) -> Unit = { _, _, _ -> },
) {
    var title by rememberSaveable { mutableStateOf(initial.title) }
    var address by rememberSaveable { mutableStateOf(initial.siteAddress) }
    var notes by rememberSaveable { mutableStateOf(initial.notes) }
    var clientId by rememberSaveable { mutableStateOf(initial.clientId) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    /** Message under the address after "Use current location" (string resource id). */
    var addressNote by rememberSaveable { mutableStateOf<Int?>(null) }
    val current = JobInput(title, address, notes, clientId)
    val dirty = current.normalized() != initial.normalized()
    val errors = (save as? SaveState.Invalid)?.errors.orEmpty()
    val saving = save == SaveState.Saving || save is SaveState.Saved
    val titleFocus = remember { FocusRequester() }

    BackHandler(enabled = dirty && !saving) { confirmDiscard = true }
    LaunchedEffect(Unit) { if (isNew) titleFocus.requestFocus() }
    LaunchedEffect(locate) {
        val result = (locate as? LocateState.Done)?.result ?: return@LaunchedEffect
        addressNote = when (result) {
            is LocateResult.Found -> {
                address = result.address
                if (result.approximate) R.string.editor_location_approximate else null
            }
            LocateResult.PermissionDenied -> R.string.editor_location_permission
            LocateResult.LocationOff -> R.string.editor_location_off
            LocateResult.NoFix -> R.string.editor_location_no_fix
            LocateResult.LookupFailed -> R.string.editor_location_lookup_failed
        }
        onLocateHandled()
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .imePadding(),
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircleIconButton(
                icon = R.drawable.ic_close,
                contentDescription = stringResource(R.string.action_close),
                onClick = { if (dirty && !saving) confirmDiscard = true else onClose() },
                containerColor = SiteproofTheme.colors.card,
                contentColor = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                stringResource(if (isNew) R.string.editor_new_title else R.string.editor_edit_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            Button(
                onClick = { onSave(current) },
                enabled = !saving,
                shape = RoundedCornerShape(22.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier.height(44.dp),
            ) {
                if (saving) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                } else {
                    Text(stringResource(R.string.action_save), style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val titleError = when {
                JobInputError.TITLE_REQUIRED in errors -> stringResource(R.string.editor_error_title_required)
                JobInputError.TITLE_TOO_LONG in errors -> stringResource(R.string.editor_error_title_too_long, JobInput.MAX_TITLE)
                else -> null
            }
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text(stringResource(R.string.editor_field_title)) },
                placeholder = { Text(stringResource(R.string.editor_field_title_hint)) },
                isError = titleError != null,
                supportingText = titleError?.let { { Text(it) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().focusRequester(titleFocus),
            )
            clientField(
                clientId,
                { clientId = it },
                if (JobInputError.CLIENT_NOT_FOUND in errors) stringResource(R.string.client_missing) else null,
            )
            val addressError = if (JobInputError.ADDRESS_TOO_LONG in errors) {
                stringResource(R.string.editor_error_address_too_long, JobInput.MAX_ADDRESS)
            } else {
                null
            }
            AddressField(
                value = address,
                onValueChange = {
                    address = it
                    addressNote = null
                },
                recentAddresses = recentAddresses,
                locating = locate == LocateState.Locating,
                error = addressError,
                note = addressNote?.let { stringResource(it) },
                onUseCurrentLocation = onUseCurrentLocation,
                onPermissionDenied = { addressNote = R.string.editor_location_permission },
                modifier = Modifier.fillMaxWidth(),
            )
            val notesError = if (JobInputError.NOTES_TOO_LONG in errors) {
                stringResource(R.string.editor_error_notes_too_long, JobInput.MAX_NOTES)
            } else {
                null
            }
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text(stringResource(R.string.editor_field_notes)) },
                isError = notesError != null,
                supportingText = notesError?.let { { Text(it) } },
                minLines = 4,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.editor_discard_title)) },
            text = { Text(stringResource(R.string.editor_discard_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    onClose()
                }) { Text(stringResource(R.string.editor_discard_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) { Text(stringResource(R.string.editor_keep_editing)) }
            },
        )
    }
    if (save == SaveState.Failed) {
        AlertDialog(
            onDismissRequest = onAcknowledgeFailure,
            confirmButton = { TextButton(onClick = onAcknowledgeFailure) { Text(stringResource(android.R.string.ok)) } },
            text = { Text(stringResource(R.string.error_generic)) },
        )
    }
}

@Composable
private fun EditorMessage(message: String, onClose: () -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(16.dp)) {
        CircleIconButton(
            icon = R.drawable.ic_close,
            contentDescription = stringResource(R.string.action_close),
            onClick = onClose,
            containerColor = SiteproofTheme.colors.card,
            contentColor = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            message,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(top = 24.dp),
        )
    }
}
