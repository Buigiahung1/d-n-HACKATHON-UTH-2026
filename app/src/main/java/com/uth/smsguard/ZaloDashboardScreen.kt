package com.uth.smsguard

import android.view.View
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import org.json.JSONArray

internal data class ZaloResult(val timestamp: String, val risk: String)

@Composable
internal fun ZaloResultRows(results: List<ZaloResult>?, openZalo: () -> Unit) {
    Text("Kết quả Zalo", style = MaterialTheme.typography.titleMedium)
    if (results == null) Hint("Chưa tải được kết quả Zalo từ máy chủ.")
    else if (results.isEmpty()) Hint("Chưa có kết quả Zalo trong mục này.")
    results.orEmpty().take(20).forEach { result ->
        val label = when (result.risk) {
            "HIGH" -> "Cảnh báo lừa đảo"
            "CAUTION" -> "Cần xác minh"
            "NO_SIGNAL" -> "Chưa thấy dấu hiệu"
            else -> "Chưa đủ dữ liệu"
        }
        MenuRow(label, result.timestamp, R.drawable.uth_shield, openZalo)
    }
}

@Composable
internal fun ZaloDashboardScreen(
    origin: ZaloDashboardOrigin,
    visible: Boolean,
    showBots: Boolean,
    showRecoverySettings: Boolean,
    logoutRequest: Int,
    onAccountChanged: (Boolean) -> Unit,
    onLogoutFailed: () -> Unit,
    onResults: (List<ZaloResult>?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var failed by remember { mutableStateOf(false) }
    var view by remember { mutableStateOf<WebView?>(null) }
    val accountChanged by rememberUpdatedState(onAccountChanged)
    val logoutFailed by rememberUpdatedState(onLogoutFailed)
    val updateResults by rememberUpdatedState(onResults)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(view, lifecycle) {
        val browser = view ?: return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var polls = 0
            while (true) {
                if (origin.allows(browser.url.orEmpty())) {
                    if (polls++ % 30 == 0) {
                        browser.evaluateJavascript("window.uthAndroidAccount?.refresh(); window.uthAndroidAccount?.refreshResults(); null", null)
                    }
                    browser.evaluateJavascript("window.uthAndroidAccount?.results()") { value ->
                        updateResults(runCatching {
                            val results = JSONArray(value)
                            (0 until results.length()).map { index ->
                                val row = results.getJSONObject(index)
                                ZaloResult(row.getString("created_at"), row.getString("risk"))
                            }.sortedByDescending { it.timestamp }
                        }.getOrNull())
                    }
                    browser.evaluateJavascript("window.uthAndroidAccount?.status()") { value ->
                        when (value) {
                            "\"signed-in\"" -> accountChanged(true)
                            "\"signed-out\"" -> accountChanged(false)
                            "\"logout-failed\"" -> logoutFailed()
                        }
                    }
                }
                delay(1000)
            }
        }
    }
    LaunchedEffect(showBots) {
        if (showBots) view?.evaluateJavascript("window.uthAndroidAccount?.openBots(); null", null)
    }
    LaunchedEffect(showRecoverySettings) {
        if (showRecoverySettings) view?.evaluateJavascript("window.uthAndroidAccount?.openRecoverySettings(); null", null)
    }
    LaunchedEffect(logoutRequest) {
        if (logoutRequest > 0) {
            val browser = view
            if (browser != null && origin.allows(browser.url.orEmpty())) {
                browser.evaluateJavascript("window.uthAndroidAccount?.signOut(); null", null)
            } else {
                logoutFailed()
            }
        }
    }
    Column(modifier) {
        if (visible && failed) {
            Text(
                "Không kết nối được máy chủ bot Zalo. Kiểm tra máy chủ rồi thử lại.",
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                color = MaterialTheme.colorScheme.error,
            )
            TextButton(onClick = {
                failed = false
                view?.loadUrl(origin.botsUrl)
            }) { Text("Thử lại") }
        }
        AndroidView(
            modifier = Modifier.weight(1f).fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                            !origin.allows(request.url.toString())

                        override fun onReceivedError(
                            view: WebView,
                            request: WebResourceRequest,
                            error: WebResourceError,
                        ) {
                            if (request.isForMainFrame) failed = true
                        }

                        override fun onReceivedHttpError(
                            view: WebView,
                            request: WebResourceRequest,
                            errorResponse: WebResourceResponse,
                        ) {
                            if (request.isForMainFrame) failed = true
                        }
                    }
                    view = this
                    loadUrl(origin.botsUrl)
                }
            },
            onRelease = {
                it.stopLoading()
                it.destroy()
            },
            update = { it.visibility = if (visible) View.VISIBLE else View.GONE },
        )
    }
}
