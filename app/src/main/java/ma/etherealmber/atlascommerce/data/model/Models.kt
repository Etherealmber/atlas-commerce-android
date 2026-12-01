package ma.etherealmber.atlascommerce.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import ma.etherealmber.atlascommerce.core.net.ApiStatus
import kotlin.math.ceil

// ---------------------------------------------------------------------------
// Authenticated mobile preference sync (strictly allowlisted settings only)
// ---------------------------------------------------------------------------

@JsonClass(generateAdapter = true)
data class MobilePreferencesDto(
    @Json(name = "schema_version") val schemaVersion: Int,
    val settings: Map<String, Any?>,
    val revision: Long,
    @Json(name = "updated_at") val updatedAt: String?,
    @Json(name = "server_time") val serverTime: String,
    @Json(name = "sync_frequency") val syncFrequency: String,
    @Json(name = "last_synced_at") val lastSyncedAt: String?,
    @Json(name = "next_sync_at") val nextSyncAt: String?,
)

@JsonClass(generateAdapter = true)
data class MobilePreferencesPutRequest(
    @Json(name = "schema_version") val schemaVersion: Int = 1,
    val revision: Long,
    @Json(name = "sync_type") val syncType: String,
    val settings: Map<String, Any?>,
    @Json(name = "sync_frequency") val syncFrequency: String? = null,
)

/** Reject malformed/incomplete payloads before any remote values reach local settings. */
fun MobilePreferencesDto.hasValidContractPayload(): Boolean =
    schemaVersion == 1 && revision >= 0 &&
        runCatching { java.time.Instant.parse(serverTime) }.isSuccess &&
        listOfNotNull(updatedAt, lastSyncedAt, nextSyncAt).all { value ->
            runCatching { java.time.Instant.parse(value) }.isSuccess
        } && syncFrequency in setOf("daily", "weekly", "monthly", "yearly") &&
        isValidMobilePreferenceSettings(settings)

fun MobilePreferencesDto.isSuccessfulWriteAfter(previousRevision: Long): Boolean =
    hasValidContractPayload() && previousRevision >= 0 && revision > previousRevision

fun isValidMobilePreferenceSettings(settings: Map<String, Any?>): Boolean {
    val required = setOf(
        "theme", "language", "density", "animations", "navigation_default", "scan_behavior",
        "sale_confirmation", "product_view", "update_notifications", "update_channel", "onboarding_completed",
    )
    if (settings.keys != required) return false
    fun stringIn(key: String, values: Set<String>) = (settings[key] as? String) in values
    fun bool(key: String) = settings[key] is Boolean
    return stringIn("theme", setOf("system", "light", "dark")) &&
        stringIn("language", setOf("system", "en", "fr", "ar")) &&
        stringIn("density", setOf("comfortable", "compact")) && bool("animations") &&
        stringIn("navigation_default", setOf("dashboard", "products", "scan", "sales")) &&
        stringIn("scan_behavior", setOf("preview", "auto")) && bool("sale_confirmation") &&
        stringIn("product_view", setOf("list", "grid")) && bool("update_notifications") &&
        stringIn("update_channel", setOf("stable", "beta")) && bool("onboarding_completed")
}

// ---------------------------------------------------------------------------
// Health / server discovery / self-update
// ---------------------------------------------------------------------------

@JsonClass(generateAdapter = true)
data class ActionAckDto(
    override val success: Boolean = false,
    override val error: String? = null,
    override val code: String? = null,
    @Json(name = "resume_prepared") val resumePrepared: Boolean = false,
) : ApiStatus

@JsonClass(generateAdapter = true)
data class HealthDto(
    val ok: Boolean = false,
    val d1: Boolean = false,
    val kv: Boolean = false,
    val r2: Boolean = false,
    val cdn: String? = null,
    val environment: String? = null,
    val time: String? = null,
)

@JsonClass(generateAdapter = true)
data class AndroidUpdateDto(
    override val success: Boolean = false,
    val ok: Boolean = false,
    val updateAvailable: Boolean = false,
    val versionCode: Int = 0,
    val versionName: String? = null,
    val apkUrl: String? = null,
    @Json(name = "apk_url") val apkUrlSnake: String? = null,
    val cdn1Url: String? = null,
    @Json(name = "cdn1_url") val cdn1UrlSnake: String? = null,
    val githubUrl: String? = null,
    @Json(name = "github_url") val githubUrlSnake: String? = null,
    val sha256: String? = null,
    val mandatory: Boolean = false,
    val minimumSupportedVersionCode: Int = 0,
    @Json(name = "minimum_supported_version_code") val minimumSupportedVersionCodeSnake: Int = 0,
    val minimumVersionCode: Int = 0,
    @Json(name = "minimum_version_code") val minimumVersionCodeSnake: Int = 0,
    val notes: String? = null,
    val publishedAt: String? = null,
    val message: String? = null,
    override val error: String? = null,
    override val code: String? = null,
) : ApiStatus {
    val resolvedMinimumSupportedVersionCode: Int
        get() = maxOf(
            minimumSupportedVersionCode,
            minimumSupportedVersionCodeSnake,
            minimumVersionCode,
            minimumVersionCodeSnake,
        )

    val resolvedPrimaryUrl: String?
        get() = apkUrl?.takeIf { it.isNotBlank() }
            ?: apkUrlSnake?.takeIf { it.isNotBlank() }
            ?: cdn1Url?.takeIf { it.isNotBlank() }
            ?: cdn1UrlSnake?.takeIf { it.isNotBlank() }
            ?: githubUrl?.takeIf { it.isNotBlank() }
            ?: githubUrlSnake?.takeIf { it.isNotBlank() }

    val resolvedCdn1Url: String?
        get() = cdn1Url?.takeIf { it.isNotBlank() }
            ?: cdn1UrlSnake?.takeIf { it.isNotBlank() }

    val resolvedGithubUrl: String?
        get() = githubUrl?.takeIf { it.isNotBlank() }
            ?: githubUrlSnake?.takeIf { it.isNotBlank() }
}

@JsonClass(generateAdapter = true)
data class GitHubReleaseDto(
    @Json(name = "tag_name") val tagName: String = "",
    val name: String? = null,
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    @Json(name = "published_at") val publishedAt: String? = null,
    @Json(name = "html_url") val htmlUrl: String? = null,
    val author: GitHubReleaseAuthorDto? = null,
    @Json(name = "target_commitish") val targetCommitish: String? = null,
)

@JsonClass(generateAdapter = true)
data class GitHubReleaseAuthorDto(val login: String? = null, @Json(name = "html_url") val htmlUrl: String? = null)

// ---------------------------------------------------------------------------
// Authentication, demo sessions, profile & QR / connected devices
// ---------------------------------------------------------------------------

@JsonClass(generateAdapter = true)
data class DemoConfigDto(
    val enabled: Boolean = false,
    val highlight: Boolean = false,
    val username: String = "test",
    val password: String = "test",
    val minutes: Int = 20,
    @Json(name = "window_hours") val windowHours: Int = 24,
    val message: String? = null,
    @Json(name = "real_password_configured") val realPasswordConfigured: Boolean? = null,
)

@JsonClass(generateAdapter = true)
data class DemoInfoDto(
    val active: Boolean = false,
    val state: String = "active",
    val minutes: Int = 20,
    @Json(name = "window_hours") val windowHours: Int = 24,
    @Json(name = "started_at") val startedAt: Long = 0L,
    @Json(name = "expires_at") val expiresAt: Long = 0L,
)

