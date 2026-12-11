@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package fr.pdfl.tv.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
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
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.focus.focusProperties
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
import fr.pdfl.tv.data.Badge
import fr.pdfl.tv.data.Vignette

/** Garde l'élément sélectionné à gauche / en haut (comme Netflix) au lieu de le laisser au bord.
 *  decalage : place gardée en plus au-dessus de l'élément (titre de la rangée de l'accueil), seulement pour le défilement vertical
 *  (les rangées remettent un défilement sans décalage pour leurs vignettes, voir Rangee). */
@OptIn(ExperimentalFoundationApi::class)
class SpecNetflix(val fraction: Float, val figer: () -> Boolean, val unCran: Boolean, val decalagePx: Float) : BringIntoViewSpec {
    // figer() : l'élément sélectionné est déjà entièrement visible → on ne bouge pas (fiche gardée en haut)
    // unCran : on ne défile que de ce qu'il faut pour voir l'élément en entier (fiche : descendre d'un cran)
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val marge = containerSize * fraction
        val visible = offset >= 0f && offset + size <= containerSize
        return when {
            figer() && visible -> 0f
            !unCran -> offset - marge - decalagePx
            offset >= marge && offset + size <= containerSize - marge -> 0f
            offset + size > containerSize - marge && size + 2 * marge <= containerSize -> offset + size - containerSize + marge
            else -> offset - marge
        }
    }
    fun sansDecalage() = SpecNetflix(fraction, figer, unCran, 0f)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DefilementNetflix(fraction: Float = 0.08f, figer: () -> Boolean = { false }, unCran: Boolean = false,
                      decalage: androidx.compose.ui.unit.Dp = 0.dp, contenu: @Composable () -> Unit) {
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { decalage.toPx() }
    val spec = remember(fraction, unCran, px) { SpecNetflix(fraction, figer, unCran, px) }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec) { contenu() }
}

fun duree(minutes: Int?): String {
    val m = minutes ?: 0
    if (m <= 0) return ""
    return if (m >= 60) "${m / 60} h ${"%02d".format(m % 60)} min" else "$m min"
}

fun couleur(hex: String): Color = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Couleurs.rouge)

// ---------------- badges ----------------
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
    Text(t, style = styleBadge.copy(fontSize = if (petit) 9.sp else 12.sp), color = Color.White.takeIf { plein } ?: Color(0xFFE4E4E7), maxLines = 1, softWrap = false)

/** true sur l'accueil et Découvrir : la vignette sélectionnée règle le son de la bande-annonce de fond. */
val LocalSonSurCartes = androidx.compose.runtime.staticCompositionLocalOf { false }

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

