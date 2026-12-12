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

/** Notification du téléphone touchée : où aller (lue par AppPdfl). */
object OuvertureNotif {
    data class Demande(val n: String, val id: String?, val cible: String?)
    val demande = androidx.compose.runtime.mutableStateOf<Demande?>(null)
    fun lire(i: android.content.Intent?) {
        val n = i?.getStringExtra("notif_n") ?: return
        demande.value = Demande(n, i.getStringExtra("notif_id"), i.getStringExtra("notif_cible"))
        i.removeExtra("notif_n")
    }
}

enum class Onglet(val nom: String) { ACCUEIL("Accueil"), DIRECT("Direct"), FILMS("Films"), SERIES("Séries"), DECOUVRIR("Découvrir"), CONCERTS("Concerts"), SPORTS("Sports"), TELECHARGEMENTS("Téléch.") }

/** Onglet affiché (gardé quand on ouvre une fiche puis qu'on revient). */
object MemoireOnglet { val onglet = mutableStateOf(Onglet.ACCUEIL) }

class Pile(depart: Ecran) {
    val ecrans = mutableStateListOf(depart)
    val actuel get() = ecrans.last()
    fun aller(e: Ecran) { if (ecrans.lastOrNull() != e) ecrans.add(e) }
    fun remplacerTout(e: Ecran) { ecrans.clear(); ecrans.add(e) }
    fun retour(): Boolean { if (ecrans.size <= 1) return false; ecrans.removeAt(ecrans.size - 1); return true }
    /** Ouvre la fiche d'une vignette (épisode → sa série). */
    fun fiche(v: fr.pdfl.tv.data.Vignette) = if (v.type == "info") Unit else aller(Ecran.Fiche(if (v.estEpisode && v.serie != null) v.serie!! else v.id))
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
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // notifications relues toutes les 15 s (cloche) ; les nouvelles s'affichent aussi dans la barre du téléphone
    if (connecte) LaunchedEffect(s.profil?.id) {
        while (true) {
            CentreNotifications.relire(App.bib, s.profil?.id)
            if (CentreNotifications.liste.value.isNotEmpty()) fr.pdfl.mobile.data.Alertes.afficher(ctx, CentreNotifications.liste.value)
            delay(15_000)
        }
    }
    // notifications instantanées (Firebase) : le téléphone donne son adresse au serveur pour ce profil
    if (connecte) LaunchedEffect(s.profil?.id) { fr.pdfl.mobile.data.Alertes.inscrire(ctx) }
    // Android 13 et plus : autorisation d'afficher des notifications (demandée une fois, après l'ouverture d'un profil)
    val autorisation = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }
    if (connecte) LaunchedEffect(Unit) {
        if (android.os.Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.POST_NOTIFICATIONS)
            != android.content.pm.PackageManager.PERMISSION_GRANTED) autorisation.launch(android.Manifest.permission.POST_NOTIFICATIONS)
    }
    // clic sur une notification du téléphone : profil déjà ouvert sur ce téléphone → directement au bon endroit
    val clic = OuvertureNotif.demande.value
    LaunchedEffect(clic) {
        val c = clic ?: return@LaunchedEffect
        OuvertureNotif.demande.value = null
        if (s.jetonProfil.isEmpty()) return@LaunchedEffect
        if (s.profil == null) {
            runCatching { s.choisirAdresse(); App.bib.moi() }.onSuccess { s.profil = it }.onFailure { return@LaunchedEffect }
        }
        if (pile.ecrans.none { it is Ecran.Principal }) pile.remplacerTout(Ecran.Principal)
        runCatching { CentreNotifications.lu(App.bib, c.n) }
        when (c.cible) {
            "telechargements" -> { MemoireOnglet.onglet.value = Onglet.TELECHARGEMENTS; while (pile.actuel != Ecran.Principal && pile.retour()) Unit }
            "avenir" -> pile.aller(Ecran.AVenir)
            else -> c.id?.let { pile.aller(Ecran.Fiche(it)) }
        }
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
                    is Ecran.Fiche -> if (e.id.startsWith("l-") || e.id.startsWith("g-")) EcranLigue(pile, e.id) else EcranFiche(pile, e.id)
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
