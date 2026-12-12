package app.siteproof.ui.entry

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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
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
import app.siteproof.domain.model.EntryInput
import app.siteproof.domain.model.EntryInputError
import app.siteproof.domain.model.EntryKind
import app.siteproof.domain.model.MeasurementInput
import app.siteproof.domain.model.NoteInput
import app.siteproof.ui.components.CircleIconButton
import app.siteproof.ui.format.TimeLabels
import app.siteproof.ui.format.currentLocale
import app.siteproof.ui.theme.SiteproofTheme
import java.time.Instant
import java.time.ZoneId

@Composable
fun EntryEditorRoute(
    container: AppContainer,
    jobId: String,
    kind: EntryKind,
    entryId: String?,
    onClose: () -> Unit,
) {
    val viewModel: EntryEditorViewModel = viewModel(
        factory = EntryEditorViewModel.factory(jobId, kind, entryId, container.entryRepository),
    )
    val load by viewModel.load.collectAsStateWithLifecycle()
    val save by viewModel.save.collectAsStateWithLifecycle()

    LaunchedEffect(save) { if (save == EntrySave.Done) onClose() }

    when (val l = load) {
        EntryLoad.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        EntryLoad.NotFound -> EntryMessage(stringResource(R.string.entry_not_found), onClose)
        EntryLoad.Failed -> EntryMessage(stringResource(R.string.error_generic), onClose)
        is EntryLoad.Ready -> EntryEditorScreen(
            kind = viewModel.kind,
            isNew = viewModel.isNew,
            initial = l.initial,
            capturedAt = l.capturedAt,
            now = remember { container.clock.instant() },
            zone = container.clock.zone,
            save = save,
            onSave = viewModel::save,
            onDelete = viewModel::delete,
            onAcknowledge = viewModel::acknowledge,
            onClose = onClose,
        )
    }
}

/**
 * Adds or edits a note (one large text box) or a measurement (what was
 * measured, and the value with its unit). Existing entries can be deleted.
 */
