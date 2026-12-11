@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package fr.pdfl.mobile.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import fr.pdfl.mobile.App
import fr.pdfl.tv.data.CompteC411
import fr.pdfl.tv.data.LigneTelechargement
import fr.pdfl.tv.data.Profil
import fr.pdfl.tv.data.tailleLisible
import fr.pdfl.tv.data.texteTelechargement
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---------------- onglet Téléchargements (en direct, relu toutes les 3 s) ----------------
@Composable
fun EcranTelechargements(pile: Pile) {
    val admin = App.serveur.profil?.admin == true
    var l by remember { mutableStateOf<List<LigneTelechargement>?>(null) }
    var erreur by remember { mutableStateOf("") }
    var compte by remember { mutableStateOf<CompteC411?>(null) }
    var tour by remember { mutableIntStateOf(0) }
    val portee = rememberCoroutineScope()
    LaunchedEffect(tour) { while (true) { runCatching { App.bib.telechargements() }.onSuccess { l = it; erreur = "" }.onFailure { erreur = it.message ?: "erreur" }; delay(3000) } }
    if (admin) LaunchedEffect(tour) { while (true) { runCatching { App.bib.compteC411() }.onSuccess { compte = it }; delay(60_000) } }
    fun agir(a: suspend () -> Unit) = portee.launch { runCatching { a() }.onFailure { erreur = it.message ?: "erreur" }; tour++ }

    val x = l
    if (x == null) { Chargement(erreur) { tour++ }; return }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        compte?.texte?.takeIf { it.isNotEmpty() }?.let { t -> item { Text(t, color = Couleurs.jaune, fontWeight = FontWeight.Bold, fontSize = 15.sp) } }
        if (erreur.isNotEmpty()) item { Text(erreur, color = Couleurs.rose, fontSize = 14.sp) }
        if (x.isEmpty()) item { Text("Aucun téléchargement. Pour en lancer un : Accueil (Nouvelles sorties…) → un film → Télécharger.", color = Couleurs.gris) }
        val parties = listOf(
            "En attente de validation" to x.filter { it.etat == "demande" },
            "En cours" to x.filter { it.etat == "en cours" || it.etat == "import" || it.etat == "erreur" },
            "Téléchargés" to x.filter { it.etat == "pret" },
        ).filter { it.second.isNotEmpty() }
        parties.forEach { (nom, lignes) ->
            item(key = "t-$nom") { Text("$nom (${lignes.size})", color = Couleurs.violet, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(top = 6.dp)) }
            items(lignes, key = { "$nom-${it.id}" }) { d ->
                LigneTelech(d, { pile.aller(Ecran.Fiche(d.fiche ?: d.id)) }) {
                    val t = d.enTelechargement
                    if (admin && t.actif) OutlinedButton({ agir { App.bib.annulerTelechargement(d.id) } }) { Text("Annuler") }
                    if (d.etat == "demande") {
                        if (admin) {
                            Button({ agir { App.bib.deciderDemande(d.id, true) } }, colors = ButtonDefaults.buttonColors(containerColor = Couleurs.violetFonce)) { Text("Accepter") }
                            val c = compte
                            if (c != null && c.proposer) FilledTonalButton({ agir { App.bib.deciderDemande(d.id, true, gratuit = true) } }) {
                                Text("Avec un DL gratuit" + (c.dl?.let { " ($it)" } ?: ""))
                            }
                            OutlinedButton({ agir { App.bib.deciderDemande(d.id, false) } }) { Text("Refuser") }
                        } else OutlinedButton({ agir { App.bib.demander(d.id, false) } }) { Text("Retirer ma demande") }
                    }
                }
            }
        }
    }
}

