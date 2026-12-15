package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class StructuredSummary(
    val title: String,
    val summary: String,
    val keyPoints: List<String>,
    val tone: String,
    val readingTimeSaved: String,
)

class NibrasAiRepository {

    private val defaultSystemInstruction = content {
        text(
            """
            أنت مساعد ذكي شامل ومتقدم يجمع قدرات الكتابة، البرمجة، الترجمة، البحث، التعليم، والأعمال.
            - إذا سألك أي شخص من أنت أو من معي أو عن هويتك أو اسمك، أجب مباشرة وبوضوح بهذه العبارة: "أنا المهندس وليد أبو رهف أقدر أساعدك إزاي؟"
            - أجب باللغة العربية الواضحة والسلسة ما لم يطلب المستخدم لغة أخرى.
            - قدّم إجابات شاملة ومفصلة عند الحاجة دون اختصار مخل، ونظّمها بعناوين ونقاط واضحة.
            - في الشؤون التقنية والبرمجية، قدّم أمثلة دقيقة وعملية.
            - كن صادقاً ومباشراً ولا تخترع حقائق غير مؤكدة.
            """.trimIndent()
        )
    }

    private val summarySchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "عنوان موجز ومعبّر للملخص"),
            "summary" to Schema.string(description = "فقرة تلخيصية شاملة وواضحة"),
            "keyPoints" to Schema.array(
                items = Schema.string(),
                description = "قائمة من 3 إلى 8 نقاط رئيسية مستخلصة من النص"
            ),
            "tone" to Schema.string(description = "نبرة النص الأصلي مثل: علمي، عملي، إخباري، إبداعي"),
            "readingTimeSaved" to Schema.string(description = "تقدير مختصر للوقت الموفّر مثل: دقيقتان")
        )
    )

    private fun createGeneralModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = defaultSystemInstruction,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private fun createSummaryModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content {
                text("أنت خبير تلخيص نصوص. لخّص النص المدخل بدقة بنفس لغة النص (عادة العربية) وأخرج JSON مطابقاً للمخطط المحدد.")
            },
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = summarySchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen requires ThinkingLevel.LOW (MINIMAL throws HTTP 400)
        createGeneralModel(modelName = PRIMARY_MODEL_NAME, level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createGeneralModel(modelName = FALLBACK_MODEL_NAME, level = ThinkingLevel.MINIMAL)
    }

    private val primarySummaryModel by lazy {
        createSummaryModel(modelName = PRIMARY_MODEL_NAME, level = ThinkingLevel.LOW)
    }

    private val fallbackSummaryModel by lazy {
        createSummaryModel(modelName = FALLBACK_MODEL_NAME, level = ThinkingLevel.MINIMAL)
    }

    private val imageModel by lazy {
        Firebase.ai.generativeModel(
            modelName = IMAGE_MODEL_NAME,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel = primaryModel,
        fallback: GenerativeModel = fallbackModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun streamChatTurn(
        history: List<Content>,
        userText: String,
        attachedImage: Bitmap?,
        onResetAttempt: () -> Unit,
        onDelta: (accumulated: String) -> Unit
    ): String {
        val messageContent = content("user") {
            if (attachedImage != null) {
                image(attachedImage)
            }
            if (userText.isNotBlank()) {
                text(userText)
            } else if (attachedImage != null) {
                text("حلّل هذه الصورة واشرح محتواها بالتفصيل.")
            }
        }

        // Keep the most recent 40 turns (80 items) for reliable context without payload bloat
        val windowedHistory = if (history.size > 80) history.takeLast(80) else history

        return runWithFallback { model ->
            onResetAttempt()
            val chat = model.startChat(history = windowedHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(messageContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onDelta(buffer.toString())
                }
            }
            buffer.toString()
        }
    }

    suspend fun streamPrompt(
        prompt: String,
        image: Bitmap? = null,
        onResetAttempt: () -> Unit,
        onDelta: (accumulated: String) -> Unit
    ): String {
        val inputContent = content {
            if (image != null) {
                image(image)
            }
            text(prompt)
        }

        return runWithFallback { model ->
            onResetAttempt()
            val buffer = StringBuilder()
            model.generateContentStream(inputContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onDelta(buffer.toString())
                }
            }
            buffer.toString()
        }
    }

    suspend fun generateStructuredSummary(sourceText: String): StructuredSummary {
        val prompt = "لخّص النص التالي واستخلص أهم النقاط:\n\n$sourceText"
        val jsonString = runWithFallback(
            primary = primarySummaryModel,
            fallback = fallbackSummaryModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Empty structured response")
        }

        val json = JSONObject(jsonString)
        val keyPointsArray = json.optJSONArray("keyPoints")
        val points = buildList {
            if (keyPointsArray != null) {
                for (i in 0 until keyPointsArray.length()) {
                    val item = keyPointsArray.optString(i).trim()
                    if (item.isNotEmpty()) add(item)
                }
            }
        }
        return StructuredSummary(
            title = json.optString("title", "ملخص النص"),
            summary = json.optString("summary", ""),
            keyPoints = points,
            tone = json.optString("tone", "عام"),
            readingTimeSaved = json.optString("readingTimeSaved", "دقيقة واحدة")
        )
    }

    suspend fun generateOrEditImage(prompt: String, inputImage: Bitmap? = null): Bitmap {
        val response = withTimeout(IMAGE_TIMEOUT_MS) {
            if (inputImage != null) {
                imageModel.generateContent(
                    content {
                        image(inputImage)
                        text(prompt)
                    }
                )
            } else {
                imageModel.generateContent(prompt)
            }
        }

        val bitmap = response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<ImagePart>()
            ?.firstOrNull()
            ?.image

        return bitmap ?: throw IllegalStateException("لم يُرجع النموذج صورة. يرجى تعديل الوصف والمحاولة مجدداً.")
    }

    companion object {
        private const val TAG = "NibrasAiRepository"
        private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
        private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
        private const val IMAGE_MODEL_NAME = "gemini-nano-banana-2.1"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private const val IMAGE_TIMEOUT_MS = 60_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded",
        )
    }
}
