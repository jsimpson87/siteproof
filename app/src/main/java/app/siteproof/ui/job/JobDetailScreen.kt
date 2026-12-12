package app.siteproof.ui.job

import android.Manifest
import androidx.annotation.DrawableRes
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.siteproof.AppContainer
import app.siteproof.R
import app.siteproof.domain.model.EntryKind
import app.siteproof.domain.model.Job
import app.siteproof.domain.model.JobEntry
import app.siteproof.domain.model.JobStatus
import app.siteproof.domain.model.VoiceNote
import app.siteproof.ui.camera.hasCameraPermission
import app.siteproof.ui.camera.openAppSettings
import app.siteproof.ui.components.CircleIconButton
import app.siteproof.ui.components.EmptyState
import app.siteproof.ui.components.HeroStat
import app.siteproof.ui.components.IconText
import app.siteproof.ui.components.LiveDot
import app.siteproof.ui.components.Overline
import app.siteproof.ui.components.StatusBarIcons
import app.siteproof.ui.format.currentLocale
import app.siteproof.ui.format.TimeLabels
import app.siteproof.ui.theme.SiteproofTheme
import app.siteproof.ui.voice.hasMicrophonePermission
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

@Composable
fun JobDetailRoute(
    container: AppContainer,
    jobId: String,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onDeleted: (String) -> Unit,
    onTakePhoto: (String) -> Unit,
    onOpenPhoto: (jobId: String, photoId: String) -> Unit,
    onAddEntry: (jobId: String, kind: EntryKind) -> Unit = { _, _ -> },
    onOpenEntry: (jobId: String, entry: JobEntry) -> Unit = { _, _ -> },
    onRecord: (jobId: String) -> Unit = {},
    onReport: (jobId: String) -> Unit = {},
) {
    val viewModel: JobDetailViewModel = viewModel(
        factory = JobDetailViewModel.factory(
            jobId,
            container.jobRepository,
            container.photoRepository,
            container.entryRepository,
            container.voiceRepository,
        ),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val event by viewModel.event.collectAsStateWithLifecycle()
    var actionFailed by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var cameraDenied by rememberSaveable { mutableStateOf(false) }
    // Camera permission is asked for here, when the user taps Photo (not at install or launch).
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onTakePhoto(jobId) else cameraDenied = true
    }
    var microphoneDenied by rememberSaveable { mutableStateOf(false) }
    // Microphone permission is asked for when the user taps Voice.
    val microphonePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onRecord(jobId) else microphoneDenied = true
    }
    // Playback stops when leaving the job or the app.
    val player = container.voicePlayer
    DisposableEffect(player) { onDispose { player.stop() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { player.stop() }

    LaunchedEffect(event) {
        when (val e = event) {
            is JobDetailEvent.Deleted -> onDeleted(e.jobId)
            JobDetailEvent.ActionFailed -> actionFailed = true
            null -> Unit
        }
        if (event != null) viewModel.eventHandled()
    }

    JobDetailScreen(
        state = state,
        now = remember(state) { container.clock.instant() },
        zone = container.clock.zone,
        onBack = onBack,
        onEdit = { onEdit(jobId) },
        onSetStatus = viewModel::setStatus,
        onDelete = viewModel::delete,
        onTakePhoto = {
            if (hasCameraPermission(context)) onTakePhoto(jobId) else cameraPermission.launch(Manifest.permission.CAMERA)
        },
        onOpenPhoto = { onOpenPhoto(jobId, it) },
        onAddEntry = { onAddEntry(jobId, it) },
        onOpenEntry = { onOpenEntry(jobId, it) },
        onReport = { onReport(jobId) },
        onRecord = {
            if (hasMicrophonePermission(context)) {
                onRecord(jobId)
            } else {
                microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
            }
        },
        onDeleteVoiceNote = { note ->
            if (player.state.value.path == note.relativePath) player.stop()
            viewModel.deleteVoiceNote(note.id)
        },
    )
    if (microphoneDenied) {
        AlertDialog(
            onDismissRequest = { microphoneDenied = false },
            title = { Text(stringResource(R.string.voice_permission_title)) },
            text = { Text(stringResource(R.string.voice_permission_body)) },
            confirmButton = {
                TextButton(onClick = {
                    microphoneDenied = false
                    openAppSettings(context)
                }) { Text(stringResource(R.string.camera_open_settings)) }
            },
            dismissButton = {
                TextButton(onClick = { microphoneDenied = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
    if (cameraDenied) {
        AlertDialog(
            onDismissRequest = { cameraDenied = false },
            title = { Text(stringResource(R.string.camera_permission_title)) },
            text = { Text(stringResource(R.string.camera_permission_body)) },
            confirmButton = {
                TextButton(onClick = {
                    cameraDenied = false
                    openAppSettings(context)
                }) { Text(stringResource(R.string.camera_open_settings)) }
            },
            dismissButton = {
                TextButton(onClick = { cameraDenied = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
    if (actionFailed) {
        AlertDialog(
            onDismissRequest = { actionFailed = false },
            confirmButton = { TextButton(onClick = { actionFailed = false }) { Text(stringResource(android.R.string.ok)) } },
            text = { Text(stringResource(R.string.error_generic)) },
        )
    }
}

@Composable
fun JobDetailScreen(
    state: JobDetailUiState,
    now: Instant,
    zone: ZoneId,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onSetStatus: (JobStatus) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    onTakePhoto: () -> Unit = {},
    onOpenPhoto: (String) -> Unit = {},
    onAddEntry: (EntryKind) -> Unit = {},
    onOpenEntry: (JobEntry) -> Unit = {},
    onRecord: () -> Unit = {},
    onDeleteVoiceNote: (VoiceNote) -> Unit = {},
    onReport: () -> Unit = {},
) {
    val colors = SiteproofTheme.colors
    val locale = currentLocale()
    val canCapture = state.job != null && state.job.status != JobStatus.ARCHIVED
    val scroll = rememberScrollState()
    // When something new lands on the timeline (it goes at the end), scroll it into view.
    var itemsSeen by rememberSaveable { mutableIntStateOf(-1) }
    val itemCount = state.photos.size + state.entries.size + state.voiceNotes.size
    LaunchedEffect(state.loading, itemCount) {
        if (state.loading) return@LaunchedEffect
        if (itemsSeen in 0 until itemCount) {
            withFrameNanos { } // let the new card be laid out first
            scroll.animateScrollTo(scroll.maxValue)
        }
        itemsSeen = itemCount
    }
    StatusBarIcons(light = true)
    Box(modifier.fillMaxSize()) {
    Column(
        Modifier
            .fillMaxSize()
            .background(colors.hero),
    ) {
        Column(
            Modifier
                .statusBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            HeaderActions(job = state.job, onBack = onBack, onReport = onReport, onEdit = onEdit, onSetStatus = onSetStatus, onDelete = onDelete)
            state.job?.let { job -> HeroSummary(job, now, zone, locale) }
        }
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(scroll)
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = if (canCapture) DOCK_CLEARANCE else 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when {
                state.notFound -> EmptyState(stringResource(R.string.job_not_found), "")
                state.error -> EmptyState(stringResource(R.string.error_generic), "")
                state.job != null -> JobBody(
                    state.job,
                    TimelineContent(state.photos, state.entries, state.voiceNotes),
                    canCapture,
                    now,
                    zone,
                    locale,
                    TimelineActions(onOpenPhoto, onOpenEntry, onDeleteVoiceNote),
                )
            }
        }
    }
    if (canCapture) {
        CaptureDock(
            onTakePhoto = onTakePhoto,
            onAddNote = { onAddEntry(EntryKind.NOTE) },
            onAddMeasurement = { onAddEntry(EntryKind.MEASUREMENT) },
            onRecord = onRecord,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 22.dp),
        )
    }
    }
}

/** Space kept below the timeline so the floating capture dock never covers it. */
private val DOCK_CLEARANCE = 120.dp

@Composable
private fun HeaderActions(
    job: Job?,
    onBack: () -> Unit,
    onReport: () -> Unit,
    onEdit: () -> Unit,
    onSetStatus: (JobStatus) -> Unit,
    onDelete: () -> Unit,
) {
    val colors = SiteproofTheme.colors
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        CircleIconButton(
            icon = R.drawable.ic_arrow_back,
            contentDescription = stringResource(R.string.action_back),
            onClick = onBack,
            containerColor = colors.heroRaised,
            contentColor = colors.onHero,
        )
        Spacer(Modifier.weight(1f))
        if (job != null) {
            HeaderPill(R.drawable.ic_report, stringResource(R.string.report_action), onReport)
            Spacer(Modifier.width(6.dp))
            HeaderPill(R.drawable.ic_edit, stringResource(R.string.job_edit), onEdit)
            Box {
                CircleIconButton(
                    icon = R.drawable.ic_more,
                    contentDescription = stringResource(R.string.action_more),
                    onClick = { menuOpen = true },
                    containerColor = colors.heroRaised,
                    contentColor = colors.onHero,
                    modifier = Modifier.padding(start = 6.dp),
                )
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    statusActions(job.status).forEach { (target, label, icon) ->
                        DropdownMenuItem(
                            text = { Text(stringResource(label)) },
                            leadingIcon = { Icon(painterResource(icon), contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onSetStatus(target)
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.job_action_delete), color = MaterialTheme.colorScheme.error) },
                        leadingIcon = {
                            Icon(painterResource(R.drawable.ic_delete), contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        },
                        onClick = {
                            menuOpen = false
                            confirmDelete = true
                        },
                    )
                }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.job_delete_title)) },
            text = { Text(stringResource(R.string.job_delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text(stringResource(R.string.job_action_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

/** A labelled 44 dp pill on the dark job header (Report, Edit). */
@Composable
private fun HeaderPill(@DrawableRes icon: Int, label: String, onClick: () -> Unit) {
    val colors = SiteproofTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = colors.heroRaised,
        contentColor = colors.onHero,
        modifier = Modifier.height(44.dp),
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

/** Menu actions available from each status: (target status, label, icon). */
internal fun statusActions(status: JobStatus): List<Triple<JobStatus, Int, Int>> = when (status) {
    JobStatus.ACTIVE -> listOf(
        Triple(JobStatus.COMPLETED, R.string.job_action_complete, R.drawable.ic_check),
        Triple(JobStatus.ARCHIVED, R.string.job_action_archive, R.drawable.ic_archive),
    )
    JobStatus.COMPLETED -> listOf(
        Triple(JobStatus.ACTIVE, R.string.job_action_reopen, R.drawable.ic_reopen),
        Triple(JobStatus.ARCHIVED, R.string.job_action_archive, R.drawable.ic_archive),
    )
    JobStatus.ARCHIVED -> listOf(
        Triple(JobStatus.ACTIVE, R.string.job_action_unarchive, R.drawable.ic_reopen),
    )
}

@Composable
private fun HeroSummary(job: Job, now: Instant, zone: ZoneId, locale: Locale) {
    val colors = SiteproofTheme.colors
    val started = job.startedAt ?: job.createdAt
    val statusLine = when (job.status) {
        JobStatus.ACTIVE -> stringResource(R.string.job_status_active, TimeLabels.timeOrDate(started, now, zone, locale))
        JobStatus.COMPLETED -> stringResource(
            R.string.job_status_completed,
            TimeLabels.timeOrDate(job.completedAt ?: job.updatedAt, now, zone, locale),
        )
        JobStatus.ARCHIVED -> stringResource(R.string.job_status_archived)
    }
    Column(Modifier.padding(horizontal = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (job.status == JobStatus.ACTIVE) LiveDot()
            Text(
                statusLine,
                style = MaterialTheme.typography.labelSmall,
                color = if (job.status == JobStatus.ACTIVE) colors.heroAccent else colors.onHeroMuted,
            )
        }
        Text(
            job.title,
            style = MaterialTheme.typography.headlineMedium,
            color = colors.onHero,
            modifier = Modifier.semantics { heading() },
        )
        val place = listOfNotNull(job.clientName, job.siteAddress).joinToString(" · ")
        if (place.isNotEmpty()) IconText(R.drawable.ic_location, place, colors.onHeroMuted)
    }
    Row(Modifier.padding(horizontal = 6.dp)) {
        HeroStat(job.photoCount.toString(), stringResource(R.string.job_stat_photos), Modifier.weight(1f))
        HeroStat(job.noteCount.toString(), stringResource(R.string.job_stat_notes), Modifier.weight(1f))
        HeroStat(TimeLabels.timeOrDate(started, now, zone, locale), stringResource(R.string.job_stat_started), Modifier.weight(1f))
    }
}

@Composable
private fun JobBody(
    job: Job,
    content: TimelineContent,
    canCapture: Boolean,
    now: Instant,
    zone: ZoneId,
    locale: Locale,
    actions: TimelineActions,
) {
    val colors = SiteproofTheme.colors
    if (!job.notes.isNullOrBlank()) {
        Overline(stringResource(R.string.job_notes_heading), colors.meta, Modifier.padding(start = 8.dp, top = 6.dp))
        Surface(shape = RoundedCornerShape(22.dp), color = colors.card, modifier = Modifier.fillMaxWidth()) {
            Text(job.notes, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp))
        }
    }
    if (content.isEmpty) {
        Overline(stringResource(R.string.job_timeline), colors.meta, Modifier.padding(start = 8.dp, top = 6.dp))
        Surface(shape = RoundedCornerShape(22.dp), color = colors.card, modifier = Modifier.fillMaxWidth()) {
            EmptyState(
                title = stringResource(R.string.job_timeline_empty_title),
                body = stringResource(
                    if (canCapture) R.string.job_timeline_capture_empty_body else R.string.job_timeline_readonly_body,
                ),
            )
        }
    } else {
        TimelineSection(content, now, zone, locale, actions)
    }
}
