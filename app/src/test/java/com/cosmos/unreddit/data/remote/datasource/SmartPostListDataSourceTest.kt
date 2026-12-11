package com.cosmos.unreddit.data.remote.datasource

import androidx.paging.PagingSource
import com.cosmos.unreddit.data.model.Sort
import com.cosmos.unreddit.data.model.Sorting
import com.cosmos.unreddit.data.model.TimeSorting
import com.cosmos.unreddit.data.remote.api.reddit.LoginRequiredContentException
import com.cosmos.unreddit.data.remote.api.reddit.RestrictedContent
import com.cosmos.unreddit.data.remote.api.reddit.model.Child
import com.cosmos.unreddit.data.remote.api.reddit.model.Listing
import com.cosmos.unreddit.data.remote.api.reddit.model.ListingData
import com.cosmos.unreddit.data.remote.api.reddit.model.MoreChildren
import com.cosmos.unreddit.data.remote.api.reddit.model.PostChild
import com.cosmos.unreddit.data.remote.api.reddit.model.PostData
import com.cosmos.unreddit.data.remote.api.reddit.source.BaseRedditSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

class SmartPostListDataSourceTest {
    @Test
    fun `home fanout caps concurrency and never refetches exhausted subs`() = runTest {
        val inputCalls = AtomicInteger(0)
        val inputCurrent = AtomicInteger(0)
        val inputMax = AtomicInteger(0)
        val mockSource: BaseRedditSource =
            object : BaseRedditSource by unimplementedSource() {
                override suspend fun getSubreddit(
                    subreddit: String,
                    sort: Sort,
                    timeSorting: TimeSorting?,
                    after: String?,
                ): Listing {
                    inputCalls.incrementAndGet()
                    val now = inputCurrent.incrementAndGet()
                    inputMax.updateAndGet { maxOf(it, now) }
                    delay(50)
                    inputCurrent.decrementAndGet()
                    val next = if (subreddit == "a") null else "c1"
                    return Listing(
                        "Listing",
                        ListingData(
                            null,
                            1,
                            listOf(PostChild(postData("${subreddit}_${after ?: "first"}"))),
                            next,
                            null,
                        ),
                    )
                }
            }
        val inputMain = UnconfinedTestDispatcher(testScheduler)
        val inputDataSource = SmartPostListDataSource(
            mockSource,
            listOf("a", "b", "c", "d", "e"),
            Sorting(Sort.HOT),
            Dispatchers.Default,
            inputMain,
        )

        val actualFirst = inputDataSource.load(
            PagingSource.LoadParams.Refresh<List<String>>(null, 25, false),
        )
        assertTrue(actualFirst is PagingSource.LoadResult.Page<*, *>)
        val actualFirstPage = actualFirst as PagingSource.LoadResult.Page<List<String>, Child>
        assertEquals(4, inputMax.get())
        assertEquals(listOf("", "c1", "c1", "c1", "c1"), actualFirstPage.nextKey)

        val actualSecond = inputDataSource.load(
            PagingSource.LoadParams.Refresh(actualFirstPage.nextKey, 25, false),
        )
        assertTrue(actualSecond is PagingSource.LoadResult.Page<*, *>)
        val actualSecondPage = actualSecond as PagingSource.LoadResult.Page<List<String>, Child>
        assertEquals(9, inputCalls.get())

        val actualFirstIds = actualFirstPage.data.map { (it as PostChild).data.name }.toSet()
        val actualSecondIds = actualSecondPage.data.map { (it as PostChild).data.name }.toSet()
        assertTrue(actualFirstIds.intersect(actualSecondIds).isEmpty())
    }

    @Test
    fun `home hot excludes pinned posts`() = runTest {
        val inputPosts: Map<String, List<PostData>> =
            mapOf(
                "a" to
                    listOf(
                        postData("pinned", isStickied = true),
                        postData("a_recent"),
                    ),
                "b" to listOf(postData("b_recent")),
            )
        val mockSource: BaseRedditSource = sourceWithPosts(inputPosts)
        val inputDataSource =
            SmartPostListDataSource(
                mockSource,
                listOf("a", "b"),
                Sorting(Sort.HOT),
                Dispatchers.Default,
                UnconfinedTestDispatcher(testScheduler),
                excludePinnedPosts = true,
            )

        val actualResult =
            inputDataSource.load(
                PagingSource.LoadParams.Refresh<List<String>>(null, 25, false),
            )

        assertTrue(actualResult is PagingSource.LoadResult.Page<*, *>)
        val actualPage = actualResult as PagingSource.LoadResult.Page<List<String>, Child>
        assertEquals(
            setOf("a_recent", "b_recent"),
            actualPage.data.map { (it as PostChild).data.name }.toSet(),
        )
    }

