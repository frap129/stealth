package com.cosmos.unreddit.data.remote.api.reddit

import com.cosmos.unreddit.data.remote.api.reddit.auth.FakeSessionCookieSource
import com.cosmos.unreddit.data.remote.api.reddit.auth.FakeSessionTokenBackend
import com.cosmos.unreddit.data.remote.api.reddit.auth.RedditSessionCookie
import com.cosmos.unreddit.data.remote.api.reddit.auth.UserTokenManager
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class RedditUserAuthInterceptorTest {
    private lateinit var mockServer: MockWebServer
    private lateinit var mockBackend: FakeSessionTokenBackend
    private lateinit var tokenManager: UserTokenManager

    @Before
    fun setUp() {
        mockServer = MockWebServer()
        mockServer.start()
        mockBackend = FakeSessionTokenBackend()
        tokenManager = UserTokenManager(FakeSessionCookieSource(RedditSessionCookie("stored")))
        tokenManager.setTestBackend(mockBackend)
    }

    @After
    fun tearDown() {
        mockServer.shutdown()
    }

    @Test
    fun `adds the user bearer token and fingerprint to the api host`() {
        mockServer.enqueue(MockResponse().setBody("{}"))
        execute(apiHost = mockServer.hostName).close()
        val actualRequest: RecordedRequest = mockServer.takeRequest()
        assertEquals("Bearer user-token-1", actualRequest.getHeader("Authorization"))
        assertEquals("algo=no-retry", actualRequest.getHeader("x-reddit-retry"))
    }

    @Test
    fun `leaves other hosts untouched`() {
        mockServer.enqueue(MockResponse().setBody("{}"))
        execute(apiHost = "oauth.reddit.com").close()
        val actualRequest: RecordedRequest = mockServer.takeRequest()
        assertNull(actualRequest.getHeader("Authorization"))
        assertEquals(0, mockBackend.callCount)
    }

    @Test
    fun `retries once with a fresh token on 401`() {
        mockServer.enqueue(MockResponse().setResponseCode(401))
        mockServer.enqueue(MockResponse().setBody("{}"))
        val actualResponse: Response = execute(apiHost = mockServer.hostName)
        actualResponse.close()
        mockServer.takeRequest()
        val actualRetry: RecordedRequest = mockServer.takeRequest()
        assertEquals(200, actualResponse.code)
        assertEquals("Bearer user-token-2", actualRetry.getHeader("Authorization"))
        assertEquals(2, mockServer.requestCount)
    }

    @Test
    fun `stops after one retry when the fresh token is also rejected`() {
        mockServer.enqueue(MockResponse().setResponseCode(UNAUTHORIZED_CODE))
        mockServer.enqueue(MockResponse().setResponseCode(UNAUTHORIZED_CODE))
        mockServer.enqueue(MockResponse().setBody("{}"))
        val actualResponse: Response = execute(apiHost = mockServer.hostName)
        actualResponse.close()
        assertEquals(UNAUTHORIZED_CODE, actualResponse.code)
        assertEquals(2, mockServer.requestCount)
    }

    private fun execute(apiHost: String): Response {
        val client: OkHttpClient =
            OkHttpClient.Builder().addInterceptor(RedditUserAuthInterceptor(tokenManager, apiHost)).build()
        return client.newCall(Request.Builder().url(mockServer.url("/search")).build()).execute()
    }

    private companion object {
        private const val UNAUTHORIZED_CODE: Int = 401
    }
}
