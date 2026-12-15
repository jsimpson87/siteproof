package app.siteproof.data.photo

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhotoEncoderTest {

    @Test
    fun targetSize_keepsSmallImages_andSwapsSidesForQuarterTurns() {
        assertEquals(800 to 600, PhotoEncoder.targetSize(800, 600, 0))
        assertEquals(600 to 800, PhotoEncoder.targetSize(800, 600, 90))
        assertEquals(600 to 800, PhotoEncoder.targetSize(800, 600, 270))
        assertEquals(800 to 600, PhotoEncoder.targetSize(800, 600, 180))
        assertEquals(600 to 800, PhotoEncoder.targetSize(800, 600, -90))
    }

    @Test
    fun targetSize_scalesLongSideDownToMax() {
        assertEquals(3000 to 2250, PhotoEncoder.targetSize(4000, 3000, 0))
        assertEquals(2250 to 3000, PhotoEncoder.targetSize(4000, 3000, 90))
        assertEquals(3000 to 3000, PhotoEncoder.targetSize(4000, 4000, 0))
    }

    @Test
    fun encode_rotatesScalesAndWritesJpegWithoutExif() {
        val source = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val encoded = PhotoEncoder.encode(source, rotationDegrees = 90, maxEdge = 200)

        assertEquals(150, encoded.widthPx)
        assertEquals(200, encoded.heightPx)
        // JPEG start-of-image marker.
        assertEquals(0xFF.toByte(), encoded.jpeg[0])
        assertEquals(0xD8.toByte(), encoded.jpeg[1])
        // No EXIF block (APP1 "Exif"), so no location or device details.
        assertFalse(String(encoded.jpeg, Charsets.ISO_8859_1).contains("Exif"))

        val decoded = BitmapFactory.decodeByteArray(encoded.jpeg, 0, encoded.jpeg.size)
        assertEquals(150, decoded.width)
        assertEquals(200, decoded.height)
    }
}
