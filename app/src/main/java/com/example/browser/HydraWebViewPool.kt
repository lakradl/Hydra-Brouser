package com.example.browser

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.example.data.BrowserSettings
import com.example.data.ProfileCookieStore
import com.example.data.UrlUtils
import com.example.data.UserscriptEntity
import com.example.vpn.WireGuardVpnManager
import java.io.ByteArrayInputStream
import java.util.concurrent.ConcurrentHashMap

data class BrowserTabState(
    val id: String,
    val profileId: Long,
    val title: String = "New Tab",
    val url: String = UrlUtils.NEW_TAB_URL,
    val isIncognito: Boolean = false,
    val groupId: Long? = null,
    val isDesktopMode: Boolean = false,
    val progress: Int = 100,
    val isLoading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val blockedAdsOnPage: Int = 0,
    val pageError: String? = null
)

data class PendingDownloadRequest(
    val url: String,
    val suggestedFileName: String,
    val contentDisposition: String?,
    val mimeType: String?,
    val contentLength: Long,
    val userAgent: String,
    val cookies: String,
    val referer: String
)

interface WebViewEventCallbacks {
    fun onPageStarted(tabId: String, url: String)
    fun onPageFinished(tabId: String, url: String, title: String, canGoBack: Boolean, canGoForward: Boolean)
    fun onTitleReceived(tabId: String, title: String)
    fun onProgressChanged(tabId: String, progress: Int)
    fun onPageError(tabId: String, description: String)
    fun onAdBlocked(tabId: String)
    fun onDownloadTriggered(request: PendingDownloadRequest)
    fun onOpenNewTabRequested(url: String, isIncognito: Boolean)
    fun onFileChooserRequested(callback: ValueCallback<Array<Uri>>, params: WebChromeClient.FileChooserParams)
    fun onFindMatchesUpdated(activeOrdinal: Int, totalMatches: Int)
    fun currentSettings(): BrowserSettings
    fun enabledUserscripts(): List<UserscriptEntity>
    fun onToastMessage(message: String)
}

