package com.cosmos.unreddit.data.remote.api.reddit.auth

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

internal class FakeSessionTokenBackend : SessionTokenBackend {
    var nextResult: TokenResult? = null
    var callCount: Int = 0
    var lastCookie: RedditSessionCookie? = null
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun fetchToken(device: RedditDevice, cookie: RedditSessionCookie): TokenResult {
        callCount++
        lastCookie = cookie
        gate?.await()
        return nextResult ?: TokenResult.Success("user-token-$callCount", 86399L, null, null, device.spoofHeaders)
    }
}

internal class FakeSessionCookieSource(var cookie: RedditSessionCookie?) : SessionCookieSource {
    override suspend fun readCookie(): RedditSessionCookie? = cookie
}

class UserTokenManagerTest {
    private lateinit var mockBackend: FakeSessionTokenBackend
    private lateinit var mockCookieSource: FakeSessionCookieSource
    private lateinit var manager: UserTokenManager

    @Before
    fun setUp() {
        mockBackend = FakeSessionTokenBackend()
        mockCookieSource = FakeSessionCookieSource(RedditSessionCookie("stored"))
        manager = UserTokenManager(mockCookieSource)
        manager.setTestBackend(mockBackend)
    }

    @Test
    fun `getOrMint mints from the stored cookie and caches it`() =
        runTest {
            val actualFirst: UserToken = manager.getOrMint()
            val actualSecond: UserToken = manager.getOrMint()
            assertEquals("user-token-1", actualFirst.accessToken)
            assertEquals(actualFirst, actualSecond)
            assertEquals(1, mockBackend.callCount)
            assertEquals("stored", mockBackend.lastCookie?.value)
        }

    @Test(expected = RedditLoginRequiredException::class)
    fun `getOrMint without a stored cookie requires login`() =
        runTest {
            mockCookieSource.cookie = null
            manager.getOrMint()
        }

    @Test
    fun `rejected session cookie surfaces as login expired`() =
        runTest {
            for (inputCode: Int in listOf(400, 401, 403)) {
                manager.clear()
                mockBackend.nextResult = TokenResult.Failure(inputCode, "HTTP $inputCode")
                val actualError: Throwable? = runCatching { manager.getOrMint() }.exceptionOrNull()
                assertEquals(RedditLoginExpiredException::class.java, actualError?.javaClass)
            }
        }

    @Test
    fun `other failures surface as io errors without login expiry`() =
        runTest {
            mockBackend.nextResult = TokenResult.Failure(500, "HTTP 500")
            val actualError: Throwable? = runCatching { manager.getOrMint() }.exceptionOrNull()
            assertEquals(java.io.IOException::class.java, actualError?.javaClass)
            assertEquals("Reddit login token request failed: HTTP 500", actualError?.message)
        }

    @Test
    fun `prime uses the given cookie and is reused by getOrMint`() =
        runTest {
            val actualPrimed: UserToken = manager.prime(RedditSessionCookie("fresh"))
            assertEquals("fresh", mockBackend.lastCookie?.value)
            assertEquals(actualPrimed, manager.getOrMint())
            assertEquals(1, mockBackend.callCount)
        }

    @Test
    fun `invalidate only drops the stale token`() =
        runTest {
            val inputStale: UserToken = manager.getOrMint()
            manager.invalidate(inputStale)
            val actualFresh: UserToken = manager.getOrMint()
            manager.invalidate(inputStale)
            assertEquals("user-token-2", actualFresh.accessToken)
            assertEquals(actualFresh, manager.getOrMint())
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `concurrent getOrMint calls mint once`() =
        runTest {
            mockBackend.gate = CompletableDeferred()
            val actualFirst: Deferred<UserToken> = async { manager.getOrMint() }
            val actualSecond: Deferred<UserToken> = async { manager.getOrMint() }
            runCurrent()
            mockBackend.gate?.complete(Unit)
            assertEquals(actualFirst.await(), actualSecond.await())
            assertEquals(1, mockBackend.callCount)
        }

    @Test
    fun `minted token expires with a safety margin`() =
        runTest {
            val inputStart: Long = System.currentTimeMillis()
            val actualToken: UserToken = manager.getOrMint()
            val actualLifetime: Long = actualToken.expiresAt - inputStart
            val expectedLifetime: Long = TimeUnit.SECONDS.toMillis(86399L - 120L)
            assertTrue(actualLifetime in expectedLifetime..expectedLifetime + TOLERANCE_MILLIS)
        }

    @Test
    fun `short lived token keeps the minimum lifetime`() =
        runTest {
            mockBackend.nextResult = TokenResult.Success("short", 30L, null, null, emptyMap())
            val inputStart: Long = System.currentTimeMillis()
            val actualToken: UserToken = manager.getOrMint()
            val actualLifetime: Long = actualToken.expiresAt - inputStart
            val expectedLifetime: Long = TimeUnit.SECONDS.toMillis(60L)
            assertTrue(actualLifetime in expectedLifetime..expectedLifetime + TOLERANCE_MILLIS)
        }

    @Test
    fun `UserToken is invalid from its expiry time`() {
        val inputToken: UserToken = UserToken("token", 1000L, emptyMap())
        assertTrue(inputToken.isValidAt(999L))
        assertFalse(inputToken.isValidAt(1000L))
    }

    @Test
    fun `UserToken toString hides the access token`() {
        val inputToken: UserToken = UserToken("secret", 1L, emptyMap())
        assertFalse(inputToken.toString().contains("secret"))
    }

    private companion object {
        private const val TOLERANCE_MILLIS: Long = 5_000L
    }
}
