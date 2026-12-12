package fr.pdfl.tv.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.SwitchAccount
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Tv
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import fr.pdfl.tv.App
import fr.pdfl.tv.data.ErreurServeur
import fr.pdfl.tv.data.Notes
import fr.pdfl.tv.data.Rangee as RangeeDonnees
import fr.pdfl.tv.data.ChaineDirect
import fr.pdfl.tv.data.Direct
import fr.pdfl.tv.data.Vignette
import kotlinx.coroutines.delay

/** Données de l'accueil gardées en mémoire (retour instantané depuis une fiche). */
open class CacheRangees {
    var rangees: List<RangeeDonnees> = emptyList()
    var vedette: Vignette? = null
    var date = 0L
    /** vignette sélectionnée (et sa rangée) : on y revient en sortant d'une fiche */
    var element: String? = null
    var rangee = 0
    fun vider() { rangees = emptyList(); vedette = null; date = 0L; element = null; rangee = 0 }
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
    CacheAccueil.vider(); CacheDecouvrir.vider(); CacheConcerts.vider(); CacheSports.vider(); cachesLigues.clear(); MemoireGrille.vider()
}

/** Page d'une ligue : ses vidéos sur le NAS, puis toutes celles de C411. */
@Composable
fun EcranLigue(pile: Pile, id: String) {
    val cache = remember(id) { cachesLigues.getOrPut(id) { CacheRangees() } }
    Accueil({ e ->
        if (e.type == "info") Unit
        else if (e.id.contains("__")) { pile.retour(); pile.aller(Ecran.Fiche(e.id)) }        // autre saison : remplace la page
        else pile.aller(Ecran.Fiche(e.id))
    }, cache) { App.bib.ligue(id) }      // « info » : carte à lire seulement (pilote…)
}

/** Onglet en cours, gardé quand on ouvre une fiche (retour au même endroit). */
object MemoireOnglet { val onglet = mutableStateOf(Onglet.ACCUEIL) }

/** Films / Séries / Ma liste : liste et vignette sélectionnée, pour revenir au même film en quittant sa fiche. */
object MemoireGrille {
    val listes = mutableMapOf<String, List<Vignette>>()
    val choisis = mutableMapOf<String, String>()
    /** changement d'écran par le menu ou Retour : on repartira de la 1re vignette */
    fun vider() { choisis.clear(); CacheAccueil.element = null; CacheDecouvrir.element = null; CacheConcerts.element = null; CacheSports.element = null }
}

@Composable
fun EcranPrincipal(pile: Pile, ongletDepart: Onglet) {
    var onglet by MemoireOnglet.onglet
    var menuOuvert by remember { mutableStateOf(false) }
    // Retour depuis Films, Séries, Ma liste, Recherche : on revient à l'accueil ; seul l'accueil quitte l'appli
    androidx.activity.compose.BackHandler(enabled = onglet != Onglet.ACCUEIL) { MemoireGrille.vider(); onglet = Onglet.ACCUEIL }
    // un épisode ouvre la fiche de sa série
    val ouvrir: (Vignette) -> Unit = { e -> if (e.type != "info") pile.aller(Ecran.Fiche(if (e.estEpisode && e.serie != null) e.serie else e.id)) }
    // profil plus valable (appareil retiré, session effacée) → « Qui regarde ? »
    LaunchedEffect(Unit) {
        runCatching { App.bib.moi() }
            .onSuccess { App.serveur.profil = it }
            .onFailure { if (it is ErreurServeur && it.code == 401) { CacheAccueil.vider(); pile.remplacerTout(Ecran.Profils) } }
    }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().padding(start = 72.dp)) {
            when (onglet) {
                Onglet.ACCUEIL -> androidx.compose.runtime.key(fr.pdfl.tv.data.Graine.tour.intValue) { Accueil(ouvrir) }
                Onglet.DIRECT -> {
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    EcranDirect { chaine ->
                        memoriserEcrans()
                        ctx.startActivity(android.content.Intent(ctx, fr.pdfl.tv.player.LecteurActivity::class.java).apply {
                            putExtra("direct_url", chaine.url)
                            putExtra("direct_titre", chaine.nom)
                            putExtra("direct_groupe", chaine.groupe)
                        })
                    }
                }
                Onglet.FILMS -> Grille("Films", { App.bib.films() }, ouvrir, alphabet = true)
                Onglet.SERIES -> Grille("Séries", { App.bib.series() }, ouvrir, alphabet = true)
                Onglet.MA_LISTE -> Grille("À venir", { App.bib.aVenir() }, ouvrir, vide = { MemoireGrille.vider(); onglet = Onglet.ACCUEIL })
                Onglet.RECHERCHE -> Recherche(ouvrir)
                Onglet.DECOUVRIR -> LaunchedEffect(Unit) { onglet = Onglet.ACCUEIL }   // ancien onglet (pile gardée) : rangées passées sur l'accueil
                Onglet.CONCERTS -> Accueil(ouvrir, CacheConcerts) { App.bib.concerts() }
                Onglet.SPORTS -> Accueil(ouvrir, CacheSports) { App.bib.sports() }
                Onglet.TELECHARGEMENTS -> fr.pdfl.tv.tableau.ListeTelechargements(
                    charger = { App.bib.telechargements() },
                    image = { url, m -> AsyncImage(url, null, contentScale = ContentScale.Crop, modifier = m) },
                    ouvrir = { pile.aller(Ecran.Fiche(it)) },
                    annuler = if (App.serveur.profil?.admin == true) { id ->
                        GardeMenu.pret.value = false          // la ligne peut disparaître : le menu ne prend pas la sélection en attendant
                        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch { delay(3000); GardeMenu.pret.value = true }
                        App.bib.annulerTelechargement(id)
                    } else null,
                    tele = true,
                    decider = { id, oui ->
                        // la ligne va disparaître : le menu de gauche ne doit pas prendre la sélection en attendant
                        GardeMenu.pret.value = false
                        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch { delay(3000); GardeMenu.pret.value = true }
                        if (App.serveur.profil?.admin == true) App.bib.deciderDemande(id, oui) else App.bib.demander(id, false)
                    },
                    admin = App.serveur.profil?.admin == true,
                    compte = if (App.serveur.profil?.admin == true) ({ App.bib.compteC411() }) else null,
                    accepterGratuit = { id ->
                        GardeMenu.pret.value = false
                        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch { delay(3000); GardeMenu.pret.value = true }
                        App.bib.deciderDemande(id, true, gratuit = true)
                    },
                    entete = { Text("Téléchargements", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Color.White) },
                )
            }
        }
        // menu ouvert : l'écran s'assombrit derrière (comme Netflix)
        if (menuOuvert) Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color(0xF5000000), 0.3f to Color(0xE6000000), 0.75f to Color(0x80000000))))
        Menu(onglet, menuOuvert, { menuOuvert = it }, { MemoireGrille.vider(); onglet = it }, { CacheAccueil.vider(); MemoireOnglet.onglet.value = Onglet.ACCUEIL; App.serveur.jetonProfil = ""; pile.remplacerTout(Ecran.Profils) }, { pile.aller(Ecran.Famille) }, { pile.aller(Ecran.Avatar(it)) }, { pile.aller(Ecran.Tableau) })
    }
}

