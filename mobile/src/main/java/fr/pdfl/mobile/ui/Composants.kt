@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package fr.pdfl.mobile.ui

import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.material3.Icon
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import fr.pdfl.mobile.App
import fr.pdfl.tv.data.Badge
import fr.pdfl.tv.data.Notes
import fr.pdfl.tv.data.Profil
import fr.pdfl.tv.data.Vignette

fun couleur(hex: String): Color = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Couleurs.rose)

/** Images de profil génériques (mêmes que la TV et le PC), choisies par « g:N ». */
object Avatars {
    class Modele(val haut: Long, val bas: Long, val dessin: ImageVector)
    val liste = listOf(
        Modele(0xFFFF1493, 0xFF7A0A4A, Icons.Filled.Movie),
        Modele(0xFF2F80ED, 0xFF0B3D91, Icons.Filled.RocketLaunch),
        Modele(0xFF27AE60, 0xFF0B5E2E, Icons.Filled.EmojiNature),
        Modele(0xFFF2994A, 0xFFA34A06, Icons.Filled.LocalPizza),
        Modele(0xFF9B51E0, 0xFF4B1D85, Icons.Filled.AutoAwesome),
        Modele(0xFFEB5757, 0xFF8E1F1F, Icons.Filled.Favorite),
        Modele(0xFF56CCF2, 0xFF1C6C8C, Icons.Filled.Waves),
        Modele(0xFFF2C94C, 0xFFA07A06, Icons.Filled.Bolt),
        Modele(0xFF6FCF97, 0xFF1F7A47, Icons.Filled.Spa),
        Modele(0xFFBB6BD9, 0xFF6A2A85, Icons.Filled.MusicNote),
        Modele(0xFF333333, 0xFF0A0A0A, Icons.Filled.SportsEsports),
        Modele(0xFFFF7EB6, 0xFFB0336B, Icons.Filled.Icecream),
        Modele(0xFF2D9CDB, 0xFF114E73, Icons.Filled.SportsSoccer),
        Modele(0xFFA0522D, 0xFF4E2410, Icons.Filled.Pets),
        Modele(0xFF00B894, 0xFF00604C, Icons.Filled.Face),
        Modele(0xFFFDCB6E, 0xFFC4801A, Icons.Filled.Cake),
    )
    fun de(avatar: String?): Modele? = avatar?.takeIf { it.startsWith("g:") }?.removePrefix("g:")?.toIntOrNull()?.let { liste.getOrNull(it) }
}

/** Image d'un profil : photo envoyée, image générique ou initiale sur la couleur du profil. */
@Composable
fun ImageProfil(p: Profil?, modifier: Modifier = Modifier, taille: Dp) {
    val g = Avatars.de(p?.avatar)
    val photo = p?.let { App.bib.urlAvatar(it) }
    val c = couleur(p?.couleur ?: "#FF1493")
    Box(modifier.background(if (g != null) Brush.verticalGradient(listOf(Color(g.haut), Color(g.bas))) else Brush.linearGradient(listOf(c, c))),
        contentAlignment = Alignment.Center) {
        when {
            photo != null -> AsyncImage(photo, p.nom, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            g != null -> Image(g.dessin, null, colorFilter = ColorFilter.tint(Color.White), modifier = Modifier.fillMaxWidth(0.58f))
            else -> BasicText((p?.nom ?: "?").take(1).uppercase(), style = TextStyle(color = Color.White, fontWeight = FontWeight.Bold, fontSize = (taille.value * 0.43f).sp))
        }
    }
}

/** Logo de l'appli (image de l'administrateur, GIF possible) + « PDFL » en dégradé violet / rose. */
@Composable
fun LogoPdfl(taille: Dp, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(taille * 0.25f)) {
        val version by produceState(App.serveur.logo) { value = runCatching { App.serveur.rafraichirLogo() }.getOrDefault(App.serveur.logo) }
        if (version != null) App.serveur.urlLogo()?.let { AsyncImage(it, "logo", contentScale = ContentScale.Crop, modifier = Modifier.size(taille * 1.2f).clip(RoundedCornerShape(taille * 0.2f))) }
        BasicText(androidx.compose.ui.text.buildAnnotatedString {
            // « PDFL TV » : même taille, espace resserrée
            append("PDFL")
            withStyle(androidx.compose.ui.text.SpanStyle(fontSize = (taille.value * 0.5f).sp)) { append(" ") }
            append("TV")
        }, style = TextStyle(brush = Brush.horizontalGradient(listOf(Color(0xFFC084FC), Color(0xFFF472B6), Color(0xFFFF1493))),
            fontSize = taille.value.sp, fontWeight = FontWeight.Black), softWrap = false, maxLines = 1)
    }
}

