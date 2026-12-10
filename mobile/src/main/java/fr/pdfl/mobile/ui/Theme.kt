package fr.pdfl.mobile.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object Couleurs {
    val fond = Color(0xFF141414)
    /** rose des prez PDFL */
    val rose = Color(0xFFFF1493)
    val violet = Color(0xFFC084FC)
    val violetFonce = Color(0xFF9333EA)
    val texte = Color(0xFFFFFFFF)
    val gris = Color(0xFFB3B3B3)
    val grisFonce = Color(0xFF808080)
    val carte = Color(0xFF232326)
    val vert = Color(0xFF46D369)
    val jaune = Color(0xFFFBBF24)
}

@Composable
fun ThemePdfl(contenu: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Couleurs.rose,
            onPrimary = Color.White,
            secondary = Couleurs.violet,
            background = Couleurs.fond,
            surface = Couleurs.fond,
            surfaceContainer = Color(0xFF1C1C1F),
            surfaceContainerHigh = Color(0xFF232326),
            surfaceContainerHighest = Color(0xFF2A2A2E),
            surfaceContainerLow = Color(0xFF18181A),
            onBackground = Couleurs.texte,
            onSurface = Couleurs.texte,
            onSurfaceVariant = Couleurs.gris,
            secondaryContainer = Color(0xFF3B1F4F),
            onSecondaryContainer = Color.White,
        ),
    ) {
        // texte blanc par défaut (sinon noir, illisible sur le fond sombre : écrans de connexion…)
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides Couleurs.texte, content = contenu)
    }
}
