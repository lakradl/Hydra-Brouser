package com.example

import com.example.browser.UserscriptEngine
import com.example.data.SearchEngine
import com.example.data.UrlUtils
import com.example.download.DownloadEngine
import com.example.download.DownloadFilenameUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Date

class ExampleUnitTest {

    @Test
    fun downloadFilenameUtils_parsesDispositionAndAddsTimestampOnRetry() {
        val name = DownloadFilenameUtils.parseContentDisposition(
            """attachment; filename="quarterly report.pdf""""
        )
        assertEquals("quarterly report.pdf", name)

        val rfc5987 = DownloadFilenameUtils.parseContentDisposition(
            "attachment; filename*=UTF-8''hydra%20manual.zip"
        )
        assertEquals("hydra manual.zip", rfc5987)

        val stamped = DownloadFilenameUtils.withTimestamp("archive.tar.gz", Date(1700000000000L))
        assertTrue(stamped.startsWith("archive.tar_"))
        assertTrue(stamped.endsWith(".gz"))
    }

    @Test
    fun downloadEngine_surfacesSpecificVpnErrorWhenVpnConnected() {
        val withVpn = DownloadEngine.buildSpecificErrorMessage(
            SocketTimeoutException("read timed out"),
            vpnActive = true
        )
        assertTrue(withVpn.contains("WireGuard VPN", ignoreCase = true))
        assertTrue(withVpn.contains("timed out", ignoreCase = true))

        val withoutVpn = DownloadEngine.buildSpecificErrorMessage(
            UnknownHostException("example.invalid"),
            vpnActive = false
        )
        assertTrue(withoutVpn.contains("resolve", ignoreCase = true))
        assertFalse(withoutVpn.contains("WireGuard VPN", ignoreCase = true))

        val http404 = DownloadEngine.buildSpecificErrorMessage(
            DownloadEngine.HttpStatusException(404, "Not Found"),
            vpnActive = false
        )
        assertTrue(http404.contains("404"))
    }

    @Test
    fun urlUtils_resolvesSearchVsDomainAndNormalizesPins() {
        assertEquals(
            "https://example.com",
            UrlUtils.resolveInputToUrl("example.com", SearchEngine.DUCKDUCKGO)
        )
        assertEquals(
            "https://duckduckgo.com/?q=hydra+browser",
            UrlUtils.resolveInputToUrl("hydra browser", SearchEngine.DUCKDUCKGO)
        )
        assertEquals(
            "https://news.ycombinator.com",
            UrlUtils.normalizePinUrl("news.ycombinator.com")
        )
    }

    @Test
    fun userscriptEngine_matchesGlobPatterns() {
        assertTrue(UserscriptEngine.matchesUrl("*", "https://example.com/page"))
        assertTrue(UserscriptEngine.matchesUrl("*://*.github.com/*", "https://docs.github.com/en"))
        assertFalse(UserscriptEngine.matchesUrl("*://*.github.com/*", "https://example.org/"))
    }
}
