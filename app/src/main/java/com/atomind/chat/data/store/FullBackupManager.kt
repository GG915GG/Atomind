package com.atomind.chat.data.store

import android.content.Context
import android.net.Uri
import com.atomind.chat.data.model.AppSettings
import com.atomind.chat.data.model.Conversation
import com.atomind.chat.data.net.Net
import kotlinx.serialization.Serializable
import java.io.BufferedOutputStream
import java.io.InputStream

/**
 * Full cross-package backup payload (debug -> release migration).
 * API keys are exported in plaintext inside the backup JSON because Android Keystore keys are
 * bound to each app's signing certificate / UID and cannot be decrypted by a different package.
 * On import, [SettingsStore.set] re-encrypts them with the target app's Keystore key.
 */
@Serializable
data class FullBackupPayload(
    val format: String = FORMAT,
    val version: Int = VERSION,
    val exportedAt: Long = System.currentTimeMillis(),
    val settings: AppSettings,
    val conversations: List<Conversation> = emptyList(),
    val memories: List<MemoryEntry> = emptyList()
) {
    companion object {
        const val FORMAT = "atomind-full-backup"
        const val VERSION = 1
    }
}

data class FullBackupStats(
    val providerCount: Int,
    val conversationCount: Int,
    val memoryCount: Int,
    val presetCount: Int
)

object FullBackupManager {
    fun exportToUri(
        context: Context,
        uri: Uri,
        settings: AppSettings,
        conversations: List<Conversation>,
        memories: List<MemoryEntry>
    ): Result<FullBackupStats> = runCatching {
        val payload = FullBackupPayload(
            settings = settings,
            conversations = conversations,
            memories = memories
        )
        val encoded = Net.json.encodeToString(FullBackupPayload.serializer(), payload)
        context.contentResolver.openOutputStream(uri)?.use { raw ->
            BufferedOutputStream(raw).use { out ->
                out.write(encoded.toByteArray(Charsets.UTF_8))
                out.flush()
            }
        } ?: error("Cannot open output stream for backup")
        FullBackupStats(
            providerCount = settings.providers.size,
            conversationCount = conversations.size,
            memoryCount = memories.size,
            presetCount = settings.systemPromptPresets.size
        )
    }

    fun readFromUri(context: Context, uri: Uri): Result<FullBackupPayload> = runCatching {
        val text = context.contentResolver.openInputStream(uri)?.use { input: InputStream ->
            input.bufferedReader(Charsets.UTF_8).readText()
        } ?: error("Cannot open input stream for backup")
        val payload = Net.json.decodeFromString(FullBackupPayload.serializer(), text)
        require(payload.format == FullBackupPayload.FORMAT) {
            "Invalid backup format: ${payload.format}"
        }
        payload
    }
}
