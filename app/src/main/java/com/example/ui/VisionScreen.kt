package com.example.ui

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.util.rememberVoiceSpeaker

@Composable
fun VisionScreen(
    uiState: NibrasUiState,
    onSelectStudioTab: (VisionStudioTab) -> Unit,
    onSelectImage: (android.net.Uri) -> Unit,
    onSelectMode: (VisionMode) -> Unit,
    onCustomQuestionChange: (String) -> Unit,
    onAnalyze: () -> Unit,
    onSaveToCloud: () -> Unit,
    onUpdateImageGenPrompt: (String) -> Unit,
    onSelectImageGenStyle: (String) -> Unit,
    onAttachImageGenRef: (android.net.Uri) -> Unit,
    onClearImageGenRef: () -> Unit,
    onEditGeneratedImage: (Bitmap) -> Unit,
    onGenerateImage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.vision_header_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(R.string.vision_header_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = uiState.visionStudioTab == VisionStudioTab.ANALYZE,
                onClick = { onSelectStudioTab(VisionStudioTab.ANALYZE) },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                icon = { Icon(Icons.Rounded.ImageSearch, contentDescription = null) },
                modifier = Modifier.testTag("vision_tab_analyze")
            ) {
                Text(stringResource(R.string.vision_tab_analyze))
            }
            SegmentedButton(
                selected = uiState.visionStudioTab == VisionStudioTab.GENERATE,
                onClick = { onSelectStudioTab(VisionStudioTab.GENERATE) },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                icon = { Icon(Icons.Rounded.Brush, contentDescription = null) },
                modifier = Modifier.testTag("vision_tab_generate")
            ) {
                Text(stringResource(R.string.vision_tab_generate))
            }
        }

        when (uiState.visionStudioTab) {
            VisionStudioTab.ANALYZE -> VisionAnalyzeContent(
                uiState = uiState,
                onSelectImage = onSelectImage,
                onSelectMode = onSelectMode,
                onCustomQuestionChange = onCustomQuestionChange,
                onAnalyze = onAnalyze,
                onSaveToCloud = onSaveToCloud
            )
            VisionStudioTab.GENERATE -> ImageGenStudioContent(
                uiState = uiState,
                onPromptChange = onUpdateImageGenPrompt,
                onStyleChange = onSelectImageGenStyle,
                onAttachRef = onAttachImageGenRef,
                onClearRef = onClearImageGenRef,
                onEditGenerated = onEditGeneratedImage,
                onGenerate = onGenerateImage
            )
        }
    }
}

@Composable
private fun VisionAnalyzeContent(
    uiState: NibrasUiState,
    onSelectImage: (android.net.Uri) -> Unit,
    onSelectMode: (VisionMode) -> Unit,
    onCustomQuestionChange: (String) -> Unit,
    onAnalyze: () -> Unit,
    onSaveToCloud: () -> Unit,
) {
    val context = LocalContext.current
    val voiceSpeaker = rememberVoiceSpeaker(context)
    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onSelectImage(uri)
    }

    val launchPicker = {
        pickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    val isLoading = uiState.visionResultState is VisionResultState.Loading ||
        uiState.visionResultState is VisionResultState.Streaming

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = launchPicker)
            .testTag("pick_vision_image_card"),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    ) {
        val bitmap = uiState.visionImage
        if (bitmap == null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 32.dp, horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ImageSearch,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.vision_empty_prompt),
                    style = MaterialTheme.typography.titleSmall,
                    textAlign = TextAlign.Center
                )
                OutlinedButton(
                    onClick = launchPicker,
                    modifier = Modifier.testTag("pick_vision_image_button")
                ) {
                    Icon(imageVector = Icons.Rounded.PhotoLibrary, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.vision_pick_image))
                }
            }
        } else {
            val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
            Column(modifier = Modifier.fillMaxWidth()) {
                Image(
                    bitmap = imageBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(
                        onClick = launchPicker,
                        modifier = Modifier.testTag("change_vision_image_button")
                    ) {
                        Icon(imageVector = Icons.Rounded.PhotoLibrary, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.vision_change_image))
                    }
                }
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        VisionMode.entries.forEach { mode ->
            FilterChip(
                selected = uiState.visionMode == mode,
                onClick = { onSelectMode(mode) },
                label = { Text(mode.label) },
                modifier = Modifier.testTag("vision_mode_${mode.name.lowercase()}")
            )
        }
    }

    OutlinedTextField(
        value = uiState.visionCustomQuestion,
        onValueChange = onCustomQuestionChange,
        placeholder = { Text(stringResource(R.string.vision_custom_hint)) },
        maxLines = 3,
        shape = RoundedCornerShape(18.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vision_question_field")
    )

    Button(
        onClick = onAnalyze,
        enabled = !isLoading && uiState.visionImage != null,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .testTag("analyze_vision_button")
    ) {
        Icon(imageVector = Icons.Rounded.AutoAwesome, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.vision_analyze_button),
            style = MaterialTheme.typography.labelLarge
        )
    }

    when (val result = uiState.visionResultState) {
        is VisionResultState.Idle -> Unit
        is VisionResultState.Loading -> {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Box(modifier = Modifier.padding(18.dp)) {
                    ThinkingPulseIndicator()
                }
            }
        }
        is VisionResultState.Streaming -> {
            VisionResultCard(
                text = result.text,
                isStreaming = true,
                isSaved = false,
                isSpeaking = false,
                onToggleSpeak = {},
                onSaveToCloud = {}
            )
        }
        is VisionResultState.Success -> {
            VisionResultCard(
                text = result.text,
                isStreaming = false,
                isSaved = uiState.isVisionResultSaved,
                isSpeaking = voiceSpeaker.activeUtteranceId == "vision_res",
                onToggleSpeak = { voiceSpeaker.toggleSpeak("vision_res", result.text) },
                onSaveToCloud = onSaveToCloud
            )
        }
        is VisionResultState.Error -> {
            ErrorBannerCard(
                message = result.message,
                onRetry = onAnalyze,
                testTag = "vision_retry_button"
            )
        }
    }
}