@JsonClass(generateAdapter = true)
data class UserReportRequest(
    val kind: String = "bug",
    val message: String,
    val contact: String? = null,
    val page: String? = null,
    val version: String? = null,
    val platform: String = "android",
)

@JsonClass(generateAdapter = true)
data class UserReportReceiptDto(
    val reference: String? = null,
    @Json(name = "issue_url") val issueUrl: String? = null,
    @Json(name = "already_reported") val alreadyReported: Boolean? = null,
    @Json(name = "issue_status") val issueStatus: String? = null,
)

@JsonClass(generateAdapter = true)
data class SnakePersonalBestDto(
    val personalBest: Int = 0,
)

@JsonClass(generateAdapter = true)
data class LoginRequest(
    val username: String,
    val password: String,
    val fingerprint: String,
    val client: String = "android",
)

@JsonClass(generateAdapter = true)
data class OtpRequest(
    val username: String,
    val password: String,
    val otp: String,
    val fingerprint: String,
    val client: String = "android",
)

@JsonClass(generateAdapter = true)
data class VerifyLinkRequest(
    val username: String,
    val otp: String,
    val sig: String,
    val exp: Long,
    val fingerprint: String,
    val client: String = "android",
)

@JsonClass(generateAdapter = true)
data class LoginResponse(
    override val success: Boolean = false,
    @Json(name = "needs_otp") val needsOtp: Boolean = false,
    val token: String? = null,
    val username: String? = null,
    val role: String? = null,
    val displayName: String? = null,
    val authMethod: String? = null,
    val message: String? = null,
    @Json(name = "demo") val demo: DemoInfoDto? = null,
    override val error: String? = null,
    override val code: String? = null,
) : ApiStatus

