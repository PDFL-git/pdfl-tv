package fr.pdfl.tv.player

import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.ui.draw.scale
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import android.content.Intent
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
import androidx.tv.material3.Text
import fr.pdfl.tv.App
import fr.pdfl.tv.data.Fiche
import fr.pdfl.tv.data.Piste
import fr.pdfl.tv.data.Pistes
import fr.pdfl.tv.data.Version
import fr.pdfl.tv.ui.Couleurs
import fr.pdfl.tv.ui.ThemePdfl
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Lecteur PDFL : fichier lu tel quel (jamais de conversion), télé calée sur la fréquence du film,
 * son envoyé tel quel à l'ampli, pistes selon la règle de la maison, commandes à la télécommande :
 * OK = pause / lecture · ← → = reculer / avancer de 10 s · ↑ ↓ (ou Menu) = audio et sous-titres · Retour = quitter.
 */
/** Repli « son décodé par l'appareil », le temps que l'appli reste ouverte. */
private var sonDecode = false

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

    // état de l'écran
    private val titre = mutableStateOf("")
    private val sousTitre = mutableStateOf("")
    private val barre = mutableStateOf(false)
    private val panneau = mutableStateOf(false)
    /** Chapitres du fichier (lus sur le serveur) et leur fenêtre. */
    private val chapitres = mutableStateOf<List<fr.pdfl.tv.data.Chapitre>>(emptyList())
    private val panneauChap = mutableStateOf(false)
    private val enPause = mutableStateOf(false)
    private val position = mutableLongStateOf(0L)
    private val dureeMs = mutableLongStateOf(0L)
    private val erreur = mutableStateOf("")
    private val choixAudio = mutableStateOf<Int?>(null)
    private val choixSous = mutableStateOf<Int?>(null)
    private var cacherBarre: Job? = null
    /** Où mettre la sélection quand la barre apparaît : « lecture » (bouton ⏯) ou « barre » (barre de progression). */
    private val focusVoulu = mutableStateOf<String?>(null)
    // infos techniques (bouton « Infos » ou touche Info de la télécommande)
    private val infos = mutableStateOf(InfosLecture.affiche)
    private val mesures = Mesures()
    private fun basculerInfos() { infos.value = !infos.value; InfosLecture.affiche = infos.value }

    // ---- sous-titres texte mal calés (décalage trouvé par le serveur) : affichés plus tard par nos soins ----
    private var decalageMs = 0L
    private val filCues = ArrayDeque<Pair<Long, List<androidx.media3.common.text.Cue>>>()
    private var vueDecalee: androidx.media3.ui.SubtitleView? = null
    private var vueNormale: androidx.media3.ui.SubtitleView? = null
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

    /** Décalage (s) de la piste de sous-titres choisie ; seuls les retards sont gérés (le serveur n'en trouve pas d'autres). */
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
        val directUrl = intent.getStringExtra("direct_url")
        enDirect = directUrl != null
        file = intent.getStringArrayListExtra("ids") ?: arrayListOf()
        if (!enDirect && file.isEmpty()) { finish(); return }

        val s = App.serveur
        val donnees = OkHttpDataSource.Factory(s.http).apply {
            if (!enDirect) setDefaultRequestProperties(mapOf("Authorization" to (s.entete() ?: "")))
        }.setTransferListener(mesures)   // octets reçus, pour le débit en direct du panneau d'infos
        // le son n'a pas pu être envoyé tel quel à l'ampli (AUDIO_TRACK_WRITE_FAILED : ampli éteint, mauvaise entrée…) :
        // son décodé par l'appareil jusqu'à ce que l'appli soit fermée (pas retenu : l'ampli peut revenir)
        compat = sonDecode
        val rendus = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(context: android.content.Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): androidx.media3.exoplayer.audio.AudioSink? =
                if (!compat) super.buildAudioSink(context, enableFloatOutput, enableAudioTrackPlaybackParams)
                else @Suppress("DEPRECATION") androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                    .setAudioCapabilities(androidx.media3.exoplayer.audio.AudioCapabilities.DEFAULT_AUDIO_CAPABILITIES)
                    .setEnableFloatOutput(enableFloatOutput).setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams).build()
        }.setEnableDecoderFallback(true)
            // décodeurs de l'appareil d'abord ; FFmpeg (dans l'appli) pour le son qu'il ne sait pas lire (DTS, TrueHD…)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
        lecteur = ExoPlayer.Builder(this, rendus)
            .setLoadControl(Tampon.controle())
            .setMediaSourceFactory(DefaultMediaSourceFactory(donnees))
            .setSeekBackIncrementMs(10_000).setSeekForwardIncrementMs(10_000)
            .build()
        lecteur.videoChangeFrameRateStrategy = C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF   // on gère nous-mêmes (Frequence)
        lecteur.addAnalyticsListener(mesures)
        lecteur.addListener(object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) { if (!pistesAppliquees && !tracks.isEmpty) { pistesAppliquees = true; appliquerPistes() } }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) dureeMs.longValue = lecteur.duration.coerceAtLeast(0)
                if (state == Player.STATE_ENDED && !enDirect) finDuFilm()
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) { enPause.value = !isPlaying }
            override fun onCues(cueGroup: androidx.media3.common.text.CueGroup) {
                if (decalageMs > 0) filCues.addLast(lecteur.currentPosition + decalageMs to cueGroup.cues)
            }
            override fun onPositionDiscontinuity(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK) { filCues.clear(); vueDecalee?.setCues(emptyList()) }
            }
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
                erreur.value = explication(error)
                barre.value = true
            }
        })

        setContent {
            val d = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density * fr.pdfl.tv.ECHELLE, d.fontScale),
            ) { ThemePdfl { Ecran() } }
        }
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

    /**
     * Prépare le titre file[rang]. Sans choix venu de la fiche : version / pistes mémorisées pour ce profil,
     * sinon règle de la maison. debutS : secondes ; négatif = reprendre là où on s'était arrêté (−5 s).
     */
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
        val e = runCatching { App.bib.fiche(file[rang]) }.getOrNull()
        if (e == null) { erreur.value = "Titre introuvable sur le serveur"; barre.value = true; return }
        element = e
        val c = e.choix
        var v: fr.pdfl.tv.data.Version = e.versions.firstOrNull { it.id == (versionDemandee ?: c.version) } ?: e.versions.firstOrNull()
            ?: run { erreur.value = "Aucun fichier pour ce titre"; barre.value = true; return }
        // image que cet appareil ne sait pas décoder (4K sur une Fire TV Stick 1080p, VC-1…) : une autre version qui passe, sinon un message clair
        if (Compatibilite.raison(v) != null) e.versions.firstOrNull { Compatibilite.raison(it) == null }?.let { v = it }
        Compatibilite.raison(v)?.let { r ->
            erreur.value = "Cet appareil ne peut pas lire ce film : $r. " + if (e.versions.size > 1) "Aucune des versions sur le NAS ne passe." else "Il faudrait une autre version du film (1080p H.264 / HEVC)."
            barre.value = true; return
        }
        source = v
        pistes = v.pistes
        chapitres.value = emptyList()
        lifecycleScope.launch { chapitres.value = runCatching { App.bib.chapitres(v.id) }.getOrDefault(emptyList()) }
        val memeVersion = versionDemandee != null || c.version == null || c.version == v.id
        val aVoulu = audioDemande ?: c.audio.takeIf { memeVersion }
        val sVoulu = sousDemande ?: c.sous.takeIf { memeVersion }
        var a = pistes.firstOrNull { it.Type == "Audio" && it.Index == aVoulu } ?: Pistes.audioParDefaut(pistes)
        // son décodé par l'appareil : une piste TrueHD / DTS ne peut pas être jouée → même langue dans un format décodable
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
        val video = pistes.firstOrNull { it.Type == "Video" }
        val fps = video?.RealFrameRate ?: 0f
        Frequence.appliquer(this, Frequence.modePour(this, fps)) {
            lecteur.setMediaItem(MediaItem.fromUri(App.bib.adresseFichier(v.id)), debut * 1000)
            lecteur.prepare()
            lecteur.play()
            demarrerSuivi()
            montrerBarre()
        }
    }

    /**
     * Le son ne passe pas (l'appareil ou l'ampli refuse TrueHD / DTS-HD…) : on retient « son décodé par l'appareil »
     * et on relance au même endroit avec une piste de la même langue que l'appareil sait décoder (E-AC-3, AC-3…).
     */
    /** Message d'erreur compréhensible : quelle piste (image ou son) et quel format l'appareil ne sait pas lire. */
    private fun explication(error: PlaybackException): String {
        val r = (error as? androidx.media3.exoplayer.ExoPlaybackException)?.takeIf { it.type == androidx.media3.exoplayer.ExoPlaybackException.TYPE_RENDERER }
        val f = r?.rendererFormat
        val mime = f?.sampleMimeType ?: ""
        val nom = when (mime) {
            "video/wvc1", "video/vc1" -> "VC-1"; androidx.media3.common.MimeTypes.VIDEO_H264 -> "H.264"; androidx.media3.common.MimeTypes.VIDEO_H265 -> "HEVC"
            androidx.media3.common.MimeTypes.VIDEO_DOLBY_VISION -> "Dolby Vision"; androidx.media3.common.MimeTypes.VIDEO_AV1 -> "AV1"
            androidx.media3.common.MimeTypes.VIDEO_MPEG2 -> "MPEG-2"; androidx.media3.common.MimeTypes.AUDIO_TRUEHD -> "TrueHD"
            androidx.media3.common.MimeTypes.AUDIO_DTS_HD, androidx.media3.common.MimeTypes.AUDIO_DTS -> "DTS"; else -> mime.substringAfter('/')
        }
        val taille = if (f != null && f.width > 0) " ${f.width}×${f.height}" else ""
        return when {
            mime.startsWith("video/") -> "Cet appareil ne sait pas lire l'image de ce fichier ($nom$taille). Essaie une autre version du film, ou un autre appareil."
            mime.startsWith("audio/") -> "Cet appareil ne sait pas lire le son de cette piste ($nom). Choisis une autre piste audio."
            else -> "Lecture impossible : ${error.errorCodeName}"
        }
    }

    private fun repliAudio(error: PlaybackException): Boolean {
        val rendu = (error as? androidx.media3.exoplayer.ExoPlaybackException)?.takeIf { it.type == androidx.media3.exoplayer.ExoPlaybackException.TYPE_RENDERER }
        val audioKo = (rendu?.rendererFormat?.sampleMimeType?.startsWith("audio/") == true) ||
            error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED ||
            (compat && error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED)
        if (!audioKo || intent.getBooleanExtra("repli", false)) return false
        val v = source ?: return false
        sonDecode = true
        val actuelle = pistes.firstOrNull { it.Type == "Audio" && it.Index == audio }
        val a = Pistes.audioCompatible(pistes, actuelle) ?: actuelle
        val st = if (a != null && a.Index != actuelle?.Index) Pistes.sousTitreSelon(pistes, a)?.Index else sous
        val pos = (lecteur.currentPosition / 1000).coerceAtLeast(0)
        startActivity(Intent(this, LecteurActivity::class.java).apply {
            putStringArrayListExtra("ids", ArrayList(file.drop(rang)))
            putExtra("version", v.id); a?.let { putExtra("audio", it.Index) }; putExtra("sous", st ?: -1)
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
        // nos pistes → groupes du lecteur, par le nom de la piste (sinon par l'ordre)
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
        // règle de la maison : les sous-titres suivent la langue de l'audio
        sous = Pistes.sousTitreSelon(pistes, pistes.firstOrNull { it.Type == "Audio" && it.Index == index })?.Index
        choixAudio.value = audio; choixSous.value = sous
        appliquerPistes(); signaler()
    }

    private fun choisirSous(index: Int?) {
        sous = index; choixSous.value = sous
        appliquerPistes(); signaler()
    }

    private fun secondes() = lecteur.currentPosition / 1000
    private fun dureeS() = (lecteur.duration.takeIf { it > 0 } ?: dureeMs.longValue) / 1000

    /** Envoie la position au serveur (« Continuer à regarder », vu à plus de 92 %). */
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
                if (++n % 20 == 0) signaler()   // toutes les 10 s, en pause aussi (le tableau de bord la montre « en pause »)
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
            // file d'attente (saga) puis épisode suivant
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
        cacherBarre = lifecycleScope.launch { delay(5000); if (lecteur.isPlaying && !panneau.value) barre.value = false }
    }

    private fun avancer(ms: Long) {
        lecteur.seekTo((lecteur.currentPosition + ms).coerceIn(0, lecteur.duration.takeIf { it > 0 } ?: Long.MAX_VALUE))
        position.longValue = lecteur.currentPosition
    }

    /**
     * Télécommande, comme Netflix : barre cachée → OK = pause / lecture, ← → = ±10 s, ↑ ↓ = afficher les commandes ;
     * commandes affichées → on se déplace dans les boutons (← → sur la barre = avancer / reculer), Retour = les cacher.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (panneau.value || panneauChap.value) {
            if (event.action == KeyEvent.ACTION_UP && event.keyCode == KeyEvent.KEYCODE_BACK) { panneau.value = false; panneauChap.value = false; montrerBarre(); focusVoulu.value = "lecture"; return true }
            if (event.keyCode == KeyEvent.KEYCODE_BACK) return true
            return super.dispatchKeyEvent(event)
        }
        val k = event.keyCode
        when (k) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> { if (event.action == KeyEvent.ACTION_DOWN) { if (lecteur.isPlaying) lecteur.pause() else lecteur.play(); montrerBarre(); signaler() }; return true }
            KeyEvent.KEYCODE_MEDIA_PLAY -> { if (event.action == KeyEvent.ACTION_DOWN) { lecteur.play(); montrerBarre() }; return true }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> { if (event.action == KeyEvent.ACTION_DOWN) { lecteur.pause(); montrerBarre() }; return true }
            KeyEvent.KEYCODE_MEDIA_REWIND -> { if (event.action == KeyEvent.ACTION_DOWN) { avancer(-10_000); montrerBarre() }; return true }
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { if (event.action == KeyEvent.ACTION_DOWN) { avancer(10_000); montrerBarre() }; return true }
            KeyEvent.KEYCODE_INFO -> { if (event.action == KeyEvent.ACTION_DOWN) basculerInfos(); return true }
            KeyEvent.KEYCODE_CAPTIONS, KeyEvent.KEYCODE_MENU -> { if (event.action == KeyEvent.ACTION_DOWN) { panneau.value = true; barre.value = true }; return true }
        }
        if (!barre.value) {
            if (k == KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(event)      // quitter le film
            if (event.action != KeyEvent.ACTION_DOWN) return true
            when (k) {
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_SPACE -> {
                    if (lecteur.isPlaying) lecteur.pause() else lecteur.play(); signaler(); focusVoulu.value = "lecture"; montrerBarre()
                }
                KeyEvent.KEYCODE_DPAD_LEFT -> { if (!enDirect) { avancer(if (event.repeatCount > 4) -30_000 else -10_000); focusVoulu.value = "barre" } else focusVoulu.value = "lecture"; montrerBarre() }
                KeyEvent.KEYCODE_DPAD_RIGHT -> { if (!enDirect) { avancer(if (event.repeatCount > 4) 30_000 else 10_000); focusVoulu.value = "barre" } else focusVoulu.value = "lecture"; montrerBarre() }
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> { focusVoulu.value = "lecture"; montrerBarre() }
            }
            return true
        }
        // commandes affichées
        if (k == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP) { barre.value = false; cacherBarre?.cancel() }
            return true
        }
        montrerBarre()
        return super.dispatchKeyEvent(event)
    }

    /** À la sortie : dernière position envoyée même si l'écran se ferme. */
    private fun signalerDernier() {
        val e = element ?: return; val v = source ?: return
        val pos = secondes(); val d = dureeS(); val a = audio; val st = sous
        // lecteur fermé : position gardée seulement après 5 s ; dans tous les cas, fin de la lecture pour le tableau de bord
        Thread { runCatching { kotlinx.coroutines.runBlocking { App.bib.signaler(e.id, v.id, pos, d, false, a, st, arret = true) } } }.start()
    }

    override fun onStop() {
        super.onStop()
        if (::lecteur.isInitialized && lecteur.isPlaying) lecteur.pause()
    }

    override fun onDestroy() {
        // l'écran d'avant a déjà relu les écrans mémorisés s'il a été recréé : on les efface
        if (isFinishing) runCatching { App.serveur.ecrireRetour("") }
        horloge.removeCallbacks(tic)
        if (::lecteur.isInitialized) {
            suivi?.cancel()
            if (!termine && lecteur.playbackState != Player.STATE_ENDED) signalerDernier()
            lecteur.release()
        }
        Frequence.remettre(this)
        super.onDestroy()
    }

    // ---------------- écran ----------------
    @Composable
    private fun Ecran() {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    player = lecteur
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    keepScreenOn = true
                    isFocusable = false
                    // 2e zone de sous-titres, pour ceux qu'on affiche en retard (SRT mal calé)
                    vueNormale = subtitleView
                    vueDecalee = androidx.media3.ui.SubtitleView(ctx).apply {
                        setUserDefaultStyle(); setUserDefaultTextSize(); visibility = android.view.View.GONE
                    }
                    overlayFrameLayout?.addView(vueDecalee, android.widget.FrameLayout.LayoutParams(-1, -1))
                    majDecalage()
                }
            }, modifier = Modifier.fillMaxSize())

            if (infos.value) PanneauInfos(this@LecteurActivity, lecteur, mesures, source, Modifier.align(Alignment.TopEnd).padding(top = 28.dp, end = 28.dp))
            AnimatedVisibility(barre.value || erreur.value.isNotEmpty(), enter = fadeIn(), exit = fadeOut()) { Commandes() }
            if (panneau.value) PanneauPistes()
            if (panneauChap.value) PanneauChapitres()
        }
    }

    /** Commandes façon Netflix (comme l'appli PC) : titre en haut, barre rose, boutons ronds, « Audio et sous-titres ». */
    @Composable
    private fun Commandes() {
        val frLecture = remember { FocusRequester() }
        val frBarre = remember { FocusRequester() }
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().fillMaxHeight(0.3f).align(Alignment.TopStart).background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent))))
            Box(Modifier.fillMaxWidth().fillMaxHeight(0.4f).align(Alignment.BottomStart).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xF0000000)))))
            Column(Modifier.padding(start = 56.dp, top = 40.dp)) {
                Text(titre.value, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                if (sousTitre.value.isNotEmpty()) Text(sousTitre.value, color = Couleurs.gris, fontSize = 18.sp)
                if (erreur.value.isNotEmpty()) Text(erreur.value, color = Couleurs.rouge, fontSize = 18.sp, modifier = Modifier.padding(top = 12.dp))
            }
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 56.dp, vertical = 36.dp)) {
                if (!enDirect) {
                    val d = dureeMs.longValue.coerceAtLeast(1)
                    val p = position.longValue
                    // barre de progression : sélectionnable, ← → pour reculer / avancer de 10 s
                    val srcBarre = remember { MutableInteractionSource() }
                    val surBarre by srcBarre.collectIsFocusedAsState()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f).height(28.dp).focusRequester(frBarre)
                            .onKeyEvent { e ->
                                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                                when (e.key) {
                                    Key.DirectionLeft -> { avancer(-10_000); true }
                                    Key.DirectionRight -> { avancer(10_000); true }
                                    Key.DirectionCenter, Key.Enter -> { if (lecteur.isPlaying) lecteur.pause() else lecteur.play(); true }
                                    else -> false
                                }
                            }
                            .focusable(interactionSource = srcBarre), contentAlignment = Alignment.CenterStart) {
                            val f = (p.toFloat() / d).coerceIn(0f, 1f)
                            val h = if (surBarre) 8.dp else 5.dp
                            Box(Modifier.fillMaxWidth().height(h).clip(RoundedCornerShape(4.dp)).background(Color(0x55FFFFFF))) {
                                Box(Modifier.fillMaxWidth(f).height(h).background(Couleurs.rouge))
                            }
                            // pastille au bout de la barre
                            Box(Modifier.fillMaxWidth(f.coerceAtLeast(0.001f)), contentAlignment = Alignment.CenterEnd) {
                                Box(Modifier.size(if (surBarre) 22.dp else 14.dp).clip(RoundedCornerShape(50)).background(if (surBarre) Color.White else Couleurs.rouge))
                            }
                        }
                        Spacer(Modifier.width(20.dp))
                        Text(temps((d - p).coerceAtLeast(0)), color = Color.White, fontSize = 18.sp)
                    }
                    Spacer(Modifier.height(18.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    BoutonLecteur(if (enPause.value) Icons.Filled.PlayArrow else Icons.Filled.Pause, null, Modifier.focusRequester(frLecture)) {
                        if (lecteur.isPlaying) lecteur.pause() else lecteur.play(); signaler()
                    }
                    if (!enDirect) {
                        BoutonLecteur(Icons.Filled.Replay10, null) { avancer(-10_000) }
                        BoutonLecteur(Icons.Filled.Forward10, null) { avancer(10_000) }
                    } else {
                        Text("● EN DIRECT", color = Couleurs.rouge, fontSize = 16.sp, fontWeight = FontWeight.Black)
                    }
                    Spacer(Modifier.width(16.dp))
                    Text(titre.value + if (sousTitre.value.isNotEmpty()) " · ${sousTitre.value}" else "", color = Color.White, fontSize = 20.sp,
                        fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
                    if (!enDirect && rang + 1 < file.size) BoutonLecteur(Icons.Filled.SkipNext, "Suivant") { finDuFilm() }
                    if (!enDirect && chapitres.value.size > 1) BoutonLecteur(Icons.AutoMirrored.Filled.List, "Chapitres") { panneauChap.value = true }
                    if (!enDirect) BoutonLecteur(Icons.Filled.Subtitles, "Audio et sous-titres") { panneau.value = true }
                    BoutonLecteur(Icons.Filled.Info, if (infos.value) "Masquer les infos" else "Infos") { basculerInfos() }
                }
            }
        }
        LaunchedEffect(focusVoulu.value, barre.value) {
            if (!barre.value) return@LaunchedEffect
            delay(80)
            runCatching { (if (!enDirect && focusVoulu.value == "barre") frBarre else frLecture).requestFocus() }
        }
    }

    @Composable
    private fun BoutonLecteur(icone: androidx.compose.ui.graphics.vector.ImageVector, texte: String?, modifier: Modifier = Modifier, onClick: () -> Unit) {
        val source = remember { MutableInteractionSource() }
        val focus by source.collectIsFocusedAsState()
        Row(
            modifier.scale(if (focus) 1.08f else 1f).clip(RoundedCornerShape(if (texte == null) 50 else 8))
                .background(if (focus) Color.White else Color(0x33FFFFFF))
                .clickable(interactionSource = source, indication = null) { onClick() }
                .padding(horizontal = if (texte == null) 12.dp else 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.tv.material3.Icon(icone, texte, tint = if (focus) Color.Black else Color.White, modifier = Modifier.size(30.dp))
            if (texte != null) { Spacer(Modifier.width(10.dp)); Text(texte, color = if (focus) Color.Black else Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
        }
    }

    @Composable
    private fun PanneauPistes() {
        val premier = remember { FocusRequester() }
        Box(Modifier.fillMaxSize().background(Color(0x99000000))) {
            Row(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(760.dp).background(Color(0xF2181818)).padding(28.dp),
                horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Audio", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 10.dp))
                    LazyColumn {
                        items(pistes.filter { it.Type == "Audio" }.sortedBy { it.Index }, key = { it.Index }) { p ->
                            LignePiste(Pistes.nomAudio(p), choixAudio.value == p.Index,
                                if (choixAudio.value == p.Index) Modifier.focusRequester(premier) else Modifier) { choisirAudio(p.Index) }
                        }
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text("Sous-titres", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 10.dp))
                    LazyColumn {
                        item { LignePiste("Aucun", choixSous.value == null, Modifier) { choisirSous(null) } }
                        items(pistes.filter { it.Type == "Subtitle" }.sortedBy { it.Index }, key = { it.Index }) { p ->
                            LignePiste(Pistes.nomSousTitre(p), choixSous.value == p.Index, Modifier) { choisirSous(p.Index) }
                        }
                    }
                }
            }
        }
        LaunchedEffect(Unit) { delay(100); runCatching { premier.requestFocus() } }
    }

    /** Liste des chapitres (à droite, comme Audio et sous-titres) : le chapitre en cours est coché ; OK = y aller. */
    @Composable
    private fun PanneauChapitres() {
        val premier = remember { FocusRequester() }
        val l = chapitres.value
        val pos = lecteur.currentPosition / 1000.0
        val enCours = l.indexOfLast { it.debut <= pos + 0.5 }.coerceAtLeast(0)
        val etat = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = (enCours - 3).coerceAtLeast(0))
        Box(Modifier.fillMaxSize().background(Color(0x99000000))) {
            Column(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(560.dp).background(Color(0xF2181818)).padding(28.dp)) {
                Text("Chapitres", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 10.dp))
                LazyColumn(state = etat) {
                    items(l.size) { i ->
                        val c = l[i]
                        LignePiste("${temps((c.debut * 1000).toLong())}   ${c.titre}", i == enCours, if (i == enCours) Modifier.focusRequester(premier) else Modifier) {
                            lecteur.seekTo((c.debut * 1000).toLong()); lecteur.play()
                            panneauChap.value = false; signaler(); focusVoulu.value = "lecture"; montrerBarre()
                        }
                    }
                }
            }
        }
        LaunchedEffect(Unit) { delay(100); runCatching { premier.requestFocus() } }
    }

    @Composable
    private fun LignePiste(texte: String, actif: Boolean, modifier: Modifier, onClick: () -> Unit) {
        val source = remember { MutableInteractionSource() }
        val focus by source.collectIsFocusedAsState()
        Row(
            modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(6.dp))
                .background(if (focus) Color.White else Color.Transparent)
                .clickable(interactionSource = source, indication = null) { onClick() }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(if (actif) "✓" else "", color = if (focus) Color.Black else Couleurs.rouge, fontSize = 18.sp, modifier = Modifier.width(26.dp))
            Text(texte, color = if (focus) Color.Black else Color.White, fontSize = 16.sp)
        }
    }

    private fun temps(ms: Long): String {
        val t = ms / 1000; val h = t / 3600; val m = (t / 60) % 60; val s = t % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }
}
