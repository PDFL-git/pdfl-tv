package fr.pdfl.mobile.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.pdfl.mobile.App
import fr.pdfl.tv.data.ErreurServeur
import fr.pdfl.tv.data.Profil
import kotlinx.coroutines.launch

@Composable
private fun Page(contenu: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center, content = contenu,
    )
}

@Composable
fun Champ(valeur: String, changer: (String) -> Unit, etiquette: String, motDePasse: Boolean = false, chiffres: Boolean = false,
          derniere: Boolean = false, valider: () -> Unit = {}, modifier: Modifier = Modifier) {
    OutlinedTextField(
        valeur, changer, label = { Text(etiquette) }, singleLine = true,
        visualTransformation = if (motDePasse) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = when { chiffres -> KeyboardType.NumberPassword; motDePasse -> KeyboardType.Password; else -> KeyboardType.Uri.takeIf { etiquette.startsWith("Adresse") } ?: KeyboardType.Text },
            imeAction = if (derniere) ImeAction.Done else ImeAction.Next),
        keyboardActions = KeyboardActions(onDone = { valider() }),
        modifier = modifier.fillMaxWidth().widthIn(max = 420.dp),
    )
}

// ---------------- 1. adresse du serveur ----------------
@Composable
fun EcranAdresse(pile: Pile) {
    val s = App.serveur
    var adresse by remember { mutableStateOf(s.adresse.ifEmpty { "http://192.168.1.79:8095" }) }
    var erreur by remember { mutableStateOf("") }
    var attente by remember { mutableStateOf(false) }
    val portee = rememberCoroutineScope()
    val essayer: () -> Unit = {
        if (!attente) {
            attente = true; erreur = ""
            val ancienne = s.adresse
            s.adresse = adresse
            portee.launch {
                runCatching { App.bib.etat() }
                    .onSuccess {
                        if (ancienne != s.adresse) { s.jetonAppareil = ""; s.jetonProfil = "" }
                        pile.remplacerTout(if (s.jetonAppareil.isEmpty()) Ecran.Autoriser else Ecran.Profils)
                    }
                    .onFailure { erreur = "Serveur PDFL introuvable à cette adresse"; s.adresse = ancienne }
                attente = false
            }
        }
    }
    Page {
        LogoPdfl(44.dp)
        Spacer(Modifier.height(28.dp))
        Text("Adresse du serveur", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("À la maison : l'adresse du NAS (ex. http://192.168.1.79:8095). Dehors : l'adresse extérieure (https://…).",
            color = Couleurs.gris, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp, bottom = 18.dp))
        Champ(adresse, { adresse = it }, "Adresse du serveur", derniere = true, valider = essayer)
        Spacer(Modifier.height(20.dp))
        Button(essayer, Modifier.fillMaxWidth().widthIn(max = 420.dp).height(50.dp)) { Text(if (attente) "Connexion…" else "Continuer", fontSize = 16.sp) }
        if (erreur.isNotEmpty()) Text(erreur, color = Couleurs.rose, modifier = Modifier.padding(top = 16.dp))
    }
}

// ---------------- 2. autoriser ce téléphone (ou créer le profil admin la toute première fois) ----------------
@Composable
fun EcranAutoriser(pile: Pile) {
    val s = App.serveur
    var premier by remember { mutableStateOf<Boolean?>(null) }
    var nom by remember { mutableStateOf("") }
    var mdp by remember { mutableStateOf("") }
    var mdp2 by remember { mutableStateOf("") }
    var erreur by remember { mutableStateOf("") }
    var attente by remember { mutableStateOf(false) }
    val portee = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        runCatching { App.bib.etat() }.onSuccess { premier = it.premierLancement }.onFailure { erreur = "Serveur injoignable"; premier = false }
    }
    val valider: () -> Unit = valider@{
        if (attente) return@valider
        erreur = ""
        if (nom.isBlank() || mdp.isEmpty()) { erreur = "Remplis le nom et le mot de passe"; return@valider }
        if (premier == true && mdp.length < 8) { erreur = "Mot de passe : 8 caractères minimum"; return@valider }
        if (premier == true && mdp != mdp2) { erreur = "Les deux mots de passe sont différents"; return@valider }
        attente = true
        portee.launch {
            runCatching { if (premier == true) App.bib.premierProfil(nom.trim(), mdp) else App.bib.autoriserAppareil(nom.trim(), mdp) }
                .onSuccess { r -> s.jetonAppareil = r.appareil; s.jetonProfil = ""; mdp = ""; mdp2 = ""; pile.remplacerTout(Ecran.Profils) }
                .onFailure { erreur = it.message ?: "Erreur" }
            attente = false
        }
    }
    Page {
        LogoPdfl(40.dp)
        Spacer(Modifier.height(24.dp))
        val p = premier
        if (p == null) { CircularProgressIndicator(); return@Page }
        Text(if (p) "Crée ton profil administrateur" else "Autoriser ce téléphone", fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(if (p) "C'est le tout premier lancement : ce profil gérera la famille et les appareils."
            else "Une seule fois : le nom et le mot de passe d'un profil de la famille.",
            color = Couleurs.gris, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp, bottom = 18.dp))
        Champ(nom, { nom = it }, "Nom du profil")
        Spacer(Modifier.height(10.dp))
        Champ(mdp, { mdp = it }, "Mot de passe", motDePasse = true, derniere = !p, valider = valider)
        if (p) { Spacer(Modifier.height(10.dp)); Champ(mdp2, { mdp2 = it }, "Mot de passe (encore)", motDePasse = true, derniere = true, valider = valider) }
        Spacer(Modifier.height(20.dp))
        Button(valider, Modifier.fillMaxWidth().widthIn(max = 420.dp).height(50.dp)) { Text(if (attente) "…" else if (p) "Créer" else "Autoriser", fontSize = 16.sp) }
        TextButton({ pile.aller(Ecran.Adresse) }) { Text("Changer de serveur", color = Couleurs.gris) }
        if (erreur.isNotEmpty()) Text(erreur, color = Couleurs.rose, modifier = Modifier.padding(top = 12.dp))
    }
}

