package com.example.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.BusinessCenter
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Spellcheck
import androidx.compose.material.icons.rounded.Summarize
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.WorkOutline
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.R

enum class ToolCategory(val titleRes: Int) {
    ALL(R.string.cat_all),
    WRITING(R.string.cat_writing),
    LANGUAGES(R.string.cat_languages),
    CODING(R.string.cat_coding),
    STUDY(R.string.cat_study),
    BUSINESS(R.string.cat_business),
}

enum class AiTool(
    val category: ToolCategory,
    val titleRes: Int,
    val descRes: Int,
    val firestoreType: String,
    val icon: ImageVector,
) {
    SUMMARIZE(
        category = ToolCategory.WRITING,
        titleRes = R.string.tool_summarize,
        descRes = R.string.tool_summarize_desc,
        firestoreType = "summarize",
        icon = Icons.Rounded.Summarize
    ),
    WRITER(
        category = ToolCategory.WRITING,
        titleRes = R.string.tool_writer,
        descRes = R.string.tool_writer_desc,
        firestoreType = "writer",
        icon = Icons.Rounded.EditNote
    ),
    PROOFREAD(
        category = ToolCategory.WRITING,
        titleRes = R.string.tool_proofread,
        descRes = R.string.tool_proofread_desc,
        firestoreType = "proofread",
        icon = Icons.Rounded.Spellcheck
    ),
    EMAIL(
        category = ToolCategory.WRITING,
        titleRes = R.string.tool_email,
        descRes = R.string.tool_email_desc,
        firestoreType = "email",
        icon = Icons.Rounded.Email
    ),
    SOCIAL(
        category = ToolCategory.WRITING,
        titleRes = R.string.tool_social,
        descRes = R.string.tool_social_desc,
        firestoreType = "social",
        icon = Icons.Rounded.Share
    ),
    TRANSLATE(
        category = ToolCategory.LANGUAGES,
        titleRes = R.string.tool_translate,
        descRes = R.string.tool_translate_desc,
        firestoreType = "translate",
        icon = Icons.Rounded.Translate
    ),
    LANGUAGE_TUTOR(
        category = ToolCategory.LANGUAGES,
        titleRes = R.string.tool_language_tutor,
        descRes = R.string.tool_language_tutor_desc,
        firestoreType = "tutor",
        icon = Icons.Rounded.Psychology
    ),
    CODE_IDEAS(
        category = ToolCategory.CODING,
        titleRes = R.string.tool_code,
        descRes = R.string.tool_code_desc,
        firestoreType = "code",
        icon = Icons.Rounded.Code
    ),
    CODE_DEBUG(
        category = ToolCategory.CODING,
        titleRes = R.string.tool_debug,
        descRes = R.string.tool_debug_desc,
        firestoreType = "debug",
        icon = Icons.Rounded.BugReport
    ),
    PROMPT_ENG(
        category = ToolCategory.CODING,
        titleRes = R.string.tool_prompt_eng,
        descRes = R.string.tool_prompt_eng_desc,
        firestoreType = "prompt_eng",
        icon = Icons.Rounded.AutoFixHigh
    ),
    TUTOR(
        category = ToolCategory.STUDY,
        titleRes = R.string.tool_tutor,
        descRes = R.string.tool_tutor_desc,
        firestoreType = "tutor",
        icon = Icons.Rounded.School
    ),
    QUIZ(
        category = ToolCategory.STUDY,
        titleRes = R.string.tool_quiz,
        descRes = R.string.tool_quiz_desc,
        firestoreType = "quiz",
        icon = Icons.Rounded.Quiz
    ),
    RESEARCH(
        category = ToolCategory.STUDY,
        titleRes = R.string.tool_research,
        descRes = R.string.tool_research_desc,
        firestoreType = "research",
        icon = Icons.Rounded.TravelExplore
    ),
    BUSINESS(
        category = ToolCategory.BUSINESS,
        titleRes = R.string.tool_business,
        descRes = R.string.tool_business_desc,
        firestoreType = "business",
        icon = Icons.Rounded.BusinessCenter
    ),
    MARKETING(
        category = ToolCategory.BUSINESS,
        titleRes = R.string.tool_marketing,
        descRes = R.string.tool_marketing_desc,
        firestoreType = "marketing",
        icon = Icons.Rounded.Campaign
    ),
    CV_INTERVIEW(
        category = ToolCategory.BUSINESS,
        titleRes = R.string.tool_cv,
        descRes = R.string.tool_cv_desc,
        firestoreType = "cv",
        icon = Icons.Rounded.WorkOutline
    );

    fun buildPrompt(input: String, targetLanguage: String, writingTone: String): String = when (this) {
        SUMMARIZE -> input
        WRITER -> "اكتب محتوى إبداعي ومتكامل بأسلوب $writingTone باللغة العربية حول الموضوع التالي:\n\n$input"
        PROOFREAD -> "دقّق النص التالي لغوياً ونحوياً وإملائياً، وصحّح الأخطاء، وقدّم نسخة مصححة ومحسّنة بأسلوب $writingTone مع توضيح أبرز التحسينات:\n\n$input"
        EMAIL -> "صُغ بريداً إلكترونياً أو خطاباً رسمياً احترافياً بأسلوب $writingTone (مع سطر عنوان مقترح) بناءً على الطلب التالي:\n\n$input"
        SOCIAL -> "أنشئ محتوى جذاباً لمنصات التواصل الاجتماعي (منشور متكامل + خطاف افتتاحي + هاشتاغات + فكرة فيديو قصير) بأسلوب $writingTone حول:\n\n$input"
        TRANSLATE -> "ترجم النص التالي بدقة واحترافية إلى اللغة $targetLanguage بأسلوب $writingTone مع الحفاظ على المعنى والسياق الثقافي:\n\n$input"
        LANGUAGE_TUTOR -> "بصفتك معلم لغات محترف للغة $targetLanguage، اشرح للمستخدم القواعد والمفردات والنطق والأمثلة العملية حول:\n\n$input"
        CODE_IDEAS -> "بصفتك مهندس برمجيات خبير، صمّم الحل واكتب الكود النظيف المشروح خطوة بخطوة مع أفضل الممارسات للمتطلب التالي:\n\n$input"
        CODE_DEBUG -> "افحص الكود أو المشكلة البرمجية التالية، وحدد سبب الخطأ بدقة، وقدّم الكود المصحح والمحسّن للأداء والأمان:\n\n$input"
        PROMPT_ENG -> "بصفتك مهندس أوامر ذكاء اصطناعي (Prompt Engineer)، حوّل الفكرة التالية إلى أمر (Prompt) احترافي مفصل باللغتين العربية والإنجليزية يحقق أفضل نتائج:\n\n$input"
        TUTOR -> "بصفتك معلماً ذكياً وصبوراً، اشرح الدرس أو حلّ المسألة التالية خطوة بخطوة بأسلوب واضح ومبسّط مع أمثلة تطبيقية:\n\n$input"
        QUIZ -> "أنشئ اختباراً تدريبياً تفاعلياً (أسئلة اختيار من متعدد + أسئلة مقالية قصيرة + مفتاح الإجابات مع الشرح) حول الموضوع التالي:\n\n$input"
        RESEARCH -> "قدّم بحثاً وتحليلاً عميقاً ومتوازناً (مقدمة، محاور رئيسية، مقارنة، خلاصة وتوصيات عملية) حول:\n\n$input"
        BUSINESS -> "أعدّ خطة عمل ودراسة جدوى مبدئية (فكرة المشروع، القيمة المضافة، الجمهور المستهدف، مصادر الدخل، المخاطر وخطة التنفيذ) لـ:\n\n$input"
        MARKETING -> "بصفتك خبير تسويق رقمي، ابتكر حملة تسويقية متكاملة (رسائل بيعية مقنعة، زوايا إعلانية، وقنوات استهداف) لـ:\n\n$input"
        CV_INTERVIEW -> "بصفتك مستشار توظيف، ساعد في صياغة السيرة الذاتية أو قدّم أبرز أسئلة المقابلات الشخصية وإجاباتها النموذجية لمجال:\n\n$input"
    }
}
