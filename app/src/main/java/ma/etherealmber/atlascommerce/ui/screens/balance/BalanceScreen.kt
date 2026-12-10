package ma.etherealmber.atlascommerce.ui.screens.balance

import ma.etherealmber.atlascommerce.ui.components.rememberApiRefreshAction

import ma.etherealmber.atlascommerce.ui.i18n.atlasText
import android.content.ClipData
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.lazy.items
import ma.etherealmber.atlascommerce.ui.icons.AtlasIcons as Icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ma.etherealmber.atlascommerce.core.AppLanguage
import ma.etherealmber.atlascommerce.core.net.ApiResult
import ma.etherealmber.atlascommerce.data.model.CreateFinanceEntryRequest
import ma.etherealmber.atlascommerce.data.model.FinancePeriodDto
import ma.etherealmber.atlascommerce.data.model.FinanceOutstandingDocumentDto
import ma.etherealmber.atlascommerce.data.model.FinanceStatementRowDto
import ma.etherealmber.atlascommerce.ui.components.LocalAtlasFloatingDockPadding
import ma.etherealmber.atlascommerce.ui.components.LocalAtlasFloatingTopBarPadding
import ma.etherealmber.atlascommerce.ui.theme.Atlas
import ma.etherealmber.atlascommerce.ui.i18n.atlasMoney
import ma.etherealmber.atlascommerce.ui.i18n.atlasLocale
import ma.etherealmber.atlascommerce.ui.i18n.atlasShortDate
import ma.etherealmber.atlascommerce.ui.i18n.atlasNotice
import ma.etherealmber.atlascommerce.ui.i18n.LocalAtlasLanguage
import ma.etherealmber.atlascommerce.ui.components.AtlasCard
import ma.etherealmber.atlascommerce.ui.components.AtlasShimmer
import ma.etherealmber.atlascommerce.ui.components.AtlasSkeletonBlock
import ma.etherealmber.atlascommerce.ui.components.AtlasRefreshStatusShimmer
import ma.etherealmber.atlascommerce.ui.screens.agent.AgentNavigationSuggestion
import ma.etherealmber.atlascommerce.ui.components.FinancePdfViewerDialog
import ma.etherealmber.atlascommerce.ui.components.FinanceReportSelection
import ma.etherealmber.atlascommerce.ui.components.FinanceReportSelectionDialog
import ma.etherealmber.atlascommerce.ui.components.NativeFinanceReportDialog
import java.io.File
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

private enum class BalanceSection { MOVEMENTS, CLIENTS, REPORTS }
private enum class BalanceSummaryLayout { PHONE, TABLET, WIDE }

@Composable
private fun BalanceDataLoading(
    section: BalanceSection,
    state: BalanceViewModel.UiState,
    compact: Boolean,
    narrowFilters: Boolean,
    movementRowsToShow: Int,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AtlasShimmer {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (section) {
                    BalanceSection.MOVEMENTS -> {
                        if (state.periodBreakdown != null) {
                            BalanceCashBreakdownSkeleton(compact)
                        } else state.periodBreakdownError?.let { detailError ->
                            Text(
                                atlasText(
                                    "Ventilation caisse/banque indisponible sur ce serveur. Les soldes détaillés ne sont pas estimés. ${detailError.take(100)}",
                                    "Cash/bank breakdown is unavailable on this server. Detailed balances are not estimated. ${detailError.take(100)}",
                                    "تفصيل الصندوق والبنك غير متاح على هذا الخادم. لم يتم تقدير الأرصدة التفصيلية. ${detailError.take(100)}",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        BalanceSummarySkeleton(compact)
                        if (state.finance != null) {
                            BalanceFlowSkeleton(
                                compact = compact,
                                expenseRows = state.periodBreakdown?.expenseCategories?.size?.coerceAtLeast(1) ?: 4,
                            )
                            BalanceReconciliationSkeleton()
                        }
                        BalanceMovementFiltersSkeleton(narrowFilters)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            AtlasSkeletonBlock(Modifier.fillMaxWidth(0.44f).height(18.dp))
                            AtlasSkeletonBlock(Modifier.fillMaxWidth(0.72f).height(14.dp))
                        }
                        repeat(movementRowsToShow) { BalanceStatementRowSkeleton() }
                    }
                    BalanceSection.CLIENTS -> {
                        BalanceSummaryAmountSkeleton(subtitle = true)
                        if (state.finance?.receivables?.documents.isNullOrEmpty()) BalanceEmptyPanelSkeleton()
                        else repeat(state.finance?.receivables?.documents?.size ?: 0) { BalanceReceivableSkeleton() }
                        AtlasSkeletonBlock(Modifier.fillMaxWidth(0.48f).height(22.dp))
                        BalanceSummaryAmountSkeleton(subtitle = true)
                        if (state.finance?.payables?.documents.isNullOrEmpty()) BalanceEmptyPanelSkeleton()
                        else repeat(state.finance?.payables?.documents?.size ?: 0) { BalanceReceivableSkeleton() }
                        BalanceSummaryAmountSkeleton(subtitle = true)
                    }
                    BalanceSection.REPORTS -> {
                        AtlasSkeletonBlock(Modifier.fillMaxWidth(0.52f).height(22.dp))
                        BalanceReportActionSkeleton()
                        BalanceReportActionSkeleton()
                        AtlasSkeletonBlock(Modifier.fillMaxWidth(0.94f).height(14.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun BalanceSummarySkeleton(compact: Boolean) {
    if (compact) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BalanceClosingSkeleton(Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BalanceSummaryAmountSkeleton(Modifier.weight(1f))
                BalanceSummaryAmountSkeleton(Modifier.weight(1f))
            }
            BalanceSummaryAmountSkeleton(Modifier.fillMaxWidth())
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BalanceClosingSkeleton(Modifier.weight(1.25f))
            BalanceSummaryAmountSkeleton(Modifier.weight(1f))
            BalanceSummaryAmountSkeleton(Modifier.weight(1f))
            BalanceSummaryAmountSkeleton(Modifier.weight(1f))
        }
    }
}

@Composable
private fun BalanceClosingSkeleton(modifier: Modifier = Modifier) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), border = financeCardBorder()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AtlasSkeletonBlock(Modifier.size(24.dp), CircleShape)
                AtlasSkeletonBlock(Modifier.fillMaxWidth(0.72f).height(14.dp))
            }
            AtlasSkeletonBlock(Modifier.fillMaxWidth(0.86f).height(28.dp))
            AtlasSkeletonBlock(Modifier.fillMaxWidth(0.78f).height(14.dp))
        }
    }
}

@Composable
private fun BalanceSummaryAmountSkeleton(
    modifier: Modifier = Modifier,
    subtitle: Boolean = false,
) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), border = financeCardBorder()) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AtlasSkeletonBlock(Modifier.size(22.dp), CircleShape)
                AtlasSkeletonBlock(Modifier.fillMaxWidth(0.7f).height(14.dp))
            }
            AtlasSkeletonBlock(Modifier.fillMaxWidth(0.84f).height(20.dp))
            if (subtitle) AtlasSkeletonBlock(Modifier.fillMaxWidth(0.92f).height(14.dp))
        }
    }
}

@Composable
private fun BalanceCashBreakdownSkeleton(compact: Boolean) {
    if (compact) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BalanceCashBankRowSkeleton(count = 2, owners = false)
            BalanceCashBankRowSkeleton(count = 2, owners = true)
        }
    } else BalanceCashBankRowSkeleton(count = 4, owners = false, mixed = true)
}

@Composable
private fun BalanceCashBankRowSkeleton(count: Int, owners: Boolean, mixed: Boolean = false) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(count) { index ->
            val ownerCard = owners || (mixed && index >= 2)
            Card(
                modifier = Modifier.weight(1f),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = financeCardBorder(),
            ) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(if (ownerCard) 5.dp else 4.dp)) {
                    AtlasSkeletonBlock(Modifier.fillMaxWidth(0.56f).height(14.dp))
                    AtlasSkeletonBlock(Modifier.fillMaxWidth(0.9f).height(if (ownerCard) 18.dp else 14.dp))
                    AtlasSkeletonBlock(Modifier.fillMaxWidth(if (index % 2 == 0) 0.7f else 0.8f).height(14.dp))
                    if (!ownerCard) AtlasSkeletonBlock(Modifier.fillMaxWidth(0.76f).height(18.dp))
                }
            }
        }
    }
}

