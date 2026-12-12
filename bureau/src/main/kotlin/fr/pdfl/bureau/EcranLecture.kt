@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package fr.pdfl.bureau

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeDialog
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sun.jna.Native
import fr.pdfl.tv.data.Pistes
import kotlinx.coroutines.delay
import java.awt.Canvas
import java.awt.Dialog
import java.awt.Point
import java.awt.Toolkit
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.image.BufferedImage

/** Surface native où mpv dessine la vidéo ; prévient quand elle a sa fenêtre Windows (HWND). */
private class SurfaceVideo(val pret: (Long) -> Unit) : Canvas() {
    private var fait = false
    init { background = java.awt.Color.BLACK }
    override fun addNotify() {
        super.addNotify()
        if (!fait) { fait = true; pret(Native.getComponentID(this)) }
    }
}

private val curseurVide: PointerIcon by lazy {
    PointerIcon(Toolkit.getDefaultToolkit().createCustomCursor(BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB), Point(0, 0), "vide"))
}

/**
 * Fenêtre de la vidéo : fenêtre sans bordure (jamais le « plein écran exclusif » de Windows, qui réduit l'appli
 * dès qu'on clique ailleurs). Plein écran = tout l'écran ; sinon elle recouvre exactement la fenêtre de PDFL.
 * Les commandes sont dans une fenêtre transparente posée par-dessus.
 */
object FenetreLecture {
    val pleinEcran = androidx.compose.runtime.mutableStateOf(true)
    /** Augmente quand la fenêtre de lecture revient au premier plan : les commandes reprennent le clavier. */
    val focus = androidx.compose.runtime.mutableIntStateOf(0)
    private var video: javax.swing.JDialog? = null
    /** Écran où s'affiche la vidéo (pour la fréquence). */
    fun ecran(): String? = Frequence.ecranDe(video)
    private var calque: ComposeDialog? = null
    private val ecoute = object : ComponentAdapter() {
        override fun componentResized(e: ComponentEvent?) = placer()
        override fun componentMoved(e: ComponentEvent?) = placer()
    }

    fun ouvrir(d: DemandeLecture) {
        fermer()
        val principale = App.fenetre
        pleinEcran.value = Reglages.pleinEcran.value
        // fenêtre rattachée à la fenêtre principale : pas de 2e bouton « PDFL » dans la barre des tâches
        val v = javax.swing.JDialog(principale, "PDFL TV", false).apply {
            isUndecorated = true
            background = java.awt.Color.BLACK
            contentPane.background = java.awt.Color.BLACK
            iconImages = principale?.iconImages ?: emptyList()
            defaultCloseOperation = javax.swing.WindowConstants.DO_NOTHING_ON_CLOSE
            contentPane.add(SurfaceVideo { wid -> Lecteur.demarrer(d, wid) })
        }
        val c = ComposeDialog(v, Dialog.ModalityType.MODELESS).apply {
            isUndecorated = true
            isTransparent = true
            setContent { ThemePdfl { Commandes() } }
        }
        // retour sur la vidéo après un clic ailleurs : le clavier revient aux commandes
        v.addWindowListener(object : java.awt.event.WindowAdapter() {
            override fun windowActivated(e: java.awt.event.WindowEvent?) {
                javax.swing.SwingUtilities.invokeLater { devant(true); calque?.toFront(); calque?.requestFocus(); focus.intValue++ }
            }
            override fun windowDeactivated(e: java.awt.event.WindowEvent?) = quitteLAppli()
        })
        c.addWindowListener(object : java.awt.event.WindowAdapter() {
            override fun windowDeactivated(e: java.awt.event.WindowEvent?) = quitteLAppli()
        })
        c.addWindowFocusListener(object : java.awt.event.WindowAdapter() {
            override fun windowGainedFocus(e: java.awt.event.WindowEvent?) { devant(true); focus.intValue++ }
        })
        video = v; calque = c
        principale?.addComponentListener(ecoute)
        placer()
        v.isVisible = true
        c.isVisible = true
        if (pleinEcran.value) { Frequence.couvrirEcran(v); Frequence.couvrirEcran(c) }
        c.toFront()
        c.requestFocus()
    }

    fun basculer() { pleinEcran.value = !pleinEcran.value; placer() }

