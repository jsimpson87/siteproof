package app.siteproof.ui.photo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.siteproof.AppContainer
import app.siteproof.R
import app.siteproof.domain.model.Photo
import app.siteproof.ui.components.CircleIconButton
import app.siteproof.ui.components.PhotoImage
import app.siteproof.ui.components.StatusBarIcons
import app.siteproof.ui.format.TimeLabels
import app.siteproof.ui.format.currentLocale

private val ViewerBackground = Color(0xFF0F1215)
private val ViewerChrome = Color(0xFF232931)
private val ViewerText = Color(0xFFF3F1ED)

@Composable
fun PhotoViewerRoute(container: AppContainer, jobId: String, photoId: String, onBack: () -> Unit) {
    val viewModel: PhotoViewerViewModel = viewModel(
        factory = PhotoViewerViewModel.factory(jobId, container.photoRepository, container.photoLoader),
    )
    val photos by viewModel.photos.collectAsStateWithLifecycle()
    val deleteFailed by viewModel.deleteFailed.collectAsStateWithLifecycle()
    // After the last photo is deleted (or if none are left), there is nothing to show.
    LaunchedEffect(photos) { if (photos?.isEmpty() == true) onBack() }

    StatusBarIcons(light = true)
    Box(Modifier.fillMaxSize().background(ViewerBackground)) {
        photos?.takeIf { it.isNotEmpty() }?.let { list ->
            PhotoViewer(
                photos = list,
                startPhotoId = photoId,
                now = remember(list) { container.clock.instant() },
                zone = container.clock.zone,
                onBack = onBack,
                onDelete = viewModel::delete,
            )
        }
    }
    if (deleteFailed) {
        AlertDialog(
            onDismissRequest = viewModel::deleteFailedShown,
            confirmButton = { TextButton(onClick = viewModel::deleteFailedShown) { Text(stringResource(android.R.string.ok)) } },
            text = { Text(stringResource(R.string.error_generic)) },
        )
    }
}

@Composable
private fun PhotoViewer(
    photos: List<Photo>,
    startPhotoId: String,
    now: java.time.Instant,
    zone: java.time.ZoneId,
    onBack: () -> Unit,
    onDelete: (Photo) -> Unit,
) {
    val locale = currentLocale()
    val pager = rememberPagerState(initialPage = photos.indexOfFirst { it.id == startPhotoId }.coerceAtLeast(0)) { photos.size }
    val current = photos[pager.currentPage.coerceIn(0, photos.lastIndex)]
    var confirmDelete by rememberSaveable { mutableStateOf<String?>(null) }
    val window = LocalWindowInfo.current.containerSize
    val maxSidePx = maxOf(window.width, window.height).coerceIn(1024, 2560)

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(
                icon = R.drawable.ic_arrow_back,
                contentDescription = stringResource(R.string.action_back),
                onClick = onBack,
                containerColor = ViewerChrome,
                contentColor = ViewerText,
            )
            Text(
                stringResource(R.string.photo_position, pager.currentPage + 1, photos.size),
                color = ViewerText,
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            CircleIconButton(
                icon = R.drawable.ic_delete,
                contentDescription = stringResource(R.string.photo_delete),
                onClick = { confirmDelete = current.id },
                containerColor = ViewerChrome,
                contentColor = ViewerText,
            )
        }
        HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth(), key = { photos[it].id }) { page ->
            val photo = photos[page]
            PhotoImage(
                relativePath = photo.relativePath,
                maxSidePx = maxSidePx,
                contentDescription = stringResource(
                    R.string.photo_description,
                    page + 1,
                    photos.size,
                    TimeLabels.time(photo.capturedAt, zone, locale),
                ),
                contentScale = ContentScale.Fit,
                placeholder = Color.Transparent,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Text(
            stringResource(R.string.photo_taken_at, takenLabel(current, now, zone, locale)),
            color = ViewerText.copy(alpha = 0.8f),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        )
        Spacer(Modifier.padding(4.dp))
    }

    val pending = confirmDelete?.let { id -> photos.firstOrNull { it.id == id } }
    if (pending != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(stringResource(R.string.photo_delete_title)) },
            text = { Text(stringResource(R.string.photo_delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = null
                    onDelete(pending)
                }) { Text(stringResource(R.string.photo_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

/** "08:22" today, otherwise "Fri 5 Dec, 08:22". */
private fun takenLabel(photo: Photo, now: java.time.Instant, zone: java.time.ZoneId, locale: java.util.Locale): String {
    val time = TimeLabels.time(photo.capturedAt, zone, locale)
    val sameDay = photo.capturedAt.atZone(zone).toLocalDate() == now.atZone(zone).toLocalDate()
    return if (sameDay) time else "${TimeLabels.timeOrDate(photo.capturedAt, now, zone, locale)}, $time"
}
