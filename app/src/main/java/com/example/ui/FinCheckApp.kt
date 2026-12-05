package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.model.AdvisorUiState
import com.example.model.AppLanguage
import com.example.model.FintechAnalysisReport
import com.example.ui.components.AdvisorHeroEmptyCard
import com.example.ui.components.AnalysisReportView
import com.example.ui.components.AnalyzingStateCard
import com.example.ui.components.DocumentInputCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.HistoryOverlayScreen
import com.example.ui.components.PinSetupDialog
import com.example.ui.components.PinUnlockDialog
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.i18n.stringsForLanguage
import com.example.viewmodel.AdvisorScreenState
import com.example.viewmodel.FintechAdvisorViewModel
import com.example.viewmodel.HistoryGateMode
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinCheckApp(
    viewModel: FintechAdvisorViewModel = viewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val appStrings = remember(state.selectedLanguage) {
        stringsForLanguage(state.selectedLanguage)
    }

    CompositionLocalProvider(LocalAppStrings provides appStrings) {
        val context = LocalContext.current
        val snackbarHostState = remember { SnackbarHostState() }
        val coroutineScope = rememberCoroutineScope()
        var languageMenuExpanded by remember { mutableStateOf(false) }

        // Zero-permission Photo Picker for document screenshots / photos (JPG, PNG, etc.)
        val photoPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia()
        ) { uri ->
            if (uri != null) {
                viewModel.loadUri(context, uri)
            }
        }

        // Zero-permission SAF picker supporting PDF, TXT, and JPG/PNG images from Files/Drive
        val documentPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri != null) {
                viewModel.loadUri(context, uri)
            }
        }

        fun launchImagePickerSafely() {
            try {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            } catch (_: Exception) {
                // Fallback to zero-permission SAF image picker if Photo Picker intent isn't present
                documentPickerLauncher.launch(arrayOf("image/*"))
            }
        }

        fun launchFilePicker() {
            documentPickerLauncher.launch(
                arrayOf("application/pdf", "text/plain", "image/*")
            )
        }

        fun pasteFromClipboard() {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val clipText = clipboard?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
            if (!clipText.isNullOrBlank()) {
                viewModel.updateDocumentText(clipText)
            } else {
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(appStrings.clipboardEmpty)
                }
            }
        }

        fun copyReport(report: FintechAnalysisReport) {
            val formatted = viewModel.formatReportForSharing(report)
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("FinCheck Report", formatted))
            coroutineScope.launch {
                snackbarHostState.showSnackbar(appStrings.reportCopied)
            }
        }

        fun shareReport(report: FintechAnalysisReport) {
            val formatted = viewModel.formatReportForSharing(report)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "FinCheck Report: ${report.documentTitle}")
                putExtra(Intent.EXTRA_TEXT, formatted)
            }
            context.startActivity(Intent.createChooser(shareIntent, appStrings.actionShare))
        }

        // PIN Gate Dialogs when opening History
        when (state.historyGateMode) {
            HistoryGateMode.SETUP_PIN -> {
                PinSetupDialog(
                    errorMessage = state.pinError,
                    onSavePin = viewModel::submitNewPin,
                    onDismiss = viewModel::closeHistory
                )
            }
            HistoryGateMode.VERIFY_PIN -> {
                PinUnlockDialog(
                    errorMessage = state.pinError,
                    onVerifyPin = viewModel::submitUnlockPin,
                    onDismiss = viewModel::closeHistory
                )
            }
            else -> Unit
        }

        if (state.historyGateMode == HistoryGateMode.UNLOCKED) {
            HistoryOverlayScreen(
                reports = state.historyReports,
                searchQuery = state.historySearchQuery,
                onSearchQueryChange = viewModel::updateHistorySearchQuery,
                onSelectReport = viewModel::openHistoryReport,
                onDeleteReport = viewModel::deleteHistoryEntry,
                onClearAll = viewModel::clearAllHistory,
                onLockAndClose = viewModel::closeHistory
            )
            return@CompositionLocalProvider
        }

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.96f),
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_fincheck_icon_fg),
                                contentDescription = stringResource(R.string.cd_app_emblem),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            Column {
                                Text(
                                    text = appStrings.appName,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1
                                )
                                Text(
                                    text = appStrings.appSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    actions = {
                        // Global Language Selector (Strictly 3 options: Hindi, English, Hinglish)
                        Box {
                            OutlinedButton(
                                onClick = { languageMenuExpanded = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .height(40.dp)
                                    .testTag("global_language_selector")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Translate,
                                    contentDescription = appStrings.languageMenuTitle,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = state.selectedLanguage.shortLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }

                            DropdownMenu(
                                expanded = languageMenuExpanded,
                                onDismissRequest = { languageMenuExpanded = false },
                                modifier = Modifier.testTag("global_language_menu")
                            ) {
                                AppLanguage.entries.forEach { lang ->
                                    val isSelected = lang == state.selectedLanguage
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = lang.displayLabel,
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        },
                                        trailingIcon = if (isSelected) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        } else {
                                            null
                                        },
                                        onClick = {
                                            viewModel.selectLanguage(lang)
                                            languageMenuExpanded = false
                                        },
                                        modifier = Modifier.testTag("language_option_${lang.name.lowercase()}")
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                )
            }
        ) { innerPadding ->
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.background,
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                            )
                        )
                    )
                    .padding(innerPadding)
            ) {
                val isExpandedLayout = maxWidth >= 840.dp

                if (isExpandedLayout) {
                    ExpandedTwoPaneContent(
                        state = state,
                        viewModel = viewModel,
                        onOpenHistory = viewModel::openHistoryRequested,
                        onPasteFromClipboard = ::pasteFromClipboard,
                        onPickFileOrPdf = ::launchFilePicker,
                        onPickPhoto = ::launchImagePickerSafely,
                        onCopyReport = ::copyReport,
                        onShareReport = ::shareReport
                    )
                } else {
                    CompactSingleColumnContent(
                        state = state,
                        viewModel = viewModel,
                        onOpenHistory = viewModel::openHistoryRequested,
                        onPasteFromClipboard = ::pasteFromClipboard,
                        onPickFileOrPdf = ::launchFilePicker,
                        onPickPhoto = ::launchImagePickerSafely,
                        onCopyReport = ::copyReport,
                        onShareReport = ::shareReport
                    )
                }
            }
        }
    }
}

