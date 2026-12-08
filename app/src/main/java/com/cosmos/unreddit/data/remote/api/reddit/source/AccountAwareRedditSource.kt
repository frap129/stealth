package com.cosmos.unreddit.data.remote.api.reddit.source

import com.cosmos.unreddit.data.local.account.AccountStatus
import com.cosmos.unreddit.data.model.Sort
import com.cosmos.unreddit.data.model.TimeSorting
import com.cosmos.unreddit.data.remote.api.reddit.LoginRequiredContentException
import com.cosmos.unreddit.data.remote.api.reddit.PostUnavailableException
import com.cosmos.unreddit.data.remote.api.reddit.RedditSearchApi
import com.cosmos.unreddit.data.remote.api.reddit.model.Child
import com.cosmos.unreddit.data.remote.api.reddit.model.Listing
import com.cosmos.unreddit.data.remote.api.reddit.model.MoreChildren
import com.cosmos.unreddit.data.remote.api.reddit.model.PostChild
import com.cosmos.unreddit.di.NetworkModule.UserRedditSource
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Anonymous GraphQL first. Falls back to the logged-in user's session only when Reddit restricts content for the
 * anonymous session, and routes post/community search through REST when logged in, because anonymous GraphQL search
 * drops NSFW results.
 */
@Singleton
class AccountAwareRedditSource
    @Inject
    constructor(
        private val graphQlSource: RedditSource,
        @UserRedditSource private val userGraphQlSource: RedditSource,
        private val searchApi: RedditSearchApi,
        private val accountStatus: AccountStatus,
    ) : BaseRedditSource by graphQlSource {
        private val userRoutedSubreddits: MutableSet<String> = ConcurrentHashMap.newKeySet()
        private val userRoutedPosts: MutableSet<String> = ConcurrentHashMap.newKeySet()

        override suspend fun getSubreddit(
            subreddit: String,
            sort: Sort,
            timeSorting: TimeSorting?,
            after: String?,
        ): Listing =
            withSubredditFallback(subreddit) { source: BaseRedditSource ->
                source.getSubreddit(subreddit, sort, timeSorting, after)
            }

        override suspend fun getSubredditInfo(subreddit: String): Child =
            withSubredditFallback(subreddit) { source: BaseRedditSource -> source.getSubredditInfo(subreddit) }

        override suspend fun getPost(
            permalink: String,
            limit: Int?,
            sort: Sort,
        ): List<Listing> {
            try {
                return graphQlSource.getPost(permalink, limit, sort)
            } catch (exception: PostUnavailableException) {
                if (!accountStatus.isLoggedIn()) throw LoginRequiredContentException(permalink)
            }
            val listings: List<Listing> =
                try {
                    userGraphQlSource.getPost(permalink, limit, sort)
                } catch (exception: PostUnavailableException) {
                    throw LoginRequiredContentException(permalink, isLoggedIn = true)
                }
            listings.firstOrNull()?.data?.children?.firstNotNullOfOrNull { child: Child -> child as? PostChild }
                ?.let { post: PostChild -> userRoutedPosts += post.data.name.removePrefix(POST_ID_PREFIX) }
            return listings
        }

        override suspend fun getMoreChildren(
            cursor: String,
            linkId: String,
            sortType: String,
        ): MoreChildren {
            val isUserRouted: Boolean = linkId.removePrefix(POST_ID_PREFIX) in userRoutedPosts
            val source: BaseRedditSource =
                if (isUserRouted && accountStatus.isLoggedIn()) userGraphQlSource else graphQlSource
            return source.getMoreChildren(cursor, linkId, sortType)
        }
        override suspend fun searchPost(
            query: String,
            sort: Sort?,
            timeSorting: TimeSorting?,
            after: String?,
        ): Listing =
            if (accountStatus.isLoggedIn()) {
                searchApi.searchPost(query, sort.toRestSearchSort(), timeSorting?.type, after)
            } else {
                graphQlSource.searchPost(query, sort, timeSorting, after)
            }

        override suspend fun searchInSubreddit(
            subreddit: String,
            query: String,
            sort: Sort?,
            timeSorting: TimeSorting?,
            after: String?,
        ): Listing =
            if (accountStatus.isLoggedIn()) {
                searchApi.searchInSubreddit(subreddit, query, sort.toRestSearchSort(), timeSorting?.type, after)
            } else {
                graphQlSource.searchInSubreddit(subreddit, query, sort, timeSorting, after)
            }

        override suspend fun searchSubreddit(
            query: String,
            sort: Sort?,
            timeSorting: TimeSorting?,
            after: String?,
        ): Listing =
            if (accountStatus.isLoggedIn()) {
                searchApi.searchSubreddit(query, sort.toRestSearchSort(), timeSorting?.type, after)
            } else {
                graphQlSource.searchSubreddit(query, sort, timeSorting, after)
            }

        private suspend fun <T> withSubredditFallback(
            subreddit: String,
            request: suspend (BaseRedditSource) -> T,
        ): T {
            val key: String = subreddit.lowercase(Locale.ROOT)
            if (key !in userRoutedSubreddits || !accountStatus.isLoggedIn()) {
                try {
                    return request(graphQlSource)
                } catch (exception: LoginRequiredContentException) {
                    if (!accountStatus.isLoggedIn()) throw exception
                    userRoutedSubreddits += key
                }
            }
            return try {
                request(userGraphQlSource)
            } catch (exception: LoginRequiredContentException) {
                throw LoginRequiredContentException(subreddit, isLoggedIn = true)
            }
        }

        private fun Sort?.toRestSearchSort(): String? = this?.takeIf { sort: Sort -> sort in REST_SEARCH_SORTS }?.type

        private companion object {
            private const val POST_ID_PREFIX: String = "t3_"
            private val REST_SEARCH_SORTS: Set<Sort> =
                setOf(Sort.RELEVANCE, Sort.HOT, Sort.NEW, Sort.TOP, Sort.COMMENTS)
        }
    }
