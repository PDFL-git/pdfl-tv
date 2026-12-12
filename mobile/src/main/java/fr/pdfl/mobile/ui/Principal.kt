@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package fr.pdfl.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import fr.pdfl.mobile.App
import fr.pdfl.tv.data.Accueil
import fr.pdfl.tv.data.CentreNotifications
import fr.pdfl.tv.data.Notification
import fr.pdfl.tv.data.ChaineDirect
import fr.pdfl.tv.data.Direct
import fr.pdfl.tv.data.Vignette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Listes gardées en mémoire (on revient d'une fiche sans attendre ni perdre sa place). */
object Cache {
    val pages = mutableMapOf<String, Accueil>()
    val suites = mutableMapOf<String, List<Vignette>>()
    val grilles = mutableMapOf<String, List<Vignette>>()
    val dates = mutableMapOf<String, Long>()
    fun vider() { pages.clear(); suites.clear(); grilles.clear(); dates.clear() }
    fun retirer(id: String) {
        pages.replaceAll { _, a -> a.copy(vedette = a.vedette.filterNot { it.id == id }, rangees = a.rangees.map { r -> r.copy(elements = r.elements.filterNot { it.id == id }) }) }
        grilles.replaceAll { _, l -> l.filterNot { it.id == id } }
        suites.replaceAll { _, l -> l.filterNot { it.id == id } }
    }
}

@Composable
fun EcranPrincipal(pile: Pile) {
    var onglet by MemoireOnglet.onglet
    var notifs by remember { mutableStateOf(false) }
    // Retour depuis un autre onglet : d'abord l'Accueil, puis on quitte
    androidx.activity.compose.BackHandler(enabled = onglet != Onglet.ACCUEIL) { onglet = Onglet.ACCUEIL }
    Scaffold(
        containerColor = Couleurs.fond,
        topBar = { BarreHaut(pile, { notifs = true }) },
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF101012)) {
                Onglet.entries.forEach { o ->
                    if (o == Onglet.TELECHARGEMENTS && App.serveur.profil == null) return@forEach
                    if (o == Onglet.DECOUVRIR) return@forEach      // rangées passées sur l'accueil
                    NavigationBarItem(
                        selected = onglet == o, onClick = { onglet = o },
                        icon = { Icon(when (o) {
                            Onglet.ACCUEIL -> if (onglet == o) Icons.Filled.Home else Icons.Outlined.Home
                            Onglet.DIRECT -> if (onglet == o) Icons.Filled.LiveTv else Icons.Outlined.LiveTv
                            Onglet.FILMS -> if (onglet == o) Icons.Filled.Movie else Icons.Outlined.Movie
                            Onglet.SERIES -> if (onglet == o) Icons.Filled.Tv else Icons.Outlined.Tv
                            Onglet.DECOUVRIR -> if (onglet == o) Icons.Filled.Explore else Icons.Outlined.Explore
                            Onglet.CONCERTS -> if (onglet == o) Icons.Filled.MusicNote else Icons.Outlined.MusicNote
                            Onglet.SPORTS -> if (onglet == o) Icons.Filled.SportsSoccer else Icons.Outlined.SportsSoccer
                            Onglet.TELECHARGEMENTS -> if (onglet == o) Icons.Filled.Download else Icons.Outlined.Download
                        }, o.nom) },
                        label = { Text(o.nom, fontSize = 11.sp, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = Color(0x33FF1493), selectedIconColor = Color.White,
                            selectedTextColor = Color.White, unselectedIconColor = Couleurs.grisFonce, unselectedTextColor = Couleurs.grisFonce),
                    )
                }
            }
        },
    ) { marges ->
        Box(Modifier.padding(marges).fillMaxSize()) {
            when (onglet) {
                Onglet.ACCUEIL -> PageRangees(pile, "accueil") { App.bib.accueil() }
                Onglet.DIRECT -> EcranDirect()
                Onglet.FILMS -> Grille(pile, "films") { App.bib.films() }
                Onglet.SERIES -> Grille(pile, "series") { App.bib.series() }
                Onglet.DECOUVRIR -> PageRangees(pile, "decouvrir") { App.bib.decouvrir() }
                Onglet.CONCERTS -> PageRangees(pile, "concerts") { App.bib.concerts() }
                Onglet.SPORTS -> PageRangees(pile, "sports") { App.bib.sports() }
                Onglet.TELECHARGEMENTS -> EcranTelechargements(pile)
            }
        }
    }
    if (notifs) FeuilleNotifications(pile) { notifs = false }
}

