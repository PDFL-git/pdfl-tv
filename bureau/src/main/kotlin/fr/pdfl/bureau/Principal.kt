package fr.pdfl.bureau

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import fr.pdfl.tv.data.ErreurServeur
import fr.pdfl.tv.data.Rangee as RangeeDonnees
import fr.pdfl.tv.data.ChaineDirect
import fr.pdfl.tv.data.Direct
import fr.pdfl.tv.data.Vignette
import kotlinx.coroutines.delay

/** Accueil gardé en mémoire (retour instantané depuis une fiche). */
open class CacheRangees {
    var rangees: List<RangeeDonnees> = emptyList()
    var vedette: Vignette? = null
    var date = 0L
    var lecture = -1
    fun vider() { rangees = emptyList(); vedette = null; date = 0L }
}
object CacheAccueil : CacheRangees()
/** Découvrir : tout le catalogue TMDb (même ce qui n'est pas sur le NAS). */
object CacheDecouvrir : CacheRangees()
/** Concerts : sur le NAS, bientôt, disponibles sur C411. */
object CacheConcerts : CacheRangees()
/** Sports : sur le NAS, puis une rangée par ligue (derniers uploads de C411). */
object CacheSports : CacheRangees()
/** Pages des ligues (une jaquette de l'onglet Sports) : une mémoire par ligue. */
private val cachesLigues = mutableMapOf<String, CacheRangees>()

/** Changement de profil : tout ce qui est gardé en mémoire est oublié (sinon « Continuer à regarder »… du profil d'avant restait affiché). */
fun viderCachesProfil() {
    CacheAccueil.vider(); CacheDecouvrir.vider(); CacheConcerts.vider(); CacheSports.vider(); cachesLigues.clear(); Memoire.vider()
}

/** Page d'une ligue : ses vidéos sur le NAS, puis toutes celles de C411. */
@Composable
fun EcranLigue(pile: Pile, id: String) {
    val cache = remember(id) { cachesLigues.getOrPut(id) { CacheRangees() } }
    val defile = rememberLazyListState()      // gardé en revenant d'une fiche (état de l'écran dans la pile)
    Box(Modifier.fillMaxSize().background(Couleurs.fond)) {
        Accueil(pile, defile, cache) { App.bib.ligue(id) }
        Retour(pile)
        ClocheEtProfil(pile, Modifier.align(Alignment.TopEnd).padding(top = 18.dp, end = 30.dp))
    }
}

/** Ouvre la bonne fiche (un épisode ouvre sa série) ; lire = lancer tout de suite. */
fun ouvrir(pile: Pile, v: Vignette) = if (v.type == "info") Unit else pile.aller(Ecran.Fiche(if (v.estEpisode && v.serie != null) v.serie!! else v.id))
fun lireVignette(v: Vignette) = Lecteur.lancer(listOf(v.id), debut = -1L)

/** Où on en était (onglet, recherche, défilement) : on y revient en sortant d'une fiche. Vidé au changement de profil. */
object Memoire {
    val onglet = mutableStateOf(Onglet.ACCUEIL)
    val recherche = mutableStateOf("")
    var defile = androidx.compose.foundation.lazy.LazyListState()
    var defileDecouvrir = androidx.compose.foundation.lazy.LazyListState()
    var defileConcerts = androidx.compose.foundation.lazy.LazyListState()
    var defileSports = androidx.compose.foundation.lazy.LazyListState()
    val grilles = mutableMapOf<Any, androidx.compose.foundation.lazy.grid.LazyGridState>()
    val listes = mutableMapOf<Any, List<Vignette>>()
    fun vider() { onglet.value = Onglet.ACCUEIL; recherche.value = ""; defile = androidx.compose.foundation.lazy.LazyListState(); grilles.clear(); listes.clear(); defileDecouvrir = androidx.compose.foundation.lazy.LazyListState(); CacheDecouvrir.vider(); defileConcerts = androidx.compose.foundation.lazy.LazyListState(); CacheConcerts.vider(); defileSports = androidx.compose.foundation.lazy.LazyListState(); CacheSports.vider() }
}

