package com.atomind.chat.data.rp

import com.atomind.chat.data.net.Net
import kotlinx.serialization.builtins.ListSerializer
import java.io.File

/**
 * Atomic JSON persistence for character cards and world books.
 *
 * Files live under `filesDir/rp/cards.json` and `filesDir/rp/worldbooks.json` and are written
 * through a temp file + rename so a crash mid-write never corrupts the library.
 */
class RpStore(filesDir: File) {

    private val dir: File = File(filesDir, "rp")
    private val cardsFile: File = File(dir, "cards.json")
    private val booksFile: File = File(dir, "worldbooks.json")

    private val cardsSerializer = ListSerializer(CharacterCard.serializer())
    private val booksSerializer = ListSerializer(WorldBook.serializer())

    @Synchronized
    fun listCards(): List<CharacterCard> = readList(cardsFile, cardsSerializer)

    /** Inserts or replaces the card with the same id. Returns the saved card. */
    @Synchronized
    fun saveCard(card: CharacterCard): CharacterCard {
        val saved = card.copy(updatedAt = System.currentTimeMillis())
        val next = listCards().filterNot { it.id == saved.id } + saved
        writeList(cardsFile, cardsSerializer, next)
        return saved
    }

    @Synchronized
    fun deleteCard(id: String) {
        val next = listCards().filterNot { it.id == id }
        writeList(cardsFile, cardsSerializer, next)
    }

    @Synchronized
    fun listWorldBooks(): List<WorldBook> = readList(booksFile, booksSerializer)

    /** Inserts or replaces the world book with the same id. Returns the saved book. */
    @Synchronized
    fun saveWorldBook(book: WorldBook): WorldBook {
        val saved = book.copy(updatedAt = System.currentTimeMillis())
        val next = listWorldBooks().filterNot { it.id == saved.id } + saved
        writeList(booksFile, booksSerializer, next)
        return saved
    }

    @Synchronized
    fun deleteWorldBook(id: String) {
        val next = listWorldBooks().filterNot { it.id == id }
        writeList(booksFile, booksSerializer, next)
    }

    /**
     * Copies the card's embedded PNG bytes into `filesDir/rp/avatars/<cardId>.png` and returns the
     * absolute path to store on [CharacterCard.avatarPath].
     */
    @Synchronized
    fun saveAvatar(cardId: String, bytes: ByteArray): String {
        val avatarsDir = File(dir, "avatars")
        if (!avatarsDir.exists()) avatarsDir.mkdirs()
        val safeId = cardId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(avatarsDir, "$safeId.png")
        file.writeBytes(bytes)
        return file.absolutePath
    }

    /** Deletes an avatar file created by [saveAvatar]; missing files are ignored. */
    @Synchronized
    fun deleteAvatar(path: String) {
        if (path.isBlank()) return
        val file = File(path)
        if (file.exists() && file.isFile) file.delete()
    }

    private fun <T> readList(file: File, serializer: kotlinx.serialization.KSerializer<List<T>>): List<T> {
        if (!file.exists()) return emptyList()
        return try {
            val text = file.readText(Charsets.UTF_8)
            if (text.isBlank()) emptyList() else Net.json.decodeFromString(serializer, text)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun <T> writeList(file: File, serializer: kotlinx.serialization.KSerializer<List<T>>, value: List<T>) {
        if (!dir.exists()) dir.mkdirs()
        val json = Net.json.encodeToString(serializer, value)
        val tmp = File(dir, file.name + ".tmp")
        tmp.writeText(json, Charsets.UTF_8)
        if (file.exists()) file.delete()
        if (!tmp.renameTo(file)) {
            // Fallback for filesystems where rename over an existing target fails.
            file.writeText(json, Charsets.UTF_8)
            tmp.delete()
        }
    }
}