@Composable
private fun BarreHaut(pile: Pile, ouvrirNotifs: () -> Unit) {
    val p = App.serveur.profil
    var menu by remember { mutableStateOf(false) }
    val portee = rememberCoroutineScope()
    val ctx = LocalContext.current
    TopAppBar(
        title = { LogoPdfl(24.dp) },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Couleurs.fond),
        actions = {
            IconButton({ pile.aller(Ecran.Recherche) }) { Icon(Icons.Filled.Search, "Rechercher", tint = Color.White) }
            Cloche(ouvrirNotifs)
            Box {
                IconButton({ menu = true }) { ImageProfil(p, Modifier.size(30.dp).clip(RoundedCornerShape(6.dp)), 30.dp) }
                DropdownMenu(menu, { menu = false }) {
                    Text(p?.nom ?: "", fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                    DropdownMenuItem({ Text("Ma liste") }, { menu = false; pile.aller(Ecran.MaListe) }, leadingIcon = { Icon(Icons.Filled.Add, null) })
                    DropdownMenuItem({ Text("À venir") }, { menu = false; pile.aller(Ecran.AVenir) }, leadingIcon = { Icon(Icons.Filled.Schedule, null) })
                    if (p?.admin == true) DropdownMenuItem({ Text("Tableau de bord") }, { menu = false; pile.aller(Ecran.Tableau) }, leadingIcon = { Icon(Icons.Filled.Insights, null) })
                    if (p != null) DropdownMenuItem({ Text("Photo de profil") }, { menu = false; pile.aller(Ecran.Avatar(p)) }, leadingIcon = { Icon(Icons.Filled.Face, null) })
                    DropdownMenuItem({ Text("Changer de profil") }, {
                        menu = false
                        portee.launch {
                            fr.pdfl.mobile.data.Alertes.desinscrire(ctx)      // plus de notifications de ce profil sur ce téléphone
                            App.serveur.jetonProfil = ""; App.serveur.profil = null; Cache.vider(); pile.remplacerTout(Ecran.Profils)
                        }
                    }, leadingIcon = { Icon(Icons.Filled.SwitchAccount, null) })
                }
            }
        },
    )
}

@Composable
private fun Cloche(ouvrir: () -> Unit) {
    val n = CentreNotifications.liste.value.count { !it.lu }
    IconButton(ouvrir) {
        BadgedBox(badge = { if (n > 0) Badge(containerColor = Color(0xFFDB2777), contentColor = Color.White) { Text(if (n > 9) "9+" else "$n", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold) } }) {
            Icon(if (n > 0) Icons.Filled.Notifications else Icons.Outlined.Notifications, "Notifications", tint = Color.White)
        }
    }
}

@Composable
private fun FeuilleNotifications(pile: Pile, fermer: () -> Unit) {
    val portee = rememberCoroutineScope()
    ModalBottomSheet(fermer, containerColor = Color(0xFF1A1A1D)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Notifications", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton({ portee.launch { CentreNotifications.toutLu(App.bib) } }) { Text("Tout lu") }
        }
        val l = CentreNotifications.liste.value
        if (l.isEmpty()) Text("Aucune notification.", color = Couleurs.gris, modifier = Modifier.padding(20.dp))
        LazyColumn(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            items(l, key = { it.n }) { x -> LigneNotification(x) {
                portee.launch { CentreNotifications.lu(App.bib, x.n) }
                fermer()
                when (x.cible ?: if (x.type == "demande") "telechargements" else "fiche") {
                    "telechargements" -> { MemoireOnglet.onglet.value = Onglet.TELECHARGEMENTS; while (pile.actuel != Ecran.Principal && pile.retour()) Unit }
                    "avenir" -> pile.aller(Ecran.AVenir)
                    else -> x.id?.let { pile.aller(Ecran.Fiche(it)) }
                }
            } }
        }
    }
}

@Composable
private fun LigneNotification(x: Notification, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (x.lu) Color.Transparent else Couleurs.rose))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(x.texte, color = if (x.lu) Couleurs.gris else Color.White, fontSize = 15.sp)
            Text(CentreNotifications.quand(x.date), color = Couleurs.grisFonce, fontSize = 12.sp)
        }
    }
}

