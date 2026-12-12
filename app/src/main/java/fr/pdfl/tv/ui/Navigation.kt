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
    data object Tableau : Ecran()
    data class Avatar(val profil: fr.pdfl.tv.data.Profil) : Ecran()
}

enum class Onglet { RECHERCHE, ACCUEIL, DIRECT, SERIES, FILMS, MA_LISTE, DECOUVRIR, CONCERTS, SPORTS, TELECHARGEMENTS }

class Pile(depart: Ecran) {
    val ecrans = mutableStateListOf(depart)
    init { courante = this }
    val actuel get() = ecrans.last()
    fun aller(e: Ecran) { ecrans.add(e) }
    fun remplacerTout(e: Ecran) { ecrans.clear(); ecrans.add(e) }
    fun retour(): Boolean { if (ecrans.size <= 1) return false; ecrans.removeAt(ecrans.size - 1); return true }
}

/** Pile affichée (pour retrouver l'écran après un film, si Android a recréé l'appli entre-temps). */
var courante: Pile? = null

/**
 * Au lancement d'un film : écrans en cours (accueil / onglet, fiches) gardés dans les préférences.
 * Si Android recrée l'appli pendant le film (passage de la télé en HDR / Dolby Vision, mémoire), on y revient
 * au lieu de « Qui regarde ? ». Effacé à la fin du lecteur.
 */
fun memoriserEcrans() {
    val p = courante ?: return
    val l = p.ecrans.mapNotNull { e -> when (e) { is Ecran.Principal -> "P:${MemoireOnglet.onglet.value.name}"; is Ecran.Fiche -> "F:${e.id}"; else -> null } }
    App.serveur.ecrireRetour(if (l.isEmpty()) "" else "${System.currentTimeMillis()}|" + l.joinToString(";"))
}

private fun ecransRetour(): List<Ecran>? {
    val r = App.serveur.lireRetour().takeIf { it.isNotEmpty() } ?: return null
    App.serveur.ecrireRetour("")
    val (t, l) = r.split("|", limit = 2).let { (it.getOrNull(0)?.toLongOrNull() ?: 0L) to (it.getOrNull(1) ?: "") }
    if (System.currentTimeMillis() - t > 12 * 3600_000L || App.serveur.jetonProfil.isEmpty()) return null
    val e = l.split(";").mapNotNull { x ->
        when {
            x.startsWith("P:") -> runCatching { Onglet.valueOf(x.removePrefix("P:")) }.getOrNull()?.let { MemoireOnglet.onglet.value = it; Ecran.Principal(it) }
            x.startsWith("F:") -> Ecran.Fiche(x.removePrefix("F:"))
            else -> null
        }
    }
    return e.takeIf { it.isNotEmpty() && it.first() is Ecran.Principal }
}

@Composable
fun AppPdfl() {
    val s = App.serveur
    val pile = remember {
        val retour = if (s.adresse.isNotEmpty() && s.jetonAppareil.isNotEmpty()) ecransRetour() else null
        Pile(
            when {
                retour != null -> retour.first()
                s.adresse.isEmpty() -> Ecran.Adresse
                s.jetonAppareil.isEmpty() -> Ecran.Autoriser
                else -> Ecran.Profils   // comme Netflix : « Qui regarde ? » à chaque ouverture
            }
        ).also { p -> retour?.drop(1)?.forEach { p.aller(it) } }
    }
    BackHandler(enabled = pile.ecrans.size > 1) { pile.retour() }
    // à chaque changement d'écran, le menu de gauche ne peut pas prendre le focus pendant un instant
    // (sinon Android le lui donne pendant le chargement et il s'ouvre puis se referme)
    androidx.compose.runtime.LaunchedEffect(pile.actuel) { GardeMenu.pret.value = false; kotlinx.coroutines.delay(450); GardeMenu.pret.value = true }
    Box(Modifier.fillMaxSize().background(Couleurs.fond)) {
        val actuel = pile.actuel
        androidx.compose.runtime.key(actuel) { when (val e = actuel) {
            Ecran.Adresse -> EcranAdresse(pile)
            Ecran.Autoriser -> EcranAutoriser(pile)
            Ecran.Profils -> EcranProfils(pile)
            is Ecran.Code -> EcranCode(pile, e.profil)
            is Ecran.Principal -> EcranPrincipal(pile, e.onglet)
            is Ecran.Fiche -> AvecMenu(pile) { if (e.id.startsWith("l-") || e.id.startsWith("g-")) EcranLigue(pile, e.id) else EcranFiche(pile, e.id) }
            Ecran.Famille -> EcranFamille(pile)
            Ecran.Tableau -> EcranTableau(pile)
            is Ecran.Avatar -> EcranAvatar(pile, e.profil)
        } }
        NotificationsTv(pile)
        FenetreMiseAJour()
    }
}

/** le menu de gauche n'accepte le focus que lorsque l'écran est installé */
object GardeMenu { val pret = androidx.compose.runtime.mutableStateOf(true) }

/** Menu de gauche : ← sur la 1re vignette d'une rangée y va directement (sinon il fallait parfois appuyer deux fois :
 *  la rangée, un peu décalée, défilait d'abord jusqu'à son bord). */
object MenuGauche { var aller: (() -> Boolean)? = null }
