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
    // Lecteur YouTube piloté par son API : pas de mode « liste » (plus de boutons ⏮ ⏸ ⏭),
    // boucle par commande, et la vidéo n'apparaît qu'une seconde après le vrai début (pas d'écran de chargement).
    val html = """
        <!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="referrer" content="strict-origin-when-cross-origin">
        <style>html,body{margin:0;height:100%;overflow:hidden;background:#141414}
        .c{position:absolute;inset:0;overflow:hidden;opacity:0;transition:opacity .8s}
        .c.on{opacity:1}
        #j{position:absolute;top:50%;left:50%;width:100%;height:100%;transform:translate(-50%,-50%) scale(1.35);border:0;pointer-events:none}</style></head>
        <body><div class="c" id="c"><div id="j"></div></div>
        <script>
        var lecteur;
        function onYouTubeIframeAPIReady(){
          lecteur = new YT.Player('j', {videoId:'$id', host:'https://www.youtube-nocookie.com',
            playerVars:{autoplay:1, mute:${if (son) 0 else 1}, controls:0, modestbranding:1, rel:0, iv_load_policy:3, playsinline:1,
              disablekb:1, fs:0, cc_load_policy:0, origin:'$origine'},
            events:{
              onReady:function(e){ e.target.playVideo(); try{ e.target.setPlaybackQuality('hd1080'); }catch(x){} },
              onStateChange:function(e){
                if (e.data===YT.PlayerState.PLAYING) setTimeout(function(){ document.getElementById('c').className='c on'; }, 1000);
                if (e.data===YT.PlayerState.ENDED){ lecteur.seekTo(0); lecteur.playVideo(); }
              }}});
          var f=document.getElementById('j'); if (f && f.tagName==='IFRAME') f.setAttribute('referrerpolicy','strict-origin-when-cross-origin');
        }
        </script>
        <script src="https://www.youtube.com/iframe_api"></script></body></html>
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