/** Affiche (portrait 2:3) d'un titre ; sans affiche : l'image large avec le titre écrit dessus. */
@Composable
fun Affiche(v: Vignette, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(6.dp)).background(Couleurs.carte).clickable { onClick() }) {
            val img = v.affiche ?: v.fond
            if (v.sport != null && img == null) fr.pdfl.tv.sport.JaquetteSport(v.sport, Modifier.fillMaxSize())
            else if (img != null) AsyncImage(img, v.titre, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            if (v.affiche == null) Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color(0xDD000000))))
            if (v.affiche == null) Text(v.titre, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 3, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.BottomCenter).padding(6.dp))
            // pastilles : téléchargement en cours, vu, pas sur le NAS
            val t = v.telechargement
            when {
                t != null -> Pastille("⬇ ${(t * 100).toInt()} %", Couleurs.violetFonce, Modifier.align(Alignment.TopStart))
                v.vu -> Pastille("✓", Color(0xCC000000), Modifier.align(Alignment.TopEnd))
            }
            if (v.progression > 0.01f && !v.vu) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color(0x66FFFFFF))) {
                Box(Modifier.fillMaxWidth(v.progression.coerceIn(0f, 1f)).fillMaxHeight().background(Couleurs.rose))
            }
        }
        v.attente?.let { Text(it, color = Couleurs.violet, fontSize = 11.sp, maxLines = 2, lineHeight = 13.sp, modifier = Modifier.padding(top = 4.dp)) }
        v.episode?.let { Text(it, color = Couleurs.gris, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp)) }
    }
}

@Composable
fun Pastille(texte: String, fond: Color, modifier: Modifier = Modifier) =
    Text(texte, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
        modifier = modifier.padding(5.dp).clip(RoundedCornerShape(4.dp)).background(fond).padding(horizontal = 5.dp, vertical = 2.dp))

@Composable
fun TitreSection(t: String, modifier: Modifier = Modifier) =
    Text(t, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 10.dp))

/** Rangée horizontale d'affiches (on la fait glisser avec le doigt). */
@Composable
fun Rangee(titre: String, elements: List<Vignette>, largeur: Dp = 230.dp, ouvrir: (Vignette) -> Unit) {
    if (elements.isEmpty()) return
    Column {
        TitreSection(titre)
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(elements) { v -> Carte(v, Modifier.width(largeur)) { ouvrir(v) } }
        }
    }
}

/** Étiquettes techniques (4K, HDR, Atmos…). */
@Composable
fun LigneBadges(b: List<Badge>) {
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        b.forEach { x ->
            val c = when (x.k) { "dv", "hdr" -> Couleurs.jaune; "atmos" -> Couleurs.violet; "res" -> Color.White; else -> Couleurs.gris }
            Text(x.t, color = c, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(3.dp)).background(Color(0x22FFFFFF)).padding(horizontal = 6.dp, vertical = 2.dp))
        }
    }
}

/** « 2024 · 16+ · 2 h 15 · IMDb 7,8 · 🍅 92 % » */
fun ligneMeta(annee: String?, age: String, duree: String, notes: Notes?, note: Int?): String = listOfNotNull(
    annee, age.ifEmpty { null }, duree.ifEmpty { null },
    notes?.imdb?.let { "IMDb " + "%.1f".format(java.util.Locale.FRANCE, it) },
    notes?.tomatometer?.let { "🍅 $it %" },
    if (notes?.imdb == null && note != null && note > 0) "★ $note %" else null,
).joinToString("  ·  ")

