package com.atomind.chat.data.store

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.atomind.chat.data.model.Attachment
import com.atomind.chat.data.model.MediaTypes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

/**
 * Copies picked media into app-private storage, normalising images so the payload sent to the
 * model stays small (1536 px long edge, JPEG) regardless of what the camera produced.
 */
class AttachmentStore(private val context: Context) {

    private val dir: File = File(context.filesDir, "attachments").apply { mkdirs() }

    companion object {
        const val MAX_IMAGE_EDGE = 1536
        const val MAX_FILE_BYTES = 20L * 1024 * 1024
        const val MAX_VIDEO_BYTES = 64L * 1024 * 1024
        const val MAX_AUDIO_BYTES = 32L * 1024 * 1024
        const val MAX_VIDEO_THUMB_EDGE = 512
    }

    suspend fun importImage(uri: Uri, name: String): Attachment? = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0) return@runCatching null

            val sample = sampleSize(bounds.outWidth, bounds.outHeight, MAX_IMAGE_EDGE * 2)
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            var bitmap = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return@runCatching null

            val rotation = runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                        else -> 0f
                    }
                } ?: 0f
            }.getOrDefault(0f)

            if (rotation != 0f) {
                val m = Matrix().apply { postRotate(rotation) }
                val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, m, true)
                if (rotated != bitmap) bitmap.recycle()
                bitmap = rotated
            }

            val scaled = scaleDown(bitmap, MAX_IMAGE_EDGE)
            if (scaled != bitmap) bitmap.recycle()

            val out = File(dir, "${UUID.randomUUID()}.jpg")
            out.outputStream().use { os ->
                val canvasBitmap = flattenOnWhite(scaled)
                canvasBitmap.compress(Bitmap.CompressFormat.JPEG, 88, os)
                if (canvasBitmap != scaled) canvasBitmap.recycle()
            }
            val w = scaled.width
            val h = scaled.height
            scaled.recycle()

            Attachment(
                id = UUID.randomUUID().toString(),
                kind = "image",
                name = name.ifBlank { "image.jpg" },
                mimeType = MediaTypes.IMAGE_JPEG,
                path = out.absolutePath,
                sizeBytes = out.length(),
                width = w,
                height = h
            )
        }.getOrNull()
    }

    /** Saves an in-memory PNG (agent screenshots) with the same normalisation as picked images. */
    suspend fun importBytes(bytes: ByteArray, name: String): Attachment? = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@runCatching null
            val scaled = scaleDown(bitmap, MAX_IMAGE_EDGE)
            val out = File(dir, "${UUID.randomUUID()}.jpg")
            out.outputStream().use { os ->
                val canvasBitmap = flattenOnWhite(scaled)
                canvasBitmap.compress(Bitmap.CompressFormat.JPEG, 88, os)
                if (canvasBitmap != scaled) canvasBitmap.recycle()
            }
            val w = scaled.width
            val h = scaled.height
            scaled.recycle()
            if (scaled != bitmap) bitmap.recycle()
            Attachment(
                id = UUID.randomUUID().toString(),
                kind = "image",
                name = name.ifBlank { "screen.jpg" },
                mimeType = MediaTypes.IMAGE_JPEG,
                path = out.absolutePath,
                sizeBytes = out.length(),
                width = w,
                height = h
            )
        }.getOrNull()
    }

    suspend fun importDocument(uri: Uri, name: String, mime: String): Attachment? =
        withContext(Dispatchers.IO) {
            runCatching {
                val ext = name.substringAfterLast('.', "bin").take(8)
                val out = File(dir, "${UUID.randomUUID()}.$ext")
                var copied = 0L
                context.contentResolver.openInputStream(uri)?.use { input ->
                    out.outputStream().use { os ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            copied += n
                            if (copied > MAX_FILE_BYTES) throw IllegalStateException("file too large")
                            os.write(buf, 0, n)
                        }
                    }
                } ?: return@runCatching null
                Attachment(
                    id = UUID.randomUUID().toString(),
                    kind = MediaTypes.kindOf(mime),
                    name = name.ifBlank { out.name },
                    mimeType = mime,
                    path = out.absolutePath,
                    sizeBytes = out.length()
                )
            }.getOrNull()
        }

    /** Streams a picked video into app-private storage, probing metadata + a poster frame. */
    suspend fun importVideo(uri: Uri, name: String): Attachment? = withContext(Dispatchers.IO) {
        runCatching {
            val ext = MediaTypes.safeExtension(name).ifBlank { "mp4" }
            val mime = MediaTypes.fromName(name).takeIf { MediaTypes.isVideo(it) } ?: "video/mp4"
            val uuid = UUID.randomUUID().toString()
            val out = File(dir, "$uuid.$ext")
            var copied = 0L
            context.contentResolver.openInputStream(uri)?.use { input ->
                out.outputStream().use { os ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        copied += n
                        if (copied > MAX_VIDEO_BYTES) {
                            os.close()
                            out.delete()
                            throw IllegalStateException("video too large")
                        }
                        os.write(buf, 0, n)
                    }
                }
            } ?: return@runCatching null
            if (out.length() <= 0L) {
                out.delete()
                return@runCatching null
            }

            var durationMs = 0L
            var width = 0
            var height = 0
            var thumbPath: String? = null
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(out.absolutePath)
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    ?.toIntOrNull()?.coerceAtLeast(0) ?: 0
                height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    ?.toIntOrNull()?.coerceAtLeast(0) ?: 0
                val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                    ?.toIntOrNull() ?: 0
                if (rotation == 90 || rotation == 270) {
                    val swap = width
                    width = height
                    height = swap
                }
                val frame = runCatching { retriever.getFrameAtTime(0L) }.getOrNull()
                if (frame != null) {
                    val scaled = scaleDown(frame, MAX_VIDEO_THUMB_EDGE)
                    if (scaled != frame) frame.recycle()
                    val thumbFile = File(dir, "$uuid.thumb.jpg")
                    runCatching {
                        thumbFile.outputStream().use { os ->
                            scaled.compress(Bitmap.CompressFormat.JPEG, 82, os)
                        }
                        if (thumbFile.length() > 0L) thumbPath = thumbFile.absolutePath
                    }
                    scaled.recycle()
                }
            } catch (_: Throwable) {
                // A missing/unsupported codec should not lose an otherwise valid video.
            } finally {
                runCatching { retriever.release() }
            }

            Attachment(
                id = uuid,
                kind = "video",
                name = name.ifBlank { "video_$uuid.$ext" },
                mimeType = mime,
                path = out.absolutePath,
                sizeBytes = out.length(),
                durationMs = durationMs,
                width = width,
                height = height,
                thumbnailPath = thumbPath
            )
        }.getOrNull()
    }

    /** Streams a picked audio file into app-private storage, reading its duration if possible. */
    suspend fun importAudio(uri: Uri, name: String, mime: String): Attachment? = withContext(Dispatchers.IO) {
        runCatching {
            val ext = MediaTypes.safeExtension(name).ifBlank {
                when {
                    mime.contains("mpeg", ignoreCase = true) -> "mp3"
                    mime.contains("mp4", ignoreCase = true) || mime.contains("m4a", ignoreCase = true) -> "m4a"
                    mime.contains("ogg", ignoreCase = true) -> "ogg"
                    mime.contains("wav", ignoreCase = true) -> "wav"
                    mime.contains("flac", ignoreCase = true) -> "flac"
                    mime.contains("aac", ignoreCase = true) -> "aac"
                    else -> "bin"
                }
            }
            val uuid = UUID.randomUUID().toString()
            val out = File(dir, "$uuid.$ext")
            var copied = 0L
            context.contentResolver.openInputStream(uri)?.use { input ->
                out.outputStream().use { os ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        copied += n
                        if (copied > MAX_AUDIO_BYTES) {
                            os.close()
                            out.delete()
                            throw IllegalStateException("audio too large")
                        }
                        os.write(buf, 0, n)
                    }
                }
            } ?: return@runCatching null
            if (out.length() <= 0L) {
                out.delete()
                return@runCatching null
            }

            var durationMs = 0L
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(out.absolutePath)
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            } catch (_: Throwable) {
                // Duration is optional for audio chips.
            } finally {
                runCatching { retriever.release() }
            }

            Attachment(
                id = uuid,
                kind = "audio",
                name = name.ifBlank { "audio_$uuid.$ext" },
                mimeType = mime.ifBlank { MediaTypes.fromName(name) },
                path = out.absolutePath,
                sizeBytes = out.length(),
                durationMs = durationMs
            )
        }.getOrNull()
    }

    fun delete(attachment: Attachment) {
        runCatching { File(attachment.path).delete() }
        attachment.thumbnailPath?.let { runCatching { File(it).delete() } }
    }

    private fun sampleSize(w: Int, h: Int, targetEdge: Int): Int {
        var sample = 1
        var longest = maxOf(w, h)
        while (longest / 2 >= targetEdge) {
            sample *= 2
            longest /= 2
        }
        return sample
    }

    private fun scaleDown(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= maxEdge) return bitmap
        val ratio = maxEdge.toFloat() / longest
        val w = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val h = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, w, h, true)
    }

    /** JPEG has no alpha; composite onto white so transparent PNGs do not turn black. */
    private fun flattenOnWhite(src: Bitmap): Bitmap {
        if (src.hasAlpha()) {
            val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(out)
            canvas.drawColor(android.graphics.Color.WHITE)
            canvas.drawBitmap(src, 0f, 0f, null)
            return out
        }
        return src
    }
}
