package ma.etherealmber.atlascommerce.core.net

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/** Result of every network operation — the UI never sees raw exceptions. */
sealed interface ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>

    data class Failure(
        val code: String,
        val message: String,
        val httpStatus: Int? = null,
        val retryAfterSeconds: Long? = null,
    ) : ApiResult<Nothing>
}

fun <T> ApiResult<T>.successOrNull(): T? = (this as? ApiResult.Success)?.data

fun <T> ApiResult<T>.failureOrNull(): ApiResult.Failure? = this as? ApiResult.Failure

fun <T> ApiResult<T>.dataOr(fallback: T): T = successOrNull() ?: fallback

@JsonClass(generateAdapter = true)
data class ApiMetaDto(
    val version: String? = null,
    @Json(name = "operation_id") val operationId: String? = null,
    @Json(name = "current_version") val currentVersion: String? = null,
    val replayed: Boolean? = null,
    val empty: Boolean? = null,
    val storage: String? = null,
)

/** Envelope returned by the Atlas Worker, including optional version/operation metadata. */
@JsonClass(generateAdapter = true)
data class ApiEnvelope<T>(
    val success: Boolean = false,
    val data: T? = null,
    val error: String? = null,
    val code: String? = null,
    val message: String? = null,
    val meta: ApiMetaDto? = null,
)

/** Shape shared by the auth endpoints (token is at the top level, not in `data`). */
interface ApiStatus {
    val success: Boolean
    val error: String?
    val code: String?
}

/** Error body used by [ApiRunner] to translate HTTP failures. */
@JsonClass(generateAdapter = true)
data class ApiErrorPayload(
    val success: Boolean = false,
    val error: String? = null,
    val code: String? = null,
    val message: String? = null,
    @Json(name = "retry_after") val retryAfterSeconds: Long? = null,
)
