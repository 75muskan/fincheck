package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DocumentLoadResult
import com.example.data.DocumentReader
import com.example.data.FintechAdvisorRepository
import com.example.data.HistoryRepository
import com.example.data.PreferencesRepository
import com.example.data.local.FinCheckDatabase
import com.example.model.AdvisorUiState
import com.example.model.AppLanguage
import com.example.model.AttachedDocument
import com.example.model.FintechAnalysisReport
import com.example.ui.i18n.stringsForLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "FintechAdvisorVM"
private val PIN_REGEX = Regex("^\\d{4,6}$")

enum class HistoryGateMode {
    CLOSED,
    SETUP_PIN,
    VERIFY_PIN,
    UNLOCKED
}

data class AdvisorScreenState(
    val documentText: String = "",
    val attachment: AttachedDocument? = null,
    val selectedLanguage: AppLanguage = AppLanguage.HINGLISH,
    val uiState: AdvisorUiState = AdvisorUiState.Idle,
    val attachmentError: String? = null,
    val historyReports: List<FintechAnalysisReport> = emptyList(),
    val historySearchQuery: String = "",
    val hasPinConfigured: Boolean = false,
    val historyGateMode: HistoryGateMode = HistoryGateMode.CLOSED,
    val pinError: String? = null
)

class FintechAdvisorViewModel(application: Application) : AndroidViewModel(application) {

    private val aiRepository = FintechAdvisorRepository()
    private val preferencesRepository = PreferencesRepository(application.applicationContext)
    private val historyRepository = HistoryRepository(
        FinCheckDatabase.getInstance(application.applicationContext).historyDao()
    )

