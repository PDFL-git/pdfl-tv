@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package fr.pdfl.mobile.ui

import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
            if (img != null) AsyncImage(img, v.titre, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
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
fun Rangee(titre: String, elements: List<Vignette>, largeur: Dp = 112.dp, ouvrir: (Vignette) -> Unit) {
    if (elements.isEmpty()) return
    Column {
        TitreSection(titre)
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(elements) { v -> Affiche(v, Modifier.width(largeur)) { ouvrir(v) } }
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
