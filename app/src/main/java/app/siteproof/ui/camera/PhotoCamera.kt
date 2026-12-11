package app.siteproof.ui.camera

import android.content.Context
import androidx.camera.compose.CameraXViewfinder
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class FlashMode { OFF, AUTO, ON }

/** Whether the viewfinder could open the camera. */
enum class CameraStatus { OPENING, READY, UNAVAILABLE }

/**
 * The camera behind the capture screen. One instance per visit to the camera
 * screen; it outlives rotation (held by the screen's ViewModel). Tests use a fake.
 */
interface PhotoCamera {
    /** Live preview; opens the camera while shown and closes it when it leaves the screen. */
    @Composable
    fun Viewfinder(flash: FlashMode, onStatus: (CameraStatus) -> Unit, modifier: Modifier)

    /** Writes a JPEG to [target]. Throws if no photo could be taken. */
    suspend fun takePicture(target: File)
}

/**
 * CameraX implementation: back camera, preview + still capture, 4:3 (the
 * sensor's native shape, so the preview shows exactly what is captured).
 * No location is written into photos (CameraX adds it only when asked).
 */
class CameraXPhotoCamera(context: Context) : PhotoCamera {
    private val appContext = context.applicationContext
    private val preview = Preview.Builder().build()
    private val imageCapture = ImageCapture.Builder()
        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
        .setJpegQuality(JPEG_QUALITY)
        .build()

    @Composable
    override fun Viewfinder(flash: FlashMode, onStatus: (CameraStatus) -> Unit, modifier: Modifier) {
        val lifecycleOwner = LocalLifecycleOwner.current
        val reportStatus by rememberUpdatedState(onStatus)
        var surfaceRequest by remember { mutableStateOf<SurfaceRequest?>(null) }

        LaunchedEffect(lifecycleOwner) {
            reportStatus(CameraStatus.OPENING)
            preview.setSurfaceProvider { surfaceRequest = it }
            var provider: ProcessCameraProvider? = null
            try {
                provider = ProcessCameraProvider.awaitInstance(appContext)
                if (!provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                    reportStatus(CameraStatus.UNAVAILABLE)
                    return@LaunchedEffect
                }
                provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
                reportStatus(CameraStatus.READY)
                awaitCancellation()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // No back camera, camera in use by another app, or blocked by policy.
                reportStatus(CameraStatus.UNAVAILABLE)
            } finally {
                provider?.unbind(preview, imageCapture)
                preview.setSurfaceProvider(null)
                surfaceRequest = null
            }
        }
        LaunchedEffect(flash) {
            imageCapture.flashMode = when (flash) {
                FlashMode.OFF -> ImageCapture.FLASH_MODE_OFF
                FlashMode.AUTO -> ImageCapture.FLASH_MODE_AUTO
                FlashMode.ON -> ImageCapture.FLASH_MODE_ON
            }
        }
        Box(modifier.background(Color.Black)) {
            surfaceRequest?.let { CameraXViewfinder(surfaceRequest = it, modifier = Modifier.fillMaxSize()) }
        }
    }

    override suspend fun takePicture(target: File) = suspendCancellableCoroutine { cont ->
        val options = ImageCapture.OutputFileOptions.Builder(target).build()
        imageCapture.takePicture(
            options,
            Dispatchers.IO.asExecutor(),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    if (cont.isActive) cont.resume(Unit)
                }

                override fun onError(exception: ImageCaptureException) {
                    if (cont.isActive) cont.resumeWithException(exception)
                }
            },
        )
    }

    private companion object {
        const val JPEG_QUALITY = 90
    }
}