@JsonClass(generateAdapter = true)
data class MeDto(
    val ok: Boolean = false,
    /** Optional session rotation for compatible Workers; current Worker versions omit this field. */
    val token: String? = null,
    val username: String? = null,
    val role: String? = null,
    @Json(name = "is_owner") val isOwner: Boolean = false,
    @Json(name = "display_name") val displayName: String? = null,
    val email: String? = null,
    val phone: String? = null,
    @Json(name = "avatar_url") val avatarUrl: String? = null,
    @Json(name = "job_title") val jobTitle: String? = null,
    @Json(name = "working_hours") val workingHours: String? = null,
    val timezone: String? = null,
    @Json(name = "profile_updated_at") val profileUpdatedAt: String? = null,
    @Json(name = "reputationScore") val reputationScore: Int? = null,
    /** Set only by the startup validator after the legacy role-refresh endpoint succeeds. */
    @Json(ignore = true) val startupRoleRefreshValidated: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class ProfileUpdateRequest(
    @Json(name = "display_name") val displayName: String? = null,
    val email: String? = null,
    val phone: String? = null,
    @Json(name = "avatar_url") val avatarUrl: String? = null,
    @Json(name = "job_title") val jobTitle: String? = null,
    @Json(name = "working_hours") val workingHours: String? = null,
    val timezone: String? = null,
)

@JsonClass(generateAdapter = true)
data class TrustedDeviceDto(
    val fingerprint: String = "",
    val full: String = "",
    @Json(name = "last_ip") val lastIp: String? = null,
    @Json(name = "last_seen") val lastSeen: String? = null,
    @Json(name = "user_agent") val userAgent: String? = null,
    val current: Boolean = false,
) {
    /** Worker truncates `fingerprint` to 12 chars + `…` and stores full SHA-256 in `full`. */
    val revokeId: String get() = full.ifBlank { fingerprint }

    val friendlyLabel: String
        get() {
            val ua = userAgent.orEmpty()
            val atlasAndroid = Regex("Atlas-Android/([^ ]+) \\(Android ([^;]+); (.+)\\)", RegexOption.IGNORE_CASE).find(ua)
            val atlasDesktop = Regex("Atlas-Desktop/([^ ]+) \\(([^)]+)\\)", RegexOption.IGNORE_CASE).find(ua)
            return when {
                atlasAndroid != null -> {
                    val model = atlasAndroid.groupValues[3].trim()
                    val deviceName = if (model.contains("Subsystem for Android", ignoreCase = true)) {
                        "Windows Subsystem for Android"
                    } else {
                        model.ifBlank { "Android device" }
                    }
                    "Atlas Android · $deviceName"
                }
                atlasDesktop != null -> "Atlas Desktop ${atlasDesktop.groupValues[1]} · ${atlasDesktop.groupValues[2]}"
                ua.contains("okhttp", ignoreCase = true) -> "Atlas Android · Mobile"
                ua.contains("Android", ignoreCase = true) -> "Appareil Android"
                ua.contains("iPhone", ignoreCase = true) || ua.contains("iPad", ignoreCase = true) -> "iPhone / iPad"
                ua.contains("Windows", ignoreCase = true) && ua.contains("Edg", ignoreCase = true) -> "PC Windows · Edge"
                ua.contains("Windows", ignoreCase = true) && ua.contains("Chrome", ignoreCase = true) -> "PC Windows · Chrome"
                ua.contains("Windows", ignoreCase = true) && ua.contains("Firefox", ignoreCase = true) -> "PC Windows · Firefox"
                ua.contains("Windows", ignoreCase = true) -> "Ordinateur Windows"
                ua.contains("Macintosh", ignoreCase = true) || ua.contains("Mac OS", ignoreCase = true) -> "Mac · Navigateur"
                ua.contains("Linux", ignoreCase = true) -> "Poste Linux"
                ua.isNotBlank() -> ua.take(36)
                else -> "Session Atlas"
            }
        }
}

@JsonClass(generateAdapter = true)
data class RevokeDeviceRequest(
    val fingerprint: String,
)

@JsonClass(generateAdapter = true)
data class DesktopPhonePrepareRequest(
    val origin: String,
    @Json(name = "request_id") val requestId: String,
)

@JsonClass(generateAdapter = true)
data class DesktopPhonePrepareDto(
    @Json(name = "request_id") val requestId: String = "",
    val origin: String = "",
    val username: String = "",
    @Json(name = "device_label") val deviceLabel: String = "",
    @Json(name = "pairing_code") val pairingCode: String = "",
    @Json(name = "consent_nonce") val consentNonce: String = "",
    @Json(name = "expires_at") val expiresAt: String = "",
    @Json(name = "consent_expires_at") val consentExpiresAt: String = "",
)

@JsonClass(generateAdapter = true)
data class DesktopPhoneDecisionRequest(
    val origin: String,
    @Json(name = "request_id") val requestId: String,
    @Json(name = "consent_nonce") val consentNonce: String,
    val decision: String,
    @Json(name = "compare_confirmed") val compareConfirmed: Boolean,
)

@JsonClass(generateAdapter = true)
data class DesktopPhoneDecisionDto(val status: String = "")

@JsonClass(generateAdapter = true)
data class QrClaimRequest(
    val fingerprint: String,
    @Json(name = "user_agent") val userAgent: String,
    val confirm: Boolean? = null,
)

@JsonClass(generateAdapter = true)
data class QrSessionStatusDto(
    val status: String = "",
    val username: String? = null,
    @Json(name = "display_name") val displayName: String? = null,
    @Json(name = "avatar_url") val avatarUrl: String? = null,
    val role: String? = null,
    @Json(name = "expires_at") val expiresAt: String? = null,
    val message: String? = null,
    @Json(name = "needs_confirm") val needsConfirm: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class QrCompleteRequest(
    val fingerprint: String,
)

@JsonClass(generateAdapter = true)
data class QrCompleteDto(
    val token: String? = null,
    val username: String? = null,
    val role: String? = null,
    @Json(name = "display_name") val displayName: String? = null,
    @Json(name = "avatar_url") val avatarUrl: String? = null,
    @Json(name = "trusted_device") val trustedDevice: Boolean? = null,
)

// ---------------------------------------------------------------------------
// Company / settings
// ---------------------------------------------------------------------------

@JsonClass(generateAdapter = true)
data class CompanySettingsDto(
    @Json(name = "company_name") val companyName: String? = null,
    val currency: String? = null,
    @Json(name = "company_phone") val phone: String? = null,
    @Json(name = "company_email") val email: String? = null,
    @Json(name = "company_address") val address: String? = null,
    @Json(name = "company_ice") val ice: String? = null,
    @Json(name = "logo_url") val logoUrl: String? = null,
    @Json(name = "tax_rate") val taxRate: Double? = null,
)

// ---------------------------------------------------------------------------
// Daily dashboard analytics
// ---------------------------------------------------------------------------

@JsonClass(generateAdapter = true)
data class DailyMetricsDto(
    val days: Int = 0,
    val dates: List<String> = emptyList(),
    val series: Map<String, List<Double?>> = emptyMap(),
    val kinds: Map<String, String> = emptyMap(),
)

// ---------------------------------------------------------------------------
// Dashboard
// ---------------------------------------------------------------------------

@JsonClass(generateAdapter = true)
data class UnpaidDto(
    val count: Int = 0,
    val total: Double = 0.0,
    val open: Double = 0.0,
    val overdue: Double = 0.0,
)

@JsonClass(generateAdapter = true)
data class MonthlyPointDto(
    val key: String = "",
    val label: String = "",
    val sales: Double = 0.0,
    val expenses: Double = 0.0,
    val profit: Double = 0.0,
)

@JsonClass(generateAdapter = true)
data class DashboardDto(
    val currency: String? = null,
    @Json(name = "currentBalance") val currentBalance: Double = 0.0,
    @Json(name = "startingBalance") val startingBalance: Double = 0.0,
    @Json(name = "stockValue") val stockValue: Double = 0.0,
    @Json(name = "productCount") val productCount: Int = 0,
    @Json(name = "lowStockCount") val lowStockCount: Int = 0,
    @Json(name = "salesReceived") val salesReceived: Double = 0.0,
    @Json(name = "expensesTotal") val expensesTotal: Double = 0.0,
    @Json(name = "refundsTotal") val refundsTotal: Double = 0.0,
    @Json(name = "purchasesPaid") val purchasesPaid: Double = 0.0,
    @Json(name = "unpaidSales") val unpaidSales: UnpaidDto = UnpaidDto(),
    @Json(name = "unpaidPurchases") val unpaidPurchases: UnpaidDto = UnpaidDto(),
    @Json(name = "recentInvoices") val recentInvoices: List<InvoiceDto> = emptyList(),
    @Json(name = "unpaidInvoiceList") val unpaidInvoiceList: List<InvoiceDto> = emptyList(),
    @Json(name = "monthlySeries") val monthlySeries: List<MonthlyPointDto> = emptyList(),
) {
    val activeCurrency: String get() = currency?.takeIf { it.isNotBlank() } ?: "MAD"
}

// ---------------------------------------------------------------------------
// Admin finance, payables & employee payroll (server-authorized endpoints)
// ---------------------------------------------------------------------------

@JsonClass(generateAdapter = true)
data class EmployeeDto(
    val id: Long = 0,
    @Json(name = "emp_number") val employeeNumber: String = "",
    val name: String = "",
    @Json(name = "display_name") val displayName: String = "",
    @Json(name = "first_name") val firstName: String = "",
    @Json(name = "last_name") val lastName: String = "",
    val phone: String = "",
    val email: String = "",
    @Json(name = "role_title") val roleTitle: String = "",
    val department: String = "",
    val category: String = "",
    @Json(name = "employment_status") val employmentStatus: String = "",
    @Json(name = "joined_date") val joinedDate: String = "",
    @Json(name = "contract_type") val contractType: String = "",
    @Json(name = "weekly_hours") val weeklyHours: Double? = null,
    @Json(name = "date_of_birth") val dateOfBirth: String = "",
    val nationality: String = "",
    @Json(name = "national_id") val nationalId: String = "",
    @Json(name = "tax_id") val taxId: String = "",
    @Json(name = "social_insurance") val socialInsurance: String = "",
    @Json(name = "health_insurance") val healthInsurance: String = "",
    val rib: String = "",
    val active: Int = 1,
    @Json(name = "pay_amount") val payAmount: Double = 0.0,
    @Json(name = "pay_cycle_type") val payCycleType: String = "monthly",
    @Json(name = "pay_cycle_days") val payCycleDays: Int = 30,
    @Json(name = "cycle_days") val cycleDays: Int = 0,
    @Json(name = "next_due") val nextDue: String? = null,
    @Json(name = "last_paid_at") val lastPaidAt: String? = null,
    @Json(name = "daily_rate") val dailyRate: Double = 0.0,
    @Json(name = "pay_overdue") val payOverdue: Boolean = false,
    @Json(name = "suggested_pay") val suggestedPay: Double? = null,
    @Json(name = "gross_accrued") val grossAccrued: Double? = null,
    @Json(name = "can_advance") val canAdvance: Boolean = false,
    @Json(name = "max_advance") val maxAdvance: Double = 0.0,
    @Json(name = "advances_in_period") val advancesInPeriod: Double = 0.0,
    @Json(name = "advance_needs_proof") val advanceNeedsProof: Boolean = false,
    @Json(name = "advance_tier") val advanceTier: String? = null,
    val notes: String = "",
    val payments: List<EmployeePaymentDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class EmployeePaymentDto(
    val id: Long = 0,
    val amount: Double = 0.0,
    @Json(name = "paid_at") val paidAt: String = "",
    @Json(name = "period_label") val periodLabel: String = "",
    val note: String = "",
)

@JsonClass(generateAdapter = true)
data class EmployeeResignRequest(
    val reason: String = "Départ",
    @Json(name = "settle_pay") val settlePay: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class EmployeePayrollActionRequest(
    val note: String = "",
    @Json(name = "payment_method") val paymentMethod: String = "cash",
)

@JsonClass(generateAdapter = true)
data class EmployeeUpdateRequest(
    @Json(name = "first_name") val firstName: String,
    @Json(name = "last_name") val lastName: String,
    val name: String,
    val phone: String,
    val email: String,
    @Json(name = "role_title") val roleTitle: String,
    val department: String,
    val category: String,
    @Json(name = "employment_status") val employmentStatus: String,
    @Json(name = "joined_date") val joinedDate: String,
    @Json(name = "pay_amount") val payAmount: Double,
    @Json(name = "pay_cycle_type") val payCycleType: String = "monthly",
    @Json(name = "pay_cycle_days") val payCycleDays: Int = 30,
)

@JsonClass(generateAdapter = true)
data class FinanceMonthlyDto(
    val period: String = "",
    val timezone: String = "",
    val currency: String = "MAD",
    @Json(name = "opening_balance") val openingBalance: Double = 0.0,
    @Json(name = "closing_balance") val closingBalance: Double = 0.0,
    @Json(name = "sales_received") val salesReceived: Double = 0.0,
    val refunds: Double = 0.0,
    val expenses: Double = 0.0,
    @Json(name = "payroll_paid") val payrollPaid: Double = 0.0,
    @Json(name = "supplier_paid") val supplierPaid: Double = 0.0,
    val receivables: FinanceOutstandingBucketDto = FinanceOutstandingBucketDto(),
    val payables: FinanceOutstandingBucketDto = FinanceOutstandingBucketDto(),
    val payroll: FinancePayrollBucketDto = FinancePayrollBucketDto(),
    val reconciliation: FinanceReconciliationDto = FinanceReconciliationDto(),
)

@JsonClass(generateAdapter = true)
data class FinanceStatementDto(
    val period: String = "",
    val timezone: String = "",
    val currency: String = "MAD",
    @Json(name = "as_of") val asOf: String = "",
    val status: String = "open",
    @Json(name = "opening_balance") val openingBalance: Double = 0.0,
    @Json(name = "closing_balance") val closingBalance: Double = 0.0,
    val totals: FinanceStatementTotalsDto = FinanceStatementTotalsDto(),
    val reconciliation: FinanceStatementReconciliationDto = FinanceStatementReconciliationDto(),
    val page: Int = 1,
    @Json(name = "page_size") val pageSize: Int = 50,
    val total: Int = 0,
    @Json(name = "has_more") val hasMore: Boolean = false,
    val rows: List<FinanceStatementRowDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class FinancePeriodDto(
    val period: String = "",
    val timezone: String = "",
    val currency: String = "MAD",
    @Json(name = "as_of") val asOf: String = "",
    val status: String = "open",
    val inflows: FinancePeriodSplitDto = FinancePeriodSplitDto(),
    val outflows: FinancePeriodOutflowsDto = FinancePeriodOutflowsDto(),
    val owner: FinanceOwnerMovementsDto = FinanceOwnerMovementsDto(),
    @Json(name = "expense_categories") val expenseCategories: List<FinanceCategoryTotalDto> = emptyList(),
    @Json(name = "categories_truncated") val categoriesTruncated: Boolean = false,
    val statement: FinancePeriodStatementDto = FinancePeriodStatementDto(),
)

@JsonClass(generateAdapter = true)
data class FinancePeriodSplitDto(
    val total: Double = 0.0,
    val count: Int = 0,
    val cash: Double = 0.0,
    val bank: Double = 0.0,
    @Json(name = "not_recorded") val notRecorded: Double = 0.0,
    @Json(name = "by_method") val byMethod: Map<String, Double> = emptyMap(),
    @Json(name = "by_source") val bySource: Map<String, FinancePeriodSplitDto> = emptyMap(),
)

@JsonClass(generateAdapter = true)
data class FinancePeriodOutflowsDto(
    val total: Double = 0.0,
    val count: Int = 0,
    val cash: Double = 0.0,
    val bank: Double = 0.0,
    @Json(name = "not_recorded") val notRecorded: Double = 0.0,
    @Json(name = "refunds_total") val refundsTotal: Double = 0.0,
    @Json(name = "by_source") val bySource: Map<String, FinancePeriodSplitDto> = emptyMap(),
)

@JsonClass(generateAdapter = true)
data class FinanceOwnerMovementsDto(
    val contributions: FinancePeriodSplitDto = FinancePeriodSplitDto(),
    val withdrawals: FinancePeriodSplitDto = FinancePeriodSplitDto(),
    val net: Double = 0.0,
)

@JsonClass(generateAdapter = true)
data class FinanceCategoryTotalDto(
    val category: String = "",
    val total: Double = 0.0,
    val count: Int = 0,
)

@JsonClass(generateAdapter = true)
data class FinancePeriodStatementDto(
    @Json(name = "opening_balance") val openingBalance: Double = 0.0,
    val credits: Double = 0.0,
    val debits: Double = 0.0,
    @Json(name = "closing_balance") val closingBalance: Double = 0.0,
    val net: Double = 0.0,
    val balanced: Boolean = false,
    @Json(name = "consistent_with_breakdown") val consistentWithBreakdown: Boolean = false,
    val rule: String = "",
)

@JsonClass(generateAdapter = true)
data class FinanceStatementTotalsDto(
    val credits: Double = 0.0,
    val debits: Double = 0.0,
    val net: Double = 0.0,
)

@JsonClass(generateAdapter = true)
data class FinanceStatementReconciliationDto(
    val opening: Double = 0.0,
    val credits: Double = 0.0,
    val debits: Double = 0.0,
    val closing: Double = 0.0,
    val balanced: Boolean = false,
    val rule: String = "",
)

@JsonClass(generateAdapter = true)
data class FinanceStatementRowDto(
    val id: Long = 0,
    val source: String = "",
    val type: String = "",
    val label: String = "",
    val ref: String = "",
    val debit: Double = 0.0,
    val credit: Double = 0.0,
    val ts: String = "",
    @Json(name = "running_balance") val runningBalance: Double = 0.0,
)

@JsonClass(generateAdapter = true)
data class CreateFinanceEntryRequest(
    val category: String,
    val description: String,
    val amount: Double,
    @Json(name = "payment_method") val paymentMethod: String,
    @Json(name = "expense_date") val expenseDate: String,
    @Json(name = "vendor_name") val vendorName: String = "",
    val reference: String = "",
    val notes: String = "",
    @Json(name = "entry_type") val entryType: String,
)

@JsonClass(generateAdapter = true)
data class ExpenseDeleteRequest(
    @Json(name = "confirm_password") val confirmPassword: String,
    @Json(name = "cascade_linked") val cascadeLinked: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class FinanceEntryDto(
    val id: Long = 0,
    val category: String = "",
    val description: String = "",
    val amount: Double = 0.0,
    @Json(name = "payment_method") val paymentMethod: String = "cash",
    @Json(name = "expense_date") val expenseDate: String = "",
    @Json(name = "vendor_name") val vendorName: String? = null,
    val reference: String? = null,
    val notes: String? = null,
    @Json(name = "entry_type") val entryType: String = "expense",
)

@JsonClass(generateAdapter = true)
data class FinanceOutstandingBucketDto(
    @Json(name = "total_outstanding") val totalOutstanding: Double = 0.0,
    @Json(name = "total_overdue") val totalOverdue: Double = 0.0,
    val count: Int = 0,
    val truncated: Boolean = false,
    val documents: List<FinanceOutstandingDocumentDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class FinanceOutstandingDocumentDto(
    val id: Long = 0,
    val number: String = "",
    val party: String = "",
    val total: Double = 0.0,
    val paid: Double = 0.0,
    val remaining: Double = 0.0,
    @Json(name = "due_date") val dueDate: String? = null,
    val state: String = "unpaid",
)

@JsonClass(generateAdapter = true)
data class FinancePayrollBucketDto(
    @Json(name = "total_due") val totalDue: Double = 0.0,
    val employees: Int = 0,
)

@JsonClass(generateAdapter = true)
data class FinanceReconciliationDto(
    val source: String = "",
    @Json(name = "generated_at") val generatedAt: String = "",
    val rules: String = "",
    @Json(name = "as_of_date") val asOfDate: String? = null,
)

@JsonClass(generateAdapter = true)
data class PayrollPageDto(
    val period: String = "",
    @Json(name = "as_of") val asOf: String = "",
    val timezone: String = "",
    val currency: String = "MAD",
    val totals: PayrollTotalsDto = PayrollTotalsDto(),
    val page: Int = 1,
    @Json(name = "page_size") val pageSize: Int = 50,
    val total: Int = 0,
    @Json(name = "has_more") val hasMore: Boolean = false,
    val rows: List<PayrollRowDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class PayrollTotalsDto(
    @Json(name = "amount_due") val amountDue: Double = 0.0,
    @Json(name = "unpaid_count") val unpaidCount: Int = 0,
    val count: Int = 0,
)

@JsonClass(generateAdapter = true)
data class PayrollRowDto(
    @Json(name = "employee_id") val employeeId: Long = 0,
    @Json(name = "display_name") val displayName: String = "",
    @Json(name = "amount_due") val amountDue: Double = 0.0,
    @Json(name = "pay_period") val payPeriod: PayrollPeriodDto = PayrollPeriodDto(),
    @Json(name = "due_date") val dueDate: String? = null,
    val status: String = "unpaid",
    @Json(name = "last_payment") val lastPayment: PayrollLastPaymentDto? = null,
)

@JsonClass(generateAdapter = true)
data class PayrollPeriodDto(
    val from: String = "",
    val to: String = "",
)

@JsonClass(generateAdapter = true)
data class PayrollLastPaymentDto(
    val amount: Double = 0.0,
    @Json(name = "paid_at") val paidAt: String = "",
    @Json(name = "period_label") val periodLabel: String = "",
)

// ---------------------------------------------------------------------------
// Products, scan requests & needed items
// ---------------------------------------------------------------------------

@JsonClass(generateAdapter = true)
data class ProductDto(
    val id: Long = 0,
    val name: String = "",
    val sku: String? = null,
    val barcode: String? = null,
    val category: String? = null,
    val unit: String? = null,
    @Json(name = "secondary_unit") val secondaryUnit: String? = null,
    @Json(name = "secondary_unit_factor") val secondaryUnitFactor: Double? = null,
    val price: Double = 0.0,
    @Json(name = "stock_quantity") val stock: Double = 0.0,
    @Json(name = "low_stock_threshold") val lowStockThresholdRaw: Double? = null,
    @Json(name = "track_inventory") val trackInventoryRaw: Int? = 1,
    @Json(name = "is_active") val isActiveRaw: Int? = 1,
    @Json(name = "image_url") val imageUrl: String? = null,
    @Json(name = "variant_label") val variantLabel: String? = null,
    @Json(name = "display_name") val displayName: String? = null,
    @Json(name = "created_by") val createdBy: String? = null,
    @Json(name = "approved_by") val approvedBy: String? = null,
) {
    val lowStockThreshold: Double get() = lowStockThresholdRaw ?: 0.0

    val trackInventory: Boolean get() = (trackInventoryRaw ?: 1) != 0
    val isActive: Boolean get() = (isActiveRaw ?: 1) != 0

    val isLowStock: Boolean get() = trackInventory && stock <= lowStockThreshold
    val isOutOfStock: Boolean get() = trackInventory && stock <= 0.0

    /** Restock units required to climb back safely above threshold. */
    val neededQuantity: Double
        get() {
            if (!trackInventory || stock > lowStockThreshold) return 0.0
            val target = if (lowStockThreshold > 0.0) lowStockThreshold else 1.0
            return ceil((target - stock).coerceAtLeast(1.0))
        }

    val subtitle: String
        get() = listOfNotNull(
            sku?.takeIf { it.isNotBlank() },
            barcode?.takeIf { it.isNotBlank() },
            category?.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
}

@JsonClass(generateAdapter = true)
data class ProductMovementDto(
    val id: Long = 0,
    @Json(name = "product_id") val productId: Long = 0,
    val type: String = "",
    val quantity: Double = 0.0,
    @Json(name = "previous_quantity") val previousQuantity: Double = 0.0,
    @Json(name = "new_quantity") val newQuantity: Double = 0.0,
    val reason: String? = null,
    val reference: String? = null,
    @Json(name = "created_by") val createdBy: String? = null,
    @Json(name = "approved_by") val approvedBy: String? = null,
    @Json(name = "created_at") val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class ProductImageDto(
    val id: Long = 0,
    @Json(name = "product_id") val productId: Long = 0,
    val url: String = "",
    @Json(name = "is_primary") val isPrimary: Int = 0,
    @Json(name = "alt_text") val altText: String = "",
)

@JsonClass(generateAdapter = true)
data class ProductImageUploadRequest(
    @Json(name = "data_url") val dataUrl: String,
    @Json(name = "is_primary") val isPrimary: Boolean = true,
    @Json(name = "alt_text") val altText: String = "",
)

@JsonClass(generateAdapter = true)
data class ProductDeleteRequest(
    @Json(name = "confirm_password") val confirmPassword: String,
)

@JsonClass(generateAdapter = true)
data class CreateProductRequest(
    val name: String,
    val sku: String,
    val barcode: String? = null,
    val category: String? = null,
    val unit: String = "unité",
    @Json(name = "secondary_unit") val secondaryUnit: String? = null,
    @Json(name = "secondary_unit_factor") val secondaryUnitFactor: Double? = null,
    val price: Double = 0.0,
    @Json(name = "invoice_price_mode") val invoicePriceMode: String = "exclusive",
    @Json(name = "stock_quantity") val stockQuantity: Double = 0.0,
    @Json(name = "low_stock_threshold") val lowStockThreshold: Double = 5.0,
    val description: String? = null,
    @Json(name = "image_url") val imageUrl: String? = null,
)

/** PUT representation uses empty strings for both dual-unit fields when clearing them.
 * The Worker treats those explicit empty values as a request to store SQL NULLs. */
@JsonClass(generateAdapter = true)
data class UpdateProductRequest(
    val name: String,
    val sku: String,
    val barcode: String? = null,
    val category: String? = null,
    val unit: String = "unité",
    @Json(name = "secondary_unit") val secondaryUnit: String = "",
    @Json(name = "secondary_unit_factor") val secondaryUnitFactor: Any = "",
    val price: Double = 0.0,
    @Json(name = "invoice_price_mode") val invoicePriceMode: String = "exclusive",
    @Json(name = "stock_quantity") val stockQuantity: Double = 0.0,
    @Json(name = "low_stock_threshold") val lowStockThreshold: Double = 5.0,
    val description: String? = null,
    @Json(name = "image_url") val imageUrl: String? = null,
)

fun CreateProductRequest.toUpdateProductRequest(): UpdateProductRequest {
    val cleanSecondary = secondaryUnit?.trim()?.takeIf(String::isNotEmpty)
    return UpdateProductRequest(
        name = name,
        sku = sku,
        barcode = barcode,
        category = category,
        unit = unit,
        secondaryUnit = cleanSecondary.orEmpty(),
        secondaryUnitFactor = if (cleanSecondary == null) "" else secondaryUnitFactor ?: "",
        price = price,
        invoicePriceMode = invoicePriceMode,
        stockQuantity = stockQuantity,
        lowStockThreshold = lowStockThreshold,
        description = description,
        imageUrl = imageUrl,
    )
}

@JsonClass(generateAdapter = true)
data class ProductCreationRequestDto(
    val id: Long = 0,
    val code: String = "",
    val name: String? = null,
    val sku: String? = null,
    val unit: String? = null,
    @Json(name = "secondary_unit") val secondaryUnit: String? = null,
    @Json(name = "secondary_unit_factor") val secondaryUnitFactor: Double? = null,
    val quantity: Double? = null,
    val category: String? = null,
    val note: String? = null,
    @Json(name = "photo_url") val photoUrl: String? = null,
    val status: String = "open",
    @Json(name = "created_by") val createdBy: String? = null,
    @Json(name = "created_at") val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class SubmitProductRequestBody(
    val code: String,
    val name: String,
    val sku: String? = null,
    val unit: String = "unité",
    @Json(name = "secondary_unit") val secondaryUnit: String? = null,
    @Json(name = "secondary_unit_factor") val secondaryUnitFactor: Double? = null,
    val quantity: Double = 1.0,
    val category: String? = null,
    val note: String? = null,
    @Json(name = "photo_url") val photoUrl: String? = null,
)

@JsonClass(generateAdapter = true)
data class CloseProductRequestBody(
    val status: String,
    @Json(name = "product_id") val productId: Long? = null,
)

@JsonClass(generateAdapter = true)
data class StockAdjustRequest(
    val quantity: Double,
    /** "in" (entrée), "out" (sortie) or "adjustment". */
    val type: String = "adjustment",
    val reason: String? = null,
)

@JsonClass(generateAdapter = true)
data class StockAdjustmentRequestBody(
    @Json(name = "product_id") val productId: Long,
    val direction: String,
    val quantity: Double,
    val reason: String? = null,
    @Json(name = "idempotency_key") val idempotencyKey: String,
)

@JsonClass(generateAdapter = true)
data class StockAdjustmentRequestDto(
    val id: Long = 0,
    @Json(name = "product_id") val productId: Long = 0,
    @Json(name = "product_name") val productName: String = "",
    val direction: String = "",
    val quantity: Double = 0.0,
    val reason: String? = null,
    val status: String = "pending",
    @Json(name = "requested_by") val requestedBy: String = "",
    @Json(name = "requested_at") val requestedAt: String? = null,
    @Json(name = "decided_by") val decidedBy: String = "",
    @Json(name = "decided_at") val decidedAt: String? = null,
    @Json(name = "decision_note") val decisionNote: String = "",
    @Json(name = "stock_before") val stockBefore: Double? = null,
    @Json(name = "stock_after") val stockAfter: Double? = null,
)

@JsonClass(generateAdapter = true)
data class InventoryLocationDto(
    val id: Long = 0,
    val code: String = "",
    val name: String = "",
    @Json(name = "is_default") val isDefaultRaw: Any? = null,
) {
    val isDefault: Boolean
        get() = when (val value = isDefaultRaw) {
            is Boolean -> value
            is Number -> value.toInt() != 0
            is String -> value == "1" || value.equals("true", ignoreCase = true)
            else -> false
        }
}

@JsonClass(generateAdapter = true)
data class InventoryPlacementDto(
    @Json(name = "product_id") val productId: Long = 0,
    @Json(name = "product_name") val productName: String = "",
    val total: Double = 0.0,
    val placements: List<InventoryLocationPlacementDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class InventoryLocationPlacementDto(
    @Json(name = "location_id") val locationId: Long = 0,
    val code: String = "",
    val name: String = "",
    val quantity: Double = 0.0,
    val revision: Long? = null,
)

@JsonClass(generateAdapter = true)
data class InventoryOfflineOperationRequest(
    @Json(name = "operation_id") val operationId: String,
    val kind: String,
    @Json(name = "product_id") val productId: Long,
    @Json(name = "location_id") val locationId: Long,
    @Json(name = "quantity_delta") val quantityDelta: Double? = null,
    @Json(name = "counted_quantity") val countedQuantity: Double? = null,
    @Json(name = "observed_quantity") val observedQuantity: Double? = null,
    @Json(name = "observed_revision") val observedRevision: Long? = null,
    val note: String = "",
    @Json(name = "client_occurred_at") val clientOccurredAt: String,
)

@JsonClass(generateAdapter = true)
data class InventoryOfflineOperationResultDto(
    @Json(name = "operation_id") val operationId: String = "",
    val kind: String = "",
    @Json(name = "product_id") val productId: Long = 0,
    @Json(name = "location_id") val locationId: Long = 0,
    @Json(name = "previous_quantity") val previousQuantity: Double = 0.0,
    @Json(name = "new_quantity") val newQuantity: Double = 0.0,
    @Json(name = "product_total") val productTotal: Double = 0.0,
    @Json(name = "movement_id") val movementId: Long = 0,
    @Json(name = "applied_at") val appliedAt: String = "",
    val replayed: Boolean = false,
)

// ---------------------------------------------------------------------------
// Notifications, alerts & mobile actions
// ---------------------------------------------------------------------------

@JsonClass(generateAdapter = true)
data class AlertItemDto(
    val kind: String = "info",
    val label: String = "",
    val severity: String? = null,
    val href: String? = null,
    val count: Int? = null,
)

@JsonClass(generateAdapter = true)
data class MobileActionMetaDto(
    @Json(name = "target_role") val targetRole: String? = null,
    @Json(name = "sender_role") val senderRole: String? = null,
    val priority: String? = null,
    val category: String? = null,
    @Json(name = "proposed_stock") val proposedStock: Double? = null,
    @Json(name = "needs_approval") val needsApproval: Boolean? = null,
    @Json(name = "create_product_body") val createProductBody: ProductRequestBody? = null,
)

/** Minimal, session-attributed product request body used by the `new_product` action. */
@JsonClass(generateAdapter = true)
data class ProductRequestBody(
    val name: String = "",
    val sku: String = "",
    val unit: String = "unité",
    @Json(name = "secondary_unit") val secondaryUnit: String? = null,
    @Json(name = "secondary_unit_factor") val secondaryUnitFactor: Double? = null,
    @Json(name = "stock_quantity") val stockQuantity: Double = 0.0,
    @Json(name = "image_data_url") val imageDataUrl: String? = null,
    /** Read-only compatibility for requests created by older Android/web clients. */
    @Json(name = "image_url") val legacyImageUrl: String? = null,
)

@JsonClass(generateAdapter = true)
data class MobileActionDto(
    val id: Long = 0,
    val type: String = "scan",
    val title: String = "",
    val detail: String? = null,
    val status: String = "pending",
    val source: String? = null,
    val barcode: String? = null,
    @Json(name = "product_id") val productId: Long? = null,
    @Json(name = "created_by") val createdBy: String? = null,
    @Json(name = "completed_by") val completedBy: String? = null,
    @Json(name = "completed_at") val completedAt: String? = null,
    @Json(name = "meta_json") val metaJson: String? = null,
    @Json(name = "created_at") val createdAt: String? = null,
) {
    /** Extracts `target_role` from `meta_json` without reflection and without crashing on arbitrary JSON. */
    val resolvedTargetRole: String?
        get() {
            val raw = metaJson ?: return null
            val match = TARGET_ROLE_REGEX.find(raw) ?: return null
            return match.groupValues[1].trim().lowercase().takeIf { it.isNotEmpty() }
        }

    val isUrgent: Boolean
        get() = metaJson?.contains("\"priority\":\"urgent\"", ignoreCase = true) == true ||
            title.contains("[URGENT]", ignoreCase = true)

    val isRejectedOrCancelled: Boolean
        get() = status.equals("cancelled", ignoreCase = true) ||
            status.equals("rejected", ignoreCase = true)

    val isCompleted: Boolean
        get() = status.equals("done", ignoreCase = true) ||
            status.equals("completed", ignoreCase = true)

    val isPending: Boolean
        get() = status.equals("pending", ignoreCase = true)

    private companion object {
        val TARGET_ROLE_REGEX = Regex("\"target_role\"\\s*:\\s*\"([^\"]+)\"")
    }
}

@JsonClass(generateAdapter = true)
data class MobileActionStatsDto(
    val pending: Int = 0,
    val today: Int = 0,
)

@JsonClass(generateAdapter = true)
data class CreateMobileActionRequest(
    val type: String,
    val title: String,
    val detail: String? = null,
    val barcode: String? = null,
    @Json(name = "product_id") val productId: Long? = null,
    @Json(name = "created_by") val createdBy: String? = null,
    val source: String = "android",
    val meta: MobileActionMetaDto? = null,
)

@JsonClass(generateAdapter = true)
data class CompleteMobileActionRequest(
    @Json(name = "apply_stock") val applyStock: Boolean = true,
    @Json(name = "completed_by") val completedBy: String? = null,
    @Json(name = "product_id") val productId: Long? = null,
)

@JsonClass(generateAdapter = true)
data class RejectMobileActionRequest(
    val reason: String,
)

// ---------------------------------------------------------------------------
// Atlas Agent IA
// ---------------------------------------------------------------------------

@JsonClass(generateAdapter = true)
data class AgentHistoryCapabilitiesDto(
    val storage: String? = null,
    @Json(name = "version_type") val versionType: String? = null,
    @Json(name = "require_expected_version") val requireExpectedVersion: Boolean? = null,
    @Json(name = "retention_days") val retentionDays: Int? = null,
    @Json(name = "image_api") val imageApi: String? = null,
    @Json(name = "physical_cleanup") val physicalCleanup: String? = null,
    /** `preview-v1` is currently isolated to the opt-in test environment; production omits it. */
    @Json(name = "operation_receipts") val operationReceipts: String? = null,
) {
    /** Worker-managed versioned history modes only; Android never connects to the backing store. */
    val supportsWorkerHistory: Boolean
        get() = when (storage?.lowercase()) {
            "supabase", "supabase-preview" -> versionType.equals("string", ignoreCase = true) && requireExpectedVersion == true
            // The current Worker advertises R2 with opaque string ETags and optional CAS. Android
            // always sends explicit expected_version (including null on create), so updates remain conditional.
            "r2" -> versionType.equals("string", ignoreCase = true) && requireExpectedVersion == false
            else -> false
        }

    /** Kept for tests/callers that specifically require the Supabase-backed preview mode. */
    val supportsSupabaseHistory: Boolean
        get() = (storage.equals("supabase", ignoreCase = true) || storage.equals("supabase-preview", ignoreCase = true)) &&
            versionType.equals("string", ignoreCase = true) && requireExpectedVersion == true

    /** Never use the experimental replay routes unless their exact capability is advertised. */
    val supportsOperationReceipts: Boolean
        get() = storage.equals("supabase-preview", ignoreCase = true) && operationReceipts == "preview-v1"
}

@JsonClass(generateAdapter = true)
data class AssistStatusDto(
    val configured: Boolean = false,
    val provider: String? = null,
    val model: String? = null,
    val hint: String? = null,
    @Json(name = "agent_history") val agentHistory: AgentHistoryCapabilitiesDto? = null,
)

@JsonClass(generateAdapter = true)
data class AssistNextActionItemDto(
    val priority: Int = 0,
    val title: String = "",
    val detail: String = "",
    val href: String? = null,
)

@JsonClass(generateAdapter = true)
data class AssistNextActionsDto(
    val items: List<AssistNextActionItemDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class AssistChatRequest(
    val message: String,
    @Json(name = "user_message") val userMessage: String,
    val task: String = "general",
    val timezone: String = "Africa/Casablanca",
    @Json(name = "thread_id") val threadId: String = "live",
    @Json(name = "page_path") val pagePath: String? = "/agent",
    @Json(name = "page_title") val pageTitle: String? = "Atlas Agent",
    val source: String = "android",
    @Json(name = "response_language") val responseLanguage: String = "fr",
    val images: List<String> = emptyList(),
    val documents: List<String> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class AgentPolicyDto(
    val blocked: Boolean = false,
    val isAdmin: Boolean = false,
    val dailyUsed: Long = 0L,
    val weeklyUsed: Long = 0L,
    val dailyLimit: Long = 25_000L,
    val weeklyLimit: Long = 100_000L,
    val dailyResetsAt: String? = null,
    val weeklyResetsAt: String? = null,
) {
    val safeDailyLimit: Long get() = dailyLimit.coerceAtLeast(1L)
    val safeWeeklyLimit: Long get() = weeklyLimit.coerceAtLeast(1L)

    val dailyFraction: Float
        get() = (dailyUsed.toDouble() / safeDailyLimit.toDouble()).toFloat().coerceIn(0f, 1f)

    val weeklyFraction: Float
        get() = (weeklyUsed.toDouble() / safeWeeklyLimit.toDouble()).toFloat().coerceIn(0f, 1f)

    val isDailyExhausted: Boolean get() = !isAdmin && dailyLimit > 0L && dailyUsed >= dailyLimit
    val isWeeklyExhausted: Boolean get() = !isAdmin && weeklyLimit > 0L && weeklyUsed >= weeklyLimit
    val isExhausted: Boolean get() = blocked || isDailyExhausted || isWeeklyExhausted
}

@JsonClass(generateAdapter = true)
data class AgentThreadSummaryDto(
    val id: String = "",
    val title: String = "Sans titre",
    @Json(name = "updated_at") val updatedAt: String? = null,
    @Json(name = "message_count") val messageCount: Int? = null,
)

@JsonClass(generateAdapter = true)
data class AgentThreadSourceDto(
    val label: String = "",
    val href: String = "",
)

@JsonClass(generateAdapter = true)
data class AgentThreadMessageDto(
    val role: String = "user",
    val text: String = "",
    val ms: Long? = null,
    val tools: List<AssistToolTraceDto> = emptyList(),
    val proposals: List<AssistProposalDto> = emptyList(),
    val sources: List<AgentThreadSourceDto> = emptyList(),
    val failed: Boolean? = null,
    val prompt: String? = null,
    val variants: List<String> = emptyList(),
    @Json(name = "variant_index") val variantIndex: Int? = null,
    @Json(name = "approved_ids") val approvedIds: Set<String> = emptySet(),
    @Json(name = "attachment_refs") val attachmentRefs: List<String> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class AgentThreadMetaDto(
    val version: String? = null,
    @Json(name = "operation_id") val operationId: String? = null,
    @Json(name = "current_version") val currentVersion: String? = null,
    val empty: Boolean? = null,
    val storage: String? = null,
)

@JsonClass(generateAdapter = true)
data class AgentThreadDetailDto(
    val title: String? = null,
    val messages: List<AgentThreadMessageDto> = emptyList(),
    @Json(name = "updated_at") val updatedAt: String? = null,
    val meta: AgentThreadMetaDto? = null,
)

@JsonClass(generateAdapter = true)
data class AgentThreadWriteAckDto(
    val id: String = "",
    val version: String? = null,
    @Json(name = "current_version") val currentVersion: String? = null,
    @Json(name = "operation_id") val operationId: String? = null,
    val replayed: Boolean? = null,
    val storage: String? = null,
)

@JsonClass(generateAdapter = true)
data class AgentPendingOperationDto(
    @Json(name = "api_base") val apiBase: String,
    @Json(name = "account_identity") val accountIdentity: String,
    @Json(name = "operation_id") val operationId: String,
    @Json(name = "thread_id") val threadId: String,
    @Json(name = "expected_version") val expectedVersion: String?,
    val title: String,
    val messages: List<AgentThreadMessageDto>,
    @Json(name = "created_at_millis") val createdAtMillis: Long,
    @Json(name = "resolved_copy_id") val resolvedCopyId: String? = null,
)

@JsonClass(generateAdapter = true)
data class PutAgentThreadRequest(
    val title: String,
    val messages: List<AgentThreadMessageDto>,
    @Json(name = "expected_version") val expectedVersion: ExplicitNullableString,
    @Json(name = "operation_id") val operationId: String? = null,
)

@JsonClass(generateAdapter = true)
data class AssistToolTraceDto(
    val name: String = "",
    val ok: Boolean = true,
    val error: String? = null,
    val data: Any? = null,
    val proposal: AssistProposalDto? = null,
)

@JsonClass(generateAdapter = true)
data class AssistProposalDto(
    @Json(name = "proposal_id") val proposalId: String? = null,
    val title: String? = null,
    val summary: String? = null,
    val action: String? = null,
    val kind: String? = null,
    val type: String? = null,
    val path: String? = null,
    @Json(name = "product_id") val productId: Long? = null,
    @Json(name = "product_name") val productName: String? = null,
    val sku: String? = null,
    val delta: Double? = null,
    @Json(name = "current_stock") val currentStock: Double? = null,
    val note: String? = null,
    @Json(name = "requires_approval") val requiresApproval: Boolean? = null,
)

@JsonClass(generateAdapter = true)
data class AssistUsageDto(
    val prompt: Long? = null,
    val completion: Long? = null,
)

@JsonClass(generateAdapter = true)
data class AssistChatResponseDto(
    val reply: String = "",
    val model: String? = null,
    val provider: String? = null,
    @Json(name = "local_time") val localTime: String? = null,
    @Json(name = "tool_trace") val toolTrace: List<AssistToolTraceDto> = emptyList(),
    val proposals: List<AssistProposalDto> = emptyList(),
    val usage: AssistUsageDto? = null,
    val documents: List<Any?> = emptyList(),
    @Json(name = "thread_id") val threadId: String? = null,
    val task: String? = null,
    @Json(name = "history_turns") val historyTurns: Int? = null,
)

@JsonClass(generateAdapter = true)
data class AssistApproveRequest(
    @Json(name = "proposal_id") val proposalId: String,
)

@JsonClass(generateAdapter = true)
data class AssistApproveDto(
    val queued: Boolean = false,
    val message: String? = null,
)

// ---------------------------------------------------------------------------
// Clients
// ---------------------------------------------------------------------------

@JsonClass(generateAdapter = true)
data class ClientDto(
    val id: Long = 0,
    val name: String = "",
    val phone: String? = null,
    val email: String? = null,
    val ice: String? = null,
    val address: String? = null,
    @Json(name = "credit_limit") val creditLimit: Double? = null,
    @Json(name = "balance_due") val balanceDue: Double = 0.0,
)

// ---------------------------------------------------------------------------
// Invoices / quick sales
// ---------------------------------------------------------------------------

@JsonClass(generateAdapter = true)
data class InvoiceDto(
    val id: Long = 0,
    @Json(name = "client_id") val clientId: Long? = null,
    val number: String? = null,
    @Json(name = "client_name") val clientName: String? = null,
    @Json(name = "issue_date") val issueDate: String? = null,
    @Json(name = "due_date") val dueDate: String? = null,
    val total: Double = 0.0,
    @Json(name = "amount_paid") val amountPaidRaw: Double? = null,
    val status: String? = null,
    @Json(name = "doc_kind") val docKind: String? = null,
) {
    val amountPaid: Double get() = amountPaidRaw ?: 0.0
    val remaining: Double get() = (total - amountPaid).coerceAtLeast(0.0)
    val isQuickSale: Boolean
        get() = docKind == "quick_sale" || docKind == "ticket" || number?.startsWith("VR") == true
}

@JsonClass(generateAdapter = true)
data class QuickSaleItemDto(
    @Json(name = "product_id") val productId: Long,
    @Json(name = "product_name") val productName: String,
    val quantity: Double,
    @Json(name = "unit_price") val unitPrice: Double,
    @Json(name = "list_price") val listPrice: Double = unitPrice,
    @Json(name = "tax_rate") val taxRate: Double = 0.0,
)

@JsonClass(generateAdapter = true)
data class QuickSaleRequest(
    @Json(name = "client_name") val clientName: String,
    @Json(name = "client_phone") val clientPhone: String? = null,
    @Json(name = "issue_date") val issueDate: String,
    val status: String = "sent",
    @Json(name = "quick_sale") val quickSale: Boolean = true,
    @Json(name = "doc_kind") val docKind: String = "quick_sale",
    @Json(name = "tax_exempt") val taxExempt: Boolean = true,
    val notes: String? = null,
    val items: List<QuickSaleItemDto>,
)

@JsonClass(generateAdapter = true)
data class CreatedInvoiceDto(
    val id: Long = 0,
    val number: String? = null,
    val total: Double? = null,
    val status: String? = null,
    @Json(name = "client_name") val clientName: String? = null,
)


// ---------------------------------------------------------------------------
// Authenticated mobile work status (read-only)
// ---------------------------------------------------------------------------

@JsonClass(generateAdapter = true)
data class WorkStatusItemDto(
    val source: String = "",
    val id: String = "",
    val title: String? = null,
    val status: String = "",
    @Json(name = "updated_at") val updatedAt: String? = null,
    val url: String? = null,
)

@JsonClass(generateAdapter = true)
data class WorkStatusSourceDto(
    val availability: String = "unavailable",
    @Json(name = "synced_at") val syncedAt: String? = null,
    val items: List<WorkStatusItemDto> = emptyList(),
    @Json(name = "next_cursor") val nextCursor: String? = null,
    val error: String? = null,
)

@JsonClass(generateAdapter = true)
data class WorkStatusTrackersDto(
    val github: WorkStatusSourceDto? = null,
)

@JsonClass(generateAdapter = true)
data class MobileWorkStatusDto(
    val success: Boolean = false,
    @Json(name = "in_app") val inApp: WorkStatusSourceDto = WorkStatusSourceDto(),
    val trackers: WorkStatusTrackersDto = WorkStatusTrackersDto(),
)
