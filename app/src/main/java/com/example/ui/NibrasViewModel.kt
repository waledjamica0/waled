package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.ai.NibrasAiRepository
import com.example.ai.StructuredSummary
import com.example.data.Conversation
import com.example.data.FirestoreRepository
import com.example.data.SavedNote
import com.example.util.ImageUtils
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.content
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

enum class AppTab {
    CHAT,
    TOOLS,
    VISION,
    SAVED
}

enum class VisionStudioTab {
    ANALYZE,
    GENERATE
}

enum class VisionMode(val label: String, val instruction: String) {
    DESCRIBE(
        "وصف شامل",
        "قدّم وصفاً دقيقاً ومنظماً لهذه الصورة باللغة العربية، مع ذكر العناصر الأساسية والألوان والأجواء العامة."
    ),
    OCR(
        "استخراج النص",
        "استخرج جميع النصوص الظاهرة في هذه الصورة بدقة تامة كما هي، ثم قدّم ترجمة أو توضيحاً موجزاً إذا لزم الأمر."
    ),
    OBJECTS(
        "تحديد التفاصيل",
        "عدّد أبرز الأشياء والعناصر والتفاصيل المهمة في هذه الصورة في نقاط واضحة."
    ),
    CUSTOM(
        "سؤال مخصص",
        ""
    )
}

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val image: Bitmap? = null,
    val isStreaming: Boolean = false,
)

sealed interface ChatUiState {
    data object Idle : ChatUiState
    data object Loading : ChatUiState
    data object Streaming : ChatUiState
    data class Error(val message: String) : ChatUiState
}

sealed interface ToolResultState {
    data object Idle : ToolResultState
    data object Loading : ToolResultState
    data class Streaming(val text: String) : ToolResultState
    data class TextSuccess(val text: String) : ToolResultState
    data class SummarySuccess(val summary: StructuredSummary) : ToolResultState
    data class Error(val message: String) : ToolResultState
}

sealed interface VisionResultState {
    data object Idle : VisionResultState
    data object Loading : VisionResultState
    data class Streaming(val text: String) : VisionResultState
    data class Success(val text: String) : VisionResultState
    data class Error(val message: String) : VisionResultState
}

sealed interface ImageGenUiState {
    data object Idle : ImageGenUiState
    data object Loading : ImageGenUiState
    data class Success(val bitmap: Bitmap) : ImageGenUiState
    data class Error(val message: String) : ImageGenUiState
}

sealed interface CloudDataState<out T> {
    data object Loading : CloudDataState<Nothing>
    data class Success<T>(val data: T) : CloudDataState<T>
    data class Error(val message: String) : CloudDataState<Nothing>
}

data class NibrasUiState(
    val activeTab: AppTab = AppTab.CHAT,
    val isDarkTheme: Boolean = true,
    // Chat
    val activeConversationId: String? = null,
    val chatInput: String = "",
    val chatPendingImage: Bitmap? = null,
    val messages: List<ChatMessage> = emptyList(),
    val chatStatus: ChatUiState = ChatUiState.Idle,
    // Tools Studio
    val selectedCategory: ToolCategory = ToolCategory.ALL,
    val toolSearchQuery: String = "",
    val selectedTool: AiTool? = null,
    val toolInput: String = "",
    val targetLanguage: String = "الإنجليزية",
    val writingTone: String = "احترافي",
    val toolResultState: ToolResultState = ToolResultState.Idle,
    val isToolResultSaved: Boolean = false,
    // Vision & Image Gen Studio
    val visionStudioTab: VisionStudioTab = VisionStudioTab.ANALYZE,
    val visionImage: Bitmap? = null,
    val visionMode: VisionMode = VisionMode.DESCRIBE,
    val visionCustomQuestion: String = "",
    val visionResultState: VisionResultState = VisionResultState.Idle,
    val isVisionResultSaved: Boolean = false,
    val imageGenPrompt: String = "",
    val imageGenStyle: String = "واقعي سينمائي",
    val imageGenReferenceBitmap: Bitmap? = null,
    val imageGenState: ImageGenUiState = ImageGenUiState.Idle,
    // Cloud feedback
    val cloudMessage: String? = null,
)

