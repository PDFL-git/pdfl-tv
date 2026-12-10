package fr.pdfl.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import fr.pdfl.tv.App
import fr.pdfl.tv.tableau.TableauDeBord
import kotlinx.coroutines.delay

/** Tableau de bord (administrateur) : ↑ / ↓ passent d'une section à l'autre, Retour revient à l'écran d'avant. */
@Composable
fun EcranTableau(pile: Pile) {
    val haut = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(150); runCatching { haut.requestFocus() } }
    TableauDeBord(
        charger = { App.bib.tableau() },
        image = { url, m -> AsyncImage(url, null, contentScale = ContentScale.Crop, modifier = m) },
        avatar = { p, m, d -> ImageProfil(p, m, d) },
        tele = true,
        stopper = { App.bib.stopperLecture(it) },
        modifier = Modifier.fillMaxSize().background(Couleurs.fond),
        entete = { Text("Tableau de bord", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold, modifier = Modifier.focusRequester(haut).focusable()) },
    )
}