@Composable
fun EcranPrincipal(pile: Pile, ongletDepart: Onglet) {
    var onglet by Memoire.onglet
    var recherche by Memoire.recherche
    val defile = Memoire.defile
    val opaque by remember { derivedStateOf { defile.firstVisibleItemIndex > 0 || defile.firstVisibleItemScrollOffset > 40 } }
    LaunchedEffect(Unit) {
        runCatching { App.bib.moi() }.onSuccess { App.serveur.profil = it }
            .onFailure { if (it is ErreurServeur && it.code == 401) { CacheAccueil.vider(); Memoire.vider(); pile.remplacerTout(Ecran.Profils) } }
    }
    Box(Modifier.fillMaxSize()) {
        when {
            recherche.trim().length >= 2 -> Recherche(pile, recherche.trim())
            onglet == Onglet.ACCUEIL -> androidx.compose.runtime.key(fr.pdfl.tv.data.Graine.tour.intValue) { Accueil(pile, defile) }
            onglet == Onglet.DIRECT -> EcranDirect { c -> Lecteur.lancerDirect(c.url, c.nom, c.groupe) }
            onglet == Onglet.DECOUVRIR -> Accueil(pile, Memoire.defileDecouvrir, CacheDecouvrir) { App.bib.decouvrir() }
            onglet == Onglet.CONCERTS -> Accueil(pile, Memoire.defileConcerts, CacheConcerts) { App.bib.concerts() }
            onglet == Onglet.SPORTS -> Accueil(pile, Memoire.defileSports, CacheSports) { App.bib.sports() }
            onglet == Onglet.TELECHARGEMENTS -> fr.pdfl.tv.tableau.ListeTelechargements(
                charger = { App.bib.telechargements() },
                image = { url, m -> AsyncImage(url, null, contentScale = ContentScale.Crop, modifier = m) },
                ouvrir = { pile.aller(Ecran.Fiche(it)) },
                annuler = if (App.serveur.profil?.admin == true) { id -> App.bib.annulerTelechargement(id) } else null,
                tele = false,
                decider = { id, oui -> if (App.serveur.profil?.admin == true) App.bib.deciderDemande(id, oui) else App.bib.demander(id, false) },
                admin = App.serveur.profil?.admin == true,
                compte = if (App.serveur.profil?.admin == true) ({ App.bib.compteC411() }) else null,
                accepterGratuit = { id -> App.bib.deciderDemande(id, true, gratuit = true) },
                modifier = Modifier.padding(top = 70.dp),
                entete = { Text("Téléchargements", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Color.White) },
            )
            onglet == Onglet.FILMS -> Grille("Films", onglet) { App.bib.films() }.let { GrilleVue(pile, it) }
            onglet == Onglet.SERIES -> Grille("Séries", onglet) { App.bib.series() }.let { GrilleVue(pile, it) }
            else -> Grille("À venir", onglet) { App.bib.aVenir() }.let { GrilleVue(pile, it) }
        }
        BarreHaut(onglet, opaque || onglet != Onglet.ACCUEIL || recherche.isNotBlank(), recherche, { recherche = it }, { onglet = it; recherche = "" },
            { CacheAccueil.vider(); Memoire.vider(); App.serveur.jetonProfil = ""; pile.remplacerTout(Ecran.Profils) }, { pile.aller(Ecran.Famille) }, { pile.aller(Ecran.Avatar(it)) }, { pile.aller(Ecran.Tableau) })
    }
}

