package com.example.download

import android.net.Uri
import android.webkit.MimeTypeMap
import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DownloadFilenameUtils {

    private val ILLEGAL_CHARS_REGEX = Regex("""[\\/:*?"<>|\u0000-\u001F]""")
    private val RFC5987_REGEX = Regex("""filename\*\s*=\s*(?:UTF-8''|utf-8'')([^;]+)""", RegexOption.IGNORE_CASE)
    private val STANDARD_DISPOSITION_REGEX = Regex("""filename\s*=\s*"?([^";]+)"?""", RegexOption.IGNORE_CASE)

    fun resolveFileName(
        url: String,
        contentDisposition: String?,
        mimeType: String?
    ): String {
        val fromDisposition = parseContentDisposition(contentDisposition)
        val fromUrl = extractFileNameFromUrl(url)
        val candidate = when {
            !fromDisposition.isNullOrBlank() -> fromDisposition
            !fromUrl.isNullOrBlank() -> fromUrl
            else -> "download_${timestampStamp()}"
        }

        val sanitized = sanitize(candidate)
        if (sanitized.contains(".") && sanitized.substringAfterLast(".").length in 1..10) {
            return sanitized
        }

        val ext = extensionForMimeType(mimeType)
        return if (!ext.isNullOrBlank()) "$sanitized.$ext" else "$sanitized.bin"
    }

    fun parseContentDisposition(contentDisposition: String?): String? {
        if (contentDisposition.isNullOrBlank()) return null
        val rfc5987 = RFC5987_REGEX.find(contentDisposition)?.groupValues?.getOrNull(1)?.trim()
        if (!rfc5987.isNullOrBlank()) {
            return try {
                URLDecoder.decode(rfc5987, "UTF-8").trim()
            } catch (_: Exception) {
                rfc5987
            }
        }
        val std = STANDARD_DISPOSITION_REGEX.find(contentDisposition)?.groupValues?.getOrNull(1)?.trim()
        if (!std.isNullOrBlank()) {
            return std.trim('"', '\'')
        }
        return null
    }

    fun extractFileNameFromUrl(url: String): String? {
        return try {
            val uri = Uri.parse(url)
            val path = uri.path ?: return null
            val last = path.substringAfterLast("/").trim()
            if (last.isBlank()) null else URLDecoder.decode(last, "UTF-8")
        } catch (_: Exception) {
            null
        }
    }

    fun sanitize(rawName: String): String {
        val cleaned = rawName.trim()
            .replace(ILLEGAL_CHARS_REGEX, "_")
            .trim('.')
            .take(120)
        return cleaned.ifBlank { "download_${timestampStamp()}" }
    }

    fun withTimestamp(fileName: String, now: Date = Date()): String {
        val stamp = timestampStamp(now)
        val dotIndex = fileName.lastIndexOf('.')
        return if (dotIndex > 0 && dotIndex < fileName.length - 1) {
            val stem = fileName.substring(0, dotIndex)
            val ext = fileName.substring(dotIndex + 1)
            "${stem}_$stamp.$ext"
        } else {
            "${fileName}_$stamp"
        }
    }

    fun extensionForMimeType(mimeType: String?): String? {
        if (mimeType.isNullOrBlank()) return null
        val cleanMime = mimeType.substringBefore(";").trim().lowercase(Locale.US)
        if (cleanMime == "application/octet-stream") return null
        return when (cleanMime) {
            "application/pdf" -> "pdf"
            "application/zip" -> "zip"
            "application/vnd.android.package-archive" -> "apk"
            "text/plain" -> "txt"
            "text/html" -> "html"
            "image/jpeg" -> "jpg"
            "image/png" -> "png"
            "image/webp" -> "webp"
            "video/mp4" -> "mp4"
            "audio/mpeg" -> "mp3"
            else -> MimeTypeMap.getSingleton().getExtensionFromMimeType(cleanMime)
        }
    }

    private fun timestampStamp(date: Date = Date()): String {
        return SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(date)
    }
}
