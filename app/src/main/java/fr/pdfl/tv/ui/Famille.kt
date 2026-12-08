package fr.pdfl.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import fr.pdfl.tv.App
import fr.pdfl.tv.data.Appareil
import fr.pdfl.tv.data.Profil
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Âges proposés pour un profil (valeur → nom). -1 = tout. */
private val AGES = listOf(-1 to "Tout", 16 to "16 ans", 12 to "12 ans", 10 to "10 ans", 0 to "Tous publics")
private fun nomAge(a: Int?) = when (a) { null, -1 -> "Tout (adulte)"; 0 -> "Tous publics"; else -> "$a ans et moins" }

/** « Gérer la famille » à la télécommande : profils (code, âge, administrateur) et appareils autorisés. */
@Composable
fun EcranFamille(pile: Pile) {
    var profils by remember { mutableStateOf<List<Profil>>(emptyList()) }
    var appareils by remember { mutableStateOf<List<Appareil>>(emptyList()) }
    var message by remember { mutableStateOf("") }
    var edition by remember { mutableStateOf<Profil?>(null) }
    var recharger by remember { mutableIntStateOf(0) }
    val portee = rememberCoroutineScope()
    val premier = remember { FocusRequester() }
    LaunchedEffect(recharger) {
        runCatching { profils = App.bib.profilsAdmin(); appareils = App.bib.appareils() }.onFailure { message = it.message ?: "erreur" }
    }
    val e = edition
    if (e != null) {
        FormulaireProfil(e, message, fermer = { edition = null; message = ""; recharger++ }) { nom, mdp, code, admin, age ->
            message = ""
            portee.launch {
                runCatching { App.bib.enregistrerProfil(e.id.ifEmpty { null }, nom, mdp, code, admin, age) }
                    .onSuccess { edition = null; recharger++ }
                    .onFailure { message = it.message ?: "erreur" }
            }
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize().background(Couleurs.fond), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 80.dp, vertical = 40.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Titre("Gérer la famille") }
        if (message.isNotEmpty()) item { Text(message, color = Couleurs.rouge, fontSize = 18.sp) }
        item { Text("Profils", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp)) }
        items(profils, key = { it.id }) { p ->
            LigneFocus(Modifier.then(if (p == profils.first()) Modifier.focusRequester(premier) else Modifier), onClick = { edition = p }) { focus ->
                Box(Modifier.size(54.dp).clip(RoundedCornerShape(5.dp)).background(couleur(p.couleur)), contentAlignment = Alignment.Center) {
                    Text(p.nom.take(1).uppercase(), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(18.dp))
                Column {
                    Text(p.nom, color = if (focus) Color.Black else Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(listOfNotNull(if (p.admin) "Administrateur" else null, if (p.ageMax != null) nomAge(p.ageMax) else null,
                        if (p.code) "code" else "sans code").joinToString(" · "), color = if (focus) Color.DarkGray else Couleurs.gris, fontSize = 16.sp)
                }
            }
        }
        item { Row(Modifier.padding(top = 6.dp)) { Bouton("Ajouter un profil") { edition = Profil() } } }
        item { Text("Appareils autorisés", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 26.dp)) }
        items(appareils, key = { it.id }) { a ->
            var confirmer by remember { mutableStateOf(false) }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text(a.nom + if (a.ici) "  (cet appareil)" else "", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(listOfNotNull(a.par?.let { "autorisé par $it" }, a.ip).joinToString(" · "), color = Couleurs.gris, fontSize = 15.sp)
                }
                if (!a.ici) {
                    if (confirmer) Bouton("Confirmer le retrait", principal = true) {
                        portee.launch { runCatching { App.bib.retirerAppareil(a.id) }.onSuccess { recharger++ }.onFailure { message = it.message ?: "erreur" } }
                    } else Bouton("Retirer") { confirmer = true }
                }
            }
        }
        item { Spacer(Modifier.height(40.dp)) }
    }
    LaunchedEffect(profils.isNotEmpty()) { if (profils.isNotEmpty()) { delay(100); runCatching { premier.requestFocus() } } }
}

