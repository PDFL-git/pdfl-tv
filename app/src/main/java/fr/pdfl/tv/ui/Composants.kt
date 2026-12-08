package fr.pdfl.tv.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import fr.pdfl.tv.App
import fr.pdfl.tv.data.Badges
import fr.pdfl.tv.data.Element

/** Garde l'élément sélectionné à gauche / en haut (comme Netflix) au lieu de le laisser au bord. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DefilementNetflix(fraction: Float = 0.08f, contenu: @Composable () -> Unit) {
    val spec = remember(fraction) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
                offset - containerSize * fraction
        }
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec) { contenu() }
}

// ---------------- images ----------------
fun fondDe(e: Element, largeur: Int = 1280): String? {
    val s = App.serveur
    return when {
        e.BackdropImageTags.isNotEmpty() -> s.image(e.Id, "Backdrop", e.BackdropImageTags[0], largeur, 0)
        e.ParentBackdropItemId != null && e.ParentBackdropImageTags.isNotEmpty() ->
            s.image(e.ParentBackdropItemId, "Backdrop", e.ParentBackdropImageTags[0], largeur, 0)
        e.ImageTags["Thumb"] != null -> s.image(e.Id, "Thumb", e.ImageTags["Thumb"], largeur)
        e.ImageTags["Primary"] != null -> s.image(e.Id, "Primary", e.ImageTags["Primary"], largeur)
        else -> null
    }
}

fun logoDe(e: Element, largeur: Int = 600): String? = when {
    e.ImageTags["Logo"] != null -> App.serveur.image(e.Id, "Logo", e.ImageTags["Logo"], largeur)
    e.ParentLogoItemId != null && e.ParentLogoImageTag != null -> App.serveur.image(e.ParentLogoItemId, "Logo", e.ParentLogoImageTag, largeur)
    else -> null
}

fun vignetteEpisode(e: Element): String? = when {
    e.ImageTags["Primary"] != null -> App.serveur.image(e.Id, "Primary", e.ImageTags["Primary"], 640)
    else -> fondDe(e, 640)
}

fun duree(ticks: Long?): String {
    val m = ((ticks ?: 0) / 600_000_000L).toInt()
    if (m <= 0) return ""
    return if (m >= 60) "${m / 60} h ${"%02d".format(m % 60)} min" else "$m min"
}

// ---------------- badges ----------------
@Composable
fun LigneBadges(liste: List<Badges.Badge>, modifier: Modifier = Modifier, petit: Boolean = false) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(if (petit) 4.dp else 6.dp)) {
        liste.forEach { b ->
            val rouge = b.type == Badges.Type.RESOLUTION
            Text(
                b.texte,
                fontSize = if (petit) 9.sp else 12.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (rouge) Couleurs.rouge else Color(0xCC000000))
                    .then(if (rouge) Modifier else Modifier.border(1.dp, Color(0x99FFFFFF), RoundedCornerShape(3.dp)))
                    .padding(horizontal = if (petit) 4.dp else 6.dp, vertical = if (petit) 1.dp else 2.dp),
            )
        }
    }
}

// ---------------- vignette paysage (style Netflix) ----------------
@Composable
fun Carte(
    e: Element,
    modifier: Modifier = Modifier,
    largeur: Int = 260,
    auFocus: (Element) -> Unit = {},
    onClick: (Element) -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val focus by source.collectIsFocusedAsState()
    val echelle by animateFloatAsState(if (focus) 1.1f else 1f, label = "echelle")
    val badges = remember(e.Id) { Badges.de(e).filter { it.type != Badges.Type.AUTRE } }
    Box(
        modifier
            .width(largeur.dp)
            .aspectRatio(16f / 9f)
            .zIndex(if (focus) 1f else 0f)
            .scale(echelle)
            .onFocusChanged { if (it.isFocused) auFocus(e) }
            .clip(RoundedCornerShape(6.dp))
            .border(if (focus) BorderStroke(3.dp, Color.White) else BorderStroke(0.dp, Color.Transparent), RoundedCornerShape(6.dp))
            .background(Couleurs.carte)
            .clickable(interactionSource = source, indication = null) { onClick(e) },
    ) {
        val fond = fondDe(e, 640)
        if (fond != null) AsyncImage(model = fond, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x99000000)), startY = 80f)))
        val logo = logoDe(e, 400)
        if (logo != null) {
            AsyncImage(
                model = logo, contentDescription = e.Name, contentScale = ContentScale.Fit,
                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp).fillMaxWidth(0.62f).height((largeur * 0.17f).dp),
                alignment = Alignment.BottomStart,
            )
        } else {
            Text(
                if (e.estEpisode) "${e.SeriesName ?: ""}" else e.Name, color = Color.White, fontWeight = FontWeight.Bold,
                fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
            )
        }
        if (badges.isNotEmpty()) LigneBadges(badges, Modifier.align(Alignment.TopStart).padding(6.dp), petit = true)
        if (e.vu) Icon(Icons.Filled.Visibility, null, tint = Color.White,
            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp).clip(RoundedCornerShape(50)).background(Color(0x99000000)).padding(2.dp))
        if (e.progression > 0.01f && !e.vu) {
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color(0x66FFFFFF))) {
                Box(Modifier.fillMaxWidth(e.progression).height(4.dp).background(Couleurs.rouge))
            }
        }
    }
}

@Composable
fun Rangee(
    titre: String,
    elements: List<Element>,
    auFocus: (Element) -> Unit = {},
    largeur: Int = 260,
    focusPremier: FocusRequester? = null,
    onClick: (Element) -> Unit,
) {
    if (elements.isEmpty()) return
    Column(Modifier.padding(bottom = 18.dp)) {
        Text(titre, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(start = 48.dp, bottom = 10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 48.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(elements, key = { _, e -> e.Id }) { i, e ->
                Carte(e, modifier = if (i == 0 && focusPremier != null) Modifier.focusRequester(focusPremier) else Modifier,
                    largeur = largeur, auFocus = auFocus, onClick = onClick)
            }
        }
    }
}

// ---------------- boutons ----------------
@Composable
fun Bouton(
    texte: String?,
    icone: ImageVector? = null,
    principal: Boolean = false,
    actif: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val focus by source.collectIsFocusedAsState()
    val fond = when { focus -> Color.White; principal -> Color(0xE6FFFFFF); actif -> Color(0x99FFFFFF); else -> Color(0x66808080) }
    val couleur = if (focus || principal) Color.Black else Color.White
    val rond = texte == null
    Row(
        modifier
            .scale(if (focus) 1.06f else 1f)
            .clip(if (rond) RoundedCornerShape(50) else RoundedCornerShape(6.dp))
            .background(fond)
            .clickable(interactionSource = source, indication = null) { onClick() }
            .padding(horizontal = if (rond) 12.dp else 22.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icone != null) Icon(icone, null, tint = couleur, modifier = Modifier.size(24.dp))
        if (icone != null && texte != null) Spacer(Modifier.width(10.dp))
        if (texte != null) Text(texte, color = couleur, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
}
