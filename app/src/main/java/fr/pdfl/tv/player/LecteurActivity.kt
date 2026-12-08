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
import fr.pdfl.tv.data.Element
import fr.pdfl.tv.data.Piste
import fr.pdfl.tv.data.Pistes
import fr.pdfl.tv.data.Source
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
@OptIn(UnstableApi::class)
class LecteurActivity : ComponentActivity() {
    private lateinit var lecteur: ExoPlayer
    private var file: List<String> = emptyList()
    private var rang = 0
    private var element: Element? = null
    private var source: Source? = null
    private var pistes: List<Piste> = emptyList()
    private var audio: Int? = null
    private var sous: Int? = null
    private var pistesAppliquees = false
    private var suivi: Job? = null

    // état de l'écran
    private val titre = mutableStateOf("")
    private val sousTitre = mutableStateOf("")
    private val barre = mutableStateOf(false)
    private val panneau = mutableStateOf(false)
    private val enPause = mutableStateOf(false)
    private val position = mutableLongStateOf(0L)
    private val dureeMs = mutableLongStateOf(0L)
    private val erreur = mutableStateOf("")
    private val choixAudio = mutableStateOf<Int?>(null)
    private val choixSous = mutableStateOf<Int?>(null)
    private var cacherBarre: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        App.preparer(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        file = intent.getStringArrayListExtra("ids") ?: arrayListOf()
        if (file.isEmpty()) { finish(); return }

        val s = App.serveur
        val donnees = OkHttpDataSource.Factory(s.http).setDefaultRequestProperties(mapOf("Authorization" to s.entete()))
        val rendus = DefaultRenderersFactory(this).setEnableDecoderFallback(true)
        lecteur = ExoPlayer.Builder(this, rendus)
            .setMediaSourceFactory(DefaultMediaSourceFactory(donnees))
            .setSeekBackIncrementMs(10_000).setSeekForwardIncrementMs(10_000)
            .build()
        lecteur.videoChangeFrameRateStrategy = C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF   // on gère nous-mêmes (Frequence)
        lecteur.addListener(object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) { if (!pistesAppliquees && !tracks.isEmpty) { pistesAppliquees = true; appliquerPistes() } }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) dureeMs.longValue = lecteur.duration.coerceAtLeast(0)
                if (state == Player.STATE_ENDED) finDuFilm()
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) { enPause.value = !isPlaying }
            override fun onPlayerError(error: PlaybackException) {
                erreur.value = "Lecture impossible : ${error.errorCodeName}"
                barre.value = true
            }
        })

        setContent { ThemePdfl { Ecran() } }
        lifecycleScope.launch { charger(intent.getStringExtra("source"), intent.getIntExtra("audio", Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE },
            intent.getIntExtra("sous", Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE }, intent.getLongExtra("debut", 0L)) }
    }

    private suspend fun charger(srcId: String?, audioDemande: Int?, sousDemande: Int?, debutTicks: Long) {
        val e = runCatching { App.bib.element(file[rang]) }.getOrNull()
        if (e == null) { erreur.value = "Film introuvable sur le serveur"; barre.value = true; return }
        element = e
        val src = e.MediaSources.firstOrNull { it.Id == srcId } ?: e.MediaSources.firstOrNull()
        if (src == null) { erreur.value = "Aucun fichier pour ce titre"; barre.value = true; return }
        source = src
        pistes = src.MediaStreams
        // règle de la maison (sauf choix fait sur la fiche)
        val a = pistes.firstOrNull { it.Type == "Audio" && it.Index == audioDemande } ?: Pistes.audioParDefaut(pistes)
        audio = a?.Index
        sous = when {
            sousDemande == -1 -> null
            sousDemande != null && pistes.any { it.Type == "Subtitle" && it.Index == sousDemande } -> sousDemande
            else -> Pistes.sousTitreSelon(pistes, a)?.Index
        }
        choixAudio.value = audio; choixSous.value = sous
        titre.value = if (e.estEpisode) (e.SeriesName ?: e.Name) else e.Name
        sousTitre.value = if (e.estEpisode) "S${e.ParentIndexNumber ?: 1} É${e.IndexNumber ?: 1} · ${e.Name}" else ""
        pistesAppliquees = false

        val video = pistes.firstOrNull { it.Type == "Video" }
        val fps = video?.RealFrameRate ?: video?.AverageFrameRate ?: 0f
        Frequence.appliquer(this, Frequence.modePour(this, fps)) {
            lecteur.setMediaItem(MediaItem.fromUri(App.bib.adresseFichier(e.Id, src.Id)), debutTicks / 10_000)
            lecteur.prepare()
            lecteur.play()
            lifecycleScope.launch { runCatching { App.bib.signalerDebut(e.Id, src.Id, audio, sous, debutTicks) } }
            demarrerSuivi()
            montrerBarre()
        }
    }

    /** Pistes de Jellyfin (numéros du fichier) → pistes du lecteur (même ordre que dans le MKV). */
    private fun appliquerPistes() {
        val groupes = lecteur.currentTracks.groups
        val ga = groupes.filter { it.type == C.TRACK_TYPE_AUDIO }
        val gt = groupes.filter { it.type == C.TRACK_TYPE_TEXT }
        val audios = pistes.filter { it.Type == "Audio" && !it.IsExternal }.sortedBy { it.Index }
        val textes = pistes.filter { it.Type == "Subtitle" && !it.IsExternal }.sortedBy { it.Index }
        val p = lecteur.trackSelectionParameters.buildUpon()
        val ia = audios.indexOfFirst { it.Index == audio }
        if (ia in ga.indices) p.setOverrideForType(TrackSelectionOverride(ga[ia].mediaTrackGroup, 0))
        val it_ = textes.indexOfFirst { it.Index == sous }
        if (sous == null || it_ !in gt.indices) p.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        else { p.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false); p.setOverrideForType(TrackSelectionOverride(gt[it_].mediaTrackGroup, 0)) }
        lecteur.trackSelectionParameters = p.build()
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

    private fun ticks() = lecteur.currentPosition * 10_000

    private fun signaler() {
        val e = element ?: return; val s = source ?: return
        val t = ticks(); val p = !lecteur.isPlaying
        lifecycleScope.launch { runCatching { App.bib.signalerProgression(e.Id, s.Id, audio, sous, t, p) } }
    }

    private fun demarrerSuivi() {
        suivi?.cancel()
        suivi = lifecycleScope.launch {
            while (true) {
                position.longValue = lecteur.currentPosition
                if (lecteur.duration > 0) dureeMs.longValue = lecteur.duration
                delay(500)
                if ((System.currentTimeMillis() / 500) % 20 == 0L) signaler()   // toutes les 10 s
            }
        }
    }

    private fun arreterEtSignaler() {
        val e = element ?: return; val s = source ?: return
        val t = ticks()
        App.bib.let { b -> lifecycleScope.launch { runCatching { b.signalerFin(e.Id, s.Id, t) } } }
    }

    private fun finDuFilm() {
        val e = element ?: return
        arreterEtSignaler()
        lifecycleScope.launch {
            if (rang + 1 < file.size) { rang++; lecteur.stop(); charger(null, null, null, 0L); return@launch }
            if (e.estEpisode && e.SeriesId != null) {
                delay(800)
                val suivant = runCatching { App.bib.prochainEpisode(e.SeriesId) }.getOrNull()
                if (suivant != null && suivant.Id != e.Id) { file = listOf(suivant.Id); rang = 0; lecteur.stop(); charger(null, null, null, 0L); return@launch }
            }
            finish()
        }
    }

    private fun montrerBarre() {
        barre.value = true
        cacherBarre?.cancel()
        cacherBarre = lifecycleScope.launch { delay(4000); if (lecteur.isPlaying && !panneau.value) barre.value = false }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (panneau.value) {
            if (event.action == KeyEvent.ACTION_UP && event.keyCode == KeyEvent.KEYCODE_BACK) { panneau.value = false; montrerBarre(); return true }
            if (event.keyCode == KeyEvent.KEYCODE_BACK) return true
            return super.dispatchKeyEvent(event)
        }
        if (event.action != KeyEvent.ACTION_DOWN) return event.keyCode != KeyEvent.KEYCODE_BACK || super.dispatchKeyEvent(event)
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_SPACE -> {
                if (lecteur.isPlaying) lecteur.pause() else lecteur.play(); montrerBarre(); signaler(); return true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY -> { lecteur.play(); montrerBarre(); return true }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> { lecteur.pause(); montrerBarre(); return true }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> {
                val pas = if (event.repeatCount > 4) 30_000L else 10_000L
                lecteur.seekTo((lecteur.currentPosition - pas).coerceAtLeast(0)); montrerBarre(); return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                val pas = if (event.repeatCount > 4) 30_000L else 10_000L
                lecteur.seekTo(lecteur.currentPosition + pas); montrerBarre(); return true
            }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_CAPTIONS -> {
                panneau.value = true; barre.value = true; return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onStop() {
        super.onStop()
        if (::lecteur.isInitialized && lecteur.isPlaying) lecteur.pause()
    }

    override fun onDestroy() {
        if (::lecteur.isInitialized) {
            arreterEtSignaler()
            suivi?.cancel()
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
                }
            }, modifier = Modifier.fillMaxSize())

            AnimatedVisibility(barre.value || erreur.value.isNotEmpty(), enter = fadeIn(), exit = fadeOut()) {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxWidth().fillMaxHeight(0.3f).align(Alignment.TopStart).background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent))))
                    Box(Modifier.fillMaxWidth().fillMaxHeight(0.35f).align(Alignment.BottomStart).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6000000)))))
                    Column(Modifier.padding(start = 56.dp, top = 40.dp)) {
                        Text(titre.value, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                        if (sousTitre.value.isNotEmpty()) Text(sousTitre.value, color = Couleurs.gris, fontSize = 18.sp)
                        if (erreur.value.isNotEmpty()) Text(erreur.value, color = Couleurs.rouge, fontSize = 18.sp, modifier = Modifier.padding(top = 12.dp))
                    }
                    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 56.dp, vertical = 40.dp)) {
                        val d = dureeMs.longValue.coerceAtLeast(1)
                        val p = position.longValue
                        Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x55FFFFFF))) {
                            Box(Modifier.fillMaxWidth((p.toFloat() / d).coerceIn(0f, 1f)).height(5.dp).background(Couleurs.rouge))
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (enPause.value) "❚❚  Pause" else "▶", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(18.dp))
                            Text("${temps(p)} / ${temps(d)}", color = Color.White, fontSize = 16.sp)
                            Spacer(Modifier.weight(1f))
                            Text("OK pause · ← → 10 s · ↑ ↓ audio et sous-titres · Retour quitter", color = Couleurs.grisFonce, fontSize = 14.sp)
                        }
                    }
                }
            }
            if (panneau.value) PanneauPistes()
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
