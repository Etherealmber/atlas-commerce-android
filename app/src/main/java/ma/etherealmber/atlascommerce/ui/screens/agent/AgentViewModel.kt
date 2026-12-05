package ma.etherealmber.atlascommerce.ui.screens.agent

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.cancellation.CancellationException
import ma.etherealmber.atlascommerce.core.AppLanguage
import ma.etherealmber.atlascommerce.core.ThemeMode
import ma.etherealmber.atlascommerce.core.persist.AtlasPreferences
import ma.etherealmber.atlascommerce.core.update.AppUpdateManager
import ma.etherealmber.atlascommerce.data.repo.AGENT_MAX_QUESTION_LENGTH
import ma.etherealmber.atlascommerce.data.repo.assistStreamFailureMessage
import ma.etherealmber.atlascommerce.core.net.ApiResult
import ma.etherealmber.atlascommerce.core.diagnostics.AtlasLogBuffer
import ma.etherealmber.atlascommerce.core.session.SessionManager
import ma.etherealmber.atlascommerce.core.session.SessionState
import ma.etherealmber.atlascommerce.data.model.AgentPendingOperationDto
import ma.etherealmber.atlascommerce.data.model.AgentPolicyDto
import ma.etherealmber.atlascommerce.data.model.AgentThreadDetailDto
import ma.etherealmber.atlascommerce.data.model.MobileWorkStatusDto
import ma.etherealmber.atlascommerce.data.model.WorkStatusSourceDto
import ma.etherealmber.atlascommerce.data.model.WorkStatusTrackersDto
import ma.etherealmber.atlascommerce.data.model.AgentThreadMessageDto
import ma.etherealmber.atlascommerce.data.model.isSupabaseAgentHistoryStorage
import ma.etherealmber.atlascommerce.data.model.AgentThreadSummaryDto
import ma.etherealmber.atlascommerce.data.model.AssistNextActionItemDto
import ma.etherealmber.atlascommerce.data.model.AssistProposalDto
import ma.etherealmber.atlascommerce.data.model.AssistStatusDto
import ma.etherealmber.atlascommerce.data.model.AssistChatResponseDto
import ma.etherealmber.atlascommerce.data.model.AssistToolTraceDto
import ma.etherealmber.atlascommerce.data.repo.CommerceRepository
import java.text.Normalizer
import java.util.Locale
import java.util.UUID
import javax.inject.Inject

/** Preserve any draft edited after Send while clearing the submitted text (including its whitespace). */
internal fun clearSubmittedAgentDraft(currentInput: String, submittedInput: String): String =
    if (currentInput.trim() == submittedInput) "" else currentInput

/** Stable user identity for encrypted pending data; role changes do not orphan an account's draft. */
internal fun agentPendingAccountKey(username: String): String = username.trim().lowercase()

/** API timestamps are ISO-8601 strings, so lexicographic descending order is chronological. */
internal fun newestAgentThreadsFirst(threads: List<AgentThreadSummaryDto>): List<AgentThreadSummaryDto> =
    threads.withIndex()
        .sortedWith(
            compareByDescending<IndexedValue<AgentThreadSummaryDto>> { it.value.updatedAt.orEmpty() }
                .thenBy { it.index },
        )
        .map { it.value }

internal fun firstSelectableAgentThread(threads: List<AgentThreadSummaryDto>): AgentThreadSummaryDto? =
    threads.firstOrNull { it.id.isNotBlank() }

internal fun agentSnapshotMatches(
    title: String,
    messages: List<AgentThreadMessageDto>,
    detail: AgentThreadDetailDto,
): Boolean = detail.title?.trim() == title.trim() && detail.messages == messages

internal fun isAgentThreadSaveError(message: String): Boolean = listOf(
    "This server does not provide a version",
    "The server saved the draft but did not return meta.version",
    "Conversation save was not confirmed",
    "The server did not confirm the saved snapshot",
).any { prefix -> message.startsWith(prefix) }

internal fun isAgentThreadConflictFailure(code: String, httpStatus: Int?, existingThread: Boolean): Boolean =
    code == "AGENT_THREAD_CONFLICT" ||
        (existingThread && (httpStatus == 404 || code in setOf("AGENT_THREAD_NOT_FOUND", "AGENT_THREAD_EXPIRED")))

/** Snapshot equality alone is never proof this client performed an interrupted write. */
internal fun agentWriteAckMatches(
    threadId: String,
    storage: String,
    operationId: String?,
    ack: ma.etherealmber.atlascommerce.data.model.AgentThreadWriteAckDto?,
): Boolean = isSupabaseAgentHistoryStorage(storage) && ack != null && ack.id == threadId &&
    ack.storage.equals(storage, ignoreCase = true) && !ack.version.isNullOrBlank() &&
    (operationId == null || (ack.operationId == operationId && !ack.currentVersion.isNullOrBlank() && ack.replayed != null))

internal fun agentReceiptMatches(
    operationId: String,
    storage: String,
    receipt: ma.etherealmber.atlascommerce.data.model.AgentThreadWriteAckDto?,
): Boolean = isSupabaseAgentHistoryStorage(storage) && receipt != null && receipt.operationId == operationId &&
    receipt.storage.equals(storage, ignoreCase = true) && !receipt.version.isNullOrBlank() && !receipt.currentVersion.isNullOrBlank()

internal fun agentReceiptStillCurrent(receipt: ma.etherealmber.atlascommerce.data.model.AgentThreadWriteAckDto?): Boolean =
    receipt != null && !receipt.version.isNullOrBlank() && receipt.currentVersion == receipt.version

internal fun shouldRejectAgentAttachments(attachmentCount: Int): Boolean = attachmentCount > 0

internal data class AgentReplayCommand(
    val threadId: String,
    val title: String,
    val messages: List<AgentThreadMessageDto>,
    val expectedVersion: String?,
    val operationId: String,
)

internal fun agentReplayCommand(
    pending: ma.etherealmber.atlascommerce.data.model.AgentPendingOperationDto,
    capability: ma.etherealmber.atlascommerce.data.model.AgentHistoryCapabilitiesDto,
): AgentReplayCommand? = if (!capability.supportsOperationReceipts) null else AgentReplayCommand(
    threadId = pending.threadId,
    title = pending.title,
    messages = pending.messages,
    expectedVersion = pending.expectedVersion,
    operationId = pending.operationId,
)

internal fun isAgentPendingOperationSaving(
    operation: AgentPendingOperationDto,
    savingThreadIds: Set<String>,
): Boolean = operation.threadId in savingThreadIds

internal fun shouldBlockAgentConversationChange(state: AgentViewModel.UiState): Boolean =
    state.sending || state.savingThreadIds.isNotEmpty() || state.recoveringOperationIds.isNotEmpty() ||
        state.unconfirmedReply != null || state.reviewablePrompt != null

/** The Worker’s done.reply is authoritative; never append it to already-rendered token fragments. */
@Suppress("UNUSED_PARAMETER")
internal fun replaceProvisionalReply(provisional: String, doneReply: String): String = doneReply

internal sealed interface AgentStreamOutcome {
    data class Completed(val reply: AgentViewModel.ChatMessage) : AgentStreamOutcome
    data class Failed(
        val failure: ApiResult.Failure,
        val unconfirmedReply: AgentViewModel.ChatMessage?,
    ) : AgentStreamOutcome
}

/** Only an API result produced by a valid SSE `done` frame can create a confirmed assistant turn. */
internal fun resolveAgentStreamOutcome(
    provisionalReply: String,
    result: ApiResult<AssistChatResponseDto>,
    elapsedMs: Long,
    responseLanguage: AppLanguage = AppLanguage.FRENCH,
): AgentStreamOutcome {
    val success = (result as? ApiResult.Success)?.data
    val failure = when {
        result is ApiResult.Failure -> result
        success?.reply.isNullOrBlank() -> ApiResult.Failure(
            "INVALID_DONE",
            assistStreamFailureMessage(responseLanguage, "INVALID_DONE"),
        )
        else -> null
    }
    if (failure != null) {
        return AgentStreamOutcome.Failed(
            failure = failure,
            unconfirmedReply = provisionalReply.takeIf(String::isNotBlank)?.let { partial ->
                AgentViewModel.ChatMessage(
                    fromUser = false,
                    text = partial,
                    failed = true,
                    unconfirmed = true,
                )
            },
        )
    }

    val finalResponse = requireNotNull(success)
    return AgentStreamOutcome.Completed(
        AgentViewModel.ChatMessage(
            fromUser = false,
            text = replaceProvisionalReply(provisionalReply, finalResponse.reply),
            ms = elapsedMs,
            tools = finalResponse.toolTrace,
            proposals = finalResponse.proposals,
        ),
    )
}

internal fun agentStreamFailureDiagnostic(phase: String, code: String, elapsedMs: Long): String {
    val safePhase = phase.takeIf { it in setOf("http", "stream", "eof", "transport", "cancelled") } ?: "stream"
    val normalizedCode = code.uppercase(Locale.ROOT)
    val safeCode = normalizedCode.takeIf {
        it in setOf(
            "AGENT_AUDIT_UNAVAILABLE",
            "AGENT_KNOWLEDGE_UNAVAILABLE",
            "AGENT_QUOTA",
            "AGENT_QUOTA_UNAVAILABLE",
            "AGENT_SAFETY_UNAVAILABLE",
            "AGENT_STORAGE_UNAVAILABLE",
            "CLIENT_EXCEPTION",
            "EMPTY_STREAM",
            "INVALID_DONE",
            "MODEL_REPLACED_RETRY",
            "NETWORK",
            "STREAM_ERROR",
            "STREAM_INCOMPLETE",
            "STREAM_INTERRUPTED",
        ) || it.matches(Regex("HTTP_[1-5][0-9]{2}"))
    } ?: "OTHER"
    return "[agent-stream-failed] phase=$safePhase code=$safeCode elapsed_ms=${elapsedMs.coerceAtLeast(0L)}"
}

