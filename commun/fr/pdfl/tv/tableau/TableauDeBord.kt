package fr.pdfl.tv.tableau

// Tableau de bord de l'administrateur (façon Plex), commun à l'appli TV et à l'appli PC :
// lectures en cours, débit envoyé (maison / extérieur), processeur, mémoire, temps de visionnage, dernières lectures.
// Seulement Compose « foundation » (le même code compile pour Android et pour Windows) ; les images passent par l'appli.

import kotlinx.coroutines.launch
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import fr.pdfl.tv.data.LectureEnCours
import fr.pdfl.tv.data.LigneHistorique
import fr.pdfl.tv.data.Profil
import fr.pdfl.tv.data.Tableau
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

private val ROSE = Color(0xFFFF1493)
private val VIOLET = Color(0xFF9333EA)
private val CARTE = Color(0xFF1C1C1F)
private val GRIS = Color(0xFFA1A1AA)
private val GRIS_FONCE = Color(0xFF71717A)
private val TRAIT = Color(0x22FFFFFF)

@Composable
private fun T(texte: String, taille: Int = 15, couleur: Color = Color.White, gras: Boolean = false, lignes: Int = 1, modifier: Modifier = Modifier) =
    BasicText(texte, modifier, style = TextStyle(color = couleur, fontSize = taille.sp, fontWeight = if (gras) FontWeight.Bold else FontWeight.Normal),
        maxLines = lignes, overflow = TextOverflow.Ellipsis)

/**
 * Écran complet (se recharge toutes les 2 s).
 * [image] : image d'un titre (adresse) ; [avatar] : photo de profil ; [tele] : sections sélectionnables à la télécommande.
 */
