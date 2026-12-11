package fr.pdfl.bureau

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import fr.pdfl.tv.data.Badge
import fr.pdfl.tv.data.Notes
import fr.pdfl.tv.data.Vignette
import kotlinx.coroutines.launch

fun duree(minutes: Int?): String {
    val m = minutes ?: 0
    if (m <= 0) return ""
    return if (m >= 60) "${m / 60} h ${"%02d".format(m % 60)} min" else "$m min"
}

fun couleur(hex: String): Color = runCatching { Color(java.awt.Color.decode(hex).rgb) }.getOrDefault(Couleurs.rouge)

fun Modifier.main(): Modifier = this.pointerHoverIcon(PointerIcon.Hand)

@Composable
fun LigneBadges(liste: List<Badge>, modifier: Modifier = Modifier, petit: Boolean = false) {
    // grande taille (accueil, fiche) : logos de la fiche de prez PDFL (4K UHD, Dolby Vision, HDR10, HDR10+, Dolby, DTS) ;
    // petite taille (vignettes) : texte seul
    val h = if (petit) 17.dp else 24.dp
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(if (petit) 4.dp else 7.dp), verticalAlignment = Alignment.CenterVertically) {
        liste.forEach { b ->
            when {
                !petit && b.k == "res" && b.t == "4K" -> Puce(true, h) { TexteBadge("4K UHD", true, false) }
                !petit && b.t == "HDR10" -> AsyncImage(LogosPrez.HDR10, "HDR10", contentScale = ContentScale.FillHeight,
                    modifier = Modifier.height(h).clip(RoundedCornerShape(4.dp)).border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(4.dp)))
                !petit && b.t == "HDR10+" -> AsyncImage(LogosPrez.HDR10PLUS, "HDR10+", contentScale = ContentScale.FillHeight,
                    modifier = Modifier.height(h).clip(RoundedCornerShape(4.dp)).border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(4.dp)))
                !petit && b.t == "DV" -> Puce(false, h) {
                    AsyncImage(LogosPrez.DV, "Dolby Vision", contentScale = ContentScale.FillHeight, modifier = Modifier.height(13.dp))
                }
                !petit && (b.t == "ATMOS" || b.t == "TRUEHD") -> Puce(false, h) {
                    AsyncImage(LogosPrez.DOLBY, null, contentScale = ContentScale.FillHeight, modifier = Modifier.height(11.dp))
                    Spacer(Modifier.width(5.dp)); TexteBadge(if (b.t == "ATMOS") "Dolby Atmos" else "TrueHD", false, false)
                }
                !petit && b.t.startsWith("DTS") -> Puce(false, h) {
                    AsyncImage(LogosPrez.DTS, null, contentScale = ContentScale.FillHeight, modifier = Modifier.height(12.dp))
                    Spacer(Modifier.width(5.dp)); TexteBadge(b.t, false, false)
                }
                else -> Puce(b.k == "res", h) { TexteBadge(b.t, b.k == "res", petit) }
            }
        }
    }
}

/** Liens des logos de la fiche de prez PDFL (mêmes images que le générateur). */
object LogosPrez {
    const val UHD = "https://zupimages.net/up/26/45/n0zh.png"
    const val DV = "https://zupimages.net/up/26/45/tz3s.png"
    const val HDR10 = "https://zupimages.net/up/26/45/h02p.jpg"
    const val HDR10PLUS = "https://zupimages.net/up/26/45/e63c.jpg"
    const val DOLBY = "https://zupimages.net/up/26/45/r0oj.png"
    const val DTS = "https://zupimages.net/up/26/45/1tcd.png"
}

private val styleBadge = androidx.compose.ui.text.TextStyle(
    fontWeight = FontWeight.Bold,
    lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
        androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.None),
)

@Composable
private fun TexteBadge(t: String, plein: Boolean, petit: Boolean) =
    Text(t, style = styleBadge.copy(fontSize = if (petit) 10.sp else 12.sp), color = Color.White.takeIf { plein } ?: Color(0xFFE4E4E7), maxLines = 1, softWrap = false)

