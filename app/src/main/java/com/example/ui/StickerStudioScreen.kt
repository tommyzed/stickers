package com.example.ui

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ExportFormat
import com.example.model.GenerationStage
import com.example.model.ImageModelPreference
import com.example.model.StickerError
import com.example.model.StickerHistoryItem
import com.example.ui.theme.BrandGradientColors
import com.example.ui.theme.Ink100
import com.example.ui.theme.Ink300
import com.example.ui.theme.Ink400
import com.example.ui.theme.Ink600
import com.example.ui.theme.NeonMint
import com.example.ui.theme.Obsidian600
import com.example.ui.theme.Obsidian700
import com.example.ui.theme.Obsidian800
import com.example.ui.theme.Obsidian900
import com.example.ui.theme.Obsidian950
import com.example.ui.theme.RoseError
import com.example.ui.theme.WarmAmber
import com.example.ui.theme.WarmCoral
import com.example.viewmodel.StickerViewModel
import com.example.viewmodel.UiEvent

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun StickerStudioScreen(
    viewModel: StickerViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val haptics = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showKeyDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showRawChromaKey by remember { mutableStateOf(false) }
    var showModelDropdown by remember { mutableStateOf(false) }
    var selectedToolTab by remember { mutableIntStateOf(0) }
    var itemPendingDelete by remember { mutableStateOf<StickerHistoryItem?>(null) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.ShowSnackbar -> snackbarHostState.showSnackbar(event.message)
                is UiEvent.ShowToast -> snackbarHostState.showSnackbar(event.message)
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Obsidian950,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(14.dp),
                    containerColor = Obsidian800,
                    contentColor = Ink100,
                    actionColor = WarmCoral
                )
            }
        },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Obsidian950,
                    titleContentColor = Ink100
                ),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Brush.linearGradient(BrandGradientColors)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = Obsidian950,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "AI Sticker Studio",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = Ink100,
                                    letterSpacing = (-0.2).sp
                                )
                            )
                            Text(
                                text = "512×512 Die-Cut Stickers",
                                style = MaterialTheme.typography.labelSmall.copy(color = Ink400)
                            )
                        }
                    }
                },
                actions = {
                    val hasKey = uiState.apiKey.isNotBlank()
                    Row(
                        modifier = Modifier.padding(end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = { showSettingsDialog = true },
                            modifier = Modifier.testTag("settings_button"),
                            shape = CircleShape,
                            color = Obsidian800,
                            border = BorderStroke(1.dp, Obsidian700)
                        ) {
                            Box(
                                modifier = Modifier.padding(8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Settings,
                                    contentDescription = "Settings",
                                    tint = Ink100,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Surface(
                            onClick = { showKeyDialog = true },
                            modifier = Modifier.testTag("api_key_button"),
                            shape = CircleShape,
                            color = Obsidian800,
                            border = BorderStroke(
                                1.dp,
                                if (hasKey) NeonMint.copy(alpha = 0.45f) else WarmAmber.copy(alpha = 0.55f)
                            )
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(if (hasKey) NeonMint else WarmAmber)
                                    )
                                    Icon(
                                        imageVector = Icons.Default.Key,
                                        contentDescription = "API Key Configuration",
                                        tint = if (hasKey) Ink100 else WarmAmber,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 620.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // STAGE PROGRESS INDICATOR PILL
                if (uiState.isBusy || uiState.stage == GenerationStage.COMPLETED) {
                    StageStatusBadge(
                        stage = uiState.stage,
                        message = uiState.stageMessage,
                        isBusy = uiState.isBusy,
                        onCancel = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.cancelGeneration()
                        }
                    )
                }

                // HERO CANVAS PREVIEW
                StickerCanvasCard(
                    rawBitmap = uiState.rawBitmap,
                    processedBitmap = uiState.processedBitmap,
                    showRaw = showRawChromaKey,
                    isBusy = uiState.isBusy,
                    showManualSaveButton = !uiState.autoSaveToPhotos && uiState.processedBitmap != null,
                    onToggleRaw = { showRawChromaKey = !showRawChromaKey },
                    onSaveToPhotos = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.saveCurrentStickerToPhotos(context)
                    }
                )

                // EXPORT & CLIPBOARD ACTION ROW
                ExportActionButtonsRow(
                    hasBitmap = uiState.processedBitmap != null,
                    isBusy = uiState.isBusy,
                    onCopyToClipboard = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.copyToClipboard(context)
                    },
                    onSharePng = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.shareSticker(context, ExportFormat.PNG)
                    },
                    onShareWebp = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.shareSticker(context, ExportFormat.WEBP)
                    }
                )

                // PROMPT & GENERATION CARD
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Obsidian900),
                    border = BorderStroke(1.dp, Obsidian700)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Sticker Prompt",
                                style = MaterialTheme.typography.titleSmall.copy(color = Ink100)
                            )
                            val canEnhance = !uiState.isBusy && !uiState.isEnhancingPrompt && uiState.prompt.isNotBlank()
                            Surface(
                                onClick = {
                                    focusManager.clearFocus()
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.enhancePrompt()
                                },
                                enabled = canEnhance,
                                modifier = Modifier.testTag("enhance_prompt_button"),
                                shape = CircleShape,
                                color = if (canEnhance || uiState.isEnhancingPrompt) WarmAmber.copy(alpha = 0.14f) else Obsidian800,
                                border = BorderStroke(
                                    1.dp,
                                    if (canEnhance || uiState.isEnhancingPrompt) WarmAmber.copy(alpha = 0.5f) else Obsidian700
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (uiState.isEnhancingPrompt) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(13.dp),
                                            strokeWidth = 2.dp,
                                            color = WarmAmber
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = null,
                                            tint = if (canEnhance) WarmAmber else Ink600,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    Text(
                                        text = if (uiState.isEnhancingPrompt) "Enhancing..." else "Enhance (Gemini 4)",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            color = if (canEnhance || uiState.isEnhancingPrompt) WarmAmber else Ink600
                                        )
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = uiState.prompt,
                            onValueChange = { viewModel.onPromptChange(it) },
                            placeholder = {
                                Text(
                                    text = "Describe your sticker (e.g. Grumpy ginger cat holding a sword)...",
                                    color = Ink400
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("prompt_input"),
                            minLines = 2,
                            maxLines = 4,
                            shape = RoundedCornerShape(14.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = {
                                focusManager.clearFocus()
                                viewModel.generateAiSticker()
                            }),
                            trailingIcon = {
                                if (uiState.prompt.isNotEmpty()) {
                                    IconButton(onClick = { viewModel.onPromptChange("") }) {
                                        Icon(Icons.Default.Clear, contentDescription = "Clear prompt", tint = Ink400)
                                    }
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = WarmCoral,
                                unfocusedBorderColor = Obsidian700,
                                focusedContainerColor = Obsidian800,
                                unfocusedContainerColor = Obsidian800,
                                focusedTextColor = Ink100,
                                unfocusedTextColor = Ink100,
                                cursorColor = WarmCoral
                            )
                        )

                        // Image Generation Model Selector Dropdown (Speed vs. Quality)
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Surface(
                                onClick = { showModelDropdown = true },
                                enabled = !uiState.isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("model_dropdown"),
                                shape = RoundedCornerShape(14.dp),
                                color = Obsidian800,
                                border = BorderStroke(1.dp, Obsidian700)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 11.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (uiState.selectedModel == ImageModelPreference.FAST) NeonMint else WarmAmber
                                                )
                                        )
                                        Text(
                                            text = if (uiState.selectedModel == ImageModelPreference.FAST) "Model: ⚡ Fast" else "Model: 💪🏽 Pro",
                                            style = MaterialTheme.typography.labelLarge.copy(color = Ink100)
                                        )
                                        Text(
                                            text = uiState.selectedModel.displayName,
                                            style = MaterialTheme.typography.labelSmall.copy(color = Ink400)
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Default.ArrowDropDown,
                                        contentDescription = "Select model",
                                        tint = Ink300
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = showModelDropdown,
                                onDismissRequest = { showModelDropdown = false },
                                containerColor = Obsidian800
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "⚡ Fast · Nano Banana 2.1",
                                            color = if (uiState.selectedModel == ImageModelPreference.FAST) NeonMint else Ink100,
                                            fontWeight = if (uiState.selectedModel == ImageModelPreference.FAST) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        viewModel.onModelPreferenceChange(ImageModelPreference.FAST)
                                        showModelDropdown = false
                                    },
                                    modifier = Modifier.testTag("model_option_fast")
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "💪🏽 Pro · Nano Banana Pro",
                                            color = if (uiState.selectedModel == ImageModelPreference.PRO) WarmAmber else Ink100,
                                            fontWeight = if (uiState.selectedModel == ImageModelPreference.PRO) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        viewModel.onModelPreferenceChange(ImageModelPreference.PRO)
                                        showModelDropdown = false
                                    },
                                    modifier = Modifier.testTag("model_option_pro")
                                )
                            }
                        }

                        // Hero Gradient Action Button: Generate!
                        val generateEnabled = !uiState.isBusy && uiState.prompt.isNotBlank()
                        Button(
                            onClick = {
                                focusManager.clearFocus()
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.generateAiSticker()
                            },
                            enabled = generateEnabled,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("generate_button"),
                            contentPadding = PaddingValues(0.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.Transparent,
                                contentColor = Obsidian950,
                                disabledContainerColor = Obsidian800,
                                disabledContentColor = Ink600
                            ),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        brush = if (generateEnabled) {
                                            Brush.horizontalGradient(BrandGradientColors)
                                        } else {
                                            SolidColor(Obsidian800)
                                        },
                                        shape = RoundedCornerShape(16.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (uiState.isBusy) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            color = WarmCoral,
                                            strokeWidth = 2.2.dp
                                        )
                                        Text(
                                            text = "Generating...",
                                            style = MaterialTheme.typography.labelLarge.copy(color = Ink300)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = null,
                                            tint = if (generateEnabled) Obsidian950 else Ink600,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "Generate!",
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (generateEnabled) Obsidian950 else Ink600
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // REAL-TIME TOOL ADJUSTMENT TABS (Die-Cut Borders & Meme Captions)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Obsidian900),
                    border = BorderStroke(1.dp, Obsidian700)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        // Modern Segmented Pill Switcher
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Obsidian800)
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            SegmentedPillTab(
                                selected = selectedToolTab == 0,
                                onClick = { selectedToolTab = 0 },
                                icon = Icons.Default.Tune,
                                label = "Border & Cutout",
                                modifier = Modifier.weight(1f)
                            )
                            SegmentedPillTab(
                                selected = selectedToolTab == 1,
                                onClick = { selectedToolTab = 1 },
                                icon = Icons.Default.Layers,
                                label = "Meme Captions",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        if (selectedToolTab == 0) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                // Outline Width Slider
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Die-Cut White Outline",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = Ink100,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = WarmCoral.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, WarmCoral.copy(alpha = 0.4f))
                                    ) {
                                        Text(
                                            text = "${uiState.outlineWidthPx.toInt()} px",
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                color = WarmCoral,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Slider(
                                    value = uiState.outlineWidthPx,
                                    onValueChange = { viewModel.onOutlineWidthChange(it) },
                                    valueRange = 0f..16f,
                                    steps = 15,
                                    colors = SliderDefaults.colors(
                                        thumbColor = WarmCoral,
                                        activeTrackColor = WarmCoral,
                                        inactiveTrackColor = Obsidian700
                                    ),
                                    modifier = Modifier.testTag("outline_slider")
                                )

                                // Background Cutout Sensitivity Slider
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Background Cutout Sensitivity",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = Ink100,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = WarmAmber.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, WarmAmber.copy(alpha = 0.4f))
                                    ) {
                                        Text(
                                            text = "${uiState.chromaTolerance.toInt()}",
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                color = WarmAmber,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Slider(
                                    value = uiState.chromaTolerance,
                                    onValueChange = { viewModel.onChromaToleranceChange(it) },
                                    valueRange = 10f..100f,
                                    steps = 89,
                                    colors = SliderDefaults.colors(
                                        thumbColor = WarmAmber,
                                        activeTrackColor = WarmAmber,
                                        inactiveTrackColor = Obsidian700
                                    ),
                                    modifier = Modifier.testTag("tolerance_slider")
                                )
                            }
                        } else {
                            // Meme Captions
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = uiState.topCaption,
                                    onValueChange = { viewModel.onTopCaptionChange(it) },
                                    label = { Text("Top Caption (Impact Style)") },
                                    placeholder = { Text("E.g. WHEN YOU COMPILE", color = Ink400) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("top_caption_input"),
                                    trailingIcon = {
                                        if (uiState.topCaption.isNotEmpty()) {
                                            IconButton(onClick = { viewModel.onTopCaptionChange("") }) {
                                                Icon(Icons.Default.Clear, contentDescription = "Clear top caption", tint = Ink400)
                                            }
                                        }
                                    },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = WarmCoral,
                                        unfocusedBorderColor = Obsidian700,
                                        focusedContainerColor = Obsidian800,
                                        unfocusedContainerColor = Obsidian800,
                                        focusedTextColor = Ink100,
                                        unfocusedTextColor = Ink100,
                                        focusedLabelColor = WarmCoral,
                                        unfocusedLabelColor = Ink400,
                                        cursorColor = WarmCoral
                                    )
                                )

                                OutlinedTextField(
                                    value = uiState.bottomCaption,
                                    onValueChange = { viewModel.onBottomCaptionChange(it) },
                                    label = { Text("Bottom Caption (Impact Style)") },
                                    placeholder = { Text("E.g. WITHOUT ANY ERRORS", color = Ink400) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("bottom_caption_input"),
                                    trailingIcon = {
                                        if (uiState.bottomCaption.isNotEmpty()) {
                                            IconButton(onClick = { viewModel.onBottomCaptionChange("") }) {
                                                Icon(Icons.Default.Clear, contentDescription = "Clear bottom caption", tint = Ink400)
                                            }
                                        }
                                    },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = WarmCoral,
                                        unfocusedBorderColor = Obsidian700,
                                        focusedContainerColor = Obsidian800,
                                        unfocusedContainerColor = Obsidian800,
                                        focusedTextColor = Ink100,
                                        unfocusedTextColor = Ink100,
                                        focusedLabelColor = WarmCoral,
                                        unfocusedLabelColor = Ink400,
                                        cursorColor = WarmCoral
                                    )
                                )
                            }
                        }
                    }
                }

                // RECENT HISTORY GALLERY
                if (uiState.history.isNotEmpty()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = Obsidian900),
                        border = BorderStroke(1.dp, Obsidian700)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Recent Stickers (${uiState.history.size})",
                                    style = MaterialTheme.typography.titleSmall.copy(color = Ink100)
                                )
                                Text(
                                    text = "Long-press to delete",
                                    style = MaterialTheme.typography.labelSmall.copy(color = Ink400)
                                )
                            }
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(uiState.history, key = { it.id }) { item ->
                                    val isCurrent = item.rawBitmap === uiState.rawBitmap
                                    Box(
                                        modifier = Modifier
                                            .size(76.dp)
                                            .testTag("history_item_${item.id}")
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Obsidian950)
                                            .then(
                                                if (isCurrent) {
                                                    Modifier.border(
                                                        2.dp,
                                                        Brush.linearGradient(BrandGradientColors),
                                                        RoundedCornerShape(14.dp)
                                                    )
                                                } else {
                                                    Modifier.border(
                                                        1.dp,
                                                        Obsidian700,
                                                        RoundedCornerShape(14.dp)
                                                    )
                                                }
                                            )
                                            .combinedClickable(
                                                onClick = { viewModel.selectHistoryItem(item) },
                                                onLongClick = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    itemPendingDelete = item
                                                }
                                            )
                                    ) {
                                        CheckerboardBackground(
                                            spacingPx = 14f,
                                            dotRadiusPx = 1.2f,
                                            backgroundColor = Obsidian950,
                                            dotColor = Obsidian700.copy(alpha = 0.65f)
                                        )
                                        Image(
                                            bitmap = item.processedBitmap.asImageBitmap(),
                                            contentDescription = item.prompt,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    // ERROR ALERT DIALOG
    uiState.error?.let { currentError ->
        ErrorNoticeDialog(
            error = currentError,
            onDismiss = { viewModel.dismissError() },
            onCheckApiKey = {
                viewModel.dismissError()
                showKeyDialog = true
            }
        )
    }

    // DELETE STICKER CONFIRMATION DIALOG
    itemPendingDelete?.let { pending ->
        AlertDialog(
            onDismissRequest = { itemPendingDelete = null },
            containerColor = Obsidian900,
            shape = RoundedCornerShape(22.dp),
            title = {
                Text(
                    text = "Delete Sticker?",
                    style = MaterialTheme.typography.titleMedium.copy(color = Ink100)
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(84.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Obsidian950)
                            .border(1.dp, Obsidian700, RoundedCornerShape(16.dp))
                    ) {
                        CheckerboardBackground(
                            spacingPx = 14f,
                            dotRadiusPx = 1.2f,
                            backgroundColor = Obsidian950,
                            dotColor = Obsidian700.copy(alpha = 0.65f)
                        )
                        Image(
                            bitmap = pending.processedBitmap.asImageBitmap(),
                            contentDescription = pending.prompt,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(6.dp)
                        )
                    }
                    Text(
                        text = "Remove this sticker from Recent Stickers?",
                        style = MaterialTheme.typography.bodyMedium.copy(color = Ink300)
                    )
                    if (pending.prompt.isNotBlank()) {
                        Text(
                            text = pending.prompt,
                            style = MaterialTheme.typography.labelSmall.copy(color = Ink400),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteHistoryItem(pending)
                        itemPendingDelete = null
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("confirm_delete_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RoseError,
                        contentColor = Obsidian950
                    )
                ) {
                    Text("Delete", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { itemPendingDelete = null }) {
                    Text("Cancel", color = Ink400)
                }
            }
        )
    }

    // API KEY CONFIGURATION DIALOG
    if (showKeyDialog) {
        ApiKeyDialog(
            currentKey = uiState.apiKey,
            hasBuildConfigKey = uiState.hasBuildConfigKey,
            onDismiss = { showKeyDialog = false },
            onSaveKey = {
                viewModel.onApiKeyChange(it)
                showKeyDialog = false
            }
        )
    }

    // SETTINGS DIALOG
    if (showSettingsDialog) {
        SettingsDialog(
            autoSaveToPhotos = uiState.autoSaveToPhotos,
            onAutoSaveChange = { viewModel.onAutoSaveToPhotosChange(it) },
            onDismiss = { showSettingsDialog = false }
        )
    }
}

@Composable
private fun SegmentedPillTab(
    selected: Boolean,
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) Obsidian900 else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, WarmCoral.copy(alpha = 0.45f)) else null
    ) {
        Row(
            modifier = Modifier.padding(vertical = 9.dp, horizontal = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) WarmCoral else Ink400,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelLarge.copy(
                    color = if (selected) Ink100 else Ink400,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                )
            )
        }
    }
}

