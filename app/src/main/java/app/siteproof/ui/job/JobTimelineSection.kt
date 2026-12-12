package app.siteproof.ui.job

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.siteproof.R
import app.siteproof.domain.model.EntryItem
import app.siteproof.domain.model.JobEntry
import app.siteproof.domain.model.JobTimeline
import app.siteproof.domain.model.Measurement
import app.siteproof.domain.model.Note
import app.siteproof.domain.model.Photo
import app.siteproof.domain.model.PhotoBurst
import app.siteproof.ui.components.Overline
import app.siteproof.ui.components.PhotoImage
import app.siteproof.ui.format.TimeLabels
import app.siteproof.ui.theme.SiteproofTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/**
 * The job's timeline as in the approved mockup: days ("TODAY"), then photo
 * bursts, notes and measurements in the order they were captured, each with
 * its time on the left.
 */
@Composable
internal fun TimelineSection(
    photos: List<Photo>,
    entries: List<JobEntry>,
    now: Instant,
    zone: ZoneId,
    locale: Locale,
    onOpenPhoto: (String) -> Unit,
    onOpenEntry: (JobEntry) -> Unit,
) {
    val colors = SiteproofTheme.colors
    val position = photos.withIndex().associate { (i, p) -> p.id to i + 1 }
    val today = now.atZone(zone).toLocalDate()
    val days = JobTimeline.build(photos, entries, zone)
    // One column width for every time label, wide enough for the longest ("10:05 AM"), so cards line up.
    val timeStyle = MaterialTheme.typography.labelLarge
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val labels = days.flatMap { it.items }.map { TimeLabels.time(it.at, zone, locale) }
    val timeColumn = with(density) {
        val widest = labels.maxOfOrNull { measurer.measure(it, timeStyle, softWrap = false).size.width } ?: 0
        maxOf(56.dp, widest.toDp() + 4.dp + 8.dp)
    }
    days.forEach { day ->
        Overline(dayLabel(day.date, today, locale), colors.meta, Modifier.padding(start = 8.dp, top = 6.dp))
        day.items.forEach { item ->
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    TimeLabels.time(item.at, zone, locale),
                    style = timeStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    softWrap = false,
                    modifier = Modifier.width(timeColumn).padding(start = 4.dp, top = 14.dp, end = 8.dp),
                )
                when (item) {
                    is PhotoBurst -> TimelineCard(Modifier.weight(1f)) {
                        BurstGrid(
                            burst = item,
                            describe = { photo ->
                                stringResource(
                                    R.string.photo_description,
                                    position.getValue(photo.id),
                                    photos.size,
                                    TimeLabels.time(photo.capturedAt, zone, locale),
                                )
                            },
                            onOpenPhoto = onOpenPhoto,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                    is EntryItem -> when (val entry = item.entry) {
                        is Note -> NoteCard(entry, { onOpenEntry(entry) }, Modifier.weight(1f))
                        is Measurement -> MeasurementCard(entry, { onOpenEntry(entry) }, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Surface(
        shape = shape,
        color = SiteproofTheme.colors.card,
        shadowElevation = 1.dp,
        modifier = modifier,
    ) {
        Box(
            if (onClick == null) Modifier else Modifier.clip(shape).clickable(onClickLabel = onClickLabel, onClick = onClick),
        ) { content() }
    }
}

@Composable
private fun NoteCard(note: Note, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    TimelineCard(modifier, onClick = onOpen, onClickLabel = stringResource(R.string.entry_edit_note)) {
        Text(
            note.text,
            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
            maxLines = NOTE_PREVIEW_LINES,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(14.dp),
        )
    }
}

/** Long notes are cut here on the timeline; the editor shows the whole text. */
private const val NOTE_PREVIEW_LINES = 8

@Composable
private fun MeasurementCard(measurement: Measurement, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.entry_measurement_description, measurement.label, measurement.value)
    TimelineCard(modifier, onClick = onOpen, onClickLabel = stringResource(R.string.entry_edit_measurement)) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .clearAndSetSemantics { contentDescription = description },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(R.string.entry_measurement_heading),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = SiteproofTheme.colors.meta,
                )
                Text(measurement.label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
            }
            Text(
                measurement.value,
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.End,
                modifier = Modifier.widthIn(max = 180.dp),
            )
        }
    }
}

@Composable
private fun dayLabel(date: LocalDate, today: LocalDate, locale: Locale): String = when (date) {
    today -> stringResource(R.string.job_timeline_today)
    today.minusDays(1) -> stringResource(R.string.job_timeline_yesterday)
    else -> TimeLabels.headerDate(date, locale).uppercase(locale)
}

/** One photo full width; two side by side; three or more as one large and two small, the last showing "+N". */
@Composable
private fun BurstGrid(
    burst: PhotoBurst,
    describe: @Composable (Photo) -> String,
    onOpenPhoto: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val photos = burst.photos
    val gap = 6.dp
    when (photos.size) {
        1 -> Box(modifier) { Tile(photos[0], describe, onOpenPhoto, LARGE, Modifier.fillMaxWidth().aspectRatio(4f / 3f)) }
        2 -> Row(modifier.fillMaxWidth().height(150.dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
            photos.forEach { Tile(it, describe, onOpenPhoto, MEDIUM, Modifier.weight(1f).fillMaxHeight()) }
        }
        else -> Row(modifier.fillMaxWidth().height(180.dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
            Tile(photos[0], describe, onOpenPhoto, LARGE, Modifier.weight(2f).fillMaxHeight())
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(gap)) {
                Tile(photos[1], describe, onOpenPhoto, SMALL, Modifier.weight(1f).fillMaxWidth())
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    Tile(photos[2], describe, onOpenPhoto, SMALL, Modifier.fillMaxSize())
                    val more = photos.size - 3
                    if (more > 0) {
                        Box(
                            Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.45f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(stringResource(R.string.photo_more, more), color = Color.White, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Tile(
    photo: Photo,
    describe: @Composable (Photo) -> String,
    onOpenPhoto: (String) -> Unit,
    displaySize: Dp,
    modifier: Modifier,
) {
    val maxSidePx = with(LocalDensity.current) { displaySize.roundToPx() }
    PhotoImage(
        relativePath = photo.relativePath,
        maxSidePx = maxSidePx,
        contentDescription = describe(photo),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Image) { onOpenPhoto(photo.id) },
    )
}

/** Decode sizes for thumbnails (long side, before density). */
private val LARGE = 360.dp
private val MEDIUM = 220.dp
private val SMALL = 140.dp

/**
 * The floating capture dock from the mockup: Note, Photo (the large amber
 * button) and Measure. Voice and Scan join it as C-3 and V-2 ship.
 */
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
        modifier = modifier.shadow(14.dp, RoundedCornerShape(38.dp)),
    ) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DockButton(R.drawable.ic_note, stringResource(R.string.dock_note), stringResource(R.string.entry_add_note), onAddNote)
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
                        contentDescription = stringResource(R.string.camera_take_photo),
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            DockButton(
                R.drawable.ic_measure,
                stringResource(R.string.dock_measure),
                stringResource(R.string.entry_add_measurement),
                onAddMeasurement,
            )
        }
    }
}

/** A small labelled dock button; read out as [description] ("Add note"), not its short label. */
@Composable
private fun DockButton(@DrawableRes icon: Int, label: String, description: String, onClick: () -> Unit) {
    val colors = SiteproofTheme.colors
    Column(
        Modifier
            .size(width = 76.dp, height = 64.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                onClick { onClick(); true }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = colors.onHero, modifier = Modifier.size(22.dp))
        Text(label, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp, fontWeight = FontWeight.Medium), color = colors.onHeroMuted)
    }
}
