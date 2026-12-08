package fr.pdfl.tv.ui

import android.annotation.SuppressLint
import android.graphics.Color as AColor
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Bande-annonce YouTube en fond, sans son, sans boutons, sans prendre le focus de la télécommande
 * (agrandie pour cacher les bandes et l'interface de YouTube).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BandeAnnonceFond(id: String, son: Boolean = false) {
    val origine = "https://pdfl.tv"
    val html = """
        <!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
        <style>html,body{margin:0;height:100%;overflow:hidden;background:#141414}
        .c{position:absolute;inset:0;overflow:hidden}
        iframe{position:absolute;top:50%;left:50%;width:100%;height:100%;transform:translate(-50%,-50%) scale(1.35);border:0;pointer-events:none}</style></head>
        <body><div class="c"><iframe referrerpolicy="strict-origin-when-cross-origin" allow="autoplay; encrypted-media"
        src="https://www.youtube-nocookie.com/embed/$id?autoplay=1&mute=${if (son) 0 else 1}&controls=0&loop=1&playlist=$id&modestbranding=1&rel=0&iv_load_policy=3&playsinline=1&disablekb=1&fs=0&vq=hd1080&origin=$origine"></iframe></div></body></html>
    """.trimIndent()
    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                isFocusable = false
                isFocusableInTouchMode = false
                descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                setBackgroundColor(AColor.parseColor("#141414"))
                settings.javaScriptEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.domStorageEnabled = true
                webViewClient = WebViewClient()
                webChromeClient = WebChromeClient()
                loadDataWithBaseURL(origine, html, "text/html", "utf-8", null)
            }
        },
        modifier = Modifier.fillMaxSize(),
        onRelease = { it.stopLoading(); it.loadUrl("about:blank"); it.destroy() },
    )
    DisposableEffect(id) { onDispose { } }
}
