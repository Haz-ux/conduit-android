package io.github.hasid111.conduit.ui.screens

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.webkit.WebView
import android.webkit.WebViewClient
import io.github.hasid111.conduit.data.network.HermesAuthClient
import io.github.hasid111.conduit.data.network.OAuthConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Activity that hosts a WebView for OAuth / OIDC authentication.
 *
 * Loads the authorization URL, lets the user authenticate, intercepts the
 * redirect URI to capture the authorization code, then returns it to the
 * caller via setResult().
 */
class OAuthWebViewActivity : Activity() {

    private lateinit var config: OAuthConfig

    /** Job for the in-flight OAuth token exchange, cancelled on destroy. */
    private var exchangeJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        config = intent.getSerializableExtra("oauth_config") as OAuthConfig
            ?: throw IllegalArgumentException("OAuthConfig not provided")

        val webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
                    if (url.startsWith(config.redirectUri)) {
                        val code = extractAuthCode(url, config.redirectUri)
                        if (code.isNotBlank()) {
                            // Track the Job so it can be cancelled if the Activity is destroyed.
                            exchangeJob = CoroutineScope(Dispatchers.IO).launch {
                                exchangeCode(code)
                            }
                        } else {
                            setResultAndFinish(Activity.RESULT_CANCELED, "No authorization code in redirect URI")
                        }
                        return true
                    }
                    return false
                }

                override fun onReceivedError(view: WebView, requestCode: Int, description: String, failingUrl: String) {
                    setResultAndFinish(Activity.RESULT_CANCELED, "WebView error ($failingUrl): $description")
                }
            }

            loadUrl(buildAuthorizationUrl(config))
        }

        setContentView(webView)
    }

    override fun onDestroy() {
        super.onDestroy()
        exchangeJob?.cancel()
    }

    private suspend fun exchangeCode(code: String) = withContext(Dispatchers.IO) {
        try {
            val authClient = HermesAuthClient()
            val token = authClient.loginWithOAuth(config, code)
            val resultIntent = Intent().apply {
                putExtra("auth_code", code)
                putExtra("access_token", token)
            }
            setResult(Activity.RESULT_OK, resultIntent)
            finish()
        } catch (e: Exception) {
            setResultAndFinish(Activity.RESULT_CANCELED, e.message ?: "OAuth login failed")
        }
    }

    private fun setResultAndFinish(resultCode: Int, errorMessage: String?) {
        val resultIntent = Intent().apply {
            putExtra("oauth_error", errorMessage)
        }
        setResult(resultCode, resultIntent)
        finish()
    }

    private fun buildAuthorizationUrl(config: OAuthConfig): String {
        val params = mutableListOf<String>()
        params.add("response_type=code")
        params.add("client_id=${java.net.URLEncoder.encode(config.clientId, "UTF-8")}")
        params.add("redirect_uri=${java.net.URLEncoder.encode(config.redirectUri, "UTF-8")}")
        if (config.scopes.isNotEmpty()) {
            params.add("scope=${config.scopes.joinToString(" ")}")
        }
        params.add("state=conduit_oauth_${System.currentTimeMillis()}")
        return config.authorizationUrl + if (config.authorizationUrl.contains("?")) "&" else "?" + params.joinToString("&")
    }

    private fun extractAuthCode(url: String, redirectUri: String): String {
        try {
            val uri = android.net.Uri.parse(url)
            return uri.getQueryParameter("code") ?: ""
        } catch (e: Exception) {
            return ""
        }
    }
}
