package ma.etherealmber.atlascommerce.data.repo

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ma.etherealmber.atlascommerce.core.security.AtRestCipher
import ma.etherealmber.atlascommerce.core.security.CryptoStore
import ma.etherealmber.atlascommerce.data.model.AgentPendingOperationDto
import com.squareup.moshi.Moshi
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/** Explicit server/account namespace for locally encrypted unresolved Agent writes. */
data class AgentPendingScope(
    val apiBase: String,
    val accountIdentity: String,
)

data class AgentPendingReadResult(
    val operations: List<AgentPendingOperationDto>,
    val unreadableCount: Int,
)

@Singleton
class AgentPendingOperationStore internal constructor(
    private val directory: File,
    moshi: Moshi,
    private val cipher: AtRestCipher,
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        moshi: Moshi,
        cryptoStore: CryptoStore,
    ) : this(File(context.filesDir, "atlas-agent-pending-v1"), moshi, cryptoStore)

    private val adapter = moshi.adapter(AgentPendingOperationDto::class.java)

    suspend fun save(scope: AgentPendingScope, operation: AgentPendingOperationDto): Boolean = withContext(Dispatchers.IO) {
        if (operation.apiBase != scope.apiBase || operation.accountIdentity != scope.accountIdentity || !validId(operation.operationId)) {
            return@withContext false
        }
        val folder = scopeDirectory(scope)
        if (!folder.exists() && !folder.mkdirs()) return@withContext false
        val destination = File(folder, "op_${operation.operationId}.enc")
        if (destination.exists()) return@withContext false
        val temporary = File(folder, ".${operation.operationId}.${System.nanoTime()}.tmp")
        try {
            val encrypted = cipher.encryptAtRest(adapter.toJson(operation))
            FileOutputStream(temporary).use { out ->
                out.write(encrypted.toByteArray(StandardCharsets.UTF_8))
                out.fd.sync()
            }
            if (!temporary.renameTo(destination)) {
                temporary.delete()
                false
            } else true
        } catch (_: Exception) {
            temporary.delete()
            false
        }
    }

    suspend fun readAll(scope: AgentPendingScope): AgentPendingReadResult = withContext(Dispatchers.IO) {
        val folder = scopeDirectory(scope)
        val files = folder.listFiles()?.toList().orEmpty()
        val resolvedIds = files.asSequence()
            .mapNotNull { RESOLVED_REGEX.matchEntire(it.name)?.groupValues?.get(1) }
            .toSet()
        val operations = mutableListOf<AgentPendingOperationDto>()
        var unreadable = 0
        files.filter { it.isFile && it.name.startsWith("op_") && it.name.endsWith(".enc") }.forEach { file ->
            val id = file.name.removePrefix("op_").removeSuffix(".enc")
            if (id in resolvedIds) return@forEach
            val parsed = try {
                val plain = cipher.decryptAtRest(file.readText(StandardCharsets.UTF_8))
                plain?.let(adapter::fromJson)
            } catch (_: Exception) {
                null
            }
            if (parsed == null || parsed.operationId != id || parsed.apiBase != scope.apiBase || parsed.accountIdentity != scope.accountIdentity) {
                unreadable += 1
            } else {
                operations += parsed
            }
        }
        AgentPendingReadResult(operations.sortedBy { it.createdAtMillis }, unreadable)
    }

    /** Archive an exact server receipt without deleting the encrypted pending payload. */
    suspend fun markConfirmed(scope: AgentPendingScope, operationId: String, receiptVersion: String): Boolean =
        writeResolutionMarker(scope, operationId, "confirmed:$receiptVersion")

    /** Keep the original encrypted pending payload, but mark its explicit user-approved copy recovery. */
    suspend fun markRecoveredAsCopy(scope: AgentPendingScope, operationId: String, copyId: String): Boolean =
        writeResolutionMarker(scope, operationId, "copy:$copyId")

    private suspend fun writeResolutionMarker(scope: AgentPendingScope, operationId: String, resolution: String): Boolean = withContext(Dispatchers.IO) {
        if (!validId(operationId) || resolution.isBlank()) return@withContext false
        val folder = scopeDirectory(scope)
        if (!folder.exists() && !folder.mkdirs()) return@withContext false
        val marker = File(folder, "resolved_$operationId.enc")
        if (marker.exists()) return@withContext true
        val temporary = File(folder, ".resolved_$operationId.${System.nanoTime()}.tmp")
        try {
            val encrypted = cipher.encryptAtRest("$operationId\n$resolution")
            FileOutputStream(temporary).use { out ->
                out.write(encrypted.toByteArray(StandardCharsets.UTF_8))
                out.fd.sync()
            }
            if (!temporary.renameTo(marker)) {
                temporary.delete()
                marker.exists()
            } else true
        } catch (_: Exception) {
            temporary.delete()
            false
        }
    }

    private fun scopeDirectory(scope: AgentPendingScope): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("${scope.apiBase.trim().lowercase()}|${scope.accountIdentity.trim().lowercase()}".toByteArray(StandardCharsets.UTF_8))
            .take(16)
            .joinToString("") { "%02x".format(it) }
        return File(directory, digest)
    }

    private fun validId(value: String): Boolean = value.matches(Regex("[A-Za-z0-9_-]{8,100}"))

    private companion object {
        val RESOLVED_REGEX = Regex("resolved_([A-Za-z0-9_-]{8,100})\\.enc")
    }
}