@Composable
fun TableauDeBord(
    charger: suspend () -> Tableau,
    image: @Composable (String?, Modifier) -> Unit,
    avatar: @Composable (Profil?, Modifier, Dp) -> Unit,
    tele: Boolean,
    modifier: Modifier = Modifier,
    entete: @Composable () -> Unit = {},
    /** marges sur les côtés et largeur des cartes « En cours de lecture » (plus petites sur téléphone) */
    marge: Dp = 48.dp,
    carte: Dp = 340.dp,
    /** administrateur : arrêter une lecture en cours (clé de la lecture) */
    stopper: (suspend (String) -> Unit)? = null,
) {
    val portee = rememberCoroutineScope()
    var t by remember { mutableStateOf<Tableau?>(null) }
    var erreur by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        while (true) {
            runCatching { charger() }.onSuccess { t = it; erreur = "" }.onFailure { erreur = it.message ?: "erreur" }
            delay(2000)
        }
    }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = marge, vertical = 32.dp)) {
        entete()
        if (erreur.isNotEmpty()) T("Impossible de lire le tableau de bord : $erreur" + if (erreur.contains("404") || erreur.contains("introuvable")) " (serveur PDFL à mettre à jour)" else "",
            15, ROSE, lignes = 3, modifier = Modifier.padding(top = 12.dp))
        val x = t ?: run { if (erreur.isEmpty()) T("Chargement…", 16, GRIS, modifier = Modifier.padding(top = 20.dp)); return@Column }

        // ---------- lectures en cours ----------
        Section("En cours de lecture" + if (x.lectures.isNotEmpty()) " (${x.lectures.size})" else "", tele) {
            if (x.lectures.isEmpty()) {
                Box(Modifier.padding(vertical = 10.dp).clip(RoundedCornerShape(6.dp)).background(CARTE).padding(horizontal = 22.dp, vertical = 14.dp)) {
                    T("Aucune lecture en cours", 15, GRIS)
                }
            } else LigneQuiPasse(x.lectures.map { l -> @Composable { CarteLecture(l, image, avatar, carte, stopper?.let { s -> { portee.launch { runCatching { s(l.cle) } } } }) } })
        }

        // ---------- téléchargements (C411 → qBittorrent) ----------
        if (x.telechargements.isNotEmpty()) Section("Téléchargements", tele) {
            x.telechargements.forEach { d ->
                val t = fr.pdfl.tv.data.Telechargement(d.etat, d.progression, d.vitesse, d.reste, d.sources, d.release, d.taille, d.erreur)
                Column(Modifier.padding(vertical = 6.dp).fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        T(d.titre, 16, gras = true)
                        Spacer(Modifier.width(10.dp))
                        T(fr.pdfl.tv.data.texteTelechargement(t), 14, if (d.etat == "erreur") ROSE else if (d.etat == "pret") Color(0xFF4ADE80) else Color(0xFFE4E4E7))
                        Spacer(Modifier.weight(1f))
                        T("${d.par?.nom ?: "?"} · ${quand(d.debut)}", 12, GRIS_FONCE)
                    }
                    if (t.actif) Box(Modifier.padding(top = 5.dp).fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(TRAIT)) {
                        Box(Modifier.fillMaxWidth(d.progression.coerceIn(0f, 1f)).fillMaxHeight().background(ROSE))
                    }
                    T(d.release + if (d.taille > 0) " · ${fr.pdfl.tv.data.tailleLisible(d.taille)}" else "", 12, GRIS_FONCE, modifier = Modifier.padding(top = 3.dp))
                }
            }
        }

        // ---------- stockage ----------
        if (x.disques.isNotEmpty()) Section("Stockage", tele) {
            x.disques.forEach { d ->
                val pris = if (d.total > 0) (d.total - d.libre).toFloat() / d.total else 0f
                Column(Modifier.padding(vertical = 6.dp).fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        T(d.nom, 16, gras = true)
                        Spacer(Modifier.weight(1f))
                        T("${taille(d.libre)} libres sur ${taille(d.total)}", 14, if (d.libre < 100e9) ROSE else Color.White)
                    }
                    Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(TRAIT)) {
                        Box(Modifier.fillMaxWidth(pris.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(5.dp))
                            .background(Brush.horizontalGradient(listOf(VIOLET, ROSE))))
                    }
                    T("${(pris * 100).toInt()} % utilisés · ${d.chemin}", 12, GRIS_FONCE, modifier = Modifier.padding(top = 3.dp))
                }
            }
        }

        // ---------- débit ----------
        val pas = max(1, x.pas)
        Section("Débit envoyé", tele) {
            Courbes(listOf(x.debitLocal to ROSE, x.debitDistant to VIOLET), max = plafondDebit(max(x.debitLocal.maxOrNull() ?: 0.0, x.debitDistant.maxOrNull() ?: 0.0)),
                etiquette = ::debit, pas = pas)
            Legende(listOf("Maison" to ROSE, "Extérieur" to VIOLET),
                "Moyennes : maison ${debit(x.debitLocal.average0())} · extérieur ${debit(x.debitDistant.average0())}")
        }

        // ---------- processeur ----------
        Section("Processeur" + if (x.coeurs > 0) " (${x.coeurs} cœurs)" else "", tele) {
            Courbes(listOf(x.cpuSysteme to VIOLET, x.cpuPdfl to ROSE), max = 100.0, etiquette = { "${it.toInt()} %" }, pas = pas)
            Legende(listOf("Serveur PDFL" to ROSE, "Système (NAS)" to VIOLET),
                "Moyennes : PDFL ${pct(x.cpuPdfl.average0())} · système ${pct(x.cpuSysteme.average0())}")
        }

        // ---------- mémoire ----------
        Section("Mémoire (RAM)", tele) {
            Courbes(listOf(x.ramSystemePct to VIOLET, x.ramPdflPct to ROSE), max = 100.0, etiquette = { "${it.toInt()} %" }, pas = pas)
            Legende(listOf("Serveur PDFL" to ROSE, "Système (NAS)" to VIOLET),
                "PDFL ${go(x.ramPdfl)} · système ${go(x.ramUtilisee)} sur ${go(x.ramTotale)}")
        }

        // ---------- temps de visionnage ----------
        Section("Temps de visionnage", tele) {
            if (x.visionnage.isEmpty()) T("Rien de regardé ces 30 derniers jours.", 15, GRIS, modifier = Modifier.padding(vertical = 8.dp))
            val plus = max(1, x.visionnage.maxOfOrNull { it.minutes30 } ?: 1)
            x.visionnage.forEach { v ->
                Row(Modifier.padding(vertical = 6.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    avatar(v.profil, Modifier.size(38.dp).clip(RoundedCornerShape(5.dp)), 38.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.width(170.dp)) {
                        T(v.profil?.nom ?: "?", 16, gras = true)
                        T("7 jours : ${heures(v.minutes7)}", 13, GRIS)
                    }
                    Column(Modifier.weight(1f)) {
                        Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(TRAIT)) {
                            Box(Modifier.fillMaxWidth(v.minutes30.toFloat() / plus).fillMaxHeight().clip(RoundedCornerShape(5.dp))
                                .background(Brush.horizontalGradient(listOf(VIOLET, ROSE))))
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    T("30 jours : ${heures(v.minutes30)}", 14, Color.White, modifier = Modifier.width(150.dp))
                }
            }
        }

        // ---------- dernières lectures ----------
        Section("Dernières lectures", tele) {
            if (x.historique.isEmpty()) T("Aucune lecture pour l'instant.", 15, GRIS, modifier = Modifier.padding(vertical = 8.dp))
            x.historique.forEach { h -> LigneLecture(h, image, avatar) }
        }
        Spacer(Modifier.height(40.dp))
    }
}