/** Écran (fiche…) avec le menu de gauche replié : Accueil, Films, Séries… y ramènent. */
@Composable
fun AvecMenu(pile: Pile, contenu: @Composable () -> Unit) {
    var menuOuvert by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().padding(start = 72.dp)) { contenu() }
        if (menuOuvert) Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color(0xF5000000), 0.3f to Color(0xE6000000), 0.75f to Color(0x80000000))))
        Menu(MemoireOnglet.onglet.value, menuOuvert, { menuOuvert = it },
            { MemoireGrille.vider(); MemoireOnglet.onglet.value = it; pile.remplacerTout(Ecran.Principal(it)) },
            { CacheAccueil.vider(); MemoireOnglet.onglet.value = Onglet.ACCUEIL; App.serveur.jetonProfil = ""; pile.remplacerTout(Ecran.Profils) },
            { pile.aller(Ecran.Famille) }, { pile.aller(Ecran.Avatar(it)) }, { pile.aller(Ecran.Tableau) })
    }
}

// ---------------- menu de gauche (comme Netflix : icônes, s'ouvre avec les noms quand on y va) ----------------
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun Menu(actuel: Onglet, ouvert: Boolean, ouvrirMenu: (Boolean) -> Unit, choisir: (Onglet) -> Unit, profils: () -> Unit, famille: () -> Unit, photo: (fr.pdfl.tv.data.Profil) -> Unit, tableau: () -> Unit) {
    val largeur by animateDpAsState(if (ouvert) 320.dp else 72.dp, label = "menu")
    val nom = App.serveur.profil?.nom ?: ""
    // en entrant dans le menu, on arrive sur l'écran en cours (Films, Séries…) et pas sur Recherche
    val cibles = remember { Onglet.values().associateWith { FocusRequester() } }
    var choixProfil by remember { mutableStateOf(false) }
    androidx.compose.runtime.SideEffect {
        MenuGauche.aller = { GardeMenu.pret.value && runCatching { cibles.getValue(actuel).requestFocus() }.isSuccess }
    }
    if (choixProfil) {
        val fr = remember { FocusRequester() }
        androidx.compose.ui.window.Dialog(onDismissRequest = { choixProfil = false }) {
            Column(Modifier.width(420.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF1F1F1F)).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(nom, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
                Bouton("Changer de profil", Icons.Filled.SwitchAccount, principal = true, modifier = Modifier.fillMaxWidth().focusRequester(fr)) { choixProfil = false; profils() }
                Bouton("Changer la photo", Icons.Filled.AccountCircle, modifier = Modifier.fillMaxWidth()) {
                    choixProfil = false; App.serveur.profil?.let { photo(it) }
                }
            }
        }
        LaunchedEffect(Unit) { delay(150); runCatching { fr.requestFocus() } }
    }
    var enHautMenu by remember { mutableStateOf(false) }
    var enBasMenu by remember { mutableStateOf(false) }
    val admin = App.serveur.profil?.admin == true
    Box(
        Modifier.fillMaxHeight().width(largeur)
            .background(if (ouvert) Brush.horizontalGradient(listOf(Color(0xF2000000), Color(0xCC000000), Color.Transparent)) else Brush.horizontalGradient(listOf(Color(0xCC000000), Color.Transparent)))
            .onFocusChanged { ouvrirMenu(it.hasFocus) }
            .focusProperties { enter = { if (GardeMenu.pret.value) cibles[actuel] ?: FocusRequester.Default else FocusRequester.Cancel } }
            // ← (rien à gauche du menu), ↑ sur Recherche, ↓ sur le dernier élément : touche ignorée, la sélection reste où elle est
            // (avant : elle partait « dans le vide » puis revenait sur Recherche)
            .onPreviewKeyEvent { k ->
                if (k.type != androidx.compose.ui.input.key.KeyEventType.KeyDown) false
                else when (k.key) {
                    androidx.compose.ui.input.key.Key.DirectionLeft -> true
                    androidx.compose.ui.input.key.Key.DirectionUp -> enHautMenu
                    androidx.compose.ui.input.key.Key.DirectionDown -> enBasMenu
                    else -> false
                }
            }
            .focusGroup(),
    ) {
        Column(Modifier.fillMaxHeight().padding(vertical = 28.dp), verticalArrangement = Arrangement.Center) {
            ElementMenu(Icons.Filled.Search, "Recherche", actuel == Onglet.RECHERCHE, ouvert, modifier = Modifier.focusRequester(cibles.getValue(Onglet.RECHERCHE)).onFocusChanged { enHautMenu = it.isFocused }) { choisir(Onglet.RECHERCHE) }
            ElementMenu(Icons.Filled.Home, "Accueil", actuel == Onglet.ACCUEIL, ouvert, modifier = Modifier.focusRequester(cibles.getValue(Onglet.ACCUEIL))) { choisir(Onglet.ACCUEIL) }
            ElementMenu(Icons.Filled.LiveTv, "Direct", actuel == Onglet.DIRECT, ouvert, modifier = Modifier.focusRequester(cibles.getValue(Onglet.DIRECT))) { choisir(Onglet.DIRECT) }
            ElementMenu(Icons.Filled.Movie, "Films", actuel == Onglet.FILMS, ouvert, modifier = Modifier.focusRequester(cibles.getValue(Onglet.FILMS))) { choisir(Onglet.FILMS) }
            ElementMenu(Icons.Filled.Tv, "Séries", actuel == Onglet.SERIES, ouvert, modifier = Modifier.focusRequester(cibles.getValue(Onglet.SERIES))) { choisir(Onglet.SERIES) }
            ElementMenu(Icons.Filled.MusicNote, "Concerts", actuel == Onglet.CONCERTS, ouvert, modifier = Modifier.focusRequester(cibles.getValue(Onglet.CONCERTS))) { choisir(Onglet.CONCERTS) }
            ElementMenu(Icons.Filled.SportsSoccer, "Sports", actuel == Onglet.SPORTS, ouvert, modifier = Modifier.focusRequester(cibles.getValue(Onglet.SPORTS))) { choisir(Onglet.SPORTS) }
            ElementMenu(Icons.Filled.Schedule, "À venir", actuel == Onglet.MA_LISTE, ouvert, modifier = Modifier.focusRequester(cibles.getValue(Onglet.MA_LISTE))) { choisir(Onglet.MA_LISTE) }
            ElementMenu(Icons.Filled.Download, "Téléchargements", actuel == Onglet.TELECHARGEMENTS, ouvert, modifier = Modifier.focusRequester(cibles.getValue(Onglet.TELECHARGEMENTS))) { choisir(Onglet.TELECHARGEMENTS) }
            val nn = fr.pdfl.tv.data.CentreNotifications.liste.value.count { !it.lu }
            ElementMenu(Icons.Filled.Notifications, if (nn > 0) "Notifications ($nn)" else "Notifications", nn > 0, ouvert) { PanneauNotifs.ouvert.value = true }
            // d'autres films dans les rangées de l'accueil (sinon les mêmes tant que l'appli reste ouverte)
            ElementMenu(Icons.Filled.Refresh, "Rafraîchir l'accueil", false, ouvert) { fr.pdfl.tv.data.Graine.nouvelle(); CacheAccueil.vider(); choisir(Onglet.ACCUEIL) }
            Spacer(Modifier.height(30.dp))
            // profil : une seule entrée → petite fenêtre « Changer de profil » / « Changer la photo »
            ElementMenu(null, if (nom.isNotEmpty()) nom else "Changer de profil", false, ouvert, lettre = nom.take(1).uppercase(),
                modifier = if (admin) Modifier else Modifier.onFocusChanged { enBasMenu = it.isFocused }) {
                if (App.serveur.profil != null) choixProfil = true else profils()
            }
            if (App.serveur.profil?.admin == true) ElementMenu(Icons.Filled.Settings, "Gérer la famille", false, ouvert) { famille() }
            if (admin) ElementMenu(Icons.Filled.Insights, "Tableau de bord", false, ouvert, modifier = Modifier.onFocusChanged { enBasMenu = it.isFocused }) { tableau() }
        }
    }
}

