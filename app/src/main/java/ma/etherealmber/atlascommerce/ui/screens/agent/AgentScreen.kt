package ma.etherealmber.atlascommerce.ui.screens.agent

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import ma.etherealmber.atlascommerce.ui.icons.AtlasIcons as Icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import ma.etherealmber.atlascommerce.data.model.AgentPolicyDto
import ma.etherealmber.atlascommerce.data.model.AgentThreadSummaryDto
import ma.etherealmber.atlascommerce.core.AppLanguage
import ma.etherealmber.atlascommerce.core.ThemeMode
import ma.etherealmber.atlascommerce.core.security.DeviceUnlockAuthenticator
import ma.etherealmber.atlascommerce.core.session.SessionUser
import ma.etherealmber.atlascommerce.core.update.UpdateState
import ma.etherealmber.atlascommerce.ui.root.AppViewModel
import ma.etherealmber.atlascommerce.data.model.AssistProposalDto
import ma.etherealmber.atlascommerce.ui.components.AtlasCard
import ma.etherealmber.atlascommerce.ui.components.AtlasChatSkeleton
import ma.etherealmber.atlascommerce.ui.components.AtlasShimmer
import ma.etherealmber.atlascommerce.ui.components.AtlasSkeletonBlock
import ma.etherealmber.atlascommerce.ui.components.AtlasChip
import ma.etherealmber.atlascommerce.ui.components.AtlasErrorCard
import ma.etherealmber.atlascommerce.ui.components.AtlasMarkdown
import ma.etherealmber.atlascommerce.ui.components.AtlasAnimatedBrand
import ma.etherealmber.atlascommerce.ui.components.AtlasLoader
import ma.etherealmber.atlascommerce.ui.components.AtlasSectionHeader
import ma.etherealmber.atlascommerce.ui.components.AtlasTextField
import ma.etherealmber.atlascommerce.ui.components.AtlasTone
import ma.etherealmber.atlascommerce.ui.components.AtlasTypingDots
import ma.etherealmber.atlascommerce.ui.components.rememberApiRefreshAction
import ma.etherealmber.atlascommerce.ui.components.LocalAtlasAnimationsEnabled
import ma.etherealmber.atlascommerce.ui.components.LocalAtlasFloatingTopBarPadding
import ma.etherealmber.atlascommerce.ui.i18n.LocalAtlasLanguage
import ma.etherealmber.atlascommerce.ui.i18n.atlasNotice
import ma.etherealmber.atlascommerce.ui.i18n.atlasText
import ma.etherealmber.atlascommerce.ui.theme.Atlas
import ma.etherealmber.atlascommerce.ui.theme.AtlasAgentMascotColors
import ma.etherealmber.atlascommerce.ui.theme.LocalAtlasDarkTheme
import ma.etherealmber.atlascommerce.ui.theme.atlasAgentMascotColors
import java.text.NumberFormat
import java.time.Duration
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.text.Normalizer

enum class AgentNavigationDestination { HOME, PRODUCTS, SALES, BALANCE_REPORT, EMPLOYEES, SCAN, NOTIFICATIONS, SETTINGS, PROFILE, DATA_STORAGE }


data class AgentNavigationSuggestion(
    val destination: AgentNavigationDestination,
    val fromDate: String? = null,
    val toDate: String? = null,
)

