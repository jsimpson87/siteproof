package app.siteproof.ui.camera

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.siteproof.AppContainer
import app.siteproof.R
import app.siteproof.ui.components.CircleIconButton
import app.siteproof.ui.components.StatusBarIcons
import app.siteproof.ui.photo.PhotoImage
import app.siteproof.ui.theme.SiteproofTheme
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

private val CameraBlack = Color(0xFF0B0D10)
private val ControlColor = Color(0xFF232931)
private val OnControl = Color(0xFFF3F1ED)

@Composable
fun CameraRoute(container: AppContainer, jobId: String, onClose: () -> Unit) {
    val viewModel: CameraViewModel = viewModel(
        factory = CameraViewModel.factory(jobId, container.photoRepository, container.appScope),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.jobGone) { if (state.jobGone) onClose() }

    val context = LocalContext.current
    var granted by remember { mutableStateOf(hasCameraPermission(context)) }
    var asked by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        asked = true
    }
    // Ask once on arrival; afterwards only when the user taps the button.
    LaunchedEffect(Unit) { if (!granted && !asked) launcher.launch(Manifest.permission.CAMERA) }
    // The user may grant it in system settings and come back.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { granted = hasCameraPermission(context) }

    CameraScreen(
        state = state,
        cameraAllowed = granted,
        onClose = onClose,
        onAskPermission = { launcher.launch(Manifest.permission.CAMERA) },
        onOpenSettings = { openAppSettings(context) },
        onCaptured = viewModel::onCaptured,
        onCaptureFailed = viewModel::onCaptureFailed,
        onErrorShown = viewModel::errorShown,
        cameraPreview = { modifier, onReady -> CameraXPreview(modifier, onReady) },
    )
}

private fun hasCameraPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

private fun openAppSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

/** What the screen can ask of the live camera. Faked in tests (there is no camera under Robolectric). */
interface ShutterControl {
    /** Takes a photo; exactly one of the callbacks is called. */
    fun takePicture(onFrame: (android.graphics.Bitmap, Int) -> Unit, onFailed: () -> Unit)

    /** One of [ImageCapture.FLASH_MODE_AUTO], [ImageCapture.FLASH_MODE_ON], [ImageCapture.FLASH_MODE_OFF]. */
    fun setFlashMode(mode: Int)
}

/** Shows the CameraX preview and hands back a [ShutterControl] once bound (null if no camera). */
@Composable
private fun CameraXPreview(modifier: Modifier, onReady: (ShutterControl?) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val controller = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_CAPTURE)
            imageCaptureMode = ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
        }
    }
    // Frames are decoded off the main thread, one at a time.
    val frameExecutor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(lifecycleOwner) {
        controller.bindToLifecycle(lifecycleOwner)
        controller.initializationFuture.addListener({
            val ok = runCatching { controller.initializationFuture.get() }.isSuccess &&
                controller.hasCamera(androidx.camera.core.CameraSelector.DEFAULT_BACK_CAMERA)
            onReady(
                if (!ok) {
                    null
                } else {
                    object : ShutterControl {
                        override fun takePicture(onFrame: (android.graphics.Bitmap, Int) -> Unit, onFailed: () -> Unit) {
                            controller.takePicture(
                                frameExecutor,
                                object : ImageCapture.OnImageCapturedCallback() {
                                    override fun onCaptureSuccess(image: ImageProxy) {
                                        val frame = runCatching { image.toBitmap() }.getOrNull()
                                        val rotation = image.imageInfo.rotationDegrees
                                        image.close()
                                        if (frame == null) onFailed() else onFrame(frame, rotation)
                                    }

                                    override fun onError(exception: ImageCaptureException) = onFailed()
                                },
                            )
                        }

                        override fun setFlashMode(mode: Int) {
                            controller.imageCaptureFlashMode = mode
                        }
                    }
                },
            )
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            controller.unbind()
        }
    }
    DisposableEffect(Unit) { onDispose { frameExecutor.shutdown() } }
    AndroidView(
        factory = { ctx ->
            PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
                this.controller = controller
            }
        },
        modifier = modifier,
    )
}

private val flashModes = listOf(ImageCapture.FLASH_MODE_AUTO, ImageCapture.FLASH_MODE_ON, ImageCapture.FLASH_MODE_OFF)

