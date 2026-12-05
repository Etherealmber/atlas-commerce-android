package ma.etherealmber.atlascommerce.ui.screens.agent

import ma.etherealmber.atlascommerce.data.model.AgentHistoryCapabilitiesDto
import ma.etherealmber.atlascommerce.data.model.AgentPendingOperationDto
import ma.etherealmber.atlascommerce.data.model.AssistChatResponseDto
import ma.etherealmber.atlascommerce.data.model.AssistProposalDto
import ma.etherealmber.atlascommerce.data.model.AssistToolTraceDto
import ma.etherealmber.atlascommerce.core.AppLanguage
import ma.etherealmber.atlascommerce.core.net.ApiResult
import com.squareup.moshi.Moshi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentStreamingTest {

    @Test
    fun `tokens followed by an error remain a local unconfirmed partial with a separate failure`() {
        val outcome = resolveAgentStreamOutcome(
            provisionalReply = "partial output",
            result = ApiResult.Failure("STREAM_ERROR", "Safe failure copy"),
            elapsedMs = 250L,
        )

        assertTrue(outcome is AgentStreamOutcome.Failed)
        val failed = outcome as AgentStreamOutcome.Failed
        assertEquals("Safe failure copy", failed.failure.message)
        assertEquals("partial output", failed.unconfirmedReply?.text)
        assertTrue(failed.unconfirmedReply?.unconfirmed == true)
        assertTrue(failed.unconfirmedReply?.failed == true)
        // Failed outcomes never carry a completed assistant message for persistence.
        assertFalse(outcome is AgentStreamOutcome.Completed)
    }

    @Test
    fun `error before any token creates no partial reply`() {
        val outcome = resolveAgentStreamOutcome(
            provisionalReply = "",
            result = ApiResult.Failure("STREAM_ERROR", "Safe failure copy"),
            elapsedMs = 100L,
        ) as AgentStreamOutcome.Failed

        assertEquals("Safe failure copy", outcome.failure.message)
        assertNull(outcome.unconfirmedReply)
    }

    @Test
    fun `blank done reply is a failure and streamed text remains unconfirmed`() {
        val outcome = resolveAgentStreamOutcome(
            provisionalReply = "partial output",
            result = ApiResult.Success(AssistChatResponseDto()),
            elapsedMs = 200L,
            responseLanguage = AppLanguage.ENGLISH,
        ) as AgentStreamOutcome.Failed

        assertEquals("INVALID_DONE", outcome.failure.code)
        assertEquals("The Atlas Agent reply was not confirmed. Tools may already have run.", outcome.failure.message)
        assertEquals("partial output", outcome.unconfirmedReply?.text)
        assertTrue(outcome.unconfirmedReply?.unconfirmed == true)
    }

    @Test
    fun `sending and unresolved recovery state block conversation changes`() {
        val partialReply = AgentViewModel.ChatMessage(fromUser = false, text = "partial", unconfirmed = true)

        assertTrue(shouldBlockAgentConversationChange(AgentViewModel.UiState(sending = true)))
        assertTrue(shouldBlockAgentConversationChange(AgentViewModel.UiState(savingThreadIds = setOf("thread-1"))))
        assertTrue(shouldBlockAgentConversationChange(AgentViewModel.UiState(recoveringOperationIds = setOf("operation-1"))))
        assertTrue(shouldBlockAgentConversationChange(AgentViewModel.UiState(unconfirmedReply = partialReply)))
        assertTrue(shouldBlockAgentConversationChange(AgentViewModel.UiState(reviewablePrompt = "submitted prompt")))
        assertFalse(shouldBlockAgentConversationChange(AgentViewModel.UiState()))
    }

    @Test
    fun `quick actions remain available on tablets and active conversations`() {
        assertTrue(
            shouldShowPinnedAgentQuickActions(
                isActive = true,
                isTabletLayout = true,
                hasMessages = false,
                loadingContext = false,
                loadingThread = false,
            ),
        )
        assertTrue(
            shouldShowPinnedAgentQuickActions(
                isActive = true,
                isTabletLayout = false,
                hasMessages = true,
                loadingContext = false,
                loadingThread = false,
            ),
        )
        assertFalse(
            shouldShowPinnedAgentQuickActions(
                isActive = true,
                isTabletLayout = false,
                hasMessages = false,
                loadingContext = false,
                loadingThread = false,
            ),
        )
        assertTrue(
            shouldShowPinnedAgentQuickActions(
                isActive = true,
                isTabletLayout = false,
                hasMessages = false,
                quotaLocked = true,
                loadingContext = false,
                loadingThread = false,
            ),
        )
        assertFalse(
            shouldShowPinnedAgentQuickActions(
                isActive = true,
                isTabletLayout = true,
                hasMessages = true,
                loadingContext = true,
                loadingThread = false,
            ),
        )
        assertFalse(
            shouldShowPinnedAgentQuickActions(
                isActive = false,
                isTabletLayout = true,
                hasMessages = true,
                loadingContext = false,
                loadingThread = false,
            ),
        )
    }

    @Test
    fun `assistant quick prompts are disabled for loading quota and unresolved-save states`() {
        val usableState = AgentViewModel.UiState(
            historyCapability = AgentHistoryCapabilitiesDto(
                storage = "supabase",
                versionType = "string",
                requireExpectedVersion = true,
            ),
        )
        assertTrue(canUseAgentQuickPrompts(usableState, quotaLocked = false))
        assertFalse(canUseAgentQuickPrompts(usableState.copy(sending = true), quotaLocked = false))
        assertFalse(canUseAgentQuickPrompts(usableState.copy(loadingContext = true), quotaLocked = false))
        assertFalse(canUseAgentQuickPrompts(usableState.copy(loadingThread = true), quotaLocked = false))
        assertFalse(canUseAgentQuickPrompts(usableState.copy(savingThreadIds = setOf("thread-1")), quotaLocked = false))
        assertFalse(canUseAgentQuickPrompts(usableState.copy(recoveringOperationIds = setOf("operation-1")), quotaLocked = false))
        assertFalse(canUseAgentQuickPrompts(usableState.copy(unconfirmedReply = AgentViewModel.ChatMessage(
            fromUser = false,
            text = "partial",
            unconfirmed = true,
        )), quotaLocked = false))
        assertFalse(canUseAgentQuickPrompts(usableState.copy(reviewablePrompt = "ambiguous prompt"), quotaLocked = false))
        assertFalse(canUseAgentQuickPrompts(usableState.copy(unresolvedOperations = listOf(
            AgentPendingOperationDto(
                apiBase = "https://atlas.example",
                accountIdentity = "owner",
                operationId = "operation-1",
                threadId = "thread-1",
                expectedVersion = null,
                title = "Pending conversation",
                messages = emptyList(),
                createdAtMillis = 1L,
            ),
        )), quotaLocked = false))
        assertFalse(canUseAgentQuickPrompts(usableState, quotaLocked = true))
        assertFalse(canUseAgentQuickPrompts(AgentViewModel.UiState(), quotaLocked = false))
    }

    @Test
    fun `in-flight pending save is visibly distinguished without hiding its encrypted record`() {
        val activeSave = AgentPendingOperationDto(
            apiBase = "https://atlas.example",
            accountIdentity = "owner",
            operationId = "operation-1",
            threadId = "thread-active",
            expectedVersion = null,
            title = "Pending conversation",
            messages = emptyList(),
            createdAtMillis = 1L,
        )
        val olderUnresolved = activeSave.copy(operationId = "operation-2", threadId = "thread-old")

        val state = AgentViewModel.UiState(
            unresolvedOperations = listOf(activeSave, olderUnresolved),
            savingThreadIds = setOf("thread-active"),
        )

        assertEquals(2, state.unresolvedOperations.size)
        assertTrue(isAgentPendingOperationSaving(activeSave, state.savingThreadIds))
        assertFalse(isAgentPendingOperationSaving(olderUnresolved, state.savingThreadIds))
        assertFalse(isAgentPendingOperationSaving(activeSave, emptySet()))
    }

    @Test
    fun `stream failure diagnostics contain only allowlisted phase code and timing`() {
        assertEquals(
            "[agent-stream-failed] phase=stream code=OTHER elapsed_ms=250",
            agentStreamFailureDiagnostic("customer data", "PRIVATE_VALUE", 250L),
        )
    }

    @Test
    fun `successful done confirms only the authoritative final reply`() {
        val outcome = resolveAgentStreamOutcome(
            provisionalReply = "provisional fragment",
            result = ApiResult.Success(AssistChatResponseDto(reply = "final done reply")),
            elapsedMs = 400L,
        ) as AgentStreamOutcome.Completed

        assertEquals("final done reply", outcome.reply.text)
        assertFalse(outcome.reply.unconfirmed)
        assertNull(outcome.reply.failed)
    }

    @Test
    fun `done reply replaces provisional tokens without duplication`() {
        assertEquals(
            "Bonjour à vous.",
            replaceProvisionalReply("Bonjour ", "Bonjour à vous."),
        )
    }

    @Test
    fun `done json decodes tool trace proposals and final response metadata`() {
        val payload = """
            {
              "reply":"Done reply",
              "tool_trace":[{"name":"inventory.read","ok":true}],
              "proposals":[{"type":"inventory_adjustment","product_id":1,"product_name":"Produit","sku":"P1","delta":2,"current_stock":20,"requires_approval":true}],
              "usage":{"prompt":20,"completion":8},
              "documents":[],
              "thread_id":"android-thread",
              "task":"general",
              "history_turns":0
            }
        """.trimIndent()
        val response = Moshi.Builder().build()
            .adapter(AssistChatResponseDto::class.java)
            .fromJson(payload)!!

        assertEquals("Done reply", response.reply)
        assertEquals("android-thread", response.threadId)
        assertEquals(20L, response.usage?.prompt)
        assertEquals("inventory_adjustment", response.proposals.single().type)
        assertEquals(1L, response.proposals.single().productId)
        assertEquals("inventory.read", response.toolTrace.single().name)
    }

    @Test
    fun `stream token fragments are accumulated while done reply remains authoritative`() {
        val streamedTokens = listOf("Bon", "jour", " à vous")
        assertEquals("Bonjour à vous", streamedTokens.joinToString(separator = ""))
        assertEquals("Bonjour à vous.", replaceProvisionalReply(streamedTokens.joinToString(""), "Bonjour à vous."))
    }

    @Test
    fun `approval keeps the server issued proposal id`() {
        val json = """{"proposals":[{"proposal_id":"server-proposal-123","type":"inventory_adjustment","requires_approval":true}]}"""
        val response = Moshi.Builder().build().adapter(AssistChatResponseDto::class.java).fromJson(json)!!
        assertEquals("server-proposal-123", response.proposals.single().proposalId)
        assertEquals(true, response.proposals.single().requiresApproval)
    }

    @Test
    fun `stream final metadata stays attached and proposals keep only server supplied ids`() {
        val finalResponse = AssistChatResponseDto(
            reply = "Stock ajusté sur proposition.",
            toolTrace = listOf(AssistToolTraceDto(name = "inventory.adjust.propose", ok = true)),
            proposals = listOf(
                AssistProposalDto(
                    type = "inventory_adjustment",
                    productId = 1,
                    productName = "Produit",
                    sku = "P1",
                    delta = 2.0,
                    currentStock = 20.0,
                    note = "Proposition assistant IA",
                    requiresApproval = true,
                ),
            ),
        )

        assertEquals("inventory.adjust.propose", finalResponse.toolTrace.single().name)
        assertEquals("Produit", finalResponse.proposals.single().productName)
        assertFalse(finalResponse.proposals.single().proposalId.orEmpty().isNotBlank())
    }
}
