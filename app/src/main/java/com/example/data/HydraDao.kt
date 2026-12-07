package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profiles ORDER BY isDefault DESC, createdAt ASC")
    fun observeAll(): Flow<List<ProfileEntity>>

    @Query("SELECT * FROM profiles ORDER BY isDefault DESC, createdAt ASC")
    suspend fun getAll(): List<ProfileEntity>

    @Query("SELECT * FROM profiles WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(profile: ProfileEntity): Long

    @Update
    suspend fun update(profile: ProfileEntity)

    @Query("DELETE FROM profiles WHERE id = :id AND isDefault = 0")
    suspend fun deleteNonDefault(id: Long)
}

@Dao
interface TabDao {
    @Query("SELECT * FROM saved_tabs WHERE profileId = :profileId ORDER BY position ASC, lastAccessedAt DESC")
    suspend fun getTabsForProfile(profileId: Long): List<SavedTabEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTab(tab: SavedTabEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTabs(tabs: List<SavedTabEntity>)

    @Query("DELETE FROM saved_tabs WHERE id = :tabId")
    suspend fun deleteTab(tabId: String)

    @Query("DELETE FROM saved_tabs WHERE profileId = :profileId")
    suspend fun deleteTabsForProfile(profileId: Long)

    @Query("SELECT * FROM tab_groups WHERE profileId = :profileId ORDER BY createdAt ASC")
    fun observeGroupsForProfile(profileId: Long): Flow<List<TabGroupEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGroup(group: TabGroupEntity): Long

    @Update
    suspend fun updateGroup(group: TabGroupEntity)

    @Query("DELETE FROM tab_groups WHERE id = :groupId")
    suspend fun deleteGroup(groupId: Long)

    @Query("UPDATE saved_tabs SET groupId = NULL WHERE groupId = :groupId")
    suspend fun ungroupTabsInGroup(groupId: Long)

    @Query("SELECT * FROM recently_closed_tabs WHERE profileId = :profileId ORDER BY closedAt DESC LIMIT 25")
    fun observeRecentlyClosed(profileId: Long): Flow<List<RecentlyClosedTabEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecentlyClosed(item: RecentlyClosedTabEntity)

    @Query("DELETE FROM recently_closed_tabs WHERE id = :id")
    suspend fun deleteRecentlyClosed(id: Long)

    @Query("DELETE FROM recently_closed_tabs WHERE profileId = :profileId")
    suspend fun clearRecentlyClosed(profileId: Long)
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks WHERE profileId = :profileId ORDER BY createdAt DESC")
    fun observeBookmarks(profileId: Long): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE profileId = :profileId AND url = :url LIMIT 1")
    suspend fun findByUrl(profileId: Long, url: String): BookmarkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(bookmark: BookmarkEntity): Long

    @Update
    suspend fun update(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM bookmarks WHERE profileId = :profileId AND url = :url")
    suspend fun deleteByUrl(profileId: Long, url: String)
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history WHERE profileId = :profileId ORDER BY lastVisitedAt DESC LIMIT 300")
    fun observeHistory(profileId: Long): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history WHERE profileId = :profileId ORDER BY visitCount DESC, lastVisitedAt DESC LIMIT 8")
    fun observeMostVisited(profileId: Long): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history WHERE profileId = :profileId AND url = :url LIMIT 1")
    suspend fun findByUrl(profileId: Long, url: String): HistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: HistoryEntity): Long

    @Query("DELETE FROM history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM history WHERE profileId = :profileId")
    suspend fun clearForProfile(profileId: Long)
}

/**
 * Shared home pins DAO — intentionally NOT scoped to any profileId.
 */
@Dao
interface HomePinDao {
    @Query("SELECT * FROM home_pins ORDER BY position ASC, createdAt ASC")
    fun observeAllPins(): Flow<List<HomePinEntity>>

    @Query("SELECT * FROM home_pins ORDER BY position ASC, createdAt ASC")
    suspend fun getAllPins(): List<HomePinEntity>

    @Query("SELECT * FROM home_pins WHERE canonicalUrl = :canonicalUrl LIMIT 1")
    suspend fun findByCanonicalUrl(canonicalUrl: String): HomePinEntity?

    @Query("SELECT COALESCE(MAX(position), -1) FROM home_pins")
    suspend fun getMaxPosition(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(pin: HomePinEntity): Long

    @Update
    suspend fun updateAll(pins: List<HomePinEntity>)

    @Update
    suspend fun update(pin: HomePinEntity)

    @Query("DELETE FROM home_pins WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM home_pins WHERE canonicalUrl = :canonicalUrl")
    suspend fun deleteByCanonicalUrl(canonicalUrl: String)
}

@Dao
interface UserscriptDao {
    @Query("SELECT * FROM userscripts ORDER BY isBuiltIn DESC, name ASC")
    fun observeAll(): Flow<List<UserscriptEntity>>

    @Query("SELECT * FROM userscripts WHERE isEnabled = 1")
    suspend fun getEnabled(): List<UserscriptEntity>

    @Query("SELECT COUNT(*) FROM userscripts")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(script: UserscriptEntity): Long

    @Update
    suspend fun update(script: UserscriptEntity)

    @Query("DELETE FROM userscripts WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE status IN ('QUEUED', 'DOWNLOADING') ORDER BY createdAt ASC")
    suspend fun getPendingQueue(): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): DownloadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: DownloadEntity): Long

    @Update
    suspend fun update(item: DownloadEntity)

    @Query("UPDATE downloads SET status = :status, downloadedBytes = :downloaded, totalBytes = :total, updatedAt = :now WHERE id = :id")
    suspend fun updateProgress(id: Long, status: String, downloaded: Long, total: Long, now: Long = System.currentTimeMillis())

    @Query("UPDATE downloads SET status = 'COMPLETED', downloadedBytes = :size, totalBytes = :size, fileName = :fileName, contentUri = :contentUri, filePath = :filePath, errorMessage = NULL, updatedAt = :now WHERE id = :id")
    suspend fun markCompleted(id: Long, size: Long, fileName: String, contentUri: String?, filePath: String?, now: Long = System.currentTimeMillis())

    @Query("UPDATE downloads SET status = 'FAILED', errorMessage = :error, updatedAt = :now WHERE id = :id")
    suspend fun markFailed(id: Long, error: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE downloads SET status = 'CANCELLED', errorMessage = 'Cancelled by user', updatedAt = :now WHERE id = :id")
    suspend fun markCancelled(id: Long, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM downloads WHERE status IN ('COMPLETED', 'FAILED', 'CANCELLED')")
    suspend fun clearFinished()
}

@Dao
interface VpnConfigDao {
    @Query("SELECT * FROM vpn_configs ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<VpnConfigEntity>>

    @Query("SELECT * FROM vpn_configs WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): VpnConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(config: VpnConfigEntity): Long

    @Update
    suspend fun update(config: VpnConfigEntity)

    @Query("DELETE FROM vpn_configs WHERE id = :id")
    suspend fun deleteById(id: Long)
}
