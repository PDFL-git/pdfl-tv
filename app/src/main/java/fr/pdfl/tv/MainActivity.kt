package fr.pdfl.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import fr.pdfl.tv.ui.AppPdfl
import fr.pdfl.tv.ui.ThemePdfl

/** Taille de l'affichage de l'appli sur la télé. */
const val ECHELLE = 0.8f

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        App.preparer(this)
        setContent {
            // tout un peu plus petit (80 %) : à 100 % l'écran d'une télé 1080p était trop « zoomé » (infos coupées, boutons hors écran)
            val d = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density * ECHELLE, d.fontScale),
            ) { ThemePdfl { AppPdfl() } }
        }
    }
}
