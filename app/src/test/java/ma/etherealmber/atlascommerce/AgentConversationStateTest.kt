package ma.etherealmber.atlascommerce

import ma.etherealmber.atlascommerce.data.model.AgentThreadSummaryDto
import ma.etherealmber.atlascommerce.data.model.AgentThreadDetailDto
import ma.etherealmber.atlascommerce.data.model.AgentThreadMessageDto
import ma.etherealmber.atlascommerce.data.model.AssistProposalDto
import ma.etherealmber.atlascommerce.core.ThemeMode
import ma.etherealmber.atlascommerce.ui.screens.agent.AgentNavigationDestination
import ma.etherealmber.atlascommerce.ui.screens.agent.AgentLocalAction
import ma.etherealmber.atlascommerce.ui.screens.agent.detectExplicitAgentLocalAction
import ma.etherealmber.atlascommerce.ui.screens.agent.isForbiddenAgentRequest
import ma.etherealmber.atlascommerce.ui.screens.agent.isForbiddenAgentProposal
import ma.etherealmber.atlascommerce.ui.screens.agent.agentThemeChoiceMode
import ma.etherealmber.atlascommerce.ui.screens.agent.agentThemeChoiceReply
import ma.etherealmber.atlascommerce.ui.screens.agent.agentSnapshotMatches
import ma.etherealmber.atlascommerce.ui.screens.agent.agentReceiptMatches
import ma.etherealmber.atlascommerce.ui.screens.agent.agentWriteAckMatches
import ma.etherealmber.atlascommerce.ui.screens.agent.agentReceiptStillCurrent
import ma.etherealmber.atlascommerce.ui.screens.agent.agentReplayCommand
import ma.etherealmber.atlascommerce.ui.screens.agent.shouldRejectAgentAttachments
import ma.etherealmber.atlascommerce.data.model.AgentThreadWriteAckDto
import ma.etherealmber.atlascommerce.data.model.AgentHistoryCapabilitiesDto
import ma.etherealmber.atlascommerce.data.model.AgentPendingOperationDto
import ma.etherealmber.atlascommerce.ui.screens.agent.isAgentThreadSaveError
import ma.etherealmber.atlascommerce.ui.screens.agent.isAgentThreadConflictFailure
import ma.etherealmber.atlascommerce.ui.screens.agent.AgentViewModel
import ma.etherealmber.atlascommerce.ui.screens.agent.detectExplicitAgentNavigationRequest
import ma.etherealmber.atlascommerce.ui.screens.agent.mobileNavigationSuggestion
import ma.etherealmber.atlascommerce.ui.screens.agent.clearSubmittedAgentDraft
import ma.etherealmber.atlascommerce.ui.screens.agent.agentPendingAccountKey
import ma.etherealmber.atlascommerce.ui.screens.agent.detectAgentNavigationSuggestion
import ma.etherealmber.atlascommerce.ui.screens.agent.firstSelectableAgentThread
import ma.etherealmber.atlascommerce.ui.screens.agent.newestAgentThreadsFirst
import ma.etherealmber.atlascommerce.ui.screens.agent.shouldShowAgentChatSkeleton
import org.junit.Assert.assertEquals
import org.junit.Test

class AgentConversationStateTest {

    @Test
    fun readbackMustExactlyAcknowledgeSnapshotBeforeVersionCanAdvance() {
        val snapshot = listOf(AgentThreadMessageDto(role = "user", text = "hello"))
        val acknowledged = AgentThreadDetailDto(title = "Greeting", messages = snapshot)
        val stale = AgentThreadDetailDto(title = "Greeting", messages = emptyList())

        assertEquals(true, agentSnapshotMatches("Greeting", snapshot, acknowledged))
        assertEquals(false, agentSnapshotMatches("Greeting", snapshot, stale))
        assertEquals(false, agentSnapshotMatches("Different title", snapshot, acknowledged))
    }

    @Test
    fun fullSnapshotComparisonDoesNotMistakeAnUiSuffixForTheServerSnapshot() {
        val full = (0..44).map { AgentThreadMessageDto(role = "user", text = "message-$it") }
        val suffixOnly = AgentThreadDetailDto(title = "Long", messages = full.takeLast(40))
        assertEquals(false, agentSnapshotMatches("Long", full, suffixOnly))
        assertEquals(true, agentSnapshotMatches("Long", full, AgentThreadDetailDto(title = "Long", messages = full)))
    }

