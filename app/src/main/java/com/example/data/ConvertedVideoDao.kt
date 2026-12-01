package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ConvertedVideoDao {
    @Query("SELECT * FROM converted_videos ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<ConvertedVideoEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(video: ConvertedVideoEntity): Long

    @Query("DELETE FROM converted_videos WHERE id = :id")
    suspend fun deleteById(id: Long)
}
