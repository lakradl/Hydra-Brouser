package com.example.data

import android.content.Context
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/**
 * Provides genuine per-profile cookie & login isolation across multiple browser profiles
 * and ephemeral private incognito sessions.
 *
 * Strategy:
 * 1. When Android System WebView supports WebViewFeature.MULTI_PROFILE, each profile binds to
 *    its own isolated Chromium ProfileStore partition ("hydra_profile_<id>").
 * 2. Additionally, maintains a per-profile disk cookie vault for all visited origins so devices
 *    without MULTI_PROFILE still get strict cookie/login separation when switching profiles.
 */
class ProfileCookieStore(private val context: Context) {

    private val mutex = Mutex()
    private val vaultDir: File = File(context.filesDir, "profile_cookie_vaults").apply { mkdirs() }
    private val knownOriginsByProfile = ConcurrentHashMap<Long, MutableSet<String>>()
    private var currentActiveProfileId: Long? = null
    private var isInIncognitoSession: Boolean = false

    val supportsNativeMultiProfile: Boolean by lazy {
        try {
            WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
        } catch (_: Throwable) {
            false
        }
    }

    fun profilePartitionName(profileId: Long): String =
        if (profileId <= 1L) androidx.webkit.Profile.DEFAULT_PROFILE_NAME else "hydra_profile_$profileId"

    /**
     * Binds a WebView to the native WebKit multi-profile partition when supported.
     * Must be invoked on the main (UI) thread.
     */
    fun bindWebViewToProfile(webView: WebView, profileId: Long, isIncognito: Boolean) {
        if (supportsNativeMultiProfile) {
            try {
                val targetName = if (isIncognito) "hydra_incognito_ephemeral" else profilePartitionName(profileId)
                // Default WebView already starts attached to Profile.DEFAULT_PROFILE_NAME; avoid unnecessary re-bind race
                if (targetName != androidx.webkit.Profile.DEFAULT_PROFILE_NAME) {
                    ProfileStore.getInstance().getOrCreateProfile(targetName)
                    WebViewCompat.setProfile(webView, targetName)
                }
            } catch (e: Throwable) {
                Log.w(TAG, "Native MULTI_PROFILE bind fell back to vault isolation: ${e.message}")
            }
        }
    }

    /**
     * Records an origin visited under a profile so its cookies are snapshotted on profile switches.
     */
    fun recordVisitedUrl(profileId: Long, url: String, isIncognito: Boolean) {
        if (isIncognito) return
        val origin = UrlUtils.extractOrigin(url) ?: return
        val set = knownOriginsByProfile.computeIfAbsent(profileId) {
            loadOriginsFromDisk(profileId)
        }
        set.add(origin)
    }

    /**
     * Switches active cookie context between profiles or into/out of incognito.
     */
    suspend fun switchProfileContext(
        targetProfileId: Long,
        targetIncognito: Boolean
    ) = mutex.withLock {
        val nativeMulti = withContext(Dispatchers.Main) { supportsNativeMultiProfile }
        if (nativeMulti && !targetIncognito && !isInIncognitoSession) {
            currentActiveProfileId = targetProfileId
            return@withLock
        }

        val cm = withContext(Dispatchers.Main) { CookieManager.getInstance() }
        val prevProfileId = currentActiveProfileId

        // 1. Save outgoing normal profile cookies before clearing
        if (!isInIncognitoSession && prevProfileId != null && (prevProfileId != targetProfileId || targetIncognito)) {
            snapshotCookiesToDisk(prevProfileId, cm)
        }

        // 2. If leaving incognito, wipe ephemeral cookies and storage
        if (isInIncognitoSession && !targetIncognito) {
            clearCookiesSuspending(cm)
            withContext(Dispatchers.Main) {
                try {
                    WebStorage.getInstance().deleteAllData()
                } catch (_: Throwable) {
                }
                if (nativeMulti) {
                    try {
                        ProfileStore.getInstance().deleteProfile("hydra_incognito_ephemeral")
                    } catch (_: Throwable) {
                    }
                }
            }
        }

        // 3. Apply target session cookies
        if (targetIncognito) {
            clearCookiesSuspending(cm)
            withContext(Dispatchers.Main) { cm.setAcceptCookie(true) }
            isInIncognitoSession = true
        } else {
            if (prevProfileId != targetProfileId || isInIncognitoSession) {
                clearCookiesSuspending(cm)
                restoreCookiesFromDisk(targetProfileId, cm)
            }
            withContext(Dispatchers.Main) { cm.setAcceptCookie(true) }
            isInIncognitoSession = false
            currentActiveProfileId = targetProfileId
        }
        withContext(Dispatchers.Main) { cm.flush() }
    }

