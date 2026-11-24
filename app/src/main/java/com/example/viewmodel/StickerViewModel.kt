package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.AiStickerRepository
import com.example.model.ExportFormat
import com.example.model.GenerationStage
import com.example.model.ImageModelPreference
import com.example.model.PresetPrompt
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
import java.util.UUID

data class StickerUiState(
    val prompt: String = "A grumpy ginger cat in samurai armor holding a katana, bold graphic lines",
    val selectedModel: ImageModelPreference = ImageModelPreference.FAST,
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
    val errorMessage: String? = null
)

sealed interface UiEvent {
    data class ShowToast(val message: String) : UiEvent
    data class ShowSnackbar(val message: String) : UiEvent
}

class StickerViewModel(
    private val repository: AiStickerRepository = AiStickerRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(StickerUiState())
    val uiState: StateFlow<StickerUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>()
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    private var reprocessJob: Job? = null
    private var generationJob: Job? = null
    private var enhanceJob: Job? = null

    val presetPrompts = listOf(
        PresetPrompt("Grumpy Cat", "A grumpy ginger cat in samurai armor holding a katana, bold graphic lines, vibrant sticker art", "🐱"),
        PresetPrompt("Cyber Shiba", "Cyberpunk neon Shiba Inu wearing a glowing visor, sleek mecha details, sticker style", "🐕"),
        PresetPrompt("Space Otter", "Cute astronaut otter floating and drinking bubble tea in zero gravity, vibrant die-cut sticker", "🦦"),
        PresetPrompt("Vaporwave Tape", "Retro vaporwave cassette tape with palm trees and geometric neon sun, crisp vector sticker", "📼"),
        PresetPrompt("Wizard Pizza", "Cozy bearded wizard casting magical sparkles over a slice of pepperoni pizza, vibrant sticker illustration", "🧙"),
        PresetPrompt("Cool Chameleon", "Rainbow chameleon wearing 80s sunglasses riding a skateboard, clean sticker aesthetic", "🦎")
    )

    init {
        // Initialize API key from BuildConfig (.env) if available
        val configKey = readBuildConfigApiKey()
        val initialKey = if (configKey.isNotBlank() && configKey != "MY_GEMINI_API_KEY") configKey else ""
        _uiState.update {
            it.copy(
                apiKey = initialKey,
                hasBuildConfigKey = initialKey.isNotBlank()
            )
        }

        // Start with instant demo so the user immediately sees a working canvas on first launch!
        generateInstantDemo()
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

    fun selectPreset(preset: PresetPrompt) {
        _uiState.update { it.copy(prompt = preset.prompt) }
    }

    fun onModelPreferenceChange(model: ImageModelPreference) {
        _uiState.update { it.copy(selectedModel = model) }
    }

    fun enhancePrompt() {
        val currentPrompt = _uiState.value.prompt.trim()
        if (currentPrompt.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Enter a short idea first to enhance it.") }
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
                    errorMessage = null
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
                        errorMessage = e.localizedMessage ?: "Failed to enhance prompt."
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
                    errorMessage = null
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
                        errorMessage = "Error creating demo: ${e.localizedMessage}"
                    )
                }
            }
        }
    }

    fun generateAiSticker() {
        val prompt = _uiState.value.prompt.trim()
        if (prompt.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Please enter a description for your sticker.") }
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
                    errorMessage = null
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
                        history = listOf(historyItem) + current.history.take(9)
                    )
                }
                _events.emit(UiEvent.ShowSnackbar("Sticker created! Tap Copy or Share to use it."))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        stage = GenerationStage.FAILED,
                        errorMessage = e.localizedMessage ?: "Failed to generate sticker."
                    )
                }
            }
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
            _uiState.update { current ->
                val updatedHistory = current.history.map { item ->
                    if (item.rawBitmap === raw) item.copy(processedBitmap = processed) else item
                }
                current.copy(
                    processedBitmap = processed,
                    history = updatedHistory
                )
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
        _uiState.update { it.copy(errorMessage = null) }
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
