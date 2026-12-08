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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tv
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import fr.pdfl.tv.data.Badges
import fr.pdfl.tv.data.Element
import kotlinx.coroutines.delay

/** Données de l'accueil gardées en mémoire (retour instantané depuis une fiche). */
object CacheAccueil {
    var rangees: List<Pair<String, List<Element>>> = emptyList()
    var date = 0L
}

@Composable
fun EcranPrincipal(pile: Pile, ongletDepart: Onglet) {
    var onglet by remember { mutableStateOf(ongletDepart) }
    var menuOuvert by remember { mutableStateOf(false) }
    val ouvrir: (Element) -> Unit = { e -> pile.aller(Ecran.Fiche(e.Id)) }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().padding(start = 72.dp)) {
            when (onglet) {
                Onglet.ACCUEIL -> Accueil(ouvrir)
                Onglet.FILMS -> Grille("Films", { App.bib.tous("Movie") }, ouvrir)
                Onglet.SERIES -> Grille("Séries", { App.bib.tous("Series") }, ouvrir)
                Onglet.MA_LISTE -> Grille("Ma liste", { App.bib.maListe() }, ouvrir)
                Onglet.RECHERCHE -> Recherche(ouvrir)
            }
        }
        Menu(onglet, menuOuvert, { menuOuvert = it }, { onglet = it }, { pile.remplacerTout(Ecran.Profils) })
    }
}

// ---------------- menu de gauche (comme Netflix : icônes, s'ouvre avec les noms quand on y va) ----------------
@Composable
private fun Menu(actuel: Onglet, ouvert: Boolean, ouvrirMenu: (Boolean) -> Unit, choisir: (Onglet) -> Unit, profils: () -> Unit) {
    val largeur by animateDpAsState(if (ouvert) 260.dp else 72.dp, label = "menu")
    val nom = App.serveur.profilsConnus[App.serveur.utilisateurId] ?: ""
    Box(
        Modifier.fillMaxHeight().width(largeur)
            .background(if (ouvert) Brush.horizontalGradient(listOf(Color(0xF2000000), Color(0xCC000000), Color.Transparent)) else Brush.horizontalGradient(listOf(Color(0xCC000000), Color.Transparent)))
            .onFocusChanged { ouvrirMenu(it.hasFocus) }
            .focusGroup(),
    ) {
        Column(Modifier.fillMaxHeight().padding(vertical = 28.dp), verticalArrangement = Arrangement.Center) {
            ElementMenu(Icons.Filled.Search, "Recherche", actuel == Onglet.RECHERCHE, ouvert) { choisir(Onglet.RECHERCHE) }
            ElementMenu(Icons.Filled.Home, "Accueil", actuel == Onglet.ACCUEIL, ouvert) { choisir(Onglet.ACCUEIL) }
            ElementMenu(Icons.Filled.Tv, "Séries", actuel == Onglet.SERIES, ouvert) { choisir(Onglet.SERIES) }
            ElementMenu(Icons.Filled.Movie, "Films", actuel == Onglet.FILMS, ouvert) { choisir(Onglet.FILMS) }
            ElementMenu(Icons.Filled.Add, "Ma liste", actuel == Onglet.MA_LISTE, ouvert) { choisir(Onglet.MA_LISTE) }
            Spacer(Modifier.height(30.dp))
            ElementMenu(null, if (nom.isNotEmpty()) "$nom · changer de profil" else "Changer de profil", false, ouvert, lettre = nom.take(1).uppercase()) { profils() }
        }
    }
}

