package fr.pdfl.bureau

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.pdfl.tv.data.ErreurServeur
import fr.pdfl.tv.data.Profil
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun Champ(
    valeur: String, change: (String) -> Unit, etiquette: String, motDePasse: Boolean = false, chiffres: Boolean = false,
    modifier: Modifier = Modifier, largeur: Int = 460, valider: () -> Unit = {},
) {
    OutlinedTextField(
        value = valeur, onValueChange = change, singleLine = true,
        label = { Text(etiquette) },
        visualTransformation = if (motDePasse) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (chiffres) KeyboardType.NumberPassword else if (motDePasse) KeyboardType.Password else KeyboardType.Uri, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { valider() }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Color.White, unfocusedBorderColor = Color(0xFF555555), focusedLabelColor = Color.White,
            unfocusedLabelColor = Couleurs.gris, cursorColor = Color.White, focusedContainerColor = Color(0xFF333333), unfocusedContainerColor = Color(0xFF333333),
        ),
        modifier = modifier.width(largeur.dp).onFocusChanged { Saisie.active = it.isFocused }
            .onPreviewEnter(valider),
    )
}

/** Entrée valide le formulaire. */
fun Modifier.onPreviewEnter(action: () -> Unit): Modifier = this.onPreviewKeyEvent { e ->
    if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.NumPadEnter)) { action(); true } else false
}

@Composable
private fun Logo() {
    Text("PDFL", fontSize = 64.sp, fontWeight = FontWeight.Black, color = Couleurs.rouge)
    Spacer(Modifier.height(28.dp))
}

@Composable
private fun Titre(t: String, taille: Int = 34) = Text(t, fontSize = taille.sp, fontWeight = FontWeight.Bold, color = Color.White)

// ---------------- 1. adresse du serveur ----------------
@Composable
fun EcranAdresse(pile: Pile) {
    val s = App.serveur
    var adresse by remember { mutableStateOf(s.adresse.ifEmpty { "http://192.168.1.79:8095" }) }
    var erreur by remember { mutableStateOf("") }
    var attente by remember { mutableStateOf(false) }
    val portee = rememberCoroutineScope()
    val fr = remember { FocusRequester() }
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
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Logo()
        Titre("Adresse du serveur", 26)
        Spacer(Modifier.height(18.dp))
        Champ(adresse, { adresse = it }, "Adresse", modifier = Modifier.focusRequester(fr), valider = essayer)
        Spacer(Modifier.height(20.dp))
        Bouton(if (attente) "Connexion…" else "Continuer", principal = true) { essayer() }
        if (erreur.isNotEmpty()) Text(erreur, color = Couleurs.rouge, modifier = Modifier.padding(top = 16.dp))
    }
    LaunchedEffect(Unit) { delay(100); runCatching { fr.requestFocus() } }
}

// ---------------- 2. autoriser ce PC (ou créer le profil administrateur au tout premier lancement) ----------------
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
    val fr = remember { FocusRequester() }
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
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Logo()
        val p = premier
        if (p == null) { Text("Chargement…", color = Couleurs.gris); return@Column }
        Titre(if (p) "Crée ton profil administrateur" else "Autoriser ce PC")
        Spacer(Modifier.height(8.dp))
        Text(if (p) "Tout premier lancement : ce profil gérera la famille et les appareils."
            else "Une seule fois : le nom et le mot de passe d'un profil de la famille.", color = Couleurs.gris, fontSize = 16.sp)
        Spacer(Modifier.height(24.dp))
        Champ(nom, { nom = it }, "Nom du profil", modifier = Modifier.focusRequester(fr), valider = valider)
        Spacer(Modifier.height(12.dp))
        Champ(mdp, { mdp = it }, "Mot de passe", motDePasse = true, valider = valider)
        if (p) { Spacer(Modifier.height(12.dp)); Champ(mdp2, { mdp2 = it }, "Mot de passe (encore)", motDePasse = true, valider = valider) }
        Spacer(Modifier.height(22.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Bouton(if (attente) "…" else if (p) "Créer" else "Autoriser", principal = true) { valider() }
            Bouton("Changer de serveur") { pile.aller(Ecran.Adresse) }
        }
        if (erreur.isNotEmpty()) Text(erreur, color = Couleurs.rouge, modifier = Modifier.padding(top = 16.dp))
    }
    LaunchedEffect(premier) { if (premier != null) { delay(100); runCatching { fr.requestFocus() } } }
}

