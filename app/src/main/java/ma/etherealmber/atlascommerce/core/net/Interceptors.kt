package ma.etherealmber.atlascommerce.core.net

import ma.etherealmber.atlascommerce.core.AppDetails
import ma.etherealmber.atlascommerce.core.diagnostics.AtlasLogBuffer
import ma.etherealmber.atlascommerce.core.security.DeviceIdentity
import ma.etherealmber.atlascommerce.core.security.DeviceIdentityUnavailableException
import com.squareup.moshi.JsonReader
import okhttp3.Call
import okhttp3.Connection
import okhttp3.Dns
import okhttp3.EventListener
import okhttp3.Handshake
import okhttp3.Interceptor
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okio.Buffer
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProtocolException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.net.ssl.SSLException

internal fun decodeJsonString(value: String): String {
    val decoded = StringBuilder(value.length)
    var index = 0
    while (index < value.length) {
        val current = value[index]
        if (current != '\\' || index + 1 >= value.length) {
            decoded.append(current)
            index++
            continue
        }
        val escaped = value[index + 1]
        when (escaped) {
            '\"' -> decoded.append('\"')
            '\\' -> decoded.append('\\')
            '/' -> decoded.append('/')
            'b' -> decoded.append('\b')
            'f' -> decoded.append('\u000C')
            'n' -> decoded.append('\n')
            'r' -> decoded.append('\r')
            't' -> decoded.append('\t')
            'u' -> {
                val hexStart = index + 2
                val hexEnd = hexStart + 4
                val codeUnit = if (hexEnd <= value.length) {
                    value.substring(hexStart, hexEnd).toIntOrNull(16)
                } else null
                if (codeUnit != null) {
                    decoded.append(codeUnit.toChar())
                    index = hexEnd
                    continue
                }
                decoded.append('\\').append(escaped)
            }
            else -> decoded.append('\\').append(escaped)
        }
        index += 2
    }
    return decoded.toString()
}

internal fun Request.Builder.addAtlasAppVersionHeaders(): Request.Builder =
    header("X-Atlas-App-Version-Code", AppDetails.VERSION_CODE.toString())
        .header("X-Atlas-App-Version-Name", AppDetails.VERSION_NAME)

/** Classify failures without copying exception messages, which may contain addresses or other details. */
internal fun networkFailureCategory(failure: IOException): String = when (failure) {
    is UnknownHostException -> "dns"
    is SSLException -> "tls"
    is SocketTimeoutException -> "timeout"
    is ProtocolException -> "protocol"
    else -> "io"
}

/** Coarse answer classification catches synthetic/private DNS answers without retaining raw IPs. */
internal fun diagnosticAddressClass(address: InetAddress): String {
    if (address.isAnyLocalAddress) return "unspecified"
    if (address.isLoopbackAddress) return "loopback"
    if (address.isLinkLocalAddress) return "link-local"
    if (address.isMulticastAddress) return "multicast"
    if (address is Inet4Address) {
        val octets = address.address.map { it.toInt() and 0xff }
        if (octets.size == 4 && octets[0] == 198 && octets[1] in 18..19) return "benchmark"
    }
    val addressBytes = address.address
    if (addressBytes.size == 16 && (addressBytes[0].toInt() and 0xfe) == 0xfc) return "private"
    if (address.isSiteLocalAddress) return "private"
    return "global"
}

internal data class DiagnosticDnsAnswerSummary(
    val classes: String,
    val hasNonGlobalAnswer: Boolean,
    val hasSuspiciousAnswer: Boolean,
)

internal fun summarizeDiagnosticDnsAnswers(addresses: List<InetAddress>): DiagnosticDnsAnswerSummary {
    val classes = addresses.map(::diagnosticAddressClass).groupingBy { it }.eachCount()
    return DiagnosticDnsAnswerSummary(
        classes = classes.entries.sortedBy { it.key }.joinToString(",") { "${it.key}:${it.value}" },
        hasNonGlobalAnswer = classes.keys.any { it != "global" },
        hasSuspiciousAnswer = classes.keys.any { it in setOf("benchmark", "unspecified", "loopback", "multicast") },
    )
}

