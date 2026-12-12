package fr.pdfl.tv.sport

// Sport, commun aux applis TV / PC / téléphone (Compose « foundation » seul) :
//  - tableau d'un classement (page d'une ligue) ;
//  - résultat d'un match caché jusqu'au clic (pas de spoil) ;
//  - compositions dessinées sur le terrain du sport (football, rugby, basket).
// Les images (logos) sont dessinées par l'appli : paramètre « logo ».

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.pdfl.tv.data.Classement
import fr.pdfl.tv.data.Compo
import fr.pdfl.tv.data.DetailsSport
import fr.pdfl.tv.data.JoueurCompo

private val VIOLET = Color(0xFFA855F7)
private val ROSE = Color(0xFFEC4899)
private val GRIS = Color(0xFFB3B3B3)
private val GRIS_FONCE = Color(0xFF808080)

@Composable
private fun T(texte: String, taille: Int = 15, couleur: Color = Color.White, gras: Boolean = false, lignes: Int = 1,
              modifier: Modifier = Modifier, centre: Boolean = false) =
    BasicText(texte, modifier, style = TextStyle(color = couleur, fontSize = taille.sp, fontWeight = if (gras) FontWeight.Bold else FontWeight.Normal,
        textAlign = if (centre) TextAlign.Center else TextAlign.Start), maxLines = lignes, overflow = TextOverflow.Ellipsis)

/** « #ff0000 » → couleur ; sinon la couleur de repli. */
private fun couleur(hex: String?, defaut: Color): Color = runCatching {
    val h = hex!!.removePrefix("#"); Color(("ff" + h).toLong(16))
}.getOrDefault(defaut)

/** Une ligne qu'on peut sélectionner à la télécommande (cadre blanc), ou survoler à la souris. */
@Composable
private fun Selectionnable(tele: Boolean, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, contenu: @Composable BoxScope.(Boolean) -> Unit) {
    val src = remember { MutableInteractionSource() }
    val focus by src.collectIsFocusedAsState()
    val survol by src.collectIsHoveredAsState()
    val actif = focus || survol
    val m = when {
        onClick != null -> modifier.clickable(interactionSource = src, indication = null, onClick = onClick)
        tele -> modifier.focusable(interactionSource = src)
        else -> modifier
    }
    Box(m.border(2.dp, if (focus && tele) Color.White else Color.Transparent, RoundedCornerShape(8.dp))) { contenu(actif) }
}

// ---------------- classement ----------------
/** Tableau d'un classement : une table par groupe (conférences NBA…), colonnes du serveur (J, G, N, P, +/-, Pts…). */
@Composable
fun TableauClassement(c: Classement, logo: @Composable (String?, Modifier) -> Unit, tele: Boolean, marge: Dp, modifier: Modifier = Modifier) {
    val col = if (tele) 48.dp else 44.dp
    Column(modifier.padding(start = marge, end = marge, top = 6.dp, bottom = 22.dp).widthIn(max = 900.dp)) {
        T(c.titre, 20, gras = true, modifier = Modifier.padding(bottom = 10.dp))
        for (g in c.groupes) {
            if (g.nom.isNotEmpty()) T(g.nom, 16, GRIS, gras = true, modifier = Modifier.padding(top = 8.dp, bottom = 6.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                T("#", 13, GRIS_FONCE, modifier = Modifier.width(30.dp))
                T("Équipe", 13, GRIS_FONCE, modifier = Modifier.weight(1f).padding(start = 34.dp))
                c.colonnes.forEach { T(it, 13, GRIS_FONCE, gras = true, centre = true, modifier = Modifier.width(col)) }
            }
            g.lignes.forEachIndexed { i, l ->
                Selectionnable(tele, Modifier.fillMaxWidth()) { actif ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                        .background(if (actif) Color(0x33FFFFFF) else if (i % 2 == 0) Color(0x12FFFFFF) else Color.Transparent)
                        .padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        T("${l.pos}", 14, if (l.pos <= 3) Color.White else GRIS, gras = l.pos <= 3, modifier = Modifier.width(30.dp))
                        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { if (l.logo != null) logo(l.logo, Modifier.fillMaxSize()) }
                        T(l.court.ifEmpty { l.nom }, 15, modifier = Modifier.weight(1f).padding(start = 10.dp))
                        l.valeurs.forEachIndexed { k, v ->
                            val dernier = k == l.valeurs.size - 1
                            T(v, if (dernier) 15 else 14, if (dernier) Color.White else GRIS, gras = dernier, centre = true, modifier = Modifier.width(col))
                        }
                    }
                }
            }
        }
        c.note?.let { T(it, 12, GRIS_FONCE, lignes = 2, modifier = Modifier.padding(top = 8.dp)) }
    }
}

