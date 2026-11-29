package com.example.backlogium.data.agent

import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import com.example.backlogium.data.network.ConnectivityObserver
import com.example.backlogium.data.repo.CredentialsProvider
import com.example.backlogium.data.repo.LiveStatusRepository
import com.example.backlogium.data.repo.PresenceCheck
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

internal class LaunchPresenceObserver(
    private val elapsed: () -> Long,
    private val foreground: () -> Flow<Boolean>,
    private val online: () -> Boolean,
    private val account: suspend () -> String?,
    private val check: suspend () -> PresenceCheck,
) {
    @Inject
    constructor(
        liveStatus: LiveStatusRepository,
        credentials: CredentialsProvider,
        connectivity: ConnectivityObserver,
    ) : this(
        elapsed = SystemClock::elapsedRealtime,
        foreground = {
            ProcessLifecycleOwner.get().lifecycle.currentStateFlow.map { it.isAtLeast(Lifecycle.State.STARTED) }
        },
        online = connectivity::hasValidatedInternet,
        account = { credentials.currentCredentials()?.steamId },
        check = { liveStatus.checkPresence("desktop_launch", SystemClock::elapsedRealtime) },
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun observe(appId: Long, acknowledgedAt: Long): LaunchPresence {
        val deadline = acknowledgedAt + 120_000L
        var sawAccount = false
        return withTimeoutOrNull(deadline - elapsed()) {
            val expectedAccount = account()
            foreground().distinctUntilChanged().transformLatest { visible ->
                if (!visible) return@transformLatest
                while (elapsed() < deadline) {
                    val nextCheck = elapsed() + 10_000L
                    if (!online()) {
                        emit(LaunchPresence.NO_INTERNET)
                        return@transformLatest
                    }
                    if (expectedAccount == null || account() != expectedAccount) {
                        emit(LaunchPresence.UNAVAILABLE)
                        return@transformLatest
                    }
                    val result = try {
                        check()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        null
                    }
                    if (elapsed() >= deadline) break
                    if (account() != expectedAccount) {
                        emit(LaunchPresence.UNAVAILABLE)
                        return@transformLatest
                    }
                    if (result != null && result.account == expectedAccount && result.startedAt >= acknowledgedAt) {
                        sawAccount = true
                        if (result.appId == appId) {
                            emit(LaunchPresence.MATCH)
                            return@transformLatest
                        }
                    }
                    delay((nextCheck - elapsed()).coerceAtLeast(0))
                }
                emit(if (sawAccount) LaunchPresence.NO_MATCH else LaunchPresence.UNAVAILABLE)
            }.first()
        } ?: if (sawAccount) LaunchPresence.NO_MATCH else LaunchPresence.UNAVAILABLE
    }
}
