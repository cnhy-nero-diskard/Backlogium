package com.example.backlogium.data.agent

import com.example.backlogium.data.repo.LiveStatus
import com.example.backlogium.data.repo.PresenceCheck
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LaunchPresenceObserverTest {
    @Test
    fun checksImmediatelyAndEveryTenSecondsUntilTwoMinuteDeadline() = runTest {
        val f = Fixture(this)
        val result = async { f.observer.observe(42, 0) }
        runCurrent()
        assertEquals(listOf(0L), f.checks)
        advanceTimeBy(120_000)
        runCurrent()
        assertEquals((0L until 120_000L step 10_000).toList(), f.checks)
        assertEquals(LaunchPresence.NO_MATCH, result.await())
        f.response = { PresenceCheck(LiveStatus(), f.now, "1", 42) }
        advanceTimeBy(30_000)
        assertEquals(LaunchPresence.NO_MATCH, result.await())
        assertEquals(12, f.checks.size)
    }

    @Test
    fun onlyFreshEvidenceForTheAccountCanMatchAndTransientErrorsCanRecover() = runTest {
        val f = Fixture(this)
        advanceTimeBy(1_000)
        f.response = {
            when (f.checks.size) {
                1 -> PresenceCheck(LiveStatus(), 999, "1", 42)
                2 -> PresenceCheck(LiveStatus(), f.now, "2", 42)
                3 -> throw java.io.IOException("transient")
                else -> PresenceCheck(LiveStatus(), f.now, "1", 42)
            }
        }
        val result = async { f.observer.observe(42, 1_000) }
        advanceTimeBy(30_000)
        assertFalse(result.isCompleted)
        runCurrent()
        assertEquals(LaunchPresence.MATCH, result.await())
        assertEquals(listOf(1_000L, 11_000L, 21_000L, 31_000L), f.checks)
    }

    @Test
    fun backgroundsAndResumesOnlyWithinOriginalWindowAndCancelsAnInFlightCheck() = runTest {
        val f = Fixture(this)
        val gate = CompletableDeferred<Unit>()
        f.response = {
            gate.await()
            PresenceCheck(LiveStatus(), f.now, "1", 42)
        }
        val result = async { f.observer.observe(42, 0) }
        runCurrent()
        f.visible.value = false
        runCurrent()
        gate.complete(Unit)
        advanceTimeBy(75_000)
        assertFalse(result.isCompleted)
        assertEquals(listOf(0L), f.checks)
        f.response = { PresenceCheck(LiveStatus(), f.now, "1") }
        f.visible.value = true
        runCurrent()
        assertEquals(listOf(0L, 75_000L), f.checks)
        f.visible.value = false
        advanceTimeBy(45_000)
        runCurrent()
        assertEquals(LaunchPresence.NO_MATCH, result.await())
        f.visible.value = true
        runCurrent()
        assertEquals(2, f.checks.size)
    }

    @Test
    fun distinguishesOfflineMissingCredentialsAndUnavailablePresence() = runTest {
        val f = Fixture(this)
        f.online = false
        assertEquals(LaunchPresence.NO_INTERNET, f.observer.observe(42, f.now))
        f.online = true
        f.account = null
        assertEquals(LaunchPresence.UNAVAILABLE, f.observer.observe(42, f.now))
        assertEquals(emptyList<Long>(), f.checks)
        f.account = "1"
        f.response = { PresenceCheck(LiveStatus(), f.now) }
        assertEquals(LaunchPresence.UNAVAILABLE, f.observer.observe(42, f.now))
        assertEquals(12, f.checks.size)
    }

    @Test
    fun accountReplacementDuringFetchCannotResolveTheAttempt() = runTest {
        val f = Fixture(this)
        f.response = {
            f.account = "2"
            PresenceCheck(LiveStatus(), f.now, "1", 42)
        }
        assertEquals(LaunchPresence.UNAVAILABLE, f.observer.observe(42, f.now))
        assertEquals(1, f.checks.size)
    }

    @Test
    fun elapsedTimeSpentAsleepSettlesImmediatelyOnReturn() = runTest {
        val f = Fixture(this)
        val result = async { f.observer.observe(42, f.now) }
        runCurrent()
        f.visible.value = false
        runCurrent()
        f.sleepMillis = 180_000
        f.visible.value = true
        runCurrent()
        assertEquals(true, result.isCompleted)
        assertEquals(LaunchPresence.NO_MATCH, result.await())
        assertEquals(listOf(0L), f.checks)
    }

    private class Fixture(scope: TestScope) {
        private val scheduler = scope.testScheduler
        var sleepMillis = 0L
        val now get() = scheduler.currentTime + sleepMillis
        val visible = MutableStateFlow(true)
        val checks = mutableListOf<Long>()
        var online = true
        var account: String? = "1"
        var response: suspend () -> PresenceCheck = { PresenceCheck(LiveStatus(), now, "1") }
        val observer = LaunchPresenceObserver(
            elapsed = { now },
            foreground = { visible },
            online = { online },
            account = { account },
            check = {
                checks += now
                response()
            },
        )
    }
}