// ---------------- Accueil / Découvrir : vedettes, rangées, puis « Dernières sorties » en grille sans fin ----------------
@Composable
fun PageRangees(pile: Pile, cle: String, charger: suspend () -> Accueil) {
    var page by remember(cle) { mutableStateOf(Cache.pages[cle]) }
    var erreur by remember(cle) { mutableStateOf("") }
    var rafraichit by remember(cle) { mutableStateOf(false) }
    var tour by remember(cle) { mutableIntStateOf(0) }
    LaunchedEffect(cle, tour) {
        if (tour == 0 && page != null && System.currentTimeMillis() - (Cache.dates[cle] ?: 0) < 2 * 60_000) return@LaunchedEffect
        runCatching { charger() }
            .onSuccess { a -> val neuf = rafraichit && cle == "accueil"      // tiré vers le bas : d'autres films
                val b = if (neuf) a.copy(rangees = a.rangees.filter { it.elements.isNotEmpty() || it.classement != null })
                    else a.copy(vedette = page?.vedette?.takeIf { it.isNotEmpty() } ?: a.vedette, rangees = fr.pdfl.tv.data.stabiliser(page?.rangees ?: emptyList(), a.rangees.filter { it.elements.isNotEmpty() || it.classement != null })); Cache.pages[cle] = b; Cache.dates[cle] = System.currentTimeMillis(); page = b; erreur = "" }
            .onFailure { if (page == null) erreur = it.message ?: "erreur" }
        rafraichit = false
    }
    // téléchargements en cours : avancement relu toutes les 10 s
    val enCours = page?.rangees?.any { r -> r.elements.any { it.telechargement != null } } == true
    LaunchedEffect(enCours) { while (enCours) { delay(10_000); runCatching { charger() }.onSuccess { a -> page = a.copy(rangees = fr.pdfl.tv.data.stabiliser(page?.rangees ?: emptyList(), a.rangees.filter { it.elements.isNotEmpty() || it.classement != null })); Cache.pages[cle] = page!! } } }

    val a = page
    if (a == null) { Chargement(erreur) { tour++ }; return }
    val normales = a.rangees.filter { it.suite == null }
    val grille = a.rangees.firstOrNull { it.suite != null }
    // suite sans fin (paquets de 40)
    var suite by remember(cle) { mutableStateOf(Cache.suites[cle] ?: grille?.elements ?: emptyList()) }
    LaunchedEffect(grille) { if (grille != null && suite.isEmpty()) suite = grille.elements }
    var finie by remember(cle) { mutableStateOf(false) }
    var charge by remember(cle) { mutableStateOf(false) }
    val etat = rememberLazyGridState()
    val ouvrir: (Vignette) -> Unit = { pile.fiche(it) }
    PullToRefreshBox(rafraichit, { rafraichit = true; if (cle == "accueil") fr.pdfl.tv.data.Graine.nouvelle(); tour++ }) {
        LazyVerticalGrid(GridCells.Adaptive(160.dp), Modifier.fillMaxSize(), etat, contentPadding = PaddingValues(bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (a.vedette.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }, key = "vedette") { Vedettes(a.vedette, ouvrir) }
            normales.forEachIndexed { i, r ->
                item(span = { GridItemSpan(maxLineSpan) }, key = "r$i-${r.titre}") { if (r.style == "saisons") RangeeSaisons(r.elements) { v -> if (!v.liste) { pile.retour(); pile.aller(Ecran.Fiche(v.id)) } }
                    else if (r.style == "personnes") RangeePersonnes(r.titre, r.elements)
                    else if (r.style == "classement") r.classement?.let { c ->
                        fr.pdfl.tv.sport.TableauClassement(c, { url, m -> AsyncImage(url, null, contentScale = ContentScale.Fit, modifier = m) }, tele = false, marge = 16.dp)
                    }
                    else Rangee(r.titre, r.elements, ouvrir = ouvrir) }
            }
            if (grille != null) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "titre-grille") { TitreSection(grille.titre) }
                itemsIndexed(suite, key = { _, v -> "g-" + v.id }) { i, v ->
                    Carte(v, Modifier.padding(horizontal = 8.dp)) { ouvrir(v) }
                    // près de la fin : paquet suivant
                    if (i >= suite.size - 12 && !finie && !charge) LaunchedEffect(suite.size) {
                        charge = true
                        runCatching { App.bib.suiteDecouvrir(grille.suite!!, suite.size) }
                            .onSuccess { n -> val vus = suite.map { it.id }.toSet(); val neuf = n.filter { it.id !in vus }; if (neuf.isEmpty()) finie = true else { suite = suite + neuf; Cache.suites[cle] = suite } }
                            .onFailure { finie = true }
                        charge = false
                    }
                }
            }
        }
    }
}

