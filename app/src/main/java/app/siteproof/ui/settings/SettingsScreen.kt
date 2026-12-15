package app.siteproof.ui.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.siteproof.AppContainer
import app.siteproof.BuildConfig
import app.siteproof.R
import app.siteproof.ui.components.CircleIconButton
import app.siteproof.ui.components.Overline
import app.siteproof.ui.format.currentLocale
import app.siteproof.ui.theme.SiteproofTheme
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun SettingsRoute(
    container: AppContainer,
    onBack: () -> Unit,
    onBusinessProfile: () -> Unit,
    onBackup: () -> Unit,
    onRecentlyDeleted: () -> Unit,
) {
    val viewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModel.factory(
            container.businessProfileRepository,
            container.lastBackupStore.lastBackupAt,
            container.recentlyDeletedRepository,
        ),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    SettingsScreen(
        state = state,
        zone = container.clock.zone,
        version = BuildConfig.VERSION_NAME,
        onBack = onBack,
        onBusinessProfile = onBusinessProfile,
        onBackup = onBackup,
        onRecentlyDeleted = onRecentlyDeleted,
    )
}

/** Settings (S-1): where the business profile, backups and Recently deleted live. */
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    zone: ZoneId,
    version: String,
    onBack: () -> Unit,
    onBusinessProfile: () -> Unit,
    onBackup: () -> Unit,
    onRecentlyDeleted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SiteproofTheme.colors
    val locale = currentLocale()
    Column(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircleIconButton(
                icon = R.drawable.ic_arrow_back,
                contentDescription = stringResource(R.string.action_back),
                onClick = onBack,
                containerColor = colors.card,
                contentColor = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                stringResource(R.string.settings_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(12.dp))
            Group(stringResource(R.string.settings_section_reports)) {
                val details = state.profile.details.normalized()
                SettingsRow(
                    icon = R.drawable.ic_business,
                    title = stringResource(R.string.settings_business),
                    summary = when {
                        details.name.isNotEmpty() -> details.name
                        state.profile.logoPath != null -> stringResource(R.string.settings_business_logo_only)
                        else -> stringResource(R.string.settings_business_empty)
                    },
                    onClick = onBusinessProfile,
                )
            }
            Group(stringResource(R.string.settings_section_data)) {
                SettingsRow(
                    icon = R.drawable.ic_backup,
                    title = stringResource(R.string.backup_action),
                    summary = state.lastBackupAt?.let {
                        stringResource(R.string.backup_last, DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(it.atZone(zone)))
                    } ?: stringResource(R.string.backup_never),
                    onClick = onBackup,
                )
                HorizontalDivider(Modifier.padding(start = 64.dp), color = MaterialTheme.colorScheme.outlineVariant)
                SettingsRow(
                    icon = R.drawable.ic_delete,
                    title = stringResource(R.string.deleted_title),
                    summary = if (state.deletedCount == 0) {
                        stringResource(R.string.settings_deleted_none)
                    } else {
                        stringResource(
                            R.string.settings_deleted_some,
                            pluralStringResource(R.plurals.count_jobs, state.deletedCount, state.deletedCount),
                        )
                    },
                    onClick = onRecentlyDeleted,
                )
            }
            Group(stringResource(R.string.settings_section_about)) {
                SettingsRow(
                    icon = R.drawable.ic_info,
                    title = stringResource(R.string.settings_version, version),
                    summary = stringResource(R.string.settings_about_body),
                    onClick = null,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Overline(
        title,
        color = SiteproofTheme.colors.meta,
        modifier = Modifier.padding(start = 6.dp, top = 18.dp, bottom = 8.dp).semantics { heading() },
    )
    Surface(shape = RoundedCornerShape(22.dp), color = SiteproofTheme.colors.card, shadowElevation = 1.dp) {
        Column(Modifier.fillMaxWidth()) { content() }
    }
}

/** One line of settings; [onClick] null for information only. */
@Composable
private fun SettingsRow(@DrawableRes icon: Int, title: String, summary: String, onClick: (() -> Unit)?) {
    Row(
        Modifier
            .fillMaxWidth()
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier
                .size(36.dp)
                .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                summary,
                style = MaterialTheme.typography.bodySmall,
                color = SiteproofTheme.colors.meta,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onClick != null) {
            Icon(
                painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = SiteproofTheme.colors.meta,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
