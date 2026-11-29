package com.example.backlogium.data.agent

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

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
