package fr.pdfl.tv.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

object Couleurs {
    val fond = Color(0xFF141414)
    val rouge = Color(0xFFE50914)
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