    @Test
    fun `single subscription home hot excludes pinned posts`() = runTest {
        val inputPosts: List<PostData> =
            listOf(
                postData("pinned", isStickied = true),
                postData("recent"),
            )
        val mockSource: BaseRedditSource = sourceWithPosts(mapOf("a" to inputPosts))
        val inputDataSource =
            SmartPostListDataSource(
                mockSource,
                listOf("a"),
                Sorting(Sort.HOT),
                Dispatchers.Default,
                UnconfinedTestDispatcher(testScheduler),
                excludePinnedPosts = true,
            )

        val actualResult =
            inputDataSource.load(
                PagingSource.LoadParams.Refresh<List<String>>(null, 25, false),
            )

        assertTrue(actualResult is PagingSource.LoadResult.Page<*, *>)
        val actualPage = actualResult as PagingSource.LoadResult.Page<List<String>, Child>
        assertEquals(
            listOf("recent"),
            actualPage.data.map { (it as PostChild).data.name },
        )
    }

    @Test
    fun `subreddit hot keeps pinned posts`() = runTest {
        val inputPosts: List<PostData> =
            listOf(
                postData("pinned", isStickied = true),
                postData("recent"),
            )
        val mockSource: BaseRedditSource = sourceWithPosts(mapOf("a" to inputPosts))
        val inputDataSource =
            SmartPostListDataSource(
                mockSource,
                listOf("a"),
                Sorting(Sort.HOT),
                Dispatchers.Default,
                UnconfinedTestDispatcher(testScheduler),
            )

        val actualResult =
            inputDataSource.load(
                PagingSource.LoadParams.Refresh<List<String>>(null, 25, false),
            )

        assertTrue(actualResult is PagingSource.LoadResult.Page<*, *>)
        val actualPage = actualResult as PagingSource.LoadResult.Page<List<String>, Child>
        assertEquals(
            setOf("pinned", "recent"),
            actualPage.data.map { (it as PostChild).data.name }.toSet(),
        )
    }

    @Test
    fun `home hot ranks recent active posts above stale top posts`() = runTest {
        val inputNow: Long = 100 * HOUR
        val inputPosts: Map<String, List<PostData>> =
            mapOf(
                "slow" to
                    listOf(
                        postData("slow_stale", score = 50, comments = 10, created = inputNow - 72 * HOUR),
                        postData("slow_recent", score = 40, comments = 10, created = inputNow - 1 * HOUR),
                    ),
                "busy" to
                    listOf(
                        postData("busy_recent", score = 400, comments = 100, created = inputNow - 2 * HOUR),
                        postData("busy_old", score = 500, comments = 100, created = inputNow - 30 * HOUR),
                    ),
            )

        val actualNames: List<String> = loadNames(inputPosts, Sorting(Sort.HOT), inputNow)

        assertEquals(
            listOf("slow_recent", "busy_recent", "busy_old", "slow_stale"),
            actualNames,
        )
    }

    @Test
    fun `home hot does not bury small subreddits`() = runTest {
        val inputNow: Long = 100 * HOUR
        val inputPosts: Map<String, List<PostData>> =
            mapOf(
                "small" to
                    listOf(
                        postData("small_hit", score = 60, comments = 20, created = inputNow - 3 * HOUR),
                        postData("small_avg", score = 10, comments = 2, created = inputNow - 3 * HOUR),
                    ),
                "huge" to
                    listOf(
                        postData("huge_avg", score = 5000, comments = 500, created = inputNow - 3 * HOUR),
                        postData("huge_avg2", score = 5000, comments = 500, created = inputNow - 3 * HOUR),
                    ),
            )

        val actualNames: List<String> = loadNames(inputPosts, Sorting(Sort.HOT), inputNow)

        assertEquals("small_hit", actualNames.first())
    }

    @Test
    fun `subreddit hot keeps source order`() = runTest {
        val inputNow: Long = 100 * HOUR
        val inputPosts: Map<String, List<PostData>> =
            mapOf(
                "a" to
                    listOf(
                        postData("first", score = 1, created = inputNow - 72 * HOUR),
                        postData("second", score = 1000, created = inputNow),
                    ),
            )

        val actualNames: List<String> = loadNames(inputPosts, Sorting(Sort.HOT), inputNow)

        assertEquals(listOf("first", "second"), actualNames)
    }

