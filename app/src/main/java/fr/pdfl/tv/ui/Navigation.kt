package fr.pdfl.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import fr.pdfl.tv.App
import fr.pdfl.tv.data.Profil

/** Écrans de l'appli (pile : le bouton Retour revient au précédent). */
sealed class Ecran {
    data object Adresse : Ecran()
    data object Autoriser : Ecran()
    data object Profils : Ecran()
    data class Code(val profil: Profil) : Ecran()
    data class Principal(val onglet: Onglet = Onglet.ACCUEIL) : Ecran()
    data class Fiche(val id: String) : Ecran()
    data object Famille : Ecran()
    data class Avatar(val profil: fr.pdfl.tv.data.Profil) : Ecran()
}

enum class Onglet { RECHERCHE, ACCUEIL, SERIES, FILMS, MA_LISTE }

class Pile(depart: Ecran) {
    val ecrans = mutableStateListOf(depart)
    val actuel get() = ecrans.last()
    fun aller(e: Ecran) { ecrans.add(e) }
    fun remplacerTout(e: Ecran) { ecrans.clear(); ecrans.add(e) }
    fun retour(): Boolean { if (ecrans.size <= 1) return false; ecrans.removeAt(ecrans.size - 1); return true }
}

@Composable
fun AppPdfl() {
    val s = App.serveur
    val pile = remember {
        Pile(
            when {
                s.adresse.isEmpty() -> Ecran.Adresse
                s.jetonAppareil.isEmpty() -> Ecran.Autoriser
                else -> Ecran.Profils   // comme Netflix : « Qui regarde ? » à chaque ouverture
            }
        )
    }
    BackHandler(enabled = pile.ecrans.size > 1) { pile.retour() }
    Box(Modifier.fillMaxSize().background(Couleurs.fond)) {
        when (val e = pile.actuel) {
            Ecran.Adresse -> EcranAdresse(pile)
            Ecran.Autoriser -> EcranAutoriser(pile)
            Ecran.Profils -> EcranProfils(pile)
            is Ecran.Code -> EcranCode(pile, e.profil)
            is Ecran.Principal -> EcranPrincipal(pile, e.onglet)
            is Ecran.Fiche -> AvecMenu(pile) { EcranFiche(pile, e.id) }
            Ecran.Famille -> EcranFamille(pile)
            is Ecran.Avatar -> EcranAvatar(pile, e.profil)
        }
        FenetreMiseAJour()
    }
}
