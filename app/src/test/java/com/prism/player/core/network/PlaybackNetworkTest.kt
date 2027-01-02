package com.prism.player.core.network

import com.prism.player.core.player.MediaSource
import com.prism.player.core.player.StrmHeaderLogic
import com.prism.player.core.player.canOpenDirectlyInMpv
import com.prism.player.core.server.*
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import okhttp3.Request
import org.junit.Assert.*
import org.junit.Test

class PlaybackNetworkTest {
    @Test fun dedicatedUaOverridesLegacyAndNeverDuplicates() {
        val raw = "user-agent: old\nUser-Agent: Legacy/2\nReferer: example"
        assertEquals("Legacy/2", PrismUserAgent.forServer("", raw))
        assertEquals("Prism/3", PrismUserAgent.forServer(" Prism/3 ", raw))
        assertEquals(PrismUserAgent.default, PrismUserAgent.forServer("x\nbad", raw))
        assertEquals(mapOf("Referer" to "example"), StrmHeaderLogic.parseCustomHeaders(raw))
    }

    @Test fun addressesAreValidatedBeforeRequests() {
        assertEquals("https://192.168.1.1:8920", normalizeServerBaseUrl("192.168.1.1:8920"))
        assertEquals("https://8.8.8.8", normalizeServerBaseUrl("8.8.8.8"))
        assertEquals("https://[2001:db8::1]/emby", normalizeServerBaseUrl("2001:db8::1/emby"))
        assertEquals("http://[::1]:8096", normalizeServerBaseUrl("[::1]:8096"))
        assertEquals("https://nas:8096", normalizeServerBaseUrl("https://nas:8096"))
        for (bad in listOf("ftp://nas", "nas:99999", "user@host", "https://", "nas?x=1", "a#b", "nas:0", "bad:port")) {
            assertEquals(bad, "", normalizeServerBaseUrl(bad))
        }
    }

    @Test fun invalidBackupDoesNotRenumberValidOnes() {
        val server = MediaServerConfig("1", "test", ServerProtocol.EMBY, "https://main.local", "u", "u", "t",
            backupUrls = listOf("bad:invalid", "valid.local"), activeLineIndex = 2)
        assertEquals("http://valid.local", server.effectiveBaseUrl())
        assertEquals(2, server.copy(activeLineIndex = 0).nextValidLineIndex())
        assertNull(server.copy(backupUrls = listOf("broken:port")).nextValidLineIndex())
        assertEquals("https://main.local", server.copy(activeLineIndex = 1).effectiveBaseUrl())
    }

    @Test fun poolSharedButDispatchersIndependent() {
        val a = PrismHttp.builder().build()
        val b = PrismHttp.builder().build()
        assertSame(a.connectionPool, b.connectionPool)
        assertNotSame(a.dispatcher, b.dispatcher)
    }

    @Test fun homeFailureAndEmptySuccessAreDifferent() = runBlocking {
        assertNull(homeModule<List<String>> { error("offline") })
        assertEquals(emptyList<String>(), homeModule { emptyList<String>() })
        try {
            homeModule<Unit> { throw CancellationException() }
            fail("cancellation swallowed")
        } catch (_: CancellationException) { Unit }
    }

    @Test fun mpvBypassIsOptInAndExcludesSensitiveSources() {
        val item = MediaSource("https://media.example/stream", "film", containerHint = "mkv", allowNativeRedirects = true)
        assertTrue(item.canOpenDirectlyInMpv())
        assertFalse(item.copy(uri = "https://u:p@media.example/stream").canOpenDirectlyInMpv())
        assertFalse(item.copy(allowNativeRedirects = false).canOpenDirectlyInMpv())
        assertFalse(item.copy(authorization = "token").canOpenDirectlyInMpv())
        assertFalse(item.copy(customHeaders = mapOf("Cookie" to "id=x")).canOpenDirectlyInMpv())
        assertFalse(item.copy(isIsoHint = true).canOpenDirectlyInMpv())
        assertFalse(item.copy(uri = "https://a/b.m3u8?x=1").canOpenDirectlyInMpv())
        assertFalse(item.copy(entryUri = "https://other.test/").canOpenDirectlyInMpv())
    }

    @Test fun nativeOpenSkipsProbeAndRechecksEntryOnceOnAuthFailure() {
        val origin = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val cdn = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val entry = "http://127.0.0.1:${origin.address.port}/stream"
        val target = "http://127.0.0.1:${cdn.address.port}/file"
        val seen = CopyOnWriteArrayList<List<String>>()
        val auth = CopyOnWriteArrayList<String>()
        origin.createContext("/") {
            seen.add(it.requestHeaders["User-Agent"].orEmpty())
            it.responseHeaders.add("Location", target)
            it.sendResponseHeaders(it.requestURI.query?.toInt() ?: 307, -1)
            it.close()
        }
        cdn.createContext("/") {
            seen.add(it.requestHeaders["User-Agent"].orEmpty())
            auth.addAll(it.requestHeaders["Authorization"].orEmpty())
            it.responseHeaders.add("Content-Range", "bytes 0-1/100")
            it.sendResponseHeaders(206, 2)
            it.responseBody.use { body -> body.write(byteArrayOf(1, 2)) }
        }
        try {
            origin.start()
            cdn.start()
            val client = PrismHttp.builder().build()
            val session = SignedUrlSession(client, entry, headers = mapOf("User-Agent" to "Test/1"))
            assertEquals(entry, session.openWithNativeRedirects().targetUrl)
            assertTrue(seen.isEmpty())
            assertTrue(session.refreshOnAuthFailure(entry, 403) is RefreshResult.Refreshed)
            assertEquals(target, session.currentUrl)
            assertEquals(listOf(listOf("Test/1"), listOf("Test/1")), seen.toList())
            val failedOpen = SignedUrlSession(client, entry)
            failedOpen.openWithNativeRedirects()
            assertTrue(failedOpen.retryNativeOpen() is RefreshResult.Refreshed)
            assertTrue(failedOpen.retryNativeOpen() is RefreshResult.Exhausted)
            assertEquals(target, failedOpen.currentUrl)
            for (code in listOf(302, 307, 308)) {
                seen.clear()
                val req = Request.Builder().url("$entry?$code").header("User-Agent", PrismUserAgent.default)
                    .header("Authorization", "dummy").build()
                client.newCall(req).execute().use { assertEquals(206, it.code) }
                assertEquals(List(2) { listOf(PrismUserAgent.default) }, seen.toList())
                assertTrue(auth.isEmpty())
            }
        } finally {
            origin.stop(0)
            cdn.stop(0)
        }
    }
}