internal fun agentThemeChoiceReply(mode: ThemeMode?, language: AppLanguage): String {
    val themeName = when (language) {
        AppLanguage.FRENCH -> when (mode) {
            ThemeMode.SYSTEM -> "système"
            ThemeMode.LIGHT -> "clair"
            ThemeMode.DARK -> "sombre"
            null -> ""
        }
        AppLanguage.ENGLISH -> when (mode) {
            ThemeMode.SYSTEM -> "system"
            ThemeMode.LIGHT -> "light"
            ThemeMode.DARK -> "dark"
            null -> ""
        }
        AppLanguage.ARABIC -> when (mode) {
            ThemeMode.SYSTEM -> "النظام"
            ThemeMode.LIGHT -> "الفاتح"
            ThemeMode.DARK -> "الداكن"
            null -> ""
        }
    }
    return when (language) {
        AppLanguage.FRENCH -> if (mode == null) {
            "Quel thème souhaitez-vous ? Choisissez une option ci-dessous. Aucun changement ne sera appliqué avant votre choix."
        } else {
            "Vous avez demandé le thème $themeName. Confirmez ci-dessous pour l’appliquer, ou choisissez-en un autre."
        }
        AppLanguage.ENGLISH -> if (mode == null) {
            "Which theme would you like? Choose one below. Nothing changes until you confirm."
        } else {
            "You asked for the $themeName theme. Confirm below to apply it, or choose another theme."
        }
        AppLanguage.ARABIC -> if (mode == null) {
            "ما المظهر الذي تفضله؟ اختر أحد الخيارات أدناه. لن يتغير المظهر حتى تؤكد اختيارك."
        } else {
            "طلبت المظهر $themeName. أكّد أدناه لتطبيقه أو اختر مظهراً آخر."
        }
    }
}

internal fun agentThemeChoiceMode(text: String): ThemeMode? {
    val clean = text.trim()
    return ThemeMode.entries.firstOrNull { mode ->
        AppLanguage.entries.any { language -> agentThemeChoiceReply(mode, language) == clean }
    }
}

internal fun isAgentThemeChoicePrompt(text: String): Boolean {
    val clean = text.trim()
    return agentThemeChoiceMode(clean) != null || clean in setOf(
        "Quel thème souhaitez-vous ? Choisissez une option ci-dessous. Aucun changement ne sera appliqué avant votre choix.",
        "Which theme would you like? Choose one below. Nothing changes until you confirm.",
        "ما المظهر الذي تفضله؟ اختر أحد الخيارات أدناه. لن يتغير المظهر حتى تؤكد اختيارك.",
        "Quel thème souhaitez-vous ? Choisissez une option ci-dessous.",
        "Which theme would you like? Choose one below.",
        "ما المظهر الذي تفضله؟ اختر أحد الخيارات أدناه.",
        "Choisissez le thème à appliquer ici.",
        "Choose the theme to apply here.",
        "اختر المظهر الذي تريد تطبيقه هنا.",
    )
}

