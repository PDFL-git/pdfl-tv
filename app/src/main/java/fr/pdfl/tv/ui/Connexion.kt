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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import fr.pdfl.tv.App
import fr.pdfl.tv.data.ErreurServeur
import fr.pdfl.tv.data.Profil
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ChampTexte(
    valeur: String, change: (String) -> Unit, motDePasse: Boolean = false, chiffres: Boolean = false,
    modifier: Modifier = Modifier, largeur: Int = 560, valider: () -> Unit = {},
) {
    val source = remember { MutableInteractionSource() }
    val focus by source.collectIsFocusedAsState()
    BasicTextField(
        value = valeur, onValueChange = change, singleLine = true, interactionSource = source,
        textStyle = TextStyle(color = Color.White, fontSize = 22.sp, textAlign = if (chiffres) TextAlign.Center else TextAlign.Start),
        cursorBrush = SolidColor(Color.White),
        visualTransformation = if (motDePasse) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = when { chiffres -> KeyboardType.NumberPassword; motDePasse -> KeyboardType.Password; else -> KeyboardType.Uri },
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { valider() }),
        modifier = modifier
            .width(largeur.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFF333333))
            .border(BorderStroke(2.dp, if (focus) Color.White else Color(0xFF555555)), RoundedCornerShape(6.dp))
            .padding(horizontal = 18.dp, vertical = 14.dp),
    )
}

@Composable
fun Titre(t: String, taille: Int = 40) = Text(t, fontSize = taille.sp, fontWeight = FontWeight.Bold, color = Color.White)

@Composable
private fun Etiquette(t: String) {
    Text(t, color = Couleurs.gris, fontSize = 18.sp)
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun Logo() {
    LogoPdfl(64.dp)
    Spacer(Modifier.height(24.dp))
}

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
        Titre("Adresse du serveur", 28)
        Spacer(Modifier.height(16.dp))
        ChampTexte(adresse, { adresse = it }, modifier = Modifier.focusRequester(fr), valider = essayer)
        Spacer(Modifier.height(20.dp))
        Bouton(if (attente) "Connexion…" else "Continuer", principal = true) { essayer() }
        if (erreur.isNotEmpty()) Text(erreur, color = Couleurs.rouge, modifier = Modifier.padding(top = 16.dp))
    }
    LaunchedEffect(Unit) { delay(150); runCatching { fr.requestFocus() } }
}

// ---------------- 2. autoriser cet appareil (ou créer le profil admin la toute première fois) ----------------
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
        runCatching { App.bib.etat() }
            .onSuccess { premier = it.premierLancement }
            .onFailure { erreur = "Serveur injoignable"; premier = false }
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
        Titre(if (p) "Crée ton profil administrateur" else "Autoriser cet appareil", 34)
        Spacer(Modifier.height(10.dp))
        Text(
            if (p) "C'est le tout premier lancement : ce profil gérera la famille et les appareils."
            else "Une seule fois par appareil : le nom et le mot de passe d'un profil de la famille.",
            color = Couleurs.gris, fontSize = 16.sp,
        )
        Spacer(Modifier.height(24.dp))
        Etiquette("Nom du profil")
        ChampTexte(nom, { nom = it }, modifier = Modifier.focusRequester(fr))
        Spacer(Modifier.height(16.dp))
        Etiquette("Mot de passe")
        ChampTexte(mdp, { mdp = it }, motDePasse = true, valider = if (p) ({}) else valider)
        if (p) {
            Spacer(Modifier.height(16.dp))
            Etiquette("Mot de passe (encore)")
            ChampTexte(mdp2, { mdp2 = it }, motDePasse = true, valider = valider)
        }
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Bouton(if (attente) "…" else if (p) "Créer" else "Autoriser", principal = true) { valider() }
            Bouton("Changer de serveur") { pile.aller(Ecran.Adresse) }
        }
        if (erreur.isNotEmpty()) Text(erreur, color = Couleurs.rouge, modifier = Modifier.padding(top = 16.dp))
    }
    LaunchedEffect(premier) { if (premier != null) { delay(150); runCatching { fr.requestFocus() } } }
}