    fun placer() {
        val v = video ?: return
        val principale = App.fenetre
        val r = if (pleinEcran.value || principale == null || !principale.isShowing) {
            (principale?.graphicsConfiguration ?: v.graphicsConfiguration).bounds
        } else {
            val p = principale.contentPane.locationOnScreen
            java.awt.Rectangle(p.x, p.y, principale.contentPane.width, principale.contentPane.height)
        }
        v.bounds = r
        calque?.bounds = r
        if (pleinEcran.value && v.isShowing) { Frequence.couvrirEcran(v); Frequence.couvrirEcran(calque) }
        v.validate()
        devant(pleinEcran.value && (v.isActive || calque?.isActive == true || calque?.isFocused == true || !v.isShowing))
    }

    /**
     * Plein écran : vidéo et commandes « toujours au premier plan », sinon Windows laisse la barre des tâches par-dessus
     * (la fenêtre active est la fenêtre transparente des commandes, qu'il ne reconnaît pas comme plein écran).
     * Retiré dès qu'on passe à une autre appli (Alt+Tab), remis au retour.
     */
    private fun devant(oui: Boolean) {
        val v = video ?: return
        val o = oui && pleinEcran.value
        if (v.isAlwaysOnTop != o) v.isAlwaysOnTop = o
        calque?.let { if (it.isAlwaysOnTop != o) it.isAlwaysOnTop = o; if (o) it.toFront() }
    }

    private fun quitteLAppli() = javax.swing.SwingUtilities.invokeLater {
        val v = video ?: return@invokeLater
        val actif = v.isActive || calque?.isActive == true || calque?.isFocused == true
        if (!actif) devant(false)
    }

    fun fermer() {
        App.fenetre?.removeComponentListener(ecoute)
        calque?.dispose(); calque = null
        video?.dispose(); video = null
        App.fenetre?.toFront()
    }
}

/** Écran de lecture dans l'appli (fond noir) ; la vidéo est dans sa propre fenêtre sans bordure. */
@Composable
fun EcranLecture(d: DemandeLecture) {
    DisposableEffect(d.numero) {
        FenetreLecture.ouvrir(d)
        onDispose { Lecteur.arreter(); FenetreLecture.fermer() }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        CircularProgressIndicator(color = Couleurs.rouge, modifier = Modifier.align(Alignment.Center).size(56.dp))
    }
}

private fun temps(s: Long): String {
    val h = s / 3600; val m = (s / 60) % 60; val x = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, x) else "%d:%02d".format(m, x)
}