// ---------------- résultat (caché) + compositions ----------------
/**
 * Bloc d'une fiche de sport : le résultat caché derrière « Afficher le résultat » (pas de spoil), puis les compositions sur le terrain.
 * revele : état gardé par l'appli (par fiche).
 */
@Composable
fun SectionResultatSport(d: DetailsSport, logo: @Composable (String?, Modifier) -> Unit, tele: Boolean, marge: Dp, revele: MutableState<Boolean>,
                         modifier: Modifier = Modifier) {
    val r = d.resultat
    if (r == null && d.compos.size != 2) return
    Column(modifier.padding(start = marge, end = marge, top = 8.dp, bottom = 22.dp)) {
        if (r != null) {
            T(r.titre.ifEmpty { "Résultat" }, 20, gras = true, modifier = Modifier.padding(bottom = 10.dp))
            if (!revele.value) {
                Selectionnable(tele, onClick = { revele.value = true }) { actif ->
                    Row(Modifier.clip(RoundedCornerShape(8.dp)).background(if (actif) Color.White else Color(0x33FFFFFF))
                        .padding(horizontal = 18.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                        T("👁  Afficher le résultat", 16, if (actif) Color.Black else Color.White, gras = true)
                    }
                }
                T("Caché pour ne rien te gâcher : appuie pour le voir.", 13, GRIS_FONCE, modifier = Modifier.padding(top = 6.dp))
            } else {
                Selectionnable(tele, Modifier.fillMaxWidth()) { _ ->
                    Column(Modifier.widthIn(max = 900.dp)) {
                        val sc = r.score
                        if (sc != null && sc.size == 2 && r.equipes.size == 2) {
                            Row(Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0x1FFFFFFF)).padding(horizontal = 18.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                val (a, b) = r.equipes
                                Box(Modifier.size(42.dp)) { if (a.logo != null) logo(a.logo, Modifier.fillMaxSize()) }
                                T(a.nom, 18, gras = r.vainqueur == 0, modifier = Modifier.padding(start = 10.dp, end = 16.dp).widthIn(max = 260.dp))
                                T("${sc[0]}  –  ${sc[1]}", 30, gras = true)
                                T(b.nom, 18, gras = r.vainqueur == 1, modifier = Modifier.padding(start = 16.dp, end = 10.dp).widthIn(max = 260.dp))
                                Box(Modifier.size(42.dp)) { if (b.logo != null) logo(b.logo, Modifier.fillMaxSize()) }
                            }
                            if (r.etat == "en cours") T("● En cours", 13, ROSE, gras = true, modifier = Modifier.padding(top = 6.dp))
                        } else T(r.texte, 18, gras = true)
                        if (r.lignes.isNotEmpty()) Column(Modifier.padding(top = 10.dp)) {
                            for (l in r.lignes) T(l, 14, GRIS, lignes = 2, modifier = Modifier.padding(vertical = 2.dp))
                        }
                    }
                }
            }
        }
        if (d.compos.size == 2) {
            T("Compositions", 20, gras = true, modifier = Modifier.padding(top = if (r != null) 20.dp else 0.dp, bottom = 10.dp))
            Selectionnable(tele) { _ -> Terrain(d.compos, d.terrain ?: "foot", logo, revele.value || r == null) }
        }
    }
}

