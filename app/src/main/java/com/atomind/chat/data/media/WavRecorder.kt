package com.atomind.chat.data.media

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.File
import java.io.RandomAccessFile
import kotlin.math.abs

/**
 * Records a 16 kHz mono 16-bit PCM WAV, which is exactly what DeepSeek ASR accepts. The recorder
 * keeps its own buffer file and patches the RIFF header when stopped, so callers only deal with a
 * finished File.
 */
class WavRecorder(private val output: File) {

    private val sampleRate = 16_000
    private val channelMask = AudioFormat.CHANNEL_IN_MONO
    private val encoding = AudioFormat.ENCODING_PCM_16BIT
    private val minBuffer = AudioRecord.getMinBufferSize(sampleRate, channelMask, encoding)
        .coerceAtLeast(sampleRate / 4)

    private var record: AudioRecord? = null
    private var thread: Thread? = null
    @Volatile private var running = false
    @Volatile var amplitude: Float = 0f
        private set

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (running) return true
        val rec = runCatching {
            AudioRecord(MediaRecorder.AudioSource.MIC, sampleRate, channelMask, encoding, minBuffer * 2)
        }.getOrNull() ?: return false
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            return false
        }
        output.parentFile?.mkdirs()
        record = rec
        running = true
        rec.startRecording()
        thread = Thread({
            RandomAccessFile(output, "rw").use { raf ->
                raf.setLength(0)
                raf.write(ByteArray(44)) // header placeholder
                val buffer = ByteArray(minBuffer)
                while (running) {
                    val read = rec.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        var sumSq = 0.0
                        var peak = 0
                        var i = 0
                        while (i + 1 < read) {
                            val sample = ((buffer[i + 1].toInt() shl 8) or (buffer[i].toInt() and 0xFF)).toShort()
                            val s = abs(sample.toInt())
                            if (s > peak) peak = s
                            val norm = s / 32768.0
                            sumSq += norm * norm
                            i += 2
                        }
                        val count = (read / 2).coerceAtLeast(1)
                        val rms = kotlin.math.sqrt(sumSq / count).toFloat()
                        val peakNorm = peak / 32768f
                        // Blend RMS + peak and apply a speech-tuned dB curve so quiet-to-loud speech
                        // swings smoothly from ~0.05 to 1.0 instead of hugging the floor at 0.02.
                        val energy = rms * 0.65f + peakNorm * 0.35f
                        val mapped = if (energy < 0.006f) {
                            0f
                        } else {
                            val db = 20.0 * kotlin.math.log10(energy.toDouble().coerceAtLeast(1e-5))
                            // -44 dB -> 0.0, -8 dB -> 1.0
                            ((db + 44.0) / 36.0).toFloat().coerceIn(0f, 1f)
                        }
                        amplitude = if (mapped >= amplitude) {
                            amplitude * 0.25f + mapped * 0.75f
                        } else {
                            amplitude * 0.62f + mapped * 0.38f
                        }
                        raf.write(buffer, 0, read)
                    }
                }
            }
        }, "atomind-wav").also { it.start() }
        return true
    }

    /** Stops recording, finalises the WAV header and returns the file (null when nothing was captured). */
    fun stop(): File? {
        if (!running && record == null) return null
        running = false
        runCatching { thread?.join(600) }
        thread = null
        runCatching { record?.stop() }
        runCatching { record?.release() }
        record = null
        amplitude = 0f
        if (!output.exists() || output.length() <= 44) return null
        runCatching { patchHeader(output, sampleRate, 1, 16) }
        return output
    }

    fun cancel() {
        running = false
        runCatching { thread?.join(300) }
        thread = null
        runCatching { record?.stop() }
        runCatching { record?.release() }
        record = null
        runCatching { output.delete() }
    }

    private fun patchHeader(file: File, sampleRate: Int, channels: Int, bits: Int) {
        val dataSize = (file.length() - 44).toInt()
        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0)
            val byteRate = sampleRate * channels * bits / 8
            val header = ByteArray(44)
            fun putAscii(offset: Int, text: String) {
                text.toByteArray(Charsets.US_ASCII).copyInto(header, offset)
            }
            fun putIntLE(offset: Int, value: Int) {
                header[offset] = (value and 0xFF).toByte()
                header[offset + 1] = ((value shr 8) and 0xFF).toByte()
                header[offset + 2] = ((value shr 16) and 0xFF).toByte()
                header[offset + 3] = ((value shr 24) and 0xFF).toByte()
            }
            fun putShortLE(offset: Int, value: Int) {
                header[offset] = (value and 0xFF).toByte()
                header[offset + 1] = ((value shr 8) and 0xFF).toByte()
            }
            putAscii(0, "RIFF")
            putIntLE(4, 36 + dataSize)
            putAscii(8, "WAVE")
            putAscii(12, "fmt ")
            putIntLE(16, 16)
            putShortLE(20, 1)
            putShortLE(22, channels)
            putIntLE(24, sampleRate)
            putIntLE(28, byteRate)
            putShortLE(32, channels * bits / 8)
            putShortLE(34, bits)
            putAscii(36, "data")
            putIntLE(40, dataSize)
            raf.write(header)
        }
    }
}