    private val _state = MutableStateFlow(AdvisorScreenState())
    val state: StateFlow<AdvisorScreenState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            historyRepository.purgeExpiredEntries()
        }
        viewModelScope.launch {
            preferencesRepository.languageFlow.collect { lang ->
                _state.update { it.copy(selectedLanguage = lang) }
            }
        }
        viewModelScope.launch {
            preferencesRepository.hasPinFlow.collect { hasPin ->
                _state.update { it.copy(hasPinConfigured = hasPin) }
            }
        }
        viewModelScope.launch {
            historyRepository.observeValidHistory().collect { items ->
                _state.update { it.copy(historyReports = items) }
            }
        }
    }

    fun updateDocumentText(newText: String) {
        _state.update {
            it.copy(
                documentText = newText,
                attachmentError = null
            )
        }
    }

    fun selectLanguage(language: AppLanguage) {
        _state.update { it.copy(selectedLanguage = language) }
        viewModelScope.launch {
            preferencesRepository.setLanguage(language)
        }
    }

    fun clearAttachment() {
        _state.update { it.copy(attachment = null, attachmentError = null) }
    }

    fun clearAll() {
        _state.update {
            it.copy(
                documentText = "",
                attachment = null,
                attachmentError = null,
                uiState = AdvisorUiState.Idle
            )
        }
    }

    fun dismissError() {
        _state.update {
            if (it.uiState is AdvisorUiState.Error) {
                it.copy(uiState = AdvisorUiState.Idle)
            } else {
                it
            }
        }
    }

    fun loadUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            _state.update { it.copy(attachmentError = null) }
            when (val result = DocumentReader.loadFromUri(context, uri)) {
                is DocumentLoadResult.LoadedAttachment -> {
                    _state.update {
                        it.copy(attachment = result.attachment, attachmentError = null)
                    }
                }
                is DocumentLoadResult.LoadedText -> {
                    _state.update {
                        it.copy(
                            documentText = result.text,
                            attachment = null,
                            attachmentError = null
                        )
                    }
                }
                is DocumentLoadResult.Failure -> {
                    _state.update { it.copy(attachmentError = result.message) }
                }
            }
        }
    }

    fun analyzeDocument() {
        val current = _state.value
        val strings = stringsForLanguage(current.selectedLanguage)
        val trimmedText = current.documentText.trim()
        val attachment = current.attachment

        if (trimmedText.isEmpty() && attachment == null) {
            _state.update {
                it.copy(uiState = AdvisorUiState.Error(strings.errorEmptyInput))
            }
            return
        }

        val initialHint = if (attachment is AttachedDocument.ImageAttachment) {
            strings.analyzingHintOcr
        } else {
            strings.analyzingHintDefault
        }

        viewModelScope.launch {
            _state.update {
                it.copy(uiState = AdvisorUiState.Analyzing(initialHint))
            }
            try {
                val report = aiRepository.analyzeDocument(
                    documentText = trimmedText,
                    attachment = attachment,
                    language = current.selectedLanguage,
                    onStatusUpdate = { statusKey ->
                        val activeStrings = stringsForLanguage(_state.value.selectedLanguage)
                        val mappedHint = if (statusKey == "backup") {
                            activeStrings.analyzingHintBackup
                        } else {
                            activeStrings.analyzingHintDefault
                        }
                        _state.update { state ->
                            if (state.uiState is AdvisorUiState.Analyzing) {
                                state.copy(uiState = AdvisorUiState.Analyzing(mappedHint))
                            } else {
                                state
                            }
                        }
                    }
                )

                // Automatically save to 30-day Room history
                historyRepository.saveReport(report)

                _state.update { state ->
                    state.copy(uiState = AdvisorUiState.Success(report))
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Document analysis timed out after fallback", e)
                val activeStrings = stringsForLanguage(_state.value.selectedLanguage)
                _state.update {
                    it.copy(uiState = AdvisorUiState.Error(activeStrings.errorTimeout))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Document analysis failed", e)
                val activeStrings = stringsForLanguage(_state.value.selectedLanguage)
                _state.update {
                    it.copy(
                        uiState = AdvisorUiState.Error(
                            e.localizedMessage ?: activeStrings.errorGeneric
                        )
                    )
                }
            }
        }
    }

    // --- PIN-Protected History Flow ---

    fun openHistoryRequested() {
        viewModelScope.launch {
            historyRepository.purgeExpiredEntries()
            _state.update { current ->
                val nextMode = if (current.hasPinConfigured) {
                    HistoryGateMode.VERIFY_PIN
                } else {
                    HistoryGateMode.SETUP_PIN
                }
                current.copy(
                    historyGateMode = nextMode,
                    pinError = null
                )
            }
        }
    }

    fun submitNewPin(pin: String, confirmPin: String) {
        val strings = stringsForLanguage(_state.value.selectedLanguage)
        val trimmedPin = pin.trim()
        val trimmedConfirm = confirmPin.trim()

        if (!PIN_REGEX.matches(trimmedPin)) {
            _state.update { it.copy(pinError = strings.pinErrorFormat) }
            return
        }
        if (trimmedPin != trimmedConfirm) {
            _state.update { it.copy(pinError = strings.pinErrorMismatch) }
            return
        }

        viewModelScope.launch {
            preferencesRepository.savePin(trimmedPin)
            historyRepository.purgeExpiredEntries()
            _state.update {
                it.copy(
                    hasPinConfigured = true,
                    historyGateMode = HistoryGateMode.UNLOCKED,
                    pinError = null
                )
            }
        }
    }

    fun submitUnlockPin(pin: String) {
        val strings = stringsForLanguage(_state.value.selectedLanguage)
        val trimmedPin = pin.trim()
        if (!PIN_REGEX.matches(trimmedPin)) {
            _state.update { it.copy(pinError = strings.pinErrorFormat) }
            return
        }

        viewModelScope.launch {
            val matched = preferencesRepository.verifyPin(trimmedPin)
            if (matched) {
                historyRepository.purgeExpiredEntries()
                _state.update {
                    it.copy(
                        historyGateMode = HistoryGateMode.UNLOCKED,
                        pinError = null
                    )
                }
            } else {
                _state.update { it.copy(pinError = strings.pinErrorIncorrect) }
            }
        }
    }

    fun closeHistory() {
        _state.update {
            it.copy(
                historyGateMode = HistoryGateMode.CLOSED,
                pinError = null,
                historySearchQuery = ""
            )
        }
    }

    fun updateHistorySearchQuery(query: String) {
        _state.update { it.copy(historySearchQuery = query) }
    }

    fun openHistoryReport(report: FintechAnalysisReport) {
        _state.update {
            it.copy(
                uiState = AdvisorUiState.Success(report),
                historyGateMode = HistoryGateMode.CLOSED,
                pinError = null,
                historySearchQuery = ""
            )
        }
    }

    fun deleteHistoryEntry(id: String) {
        viewModelScope.launch {
            historyRepository.deleteEntry(id)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            historyRepository.clearAll()
        }
    }

    fun formatReportForSharing(report: FintechAnalysisReport): String {
        val strings = stringsForLanguage(report.language)
        return buildString {
            appendLine("FinCheck Report — ${report.documentTitle}")
            appendLine("Source: ${report.sourcePreviewLabel}")
            appendLine()
            appendLine("1. ${strings.sectionGreenFlags.uppercase()}")
            if (report.greenFlags.isEmpty()) {
                appendLine("- ${strings.emptyGreenFlags}")
            } else {
                report.greenFlags.forEach { flag ->
                    appendLine("• ${flag.title}: ${flag.detail}")
                    if (flag.clauseReference.isNotBlank()) {
                        appendLine("  [${strings.docRefPrefix} ${flag.clauseReference}]")
                    }
                }
            }
            appendLine()
            appendLine("2. ${strings.sectionRedFlags.uppercase()}")
            if (report.redFlags.isEmpty()) {
                appendLine("- ${strings.emptyRedFlags}")
            } else {
                report.redFlags.forEach { flag ->
                    appendLine("• [${flag.severity}] ${flag.title}: ${flag.detail}")
                    if (flag.clauseReference.isNotBlank()) {
                        appendLine("  [${strings.docRefPrefix} ${flag.clauseReference}]")
                    }
                }
            }
            appendLine()
            appendLine("3. ${strings.sectionThreeLineSummary.uppercase()}")
            report.threeLineSummary.forEachIndexed { idx, line ->
                appendLine("${idx + 1}. $line")
            }
        }
    }
}
