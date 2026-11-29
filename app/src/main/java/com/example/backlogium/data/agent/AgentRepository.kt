package com.example.backlogium.data.agent

import com.example.backlogium.data.credentials.EncryptedCredentialStore
import com.example.backlogium.di.ApplicationScope
import com.example.backlogium.domain.TimeProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.firstOrNull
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
) {
    @Inject
    internal constructor(
        credentials: EncryptedCredentialStore,
        reports: RoomAgentReports,
        protocol: AgentProtocol,
        discovery: AgentDiscovery,
        clock: TimeProvider,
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
    )

    private val changes = Mutex()
    private val pairingAttempts = Mutex()
    private val mutableState = MutableStateFlow(DesktopAgentState())
    val state = mutableState.asStateFlow()
    private var pairing: SavedDesktopPairing? = null
    private var revision = 0L
    private var refreshing: Pair<String, Job>? = null
    private var initialRefresh: Pair<String, Job>? = null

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
                refreshing?.second?.cancel()
                initialRefresh?.second?.cancel()
                initialRefresh = null
                pairing = newPairing
                revision++
                mutableState.value = DesktopAgentState(
                    desktop = PairedDesktop(newPairing.name, newPairing.endpoint),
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
            refreshing?.second?.cancel()
            initialRefresh?.second?.cancel()
            initialRefresh = null
            pairing = null
            revision++
            mutableState.value = DesktopAgentState(pairingLoaded = true)
            reports.replace(null)
        }
    }

    suspend fun refresh() = refresh(expectedPairingId = null)

    private suspend fun refresh(expectedPairingId: String?) = coroutineScope {
        val refreshJob = coroutineContext.job
        val current = changes.withLock {
            if (!mutableState.value.pairingLoaded) loadPairing()
            val active = pairing ?: return@coroutineScope
            if (expectedPairingId != null && active.pairingId != expectedPairingId) return@coroutineScope
            if (active.pairingId == refreshing?.first) return@coroutineScope
            refreshing = active.pairingId to refreshJob
            mutableState.value = mutableState.value.copy(connection = AgentConnection.CHECKING)
            active
        }

        try {
            val (address, identity) = findDesktop(current)
            ensureActive()
            val games = transport.installed(current, address)
            changes.withLock {
                if (pairing?.pairingId != current.pairingId) return@coroutineScope
                val report = InstalledReport(current.pairingId, nowMillis(), games)
                val updated = SavedDesktopPairing(
                    current.pairingId, current.fingerprint, identity.name, address.authority, current.secret,
                )
                if (current.address != updated.address || current.name != updated.name) {
                    pairings.writeDesktopPairing(updated)
                    pairing = updated
                }
                reports.replace(report)
                mutableState.value = DesktopAgentState(
                    PairedDesktop(updated.name, address), AgentConnection.CONNECTED, report, pairingLoaded = true,
                )
            }
        } catch (failure: AgentException) {
            updateConnection(current, when (failure.failure) {
                AgentFailure.UNREACHABLE -> AgentConnection.UNREACHABLE
                AgentFailure.UNVERIFIED -> AgentConnection.UNVERIFIED
                AgentFailure.AUTHENTICATION_FAILED, AgentFailure.PIN_REJECTED -> AgentConnection.AUTHENTICATION_FAILED
                AgentFailure.PAIRING_OUTCOME_UNKNOWN, AgentFailure.LAUNCH_OUTCOME_UNKNOWN -> AgentConnection.UNREACHABLE
                AgentFailure.REPORT_UNAVAILABLE -> AgentConnection.REPORT_UNAVAILABLE
            })
        } catch (failure: CancellationException) {
            throw failure
        } catch (_: Exception) {
            updateConnection(current, AgentConnection.REPORT_UNAVAILABLE)
        } finally {
            withContext(NonCancellable) {
                changes.withLock {
                    if (refreshing?.second === refreshJob) {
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
            desktop = saved?.let { PairedDesktop(it.name, it.endpoint) },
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

    private suspend fun updateConnection(expected: SavedDesktopPairing, connection: AgentConnection) {
        changes.withLock {
            if (pairing?.pairingId == expected.pairingId) {
                mutableState.value = mutableState.value.copy(connection = connection)
            }
        }
    }

    private companion object {
        // A first hello, address recovery, and installed report take at most 12s + 5s + 12s.
        const val INITIAL_REFRESH_TIMEOUT_MILLIS = 30_000L
    }
}