// ---------------- 3. « Qui regarde ? » ----------------
@Composable
fun EcranProfils(pile: Pile) {
    val s = App.serveur
    var profils by remember { mutableStateOf<List<Profil>?>(null) }
    var erreur by remember { mutableStateOf("") }
    val portee = rememberCoroutineScope()
    val premier = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { App.bib.profils() }
            .onSuccess { profils = it }
            .onFailure {
                if (it is ErreurServeur && it.code == 401) { s.jetonAppareil = ""; pile.remplacerTout(Ecran.Autoriser) }
                else erreur = it.message ?: "erreur"
            }
    }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Titre("Qui regarde ?", 46)
        Spacer(Modifier.height(48.dp))
        val l = profils
        if (l == null) Text(if (erreur.isEmpty()) "Chargement…" else "Serveur injoignable : $erreur", color = Couleurs.gris)
        // rangée qui défile (beaucoup de profils : avant, ceux qui dépassaient à droite n'étaient pas atteignables), centrée s'il y a la place
        else androidx.compose.foundation.lazy.LazyRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(if (l.size > 5) 28.dp else 36.dp, Alignment.CenterHorizontally),
            contentPadding = PaddingValues(horizontal = 60.dp, vertical = 16.dp),
        ) {
            itemsIndexed(l, key = { _, p -> p.id }) { i, p ->
                CarteProfil(p, if (i == 0) Modifier.focusRequester(premier) else Modifier, if (l.size > 5) 125 else 150) {
                    if (p.code) pile.aller(Ecran.Code(p))
                    else portee.launch {
                        runCatching { App.bib.ouvrirProfil(p.id, null) }
                            .onSuccess { r -> s.jetonProfil = r.jeton; s.profil = r.profil ?: p; viderCachesProfil(); pile.remplacerTout(Ecran.Principal()) }
                            .onFailure {
                                if (it is ErreurServeur && it.code == 401) { s.jetonAppareil = ""; pile.remplacerTout(Ecran.Autoriser) }
                                else erreur = it.message ?: "erreur"
                            }
                    }
                }
            }
        }
        Spacer(Modifier.height(64.dp))
        Bouton("Changer de serveur", modifier = if (l != null && l.isEmpty()) Modifier.focusRequester(premier) else Modifier) { pile.aller(Ecran.Adresse) }
        if (erreur.isNotEmpty() && l != null) Text(erreur, color = Couleurs.rouge, modifier = Modifier.padding(top = 16.dp))
    }
    LaunchedEffect(profils, erreur) { if (profils != null || erreur.isNotEmpty()) { delay(150); runCatching { premier.requestFocus() } } }
}

@Composable
fun CarteProfil(p: Profil, modifier: Modifier, taille: Int = 150, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focus by source.collectIsFocusedAsState()
    val echelle by animateFloatAsState(if (focus) 1.12f else 1f, label = "p")
    Column(modifier.scale(echelle).clickable(interactionSource = source, indication = null) { onClick() }, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(taille.dp).clip(RoundedCornerShape(8.dp))
                .border(BorderStroke(4.dp, if (focus) Color.White else Color.Transparent), RoundedCornerShape(8.dp))
                .background(couleur(p.couleur)),
            contentAlignment = Alignment.Center,
        ) {
            ImageProfil(p, Modifier.fillMaxSize(), taille.dp)
            if (p.code) Text("🔒", fontSize = 18.sp, modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text(p.nom, color = if (focus) Color.White else Couleurs.gris, fontSize = 20.sp, textAlign = TextAlign.Center)
    }
}

// ---------------- 4. code à 4 chiffres d'un profil ----------------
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
                .onSuccess { r -> s.jetonProfil = r.jeton; s.profil = r.profil ?: p; viderCachesProfil(); pile.remplacerTout(Ecran.Principal()) }
                .onFailure { erreur = it.message ?: "Code incorrect"; code = ""; runCatching { fr.requestFocus() } }
        }
    }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        CarteProfil(p, Modifier, 80) {}
        Spacer(Modifier.height(14.dp))
        Titre("Entre le code du profil", 26)
        Spacer(Modifier.height(14.dp))
        // 4 ronds (chiffres tapés), puis notre propre pavé : la sélection part toujours du « 1 »
        // (le clavier d'Android se souvenait de la dernière touche). Les touches chiffres de la télécommande marchent aussi.
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            repeat(4) { i -> Box(Modifier.size(22.dp).clip(RoundedCornerShape(50)).background(if (i < code.length) Color.White else Color(0x33FFFFFF))) }
        }
        Spacer(Modifier.height(16.dp))
        val taper: (String) -> Unit = { c ->
            erreur = ""
            if (c == "⌫") code = code.dropLast(1)
            else if (code.length < 4) { code += c; if (code.length == 4) valider() }
        }
        Column(Modifier.onPreviewKeyEvent { e ->
            val n = e.nativeKeyEvent.keyCode - android.view.KeyEvent.KEYCODE_0
            if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && n in 0..9) { taper(n.toString()); true }
            else if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && e.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_DEL) { taper("⌫"); true } else false
        }, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (ligne in listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("", "0", "⌫"))) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (c in ligne) {
                        if (c.isEmpty()) Spacer(Modifier.size(60.dp)) else {
                            val src = remember { MutableInteractionSource() }
                            val sel by src.collectIsFocusedAsState()
                            Box(Modifier.size(60.dp).then(if (c == "1") Modifier.focusRequester(fr) else Modifier).clip(RoundedCornerShape(10.dp))
                                .background(if (sel) Color.White else Color(0x22FFFFFF))
                                .clickable(interactionSource = src, indication = null) { taper(c) }, contentAlignment = Alignment.Center) {
                                Text(c, color = if (sel) Color.Black else Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
        if (erreur.isNotEmpty()) Text(erreur, color = Couleurs.rouge, modifier = Modifier.padding(top = 16.dp))
    }
    LaunchedEffect(Unit) { delay(150); runCatching { fr.requestFocus() } }
}
