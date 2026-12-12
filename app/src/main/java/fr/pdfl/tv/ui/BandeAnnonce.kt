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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

/** Son des bandes-annonces de fond (accueil, fiches) : bouton 🔇/🔊 de la fiche, retenu sur l'appareil. */
object SonBandeAnnonce {
    val actif = androidx.compose.runtime.mutableStateOf(false)
    private var lu = false
    fun lire(ctx: android.content.Context) {
        if (lu) return
        lu = true
        actif.value = ctx.getSharedPreferences("pdfl", android.content.Context.MODE_PRIVATE).getBoolean("son_bande_annonce", false)
    }
    fun basculer(ctx: android.content.Context) {
        actif.value = !actif.value
        ctx.getSharedPreferences("pdfl", android.content.Context.MODE_PRIVATE).edit().putBoolean("son_bande_annonce", actif.value).apply()
    }
}

/** Bouton rond 🔇/🔊 de la bande-annonce de fond (à droite, comme l'appli PC) : cercle blanc fin, plein quand il est sélectionné. */
@Composable
fun BoutonSon(modifier: Modifier = Modifier) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.remember { SonBandeAnnonce.lire(ctx) }
    val source = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val focus by source.collectIsFocusedAsState()
    val actif = SonBandeAnnonce.actif.value
    androidx.compose.foundation.layout.Box(
        modifier.size(48.dp).clip(androidx.compose.foundation.shape.CircleShape)
            .background(if (focus) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color(0x33000000))
            .border(2.dp, androidx.compose.ui.graphics.Color.White, androidx.compose.foundation.shape.CircleShape)
            .clickable(interactionSource = source, indication = null) { SonBandeAnnonce.basculer(ctx) },
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) {
        androidx.tv.material3.Icon(
            if (actif) androidx.compose.material.icons.Icons.AutoMirrored.Filled.VolumeUp else androidx.compose.material.icons.Icons.AutoMirrored.Filled.VolumeOff,
            if (actif) "Couper le son" else "Activer le son",
            tint = if (focus) androidx.compose.ui.graphics.Color.Black else androidx.compose.ui.graphics.Color.White,
            modifier = Modifier.size(26.dp),
        )
    }
}

