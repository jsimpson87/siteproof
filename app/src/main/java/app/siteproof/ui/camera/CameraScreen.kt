package app.siteproof.ui.camera

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.siteproof.AppContainer
import app.siteproof.R
import app.siteproof.ui.components.CircleIconButton
import app.siteproof.ui.components.PhotoImage
import app.siteproof.ui.components.StatusBarIcons
import app.siteproof.ui.theme.SiteproofTheme

/** Camera colours: always dark, whatever the theme, so the preview reads true. */
private val CameraBackground = Color(0xFF0F1215)
private val CameraChrome = Color(0xFF232931)
private val CameraText = Color(0xFFF3F1ED)

@Composable
fun CameraRoute(container: AppContainer, jobId: String, onClose: () -> Unit) {
    val viewModel: CameraViewModel = viewModel(
        factory = CameraViewModel.factory(
            jobId = jobId,
            camera = { container.cameraFactory(container.appContext) },
            photos = container.photoRepository,
            captureDir = container.captureDir,
            clock = container.clock,
        ),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Re-checked on resume: the user may come back from settings with access turned on (or off).
    var permitted by remember { mutableStateOf(hasCameraPermission(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { permitted = hasCameraPermission(context) }
    var flash by rememberSaveable { mutableStateOf(FlashMode.OFF) }

    LaunchedEffect(state.problem) {
        if (state.problem == CameraProblem.JOB_GONE) onClose()
    }

    CameraScreen(
        state = state,
        permitted = permitted,
        flash = flash,
        onFlashChange = { flash = it },
        onCapture = viewModel::capture,
        onClose = onClose,
        onOpenSettings = { openAppSettings(context) },
        viewfinder = { modifier -> viewModel.camera.Viewfinder(flash, viewModel::onStatus, modifier) },
    )
}

@Composable
fun CameraScreen(
    state: CameraUiState,
    permitted: Boolean,
    flash: FlashMode,
    onFlashChange: (FlashMode) -> Unit,
    onCapture: () -> Unit,
    onClose: () -> Unit,
    onOpenSettings: () -> Unit,
    viewfinder: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    StatusBarIcons(light = true)
    // A brief dim of the preview confirms each shot, like a shutter.
    val shutterDim = remember { Animatable(0f) }
    LaunchedEffect(state.addedThisVisit) {
        if (state.addedThisVisit > 0) {
            shutterDim.snapTo(0.6f)
            shutterDim.animateTo(0f, tween(220))
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .background(CameraBackground)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleIconButton(
                icon = R.drawable.ic_close,
                contentDescription = stringResource(R.string.camera_close),
                onClick = onClose,
                containerColor = CameraChrome,
                contentColor = CameraText,
            )
            Spacer(Modifier.weight(1f))
            if (permitted) FlashButton(flash, onFlashChange)
        }

        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            if (!permitted) {
                PermissionMessage(onOpenSettings)
            } else {
                Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f)) {
                    viewfinder(Modifier.fillMaxSize())
                    if (shutterDim.value > 0f) {
                        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = shutterDim.value)))
                    }
                    if (state.status == CameraStatus.UNAVAILABLE) {
                        CenteredMessage(stringResource(R.string.camera_unavailable))
                    }
                }
            }
        }

        StatusLine(state)

        Row(
            Modifier.fillMaxWidth().height(120.dp).padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                state.latest?.let { photo ->
                    PhotoImage(
                        relativePath = photo.relativePath,
                        maxSidePx = 192,
                        contentDescription = null,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(2.dp, CameraText.copy(alpha = 0.8f), RoundedCornerShape(14.dp)),
                    )
                }
            }
            ShutterButton(
                enabled = permitted && state.status == CameraStatus.READY && !state.shutterBusy,
                onClick = onCapture,
            )
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                TextButton(onClick = onClose, modifier = Modifier.height(48.dp)) {
                    Text(stringResource(R.string.camera_done), color = CameraText, style = MaterialTheme.typography.titleSmall)
                }
            }
        }
    }
}

@Composable
private fun FlashButton(flash: FlashMode, onFlashChange: (FlashMode) -> Unit) {
    val (icon, label) = when (flash) {
        FlashMode.OFF -> R.drawable.ic_flash_off to R.string.camera_flash_off
        FlashMode.AUTO -> R.drawable.ic_flash_auto to R.string.camera_flash_auto
        FlashMode.ON -> R.drawable.ic_flash_on to R.string.camera_flash_on
    }
    val next = FlashMode.entries[(flash.ordinal + 1) % FlashMode.entries.size]
    Surface(
        onClick = { onFlashChange(next) },
        shape = RoundedCornerShape(22.dp),
        color = CameraChrome,
        contentColor = if (flash == FlashMode.OFF) CameraText else SiteproofTheme.colors.heroAccent,
        modifier = Modifier.height(44.dp),
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun ShutterButton(enabled: Boolean, onClick: () -> Unit) {
    val description = stringResource(R.string.camera_take_photo)
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = Color.Transparent,
        modifier = Modifier
            .size(80.dp)
            .border(4.dp, CameraText.copy(alpha = if (enabled) 1f else 0.4f), CircleShape)
            .semantics { contentDescription = description },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(SiteproofTheme.colors.heroAccent.copy(alpha = if (enabled) 1f else 0.4f)),
            )
        }
    }
}

@Composable
private fun StatusLine(state: CameraUiState) {
    val text = when (state.problem) {
        CameraProblem.SAVE_FAILED -> stringResource(R.string.camera_save_failed)
        CameraProblem.JOB_GONE -> stringResource(R.string.camera_job_gone)
        null -> if (state.addedThisVisit > 0) {
            pluralStringResource(R.plurals.camera_added, state.addedThisVisit, state.addedThisVisit)
        } else {
            ""
        }
    }
    Text(
        text,
        color = if (state.problem != null) SiteproofTheme.colors.heroAccent else CameraText.copy(alpha = 0.8f),
        style = MaterialTheme.typography.bodyMedium,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 10.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun PermissionMessage(onOpenSettings: () -> Unit) {
    Column(
        Modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(R.string.camera_permission_title),
            color = CameraText,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.camera_permission_body),
            color = CameraText.copy(alpha = 0.8f),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Surface(
            onClick = onOpenSettings,
            shape = RoundedCornerShape(24.dp),
            color = SiteproofTheme.colors.heroAccent,
            contentColor = SiteproofTheme.colors.onHeroAccent,
            modifier = Modifier.height(48.dp),
        ) {
            Box(Modifier.padding(horizontal = 22.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.camera_open_settings), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun CenteredMessage(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, color = CameraText, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, modifier = Modifier.width(280.dp))
    }
}

fun hasCameraPermission(context: Context): Boolean =
    context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

/** The app's page in system settings, where the user can turn camera access back on. */
fun openAppSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}
