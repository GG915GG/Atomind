package com.atomind.chat.data.files

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.media.MediaMetadataRetriever
import androidx.exifinterface.media.ExifInterface
import com.atomind.chat.data.model.Attachment
import com.atomind.chat.data.model.MediaTypes
import com.atomind.chat.data.provider.ToolSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

/** Outcome of one sandbox multimodal read tool call (`read_image` / `read_video` / `read_audio`). */
data class MediaReadResult(
    val toolText: String,
    val attachments: List<Attachment> = emptyList(),
    val error: Boolean = false
)

/**
 * Sandbox multimodal read tools: let the Agent actually see images, watch videos (via extracted
 * keyframes) and listen to audio files produced or found inside the Linux sandbox.
 *
 * All paths go through [FileSubmission.resolve], so `..` and symlinks can never escape the sandbox.
 */
object MediaReadTool {
    const val TOOL_READ_IMAGE = "read_image"
    const val TOOL_READ_VIDEO = "read_video"
    const val TOOL_READ_AUDIO = "read_audio"

    const val MAX_IMAGE_BYTES: Long = 16L * 1024 * 1024
    const val MAX_AUDIO_BYTES: Long = 18L * 1024 * 1024
    const val MAX_VIDEO_BYTES: Long = 64L * 1024 * 1024
    const val MAX_IMAGE_EDGE = 1536
    const val VIDEO_FRAME_EDGE = 1024
    const val VIDEO_FRAME_QUALITY = 82
    const val DEFAULT_VIDEO_FRAMES = 6
    const val MAX_VIDEO_FRAMES = 8

    val READ_IMAGE_SPEC: ToolSpec = ToolSpec(
        name = TOOL_READ_IMAGE,
        description = "读取 Linux 沙盒里的图片文件，让模型直接看到画面内容（PNG/JPEG/WebP/GIF 等，上限 16MB）。" +
            "当你在沙盒里下载、生成或找到图片需要查看时调用，path 填图片在沙盒内的路径（例如 /root/photo.png）。",
        parametersJson = """{"type":"object","properties":{"path":{"type":"string","description":"图片在 Linux 沙盒中的路径，例如 /root/photo.png 或 /tmp/chart.jpg"}},"required":["path"]}"""
    )

    val READ_VIDEO_SPEC: ToolSpec = ToolSpec(
        name = TOOL_READ_VIDEO,
        description = "读取 Linux 沙盒里的视频文件，自动均匀抽取关键画面帧（默认 6 帧，最多 8 帧）并返回时长与分辨率，" +
            "让模型直接看到视频内容。当用户要求查看或分析沙盒里的视频时调用，path 填视频在沙盒内的路径（例如 /root/v.mp4）。",
        parametersJson = """{"type":"object","properties":{"path":{"type":"string","description":"视频在 Linux 沙盒中的路径，例如 /root/v.mp4"},"max_frames":{"type":"integer","description":"抽取帧数，1-8，默认 6"}},"required":["path"]}"""
    )

    val READ_AUDIO_SPEC: ToolSpec = ToolSpec(
        name = TOOL_READ_AUDIO,
        description = "读取 Linux 沙盒里的音频文件，让模型直接听到声音内容（WAV/MP3/M4A/OGG/FLAC 等，上限 18MB）。" +
            "当用户要求收听或分析沙盒里的音频时调用，path 填音频在沙盒内的路径（例如 /root/voice.wav）。",
        parametersJson = """{"type":"object","properties":{"path":{"type":"string","description":"音频在 Linux 沙盒中的路径，例如 /root/voice.wav"}},"required":["path"]}"""
    )

    val ALL_SPECS: List<ToolSpec> = listOf(READ_IMAGE_SPEC, READ_VIDEO_SPEC, READ_AUDIO_SPEC)

