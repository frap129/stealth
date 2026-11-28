package com.cosmos.unreddit.data.remote.api.reddit.auth

import androidx.annotation.VisibleForTesting
import com.squareup.moshi.Moshi
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

interface SessionCookieSource {
    suspend fun readCookie(): RedditSessionCookie?
}

data class UserToken(
    val accessToken: String,
    val expiresAt: Long,
    val spoofHeaders: Map<String, String>,
) {
    fun isValidAt(timeMillis: Long): Boolean = expiresAt > timeMillis

    override fun toString(): String = "UserToken(expiresAt=$expiresAt)"
}

class RedditLoginRequiredException : IOException("Reddit login required")

class RedditLoginExpiredException : IOException("Reddit login expired")

@Singleton
class UserTokenManager
    @Inject
    constructor(
        private val cookieSource: SessionCookieSource,
    ) {
        @Volatile
        private var backendOverride: SessionTokenBackend? = null
        private val defaultBackend: SessionTokenBackend by lazy {
            SessionGrantBackend(RedditTokenManager.createDefaultHttpClient(), Moshi.Builder().build())
        }
        private val backend: SessionTokenBackend
            get() = backendOverride ?: defaultBackend
        private val mutex: Mutex = Mutex()
        private var cachedToken: UserToken? = null

        @VisibleForTesting
        internal fun setTestBackend(testBackend: SessionTokenBackend) {
            backendOverride = testBackend
        }

        suspend fun getOrMint(): UserToken =
            mutex.withLock {
                cachedToken?.takeIf { token: UserToken -> token.isValidAt(System.currentTimeMillis()) }
                    ?: mint(cookieSource.readCookie() ?: throw RedditLoginRequiredException())
            }

        suspend fun prime(cookie: RedditSessionCookie): UserToken = mutex.withLock { mint(cookie) }

        suspend fun invalidate(staleToken: UserToken) {
            mutex.withLock {
                if (cachedToken == staleToken) cachedToken = null
            }
        }

        suspend fun clear() {
            mutex.withLock { cachedToken = null }
        }

        private suspend fun mint(cookie: RedditSessionCookie): UserToken {
            val token: UserToken =
                when (val result: TokenResult = backend.fetchToken(RedditDevice(), cookie)) {
                    is TokenResult.Success -> result.toUserToken()
                    is TokenResult.Failure -> throw result.toException()
                }
            cachedToken = token
            return token
        }

        private fun TokenResult.Success.toUserToken(): UserToken {
            val lifetimeSeconds: Long = maxOf(expiresInSeconds - EXPIRY_MARGIN_SECONDS, MINIMUM_LIFETIME_SECONDS)
            return UserToken(
                accessToken = accessToken,
                expiresAt = System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(lifetimeSeconds),
                spoofHeaders = spoofHeaders,
            )
        }

        private fun TokenResult.Failure.toException(): IOException =
            if (code in REJECTED_SESSION_CODES) {
                RedditLoginExpiredException()
            } else {
                IOException("Reddit login token request failed: HTTP $code")
            }

        private companion object {
            private const val EXPIRY_MARGIN_SECONDS: Long = 120L
            private const val MINIMUM_LIFETIME_SECONDS: Long = 60L
            private val REJECTED_SESSION_CODES: Set<Int> = setOf(400, 401, 403)
        }
    }