@Composable
private fun ElementMenu(icone: ImageVector?, texte: String, actif: Boolean, ouvert: Boolean, lettre: String = "", onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focus by source.collectIsFocusedAsState()
    Row(
        Modifier.padding(vertical = 4.dp, horizontal = 10.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (focus) Color.White else Color.Transparent)
            .clickable(interactionSource = source, indication = null) { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val c = when { focus -> Color.Black; actif -> Color.White; else -> Couleurs.grisFonce }
        if (icone != null) Icon(icone, texte, tint = c, modifier = Modifier.size(26.dp))
        else Box(Modifier.size(26.dp).clip(RoundedCornerShape(4.dp)).background(Couleurs.rouge), contentAlignment = Alignment.Center) {
            Text(lettre.ifEmpty { "?" }, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        if (ouvert) {
            Spacer(Modifier.width(16.dp))
            Text(texte, color = c, fontSize = 18.sp, fontWeight = if (actif || focus) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
        }
        if (actif && !ouvert) Box(Modifier.padding(start = 4.dp).size(4.dp).clip(RoundedCornerShape(50)).background(Couleurs.rouge))
    }
}

// ---------------- accueil : grande zone du haut = film sélectionné, rangées en dessous ----------------
@Composable
private fun Accueil(ouvrir: (Element) -> Unit) {
    var rangees by remember { mutableStateOf(CacheAccueil.rangees) }
    var choisi by remember { mutableStateOf<Element?>(rangees.firstOrNull()?.second?.firstOrNull()) }
    var bandeAnnonce by remember { mutableStateOf<String?>(null) }
    val premier = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (rangees.isNotEmpty() && System.currentTimeMillis() - CacheAccueil.date < 5 * 60_000) return@LaunchedEffect
        val b = App.bib
        val l = mutableListOf<Pair<String, List<Element>>>()
        suspend fun ajouter(t: String, f: suspend () -> List<Element>) { runCatching { f() }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { l += t to it } }
        ajouter("Continuer à regarder") { b.reprendre() }
        ajouter("À suivre") { b.aSuivre() }
        ajouter("Ma liste") { b.maListe() }
        ajouter("Ajouts récents") { b.ajoutsRecents() }
        ajouter("Sagas") { b.sagas() }
        for (g in listOf("Action", "Animation", "Comédie", "Science-Fiction", "Aventure", "Fantastique", "Familial", "Drame", "Thriller")) ajouter(g) { b.parGenre(g) }
        ajouter("Au hasard pour toi") { b.auHasard() }
        CacheAccueil.rangees = l; CacheAccueil.date = System.currentTimeMillis()
        rangees = l
        if (choisi == null) choisi = l.firstOrNull()?.second?.firstOrNull()
    }
    LaunchedEffect(rangees.isNotEmpty()) { if (rangees.isNotEmpty()) { delay(200); runCatching { premier.requestFocus() } } }
    // bande-annonce : après 2,5 s sur la même vignette (comme Netflix)
    LaunchedEffect(choisi?.Id) {
        bandeAnnonce = null
        val e = choisi ?: return@LaunchedEffect
        delay(2500)
        bandeAnnonce = youtube(e)
    }

    Box(Modifier.fillMaxSize()) {
        // fond : image du film sélectionné en haut à droite, fondue dans le noir
        Crossfade(choisi, label = "fond", modifier = Modifier.fillMaxWidth().fillMaxHeight(0.72f).align(Alignment.TopEnd)) { e ->
            if (e != null) Box(Modifier.fillMaxSize()) {
                AsyncImage(fondDe(e, 1920), null, contentScale = ContentScale.Crop, alignment = Alignment.TopEnd,
                    modifier = Modifier.fillMaxWidth(0.75f).fillMaxHeight().align(Alignment.TopEnd))
            }
        }
        val yt = bandeAnnonce
        AnimatedVisibility(yt != null, enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.fillMaxWidth(0.75f).fillMaxHeight(0.72f).align(Alignment.TopEnd)) {
            if (yt != null) BandeAnnonceFond(yt)
        }
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Couleurs.fond, 0.3f to Couleurs.fond.copy(alpha = 0.92f), 0.55f to Color.Transparent)))
        Box(Modifier.fillMaxWidth().fillMaxHeight(0.72f).background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Couleurs.fond)))

        Column(Modifier.fillMaxSize()) {
            // infos du film sélectionné
            Box(Modifier.fillMaxWidth().fillMaxHeight(0.46f).padding(start = 48.dp, top = 40.dp)) {
                choisi?.let { InfosEnTete(it) }
            }
            DefilementNetflix(0.02f) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 200.dp)) {
                    items(rangees, key = { it.first }) { (titre, l) ->
                        Rangee(titre, l, auFocus = { choisi = it }, focusPremier = if (titre == rangees.first().first) premier else null, onClick = ouvrir)
                    }
                }
            }
        }
        if (rangees.isEmpty()) Text("Chargement…", color = Couleurs.gris, modifier = Modifier.align(Alignment.Center))
    }
}

/** Logo (ou titre), infos et résumé du film sélectionné, en haut de l'accueil. */
@Composable
fun InfosEnTete(e: Element) {
    Column(Modifier.fillMaxWidth(0.45f)) {
        val logo = logoDe(e)
        if (logo != null) AsyncImage(logo, e.Name, contentScale = ContentScale.Fit, alignment = Alignment.BottomStart,
            modifier = Modifier.height(110.dp).fillMaxWidth(0.8f))
        else Text(e.SeriesName ?: e.Name, fontSize = 40.sp, fontWeight = FontWeight.Black, color = Color.White, maxLines = 2)
        Spacer(Modifier.height(12.dp))
        LigneMeta(e)
        Spacer(Modifier.height(8.dp))
        val b = remember(e.Id) { Badges.de(e) }
        if (b.isNotEmpty()) LigneBadges(b)
        Spacer(Modifier.height(10.dp))
        Text(e.Overview ?: "", color = Color(0xFFE5E5E5), fontSize = 15.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, lineHeight = 21.sp)
    }
}