// ---------------- vignette paysage (style Netflix) ----------------
@Composable
fun Carte(
    e: Vignette,
    modifier: Modifier = Modifier,
    largeur: Int = 260,
    auFocus: (Vignette) -> Unit = {},
    onClick: (Vignette) -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val focus by source.collectIsFocusedAsState()
    val echelle by animateFloatAsState(if (focus) 1.1f else 1f, label = "echelle")
    val haut = remember(e.id) { e.badges.filter { it.k.isNotEmpty() } }
    // accueil / Découvrir : son de la bande-annonce de fond réglé depuis la vignette
    // (appui long sur OK, ou Lecture / Pause de la télécommande)
    val sonIci = LocalSonSurCartes.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var appuiLong by remember { mutableStateOf(false) }
    Box(
        modifier
            .then(if (!sonIci) Modifier else Modifier.onPreviewKeyEvent { k ->
                val n = k.nativeKeyEvent
                when {
                    n.keyCode == android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> { if (n.action == android.view.KeyEvent.ACTION_DOWN && n.repeatCount == 0) SonBandeAnnonce.basculer(ctx); true }
                    n.keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER || n.keyCode == android.view.KeyEvent.KEYCODE_ENTER || n.keyCode == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER -> when {
                        n.action == android.view.KeyEvent.ACTION_DOWN && n.repeatCount > 0 -> { if (!appuiLong) { appuiLong = true; SonBandeAnnonce.basculer(ctx) }; true }
                        n.action == android.view.KeyEvent.ACTION_UP && appuiLong -> { appuiLong = false; true }   // pas d'ouverture de la fiche
                        else -> false
                    }
                    else -> false
                }
            })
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
        val tuile = e.type == "ligue" && e.id.startsWith("l-") && e.sport != null && e.logo != null      // ligue : tuile façon Canal+
        if (tuile) fr.pdfl.tv.sport.TuileLigue(e.sport!!, Modifier.fillMaxSize()) { m -> AsyncImage(model = e.logo, contentDescription = e.titre, contentScale = ContentScale.Fit, modifier = m) }
        else if (e.sport != null && e.equipes?.size == 2) fr.pdfl.tv.sport.TuileMatch(e.sport!!, Modifier.fillMaxSize()) { i, m -> AsyncImage(model = e.equipes!![i], contentDescription = null, contentScale = ContentScale.Fit, modifier = m) }      // match : les deux blasons
        else if (e.sport != null && e.fond == null) fr.pdfl.tv.sport.JaquetteSport(e.sport, Modifier.fillMaxSize())        // sport : jaquette de la ligue
        else if (e.fond != null) AsyncImage(model = e.fond, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        if (!tuile) Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x99000000)), startY = 80f)))
        if (tuile) Unit
        else if (e.logo != null) {
            AsyncImage(
                model = e.logo, contentDescription = e.titre, contentScale = ContentScale.Fit,
                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp).fillMaxWidth(0.62f).height((largeur * 0.17f).dp),
                alignment = Alignment.BottomStart,
            )
        } else {
            Text(e.titre, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 10.dp, top = 10.dp, bottom = 10.dp, end = if (e.nature != null) 64.dp else 10.dp))
        }
        if (e.estEpisode && e.episode != null) Text(e.episode, color = Color.White, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 8.dp, top = if (haut.isEmpty()) 6.dp else 24.dp))
        if (haut.isNotEmpty()) LigneBadges(haut, Modifier.align(Alignment.TopStart).padding(6.dp), petit = true)
        if (!(sonIci && focus)) fr.pdfl.tv.badge.BadgeNature(e.nature, Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 10.dp), 9.sp)
        if (sonIci && focus) Box(Modifier.align(Alignment.BottomEnd).padding(8.dp).size(30.dp).clip(androidx.compose.foundation.shape.CircleShape)
            .background(Color(0x66000000)).border(1.5.dp, Color.White, androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) {
            androidx.tv.material3.Icon(if (SonBandeAnnonce.actif.value) androidx.compose.material.icons.Icons.AutoMirrored.Filled.VolumeUp
                else androidx.compose.material.icons.Icons.AutoMirrored.Filled.VolumeOff, null, tint = Color.White, modifier = Modifier.size(18.dp))
        }
        val tl = e.telechargement
        if (tl != null) {
            Text("⬇ ${(tl * 100).toInt()} %", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopStart).padding(6.dp).clip(RoundedCornerShape(4.dp)).background(Couleurs.rouge).padding(horizontal = 6.dp, vertical = 2.dp))
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color(0x66FFFFFF))) {
                Box(Modifier.fillMaxWidth(tl.coerceIn(0f, 1f)).height(4.dp).background(Couleurs.rouge))
            }
        } else if (e.absent) Text(e.attente ?: "Pas sur le NAS", color = Color(0xFFE4E4E7), fontSize = 10.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.TopStart).padding(6.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xB3000000)).padding(horizontal = 6.dp, vertical = 2.dp))
        if (e.vu) Icon(Icons.Filled.Visibility, null, tint = Color.White,
            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp).clip(RoundedCornerShape(50)).background(Color(0x99000000)).padding(2.dp))
        if (e.progression > 0.01f && !e.vu) {
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color(0x66FFFFFF))) {
                Box(Modifier.fillMaxWidth(e.progression).height(4.dp).background(Couleurs.rouge))
            }
        }
    }
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun Rangee(
    titre: String,
    elements: List<Vignette>,
    auFocus: (Vignette) -> Unit = {},
    largeur: Int = 260,
    focusPremier: FocusRequester? = null,
    /** id de la vignette à resélectionner (retour d'une fiche) */
    retour: String? = null,
    /** rangée sans fin : renvoie les vignettes suivantes (à partir de l'indice donné) */
    plus: (suspend (Int) -> List<Vignette>)? = null,
    onClick: (Vignette) -> Unit,
) {
    if (elements.isEmpty()) return
    var ajout by remember(titre) { mutableStateOf(emptyList<Vignette>()) }
    var fini by remember(titre) { mutableStateOf(false) }
    val tous = remember(elements, ajout) { (elements + ajout).distinctBy { it.id } }
    val premier = focusPremier ?: remember { FocusRequester() }
    val iRetour = remember(retour) { if (retour == null) -1 else elements.indexOfFirst { it.id == retour } }
    val etat = androidx.compose.foundation.lazy.rememberLazyListState(maxOf(0, iRetour))
    val frRetour = remember { FocusRequester() }
    if (iRetour >= 0) androidx.compose.runtime.LaunchedEffect(Unit) { kotlinx.coroutines.delay(200); runCatching { frRetour.requestFocus() } }
    // au bout de la rangée (8 vignettes avant la fin) : on demande la suite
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
    Column(Modifier.padding(bottom = 18.dp)) {
        Text(titre, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(start = 48.dp, bottom = 10.dp))
        // vignettes : défilement horizontal sans le décalage vertical de l'accueil (titre de la rangée)
        val ext = LocalBringIntoViewSpec.current
        CompositionLocalProvider(LocalBringIntoViewSpec provides (if (ext is SpecNetflix && ext.decalagePx != 0f) remember(ext) { ext.sansDecalage() } else ext)) {
        var indexFocus by remember { mutableStateOf(-1) }
        LazyRow(
            // en arrivant d'une autre rangée (↑ / ↓) : on entre sur la 1re vignette (comme Netflix), pas sur celle d'en dessous
            modifier = Modifier.focusProperties {
                enter = { if (etat.firstVisibleItemIndex == 0) premier else FocusRequester.Default }
            }
                // ← sur la 1re vignette : directement le menu de gauche
                .onPreviewKeyEvent { k -> k.type == KeyEventType.KeyDown && k.key == Key.DirectionLeft && indexFocus == 0 && fr.pdfl.tv.ui.MenuGauche.aller?.invoke() == true },
            state = etat,
            contentPadding = PaddingValues(horizontal = 48.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(tous, key = { _, e -> e.id }) { i, e ->
                Carte(e, modifier = Modifier.onFocusChanged { if (it.hasFocus) indexFocus = i }.then(if (i == 0) Modifier.focusRequester(premier) else Modifier).then(if (i == iRetour) Modifier.focusRequester(frRetour) else Modifier),
                    largeur = largeur, auFocus = auFocus, onClick = onClick)
            }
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
    val fond = when { focus -> Color.White; principal -> Color(0xE6FFFFFF); actif -> Color(0xE6FFFFFF); else -> Color(0x66808080) }
    // activé (👍, 👎, vu, Ma liste) : rond blanc ; sélectionné en plus : icône rouge (sinon on ne voyait pas le changement)
    val couleurTexte = when { actif && focus && texte == null -> Couleurs.rouge; focus || principal || actif -> Color.Black; else -> Color.White }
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
        if (icone != null) Icon(icone, null, tint = couleurTexte, modifier = Modifier.size(24.dp))
        if (icone != null && texte != null) Spacer(Modifier.width(10.dp))
        if (texte != null) Text(texte, color = couleurTexte, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
}

/** Rangée de personnes (pilotes de F1…) façon « Distribution » d'un film : photo ronde, nom, rôle. Sélectionnable à la télécommande. */
@Composable
fun RangeePersonnes(titre: String, elements: List<Vignette>, auFocus: (Vignette) -> Unit = {}, focusPremier: FocusRequester? = null) {
    if (elements.isEmpty()) return
    androidx.compose.foundation.layout.Column(Modifier.padding(bottom = 18.dp)) {
        Text(titre, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(start = 48.dp, bottom = 10.dp))
        androidx.compose.foundation.lazy.LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 48.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(18.dp)) {
            items(elements.size) { i ->
                val p = elements[i]
                val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                val sel by src.collectIsFocusedAsState()
                androidx.compose.foundation.layout.Column(Modifier.width(120.dp).then(if (i == 0 && focusPremier != null) Modifier.focusRequester(focusPremier) else Modifier)
                    .onFocusChanged { if (it.isFocused) auFocus(p) }.focusable(interactionSource = src), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(100.dp).scale(if (sel) 1.08f else 1f).border(3.dp, if (sel) Color.White else Color.Transparent, RoundedCornerShape(50))
                        .padding(3.dp).clip(RoundedCornerShape(50)).background(Couleurs.carte), contentAlignment = Alignment.Center) {
                        if (p.fond != null) AsyncImage(p.fond, p.titre, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        else Text(p.titre.take(1), color = Couleurs.gris, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(p.titre, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 2,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
                    Text(p.resume, color = Couleurs.grisFonce, fontSize = 12.sp, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
    }
}

/** Boutons de saison d'une ligue (« 2026-2027 », « 2025-2026 »…) : la saison affichée est en blanc (liste = true). */
@Composable
fun RangeeSaisons(elements: List<Vignette>, onChoix: (Vignette) -> Unit, focusPremier: FocusRequester? = null) {
    if (elements.isEmpty()) return
    androidx.compose.foundation.lazy.LazyRow(Modifier.padding(bottom = 16.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 48.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
        items(elements.size) { i ->
            val v = elements[i]
            val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            val sel by src.collectIsFocusedAsState()
            val forme = RoundedCornerShape(50)
            Box(Modifier.then(if (i == 0 && focusPremier != null) Modifier.focusRequester(focusPremier) else Modifier)
                .scale(if (sel) 1.06f else 1f).clip(forme)
                .background(if (v.liste) Color.White else if (sel) Color(0x55FFFFFF) else Color(0x26FFFFFF))
                .border(2.dp, if (sel) Color.White else Color.Transparent, forme)
                .clickable(interactionSource = src, indication = null) { onChoix(v) }
                .padding(horizontal = 22.dp, vertical = 9.dp)) {
                Text(v.titre, color = if (v.liste) Color.Black else Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
