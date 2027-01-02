package com.prism.player.core.player

import com.prism.player.core.network.PrismHttp
import com.prism.player.core.network.SignedUrlSession
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import org.junit.Assert.*
import org.junit.Test

class MpvRecoveryTest {
    private val base = MediaSource("https://media.example/Videos/1/stream?Static=true", "video", allowNativeRedirects = true)

    @Test fun supportsContainerAliasesAndFileEvidence() {
        for (hint in listOf("mov,mp4,m4a,3gp,3g2,mj2", "matroska,webm", " Matroska ", "MKV")) {
            assertTrue(hint, base.copy(containerHint = hint).canOpenDirectlyInMpv())
        }
        assertTrue(base.copy(containerHint = "strm", pathHint = "episode.mp4?token=a").canOpenDirectlyInMpv())
        assertTrue(base.copy(pathHint = "C:\\media\\film.MKV").canOpenDirectlyInMpv())
        assertFalse(base.copy(containerHint = "strm", pathHint = "episode.strm").canOpenDirectlyInMpv())
        assertFalse(base.canOpenDirectlyInMpv())
    }

    @Test fun discPlaylistAndTransportHintsOverrideOrdinaryContainer() {
        for (path in listOf("disc.iso", "a.m3u8?q=1", "live.mpd", "live.ts", "a.m2ts", "bdmv/index.bdmv", "BDMV/STREAM/clip.mkv")) {
            assertFalse(path, base.copy(containerHint = "mkv", pathHint = path).canOpenDirectlyInMpv())
        }
        assertFalse(base.copy(containerHint = "mkv, mpegts").canOpenDirectlyInMpv())
        assertFalse(base.copy(uri = "https://a/movie.ISO?x=1", containerHint = "mp4").canOpenDirectlyInMpv())
    }

    @Test fun onlyExplicitRedirectErrorsEnterNativeRetry() {
        for (error in listOf("Failed to open https://a/redirect", "decoder failed to open", "Connection reset by peer",
            "Connection timed out", "Failed to resolve hostname", "HTTP error 404 Not Found", "HTTP error 500")) {
            val reason = MpvNetworkFailure.parse(error)
            assertFalse(error, reason?.redirect == true)
            assertNull(reason?.authCode)
        }
        assertTrue(MpvNetworkFailure.parse("Too many redirects")!!.redirect)
        assertTrue(MpvNetworkFailure.parse("Failed to follow redirect")!!.redirect)
        assertEquals("HTTP 404", MpvNetworkFailure.parse("HTTP error 404 Not Found")?.message)
        for (code in listOf(401, 403, 410)) {
            assertEquals(code, MpvNetworkFailure.parse("Server returned $code")?.authCode)
        }
    }

    @Test fun retryBeforeFirstFramePreservesRequestedPause() {
        assertFalse(retryPaused(false, false, null, false))
        assertTrue(retryPaused(false, true, false, true))
        assertFalse(retryPaused(true, true, null, true))
        assertTrue(retryPaused(true, false, true, true))
    }

    @Test fun streamLavfOptionsDisableMultipleRequestsWhenUnverified() {
        assertTrue(mpvStreamLavfOptions(allowMultipleRequests = true).contains("multiple_requests=1"))
        assertFalse(mpvStreamLavfOptions(allowMultipleRequests = false).contains("multiple_requests"))
    }

    @Test fun verifiedDirectReflectsResolvedCdnResponse() {
        val origin = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val cdn = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val entry = "http://127.0.0.1:${origin.address.port}/stream"
        val failEntry = "http://127.0.0.1:${origin.address.port}/fail"
        val target = "http://127.0.0.1:${cdn.address.port}/file.mkv"
        origin.createContext("/stream") {
            it.responseHeaders.add("Location", target)
            it.sendResponseHeaders(307, -1)
            it.close()
        }
        origin.createContext("/fail") {
            it.sendResponseHeaders(500, -1)
            it.close()
        }
        cdn.createContext("/file.mkv") {
            it.responseHeaders.add("Content-Range", "bytes 0-1/100")
            it.sendResponseHeaders(206, 2)
            it.responseBody.use { body -> body.write(byteArrayOf(1, 2)) }
        }
        try {
            origin.start()
            cdn.start()
            val client = PrismHttp.builder().build()
            val resolved = SignedUrlSession(client, entry).resolveDirectUrlForPlayback()
            assertEquals(target, resolved.targetUrl)
            assertTrue(resolved.verifiedDirect)

            val nativeOpen = SignedUrlSession(client, entry).openWithNativeRedirects()
            assertFalse(nativeOpen.verifiedDirect)

            val failed = SignedUrlSession(client, failEntry).resolveDirectUrlForPlayback()
            assertFalse(failed.verifiedDirect)
        } finally {
            origin.stop(0)
            cdn.stop(0)
        }
    }
}
