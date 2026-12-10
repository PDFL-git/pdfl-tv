package fr.pdfl.mobile.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import fr.pdfl.mobile.App
import fr.pdfl.tv.data.CentreNotifications
import fr.pdfl.tv.data.Profil
import kotlinx.coroutines.delay

/** Écrans de l'appli (pile : le bouton Retour revient au précédent). */
sealed class Ecran {
    data object Adresse : Ecran()
    data object Autoriser : Ecran()
    data object Profils : Ecran()
    data class Code(val profil: Profil) : Ecran()
    data object Principal : Ecran()
    data class Fiche(val id: String) : Ecran()
    data object Recherche : Ecran()
    data object MaListe : Ecran()
    data object AVenir : Ecran()
    data object Tableau : Ecran()
    data class Avatar(val profil: Profil) : Ecran()
}

enum class Onglet(val nom: String) { ACCUEIL("Accueil"), FILMS("Films"), SERIES("Séries"), DECOUVRIR("Découvrir"), TELECHARGEMENTS("Téléch.") }

/** Onglet affiché (gardé quand on ouvre une fiche puis qu'on revient). */
object MemoireOnglet { val onglet = mutableStateOf(Onglet.ACCUEIL) }

class Pile(depart: Ecran) {
    val ecrans = mutableStateListOf(depart)
    val actuel get() = ecrans.last()
    fun aller(e: Ecran) { if (ecrans.lastOrNull() != e) ecrans.add(e) }
    fun remplacerTout(e: Ecran) { ecrans.clear(); ecrans.add(e) }
    fun retour(): Boolean { if (ecrans.size <= 1) return false; ecrans.removeAt(ecrans.size - 1); return true }
    /** Ouvre la fiche d'une vignette (épisode → sa série). */
    fun fiche(v: fr.pdfl.tv.data.Vignette) = aller(Ecran.Fiche(if (v.estEpisode && v.serie != null) v.serie!! else v.id))
}

@Composable
fun AppPdfl() {
    val s = App.serveur
    val pile = remember {
        Pile(when {
            s.adresse.isEmpty() -> Ecran.Adresse
            s.jetonAppareil.isEmpty() -> Ecran.Autoriser
            else -> Ecran.Profils
        })
    }
    BackHandler(enabled = pile.ecrans.size > 1) { pile.retour() }
    // chaque écran de la pile garde son défilement quand on revient dessus
    val etats = rememberSaveableStateHolder()
    val connecte = pile.ecrans.any { it is Ecran.Principal }
    // notifications relues toutes les 15 s (cloche)
    if (connecte) LaunchedEffect(s.profil?.id) {
        while (true) { CentreNotifications.relire(App.bib, s.profil?.id); delay(15_000) }
    }
    Box(Modifier.fillMaxSize().background(Couleurs.fond)) {
        val i = pile.ecrans.size - 1
        val actuel = pile.actuel
        key(i, actuel) {
            etats.SaveableStateProvider("$i:$actuel") {
                when (val e = actuel) {
                    Ecran.Adresse -> EcranAdresse(pile)
                    Ecran.Autoriser -> EcranAutoriser(pile)
                    Ecran.Profils -> EcranProfils(pile)
                    is Ecran.Code -> EcranCode(pile, e.profil)
                    Ecran.Principal -> EcranPrincipal(pile)
                    is Ecran.Fiche -> EcranFiche(pile, e.id)
                    Ecran.Recherche -> EcranRecherche(pile)
                    Ecran.MaListe -> EcranGrilleSimple(pile, "Ma liste", "maliste") { App.bib.maListe() }
                    Ecran.AVenir -> EcranGrilleSimple(pile, "À venir", "avenir") { App.bib.aVenir() }
                    Ecran.Tableau -> EcranTableau(pile)
                    is Ecran.Avatar -> EcranAvatar(pile, e.profil)
                }
            }
        }
        FenetreMiseAJour()
    }
}
