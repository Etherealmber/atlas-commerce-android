package ma.etherealmber.atlascommerce.di

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.runBlocking
import ma.etherealmber.atlascommerce.core.net.SessionEvents
import ma.etherealmber.atlascommerce.core.net.TokenHolder
import ma.etherealmber.atlascommerce.core.net.AtlasApi
import ma.etherealmber.atlascommerce.data.model.AssistChatRequest
import okhttp3.logging.HttpLoggingInterceptor
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

class ProductionAtlasApiClientStreamHeadersTest {

    @Test
    fun `production client does not automatically replay stream POST on 503 Retry-After zero`() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(503)
                .setHeader("Retry-After", "0")
                .setBody("temporary failure"),
        )
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody("event: done\ndata: {\"reply\":\"retried\"}\n\n"),
        )
        server.start()
        try {
            val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
            val client = createProductionAtlasApiClient(
                tokenHolder = TokenHolder(),
                deviceFingerprint = { "test-device-fingerprint" },
                userAgent = { "Atlas-Test" },
                sessionEvents = SessionEvents(),
                moshi = moshi,
                logging = HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.NONE },
            )
            val api = Retrofit.Builder()
                .baseUrl(server.url("/"))
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(AtlasApi::class.java)

            val response = api.assistChatStream(
                language = "en",
                body = AssistChatRequest(
                    message = "no implicit retry",
                    userMessage = "no implicit retry",
                    responseLanguage = "en",
                ),
            )
            assertEquals(503, response.code())
            response.errorBody()?.close()
            assertEquals(1, server.requestCount)
            assertEquals("/api/assist/chat/stream", server.takeRequest().path)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `production client does not follow a redirect for an agent stream POST`() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(307)
                .setHeader("Location", "/api/assist/chat/stream-retry"),
        )
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody("event: done\ndata: {\"reply\":\"redirected\"}\n\n"),
        )
        server.start()
        try {
            val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
            val client = createProductionAtlasApiClient(
                tokenHolder = TokenHolder(),
                deviceFingerprint = { "test-device-fingerprint" },
                userAgent = { "Atlas-Test" },
                sessionEvents = SessionEvents(),
                moshi = moshi,
                logging = HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.NONE },
            )
            val api = Retrofit.Builder()
                .baseUrl(server.url("/"))
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(AtlasApi::class.java)

            val response = api.assistChatStream(
                language = "en",
                body = AssistChatRequest(
                    message = "no implicit redirect",
                    userMessage = "no implicit redirect",
                    responseLanguage = "en",
                ),
            )
            assertEquals(307, response.code())
            response.errorBody()?.close()
            assertEquals(1, server.requestCount)
            assertEquals("/api/assist/chat/stream", server.takeRequest().path)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `production interceptor chain preserves endpoint SSE accept header`() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody("event: done\ndata: {\"reply\":\"ok\"}\n\n"),
        )
        server.start()
        try {
            val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
            val client = createProductionAtlasApiClient(
                tokenHolder = TokenHolder(),
                deviceFingerprint = { "test-device-fingerprint" },
                userAgent = { "Atlas-Test" },
                sessionEvents = SessionEvents(),
                moshi = moshi,
                logging = HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.NONE },
            )
            val api = Retrofit.Builder()
                .baseUrl(server.url("/"))
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(AtlasApi::class.java)

            val response = api.assistChatStream(
                language = "en",
                body = AssistChatRequest(
                    message = "header test",
                    userMessage = "header test",
                    responseLanguage = "en",
                ),
            )
            assertTrue(response.isSuccessful)
            response.body()?.close()

            val request = server.takeRequest()
            assertEquals("POST", request.method)
            assertEquals("/api/assist/chat/stream", request.path)
            assertEquals("text/event-stream", request.getHeader("Accept"))
            assertEquals("en", request.getHeader("Accept-Language"))
        } finally {
            server.shutdown()
        }
    }
}
