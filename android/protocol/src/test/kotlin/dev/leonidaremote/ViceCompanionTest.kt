package dev.leonidaremote

import dev.leonidaremote.vice.*
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files
import java.security.KeyStore
import java.security.MessageDigest
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import okhttp3.Protocol
import okhttp3.ResponseBody.Companion.toResponseBody

class ViceCompanionTest {
    private fun snapshot(state: String = "idle", operation: String = "null"): String =
        """{"schema":1,"release":"leonida-v0.6","availability":"ready","state":"$state","sessionId":${if (state == "hosting") "\"123\"" else "null"},"players":${if (state == "hosting") "1" else "null"},"operation":$operation,"message":"Console observation"}"""

    @Test fun endpointIsPrivateNumericTlsWithoutAmbiguity() {
        assertEquals("https://192.168.1.2:8766", viceEndpoint("https://192.168.1.2:8766/"))
        for (value in listOf("http://192.168.1.2:8766", "https://example.com:443", "https://8.8.8.8:443",
            "https://0.0.0.0:443", "https://192.168.01.2:443", "https://192.168.1.2", "https://192.168.1.2:443/?token=x",
            "https://user@192.168.1.2:443", "https://192.168.1.2:443/path", "https://[::1]:443")) {
            assertTrue(value, runCatching { viceEndpoint(value) }.isFailure)
        }
    }

    @Test fun resultsRequireExactReleaseActualIdAndOriginalPlayerLimit() {
        val json = kotlinx.serialization.json.Json
        assertEquals("123", json.decodeFromString<ViceCompanionSnapshot>(snapshot("hosting", "\"confirmed\"")).checked().sessionId)
        for (text in listOf(snapshot().replace("leonida-v0.6", "unknown"), snapshot("hosting").replace("\"players\":1", "\"players\":3"),
            snapshot("hosting", "\"pending\""), snapshot("hosting").replace("\"123\"", "\"00123\""))) {
            assertTrue(runCatching { json.decodeFromString<ViceCompanionSnapshot>(text).checked() }.isFailure)
        }
    }

    @Test fun hostRetrievesActualIdAndClearsPasswordWithControlledTransport() {
        val fixture = Fixture()
        fixture.client().use { client ->
            val notPaired = "private".toCharArray()
            assertTrue(runCatching { client.host("Synthetic", notPaired) }.isFailure)
            assertTrue(notPaired.all { it == '\u0000' })
            fixture.enqueue(snapshot())
            assertTrue(client.status().canCommand)
            fixture.enqueue(snapshot("hosting", "\"confirmed\""))
            val password = "private".toCharArray()
            assertEquals("123", client.host("Synthetic", password).sessionId)
            assertTrue(password.all { it == '\u0000' })
            assertEquals("/vice/v1/status", fixture.requests[0].url.encodedPath)
            val host = fixture.requests[1]
            assertEquals("Bearer $TOKEN", host.header("Authorization"))
            assertEquals("/vice/v1/host", host.url.encodedPath)
            val buffer = okio.Buffer(); host.body!!.writeTo(buffer)
            assertTrue(buffer.readUtf8().contains("\"password\":\"private\""))
            assertEquals("application/json", host.body!!.contentType().toString())
            assertTrue(runCatching { client.host("Duplicate", "private".toCharArray()) }.isFailure)
            assertEquals(2, fixture.requests.size)
            assertFalse(ViceInvitation.link("123").contains("private"))
        }
    }

    @Test fun disconnectNeverRetriesOrRetainsVerifiedStatusWithControlledTransport() {
        val fixture = Fixture()
        fixture.client().use { client ->
            fixture.enqueue(snapshot())
            client.status()
            fixture.responses.add(null)
            assertTrue(runCatching { client.join("123", "private".toCharArray()) }.isFailure)
            assertTrue(runCatching { client.join("123", "private".toCharArray()) }.isFailure)
            assertEquals(2, fixture.requests.size)
            fixture.enqueue(snapshot("hosting", "\"confirmed\""))
            assertEquals("hosting", client.status().state)
            fixture.enqueue(snapshot("idle", "\"confirmed\""))
            assertEquals("idle", client.leave().state)
        }
    }

