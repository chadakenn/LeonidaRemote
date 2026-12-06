package dev.leonidaremote

import dev.leonidaremote.loader.*
import dev.leonidaremote.research.*
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class LeonidaHttpStorageTest {
    private fun scenario(disconnect: Boolean) = runBlocking {
        val folder = System.getenv("LEONIDA_RESOURCES")
        assumeTrue("Private original required", !folder.isNullOrBlank())
        val pkg = File(folder, "LeonidaMenu_v0.5b.zip").inputStream().use { ReleaseZip.read(it) }
        val uploads = AtomicInteger(); val stored = AtomicBoolean(false)
        MockWebServer().use { server ->
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse = when {
                    request.path?.startsWith("/list_payloads") == true -> MockResponse().setBody(
                        """{"items":[{"slot":"b1","filename":"LeonidaLoader_v0.4b1.elf"}${if(stored.get()) ",{\"slot\":\"v05\",\"filename\":\"LeonidaLoader_v0.5b.elf\"}" else ""}]}""")
                    request.path?.startsWith("/manage:upload") == true -> {
                        uploads.incrementAndGet(); stored.set(true)
                        assertEquals("POST", request.method)
                        assertEquals("keep_both", request.requestUrl?.queryParameter("mode"))
                        assertEquals(pkg.filename, request.requestUrl?.queryParameter("filename"))
                        assertEquals("1", request.getHeader("X-PLDMGR-Request"))
                        assertEquals(pkg.profile.loaderSha256, sha256Hex(request.body.readByteArray()))
                        if (disconnect) MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST)
                        else MockResponse().setBody("stored")
                    }
                    else -> MockResponse().setResponseCode(409).setBody("Cross-version NEW check must not be used")
                }
            }
            server.start()
            val client = newManagerClient()
            try {
                val coordinator = LoaderCoordinator(HttpManagerApi(client), object : DirectSender {
                    override suspend fun send(host: String, port: Int, source: ByteSource, onProgress: (Long, Long) -> Unit): DirectSendResult = error("No launch")
                }, { LaunchGate() }, { false }, { true }) // Loopback is allowed only in this test.
                suspend fun install() = ReleaseInstallation.install(pkg, "b1", {
                    (coordinator.listStored("127.0.0.1", server.port) as LoaderCoordinator.Listed).inventory
                }) { name, bytes, slots, target ->
                    coordinator.uploadLeonida("127.0.0.1", server.port, name, bytes, slots, target) { _, _ -> }
                }
                val result = runCatching { install() }
                assertEquals(1, uploads.get())
                if (disconnect) {
                    assertTrue(result.isFailure)
                    // A later explicit inspection finds the stored file without resending it.
                    val recovered = install()
                    assertFalse(recovered.uploaded); assertEquals("v05", recovered.selected?.slot)
                    assertEquals(1, uploads.get())
                } else {
                    val verified = result.getOrThrow()
                    assertEquals("v05", verified.selected?.slot)
                    assertEquals(setOf("b1", "v05"), verified.inventory.items.map { it.slot }.toSet())
                }
            } finally {
                client.connectionPool.evictAll(); client.dispatcher.executorService.shutdown()
            }
        }
    }
    @Test fun privateKeepBothUsesExactOriginalNamesOnTheWire() { scenario(false) }
    @Test fun privateConnectionDropAfterUploadIsNeverRetried() { scenario(true) }
}