// ---------------- barre du haut (comme netflix.com) ----------------
@Composable
private fun BarreHaut(actuel: Onglet, opaque: Boolean, recherche: String, chercher: (String) -> Unit, choisir: (Onglet) -> Unit, changerProfil: () -> Unit, famille: () -> Unit, photo: (fr.pdfl.tv.data.Profil) -> Unit, tableau: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(68.dp)
            .background(if (opaque) Brush.verticalGradient(listOf(Couleurs.fond, Couleurs.fond)) else Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent)))
            .padding(horizontal = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LogoPdfl(30.dp, Modifier.main().clickable { choisir(Onglet.ACCUEIL) })
        Spacer(Modifier.width(36.dp))
        // recherche à gauche d'« Accueil » ; à droite : la cloche des notifications et le profil
        ChampRecherche(recherche, chercher)
        Spacer(Modifier.width(26.dp))
        listOf(Onglet.ACCUEIL, Onglet.DIRECT, Onglet.FILMS, Onglet.SERIES, Onglet.MA_LISTE, Onglet.CONCERTS, Onglet.SPORTS, Onglet.TELECHARGEMENTS).forEach { o ->
            LienHaut(o.nom, o == actuel && recherche.isBlank()) { choisir(o) }
            Spacer(Modifier.width(22.dp))
        }
        Spacer(Modifier.weight(1f))
        // accueil : d'autres films dans les rangées (sinon les mêmes tant que l'appli reste ouverte)
        if (actuel == Onglet.ACCUEIL && recherche.isBlank()) {
            Icon(Icons.Filled.Refresh, "Rafraîchir l'accueil", tint = Color.White, modifier = Modifier.size(26.dp).main().clickable {
                fr.pdfl.tv.data.Graine.nouvelle(); CacheAccueil.vider()
            })
            Spacer(Modifier.width(18.dp))
        }
        Cloche(App.pile)
        Spacer(Modifier.width(18.dp))
        BoutonTableau(App.pile)
        if (App.serveur.profil?.admin == true) Spacer(Modifier.width(18.dp)) else Spacer(Modifier.width(4.dp))
        MenuProfil(changerProfil, famille, photo, tableau)
    }
}

@Composable
private fun LienHaut(t: String, actif: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val survol by source.collectIsHoveredAsState()
    Text(t, color = if (actif) Color.White else if (survol) Color(0xFFCCCCCC) else Color(0xFFE5E5E5), fontSize = 16.sp,
        fontWeight = if (actif) FontWeight.Bold else FontWeight.Normal,
        modifier = Modifier.hoverable(source).main().clickable(interactionSource = source, indication = null) { onClick() })
}

@Composable
private fun ChampRecherche(texte: String, change: (String) -> Unit) {
    var ouvert by remember { mutableStateOf(texte.isNotEmpty()) }
    val fr = remember { FocusRequester() }
    if (!ouvert) {
        Icon(Icons.Filled.Search, "Recherche", tint = Color.White, modifier = Modifier.size(28.dp).main().clickable { ouvert = true })
        return
    }
    Row(Modifier.width(300.dp).height(38.dp).background(Color(0xE6000000)).border(1.dp, Color.White).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Search, null, tint = Color.White, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
        BasicTextField(
            texte, change, singleLine = true, textStyle = TextStyle(color = Color.White, fontSize = 15.sp), cursorBrush = SolidColor(Color.White),
            modifier = Modifier.weight(1f).focusRequester(fr).onFocusChanged { Saisie.active = it.isFocused },
            decorationBox = { inner -> Box { if (texte.isEmpty()) Text("Titres, sagas, séries", color = Couleurs.grisFonce, fontSize = 15.sp); inner() } },
        )
        Icon(Icons.Filled.Close, "Fermer", tint = Color.White, modifier = Modifier.size(20.dp).main().clickable { change(""); ouvert = false })
    }
    LaunchedEffect(Unit) { delay(50); runCatching { fr.requestFocus() } }
}