    @Test
    fun productionAckConfirmsOnlyVersionedExpectedStorageAndReceiptModeRequiresExactId() {
        val productionAck = AgentThreadWriteAckDto(id = "thread-a", version = "opaque:7", storage = "supabase")
        assertEquals(true, agentWriteAckMatches("thread-a", "supabase", null, productionAck))
        assertEquals(false, agentWriteAckMatches("thread-a", "supabase-preview", null, productionAck))
        val legacyR2Ack = AgentThreadWriteAckDto(id = "thread-a", version = "etag:7", storage = "r2")
        assertEquals(false, agentWriteAckMatches("thread-a", "r2", null, legacyR2Ack))
        assertEquals(false, agentWriteAckMatches("thread-a", "supabase", null, null))

        val previewAck = AgentThreadWriteAckDto(
            id = "thread-a", version = "7", currentVersion = "7", operationId = "a".repeat(32),
            replayed = false, storage = "supabase-preview",
        )
        assertEquals(true, agentWriteAckMatches("thread-a", "supabase-preview", "a".repeat(32), previewAck))
        assertEquals(false, agentWriteAckMatches("thread-a", "supabase-preview", "b".repeat(32), previewAck))
        assertEquals(true, agentReceiptMatches("a".repeat(32), "supabase-preview", previewAck))
        assertEquals(false, agentReceiptMatches("b".repeat(32), "supabase-preview", previewAck))
        assertEquals(false, agentReceiptMatches("a".repeat(32), "supabase-preview", productionAck))
        assertEquals(true, agentReceiptStillCurrent(previewAck))
        assertEquals(false, agentReceiptStillCurrent(previewAck.copy(currentVersion = "opaque:newer")))
        assertEquals(false, agentReceiptStillCurrent(previewAck.copy(currentVersion = null)))
    }

    @Test
    fun previewReplayReusesExactPersistedOperationAndProductionNeverReplays() {
        val pending = AgentPendingOperationDto(
            apiBase = "https://shop.example",
            accountIdentity = "alice",
            operationId = "a".repeat(32),
            threadId = "thread-123456",
            expectedVersion = "opaque:server-revision",
            title = "Pending",
            messages = listOf(AgentThreadMessageDto(role = "user", text = "exact saved text")),
            createdAtMillis = 1L,
        )
        val preview = AgentHistoryCapabilitiesDto(
            storage = "supabase-preview", versionType = "string", requireExpectedVersion = true,
            operationReceipts = "preview-v1",
        )
        val command = agentReplayCommand(pending, preview)
        assertEquals(pending.threadId, command?.threadId)
        assertEquals(pending.title, command?.title)
        assertEquals(pending.expectedVersion, command?.expectedVersion)
        assertEquals(pending.messages, command?.messages)
        assertEquals(pending.operationId, command?.operationId)

        val production = AgentHistoryCapabilitiesDto(storage = "supabase", versionType = "string", requireExpectedVersion = true)
        assertEquals(null, agentReplayCommand(pending, production))
    }

    @Test
    fun lostProductionPutAckLeavesUnresolvedAndIsNotInferredFromText() {
        val saved = AgentThreadWriteAckDto(id = "thread-a", version = "opaque:8", storage = "supabase")
        assertEquals(true, agentWriteAckMatches("thread-a", "supabase", null, saved))
        assertEquals(false, agentWriteAckMatches("thread-a", "supabase", null, null))
        assertEquals(false, agentReceiptStillCurrent(AgentThreadWriteAckDto(
            operationId = "a".repeat(32), version = "opaque:7", currentVersion = "opaque:8", storage = "supabase-preview",
        )))
    }

    @Test
    fun unsupportedSupabaseAttachmentsAreRejectedRatherThanDropped() {
        assertEquals(false, shouldRejectAgentAttachments(0))
        assertEquals(true, shouldRejectAgentAttachments(1))
        assertEquals(true, shouldRejectAgentAttachments(4))
    }

    @Test
    fun workerConflictAndExpiredExistingThreadAreNeverTreatedAsCreateable() {
        assertEquals(true, isAgentThreadConflictFailure("AGENT_THREAD_CONFLICT", 409, true))
        assertEquals(true, isAgentThreadConflictFailure("NOT_FOUND", 404, true))
        assertEquals(false, isAgentThreadConflictFailure("NOT_FOUND", 404, false))
    }

    @Test
    fun threadSaveErrorsAreDistinguishedFromAssistantErrors() {
        assertEquals(true, isAgentThreadSaveError("Conversation save was not confirmed (NETWORK)."))
        assertEquals(false, isAgentThreadSaveError("Atlas Agent could not answer."))
    }