@Composable
fun LigneMeta(e: Element) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val note = e.CommunityRating
        if (note != null) Text("${(note * 10).toInt()} % de recommandation", color = Couleurs.vert, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        val an = e.ProductionYear?.toString() ?: ""
        if (an.isNotEmpty()) Text(an, color = Couleurs.gris, fontSize = 15.sp)
        val age = (e.OfficialRating ?: "").replace(Regex("^[A-Z]{2}-"), "").let { if (Regex("^\\d+$").matches(it)) "$it+" else it }
        if (age.isNotEmpty()) Text(age, color = Color.White, fontSize = 13.sp, modifier = Modifier.background(Color(0x33FFFFFF), RoundedCornerShape(3.dp)).padding(horizontal = 6.dp, vertical = 1.dp))
        val d = when {
            e.estSaga -> (e.ChildCount ?: 0).let { if (it > 0) "$it films" else "" }
            e.estSerie -> (e.ChildCount ?: 0).let { if (it > 0) "$it saison${if (it > 1) "s" else ""}" else "" }
            else -> duree(e.RunTimeTicks)
        }
        if (d.isNotEmpty()) Text(d, color = Couleurs.gris, fontSize = 15.sp)
        if (e.Genres.isNotEmpty()) Text(e.Genres.take(3).joinToString(" · "), color = Couleurs.gris, fontSize = 15.sp, maxLines = 1)
    }
}

fun youtube(e: Element): String? = e.RemoteTrailers.mapNotNull { t ->
    val id = Regex("(?:youtu\\.be/|v=|embed/)([\\w-]{11})").find(t.Url ?: "")?.groupValues?.get(1) ?: return@mapNotNull null
    val n = t.Name ?: ""
    var note = 0
    if (Regex("bande[- ]?annonce|\\bba\\b|trailer", RegexOption.IGNORE_CASE).containsMatchIn(n)) note += 4
    if (Regex("\\bvf\\b|vff|fran[cç]ais|bande[- ]?annonce", RegexOption.IGNORE_CASE).containsMatchIn(n)) note += 2
    if (Regex("teaser", RegexOption.IGNORE_CASE).containsMatchIn(n)) note -= 2
    if (Regex("ice\\b|immersi|imax|dolby|4dx|screenx|featurette|making|behind|clip|extrait|spot|interview|promo", RegexOption.IGNORE_CASE).containsMatchIn(n)) note -= 6
    id to note
}.maxByOrNull { it.second }?.first

// ---------------- grilles : Films, Séries, Ma liste ----------------
@Composable
private fun Grille(titre: String, charger: suspend () -> List<Element>, ouvrir: (Element) -> Unit) {
    var l by remember(titre) { mutableStateOf<List<Element>?>(null) }
    LaunchedEffect(titre) { l = runCatching { charger() }.getOrDefault(emptyList()) }
    Column(Modifier.fillMaxSize().padding(top = 28.dp)) {
        Text(titre, fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(start = 48.dp, bottom = 8.dp))
        val liste = l
        when {
            liste == null -> Text("Chargement…", color = Couleurs.gris, modifier = Modifier.padding(48.dp))
            liste.isEmpty() -> Text("Rien ici pour l'instant.", color = Couleurs.gris, modifier = Modifier.padding(48.dp))
            else -> DefilementNetflix(0.1f) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(5),
                    contentPadding = PaddingValues(horizontal = 48.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(22.dp),
                ) {
                    items(liste, key = { it.Id }) { e -> Carte(e, largeur = 300, onClick = ouvrir) }
                }
            }
        }
    }
}

// ---------------- recherche ----------------
@Composable
private fun Recherche(ouvrir: (Element) -> Unit) {
    var texte by remember { mutableStateOf("") }
    var res by remember { mutableStateOf<List<Element>>(emptyList()) }
    val fr = remember { FocusRequester() }
    LaunchedEffect(texte) {
        if (texte.trim().length < 2) { res = emptyList(); return@LaunchedEffect }
        delay(350)
        res = runCatching { App.bib.recherche(texte.trim()) }.getOrDefault(emptyList())
    }
    Column(Modifier.fillMaxSize().padding(top = 32.dp)) {
        Row(Modifier.padding(start = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            ChampTexte(texte, { texte = it }, modifier = Modifier.focusRequester(fr))
            Spacer(Modifier.width(16.dp))
            Text(if (res.isNotEmpty()) "${res.size} résultat${if (res.size > 1) "s" else ""}" else "Titres, sagas, séries…", color = Couleurs.gris)
        }
        Spacer(Modifier.height(16.dp))
        DefilementNetflix(0.1f) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(5),
                contentPadding = PaddingValues(horizontal = 48.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp),
            ) { items(res, key = { it.Id }) { e -> Carte(e, largeur = 300, onClick = ouvrir) } }
        }
    }
    LaunchedEffect(Unit) { delay(150); runCatching { fr.requestFocus() } }
}
