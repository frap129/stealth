package com.cosmos.unreddit.data.remote.api.reddit

import com.cosmos.unreddit.data.remote.api.reddit.auth.UserToken
import com.cosmos.unreddit.data.remote.api.reddit.auth.UserTokenManager
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import javax.inject.Inject
import javax.inject.Singleton

/** Authenticates requests to [apiHost] with the logged-in user's token. Only used for search and for content Reddit restricts for anonymous sessions. */
@Singleton
class RedditUserAuthInterceptor
    internal constructor(
        private val tokenManager: UserTokenManager,
        private val apiHost: String,
    ) : Interceptor {
        @Inject
        constructor(tokenManager: UserTokenManager) : this(tokenManager, API_HOST)

        override fun intercept(chain: Interceptor.Chain): Response {
            val request: Request = chain.request()
            if (request.url.host != apiHost) return chain.proceed(request)
            val token: UserToken = runBlocking { tokenManager.getOrMint() }
            val response: Response = chain.proceed(authenticate(request, token))
            if (response.code != UNAUTHORIZED_CODE) return response
            response.close()
            val freshToken: UserToken =
                runBlocking {
                    tokenManager.invalidate(token)
                    tokenManager.getOrMint()
                }
            return chain.proceed(authenticate(request, freshToken))
        }

        private fun authenticate(request: Request, token: UserToken): Request {
            val headers: List<Pair<String, String>> =
                (token.spoofHeaders.toList() + ("Authorization" to "Bearer ${token.accessToken}")).shuffled()
            val builder: Request.Builder = request.newBuilder()
            headers.forEach { (name: String, value: String) -> builder.header(name, value) }
            return builder.build()
        }

        private companion object {
            private const val API_HOST: String = "oauth.reddit.com"
            private const val UNAUTHORIZED_CODE: Int = 401
        }
    }
