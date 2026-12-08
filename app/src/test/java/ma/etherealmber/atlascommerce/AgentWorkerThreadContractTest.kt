package ma.etherealmber.atlascommerce

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.runBlocking
import ma.etherealmber.atlascommerce.core.net.ApiEnvelope
import ma.etherealmber.atlascommerce.core.net.AtlasApi
import ma.etherealmber.atlascommerce.data.model.ActionAckDto
import ma.etherealmber.atlascommerce.data.model.AssistApproveDto
import ma.etherealmber.atlascommerce.data.model.AssistApproveRequest
import ma.etherealmber.atlascommerce.data.model.AgentThreadWriteAckDto
import ma.etherealmber.atlascommerce.data.model.ExplicitNullableString
import ma.etherealmber.atlascommerce.data.model.ExplicitNullableStringJsonAdapter
import ma.etherealmber.atlascommerce.data.model.AgentThreadDetailDto
import ma.etherealmber.atlascommerce.data.model.AgentThreadSummaryDto
import ma.etherealmber.atlascommerce.data.model.AgentThreadMessageDto
import ma.etherealmber.atlascommerce.data.model.PutAgentThreadRequest
import ma.etherealmber.atlascommerce.data.model.AssistChatRequest
import ma.etherealmber.atlascommerce.data.repo.agentUnavailableMessage
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

