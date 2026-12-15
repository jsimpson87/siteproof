package app.siteproof.ui.job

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.siteproof.AppContainer
import app.siteproof.R
import app.siteproof.domain.model.Job
import app.siteproof.domain.model.JobStatus
import app.siteproof.domain.model.EntryKind
import app.siteproof.domain.model.Photo
import app.siteproof.domain.model.TimelineEntry
import app.siteproof.ui.components.CircleIconButton
import app.siteproof.ui.entry.EntryEditing
import app.siteproof.ui.entry.EntryEditorViewModel
import app.siteproof.ui.entry.EntrySaveState
import app.siteproof.ui.entry.MeasurementEditor
import app.siteproof.ui.entry.NoteEditor
import app.siteproof.ui.components.EmptyState
import app.siteproof.ui.components.HeroStat
import app.siteproof.ui.components.IconText
import app.siteproof.ui.components.LiveDot
import app.siteproof.ui.components.Overline
import app.siteproof.ui.components.StatusBarIcons
import app.siteproof.ui.format.currentLocale
import app.siteproof.ui.format.TimeLabels
import app.siteproof.ui.theme.SiteproofTheme
import java.io.File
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
    onTakePhoto: (String) -> Unit = {},
) {
    val viewModel: JobDetailViewModel = viewModel(
        factory = JobDetailViewModel.factory(jobId, container.jobRepository, container.photoRepository),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val timeline by viewModel.timeline.collectAsStateWithLifecycle()
    val entryEditor: EntryEditorViewModel = viewModel(factory = EntryEditorViewModel.factory(jobId, container.entryRepository))
    val entrySave by entryEditor.save.collectAsStateWithLifecycle()
    val recentLabels by entryEditor.recentLabels.collectAsStateWithLifecycle()
    val event by viewModel.event.collectAsStateWithLifecycle()
    var actionFailed by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(event) {
        when (val e = event) {
            is JobDetailEvent.Deleted -> onDeleted(e.jobId)
            JobDetailEvent.ActionFailed -> actionFailed = R.string.error_generic
            JobDetailEvent.PhotoDeleteFailed -> actionFailed = R.string.timeline_delete_failed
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
        timeline = timeline,
        fileFor = viewModel::fileFor,
        onTakePhoto = { onTakePhoto(jobId) },
        onDeletePhoto = viewModel::deletePhoto,
        onEditorOpened = entryEditor::reset,
        entryEditorContent = { key, onClose ->
            EntryEditorHost(key, timeline, recentLabels, entrySave, entryEditor, onClose)
        },
    )
    actionFailed?.let { message ->
        AlertDialog(
            onDismissRequest = { actionFailed = null },
            confirmButton = { TextButton(onClick = { actionFailed = null }) { Text(stringResource(android.R.string.ok)) } },
            text = { Text(stringResource(message)) },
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
    timeline: List<TimelineEntry>? = emptyList(),
    fileFor: (Photo) -> File = { File(it.relativePath) },
    onTakePhoto: () -> Unit = {},
    onDeletePhoto: (Photo) -> Unit = {},
    onEditorOpened: () -> Unit = {},
    /** Shows the note or measurement editor for an [EntryEditing] key. */
    entryEditorContent: @Composable (key: String, onClose: () -> Unit) -> Unit = { _, _ -> },
) {
    val colors = SiteproofTheme.colors
    val locale = currentLocale()
    var viewingPhotoId by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    val openEditor: (String) -> Unit = {
        onEditorOpened()
        editing = it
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
                HeaderActions(job = state.job, onBack = onBack, onEdit = onEdit, onSetStatus = onSetStatus, onDelete = onDelete)
                state.job?.let { job -> HeroSummary(job, now, zone, locale) }
            }
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                when {
                    state.notFound -> EmptyState(stringResource(R.string.job_not_found), "")
                    state.error -> EmptyState(stringResource(R.string.error_generic), "")
                    state.job != null -> JobBody(
                        job = state.job,
                        timeline = timeline,
                        now = now,
                        zone = zone,
                        locale = locale,
                        fileFor = fileFor,
                        onOpenPhoto = { viewingPhotoId = it.id },
                        onOpenEntry = { entry ->
                            when (entry.kind) {
                                EntryKind.NOTE -> openEditor(EntryEditing.note(entry.id))
                                EntryKind.MEASUREMENT -> openEditor(EntryEditing.measurement(entry.id))
                                else -> Unit
                            }
                        },
                    )
                }
            }
        }
        if (state.job != null) {
            CaptureDock(
                onTakePhoto = onTakePhoto,
                onAddNote = { openEditor(EntryEditing.newNote()) },
                onAddMeasurement = { openEditor(EntryEditing.newMeasurement()) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 20.dp),
            )
        }
    }
    // Same order as on screen: newest day first, then as taken.
    val allPhotos = groupByDay(timeline.orEmpty(), zone).flatMap { (_, entries) -> entries.flatMap { it.photos } }
    editing?.let { key -> entryEditorContent(key) { editing = null } }
    viewingPhotoId?.let { startId ->
        PhotoViewer(
            photos = allPhotos,
            startPhotoId = startId,
            fileFor = fileFor,
            onDelete = onDeletePhoto,
            onClose = { viewingPhotoId = null },
        )
    }
}

@Composable
private fun HeaderActions(
    job: Job?,
    onBack: () -> Unit,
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
            Surface(
                onClick = onEdit,
                shape = RoundedCornerShape(22.dp),
                color = colors.heroRaised,
                contentColor = colors.onHero,
                modifier = Modifier.height(44.dp),
            ) {
                Row(
                    Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_edit), contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.job_edit), style = MaterialTheme.typography.labelLarge)
                }
            }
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
    timeline: List<TimelineEntry>?,
    now: Instant,
    zone: ZoneId,
    locale: Locale,
    fileFor: (Photo) -> File,
    onOpenPhoto: (Photo) -> Unit,
    onOpenEntry: (TimelineEntry) -> Unit,
) {
    val colors = SiteproofTheme.colors
    if (!job.notes.isNullOrBlank()) {
        Overline(stringResource(R.string.job_notes_heading), colors.meta, Modifier.padding(start = 8.dp, top = 6.dp))
        Surface(shape = RoundedCornerShape(22.dp), color = colors.card, modifier = Modifier.fillMaxWidth()) {
            Text(job.notes, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp))
        }
    }
    when {
        timeline == null -> Unit // loading: brief, show nothing rather than a flash of "empty"
        timeline.isEmpty() -> {
            Overline(stringResource(R.string.job_timeline), colors.meta, Modifier.padding(start = 8.dp, top = 6.dp))
            Surface(shape = RoundedCornerShape(22.dp), color = colors.card, modifier = Modifier.fillMaxWidth()) {
                EmptyState(
                    title = stringResource(R.string.job_timeline_empty_title),
                    body = stringResource(R.string.job_timeline_empty_body),
                )
            }
        }
        else -> TimelineSection(timeline, now, zone, locale, fileFor, onOpenPhoto, onOpenEntry)
    }
}

