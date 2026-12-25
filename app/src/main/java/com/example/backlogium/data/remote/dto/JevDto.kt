package com.example.backlogium.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Body of `POST /v1/systemone`. No field has a default, because defaults would not be sent. */
@Serializable
data class JevRequest(
    val model: String,
    val state: String,
    val questions: Map<String, JevQuestionDto>,
)

@Serializable
data class JevQuestionDto(val type: String, val instructions: String) {
    companion object {
        /** A yes-or-no question. TypeSafe answers with the probability of a yes. */
        const val YES_OR_NO = "noul"
    }
}

/** [answers] uses the same ids as the questions. */
@Serializable
data class JevResponse(
    val model: String? = null,
    val answers: Map<String, JevAnswerDto> = emptyMap(),
    val usage: JevUsageDto? = null,
)

@Serializable
data class JevAnswerDto(val noul: Double? = null)

/** The tokens that one request used. TypeSafe charges for the input and not for the output. */
@Serializable
data class JevUsageDto(
    @SerialName("input_tokens") val inputTokens: Long? = null,
    @SerialName("output_tokens") val outputTokens: Long? = null,
)
