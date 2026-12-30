package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ServerProfileDao {
    @Query("SELECT * FROM server_profiles ORDER BY lastConnectedAt DESC")
    fun observeAll(): Flow<List<ServerProfileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: ServerProfileEntity): Long

    @Query("DELETE FROM server_profiles WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface SavedWorkflowDao {
    @Query("SELECT * FROM saved_workflows ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<SavedWorkflowEntity>>

    @Query("SELECT COUNT(*) FROM saved_workflows")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(workflow: SavedWorkflowEntity)

    @Query("DELETE FROM saved_workflows WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface PromptTemplateDao {
    @Query("SELECT * FROM prompt_templates ORDER BY isFavorite DESC, updatedAt DESC")
    fun observeAll(): Flow<List<PromptTemplateEntity>>

    @Query("SELECT COUNT(*) FROM prompt_templates")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(template: PromptTemplateEntity): Long

    @Update
    suspend fun update(template: PromptTemplateEntity)

    @Query("UPDATE prompt_templates SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("DELETE FROM prompt_templates WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface HistoryImageDao {
    @Query("SELECT * FROM history_images ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<HistoryImageEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(items: List<HistoryImageEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: HistoryImageEntity)

    @Query("UPDATE history_images SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

    @Query("DELETE FROM history_images WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM history_images WHERE isFavorite = 0")
    suspend fun clearNonFavorites()
}

@Database(
    entities = [
        ServerProfileEntity::class,
        SavedWorkflowEntity::class,
        PromptTemplateEntity::class,
        HistoryImageEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class ComfyDeckDatabase : RoomDatabase() {
    abstract fun serverProfileDao(): ServerProfileDao
    abstract fun savedWorkflowDao(): SavedWorkflowDao
    abstract fun promptTemplateDao(): PromptTemplateDao
    abstract fun historyImageDao(): HistoryImageDao

    companion object {
        @Volatile
        private var INSTANCE: ComfyDeckDatabase? = null

        fun getInstance(context: Context): ComfyDeckDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ComfyDeckDatabase::class.java,
                    "comfydeck.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
