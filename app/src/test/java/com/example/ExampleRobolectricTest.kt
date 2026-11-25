package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.example.util.BitmapProcessor
import com.example.viewmodel.StickerViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("AI Sticker Studio", appName)
    }

    @Test
    fun `instant demo bitmap generates 512x512 bitmap`() {
        val demoBitmap = BitmapProcessor.createInstantDemoBitmap()
        assertEquals(512, demoBitmap.width)
        assertEquals(512, demoBitmap.height)
        // Corner (0,0) should be Chroma Green
        val cornerColor = demoBitmap.getPixel(0, 0)
        assertEquals(0, Color.red(cornerColor))
        assertEquals(255, Color.green(cornerColor))
        assertEquals(0, Color.blue(cornerColor))
    }

    @Test
    fun `processSticker removes chroma background`() = runBlocking {
        val demoBitmap = BitmapProcessor.createInstantDemoBitmap()
        val processed = BitmapProcessor.processSticker(
            source = demoBitmap,
            chromaTolerance = 35f,
            outlineWidthPx = 8,
            topCaption = "TOP TEST",
            bottomCaption = "BOTTOM TEST"
        )
        assertEquals(512, processed.width)
        assertEquals(512, processed.height)
        // Corner (0,0) must now be transparent!
        val cornerAlpha = Color.alpha(processed.getPixel(0, 0))
        assertEquals(0, cornerAlpha)
        // Center pixel of cat head should remain opaque
        val centerAlpha = Color.alpha(processed.getPixel(256, 256))
        assertEquals(255, centerAlpha)
    }

    @Test
    fun `processSticker auto-crops white background and scales small subject to fill canvas`() = runBlocking {
        val smallSubject = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        smallSubject.eraseColor(Color.WHITE)
        val canvas = Canvas(smallSubject)
        val redPaint = Paint().apply {
            color = Color.RED
            style = Paint.Style.FILL
        }
        // Small 100x100 square centered at (206..306, 206..306)
        canvas.drawRect(206f, 206f, 306f, 306f, redPaint)

        val processed = BitmapProcessor.processSticker(
            source = smallSubject,
            chromaTolerance = 35f,
            outlineWidthPx = 8
        )

        assertEquals(512, processed.width)
        assertEquals(512, processed.height)
        assertEquals(0, Color.alpha(processed.getPixel(0, 0)))
        assertEquals(255, Color.alpha(processed.getPixel(100, 256)))
        assertEquals(255, Color.alpha(processed.getPixel(412, 256)))
    }

    @Test
    fun `deleteHistoryItem removes item and clears active canvas when empty`() = runBlocking {
        val viewModel = StickerViewModel()
        val deadline = System.currentTimeMillis() + 5_000
        while (viewModel.uiState.value.history.isEmpty() && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        val firstItem = viewModel.uiState.value.history.firstOrNull()
        assertNotNull(firstItem)

        viewModel.deleteHistoryItem(firstItem!!)
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(viewModel.uiState.value.history.isEmpty())
        assertEquals(null, viewModel.uiState.value.processedBitmap)
        assertEquals(null, viewModel.uiState.value.rawBitmap)
    }
}