class NibrasViewModel(
    private val appContext: Context,
    private val aiRepository: NibrasAiRepository,
    private val firestoreRepository: FirestoreRepository,
    private val currentUserId: String,
    private val userDisplayName: String,
    private val userEmail: String?,
    private val userPhotoUrl: String?,
) : ViewModel() {

    private val conversationHistory = mutableListOf<Content>()

    private val _uiState = MutableStateFlow(NibrasUiState())
    val uiState: StateFlow<NibrasUiState> = _uiState.asStateFlow()

    val conversationsState: StateFlow<CloudDataState<List<Conversation>>> =
        firestoreRepository.observeConversations(currentUserId)
            .map<List<Conversation>, CloudDataState<List<Conversation>>> { CloudDataState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing conversations", root)
                emit(CloudDataState.Error(root.localizedMessage ?: appContext.getString(R.string.error_cloud_load)))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = CloudDataState.Loading
            )

    val savedNotesState: StateFlow<CloudDataState<List<SavedNote>>> =
        firestoreRepository.observeSavedNotes(currentUserId)
            .map<List<SavedNote>, CloudDataState<List<SavedNote>>> { CloudDataState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing saved notes", root)
                emit(CloudDataState.Error(root.localizedMessage ?: appContext.getString(R.string.error_cloud_load)))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = CloudDataState.Loading
            )

    private var chatJob: Job? = null
    private var toolJob: Job? = null
    private var visionJob: Job? = null
    private var imageGenJob: Job? = null

    private var lastPromptText: String = ""
    private var lastPromptImage: Bitmap? = null

    init {
        viewModelScope.launch {
            firestoreRepository.syncUserProfile(
                displayName = userDisplayName,
                email = userEmail,
                photoUrl = userPhotoUrl,
                preferredTheme = if (_uiState.value.isDarkTheme) "dark" else "light"
            )
            firestoreRepository.observeUserProfile(currentUserId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "Profile observer ended", firestoreError ?: error)
                }
                .collect { profile ->
                    if (profile != null) {
                        _uiState.update { it.copy(isDarkTheme = profile.preferredTheme != "light") }
                    }
                }
        }
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun clearCloudMessage() {
        _uiState.update { it.copy(cloudMessage = null) }
    }

    fun toggleTheme() {
        val nextDark = !_uiState.value.isDarkTheme
        _uiState.update { it.copy(isDarkTheme = nextDark) }
        viewModelScope.launch {
            firestoreRepository.updateThemePreference(currentUserId, nextDark)
        }
    }

    // --- Chat Actions ---

    fun updateChatInput(text: String) {
        _uiState.update { it.copy(chatInput = text) }
    }

    fun appendVoiceInput(spokenText: String) {
        val current = _uiState.value.chatInput
        val combined = if (current.isBlank()) spokenText else "$current $spokenText"
        _uiState.update { it.copy(chatInput = combined) }
    }

    fun attachChatImage(uri: Uri) {
        viewModelScope.launch {
            val bitmap = ImageUtils.loadScaledBitmap(appContext, uri)
            if (bitmap != null) {
                _uiState.update { it.copy(chatPendingImage = bitmap) }
            }
        }
    }

    fun removeChatImage() {
        _uiState.update { it.copy(chatPendingImage = null) }
    }

    fun startNewChat() {
        chatJob?.cancel()
        conversationHistory.clear()
        lastPromptText = ""
        lastPromptImage = null
        _uiState.update {
            it.copy(
                activeConversationId = null,
                messages = emptyList(),
                chatInput = "",
                chatPendingImage = null,
                chatStatus = ChatUiState.Idle
            )
        }
    }

    fun openSavedConversation(conversation: Conversation) {
        chatJob?.cancel()
        _uiState.update {
            it.copy(
                activeTab = AppTab.CHAT,
                activeConversationId = conversation.id,
                chatStatus = ChatUiState.Loading
            )
        }
        viewModelScope.launch {
            try {
                val cloudMessages = firestoreRepository
                    .observeMessages(currentUserId, conversation.id)
                    .first()

                conversationHistory.clear()
                val uiMessages = cloudMessages.map { msg ->
                    val isUser = msg.sender == "user"
                    conversationHistory.add(
                        content(if (isUser) "user" else "model") {
                            text(msg.text)
                        }
                    )
                    ChatMessage(
                        id = msg.id.ifBlank { UUID.randomUUID().toString() },
                        isUser = isUser,
                        text = msg.text,
                        image = null,
                        isStreaming = false
                    )
                }

                _uiState.update {
                    it.copy(
                        messages = uiMessages,
                        chatStatus = ChatUiState.Idle
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to open saved conversation", e)
                _uiState.update {
                    it.copy(
                        chatStatus = ChatUiState.Error(
                            e.localizedMessage ?: appContext.getString(R.string.error_cloud_load)
                        )
                    )
                }
            }
        }
    }

    fun deleteSavedConversation(conversationId: String) {
        viewModelScope.launch {
            val result = firestoreRepository.deleteConversation(currentUserId, conversationId)
            if (result.isSuccess && _uiState.value.activeConversationId == conversationId) {
                startNewChat()
            } else if (result.isFailure) {
                _uiState.update {
                    it.copy(cloudMessage = result.exceptionOrNull()?.localizedMessage ?: appContext.getString(R.string.error_generic))
                }
            }
        }
    }

    fun sendStarterPrompt(prompt: String) {
        sendChatMessage(overrideText = prompt)
    }

    fun continueLastAnswer() {
        sendChatMessage(overrideText = "أكمل الإجابة السابقة بتفصيل أعمق وأمثلة عملية إضافية.")
    }

    fun retryLastChat() {
        if (lastPromptText.isNotBlank() || lastPromptImage != null) {
            sendChatMessage(overrideText = lastPromptText, overrideImage = lastPromptImage, isRetry = true)
        }
    }

    fun sendChatMessage(
        overrideText: String? = null,
        overrideImage: Bitmap? = null,
        isRetry: Boolean = false
    ) {
        val currentState = _uiState.value
        if (currentState.chatStatus is ChatUiState.Loading || currentState.chatStatus is ChatUiState.Streaming) {
            return
        }

        val textToSend = (overrideText ?: currentState.chatInput).trim()
        val imageToSend = if (isRetry) overrideImage else (overrideImage ?: currentState.chatPendingImage)

        if (textToSend.isBlank() && imageToSend == null) return

        lastPromptText = textToSend
        lastPromptImage = imageToSend

        val displayUserText = textToSend.ifBlank { "حلّل هذه الصورة" }
        val userMsg = ChatMessage(
            isUser = true,
            text = displayUserText,
            image = imageToSend
        )
        val assistantMsgId = UUID.randomUUID().toString()
        val placeholderAssistant = ChatMessage(
            id = assistantMsgId,
            isUser = false,
            text = "",
            isStreaming = true
        )

        val historySnapshot = conversationHistory.toList()
        val existingConvId = currentState.activeConversationId
        val priorCount = currentState.messages.size.toLong()

        _uiState.update { state ->
            val updatedMessages = if (isRetry) {
                state.messages + placeholderAssistant
            } else {
                state.messages + userMsg + placeholderAssistant
            }
            state.copy(
                messages = updatedMessages,
                chatInput = if (overrideText == null && !isRetry) "" else state.chatInput,
                chatPendingImage = if (!isRetry) null else state.chatPendingImage,
                chatStatus = ChatUiState.Loading
            )
        }

        chatJob = viewModelScope.launch {
            try {
                val fullReply = aiRepository.streamChatTurn(
                    history = historySnapshot,
                    userText = textToSend,
                    attachedImage = imageToSend,
                    onResetAttempt = {
                        _uiState.update { state ->
                            state.copy(
                                chatStatus = ChatUiState.Loading,
                                messages = state.messages.map { msg ->
                                    if (msg.id == assistantMsgId) msg.copy(text = "", isStreaming = true) else msg
                                }
                            )
                        }
                    },
                    onDelta = { accumulated ->
                        _uiState.update { state ->
                            state.copy(
                                chatStatus = ChatUiState.Streaming,
                                messages = state.messages.map { msg ->
                                    if (msg.id == assistantMsgId) {
                                        msg.copy(text = accumulated, isStreaming = true)
                                    } else {
                                        msg
                                    }
                                }
                            )
                        }
                    }
                )

                if (fullReply.isNotBlank()) {
                    conversationHistory.add(
                        content("user") {
                            if (imageToSend != null) image(imageToSend)
                            text(displayUserText)
                        }
                    )
                    conversationHistory.add(content("model") { text(fullReply) })

                    _uiState.update { state ->
                        state.copy(
                            chatStatus = ChatUiState.Idle,
                            messages = state.messages.map { msg ->
                                if (msg.id == assistantMsgId) {
                                    msg.copy(text = fullReply, isStreaming = false)
                                } else {
                                    msg
                                }
                            }
                        )
                    }

                    if (existingConvId == null) {
                        val created = firestoreRepository.createConversationAndAddTurn(
                            userId = currentUserId,
                            title = displayUserText.take(60),
                            userText = displayUserText,
                            userHasImage = imageToSend != null,
                            modelReply = fullReply
                        )
                        created.onSuccess { newId ->
                            _uiState.update { it.copy(activeConversationId = newId) }
                        }
                    } else {
                        firestoreRepository.appendTurnToConversation(
                            userId = currentUserId,
                            conversationId = existingConvId,
                            userText = displayUserText,
                            userHasImage = imageToSend != null,
                            modelReply = fullReply,
                            newMessageCount = priorCount + 2L
                        )
                    }
                } else {
                    removePlaceholderAndSetError(
                        assistantMsgId,
                        appContext.getString(R.string.error_empty_response)
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Chat generation timed out", e)
                removePlaceholderAndSetError(
                    assistantMsgId,
                    appContext.getString(R.string.error_timeout)
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat generation failed", e)
                removePlaceholderAndSetError(assistantMsgId, formatUserError(e))
            }
        }
    }

    private fun removePlaceholderAndSetError(assistantMsgId: String, message: String) {
        _uiState.update { state ->
            state.copy(
                messages = state.messages.filterNot { it.id == assistantMsgId },
                chatStatus = ChatUiState.Error(message)
            )
        }
    }

    // --- Tools Actions ---

    fun selectCategory(category: ToolCategory) {
        _uiState.update { it.copy(selectedCategory = category) }
    }

    fun updateToolSearchQuery(query: String) {
        _uiState.update { it.copy(toolSearchQuery = query) }
    }

    fun selectTool(tool: AiTool?) {
        toolJob?.cancel()
        _uiState.update {
            it.copy(
                selectedTool = tool,
                toolInput = "",
                toolResultState = ToolResultState.Idle,
                isToolResultSaved = false
            )
        }
    }

    fun updateToolInput(text: String) {
        _uiState.update { it.copy(toolInput = text) }
    }

    fun updateTargetLanguage(language: String) {
        _uiState.update { it.copy(targetLanguage = language) }
    }

    fun updateWritingTone(tone: String) {
        _uiState.update { it.copy(writingTone = tone) }
    }

    fun runSelectedTool() {
        val state = _uiState.value
        val tool = state.selectedTool ?: return
        val input = state.toolInput.trim()
        if (input.isBlank()) return

        toolJob?.cancel()
        _uiState.update {
            it.copy(
                toolResultState = ToolResultState.Loading,
                isToolResultSaved = false
            )
        }

        toolJob = viewModelScope.launch {
            try {
                if (tool == AiTool.SUMMARIZE) {
                    val summary = aiRepository.generateStructuredSummary(input)
                    _uiState.update { it.copy(toolResultState = ToolResultState.SummarySuccess(summary)) }
                } else {
                    val prompt = tool.buildPrompt(
                        input = input,
                        targetLanguage = state.targetLanguage,
                        writingTone = state.writingTone
                    )

                    val result = aiRepository.streamPrompt(
                        prompt = prompt,
                        onResetAttempt = {
                            _uiState.update { it.copy(toolResultState = ToolResultState.Loading) }
                        },
                        onDelta = { accumulated ->
                            _uiState.update { it.copy(toolResultState = ToolResultState.Streaming(accumulated)) }
                        }
                    )

                    if (result.isNotBlank()) {
                        _uiState.update { it.copy(toolResultState = ToolResultState.TextSuccess(result)) }
                    } else {
                        _uiState.update {
                            it.copy(toolResultState = ToolResultState.Error(appContext.getString(R.string.error_empty_response)))
                        }
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Tool execution timed out", e)
                _uiState.update {
                    it.copy(toolResultState = ToolResultState.Error(appContext.getString(R.string.error_timeout)))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Tool execution failed", e)
                _uiState.update {
                    it.copy(toolResultState = ToolResultState.Error(formatUserError(e)))
                }
            }
        }
    }

    fun saveToolResultToCloud() {
        val state = _uiState.value
        val tool = state.selectedTool ?: return
        if (state.isToolResultSaved) return

        val (title, content, tag) = when (val res = state.toolResultState) {
            is ToolResultState.SummarySuccess -> {
                val body = buildString {
                    appendLine(res.summary.summary)
                    if (res.summary.keyPoints.isNotEmpty()) {
                        appendLine()
                        res.summary.keyPoints.forEach { appendLine("• $it") }
                    }
                }
                Triple(res.summary.title, body, res.summary.tone)
            }
            is ToolResultState.TextSuccess -> {
                val titlePrefix = appContext.getString(tool.titleRes)
                val snippet = state.toolInput.trim().take(45).ifBlank { titlePrefix }
                val tagValue = when (tool) {
                    AiTool.TRANSLATE, AiTool.LANGUAGE_TUTOR -> "${state.targetLanguage} • ${state.writingTone}"
                    AiTool.WRITER, AiTool.PROOFREAD, AiTool.EMAIL, AiTool.SOCIAL -> state.writingTone
                    else -> titlePrefix
                }
                Triple("$titlePrefix: $snippet", res.text, tagValue)
            }
            else -> return
        }

        viewModelScope.launch {
            val result = firestoreRepository.saveNote(
                userId = currentUserId,
                toolType = tool.firestoreType,
                title = title,
                content = content,
                tag = tag
            )
            result.onSuccess {
                _uiState.update {
                    it.copy(
                        isToolResultSaved = true,
                        cloudMessage = appContext.getString(R.string.saved_feedback)
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(cloudMessage = err.localizedMessage ?: appContext.getString(R.string.error_generic))
                }
            }
        }
    }

    // --- Vision & Image Generation Actions ---

    fun selectVisionStudioTab(tab: VisionStudioTab) {
        _uiState.update { it.copy(visionStudioTab = tab) }
    }

    fun selectVisionImage(uri: Uri) {
        viewModelScope.launch {
            val bitmap = ImageUtils.loadScaledBitmap(appContext, uri)
            if (bitmap != null) {
                _uiState.update {
                    it.copy(
                        visionImage = bitmap,
                        visionResultState = VisionResultState.Idle,
                        isVisionResultSaved = false
                    )
                }
            }
        }
    }

    fun selectVisionMode(mode: VisionMode) {
        _uiState.update { it.copy(visionMode = mode) }
    }

    fun updateVisionCustomQuestion(question: String) {
        _uiState.update { it.copy(visionCustomQuestion = question) }
    }

    fun analyzeVisionImage() {
        val state = _uiState.value
        val bitmap = state.visionImage ?: return

        val prompt = if (state.visionMode == VisionMode.CUSTOM) {
            state.visionCustomQuestion.trim().ifBlank { VisionMode.DESCRIBE.instruction }
        } else {
            val extra = state.visionCustomQuestion.trim()
            if (extra.isNotEmpty()) {
                "${state.visionMode.instruction}\n\nسؤال إضافي من المستخدم: $extra"
            } else {
                state.visionMode.instruction
            }
        }

        visionJob?.cancel()
        _uiState.update {
            it.copy(
                visionResultState = VisionResultState.Loading,
                isVisionResultSaved = false
            )
        }

        visionJob = viewModelScope.launch {
            try {
                val result = aiRepository.streamPrompt(
                    prompt = prompt,
                    image = bitmap,
                    onResetAttempt = {
                        _uiState.update { it.copy(visionResultState = VisionResultState.Loading) }
                    },
                    onDelta = { accumulated ->
                        _uiState.update { it.copy(visionResultState = VisionResultState.Streaming(accumulated)) }
                    }
                )

                if (result.isNotBlank()) {
                    _uiState.update { it.copy(visionResultState = VisionResultState.Success(result)) }
                } else {
                    _uiState.update {
                        it.copy(visionResultState = VisionResultState.Error(appContext.getString(R.string.error_empty_response)))
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Vision analysis timed out", e)
                _uiState.update {
                    it.copy(visionResultState = VisionResultState.Error(appContext.getString(R.string.error_timeout)))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Vision analysis failed", e)
                _uiState.update {
                    it.copy(visionResultState = VisionResultState.Error(formatUserError(e)))
                }
            }
        }
    }

    fun saveVisionResultToCloud() {
        val state = _uiState.value
        if (state.isVisionResultSaved) return
        val result = state.visionResultState as? VisionResultState.Success ?: return

        val title = "${appContext.getString(R.string.vision_header_title)}: ${state.visionMode.label}"
        viewModelScope.launch {
            val saveRes = firestoreRepository.saveNote(
                userId = currentUserId,
                toolType = "vision",
                title = title,
                content = result.text,
                tag = state.visionMode.label
            )
            saveRes.onSuccess {
                _uiState.update {
                    it.copy(
                        isVisionResultSaved = true,
                        cloudMessage = appContext.getString(R.string.saved_feedback)
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(cloudMessage = err.localizedMessage ?: appContext.getString(R.string.error_generic))
                }
            }
        }
    }

    fun updateImageGenPrompt(prompt: String) {
        _uiState.update { it.copy(imageGenPrompt = prompt) }
    }

    fun selectImageGenStyle(style: String) {
        _uiState.update { it.copy(imageGenStyle = style) }
    }

    fun attachImageGenReference(uri: Uri) {
        viewModelScope.launch {
            val bitmap = ImageUtils.loadScaledBitmap(appContext, uri)
            if (bitmap != null) {
                _uiState.update { it.copy(imageGenReferenceBitmap = bitmap) }
            }
        }
    }

    fun setImageGenReferenceBitmap(bitmap: Bitmap) {
        _uiState.update {
            it.copy(
                imageGenReferenceBitmap = bitmap,
                imageGenPrompt = ""
            )
        }
    }

    fun clearImageGenReference() {
        _uiState.update { it.copy(imageGenReferenceBitmap = null) }
    }

    fun generateOrEditImage() {
        val state = _uiState.value
        val rawPrompt = state.imageGenPrompt.trim()
        if (rawPrompt.isBlank()) return

        val refImage = state.imageGenReferenceBitmap
        val fullPrompt = if (refImage != null) {
            rawPrompt
        } else {
            "$rawPrompt — بأسلوب فني ${state.imageGenStyle} عالي الجودة والتفاصيل"
        }

        imageGenJob?.cancel()
        _uiState.update { it.copy(imageGenState = ImageGenUiState.Loading) }

        imageGenJob = viewModelScope.launch {
            try {
                val generatedBitmap = aiRepository.generateOrEditImage(
                    prompt = fullPrompt,
                    inputImage = refImage
                )
                _uiState.update { it.copy(imageGenState = ImageGenUiState.Success(generatedBitmap)) }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Image generation timed out", e)
                _uiState.update {
                    it.copy(imageGenState = ImageGenUiState.Error(appContext.getString(R.string.error_timeout)))
                }
            } catch (e: QuotaExceededException) {
                Log.e(TAG, "Image generation quota exceeded", e)
                _uiState.update {
                    it.copy(
                        imageGenState = ImageGenUiState.Error(
                            e.localizedMessage ?: "تم بلوغ حد حصة توليد الصور أو يتطلب المشروع خطة Blaze."
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Image generation failed", e)
                _uiState.update {
                    it.copy(imageGenState = ImageGenUiState.Error(e.localizedMessage ?: appContext.getString(R.string.error_generic)))
                }
            }
        }
    }

    fun deleteSavedNote(noteId: String) {
        viewModelScope.launch {
            val res = firestoreRepository.deleteNote(currentUserId, noteId)
            res.onFailure { err ->
                _uiState.update {
                    it.copy(cloudMessage = err.localizedMessage ?: appContext.getString(R.string.error_generic))
                }
            }
        }
    }

    private fun formatUserError(e: Exception): String {
        val raw = e.localizedMessage.orEmpty()
        return if (raw.isNotBlank()) {
            "${appContext.getString(R.string.error_generic)}\n($raw)"
        } else {
            appContext.getString(R.string.error_generic)
        }
    }

    override fun onCleared() {
        super.onCleared()
        chatJob?.cancel()
        toolJob?.cancel()
        visionJob?.cancel()
        imageGenJob?.cancel()
    }

    companion object {
        private const val TAG = "NibrasViewModel"
        private const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
