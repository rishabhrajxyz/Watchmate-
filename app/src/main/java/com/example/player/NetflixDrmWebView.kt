package com.example.player

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

data class LocalPlaybackEvent(
    val eventType: String,
    val positionSec: Double,
    val paused: Boolean,
    val pageUrl: String
)

class WatchMateJsBridge(
    private val onPlaybackEventCallback: (LocalPlaybackEvent) -> Unit,
    private val onVideoDetectedCallback: (Boolean, String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun onPlaybackEvent(eventType: String, positionSec: Double, paused: Boolean, pageUrl: String) {
        mainHandler.post {
            onPlaybackEventCallback(
                LocalPlaybackEvent(
                    eventType = eventType,
                    positionSec = positionSec,
                    paused = paused,
                    pageUrl = pageUrl
                )
            )
        }
    }

    @JavascriptInterface
    fun onVideoDetected(hasVideo: Boolean, pageUrl: String) {
        mainHandler.post {
            onVideoDetectedCallback(hasVideo, pageUrl)
        }
    }
}

class NetflixWebController {
    private var webView: WebView? = null

    internal fun attach(view: WebView) {
        webView = view
    }

    internal fun detach() {
        webView = null
    }

    fun applyRemoteSync(shouldPlay: Boolean, targetSec: Double, driftToleranceSec: Double) {
        val view = webView ?: return
        val script = NetflixSyncScripts.buildApplySyncScript(
            shouldPlay = shouldPlay,
            targetSec = targetSec,
            driftToleranceSec = driftToleranceSec
        )
        view.post {
            view.evaluateJavascript(script, null)
        }
    }

    fun loadUrl(url: String) {
        val view = webView ?: return
        if (url.startsWith("https://")) {
            view.post { view.loadUrl(url) }
        }
    }

    fun goBack(): Boolean {
        val view = webView ?: return false
        return if (view.canGoBack()) {
            view.post { view.goBack() }
            true
        } else {
            false
        }
    }

    fun reload() {
        webView?.post { webView?.reload() }
    }

    fun goHome() {
        webView?.post { webView?.loadUrl(NetflixSyncScripts.NETFLIX_HOME_URL) }
    }

    fun currentUrl(): String? = webView?.url
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun NetflixDrmWebView(
    initialUrl: String,
    controller: NetflixWebController,
    onPlaybackEvent: (LocalPlaybackEvent) -> Unit,
    onVideoDetected: (Boolean, String) -> Unit,
    onUrlChanged: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var loadProgress by remember { mutableIntStateOf(0) }
    val jsBridge = remember(onPlaybackEvent, onVideoDetected) {
        WatchMateJsBridge(
            onPlaybackEventCallback = onPlaybackEvent,
            onVideoDetectedCallback = onVideoDetected
        )
    }

    var createdWebView by remember { mutableIntStateOf(0) }
    val webViewHolder = remember { arrayOfNulls<WebView>(1) }

    DisposableEffect(Unit) {
        onDispose {
            controller.detach()
            webViewHolder[0]?.apply {
                removeJavascriptInterface(NetflixSyncScripts.JS_BRIDGE_NAME)
                stopLoading()
                destroy()
            }
            webViewHolder[0] = null
        }
    }

    Box(modifier = modifier.testTag("netflix_drm_webview")) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                val container = FrameLayout(context).apply {
                    setBackgroundColor(Color.parseColor("#050507"))
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }

                var customView: View? = null
                var customViewCallback: WebChromeClient.CustomViewCallback? = null

                val webView = WebView(context).apply {
                    setBackgroundColor(Color.parseColor("#050507"))
                    setLayerType(View.LAYER_TYPE_HARDWARE, null)
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )

                    // Enable first-party and third-party cookies for Netflix login & DRM licensing
                    val cookieManager = CookieManager.getInstance()
                    cookieManager.setAcceptCookie(true)
                    cookieManager.setAcceptThirdPartyCookies(this, true)

                    settings.apply {
                        // CRITICAL: Desktop Chrome User-Agent keeps Netflix streaming in-app
                        userAgentString = NetflixSyncScripts.DESKTOP_CHROME_USER_AGENT
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        databaseEnabled = true
                        mediaPlaybackRequiresUserGesture = false
                        useWideViewPort = true
                        loadWithOverviewMode = true
                        builtInZoomControls = false
                        displayZoomControls = false
                        allowContentAccess = true
                        javaScriptCanOpenWindowsAutomatically = false
                        setSupportMultipleWindows(false)
                        mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        cacheMode = WebSettings.LOAD_DEFAULT
                    }

                    addJavascriptInterface(jsBridge, NetflixSyncScripts.JS_BRIDGE_NAME)

                    webChromeClient = object : WebChromeClient() {
                        override fun onPermissionRequest(request: PermissionRequest) {
                            // CRITICAL: Grant Widevine DRM (RESOURCE_PROTECTED_MEDIA_ID) so Netflix plays smoothly
                            val allowed = request.resources.filter { res ->
                                res == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID ||
                                    res == PermissionRequest.RESOURCE_AUDIO_CAPTURE ||
                                    res == PermissionRequest.RESOURCE_VIDEO_CAPTURE
                            }.toTypedArray()

                            if (allowed.isNotEmpty()) {
                                post {
                                    try {
                                        request.grant(allowed)
                                    } catch (e: Exception) {
                                        Log.w("NetflixDrmWebView", "DRM permission grant failed: ${e.message}")
                                    }
                                }
                            } else {
                                request.deny()
                            }
                        }

                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            loadProgress = newProgress
                        }

                        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                            if (view == null) return
                            customView?.let { container.removeView(it) }
                            customView = view
                            customViewCallback = callback
                            container.addView(
                                view,
                                FrameLayout.LayoutParams(
                                    FrameLayout.LayoutParams.MATCH_PARENT,
                                    FrameLayout.LayoutParams.MATCH_PARENT
                                )
                            )
                        }

                        override fun onHideCustomView() {
                            customView?.let { container.removeView(it) }
                            customView = null
                            customViewCallback?.onCustomViewHidden()
                            customViewCallback = null
                        }
                    }

                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            val uri = request?.url ?: return false
                            val scheme = uri.scheme?.lowercase().orEmpty()
                            // Block deep-link intents that try to escape into the external Netflix app or Play Store
                            if (scheme == "intent" || scheme == "nflx" || scheme == "market") {
                                Log.d("NetflixDrmWebView", "Blocked external redirect: $uri")
                                return true
                            }
                            return false
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            if (url != null) {
                                onUrlChanged(url)
                            }
                            view?.evaluateJavascript(NetflixSyncScripts.INJECTED_SYNC_OBSERVER_JS, null)
                        }

                        override fun doUpdateVisitedHistory(
                            view: WebView?,
                            url: String?,
                            isReload: Boolean
                        ) {
                            super.doUpdateVisitedHistory(view, url, isReload)
                            if (url != null) {
                                onUrlChanged(url)
                            }
                            // Re-hook SPA navigation (/browse -> /watch/...)
                            view?.evaluateJavascript(NetflixSyncScripts.INJECTED_SYNC_OBSERVER_JS, null)
                        }
                    }

                    loadUrl(initialUrl.ifBlank { NetflixSyncScripts.NETFLIX_HOME_URL })
                }

                webViewHolder[0] = webView
                controller.attach(webView)
                createdWebView++
                container.addView(webView)
                container
            }
        )

        if (loadProgress in 1..99) {
            LinearProgressIndicator(
                progress = { loadProgress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .align(Alignment.TopCenter),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.4f)
            )
        }
    }
}
