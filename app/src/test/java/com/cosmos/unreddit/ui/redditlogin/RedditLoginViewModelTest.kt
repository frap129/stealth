package com.cosmos.unreddit.ui.redditlogin

import com.cosmos.unreddit.data.model.RedditAccount
import com.cosmos.unreddit.data.remote.api.reddit.auth.RedditLoginExpiredException
import com.cosmos.unreddit.data.remote.api.reddit.auth.RedditSessionCookie
import com.cosmos.unreddit.data.repository.RedditAccountRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class RedditLoginViewModelTest {
    private lateinit var mockRepository: RedditAccountRepository
    private lateinit var viewModel: RedditLoginViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        mockRepository = mockk()
        viewModel = RedditLoginViewModel(mockRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `ignores cookie updates without a session`() {
        viewModel.onCookiesChanged("loid=abc")
        assertEquals(RedditLoginUiState.Browsing, viewModel.uiState.value)
        coVerify(exactly = 0) { mockRepository.login(any()) }
    }

    @Test
    fun `captured session logs in`() {
        val expectedAccount: RedditAccount = RedditAccount("throwaway", isOver18 = true)
        coEvery { mockRepository.login(RedditSessionCookie("value")) } returns expectedAccount
        viewModel.onCookiesChanged("loid=abc; reddit_session=value")
        assertEquals(RedditLoginUiState.LoggedIn(expectedAccount), viewModel.uiState.value)
    }

    @Test
    fun `rejected session fails as rejected`() {
        coEvery { mockRepository.login(any()) } throws RedditLoginExpiredException()
        viewModel.onCookiesChanged("reddit_session=value")
        assertEquals(RedditLoginUiState.Failed(isSessionRejected = true), viewModel.uiState.value)
    }

    @Test
    fun `network failure fails without rejection and retry resumes browsing`() {
        coEvery { mockRepository.login(any()) } throws IOException("network")
        viewModel.onCookiesChanged("reddit_session=value")
        assertEquals(RedditLoginUiState.Failed(isSessionRejected = false), viewModel.uiState.value)
        viewModel.retry()
        assertEquals(RedditLoginUiState.Browsing, viewModel.uiState.value)
    }

    @Test
    fun `duplicate cookie callbacks during verification log in once`() {
        val inputResult: CompletableDeferred<RedditAccount> = CompletableDeferred()
        coEvery { mockRepository.login(any()) } coAnswers { inputResult.await() }
        viewModel.onCookiesChanged("reddit_session=value")
        viewModel.onCookiesChanged("reddit_session=value")
        assertEquals(RedditLoginUiState.Verifying, viewModel.uiState.value)
        coVerify(exactly = 1) { mockRepository.login(any()) }
        inputResult.complete(RedditAccount("throwaway", isOver18 = true))
    }

    @Test
    fun `http failure fails without rejection`() {
        val inputError: HttpException = HttpException(Response.error<Unit>(HTTP_FORBIDDEN, "".toResponseBody()))
        coEvery { mockRepository.login(any()) } throws inputError
        viewModel.onCookiesChanged("reddit_session=value")
        assertEquals(RedditLoginUiState.Failed(isSessionRejected = false), viewModel.uiState.value)
    }

    @Test
    fun `retry does nothing unless the login failed`() {
        val inputResult: CompletableDeferred<RedditAccount> = CompletableDeferred()
        coEvery { mockRepository.login(any()) } coAnswers { inputResult.await() }
        viewModel.retry()
        assertEquals(RedditLoginUiState.Browsing, viewModel.uiState.value)
        viewModel.onCookiesChanged("reddit_session=value")
        viewModel.retry()
        assertEquals(RedditLoginUiState.Verifying, viewModel.uiState.value)
        inputResult.complete(RedditAccount("throwaway", isOver18 = true))
    }

    @Test
    fun `reset cancels an in-flight verification and resumes browsing`() {
        val inputResult: CompletableDeferred<RedditAccount> = CompletableDeferred()
        coEvery { mockRepository.login(any()) } coAnswers { inputResult.await() }
        viewModel.onCookiesChanged("reddit_session=value")
        viewModel.resetLogin()
        inputResult.complete(RedditAccount("throwaway", isOver18 = true))
        assertEquals(RedditLoginUiState.Browsing, viewModel.uiState.value)
    }

    private companion object {
        private const val HTTP_FORBIDDEN: Int = 403
    }
}
