package ma.etherealmber.atlascommerce.data.repo

import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.coroutines.cancellation.CancellationException
import ma.etherealmber.atlascommerce.core.RoleTarget
import ma.etherealmber.atlascommerce.core.AppLanguage
import ma.etherealmber.atlascommerce.core.Roles
import ma.etherealmber.atlascommerce.core.format.AtlasFormat
import ma.etherealmber.atlascommerce.core.net.ApiErrorPayload
import ma.etherealmber.atlascommerce.core.net.ApiProvider
import ma.etherealmber.atlascommerce.core.net.ApiResult
import ma.etherealmber.atlascommerce.core.net.ApiRunner
import ma.etherealmber.atlascommerce.data.OfflineCache
import ma.etherealmber.atlascommerce.data.model.AgentPolicyDto
import ma.etherealmber.atlascommerce.data.model.AgentThreadDetailDto
import ma.etherealmber.atlascommerce.data.model.AgentThreadMessageDto
import ma.etherealmber.atlascommerce.data.model.AgentThreadMetaDto
import ma.etherealmber.atlascommerce.data.model.AgentThreadSummaryDto
import ma.etherealmber.atlascommerce.data.model.AgentThreadWriteAckDto
import ma.etherealmber.atlascommerce.data.model.ExplicitNullableString
import ma.etherealmber.atlascommerce.data.model.AlertItemDto
import ma.etherealmber.atlascommerce.data.model.AssistApproveDto
import ma.etherealmber.atlascommerce.data.model.AssistApproveRequest
import ma.etherealmber.atlascommerce.data.model.AssistChatRequest
import ma.etherealmber.atlascommerce.data.model.AssistChatResponseDto
import ma.etherealmber.atlascommerce.data.model.AssistNextActionsDto
import ma.etherealmber.atlascommerce.data.model.AssistStatusDto
import ma.etherealmber.atlascommerce.data.model.AssistToolTraceDto
import ma.etherealmber.atlascommerce.data.model.ClientDto
import ma.etherealmber.atlascommerce.data.model.CloseProductRequestBody
import ma.etherealmber.atlascommerce.data.model.CompanySettingsDto
import ma.etherealmber.atlascommerce.data.model.CompleteMobileActionRequest
import ma.etherealmber.atlascommerce.data.model.CreateMobileActionRequest
import ma.etherealmber.atlascommerce.data.model.CreateFinanceEntryRequest
import ma.etherealmber.atlascommerce.data.model.FinanceEntryDto
import ma.etherealmber.atlascommerce.data.model.FinancePeriodDto
import ma.etherealmber.atlascommerce.data.model.CreateProductRequest
import ma.etherealmber.atlascommerce.data.model.CreatedInvoiceDto
import ma.etherealmber.atlascommerce.data.model.DashboardDto
import ma.etherealmber.atlascommerce.data.model.DailyMetricsDto
import ma.etherealmber.atlascommerce.data.model.EmployeeDto
import ma.etherealmber.atlascommerce.data.model.EmployeeUpdateRequest
import ma.etherealmber.atlascommerce.data.model.EmployeeResignRequest
import ma.etherealmber.atlascommerce.data.model.EmployeePayrollActionRequest
import ma.etherealmber.atlascommerce.data.model.ExpenseDeleteRequest
import ma.etherealmber.atlascommerce.data.model.FinanceMonthlyDto
import ma.etherealmber.atlascommerce.data.model.FinanceStatementDto
import ma.etherealmber.atlascommerce.data.model.InvoiceDto
import ma.etherealmber.atlascommerce.data.model.InventoryLocationDto
import ma.etherealmber.atlascommerce.data.model.InventoryPlacementDto
import ma.etherealmber.atlascommerce.data.model.PayrollPageDto
import ma.etherealmber.atlascommerce.data.model.MobileActionDto
import ma.etherealmber.atlascommerce.data.model.MobileActionMetaDto
import ma.etherealmber.atlascommerce.data.model.MobileActionStatsDto
import ma.etherealmber.atlascommerce.data.model.MobileWorkStatusDto
import ma.etherealmber.atlascommerce.data.model.ProductCreationRequestDto
import ma.etherealmber.atlascommerce.data.model.ProductDto
import ma.etherealmber.atlascommerce.data.model.ProductRequestBody
import ma.etherealmber.atlascommerce.data.model.ProductDeleteRequest
import ma.etherealmber.atlascommerce.data.model.ProductImageDto
import ma.etherealmber.atlascommerce.data.model.ProductImageUploadRequest
import ma.etherealmber.atlascommerce.data.model.ProductMovementDto
import ma.etherealmber.atlascommerce.data.model.ProductUnitDto
import ma.etherealmber.atlascommerce.data.model.toUpdateProductRequest
import ma.etherealmber.atlascommerce.data.model.PutAgentThreadRequest
import ma.etherealmber.atlascommerce.data.model.QuickSaleRequest
import ma.etherealmber.atlascommerce.data.model.RejectMobileActionRequest
import ma.etherealmber.atlascommerce.data.model.StockAdjustRequest
import ma.etherealmber.atlascommerce.data.model.StockAdjustmentRequestBody
import ma.etherealmber.atlascommerce.data.model.StockAdjustmentRequestDto
import ma.etherealmber.atlascommerce.data.model.SubmitProductRequestBody
import javax.inject.Inject
import javax.inject.Singleton

internal fun agentUnavailableMessage(code: String, workerMessage: String?): String {
    val detail = workerMessage?.trim()?.takeIf(String::isNotBlank)
    val lead = when (code) {
        "no_key" -> "Atlas Agent n’est pas configuré sur le Worker."
        "AGENT_STORAGE_UNAVAILABLE" -> "L’historique Atlas Agent est temporairement indisponible."
        else -> "Le service Atlas Agent est temporairement indisponible (503)."
    }
    return listOfNotNull(lead, detail).joinToString(" ")
}

