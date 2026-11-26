package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.AiStickerRepository
import com.example.data.PromptBlockedException
import com.example.data.StickerHistoryStore
import com.example.model.ExportFormat
import com.example.model.GenerationStage
import com.example.model.ImageModelPreference
import com.example.model.StickerError
import com.example.model.StickerHistoryItem
import com.example.util.BitmapProcessor
import com.example.util.ExportHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.UUID

data class StickerUiState(
    val prompt: String = "A grumpy ginger cat in samurai armor holding a katana, bold graphic lines",
    val selectedModel: ImageModelPreference = ImageModelPreference.FAST,
    val autoSaveToPhotos: Boolean = true,
    val isEnhancingPrompt: Boolean = false,
    val stage: GenerationStage = GenerationStage.IDLE,
    val stageMessage: String = "",
    val rawBitmap: Bitmap? = null,
    val processedBitmap: Bitmap? = null,
    val isBusy: Boolean = false,
    val outlineWidthPx: Float = 8f,
    val chromaTolerance: Float = 35f,
    val topCaption: String = "",
    val bottomCaption: String = "",
    val apiKey: String = "",
    val hasBuildConfigKey: Boolean = false,
    val history: List<StickerHistoryItem> = emptyList(),
    val error: StickerError? = null
)

sealed interface UiEvent {
    data class ShowToast(val message: String) : UiEvent
    data class ShowSnackbar(val message: String) : UiEvent
}

