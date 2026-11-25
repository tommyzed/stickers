package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.model.StickerHistoryItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * Persists unlimited Recent Stickers (raw + processed lossless PNGs and JSON manifest)
 * in app-private storage (`filesDir/sticker_history/`) along with user preferences.
 */
class StickerHistoryStore(private val context: Context) {

    private val lock = Any()

    private val historyDir: File
        get() = File(context.filesDir, "sticker_history").apply { mkdirs() }

    private val manifestFile: File
        get() = File(historyDir, "history.json")

    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun getAutoSaveToPhotos(): Boolean = prefs.getBoolean(KEY_AUTO_SAVE_TO_PHOTOS, true)

    fun setAutoSaveToPhotos(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SAVE_TO_PHOTOS, enabled).apply()
    }

    suspend fun loadAll(): List<StickerHistoryItem> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val entries = readManifestEntries()
            val items = mutableListOf<StickerHistoryItem>()
            for (i in 0 until entries.length()) {
                val obj = entries.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                if (id.isBlank()) continue

                val rawFile = rawFileFor(id)
                val processedFile = processedFileFor(id)
                if (!rawFile.exists() || !processedFile.exists()) continue

                val rawBitmap = BitmapFactory.decodeFile(rawFile.absolutePath) ?: continue
                val processedBitmap = BitmapFactory.decodeFile(processedFile.absolutePath) ?: continue
                items.add(
                    StickerHistoryItem(
                        id = id,
                        prompt = obj.optString("prompt"),
                        rawBitmap = rawBitmap,
                        processedBitmap = processedBitmap,
                        timestamp = obj.optLong("timestamp", System.currentTimeMillis())
                    )
                )
            }
            items
        }
    }

    suspend fun saveOrInsertTop(item: StickerHistoryItem) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            writePng(rawFileFor(item.id), item.rawBitmap)
            writePng(processedFileFor(item.id), item.processedBitmap)

            val newEntry = JSONObject().apply {
                put("id", item.id)
                put("prompt", item.prompt)
                put("timestamp", item.timestamp)
            }

            val existing = readManifestEntries()
            val updated = JSONArray().apply {
                put(newEntry)
                for (i in 0 until existing.length()) {
                    val obj = existing.optJSONObject(i) ?: continue
                    if (obj.optString("id") != item.id) {
                        put(obj)
                    }
                }
            }
            writeManifestEntries(updated)
        }
    }

    suspend fun updateProcessedBitmap(itemId: String, processedBitmap: Bitmap) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            if (rawFileFor(itemId).exists()) {
                writePng(processedFileFor(itemId), processedBitmap)
            }
        }
    }

    suspend fun delete(itemId: String) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            rawFileFor(itemId).delete()
            processedFileFor(itemId).delete()

            val existing = readManifestEntries()
            val updated = JSONArray()
            for (i in 0 until existing.length()) {
                val obj = existing.optJSONObject(i) ?: continue
                if (obj.optString("id") != itemId) {
                    updated.put(obj)
                }
            }
            writeManifestEntries(updated)
        }
    }

    private fun rawFileFor(id: String): File = File(historyDir, "${id}_raw.png")

    private fun processedFileFor(id: String): File = File(historyDir, "${id}_processed.png")

    private fun writePng(target: File, bitmap: Bitmap) {
        val tmp = File(target.parentFile, "${target.name}.tmp")
        FileOutputStream(tmp).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }

    private fun readManifestEntries(): JSONArray {
        val file = manifestFile
        if (!file.exists()) return JSONArray()
        return try {
            val content = file.readText()
            if (content.isBlank()) JSONArray() else JSONArray(content)
        } catch (_: Exception) {
            JSONArray()
        }
    }

    private fun writeManifestEntries(entries: JSONArray) {
        val tmp = File(historyDir, "history.json.tmp")
        tmp.writeText(entries.toString())
        val target = manifestFile
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }

    companion object {
        private const val PREFS_NAME = "sticker_studio_prefs"
        private const val KEY_AUTO_SAVE_TO_PHOTOS = "auto_save_to_photos"
    }
}
