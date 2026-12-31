package com.compass.diary.util

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

/**
 * Makes a phone-camera clip small without making it look worse.
 *
 * The camera app records at a very high bitrate (~20 Mbit/s, i.e. ~25 MB for 10 s). This re-encodes
 * it to H.264 at 5 Mbit/s, keeping the original resolution and frame rate (~6 MB for 10 s). It is the
 * same idea WhatsApp uses: a modern encoder spends the bits where the picture needs them.
 * It also cuts the clip to [MAX_MS] in case the camera app ignored the 10-second limit.
 */
object VideoCompressor {
    const val MAX_MS = 10_000L
    private const val BITRATE = 5_000_000

    fun durationMs(file: File): Long = try {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(file.absolutePath)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } finally {
            r.release()
        }
    } catch (e: Exception) { 0L }

    /** True when [output] now holds the compressed (and trimmed) video. */
    @androidx.annotation.OptIn(UnstableApi::class)
    suspend fun compress(context: Context, input: File, output: File, maxMs: Long = MAX_MS): Boolean =
        withContext(Dispatchers.Main) {   // Transformer must be started from a thread with a Looper
            suspendCancellableCoroutine<Boolean> { cont ->
                try {
                    if (output.exists()) output.delete()
                    val encoderFactory = DefaultEncoderFactory.Builder(context)
                        .setRequestedVideoEncoderSettings(
                            VideoEncoderSettings.Builder().setBitrate(BITRATE).build()
                        )
                        .build()
                    val transformer = Transformer.Builder(context)
                        .setVideoMimeType(MimeTypes.VIDEO_H264)
                        .setEncoderFactory(encoderFactory)
                        .addListener(object : Transformer.Listener {
                            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                                if (cont.isActive) cont.resume(true)
                            }

                            override fun onError(
                                composition: Composition,
                                exportResult: ExportResult,
                                exportException: ExportException
                            ) {
                                if (cont.isActive) cont.resume(false)
                            }
                        })
                        .build()

                    val mediaItem = MediaItem.Builder()
                        .setUri(Uri.fromFile(input))
                        .setClippingConfiguration(
                            MediaItem.ClippingConfiguration.Builder().setEndPositionMs(maxMs).build()
                        )
                        .build()

                    transformer.start(EditedMediaItem.Builder(mediaItem).build(), output.absolutePath)
                    cont.invokeOnCancellation { transformer.cancel() }
                } catch (e: Exception) {
                    if (cont.isActive) cont.resume(false)
                }
            }
        } && output.exists() && output.length() > 0
}
