package com.compass.diary.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A short (max 10 s) clip taken on a day. Max 2 per day; the newest one is the one shown. */
@Entity(tableName = "daily_videos")
data class VideoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateKey: String,
    val fileName: String,
    val takenAt: Long = System.currentTimeMillis(),
    val durationMs: Long = 0,
    val driveFileId: String? = null
)

/** The day's habit checklist (2027 challenge). One shared row per date. */
@Entity(tableName = "daily_checklist")
data class ChecklistEntity(
    @PrimaryKey val dateKey: String,
    val exercise: Boolean = false,
    val water: Boolean = false,
    val food: Boolean = false,
    val saving: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)
