package com.example.backlogium.data.agent

import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import java.util.concurrent.TimeUnit

class AgentProtocolTest {
    private val protocol = AgentProtocol(Json)

    @Test
    fun mismatchedCertificateNeverReceivesThePinOrAReportRequest() = runTest {
        tlsServer().use { trusted ->
            tlsServer().use { other ->
                val verified = protocol.verify(trusted.address())
                assertEquals(0, trusted.requestCount)
                val error = runCatching {
                    protocol.pair(VerifiedDesktop(other.address(), verified.fingerprint), "123456")
                }.exceptionOrNull()
                assertEquals(AgentFailure.UNVERIFIED, (error as AgentException).failure)

                val pairing = SavedDesktopPairing(
                    "test", verified.fingerprint, "Test PC", other.address().authority, "00".repeat(32),
                )
                val reportError = runCatching { protocol.installed(pairing, other.address()) }.exceptionOrNull()
                assertEquals(AgentFailure.UNVERIFIED, (reportError as AgentException).failure)
                assertEquals(0, other.requestCount)
            }
        }
    }

    @Test
    fun pinnedTransportPairsAndSignsReadOnlyRequests() = runTest {
        tlsServer().use { server ->
            val verified = protocol.verify(server.address())
            val testSecret = "00".repeat(32)
            val identity = """"id":"${verified.fingerprint}","name":"Test PC","version":1"""
            server.enqueue(MockResponse().setBody("""{$identity,"secret":"$testSecret"}"""))
            val response = protocol.pair(verified, "123456")
            assertEquals(testSecret, response.secret)
            val request = server.takeRequest()
            assertEquals("/v1/pair", request.path)
            assertEquals("""{"pin":"123456"}""", request.body.readUtf8())

            val pairing = SavedDesktopPairing("test", response.id, response.name, server.address().authority, response.secret)
            server.enqueue(MockResponse().setBody("""{"installed":[]}"""))
            assertTrue(protocol.installed(pairing, server.address()).isEmpty())
            val report = server.takeRequest()
            assertEquals("/v1/installed", report.path)
            assertEquals("GET", report.method)
            assertEquals(
                signAgentRequest(
                    ByteArray(32), "GET", "/v1/installed", byteArrayOf(),
                    requireNotNull(report.getHeader("X-Backlogium-Timestamp")),
                    requireNotNull(report.getHeader("X-Backlogium-Nonce")),
                ),
                report.getHeader("X-Backlogium-Signature"),
            )
            server.enqueue(MockResponse().setResponseCode(503))
            val error = runCatching { protocol.installed(pairing, server.address()) }.exceptionOrNull()
            assertEquals(AgentFailure.REPORT_UNAVAILABLE, (error as AgentException).failure)
        }
    }

