package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Database(
    entities = [
        ProfileEntity::class,
        TabGroupEntity::class,
        SavedTabEntity::class,
        RecentlyClosedTabEntity::class,
        BookmarkEntity::class,
        HistoryEntity::class,
        HomePinEntity::class,
        UserscriptEntity::class,
        DownloadEntity::class,
        VpnConfigEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class HydraDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao
    abstract fun tabDao(): TabDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun historyDao(): HistoryDao
    abstract fun homePinDao(): HomePinDao
    abstract fun userscriptDao(): UserscriptDao
    abstract fun downloadDao(): DownloadDao
    abstract fun vpnConfigDao(): VpnConfigDao

    companion object {
        @Volatile
        private var INSTANCE: HydraDatabase? = null

        fun getInstance(context: Context): HydraDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    HydraDatabase::class.java,
                    "hydra_browser.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

object HydraSeedDefaults {
    suspend fun ensureDefaults(db: HydraDatabase) = withContext(Dispatchers.IO) {
        val profiles = db.profileDao().getAll()
        if (profiles.isEmpty()) {
            db.profileDao().insert(
                ProfileEntity(
                    name = "Personal",
                    colorKey = "cyan",
                    isDefault = true
                )
            )
            db.profileDao().insert(
                ProfileEntity(
                    name = "Work",
                    colorKey = "teal",
                    isDefault = false
                )
            )
        }

        if (db.userscriptDao().count() == 0) {
            db.userscriptDao().upsert(
                UserscriptEntity(
                    name = "Cookie Banner Cleaner",
                    description = "Hides intrusive cookie consent overlays and restores page scrolling.",
                    matchPattern = "*",
                    code = """
                        (function() {
                          const selectors = [
                            '[id*="cookie-banner"]', '[class*="cookie-banner"]',
                            '[id*="cookie-consent"]', '[class*="cookie-consent"]',
                            '#onetrust-banner-sdk', '.cc-window', '.qc-cmp2-container'
                          ];
                          selectors.forEach(s => document.querySelectorAll(s).forEach(el => el.remove()));
                          if (document.body) { document.body.style.overflow = 'auto'; }
                        })();
                    """.trimIndent(),
                    isEnabled = true,
                    isBuiltIn = true
                )
            )
            db.userscriptDao().upsert(
                UserscriptEntity(
                    name = "Link Tracking Stripper",
                    description = "Removes utm_* and fbclid tracking query parameters from links on the page.",
                    matchPattern = "*",
                    code = """
                        (function() {
                          const strip = ['utm_source','utm_medium','utm_campaign','utm_term','utm_content','fbclid','gclid'];
                          document.querySelectorAll('a[href]').forEach(a => {
                            try {
                              const u = new URL(a.href);
                              let changed = false;
                              strip.forEach(k => { if (u.searchParams.has(k)) { u.searchParams.delete(k); changed = true; } });
                              if (changed) a.href = u.toString();
                            } catch(e) {}
                          });
                        })();
                    """.trimIndent(),
                    isEnabled = true,
                    isBuiltIn = true
                )
            )
            db.userscriptDao().upsert(
                UserscriptEntity(
                    name = "Clean Reader Contrast",
                    description = "Improves article paragraph readability with balanced line height and max width.",
                    matchPattern = "*",
                    code = """
                        (function() {
                          const style = document.createElement('style');
                          style.id = 'hydra-reader-style';
                          if (!document.getElementById(style.id)) {
                            style.textContent = 'article p, main p { line-height: 1.7 !important; }';
                            document.head && document.head.appendChild(style);
                          }
                        })();
                    """.trimIndent(),
                    isEnabled = false,
                    isBuiltIn = true
                )
            )
        }
    }
}