fun duree(min: Int?): String = when { min == null || min <= 0 -> ""; min >= 60 -> "${min / 60} h ${"%02d".format(min % 60)}"; else -> "$min min" }

// =====================================================================================================================
// Mêmes vignettes, badges et notes que l'appli PC / TV (demande de l'utilisateur)
// =====================================================================================================================

/** Liens des logos de la fiche de prez PDFL (mêmes images que le générateur, le PC et la TV). */
object LogosPrez {
    const val DV = "https://zupimages.net/up/26/45/tz3s.png"
    const val HDR10 = "https://zupimages.net/up/26/45/h02p.jpg"
    const val HDR10PLUS = "https://zupimages.net/up/26/45/e63c.jpg"
    const val DOLBY = "https://zupimages.net/up/26/45/r0oj.png"
    const val DTS = "https://zupimages.net/up/26/45/1tcd.png"
}

private val styleBadge = TextStyle(
    fontWeight = FontWeight.Bold,
    lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
        androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.None),
)

@Composable
private fun TexteBadge(t: String, plein: Boolean, petit: Boolean) =
    Text(t, style = styleBadge.copy(fontSize = if (petit) 9.sp else 12.sp), color = if (plein) Color.White else Color(0xFFE4E4E7), maxLines = 1, softWrap = false)

/** Boîte de hauteur fixe ; pleine = violette (résolution). */
@Composable
fun PuceBadge(plein: Boolean, h: Dp, contenu: @Composable () -> Unit) {
    Row(
        Modifier.height(h)
            .background(if (plein) Color(0xFF9333EA) else Color(0x99000000), RoundedCornerShape(4.dp))
            .then(if (plein) Modifier else Modifier.border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(4.dp)))
            .padding(horizontal = if (h < 20.dp) 4.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { contenu() }
}

/** Badges : grands (fiche) avec les logos Dolby Vision / HDR10 / Dolby / DTS, petits (vignettes) en texte. */
@Composable
fun BadgesPdfl(liste: List<Badge>, modifier: Modifier = Modifier, petit: Boolean = false) {
    val h = if (petit) 15.dp else 24.dp
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(if (petit) 3.dp else 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        liste.forEach { b ->
            when {
                !petit && b.k == "res" && b.t == "4K" -> PuceBadge(true, h) { TexteBadge("4K UHD", true, false) }
                !petit && b.t == "HDR10" -> AsyncImage(LogosPrez.HDR10, "HDR10", contentScale = ContentScale.FillHeight,
                    modifier = Modifier.height(h).clip(RoundedCornerShape(4.dp)).border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(4.dp)))
                !petit && b.t == "HDR10+" -> AsyncImage(LogosPrez.HDR10PLUS, "HDR10+", contentScale = ContentScale.FillHeight,
                    modifier = Modifier.height(h).clip(RoundedCornerShape(4.dp)).border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(4.dp)))
                !petit && b.t == "DV" -> PuceBadge(false, h) {
                    AsyncImage(LogosPrez.DV, "Dolby Vision", contentScale = ContentScale.FillHeight, modifier = Modifier.height(13.dp))
                }
                !petit && (b.t == "ATMOS" || b.t == "TRUEHD") -> PuceBadge(false, h) {
                    AsyncImage(LogosPrez.DOLBY, null, contentScale = ContentScale.FillHeight, modifier = Modifier.height(11.dp))
                    Spacer(Modifier.width(5.dp)); TexteBadge(if (b.t == "ATMOS") "Dolby Atmos" else "TrueHD", false, false)
                }
                !petit && b.t.startsWith("DTS") -> PuceBadge(false, h) {
                    AsyncImage(LogosPrez.DTS, null, contentScale = ContentScale.FillHeight, modifier = Modifier.height(12.dp))
                    Spacer(Modifier.width(5.dp)); TexteBadge(b.t, false, false)
                }
                else -> PuceBadge(b.k == "res", h) { TexteBadge(b.t, b.k == "res", petit) }
            }
        }
    }
}

