package com.cosmos.unreddit.ui.redditlogin

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.navigation.fragment.findNavController
import com.cosmos.unreddit.R
import com.cosmos.unreddit.databinding.FragmentRedditLoginBinding
import com.cosmos.unreddit.util.extension.applyWindowInsets
import com.cosmos.unreddit.util.extension.launchRepeat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream

@AndroidEntryPoint
class RedditLoginFragment : Fragment() {
    private var _binding: FragmentRedditLoginBinding? = null
    private val binding: FragmentRedditLoginBinding get() = _binding!!
    private val viewModel: RedditLoginViewModel by viewModels()
    private var failureDialog: AlertDialog? = null
    private var isLoginFinished: Boolean = false

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentRedditLoginBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        view.applyWindowInsets(bottom = false)
        binding.appBar.backCard.setOnClickListener { findNavController().navigateUp() }
        initWebView()
        bindViewModel()
        clearWebSession { _binding?.webView?.loadUrl(LOGIN_URL) }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun initWebView() {
        CookieManager.getInstance().setAcceptCookie(true)
        binding.webView.settings.javaScriptEnabled = true
        binding.webView.settings.domStorageEnabled = true
        binding.webView.settings.userAgentString =
            binding.webView.settings.userAgentString.replace(WEBVIEW_USER_AGENT_MARKER, "")
        binding.webView.webViewClient = LoginWebViewClient()
    }

    private fun bindViewModel() {
        launchRepeat(Lifecycle.State.STARTED) {
            launch { viewModel.uiState.collect { state: RedditLoginUiState -> render(state) } }
        }
    }

    private fun render(state: RedditLoginUiState) {
        binding.progress.isVisible = state == RedditLoginUiState.Verifying
        binding.webView.isInvisible = state != RedditLoginUiState.Browsing
        if (state != RedditLoginUiState.Browsing) binding.webView.stopLoading()
        when (state) {
            RedditLoginUiState.Browsing, RedditLoginUiState.Verifying -> Unit
            is RedditLoginUiState.LoggedIn -> finishLogin(state)
            is RedditLoginUiState.Failed -> showFailure(state)
        }
    }

    private fun finishLogin(state: RedditLoginUiState.LoggedIn) {
        if (isLoginFinished) return
        isLoginFinished = true
        clearWebSession()
        Toast.makeText(requireContext(), getString(R.string.reddit_login_success, state.account.username), Toast.LENGTH_SHORT).show()
        findNavController().navigateUp()
    }

    private fun showFailure(state: RedditLoginUiState.Failed) {
        if (failureDialog?.isShowing == true) return
        clearWebSession()
        val messageResource: Int =
            if (state.isSessionRejected) {
                R.string.dialog_reddit_login_failed_rejected_body
            } else {
                R.string.dialog_reddit_login_failed_network_body
            }
        failureDialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.dialog_reddit_login_failed_title)
            .setMessage(messageResource)
            .setPositiveButton(R.string.dialog_reddit_login_retry) { _, _ ->
                viewModel.retry()
                clearWebSession { _binding?.webView?.loadUrl(LOGIN_URL) }
            }
            .setNegativeButton(R.string.dialog_cancel) { _, _ -> findNavController().navigateUp() }
            .setCancelable(false)
            .show()
    }

    private fun clearWebSession(onCleared: () -> Unit = {}) {
        WebStorage.getInstance().deleteAllData()
        CookieManager.getInstance().removeAllCookies {
            CookieManager.getInstance().flush()
            onCleared()
        }
    }

    private fun readRedditCookies(): String? = CookieManager.getInstance().getCookie(REDDIT_ORIGIN)

    override fun onDestroyView() {
        failureDialog?.dismiss()
        failureDialog = null
        isLoginFinished = false
        viewModel.resetLogin()
        clearWebSession()
        destroyWebView(binding.webView)
        _binding = null
        super.onDestroyView()
    }

    private fun destroyWebView(webView: WebView) {
        webView.stopLoading()
        (webView.parent as? ViewGroup)?.removeView(webView)
        webView.destroy()
    }

    private inner class LoginWebViewClient : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
            !isHttps(request.url)

        @Deprecated("Used by API 23, which does not call the WebResourceRequest overload")
        override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean = !isHttps(Uri.parse(url))

        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
            if (request.isForMainFrame && !isHttps(request.url)) blockedResponse() else null

        private fun blockedResponse(): WebResourceResponse =
            WebResourceResponse(BLOCKED_MIME_TYPE, BLOCKED_ENCODING, ByteArrayInputStream(ByteArray(0)))

        private fun isHttps(uri: Uri): Boolean = uri.scheme == HTTPS_SCHEME

        override fun onPageFinished(view: WebView, url: String) {
            viewModel.onCookiesChanged(readRedditCookies())
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
            viewModel.onCookiesChanged(readRedditCookies())
        }
    }

    private companion object {
        private const val LOGIN_URL: String = "https://www.reddit.com/login/"
        private const val REDDIT_ORIGIN: String = "https://www.reddit.com"
        private const val HTTPS_SCHEME: String = "https"
        private const val BLOCKED_MIME_TYPE: String = "text/plain"
        private const val BLOCKED_ENCODING: String = "utf-8"
        private const val WEBVIEW_USER_AGENT_MARKER: String = "; wv"
    }
}
