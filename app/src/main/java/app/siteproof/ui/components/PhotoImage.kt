package app.siteproof.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import app.siteproof.data.files.PhotoLoader

/** The app's photo loader; provided once at the root (see SiteproofApp). */
val LocalPhotoLoader = staticCompositionLocalOf<PhotoLoader> { error("No PhotoLoader provided") }

/**
 * A stored photo, decoded off the main thread at about [maxSidePx] on its long
 * side. Shows a neutral tile until it is ready (or if the file is unreadable).
 */
@Composable
fun PhotoImage(
    relativePath: String,
    maxSidePx: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    placeholder: Color = Color(0xFF4F5862),
) {
    val loader = LocalPhotoLoader.current
    val bitmap by produceState<ImageBitmap?>(null, relativePath, maxSidePx) {
        value = loader.load(relativePath, maxSidePx)?.asImageBitmap()
    }
    Box(modifier.background(if (bitmap == null) placeholder else Color.Transparent)) {
        bitmap?.let {
            Image(it, contentDescription = contentDescription, contentScale = contentScale, modifier = Modifier.fillMaxSize())
        }
    }
}
