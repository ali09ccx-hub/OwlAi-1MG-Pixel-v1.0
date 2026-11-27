package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "cached_sessions")
data class CachedSessionEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val title: String,
    val selectedModel: String,
    val lastMessagePreview: String,
    val messageCount: Long,
    val updatedAtMillis: Long
)

@Entity(tableName = "cached_messages")
data class CachedMessageEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val sessionId: String,
    val role: String,
    val content: String,
    val thinkingPlan: String,
    val htmlArtifact: String,
    val groundingSourcesJoined: String,
    val modelUsed: String,
    val attachmentSummary: String,
    val createdAtMillis: Long
)

@Dao
interface StudioCacheDao {
    @Query("SELECT * FROM cached_sessions WHERE userId = :userId ORDER BY updatedAtMillis DESC")
    fun observeSessions(userId: String): Flow<List<CachedSessionEntity>>

    @Query("SELECT * FROM cached_sessions WHERE id = :sessionId LIMIT 1")
    suspend fun getSessionById(sessionId: String): CachedSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSessions(sessions: List<CachedSessionEntity>)

    @Query("DELETE FROM cached_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: String)

    @Query("SELECT * FROM cached_messages WHERE userId = :userId AND sessionId = :sessionId ORDER BY createdAtMillis ASC")
    fun observeMessages(userId: String, sessionId: String): Flow<List<CachedMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessages(messages: List<CachedMessageEntity>)

    @Query("DELETE FROM cached_messages WHERE sessionId = :sessionId")
    suspend fun deleteMessagesForSession(sessionId: String)
}

@Database(
    entities = [CachedSessionEntity::class, CachedMessageEntity::class],
    version = 1,
    exportSchema = false
)
abstract class StudioRoomDatabase : RoomDatabase() {
    abstract fun cacheDao(): StudioCacheDao

    companion object {
        @Volatile
        private var INSTANCE: StudioRoomDatabase? = null

        fun getInstance(context: Context): StudioRoomDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StudioRoomDatabase::class.java,
                    "owlai_studio_cache.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
