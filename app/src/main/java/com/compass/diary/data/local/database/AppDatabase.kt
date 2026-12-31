package com.compass.diary.data.local.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.compass.diary.data.local.dao.*
import com.compass.diary.data.local.entity.*

@Database(
    entities = [
        DiaryEntryEntity::class,
        StarredItemEntity::class,
        ReminderEntity::class,
        VersionHistoryEntity::class,
        DrawingEntity::class,
        SongMessageEntity::class,
        VoiceMessageEntity::class,
        NoteMessageEntity::class,
        PhotoEntity::class,
        MoodEntity::class,
        VideoEntity::class,
        ChecklistEntity::class
    ],
    version = 10,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun diaryDao(): DiaryDao
    abstract fun starredDao(): StarredDao
    abstract fun reminderDao(): ReminderDao
    abstract fun versionHistoryDao(): VersionHistoryDao
    abstract fun drawingDao(): DrawingDao
    abstract fun songDao(): SongDao
    abstract fun voiceMessageDao(): VoiceMessageDao
    abstract fun noteDao(): NoteDao
    abstract fun photoDao(): PhotoDao
    abstract fun moodDao(): MoodDao
    abstract fun videoDao(): VideoDao
    abstract fun checklistDao(): ChecklistDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "compass_diary.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10)
                .fallbackToDestructiveMigration()
                .build()
    }
}
