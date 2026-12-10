package fr.pdfl.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Text
import fr.pdfl.tv.App
import fr.pdfl.tv.data.CentreNotifications
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Fenêtre des notifications (menu de gauche → Notifications). */
object PanneauNotifs { val ouvert = mutableStateOf(false) }

/** Relecture des notifications (toutes les 15 s), bandeau des nouvelles en haut, fenêtre de la liste. */
@Composable
fun NotificationsTv(pile: Pile) {
    LaunchedEffect(Unit) {
        while (true) {
            val j = App.serveur.jetonProfil
            if (j.isNotEmpty()) CentreNotifications.relire(App.bib, j)
            delay(15_000)
        }
    }
    val nv = CentreNotifications.nouvelle.value
    if (nv.isNotEmpty()) {
        Box(Modifier.fillMaxWidth().padding(top = 24.dp), contentAlignment = Alignment.TopCenter) {
            Text(nv, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Couleurs.rouge).padding(horizontal = 22.dp, vertical = 12.dp))
        }
        LaunchedEffect(nv) { delay(8000); CentreNotifications.nouvelle.value = "" }
    }
    if (PanneauNotifs.ouvert.value) Dialog(onDismissRequest = { PanneauNotifs.ouvert.value = false }) {
        val l = CentreNotifications.liste.value
        val fr = remember { FocusRequester() }
        val portee = androidx.compose.runtime.rememberCoroutineScope()
        Column(Modifier.width(720.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF1F1F1F)).padding(20.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Notifications", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (l.any { !it.lu }) {
                    val s2 = remember { MutableInteractionSource() }
                    val f2 by s2.collectIsFocusedAsState()
                    Text("Tout lu", color = if (f2) Color.Black else Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(if (f2) Color.White else Color(0x33FFFFFF))
                            .clickable(interactionSource = s2, indication = null) { portee.launch { CentreNotifications.toutLu(App.bib) } }
                            .padding(horizontal = 14.dp, vertical = 8.dp))
                }
            }
            if (l.isEmpty()) Text("Rien pour l'instant.", color = Couleurs.gris, fontSize = 17.sp, modifier = Modifier.clickable { }.focusRequester(fr))
            LazyColumn(Modifier.height(460.dp)) {
                itemsIndexed(l, key = { _, x -> x.n }) { i, x ->
                    val source = remember { MutableInteractionSource() }
                    val focus by source.collectIsFocusedAsState()
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(6.dp)).background(if (focus) Color.White else Color.Transparent)
                        .then(if (i == 0) Modifier.focusRequester(fr) else Modifier)
                        .clickable(interactionSource = source, indication = null) {
                            PanneauNotifs.ouvert.value = false
                            portee.launch { CentreNotifications.lu(App.bib, x.n) }
                            // demande d'un profil : onglet Téléchargements (Accepter / Refuser) ; sinon la fiche du titre
                            // à valider / en cours → Téléchargements ; attendu dès sa sortie → À venir ; sinon la fiche
                            val onglet = when (x.cible ?: if (x.type == "demande") "telechargements" else "fiche") {
                                "telechargements" -> Onglet.TELECHARGEMENTS
                                "avenir" -> Onglet.MA_LISTE
                                else -> null
                            }
                            if (onglet != null) { MemoireOnglet.onglet.value = onglet; pile.remplacerTout(Ecran.Principal(onglet)) }
                            else x.id?.let { pile.aller(Ecran.Fiche(it)) }
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.Top) {
                        Box(Modifier.padding(top = 7.dp).size(9.dp).clip(CircleShape).background(if (x.lu) Color.Transparent else Couleurs.rouge))
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(x.texte, color = if (focus) Color.Black else if (x.lu) Color(0xFFBBBBBB) else Color.White, fontSize = 17.sp,
                                fontWeight = if (x.lu) FontWeight.Normal else FontWeight.Bold)
                            Text(CentreNotifications.quand(x.date), color = if (focus) Color.DarkGray else Couleurs.grisFonce, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
        LaunchedEffect(Unit) { delay(150); runCatching { fr.requestFocus() } }
    }
}