/** Le terrain du sport et les titulaires des deux équipes (équipe à domicile à gauche), puis les remplaçants. */
@Composable
private fun Terrain(compos: List<Compo>, sport: String, logo: @Composable (String?, Modifier) -> Unit, changements: Boolean) {
    val (a, b) = compos
    val cA = couleur(a.couleur, VIOLET).let { if (it.luminance() > 0.9f && couleur(b.couleur, ROSE).luminance() > 0.9f) VIOLET else it }
    val cB = couleur(b.couleur, ROSE).let { if (dist(it, cA) < 0.15f) couleur(b.couleur2, ROSE).let { c2 -> if (dist(c2, cA) < 0.15f) ROSE else c2 } else it }
    val ratio = when (sport) { "basket" -> 1.8f; "rugby" -> 1.6f; else -> 1.55f }
    Column(Modifier.widthIn(max = 1000.dp)) {
        // en-tête : équipe à gauche, équipe à droite (logo, nom, schéma)
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp)) { if (a.logo != null) logo(a.logo, Modifier.fillMaxSize()) }
            T(a.court.ifEmpty { a.nom } + if (a.schema.isNotEmpty()) "  ·  ${a.schema}" else "", 15, gras = true, modifier = Modifier.padding(start = 8.dp).weight(1f))
            T((if (b.schema.isNotEmpty()) "${b.schema}  ·  " else "") + b.court.ifEmpty { b.nom }, 15, gras = true, modifier = Modifier.padding(end = 8.dp))
            Box(Modifier.size(28.dp)) { if (b.logo != null) logo(b.logo, Modifier.fillMaxSize()) }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(ratio).clip(RoundedCornerShape(10.dp))) {
            Canvas(Modifier.fillMaxSize()) { when (sport) { "basket" -> parquet(); "rugby" -> pelouseRugby(); else -> pelouseFoot() } }
            val w = maxWidth; val h = maxHeight
            val rond = if (w > 700.dp) 30.dp else if (w > 450.dp) 26.dp else 20.dp
            for ((compo, c) in listOf(a to cA, b to cB)) for (j in compo.titulaires) {
                Joueur(j, c, rond, changements, Modifier.offset(x = w * j.x.toFloat() - 60.dp, y = h * j.y.toFloat() - rond / 2))
            }
        }
        // remplaçants
        if (a.remplacants.isNotEmpty() || b.remplacants.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            for ((compo, c) in listOf(a to cA, b to cB)) Column(Modifier.weight(1f).padding(end = 12.dp)) {
                T("Remplaçants · " + compo.court.ifEmpty { compo.nom }, 14, GRIS, gras = true, modifier = Modifier.padding(bottom = 4.dp))
                for (j in compo.remplacants) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 1.dp)) {
                    Box(Modifier.size(20.dp).clip(CircleShape).background(c), contentAlignment = Alignment.Center) {
                        T(j.numero, 10, if (c.luminance() > 0.6f) Color.Black else Color.White, gras = true)
                    }
                    T(j.nom + (if (changements && j.entre) "  ↑" else ""), 13, Color(0xFFDDDDDD), modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
    }
}
private fun dist(x: Color, y: Color) = (kotlin.math.abs(x.red - y.red) + kotlin.math.abs(x.green - y.green) + kotlin.math.abs(x.blue - y.blue)) / 3f

/** Un joueur : pastille aux couleurs de l'équipe avec son numéro, nom dessous (largeur 120 dp centrée sur sa place). */
@Composable
private fun Joueur(j: JoueurCompo, c: Color, rond: Dp, changements: Boolean, modifier: Modifier) {
    Column(modifier.width(120.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(rond).clip(CircleShape).background(c).border(2.dp, if (c.luminance() > 0.85f) Color(0xFF333333) else Color.White, CircleShape),
            contentAlignment = Alignment.Center) {
            T(j.numero, if (rond > 24.dp) 12 else 10, if (c.luminance() > 0.6f) Color.Black else Color.White, gras = true)
        }
        T(j.nom + if (changements && j.sorti) " ↓" else "", if (rond > 24.dp) 11 else 9, Color.White, gras = true, centre = true,
            modifier = Modifier.padding(top = 2.dp).clip(RoundedCornerShape(4.dp)).background(Color(0x99000000)).padding(horizontal = 4.dp, vertical = 1.dp))
    }
}

