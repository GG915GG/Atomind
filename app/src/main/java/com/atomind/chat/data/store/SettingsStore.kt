package com.atomind.chat.data.store

import android.content.Context
import com.atomind.chat.data.model.AppSettings
import com.atomind.chat.data.net.Net
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Whole-settings JSON blob; small enough that atomic rewrite per change is fine.
 *
 * API keys are encrypted with a Keystore-owned AES key before they reach the disk, and decrypted
 * again in memory, so the rest of the app keeps seeing plaintext. A settings file written by an
 * older build contains plaintext keys; [init] rewrites it once so those get encrypted too.
 */
class SettingsStore(context: Context) {

    private val file = File(context.filesDir, "settings.json")
    private var cached: AppSettings = read()

    init {
        if (file.exists() && hasPlaintextKey(file.readText())) {
            write(cached)
        }
    }

    private fun hasPlaintextKey(raw: String): Boolean =
        Regex("\"(?:apiKey|asrApiKey|searchApiKey)\"\\s*:\\s*\"(?!v1:)[^\"]+\"").containsMatchIn(raw)

    private fun read(): AppSettings {
        if (!file.exists()) return AppSettings()
        val decoded = try {
            Net.json.decodeFromString(AppSettings.serializer(), file.readText())
        } catch (_: Exception) {
            return AppSettings()
        }
        val voices = decoded.qwenTtsVoices.ifEmpty {
            listOf(
                com.atomind.chat.data.model.TtsVoicePreset(
                    id = "builtin-longanhuan",
                    name = com.atomind.chat.data.model.QWEN_DEFAULT_VOICE_NAME,
                    model = "qwen-audio-3.1-tts-flash",
                    voiceId = com.atomind.chat.data.model.QWEN_DEFAULT_VOICE_ID
                )
            )
        }
        val voice = decoded.qwenTtsVoice.ifBlank { com.atomind.chat.data.model.QWEN_DEFAULT_VOICE_ID }
        return decoded.copy(
            providers = decoded.providers.map { it.copy(apiKey = KeyCipher.decrypt(it.apiKey)) },
            qwenTtsApiKey = KeyCipher.decrypt(decoded.qwenTtsApiKey),
            asrApiKey = KeyCipher.decrypt(decoded.asrApiKey),
            searchApiKey = KeyCipher.decrypt(decoded.searchApiKey),
            qwenTtsVoices = voices,
            qwenTtsVoice = voice,
            // The avatar is a display-only local copy; drop a stale path if the file is gone.
            userAvatarPath = decoded.userAvatarPath.takeIf { it.isNotBlank() && File(it).exists() } ?: ""
        )
    }

    fun get(): AppSettings = cached

    fun update(transform: (AppSettings) -> AppSettings): AppSettings {
        val next = transform(cached)
        cached = next
        write(next)
        return next
    }

    fun set(next: AppSettings) {
        cached = next
        write(next)
    }

    private fun write(settings: AppSettings) {
        runCatching {
            val onDisk = settings.copy(
                providers = settings.providers.map { it.copy(apiKey = KeyCipher.encrypt(it.apiKey)) },
                qwenTtsApiKey = KeyCipher.encrypt(settings.qwenTtsApiKey),
                asrApiKey = KeyCipher.encrypt(settings.asrApiKey),
                searchApiKey = KeyCipher.encrypt(settings.searchApiKey)
            )
            val tmp = File(file.parentFile, "settings.json.tmp")
            tmp.writeText(Net.json.encodeToString(AppSettings.serializer(), onDisk))
            if (file.exists()) file.delete()
            tmp.renameTo(file)
        }
    }

    suspend fun reload() = withContext(Dispatchers.IO) {
        cached = read()
    }
}