/** Delegates unchanged to Android/OkHttp DNS while adding timings to the local diagnostic buffer. */
class AtlasDiagnosticDns(
    private val delegate: Dns = Dns.SYSTEM,
    private val logDiagnostic: (tag: String, message: String, level: String) -> Unit = { tag, message, level ->
        AtlasLogBuffer.log(tag = tag, message = message, level = level)
    },
) : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        val started = System.nanoTime()
        return try {
            val addresses = delegate.lookup(hostname)
            val elapsed = elapsedMs(started)
            val summary = summarizeDiagnosticDnsAnswers(addresses)
            if (elapsed >= SLOW_NETWORK_EVENT_MS || summary.hasNonGlobalAnswer) {
                logSafely(
                    "NETWORK",
                    "DNS_OK host=$hostname elapsed=${elapsed}ms classes=${summary.classes}",
                    if (summary.hasSuspiciousAnswer) "WARN" else "INFO",
                )
            }
            addresses
        } catch (failure: UnknownHostException) {
            logSafely(
                "NETWORK",
                "DNS failed host=$hostname in ${elapsedMs(started)}ms; category=${networkFailureCategory(failure)}",
                "WARN",
            )
            throw failure
        }
    }

    private fun logSafely(tag: String, message: String, level: String) {
        runCatching { logDiagnostic(tag, message, level) }
    }
}

/** Captures DNS/connect/TLS timing without recording IPs, request data, headers, or exception messages. */
class AtlasNetworkEventListener private constructor(private val traceId: Long) : EventListener() {
    private var callStartedNs = 0L
    private var connectStartedNs = 0L
    private var tlsStartedNs = 0L
    private var dnsAttempts = 0
    private var connectAttempts = 0
    private var lastConnectMs = 0L
    private var lastTlsMs = 0L
    private var lastProtocol = "unknown"

    @Suppress("UNUSED_PARAMETER")
    override fun callStart(call: Call) {
        callStartedNs = System.nanoTime()
    }

    @Suppress("UNUSED_PARAMETER")
    override fun dnsStart(call: Call, domainName: String) {
        dnsAttempts += 1
    }

    @Suppress("UNUSED_PARAMETER")
    override fun dnsEnd(call: Call, domainName: String, inetAddressList: List<InetAddress>) = Unit

    @Suppress("UNUSED_PARAMETER")
    override fun connectStart(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy) {
        connectStartedNs = System.nanoTime()
        connectAttempts += 1
    }

    @Suppress("UNUSED_PARAMETER")
    override fun secureConnectStart(call: Call) {
        tlsStartedNs = System.nanoTime()
    }

    @Suppress("UNUSED_PARAMETER")
    override fun secureConnectEnd(call: Call, handshake: Handshake?) {
        lastTlsMs = elapsedMs(tlsStartedNs)
        if (lastTlsMs >= SLOW_NETWORK_EVENT_MS) {
            trace(call, "TLS_SLOW elapsed=${lastTlsMs}ms", "WARN")
        }
    }

    @Suppress("UNUSED_PARAMETER")
    override fun connectEnd(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy, protocol: Protocol?) {
        lastConnectMs = elapsedMs(connectStartedNs)
        lastProtocol = protocol?.toString() ?: "unknown"
        if (lastConnectMs >= SLOW_NETWORK_EVENT_MS) {
            trace(call, "CONNECT_SLOW elapsed=${lastConnectMs}ms protocol=$lastProtocol", "WARN")
        }
    }

