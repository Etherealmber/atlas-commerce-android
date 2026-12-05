package ma.etherealmber.atlascommerce.data.repo

import com.squareup.moshi.Moshi
import ma.etherealmber.atlascommerce.core.AppLanguage
import ma.etherealmber.atlascommerce.core.net.ApiResult
import ma.etherealmber.atlascommerce.data.model.AssistChatResponseDto
import java.util.Locale

/** One complete Server-Sent Event frame, with multiple `data:` lines joined per SSE rules. */
internal data class AssistSseFrame(val event: String, val data: String)

/**
 * Line-level SSE framing. The UTF-8 reader belongs to the caller so multibyte characters split
 * across socket reads are decoded before reaching this parser.
 */
internal class AssistSseFrameParser(
    private val onFrame: (AssistSseFrame) -> Unit,
) {
    private var eventName = ""
    private val dataLines = mutableListOf<String>()

    fun accept(line: String) {
        if (line.isEmpty()) {
            dispatch()
            return
        }
        if (line.startsWith(':')) return // SSE comment / keep-alive

        val colon = line.indexOf(':')
        val field = if (colon < 0) line else line.substring(0, colon)
        var value = if (colon < 0) "" else line.substring(colon + 1)
        if (value.startsWith(' ')) value = value.substring(1)

        when (field) {
            "event" -> eventName = value
            "data" -> dataLines += value
            // id, retry, and future extension fields are intentionally ignored.
        }
    }

    /** SSE discards an unfinished frame at EOF; only a blank line commits a frame. */
    fun finish() {
        eventName = ""
        dataLines.clear()
    }

    private fun dispatch() {
        if (dataLines.isNotEmpty()) onFrame(AssistSseFrame(eventName, dataLines.joinToString("\n")))
        eventName = ""
        dataLines.clear()
    }
}

internal fun safeAssistStreamCode(code: String?, fallback: String = "STREAM_ERROR"): String =
    code?.trim()
        ?.uppercase(Locale.ROOT)
        ?.takeIf { it.matches(Regex("[A-Z0-9_]{1,64}")) }
        ?: fallback

/** Error bodies can contain provider/user data; the UI receives only safe, localized copy. */
internal fun assistStreamFailureMessage(
    language: AppLanguage,
    code: String? = null,
    httpStatus: Int? = null,
): String {
    val safeCode = safeAssistStreamCode(code)
    val kind = when {
        httpStatus == 503 -> "unavailable"
        safeCode == "AGENT_QUOTA" || safeCode == "AGENT_QUOTA_UNAVAILABLE" -> "quota"
        else -> "incomplete"
    }
    return when (language) {
        AppLanguage.FRENCH -> when (kind) {
            "unavailable" -> "Atlas Agent est temporairement indisponible (503). Vous pouvez décider de réessayer."
            "quota" -> "Le quota Atlas Agent a empêché la confirmation de la réponse."
            else -> "La réponse Atlas Agent n’a pas été confirmée. Des outils peuvent déjà avoir été exécutés."
        }
        AppLanguage.ENGLISH -> when (kind) {
            "unavailable" -> "Atlas Agent is temporarily unavailable (503). You can choose whether to try again."
            "quota" -> "The Atlas Agent quota prevented confirmation of this reply."
            else -> "The Atlas Agent reply was not confirmed. Tools may already have run."
        }
        AppLanguage.ARABIC -> when (kind) {
            "unavailable" -> "مساعد Atlas غير متاح مؤقتاً (503). يمكنك اختيار ما إذا كنت تريد إعادة المحاولة."
            "quota" -> "منعت حصة مساعد Atlas تأكيد هذا الرد."
            else -> "لم يتم تأكيد رد مساعد Atlas. ربما تم تشغيل الأدوات بالفعل."
        }
    }
}

internal fun parseAssistDoneFrame(
    data: String,
    moshi: Moshi,
    language: AppLanguage,
): ApiResult<AssistChatResponseDto> {
    val response = runCatching {
        moshi.adapter(AssistChatResponseDto::class.java).fromJson(data)
    }.getOrNull()
    return if (response == null || response.reply.isBlank()) {
        ApiResult.Failure("INVALID_DONE", assistStreamFailureMessage(language, "INVALID_DONE"))
    } else {
        ApiResult.Success(response)
    }
}

internal fun finishAssistSse(
    completed: AssistChatResponseDto?,
    failure: ApiResult.Failure?,
    language: AppLanguage = AppLanguage.FRENCH,
): ApiResult<AssistChatResponseDto> = when {
    failure != null -> failure
    completed != null && completed.reply.isNotBlank() -> ApiResult.Success(completed)
    completed != null -> ApiResult.Failure(
        "INVALID_DONE",
        assistStreamFailureMessage(language, "INVALID_DONE"),
    )
    else -> ApiResult.Failure(
        "STREAM_INCOMPLETE",
        assistStreamFailureMessage(language, "STREAM_INCOMPLETE"),
    )
}
