/*
 * Copyright (c) Techbee e.U.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v3.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/gpl.html
 */

package at.techbee.jtx.ui.reusable.components

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONObject

/*
 * Mermaid diagrams (https://mermaid.js.org) like in Obsidian. They are drawn by the Mermaid library
 * in a WebView that only loads the files in assets/mermaid, see assets-sources/README.md.
 */

private const val MERMAID_PAGE = "file:///android_asset/mermaid/mermaid.html"

/** Heights of diagrams that were already drawn, so that the note does not jump when it is shown again */
private val diagramHeights = mutableMapOf<String, Int>()

/** false if the device has no WebView, then diagrams are shown as code */
private val isWebViewAvailable: Boolean by lazy {
    try {
        CookieManager.getInstance()
        true
    } catch (e: Exception) {
        false
    }
}

/**
 * A ```mermaid diagram. The diagram does not take touches, so the note can be scrolled over it.
 * Taps on nodes with the class internal-link open the note with the name of the node, like in Obsidian.
 * @param fallback shown if the diagram cannot be drawn, e.g. the code as code block
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MermaidBlock(code: String, fallback: @Composable () -> Unit) {
    if (!isWebViewAvailable) {
        fallback()
        return
    }
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val key = "$dark:$code"
    var height by remember(key) { mutableStateOf(diagramHeights[key]) }
    var failed by remember(key) { mutableStateOf(false) }
    if (failed) {
        fallback()
        return
    }

    val uriHandler by rememberUpdatedState(LocalUriHandler.current)
    val density = LocalDensity.current.density
    val bridge = remember(key) {
        MermaidBridge(
            heightChanged = { cssPixels ->
                diagramHeights[key] = cssPixels
                height = cssPixels
            },
            failed = { failed = true },
            linkTapped = { name -> if (name.isNotBlank()) uriHandler.openUri(wikiLinkUri(name)) }
        )
    }
    var webView by remember(key) { mutableStateOf<WebView?>(null) }
    DisposableEffect(key) {
        onDispose { webView?.destroy() }
    }

    key(key) { Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .height((height ?: 160).dp)
    ) {
        AndroidView(
            factory = { context ->
                WebView(context).apply {
                    setBackgroundColor(Color.TRANSPARENT)
                    isFocusable = false
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                    settings.apply {
                        javaScriptEnabled = true
                        allowFileAccess = false
                        allowContentAccess = false
                        blockNetworkLoads = true
                        setSupportZoom(false)
                    }
                    addJavascriptInterface(bridge, "JtxMermaid")
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
                        override fun onPageFinished(view: WebView, url: String) {
                            // the diagram is passed as a JSON string, never as part of the page
                            view.evaluateJavascript("renderDiagram(${JSONObject.quote(code)}, $dark)", null)
                        }
                    }
                    loadUrl(MERMAID_PAGE)
                    webView = this
                }
            },
            modifier = Modifier.matchParentSize()
        )
        // takes all touches: scrolling moves the note, a tap is passed on to the diagram for links
        Box(
            modifier = Modifier
                .matchParentSize()
                .pointerInput(key) {
                    detectTapGestures { offset ->
                        webView?.evaluateJavascript("tapAt(${offset.x / density}, ${offset.y / density})", null)
                    }
                }
        )
    } }
}

/** The only functions the diagram page can call, all calls are passed to the main thread */
private class MermaidBridge(
    private val heightChanged: (Int) -> Unit,
    private val failed: () -> Unit,
    private val linkTapped: (String) -> Unit
) {
    private val main = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun onHeight(cssPixels: String) {
        val value = cssPixels.toIntOrNull()?.takeIf { it in 1..10_000 } ?: return
        main.post { heightChanged(value) }
    }

    @JavascriptInterface
    fun onError(message: String) {
        main.post { failed() }
    }

    @JavascriptInterface
    fun onLink(name: String) {
        main.post { linkTapped(name.take(500)) }
    }
}