class HydraWebViewPool(
    private val context: Context,
    private val cookieStore: ProfileCookieStore,
    private val vpnManager: WireGuardVpnManager
) {
    private val pool = ConcurrentHashMap<String, WebView>()

    @SuppressLint("SetJavaScriptEnabled")
    fun getOrCreate(
        tab: BrowserTabState,
        callbacks: WebViewEventCallbacks
    ): WebView {
        pool[tab.id]?.let { existing ->
            applySettings(existing, callbacks.currentSettings(), tab.isDesktopMode, tab.isIncognito)
            return existing
        }

        val webView = WebView(context).apply {
            layoutParams = android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        cookieStore.bindWebViewToProfile(webView, tab.profileId, tab.isIncognito)
        applySettings(webView, callbacks.currentSettings(), tab.isDesktopMode, tab.isIncognito)

        webView.addJavascriptInterface(
            object {
                @JavascriptInterface
                fun onBlobDataReady(dataUrl: String, fileName: String, mimeType: String) {
                    val ua = webView.settings.userAgentString ?: ""
                    callbacks.onDownloadTriggered(
                        PendingDownloadRequest(
                            url = dataUrl,
                            suggestedFileName = fileName.ifBlank { "download" },
                            contentDisposition = null,
                            mimeType = mimeType,
                            contentLength = -1L,
                            userAgent = ua,
                            cookies = "",
                            referer = webView.url ?: ""
                        )
                    )
                }

                @JavascriptInterface
                fun onBlobError(err: String) {
                    callbacks.onToastMessage("Could not export blob download: $err")
                }
            },
            "HydraBlobBridge"
        )

        webView.setFindListener { activeMatchOrdinal, numberOfMatches, _ ->
            callbacks.onFindMatchesUpdated(activeMatchOrdinal, numberOfMatches)
        }

        webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, contentLength ->
            if (url.startsWith("blob:", ignoreCase = true)) {
                val safeUrl = url.replace("'", "\\'")
                val safeMime = (mimeType ?: "").replace("'", "\\'")
                val guessName = com.example.download.DownloadFilenameUtils.resolveFileName(
                    url,
                    contentDisposition,
                    mimeType
                ).replace("'", "\\'")
                webView.evaluateJavascript(
                    "window.__hydraFetchBlob && window.__hydraFetchBlob('$safeUrl', '$safeMime', '$guessName');",
                    null
                )
                return@setDownloadListener
            }

            val cookies = try {
                CookieManager.getInstance().getCookie(url).orEmpty()
            } catch (_: Throwable) {
                ""
            }
            val resolvedName = com.example.download.DownloadFilenameUtils.resolveFileName(
                url = url,
                contentDisposition = contentDisposition,
                mimeType = mimeType
            )
            callbacks.onDownloadTriggered(
                PendingDownloadRequest(
                    url = url,
                    suggestedFileName = resolvedName,
                    contentDisposition = contentDisposition,
                    mimeType = mimeType,
                    contentLength = contentLength,
                    userAgent = userAgent.orEmpty().ifBlank { webView.settings.userAgentString.orEmpty() },
                    cookies = cookies,
                    referer = webView.url.orEmpty()
                )
            )
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val uri = request?.url ?: return false
                val scheme = uri.scheme?.lowercase() ?: return false
                if (scheme == "http" || scheme == "https" || scheme == "about" || scheme == "data" || scheme == "file") {
                    val settings = callbacks.currentSettings()
                    if (vpnManager.isKillSwitchBlocking(settings.vpnKillSwitch)) {
                        callbacks.onPageError(
                            tab.id,
                            "VPN Kill Switch is active — network traffic is blocked until WireGuard VPN connects."
                        )
                        return true
                    }
                    return false
                }
                // External app intents (mailto:, tel:, intent:, etc.)
                return try {
                    val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    true
                } catch (_: Throwable) {
                    true
                }
            }

            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                if (request == null) return null
                val settings = callbacks.currentSettings()

                // Enforce VPN Kill Switch on sub-resources as well
                if (vpnManager.isKillSwitchBlocking(settings.vpnKillSwitch)) {
                    return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                }

                // Ad-blocker (skip main frame so websites always render)
                if (settings.adBlockEnabled && !request.isForMainFrame && AdBlockerEngine.shouldBlock(request.url)) {
                    callbacks.onAdBlocked(tab.id)
                    return AdBlockerEngine.emptyBlockedResponse()
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                val safeUrl = url ?: return
                if (!UrlUtils.isNewTabUrl(safeUrl)) {
                    cookieStore.recordVisitedUrl(tab.profileId, safeUrl, tab.isIncognito)
                }
                callbacks.onPageStarted(tab.id, safeUrl)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                val wv = view ?: return
                val safeUrl = url ?: wv.url ?: return
                val settings = callbacks.currentSettings()

                UserscriptEngine.installBlobDownloadBridgeScript(wv)
                if (settings.darkWebsites) {
                    UserscriptEngine.applyDarkWebsiteFallbackCss(wv, true)
                }
                if (settings.userscriptsEnabled) {
                    UserscriptEngine.injectMatchingScripts(
                        webView = wv,
                        url = safeUrl,
                        scripts = callbacks.enabledUserscripts()
                    )
                }

                if (!tab.isIncognito) {
                    try {
                        CookieManager.getInstance().flush()
                    } catch (_: Throwable) {
                    }
                }

                callbacks.onPageFinished(
                    tabId = tab.id,
                    url = safeUrl,
                    title = wv.title?.takeIf { it.isNotBlank() } ?: UrlUtils.extractHost(safeUrl),
                    canGoBack = wv.canGoBack(),
                    canGoForward = wv.canGoForward()
                )
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                if (request?.isForMainFrame == true) {
                    val desc = error?.description?.toString() ?: "Page failed to load"
                    val vpnHint = if (vpnManager.isVpnConnected()) {
                        " (Built-in WireGuard VPN is active — check VPN tunnel or disconnect)"
                    } else ""
                    callbacks.onPageError(tab.id, "$desc$vpnHint")
                }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                callbacks.onProgressChanged(tab.id, newProgress)
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) {
                    callbacks.onTitleReceived(tab.id, title)
                }
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: android.os.Message?
            ): Boolean {
                val settings = callbacks.currentSettings()
                if (settings.blockPopups && !isUserGesture) {
                    callbacks.onToastMessage("Popup blocked")
                    return false
                }
                val href = view?.hitTestResult?.extra
                if (!href.isNullOrBlank()) {
                    callbacks.onOpenNewTabRequested(href, tab.isIncognito)
                }
                return false
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                if (filePathCallback == null || fileChooserParams == null) return false
                callbacks.onFileChooserRequested(filePathCallback, fileChooserParams)
                return true
            }
        }

        pool[tab.id] = webView
        if (!UrlUtils.isNewTabUrl(tab.url)) {
            webView.loadUrl(tab.url)
        }
        return webView
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun applySettings(
        webView: WebView,
        settings: BrowserSettings,
        isDesktopMode: Boolean,
        isIncognito: Boolean
    ) {
        val ws = webView.settings
        ws.javaScriptEnabled = settings.javascriptEnabled
        ws.domStorageEnabled = !isIncognito
        ws.databaseEnabled = !isIncognito
        ws.javaScriptCanOpenWindowsAutomatically = !settings.blockPopups
        ws.setSupportMultipleWindows(true)
        ws.textZoom = settings.textZoom
        ws.builtInZoomControls = true
        ws.displayZoomControls = false
        ws.setSupportZoom(true)
        ws.useWideViewPort = true
        ws.loadWithOverviewMode = true
        ws.mediaPlaybackRequiresUserGesture = false
        ws.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        ws.cacheMode = if (isIncognito) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT

        val desiredUa = if (isDesktopMode) DESKTOP_USER_AGENT else MOBILE_USER_AGENT
        if (ws.userAgentString != desiredUa) {
            ws.userAgentString = desiredUa
        }

        try {
            CookieManager.getInstance().setAcceptThirdPartyCookies(
                webView,
                !settings.blockThirdPartyCookies && !isIncognito
            )
        } catch (_: Throwable) {
        }

        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(ws, settings.darkWebsites)
            }
        } catch (_: Throwable) {
        }
    }

    fun applySettingsToAll(settings: BrowserSettings, tabLookup: (String) -> BrowserTabState?) {
        pool.forEach { (tabId, webView) ->
            val tab = tabLookup(tabId) ?: return@forEach
            applySettings(webView, settings, tab.isDesktopMode, tab.isIncognito)
        }
    }

    fun get(tabId: String): WebView? = pool[tabId]

    fun destroyTab(tabId: String) {
        pool.remove(tabId)?.let { wv ->
            try {
                (wv.parent as? android.view.ViewGroup)?.removeView(wv)
                wv.stopLoading()
                wv.clearHistory()
                wv.destroy()
            } catch (_: Throwable) {
            }
        }
    }

    fun destroyAll() {
        pool.keys.toList().forEach { destroyTab(it) }
    }

    fun saveAsPdf(activity: Activity, tabId: String, title: String): Boolean {
        val webView = pool[tabId] ?: return false
        val printManager = activity.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return false
        val jobName = "${title.ifBlank { "HydraPage" }} - Hydra Browser"
        val adapter = webView.createPrintDocumentAdapter(jobName)
        printManager.print(jobName, adapter, PrintAttributes.Builder().build())
        return true
    }

    companion object {
        const val MOBILE_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}
