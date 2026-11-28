package com.cosmos.unreddit.data.local.account

interface SecretCipher {
    fun encrypt(plaintext: ByteArray): ByteArray

    /** @throws java.security.GeneralSecurityException when the data or key is invalid. */
    fun decrypt(ciphertext: ByteArray): ByteArray
}
