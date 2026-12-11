package app.siteproof.ui.client

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.siteproof.R
import app.siteproof.data.repository.toInput
import app.siteproof.domain.model.Client
import app.siteproof.domain.model.ClientInput
import app.siteproof.domain.model.ClientInputError
import app.siteproof.domain.model.ClientSearch
import app.siteproof.ui.components.CircleIconButton
import app.siteproof.ui.theme.SiteproofTheme

/** Which client window is open. Encoded as text so it survives rotation and process death. */
private object Sheet {
    const val NONE = ""
    const val PICK = "pick"
    const val NEW = "new"
    const val EDIT_PREFIX = "edit:"
}

/**
 * The job's client: shows the chosen client and opens a picker to choose,
 * create or edit one. A new client saved from the picker is chosen at once.
 */
@Composable
fun ClientField(
    selectedId: String?,
    onSelect: (String?) -> Unit,
    clients: List<Client>?,
    save: ClientSaveState,
    onSaveClient: (clientId: String?, input: ClientInput) -> Unit,
    onResetSave: () -> Unit,
    error: String?,
    modifier: Modifier = Modifier,
) {
    var sheet by rememberSaveable { mutableStateOf(Sheet.NONE) }
    val selected = selectedId?.let { id -> clients?.firstOrNull { it.id == id } }
    val missing = selectedId != null && clients != null && selected == null

    LaunchedEffect(save) {
        val saved = save as? ClientSaveState.Saved ?: return@LaunchedEffect
        if (saved.created) {
            onSelect(saved.clientId)
            sheet = Sheet.NONE
        } else {
            sheet = Sheet.PICK
        }
        onResetSave()
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Surface(
            onClick = {
                onResetSave()
                sheet = Sheet.PICK
            },
            shape = RoundedCornerShape(16.dp),
            color = Color.Transparent,
            border = BorderStroke(
                1.dp,
                if (error != null || missing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier
                    .heightIn(min = 56.dp)
                    .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.client_field_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = SiteproofTheme.colors.meta,
                    )
                    when {
                        selected != null -> {
                            Text(selected.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            contactLine(selected)?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = SiteproofTheme.colors.meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        missing -> Text(
                            stringResource(R.string.client_missing),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.error,
                        )
                        selectedId != null -> Text("…", style = MaterialTheme.typography.bodyLarge)
                        else -> Text(
                            stringResource(R.string.client_field_empty),
                            style = MaterialTheme.typography.bodyLarge,
                            color = SiteproofTheme.colors.meta,
                        )
                    }
                }
                if (selectedId != null) {
                    IconButton(onClick = { onSelect(null) }) {
                        Icon(
                            painterResource(R.drawable.ic_close),
                            contentDescription = stringResource(R.string.client_remove),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                } else {
                    Icon(
                        painterResource(R.drawable.ic_chevron_right),
                        contentDescription = null,
                        tint = SiteproofTheme.colors.meta,
                        modifier = Modifier.padding(12.dp).size(20.dp),
                    )
                }
            }
        }
        // When the chosen client is missing the field already says so.
        if (error != null && !missing) {
            Text(
                error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 16.dp),
            )
        }
    }

    when {
        sheet == Sheet.PICK -> ClientPickerDialog(
            clients = clients,
            selectedId = selectedId,
            onPick = {
                onSelect(it)
                sheet = Sheet.NONE
            },
            onNew = {
                onResetSave()
                sheet = Sheet.NEW
            },
            onEdit = {
                onResetSave()
                sheet = Sheet.EDIT_PREFIX + it
            },
            onDismiss = { sheet = Sheet.NONE },
        )
        sheet == Sheet.NEW -> ClientFormDialog(
            isNew = true,
            initial = ClientInput(name = ""),
            save = save,
            onSave = { onSaveClient(null, it) },
            onResetSave = onResetSave,
            onClose = { sheet = Sheet.PICK },
        )
        sheet.startsWith(Sheet.EDIT_PREFIX) -> {
            val id = sheet.removePrefix(Sheet.EDIT_PREFIX)
            val client = clients?.firstOrNull { it.id == id }
            if (client == null) {
                // Still loading, or deleted meanwhile: go back to the list once loaded.
                LaunchedEffect(clients) { if (clients != null) sheet = Sheet.PICK }
            } else {
                ClientFormDialog(
                    isNew = false,
                    initial = client.toInput(),
                    save = save,
                    onSave = { onSaveClient(id, it) },
                    onResetSave = onResetSave,
                    onClose = { sheet = Sheet.PICK },
                )
            }
        }
    }
}

/** "07700 900123 · sam@example.com", or null when the client has neither. */
private fun contactLine(client: Client): String? =
    listOfNotNull(client.phone, client.email).joinToString(" · ").ifEmpty { null }

@Composable
private fun FullScreenDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            content()
        }
    }
}

