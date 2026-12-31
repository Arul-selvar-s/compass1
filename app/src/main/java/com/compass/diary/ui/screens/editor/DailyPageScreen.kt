package com.compass.diary.ui.screens.editor

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContract
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddReaction
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.compass.diary.data.local.entity.NoteMessageEntity
import com.compass.diary.data.local.entity.SongMessageEntity
import com.compass.diary.data.local.entity.VoiceMessageEntity
import com.compass.diary.ui.theme.CompassColors
import com.compass.diary.viewmodel.DiaryViewModel
import com.compass.diary.viewmodel.ChecklistViewModel
import com.compass.diary.viewmodel.PhotoViewModel
import com.compass.diary.viewmodel.VideoViewModel
import com.compass.diary.viewmodel.SongViewModel
import com.compass.diary.viewmodel.VoiceViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.*

/** Only 4 quick taps now — the 5th slot in the picker opens the keyboard for any emoji. */
private val QUICK_REACTIONS = listOf("\u2764\uFE0F", "\uD83D\uDE02", "\uD83D\uDE2E", "\uD83D\uDE22")

private fun localDateOf(millis: Long): LocalDate =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()

private fun openYoutube(context: Context, url: String) {
    try {
        val appIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply { setPackage("com.google.android.youtube") }
        context.startActivity(appIntent)
    } catch (e: Exception) {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}

/** Opens the phone's own camera in video mode, asking for high quality and at most 10 seconds. */
private class CaptureVideoLimited : ActivityResultContract<Uri, Boolean>() {
    override fun createIntent(context: Context, input: Uri): Intent =
        Intent(MediaStore.ACTION_VIDEO_CAPTURE).apply {
            putExtra(MediaStore.EXTRA_OUTPUT, input)
            putExtra(MediaStore.EXTRA_DURATION_LIMIT, 10)
            putExtra(MediaStore.EXTRA_VIDEO_QUALITY, 1)
            clipData = ClipData.newRawUri("", input)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }

    override fun parseResult(resultCode: Int, intent: Intent?): Boolean = resultCode == Activity.RESULT_OK
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyPageScreen(
    dateKey: String,
    onBack: () -> Unit,
    onAI: () -> Unit,
    onPlaySong: (Long) -> Unit,
    viewModel: DiaryViewModel = hiltViewModel(),
    songViewModel: SongViewModel = hiltViewModel(),
    voiceViewModel: VoiceViewModel = hiltViewModel(),
    photoViewModel: PhotoViewModel = hiltViewModel(),
    videoViewModel: VideoViewModel = hiltViewModel(),
    checklistViewModel: ChecklistViewModel = hiltViewModel()
) {
    val entry     by viewModel.currentEntry.collectAsState()
    val todayKey  by viewModel.todayKey.collectAsState()
    val messages  by remember(dateKey) { viewModel.notesForDate(dateKey) }.collectAsState(initial = emptyList())
    val allSongs  by songViewModel.songs.collectAsState()
    val allVoice  by voiceViewModel.messages.collectAsState()
    val playingId by voiceViewModel.playingId.collectAsState()
    val dayPhotos by remember(dateKey) { photoViewModel.photosForDate(dateKey) }.collectAsState(initial = emptyList())
    val mood      by remember(dateKey) { viewModel.moodForDate(dateKey) }.collectAsState(initial = null)
    val masterOn  by viewModel.masterControlEnabled.collectAsState()
    val dayVideos by remember(dateKey) { videoViewModel.videosForDate(dateKey) }.collectAsState(initial = emptyList())
    val checklist by remember(dateKey) { checklistViewModel.checklistFor(dateKey) }.collectAsState(initial = null)
    val isSavingVideo by videoViewModel.isSaving.collectAsState()

    val context = LocalContext.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val timeFmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }

    var input by remember { mutableStateOf("") }
    val isToday = dateKey == todayKey
    val latestPhoto = dayPhotos.maxByOrNull { it.takenAt }

    var showCapturePreview by remember { mutableStateOf(false) }
    var pendingCaptureUri by remember { mutableStateOf<Uri?>(null) }
    var showFullPhoto by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<NoteMessageEntity?>(null) }
    var deletingNote by remember { mutableStateOf<NoteMessageEntity?>(null) }
    var deletingPhoto by remember { mutableStateOf(false) }
    var reactingTo by remember { mutableStateOf<NoteMessageEntity?>(null) }
    var showVideoPreview by remember { mutableStateOf(false) }
    var showVideoViewer by remember { mutableStateOf(false) }
    var deletingVideo by remember { mutableStateOf(false) }
    var wantVideoAfterPermission by remember { mutableStateOf(false) }

    var missedSlider by remember(dateKey) { mutableFloatStateOf(50f) }
    var lovedSlider by remember(dateKey) { mutableFloatStateOf(50f) }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success) showCapturePreview = true else photoViewModel.discardCapture()
    }
    fun launchCamera() {
        val uri = photoViewModel.createCaptureUri()
        pendingCaptureUri = uri
        cameraLauncher.launch(uri)
    }
    val videoLauncher = rememberLauncherForActivityResult(CaptureVideoLimited()) { success ->
        if (success) showVideoPreview = true else videoViewModel.discardCapture()
    }
    fun launchVideo() {
        videoLauncher.launch(videoViewModel.createCaptureUri())
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) { if (wantVideoAfterPermission) launchVideo() else launchCamera() } }

    fun requestCamera() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        if (granted) launchCamera() else {
            wantVideoAfterPermission = false
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun requestVideo() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        if (granted) launchVideo() else {
            wantVideoAfterPermission = true
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val canTakePhoto = dayPhotos.size < 2 || masterOn
    val canTakeVideo = dayVideos.size < 2 || masterOn
    val latestVideo = dayVideos.maxByOrNull { it.takenAt }

    // 2027 challenge checklist: day 1 = 1 Jan 2027 … day 365 = 31 Dec 2027
    val challengeDate = remember(dateKey) { runCatching { LocalDate.parse(dateKey) }.getOrNull() }
    val showChecklist = challengeDate != null && ChallengeRange.contains(challengeDate)
    val checklistEditable = dateKey <= todayKey   // today and past days, never future days

    val dayDate = remember(dateKey) { runCatching { LocalDate.parse(dateKey) }.getOrNull() }
    val songsToday = remember(allSongs, dateKey) { allSongs.filter { dayDate != null && localDateOf(it.sentAt) == dayDate } }
    val voiceToday = remember(allVoice, dateKey) { allVoice.filter { dayDate != null && localDateOf(it.sentAt) == dayDate } }

    LaunchedEffect(dateKey) { viewModel.selectEntry(dateKey) }
    LaunchedEffect(messages.size, songsToday.size, voiceToday.size) {
        scope.launch { if (messages.isNotEmpty()) listState.animateScrollToItem(0) }
    }

    fun send() {
        val text = input.trim()
        if (text.isBlank()) return
        viewModel.sendNote(dateKey, text)
        input = ""
    }

    Scaffold(
        topBar = {
          Column {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (latestPhoto != null) {
                            val file = remember(latestPhoto.fileName) { photoViewModel.photoFile(latestPhoto.fileName) }
                            val bmp = remember(latestPhoto.fileName) { runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull() }
                            if (bmp != null) {
                                Image(
                                    bmp.asImageBitmap(), "Today's photo",
                                    modifier = Modifier.size(36.dp).clip(CircleShape).clickable { showFullPhoto = true },
                                    contentScale = ContentScale.Crop
                                )
                                Spacer(Modifier.width(10.dp))
                            }
                        }
                        Column {
                            Text(entry?.title ?: dateKey, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text("${entry?.wordCount ?: 0} words", style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (latestPhoto != null) {
                                val label = if (dayPhotos.size >= 2) "Photo replaced" else "Photo taken"
                                Text("$label ${timeFmt.format(Date(latestPhoto.takenAt))}",
                                    style = MaterialTheme.typography.labelSmall, color = CompassColors.Blue400)
                            }
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { if (canTakePhoto) requestCamera() }, enabled = canTakePhoto) {
                        Icon(Icons.Default.CameraAlt, "Take photo",
                            tint = if (canTakePhoto) LocalContentColor.current else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
                    }
                    IconButton(onClick = { if (canTakeVideo) requestVideo() }, enabled = canTakeVideo) {
                        Icon(Icons.Default.Videocam, "Take video",
                            tint = if (canTakeVideo) LocalContentColor.current else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
                    }
                    IconButton(onClick = { viewModel.starWholeDay(dateKey) }) {
                        Icon(Icons.Default.Star, "Star this day", tint = CompassColors.Star)
                    }
                }
            )
            if (showChecklist && challengeDate != null) {
                DailyChecklistBar(
                    date = challengeDate,
                    checklist = checklist,
                    canEdit = checklistEditable,
                    onChange = { field, value -> checklistViewModel.set(dateKey, field, value) }
                )
            }
          }
        },
        bottomBar = {
            Column(Modifier.fillMaxWidth().imePadding().background(MaterialTheme.colorScheme.surface)) {
                if (mood != null) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Text("Missed you: ${mood!!.missedPercent}%", style = MaterialTheme.typography.labelMedium)
                        Text("Loved you: ${mood!!.lovedPercent}%", style = MaterialTheme.typography.labelMedium)
                    }
                } else if (isToday) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                        Text("How much you missed me today  ${missedSlider.toInt()}%", style = MaterialTheme.typography.labelSmall)
                        Slider(value = missedSlider, onValueChange = { missedSlider = it }, valueRange = 0f..100f)
                        Text("How much loved me today  ${lovedSlider.toInt()}%", style = MaterialTheme.typography.labelSmall)
                        Slider(value = lovedSlider, onValueChange = { lovedSlider = it }, valueRange = 0f..100f)
                        TextButton(
                            onClick = {
                                viewModel.saveMood(dateKey, missedSlider.toInt(), lovedSlider.toInt()) { }
                            },
                            modifier = Modifier.align(Alignment.End)
                        ) { Text("Save") }
                    }
                }

                if (masterOn) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Edit, null, Modifier.size(14.dp), tint = CompassColors.Error)
                        Spacer(Modifier.width(6.dp))
                        Text("Master Control on — edit/delete icons visible on each note",
                            style = MaterialTheme.typography.labelSmall, color = CompassColors.Error)
                    }
                }

                Row(
                    Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        placeholder = { Text("Write something…") },
                        modifier = Modifier.weight(1f),
                        maxLines = 5
                    )
                    Spacer(Modifier.width(8.dp))
                    IconButton(
                        onClick = { send() },
                        enabled = input.isNotBlank(),
                        modifier = Modifier
                            .size(48.dp)
                            .background(if (input.isNotBlank()) CompassColors.Blue600 else MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(24.dp))
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, "Send", tint = if (input.isNotBlank()) Color.White else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            reverseLayout = true,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (latestVideo != null) {
                item(key = "video_of_the_day") {
                    VideoDayRow(
                        video = latestVideo,
                        file = videoViewModel.videoFile(latestVideo.fileName),
                        replaced = dayVideos.size >= 2,
                        timeFmt = timeFmt,
                        onOpen = { showVideoViewer = true }
                    )
                }
            }

            if (voiceToday.isNotEmpty() || songsToday.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (songsToday.isNotEmpty()) {
                            Text("Songs from this day", style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            songsToday.forEach { s -> DaySongRow(s, timeFmt) { onPlaySong(s.id) } }
                        }
                        if (voiceToday.isNotEmpty()) {
                            Text("Voice messages from this day", style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            voiceToday.forEach { v -> DayVoiceRow(v, playingId == v.id, timeFmt) { voiceViewModel.togglePlay(v) } }
                        }
                        HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    }
                }
            }

            if (messages.isEmpty() && songsToday.isEmpty() && voiceToday.isEmpty()) {
                item {
                    Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Nothing written yet — say something below",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            items(messages.reversed(), key = { it.id }) { msg ->
                NoteBubble(
                    msg, timeFmt,
                    masterOn = masterOn,
                    onStar = { viewModel.starNoteMessage(dateKey, msg.text) },
                    onEdit = { editingNote = msg },
                    onDelete = { deletingNote = msg },
                    onReactTap = { reactingTo = msg }
                )
            }
        }
    }

    if (showCapturePreview) {
        val file = photoViewModel.currentCaptureFile()
        AlertDialog(
            onDismissRequest = { /* force an explicit choice */ },
            title = { Text("Save this photo?") },
            text = {
                if (file != null) {
                    val bmp = remember(file) { runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull() }
                    if (bmp != null) {
                        Image(bmp.asImageBitmap(), null, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Crop)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    photoViewModel.savePendingCapture(dateKey)
                    showCapturePreview = false
                }, colors = ButtonDefaults.buttonColors(containerColor = CompassColors.Blue600)) { Text("Save") }
            },
            dismissButton = {
                OutlinedButton(onClick = {
                    photoViewModel.discardCapture()
                    showCapturePreview = false
                    launchCamera()
                }) { Text("Retake") }
            }
        )
    }

    if (showFullPhoto && latestPhoto != null) {
        val file = photoViewModel.photoFile(latestPhoto.fileName)
        Dialog(onDismissRequest = { showFullPhoto = false }) {
            Column {
                val bmp = remember(latestPhoto.fileName) { runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull() }
                if (bmp != null) {
                    Image(bmp.asImageBitmap(), "Photo", Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.Fit)
                }
                if (masterOn) {
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { deletingPhoto = true },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = CompassColors.Error)
                    ) {
                        Icon(Icons.Default.Delete, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp))
                        Text("Delete this photo")
                    }
                }
            }
        }
    }

    if (deletingPhoto && latestPhoto != null) {
        AlertDialog(
            onDismissRequest = { deletingPhoto = false },
            icon = { Icon(Icons.Default.Delete, null, tint = CompassColors.Error) },
            title = { Text("Delete this photo?") },
            text = { Text("This permanently removes the photo — Master Control only, this cannot be undone from within the app.") },
            confirmButton = {
                TextButton(onClick = {
                    photoViewModel.deletePhotoEntry(latestPhoto.id)
                    deletingPhoto = false
                    showFullPhoto = false
                }) { Text("Delete", color = CompassColors.Error) }
            },
            dismissButton = { TextButton(onClick = { deletingPhoto = false }) { Text("Cancel") } }
        )
    }

    if (editingNote != null) {
        var text by remember(editingNote!!.id) { mutableStateOf(editingNote!!.text) }
        AlertDialog(
            onDismissRequest = { editingNote = null },
            title = { Text("Edit note") },
            text = {
                OutlinedTextField(value = text, onValueChange = { text = it }, modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 6)
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.editNote(editingNote!!.id, dateKey, text)
                    editingNote = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editingNote = null }) { Text("Cancel") } }
        )
    }

    if (deletingNote != null) {
        AlertDialog(
            onDismissRequest = { deletingNote = null },
            icon = { Icon(Icons.Default.Delete, null, tint = CompassColors.Error) },
            title = { Text("Delete this note?") },
            text = { Text("This permanently removes it — Master Control only.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteNote(deletingNote!!.id, dateKey)
                    deletingNote = null
                }) { Text("Delete", color = CompassColors.Error) }
            },
            dismissButton = { TextButton(onClick = { deletingNote = null }) { Text("Cancel") } }
        )
    }

    if (showVideoPreview) {
        val tmp = videoViewModel.currentCaptureFile()
        AlertDialog(
            onDismissRequest = { /* force an explicit choice */ },
            title = { Text(if (isSavingVideo) "Saving video\u2026" else "Save this video?") },
            text = {
                if (isSavingVideo) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        Text("Making it small but still sharp. This takes a few seconds.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                } else if (tmp != null) {
                    VideoLoopPreview(tmp)
                }
            },
            confirmButton = {
                Button(
                    enabled = !isSavingVideo,
                    onClick = {
                        videoViewModel.savePendingCapture(dateKey) { ok ->
                            showVideoPreview = false
                            if (!ok) Toast.makeText(context, "Couldn't save that video \u2014 please try again", Toast.LENGTH_LONG).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CompassColors.Blue600)
                ) { Text("Save") }
            },
            dismissButton = {
                OutlinedButton(
                    enabled = !isSavingVideo,
                    onClick = {
                        videoViewModel.discardCapture()
                        showVideoPreview = false
                        requestVideo()
                    }
                ) { Text("Retake") }
            }
        )
    }

    if (showVideoViewer && latestVideo != null) {
        VideoPlayerDialog(
            file = videoViewModel.videoFile(latestVideo.fileName),
            onDismiss = { showVideoViewer = false },
            onDelete = if (masterOn) ({ deletingVideo = true }) else null
        )
    }

    if (deletingVideo && latestVideo != null) {
        AlertDialog(
            onDismissRequest = { deletingVideo = false },
            icon = { Icon(Icons.Default.Delete, null, tint = CompassColors.Error) },
            title = { Text("Delete this video?") },
            text = { Text("This permanently removes the video \u2014 Master Control only, this cannot be undone from within the app.") },
            confirmButton = {
                TextButton(onClick = {
                    videoViewModel.deleteVideoEntry(latestVideo.id)
                    deletingVideo = false
                    showVideoViewer = false
                }) { Text("Delete", color = CompassColors.Error) }
            },
            dismissButton = { TextButton(onClick = { deletingVideo = false }) { Text("Cancel") } }
        )
    }

    if (reactingTo != null) {
        val note = reactingTo!!
        var showEmojiKeyboard by remember(note.id) { mutableStateOf(false) }
        var emojiInput by remember(note.id) { mutableStateOf("") }
        val emojiFocusRequester = remember { FocusRequester() }

        LaunchedEffect(showEmojiKeyboard) {
            if (showEmojiKeyboard) {
                emojiInput = ""
                emojiFocusRequester.requestFocus()
            }
        }
        LaunchedEffect(emojiInput) {
            if (emojiInput.isNotBlank()) {
                viewModel.reactToNote(note.id, emojiInput)
                reactingTo = null
            }
        }

        AlertDialog(
            onDismissRequest = { reactingTo = null },
            title = { Text("React") },
            text = {
                Column {
                    if (showEmojiKeyboard) {
                        Text("Pick an emoji from your keyboard", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = emojiInput,
                            onValueChange = { emojiInput = it },
                            placeholder = { Text("Open your keyboard's emoji panel") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().focusRequester(emojiFocusRequester)
                        )
                    } else {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            QUICK_REACTIONS.forEach { emoji ->
                                val isCurrent = note.reaction == emoji
                                Surface(
                                    color = if (isCurrent) CompassColors.Blue600.copy(alpha = 0.2f) else Color.Transparent,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.clickable {
                                        viewModel.reactToNote(note.id, if (isCurrent) null else emoji)
                                        reactingTo = null
                                    }
                                ) {
                                    Text(emoji, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(8.dp))
                                }
                            }
                            Surface(
                                color = Color.Transparent,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.clickable { showEmojiKeyboard = true }
                            ) {
                                Icon(
                                    Icons.Default.Keyboard, "More emoji",
                                    modifier = Modifier.padding(8.dp).size(28.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (!note.reaction.isNullOrBlank()) {
                            Spacer(Modifier.height(12.dp))
                            TextButton(
                                onClick = {
                                    viewModel.reactToNote(note.id, null)
                                    reactingTo = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.RemoveCircleOutline, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Remove reaction")
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { reactingTo = null }) { Text("Close") } }
        )
    }
}

@Composable
private fun NoteBubble(
    msg: NoteMessageEntity,
    timeFmt: SimpleDateFormat,
    masterOn: Boolean,
    onStar: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onReactTap: () -> Unit
) {
    var starred by remember(msg.id) { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        SelectionContainer {
            Text(msg.text, style = MaterialTheme.typography.bodyLarge)
        }
        if (!msg.reaction.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.clickable { onReactTap() }
            ) {
                Text(msg.reaction, style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text(timeFmt.format(Date(msg.sentAt)), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
            Row {
                if (masterOn) {
                    IconButton(onClick = onEdit, Modifier.size(24.dp)) {
                        Icon(Icons.Default.Edit, "Edit", tint = CompassColors.Blue400, modifier = Modifier.size(14.dp))
                    }
                    Spacer(Modifier.width(4.dp))
                    IconButton(onClick = onDelete, Modifier.size(24.dp)) {
                        Icon(Icons.Default.Delete, "Delete", tint = CompassColors.Error, modifier = Modifier.size(14.dp))
                    }
                    Spacer(Modifier.width(4.dp))
                }
                IconButton(onClick = onReactTap, Modifier.size(24.dp)) {
                    Icon(Icons.Default.AddReaction, "React", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = { onStar(); starred = true }, Modifier.size(24.dp)) {
                    Icon(if (starred) Icons.Default.Star else Icons.Default.StarBorder, "Star",
                        tint = if (starred) CompassColors.Star else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun DaySongRow(song: SongMessageEntity, timeFmt: SimpleDateFormat, onOpen: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().clickable { onOpen() }) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.PlayCircle, null, Modifier.size(22.dp), tint = Color(0xFFFF0000))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(if (song.sender == "JENMASANI") "Jenmasani" else "Kutty Golu", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                if (!song.title.isNullOrBlank()) Text(song.title, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                if (!song.note.isNullOrBlank()) Text(song.note, style = MaterialTheme.typography.bodySmall)
            }
            Text(timeFmt.format(Date(song.sentAt)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DayVoiceRow(msg: VoiceMessageEntity, isPlaying: Boolean, timeFmt: SimpleDateFormat, onToggle: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().clickable { onToggle() }) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Mic, null, Modifier.size(20.dp), tint = CompassColors.Blue400)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(if (isPlaying) "Playing…" else "Tap to play", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                if (!msg.note.isNullOrBlank()) Text(msg.note, style = MaterialTheme.typography.bodySmall)
            }
            Text(timeFmt.format(Date(msg.sentAt)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