@Composable
private fun ElementMenu(icone: ImageVector?, texte: String, actif: Boolean, ouvert: Boolean, lettre: String = "", modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focus by source.collectIsFocusedAsState()
    Row(
        modifier.padding(vertical = 4.dp, horizontal = 10.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(when { focus -> Color.White; actif -> Couleurs.violet.copy(alpha = 0.22f); else -> Color.Transparent })
            .focusProperties { canFocus = GardeMenu.pret.value }
            .clickable(interactionSource = source, indication = null) { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // écran en cours (Accueil, Films, Séries…) : violet des badges de résolution
        val c = when { focus -> Color.Black; actif -> Couleurs.violet; else -> Couleurs.grisFonce }
        if (icone != null) Icon(icone, texte, tint = c, modifier = Modifier.size(26.dp))
        else ImageProfil(App.serveur.profil, Modifier.size(26.dp).clip(RoundedCornerShape(4.dp)), 26.dp)
        if (ouvert) {
            Spacer(Modifier.width(16.dp))
            Text(texte, color = c, fontSize = 18.sp, fontWeight = if (actif || focus) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
        }

    }
}

// ---------------- accueil : grande zone du haut = film sélectionné, rangées en dessous ----------------
@Composable
private fun Accueil(ouvrir: (Vignette) -> Unit, cache: CacheRangees = CacheAccueil, charger: suspend () -> fr.pdfl.tv.data.Accueil = { App.bib.accueil() }) {
    var rangees by remember(cache) { mutableStateOf(cache.rangees) }
    var choisi by remember(cache) { mutableStateOf(cache.vedette ?: rangees.firstOrNull()?.elements?.firstOrNull()) }
    var bandeAnnonce by remember { mutableStateOf<String?>(null) }
    var baLocale by remember { mutableStateOf(false) }
    var erreur by remember { mutableStateOf("") }
    val premier = remember { FocusRequester() }
    LaunchedEffect(cache) {
        if (rangees.isNotEmpty() && System.currentTimeMillis() - cache.date < 2 * 60_000) return@LaunchedEffect
        runCatching { charger() }
            .onSuccess { a ->
                val l = fr.pdfl.tv.data.stabiliser(rangees, a.rangees.filter { it.elements.isNotEmpty() || it.classement != null })
                cache.rangees = l; cache.vedette = cache.vedette ?: a.vedette.firstOrNull(); cache.date = System.currentTimeMillis()
                rangees = l
                if (choisi == null) choisi = cache.vedette ?: l.firstOrNull()?.elements?.firstOrNull()
            }
            .onFailure { if (rangees.isEmpty()) erreur = it.message ?: "erreur" }
    }
    // retour d'une fiche : la vignette d'où on venait reprend la sélection ; sinon la 1re vignette
    val retour = remember(cache) { cache.element }
    val rangeeRetour = remember(cache) { cache.rangee }
    // une seule fois : sinon la rangée reprendrait le focus en revenant à l'écran par défilement
    var retourActif by remember(cache) { mutableStateOf(retour) }
    LaunchedEffect(retourActif) { if (retourActif != null) { delay(1500); retourActif = null } }
    LaunchedEffect(rangees.isNotEmpty()) { if (rangees.isNotEmpty() && retour == null) { delay(200); runCatching { premier.requestFocus() } } }
    val defile = androidx.compose.foundation.lazy.rememberLazyListState(if (retour != null) rangeeRetour else 0)
    // téléchargement en cours : l'avancement des vignettes est relu toutes les 10 s
    val telechEnCours = rangees.any { r -> r.elements.any { it.telechargement != null } }
    LaunchedEffect(telechEnCours) {
        while (telechEnCours) {
            delay(10_000)
            runCatching { charger() }.onSuccess { a ->
                val l = fr.pdfl.tv.data.stabiliser(rangees, a.rangees.filter { it.elements.isNotEmpty() || it.classement != null })
                cache.rangees = l; cache.date = System.currentTimeMillis(); rangees = l
            }
        }
    }
    // bande-annonce : après 2,5 s sur la même vignette (comme Netflix)
    LaunchedEffect(choisi?.id) {
        bandeAnnonce = null
        val e = choisi ?: return@LaunchedEffect
        delay(2500)
        baLocale = e.bandeAnnonceLocale
        bandeAnnonce = e.bandeAnnonce
    }

    val normales = remember(rangees) { rangees.filter { it.suite == null } }
    val grille = rangees.firstOrNull { it.suite != null }
    var ajout by remember(cache, grille?.titre) { mutableStateOf(emptyList<Vignette>()) }
    var fini by remember(cache, grille?.titre) { mutableStateOf(false) }
    // grille : largeur réelle de la liste (la densité de l'appli est réduite, screenWidthDp ne correspond pas) ;
    // autant de colonnes de 210 dp au moins que la place en permet, cartes élargies pour remplir la ligne
    var largeurListe by remember { mutableStateOf(0) }
    val place = (with(androidx.compose.ui.platform.LocalDensity.current) { largeurListe.toDp().value }.toInt() - 96).coerceAtLeast(260)
    val colonnes = ((place + 12) / (210 + 12)).coerceAtLeast(1)     // vignettes un peu plus petites que celles des rangées, une colonne de plus
    val largeurCarte = (place - 12 * (colonnes - 1)) / colonnes
    val lignes = remember(grille, ajout, colonnes) { grille?.let { (it.elements + ajout).distinctBy { v -> v.id }.chunked(colonnes) } ?: emptyList() }
    val frRetourGrille = remember { FocusRequester() }
    LaunchedEffect(retourActif, lignes.size) { if (retourActif != null && rangeeRetour > normales.size) { delay(250); runCatching { frRetourGrille.requestFocus() } } }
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
    Box(Modifier.fillMaxSize()) {
        // fond : image du titre sélectionné en haut à droite, fondue dans le noir
        // (comme l'appli PC : image / bande-annonce sur toute la largeur et plus haute, rangées plus bas)
        Crossfade(choisi, label = "fond", modifier = Modifier.fillMaxWidth().fillMaxHeight(0.86f).align(Alignment.TopEnd)) { e ->
            if (e != null) Box(Modifier.fillMaxSize()) {
                AsyncImage(e.fondGrand ?: e.fond?.replace("/w780/", "/w1280/"), null, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxSize())
            }
        }
        val yt = bandeAnnonce
        AnimatedVisibility(yt != null, enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.86f).align(Alignment.TopEnd)) {
            if (yt != null) BandeAnnonceFond(yt, local = baLocale)
        }
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Couleurs.fond, 0.26f to Couleurs.fond.copy(alpha = 0.85f), 0.5f to Color.Transparent)))
        Box(Modifier.fillMaxWidth().fillMaxHeight(0.86f).background(Brush.verticalGradient(0.62f to Color.Transparent, 1f to Couleurs.fond)))

        Column(Modifier.fillMaxSize()) {
            // infos du titre sélectionné
            // un peu plus haut qu'avant, avec de l'air sous le résumé avant la première rangée
            Box(Modifier.fillMaxWidth().fillMaxHeight(0.6f).padding(start = 28.dp, top = 36.dp, bottom = 22.dp), contentAlignment = Alignment.BottomStart) {
                choisi?.let { InfosEnTete(it) }
            }
            androidx.compose.runtime.CompositionLocalProvider(LocalSonSurCartes provides true) {
            DefilementNetflix(0.02f, decalage = 44.dp) {   // le titre de la rangée reste visible au-dessus des vignettes
                LazyColumn(Modifier.fillMaxSize().onSizeChanged { largeurListe = it.width }, state = defile, contentPadding = PaddingValues(bottom = 200.dp)) {
                    itemsIndexed(normales, key = { _, r -> r.titre }) { i, r ->
                        if (r.style == "saisons") RangeeSaisons(r.elements, { v -> if (!v.liste) ouvrir(v) },
                            focusPremier = if (r.titre == normales.first().titre) premier else null)
                        else if (r.style == "personnes") RangeePersonnes(r.titre, r.elements, auFocus = { choisi = it },
                            focusPremier = if (r.titre == normales.first().titre) premier else null)
                        else if (r.style == "classement") r.classement?.let { c ->
                            fr.pdfl.tv.sport.TableauClassement(c, { url, m -> AsyncImage(url, null, contentScale = ContentScale.Fit, modifier = m) }, tele = true, marge = 28.dp)
                        }
                        else Rangee(r.titre, r.elements, auFocus = { choisi = it; cache.element = it.id; cache.rangee = i },
                            focusPremier = if (r.titre == normales.first().titre) premier else null,
                            retour = if (i == rangeeRetour) retourActif else null, onClick = ouvrir)
                    }
                    // rangée sans fin (« Dernières sorties ») : grille qui se remplit vers le bas, comme une bibliothèque
                    grille?.let { r ->
                        item(key = "titre-" + r.titre) {
                            Text(r.titre, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(start = 28.dp, bottom = 10.dp))
                        }
                        itemsIndexed(lignes, key = { j, _ -> "ligne-" + r.titre + "-" + j }) { j, ligne ->
                            val n = normales.size + 1 + j        // place de la ligne dans la liste (retour d'une fiche)
                            var col by remember { mutableStateOf(-1) }
                            Row(Modifier.padding(start = 28.dp, end = 48.dp, top = 6.dp, bottom = 12.dp)
                                .onPreviewKeyEvent { k -> k.type == KeyEventType.KeyDown && k.key == Key.DirectionLeft && col == 0 && MenuGauche.aller?.invoke() == true },
                                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                ligne.forEachIndexed { c, f ->
                                    val fr = if (f.id == retourActif && n == rangeeRetour) frRetourGrille else null
                                    Carte(f, modifier = Modifier.onFocusChanged { if (it.hasFocus) col = c }.then(if (fr != null) Modifier.focusRequester(fr) else Modifier), largeur = largeurCarte,
                                        auFocus = { choisi = it; cache.element = it.id; cache.rangee = n }, onClick = ouvrir)
                                }
                            }
                        }
                    }
                }
            }
            }
        }
        if (rangees.isEmpty()) Text(if (erreur.isEmpty()) "Chargement…" else "Serveur injoignable : $erreur", color = Couleurs.gris, modifier = Modifier.align(Alignment.Center))
    }
}