@Composable
private fun LigneTelech(d: LigneTelechargement, ouvrir: () -> Unit, boutons: @Composable FlowRowScope.() -> Unit) {
    val t = d.enTelechargement
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Couleurs.carte).clickable { ouvrir() }.padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(112.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(6.dp)).background(Color.Black)) {
                if (d.fond != null) AsyncImage(d.fond, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(d.titre, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(texteTelechargement(t), fontSize = 12.sp, maxLines = 2, color = when (d.etat) { "erreur" -> Couleurs.rose; "pret" -> Couleurs.vert; "demande" -> Couleurs.violet; else -> Color(0xFFE4E4E7) })
                if (t.actif) LinearProgressIndicator({ d.progression.coerceIn(0f, 1f) }, Modifier.padding(top = 6.dp).fillMaxWidth(), color = Couleurs.rose, trackColor = Color(0x33FFFFFF))
            }
        }
        Text(if (d.etat == "demande") d.release else d.release + (if (d.taille > 0) " · ${tailleLisible(d.taille)}" else "") + (d.par?.nom?.let { " · lancé par $it" } ?: ""),
            color = Couleurs.grisFonce, fontSize = 11.sp, maxLines = 2, modifier = Modifier.padding(top = 6.dp))
        FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), content = boutons)
    }
}

// ---------------- tableau de bord (administrateur) : le même que la TV et le PC ----------------
@Composable
fun EcranTableau(pile: Pile) {
    Scaffold(containerColor = Couleurs.fond, topBar = { BarreRetour(pile, "Tableau de bord") }) { m ->
        Box(Modifier.padding(m)) {
            fr.pdfl.tv.tableau.TableauDeBord(
                charger = { App.bib.tableau() },
                image = { url, mod -> if (url != null) AsyncImage(url, null, contentScale = ContentScale.Crop, modifier = mod) },
                avatar = { p, mod, taille -> ImageProfil(p, mod, taille) },
                tele = false, marge = 14.dp, carte = 300.dp, stopper = { App.bib.stopperLecture(it) },
            )
        }
    }
}

// ---------------- photo de profil : image générique ou photo du téléphone ----------------
@Composable
fun EcranAvatar(pile: Pile, profil: Profil) {
    var p by remember { mutableStateOf(profil) }
    var message by remember { mutableStateOf("") }
    val portee = rememberCoroutineScope()
    val ctx = LocalContext.current
    fun changer(generique: String?, image: String?) = portee.launch {
        message = "Enregistrement…"
        runCatching { App.bib.changerAvatar(p.id, generique, image) }
            .onSuccess { n -> p = n; if (n.id == App.serveur.profil?.id) App.serveur.profil = n; message = "Photo enregistrée." }
            .onFailure { message = it.message ?: "erreur" }
    }
    val choisir = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) portee.launch {
            val b64 = withContext(Dispatchers.IO) {
                runCatching {
                    val brut = ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it) }
                    // carré au centre, 512 px : léger à envoyer
                    val c = minOf(brut.width, brut.height)
                    val carre = Bitmap.createBitmap(brut, (brut.width - c) / 2, (brut.height - c) / 2, c, c)
                    val petit = Bitmap.createScaledBitmap(carre, 512, 512, true)
                    val o = java.io.ByteArrayOutputStream(); petit.compress(Bitmap.CompressFormat.JPEG, 88, o)
                    android.util.Base64.encodeToString(o.toByteArray(), android.util.Base64.NO_WRAP)
                }.getOrNull()
            }
            if (b64 == null) message = "Image illisible" else changer(null, b64)
        }
    }
    Scaffold(containerColor = Couleurs.fond, topBar = { BarreRetour(pile, "Photo de profil") }) { m ->
        Column(Modifier.padding(m).fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            ImageProfil(p, Modifier.size(110.dp).clip(RoundedCornerShape(10.dp)), 110.dp)
            Text(p.nom, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(top = 8.dp))
            if (message.isNotEmpty()) Text(message, color = Couleurs.gris, fontSize = 14.sp)
            Row(Modifier.padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button({ choisir.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Choisir une photo") }
                OutlinedButton({ changer(null, null) }) { Text("Initiale") }
            }
            LazyVerticalGrid(GridCells.Adaptive(72.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(Avatars.liste.indices.toList()) { n ->
                    ImageProfil(p.copy(avatar = "g:$n"), Modifier.aspectRatio(1f).clip(RoundedCornerShape(10.dp))
                        .border(3.dp, if (p.avatar == "g:$n") Color.White else Color.Transparent, RoundedCornerShape(10.dp))
                        .clickable { changer("g:$n", null) }, 72.dp)
                }
            }
        }
    }
}