/**
 * Bande-annonce YouTube en fond, muette sauf si le son est activé (bouton de la fiche), sans boutons, sans prendre le focus de la télécommande
 * (agrandie pour cacher les bandes et l'interface de YouTube).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BandeAnnonceFond(id: String, son: Boolean = false, local: Boolean = false) {
    val ctxSon = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.remember { SonBandeAnnonce.lire(ctxSon) }
    val avecSon = son || SonBandeAnnonce.actif.value
    if (local) { BandeAnnonceNas(id, avecSon); return }
    val origine = "https://pdfl.tv"
    // Lecteur YouTube piloté par son API : pas de mode « liste » (plus de boutons ⏮ ⏸ ⏭),
    // boucle par commande, et la vidéo n'apparaît qu'une seconde après le vrai début (pas d'écran de chargement).
    val html = """
        <!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="referrer" content="strict-origin-when-cross-origin">
        <style>html,body{margin:0;height:100%;overflow:hidden;background:#000000}
        .c{position:absolute;inset:0;overflow:hidden;opacity:0;transition:opacity .8s}
        .c.on{opacity:1}
        #j{position:absolute;top:50%;left:50%;width:100%;height:100%;transform:translate(-50%,-50%) scale(1.35);border:0;pointer-events:none}</style></head>
        <body><div class="c" id="c"><div id="j"></div></div>
        <script>
        var lecteur;
        function onYouTubeIframeAPIReady(){
          lecteur = new YT.Player('j', {videoId:'$id', host:'https://www.youtube-nocookie.com',
            playerVars:{autoplay:1, mute:${if (avecSon) 0 else 1}, controls:0, modestbranding:1, rel:0, iv_load_policy:3, playsinline:1,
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
    // l'écran passe derrière le lecteur du film : la bande-annonce s'arrête (sinon elle garde la sortie son
    // et le film ne peut plus envoyer son DTS / TrueHD à l'ampli : AUDIO_TRACK_WRITE_FAILED)
    val vue = androidx.compose.runtime.remember { arrayOfNulls<WebView>(1) }
    // à l'arrêt : vidéo YouTube mise en pause ET muette (sinon, quand le film se met en pause et rend la sortie son,
    // la bande-annonce restée derrière reprenait avec le son) ; au retour sur la fiche : elle repart (avec le son s'il était activé)
    // le plus sûr : la page YouTube est vidée (plus aucun son possible), puis rechargée au retour sur la fiche
    SuivreCycle({ vue[0]?.loadUrl("about:blank") }, { vue[0]?.loadDataWithBaseURL(origine, html, "text/html", "utf-8", null) })
    AndroidView(
        factory = { ctx ->
            WebView(ctx).also { vue[0] = it }.apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                isFocusable = false
                isFocusableInTouchMode = false
                descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                setBackgroundColor(AColor.parseColor("#000000"))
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
    // son activé / coupé pendant la lecture (bouton de la fiche)
    androidx.compose.runtime.LaunchedEffect(avecSon) {
        vue[0]?.evaluateJavascript("try{ if (lecteur) { lecteur.${if (avecSon) "unMute(); lecteur.setVolume(100)" else "mute()"}; } }catch(e){}", null)
    }
    DisposableEffect(id) { onDispose { } }
}

/**
 * Bande-annonce gardée sur le serveur PDFL (/api/bandes-annonces/<id>) : lue par ExoPlayer, sans YouTube,
 * meilleure qualité et départ immédiat ; apparaît en fondu dès la première image, en boucle.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun BandeAnnonceNas(id: String, son: Boolean) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var visible by androidx.compose.runtime.remember(id) { androidx.compose.runtime.mutableStateOf(false) }
    // montrée seulement une fois les bandes noires mesurées (sinon on les voyait 2 à 4 s avant l'agrandissement)
    var pret by androidx.compose.runtime.remember(id) { androidx.compose.runtime.mutableStateOf(false) }
    val opacite by androidx.compose.animation.core.animateFloatAsState(if (visible && pret) 1f else 0f, androidx.compose.animation.core.tween(600), label = "ba")
    val lecteur = androidx.compose.runtime.remember(id) {
        val s = fr.pdfl.tv.App.serveur
        val donnees = androidx.media3.datasource.okhttp.OkHttpDataSource.Factory(s.http)
            .setDefaultRequestProperties(mapOf("Authorization" to (s.entete() ?: "")))
        androidx.media3.exoplayer.ExoPlayer.Builder(ctx)
            .setMediaSourceFactory(androidx.media3.exoplayer.source.DefaultMediaSourceFactory(donnees))
            .build().apply {
                volume = if (son) 1f else 0f
                // muette : pas de piste son du tout (elle occuperait la sortie audio pour rien)
                if (!son) trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_AUDIO, true).build()
                repeatMode = androidx.media3.common.Player.REPEAT_MODE_ONE
                setMediaItem(androidx.media3.common.MediaItem.fromUri(s.url("/api/bandes-annonces/$id").toString()))
                addListener(object : androidx.media3.common.Player.Listener {
                    override fun onRenderedFirstFrame() { visible = true }
                })
                prepare()
                playWhenReady = true
            }
    }
    DisposableEffect(lecteur) { onDispose { lecteur.release() } }
    // son activé / coupé pendant la lecture (bouton de la fiche)
    androidx.compose.runtime.LaunchedEffect(son) {
        lecteur.volume = if (son) 1f else 0f
        lecteur.trackSelectionParameters = lecteur.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_AUDIO, !son).build()
    }
    SuivreCycle({ lecteur.playWhenReady = false; lecteur.stop() }, { lecteur.prepare(); lecteur.playWhenReady = true })
    // bandes noires incrustées dans la vidéo (film en 2.39 dans une bande-annonce 16/9) : mesurées sur l'image,
    // puis la vidéo est agrandie pour les sortir du cadre (comme l'appli PC)
    var vue by androidx.compose.runtime.remember(id) { androidx.compose.runtime.mutableStateOf<androidx.media3.ui.PlayerView?>(null) }
    var cadrage by androidx.compose.runtime.remember(id) { androidx.compose.runtime.mutableStateOf(Cadrage()) }
    androidx.compose.runtime.LaunchedEffect(visible, vue) {
        val v = vue ?: return@LaunchedEffect
        if (!visible) return@LaunchedEffect
        val mesures = mutableListOf<Pair<Float, Float>>()
        // d'abord vite (toutes les 0,3 s pendant 2,4 s) : cadrage dès la première image lisible, vidéo montrée ensuite ;
        // puis toutes les 2,5 s pour l'affiner (bandes : la plus petite mesure — une scène sombre en ajoute, jamais une vraie bande n'en retire)
        repeat(20) { n ->
            kotlinx.coroutines.delay(if (n < 8) 300L else 2500L)
            val m = mesurerBandes(v)
            if (m != null) {
                mesures += m
                cadrage = calculerCadrage(v, mesures.minOf { it.first }, mesures.minOf { it.second })
                pret = true
            } else if (n == 7) pret = true                 // image trop sombre pour juger : montrée quand même
            if (n >= 7 && mesures.size >= 6) return@LaunchedEffect
        }
        pret = true
    }
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().clipToBounds()) {
        AndroidView(
            factory = { c ->
                (android.view.LayoutInflater.from(c).inflate(fr.pdfl.tv.R.layout.bande_annonce, null) as androidx.media3.ui.PlayerView).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    player = lecteur
                    vue = this
                }
            },
            modifier = Modifier.fillMaxSize().alpha(opacite).graphicsLayer { scaleX = cadrage.echelle; scaleY = cadrage.echelle; translationY = cadrage.decalage },
            onRelease = { it.player = null },
        )
    }
}

/** Agrandissement et décalage vertical de la vidéo pour faire sortir les bandes noires du cadre. */
private data class Cadrage(val echelle: Float = 1f, val decalage: Float = 0f)

