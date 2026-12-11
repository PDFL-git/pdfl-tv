package fr.pdfl.tv.sport

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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

/**
 * Tuile d'une ligue façon Canal+ Sport : fond aux couleurs de la ligue avec de grandes courbes,
 * logo officiel au centre (dessiné par `logo`, chaque appli ayant son chargeur d'images).
 */
@Composable
fun TuileLigue(s: Sport, modifier: Modifier = Modifier, logo: @Composable (Modifier) -> Unit) = FondLigue(s, modifier) {
    logo(Modifier.align(Alignment.Center).padding(vertical = (maxHeight.value * 0.14f).dp, horizontal = (maxWidth.value * 0.2f).dp).fillMaxSize())
}

/** Match façon Canal+ : fond de la ligue, blason de chaque équipe à gauche et à droite (`blason(i, modifier)`, i = 0 ou 1). */
@Composable
fun TuileMatch(s: Sport, modifier: Modifier = Modifier, blason: @Composable (Int, Modifier) -> Unit) = FondLigue(s, modifier) {
    val t = (maxHeight.value * 0.46f).dp
    blason(0, Modifier.align(Alignment.CenterStart).offset(x = (maxWidth.value * 0.12f).dp, y = -(maxHeight.value * 0.08f).dp).size(t))
    blason(1, Modifier.align(Alignment.CenterEnd).offset(x = -(maxWidth.value * 0.12f).dp, y = -(maxHeight.value * 0.08f).dp).size(t))
    BasicText("/", style = TextStyle(color = Color(0x99FFFFFF), fontSize = (maxHeight.value * 0.2f).sp, fontWeight = FontWeight.Black),
        modifier = Modifier.align(Alignment.Center).offset(y = -(maxHeight.value * 0.08f).dp))
}

/** Fond commun des tuiles de sport : dégradé aux couleurs de la ligue + courbes lumineuses. */
@Composable
fun FondLigue(s: Sport, modifier: Modifier = Modifier, contenu: @Composable androidx.compose.foundation.layout.BoxWithConstraintsScope.() -> Unit) {
    val c1 = couleurHex(s.couleur1); val c2 = couleurHex(s.couleur2, Color(0xFFEC4899))
    BoxWithConstraints(modifier.background(Brush.linearGradient(listOf(c2.sombre(0.55f), c1.sombre(0.15f), c2.sombre(0.35f))))) {
        val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            for (k in 0 until 9) {
                val p = androidx.compose.ui.graphics.Path().apply {
                    moveTo(w * (0.35f + k * 0.08f), h * 1.05f)
                    quadraticTo(w * (0.62f + k * 0.05f), h * (0.45f - k * 0.02f), w * 1.05f, h * (0.05f + k * 0.07f))
                }
                drawPath(p, Brush.linearGradient(listOf(c1.copy(alpha = 0f), Color.White.copy(alpha = 0.10f + 0.02f * (k % 3)), c1.copy(alpha = 0.5f))),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = h * (0.012f + 0.004f * (k % 2))))
            }
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x55000000)))))
        contenu()
    }
}
private fun Color.sombre(f: Float) = Color(red * (1 - f), green * (1 - f), blue * (1 - f), 1f)