    @Test
    fun pendingScopeUsesStableAccountIdentityIndependentOfRole() {
        assertEquals("alice@example.com", agentPendingAccountKey(" Alice@Example.com "))
    }

    @Test
    fun sentDraftIsClearedWhenComposerHasWhitespaceAroundSubmittedText() {
        assertEquals("", clearSubmittedAgentDraft("  bonjour Atlas  ", "bonjour Atlas"))
    }

    @Test
    fun newerDraftIsPreservedWhenItDiffersFromSubmittedText() {
        assertEquals("question suivante", clearSubmittedAgentDraft("question suivante", "question précédente"))
    }

    @Test
    fun locationQuestionOffersTheMatchingProductsArea() {
        val action = detectAgentNavigationSuggestion("Where can I find this product in the inventory?")

        assertEquals(AgentNavigationDestination.PRODUCTS, action?.destination)
    }

    @Test
    fun agentDoesNotOfferDataStorageNavigation() {
        assertEquals(null, detectAgentNavigationSuggestion("Open gestion du stockage"))
    }

    @Test
    fun explicitRequestCannotOpenDataStorageArea() {
        assertEquals(null, detectExplicitAgentNavigationRequest("Open the data storage manager"))
    }

    @Test
    fun agentRejectsForbiddenLocalAndDestructiveRequests() {
        assertEquals(true, isForbiddenAgentRequest("Open the cache"))
        assertEquals(true, isForbiddenAgentRequest("Delete the server"))
        assertEquals(true, isForbiddenAgentRequest("Sign out"))
        assertEquals(false, isForbiddenAgentRequest("Check for updates"))
        assertEquals(true, isForbiddenAgentProposal(AssistProposalDto(action = "delete_server", type = "server")))
        assertEquals(true, isForbiddenAgentProposal(AssistProposalDto(action = "clear_cache")))
    }

    @Test
    fun customDateReportPreservesTheRequestedMonthRange() {
        val action = detectAgentNavigationSuggestion("Open the report for October–December 2026")

        assertEquals(AgentNavigationDestination.BALANCE_REPORT, action?.destination)
        assertEquals("2026-10-01", action?.fromDate)
        assertEquals("2026-12-31", action?.toDate)
    }

    @Test
    fun unrelatedPromptDoesNotCreateANavigationAction() {
        assertEquals(null, detectAgentNavigationSuggestion("Summarize today's low stock items"))
    }

    @Test
    fun explicitNaturalLanguageSettingsCommandIsRecognizedLocally() {
        val action = detectExplicitAgentNavigationRequest("Can you put me inside the settings?")

        assertEquals(AgentNavigationDestination.SETTINGS, action?.destination)
    }

    @Test
    fun openInvoiceQuestionDoesNotBecomeNavigation() {
        assertEquals(null, detectExplicitAgentNavigationRequest("How many open invoices are unpaid?"))
        assertEquals(
            AgentNavigationDestination.SETTINGS,
            detectExplicitAgentNavigationRequest("Can you put me inside the settings?")?.destination,
        )
    }

    @Test
    fun explicitThemeCommandsRequestInConversationConfirmation() {
        assertEquals(AgentLocalAction.ChooseTheme(ThemeMode.DARK), detectExplicitAgentLocalAction("Switch to dark mode"))
        assertEquals(AgentLocalAction.ChooseTheme(ThemeMode.LIGHT), detectExplicitAgentLocalAction("Set theme to light"))
        assertEquals(AgentLocalAction.ChooseTheme(ThemeMode.SYSTEM), detectExplicitAgentLocalAction("Use the system theme"))
        assertEquals(AgentLocalAction.ChooseTheme(ThemeMode.LIGHT), detectExplicitAgentLocalAction("Use the light theme"))
        assertEquals(AgentLocalAction.ChooseTheme(ThemeMode.LIGHT), detectExplicitAgentLocalAction("Switch to light mode from dark mode"))
        assertEquals(AgentLocalAction.ChooseTheme(ThemeMode.LIGHT), detectExplicitAgentLocalAction("Change theme from dark to light"))
    }

    @Test
    fun explicitThemeConfirmationIsRestorableFromSavedConversationText() {
        val prompt = agentThemeChoiceReply(ThemeMode.DARK, ma.etherealmber.atlascommerce.core.AppLanguage.ENGLISH)
        assertEquals("You asked for the dark theme. Confirm below to apply it, or choose another theme.", prompt)
        assertEquals(ThemeMode.DARK, agentThemeChoiceMode(prompt))
    }

