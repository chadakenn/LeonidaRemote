package dev.leonidaremote.ui

import android.net.Uri
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import dev.leonidaremote.AppUi
import dev.leonidaremote.ManagerLan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream

/** The actual console-hosted manager UI, not a reimplementation of its configuration API. */
@Composable
internal fun ManagerPage(ui: AppUi, onBack: () -> Unit, onSetup: () -> Unit) {
    val context = LocalContext.current
    var attempt by remember { mutableIntStateOf(0) }
    var verified by remember(ui.host, ui.managerPort, ui.hostConfirmed, attempt) { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(ui.host, ui.managerPort, ui.hostConfirmed, attempt) {
        verified = if (!ui.hostConfirmed) false else withContext(Dispatchers.IO) {
            runCatching { ManagerLan.verified(context, ui.host, ui.managerPort) }.getOrDefault(false)
        }
    }
    BackHandler { onBack() }
    Column(Modifier.fillMaxSize().padding(horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        PageHeading(Icons.Outlined.Settings, "Payload Manager")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GhostButton("Back to payloads", onBack)
            GhostButton("Reload", { attempt++ })
        }
        val localAddress = ui.hostConfirmed && ui.managerPort in 1..65535 && ManagerLan.onSubnet(context, ui.host)
        if (localAddress) {
            GhostButton("Open in browser", {
                if (ManagerLan.onSubnet(context, ui.host)) {
                    runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse("http://${ui.host}:${ui.managerPort}/#/"))) }
                }
            })
        }
        when (verified) {
            null -> Text("Connecting to your PS5…", color = Muted)
            false -> {
                Text("Could not verify the manager API. If the browser works, the manager may still be running. Tap Reload or Open in browser.", color = Warn, fontSize = 13.sp)
                NeonButton("Connection setup", onSetup)
            }
            true -> {
                Text("${ui.host}:${ui.managerPort} · PS5 web dashboard", color = Muted, fontSize = 12.sp)
                key(ui.host, ui.managerPort, attempt) {
                    ManagerWebView(ui.host, ui.managerPort, Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun ManagerWebView(host: String, port: Int, modifier: Modifier) {
    val context = LocalContext.current
    val base = "http://$host:$port/#/"
    var notice by remember { mutableStateOf<String?>(null) }
    fun sameOrigin(uri: Uri): Boolean = uri.scheme == "http" && uri.host == host &&
        uri.port == port && uri.userInfo == null
    val view = remember(base) {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.setSupportMultipleWindows(false)
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.cacheMode = android.webkit.WebSettings.LOAD_NO_CACHE
            settings.safeBrowsingEnabled = true
            webChromeClient = WebChromeClient()
            // No Android JavaScript interface, no file chooser access, and no
            // automatic external navigation. Use the native Upload ELF screen.
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(v: WebView, request: WebResourceRequest): Boolean {
                    val blocked = !sameOrigin(request.url)
                    if (blocked && request.isForMainFrame) notice = "External page blocked. Stay in Payload Manager."
                    return blocked
                }

                override fun shouldInterceptRequest(v: WebView, request: WebResourceRequest): WebResourceResponse? {
                    val uri = request.url
                    // HTTPS subresources may be needed for official catalog artwork.
                    // Do not let the page contact other cleartext LAN services.
                    if (sameOrigin(uri) || (!request.isForMainFrame && uri.scheme == "https")) return null
                    return WebResourceResponse("text/plain", "UTF-8", 403, "Blocked", emptyMap(),
                        ByteArrayInputStream(ByteArray(0)))
                }

                override fun onReceivedError(v: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (request.isForMainFrame) notice = "Dashboard load failed (${error.errorCode}): ${error.description}. Tap Reload or use the browser."
                }
                override fun onReceivedHttpError(v: WebView, request: WebResourceRequest, error: WebResourceResponse) {
                    if (request.isForMainFrame) notice = "Payload Manager returned HTTP ${error.statusCode}. Tap Reload to try again."
                }
            }
            loadUrl(base)
        }
    }
    DisposableEffect(view) {
        onDispose {
            view.stopLoading()
            view.destroy()
        }
    }
    notice?.let { Text(it, color = Warn, fontSize = 12.sp) }
    AndroidView(factory = { view }, modifier = modifier)
}