@Composable
private fun DialogHeader(title: String, onClose: () -> Unit, action: @Composable () -> Unit = {}) {
    Row(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CircleIconButton(
            icon = R.drawable.ic_close,
            contentDescription = stringResource(R.string.action_close),
            onClick = onClose,
            containerColor = SiteproofTheme.colors.card,
            contentColor = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        action()
    }
}

@Composable
private fun ClientPickerDialog(
    clients: List<Client>?,
    selectedId: String?,
    onPick: (String) -> Unit,
    onNew: () -> Unit,
    onEdit: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    FullScreenDialog(onDismiss) {
        Column(Modifier.fillMaxSize().imePadding()) {
            DialogHeader(stringResource(R.string.client_picker_title), onDismiss)
            if (!clients.isNullOrEmpty()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.client_search)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp),
                )
            }
            val shown = clients?.let { ClientSearch.filter(it, query) }
            LazyColumn(Modifier.weight(1f).padding(top = 8.dp)) {
                item(key = "new") {
                    PickerRow(onClick = onNew, onClickLabel = null) {
                        Icon(
                            painterResource(R.drawable.ic_add),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            stringResource(R.string.client_new),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                when {
                    shown == null -> item(key = "loading") {
                        CircularProgressIndicator(Modifier.padding(24.dp).size(24.dp), strokeWidth = 2.dp)
                    }
                    clients.isNullOrEmpty() -> item(key = "empty") {
                        PickerMessage(stringResource(R.string.client_picker_empty))
                    }
                    shown.isEmpty() -> item(key = "no-match") {
                        PickerMessage(stringResource(R.string.client_picker_no_match, query.trim()))
                    }
                    else -> items(shown, key = { it.id }) { client ->
                        HorizontalDivider(Modifier.padding(start = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        ClientRow(
                            client = client,
                            selected = client.id == selectedId,
                            onPick = { onPick(client.id) },
                            onEdit = { onEdit(client.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerRow(onClick: () -> Unit, onClickLabel: String?, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClickLabel = onClickLabel, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) { content() }
}

@Composable
private fun PickerMessage(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = SiteproofTheme.colors.meta,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
    )
}

@Composable
private fun ClientRow(client: Client, selected: Boolean, onPick: () -> Unit, onEdit: () -> Unit) {
    PickerRow(onClick = onPick, onClickLabel = stringResource(R.string.client_pick)) {
        Column(Modifier.weight(1f)) {
            Text(client.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            contactLine(client)?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = SiteproofTheme.colors.meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (selected) {
            Icon(
                painterResource(R.drawable.ic_check),
                contentDescription = stringResource(R.string.client_selected),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        IconButton(onClick = onEdit) {
            Icon(
                painterResource(R.drawable.ic_edit),
                contentDescription = stringResource(R.string.client_edit_named, client.name),
                tint = SiteproofTheme.colors.meta,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun ClientFormDialog(
    isNew: Boolean,
    initial: ClientInput,
    save: ClientSaveState,
    onSave: (ClientInput) -> Unit,
    onResetSave: () -> Unit,
    onClose: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initial.name) }
    var phone by rememberSaveable { mutableStateOf(initial.phone) }
    var email by rememberSaveable { mutableStateOf(initial.email) }
    var address by rememberSaveable { mutableStateOf(initial.address) }
    var notes by rememberSaveable { mutableStateOf(initial.notes) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    val current = ClientInput(name, phone, email, address, notes)
    val dirty = current.normalized() != initial.normalized()
    val saving = save == ClientSaveState.Saving || save is ClientSaveState.Saved
    val errors = (save as? ClientSaveState.Invalid)?.errors.orEmpty()
    val close: () -> Unit = { if (dirty && !saving) confirmDiscard = true else onClose() }

    FullScreenDialog(onDismiss = close) {
        Column(Modifier.fillMaxSize().imePadding()) {
            DialogHeader(
                title = stringResource(if (isNew) R.string.client_new_title else R.string.client_edit_title),
                onClose = close,
            ) {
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
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                FormField(
                    value = name,
                    onValueChange = { name = it },
                    label = stringResource(R.string.client_field_name),
                    error = when {
                        ClientInputError.NAME_REQUIRED in errors -> stringResource(R.string.client_error_name_required)
                        ClientInputError.NAME_TOO_LONG in errors -> stringResource(R.string.client_error_too_long, ClientInput.MAX_NAME)
                        else -> null
                    },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                )
                FormField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = stringResource(R.string.client_field_phone),
                    error = when {
                        ClientInputError.PHONE_INVALID in errors -> stringResource(R.string.client_error_phone_invalid)
                        ClientInputError.PHONE_TOO_LONG in errors -> stringResource(R.string.client_error_too_long, ClientInput.MAX_PHONE)
                        else -> null
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Next),
                )
                FormField(
                    value = email,
                    onValueChange = { email = it },
                    label = stringResource(R.string.client_field_email),
                    error = when {
                        ClientInputError.EMAIL_INVALID in errors -> stringResource(R.string.client_error_email_invalid)
                        ClientInputError.EMAIL_TOO_LONG in errors -> stringResource(R.string.client_error_too_long, ClientInput.MAX_EMAIL)
                        else -> null
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                )
                FormField(
                    value = address,
                    onValueChange = { address = it },
                    label = stringResource(R.string.client_field_address),
                    error = if (ClientInputError.ADDRESS_TOO_LONG in errors) {
                        stringResource(R.string.client_error_too_long, ClientInput.MAX_ADDRESS)
                    } else {
                        null
                    },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                    singleLine = false,
                )
                FormField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = stringResource(R.string.client_field_notes),
                    error = if (ClientInputError.NOTES_TOO_LONG in errors) {
                        stringResource(R.string.client_error_too_long, ClientInput.MAX_NOTES)
                    } else {
                        null
                    },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    singleLine = false,
                    minLines = 3,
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
        val problem = when (save) {
            ClientSaveState.Failed -> R.string.error_generic
            ClientSaveState.NotFound -> R.string.client_missing
            else -> null
        }
        if (problem != null) {
            AlertDialog(
                onDismissRequest = onResetSave,
                confirmButton = { TextButton(onClick = onResetSave) { Text(stringResource(android.R.string.ok)) } },
                text = { Text(stringResource(problem)) },
            )
        }
    }
}

@Composable
private fun FormField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    error: String?,
    keyboardOptions: KeyboardOptions,
    singleLine: Boolean = true,
    minLines: Int = 1,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        singleLine = singleLine,
        minLines = minLines,
        maxLines = if (singleLine) 1 else 6,
        keyboardOptions = keyboardOptions,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    )
}