/** Return only routes the app actually exposes; never infer a data result or business action. */
internal fun detectAgentNavigationSuggestion(prompt: String): AgentNavigationSuggestion? {
    val normalized = Normalizer.normalize(prompt, Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .lowercase(Locale.ROOT)
    val asksLocation = listOf(
        "where is", "where are", "where can i find", "where do i find", "where can i go",
        "where is the", "where are the", "where can i access", "where do i access",
        "put me", "take me to", "take me into", "bring me to", "send me to", "go to", "navigate to", "open", "show me",
        "ou est", "ou sont", "ou se trouve", "ou trouver", "ou puis-je", "ou se situe",
        "ouvre", "ouvrir", "emmene moi", "amene moi", "va a", "aller a", "conduis moi",
        "أين", "فين", "وين", "افتح", "اذهب الى",
    ).any { phrase -> normalized.contains(phrase) }
    val mentionsReport = listOf("report", "reports", "rapport", "rapports", "bilan", "financial statement")
        .any { phrase -> normalized.contains(phrase) }
    if (mentionsReport) {
        val year = Regex("\\b(20\\d{2})\\b").find(normalized)?.groupValues?.get(1)?.toIntOrNull()
        val monthNames = "january|jan|janvier|february|feb|fevrier|march|mar|mars|april|apr|avril|may|mai|june|jun|juin|july|jul|juillet|august|aug|aout|september|sep|sept|septembre|october|oct|octobre|november|nov|novembre|december|dec|decembre"
        val monthIndex = mapOf(
            "january" to 1, "jan" to 1, "janvier" to 1,
            "february" to 2, "feb" to 2, "fevrier" to 2,
            "march" to 3, "mar" to 3, "mars" to 3,
            "april" to 4, "apr" to 4, "avril" to 4,
            "may" to 5, "mai" to 5,
            "june" to 6, "jun" to 6, "juin" to 6,
            "july" to 7, "jul" to 7, "juillet" to 7,
            "august" to 8, "aug" to 8, "aout" to 8,
            "september" to 9, "sep" to 9, "sept" to 9, "septembre" to 9,
            "october" to 10, "oct" to 10, "octobre" to 10,
            "november" to 11, "nov" to 11, "novembre" to 11,
            "december" to 12, "dec" to 12, "decembre" to 12,
        )
        if (year != null) {
            val range = Regex("($monthNames)\\s*(?:to|through|until|au|a|and|[-–—])\\s*($monthNames)\\s*(?:of\\s*)?(20\\d{2})")
                .find(normalized)
            if (range != null) {
                val fromMonth = monthIndex[range.groupValues[1]]
                val toMonth = monthIndex[range.groupValues[2]]
                val rangeYear = range.groupValues[3].toIntOrNull()
                if (fromMonth != null && toMonth != null && rangeYear != null && fromMonth <= toMonth) {
                    val from = YearMonth.of(rangeYear, fromMonth).atDay(1).toString()
                    val to = YearMonth.of(rangeYear, toMonth).atEndOfMonth().toString()
                    return AgentNavigationSuggestion(AgentNavigationDestination.BALANCE_REPORT, from, to)
                }
            }
            val singleMonth = Regex("($monthNames)\\s+(20\\d{2})").find(normalized)
            val month = singleMonth?.groupValues?.get(1)?.let(monthIndex::get)
            val singleYear = singleMonth?.groupValues?.get(2)?.toIntOrNull()
            if (month != null && singleYear != null) {
                val ym = YearMonth.of(singleYear, month)
                return AgentNavigationSuggestion(
                    AgentNavigationDestination.BALANCE_REPORT,
                    ym.atDay(1).toString(),
                    ym.atEndOfMonth().toString(),
                )
            }
        }
        return AgentNavigationSuggestion(AgentNavigationDestination.BALANCE_REPORT)
    }
    if (!asksLocation) return null
    val destination = when {
        listOf("storage", "cache", "local data", "stockage", "mémoire", "memoire", "الذاكرة", "التخزين").any { phrase -> normalized.contains(phrase) } -> AgentNavigationDestination.DATA_STORAGE
        listOf("product", "products", "item", "items", "stock", "inventory", "catalogue", "catalog", "article", "articles", "produit", "produits", "inventaire", "مخزون", "منتج").any { phrase -> normalized.contains(phrase) } -> AgentNavigationDestination.PRODUCTS
        listOf("sale", "sales", "invoice", "invoices", "vente", "ventes", "facture", "الفاتورة", "مبيعات").any { phrase -> normalized.contains(phrase) } -> AgentNavigationDestination.SALES
        listOf("balance", "report", "reports", "rapport", "bilan", "finance", "finances", "الرصيد").any { phrase -> normalized.contains(phrase) } -> AgentNavigationDestination.BALANCE_REPORT
        listOf("employee", "employees", "staff", "employe", "employes", "personnel", "موظف", "الموظفين").any { phrase -> normalized.contains(phrase) } -> AgentNavigationDestination.EMPLOYEES
        listOf("scan", "scanner", "barcode", "qr", "code-barre", "مسح").any { phrase -> normalized.contains(phrase) } -> AgentNavigationDestination.SCAN
        listOf("notification", "notifications", "alerte", "alertes", "تنبيه").any { phrase -> normalized.contains(phrase) } -> AgentNavigationDestination.NOTIFICATIONS
        listOf("setting", "settings", "parametre", "parametres", "réglage", "إعدادات").any { phrase -> normalized.contains(phrase) } -> AgentNavigationDestination.SETTINGS
        listOf("profile", "account", "profil", "compte", "الحساب").any { phrase -> normalized.contains(phrase) } -> AgentNavigationDestination.PROFILE
        listOf("home", "dashboard", "accueil", "الرئيسية").any { phrase -> normalized.contains(phrase) } -> AgentNavigationDestination.HOME
        else -> null
    }
    return destination?.takeUnless { it == AgentNavigationDestination.DATA_STORAGE }
        ?.let { AgentNavigationSuggestion(destination = it) }
}

/** Direct, explicitly requested navigation is local and does not need a slow LLM round-trip. */
internal fun detectExplicitAgentNavigationRequest(prompt: String): AgentNavigationSuggestion? {
    val normalized = Normalizer.normalize(prompt, Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .lowercase(Locale.ROOT)
    // Only treat a prompt as navigation when its opening phrase is an imperative
    // (optionally preceded by a polite request). Words like "open invoices" remain questions.
    val explicit = Regex(
        "^(?:(?:please|can you|could you|would you)\\s+)?(?:open\\b|go to\\b|take me to\\b|take me into\\b|put me\\b|bring me to\\b|send me to\\b|navigate to\\b|ouvre\\b|ouvrir\\b|emmene moi\\b|amene moi\\b|va a\\b|aller a\\b|افتح|اذهب الى)",
    ).containsMatchIn(normalized)
    if (!explicit) return null
    return detectAgentNavigationSuggestion(prompt)
}

/** Only map known native routes. Never execute an arbitrary model-provided URL or path. */
internal fun mobileNavigationSuggestion(proposal: AssistProposalDto): AgentNavigationSuggestion? {
    val type = (proposal.type ?: proposal.kind)?.trim()?.lowercase(Locale.ROOT)
    if (type != "mobile_ui") return null
    if (proposal.action?.trim()?.lowercase(Locale.ROOT) !in setOf("navigate", "navigation")) return null
    val path = proposal.path?.trim()?.takeIf { it.startsWith('/') && !it.contains('?') && !it.contains('#') } ?: return null
    val destination = when (path.trimEnd('/').lowercase(Locale.ROOT)) {
        "/m/home", "/m/dashboard" -> AgentNavigationDestination.HOME
        "/m/stock", "/m/products", "/m/inventory" -> AgentNavigationDestination.PRODUCTS
        "/m/sales" -> AgentNavigationDestination.SALES
        "/m/finance", "/m/reports" -> AgentNavigationDestination.BALANCE_REPORT
        "/m/employees" -> AgentNavigationDestination.EMPLOYEES
        "/m/scan" -> AgentNavigationDestination.SCAN
        "/m/inbox", "/m/notifications" -> AgentNavigationDestination.NOTIFICATIONS
        "/m/settings" -> AgentNavigationDestination.SETTINGS
        "/m/profile" -> AgentNavigationDestination.PROFILE
        else -> return null
    }
    return AgentNavigationSuggestion(destination)
}

private fun shouldOfferAgentHistoryRetry(error: String?): Boolean =
    error?.contains("Saved conversations could not be loaded", ignoreCase = true) == true ||
        error?.contains("historique Atlas Agent", ignoreCase = true) == true

internal fun shouldShowPinnedAgentQuickActions(
    isActive: Boolean,
    isTabletLayout: Boolean,
    hasMessages: Boolean,
    quotaLocked: Boolean = false,
    loadingContext: Boolean,
    loadingThread: Boolean,
): Boolean = isActive && (isTabletLayout || hasMessages || quotaLocked) && !loadingContext && !loadingThread

internal fun canUseAgentQuickPrompts(state: AgentViewModel.UiState, quotaLocked: Boolean): Boolean =
    !state.sending && !state.loadingContext && !state.loadingThread && state.savingThreadIds.isEmpty() &&
        state.recoveringOperationIds.isEmpty() && !quotaLocked &&
        state.unresolvedOperations.isEmpty() && state.unconfirmedReply == null && state.reviewablePrompt == null &&
        state.historyCapability?.supportsWorkerHistory == true

@Composable
fun AgentScreen(
    user: SessionUser,
    appViewModel: AppViewModel,
    onToast: (String) -> Unit,
    onNavigate: (AgentNavigationSuggestion) -> Unit = {},
    isActive: Boolean = true,
    historyRequested: Boolean = false,
    onHistoryHandled: () -> Unit = {},
    viewModel: AgentViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val refreshAgentWorkStatus = rememberApiRefreshAction("agent-work-status", 5_000L, viewModel::loadWorkStatus)
    val updateState by appViewModel.updateState.collectAsStateWithLifecycle()
    val savedAccounts by appViewModel.allSavedAccounts.collectAsStateWithLifecycle()
    val savedAccount = savedAccounts.firstOrNull {
        it.serverUrl.equals(user.serverUrl, ignoreCase = true) && it.username.equals(user.username, ignoreCase = true)
    }
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    var protectAgentWhileImeCloses by remember { mutableStateOf(false) }
    LaunchedEffect(isActive, isImeVisible) {
        if (!isActive) {
            protectAgentWhileImeCloses = false
        } else if (isImeVisible) {
            protectAgentWhileImeCloses = true
        } else if (protectAgentWhileImeCloses) {
            // Some keyboards dispatch a final Back while their inset is disappearing.
            // Keep the Agent handler active briefly so Send cannot pop the screen.
            delay(600)
            protectAgentWhileImeCloses = false
        }
    }
    BackHandler(enabled = isActive && (isImeVisible || protectAgentWhileImeCloses)) {
        focusManager.clearFocus()
    }
    val selectedAppLanguage = LocalAtlasLanguage.current
    val pendingTextCopiedToast = atlasText("Texte en attente copié.", "Pending text copied.", "تم نسخ النص المعلق.")
    // Financial prompt access cannot be inferred from the mobile role model today: the policy
    // endpoint exposes only isAdmin, so keep money-related prompts admin-only until the API
    // provides an explicit capability set.
    val quickPrompts = buildList {
        add(atlasText("Quels articles sont en rupture ou à réapprovisionner ?", "Which items are out of stock or need replenishment?", "ما المنتجات التي نفدت أو تحتاج إلى إعادة التخزين؟"))
        if (state.policy?.isAdmin == true) {
            add(atlasText("Résumé des ventes et impayés du jour", "Summarize today's sales and unpaid invoices", "لخّص مبيعات اليوم والفواتير غير المدفوعة"))
        }
        add(atlasText("Quelles demandes scan sont en attente ?", "Which scan requests are pending?", "ما طلبات المسح المعلّقة؟"))
    }
    // Server next-actions carry no role/capability metadata. Hide them for non-admin roles rather
    // than risk prompting users into actions their account cannot access.
    val visibleNextActions = if (state.policy?.isAdmin == true) state.nextActions else emptyList()
    val newConversationToast = atlasText("Nouvelle discussion ouverte.", "New conversation started.", "بدأت محادثة جديدة.")
    val density = Atlas.density
    val scope = rememberCoroutineScope()
    var showHistoryDialog by remember { mutableStateOf(false) }
    var showQuickActionsDialog by remember { mutableStateOf(false) }
    var showWorkStatusDialog by remember { mutableStateOf(false) }
    var threadToDelete by remember { mutableStateOf<AgentThreadSummaryDto?>(null) }
    var showDeviceUnlockDialog by remember { mutableStateOf(false) }
    var showUnconfirmedRecoveryDialog by remember(state.activeThreadId) { mutableStateOf(false) }
    var showPromptRetryConfirmation by remember(state.activeThreadId) { mutableStateOf(false) }
    LaunchedEffect(historyRequested) {
        if (historyRequested) {
            viewModel.refreshContext(loadLatestRemoteThread = false)
            showHistoryDialog = true
            onHistoryHandled()
        }
    }
    val latestUserPrompt = state.messages.lastOrNull { it.fromUser }?.text.orEmpty()
    val detectedNavigationSuggestion = remember(latestUserPrompt) { detectAgentNavigationSuggestion(latestUserPrompt) }
    val navigationSuggestion = detectedNavigationSuggestion?.takeUnless {
        it.destination == AgentNavigationDestination.BALANCE_REPORT && state.policy?.isAdmin != true
    }

    LaunchedEffect(Unit) {
        viewModel.notices.collect { msg -> onToast(msg) }
    }
    LaunchedEffect(viewModel) {
        viewModel.deviceUnlockRequests.collect { showDeviceUnlockDialog = true }
    }
    LaunchedEffect(viewModel) {
        viewModel.workStatusRequests.collect {
            showWorkStatusDialog = true
            viewModel.loadWorkStatus()
        }
    }
    val currentOnNavigate by rememberUpdatedState(onNavigate)
    LaunchedEffect(viewModel) {
        viewModel.navigationRequests.collect { suggestion -> currentOnNavigate(suggestion) }
    }

    val quotaLocked = state.policy?.isExhausted == true
    val quickPromptsEnabled = canUseAgentQuickPrompts(state, quotaLocked)
    val unconfirmedPendingOperations = state.unresolvedOperations.filterNot {
        isAgentPendingOperationSaving(it, state.savingThreadIds)
    }
    val conversationListState = rememberLazyListState()
    var userScrolledUp by remember(state.activeThreadId) { mutableStateOf(false) }
    var agentLoadingSeconds by remember(state.activeThreadId) { mutableIntStateOf(0) }
    LaunchedEffect(state.sending, state.activeThreadId) {
        if (!state.sending) {
            agentLoadingSeconds = 0
            return@LaunchedEffect
        }
        agentLoadingSeconds = 0
        while (true) {
            delay(1_000)
            agentLoadingSeconds += 1
        }
    }
    val agentLoadingLabel = when {
        agentLoadingSeconds >= 15 -> atlasText(
            "Toujours en cours — la réponse prend plus de temps que prévu.",
            "Still working — this is taking longer than usual.",
            "ما زالت المعالجة جارية — الإجابة تستغرق وقتًا أطول من المعتاد.",
        )
        agentLoadingSeconds >= 5 -> atlasText(
            "Préparation de votre réponse…",
            "Preparing your answer…",
            "جارٍ إعداد إجابتك…",
        )
        else -> atlasText("Réflexion en cours…", "Thinking…", "جارٍ التفكير…")
    }
    val agentElapsedLabel = if (agentLoadingSeconds >= 3) {
        atlasText("${agentLoadingSeconds}s", "${agentLoadingSeconds}s", "${agentLoadingSeconds} ث")
    } else null
    val conversationScrollConnection = remember(conversationListState) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y != 0f) {
                    userScrolledUp = true
                }
                return Offset.Zero
            }
        }
    }

    // Once the user manually reaches the tail again, resume following new tokens.
    LaunchedEffect(conversationListState, state.activeThreadId) {
        snapshotFlow {
            !conversationListState.isScrollInProgress && !conversationListState.canScrollForward
        }.collect { atEnd ->
            if (atEnd) userScrolledUp = false
        }
    }
    // The screen remains composed behind other tabs. Reopening or loading a thread
    // lands directly on its latest turn, not through intermediate/random messages.
    LaunchedEffect(isActive, state.activeThreadId, state.loadingThread) {
        if (!isActive || state.loadingThread) return@LaunchedEffect
        userScrolledUp = false
        if (state.messages.isEmpty()) {
            conversationListState.scrollToItem(0)
        } else {
            conversationListState.scrollToConversationEnd()
        }
    }
    // New user turns always become visible. A completed assistant turn only
    // follows automatically if the user hasn't deliberately scrolled upward.
    LaunchedEffect(isActive, state.messages.size, state.sending, state.unconfirmedReply?.id) {
        if (!isActive || state.loadingThread || state.messages.isEmpty()) return@LaunchedEffect
        if (state.messages.lastOrNull()?.fromUser == true) userScrolledUp = false
        if (!userScrolledUp) conversationListState.scrollToConversationEnd()
    }
    // Keep the latest streamed text visible unless the user chooses to inspect
    // earlier messages; then pause auto-follow until they return to the bottom.
    LaunchedEffect(isActive, state.streamingReply.length) {
        if (!isActive || state.streamingReply.isBlank() || userScrolledUp) return@LaunchedEffect
        conversationListState.scrollToConversationEnd()
    }

    if (showUnconfirmedRecoveryDialog && (state.unconfirmedReply != null || state.reviewablePrompt != null)) {
        AlertDialog(
            onDismissRequest = { showUnconfirmedRecoveryDialog = false },
            title = { Text(atlasText("Avant de renvoyer", "Before sending again", "قبل الإرسال مجدداً")) },
            text = {
                Text(
                    atlasText(
                        "Cette réponse n’a pas été confirmée. Des outils peuvent déjà avoir été exécutés. Le prompt sera replacé dans l’éditeur uniquement; rien ne sera renvoyé avant que vous appuyiez vous-même sur Envoyer.",
                        "This reply was not confirmed. Tools may already have run. The prompt will be placed in the editor only; nothing is resent unless you press Send yourself.",
                        "لم يتم تأكيد هذا الرد. ربما تم تشغيل الأدوات بالفعل. سيُعاد وضع الطلب في المحرر فقط؛ ولن يُرسل شيء حتى تضغط على إرسال بنفسك.",
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.prepareFailedPromptForReview()
                        showUnconfirmedRecoveryDialog = false
                    },
                ) { Text(atlasText("Placer dans l’éditeur", "Put in editor", "وضع في المحرر")) }
            },
            dismissButton = {
                TextButton(onClick = { showUnconfirmedRecoveryDialog = false }) {
                    Text(
                        if (state.unconfirmedReply != null) {
                            atlasText("Garder le texte partiel", "Keep partial text", "الاحتفاظ بالنص الجزئي")
                        } else atlasText("Annuler", "Cancel", "إلغاء"),
                    )
                }
            },
        )
    }

    if (showPromptRetryConfirmation && state.retryablePrompt != null) {
        AlertDialog(
            onDismissRequest = { showPromptRetryConfirmation = false },
            title = { Text(atlasText("Renvoyer le prompt ?", "Send the prompt again?", "إرسال الطلب مجدداً؟")) },
            text = {
                Text(
                    atlasText(
                        "La demande précédente a peut-être atteint le serveur malgré l’erreur. Des outils peuvent déjà avoir été exécutés. Un nouvel envoi peut répéter ces actions.",
                        "The previous request may have reached the server despite the error. Tools may already have run. Sending again could repeat those actions.",
                        "ربما وصل الطلب السابق إلى الخادم رغم الخطأ. قد تكون الأدوات قد نُفذت بالفعل؛ وقد يؤدي الإرسال مجدداً إلى تكرارها.",
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPromptRetryConfirmation = false
                        viewModel.retryUnavailablePrompt()
                    },
                ) { Text(atlasText("Renvoyer", "Send again", "إرسال مجدداً")) }
            },
            dismissButton = {
                TextButton(onClick = { showPromptRetryConfirmation = false }) {
                    Text(atlasText("Annuler", "Cancel", "إلغاء"))
                }
            },
        )
    }

    if (showDeviceUnlockDialog) {
        AlertDialog(
            onDismissRequest = { showDeviceUnlockDialog = false },
            title = { Text(atlasText("Déverrouillage de l’appareil", "Device unlock", "إلغاء قفل الجهاز")) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = when {
                                savedAccount == null -> atlasText("Enregistrez ce compte pour activer le déverrouillage biométrique.", "Save this account to enable biometric unlock.", "احفظ هذا الحساب لتفعيل إلغاء القفل بالبصمة.")
                                savedAccount.canUseDeviceUnlock -> atlasText("Activé — une biométrie forte est requise.", "On — a strong biometric is required.", "مفعّل — يلزم استخدام بصمة قوية.")
                                else -> atlasText("Désactivé — votre mot de passe reste requis.", "Off — your account password is still required.", "متوقف — ستظل كلمة مرور الحساب مطلوبة.")
                            },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Switch(
                        checked = savedAccount?.canUseDeviceUnlock == true,
                        enabled = savedAccount != null && DeviceUnlockAuthenticator.isPlatformSupported(),
                        onCheckedChange = { enabled ->
                            savedAccount?.let { account ->
                                if (enabled) appViewModel.requestDeviceUnlockSetupForCurrentAccount()
                                else appViewModel.setSavedAccountDeviceUnlock(account.serverUrl, account.username, false)
                            }
                        },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showDeviceUnlockDialog = false }) {
                    Text(atlasText("Fermer", "Close", "إغلاق"))
                }
            },
        )
    }

    if (showWorkStatusDialog) {
        val work = state.mobileWorkStatus
        AlertDialog(
            onDismissRequest = { showWorkStatusDialog = false },
            title = { Text(atlasText("Mon activité", "My work status", "حالة أعمالي")) },
            text = {
                val workStatusError = state.workStatusError
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (state.workStatusLoading && work == null) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(atlasText("Vérification du statut du serveur…", "Checking status reported by the server…", "جارٍ التحقق من الحالة التي أبلغ عنها الخادم…"))
                    } else if (workStatusError != null && work == null) {
                        Text(workStatusError, color = MaterialTheme.colorScheme.error)
                    }
                    work?.let { snapshot ->
                        AgentIssueTrackerStatus(source = snapshot.trackers.github)
                        WorkStatusSection(
                            title = atlasText("Demandes de stock", "In-app stock requests", "طلبات المخزون"),
                            source = snapshot.inApp,
                            loading = state.workStatusLoading,
                            onLoadMore = { viewModel.loadWorkStatus(loadMore = true) },
                        )
                        val github = snapshot.trackers.github
                        if (github != null) {
                            WorkStatusSection(
                                title = atlasText("Problèmes signalés", "Reported issues", "البلاغات المرسلة"),
                                source = github,
                                loading = state.workStatusLoading,
                                openGitHubIssues = true,
                                onLoadMore = { viewModel.loadWorkStatus(loadMore = true) },
                            )
                        }
                    }
                    if (workStatusError != null && work != null) {
                        Text(workStatusError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    if (work == null && !state.workStatusLoading && state.workStatusError == null) {
                        Text(atlasText("Aucune donnée chargée.", "No status has been loaded yet.", "لم يتم تحميل الحالة بعد."))
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = refreshAgentWorkStatus,
                    enabled = !state.workStatusLoading,
                ) { Text(atlasText("Actualiser", "Refresh", "تحديث")) }
            },
            dismissButton = {
                TextButton(onClick = { showWorkStatusDialog = false }) {
                    Text(atlasText("Fermer", "Close", "إغلاق"))
                }
            },
        )
    }

    if (showHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showHistoryDialog = false },
            title = { Text(atlasText("Discussions synchronisées (Web & Mobile)", "Synced conversations (Web & mobile)", "المحادثات المتزامنة (الويب والهاتف)")) },
            text = {
                if (state.threads.isEmpty()) {
                    Text(
                        text = if (shouldOfferAgentHistoryRetry(state.error)) {
                            atlasText(
                                "Impossible de confirmer l’historique hors ligne. Réessayez lorsque la connexion est rétablie.",
                                "Could not confirm history while offline. Retry when the connection is restored.",
                                "تعذر تأكيد السجل دون اتصال. أعد المحاولة عند استعادة الاتصال.",
                            )
                        } else {
                            atlasText("Aucune discussion enregistrée sur ce compte pour le moment.", "No conversations are saved to this account yet.", "لا توجد محادثات محفوظة لهذا الحساب حتى الآن.")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (shouldOfferAgentHistoryRetry(state.error)) {
                            Text(
                                atlasText(
                                    "Historique non actualisé. Les discussions affichées peuvent être périmées; le serveur reste la référence.",
                                    "History could not be refreshed. These conversations may be stale; the server remains authoritative.",
                                    "تعذر تحديث السجل. قد تكون المحادثات المعروضة قديمة؛ الخادم هو المرجع.",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        state.threads.take(12).forEach { thread ->
                            val isCurrent = thread.id == state.activeThreadId
                            AgentHistoryThreadRow(
                                thread = thread,
                                isCurrent = isCurrent,
                                deleting = thread.id in state.deletingThreadIds,
                                sendingCurrent = isCurrent && state.sending,
                                language = selectedAppLanguage,
                                onSelect = {
                                    viewModel.selectThread(thread)
                                    showHistoryDialog = false
                                },
                                onDelete = { threadToDelete = thread; showHistoryDialog = false },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (viewModel.startNewConversation()) {
                            showHistoryDialog = false
                            onToast(newConversationToast)
                        }
                    },
                ) {
                    Text(atlasText("Nouvelle discussion", "New conversation", "محادثة جديدة"))
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (shouldOfferAgentHistoryRetry(state.error)) {
                        TextButton(onClick = { viewModel.refreshContext() }) {
                            Text(atlasText("Réessayer", "Try again", "أعد المحاولة"))
                        }
                    }
                    TextButton(onClick = { showHistoryDialog = false }) {
                        Text(atlasText("Fermer", "Close", "إغلاق"))
                    }
                }
            },
        )
    }

    threadToDelete?.let { thread ->
        AlertDialog(
            onDismissRequest = { threadToDelete = null },
            title = { Text(atlasText("Supprimer cette discussion ?", "Delete this conversation?", "حذف هذه المحادثة؟")) },
            text = {
                Text(if (thread.id == state.activeThreadId && state.sending) {
                    atlasText(
                        "Attendez la fin de la réponse avant de supprimer cette discussion.",
                        "Wait for the current reply to finish before deleting this conversation.",
                        "انتظر انتهاء الرد الحالي قبل حذف هذه المحادثة.",
                    )
                } else if (thread.id == state.activeThreadId && state.threadDirty) {
                    atlasText(
                        "Enregistrez d’abord les modifications non synchronisées comme copie séparée.",
                        "First save the unsynced edits as a separate copy.",
                        "احفظ التعديلات غير المتزامنة كنسخة منفصلة أولاً.",
                    )
                } else {
                    atlasText(
                        "La discussion ne sera retirée de l’historique qu’après confirmation du serveur.",
                        "This conversation will be removed from history only after the server confirms deletion.",
                        "لن تُزال هذه المحادثة من السجل إلا بعد تأكيد الخادم للحذف.",
                    )
                })
            },
            confirmButton = {
                TextButton(
                    onClick = { threadToDelete = null; viewModel.deleteThread(thread.id) },
                    enabled = !(thread.id == state.activeThreadId && (state.threadDirty || state.sending)),
                ) {
                    Text(atlasText("Supprimer", "Delete", "حذف"), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { threadToDelete = null }) {
                    Text(atlasText("Annuler", "Cancel", "إلغاء"))
                }
            },
        )
    }

    if (state.sensitiveConfirmation) {
        AlertDialog(
            onDismissRequest = viewModel::cancelSensitivePrompt,
            title = { Text(atlasText("Vérifiez avant d'envoyer", "Review before sending", "راجِع قبل الإرسال")) },
            text = {
                Text(atlasText(
                    "Atlas Agent peut se tromper. Votre message sera transmis au serveur Atlas et au fournisseur IA configuré. N'envoyez pas de mots de passe ni de données personnelles inutiles.",
                    "Atlas Agent can make mistakes. Your message will be sent to the Atlas server and configured AI provider. Do not include passwords or unnecessary personal data.",
                    "قد يخطئ مساعد Atlas. ستُرسل رسالتك إلى خادم Atlas ومزوّد الذكاء الاصطناعي المُعدّ. لا ترسل كلمات مرور أو بيانات شخصية غير ضرورية.",
                ))
            },
            confirmButton = { TextButton(onClick = viewModel::confirmSensitivePrompt) { Text(atlasText("Envoyer quand même", "Send anyway", "إرسال على أي حال")) } },
            dismissButton = { TextButton(onClick = viewModel::cancelSensitivePrompt) { Text(atlasText("Annuler", "Cancel", "إلغاء")) } },
        )
    }

    if (showQuickActionsDialog) {
        AlertDialog(
            onDismissRequest = { showQuickActionsDialog = false },
            title = { Text(atlasText("Actions rapides", "Quick actions", "إجراءات سريعة")) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                ) {
                    AgentInlineActions(
                        user = user,
                        appViewModel = appViewModel,
                        onSendPrompt = { prompt ->
                            showQuickActionsDialog = false
                            viewModel.sendPrompt(prompt, responseLanguage = selectedAppLanguage)
                        },
                        onNavigate = { suggestion ->
                            showQuickActionsDialog = false
                            onNavigate(suggestion)
                        },
                        onOpenWorkStatus = {
                            showQuickActionsDialog = false
                            showWorkStatusDialog = true
                            refreshAgentWorkStatus()
                        },
                        onOpenDeviceUnlock = {
                            showQuickActionsDialog = false
                            showDeviceUnlockDialog = true
                        },
                        onToast = onToast,
                        allowAssistantPrompts = quickPromptsEnabled,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showQuickActionsDialog = false }) {
                    Text(atlasText("Fermer", "Close", "إغلاق"))
                }
            },
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        // Keep the composer full-width and thumb-friendly across phone and tablet panes.
        val isTabletLayout = maxWidth >= 600.dp
        val compactComposer = maxHeight < 600.dp
        val showThinkingIndicator = state.sending && state.streamingReply.isBlank() && state.streamingTools.isEmpty()
        val composerSidePadding = if (isTabletLayout) 20.dp else density.screenPadding
        val composerSendTarget = if (isTabletLayout) 56.dp else 48.dp
        val motionEnabled = LocalAtlasAnimationsEnabled.current
        val showPinnedQuickActions = shouldShowPinnedAgentQuickActions(
            isActive = isActive,
            isTabletLayout = isTabletLayout,
            hasMessages = state.messages.isNotEmpty(),
            quotaLocked = quotaLocked,
            loadingContext = state.loadingContext,
            loadingThread = state.loadingThread,
        )
        val quickActionsBarClearance = if (showPinnedQuickActions) 52.dp else 0.dp
        val quickActionsPanelEnabled = !state.sending && !state.loadingContext && !state.loadingThread &&
            state.savingThreadIds.isEmpty() && state.recoveringOperationIds.isEmpty()
        val compactQuickPrompts = buildList {
            quickPrompts.firstOrNull()?.let {
                add(atlasText("Stock", "Stock", "المخزون") to it)
            }
            if (state.policy?.isAdmin == true) {
                quickPrompts.getOrNull(1)?.let {
                    add(atlasText("Ventes du jour", "Today's sales", "مبيعات اليوم") to it)
                }
            }
            quickPrompts.lastOrNull()?.let {
                add(atlasText("Demandes scan", "Scan requests", "طلبات المسح") to it)
            }
        }
        var composerVisible by remember { mutableStateOf(false) }
        var composerHeightPx by remember { mutableIntStateOf(0) }
        val composerClearance = with(LocalDensity.current) { composerHeightPx.toDp() + 20.dp }
        LaunchedEffect(isActive) {
            composerVisible = isActive
        }
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize()) {
                LazyColumn(
                    state = conversationListState,
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(conversationScrollConnection),
                    contentPadding = PaddingValues(
                        start = density.screenPadding,
                        end = density.screenPadding,
                        top = density.cardMargin + LocalAtlasFloatingTopBarPadding.current,
                        // Leave enough scroll room for the floating composer, while letting
                        // older content continue underneath its translucent rounded edges.
                        bottom = (if (composerVisible) composerClearance else 16.dp) + quickActionsBarClearance,
                    ),
                    verticalArrangement = Arrangement.spacedBy(density.itemGap),
                ) {
                    if (shouldShowAgentChatSkeleton(state)) {
                        item(key = "agent_loading") {
                            AgentStartupLoadingCard()
                        }
                    }
                    if (!isTabletLayout && state.messages.isEmpty() && !state.loadingContext && !state.loadingThread && !quotaLocked) {
                        item(key = "agent_quick_controls") {
                            OutlinedButton(
                                onClick = { showQuickActionsDialog = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        atlasText("Actions rapides", "Quick actions", "إجراءات سريعة"),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        atlasText("Profil, préférences et outils", "Profile, settings and tools", "الملف الشخصي والإعدادات والأدوات"),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(Icons.Outlined.ExpandMore, contentDescription = null, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                    if (!isTabletLayout && state.messages.isEmpty() && !state.loadingContext && !state.loadingThread && !quotaLocked) {
                        item(key = "agent_quick_prompts") {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                quickPrompts.forEach { prompt ->
                                    AssistChip(onClick = { viewModel.sendPrompt(prompt, responseLanguage = selectedAppLanguage) }, label = { Text(prompt, style = MaterialTheme.typography.bodySmall) })
                                }
                            }
                        }
                    }

                    if (!isTabletLayout && state.messages.isEmpty() && !state.loadingContext && !state.loadingThread && visibleNextActions.isNotEmpty() && !quotaLocked) {
                        item(key = "agent_suggestions_hdr") {
                            AtlasSectionHeader(title = atlasText("Actions suggérées par l'IA", "AI suggestions", "اقتراحات الذكاء الاصطناعي"))
                        }
                        items(
                            items = visibleNextActions,
                            key = { "suggestion_${it.title}_${it.priority}" },
                        ) { item ->
                            val suggestionPrompt = atlasText(
                                "Aide-moi sur : ${item.title} (${item.detail})",
                                "Help me with: ${item.title} (${item.detail})",
                                "ساعدني في: ${item.title} (${item.detail})",
                            )
                            AtlasCard(
                                onClick = { viewModel.sendPrompt(suggestionPrompt, responseLanguage = selectedAppLanguage) },
                                padding = 12.dp,
                            ) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                if (item.detail.isNotBlank()) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = item.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    items(state.messages, key = { it.id }) { msg ->
                        Column(Modifier.fillMaxWidth()) {
                            ChatBubbleRow(
                                message = msg,
                                approvingId = state.approvingId,
                                onCopy = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("Atlas", if (msg.fromUser) msg.text else localizedAgentText(msg.text, selectedAppLanguage)))
                                    onToast("Réponse copiée.")
                                },
                                onApprove = { proposalId -> viewModel.approveProposal(msg.id, proposalId) },
                                onNavigate = onNavigate,
                                onThemeChoice = { messageId, mode -> viewModel.selectThemeOption(messageId, mode) },
                            )
                        }
                    }
                    state.unconfirmedReply?.let { partial ->
                        item(key = "agent_unconfirmed_${partial.id}") {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                ChatBubbleRow(
                                    message = partial,
                                    approvingId = state.approvingId,
                                    onCopy = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("Atlas Agent", partial.text))
                                        onToast("Texte partiel copié.")
                                    },
                                    onApprove = {},
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = { showUnconfirmedRecoveryDialog = true }) {
                                        Text(atlasText("Revoir le prompt", "Review prompt", "مراجعة الطلب"))
                                    }
                                    TextButton(onClick = viewModel::dismissFailedStreamRecovery) {
                                        Text(atlasText("Masquer", "Dismiss", "إخفاء"))
                                    }
                                }
                            }
                        }
                    }
                    if (state.updateConversationActive) {
                        item(key = "agent_update_controls") {
                            AgentUpdateControls(
                                state = updateState,
                                checkApprovalPending = state.updateCheckApprovalPending,
                                onCheck = { viewModel.approveUpdateCheck() },
                                onDownload = { info -> appViewModel.startUpdateDownload(overrideInfo = info) },
                                onInstall = { appViewModel.installDownloadedUpdate(context) },
                            )
                        }
                    }

                    navigationSuggestion?.let { suggestion ->
                        item(key = "agent_navigation_${state.messages.lastOrNull { it.fromUser }?.id}") {
                            val targetLabel = when (suggestion.destination) {
                                AgentNavigationDestination.HOME -> atlasText("Accueil", "Home", "الرئيسية")
                                AgentNavigationDestination.PRODUCTS -> atlasText("Produits et stock", "Products and inventory", "المنتجات والمخزون")
                                AgentNavigationDestination.SALES -> atlasText("Ventes", "Sales", "المبيعات")
                                AgentNavigationDestination.BALANCE_REPORT -> atlasText("Rapports financiers", "Finance reports", "التقارير المالية")
                                AgentNavigationDestination.EMPLOYEES -> atlasText("Employés", "Employees", "الموظفون")
                                AgentNavigationDestination.SCAN -> atlasText("Scan", "Scan", "المسح")
                                AgentNavigationDestination.NOTIFICATIONS -> atlasText("Notifications", "Notifications", "الإشعارات")
                                AgentNavigationDestination.SETTINGS -> atlasText("Paramètres", "Settings", "الإعدادات")
                                AgentNavigationDestination.PROFILE -> atlasText("Profil", "Profile", "الملف الشخصي")
                                AgentNavigationDestination.DATA_STORAGE -> atlasText("Stockage des données", "Data storage", "تخزين البيانات")
                            }
                            val dateRange = if (suggestion.fromDate != null && suggestion.toDate != null) {
                                " · ${suggestion.fromDate} → ${suggestion.toDate}"
                            } else ""
                            AtlasCard(onClick = { onNavigate(suggestion) }, padding = 10.dp) {
                                Text(
                                    atlasText("Ouvrir une rubrique Atlas", "Open an Atlas area", "افتح قسماً في Atlas"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    "$targetLabel$dateRange",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }

                    if (state.streamingReply.isNotBlank() || state.streamingTools.isNotEmpty()) {
                        item(key = "agent_streaming_reply") {
                            ChatBubbleRow(
                                message = AgentViewModel.ChatMessage(
                                    fromUser = false,
                                    text = state.streamingReply,
                                    tools = state.streamingTools,
                                ),
                                approvingId = state.approvingId,
                                onCopy = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("Atlas Agent", state.streamingReply))
                                    onToast("Réponse copiée.")
                                },
                                onApprove = {},
                                isStreaming = state.sending,
                            )
                        }
                    }

                    if (showThinkingIndicator) {
                        item(key = "agent_working_status") {
                            AgentTypingIndicator(
                                label = agentLoadingLabel,
                                elapsedLabel = agentElapsedLabel,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    if (!state.error.isNullOrBlank()) {
                        item(key = "agent_err") {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                AtlasErrorCard(
                                    title = if (state.threadConflict) {
                                        atlasText("Conflit de discussion", "Conversation conflict", "تعارض المحادثة")
                                    } else {
                                        atlasText("Réponse IA indisponible", "AI response unavailable", "تعذّرت استجابة الذكاء الاصطناعي")
                                    },
                                    message = atlasNotice(state.error.orEmpty(), LocalAtlasLanguage.current),
                                )
                                AgentConversationErrorActions(
                                    conflict = state.threadConflict,
                                    showRetry = (state.retryablePrompt != null && !state.threadDirty && state.unresolvedOperations.isEmpty()) ||
                                        (state.retryableThreadId != null && !state.threadDirty),
                                    showKeepCopy = state.threadDirty && state.messages.isNotEmpty(),
                                    onReload = viewModel::reloadConflictedThread,
                                    onRetry = {
                                        if (state.retryablePrompt != null) showPromptRetryConfirmation = true
                                        else viewModel.retryFailedThreadLoad()
                                    },
                                    onKeepCopy = viewModel::keepConflictAsSeparateCopy,
                                )
                                if (state.reviewablePrompt != null && state.unconfirmedReply == null) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(onClick = { showUnconfirmedRecoveryDialog = true }) {
                                            Text(atlasText("Revoir le prompt", "Review prompt", "مراجعة الطلب"))
                                        }
                                        TextButton(onClick = viewModel::dismissFailedStreamRecovery) {
                                            Text(atlasText("Ignorer", "Dismiss", "تجاهل"))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (state.unresolvedOperations.isNotEmpty()) {
                        item(key = "agent_pending_recovery") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (unconfirmedPendingOperations.isNotEmpty()) {
                                    Text(
                                        atlasText("Sauvegarde à vérifier", "Save needs verification", "الحفظ يحتاج إلى التحقق"),
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                }
                                state.unresolvedOperations.forEach { pending ->
                                    if (isAgentPendingOperationSaving(pending, state.savingThreadIds)) {
                                        AtlasCard(padding = 12.dp) {
                                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(
                                                    atlasText("Enregistrement en cours", "Saving conversation", "جارٍ حفظ المحادثة"),
                                                    style = MaterialTheme.typography.titleSmall,
                                                )
                                                Text(pending.title.ifBlank { "Pending conversation" }, style = MaterialTheme.typography.labelLarge)
                                                LinearProgressIndicator(Modifier.fillMaxWidth())
                                                Text(
                                                    atlasText(
                                                        "En attente de la confirmation du serveur. Le snapshot chiffré reste protégé sur cet appareil.",
                                                        "Waiting for the server's save acknowledgement. The encrypted snapshot remains protected on this device.",
                                                        "بانتظار تأكيد الحفظ من الخادم. تبقى اللقطة المشفرة محفوظة على هذا الجهاز.",
                                                    ),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    } else {
                                        AtlasErrorCard(
                                            title = pending.title.ifBlank { "Pending conversation" },
                                            message = if (state.historyCapability?.supportsOperationReceipts == true) atlasText(
                                                "Accusé d’opération introuvable. Le texte chiffré est conservé; toute relecture utilise uniquement le même identifiant d’opération.",
                                                "No matching operation receipt was found. The encrypted text is preserved; replay, when available, uses only the same operation ID.",
                                                "لم يتم العثور على إيصال العملية. النص المشفر محفوظ وأي إعادة تشغيل تستخدم معرّف العملية نفسه فقط.",
                                            ) else atlasText(
                                                "Ce serveur n’annonce pas les reçus d’opération. L’enregistrement n’est pas confirmé; le texte chiffré est conservé sans nouvelle tentative automatique.",
                                                "This server does not advertise operation receipts. The save is unconfirmed; encrypted text is preserved without an automatic retry.",
                                                "هذا الخادم لا يعلن عن إيصالات العمليات. الحفظ غير مؤكد والنص المشفر محفوظ دون إعادة محاولة تلقائية.",
                                            ),
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            TextButton(enabled = !state.sending, onClick = {
                                                val transcript = pending.messages.joinToString("\n\n") { "${it.role}: ${it.text}" }
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                cm?.setPrimaryClip(ClipData.newPlainText("Atlas Agent pending conversation", transcript))
                                                onToast(pendingTextCopiedToast)
                                            }) {
                                                Text(atlasText("Copier le texte", "Copy text", "نسخ النص"))
                                            }
                                            TextButton(
                                                enabled = !state.sending && state.savingThreadIds.isEmpty() &&
                                                    state.recoveringOperationIds.isEmpty() &&
                                                    state.historyCapability?.supportsWorkerHistory == true,
                                                onClick = { viewModel.keepPendingOperationAsCopy(pending.operationId) },
                                            ) {
                                                Text(if (pending.operationId in state.recoveringOperationIds) {
                                                    atlasText("Récupération…", "Recovering…", "جارٍ الاسترداد…")
                                                } else {
                                                    atlasText("Récupérer comme nouvelle discussion", "Recover as a new conversation", "استعادة كمحادثة جديدة")
                                                })
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (!state.recoveryMessage.isNullOrBlank()) {
                        item(key = "agent_recovery_message") {
                            Text(state.recoveryMessage.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    item(key = "agent_ai_disclaimer") {
                        AnimatedVisibility(
                            visible = !state.sending && state.messages.lastOrNull()?.fromUser == false,
                            enter = if (motionEnabled) {
                                fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                                    slideInVertically(
                                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                                        initialOffsetY = { height -> height / 12 },
                                    )
                            } else EnterTransition.None,
                            exit = if (motionEnabled) {
                                fadeOut(tween(100, easing = FastOutSlowInEasing)) +
                                    slideOutVertically(
                                        animationSpec = tween(110, easing = FastOutSlowInEasing),
                                        targetOffsetY = { height -> height / 16 },
                                    )
                            } else ExitTransition.None,
                        ) {
                            AgentAiDisclaimer(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp))
                        }
                    }

                }
                if (showPinnedQuickActions) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = if (isTabletLayout) 16.dp else 12.dp)
                            .padding(bottom = composerClearance + 4.dp),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        shadowElevation = 3.dp,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AssistChip(
                                onClick = { showQuickActionsDialog = true },
                                enabled = quickActionsPanelEnabled,
                                label = { Text(atlasText("Actions rapides", "Quick actions", "إجراءات سريعة")) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                            )
                            compactQuickPrompts.forEach { (label, prompt) ->
                                AssistChip(
                                    onClick = { viewModel.sendPrompt(prompt, responseLanguage = selectedAppLanguage) },
                                    enabled = quickPromptsEnabled,
                                    label = { Text(label) },
                                )
                            }
                        }
                    }
                }
                if (!showThinkingIndicator && userScrolledUp && conversationListState.canScrollForward && state.messages.isNotEmpty()) {
                    SmallFloatingActionButton(
                        onClick = {
                            scope.launch {
                                conversationListState.scrollToConversationEnd()
                                userScrolledUp = false
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 16.dp, bottom = composerClearance + quickActionsBarClearance + 8.dp),
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowDown,
                            contentDescription = atlasText("Aller aux derniers messages", "Jump to latest messages", "الانتقال إلى أحدث الرسائل"),
                        )
                    }
                }
            }

            AnimatedVisibility(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                visible = composerVisible,
                enter = if (motionEnabled) {
                    fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                        slideInVertically(
                            animationSpec = tween(260, easing = FastOutSlowInEasing),
                            initialOffsetY = { height -> height / 3 },
                        ) + scaleIn(tween(220, easing = FastOutSlowInEasing), initialScale = 0.98f)
                } else EnterTransition.None,
                exit = if (motionEnabled) {
                    fadeOut(tween(140, easing = FastOutSlowInEasing)) +
                        slideOutVertically(tween(180, easing = FastOutSlowInEasing)) { height -> height / 5 } +
                        scaleOut(tween(140, easing = FastOutSlowInEasing), targetScale = 0.98f)
                } else ExitTransition.None,
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(
                        horizontal = if (isTabletLayout) 16.dp else 12.dp,
                        vertical = 6.dp,
                    ).onSizeChanged { composerHeightPx = it.height },
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp,
                    shadowElevation = 4.dp,
                ) {
                    Row(
                    modifier = Modifier.fillMaxWidth().padding(
                        horizontal = if (isTabletLayout) composerSidePadding else 12.dp,
                        vertical = if (compactComposer) 4.dp else 8.dp,
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AtlasTextField(
                        value = state.input,
                        onValueChange = viewModel::onInputChange,
                        label = if (quotaLocked) {
                            atlasText("Quota IA atteint — réinitialisation automatique…", "AI quota reached — resets automatically…", "تم بلوغ حصة الذكاء الاصطناعي — تُجدّد تلقائيًا…")
                        } else {
                            atlasText("Message à l’assistant Atlas", "Message Atlas Assistant", "رسالة إلى مساعد Atlas")
                        },
                        placeholder = atlasText("Écrivez votre question…", "Write your question…", "اكتب سؤالك…"),
                        imeAction = ImeAction.Send,
                        enabled = !state.sending && !state.loadingThread && !quotaLocked,
                        onDone = { viewModel.sendPrompt(responseLanguage = selectedAppLanguage) },
                        // Keep the chat focused after IME Send; dismissing the keyboard here
                        // could race the shell's back handler and navigate away from Agent.
                        clearFocusOnSend = false,
                        singleLine = false,
                        modifier = Modifier.weight(1f)
                            .heightIn(
                                min = if (isTabletLayout) 64.dp else 56.dp,
                                max = if (compactComposer) 92.dp else if (isTabletLayout) 168.dp else 132.dp,
                            )
                            .onPreviewKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown && event.key == Key.Enter && !event.isShiftPressed) {
                                    if (state.input.isNotBlank() && !state.sending && !state.loadingThread && !quotaLocked) {
                                        viewModel.sendPrompt(responseLanguage = selectedAppLanguage)
                                    }
                                    true
                                } else {
                                    false
                                }
                            },
                    )
                    Spacer(Modifier.width(6.dp))
                    IconButton(
                        onClick = { viewModel.sendPrompt(responseLanguage = selectedAppLanguage) },
                        modifier = Modifier.size(composerSendTarget),
                        enabled = state.input.isNotBlank() && !state.sending && !state.loadingThread && !quotaLocked,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Send,
                            contentDescription = atlasText("Envoyer", "Send", "إرسال"),
                            tint = if (quotaLocked) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                }
            }
        }
    }
}

@Composable
fun AtlasAgentMascot(
    modifier: Modifier = Modifier,
    isTyping: Boolean = false,
    isThinking: Boolean = false,
) {
    val motionEnabled = LocalAtlasAnimationsEnabled.current
    val isEngaged = isTyping || isThinking
    val transition = rememberInfiniteTransition(label = "atlas-agent-mascot")
    var blinkClosed by remember { mutableStateOf(false) }
    LaunchedEffect(motionEnabled, isEngaged) {
        blinkClosed = false
        if (!motionEnabled) return@LaunchedEffect
        while (true) {
            delay(if (isEngaged) 900L else 2_500L)
            blinkClosed = true
            delay(110L)
            blinkClosed = false
        }
    }
    val eyeScale by animateFloatAsState(
        targetValue = if (motionEnabled && blinkClosed) 0.15f else 1f,
        animationSpec = tween(90),
        label = "atlas-agent-eye-blink",
    )
    val gaze by transition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isEngaged) 440 else 1_300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "atlas-agent-eye-gaze",
    )
    val bob by transition.animateFloat(
        initialValue = -1.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(1_700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "atlas-agent-mascot-bob",
    )
    val tilt by transition.animateFloat(
        initialValue = -2f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(
            animation = tween(2_300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "atlas-agent-mascot-tilt",
    )
    val mascotColors = atlasAgentMascotColors(LocalAtlasDarkTheme.current)

    Box(
        modifier = modifier
            .graphicsLayer {
                translationY = if (motionEnabled) bob else 0f
                rotationZ = if (motionEnabled) tilt else 0f
            }
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(mascotColors.faceGradientStart, mascotColors.faceGradientEnd))),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(2) {
                    AtlasAgentMascotEye(
                        colors = mascotColors,
                        eyeScale = eyeScale,
                        gaze = if (motionEnabled && isEngaged) gaze else 0f,
                    )
                }
            }
            Canvas(Modifier.padding(top = 1.dp).width(11.dp).height(5.dp)) {
                val smilePath = Path().apply {
                    moveTo(0f, size.height * 0.35f)
                    quadraticTo(size.width * 0.5f, size.height * 1.25f, size.width, size.height * 0.35f)
                }
                drawPath(
                    path = smilePath,
                    color = mascotColors.smile,
                    style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }
        Icon(
            imageVector = Icons.Outlined.AutoAwesome,
            contentDescription = null,
            tint = mascotColors.sparkle.copy(alpha = 0.9f),
            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(9.dp),
        )
    }
}

@Composable
private fun AtlasAgentMascotEye(
    colors: AtlasAgentMascotColors,
    eyeScale: Float,
    gaze: Float,
) {
    Box(
        modifier = Modifier
            .size(width = 7.dp, height = 9.dp)
            .graphicsLayer { scaleY = eyeScale }
            .clip(CircleShape)
            .background(colors.eyeWhite),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = 3.dp, height = 4.dp)
                .graphicsLayer { translationX = gaze * 1.25f }
                .clip(CircleShape)
                .background(colors.pupil),
        )
    }
}

/**
 * Shared live Quota card used in Settings AND inside Atlas Agent (`GET /api/agent/policy`).
 */
@Composable
fun AgentQuotaCard(
    policy: AgentPolicyDto?,
    onRefresh: () -> Unit,
) {
    AtlasCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Outlined.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = atlasText("Atlas Agent IA — Quotas & Limites", "Atlas Agent AI — quotas & limits", "مساعد Atlas — الحصص والحدود"),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            policy?.let { p ->
                AtlasChip(
                    text = when {
                        p.blocked -> atlasText("Suspendu", "Suspended", "موقوف")
                        p.isAdmin -> atlasText("Admin · Illimité", "Admin · Unlimited", "مدير · غير محدود")
                        p.isExhausted -> atlasText("Limite atteinte", "Limit reached", "تم بلوغ الحد")
                        else -> atlasText("Actif", "Active", "نشط")
                    },
                    tone = when {
                        p.blocked || p.isExhausted -> AtlasTone.DANGER
                        p.isAdmin -> AtlasTone.INFO
                        else -> AtlasTone.POSITIVE
                    },
                )
            }
            IconButton(onClick = onRefresh) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = atlasText("Actualiser le quota", "Refresh quota", "تحديث الحصة"),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        if (policy == null) {
            AtlasShimmer {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    AtlasSkeletonBlock(Modifier.fillMaxWidth(0.7f).height(12.dp))
                    repeat(2) {
                        AtlasSkeletonBlock(Modifier.fillMaxWidth().height(9.dp), RoundedCornerShape(99.dp))
                    }
                }
            }
        } else {
            AgentQuotaBarsContent(policy = policy, compact = false)
        }
    }
}

@Composable
fun AgentQuotaBarsContent(
    policy: AgentPolicyDto,
    compact: Boolean,
) {
    val quotaLocale = Locale.forLanguageTag(LocalAtlasLanguage.current.tag)
    val nf = remember(quotaLocale) { NumberFormat.getIntegerInstance(quotaLocale) }

    if (policy.blocked) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = Atlas.palette.danger.copy(alpha = 0.12f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.HourglassBottom,
                    contentDescription = null,
                    tint = Atlas.palette.danger,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = atlasText("Accès Atlas Agent suspendu sur ce compte. Contactez un administrateur pour le rétablir.", "Atlas Agent access is suspended for this account. Contact an administrator to restore it.", "تم تعليق الوصول إلى مساعد Atlas لهذا الحساب. تواصل مع المدير لإعادته."),
                    style = MaterialTheme.typography.bodySmall,
                    color = Atlas.palette.danger,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        return
    }

    if (policy.isDailyExhausted || policy.isWeeklyExhausted) {
        val waitText = if (policy.isDailyExhausted) {
            atlasText(
                "Limite quotidienne atteinte — réinitialisation ${formatQuotaWait(policy.dailyResetsAt, "minuit UTC")}",
                "Daily limit reached — resets ${formatQuotaWait(policy.dailyResetsAt, "at midnight UTC")}",
                "تم بلوغ الحد اليومي — يُعاد الضبط ${formatQuotaWait(policy.dailyResetsAt, "منتصف الليل UTC")}",
            )
        } else {
            atlasText(
                "Limite hebdomadaire atteinte — réinitialisation ${formatQuotaWait(policy.weeklyResetsAt, "lundi 00:00 UTC")}",
                "Weekly limit reached — resets ${formatQuotaWait(policy.weeklyResetsAt, "Monday at 00:00 UTC")}",
                "تم بلوغ الحد الأسبوعي — يُعاد الضبط ${formatQuotaWait(policy.weeklyResetsAt, "الاثنين 00:00 UTC")}",
            )
        }
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = Atlas.palette.danger.copy(alpha = 0.12f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.HourglassBottom,
                    contentDescription = null,
                    tint = Atlas.palette.danger,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = waitText,
                    style = MaterialTheme.typography.bodySmall,
                    color = Atlas.palette.danger,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    // Daily bar
    val animatedDaily by androidx.compose.animation.core.animateFloatAsState(
        targetValue = policy.dailyFraction,
        label = "quota_daily_bar",
    )
    val animatedWeekly by androidx.compose.animation.core.animateFloatAsState(
        targetValue = policy.weeklyFraction,
        label = "quota_weekly_bar",
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (policy.isAdmin) {
                atlasText("Quota quotidien · Illimité", "Daily quota · Unlimited", "الحصة اليومية · غير محدودة")
            } else {
                atlasText("Quota quotidien", "Daily quota", "الحصة اليومية")
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "${nf.format(policy.dailyUsed)} / ${nf.format(policy.dailyLimit)} ${atlasText("jetons", "tokens", "رمز")}",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            modifier = Modifier.weight(1f),
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
        )
    }
    Spacer(Modifier.height(4.dp))
    LinearProgressIndicator(
        progress = { animatedDaily },
        modifier = Modifier
            .fillMaxWidth()
            .height(7.dp)
            .clip(RoundedCornerShape(4.dp)),
        color = when {
            policy.isDailyExhausted -> Atlas.palette.danger
            !policy.isAdmin && policy.dailyFraction > 0.8f -> Atlas.palette.warning
            else -> MaterialTheme.colorScheme.primary
        },
    )
    if (!compact) {
        Spacer(Modifier.height(3.dp))
        Text(
            text = atlasText(
                "Renouvellement ${formatQuotaWait(policy.dailyResetsAt, "à minuit UTC chaque jour")}",
                "Resets ${formatQuotaWait(policy.dailyResetsAt, "at midnight UTC each day")}",
                "يُعاد الضبط ${formatQuotaWait(policy.dailyResetsAt, "منتصف الليل UTC يوميًا")}",
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    Spacer(Modifier.height(8.dp))

    // Weekly bar
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (policy.isAdmin) {
                atlasText("Quota hebdomadaire · Illimité", "Weekly quota · Unlimited", "الحصة الأسبوعية · غير محدودة")
            } else {
                atlasText("Quota hebdomadaire", "Weekly quota", "الحصة الأسبوعية")
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "${nf.format(policy.weeklyUsed)} / ${nf.format(policy.weeklyLimit)} ${atlasText("jetons", "tokens", "رمز")}",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            modifier = Modifier.weight(1f),
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
        )
    }
    Spacer(Modifier.height(4.dp))
    LinearProgressIndicator(
        progress = { animatedWeekly },
        modifier = Modifier
            .fillMaxWidth()
            .height(7.dp)
            .clip(RoundedCornerShape(4.dp)),
        color = when {
            policy.isWeeklyExhausted -> Atlas.palette.danger
            !policy.isAdmin && policy.weeklyFraction > 0.8f -> Atlas.palette.warning
            else -> MaterialTheme.colorScheme.primary
        },
    )
    if (!compact) {
        Spacer(Modifier.height(3.dp))
        Text(
            text = atlasText(
                "Renouvellement ${formatQuotaWait(policy.weeklyResetsAt, "lundi à 00:00 UTC")}",
                "Resets ${formatQuotaWait(policy.weeklyResetsAt, "Monday at 00:00 UTC")}",
                "يُعاد الضبط ${formatQuotaWait(policy.weeklyResetsAt, "الاثنين 00:00 UTC")}",
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun formatQuotaWait(iso: String?, fallback: String): String {
    val language = LocalAtlasLanguage.current
    val locale = Locale.forLanguageTag(language.tag)
    val scheduledText = atlasText("prévu à $fallback", "scheduled for $fallback", "مجدول في $fallback")
    if (iso.isNullOrBlank()) return scheduledText
    val wait = runCatching {
        val target = Instant.parse(iso)
        val minutes = Duration.between(Instant.now(), target).toMinutes()
        val pattern = if (language == ma.etherealmber.atlascommerce.core.AppLanguage.FRENCH) {
            "dd/MM HH:mm 'UTC'"
        } else {
            "MMM d, HH:mm 'UTC'"
        }
        val stamp = DateTimeFormatter.ofPattern(pattern, locale)
            .withZone(ZoneOffset.UTC)
            .format(target)
        minutes to stamp
    }.getOrNull() ?: return scheduledText

    val (minutes, stamp) = wait
    if (minutes <= 0) return atlasText("à $stamp", "at $stamp", "في $stamp")
    val hours = minutes / 60
    val remainder = minutes % 60
    return if (hours > 0) {
        atlasText(
            "dans ${hours}h ${remainder}min ($stamp)",
            "in ${hours}h ${remainder}m ($stamp)",
            "خلال ${hours} س و${remainder} د ($stamp)",
        )
    } else {
        atlasText("dans ${remainder} min ($stamp)", "in ${remainder} min ($stamp)", "خلال ${remainder} د ($stamp)")
    }
}

@Composable
private fun AgentIssueTrackerStatus(
    source: ma.etherealmber.atlascommerce.data.model.WorkStatusSourceDto?,
) {
    val detail = when {
        source == null -> atlasText(
            "Le serveur n’a fourni aucun statut du suivi GitHub. Je ne peux pas confirmer s’il est configuré.",
            "The server provided no GitHub tracker status. I can’t verify whether it is configured.",
            "لم يقدّم الخادم حالة متعقّب GitHub. لا يمكنني التحقق مما إذا كان مُعدّاً.",
        )
        issueTrackerSetupState(source.availability) == IssueTrackerSetupState.AVAILABLE -> atlasText(
            "Le serveur signale que le flux GitHub est disponible.",
            "The server reports that the GitHub issue feed is available.",
            "يفيد الخادم بأن موجز مشكلات GitHub متاح.",
        )
        issueTrackerSetupState(source.availability) == IssueTrackerSetupState.NOT_CONFIGURED -> atlasText(
            "Le serveur signale que le suivi GitHub n’est pas configuré.",
            "The server reports that GitHub issue tracking is not configured.",
            "يفيد الخادم بأن تتبّع مشكلات GitHub غير مُعدّ.",
        )
        else -> atlasText(
            "Le flux GitHub est indisponible ou inconnu. Sa configuration ne peut pas être vérifiée.",
            "The GitHub feed is unavailable or unknown; its setup cannot be verified.",
            "موجز GitHub غير متاح أو حالته مجهولة؛ لا يمكن التحقق من إعداده.",
        )
    }
    AtlasCard(padding = 12.dp) {
        Text(atlasText("Statut du suivi des problèmes", "Issue tracker status", "حالة متعقّب المشكلات"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(3.dp))
        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(atlasText("État rapporté par le serveur", "Status reported by the server", "الحالة حسب تقرير الخادم"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun WorkStatusSection(
    title: String,
    source: ma.etherealmber.atlascommerce.data.model.WorkStatusSourceDto,
    loading: Boolean,
    openGitHubIssues: Boolean = false,
    onLoadMore: () -> Unit,
) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        if (source.availability != "available") {
            Text(
                atlasText("Cette source n'est pas disponible. Cela ne signifie pas qu'il n'y a aucun travail.", "This source is unavailable; that does not mean there is no work.", "هذا المصدر غير متاح، ولا يعني ذلك عدم وجود أعمال."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (source.items.isEmpty()) {
            Text(
                atlasText("Aucun élément visible sur cette page.", "No visible items on this page.", "لا توجد عناصر ظاهرة في هذه الصفحة."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            source.items.forEach { item ->
                val issueUrl = item.url?.takeIf { url ->
                    openGitHubIssues && runCatching {
                        val parsed = java.net.URI(url)
                        parsed.scheme.equals("https", ignoreCase = true) &&
                            parsed.host.equals("github.com", ignoreCase = true)
                    }.getOrDefault(false)
                }
                AtlasCard(
                    padding = 9.dp,
                    onClick = issueUrl?.let { url ->
                        {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                            Unit
                        }
                    },
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(item.title?.takeIf { it.isNotBlank() } ?: atlasText("Sans titre", "Untitled", "بلا عنوان"), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = buildString {
                                append(item.status)
                                if (item.updatedAt != null) append(" · ").append(item.updatedAt)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (issueUrl != null) {
                            Text(
                                atlasText("Ouvrir l’issue GitHub", "Open GitHub issue", "فتح مشكلة GitHub"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
        if (source.nextCursor != null) {
            TextButton(onClick = onLoadMore, enabled = !loading) {
                Text(atlasText("Charger la suite", "Load more", "تحميل المزيد"))
            }
        }
    }
}

@Composable
private fun AgentUpdateControls(
    state: UpdateState,
    checkApprovalPending: Boolean,
    onCheck: () -> Unit,
    onDownload: (ma.etherealmber.atlascommerce.core.update.UpdateInfo) -> Unit,
    onInstall: () -> Unit,
) {
    val title: String
    val detail: String
    when (state) {
        UpdateState.Idle -> {
            title = atlasText("Mises à jour", "App updates", "تحديثات التطبيق")
            detail = atlasText("Aucune vérification en cours.", "No update check is running.", "لا يوجد تحقق جارٍ.")
        }
        UpdateState.Checking -> {
            title = atlasText("Vérification en cours", "Checking for updates", "جارٍ التحقق من التحديثات")
            detail = atlasText("Recherche des dernières versions…", "Looking for the latest version…", "جارٍ البحث عن أحدث إصدار…")
        }
        is UpdateState.UpToDate -> {
            title = atlasText("Atlas est à jour", "Atlas is up to date", "تطبيق Atlas محدّث")
            detail = atlasText("Aucune mise à jour n’est nécessaire.", "No update is needed.", "لا حاجة إلى تحديث.")
        }
        is UpdateState.Available -> {
            title = atlasText("Mise à jour ${state.info.displayVersion} disponible", "Update ${state.info.displayVersion} available", "التحديث ${state.info.displayVersion} متاح")
            detail = state.info.effectiveNotes.ifBlank { atlasText("Vous pouvez télécharger cette version.", "This version is ready to download.", "هذا الإصدار جاهز للتنزيل.") }
        }
        is UpdateState.Downloading -> {
            title = atlasText("Téléchargement en cours", "Download in progress", "جارٍ التنزيل")
            detail = state.percent?.let { "$it% · ${state.info.displayVersion}" } ?: state.info.displayVersion
        }
        is UpdateState.ReadyToInstall -> {
            title = atlasText("Prête à installer", "Ready to install", "جاهز للتثبيت")
            detail = if (state.awaitingInstallPermission) {
                atlasText(
                    "Autorisez l’installation de l’application dans les réglages Android, puis revenez ici et approuvez à nouveau.",
                    "Allow app installation in Android settings, then return here and approve again.",
                    "اسمح بتثبيت التطبيق في إعدادات Android، ثم عد إلى هنا ووافق مرة أخرى.",
                )
            } else {
                atlasText("La version ${state.info.displayVersion} est téléchargée.", "Version ${state.info.displayVersion} has downloaded.", "تم تنزيل الإصدار ${state.info.displayVersion}.")
            }
        }
        is UpdateState.Error -> {
            title = atlasText("Échec de la vérification", "Update check failed", "فشل التحقق من التحديث")
            detail = state.message
        }
    }
    AtlasCard(padding = 12.dp) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (checkApprovalPending) {
            TextButton(onClick = onCheck) { Text(atlasText("Approuver la vérification", "Approve update check", "الموافقة على التحقق")) }
        } else when (state) {
            UpdateState.Idle -> TextButton(onClick = onCheck) { Text(atlasText("Vérifier maintenant", "Check now", "تحقق الآن")) }
            UpdateState.Checking -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
            is UpdateState.Available -> TextButton(onClick = { onDownload(state.info) }) { Text(atlasText("Approuver et télécharger", "Approve and download", "الموافقة والتنزيل")) }
            is UpdateState.Downloading -> LinearProgressIndicator(
                progress = { state.progressFraction ?: 0f },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            is UpdateState.ReadyToInstall -> TextButton(onClick = onInstall) { Text(atlasText("Approuver l’installation", "Approve installation", "الموافقة على التثبيت")) }
            is UpdateState.Error -> TextButton(onClick = onCheck) { Text(atlasText("Réessayer", "Try again", "أعد المحاولة")) }
            is UpdateState.UpToDate -> Unit
        }
    }
}

@Composable
internal fun ChatBubbleRow(
    message: AgentViewModel.ChatMessage,
    approvingId: String?,
    onCopy: () -> Unit,
    onApprove: (String) -> Unit,
    onNavigate: (AgentNavigationSuggestion) -> Unit = {},
    onThemeChoice: (String, ThemeMode) -> Unit = { _, _ -> },
    isStreaming: Boolean = false,
) {
    val isUser = message.fromUser
    val userGreen = Atlas.palette.positiveSoft
    val userInk = Atlas.palette.positive

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        if (!isUser) {
            AgentAvatar()
            Spacer(Modifier.width(8.dp))
        }
        val displayText = if (isUser || isStreaming) message.text else localizedAgentText(message.text, LocalAtlasLanguage.current)
        val messageDirection = messageTextDirection(displayText)
        CompositionLocalProvider(LocalLayoutDirection provides messageDirection) {
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = if (isUser == (messageDirection == LayoutDirection.Ltr)) Alignment.End else Alignment.Start,
            ) {
                Text(
                    text = if (isUser) atlasText("Vous", "You", "أنت") else atlasText("Assistant Atlas", "Atlas Assistant", "مساعد Atlas"),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isUser) userInk else MaterialTheme.colorScheme.primary,
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(if (isUser) 0.88f else 1f),
                    shape = RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 16.dp,
                        bottomEnd = if (isUser) 5.dp else 16.dp,
                        bottomStart = if (isUser) 16.dp else 5.dp,
                    ),
                    color = if (isUser) userGreen else MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Column(Modifier.padding(14.dp)) {
                        if (!isUser && message.unconfirmed) {
                            Text(
                                text = atlasText(
                                    "Réponse partielle — non confirmée. Des outils peuvent déjà avoir été exécutés.",
                                    "Partial reply — not confirmed. Tools may already have run.",
                                    "رد جزئي — غير مؤكد. ربما تم تشغيل الأدوات بالفعل.",
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.error,
                            )
                            Spacer(Modifier.height(6.dp))
                        }
                        if (isUser) {
                            Text(
                                text = message.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = userInk,
                            )
                            if (message.attachmentNames.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "📎 ${message.attachmentNames.joinToString()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = userInk,
                                )
                            }
                        } else if (isStreaming) {
                            // Rendering a full Markdown tree for every tiny SSE delta is costly.
                            // Stream lightweight text now and format it once the final frame arrives.
                            Text(
                                text = displayText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        } else {
                            AtlasMarkdown(
                                markdown = displayText,
                                textColor = MaterialTheme.colorScheme.onSurface,
                            )
                        }

                        if (!isUser && message.showThemeOptions) {
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                ThemeMode.entries.forEach { mode ->
                                    val themeLabel = when (mode) {
                                        ThemeMode.SYSTEM -> atlasText("Système", "System", "النظام")
                                        ThemeMode.LIGHT -> atlasText("Clair", "Light", "فاتح")
                                        ThemeMode.DARK -> atlasText("Sombre", "Dark", "داكن")
                                    }
                                    val actionLabel = if (message.suggestedThemeMode == mode) {
                                        atlasText("Confirmer $themeLabel", "Confirm $themeLabel", "تأكيد $themeLabel")
                                    } else themeLabel
                                    AssistChip(
                                        onClick = { onThemeChoice(message.id, mode) },
                                        label = { Text(actionLabel, maxLines = 1) },
                                    )
                                }
                            }
                        }

                        if (message.tools.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                message.tools.take(3).forEach { tool ->
                                    AtlasChip(
                                        text = tool.name,
                                        tone = if (tool.ok) AtlasTone.INFO else AtlasTone.WARNING,
                                    )
                                }
                            }
                        }

                        message.proposals.forEach { proposal ->
                            val proposalId = proposal.proposalId.orEmpty()
                            val forbiddenProposal = isForbiddenAgentProposal(proposal)
                            val mobileNavigation = mobileNavigationSuggestion(proposal)?.takeUnless { it.destination == AgentNavigationDestination.DATA_STORAGE }
                            val isMobileUiAction = (proposal.type ?: proposal.kind).equals("mobile_ui", ignoreCase = true)
                            val isInventoryAdjustment = proposal.type == "inventory_adjustment" || proposal.kind == "inventory_adjustment"
                            val proposalTitle = proposal.title ?: when {
                                mobileNavigation != null -> atlasText("Navigation suggérée", "Suggested navigation", "تنقل مقترح")
                                isMobileUiAction -> atlasText("Action mobile", "Mobile action", "إجراء للهاتف")
                                isInventoryAdjustment -> atlasText("Ajustement de stock proposé", "Proposed stock adjustment", "تعديل مخزون مقترح")
                                else -> atlasText("Action proposée", "Suggested action", "إجراء مقترح")
                            }
                            val mobileNavigationLabel = when (mobileNavigation?.destination) {
                                AgentNavigationDestination.HOME -> atlasText("Accueil", "Home", "الرئيسية")
                                AgentNavigationDestination.PRODUCTS -> atlasText("Produits et stock", "Products and inventory", "المنتجات والمخزون")
                                AgentNavigationDestination.SALES -> atlasText("Ventes", "Sales", "المبيعات")
                                AgentNavigationDestination.BALANCE_REPORT -> atlasText("Rapports financiers", "Finance reports", "التقارير المالية")
                                AgentNavigationDestination.EMPLOYEES -> atlasText("Employés", "Employees", "الموظفون")
                                AgentNavigationDestination.SCAN -> atlasText("Scan", "Scan", "المسح")
                                AgentNavigationDestination.NOTIFICATIONS -> atlasText("Notifications", "Notifications", "الإشعارات")
                                AgentNavigationDestination.SETTINGS -> atlasText("Paramètres", "Settings", "الإعدادات")
                                AgentNavigationDestination.PROFILE -> atlasText("Profil", "Profile", "الملف الشخصي")
                                AgentNavigationDestination.DATA_STORAGE -> atlasText("Stockage des données", "Data storage", "تخزين البيانات")
                                null -> ""
                            }
                            val proposalDetails = proposal.summary?.takeIf { it.isNotBlank() } ?: buildList {
                                proposal.productName?.takeIf { it.isNotBlank() }?.let { add(it) }
                                proposal.sku?.takeIf { it.isNotBlank() }?.let { add("SKU $it") }
                                proposal.delta?.let { delta -> add("Δ ${if (delta > 0) "+" else ""}${delta}") }
                                proposal.currentStock?.let { add(atlasText("Stock actuel $it", "Current stock $it", "المخزون الحالي $it")) }
                                proposal.note?.takeIf { it.isNotBlank() }?.let { add(it) }
                            }.joinToString(" · ")
                            val approved = proposalId.isNotBlank() && proposalId in message.approvedIds
                            Spacer(Modifier.height(8.dp))
                            AtlasCard(padding = 10.dp) {
                                Text(
                                    text = proposalTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                if (proposalDetails.isNotBlank()) {
                                    Text(
                                        text = proposalDetails,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                when {
                                    forbiddenProposal -> Text(
                                        atlasText(
                                            "Cette action n’est pas autorisée dans Atlas Agent; elle ne peut pas être exécutée.",
                                            "This action is not allowed in Atlas Agent and cannot be executed.",
                                            "هذا الإجراء غير مسموح به في Atlas Agent ولا يمكن تنفيذه.",
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                    mobileNavigation != null -> TextButton(onClick = { onNavigate(mobileNavigation) }) {
                                        Text(atlasText("Ouvrir $mobileNavigationLabel", "Open $mobileNavigationLabel", "افتح $mobileNavigationLabel"))
                                    }
                                    isMobileUiAction -> Text(
                                        atlasText(
                                            "Cette action mobile n’est pas prise en charge ici; aucune action n’a été exécutée.",
                                            "This mobile action is not supported here; nothing was executed.",
                                            "هذا الإجراء غير مدعوم هنا؛ لم يتم تنفيذ أي إجراء.",
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    proposalId.isBlank() -> Text(
                                        atlasText(
                                            "Aucune référence d’approbation fournie; aucune action ne sera exécutée.",
                                            "No approval reference was provided; no action will be executed.",
                                            "لم يتم توفير مرجع للموافقة؛ لن يُنفذ أي إجراء.",
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    approved -> AtlasChip(
                                        text = atlasText("Approuvée", "Approved", "تمت الموافقة"),
                                        tone = AtlasTone.POSITIVE,
                                        icon = Icons.Outlined.CheckCircle,
                                    )
                                    else -> TextButton(
                                        onClick = { onApprove(proposalId) },
                                        enabled = approvingId == null,
                                    ) {
                                        Text(atlasText("Approuver et exécuter", "Approve and run", "الموافقة والتنفيذ"))
                                    }
                                }
                            }
                        }

                        if (isStreaming) {
                            Row(
                                modifier = Modifier.padding(top = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AtlasTypingDots()
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = atlasText("Réponse en cours…", "Replying…", "جارٍ الرد…"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        if (!isUser) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                TextButton(onClick = onCopy) {
                                    Icon(
                                        imageVector = Icons.Outlined.ContentCopy,
                                        contentDescription = atlasText("Copier la réponse", "Copy reply", "نسخ الرد"),
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(atlasText("Copier", "Copy", "نسخ"), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AgentAiDisclaimer(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
    ) {
        Text(
            text = atlasText(
                "Atlas Agent est une IA et peut se tromper. Vérifiez les informations importantes.",
                "Atlas Agent is AI and can make mistakes. Verify important information.",
                "مساعد Atlas ذكاء اصطناعي وقد يخطئ. تحقّق من المعلومات المهمة.",
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Align each message's text to its actual script, independently of the app's UI language. */
private fun messageTextDirection(text: String): LayoutDirection {
    for (character in text) {
        if (character in '\u0590'..'\u08FF' || character in '\uFB1D'..'\uFEFC') {
            return LayoutDirection.Rtl
        }
        if (character.isLetter()) return LayoutDirection.Ltr
    }
    return LayoutDirection.Ltr
}

@Composable
private fun AgentAvatar() {
    Surface(
        modifier = Modifier.size(32.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Box(contentAlignment = Alignment.Center) {
            AtlasAnimatedBrand(
                height = 19.dp,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                markOnly = true,
                animateWhenVisible = true,
            )
        }
    }
}

@Composable
internal fun AgentHistoryThreadRow(
    thread: AgentThreadSummaryDto,
    isCurrent: Boolean,
    deleting: Boolean,
    sendingCurrent: Boolean,
    language: AppLanguage,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
) {
    AtlasCard(onClick = onSelect, padding = 10.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = localizedAgentText(thread.title, language).ifBlank { atlasText("Discussion", "Conversation", "محادثة") },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (isCurrent) atlasText("Active actuellement", "Currently active", "نشطة حاليًا")
                    else atlasText("Synchronisée au compte", "Synced to account", "متزامنة مع الحساب"),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onDelete, enabled = !deleting && !sendingCurrent) {
                Icon(
                    Icons.Outlined.Delete,
                    contentDescription = atlasText("Supprimer la discussion", "Delete conversation", "حذف المحادثة"),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
internal fun AgentConversationErrorActions(
    conflict: Boolean,
    showRetry: Boolean,
    showKeepCopy: Boolean,
    onReload: () -> Unit,
    onRetry: () -> Unit,
    onKeepCopy: () -> Unit,
) {
    when {
        conflict -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onReload) {
                Text(atlasText("Recharger la version serveur", "Reload server version", "إعادة تحميل نسخة الخادم"))
            }
            TextButton(onClick = onKeepCopy) {
                Text(atlasText("Garder une copie séparée", "Keep a separate copy", "الاحتفاظ بنسخة منفصلة"))
            }
        }
        showRetry -> TextButton(onClick = onRetry) {
            Text(atlasText("Réessayer", "Try again", "أعد المحاولة"))
        }
        showKeepCopy -> TextButton(onClick = onKeepCopy) {
            Text(atlasText("Enregistrer comme copie séparée", "Save as separate copy", "حفظ كنسخة منفصلة"))
        }
    }
}

@Composable
internal fun AgentStartupLoadingCard() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AtlasAgentMascot(Modifier.size(36.dp), isThinking = true)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        atlasText("Chargement de votre discussion…", "Loading your conversation…", "جارٍ تحميل محادثتك…"),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        atlasText("Atlas prépare votre espace de travail.", "Atlas is checking your workspace context.", "يتحقق Atlas من سياق مساحة العمل."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(8.dp))
                AtlasLoader(size = 22.dp, contentDescription = atlasText("Chargement", "Loading", "جارٍ التحميل"))
            }
        }
        AtlasChatSkeleton(Modifier.fillMaxWidth())
    }
}

@Composable
private fun AgentTypingIndicator(
    label: String,
    elapsedLabel: String?,
    modifier: Modifier = Modifier,
) {
    AtlasCard(
        modifier = modifier,
        padding = 12.dp,
        animateSize = false,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AtlasAgentMascot(Modifier.size(26.dp), isThinking = true)
            Spacer(Modifier.width(10.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = atlasText("Atlas Agent", "Atlas Agent", "مساعد Atlas"),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AtlasTypingDots()
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (elapsedLabel != null) {
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Text(
                        text = elapsedLabel,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private suspend fun LazyListState.scrollToConversationEnd() {
    snapshotFlow { layoutInfo.totalItemsCount }.first { it > 0 }
    withFrameNanos { }
    val lastIndex = layoutInfo.totalItemsCount - 1
    if (lastIndex < 0) return
    scrollToItem(lastIndex)
    withFrameNanos { }
    val finalIndex = (layoutInfo.totalItemsCount - 1).coerceAtLeast(0)
    val lastItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == finalIndex }
    val viewportSize = (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset).coerceAtLeast(1)
    // scrollToItem places the target at the viewport top by default. A negative offset
    // aligns short (or zero-height trailing) items at the viewport bottom; without it,
    // the last chat row can be pushed above the visible tablet viewport.
    val bottomAlignedOffset = (lastItem?.size ?: 0) - viewportSize
    scrollToItem(finalIndex, scrollOffset = bottomAlignedOffset)
}
