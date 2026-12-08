package fr.pdfl.tv.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import fr.pdfl.tv.App
import fr.pdfl.tv.data.Authentification
import fr.pdfl.tv.data.Utilisateur
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ChampTexte(valeur: String, change: (String) -> Unit, motDePasse: Boolean = false, modifier: Modifier = Modifier, valider: () -> Unit = {}) {
    val source = remember { MutableInteractionSource() }
    val focus by source.collectIsFocusedAsState()
    BasicTextField(
        value = valeur, onValueChange = change, singleLine = true, interactionSource = source,
        textStyle = TextStyle(color = Color.White, fontSize = 22.sp),
        cursorBrush = SolidColor(Color.White),
        visualTransformation = if (motDePasse) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (motDePasse) KeyboardType.Password else KeyboardType.Uri, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { valider() }),
        modifier = modifier
            .width(560.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFF333333))
            .border(BorderStroke(2.dp, if (focus) Color.White else Color(0xFF555555)), RoundedCornerShape(6.dp))
            .padding(horizontal = 18.dp, vertical = 14.dp),
    )
}

@Composable
fun Titre(t: String, taille: Int = 40) = Text(t, fontSize = taille.sp, fontWeight = FontWeight.Bold, color = Color.White)

// ---------------- adresse du serveur ----------------
@Composable
fun EcranAdresse(pile: Pile) {
    val s = App.serveur
    var adresse by remember { mutableStateOf(s.adresse.ifEmpty { "http://192.168.1.79:8096" }) }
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
                runCatching { App.bib.profils() }
                    .onSuccess { pile.remplacerTout(Ecran.Profils) }
                    .onFailure { erreur = "Serveur introuvable à cette adresse (${it.message})"; s.adresse = ancienne }
                attente = false
            }
        }
    }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("PDFL", fontSize = 64.sp, fontWeight = FontWeight.Black, color = Couleurs.rouge)
        Spacer(Modifier.height(24.dp))
        Titre("Adresse du serveur", 28)
        Spacer(Modifier.height(16.dp))
        ChampTexte(adresse, { adresse = it }, modifier = Modifier.focusRequester(fr), valider = essayer)
        Spacer(Modifier.height(20.dp))
        Bouton(if (attente) "Connexion…" else "Continuer", principal = true) { essayer() }
        if (erreur.isNotEmpty()) Text(erreur, color = Couleurs.rouge, modifier = Modifier.padding(top = 16.dp))
    }
    LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
}

// ---------------- « Qui regarde ? » ----------------
@Composable
fun EcranProfils(pile: Pile) {
    val s = App.serveur
    var profils by remember { mutableStateOf<List<Utilisateur>?>(null) }
    var erreur by remember { mutableStateOf("") }
    val portee = rememberCoroutineScope()
    val premier = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        val connus = s.profilsConnus
        runCatching { App.bib.profils() }
            .onSuccess { pub -> profils = pub + connus.filterKeys { k -> pub.none { it.Id == k } }.map { (k, v) -> Utilisateur(Id = k, Name = v) } }
            .onFailure { erreur = it.message ?: "erreur"; if (connus.isNotEmpty()) profils = connus.map { (k, v) -> Utilisateur(Id = k, Name = v) } }
    }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Titre("Qui regarde ?", 46)
        Spacer(Modifier.height(48.dp))
        val l = profils
        if (l == null) Text(if (erreur.isEmpty()) "Chargement…" else "Serveur injoignable : $erreur", color = Couleurs.gris)
        else Row(horizontalArrangement = Arrangement.spacedBy(36.dp)) {
            l.forEachIndexed { i, u ->
                Profil(u, if (i == 0) Modifier.focusRequester(premier) else Modifier) {
                    s.utilisateurId = u.Id
                    if (s.jeton.isNotEmpty()) {
                        portee.launch {
                            // jeton encore valable ? sinon on redemande
                            runCatching { App.bib.moi() }
                                .onSuccess { pile.remplacerTout(Ecran.Principal()) }
                                .onFailure { s.oublierJeton(u.Id); pile.aller(Ecran.MotDePasse(u.Id, u.Name)) }
                        }
                    } else if (!u.HasPassword) {
                        portee.launch {
                            runCatching { App.bib.connecter(u.Name, "") }
                                .onSuccess { a -> enregistrer(a); pile.remplacerTout(Ecran.Principal()) }
                                .onFailure { pile.aller(Ecran.MotDePasse(u.Id, u.Name)) }
                        }
                    } else pile.aller(Ecran.MotDePasse(u.Id, u.Name))
                }
            }
        }
        Spacer(Modifier.height(64.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Bouton("Autre profil", modifier = if (l != null && l.isEmpty()) Modifier.focusRequester(premier) else Modifier) { pile.aller(Ecran.MotDePasse("", "")) }
            Bouton("Changer de serveur") { pile.aller(Ecran.Adresse) }
        }
    }
    LaunchedEffect(profils, erreur) { if (profils != null || erreur.isNotEmpty()) { delay(150); runCatching { premier.requestFocus() } } }
}