/** Bloc titré ; à la TV il est sélectionnable (la télécommande fait défiler la page section par section). */
@Composable
private fun Section(titre: String, tele: Boolean, contenu: @Composable ColumnScope.() -> Unit) {
    val src = remember { MutableInteractionSource() }
    val sel by src.collectIsFocusedAsState()
    Column(
        Modifier.padding(top = 26.dp).fillMaxWidth()
            .then(if (tele) Modifier.focusable(interactionSource = src) else Modifier)
            .border(2.dp, if (sel) Color(0x66FFFFFF) else Color.Transparent, RoundedCornerShape(10.dp))
            .padding(if (tele) 10.dp else 0.dp),
    ) {
        T(titre.uppercase(), 16, gras = true, modifier = Modifier.padding(bottom = 10.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(TRAIT))
        Spacer(Modifier.height(12.dp))
        contenu()
    }
}

/** Cartes les unes à côté des autres, à la ligne quand il n'y a plus de place. */
@Composable
private fun LigneQuiPasse(elements: List<@Composable () -> Unit>) {
    androidx.compose.ui.layout.Layout(content = { elements.forEach { it() } }) { mesurables, contraintes ->
        val ecart = 16.dp.roundToPx()
        val places = mesurables.map { it.measure(contraintes.copy(minWidth = 0, minHeight = 0)) }
        var x = 0; var y = 0; var hLigne = 0
        val positions = places.map { p ->
            if (x > 0 && x + p.width > contraintes.maxWidth) { x = 0; y += hLigne + ecart; hLigne = 0 }
            val pos = x to y; x += p.width + ecart; hLigne = max(hLigne, p.height); pos
        }
        layout(contraintes.maxWidth, y + hLigne) { places.forEachIndexed { i, p -> p.place(positions[i].first, positions[i].second) } }
    }
}

@Composable
private fun CarteLecture(l0: LectureEnCours, image: @Composable (String?, Modifier) -> Unit, avatar: @Composable (Profil?, Modifier, Dp) -> Unit, largeur: Dp = 340.dp,
                         stopper: (() -> Unit)? = null) {
    // temps qui avance seconde par seconde entre deux relevés du serveur (toutes les 2 s)
    val recu = remember(l0) { System.currentTimeMillis() }
    var maintenant by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(l0) { while (true) { maintenant = System.currentTimeMillis(); delay(250) } }
    val l = if (l0.pause) l0 else l0.copy(position = (l0.position + ((maintenant - recu) / 1000).toInt()).let { if (l0.duree > 0) it.coerceAtMost(l0.duree) else it })
    Column(Modifier.width(largeur).clip(RoundedCornerShape(8.dp)).background(CARTE)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black)) {
            image(l.fond, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color(0xDD000000))))
            // état : lecture / pause
            Box(Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(4.dp)).background(if (l.pause) Color(0xCC3F3F46) else ROSE)
                .padding(horizontal = 8.dp, vertical = 3.dp)) { T(if (l.pause) "⏸ En pause" else "▶ Lecture", 12, gras = true) }
            Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
                T(l.titre, 18, gras = true)
                if (l.episode != null) T(l.episode, 13, Color(0xFFE4E4E7))
            }
        }
        // progression
        Box(Modifier.fillMaxWidth().height(4.dp).background(TRAIT)) {
            if (l.duree > 0) Box(Modifier.fillMaxWidth((l.position.toFloat() / l.duree).coerceIn(0f, 1f)).fillMaxHeight().background(ROSE))
        }
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                avatar(l.profil, Modifier.size(26.dp).clip(RoundedCornerShape(4.dp)), 26.dp)
                Spacer(Modifier.width(8.dp))
                T(l.profil?.nom ?: "?", 15, gras = true)
                Spacer(Modifier.width(8.dp))
                T("· ${l.appareil}", 14, GRIS, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(6.dp))
            Ligne("Temps", "${hms(l.position)} / ${hms(l.duree)}")
            Ligne("Réseau", (if (l.local) "Maison" else "Extérieur") + " · ${l.ip}")
            val v = l.version
            if (v != null) Ligne("Qualité", (v.badges.joinToString(" · ").ifEmpty { "—" }) + if (v.debit > 0) " · ${debit(v.debit.toDouble())}" else "")
            Ligne("Envoi", "Lecture directe · ${debit(l.debit.toDouble())}")
            if (stopper != null && l.cle.isNotEmpty()) {
                // deux appuis : « Arrêter la lecture » puis « Confirmer l'arrêt »
                var confirmer by remember(l.cle) { mutableStateOf(false) }
                val src = remember { MutableInteractionSource() }
                val sel by src.collectIsFocusedAsState()
                val survol by src.collectIsHoveredAsState()
                Box(Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(6.dp))
                    .background(if (sel || survol) Color.White else if (confirmer) ROSE else Color(0x33FFFFFF))
                    .clickable(interactionSource = src, indication = null) { if (confirmer) stopper() else confirmer = true }
                    .padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                    T(if (confirmer) "Confirmer l'arrêt (la personne sera prévenue)" else "■ Arrêter la lecture", 14, if (sel || survol) Color.Black else Color.White, gras = true)
                }
                LaunchedEffect(confirmer) { if (confirmer) { delay(6000); confirmer = false } }
            }
        }
    }
}

