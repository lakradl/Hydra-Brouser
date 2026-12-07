package com.example.browser

import android.webkit.WebView
import com.example.data.UrlUtils
import com.example.data.UserscriptEntity

object UserscriptEngine {

    fun matchesUrl(pattern: String, url: String): Boolean {
        val cleanPattern = pattern.trim()
        if (cleanPattern.isEmpty() || cleanPattern == "*" || cleanPattern == "*://*/*") return true
        if (UrlUtils.isNewTabUrl(url)) return false

        // Support simple host shorthand like "example.com"
        if (!cleanPattern.contains("*") && !cleanPattern.contains("://")) {
            val host = UrlUtils.extractHost(url).lowercase()
            return host == cleanPattern.lowercase() || host.endsWith(".${cleanPattern.lowercase()}")
        }

        val regexStr = buildString {
            append("^")
            cleanPattern.forEach { ch ->
                when (ch) {
                    '*' -> append(".*")
                    '.', '?', '+', '(', ')', '[', ']', '{', '}', '^', '$', '|', '\\' -> {
                        append('\\')
                        append(ch)
                    }
                    else -> append(ch)
                }
            }
            append("$")
        }
        return try {
            Regex(regexStr, RegexOption.IGNORE_CASE).matches(url)
        } catch (_: Exception) {
            false
        }
    }

    fun injectMatchingScripts(
        webView: WebView,
        url: String,
        scripts: List<UserscriptEntity>
    ): Int {
        if (UrlUtils.isNewTabUrl(url)) return 0
        var injected = 0
        scripts.filter { it.isEnabled && matchesUrl(it.matchPattern, url) }.forEach { script ->
            val wrapped = """
                (function() {
                  try {
                    ${script.code}
                  } catch (hydraErr) {
                    console.warn('Hydra Userscript [${script.name.replace("'", "")}] error:', hydraErr);
                  }
                })();
            """.trimIndent()
            webView.evaluateJavascript(wrapped, null)
            injected++
        }
        return injected
    }

    fun applyDarkWebsiteFallbackCss(webView: WebView, enabled: Boolean) {
        val script = if (enabled) {
            """
            (function() {
              var id = 'hydra-dark-website-fallback';
              if (!document.getElementById(id)) {
                var style = document.createElement('style');
                style.id = id;
                style.textContent = 'html { color-scheme: dark !important; }';
                (document.head || document.documentElement).appendChild(style);
              }
            })();
            """.trimIndent()
        } else {
            """
            (function() {
              var el = document.getElementById('hydra-dark-website-fallback');
              if (el) el.remove();
            })();
            """.trimIndent()
        }
        webView.evaluateJavascript(script, null)
    }

    /**
     * Installs a tiny helper hook to convert blob: download links into data: URLs so
     * WebView downloads initiated via Blob URLs succeed smoothly in DownloadEngine.
     */
    fun installBlobDownloadBridgeScript(webView: WebView) {
        val script = """
            (function() {
              if (window.__hydraBlobHookInstalled) return;
              window.__hydraBlobHookInstalled = true;
              window.__hydraFetchBlob = function(blobUrl, mimeType, fileName) {
                fetch(blobUrl).then(function(r) { return r.blob(); }).then(function(blob) {
                  var reader = new FileReader();
                  reader.onloadend = function() {
                    if (window.HydraBlobBridge && reader.result) {
                      window.HydraBlobBridge.onBlobDataReady(reader.result, fileName || '', mimeType || blob.type || 'application/octet-stream');
                    }
                  };
                  reader.readAsDataURL(blob);
                }).catch(function(err) {
                  if (window.HydraBlobBridge) {
                    window.HydraBlobBridge.onBlobError(String(err));
                  }
                });
              };
            })();
        """.trimIndent()
        webView.evaluateJavascript(script, null)
    }
}
