package com.example.backlogium.data.agent

import kotlinx.serialization.Serializable
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.IOException

private const val DEFAULT_PORT = 46827

data class AgentAddress(val host: String, val port: Int = DEFAULT_PORT) {
    val authority: String
        get() = if (':' in host) "[$host]:$port" else "$host:$port"

    internal fun url(path: String): HttpUrl = HttpUrl.Builder()
        .scheme("https").host(host).port(port).encodedPath(path).build()

    companion object {
        fun parse(input: String): AgentAddress? {
            var address = input.trim()
            if (address.startsWith("https://", ignoreCase = true)) address = address.drop(8)
            if (address.isEmpty() || address.any { it.isWhitespace() || it in "/\\?#@%" }) return null
            val authority = if (address.count { it == ':' } > 1 && !address.startsWith("[")) {
                "[$address]"
            } else {
                address
            }
            val url = "https://$authority".toHttpUrlOrNull() ?: return null
            val includesPort = if (authority.startsWith("[")) "]:" in authority else ':' in authority
            if (includesPort && authority.endsWith(':')) return null
            return AgentAddress(url.host, if (includesPort) url.port else DEFAULT_PORT)
        }
    }
}

data class DesktopCandidate(val address: AgentAddress, val advertisedId: String, val name: String)

class VerifiedDesktop internal constructor(val address: AgentAddress, val fingerprint: String)

data class PairedDesktop(val name: String, val address: AgentAddress, val pairingId: String)

data class InstalledReport(val pairingId: String, val confirmedAt: Long, val games: Map<Long, Long>)

enum class AgentConnection {
    UNCHECKED,
    CONNECTED,
    UNREACHABLE,
    UNVERIFIED,
    AUTHENTICATION_FAILED,
    REPORT_UNAVAILABLE,
    CHECKING,
}

data class DesktopAgentState(
    val desktop: PairedDesktop? = null,
    val connection: AgentConnection = AgentConnection.UNCHECKED,
    val report: InstalledReport? = null,
    val pairingLoaded: Boolean = false,
    val supportsLaunch: Boolean? = null,
    val checkedAtElapsed: Long? = null,
    val attempts: Map<Long, LaunchAttempt> = emptyMap(),
) {
    internal fun launchAvailability(appId: Long, elapsed: Long): LaunchAvailability = when {
        connection == AgentConnection.UNREACHABLE -> LaunchAvailability.UNREACHABLE
        connection == AgentConnection.UNVERIFIED -> LaunchAvailability.UNVERIFIED
        connection == AgentConnection.AUTHENTICATION_FAILED -> LaunchAvailability.AUTHENTICATION_FAILED
        connection == AgentConnection.REPORT_UNAVAILABLE -> LaunchAvailability.REPORT_UNAVAILABLE
        supportsLaunch == false -> LaunchAvailability.UPDATE_REQUIRED
        supportsLaunch == true && checkedAtElapsed != null &&
            elapsed - checkedAtElapsed in 0 until LAUNCH_FRESHNESS_MILLIS && report != null ->
            if (appId in report.games) LaunchAvailability.READY else LaunchAvailability.NOT_INSTALLED
        connection == AgentConnection.CHECKING -> LaunchAvailability.CHECKING
        else -> LaunchAvailability.UNCHECKED
    }
}

internal const val LAUNCH_FRESHNESS_MILLIS = 45_000L

enum class LaunchAvailability {
    READY, NOT_INSTALLED, UNCHECKED, CHECKING, REPORT_UNAVAILABLE,
    UNREACHABLE, UNVERIFIED, AUTHENTICATION_FAILED, UPDATE_REQUIRED,
}

enum class LaunchPresence { MATCH, NO_MATCH, NO_INTERNET, UNAVAILABLE }

sealed interface LaunchAttempt {
    data object Sending : LaunchAttempt
    data class Acknowledged(val presence: LaunchPresence? = null) : LaunchAttempt
    data class Refused(val reason: LaunchResponse.Refused) : LaunchAttempt
    data object Unknown : LaunchAttempt

    val active: Boolean
        get() = this == Sending || this is Acknowledged && presence == null
}

data class DesktopLaunchState(
    val pairingId: String,
    val availability: LaunchAvailability,
    val attempt: LaunchAttempt? = null,
)

enum class AgentFailure {
    UNREACHABLE,
    UNVERIFIED,
    PIN_REJECTED,
    AUTHENTICATION_FAILED,
    PAIRING_OUTCOME_UNKNOWN,
    REPORT_UNAVAILABLE,
    LAUNCH_OUTCOME_UNKNOWN,
}

internal class AgentException(val failure: AgentFailure, cause: Throwable? = null) : IOException(null, cause)

sealed interface LaunchResponse {
    data object Accepted : LaunchResponse
    data object RouteAbsent : LaunchResponse
    enum class Refused : LaunchResponse {
        INVALID_REQUEST, NOT_INSTALLED, INSTALLATION_UNAVAILABLE, INVOCATION_FAILED, NONCE_PERSISTENCE_FAILED,
    }
}

@Serializable
internal class SavedDesktopPairing(
    val pairingId: String,
    val fingerprint: String,
    val name: String,
    val address: String,
    val secret: String,
) {
    val endpoint get() = checkNotNull(AgentAddress.parse(address))

    fun isValid() = pairingId.isNotBlank() && name.isNotBlank() && fingerprint.isAgentHex(32) &&
        secret.isAgentHex(32) && AgentAddress.parse(address) != null
}

internal interface AgentPairings {
    suspend fun readDesktopPairing(): SavedDesktopPairing?
    suspend fun writeDesktopPairing(pairing: SavedDesktopPairing)
    suspend fun clearDesktopPairing()
}

internal interface AgentReports {
    suspend fun read(): InstalledReport?
    suspend fun replace(report: InstalledReport?)
}

internal interface AgentTransport {
    suspend fun verify(address: AgentAddress): VerifiedDesktop
    suspend fun pair(verified: VerifiedDesktop, pin: String): PairResponse
    suspend fun hello(pairing: SavedDesktopPairing, address: AgentAddress): AgentIdentity
    suspend fun installed(pairing: SavedDesktopPairing, address: AgentAddress): Map<Long, Long>
    suspend fun launch(pairing: SavedDesktopPairing, address: AgentAddress, appId: Long): LaunchResponse
}

@Serializable
internal data class AgentIdentity(
    val id: String,
    val name: String,
    val version: Int,
    val supportsLaunch: Boolean = false,
)

@Serializable
internal class PairResponse(val id: String, val name: String, val version: Int, val secret: String)

internal fun String.isAgentHex(bytes: Int): Boolean =
    length == bytes * 2 && all { it in '0'..'9' || it in 'a'..'f' }