/** Outcome of submitting a product: Admins create immediately; all other roles notify Admin immediately. */
sealed interface ProductSubmissionOutcome {
    data class CreatedDirectly(val product: ProductDto) : ProductSubmissionOutcome
    data class SentToAdmin(val summary: String) : ProductSubmissionOutcome
}

@Singleton
class CommerceRepository @Inject constructor(
    private val apiProvider: ApiProvider,
    private val runner: ApiRunner,
    private val offlineCache: OfflineCache,
    private val moshi: Moshi,
) {

    private data class TimedValue<T>(val savedAt: Long, val value: T)
    private val dashboardCache = java.util.concurrent.ConcurrentHashMap<String, TimedValue<DashboardDto>>()
    private val dailyMetricsCache = java.util.concurrent.ConcurrentHashMap<String, TimedValue<DailyMetricsDto>>()
    private val financeMonthlyCache = java.util.concurrent.ConcurrentHashMap<String, TimedValue<FinanceMonthlyDto>>()
    private val homeCacheTtlMillis = 60_000L

    suspend fun dashboard(cacheKey: String? = null, forceRefresh: Boolean = false): ApiResult<DashboardDto> {
        val key = cacheKey?.let { "dashboard:$it" }
        if (!forceRefresh && key != null) dashboardCache[key]?.takeIf { System.currentTimeMillis() - it.savedAt < homeCacheTtlMillis }?.let {
            return ApiResult.Success(it.value)
        }
        val result = runner.envelope { apiProvider.api().dashboard() }
        if (result is ApiResult.Success && key != null) dashboardCache[key] = TimedValue(System.currentTimeMillis(), result.data)
        return result
    }

    suspend fun dailyMetrics(cacheKey: String? = null, forceRefresh: Boolean = false): ApiResult<DailyMetricsDto> {
        val key = cacheKey?.let { "daily-metrics:$it" }
        if (!forceRefresh && key != null) dailyMetricsCache[key]?.takeIf { System.currentTimeMillis() - it.savedAt < homeCacheTtlMillis }?.let {
            return ApiResult.Success(it.value)
        }
        val result = runner.envelope { apiProvider.api().dailyMetrics() }
        if (result is ApiResult.Success && key != null) dailyMetricsCache[key] = TimedValue(System.currentTimeMillis(), result.data)
        return result
    }

    suspend fun financeMonthly(
        period: String? = null,
        cacheKey: String? = null,
        forceRefresh: Boolean = false,
    ): ApiResult<FinanceMonthlyDto> {
        val key = cacheKey?.let { "finance:$it:${period ?: "current"}" }
        if (!forceRefresh && key != null) financeMonthlyCache[key]?.takeIf { System.currentTimeMillis() - it.savedAt < homeCacheTtlMillis }?.let {
            return ApiResult.Success(it.value)
        }
        val result = runner.envelope { apiProvider.api().financeMonthly(period) }
        if (result is ApiResult.Success && key != null) financeMonthlyCache[key] = TimedValue(System.currentTimeMillis(), result.data)
        return result
    }

    /** Fetches only the authenticated user's work page. This endpoint is not cached offline. */
    suspend fun mobileWorkStatus(
        inAppCursor: String? = null,
        githubCursor: String? = null,
    ): ApiResult<MobileWorkStatusDto> = try {
        val response = apiProvider.api().mobileWorkStatus(inAppCursor, githubCursor)
        if (response.success) ApiResult.Success(response)
        else ApiResult.Failure("WORK_STATUS_UNAVAILABLE", "Work status is temporarily unavailable.")
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Throwable) {
        ApiResult.Failure("WORK_STATUS_UNAVAILABLE", "Work status is temporarily unavailable. Please try again.")
    }

    suspend fun settings(): ApiResult<CompanySettingsDto> =
        runner.envelope { apiProvider.api().settings() }

    suspend fun productUnits(): ApiResult<List<ProductUnitDto>> =
        runner.envelope { apiProvider.api().productUnits() }

    suspend fun inventoryLocations(): ApiResult<List<InventoryLocationDto>> =
        runner.envelope { apiProvider.api().inventoryLocations() }

    suspend fun inventoryPlacements(productId: Long): ApiResult<InventoryPlacementDto> =
        runner.envelope { apiProvider.api().inventoryPlacements(productId) }

    suspend fun clients(): ApiResult<List<ClientDto>> =
        runner.envelope { apiProvider.api().clients() }

    suspend fun invoices(kind: String = "all", clientId: Long? = null): ApiResult<List<InvoiceDto>> =
        runner.envelope { apiProvider.api().invoices(kind, clientId) }

    suspend fun financePeriod(period: String): ApiResult<FinancePeriodDto> =
        runner.envelope { apiProvider.api().financePeriod(period) }

    suspend fun createFinanceEntry(request: CreateFinanceEntryRequest): ApiResult<FinanceEntryDto> =
        runner.envelope { apiProvider.api().createFinanceEntry(request) }

    suspend fun deleteFinanceEntry(id: Long, password: String): ApiResult<String> {
        val result = runner.statusRaw {
            apiProvider.api().deleteFinanceEntry(id, ExpenseDeleteRequest(confirmPassword = password))
        }
        return when (result) {
            is ApiResult.Success -> ApiResult.Success(result.data.message ?: "Écriture supprimée.")
            is ApiResult.Failure -> result
        }
    }

    suspend fun financeStatement(
        period: String,
        page: Int = 1,
        pageSize: Int = 50,
    ): ApiResult<FinanceStatementDto> =
        runner.envelope { apiProvider.api().financeStatement(period, page, pageSize) }

    suspend fun employeePayroll(
        period: String,
        page: Int = 1,
        pageSize: Int = 50,
        dueBefore: String? = null,
    ): ApiResult<PayrollPageDto> = runner.envelope {
        apiProvider.api().employeePayroll(
            period = period,
            page = page,
            pageSize = pageSize,
            dueBefore = dueBefore,
        )
    }

    suspend fun employees(status: String = "active"): ApiResult<List<EmployeeDto>> =
        runner.envelope { apiProvider.api().employees(status) }

    suspend fun employee(id: Long): ApiResult<EmployeeDto> =
        runner.envelope { apiProvider.api().employee(id) }

    suspend fun updateEmployee(id: Long, body: EmployeeUpdateRequest): ApiResult<EmployeeDto> =
        runner.envelope { apiProvider.api().updateEmployee(id, body) }

    suspend fun markEmployeeFormer(id: Long, reason: String = "Départ"): ApiResult<EmployeeDto> =
        runner.envelope { apiProvider.api().markEmployeeFormer(id, EmployeeResignRequest(reason = reason)) }

    suspend fun payEmployee(
        id: Long,
        idempotencyKey: String,
        note: String = "",
    ): ApiResult<EmployeeDto> = runner.envelope {
        apiProvider.api().payEmployee(
            id = id,
            idempotencyKey = idempotencyKey,
            body = EmployeePayrollActionRequest(note = note.trim()),
        )
    }

    suspend fun advanceEmployee(
        id: Long,
        idempotencyKey: String,
        note: String = "",
    ): ApiResult<EmployeeDto> = runner.envelope {
        apiProvider.api().advanceEmployee(
            id = id,
            idempotencyKey = idempotencyKey,
            body = EmployeePayrollActionRequest(note = note.trim()),
        )
    }

    suspend fun deleteEmployee(id: Long): ApiResult<Unit> {
        val result = runner.statusRaw { apiProvider.api().deleteEmployee(id) }
        return when (result) {
            is ApiResult.Success -> ApiResult.Success(Unit)
            is ApiResult.Failure -> result
        }
    }

    /** Streams an authenticated PDF response into app-private cache (never a public URL). */
    suspend fun downloadFinanceReport(period: String, destination: File): ApiResult<File> {
        if (!period.matches(Regex("\\d{4}-(0[1-9]|1[0-2])"))) {
            return ApiResult.Failure("BAD_PERIOD", "Période invalide — format attendu AAAA-MM.")
        }
        return try {
            val response = apiProvider.api().financeMonthlyPdf(period)
            if (!response.isSuccessful) {
                val rawError = response.errorBody()?.string()
                val payload = rawError?.let {
                    runCatching { moshi.adapter(ApiErrorPayload::class.java).fromJson(it) }.getOrNull()
                }
                val code = payload?.code ?: "HTTP_${response.code()}"
                val message = if (code == "FIN_FORBIDDEN") {
                    "Réservé aux administrateurs (owner/admin)."
                } else {
                    payload?.error ?: payload?.message ?: "Téléchargement du rapport refusé (${response.code()})."
                }
                ApiResult.Failure(code, message, response.code())
            } else {
                val body = response.body()
                val contentType = body?.contentType()?.let { "${it.type}/${it.subtype}" }
                if (body == null || !contentType.equals("application/pdf", ignoreCase = true)) {
                    body?.close()
                    ApiResult.Failure("INVALID_PDF", "Le serveur n'a pas renvoyé un rapport PDF valide.")
                } else {
                    withContext(Dispatchers.IO) {
                        destination.parentFile?.mkdirs()
                        try {
                            body.byteStream().buffered().use { input ->
                                input.mark(5)
                                val header = ByteArray(5)
                                val headerLength = input.read(header)
                                input.reset()
                                if (headerLength != 5 || !header.contentEquals("%PDF-".toByteArray(Charsets.US_ASCII))) {
                                    destination.delete()
                                    ApiResult.Failure("INVALID_PDF", "Le fichier reçu n'est pas un PDF valide.")
                                } else {
                                    destination.outputStream().buffered().use { output -> input.copyTo(output) }
                                    if (destination.length() < 8L) {
                                        destination.delete()
                                        ApiResult.Failure("INVALID_PDF", "Le rapport PDF reçu est vide ou incomplet.")
                                    } else {
                                        ApiResult.Success(destination)
                                    }
                                }
                            }
                        } catch (t: Throwable) {
                            destination.delete()
                            throw t
                        }
                    }
                }
            }
        } catch (c: CancellationException) {
            throw c
        } catch (e: IOException) {
            ApiResult.Failure(ApiRunner.CODE_NETWORK, "Téléchargement du rapport interrompu. Vérifiez votre connexion et réessayez.")
        } catch (t: Throwable) {
            ApiResult.Failure(ApiRunner.CODE_UNKNOWN, t.message?.takeIf { it.isNotBlank() } ?: "Impossible de télécharger le rapport PDF.")
        }
    }

    suspend fun products(query: String? = null, limit: Int = 300): ApiResult<List<ProductDto>> {
        val result = runner.envelope {
            apiProvider.api().products(query?.takeIf { it.isNotBlank() }, limit)
        }
        if (result is ApiResult.Success && query.isNullOrBlank()) {
            offlineCache.saveProducts(result.data)
        }
        return result
    }

    suspend fun createProduct(request: CreateProductRequest): ApiResult<ProductDto> =
        runner.envelope { apiProvider.api().createProduct(request) }

    suspend fun updateProduct(productId: Long, request: CreateProductRequest): ApiResult<ProductDto> =
        runner.envelope { apiProvider.api().updateProduct(productId, request.toUpdateProductRequest()) }

    suspend fun deleteProduct(productId: Long, password: String): ApiResult<String> {
        val result = runner.statusRaw { apiProvider.api().deleteProduct(productId, ProductDeleteRequest(confirmPassword = password)) }
        return when (result) {
            is ApiResult.Success -> ApiResult.Success(result.data.message ?: "Produit supprimé ou archivé.")
            is ApiResult.Failure -> result
        }
    }

    suspend fun productMovements(
        productId: Long,
        limit: Int = 50,
        offset: Int = 0,
    ): ApiResult<List<ProductMovementDto>> = runner.envelope {
        apiProvider.api().productMovements(productId, limit = limit, offset = offset, full = 1)
    }

    suspend fun addPrimaryProductImage(
        productId: Long,
        dataUrl: String,
        altText: String,
    ): ApiResult<ProductImageDto> = runner.envelope {
        apiProvider.api().addProductImage(
            productId,
            ProductImageUploadRequest(dataUrl = dataUrl, isPrimary = true, altText = altText),
        )
    }

    /**
     * Authorized users create products directly. Other roles submit only the minimal
     * session-attributed `new_product` action; the server derives requester identity.
     */
    suspend fun submitProductForRole(
        request: CreateProductRequest,
        role: String?,
    ): ApiResult<ProductSubmissionOutcome> {
        if (Roles.canCreateProductDirectly(role)) {
            return when (val created = createProduct(request)) {
                is ApiResult.Success -> ApiResult.Success(ProductSubmissionOutcome.CreatedDirectly(created.data))
                is ApiResult.Failure -> created
            }
        }

        val actionRes = createMobileAction(
            CreateMobileActionRequest(
                type = "new_product",
                title = "Nouveau produit à créer : ${request.name}",
                meta = MobileActionMetaDto(
                    targetRole = RoleTarget.ADMIN.key,
                    needsApproval = true,
                    category = "product_creation_request",
                    createProductBody = ProductRequestBody(
                        name = request.name,
                        sku = request.sku,
                        unit = request.unit,
                        secondaryUnit = request.secondaryUnit,
                        secondaryUnitFactor = request.secondaryUnitFactor,
                        stockQuantity = request.stockQuantity,
                        imageDataUrl = request.imageUrl,
                    ),
                ),
            ),
        )
        return when (actionRes) {
            is ApiResult.Success -> ApiResult.Success(
                ProductSubmissionOutcome.SentToAdmin(
                    "Demande envoyée immédiatement à l'Administrateur pour « ${request.name} ».",
                ),
            )
            is ApiResult.Failure -> actionRes
        }
    }

    /** Sends a real cross-device notification targeted to a specific role group. */
    suspend fun sendRoleNotification(
        senderUsername: String,
        senderRole: String?,
        target: RoleTarget,
        title: String,
        message: String,
        urgent: Boolean = false,
        barcode: String? = null,
    ): ApiResult<Unit> {
        // Worker RBAC permits 'scan', 'stock_check', and 'new_product' for every authenticated role;
        // 'invoice' is restricted to sales roles, so we always pick a role-safe channel type.
        val wireType = when (target) {
            RoleTarget.ADMIN -> "new_product"
            RoleTarget.STOCK -> "stock_check"
            RoleTarget.SECRETARY, RoleTarget.ALL -> "scan"
        }
        val cleanTitle = if (urgent && !title.startsWith("[URGENT]", ignoreCase = true)) {
            "[URGENT] ${title.trim()}"
        } else {
            title.trim()
        }
        val senderLabel = Roles.label(senderRole)
        val fullDetail = buildString {
            append("De $senderUsername ($senderLabel) → ${target.label}")
            if (message.isNotBlank()) {
                append("\n")
                append(message.trim())
            }
        }
        return createMobileAction(
            CreateMobileActionRequest(
                type = wireType,
                title = cleanTitle,
                detail = fullDetail,
                barcode = barcode?.takeIf { it.isNotBlank() },
                createdBy = senderUsername.ifBlank { "mobile" },
                meta = MobileActionMetaDto(
                    targetRole = target.key,
                    senderRole = Roles.normalize(senderRole),
                    priority = if (urgent) "urgent" else "normal",
                    category = "role_notification",
                ),
            ),
        )
    }

    /** Parses structured `MobileActionMetaDto` stored in `meta_json`, if present. */
    fun parseActionMeta(action: MobileActionDto): MobileActionMetaDto? {
        val raw = action.metaJson?.takeIf { it.isNotBlank() } ?: return null
        return runCatching {
            moshi.adapter(MobileActionMetaDto::class.java).fromJson(raw)
        }.getOrNull()
    }

    /**
     * Admin 1-tap approval on a staff product request inside `MobileActionDto`:
     * creates the real product if `createProductBody` is present, then marks the action completed.
     */
    suspend fun approveActionAsAdmin(
        action: MobileActionDto,
        adminUsername: String,
        productRequest: CreateProductRequest? = null,
        existingProductId: Long? = null,
        onProductCreated: (ProductDto) -> Unit = {},
    ): ApiResult<ProductDto?> {
        val meta = parseActionMeta(action)
        val pendingProduct = meta?.createProductBody
        var createdProduct: ProductDto? = null
        if (pendingProduct != null && action.productId == null && existingProductId == null) {
            val authorizedProduct = productRequest ?: return ApiResult.Failure(
                "PRODUCT_PRICE_REQUIRED",
                "Enter a price and VAT mode before creating this requested product.",
            )
            when (val prodRes = createProduct(authorizedProduct)) {
                is ApiResult.Success -> {
                    createdProduct = prodRes.data
                    onProductCreated(prodRes.data)
                }
                is ApiResult.Failure -> return prodRes
            }
        }
        return when (
            val completeRes = completeMobileAction(
                id = action.id,
                applyStock = true,
                completedBy = adminUsername,
                productId = createdProduct?.id ?: existingProductId ?: action.productId,
            )
        ) {
            is ApiResult.Success -> ApiResult.Success(createdProduct)
            is ApiResult.Failure -> completeRes
        }
    }

    suspend fun productRequests(status: String = "open"): ApiResult<List<ProductCreationRequestDto>> =
        runner.envelope { apiProvider.api().productRequests(status) }

    suspend fun submitProductRequest(body: SubmitProductRequestBody): ApiResult<ProductCreationRequestDto> =
        runner.envelope { apiProvider.api().createProductRequest(body) }

    suspend fun closeProductRequest(
        id: Long,
        status: String = "done",
        productId: Long? = null,
    ): ApiResult<Unit> {
        val res = runner.status {
            apiProvider.api().closeProductRequest(
                id = id,
                body = CloseProductRequestBody(status = status, productId = productId),
            )
        }
        return when (res) {
            is ApiResult.Failure -> res
            is ApiResult.Success -> ApiResult.Success(Unit)
        }
    }

    /** Exact barcode/SKU lookup used by the scanner. */
    suspend fun scan(code: String): ApiResult<ProductDto> =
        runner.envelope { apiProvider.api().scanBarcode(code) }

    /** Manual stock movement: `type` = "in" | "out" | "adjustment". */
    suspend fun adjustStock(
        productId: Long,
        quantity: Double,
        type: String,
        reason: String?,
    ): ApiResult<ProductDto> = runner.envelope {
        apiProvider.api().adjustStock(
            productId,
            StockAdjustRequest(quantity = quantity, type = type, reason = reason?.takeIf { it.isNotBlank() }),
        )
    }

    suspend fun submitStockAdjustmentRequest(
        productId: Long,
        quantity: Double,
        direction: String,
        reason: String?,
        idempotencyKey: String,
    ): ApiResult<StockAdjustmentRequestDto> = runner.envelope {
        apiProvider.api().submitStockAdjustmentRequest(
            StockAdjustmentRequestBody(
                productId = productId,
                direction = direction,
                quantity = quantity,
                reason = reason?.takeIf { it.isNotBlank() },
                idempotencyKey = idempotencyKey,
            ),
        )
    }

    suspend fun stockAdjustmentRequests(status: String? = null): ApiResult<List<StockAdjustmentRequestDto>> =
        runner.envelope { apiProvider.api().stockAdjustmentRequests(status) }

    suspend fun approveStockAdjustmentRequest(id: Long): ApiResult<StockAdjustmentRequestDto> =
        runner.envelope { apiProvider.api().approveStockAdjustmentRequest(id) }

    suspend fun rejectStockAdjustmentRequest(id: Long): ApiResult<StockAdjustmentRequestDto> =
        runner.envelope { apiProvider.api().rejectStockAdjustmentRequest(id) }

    suspend fun alerts(): ApiResult<List<AlertItemDto>> =
        runner.envelope { apiProvider.api().alerts() }

    suspend fun mobileActions(status: String = "all"): ApiResult<List<MobileActionDto>> =
        runner.envelope { apiProvider.api().mobileActions(status = status) }

    /** Fetch one action without list compaction so product-request photos survive approval. */
    suspend fun mobileAction(id: Long): ApiResult<MobileActionDto> =
        runner.envelope { apiProvider.api().mobileAction(id) }

    suspend fun mobileActionStats(): ApiResult<MobileActionStatsDto> =
        runner.envelope { apiProvider.api().mobileActionStats() }

    suspend fun createMobileAction(body: CreateMobileActionRequest): ApiResult<Unit> {
        val res = runner.status { apiProvider.api().createMobileAction(body) }
        return when (res) {
            is ApiResult.Failure -> res
            is ApiResult.Success -> ApiResult.Success(Unit)
        }
    }

    suspend fun completeMobileAction(
        id: Long,
        applyStock: Boolean = true,
        completedBy: String? = null,
        productId: Long? = null,
    ): ApiResult<Unit> {
        val res = runner.status {
            apiProvider.api().completeMobileAction(
                id,
                CompleteMobileActionRequest(
                    applyStock = applyStock,
                    completedBy = completedBy?.takeIf { it.isNotBlank() },
                    productId = productId,
                ),
            )
        }
        return when (res) {
            is ApiResult.Failure -> res
            is ApiResult.Success -> ApiResult.Success(Unit)
        }
    }

    suspend fun rejectMobileAction(id: Long, reason: String): ApiResult<Unit> {
        val res = runner.status {
            apiProvider.api().rejectMobileAction(id, RejectMobileActionRequest(reason))
        }
        return when (res) {
            is ApiResult.Failure -> res
            is ApiResult.Success -> ApiResult.Success(Unit)
        }
    }

    suspend fun agentPolicy(): ApiResult<AgentPolicyDto> =
        runner.envelope { apiProvider.api().agentPolicy() }

    suspend fun listAgentThreads(): ApiResult<List<AgentThreadSummaryDto>> =
        runner.envelope { apiProvider.api().listAgentThreads() }

    suspend fun getAgentThread(id: String): ApiResult<AgentThreadDetailDto> =
        when (val result = runner.envelopeRaw { apiProvider.api().getAgentThread(id) }) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> {
                val envelope = result.data
                val detail = envelope.data
                if (detail == null) {
                    ApiResult.Failure("THREAD_DETAIL_EMPTY", "The server returned no conversation detail.")
                } else {
                    ApiResult.Success(
                        detail.copy(
                            meta = AgentThreadMetaDto(
                                version = detail.meta?.version ?: envelope.meta?.version,
                                operationId = detail.meta?.operationId ?: envelope.meta?.operationId,
                                currentVersion = detail.meta?.currentVersion ?: envelope.meta?.currentVersion,
                                empty = detail.meta?.empty ?: envelope.meta?.empty,
                                storage = detail.meta?.storage ?: envelope.meta?.storage,
                            ),
                        ),
                    )
                }
            }
        }

    suspend fun putAgentThread(
        id: String,
        title: String,
        messages: List<AgentThreadMessageDto>,
        expectedVersion: String?,
        operationId: String? = null,
    ): ApiResult<AgentThreadWriteAckDto> = runner.envelope {
        apiProvider.api().putAgentThread(
            id = id,
            body = PutAgentThreadRequest(
                title = title.trim().ifBlank { "Discussion" }.take(48),
                messages = messages,
                expectedVersion = ExplicitNullableString(expectedVersion),
                operationId = operationId,
            ),
        )
    }

    suspend fun getAgentWriteReceipt(id: String, operationId: String): ApiResult<AgentThreadWriteAckDto> =
        runner.envelope { apiProvider.api().getAgentWriteReceipt(id, operationId) }

    suspend fun deleteAgentThread(id: String): ApiResult<Unit> {
        val res = runner.status { apiProvider.api().deleteAgentThread(id) }
        return when (res) {
            is ApiResult.Failure -> res
            is ApiResult.Success -> ApiResult.Success(Unit)
        }
    }

    suspend fun assistStatus(): ApiResult<AssistStatusDto> =
        runner.envelope { apiProvider.api().assistStatus() }

    suspend fun assistNextActions(): ApiResult<AssistNextActionsDto> =
        runner.envelope { apiProvider.api().assistNextActions() }

    /**
     * Sends a prompt to `/api/assist/chat` grounded on real-time live D1 metrics,
     * products, stock levels, invoices, and pending actions so the LLM NEVER
     * hallucinates random figures when asked about the business on mobile.
     */
    suspend fun assistChat(
        message: String,
        role: String? = Roles.USER,
        username: String? = null,
        threadId: String = "live",
        images: List<String> = emptyList(),
        documents: List<String> = emptyList(),
        responseLanguage: AppLanguage = AppLanguage.FRENCH,
    ): ApiResult<AssistChatResponseDto> {
        val cleanQuestion = message.trim()
        val outboundPrompt = buildAssistOutboundPrompt(cleanQuestion, role, username, responseLanguage)

        return runner.envelope {
            apiProvider.api().assistChat(
                responseLanguage.tag,
                AssistChatRequest(
                    message = outboundPrompt,
                    userMessage = cleanQuestion,
                    timezone = ZoneId.systemDefault().id,
                    threadId = threadId,
                    responseLanguage = responseLanguage.tag,
                    images = images.take(4),
                    documents = documents.take(2),
                ),
            )
        }
    }

    /** Streams the same authorized chat pipeline; images keep their buffered vision path in the caller. */
    suspend fun assistChatStream(
        message: String,
        role: String? = Roles.USER,
        username: String? = null,
        threadId: String = "live",
        images: List<String> = emptyList(),
        documents: List<String> = emptyList(),
        responseLanguage: AppLanguage = AppLanguage.FRENCH,
        onToken: (String) -> Unit,
        onTool: (AssistToolTraceDto) -> Unit = {},
    ): ApiResult<AssistChatResponseDto> {
        val cleanQuestion = message.trim()
        if (cleanQuestion.isBlank()) return ApiResult.Failure("EMPTY_MESSAGE", "Message vide.")
        val request = AssistChatRequest(
            message = buildAssistOutboundPrompt(cleanQuestion, role, username, responseLanguage),
            userMessage = cleanQuestion,
            timezone = ZoneId.systemDefault().id,
            threadId = threadId,
            responseLanguage = responseLanguage.tag,
            images = images.take(4),
            documents = documents.take(2),
        )
        return withContext(Dispatchers.IO) {
            try {
                val response = apiProvider.api().assistChatStream(responseLanguage.tag, request)
                if (!response.isSuccessful) {
                    val raw = response.errorBody()?.use { it.string() }.orEmpty()
                    val payload = runCatching { moshi.adapter(ApiErrorPayload::class.java).fromJson(raw) }.getOrNull()
                    val code = safeAssistStreamCode(payload?.code, "HTTP_${response.code()}")
                    return@withContext ApiResult.Failure(
                        code = code,
                        message = assistStreamFailureMessage(responseLanguage, code, response.code()),
                        httpStatus = response.code(),
                    )
                }
                val body = response.body() ?: return@withContext ApiResult.Failure(
                    "EMPTY_STREAM",
                    assistStreamFailureMessage(responseLanguage, "EMPTY_STREAM"),
                )
                var completed: AssistChatResponseDto? = null
                var streamFailure: ApiResult.Failure? = null
                val frameParser = AssistSseFrameParser { frame ->
                    when (frame.event) {
                        "token" -> {
                            val token = runCatching { JSONObject(frame.data).optString("t") }.getOrDefault("")
                            if (token.isNotEmpty()) onToken(token)
                        }
                        "tool" -> {
                            val tool = runCatching {
                                moshi.adapter(AssistToolTraceDto::class.java).fromJson(frame.data)
                            }.getOrNull()
                            tool?.let(onTool)
                        }
                        "done" -> {
                            when (val done = parseAssistDoneFrame(frame.data, moshi, responseLanguage)) {
                                is ApiResult.Success -> completed = done.data
                                is ApiResult.Failure -> streamFailure = done
                            }
                        }
                        "error" -> {
                            val json = runCatching { JSONObject(frame.data) }.getOrNull()
                            val code = safeAssistStreamCode(json?.optString("code"))
                            streamFailure = ApiResult.Failure(
                                code = code,
                                message = assistStreamFailureMessage(responseLanguage, code),
                            )
                        }
                        else -> Unit // Unknown event names are forward-compatible and ignored.
                    }
                }
                body.byteStream().bufferedReader(Charsets.UTF_8).use { reader ->
                    while (true) {
                        val line = reader.readLine() ?: break
                        frameParser.accept(line)
                    }
                    frameParser.finish()
                }
                finishAssistSse(completed, streamFailure, responseLanguage)
            } catch (c: CancellationException) {
                throw c
            } catch (_: IOException) {
                ApiResult.Failure(
                    ApiRunner.CODE_NETWORK,
                    assistStreamFailureMessage(responseLanguage, ApiRunner.CODE_NETWORK),
                )
            } catch (_: Throwable) {
                ApiResult.Failure(
                    "STREAM_ERROR",
                    assistStreamFailureMessage(responseLanguage, "STREAM_ERROR"),
                )
            }
        }
    }

    private suspend fun buildAssistOutboundPrompt(
        cleanQuestion: String,
        role: String?,
        username: String?,
        responseLanguage: AppLanguage,
    ): String {
        val isGreeting = Regex(
            "^(bonjour|bonsoir|salut|hello|hi|hey|coucou|salam|مرحبا|مرحباً|السلام عليكم|شكرا|شكراً|bonne\\s*(journée|soirée)|merci)[\\s!.?]*$",
            RegexOption.IGNORE_CASE,
        ).matches(cleanQuestion)
        val contextNeeds = agentContextNeeds(cleanQuestion)
        val snapshot = if (isGreeting || contextNeeds.isEmpty) "" else {
            try {
                buildLiveBusinessSnapshot(cleanQuestion, role, username, contextNeeds)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                ""
            }
        }
        return composeAgentPrompt(
            question = cleanQuestion,
            snapshot = snapshot,
            language = responseLanguage,
            localTimeContext = localizedAgentClockContext(ZonedDateTime.now(), responseLanguage),
        )
    }

    private suspend fun buildLiveBusinessSnapshot(
        userQuestion: String,
        role: String?,
        username: String?,
        needs: AgentContextNeeds,
    ): String = coroutineScope {
        val isAdmin = Roles.isAdmin(role)
        val canViewClientsAndInvoices = Roles.canCreateDocuments(role)
        val dashDef = if (needs.dashboard || (needs.finance && isAdmin)) async { loadAgentContextSource { dashboard() } } else null
        val financeDef = if (needs.finance && isAdmin) async { loadAgentContextSource { financeMonthly() } } else null
        val prodsDef = if (needs.products) async { loadAgentContextSource { products(query = null, limit = 250) } } else null
        val clientsDef = if (needs.clients && canViewClientsAndInvoices) async { loadAgentContextSource { clients() } } else null
        val actsDef = if (needs.actions) async { loadAgentContextSource { mobileActions(status = "pending") } } else null
        val alertsDef = if (needs.alerts) async { loadAgentContextSource { alerts() } } else null

        val dashResult = dashDef?.await()
        val financeResult = financeDef?.await()
        val productResult = prodsDef?.await()
        val clientsResult = clientsDef?.await()
        val actionsResult = actsDef?.await()
        val alertsResult = alertsDef?.await()
        val dash = (dashResult as? ApiResult.Success)?.data
        val finance = (financeResult as? ApiResult.Success)?.data
        val liveProducts = (productResult as? ApiResult.Success)?.data
        val productCacheUsed = needs.products && productResult !is ApiResult.Success
        val prods = liveProducts ?: if (productCacheUsed) runCatching { cachedProducts() }.getOrDefault(emptyList()) else emptyList()
        val cliList = (clientsResult as? ApiResult.Success)?.data.orEmpty()
        val pendingActions = (actionsResult as? ApiResult.Success)?.data.orEmpty()
            .filter { Roles.isActionVisibleForUser(role, username, it) }
        val activeAlerts = Roles.filterAlertsForRole(
            role,
            (alertsResult as? ApiResult.Success)?.data.orEmpty(),
        )

        val cur = finance?.currency?.takeIf { it.isNotBlank() } ?: dash?.activeCurrency ?: "MAD"
        val sb = StringBuilder()
        sb.appendLine("[DONNÉES ATLAS SÉLECTIONNÉES POUR CETTE QUESTION]")
        val unavailableSources = buildList {
            if ((needs.dashboard || (needs.finance && isAdmin)) && dashResult !is ApiResult.Success) add("dashboard")
            if (needs.finance && isAdmin && financeResult !is ApiResult.Success) add("finance")
            if (needs.products && productResult !is ApiResult.Success && prods.isEmpty()) add("catalogue")
            if (needs.clients && canViewClientsAndInvoices && clientsResult !is ApiResult.Success) add("clients")
            if (needs.actions && actionsResult !is ApiResult.Success) add("actions")
            if (needs.alerts && alertsResult !is ApiResult.Success) add("alerts")
        }
        if (unavailableSources.isNotEmpty()) {
            sb.appendLine("Sources indisponibles ou trop lentes: ${unavailableSources.joinToString()}. Ne pas inventer leurs données.")
        }
        if (productCacheUsed && prods.isNotEmpty()) {
            sb.appendLine("Catalogue local en cache uniquement; ces données peuvent être obsolètes.")
        }
        val permittedKpis = buildList {
            if (dash != null) {
                add("Produits=${dash.productCount}")
                add("StockBas=${dash.lowStockCount}")
                if (canViewClientsAndInvoices && needs.clients && clientsResult is ApiResult.Success) add("Clients=${cliList.size}")
            }
            // Finance is an independent source: retain its values when the dashboard times out.
            if (isAdmin && finance != null) {
                add("SoldeClôture=${AtlasFormat.money(finance.closingBalance, finance.currency)}")
                add("VentesEncaissées=${AtlasFormat.money(finance.salesReceived, finance.currency)}")
                add("Dépenses=${AtlasFormat.money(finance.expenses, finance.currency)}")
                add("ÀRecevoir=${AtlasFormat.money(finance.receivables.totalOutstanding, finance.currency)}")
                add("ÀPayerFournisseurs=${AtlasFormat.money(finance.payables.totalOutstanding, finance.currency)}")
                add("PaieÀVerser=${AtlasFormat.money(finance.payroll.totalDue, finance.currency)}")
            }
        }
        if (permittedKpis.isNotEmpty()) {
            sb.appendLine("KPIs : ${permittedKpis.joinToString()}")
        }
        if (dash != null) {
            if (isAdmin && finance != null && dash.monthlySeries.isNotEmpty()) {
                sb.appendLine(
                    "Mensuel : " + dash.monthlySeries.takeLast(3).joinToString(" | ") { m ->
                        "${m.label.ifBlank { m.key }}: ventes=${AtlasFormat.money(m.sales, cur)}, dépenses=${AtlasFormat.money(m.expenses, cur)}, profit=${AtlasFormat.money(m.profit, cur)}"
                    },
                )
            }
            if (canViewClientsAndInvoices && dash.unpaidInvoiceList.isNotEmpty()) {
                sb.appendLine(
                    "FacturesImpayées : " + dash.unpaidInvoiceList.take(5).joinToString(" | ") { inv ->
                        "${inv.number ?: "#${inv.id}"} (${inv.clientName ?: "Client"}: reste=${AtlasFormat.money(inv.remaining, cur)})"
                    },
                )
            }
            if (canViewClientsAndInvoices && dash.recentInvoices.isNotEmpty()) {
                sb.appendLine(
                    "FacturesRécentes : " + dash.recentInvoices.take(5).joinToString(" | ") { inv ->
                        "${inv.number ?: "#${inv.id}"} (${inv.clientName ?: "Client"}: ${AtlasFormat.money(inv.total, cur)}, ${inv.status ?: "-"})"
                    },
                )
            }
        }
        if (dash == null && canViewClientsAndInvoices && needs.clients && clientsResult is ApiResult.Success) {
            sb.appendLine("KPIs : Clients=${cliList.size}")
        }
        val tokens = userQuestion.lowercase()
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 3 }
        if (canViewClientsAndInvoices && cliList.isNotEmpty() && tokens.isNotEmpty()) {
            val matchedClients = cliList.filter { c ->
                val hay = "${c.name} ${c.phone.orEmpty()} ${c.ice.orEmpty()}".lowercase()
                tokens.any { hay.contains(it) }
            }.take(5)
            if (matchedClients.isNotEmpty()) {
                sb.appendLine(
                    "ClientsCorrespondants : " + matchedClients.joinToString(" | ") { c ->
                        "${c.name} (tél:${c.phone ?: "-"}, soldeDû:${AtlasFormat.money(c.balanceDue, cur)})"
                    },
                )
            }
        }
        if (prods.isNotEmpty()) {
            val matched = if (tokens.isNotEmpty()) {
                prods.filter { p ->
                    val hay = "${p.name} ${p.sku.orEmpty()} ${p.barcode.orEmpty()} ${p.category.orEmpty()}".lowercase()
                    tokens.any { tok -> hay.contains(tok) }
                }.take(8)
            } else {
                emptyList()
            }
            if (matched.isNotEmpty()) {
                sb.appendLine(
                    "ProduitsCorrespondants : " + matched.joinToString(" | ") { p ->
                        "${p.name} [SKU:${p.sku ?: "-"}, Qté:${AtlasFormat.quantity(p.stock)}${if (canViewClientsAndInvoices) ", Prix:${AtlasFormat.money(p.price, cur)}" else ""}]"
                    },
                )
            }
            val lowOrOut = prods.filter { it.isOutOfStock || it.isLowStock }.sortedBy { it.stock }.take(7)
            if (lowOrOut.isNotEmpty()) {
                sb.appendLine(
                    "RupturesEtStockBas : " + lowOrOut.joinToString(" | ") { p ->
                        "${p.name} (Qté:${AtlasFormat.quantity(p.stock)} / seuil:${AtlasFormat.quantity(p.lowStockThreshold)}${if (canViewClientsAndInvoices) ", ${AtlasFormat.money(p.price, cur)}" else ""})"
                    },
                )
            } else {
                sb.appendLine("CatalogueAperçu (${prods.size} réf.) : " + prods.take(5).joinToString(" | ") { p ->
                    "${p.name} (Qté:${AtlasFormat.quantity(p.stock)}${if (canViewClientsAndInvoices) ", ${AtlasFormat.money(p.price, cur)}" else ""})"
                })
            }
        }
        if (pendingActions.isNotEmpty()) {
            sb.appendLine(
                "DemandesEnAttente (${pendingActions.size}) : " + pendingActions.take(5).joinToString(" | ") { a ->
                    "#${a.id} ${a.title} (${a.type}, par ${a.createdBy ?: "-"})"
                },
            )
        }
        if (activeAlerts.isNotEmpty()) {
            sb.appendLine(
                "Alertes : " + activeAlerts.take(4).joinToString(" | ") { al -> al.label },
            )
        }
        sb.toString().take(1850)
    }

    private suspend fun <T> loadAgentContextSource(
        request: suspend () -> ApiResult<T>,
    ): ApiResult<T>? = try {
        kotlinx.coroutines.withTimeoutOrNull(4_000L) { request() }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    suspend fun assistApprove(proposalId: String): ApiResult<AssistApproveDto> =
        runner.envelope { apiProvider.api().assistApprove(AssistApproveRequest(proposalId)) }

    suspend fun createQuickSale(
        request: QuickSaleRequest,
        idempotencyKey: String,
    ): ApiResult<CreatedInvoiceDto> =
        runner.envelope { apiProvider.api().createInvoice(idempotencyKey, request) }

    suspend fun cachedProducts(): List<ProductDto> = offlineCache.readProducts()
}