/** Commandes façon Netflix : apparaissent quand la souris bouge, disparaissent après 3 s. */
@Composable
private fun Commandes() {
    var visibles by remember { mutableStateOf(true) }
    var dernierMouvement by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var panneau by remember { mutableStateOf(false) }
    var panneauChap by remember { mutableStateOf(false) }
    val fr = remember { FocusRequester() }
    val e = EtatLecture
    fun reveiller() { dernierMouvement = System.currentTimeMillis(); visibles = true }
    LaunchedEffect(FenetreLecture.focus.intValue) { delay(80); runCatching { fr.requestFocus() } }
    LaunchedEffect(Unit) {
        delay(150); runCatching { fr.requestFocus() }
        while (true) {
            delay(300)
            if (!panneau && !e.pause.value && System.currentTimeMillis() - dernierMouvement > 3000) visibles = false
        }
    }
    val pleinEcran = FenetreLecture.pleinEcran.value
    fun basculerPleinEcran() = FenetreLecture.basculer()
    Box(
        Modifier.fillMaxSize()
            .background(Color(0x01000000))       // presque transparent : reçoit la souris partout
            .then(if (visibles) Modifier else Modifier.pointerHoverIcon(curseurVide))
            .onPointerEvent(PointerEventType.Move) { reveiller() }
            .onPointerEvent(PointerEventType.Press) { runCatching { fr.requestFocus() } }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { basculerPleinEcran() },
                    onTap = { if (panneau || panneauChap) { panneau = false; panneauChap = false } else Lecteur.pauseLecture(); reveiller() },
                )
            }
            .focusRequester(fr).focusable()
            .onPreviewKeyEvent { k ->
                if (k.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                reveiller()
                when (k.key) {
                    Key.Spacebar, Key.K, Key.MediaPlayPause -> Lecteur.pauseLecture()
                    Key.DirectionLeft, Key.J -> Lecteur.avancer(-10)
                    Key.DirectionRight, Key.L -> Lecteur.avancer(10)
                    Key.DirectionUp -> Lecteur.volume(e.volume.floatValue + 5)
                    Key.DirectionDown -> Lecteur.volume(e.volume.floatValue - 5)
                    Key.M -> Lecteur.muet(!e.muet.value)
                    Key.F, Key.Enter -> basculerPleinEcran()
                    Key.Escape -> if (panneau || panneauChap) { panneau = false; panneauChap = false } else if (FenetreLecture.pleinEcran.value) basculerPleinEcran() else Lecteur.arreter()
                    Key.Backspace -> Lecteur.arreter()
                    Key.S -> { panneau = !panneau; panneauChap = false }
                    Key.C -> if (e.chapitres.value.size > 1) { panneauChap = !panneauChap; panneau = false }
                    Key.G -> Lecteur.decaler(-250)
                    Key.H -> Lecteur.decaler(250)
                    Key.N -> if (e.suivant.value != null) Lecteur.episodeSuivant()
                    Key.I -> Reglages.changerInfos(!Reglages.infos.value)
                    else -> return@onPreviewKeyEvent false
                }
                true
            },
    ) {
        if (e.attente.value) CircularProgressIndicator(color = Couleurs.rouge, strokeWidth = 5.dp, modifier = Modifier.align(Alignment.Center).size(64.dp))
        AnimatedVisibility(visibles, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().height(140.dp).align(Alignment.TopStart).background(Brush.verticalGradient(listOf(Color(0xB3000000), Color.Transparent))))
                Box(Modifier.fillMaxWidth().height(120.dp).align(Alignment.BottomStart).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB3000000)))))
                // haut : retour
                Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconeBouton(Icons.AutoMirrored.Filled.ArrowBack, "Retour", 40) { Lecteur.arreter() }
                }
                // bas : barre de progression + boutons
                Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 32.dp, vertical = 22.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BarreProgression(Modifier.weight(1f))
                        Spacer(Modifier.width(16.dp))
                        Text(temps((e.duree.longValue - e.position.longValue).coerceAtLeast(0)), color = Color.White, fontSize = 15.sp)
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconeBouton(if (e.pause.value) Icons.Filled.PlayArrow else Icons.Filled.Pause, "Lecture / pause", 46) { Lecteur.pauseLecture() }
                        Spacer(Modifier.width(22.dp))
                        IconeBouton(Icons.Filled.Replay10, "Reculer de 10 s", 40) { Lecteur.avancer(-10) }
                        Spacer(Modifier.width(22.dp))
                        IconeBouton(Icons.Filled.Forward10, "Avancer de 10 s", 40) { Lecteur.avancer(10) }
                        Spacer(Modifier.width(22.dp))
                        Volume()
                        Spacer(Modifier.width(28.dp))
                        Text(
                            if (e.episode.value.isNotEmpty()) e.titre.value + "  ·  " + e.episode.value else e.titre.value,
                            color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        )
                        e.suivant.value?.let { s ->
                            Row(Modifier.clip(RoundedCornerShape(4.dp)).background(Color(0x33FFFFFF)).main().clickable { Lecteur.episodeSuivant() }
                                .padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.SkipNext, null, tint = Color.White, modifier = Modifier.size(28.dp))
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text("Épisode suivant", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                    Text(s, color = Couleurs.gris, fontSize = 12.sp, maxLines = 1)
                                }
                            }
                            Spacer(Modifier.width(22.dp))
                        }
                        if (e.chapitres.value.size > 1) {
                            IconeBouton(Icons.AutoMirrored.Filled.List, "Chapitres (C)", 40) { panneauChap = !panneauChap; panneau = false }
                            Spacer(Modifier.width(22.dp))
                        }
                        IconeBouton(Icons.Filled.Subtitles, "Audio et sous-titres", 40) { panneau = !panneau; panneauChap = false }
                        Spacer(Modifier.width(22.dp))
                        IconeBouton(if (pleinEcran) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen, "Plein écran", 42) { basculerPleinEcran() }
                    }
                }
                if (panneau) PanneauPistes(Modifier.align(Alignment.BottomEnd).padding(end = 32.dp, bottom = 130.dp)) { panneau = false }
                if (panneauChap) PanneauChapitres(Modifier.align(Alignment.BottomEnd).padding(end = 32.dp, bottom = 130.dp)) { panneauChap = false }
            }
        }
        // infos techniques en direct (réglage, ou touche I), comme Plex
        if (Reglages.infos.value) PanneauInfos(Modifier.align(Alignment.TopEnd).padding(top = 24.dp, end = 24.dp))
    }
}

