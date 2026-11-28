package com.cosmos.unreddit.data.local.account

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.cosmos.unreddit.data.model.RedditAccount
import com.cosmos.unreddit.data.remote.api.reddit.auth.RedditSessionCookie
import com.cosmos.unreddit.data.remote.api.reddit.auth.SessionCookieSource
import com.cosmos.unreddit.di.RedditAccountDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.toByteString
import java.security.GeneralSecurityException
import java.security.ProviderException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RedditAccountStore
    @Inject
    constructor(
        @RedditAccountDataStore private val dataStore: DataStore<Preferences>,
        private val cipher: SecretCipher,
    ) : SessionCookieSource, AccountStatus {
        val account: Flow<RedditAccount?> = dataStore.data.map { preferences: Preferences -> preferences.toAccount() }

        override suspend fun isLoggedIn(): Boolean = account.first() != null

        suspend fun save(cookie: RedditSessionCookie, account: RedditAccount) {
            val encrypted: String = cipher.encrypt(cookie.value.encodeToByteArray()).toByteString().base64()
            dataStore.edit { preferences ->
                preferences[ENCRYPTED_SESSION] = encrypted
                preferences[USERNAME] = account.username
                preferences[IS_OVER_18] = account.isOver18
            }
        }

        override suspend fun readCookie(): RedditSessionCookie? {
            val encoded: String = dataStore.data.first()[ENCRYPTED_SESSION] ?: return null
            val cookie: RedditSessionCookie? = decode(encoded)
            if (cookie == null) clearIfUnchanged(encoded)
            return cookie
        }

        private suspend fun clearIfUnchanged(encoded: String) {
            dataStore.edit { preferences ->
                if (preferences[ENCRYPTED_SESSION] == encoded) preferences.clear()
            }
        }

        suspend fun clear() {
            dataStore.edit { preferences -> preferences.clear() }
        }

        private fun decode(encoded: String): RedditSessionCookie? {
            val ciphertext: ByteArray = encoded.decodeBase64()?.toByteArray() ?: return null
            return try {
                RedditSessionCookie.fromValue(cipher.decrypt(ciphertext).decodeToString())
            } catch (exception: GeneralSecurityException) {
                null
            } catch (exception: ProviderException) {
                null
            }
        }

        private fun Preferences.toAccount(): RedditAccount? {
            if (this[ENCRYPTED_SESSION] == null) return null
            val username: String = this[USERNAME] ?: return null
            val isOver18: Boolean = this[IS_OVER_18] ?: return null
            return RedditAccount(username, isOver18)
        }

        private companion object {
            private val ENCRYPTED_SESSION: Preferences.Key<String> = stringPreferencesKey("encrypted_session")
            private val USERNAME: Preferences.Key<String> = stringPreferencesKey("username")
            private val IS_OVER_18: Preferences.Key<Boolean> = booleanPreferencesKey("is_over_18")
        }
    }
