package com.example

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.browser.AdBlockerEngine
import com.example.data.HomePinEntity
import com.example.data.HydraDatabase
import com.example.data.UrlUtils
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

    @Test
    fun appName_isHydraBrowser() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Hydra Browser", context.getString(R.string.app_name))
    }

    @Test
    fun homePins_storedInSharedTableVisibleAcrossProfiles() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, HydraDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val url = UrlUtils.normalizePinUrl("wikipedia.org")
            assertEquals("https://wikipedia.org", url)
            db.homePinDao().upsert(
                HomePinEntity(
                    title = "Wikipedia",
                    url = url,
                    canonicalUrl = UrlUtils.canonicalUrlKey(url),
                    position = 0
                )
            )
            val allPins = db.homePinDao().getAllPins()
            assertEquals(1, allPins.size)
            assertEquals("https://wikipedia.org", allPins.first().url)
            assertEquals("Wikipedia", allPins.first().title)
        } finally {
            db.close()
        }
    }

    @Test
    fun adBlocker_blocksKnownAdHostsAndAllowsNormalSites() {
        assertTrue(AdBlockerEngine.shouldBlock(Uri.parse("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js")))
        assertTrue(AdBlockerEngine.shouldBlock(Uri.parse("https://ads.doubleclick.net/pixel")))
        assertFalse(AdBlockerEngine.shouldBlock(Uri.parse("https://developer.android.com/jetpack")))
    }
}