// ---------------- dessin des terrains (vue de dessus, équipe à domicile à gauche) ----------------
private val LIGNE = Color(0xCCFFFFFF)
private fun DrawScope.pelouseFoot() {
    val w = size.width; val h = size.height
    for (i in 0 until 12) drawRect(if (i % 2 == 0) Color(0xFF2E7D32) else Color(0xFF388E3C), Offset(w * i / 12f, 0f), Size(w / 12f + 1, h))
    val st = Stroke(width = 2.dp.toPx()); val m = w * 0.02f
    drawRect(LIGNE, Offset(m, m), Size(w - 2 * m, h - 2 * m), style = st)
    drawLine(LIGNE, Offset(w / 2, m), Offset(w / 2, h - m), 2.dp.toPx())
    drawCircle(LIGNE, h * 0.135f, Offset(w / 2, h / 2), style = st)
    drawCircle(LIGNE, 3.dp.toPx(), Offset(w / 2, h / 2))
    for (cote in listOf(0, 1)) {
        val x0 = if (cote == 0) m else w - m; val s = if (cote == 0) 1 else -1
        val sw = w * 0.157f; val sh = h * 0.593f; val pw = w * 0.052f; val ph = h * 0.27f
        drawRect(LIGNE, Offset(if (cote == 0) x0 else x0 - sw, (h - sh) / 2), Size(sw, sh), style = st)
        drawRect(LIGNE, Offset(if (cote == 0) x0 else x0 - pw, (h - ph) / 2), Size(pw, ph), style = st)
        drawCircle(LIGNE, 2.5.dp.toPx(), Offset(x0 + s * w * 0.105f, h / 2))
    }
}
private fun DrawScope.pelouseRugby() {
    val w = size.width; val h = size.height
    drawRect(Color(0xFF2E7D32), Offset.Zero, size)
    val m = w * 0.02f; val ib = w * 0.07f           // en-buts
    drawRect(Color(0xFF256628), Offset(m, m), Size(ib, h - 2 * m)); drawRect(Color(0xFF256628), Offset(w - m - ib, m), Size(ib, h - 2 * m))
    val st = Stroke(width = 2.dp.toPx())
    drawRect(LIGNE, Offset(m, m), Size(w - 2 * m, h - 2 * m), style = st)
    val jeu = w - 2 * m - 2 * ib
    for (f in listOf(0f, 0.22f, 0.5f, 0.78f, 1f)) { val x = m + ib + jeu * f; drawLine(LIGNE, Offset(x, m), Offset(x, h - m), if (f == 0.5f || f == 0f || f == 1f) 2.dp.toPx() else 1.5.dp.toPx()) }
    val tiret = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 10f))
    for (f in listOf(0.05f, 0.4f, 0.6f, 0.95f)) { val x = m + ib + jeu * f; drawLine(Color(0x99FFFFFF), Offset(x, m), Offset(x, h - m), 1.dp.toPx(), pathEffect = tiret) }
    // poteaux
    for (x in listOf(m + ib, w - m - ib)) { drawLine(Color.White, Offset(x, h * 0.46f), Offset(x, h * 0.54f), 4.dp.toPx()) }
}
private fun DrawScope.parquet() {
    val w = size.width; val h = size.height
    for (i in 0 until 16) drawRect(if (i % 2 == 0) Color(0xFFC8915A) else Color(0xFFBF8752), Offset(0f, h * i / 16f), Size(w, h / 16f + 1))
    val st = Stroke(width = 2.dp.toPx()); val m = w * 0.02f
    drawRect(Color.White, Offset(m, m), Size(w - 2 * m, h - 2 * m), style = st)
    drawLine(Color.White, Offset(w / 2, m), Offset(w / 2, h - m), 2.dp.toPx())
    drawCircle(Color.White, h * 0.12f, Offset(w / 2, h / 2), style = st)
    for (cote in listOf(0, 1)) {
        val x0 = if (cote == 0) m else w - m; val s = if (cote == 0) 1f else -1f
        val rw = w * 0.2f; val rh = h * 0.33f
        drawRect(Color(0x55A855F7), Offset(if (cote == 0) x0 else x0 - rw, (h - rh) / 2), Size(rw, rh))
        drawRect(Color.White, Offset(if (cote == 0) x0 else x0 - rw, (h - rh) / 2), Size(rw, rh), style = st)
        val panier = Offset(x0 + s * w * 0.056f, h / 2)
        drawCircle(Color(0xFFFF6D00), 6.dp.toPx(), panier, style = Stroke(2.dp.toPx()))
        // ligne à 3 points : arc autour du panier
        val r3 = h * 0.45f
        drawArc(Color.White, if (cote == 0) -68f else 112f, 136f, false, Offset(panier.x - r3, panier.y - r3), Size(2 * r3, 2 * r3), style = st)
    }
}