@Composable
private fun Ligne(nom: String, valeur: String) = Row(Modifier.padding(vertical = 1.dp)) {
    T(nom, 13, GRIS_FONCE, modifier = Modifier.width(64.dp)); T(valeur, 13, Color(0xFFE4E4E7))
}

@Composable
private fun LigneLecture(h: LigneHistorique, image: @Composable (String?, Modifier) -> Unit, avatar: @Composable (Profil?, Modifier, Dp) -> Unit) {
    Row(Modifier.padding(vertical = 5.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(96.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(4.dp)).background(CARTE)) { image(h.fond, Modifier.fillMaxSize()) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            T(h.titre + (h.episode?.let { " — $it" } ?: ""), 15, gras = true)
            Row(verticalAlignment = Alignment.CenterVertically) {
                avatar(h.profil, Modifier.size(18.dp).clip(RoundedCornerShape(3.dp)), 18.dp)
                Spacer(Modifier.width(6.dp))
                T("${h.profil?.nom ?: "?"} · ${h.appareil} · ${if (h.local) "maison" else "extérieur"}", 13, GRIS)
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(horizontalAlignment = Alignment.End) {
            T(quand(h.debut), 13, Color(0xFFE4E4E7))
            if (h.duree > 0) T("${(100L * h.position / h.duree).coerceIn(0, 100)} % vu", 12, GRIS_FONCE)
        }
    }
}

@Composable
private fun Legende(elements: List<Pair<String, Color>>, droite: String) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        elements.forEach { (n, c) ->
            Box(Modifier.size(10.dp).clip(CircleShape).background(c)); Spacer(Modifier.width(6.dp))
            T(n, 13, Color(0xFFE4E4E7)); Spacer(Modifier.width(18.dp))
        }
        Spacer(Modifier.weight(1f))
        T(droite, 13, GRIS)
    }
}