class AgentWorkerThreadContractTest {
    @Test
    fun threadListDetailVersionedPutAndDeleteKeepWorkerRoutesAndPayloads() = runBlocking {
        val server = MockWebServer()
        server.enqueue(json("""{"success":true,"data":[{"id":"t-abc","title":"Hello","message_count":2}]}"""))
        server.enqueue(json("""{"success":true,"data":{"title":"Hello","messages":[{"role":"user","text":"Hi"}]},"meta":{"version":"opaque:a-7","storage":"supabase"}}"""))
        server.enqueue(json("""{"success":true,"data":{"id":"t-new","version":"1","current_version":"1","operation_id":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","replayed":false,"storage":"supabase-preview"}}"""))
        server.enqueue(json("""{"success":true,"data":{"id":"t-abc","version":"opaque:a-8","current_version":"opaque:a-8","operation_id":"bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb","replayed":false,"storage":"supabase-preview"}}"""))
        server.enqueue(json("""{"success":true,"data":{"version":"opaque:a-8","current_version":"opaque:a-8","operation_id":"bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb","storage":"supabase-preview"}}"""))
        server.enqueue(json("""{"success":true,"meta":{"storage":"supabase","image_cleanup_pending":true}}"""))
        server.enqueue(json("""{"success":true,"data":{"queued":true,"message":"Approved"}}"""))
        server.start()
        try {
            val moshi = Moshi.Builder()
                .add(ExplicitNullableString::class.java, ExplicitNullableStringJsonAdapter())
                .addLast(KotlinJsonAdapterFactory())
                .build()
            val api = Retrofit.Builder()
                .baseUrl(server.url("/"))
                .client(OkHttpClient())
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(AtlasApi::class.java)

            val list: ApiEnvelope<List<AgentThreadSummaryDto>> = api.listAgentThreads()
            assertEquals("t-abc", list.data?.single()?.id)
            val listRequest = server.takeRequest()
            assertEquals("GET", listRequest.method)
            assertEquals("/api/admin/agent/threads", listRequest.path)

            val detail: ApiEnvelope<AgentThreadDetailDto> = api.getAgentThread("t-abc")
            assertEquals("opaque:a-7", detail.meta?.version)
            assertEquals("supabase", detail.meta?.storage)
            val detailRequest = server.takeRequest()
            assertEquals("GET", detailRequest.method)
            assertEquals("/api/admin/agent/threads/t-abc", detailRequest.path)

            api.putAgentThread("t-new", PutAgentThreadRequest("New", listOf(AgentThreadMessageDto("user", "Hi")), ExplicitNullableString(null), "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"))
            val create = server.takeRequest()
            assertEquals("PUT", create.method)
            assertEquals("/api/admin/agent/threads/t-new", create.path)
            assertTrue(create.body.readUtf8().contains("\"expected_version\":null"))

            api.putAgentThread("t-abc", PutAgentThreadRequest("Hello", emptyList(), ExplicitNullableString("opaque:a-7"), "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"))
            val update = server.takeRequest()
            assertEquals("PUT", update.method)
            val updateBody = update.body.readUtf8()
            assertTrue(updateBody.contains("\"expected_version\":\"opaque:a-7\""))
            assertTrue(updateBody.contains("\"operation_id\":\"bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb\""))

            val receipt: ApiEnvelope<AgentThreadWriteAckDto> = api.getAgentWriteReceipt("t-abc", "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb")
            assertEquals("bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb", receipt.data?.operationId)
            assertEquals("opaque:a-8", receipt.data?.version)
            assertEquals("/api/admin/agent/threads/t-abc/operations/bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb", server.takeRequest().path)

            val deleted: ActionAckDto = api.deleteAgentThread("t-abc")
            assertEquals(true, deleted.success)
            val deleteRequest = server.takeRequest()
            assertEquals("DELETE", deleteRequest.method)
            assertEquals("/api/admin/agent/threads/t-abc", deleteRequest.path)

            val approval: ApiEnvelope<AssistApproveDto> = api.assistApprove(AssistApproveRequest("server-proposal-123"))
            assertEquals(true, approval.data?.queued)
            val approvalRequest = server.takeRequest()
            assertEquals("POST", approvalRequest.method)
            assertEquals("/api/assist/approve", approvalRequest.path)
            assertTrue(approvalRequest.body.readUtf8().contains("\"proposal_id\":\"server-proposal-123\""))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun receiptNotFoundReplayUsesSameOpaqueCasAndOperationId() = runBlocking {
        val server = MockWebServer()
        server.enqueue(json("""{"success":false,"code":"AGENT_RECEIPT_NOT_FOUND","error":"Missing"}""").setResponseCode(404))
        server.enqueue(json("""{"success":true,"data":{"id":"t-existing","version":"9","current_version":"9","operation_id":"cccccccccccccccccccccccccccccccc","replayed":true,"storage":"supabase-preview"}}"""))
        server.start()
        try {
            val moshi = Moshi.Builder()
                .add(ExplicitNullableString::class.java, ExplicitNullableStringJsonAdapter())
                .addLast(KotlinJsonAdapterFactory())
                .build()
            val api = Retrofit.Builder().baseUrl(server.url("/")).client(OkHttpClient())
                .addConverterFactory(MoshiConverterFactory.create(moshi)).build().create(AtlasApi::class.java)
            val operationId = "cccccccccccccccccccccccccccccccc"
            val missing = runCatching { api.getAgentWriteReceipt("t-existing", operationId) }.exceptionOrNull()
            assertTrue(missing is HttpException && (missing as HttpException).code() == 404)
            val original = PutAgentThreadRequest(
                title = "Pending exact snapshot",
                messages = listOf(AgentThreadMessageDto(role = "user", text = "keep exactly")),
                expectedVersion = ExplicitNullableString("opaque:prior-revision"),
                operationId = operationId,
            )
            val ack = api.putAgentThread("t-existing", original)
            assertEquals(operationId, ack.data?.operationId)
            val get = server.takeRequest()
            val put = server.takeRequest()
            assertEquals("GET", get.method)
            assertEquals("/api/admin/agent/threads/t-existing/operations/$operationId", get.path)
            assertEquals("PUT", put.method)
            assertEquals("/api/admin/agent/threads/t-existing", put.path)
            val replayBody = put.body.readUtf8()
            assertTrue(replayBody.contains("\"operation_id\":\"$operationId\""))
            assertTrue(replayBody.contains("\"expected_version\":\"opaque:prior-revision\""))
            assertTrue(replayBody.contains("\"title\":\"Pending exact snapshot\""))
            assertTrue(replayBody.contains("\"text\":\"keep exactly\""))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun chatStreamUsesWorkerSessionRoutesAndReports503WithoutASecondRequest() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream; charset=utf-8")
                .setBody("""event: token
data: {"t":"Bonjour"}

event: done
data: {"reply":"Bonjour","thread_id":"t-android"}

"""),
        )
        server.enqueue(json("""{"success":false,"code":"no_key","error":"Clé Agent absente."}""").setResponseCode(503))
        server.start()
        try {
            val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
            val api = Retrofit.Builder()
                .baseUrl(server.url("/"))
                .client(OkHttpClient.Builder().addInterceptor { chain ->
                    chain.proceed(chain.request().newBuilder().header("Authorization", "Bearer test-session").build())
                }.build())
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(AtlasApi::class.java)
            val request = AssistChatRequest(
                message = "Question test",
                userMessage = "Question test",
                threadId = "t-android",
                responseLanguage = "fr",
            )

            val streamed = api.assistChatStream("fr", request)
            assertEquals(200, streamed.code())
            assertTrue(streamed.body()?.string()?.contains("event: done") == true)
            val chatRequest = server.takeRequest()
            assertEquals("POST", chatRequest.method)
            assertEquals("/api/assist/chat/stream", chatRequest.path)
            assertEquals("Bearer test-session", chatRequest.getHeader("Authorization"))
            assertEquals("fr", chatRequest.getHeader("Accept-Language"))
            assertEquals("text/event-stream", chatRequest.getHeader("Accept"))
            val payload = chatRequest.body.readUtf8()
            assertTrue(payload.contains("\"user_message\":\"Question test\""))
            assertTrue(payload.contains("\"thread_id\":\"t-android\""))
            assertTrue(payload.contains("\"response_language\":\"fr\""))

            val unavailable = api.assistChatStream("fr", request)
            assertEquals(503, unavailable.code())
            val raw = unavailable.errorBody()?.string().orEmpty()
            val error = moshi.adapter(ma.etherealmber.atlascommerce.core.net.ApiErrorPayload::class.java).fromJson(raw)!!
            assertEquals("no_key", error.code)
            assertEquals(
                "Atlas Agent n’est pas configuré sur le Worker. Clé Agent absente.",
                agentUnavailableMessage(error.code.orEmpty(), error.error),
            )
            assertEquals(2, server.requestCount)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun versionConflictIsReturnedAs409AndDoesNotChangeOpaqueCasPayload() = runBlocking {
        val server = MockWebServer()
        server.enqueue(json("""{"success":false,"code":"AGENT_THREAD_CONFLICT","error":"Cette conversation a été modifiée ailleurs."}""").setResponseCode(409))
        server.start()
        try {
            val moshi = Moshi.Builder()
                .add(ExplicitNullableString::class.java, ExplicitNullableStringJsonAdapter())
                .addLast(KotlinJsonAdapterFactory())
                .build()
            val api = Retrofit.Builder().baseUrl(server.url("/"))
                .client(OkHttpClient())
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build().create(AtlasApi::class.java)
            val error = runCatching {
                api.putAgentThread(
                    "t-existing",
                    PutAgentThreadRequest(
                        title = "Local edit retained",
                        messages = listOf(AgentThreadMessageDto("user", "private local text")),
                        expectedVersion = ExplicitNullableString("revision:abc/9"),
                    ),
                )
            }.exceptionOrNull()
            assertTrue(error is HttpException && (error as HttpException).code() == 409)
            val request = server.takeRequest()
            assertEquals("PUT", request.method)
            assertEquals("/api/admin/agent/threads/t-existing", request.path)
            assertTrue(request.body.readUtf8().contains("\"expected_version\":\"revision:abc/9\""))
            assertEquals(1, server.requestCount)
        } finally {
            server.shutdown()
        }
    }

    private fun json(body: String) = MockResponse()
        .setResponseCode(200)
        .setHeader("Content-Type", "application/json")
        .setBody(body)

}
