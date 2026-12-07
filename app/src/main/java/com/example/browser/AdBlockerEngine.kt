package com.example.browser

import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.util.concurrent.atomic.AtomicInteger

object AdBlockerEngine {

    private val blockedSessionCount = AtomicInteger(0)

    private val blockedHostSuffixes: Set<String> = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "google-analytics.com",
        "googletagmanager.com",
        "googletagservices.com",
        "adservice.google.com",
        "pagead2.googlesyndication.com",
        "tpc.googlesyndication.com",
        "adnxs.com",
        "adsrvr.org",
        "amazon-adsystem.com",
        "criteo.com",
        "criteo.net",
        "taboola.com",
        "outbrain.com",
        "pubmatic.com",
        "rubiconproject.com",
        "openx.net",
        "casalemedia.com",
        "indexww.com",
        "advertising.com",
        "adroll.com",
        "adcolony.com",
        "admob.com",
        "applovin.com",
        "unityads.unity3d.com",
        "vungle.com",
        "chartboost.com",
        "inmobi.com",
        "mopub.com",
        "moatads.com",
        "scorecardresearch.com",
        "quantserve.com",
        "quantcount.com",
        "hotjar.com",
        "mixpanel.com",
        "segment.io",
        "segment.com",
        "amplitude.com",
        "fullstory.com",
        "crazyegg.com",
        "mouseflow.com",
        "newrelic.com",
        "nr-data.net",
        "bugsnag.com",
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "exoclick.com",
        "juicyads.com",
        "trafficjunky.net",
        "revcontent.com",
        "mgid.com",
        "zedo.com",
        "yieldmo.com",
        "sharethrough.com",
        "teads.tv",
        "bidswitch.net",
        "smartadserver.com",
        "triplelift.com",
        "33across.com",
        "spotxchange.com",
        "springserve.com",
        "media.net",
        "zemanta.com",
        "turn.com",
        "mathtag.com",
        "rlcdn.com",
        "bluekai.com",
        "krxd.net",
        "exelator.com",
        "demdex.net",
        "omtrdc.net",
        "chartbeat.com",
        "chartbeat.net",
        "branch.io",
        "appsflyer.com",
        "adjust.com",
        "kochava.com",
        "flurry.com",
        "doubleverify.com",
        "adsafeprotected.com",
        "coinhive.com",
        "coin-hive.com",
        "jsecoin.com",
        "ads.twitter.com",
        "analytics.twitter.com",
        "ads.tiktok.com",
        "analytics.tiktok.com",
        "ads.linkedin.com",
        "px.ads.linkedin.com",
        "ads.yahoo.com",
        "analytics.yahoo.com",
        "bat.bing.com",
        "pixel.facebook.com",
        "an.facebook.com",
        "connect.facebook.net"
    )

    private val blockedPathPatterns: List<String> = listOf(
        "/pagead/",
        "/adserver/",
        "/adsystem/",
        "/ads/js/",
        "/advert/",
        "/doubleclick/",
        "/popunder",
        "/pixel/track",
        "/beacon.js",
        "/gtm.js",
        "/analytics.js"
    )

    fun shouldBlock(uri: Uri?): Boolean {
        if (uri == null) return false
        val host = uri.host?.lowercase() ?: return false
        if (matchesHost(host)) return true
        val path = uri.path?.lowercase().orEmpty()
        if (path.isNotEmpty() && blockedPathPatterns.any { path.contains(it) }) {
            return true
        }
        return false
    }

    private fun matchesHost(host: String): Boolean {
        if (host in blockedHostSuffixes) return true
        var idx = host.indexOf('.')
        while (idx != -1 && idx + 1 < host.length) {
            val parent = host.substring(idx + 1)
            if (parent in blockedHostSuffixes) return true
            idx = host.indexOf('.', idx + 1)
        }
        return false
    }

    fun emptyBlockedResponse(): WebResourceResponse {
        blockedSessionCount.incrementAndGet()
        return WebResourceResponse(
            "text/plain",
            "utf-8",
            ByteArrayInputStream(ByteArray(0))
        )
    }

    fun getBlockedCount(): Int = blockedSessionCount.get()
}
