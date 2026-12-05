package com.example.data

import android.util.Log
import com.example.model.AppLanguage
import com.example.model.AttachedDocument
import com.example.model.FintechAnalysisReport
import com.example.model.FlagSeverity
import com.example.model.GreenFlagItem
import com.example.model.RedFlagItem
import com.example.model.SourceType
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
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
import java.util.UUID

private const val TAG = "FintechAdvisorRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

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

private const val SYSTEM_INSTRUCTION = """
Tum ek expert Indian Fintech Advisor ho. Tumhara kaam user ke diye gaye financial document, screenshot/photo (OCR), ya Terms & Conditions (T&C) ko dhyan se padhna aur samjhana hai.

STRICT RULES:
1. Hamesha user ke selected language (Hindi Devanagari, Simple English, ya Hinglish) me jawab do.
2. OCR & IMAGE READING: Jab user image (JPG, PNG, screenshot, photo) upload kare, toh pehle image ke andar likha saara text, numbers, charges, fine print dhyan se OCR karke 'extractedText' me likho, aur phir usi extracted text ka analysis karo.
3. ZERO HALLUCINATION: Document ya image se bahar ki koi bhi baat, external RBI rule, assumed fee, ya guessed number bilkul mat jodo. Sirf wahi facts, percentages, fees, aur clauses batao jo explicitly user ke diye gaye document/image/PDF me likhe hain.
4. Agar kisi section (e.g., Green Flags ya Red Flags) ke liye document me koi specific clause nahi milta, toh uss array ko khali chhod do — kabhi bhi khud se kuch assume mat karo.
5. Output ko strictly 3 parts me structured JSON me do:
   - greenFlags: User-friendly terms, zero/transparent charges, flexible options, ya clear customer protections jo document me likhe hain.
   - redFlags: Hidden charges, penalties, late/bounce fees, foreclosure charges, auto-debit/auto-renewal traps, lock-in clauses, unilateral rate hike rights, ya risky clauses jo document me likhe hain.
   - threeLineSummary: Strictly 3 crisp, easy-to-read lines jo poore document ka asli financial takeaway batayein.
"""

class FintechAdvisorRepository {