/** Cloche + photo du profil (menu), en haut à droite des fiches et des sagas, comme dans la barre du haut. */
@Composable
fun ClocheEtProfil(pile: Pile, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Cloche(pile)
        Spacer(Modifier.width(18.dp))
        BoutonTableau(pile)
        if (App.serveur.profil?.admin == true) Spacer(Modifier.width(18.dp)) else Spacer(Modifier.width(4.dp))
        MenuProfil({ CacheAccueil.vider(); Memoire.vider(); App.serveur.jetonProfil = ""; pile.remplacerTout(Ecran.Profils) },
            { pile.aller(Ecran.Famille) }, { pile.aller(Ecran.Avatar(it)) }, { pile.aller(Ecran.Tableau) })
    }
}

@Composable
private fun MenuProfil(changerProfil: () -> Unit, famille: () -> Unit, photo: (fr.pdfl.tv.data.Profil) -> Unit, tableau: () -> Unit) {
    var ouvert by remember { mutableStateOf(false) }
    val p = App.serveur.profil
    Box {
        ImageProfil(p, Modifier.size(34.dp).clip(RoundedCornerShape(4.dp)).main().clickable { ouvert = true }, 34.dp)
        DropdownMenu(ouvert, { ouvert = false }, modifier = Modifier.background(Color(0xEE141414)).width(340.dp)) {
            Text(p?.nom ?: "", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            DropdownMenuItem(text = { Text("Changer de profil", color = Color.White) }, onClick = { ouvert = false; changerProfil() })
            if (p != null) DropdownMenuItem(text = { Text("Photo de profil", color = Color.White) }, onClick = { ouvert = false; photo(p) })
            if (p?.admin == true) DropdownMenuItem(text = { Text("Gérer la famille (profils, appareils)", color = Color.White) }, onClick = { ouvert = false; famille() })
            if (p?.admin == true) DropdownMenuItem(text = { Text("Tableau de bord (lectures, débit, processeur)", color = Color.White) }, onClick = { ouvert = false; tableau() })
            HorizontalDivider(color = Color(0x33FFFFFF))
            // un seul réglage : le son tel quel n'a de sens qu'avec un ampli (sinon plus de son du tout)
            Reglage("Son tel quel vers l'ampli (TrueHD, DTS-HD, Atmos)", Reglages.passthrough.value) { Reglages.changerPassthrough(it) }
            Text("Seulement si ce PC est branché à un ampli en HDMI. Infos techniques pendant un film : touche I.", color = Couleurs.grisFonce, fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            HorizontalDivider(color = Color(0x33FFFFFF))
            Text("PDFL pour PC · version ${if (App.version > 0) "0.${App.version}" else "dev"}", color = Couleurs.grisFonce, fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }
    }
}

@Composable
private fun Reglage(t: String, v: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().main().clickable { change(!v) }.padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(t, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Switch(v, change, colors = SwitchDefaults.colors(checkedTrackColor = Couleurs.rouge))
    }
}

// ---------------- accueil : grande image en haut, rangées en dessous ----------------
@Composable
private fun Accueil(pile: Pile, defile: androidx.compose.foundation.lazy.LazyListState, cache: CacheRangees = CacheAccueil,
                    charger: suspend () -> fr.pdfl.tv.data.Accueil = { App.bib.accueil() }) {
    var rangees by remember(cache) { mutableStateOf(cache.rangees) }
    var vedette by remember(cache) { mutableStateOf(cache.vedette) }
    var erreur by remember(cache) { mutableStateOf("") }
    val lecture = App.retourLecture.value
    LaunchedEffect(cache, lecture) {
        // toujours relu en arrière-plan (la liste en mémoire s'affiche tout de suite) : un téléchargement lancé
        // ou fini depuis apparaît sans attendre
        runCatching { charger() }
            .onSuccess { a ->
                rangees = fr.pdfl.tv.data.stabiliser(rangees, a.rangees.filter { it.elements.isNotEmpty() || it.classement != null })
                if (vedette == null || cache.vedette == null) vedette = a.vedette.firstOrNull() ?: rangees.firstOrNull()?.elements?.firstOrNull()
                cache.rangees = rangees; cache.vedette = vedette; cache.date = System.currentTimeMillis(); cache.lecture = lecture
            }
            .onFailure { if (rangees.isEmpty()) erreur = it.message ?: "erreur" }
    }
    // téléchargement en cours : l'avancement des vignettes est relu toutes les 10 s
    val telechEnCours = rangees.any { r -> r.elements.any { it.telechargement != null } }
    LaunchedEffect(telechEnCours) {
        while (telechEnCours) {
            delay(10_000)
            runCatching { charger() }.onSuccess { a -> rangees = fr.pdfl.tv.data.stabiliser(rangees, a.rangees.filter { it.elements.isNotEmpty() || it.classement != null }); cache.rangees = rangees; cache.date = System.currentTimeMillis() }
        }
    }
    if (rangees.isEmpty()) {
        Text(if (erreur.isEmpty()) "Chargement…" else "Serveur injoignable : $erreur", color = Couleurs.gris, modifier = Modifier.fillMaxSize().padding(120.dp))
        return
    }
    val grille = rangees.firstOrNull { it.suite != null }
    var ajout by remember(cache, grille?.titre) { mutableStateOf(emptyList<Vignette>()) }
    var fini by remember(cache, grille?.titre) { mutableStateOf(false) }
    val tousGrille = remember(grille, ajout) { grille?.let { (it.elements + ajout).distinctBy { v -> v.id } } ?: emptyList() }
    // au bas de la page (3 lignes avant la fin) : on demande la suite de la grille
    if (grille != null) LaunchedEffect(cache, grille.titre) {
        androidx.compose.runtime.snapshotFlow { (defile.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) to defile.layoutInfo.totalItemsCount }
            .collect { (dernier, total) ->
                if (!fini && total > 0 && dernier >= total - 3) {
                    val n = (grille.elements + ajout).distinctBy { it.id }
                    val l = runCatching { App.bib.suiteDecouvrir(grille.suite!!, n.size) }.getOrNull() ?: return@collect
                    val nouveaux = l.filter { v -> n.none { it.id == v.id } }
                    if (nouveaux.isEmpty()) fini = true else ajout = ajout + nouveaux
                }
            }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // grille : autant de colonnes que la largeur en permet (cartes de 260 px au moins), élargies pour remplir la ligne
        val ecart = 10
        val place = maxWidth.value.toInt() - 112
        val colonnes = ((place + ecart) / (260 + ecart)).coerceAtLeast(1)
        val largeurCarte = (place - ecart * (colonnes - 1)) / colonnes
        val lignes = remember(tousGrille, colonnes) { tousGrille.chunked(colonnes) }
        val hauteurVedette = maxHeight * 0.82f
        LazyColumn(state = defile, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 80.dp)) {
            // les rangées remontent sur le bas de la grande image (comme Netflix) : la grande image annonce une hauteur plus
            // petite que celle qu'elle dessine (avant : décalage des rangées → une rangée n'apparaissait qu'une fois entière)
            item {
                vedette?.let {
                    // (la hauteur est imposée DANS le layout : avec .height() avant, la taille annoncée plus petite était
                    // recentrée dans la hauteur fixée → l'image descendait d'un demi-recouvrement, bandeau noir en haut)
                    Vedette(pile, it, hauteurVedette * 0.16f + 40.dp, Modifier.layout { m, c ->
                        val h = hauteurVedette.roundToPx()
                        val pl = m.measure(c.copy(minHeight = h, maxHeight = h)); val dessous = (hauteurVedette * 0.16f).roundToPx()
                        layout(pl.width, pl.height - dessous) { pl.place(0, 0) }
                    })
                }
            }
            items(rangees.filter { it.suite == null }, key = { it.titre }) { r ->
                if (r.style == "saisons") RangeeSaisons(r.elements) { v -> if (!v.liste) { pile.retour(); pile.aller(Ecran.Fiche(v.id)) } }     // autre saison : remplace la page
                else if (r.style == "personnes") RangeePersonnes(r.titre, r.elements)      // pilotes… : comme la distribution d'un film
                else if (r.style == "classement") r.classement?.let { c ->       // classement de la saison (tableau)
                    fr.pdfl.tv.sport.TableauClassement(c, { url, m -> AsyncImage(url, null, contentScale = ContentScale.Fit, modifier = m) }, tele = false, marge = 56.dp)
                }
                else Rangee(r.titre, r.elements, lire = ::lireVignette) { ouvrir(pile, it) }
            }
            // rangée sans fin (« Dernières sorties ») : une grille qui se remplit vers le bas, comme une bibliothèque
            grille?.let { r ->
                item(key = "titre-" + r.titre) {
                    Text(r.titre, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(start = 56.dp, bottom = 12.dp))
                }
                itemsIndexed(lignes, key = { i, _ -> "ligne-" + r.titre + "-" + i }) { _, ligne ->
                    Row(Modifier.padding(start = 56.dp, end = 56.dp, bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(ecart.dp)) {
                        ligne.forEach { f -> Carte(f, largeurCarte, lire = ::lireVignette) { ouvrir(pile, it) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun Vedette(pile: Pile, v: Vignette, bas: androidx.compose.ui.unit.Dp, modifier: Modifier) {
    Box(modifier.fillMaxWidth()) {
        AsyncImage(v.fondGrand ?: v.fond, null, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize())
        BandeAnnonceFond(v.bandeAnnonce, v.bandeAnnonceLocale, coinSon = Modifier.align(Alignment.BottomEnd).padding(end = 56.dp, bottom = bas))
        // bande-annonce visible : voile plus léger (juste ce qu'il faut pour lire le texte à gauche)
        val ba = BandeAnnonce.affichee.value && BandeAnnonce.enCours.value == v.bandeAnnonce
        Box(Modifier.fillMaxSize().background(if (ba) Brush.horizontalGradient(0f to Color(0x99000000), 0.35f to Color(0x1A000000), 0.55f to Color.Transparent)
            else Brush.horizontalGradient(0f to Color(0xCC000000), 0.45f to Color(0x33000000), 0.7f to Color.Transparent)))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient((if (ba) 0.8f else 0.6f) to Color.Transparent, 1f to Couleurs.fond)))
        // calé en bas, au-dessus des rangées (petit écran : ne passe plus sous « Ajouts récents »)
        Column(Modifier.align(Alignment.BottomStart).padding(start = 56.dp, bottom = bas).fillMaxWidth(0.42f)) {
            if (v.logo != null) AsyncImage(v.logo, v.titre, contentScale = ContentScale.Fit, alignment = Alignment.BottomStart,
                modifier = Modifier.height(150.dp).fillMaxWidth(0.85f))
            else Text(v.titre, color = Color.White, fontSize = 52.sp, lineHeight = 58.sp, fontWeight = FontWeight.Black, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(16.dp))
            LigneMeta(v.note, v.annee?.toString(), v.age, when {
                v.estSaga -> (v.nombre ?: 0).let { if (it > 0) "$it films" else "" }
                v.estSerie -> (v.saisons ?: 0).let { if (it > 0) "$it saison${if (it > 1) "s" else ""}" else "" }
                else -> duree(v.duree)
            }, v.notes)
            Spacer(Modifier.height(10.dp))
            if (v.badges.isNotEmpty()) LigneBadges(v.badges)
            Spacer(Modifier.height(14.dp))
            Text(v.resume, color = Color.White, fontSize = 18.sp, maxLines = if (v.type == "ligue") 8 else 3, overflow = TextOverflow.Ellipsis, lineHeight = 26.sp)     // ligue : résumé de la saison en entier
            Spacer(Modifier.height(22.dp))
            // page d'une ligue / course / journée : en haut, la ligue ou la course elle-même (rien d'autre à ouvrir)
            if (v.type != "ligue") Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!v.absent) Bouton("Lecture", Icons.Filled.PlayArrow, principal = true) { if (v.type == "film") lireVignette(v) else ouvrir(pile, v) }
                Bouton("Plus d'infos", Icons.Filled.Info) { ouvrir(pile, v) }
            }
        }
    }
}

// ---------------- grilles : Films, Séries, Ma liste ----------------
private class Grille(val titre: String, val cle: Any, val charger: suspend () -> List<Vignette>)

@Composable
private fun GrilleVue(pile: Pile, g: Grille) {
    var l by remember(g.cle) { mutableStateOf(Memoire.listes[g.cle]) }
    val etat = remember(g.cle) { Memoire.grilles.getOrPut(g.cle) { androidx.compose.foundation.lazy.grid.LazyGridState() } }
    val lecture = App.retourLecture.value
    LaunchedEffect(g.cle, lecture) { runCatching { g.charger() }.onSuccess { l = it; Memoire.listes[g.cle] = it }.onFailure { if (l == null) l = emptyList() } }
    Column(Modifier.fillMaxSize().padding(top = 84.dp)) {
        Text(g.titre, fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(start = 56.dp, bottom = 6.dp))
        val liste = l
        when {
            liste == null -> Text("Chargement…", color = Couleurs.gris, modifier = Modifier.padding(56.dp))
            liste.isEmpty() -> Text(if (g.titre == "À venir") "Rien en attente : sur la fiche d'un film pas encore sorti (Accueil), clique sur « Télécharger dès que disponible »." else "Rien ici pour l'instant.",
                color = Couleurs.gris, modifier = Modifier.padding(56.dp))
            else -> LazyVerticalGrid(
                state = etat,
                columns = GridCells.Adaptive(290.dp),
                contentPadding = PaddingValues(horizontal = 56.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(34.dp),
            ) { items(liste, key = { it.id }) { e -> CarteLarge(e, pile) } }
        }
    }
}

/** Vignette qui prend toute la largeur de sa case de grille. */
@Composable
private fun CarteLarge(e: Vignette, pile: Pile) {
    BoxWithConstraints { Carte(e, maxWidth.value.toInt(), lire = ::lireVignette) { ouvrir(pile, it) } }
}

// ---------------- recherche ----------------
@Composable
private fun Recherche(pile: Pile, q: String) {
    var res by remember { mutableStateOf<List<Vignette>?>(null) }
    LaunchedEffect(q) { delay(300); res = runCatching { App.bib.rechercheTout(q) }.getOrDefault(emptyList()) }
    Column(Modifier.fillMaxSize().padding(top = 84.dp)) {
        val l = res
        Text(if (l == null) "Recherche…" else if (l.isEmpty()) "Aucun résultat pour « $q »" else "Résultats pour « $q »",
            color = Couleurs.gris, fontSize = 17.sp, modifier = Modifier.padding(start = 56.dp, bottom = 8.dp))
        if (!l.isNullOrEmpty()) LazyVerticalGrid(
            columns = GridCells.Adaptive(290.dp),
            contentPadding = PaddingValues(horizontal = 56.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(34.dp),
        ) { items(l, key = { it.id }) { e -> CarteLarge(e, pile) } }
    }
}

// ---------------- direct (Dispatcharr) ----------------
@Composable
private fun EcranDirect(lancer: (ChaineDirect) -> Unit) {
    var chaines by remember { mutableStateOf<List<ChaineDirect>?>(null) }
    var erreur by remember { mutableStateOf("") }
    var essai by remember { mutableStateOf(0) }
    var categorieActive by remember { mutableStateOf("Tout") }

    LaunchedEffect(essai) {
        erreur = ""
        chaines = null
        runCatching { Direct.chargerChaines(App.serveur) }
            .onSuccess { chaines = it }
            .onFailure { erreur = it.message ?: "Erreur Dispatcharr" }
    }

    val categories = remember(chaines) {
        val base = chaines.orEmpty()
        val ordonnees = listOf("Tout", "France", "Sports", "Infos", "Divertissement", "Cinéma & Séries", "Musique", "Jeunesse", "Autres")
        ordonnees.filter { cat -> cat == "Tout" || base.any { it.categorie == cat } }
    }

    val affiches = remember(chaines, categorieActive) {
        val base = chaines.orEmpty()
        if (categorieActive == "Tout") base else base.filter { it.categorie == categorieActive }
    }

    Column(Modifier.fillMaxSize().padding(top = 84.dp, start = 56.dp, end = 56.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Direct", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(Modifier.width(16.dp))
            if (chaines != null) {
                Text("${affiches.size} chaîne${if (affiches.size > 1) "s" else ""}", fontSize = 15.sp, color = Couleurs.gris)
            }
        }

        if (categories.isNotEmpty() && chaines != null) {
            androidx.compose.foundation.lazy.LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
            ) {
                items(categories, key = { it }) { cat ->
                    val actif = cat == categorieActive
                    val src = remember { MutableInteractionSource() }
                    val survol by src.collectIsHoveredAsState()
                    Box(
                        Modifier.clip(RoundedCornerShape(20.dp))
                            .background(if (actif) Couleurs.rouge else if (survol) Color(0xFF333338) else Color(0xFF1C1C20))
                            .hoverable(src)
                            .main()
                            .clickable { categorieActive = cat }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Text(
                            cat,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = if (actif) FontWeight.Bold else FontWeight.Medium,
                        )
                    }
                }
            }
        }

        val liste = chaines
        when {
            erreur.isNotEmpty() -> Column(Modifier.padding(top = 24.dp)) {
                Text("Impossible de charger Dispatcharr (${Direct.urlActive(App.serveur)}) : $erreur", color = Color.White, fontSize = 16.sp)
                Spacer(Modifier.height(16.dp))
                Text("Réessayer", color = Color.White, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Couleurs.rouge).main().clickable { essai++ }.padding(horizontal = 20.dp, vertical = 10.dp))
            }
            liste == null -> Text("Chargement des chaînes depuis ${Direct.urlActive(App.serveur)}…", color = Couleurs.gris, fontSize = 16.sp, modifier = Modifier.padding(top = 24.dp))
            affiches.isEmpty() -> Column(Modifier.padding(top = 24.dp)) {
                Text("Aucune chaîne dans cette catégorie.", color = Color.White, fontSize = 16.sp)
                Spacer(Modifier.height(16.dp))
                Text("Voir tout", color = Color.White, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Couleurs.rouge).main().clickable { categorieActive = "Tout" }.padding(horizontal = 20.dp, vertical = 10.dp))
            }
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 190.dp),
                contentPadding = PaddingValues(bottom = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(affiches, key = { "${it.numero}-${it.id}" }) { c ->
                    val src = remember { MutableInteractionSource() }
                    val survol by src.collectIsHoveredAsState()
                    Column(
                        Modifier.clip(RoundedCornerShape(8.dp))
                            .background(if (survol) Color(0xFF2C2C30) else Color(0xFF18181B))
                            .border(1.dp, if (survol) Couleurs.rouge else Color.Transparent, RoundedCornerShape(8.dp))
                            .hoverable(src)
                            .main()
                            .clickable { lancer(c) }
                            .padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (c.logo != null) {
                            AsyncImage(c.logo, c.nom, contentScale = ContentScale.Fit, modifier = Modifier.height(56.dp).fillMaxWidth())
                        } else {
                            Box(Modifier.height(56.dp), contentAlignment = Alignment.Center) {
                                Text("${c.numero}", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Couleurs.violet)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("${c.numero}. ${c.nom}", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(c.categorie, color = Couleurs.gris, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
