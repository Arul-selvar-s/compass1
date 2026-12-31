package com.compass.diary.ui.screens.editor

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.compass.diary.data.local.entity.VideoEntity
import com.compass.diary.ui.theme.CompassColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date

/** First frame of a clip with a play icon on top. */
@Composable
fun VideoThumb(file: File, modifier: Modifier = Modifier) {
    val frame by produceState<Bitmap?>(initialValue = null, file.absolutePath) {
        value = withContext(Dispatchers.IO) {
            try {
                val r = MediaMetadataRetriever()
                try {
                    r.setDataSource(file.absolutePath)
                    r.getFrameAtTime(0L)
                } finally {
                    r.release()
                }
            } catch (e: Exception) { null }
        }
    }
    Box(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        frame?.let {
            Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Icon(Icons.Default.PlayCircle, "Play", Modifier.size(32.dp), tint = Color.White.copy(alpha = 0.9f))
    }
}

/** The "video of the day" row shown in the notes list. */
@Composable
fun VideoDayRow(
    video: VideoEntity,
    file: File,
    replaced: Boolean,
    timeFmt: SimpleDateFormat,
    onOpen: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().clickable { onOpen() }
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            VideoThumb(file, Modifier.size(72.dp).clip(RoundedCornerShape(10.dp)))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Video of the day", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                val secs = (video.durationMs / 1000).coerceAtLeast(0)
                Text(
                    (if (replaced) "Video replaced " else "Video taken ") + timeFmt.format(Date(video.takenAt)) +
                        if (secs > 0) "  \u2022  ${secs}s" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = CompassColors.Blue400
                )
                Text("Tap to play", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Full player. Tap the picture to pause / play. [onDelete] is only given in Master Control. */
@Composable
fun VideoPlayerDialog(file: File, onDismiss: () -> Unit, onDelete: (() -> Unit)?) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.Black,
            modifier = Modifier.fillMaxWidth().padding(12.dp)
        ) {
            Column {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            setVideoPath(file.absolutePath)
                            setOnPreparedListener { start() }
                            setOnCompletionListener { seekTo(0) }
                            setOnClickListener { if (isPlaying) pause() else start() }
                        }
                    },
                    onRelease = { it.stopPlayback() },
                    modifier = Modifier.fillMaxWidth().height(460.dp)
                )
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = onDismiss) { Text("Close", color = Color.White) }
                    if (onDelete != null) {
                        TextButton(onClick = onDelete) {
                            Icon(Icons.Default.Delete, null, Modifier.size(16.dp), tint = CompassColors.Error)
                            Spacer(Modifier.width(6.dp))
                            Text("Delete", color = CompassColors.Error)
                        }
                    }
                }
            }
        }
    }
}

/** Silent looping preview used in the "Save this video?" dialog. */
@Composable
fun VideoLoopPreview(file: File) {
    AndroidView(
        factory = { ctx ->
            VideoView(ctx).apply {
                setVideoPath(file.absolutePath)
                setOnPreparedListener { mp ->
                    mp.isLooping = true
                    mp.setVolume(0f, 0f)
                    start()
                }
            }
        },
        onRelease = { it.stopPlayback() },
        modifier = Modifier.fillMaxWidth().height(320.dp)
    )
}
