package com.cosmos.unreddit.data.remote.api.reddit.auth

// A data class, not a value class: MockK 1.13.3 matches value-class arguments unreliably.
data class RedditSessionCookie(val value: String) {
    init {
        require(isValid(value)) { "Invalid reddit_session cookie" }
    }

    val header: String
        get() = "$COOKIE_NAME=$value"

    override fun toString(): String = "RedditSessionCookie(redacted)"

    companion object {
        const val COOKIE_NAME: String = "reddit_session"
        private const val PRINTABLE_ASCII_START: Char = '!'
        private const val PRINTABLE_ASCII_END: Char = '~'
        private val FORBIDDEN_CHARACTERS: Set<Char> = setOf(';', ',', '"', '\\')

        fun fromCookieHeader(cookieHeader: String?): RedditSessionCookie? =
            cookieHeader
                ?.split(';')
                ?.map { cookie: String -> cookie.trim() }
                ?.firstOrNull { cookie: String -> cookie.startsWith("$COOKIE_NAME=") }
                ?.substringAfter('=')
                ?.let(::fromValue)

        fun fromValue(value: String): RedditSessionCookie? =
            value.takeIf(::isValid)?.let(::RedditSessionCookie)

        private fun isValid(value: String): Boolean =
            value.isNotEmpty() &&
                value.all { character: Char ->
                    character in PRINTABLE_ASCII_START..PRINTABLE_ASCII_END && character !in FORBIDDEN_CHARACTERS
                }
    }
}
