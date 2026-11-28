package com.cosmos.unreddit.data.local.account

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.cosmos.unreddit.data.model.RedditAccount
import com.cosmos.unreddit.data.remote.api.reddit.auth.RedditSessionCookie
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import okio.ByteString.Companion.decodeBase64
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.GeneralSecurityException
import java.security.ProviderException

private class FakeSecretCipher : SecretCipher {
    var decryptFailure: Exception? = null
    var decryptOverride: ByteArray? = null
    var beforeDecrypt: (() -> Unit)? = null

    override fun encrypt(plaintext: ByteArray): ByteArray = plaintext.map { (it.toInt() xor MASK).toByte() }.toByteArray()

    override fun decrypt(ciphertext: ByteArray): ByteArray {
        beforeDecrypt?.invoke()
        decryptFailure?.let { failure: Exception -> throw failure }
        return decryptOverride ?: encrypt(ciphertext)
    }

    private companion object {
        private const val MASK: Int = 0x5A
    }
}

class RedditAccountStoreTest {
    @get:Rule
    val temporaryFolder: TemporaryFolder = TemporaryFolder()
    private lateinit var scope: CoroutineScope
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var mockCipher: FakeSecretCipher
    private lateinit var store: RedditAccountStore

    @Before
    fun setUp() {
        scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        dataStore =
            PreferenceDataStoreFactory.create(scope = scope) {
                File(temporaryFolder.root, "reddit_account.preferences_pb")
            }
        mockCipher = FakeSecretCipher()
        store = RedditAccountStore(dataStore, mockCipher)
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun `save then read round trips the cookie and exposes the account`() =
        runTest {
            store.save(RedditSessionCookie("session-value"), RedditAccount("throwaway", isOver18 = true))
            assertEquals("session-value", store.readCookie()?.value)
            assertEquals(RedditAccount("throwaway", isOver18 = true), store.account.first())
            assertTrue(store.isLoggedIn())
        }

    @Test
    fun `ciphertext at rest is not the plaintext cookie`() =
        runTest {
            store.save(RedditSessionCookie("session-value"), RedditAccount("throwaway", isOver18 = true))
            val actualStored: String? = dataStore.data.first()[stringPreferencesKey("encrypted_session")]
            val actualBytes: ByteArray? = actualStored?.decodeBase64()?.toByteArray()
            assertNotNull(actualBytes)
            assertFalse(actualBytes!!.contentEquals("session-value".encodeToByteArray()))
            assertEquals("session-value", mockCipher.decrypt(actualBytes).decodeToString())
        }

    @Test
    fun `undecryptable cookie clears the store`() =
        runTest {
            store.save(RedditSessionCookie("session-value"), RedditAccount("throwaway", isOver18 = false))
            mockCipher.decryptFailure = GeneralSecurityException("key lost")
            assertNull(store.readCookie())
            assertNull(store.account.first())
            assertFalse(store.isLoggedIn())
        }

    @Test
    fun `keystore provider failure clears the store`() =
        runTest {
            store.save(RedditSessionCookie("session-value"), RedditAccount("throwaway", isOver18 = false))
            mockCipher.decryptFailure = ProviderException("keystore unavailable")
            assertNull(store.readCookie())
            assertFalse(store.isLoggedIn())
        }

    @Test
    fun `decrypted value that is not a valid cookie clears the store`() =
        runTest {
            store.save(RedditSessionCookie("session-value"), RedditAccount("throwaway", isOver18 = false))
            mockCipher.decryptOverride = "bad;value".encodeToByteArray()
            assertNull(store.readCookie())
            assertFalse(store.isLoggedIn())
        }

    @Test
    fun `malformed utf8 plaintext clears the store`() =
        runTest {
            store.save(RedditSessionCookie("session-value"), RedditAccount("throwaway", isOver18 = false))
            mockCipher.decryptOverride = byteArrayOf(INVALID_UTF8_BYTE)
            assertNull(store.readCookie())
            assertFalse(store.isLoggedIn())
        }

    @Test
    fun `failed read does not erase a login saved meanwhile`() =
        runTest {
            store.save(RedditSessionCookie("stale-value"), RedditAccount("stale", isOver18 = false))
            val expectedAccount: RedditAccount = RedditAccount("fresh", isOver18 = true)
            mockCipher.beforeDecrypt = {
                mockCipher.beforeDecrypt = null
                runBlocking { store.save(RedditSessionCookie("fresh-value"), expectedAccount) }
            }
            mockCipher.decryptFailure = GeneralSecurityException("key lost")
            assertNull(store.readCookie())
            assertEquals(expectedAccount, store.account.first())
        }

    @Test
    fun `account is absent when any required key is missing`() =
        runTest {
            for (inputKey: Preferences.Key<*> in REQUIRED_KEYS) {
                store.save(RedditSessionCookie("session-value"), RedditAccount("throwaway", isOver18 = true))
                dataStore.edit { preferences -> preferences.remove(inputKey) }
                assertNull(store.account.first())
            }
        }

    @Test
    fun `malformed base64 clears the store`() =
        runTest {
            store.save(RedditSessionCookie("session-value"), RedditAccount("throwaway", isOver18 = false))
            dataStore.edit { preferences -> preferences[stringPreferencesKey("encrypted_session")] = "%%%" }
            assertNull(store.readCookie())
            assertFalse(store.isLoggedIn())
        }

    @Test
    fun `clear logs out`() =
        runTest {
            store.save(RedditSessionCookie("session-value"), RedditAccount("throwaway", isOver18 = true))
            store.clear()
            assertNull(store.readCookie())
            assertNull(store.account.first())
        }

    private companion object {
        private const val INVALID_UTF8_BYTE: Byte = 0xFF.toByte()
        private val REQUIRED_KEYS: List<Preferences.Key<*>> =
            listOf(
                stringPreferencesKey("encrypted_session"),
                stringPreferencesKey("username"),
                booleanPreferencesKey("is_over_18"),
            )
    }
}
