package com.example

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.example.data.PromptBlockedException
import com.example.data.StickerHistoryStore
import com.example.model.GenerationStage
import com.example.model.StickerHistoryItem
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
import java.io.File
import java.io.IOException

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
        val app = ApplicationProvider.getApplicationContext<Application>()
        File(app.filesDir, "sticker_history").deleteRecursively()
        val viewModel = StickerViewModel(app)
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

    @Test
    fun `StickerHistoryStore persists unlimited items across reload and deletes from disk`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val historyDir = File(app.filesDir, "sticker_history")
        historyDir.deleteRecursively()

        val store = StickerHistoryStore(app)
        val sample = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        for (i in 1..12) {
            store.saveOrInsertTop(
                StickerHistoryItem(
                    id = "item_$i",
                    prompt = "Prompt $i",
                    rawBitmap = sample,
                    processedBitmap = sample,
                    timestamp = 1000L + i
                )
            )
        }

        val reloaded = StickerHistoryStore(app).loadAll()
        assertEquals(12, reloaded.size)
        assertEquals("item_12", reloaded.first().id)
        assertEquals("item_1", reloaded.last().id)

        StickerHistoryStore(app).delete("item_5")
        val afterDelete = StickerHistoryStore(app).loadAll()
        assertEquals(11, afterDelete.size)
        assertTrue(afterDelete.none { it.id == "item_5" })
        assertTrue(!File(historyDir, "item_5_raw.png").exists())
        assertTrue(!File(historyDir, "item_5_processed.png").exists())
    }

    @Test
    fun `StickerViewModel persists autoSaveToPhotos setting across instances`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        File(app.filesDir, "sticker_history").deleteRecursively()
        StickerHistoryStore(app).setAutoSaveToPhotos(true)

        val vm1 = StickerViewModel(app)
        assertTrue(vm1.uiState.value.autoSaveToPhotos)
        vm1.onAutoSaveToPhotosChange(false)

        val vm2 = StickerViewModel(app)
        assertTrue(!vm2.uiState.value.autoSaveToPhotos)
    }

    @Test
    fun `cancelGeneration resets busy state and returns stage to IDLE`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        File(app.filesDir, "sticker_history").deleteRecursively()

        val viewModel = StickerViewModel(app)
        val deadline = System.currentTimeMillis() + 5_000
        while (viewModel.uiState.value.history.isEmpty() && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }

        viewModel.generateInstantDemo()
        assertTrue(viewModel.uiState.value.isBusy)

        viewModel.cancelGeneration()
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(!viewModel.uiState.value.isBusy)
        assertEquals(GenerationStage.IDLE, viewModel.uiState.value.stage)
        assertEquals("", viewModel.uiState.value.stageMessage)
        assertEquals(null, viewModel.uiState.value.error)
    }

    @Test
    fun `classifyError maps prompt policy blocks and quota errors cleanly`() {
        val blocked = PromptBlockedException(
            modelName = "gemini-nano-banana-2.1",
            rawDetail = "HTTP 400: Image generation blocked for unspecified reasons."
        )
        val blockedUi = StickerViewModel.classifyError(blocked, "fallback")
        assertEquals("Prompt Couldn't Be Generated", blockedUi.title)
        assertTrue(!blockedUi.showApiKeyAction)
        assertNotNull(blockedUi.technicalDetails)
        assertTrue(blockedUi.technicalDetails!!.contains("HTTP 400"))

        val quota = IOException("Image generation failed across all available models:\n• Nano Banana 2.1: HTTP 429: RESOURCE_EXHAUSTED")
        val quotaUi = StickerViewModel.classifyError(quota, "fallback")
        assertEquals("API Limit Reached", quotaUi.title)
        assertTrue(quotaUi.showApiKeyAction)
        assertNotNull(quotaUi.technicalDetails)
    }
}
