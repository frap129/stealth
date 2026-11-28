package com.cosmos.unreddit.data.repository

import com.cosmos.unreddit.data.local.account.RedditAccountStore
import com.cosmos.unreddit.data.model.RedditAccount
import com.cosmos.unreddit.data.remote.api.reddit.RedditSearchApi
import com.cosmos.unreddit.data.remote.api.reddit.auth.RedditSessionCookie
import com.cosmos.unreddit.data.remote.api.reddit.auth.UserTokenManager
import com.cosmos.unreddit.data.remote.api.reddit.model.RedditMeResponse
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RedditAccountRepository
    @Inject
    constructor(
        private val store: RedditAccountStore,
        private val tokenManager: UserTokenManager,
        private val searchApi: RedditSearchApi,
    ) {
        val account: Flow<RedditAccount?> = store.account

        val isLoggedIn: Flow<Boolean> = account.map { account: RedditAccount? -> account != null }

        suspend fun login(cookie: RedditSessionCookie): RedditAccount =
            try {
                verifyAndSave(cookie)
            } catch (exception: Throwable) {
                clearTokenAfterFailure(exception)
                throw exception
            }

        suspend fun logout() {
            withContext(NonCancellable) {
                try {
                    store.clear()
                } finally {
                    tokenManager.clear()
                }
            }
        }

        private suspend fun verifyAndSave(cookie: RedditSessionCookie): RedditAccount {
            tokenManager.prime(cookie)
            val me: RedditMeResponse = searchApi.me()
            val account: RedditAccount = RedditAccount(me.name, me.isOver18)
            store.save(cookie, account)
            return account
        }

        private suspend fun clearTokenAfterFailure(cause: Throwable) {
            try {
                withContext(NonCancellable) { tokenManager.clear() }
            } catch (cleanupException: Exception) {
                cause.addSuppressed(cleanupException)
            }
        }
    }
