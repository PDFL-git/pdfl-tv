package fr.pdfl.bureau

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.pdfl.tv.data.Profil
import kotlinx.coroutines.delay

object Couleurs {
    val fond = Color(0xFF000000)       // noir partout, comme la Shield
    /** Couleur d'accent (rose des prez PDFL ; s'appelait « rouge » du temps du style Netflix). */
    val rouge = Color(0xFFFF1493)
    val violet = Color(0xFFC084FC)
    val rose = Color(0xFFF472B6)
    val gris = Color(0xFFB3B3B3)
    val grisFonce = Color(0xFF808080)
    val carte = Color(0xFF2A2A2A)
    val vert = Color(0xFF46D369)
}

@Composable
fun ThemePdfl(contenu: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Couleurs.rouge, background = Couleurs.fond, surface = Color(0xFF181818),
            onBackground = Color.White, onSurface = Color.White,
        ),
        content = contenu,
    )
}

/** Écrans de l'appli (pile : Échap revient au précédent). */
sealed class Ecran {
    data object Adresse : Ecran()
    data object Autoriser : Ecran()
    data object Profils : Ecran()
    data class Code(val profil: Profil) : Ecran()
    data class Principal(val onglet: Onglet = Onglet.ACCUEIL) : Ecran()
    data class Fiche(val id: String) : Ecran()
    data class Lecture(val demande: DemandeLecture) : Ecran()
    data object Famille : Ecran()
    data object Tableau : Ecran()
    data class Avatar(val profil: Profil) : Ecran()
}

enum class Onglet(val nom: String) { ACCUEIL("Accueil"), DIRECT("Direct"), SERIES("Séries"), FILMS("Films"), MA_LISTE("À venir"), DECOUVRIR("Découvrir"), CONCERTS("Concerts"), SPORTS("Sports"), TELECHARGEMENTS("Téléchargements"), RECHERCHE("Recherche") }

class Pile(depart: Ecran) {
    val ecrans = mutableStateListOf(depart)
    val actuel get() = ecrans.last()
    fun aller(e: Ecran) { ecrans.add(e) }
    fun remplacerTout(e: Ecran) { ecrans.clear(); ecrans.add(e) }
    fun retour(): Boolean { if (ecrans.size <= 1) return false; ecrans.removeAt(ecrans.size - 1); return true }

    companion object {
        fun depart(): Pile {
            val s = App.serveur
            return Pile(when {
                s.adresse.isEmpty() -> Ecran.Adresse
                s.jetonAppareil.isEmpty() -> Ecran.Autoriser
                else -> Ecran.Profils
            })
        }
    }
}

@Composable
fun AppPdfl(pile: Pile) {
    Box(Modifier.fillMaxSize().background(Couleurs.fond)) {
        // chaque écran de la pile garde son état (défilement des rangées…) : en revenant d'une fiche, on retrouve tout où on l'avait laissé
        val gardes = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
        val cle = "${App.serveur.profil?.id}|${pile.ecrans.size}|${pile.actuel}"
        val connues = androidx.compose.runtime.remember { mutableSetOf<String>() }
        LaunchedEffect(cle) {
            val vivantes = pile.ecrans.mapIndexed { i, x -> "${App.serveur.profil?.id}|${i + 1}|$x" }.toSet()
            (connues - vivantes).forEach { gardes.removeState(it) }      // écrans fermés : leur état est oublié
            connues.retainAll(vivantes); connues.add(cle)
        }
        gardes.SaveableStateProvider(cle) {
        when (val e = pile.actuel) {
            Ecran.Adresse -> EcranAdresse(pile)
            Ecran.Autoriser -> EcranAutoriser(pile)
            Ecran.Profils -> EcranProfils(pile)
            is Ecran.Code -> EcranCode(pile, e.profil)
            is Ecran.Principal -> EcranPrincipal(pile, e.onglet)
            is Ecran.Fiche -> if (e.id.startsWith("l-") || e.id.startsWith("g-")) EcranLigue(pile, e.id) else EcranFiche(pile, e.id)
            is Ecran.Lecture -> EcranLecture(e.demande)
            Ecran.Famille -> EcranFamille(pile)
            Ecran.Tableau -> EcranTableau(pile)
            is Ecran.Avatar -> EcranAvatar(pile, e.profil)
        }
        }
        // notifications : relues toutes les 15 s (cloche) ; les nouvelles s'affichent aussi en bas de l'écran
        LaunchedEffect(Unit) {
            while (true) {
                val j = App.serveur.jetonProfil
                if (j.isNotEmpty()) fr.pdfl.tv.data.CentreNotifications.relire(App.bib, j)
                delay(15_000)
            }
        }
        val nv = fr.pdfl.tv.data.CentreNotifications.nouvelle.value
        LaunchedEffect(nv) { if (nv.isNotEmpty()) { App.message.value = nv; fr.pdfl.tv.data.CentreNotifications.nouvelle.value = "" } }
        // message (erreur de lecture…) en bas de l'écran, 6 s
        val m = App.message.value
        if (m.isNotEmpty()) {
            Text(m, color = Color.White, fontSize = 16.sp, modifier = Modifier.align(Alignment.BottomCenter).padding(30.dp)
                .clip(RoundedCornerShape(6.dp)).background(Color(0xEE333333)).padding(horizontal = 20.dp, vertical = 12.dp))
            LaunchedEffect(m) { delay(6000); App.message.value = "" }
        }
        FenetreMiseAJour()
    }
}