    @Suppress("UNUSED_PARAMETER")
    override fun connectFailed(
        call: Call,
        inetSocketAddress: InetSocketAddress,
        proxy: Proxy,
        protocol: Protocol?,
        failure: IOException,
    ) {
        trace(
            call,
            "CONNECT_FAIL elapsed=${elapsedMs(connectStartedNs)}ms category=${networkFailureCategory(failure)}",
            "WARN",
        )
    }

    @Suppress("UNUSED_PARAMETER")
    override fun connectionAcquired(call: Call, connection: Connection) {
        lastProtocol = connection.protocol().toString()
    }

    override fun callEnd(call: Call) {
        val elapsed = elapsedMs(callStartedNs)
        if (elapsed >= SLOW_CALL_EVENT_MS) {
            trace(
                call,
                "CALL_SLOW elapsed=${elapsed}ms dnsAttempts=$dnsAttempts connectAttempts=$connectAttempts " +
                    "lastConnect=${lastConnectMs}ms lastTls=${lastTlsMs}ms protocol=$lastProtocol",
                "WARN",
            )
        }
    }

    override fun callFailed(call: Call, failure: IOException) {
        trace(
            call,
            "CALL_FAIL elapsed=${elapsedMs(callStartedNs)}ms dnsAttempts=$dnsAttempts connectAttempts=$connectAttempts category=${networkFailureCategory(failure)}",
            "WARN",
        )
    }

    private fun trace(call: Call, details: String, level: String = "INFO") {
        val request = call.request()
        runCatching {
            AtlasLogBuffer.log(
                tag = "NETWORK",
                message = "trace=$traceId ${request.method} host=${request.url.host} path=${diagnosticPath(request.url.encodedPath)} $details",
                level = level,
            )
        }
    }

    companion object Factory : EventListener.Factory {
        private val ids = AtomicLong(0L)
        override fun create(call: Call): EventListener = AtlasNetworkEventListener(ids.incrementAndGet())
    }
}

private val QR_SESSION_TOKEN_SEGMENT = Regex("(/api/auth/qr/session/)[^/\\s]+")

/** Redacts opaque QR-session bearer material embedded in request paths before logging. */
internal fun diagnosticPath(encodedPath: String): String =
    QR_SESSION_TOKEN_SEGMENT.replace(encodedPath) { match ->
        "${match.groupValues[1]}[REDACTED]"
    }

private val SAFE_API_ERROR_CODES = setOf(
    "AGENT_AUDIT_UNAVAILABLE",
    "AGENT_KNOWLEDGE_UNAVAILABLE",
    "AGENT_QUOTA",
    "AGENT_QUOTA_UNAVAILABLE",
    "AGENT_SAFETY_UNAVAILABLE",
    "AGENT_STORAGE_UNAVAILABLE",
    "APP_UPDATE_REQUIRED",
    "BAD_OTP",
    "BAD_PASSWORD",
    "DEMO_DISABLED",
    "DEMO_EXPIRED",
    "DEMO_QUOTA",
    "DEMO_UNAVAILABLE",
    "DEVICE_REVOKED",
    "FORBIDDEN",
    "INVALID_DONE",
    "INVALID_SESSION",
    "NETWORK",
    "NOT_ATLAS",
    "NOT_FOUND",
    "OTP_EXPIRED",
    "OTP_NOT_REQUESTED",
    "OTP_REQUIRED",
    "PASSWORD_CHANGED",
    "PASSWORD_REQUIRED",
    "RATE_LIMITED",
    "ROLE_CHANGED",
    "SESSION_EXPIRED",
    "SESSION_REVOKED",
    "STREAM_ERROR",
    "STREAM_INCOMPLETE",
    "TLS",
    "TURNSTILE_FAILED",
    "UNAUTHORIZED",
    "UNKNOWN",
    "USER_DEACTIVATED",
    "VALIDATION",
)

/** Return only an enumerated code or a generic category for untrusted server values. */
internal fun safeDiagnosticApiErrorCode(code: String?): String? {
    val candidate = code?.trim()?.takeIf(String::isNotBlank) ?: return null
    if (candidate.length > 64) return "OTHER"
    val normalized = candidate.uppercase(Locale.ROOT)
    return if (normalized in SAFE_API_ERROR_CODES) normalized else "OTHER"
}

