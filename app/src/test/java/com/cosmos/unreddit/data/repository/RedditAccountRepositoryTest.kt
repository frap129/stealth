package com.cosmos.unreddit.data.repository

import com.cosmos.unreddit.data.local.account.RedditAccountStore
import com.cosmos.unreddit.data.model.RedditAccount
import com.cosmos.unreddit.data.remote.api.reddit.RedditSearchApi
import com.cosmos.unreddit.data.remote.api.reddit.auth.RedditSessionCookie
import com.cosmos.unreddit.data.remote.api.reddit.auth.UserToken
import com.cosmos.unreddit.data.remote.api.reddit.auth.UserTokenManager
import com.cosmos.unreddit.data.remote.api.reddit.model.RedditMeResponse
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

class RedditAccountRepositoryTest {
    private val inputCookie: RedditSessionCookie = RedditSessionCookie("session-value")
    private lateinit var mockStore: RedditAccountStore
    private lateinit var mockTokenManager: UserTokenManager
    private lateinit var mockSearchApi: RedditSearchApi
    private lateinit var repository: RedditAccountRepository

    @Before
    fun setUp() {
        mockStore = mockk(relaxed = true)
        every { mockStore.account } returns flowOf(null)
        mockTokenManager = mockk(relaxed = true)
        coEvery { mockTokenManager.prime(any()) } returns UserToken("token", Long.MAX_VALUE, emptyMap())
        mockSearchApi = mockk()
        repository = RedditAccountRepository(mockStore, mockTokenManager, mockSearchApi)
    }

    @Test
    fun `login verifies the cookie before persisting it`() =
        runTest {
            coEvery { mockSearchApi.me() } returns RedditMeResponse("throwaway", isOver18 = true)
            val actualAccount: RedditAccount = repository.login(inputCookie)
            assertEquals(RedditAccount("throwaway", isOver18 = true), actualAccount)
            coVerifyOrder {
                mockTokenManager.prime(inputCookie)
                mockSearchApi.me()
                mockStore.save(inputCookie, RedditAccount("throwaway", isOver18 = true))
            }
            coVerify(exactly = 0) { mockTokenManager.clear() }
        }

    @Test
    fun `failed verification persists nothing and drops the token`() =
        runTest {
            coEvery { mockSearchApi.me() } throws IOException("HTTP 403")
            val actualError: Throwable? = runCatching { repository.login(inputCookie) }.exceptionOrNull()
            assertEquals("HTTP 403", actualError?.message)
            coVerify(exactly = 0) { mockStore.save(any(), any()) }
            coVerify(exactly = 1) { mockTokenManager.clear() }
        }

    @Test
    fun `failed cleanup keeps the original login error`() =
        runTest {
            coEvery { mockSearchApi.me() } throws IOException("HTTP 403")
            coEvery { mockTokenManager.clear() } throws IllegalStateException("cleanup")
            val actualError: Throwable? = runCatching { repository.login(inputCookie) }.exceptionOrNull()
            assertEquals("HTTP 403", actualError?.message)
            assertEquals("cleanup", actualError?.suppressed?.single()?.message)
        }

    @Test
    fun `cancelled login still drops the token`() =
        runTest {
            var isTokenCleared: Boolean = false
            coEvery { mockSearchApi.me() } coAnswers { awaitCancellation() }
            coEvery { mockTokenManager.clear() } coAnswers {
                yield()
                isTokenCleared = true
            }
            val loginJob: Job = launch(start = CoroutineStart.UNDISPATCHED) { repository.login(inputCookie) }
            loginJob.cancelAndJoin()
            assertTrue(isTokenCleared)
            coVerify(exactly = 0) { mockStore.save(any(), any()) }
        }

    @Test
    fun `cancelled logout still drops the token`() =
        runTest {
            var isTokenCleared: Boolean = false
            coEvery { mockStore.clear() } coAnswers { yield() }
            coEvery { mockTokenManager.clear() } coAnswers {
                yield()
                isTokenCleared = true
            }
            val logoutJob: Job = launch(start = CoroutineStart.UNDISPATCHED) { repository.logout() }
            logoutJob.cancelAndJoin()
            assertTrue(isTokenCleared)
        }

    @Test
    fun `failed storage wipe on logout still drops the token`() =
        runTest {
            coEvery { mockStore.clear() } throws IOException("disk")
            runCatching { repository.logout() }
            coVerify(exactly = 1) { mockTokenManager.clear() }
        }

    @Test
    fun `logout wipes storage and the in-memory token`() =
        runTest {
            repository.logout()
            coVerify(exactly = 1) { mockStore.clear() }
            coVerify(exactly = 1) { mockTokenManager.clear() }
        }
}
