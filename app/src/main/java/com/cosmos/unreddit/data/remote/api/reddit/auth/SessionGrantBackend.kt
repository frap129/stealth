package com.cosmos.unreddit.data.remote.api.reddit.auth

import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonDataException
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException

internal interface SessionTokenBackend {
    suspend fun fetchToken(device: RedditDevice, cookie: RedditSessionCookie): TokenResult
}

internal class SessionGrantBackend(
    private val client: OkHttpClient,
    moshi: Moshi,
    private val tokenUrl: String = TOKEN_URL,
) : SessionTokenBackend {
    private val adapter: JsonAdapter<TokenResponse> = moshi.adapter(TokenResponse::class.java)

    override suspend fun fetchToken(device: RedditDevice, cookie: RedditSessionCookie): TokenResult =
        withContext(Dispatchers.IO) {
            try {
                client.newCall(buildRequest(device, cookie)).execute().use { response: Response ->
                    parse(response, device)
                }
            } catch (exception: IOException) {
                TokenResult.Failure(NETWORK_ERROR_CODE, "network error")
            }
        }

    private fun buildRequest(device: RedditDevice, cookie: RedditSessionCookie): Request {
        val builder: Request.Builder =
            Request.Builder()
                .url(tokenUrl)
                .post(SCOPES_BODY.toRequestBody(JSON_MEDIA_TYPE.toMediaType()))
                .header("Authorization", Credentials.basic(CLIENT_ID, ""))
                .header("Cookie", cookie.header)
        device.spoofHeaders.forEach { (name: String, value: String) -> builder.header(name, value) }
        return builder.build()
    }

    private fun parse(response: Response, device: RedditDevice): TokenResult {
        val isJson: Boolean = response.header("Content-Type")?.startsWith(JSON_MEDIA_TYPE) == true
        val body: String? = response.body?.string()
        if (!response.isSuccessful || !isJson || body == null) {
            return TokenResult.Failure(response.code, "HTTP ${response.code}")
        }
        val tokenResponse: TokenResponse =
            try {
                adapter.fromJson(body)
            } catch (exception: JsonDataException) {
                null
            } catch (exception: IOException) {
                null
            } ?: return TokenResult.Failure(response.code, "HTTP ${response.code}")
        return TokenResult.Success(
            accessToken = tokenResponse.accessToken,
            expiresInSeconds = tokenResponse.expiresIn,
            loid = response.header("x-reddit-loid"),
            session = response.header("x-reddit-session"),
            spoofHeaders = device.spoofHeaders,
        )
    }

    private companion object {
        private const val CLIENT_ID: String = "ohXpoqrZYub1kg"
        private const val TOKEN_URL: String = "https://www.reddit.com/auth/v2/oauth/access-token/session"
        private const val SCOPES_BODY: String = """{"scopes":["*"]}"""
        private const val JSON_MEDIA_TYPE: String = "application/json"
        private const val NETWORK_ERROR_CODE: Int = -1
    }
}
