package app.siteproof.ui.camera

import android.graphics.Bitmap
import androidx.camera.core.ImageCapture
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.siteproof.ui.theme.SiteproofTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/** The camera screen with a fake camera (CameraX cannot run under Robolectric). */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CameraScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private class FakeShutter : ShutterControl {
        var shots = 0
        var appliedFlash = -1
        override fun takePicture(onFrame: (Bitmap, Int) -> Unit, onFailed: () -> Unit) {
            shots++
            onFrame(Bitmap.createBitmap(4, 3, Bitmap.Config.ARGB_8888), 90)
        }

        override fun setFlashMode(mode: Int) {
            appliedFlash = mode
        }
    }

    private fun show(
        state: CameraUiState = CameraUiState(),
        allowed: Boolean = true,
        shutter: ShutterControl? = FakeShutter(),
        onCaptured: (Bitmap, Int) -> Unit = { _, _ -> },
        onAskPermission: () -> Unit = {},
    ) {
        val preview: @Composable (Modifier, (ShutterControl?) -> Unit) -> Unit = { _, onReady ->
            LaunchedEffect(Unit) { onReady(shutter) }
        }
        compose.setContent {
            SiteproofTheme {
                CameraScreen(
                    state = state,
                    cameraAllowed = allowed,
                    onClose = {},
                    onAskPermission = onAskPermission,
                    onOpenSettings = {},
                    onCaptured = onCaptured,
                    onCaptureFailed = {},
                    onErrorShown = {},
                    cameraPreview = preview,
                )
            }
        }
    }

    @Test
    fun shutter_takesPicture_andHandsFrameOn() {
        val shutter = FakeShutter()
        var rotations = emptyList<Int>()
        show(shutter = shutter, onCaptured = { _, r -> rotations = rotations + r })

        compose.onNodeWithContentDescription("Take photo").assertIsEnabled().performClick()
        compose.onNodeWithContentDescription("Take photo").performClick()
        compose.waitForIdle()

        assertEquals(2, shutter.shots)
        assertEquals(listOf(90, 90), rotations)
    }

    @Test
    fun flash_cyclesAutoOnOff_andIsAppliedToCamera() {
        val shutter = FakeShutter()
        show(shutter = shutter)
        compose.waitForIdle()
        assertEquals(ImageCapture.FLASH_MODE_AUTO, shutter.appliedFlash)

        compose.onNodeWithContentDescription("Flash: auto. Tap to change").performClick()
        compose.waitForIdle()
        assertEquals(ImageCapture.FLASH_MODE_ON, shutter.appliedFlash)

        compose.onNodeWithContentDescription("Flash: on. Tap to change").performClick()
        compose.waitForIdle()
        assertEquals(ImageCapture.FLASH_MODE_OFF, shutter.appliedFlash)
        compose.onNodeWithContentDescription("Flash: off. Tap to change").performClick()
        compose.waitForIdle()
        assertEquals(ImageCapture.FLASH_MODE_AUTO, shutter.appliedFlash)
    }

    @Test
    fun savedCount_isShown() {
        show(state = CameraUiState(saved = 2))
        compose.onNodeWithText("2 photos saved to this job").assertExists()
    }

    @Test
    fun saveFailure_isShown() {
        show(state = CameraUiState(saved = 1, failed = true))
        compose.onNodeWithText("That photo could not be saved. Try again.").assertExists()
    }

    @Test
    fun noPermission_explainsAndAsks() {
        var asked = 0
        show(allowed = false, onAskPermission = { asked++ })
        compose.onNodeWithText("Allow the camera").assertExists()
        compose.onNodeWithText("Allow camera").performClick()
        assertEquals(1, asked)
        compose.onNodeWithContentDescription("Take photo").assertIsNotEnabled()
    }

    @Test
    fun noCamera_saysSo() {
        show(shutter = null)
        compose.waitForIdle()
        compose.onNodeWithText("Camera not available").assertExists()
        compose.onNodeWithContentDescription("Take photo").assertIsNotEnabled()
    }
}