/** Opens the editor named by [key] (see [EntryEditing]) with the entry's current text. */
@Composable
private fun EntryEditorHost(
    key: String,
    timeline: List<TimelineEntry>?,
    recentLabels: List<String>,
    save: EntrySaveState,
    editor: EntryEditorViewModel,
    onClose: () -> Unit,
) {
    val (isMeasurement, entryId) = EntryEditing.parse(key) ?: return
    val existing = entryId?.let { id -> timeline?.firstOrNull { it.id == id } }
    if (entryId != null && existing == null) {
        // Deleted meanwhile (or still loading): close once the timeline has loaded.
        LaunchedEffect(timeline) { if (timeline != null) onClose() }
        return
    }
    if (isMeasurement) {
        MeasurementEditor(
            entryId = entryId,
            initialLabel = existing?.caption.orEmpty(),
            initialValue = existing?.body.orEmpty(),
            recentLabels = recentLabels,
            save = save,
            onSave = editor::saveMeasurement,
            onDelete = editor::delete,
            onReset = editor::reset,
            onClose = onClose,
        )
    } else {
        NoteEditor(
            entryId = entryId,
            initialBody = existing?.body.orEmpty(),
            save = save,
            onSave = editor::saveNote,
            onDelete = editor::delete,
            onReset = editor::reset,
            onClose = onClose,
        )
    }
}