@Composable
fun StageStatusBadge(
    stage: GenerationStage,
    message: String,
    isBusy: Boolean = false,
    onCancel: () -> Unit = {}
) {
    val accentColor = when (stage) {
        GenerationStage.STAGE_1_PRO_IMAGE -> WarmAmber
        GenerationStage.STAGE_2_NANO_BANANA -> WarmCoral
        GenerationStage.STAGE_3_IMAGEN -> NeonMint
        GenerationStage.KEYING_PROCESSING -> WarmAmber
        GenerationStage.COMPLETED -> NeonMint
        GenerationStage.FAILED -> RoseError
        else -> Ink400
    }

    val textColor = when (stage) {
        GenerationStage.COMPLETED -> NeonMint
        GenerationStage.FAILED -> RoseError
        else -> Ink100
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = accentColor.copy(alpha = 0.14f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (stage != GenerationStage.COMPLETED && stage != GenerationStage.FAILED && stage != GenerationStage.IDLE) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        strokeWidth = 2.dp,
                        color = accentColor
                    )
                }
                Text(
                    text = message.ifBlank { stage.label },
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = textColor,
                        fontWeight = FontWeight.SemiBold
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isBusy && stage != GenerationStage.COMPLETED && stage != GenerationStage.FAILED && stage != GenerationStage.IDLE) {
                Surface(
                    onClick = onCancel,
                    modifier = Modifier.testTag("stop_generation_button"),
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFDC2626)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = "Stop generation",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Stop",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StickerCanvasCard(
    rawBitmap: Bitmap?,
    processedBitmap: Bitmap?,
    showRaw: Boolean,
    isBusy: Boolean,
    showManualSaveButton: Boolean = false,
    onToggleRaw: () -> Unit,
    onSaveToPhotos: () -> Unit = {}
) {
    val infiniteTransition = rememberInfiniteTransition(label = "canvas_glow")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.28f,
        targetValue = 0.78f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    val borderBrush = if (isBusy) {
        Brush.linearGradient(
            listOf(
                WarmCoral.copy(alpha = pulseAlpha),
                WarmAmber.copy(alpha = pulseAlpha)
            )
        )
    } else {
        SolidColor(Obsidian700)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Obsidian900),
        border = BorderStroke(if (isBusy) 1.5.dp else 1.dp, borderBrush)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (!showRaw) {
                // Minimal dark dot-grid + subtle warm ambient glow behind the sticker
                CheckerboardBackground(
                    modifier = Modifier.fillMaxSize(),
                    spacingPx = 22f,
                    dotRadiusPx = 1.6f,
                    backgroundColor = Obsidian950,
                    dotColor = Obsidian700.copy(alpha = 0.75f)
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    WarmCoral.copy(alpha = 0.11f),
                                    WarmAmber.copy(alpha = 0.04f),
                                    Color.Transparent
                                )
                            )
                        )
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Obsidian950)
                )
            }

            // Animated sticker preview vs. custom diffusion-bit generation animation
            val activeBitmap = if (showRaw) rawBitmap else processedBitmap
            AnimatedContent(
                targetState = Pair(isBusy, activeBitmap),
                transitionSpec = {
                    (fadeIn(tween(260)) + scaleIn(initialScale = 0.94f, animationSpec = tween(260)))
                        .togetherWith(fadeOut(tween(180)))
                },
                label = "sticker_preview"
            ) { (busy, bitmapToDraw) ->
                if (busy) {
                    StickerGenerationAnimation(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp)
                    )
                } else if (bitmapToDraw != null) {
                    Image(
                        bitmap = bitmapToDraw.asImageBitmap(),
                        contentDescription = "Active Sticker Canvas",
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp)
                    )
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = Obsidian600,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "No Sticker Generated",
                            style = MaterialTheme.typography.bodyMedium.copy(color = Ink400)
                        )
                    }
                }
            }

            // Top-left Cutout / Raw Toggle Pill
            if (rawBitmap != null && !isBusy) {
                Surface(
                    onClick = onToggleRaw,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp),
                    shape = CircleShape,
                    color = Obsidian900.copy(alpha = 0.85f),
                    border = BorderStroke(
                        1.dp,
                        if (showRaw) WarmAmber.copy(alpha = 0.6f) else Obsidian700
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = if (showRaw) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                            contentDescription = "Toggle view",
                            tint = if (showRaw) WarmAmber else Ink300,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (showRaw) "Raw AI" else "Cutout",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (showRaw) WarmAmber else Ink300,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
            }

            // Top-right Manual Save Pill (shown when auto-save to Google Photos is off)
            if (showManualSaveButton && !isBusy) {
                Surface(
                    onClick = onSaveToPhotos,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                        .testTag("save_to_photos_button"),
                    shape = CircleShape,
                    color = WarmAmber.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, WarmAmber.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SaveAlt,
                            contentDescription = "Save to Google Photos folder",
                            tint = WarmAmber,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Save",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = WarmAmber,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ExportActionButtonsRow(
    hasBitmap: Boolean,
    isBusy: Boolean,
    onCopyToClipboard: () -> Unit,
    onSharePng: () -> Unit,
    onShareWebp: () -> Unit
) {
    val actionEnabled = hasBitmap && !isBusy
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Prominent COPY TO CLIPBOARD Button
        Button(
            onClick = onCopyToClipboard,
            enabled = actionEnabled,
            modifier = Modifier
                .weight(1.05f)
                .height(48.dp)
                .testTag("copy_button"),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = WarmCoral,
                contentColor = Obsidian950,
                disabledContainerColor = Obsidian800,
                disabledContentColor = Ink600
            )
        ) {
            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Copy", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        }

        // SHARE PNG Button
        OutlinedButton(
            onClick = onSharePng,
            enabled = actionEnabled,
            modifier = Modifier
                .weight(0.95f)
                .height(48.dp)
                .testTag("share_png_button"),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = Obsidian800,
                contentColor = Ink100,
                disabledContainerColor = Obsidian800.copy(alpha = 0.5f),
                disabledContentColor = Ink600
            ),
            border = BorderStroke(1.dp, if (actionEnabled) Obsidian700 else Obsidian800)
        ) {
            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(5.dp))
            Text("PNG", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
        }

        // SHARE WEBP Button
        OutlinedButton(
            onClick = onShareWebp,
            enabled = actionEnabled,
            modifier = Modifier
                .weight(1.15f)
                .height(48.dp)
                .testTag("share_webp_button"),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = if (actionEnabled) NeonMint.copy(alpha = 0.12f) else Obsidian800.copy(alpha = 0.5f),
                contentColor = NeonMint,
                disabledContainerColor = Obsidian800.copy(alpha = 0.5f),
                disabledContentColor = Ink600
            ),
            border = BorderStroke(1.dp, if (actionEnabled) NeonMint.copy(alpha = 0.48f) else Obsidian800)
        ) {
            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(5.dp))
            Text("webp", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
fun ApiKeyDialog(
    currentKey: String,
    hasBuildConfigKey: Boolean = false,
    onDismiss: () -> Unit,
    onSaveKey: (String) -> Unit
) {
    var keyInput by remember(currentKey) { mutableStateOf(currentKey) }
    var showKeyText by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Obsidian900,
        shape = RoundedCornerShape(22.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Key, contentDescription = null, tint = WarmCoral)
                Text("API Key Configuration", color = Ink100, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Configure your GEMINI_API_KEY for Nano Banana Pro, Nano Banana 2.1, and Gemini 4 Hydrogen (prompt enhancement). Keys placed in .env are automatically injected at compile time.",
                    style = MaterialTheme.typography.bodySmall.copy(color = Ink300)
                )

                if (hasBuildConfigKey) {
                    Text(
                        text = "✓ Loaded build-time key from .env (leave empty and save to revert to .env key).",
                        style = MaterialTheme.typography.labelSmall.copy(color = NeonMint)
                    )
                }

                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it },
                    label = { Text("GEMINI_API_KEY") },
                    placeholder = { Text("AIzaSy... or AQ....", color = Ink400) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    visualTransformation = if (showKeyText) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { showKeyText = !showKeyText }) {
                                Icon(
                                    imageVector = if (showKeyText) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showKeyText) "Hide API key" else "Show API key",
                                    tint = Ink400
                                )
                            }
                            if (keyInput.isNotEmpty()) {
                                IconButton(onClick = { keyInput = "" }) {
                                    Icon(
                                        imageVector = Icons.Default.Clear,
                                        contentDescription = "Clear API key",
                                        tint = Ink400
                                    )
                                }
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("api_key_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = WarmCoral,
                        unfocusedBorderColor = Obsidian700,
                        focusedContainerColor = Obsidian800,
                        unfocusedContainerColor = Obsidian800,
                        focusedTextColor = Ink100,
                        unfocusedTextColor = Ink100,
                        focusedLabelColor = WarmCoral,
                        unfocusedLabelColor = Ink400,
                        cursorColor = WarmCoral
                    )
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSaveKey(keyInput) },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = WarmCoral,
                    contentColor = Obsidian950
                )
            ) {
                Text("Save Key", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Ink400)
            }
        }
    )
}