@Composable
private fun BalanceFlowSkeleton(compact: Boolean, expenseRows: Int) {
    if (compact) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BalanceFlowCardSkeleton(expenseRows)
            BalanceFlowCardSkeleton(2)
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) { BalanceFlowCardSkeleton(expenseRows) }
            Box(Modifier.weight(1f)) { BalanceFlowCardSkeleton(2) }
        }
    }
}

@Composable
private fun BalanceFlowCardSkeleton(rows: Int) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = financeCardBorder(),
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AtlasSkeletonBlock(Modifier.fillMaxWidth(0.72f).height(18.dp))
            repeat(rows) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        AtlasSkeletonBlock(Modifier.weight(1f).height(14.dp))
                        AtlasSkeletonBlock(Modifier.width(72.dp).height(14.dp))
                    }
                    AtlasSkeletonBlock(Modifier.fillMaxWidth().height(6.dp), RoundedCornerShape(99.dp))
                }
            }
        }
    }
}

@Composable
private fun BalanceReconciliationSkeleton() {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), border = financeCardBorder()) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AtlasSkeletonBlock(Modifier.fillMaxWidth(0.58f).height(18.dp))
                AtlasSkeletonBlock(Modifier.fillMaxWidth(0.74f).height(14.dp))
            }
            AtlasSkeletonBlock(Modifier.size(24.dp), CircleShape)
        }
    }
}

@Composable
private fun BalanceMovementFiltersSkeleton(narrow: Boolean) {
    if (narrow) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BalanceFilterFieldSkeleton(Modifier.fillMaxWidth())
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                AtlasSkeletonBlock(Modifier.fillMaxWidth(0.34f).height(14.dp))
                AtlasSkeletonBlock(Modifier.fillMaxWidth().height(56.dp), RoundedCornerShape(10.dp))
            }
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            BalanceFilterFieldSkeleton(Modifier.weight(1f))
            Column(Modifier.weight(1.4f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                AtlasSkeletonBlock(Modifier.fillMaxWidth(0.34f).height(14.dp))
                AtlasSkeletonBlock(Modifier.fillMaxWidth().height(56.dp), RoundedCornerShape(10.dp))
            }
        }
    }
}

@Composable
private fun BalanceFilterFieldSkeleton(modifier: Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        AtlasSkeletonBlock(Modifier.fillMaxWidth(0.36f).height(14.dp))
        AtlasSkeletonBlock(Modifier.fillMaxWidth().height(48.dp), RoundedCornerShape(10.dp))
    }
}

@Composable
private fun BalanceStatementRowSkeleton() {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), border = financeCardBorder()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AtlasSkeletonBlock(Modifier.fillMaxWidth(0.74f).height(18.dp))
                AtlasSkeletonBlock(Modifier.fillMaxWidth(0.94f).height(14.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                AtlasSkeletonBlock(Modifier.width(92.dp).height(18.dp))
                AtlasSkeletonBlock(Modifier.width(110.dp).height(14.dp))
            }
        }
    }
}

@Composable
private fun BalanceEmptyPanelSkeleton() {
    AtlasSkeletonBlock(Modifier.fillMaxWidth().height(58.dp), MaterialTheme.shapes.medium)
}

@Composable
private fun BalanceReceivableSkeleton() {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), border = financeCardBorder()) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                AtlasSkeletonBlock(Modifier.weight(1f).height(18.dp))
                AtlasSkeletonBlock(Modifier.width(76.dp).height(20.dp), MaterialTheme.shapes.extraSmall)
            }
            AtlasSkeletonBlock(Modifier.fillMaxWidth(0.84f).height(14.dp))
            AtlasSkeletonBlock(Modifier.fillMaxWidth(0.66f).height(14.dp))
        }
    }
}

