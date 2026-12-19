package io.ymusic.settings

/** Encrypts single secrets (a password, a token, a pairing key) with a key that never leaves this device. */
interface SecretSealer {
    /** Whether [stored] came out of [seal]. */
    fun sealed(stored: String): Boolean

    fun seal(plain: String): String

    /** Null when this device's key does not open [sealed]: a backup restored elsewhere, or a lost key. */
    fun open(sealed: String): String?
}