@Composable
fun SettingsDialog(
    autoSaveToPhotos: Boolean,
    onAutoSaveChange: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Obsidian900,
        shape = RoundedCornerShape(22.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Settings, contentDescription = null, tint = WarmCoral)
                Text("Settings", color = Ink100, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    onClick = { onAutoSaveChange(!autoSaveToPhotos) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("autosave_checkbox_row"),
                    shape = RoundedCornerShape(14.dp),
                    color = Obsidian800,
                    border = BorderStroke(1.dp, Obsidian700)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Checkbox(
                            checked = autoSaveToPhotos,
                            onCheckedChange = onAutoSaveChange,
                            modifier = Modifier.testTag("autosave_checkbox"),
                            colors = CheckboxDefaults.colors(
                                checkedColor = WarmCoral,
                                checkmarkColor = Obsidian950,
                                uncheckedColor = Ink400
                            )
                        )
                        Column(
                            modifier = Modifier.padding(top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Auto-save to Google Photos",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = Ink100,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            Text(
                                text = "Automatically save each generated sticker to Pictures/AI Sticker Studio. Turn off to show a manual Save button instead.",
                                style = MaterialTheme.typography.bodySmall.copy(color = Ink400)
                            )
                        }
                    }
                }

                Text(
                    text = "Tip: Turn on Back up for the 'AI Sticker Studio' device folder in Google Photos to sync stickers to your cloud. Deleting from Recent Stickers does not remove files from Google Photos.",
                    style = MaterialTheme.typography.labelSmall.copy(color = Ink400)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = WarmCoral,
                    contentColor = Obsidian950
                )
            ) {
                Text("Done", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
fun ErrorNoticeDialog(
    error: StickerError,
    onDismiss: () -> Unit,
    onCheckApiKey: () -> Unit
) {
    var showDetails by remember(error) { mutableStateOf(false) }
    var copiedDetails by remember(error) { mutableStateOf(false) }
    val clipboardManager = LocalClipboardManager.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Obsidian900,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text(
                text = error.title,
                style = MaterialTheme.typography.titleMedium.copy(color = RoseError)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = error.message,
                    style = MaterialTheme.typography.bodyMedium.copy(color = Ink300)
                )

                val details = error.technicalDetails
                if (!details.isNullOrBlank()) {
                    Surface(
                        onClick = { showDetails = !showDetails },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("error_details_toggle"),
                        shape = RoundedCornerShape(10.dp),
                        color = Obsidian800,
                        border = BorderStroke(1.dp, Obsidian700)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Developer details",
                                style = MaterialTheme.typography.labelMedium.copy(color = Ink400)
                            )
                            Icon(
                                imageVector = if (showDetails) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = if (showDetails) "Hide developer details" else "Show developer details",
                                tint = Ink400,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    AnimatedVisibility(visible = showDetails) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 180.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Obsidian950)
                                .border(1.dp, Obsidian700, RoundedCornerShape(12.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Raw response",
                                    style = MaterialTheme.typography.labelSmall.copy(color = Ink600)
                                )
                                Surface(
                                    onClick = {
                                        clipboardManager.setText(AnnotatedString(details))
                                        copiedDetails = true
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    color = Obsidian800
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ContentCopy,
                                            contentDescription = "Copy developer details",
                                            tint = if (copiedDetails) NeonMint else Ink400,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = if (copiedDetails) "Copied" else "Copy",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = if (copiedDetails) NeonMint else Ink400
                                            )
                                        )
                                    }
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                            ) {
                                Text(
                                    text = details,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = Ink400,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        lineHeight = 16.sp
                                    )
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = WarmCoral,
                    contentColor = Obsidian950
                )
            ) {
                Text("OK", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = if (error.showApiKeyAction) {
            {
                TextButton(onClick = onCheckApiKey) {
                    Text("Check API Key", color = WarmAmber)
                }
            }
        } else {
            null
        }
    )
}
