package com.example.ui.auth

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.features.accounts.MicrosoftAuthManager
import com.example.ui.theme.IceCyan
import com.example.ui.theme.IceMint
import com.example.ui.theme.IceSurface
import com.example.ui.theme.IceVoid

/**
 * Isolated OAuth2 sign-in sheet strictly for login.live.com to capture the
 * oauth20_desktop.srf authorization code redirect for Microsoft / Xbox Live login.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MicrosoftLoginDialog(
    onCodeCaptured: (String) -> Unit,
    onError: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var isLoading by remember { mutableStateOf(true) }
    var handledRedirect by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = IceVoid,
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Surface(color = IceSurface) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = IceMint)
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Microsoft Sign-In", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Sign in to your Xbox & Minecraft account",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close sign-in", tint = IceCyan)
                        }
                    }
                }
                if (isLoading) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = IceCyan
                    )
                }
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            CookieManager.getInstance().apply {
                                setAcceptCookie(true)
                                removeAllCookies(null)
                                flush()
                            }
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.useWideViewPort = true
                                settings.loadWithOverviewMode = true
                                webViewClient = object : WebViewClient() {
                                    private fun checkRedirect(urlStr: String?): Boolean {
                                        if (handledRedirect || urlStr.isNullOrBlank()) return false
                                        if (urlStr.startsWith(MicrosoftAuthManager.REDIRECT_URI)) {
                                            val uri = Uri.parse(urlStr)
                                            var code = uri.getQueryParameter("code")
                                            var error = uri.getQueryParameter("error")
                                            var errorDesc = uri.getQueryParameter("error_description")
                                            if (code.isNullOrBlank() && !uri.fragment.isNullOrBlank()) {
                                                val fragUri = Uri.parse("https://localhost/?${uri.fragment}")
                                                code = fragUri.getQueryParameter("code")
                                                error = error ?: fragUri.getQueryParameter("error")
                                                errorDesc = errorDesc ?: fragUri.getQueryParameter("error_description")
                                            }
                                            handledRedirect = true
                                            when {
                                                !code.isNullOrBlank() -> onCodeCaptured(code)
                                                !error.isNullOrBlank() -> onError(errorDesc ?: error)
                                                else -> onError("Sign-in cancelled.")
                                            }
                                            return true
                                        }
                                        return false
                                    }

                                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                        return checkRedirect(request?.url?.toString())
                                    }

                                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                        isLoading = true
                                        checkRedirect(url)
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        isLoading = false
                                    }

                                    override fun onReceivedError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        error: android.webkit.WebResourceError?
                                    ) {
                                        if (request?.isForMainFrame == true && !handledRedirect) {
                                            handledRedirect = true
                                            onError(error?.description?.toString() ?: "Failed to load Microsoft sign-in page")
                                        }
                                    }
                                }
                                loadUrl(MicrosoftAuthManager.buildLiveAuthorizeUrl())
                            }
                        }
                    )
                }
            }
        }
    }
}
