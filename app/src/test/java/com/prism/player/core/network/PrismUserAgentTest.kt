package com.prism.player.core.network

import com.prism.player.BuildConfig
import com.prism.player.core.player.PRISM_DEFAULT_USER_AGENT
import com.prism.player.core.server.ClientIdentity
import com.prism.player.core.server.MediaServerConfig
import com.prism.player.core.server.ServerProtocol
import com.prism.player.core.server.normalizeServerBaseUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrismUserAgentTest {
    @Test
    fun defaultUserAgentMatchesBuildVersionAcrossCoreAndPlayer() {
        val expected = "Prism/${BuildConfig.VERSION_NAME} (Android)"
        assertEquals(expected, PrismUserAgent.init())
        assertEquals(expected, PrismUserAgent.default)
        assertEquals(expected, PRISM_DEFAULT_USER_AGENT)
        assertEquals(expected, PRISM_CORE_USER_AGENT)
        assertFalse(expected.contains("0.15.6"))
    }

    @Test
    fun resolveUsesTrimmedCustomUaOrFallsBackToDefault() {
        assertEquals(PrismUserAgent.default, PrismUserAgent.resolve(null))
        assertEquals(PrismUserAgent.default, PrismUserAgent.resolve(""))
        assertEquals(PrismUserAgent.default, PrismUserAgent.resolve("   "))
        assertEquals("CustomUA/2.0", PrismUserAgent.resolve("  CustomUA/2.0  "))
    }

    @Test
    fun formatFallsBackWhenBlankAndPreservesAuthIdentityFormat() {
        assertEquals("Prism/0.0.0 (Android)", PrismUserAgent.format("  "))
        assertEquals("Prism/1.2.3 (Android)", PrismUserAgent.format(" 1.2.3 "))
        val identity = ClientIdentity("install-1", "Phone", BuildConfig.VERSION_NAME)
        val auth = identity.header("srv-1", "alice", "tok")
        assertTrue(auth.contains("Client=\"Prism\""))
        assertTrue(auth.contains("Version=\"${BuildConfig.VERSION_NAME}\""))
    }

    @Test
    fun normalizeServerBaseUrlInfersHttpsForDomainsAndHttpForLanOrPlainPorts() {
        assertEquals("https://tengot.example.com", normalizeServerBaseUrl("tengot.example.com/"))
        assertEquals("https://tengot.example.com:443", normalizeServerBaseUrl("tengot.example.com:443/"))
        assertEquals("https://tengot.example.com:8443", normalizeServerBaseUrl("tengot.example.com:8443/"))
        assertEquals("http://tengot.example.com:8096", normalizeServerBaseUrl("tengot.example.com:8096/"))
        assertEquals("http://tengot.example.com:80", normalizeServerBaseUrl("tengot.example.com:80/"))
        assertEquals("http://192.168.1.5:8096", normalizeServerBaseUrl("192.168.1.5:8096"))
        assertEquals("http://192.168.1.5", normalizeServerBaseUrl("192.168.1.5"))
        assertEquals("https://a.com", normalizeServerBaseUrl("https://a.com/"))
        assertEquals("http://a.com", normalizeServerBaseUrl("http://a.com/"))
        assertEquals("", normalizeServerBaseUrl("   "))
        val cfg = MediaServerConfig(
            id = "srv-1",
            name = "Test",
            protocol = ServerProtocol.JELLYFIN,
            baseUrl = "https://main.com/",
            username = "alice",
            userId = "u1",
            accessToken = "tok",
            backupUrls = listOf("tengot.example.com/"),
            activeLineIndex = 1
        )
        assertEquals("https://tengot.example.com", cfg.effectiveBaseUrl())
    }
}
