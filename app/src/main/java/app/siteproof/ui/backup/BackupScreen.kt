package app.siteproof.ui.backup

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.siteproof.AppContainer
import app.siteproof.R
import app.siteproof.data.backup.BackupCounts
import app.siteproof.data.backup.BackupProblem
import app.siteproof.data.backup.RestorePlan
import app.siteproof.data.db.dao.BackupTotals
import app.siteproof.ui.components.CircleIconButton
import app.siteproof.ui.format.currentLocale
import app.siteproof.ui.theme.SiteproofTheme
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

@Composable
fun BackupRoute(container: AppContainer, files: BackupFiles, onBack: () -> Unit) {
    val viewModel: BackupViewModel = viewModel(factory = BackupViewModel.factory(container.backupManager, files, container.clock))
    val state by viewModel.state.collectAsStateWithLifecycle()

    // System file pickers: the user chooses where the backup goes and which file to restore,
    // so the app needs no storage permission.
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ZIP)) { uri ->
        if (uri != null) viewModel.backUpTo(uri)
    }
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.check(uri)
    }

    BackupScreen(
        state = state,
        zone = container.clock.zone,
        onBack = onBack,
        onBackUp = { saveLauncher.launch(viewModel.suggestedFileName()) },
        onRestore = { openLauncher.launch(RESTORE_TYPES) },
        onConfirmRestore = viewModel::confirmRestore,
        onCancelRestore = viewModel::cancelRestore,
        onDismissNotice = viewModel::dismissNotice,
    )
}

private const val ZIP = "application/zip"

/** Storage apps label zip files differently; a file that is not a backup is refused after reading. */
private val RESTORE_TYPES = arrayOf(ZIP, "application/x-zip-compressed", "application/octet-stream")

@Composable
fun BackupScreen(
    state: BackupUiState,
    zone: ZoneId,
    onBack: () -> Unit,
    onBackUp: () -> Unit,
    onRestore: () -> Unit,
    onConfirmRestore: () -> Unit,
    onCancelRestore: () -> Unit,
    onDismissNotice: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = currentLocale()
    val colors = SiteproofTheme.colors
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
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.backup_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() },
                )
                val last = state.lastBackupAt?.let {
                    stringResource(R.string.backup_last, DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(it.atZone(zone)))
                } ?: stringResource(R.string.backup_never)
                Text(last, style = MaterialTheme.typography.bodySmall, color = colors.meta, maxLines = 1)
            }
        }
        val scroll = rememberScrollState()
        // The outcome appears at the top; bring it into view even if the user scrolled to Restore.
        LaunchedEffect(state.notice) {
            if (state.notice != null) scroll.animateScrollTo(0)
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(scroll)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(18.dp))
            state.notice?.let {
                Notice(it, onDismissNotice)
                Spacer(Modifier.height(14.dp))
            }
            Section(
                icon = R.drawable.ic_backup,
                title = stringResource(R.string.backup_section_title),
                body = stringResource(R.string.backup_section_body),
            ) {
                Text(
                    totalsText(state.totals),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 10.dp),
                )
                Text(
                    stringResource(R.string.backup_where),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.meta,
                    modifier = Modifier.padding(top = 6.dp),
                )
                val task = state.task
                if (task is BackupTask.BackingUp) {
                    Progress(task.progress, R.string.backup_working, R.string.backup_working_percent)
                } else {
                    ActionButton(stringResource(R.string.backup_button), primary = true, enabled = !state.busy, onClick = onBackUp)
                }
            }
            Spacer(Modifier.height(14.dp))
            Section(
                icon = R.drawable.ic_restore,
                title = stringResource(R.string.restore_section_title),
                body = stringResource(R.string.restore_section_body),
            ) {
                when (val task = state.task) {
                    is BackupTask.Checking -> Progress(task.progress, R.string.restore_checking, R.string.restore_checking_percent)
                    is BackupTask.Restoring -> Progress(task.progress, R.string.restore_working, R.string.restore_working_percent)
                    else -> ActionButton(stringResource(R.string.restore_button), primary = false, enabled = !state.busy, onClick = onRestore)
                }
            }
            Text(
                stringResource(R.string.backup_privacy_note),
                style = MaterialTheme.typography.bodySmall,
                color = colors.meta,
                modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 12.dp, bottom = 24.dp),
            )
        }
    }
    (state.task as? BackupTask.Confirm)?.let { ConfirmDialog(it.plan, zone, onConfirmRestore, onCancelRestore) }
}

@Composable
private fun totalsText(totals: BackupTotals?): String {
    if (totals == null) return ""
    if (totals.jobs == 0 && totals.clients == 0 && totals.photos == 0 && totals.voiceNotes == 0) {
        return stringResource(R.string.backup_nothing_yet)
    }
    val context = LocalContext.current
    return listOfNotNull(
        pluralStringResource(R.plurals.count_jobs, totals.jobs, totals.jobs),
        totals.clients.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.count_clients, it, it) },
        totals.photos.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.count_photos, it, it) },
        totals.voiceNotes.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.count_voice_notes, it, it) },
        totals.mediaBytes.takeIf { it > 0 }?.let { stringResource(R.string.backup_size, Formatter.formatShortFileSize(context, it)) },
    ).joinToString(" · ")
}