@Composable
fun CameraScreen(
    state: CameraUiState,
    cameraAllowed: Boolean,
    onClose: () -> Unit,
    onAskPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onCaptured: (android.graphics.Bitmap, Int) -> Unit,
    onCaptureFailed: () -> Unit,
    onErrorShown: () -> Unit,
    cameraPreview: @Composable (Modifier, (ShutterControl?) -> Unit) -> Unit,
) {
    StatusBarIcons(light = true)
    BackHandler(onBack = onClose)
    var shutter by remember { mutableStateOf<ShutterControl?>(null) }
    var cameraFailed by remember { mutableStateOf(false) }
    var flashMode by rememberSaveable { mutableIntStateOf(ImageCapture.FLASH_MODE_AUTO) }
    val blink = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(shutter, flashMode) { shutter?.setFlashMode(flashMode) }
    LaunchedEffect(state.failed) {
        if (state.failed) {
            kotlinx.coroutines.delay(3_000)
            onErrorShown()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(CameraBlack),
    ) {
        if (cameraAllowed) {
            cameraPreview(Modifier.fillMaxSize()) { control ->
                shutter = control
                cameraFailed = control == null
            }
            // Brief white blink so the user sees the shot was taken.
            Box(
                Modifier
                    .fillMaxSize()
                    .alpha(blink.value)
                    .background(Color.White),
            )
        }

        if (!cameraAllowed) {
            CenterMessage(
                title = stringResource(R.string.camera_permission_title),
                body = stringResource(R.string.camera_permission_body),
            ) {
                Button(
                    onClick = onAskPermission,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SiteproofTheme.colors.heroAccent,
                        contentColor = Color(0xFF2A1203),
                    ),
                ) { Text(stringResource(R.string.camera_permission_allow)) }
                OutlinedButton(
                    onClick = onOpenSettings,
                    border = BorderStroke(1.dp, OnControl.copy(alpha = 0.4f)),
                ) { Text(stringResource(R.string.camera_open_settings), color = OnControl) }
            }
        } else if (cameraFailed) {
            CenterMessage(
                title = stringResource(R.string.camera_unavailable_title),
                body = stringResource(R.string.camera_unavailable_body),
            ) {}
        }

        // Top bar: close and flash.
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
                containerColor = ControlColor,
                contentColor = OnControl,
            )
            Spacer(Modifier.weight(1f))
            if (cameraAllowed && !cameraFailed) {
                val (icon, label) = when (flashMode) {
                    ImageCapture.FLASH_MODE_ON -> R.drawable.ic_flash_on to R.string.camera_flash_on
                    ImageCapture.FLASH_MODE_OFF -> R.drawable.ic_flash_off to R.string.camera_flash_off
                    else -> R.drawable.ic_flash_auto to R.string.camera_flash_auto
                }
                CircleIconButton(
                    icon = icon,
                    contentDescription = stringResource(label),
                    onClick = { flashMode = flashModes[(flashModes.indexOf(flashMode) + 1) % flashModes.size] },
                    containerColor = ControlColor,
                    contentColor = OnControl,
                )
            }
        }

        // Bottom bar: last photo, shutter, done.
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val status = when {
                state.failed -> stringResource(R.string.camera_save_failed)
                state.pending > 0 -> stringResource(R.string.camera_saving)
                state.saved > 0 -> pluralStringResource(R.plurals.camera_saved_count, state.saved, state.saved)
                else -> null
            }
            Text(
                status.orEmpty(),
                style = MaterialTheme.typography.labelLarge,
                color = if (state.failed) Color(0xFFFFB4A9) else OnControl,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .background(Color.Black.copy(alpha = if (status == null) 0f else 0.45f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    state.lastPhoto?.let { last ->
                        PhotoImage(
                            file = last,
                            contentDescription = stringResource(R.string.camera_last_photo),
                            maxPx = 160,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .border(2.dp, OnControl, RoundedCornerShape(14.dp)),
                        )
                    }
                }
                val enabled = cameraAllowed && shutter != null
                Surface(
                    onClick = {
                        val control = shutter ?: return@Surface
                        scope.launch {
                            blink.snapTo(0.7f)
                            blink.animateTo(0f, tween(220))
                        }
                        control.takePicture(onFrame = onCaptured, onFailed = onCaptureFailed)
                    },
                    enabled = enabled,
                    shape = CircleShape,
                    color = if (enabled) SiteproofTheme.colors.heroAccent else ControlColor,
                    contentColor = Color(0xFF2A1203),
                    border = BorderStroke(4.dp, OnControl.copy(alpha = 0.85f)),
                    modifier = Modifier.size(78.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painterResource(R.drawable.ic_camera),
                            contentDescription = stringResource(R.string.camera_shutter),
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    Surface(
                        onClick = onClose,
                        shape = RoundedCornerShape(22.dp),
                        color = ControlColor,
                        contentColor = OnControl,
                        modifier = Modifier.height(44.dp),
                    ) {
                        Box(Modifier.padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                            Text(stringResource(R.string.camera_done), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CenterMessage(title: String, body: String, actions: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painterResource(R.drawable.ic_camera),
            contentDescription = null,
            tint = OnControl.copy(alpha = 0.7f),
            modifier = Modifier.size(40.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, color = OnControl, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = OnControl.copy(alpha = 0.75f), textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            actions()
        }
    }
}