/** Logo (ou titre), infos et résumé du titre sélectionné, en haut de l'accueil. */
@Composable
fun InfosEnTete(e: Vignette) {
    Column(Modifier.fillMaxWidth(0.45f)) {
        if (e.logo != null) AsyncImage(e.logo, e.titre, contentScale = ContentScale.Fit, alignment = Alignment.BottomStart,
            modifier = Modifier.height(110.dp).fillMaxWidth(0.8f))
        else Text(e.titre, fontSize = 40.sp, lineHeight = 46.sp, fontWeight = FontWeight.Black, color = Color.White, maxLines = 2)
        if (e.estEpisode && e.episode != null) {
            Spacer(Modifier.height(6.dp))
            Text(e.episode, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        Spacer(Modifier.height(12.dp))
        LigneMeta(e.note, e.annee, e.age, when {
            e.estSaga -> (e.nombre ?: 0).let { if (it > 0) "$it films" else "" }
            e.estSerie -> (e.saisons ?: 0).let { if (it > 0) "$it saison${if (it > 1) "s" else ""}" else "" }
            else -> duree(e.duree)
        }, e.genres, e.notes)
        Spacer(Modifier.height(8.dp))
        if (e.badges.isNotEmpty()) LigneBadges(e.badges)
        Spacer(Modifier.height(10.dp))
        Text(e.resume, color = Color(0xFFE5E5E5), fontSize = 15.sp, maxLines = if (e.type == "ligue") 7 else 3, overflow = TextOverflow.Ellipsis, lineHeight = 21.sp)
    }
}

@Composable
fun LigneMeta(note: Int?, annee: Int?, age: String, longueur: String, genres: List<String>, notes: Notes? = null) {
    // toujours sur une ligne (jamais un mot coupé en deux)
    Row(Modifier.wrapContentWidth(Alignment.Start, unbounded = true), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (note != null && note > 0) Text("$note % de recommandation", color = Couleurs.vert, fontWeight = FontWeight.Bold, fontSize = 15.sp, softWrap = false, maxLines = 1)
        if (notes != null) NotesPubliques(notes, 15.sp)
        if (annee != null) Text(annee.toString(), color = Couleurs.gris, fontSize = 15.sp, softWrap = false, maxLines = 1)
        val a = age.let { if (Regex("^\\d+$").matches(it)) "$it+" else it }
        if (a.isNotEmpty()) Puce(false, 22.dp) { Text(a, color = Color.White, maxLines = 1, style = androidx.compose.ui.text.TextStyle(fontSize = 13.sp,
            lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                androidx.compose.ui.text.style.LineHeightStyle.Trim.None))) }
        if (longueur.isNotEmpty()) Text(longueur, color = Couleurs.gris, fontSize = 15.sp, softWrap = false, maxLines = 1)
    }
    if (genres.isNotEmpty()) Text(genres.take(3).joinToString(" · "), color = Couleurs.gris, fontSize = 15.sp, maxLines = 1,
        modifier = Modifier.padding(top = 4.dp))
}


/** Notes publiques : IMDb (pastille jaune), Tomatometer (critiques) et Popcornmeter (public) de Rotten Tomatoes. */
@Composable
private fun NotesPubliques(n: Notes, taille: androidx.compose.ui.unit.TextUnit) {
    n.imdb?.let {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.height(17.dp).background(Color(0xFFF5C518), RoundedCornerShape(3.dp)).padding(horizontal = 5.dp),
                contentAlignment = Alignment.Center) {
                Text("IMDb", color = Color.Black, maxLines = 1, softWrap = false, style = androidx.compose.ui.text.TextStyle(
                    fontSize = 11.sp, fontWeight = FontWeight.Black,
                    lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                        androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.None)))
            }
            Text(String.format(java.util.Locale.FRANCE, "%.1f", it), color = Color.White, fontSize = taille, fontWeight = FontWeight.Bold)
        }
    }
    n.tomatometer?.let { NoteRt(it, true, "critiques", taille) }
    n.popcornmeter?.let { NoteRt(it, false, "public", taille) }
}