/** Courbes des 3 dernières minutes (à droite = maintenant), avec graduations. */
@Composable
private fun Courbes(series: List<Pair<List<Double>, Color>>, max: Double, etiquette: (Double) -> String, pas: Int) {
    val mesure = rememberTextMeasurer()
    val style = TextStyle(color = GRIS_FONCE, fontSize = 11.sp)
    Canvas(Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF141416))) {
        val gauche = 70.dp.toPx(); val bas = size.height - 22.dp.toPx(); val haut = 10.dp.toPx(); val droite = size.width - 12.dp.toPx()
        val points = 90
        // graduations horizontales
        for (i in 0..4) {
            val v = max * i / 4; val y = bas - (bas - haut) * i / 4
            drawLine(TRAIT, Offset(gauche, y), Offset(droite, y), 1f, pathEffect = if (i == 0) null else PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
            val r = mesure.measure(etiquette(v), style)
            drawText(r, topLeft = Offset(gauche - r.size.width - 8.dp.toPx(), y - r.size.height / 2))
        }
        // temps (bas)
        listOf(0, 30, 60, 90).forEach { k ->
            val x = gauche + (droite - gauche) * k / points
            val secondes = (points - k) * pas
            val txt = if (secondes == 0) "maintenant" else if (secondes % 60 == 0) "${secondes / 60} min" else "${secondes / 60} min ${secondes % 60} s"
            val r = mesure.measure(txt, style)
            drawText(r, topLeft = Offset((x - r.size.width / 2).coerceIn(gauche, size.width - r.size.width), bas + 4.dp.toPx()))
        }
        // courbes (les points les plus récents à droite)
        series.forEach { (l, c) ->
            if (l.size < 2) return@forEach
            val chemin = Path(); val zone = Path()
            l.forEachIndexed { i, v ->
                val x = gauche + (droite - gauche) * (points - l.size + i) / (points - 1)
                val y = bas - ((v / max).coerceIn(0.0, 1.0) * (bas - haut)).toFloat()
                if (i == 0) { chemin.moveTo(x, y); zone.moveTo(x, bas); zone.lineTo(x, y) } else { chemin.lineTo(x, y); zone.lineTo(x, y) }
                if (i == l.lastIndex) { zone.lineTo(x, bas); zone.close() }
            }
            drawPath(zone, Brush.verticalGradient(listOf(c.copy(alpha = 0.28f), Color.Transparent), startY = haut, endY = bas))
            drawPath(chemin, c, style = Stroke(width = 2.5.dp.toPx(), join = StrokeJoin.Round))
        }
    }
}

// ---------------- mise en forme ----------------
private fun List<Double>.average0() = if (isEmpty()) 0.0 else average()
/** Graduation « ronde » au-dessus du débit maximal (au moins 10 Mb/s). */
private fun plafondDebit(v: Double): Double {
    val m = max(v * 1.1, 10e6)
    val p = 10.0.pow(kotlin.math.floor(log10(m)))
    val n = m / p
    return (if (n <= 2) 2.0 else if (n <= 4) 4.0 else if (n <= 5) 5.0 else 10.0).let { ceil(it) * p }
}
fun debit(bits: Double): String = when {
    bits >= 1e9 -> "%.2f Gb/s".format(Locale.FRANCE, bits / 1e9)
    bits >= 1e6 -> (if (bits >= 100e6) "%.0f Mb/s" else "%.1f Mb/s").format(Locale.FRANCE, bits / 1e6)
    bits >= 1e3 -> "%.0f kb/s".format(Locale.FRANCE, bits / 1e3)
    else -> "0 b/s"
}
private fun pct(v: Double) = "%.1f %%".format(Locale.FRANCE, v)
private fun go(o: Long) = "%.1f Go".format(Locale.FRANCE, o / 1e9)
private fun taille(o: Long) = if (o >= 1e12) "%.2f To".format(Locale.FRANCE, o / 1e12) else "%.0f Go".format(Locale.FRANCE, o / 1e9)
private fun heures(min: Int) = if (min >= 60) "${min / 60} h ${"%02d".format(min % 60)}" else "$min min"
private fun hms(s: Int): String = if (s <= 0) "0:00" else if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
private fun quand(t: Long): String {
    val j = SimpleDateFormat("yyyyMMdd", Locale.FRANCE)
    val maintenant = Date()
    val d = Date(t)
    val heure = SimpleDateFormat("HH:mm", Locale.FRANCE).format(d)
    return when (j.format(d)) {
        j.format(maintenant) -> "aujourd'hui $heure"
        j.format(Date(maintenant.time - 86400000)) -> "hier $heure"
        else -> SimpleDateFormat("d MMM", Locale.FRANCE).format(d) + " $heure"
    }
}
