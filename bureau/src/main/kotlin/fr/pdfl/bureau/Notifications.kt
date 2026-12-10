package fr.pdfl.bureau

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.pdfl.tv.data.CentreNotifications
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Cloche en haut à droite : nombre de notifications non lues, liste des dernières (clic = fiche du titre). */
@Composable
fun Cloche(pile: Pile, modifier: Modifier = Modifier) {
    var ouvert by remember { mutableStateOf(false) }
    val portee = rememberCoroutineScope()
    val l = CentreNotifications.liste.value
    val n = l.count { !it.lu }
    Box(modifier) {
        Box(Modifier.size(34.dp).main().clickable { ouvert = !ouvert }, contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Notifications, "Notifications", tint = Color.White, modifier = Modifier.size(28.dp))
            if (n > 0) Box(Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-2).dp).size(18.dp).clip(CircleShape).background(Couleurs.rouge),
                contentAlignment = Alignment.Center) { Text(if (n > 9) "9+" else "$n", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
        }
        DropdownMenu(ouvert, { ouvert = false }, modifier = Modifier.background(Color(0xF2141414)).width(420.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Notifications", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                if (n > 0) Text("Tout lu", color = Color(0xFFC084FC), fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.main().clickable { portee.launch { CentreNotifications.toutLu(App.bib) } })
            }
            HorizontalDivider(color = Color(0x33FFFFFF))
            if (l.isEmpty()) Text("Rien pour l'instant.", color = Couleurs.grisFonce, fontSize = 14.sp, modifier = Modifier.padding(16.dp))
            l.forEach { x ->
                Row(Modifier.fillMaxWidth().main().clickable {
                    ouvert = false
                    portee.launch { CentreNotifications.lu(App.bib, x.n) }
                    // demande d'un profil : onglet Téléchargements (Accepter / Refuser) ; sinon la fiche du titre
                    // à valider / en cours → Téléchargements ; attendu dès sa sortie → À venir ; sinon la fiche
                    when (x.cible ?: if (x.type == "demande") "telechargements" else "fiche") {
                        "telechargements" -> allerTelechargements(pile)
                        "avenir" -> allerOnglet(pile, Onglet.MA_LISTE)
                        else -> x.id?.let { pile.aller(Ecran.Fiche(it)) }
                    }
                }
                    .padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.Top) {
                    Box(Modifier.padding(top = 6.dp).size(8.dp).clip(CircleShape).background(if (x.lu) Color.Transparent else Couleurs.rouge))
                    Column(Modifier.padding(start = 10.dp)) {
                        Text(x.texte, color = if (x.lu) Color(0xFFBBBBBB) else Color.White, fontSize = 14.sp, fontWeight = if (x.lu) FontWeight.Normal else FontWeight.Bold)
                        Text(CentreNotifications.quand(x.date), color = Couleurs.grisFonce, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

/** Onglet Téléchargements, depuis n'importe quel écran. */
fun allerTelechargements(pile: Pile) = allerOnglet(pile, Onglet.TELECHARGEMENTS)

fun allerOnglet(pile: Pile, onglet: Onglet) {
    Memoire.recherche.value = ""
    Memoire.onglet.value = onglet
    if (pile.actuel !is Ecran.Principal) pile.remplacerTout(Ecran.Principal(onglet))
}

/** Nombre de lectures en cours, relu toutes les 5 s (administrateur seulement). */
object LecturesEnCours { val nombre = androidx.compose.runtime.mutableIntStateOf(0) }

/** Icône du tableau de bord (administrateur), entre la cloche et le profil, comme Plex :
 *  pastille avec le nombre de lectures en cours quand il y en a. */
@Composable
fun BoutonTableau(pile: Pile, modifier: Modifier = Modifier) {
    if (App.serveur.profil?.admin != true) return
    LaunchedEffect(Unit) { while (true) { LecturesEnCours.nombre.intValue = App.bib.nombreLectures(); delay(5000) } }
    val n = LecturesEnCours.nombre.intValue
    Box(modifier.size(34.dp).main().clickable { pile.aller(Ecran.Tableau) }, contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.MonitorHeart, "Tableau de bord", tint = Color.White, modifier = Modifier.size(28.dp))
        // pastille lisible : rose foncé de la charte, chiffre blanc plus grand, liseré sombre qui la détache de l'icône
        if (n > 0) Box(Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-6).dp).size(22.dp).clip(CircleShape).background(Color(0xFF141414)).padding(2.dp)
            .clip(CircleShape).background(Color(0xFFDB2777)), contentAlignment = Alignment.Center) {
            Text(if (n > 9) "9+" else "$n", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 12.sp)
        }
    }
}
