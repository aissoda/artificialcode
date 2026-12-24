package com.waktu.app.data.places

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedPlaceDao {
    @Query("SELECT * FROM saved_places ORDER BY is_default DESC, is_active DESC, label COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<SavedPlaceEntity>>

    @Query("SELECT * FROM saved_places WHERE is_active = 1 LIMIT 1")
    fun observeActive(): Flow<SavedPlaceEntity?>

    @Query("SELECT * FROM saved_places ORDER BY is_default DESC, is_active DESC, label COLLATE NOCASE ASC")
    suspend fun getAll(): List<SavedPlaceEntity>

    @Query("SELECT * FROM saved_places WHERE id = :id LIMIT 1")
    suspend fun get(id: Long): SavedPlaceEntity?

    @Query("SELECT COUNT(*) FROM saved_places")
    suspend fun count(): Int

    @Query("SELECT * FROM saved_places WHERE zone_code = :zoneCode ORDER BY is_default DESC, is_active DESC, created_at ASC")
    suspend fun forZone(zoneCode: String): List<SavedPlaceEntity>

    @Insert
    suspend fun insert(entity: SavedPlaceEntity): Long

    @Update
    suspend fun update(entity: SavedPlaceEntity)

    @Query("DELETE FROM saved_places WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE saved_places SET is_active = 0 WHERE is_active = 1")
    suspend fun clearActive()

    @Query("UPDATE saved_places SET is_default = 0 WHERE is_default = 1")
    suspend fun clearDefault()
}
