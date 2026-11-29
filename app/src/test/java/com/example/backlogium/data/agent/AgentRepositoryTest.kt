package com.example.backlogium.data.agent

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class AgentRepositoryTest {
    @Test
    fun failuresPreserveTheDatedReportAndACompleteEmptyReportReplacesIt() = runTest {
        val f = Fixture()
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
        val f = Fixture()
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
            val f = Fixture()
            f.pairAndRefresh()
            val previousId = f.pairings.saved!!.pairingId
            val starting = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            f.transport.report = {
                starting.complete(Unit)
                withContext(NonCancellable) { release.await() }
                mapOf(99L to 500L)
            }
            val inFlight = launch { f.repository.refresh() }
            starting.await()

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
            inFlight.join()
            assertEquals(expected, f.reports.saved)
            assertEquals(expected, f.repository.state.value.report)
        }
    }

    private class Fixture {
        val pairings = MemoryPairings()
        val reports = MemoryReports()
        val transport = FakeAgent()
        var now = 100L
        val repository = AgentRepository(pairings, reports, transport, { emptyFlow() }) { now }

        suspend fun pairAndRefresh() {
            repository.pair(VerifiedDesktop(AgentAddress("192.0.2.1"), "a".repeat(64)), "123456")
            repository.refresh()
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
        var report: suspend () -> Map<Long, Long> = { mapOf(42L to 1_024L) }

        override suspend fun verify(address: AgentAddress) = VerifiedDesktop(address, "a".repeat(64))
        override suspend fun pair(verified: VerifiedDesktop, pin: String) =
            PairResponse(verified.fingerprint, "Test PC", 1, "b".repeat(64))
        override suspend fun hello(pairing: SavedDesktopPairing, address: AgentAddress): AgentIdentity {
            helloFailure?.let { throw AgentException(it) }
            return AgentIdentity(pairing.fingerprint, pairing.name, 1)
        }
        override suspend fun installed(pairing: SavedDesktopPairing, address: AgentAddress) = report()
    }
}