class StickerViewModel(
    application: Application,
    private val repository: AiStickerRepository = AiStickerRepository(),
    private val historyStore: StickerHistoryStore = StickerHistoryStore(application)
) : AndroidViewModel(application) {

    constructor(application: Application) : this(
        application = application,
        repository = AiStickerRepository(),
        historyStore = StickerHistoryStore(application)
    )

    private val _uiState = MutableStateFlow(StickerUiState())
    val uiState: StateFlow<StickerUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>()
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    private var reprocessJob: Job? = null
    private var generationJob: Job? = null
    private var enhanceJob: Job? = null

    init {
        val configKey = readBuildConfigApiKey()
        val initialKey = if (configKey.isNotBlank() && configKey != "MY_GEMINI_API_KEY") configKey else ""
        val autoSavePref = historyStore.getAutoSaveToPhotos()
        _uiState.update {
            it.copy(
                apiKey = initialKey,
                hasBuildConfigKey = initialKey.isNotBlank(),
                autoSaveToPhotos = autoSavePref
            )
        }

        // Restore persisted stickers from disk; fall back to starter demo only on an empty history
        viewModelScope.launch {
            val savedItems = historyStore.loadAll()
            if (savedItems.isNotEmpty()) {
                val newest = savedItems.first()
                _uiState.update {
                    it.copy(
                        prompt = newest.prompt.ifBlank { it.prompt },
                        rawBitmap = newest.rawBitmap,
                        processedBitmap = newest.processedBitmap,
                        history = savedItems,
                        stage = GenerationStage.IDLE,
                        stageMessage = ""
                    )
                }
            } else {
                generateInstantDemo()
            }
        }
    }

    fun onAutoSaveToPhotosChange(enabled: Boolean) {
        historyStore.setAutoSaveToPhotos(enabled)
        _uiState.update { it.copy(autoSaveToPhotos = enabled) }
    }

    fun onPromptChange(newPrompt: String) {
        _uiState.update { it.copy(prompt = newPrompt) }
    }

    fun onOutlineWidthChange(newWidth: Float) {
        _uiState.update { it.copy(outlineWidthPx = newWidth) }
        triggerReprocess()
    }

    fun onChromaToleranceChange(newTolerance: Float) {
        _uiState.update { it.copy(chromaTolerance = newTolerance) }
        triggerReprocess()
    }

    fun onTopCaptionChange(newCaption: String) {
        _uiState.update { it.copy(topCaption = newCaption) }
        triggerReprocess()
    }

    fun onBottomCaptionChange(newCaption: String) {
        _uiState.update { it.copy(bottomCaption = newCaption) }
        triggerReprocess()
    }

    fun onApiKeyChange(newKey: String) {
        val trimmed = newKey.trim()
        val fallbackKey = readBuildConfigApiKey().takeIf { it.isNotBlank() && it != "MY_GEMINI_API_KEY" }.orEmpty()
        _uiState.update {
            it.copy(
                apiKey = trimmed.ifBlank { fallbackKey }
            )
        }
    }

    fun onModelPreferenceChange(model: ImageModelPreference) {
        _uiState.update { it.copy(selectedModel = model) }
    }

    fun enhancePrompt() {
        val currentPrompt = _uiState.value.prompt.trim()
        if (currentPrompt.isBlank()) {
            _uiState.update {
                it.copy(
                    error = StickerError(
                        title = "Add a Prompt",
                        message = "Enter a short idea first to enhance it."
                    )
                )
            }
            return
        }

        val effectiveKey = _uiState.value.apiKey.ifBlank {
            readBuildConfigApiKey()
        }

        enhanceJob?.cancel()
        enhanceJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isEnhancingPrompt = true,
                    error = null
                )
            }
            try {
                val enhanced = repository.enhancePrompt(currentPrompt, effectiveKey)
                _uiState.update {
                    it.copy(
                        prompt = enhanced,
                        isEnhancingPrompt = false
                    )
                }
                _events.emit(UiEvent.ShowSnackbar("Prompt enhanced with Gemini 4!"))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isEnhancingPrompt = false,
                        error = classifyError(e, "Couldn't enhance your prompt right now.")
                    )
                }
            }
        }
    }

    fun generateInstantDemo() {
        reprocessJob?.cancel()
        generationJob?.cancel()
        generationJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    stage = GenerationStage.KEYING_PROCESSING,
                    stageMessage = "Generating instant demo sticker...",
                    error = null
                )
            }
            try {
                val demoRaw = BitmapProcessor.createInstantDemoBitmap()
                val processed = BitmapProcessor.processSticker(
                    source = demoRaw,
                    chromaTolerance = _uiState.value.chromaTolerance,
                    outlineWidthPx = _uiState.value.outlineWidthPx.toInt(),
                    topCaption = _uiState.value.topCaption,
                    bottomCaption = _uiState.value.bottomCaption
                )
                val demoPrompt = "A grumpy ginger cat holding a sword"
                val historyItem = StickerHistoryItem(
                    id = UUID.randomUUID().toString(),
                    prompt = demoPrompt,
                    rawBitmap = demoRaw,
                    processedBitmap = processed
                )
                _uiState.update { current ->
                    val filteredHistory = current.history.filterNot { it.prompt == demoPrompt && current.history.indexOf(it) == 0 }
                    current.copy(
                        rawBitmap = demoRaw,
                        processedBitmap = processed,
                        isBusy = false,
                        stage = GenerationStage.IDLE,
                        stageMessage = "",
                        history = listOf(historyItem) + filteredHistory.take(9)
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        stage = GenerationStage.FAILED,
                        error = classifyError(e, "Could not create starter demo sticker.")
                    )
                }
            }
        }
    }

    fun generateAiSticker() {
        val prompt = _uiState.value.prompt.trim()
        if (prompt.isBlank()) {
            _uiState.update {
                it.copy(
                    error = StickerError(
                        title = "Add a Prompt",
                        message = "Describe the sticker you'd like to create first."
                    )
                )
            }
            return
        }

        val effectiveKey = _uiState.value.apiKey.ifBlank {
            readBuildConfigApiKey()
        }

        val selectedModel = _uiState.value.selectedModel
        val initialStage = if (selectedModel == ImageModelPreference.FAST) {
            GenerationStage.STAGE_2_NANO_BANANA
        } else {
            GenerationStage.STAGE_1_PRO_IMAGE
        }

        reprocessJob?.cancel()
        generationJob?.cancel()
        generationJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    stage = initialStage,
                    stageMessage = initialStage.label,
                    error = null
                )
            }

            try {
                val rawAiBitmap = repository.generateStickerImage(
                    userPrompt = prompt,
                    apiKey = effectiveKey,
                    preferredModel = selectedModel,
                    onStageProgress = { currentStage ->
                        _uiState.update {
                            it.copy(
                                stage = currentStage,
                                stageMessage = currentStage.label
                            )
                        }
                    }
                )

                _uiState.update {
                    it.copy(
                        stage = GenerationStage.KEYING_PROCESSING,
                        stageMessage = GenerationStage.KEYING_PROCESSING.label
                    )
                }

                val processed = BitmapProcessor.processSticker(
                    source = rawAiBitmap,
                    chromaTolerance = _uiState.value.chromaTolerance,
                    outlineWidthPx = _uiState.value.outlineWidthPx.toInt(),
                    topCaption = _uiState.value.topCaption,
                    bottomCaption = _uiState.value.bottomCaption
                )

                val historyItem = StickerHistoryItem(
                    id = UUID.randomUUID().toString(),
                    prompt = prompt,
                    rawBitmap = rawAiBitmap,
                    processedBitmap = processed
                )

                _uiState.update { current ->
                    current.copy(
                        rawBitmap = rawAiBitmap,
                        processedBitmap = processed,
                        isBusy = false,
                        stage = GenerationStage.COMPLETED,
                        stageMessage = "AI Sticker Created!",
                        history = listOf(historyItem) + current.history
                    )
                }

                historyStore.saveOrInsertTop(historyItem)

                if (_uiState.value.autoSaveToPhotos) {
                    val saveResult = ExportHelper.saveStickerToGallery(getApplication(), processed, prompt)
                    if (saveResult.isSuccess) {
                        _events.emit(UiEvent.ShowSnackbar("Sticker created & saved to Photos (AI Sticker Studio)!"))
                    } else {
                        _events.emit(
                            UiEvent.ShowSnackbar(
                                "Sticker created! (Could not auto-save to Photos: ${saveResult.exceptionOrNull()?.message})"
                            )
                        )
                    }
                } else {
                    _events.emit(UiEvent.ShowSnackbar("Sticker created! Tap Save, Copy, or Share."))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        stage = GenerationStage.FAILED,
                        error = classifyError(e, "Couldn't create your sticker right now. Please try again.")
                    )
                }
            }
        }
    }

    fun cancelGeneration() {
        generationJob?.cancel()
        generationJob = null
        _uiState.update {
            it.copy(
                isBusy = false,
                stage = GenerationStage.IDLE,
                stageMessage = "",
                error = null
            )
        }
        viewModelScope.launch {
            _events.emit(UiEvent.ShowSnackbar("Generation stopped"))
        }
    }

    private fun triggerReprocess() {
        val raw = _uiState.value.rawBitmap ?: return
        reprocessJob?.cancel()
        reprocessJob = viewModelScope.launch {
            val processed = BitmapProcessor.processSticker(
                source = raw,
                chromaTolerance = _uiState.value.chromaTolerance,
                outlineWidthPx = _uiState.value.outlineWidthPx.toInt(),
                topCaption = _uiState.value.topCaption,
                bottomCaption = _uiState.value.bottomCaption
            )
            val updatedIds = mutableListOf<String>()
            _uiState.update { current ->
                val updatedHistory = current.history.map { item ->
                    if (item.rawBitmap === raw) {
                        updatedIds.add(item.id)
                        item.copy(processedBitmap = processed)
                    } else {
                        item
                    }
                }
                current.copy(
                    processedBitmap = processed,
                    history = updatedHistory
                )
            }
            for (itemId in updatedIds) {
                historyStore.updateProcessedBitmap(itemId, processed)
            }
        }
    }

    fun selectHistoryItem(item: StickerHistoryItem) {
        _uiState.update {
            it.copy(
                prompt = item.prompt,
                rawBitmap = item.rawBitmap,
                processedBitmap = item.processedBitmap
            )
        }
        triggerReprocess()
    }

    fun deleteHistoryItem(item: StickerHistoryItem) {
        reprocessJob?.cancel()
        _uiState.update { current ->
            val updatedHistory = current.history.filterNot { it.id == item.id }
            val deletingActive = current.rawBitmap === item.rawBitmap
            if (deletingActive) {
                val nextItem = updatedHistory.firstOrNull()
                current.copy(
                    prompt = nextItem?.prompt ?: current.prompt,
                    rawBitmap = nextItem?.rawBitmap,
                    processedBitmap = nextItem?.processedBitmap,
                    history = updatedHistory
                )
            } else {
                current.copy(history = updatedHistory)
            }
        }
        viewModelScope.launch {
            historyStore.delete(item.id)
            _events.emit(UiEvent.ShowSnackbar("Removed from Recent Stickers"))
        }
    }

    fun saveCurrentStickerToPhotos(context: Context) {
        val bitmap = _uiState.value.processedBitmap ?: return
        val prompt = _uiState.value.prompt
        viewModelScope.launch {
            val result = ExportHelper.saveStickerToGallery(context, bitmap, prompt)
            if (result.isSuccess) {
                _events.emit(UiEvent.ShowSnackbar("Saved to Google Photos folder (Pictures/AI Sticker Studio)!"))
            } else {
                _events.emit(UiEvent.ShowSnackbar("Failed to save to Photos: ${result.exceptionOrNull()?.message}"))
            }
        }
    }

    fun copyToClipboard(context: Context) {
        val bitmap = _uiState.value.processedBitmap ?: return
        viewModelScope.launch {
            val result = ExportHelper.copyStickerToClipboard(context, bitmap)
            if (result.isSuccess) {
                _events.emit(UiEvent.ShowSnackbar("Copied sticker to clipboard! Ready to paste into Gboard, WhatsApp, or Telegram."))
            } else {
                _events.emit(UiEvent.ShowSnackbar("Failed to copy sticker: ${result.exceptionOrNull()?.message}"))
            }
        }
    }

    fun shareSticker(context: Context, format: ExportFormat) {
        val bitmap = _uiState.value.processedBitmap ?: return
        viewModelScope.launch {
            val result = ExportHelper.shareSticker(context, bitmap, format)
            if (result.isFailure) {
                _events.emit(UiEvent.ShowSnackbar("Failed to share sticker: ${result.exceptionOrNull()?.message}"))
            }
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(error = null) }
    }

    companion object {
        fun classifyError(throwable: Throwable, fallbackMessage: String): StickerError {
            val raw = throwable.localizedMessage ?: throwable.message ?: throwable.javaClass.simpleName
            val lower = raw.lowercase()

            if (throwable is PromptBlockedException ||
                lower.contains("image generation blocked") ||
                lower.contains("modify your input") ||
                lower.contains("safety") ||
                lower.contains("prohibited")
            ) {
                return StickerError(
                    title = "Prompt Couldn't Be Generated",
                    message = "The AI safety filter blocked this prompt — this often happens with real people, celebrities, copyrighted characters, or restricted themes. Try describing an original character or style instead.",
                    technicalDetails = raw,
                    showApiKeyAction = false
                )
            }

            if (throwable is IllegalArgumentException && lower.contains("api key is missing")) {
                return StickerError(
                    title = "API Key Needed",
                    message = "Add your Gemini API key using the key icon at the top to generate stickers.",
                    technicalDetails = null,
                    showApiKeyAction = true
                )
            }

            if (lower.contains("http 429") ||
                lower.contains("resource_exhausted") ||
                lower.contains("quota") ||
                lower.contains("rate limit") ||
                lower.contains("ai.dev")
            ) {
                return StickerError(
                    title = "API Limit Reached",
                    message = "Your Gemini API key hit a rate limit or quota restriction. Wait a moment and try again, or check your plan in Google AI Studio.",
                    technicalDetails = raw,
                    showApiKeyAction = true
                )
            }

            if (lower.contains("http 401") ||
                lower.contains("http 403") ||
                lower.contains("unauthenticated") ||
                lower.contains("permission_denied") ||
                lower.contains("api_key_invalid")
            ) {
                return StickerError(
                    title = "API Key Issue",
                    message = "Your Gemini API key couldn't access the image model. Double-check your key or billing setup in Google AI Studio.",
                    technicalDetails = raw,
                    showApiKeyAction = true
                )
            }

            if (throwable is UnknownHostException ||
                throwable is SocketTimeoutException ||
                lower.contains("unable to resolve host") ||
                lower.contains("timeout") ||
                lower.contains("failed to connect")
            ) {
                return StickerError(
                    title = "Connection Problem",
                    message = "Couldn't reach the image generation servers. Check your internet connection and try again.",
                    technicalDetails = raw,
                    showApiKeyAction = false
                )
            }

            return StickerError(
                title = "Couldn't Create Sticker",
                message = fallbackMessage,
                technicalDetails = raw,
                showApiKeyAction = true
            )
        }
    }

    private fun readBuildConfigApiKey(): String {
        return try {
            val field = BuildConfig::class.java.getDeclaredField("GEMINI_API_KEY")
            field.isAccessible = true
            (field.get(null) as? String).orEmpty()
        } catch (e: Throwable) {
            ""
        }
    }
}
