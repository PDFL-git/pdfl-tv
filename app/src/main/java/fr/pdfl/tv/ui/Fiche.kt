package fr.pdfl.tv.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import fr.pdfl.tv.App
import fr.pdfl.tv.data.texteTelechargement
import fr.pdfl.tv.data.tailleLisible
import fr.pdfl.tv.data.Episode
import fr.pdfl.tv.data.Fiche
import fr.pdfl.tv.data.Suivant
import fr.pdfl.tv.data.Vignette
import fr.pdfl.tv.data.Piste
import fr.pdfl.tv.data.Pistes
import fr.pdfl.tv.player.LecteurActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Lance le lecteur. ids = films ou épisodes à enchaîner ; debut en secondes. */
fun lancer(ctx: Context, ids: List<String>, version: String? = null, audio: Int? = null, sous: Int? = null, debut: Long = 0L) {
    memoriserEcrans()
    ctx.startActivity(Intent(ctx, LecteurActivity::class.java).apply {
        putStringArrayListExtra("ids", ArrayList(ids))
        if (version != null) putExtra("version", version)
        if (audio != null) putExtra("audio", audio)
        if (sous != null) putExtra("sous", sous)
        putExtra("debut", debut)
    })
}

/** Reprise : 5 secondes avant l'endroit où on s'est arrêté (comme la fiche web). */
private fun reprise(position: Int) = (position - 5L).coerceAtLeast(0L)

private fun nomSaga(n: String) = n.replace(Regex("\\s*[-–—:]\\s*saga\\b.*$", RegexOption.IGNORE_CASE), "")

