package fr.pdfl.bureau

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import fr.pdfl.tv.data.Appareil
import fr.pdfl.tv.data.Profil
import kotlinx.coroutines.launch

/** Âges proposés pour un profil (valeur envoyée au serveur → nom affiché). -1 = tout. */
val AGES = listOf(-1 to "Tout (adulte)", 16 to "16 ans et moins", 12 to "12 ans et moins", 10 to "10 ans et moins", 0 to "Tous publics")
fun nomAge(a: Int?): String = AGES.firstOrNull { it.first == (a ?: -1) }?.second ?: "Tout (adulte)"

/** « Gérer la famille » (profil administrateur) : profils, codes, âge maximum, appareils autorisés. */
@Composable
fun EcranFamille(pile: Pile) {
    var profils by remember { mutableStateOf<List<Profil>>(emptyList()) }
    var appareils by remember { mutableStateOf<List<Appareil>>(emptyList()) }
    var message by remember { mutableStateOf("") }
    var edition by remember { mutableStateOf<Profil?>(null) }       // profil en cours de modification (id vide = nouveau)
    var recharger by remember { mutableIntStateOf(0) }
    val portee = rememberCoroutineScope()
    fun action(bloc: suspend () -> Unit) = portee.launch {
        runCatching { bloc() }.onSuccess { recharger++ }.onFailure { message = it.message ?: "erreur" }
    }
    LaunchedEffect(recharger) {
        runCatching { profils = App.bib.profilsAdmin(); appareils = App.bib.appareils() }.onFailure { message = it.message ?: "erreur" }
    }

    Box(Modifier.fillMaxSize().background(Couleurs.fond)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 80.dp, vertical = 40.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour", tint = Color.White, modifier = Modifier.size(34.dp).main().clickable { pile.retour() })
                Spacer(Modifier.width(18.dp))
                Text("Gérer la famille", color = Color.White, fontSize = 38.sp, fontWeight = FontWeight.Bold)
            }
            if (message.isNotEmpty()) Text(message, color = Couleurs.rouge, fontSize = 16.sp, modifier = Modifier.padding(top = 14.dp))

            // ---------- profils ----------
            Titre2("Profils")
            Text("Un profil sans mot de passe s'ouvre depuis « Qui regarde ? » sur un appareil déjà autorisé, mais ne peut pas autoriser un nouvel appareil.",
                color = Couleurs.grisFonce, fontSize = 14.sp, modifier = Modifier.padding(bottom = 10.dp))
            profils.forEach { p ->
                Row(Modifier.widthIn(max = 1000.dp).fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    // clic sur l'image : changer la photo de ce profil
                    ImageProfil(p, Modifier.size(56.dp).clip(RoundedCornerShape(5.dp)).main().clickable { pile.aller(Ecran.Avatar(p)) }, 56.dp)
                    Spacer(Modifier.width(18.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.nom + if (p.id == App.serveur.profil?.id) "  (toi)" else "", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        Text(listOfNotNull(
                            if (p.admin) "Administrateur" else null,
                            if (p.ageMax != null) nomAge(p.ageMax) else null,
                            if (p.code) "code à 4 chiffres" else "sans code",
                            if (p.motDePasse) "mot de passe" else "sans mot de passe",
                        ).joinToString(" · "), color = Couleurs.gris, fontSize = 14.sp)
                    }
                    Bouton("Modifier") { edition = p }
                    Spacer(Modifier.width(10.dp))
                    if (p.id != App.serveur.profil?.id) Bouton("Supprimer") {
                        message = ""
                        action { App.bib.supprimerProfil(p.id) }
                    }
                }
                HorizontalDivider(color = Color(0x22FFFFFF), modifier = Modifier.widthIn(max = 1000.dp))
            }
            Spacer(Modifier.height(14.dp))
            Bouton("Ajouter un profil", Icons.Filled.Add) { edition = Profil() }

            // ---------- appareils ----------
            // logo de l'appli, affiché à côté de « PDFL » sur tous les appareils (GIF animé possible)
            Titre2("Logo de l'appli")
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 10.dp)) {
                var version by remember { mutableStateOf(App.serveur.logo) }
                if (version != null) {
                    androidx.compose.runtime.key(version) { LogoPdfl(40.dp) }
                    Spacer(Modifier.width(24.dp))
                }
                Bouton(if (version == null) "Choisir une image (GIF animé possible)…" else "Changer") {
                    photoDuPcBrute()?.let { img -> action { version = App.bib.changerLogo(img) } }
                }
                if (version != null) { Spacer(Modifier.width(12.dp)); Bouton("Retirer") { action { version = App.bib.changerLogo(null) } } }
            }
            Titre2("Appareils autorisés")
            Text("Retirer un appareil le déconnecte : il faudra l'autoriser de nouveau (nom et mot de passe d'un profil).",
                color = Couleurs.grisFonce, fontSize = 14.sp, modifier = Modifier.padding(bottom = 10.dp))
            appareils.forEach { a -> LigneAppareil(a, { n -> action { App.bib.renommerAppareil(a.id, n) } }, { action { App.bib.retirerAppareil(a.id) } }) }
            Spacer(Modifier.height(60.dp))
        }
        edition?.let { p ->
            FormulaireProfil(p, fermer = { edition = null }) { nom, mdp, code, admin, age ->
                message = ""
                portee.launch {
                    runCatching { App.bib.enregistrerProfil(p.id.ifEmpty { null }, nom, mdp, code, admin, age) }
                        .onSuccess { edition = null; recharger++ }
                        .onFailure { message = it.message ?: "erreur" }
                }
            }
        }
    }
}