/** Vedettes : grandes images qu'on fait glisser, avec « Lecture » / « Infos ». */
@Composable
private fun Vedettes(l: List<Vignette>, ouvrir: (Vignette) -> Unit) {
    val etat = rememberPagerState { l.size }
    val ctx = LocalContext.current
    Column {
        HorizontalPager(etat, Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp), pageSpacing = 10.dp) { i ->
            val v = l[i]
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 10f).clip(RoundedCornerShape(10.dp)).background(Couleurs.carte).clickable { ouvrir(v) }) {
                AsyncImage(v.fondGrand ?: v.fond, v.titre, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color(0xEE000000))))
                Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
                    if (v.logo != null) AsyncImage(v.logo, v.titre, contentScale = ContentScale.Fit, alignment = Alignment.BottomStart, modifier = Modifier.height(54.dp).fillMaxWidth(0.6f))
                    else Text(v.titre, fontSize = 22.sp, fontWeight = FontWeight.Black, color = Color.White, maxLines = 2)
                    Text(listOfNotNull(v.annee?.toString(), v.genres.take(2).joinToString(" · ").ifEmpty { null }).joinToString("  ·  "),
                        color = Couleurs.gris, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                    if (!v.absent && !v.estSaga && !v.estSerie) Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button({ fr.pdfl.mobile.player.lancer(ctx, listOf(v.id), debut = if (v.progression > 0f && !v.vu) -1L else 0L) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black), contentPadding = PaddingValues(horizontal = 16.dp),
                            modifier = Modifier.height(36.dp)) {
                            Icon(Icons.Filled.PlayArrow, null, Modifier.size(20.dp)); Text(if (v.progression > 0f && !v.vu) "Reprendre" else "Lecture", fontWeight = FontWeight.Bold)
                        }
                        FilledTonalButton({ ouvrir(v) }, Modifier.height(36.dp), contentPadding = PaddingValues(horizontal = 14.dp)) {
                            Icon(Icons.Outlined.Info, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Infos")
                        }
                    }
                }
            }
        }
        if (l.size > 1) Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.Center) {
            repeat(l.size) { i -> Box(Modifier.padding(3.dp).size(if (etat.currentPage == i) 8.dp else 6.dp).clip(CircleShape)
                .background(if (etat.currentPage == i) Couleurs.rose else Color(0x55FFFFFF))) }
        }
    }
}

@Composable
fun Chargement(erreur: String, reessayer: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (erreur.isEmpty()) CircularProgressIndicator()
        else Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            Text("Impossible de charger : $erreur", color = Couleurs.gris, textAlign = TextAlign.Center)
            TextButton(reessayer) { Text("Réessayer") }
        }
    }
}

// ---------------- grilles : Films, Séries, Ma liste, À venir ----------------
@Composable
fun Grille(pile: Pile, cle: String, vide: String = "Rien pour l'instant.", charger: suspend () -> List<Vignette>) {
    var l by remember(cle) { mutableStateOf(Cache.grilles[cle]) }
    var erreur by remember(cle) { mutableStateOf("") }
    var rafraichit by remember(cle) { mutableStateOf(false) }
    var tour by remember(cle) { mutableIntStateOf(0) }
    LaunchedEffect(cle, tour) {
        if (tour == 0 && l != null && System.currentTimeMillis() - (Cache.dates["g-$cle"] ?: 0) < 2 * 60_000) return@LaunchedEffect
        runCatching { charger() }.onSuccess { l = it; Cache.grilles[cle] = it; Cache.dates["g-$cle"] = System.currentTimeMillis(); erreur = "" }
            .onFailure { if (l == null) erreur = it.message ?: "erreur" }
        rafraichit = false
    }
    val x = l
    if (x == null) { Chargement(erreur) { tour++ }; return }
    PullToRefreshBox(rafraichit, { rafraichit = true; tour++ }) {
        if (x.isEmpty()) Text(vide, color = Couleurs.gris, modifier = Modifier.padding(24.dp))
        LazyVerticalGrid(GridCells.Adaptive(160.dp), Modifier.fillMaxSize(), rememberLazyGridState(), contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            itemsIndexed(x) { _, v -> Carte(v) { pile.fiche(v) } }
        }
    }
}

/** Écran à part avec un titre et une flèche retour (Ma liste, À venir). */
@Composable
fun EcranGrilleSimple(pile: Pile, titre: String, cle: String, charger: suspend () -> List<Vignette>) {
    Scaffold(containerColor = Couleurs.fond, topBar = { BarreRetour(pile, titre) }) { m ->
        Box(Modifier.padding(m)) { Grille(pile, cle, if (cle == "avenir") "Aucun film attendu. Sur une fiche pas encore sortie : « Télécharger dès que disponible »." else "Ta liste est vide.", charger) }
    }
}

