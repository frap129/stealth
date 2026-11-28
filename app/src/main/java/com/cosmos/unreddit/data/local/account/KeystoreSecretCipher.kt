package com.cosmos.unreddit.data.local.account

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.GeneralSecurityException
import java.security.InvalidKeyException
import java.security.KeyStore
import java.security.ProviderException
import java.security.UnrecoverableKeyException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject

class KeystoreSecretCipher @Inject constructor() : SecretCipher {
    override fun encrypt(plaintext: ByteArray): ByteArray =
        try {
            encryptWithKey(plaintext)
        } catch (exception: InvalidKeyException) {
            deleteKey()
            encryptWithKey(plaintext)
        } catch (exception: UnrecoverableKeyException) {
            deleteKey()
            encryptWithKey(plaintext)
        }

    override fun decrypt(ciphertext: ByteArray): ByteArray {
        if (ciphertext.size <= IV_SIZE_BYTES) throw GeneralSecurityException("Ciphertext too short")
        return try {
            decryptWithKey(ciphertext)
        } catch (exception: InvalidKeyException) {
            deleteKey()
            throw exception
        } catch (exception: UnrecoverableKeyException) {
            deleteKey()
            throw exception
        } catch (exception: ProviderException) {
            throw GeneralSecurityException("Keystore operation failed", exception)
        }
    }

    private fun encryptWithKey(plaintext: ByteArray): ByteArray {
        val cipher: Cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        return cipher.iv + cipher.doFinal(plaintext)
    }

    private fun decryptWithKey(ciphertext: ByteArray): ByteArray {
        val cipher: Cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(TAG_SIZE_BITS, ciphertext, 0, IV_SIZE_BYTES))
        return cipher.doFinal(ciphertext, IV_SIZE_BYTES, ciphertext.size - IV_SIZE_BYTES)
    }

    @Synchronized
    private fun getOrCreateKey(): SecretKey {
        val existingKey: SecretKey? = loadKeyStore().getKey(KEY_ALIAS, null) as? SecretKey
        if (existingKey != null) return existingKey
        val generator: KeyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val specification: KeyGenParameterSpec =
            KeyGenParameterSpec
                .Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_SIZE_BITS)
                .build()
        generator.init(specification)
        return generator.generateKey()
    }

    @Synchronized
    private fun deleteKey() {
        loadKeyStore().deleteEntry(KEY_ALIAS)
    }

    private fun loadKeyStore(): KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    private companion object {
        private const val ANDROID_KEYSTORE: String = "AndroidKeyStore"
        private const val KEY_ALIAS: String = "reddit_session_key"
        private const val TRANSFORMATION: String = "AES/GCM/NoPadding"
        private const val KEY_SIZE_BITS: Int = 256
        private const val IV_SIZE_BYTES: Int = 12
        private const val TAG_SIZE_BITS: Int = 128
    }
}