/** Log only enumerated machine codes; arbitrary server fields can contain customer data or secrets. */
internal fun diagnosticApiErrorDetails(responseBody: String): String {
    val code = runCatching {
        val root = JsonReader.of(Buffer().writeUtf8(responseBody)).readJsonValue() as? Map<*, *>
        root?.get("code") as? String
    }.getOrNull()
    return safeDiagnosticApiErrorCode(code)?.let { "code=$it" }.orEmpty()
}

private const val SLOW_NETWORK_EVENT_MS = 1_000L
private const val SLOW_CALL_EVENT_MS = 3_000L

private fun elapsedMs(startedNs: Long): Long =
    if (startedNs == 0L) 0L else TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedNs).coerceAtLeast(0L)

/** Convert a temporarily unavailable persisted identity into a recoverable network failure. */
internal fun DeviceIdentity.fingerprintForRequest(): String = try {
    fingerprint
} catch (unavailable: DeviceIdentityUnavailableException) {
    throw IOException("Saved device identity is temporarily unavailable", unavailable)
}

/** POSTs (especially login/OTP) are never automatically replayed; only safe read methods qualify. */
internal fun shouldRetrySafeRead(method: String, failure: IOException): Boolean =
    method.uppercase() in setOf("GET", "HEAD", "OPTIONS") &&
        failure !is SSLException &&
        failure !is ProtocolException

/** One bounded retry for idempotent reads helps recover from a stale pooled socket or brief route flap. */
class SafeReadRetryInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        return try {
            chain.proceed(request)
        } catch (first: IOException) {
            if (chain.call().isCanceled() || !shouldRetrySafeRead(request.method, first)) throw first
            try {
                chain.proceed(request)
            } catch (second: IOException) {
                second.addSuppressed(first)
                throw second
            }
        }
    }
}

/**
 * Adds the headers the worker expects.
 *
 * `X-Atlas-Client: android` is what lets the worker skip Cloudflare Turnstile for
 * the native app (the app links its token to the device fingerprint instead), and
 * `X-Device-Fingerprint` is required by `/api/auth/me` and every authenticated
 * route because sessions are bound to the device.
 */
class AtlasHeaderInterceptor internal constructor(
    private val tokenHolder: TokenHolder,
    private val deviceFingerprint: () -> String,
    private val userAgent: () -> String,
) : Interceptor {

    @Inject
    constructor(tokenHolder: TokenHolder, deviceIdentity: DeviceIdentity) : this(
        tokenHolder = tokenHolder,
        deviceFingerprint = { deviceIdentity.fingerprintForRequest() },
        userAgent = { deviceIdentity.userAgent },
    )

    override fun intercept(chain: Interceptor.Chain): Response {
        val incomingRequest = chain.request()
        val explicitAuthorization = incomingRequest.header("Authorization")
        val request = incomingRequest.newBuilder()
            .apply {
                // Retrofit's endpoint-level Accept is authoritative (notably for SSE).
                if (incomingRequest.header("Accept").isNullOrBlank()) {
                    header("Accept", "application/json")
                }
            }
            .header("X-Atlas-Client", incomingRequest.header("X-Atlas-Client") ?: "android")
            .addAtlasAppVersionHeaders()
            .header("X-Device-Fingerprint", deviceFingerprint())
            .header("User-Agent", userAgent())
            .apply {
                if (explicitAuthorization.isNullOrBlank()) {
                    tokenHolder.token?.takeIf { it.isNotBlank() }?.let {
                        header("Authorization", "Bearer $it")
                    }
                }
            }
            .build()
        val startNs = System.nanoTime()
        return try {
            val resp = chain.proceed(request)
            val ms = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
            val apiError = if (resp.code >= 400) {
                runCatching { diagnosticApiErrorDetails(resp.peekBody(2_048L).string()) }.getOrDefault("")
            } else ""
            ma.etherealmber.atlascommerce.core.diagnostics.AtlasLogBuffer.log(
                tag = "HTTP",
                message = "${request.method} ${diagnosticPath(request.url.encodedPath)} -> ${resp.code} (${ms}ms)" +
                    apiError.takeIf { it.isNotBlank() }?.let { "; $it" }.orEmpty(),
                level = if (resp.code >= 400) "WARN" else "INFO",
            )
            resp
        } catch (t: Throwable) {
            val ms = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
            val category = (t as? IOException)?.let(::networkFailureCategory) ?: t.javaClass.simpleName
            ma.etherealmber.atlascommerce.core.diagnostics.AtlasLogBuffer.log(
                tag = "HTTP",
                message = "${request.method} ${diagnosticPath(request.url.encodedPath)} FAILED (${ms}ms): category=$category",
                level = "ERROR",
            )
            throw t
        }
    }
}

