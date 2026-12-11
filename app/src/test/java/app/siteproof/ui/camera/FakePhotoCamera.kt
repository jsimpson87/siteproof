package app.siteproof.ui.camera

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import app.siteproof.data.files.TestImages
import java.io.File
import java.io.IOException

/** Stands in for CameraX: reports [status] and "takes" a small real JPEG. */
class FakePhotoCamera(
    var status: CameraStatus = CameraStatus.READY,
    var failCapture: Boolean = false,
) : PhotoCamera {
    var lastFlash: FlashMode? = null
        private set

    @Composable
    override fun Viewfinder(flash: FlashMode, onStatus: (CameraStatus) -> Unit, modifier: Modifier) {
        LaunchedEffect(Unit) { onStatus(status) }
        LaunchedEffect(flash) { lastFlash = flash }
        Box(modifier.background(Color.DarkGray))
    }

    override suspend fun takePicture(target: File) {
        if (failCapture) throw IOException("No space left on device")
        TestImages.jpeg(target, 40, 30)
    }
}