@Composable
private fun ViewHistoryActionBar(
    historyCount: Int,
    onOpenHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current

    FilledTonalButton(
        onClick = onOpenHistory,
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("view_history_button"),
        shape = MaterialTheme.shapes.medium
    ) {
        Icon(
            imageVector = Icons.Rounded.History,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = strings.viewHistoryButton,
            style = MaterialTheme.typography.labelLarge
        )
        if (historyCount > 0) {
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.primary
            ) {
                Text(
                    text = historyCount.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun CompactSingleColumnContent(
    state: AdvisorScreenState,
    viewModel: FintechAdvisorViewModel,
    onOpenHistory: () -> Unit,
    onPasteFromClipboard: () -> Unit,
    onPickFileOrPdf: () -> Unit,
    onPickPhoto: () -> Unit,
    onCopyReport: (FintechAnalysisReport) -> Unit,
    onShareReport: (FintechAnalysisReport) -> Unit
) {
    val listState = rememberLazyListState()

    LaunchedEffect(state.uiState) {
        if (state.uiState is AdvisorUiState.Success || state.uiState is AdvisorUiState.Analyzing) {
            listState.animateScrollToItem(index = 1)
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .widthIn(max = 660.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "input_card") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ViewHistoryActionBar(
                        historyCount = state.historyReports.size,
                        onOpenHistory = onOpenHistory
                    )

                    DocumentInputCard(
                        documentText = state.documentText,
                        attachment = state.attachment,
                        attachmentError = state.attachmentError,
                        isAnalyzing = state.uiState is AdvisorUiState.Analyzing,
                        onTextChange = viewModel::updateDocumentText,
                        onPasteFromClipboard = onPasteFromClipboard,
                        onClearAll = viewModel::clearAll,
                        onClearAttachment = viewModel::clearAttachment,
                        onPickFileOrPdf = onPickFileOrPdf,
                        onPickPhoto = onPickPhoto,
                        onAnalyzeClick = viewModel::analyzeDocument
                    )
                }
            }

            item(key = "result_pane") {
                ResultPaneContent(
                    uiState = state.uiState,
                    onRetry = viewModel::analyzeDocument,
                    onDismissError = viewModel::dismissError,
                    onCopyReport = onCopyReport,
                    onShareReport = onShareReport
                )
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun ExpandedTwoPaneContent(
    state: AdvisorScreenState,
    viewModel: FintechAdvisorViewModel,
    onOpenHistory: () -> Unit,
    onPasteFromClipboard: () -> Unit,
    onPickFileOrPdf: () -> Unit,
    onPickPhoto: () -> Unit,
    onCopyReport: (FintechAnalysisReport) -> Unit,
    onShareReport: (FintechAnalysisReport) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(0.46f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ViewHistoryActionBar(
                historyCount = state.historyReports.size,
                onOpenHistory = onOpenHistory
            )

            DocumentInputCard(
                documentText = state.documentText,
                attachment = state.attachment,
                attachmentError = state.attachmentError,
                isAnalyzing = state.uiState is AdvisorUiState.Analyzing,
                onTextChange = viewModel::updateDocumentText,
                onPasteFromClipboard = onPasteFromClipboard,
                onClearAll = viewModel::clearAll,
                onClearAttachment = viewModel::clearAttachment,
                onPickFileOrPdf = onPickFileOrPdf,
                onPickPhoto = onPickPhoto,
                onAnalyzeClick = viewModel::analyzeDocument
            )
        }

        Column(
            modifier = Modifier
                .weight(0.54f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ResultPaneContent(
                uiState = state.uiState,
                onRetry = viewModel::analyzeDocument,
                onDismissError = viewModel::dismissError,
                onCopyReport = onCopyReport,
                onShareReport = onShareReport
            )
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ResultPaneContent(
    uiState: AdvisorUiState,
    onRetry: () -> Unit,
    onDismissError: () -> Unit,
    onCopyReport: (FintechAnalysisReport) -> Unit,
    onShareReport: (FintechAnalysisReport) -> Unit
) {
    when (uiState) {
        AdvisorUiState.Idle -> AdvisorHeroEmptyCard()
        is AdvisorUiState.Analyzing -> AnalyzingStateCard(statusHint = uiState.statusHint)
        is AdvisorUiState.Error -> ErrorStateCard(
            message = uiState.message,
            onRetry = onRetry,
            onDismiss = onDismissError
        )
        is AdvisorUiState.Success -> AnalysisReportView(
            report = uiState.report,
            onCopyReport = { onCopyReport(uiState.report) },
            onShareReport = { onShareReport(uiState.report) }
        )
    }
}
