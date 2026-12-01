package ma.etherealmber.atlascommerce

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.runBlocking
import ma.etherealmber.atlascommerce.core.security.AtRestCipher
import ma.etherealmber.atlascommerce.data.model.AgentHistoryCapabilitiesDto
import ma.etherealmber.atlascommerce.data.model.AgentPendingOperationDto
import ma.etherealmber.atlascommerce.data.model.AgentThreadMessageDto
import ma.etherealmber.atlascommerce.data.model.AssistStatusDto
import ma.etherealmber.atlascommerce.data.repo.AgentPendingOperationStore
import ma.etherealmber.atlascommerce.data.repo.AgentPendingScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.util.Base64

class AgentPendingOperationStoreTest {
    private val cipher = object : AtRestCipher {
        override fun encryptAtRest(plain: String) = "test:" + Base64.getEncoder().encodeToString(plain.toByteArray())
        override fun decryptAtRest(stored: String?) = stored?.removePrefix("test:")?.let { String(Base64.getDecoder().decode(it)) }
    }

    @Test fun unresolvedProductionPutSurvivesProcessDeathAndAccountApiOriginChanges() = runBlocking {
        val root = Files.createTempDirectory("agent-pending").toFile()
        try {
            val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
            val scope = AgentPendingScope("https://shop.example", "alice")
            val operation = AgentPendingOperationDto(
                apiBase = scope.apiBase,
                accountIdentity = scope.accountIdentity,
                operationId = "operation-123456",
                threadId = "thread-123456",
                expectedVersion = "opaque:expected-version",
                title = "Production PUT with lost acknowledgement",
                messages = listOf(AgentThreadMessageDto(role = "user", text = "Preserve this exact text")),
                createdAtMillis = 123L,
            )
            assertTrue(AgentPendingOperationStore(root, moshi, cipher).save(scope, operation))
            // A newly-instantiated store models a process death/restart; no memory cache is used.
            val restarted = AgentPendingOperationStore(root, moshi, cipher)
            assertEquals(operation, restarted.readAll(scope).operations.single())
            assertTrue(restarted.readAll(AgentPendingScope("https://other.example", scope.accountIdentity)).operations.isEmpty())
            assertTrue(restarted.readAll(AgentPendingScope(scope.apiBase, "other-account")).operations.isEmpty())
            assertFalse(restarted.save(scope, operation))
            assertTrue(restarted.markRecoveredAsCopy(scope, operation.operationId, "thread-copy-123"))
            assertTrue(restarted.readAll(scope).operations.isEmpty())
            assertTrue(root.walkTopDown().any { it.name == "op_${operation.operationId}.enc" })
            assertTrue(root.walkTopDown().any { it.name == "resolved_${operation.operationId}.enc" })
            val confirmed = operation.copy(operationId = "operation-654321", threadId = "thread-654321")
            assertTrue(restarted.save(scope, confirmed))
            assertTrue(restarted.markConfirmed(scope, confirmed.operationId, "etag:opaque/1"))
            assertTrue(root.walkTopDown().any { it.name == "op_${confirmed.operationId}.enc" })
            assertTrue(restarted.readAll(scope).operations.isEmpty())
            assertTrue(root.walkTopDown().filter { it.isFile }.all { !it.readText().contains("Preserve this exact text") })
        } finally { root.deleteRecursively() }
    }

    @Test fun pr269CapabilityShapeParsesButMissingReceiptsRemainUnsupported() {
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val status = moshi.adapter(AssistStatusDto::class.java).fromJson(
            """{"configured":true,"agent_history":{"storage":"supabase-preview","version_type":"string","require_expected_version":true,"retention_days":30,"image_api":"experimental","physical_cleanup":"asynchronous"}}""",
        )
        assertEquals("supabase-preview", status?.agentHistory?.storage)
        assertEquals("string", status?.agentHistory?.versionType)
        assertEquals(true, status?.agentHistory?.requireExpectedVersion)
        assertEquals(null, status?.agentHistory?.operationReceipts)
        assertTrue(status?.agentHistory?.supportsSupabaseHistory ?: false)
        assertFalse(status?.agentHistory?.supportsOperationReceipts ?: true)
        val receiptPreview = moshi.adapter(AssistStatusDto::class.java).fromJson(
            """{"agent_history":{"storage":"supabase-preview","version_type":"string","require_expected_version":true,"operation_receipts":"preview-v1"}}""",
        )
        assertTrue(receiptPreview?.agentHistory?.supportsOperationReceipts ?: false)
        val productionNoReceipt = moshi.adapter(AssistStatusDto::class.java).fromJson(
            """{"agent_history":{"storage":"supabase","version_type":"string","require_expected_version":true,"image_api":"unavailable"}}""",
        )
        assertTrue(productionNoReceipt?.agentHistory?.supportsSupabaseHistory ?: false)
        assertTrue(productionNoReceipt?.agentHistory?.supportsWorkerHistory ?: false)
        assertFalse(productionNoReceipt?.agentHistory?.supportsOperationReceipts ?: true)
    }

    @Test fun historyCapabilityRequiresExplicitSupportedCompleteOptIn() {
        assertFalse(AgentHistoryCapabilitiesDto().supportsSupabaseHistory)
        val workerR2 = AgentHistoryCapabilitiesDto(storage = "r2", versionType = "string", requireExpectedVersion = false)
        assertFalse(workerR2.supportsSupabaseHistory)
        assertTrue(workerR2.supportsWorkerHistory)
        assertFalse(AgentHistoryCapabilitiesDto(storage = "r2", versionType = "number", requireExpectedVersion = false).supportsWorkerHistory)
        assertFalse(AgentHistoryCapabilitiesDto(storage = "r2", versionType = "string", requireExpectedVersion = true).supportsWorkerHistory)
        assertFalse(AgentHistoryCapabilitiesDto(storage = "future-store", versionType = "string", requireExpectedVersion = false).supportsWorkerHistory)
        assertFalse(AgentHistoryCapabilitiesDto(storage = "supabase", versionType = "number", requireExpectedVersion = true).supportsWorkerHistory)
        assertTrue(AgentHistoryCapabilitiesDto(storage = "supabase", versionType = "string", requireExpectedVersion = true).supportsWorkerHistory)
        assertTrue(AgentHistoryCapabilitiesDto(storage = "supabase", versionType = "string", requireExpectedVersion = true).supportsSupabaseHistory)
        assertFalse(AgentHistoryCapabilitiesDto(storage = "supabase", versionType = "string", requireExpectedVersion = true).supportsOperationReceipts)
        assertTrue(AgentHistoryCapabilitiesDto(storage = "supabase-preview", versionType = "string", requireExpectedVersion = true, operationReceipts = "preview-v1").supportsOperationReceipts)
    }
}