// ---------------- 3. « Qui regarde ? » ----------------
@Composable
fun EcranProfils(pile: Pile) {
    val s = App.serveur
    var profils by remember { mutableStateOf<List<Profil>?>(null) }
    var erreur by remember { mutableStateOf("") }
    val portee = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        runCatching { App.bib.profils() }
            .onSuccess { profils = it }
            .onFailure {
                if (it is ErreurServeur && it.code == 401) { s.jetonAppareil = ""; pile.remplacerTout(Ecran.Autoriser) } else erreur = it.message ?: "erreur"
            }
    }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Titre("Qui regarde ?", 50)
        Spacer(Modifier.height(44.dp))
        val l = profils
        if (l == null) Text(if (erreur.isEmpty()) "Chargement…" else "Serveur injoignable : $erreur", color = Couleurs.gris)
        else Row(horizontalArrangement = Arrangement.spacedBy(34.dp)) {
            l.forEach { p ->
                CarteProfil(p) {
                    if (p.code) pile.aller(Ecran.Code(p))
                    else portee.launch {
                        runCatching { App.bib.ouvrirProfil(p.id, null) }
                            .onSuccess { r -> s.jetonProfil = r.jeton; s.profil = r.profil ?: p; Memoire.vider(); pile.remplacerTout(Ecran.Principal()) }
                            .onFailure {
                                if (it is ErreurServeur && it.code == 401) { s.jetonAppareil = ""; pile.remplacerTout(Ecran.Autoriser) } else erreur = it.message ?: "erreur"
                            }
                    }
                }
            }
        }
        Spacer(Modifier.height(60.dp))
        Bouton("Changer de serveur") { pile.aller(Ecran.Adresse) }
        if (erreur.isNotEmpty() && l != null) Text(erreur, color = Couleurs.rouge, modifier = Modifier.padding(top = 16.dp))
    }
}

@Composable
fun CarteProfil(p: Profil, taille: Int = 150, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val survol by source.collectIsHoveredAsState()
    val echelle by animateFloatAsState(if (survol) 1.06f else 1f, label = "p")
    Column(Modifier.scale(echelle).hoverable(source).main().clickable(interactionSource = source, indication = null) { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(taille.dp).clip(RoundedCornerShape(6.dp))
                .border(BorderStroke(4.dp, if (survol) Color.White else Color.Transparent), RoundedCornerShape(6.dp))
                .background(couleur(p.couleur)),
            contentAlignment = Alignment.Center,
        ) {
            Text(p.nom.take(1).uppercase(), fontSize = (taille * 0.43f).sp, fontWeight = FontWeight.Bold, color = Color.White)
            if (p.code) Text("🔒", fontSize = 18.sp, modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text(p.nom, color = if (survol) Color.White else Couleurs.gris, fontSize = 20.sp, textAlign = TextAlign.Center)
    }
}

// ---------------- 4. code à 4 chiffres ----------------
@Composable
fun EcranCode(pile: Pile, p: Profil) {
    val s = App.serveur
    var code by remember { mutableStateOf("") }
    var erreur by remember { mutableStateOf("") }
    val portee = rememberCoroutineScope()
    val fr = remember { FocusRequester() }
    val valider: () -> Unit = {
        portee.launch {
            runCatching { App.bib.ouvrirProfil(p.id, code) }
                .onSuccess { r -> s.jetonProfil = r.jeton; s.profil = r.profil ?: p; Memoire.vider(); pile.remplacerTout(Ecran.Principal()) }
                .onFailure { erreur = it.message ?: "Code incorrect"; code = "" }
        }
    }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        CarteProfil(p, 110) {}
        Spacer(Modifier.height(30.dp))
        Titre("Entre le code du profil", 26)
        Spacer(Modifier.height(18.dp))
        Champ(code, { v -> code = v.filter { it.isDigit() }.take(4); if (code.length == 4) valider() }, "Code",
            motDePasse = true, chiffres = true, largeur = 200, modifier = Modifier.focusRequester(fr), valider = valider)
        if (erreur.isNotEmpty()) Text(erreur, color = Couleurs.rouge, modifier = Modifier.padding(top = 16.dp))
    }
    LaunchedEffect(Unit) { delay(100); runCatching { fr.requestFocus() } }
}
