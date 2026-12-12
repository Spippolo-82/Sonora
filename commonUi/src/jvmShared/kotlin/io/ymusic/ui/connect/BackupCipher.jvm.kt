package io.ymusic.ui.connect

import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

internal actual val backupCipher: BackupCipher? = JcaBackupCipher

private object JcaBackupCipher : BackupCipher {
    private const val ITERATIONS = 310_000
    private const val MAX_ITERATIONS = 10_000_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private val random = SecureRandom()

    override fun seal(plain: ByteArray, password: String, aad: ByteArray): SealedBackup {
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(pbkdf2(password, salt, ITERATIONS), "AES"), GCMParameterSpec(TAG_BITS, iv))
            updateAAD(aad)
        }
        return SealedBackup(ITERATIONS, salt, iv, cipher.doFinal(plain))
    }

    override fun open(sealed: SealedBackup, password: String, aad: ByteArray): ByteArray {
        if (sealed.iterations !in 1..MAX_ITERATIONS) throw InvalidBackupException("iterations ${sealed.iterations} out of range")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, SecretKeySpec(pbkdf2(password, sealed.salt, sealed.iterations), "AES"), GCMParameterSpec(TAG_BITS, sealed.iv))
            updateAAD(aad)
        }
        return try {
            cipher.doFinal(sealed.data)
        } catch (e: AEADBadTagException) {
            throw WrongBackupPasswordException(e)
        }
    }

    /** PBKDF2-HMAC-SHA256, one 32-byte block, by hand: Android below API 26 has no PBKDF2WithHmacSHA256. */
    private fun pbkdf2(password: String, salt: ByteArray, iterations: Int): ByteArray {
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(password.encodeToByteArray(), "HmacSHA256")) }
        var u = mac.doFinal(salt + byteArrayOf(0, 0, 0, 1))
        val out = u.copyOf()
        repeat(iterations - 1) {
            u = mac.doFinal(u)
            for (i in out.indices) out[i] = (out[i].toInt() xor u[i].toInt()).toByte()
        }
        return out
    }
}
