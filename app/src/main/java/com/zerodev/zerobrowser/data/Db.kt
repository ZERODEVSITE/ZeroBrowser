package com.zerodev.zerobrowser.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "bookmarks")
data class Bookmark(@PrimaryKey(autoGenerate = true) val id: Long = 0, val title: String, val url: String,
                    val folder: String = "", val createdAt: Long = System.currentTimeMillis())

@Entity(tableName = "history")
data class HistoryItem(@PrimaryKey(autoGenerate = true) val id: Long = 0, val title: String, val url: String,
                       val visitedAt: Long = System.currentTimeMillis())

@Entity(tableName = "passwords")
data class PasswordEntry(@PrimaryKey(autoGenerate = true) val id: Long = 0, val host: String, val username: String,
                         val cipher: String, val createdAt: Long = System.currentTimeMillis())

@Entity(tableName = "downloads")
data class DownloadItem(@PrimaryKey(autoGenerate = true) val id: Long = 0, val url: String, val fileName: String,
                        val mime: String = "", val ua: String = "", val referer: String = "", val cookie: String = "",
                        val total: Long = -1, val done: Long = 0, val speed: Long = 0, val status: String = "QUEUED",
                        val uri: String = "", val category: String = "other", val createdAt: Long = System.currentTimeMillis())

@Entity(tableName = "offline_pages")
data class OfflinePage(@PrimaryKey(autoGenerate = true) val id: Long = 0, val title: String, val url: String,
                       val path: String, val size: Long, val savedAt: Long = System.currentTimeMillis(), val text: String = "")

@Entity(tableName = "threat_log")
data class ThreatEvent(@PrimaryKey(autoGenerate = true) val id: Long = 0, val url: String, val level: String,
                       val reason: String, val at: Long = System.currentTimeMillis())

@Entity(tableName = "scripts")
data class UserScript(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String, val matches: String,
                      val code: String, val enabled: Boolean = true, val sourceUrl: String = "",
                      val createdAt: Long = System.currentTimeMillis())

@Entity(tableName = "notes")
data class Note(@PrimaryKey(autoGenerate = true) val id: Long = 0, val title: String, val body: String,
                val updatedAt: Long = System.currentTimeMillis())

data class TopSite(val url: String, val title: String, val c: Int)

@Dao interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC") fun all(): Flow<List<Bookmark>>
    @Query("SELECT * FROM bookmarks") suspend fun allOnce(): List<Bookmark>
    @Query("SELECT * FROM bookmarks WHERE url=:u LIMIT 1") suspend fun byUrl(u: String): Bookmark?
    @Insert suspend fun insert(b: Bookmark): Long
    @Query("DELETE FROM bookmarks WHERE id=:id") suspend fun delete(id: Long)
}

@Dao interface HistoryDao {
    @Query("SELECT * FROM history ORDER BY visitedAt DESC LIMIT 1500") fun all(): Flow<List<HistoryItem>>
    @Query("SELECT * FROM history ORDER BY visitedAt DESC LIMIT 3000") suspend fun allOnce(): List<HistoryItem>
    @Query("SELECT * FROM history ORDER BY visitedAt DESC LIMIT 40") fun recent(): Flow<List<HistoryItem>>
    @Query("SELECT url, MAX(title) AS title, COUNT(*) AS c FROM history GROUP BY url ORDER BY c DESC LIMIT 8") fun top(): Flow<List<TopSite>>
    @Query("SELECT * FROM history WHERE url LIKE '%' || :q || '%' OR title LIKE '%' || :q || '%' ORDER BY visitedAt DESC LIMIT 5")
    suspend fun search(q: String): List<HistoryItem>
    @Insert suspend fun insert(h: HistoryItem)
    @Query("DELETE FROM history WHERE id=:id") suspend fun delete(id: Long)
    @Query("DELETE FROM history") suspend fun clear()
    @Query("DELETE FROM history WHERE visitedAt>=:t") suspend fun deleteSince(t: Long)
    @Query("DELETE FROM history WHERE visitedAt<:t") suspend fun deleteBefore(t: Long)
    @Query("DELETE FROM history WHERE url LIKE '%://' || :host || '/%' OR url LIKE '%.' || :host || '/%' OR url LIKE '%://' || :host") suspend fun deleteHost(host: String)
}

