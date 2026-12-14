package io.ymusic.ui.backup

import io.ymusic.ui.accounts.SharedAccounts
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import projectcommon.json.stringOrNull
import kotlin.io.encoding.Base64

/**
 * The key derivation and authenticated encryption of a backup file. The bytes are whole in memory because the
 * platform cipher APIs take byte arrays; a backup is a few kilobytes.
 */
internal interface BackupCipher {
    /** [plain] sealed under [password]; [aad] is authenticated but not encrypted. */
    fun seal(plain: ByteArray, password: String, aad: ByteArray): SealedBackup

    /** Throws [WrongBackupPasswordException] when [password] (or the file) does not match. */
    fun open(sealed: SealedBackup, password: String, aad: ByteArray): ByteArray
}

internal class SealedBackup(val iterations: Int, val salt: ByteArray, val iv: ByteArray, val data: ByteArray)

/** The platform's [BackupCipher]; null where backups are not offered. */
internal expect val backupCipher: BackupCipher?

class WrongBackupPasswordException(cause: Throwable? = null) : Exception("the backup password does not match", cause)

class InvalidBackupException(message: String) : Exception(message)

internal class Backup(val createdAtMs: Long, val accounts: SharedAccounts)

/** A password-sealed file of [SharedAccounts]: a JSON envelope naming the format, the KDF and the sealed payload. */
internal object BackupFile {
    private const val FORMAT = "sonora-backup"
    private const val VERSION = 1
    private const val KDF = "pbkdf2-hmac-sha256"
    private const val CIPHER = "aes-256-gcm"
    const val EXTENSION = "sonorabackup"
    const val MIME_TYPE = "application/octet-stream"

    private fun aad(version: Int) = "$FORMAT/$version".encodeToByteArray()

    fun write(cipher: BackupCipher, accounts: SharedAccounts, password: String, createdAtMs: Long): String {
        val plain = buildJsonObject {
            put("createdAt", createdAtMs)
            put("accounts", accounts.toJson())
        }.toString().encodeToByteArray()
        val sealed = cipher.seal(plain, password, aad(VERSION))
        return buildJsonObject {
            put("format", FORMAT)
            put("version", VERSION)
            put("kdf", KDF)
            put("iterations", sealed.iterations)
            put("cipher", CIPHER)
            put("salt", Base64.encode(sealed.salt))
            put("iv", Base64.encode(sealed.iv))
            put("data", Base64.encode(sealed.data))
        }.toString()
    }

    fun read(cipher: BackupCipher, text: String, password: String): Backup {
        val envelope = try {
            Json.parseToJsonElement(text) as? JsonObject
        } catch (e: Exception) {
            null
        } ?: throw InvalidBackupException("not a JSON object")
        if (envelope.stringOrNull("format") != FORMAT) throw InvalidBackupException("not a Sonora backup")
        val version = envelope["version"]?.jsonPrimitive?.intOrNull ?: throw InvalidBackupException("no version")
        if (version > VERSION) throw InvalidBackupException("backup version $version is newer than $VERSION")
        if (envelope.stringOrNull("kdf") != KDF || envelope.stringOrNull("cipher") != CIPHER) {
            throw InvalidBackupException("unknown kdf or cipher")
        }
        val sealed = try {
            SealedBackup(
                iterations = envelope["iterations"]?.jsonPrimitive?.intOrNull ?: throw InvalidBackupException("no iterations"),
                salt = Base64.decode(envelope.stringOrNull("salt") ?: throw InvalidBackupException("no salt")),
                iv = Base64.decode(envelope.stringOrNull("iv") ?: throw InvalidBackupException("no iv")),
                data = Base64.decode(envelope.stringOrNull("data") ?: throw InvalidBackupException("no data")),
            )
        } catch (e: IllegalArgumentException) {
            throw InvalidBackupException("bad base64: ${e.message}")
        }
        val plain = cipher.open(sealed, password, aad(version))
        val inner = Json.parseToJsonElement(plain.decodeToString()) as? JsonObject ?: throw InvalidBackupException("no payload")
        return Backup(
            createdAtMs = inner["createdAt"]?.jsonPrimitive?.longOrNull ?: 0L,
            accounts = SharedAccounts.parse(inner["accounts"] as? JsonObject ?: throw InvalidBackupException("no accounts")),
        )
    }
}