/** Page d'une ligue (une jaquette de l'onglet Sports) : ses vidéos sur le NAS, puis toutes celles de C411. */
@Composable
fun EcranLigue(pile: Pile, id: String) {
    Scaffold(containerColor = Couleurs.fond, topBar = { BarreRetour(pile, "Sports") }) { m ->
        Box(Modifier.padding(m)) { PageRangees(pile, "ligue:$id") { App.bib.ligue(id) } }
    }
}

@Composable
fun BarreRetour(pile: Pile, titre: String, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(title = { Text(titre, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = { IconButton({ pile.retour() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") } },
        actions = actions, colors = TopAppBarDefaults.topAppBarColors(containerColor = Couleurs.fond))
}

// ---------------- recherche (NAS puis catalogue TMDb) ----------------
@Composable
fun EcranRecherche(pile: Pile) {
    var texte by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var res by remember { mutableStateOf<List<Vignette>?>(null) }
    LaunchedEffect(texte) {
        if (texte.trim().length < 2) { res = null; return@LaunchedEffect }
        delay(400)
        res = runCatching { App.bib.rechercheTout(texte.trim()) }.getOrDefault(emptyList())
    }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ pile.retour() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") }
            OutlinedTextField(texte, { texte = it }, Modifier.weight(1f).focusRequester(focus), placeholder = { Text("Film, série, acteur…") }, singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = { if (texte.isNotEmpty()) IconButton({ texte = "" }) { Icon(Icons.Filled.Close, "Effacer") } })
        }
        val r = res
        when {
            r == null -> Text("Tape au moins 2 lettres. Les titres absents du NAS (catalogue) s'affichent après.", color = Couleurs.gris, fontSize = 14.sp, modifier = Modifier.padding(20.dp))
            r.isEmpty() -> Text("Aucun résultat.", color = Couleurs.gris, modifier = Modifier.padding(20.dp))
            else -> LazyVerticalGrid(GridCells.Adaptive(160.dp), Modifier.fillMaxSize().imePadding(), contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                itemsIndexed(r) { _, v -> Carte(v) { pile.fiche(v) } }
            }
        }
    }
    LaunchedEffect(Unit) { delay(200); runCatching { focus.requestFocus() } }
}

// ---------------- direct (Dispatcharr) ----------------
@Composable
private fun EcranDirect() {
    val ctx = LocalContext.current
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

    val liste = chaines
    when {
        erreur.isNotEmpty() -> Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Impossible de charger Dispatcharr (${Direct.urlActive(App.serveur)}) : $erreur", color = Color.White, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            Button(onClick = { essai++ }, colors = ButtonDefaults.buttonColors(containerColor = Couleurs.rose)) { Text("Réessayer") }
        }
        liste == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Couleurs.rose)
        }
        affiches.isEmpty() -> Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Aucune chaîne dans cette catégorie.", color = Color.White)
            Spacer(Modifier.height(16.dp))
            Button(onClick = { categorieActive = "Tout" }, colors = ButtonDefaults.buttonColors(containerColor = Couleurs.rose)) { Text("Voir tout") }
        }
        else -> Column(Modifier.fillMaxSize()) {
            androidx.compose.foundation.lazy.LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(categories, key = { it }) { cat ->
                    val actif = cat == categorieActive
                    FilterChip(
                        selected = actif,
                        onClick = { categorieActive = cat },
                        label = { Text(cat, fontSize = 12.sp, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Couleurs.rose,
                            selectedLabelColor = Color.White,
                            containerColor = Color(0xFF1C1C20),
                            labelColor = Couleurs.gris,
                        ),
                    )
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(affiches, key = { _, c -> "${c.numero}-${c.id}" }) { _, c ->
                    Column(
                        Modifier.clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF18181B))
                            .clickable {
                                ctx.startActivity(android.content.Intent(ctx, fr.pdfl.mobile.player.LecteurActivity::class.java).apply {
                                    putExtra("direct_url", c.url)
                                    putExtra("direct_titre", c.nom)
                                    putExtra("direct_groupe", c.groupe)
                                })
                            }
                            .padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (c.logo != null) {
                            AsyncImage(c.logo, c.nom, contentScale = ContentScale.Fit, modifier = Modifier.height(48.dp).fillMaxWidth())
                        } else {
                            Box(Modifier.height(48.dp), contentAlignment = Alignment.Center) {
                                Text("${c.numero}", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Couleurs.violet)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("${c.numero}. ${c.nom}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(c.categorie, color = Couleurs.gris, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
