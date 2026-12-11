package app.siteproof.ui.job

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
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.siteproof.R
import app.siteproof.domain.model.Photo
import app.siteproof.domain.model.PhotoBurst
import app.siteproof.domain.model.PhotoTimeline
import app.siteproof.ui.components.Overline
import app.siteproof.ui.components.PhotoImage
import app.siteproof.ui.format.TimeLabels
import app.siteproof.ui.theme.SiteproofTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/** The job's photos by day ("TODAY") and burst, as in the approved mockup. */
@Composable
internal fun PhotoTimelineSection(
    photos: List<Photo>,
    now: Instant,
    zone: ZoneId,
    locale: Locale,
    onOpenPhoto: (String) -> Unit,
) {
    val colors = SiteproofTheme.colors
    val position = photos.withIndex().associate { (i, p) -> p.id to i + 1 }
    val today = now.atZone(zone).toLocalDate()
    val days = PhotoTimeline.build(photos, zone)
    // One column width for every time label, wide enough for the longest ("10:05 AM"), so cards line up.
    val timeStyle = MaterialTheme.typography.labelLarge
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val labels = days.flatMap { it.bursts }.map { TimeLabels.time(it.startedAt, zone, locale) }
    val timeColumn = with(density) {
        val widest = labels.maxOfOrNull { measurer.measure(it, timeStyle, softWrap = false).size.width } ?: 0
        maxOf(56.dp, widest.toDp() + 4.dp + 8.dp)
    }
    days.forEach { day ->
        Overline(dayLabel(day.date, today, locale), colors.meta, Modifier.padding(start = 8.dp, top = 6.dp))
        day.bursts.forEach { burst ->
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    TimeLabels.time(burst.startedAt, zone, locale),
                    style = timeStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    softWrap = false,
                    modifier = Modifier.width(timeColumn).padding(start = 4.dp, top = 14.dp, end = 8.dp),
                )
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = colors.card,
                    shadowElevation = 1.dp,
                    modifier = Modifier.weight(1f),
                ) {
                    BurstGrid(
                        burst = burst,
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
            }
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
 * The floating capture dock from the mockup. Only Photo exists so far; Voice,
 * Note, Measure and Scan join it as C-2, C-3 and V-2 ship.
 */
@Composable
internal fun CaptureDock(onTakePhoto: () -> Unit, modifier: Modifier = Modifier) {
    val colors = SiteproofTheme.colors
    Surface(
        shape = RoundedCornerShape(38.dp),
        color = colors.hero,
        modifier = modifier.shadow(14.dp, RoundedCornerShape(38.dp)),
    ) {
        Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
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
        }
    }
}
