package com.example.backlogium.data.agent

import android.os.SystemClock
import com.example.backlogium.data.credentials.EncryptedCredentialStore
import com.example.backlogium.di.ApplicationScope
import com.example.backlogium.domain.TimeProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AgentRepository internal constructor(
    private val pairings: AgentPairings,
    private val reports: AgentReports,
    private val transport: AgentTransport,
    private val discovery: () -> Flow<DesktopCandidate>,
    private val nowMillis: () -> Long,
    private val scope: CoroutineScope,
    private val elapsed: () -> Long,
    private val observePresence: suspend (appId: Long, acknowledgedAt: Long) -> LaunchPresence,
) {
    private data class Refreshing(val pairingId: String, val job: Job, val checkRevision: Long)

    @Inject
    internal constructor(
        credentials: EncryptedCredentialStore,
        reports: RoomAgentReports,
        protocol: AgentProtocol,
        discovery: AgentDiscovery,
        clock: TimeProvider,
        presence: LaunchPresenceObserver,
        @ApplicationScope scope: CoroutineScope,
    ) : this(
        object : AgentPairings {
            override suspend fun readDesktopPairing() = credentials.readDesktopPairing()
            override suspend fun writeDesktopPairing(pairing: SavedDesktopPairing) =
                credentials.writeDesktopPairing(pairing)
            override suspend fun clearDesktopPairing() = credentials.clearDesktopPairing()
        },
        reports,
        protocol,
        discovery::discover,
        clock::nowMillis,
        scope,
        SystemClock::elapsedRealtime,
        presence::observe,
    )

    private val changes = Mutex()
    private val pairingAttempts = Mutex()
    private val mutableState = MutableStateFlow(DesktopAgentState())
    val state = mutableState.asStateFlow()
    private var pairing: SavedDesktopPairing? = null
    private var revision = 0L
    private var refreshing: Refreshing? = null
    private var initialRefresh: Pair<String, Job>? = null
    private val launchJobs = mutableMapOf<Long, Job>()
    private var checkRevision = 0L

    @OptIn(ExperimentalCoroutinesApi::class)
    internal fun launchState(appId: Long): Flow<DesktopLaunchState?> = state.transformLatest { snapshot ->
        val id = snapshot.desktop?.pairingId
        fun current() = id?.let { DesktopLaunchState(it, snapshot.launchAvailability(appId, elapsed()), snapshot.attempts[appId]) }
        emit(current())
        val checkedAt = snapshot.checkedAtElapsed ?: return@transformLatest
        val remaining = checkedAt + LAUNCH_FRESHNESS_MILLIS - elapsed()
        if (remaining > 0) {
            delay(remaining)
            emit(current())
        }
    }.distinctUntilChanged()

    internal suspend fun refreshWhileDetailVisible() {
        changes.withLock { if (!state.value.pairingLoaded) loadPairing() }
        state.map { it.desktop?.pairingId }.distinctUntilChanged().collectLatest { id ->
            if (id == null) return@collectLatest
            var next = elapsed() + DETAIL_REFRESH_MILLIS
            refresh(id)
            state.map { it.desktop?.pairingId == id && it.supportsLaunch == true }
                .distinctUntilChanged().collectLatest { supported ->
                    if (supported) {
                        while (true) {
                            delay((next - elapsed()).coerceAtLeast(0))
                            next = elapsed() + DETAIL_REFRESH_MILLIS
                            refresh(id)
                        }
                    }
                }
        }
    }

    internal fun checkLaunchAvailability(pairingId: String) {
        scope.launch { refresh(pairingId) }
    }

    internal fun launchGame(appId: Long, expectedPairingId: String) {
        scope.launch {
            val active = changes.withLock {
                val current = pairing ?: return@launch
                if (current.pairingId != expectedPairingId || appId !in 1L..0xFFFF_FFFFL ||
                    state.value.launchAvailability(appId, elapsed()) != LaunchAvailability.READY ||
                    state.value.attempts[appId]?.active == true
                ) return@launch
                launchJobs[appId] = coroutineContext.job
                setAttempt(appId, LaunchAttempt.Sending)
                current
            }
            try {
                when (val result = transport.launch(active, active.endpoint, appId)) {
                    LaunchResponse.Accepted -> {
                        val acknowledgedAt = elapsed()
                        changes.withLock {
                            if (pairing?.pairingId != active.pairingId) return@launch
                            setAttempt(appId, LaunchAttempt.Acknowledged())
                        }
                        val presence = try {
                            observePresence(appId, acknowledgedAt)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            LaunchPresence.UNAVAILABLE
                        }
                        finishLaunch(active, appId, LaunchAttempt.Acknowledged(presence))
                    }
                    LaunchResponse.RouteAbsent -> {
                        val pending = finishLaunch(active, appId, null, routeAbsent = true)
                        pending?.join()
                        refresh(active.pairingId)
                    }
                    is LaunchResponse.Refused -> {
                        val connection = when (result) {
                            LaunchResponse.Refused.NOT_INSTALLED -> AgentConnection.UNCHECKED
                            LaunchResponse.Refused.INSTALLATION_UNAVAILABLE -> AgentConnection.REPORT_UNAVAILABLE
                            LaunchResponse.Refused.NONCE_PERSISTENCE_FAILED -> AgentConnection.REPORT_UNAVAILABLE
                            else -> null
                        }
                        val pending = finishLaunch(active, appId, LaunchAttempt.Refused(result), connection)
                        if (result == LaunchResponse.Refused.NOT_INSTALLED) {
                            pending?.join()
                            refresh(active.pairingId)
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: AgentException) {
                if (failure.failure == AgentFailure.LAUNCH_OUTCOME_UNKNOWN) {
                    finishLaunch(active, appId, LaunchAttempt.Unknown)
                } else {
                    finishLaunch(active, appId, null, failure.failure.connection())
                }
            } catch (_: Exception) {
                finishLaunch(active, appId, LaunchAttempt.Unknown)
            }
        }
    }

    private fun setAttempt(appId: Long, attempt: LaunchAttempt?) {
        val current = state.value
        mutableState.value = current.copy(
            attempts = if (attempt == null) current.attempts - appId else current.attempts + (appId to attempt),
        )
    }

    private suspend fun finishLaunch(
        expected: SavedDesktopPairing,
        appId: Long,
        attempt: LaunchAttempt?,
        connection: AgentConnection? = null,
        routeAbsent: Boolean = false,
    ): Job? = changes.withLock {
        if (pairing?.pairingId != expected.pairingId) return@withLock null
        launchJobs.remove(appId)
        if (connection != null || routeAbsent) {
            checkRevision++
            val current = state.value
            mutableState.value = current.copy(
                connection = connection ?: AgentConnection.CONNECTED,
                checkedAtElapsed = null,
                supportsLaunch = if (routeAbsent) false else current.supportsLaunch,
            )
        }
        setAttempt(appId, attempt)
        refreshing?.job
    }

    private fun cancelLaunches() {
        launchJobs.values.forEach { it.cancel() }
        launchJobs.clear()
    }

    fun discover(): Flow<DesktopCandidate> = discovery()

    suspend fun verify(address: AgentAddress): VerifiedDesktop = transport.verify(address)

    suspend fun pair(verified: VerifiedDesktop, pin: String) = pairingAttempts.withLock {
        withContext(NonCancellable) {
            val startedAt = changes.withLock { revision }
            val response = transport.pair(verified, pin)
            val newPairing = SavedDesktopPairing(
                pairingId = UUID.randomUUID().toString(),
                fingerprint = verified.fingerprint,
                name = response.name,
                address = verified.address.authority,
                secret = response.secret,
            )
            val committed = changes.withLock {
                if (revision != startedAt) return@withLock false
                pairings.writeDesktopPairing(newPairing)
                refreshing?.job?.cancel()
                initialRefresh?.second?.cancel()
                initialRefresh = null
                cancelLaunches()
                pairing = newPairing
                revision++
                mutableState.value = DesktopAgentState(
                    desktop = PairedDesktop(newPairing.name, newPairing.endpoint, newPairing.pairingId),
                    connection = AgentConnection.CONNECTED,
                    pairingLoaded = true,
                )
                reports.replace(null)
                true
            }
            if (committed) scheduleInitialRefresh(newPairing)
        }
    }

    suspend fun unpair() = withContext(NonCancellable) {
        changes.withLock {
            pairings.clearDesktopPairing()
            refreshing?.job?.cancel()
            initialRefresh?.second?.cancel()
            initialRefresh = null
            cancelLaunches()
            pairing = null
            revision++
            mutableState.value = DesktopAgentState(pairingLoaded = true)
            reports.replace(null)
        }
    }

    suspend fun refresh() = refresh(expectedPairingId = null)

    private suspend fun refresh(expectedPairingId: String?) = coroutineScope {
        val refreshJob = coroutineContext.job
        while (true) {
            val plan = changes.withLock {
                if (!mutableState.value.pairingLoaded) loadPairing()
                val active = pairing ?: return@withLock null
                if (expectedPairingId != null && active.pairingId != expectedPairingId) return@withLock null
                val inFlight = refreshing?.takeIf { it.pairingId == active.pairingId }
                if (inFlight == null) {
                    refreshing = Refreshing(active.pairingId, refreshJob, checkRevision)
                    mutableState.value = mutableState.value.copy(connection = AgentConnection.CHECKING)
                }
                Triple(active, checkRevision, inFlight)
            } ?: return@coroutineScope

            val (current, startedRevision, inFlight) = plan
            if (inFlight != null) {
                inFlight.job.join()
                val completed = changes.withLock {
                    if (pairing?.pairingId != current.pairingId) return@coroutineScope
                    state.value.takeIf { checkRevision == inFlight.checkRevision }
                } ?: continue
                if (completed.connection != AgentConnection.UNCHECKED &&
                    completed.connection != AgentConnection.CHECKING &&
                    !(completed.connection == AgentConnection.CONNECTED && completed.checkedAtElapsed == null)
                ) return@coroutineScope
                continue
            }

            try {
                val (address, identity) = findDesktop(current)
                ensureActive()
                val games = transport.installed(current, address)
                changes.withLock {
                    if (pairing?.pairingId != current.pairingId || checkRevision != startedRevision) return@coroutineScope
                    val report = InstalledReport(current.pairingId, nowMillis(), games)
                    val updated = SavedDesktopPairing(
                        current.pairingId, current.fingerprint, identity.name, address.authority, current.secret,
                    )
                    if (current.address != updated.address || current.name != updated.name) {
                        pairings.writeDesktopPairing(updated)
                        pairing = updated
                    }
                    reports.replace(report)
                    mutableState.value = state.value.copy(
                        desktop = PairedDesktop(updated.name, address, updated.pairingId),
                        connection = AgentConnection.CONNECTED,
                        report = report,
                        supportsLaunch = identity.supportsLaunch,
                        checkedAtElapsed = elapsed(),
                    )
                }
            } catch (failure: AgentException) {
                updateConnection(current, failure.failure.connection(), startedRevision)
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                updateConnection(current, AgentConnection.REPORT_UNAVAILABLE, startedRevision)
            } finally {
                withContext(NonCancellable) {
                    changes.withLock {
                        if (refreshing?.job === refreshJob) {
                            refreshing = null
                            if (pairing?.pairingId == current.pairingId &&
                                mutableState.value.connection == AgentConnection.CHECKING
                            ) {
                                mutableState.value = mutableState.value.copy(connection = AgentConnection.UNCHECKED)
                            }
                        }
                    }
                }
            }
            return@coroutineScope
        }
    }

    private suspend fun scheduleInitialRefresh(expected: SavedDesktopPairing) {
        val job = changes.withLock {
            if (pairing?.pairingId != expected.pairingId) return@withLock null
            // Reserve under the mutex so unpair/replacement can cancel it; start after releasing it.
            scope.launch(start = CoroutineStart.LAZY) {
                val refreshJob = coroutineContext.job
                try {
                    val completed = withTimeoutOrNull(INITIAL_REFRESH_TIMEOUT_MILLIS) {
                        refresh(expected.pairingId)
                        true
                    } ?: false
                    if (!completed) updateConnection(expected, AgentConnection.REPORT_UNAVAILABLE)
                } finally {
                    withContext(NonCancellable) {
                        changes.withLock {
                            if (initialRefresh?.second === refreshJob) initialRefresh = null
                        }
                    }
                }
            }.also { initialRefresh = expected.pairingId to it }
        } ?: return
        job.start()
    }

    private suspend fun loadPairing() {
        val saved = pairings.readDesktopPairing()
        val cached = reports.read()
        val active = cached?.takeIf { it.pairingId == saved?.pairingId }
        if (cached != null && active == null) reports.replace(null)
        pairing = saved
        mutableState.value = DesktopAgentState(
            desktop = saved?.let { PairedDesktop(it.name, it.endpoint, it.pairingId) },
            report = active,
            pairingLoaded = true,
        )
    }

    private suspend fun findDesktop(saved: SavedDesktopPairing): Pair<AgentAddress, AgentIdentity> {
        val original = saved.endpoint
        try {
            return original to transport.hello(saved, original)
        } catch (failure: AgentException) {
            if (failure.failure != AgentFailure.UNREACHABLE && failure.failure != AgentFailure.UNVERIFIED) {
                throw failure
            }
            val recovered = try {
                withTimeoutOrNull(5_000) {
                    var verified: Pair<AgentAddress, AgentIdentity>? = null
                    discover().filter { it.advertisedId == saved.fingerprint && it.address != original }
                        .firstOrNull { candidate ->
                            try {
                                verified = candidate.address to transport.hello(saved, candidate.address)
                                true
                            } catch (_: AgentException) {
                                false
                            }
                        }
                    verified
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: RuntimeException) {
                null
            }
            return recovered ?: throw failure
        }
    }

    private suspend fun updateConnection(
        expected: SavedDesktopPairing,
        connection: AgentConnection,
        startedRevision: Long? = null,
    ) {
        changes.withLock {
            if (pairing?.pairingId == expected.pairingId && (startedRevision == null || startedRevision == checkRevision)) {
                mutableState.value = state.value.copy(connection = connection, checkedAtElapsed = null)
            }
        }
    }

    private fun AgentFailure.connection(): AgentConnection = when (this) {
        AgentFailure.UNREACHABLE, AgentFailure.PAIRING_OUTCOME_UNKNOWN, AgentFailure.LAUNCH_OUTCOME_UNKNOWN ->
            AgentConnection.UNREACHABLE
        AgentFailure.UNVERIFIED -> AgentConnection.UNVERIFIED
        AgentFailure.AUTHENTICATION_FAILED, AgentFailure.PIN_REJECTED -> AgentConnection.AUTHENTICATION_FAILED
        AgentFailure.REPORT_UNAVAILABLE -> AgentConnection.REPORT_UNAVAILABLE
    }

    private companion object {
        // A first hello, address recovery, and installed report take at most 12s + 5s + 12s.
        const val INITIAL_REFRESH_TIMEOUT_MILLIS = 30_000L
        const val DETAIL_REFRESH_MILLIS = 30_000L
    }
}