@Composable
private fun BalanceReportActionSkeleton() {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), border = financeCardBorder()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AtlasSkeletonBlock(Modifier.size(24.dp), CircleShape)
                AtlasSkeletonBlock(Modifier.fillMaxWidth(0.62f).height(18.dp))
            }
            AtlasSkeletonBlock(Modifier.fillMaxWidth(0.95f).height(14.dp))
            AtlasSkeletonBlock(Modifier.fillMaxWidth(0.82f).height(14.dp))
            AtlasSkeletonBlock(Modifier.fillMaxWidth().height(48.dp), RoundedCornerShape(12.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BalanceScreen(
    onToast: (String) -> Unit,
    requestedReport: AgentNavigationSuggestion? = null,
    onReportRequestHandled: () -> Unit = {},
    viewModel: BalanceViewModel = hiltViewModel(),
) {
    val dockPadding = LocalAtlasFloatingDockPadding.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val refreshBalance = rememberApiRefreshAction(
        key = "finance-balance",
        cooldownMs = 30_000L,
        onRefresh = viewModel::refresh,
        onCooldownMessage = onToast,
    )
    val appLanguage = LocalAtlasLanguage.current
    val context = LocalContext.current
    val copyPdfSavedMessage = atlasText("Copie PDF enregistrée.", "PDF copy saved.", "تم حفظ نسخة PDF.")
    val savePdfFailedMessage = atlasText("Impossible d'enregistrer le PDF.", "Could not save the PDF.", "تعذّر حفظ PDF.")
    val sharePdfFailedMessage = atlasText("Impossible de partager le PDF.", "Could not share the PDF.", "تعذّرت مشاركة PDF.")
    val reportDeletedMessage = atlasText("Rapport temporaire supprimé.", "Temporary report deleted.", "تم حذف التقرير المؤقت.")
    val entrySavedMessage = atlasText("Écriture enregistrée dans la balance.", "Entry saved to the balance.", "تم حفظ القيد في الرصيد.")
    val reportDownloadedMessage = atlasText("PDF téléchargé et ouvert dans Atlas.", "PDF downloaded and opened in Atlas.", "تم تنزيل PDF وفتحه في Atlas.")
    val chooserTitle = atlasText("Partager le rapport PDF", "Share PDF report", "مشاركة تقرير PDF")
    var section by remember { mutableStateOf(BalanceSection.MOVEMENTS) }
    var pdfViewerFile by remember { mutableStateOf<File?>(null) }
    var pendingPdfFile by remember { mutableStateOf<File?>(null) }
    var showNativeFinanceReport by remember { mutableStateOf(false) }
    var reportSelection by remember { mutableStateOf(FinanceReportSelection()) }
    var showReportSelection by remember { mutableStateOf(false) }
    var showEntryDialog by remember { mutableStateOf(false) }
    var entryMenuExpanded by remember { mutableStateOf(false) }
    var pendingExpenseDelete by remember { mutableStateOf<FinanceStatementRowDto?>(null) }
    var expenseDeletePassword by remember { mutableStateOf("") }
    var entryKind by remember { mutableStateOf(EntryKind.EXPENSE) }
    var movementFilter by remember { mutableStateOf("Toutes les écritures") }
    var movementSearch by remember { mutableStateOf("") }
    val visibleMovementRows = remember(state.rows, movementFilter, movementSearch) {
        state.rows.filter { row ->
            val matchesFilter = when (movementFilter) {
                "Entrées" -> row.credit > 0.0
                "Sorties" -> row.debit > 0.0
                "Dépenses" -> row.type.equals("expense", ignoreCase = true)
                else -> true
            }
            val term = movementSearch.trim()
            matchesFilter && (term.isBlank() || listOf(row.label, row.ref, row.type, row.ts).any { it.contains(term, ignoreCase = true) })
        }
    }

    LaunchedEffect(requestedReport) {
        val request = requestedReport ?: return@LaunchedEffect
        reportSelection = if (request.fromDate != null && request.toDate != null) {
            FinanceReportSelection(period = "custom", from = request.fromDate, to = request.toDate)
        } else {
            FinanceReportSelection()
        }
        section = BalanceSection.REPORTS
        showReportSelection = true
        onReportRequestHandled()
    }

    val savePdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val file = pendingPdfFile
        if (uri != null && file != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri, "wt")?.use { out -> file.inputStream().buffered().use { it.copyTo(out) } }
                    ?: error("Impossible d'écrire le PDF sélectionné.")
            }.onSuccess { onToast(copyPdfSavedMessage) }
                .onFailure { onToast(savePdfFailedMessage) }
        }
        pendingPdfFile = null
    }

    if (showReportSelection) {
        FinanceReportSelectionDialog(
            initial = reportSelection,
            onDismiss = { showReportSelection = false },
            onGenerate = { selection ->
                reportSelection = selection
                showReportSelection = false
                showNativeFinanceReport = true
            },
        )
    }

    if (showNativeFinanceReport) {
        NativeFinanceReportDialog(
            selection = reportSelection,
            onDismiss = { showNativeFinanceReport = false },
            fallbackCurrency = state.finance?.currency ?: "MAD",
        )
    }
    pdfViewerFile?.let { file ->
        FinancePdfViewerDialog(
            file = file,
            onDismiss = { pdfViewerFile = null },
            onShare = {
                runCatching {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/pdf"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        clipData = ClipData.newUri(context.contentResolver, file.name, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(intent, chooserTitle))
                }.onFailure { onToast(sharePdfFailedMessage) }
            },
            onSave = {
                pendingPdfFile = file
                savePdfLauncher.launch(file.name)
            },
            onDelete = {
                file.delete()
                pdfViewerFile = null
                onToast(reportDeletedMessage)
            },
        )
    }

    if (showEntryDialog && state.isAdmin) {
        NewEntryDialog(
            initialKind = entryKind,
            saving = state.savingEntry,
            onDismiss = { if (!state.savingEntry) showEntryDialog = false },
            onSave = { request ->
                viewModel.createEntry(request) { result ->
                    when (result) {
                        is ApiResult.Success -> {
                            showEntryDialog = false
                            onToast(entrySavedMessage)
                        }
                        is ApiResult.Failure -> onToast(result.message)
                    }
                }
            },
        )
    }

    pendingExpenseDelete?.let { row ->
        AlertDialog(
            onDismissRequest = { if (row.id !in state.deletingExpenseIds) { pendingExpenseDelete = null; expenseDeletePassword = "" } },
            title = { Text(atlasText("Supprimer cette écriture ?", "Delete this entry?", "حذف هذا القيد؟")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(atlasText(
                        "L’écriture « ${row.label} » sera retirée du relevé. La facture ou le reçu lié ne sera pas supprimé.",
                        "“${row.label}” will be removed from the statement. Any linked invoice or receipt will remain.",
                        "سيتم حذف القيد «${row.label}» من الكشف. لن يتم حذف الفاتورة أو الإيصال المرتبط.",
                    ))
                    OutlinedTextField(
                        value = expenseDeletePassword,
                        onValueChange = { expenseDeletePassword = it },
                        label = { Text(atlasText("Mot de passe administrateur", "Administrator password", "كلمة مرور المسؤول")) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        enabled = row.id !in state.deletingExpenseIds,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = expenseDeletePassword.isNotBlank() && row.id !in state.deletingExpenseIds,
                    onClick = {
                        viewModel.deleteExpense(row.id, expenseDeletePassword) { result ->
                            when (result) {
                                is ApiResult.Success -> {
                                    pendingExpenseDelete = null
                                    expenseDeletePassword = ""
                                    onToast(result.data)
                                }
                                is ApiResult.Failure -> onToast(result.message)
                            }
                        }
                    },
                ) {
                    if (row.id in state.deletingExpenseIds) CircularProgressIndicator(Modifier.width(18.dp), strokeWidth = 2.dp)
                    else Text(atlasText("Supprimer", "Delete", "حذف"))
                }
            },
            dismissButton = { TextButton(onClick = { pendingExpenseDelete = null; expenseDeletePassword = "" }, enabled = row.id !in state.deletingExpenseIds) { Text(atlasText("Annuler", "Cancel", "إلغاء")) } },
        )
    }

    if (!state.isAdmin) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(atlasText("Les soldes et relevés financiers sont réservés aux rôles owner/admin."), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val maxContentWidth = if (maxWidth >= 900.dp) 1180.dp else 820.dp
        LazyColumn(
            modifier = Modifier.widthIn(max = maxContentWidth).fillMaxSize().align(Alignment.TopCenter),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = if (maxWidth >= 600.dp) 24.dp else 16.dp,
                end = if (maxWidth >= 600.dp) 24.dp else 16.dp,
                top = 12.dp,
                bottom = 12.dp + dockPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "balance-heading") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(
                        start = 8.dp,
                        end = 4.dp,
                        top = 10.dp + LocalAtlasFloatingTopBarPadding.current, // zero in the tablet rail layout
                        bottom = 8.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val compactHeading = maxWidth < 400.dp
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    atlasText("Trésorerie", "Cash flow", "الخزينة"),
                                    style = if (compactHeading) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    atlasText(
                                        "Soldes et mouvements de la période",
                                        "Balances and activity for this period",
                                        "الأرصدة والحركات لهذه الفترة",
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Button(
                                onClick = {
                                    entryKind = EntryKind.EXPENSE
                                    showEntryDialog = true
                                },
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    atlasText("Dépense", "Expense", "مصروف"),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Box {
                                IconButton(
                                    onClick = { entryMenuExpanded = true },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        Icons.Outlined.MoreVert,
                                        contentDescription = atlasText("Autres types d’écriture", "More entry types", "أنواع قيود أخرى"),
                                    )
                                }
                                DropdownMenu(
                                    expanded = entryMenuExpanded,
                                    onDismissRequest = { entryMenuExpanded = false },
                                ) {
                                    EntryKind.entries.filterNot { it == EntryKind.EXPENSE }.forEach { kind ->
                                        DropdownMenuItem(
                                            text = { Text(atlasText(kind.quickLabel, kind.quickEnglish, kind.quickArabic)) },
                                            leadingIcon = { Icon(kind.icon, contentDescription = null) },
                                            onClick = {
                                                entryMenuExpanded = false
                                                entryKind = kind
                                                showEntryDialog = true
                                            },
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = refreshBalance,
                                enabled = !state.refreshing,
                                modifier = Modifier.size(48.dp),
                            ) {
                                if (state.refreshing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                else Icon(Icons.Outlined.Refresh, contentDescription = atlasText("Actualiser les soldes"), modifier = Modifier.size(22.dp))
                            }
                        }
                    }
                    MonthSelector(
                        selectedPeriod = state.selectedPeriod,
                        onSelect = viewModel::selectPeriod,
                    )
                }
            }
            stickyHeader(key = "balance-sections") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                ) {
                    TabRow(selectedTabIndex = section.ordinal) {
                        BalanceSection.entries.forEach { tab ->
                            Tab(
                                selected = section == tab,
                                onClick = { section = tab },
                                text = { Text(when (tab) { BalanceSection.MOVEMENTS -> atlasText("Mouvements", "Transactions", "الحركات"); BalanceSection.CLIENTS -> atlasText("Comptes", "Accounts", "الحسابات"); BalanceSection.REPORTS -> atlasText("Rapports", "Reports", "التقارير") }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            )
                        }
                    }
                }
            }
            if (state.error != null) {
                item(key = "balance-error") {
                    Text(atlasNotice(state.error.orEmpty(), appLanguage), modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
                val hasBalanceSnapshot = state.finance != null || state.statement != null || state.periodBreakdown != null || state.rows.isNotEmpty()
                if ((state.loading || state.refreshing) && !hasBalanceSnapshot) {
                    item(key = "balance_loading") {
                        BalanceDataLoading(
                            section = section,
                            state = state,
                            compact = maxWidth < 600.dp,
                            narrowFilters = maxWidth < 480.dp,
                            movementRowsToShow = visibleMovementRows.size.coerceAtLeast(if (state.rows.isEmpty()) 3 else 0),
                        )
                    }
                } else {
                    if (state.loading || state.refreshing) {
                        item(key = "balance_refreshing") {
                            AtlasRefreshStatusShimmer(
                                label = atlasText("Actualisation des données…", "Refreshing financial data…", "جارٍ تحديث البيانات المالية…"),
                            )
                        }
                    }
                    when (section) {
                    BalanceSection.MOVEMENTS -> {
                        val finance = state.finance
                        if (finance != null) {
                            item(key = "balance-summary") {
                                BalanceSummary(
                                    opening = finance.openingBalance,
                                    closing = finance.closingBalance,
                                    income = finance.salesReceived,
                                    outflows = finance.expenses + finance.payrollPaid + finance.supplierPaid,
                                    currency = finance.currency,
                                    layout = when {
                                        maxWidth < 600.dp -> BalanceSummaryLayout.PHONE
                                        maxWidth < 900.dp -> BalanceSummaryLayout.TABLET
                                        else -> BalanceSummaryLayout.WIDE
                                    },
                                )
                            }
                        }
                        state.periodBreakdown?.let { periodData ->
                            item(key = "cash-bank-summary") {
                                CashBankDashboard(periodData, finance?.currency ?: periodData.currency)
                            }
                        } ?: state.periodBreakdownError?.let { detailError ->
                            item(key = "cash-bank-unavailable") {
                                Text(
                                    atlasText(
                                        "Ventilation caisse/banque indisponible sur ce serveur. Les soldes détaillés ne sont pas estimés. ${detailError.take(100)}",
                                        "Cash/bank breakdown is unavailable on this server. Detailed balances are not estimated. ${detailError.take(100)}",
                                        "تفصيل الصندوق والبنك غير متاح على هذا الخادم. لم يتم تقدير الأرصدة التفصيلية. ${detailError.take(100)}",
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (finance != null) {
                            item(key = "flow-panels") {
                                val breakdown = state.periodBreakdown
                                val outflows = if (breakdown != null) {
                                    breakdown.expenseCategories.map { it.category to it.total }.ifEmpty { listOf(atlasText("Aucune dépense", "No expenses", "لا توجد مصروفات") to 0.0) }
                                } else {
                                    listOf(atlasText("Dépenses") to finance.expenses, atlasText("Fournisseurs") to finance.supplierPaid, atlasText("Paie") to finance.payrollPaid, atlasText("Remboursements", "Refunds", "المبالغ المستردة") to finance.refunds)
                                }
                                val incomingTotal = breakdown?.inflows?.total ?: state.statement?.totals?.credits ?: 0.0
                                val outgoingTotal = breakdown?.outflows?.total ?: state.statement?.totals?.debits ?: 0.0
                                val categoryTitle = if (breakdown != null) atlasText("Dépenses par catégorie", "Expenses by category", "المصروفات حسب الفئة") else atlasText("Sorties par type", "Expenses by type", "المصروفات حسب النوع")
                                if (maxWidth < 600.dp) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        FinanceFlowCard(
                                            categoryTitle,
                                            outflows.map { (label, amount) -> Triple(label, amount, Atlas.palette.chartExpense) },
                                            finance.currency,
                                        )
                                        FinanceFlowCard(
                                            atlasText("Entrées et sorties", "Income and expenses", "الإيرادات والمصروفات"),
                                            listOf(
                                                Triple(atlasText("Entrées"), incomingTotal, Atlas.palette.chartIncome),
                                                Triple(atlasText("Sorties"), outgoingTotal, Atlas.palette.chartExpense),
                                            ),
                                            finance.currency,
                                        )
                                    }
                                } else {
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        FinanceFlowCard(
                                            categoryTitle,
                                            outflows.map { (label, amount) -> Triple(label, amount, Atlas.palette.chartExpense) },
                                            finance.currency,
                                            Modifier.weight(1f),
                                        )
                                        FinanceFlowCard(
                                            atlasText("Entrées et sorties", "Income and expenses", "الإيرادات والمصروفات"),
                                            listOf(
                                                Triple(atlasText("Entrées"), incomingTotal, Atlas.palette.chartIncome),
                                                Triple(atlasText("Sorties"), outgoingTotal, Atlas.palette.chartExpense),
                                            ),
                                            finance.currency,
                                            Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                            item(key = "reconcile") {
                                ReconciliationNotice(
                                    balanced = state.periodBreakdown?.statement?.balanced ?: state.statement?.reconciliation?.balanced,
                                    status = state.periodBreakdown?.status ?: state.statement?.status.orEmpty(),
                                    asOf = state.periodBreakdown?.asOf ?: state.statement?.asOf.orEmpty(),
                                )
                            }
                        }
                        item(key = "movement-filters") {
                            if (maxWidth < 480.dp) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    EntryDropdown(atlasText("Filtrer", "Filter", "تصفية"), movementFilter, listOf("Toutes les écritures", "Entrées", "Sorties", "Dépenses")) { movementFilter = it }
                                    OutlinedTextField(
                                        value = movementSearch,
                                        onValueChange = { movementSearch = it },
                                        label = { Text(atlasText("Rechercher")) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = financeFieldColors(),
                                    )
                                }
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.weight(1f)) {
                                        EntryDropdown(atlasText("Filtrer", "Filter", "تصفية"), movementFilter, listOf("Toutes les écritures", "Entrées", "Sorties", "Dépenses")) { movementFilter = it }
                                    }
                                    OutlinedTextField(
                                        value = movementSearch,
                                        onValueChange = { movementSearch = it },
                                        label = { Text(atlasText("Rechercher")) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1.4f),
                                        colors = financeFieldColors(),
                                    )
                                }
                            }
                        }
                        item(key = "movement-heading") {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(atlasText("Transactions récentes"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    atlasText(
                                        "Derniers mouvements de trésorerie · ${state.statement?.pageSize ?: 50} par page",
                                        "Recent cash transactions · ${state.statement?.pageSize ?: 50} per page",
                                        "حركات الخزينة الأخيرة · ${state.statement?.pageSize ?: 50} لكل صفحة",
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (visibleMovementRows.isEmpty() && !state.loading) {
                            item(key = "empty-movements") { EmptyPanel(if (state.rows.isEmpty()) atlasText("Aucun mouvement pour cette période.", "No transactions for this period.", "لا توجد حركات لهذه الفترة.") else atlasText("Aucun mouvement ne correspond à ce filtre.", "No transactions match this filter.", "لا توجد حركات تطابق عامل التصفية هذا.")) }
                        } else {
                            items(visibleMovementRows, key = { "${it.source}-${it.id}" }) { row ->
                                StatementRowCard(
                                    row = row,
                                    currency = state.statement?.currency ?: "MAD",
                                    canDelete = state.isAdmin && row.source == "expenses",
                                    deleting = row.id in state.deletingExpenseIds,
                                    onDelete = { expenseDeletePassword = ""; pendingExpenseDelete = row },
                                )
                            }
                        }
                        if (state.statement?.hasMore == true) {
                            item(key = "load-more") {
                                FilledTonalButton(onClick = viewModel::loadMore, enabled = !state.loadingMore, modifier = Modifier.fillMaxWidth()) {
                                    if (state.loadingMore) CircularProgressIndicator(Modifier.width(18.dp), strokeWidth = 2.dp)
                                    else Text(atlasText("Charger les mouvements suivants"))
                                }
                            }
                        }
                    }
                    BalanceSection.CLIENTS -> {
                        val bucket = state.finance?.receivables
                        item(key = "clients-total") {
                            SummaryAmountCard(
                                title = atlasText("À recevoir", "Receivables", "مستحقات القبض"),
                                amount = bucket?.totalOutstanding ?: 0.0,
                                currency = state.finance?.currency ?: "MAD",
                                accent = Atlas.palette.chartReceivable,
                                subtitle = atlasText("${bucket?.count ?: 0} document(s)", "${bucket?.count ?: 0} document(s)", "${bucket?.count ?: 0} مستند"),
                                secondaryAmount = atlasText(
                                    "En retard · ${formatMoney(bucket?.totalOverdue ?: 0.0, state.finance?.currency ?: "MAD")}",
                                    "Overdue · ${formatMoney(bucket?.totalOverdue ?: 0.0, state.finance?.currency ?: "MAD")}",
                                    "متأخر · ${formatMoney(bucket?.totalOverdue ?: 0.0, state.finance?.currency ?: "MAD")}",
                                ),
                            )
                        }
                        val receivableDocuments = bucket?.documents.orEmpty()
                        if (receivableDocuments.isEmpty()) item(key = "no-receivables") { EmptyPanel(atlasText("Aucune créance client ouverte pour cette période.", "No open customer receivables for this period.", "لا توجد مستحقات مفتوحة على العملاء لهذه الفترة.")) }
                        else items(receivableDocuments, key = { "receivable-${it.id}" }) { document ->
                            ReceivableCard(document, state.finance?.currency ?: "MAD")
                        }
                        if (bucket?.truncated == true) item(key = "truncated") { Text(atlasText("Liste partielle : le serveur limite les documents affichés."), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }

                        val payables = state.finance?.payables
                        item(key = "suppliers-title") { Text(atlasText("Dettes fournisseurs"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
                        item(key = "suppliers-total") {
                            SummaryAmountCard(
                                title = atlasText("À payer", "Payables", "مستحقات الدفع"),
                                amount = payables?.totalOutstanding ?: 0.0,
                                currency = state.finance?.currency ?: "MAD",
                                accent = Atlas.palette.chartPayable,
                                subtitle = atlasText("${payables?.count ?: 0} document(s)", "${payables?.count ?: 0} document(s)", "${payables?.count ?: 0} مستند"),
                                secondaryAmount = atlasText(
                                    "En retard · ${formatMoney(payables?.totalOverdue ?: 0.0, state.finance?.currency ?: "MAD")}",
                                    "Overdue · ${formatMoney(payables?.totalOverdue ?: 0.0, state.finance?.currency ?: "MAD")}",
                                    "متأخر · ${formatMoney(payables?.totalOverdue ?: 0.0, state.finance?.currency ?: "MAD")}",
                                ),
                            )
                        }
                        val payableDocuments = payables?.documents.orEmpty()
                        if (payableDocuments.isEmpty()) item(key = "no-payables") { EmptyPanel(atlasText("Aucune dette fournisseur ouverte pour cette période.", "No open supplier payables for this period.", "لا توجد مستحقات مفتوحة للموردين لهذه الفترة.")) }
                        else items(payableDocuments, key = { "payable-${it.id}" }) { document ->
                            ReceivableCard(document, state.finance?.currency ?: "MAD", payable = true)
                        }
                        item(key = "payroll-due") {
                            SummaryAmountCard(
                                title = atlasText("Paie encore due", "Payroll still due", "رواتب لا تزال مستحقة"),
                                amount = state.finance?.payroll?.totalDue ?: 0.0,
                                currency = state.finance?.currency ?: "MAD",
                                accent = Atlas.palette.chartPayable,
                                subtitle = atlasText("${state.finance?.payroll?.employees ?: 0} employé(s) concernés", "${state.finance?.payroll?.employees ?: 0} employees", "${state.finance?.payroll?.employees ?: 0} موظف"),
                                icon = Icons.Outlined.AccountBalanceWallet,
                            )
                        }
                    }
                    BalanceSection.REPORTS -> {
                        item(key = "report-heading") {
                            Text(atlasText("Rapports financiers"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }
                        state.finance?.let { finance ->
                            item(key = "report-finance-chart") { FinanceReportMiniChart(finance) }
                        }
                        item(key = "month-pdf") {
                            ReportActionCard(
                                title = atlasText("Relevé mensuel PDF", "Monthly statement PDF", "كشف شهري PDF"),
                                description = atlasText("Rapport officiel du serveur · ${state.selectedPeriod ?: "—"} · téléchargé en cache privé et conservé temporairement.", "Official server report · ${state.selectedPeriod ?: "—"} · downloaded to private cache and kept temporarily.", "تقرير رسمي من الخادم · ${state.selectedPeriod ?: "—"} · يُنزّل إلى ذاكرة خاصة ويُحفظ مؤقتاً."),
                                icon = { Icon(Icons.Outlined.Description, contentDescription = null) },
                                actionLabel = if (state.reportGenerating) atlasText("Préparation…", "Preparing…", "جارٍ التحضير…") else atlasText("Télécharger le PDF", "Download PDF", "تنزيل PDF"),
                                enabled = !state.reportGenerating && state.selectedPeriod != null,
                            ) {
                                state.selectedPeriod?.let { period ->
                                    viewModel.downloadReport(context.cacheDir, period) { result ->
                                        when (result) {
                                            is ApiResult.Success -> {
                                                pdfViewerFile = result.data
                                                onToast(reportDownloadedMessage)
                                            }
                                            is ApiResult.Failure -> onToast(result.message)
                                        }
                                    }
                                }
                            }
                        }
                        item(key = "combined-report") {
                            ReportActionCard(
                                title = atlasText("Pack de rapports personnalisable", "Customizable report bundle", "حزمة تقارير قابلة للتخصيص"),
                                description = atlasText("Choisissez les rubriques et la période : mois, année en cours, derniers mois ou dates exactes.", "Choose sections and a period: month, current year, recent months, or exact dates.", "اختر الأقسام والفترة: شهر أو السنة الحالية أو الأشهر الأخيرة أو تواريخ محددة."),
                                icon = { Icon(Icons.Outlined.AccountBalanceWallet, contentDescription = null) },
                                actionLabel = if (state.reportGenerating) atlasText("Préparation…", "Preparing…", "جارٍ التحضير…") else atlasText("Ouvrir dans Atlas", "Open in Atlas", "فتح في Atlas"),
                                enabled = !state.reportGenerating,
                            ) { showReportSelection = true }
                        }
                        item(key = "report-note") {
                            Text(atlasText("Les chiffres proviennent des API financières du serveur sélectionné. Aucun solde n'est calculé ou codé en dur dans l'application.", "Figures come from the selected server’s financial APIs. No balance is calculated or hardcoded in the app.", "تأتي الأرقام من واجهات الخادم المالي المحدد. لا يحسب التطبيق أي رصيد ولا يضعه بشكل ثابت."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    }
                }
            }
        }
    }

@Composable
private fun MonthSelector(
    selectedPeriod: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = atlasLocale()
    val now = remember { YearMonth.now() }
    // Keep the same rolling 24-month history, but make its year and month controls explicit.
    // Deriving both menus from this list prevents future months or unsupported years being picked.
    val availablePeriods = remember(now) { availableFinancePeriods(now) }
    val availableYears = remember(availablePeriods) { availablePeriods.map { it.year }.distinct() }
    val current = selectedPeriod?.let { runCatching { YearMonth.parse(it) }.getOrNull() }
        ?.takeIf { it in availablePeriods }
        ?: availablePeriods.first()
    val monthsInSelectedYear = availablePeriods.filter { it.year == current.year }
    val selectedPeriodIndex = availablePeriods.indexOf(current).coerceAtLeast(0)
    val previousPeriod = availablePeriods.getOrNull(selectedPeriodIndex + 1)
    val nextPeriod = availablePeriods.getOrNull(selectedPeriodIndex - 1)
    var monthMenuExpanded by remember { mutableStateOf(false) }
    var yearMenuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = { previousPeriod?.let { onSelect(it.toString()) } },
            enabled = previousPeriod != null,
            modifier = Modifier.size(40.dp),
        ) {
            Icon(
                Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = atlasText("Mois précédent", "Previous month", "الشهر السابق"),
                modifier = Modifier.size(20.dp),
            )
        }
        Box(Modifier.weight(1f)) {
            FilledTonalButton(
                onClick = { monthMenuExpanded = true },
                modifier = Modifier.fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text(
                    monthName(current, locale),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(Icons.Outlined.ExpandMore, contentDescription = atlasText("Choisir un mois", "Choose month", "اختر الشهر"))
            }
            DropdownMenu(expanded = monthMenuExpanded, onDismissRequest = { monthMenuExpanded = false }) {
                monthsInSelectedYear.forEach { month ->
                    DropdownMenuItem(
                        text = { Text(monthName(month, locale)) },
                        onClick = { monthMenuExpanded = false; onSelect(month.toString()) },
                    )
                }
            }
        }
        Box(Modifier.widthIn(min = 92.dp, max = 116.dp)) {
            FilledTonalButton(
                onClick = { yearMenuExpanded = true },
                modifier = Modifier.fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 8.dp),
            ) {
                Text(
                    current.year.toString(),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
                Icon(Icons.Outlined.ExpandMore, contentDescription = atlasText("Choisir une année", "Choose year", "اختر السنة"))
            }
            DropdownMenu(expanded = yearMenuExpanded, onDismissRequest = { yearMenuExpanded = false }) {
                availableYears.forEach { year ->
                    DropdownMenuItem(
                        text = { Text(year.toString()) },
                        onClick = {
                            yearMenuExpanded = false
                            monthsInYearFor(availablePeriods, year).firstOrNull()?.let { onSelect(it.toString()) }
                        },
                    )
                }
            }
        }
        IconButton(
            onClick = { nextPeriod?.let { onSelect(it.toString()) } },
            enabled = nextPeriod != null,
            modifier = Modifier.size(40.dp),
        ) {
            Icon(
                Icons.AutoMirrored.Outlined.ArrowForward,
                contentDescription = atlasText("Mois suivant", "Next month", "الشهر التالي"),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

private fun monthName(month: YearMonth, locale: Locale): String {
    val name = month.month.getDisplayName(TextStyle.FULL, locale)
    return name.replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
}

private fun monthsInYearFor(periods: List<YearMonth>, year: Int): List<YearMonth> =
    periods.filter { it.year == year }

@Composable
private fun bankBalanceAccent(balance: Double): Color =
    if (balance < 0.0) Atlas.palette.chartExpense else Atlas.palette.chartSales

@Composable
private fun BalanceClosingCard(closing: Double, currency: String, modifier: Modifier = Modifier) {
    val accent = bankBalanceAccent(closing)
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer), border = BorderStroke(1.dp, accent.copy(alpha = 0.42f))) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.AccountBalanceWallet, contentDescription = null, tint = accent)
                Spacer(Modifier.width(8.dp))
                Text(
                    atlasText("Solde de clôture", "Closing balance", "الرصيد الختامي"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Text(
                text = formatMoney(closing, currency),
                style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 2,
                overflow = TextOverflow.Clip,
            )
            Text(
                atlasText("Après les mouvements comptabilisés"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
            )
        }
    }
}

@Composable
private fun BalanceSummary(
    opening: Double,
    closing: Double,
    income: Double,
    outflows: Double,
    currency: String,
    layout: BalanceSummaryLayout,
) {
    when (layout) {
        BalanceSummaryLayout.PHONE -> {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BalanceClosingCard(closing, currency, Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SummaryAmountCard(atlasText("Ouverture", "Opening", "الافتتاحي"), opening, currency, icon = Icons.Outlined.AccountBalanceWallet, accent = bankBalanceAccent(opening), modifier = Modifier.weight(1f))
                    SummaryAmountCard(atlasText("Entrées", "Income", "الإيرادات"), income, currency, icon = Icons.Outlined.ArrowDownward, accent = Atlas.palette.chartIncome, modifier = Modifier.weight(1f))
                }
                SummaryAmountCard(atlasText("Sorties payées", "Paid expenses", "المصروفات المدفوعة"), outflows, currency, icon = Icons.Outlined.ArrowUpward, accent = Atlas.palette.chartExpense, modifier = Modifier.fillMaxWidth())
            }
        }
        BalanceSummaryLayout.TABLET -> {
            // Give the closing balance a full-width primary position on portrait/narrow tablets;
            // the static tablet page heading replaces the phone's floating top bar.
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BalanceClosingCard(closing, currency, Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SummaryAmountCard(atlasText("Ouverture", "Opening", "الافتتاحي"), opening, currency, icon = Icons.Outlined.AccountBalanceWallet, accent = bankBalanceAccent(opening), modifier = Modifier.weight(1f))
                    SummaryAmountCard(atlasText("Entrées", "Income", "الإيرادات"), income, currency, icon = Icons.Outlined.ArrowDownward, accent = Atlas.palette.chartIncome, modifier = Modifier.weight(1f))
                    SummaryAmountCard(atlasText("Sorties payées", "Paid expenses", "المصروفات المدفوعة"), outflows, currency, icon = Icons.Outlined.ArrowUpward, accent = Atlas.palette.chartExpense, modifier = Modifier.weight(1f))
                }
            }
        }
        BalanceSummaryLayout.WIDE -> {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BalanceClosingCard(closing, currency, Modifier.weight(1.25f))
                SummaryAmountCard(atlasText("Ouverture", "Opening", "الافتتاحي"), opening, currency, icon = Icons.Outlined.AccountBalanceWallet, accent = bankBalanceAccent(opening), modifier = Modifier.weight(1f))
                SummaryAmountCard(atlasText("Entrées", "Income", "الإيرادات"), income, currency, icon = Icons.Outlined.ArrowDownward, accent = Atlas.palette.chartIncome, modifier = Modifier.weight(1f))
                SummaryAmountCard(atlasText("Sorties payées", "Paid expenses", "المصروفات المدفوعة"), outflows, currency, icon = Icons.Outlined.ArrowUpward, accent = Atlas.palette.chartExpense, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SummaryAmountCard(
    title: String,
    amount: Double,
    currency: String,
    subtitle: String? = null,
    secondaryAmount: String? = null,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    accent: Color = Atlas.palette.chartReceivable,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = financeCardBorder()) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Surface(shape = CircleShape, color = accent.copy(alpha = 0.13f)) {
                        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.padding(5.dp).size(18.dp))
                    }
                }
                if (icon != null) Spacer(Modifier.width(6.dp))
                Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                text = formatMoney(amount, currency),
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 2,
                overflow = TextOverflow.Clip,
            )
            if (secondaryAmount != null) {
                FinanceAmountBadge(
                    text = secondaryAmount,
                    tint = MaterialTheme.colorScheme.error,
                    allowTwoLines = true,
                )
            }
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CashBankDashboard(data: FinancePeriodDto, currency: String) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 600.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CashAccountCard(atlasText("Caisse", "Cash", "النقد"), data.inflows.cash, data.outflows.cash, currency, Modifier.weight(1f))
                    CashAccountCard(atlasText("Banque", "Bank", "البنك"), data.inflows.bank, data.outflows.bank, currency, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OwnerMovementCard(atlasText("Apports", "Contributions", "المساهمات"), data.owner.contributions.total, data.owner.contributions.count, positive = true, currency = currency, modifier = Modifier.weight(1f))
                    OwnerMovementCard(atlasText("Prélèvements", "Withdrawals", "السحوبات"), data.owner.withdrawals.total, data.owner.withdrawals.count, positive = false, currency = currency, modifier = Modifier.weight(1f))
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CashAccountCard(atlasText("Caisse", "Cash", "النقد"), data.inflows.cash, data.outflows.cash, currency, Modifier.weight(1f))
                CashAccountCard(atlasText("Banque", "Bank", "البنك"), data.inflows.bank, data.outflows.bank, currency, Modifier.weight(1f))
                OwnerMovementCard(atlasText("Apports", "Contributions", "المساهمات"), data.owner.contributions.total, data.owner.contributions.count, positive = true, currency = currency, modifier = Modifier.weight(1f))
                OwnerMovementCard(atlasText("Prélèvements", "Withdrawals", "السحوبات"), data.owner.withdrawals.total, data.owner.withdrawals.count, positive = false, currency = currency, modifier = Modifier.weight(1f))
            }
        }
    }
    if (data.outflows.notRecorded > 0.0) {
        Text(
            atlasText(
                "Mode de paiement non enregistré (paie) : ${formatMoney(data.outflows.notRecorded, currency)} — non attribué à la caisse ni à la banque.",
                "Unrecorded payment method (payroll): ${formatMoney(data.outflows.notRecorded, currency)} — not assigned to cash or bank.",
                "طريقة الدفع غير مسجّلة (الرواتب): ${formatMoney(data.outflows.notRecorded, currency)} — غير منسوبة إلى الصندوق أو البنك.",
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 3.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (!data.statement.consistentWithBreakdown) {
        Text(
            atlasText("La ventilation diffère du relevé; vérifiez la cohérence des données serveur."),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 3.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun CashAccountCard(title: String, incoming: Double, outgoing: Double, currency: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = financeCardBorder()) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title.uppercase(atlasLocale()), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FinanceAmountBadge(
                text = atlasText("Entrées  +${formatMoney(incoming, currency)}", "Incoming  +${formatMoney(incoming, currency)}", "الوارد  +${formatMoney(incoming, currency)}"),
                tint = Atlas.palette.chartIncome,
                modifier = Modifier.fillMaxWidth(),
                allowTwoLines = true,
            )
            FinanceAmountBadge(
                text = atlasText("Sorties  −${formatMoney(outgoing, currency)}", "Outgoing  −${formatMoney(outgoing, currency)}", "الصادر  −${formatMoney(outgoing, currency)}"),
                tint = Atlas.palette.chartExpense,
                modifier = Modifier.fillMaxWidth(),
                allowTwoLines = true,
            )
            val net = incoming - outgoing
            FinanceAmountBadge(
                text = atlasText(
                    "Net  ${if (net >= 0.0) "+" else "−"}${formatMoney(kotlin.math.abs(net), currency)}",
                    "Net  ${if (net >= 0.0) "+" else "−"}${formatMoney(kotlin.math.abs(net), currency)}",
                    "الصافي  ${if (net >= 0.0) "+" else "−"}${formatMoney(kotlin.math.abs(net), currency)}",
                ),
                tint = if (net >= 0.0) Atlas.palette.chartIncome else Atlas.palette.chartExpense,
                modifier = Modifier.fillMaxWidth(),
                prominent = true,
                allowTwoLines = true,
            )
        }
    }
}

@Composable
private fun OwnerMovementCard(title: String, amount: Double, count: Int, positive: Boolean, currency: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = financeCardBorder()) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title.uppercase(atlasLocale()), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FinanceAmountBadge(
                text = "${if (positive) "+" else "−"}${formatMoney(amount, currency)}",
                tint = if (positive) Atlas.palette.chartIncome else Atlas.palette.chartExpense,
                prominent = true,
            )
            Text(
                atlasText(
                    "$count mouvement(s) · hors solde caisse/banque",
                    "$count transactions · excluded from cash/bank balances",
                    "$count حركة · غير مشمولة في أرصدة الصندوق والبنك",
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FinanceFlowCard(
    title: String,
    rows: List<Triple<String, Double, Color>>,
    currency: String,
    modifier: Modifier = Modifier,
) {
    val largest = rows.maxOfOrNull { it.second.coerceAtLeast(0.0) } ?: 0.0
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = financeCardBorder()) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            rows.forEach { (label, amount, accent) ->
                val target = if (largest > 0.0) (amount / largest).toFloat().coerceIn(0f, 1f) else 0f
                val fraction by animateFloatAsState(targetValue = target, label = "flow-$label")
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(atlasText(label), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FinanceAmountBadge(
                            text = formatMoney(amount, currency),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                        color = accent,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReconciliationNotice(balanced: Boolean?, status: String, asOf: String) {
    val color = if (balanced == true) Atlas.palette.chartIncome else Atlas.palette.chartExpense
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = financeCardBorder()) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (balanced == true) atlasText("Relevé réconcilié") else atlasText("Réconciliation indisponible", "Reconciliation unavailable", "المطابقة غير متاحة"),
                    style = MaterialTheme.typography.titleSmall,
                    color = color,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    if (status == "open") {
                        atlasText("Mois en cours · arrêté au ${atlasShortDate(asOf)}", "Current month · as of ${atlasShortDate(asOf)}", "الشهر الحالي · حتى ${atlasShortDate(asOf)}")
                    } else {
                        atlasText("Période clôturée · arrêté au ${atlasShortDate(asOf)}", "Closed period · as of ${atlasShortDate(asOf)}", "فترة مغلقة · حتى ${atlasShortDate(asOf)}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(Icons.Outlined.AccountBalanceWallet, contentDescription = null, tint = color)
        }
    }
}

@Composable
private fun StatementRowCard(
    row: FinanceStatementRowDto,
    currency: String,
    canDelete: Boolean = false,
    deleting: Boolean = false,
    onDelete: () -> Unit = {},
) {
    val kind = when (row.type.lowercase()) {
        "sale" -> atlasText("Encaissement", "Payment received", "تحصيل")
        "refund" -> atlasText("Remboursement", "Refund", "استرداد")
        "expense" -> atlasText("Dépense", "Expense", "مصروف")
        "payroll" -> atlasText("Paie", "Payroll", "الرواتب")
        "supplier" -> atlasText("Fournisseur", "Supplier", "المورد")
        else -> atlasText("Mouvement", "Transaction", "حركة")
    }
    val isCredit = row.credit > 0.0
    val amount = if (isCredit) "+${formatMoney(row.credit, currency)}" else "−${formatMoney(row.debit, currency)}"
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = financeCardBorder()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = if (canDelete) 4.dp else 14.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    if (row.label.isNotBlank()) atlasText(row.label) else kind,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "$kind · ${row.ref} · ${atlasShortDate(row.ts)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(
                modifier = Modifier.widthIn(min = 92.dp, max = 156.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = amount,
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = if (isCredit) Atlas.palette.chartIncome else Atlas.palette.chartExpense,
                    textAlign = TextAlign.End,
                    maxLines = 2,
                    overflow = TextOverflow.Clip,
                )
                Text(
                    text = atlasText(
                        "Solde ${formatMoney(row.runningBalance, currency)}",
                        "Balance ${formatMoney(row.runningBalance, currency)}",
                        "الرصيد ${formatMoney(row.runningBalance, currency)}",
                    ),
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    maxLines = 2,
                    overflow = TextOverflow.Clip,
                )
            }
            if (canDelete) {
                IconButton(onClick = onDelete, enabled = !deleting) {
                    if (deleting) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Outlined.Delete, contentDescription = atlasText("Supprimer l’écriture", "Delete entry", "حذف القيد"), tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun ReceivableCard(document: FinanceOutstandingDocumentDto, currency: String, payable: Boolean = false) {
    val balanceAccent = if (payable) Atlas.palette.chartPayable else Atlas.palette.chartReceivable
    val documentAccent = if (document.state.equals("overdue", ignoreCase = true)) Atlas.palette.chartExpense else balanceAccent
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = financeCardBorder()) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(document.party.ifBlank { atlasText("Client") }, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Text(when (document.state.lowercase()) {
                    "overdue" -> atlasText("En retard", "Overdue", "متأخر")
                    "open", "pending" -> atlasText("En attente", "Pending", "قيد الانتظار")
                    "paid", "closed", "completed" -> atlasText("Payé", "Paid", "مدفوع")
                    else -> atlasText(document.state)
                }, style = MaterialTheme.typography.labelMedium, color = documentAccent)
            }
            Text(
                atlasText(
                    "${document.number} · échéance ${document.dueDate?.let { atlasShortDate(it) } ?: "non définie"}",
                    "${document.number} · due ${document.dueDate?.let { atlasShortDate(it) } ?: "not set"}",
                    "${document.number} · الاستحقاق ${document.dueDate?.let { atlasShortDate(it) } ?: "غير محدد"}",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HorizontalDivider(Modifier.padding(vertical = 3.dp))
            FinanceAmountBadge(
                text = atlasText("Restant dû  ${formatMoney(document.remaining, currency)}", "Remaining due  ${formatMoney(document.remaining, currency)}", "المتبقي المستحق  ${formatMoney(document.remaining, currency)}"),
                tint = documentAccent,
                modifier = Modifier.fillMaxWidth(),
                prominent = true,
                allowTwoLines = true,
            )
            FinanceAmountBadge(
                text = atlasText("Payé ${formatMoney(document.paid, currency)} / Total ${formatMoney(document.total, currency)}", "Paid ${formatMoney(document.paid, currency)} / Total ${formatMoney(document.total, currency)}", "المدفوع ${formatMoney(document.paid, currency)} / الإجمالي ${formatMoney(document.total, currency)}"),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
                allowTwoLines = true,
            )
        }
    }
}

@Composable
private fun FinanceReportMiniChart(finance: ma.etherealmber.atlascommerce.data.model.FinanceMonthlyDto) {
    val paidOut = finance.expenses + finance.payrollPaid + finance.supplierPaid
    val maximum = maxOf(
        kotlin.math.abs(finance.salesReceived),
        kotlin.math.abs(paidOut),
        kotlin.math.abs(finance.closingBalance),
        1.0,
    )
    val rows = listOf(
        Triple(atlasText("Entrées", "Income", "الإيرادات"), finance.salesReceived, Atlas.palette.chartIncome),
        Triple(atlasText("Sorties payées", "Paid out", "المصروفات المدفوعة"), paidOut, Atlas.palette.chartExpense),
        Triple(atlasText("Solde de clôture", "Closing balance", "الرصيد الختامي"), finance.closingBalance, bankBalanceAccent(finance.closingBalance)),
    )
    AtlasCard(padding = 14.dp) {
        Text(
            atlasText("Aperçu de la période · ${finance.period}", "Period overview · ${finance.period}", "نظرة عامة على الفترة · ${finance.period}"),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        rows.forEach { (label, amount, accent) ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FinanceAmountBadge(
                        text = formatMoney(amount, finance.currency),
                        tint = accent,
                    )
                }
                LinearProgressIndicator(
                    progress = { (kotlin.math.abs(amount) / maximum).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(6.dp),
                    color = accent,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun FinanceAmountBadge(
    text: String,
    tint: Color,
    modifier: Modifier = Modifier,
    prominent: Boolean = false,
    allowTwoLines: Boolean = true,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = tint.copy(alpha = 0.10f),
        contentColor = tint,
        border = BorderStroke(1.dp, Atlas.palette.cardBorder),
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(
                horizontal = if (prominent) 10.dp else 8.dp,
                vertical = if (prominent) 6.dp else 4.dp,
            ),
            style = if (prominent) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelMedium,
            fontWeight = if (prominent) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = if (allowTwoLines) 2 else 1,
            softWrap = allowTwoLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun financeCardBorder() = BorderStroke(
    width = 1.dp,
    color = Atlas.palette.cardBorder,
)

@Composable
private fun financeFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.58f),
    errorBorderColor = MaterialTheme.colorScheme.error,
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
)

@Composable
private fun ReportActionCard(title: String, description: String, icon: @Composable () -> Unit, actionLabel: String, enabled: Boolean, onClick: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = financeCardBorder()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                    Box(Modifier.size(40.dp).padding(10.dp), contentAlignment = Alignment.Center) { icon() }
                }
                Spacer(Modifier.width(10.dp))
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                if (actionLabel.endsWith("…")) CircularProgressIndicator(Modifier.width(18.dp), strokeWidth = 2.dp)
                else Text(actionLabel)
            }
        }
    }
}

@Composable
private fun EmptyPanel(message: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.medium,
        border = financeCardBorder(),
    ) {
        Text(message, modifier = Modifier.fillMaxWidth().padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private enum class EntryKind(
    val apiType: String,
    val label: String,
    val quickLabel: String,
    val quickEnglish: String,
    val quickArabic: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val categories: List<String>,
) {
    EXPENSE("expense", "Dépense", "Dépense", "Expense", "مصروف", Icons.Outlined.Add, listOf("Loyer", "Transport", "Fournitures", "Salaires", "Taxes", "Autre dépense")),
    INCOME("income", "Recette", "Recette", "Income", "إيراد", Icons.Outlined.CircleDollarSign, listOf("Vente divers", "Prestation de service", "Remboursement", "Subvention", "Intérêts", "Autre recette")),
    OWNER_CONTRIB("owner_contrib", "Apport propriétaire", "Apport", "Contribution", "مساهمة", Icons.Outlined.HandCoins, listOf("Apport en capital", "Apport en compte courant", "Autre apport")),
    OWNER_DRAW("owner_draw", "Prélèvement propriétaire", "Prélèvement", "Withdrawal", "سحب", Icons.Outlined.HandCoins, listOf("Prélèvement personnel", "Dividende", "Remboursement associé", "Autre prélèvement")),
}

@Composable
private fun NewEntryDialog(
    initialKind: EntryKind,
    saving: Boolean,
    onDismiss: () -> Unit,
    onSave: (CreateFinanceEntryRequest) -> Unit,
) {
    var kind by remember(initialKind) { mutableStateOf(initialKind) }
    var category by remember(initialKind) { mutableStateOf(initialKind.categories.first()) }
    var description by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(java.time.LocalDate.now().toString()) }
    var payment by remember { mutableStateOf("cash") }
    var vendor by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var step by remember { mutableStateOf(0) }

    val parsedAmount = amount.replace(',', '.').toDoubleOrNull()
    val validDate = runCatching { java.time.LocalDate.parse(date).toString() == date }.getOrDefault(false)
    val canSave = !saving && description.isNotBlank() && parsedAmount != null && parsedAmount > 0.0 && validDate
    val localizedKindLabel = when (kind) {
        EntryKind.EXPENSE -> atlasText("Dépense", "Expense", "مصروف")
        EntryKind.INCOME -> atlasText("Recette", "Income", "إيراد")
        EntryKind.OWNER_CONTRIB -> atlasText("Apport propriétaire", "Owner contribution", "مساهمة المالك")
        EntryKind.OWNER_DRAW -> atlasText("Prélèvement propriétaire", "Owner withdrawal", "سحب المالك")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                atlasText("Nouvelle écriture — ${kind.label}", "New entry — $localizedKindLabel", "قيد جديد — $localizedKindLabel"),
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    if (step == 0) {
                        atlasText("Étape 1/2 · Type et libellé", "Step 1/2 · Type and description", "الخطوة 1/2 · النوع والوصف")
                    } else {
                        atlasText("Étape 2/2 · Montant et règlement", "Step 2/2 · Amount and payment", "الخطوة 2/2 · المبلغ والدفع")
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (step == 0) {
                    EntryDropdown(atlasText("Type", "Type", "النوع"), atlasText(kind.label, when (kind) { EntryKind.EXPENSE -> "Expense"; EntryKind.INCOME -> "Income"; EntryKind.OWNER_CONTRIB -> "Owner contribution"; EntryKind.OWNER_DRAW -> "Owner withdrawal" }, when (kind) { EntryKind.EXPENSE -> "مصروف"; EntryKind.INCOME -> "إيراد"; EntryKind.OWNER_CONTRIB -> "مساهمة المالك"; EntryKind.OWNER_DRAW -> "سحب المالك" }), EntryKind.entries.map { it.label }) { label ->
                        EntryKind.entries.firstOrNull { it.label == label }?.let { selected ->
                            kind = selected
                            category = selected.categories.first()
                        }
                    }
                    EntryDropdown(atlasText("Catégorie"), category, kind.categories) { category = it }
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text(atlasText("Libellé *")) },
                        placeholder = { Text(atlasText("Ex. Loyer entrepôt octobre")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = financeFieldColors(),
                    )
                    if (description.isBlank()) Text(atlasText("La description est obligatoire."), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                } else {
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                        label = { Text(atlasText("Montant *")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = financeFieldColors(),
                    )
                    OutlinedTextField(
                        value = date,
                        onValueChange = { date = it.take(10) },
                        label = { Text(atlasText("Date (AAAA-MM-JJ)")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        isError = !validDate,
                        colors = financeFieldColors(),
                    )
                    EntryDropdown(
                        atlasText("Mode de paiement", "Payment method", "طريقة الدفع"),
                        when (payment) { "bank" -> "Banque / virement"; "card" -> "Carte"; "cheque" -> "Chèque"; else -> "Espèces (caisse)" },
                        listOf("Espèces (caisse)", "Banque / virement", "Carte", "Chèque"),
                    ) { label -> payment = when (label) { "Banque / virement" -> "bank"; "Carte" -> "card"; "Chèque" -> "cheque"; else -> "cash" } }
                    OutlinedTextField(
                        value = vendor,
                        onValueChange = { vendor = it },
                        label = { Text(atlasText("Bénéficiaire / fournisseur (facultatif)")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = financeFieldColors(),
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text(atlasText("Notes (facultatif)")) },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                        colors = financeFieldColors(),
                    )
                    if (parsedAmount == null || parsedAmount <= 0.0) Text(atlasText("Saisissez un montant supérieur à zéro."), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                    if (!validDate) Text(atlasText("La date doit être une date valide au format AAAA-MM-JJ."), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            if (step == 0) {
                Button(onClick = { if (description.isNotBlank()) step = 1 }, enabled = description.isNotBlank() && !saving) { Text(atlasText("Continuer")) }
            } else {
                Button(
                    onClick = {
                        val value = parsedAmount ?: return@Button
                        onSave(
                            CreateFinanceEntryRequest(
                                category = category,
                                description = description.trim(),
                                amount = value,
                                paymentMethod = payment,
                                expenseDate = date,
                                vendorName = vendor.trim(),
                                notes = notes.trim(),
                                entryType = kind.apiType,
                            ),
                        )
                    },
                    enabled = canSave,
                ) {
                    if (saving) CircularProgressIndicator(Modifier.width(18.dp), strokeWidth = 2.dp)
                    else Text(atlasText("Enregistrer"))
                }
            }
        },
        dismissButton = {
            Row {
                if (step == 1) TextButton(onClick = { step = 0 }, enabled = !saving) { Text(atlasText("Retour")) }
                TextButton(onClick = onDismiss, enabled = !saving) { Text(atlasText("Annuler")) }
            }
        },
    )
}

@Composable
private fun EntryDropdown(label: String, selected: String, options: List<String>, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(atlasText(label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box {
            FilledTonalButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
                Text(atlasText(selected), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(
                    Icons.Outlined.ExpandMore,
                    contentDescription = atlasText("Choisir $label", "Choose ${atlasText(label)}", "اختر ${atlasText(label)}"),
                )
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { option -> DropdownMenuItem(text = { Text(atlasText(option)) }, onClick = { expanded = false; onSelect(option) }) }
            }
        }
    }
}

@Composable
private fun formatMoney(value: Double, currency: String): String = atlasMoney(value, currency)