/** Boîte de hauteur fixe, contenu centré (texte jamais rogné) ; pleine = violette (résolution). */
@Composable
fun Puce(plein: Boolean, h: androidx.compose.ui.unit.Dp, contenu: @Composable () -> Unit) {
    Row(
        Modifier.height(h)
            .background(if (plein) Color(0xFF9333EA) else Color(0x99000000), RoundedCornerShape(4.dp))     // résolution : violet des prez
            .then(if (plein) Modifier else Modifier.border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(4.dp)))
            .padding(horizontal = if (h < 20.dp) 5.dp else 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { contenu() }
}

/** Ligne « 84 % de recommandation · 2022 · 16+ · 2 h 10 min ». */
@Composable
fun LigneMeta(note: Int?, annee: String?, age: String, longueur: String, notes: Notes? = null) {
    // toujours sur une seule ligne : prend sa largeur naturelle, même si la colonne est plus étroite (petit écran),
    // au lieu d'écraser la durée en colonne ou de la passer à la ligne
    Row(Modifier.wrapContentWidth(Alignment.Start, unbounded = true), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (note != null && note > 0) Cellule { Text("$note % de recommandation", color = Couleurs.vert, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, softWrap = false) }
        if (notes != null) NotesPubliques(notes, 16.sp)
        val a = if (Regex("^\\d+$").matches(age)) "$age+" else age
        if (!annee.isNullOrEmpty() || a.isNotEmpty() || longueur.isNotEmpty())
            Row(Modifier.height(26.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!annee.isNullOrEmpty()) Text(annee, color = Couleurs.gris, fontSize = 16.sp, maxLines = 1, softWrap = false)
                if (a.isNotEmpty()) Box(Modifier.height(22.dp).border(1.dp, Color(0x99FFFFFF), RoundedCornerShape(3.dp)).padding(horizontal = 7.dp),
                    contentAlignment = Alignment.Center) { Text(a, color = Color.White, style = styleBadge.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium), maxLines = 1, softWrap = false) }
                if (longueur.isNotEmpty()) Text(longueur, color = Couleurs.gris, fontSize = 16.sp, maxLines = 1, softWrap = false)
            }
    }
}

/** Élément d'une ligne d'infos : même hauteur pour tous, centré verticalement. */
@Composable
private fun Cellule(contenu: @Composable () -> Unit) = Box(Modifier.height(26.dp), contentAlignment = Alignment.CenterStart) { contenu() }


/** Notes publiques : IMDb (pastille jaune), Tomatometer (critiques) et Popcornmeter (public) de Rotten Tomatoes. */
@Composable
private fun NotesPubliques(n: Notes, taille: androidx.compose.ui.unit.TextUnit) {
    n.imdb?.let {
        Row(Modifier.height(26.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.height(17.dp).background(Color(0xFFF5C518), RoundedCornerShape(3.dp)).padding(horizontal = 5.dp),
                contentAlignment = Alignment.Center) {
                Text("IMDb", color = Color.Black, maxLines = 1, softWrap = false, style = androidx.compose.ui.text.TextStyle(
                    fontSize = 11.sp, fontWeight = FontWeight.Black,
                    lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                        androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.None)))
            }
            Text(String.format(java.util.Locale.FRANCE, "%.1f", it), color = Color.White, fontSize = taille, fontWeight = FontWeight.Bold)
        }
    }
    n.tomatometer?.let { NoteRt(it, true, "critiques", taille) }
    n.popcornmeter?.let { NoteRt(it, false, "public", taille) }
}

