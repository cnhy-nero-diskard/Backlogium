package com.example.backlogium.data.repo

import com.example.backlogium.data.remote.JevApi
import com.example.backlogium.data.remote.dto.JevQuestionDto
import com.example.backlogium.data.remote.dto.JevRequest
import com.example.backlogium.data.remote.dto.JevResponse
import com.example.backlogium.domain.JevTokens
import com.example.backlogium.domain.TimeProvider
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.Headers
import java.io.IOException
import javax.inject.Inject

/** Jev's answer for one game, kept as given. [JevTagRules] decides later which tags it means. */
@Serializable
data class JevAnswer(
    val model: String,
    /** The [JevTagQuestions.VERSION] that was asked. */
    val questions: Int,
    /** How likely the answer to each question is yes, by question id. */
    val probabilities: Map<String, Double>,
)

/** What came of asking about one game. */
sealed interface JevReply {
    data class Answered(val answer: JevAnswer) : JevReply

    /** TypeSafe refused this request as invalid, or its answer was incomplete. */
    data object Unusable : JevReply

    data object KeyRejected : JevReply

    /** Any other refusal, for example because the player's credit is used up. */
    data object Refused : JevReply

    /** Too many requests, trouble at TypeSafe, or no reply. Worth another attempt later. */
    data class Unavailable(val isRateLimit: Boolean = false, val retryAfterMillis: Long? = null) : JevReply
}

/** Asks Jev all [JevTagQuestions] about one game. The player's TypeSafe credit pays for it. */
class JevTagDataSource @Inject constructor(
    private val api: JevApi,
    private val usage: JevUsageCounter,
    private val time: TimeProvider,
) {
    /** Error texts are dropped unread, because one could repeat the key. */
    suspend fun ask(key: String, name: String, description: String): JevReply {
        val response = try {
            api.ask(jevAuthorization(key), request(name, description))
        } catch (_: IOException) {
            return JevReply.Unavailable()
        } catch (_: SerializationException) {
            // The request succeeded and may have been charged, so it counts as an incomplete answer.
            return JevReply.Unusable
        }
        // Counted first, because the tokens are used up whatever becomes of the answer.
        response.body()?.usage?.let { usage.count(key, JevTokens(it.inputTokens ?: 0, it.outputTokens ?: 0)) }
        return when (val status = response.code()) {
            in 200..299 -> response.body()?.completeAnswer()?.let(JevReply::Answered) ?: JevReply.Unusable
            400, 413, 422 -> JevReply.Unusable
            401 -> JevReply.KeyRejected
            408, 429, in 500..599 -> JevReply.Unavailable(
                isRateLimit = status == 429, retryAfterMillis = retryAfterMillis(response.headers()),
            )
            else -> JevReply.Refused
        }
    }

    private fun request(name: String, description: String) = JevRequest(
        model = JevTagQuestions.MODEL,
        state = JevTagQuestions.state(name, description),
        questions = JevTagQuestions.all.associate {
            it.id to JevQuestionDto(JevQuestionDto.YES_OR_NO, it.question)
        },
    )

    /** Null unless every question has a probability. */
    private fun JevResponse.completeAnswer(): JevAnswer? {
        val probabilities = JevTagQuestions.all.associate { question ->
            question.id to (answers[question.id]?.noul?.takeIf { it in 0.0..1.0 } ?: return null)
        }
        return JevAnswer(model ?: JevTagQuestions.MODEL, JevTagQuestions.VERSION, probabilities)
    }

    /** The header holds seconds or a date. */
    private fun retryAfterMillis(headers: Headers): Long? {
        val wait = headers[RETRY_AFTER]?.trim()?.toDoubleOrNull()?.let { (it * 1000).toLong() }
            ?: headers.getDate(RETRY_AFTER)?.let { it.time - time.nowMillis() }
        return wait?.coerceAtLeast(0)
    }

    private companion object {
        const val RETRY_AFTER = "Retry-After"
    }
}

internal object JevAnswerCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun encode(answer: JevAnswer): String = json.encodeToString(JevAnswer.serializer(), answer)

    fun decodeOrNull(text: String): JevAnswer? = try {
        json.decodeFromString(JevAnswer.serializer(), text)
    } catch (_: IllegalArgumentException) {
        // Includes SerializationException.
        null
    }
}