private fun enregistrer(a: Authentification) {
    val s = App.serveur
    val u = a.User ?: return
    s.utilisateurId = u.Id
    s.jeton = a.AccessToken
    s.profilsConnus = s.profilsConnus + (u.Id to u.Name)
}

@Composable
private fun Profil(u: Utilisateur, modifier: Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focus by source.collectIsFocusedAsState()
    val echelle by animateFloatAsState(if (focus) 1.12f else 1f, label = "p")
    val couleurs = listOf(Color(0xFF0071EB), Color(0xFFE50914), Color(0xFF2FA84F), Color(0xFFF5B50E), Color(0xFF8C3FD1))
    Column(modifier.scale(echelle).clickable(interactionSource = source, indication = null) { onClick() }, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(150.dp).clip(RoundedCornerShape(8.dp))
                .border(BorderStroke(4.dp, if (focus) Color.White else Color.Transparent), RoundedCornerShape(8.dp))
                .background(couleurs[(u.Name.hashCode() and 0x7fffffff) % couleurs.size]),
            contentAlignment = Alignment.Center,
        ) {
            if (u.PrimaryImageTag != null) AsyncImage(App.serveur.image(u.Id, "Primary", u.PrimaryImageTag, 300).replace("/Items/", "/Users/"),
                null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Text(u.Name.take(1).uppercase(), fontSize = 64.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
        Spacer(Modifier.height(12.dp))
        Text(u.Name, color = if (focus) Color.White else Couleurs.gris, fontSize = 20.sp, textAlign = TextAlign.Center)
    }
}

// ---------------- mot de passe ou connexion rapide ----------------
@Composable
fun EcranMotDePasse(pile: Pile, id: String, nomDepart: String) {
    var nom by remember { mutableStateOf(nomDepart) }
    var mdp by remember { mutableStateOf("") }
    var erreur by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    val portee = rememberCoroutineScope()
    val fr = remember { FocusRequester() }
    val valider: () -> Unit = {
        portee.launch {
            runCatching { App.bib.connecter(nom, mdp) }
                .onSuccess { a -> enregistrer(a); pile.remplacerTout(Ecran.Principal()) }
                .onFailure { erreur = "Mot de passe incorrect" }
        }
    }
    // connexion rapide : on valide le code depuis un autre appareil déjà connecté (PC, téléphone)
    LaunchedEffect(Unit) {
        val debut = runCatching { App.bib.connexionRapideDebut() }.getOrNull() ?: return@LaunchedEffect
        code = debut.Code
        repeat(300) {
            delay(2000)
            val e = runCatching { App.bib.connexionRapideEtat(debut.Secret) }.getOrNull()
            if (e?.Authenticated == true) {
                runCatching { App.bib.connexionRapideFin(debut.Secret) }.onSuccess { a ->
                    if (a.User != null) { enregistrer(a); pile.remplacerTout(Ecran.Principal()) }
                }
                return@LaunchedEffect
            }
        }
    }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        if (nomDepart.isNotEmpty()) Titre(nomDepart, 40)
        else {
            Titre("Se connecter", 40)
            Spacer(Modifier.height(20.dp))
            Text("Nom du profil", color = Couleurs.gris, fontSize = 18.sp)
            Spacer(Modifier.height(8.dp))
            ChampTexte(nom, { nom = it }, modifier = Modifier.focusRequester(fr))
        }
        Spacer(Modifier.height(28.dp))
        Text("Mot de passe", color = Couleurs.gris, fontSize = 18.sp)
        Spacer(Modifier.height(8.dp))
        ChampTexte(mdp, { mdp = it }, motDePasse = true, modifier = if (nomDepart.isNotEmpty()) Modifier.focusRequester(fr) else Modifier, valider = valider)
        Spacer(Modifier.height(18.dp))
        Bouton("Se connecter", principal = true) { valider() }
        if (erreur.isNotEmpty()) Text(erreur, color = Couleurs.rouge, modifier = Modifier.padding(top = 12.dp))
        if (code.isNotEmpty()) {
            Spacer(Modifier.height(40.dp))
            Text("ou, sans taper de mot de passe : sur le PC, 👤 → Connexion rapide, puis entre ce code", color = Couleurs.gris, fontSize = 16.sp)
            Spacer(Modifier.height(10.dp))
            Text(code, color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.Black, letterSpacing = 8.sp)
        }
    }
    LaunchedEffect(Unit) { delay(150); runCatching { fr.requestFocus() } }
}
