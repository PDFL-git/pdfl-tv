package fr.pdfl.bureau

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import fr.pdfl.tv.tableau.TableauDeBord

/** Tableau de bord (administrateur), façon Plex : lectures en cours, débit, processeur, mémoire, visionnage. */
@Composable
fun EcranTableau(pile: Pile) {
    TableauDeBord(
        charger = { App.bib.tableau() },
        image = { url, m -> AsyncImage(url, null, contentScale = ContentScale.Crop, modifier = m) },
        avatar = { p, m, d -> ImageProfil(p, m, d) },
        tele = false,
        stopper = { App.bib.stopperLecture(it) },
        modifier = Modifier.fillMaxSize().background(Couleurs.fond),
        entete = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour", tint = Color.White, modifier = Modifier.size(34.dp).main().clickable { pile.retour() })
                Spacer(Modifier.width(18.dp))
                Text("Tableau de bord", color = Color.White, fontSize = 38.sp, fontWeight = FontWeight.Bold)
            }
        },
    )
}
