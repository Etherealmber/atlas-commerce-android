package ma.etherealmber.atlascommerce.data.repo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import ma.etherealmber.atlascommerce.core.AppLanguage
import ma.etherealmber.atlascommerce.core.net.ApiResult
import ma.etherealmber.atlascommerce.data.model.AssistChatResponseDto
import ma.etherealmber.atlascommerce.data.model.AssistToolTraceDto
import com.squareup.moshi.Moshi
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.FilterInputStream

class AssistSseFrameParserTest {

    @Test
    fun `parses direct json data frames and ignores unknown fields and events`() {
        val frames = mutableListOf<AssistSseFrame>()
        val parser = AssistSseFrameParser { frames.add(it); Unit }

        parser.accept("event: token")
        parser.accept("data: {")
        parser.accept("data: \"t\":\"Bonjour vous\"")
        parser.accept("data: }")
        parser.accept("")
        parser.accept("event: tool")
        parser.accept("data: {\"name\":\"inventory.read\",\"ok\":true}")
        parser.accept("")
        parser.accept("event: future_extension")
        parser.accept("data: {\"future\":true}")
        parser.accept("")
        parser.accept(": keep-alive")
        parser.accept("id: 9")
        parser.accept("retry: 1000")
        parser.accept("event: done")
        parser.accept("data: {\"reply\":\"Bonjour vous\"}")
        parser.accept("")
        parser.accept("event: error")
        parser.accept("data: {\"code\":\"QUOTA\",\"error\":\"Quota reached\"}")
        parser.accept("")
        parser.finish()

        assertEquals(listOf("token", "tool", "future_extension", "done", "error"), frames.map { it.event })
        assertEquals("{\n\"t\":\"Bonjour vous\"\n}", frames[0].data)
        assertEquals("{\"name\":\"inventory.read\",\"ok\":true}", frames[1].data)
        assertEquals("{\"reply\":\"Bonjour vous\"}", frames[3].data)
        assertEquals("{\"code\":\"QUOTA\",\"error\":\"Quota reached\"}", frames[4].data)
    }

    @Test
    fun `worker tool SSE payload retains data and proposal fields`() {
        val json = """{"name":"inventory.read","ok":true,"data":{"stock":9},"proposal":{"proposal_id":"p-1","delta":2}}"""
        val trace = Moshi.Builder().build().adapter(AssistToolTraceDto::class.java).fromJson(json)!!

        assertEquals("inventory.read", trace.name)
        assertEquals(9.0, (trace.data as Map<*, *>)["stock"] as Double, 0.0)
        assertEquals("p-1", trace.proposal?.proposalId)
        assertEquals(2.0, trace.proposal?.delta ?: 0.0, 0.0)
    }

    @Test
    fun `stream errors and missing done are failures rather than completed replies`() {
        val final = AssistChatResponseDto(reply = "authoritative")
        assertEquals(ApiResult.Success(final), finishAssistSse(final, null))
        assertEquals(
            "QUOTA",
            (finishAssistSse(final, ApiResult.Failure("QUOTA", "Quota reached")) as ApiResult.Failure).code,
        )
        val incomplete = finishAssistSse(null, null, AppLanguage.ENGLISH) as ApiResult.Failure
        assertEquals("STREAM_INCOMPLETE", incomplete.code)
        assertEquals(
            "The Atlas Agent reply was not confirmed. Tools may already have run.",
            incomplete.message,
        )

        val moshi = Moshi.Builder().build()
        val validDone = parseAssistDoneFrame("{\"reply\":\"authoritative\"}", moshi, AppLanguage.ENGLISH)
        assertEquals(ApiResult.Success(AssistChatResponseDto(reply = "authoritative")), validDone)
        listOf("{}", "{\"reply\":\"\"}", "{\"reply\":\"  \\t\\n\"}").forEach { payload ->
            val malformedDone = parseAssistDoneFrame(payload, moshi, AppLanguage.ENGLISH) as ApiResult.Failure
            assertEquals("INVALID_DONE", malformedDone.code)
            assertEquals("The Atlas Agent reply was not confirmed. Tools may already have run.", malformedDone.message)
        }
        assertEquals(
            "INVALID_DONE",
            (finishAssistSse(AssistChatResponseDto(), null, AppLanguage.ENGLISH) as ApiResult.Failure).code,
        )
    }

    @Test
    fun `tokens followed by an error frame remain a failure and discard raw error text`() {
        val frames = mutableListOf<AssistSseFrame>()
        val parser = AssistSseFrameParser { frames.add(it); Unit }
        listOf(
            "event: token",
            "data: {\"t\":\"partial\"}",
            "",
            "event: error",
            "data: {\"code\":\"STREAM_ERROR\",\"error\":\"SYNTHETIC_PROVIDER_RESPONSE\"}",
            "",
        ).forEach(parser::accept)
        parser.finish()

        var streamed = ""
        var completed: AssistChatResponseDto? = null
        var failure: ApiResult.Failure? = null
        frames.forEach { frame ->
            when (frame.event) {
                "token" -> streamed += frame.data.substringAfter("\"t\":\"").substringBefore('"')
                "done" -> completed = Moshi.Builder().build().adapter(AssistChatResponseDto::class.java).fromJson(frame.data)
                "error" -> {
                    val code = Regex("\"code\":\"([^\"]+)\"")
                        .find(frame.data)?.groupValues?.getOrNull(1)
                    failure = ApiResult.Failure(
                        safeAssistStreamCode(code),
                        assistStreamFailureMessage(AppLanguage.ENGLISH, code),
                    )
                }
            }
        }

        val result = finishAssistSse(completed, failure)
        assertEquals("partial", streamed)
        assertTrue(result is ApiResult.Failure)
        assertEquals("STREAM_ERROR", (result as ApiResult.Failure).code)
        assertFalse((result as ApiResult.Failure).message.contains("SYNTHETIC_PROVIDER_RESPONSE"))
    }

    @Test
    fun `utf8 characters split across socket reads survive decoding and eof drops unfinished frame`() {
        val wire = "event: token\ndata: {\"t\":\"été 東京 مرحبا\"}\n\n" +
            "event: done\ndata: {\"reply\":\"must not be dispatched without frame terminator\"}"
        val bytes = wire.toByteArray(Charsets.UTF_8)
        val oneByteReads = object : FilterInputStream(ByteArrayInputStream(bytes)) {
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
                super.read(buffer, offset, minOf(length, 1))
        }
        val frames = mutableListOf<AssistSseFrame>()
        val parser = AssistSseFrameParser { frames.add(it); Unit }
        oneByteReads.bufferedReader(Charsets.UTF_8).use { reader ->
            while (true) {
                val line = reader.readLine() ?: break
                parser.accept(line)
            }
            parser.finish()
        }

        assertEquals(1, frames.size)
        assertEquals("token", frames.single().event)
        assertTrue(frames.single().data.contains("été 東京 مرحبا"))
    }
}
