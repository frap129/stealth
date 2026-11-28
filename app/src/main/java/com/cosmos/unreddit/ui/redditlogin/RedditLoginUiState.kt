package com.cosmos.unreddit.ui.redditlogin

import com.cosmos.unreddit.data.model.RedditAccount

sealed interface RedditLoginUiState {
    object Browsing : RedditLoginUiState

    object Verifying : RedditLoginUiState

    data class LoggedIn(val account: RedditAccount) : RedditLoginUiState

    data class Failed(val isSessionRejected: Boolean) : RedditLoginUiState
}