@Composable
private fun NoteRt(v: Int, tomate: Boolean, quoi: String, taille: androidx.compose.ui.unit.TextUnit) {
    Row(Modifier.height(26.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        IconeNote(tomate, v >= 60, Modifier.size(18.dp))
        Text("$v %", color = Color.White, fontSize = taille, fontWeight = FontWeight.Bold)
        Text(quoi, color = Couleurs.gris, fontSize = taille * 0.85f)
    }
}

/**
 * Petites icônes dessinées (pas de logo de marque) : tomate rouge (critiques ≥ 60 %) ou tache verte écrasée,
 * pot de pop-corn plein (public ≥ 60 %) ou renversé.
 */
@Composable
private fun IconeNote(tomate: Boolean, bon: Boolean, modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val w = size.width; val h = size.height
        if (tomate && bon) {
            drawCircle(Color(0xFFE8341C), radius = w * 0.42f, center = androidx.compose.ui.geometry.Offset(w * 0.5f, h * 0.56f))
            drawCircle(Color(0x55FFFFFF), radius = w * 0.1f, center = androidx.compose.ui.geometry.Offset(w * 0.34f, h * 0.44f))
            val vert = Color(0xFF2E9E3E)
            for (a in listOf(-60f, 0f, 60f)) {
                val r = Math.toRadians((a - 90).toDouble())
                drawLine(vert, androidx.compose.ui.geometry.Offset(w * 0.5f, h * 0.2f),
                    androidx.compose.ui.geometry.Offset(w * 0.5f + (kotlin.math.cos(r) * w * 0.22f).toFloat(), h * 0.2f + (kotlin.math.sin(r) * w * 0.12f).toFloat() + h * 0.06f),
                    strokeWidth = w * 0.11f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
        } else if (tomate) {
            // tache écrasée : rond irrégulier + éclaboussures
            val c = Color(0xFF3BB54A)
            val p = androidx.compose.ui.graphics.Path()
            val n = 10
            for (i in 0..n) {
                val ang = 2 * Math.PI * i / n
                val r = w * (if (i % 2 == 0) 0.4f else 0.3f)
                val x = w * 0.5f + (kotlin.math.cos(ang) * r).toFloat(); val y = h * 0.55f + (kotlin.math.sin(ang) * r * 0.8f).toFloat()
                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            p.close(); drawPath(p, c)
            drawCircle(c, radius = w * 0.06f, center = androidx.compose.ui.geometry.Offset(w * 0.12f, h * 0.2f))
            drawCircle(c, radius = w * 0.05f, center = androidx.compose.ui.geometry.Offset(w * 0.88f, h * 0.25f))
        } else {
            // pot de pop-corn : rayures rouges et blanches, grains jaunes au-dessus (renversé si le public n'aime pas)
            rotate(if (bon) 0f else -35f, pivot = androidx.compose.ui.geometry.Offset(w * 0.5f, h * 0.6f)) {
                val pot = androidx.compose.ui.graphics.Path().apply {
                    moveTo(w * 0.18f, h * 0.38f); lineTo(w * 0.82f, h * 0.38f); lineTo(w * 0.7f, h * 0.96f); lineTo(w * 0.3f, h * 0.96f); close()
                }
                drawPath(pot, Color.White)
                clipPath(pot) {
                    for (k in 0..3) drawRect(if (bon) Color(0xFFE8341C) else Color(0xFF8A8A8A),
                        topLeft = androidx.compose.ui.geometry.Offset(w * (0.12f + k * 0.2f), 0f), size = androidx.compose.ui.geometry.Size(w * 0.1f, h))
                }
                if (bon) {
                    val grain = Color(0xFFFFE08A)
                    for ((x, y) in listOf(0.26f to 0.3f, 0.42f to 0.22f, 0.58f to 0.24f, 0.74f to 0.3f, 0.5f to 0.34f, 0.34f to 0.36f, 0.66f to 0.36f))
                        drawCircle(grain, radius = w * 0.11f, center = androidx.compose.ui.geometry.Offset(w * x, h * y))
                }
            }
        }
    }
}

// ---------------- vignette paysage (survol : agrandie, bouton ▶) ----------------
@Composable
fun Carte(e: Vignette, largeur: Int = 300, modifier: Modifier = Modifier, lire: ((Vignette) -> Unit)? = null, onClick: (Vignette) -> Unit) {
    val source = remember { MutableInteractionSource() }
    val survol by source.collectIsHoveredAsState()
    val echelle by animateFloatAsState(if (survol) 1.07f else 1f, label = "carte")
    // souris qui reste sur la vignette : la bande-annonce se télécharge déjà (prête en ouvrant la fiche)
    androidx.compose.runtime.LaunchedEffect(survol) { if (survol) { kotlinx.coroutines.delay(700); BandeAnnonce.precharger(e.bandeAnnonce, e.bandeAnnonceLocale) } }
    val haut = remember(e.id) { e.badges.filter { it.k.isNotEmpty() } }
    Box(
        modifier.width(largeur.dp).aspectRatio(16f / 9f).zIndex(if (survol) 1f else 0f).scale(echelle)
            .clip(RoundedCornerShape(6.dp))
            .border(if (survol) BorderStroke(2.dp, Color.White) else BorderStroke(0.dp, Color.Transparent), RoundedCornerShape(6.dp))
            .background(Couleurs.carte)
            .hoverable(source).main()
            .clickable(interactionSource = source, indication = null) { onClick(e) },
    ) {
        val tuile = e.type == "ligue" && e.id.startsWith("l-") && e.sport != null && e.logo != null      // ligue : tuile façon Canal+
        if (tuile) fr.pdfl.tv.sport.TuileLigue(e.sport!!, Modifier.fillMaxSize()) { m -> AsyncImage(e.logo, e.titre, contentScale = ContentScale.Fit, modifier = m) }
        else if (e.sport != null && e.equipes?.size == 2) fr.pdfl.tv.sport.TuileMatch(e.sport!!, Modifier.fillMaxSize()) { i, m -> AsyncImage(e.equipes!![i], null, contentScale = ContentScale.Fit, modifier = m) }      // match : les deux blasons
        else if (e.sport != null && e.fond == null) fr.pdfl.tv.sport.JaquetteSport(e.sport, Modifier.fillMaxSize())        // sport : jaquette de la ligue
        else if (e.fond != null) AsyncImage(e.fond, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        if (!tuile) Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xAA000000)), startY = 90f)))
        if (tuile) Unit
        else if (e.logo != null) AsyncImage(e.logo, e.titre, contentScale = ContentScale.Fit, alignment = Alignment.BottomStart,
            modifier = Modifier.align(Alignment.BottomStart).padding(10.dp).fillMaxWidth(0.6f).height((largeur * 0.16f).dp))
        else Text(e.titre, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 10.dp, top = 10.dp, bottom = 10.dp, end = if (e.nature != null) 70.dp else 10.dp))
        if (haut.isNotEmpty()) LigneBadges(haut, Modifier.align(Alignment.TopStart).padding(6.dp), petit = true)
        // Film / Série / Saga / Sport / Concert (caché au survol quand le bouton ▶ prend sa place)
        if (!(survol && lire != null && !e.absent && (e.type == "film" || e.estEpisode)))
            fr.pdfl.tv.badge.BadgeNature(e.nature, Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 10.dp), 10.sp)
        val tl = e.telechargement
        if (tl != null) {
            Text("⬇ ${(tl * 100).toInt()} %", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopStart).padding(6.dp).clip(RoundedCornerShape(4.dp)).background(Couleurs.rouge).padding(horizontal = 6.dp, vertical = 2.dp))
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color(0x66FFFFFF))) {
                Box(Modifier.fillMaxWidth(tl.coerceIn(0f, 1f)).height(4.dp).background(Couleurs.rouge))
            }
        } else if (e.absent) Text(e.attente ?: "Pas sur le NAS", color = Color(0xFFE4E4E7), fontSize = 11.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.TopStart).padding(6.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xB3000000)).padding(horizontal = 6.dp, vertical = 2.dp))
        if (e.estEpisode && e.episode != null) Text(e.episode, color = Color.White, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 8.dp, top = if (haut.isEmpty()) 6.dp else 26.dp, end = 8.dp))
        if (e.vu) Icon(Icons.Filled.Visibility, "vu", tint = Color.White,
            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp).clip(CircleShape).background(Color(0x99000000)).padding(2.dp))
        if (survol && lire != null && !e.absent && (e.type == "film" || e.estEpisode)) {
            Box(Modifier.align(Alignment.BottomEnd).padding(10.dp).size(40.dp).clip(CircleShape).background(Color.White)
                .main().clickable { lire(e) }, contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.PlayArrow, "Lecture", tint = Color.Black, modifier = Modifier.size(28.dp))
            }
        }
        if (e.progression > 0.01f && !e.vu) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color(0x66FFFFFF))) {
            Box(Modifier.fillMaxWidth(e.progression).height(4.dp).background(Couleurs.rouge))
        }
    }
}

