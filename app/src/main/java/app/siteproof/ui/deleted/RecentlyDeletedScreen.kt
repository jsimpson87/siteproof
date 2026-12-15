package app.siteproof.ui.deleted

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.siteproof.AppContainer
import app.siteproof.R
import app.siteproof.domain.model.DeletedJob
import app.siteproof.ui.components.CircleIconButton
import app.siteproof.ui.components.EmptyState
import app.siteproof.ui.components.MonogramTile
import app.siteproof.ui.format.TimeLabels
import app.siteproof.ui.format.currentLocale
import app.siteproof.ui.theme.SiteproofTheme
import java.time.Instant
import java.time.ZoneId

@Composable
fun RecentlyDeletedRoute(container: AppContainer, onBack: () -> Unit) {
    val viewModel: RecentlyDeletedViewModel = viewModel(
        factory = RecentlyDeletedViewModel.factory(container.recentlyDeletedRepository),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val event by viewModel.event.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val message = event?.let { eventText(it) }

    LaunchedEffect(event) {
        if (event != null) {
            message?.let { snackbar.showSnackbar(it) }
            viewModel.eventHandled()
        }
    }

    RecentlyDeletedScreen(
        state = state,
        now = remember(state.jobs) { container.clock.instant() },
        zone = container.clock.zone,
        snackbar = snackbar,
        onBack = onBack,
        onRestore = viewModel::restore,
        onDelete = viewModel::askDelete,
        onDeleteAll = viewModel::askDeleteAll,
        onConfirmDelete = viewModel::confirmDelete,
        onCancelDelete = viewModel::cancelDelete,
    )
}

@Composable
private fun eventText(event: RecentlyDeletedEvent): String = when (event) {
    is RecentlyDeletedEvent.Restored -> stringResource(R.string.deleted_restored, event.title)
    is RecentlyDeletedEvent.Removed -> stringResource(R.string.deleted_removed, event.title)
    is RecentlyDeletedEvent.RemovedAll -> pluralStringResource(R.plurals.deleted_removed_all, event.count, event.count)
    RecentlyDeletedEvent.Failed -> stringResource(R.string.deleted_failed)
}

@Composable
fun RecentlyDeletedScreen(
    state: RecentlyDeletedUiState,
    now: Instant,
    zone: ZoneId,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onRestore: (DeletedJob) -> Unit,
    onDelete: (DeletedJob) -> Unit,
    onDeleteAll: () -> Unit,
    onConfirmDelete: () -> Unit,
    onCancelDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SiteproofTheme.colors
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp),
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
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.deleted_title),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        stringResource(R.string.deleted_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.meta,
                        maxLines = 1,
                    )
                }
                if (state.jobs.size > 1) {
                    TextButton(onClick = onDeleteAll, enabled = !state.working) {
                        Text(stringResource(R.string.deleted_empty_all), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            when {
                state.loading -> Unit
                state.error -> EmptyState(stringResource(R.string.error_generic), "", Modifier.padding(top = 40.dp))
                state.jobs.isEmpty() -> EmptyState(
                    stringResource(R.string.deleted_empty_title),
                    stringResource(R.string.deleted_empty_body),
                    Modifier.padding(top = 40.dp),
                )
                else -> LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(state.jobs, key = { it.job.id }) { job ->
                        DeletedJobCard(job, now, zone, enabled = !state.working, onRestore = { onRestore(job) }, onDelete = { onDelete(job) })
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp))
    }
    state.confirm?.let { ConfirmDialog(it, onConfirmDelete, onCancelDelete) }
}

@Composable
private fun DeletedJobCard(
    item: DeletedJob,
    now: Instant,
    zone: ZoneId,
    enabled: Boolean,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    val locale = currentLocale()
    val job = item.job
    val meta = SiteproofTheme.colors.meta
    Surface(shape = RoundedCornerShape(22.dp), color = SiteproofTheme.colors.card, shadowElevation = 1.dp) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                MonogramTile(job.title, size = 44.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(job.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    listOfNotNull(job.clientName, job.siteAddress).filter { it.isNotBlank() }.joinToString(" · ").takeIf { it.isNotEmpty() }?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    val counts = listOfNotNull(
                        job.photoCount.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.count_photos, it, it) },
                        job.noteCount.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.count_notes, it, it) },
                    ).joinToString(" · ")
                    if (counts.isNotEmpty()) Text(counts, style = MaterialTheme.typography.bodySmall, color = meta)
                }
            }
            val days = item.daysLeft(now)
            val left = if (days == 0) stringResource(R.string.deleted_due) else pluralStringResource(R.plurals.deleted_days_left, days, days)
            val deleted = stringResource(R.string.deleted_when, TimeLabels.timeOrDate(item.deletedAt, now, zone, locale))
            Text(
                "$deleted · $left",
                style = MaterialTheme.typography.bodySmall,
                color = if (days <= 3) MaterialTheme.colorScheme.error else meta,
                modifier = Modifier.padding(top = 12.dp),
            )
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onRestore,
                    enabled = enabled,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    modifier = Modifier.weight(1f).height(44.dp),
                ) { Text(stringResource(R.string.deleted_restore), style = MaterialTheme.typography.labelLarge) }
                TextButton(
                    onClick = onDelete,
                    enabled = enabled,
                    modifier = Modifier.weight(1f).height(44.dp),
                ) { Text(stringResource(R.string.deleted_delete_forever), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
}

@Composable
private fun ConfirmDialog(confirm: ConfirmDelete, onConfirm: () -> Unit, onCancel: () -> Unit) {
    val (title, body) = when (confirm) {
        is ConfirmDelete.One -> stringResource(R.string.deleted_confirm_one_title, confirm.job.job.title) to
            stringResource(R.string.deleted_confirm_one_body)
        is ConfirmDelete.All -> pluralStringResource(R.plurals.deleted_confirm_all_title, confirm.count, confirm.count) to
            stringResource(R.string.deleted_confirm_all_body)
    }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.deleted_delete_forever), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(android.R.string.cancel)) } },
    )
}