@Composable
fun EntryEditorScreen(
    kind: EntryKind,
    isNew: Boolean,
    initial: EntryInput,
    capturedAt: Instant?,
    now: Instant,
    zone: ZoneId,
    save: EntrySave,
    onSave: (EntryInput) -> Unit,
    onDelete: () -> Unit,
    onAcknowledge: () -> Unit,
    onClose: () -> Unit,
) {
    val locale = currentLocale()
    var text by rememberSaveable { mutableStateOf((initial as? NoteInput)?.text.orEmpty()) }
    var label by rememberSaveable { mutableStateOf((initial as? MeasurementInput)?.label.orEmpty()) }
    var value by rememberSaveable { mutableStateOf((initial as? MeasurementInput)?.value.orEmpty()) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val current: EntryInput = when (kind) {
        EntryKind.NOTE -> NoteInput(text)
        EntryKind.MEASUREMENT -> MeasurementInput(label, value)
    }
    val dirty = current.normalized() != initial.normalized()
    val errors = (save as? EntrySave.Invalid)?.errors.orEmpty()
    val busy = save == EntrySave.Working || save == EntrySave.Done
    val firstField = remember { FocusRequester() }
    val close = { if (dirty && !busy) confirmDiscard = true else onClose() }

    BackHandler(enabled = dirty && !busy) { confirmDiscard = true }
    LaunchedEffect(Unit) { if (isNew) firstField.requestFocus() }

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
                onClick = close,
                containerColor = SiteproofTheme.colors.card,
                contentColor = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                stringResource(title(kind, isNew)),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            Button(
                onClick = { onSave(current) },
                enabled = !busy,
                shape = RoundedCornerShape(22.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier.height(44.dp),
            ) {
                if (save == EntrySave.Working) {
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
            if (capturedAt != null) {
                Text(
                    stringResource(R.string.entry_added_at, TimeLabels.dayAndTime(capturedAt, now, zone, locale)),
                    style = MaterialTheme.typography.bodySmall,
                    color = SiteproofTheme.colors.meta,
                )
            }
            when (kind) {
                EntryKind.NOTE -> {
                    val error = when {
                        EntryInputError.TEXT_REQUIRED in errors -> stringResource(R.string.entry_error_text_required)
                        EntryInputError.TEXT_TOO_LONG in errors ->
                            pluralStringResource(R.plurals.entry_error_too_long, NoteInput.MAX_TEXT, NoteInput.MAX_TEXT)
                        else -> null
                    }
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { Text(stringResource(R.string.entry_note_label)) },
                        placeholder = { Text(stringResource(R.string.entry_note_hint)) },
                        isError = error != null,
                        supportingText = error?.let { { Text(it) } },
                        minLines = 6,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().focusRequester(firstField),
                    )
                }
                EntryKind.MEASUREMENT -> {
                    val labelError = when {
                        EntryInputError.LABEL_REQUIRED in errors -> stringResource(R.string.entry_error_label_required)
                        EntryInputError.LABEL_TOO_LONG in errors ->
                            pluralStringResource(R.plurals.entry_error_too_long, MeasurementInput.MAX_LABEL, MeasurementInput.MAX_LABEL)
                        else -> null
                    }
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it },
                        label = { Text(stringResource(R.string.entry_label_field)) },
                        placeholder = { Text(stringResource(R.string.entry_label_hint)) },
                        isError = labelError != null,
                        supportingText = labelError?.let { { Text(it) } },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().focusRequester(firstField),
                    )
                    val valueError = when {
                        EntryInputError.VALUE_REQUIRED in errors -> stringResource(R.string.entry_error_value_required)
                        EntryInputError.VALUE_TOO_LONG in errors ->
                            pluralStringResource(R.plurals.entry_error_too_long, MeasurementInput.MAX_VALUE, MeasurementInput.MAX_VALUE)
                        else -> null
                    }
                    OutlinedTextField(
                        value = value,
                        onValueChange = { value = it },
                        label = { Text(stringResource(R.string.entry_value_field)) },
                        placeholder = { Text(stringResource(R.string.entry_value_hint)) },
                        isError = valueError != null,
                        supportingText = { Text(valueError ?: stringResource(R.string.entry_value_help)) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.titleLarge,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { if (!busy) onSave(current) }),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            if (!isNew) {
                TextButton(
                    onClick = { confirmDelete = true },
                    enabled = !busy,
                    modifier = Modifier.height(48.dp),
                ) {
                    Icon(
                        painterResource(R.drawable.ic_delete),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(
                        stringResource(if (kind == EntryKind.NOTE) R.string.entry_delete_note else R.string.entry_delete_measurement),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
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
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = {
                Text(
                    stringResource(
                        if (kind == EntryKind.NOTE) R.string.entry_delete_note_title else R.string.entry_delete_measurement_title,
                    ),
                )
            },
            text = { Text(stringResource(R.string.entry_delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) {
                    Text(
                        stringResource(if (kind == EntryKind.NOTE) R.string.entry_delete_note else R.string.entry_delete_measurement),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
    if (save == EntrySave.Failed || save == EntrySave.Gone) {
        AlertDialog(
            onDismissRequest = onAcknowledge,
            confirmButton = {
                TextButton(onClick = {
                    onAcknowledge()
                    if (save == EntrySave.Gone) onClose()
                }) { Text(stringResource(android.R.string.ok)) }
            },
            text = { Text(stringResource(if (save == EntrySave.Gone) R.string.entry_gone else R.string.error_generic)) },
        )
    }
}

private fun title(kind: EntryKind, isNew: Boolean): Int = when (kind) {
    EntryKind.NOTE -> if (isNew) R.string.entry_new_note_title else R.string.entry_edit_note
    EntryKind.MEASUREMENT -> if (isNew) R.string.entry_new_measurement_title else R.string.entry_edit_measurement
}

@Composable
private fun EntryMessage(message: String, onClose: () -> Unit) {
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
