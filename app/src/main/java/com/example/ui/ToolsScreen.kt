package com.example.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.StructuredSummary
import com.example.util.rememberVoiceSpeaker

@Composable
fun ToolsScreen(
    uiState: NibrasUiState,
    onSelectCategory: (ToolCategory) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectTool: (AiTool?) -> Unit,
    onToolInputChange: (String) -> Unit,
    onLanguageChange: (String) -> Unit,
    onToneChange: (String) -> Unit,
    onRunTool: () -> Unit,
    onSaveToCloud: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val selected = uiState.selectedTool
    if (selected == null) {
        ToolsDashboard(
            selectedCategory = uiState.selectedCategory,
            searchQuery = uiState.toolSearchQuery,
            onSelectCategory = onSelectCategory,
            onSearchQueryChange = onSearchQueryChange,
            onSelectTool = { onSelectTool(it) },
            modifier = modifier
        )
    } else {
        BackHandler { onSelectTool(null) }
        ToolWorkspace(
            tool = selected,
            uiState = uiState,
            onBack = { onSelectTool(null) },
            onInputChange = onToolInputChange,
            onLanguageChange = onLanguageChange,
            onToneChange = onToneChange,
            onRun = onRunTool,
            onSaveToCloud = onSaveToCloud,
            modifier = modifier
        )
    }
}

