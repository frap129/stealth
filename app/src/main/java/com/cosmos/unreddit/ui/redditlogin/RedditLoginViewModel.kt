package com.cosmos.unreddit.ui.redditlogin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cosmos.unreddit.data.model.RedditAccount
import com.cosmos.unreddit.data.remote.api.reddit.auth.RedditLoginExpiredException
import com.cosmos.unreddit.data.remote.api.reddit.auth.RedditSessionCookie
import com.cosmos.unreddit.data.repository.RedditAccountRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

@HiltViewModel
class RedditLoginViewModel
    @Inject
    constructor(
        private val accountRepository: RedditAccountRepository,
    ) : ViewModel() {
        private val _uiState: MutableStateFlow<RedditLoginUiState> = MutableStateFlow(RedditLoginUiState.Browsing)
        val uiState: StateFlow<RedditLoginUiState> = _uiState.asStateFlow()
        private var verificationJob: Job? = null

        fun onCookiesChanged(cookieHeader: String?) {
            if (_uiState.value != RedditLoginUiState.Browsing) return
            val cookie: RedditSessionCookie = RedditSessionCookie.fromCookieHeader(cookieHeader) ?: return
            _uiState.value = RedditLoginUiState.Verifying
            verificationJob = viewModelScope.launch { _uiState.value = verify(cookie) }
        }

        fun retry() {
            if (_uiState.value is RedditLoginUiState.Failed) _uiState.value = RedditLoginUiState.Browsing
        }

        fun resetLogin() {
            verificationJob?.cancel()
            verificationJob = null
            _uiState.value = RedditLoginUiState.Browsing
        }

        private suspend fun verify(cookie: RedditSessionCookie): RedditLoginUiState =
            try {
                val account: RedditAccount = accountRepository.login(cookie)
                RedditLoginUiState.LoggedIn(account)
            } catch (exception: RedditLoginExpiredException) {
                RedditLoginUiState.Failed(isSessionRejected = true)
            } catch (exception: IOException) {
                RedditLoginUiState.Failed(isSessionRejected = false)
            } catch (exception: HttpException) {
                RedditLoginUiState.Failed(isSessionRejected = false)
            }
    }