@Composable
private fun IconeBouton(icone: ImageVector, description: String, taille: Int, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val survol by source.collectIsHoveredAsState()
    Icon(icone, description, tint = Color.White,
        modifier = Modifier.size((if (survol) taille * 1.15f else taille.toFloat()).dp).hoverable(source).main()
            .clickable(interactionSource = source, indication = null) { onClick() })
}

/** Barre rouge cliquable / glissable (comme Netflix) ; chargé devant en gris clair. */
@Composable
private fun BarreProgression(modifier: Modifier) {
    val e = EtatLecture
    val source = remember { MutableInteractionSource() }
    val survol by source.collectIsHoveredAsState()
    var survolX by remember { mutableStateOf<Float?>(null) }
    BoxWithConstraints(modifier.height(24.dp).hoverable(source).main()
        .onPointerEvent(PointerEventType.Move) { survolX = it.changes.firstOrNull()?.position?.x }
        .onPointerEvent(PointerEventType.Exit) { survolX = null }
        .pointerInput(Unit) {
            detectTapGestures { p -> val d = EtatLecture.duree.longValue; if (d > 0) Lecteur.allerA(d * (p.x / size.width).toDouble().coerceIn(0.0, 1.0)) }
        }, contentAlignment = Alignment.CenterStart) {
        val d = e.duree.longValue.coerceAtLeast(1)
        val fraction = (e.position.longValue.toFloat() / d).coerceIn(0f, 1f)
        val charge = ((e.position.longValue + e.tampon.longValue).toFloat() / d).coerceIn(0f, 1f)
        val h = if (survol) 7.dp else 4.dp
        Box(Modifier.fillMaxWidth().height(h).background(Color(0x55FFFFFF)))
        Box(Modifier.fillMaxWidth(charge).height(h).background(Color(0x88FFFFFF)))
        Box(Modifier.fillMaxWidth(fraction).height(h).background(Couleurs.rouge))
        Box(Modifier.offset(x = maxWidth * fraction - 8.dp).size(if (survol) 18.dp else 14.dp).clip(CircleShape).background(Couleurs.rouge))
        val x = survolX
        if (survol && x != null) {
            val t = (x / constraints.maxWidth.toFloat()).coerceIn(0f, 1f) * d
            Text(temps(t.toLong()), color = Color.White, fontSize = 13.sp,
                modifier = Modifier.offset(x = maxWidth * (x / constraints.maxWidth.toFloat()) - 24.dp, y = (-26).dp)
                    .background(Color(0xCC000000), RoundedCornerShape(3.dp)).padding(horizontal = 6.dp, vertical = 2.dp))
        }
    }
}

@Composable
private fun Volume() {
    val e = EtatLecture
    val source = remember { MutableInteractionSource() }
    val survol by source.collectIsHoveredAsState()
    Row(Modifier.hoverable(source)
        .onPointerEvent(PointerEventType.Scroll) { ev -> val dy = ev.changes.firstOrNull()?.scrollDelta?.y ?: 0f; Lecteur.volume(e.volume.floatValue - dy * 5) },
        verticalAlignment = Alignment.CenterVertically) {
        IconeBouton(if (e.muet.value || e.volume.floatValue <= 0f) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp, "Son", 38) {
            Lecteur.muet(!e.muet.value)
        }
        if (survol) {
            Spacer(Modifier.width(10.dp))
            BoxWithConstraints(Modifier.width(110.dp).height(20.dp).main().pointerInput(Unit) {
                detectTapGestures { p -> Lecteur.volume(100f * (p.x / size.width)) }
            }, contentAlignment = Alignment.CenterStart) {
                Box(Modifier.fillMaxWidth().height(4.dp).background(Color(0x55FFFFFF)))
                Box(Modifier.fillMaxWidth((e.volume.floatValue / 100f).coerceIn(0f, 1f)).height(4.dp).background(Color.White))
            }
        }
    }
}

