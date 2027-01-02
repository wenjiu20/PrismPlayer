package com.prism.player.ui.screens

import com.prism.player.core.server.normalizeServerBaseUrl
import org.junit.Assert.*
import org.junit.Test

class ServerAddressTest {
    @Test fun localBackupsDoNotInheritPublicProtocol() {
        for (address in listOf("192.168.1.50", "192.168.1.50:8080", "nas.local", "media.lan", "[::1]")) {
            assertEquals("http://$address", normalizeServerBaseUrl(address, "https"))
        }
        assertEquals("https://nas.local:5667", normalizeServerBaseUrl("nas.local:5667", "http"))
        assertEquals("https://nas.local:8080", normalizeServerBaseUrl("https://nas.local:8080", "http"))
        assertEquals("https://public.example", normalizeServerBaseUrl("public.example", "https"))
    }

    @Test fun formAndBackupAgreeOnPastedAddresses() {
        for (raw in listOf("192.168.1.5:8096", "nas.local:5667", "2001:db8::1", "[::1]:8096",
            "https://nas.lan:8096/emby", "media.example/jellyfin")) {
            val form = ServerAddress("")
            form.accept(raw)
            assertEquals(raw, normalizeServerBaseUrl(raw), form.url)
        }
        val edit = ServerAddress("https://old.example")
        edit.accept("192.168.1.5:8096")
        assertEquals("http://192.168.1.5:8096", edit.url)
        for (bad in listOf("ftp://nas", "https://", "host:99999", "u:p@nas", "nas?query")) {
            assertEquals(bad, "", ServerAddress(bad).url)
        }
    }

    @Test fun manualProtocolOverridesPortInference() {
        val form = ServerAddress("nas.local")
        form.port = "5667"
        assertTrue(form.secure)
        form.port = "8096"
        assertFalse(form.secure)
        form.secure = true
        assertEquals("https://nas.local:8096", form.url)
        form.accept("http://nas.local:5667")
        assertEquals("http://nas.local:5667", form.url)
    }
}