@HiltViewModel
class AgentViewModel @Inject constructor(
    private val commerceRepository: CommerceRepository,
    private val sessionManager: SessionManager,
    private val preferences: AtlasPreferences,
    private val appUpdateManager: AppUpdateManager,
    private val pendingOperationStore: ma.etherealmber.atlascommerce.data.repo.AgentPendingOperationStore,
) : ViewModel() {

    data class AgentAttachment(
        val name: String,
        val imageDataUrls: List<String>,
        val documentDataUrls: List<String>,
    )

    data class ChatMessage(
        val id: String = UUID.randomUUID().toString(),
        val fromUser: Boolean,
        val text: String,
        val attachmentNames: List<String> = emptyList(),
        val ms: Long? = null,
        val tools: List<AssistToolTraceDto> = emptyList(),
        val proposals: List<AssistProposalDto> = emptyList(),
        val sources: List<ma.etherealmber.atlascommerce.data.model.AgentThreadSourceDto> = emptyList(),
        val failed: Boolean? = null,
        val prompt: String? = null,
        val variants: List<String> = emptyList(),
        val variantIndex: Int? = null,
        val attachmentRefs: List<String> = emptyList(),
        val approvedIds: Set<String> = emptySet(),
        val showThemeOptions: Boolean = false,
        val suggestedThemeMode: ThemeMode? = null,
        val unconfirmed: Boolean = false,
    )

    data class UiState(
        val status: AssistStatusDto? = null,
        val historyCapability: ma.etherealmber.atlascommerce.data.model.AgentHistoryCapabilitiesDto? = null,
        val unresolvedOperations: List<AgentPendingOperationDto> = emptyList(),
        val savingThreadIds: Set<String> = emptySet(),
        val recoveringOperationIds: Set<String> = emptySet(),
        val recoveryCopyId: String = "",
        val recoveryMessage: String? = null,
        val mobileWorkStatus: MobileWorkStatusDto? = null,
        val workStatusLoading: Boolean = false,
        val workStatusError: String? = null,
        val policy: AgentPolicyDto? = null,
        val nextActions: List<AssistNextActionItemDto> = emptyList(),
        val threads: List<AgentThreadSummaryDto> = emptyList(),
        val activeThreadId: String = newWebCompatibleThreadId(),
        val activeThreadTitle: String = "",
        val messages: List<ChatMessage> = emptyList(),
        /** Local-only failed stream text; it is intentionally kept outside messages and persistence. */
        val unconfirmedReply: ChatMessage? = null,
        /** Prompt may be reviewed after a failed request; never sent automatically. */
        val reviewablePrompt: String? = null,
        val loadingThread: Boolean = false,
        val retryableThreadId: String? = null,
        val loadingContext: Boolean = false,
        val threadConflict: Boolean = false,
        val threadDirty: Boolean = false,
        val deletingThreadIds: Set<String> = emptySet(),
        val input: String = "",
        val attachments: List<AgentAttachment> = emptyList(),
        val sensitiveConfirmation: Boolean = false,
        val streamingReply: String = "",
        val streamingTools: List<AssistToolTraceDto> = emptyList(),
        val sending: Boolean = false,
        val retryablePrompt: String? = null,
        val approvingId: String? = null,
        val error: String? = null,
        val updateConversationActive: Boolean = false,
        val updateCheckApprovalPending: Boolean = false,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()
    private var pendingSensitivePrompt: String? = null
    private var pendingSensitiveAttachments: List<AgentAttachment> = emptyList()
    private var pendingSensitiveResponseLanguage: AppLanguage = AppLanguage.FRENCH
    private var retryableResponseLanguage: AppLanguage = AppLanguage.FRENCH
    @Volatile private var activeSendRequestId: String? = null
    @Volatile private var activeThreadLoadId: String? = null
    private val acknowledgedThreadVersions = mutableMapOf<String, String>()
    private val knownExistingThreadIds = mutableSetOf<String>()
    private val threadLocks = mutableMapOf<String, Mutex>()
    private val deletedThreadIds = mutableSetOf<String>()
    private val pendingThemeChoiceIds = mutableSetOf<String>()

    private val _notices = MutableSharedFlow<String>(
        extraBufferCapacity = 4,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val notices: SharedFlow<String> = _notices.asSharedFlow()

    private val _navigationRequests = MutableSharedFlow<AgentNavigationSuggestion>(extraBufferCapacity = 1)
    val navigationRequests: SharedFlow<AgentNavigationSuggestion> = _navigationRequests.asSharedFlow()

    private val _deviceUnlockRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val deviceUnlockRequests: SharedFlow<Unit> = _deviceUnlockRequests.asSharedFlow()

    private val _workStatusRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val workStatusRequests: SharedFlow<Unit> = _workStatusRequests.asSharedFlow()

    init {
        viewModelScope.launch {
            sessionManager.state
                .map { st -> (st as? SessionState.Active)?.user?.scopeIdentity }
                .distinctUntilChanged()
                .collect { identity ->
                    activeSendRequestId = null
                    activeThreadLoadId = null
                    acknowledgedThreadVersions.clear()
                    knownExistingThreadIds.clear()
                    threadLocks.clear()
                    deletedThreadIds.clear()
                    _state.value = UiState(
                        activeThreadId = newWebCompatibleThreadId(),
                        loadingContext = identity != null,
                    )
                    if (identity != null) {
                        refreshContext(loadLatestRemoteThread = true)
                    }
                }
        }
    }

    fun approveUpdateCheck() {
        _state.update { it.copy(updateCheckApprovalPending = false) }
        appUpdateManager.checkForUpdate(manual = true)
    }

    /** Opens and pages the read-only work-status endpoint without retaining data across accounts. */
    fun loadWorkStatus(loadMore: Boolean = false) {
        val scope = (sessionManager.state.value as? SessionState.Active)?.user?.scopeIdentity ?: return
        val current = _state.value.mobileWorkStatus
        if (loadMore && current == null) return
        val inCursor = if (loadMore) current?.inApp?.nextCursor else null
        val github = if (loadMore) current?.trackers?.github else null
        if (loadMore && inCursor == null && github?.nextCursor == null) return
        _state.update { it.copy(workStatusLoading = true, workStatusError = null) }
        viewModelScope.launch {
            when (val result = commerceRepository.mobileWorkStatus(inCursor, github?.nextCursor)) {
                is ApiResult.Success -> {
                    if ((sessionManager.state.value as? SessionState.Active)?.user?.scopeIdentity != scope) return@launch
                    val page = result.data
                    val previous = if (loadMore) _state.value.mobileWorkStatus else null
                    val merged = if (previous == null) page else page.copy(
                        inApp = appendWorkStatusPage(previous.inApp, page.inApp),
                        trackers = WorkStatusTrackersDto(
                            github = if (previous.trackers.github != null || page.trackers.github != null) {
                                appendWorkStatusPage(previous.trackers.github ?: WorkStatusSourceDto(), page.trackers.github ?: WorkStatusSourceDto())
                            } else null,
                        ),
                    )
                    _state.update { it.copy(mobileWorkStatus = merged, workStatusLoading = false, workStatusError = null) }
                }
                is ApiResult.Failure -> {
                    if ((sessionManager.state.value as? SessionState.Active)?.user?.scopeIdentity != scope) return@launch
                    _state.update { it.copy(workStatusLoading = false, workStatusError = result.message) }
                }
            }
        }
    }

    private fun appendWorkStatusPage(old: WorkStatusSourceDto, page: WorkStatusSourceDto): WorkStatusSourceDto =
        page.copy(items = (old.items + page.items).distinctBy { it.id })

    /** Starts a fresh conversation using the exact web `t-<base36>` thread ID format. */
    fun startNewConversation(): Boolean {
        val current = _state.value
        if (shouldBlockAgentConversationChange(current)) {
            val message = if (current.sending || current.savingThreadIds.isNotEmpty() || current.recoveringOperationIds.isNotEmpty()) {
                "Wait for the active reply, save, or recovery to finish before starting a new conversation."
            } else {
                "Review or dismiss this ambiguous stream before starting a new conversation."
            }
            _state.update { if (it.activeThreadId == current.activeThreadId) it.copy(error = message) else it }
            return false
        }
        if (current.threadDirty) {
            _state.update { it.copy(error = "This conversation has unsaved changes. Keep it as a separate copy before starting a new one.") }
            return false
        }
        activeSendRequestId = null
        activeThreadLoadId = null
        val freshId = newWebCompatibleThreadId()
        pendingSensitivePrompt = null
        pendingSensitiveAttachments = emptyList()
        _state.update {
            it.copy(
                activeThreadId = freshId,
                activeThreadTitle = "",
                messages = emptyList(),
                unconfirmedReply = null,
                reviewablePrompt = null,
                threadConflict = false,
                threadDirty = false,
                updateConversationActive = false,
                updateCheckApprovalPending = false,
                attachments = emptyList(),
                streamingReply = "",
                streamingTools = emptyList(),
                sensitiveConfirmation = false,
                error = null,
                sending = false,
                retryablePrompt = null,
                retryableThreadId = null,
                loadingThread = false,
            )
        }
        return true
    }


    fun selectThread(summary: AgentThreadSummaryDto, preserveLocalOnFailure: Boolean = false) {
        val current = _state.value
        if (current.historyCapability?.supportsWorkerHistory != true) return
        if (summary.id.isBlank() || summary.id in current.deletingThreadIds) return
        if (shouldBlockAgentConversationChange(current)) {
            val message = if (current.sending || current.savingThreadIds.isNotEmpty() || current.recoveringOperationIds.isNotEmpty()) {
                "Wait for the active reply, save, or recovery to finish before switching conversations."
            } else {
                "Review or dismiss this ambiguous stream before switching conversations."
            }
            _state.update { if (it.activeThreadId == current.activeThreadId) it.copy(error = message) else it }
            return
        }
        if (!preserveLocalOnFailure && current.threadDirty) {
            _state.update { it.copy(error = "This conversation has unsaved changes. Keep it as a separate copy before switching.") }
            return
        }
        pendingSensitivePrompt = null
        pendingSensitiveAttachments = emptyList()
        activeSendRequestId = null
        knownExistingThreadIds += summary.id
        val loadId = UUID.randomUUID().toString()
        activeThreadLoadId = loadId
        _state.update {
            it.copy(
                activeThreadId = summary.id,
                activeThreadTitle = if (preserveLocalOnFailure) it.activeThreadTitle else summary.title,
                messages = if (preserveLocalOnFailure) it.messages else emptyList(),
                threadDirty = if (preserveLocalOnFailure) it.threadDirty else false,
                threadConflict = preserveLocalOnFailure && it.threadConflict,
                updateConversationActive = false,
                updateCheckApprovalPending = false,
                loadingThread = true,
                retryableThreadId = null,
                sending = false,
                retryablePrompt = null,
                attachments = emptyList(),
                streamingReply = "",
                streamingTools = emptyList(),
                sensitiveConfirmation = false,
                error = null,
            )
        }
        viewModelScope.launch {
            val detail = try {
                withTimeoutOrNull(6_000L) { commerceRepository.getAgentThread(summary.id) }
                    ?: ApiResult.Failure("THREAD_LOAD_TIMEOUT", "Impossible de charger cette discussion à temps. Réessayez ou démarrez une nouvelle discussion.")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AtlasLogBuffer.log(
                    "AGENT",
                    "Thread load failed: ${error.javaClass.simpleName}",
                    "ERROR",
                )
                ApiResult.Failure("THREAD_LOAD_FAILED", "Impossible de charger cette discussion. Vérifiez la connexion puis réessayez.")
            }
            if (activeThreadLoadId != loadId || _state.value.activeThreadId != summary.id) return@launch
            when (detail) {
                is ApiResult.Failure -> {
                    val message = if (detail.httpStatus == 503) {
                        "L’historique Atlas Agent est temporairement indisponible (503). La conversation locale est conservée."
                    } else detail.message
                    _state.update { current ->
                        if (activeThreadLoadId != loadId || current.activeThreadId != summary.id) current
                        else current.copy(
                            loadingThread = false,
                            retryableThreadId = summary.id.takeIf { detail.httpStatus == 503 },
                            error = message,
                        )
                    }
                }

                is ApiResult.Success -> {
                    val negotiatedStorage = _state.value.historyCapability?.storage
                    val returnedStorage = detail.data.meta?.storage
                    val storageMatches = returnedStorage.equals(negotiatedStorage, ignoreCase = true)
                    if (!storageMatches) {
                        val mismatchMessage = when (preferences.appLanguage.first()) {
                            AppLanguage.FRENCH -> "Le stockage Worker de cette conversation ne correspond pas à la capacité annoncée. Aucune sauvegarde n’a été tentée."
                            AppLanguage.ENGLISH -> "The Worker thread storage does not match the advertised capability. No save was attempted."
                            AppLanguage.ARABIC -> "لا يتطابق تخزين المحادثة في العامل مع الإمكانية المعلنة. لم تتم محاولة الحفظ."
                        }
                        _state.update { current ->
                            if (current.activeThreadId != summary.id) current
                            else current.copy(loadingThread = false, retryableThreadId = null, error = mismatchMessage)
                        }
                        return@launch
                    }
                    detail.data.meta?.version?.let { acknowledgedThreadVersions[summary.id] = it }
                        ?: acknowledgedThreadVersions.remove(summary.id)
                    val mapped = detail.data.messages
                        .filter { it.text.isNotBlank() && (it.role == "user" || it.role == "assistant") }
                        .map { message ->
                            ChatMessage(
                                fromUser = message.role == "user",
                                text = message.text,
                                ms = message.ms,
                                tools = message.tools,
                                proposals = message.proposals,
                                sources = message.sources,
                                failed = message.failed,
                                prompt = message.prompt,
                                variants = message.variants,
                                variantIndex = message.variantIndex,
                                attachmentRefs = message.attachmentRefs,
                                showThemeOptions = message.role == "assistant" && isAgentThemeChoicePrompt(message.text),
                                suggestedThemeMode = if (message.role == "assistant") agentThemeChoiceMode(message.text) else null,
                            )
                        }
                    _state.update { current ->
                        if (activeThreadLoadId != loadId || current.activeThreadId != summary.id) current
                        else current.copy(
                            loadingThread = false,
                            retryableThreadId = null,
                            activeThreadTitle = detail.data.title?.takeIf { it.isNotBlank() } ?: summary.title,
                            messages = mapped,
                            threadConflict = false,
                            threadDirty = false,
                            error = null,
                        )
                    }
                }
            }
        }
    }


    fun retryFailedThreadLoad() {
        val current = _state.value
        val id = current.retryableThreadId ?: return
        if (current.sending || current.loadingThread) return
        val summary = current.threads.firstOrNull { it.id == id }
            ?: AgentThreadSummaryDto(id = id, title = current.activeThreadTitle)
        selectThread(summary, preserveLocalOnFailure = current.messages.isNotEmpty())
    }

    fun reloadConflictedThread() {
        val current = _state.value
        if (!current.threadConflict) return
        val summary = current.threads.firstOrNull { it.id == current.activeThreadId }
            ?: AgentThreadSummaryDto(id = current.activeThreadId, title = current.activeThreadTitle)
        selectThread(summary, preserveLocalOnFailure = true)
    }

    fun keepConflictAsSeparateCopy() {
        val current = _state.value
        if (current.unconfirmedReply != null || current.reviewablePrompt != null) {
            _state.update { it.copy(error = "Review or dismiss the ambiguous stream before saving a separate copy.") }
            return
        }
        if ((!current.threadConflict && !current.threadDirty) || current.messages.isEmpty()) return
        val scope = (sessionManager.state.value as? SessionState.Active)?.user?.scopeIdentity ?: return
        val copyId = newWebCompatibleThreadId()
        val copyTitle = current.activeThreadTitle.ifBlank { "Conversation copy" }.take(48)
        val localMessages = current.messages
        activeSendRequestId = null
        activeThreadLoadId = null
        acknowledgedThreadVersions.remove(copyId)
        _state.update {
            if (it.activeThreadId != current.activeThreadId || (!it.threadConflict && !it.threadDirty)) it
            else it.copy(
                activeThreadId = copyId,
                activeThreadTitle = copyTitle,
                threadConflict = false,
                threadDirty = true,
                loadingThread = false,
                error = null,
            )
        }
        viewModelScope.launch {
            val saved = persistAgentThread(scope, copyId, copyTitle, localMessages)
            if (saved && (sessionManager.state.value as? SessionState.Active)?.user?.scopeIdentity == scope) {
                val summary = AgentThreadSummaryDto(id = copyId, title = copyTitle, messageCount = localMessages.size)
                _state.update { state ->
                    if (state.activeThreadId != copyId) state
                    else state.copy(threads = listOf(summary) + state.threads.filterNot { it.id == copyId })
                }
            }
        }
    }

    fun deleteThread(id: String) {
        val beforeDelete = _state.value
        if (id.isBlank() || id in beforeDelete.deletingThreadIds) return
        if (beforeDelete.historyCapability?.supportsWorkerHistory != true) {
            _state.update { it.copy(error = "Deletion is unavailable because this server has not advertised supported Agent history.") }
            return
        }
        if (beforeDelete.unresolvedOperations.any { it.threadId == id }) {
            _state.update { it.copy(error = "This conversation has an unresolved pending save. Resolve or preserve it before deleting.") }
            return
        }
        if (beforeDelete.activeThreadId == id &&
            (beforeDelete.unconfirmedReply != null || beforeDelete.reviewablePrompt != null)
        ) {
            _state.update { it.copy(error = "Review or dismiss the ambiguous stream before deleting this conversation.") }
            return
        }
        if (beforeDelete.activeThreadId == id && beforeDelete.sending) {
            _state.update { it.copy(error = "Wait for the active reply to finish before deleting this conversation.") }
            return
        }
        if (beforeDelete.activeThreadId == id && beforeDelete.threadDirty) {
            _state.update { it.copy(error = "Keep the unsaved edits as a separate copy before deleting this conversation.") }
            return
        }
        val scope = (sessionManager.state.value as? SessionState.Active)?.user?.scopeIdentity ?: return
        deletedThreadIds += id
        if (_state.value.activeThreadId == id) {
            activeSendRequestId = null
            activeThreadLoadId = null
        }
        _state.update {
            it.copy(
                deletingThreadIds = it.deletingThreadIds + id,
                sending = if (it.activeThreadId == id) false else it.sending,
                error = null,
            )
        }
        val lock = threadLocks.getOrPut(id) { Mutex() }
        viewModelScope.launch {
            val result = lock.withLock {
                if ((sessionManager.state.value as? SessionState.Active)?.user?.scopeIdentity != scope) {
                    ApiResult.Failure("SESSION_CHANGED", "The active account changed. Deletion was not confirmed.")
                } else {
                    try {
                        commerceRepository.deleteAgentThread(id)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        ApiResult.Failure("THREAD_DELETE_FAILED", error.message ?: "Thread deletion failed")
                    }
                }
            }
            if ((sessionManager.state.value as? SessionState.Active)?.user?.scopeIdentity != scope) return@launch
            when (result) {
                is ApiResult.Success -> {
                    acknowledgedThreadVersions.remove(id)
                    knownExistingThreadIds.remove(id)
                    val language = try {
                        preferences.appLanguage.first()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        AppLanguage.ENGLISH
                    }
                    _notices.tryEmit(when (language) {
                        AppLanguage.FRENCH -> "Discussion supprimée du compte."
                        AppLanguage.ENGLISH -> "Conversation deleted from this account."
                        AppLanguage.ARABIC -> "تم حذف المحادثة من الحساب."
                    })
                    _state.update { current ->
                        val deletedActiveThread = current.activeThreadId == id
                        current.copy(
                            threads = current.threads.filterNot { it.id == id },
                            deletingThreadIds = current.deletingThreadIds - id,
                            activeThreadId = if (deletedActiveThread) newWebCompatibleThreadId() else current.activeThreadId,
                            activeThreadTitle = if (deletedActiveThread) "" else current.activeThreadTitle,
                            messages = if (deletedActiveThread) emptyList() else current.messages,
                            threadConflict = if (deletedActiveThread) false else current.threadConflict,
                            threadDirty = if (deletedActiveThread) false else current.threadDirty,
                            sending = if (deletedActiveThread) false else current.sending,
                            streamingReply = if (deletedActiveThread) "" else current.streamingReply,
                            error = null,
                        )
                    }
                }
                is ApiResult.Failure -> {
                    deletedThreadIds.remove(id)
                    _state.update { current ->
                        current.copy(
                            deletingThreadIds = current.deletingThreadIds - id,
                            error = "Conversation was not deleted: ${result.message}",
                        )
                    }
                }
            }
        }
    }

    fun refreshContext(loadLatestRemoteThread: Boolean = false) {
        val requestedScope = (sessionManager.state.value as? SessionState.Active)?.user?.scopeIdentity ?: return
        val current = _state.value
        val showInitialLoader = current.status == null && current.policy == null && current.threads.isEmpty() && current.messages.isEmpty()
        if (showInitialLoader) _state.update { it.copy(loadingContext = true) }
        viewModelScope.launch {
            // These independent boot requests run concurrently and each has a hard deadline.
            // One stalled status/thread endpoint must not leave the entire Agent screen blank.
            val statusDef = async { loadAgentContext { commerceRepository.assistStatus() } }
            val policyDef = async { loadAgentContext { commerceRepository.agentPolicy() } }
            val nextDef = async { loadAgentContext { commerceRepository.assistNextActions() } }
            val statusRes = statusDef.await()
            val status = (statusRes as? ApiResult.Success)?.data
            val activeUser = (sessionManager.state.value as? SessionState.Active)?.user
            if (activeUser?.scopeIdentity != requestedScope) return@launch
            val capability = status?.agentHistory?.takeIf { it.supportsWorkerHistory }
            val pendingScope = ma.etherealmber.atlascommerce.data.repo.AgentPendingScope(activeUser.serverUrl, agentPendingAccountKey(activeUser.username))
            val pending = pendingOperationStore.readAll(pendingScope)
            val unresolved = pending.operations.toMutableList()
            // A missing acknowledgement is replayed only by the explicitly advertised preview
            // receipt protocol. Production without receipts leaves the encrypted operation pending.
            if (capability?.supportsOperationReceipts == true) {
                pending.operations.forEach { operation ->
                    val receipt = resolvePendingWithReceipt(operation, capability)
                    val version = receipt?.version
                    val currentVersion = receipt?.currentVersion
                    if (agentReceiptStillCurrent(receipt) && version != null && currentVersion == version &&
                        pendingOperationStore.markConfirmed(pendingScope, operation.operationId, version)
                    ) {
                        unresolved.removeAll { it.operationId == operation.operationId }
                    } else if (receipt != null && currentVersion != version) {
                        _state.update { it.copy(recoveryMessage = "A prior operation has a receipt, but a newer server version exists. Its original text is preserved; no overwrite was attempted.") }
                    }
                }
            }
            // Agent history is Supabase-only on Android. Never call thread routes when
            // capability metadata is missing, partial, legacy R2, or otherwise unknown.
            var threadsRes: ApiResult<List<AgentThreadSummaryDto>>? = if (capability == null) null
                else loadAgentContext { commerceRepository.listAgentThreads() }
            if (threadsRes != null && threadsRes !is ApiResult.Success) {
                AtlasLogBuffer.log("Agent history listing failed; not publishing local cache", "WARN")
            }
            val threadLoadError = when {
                capability == null && status?.agentHistory == null -> "This server omitted Agent history capability metadata. No legacy thread route was used."
                capability == null && status?.agentHistory?.storage.equals("r2", ignoreCase = true) -> "This server advertises legacy R2 Agent history. Android uses Supabase history only; no legacy thread route was called."
                capability == null -> "This server's Agent history capability is incomplete or unsupported. No legacy thread route was used."
                threadsRes is ApiResult.Failure -> if (threadsRes.httpStatus == 503) {
                    "L’historique Atlas Agent est temporairement indisponible (503). Les conversations locales sont conservées; réessayez."
                } else "Saved conversations could not be loaded (${threadsRes.code}). Check the connection and retry."
                else -> null
            }
            val currentScope = (sessionManager.state.value as? SessionState.Active)?.user?.scopeIdentity
            if (currentScope != requestedScope) return@launch
            val remoteThreads = newestAgentThreadsFirst((threadsRes as? ApiResult.Success)?.data.orEmpty())
            if (threadsRes is ApiResult.Success) knownExistingThreadIds.addAll(remoteThreads.map { it.id }.filter { it.isNotBlank() })
            val selectedThread = if (capability != null && loadLatestRemoteThread && _state.value.messages.isEmpty()) firstSelectableAgentThread(remoteThreads) else null
            _state.update { current -> current.copy(
                status = status ?: current.status,
                historyCapability = capability,
                unresolvedOperations = unresolved,
                recoveryMessage = if (pending.unreadableCount > 0) "${pending.unreadableCount} encrypted pending operation(s) could not be read; preserved on disk." else null,
                threads = if (threadsRes is ApiResult.Success) remoteThreads else if (capability == null) emptyList() else current.threads,
                loadingContext = false,
                loadingThread = selectedThread != null || current.loadingThread,
                error = threadLoadError,
            ) }
            selectedThread?.let { selectThread(it) }
            val policyRes = policyDef.await()
            val nextRes = nextDef.await()
            val stillSameScope = (sessionManager.state.value as? SessionState.Active)?.user?.scopeIdentity
            if (stillSameScope != requestedScope) return@launch
            _state.update { current -> current.copy(
                policy = (policyRes as? ApiResult.Success)?.data ?: current.policy,
                nextActions = (nextRes as? ApiResult.Success)?.data?.items ?: current.nextActions,
            ) }
        }
    }

    private fun executeLocalAction(
        prompt: String,
        typedDraft: String,
        action: AgentLocalAction,
        responseLanguage: AppLanguage,
        snapshot: UiState,
    ) {
        val activeId = snapshot.activeThreadId
        val requestScope = (sessionManager.state.value as? SessionState.Active)?.user?.scopeIdentity ?: return
        val requestId = UUID.randomUUID().toString()
        val resolvedTitle = snapshot.activeThreadTitle.ifBlank { prompt.take(48) }
        val userMessage = ChatMessage(fromUser = true, text = prompt)
        activeSendRequestId = requestId
        _state.update { current ->
            if (current.activeThreadId != activeId) current
            else current.copy(
                input = clearSubmittedAgentDraft(current.input, typedDraft),
                activeThreadTitle = resolvedTitle,
                sending = true,
                streamingReply = "",
                streamingTools = emptyList(),
                error = null,
                threadConflict = false,
                threadDirty = true,
                messages = current.messages + userMessage,
            )
        }

        viewModelScope.launch {
            val reply = when (action) {
                AgentLocalAction.ShowWorkStatus -> {
                    _workStatusRequests.tryEmit(Unit)
                    when (responseLanguage) {
                        AppLanguage.FRENCH -> "J’ouvre votre activité dans ce panneau."
                        AppLanguage.ENGLISH -> "Opening your work status in this panel."
                        AppLanguage.ARABIC -> "أفتح حالة أعمالك في هذه اللوحة."
                    }
                }
                is AgentLocalAction.ChooseTheme -> agentThemeChoiceReply(action.requestedMode, responseLanguage)
                AgentLocalAction.ShowSettingsPanel -> when (responseLanguage) {
                    AppLanguage.FRENCH -> "Dites-moi quel réglage vous souhaitez modifier et je le ferai ici."
                    AppLanguage.ENGLISH -> "Tell me which preference you want to change and I’ll handle it here."
                    AppLanguage.ARABIC -> "أخبرني بالإعداد الذي تريد تغييره وسأعدّله هنا."
                }
                AgentLocalAction.ConfigureDeviceUnlock -> {
                    _deviceUnlockRequests.tryEmit(Unit)
                    when (responseLanguage) {
                        AppLanguage.FRENCH -> "J’ai ouvert les réglages du déverrouillage ici. Activez-le pour lancer la configuration biométrique."
                        AppLanguage.ENGLISH -> "I opened device unlock settings here. Turn it on to start biometric setup."
                        AppLanguage.ARABIC -> "فتحت إعدادات إلغاء القفل هنا. فعّله لبدء إعداد البصمة."
                    }
                }
                AgentLocalAction.CheckForUpdate -> when (responseLanguage) {
                    AppLanguage.FRENCH -> "Je peux vérifier les mises à jour ici. Confirmez avant de démarrer la vérification."
                    AppLanguage.ENGLISH -> "I can check for updates here. Confirm to start the check."
                    AppLanguage.ARABIC -> "يمكنني التحقق من التحديثات هنا. أكّد لبدء التحقق."
                }
            }
            val assistantMessage = ChatMessage(
                fromUser = false,
                text = reply,
                showThemeOptions = action is AgentLocalAction.ChooseTheme,
                suggestedThemeMode = (action as? AgentLocalAction.ChooseTheme)?.requestedMode,
            )
            val currentScope = (sessionManager.state.value as? SessionState.Active)?.user?.scopeIdentity
            if (currentScope != requestScope || activeSendRequestId != requestId) return@launch
            activeSendRequestId = null
            _state.update { current ->
                if (current.activeThreadId != activeId) current
                else {
                    val allMessages = current.messages + assistantMessage
                    current.copy(
                        activeThreadTitle = resolvedTitle,
                        messages = allMessages,
                        updateConversationActive = action == AgentLocalAction.CheckForUpdate || current.updateConversationActive,
                        updateCheckApprovalPending = action == AgentLocalAction.CheckForUpdate || current.updateCheckApprovalPending,
                        threads = current.threads,
                        sending = false,
                        streamingReply = "",
                        streamingTools = emptyList(),
                        error = null,
                    )
                }
            }
            val messagesToPersist = _state.value.messages.takeIf { _state.value.activeThreadId == activeId }
            if (messagesToPersist != null) {
                if (persistAgentThread(requestScope, activeId, resolvedTitle, messagesToPersist)) {
                    val summary = AgentThreadSummaryDto(id = activeId, title = resolvedTitle, messageCount = messagesToPersist.size)
                    _state.update { current ->
                        if (current.activeThreadId != activeId) current
                        else current.copy(threads = listOf(summary) + current.threads.filterNot { it.id == activeId })
                    }
                } else {
                    _notices.tryEmit(conversationSaveFailureNotice(responseLanguage))
                }
            }
        }
    }


    fun selectThemeOption(messageId: String, mode: ThemeMode) {
        val activeUser = (sessionManager.state.value as? SessionState.Active)?.user ?: return
        val scope = activeUser.scopeIdentity
        val current = _state.value
        if (current.threadConflict) {
            _state.update { it.copy(error = "Resolve this conversation conflict before changing saved replies.") }
            return
        }
        if (current.messages.none { it.id == messageId && it.showThemeOptions }) return
        if (!pendingThemeChoiceIds.add(messageId)) return

        viewModelScope.launch {
            try {
                val saved = try {
                    preferences.setThemeMode(mode)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    false
                }
                if (!saved) {
                    _notices.tryEmit("Could not save the selected theme. Please try again.")
                    return@launch
                }
                val responseLanguage = try {
                    preferences.appLanguage.first()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    AppLanguage.ENGLISH
                }
                val confirmation = when (responseLanguage) {
                    AppLanguage.FRENCH -> when (mode) {
                        ThemeMode.SYSTEM -> "C’est fait : Atlas suit maintenant le thème du système."
                        ThemeMode.LIGHT -> "C’est fait : le thème clair est activé."
                        ThemeMode.DARK -> "C’est fait : le thème sombre est activé."
                    }
                    AppLanguage.ENGLISH -> when (mode) {
                        ThemeMode.SYSTEM -> "Done. Atlas now follows your system theme."
                        ThemeMode.LIGHT -> "Done. The light theme is on."
                        ThemeMode.DARK -> "Done. The dark theme is on."
                    }
                    AppLanguage.ARABIC -> when (mode) {
                        ThemeMode.SYSTEM -> "تم. سيتبع Atlas الآن مظهر النظام."
                        ThemeMode.LIGHT -> "تم تفعيل المظهر الفاتح."
                        ThemeMode.DARK -> "تم تفعيل المظهر الداكن."
                    }
                }
                if ((sessionManager.state.value as? SessionState.Active)?.user?.scopeIdentity != scope) return@launch
                _state.update { state ->
                    if (state.messages.none { it.id == messageId && it.showThemeOptions }) state
                    else state.copy(
                        threadDirty = true,
                        messages = state.messages.map { message ->
                            if (message.id == messageId) {
                                message.copy(text = confirmation, showThemeOptions = false, suggestedThemeMode = null)
                            } else message
                        },
                    )
                }
                val latest = _state.value
                if (latest.activeThreadId == current.activeThreadId &&
                    !persistAgentThread(scope, latest.activeThreadId, latest.activeThreadTitle, latest.messages)
                ) {
                    _notices.tryEmit(conversationSaveFailureNotice(responseLanguage))
                }
            } finally {
                pendingThemeChoiceIds.remove(messageId)
            }
        }
    }

    /** Replay is permitted only for the explicitly advertised preview receipt protocol. */
    private suspend fun resolvePendingWithReceipt(
        pending: ma.etherealmber.atlascommerce.data.model.AgentPendingOperationDto,
        capability: ma.etherealmber.atlascommerce.data.model.AgentHistoryCapabilitiesDto,
    ): ma.etherealmber.atlascommerce.data.model.AgentThreadWriteAckDto? {
        val command = agentReplayCommand(pending, capability) ?: return null
        when (val read = commerceRepository.getAgentWriteReceipt(command.threadId, command.operationId)) {
            is ApiResult.Success -> if (agentReceiptMatches(command.operationId, capability.storage.orEmpty(), read.data)) return read.data
            is ApiResult.Failure -> {
                if (read.httpStatus != 404 && read.code != "AGENT_RECEIPT_NOT_FOUND") return null
            }
        }
        // A missing receipt may replay the exact original CAS operation, never a new ID or snapshot.
        val replay = commerceRepository.putAgentThread(
            id = command.threadId,
            title = command.title,
            messages = command.messages,
            expectedVersion = command.expectedVersion,
            operationId = command.operationId,
        )
        val ack = (replay as? ApiResult.Success)?.data
        return ack?.takeIf { agentWriteAckMatches(command.threadId, capability.storage.orEmpty(), command.operationId, it) }
    }

    private suspend fun persistAgentThread(
        scope: String,
        id: String,
        title: String,
        messages: List<ChatMessage>,
    ): Boolean {
        val requestMessages = messages.map { message ->
            AgentThreadMessageDto(
                role = if (message.fromUser) "user" else "assistant",
                text = if (message.fromUser && message.attachmentNames.isNotEmpty()) {
                    "${message.text}\n\n📎 ${message.attachmentNames.joinToString()}"
                } else message.text,
                ms = message.ms,
                tools = message.tools,
                proposals = message.proposals,
                sources = message.sources,
                failed = message.failed,
                prompt = message.prompt,
                variants = message.variants,
                variantIndex = message.variantIndex,
                approvedIds = message.approvedIds,
                attachmentRefs = message.attachmentRefs,
            )
        }
        val safeTitle = title.trim().ifBlank { "Discussion" }.take(48)
        val lock = threadLocks.getOrPut(id) { Mutex() }
        return lock.withLock {
            val activeUser = (sessionManager.state.value as? SessionState.Active)?.user
            if (activeUser?.scopeIdentity != scope || id in deletedThreadIds) return@withLock false
            val capability = _state.value.historyCapability
            if (capability?.supportsWorkerHistory != true) {
                markThreadSaveFailure(id, "This server has not advertised supported Agent history. No legacy storage was used.")
                return@withLock false
            }
            val pendingScope = ma.etherealmber.atlascommerce.data.repo.AgentPendingScope(activeUser.serverUrl, agentPendingAccountKey(activeUser.username))
            val existingPending = pendingOperationStore.readAll(pendingScope).operations
            for (pending in existingPending.filter { it.threadId == id }) {
                val receipt = if (capability.supportsOperationReceipts) resolvePendingWithReceipt(pending, capability) else null
                val receiptVersion = receipt?.version
                val safelyResolved = if (capability.supportsOperationReceipts) {
                    receipt != null && agentReceiptMatches(pending.operationId, capability.storage.orEmpty(), receipt) &&
                        agentReceiptStillCurrent(receipt) && receiptVersion != null && receipt.storage == capability.storage &&
                        pendingOperationStore.markConfirmed(pendingScope, pending.operationId, receiptVersion)
                } else false
                if (!safelyResolved) {
                    _state.update { it.copy(unresolvedOperations = existingPending, recoveryMessage = "This save has no usable server receipt. Its encrypted snapshot is preserved; no new write was attempted.") }
                    markThreadSaveFailure(id, "The pending save is unresolved. Keep its text as a separate copy before attempting another write; no server copy was overwritten.")
                    return@withLock false
                }
            }
            if (id in knownExistingThreadIds && id !in acknowledgedThreadVersions) {
                markThreadSaveFailure(id, "This server does not provide a version for the existing conversation. It was not overwritten.")
                return@withLock false
            }
            val expectedVersion = acknowledgedThreadVersions[id]
            val operationId = UUID.randomUUID().toString().replace("-", "")
            val operation = ma.etherealmber.atlascommerce.data.model.AgentPendingOperationDto(
                apiBase = activeUser.serverUrl,
                accountIdentity = agentPendingAccountKey(activeUser.username),
                operationId = operationId,
                threadId = id,
                expectedVersion = expectedVersion,
                title = safeTitle,
                messages = requestMessages,
                createdAtMillis = System.currentTimeMillis(),
            )
            if (!pendingOperationStore.save(pendingScope, operation)) {
                markThreadSaveFailure(id, "Could not durably protect this save before writing. It was not sent.")
                return@withLock false
            }
            val stillPending = pendingOperationStore.readAll(pendingScope).operations
            _state.update {
                it.copy(
                    unresolvedOperations = stillPending,
                    savingThreadIds = it.savingThreadIds + id,
                )
            }
            try {
                val write = try {
                    commerceRepository.putAgentThread(
                        id = id,
                        title = safeTitle,
                        messages = requestMessages,
                        expectedVersion = expectedVersion,
                        operationId = operationId.takeIf { capability.supportsOperationReceipts },
                    )
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    AtlasLogBuffer.log(
                        "AGENT",
                        "Thread persistence exception: ${error.javaClass.simpleName}",
                        "WARN",
                    )
                    ApiResult.Failure("THREAD_WRITE_UNCONFIRMED", "The save acknowledgement was not received.")
                }

                if (write is ApiResult.Failure &&
                    isAgentThreadConflictFailure(write.code, write.httpStatus, id in knownExistingThreadIds)
                ) {
                    markThreadConflict(id)
                    return@withLock false
                }

                // A successful versioned PUT response is the production confirmation. When
                // receipts are advertised, additionally require the exact operation receipt.
                // On lost acknowledgements, never infer success from a thread snapshot.
                val writeAck = (write as? ApiResult.Success)?.data
                val receiptMode = capability.supportsOperationReceipts
                val ackConfirmed = agentWriteAckMatches(
                    threadId = id,
                    storage = capability.storage.orEmpty(),
                    operationId = operationId.takeIf { receiptMode },
                    ack = writeAck,
                )
                if (write is ApiResult.Success && ackConfirmed) {
                    val version = writeAck?.version
                    if (version.isNullOrBlank()) {
                        markThreadSaveFailure(id, "The server did not return a version for this confirmed write. The pending snapshot is preserved.")
                        return@withLock false
                    }
                    if (receiptMode && !agentReceiptStillCurrent(writeAck)) {
                        markThreadConflict(id)
                        return@withLock false
                    }
                    if ((sessionManager.state.value as? SessionState.Active)?.user?.scopeIdentity != scope || id in deletedThreadIds) return@withLock false
                    if (!pendingOperationStore.markConfirmed(pendingScope, operationId, version)) {
                        markThreadSaveFailure(id, "The Worker confirmed the save, but its local encrypted acknowledgement could not be recorded. The pending snapshot remains preserved.")
                        return@withLock false
                    }
                    val remaining = pendingOperationStore.readAll(pendingScope).operations
                    _state.update { it.copy(unresolvedOperations = remaining) }
                    knownExistingThreadIds += id
                    acknowledgedThreadVersions[id] = version
                    _state.update { current ->
                        if (current.activeThreadId != id) current
                        else current.copy(
                            threadDirty = current.messages != messages,
                            threadConflict = false,
                            error = current.error?.takeUnless(::isAgentThreadSaveError),
                        )
                    }
                    AtlasLogBuffer.log("AGENT", "Conversation snapshot acknowledged")
                    return@withLock true
                }

                if (write is ApiResult.Failure &&
                    isAgentThreadConflictFailure(write.code, write.httpStatus, id in knownExistingThreadIds)
                ) {
                    markThreadConflict(id)
                } else {
                    val message = when (write) {
                        is ApiResult.Failure -> "Conversation save was not confirmed (${write.code}). Your local changes are still here; check the connection and try again."
                        else -> "The server did not confirm the saved snapshot. Your local changes are still here; check the connection and try again."
                    }
                    markThreadSaveFailure(id, message)
                }
                false
            } finally {
                _state.update { current -> current.copy(savingThreadIds = current.savingThreadIds - id) }
            }
        }
    }

    /** Explicit, non-overwriting recovery: write the retained snapshot under a fresh thread id. */
    fun keepPendingOperationAsCopy(operationId: String) {
        val current = _state.value
        if (current.sending || current.savingThreadIds.isNotEmpty() || current.recoveringOperationIds.isNotEmpty()) return
        val pending = current.unresolvedOperations.firstOrNull { it.operationId == operationId } ?: return
        val activeUser = (sessionManager.state.value as? SessionState.Active)?.user ?: return
        if (activeUser.serverUrl != pending.apiBase || agentPendingAccountKey(activeUser.username) != pending.accountIdentity) {
            _state.update { it.copy(recoveryMessage = "Switch back to the original account and server to recover this encrypted pending save.") }
            return
        }
        val copyId = newWebCompatibleThreadId()
        _state.update { state ->
            state.copy(
                recoveringOperationIds = state.recoveringOperationIds + operationId,
                recoveryMessage = null,
            )
        }
        viewModelScope.launch {
            try {
                val copyMessages = pending.messages.map { item -> ChatMessage(
                    fromUser = item.role == "user",
                    text = item.text,
                    ms = item.ms,
                    tools = item.tools,
                    proposals = item.proposals,
                    sources = item.sources,
                    failed = item.failed,
                    prompt = item.prompt,
                    variants = item.variants,
                    variantIndex = item.variantIndex,
                    approvedIds = item.approvedIds,
                    attachmentRefs = item.attachmentRefs,
                ) }
                val saved = persistAgentThread(activeUser.scopeIdentity, copyId, "${pending.title} (copy)".take(48), copyMessages)
                if (!saved) {
                    _state.update { it.copy(recoveryMessage = "The separate copy was not confirmed; the original encrypted pending save remains preserved.") }
                    return@launch
                }
                val scope = ma.etherealmber.atlascommerce.data.repo.AgentPendingScope(pending.apiBase, pending.accountIdentity)
                if (!pendingOperationStore.markRecoveredAsCopy(scope, operationId, copyId)) {
                    _state.update { it.copy(recoveryMessage = "The copy was saved, but the recovery marker could not be persisted. The original pending save is still retained.") }
                    return@launch
                }
                val remaining = pendingOperationStore.readAll(scope).operations
                _state.update { state -> state.copy(
                    activeThreadId = copyId,
                    activeThreadTitle = "${pending.title} (copy)".take(48),
                    messages = copyMessages,
                    unresolvedOperations = remaining,
                    recoveryMessage = "Recovered as a separate conversation. The original encrypted operation remains on disk and was not overwritten.",
                    threadDirty = false,
                    threadConflict = false,
                ) }
            } finally {
                _state.update { state ->
                    state.copy(recoveringOperationIds = state.recoveringOperationIds - operationId)
                }
            }
        }
    }

    private fun markThreadConflict(id: String) {
        _state.update { current ->
            if (current.activeThreadId != id) current
            else current.copy(
                threadConflict = true,
                threadDirty = true,
                error = "This conversation changed or was deleted on the server. Your local edits are preserved. Reload the server copy or keep these edits as a separate conversation.",
            )
        }
    }

    private fun markThreadSaveFailure(id: String, message: String) {
        _state.update { current ->
            if (current.activeThreadId != id) current
            else current.copy(threadDirty = true, error = message)
        }
    }

    private fun conversationSaveFailureNotice(language: AppLanguage): String = when (language) {
        AppLanguage.FRENCH -> "Impossible d’enregistrer cette conversation sur votre compte. Vérifiez la connexion avant de fermer l’application."
        AppLanguage.ENGLISH -> "This conversation could not be saved to your account. Check your connection before closing the app."
        AppLanguage.ARABIC -> "تعذر حفظ هذه المحادثة في حسابك. تحقق من الاتصال قبل إغلاق التطبيق."
    }


    private suspend fun <T> loadAgentContext(request: suspend () -> ApiResult<T>): ApiResult<T>? = try {
        withTimeoutOrNull(4_000L) { request() }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    fun onInputChange(value: String) {
        _state.update { current ->
            current.copy(
                input = value,
                retryablePrompt = null,
                error = current.error.takeIf {
                    current.unconfirmedReply != null || current.reviewablePrompt != null || current.threadConflict || current.threadDirty || current.retryableThreadId != null
                },
            )
        }
    }

    fun addAttachment(attachment: PreparedAgentAttachment) {
        val current = _state.value.attachments
        val usedPages = current.sumOf { it.imageDataUrls.size }
        val usedDocuments = current.sumOf { it.documentDataUrls.size }
        if (usedPages + attachment.imageDataUrls.size > 4) {
            _notices.tryEmit("Atlas Agent accepte jusqu'à 4 images par message.")
            return
        }
        if (usedDocuments + attachment.documentDataUrls.size > 2) {
            _notices.tryEmit("Atlas Agent accepte jusqu'à 2 documents par message.")
            return
        }
        _state.update {
            it.copy(
                attachments = it.attachments + AgentAttachment(attachment.displayName, attachment.imageDataUrls, attachment.documentDataUrls),
                error = null,
            )
        }
    }

    fun removeAttachment(index: Int) {
        _state.update { current -> current.copy(attachments = current.attachments.filterIndexed { i, _ -> i != index }) }
    }

    fun confirmSensitivePrompt() {
        val prompt = pendingSensitivePrompt ?: return
        val attachments = pendingSensitiveAttachments
        val responseLanguage = pendingSensitiveResponseLanguage
        pendingSensitivePrompt = null
        pendingSensitiveAttachments = emptyList()
        pendingSensitiveResponseLanguage = AppLanguage.FRENCH
        _state.update { it.copy(sensitiveConfirmation = false) }
        sendPrompt(prompt, attachments, sensitiveConfirmed = true, responseLanguage = responseLanguage)
    }

    fun cancelSensitivePrompt() {
        pendingSensitivePrompt = null
        pendingSensitiveAttachments = emptyList()
        _state.update { it.copy(sensitiveConfirmation = false) }
    }

    fun sendPrompt(
        prompt: String = _state.value.input,
        attachments: List<AgentAttachment> = _state.value.attachments,
        sensitiveConfirmed: Boolean = false,
        responseLanguage: AppLanguage = AppLanguage.FRENCH,
    ) = sendPromptInternal(prompt, attachments, sensitiveConfirmed, responseLanguage, retryingUnavailable = false)

    /** Copies the failed turn's prompt back to the editor; sending still requires a separate tap. */
    fun prepareFailedPromptForReview() {
        val current = _state.value
        if (current.unconfirmedReply == null && current.reviewablePrompt == null) return
        val prompt = current.reviewablePrompt
            ?: current.messages.lastOrNull { it.fromUser }?.text?.takeIf(String::isNotBlank)
            ?: return
        _state.update { state ->
            if (state.activeThreadId != current.activeThreadId) state
            else state.copy(
                input = prompt,
                unconfirmedReply = null,
                reviewablePrompt = null,
                retryablePrompt = null,
            )
        }
    }

    /** Explicitly forgets only local failure state; neither the partial text nor prompt is persisted. */
    fun dismissFailedStreamRecovery() {
        _state.update { current ->
            if (current.unconfirmedReply == null && current.reviewablePrompt == null && current.retryablePrompt == null) current
            else current.copy(unconfirmedReply = null, reviewablePrompt = null, retryablePrompt = null)
        }
    }

    /** Explicit retry is exposed only for a Worker 503, never for an interrupted/ambiguous stream. */
    fun retryUnavailablePrompt() {
        val current = _state.value
        val prompt = current.retryablePrompt ?: return
        val lastMessage = current.messages.lastOrNull()
        if (current.sending || current.loadingThread || current.threadDirty || current.threadConflict ||
            current.unresolvedOperations.isNotEmpty() || current.unconfirmedReply != null ||
            current.reviewablePrompt != prompt || lastMessage?.fromUser != true || lastMessage.text != prompt
        ) return
        _state.update { state ->
            if (state.activeThreadId == current.activeThreadId && state.retryablePrompt == prompt) {
                state.copy(reviewablePrompt = null)
            } else state
        }
        sendPromptInternal(
            prompt = prompt,
            attachments = emptyList(),
            sensitiveConfirmed = true,
            responseLanguage = retryableResponseLanguage,
            retryingUnavailable = true,
        )
    }

    private fun sendPromptInternal(
        prompt: String,
        attachments: List<AgentAttachment>,
        sensitiveConfirmed: Boolean,
        responseLanguage: AppLanguage,
        retryingUnavailable: Boolean,
    ) {
        val typed = prompt.trim()
        val attachmentOnlyPrompt = when (responseLanguage) {
            AppLanguage.FRENCH -> "Lis les fichiers joints et résume les informations importantes."
            AppLanguage.ENGLISH -> "Read the attached files and summarize the important information."
            AppLanguage.ARABIC -> "اقرأ الملفات المرفقة ولخّص المعلومات المهمة."
        }
        val clean = typed.ifBlank { if (attachments.isNotEmpty()) attachmentOnlyPrompt else "" }
        val snapshot = _state.value
        if (clean.isBlank() || snapshot.sending || snapshot.loadingThread) return
        if (snapshot.unconfirmedReply != null || snapshot.reviewablePrompt != null) {
            val recoveryMessage = when (responseLanguage) {
                AppLanguage.FRENCH -> "Une réponse non confirmée est conservée localement. Examinez-la ou masquez-la avant d’envoyer un autre message; des outils ont peut-être déjà été exécutés."
                AppLanguage.ENGLISH -> "An unconfirmed reply is kept locally. Review or dismiss it before sending another message; tools may already have run."
                AppLanguage.ARABIC -> "تم الاحتفاظ برد غير مؤكد محلياً. راجعه أو أخفه قبل إرسال رسالة أخرى؛ ربما تم تشغيل الأدوات بالفعل."
            }
            _state.update { current ->
                if (current.activeThreadId == snapshot.activeThreadId) current.copy(error = recoveryMessage) else current
            }
            return
        }
        snapshot.retryableThreadId?.let { failedThreadId ->
            val message = when (responseLanguage) {
                AppLanguage.FRENCH -> "Rechargez la discussion avant d’envoyer un nouveau message. Votre texte reste dans le champ."
                AppLanguage.ENGLISH -> "Reload the conversation before sending a new message. Your text remains in the composer."
                AppLanguage.ARABIC -> "أعد تحميل المحادثة قبل إرسال رسالة جديدة. سيبقى النص في حقل الإدخال."
            }
            _state.update { current ->
                if (current.retryableThreadId == failedThreadId) current.copy(error = message) else current
            }
            return
        }
        if (snapshot.historyCapability?.supportsWorkerHistory != true) {
            val rawCapability = snapshot.status?.agentHistory
            val reason = when {
                rawCapability == null -> "This server omitted Agent history capability metadata."
                rawCapability.storage.equals("r2", ignoreCase = true) -> "This server advertises legacy R2 Agent history, which this Android build does not use. Local changes were kept; no message was sent."
                else -> "This server's Agent history capability is incomplete or unsupported."
            }
            _state.update { it.copy(error = "$reason The text remains in the composer and was not sent.") }
            return
        }
        if (shouldRejectAgentAttachments(attachments.size)) {
            _state.update { it.copy(error = "This server does not advertise Android attachment persistence. Remove the attachment or copy its contents into text; the attachment and message were not sent.") }
            return
        }
        if (snapshot.unresolvedOperations.isNotEmpty()) {
            _state.update { it.copy(error = "A prior save is unresolved. Keep its text as a separate copy before sending again; this server may not support operation receipts.") }
            return
        }
        if (snapshot.threadConflict) {
            _state.update { it.copy(error = "Resolve this conversation conflict first: reload the server copy or keep your edits as a separate conversation.") }
            return
        }
        if (clean.length > AGENT_MAX_QUESTION_LENGTH) {
            _state.update { it.copy(error = "Le message est trop long. Limitez-le à 1 800 caractères.") }
            return
        }
        if (!sensitiveConfirmed && (requiresSensitiveConfirmation(clean) || attachments.isNotEmpty())) {
            pendingSensitivePrompt = clean
            pendingSensitiveAttachments = attachments
            pendingSensitiveResponseLanguage = responseLanguage
            _state.update { it.copy(sensitiveConfirmation = true) }
            return
        }

        if (!retryingUnavailable && isForbiddenAgentRequest(clean)) {
            val refusal = when (responseLanguage) {
                AppLanguage.FRENCH -> "Je ne peux pas accéder aux données locales ou au cache, supprimer des éléments ou des serveurs, ni fermer votre session."
                AppLanguage.ENGLISH -> "I can’t access local data or cache, delete items or servers, or sign you out."
                AppLanguage.ARABIC -> "لا يمكنني الوصول إلى البيانات المحلية أو ذاكرة التخزين المؤقت، أو حذف العناصر أو الخوادم، أو تسجيل خروجك."
            }
            activeSendRequestId = null
            _state.update { current -> current.copy(
                input = clearSubmittedAgentDraft(current.input, typed),
                messages = current.messages + ChatMessage(fromUser = true, text = clean) + ChatMessage(fromUser = false, text = refusal),
                sending = false,
                error = null,
            ) }
            return
        }

        // Explicit native navigation is safe and deterministic. Handle it locally instead of
        // waiting for business-context requests and an LLM round-trip to perform a tab switch.
        val localAction = if (!retryingUnavailable && attachments.isEmpty()) detectExplicitAgentLocalAction(clean) else null
        if (localAction != null) {
            executeLocalAction(clean, typed, localAction, responseLanguage, snapshot)
            return
        }

        val localNavigation = if (!retryingUnavailable && attachments.isEmpty()) detectExplicitAgentNavigationRequest(clean) else null
        if (localNavigation != null) {
            activeSendRequestId = null
            val localReply = when (responseLanguage) {
                AppLanguage.FRENCH -> "J’ouvre la rubrique demandée."
                AppLanguage.ENGLISH -> "Opening that section."
                AppLanguage.ARABIC -> "جارٍ فتح القسم المطلوب."
            }
            _state.update { current ->
                current.copy(
                    input = clearSubmittedAgentDraft(current.input, typed),
                    activeThreadTitle = current.activeThreadTitle.ifBlank { clean.take(48) },
                    messages = current.messages +
                        ChatMessage(fromUser = true, text = clean) +
                        ChatMessage(fromUser = false, text = localReply),
                    threadDirty = true,
                    streamingReply = "",
                    streamingTools = emptyList(),
                    sending = false,
                    error = null,
                )
            }
            _navigationRequests.tryEmit(localNavigation)
            AtlasLogBuffer.log("AGENT", "Handled explicit native navigation locally: ${localNavigation.destination}")
            return
        }

        val currentPolicy = snapshot.policy
        if (currentPolicy != null && currentPolicy.blocked) {
            _state.update {
                it.copy(error = "Accès à Atlas Agent suspendu pour ce compte. Contactez un administrateur.")
            }
            return
        }
        if (currentPolicy != null && currentPolicy.isDailyExhausted) {
            _state.update {
                it.copy(error = "Quota quotidien atteint — réinitialisation à minuit UTC. Veuillez patienter.")
            }
            return
        }
        if (currentPolicy != null && currentPolicy.isWeeklyExhausted) {
            _state.update {
                it.copy(error = "Quota hebdomadaire atteint — réinitialisation lundi à 00:00 UTC. Veuillez patienter.")
            }
            return
        }

        val activeId = snapshot.activeThreadId
        val requestId = UUID.randomUUID().toString()
        activeSendRequestId = requestId
        val resolvedTitle = snapshot.activeThreadTitle.ifBlank { clean.take(48) }
        val userBubble = if (retryingUnavailable) {
            snapshot.messages.lastOrNull()?.takeIf { it.fromUser && it.text == clean } ?: return
        } else {
            ChatMessage(fromUser = true, text = clean, attachmentNames = attachments.map { it.name })
        }

        AtlasLogBuffer.log("AGENT", "Chat request started: request=${requestId.take(8)}")
        _state.update {
            it.copy(
                input = clearSubmittedAgentDraft(it.input, typed),
                activeThreadTitle = resolvedTitle,
                sending = true,
                streamingReply = "",
                streamingTools = emptyList(),
                error = null,
                retryablePrompt = null,
                unconfirmedReply = null,
                reviewablePrompt = null,
                retryableThreadId = null,
                threadConflict = false,
                threadDirty = !retryingUnavailable,
                messages = if (retryingUnavailable) it.messages else it.messages + userBubble,
            )
        }

        viewModelScope.launch {
            val activeUser = (sessionManager.state.value as? SessionState.Active)?.user
            if (activeUser == null) {
                finishSendWithError(requestId, activeId, "Votre session a expiré. Reconnectez-vous puis réessayez.")
                return@launch
            }
            val requestScope = activeUser.scopeIdentity
            // Create/confirm the parent before chat; a manual 503 retry reuses that already-confirmed
            // parent and never repeats its write. Worker chat owns authorization and uses the session.
            val parentSaved = retryingUnavailable ||
                persistAgentThread(requestScope, activeId, resolvedTitle, snapshot.messages + userBubble)
            if (!parentSaved) {
                if (activeSendRequestId == requestId) activeSendRequestId = null
                _state.update { current ->
                    if (current.activeThreadId != activeId) current
                    else current.copy(
                        sending = false,
                        streamingReply = "",
                        streamingTools = emptyList(),
                        error = current.error ?: "The conversation snapshot was not confirmed. The message is kept here and was not sent to the assistant.",
                    )
                }
                return@launch
            }
            val startedMs = System.currentTimeMillis()
            val result = try {
                commerceRepository.assistChatStream(
                    message = clean,
                    role = activeUser.role,
                    username = activeUser.username,
                    threadId = activeId,
                    responseLanguage = responseLanguage,
                    onToken = { token ->
                        if (isCurrentSend(requestId, activeId)) {
                            _state.update { current ->
                                if (current.activeThreadId == activeId && current.sending) {
                                    current.copy(streamingReply = current.streamingReply + token)
                                } else current
                            }
                        }
                    },
                    onTool = { tool ->
                        if (isCurrentSend(requestId, activeId)) {
                            _state.update { current ->
                                if (current.activeThreadId == activeId && current.sending) {
                                    current.copy(streamingTools = current.streamingTools + tool)
                                } else current
                            }
                        }
                    },
                )
            } catch (cancelled: CancellationException) {
                val elapsedMs = (System.currentTimeMillis() - startedMs).coerceAtLeast(0L)
                val interrupted = resolveAgentStreamOutcome(
                    provisionalReply = _state.value.streamingReply,
                    result = ApiResult.Failure(
                        "STREAM_INTERRUPTED",
                        assistStreamFailureMessage(responseLanguage, "STREAM_INTERRUPTED"),
                    ),
                    elapsedMs = elapsedMs,
                    responseLanguage = responseLanguage,
                ) as AgentStreamOutcome.Failed
                AtlasLogBuffer.log(
                    "AGENT",
                    agentStreamFailureDiagnostic("cancelled", interrupted.failure.code, elapsedMs),
                    "WARN",
                )
                finishSendWithError(
                    requestId,
                    activeId,
                    interrupted.failure.message,
                    unconfirmedReply = interrupted.unconfirmedReply,
                    reviewablePrompt = userBubble.text,
                )
                throw cancelled
            } catch (_: Exception) {
                val elapsedMs = (System.currentTimeMillis() - startedMs).coerceAtLeast(0L)
                val interrupted = resolveAgentStreamOutcome(
                    provisionalReply = _state.value.streamingReply,
                    result = ApiResult.Failure(
                        "STREAM_ERROR",
                        assistStreamFailureMessage(responseLanguage, "STREAM_ERROR"),
                    ),
                    elapsedMs = elapsedMs,
                    responseLanguage = responseLanguage,
                ) as AgentStreamOutcome.Failed
                AtlasLogBuffer.log(
                    "AGENT",
                    agentStreamFailureDiagnostic("transport", interrupted.failure.code, elapsedMs),
                    "ERROR",
                )
                finishSendWithError(
                    requestId,
                    activeId,
                    interrupted.failure.message,
                    unconfirmedReply = interrupted.unconfirmedReply,
                    reviewablePrompt = userBubble.text,
                )
                // The parent user turn was confirmed before streaming. Do not write the local partial reply.
                return@launch
            }

            val currentScope = (sessionManager.state.value as? SessionState.Active)?.user?.scopeIdentity
            if (requestScope != currentScope) {
                finishSendWithError(requestId, activeId, "La session a changé pendant la réponse. Réessayez.")
                return@launch
            }
            if (!isCurrentSend(requestId, activeId)) {
                AtlasLogBuffer.log("AGENT", "Discarded response for an inactive conversation")
                return@launch
            }
            val elapsedMs = (System.currentTimeMillis() - startedMs).coerceAtLeast(0L)
            when (val outcome = resolveAgentStreamOutcome(_state.value.streamingReply, result, elapsedMs, responseLanguage)) {
                is AgentStreamOutcome.Failed -> {
                    val failure = outcome.failure
                    val failurePhase = when {
                        failure.httpStatus != null -> "http"
                        failure.code == "STREAM_INCOMPLETE" -> "eof"
                        else -> "stream"
                    }
                    AtlasLogBuffer.log(
                        "AGENT",
                        agentStreamFailureDiagnostic(failurePhase, failure.code, elapsedMs),
                        "ERROR",
                    )
                    // A 503 may be retried only after a separate confirmation dialog. If any
                    // streamed text exists, treat it as ambiguous and do not offer direct retry.
                    val retryPrompt = if (failure.httpStatus == 503 && outcome.unconfirmedReply == null) {
                        userBubble.text
                    } else null
                    if (retryPrompt != null) retryableResponseLanguage = responseLanguage
                    val refreshedPolicy = if (failure.httpStatus == 429 || failure.code == "AGENT_QUOTA") {
                        (commerceRepository.agentPolicy() as? ApiResult.Success)?.data
                    } else null
                    finishSendWithError(
                        requestId,
                        activeId,
                        failure.message,
                        updatedPolicy = refreshedPolicy,
                        retryablePrompt = retryPrompt,
                        unconfirmedReply = outcome.unconfirmedReply,
                        reviewablePrompt = userBubble.text,
                    )
                }

                is AgentStreamOutcome.Completed -> {
                    AtlasLogBuffer.log("AGENT", "Chat response completed in ${elapsedMs.coerceAtLeast(1L)}ms")
                    val replyBubble = outcome.reply
                    if (!isCurrentSend(requestId, activeId)) return@launch
                    val allMessages = _state.value.messages + replyBubble
                    val summaryEntry = AgentThreadSummaryDto(
                        id = activeId,
                        title = resolvedTitle,
                        messageCount = allMessages.size,
                    )
                    // Only the authoritative done.reply enters messages or conversation persistence.
                    val threadSaved = persistAgentThread(requestScope, activeId, resolvedTitle, allMessages)
                    activeSendRequestId = null
                    _state.update { current ->
                        if (current.activeThreadId != activeId) current
                        else current.copy(
                            sending = false,
                            streamingReply = "",
                            streamingTools = emptyList(),
                            unconfirmedReply = null,
                            reviewablePrompt = null,
                            attachments = emptyList(),
                            messages = allMessages,
                            threadDirty = !threadSaved,
                            threads = if (threadSaved) listOf(summaryEntry) + current.threads.filterNot { it.id == activeId } else current.threads,
                        )
                    }

                    if (!threadSaved && requestScope == (sessionManager.state.value as? SessionState.Active)?.user?.scopeIdentity) {
                        _notices.tryEmit(conversationSaveFailureNotice(responseLanguage))
                    }

                    // Immediately refresh live token quota counter.
                    val updatedPolicy = (commerceRepository.agentPolicy() as? ApiResult.Success)?.data
                    if (updatedPolicy != null && requestScope == (sessionManager.state.value as? SessionState.Active)?.user?.scopeIdentity) {
                        _state.update { it.copy(policy = updatedPolicy) }
                    }
                }
            }
        }
    }

    private fun isCurrentSend(requestId: String, threadId: String): Boolean =
        activeSendRequestId == requestId && _state.value.activeThreadId == threadId

    private fun finishSendWithError(
        requestId: String,
        threadId: String,
        message: String,
        updatedPolicy: AgentPolicyDto? = null,
        retryablePrompt: String? = null,
        unconfirmedReply: ChatMessage? = null,
        reviewablePrompt: String? = null,
    ) {
        if (!isCurrentSend(requestId, threadId)) return
        activeSendRequestId = null
        _state.update { current ->
            if (current.activeThreadId != threadId) current
            else current.copy(
                sending = false,
                streamingReply = "",
                streamingTools = emptyList(),
                unconfirmedReply = unconfirmedReply,
                reviewablePrompt = reviewablePrompt,
                policy = updatedPolicy ?: current.policy,
                retryablePrompt = retryablePrompt,
                error = message,
            )
        }
    }

    fun approveProposal(messageId: String, proposalId: String) {
        if (proposalId.isBlank() || _state.value.approvingId != null) return
        val proposal = _state.value.messages
            .firstOrNull { it.id == messageId }?.proposals
            ?.firstOrNull { it.proposalId == proposalId }
        if (proposal == null) {
            _notices.tryEmit("Cette action ne peut pas être vérifiée et n’a pas été exécutée.")
            return
        }
        if (isForbiddenAgentProposal(proposal)) {
            _notices.tryEmit("Cette action n’est pas autorisée dans Atlas Agent.")
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(approvingId = proposalId) }
            when (val res = commerceRepository.assistApprove(proposalId)) {
                is ApiResult.Failure -> {
                    _state.update { it.copy(approvingId = null) }
                    _notices.tryEmit(res.message)
                }

                is ApiResult.Success -> {
                    _state.update { current ->
                        current.copy(
                            approvingId = null,
                            messages = current.messages.map { msg ->
                                if (msg.id == messageId) {
                                    msg.copy(approvedIds = msg.approvedIds + proposalId)
                                } else {
                                    msg
                                }
                            },
                        )
                    }
                    _notices.tryEmit(res.data.message ?: "Action approuvée et exécutée.")
                    refreshContext()
                }
            }
        }
    }

    private fun requiresSensitiveConfirmation(prompt: String): Boolean {
        val normalized = Normalizer.normalize(prompt.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
        val markers = listOf(
            "government", "gouvernement", "ministere", "ministry", "police", "tribunal", "justice",
            "impot", "tax authority", "passeport", "passport", "carte nationale", "carte d'identite",
            "identifiant fiscal", "numero fiscal", "mot de passe", "password", "api key", "cle api",
            "iban", "rib", "medical", "sante", "health", "dossier medical", "numero de securite sociale",
        )
        return markers.any { marker ->
            if (marker.contains(' ')) normalized.contains(marker)
            else Regex("(^|[^a-z0-9])${Regex.escape(marker)}([^a-z0-9]|$)").containsMatchIn(normalized)
        }
    }

    companion object {
        /** Identical `t-${Date.now().toString(36)}` thread ID format used by `AtlasAgent.tsx` on Web. */
        fun newWebCompatibleThreadId(): String =
            "t-${java.lang.Long.toString(System.currentTimeMillis(), 36)}"
    }
}

/** Keep the empty conversation placeholder visible only while there is no content to show. */
internal fun shouldShowAgentChatSkeleton(state: AgentViewModel.UiState): Boolean =
    state.messages.isEmpty() && (state.loadingContext || state.loadingThread)