    @Test fun malformedStatusIsRejectedWithoutSecretsWithControlledTransport() {
        val fixture = Fixture()
        fixture.client().use { client ->
            fixture.enqueue(snapshot().replace("\"schema\":1", "\"schema\":1,\"schema\":1"))
            val error = runCatching { client.status() }.exceptionOrNull()
            assertNotNull(error)
            assertFalse(error.toString().contains(TOKEN))
            fixture.enqueue("x".repeat(4097))
            assertTrue(runCatching { client.status() }.isFailure)
        }
    }

    @Test fun exactCertificatePinAcceptsOnlyTheSelectedFixture() = tls { _, pin, certificate ->
        vicePinnedTrust(pin).checkServerTrusted(arrayOf(certificate), "RSA")
        assertTrue(runCatching { vicePinnedTrust("0".repeat(64)).checkServerTrusted(arrayOf(certificate), "RSA") }.isFailure)
        assertTrue(runCatching { vicePinnedTrust(pin).checkServerTrusted(emptyArray(), "RSA") }.isFailure)
    }

    @Test fun failureMessagesAreFixedAndNeverEchoCredentials() {
        val fixture = Fixture()
        fixture.client().use { client ->
            fixture.code = 401
            fixture.enqueue("Untrusted server body $TOKEN")
            assertEquals("Pairing token rejected. Pair again with the private companion.", runCatching { client.status() }.exceptionOrNull()?.message)
            fixture.failure = javax.net.ssl.SSLException("Untrusted network detail $TOKEN")
            assertEquals("TLS verification failed. Check the certificate fingerprint, IP address and validity.", runCatching { client.status() }.exceptionOrNull()?.message)
        }
    }

    /** Deterministic transport fixtures do not make any network or PS5 claim. */
    private class Fixture : Interceptor {
        val responses = mutableListOf<String?>()
        val requests = mutableListOf<Request>()
        var code = 200
        var failure: Exception? = null
        fun enqueue(text: String) { responses.add(text) }
        fun client() = ViceCompanionClient("https://127.0.0.1:8766", TOKEN, "0".repeat(64), this)
        override fun intercept(chain: Interceptor.Chain): Response {
            requests.add(chain.request())
            failure?.let { throw it }
            val text = responses.removeAt(0) ?: throw java.io.IOException("Synthetic disconnection")
            return Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("Fixture").body(text.toResponseBody()).build()
        }
    }

    private fun tls(block: (MockWebServer, String, java.security.cert.X509Certificate) -> Unit) {
        val folder = Files.createTempDirectory("vice-tls-fixture").toFile()
        try {
            val store = folder.resolve("fixture.p12")
            val process = ProcessBuilder(java.io.File(System.getProperty("java.home"), "bin/keytool").path,
                "-genkeypair", "-alias", "fixture", "-keyalg", "RSA", "-keysize", "2048", "-storetype", "PKCS12",
                "-keystore", store.path, "-storepass", "synthetic-only", "-keypass", "synthetic-only", "-dname", "CN=127.0.0.1",
                "-ext", "SAN=IP:127.0.0.1", "-validity", "2", "-noprompt").redirectErrorStream(true).start()
            process.inputStream.readBytes()
            check(process.waitFor() == 0)
            val keys = KeyStore.getInstance("PKCS12").apply { store.inputStream().use { load(it, "synthetic-only".toCharArray()) } }
            val managers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(keys, "synthetic-only".toCharArray()) }
            val ssl = SSLContext.getInstance("TLS").apply { init(managers.keyManagers, null, null) }
            val pin = MessageDigest.getInstance("SHA-256").digest(keys.getCertificate("fixture").encoded).joinToString("") { "%02x".format(it) }
            MockWebServer().use { server ->
                server.useHttps(ssl.socketFactory, false)
                server.start(java.net.InetAddress.getByName("127.0.0.1"), 0)
                block(server, pin, keys.getCertificate("fixture") as java.security.cert.X509Certificate)
            }
        } finally { folder.deleteRecursively() }
    }

    companion object { private const val TOKEN = "synthetic_pairing_token_0123456789abcdef" }
}