@Composable
private fun NoteRt(v: Int, tomate: Boolean, quoi: String, taille: androidx.compose.ui.unit.TextUnit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        IconeNote(tomate, v >= 60, Modifier.size(18.dp))
        Text("$v %", color = Color.White, fontSize = taille, fontWeight = FontWeight.Bold, softWrap = false, maxLines = 1)
        Text(quoi, color = Couleurs.gris, fontSize = taille * 0.85f, softWrap = false, maxLines = 1)
    }
}

/**
 * Petites icônes dessinées (pas de logo de marque) : tomate rouge (critiques ≥ 60 %) ou tache verte écrasée,
 * pot de pop-corn plein (public ≥ 60 %) ou renversé.
 */
@Composable
private fun IconeNote(tomate: Boolean, bon: Boolean, modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val w = size.width; val h = size.height
        if (tomate && bon) {
            drawCircle(Color(0xFFE8341C), radius = w * 0.42f, center = androidx.compose.ui.geometry.Offset(w * 0.5f, h * 0.56f))
            drawCircle(Color(0x55FFFFFF), radius = w * 0.1f, center = androidx.compose.ui.geometry.Offset(w * 0.34f, h * 0.44f))
            val vert = Color(0xFF2E9E3E)
            for (a in listOf(-60f, 0f, 60f)) {
                val r = Math.toRadians((a - 90).toDouble())
                drawLine(vert, androidx.compose.ui.geometry.Offset(w * 0.5f, h * 0.2f),
                    androidx.compose.ui.geometry.Offset(w * 0.5f + (kotlin.math.cos(r) * w * 0.22f).toFloat(), h * 0.2f + (kotlin.math.sin(r) * w * 0.12f).toFloat() + h * 0.06f),
                    strokeWidth = w * 0.11f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
        } else if (tomate) {
            // tache écrasée : rond irrégulier + éclaboussures
            val c = Color(0xFF3BB54A)
            val p = androidx.compose.ui.graphics.Path()
            val n = 10
            for (i in 0..n) {
                val ang = 2 * Math.PI * i / n
                val r = w * (if (i % 2 == 0) 0.4f else 0.3f)
                val x = w * 0.5f + (kotlin.math.cos(ang) * r).toFloat(); val y = h * 0.55f + (kotlin.math.sin(ang) * r * 0.8f).toFloat()
                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            p.close(); drawPath(p, c)
            drawCircle(c, radius = w * 0.06f, center = androidx.compose.ui.geometry.Offset(w * 0.12f, h * 0.2f))
            drawCircle(c, radius = w * 0.05f, center = androidx.compose.ui.geometry.Offset(w * 0.88f, h * 0.25f))
        } else {
            // pot de pop-corn : rayures rouges et blanches, grains jaunes au-dessus (renversé si le public n'aime pas)
            rotate(if (bon) 0f else -35f, pivot = androidx.compose.ui.geometry.Offset(w * 0.5f, h * 0.6f)) {
                val pot = androidx.compose.ui.graphics.Path().apply {
                    moveTo(w * 0.18f, h * 0.38f); lineTo(w * 0.82f, h * 0.38f); lineTo(w * 0.7f, h * 0.96f); lineTo(w * 0.3f, h * 0.96f); close()
                }
                drawPath(pot, Color.White)
                clipPath(pot) {
                    for (k in 0..3) drawRect(if (bon) Color(0xFFE8341C) else Color(0xFF8A8A8A),
                        topLeft = androidx.compose.ui.geometry.Offset(w * (0.12f + k * 0.2f), 0f), size = androidx.compose.ui.geometry.Size(w * 0.1f, h))
                }
                if (bon) {
                    val grain = Color(0xFFFFE08A)
                    for ((x, y) in listOf(0.26f to 0.3f, 0.42f to 0.22f, 0.58f to 0.24f, 0.74f to 0.3f, 0.5f to 0.34f, 0.34f to 0.36f, 0.66f to 0.36f))
                        drawCircle(grain, radius = w * 0.11f, center = androidx.compose.ui.geometry.Offset(w * x, h * y))
                }
            }
        }
    }
}

// ---------------- grilles : Films, Séries, Ma liste ----------------
@Composable
private fun Grille(titre: String, charger: suspend () -> List<Vignette>, ouvrir: (Vignette) -> Unit, vide: (() -> Unit)? = null, alphabet: Boolean = false) {
    // liste gardée : en revenant d'une fiche, elle s'affiche tout de suite (puis est rafraîchie)
    var l by remember(titre) { mutableStateOf(MemoireGrille.listes[titre]) }
    LaunchedEffect(titre) { runCatching { charger() }.onSuccess { l = it; MemoireGrille.listes[titre] = it }.onFailure { if (l == null) l = emptyList() } }
    val premier = remember(titre) { FocusRequester() }
    // film sélectionné avant d'ouvrir sa fiche : on y revient
    val choisi = remember(titre) { MemoireGrille.choisis[titre] }
    val depart = remember(titre) { MemoireGrille.listes[titre]?.indexOfFirst { it.id == choisi }?.takeIf { it >= 0 } ?: 0 }
    val etat = androidx.compose.foundation.lazy.grid.rememberLazyGridState(maxOf(0, depart - depart % COLONNES - COLONNES))
    val portee = rememberCoroutineScope()
    var place by remember(titre) { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(top = 28.dp)) {
        Text(titre, fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(start = 28.dp, bottom = 8.dp))
        val liste = l
        when {
            liste == null -> Text("Chargement…", color = Couleurs.gris, modifier = Modifier.padding(48.dp))
            // liste vide : un bouton à sélectionner (sinon la sélection restait dans le menu, resté ouvert)
            liste.isEmpty() -> Column(Modifier.padding(48.dp)) {
                Text(if (vide != null) "Rien en attente : sur la fiche d'un film pas encore sorti (Accueil), choisis « Télécharger dès que disponible »." else "Rien ici pour l'instant.", color = Couleurs.gris, fontSize = 18.sp)
                if (vide != null) {
                    val fr = remember { FocusRequester() }
                    Spacer(Modifier.height(20.dp))
                    Bouton("Aller à l'accueil", principal = true, modifier = Modifier.focusRequester(fr)) { vide() }
                    LaunchedEffect(Unit) { delay(150); runCatching { fr.requestFocus() } }
                }
            }
            else -> Row(Modifier.fillMaxSize()) {
                // alphabet : 1re vignette de chaque lettre (titres triés comme le serveur, sans accents ni ponctuation)
                val debuts = remember(liste) {
                    val m = LinkedHashMap<Char, Pair<Int, FocusRequester>>()
                    liste.forEachIndexed { i, e -> val c = initiale(e.titre); if (c !in m) m[c] = i to FocusRequester() }
                    m
                }
                val cases = remember(liste) { List(liste.size) { FocusRequester() } }
                fun aller(j: Int) {
                    portee.launch {
                        // la vignette visée doit être affichée (dessinée) avant de pouvoir la sélectionner
                        val vues = etat.layoutInfo.visibleItemsInfo
                        if (vues.none { it.index == j }) etat.scrollToItem(j)
                        repeat(5) { if (runCatching { cases[j].requestFocus() }.isSuccess) return@launch; delay(30) }
                    }
                }
                // en arrivant : 1re vignette (depuis le menu, le menu se referme) ou le film dont on quitte la fiche
                LaunchedEffect(liste) {
                    if (place) return@LaunchedEffect
                    place = true
                    delay(150)
                    val i = liste.indexOfFirst { it.id == choisi }
                    if (i > 0) aller(i) else runCatching { premier.requestFocus() }
                }
                Box(Modifier.weight(1f)) {
                    DefilementNetflix(0.1f) {
                        LazyVerticalGrid(
                            state = etat,
                            columns = GridCells.Fixed(COLONNES),
                            contentPadding = PaddingValues(horizontal = 28.dp, vertical = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalArrangement = Arrangement.spacedBy(22.dp),
                        ) {
                            itemsIndexed(liste, key = { _, e -> e.id }) { i, e ->
                                var m: Modifier = if (i == 0) Modifier.focusRequester(premier) else Modifier
                                debuts.values.firstOrNull { it.first == i }?.let { m = m.focusRequester(it.second) }
                                m = m.focusRequester(cases[i]).onPreviewKeyEvent { k ->
                                    if (k.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                    when (k.key) {
                                        // ↑ / ↓ : on va nous-mêmes à la vignette du dessus / du dessous
                                        // (sinon, après un saut par l'alphabet, la sélection partait dans le menu ou en bas de la liste)
                                        Key.DirectionUp -> { if (i >= COLONNES) aller(i - COLONNES); true }
                                        Key.DirectionDown -> {
                                            val dernier = liste.lastIndex
                                            if (i / COLONNES < dernier / COLONNES) aller(minOf(i + COLONNES, dernier)); true
                                        }
                                        else -> false
                                    }
                                }
                                Carte(e, modifier = m, largeur = 300, auFocus = { MemoireGrille.choisis[titre] = it.id }, onClick = ouvrir)
                            }
                        }
                    }
                }
                if (alphabet) Column(Modifier.fillMaxHeight().padding(end = 14.dp, top = 6.dp, bottom = 10.dp), verticalArrangement = Arrangement.SpaceEvenly) {
                    ("#ABCDEFGHIJKLMNOPQRSTUVWXYZ").forEach { c ->
                        val cible = debuts[c]
                        val src = remember { MutableInteractionSource() }
                        val sel by src.collectIsFocusedAsState()
                        Box(Modifier.size(26.dp).clip(RoundedCornerShape(50)).background(if (sel) Couleurs.violet else Color.Transparent)
                            .then(if (cible != null) Modifier.onFocusChanged { f -> if (f.isFocused) portee.launch { etat.scrollToItem(cible.first) } }
                                .clickable(interactionSource = src, indication = null) { portee.launch { etat.scrollToItem(cible.first); delay(60); runCatching { cible.second.requestFocus() } } }
                            else Modifier),
                            contentAlignment = Alignment.Center) {
                            Text(c.toString(), fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                color = when { sel -> Color.White; cible != null -> Color(0xFFD4D4D8); else -> Color(0x44FFFFFF) })
                        }
                    }
                }
            }
        }
    }
}

private const val COLONNES = 5

/** Initiale pour l'alphabet : 1re lettre sans accent (A…Z), « # » pour un chiffre ou autre chose. */
private fun initiale(t: String): Char {
    val c = java.text.Normalizer.normalize(t, java.text.Normalizer.Form.NFD).firstOrNull { it.isLetterOrDigit() }?.uppercaseChar() ?: return '#'
    return if (c in 'A'..'Z') c else '#'
}

// ---------------- recherche ----------------
@Composable
private fun Recherche(ouvrir: (Vignette) -> Unit) {
    var texte by remember { mutableStateOf("") }
    var res by remember { mutableStateOf<List<Vignette>>(emptyList()) }
    val fr = remember { FocusRequester() }
    LaunchedEffect(texte) {
        if (texte.trim().length < 2) { res = emptyList(); return@LaunchedEffect }
        delay(350)
        res = runCatching { App.bib.rechercheTout(texte.trim()) }.getOrDefault(emptyList())
    }
    Column(Modifier.fillMaxSize().padding(top = 32.dp)) {
        Row(Modifier.padding(start = 28.dp), verticalAlignment = Alignment.CenterVertically) {
            ChampTexte(texte, { texte = it }, modifier = Modifier.focusRequester(fr))
            Spacer(Modifier.width(16.dp))
            Text(if (res.isNotEmpty()) "${res.size} résultat${if (res.size > 1) "s" else ""}" else "Titres, sagas, séries…", color = Couleurs.gris)
        }
        Spacer(Modifier.height(16.dp))
        DefilementNetflix(0.1f) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(5),
                contentPadding = PaddingValues(horizontal = 28.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp),
            ) { items(res, key = { it.id }) { e -> Carte(e, largeur = 300, onClick = ouvrir) } }
        }
    }
    LaunchedEffect(Unit) { delay(150); runCatching { fr.requestFocus() } }
}

// ---------------- direct (Dispatcharr) ----------------
@Composable
private fun EcranDirect(lancer: (ChaineDirect) -> Unit) {
    var chaines by remember { mutableStateOf<List<ChaineDirect>?>(null) }
    var erreur by remember { mutableStateOf("") }
    var essai by remember { mutableStateOf(0) }
    val premier = remember { FocusRequester() }
    val frRetry = remember { FocusRequester() }

    LaunchedEffect(essai) {
        erreur = ""
        chaines = null
        runCatching { Direct.chargerChaines(App.serveur) }
            .onSuccess { chaines = it }
            .onFailure { erreur = it.message ?: "Erreur Dispatcharr" }
    }
    LaunchedEffect(chaines, erreur) {
        if (!chaines.isNullOrEmpty()) { delay(150); runCatching { premier.requestFocus() } }
        else if (erreur.isNotEmpty() || chaines?.isEmpty() == true) { delay(150); runCatching { frRetry.requestFocus() } }
    }

    Column(Modifier.fillMaxSize().padding(top = 28.dp)) {
        Text("Direct", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(start = 28.dp, bottom = 12.dp))
        val liste = chaines
        when {
            erreur.isNotEmpty() -> Column(Modifier.padding(48.dp)) {
                Text("Impossible de charger Dispatcharr (${Direct.urlActive(App.serveur)}) : $erreur", color = Color.White, fontSize = 18.sp)
                Spacer(Modifier.height(20.dp))
                Bouton("Réessayer", principal = true, modifier = Modifier.focusRequester(frRetry)) { essai++ }
            }
            liste == null -> Text("Chargement des chaînes depuis ${Direct.urlActive(App.serveur)}…", color = Couleurs.gris, fontSize = 18.sp, modifier = Modifier.padding(48.dp))
            liste.isEmpty() -> Column(Modifier.padding(48.dp)) {
                Text("Aucune chaîne trouvée sur ${Direct.urlActive(App.serveur)}.", color = Color.White, fontSize = 18.sp)
                Spacer(Modifier.height(20.dp))
                Bouton("Réessayer", principal = true, modifier = Modifier.focusRequester(frRetry)) { essai++ }
            }
            else -> DefilementNetflix(0.1f) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(COLONNES),
                    contentPadding = PaddingValues(horizontal = 28.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    itemsIndexed(liste, key = { _, c -> "${c.numero}-${c.id}" }) { i, c ->
                        val src = remember { MutableInteractionSource() }
                        val focus by src.collectIsFocusedAsState()
                        Column(
                            (if (i == 0) Modifier.focusRequester(premier) else Modifier)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (focus) Color.White else Color(0xFF1C1C1E))
                                .clickable(interactionSource = src, indication = null) { lancer(c) }
                                .padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            if (c.logo != null) {
                                AsyncImage(c.logo, c.nom, contentScale = ContentScale.Fit, modifier = Modifier.height(64.dp).fillMaxWidth())
                            } else {
                                Box(Modifier.height(64.dp), contentAlignment = Alignment.Center) {
                                    Text("${c.numero}", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = if (focus) Color.Black else Couleurs.violet)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(c.nom, color = if (focus) Color.Black else Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(c.groupe, color = if (focus) Color.DarkGray else Couleurs.gris, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
