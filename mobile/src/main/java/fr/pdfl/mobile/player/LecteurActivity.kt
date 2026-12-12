package fr.pdfl.mobile.player

import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import fr.pdfl.mobile.App
import fr.pdfl.mobile.ui.Couleurs
import fr.pdfl.mobile.ui.ThemePdfl
import fr.pdfl.tv.data.Fiche
import fr.pdfl.tv.data.Piste
import fr.pdfl.tv.data.Pistes
import fr.pdfl.tv.data.Version
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Lance le lecteur. ids = films ou épisodes à enchaîner ; debut en secondes (négatif = reprendre où on s'était arrêté). */
fun lancer(ctx: Context, ids: List<String>, version: String? = null, audio: Int? = null, sous: Int? = null, debut: Long = 0L) {
    ctx.startActivity(Intent(ctx, LecteurActivity::class.java).apply {
        putStringArrayListExtra("ids", ArrayList(ids))
        if (version != null) putExtra("version", version)
        if (audio != null) putExtra("audio", audio)
        if (sous != null) putExtra("sous", sous)
        putExtra("debut", debut)
    })
}

/** Repli « piste audio plus simple », le temps que l'appli reste ouverte. */
private var sonDecode = false

/**
 * Lecteur PDFL du téléphone : le fichier du NAS lu tel quel (qualité d'origine, jamais de conversion).
 * Image décodée par le téléphone (HEVC, HDR…), son TrueHD / DTS décodé par FFmpeg si le téléphone ne sait pas.
 * Toucher = afficher / cacher les commandes ; double toucher à gauche / à droite = −10 s / +10 s.
 */
@OptIn(UnstableApi::class)
class LecteurActivity : ComponentActivity() {
    private lateinit var lecteur: ExoPlayer
    private var compat = false
    private var file: List<String> = emptyList()
    private var rang = 0
    private var element: Fiche? = null
    private var source: Version? = null
    private var pistes: List<Piste> = emptyList()
    private var audio: Int? = null
    private var sous: Int? = null
    private var pistesAppliquees = false
    private var suivi: Job? = null
    private var enDirect = false
    private var directUrlActuelle: String? = null
    private var essaiHls = false

    private val titre = mutableStateOf("")
    private val sousTitre = mutableStateOf("")
    private val barre = mutableStateOf(true)
    private val panneau = mutableStateOf(false)
    /** Chapitres du fichier (lus sur le serveur) et leur fenêtre. */
    private val chapitres = mutableStateOf<List<fr.pdfl.tv.data.Chapitre>>(emptyList())
    private val panneauChap = mutableStateOf(false)
    private val enPause = mutableStateOf(false)
    private val attente = mutableStateOf(true)
    private val position = mutableLongStateOf(0L)
    private val dureeMs = mutableLongStateOf(0L)
    private val erreur = mutableStateOf("")
    private val choixAudio = mutableStateOf<Int?>(null)
    private val choixSous = mutableStateOf<Int?>(null)
    private val pip = mutableStateOf(false)
    private val saut = mutableStateOf("")     // « −10 s » / « +10 s » affiché un instant
    private var cacherBarre: Job? = null

    // sous-titres texte mal calés (décalage trouvé par le serveur) : affichés plus tard par nos soins
    private var decalageMs = 0L
    private val filCues = ArrayDeque<Pair<Long, List<androidx.media3.common.text.Cue>>>()
    private var vueDecalee: androidx.media3.ui.SubtitleView? = null
    private var vueNormale: androidx.media3.ui.SubtitleView? = null
    // ---- cadrage : un film 2.39 incrusté dans une vidéo 16/9 remplit l'écran large du téléphone sans rien couper ----
    private var vue: PlayerView? = null
    /** choix de l'utilisateur par pincement (null = automatique) */
    private var zoomManuel: Boolean? = null
    /**
     * Hauteur du lecteur / hauteur de l'écran (≥ 1). Le lecteur reste en « image entière » mais devient plus haut que l'écran
     * (centré, le haut et le bas dépassent) : sur un écran plus large que la vidéo, l'image s'élargit jusqu'aux bords et
     * les bandes noires incrustées sortent de l'écran. (Changer resizeMode en plein film donnait une image énorme et décalée.)
     */
    private val echelle = androidx.compose.runtime.mutableFloatStateOf(1f)
    private fun cadrer() {
        val vs = lecteur.videoSize
        val d = window.decorView
        if (vs.width <= 0 || vs.height <= 0 || d.width <= 0 || d.height <= 0) return
        val image = vs.width * vs.pixelWidthHeightRatio / vs.height
        val ecran = d.width.toFloat() / d.height
        val max = (ecran / image).coerceAtLeast(1f)                 // image élargie jusqu'aux bords de l'écran
        val utile = pistes.firstOrNull { it.Type == "Video" }?.ImageHauteur
        val auto = if (utile != null && utile > 0.3f) minOf(max, 1f / utile) else 1f     // sans rien couper de l'image utile
        val e = when (zoomManuel) { true -> max; false -> 1f; null -> auto }
        echelle.floatValue = if (e < 1.02f) 1f else e
        // sous-titres remontés de la part qui sort de l'écran en bas
        val bas = 0.08f + (echelle.floatValue - 1f) / (2f * echelle.floatValue)
        vueNormale?.setBottomPaddingFraction(bas); vueDecalee?.setBottomPaddingFraction(bas)
    }
    private val horloge = android.os.Handler(android.os.Looper.getMainLooper())
    private val tic = object : Runnable {
        override fun run() {
            if (decalageMs > 0 && ::lecteur.isInitialized) {
                val t = lecteur.currentPosition
                while (filCues.isNotEmpty() && filCues.first().first <= t) vueDecalee?.setCues(filCues.removeFirst().second)
            }
            horloge.postDelayed(this, 40)
        }
    }

    private fun majDecalage() {
        val d = pistes.firstOrNull { it.Type == "Subtitle" && it.Index == sous }?.Decalage ?: 0.0
        decalageMs = if (d > 0) (d * 1000).toLong() else 0L
        filCues.clear()
        vueDecalee?.setCues(emptyList())
        vueNormale?.visibility = if (decalageMs > 0) android.view.View.GONE else android.view.View.VISIBLE
        vueDecalee?.visibility = if (decalageMs > 0) android.view.View.VISIBLE else android.view.View.GONE
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        App.preparer(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // plein écran : barres d'Android cachées (un glissement depuis le bord les fait revenir)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        val directUrl = intent.getStringExtra("direct_url")
        enDirect = directUrl != null
        file = intent.getStringArrayListExtra("ids") ?: arrayListOf()
        if (!enDirect && file.isEmpty()) { finish(); return }

        val s = App.serveur
        val donnees = OkHttpDataSource.Factory(s.http).apply {
            if (!enDirect) setDefaultRequestProperties(mapOf("Authorization" to (s.entete() ?: "")))
        }
        compat = sonDecode
        // décodeurs du téléphone d'abord ; FFmpeg pour ce qu'il ne sait pas lire (TrueHD, DTS, DTS-HD…)
        val rendus = DefaultRenderersFactory(this)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true)
        lecteur = ExoPlayer.Builder(this, rendus)
            .setLoadControl(Tampon.controle())
            .setMediaSourceFactory(DefaultMediaSourceFactory(donnees))
            .setSeekBackIncrementMs(10_000).setSeekForwardIncrementMs(10_000)
            .build()
        lecteur.addListener(object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) { if (!pistesAppliquees && !tracks.isEmpty) { pistesAppliquees = true; appliquerPistes() } }
            override fun onPlaybackStateChanged(state: Int) {
                attente.value = state == Player.STATE_BUFFERING || state == Player.STATE_IDLE
                if (state == Player.STATE_READY) dureeMs.longValue = lecteur.duration.coerceAtLeast(0)
                if (state == Player.STATE_ENDED && !enDirect) finDuFilm()
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) { enPause.value = !isPlaying; majPip() }
            override fun onCues(cueGroup: androidx.media3.common.text.CueGroup) {
                if (decalageMs > 0) filCues.addLast(lecteur.currentPosition + decalageMs to cueGroup.cues)
            }
            override fun onPositionDiscontinuity(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK) { filCues.clear(); vueDecalee?.setCues(emptyList()) }
            }
            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) { majPip(); cadrer() }
            override fun onPlayerError(error: PlaybackException) {
                if (enDirect && !essaiHls && directUrlActuelle != null && error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED) {
                    essaiHls = true
                    lecteur.setMediaItem(
                        MediaItem.Builder()
                            .setUri(directUrlActuelle!!)
                            .setMimeType(androidx.media3.common.MimeTypes.APPLICATION_M3U8)
                            .build()
                    )
                    lecteur.prepare()
                    lecteur.play()
                    return
                }
                if (repliAudio(error)) return
                erreur.value = "Lecture impossible : ${error.errorCodeName}" +
                    if (error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED || error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT)
                        " (connexion au serveur trop lente ou coupée)" else ""
                barre.value = true
            }
        })

        setContent { ThemePdfl { Ecran() } }
        horloge.post(tic)
        if (enDirect && directUrl != null) {
            chargerDirect(
                url = directUrl,
                nom = intent.getStringExtra("direct_titre") ?: "Direct",
                groupe = intent.getStringExtra("direct_groupe") ?: "",
            )
        } else {
            lifecycleScope.launch {
                charger(
                    intent.getStringExtra("version"),
                    intent.getIntExtra("audio", Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE },
                    intent.getIntExtra("sous", Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE },
                    intent.getLongExtra("debut", 0L),
                )
            }
        }
    }

    /** Prépare file[rang] : choix venu de la fiche, sinon version / pistes mémorisées, sinon règle de la maison. */
    private fun chargerDirect(url: String, nom: String, groupe: String) {
        directUrlActuelle = url
        essaiHls = false
        titre.value = nom
        sousTitre.value = groupe
        erreur.value = ""
        pistesAppliquees = true
        lecteur.setMediaItem(MediaItem.fromUri(url))
        lecteur.prepare()
        lecteur.play()
        montrerBarre()
    }

    private suspend fun charger(versionDemandee: String?, audioDemande: Int?, sousDemande: Int?, debutS: Long) {
        attente.value = true
        val e = runCatching { App.bib.fiche(file[rang]) }.getOrNull()
        if (e == null) { erreur.value = "Titre introuvable sur le serveur"; barre.value = true; attente.value = false; return }
        element = e
        val c = e.choix
        val v = e.versions.firstOrNull { it.id == (versionDemandee ?: c.version) } ?: e.versions.firstOrNull()
        if (v == null) { erreur.value = "Aucun fichier pour ce titre"; barre.value = true; attente.value = false; return }
        source = v
        pistes = v.pistes
        chapitres.value = emptyList()
        lifecycleScope.launch { chapitres.value = runCatching { App.bib.chapitres(v.id) }.getOrDefault(emptyList()) }
        cadrer()
        val memeVersion = versionDemandee != null || c.version == null || c.version == v.id
        val aVoulu = audioDemande ?: c.audio.takeIf { memeVersion }
        val sVoulu = sousDemande ?: c.sous.takeIf { memeVersion }
        var a = pistes.firstOrNull { it.Type == "Audio" && it.Index == aVoulu } ?: Pistes.audioParDefaut(pistes)
        if (compat && a != null && !Pistes.decodable(a)) Pistes.audioCompatible(pistes, a)?.let { a = it }
        audio = a?.Index
        sous = when {
            sVoulu == -1 -> null
            sVoulu != null && pistes.any { it.Type == "Subtitle" && it.Index == sVoulu } -> sVoulu
            else -> Pistes.sousTitreSelon(pistes, a)?.Index
        }
        choixAudio.value = audio; choixSous.value = sous
        titre.value = e.titre
        sousTitre.value = e.episode ?: ""
        pistesAppliquees = false
        erreur.value = ""
        val debut = if (debutS < 0) (e.position - 5L).coerceAtLeast(0L) else debutS
        lecteur.setMediaItem(MediaItem.fromUri(App.bib.adresseFichier(v.id)), debut * 1000)
        lecteur.prepare()
        lecteur.play()
        demarrerSuivi()
        montrerBarre()
    }

    /** Le son ne passe pas : on relance au même endroit avec une piste de la même langue plus simple (E-AC-3, AC-3, AAC…). */
    private fun repliAudio(error: PlaybackException): Boolean {
        val audioKo = error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
            error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED
        if (!audioKo || intent.getBooleanExtra("repli", false)) return false
        val v = source ?: return false
        val actuelle = pistes.firstOrNull { it.Type == "Audio" && it.Index == audio }
        val a = Pistes.audioCompatible(pistes, actuelle) ?: return false
        if (a.Index == actuelle?.Index) return false
        sonDecode = true
        val st = Pistes.sousTitreSelon(pistes, a)?.Index
        val pos = (lecteur.currentPosition / 1000).coerceAtLeast(0)
        startActivity(Intent(this, LecteurActivity::class.java).apply {
            putStringArrayListExtra("ids", ArrayList(file.drop(rang)))
            putExtra("version", v.id); putExtra("audio", a.Index); putExtra("sous", st ?: -1)
            putExtra("debut", pos); putExtra("repli", true)
        })
        finish()
        return true
    }

    /** Pistes du serveur (numéros du fichier) → pistes du lecteur (même ordre que dans le MKV). */
    private fun appliquerPistes() {
        val groupes = lecteur.currentTracks.groups
        val ga = groupes.filter { it.type == C.TRACK_TYPE_AUDIO }
        val gt = groupes.filter { it.type == C.TRACK_TYPE_TEXT }
        val audios = pistes.filter { it.Type == "Audio" && !it.IsExternal }.sortedBy { it.Index }
        val textes = pistes.filter { it.Type == "Subtitle" && !it.IsExternal }.sortedBy { it.Index }
        val p = lecteur.trackSelectionParameters.buildUpon()
        val ca = fr.pdfl.tv.data.Correspondance.associer(audios, ga) { it.getTrackFormat(0).label }
        val ct = fr.pdfl.tv.data.Correspondance.associer(textes, gt) { it.getTrackFormat(0).label }
        audio?.let { ca[it] }?.let { p.setOverrideForType(TrackSelectionOverride(it.mediaTrackGroup, 0)) }
        val g = sous?.let { ct[it] }
        if (g == null) p.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        else { p.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false); p.setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, 0)) }
        lecteur.trackSelectionParameters = p.build()
        majDecalage()
    }

    private fun choisirAudio(index: Int) {
        audio = index
        sous = Pistes.sousTitreSelon(pistes, pistes.firstOrNull { it.Type == "Audio" && it.Index == index })?.Index
        choixAudio.value = audio; choixSous.value = sous
        appliquerPistes(); signaler()
    }

    private fun choisirSous(index: Int?) { sous = index; choixSous.value = sous; appliquerPistes(); signaler() }

    private fun secondes() = lecteur.currentPosition / 1000
    private fun dureeS() = (lecteur.duration.takeIf { it > 0 } ?: dureeMs.longValue) / 1000

    /** Position envoyée au serveur (« Continuer à regarder », vu à plus de 92 %). */
    private fun signaler(fini: Boolean = false, apres: (suspend (fr.pdfl.tv.data.ReponseLecture?) -> Unit)? = null) {
        val e = element ?: return; val v = source ?: return
        val pos = secondes(); val d = dureeS()
        if (!fini && pos < 5 && apres == null) return
        lifecycleScope.launch {
            val r = runCatching { App.bib.signaler(e.id, v.id, pos, d, fini, audio, sous) }.getOrNull()
            // lecture arrêtée par un administrateur (tableau de bord) : le lecteur se ferme avec un message
            if (r?.stop == true) {
                lecteur.pause()
                android.widget.Toast.makeText(this@LecteurActivity, r.message ?: "Un administrateur a arrêté ta lecture.", android.widget.Toast.LENGTH_LONG).show()
                finish(); return@launch
            }
            apres?.invoke(r)
        }
    }

    private fun demarrerSuivi() {
        suivi?.cancel()
        suivi = lifecycleScope.launch {
            var n = 0
            while (true) {
                position.longValue = lecteur.currentPosition
                if (lecteur.duration > 0) dureeMs.longValue = lecteur.duration
                delay(500)
                if (++n % 20 == 0) signaler()   // toutes les 10 s, en pause aussi
            }
        }
    }

    private var termine = false

    private fun finDuFilm() {
        if (termine) return
        termine = true
        suivi?.cancel()
        signaler(fini = true) { r ->
            termine = false
            if (rang + 1 < file.size) { rang++; lecteur.stop(); charger(null, null, null, 0L); return@signaler }
            val suivant = r?.suivant
            if (suivant != null && suivant.id != element?.id) {
                delay(800)
                file = listOf(suivant.id); rang = 0; lecteur.stop(); charger(null, null, null, 0L); return@signaler
            }
            finish()
        }
    }

    private fun montrerBarre() {
        barre.value = true
        cacherBarre?.cancel()
        cacherBarre = lifecycleScope.launch { delay(4000); if (lecteur.isPlaying && !panneau.value) barre.value = false }
    }

    private fun avancer(ms: Long) {
        lecteur.seekTo((lecteur.currentPosition + ms).coerceIn(0, lecteur.duration.takeIf { it > 0 } ?: Long.MAX_VALUE))
        position.longValue = lecteur.currentPosition
        saut.value = (if (ms < 0) "−" else "+") + "${kotlin.math.abs(ms) / 1000} s"
        lifecycleScope.launch { val t = saut.value; delay(700); if (saut.value == t) saut.value = "" }
    }

    private fun basculer() { if (lecteur.isPlaying) lecteur.pause() else lecteur.play(); signaler(); montrerBarre() }

    // ---- image dans l'image : en quittant l'appli pendant la lecture, le film continue dans une petite fenêtre ----
    private fun paramsPip(): PictureInPictureParams? {
        if (Build.VERSION.SDK_INT < 26 || !::lecteur.isInitialized) return null
        val t = lecteur.videoSize
        val r = if (t.width > 0 && t.height > 0) Rational(t.width, t.height) else Rational(16, 9)
        val borne = r.toFloat().coerceIn(1 / 2.39f, 2.39f)
        val b = PictureInPictureParams.Builder().setAspectRatio(if (borne == r.toFloat()) r else Rational((borne * 1000).toInt(), 1000))
        if (Build.VERSION.SDK_INT >= 31) b.setAutoEnterEnabled(lecteur.isPlaying).setSeamlessResizeEnabled(true)
        return b.build()
    }
    private fun majPip() { if (Build.VERSION.SDK_INT >= 26) paramsPip()?.let { runCatching { setPictureInPictureParams(it) } } }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT in 26..30 && ::lecteur.isInitialized && lecteur.isPlaying) paramsPip()?.let { runCatching { enterPictureInPictureMode(it) } }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pip.value = isInPictureInPictureMode
        if (isInPictureInPictureMode) { barre.value = false; panneau.value = false }
    }

    private fun signalerDernier() {
        val e = element ?: return; val v = source ?: return
        val pos = secondes(); val d = dureeS(); val a = audio; val st = sous
        // lecteur fermé : position gardée seulement après 5 s ; dans tous les cas, fin de la lecture pour le tableau de bord
        Thread { runCatching { kotlinx.coroutines.runBlocking { App.bib.signaler(e.id, v.id, pos, d, false, a, st, arret = true) } } }.start()
    }

    override fun onStop() {
        super.onStop()
        // petite fenêtre fermée, écran éteint, autre appli : pause
        if (::lecteur.isInitialized && lecteur.isPlaying) { lecteur.pause(); signaler() }
    }

    override fun onDestroy() {
        horloge.removeCallbacks(tic)
        if (::lecteur.isInitialized) {
            suivi?.cancel()
            if (!termine && lecteur.playbackState != Player.STATE_ENDED) signalerDernier()
            lecteur.release()
        }
        super.onDestroy()
    }

    // ---------------- écran ----------------
    @Composable
    private fun Ecran() {
        BackHandler(panneau.value) { panneau.value = false }
        BackHandler(panneauChap.value) { panneauChap.value = false }
        BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black).clipToBounds(), contentAlignment = Alignment.Center) {
            val hEcran = maxHeight
            AndroidView(factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    player = lecteur
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    keepScreenOn = true
                    vue = this
                    vueNormale = subtitleView
                    vueDecalee = androidx.media3.ui.SubtitleView(ctx).apply { setUserDefaultStyle(); setUserDefaultTextSize(); visibility = android.view.View.GONE }
                    overlayFrameLayout?.addView(vueDecalee, android.widget.FrameLayout.LayoutParams(-1, -1))
                    majDecalage()
                    cadrer()
                }
            }, modifier = Modifier.fillMaxWidth().requiredHeight(hEcran * (if (pip.value) 1f else echelle.floatValue)))
            if (pip.value) return@BoxWithConstraints
            // toucher : commandes ; double toucher à gauche / à droite : −10 s / +10 s
            Box(Modifier.fillMaxSize().pointerInput(Unit) {
                // pincer : écarter = remplir l'écran, resserrer = image entière (comme Netflix)
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var echelle = 1f
                    do {
                        val ev = awaitPointerEvent()
                        if (ev.changes.size >= 2) { echelle *= ev.calculateZoom(); ev.changes.forEach { it.consume() } }
                    } while (ev.changes.any { it.pressed })
                    if (echelle > 1.15f) { zoomManuel = true; cadrer() } else if (echelle < 0.87f) { zoomManuel = false; cadrer() }
                }
            }.pointerInput(Unit) {
                detectTapGestures(
                    onTap = { if (barre.value) { barre.value = false; cacherBarre?.cancel() } else montrerBarre() },
                    onDoubleTap = { o -> avancer(if (o.x < size.width / 2) -10_000 else 10_000) },
                )
            })
            if (attente.value && erreur.value.isEmpty()) androidx.compose.material3.CircularProgressIndicator(Modifier.align(Alignment.Center), color = Couleurs.rose)
            if (saut.value.isNotEmpty()) Text(saut.value, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.Center).clip(RoundedCornerShape(30.dp)).background(Color(0x88000000)).padding(horizontal = 20.dp, vertical = 10.dp))
            AnimatedVisibility(barre.value || erreur.value.isNotEmpty(), enter = fadeIn(), exit = fadeOut()) { Commandes() }
            if (panneau.value) PanneauPistes()
            if (panneauChap.value) PanneauChapitres()
        }
    }

    @Composable
    private fun Commandes() {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0xAA000000), 0.3f to Color(0x33000000), 0.7f to Color(0x33000000), 1f to Color(0xCC000000))))
            // haut : retour, titre, audio et sous-titres
            Row(Modifier.fillMaxWidth().align(Alignment.TopStart).safeDrawingPadding().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ finish() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Quitter", tint = Color.White) }
                Column(Modifier.weight(1f)) {
                    Text(titre.value, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (sousTitre.value.isNotEmpty()) Text(sousTitre.value, color = Couleurs.gris, fontSize = 13.sp, maxLines = 1)
                    if (erreur.value.isNotEmpty()) Text(erreur.value, color = Couleurs.rose, fontSize = 13.sp)
                }
                if (chapitres.value.size > 1) IconButton({ panneauChap.value = true }) { Icon(Icons.AutoMirrored.Filled.List, "Chapitres", tint = Color.White) }
                IconButton({ panneau.value = true }) { Icon(Icons.Filled.Subtitles, "Audio et sous-titres", tint = Color.White) }
            }
            // milieu : −10 s, lecture / pause, +10 s
            Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(44.dp), verticalAlignment = Alignment.CenterVertically) {
                Rond(Icons.Filled.Replay10, 46.dp) { avancer(-10_000); montrerBarre() }
                if (!attente.value || enPause.value) Rond(if (enPause.value) Icons.Filled.PlayArrow else Icons.Filled.Pause, 64.dp) { basculer() }
                else Spacer(Modifier.size(64.dp))
                Rond(Icons.Filled.Forward10, 46.dp) { avancer(10_000); montrerBarre() }
            }
            // bas : barre de progression
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().safeDrawingPadding().padding(horizontal = 16.dp, vertical = 6.dp)) {
                val d = dureeMs.longValue.coerceAtLeast(1)
                var glisse by remember { mutableStateOf<Float?>(null) }
                val f = glisse ?: (position.longValue.toFloat() / d).coerceIn(0f, 1f)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(temps((f * d).toLong()), color = Color.White, fontSize = 13.sp)
                    Slider(f, { glisse = it; montrerBarre() }, Modifier.weight(1f).padding(horizontal = 10.dp),
                        onValueChangeFinished = { glisse?.let { lecteur.seekTo((it * d).toLong()); position.longValue = (it * d).toLong() }; glisse = null },
                        colors = SliderDefaults.colors(thumbColor = Couleurs.rose, activeTrackColor = Couleurs.rose, inactiveTrackColor = Color(0x55FFFFFF)))
                    Text("−" + temps((d - (f * d).toLong()).coerceAtLeast(0)), color = Color.White, fontSize = 13.sp)
                    if (rang + 1 < file.size) IconButton({ finDuFilm() }) { Icon(Icons.Filled.SkipNext, "Suivant", tint = Color.White) }
                }
            }
        }
    }

    @Composable
    private fun Rond(icone: ImageVector, taille: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
        Box(Modifier.size(taille + 16.dp).clip(CircleShape).background(Color(0x44000000)).clickable { onClick() }, contentAlignment = Alignment.Center) {
            Icon(icone, null, tint = Color.White, modifier = Modifier.size(taille))
        }
    }

    @Composable
    private fun PanneauPistes() {
        Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable { panneau.value = false }) {
            Row(Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(0.72f).background(Color(0xF2181818)).clickable(enabled = false) {}
                .safeDrawingPadding().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Audio", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
                    LazyColumn {
                        items(pistes.filter { it.Type == "Audio" }.sortedBy { it.Index }, key = { it.Index }) { p ->
                            LignePiste(Pistes.nomAudio(p), choixAudio.value == p.Index) { choisirAudio(p.Index) }
                        }
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text("Sous-titres", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
                    LazyColumn {
                        item { LignePiste("Aucun", choixSous.value == null) { choisirSous(null) } }
                        items(pistes.filter { it.Type == "Subtitle" }.sortedBy { it.Index }, key = { it.Index }) { p ->
                            LignePiste(Pistes.nomSousTitre(p), choixSous.value == p.Index) { choisirSous(p.Index) }
                        }
                    }
                }
            }
        }
    }

    /** Chapitres du fichier : le chapitre en cours est coché ; toucher = y aller. */
    @Composable
    private fun PanneauChapitres() {
        val l = chapitres.value
        val pos = lecteur.currentPosition / 1000.0
        val enCours = l.indexOfLast { it.debut <= pos + 0.5 }.coerceAtLeast(0)
        val etat = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = (enCours - 3).coerceAtLeast(0))
        Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable { panneauChap.value = false }) {
            Column(Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(0.6f).background(Color(0xF2181818)).clickable(enabled = false) {}
                .safeDrawingPadding().padding(16.dp)) {
                Text("Chapitres", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
                LazyColumn(state = etat) {
                    items(l.size) { i ->
                        val c = l[i]
                        LignePiste("${temps((c.debut * 1000).toLong())}   ${c.titre}", i == enCours) {
                            lecteur.seekTo((c.debut * 1000).toLong()); position.longValue = (c.debut * 1000).toLong(); panneauChap.value = false
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun LignePiste(texte: String, actif: Boolean, onClick: () -> Unit) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(if (actif) Color(0x22FF1493) else Color.Transparent)
            .clickable { onClick() }.padding(horizontal = 10.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (actif) "✓" else "", color = Couleurs.rose, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(22.dp))
            Text(texte, color = Color.White, fontSize = 14.sp)
        }
    }

    private fun temps(ms: Long): String {
        val t = ms / 1000; val h = t / 3600; val m = (t / 60) % 60; val s = t % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }
}