@Composable
private fun ImageGenStudioContent(
    uiState: NibrasUiState,
    onPromptChange: (String) -> Unit,
    onStyleChange: (String) -> Unit,
    onAttachRef: (android.net.Uri) -> Unit,
    onClearRef: () -> Unit,
    onEditGenerated: (Bitmap) -> Unit,
    onGenerate: () -> Unit,
) {
    val refPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onAttachRef(uri)
    }

    val isLoading = uiState.imageGenState is ImageGenUiState.Loading
    val styles = listOf("واقعي سينمائي", "فن رقمي 3D", "أنمي", "شعار بسيط", "لوحة زيتية", "معماري حديث")

    if (uiState.imageGenReferenceBitmap == null) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            styles.forEach { style ->
                FilterChip(
                    selected = uiState.imageGenStyle == style,
                    onClick = { onStyleChange(style) },
                    label = { Text(style) },
                    modifier = Modifier.testTag("img_style_$style")
                )
            }
        }
    }

    OutlinedButton(
        onClick = {
            refPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("attach_ref_image_button")
    ) {
        Icon(imageVector = Icons.Rounded.PhotoLibrary, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(stringResource(R.string.image_gen_optional_ref))
    }

    val refBitmap = uiState.imageGenReferenceBitmap
    if (refBitmap != null) {
        val imageBitmap = remember(refBitmap) { refBitmap.asImageBitmap() }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .clip(RoundedCornerShape(18.dp))
        ) {
            Image(
                bitmap = imageBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            IconButton(
                onClick = onClearRef,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.error)
                    .testTag("clear_ref_image_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.remove_image),
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }

    OutlinedTextField(
        value = uiState.imageGenPrompt,
        onValueChange = onPromptChange,
        placeholder = { Text(stringResource(R.string.image_gen_prompt_hint)) },
        minLines = 3,
        maxLines = 5,
        shape = RoundedCornerShape(18.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("image_gen_prompt_field")
    )

    Button(
        onClick = onGenerate,
        enabled = !isLoading && uiState.imageGenPrompt.isNotBlank(),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .testTag("generate_image_button")
    ) {
        Icon(imageVector = Icons.Rounded.Brush, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.image_gen_button),
            style = MaterialTheme.typography.labelLarge
        )
    }

    when (val genState = uiState.imageGenState) {
        is ImageGenUiState.Idle -> Unit
        is ImageGenUiState.Loading -> {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator()
                    Text(
                        text = stringResource(R.string.image_gen_loading),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        is ImageGenUiState.Success -> {
            val resultBitmap = remember(genState.bitmap) { genState.bitmap.asImageBitmap() }
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Image(
                        bitmap = resultBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                    )
                    OutlinedButton(
                        onClick = { onEditGenerated(genState.bitmap) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_generated_image_button")
                    ) {
                        Icon(imageVector = Icons.Rounded.Brush, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.image_gen_edit_this))
                    }
                }
            }
        }
        is ImageGenUiState.Error -> {
            ErrorBannerCard(
                message = genState.message,
                onRetry = onGenerate,
                testTag = "image_gen_retry_button"
            )
        }
    }
}

@Composable
private fun VisionResultCard(
    text: String,
    isStreaming: Boolean,
    isSaved: Boolean,
    isSpeaking: Boolean,
    onToggleSpeak: () -> Unit,
    onSaveToCloud: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.3f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.tool_result_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.Bold
                )
                if (!isStreaming) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SpeakIconButton(
                            isSpeaking = isSpeaking,
                            onClick = onToggleSpeak,
                            testTag = "speak_vision_result"
                        )
                        IconButton(
                            onClick = onSaveToCloud,
                            enabled = !isSaved,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("save_vision_result_button")
                        ) {
                            Icon(
                                imageVector = if (isSaved) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkAdd,
                                contentDescription = stringResource(R.string.save_to_cloud),
                                tint = if (isSaved) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary
                            )
                        }
                        CopyIconButton(textToCopy = text, testTag = "copy_vision_result")
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            FormattedAiText(text = text)
            if (isStreaming) {
                Spacer(modifier = Modifier.height(8.dp))
                ThinkingPulseIndicator()
            }
        }
    }
}
