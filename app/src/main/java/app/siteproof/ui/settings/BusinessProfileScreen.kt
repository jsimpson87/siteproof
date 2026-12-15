package app.siteproof.ui.settings

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.siteproof.AppContainer
import app.siteproof.R
import app.siteproof.data.files.LogoProblem
import app.siteproof.domain.model.BusinessDetails
import app.siteproof.domain.model.BusinessField
import app.siteproof.domain.model.BusinessFieldError
import app.siteproof.domain.model.BusinessProfile
import app.siteproof.ui.components.CircleIconButton
import app.siteproof.ui.components.PhotoImage
import app.siteproof.ui.theme.SiteproofTheme

@Composable
fun BusinessProfileRoute(container: AppContainer, onClose: () -> Unit) {
    val viewModel: BusinessProfileViewModel = viewModel(
        factory = BusinessProfileViewModel.factory(container.businessProfileRepository) { uri ->
            container.appContext.contentResolver.openInputStream(uri)
        },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    // The system photo picker: no storage permission needed.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.chooseLogo(uri)
    }
    LaunchedEffect(state.save) {
        if (state.save == ProfileSave.Saved) onClose()
    }
    if (!state.loaded) return
    BusinessProfileScreen(
        state = state,
        onSave = viewModel::save,
        onEdited = viewModel::clearErrors,
        onAcknowledgeFailure = viewModel::acknowledgeFailure,
        onChooseLogo = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onRemoveLogo = viewModel::removeLogo,
        onClose = onClose,
    )
}

@Composable
fun BusinessProfileScreen(
    state: BusinessProfileUiState,
    onSave: (BusinessDetails) -> Unit,
    onEdited: () -> Unit,
    onAcknowledgeFailure: () -> Unit,
    onChooseLogo: () -> Unit,
    onRemoveLogo: () -> Unit,
    onClose: () -> Unit,
) {
    val initial = state.profile.details
    var name by rememberSaveable { mutableStateOf(initial.name) }
    var phone by rememberSaveable { mutableStateOf(initial.phone) }
    var email by rememberSaveable { mutableStateOf(initial.email) }
    var address by rememberSaveable { mutableStateOf(initial.address) }
    var licence by rememberSaveable { mutableStateOf(initial.licenceNumber) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    val current = BusinessDetails(name, phone, email, address, licence)
    val saving = state.save == ProfileSave.Saving || state.save == ProfileSave.Saved
    val dirty = current.normalized() != initial.normalized()
    val errors = (state.save as? ProfileSave.Invalid)?.errors.orEmpty()
    val colors = SiteproofTheme.colors

    BackHandler(enabled = dirty && !saving) { confirmDiscard = true }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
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
                containerColor = colors.card,
                contentColor = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                stringResource(R.string.business_title),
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
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                stringResource(R.string.business_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.meta,
            )
            LogoCard(state.profile, state.logo, onChooseLogo, onRemoveLogo)

            fun edit(set: () -> Unit) {
                set()
                if (errors.isNotEmpty()) onEdited()
            }
            ProfileField(
                value = name, onValueChange = { edit { name = it } }, label = R.string.business_field_name,
                error = errors[BusinessField.NAME], field = BusinessField.NAME,
                keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            )
            ProfileField(
                value = phone, onValueChange = { edit { phone = it } }, label = R.string.business_field_phone,
                error = errors[BusinessField.PHONE], field = BusinessField.PHONE,
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Next),
            )
            ProfileField(
                value = email, onValueChange = { edit { email = it } }, label = R.string.business_field_email,
                error = errors[BusinessField.EMAIL], field = BusinessField.EMAIL,
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
            )
            ProfileField(
                value = address, onValueChange = { edit { address = it } }, label = R.string.business_field_address,
                error = errors[BusinessField.ADDRESS], field = BusinessField.ADDRESS,
                keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                singleLine = false,
            )
            ProfileField(
                value = licence, onValueChange = { edit { licence = it } }, label = R.string.business_field_licence,
                error = errors[BusinessField.LICENCE], field = BusinessField.LICENCE,
                keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Done),
                hint = stringResource(R.string.business_field_licence_hint),
            )
            Spacer(Modifier.height(16.dp))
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
    if (state.save == ProfileSave.Failed) {
        AlertDialog(
            onDismissRequest = onAcknowledgeFailure,
            confirmButton = { TextButton(onClick = onAcknowledgeFailure) { Text(stringResource(android.R.string.ok)) } },
            text = { Text(stringResource(R.string.error_generic)) },
        )
    }
}

@Composable
private fun ProfileField(
    value: String,
    onValueChange: (String) -> Unit,
    label: Int,
    error: BusinessFieldError?,
    field: BusinessField,
    keyboard: KeyboardOptions,
    singleLine: Boolean = true,
    hint: String? = null,
) {
    val message = when (error) {
        BusinessFieldError.TOO_LONG -> pluralStringResource(R.plurals.business_error_too_long, field.maxLength, field.maxLength)
        BusinessFieldError.INVALID -> stringResource(R.string.business_error_email)
        null -> hint
    }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(label)) },
        isError = error != null,
        supportingText = message?.let { { Text(it) } },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 2,
        keyboardOptions = keyboard,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun LogoCard(profile: BusinessProfile, task: LogoTask, onChoose: () -> Unit, onRemove: () -> Unit) {
    val colors = SiteproofTheme.colors
    val working = task == LogoTask.Working
    Surface(shape = RoundedCornerShape(22.dp), color = colors.card, shadowElevation = 1.dp) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(
                    Modifier
                        .size(width = 112.dp, height = 72.dp)
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                        .padding(8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val logo = profile.logoPath
                    when {
                        working -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                        logo != null -> PhotoImage(
                            relativePath = logo,
                            maxSidePx = 400,
                            contentDescription = stringResource(R.string.business_logo_description),
                            contentScale = ContentScale.Fit,
                            placeholder = androidx.compose.ui.graphics.Color.Transparent,
                            modifier = Modifier.fillMaxSize(),
                        )
                        else -> Icon(
                            painterResource(R.drawable.ic_image),
                            contentDescription = null,
                            tint = colors.meta,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.business_logo), style = MaterialTheme.typography.titleSmall)
                    Text(
                        when {
                            working -> stringResource(R.string.business_logo_working)
                            profile.logoPath == null -> stringResource(R.string.business_logo_none)
                            else -> stringResource(R.string.business_logo_hint)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.meta,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
            (task as? LogoTask.Failed)?.let {
                Text(
                    stringResource(
                        when (it.problem) {
                            LogoProblem.NOT_AN_IMAGE -> R.string.business_logo_not_image
                            LogoProblem.TOO_LARGE -> R.string.business_logo_too_large
                            LogoProblem.UNREADABLE -> R.string.business_logo_failed
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onChoose,
                    enabled = !working,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    modifier = Modifier.height(44.dp),
                ) {
                    Text(
                        stringResource(if (profile.logoPath == null) R.string.business_logo_choose else R.string.business_logo_change),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                if (profile.logoPath != null) {
                    OutlinedButton(
                        onClick = onRemove,
                        enabled = !working,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.height(44.dp),
                    ) {
                        Text(stringResource(R.string.business_logo_remove), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