    private suspend fun kotlinx.coroutines.test.TestScope.loadNames(
        postsBySubreddit: Map<String, List<PostData>>,
        sorting: Sorting,
        now: Long,
    ): List<String> {
        val inputDataSource =
            SmartPostListDataSource(
                sourceWithPosts(postsBySubreddit),
                postsBySubreddit.keys.toList(),
                sorting,
                Dispatchers.Default,
                UnconfinedTestDispatcher(testScheduler),
                nowSeconds = { now },
            )
        val actualResult =
            inputDataSource.load(
                PagingSource.LoadParams.Refresh<List<String>>(null, 25, false),
            )
        assertTrue(actualResult is PagingSource.LoadResult.Page<*, *>)
        val actualPage = actualResult as PagingSource.LoadResult.Page<List<String>, Child>
        return actualPage.data.map { (it as PostChild).data.name }
    }

    private fun sourceWithPosts(postsBySubreddit: Map<String, List<PostData>>): BaseRedditSource =
        object : BaseRedditSource by unimplementedSource() {
            override suspend fun getSubreddit(
                subreddit: String,
                sort: Sort,
                timeSorting: TimeSorting?,
                after: String?,
            ): Listing {
                val posts: List<PostData> = postsBySubreddit.getValue(subreddit)
                return Listing(
                    "Listing",
                    ListingData(null, posts.size, posts.map { PostChild(it) }, null, null),
                )
            }
        }

    @Test
    fun `restricted subreddits are skipped and reported`() = runTest {
        val mockSource: BaseRedditSource =
            object : BaseRedditSource by unimplementedSource() {
                override suspend fun getSubreddit(
                    subreddit: String,
                    sort: Sort,
                    timeSorting: TimeSorting?,
                    after: String?,
                ): Listing {
                    if (subreddit == "mead") throw LoginRequiredContentException("mead")
                    return Listing("Listing", ListingData(null, 1, listOf(PostChild(postData("coffee_post"))), "c1", null))
                }
            }
        val actualReports: MutableList<RestrictedContent> = mutableListOf()
        val inputDataSource: SmartPostListDataSource =
            SmartPostListDataSource(
                mockSource,
                listOf("Coffee", "mead"),
                Sorting(Sort.NEW),
                Dispatchers.Default,
                UnconfinedTestDispatcher(testScheduler),
                onRestricted = { content: RestrictedContent -> actualReports += content },
            )
        val expectedReports: List<RestrictedContent> = listOf(RestrictedContent(listOf("mead"), false))

        val actualResult = inputDataSource.load(PagingSource.LoadParams.Refresh<List<String>>(null, 25, false))

        val actualPage = actualResult as PagingSource.LoadResult.Page<List<String>, Child>
        assertEquals(listOf("coffee_post"), actualPage.data.map { (it as PostChild).data.name })
        assertEquals(listOf("c1", ""), actualPage.nextKey)
        assertEquals(expectedReports, actualReports)
    }

    @Test
    fun `a failing subreddit is skipped`() = runTest {
        val mockSource: BaseRedditSource =
            object : BaseRedditSource by unimplementedSource() {
                override suspend fun getSubreddit(
                    subreddit: String,
                    sort: Sort,
                    timeSorting: TimeSorting?,
                    after: String?,
                ): Listing {
                    if (subreddit == "broken") throw IOException("Malformed GraphQL response")
                    return Listing("Listing", ListingData(null, 1, listOf(PostChild(postData("ok_post"))), "c1", null))
                }
            }
        val inputDataSource: SmartPostListDataSource =
            SmartPostListDataSource(
                mockSource,
                listOf("ok", "broken"),
                Sorting(Sort.NEW),
                Dispatchers.Default,
                UnconfinedTestDispatcher(testScheduler),
            )

        val actualResult = inputDataSource.load(PagingSource.LoadParams.Refresh<List<String>>(null, 25, false))

        val actualPage = actualResult as PagingSource.LoadResult.Page<List<String>, Child>
        assertEquals(listOf("ok_post"), actualPage.data.map { (it as PostChild).data.name })
        assertEquals(listOf("c1", ""), actualPage.nextKey)
    }

