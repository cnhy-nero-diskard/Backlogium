package com.example.backlogium.data.agent

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.EventListener
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager

internal class AgentProtocol @Inject constructor(private val json: Json) : AgentTransport {
    private val random = SecureRandom()
    internal var nowMillis: () -> Long = System::currentTimeMillis
    private val client = OkHttpClient.Builder()
        .proxy(Proxy.NO_PROXY)
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .connectTimeout(3, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    override suspend fun verify(address: AgentAddress): VerifiedDesktop = withContext(Dispatchers.IO) {
        val trust = AgentTrust(null)
        try {
            Socket().use { raw ->
                raw.connect(InetSocketAddress(address.host, address.port), 3_000)
                raw.soTimeout = 3_000
                val socket = trust.sslContext().socketFactory.createSocket(raw, address.host, address.port, true)
                (socket as SSLSocket).use {
                    it.startHandshake()
                    VerifiedDesktop(address, certificateFingerprint(it.session.peerCertificates.first().encoded))
                }
            }
        } catch (failure: IOException) {
            throw transportFailure(failure)
        }
    }

    override suspend fun pair(verified: VerifiedDesktop, pin: String): PairResponse {
        val request = Request.Builder().url(verified.address.url("/v1/pair"))
            .post(json.encodeToString(PinRequest(pin)).toRequestBody("application/json".toMediaType()))
            .build()
        return execute<PairResponse>(
            verified.fingerprint,
            request,
            unauthorized = AgentFailure.PIN_REJECTED,
            responseFailure = AgentFailure.PAIRING_OUTCOME_UNKNOWN,
            networkFailure = AgentFailure.PAIRING_OUTCOME_UNKNOWN,
        ).also {
            if (it.id != verified.fingerprint || it.version != 1 || it.name.isBlank() || !it.secret.isAgentHex(32)) {
                throw AgentException(AgentFailure.PAIRING_OUTCOME_UNKNOWN)
            }
        }
    }

    override suspend fun hello(pairing: SavedDesktopPairing, address: AgentAddress): AgentIdentity =
        signed<AgentIdentity>(pairing, address, "/v1/hello").also {
            if (it.id != pairing.fingerprint || it.version != 1 || it.name.isBlank()) {
                throw AgentException(AgentFailure.UNVERIFIED)
            }
        }

    override suspend fun installed(pairing: SavedDesktopPairing, address: AgentAddress): Map<Long, Long> {
        val report = signed<InstalledResponse>(pairing, address, "/v1/installed")
        val games = LinkedHashMap<Long, Long>(report.installed.size)
        for (entry in report.installed) {
            if (entry.appId !in 1L..0xFFFF_FFFFL || entry.sizeBytes < 0 ||
                games.put(entry.appId, entry.sizeBytes) != null
            ) {
                throw AgentException(AgentFailure.REPORT_UNAVAILABLE)
            }
        }
        return games
    }

    override suspend fun launch(pairing: SavedDesktopPairing, address: AgentAddress, appId: Long): LaunchResponse {
        require(appId in 1L..0xFFFF_FFFFL)
        val bytes = json.encodeToString(LaunchRequest(appId)).encodeToByteArray()
        val body = bytes.toRequestBody("application/json".toMediaType())
        val oneShot = object : RequestBody() {
            override fun contentType() = body.contentType()
            override fun contentLength() = body.contentLength()
            override fun writeTo(sink: okio.BufferedSink) = body.writeTo(sink)
            override fun isOneShot() = true
        }
        val request = signedRequest(pairing, address, "/v1/launch", "POST", bytes).post(oneShot).build()
        val sending = AtomicBoolean()
        val events = object : EventListener() {
            override fun requestHeadersStart(call: Call) { sending.set(true) }
        }
        val unknown = AgentFailure.LAUNCH_OUTCOME_UNKNOWN
        return exchange(pairing.fingerprint, request, events, networkFailure = { failure ->
            if (sending.get()) AgentException(unknown, failure) else transportFailure(failure)
        }) { response ->
            when (response.code) {
                401 -> throw AgentException(AgentFailure.AUTHENTICATION_FAILED)
                404 -> LaunchResponse.RouteAbsent
                else -> {
                    val result = decode<LaunchResult>(response, unknown, 1024)
                    when {
                        response.code == 202 && result.status == "accepted" && result.reason == null ->
                            LaunchResponse.Accepted
                        result.status != "refused" -> throw AgentException(unknown)
                        response.code == 400 && result.reason == "invalid_request" ->
                            LaunchResponse.Refused.INVALID_REQUEST
                        response.code == 409 && result.reason == "not_installed" ->
                            LaunchResponse.Refused.NOT_INSTALLED
                        response.code == 503 && result.reason == "installation_unavailable" ->
                            LaunchResponse.Refused.INSTALLATION_UNAVAILABLE
                        response.code == 503 && result.reason == "invocation_failed" ->
                            LaunchResponse.Refused.INVOCATION_FAILED
                        response.code == 503 && result.reason == "nonce_persistence_failed" ->
                            LaunchResponse.Refused.NONCE_PERSISTENCE_FAILED
                        else -> throw AgentException(unknown)
                    }
                }
            }
        }
    }

    private suspend inline fun <reified T> signed(
        pairing: SavedDesktopPairing,
        address: AgentAddress,
        path: String,
    ): T = execute(
        pairing.fingerprint,
        signedRequest(pairing, address, path).build(),
        AgentFailure.AUTHENTICATION_FAILED,
    )

    private fun signedRequest(
        pairing: SavedDesktopPairing,
        address: AgentAddress,
        path: String,
        method: String = "GET",
        body: ByteArray = byteArrayOf(),
    ): Request.Builder {
        val timestamp = (nowMillis() / 1_000L).toString()
        val nonce = ByteArray(16).also(random::nextBytes).toHexString()
        val signingKey = pairing.secret.hexToByteArray()
        return Request.Builder().url(address.url(path))
            .header("X-Backlogium-Timestamp", timestamp)
            .header("X-Backlogium-Nonce", nonce)
            .header("X-Backlogium-Signature", signAgentRequest(signingKey, method, path, body, timestamp, nonce))
    }

    private suspend inline fun <reified T> execute(
        fingerprint: String,
        request: Request,
        unauthorized: AgentFailure,
        responseFailure: AgentFailure = AgentFailure.REPORT_UNAVAILABLE,
        networkFailure: AgentFailure = AgentFailure.UNREACHABLE,
    ): T = exchange(fingerprint, request, networkFailure = { transportFailure(it, networkFailure) }) {
        if (it.code == 401) throw AgentException(unauthorized)
        if (!it.isSuccessful) throw AgentException(responseFailure)
        decode<T>(it, responseFailure, 2L * 1024 * 1024)
    }

    private inline fun <reified T> decode(response: Response, failure: AgentFailure, maxBytes: Long): T {
        val source = response.body?.source() ?: throw AgentException(failure)
        if (source.request(maxBytes + 1)) throw AgentException(failure)
        return try {
            json.decodeFromString<T>(source.readUtf8())
        } catch (invalid: SerializationException) {
            throw AgentException(failure, invalid)
        }
    }

    private suspend fun <T> exchange(
        fingerprint: String,
        request: Request,
        events: EventListener = EventListener.NONE,
        networkFailure: (IOException) -> AgentException,
        read: (Response) -> T,
    ): T {
        val trust = AgentTrust(fingerprint)
        // The pin is the endpoint identity. IP addresses and hostnames can change.
        val pinnedClient = client.newBuilder()
            .sslSocketFactory(trust.sslContext().socketFactory, trust)
            .hostnameVerifier { _, _ -> true }
            .eventListener(events)
            .build()
        val call = pinnedClient.newCall(request)
        return try {
            suspendCancellableCoroutine<T> { continuation ->
                continuation.invokeOnCancellation { call.cancel() }
                call.enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        continuation.resumeWith(Result.failure(networkFailure(e)))
                    }

                    override fun onResponse(call: Call, response: Response) {
                        val result: Result<T> = try {
                            Result.success(response.use(read))
                        } catch (failure: AgentException) {
                            Result.failure(failure)
                        } catch (failure: IOException) {
                            Result.failure(networkFailure(failure))
                        } catch (failure: Exception) {
                            Result.failure(failure)
                        }
                        continuation.resumeWith(result)
                    }
                })
            }
        } finally {
            // Android's TLS socket can write close_notify when the pool closes it.
            withContext(Dispatchers.IO + NonCancellable) { pinnedClient.connectionPool.evictAll() }
        }
    }

    private fun transportFailure(
        failure: IOException,
        networkFailure: AgentFailure = AgentFailure.UNREACHABLE,
    ): AgentException =
        AgentException(
            if (failure is SSLException) AgentFailure.UNVERIFIED else networkFailure,
            failure,
        )

    @Serializable
    private data class PinRequest(val pin: String)

    @Serializable
    private data class LaunchRequest(val appId: Long)

    @Serializable
    private data class LaunchResult(val status: String, val reason: String? = null)

    @Serializable
    private data class InstalledResponse(val installed: List<InstalledEntry>)

    @Serializable
    private data class InstalledEntry(val appId: Long, val sizeBytes: Long)
}

private class AgentTrust(private val expectedFingerprint: String?) : X509TrustManager {
    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()

    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String): Unit =
        throw CertificateException("Client certificates are unsupported")

    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
        val leaf = chain.firstOrNull() ?: throw CertificateException("Missing desktop certificate")
        leaf.checkValidity()
        if (expectedFingerprint != null && certificateFingerprint(leaf.encoded) != expectedFingerprint) {
            throw CertificateException("Desktop certificate changed")
        }
    }

    fun sslContext(): SSLContext = SSLContext.getInstance("TLS").apply {
        init(null, arrayOf(this@AgentTrust), null)
    }
}

private fun certificateFingerprint(der: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(der).toHexString()

internal fun signAgentRequest(
    key: ByteArray,
    method: String,
    target: String,
    body: ByteArray,
    timestamp: String,
    nonce: String,
): String {
    val canonical = listOf(method, target, certificateFingerprint(body), timestamp, nonce).joinToString("\n")
    return Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }
        .doFinal(canonical.toByteArray(Charsets.UTF_8)).toHexString()
}
