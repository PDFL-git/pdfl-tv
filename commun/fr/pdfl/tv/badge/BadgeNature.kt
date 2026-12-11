package fr.pdfl.tv.badge

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Petit badge en bas à droite des jaquettes : « Film », « Série », « Saga », « Sport » ou « Concert »
 * (champ `nature` donné par le serveur ; l'accueil mélange films, séries et sorties C411).
 */
@Composable
fun BadgeNature(nature: String?, modifier: Modifier = Modifier, taille: TextUnit = 10.sp) {
    if (nature.isNullOrEmpty()) return
    // une couleur pleine par nature : on reconnaît le type d'un coup d'œil
    val (fond, texte) = when (nature) {
        "Série" -> Color(0xFF7C3AED) to Color.White      // violet
        "Saga" -> Color(0xFFF59E0B) to Color.Black       // orange
        "Sport" -> Color(0xFF16A34A) to Color.White      // vert
        "Concert" -> Color(0xFFEC4899) to Color.White    // rose
        else -> Color(0xFFE50914) to Color.White         // Film : rouge
    }
    val forme = RoundedCornerShape(4.dp)
    BasicText(
        nature.uppercase(),
        style = TextStyle(color = texte, fontSize = taille, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp),
        modifier = modifier.clip(forme).background(fond).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}