/**
 * Detects a dead session (401 with an auth code that is *not* a user mistake)
 * and raises a single app-wide event. Wrong-password / wrong-OTP replies never
 * destroy the session, matching the worker and the web client.
 */
class SessionGuardInterceptor(
    private val sessionEvents: SessionEvents,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val response = chain.proceed(request)
        if (response.code in setOf(401, 403) && request.header("Authorization") != null) {
            val errorBody = runCatching { response.peekBody(MAX_PEEK).string() }.getOrDefault("")
            val code = CODE_REGEX.find(errorBody)?.groupValues?.getOrNull(1)
            val revoked = code?.contains("REVOK", ignoreCase = true) == true ||
                code == "SESSION_EXPIRED" ||
                errorBody.contains("révoqué", ignoreCase = true) ||
                errorBody.contains("revoked", ignoreCase = true)
            val demoBearer = request.header("Authorization").orEmpty().startsWith("Bearer atlasdemo.")
            val expired = if (demoBearer) {
                response.code == 401 && code == "DEMO_EXPIRED"
            } else {
                response.code == 401 && (code == null || code !in USER_MISTAKE_CODES)
            }
            if (expired || (response.code == 403 && revoked)) {
                ma.etherealmber.atlascommerce.core.diagnostics.AtlasLogBuffer.log(
                    tag = "AUTH",
                    message = "Session guard received HTTP ${response.code} for ${diagnosticPath(request.url.encodedPath)}; code=${safeDiagnosticApiErrorCode(code) ?: "missing"}; ending the authenticated session",
                    level = "WARN",
                )
                val serverMessage = ERROR_MESSAGE_REGEX.find(errorBody)?.groupValues?.getOrNull(1)
                    ?.let(::decodeJsonString)
                    ?.takeIf(String::isNotBlank)
                sessionEvents.notifyExpired(
                    authorizationHeader = request.header("Authorization").orEmpty(),
                    message = serverMessage ?: if (code == "DEMO_EXPIRED") {
                        "Vos 20 minutes de démo sont terminées : la base fictive a été réinitialisée. Nouvel essai possible dans 24 h."
                    } else "Session expirée — reconnectez-vous.",
                    code = code,
                )
            }
        }
        return response
    }

    private companion object {
        const val MAX_PEEK = 4096L
        val CODE_REGEX = Regex("\"code\"\\s*:\\s*\"([A-Z0-9_]+)\"")
        val ERROR_MESSAGE_REGEX = Regex("\"error\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
        val USER_MISTAKE_CODES = setOf(
            "BAD_PASSWORD",
            "PASSWORD_REQUIRED",
            "BAD_OTP",
            "OTP_REQUIRED",
            "OTP_EXPIRED",
            "OTP_NOT_REQUESTED",
            "RATE_LIMITED",
            "TURNSTILE_FAILED",
        )
    }
}
