package com.compass.diary.data.repository

import com.compass.diary.data.local.dao.*
import com.compass.diary.data.local.entity.*
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DiaryRepository @Inject constructor(
    private val diaryDao: DiaryDao,
    private val starredDao: StarredDao,
    private val reminderDao: ReminderDao,
    private val versionHistoryDao: VersionHistoryDao,
    private val drawingDao: DrawingDao,
    private val songDao: SongDao,
    private val voiceMessageDao: VoiceMessageDao,
    private val noteDao: NoteDao,
    private val photoDao: PhotoDao,
    private val moodDao: MoodDao,
    private val videoDao: VideoDao,
    private val checklistDao: ChecklistDao
) {
    fun getAllEntries(): Flow<List<DiaryEntryEntity>> = diaryDao.getAllEntries()
    fun getEntryByDate(dateKey: String): Flow<DiaryEntryEntity?> = diaryDao.getEntryByDate(dateKey)
    fun getAllDateKeys(): Flow<List<String>> = diaryDao.getAllDateKeys()
    suspend fun getEntryByDateOnce(dateKey: String) = diaryDao.getEntryByDateOnce(dateKey)
    suspend fun getAllForBackup() = diaryDao.getAllForBackup()

    suspend fun ensureEntry(dateKey: String) {
        if (diaryDao.getEntryByDateOnce(dateKey) == null) {
            val date = runCatching { LocalDate.parse(dateKey) }.getOrDefault(LocalDate.now())
            diaryDao.upsertEntry(DiaryEntryEntity(dateKey = dateKey, title = buildTitle(date)))
        }
    }

    fun getNoteMessages(dateKey: String): Flow<List<NoteMessageEntity>> = noteDao.getMessagesForDate(dateKey)
    suspend fun getAllNotesForBackup() = noteDao.getAllForBackup()

    suspend fun addNoteMessage(dateKey: String, text: String, sentAt: Long = System.currentTimeMillis()) {
        val clean = text.trim()
        if (clean.isBlank()) return
        ensureEntry(dateKey)
        noteDao.insertMessage(NoteMessageEntity(dateKey = dateKey, text = clean, sentAt = sentAt))
        resyncDaySummary(dateKey)
    }

    /** Reactions are non-destructive — allowed any time, no Master Control needed. */
    suspend fun setNoteReaction(id: Long, reaction: String?) = noteDao.updateReaction(id, reaction)

    // ── Master Control only — normal flow never calls these ──────
    suspend fun editNoteMessage(id: Long, dateKey: String, newText: String) {
        noteDao.updateText(id, newText.trim())
        resyncDaySummary(dateKey)
    }

    suspend fun deleteNoteMessage(id: Long, dateKey: String) {
        noteDao.deleteById(id)
        resyncDaySummary(dateKey)
    }

    suspend fun editSong(id: Long, url: String, note: String?) {
        val cleanUrl = url.trim()
        songDao.resetCategoriesIfUrlChanged(id, cleanUrl)   // must run before the URL is overwritten
        songDao.update(id, cleanUrl, note?.trim()?.takeIf { it.isNotBlank() })
    }
    suspend fun deleteSong(id: Long) = songDao.deleteById(id)

    suspend fun editVoiceNote(id: Long, note: String?) = voiceMessageDao.updateNote(id, note?.trim()?.takeIf { it.isNotBlank() })
    suspend fun getVoiceById(id: Long) = voiceMessageDao.getById(id)
    suspend fun deleteVoice(id: Long) = voiceMessageDao.deleteById(id)

    suspend fun getPhotoById(id: Long) = photoDao.getById(id)
    suspend fun deletePhoto(id: Long) = photoDao.deleteById(id)
    // ───────────────────────────────────────────────────────────

    suspend fun mergeNotesFromBackup(items: List<NoteMessageEntity>) {
        val affectedDates = mutableSetOf<String>()
        items.forEach { remote ->
            val existing = noteDao.findMatch(remote.dateKey, remote.text, remote.sentAt)
            if (existing == null) {
                noteDao.insertMessage(remote)
                affectedDates += remote.dateKey
            } else if (remote.reaction != null && existing.reaction != remote.reaction) {
                // Pick up a reaction the other phone added, without clobbering
                // a reaction that only exists locally.
                noteDao.updateReaction(existing.id, remote.reaction)
            }
        }
        affectedDates.forEach { resyncDaySummary(it) }
    }

    private suspend fun resyncDaySummary(dateKey: String) {
        val all = noteDao.getMessagesForDateOnce(dateKey)
        val combined = all.joinToString("\n\n") { it.text }
        val wc = combined.split(Regex("\\s+")).filter { it.isNotBlank() }.size
        diaryDao.updateContent(dateKey, combined, combined, wc)
    }

    suspend fun autoLockPastEntries() {
        // No-op under the chat model — every note message is immutable on send
        // unless Master Control is on.
    }

    suspend fun starWholeDay(dateKey: String) {
        val entry = diaryDao.getEntryByDateOnce(dateKey) ?: return
        if (entry.plainText.isBlank()) return
        starredDao.insertStarred(
            StarredItemEntity(
                diaryDateKey = dateKey,
                contentType  = "DAY",
                contentJson  = entry.contentJson,
                preview      = entry.plainText.take(80)
            )
        )
    }

    suspend fun mergeFromBackup(entries: List<DiaryEntryEntity>) {
        entries.forEach { remote ->
            val local = diaryDao.getEntryByDateOnce(remote.dateKey)
            if (local == null || remote.updatedAt > local.updatedAt) {
                diaryDao.upsertEntry(remote)
            }
        }
    }

    suspend fun getAllStarredForBackup() = starredDao.getAllStarredForBackup()

    suspend fun mergeStarredFromBackup(items: List<StarredItemEntity>) {
        items.forEach { remote ->
            val existing = starredDao.findMatch(remote.diaryDateKey, remote.contentJson)
            if (existing == null) starredDao.insertStarred(remote.copy(id = 0))
        }
    }

    fun getAllSongs(): Flow<List<SongMessageEntity>> = songDao.getAllSongs()
    suspend fun getAllSongsForBackup() = songDao.getAllSongsForBackup()
    suspend fun addSong(song: SongMessageEntity): Long = songDao.insertSong(song)
    suspend fun setSongTitle(id: Long, title: String) = songDao.updateTitle(id, title)
    suspend fun getSongById(id: Long): SongMessageEntity? = songDao.getById(id)
    suspend fun setSongCategories(id: Long, categories: String, tier: Int, at: Long = System.currentTimeMillis()) =
        songDao.setCategories(id, categories, at, tier)
    suspend fun markSongForResort(id: Long) = songDao.markForResort(id)
    suspend fun bumpSongCategoryTries(id: Long) = songDao.bumpCategoryTries(id)
    suspend fun resetSongCategoryTries() = songDao.resetCategoryTries()

    suspend fun mergeSongsFromBackup(items: List<SongMessageEntity>) {
        items.forEach { remote ->
            val existing = songDao.findMatch(remote.youtubeUrl, remote.sender, remote.sentAt)
            if (existing == null) {
                songDao.insertSong(remote.copy(id = 0, categoryTries = 0))
            } else if (remote.categories != null && remote.categoriesAt > existing.categoriesAt) {
                // The other phone sorted (or re-tagged) this song more recently.
                songDao.applyRemoteCategories(existing.id, remote.categories, remote.categoriesAt, remote.categoryTier)
            }
        }
    }

    fun getAllVoiceMessages(): Flow<List<VoiceMessageEntity>> = voiceMessageDao.getAllVoiceMessages()
    suspend fun getAllVoiceForBackup() = voiceMessageDao.getAllForBackup()
    suspend fun addVoiceMessage(v: VoiceMessageEntity): Long = voiceMessageDao.insertVoice(v)

    suspend fun mergeVoiceFromBackup(items: List<VoiceMessageEntity>) {
        items.forEach { remote ->
            val existing = voiceMessageDao.findMatch(remote.audioFileName)
            if (existing == null) voiceMessageDao.insertVoice(remote)
        }
    }

    fun getPhotosForDate(dateKey: String): Flow<List<PhotoEntity>> = photoDao.getPhotosForDate(dateKey)
    suspend fun getPhotosForDateOnce(dateKey: String) = photoDao.getPhotosForDateOnce(dateKey)
    fun getAllPhotos(): Flow<List<PhotoEntity>> = photoDao.getAllPhotos()
    suspend fun getAllPhotosForBackup() = photoDao.getAllForBackup()
    suspend fun addPhoto(p: PhotoEntity): Long = photoDao.insertPhoto(p)
    suspend fun setPhotoDriveFileId(id: Long, fileId: String) = photoDao.setDriveFileId(id, fileId)

    suspend fun mergePhotosFromBackup(items: List<PhotoEntity>): List<PhotoEntity> {
        val needDownload = mutableListOf<PhotoEntity>()
        items.forEach { remote ->
            val existing = photoDao.findMatch(remote.dateKey, remote.fileName)
            if (existing == null) {
                photoDao.insertPhoto(remote)
                needDownload += remote
            } else if (existing.driveFileId == null && remote.driveFileId != null) {
                photoDao.setDriveFileId(existing.id, remote.driveFileId)
                needDownload += remote.copy(id = existing.id)
            }
        }
        return needDownload
    }

    fun getMoodForDate(dateKey: String): Flow<MoodEntity?> = moodDao.getForDate(dateKey)
    suspend fun getMoodForDateOnce(dateKey: String) = moodDao.getForDateOnce(dateKey)
    suspend fun getAllMoodForBackup() = moodDao.getAllForBackup()

    suspend fun saveMood(dateKey: String, missedPercent: Int, lovedPercent: Int): Boolean {
        if (moodDao.getForDateOnce(dateKey) != null) return false
        return try {
            moodDao.insert(MoodEntity(dateKey = dateKey, missedPercent = missedPercent, lovedPercent = lovedPercent))
            true
        } catch (e: Exception) { false }
    }

    suspend fun mergeMoodFromBackup(items: List<MoodEntity>) {
        items.forEach { remote ->
            if (moodDao.getForDateOnce(remote.dateKey) == null) {
                try { moodDao.insert(remote) } catch (e: Exception) { /* already exists, ignore */ }
            }
        }
    }

    // ── Daily videos ─────────────────────────────────────────────
    fun getVideosForDate(dateKey: String): Flow<List<VideoEntity>> = videoDao.getVideosForDate(dateKey)
    suspend fun getVideosForDateOnce(dateKey: String) = videoDao.getVideosForDateOnce(dateKey)
    suspend fun getAllVideosForBackup() = videoDao.getAllForBackup()
    suspend fun addVideo(v: VideoEntity): Long = videoDao.insertVideo(v)
    suspend fun setVideoDriveFileId(id: Long, fileId: String) = videoDao.setDriveFileId(id, fileId)
    suspend fun getVideoById(id: Long) = videoDao.getById(id)
    suspend fun deleteVideo(id: Long) = videoDao.deleteById(id)

    /** Same idea as photos: returns the clips whose file still has to be downloaded. */
    suspend fun mergeVideosFromBackup(items: List<VideoEntity>): List<VideoEntity> {
        val needDownload = mutableListOf<VideoEntity>()
        items.forEach { remote ->
            val existing = videoDao.findMatch(remote.dateKey, remote.fileName)
            if (existing == null) {
                videoDao.insertVideo(remote.copy(id = 0))
                needDownload += remote
            } else if (existing.driveFileId == null && remote.driveFileId != null) {
                videoDao.setDriveFileId(existing.id, remote.driveFileId)
                needDownload += remote.copy(id = existing.id)
            }
        }
        return needDownload
    }

    // ── Daily checklist ──────────────────────────────────────────
    fun getChecklistForDate(dateKey: String): Flow<ChecklistEntity?> = checklistDao.getForDate(dateKey)
    suspend fun getChecklistForDateOnce(dateKey: String) = checklistDao.getForDateOnce(dateKey)
    suspend fun getAllChecklistForBackup() = checklistDao.getAllForBackup()
    suspend fun setChecklist(item: ChecklistEntity) = checklistDao.upsert(item)

    /** The most recently changed copy of a day wins. */
    suspend fun mergeChecklistFromBackup(items: List<ChecklistEntity>) {
        items.forEach { remote ->
            val local = checklistDao.getForDateOnce(remote.dateKey)
            if (local == null || remote.updatedAt > local.updatedAt) checklistDao.upsert(remote)
        }
    }

    suspend fun searchEntries(q: String) = diaryDao.searchEntries(q)

    fun getAllStarred(): Flow<List<StarredItemEntity>> = starredDao.getAllStarred()
    suspend fun addStarred(item: StarredItemEntity): Long = starredDao.insertStarred(item)
    suspend fun removeStarred(id: Long) = starredDao.deleteStarredById(id)

    fun getUpcomingReminders() = reminderDao.getUpcomingReminders()
    fun getCompletedReminders() = reminderDao.getCompletedReminders()
    suspend fun upsertReminder(r: ReminderEntity): Long = reminderDao.upsertReminder(r)
    suspend fun deleteReminder(r: ReminderEntity) = reminderDao.deleteReminder(r)
    suspend fun markReminderCompleted(id: Long) = reminderDao.markCompleted(id)

    fun getVersionHistory(dateKey: String) = versionHistoryDao.getHistoryForDate(dateKey)

    suspend fun saveDrawing(d: DrawingEntity): Long = drawingDao.upsertDrawing(d)

    private fun buildTitle(date: LocalDate): String {
        val dow = date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
        val mon = date.month.getDisplayName(TextStyle.FULL, Locale.getDefault())
        return "$dow, $mon ${date.dayOfMonth}, ${date.year}"
    }
}