    @Test
    fun canceledHelloStopsCallsWaitingForHeadersOrBodyAndAllowsRecovery() = runTest {
        val identityTemplate = """{"id":"%s","name":"Test PC","version":1}"""
        for (delayBody in listOf(false, true)) {
            tlsServer().use { server ->
                val verified = protocol.verify(server.address())
                val pairing = SavedDesktopPairing(
                    "test", verified.fingerprint, "Test PC", server.address().authority, "00".repeat(32),
                )
                val identity = identityTemplate.format(verified.fingerprint)
                val delayed = MockResponse().setBody(identity)
                if (delayBody) {
                    delayed.setBodyDelay(3, TimeUnit.SECONDS)
                } else {
                    delayed.setHeadersDelay(3, TimeUnit.SECONDS)
                }
                server.enqueue(delayed)

                val startedAt = System.nanoTime()
                val failure = withContext(Dispatchers.Default) {
                    runCatching { withTimeout(300) { protocol.hello(pairing, server.address()) } }.exceptionOrNull()
                }
                val elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt)

                assertTrue(failure is TimeoutCancellationException)
                assertTrue("canceled ${if (delayBody) "body" else "headers"} call took ${elapsedMillis}ms", elapsedMillis < 2_000)
                assertEquals("/v1/hello", server.takeRequest(1, TimeUnit.SECONDS)?.path)

                server.enqueue(MockResponse().setBody(identity))
                assertEquals("Test PC", protocol.hello(pairing, server.address()).name)
            }
        }
    }

    @Test
    fun lostPairResponseIsReportedAsAnUnknownPairingOutcome() = runTest {
        tlsServer().use { server ->
            val verified = protocol.verify(server.address())
            server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))

            val failure = runCatching { protocol.pair(verified, "123456") }.exceptionOrNull()

            assertEquals(AgentFailure.PAIRING_OUTCOME_UNKNOWN, (failure as AgentException).failure)
        }
    }

    @Test
    fun clockSkewIsRejectedAndRecoversWithTheSamePairing() = runTest {
        val secret = ByteArray(32)
        val protocol = AgentProtocol(Json)
        var clientNow = System.currentTimeMillis() - 180_000L
        protocol.nowMillis = { clientNow }

        tlsServer().use { server ->
            val verified = protocol.verify(server.address())
            val pairing = SavedDesktopPairing(
                "test", verified.fingerprint, "Test PC", server.address().authority, "00".repeat(32),
            )
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val timestamp = request.getHeader("X-Backlogium-Timestamp")
                        ?: return MockResponse().setResponseCode(401)
                    val nonce = request.getHeader("X-Backlogium-Nonce")
                        ?: return MockResponse().setResponseCode(401)
                    val signature = request.getHeader("X-Backlogium-Signature")
                        ?: return MockResponse().setResponseCode(401)
                    if (signature != signAgentRequest(
                            secret,
                            requireNotNull(request.method),
                            requireNotNull(request.path),
                            byteArrayOf(),
                            timestamp,
                            nonce,
                        ) || abs(timestamp.toLong() - System.currentTimeMillis() / 1_000L) > 120
                    ) {
                        return MockResponse().setResponseCode(401).setBody("authentication required")
                    }
                    return MockResponse().setBody("""{"installed":[]}""")
                }
            }

            val staleFailure = runCatching { protocol.installed(pairing, server.address()) }.exceptionOrNull()
            assertEquals(AgentFailure.AUTHENTICATION_FAILED, (staleFailure as AgentException).failure)
            val staleRequest = server.takeRequest()
            assertEquals(
                signAgentRequest(
                    secret,
                    "GET",
                    "/v1/installed",
                    byteArrayOf(),
                    requireNotNull(staleRequest.getHeader("X-Backlogium-Timestamp")),
                    requireNotNull(staleRequest.getHeader("X-Backlogium-Nonce")),
                ),
                staleRequest.getHeader("X-Backlogium-Signature"),
            )

            clientNow = System.currentTimeMillis()
            assertTrue(protocol.installed(pairing, server.address()).isEmpty())
            server.takeRequest()
            assertEquals("00".repeat(32), pairing.secret)
        }
    }

    @Test
    fun launchSignsTheExactBodyAndNeverResendsAfterPossibleDelivery() = runTest {
        tlsServer().use { server ->
            val verified = protocol.verify(server.address())
            val pairing = SavedDesktopPairing(
                "test", verified.fingerprint, "Test PC", server.address().authority, "00".repeat(32),
            )
            val cases = listOf(
                Triple(202, """{"status":"accepted"}""", LaunchResponse.Accepted),
                Triple(409, """{"status":"refused","reason":"not_installed"}""", LaunchResponse.Refused.NOT_INSTALLED),
                Triple(400, """{"status":"refused","reason":"invalid_request"}""", LaunchResponse.Refused.INVALID_REQUEST),
                Triple(503, """{"status":"refused","reason":"installation_unavailable"}""", LaunchResponse.Refused.INSTALLATION_UNAVAILABLE),
                Triple(503, """{"status":"refused","reason":"invocation_failed"}""", LaunchResponse.Refused.INVOCATION_FAILED),
                Triple(503, """{"status":"refused","reason":"nonce_persistence_failed"}""", LaunchResponse.Refused.NONCE_PERSISTENCE_FAILED),
                Triple(404, "", LaunchResponse.RouteAbsent),
            )
            for ((code, response, outcome) in cases) {
                server.enqueue(MockResponse().setResponseCode(code).setBody(response).setHeader("Retry-After", 0))
                assertEquals(outcome, protocol.launch(pairing, server.address(), 0xFFFF_FFFFL))
                val sent = server.takeRequest()
                val bytes = sent.body.readByteArray()
                assertEquals("POST", sent.method)
                assertEquals("/v1/launch", sent.path)
                assertEquals("""{"appId":4294967295}""", bytes.decodeToString())
                assertEquals(
                    signAgentRequest(
                        ByteArray(32), "POST", "/v1/launch", bytes,
                        requireNotNull(sent.getHeader("X-Backlogium-Timestamp")),
                        requireNotNull(sent.getHeader("X-Backlogium-Nonce")),
                    ),
                    sent.getHeader("X-Backlogium-Signature"),
                )
            }
            server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
            server.enqueue(MockResponse().setResponseCode(307).setHeader("Location", "/wrong"))
            server.enqueue(MockResponse().setResponseCode(202).setBody("""{"status":"refused"}"""))
            repeat(3) {
                val e = runCatching { protocol.launch(pairing, server.address(), 42) }.exceptionOrNull()
                assertEquals(AgentFailure.LAUNCH_OUTCOME_UNKNOWN, (e as AgentException).failure)
                assertEquals("/v1/launch", server.takeRequest().path)
            }
            assertEquals(cases.size + 3, server.requestCount)
        }
    }

    @Test
    fun launchRejectsAnUnpinnedDesktopBeforeSending() = runTest {
        tlsServer().use { server ->
            val pairing = SavedDesktopPairing(
                "test", "aa".repeat(32), "Test PC", server.address().authority, "00".repeat(32),
            )
            val e = runCatching { protocol.launch(pairing, server.address(), 42) }.exceptionOrNull()
            assertEquals(AgentFailure.UNVERIFIED, (e as AgentException).failure)
            assertEquals(0, server.requestCount)
        }
    }

    private fun tlsServer(): MockWebServer {
        val certificate = HeldCertificate.Builder().commonName("Test Desktop").build()
        val tls = HandshakeCertificates.Builder().heldCertificate(certificate).build()
        return MockWebServer().apply {
            useHttps(tls.sslSocketFactory(), false)
            start()
        }
    }

    private fun MockWebServer.address() = AgentAddress(hostName, port)
}
