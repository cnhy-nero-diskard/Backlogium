package com.example.backlogium.data.repo

import android.app.Application
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.example.backlogium.domain.JevTokens
import com.example.backlogium.domain.JevUsage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

/** What is added up, for which key, and since when. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class JevUsageCounterTest {
    @get:Rule val folder = TemporaryFolder()

    private val keys = InMemoryJevKeyStore("first")
    private val time = TagTestTime()

    @Test fun repliesAtTheSameMomentAreAllCounted_andStillThereAfterARestart() {
        counting { counter ->
            List(200) { async(Dispatchers.Default) { counter.count("first", JevTokens(1_150, 43)) } }.awaitAll()
        }
        counting { counter ->
            val all = JevTokens(230_000, 8_600, since = time.now)
            assertEquals(JevUsage(all, all), counter.usage.first())
        }
    }

    @Test fun aNewKeyStartsAtZeroAndTheTotalGoesOn() = counting { counter ->
        assertEquals(JevUsage(), counter.usage.first())
        val start = time.now
        counter.count("first", JevTokens(1_000, 40))

        time.now += TagTestTime.DAY
        keys.key = "second"
        counter.startKey()
        assertEquals(
            JevUsage(JevTokens(0, 0, since = time.now), JevTokens(1_000, 40, since = start)), counter.usage.first(),
        )

        counter.count("second", JevTokens(500, 20))
        // Sent with the first key, but answered only after it was replaced.
        counter.count("first", JevTokens(100, 1))
        assertEquals(
            JevUsage(JevTokens(500, 20, since = time.now), JevTokens(1_600, 61, since = start)), counter.usage.first(),
        )
    }

    @Test fun aCancelledLookupStillCountsAReplyThatHasArrived() = counting { counter ->
        lateinit var job: Job
        job = launch {
            job.cancel()
            counter.count("first", JevTokens(1_000, 40))
        }
        job.join()
        assertEquals(1_000, counter.usage.first().allKeys.input)
    }

    @Test fun aFullDiskCostsTheCountAndNotTheAnswer() = runBlocking {
        val full = object : DataStore<Preferences> by InMemoryPreferences() {
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
                throw IOException("No space left on device")
        }
        val bed = JevUsageCounter(full, keys, time)
        bed.count("first", JevTokens(1_000, 40))
        bed.startKey()
        assertEquals(JevUsage(), bed.usage.first())
    }

    /** With the kind of file that the app uses. */
    private fun counting(test: suspend CoroutineScope.(JevUsageCounter) -> Unit) = runBlocking {
        val writer = Job()
        val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + writer)) {
            folder.root.resolve("jev_usage.preferences_pb")
        }
        test(JevUsageCounter(store, keys, time))
        writer.cancelAndJoin()
    }
}