/** « 84 % de recommandation · IMDb 7,7 · 🍅 88 % critiques · 🍿 90 % public · 2005 · 12+ · 2 h 37 » (comme le PC). */
@Composable
fun LigneMetaPdfl(note: Int?, annee: String?, age: String, longueur: String, notes: Notes?, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (note != null && note > 0) Text("$note % de recommandation", color = Couleurs.vert, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
        notes?.imdb?.let {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.height(15.dp).background(Color(0xFFF5C518), RoundedCornerShape(3.dp)).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                    Text("IMDb", color = Color.Black, maxLines = 1, style = styleBadge.copy(fontSize = 9.sp, fontWeight = FontWeight.Black))
                }
                Text("%.1f".format(java.util.Locale.FRANCE, it), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
        notes?.tomatometer?.let { NoteRt(it, true, "critiques") }
        notes?.popcornmeter?.let { NoteRt(it, false, "public") }
        if (!annee.isNullOrEmpty()) Text(annee, color = Couleurs.gris, fontSize = 13.sp)
        val a = if (Regex("^\\d+$").matches(age)) "$age+" else age
        if (a.isNotEmpty()) Box(Modifier.height(18.dp).border(1.dp, Color(0x99FFFFFF), RoundedCornerShape(3.dp)).padding(horizontal = 5.dp), contentAlignment = Alignment.Center) {
            Text(a, color = Color.White, style = styleBadge.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium), maxLines = 1)
        }
        if (longueur.isNotEmpty()) Text(longueur, color = Couleurs.gris, fontSize = 13.sp)
    }
}

@Composable
private fun NoteRt(v: Int, tomate: Boolean, quoi: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        IconeNote(tomate, v >= 60, Modifier.size(15.dp))
        Text("$v %", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text(quoi, color = Couleurs.gris, fontSize = 11.sp)
    }
}

