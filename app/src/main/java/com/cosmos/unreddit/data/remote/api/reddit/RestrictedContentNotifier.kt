package com.cosmos.unreddit.data.remote.api.reddit

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import javax.inject.Inject
import javax.inject.Singleton

data class RestrictedContent(val subreddits: List<String>, val isLoggedIn: Boolean)

@Singleton
class RestrictedContentNotifier @Inject constructor() {
    private val _restricted: Channel<RestrictedContent> = Channel(Channel.CONFLATED)
    val restricted: Flow<RestrictedContent> = _restricted.receiveAsFlow()

    fun notifyRestricted(content: RestrictedContent) {
        _restricted.trySend(content)
    }
}
