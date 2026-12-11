package com.cosmos.unreddit.data.remote.datasource

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.cosmos.unreddit.data.model.Sort
import com.cosmos.unreddit.data.model.Sorting
import com.cosmos.unreddit.data.remote.api.reddit.LoginRequiredContentException
import com.cosmos.unreddit.data.remote.api.reddit.RestrictedContent
import com.cosmos.unreddit.data.remote.api.reddit.model.Child
import com.cosmos.unreddit.data.remote.api.reddit.model.Listing
import com.cosmos.unreddit.data.remote.api.reddit.model.PostChild
import com.cosmos.unreddit.data.remote.api.reddit.model.PostData
import com.cosmos.unreddit.data.remote.api.reddit.source.BaseRedditSource
import com.cosmos.unreddit.util.extension.interlace
import com.squareup.moshi.JsonDataException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.IOException
import kotlin.math.pow

class SmartPostListDataSource(
    private val source: BaseRedditSource,
    private val query: List<String>,
    private val sorting: Sorting,
    private val defaultDispatcher: CoroutineDispatcher,
    @Suppress("UNUSED_PARAMETER") mainImmediateDispatcher: CoroutineDispatcher,
    private val excludePinnedPosts: Boolean = false,
    private val nowSeconds: () -> Long = { System.currentTimeMillis() / 1000 },
    private val onRestricted: (RestrictedContent) -> Unit = {},
) : PagingSource<List<String>, Child>() {

    override val keyReuseSupported: Boolean = true

    override suspend fun load(params: LoadParams<List<String>>): LoadResult<List<String>, Child> {
        return try {
            loadPage(params)
        } catch (exception: IOException) {
            LoadResult.Error(exception)
        } catch (exception: HttpException) {
            LoadResult.Error(exception)
        } catch (exception: JsonDataException) {
            LoadResult.Error(exception)
        }
    }

    override fun getRefreshKey(state: PagingState<List<String>, Child>): List<String>? {
        return state.anchorPosition?.let { anchorPosition ->
            state.closestPageToPosition(anchorPosition)?.prevKey
        }
    }

    private suspend fun loadPage(
        params: LoadParams<List<String>>
    ): LoadResult<List<String>, Child> {
        val key = params.key
        val activeIndexes = if (key == null) {
            query.indices.toList()
        } else {
            key.indices.filter { key[it].isNotBlank() }
        }

        if (activeIndexes.isEmpty()) {
            return LoadResult.Page(emptyList(), null, null)
        }

        val semaphore = Semaphore(MAX_CONCURRENT_REQUESTS)
        val results: List<Pair<Int, Result<Listing>>> = coroutineScope {
            activeIndexes
                .map { index ->
                    async(defaultDispatcher) {
                        index to semaphore.withPermit { fetchSubreddit(index, key) }
                    }
                }
                .awaitAll()
        }
        val restrictions: List<LoginRequiredContentException> =
            results.mapNotNull { (_, result: Result<Listing>) -> result.exceptionOrNull() as? LoginRequiredContentException }
        val responses: Map<Int, Listing> =
            results.mapNotNull { (index: Int, result: Result<Listing>) -> result.getOrNull()?.let { index to it } }.toMap()
        if (restrictions.isNotEmpty()) {
            onRestricted(RestrictedContent(restrictions.map { it.target }, restrictions.any { it.isLoggedIn }))
        }
        if (responses.isEmpty()) {
            throw restrictions.firstOrNull() ?: results.firstNotNullOf { (_, result: Result<Listing>) -> result.exceptionOrNull() }
        }

        val data = withContext(defaultDispatcher) {
            query.indices
                .mapNotNull { responses[it]?.data?.children }
                .sort(sorting)
                .filterNot { child -> excludePinnedPosts && (child as PostChild).data.isStickied }
                .distinctBy { (it as PostChild).data.name }
        }

        val nextKey = query.indices
            .map { responses[it]?.data?.after ?: "" }
            .takeIf { slots -> slots.any { it.isNotBlank() } }

        return LoadResult.Page(data, null, nextKey)
    }

    private suspend fun fetchSubreddit(index: Int, key: List<String>?): Result<Listing> =
        try {
            Result.success(
                source.getSubreddit(query[index], sorting.generalSorting, sorting.timeSorting, key?.getOrNull(index)),
            )
        } catch (exception: LoginRequiredContentException) {
            Result.failure(exception)
        } catch (exception: IOException) {
            Result.failure(exception)
        } catch (exception: HttpException) {
            Result.failure(exception)
        } catch (exception: JsonDataException) {
            Result.failure(exception)
        }

    private fun List<List<Child>>.sort(sorting: Sorting): List<Child> {
        return when (sorting.generalSorting) {
            // If sorting is set to NEW, simply flatten the lists and sort the posts by date
            Sort.NEW -> flatten().sortedByDescending { (it as PostChild).data.created }
            // If sorting is set to TOP, simply flatten the lists and sort the posts by score
            Sort.TOP -> flatten().sortedByDescending { (it as PostChild).data.score }
            Sort.HOT -> if (size > 1) sortByTrending(nowSeconds()) else interlace()
            // For all the other sorting methods, interlace the lists to have a consistent result
            // [['a', 'b', 'c'], ['e', 'f', 'g'], ['h', 'i']] ==> ['a', 'e', 'h', 'b', 'f', 'i', 'c', 'g']
            else -> interlace()
        }
    }

    // Activity is normalized by each subreddit's median so small communities can compete,
    // then decayed by age so engagement per hour outweighs accumulated engagement.
    private fun List<List<Child>>.sortByTrending(now: Long): List<Child> {
        return flatMap { children ->
            val posts = children.map { (it as PostChild).data }
            val baseline = posts.map { it.activity() }.median().coerceAtLeast(1.0)
            children.zip(posts) { child, post ->
                val ageHours = (now - post.created).coerceAtLeast(0) / SECONDS_PER_HOUR
                val trending = (post.activity() / baseline) / (ageHours + AGE_OFFSET_HOURS).pow(GRAVITY)
                child to trending
            }
        }
            .sortedByDescending { it.second }
            .map { it.first }
    }

    private fun PostData.activity(): Double =
        score.coerceAtLeast(0) + COMMENT_WEIGHT * commentsNumber.coerceAtLeast(0)

    private fun List<Double>.median(): Double {
        if (isEmpty()) return 0.0
        val sorted = sorted()
        val middle = sorted.size / 2
        return if (sorted.size % 2 == 0) (sorted[middle - 1] + sorted[middle]) / 2 else sorted[middle]
    }

    companion object {
        private const val MAX_CONCURRENT_REQUESTS = 4
        private const val COMMENT_WEIGHT = 2.0
        private const val SECONDS_PER_HOUR = 3600.0
        private const val AGE_OFFSET_HOURS = 2.0
        private const val GRAVITY = 1.2
    }
}
