package com.example.backlogium.data.repo

import android.app.Application
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.backlogium.data.local.BacklogiumDatabase
import com.example.backlogium.domain.JevTokens
import com.example.backlogium.domain.TagSource
import com.example.backlogium.test.SettingsDataStoreRule
import com.example.backlogium.work.TagEnrichmentScheduler
import com.example.backlogium.work.TagEnrichmentWorker
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog
import java.io.IOException
import java.security.InvalidKeyException

/** Connecting, replacing the key and disconnecting. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class JevRepositoryTest {
    @get:Rule val settingsFile = SettingsDataStoreRule()
    @get:Rule val server = MockWebServer()

    private val context = RuntimeEnvironment.getApplication()
    private val settings = settingsFile.create()
    private val keys = InMemoryJevKeyStore()
    private val usage = JevUsageCounter(InMemoryPreferences(), keys, TagTestTime())
    private lateinit var db: BacklogiumDatabase
    private lateinit var tags: GameTagRepository
    private lateinit var jev: JevRepository

    @Before fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        db = tagTestDatabase()
        tags = GameTagRepository(db.gameTagCacheDao(), settings, TagEnrichmentScheduler(context))
        jev = JevRepository(keys, jevApi(server), db.gameTagCacheDao(), tags, usage, TagTestTime())
    }

    @After fun tearDown() {
        db.close()
        WorkManagerTestInitHelper.closeWorkDatabase()
    }

    @Test fun anAcceptedKeyIsSavedAndShownMasked() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"data":[{"id":"jev-latest"}]}"""))
        assertNull(jev.maskedKey.first())

        assertEquals(JevKeyCheck.ACCEPTED, jev.connect("  $KEY\n"))

        assertEquals(KEY, keys.key)
        val shown = checkNotNull(jev.maskedKey.first())
        assertTrue(shown.endsWith(KEY.takeLast(4)))
        assertFalse(KEY.leaksInto(shown))

        // The check says nothing about the library, and connecting alone chooses no source.
        val request = server.takeRequest()
        assertEquals("GET /v1/models", "${request.method} ${request.path}")
        assertEquals("Bearer $KEY", request.getHeader("Authorization"))
        assertEquals(0, request.bodySize)
        assertEquals(1, server.requestCount)
        assertEquals(TagSource.OFF, tags.source.first())
    }

    @Test fun aRejectedKeyIsNotSaved_andARejectedReplacementKeepsTheEarlierKey() = runBlocking {
        for (status in listOf(401, 403)) {
            server.enqueue(MockResponse().setResponseCode(status).setBody("""{"error":"invalid key $KEY"}"""))
            assertEquals(JevKeyCheck.REJECTED, jev.connect(KEY))
            assertNull(keys.key)
        }

        keys.key = "the-earlier-key"
        server.enqueue(MockResponse().setResponseCode(401))
        assertEquals(JevKeyCheck.REJECTED, jev.connect(KEY))
        assertEquals("the-earlier-key", keys.key)

        server.enqueue(MockResponse())
        assertEquals(JevKeyCheck.ACCEPTED, jev.connect(KEY))
        assertEquals(KEY, keys.key)
    }

    @Test fun aCheckThatCannotBeCompletedDoesNotBlameTheKey() = runBlocking {
        keys.key = "the-earlier-key"
        for (status in listOf(429, 500, 529)) {
            server.enqueue(MockResponse().setResponseCode(status))
            assertEquals(JevKeyCheck.UNREACHABLE, jev.connect(KEY))
        }
        server.shutdown()
        assertEquals(JevKeyCheck.UNREACHABLE, jev.connect(KEY))
        assertEquals("the-earlier-key", keys.key)
    }

    @Test fun anAcceptedKeyThatCannotBeSavedIsReported_andTheEarlierOneStays() = runBlocking {
        for (failure in listOf(InvalidKeyException("Keystore operation failed"), IOException("disk full"))) {
            for (earlier in listOf(null, "the-earlier-key")) {
                keys.key = earlier
                keys.writeFailure = failure
                server.enqueue(MockResponse())
                assertEquals(JevKeyCheck.NOT_SAVED, jev.connect(KEY))
                assertEquals(earlier, keys.key)
                assertEquals(earlier?.takeLast(4), jev.maskedKey.first()?.takeLast(4))
            }
        }
        keys.writeFailure = null
        server.enqueue(MockResponse())
        assertEquals(JevKeyCheck.ACCEPTED, jev.connect(KEY))
    }

    @Test fun onlyAnotherSavedKeyStartsItsOwnTokenCount() = runBlocking {
        suspend fun tokens() = jev.usage.first().let { it.currentKey.input to it.allKeys.input }
        repeat(4) { server.enqueue(MockResponse()) }
        jev.connect("the-first-key")
        usage.count("the-first-key", JevTokens(1_000, 40))

        keys.writeFailure = InvalidKeyException()
        assertEquals(JevKeyCheck.NOT_SAVED, jev.connect(KEY))
        keys.writeFailure = null
        jev.connect("the-first-key")
        assertEquals(1_000L to 1_000L, tokens())

        jev.connect(KEY)
        assertEquals(0L to 1_000L, tokens())

        jev.disconnect()
        assertEquals(1_000, jev.usage.first().allKeys.input)
    }

    @Test fun textThatCannotBeAKeyIsRejectedWithoutARequest() = runBlocking {
        for (text in listOf("", "   ", "two words", "line\nbreak", "schlüssel")) {
            assertEquals(JevKeyCheck.REJECTED, jev.connect(text))
        }
        assertEquals(0, server.requestCount)
        assertNull(keys.key)
    }

    @Test fun requestLogsContainNoPartOfTheKey() = runBlocking {
        ShadowLog.clear()
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":"invalid key $KEY"}"""))
        jev.connect(KEY)
        server.enqueue(MockResponse())
        jev.connect(KEY)
        server.shutdown()
        jev.connect(KEY)

        val logged = ShadowLog.getLogs().map { "${it.tag} ${it.msg} ${it.throwable}" }
        assertEquals(3, logged.count { "GET /v1/models" in it })
        assertFalse(KEY.leaksInto(logged.joinToString("\n")))
    }

    @Test fun disconnectingWhileInUseTurnsTagsOffAndRemovesTheKeyAndJevsAnswers() = runBlocking {
        connectWithSavedAnswers()
        tags.choose(TagSource.JEV)

        jev.disconnect()

        assertNull(keys.key)
        assertNull(jev.maskedKey.first())
        assertEquals(TagSource.OFF, tags.source.first())
        assertTrue(jobs().all { it.state == WorkInfo.State.CANCELLED })
        assertNull(db.gameTagCacheDao().find(TagSource.JEV.key, 1))
        assertNotNull(db.gameTagCacheDao().find(TagSource.STEAM.key, 1))
    }

    @Test fun disconnectingWhileSteamIsInUseLeavesSteamAlone() = runBlocking {
        connectWithSavedAnswers()
        tags.choose(TagSource.STEAM)
        val before = tags.tags.first()

        jev.disconnect()

        assertNull(keys.key)
        assertEquals(TagSource.STEAM, tags.source.first())
        assertEquals(WorkInfo.State.ENQUEUED, jobs().single().state)
        assertEquals(setOf(1L), before.keys)
        assertEquals(before, tags.tags.first())
        assertNull(db.gameTagCacheDao().find(TagSource.JEV.key, 1))
    }

    private suspend fun connectWithSavedAnswers() {
        keys.key = KEY
        db.gameDao().upsertAll(listOf(tagTestGame(1)))
        db.gameTagCacheDao().saveAnswer(TagSource.JEV.key, 1, "{}", 1)
        db.gameTagCacheDao().saveAnswer(TagSource.STEAM.key, 1, SteamTagCodec.encode(emptyList()), 1)
    }

    private fun jobs() =
        WorkManager.getInstance(context).getWorkInfosForUniqueWork(TagEnrichmentWorker.UNIQUE_WORK_NAME).get()

    private companion object {
        const val KEY = "ts-Q7wX2mV9kLr4ZpB8"
    }
}