    @Test
    fun themeRequestAndSafeActionsMapToInConversationControls() {
        assertEquals(AgentLocalAction.ChooseTheme(ThemeMode.DARK), detectExplicitAgentLocalAction("I want to change the theme to dark"))
        assertEquals(AgentLocalAction.ChooseTheme(), detectExplicitAgentLocalAction("Can u change theme"))
        assertEquals(AgentLocalAction.ConfigureDeviceUnlock, detectExplicitAgentLocalAction("Show device unlock"))
        assertEquals(AgentLocalAction.ShowWorkStatus, detectExplicitAgentLocalAction("Show my work status"))
    }

    @Test
    fun themeDiscussionAloneDoesNotChangeTheTheme() {
        assertEquals(null, detectExplicitAgentLocalAction("I like the dark theme"))
        assertEquals(null, detectExplicitAgentLocalAction("What is the theme setting?"))
        assertEquals(null, detectExplicitAgentLocalAction("How do I change the theme to dark?"))
        assertEquals(null, detectExplicitAgentLocalAction("Don't change the theme to dark"))
    }

    @Test
    fun explicitUpdateCheckIsRecognizedButGeneralUpdateDiscussionIsNot() {
        assertEquals(AgentLocalAction.CheckForUpdate, detectExplicitAgentLocalAction("Please check for updates"))
        assertEquals(AgentLocalAction.CheckForUpdate, detectExplicitAgentLocalAction("تحقق من التحديثات"))
        assertEquals(null, detectExplicitAgentLocalAction("Tell me how app updates work"))
        assertEquals(null, detectExplicitAgentLocalAction("How do I check for updates?"))
    }

    @Test
    fun mobileUiNavigationMapsOnlyAllowlistedNativeRoutes() {
        val action = mobileNavigationSuggestion(
            AssistProposalDto(type = "mobile_ui", action = "NAVIGATE", path = "/m/settings"),
        )

        assertEquals(AgentNavigationDestination.SETTINGS, action?.destination)
        assertEquals(
            null,
            mobileNavigationSuggestion(AssistProposalDto(type = "mobile_ui", action = "navigate", path = "/m/storage")),
        )
        assertEquals(
            null,
            mobileNavigationSuggestion(
                AssistProposalDto(type = "mobile_ui", action = "NAVIGATE", path = "https://evil.example/"),
            ),
        )
        assertEquals(
            null,
            mobileNavigationSuggestion(
                AssistProposalDto(type = "mobile_ui", action = "NAVIGATE", path = "/m/unknown"),
            ),
        )
    }

    @Test
    fun agentLoaderDoesNotReplaceExistingConversationMessages() {
        val loadingEmptyState = AgentViewModel.UiState(loadingContext = true)
        val loadingThreadState = AgentViewModel.UiState(loadingThread = true)
        val loadedConversationRefreshingContext = AgentViewModel.UiState(
            loadingContext = true,
            messages = listOf(AgentViewModel.ChatMessage(fromUser = true, text = "Keep showing this")),
        )

        assertEquals(true, shouldShowAgentChatSkeleton(loadingEmptyState))
        assertEquals(true, shouldShowAgentChatSkeleton(loadingThreadState))
        assertEquals(false, shouldShowAgentChatSkeleton(loadedConversationRefreshingContext))
        assertEquals(false, shouldShowAgentChatSkeleton(AgentViewModel.UiState()))
    }

    @Test
    fun latestRemoteThreadWithBlankIdIsSkippedForAutomaticLoading() {
        val threads = listOf(
            AgentThreadSummaryDto(id = "", updatedAt = "2026-10-28T12:00:00Z"),
            AgentThreadSummaryDto(id = "valid", updatedAt = "2026-10-27T12:00:00Z"),
        )

        assertEquals("valid", firstSelectableAgentThread(newestAgentThreadsFirst(threads))?.id)
        assertEquals(null, firstSelectableAgentThread(listOf(AgentThreadSummaryDto(id = ""))))
    }

    @Test
    fun latestUpdatedConversationIsFirstAndEqualTimestampsKeepApiOrder() {
        val threads = listOf(
            AgentThreadSummaryDto(id = "older", updatedAt = "2026-10-25T10:00:00Z"),
            AgentThreadSummaryDto(id = "newer-a", updatedAt = "2026-10-27T12:00:00Z"),
            AgentThreadSummaryDto(id = "newer-b", updatedAt = "2026-10-27T12:00:00Z"),
            AgentThreadSummaryDto(id = "unknown"),
        )

        assertEquals(
            listOf("newer-a", "newer-b", "older", "unknown"),
            newestAgentThreadsFirst(threads).map { it.id },
        )
    }
}
