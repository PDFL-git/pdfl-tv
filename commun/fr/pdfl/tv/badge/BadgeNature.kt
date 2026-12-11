package fr.pdfl.tv.badge

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
    val couleur = when (nature) {
        "Série" -> Color(0xFFC084FC)      // violet clair
        "Saga" -> Color(0xFFF472B6)       // rose
        "Sport" -> Color(0xFF4ADE80)      // vert
        "Concert" -> Color(0xFFFBBF24)    // jaune
        else -> Color(0xFFE4E4E7)         // Film : blanc cassé
    }
    val forme = RoundedCornerShape(4.dp)
    BasicText(
        nature.uppercase(),
        style = TextStyle(color = couleur, fontSize = taille, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp),
        modifier = modifier.clip(forme).background(Color(0xB3000000)).border(1.dp, couleur.copy(alpha = 0.6f), forme)
            .padding(horizontal = 5.dp, vertical = 1.dp),
    )
}
