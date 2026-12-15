package app.siteproof.ui.job

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.siteproof.R
import app.siteproof.domain.model.EntryKind
import app.siteproof.domain.model.Photo
import app.siteproof.domain.model.TimelineEntry
import app.siteproof.ui.components.CircleIconButton
import app.siteproof.ui.components.Overline
import app.siteproof.ui.format.TimeLabels
import app.siteproof.ui.photo.PhotoImage
import app.siteproof.ui.theme.SiteproofTheme
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/** Entries grouped by local day, newest day first; entries within a day oldest first (as on site). */
internal fun groupByDay(entries: List<TimelineEntry>, zone: ZoneId): List<Pair<LocalDate, List<TimelineEntry>>> =
    entries
        .groupBy { it.capturedAt.atZone(zone).toLocalDate() }
        .toSortedMap(compareByDescending { it })
        .map { (day, list) -> day to list.sortedBy { it.capturedAt } }

/** The job's captured items, grouped by day, each with its time. */
@Composable
internal fun TimelineSection(
    entries: List<TimelineEntry>,
    now: Instant,
    zone: ZoneId,
    locale: Locale,
    fileFor: (Photo) -> File,
    onOpenPhoto: (Photo) -> Unit,
    onOpenEntry: (TimelineEntry) -> Unit = {},
) {
    val colors = SiteproofTheme.colors
    val today = now.atZone(zone).toLocalDate()
    groupByDay(entries, zone).forEach { (day, dayEntries) ->
        val label = when (day) {
            today -> stringResource(R.string.timeline_today)
            today.minusDays(1) -> stringResource(R.string.timeline_yesterday)
            else -> TimeLabels.headerDate(day, locale)
        }
        Overline(
            label.uppercase(locale),
            colors.meta,
            Modifier
                .padding(start = 8.dp, top = 6.dp)
                .semantics { heading() },
        )
        dayEntries.forEach { entry ->
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    TimeLabels.time(entry.capturedAt, zone, locale),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .width(60.dp)
                        .padding(start = 8.dp, top = 14.dp),
                )
                when {
                    entry.photos.isNotEmpty() -> PhotoCard(entry, fileFor, onOpenPhoto, Modifier.weight(1f))
                    entry.kind == EntryKind.NOTE -> NoteCard(entry, { onOpenEntry(entry) }, Modifier.weight(1f))
                    entry.kind == EntryKind.MEASUREMENT -> MeasurementCard(entry, { onOpenEntry(entry) }, Modifier.weight(1f))
                    else -> Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PhotoCard(
    entry: TimelineEntry,
    fileFor: (Photo) -> File,
    onOpenPhoto: (Photo) -> Unit,
    modifier: Modifier = Modifier,
) {
    val photos = entry.photos
    Surface(shape = RoundedCornerShape(22.dp), color = SiteproofTheme.colors.card, modifier = modifier) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box {
                when (photos.size) {
                    1 -> Thumb(photos[0], 0, photos.size, fileFor, onOpenPhoto, Modifier.fillMaxWidth().aspectRatio(4f / 3f), 14)
                    2 -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        photos.forEachIndexed { i, p ->
                            Thumb(p, i, photos.size, fileFor, onOpenPhoto, Modifier.weight(1f).aspectRatio(3f / 4f), 12)
                        }
                    }
                    else -> Row(
                        Modifier
                            .fillMaxWidth()
                            .height(150.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Thumb(photos[0], 0, photos.size, fileFor, onOpenPhoto, Modifier.weight(2f).fillMaxHeight(), 14)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Thumb(photos[1], 1, photos.size, fileFor, onOpenPhoto, Modifier.weight(1f).fillMaxWidth(), 12)
                            Box(Modifier.weight(1f).fillMaxWidth()) {
                                Thumb(photos[2], 2, photos.size, fileFor, onOpenPhoto, Modifier.fillMaxSize(), 12)
                                val more = photos.size - 3
                                if (more > 0) {
                                    Box(
                                        Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color.Black.copy(alpha = 0.5f))
                                            .clickable(role = Role.Button) { onOpenPhoto(photos[2]) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text("+$more", style = MaterialTheme.typography.titleLarge, color = Color.White)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (!entry.caption.isNullOrBlank()) {
                Text(entry.caption, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 6.dp))
            }
        }
    }
}

@Composable
private fun Thumb(
    photo: Photo,
    index: Int,
    total: Int,
    fileFor: (Photo) -> File,
    onOpenPhoto: (Photo) -> Unit,
    modifier: Modifier,
    corner: Int,
) {
    PhotoImage(
        file = fileFor(photo),
        contentDescription = stringResource(R.string.timeline_photo_n, index + 1, total),
        modifier = modifier
            .clip(RoundedCornerShape(corner.dp))
            .clickable(onClickLabel = stringResource(R.string.timeline_open_photo), role = Role.Image) { onOpenPhoto(photo) },
    )
}

@Composable
private fun NoteCard(entry: TimelineEntry, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = SiteproofTheme.colors.card,
        modifier = modifier,
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(R.string.timeline_note),
                style = MaterialTheme.typography.labelMedium,
                color = SiteproofTheme.colors.meta,
            )
            Text(entry.body.orEmpty(), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun MeasurementCard(entry: TimelineEntry, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = SiteproofTheme.colors.card,
        modifier = modifier,
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(R.string.timeline_measurement),
                    style = MaterialTheme.typography.labelMedium,
                    color = SiteproofTheme.colors.meta,
                )
                Text(entry.caption.orEmpty(), style = MaterialTheme.typography.titleMedium)
            }
            Text(entry.body.orEmpty(), style = MaterialTheme.typography.headlineSmall)
        }
    }
}

/** The floating capture bar from the approved mockup. Voice and Scan come with C-3 and a later item. */
@Composable
internal fun CaptureDock(
    onTakePhoto: () -> Unit,
    modifier: Modifier = Modifier,
    onAddNote: () -> Unit = {},
    onAddMeasurement: () -> Unit = {},
) {
    val colors = SiteproofTheme.colors
    Surface(
        shape = RoundedCornerShape(38.dp),
        color = colors.hero,
        shadowElevation = 12.dp,
        modifier = modifier,
    ) {
        Row(
            Modifier
                .height(76.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DockAction(R.drawable.ic_note, stringResource(R.string.dock_note), stringResource(R.string.dock_note_description), onAddNote)
            Surface(
                onClick = onTakePhoto,
                shape = CircleShape,
                color = colors.heroAccent,
                contentColor = colors.onHeroAccent,
                modifier = Modifier.size(64.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painterResource(R.drawable.ic_camera),
                        contentDescription = stringResource(R.string.camera_shutter),
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            DockAction(
                R.drawable.ic_measure,
                stringResource(R.string.dock_measure),
                stringResource(R.string.dock_measure_description),
                onAddMeasurement,
            )
        }
    }
}

@Composable
private fun DockAction(icon: Int, label: String, description: String, onClick: () -> Unit) {
    val colors = SiteproofTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(28.dp),
        color = Color.Transparent,
        contentColor = colors.onHero,
        modifier = Modifier
            .width(76.dp)
            .height(64.dp)
            .semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(Modifier.height(4.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = colors.onHeroMuted)
        }
    }
}

/** Full-screen photo viewer: swipe through all the job's photos, delete one. */
@Composable
internal fun PhotoViewer(
    photos: List<Photo>,
    startPhotoId: String,
    fileFor: (Photo) -> File,
    onDelete: (Photo) -> Unit,
    onClose: () -> Unit,
) {
    val startIndex = photos.indexOfFirst { it.id == startPhotoId }.coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = startIndex) { photos.size }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(photos.isEmpty()) { if (photos.isEmpty()) onClose() }
    if (photos.isEmpty()) return

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), key = { photos[it].id }) { page ->
                PhotoImage(
                    file = fileFor(photos[page]),
                    contentDescription = stringResource(R.string.timeline_photo_n, page + 1, photos.size),
                    maxPx = 2048,
                    contentScale = ContentScale.Fit,
                    placeholder = Color.Black,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleIconButton(
                    icon = R.drawable.ic_close,
                    contentDescription = stringResource(R.string.action_close),
                    onClick = onClose,
                    containerColor = Color(0xCC232931),
                    contentColor = Color(0xFFF3F1ED),
                )
                Spacer(Modifier.weight(1f))
                Text(
                    stringResource(R.string.timeline_photo_n, pager.currentPage.coerceAtMost(photos.lastIndex) + 1, photos.size),
                    style = MaterialTheme.typography.labelLarge,
                    color = Color(0xFFF3F1ED),
                )
                Spacer(Modifier.weight(1f))
                CircleIconButton(
                    icon = R.drawable.ic_delete,
                    contentDescription = stringResource(R.string.timeline_delete_photo),
                    onClick = { confirmDelete = true },
                    containerColor = Color(0xCC232931),
                    contentColor = Color(0xFFF3F1ED),
                )
            }
        }
        if (confirmDelete) {
            AlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text(stringResource(R.string.timeline_delete_title)) },
                text = { Text(stringResource(R.string.timeline_delete_body)) },
                confirmButton = {
                    TextButton(onClick = {
                        confirmDelete = false
                        photos.getOrNull(pager.currentPage)?.let(onDelete)
                    }) { Text(stringResource(R.string.timeline_delete_confirm), color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = {
                    TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) }
                },
            )
        }
    }
}
