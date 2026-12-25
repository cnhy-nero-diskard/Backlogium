package com.example.backlogium.data.repo

import com.example.backlogium.data.repo.JevTestAnswers.answerJson
import com.example.backlogium.domain.GameTag
import com.example.backlogium.domain.JevTokens
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** One question to Jev: what is sent, what counts as an answer, and which tags an answer means. */
@RunWith(RobolectricTestRunner::class)
class JevTagDataSourceTest {
    @get:Rule val server = MockWebServer()

    private val time = TagTestTime()
    private val usage = JevUsageCounter(InMemoryPreferences(), InMemoryJevKeyStore("key"), time)
    private val jev by lazy { JevTagDataSource(jevApi(server), usage, time) }

    @Test fun theListHasFortyThreeQuestionsWithTheirOwnIds() {
        assertEquals(43, JevTagQuestions.all.size)
        assertEquals(43, JevTagQuestions.all.map { it.id }.toSet().size)
        assertEquals(43, JevTagQuestions.all.map { it.label }.toSet().size)
        assertTrue(JevTagQuestions.all.all { it.question.endsWith("?") })
    }

    @Test fun aRequestHoldsTheGamesNameItsDescriptionAndTheQuestions() = runBlocking {
        server.enqueue(MockResponse().setBody(answerJson()))

        jev.ask("the-key", "Half-Life", "Named Game of the Year by over 50 publications.")

        val request = server.takeRequest()
        assertEquals("POST /v1/systemone", "${request.method} ${request.path}")
        assertEquals("Bearer the-key", request.getHeader("Authorization"))
        val questions = JevTagQuestions.all.joinToString(",") {
            """"${it.id}":{"type":"noul","instructions":"${it.question}"}"""
        }
        val expected = """{"model":"jev-1.16.0",""" +
            """"state":"Game: Half-Life\nStore description: Named Game of the Year by over 50 publications.",""" +
            """"questions":{$questions}}"""
        val body = request.body.readUtf8()
        assertEquals(Json.parseToJsonElement(expected), Json.parseToJsonElement(body))
        assertTrue(""""first_person":{"type":"noul","instructions":"Is this game mainly played from a first-person view?"}""" in body)
    }

    @Test fun seventyPercentIsTheLineAndTheSurestTagsComeFirst() = runBlocking {
        val probabilities = mapOf("open_world" to 0.69, "puzzle" to 0.70, "horror" to 0.98, "space" to 0.7001)
        server.enqueue(MockResponse().setBody(answerJson(probabilities)))

        val answer = (jev.ask("key", "Portal", "Think with portals.") as JevReply.Answered).answer

        assertEquals("jev-1.16.0", answer.model)
        assertEquals(JevTagQuestions.VERSION, answer.questions)
        // The weak answer is saved too, so that the line can move without another charge.
        assertEquals(0.69, answer.probabilities.getValue("open_world"), 0.0)
        assertEquals(43, answer.probabilities.size)
        assertEquals(
            listOf(GameTag("horror", "Horror"), GameTag("space", "Space"), GameTag("puzzle", "Puzzle")),
            JevTagRules.reported(checkNotNull(JevAnswerCodec.decodeOrNull(JevAnswerCodec.encode(answer)))),
        )
    }

    @Test fun anIncompleteAnswerIsNotUsable() = runBlocking {
        val complete = JevTagQuestions.all.associate { it.id to "0.9" }
        val bodies = listOf(
            answerBody(complete - "hand_drawn"),
            answerBody(complete + ("war" to "null")),
            answerBody(complete + ("war" to "1.2")),
            """{"model":"jev-1.16.0"}""",
            "<html>",
            "",
        )
        for (body in bodies) {
            server.enqueue(MockResponse().setBody(body))
            assertEquals(body.take(40), JevReply.Unusable, jev.ask("key", "Name", "Text"))
        }
        // The same answer with every question in it is fine, also with one that the app did not ask.
        server.enqueue(MockResponse().setBody(answerBody(complete + ("new_question" to "0.9"))))
        val answer = (jev.ask("key", "Name", "Text") as JevReply.Answered).answer
        assertEquals(complete.keys, answer.probabilities.keys)
    }

    @Test fun tokensAreCountedForEveryReplyThatReportsThem() = runBlocking {
        val complete = JevTagQuestions.all.associate { it.id to "0.9" }
        for (body in listOf(
            answerJson(),
            // Incomplete, but charged all the same.
            answerBody(complete - "hand_drawn"),
            // No report, so there is nothing to add.
            """{"model":"jev-1.16.0"}""", "<html>", "",
        )) {
            server.enqueue(MockResponse().setBody(body))
            jev.ask("key", "Name", "Text")
        }
        for (status in listOf(401, 402, 422, 429, 500)) {
            server.enqueue(MockResponse().setResponseCode(status).setBody("""{"usage":{"input_tokens":9}}"""))
            jev.ask("key", "Name", "Text")
        }
        assertEquals(JevTokens(2_300, 43, since = time.now), usage.usage.first().allKeys)
    }

    @Test fun repliesAreToldApartByWhatHasToHappenNext() = runBlocking {
        val expected = mapOf(
            400 to JevReply.Unusable, 413 to JevReply.Unusable, 422 to JevReply.Unusable,
            401 to JevReply.KeyRejected,
            402 to JevReply.Refused, 403 to JevReply.Refused, 404 to JevReply.Refused,
            429 to JevReply.Unavailable(isRateLimit = true),
            500 to JevReply.Unavailable(), 503 to JevReply.Unavailable(), 529 to JevReply.Unavailable(),
        )
        for ((status, reply) in expected) {
            server.enqueue(MockResponse().setResponseCode(status).setBody("""{"error":"key"}"""))
            assertEquals("HTTP $status", reply, jev.ask("key", "Name", "Text"))
        }
        server.shutdown()
        assertEquals(JevReply.Unavailable(), jev.ask("key", "Name", "Text"))
    }

    @Test fun aConnectionLostHalfwayIsNoReply() = runBlocking {
        server.enqueue(MockResponse().setBody(answerJson()).setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY))
        assertEquals(JevReply.Unavailable(), jev.ask("key", "Name", "Text"))
    }

    @Test fun theRequestedWaitIsReadAsSecondsOrAsADate() = runBlocking {
        time.now = 1_800_000_000_000
        val waits = mapOf(
            "7" to 7_000L, "0.5" to 500L, "0" to 0L, "-3" to 0L, "soon" to null,
            "Fri, 15 Jan 2027 08:01:00 GMT" to 60_000L, "Fri, 15 Jan 2027 07:00:00 GMT" to 0L,
        )
        for ((header, wait) in waits) {
            server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", header))
            assertEquals(header, JevReply.Unavailable(true, wait), jev.ask("key", "Name", "Text"))
        }
    }

    @Test fun anUnreadableSavedAnswerIsNoAnswer() {
        assertNull(JevAnswerCodec.decodeOrNull("{}"))
        assertNull(JevAnswerCodec.decodeOrNull("not json"))
    }

    private fun answerBody(values: Map<String, String>): String =
        """{"model":"jev-1.16.0","answers":{${values.entries.joinToString(",") { (id, value) ->
            """"$id":{"type":"noul","noul":$value}"""
        }}},"usage":{"input_tokens":1150}}""".also { if ("null" !in it) Json.parseToJsonElement(it).jsonObject }
}
