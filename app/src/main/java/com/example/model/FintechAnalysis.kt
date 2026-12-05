package com.example.model

import android.graphics.Bitmap
import android.net.Uri

enum class AppLanguage(
    val shortLabel: String,
    val displayLabel: String,
    val promptDirective: String
) {
    HINDI(
        shortLabel = "हिन्दी",
        displayLabel = "Hindi (हिन्दी)",
        promptDirective = "Write ALL output fields (documentTitle, greenFlags titles/details, redFlags titles/details, and threeLineSummary) in simple, everyday Hindi using Devanagari script (e.g. 'प्रोसेसिंग फीस', 'लेट फीस', 'ऑटो-डेबिट'). Keep financial numbers/percentages clear."
    ),
    ENGLISH(
        shortLabel = "English",
        displayLabel = "English",
        promptDirective = "Write ALL output fields (documentTitle, greenFlags titles/details, redFlags titles/details, and threeLineSummary) in plain, jargon-free English suited for Indian financial consumers."
    ),
    HINGLISH(
        shortLabel = "Hinglish",
        displayLabel = "Hinglish",
        promptDirective = "Write ALL output fields (documentTitle, greenFlags titles/details, redFlags titles/details, and threeLineSummary) in simple, natural Hinglish (Hindi written in English/Latin script mixed with everyday English financial terms like 'processing fee', 'late fee', 'auto-debit', 'lock-in')."
    );

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.name.equals(code, ignoreCase = true) } ?: HINGLISH
    }
}

enum class SourceType {
    TEXT,
    IMAGE,
    PDF;

    companion object {
        fun fromCode(code: String?): SourceType =
            entries.firstOrNull { it.name.equals(code, ignoreCase = true) } ?: TEXT
    }
}

enum class FlagSeverity {
    HIGH,
    MEDIUM,
    LOW;

    companion object {
        fun fromString(raw: String): FlagSeverity = when (raw.trim().uppercase()) {
            "HIGH" -> HIGH
            "LOW" -> LOW
            else -> MEDIUM
        }
    }
}

data class GreenFlagItem(
    val title: String,
    val detail: String,
    val clauseReference: String
)

data class RedFlagItem(
    val title: String,
    val detail: String,
    val severity: FlagSeverity,
    val clauseReference: String
)

data class FintechAnalysisReport(
    val id: String,
    val documentTitle: String,
    val language: AppLanguage,
    val greenFlags: List<GreenFlagItem>,
    val redFlags: List<RedFlagItem>,
    val threeLineSummary: List<String>,
    val sourcePreviewLabel: String,
    val sourceType: SourceType = SourceType.TEXT,
    val queryInputText: String = "",
    val extractedText: String = "",
    val analyzedAtMillis: Long = System.currentTimeMillis()
)

sealed interface AttachedDocument {
    val uri: Uri
    val fileName: String

    data class ImageAttachment(
        override val uri: Uri,
        override val fileName: String,
        val bitmap: Bitmap
    ) : AttachedDocument

    data class PdfAttachment(
        override val uri: Uri,
        override val fileName: String,
        val bytes: ByteArray
    ) : AttachedDocument {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is PdfAttachment) return false
            return uri == other.uri && fileName == other.fileName && bytes.contentEquals(other.bytes)
        }

        override fun hashCode(): Int {
            var result = uri.hashCode()
            result = 31 * result + fileName.hashCode()
            result = 31 * result + bytes.contentHashCode()
            return result
        }
    }
}

sealed interface AdvisorUiState {
    data object Idle : AdvisorUiState
    data class Analyzing(val statusHint: String) : AdvisorUiState
    data class Success(val report: FintechAnalysisReport) : AdvisorUiState
    data class Error(val message: String) : AdvisorUiState
}