/** Panneau Audio / Sous-titres (comme Netflix) ; changer l'audio fait suivre les sous-titres. */
@Composable
private fun PanneauPistes(modifier: Modifier, fermer: () -> Unit) {
    val e = EtatLecture
    val p = e.pistes.value
    Row(modifier.width(760.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xF2262626)).padding(20.dp).pointerInput(Unit) { detectTapGestures { } },
        horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        Column(Modifier.weight(1f)) {
            Text("Audio", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 10.dp))
            LazyColumn(Modifier.height(300.dp)) {
                items(p.filter { it.Type == "Audio" }.sortedBy { it.Index }, key = { it.Index }) { x ->
                    LignePiste(Pistes.nomAudio(x), e.audio.value == x.Index) { Lecteur.choisirAudio(x.Index) }
                }
            }
        }
        Column(Modifier.weight(1f)) {
            Text("Sous-titres", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 10.dp))
            LazyColumn(Modifier.height(260.dp)) {
                item { LignePiste("Aucun", e.sous.value == null) { Lecteur.choisirSous(null) } }
                items(p.filter { it.Type == "Subtitle" }.sortedBy { it.Index }, key = { it.Index }) { x ->
                    LignePiste(Pistes.nomSousTitre(x), e.sous.value == x.Index) { Lecteur.choisirSous(x.Index) }
                }
            }
            // décalage des sous-titres (touches G / H) : pour un fichier dont les sous-titres ne sont pas calés
            val d = e.decalage.longValue
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Décalage", color = Couleurs.gris, fontSize = 15.sp, modifier = Modifier.width(80.dp))
                BoutonDecalage("−") { Lecteur.decaler(-250) }
                Text(if (d == 0L) "0 s" else "%+.2f s".format(java.util.Locale.FRANCE, d / 1000.0), color = Color.White, fontSize = 15.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.width(84.dp))
                BoutonDecalage("+") { Lecteur.decaler(250) }
                val auto = Lecteur.decalageAuto()
                if (auto != 0.0 && d == 0L) Text("calé auto (%+.1f s)".format(java.util.Locale.FRANCE, auto), color = Couleurs.gris, fontSize = 13.sp, modifier = Modifier.padding(start = 12.dp))
                if (d != 0L) Text("Remettre", color = Couleurs.gris, fontSize = 14.sp, modifier = Modifier.padding(start = 12.dp).main().clickable { Lecteur.decaler(0) })
            }
        }
    }
}

/** Chapitres du fichier : le chapitre en cours est coché ; clic = y aller. */
@Composable
private fun PanneauChapitres(modifier: Modifier, fermer: () -> Unit) {
    val e = EtatLecture
    val l = e.chapitres.value
    val pos = e.position.longValue.toDouble()
    val enCours = l.indexOfLast { it.debut <= pos + 0.5 }.coerceAtLeast(0)
    val etat = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = (enCours - 3).coerceAtLeast(0))
    Column(modifier.width(460.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xF2262626)).padding(20.dp).pointerInput(Unit) { detectTapGestures { } }) {
        Text("Chapitres", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 10.dp))
        LazyColumn(Modifier.height(320.dp), state = etat) {
            items(l.size) { i ->
                val c = l[i]
                LignePiste("${temps(c.debut.toLong())}   ${c.titre}", i == enCours) { Lecteur.allerA(c.debut); fermer() }
            }
        }
    }
}

@Composable
private fun BoutonDecalage(t: String, onClick: () -> Unit) {
    Box(Modifier.size(30.dp).clip(RoundedCornerShape(4.dp)).background(Color(0x33FFFFFF)).main().clickable { onClick() }, contentAlignment = Alignment.Center) {
        Text(t, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun LignePiste(t: String, actif: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val survol by source.collectIsHoveredAsState()
    Row(Modifier.fillMaxWidth().hoverable(source).main().clickable(interactionSource = source, indication = null) { onClick() }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(if (actif) "✓" else "", color = Color.White, fontSize = 16.sp, modifier = Modifier.width(26.dp))
        Text(t, color = if (actif || survol) Color.White else Couleurs.gris, fontSize = 16.sp, fontWeight = if (actif) FontWeight.Bold else FontWeight.Normal)
    }
}


/** Infos techniques de la lecture, relues chaque seconde (fréquence de l'écran, décodage, images perdues, débit…). */
@Composable
private fun PanneauInfos(modifier: Modifier) {
    var lignes by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    LaunchedEffect(Unit) {
        while (true) {
            lignes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { Lecteur.infos() }.getOrDefault(emptyList()) }
            kotlinx.coroutines.delay(1000)
        }
    }
    Column(modifier.width(470.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xD9000000)).padding(16.dp)) {
        Text("Infos de lecture  (touche I)", color = Couleurs.rouge, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
        lignes.forEach { (k, v) ->
            if (k.isEmpty()) Spacer(Modifier.height(6.dp))
            else Row(Modifier.padding(vertical = 1.dp)) {
                Text(k, color = Couleurs.gris, fontSize = 13.sp, modifier = Modifier.width(150.dp))
                Text(v, color = Color.White, fontSize = 13.sp)
            }
        }
    }
}