@Composable
private fun LigneFocus(modifier: Modifier = Modifier, onClick: () -> Unit, contenu: @Composable (Boolean) -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focus by source.collectIsFocusedAsState()
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(if (focus) Color.White else Color(0x22FFFFFF))
            .clickable(interactionSource = source, indication = null) { onClick() }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { contenu(focus) }
}

@Composable
private fun FormulaireProfil(p: Profil, message: String, fermer: () -> Unit, enregistrer: (String?, String?, String?, Boolean?, Int?) -> Unit) {
    val nouveau = p.id.isEmpty()
    var nom by remember { mutableStateOf(p.nom) }
    var mdp by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var retirerCode by remember { mutableStateOf(false) }
    var admin by remember { mutableStateOf(p.admin) }
    var age by remember { mutableIntStateOf(p.ageMax ?: -1) }
    var supprimer by remember { mutableStateOf(false) }
    val portee = rememberCoroutineScope()
    val fr = remember { FocusRequester() }
    LazyColumn(Modifier.fillMaxSize().background(Couleurs.fond), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 80.dp, vertical = 40.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Titre(if (nouveau) "Nouveau profil" else "Modifier « ${p.nom} »") }
        if (message.isNotEmpty()) item { Text(message, color = Couleurs.rouge, fontSize = 18.sp) }
        item { Column { Etiq("Nom"); ChampTexte(nom, { nom = it.take(40) }, modifier = Modifier.focusRequester(fr)) } }
        item { Column { Etiq(if (nouveau) "Mot de passe (8 caractères minimum, facultatif sauf administrateur)" else "Nouveau mot de passe (vide = inchangé)"); ChampTexte(mdp, { mdp = it }, motDePasse = true) } }
        item { Column {
            Etiq(if (p.code) "Nouveau code à 4 chiffres (vide = inchangé)" else "Code à 4 chiffres (facultatif)")
            Row(verticalAlignment = Alignment.CenterVertically) {
                ChampTexte(code, { v -> code = v.filter { it.isDigit() }.take(4); if (code.isNotEmpty()) retirerCode = false }, motDePasse = true, chiffres = true, largeur = 220)
                if (p.code) { Spacer(Modifier.width(16.dp)); Bouton(if (retirerCode) "✓ Code retiré" else "Retirer le code", actif = retirerCode) { retirerCode = !retirerCode; code = "" } }
            }
        } }
        item { Column {
            Etiq("Administrateur (gère la famille)")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Bouton("Oui", actif = admin) { admin = true }
                Bouton("Non", actif = !admin) { admin = false }
            }
        } }
        if (!admin) item { Column {
            Etiq("Titres visibles (âge maximum)")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { AGES.forEach { (v, n) -> Bouton((if (v == age) "✓ " else "") + n, actif = v == age) { age = v } } }
            if (age >= 0) Text("Âge inconnu : seulement l'animation et les films familiaux.", color = Couleurs.grisFonce, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
        } }
        item {
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Bouton("Enregistrer", principal = true) {
                    enregistrer(nom.trim().takeIf { nouveau || it != p.nom }, mdp.ifEmpty { null },
                        when { retirerCode -> ""; code.length == 4 -> code; else -> null },
                        if (nouveau || admin != p.admin) admin else null,
                        if (admin) null else if (nouveau || age != (p.ageMax ?: -1)) age else null)
                }
                Bouton("Annuler") { fermer() }
                if (!nouveau && p.id != App.serveur.profil?.id) {
                    if (supprimer) Bouton("Confirmer la suppression", principal = true) {
                        portee.launch { runCatching { App.bib.supprimerProfil(p.id) }.onSuccess { fermer() } }
                    } else Bouton("Supprimer le profil") { supprimer = true }
                }
            }
        }
    }
    LaunchedEffect(Unit) { delay(100); runCatching { fr.requestFocus() } }
}

@Composable
private fun Etiq(t: String) = Text(t, color = Couleurs.gris, fontSize = 17.sp, modifier = Modifier.padding(bottom = 6.dp))
