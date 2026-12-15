package app.siteproof.ui.entry

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.siteproof.R
import app.siteproof.domain.model.EntryInputError
import app.siteproof.domain.model.MeasurementInput
import app.siteproof.domain.model.NoteInput
import app.siteproof.ui.components.CircleIconButton
import app.siteproof.ui.theme.SiteproofTheme

/**
 * Which editor is open, as text so it survives rotation: "note:" (new),
 * "note:<id>", "measure:" (new) or "measure:<id>".
 */
object EntryEditing {
    fun newNote() = "note:"
    fun note(id: String) = "note:$id"
    fun newMeasurement() = "measure:"
    fun measurement(id: String) = "measure:$id"

    /** (isMeasurement, entryId or null for new); null if [key] is not an editor key. */
    fun parse(key: String): Pair<Boolean, String?>? = when {
        key.startsWith("note:") -> false to key.removePrefix("note:").ifEmpty { null }
        key.startsWith("measure:") -> true to key.removePrefix("measure:").ifEmpty { null }
        else -> null
    }
}

@Composable
private fun EditorShell(
    title: String,
    save: EntrySaveState,
    dirty: Boolean,
    onSave: () -> Unit,
    onDelete: (() -> Unit)?,
    onClose: () -> Unit,
    onReset: () -> Unit,
    content: @Composable () -> Unit,
) {
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val working = save == EntrySaveState.Working || save == EntrySaveState.Done
    val close: () -> Unit = { if (dirty && !working) confirmDiscard = true else onClose() }

    LaunchedEffect(save) {
        if (save == EntrySaveState.Done) {
            onReset()
            onClose()
        }
    }

    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().imePadding()) {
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
                    Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).semantics { heading() })
                    Button(
                        onClick = onSave,
                        enabled = !working,
                        shape = RoundedCornerShape(22.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier.height(44.dp),
                    ) {
                        if (working) {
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
                    content()
                    if (onDelete != null) {
                        Spacer(Modifier.height(8.dp))
                        TextButton(onClick = { confirmDelete = true }, enabled = !working) {
                            Icon(
                                painterResource(R.drawable.ic_delete),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.size(8.dp))
                            Text(stringResource(R.string.entry_delete), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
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
        if (confirmDelete && onDelete != null) {
            AlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text(stringResource(R.string.entry_delete_title)) },
                text = { Text(stringResource(R.string.entry_delete_body)) },
                confirmButton = {
                    TextButton(onClick = {
                        confirmDelete = false
                        onDelete()
                    }) { Text(stringResource(R.string.timeline_delete_confirm), color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = {
                    TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) }
                },
            )
        }
        val problem = when (save) {
            EntrySaveState.Failed -> R.string.error_generic
            EntrySaveState.Gone -> R.string.entry_gone
            else -> null
        }
        if (problem != null) {
            AlertDialog(
                onDismissRequest = {
                    onReset()
                    if (save == EntrySaveState.Gone) onClose()
                },
                confirmButton = {
                    TextButton(onClick = {
                        onReset()
                        if (save == EntrySaveState.Gone) onClose()
                    }) { Text(stringResource(android.R.string.ok)) }
                },
                text = { Text(stringResource(problem)) },
            )
        }
    }
}

/** Puts the cursor in the first field when a new item is being added. */
@Composable
private fun rememberAutoFocus(enabled: Boolean): FocusRequester {
    val requester = remember { FocusRequester() }
    LaunchedEffect(enabled) { if (enabled) runCatching { requester.requestFocus() } }
    return requester
}

@Composable
fun NoteEditor(
    entryId: String?,
    initialBody: String,
    save: EntrySaveState,
    onSave: (String?, NoteInput) -> Unit,
    onDelete: (String) -> Unit,
    onReset: () -> Unit,
    onClose: () -> Unit,
) {
    var body by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(initialBody, TextRange(initialBody.length)))
    }
    val errors = (save as? EntrySaveState.Invalid)?.errors.orEmpty()
    val focus = rememberAutoFocus(entryId == null)
    EditorShell(
        title = stringResource(if (entryId == null) R.string.note_new_title else R.string.note_edit_title),
        save = save,
        dirty = NoteInput(body.text).normalized() != NoteInput(initialBody).normalized(),
        onSave = { onSave(entryId, NoteInput(body.text)) },
        onDelete = entryId?.let { id -> { onDelete(id) } },
        onClose = onClose,
        onReset = onReset,
    ) {
        OutlinedTextField(
            value = body,
            onValueChange = { body = it },
            label = { Text(stringResource(R.string.note_field)) },
            isError = errors.isNotEmpty(),
            supportingText = when {
                EntryInputError.NOTE_REQUIRED in errors -> { { Text(stringResource(R.string.note_error_required)) } }
                EntryInputError.NOTE_TOO_LONG in errors -> {
                    { Text(stringResource(R.string.client_error_too_long, NoteInput.MAX_BODY)) }
                }
                else -> null
            },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            minLines = 6,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MeasurementEditor(
    entryId: String?,
    initialLabel: String,
    initialValue: String,
    recentLabels: List<String>,
    save: EntrySaveState,
    onSave: (String?, MeasurementInput) -> Unit,
    onDelete: (String) -> Unit,
    onReset: () -> Unit,
    onClose: () -> Unit,
) {
    var label by rememberSaveable { mutableStateOf(initialLabel) }
    var value by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(initialValue, TextRange(initialValue.length)))
    }
    val errors = (save as? EntrySaveState.Invalid)?.errors.orEmpty()
    val focus = rememberAutoFocus(entryId == null)
    EditorShell(
        title = stringResource(if (entryId == null) R.string.measure_new_title else R.string.measure_edit_title),
        save = save,
        dirty = MeasurementInput(label, value.text).normalized() != MeasurementInput(initialLabel, initialValue).normalized(),
        onSave = { onSave(entryId, MeasurementInput(label, value.text)) },
        onDelete = entryId?.let { id -> { onDelete(id) } },
        onClose = onClose,
        onReset = onReset,
    ) {
        OutlinedTextField(
            value = label,
            onValueChange = { label = it },
            label = { Text(stringResource(R.string.measure_field_label)) },
            placeholder = { Text(stringResource(R.string.measure_field_label_hint)) },
            isError = EntryInputError.LABEL_REQUIRED in errors || EntryInputError.LABEL_TOO_LONG in errors,
            supportingText = when {
                EntryInputError.LABEL_REQUIRED in errors -> { { Text(stringResource(R.string.measure_error_label_required)) } }
                EntryInputError.LABEL_TOO_LONG in errors -> {
                    { Text(stringResource(R.string.client_error_too_long, MeasurementInput.MAX_LABEL)) }
                }
                else -> null
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
        val suggestions = recentLabels.filter { it != label.trim() }.take(6)
        if (suggestions.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                suggestions.forEach { suggestion ->
                    AssistChip(onClick = { label = suggestion }, label = { Text(suggestion) })
                }
            }
        }
        OutlinedTextField(
            value = value,
            onValueChange = { value = it },
            label = { Text(stringResource(R.string.measure_field_value)) },
            placeholder = { Text(stringResource(R.string.measure_field_value_hint)) },
            isError = EntryInputError.VALUE_REQUIRED in errors || EntryInputError.VALUE_TOO_LONG in errors,
            supportingText = when {
                EntryInputError.VALUE_REQUIRED in errors -> { { Text(stringResource(R.string.measure_error_value_required)) } }
                EntryInputError.VALUE_TOO_LONG in errors -> {
                    { Text(stringResource(R.string.client_error_too_long, MeasurementInput.MAX_VALUE)) }
                }
                else -> null
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            stringResource(R.string.measure_units),
            style = MaterialTheme.typography.labelMedium,
            color = SiteproofTheme.colors.meta,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MeasurementUnits.forEach { unit ->
                AssistChip(
                    onClick = {
                        val updated = withUnit(value.text, unit)
                        value = TextFieldValue(updated, TextRange(updated.length))
                    },
                    label = { Text(unit) },
                )
            }
        }
    }
}
