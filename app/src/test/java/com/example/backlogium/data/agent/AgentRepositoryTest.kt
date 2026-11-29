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
import org.junit.Assert.assertTrue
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

    @Test
    fun savedAndFailedReportsStayDatedAndOnlyFreshAuthenticatedReportsPermitLaunch() = runTest {
        val f = Fixture(this)
        val savedId = "saved-pairing"
        f.pairings.saved = SavedDesktopPairing(savedId, "a".repeat(64), "Test PC", "192.0.2.1:46827", "b".repeat(64))
        f.reports.saved = InstalledReport(savedId, 50, mapOf(42L to 1024L))
        assertEquals(LaunchAvailability.UNCHECKED, f.availability())
        f.repository.refresh()
        assertEquals(LaunchAvailability.UPDATE_REQUIRED, f.availability())
        f.transport.supportsLaunch = true
        f.repository.refresh()
        val report = f.repository.state.value.report
        assertEquals(LaunchAvailability.READY, f.availability())
        assertEquals(LaunchAvailability.NOT_INSTALLED, f.availability(99))
        f.now -= 100 // A wall-clock edit cannot affect eligibility.
        advanceTimeBy(45_000)
        assertEquals(LaunchAvailability.UNCHECKED, f.availability())
        assertEquals(report, f.repository.state.value.report)
        f.repository.refresh()
        f.transport.helloFailure = AgentFailure.UNVERIFIED
        f.repository.refresh()
        assertEquals(LaunchAvailability.UNVERIFIED, f.availability())
        assertNotNull(f.repository.state.value.report)
        assertNull(f.repository.state.value.checkedAtElapsed)
    }

    @Test
    fun onlyVisiblePairedDetailsRefreshAndSleepingDesktopNeverQueuesALaunch() = runTest {
        val f = Fixture(this)
        val visit = launch { f.repository.refreshWhileDetailVisible() }
        runCurrent()
        advanceTimeBy(45_000)
        assertEquals(0, f.transport.helloCalls)
        f.transport.supportsLaunch = true
        f.pairAndRefresh()
        val firstChecks = f.transport.helloCalls
        assertTrue(firstChecks > 0)
        assertEquals(LaunchAvailability.READY, f.availability())
        f.transport.helloFailure = AgentFailure.UNREACHABLE
        advanceTimeBy(30_000)
        runCurrent()
        assertEquals(firstChecks + 1, f.transport.helloCalls)
        assertEquals(LaunchAvailability.UNREACHABLE, f.availability())
        f.launch()
        f.transport.helloFailure = null
        f.repository.checkLaunchAvailability(f.pairings.saved!!.pairingId)
        runCurrent()
        assertEquals(LaunchAvailability.READY, f.availability())
        assertEquals(0, f.transport.launchCalls)
        visit.cancelAndJoin()
        val checks = f.transport.helloCalls
        advanceTimeBy(60_000)
        assertEquals(checks, f.transport.helloCalls)
        assertEquals(LaunchAvailability.UNCHECKED, f.availability())
    }

    @Test
    fun visibleDetailRestartsARefreshCanceledByAnotherDetailForUnknownAndUnsupportedAgents() = runTest {
        for (previouslyUnsupported in listOf(false, true)) {
            val f = Fixture(this)
            if (previouslyUnsupported) {
                f.transport.supportsLaunch = false
                f.pairAndRefresh()
                assertEquals(LaunchAvailability.UPDATE_REQUIRED, f.availability())
            } else {
                f.pairings.saved = SavedDesktopPairing(
                    "saved-pairing", "a".repeat(64), "Test PC", "192.0.2.1:46827", "b".repeat(64),
                )
            }

            val helloCallsBefore = f.transport.helloCalls
            val installedCallsBefore = f.transport.installedCalls
            val firstRequest = CompletableDeferred<Unit>()
            var detailRefreshes = 0
            f.transport.helloRequest = { pairing, _ ->
                detailRefreshes++
                if (detailRefreshes == 1) {
                    firstRequest.complete(Unit)
                    awaitCancellation()
                }
                AgentIdentity(pairing.fingerprint, pairing.name, 1, supportsLaunch = true)
            }

            val detailA = launch { f.repository.refreshWhileDetailVisible() }
            runCurrent()
            firstRequest.await()
            val detailB = launch { f.repository.refreshWhileDetailVisible() }
            runCurrent()

            detailA.cancelAndJoin()
            runCurrent()

            assertEquals(2, detailRefreshes)
            assertEquals(helloCallsBefore + 2, f.transport.helloCalls)
            assertEquals(installedCallsBefore + 1, f.transport.installedCalls)
            assertEquals(LaunchAvailability.READY, f.availability())
            detailB.cancelAndJoin()
        }
    }

    @Test
    fun activeAttemptsSurviveNavigationAndOnlyAnEligibleExplicitTapCanTryAgain() = runTest {
        val f = Fixture(this)
        f.transport.supportsLaunch = true
        f.pairAndRefresh()
        val reply = CompletableDeferred<LaunchResponse>()
        val presence = CompletableDeferred<LaunchPresence>()
        f.transport.launchRequest = { reply.await() }
        f.observe = { presence.await() }
        f.launch()
        f.launch()
        runCurrent()
        assertEquals(LaunchAttempt.Sending, f.attempt)
        assertEquals(1, f.transport.launchCalls)
        val visit = launch { f.repository.refreshWhileDetailVisible() }
        runCurrent()
        visit.cancelAndJoin()
        reply.complete(LaunchResponse.Accepted)
        runCurrent()
        assertEquals(LaunchAttempt.Acknowledged(), f.attempt)
        f.launch()
        runCurrent()
        assertEquals(1, f.transport.launchCalls)
        presence.complete(LaunchPresence.MATCH)
        runCurrent()
        assertEquals(LaunchAttempt.Acknowledged(LaunchPresence.MATCH), f.attempt)
        f.transport.launchRequest = { throw AgentException(AgentFailure.LAUNCH_OUTCOME_UNKNOWN) }
        f.launch()
        runCurrent()
        assertEquals(LaunchAttempt.Unknown, f.attempt)
        advanceTimeBy(45_000)
        f.launch()
        runCurrent()
        assertEquals(2, f.transport.launchCalls)
    }

    @Test
    fun unpairAndReplacementClearAnAttemptAndCancelObservation() = runTest {
        for (replace in listOf(false, true)) {
            val f = Fixture(this)
            f.transport.supportsLaunch = true
            f.pairAndRefresh()
            val previousId = f.pairings.saved!!.pairingId
            var stopped = false
            f.observe = { try { awaitCancellation() } finally { stopped = true } }
            f.launch()
            runCurrent()
            assertEquals(LaunchAttempt.Acknowledged(), f.attempt)
            if (replace) f.pairAndRefresh() else f.repository.unpair()
            f.repository.launchGame(42, previousId)
            runCurrent()
            assertTrue(stopped)
            assertNull(f.attempt)
            assertEquals(1, f.transport.launchCalls)
        }
    }

    @Test
    fun absentRouteAndMissingInstallationRecheckReadOnlyAndCanRecover() = runTest {
        val f = Fixture(this)
        f.transport.supportsLaunch = true
        f.pairAndRefresh()
        f.transport.launchRequest = {
            f.transport.supportsLaunch = false
            LaunchResponse.RouteAbsent
        }
        f.launch()
        runCurrent()
        assertEquals(LaunchAvailability.UPDATE_REQUIRED, f.availability())
        assertEquals(1, f.transport.launchCalls)
        f.transport.supportsLaunch = true
        f.repository.refresh()
        f.transport.launchRequest = {
            f.transport.report = { emptyMap() }
            LaunchResponse.Refused.NOT_INSTALLED
        }
        f.launch()
        runCurrent()
        assertEquals(LaunchAttempt.Refused(LaunchResponse.Refused.NOT_INSTALLED), f.attempt)
        assertEquals(LaunchAvailability.NOT_INSTALLED, f.availability())
        assertEquals(2, f.transport.launchCalls)
        f.transport.report = { mapOf(42L to 1024L) }
        f.repository.refresh()
        assertEquals(LaunchAvailability.READY, f.availability())
        assertEquals(2, f.transport.launchCalls)
    }

    @Test
    fun noncePersistenceRefusalInvalidatesEligibilityAndFencesAnOlderRefresh() = runTest {
        val f = Fixture(this)
        f.transport.supportsLaunch = true
        f.transport.report = { mapOf(42L to 1_024L, 99L to 2_048L) }
        f.pairAndRefresh()
        val datedReport = f.repository.state.value.report
        assertEquals(LaunchAvailability.READY, f.availability(42L))
        assertEquals(LaunchAvailability.READY, f.availability(99L))

        val refreshStarted = CompletableDeferred<Unit>()
        val releaseRefresh = CompletableDeferred<Unit>()
        f.transport.report = {
            refreshStarted.complete(Unit)
            withContext(NonCancellable) { releaseRefresh.await() }
            mapOf(99L to 4_096L)
        }
        val olderRefresh = launch { f.repository.refresh() }
        runCurrent()
        refreshStarted.await()

        f.transport.launchRequest = { LaunchResponse.Refused.NONCE_PERSISTENCE_FAILED }
        f.launch()
        runCurrent()

        assertEquals(
            LaunchAttempt.Refused(LaunchResponse.Refused.NONCE_PERSISTENCE_FAILED),
            f.attempt,
        )
        assertEquals(AgentConnection.REPORT_UNAVAILABLE, f.repository.state.value.connection)
        assertNull(f.repository.state.value.checkedAtElapsed)
        assertEquals(datedReport, f.repository.state.value.report)
        assertEquals(datedReport, f.reports.saved)
        assertEquals(LaunchAvailability.REPORT_UNAVAILABLE, f.availability(42L))
        assertEquals(LaunchAvailability.REPORT_UNAVAILABLE, f.availability(99L))
        assertEquals(1, f.transport.launchCalls)

        releaseRefresh.complete(Unit)
        olderRefresh.join()
        assertEquals(AgentConnection.REPORT_UNAVAILABLE, f.repository.state.value.connection)
        assertNull(f.repository.state.value.checkedAtElapsed)
        assertEquals(datedReport, f.repository.state.value.report)
        assertEquals(datedReport, f.reports.saved)
        assertEquals(LaunchAvailability.REPORT_UNAVAILABLE, f.availability(42L))
        assertEquals(LaunchAvailability.REPORT_UNAVAILABLE, f.availability(99L))

        f.transport.report = { mapOf(42L to 1_024L, 99L to 2_048L) }
        f.repository.refresh()

        assertEquals(AgentConnection.CONNECTED, f.repository.state.value.connection)
        assertEquals(LaunchAvailability.READY, f.availability(42L))
        assertEquals(LaunchAvailability.READY, f.availability(99L))
        assertEquals(1, f.transport.launchCalls)
    }

    private class Fixture(private val testScope: TestScope) {
        val pairings = MemoryPairings()
        val reports = MemoryReports()
        val transport = FakeAgent()
        var now = 100L
        var discovered = emptyFlow<DesktopCandidate>()
        var observe: suspend () -> LaunchPresence = { LaunchPresence.UNAVAILABLE }
        val repository = AgentRepository(
            pairings = pairings,
            reports = reports,
            transport = transport,
            discovery = { discovered },
            nowMillis = { now },
            scope = testScope.backgroundScope,
            elapsed = { testScope.testScheduler.currentTime },
            observePresence = { _, _ -> observe() },
        )

        val attempt get() = repository.state.value.attempts[42L]

        fun launch() = repository.launchGame(42L, pairings.saved!!.pairingId)

        fun availability(appId: Long = 42L) =
            repository.state.value.launchAvailability(appId, testScope.testScheduler.currentTime)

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
        var supportsLaunch = false
        var helloCalls = 0
        var installedCalls = 0
        var launchCalls = 0
        var helloRequest: (suspend (SavedDesktopPairing, AgentAddress) -> AgentIdentity)? = null
        var pairRequest: suspend (VerifiedDesktop, String) -> PairResponse = { verified, _ ->
            PairResponse(verified.fingerprint, "Test PC", 1, "b".repeat(64))
        }
        var report: suspend () -> Map<Long, Long> = { mapOf(42L to 1_024L) }
        var launchRequest: suspend () -> LaunchResponse = { LaunchResponse.Accepted }

        override suspend fun verify(address: AgentAddress) = VerifiedDesktop(address, "a".repeat(64))
        override suspend fun pair(verified: VerifiedDesktop, pin: String) = pairRequest(verified, pin)
        override suspend fun hello(pairing: SavedDesktopPairing, address: AgentAddress): AgentIdentity {
            helloCalls++
            helloFailure?.let { throw AgentException(it) }
            return helloRequest?.invoke(pairing, address)
                ?: AgentIdentity(pairing.fingerprint, pairing.name, 1, supportsLaunch)
        }
        override suspend fun installed(pairing: SavedDesktopPairing, address: AgentAddress): Map<Long, Long> {
            installedCalls++
            return report()
        }
        override suspend fun launch(pairing: SavedDesktopPairing, address: AgentAddress, appId: Long): LaunchResponse {
            launchCalls++
            return launchRequest()
        }
    }
}
