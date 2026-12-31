package com.compass.diary.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.compass.diary.data.local.entity.ChecklistEntity
import com.compass.diary.data.local.entity.VideoEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface VideoDao {
    @Query("SELECT * FROM daily_videos WHERE dateKey = :dateKey ORDER BY takenAt ASC")
    fun getVideosForDate(dateKey: String): Flow<List<VideoEntity>>

    @Query("SELECT * FROM daily_videos WHERE dateKey = :dateKey ORDER BY takenAt ASC")
    suspend fun getVideosForDateOnce(dateKey: String): List<VideoEntity>

    @Query("SELECT * FROM daily_videos ORDER BY takenAt ASC")
    suspend fun getAllForBackup(): List<VideoEntity>

    @Insert
    suspend fun insertVideo(v: VideoEntity): Long

    @Query("UPDATE daily_videos SET driveFileId = :fileId WHERE id = :id")
    suspend fun setDriveFileId(id: Long, fileId: String)

    @Query("SELECT * FROM daily_videos WHERE dateKey = :dateKey AND fileName = :fileName LIMIT 1")
    suspend fun findMatch(dateKey: String, fileName: String): VideoEntity?

    @Query("SELECT * FROM daily_videos WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): VideoEntity?

    @Query("DELETE FROM daily_videos WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ChecklistDao {
    @Query("SELECT * FROM daily_checklist WHERE dateKey = :dateKey LIMIT 1")
    fun getForDate(dateKey: String): Flow<ChecklistEntity?>

    @Query("SELECT * FROM daily_checklist WHERE dateKey = :dateKey LIMIT 1")
    suspend fun getForDateOnce(dateKey: String): ChecklistEntity?

    @Query("SELECT * FROM daily_checklist ORDER BY dateKey ASC")
    suspend fun getAllForBackup(): List<ChecklistEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ChecklistEntity)
}
