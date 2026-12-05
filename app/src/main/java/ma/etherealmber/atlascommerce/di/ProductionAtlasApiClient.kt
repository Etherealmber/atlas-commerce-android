package ma.etherealmber.atlascommerce.di

import com.squareup.moshi.Moshi
import ma.etherealmber.atlascommerce.core.net.AtlasDiagnosticDns
import ma.etherealmber.atlascommerce.core.net.AtlasHeaderInterceptor
import ma.etherealmber.atlascommerce.core.net.AtlasNetworkEventListener
import ma.etherealmber.atlascommerce.core.net.RoleRefreshInterceptor
import ma.etherealmber.atlascommerce.core.net.SafeReadRetryInterceptor
import ma.etherealmber.atlascommerce.core.net.SessionEvents
import ma.etherealmber.atlascommerce.core.net.SessionGuardInterceptor
import ma.etherealmber.atlascommerce.core.net.TokenHolder
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import java.util.concurrent.TimeUnit

/** Shared production client assembly; kept callable in tests to exercise the real interceptor chain. */
internal fun createProductionAtlasApiClient(
    tokenHolder: TokenHolder,
    deviceFingerprint: () -> String,
    userAgent: () -> String,
    sessionEvents: SessionEvents,
    moshi: Moshi,
    logging: HttpLoggingInterceptor,
): OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(30, TimeUnit.SECONDS)
    .writeTimeout(30, TimeUnit.SECONDS)
    .callTimeout(45, TimeUnit.SECONDS)
    .dns(AtlasDiagnosticDns())
    .eventListenerFactory(AtlasNetworkEventListener.Factory)
    // Do not retry transport failures by default. SafeReadRetry below is the only explicit
    // transport retry and only applies to GET/HEAD/OPTIONS.
    .retryOnConnectionFailure(false)
    .addInterceptor(AtlasHeaderInterceptor(tokenHolder, deviceFingerprint, userAgent))
    // OkHttp follows redirects and also retries HTTP 503 + Retry-After: 0 even when connection
    // retries are disabled. Do not let a stream POST replay implicitly; keep positive write delays.
    .addNetworkInterceptor { chain ->
        val request = chain.request()
        val response = chain.proceed(request)
        val isAgentStreamPost = request.method == "POST" &&
            request.url.encodedPath.endsWith("/api/assist/chat/stream")
        val isSafeRead = request.method in setOf("GET", "HEAD", "OPTIONS")
        when {
            isAgentStreamPost && response.code in 300..399 && response.header("Location") != null ->
                response.newBuilder().removeHeader("Location").build()
            !isSafeRead && response.code == 503 && response.header("Retry-After")?.toIntOrNull() == 0 ->
                response.newBuilder().removeHeader("Retry-After").build()
            else -> response
        }
    }
    .addInterceptor(RoleRefreshInterceptor(tokenHolder, deviceFingerprint, sessionEvents, moshi))
    .addInterceptor(SafeReadRetryInterceptor())
    .addInterceptor(SessionGuardInterceptor(sessionEvents))
    .addInterceptor(logging)
    .build()