/** Rangée façon Netflix : titre + vignettes qui défilent avec les flèches (au survol) ou Maj + molette. */
@Composable
fun Rangee(titre: String, elements: List<Vignette>, largeur: Int = 300, lire: ((Vignette) -> Unit)? = null,
           plus: (suspend (Int) -> List<Vignette>)? = null, onClick: (Vignette) -> Unit) {
    if (elements.isEmpty()) return
    // position gardée en revenant d'une fiche (l'ordre des vignettes ne change plus tant que l'appli est ouverte : stabiliser)
    val etat = rememberLazyListState()
    var ajout by remember(titre) { mutableStateOf(emptyList<Vignette>()) }
    var fini by remember(titre) { mutableStateOf(false) }
    val tous = remember(elements, ajout) { (elements + ajout).distinctBy { it.id } }
    // rangée sans fin : au bout (8 vignettes avant la fin), on demande la suite
    if (plus != null) androidx.compose.runtime.LaunchedEffect(titre) {
        androidx.compose.runtime.snapshotFlow { (etat.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) to etat.layoutInfo.totalItemsCount }
            .collect { (dernier, total) ->
                if (!fini && total > 0 && dernier >= total - 8) {
                    val n = (elements + ajout).distinctBy { it.id }
                    val l = runCatching { plus(n.size) }.getOrNull()
                    if (l == null) return@collect
                    val nouveaux = l.filter { v -> n.none { it.id == v.id } }
                    if (nouveaux.isEmpty()) fini = true else ajout = ajout + nouveaux
                }
            }
    }
    val portee = rememberCoroutineScope()
    val source = remember { MutableInteractionSource() }
    val survol by source.collectIsHoveredAsState()
    val pas = largeur * 3.2f * androidx.compose.ui.platform.LocalDensity.current.density
    Column(Modifier.padding(bottom = 26.dp)) {
        Text(titre, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(start = 56.dp, bottom = 8.dp))
        Box(Modifier.hoverable(source)) {
            LazyRow(state = etat, contentPadding = PaddingValues(horizontal = 56.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(tous, key = { it.id }) { e -> Carte(e, largeur, lire = lire, onClick = onClick) }
            }
            if (survol && etat.canScrollBackward) Fleche(Icons.Filled.ChevronLeft, Modifier.align(Alignment.CenterStart)) {
                portee.launch { etat.animateScrollBy(-pas) }
            }
            if (survol && etat.canScrollForward) Fleche(Icons.Filled.ChevronRight, Modifier.align(Alignment.CenterEnd)) {
                portee.launch { etat.animateScrollBy(pas) }
            }
        }
    }
}

@Composable
private fun Fleche(icone: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.width(56.dp).fillMaxHeight().background(Color(0x88000000)).main().clickable { onClick() }, contentAlignment = Alignment.Center) {
        Icon(icone, null, tint = Color.White, modifier = Modifier.size(44.dp))
    }
}