/** Petites icônes dessinées (pas de logo de marque) : tomate / tache verte, pot de pop-corn plein / renversé. */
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
            rotate(if (bon) 0f else -35f, androidx.compose.ui.geometry.Offset(w * 0.5f, h * 0.6f)) {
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

/** Vignette paysage comme sur le PC et la TV : image large, logo du titre, badges en haut, œil « vu », progression. */
@Composable
fun Carte(e: Vignette, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val haut = e.badges.filter { it.k.isNotEmpty() }
    BoxWithConstraints(modifier.aspectRatio(16f / 9f).clip(RoundedCornerShape(6.dp)).background(Couleurs.carte).clickable { onClick() }) {
        val l = maxWidth
        val tuile = e.type == "ligue" && e.id.startsWith("l-") && e.sport != null && e.logo != null      // ligue : tuile façon Canal+
        if (tuile) fr.pdfl.tv.sport.TuileLigue(e.sport!!, Modifier.fillMaxSize()) { m -> AsyncImage(e.logo, e.titre, contentScale = ContentScale.Fit, modifier = m) }
        else if (e.sport != null && e.equipes?.size == 2) fr.pdfl.tv.sport.TuileMatch(e.sport!!, Modifier.fillMaxSize()) { i, m -> AsyncImage(e.equipes!![i], null, contentScale = ContentScale.Fit, modifier = m) }      // match : les deux blasons
        else if (e.sport != null && e.fond == null) fr.pdfl.tv.sport.JaquetteSport(e.sport, Modifier.fillMaxSize())        // sport : jaquette de la ligue
        else if (e.fond != null) AsyncImage(e.fond, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else if (e.affiche != null) AsyncImage(e.affiche, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        if (!tuile) Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color(0xAA000000))))
        if (tuile) Unit
        else if (e.logo != null) AsyncImage(e.logo, e.titre, contentScale = ContentScale.Fit, alignment = Alignment.BottomStart,
            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp).fillMaxWidth(0.6f).height(l * 0.16f))
        else Text(e.titre, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            lineHeight = 15.sp, modifier = Modifier.align(Alignment.BottomStart).padding(start = 8.dp, top = 8.dp, bottom = 8.dp, end = if (e.nature != null) 52.dp else 8.dp))
        fr.pdfl.tv.badge.BadgeNature(e.nature, Modifier.align(Alignment.BottomEnd).padding(end = 6.dp, bottom = 7.dp), 8.sp)
        val tl = e.telechargement
        when {
            tl != null -> Pastille("⬇ ${(tl * 100).toInt()} %", Couleurs.rose, Modifier.align(Alignment.TopStart))
            e.absent -> if (e.attente != null) Pastille(e.attente!!, if (e.attente!!.startsWith("Vers")) Color(0xCC000000) else Color(0xE67C3AED), Modifier.align(Alignment.TopStart))      // pas sur le NAS : « Dès sa sortie », « Demandé » ou la date
            haut.isNotEmpty() -> BadgesPdfl(haut, Modifier.align(Alignment.TopStart).padding(5.dp), petit = true)
        }
        if (e.estEpisode && e.episode != null) Text(e.episode!!, color = Color.White, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 7.dp, top = if (haut.isEmpty()) 5.dp else 23.dp, end = 7.dp))
        if (e.vu) Icon(Icons.Filled.Visibility, "vu", tint = Color.White,
            modifier = Modifier.align(Alignment.TopEnd).padding(5.dp).size(18.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color(0x99000000)).padding(2.dp))
        val p = tl ?: e.progression.takeIf { it > 0.01f && !e.vu }
        if (p != null) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color(0x66FFFFFF))) {
            Box(Modifier.fillMaxWidth(p.coerceIn(0f, 1f)).fillMaxHeight().background(Couleurs.rose))
        }
    }
}

/** Rangée de personnes (pilotes de F1…) façon « Distribution » d'un film : photo ronde, nom, rôle. */
@Composable
fun RangeePersonnes(titre: String, elements: List<fr.pdfl.tv.data.Vignette>) {
    if (elements.isEmpty()) return
    androidx.compose.foundation.layout.Column(Modifier.padding(bottom = 12.dp)) {
        Text(titre, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 8.dp))
        androidx.compose.foundation.lazy.LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
            items(elements.size) { i ->
                val p = elements[i]
                androidx.compose.foundation.layout.Column(Modifier.width(88.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(74.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Couleurs.carte), contentAlignment = Alignment.Center) {
                        if (p.fond != null) AsyncImage(p.fond, p.titre, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        else Text(p.titre.take(1), color = Couleurs.gris, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(p.titre, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 2, lineHeight = 14.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
                    Text(p.resume, color = Couleurs.grisFonce, fontSize = 11.sp, maxLines = 2, lineHeight = 13.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
    }
}

/** Choix de la saison d'une ligue : liste qui s'ouvre comme le choix d'une piste audio (la saison affichée a liste = true). */
@Composable
fun RangeeSaisons(elements: List<fr.pdfl.tv.data.Vignette>, onChoix: (fr.pdfl.tv.data.Vignette) -> Unit) {
    if (elements.isEmpty()) return
    var ouvert by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val actuel = elements.firstOrNull { it.liste } ?: elements.first()
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(8.dp)).background(Couleurs.carte)
        .clickable { ouvert = true }.padding(horizontal = 12.dp, vertical = 7.dp)) {
        Text("Saison", color = Couleurs.grisFonce, fontSize = 10.sp)
        Text("${actuel.titre} ▾", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
    }
    if (ouvert) FenetreChoix("Saison", elements.map { it.id to it.titre }, actuel.id, { ouvert = false }) { id ->
        elements.firstOrNull { it.id == id }?.let { if (!it.liste) onChoix(it) }
    }
}
