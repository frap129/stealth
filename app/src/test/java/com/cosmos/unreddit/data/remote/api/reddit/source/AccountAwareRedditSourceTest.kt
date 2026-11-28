package com.cosmos.unreddit.data.remote.api.reddit.source

import com.cosmos.unreddit.data.local.account.AccountStatus
import com.cosmos.unreddit.data.model.Sort
import com.cosmos.unreddit.data.model.TimeSorting
import com.cosmos.unreddit.data.remote.api.reddit.RedditSearchApi
import com.cosmos.unreddit.data.remote.api.reddit.model.Listing
import com.cosmos.unreddit.data.remote.api.reddit.model.ListingData
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class AccountAwareRedditSourceTest {
    private val expectedListing: Listing = Listing("Listing", ListingData(null, 0, emptyList(), null, null))
    private var isLoggedIn: Boolean = false
    private lateinit var mockGraphQlSource: RedditSource
    private lateinit var mockSearchApi: RedditSearchApi
    private lateinit var source: AccountAwareRedditSource

    @Before
    fun setUp() {
        mockGraphQlSource = mockk()
        mockSearchApi = mockk()
        val mockAccountStatus: AccountStatus =
            object : AccountStatus {
                override suspend fun isLoggedIn(): Boolean = isLoggedIn
            }
        source = AccountAwareRedditSource(mockGraphQlSource, mockSearchApi, mockAccountStatus)
    }

    @Test
    fun `logged in post search uses rest with mapped sort and time`() =
        runTest {
            isLoggedIn = true
            coEvery { mockSearchApi.searchPost("q", "top", "week", "after") } returns expectedListing
            assertEquals(expectedListing, source.searchPost("q", Sort.TOP, TimeSorting.WEEK, "after"))
            coVerify(exactly = 0) { mockGraphQlSource.searchPost(any(), any(), any(), any()) }
        }

    @Test
    fun `logged in subreddit scoped search uses rest`() =
        runTest {
            isLoggedIn = true
            coEvery { mockSearchApi.searchInSubreddit("gonewild", "q", "relevance", null, null) } returns expectedListing
            assertEquals(expectedListing, source.searchInSubreddit("gonewild", "q", Sort.RELEVANCE, null, null))
        }

    @Test
    fun `logged in subreddit search drops sorts rest search does not support`() =
        runTest {
            isLoggedIn = true
            coEvery { mockSearchApi.searchSubreddit("q", null, null, null) } returns expectedListing
            assertEquals(expectedListing, source.searchSubreddit("q", Sort.BEST, null, null))
        }

    @Test
    fun `logged out search delegates to graphql`() =
        runTest {
            coEvery { mockGraphQlSource.searchPost("q", Sort.NEW, null, null) } returns expectedListing
            assertEquals(expectedListing, source.searchPost("q", Sort.NEW, null, null))
            coVerify(exactly = 0) { mockSearchApi.searchPost(any(), any(), any(), any()) }
        }

    @Test
    fun `non search calls always delegate even when logged in`() =
        runTest {
            isLoggedIn = true
            coEvery { mockGraphQlSource.getSubreddit("android", Sort.HOT, null, null) } returns expectedListing
            assertEquals(expectedListing, source.getSubreddit("android", Sort.HOT, null, null))
        }
}