/** Part de la hauteur de la vidéo occupée par des bandes noires (haut, bas), lue sur l'image affichée ; null si l'image est trop sombre pour juger. */
private fun mesurerBandes(v: androidx.media3.ui.PlayerView): Pair<Float, Float>? {
    val tv = v.videoSurfaceView as? android.view.TextureView ?: return null
    if (!tv.isAvailable) return null
    val b = runCatching { tv.getBitmap(96, 216) }.getOrNull() ?: return null
    try {
        val h = b.height; val w = b.width
        val px = IntArray(w)
        fun noire(y: Int): Boolean {
            b.getPixels(px, 0, w, 0, y, w, 1)
            var claires = 0
            for (c in px) { val l = (299 * ((c shr 16) and 255) + 587 * ((c shr 8) and 255) + 114 * (c and 255)) / 1000; if (l > 40) claires++ }
            return claires * 50 < w          // moins de 2 % de points clairs
        }
        var haut = 0; while (haut < h && noire(haut)) haut++
        var bas = 0; while (bas < h - haut && noire(h - 1 - bas)) bas++
        val reste = h - haut - bas
        if (reste < h / 2) return null                   // image presque toute noire : scène sombre, on ne juge pas
        return haut.toFloat() / h to bas.toFloat() / h
    } finally { b.recycle() }
}

private fun calculerCadrage(v: androidx.media3.ui.PlayerView, haut: Float, bas: Float): Cadrage {
    if (haut + bas < 0.03f) return Cadrage()
    val cadre = (v.videoSurfaceView?.parent as? android.view.View) ?: return Cadrage()
    val hv = v.height.toFloat(); if (hv <= 0f || cadre.height <= 0) return Cadrage()
    // image utile, en coordonnées de la vue (la vidéo est déjà agrandie pour remplir : « zoom »)
    val debut = maxOf(0f, cadre.top + haut * cadre.height)
    val fin = minOf(hv, cadre.top + (1f - bas) * cadre.height)
    if (fin - debut < hv * 0.3f) return Cadrage()
    val e = (hv / (fin - debut)).coerceIn(1f, 1.6f)
    // le centre de l'image utile vient au centre de la vue
    return Cadrage(e, (hv / 2f - (debut + fin) / 2f) * e)
}


/** Appelle [arret] quand l'écran n'est plus visible (lecteur du film ouvert, appli en arrière-plan), [reprise] au retour. */
@Composable
private fun SuivreCycle(arret: () -> Unit, reprise: () -> Unit) {
    val cycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(cycle) {
        var arrete = false
        val o = androidx.lifecycle.LifecycleEventObserver { _, e ->
            // ON_PAUSE / ON_RESUME (et pas seulement STOP / START) : le lecteur du film peut s'ouvrir sans que l'écran d'en dessous soit « arrêté »
            if (e == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) { arrete = true; arret() }
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME && arrete) { arrete = false; reprise() }      // (pas au tout premier affichage)
        }
        cycle.addObserver(o)
        onDispose { cycle.removeObserver(o) }
    }
}