    suspend fun clearIncognitoSession() = mutex.withLock {
        val nativeMulti = withContext(Dispatchers.Main) { supportsNativeMultiProfile }
        val cm = withContext(Dispatchers.Main) { CookieManager.getInstance() }
        if (isInIncognitoSession) {
            clearCookiesSuspending(cm)
            withContext(Dispatchers.Main) {
                try {
                    WebStorage.getInstance().deleteAllData()
                } catch (_: Throwable) {
                }
            }
            isInIncognitoSession = false
            currentActiveProfileId?.let { restoreCookiesFromDisk(it, cm) }
            withContext(Dispatchers.Main) { cm.flush() }
        }
        if (nativeMulti) {
            withContext(Dispatchers.Main) {
                try {
                    ProfileStore.getInstance().deleteProfile("hydra_incognito_ephemeral")
                } catch (_: Throwable) {
                }
            }
        }
    }

    suspend fun deleteProfileData(profileId: Long) = mutex.withLock {
        knownOriginsByProfile.remove(profileId)
        vaultFile(profileId).delete()
        val nativeMulti = withContext(Dispatchers.Main) { supportsNativeMultiProfile }
        val partition = profilePartitionName(profileId)
        if (nativeMulti && partition != androidx.webkit.Profile.DEFAULT_PROFILE_NAME) {
            withContext(Dispatchers.Main) {
                try {
                    ProfileStore.getInstance().deleteProfile(partition)
                } catch (_: Throwable) {
                }
            }
        }
    }

    private suspend fun snapshotCookiesToDisk(profileId: Long, cm: CookieManager) = withContext(Dispatchers.IO) {
        try {
            cm.flush()
            val origins = knownOriginsByProfile.computeIfAbsent(profileId) {
                loadOriginsFromDisk(profileId)
            }.toList()
            val root = JSONObject()
            val originsArray = JSONArray()
            val cookiesObj = JSONObject()
            for (origin in origins) {
                originsArray.put(origin)
                val rawCookie = cm.getCookie(origin)
                if (!rawCookie.isNullOrBlank()) {
                    cookiesObj.put(origin, rawCookie)
                }
            }
            root.put("origins", originsArray)
            root.put("cookies", cookiesObj)
            vaultFile(profileId).writeText(root.toString())
        } catch (e: Throwable) {
            Log.w(TAG, "Failed to snapshot cookies for profile $profileId: ${e.message}")
        }
    }

    private suspend fun restoreCookiesFromDisk(profileId: Long, cm: CookieManager) = withContext(Dispatchers.IO) {
        val file = vaultFile(profileId)
        if (!file.exists()) return@withContext
        try {
            val root = JSONObject(file.readText())
            val origins = mutableSetOf<String>()
            val originsArr = root.optJSONArray("origins")
            if (originsArr != null) {
                for (i in 0 until originsArr.length()) {
                    origins.add(originsArr.getString(i))
                }
            }
            knownOriginsByProfile[profileId] = origins

            val cookiesObj = root.optJSONObject("cookies") ?: return@withContext
            val keys = cookiesObj.keys()
            while (keys.hasNext()) {
                val origin = keys.next()
                val rawHeader = cookiesObj.optString(origin)
                if (rawHeader.isNotBlank()) {
                    rawHeader.split(";").forEach { pair ->
                        val trimmed = pair.trim()
                        if (trimmed.isNotEmpty()) {
                            cm.setCookie(origin, trimmed)
                        }
                    }
                }
            }
            cm.flush()
        } catch (e: Throwable) {
            Log.w(TAG, "Failed to restore cookies for profile $profileId: ${e.message}")
        }
    }

    private fun loadOriginsFromDisk(profileId: Long): MutableSet<String> {
        val result = ConcurrentHashMap.newKeySet<String>()
        val file = vaultFile(profileId)
        if (!file.exists()) return result
        try {
            val root = JSONObject(file.readText())
            val arr = root.optJSONArray("origins") ?: return result
            for (i in 0 until arr.length()) {
                result.add(arr.getString(i))
            }
        } catch (_: Throwable) {
        }
        return result
    }

    private suspend fun clearCookiesSuspending(cm: CookieManager) = suspendCancellableCoroutine { cont ->
        cm.removeAllCookies {
            cm.flush()
            if (cont.isActive) cont.resume(Unit)
        }
    }

    private fun vaultFile(profileId: Long): File = File(vaultDir, "profile_$profileId.json")

    companion object {
        private const val TAG = "ProfileCookieStore"
    }
}