    suspend fun readImage(context: Context, path: String, conversationId: String? = null): MediaReadResult = withContext(Dispatchers.IO) {
        try {
            val source = resolveChecked(context, path, MAX_IMAGE_BYTES, conversationId)
                ?: return@withContext MediaReadResult("无法读取图片：路径无效、越出沙盒或文件不可用（$path）", error = true)
            val mime = MediaTypes.fromName(source.name)
            if (!MediaTypes.isImage(mime)) {
                return@withContext MediaReadResult("无法读取图片：$path 不是图片文件（$mime）", error = true)
            }
            val dir = File(context.filesDir, "tool_media").apply { mkdirs() }
            val id = UUID.randomUUID().toString()
            val normalized = runCatching { normalizeImage(source, dir, id, path) }.getOrNull()
            val attachment = normalized ?: runCatching { copyImageRaw(source, dir, id, mime, path) }.getOrNull()
                ?: return@withContext MediaReadResult("无法读取图片：无法解码 $path（$mime）", error = true)
            val dim = if (attachment.width > 0 && attachment.height > 0) {
                "${attachment.width}x${attachment.height}"
            } else {
                "未知尺寸"
            }
            MediaReadResult(
                toolText = "已读取沙盒图片 $path ($dim, ${humanSize(attachment.sizeBytes)})，画面已附在下方消息中。",
                attachments = listOf(attachment)
            )
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (e: Exception) {
            MediaReadResult("读取图片失败：${e.message ?: e.javaClass.simpleName}", error = true)
        }
    }

    suspend fun readVideo(
        context: Context,
        path: String,
        maxFrames: Int = DEFAULT_VIDEO_FRAMES,
        conversationId: String? = null
    ): MediaReadResult = withContext(Dispatchers.IO) {
        try {
            val source = resolveChecked(context, path, MAX_VIDEO_BYTES, conversationId)
                ?: return@withContext MediaReadResult("无法读取视频：路径无效、越出沙盒或文件不可用（$path）", error = true)
            val mime = MediaTypes.fromName(source.name)
            if (!MediaTypes.isVideo(mime)) {
                return@withContext MediaReadResult("无法读取视频：$path 不是视频文件（$mime）", error = true)
            }
            val frameCount = maxFrames.coerceIn(1, MAX_VIDEO_FRAMES)
            val extraction = VideoFrameExtractor.extract(
                file = source,
                maxFrames = frameCount,
                maxEdge = VIDEO_FRAME_EDGE,
                quality = VIDEO_FRAME_QUALITY
            )
            val probe = extraction.probe
            if (extraction.frames.isEmpty()) {
                return@withContext MediaReadResult(
                    "无法读取视频画面：$path（${extraction.error ?: "解码失败"}）",
                    error = true
                )
            }
            val dir = File(context.filesDir, "tool_media").apply { mkdirs() }
            val id = UUID.randomUUID().toString()
            val attachments = extraction.frames.mapIndexed { index, frame ->
                val out = File(dir, "${id}_frame$index.jpg")
                out.writeBytes(frame.bytes)
                Attachment(
                    id = "$id-$index",
                    kind = "image",
                    name = "frame_${index + 1}.jpg",
                    mimeType = MediaTypes.IMAGE_JPEG,
                    path = out.absolutePath,
                    sizeBytes = out.length(),
                    width = frame.width,
                    height = frame.height
                )
            }
            val durationText = if (probe.durationMs > 0L) {
                String.format(Locale.US, "%.1fs", probe.durationMs / 1000.0)
            } else {
                "时长未知"
            }
            val dimText = if (probe.width > 0 && probe.height > 0) "${probe.width}x${probe.height}" else "分辨率未知"
            MediaReadResult(
                toolText = "已读取沙盒视频 $path ($durationText, $dimText)，已抽取 ${attachments.size} 帧附在下方。",
                attachments = attachments
            )
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (e: Exception) {
            MediaReadResult("读取视频失败：${e.message ?: e.javaClass.simpleName}", error = true)
        }
    }

    suspend fun readAudio(context: Context, path: String, conversationId: String? = null): MediaReadResult = withContext(Dispatchers.IO) {
        try {
            val source = resolveChecked(context, path, MAX_AUDIO_BYTES, conversationId)
                ?: return@withContext MediaReadResult("无法读取音频：路径无效、越出沙盒或文件不可用（$path）", error = true)
            val mime = MediaTypes.fromName(source.name)
            if (!MediaTypes.isAudio(mime)) {
                return@withContext MediaReadResult("无法读取音频：$path 不是音频文件（$mime）", error = true)
            }
            val dir = File(context.filesDir, "tool_media").apply { mkdirs() }
            val id = UUID.randomUUID().toString()
            val ext = MediaTypes.safeExtension(source.name).ifBlank { "audio" }
            val out = File(dir, "$id.$ext")
            source.inputStream().use { input ->
                FileOutputStream(out).use { output -> input.copyTo(output, 64 * 1024) }
            }
            if (out.length() <= 0L) {
                out.delete()
                return@withContext MediaReadResult("无法读取音频：$path 是空文件", error = true)
            }
            var durationMs = 0L
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(out.absolutePath)
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            } catch (_: Throwable) {
                // Duration is optional.
            } finally {
                runCatching { retriever.release() }
            }
            val attachment = Attachment(
                id = id,
                kind = "audio",
                name = source.name,
                mimeType = mime,
                path = out.absolutePath,
                sizeBytes = out.length(),
                durationMs = durationMs
            )
            val durationText = if (durationMs > 0L) {
                String.format(Locale.US, "%.1fs", durationMs / 1000.0)
            } else {
                "时长未知"
            }
            MediaReadResult(
                toolText = "已读取沙盒音频 $path ($durationText, ${humanSize(out.length())})，音频已附在下方。",
                attachments = listOf(attachment)
            )
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (e: Exception) {
            MediaReadResult("读取音频失败：${e.message ?: e.javaClass.simpleName}", error = true)
        }
    }

    private fun resolveChecked(context: Context, path: String, maxBytes: Long, conversationId: String? = null): File? {
        val source = FileSubmission.resolve(context, path, conversationId) ?: return null
        if (!source.exists() || !source.isFile || !source.canRead()) return null
        val size = source.length()
        if (size <= 0L || size > maxBytes) return null
        return source
    }

    private fun normalizeImage(source: File, dir: File, id: String, guestPath: String): Attachment? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(source.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val sample = sampleSize(bounds.outWidth, bounds.outHeight, MAX_IMAGE_EDGE * 2)
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        var bitmap = BitmapFactory.decodeFile(source.absolutePath, opts) ?: return null
        val rotation = runCatching {
            ExifInterface(source.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val degrees = when (rotation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees != 0f) {
            val matrix = Matrix().apply { postRotate(degrees) }
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated != bitmap) bitmap.recycle()
            bitmap = rotated
        }
        val scaled = scaleDown(bitmap, MAX_IMAGE_EDGE)
        if (scaled != bitmap) bitmap.recycle()
        val w = scaled.width
        val h = scaled.height
        val out = File(dir, "$id.jpg")
        out.outputStream().use { os ->
            val canvasBitmap = flattenOnWhite(scaled)
            canvasBitmap.compress(Bitmap.CompressFormat.JPEG, 88, os)
            if (canvasBitmap != scaled) canvasBitmap.recycle()
        }
        scaled.recycle()
        if (out.length() <= 0L) {
            out.delete()
            return null
        }
        return Attachment(
            id = id,
            kind = "image",
            name = source.name,
            mimeType = MediaTypes.IMAGE_JPEG,
            path = out.absolutePath,
            sizeBytes = out.length(),
            width = w,
            height = h
        )
    }

    private fun copyImageRaw(source: File, dir: File, id: String, mime: String, guestPath: String): Attachment? {
        val supported = setOf(
            MediaTypes.IMAGE_JPEG, MediaTypes.IMAGE_PNG, MediaTypes.IMAGE_WEBP, MediaTypes.IMAGE_GIF
        )
        if (mime !in supported) return null
        val ext = MediaTypes.safeExtension(source.name).ifBlank { "img" }
        val out = File(dir, "$id.$ext")
        source.inputStream().use { input -> FileOutputStream(out).use { output -> input.copyTo(output, 64 * 1024) } }
        if (out.length() <= 0L) {
            out.delete()
            return null
        }
        return Attachment(
            id = id,
            kind = "image",
            name = source.name,
            mimeType = mime,
            path = out.absolutePath,
            sizeBytes = out.length()
        )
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

    private fun flattenOnWhite(src: Bitmap): Bitmap {
        if (!src.hasAlpha()) return src
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(src, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG))
        return out
    }

    private fun humanSize(bytes: Long): String = when {
        bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1fMB", bytes / (1024.0 * 1024.0))
        bytes >= 1024L -> String.format(Locale.US, "%.1fKB", bytes / 1024.0)
        else -> "${bytes}B"
    }
}
