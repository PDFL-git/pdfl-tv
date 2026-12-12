package fr.pdfl.tv.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

object Couleurs {
    val fond = Color(0xFF000000)        // noir (avant : gris très foncé 141414) : menu, accueil et fiches du même noir
    /** Couleur d'accent (rose des prez PDFL ; s'appelait « rouge » du temps du style Netflix). */
    val rouge = Color(0xFFFF1493)
    val violet = Color(0xFFC084FC)
    val rose = Color(0xFFF472B6)
    val texte = Color(0xFFFFFFFF)
    val gris = Color(0xFFB3B3B3)
    val grisFonce = Color(0xFF808080)
    val carte = Color(0xFF2A2A2A)
    val vert = Color(0xFF46D369)
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun ThemePdfl(contenu: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Couleurs.rouge,
            background = Couleurs.fond,
            surface = Couleurs.fond,
            onBackground = Couleurs.texte,
            onSurface = Couleurs.texte,
        ),
        content = contenu,
    )
}