    @Test
    fun `an all failing feed fails with the error`() = runTest {
        val mockSource: BaseRedditSource =
            object : BaseRedditSource by unimplementedSource() {
                override suspend fun getSubreddit(
                    subreddit: String,
                    sort: Sort,
                    timeSorting: TimeSorting?,
                    after: String?,
                ): Listing = throw IOException("offline")
            }
        val inputDataSource: SmartPostListDataSource =
            SmartPostListDataSource(
                mockSource,
                listOf("a", "b"),
                Sorting(Sort.HOT),
                Dispatchers.Default,
                UnconfinedTestDispatcher(testScheduler),
            )

        val actualResult = inputDataSource.load(PagingSource.LoadParams.Refresh<List<String>>(null, 25, false))

        assertTrue((actualResult as PagingSource.LoadResult.Error).throwable is IOException)
    }

    @Test
    fun `an all restricted feed fails with the restriction`() = runTest {
        val mockSource: BaseRedditSource =
            object : BaseRedditSource by unimplementedSource() {
                override suspend fun getSubreddit(
                    subreddit: String,
                    sort: Sort,
                    timeSorting: TimeSorting?,
                    after: String?,
                ): Listing = throw LoginRequiredContentException(subreddit)
            }
        val inputDataSource: SmartPostListDataSource =
            SmartPostListDataSource(
                mockSource,
                listOf("mead", "wine"),
                Sorting(Sort.HOT),
                Dispatchers.Default,
                UnconfinedTestDispatcher(testScheduler),
            )

        val actualResult = inputDataSource.load(PagingSource.LoadParams.Refresh<List<String>>(null, 25, false))

        assertTrue((actualResult as PagingSource.LoadResult.Error).throwable is LoginRequiredContentException)
    }

    private fun unimplementedSource(): BaseRedditSource =
        object : BaseRedditSource {
            override suspend fun getSubreddit(
                subreddit: String,
                sort: Sort,
                timeSorting: TimeSorting?,
                after: String?,
            ): Listing = unsupported()

            override suspend fun getSubredditInfo(subreddit: String): Child = unsupported()

            override suspend fun searchInSubreddit(
                subreddit: String,
                query: String,
                sort: Sort?,
                timeSorting: TimeSorting?,
                after: String?,
            ): Listing = unsupported()

            override suspend fun getPost(
                permalink: String,
                limit: Int?,
                sort: Sort,
            ): List<Listing> = unsupported()

            override suspend fun getMoreChildren(
                cursor: String,
                linkId: String,
                sortType: String,
            ): MoreChildren = unsupported()

            override suspend fun getUserInfo(user: String): Child = unsupported()

            override suspend fun getUserPosts(
                user: String,
                sort: Sort,
                timeSorting: TimeSorting?,
                after: String?,
            ): Listing = unsupported()

            override suspend fun getUserComments(
                user: String,
                sort: Sort,
                timeSorting: TimeSorting?,
                after: String?,
            ): Listing = unsupported()

            override suspend fun searchPost(
                query: String,
                sort: Sort?,
                timeSorting: TimeSorting?,
                after: String?,
            ): Listing = unsupported()

            override suspend fun searchUser(
                query: String,
                sort: Sort?,
                timeSorting: TimeSorting?,
                after: String?,
            ): Listing = unsupported()

            override suspend fun searchSubreddit(
                query: String,
                sort: Sort?,
                timeSorting: TimeSorting?,
                after: String?,
            ): Listing = unsupported()
        }

    private fun unsupported(): Nothing = throw UnsupportedOperationException()

    private companion object {
        const val HOUR: Long = 3600
    }

    private fun postData(
        id: String,
        isStickied: Boolean = false,
        score: Int = 0,
        comments: Int = 0,
        created: Long = 0,
    ): PostData =
        PostData(
            subreddit = "subreddit",
            linkFlairRichText = emptyList(),
            authorFlairRichText = null,
            title = id,
            prefixedSubreddit = "r/subreddit",
            name = id,
            ratio = null,
            totalAwards = 0,
            isOC = false,
            flair = null,
            authorFlair = null,
            galleryData = null,
            score = score,
            hint = null,
            isSelf = false,
            crossposts = null,
            domain = "example.com",
            selfTextHtml = null,
            suggestedSort = null,
            isArchived = false,
            isOver18 = false,
            mediaPreview = null,
            awardings = emptyList(),
            isSpoiler = false,
            isLocked = false,
            distinguished = null,
            author = "author",
            commentsNumber = comments,
            permalink = "/r/subreddit/comments/$id",
            isStickied = isStickied,
            url = "https://example.com/$id",
            created = created,
            media = null,
            mediaMetadata = null,
            isRedditGallery = null,
            isVideo = false,
        )
}
