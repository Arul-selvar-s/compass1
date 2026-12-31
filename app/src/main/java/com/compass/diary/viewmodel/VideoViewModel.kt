package com.compass.diary.viewmodel

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.compass.diary.data.local.entity.VideoEntity
import com.compass.diary.data.repository.DiaryRepository
import com.compass.diary.data.repository.DriveSync
import com.compass.diary.util.AppSyncManager
import com.compass.diary.util.PreferencesManager
import com.compass.diary.util.VideoCompressor
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

@HiltViewModel
class VideoViewModel @Inject constructor(
    private val repo: DiaryRepository,
    private val driveSync: DriveSync,
    private val prefs: PreferencesManager,
    private val appSync: AppSyncManager,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private companion object {
        /** Saving a clip must finish even if the person leaves the screen while it compresses. */
        val saveScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    }

    private fun videosDir(): File = File(context.filesDir, "videos").apply { mkdirs() }

    fun videosForDate(dateKey: String) = repo.getVideosForDate(dateKey)

    val masterControlEnabled: StateFlow<Boolean> = prefs.isMasterControlEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private var pendingCaptureFile: File? = null

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving

    fun createCaptureUri(): Uri {
        val temp = File(context.cacheDir, "video_capture_${System.currentTimeMillis()}.mp4")
        pendingCaptureFile = temp
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", temp)
    }

    fun discardCapture() {
        pendingCaptureFile?.delete()
        pendingCaptureFile = null
    }

    fun currentCaptureFile(): File? = pendingCaptureFile

    /**
     * Compresses the clip (keeping it sharp, cut to 10 s), stores it, uploads it and tells the screen
     * when it is done. If compression is impossible on this phone the original is kept as is, so a
     * clip is never lost.
     */
    fun savePendingCapture(dateKey: String, onDone: (Boolean) -> Unit) {
        val temp = pendingCaptureFile
        if (temp == null || !temp.exists() || temp.length() == 0L) {
            discardCapture()
            onDone(false)
            return
        }
        _isSaving.value = true
        saveScope.launch {
            var saved = false
            try {
                val out = File(videosDir(), "video_${dateKey}_${System.currentTimeMillis()}.mp4")
                val compressed = VideoCompressor.compress(context, temp, out)
                if (!compressed) {
                    out.delete()
                    withContext(Dispatchers.IO) { temp.copyTo(out, overwrite = true) }
                }
                if (out.exists() && out.length() > 0) {
                    val duration = withContext(Dispatchers.IO) { VideoCompressor.durationMs(out) }
                    val id = repo.addVideo(VideoEntity(dateKey = dateKey, fileName = out.name, durationMs = duration))
                    try {
                        driveSync.uploadVideoFile(out).onSuccess { fileId -> repo.setVideoDriveFileId(id, fileId) }
                    } catch (e: Exception) { /* the sync below will retry */ }
                    appSync.requestPush()
                    saved = true
                }
            } catch (e: Exception) {
                saved = false
            } finally {
                withContext(Dispatchers.IO) { temp.delete() }
                pendingCaptureFile = null
                _isSaving.value = false
            }
            onDone(saved)
        }
    }

    fun videoFile(fileName: String): File = File(videosDir(), fileName)

    /** Master Control only. */
    fun deleteVideoEntry(id: Long) {
        viewModelScope.launch {
            val v = repo.getVideoById(id)
            repo.deleteVideo(id)
            if (v != null) {
                val f = videoFile(v.fileName)
                if (f.exists()) f.delete()
            }
            appSync.requestPush()
        }
    }
}
