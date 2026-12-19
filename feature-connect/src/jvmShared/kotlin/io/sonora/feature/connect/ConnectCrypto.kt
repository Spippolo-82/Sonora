package io.sonora.feature.connect

import io.sonora.core.spi.ConnectException
import io.sonora.core.spi.ConnectException.Reason
import io.sonora.feature.connect.ConnectWire.COMMIT_LABEL
import io.sonora.feature.connect.ConnectWire.EMOJI
import io.sonora.feature.connect.ConnectWire.FRAME_MAX
import io.sonora.feature.connect.ConnectWire.IV_BYTES
import io.sonora.feature.connect.ConnectWire.KDF_LABEL
import io.sonora.feature.connect.ConnectWire.QR_LABEL
import io.sonora.feature.connect.ConnectWire.SAS_LABEL
import io.sonora.feature.connect.ConnectWire.SAS_LENGTH
import io.sonora.feature.connect.ConnectWire.TAG_BITS
import io.sonora.feature.connect.ConnectWire.b64
import io.sonora.feature.connect.ConnectWire.hex
import io.sonora.feature.connect.ConnectWire.unb64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import projectcommon.json.stringOrNull
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.Deflater
import java.util.zip.Inflater
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** The sealing, codes and framing of Connect: AES-GCM under a pair's key, HMAC-derived names, length-prefixed frames. */
internal object ConnectCrypto {
    val random = SecureRandom()

    fun newRid(): String = hex(ByteArray(8).also(random::nextBytes))

    /** The emoji both screens show: six picks of 64 from the key, about 36 bits. */
    fun code(key: ByteArray): String {
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal(SAS_LABEL.toByteArray())
        return (0 until SAS_LENGTH).joinToString(" ") { EMOJI[(mac[it].toInt() and 0xff) % EMOJI.size] }
    }

    /** What the asking device sends before any key: it fixes [publicKey] without showing it. */
    fun commitment(nonce: ByteArray, publicKey: ByteArray, deviceId: String): ByteArray = MessageDigest.getInstance("SHA-256").run {
        update(COMMIT_LABEL.toByteArray())
        update(nonce)
        update(publicKey)
        update(deviceId.toByteArray())
        digest()
    }

    /** The pair's key, from the ECDH [secret] and everything both sides said to reach it. */
    fun pairKey(secret: ByteArray, askingId: String, answeringId: String, askingKey: ByteArray, answeringKey: ByteArray, nonce: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").run {
            update(KDF_LABEL.toByteArray())
            update(secret)
            update(askingId.toByteArray())
            update(answeringId.toByteArray())
            update(askingKey)
            update(answeringKey)
            update(nonce)
            digest()
        }

    fun qrProof(token: ByteArray, key: ByteArray, deviceId: String): ByteArray =
        Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(token, "HmacSHA256")) }.doFinal(key + QR_LABEL.toByteArray() + deviceId.toByteArray())

    fun inboxTopic(key: ByteArray, deviceId: String): String {
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal("relay-inbox|$deviceId".toByteArray())
        return "sonora-" + hex(mac).take(32)
    }

    fun sealCompressed(key: ByteArray, plain: String, aad: String): String {
        val deflater = Deflater(Deflater.BEST_COMPRESSION)
        val compressed = try {
            deflater.setInput(plain.toByteArray(Charsets.UTF_8))
            deflater.finish()
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (!deflater.finished()) out.write(buffer, 0, deflater.deflate(buffer))
            out.toByteArray()
        } finally {
            deflater.end()
        }
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
            updateAAD(aad.toByteArray())
        }
        return b64(iv + cipher.doFinal(compressed))
    }

    fun openCompressed(key: ByteArray, sealed: String, aad: String): String {
        val bytes = unb64(sealed)
        if (bytes.size <= IV_BYTES) throw ConnectException(Reason.Failed, "relay message too short")
        val compressed = try {
            Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
                updateAAD(aad.toByteArray())
            }.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES)
        } catch (e: java.security.GeneralSecurityException) {
            throw ConnectException(Reason.Failed, "relay message does not open", e)
        }
        val inflater = Inflater()
        try {
            inflater.setInput(compressed)
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (!inflater.finished()) {
                val n = inflater.inflate(buffer)
                if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) throw ConnectException(Reason.Failed, "truncated relay message")
                out.write(buffer, 0, n)
                if (out.size() > FRAME_MAX) throw ConnectException(Reason.Failed, "relay message too large")
            }
            return String(out.toByteArray(), Charsets.UTF_8)
        } finally {
            inflater.end()
        }
    }

    fun seal(key: ByteArray, plain: String, aad: String): JsonObject {
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
            updateAAD(aad.toByteArray())
        }
        return buildJsonObject {
            put("t", "msg")
            put("iv", b64(iv))
            put("data", b64(cipher.doFinal(plain.toByteArray(Charsets.UTF_8))))
        }
    }

    fun open(key: ByteArray, frame: JsonObject, aad: String): String = try {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, unb64(frame.stringOrNull("iv"))))
            updateAAD(aad.toByteArray())
        }
        String(cipher.doFinal(unb64(frame.stringOrNull("data"))), Charsets.UTF_8)
    } catch (e: java.security.GeneralSecurityException) {
        throw ConnectException(Reason.Failed, "frame does not open", e)
    }

    fun writeFrame(socket: Socket, frame: JsonObject) {
        val bytes = frame.toString().toByteArray(Charsets.UTF_8)
        DataOutputStream(socket.getOutputStream()).apply {
            writeInt(bytes.size)
            write(bytes)
            flush()
        }
    }

    fun readFrame(socket: Socket): JsonObject {
        val input = DataInputStream(socket.getInputStream())
        val size = input.readInt()
        if (size !in 1..FRAME_MAX) throw IOException("frame of $size bytes")
        // Grown as the bytes arrive: a length that was only announced reserves nothing.
        val bytes = if (size <= FRAME_STEP) {
            ByteArray(size).also(input::readFully)
        } else {
            val out = java.io.ByteArrayOutputStream(FRAME_STEP)
            val step = ByteArray(FRAME_STEP)
            var left = size
            while (left > 0) {
                val n = minOf(left, step.size)
                input.readFully(step, 0, n)
                out.write(step, 0, n)
                left -= n
            }
            out.toByteArray()
        }
        return try {
            Json.parseToJsonElement(String(bytes, Charsets.UTF_8)) as? JsonObject
        } catch (e: IllegalArgumentException) {
            null
        } ?: throw IOException("frame is not a JSON object")
    }

    private const val FRAME_STEP = 64 * 1024
}
