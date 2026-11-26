package com.example.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.example.model.GenerationStage
import com.example.model.ImageModelPreference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class PromptBlockedException(
    val modelName: String,
    val rawDetail: String
) : IOException("$modelName: $rawDetail")

class AiStickerRepository {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    companion object {
        private const val INTERACTIONS_ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/interactions"
        private const val API_REVISION_HEADER = "2026-05-20"

        val STAGE_1_PRO_IMAGE_MODELS = listOf(
            "gemini-3-pro-image"
        )

        val STAGE_2_NANO_BANANA_MODELS = listOf(
            "gemini-nano-banana-2.1",
            "gemini-3.1-flash-lite-image"
        )

        val STAGE_3_IMAGEN_MODELS = listOf(
            "imagen-3.0-generate-002",
            "imagen-3.0-fast-generate-001"
        )

        val PROMPT_ENHANCER_MODELS = listOf(
            "gemini-4-hydrogen"
            //"gemini-4-neon"
        )
    }

    suspend fun generateStickerImage(
        userPrompt: String,
        apiKey: String,
        preferredModel: ImageModelPreference = ImageModelPreference.PRO,
        onStageProgress: (GenerationStage) -> Unit = {}
    ): Bitmap = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank() || cleanKey == "MY_GEMINI_API_KEY") {
            throw IllegalArgumentException(
                "API Key is missing. Tap the Key (🔑) icon at the top to enter your GEMINI_API_KEY."
            )
        }

        // Professional sticker prompt: large framing, clean white background, native die-cut contour border
        val fullPrompt = "A professional die-cut vinyl sticker of: $userPrompt. " +
                "Large centered subject filling most of the frame, " +
                "thick solid white die-cut contour border around the subject, " +
                "bold crisp graphic outlines, vibrant rich colors, beautiful smooth cel shading, " +
                "isolated on a clean solid white background, modern vector sticker illustration, " +
                "commercial graphic design, masterpiece, 4k."

        val errors = mutableListOf<String>()

        if (preferredModel == ImageModelPreference.FAST) {
            // 1. Primary (Fast): Nano Banana 2.1
            tryGenerateInteractionsStage(
                stage = GenerationStage.STAGE_2_NANO_BANANA,
                models = listOf("gemini-nano-banana-2.1"),
                fullPrompt = fullPrompt,
                cleanKey = cleanKey,
                stageLabel = "Nano Banana 2.1",
                errors = errors,
                onStageProgress = onStageProgress
            )?.let { return@withContext it }

            // 2. Fallback to Nano Banana Pro, then Nano Banana 2 Lite
            tryGenerateInteractionsStage(
                stage = GenerationStage.STAGE_1_PRO_IMAGE,
                models = STAGE_1_PRO_IMAGE_MODELS,
                fullPrompt = fullPrompt,
                cleanKey = cleanKey,
                stageLabel = "Pro Fallback",
                errors = errors,
                onStageProgress = onStageProgress
            )?.let { return@withContext it }

            tryGenerateInteractionsStage(
                stage = GenerationStage.STAGE_2_NANO_BANANA,
                models = listOf("gemini-3.1-flash-lite-image"),
                fullPrompt = fullPrompt,
                cleanKey = cleanKey,
                stageLabel = "Lite Fallback",
                errors = errors,
                onStageProgress = onStageProgress
            )?.let { return@withContext it }
        } else {
            // ================= STAGE 1: Gemini 3 Pro Image (Nano Banana Pro) =================
            tryGenerateInteractionsStage(
                stage = GenerationStage.STAGE_1_PRO_IMAGE,
                models = STAGE_1_PRO_IMAGE_MODELS,
                fullPrompt = fullPrompt,
                cleanKey = cleanKey,
                stageLabel = "Stage 1",
                errors = errors,
                onStageProgress = onStageProgress
            )?.let { return@withContext it }

            // ================= STAGE 2: Gemini Nano Banana 2.1 & Lite =================
            tryGenerateInteractionsStage(
                stage = GenerationStage.STAGE_2_NANO_BANANA,
                models = STAGE_2_NANO_BANANA_MODELS,
                fullPrompt = fullPrompt,
                cleanKey = cleanKey,
                stageLabel = "Stage 2",
                errors = errors,
                onStageProgress = onStageProgress
            )?.let { return@withContext it }
        }

        // ================= STAGE 3: Google Imagen 3 =================
        try {
            onStageProgress(GenerationStage.STAGE_3_IMAGEN)
            for (model in STAGE_3_IMAGEN_MODELS) {
                try {
                    val bitmap = callImagenPredict(model, fullPrompt, cleanKey)
                    if (bitmap != null) return@withContext bitmap
                } catch (e: CancellationException) {
                    throw e
                } catch (e: PromptBlockedException) {
                    throw e
                } catch (e: Exception) {
                    errors.add("Stage 3 ($model): ${e.localizedMessage ?: e.message}")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: PromptBlockedException) {
            throw e
        } catch (e: Exception) {
            errors.add("Stage 3: ${e.localizedMessage ?: e.message}")
        }

        throw IOException(
            "Image generation failed across all available models:\n" +
                    errors.joinToString("\n• ", prefix = "• ")
        )
    }

    /**
     * Uses Gemini 4 reasoning models (`gemini-4-hydrogen` -> `gemini-4-neon`) via the Interactions API
     * to expand a short sticker idea into a vivid visual prompt without background/border boilerplate.
     */
    suspend fun enhancePrompt(
        userPrompt: String,
        apiKey: String
    ): String = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank() || cleanKey == "MY_GEMINI_API_KEY") {
            throw IllegalArgumentException(
                "API Key is missing. Tap the Key (🔑) icon at the top to enter your GEMINI_API_KEY."
            )
        }

        val cleanPrompt = userPrompt.trim()
        if (cleanPrompt.isBlank()) {
            throw IllegalArgumentException("Enter a short idea first to enhance it.")
        }

        val instructionPrompt = """
            Rewrite the user's sticker idea into a vivid, expressive die-cut vinyl sticker illustration description.
            Rules:
            - Write 1-2 punchy sentences, maximum 35 words.
            - Be specific about pose, facial expression, outfit/props, lighting style, and vibrant colors.
            - Do NOT mention background color, white borders, die-cut contours, or framing.
            - Return ONLY the rewritten prompt text with no quotes, prefix, or markdown.

            User idea: $cleanPrompt
        """.trimIndent()

        val encodedKey = URLEncoder.encode(cleanKey, "UTF-8")
        val url = "$INTERACTIONS_ENDPOINT?key=$encodedKey"
        val errors = mutableListOf<String>()

        for (modelName in PROMPT_ENHANCER_MODELS) {
            try {
                val requestBodyJson = JSONObject().apply {
                    put("model", modelName)
                    put("input", instructionPrompt)
                    put("generation_config", JSONObject().apply {
                        put("thinking_level", "low")
                    })
                }

                val request = Request.Builder()
                    .url(url)
                    .addHeader("x-goog-api-key", cleanKey)
                    .addHeader("Api-Revision", API_REVISION_HEADER)
                    .post(requestBodyJson.toString().toRequestBody(jsonMediaType))
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    val bodyString = response.body?.string() ?: throw IOException("Empty response from $modelName")
                    if (!response.isSuccessful) {
                        throw IOException("HTTP ${response.code}: ${extractApiErrorMessage(bodyString)}")
                    }

                    val enhancedText = parseTextFromInteractionsResponse(bodyString)
                        ?.trim()
                        ?.trim('"', '\'')
                        ?.trim()
                    if (!enhancedText.isNullOrBlank()) {
                        return@withContext enhancedText
                    }
                    throw IOException("No text returned from $modelName")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errors.add("$modelName: ${e.localizedMessage ?: e.message}")
            }
        }

        throw IOException(
            "Prompt enhancement failed across Gemini 4 models:\n" +
                    errors.joinToString("\n• ", prefix = "• ")
        )
    }

    private suspend inline fun tryGenerateInteractionsStage(
        stage: GenerationStage,
        models: List<String>,
        fullPrompt: String,
        cleanKey: String,
        stageLabel: String,
        errors: MutableList<String>,
        onStageProgress: (GenerationStage) -> Unit
    ): Bitmap? {
        try {
            onStageProgress(stage)
            for (model in models) {
                try {
                    val bitmap = callInteractionsImageGeneration(model, fullPrompt, cleanKey)
                    if (bitmap != null) return bitmap
                } catch (e: CancellationException) {
                    throw e
                } catch (e: PromptBlockedException) {
                    throw e
                } catch (e: Exception) {
                    errors.add("$stageLabel ($model): ${e.localizedMessage ?: e.message}")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: PromptBlockedException) {
            throw e
        } catch (e: Exception) {
            errors.add("$stageLabel: ${e.localizedMessage ?: e.message}")
        }
        return null
    }

    private fun parseTextFromInteractionsResponse(bodyString: String): String? {
        val json = JSONObject(bodyString)

        // 1. Standard Interactions API (`Api-Revision: 2026-05-20`): `steps` -> `model_output` -> `content`
        val steps = json.optJSONArray("steps")
        if (steps != null) {
            for (i in 0 until steps.length()) {
                val step = steps.getJSONObject(i)
                if (step.optString("type") == "model_output") {
                    val contentArray = step.optJSONArray("content") ?: continue
                    for (j in 0 until contentArray.length()) {
                        val block = contentArray.getJSONObject(j)
                        if (block.optString("type") == "text") {
                            val text = block.optString("text")
                            if (text.isNotBlank()) return text
                        }
                    }
                }
            }
        }

        // 2. Convenience top-level output_text
        val outputText = json.optString("output_text")
        if (outputText.isNotBlank()) return outputText

        // 3. Legacy `outputs` array fallback
        val outputs = json.optJSONArray("outputs")
        if (outputs != null) {
            for (i in 0 until outputs.length()) {
                val output = outputs.getJSONObject(i)
                if (output.optString("type") == "text") {
                    val text = output.optString("text")
                    if (text.isNotBlank()) return text
                }
            }
        }

        return null
    }

    /**
     * Calls the Gemini Interactions API (`POST /v1beta/interactions` with `Api-Revision: 2026-05-20`)
     * with both `?key=` query param and `x-goog-api-key` header for maximum gateway compatibility.
     */
    private suspend fun callInteractionsImageGeneration(
        modelName: String,
        prompt: String,
        apiKey: String
    ): Bitmap? {
        val interactionsJson = JSONObject().apply {
            put("model", modelName)
            put("input", prompt)
            put("response_format", JSONObject().apply {
                put("type", "image")
                put("aspect_ratio", "1:1")
                put("image_size", "1K")
            })
        }

        val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
        val url = "$INTERACTIONS_ENDPOINT?key=$encodedKey"

        val request = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Api-Revision", API_REVISION_HEADER)
            .post(interactionsJson.toString().toRequestBody(jsonMediaType))
            .build()

        httpClient.awaitResponse(request).use { response ->
            val bodyString = response.body?.string() ?: throw IOException("Empty response from $modelName")
            if (!response.isSuccessful) {
                val detail = extractApiErrorMessage(bodyString)
                if (isPromptPolicyBlock(response.code, detail)) {
                    throw PromptBlockedException(modelName, "HTTP ${response.code}: $detail")
                }
                throw IOException("HTTP ${response.code}: $detail")
            }

            val bitmap = parseImageFromInteractionsResponse(bodyString)
            if (bitmap != null) return bitmap
        }

        throw IOException("No image returned from $modelName")
    }

    private fun parseImageFromInteractionsResponse(bodyString: String): Bitmap? {
        val json = JSONObject(bodyString)

        // 1. Standard Interactions API (Api-Revision: 2026-05-20): iterate over `steps`
        val steps = json.optJSONArray("steps")
        if (steps != null) {
            for (i in 0 until steps.length()) {
                val step = steps.getJSONObject(i)
                if (step.optString("type") == "model_output") {
                    val contentArray = step.optJSONArray("content") ?: continue
                    for (j in 0 until contentArray.length()) {
                        val block = contentArray.getJSONObject(j)
                        if (block.optString("type") == "image") {
                            val base64Data = block.optString("data")
                            if (base64Data.isNotBlank()) {
                                val bytes = Base64.decode(base64Data, Base64.DEFAULT)
                                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                if (bmp != null) return bmp
                            }
                        }
                    }
                }
            }
        }

        // 2. Convenience top-level output_image
        val outputImage = json.optJSONObject("output_image")
        if (outputImage != null) {
            val base64Data = outputImage.optString("data")
            if (base64Data.isNotBlank()) {
                val bytes = Base64.decode(base64Data, Base64.DEFAULT)
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                if (bmp != null) return bmp
            }
        }

        return null
    }

    /**
     * Calls Google Imagen 3 via `:predict`. Highly reliable on Google AI Studio API keys.
     */
    private suspend fun callImagenPredict(
        modelName: String,
        prompt: String,
        apiKey: String
    ): Bitmap? {
        val rootJson = JSONObject().apply {
            put("instances", JSONArray().apply {
                put(JSONObject().apply {
                    put("prompt", prompt)
                })
            })
            put("parameters", JSONObject().apply {
                put("sampleCount", 1)
                put("aspectRatio", "1:1")
            })
        }

        val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
        val geminiUrl = "https://generativelanguage.googleapis.com/v1beta/models/$modelName:predict?key=$encodedKey"
        val vertexUrl = "https://aiplatform.googleapis.com/v1beta1/publishers/google/models/$modelName:predict?key=$encodedKey"

        val urls = if (apiKey.startsWith("AQ.", ignoreCase = true)) {
            listOf(geminiUrl, vertexUrl)
        } else {
            listOf(geminiUrl)
        }

        var lastException: IOException? = null
        for (url in urls) {
            val request = Request.Builder()
                .url(url)
                .addHeader("x-goog-api-key", apiKey)
                .post(rootJson.toString().toRequestBody(jsonMediaType))
                .build()

            try {
                httpClient.awaitResponse(request).use { response ->
                    val bodyString = response.body?.string() ?: throw IOException("Empty response from $modelName")
                    if (response.isSuccessful) {
                        val json = JSONObject(bodyString)
                        val predictions = json.optJSONArray("predictions")
                        if (predictions != null && predictions.length() > 0) {
                            val prediction = predictions.getJSONObject(0)
                            val base64Bytes = prediction.optString("bytesBase64Encoded")
                            if (base64Bytes.isNotBlank()) {
                                val decodedBytes = Base64.decode(base64Bytes, Base64.DEFAULT)
                                return BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size)
                            }
                        }
                    }
                    val detail = extractApiErrorMessage(bodyString)
                    if (isPromptPolicyBlock(response.code, detail)) {
                        throw PromptBlockedException(modelName, "HTTP ${response.code}: $detail")
                    }
                    lastException = IOException("HTTP ${response.code}: $detail")
                }
            } catch (e: PromptBlockedException) {
                throw e
            } catch (e: IOException) {
                lastException = e
            }
        }
        throw lastException ?: IOException("Failed to generate image with $modelName")
    }

    /**
     * Awaits an OkHttp call asynchronously and aborts the underlying socket immediately on coroutine cancellation.
     */
    private suspend fun OkHttpClient.awaitResponse(request: Request): Response =
        suspendCancellableCoroutine { continuation ->
            val call = newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onResponse(call: Call, response: Response) {
                    if (continuation.isCancelled) {
                        response.close()
                        return
                    }
                    continuation.resume(response)
                }

                override fun onFailure(call: Call, e: IOException) {
                    if (!continuation.isCancelled) {
                        continuation.resumeWithException(e)
                    }
                }
            })
        }

    private fun isPromptPolicyBlock(httpCode: Int, detail: String): Boolean {
        if (httpCode != 400) return false
        val lower = detail.lowercase()
        return lower.contains("image generation blocked") ||
            lower.contains("modify your input") ||
            lower.contains("safety") ||
            lower.contains("prohibited") ||
            lower.contains("policy")
    }

    private fun extractApiErrorMessage(rawResponse: String): String {
        return try {
            val json = JSONObject(rawResponse)
            val error = json.optJSONObject("error")
            if (error != null) {
                val msg = error.optString("message").trim()
                val status = error.optString("status").trim()
                when {
                    status.isNotBlank() && msg.isNotBlank() -> "$status: $msg"
                    msg.isNotBlank() -> msg
                    status.isNotBlank() -> status
                    else -> rawResponse.take(160)
                }
            } else {
                rawResponse.take(160)
            }
        } catch (e: Exception) {
            rawResponse.take(160)
        }
    }
}