@Composable
private fun ToolsDashboard(
    selectedCategory: ToolCategory,
    searchQuery: String,
    onSelectCategory: (ToolCategory) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectTool: (AiTool) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val trimmedQuery = searchQuery.trim()
    val filteredTools = AiTool.entries.filter { tool ->
        val matchesCategory = selectedCategory == ToolCategory.ALL || tool.category == selectedCategory
        val title = context.getString(tool.titleRes)
        val desc = context.getString(tool.descRes)
        val matchesQuery = trimmedQuery.isEmpty() ||
            title.contains(trimmedQuery, ignoreCase = true) ||
            desc.contains(trimmedQuery, ignoreCase = true)
        matchesCategory && matchesQuery
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(126.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_hero_banner),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.82f),
                                    Color.Black.copy(alpha = 0.35f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = stringResource(R.string.tools_header_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.tools_header_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = { Text(stringResource(R.string.tools_search_hint)) },
            leadingIcon = {
                Icon(imageVector = Icons.Rounded.Search, contentDescription = null)
            },
            singleLine = true,
            shape = RoundedCornerShape(20.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("tools_search_field")
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ToolCategory.entries.forEach { category ->
                FilterChip(
                    selected = selectedCategory == category,
                    onClick = { onSelectCategory(category) },
                    label = { Text(stringResource(category.titleRes)) },
                    modifier = Modifier.testTag("category_chip_${category.name.lowercase()}")
                )
            }
        }

        filteredTools.forEach { tool ->
            ToolDashboardCard(
                tool = tool,
                accentColor = categoryColor(tool.category),
                onClick = { onSelectTool(tool) }
            )
        }
    }
}

@Composable
private fun ToolDashboardCard(
    tool: AiTool,
    accentColor: Color,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .testTag("tool_card_${tool.name.lowercase()}"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = tool.icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(25.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(tool.titleRes),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = stringResource(tool.descRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.Rounded.AutoFixHigh,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun ToolWorkspace(
    tool: AiTool,
    uiState: NibrasUiState,
    onBack: () -> Unit,
    onInputChange: (String) -> Unit,
    onLanguageChange: (String) -> Unit,
    onToneChange: (String) -> Unit,
    onRun: () -> Unit,
    onSaveToCloud: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val voiceSpeaker = rememberVoiceSpeaker(context)

    val isLoading = uiState.toolResultState is ToolResultState.Loading ||
        uiState.toolResultState is ToolResultState.Streaming

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .testTag("tool_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = null
                )
            }
            Column {
                Text(
                    text = stringResource(tool.titleRes),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(tool.descRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (tool == AiTool.TRANSLATE || tool == AiTool.LANGUAGE_TUTOR) {
            val languages = listOf(
                "الإنجليزية", "العربية", "الفرنسية", "الإسبانية",
                "الألمانية", "التركية", "الإيطالية", "اليابانية", "الصينية"
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                languages.forEach { lang ->
                    FilterChip(
                        selected = uiState.targetLanguage == lang,
                        onClick = { onLanguageChange(lang) },
                        label = { Text(lang) },
                        modifier = Modifier.testTag("lang_chip_$lang")
                    )
                }
            }
        }

        if (tool.category == ToolCategory.WRITING && tool != AiTool.SUMMARIZE || tool == AiTool.TRANSLATE) {
            val tones = listOf("احترافي", "إبداعي", "مبسّط", "أكاديمي", "تسويقي")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tones.forEach { tone ->
                    FilterChip(
                        selected = uiState.writingTone == tone,
                        onClick = { onToneChange(tone) },
                        label = { Text(tone) },
                        modifier = Modifier.testTag("tone_chip_$tone")
                    )
                }
            }
        }

        OutlinedTextField(
            value = uiState.toolInput,
            onValueChange = onInputChange,
            placeholder = { Text(stringResource(R.string.tool_input_hint)) },
            minLines = 4,
            maxLines = 8,
            shape = RoundedCornerShape(20.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("tool_input_field")
        )

        Button(
            onClick = onRun,
            enabled = !isLoading && uiState.toolInput.isNotBlank(),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("run_tool_button")
        ) {
            Icon(imageVector = Icons.Rounded.PlayArrow, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.tool_run_action),
                style = MaterialTheme.typography.labelLarge
            )
        }

        when (val result = uiState.toolResultState) {
            is ToolResultState.Idle -> Unit
            is ToolResultState.Loading -> {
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
            is ToolResultState.Streaming -> {
                ToolTextResultCard(
                    text = result.text,
                    isStreaming = true,
                    isSaved = false,
                    isSpeaking = false,
                    onToggleSpeak = {},
                    onSaveToCloud = {}
                )
            }
            is ToolResultState.TextSuccess -> {
                ToolTextResultCard(
                    text = result.text,
                    isStreaming = false,
                    isSaved = uiState.isToolResultSaved,
                    isSpeaking = voiceSpeaker.activeUtteranceId == "tool_res",
                    onToggleSpeak = { voiceSpeaker.toggleSpeak("tool_res", result.text) },
                    onSaveToCloud = onSaveToCloud
                )
            }
            is ToolResultState.SummarySuccess -> {
                StructuredSummaryCard(
                    summary = result.summary,
                    isSaved = uiState.isToolResultSaved,
                    isSpeaking = voiceSpeaker.activeUtteranceId == "summary_res",
                    onToggleSpeak = {
                        voiceSpeaker.toggleSpeak("summary_res", "${result.summary.title}. ${result.summary.summary}")
                    },
                    onSaveToCloud = onSaveToCloud
                )
            }
            is ToolResultState.Error -> {
                ErrorBannerCard(
                    message = result.message,
                    onRetry = onRun,
                    testTag = "tool_retry_button"
                )
            }
        }
    }
}

@Composable
private fun ToolTextResultCard(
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
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f))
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
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                if (!isStreaming) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SpeakIconButton(
                            isSpeaking = isSpeaking,
                            onClick = onToggleSpeak,
                            testTag = "speak_tool_result"
                        )
                        IconButton(
                            onClick = onSaveToCloud,
                            enabled = !isSaved,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("save_tool_result_button")
                        ) {
                            Icon(
                                imageVector = if (isSaved) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkAdd,
                                contentDescription = stringResource(R.string.save_to_cloud),
                                tint = if (isSaved) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                            )
                        }
                        CopyIconButton(textToCopy = text, testTag = "copy_tool_result")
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

@Composable
private fun StructuredSummaryCard(
    summary: StructuredSummary,
    isSaved: Boolean,
    isSpeaking: Boolean,
    onToggleSpeak: () -> Unit,
    onSaveToCloud: () -> Unit,
) {
    val shareableText = buildString {
        appendLine(summary.title)
        appendLine()
        appendLine(summary.summary)
        if (summary.keyPoints.isNotEmpty()) {
            appendLine()
            summary.keyPoints.forEach { appendLine("• $it") }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = summary.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SpeakIconButton(
                        isSpeaking = isSpeaking,
                        onClick = onToggleSpeak,
                        testTag = "speak_summary_result"
                    )
                    IconButton(
                        onClick = onSaveToCloud,
                        enabled = !isSaved,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("save_summary_result_button")
                    ) {
                        Icon(
                            imageVector = if (isSaved) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkAdd,
                            contentDescription = stringResource(R.string.save_to_cloud),
                            tint = if (isSaved) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                        )
                    }
                    CopyIconButton(textToCopy = shareableText, testTag = "copy_summary_result")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = summary.tone,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Text(
                        text = "${stringResource(R.string.summary_time_saved)}: ${summary.readingTimeSaved}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = summary.summary,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (summary.keyPoints.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.summary_key_points),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.Bold
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    summary.keyPoints.forEach { point ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier
                                    .padding(top = 3.dp)
                                    .size(18.dp)
                            )
                            Text(
                                text = point,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun categoryColor(category: ToolCategory): Color = when (category) {
    ToolCategory.ALL, ToolCategory.WRITING -> MaterialTheme.colorScheme.primary
    ToolCategory.LANGUAGES, ToolCategory.STUDY -> MaterialTheme.colorScheme.secondary
    ToolCategory.CODING, ToolCategory.BUSINESS -> MaterialTheme.colorScheme.tertiary
}
