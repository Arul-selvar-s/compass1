package com.compass.diary.data.local.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS song_messages (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                youtubeUrl TEXT NOT NULL,
                note TEXT,
                sender TEXT NOT NULL,
                sentAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS voice_messages (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                audioFileName TEXT NOT NULL,
                note TEXT,
                durationMs INTEGER NOT NULL,
                sourceType TEXT NOT NULL,
                sentAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }
}

/**
 * Adds note_messages, then copies each existing diary day's plainText into it
 * as ONE message timestamped at that day's updatedAt. Purely additive:
 * diary_entries is not modified, dropped, or rewritten.
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS note_messages (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                dateKey TEXT NOT NULL,
                text TEXT NOT NULL,
                sentAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            INSERT INTO note_messages (dateKey, text, sentAt)
            SELECT dateKey, plainText, updatedAt FROM diary_entries
            WHERE plainText IS NOT NULL AND TRIM(plainText) != ''
            """.trimIndent()
        )
    }
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS daily_photos (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                dateKey TEXT NOT NULL,
                fileName TEXT NOT NULL,
                takenAt INTEGER NOT NULL,
                driveFileId TEXT
            )
            """.trimIndent()
        )
    }
}
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS daily_mood (
                dateKey TEXT NOT NULL PRIMARY KEY,
                missedPercent INTEGER NOT NULL,
                lovedPercent INTEGER NOT NULL,
                savedAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }
}

val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE song_messages ADD COLUMN title TEXT")
    }
}

/** Kept as plain SQL so a unit test can run it against a real SQLite database. */
val MIGRATION_7_8_SQL = listOf(
    "ALTER TABLE song_messages ADD COLUMN categories TEXT",
    "ALTER TABLE song_messages ADD COLUMN categoriesAt INTEGER NOT NULL DEFAULT 0",
    "ALTER TABLE song_messages ADD COLUMN categoryTries INTEGER NOT NULL DEFAULT 0"
)

/** Songs sorted by the first, quick AI pass keep tier 0 and are re-sorted by the deep analysis. */
val MIGRATION_8_9_SQL = listOf(
    "ALTER TABLE song_messages ADD COLUMN categoryTier INTEGER NOT NULL DEFAULT 0"
)

val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_8_9_SQL.forEach { db.execSQL(it) }
    }
}

val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_7_8_SQL.forEach { db.execSQL(it) }
    }
}

val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE note_messages ADD COLUMN reaction TEXT")
    }
}

val MIGRATION_9_10_SQL = listOf(
    """
    CREATE TABLE IF NOT EXISTS daily_videos (
        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        dateKey TEXT NOT NULL,
        fileName TEXT NOT NULL,
        takenAt INTEGER NOT NULL,
        durationMs INTEGER NOT NULL,
        driveFileId TEXT
    )
    """.trimIndent(),
    """
    CREATE TABLE IF NOT EXISTS daily_checklist (
        dateKey TEXT NOT NULL PRIMARY KEY,
        exercise INTEGER NOT NULL,
        water INTEGER NOT NULL,
        food INTEGER NOT NULL,
        saving INTEGER NOT NULL,
        updatedAt INTEGER NOT NULL
    )
    """.trimIndent()
)

/** Adds the short daily videos and the 2027 daily checklist. Purely additive. */
val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_9_10_SQL.forEach { db.execSQL(it) }
    }
}