@Composable
private fun Titre2(t: String) = Text(t, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 36.dp, bottom = 6.dp))

private fun ilYa(ms: Long): String {
    val m = (System.currentTimeMillis() - ms) / 60_000
    return when { ms <= 0 -> "jamais"; m < 2 -> "à l'instant"; m < 60 -> "il y a $m min"; m < 48 * 60 -> "il y a ${m / 60} h"; else -> "il y a ${m / 1440} jours" }
}

@Composable
private fun LigneAppareil(a: Appareil, renommer: (String) -> Unit, retirer: () -> Unit) {
    var nom by remember(a.id, a.nom) { mutableStateOf(a.nom) }
    var edite by remember { mutableStateOf(false) }
    var confirmer by remember { mutableStateOf(false) }
    Row(Modifier.widthIn(max = 1000.dp).fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            if (edite) Champ(nom, { nom = it.take(60) }, "Nom de l'appareil", largeur = 360, valider = { edite = false; renommer(nom) })
            else Text(a.nom + if (a.ici) "  (cet appareil)" else "", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(listOfNotNull(a.par?.let { "autorisé par $it" }, "vu ${ilYa(a.vu)}", a.ip).joinToString(" · "), color = Couleurs.gris, fontSize = 14.sp)
        }
        if (edite) Bouton("Enregistrer") { edite = false; renommer(nom) } else Bouton("Renommer") { edite = true }
        Spacer(Modifier.width(10.dp))
        if (!a.ici) {
            if (confirmer) Bouton("Confirmer", principal = true) { confirmer = false; retirer() }
            else Bouton("Retirer") { confirmer = true }
        }
    }
    HorizontalDivider(color = Color(0x22FFFFFF), modifier = Modifier.widthIn(max = 1000.dp))
}

/** Fenêtre de création / modification d'un profil. */
@Composable
private fun FormulaireProfil(p: Profil, fermer: () -> Unit, enregistrer: (String?, String?, String?, Boolean?, Int?) -> Unit) {
    val nouveau = p.id.isEmpty()
    var nom by remember { mutableStateOf(p.nom) }
    var mdp by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var retirerCode by remember { mutableStateOf(false) }
    var admin by remember { mutableStateOf(p.admin) }
    var age by remember { mutableIntStateOf(p.ageMax ?: -1) }
    Box(Modifier.fillMaxSize().background(Color(0xCC000000)).clickable(enabled = false) {}, contentAlignment = Alignment.Center) {
        Column(Modifier.width(560.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF1F1F1F)).padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(if (nouveau) "Nouveau profil" else "Modifier « ${p.nom} »", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Champ(nom, { nom = it.take(40) }, "Nom", largeur = 496)
            Champ(mdp, { mdp = it }, if (nouveau) "Mot de passe (8 caractères min., facultatif)" else "Nouveau mot de passe (vide = inchangé)",
                motDePasse = true, largeur = 496)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Champ(code, { v -> code = v.filter { it.isDigit() }.take(4); if (code.isNotEmpty()) retirerCode = false },
                    if (p.code) "Nouveau code (vide = inchangé)" else "Code à 4 chiffres (facultatif)", motDePasse = true, chiffres = true, largeur = 300)
                if (p.code) {
                    Spacer(Modifier.width(12.dp))
                    Checkbox(retirerCode, { retirerCode = it; if (it) code = "" }, colors = CheckboxDefaults.colors(checkedColor = Couleurs.rouge))
                    Text("Retirer le code", color = Color.White, fontSize = 15.sp)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Administrateur (gère la famille)", color = Color.White, fontSize = 16.sp, modifier = Modifier.weight(1f))
                Switch(admin, { admin = it }, colors = SwitchDefaults.colors(checkedTrackColor = Couleurs.rouge))
            }
            if (!admin) Choix("Titres visibles", nomAge(age), AGES.map { it.first.toString() to it.second }, age.toString()) { age = it.toInt() }
            if (!admin && age >= 0) Text("Titres dont l'âge n'est pas connu : seulement l'animation et les films familiaux.", color = Couleurs.grisFonce, fontSize = 13.sp)
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Bouton("Enregistrer", principal = true) {
                    enregistrer(
                        nom.trim().takeIf { nouveau || it != p.nom },
                        mdp.ifEmpty { null },
                        when { retirerCode -> ""; code.length == 4 -> code; else -> null },
                        if (nouveau || admin != p.admin) admin else null,
                        if (admin) null else if (nouveau || age != (p.ageMax ?: -1)) age else null,
                    )
                }
                Bouton("Annuler") { fermer() }
            }
        }
    }
}
