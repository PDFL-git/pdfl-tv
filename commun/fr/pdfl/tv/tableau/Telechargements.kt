package fr.pdfl.tv.tableau

// Onglet « Téléchargements » (TV et PC) : liste en direct (relue toutes les 3 s), comme l'avancement de la fiche.
// Compose « foundation » seul ; les images passent par l'appli.

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.pdfl.tv.data.LigneTelechargement
import fr.pdfl.tv.data.tailleLisible
import fr.pdfl.tv.data.texteTelechargement
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val ROSE_T = Color(0xFFFF1493)
private val VERT_T = Color(0xFF4ADE80)

@Composable
private fun Tx(texte: String, taille: Int, couleur: Color = Color.White, gras: Boolean = false, modifier: Modifier = Modifier) =
    BasicText(texte, modifier, style = TextStyle(color = couleur, fontSize = taille.sp, fontWeight = if (gras) FontWeight.Bold else FontWeight.Normal),
        maxLines = 1, overflow = TextOverflow.Ellipsis)

/**
 * [ouvrir] : ouvre la fiche du titre ; [annuler] : null si le profil ne peut pas annuler (pas administrateur).
 * [tele] : la 1re ligne prend la sélection (télécommande).
 */
@Composable
fun ListeTelechargements(
    charger: suspend () -> List<LigneTelechargement>,
    image: @Composable (String?, Modifier) -> Unit,
    ouvrir: (String) -> Unit,
    annuler: (suspend (String) -> Unit)?,
    tele: Boolean,
    modifier: Modifier = Modifier,
    entete: @Composable () -> Unit = {},
    /** demandes de la famille : (id, true = accepter / false = refuser ou retirer sa demande) */
    decider: (suspend (String, Boolean) -> Unit)? = null,
    admin: Boolean = false,
    /** administrateur : compte C411 (DL gratuits restants) et « Accepter avec un DL gratuit » */
    compte: (suspend () -> fr.pdfl.tv.data.CompteC411)? = null,
    accepterGratuit: (suspend (String) -> Unit)? = null,
) {
    var cpt by remember { mutableStateOf<fr.pdfl.tv.data.CompteC411?>(null) }
    var l by remember { mutableStateOf<List<LigneTelechargement>?>(null) }
    var erreur by remember { mutableStateOf("") }
    var tour by remember { mutableIntStateOf(0) }
    val portee = rememberCoroutineScope()
    // DL gratuits restants : relus toutes les minutes et après chaque décision
    if (compte != null) LaunchedEffect(tour) {
        while (true) { runCatching { compte() }.onSuccess { cpt = it }; delay(60_000) }
    }
    LaunchedEffect(tour) {
        while (true) {
            runCatching { charger() }.onSuccess { l = it; erreur = "" }.onFailure { erreur = it.message ?: "erreur" }
            delay(3000)
        }
    }
    val premier = remember { FocusRequester() }
    var refocus by remember { mutableIntStateOf(0) }    // après Accepter / Refuser : la ligne disparaît, la sélection revient en tête
    Column(modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 28.dp)) {
        entete()
        cpt?.texte?.takeIf { it.isNotEmpty() }?.let { Tx(it, 16, Color(0xFFFBBF24), gras = true, modifier = Modifier.padding(top = 6.dp)) }
        val x = l
        when {
            erreur.isNotEmpty() && x == null -> Tx("Impossible de lire les téléchargements : $erreur", 15, ROSE_T, modifier = Modifier.padding(top = 16.dp))
            x == null -> Tx("Chargement…", 16, Color(0xFFA1A1AA), modifier = Modifier.padding(top = 16.dp))
            erreur.isNotEmpty() && x != null && x.any { it.etat == "demande" } -> Tx(erreur, 15, ROSE_T, modifier = Modifier.padding(top = 16.dp))
            x.isEmpty() -> Tx("Aucun téléchargement. Pour en lancer un : Accueil (Nouvelles sorties…) → un film → Télécharger.", 16, Color(0xFFA1A1AA), modifier = Modifier.padding(top = 16.dp))
            else -> LazyColumn(Modifier.fillMaxSize().padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // trois parties : demandes en attente, en cours (et erreurs), téléchargés
                val parties = listOf(
                    "En attente de validation" to x.filter { it.etat == "demande" },
                    "En cours" to x.filter { it.etat == "en cours" || it.etat == "import" || it.etat == "erreur" },
                    "Téléchargés" to x.filter { it.etat == "pret" },
                ).filter { it.second.isNotEmpty() }
                val tete = parties.firstOrNull()?.second?.firstOrNull()?.id
                for ((nom, lignes) in parties) {
                    item(key = "titre-$nom") { Tx("$nom (${lignes.size})", 18, Color(0xFFC084FC), gras = true, modifier = Modifier.padding(top = 8.dp)) }
                    items(lignes, key = { it.id }) { d ->
                    Ligne(d, image, Modifier.then(if (tete == d.id) Modifier.focusRequester(premier) else Modifier), ouvrir,
                        // après une action : liste relue tout de suite, PUIS sélection remise sur la 1re ligne (la ligne choisie a pu disparaître)
                        annuler?.let { a -> { portee.launch { runCatching { a(d.id) }; runCatching { charger() }.onSuccess { l = it }; refocus++; tour++ } } },
                        decider?.let { dc -> { oui: Boolean -> portee.launch { runCatching { dc(d.id, oui) }.onFailure { erreur = it.message ?: "erreur" }; runCatching { charger() }.onSuccess { l = it }; refocus++; tour++ } } }, admin,
                        accepterGratuit?.takeIf { cpt?.proposer == true }?.let { ag -> { portee.launch { runCatching { ag(d.id) }.onFailure { erreur = it.message ?: "erreur" }; runCatching { charger() }.onSuccess { l = it }; refocus++; tour++ } } },
                        cpt?.dl)
                    }
                }
            }
        }
    }
    if (tele) LaunchedEffect(l?.isNotEmpty()) { if (l?.isNotEmpty() == true) { delay(150); runCatching { premier.requestFocus() } } }
    // (une seule fois par action : avant, chaque relecture de la liste, toutes les 3 s, ramenait la sélection en tête)
    if (tele) LaunchedEffect(refocus) {
        if (refocus == 0) return@LaunchedEffect
        repeat(12) { delay(120); if (l?.isNotEmpty() == true && runCatching { premier.requestFocus() }.isSuccess) return@LaunchedEffect }
    }
}