// ---------------- boutons ----------------
@Composable
fun Bouton(texte: String?, icone: ImageVector? = null, principal: Boolean = false, actif: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val survol by source.collectIsHoveredAsState()
    val rond = texte == null
    val fond = when {
        principal -> if (survol) Color(0xCCFFFFFF) else Color.White
        rond && actif -> if (survol) Color(0xCCFFFFFF) else Color.White     // activé (👍, 👎, vu, Ma liste) : rond blanc
        rond -> if (survol) Color(0x33FFFFFF) else Color(0x99141414)
        else -> if (survol) Color(0x99808080) else Color(0x666D6D6D)
    }
    val c = if (principal || (rond && actif)) Color.Black else Color.White
    Row(
        modifier.clip(if (rond) CircleShape else RoundedCornerShape(5.dp))
            .then(if (rond) Modifier.border(2.dp, if (actif || survol) Color.White else Color(0xB3FFFFFF), CircleShape) else Modifier)
            .background(fond).hoverable(source).main()
            .clickable(interactionSource = source, indication = null) { onClick() }
            .padding(horizontal = if (rond) 10.dp else 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icone != null) Icon(icone, texte, tint = c, modifier = Modifier.size(if (rond) 24.dp else 28.dp))
        if (icone != null && texte != null) Spacer(Modifier.width(8.dp))
        if (texte != null) Text(texte, color = c, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

/** Petit menu déroulant (version, audio, sous-titres, saison). */
@Composable
fun Choix(titre: String, valeur: String, options: List<Pair<String, String>>, actuel: String?, choisir: (String) -> Unit) {
    var ouvert by remember { mutableStateOf(false) }
    val source = remember { MutableInteractionSource() }
    val survol by source.collectIsHoveredAsState()
    Box {
        Column(
            Modifier.clip(RoundedCornerShape(5.dp)).background(if (survol) Color(0x55808080) else Color(0x33808080))
                .hoverable(source).main().clickable { ouvert = true }.padding(horizontal = 14.dp, vertical = 7.dp),
        ) {
            Text(titre, color = Couleurs.grisFonce, fontSize = 12.sp)
            Text("$valeur ▾", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        DropdownMenu(ouvert, onDismissRequest = { ouvert = false }, modifier = Modifier.background(Color(0xFF232323))) {
            options.forEach { (v, nom) ->
                DropdownMenuItem(
                    text = { Text((if (v == actuel) "✓  " else "     ") + nom, color = Color.White, fontSize = 15.sp) },
                    onClick = { ouvert = false; choisir(v) },
                )
            }
        }
    }
}

/** Rangée de personnes (pilotes de F1…) façon « Distribution » d'un film : photo ronde, nom, rôle. */
@Composable
fun RangeePersonnes(titre: String, elements: List<fr.pdfl.tv.data.Vignette>) {
    if (elements.isEmpty()) return
    androidx.compose.foundation.layout.Column(Modifier.padding(bottom = 22.dp)) {
        Text(titre, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(start = 56.dp, bottom = 12.dp))
        androidx.compose.foundation.lazy.LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 56.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(20.dp)) {
            items(elements.size) { i ->
                val p = elements[i]
                androidx.compose.foundation.layout.Column(Modifier.width(130.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(112.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Couleurs.carte), contentAlignment = Alignment.Center) {
                        if (p.fond != null) AsyncImage(p.fond, p.titre, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        else Text(p.titre.take(1), color = Couleurs.gris, fontSize = 36.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(p.titre, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 2,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
                    Text(p.resume, color = Couleurs.grisFonce, fontSize = 13.sp, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
    }
}

/** Boutons de saison d'une ligue (« 2026-2027 », « 2025-2026 »…) : la saison affichée est en blanc (liste = true). */
@Composable
fun RangeeSaisons(elements: List<fr.pdfl.tv.data.Vignette>, onChoix: (fr.pdfl.tv.data.Vignette) -> Unit) {
    if (elements.isEmpty()) return
    androidx.compose.foundation.layout.Row(Modifier.padding(start = 56.dp, end = 56.dp, bottom = 18.dp).horizontalScroll(androidx.compose.foundation.rememberScrollState()),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
        androidx.compose.material3.Text("Saison", color = Color(0xFFA1A1AA), fontSize = 16.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.CenterVertically).padding(end = 4.dp))
        for (v in elements) {
            val forme = RoundedCornerShape(50)
            Box(Modifier.clip(forme).background(if (v.liste) Color.White else Color(0x26FFFFFF)).border(1.dp, Color(0x55FFFFFF), forme)
                .main().clickable { onChoix(v) }.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text(v.titre, color = if (v.liste) Color.Black else Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
