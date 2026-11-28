package com.cosmos.unreddit.data.remote.api.reddit.source

import com.cosmos.unreddit.data.local.account.AccountStatus
import com.cosmos.unreddit.data.model.Sort
import com.cosmos.unreddit.data.model.TimeSorting
import com.cosmos.unreddit.data.remote.api.reddit.RedditSearchApi
import com.cosmos.unreddit.data.remote.api.reddit.model.Listing
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Routes post and community search through Reddit's REST search with the logged-in user's token,
 * because anonymous GraphQL search drops NSFW results. Everything else stays on [RedditSource].
 */
@Singleton
class AccountAwareRedditSource
    @Inject
    constructor(
        private val graphQlSource: RedditSource,
        private val searchApi: RedditSearchApi,
        private val accountStatus: AccountStatus,
    ) : BaseRedditSource by graphQlSource {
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

        private fun Sort?.toRestSearchSort(): String? = this?.takeIf { sort: Sort -> sort in REST_SEARCH_SORTS }?.type

        private companion object {
            private val REST_SEARCH_SORTS: Set<Sort> =
                setOf(Sort.RELEVANCE, Sort.HOT, Sort.NEW, Sort.TOP, Sort.COMMENTS)
        }
    }
