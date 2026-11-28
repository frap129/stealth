package com.cosmos.unreddit.data.remote.api.reddit.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class RedditSessionCookieTest {
    @Test
    fun `fromCookieHeader extracts reddit_session among other cookies`() {
        val actualCookie: RedditSessionCookie? =
            RedditSessionCookie.fromCookieHeader("loid=abc; reddit_session=eyJ.abc-123_x; csv=2")
        assertEquals("eyJ.abc-123_x", actualCookie?.value)
        assertEquals("reddit_session=eyJ.abc-123_x", actualCookie?.header)
    }

    @Test
    fun `fromCookieHeader returns null when the cookie is absent or empty`() {
        assertNull(RedditSessionCookie.fromCookieHeader(null))
        assertNull(RedditSessionCookie.fromCookieHeader("loid=abc; csv=2"))
        assertNull(RedditSessionCookie.fromCookieHeader("reddit_session="))
    }

    @Test
    fun `fromValue rejects header injection characters`() {
        assertNull(RedditSessionCookie.fromValue("abc\r\nX-Evil: 1"))
        assertNull(RedditSessionCookie.fromValue("abc;def"))
        assertNull(RedditSessionCookie.fromValue("abc def"))
        assertNull(RedditSessionCookie.fromValue("abc\"def"))
        assertNull(RedditSessionCookie.fromValue("abc,def"))
        assertNull(RedditSessionCookie.fromValue("abc\\def"))
        assertNull(RedditSessionCookie.fromValue("abc\u007Fdef"))
        assertNull(RedditSessionCookie.fromValue("abcédef"))
    }

    @Test
    fun `fromValue accepts printable boundary characters`() {
        assertEquals("!a=b~", RedditSessionCookie.fromValue("!a=b~")?.value)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `constructor rejects invalid values`() {
        RedditSessionCookie("bad;value")
    }

    @Test
    fun `toString never exposes the value`() {
        val inputCookie: RedditSessionCookie = RedditSessionCookie("secret-value")
        assertFalse(inputCookie.toString().contains("secret-value"))
    }
}