/** "2 jobs, 1 client, 14 photos and 3 notes"-style list of what is non-zero. */
@Composable
private fun countsText(counts: BackupCounts): String {
    val parts = listOfNotNull(
        counts.jobs.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.count_jobs, it, it) },
        counts.clients.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.count_clients, it, it) },
        counts.photos.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.count_photos, it, it) },
        counts.voiceNotes.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.count_voice_notes, it, it) },
        counts.notes.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.count_notes, it, it) },
    )
    return parts.joinToString(", ")
}

@Composable
private fun Section(
    @DrawableRes icon: Int,
    title: String,
    body: String,
    content: @Composable () -> Unit,
) {
    Surface(shape = RoundedCornerShape(22.dp), color = SiteproofTheme.colors.card, shadowElevation = 1.dp) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier
                        .size(36.dp)
                        .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(20.dp))
                }
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            }
            Text(
                body,
                style = MaterialTheme.typography.bodyMedium,
                color = SiteproofTheme.colors.meta,
                modifier = Modifier.padding(top = 10.dp),
            )
            content()
        }
    }
}

@Composable
private fun ActionButton(text: String, primary: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        colors = if (primary) {
            ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)
        } else {
            ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSurface,
            )
        },
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp).height(52.dp),
    ) {
        Text(text, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun Progress(fraction: Float?, label: Int, labelPercent: Int) {
    val percent = fraction?.let { (it * 100).roundToInt() }
    Column(
        Modifier
            .padding(top = 18.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            if (percent == null) stringResource(label) else stringResource(labelPercent, percent),
            style = MaterialTheme.typography.bodyMedium,
        )
        if (fraction == null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        } else {
            LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun Notice(notice: BackupNotice, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val failed = notice is BackupNotice.BackupFailed || notice is BackupNotice.RestoreFailed
    val title: String
    val lines = mutableListOf<String>()
    when (notice) {
        is BackupNotice.BackedUp -> {
            title = stringResource(R.string.backup_done, Formatter.formatShortFileSize(context, notice.result.bytes))
            notice.result.missingFiles.takeIf { it > 0 }?.let { lines += pluralStringResource(R.plurals.backup_done_missing, it, it) }
            notice.result.damagedFiles.takeIf { it > 0 }?.let { lines += pluralStringResource(R.plurals.backup_done_damaged, it, it) }
        }
        BackupNotice.BackupFailed -> title = stringResource(R.string.backup_failed)
        is BackupNotice.Restored -> title = countsText(notice.added).let {
            if (it.isEmpty()) stringResource(R.string.restore_done_plain) else stringResource(R.string.restore_done, it)
        }
        BackupNotice.NothingNew -> title = stringResource(R.string.restore_nothing_new)
        is BackupNotice.RestoreFailed -> {
            title = stringResource(R.string.restore_failed_title)
            lines += when (val problem = notice.problem) {
                BackupProblem.NotABackup -> stringResource(R.string.restore_failed_not_backup)
                BackupProblem.TooNew -> stringResource(R.string.restore_failed_too_new)
                is BackupProblem.Damaged -> stringResource(R.string.restore_failed_damaged)
                BackupProblem.Conflict -> stringResource(R.string.restore_failed_conflict)
                is BackupProblem.NoSpace -> stringResource(
                    R.string.restore_failed_space,
                    Formatter.formatShortFileSize(context, problem.neededBytes),
                    Formatter.formatShortFileSize(context, problem.availableBytes),
                )
                BackupProblem.Unreadable -> stringResource(R.string.restore_failed_unreadable)
                null -> stringResource(R.string.restore_failed_other)
            }
        }
    }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (failed) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
        contentColor = if (failed) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(Modifier.padding(start = 16.dp, top = 6.dp, bottom = 12.dp, end = 4.dp)) {
            Column(Modifier.weight(1f).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
            Spacer(Modifier.width(4.dp))
            IconButton(onClick = onDismiss) {
                Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.backup_dismiss), modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun ConfirmDialog(plan: RestorePlan, zone: ZoneId, onConfirm: () -> Unit, onCancel: () -> Unit) {
    val locale = currentLocale()
    val made = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale).format(plan.createdAt.atZone(zone))
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.restore_confirm_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.restore_confirm_made, made))
                countsText(plan.toAdd).takeIf { it.isNotEmpty() }?.let { Text(stringResource(R.string.restore_confirm_adds, it)) }
                if (plan.jobsAlreadyHere > 0) {
                    Text(pluralStringResource(R.plurals.restore_confirm_kept, plan.jobsAlreadyHere, plan.jobsAlreadyHere))
                }
            }
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.restore_confirm_button)) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(android.R.string.cancel)) } },
    )
}
