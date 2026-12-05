package app.siteproof.ui.editor

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.siteproof.R
import app.siteproof.domain.model.AddressSuggestions
import app.siteproof.ui.components.Overline
import app.siteproof.ui.theme.SiteproofTheme

/**
 * Site address with two shortcuts: "Use current location" (a button inside the
 * field) and suggestions from addresses used on earlier jobs (a list that opens
 * under the field while it has focus).
 *
 * Location permission is requested here, at the moment the user asks for it.
 * [onUseCurrentLocation] is only called once permission is granted.
 */
@Composable
fun AddressField(
    value: String,
    onValueChange: (String) -> Unit,
    recentAddresses: List<String>,
    locating: Boolean,
    error: String?,
    note: String?,
    onUseCurrentLocation: () -> Unit,
    onPermissionDenied: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var focused by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants.values.any { it }) onUseCurrentLocation() else onPermissionDenied()
    }
    val suggestions = if (focused && !locating) AddressSuggestions.match(recentAddresses, value) else emptyList()
    val useLocationLabel = stringResource(R.string.editor_use_location)

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(stringResource(R.string.editor_field_address)) },
            isError = error != null,
            supportingText = when {
                error != null -> ({ Text(error) })
                locating -> ({ Text(stringResource(R.string.editor_locating)) })
                note != null -> ({ Text(note) })
                else -> null
            },
            trailingIcon = {
                if (locating) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    IconButton(
                        onClick = {
                            if (hasLocationPermission(context)) {
                                onUseCurrentLocation()
                            } else {
                                permissionLauncher.launch(
                                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                                )
                            }
                        },
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_my_location),
                            contentDescription = useLocationLabel,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            },
            maxLines = 3,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused },
        )
        if (suggestions.isNotEmpty()) {
            SuggestionList(suggestions, onPick = onValueChange)
        }
    }
}

@Composable
private fun SuggestionList(suggestions: List<String>, onPick: (String) -> Unit) {
    val pickLabel = stringResource(R.string.editor_suggestion_pick)
    Surface(
        color = SiteproofTheme.colors.card,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Overline(
                stringResource(R.string.editor_suggestions_heading),
                color = SiteproofTheme.colors.meta,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
            )
            suggestions.forEachIndexed { index, address ->
                if (index > 0) HorizontalDivider(Modifier.padding(start = 48.dp), color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable(onClickLabel = pickLabel, role = Role.Button) { onPick(address) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Icon(
                        painterResource(R.drawable.ic_location),
                        contentDescription = null,
                        tint = SiteproofTheme.colors.meta,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        address,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun hasLocationPermission(context: Context): Boolean =
    listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION).any {
        context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
    }