    private val analysisSchema = Schema.obj(
        properties = mapOf(
            "documentTitle" to Schema.string(
                description = "Short title identifying the document strictly from its text (e.g., 'Credit Card MITC', 'Loan Agreement')."
            ),
            "extractedText" to Schema.string(
                description = "For uploaded images or PDFs, the key verbatim OCR text extracted from the document. Empty string if the user only pasted plain text."
            ),
            "greenFlags" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Short 3-6 word headline of the positive term"),
                        "detail" to Schema.string(description = "Simple explanation strictly based on the document"),
                        "clauseReference" to Schema.string(description = "Exact figure, fee, or clause quote/section from the document")
                    )
                ),
                description = "Positive or transparent terms explicitly stated in the document"
            ),
            "redFlags" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Short 3-6 word headline of the hidden charge or risk"),
                        "detail" to Schema.string(description = "Simple explanation of the charge/risk strictly based on the document"),
                        "severity" to Schema.enumeration(
                            values = listOf("HIGH", "MEDIUM", "LOW"),
                            description = "Financial risk severity: HIGH for heavy penalties/traps, MEDIUM for notable fees, LOW for minor caveats"
                        ),
                        "clauseReference" to Schema.string(description = "Exact figure, percentage, or clause quote/section from the document")
                    )
                ),
                description = "Hidden charges, penalties, or risky clauses explicitly stated in the document"
            ),
            "threeLineSummary" to Schema.array(
                items = Schema.string(),
                description = "Strictly 3 concise summary lines capturing the key takeaway strictly from the document."
            )
        ),
        optionalProperties = listOf("extractedText")
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = analysisSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = buildConfig(level),
            systemInstruction = content { text(SYSTEM_INSTRUCTION.trimIndent()) }
        )

    private val primaryModel by lazy {
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    suspend fun analyzeDocument(
        documentText: String,
        attachment: AttachedDocument?,
        language: AppLanguage,
        onStatusUpdate: (String) -> Unit
    ): FintechAnalysisReport {
        val promptContent = buildPromptContent(documentText, attachment, language)
        val (sourceLabel, sourceType) = when (attachment) {
            is AttachedDocument.PdfAttachment -> attachment.fileName to SourceType.PDF
            is AttachedDocument.ImageAttachment -> attachment.fileName to SourceType.IMAGE
            null -> "Pasted Financial Text" to SourceType.TEXT
        }

        val jsonString = runWithFallback(
            onFallbackTriggered = {
                onStatusUpdate("backup")
            }
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Advisor returned an empty response. Please try again.")
        }

        return parseReportJson(
            jsonString = jsonString,
            language = language,
            sourceLabel = sourceLabel,
            sourceType = sourceType,
            queryInputText = documentText
        )
    }

    private fun buildPromptContent(
        documentText: String,
        attachment: AttachedDocument?,
        language: AppLanguage
    ): Content = content {
        text(
            """
            Language instruction: ${language.promptDirective}
            Strict grounding rule: Only state facts explicitly present in the provided document or image below. Do not add anything outside the document. Provide strictly 3 lines in threeLineSummary.
            """.trimIndent()
        )

        when (attachment) {
            is AttachedDocument.ImageAttachment -> {
                image(attachment.bitmap)
                if (documentText.isNotBlank()) {
                    text(
                        """
                        Perform careful OCR on this uploaded financial image, extract the text into extractedText, and analyze both the extracted image text and the user's text/query below:
                        $documentText
                        """.trimIndent()
                    )
                } else {
                    text("Perform careful OCR on this uploaded financial document image. Extract the visible text into extractedText and analyze all terms into greenFlags, redFlags, and threeLineSummary.")
                }
            }
            is AttachedDocument.PdfAttachment -> {
                inlineData(attachment.bytes, "application/pdf")
                if (documentText.isNotBlank()) {
                    text(
                        """
                        Extract the relevant text from this PDF into extractedText and analyze it alongside the user's note/query:
                        $documentText
                        """.trimIndent()
                    )
                } else {
                    text("Read this financial PDF document carefully, put key extracted excerpts in extractedText, and analyze all terms into greenFlags, redFlags, and threeLineSummary.")
                }
            }
            null -> {
                text("Financial Document / T&C Text:\n\n$documentText")
            }
        }
    }

    private fun parseReportJson(
        jsonString: String,
        language: AppLanguage,
        sourceLabel: String,
        sourceType: SourceType,
        queryInputText: String
    ): FintechAnalysisReport {
        val json = JSONObject(jsonString)
        val documentTitle = json.optString("documentTitle").ifBlank { "Financial Document" }
        val extractedText = json.optString("extractedText").trim()

        val greenArray = json.optJSONArray("greenFlags")
        val greenFlags = buildList {
            if (greenArray != null) {
                for (i in 0 until greenArray.length()) {
                    val obj = greenArray.optJSONObject(i) ?: continue
                    val title = obj.optString("title").trim()
                    val detail = obj.optString("detail").trim()
                    val ref = obj.optString("clauseReference").trim()
                    if (title.isNotEmpty() || detail.isNotEmpty()) {
                        add(GreenFlagItem(title = title, detail = detail, clauseReference = ref))
                    }
                }
            }
        }

        val redArray = json.optJSONArray("redFlags")
        val redFlags = buildList {
            if (redArray != null) {
                for (i in 0 until redArray.length()) {
                    val obj = redArray.optJSONObject(i) ?: continue
                    val title = obj.optString("title").trim()
                    val detail = obj.optString("detail").trim()
                    val severity = FlagSeverity.fromString(obj.optString("severity"))
                    val ref = obj.optString("clauseReference").trim()
                    if (title.isNotEmpty() || detail.isNotEmpty()) {
                        add(
                            RedFlagItem(
                                title = title,
                                detail = detail,
                                severity = severity,
                                clauseReference = ref
                            )
                        )
                    }
                }
            }
        }

        val summaryArray = json.optJSONArray("threeLineSummary")
        val rawSummaryLines = buildList {
            if (summaryArray != null) {
                for (i in 0 until summaryArray.length()) {
                    val line = summaryArray.optString(i).trim()
                    if (line.isNotEmpty()) add(line)
                }
            }
        }
        val threeLineSummary = rawSummaryLines.take(3)

        return FintechAnalysisReport(
            id = UUID.randomUUID().toString(),
            documentTitle = documentTitle,
            language = language,
            greenFlags = greenFlags,
            redFlags = redFlags,
            threeLineSummary = threeLineSummary,
            sourcePreviewLabel = sourceLabel,
            sourceType = sourceType,
            queryInputText = queryInputText,
            extractedText = extractedText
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
        onFallbackTriggered: () -> Unit,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        onFallbackTriggered()
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }
}