@Composable
private fun Ligne(d: LigneTelechargement, image: @Composable (String?, Modifier) -> Unit, modifier: Modifier, ouvrir: (String) -> Unit, annuler: (() -> Unit)?,
                  decider: ((Boolean) -> Unit)? = null, admin: Boolean = false, gratuit: (() -> Unit)? = null, restants: Int? = null) {
    val src = remember { MutableInteractionSource() }
    val focus by src.collectIsFocusedAsState()
    val survol by src.collectIsHoveredAsState()
    val t = d.enTelechargement
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(Color(0xFF1C1C1F))
                .border(2.dp, if (focus || survol) Color.White else Color.Transparent, RoundedCornerShape(8.dp))
                .clickable(interactionSource = src, indication = null) { ouvrir(d.fiche ?: d.id) }.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(200.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(5.dp)).background(Color.Black)) { image(d.fond, Modifier.fillMaxSize()) }
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Tx(d.titre, 20, gras = true)
                Spacer(Modifier.height(4.dp))
                Tx(texteTelechargement(t), 15, when (d.etat) { "erreur" -> ROSE_T; "pret" -> VERT_T; "demande" -> Color(0xFFC084FC); else -> Color(0xFFE4E4E7) })
                if (t.actif) Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x33FFFFFF))) {
                    Box(Modifier.fillMaxWidth(d.progression.coerceIn(0f, 1f)).fillMaxHeight().background(ROSE_T))
                }
                Spacer(Modifier.height(6.dp))
                Tx(if (d.etat == "demande") d.release else d.release + (if (d.taille > 0) " · ${tailleLisible(d.taille)}" else "") + (d.par?.nom?.let { " · lancé par $it" } ?: ""), 12, Color(0xFF71717A))
            }
        }
        if (annuler != null && t.actif) { Spacer(Modifier.width(10.dp)); PetitBouton("Annuler") { annuler() } }
        if (d.etat == "demande" && decider != null) {
            Spacer(Modifier.width(10.dp))
            if (admin) {
                PetitBouton("Accepter", fort = true) { decider(true) }
                Spacer(Modifier.width(8.dp))
                if (gratuit != null) {
                    PetitBouton("Accepter avec un DL gratuit" + (restants?.let { " ($it)" } ?: "")) { gratuit() }
                    Spacer(Modifier.width(8.dp))
                }
                PetitBouton("Refuser") { decider(false) }
            } else PetitBouton("Retirer ma demande") { decider(false) }
        }
    }
}

@Composable
private fun PetitBouton(texte: String, fort: Boolean = false, onClick: () -> Unit) {
    val s2 = remember { MutableInteractionSource() }
    val f2 by s2.collectIsFocusedAsState()
    val h2 by s2.collectIsHoveredAsState()
    Box(Modifier.clip(RoundedCornerShape(8.dp)).background(if (f2 || h2) Color.White else if (fort) Color(0xFF9333EA) else Color(0x33FFFFFF))
        .clickable(interactionSource = s2, indication = null) { onClick() }.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Tx(texte, 15, if (f2 || h2) Color.Black else Color.White, gras = true)
    }
}
