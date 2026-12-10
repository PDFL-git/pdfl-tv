package fr.pdfl.tv.ui

import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import fr.pdfl.tv.App
import fr.pdfl.tv.data.Profil

/** Images de profil génériques de l'appli (dégradé + dessin), choisies par « g:N ». */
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
    fun de(avatar: String?): Modele? = avatar?.removePrefix("g:")?.takeIf { avatar.startsWith("g:") }?.toIntOrNull()?.let { liste.getOrNull(it) }
}

/** Image d'un profil : photo envoyée, image générique ou initiale sur la couleur du profil (remplit la boîte donnée). */
@Composable
fun ImageProfil(p: Profil?, modifier: Modifier = Modifier, taille: Dp) {
    val g = Avatars.de(p?.avatar)
    val photo = p?.let { App.bib.urlAvatar(it) }
    Box(modifier.background(if (g != null) Brush.verticalGradient(listOf(Color(g.haut), Color(g.bas))) else Brush.linearGradient(listOf(couleur(p?.couleur ?: "#FF1493"), couleur(p?.couleur ?: "#FF1493")))),
        contentAlignment = Alignment.Center) {
        when {
            photo != null -> AsyncImage(photo, p?.nom, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            g != null -> Image(g.dessin, null, colorFilter = ColorFilter.tint(Color.White), modifier = Modifier.fillMaxWidth(0.58f))
            else -> BasicText((p?.nom ?: "?").take(1).uppercase(), style = TextStyle(color = Color.White, fontWeight = FontWeight.Bold, fontSize = (taille.value * 0.43f).sp))
        }
    }
}

/** Écran « Photo de profil » à la télécommande : images génériques ; une photo perso se met depuis l'appli PC. */
@Composable
fun EcranAvatar(pile: Pile, profil: Profil) {
    var p by remember { mutableStateOf(profil) }
    var message by remember { mutableStateOf("") }
    val portee = rememberCoroutineScope()
    val premier = remember { FocusRequester() }
    fun changer(generique: String?) = portee.launch {
        runCatching { App.bib.changerAvatar(p.id, generique, null) }
            .onSuccess { n -> p = n; if (n.id == App.serveur.profil?.id) App.serveur.profil = n; message = "Photo enregistrée." }
            .onFailure { message = it.message ?: "erreur" }
    }
    Column(Modifier.fillMaxSize().background(Couleurs.fond).padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Photo de profil de ${p.nom}", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        ImageProfil(p, Modifier.size(110.dp).clip(RoundedCornerShape(8.dp)), 110.dp)
        Spacer(Modifier.height(10.dp))
        Text(message.ifEmpty { "Une photo perso se choisit depuis l'appli PC (menu du profil → Photo de profil)." }, color = Couleurs.gris, fontSize = 15.sp)
        Spacer(Modifier.height(18.dp))
        Avatars.liste.chunked(8).forEachIndexed { ligne, l ->
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp), modifier = Modifier.padding(bottom = 18.dp)) {
                l.forEachIndexed { i, _ ->
                    val n = ligne * 8 + i
                    val source = remember { MutableInteractionSource() }
                    val focus by source.collectIsFocusedAsState()
                    ImageProfil(p.copy(avatar = "g:$n"),
                        Modifier.then(if (n == 0) Modifier.focusRequester(premier) else Modifier)
                            .scale(if (focus) 1.12f else 1f).size(88.dp).clip(RoundedCornerShape(8.dp))
                            .border(4.dp, if (focus) Color.White else if (p.avatar == "g:$n") Color(0x99FFFFFF) else Color.Transparent, RoundedCornerShape(8.dp))
                            .clickable(interactionSource = source, indication = null) { changer("g:$n") }, 88.dp)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Bouton("Initiale seulement") { changer(null) }
            Bouton("Terminé", principal = true) { pile.retour() }
        }
    }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(150); runCatching { premier.requestFocus() } }
}

/** Logo de l'appli : image choisie par l'administrateur (GIF animé possible) + « PDFL » en dégradé violet / rose. */
@Composable
fun LogoPdfl(taille: Dp, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(taille * 0.25f)) {
        // version du logo relue sur le serveur à l'affichage (un logo changé ailleurs apparaît sans relancer l'appli)
        val version by androidx.compose.runtime.produceState(App.serveur.logo) { value = runCatching { App.serveur.rafraichirLogo() }.getOrDefault(App.serveur.logo) }
        if (version != null) App.serveur.urlLogo()?.let { AsyncImage(it, "logo", contentScale = ContentScale.Crop, modifier = Modifier.size(taille * 1.25f).clip(RoundedCornerShape(taille * 0.2f))) }
        BasicText(androidx.compose.ui.text.buildAnnotatedString {
            // « PDFL TV » : même taille, espace resserrée
            append("PDFL")
            withStyle(androidx.compose.ui.text.SpanStyle(fontSize = (taille.value * 0.5f).sp)) { append(" ") }
            append("TV")
        }, style = TextStyle(brush = androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color(0xFFC084FC), Color(0xFFF472B6), Color(0xFFFF1493))),
            fontSize = taille.value.sp, fontWeight = FontWeight.Black), softWrap = false, maxLines = 1)
    }
}
