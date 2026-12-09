package fr.pdfl.bureau

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import kotlinx.coroutines.launch
import coil3.compose.AsyncImage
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
            photo != null -> ImageAnimee(photo, p?.nom, Modifier.fillMaxSize())
            g != null -> Image(g.dessin, null, colorFilter = ColorFilter.tint(Color.White), modifier = Modifier.fillMaxWidth(0.58f))
            else -> BasicText((p?.nom ?: "?").take(1).uppercase(), style = TextStyle(color = Color.White, fontWeight = FontWeight.Bold, fontSize = (taille.value * 0.43f).sp))
        }
    }
}

/** Écran « Photo de profil » : images génériques de l'appli, photo choisie sur le PC, ou initiale. */
@Composable
fun EcranAvatar(pile: Pile, profil: Profil) {
    var p by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(profil) }
    var message by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
    val portee = androidx.compose.runtime.rememberCoroutineScope()
    fun changer(generique: String?, image: String?) = portee.launch {
        runCatching { App.bib.changerAvatar(p.id, generique, image) }
            .onSuccess { n -> p = n; if (n.id == App.serveur.profil?.id) App.serveur.profil = n; message = "Photo enregistrée." }
            .onFailure { message = it.message ?: "erreur" }
    }
    Box(Modifier.fillMaxSize().background(Couleurs.fond)) {
        androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().androidx_padding(), horizontalAlignment = Alignment.CenterHorizontally) {
            androidx.compose.material3.Text("Photo de profil de ${p.nom}", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
            androidx.compose.foundation.layout.Spacer(Modifier.height(24.dp))
            ImageProfil(p, Modifier.size(150.dp).clip(RoundedCornerShape(8.dp)), 150.dp)
            androidx.compose.foundation.layout.Spacer(Modifier.height(30.dp))
            androidx.compose.material3.Text("Choisis une image", color = Couleurs.gris, fontSize = 18.sp)
            androidx.compose.foundation.layout.Spacer(Modifier.height(14.dp))
            Avatars.liste.chunked(8).forEachIndexed { ligne, l ->
                androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp),
                    modifier = Modifier.padding(bottom = 16.dp)) {
                    l.forEachIndexed { i, _ ->
                        val n = ligne * 8 + i
                        val choisi = p.avatar == "g:$n"
                        ImageProfil(p.copy(avatar = "g:$n"), Modifier.size(96.dp).clip(RoundedCornerShape(8.dp))
                            .border(3.dp, if (choisi) Color.White else Color.Transparent, RoundedCornerShape(8.dp))
                            .main().clickable { changer("g:$n", null) }, 96.dp)
                    }
                }
            }
            androidx.compose.foundation.layout.Spacer(Modifier.height(16.dp))
            androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp)) {
                Bouton("Choisir une photo sur ce PC…", principal = true) {
                    val img = photoDuPc()
                    if (img != null) changer(null, img)
                }
                Bouton("Initiale seulement") { changer(null, null) }
                Bouton("Terminé") { pile.retour() }
            }
            if (message.isNotEmpty()) androidx.compose.material3.Text(message, color = Couleurs.gris, fontSize = 15.sp, modifier = Modifier.padding(top = 16.dp))
        }
        Retour(pile)
    }
}

private fun Modifier.androidx_padding() = this.padding(top = 60.dp, start = 40.dp, end = 40.dp)

/** Photo choisie sur le PC, recadrée au carré et réduite à 320 px, en JPEG base64 (null si annulé ou illisible). */
fun photoDuPc(): String? = runCatching {
    val d = java.awt.FileDialog(null as java.awt.Frame?, "Choisir une photo de profil", java.awt.FileDialog.LOAD)
    d.setFilenameFilter { _, n -> n.lowercase().matches(Regex(".*\\.(jpe?g|png|bmp|gif)$")) }
    d.file = "*.jpg;*.jpeg;*.png;*.bmp;*.gif"
    d.isVisible = true
    val f = d.file ?: return null
    val fichier = java.io.File(d.directory, f)
    // GIF (animé) gardé tel quel (4 Mo au plus) ; les autres photos recadrées au carré et réduites
    if (f.lowercase().endsWith(".gif")) {
        if (fichier.length() > 4L * 1024 * 1024) { App.message.value = "GIF trop gros (4 Mo au plus)"; return null }
        return java.util.Base64.getEncoder().encodeToString(fichier.readBytes())
    }
    val src = javax.imageio.ImageIO.read(fichier) ?: return null
    val c = minOf(src.width, src.height)
    val carre = src.getSubimage((src.width - c) / 2, (src.height - c) / 2, c, c)
    val t = 320
    val out = java.awt.image.BufferedImage(t, t, java.awt.image.BufferedImage.TYPE_INT_RGB)
    out.createGraphics().apply {
        setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        setRenderingHint(java.awt.RenderingHints.KEY_RENDERING, java.awt.RenderingHints.VALUE_RENDER_QUALITY)
        drawImage(carre, 0, 0, t, t, null); dispose()
    }
    val o = java.io.ByteArrayOutputStream()
    javax.imageio.ImageIO.write(out, "jpg", o)
    java.util.Base64.getEncoder().encodeToString(o.toByteArray())
}.getOrNull()

/** Image choisie sur le PC, gardée telle quelle (logo : GIF animé, PNG, JPEG ; 4 Mo au plus), en base64. */
fun photoDuPcBrute(): String? = runCatching {
    val d = java.awt.FileDialog(null as java.awt.Frame?, "Choisir le logo de l'appli", java.awt.FileDialog.LOAD)
    d.setFilenameFilter { _, n -> n.lowercase().matches(Regex(".*\\.(jpe?g|png|gif)$")) }
    d.file = "*.gif;*.png;*.jpg;*.jpeg"
    d.isVisible = true
    val f = java.io.File(d.directory ?: return null, d.file ?: return null)
    if (f.length() > 4L * 1024 * 1024) { App.message.value = "Image trop grosse (4 Mo au plus)"; return null }
    java.util.Base64.getEncoder().encodeToString(f.readBytes())
}.getOrNull()
