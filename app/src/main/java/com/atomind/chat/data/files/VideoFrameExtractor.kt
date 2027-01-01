package com.atomind.chat.data.files

import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Reusable video frame sampler backed by [MediaMetadataRetriever].
 * Shared by OpenAI-compatible video attachments and the sandbox `read_video` tool so both
 * paths see exactly the same evenly-spaced, non-black-frame keyframes.
 */
object VideoFrameExtractor {
    data class Probe(val durationMs: Long = 0L, val width: Int = 0, val height: Int = 0)

    data class Frame(
        val bytes: ByteArray,
        val width: Int,
        val height: Int,
        val timeMs: Long
    )

    data class Extraction(
        val probe: Probe,
        val frames: List<Frame>,
        val error: String? = null
    )

    /** Evenly spaced sample positions between 10% and 90% so the 0ms black frame is skipped. */
    fun sampleFractions(count: Int): List<Float> {
        if (count <= 0) return emptyList()
        if (count == 1) return listOf(0.5f)
        return List(count) { i -> 0.10f + 0.80f * i / (count - 1) }
    }

    /**
     * Extracts up to [maxFrames] (clamped 1..8) JPEG frames from [file], scaled so the longest
     * edge is at most [maxEdge]. Never throws; returns [Extraction.error] when nothing decoded.
     */
    fun extract(
        file: File,
        maxFrames: Int = 6,
        maxEdge: Int = 1024,
        quality: Int = 82
    ): Extraction {
        val count = maxFrames.coerceIn(1, 8)
        val retriever = MediaMetadataRetriever()
        var durationMs = 0L
        var width = 0
        var height = 0
        var error: String? = null
        val frames = mutableListOf<Frame>()
        try {
            retriever.setDataSource(file.absolutePath)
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

            val sampleTimesMs = if (durationMs > 0L) {
                sampleFractions(count).map { (durationMs * it).toLong().coerceAtLeast(0L) }
            } else {
                listOf(0L)
            }
            for (timeMs in sampleTimesMs) {
                val frame = frameAt(retriever, timeMs * 1000L, rotation) ?: continue
                val scaled = scaleDown(frame, maxEdge)
                if (scaled != frame) frame.recycle()
                val out = ByteArrayOutputStream()
                val ok = runCatching {
                    scaled.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(1, 100), out)
                }.getOrDefault(false)
                val fw = scaled.width
                val fh = scaled.height
                scaled.recycle()
                if (ok && out.size() > 0) {
                    frames += Frame(out.toByteArray(), fw, fh, timeMs)
                }
            }
            if (frames.isEmpty()) {
                // Some streams report duration 0 or fail exact seeks; fall back to a representative frame.
                val fallback = runCatching { retriever.getFrameAtTime() }.getOrNull()
                    ?: runCatching { retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) }.getOrNull()
                if (fallback != null) {
                    val scaled = scaleDown(fallback, maxEdge)
                    if (scaled != fallback) fallback.recycle()
                    val out = ByteArrayOutputStream()
                    val ok = runCatching {
                        scaled.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(1, 100), out)
                    }.getOrDefault(false)
                    val fw = scaled.width
                    val fh = scaled.height
                    scaled.recycle()
                    if (ok && out.size() > 0) {
                        frames += Frame(out.toByteArray(), fw, fh, 0L)
                    }
                }
            }
        } catch (e: Throwable) {
            error = e.message ?: e.javaClass.simpleName
        } finally {
            runCatching { retriever.release() }
        }
        return Extraction(
            probe = Probe(durationMs = durationMs, width = width, height = height),
            frames = frames,
            error = error ?: if (frames.isEmpty()) "no frames could be decoded" else null
        )
    }

    private fun frameAt(retriever: MediaMetadataRetriever, timeUs: Long, rotation: Int): Bitmap? {
        var bmp = runCatching {
            retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
        }.getOrNull() ?: runCatching {
            retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        }.getOrNull() ?: return null
        if (rotation == 90 || rotation == 180 || rotation == 270) {
            val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
            val rotated = runCatching {
                Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
            }.getOrNull()
            if (rotated != null && rotated != bmp) {
                bmp.recycle()
                bmp = rotated
            }
        }
        return bmp
    }

    private fun scaleDown(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= maxEdge || longest <= 0) return bitmap
        val ratio = maxEdge.toFloat() / longest
        val w = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val h = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, w, h, true)
    }
}
