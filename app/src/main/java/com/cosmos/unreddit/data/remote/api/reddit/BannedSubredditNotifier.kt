package com.cosmos.unreddit.data.remote.api.reddit

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BannedSubredditNotifier @Inject constructor() {
    private val _banned: Channel<String> = Channel(Channel.BUFFERED)
    val banned: Flow<String> = _banned.receiveAsFlow()

    fun notifyBanned(subreddit: String) {
        _banned.trySend(subreddit)
    }
}
