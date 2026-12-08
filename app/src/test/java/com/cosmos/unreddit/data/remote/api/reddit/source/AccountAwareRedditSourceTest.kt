package com.cosmos.unreddit.data.remote.api.reddit.source

import com.cosmos.unreddit.data.local.account.AccountStatus
import com.cosmos.unreddit.data.model.Sort
import com.cosmos.unreddit.data.model.TimeSorting
import com.cosmos.unreddit.data.remote.api.reddit.LoginRequiredContentException
import com.cosmos.unreddit.data.remote.api.reddit.PostUnavailableException
import com.cosmos.unreddit.data.remote.api.reddit.RedditSearchApi
import com.cosmos.unreddit.data.remote.api.reddit.model.Child
import com.cosmos.unreddit.data.remote.api.reddit.model.MoreChildren
import com.cosmos.unreddit.data.remote.api.reddit.model.PostChild
import com.cosmos.unreddit.data.remote.api.reddit.model.PostData
import com.cosmos.unreddit.data.remote.api.reddit.model.Listing
import com.cosmos.unreddit.data.remote.api.reddit.model.ListingData
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AccountAwareRedditSourceTest {
    private val expectedListing: Listing = Listing("Listing", ListingData(null, 0, emptyList(), null, null))
    private var isLoggedIn: Boolean = false
    private lateinit var mockGraphQlSource: RedditSource
    private lateinit var mockUserGraphQlSource: RedditSource
    private lateinit var mockSearchApi: RedditSearchApi
    private lateinit var source: AccountAwareRedditSource

    @Before
    fun setUp() {
        mockGraphQlSource = mockk()
        mockUserGraphQlSource = mockk()
        mockSearchApi = mockk()
        val mockAccountStatus: AccountStatus =
            object : AccountStatus {
                override suspend fun isLoggedIn(): Boolean = isLoggedIn
            }
        source = AccountAwareRedditSource(mockGraphQlSource, mockUserGraphQlSource, mockSearchApi, mockAccountStatus)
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

    @Test
    fun `anonymous subreddit feed never touches the user source`() =
        runTest {
            isLoggedIn = true
            coEvery { mockGraphQlSource.getSubreddit("Coffee", Sort.HOT, null, null) } returns expectedListing

            val actualListing: Listing = source.getSubreddit("Coffee", Sort.HOT, null, null)

            assertEquals(expectedListing, actualListing)
            coVerify(exactly = 0) { mockUserGraphQlSource.getSubreddit(any(), any(), any(), any()) }
        }

    @Test
    fun `logged out age gated subreddit rethrows the restriction`() =
        runTest {
            isLoggedIn = false
            coEvery { mockGraphQlSource.getSubreddit("mead", Sort.HOT, null, null) } throws
                LoginRequiredContentException("mead")

            val actualError: Throwable? =
                runCatching { source.getSubreddit("mead", Sort.HOT, null, null) }.exceptionOrNull()

            assertFalse((actualError as LoginRequiredContentException).isLoggedIn)
            coVerify(exactly = 0) { mockUserGraphQlSource.getSubreddit(any(), any(), any(), any()) }
        }

    @Test
    fun `logged in age gated subreddit falls back and keeps paging on the user source`() =
        runTest {
            isLoggedIn = true
            coEvery { mockGraphQlSource.getSubreddit("mead", Sort.HOT, null, null) } throws
                LoginRequiredContentException("mead")
            coEvery { mockUserGraphQlSource.getSubreddit(any(), Sort.HOT, null, any()) } returns expectedListing

            val actualFirstPage: Listing = source.getSubreddit("mead", Sort.HOT, null, null)
            val actualSecondPage: Listing = source.getSubreddit("Mead", Sort.HOT, null, "t3_cursor")

            assertEquals(expectedListing, actualFirstPage)
            assertEquals(expectedListing, actualSecondPage)
            coVerify(exactly = 1) { mockGraphQlSource.getSubreddit(any(), any(), any(), any()) }
        }

    @Test
    fun `account refused by reddit reports a logged in restriction`() =
        runTest {
            isLoggedIn = true
            coEvery { mockGraphQlSource.getSubreddit("mead", Sort.HOT, null, null) } throws
                LoginRequiredContentException("mead")
            coEvery { mockUserGraphQlSource.getSubreddit("mead", Sort.HOT, null, null) } throws
                LoginRequiredContentException("mead")

            val actualError: Throwable? =
                runCatching { source.getSubreddit("mead", Sort.HOT, null, null) }.exceptionOrNull()

            assertTrue((actualError as LoginRequiredContentException).isLoggedIn)
        }

    @Test
    fun `logged in age gated subreddit info falls back to the user source`() =
        runTest {
            isLoggedIn = true
            val mockAbout: Child = mockk()
            coEvery { mockGraphQlSource.getSubredditInfo("mead") } throws LoginRequiredContentException("mead")
            coEvery { mockUserGraphQlSource.getSubredditInfo("mead") } returns mockAbout

            val actualAbout: Child = source.getSubredditInfo("mead")

            assertEquals(mockAbout, actualAbout)
        }

    @Test
    fun `logged out unreadable post asks for a login`() =
        runTest {
            isLoggedIn = false
            val inputPermalink: String = "/r/mead/comments/1rylnv6/ube_beet_mead/"
            coEvery { mockGraphQlSource.getPost(inputPermalink, null, Sort.BEST) } throws PostUnavailableException()

            val actualError: Throwable? =
                runCatching { source.getPost(inputPermalink, null, Sort.BEST) }.exceptionOrNull()

            assertEquals(inputPermalink, (actualError as LoginRequiredContentException).target)
            assertFalse(actualError.isLoggedIn)
        }

    @Test
    fun `logged in unreadable post loads with the user source and routes more comments there`() =
        runTest {
            isLoggedIn = true
            val inputPermalink: String = "/r/mead/comments/1rylnv6/ube_beet_mead/"
            val mockPostData: PostData = mockk()
            every { mockPostData.name } returns "t3_1rylnv6"
            val expectedListings: List<Listing> =
                listOf(Listing("Listing", ListingData(null, 1, listOf(PostChild(mockPostData)), null, null)))
            val mockMoreChildren: MoreChildren = mockk()
            coEvery { mockGraphQlSource.getPost(inputPermalink, null, Sort.BEST) } throws PostUnavailableException()
            coEvery { mockUserGraphQlSource.getPost(inputPermalink, null, Sort.BEST) } returns expectedListings
            coEvery { mockUserGraphQlSource.getMoreChildren("cursor", "1rylnv6", "CONFIDENCE") } returns mockMoreChildren

            val actualListings: List<Listing> = source.getPost(inputPermalink, null, Sort.BEST)
            val actualMoreChildren: MoreChildren = source.getMoreChildren("cursor", "1rylnv6", "CONFIDENCE")

            assertEquals(expectedListings, actualListings)
            assertEquals(mockMoreChildren, actualMoreChildren)
            coVerify(exactly = 0) { mockGraphQlSource.getMoreChildren(any(), any(), any()) }
        }

    @Test
    fun `more comments for anonymous posts stay anonymous`() =
        runTest {
            isLoggedIn = true
            val mockMoreChildren: MoreChildren = mockk()
            coEvery { mockGraphQlSource.getMoreChildren("cursor", "abc", "CONFIDENCE") } returns mockMoreChildren

            val actualMoreChildren: MoreChildren = source.getMoreChildren("cursor", "abc", "CONFIDENCE")

            assertEquals(mockMoreChildren, actualMoreChildren)
            coVerify(exactly = 0) { mockUserGraphQlSource.getMoreChildren(any(), any(), any()) }
        }
}
