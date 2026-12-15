package app.siteproof.ui.photo

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.siteproof.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Decoded photos, keyed by file and size bucket. Sized to a slice of the app's memory. */
private object PhotoCache {
    private val maxKb = (Runtime.getRuntime().maxMemory() / 1024 / 8).toInt()
    val cache = object : LruCache<String, ImageBitmap>(maxKb) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4 / 1024
    }
}

private sealed interface Loaded {
    data object Loading : Loaded
    data object Missing : Loaded
    data class Ready(val image: ImageBitmap) : Loaded
}

/**
 * Decodes a stored photo at roughly [maxPx] on its long side (power-of-two
 * subsampling, so a thumbnail never decodes the full 3000 px image).
 */
internal fun decodeScaled(file: File, maxPx: Int): ImageBitmap? {
    if (!file.isFile) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxPx) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeFile(file.path, options)?.asImageBitmap()
}

/** A stored photo. Shows a neutral box while loading and an icon if the file is missing. */
@Composable
fun PhotoImage(
    file: File,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    maxPx: Int = 640,
    contentScale: ContentScale = ContentScale.Crop,
    placeholder: Color = Color(0xFF8C969E),
) {
    val key = "${file.path}@$maxPx"
    val loaded by produceState<Loaded>(PhotoCache.cache.get(key)?.let { Loaded.Ready(it) } ?: Loaded.Loading, key) {
        if (value is Loaded.Ready) return@produceState
        val image = withContext(Dispatchers.IO) { runCatching { decodeScaled(file, maxPx) }.getOrNull() }
        value = if (image == null) {
            Loaded.Missing
        } else {
            PhotoCache.cache.put(key, image)
            Loaded.Ready(image)
        }
    }
    when (val l = loaded) {
        is Loaded.Ready -> Image(
            bitmap = l.image,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier,
        )
        else -> Box(
            modifier
                .background(placeholder)
                .semantics { if (contentDescription != null) this.contentDescription = contentDescription },
            contentAlignment = Alignment.Center,
        ) {
            if (l == Loaded.Missing) {
                Icon(
                    painterResource(R.drawable.ic_image_broken),
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}