// ---------------- 3. « Qui regarde ? » ----------------
@Composable
fun EcranProfils(pile: Pile) {
    val s = App.serveur
    var profils by remember { mutableStateOf<List<Profil>?>(null) }
    var erreur by remember { mutableStateOf("") }
    var essai by remember { mutableIntStateOf(0) }
    val portee = rememberCoroutineScope()
    LaunchedEffect(essai) {
        erreur = ""
        runCatching { App.bib.profils() }
            .onSuccess { profils = it }
            .onFailure {
                if (it is ErreurServeur && it.code == 401) { s.jetonAppareil = ""; pile.remplacerTout(Ecran.Autoriser) }
                else erreur = it.message ?: "erreur"
            }
    }
    fun ouvrir(p: Profil) {
        if (p.code) { pile.aller(Ecran.Code(p)); return }
        portee.launch {
            runCatching { App.bib.ouvrirProfil(p.id, null) }
                .onSuccess { r -> s.jetonProfil = r.jeton; s.profil = r.profil ?: p; Cache.vider(); MemoireOnglet.onglet.value = Onglet.ACCUEIL; pile.remplacerTout(Ecran.Principal) }
                .onFailure {
                    if (it is ErreurServeur && it.code == 401) { s.jetonAppareil = ""; pile.remplacerTout(Ecran.Autoriser) }
                    else erreur = it.message ?: "erreur"
                }
        }
    }
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        LogoPdfl(30.dp)
        Spacer(Modifier.height(28.dp))
        Text("Qui regarde ?", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(28.dp))
        val l = profils
        when {
            l == null && erreur.isEmpty() -> CircularProgressIndicator()
            l == null -> {
                Text("Serveur injoignable : $erreur", color = Couleurs.gris, textAlign = TextAlign.Center)
                TextButton({ essai++ }) { Text("Réessayer") }
            }
            else -> LazyVerticalGrid(GridCells.Fixed(if (l.size <= 4) 2 else 3), Modifier.widthIn(max = 460.dp).heightIn(max = 520.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                items(l, key = { it.id }) { p -> CarteProfil(p, if (l.size <= 4) 110 else 90) { ouvrir(p) } }
            }
        }
        Spacer(Modifier.height(24.dp))
        TextButton({ pile.aller(Ecran.Adresse) }) { Text("Changer de serveur", color = Couleurs.gris) }
        if (erreur.isNotEmpty() && l != null) Text(erreur, color = Couleurs.rose)
    }
}

@Composable
fun CarteProfil(p: Profil, taille: Int, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(10.dp)).clickable { onClick() }.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            ImageProfil(p, Modifier.size(taille.dp).clip(RoundedCornerShape(10.dp)), taille.dp)
            if (p.code) Text("🔒", fontSize = 16.sp, modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp))
        }
        Text(p.nom, color = Couleurs.gris, fontSize = 15.sp, maxLines = 1, modifier = Modifier.padding(top = 8.dp))
    }
}

// ---------------- 4. code à 4 chiffres d'un profil ----------------
@Composable
fun EcranCode(pile: Pile, p: Profil) {
    val s = App.serveur
    var code by remember { mutableStateOf("") }
    var erreur by remember { mutableStateOf("") }
    val portee = rememberCoroutineScope()
    val valider: () -> Unit = {
        portee.launch {
            runCatching { App.bib.ouvrirProfil(p.id, code) }
                .onSuccess { r -> s.jetonProfil = r.jeton; s.profil = r.profil ?: p; Cache.vider(); MemoireOnglet.onglet.value = Onglet.ACCUEIL; pile.remplacerTout(Ecran.Principal) }
                .onFailure { erreur = it.message ?: "Code incorrect"; code = "" }
        }
    }
    Page {
        CarteProfil(p, 100) {}
        Spacer(Modifier.height(24.dp))
        Text("Code du profil", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        Champ(code, { v -> code = v.filter { it.isDigit() }.take(4); if (code.length == 4) valider() }, "4 chiffres",
            motDePasse = true, chiffres = true, derniere = true, valider = valider, modifier = Modifier.width(200.dp))
        if (erreur.isNotEmpty()) Text(erreur, color = Couleurs.rose, modifier = Modifier.padding(top = 14.dp))
    }
}
