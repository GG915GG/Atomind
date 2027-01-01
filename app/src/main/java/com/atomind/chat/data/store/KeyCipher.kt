package com.atomind.chat.data.store

import android.security.keystore.KeyGenParameterSpec
import android.util.Log
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts API keys at rest with an AES-256-GCM key that lives in the Android Keystore and can
 * never be exported from the device. Values are stored as `v1:` + base64(iv || ciphertext); a
 * value without that prefix is legacy plaintext and is passed through unchanged so an existing
 * install keeps working until the first rewrite migrates it.
 */
object KeyCipher {

    private const val PREFIX = "v1:"
    private const val ALIAS = "atomind_api_key_v1"
    private const val TRANSFORM = "AES/GCM/NoPadding"
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    private val key: SecretKey? by lazy {
        runCatching {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            (store.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey ?: generate()
        }.getOrNull()
    }

    private fun generate(): SecretKey =
        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(
                    ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
        }.generateKey()

    fun isEncrypted(value: String): Boolean = value.startsWith(PREFIX)

    /** Returns a `v1:` value, or the input unchanged when the Keystore is unavailable. */
    fun encrypt(plain: String): String {
        if (plain.isBlank() || isEncrypted(plain)) return plain
        val secret = key ?: return plain
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORM).apply { init(Cipher.ENCRYPT_MODE, secret) }
            val payload = cipher.iv + cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            PREFIX + Base64.encodeToString(payload, Base64.NO_WRAP)
        }.getOrDefault(plain)
    }

    /** Returns the plaintext, or "" when the value cannot be decrypted (e.g. restored backup). */
    fun decrypt(stored: String): String {
        if (!isEncrypted(stored)) return stored
        val secret = key ?: return stored
        return runCatching {
            val payload = Base64.decode(stored.removePrefix(PREFIX), Base64.NO_WRAP)
            if (payload.size <= IV_BYTES) return@runCatching ""
            val cipher = Cipher.getInstance(TRANSFORM).apply {
                init(
                    Cipher.DECRYPT_MODE,
                    secret,
                    GCMParameterSpec(TAG_BITS, payload.copyOfRange(0, IV_BYTES))
                )
            }
            val plain = String(cipher.doFinal(payload.copyOfRange(IV_BYTES, payload.size)), Charsets.UTF_8)
            Log.d("AtomindKey", "decrypt ok len=${plain.length}")
            plain
        }.onFailure { Log.w("AtomindKey", "decrypt failed", it) }.getOrDefault("")
    }
}