@Composable
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
fun EcranFiche(pile: Pile, id: String) {
    val ctx = LocalContext.current
    val portee = rememberCoroutineScope()
    var f by remember(id) { mutableStateOf<Fiche?>(null) }
    var erreur by remember(id) { mutableStateOf("") }
    var similaires by remember(id) { mutableStateOf<List<Vignette>>(emptyList()) }
    var saison by remember(id) { mutableStateOf<Int?>(null) }
    var episodes by remember(id) { mutableStateOf<List<Episode>>(emptyList()) }
    var bandeAnnonce by remember(id) { mutableStateOf<String?>(null) }
    var plein by remember(id) { mutableStateOf(false) }   // bande-annonce en grand, avec le son
    var rafraichir by remember(id) { mutableStateOf(0) }
    val fLire = remember { FocusRequester() }
    // sport : résultat (caché jusqu'au clic) et compositions
    var detailsSport by remember(id) { mutableStateOf<fr.pdfl.tv.data.DetailsSport?>(null) }
    val revele = remember(id) { mutableStateOf(false) }

    // choix de version / pistes (films) : mémorisés sur le serveur, pour ce profil
    var version by remember(id) { mutableStateOf<String?>(null) }
    var audio by remember(id) { mutableStateOf<Int?>(null) }
    var sous by remember(id) { mutableStateOf<Int?>(null) }      // -1 = aucun, null = règle de la maison
    var choix by remember { mutableStateOf<String?>(null) }      // "version", "audio", "sous" : fenêtre ouverte

    LaunchedEffect(id, rafraichir) {
        runCatching { App.bib.fiche(id) }
            .onSuccess { x ->
                if (f == null) { version = x.choix.version; audio = x.choix.audio; sous = x.choix.sous }
                f = x
                if (x.estSerie && saison == null) saison = x.suivant?.saison ?: x.saisons.firstOrNull { it.numero > 0 }?.numero ?: x.saisons.firstOrNull()?.numero
            }
            .onFailure { if (f == null) erreur = it.message ?: "erreur" }
        if (rafraichir == 0) similaires = runCatching { App.bib.similaires(id) }.getOrDefault(emptyList())
    }
    LaunchedEffect(saison, rafraichir) {
        val n = saison ?: return@LaunchedEffect
        episodes = runCatching { App.bib.episodes(id, n) }.getOrDefault(emptyList())
    }
    val liste = androidx.compose.foundation.lazy.rememberLazyListState()
    // en arrivant sur une rangée par ↑ / ↓ : toujours son 1er élément (Lecture, 1re piste, 1re personne…)
    val fPiste = remember { FocusRequester() }
    val fActeur = remember { FocusRequester() }
    val fSaison = remember { FocusRequester() }
    val fEpisode = remember { FocusRequester() }
    val etatActeurs = androidx.compose.foundation.lazy.rememberLazyListState()
    // boutons et pistes : la fiche reste tout en haut (titre, notes, bande-annonce derrière) ; plus bas (distribution…) elle défile
    var enHautFige by remember { mutableStateOf(false) }
    var infoAbsent by remember { mutableStateOf(false) }
    fun Modifier.enHaut() = this.onFocusChanged { f ->
        enHautFige = f.hasFocus      // quitter les boutons / pistes (vers la distribution…) : la fiche peut de nouveau défiler
        // (un peu après : sinon le défilement automatique vers le bouton sélectionné annulait la remontée, et la fiche restait coupée en haut)
        if (f.hasFocus && (liste.firstVisibleItemIndex != 0 || liste.firstVisibleItemScrollOffset != 0)) portee.launch {
            delay(180); if (liste.firstVisibleItemIndex != 0 || liste.firstVisibleItemScrollOffset != 0) liste.animateScrollToItem(0)
        }
    }
    // focus sur « Lecture » ; si le bouton n'est pas encore à l'écran (fiche longue), on descend jusqu'à lui d'abord
    LaunchedEffect(f?.id) {
        if (f == null) return@LaunchedEffect
        // plusieurs essais (le bouton peut mettre un peu de temps à apparaître), puis on remonte en haut de la fiche :
        // titre, notes et bande-annonce visibles, le focus reste sur « Lecture »
        var ok = false
        repeat(10) { if (!ok) { delay(150); ok = runCatching { fLire.requestFocus() }.isSuccess } }
        if (!ok) { runCatching { liste.scrollToItem(1) }; delay(100); runCatching { fLire.requestFocus() } }
        delay(50); runCatching { liste.scrollToItem(0) }
    }
    LaunchedEffect(f?.id) {
        val x = f ?: return@LaunchedEffect
        if (!(x.estFilm || x.estSerie) || x.estSaga || x.sport != null) return@LaunchedEffect      // bande-annonce en fond : films et séries (sagas, sport : image seule)
        delay(3000)
        bandeAnnonce = x.bandeAnnonce ?: x.bandesAnnonces.firstOrNull()?.yt
    }
    LaunchedEffect(id, f?.sport != null) { if (f?.sport != null) runCatching { App.bib.detailsSport(id) }.onSuccess { detailsSport = it } }
    // retour du lecteur : la position et « vu » ont changé
    androidx.lifecycle.compose.LifecycleResumeEffect(id) {
        if (f != null) rafraichir++
        onPauseOrDispose { }
    }
    val agir: (suspend () -> Fiche) -> Unit = { action -> portee.launch { runCatching { action() }.onSuccess { f = it } } }
    // téléchargement (administrateur) : suivi toutes les 3 s tant qu'il est en cours
    var releases by remember(id) { mutableStateOf<List<fr.pdfl.tv.data.Release>?>(null) }
    var messageTel by remember(id) { mutableStateOf("") }
    // titre absent : y a-t-il des versions sur C411 ? sinon date de sortie prévue et « Télécharger dès que disponible »
    var dispo by remember(id) { mutableStateOf<fr.pdfl.tv.data.Disponibilite?>(null) }
    var relireDispo by remember(id) { mutableStateOf(0) }
    LaunchedEffect(id, f?.telechargeable, relireDispo) {
        if (f?.telechargeable == true) runCatching { App.bib.disponibilite(id) }.onSuccess { dispo = it }.onFailure { messageTel = it.message ?: "erreur" }
    }
    // le bouton « Recherche sur C411… » (sélectionné) est remplacé par Télécharger / Pas encore disponible :
    // on remet la sélection sur le nouveau bouton (sinon elle partait dans le menu de gauche, qui s'ouvrait)
    LaunchedEffect(dispo) { if (dispo != null) { delay(120); runCatching { fLire.requestFocus() } } }
    LaunchedEffect(f?.telechargement?.actif) { while (f?.telechargement?.actif == true) { delay(3000); rafraichir++ } }
    // série : saisons en téléchargement → fiche relue toutes les 5 s
    val serieEnCours = f?.serieDl?.saisons?.any { it.etat == "en cours" } == true
    LaunchedEffect(serieEnCours) { while (f?.serieDl?.saisons?.any { it.etat == "en cours" } == true) { delay(5000); rafraichir++ } }
    // série (administrateur) : toute la série (suivie) ou une saison
    val telechargerSerie: (Int?) -> Unit = { n ->
        messageTel = "Recherche sur C411…"
        portee.launch {
            runCatching { App.bib.telechargerSerie(id, n) }
                .onSuccess { messageTel = if (n == null) "Série suivie : ce qui manque se télécharge, puis chaque nouvel épisode dès sa sortie sur C411." else ""; rafraichir++ }
                .onFailure { messageTel = it.message ?: "erreur" }
        }
    }
    LaunchedEffect(f?.absent) { if (f?.absent == false && rafraichir > 0) { delay(300); runCatching { fLire.requestFocus() } } }
    // Télécharger → Annuler le téléchargement (et l'inverse) : le bouton qui avait la sélection disparaît ;
    // sans ça Android la donne au menu de gauche, qui s'ouvre
    // demande en attente : la fiche est relue toutes les 10 s (acceptée → téléchargement, refusée…)
    LaunchedEffect(f?.demande != null) { while (f?.demande != null) { delay(10_000); rafraichir++ } }
    val telActif = f?.telechargement?.actif
    LaunchedEffect(telActif) { if (f != null && rafraichir > 0) { delay(150); runCatching { fLire.requestFocus() } } }
    // administrateur : DL gratuits restants sur C411 (proposer « avec un DL gratuit »)
    var compte by remember(id) { mutableStateOf<fr.pdfl.tv.data.CompteC411?>(null) }
    LaunchedEffect(id, f?.telechargeable, rafraichir) { if (f?.telechargeable == true) runCatching { App.bib.compteC411() }.onSuccess { compte = it } }
    val telecharger: (String?, Boolean) -> Unit = { guid, gratuit ->
        messageTel = "Recherche sur C411…"
        portee.launch {
            runCatching { App.bib.telecharger(id, guid, gratuit) }
                .onSuccess { messageTel = ""; rafraichir++ }
                .onFailure { messageTel = it.message ?: "erreur" }
        }
    }

    val x = f
    var hEcran by remember { mutableStateOf(0f) }
    Box(Modifier.fillMaxSize().background(Color.Black).onSizeChanged { hEcran = it.height.toFloat() }) {
        if (x == null) {
            Text(if (erreur.isEmpty()) "Chargement…" else "Impossible d'ouvrir ce titre : $erreur", color = Couleurs.gris, modifier = Modifier.align(Alignment.Center))
            // pendant le chargement, la sélection reste ici (sinon elle partait dans le menu de gauche, qui s'ouvrait puis se refermait)
            val attente = remember { FocusRequester() }
            Box(Modifier.size(1.dp).focusRequester(attente).focusable())
            LaunchedEffect(Unit) { runCatching { attente.requestFocus() } }
            return@Box
        }
        // Où s'arrête le fond (image / bande-annonce) et où commence le noir :
        //  film : juste sous Audio / Sous-titres ; série : au-dessus de la Distribution (sinon de « Titres similaires ») ; saga : nulle part.
        // Calculé au dessin d'après la liste (pas de recomposition à chaque cran de défilement) ; le noir monte avec la page.
        val borne = when { x.estFilm && x.versions.isNotEmpty() -> "pistes"; x.sport != null -> "resultat"; x.casting.isNotEmpty() -> "distribution"; x.estSaga -> ""; else -> "similaires" }
        fun limiteDe(h: Float): Float {
            val infos = liste.layoutInfo
            val b = infos.visibleItemsInfo.firstOrNull { it.key == borne }
            return when {
                borne == "" -> h
                b != null -> (b.offset - infos.viewportStartOffset + (if (borne == "pistes") b.size else 0)).toFloat()
                borne == "pistes" -> if (liste.firstVisibleItemIndex > 0) 0f else h
                (borne == "distribution" || borne == "resultat") && infos.visibleItemsInfo.any { it.key == "similaires" } -> 0f       // déjà passée
                else -> h                                                                                    // encore plus bas
            }.coerceIn(0f, h)
        }
        // hauteur du fond = limite quand la fiche est tout en haut : la bande-annonce est recadrée pour finir là (pas coupée par le noir)
        var hauteurFond by remember(x.id, borne) { mutableStateOf(0f) }
        LaunchedEffect(x.id, borne, hEcran) {
            androidx.compose.runtime.snapshotFlow { if (hEcran > 0f && liste.firstVisibleItemIndex == 0 && liste.firstVisibleItemScrollOffset == 0) limiteDe(hEcran) else -1f }
                .collect { if (it > 0f) hauteurFond = it }
        }
        val densite = androidx.compose.ui.platform.LocalDensity.current
        // fond
        Box(Modifier.fillMaxWidth().then(if (hauteurFond > 0f) Modifier.height(with(densite) { hauteurFond.toDp() }) else Modifier.fillMaxHeight())
            .graphicsLayer { translationY = if (hauteurFond > 0f) (limiteDe(hEcran) - hauteurFond).coerceAtMost(0f) else 0f }) {
            val jaq = x.sport
            if (jaq != null && (x.fondGrand ?: x.fond) == null) fr.pdfl.tv.sport.JaquetteSport(jaq, Modifier.fillMaxSize())        // sport : jaquette de la ligue
            else AsyncImage(x.fondGrand ?: x.fond, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            val yt = bandeAnnonce
            if (yt != null && !plein) BandeAnnonceFond(yt, local = x.bandeAnnonceLocale && yt == x.bandeAnnonce)
        }
        // voile plus léger qu'avant (la bande-annonce se voit bien), seulement à gauche derrière le texte
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color.Black, 0.26f to Color.Black.copy(alpha = 0.85f), 0.5f to Color.Transparent)))
        // noir sous la limite (fondu de 70 dp au-dessus)
        Box(Modifier.fillMaxSize().drawBehind {
            val l = limiteDe(size.height); val fondu = 70.dp.toPx()
            if (l > 0f) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), startY = l - fondu, endY = l),
                topLeft = Offset(0f, (l - fondu).coerceAtLeast(0f)), size = Size(size.width, minOf(fondu, l)))
            drawRect(Color.Black, topLeft = Offset(0f, l), size = Size(size.width, size.height - l))
        })

        // pistes du film (version choisie)
        val versions = x.versions
        val v = versions.firstOrNull { it.id == version } ?: versions.firstOrNull()
        val pistes: List<Piste> = v?.pistes ?: emptyList()
        val audioPiste = pistes.firstOrNull { it.Type == "Audio" && it.Index == audio } ?: Pistes.audioParDefaut(pistes)
        val sousPiste: Piste? = if (sous == -1) null else pistes.firstOrNull { it.Type == "Subtitle" && it.Index == sous } ?: Pistes.sousTitreSelon(pistes, audioPiste)
        val memoriser: (Int?, Int?) -> Unit = { a, st -> portee.launch { runCatching { App.bib.memoriserChoix(id, v?.id, a, st ?: -1) } } }

        DefilementNetflix(0.05f, figer = { enHautFige }, unCran = true) {
            LazyColumn(Modifier.fillMaxSize(), state = liste, contentPadding = PaddingValues(top = 48.dp, bottom = 120.dp)) {
                item {
                  Box(Modifier.fillMaxWidth()) {
                    // son de la bande-annonce de fond : à droite, au-dessus de la ligne de Lecture (↑ depuis Lecture, ↓ pour y revenir), comme l'accueil
                    if (bandeAnnonce != null && !plein) BoutonSon(Modifier.align(Alignment.BottomEnd).padding(end = 48.dp).focusProperties { down = fLire })
                    Column(Modifier.padding(start = 28.dp).fillMaxWidth(0.5f)) {
                        if (x.logo != null) AsyncImage(x.logo, x.titre, contentScale = ContentScale.Fit, alignment = Alignment.BottomStart,
                            modifier = Modifier.height(120.dp).fillMaxWidth(0.85f))
                        else Text(x.titre, fontSize = 44.sp, lineHeight = 50.sp, fontWeight = FontWeight.Black, color = Color.White)
                        Spacer(Modifier.height(14.dp))
                        val annees = if (x.estSerie && x.anneeFin != null && x.anneeFin != x.annee) "${x.annee ?: ""}–${x.anneeFin}" else null
                        LigneMeta(x.note, if (annees == null) x.annee else null, x.age, when {
                            x.estSaga -> x.films.size.let { if (it > 0) "$it films" else "" }
                            x.estSerie -> x.saisons.count { it.numero > 0 }.let { if (it > 0) "$it saison${if (it > 1) "s" else ""}" else "" }
                            else -> duree(x.duree)
                        }.let { if (annees != null) "$annees   $it" else it }, x.genres, x.notes)
                        Spacer(Modifier.height(10.dp))
                        val b = if (v != null && versions.size > 1) v.badges else x.badges
                        if (b.isNotEmpty()) LigneBadges(b)
                        Spacer(Modifier.height(14.dp))
                        if (x.slogan.isNotEmpty()) Text(x.slogan, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
                        Text(x.resume, color = Color(0xFFE5E5E5), fontSize = 16.sp, maxLines = 4, overflow = TextOverflow.Ellipsis, lineHeight = 23.sp)
                        val acteurs = x.casting.take(4).joinToString(", ") { it.nom }
                        if (acteurs.isNotEmpty()) Text("Avec : $acteurs", color = Couleurs.grisFonce, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp), maxLines = 1)
                        val par = if (x.estSerie) x.createurs.joinToString(", ").ifEmpty { null } else x.realisateur
                        if (par != null) Text((if (x.estSerie) "Créée par : " else "Réalisé par : ") + par, color = Couleurs.grisFonce, fontSize = 14.sp, maxLines = 1)
                    }
                }
                }
                item {
                    // pas encore sorti : simple indication au-dessus du bouton (rien à sélectionner)
                    val pasSorti = x.absent && x.telechargement?.actif != true && x.telechargeable && dispo?.versions == 0
                    if (pasSorti) Row(Modifier.padding(start = 28.dp, top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                        androidx.tv.material3.Icon(Icons.Filled.Schedule, null, tint = Color.White, modifier = Modifier.size(22.dp))
                        Text("Pas encore disponible", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
                    }
                    // boutons
                    Row(Modifier.padding(start = 28.dp, top = if (pasSorti) 10.dp else 22.dp, bottom = 10.dp).enHaut()
                        .focusProperties { enter = { fLire } }.focusGroup()
                        // ↑ depuis les boutons : rien n'est sélectionnable au-dessus, on remonte la fiche tout en haut
                        .onPreviewKeyEvent { k ->
                            if (k.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && k.key == androidx.compose.ui.input.key.Key.DirectionUp)
                                portee.launch { liste.animateScrollToItem(0) }
                            false
                        }, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        val enCours = x.estFilm && x.position > 0 && !x.vu
                        when {
                            // pas sur le NAS (Découvrir) : rien à lire pour l'instant
                            x.absent && x.telechargement?.actif == true && App.serveur.profil?.admin != true ->
                                Bouton("Téléchargement en cours", Icons.Filled.Download, principal = true, modifier = Modifier.focusRequester(fLire)) { }
                            x.absent && x.telechargement?.actif == true -> Bouton("Annuler le téléchargement", Icons.Filled.Close, principal = true,
                                modifier = Modifier.focusRequester(fLire)) { portee.launch { runCatching { App.bib.annulerTelechargement(id) }; rafraichir++ } }
                            // demande acceptée, film pas encore sorti : simple indication
                            x.absent && x.surveille && App.serveur.profil?.admin != true ->
                                Bouton("Téléchargé dès sa sortie", Icons.Filled.Check, principal = true, actif = true, modifier = Modifier.focusRequester(fLire)) { }
                            // série pas sur le NAS, administrateur : toute la série (suivie)
                            x.absent && x.estSerie && x.serieDl != null -> BoutonSuivreSerie(x, Modifier.focusRequester(fLire), telechargerSerie) {
                                portee.launch { runCatching { App.bib.surveiller(id, false) }; rafraichir++ }
                            }
                            x.absent && x.estSerie && x.surveille && App.serveur.profil?.admin != true ->
                                Bouton("Téléchargée dès sa sortie", Icons.Filled.Check, principal = true, actif = true, modifier = Modifier.focusRequester(fLire)) { }
                            // profil non administrateur : il demande, un administrateur accepte
                            x.absent && x.demandable -> {
                                val moi = x.demande?.moi == true
                                Bouton(if (moi) "Demande envoyée" else if (x.estSerie) "Demander cette série" else "Demander ce film", if (moi) Icons.Filled.Check else Icons.Filled.Add, principal = true, actif = moi,
                                    modifier = Modifier.focusRequester(fLire)) {
                                    portee.launch { runCatching { App.bib.demander(id, !moi) }.onFailure { messageTel = it.message ?: "erreur" }; rafraichir++ }
                                }
                            }
                            x.absent && x.telechargeable && dispo == null -> Bouton("Recherche sur C411…", Icons.Filled.Schedule, principal = true, modifier = Modifier.focusRequester(fLire)) { }
                            x.absent && x.telechargeable && dispo?.versions == 0 -> {
                                val d = dispo!!
                                Bouton(if (d.surveille) "Téléchargement automatique prévu" else "Télécharger dès que disponible",
                                    if (d.surveille) Icons.Filled.Check else Icons.Filled.NotificationsActive, principal = true, actif = d.surveille,
                                    modifier = Modifier.focusRequester(fLire)) {
                                    portee.launch { runCatching { App.bib.surveiller(id, !d.surveille) }.onFailure { messageTel = it.message ?: "erreur" }; relireDispo++ }
                                }
                            }
                            x.absent && x.telechargeable -> {
                                Bouton("Télécharger", Icons.Filled.Download, principal = true, modifier = Modifier.focusRequester(fLire)) { telecharger(null, false) }
                                // avec un DL gratuit C411 (pas pour une version déjà gratuite ni pendant un freeleech)
                                val cp = compte
                                if (cp != null && cp.proposer && dispo?.choix?.gratuit != true && x.sport == null)
                                    Bouton("Avec un DL gratuit" + (cp.dl?.let { " ($it)" } ?: ""), Icons.Filled.Download) { telecharger(null, true) }
                                // plus de choix de version : toujours la meilleure (règle de la maison, serveur)
                            }
                            x.absent -> Bouton(if (infoAbsent) "Téléchargement réservé à l'administrateur" else "Pas encore sur le NAS", Icons.Filled.CloudOff, principal = true,
                                modifier = Modifier.focusRequester(fLire)) { infoAbsent = !infoAbsent }
                            x.estSerie -> {
                                val ep: Suivant? = x.suivant
                                val txt = if (ep != null) "${if (ep.position > 0) "Reprendre" else "Lecture"} S${ep.saison} É${ep.numero}" else "Lecture"
                                Bouton(txt, Icons.Filled.PlayArrow, principal = true, modifier = Modifier.focusRequester(fLire)) {
                                    if (ep != null) lancer(ctx, listOf(ep.id), debut = reprise(ep.position))
                                    else episodes.firstOrNull()?.let { lancer(ctx, listOf(it.id)) }
                                }
                            }
                            x.estSaga -> Bouton("Lecture", Icons.Filled.PlayArrow, principal = true, modifier = Modifier.focusRequester(fLire)) {
                                // dans notre ordre, à partir du premier film pas encore vu
                                val l = x.films
                                val k = l.indexOfFirst { !it.vu }.coerceAtLeast(0)
                                if (l.isNotEmpty()) lancer(ctx, l.drop(k).map { it.id }, debut = if (l[k].progression > 0f) -1L else 0L)
                            }
                            else -> {
                                Bouton(if (enCours) "Reprendre" else "Lecture", Icons.Filled.PlayArrow, principal = true, modifier = Modifier.focusRequester(fLire)) {
                                    lancer(ctx, listOf(x.id), v?.id, audioPiste?.Index, sousPiste?.Index ?: -1, if (enCours) reprise(x.position) else 0L)
                                }
                                if (enCours) Bouton("Recommencer", Icons.Filled.Replay) {
                                    lancer(ctx, listOf(x.id), v?.id, audioPiste?.Index, sousPiste?.Index ?: -1, 0L)
                                }
                            }
                        }
                        // série déjà sur le NAS, administrateur : suivre (ce qui manque + nouveaux épisodes)
                        if (x.estSerie && !x.absent && x.serieDl != null) BoutonSuivreSerie(x, Modifier, telechargerSerie) {
                            portee.launch { runCatching { App.bib.surveiller(id, false) }; rafraichir++ }
                        }
                        if (x.bandesAnnonces.isNotEmpty()) Bouton(null, Icons.Filled.Movie) { plein = true }

                        if (!x.absent) Bouton(null, if (x.vu) Icons.Filled.Visibility else Icons.Filled.VisibilityOff, actif = x.vu) { agir { App.bib.marquerVu(id, !x.vu) } }
                        Bouton(null, Icons.Filled.ThumbUp, actif = x.maNote == 1) { agir { App.bib.noter(id, if (x.maNote == 1) 0 else 1) } }
                        Bouton(null, Icons.Filled.ThumbDown, actif = x.maNote == -1) { agir { App.bib.noter(id, if (x.maNote == -1) 0 else -1) } }
                        // administrateur : ⋮ → Mauvais film / série ? · Supprimer la saison · Supprimer du NAS
                        if ((x.estFilm || x.estSerie) && !x.absent && App.serveur.profil?.admin == true) Bouton(null, Icons.Filled.MoreVert) { choix = "options" }
                    }
                }
                // demande en attente : qui l'a demandé (administrateur) / où en est ma demande
                val dm = x.demande
                if (x.absent && dm != null && x.telechargement?.actif != true) item {
                    Text(if (App.serveur.profil?.admin == true) "Demandé par " + dm.noms.joinToString(", ") + " : accepte-la dans Téléchargements, ou télécharge directement."
                        else "Ta demande est envoyée : l'administrateur va la valider. Tu seras prévenu.",
                        color = Color(0xFFC084FC), fontSize = 15.sp, modifier = Modifier.padding(start = 28.dp, top = 4.dp, bottom = 8.dp))
                }
                // téléchargement en cours : avancement en direct
                val tl = x.telechargement
                val dv = dispo
                // la version que « Télécharger » prendra
                val ch = dv?.choix
                if (x.absent && tl == null && x.telechargeable && ch != null && dv!!.versions > 0) item {
                    Column(Modifier.padding(start = 28.dp, top = 4.dp, bottom = 12.dp).fillMaxWidth(0.55f)) {
                        Text("Version qui sera téléchargée : " + fr.pdfl.tv.data.texteChoix(ch), color = Color.White, fontSize = 15.sp)
                        Text(ch.titre, color = Couleurs.grisFonce, fontSize = 12.sp, maxLines = 2, modifier = Modifier.padding(top = 4.dp))
                        fr.pdfl.tv.data.textePlace(dv!!)?.let { Text(it, color = if (it.contains("pas assez")) Couleurs.rouge else Color(0xFFBBBBBB), fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)) }
                    }
                }
                if (x.absent && tl == null && dv != null && dv.versions == 0) item {
                    Column(Modifier.padding(start = 28.dp, top = 4.dp, bottom = 12.dp).fillMaxWidth(0.55f)) {
                        Text(fr.pdfl.tv.data.texteSortie(dv), color = Color.White, fontSize = 15.sp)
                        Text(if (dv.surveille) "C411 est vérifié toutes les 30 min : le film se téléchargera tout seul et tu seras prévenu."
                            else "« Télécharger dès que disponible » : il se téléchargera tout seul dès sa sortie sur C411, et tu seras prévenu.",
                            color = Couleurs.grisFonce, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                }
                if ((x.absent && tl != null) || messageTel.isNotEmpty()) item {
                    // (séries : messages de téléchargement des saisons ici aussi)
                    Column(Modifier.padding(start = 28.dp, top = 4.dp, bottom = 12.dp).fillMaxWidth(0.5f)) {
                        if (x.absent && tl != null) {
                            Text(texteTelechargement(tl), color = if (tl.etat == "erreur") Couleurs.rouge else Color.White, fontSize = 15.sp)
                            if (tl.etat == "en cours" || tl.etat == "import") Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x44FFFFFF))) {
                                Box(Modifier.fillMaxWidth(tl.progression.coerceIn(0f, 1f)).height(6.dp).background(Couleurs.rouge))
                            }
                            Text(tl.release + if (tl.taille > 0) " · ${tailleLisible(tl.taille)}" else "", color = Couleurs.grisFonce, fontSize = 12.sp, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
                        }
                        if (messageTel.isNotEmpty()) Text(messageTel, color = Couleurs.gris, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                }
                if (x.estFilm && v != null) item(key = "pistes") {
                    Row(Modifier.padding(start = 28.dp, top = 6.dp, bottom = 16.dp).enHaut()
                        .focusProperties { enter = { fPiste } }.focusGroup(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (versions.size > 1) Choix("Version", v.badges.joinToString(" · ") { it.t }.ifEmpty { v.nom }, Modifier.focusRequester(fPiste)) { choix = "version" }
                        Choix("Audio", audioPiste?.let { Pistes.nomAudio(it) } ?: "—", if (versions.size > 1) Modifier else Modifier.focusRequester(fPiste)) { choix = "audio" }
                        Choix("Sous-titres", sousPiste?.let { Pistes.nomSousTitre(it) } ?: "Aucun") { choix = "sous" }
                    }
                }
                detailsSport?.let { d ->
                    if (x.sport != null && (d.resultat != null || d.compos.size == 2)) item(key = "resultat") {
                        fr.pdfl.tv.sport.SectionResultatSport(d, { url, m -> AsyncImage(url, null, contentScale = ContentScale.Fit, modifier = m) }, tele = true, marge = 28.dp, revele = revele)
                    }
                }
                val sdl = x.serieDl
                if (x.estSerie && sdl != null && sdl.saisons.isNotEmpty()) item {
                    Column(Modifier.padding(top = 6.dp, bottom = 10.dp)) {
                        Text("Télécharger saison par saison", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(start = 28.dp, bottom = 8.dp))
                        LazyRow(contentPadding = PaddingValues(horizontal = 28.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(sdl.saisons, key = { "dl" + it.numero }) { s -> CarteSaisonDl(s) { telechargerSerie(s.numero) } }
                        }
                    }
                }
                if (x.estSerie && x.saisons.isNotEmpty()) item {
                    // en arrivant sur les saisons : toujours le 1er bouton (Saison 1) ;
                    // en arrivant sur les épisodes : l'épisode en cours / le dernier regardé de la saison
                    val etatSaisons = androidx.compose.foundation.lazy.rememberLazyListState()
                    val etatEps = androidx.compose.foundation.lazy.rememberLazyListState()
                    val kEp = remember(episodes, x.suivant) {
                        val s = x.suivant
                        episodes.indexOfFirst { s != null && it.id == s.id }.takeIf { it >= 0 }
                            ?: episodes.indexOfLast { it.vu || it.progression > 0.01f }.takeIf { it >= 0 } ?: 0
                    }
                    LaunchedEffect(episodes, kEp) { if (episodes.isNotEmpty()) runCatching { etatEps.scrollToItem(kEp) } }
                    Column(Modifier.padding(top = 10.dp)) {
                        LazyRow(state = etatSaisons, contentPadding = PaddingValues(horizontal = 28.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.focusProperties { enter = { portee.launch { etatSaisons.scrollToItem(0) }; if (etatSaisons.firstVisibleItemIndex == 0) fSaison else FocusRequester.Default } }) {
                            itemsIndexed(x.saisons, key = { _, s -> s.numero }) { i, s ->
                                Bouton(s.nom.ifEmpty { if (s.numero == 0) "Bonus" else "Saison ${s.numero}" }, actif = s.numero == saison,
                                    modifier = if (i == 0) Modifier.focusRequester(fSaison) else Modifier) { saison = s.numero }
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        LazyRow(state = etatEps, contentPadding = PaddingValues(horizontal = 28.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.focusProperties { enter = { if (etatEps.layoutInfo.visibleItemsInfo.any { it.index == kEp }) fEpisode else FocusRequester.Default } }) {
                            itemsIndexed(episodes, key = { _, e -> e.id }) { i, ep ->
                                CarteEpisode(ep, if (i == kEp) Modifier.focusRequester(fEpisode) else Modifier) { if (!x.absent) lancer(ctx, listOf(ep.id), debut = if (ep.vu) 0L else reprise(ep.position)) }
                            }
                        }
                    }
                }
                if (x.estSaga) item { Rangee("Films de la saga", x.films) { pile.aller(Ecran.Fiche(it.id)) } }
                val sg = x.saga
                if (sg != null && sg.films.isNotEmpty()) item { Rangee("${nomSaga(sg.nom)} : la saga", sg.films) { pile.aller(Ecran.Fiche(it.id)) } }
                if (x.casting.isNotEmpty()) item(key = "distribution") {
                    Column(Modifier.padding(bottom = 18.dp)) {
                        Text("Distribution", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(start = 28.dp, bottom = 10.dp))
                        LazyRow(state = etatActeurs, contentPadding = PaddingValues(horizontal = 28.dp), horizontalArrangement = Arrangement.spacedBy(18.dp),
                            modifier = Modifier.focusProperties { enter = { if (etatActeurs.firstVisibleItemIndex == 0) fActeur else FocusRequester.Default } }) {
                            itemsIndexed(x.casting.take(20)) { i, p ->
                                // sélectionnable à la télécommande (cercle blanc autour de la photo)
                                val src = remember { MutableInteractionSource() }
                                val sel by src.collectIsFocusedAsState()
                                Column(Modifier.width(110.dp).then(if (i == 0) Modifier.focusRequester(fActeur) else Modifier).focusable(interactionSource = src), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(Modifier.size(96.dp).scale(if (sel) 1.08f else 1f).border(3.dp, if (sel) Color.White else Color.Transparent, RoundedCornerShape(50))
                                        .padding(3.dp).clip(RoundedCornerShape(50)).background(Couleurs.carte), contentAlignment = Alignment.Center) {
                                        if (p.photo != null) AsyncImage(p.photo, p.nom, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                        else Text(p.nom.take(1), color = Couleurs.gris, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Text(p.nom, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 2, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
                                    Text(p.role, color = Couleurs.grisFonce, fontSize = 12.sp, maxLines = 1, textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }
                }
                item(key = "similaires") { Rangee("Titres similaires", similaires) { pile.aller(Ecran.Fiche(if (it.estEpisode && it.serie != null) it.serie else it.id)) } }
            }
        }

        // bande-annonce en grand, avec le son (Retour pour fermer)
        val yt = x.bandeAnnonce ?: x.bandesAnnonces.firstOrNull()?.yt
        if (plein && yt != null) {
            Box(Modifier.fillMaxSize().background(Color.Black)) { BandeAnnonceFond(yt, son = true, local = x.bandeAnnonceLocale && yt == x.bandeAnnonce) }
            androidx.activity.compose.BackHandler { plein = false }
        }

        // fenêtres de choix
        when (choix) {
            "options" -> FenetreChoix(x.titre, buildList {
                add("identifier" to if (x.estSerie) "Mauvaise série ?" else "Mauvais film ?")
                if (x.estSerie && saison != null) add("supprimerSaison" to "Supprimer la saison $saison du NAS")
                add("supprimer" to if (x.estSerie) "Supprimer la série du NAS" else "Supprimer du NAS")
            }, null, { if (choix == "options") choix = null }) { c -> choix = c }
            "supprimer", "supprimerSaison" -> {
                val sa = if (choix == "supprimerSaison") saison else null
                FenetreChoix(if (sa != null) "Supprimer la saison $sa de « ${x.titre} » du NAS ?" else "Supprimer « ${x.titre} » du NAS ?",
                    listOf("non" to "Annuler", "oui" to if (x.estSerie && sa == null) "Supprimer définitivement toute la série (elle ne sera plus suivie)" else "Supprimer définitivement (fichiers, dossier et torrent)"),
                    "non", { choix = null }) { c ->
                    if (c == "oui") portee.launch {
                        messageTel = "Suppression…"
                        runCatching { App.bib.supprimerFilm(x.id, sa) }
                            .onSuccess { b ->
                                // la jaquette disparaît tout de suite des listes gardées en mémoire
                                CacheAccueil.vider(); CacheDecouvrir.vider(); CacheConcerts.vider()
                                if (sa == null) MemoireGrille.listes.replaceAll { _, l -> l.filterNot { it.id == x.id } }
                                if (b.erreurs.isNotEmpty()) messageTel = "Suppression incomplète : " + b.erreurs.joinToString(" ; ")
                                else if (sa != null) { delay(4000); pile.retour(); pile.aller(Ecran.Fiche(x.id)) }      // fiche relue sans la saison
                                else pile.retour()
                            }
                            .onFailure { messageTel = it.message ?: "erreur" }
                    }
                }
            }
            "identifier" -> FenetreIdentifier(x.titre + (x.annee?.let { " " } ?: ""), versions.firstOrNull()?.nom ?: "", { choix = null }, serie = x.estSerie) { r ->
                portee.launch {
                    runCatching { App.bib.identifierEtAttendre(x.id, r.tmdb) }
                        .onSuccess { n -> choix = null; CacheAccueil.vider(); pile.retour(); pile.aller(Ecran.Fiche(n)) }
                        .onFailure { choix = null; messageTel = it.message ?: "erreur" }
                }
            }
            "releases" -> FenetreChoix("Choisir la version (C411)",
                releases?.map { r -> r.guid to ((if (r.conseille) "★ " else "") + r.resume + " · " + tailleLisible(r.taille) + " · ${r.sources} sources" + (r.refus?.let { " — $it" } ?: "")) }
                    ?.ifEmpty { listOf("" to "Aucune release trouvée sur C411") } ?: listOf("" to "Recherche sur C411…"), releases?.firstOrNull()?.guid ?: "", { choix = null }) { c -> if (c.isNotEmpty()) telecharger(c, false) }
            "version" -> FenetreChoix("Version", versions.map { it.id to (it.badges.joinToString(" · ") { b -> b.t }.ifEmpty { it.nom }) }, v?.id, { choix = null }) { c ->
                version = c; audio = null; sous = null
                portee.launch { runCatching { App.bib.memoriserChoix(id, c, null, null) } }
            }
            "audio" -> FenetreChoix("Audio", pistes.filter { it.Type == "Audio" }.map { it.Index.toString() to Pistes.nomAudio(it) }, audioPiste?.Index?.toString(), { choix = null }) { c ->
                val a = c.toInt(); audio = a
                // règle de la maison : les sous-titres suivent la langue de l'audio
                val st = Pistes.sousTitreSelon(pistes, pistes.firstOrNull { it.Type == "Audio" && it.Index == a })?.Index ?: -1
                sous = st
                memoriser(a, st)
            }
            "sous" -> FenetreChoix("Sous-titres", listOf("-1" to "Aucun") + pistes.filter { it.Type == "Subtitle" }.map { it.Index.toString() to Pistes.nomSousTitre(it) },
                (sousPiste?.Index ?: -1).toString(), { choix = null }) { c ->
                sous = c.toInt(); memoriser(audioPiste?.Index, c.toInt())
            }
        }
    }
}

@Composable
fun Choix(titre: String, valeur: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focus by source.collectIsFocusedAsState()
    Column(
        modifier.scale(if (focus) 1.04f else 1f).clip(RoundedCornerShape(6.dp))
            .background(if (focus) Color.White else Color(0x40808080))
            .clickable(interactionSource = source, indication = null) { onClick() }
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(titre, color = if (focus) Color(0xFF555555) else Couleurs.grisFonce, fontSize = 12.sp)
        Text("$valeur ▾", color = if (focus) Color.Black else Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
fun FenetreChoix(titre: String, options: List<Pair<String, String>>, actuel: String?, fermer: () -> Unit, choisir: (String) -> Unit) {
    val fr = remember { FocusRequester() }
    Dialog(onDismissRequest = fermer) {
        Column(Modifier.width(560.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF1F1F1F)).padding(20.dp)) {
            Text(titre, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 12.dp))
            LazyColumn(Modifier.height(420.dp)) {
                items(options, key = { it.first }) { (v, nom) ->
                    val source = remember { MutableInteractionSource() }
                    val focus by source.collectIsFocusedAsState()
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(6.dp))
                            .background(if (focus) Color.White else Color.Transparent)
                            .then(if (v == actuel || actuel == null && v == options.firstOrNull()?.first) Modifier.focusRequester(fr) else Modifier)
                            .clickable(interactionSource = source, indication = null) { choisir(v); fermer() }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(if (v == actuel) "✓" else "", color = if (focus) Color.Black else Couleurs.rouge, fontSize = 18.sp, modifier = Modifier.width(28.dp))
                        Text(nom, color = if (focus) Color.Black else Color.White, fontSize = 17.sp)
                    }
                }
            }
        }
    }
    LaunchedEffect(options.firstOrNull()?.first) { delay(120); runCatching { fr.requestFocus() } }
}

/** « Télécharger la série » / « Série suivie » (administrateur). */
@Composable
private fun BoutonSuivreSerie(x: Fiche, modifier: Modifier, telecharger: (Int?) -> Unit, arreter: () -> Unit) {
    val suivie = x.serieDl?.suivie == true
    Bouton(if (suivie) "Série suivie" else if (x.absent) "Télécharger la série" else "Suivre la série", if (suivie) Icons.Filled.Check else Icons.Filled.Download,
        principal = x.absent, actif = suivie, modifier = modifier) { if (suivie) arreter() else telecharger(null) }
}

/** Une saison : état sur le NAS / en téléchargement ; OK = la télécharger (ce qui manque). */
@Composable
private fun CarteSaisonDl(s: fr.pdfl.tv.data.SaisonDl, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val sel by src.collectIsFocusedAsState()
    Column(Modifier.width(250.dp).clip(RoundedCornerShape(8.dp)).background(if (sel) Color.White else Couleurs.carte)
        .clickable(interactionSource = src, indication = null) { if (s.telechargeable) onClick() }.padding(12.dp)) {
        val c = if (sel) Color.Black else Color.White
        Text(s.nom.ifEmpty { "Saison ${s.numero}" }, color = c, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(s.texte, color = if (sel) Color.DarkGray else when (s.etat) { "complet" -> Color(0xFF4ADE80); "en cours" -> Color(0xFFC084FC); else -> Couleurs.gris },
            fontSize = 13.sp, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
        if (s.etat == "en cours") Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x44888888))) {
            Box(Modifier.fillMaxWidth(s.progression.coerceIn(0f, 1f)).height(5.dp).background(Couleurs.rouge))
        }
        if (s.telechargeable) Text("OK : télécharger ce qui manque", color = if (sel) Color.Black else Color(0xFFA1A1AA), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun CarteEpisode(ep: Episode, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focus by source.collectIsFocusedAsState()
    Column(modifier.width(300.dp).scale(if (focus) 1.06f else 1f).clickable(interactionSource = source, indication = null) { onClick() }) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(6.dp))
            .border(if (focus) BorderStroke(3.dp, Color.White) else BorderStroke(0.dp, Color.Transparent), RoundedCornerShape(6.dp))
            .background(Couleurs.carte)) {
            ep.vignette?.let { AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
            if (ep.progression > 0.01f && !ep.vu) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color(0x66FFFFFF))) {
                Box(Modifier.fillMaxWidth(ep.progression).height(4.dp).background(Couleurs.rouge))
            }
            if (ep.vu) androidx.tv.material3.Icon(Icons.Filled.Visibility, null, tint = Color.White, modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp))
        }
        Row(Modifier.padding(top = 8.dp)) {
            Text("${ep.numero}. ${ep.titre}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(duree(ep.duree), color = Couleurs.grisFonce, fontSize = 13.sp)
        }
        if (focus) Text(ep.resume, color = Couleurs.gris, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, lineHeight = 18.sp)
    }
}


/** Administrateur : chercher le bon film sur TMDb pour un film mal reconnu. */
@Composable
private fun FenetreIdentifier(depart: String, fichier: String, fermer: () -> Unit, serie: Boolean = false, choisir: (fr.pdfl.tv.data.ResultatTmdb) -> Unit) {
    var q by remember { mutableStateOf(depart.trim()) }
    var res by remember { mutableStateOf<List<fr.pdfl.tv.data.ResultatTmdb>?>(null) }
    var attente by remember { mutableStateOf(false) }
    val champ = remember { FocusRequester() }
    LaunchedEffect(q) { delay(500); if (q.isNotBlank()) res = runCatching { if (serie) App.bib.chercherSeriesTmdb(q) else App.bib.chercherFilmsTmdb(q) }.getOrDefault(emptyList()) }
    Dialog(onDismissRequest = { if (!attente) fermer() }) {
        Column(Modifier.width(760.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF1F1F1F)).padding(20.dp)) {
            Text(if (serie) "Ce n'est pas la bonne série ?" else "Ce n'est pas le bon film ?", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text("Fichier : $fichier", color = Couleurs.grisFonce, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
            if (attente) {
                Text(if (serie) "Mise à jour de la série…" else "Mise à jour du film…", color = Color.White, fontSize = 18.sp, modifier = Modifier.padding(vertical = 40.dp))
                return@Column
            }
            ChampTexte(q, { q = it }, largeur = 720, modifier = Modifier.focusRequester(champ))
            LazyColumn(Modifier.height(380.dp).padding(top = 10.dp)) {
                items(res ?: emptyList(), key = { it.tmdb }) { r ->
                    val source = remember { MutableInteractionSource() }
                    val focus by source.collectIsFocusedAsState()
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(6.dp))
                            .background(if (focus) Color.White else Color.Transparent)
                            .clickable(interactionSource = source, indication = null) { attente = true; choisir(r) }
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.width(54.dp).height(80.dp).clip(RoundedCornerShape(4.dp)).background(Couleurs.carte)) {
                            r.affiche?.let { AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                        }
                        Column(Modifier.padding(start = 14.dp)) {
                            Text(r.titre + (r.annee?.let { " ($it)" } ?: ""), color = if (focus) Color.Black else Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            if (r.titreOriginal.isNotEmpty() && r.titreOriginal != r.titre) Text(r.titreOriginal, color = if (focus) Color.DarkGray else Couleurs.gris, fontSize = 13.sp)
                            Text(r.resume, color = if (focus) Color.DarkGray else Couleurs.grisFonce, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) { delay(150); runCatching { champ.requestFocus() } }
}
