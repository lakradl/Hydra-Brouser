package com.example.data

import android.net.Uri
import java.net.URLEncoder

enum class SearchEngine(
    val key: String,
    val displayName: String,
    val queryTemplate: String,
    val homeUrl: String
) {
    DUCKDUCKGO("duckduckgo", "DuckDuckGo", "https://duckduckgo.com/?q=%s", "https://duckduckgo.com"),
    GOOGLE("google", "Google", "https://www.google.com/search?q=%s", "https://www.google.com"),
    BRAVE("brave", "Brave Search", "https://search.brave.com/search?q=%s", "https://search.brave.com"),
    STARTPAGE("startpage", "Startpage", "https://www.startpage.com/do/search?q=%s", "https://www.startpage.com"),
    BING("bing", "Bing", "https://www.bing.com/search?q=%s", "https://www.bing.com"),
    QWANT("qwant", "Qwant", "https://www.qwant.com/?q=%s", "https://www.qwant.com");

    fun buildSearchUrl(query: String): String {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        return queryTemplate.replace("%s", encoded)
    }

    companion object {
        fun fromKey(key: String?): SearchEngine =
            entries.firstOrNull { it.key == key } ?: DUCKDUCKGO
    }
}

object UrlUtils {
    const val NEW_TAB_URL = "hydra://newtab"

    fun isNewTabUrl(url: String?): Boolean =
        url.isNullOrBlank() || url == NEW_TAB_URL || url == "about:blank"

    fun resolveInputToUrl(rawInput: String, searchEngine: SearchEngine): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return NEW_TAB_URL
        if (trimmed.equals(NEW_TAB_URL, ignoreCase = true)) return NEW_TAB_URL

        val lower = trimmed.lowercase()
        if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("file://")) {
            return trimmed
        }

        // Check if input looks like a domain or IP address (no whitespace, contains dot or localhost)
        val hasWhitespace = trimmed.any { it.isWhitespace() }
        val looksLikeHost = !hasWhitespace && (
            lower == "localhost" ||
                lower.startsWith("localhost:") ||
                (trimmed.contains(".") && !trimmed.startsWith(".") && !trimmed.endsWith("."))
            )
        return if (looksLikeHost) {
            "https://$trimmed"
        } else {
            searchEngine.buildSearchUrl(trimmed)
        }
    }

    /**
     * Normalizes a website address entered by the user (e.g. in "Pin webpage" dialog).
     * Never treats the title as URL; always normalizes the address string itself.
     */
    fun normalizePinUrl(rawAddress: String): String {
        val trimmed = rawAddress.trim()
        if (trimmed.isEmpty()) return ""
        val lower = trimmed.lowercase()
        return when {
            lower.startsWith("http://") || lower.startsWith("https://") -> trimmed
            else -> "https://$trimmed"
        }
    }

    /**
     * Canonical key used to check whether a page is already pinned in home_pins.
     */
    fun canonicalUrlKey(url: String): String {
        val normalized = normalizePinUrl(url).trim()
        return normalized.removeSuffix("/").lowercase()
    }

    fun extractHost(url: String): String {
        return try {
            val uri = Uri.parse(url)
            val host = uri.host
            if (!host.isNullOrBlank()) host.removePrefix("www.") else url
        } catch (_: Exception) {
            url
        }
    }

    fun extractOrigin(url: String): String? {
        return try {
            val uri = Uri.parse(url)
            val scheme = uri.scheme?.lowercase() ?: return null
            if (scheme != "http" && scheme != "https") return null
            val host = uri.host ?: return null
            val portPart = if (uri.port != -1) ":${uri.port}" else ""
            "$scheme://$host$portPart"
        } catch (_: Exception) {
            null
        }
    }

    fun deriveTitleFromUrl(url: String): String {
        val host = extractHost(url)
        return if (host.isNotBlank()) {
            host.substringBefore(".").replaceFirstChar { it.uppercase() }.ifBlank { host }
        } else {
            "Pinned Page"
        }
    }

    fun isSecureUrl(url: String): Boolean = url.startsWith("https://", ignoreCase = true)

    fun formatBytes(bytes: Long): String {
        if (bytes < 0L) return "Unknown size"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format("%.2f GB", bytes / gb)
            bytes >= mb -> String.format("%.2f MB", bytes / mb)
            bytes >= kb -> String.format("%.1f KB", bytes / kb)
            else -> "$bytes B"
        }
    }
}
