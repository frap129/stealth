package com.cosmos.unreddit.data.remote.api.reddit.auth

import com.squareup.moshi.Moshi
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SessionGrantBackendTest {
    private lateinit var server: MockWebServer
    private lateinit var backend: SessionGrantBackend
    private val inputCookie: RedditSessionCookie = RedditSessionCookie("session-value")

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        backend =
            SessionGrantBackend(
                OkHttpClient.Builder().build(),
                Moshi.Builder().build(),
                server.url("/auth/v2/oauth/access-token/session").toString(),
            )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `fetchToken sends the session cookie and android fingerprint`() =
        runTest {
            server.enqueue(MockResponse().setHeader("Content-Type", "application/json").setBody(TOKEN_JSON))
            val inputDevice: RedditDevice = RedditDevice()
            backend.fetchToken(inputDevice, inputCookie)
            val actualRequest: RecordedRequest = server.takeRequest()
            assertEquals("POST", actualRequest.method)
            assertEquals("/auth/v2/oauth/access-token/session", actualRequest.path)
            assertEquals("reddit_session=session-value", actualRequest.getHeader("Cookie"))
            assertEquals("Basic b2hYcG9xclpZdWIxa2c6", actualRequest.getHeader("Authorization"))
            inputDevice.spoofHeaders.forEach { (name: String, value: String) ->
                assertEquals(value, actualRequest.getHeader(name))
            }
            assertEquals("""{"scopes":["*"]}""", actualRequest.body.readUtf8())
        }

    @Test
    fun `fetchToken returns Success with the device fingerprint`() =
        runTest {
            server.enqueue(MockResponse().setHeader("Content-Type", "application/json").setBody(TOKEN_JSON))
            val inputDevice: RedditDevice = RedditDevice()
            val actualResult: TokenResult = backend.fetchToken(inputDevice, inputCookie)
            assertTrue(actualResult is TokenResult.Success)
            val actualSuccess: TokenResult.Success = actualResult as TokenResult.Success
            assertEquals("user-token", actualSuccess.accessToken)
            assertEquals(86399L, actualSuccess.expiresInSeconds)
            assertEquals(inputDevice.spoofHeaders, actualSuccess.spoofHeaders)
        }

    @Test
    fun `fetchToken treats the html network policy block as a failure without the body`() =
        runTest {
            server.enqueue(
                MockResponse().setResponseCode(403).setHeader("Content-Type", "text/html").setBody("<title>Blocked</title>"),
            )
            val actualResult: TokenResult = backend.fetchToken(RedditDevice(), inputCookie)
            val actualFailure: TokenResult.Failure = actualResult as TokenResult.Failure
            assertEquals(403, actualFailure.code)
            assertFalse(actualFailure.message.contains("Blocked"))
        }

    @Test
    fun `fetchToken treats a non json success as a failure`() =
        runTest {
            server.enqueue(MockResponse().setHeader("Content-Type", "text/html").setBody("<html></html>"))
            val actualResult: TokenResult = backend.fetchToken(RedditDevice(), inputCookie)
            assertTrue(actualResult is TokenResult.Failure)
        }

    @Test
    fun `fetchToken treats malformed json as an http failure`() =
        runTest {
            server.enqueue(MockResponse().setHeader("Content-Type", "application/json").setBody("""{"access_token":"""))
            val actualFailure: TokenResult.Failure = backend.fetchToken(RedditDevice(), inputCookie) as TokenResult.Failure
            assertEquals(200, actualFailure.code)
            assertEquals("HTTP 200", actualFailure.message)
        }

    private companion object {
        private const val TOKEN_JSON: String =
            """{"access_token":"user-token","expires_in":86399,"scope":["*"],"token_type":"bearer"}"""
    }
}
