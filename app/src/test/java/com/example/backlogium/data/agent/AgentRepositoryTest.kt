package com.example.backlogium.data.agent

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AgentRepositoryTest {
    @Test
    fun failuresPreserveTheDatedReportAndACompleteEmptyReportReplacesIt() = runTest {
        val f = Fixture(this)
        f.pairAndRefresh()
        val initial = f.repository.state.value.report
        assertEquals(InstalledReport(f.pairings.saved!!.pairingId, 100, mapOf(42L to 1_024L)), initial)

        f.transport.helloFailure = AgentFailure.UNREACHABLE
        f.repository.refresh()
        assertEquals(AgentConnection.UNREACHABLE, f.repository.state.value.connection)
        assertEquals(initial, f.repository.state.value.report)

        f.transport.helloFailure = null
        f.transport.report = { throw AgentException(AgentFailure.REPORT_UNAVAILABLE) }
        f.repository.refresh()
        assertEquals(AgentConnection.REPORT_UNAVAILABLE, f.repository.state.value.connection)
        assertEquals(initial, f.repository.state.value.report)
        assertEquals(initial, f.reports.saved)

        f.now = 200
        f.transport.report = { emptyMap() }
        f.repository.refresh()
        assertEquals(initial!!.copy(confirmedAt = 200, games = emptyMap()), f.reports.saved)
        assertEquals(f.reports.saved, f.repository.state.value.report)
    }

    @Test
    fun authenticationFailureCanRecoverWithoutPairingAgain() = runTest {
        val f = Fixture(this)
        f.pairAndRefresh()
        val pairing = f.pairings.saved
        val report = f.reports.saved

        f.transport.helloFailure = AgentFailure.AUTHENTICATION_FAILED
        f.repository.refresh()
        assertEquals(AgentConnection.AUTHENTICATION_FAILED, f.repository.state.value.connection)
        assertSame(pairing, f.pairings.saved)
        assertEquals(report, f.reports.saved)

        f.transport.helloFailure = null
        f.repository.refresh()
        assertEquals(AgentConnection.CONNECTED, f.repository.state.value.connection)
        assertSame(pairing, f.pairings.saved)
    }

    @Test
    fun aDelayedRefreshCannotRestoreAnUnpairedReportOrReplaceANewPairingsReport() = runTest {
        for (replace in listOf(false, true)) {
            val f = Fixture(this)
            val starting = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            f.transport.report = {
                starting.complete(Unit)
                withContext(NonCancellable) { release.await() }
                mapOf(99L to 500L)
            }
            f.repository.pair(VerifiedDesktop(AgentAddress("192.0.2.1"), "a".repeat(64)), "123456")
            runCurrent()
            starting.await()
            val previousId = f.pairings.saved!!.pairingId

            f.repository.unpair()
            assertNull(f.pairings.saved)
            assertNull(f.reports.saved)
            assertNull(f.repository.state.value.desktop)
            if (replace) {
                f.transport.report = { emptyMap() }
                f.pairAndRefresh()
                assertNotEquals(previousId, f.pairings.saved!!.pairingId)
            }
            val expected = f.reports.saved
            release.complete(Unit)
            runCurrent()
            assertEquals(expected, f.reports.saved)
            assertEquals(expected, f.repository.state.value.report)
        }
    }

    @Test
    fun canceledPairingStillCommitsAndFetchesItsFirstReportInTheRepositoryScope() = runTest {
        val f = Fixture(this)
        f.pairAndRefresh()
        val previous = f.pairings.saved!!
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val response = PairResponse("a".repeat(64), "Replacement PC", 1, "c".repeat(64))
        f.transport.pairRequest = { _, _ ->
            started.complete(Unit)
            release.await()
            response
        }

        val pairing = launch {
            f.repository.pair(VerifiedDesktop(AgentAddress("192.0.2.2"), "a".repeat(64)), "654321")
        }
        started.await()
        pairing.cancel()
        release.complete(Unit)
        pairing.join()

        assertNotEquals(previous.pairingId, f.pairings.saved!!.pairingId)
        assertEquals(response.secret, f.pairings.saved!!.secret)
        assertEquals("Replacement PC", f.repository.state.value.desktop?.name)
        runCurrent()
        assertEquals(
            InstalledReport(f.pairings.saved!!.pairingId, 100, mapOf(42L to 1_024L)),
            f.reports.saved,
        )
        assertEquals(AgentConnection.CONNECTED, f.repository.state.value.connection)
    }

    @Test
    fun failedFirstRefreshKeepsThePairingAndLeavesTheReportCacheEmpty() = runTest {
        val f = Fixture(this)
        f.transport.helloFailure = AgentFailure.UNREACHABLE

        f.repository.pair(VerifiedDesktop(AgentAddress("192.0.2.1"), "a".repeat(64)), "123456")
        runCurrent()

        assertNotNull(f.pairings.saved)
        assertEquals(AgentConnection.UNREACHABLE, f.repository.state.value.connection)
        assertNull(f.repository.state.value.report)
        assertNull(f.reports.saved)
    }

    @Test
    fun firstRefreshHasABoundAndDoesNotRemainCheckingAfterTimeout() = runTest {
        val f = Fixture(this)
        val started = CompletableDeferred<Unit>()
        f.transport.helloRequest = { _, _ ->
            started.complete(Unit)
            awaitCancellation()
        }

        f.repository.pair(VerifiedDesktop(AgentAddress("192.0.2.1"), "a".repeat(64)), "123456")
        runCurrent()
        started.await()
        advanceTimeBy(30_000)
        runCurrent()

        assertEquals(AgentConnection.REPORT_UNAVAILABLE, f.repository.state.value.connection)
        assertNull(f.reports.saved)
    }

    @Test
    fun unpairDuringConfirmedPairingStillWinsTheRevisionFence() = runTest {
        val f = Fixture(this)
        f.pairAndRefresh()
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        f.transport.pairRequest = { verified, _ ->
            started.complete(Unit)
            release.await()
            PairResponse(verified.fingerprint, "Replacement PC", 1, "c".repeat(64))
        }

        val pairing = launch {
            f.repository.pair(VerifiedDesktop(AgentAddress("192.0.2.2"), "a".repeat(64)), "654321")
        }
        started.await()
        f.repository.unpair()
        pairing.cancel()
        release.complete(Unit)
        pairing.join()

        assertNull(f.pairings.saved)
        assertNull(f.reports.saved)
        assertNull(f.repository.state.value.desktop)
    }

    @Test
    fun recoverySkipsASlowFailedCandidateAndKeepsTheCachedReportUntilSuccess() = runTest {
        val f = Fixture(this)
        f.pairAndRefresh()
        val original = f.pairings.saved!!.endpoint
        val retained = f.reports.saved
        val slow = AgentAddress("192.0.2.2")
        val working = AgentAddress("192.0.2.3")
        f.discovered = flowOf(
            DesktopCandidate(slow, "a".repeat(64), "Slow PC"),
            DesktopCandidate(working, "a".repeat(64), "Working PC"),
        )
        f.transport.helloRequest = { pairing, address ->
            when (address) {
                original -> throw AgentException(AgentFailure.UNREACHABLE)
                slow -> {
                    delay(1_000)
                    assertEquals(retained, f.repository.state.value.report)
                    throw AgentException(AgentFailure.UNREACHABLE)
                }
                working -> AgentIdentity(pairing.fingerprint, "Recovered PC", 1)
                else -> error("Unexpected address: $address")
            }
        }

        f.now = 200
        f.repository.refresh()

        assertEquals(AgentConnection.CONNECTED, f.repository.state.value.connection)
        assertEquals(working, f.pairings.saved!!.endpoint)
        assertNotEquals(retained, f.reports.saved)
        assertEquals(mapOf(42L to 1_024L), f.reports.saved!!.games)
    }

    @Test
    fun recoveryDeadlineStopsAStalledCandidateWithoutReplacingTheCachedReport() = runTest {
        val f = Fixture(this)
        f.pairAndRefresh()
        val retained = f.reports.saved
        f.discovered = flowOf(DesktopCandidate(AgentAddress("192.0.2.2"), "a".repeat(64), "Slow PC"))
        f.transport.helloRequest = { pairing, address ->
            if (address == pairing.endpoint) throw AgentException(AgentFailure.UNREACHABLE)
            delay(10_000)
            AgentIdentity(pairing.fingerprint, "Slow PC", 1)
        }

        f.repository.refresh()

        assertEquals(AgentConnection.UNREACHABLE, f.repository.state.value.connection)
        assertEquals(retained, f.reports.saved)
        assertEquals(retained, f.repository.state.value.report)
    }

    @Test
    fun cancelingRefreshDoesNotOverwriteTheRetainedReport() = runTest {
        val f = Fixture(this)
        f.pairAndRefresh()
        val retained = f.reports.saved
        val started = CompletableDeferred<Unit>()
        f.transport.helloRequest = { _, _ ->
            started.complete(Unit)
            awaitCancellation()
        }

        val refresh = launch { f.repository.refresh() }
        started.await()
        refresh.cancelAndJoin()

        assertEquals(retained, f.reports.saved)
        assertEquals(retained, f.repository.state.value.report)
        assertEquals(AgentConnection.UNCHECKED, f.repository.state.value.connection)
    }

    private class Fixture(private val testScope: TestScope) {
        val pairings = MemoryPairings()
        val reports = MemoryReports()
        val transport = FakeAgent()
        var now = 100L
        var discovered = emptyFlow<DesktopCandidate>()
        val repository = AgentRepository(
            pairings = pairings,
            reports = reports,
            transport = transport,
            discovery = { discovered },
            nowMillis = { now },
            scope = testScope.backgroundScope,
        )

        suspend fun pairAndRefresh() {
            repository.pair(VerifiedDesktop(AgentAddress("192.0.2.1"), "a".repeat(64)), "123456")
            testScope.runCurrent()
        }
    }

    private class MemoryPairings : AgentPairings {
        var saved: SavedDesktopPairing? = null
        override suspend fun readDesktopPairing() = saved
        override suspend fun writeDesktopPairing(pairing: SavedDesktopPairing) { saved = pairing }
        override suspend fun clearDesktopPairing() { saved = null }
    }

    private class MemoryReports : AgentReports {
        var saved: InstalledReport? = null
        override suspend fun read() = saved
        override suspend fun replace(report: InstalledReport?) { saved = report }
    }

    private class FakeAgent : AgentTransport {
        var helloFailure: AgentFailure? = null
        var helloRequest: (suspend (SavedDesktopPairing, AgentAddress) -> AgentIdentity)? = null
        var pairRequest: suspend (VerifiedDesktop, String) -> PairResponse = { verified, _ ->
            PairResponse(verified.fingerprint, "Test PC", 1, "b".repeat(64))
        }
        var report: suspend () -> Map<Long, Long> = { mapOf(42L to 1_024L) }

        override suspend fun verify(address: AgentAddress) = VerifiedDesktop(address, "a".repeat(64))
        override suspend fun pair(verified: VerifiedDesktop, pin: String) = pairRequest(verified, pin)
        override suspend fun hello(pairing: SavedDesktopPairing, address: AgentAddress): AgentIdentity {
            helloFailure?.let { throw AgentException(it) }
            return helloRequest?.invoke(pairing, address) ?: AgentIdentity(pairing.fingerprint, pairing.name, 1)
        }
        override suspend fun installed(pairing: SavedDesktopPairing, address: AgentAddress) = report()
        override suspend fun launch(pairing: SavedDesktopPairing, address: AgentAddress, appId: Long) =
            LaunchResponse.Accepted
    }
}