@Dao interface PasswordDao {
    @Query("SELECT * FROM passwords ORDER BY host") fun all(): Flow<List<PasswordEntry>>
    @Query("SELECT * FROM passwords") suspend fun allOnce(): List<PasswordEntry>
    @Query("SELECT * FROM passwords WHERE host=:h OR :h LIKE '%.' || host") suspend fun forHost(h: String): List<PasswordEntry>
    @Insert suspend fun insert(p: PasswordEntry): Long
    @Update suspend fun update(p: PasswordEntry)
    @Query("DELETE FROM passwords WHERE id=:id") suspend fun delete(id: Long)
}

@Dao interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC") fun all(): Flow<List<DownloadItem>>
    @Query("SELECT * FROM downloads WHERE id=:id") suspend fun get(id: Long): DownloadItem?
    @Insert suspend fun insert(d: DownloadItem): Long
    @Query("UPDATE downloads SET status=:s WHERE id=:id") suspend fun setStatus(id: Long, s: String)
    @Query("UPDATE downloads SET total=:t WHERE id=:id") suspend fun setTotal(id: Long, t: Long)
    @Query("UPDATE downloads SET done=:d, speed=:sp WHERE id=:id") suspend fun progress(id: Long, d: Long, sp: Long)
    @Query("UPDATE downloads SET status='DONE', uri=:uri, category=:cat, speed=0 WHERE id=:id") suspend fun finish(id: Long, uri: String, cat: String)
    @Query("UPDATE downloads SET status='PAUSED' WHERE status IN ('RUNNING','QUEUED')") suspend fun pauseStale()
    @Query("DELETE FROM downloads WHERE id=:id") suspend fun delete(id: Long)
    @Query("DELETE FROM downloads WHERE status IN ('DONE','FAILED')") suspend fun clearFinished()
}

@Dao interface OfflineDao {
    @Query("SELECT * FROM offline_pages ORDER BY savedAt DESC") fun all(): Flow<List<OfflinePage>>
    @Query("SELECT * FROM offline_pages ORDER BY savedAt ASC") suspend fun oldestFirst(): List<OfflinePage>
    @Insert suspend fun insert(o: OfflinePage): Long
    @Query("DELETE FROM offline_pages WHERE id=:id") suspend fun delete(id: Long)
}

@Dao interface ThreatDao {
    @Query("SELECT * FROM threat_log ORDER BY at DESC LIMIT 300") fun all(): Flow<List<ThreatEvent>>
    @Insert suspend fun insert(t: ThreatEvent)
    @Query("DELETE FROM threat_log") suspend fun clear()
}

@Dao interface ScriptDao {
    @Query("SELECT * FROM scripts ORDER BY createdAt DESC") fun all(): Flow<List<UserScript>>
    @Query("SELECT * FROM scripts") suspend fun allOnce(): List<UserScript>
    @Insert suspend fun insert(s: UserScript): Long
    @Update suspend fun update(s: UserScript)
    @Query("DELETE FROM scripts WHERE id=:id") suspend fun delete(id: Long)
}

@Dao interface NoteDao {
    @Query("SELECT * FROM notes ORDER BY updatedAt DESC") fun all(): Flow<List<Note>>
    @Query("SELECT * FROM notes") suspend fun allOnce(): List<Note>
    @Insert suspend fun insert(n: Note): Long
    @Update suspend fun update(n: Note)
    @Query("DELETE FROM notes WHERE id=:id") suspend fun delete(id: Long)
}

@Database(entities = [Bookmark::class, HistoryItem::class, PasswordEntry::class, DownloadItem::class, OfflinePage::class,
    ThreatEvent::class, UserScript::class, Note::class], version = 1, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun bookmarks(): BookmarkDao
    abstract fun history(): HistoryDao
    abstract fun passwords(): PasswordDao
    abstract fun downloads(): DownloadDao
    abstract fun offline(): OfflineDao
    abstract fun threats(): ThreatDao
    abstract fun scripts(): ScriptDao
    abstract fun notes(): NoteDao
}
