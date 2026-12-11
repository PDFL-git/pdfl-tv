package fr.pdfl.tv.sport

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.pdfl.tv.data.Sport

/** « #c9082a » → couleur (repli violet PDFL). */
fun couleurHex(h: String?, defaut: Color = Color(0xFF6D28D9)): Color {
    val s = (h ?: "").removePrefix("#")
    val v = s.toLongOrNull(16) ?: return defaut
    return when (s.length) { 6 -> Color(0xFF000000 or v); 8 -> Color(v); else -> defaut }
}

/**
 * Jaquette d'un événement sportif (pas d'image TMDb) : dégradé aux couleurs de la ligue, grand emoji du sport en filigrane,
 * nom de la ligue. Le titre de l'événement reste écrit par la carte, en bas, comme pour un film sans logo.
 */
@Composable
fun JaquetteSport(s: Sport, modifier: Modifier = Modifier) {
    val c1 = couleurHex(s.couleur1); val c2 = couleurHex(s.couleur2, Color(0xFFEC4899))
    BoxWithConstraints(modifier.background(Brush.linearGradient(listOf(c1, c2)))) {
        val l = maxWidth.value
        // filigrane : l'emoji du sport, très grand, à droite
        BasicText(s.emoji, style = TextStyle(fontSize = (l * 0.42f).sp), modifier = Modifier.align(Alignment.CenterEnd)
            .offset(x = (l * 0.06f).dp).alpha(0.28f))
        // voile sombre en bas pour que le titre de l'événement reste lisible
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x66000000)))))
        Column(Modifier.align(Alignment.CenterStart).padding(start = (l * 0.05f).dp, end = (l * 0.3f).dp, bottom = (l * 0.08f).dp)) {
            BasicText(s.nom.uppercase(), maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = TextStyle(color = Color.White, fontSize = (l * 0.075f).coerceIn(12f, 30f).sp, fontWeight = FontWeight.Black, lineHeight = (l * 0.08f).coerceIn(13f, 32f).sp))
            BasicText(s.sport, maxLines = 1, style = TextStyle(color = Color(0xD9FFFFFF), fontSize = (l * 0.045f).coerceIn(9f, 18f).sp, fontWeight = FontWeight.SemiBold))
        }
    }
}
