package io.ymusic.android

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import io.ymusic.settings.SecretSealer
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Seals secrets with an AES-256-GCM key that lives in the Android Keystore and cannot be exported: a copy of the
 * app's files, or a backup restored on another device, holds nothing that opens them.
 */
internal class KeystoreSealer(private val onFailure: (String, Throwable) -> Unit) : SecretSealer {
    // A key store round trip per read would stall the readers; the secrets are in memory once used anyway.
    private val opened = ConcurrentHashMap<String, String>()

    override fun sealed(stored: String): Boolean = stored.startsWith(PREFIX)

    override fun seal(plain: String): String {
        if (plain.isEmpty()) return plain
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
            val sealed = PREFIX + Base64.encodeToString(cipher.iv + cipher.doFinal(plain.encodeToByteArray()), Base64.NO_WRAP)
            opened[sealed] = plain
            sealed
        } catch (e: Exception) {
            if (!e.isKeystoreFailure()) throw e
            // Losing the account is worse than keeping it as it always was kept: the caller hears of it.
            onFailure("sealing a secret failed, kept as plain text", e)
            plain
        }
    }

    override fun open(sealed: String): String? {
        opened[sealed]?.let { return it }
        return try {
            val bytes = Base64.decode(sealed.removePrefix(PREFIX), Base64.NO_WRAP)
            if (bytes.size <= IV_BYTES) return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
            cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES).decodeToString().also { opened[sealed] = it }
        } catch (e: Exception) {
            if (!e.isKeystoreFailure() && e !is IllegalArgumentException) throw e
            onFailure("a sealed secret does not open on this device", e)
            null
        }
    }

    private fun Exception.isKeystoreFailure(): Boolean = this is GeneralSecurityException || this is ProviderException || this is IOException

    @Synchronized
    private fun key(): SecretKey {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply { init(spec) }.generateKey()
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "sonora.secrets.1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val PREFIX = "sealed:1:"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
