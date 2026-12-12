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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import fr.pdfl.tv.data.Episode
import fr.pdfl.tv.data.Fiche
import fr.pdfl.tv.data.Piste
import fr.pdfl.tv.data.Pistes
import fr.pdfl.tv.data.Vignette
import kotlinx.coroutines.launch
import java.awt.Desktop
import java.net.URI

private fun reprise(position: Int) = (position - 5L).coerceAtLeast(0L)
private fun nomSaga(n: String) = n.replace(Regex("\\s*[-–—:]\\s*saga\\b.*$", RegexOption.IGNORE_CASE), "")

@Composable
fun EcranFiche(pile: Pile, id: String) {
    val portee = rememberCoroutineScope()
    var f by remember(id) { mutableStateOf<Fiche?>(null) }
    var erreur by remember(id) { mutableStateOf("") }
    var similaires by remember(id) { mutableStateOf<List<Vignette>>(emptyList()) }
    var saison by remember(id) { mutableStateOf<Int?>(null) }
    var episodes by remember(id) { mutableStateOf<List<Episode>>(emptyList()) }
    var version by remember(id) { mutableStateOf<String?>(null) }
    var audio by remember(id) { mutableStateOf<Int?>(null) }
    var sous by remember(id) { mutableStateOf<Int?>(null) }      // -1 = aucun, null = règle de la maison
    val lecture = App.retourLecture.value
    var rafraichir by remember(id) { mutableStateOf(0) }
    // sport : résultat (caché jusqu'au clic) et compositions
    var detailsSport by remember(id) { mutableStateOf<fr.pdfl.tv.data.DetailsSport?>(null) }
    val revele = remember(id) { mutableStateOf(false) }

    LaunchedEffect(id, lecture, rafraichir) {
        runCatching { App.bib.fiche(id) }
            .onSuccess { x ->
                if (f == null) { version = x.choix.version; audio = x.choix.audio; sous = x.choix.sous }
                f = x
                if (x.estSerie && saison == null) saison = x.suivant?.saison ?: x.saisons.firstOrNull { it.numero > 0 }?.numero ?: x.saisons.firstOrNull()?.numero
            }
            .onFailure { if (f == null) erreur = it.message ?: "erreur" }
    }
    LaunchedEffect(id) { similaires = runCatching { App.bib.similaires(id) }.getOrDefault(emptyList()) }
    LaunchedEffect(id, f?.sport != null) { if (f?.sport != null) runCatching { App.bib.detailsSport(id) }.onSuccess { detailsSport = it } }
    LaunchedEffect(saison, lecture) {
        val n = saison ?: return@LaunchedEffect
        episodes = runCatching { App.bib.episodes(id, n) }.getOrDefault(emptyList())
    }
    val agir: (suspend () -> Fiche) -> Unit = { a -> portee.launch { runCatching { a() }.onSuccess { f = it } } }
    // téléchargement (administrateur) : suivi toutes les 3 s tant qu'il est en cours
    var releases by remember(id) { mutableStateOf<List<fr.pdfl.tv.data.Release>?>(null) }
    var voirReleases by remember(id) { mutableStateOf(false) }
    var corriger by remember(id) { mutableStateOf(false) }
    // demande en attente : la fiche est relue toutes les 10 s (acceptée → téléchargement, refusée…)
    LaunchedEffect(f?.demande != null) { while (f?.demande != null) { kotlinx.coroutines.delay(10_000); rafraichir++ } }
    var supprimer by remember(id) { mutableStateOf(false) }
    var saisonSuppr by remember(id) { mutableStateOf<Int?>(null) }       // série : saison à supprimer (null = toute la série)       // administrateur : confirmation de suppression        // administrateur : film mal reconnu
    var qCorr by remember(id) { mutableStateOf("") }
    var resCorr by remember(id) { mutableStateOf<List<fr.pdfl.tv.data.ResultatTmdb>?>(null) }
    var attenteCorr by remember(id) { mutableStateOf(false) }
    LaunchedEffect(qCorr, corriger) { if (corriger && qCorr.isNotBlank()) { kotlinx.coroutines.delay(500); resCorr = runCatching { App.bib.chercherTmdb(id, qCorr) }.getOrDefault(emptyList()) } }
    var messageTel by remember(id) { mutableStateOf("") }
    // titre absent : y a-t-il des versions sur C411 ? sinon date de sortie prévue et « Télécharger dès que disponible »
    var dispo by remember(id) { mutableStateOf<fr.pdfl.tv.data.Disponibilite?>(null) }
    var relireDispo by remember(id) { mutableStateOf(0) }
    LaunchedEffect(id, f?.telechargeable, relireDispo) {
        if (f?.telechargeable == true) runCatching { App.bib.disponibilite(id) }.onSuccess { dispo = it }.onFailure { messageTel = it.message ?: "erreur" }
    }
    LaunchedEffect(f?.telechargement?.actif) { while (f?.telechargement?.actif == true) { kotlinx.coroutines.delay(3000); rafraichir++ } }
    // série : saisons en téléchargement → fiche relue toutes les 5 s
    val serieEnCours = f?.serieDl?.saisons?.any { it.etat == "en cours" } == true
    LaunchedEffect(serieEnCours) { while (f?.serieDl?.saisons?.any { it.etat == "en cours" } == true) { kotlinx.coroutines.delay(5000); rafraichir++ } }
    val telechargerSerie: (Int?) -> Unit = { n ->
        messageTel = "Recherche sur C411…"
        portee.launch {
            runCatching { App.bib.telechargerSerie(id, n) }
                .onSuccess { messageTel = if (n == null) "Série suivie : ce qui manque se télécharge, puis chaque nouvel épisode dès sa sortie sur C411." else ""; rafraichir++ }
                .onFailure { messageTel = it.message ?: "erreur" }
        }
    }
    val arreterSuivi: () -> Unit = { portee.launch { runCatching { App.bib.surveiller(id, false) }; rafraichir++ } }
    // administrateur : DL gratuits restants sur C411 (proposer « avec un DL gratuit »)
    var compte by remember(id) { mutableStateOf<fr.pdfl.tv.data.CompteC411?>(null) }
    LaunchedEffect(id, f?.telechargeable, rafraichir) { if (f?.telechargeable == true) runCatching { App.bib.compteC411() }.onSuccess { compte = it } }
    val telecharger: (String?, Boolean) -> Unit = { guid, gratuit ->
        messageTel = "Recherche sur C411…"; voirReleases = false
        portee.launch {
            runCatching { App.bib.telecharger(id, guid, gratuit) }
                .onSuccess { messageTel = ""; rafraichir++ }
                .onFailure { messageTel = it.message ?: "erreur" }
        }
    }

    val x = f
    Box(Modifier.fillMaxSize()) {
        if (x == null) {
            Text(if (erreur.isEmpty()) "Chargement…" else "Impossible d'ouvrir ce titre : $erreur", color = Couleurs.gris, modifier = Modifier.align(Alignment.Center))
            Retour(pile); return@Box
        }
        val versions = x.versions
        val v = versions.firstOrNull { it.id == version } ?: versions.firstOrNull()
        val pistes: List<Piste> = v?.pistes ?: emptyList()
        val audioPiste = pistes.firstOrNull { it.Type == "Audio" && it.Index == audio } ?: Pistes.audioParDefaut(pistes)
        val sousPiste: Piste? = if (sous == -1) null else pistes.firstOrNull { it.Type == "Subtitle" && it.Index == sous } ?: Pistes.sousTitreSelon(pistes, audioPiste)
        val memoriser: (String?, Int?, Int?) -> Unit = { ve, a, st -> portee.launch { runCatching { App.bib.memoriserChoix(id, ve, a, st ?: -1) } } }

        BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
            val hautImage = maxHeight * 0.72f
            val hEcran = constraints.maxHeight.toFloat()
            val liste = androidx.compose.foundation.lazy.rememberLazyListState()
            // comme la Shield : le fond (image / bande-annonce) va jusque sous Audio / Sous-titres (fin du résumé),
            // le noir commence là et monte avec la page ; saga : image plein écran, fixe.
            val borne = if (x.estSaga) "" else "resume"
            fun limiteDe(h: Float): Float {
                if (borne == "") return h
                val infos = liste.layoutInfo
                val b = infos.visibleItemsInfo.firstOrNull { it.key == borne }
                return when {
                    b != null -> (b.offset - infos.viewportStartOffset + b.size).toFloat()
                    liste.firstVisibleItemIndex > 1 -> 0f
                    else -> h
                }.coerceIn(0f, h)
            }
            var hauteurFond by remember(x.id) { mutableStateOf(0f) }
            LaunchedEffect(x.id, hEcran) {
                androidx.compose.runtime.snapshotFlow { if (liste.firstVisibleItemIndex == 0 && liste.firstVisibleItemScrollOffset == 0) limiteDe(hEcran) else -1f }
                    .collect { if (it > 0f) hauteurFond = it }
            }
            val densite = androidx.compose.ui.platform.LocalDensity.current
            // bande-annonce : films et séries seulement (pas les sagas ni le sport)
            val yt = if ((x.estFilm || x.estSerie) && !x.estSaga && x.sport == null) x.bandeAnnonce ?: x.bandesAnnonces.firstOrNull()?.yt else null
            Box(Modifier.fillMaxWidth().then(if (hauteurFond > 0f) Modifier.height(with(densite) { hauteurFond.toDp() }) else Modifier.fillMaxSize())
                .graphicsLayer { translationY = if (hauteurFond > 0f) (limiteDe(hEcran) - hauteurFond).coerceAtMost(0f) else 0f }) {
                val jaq = x.sport
                if (jaq != null && (x.fondGrand ?: x.fond) == null) fr.pdfl.tv.sport.JaquetteSport(jaq, Modifier.fillMaxSize())        // sport : jaquette de la ligue
                else AsyncImage(x.fondGrand ?: x.fond, null, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize())
                BandeAnnonceFond(yt, x.bandeAnnonceLocale && yt == x.bandeAnnonce, coinSon = null)
                val ba = yt != null && BandeAnnonce.affichee.value && BandeAnnonce.enCours.value == yt
                Box(Modifier.fillMaxSize().background(if (ba) Brush.horizontalGradient(0f to Color(0xCC000000), 0.3f to Color(0x66000000), 0.55f to Color.Transparent)
                    else Brush.horizontalGradient(0f to Color(0xF0000000), 0.3f to Color(0xAA000000), 0.6f to Color.Transparent)))
            }
            // noir sous la limite (fondu de 70 dp au-dessus)
            Box(Modifier.fillMaxSize().drawBehind {
                val l = limiteDe(size.height); val fondu = 70.dp.toPx()
                if (l > 0f) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), startY = l - fondu, endY = l),
                    topLeft = Offset(0f, (l - fondu).coerceAtLeast(0f)), size = Size(size.width, minOf(fondu, l)))
                drawRect(Color.Black, topLeft = Offset(0f, l), size = Size(size.width, size.height - l))
            })
            LazyColumn(Modifier.fillMaxSize(), state = liste, contentPadding = PaddingValues(bottom = 80.dp)) {
                // ---- titre + boutons (le fond est dessiné derrière la liste) ----
                item(key = "haut") {
                    Box(Modifier.fillMaxWidth().height(hautImage)) {
                        BoutonSonBandeAnnonce(yt, Modifier.align(Alignment.BottomEnd).padding(end = 56.dp, bottom = 40.dp))
                        Column(Modifier.align(Alignment.BottomStart).padding(start = 56.dp, bottom = 26.dp).fillMaxWidth(0.5f)) {
                            if (x.logo != null) AsyncImage(x.logo, x.titre, contentScale = ContentScale.Fit, alignment = Alignment.BottomStart,
                                modifier = Modifier.height(140.dp).fillMaxWidth(0.8f))
                            else Text(x.titre, fontSize = 50.sp, lineHeight = 56.sp, fontWeight = FontWeight.Black, color = Color.White)
                            Spacer(Modifier.height(16.dp))
                            val annees = if (x.estSerie && x.anneeFin != null && x.anneeFin != x.annee) "${x.annee ?: ""}–${x.anneeFin}" else x.annee?.toString()
                            LigneMeta(x.note, annees, x.age, when {
                                x.estSaga -> x.films.size.let { if (it > 0) "$it films" else "" }
                                x.estSerie -> x.saisons.count { it.numero > 0 }.let { if (it > 0) "$it saison${if (it > 1) "s" else ""}" else "" }
                                else -> duree(x.duree)
                            }, x.notes)
                            Spacer(Modifier.height(10.dp))
                            val b = if (v != null && versions.size > 1) v.badges else x.badges
                            if (b.isNotEmpty()) LigneBadges(b)
                            Spacer(Modifier.height(20.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                val enCours = x.estFilm && x.position > 0 && !x.vu
                                when {
                                    // pas sur le NAS (Découvrir) : rien à lire pour l'instant
                                    // non administrateur : simple indication (rien à cliquer)
                                    x.absent && x.telechargement?.actif == true && App.serveur.profil?.admin != true ->
                                        Row(Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0x33FFFFFF)).padding(horizontal = 18.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Filled.Download, null, tint = Color.White, modifier = Modifier.size(22.dp))
                                            Text("Téléchargement en cours", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
                                        }
                                    // demande acceptée, film pas encore sorti : simple indication
                                    // série pas sur le NAS, administrateur : toute la série (suivie)
                                    x.absent && x.estSerie && x.serieDl != null -> {
                                        val suivie = x.serieDl?.suivie == true
                                        Bouton(if (suivie) "Série suivie" else "Télécharger la série", if (suivie) Icons.Filled.Check else Icons.Filled.Download, principal = true, actif = suivie) {
                                            if (suivie) arreterSuivi() else telechargerSerie(null)
                                        }
                                    }
                                    x.absent && x.surveille && App.serveur.profil?.admin != true ->
                                        Row(Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0x33FFFFFF)).padding(horizontal = 18.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(22.dp))
                                            Text("Téléchargé dès sa sortie", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
                                        }
                                    x.absent && x.demandable -> {
                                        val moi = x.demande?.moi == true
                                        Bouton(if (moi) "Demande envoyée" else if (x.estSerie) "Demander cette série" else "Demander ce film", if (moi) Icons.Filled.Check else Icons.Filled.Add, principal = true, actif = moi) {
                                            portee.launch { runCatching { App.bib.demander(id, !moi) }.onFailure { messageTel = it.message ?: "erreur" }; rafraichir++ }
                                        }
                                    }
                                    x.absent && x.telechargement?.actif == true -> Bouton("Annuler le téléchargement", Icons.Filled.Close, principal = true) {
                                        portee.launch { runCatching { App.bib.annulerTelechargement(id) }; rafraichir++ }
                                    }
                                    x.absent && x.telechargeable && dispo == null -> Bouton("Recherche sur C411…", Icons.Filled.Schedule, principal = true) { }
                                    x.absent && x.telechargeable && dispo?.versions == 0 -> {
                                        val d = dispo!!
                                        // simple indication, pas un bouton
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 6.dp)) {
                                            Icon(Icons.Filled.Schedule, null, tint = Color.White, modifier = Modifier.size(22.dp))
                                            Text("Pas encore disponible", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
                                        }
                                        Bouton(if (d.surveille) "Téléchargement automatique prévu" else "Télécharger dès que disponible",
                                            if (d.surveille) Icons.Filled.Check else Icons.Filled.NotificationsActive, principal = true, actif = d.surveille) {
                                            portee.launch { runCatching { App.bib.surveiller(id, !d.surveille) }.onFailure { messageTel = it.message ?: "erreur" }; relireDispo++ }
                                        }
                                    }
                                    x.absent && x.telechargeable -> {
                                        Bouton("Télécharger", Icons.Filled.Download, principal = true) { telecharger(null, false) }
                                        // avec un DL gratuit C411 (pas pour une version déjà gratuite ni pendant un freeleech)
                                        val cp = compte
                                        if (cp != null && cp.proposer && dispo?.choix?.gratuit != true && x.sport == null)
                                            Bouton("Avec un DL gratuit" + (cp.dl?.let { " ($it)" } ?: ""), Icons.Filled.Download) { telecharger(null, true) }
                                // plus de choix de version : toujours la meilleure (règle de la maison, serveur)
                                    }
                                    x.absent -> Bouton("Pas encore sur le NAS", Icons.Filled.CloudOff, principal = true) { App.message.value = "Seul l'administrateur peut télécharger." }
                                    x.estSerie -> {
                                        val ep = x.suivant
                                        Bouton(if (ep != null) "${if (ep.position > 0) "Reprendre" else "Lecture"} S${ep.saison} É${ep.numero}" else "Lecture",
                                            Icons.Filled.PlayArrow, principal = true) {
                                            if (ep != null) Lecteur.lancer(listOf(ep.id), debut = reprise(ep.position))
                                            else episodes.firstOrNull()?.let { Lecteur.lancer(listOf(it.id)) }
                                        }
                                    }
                                    x.estSaga -> Bouton("Lecture", Icons.Filled.PlayArrow, principal = true) {
                                        val l = x.films
                                        val k = l.indexOfFirst { !it.vu }.coerceAtLeast(0)
                                        if (l.isNotEmpty()) Lecteur.lancer(l.drop(k).map { it.id }, debut = -1L)
                                    }
                                    else -> {
                                        Bouton(if (enCours) "Reprendre" else "Lecture", Icons.Filled.PlayArrow, principal = true) {
                                            Lecteur.lancer(listOf(x.id), v?.id, audioPiste?.Index, sousPiste?.Index ?: -1, if (enCours) reprise(x.position) else 0L)
                                        }
                                        if (enCours) Bouton("Depuis le début", Icons.Filled.Replay) {
                                            Lecteur.lancer(listOf(x.id), v?.id, audioPiste?.Index, sousPiste?.Index ?: -1, 0L)
                                        }
                                    }
                                }
                                // série déjà sur le NAS, administrateur : suivre (ce qui manque + nouveaux épisodes)
                                if (x.estSerie && !x.absent && x.serieDl != null) {
                                    val suivie = x.serieDl?.suivie == true
                                    Bouton(if (suivie) "Série suivie" else "Suivre la série", if (suivie) Icons.Filled.Check else Icons.Filled.Download, actif = suivie) {
                                        if (suivie) arreterSuivi() else telechargerSerie(null)
                                    }
                                }
                                x.bandesAnnonces.firstOrNull()?.let { ba ->
                                    Bouton("Bande-annonce", Icons.Filled.Movie) { runCatching { Desktop.getDesktop().browse(URI("https://www.youtube.com/watch?v=${ba.yt}")) } }
                                }
                                if (!x.absent) Bouton(null, if (x.vu) Icons.Filled.Visibility else Icons.Filled.VisibilityOff, actif = x.vu) { agir { App.bib.marquerVu(id, !x.vu) } }
                                Bouton(null, Icons.Filled.ThumbUp, actif = x.maNote == 1) { agir { App.bib.noter(id, if (x.maNote == 1) 0 else 1) } }
                                Bouton(null, Icons.Filled.ThumbDown, actif = x.maNote == -1) { agir { App.bib.noter(id, if (x.maNote == -1) 0 else -1) } }
                                // options (administrateur), comme sur le téléphone : ⋮ → Mauvais film / série ? / Supprimer (la saison, la série)
                                if ((x.estFilm || x.estSerie) && !x.absent && App.serveur.profil?.admin == true) Box {
                                    var menu by remember { mutableStateOf(false) }
                                    Bouton(null, Icons.Filled.MoreVert, actif = supprimer || corriger) { menu = true }
                                    androidx.compose.material3.DropdownMenu(menu, { menu = false }, modifier = Modifier.background(Color(0xFF232326))) {
                                        androidx.compose.material3.DropdownMenuItem({ Text(if (x.estSerie) "Mauvaise série ?" else "Mauvais film ?", color = Color.White) }, {
                                            menu = false; supprimer = false; corriger = true; if (qCorr.isBlank()) qCorr = x.titre
                                        }, leadingIcon = { androidx.compose.material3.Icon(Icons.Filled.Edit, null, tint = Color.White) })
                                        val sa = saison
                                        if (x.estSerie && sa != null) androidx.compose.material3.DropdownMenuItem({ Text("Supprimer la saison $sa du NAS", color = Color(0xFFFF1493)) }, {
                                            menu = false; corriger = false; saisonSuppr = sa; supprimer = true
                                        }, leadingIcon = { androidx.compose.material3.Icon(Icons.Filled.Delete, null, tint = Color(0xFFFF1493)) })
                                        androidx.compose.material3.DropdownMenuItem({ Text(if (x.estSerie) "Supprimer la série du NAS" else "Supprimer du NAS", color = Color(0xFFFF1493)) }, {
                                            menu = false; corriger = false; saisonSuppr = null; supprimer = true
                                        }, leadingIcon = { androidx.compose.material3.Icon(Icons.Filled.Delete, null, tint = Color(0xFFFF1493)) })
                                    }
                                }
                            }
                            if (supprimer) Row(Modifier.padding(top = 14.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xEE181818)).padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(when { saisonSuppr != null -> "Supprimer définitivement la saison $saisonSuppr du NAS (fichiers et torrents) ?"
                                    x.estSerie -> "Supprimer définitivement toute la série du NAS (fichiers, dossiers et torrents) ? Elle ne sera plus suivie."
                                    x.sport != null -> "Supprimer définitivement cette vidéo du NAS (fichier, dossier et torrent) ?"
                                    else -> "Supprimer définitivement ce film du NAS (fichiers, dossier et torrent) ?" }, color = Color.White, fontSize = 15.sp,
                                    modifier = Modifier.weight(1f, fill = false))          // le texte passe à la ligne, les boutons gardent leur taille
                                Bouton("Oui, supprimer", Icons.Filled.Delete, principal = true) {
                                    supprimer = false; messageTel = "Suppression…"
                                    portee.launch {
                                        val sa = saisonSuppr
                                        runCatching { App.bib.supprimerFilm(x.id, sa) }
                                            .onSuccess { b ->
                                                CacheAccueil.vider(); CacheDecouvrir.vider(); CacheConcerts.vider()
                                                if (sa == null) Memoire.listes.replaceAll { _, l -> l.filterNot { it.id == x.id } }
                                                if (b.erreurs.isNotEmpty()) messageTel = "Suppression incomplète : " + b.erreurs.joinToString(" ; ")
                                                else if (sa != null) { kotlinx.coroutines.delay(4000); pile.retour(); pile.aller(Ecran.Fiche(x.id)) }      // fiche relue sans la saison
                                                else pile.retour()
                                            }
                                            .onFailure { messageTel = it.message ?: "erreur" }
                                    }
                                }
                                Bouton("Annuler") { supprimer = false }
                            }
                            if (corriger) Column(Modifier.padding(top = 14.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xEE181818)).padding(12.dp)) {
                                Text(if (x.estSerie) "Ce n'est pas la bonne série ? Cherche la bonne et clique dessus." else "Ce n'est pas le bon film ? Cherche le bon et clique dessus.", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                if (versions.isNotEmpty()) Text("Fichier : " + (versions.firstOrNull()?.nom ?: ""), color = Couleurs.grisFonce, fontSize = 12.sp, maxLines = 2, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
                                if (attenteCorr) Text("Mise à jour du film…", color = Couleurs.gris, fontSize = 14.sp, modifier = Modifier.padding(8.dp))
                                else {
                                    Champ(qCorr, { qCorr = it }, "Titre à chercher sur TMDb", largeur = 520)
                                    (resCorr ?: emptyList()).take(12).forEach { r ->
                                        Row(Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(5.dp)).main().clickable {
                                            attenteCorr = true
                                            portee.launch {
                                                runCatching { App.bib.identifierEtAttendre(x.id, r.tmdb) }
                                                    .onSuccess { n -> CacheAccueil.vider(); pile.retour(); pile.aller(Ecran.Fiche(n)) }
                                                    .onFailure { attenteCorr = false; messageTel = it.message ?: "erreur" }
                                            }
                                        }.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Box(Modifier.width(40.dp).height(60.dp).clip(RoundedCornerShape(3.dp)).background(Couleurs.carte)) {
                                                r.affiche?.let { AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                                            }
                                            Column(Modifier.padding(start = 12.dp)) {
                                                Text(r.titre + (r.annee?.let { " ($it)" } ?: ""), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                                if (r.titreOriginal.isNotEmpty() && r.titreOriginal != r.titre) Text(r.titreOriginal, color = Couleurs.gris, fontSize = 12.sp)
                                                Text(r.resume, color = Couleurs.grisFonce, fontSize = 12.sp, maxLines = 1)
                                            }
                                        }
                                    }
                                }
                            }
                            val dm = x.demande
                            if (x.absent && dm != null && x.telechargement?.actif != true) Text(
                                if (App.serveur.profil?.admin == true) "Demandé par " + dm.noms.joinToString(", ") + " : accepte-la dans Téléchargements, ou télécharge directement."
                                else "Ta demande est envoyée : l'administrateur va la valider. Tu seras prévenu.",
                                color = Color(0xFFC084FC), fontSize = 15.sp, modifier = Modifier.padding(top = 12.dp))
                            // téléchargement : avancement en direct, ou liste des versions trouvées sur C411
                            val tl = x.telechargement
                            if (x.absent && tl != null) {
                                Spacer(Modifier.height(14.dp))
                                Text(fr.pdfl.tv.data.texteTelechargement(tl), color = if (tl.etat == "erreur") Couleurs.rouge else Color.White, fontSize = 16.sp)
                                if (tl.actif) Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x44FFFFFF))) {
                                    Box(Modifier.fillMaxWidth(tl.progression.coerceIn(0f, 1f)).height(6.dp).background(Couleurs.rouge))
                                }
                                Text(tl.release + if (tl.taille > 0) " · ${fr.pdfl.tv.data.tailleLisible(tl.taille)}" else "", color = Couleurs.grisFonce, fontSize = 13.sp, maxLines = 1,
                                    modifier = Modifier.padding(top = 4.dp))
                            }
                            val dv = dispo
                            // la version que « Télécharger » prendra
                            val ch = dv?.choix
                            if (x.absent && tl == null && x.telechargeable && ch != null && dv!!.versions > 0) {
                                Spacer(Modifier.height(14.dp))
                                Text("Version qui sera téléchargée : " + fr.pdfl.tv.data.texteChoix(ch), color = Color.White, fontSize = 15.sp)
                                Text(ch.titre, color = Couleurs.grisFonce, fontSize = 13.sp, maxLines = 2, modifier = Modifier.padding(top = 4.dp))
                                fr.pdfl.tv.data.textePlace(dv)?.let { Text(it, color = if (it.contains("pas assez")) Couleurs.rouge else Color(0xFFBBBBBB), fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp)) }
                            }
                            if (x.absent && tl == null && dv != null && dv.versions == 0) {
                                Spacer(Modifier.height(14.dp))
                                Text(fr.pdfl.tv.data.texteSortie(dv), color = Color.White, fontSize = 16.sp)
                                Text(if (dv.surveille) "C411 est vérifié toutes les 30 min : le film se téléchargera tout seul et tu seras prévenu."
                                    else "« Télécharger dès que disponible » : il se téléchargera tout seul dès sa sortie sur C411, et tu seras prévenu.",
                                    color = Couleurs.grisFonce, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                            }
                            if (messageTel.isNotEmpty()) Text(messageTel, color = Couleurs.gris, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
                            if (voirReleases) Column(Modifier.padding(top = 14.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xEE181818)).padding(8.dp)) {
                                val l = releases
                                when {
                                    l == null -> Text("Recherche sur C411…", color = Couleurs.gris, fontSize = 14.sp, modifier = Modifier.padding(8.dp))
                                    l.isEmpty() -> Text("Aucune release trouvée sur C411.", color = Couleurs.gris, fontSize = 14.sp, modifier = Modifier.padding(8.dp))
                                    else -> l.take(15).forEach { r ->
                                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(5.dp)).main().clickable { telecharger(r.guid, false) }.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                            Text((if (r.conseille) "★ " else "") + r.resume + " · " + fr.pdfl.tv.data.tailleLisible(r.taille) + " · ${r.sources} sources" + (r.refus?.let { " — $it" } ?: ""),
                                                color = if (r.refus != null) Couleurs.grisFonce else Color.White, fontSize = 14.sp, fontWeight = if (r.conseille) FontWeight.Bold else FontWeight.Normal)
                                            Text(r.titre, color = Couleurs.grisFonce, fontSize = 11.sp, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                // ---- résumé + distribution ----
                item(key = "resume") {
                    Row(Modifier.padding(horizontal = 56.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(48.dp)) {
                        Column(Modifier.weight(0.62f)) {
                            if (x.slogan.isNotEmpty()) Text(x.slogan, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
                            Text(x.resume, color = Color(0xFFE5E5E5), fontSize = 17.sp, lineHeight = 25.sp)
                            if (x.estFilm && v != null) {
                                Spacer(Modifier.height(18.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    if (versions.size > 1) Choix("Version", v.badges.joinToString(" · ") { it.t }.ifEmpty { v.nom },
                                        versions.map { it.id to (it.badges.joinToString(" · ") { b -> b.t }.ifEmpty { it.nom }) }, v.id) { c ->
                                        version = c; audio = null; sous = null; memoriser(c, null, null)
                                    }
                                    Choix("Audio", audioPiste?.let { Pistes.nomAudio(it) } ?: "—",
                                        pistes.filter { it.Type == "Audio" }.map { it.Index.toString() to Pistes.nomAudio(it) }, audioPiste?.Index?.toString()) { c ->
                                        val a = c.toInt(); audio = a
                                        // règle de la maison : les sous-titres suivent la langue de l'audio
                                        val st = Pistes.sousTitreSelon(pistes, pistes.firstOrNull { it.Type == "Audio" && it.Index == a })?.Index ?: -1
                                        sous = st; memoriser(v.id, a, st)
                                    }
                                    Choix("Sous-titres", sousPiste?.let { Pistes.nomSousTitre(it) } ?: "Aucun",
                                        listOf("-1" to "Aucun") + pistes.filter { it.Type == "Subtitle" }.map { it.Index.toString() to Pistes.nomSousTitre(it) },
                                        (sousPiste?.Index ?: -1).toString()) { c -> sous = c.toInt(); memoriser(v.id, audioPiste?.Index, c.toInt()) }
                                }
                            }
                        }
                        Column(Modifier.weight(0.38f)) {
                            val acteurs = x.casting.take(6).joinToString(", ") { it.nom }
                            if (acteurs.isNotEmpty()) Infos("Distribution", acteurs)
                            val par = if (x.estSerie) x.createurs.joinToString(", ").ifEmpty { null } else x.realisateur
                            if (par != null) Infos(if (x.estSerie) "Création" else "Réalisation", par)
                            if (x.genres.isNotEmpty()) Infos("Genres", x.genres.joinToString(", "))
                        }
                    }
                }
                // ---- sport : résultat caché, compositions sur le terrain ----
                detailsSport?.let { d ->
                    if (x.sport != null && (d.resultat != null || d.compos.size == 2)) item(key = "resultat") {
                        fr.pdfl.tv.sport.SectionResultatSport(d, { url, m -> AsyncImage(url, null, contentScale = ContentScale.Fit, modifier = m) }, tele = false, marge = 56.dp, revele = revele)
                    }
                }
                // ---- téléchargement saison par saison (administrateur) ----
                val sdl = x.serieDl
                if (x.estSerie && sdl != null && sdl.saisons.isNotEmpty()) item {
                    Column(Modifier.padding(horizontal = 56.dp, vertical = 10.dp)) {
                        Text("Télécharger saison par saison", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 10.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(sdl.saisons, key = { "dl" + it.numero }) { s -> CarteSaisonDl(s) { telechargerSerie(s.numero) } }
                        }
                    }
                }
                // ---- épisodes ----
                if (x.estSerie && x.saisons.isNotEmpty()) item {
                    Column(Modifier.padding(horizontal = 56.dp, vertical = 16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Épisodes", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            val s = x.saisons.firstOrNull { it.numero == saison }
                            Choix("Saison", s?.nom?.ifEmpty { null } ?: "Saison ${saison ?: 1}",
                                x.saisons.map { it.numero.toString() to (it.nom.ifEmpty { if (it.numero == 0) "Bonus" else "Saison ${it.numero}" } + " (${it.episodes} ép.)") },
                                saison?.toString()) { c -> saison = c.toInt() }
                        }
                        Spacer(Modifier.height(10.dp))
                        episodes.forEach { ep -> LigneEpisode(ep) { if (!x.absent) Lecteur.lancer(listOf(ep.id), debut = if (ep.vu) 0L else reprise(ep.position)) } }
                    }
                }
                if (x.estSaga) item { GrilleSaga(x.films) { pile.aller(Ecran.Fiche(it.id)) } }
                val sg = x.saga
                if (sg != null && sg.films.isNotEmpty()) item { Rangee("${nomSaga(sg.nom)} : la saga", sg.films, lire = ::lireVignette) { pile.aller(Ecran.Fiche(it.id)) } }
                if (x.casting.isNotEmpty()) item {
                    Column(Modifier.padding(bottom = 22.dp)) {
                        Text("Distribution", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(start = 56.dp, bottom = 12.dp))
                        LazyRow(contentPadding = PaddingValues(horizontal = 56.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                            items(x.casting.take(20)) { p ->
                                Column(Modifier.width(120.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(Modifier.size(104.dp).clip(CircleShape).background(Couleurs.carte), contentAlignment = Alignment.Center) {
                                        if (p.photo != null) AsyncImage(p.photo, p.nom, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                        else Text(p.nom.take(1), color = Couleurs.gris, fontSize = 36.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Text(p.nom, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 2, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
                                    Text(p.role, color = Couleurs.grisFonce, fontSize = 13.sp, maxLines = 1, textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }
                }
                item { Rangee("Titres similaires", similaires, lire = ::lireVignette) { ouvrir(pile, it) } }
            }
        }
        Retour(pile)
        ClocheEtProfil(pile, Modifier.align(Alignment.TopEnd).padding(top = 18.dp, end = 30.dp))
    }
}

@Composable
private fun Infos(t: String, v: String) {
    Text(buildString { append(t); append(" : ") }, color = Couleurs.grisFonce, fontSize = 15.sp)
    Text(v, color = Color(0xFFDDDDDD), fontSize = 15.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 10.dp))
}

@Composable
fun Retour(pile: Pile) {
    Box(Modifier.padding(20.dp).size(46.dp).clip(CircleShape).background(Color(0x99000000)).main().clickable { pile.retour() },
        contentAlignment = Alignment.Center) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour", tint = Color.White, modifier = Modifier.size(28.dp))
    }
}

/** Ligne d'épisode façon Netflix : numéro, image, titre, durée, résumé. */
@Composable
private fun LigneEpisode(ep: Episode, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val survol by source.collectIsHoveredAsState()
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(if (survol) Color(0xFF2A2A2A) else Color.Transparent)
            .hoverable(source).main().clickable(interactionSource = source, indication = null) { onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(ep.numero.toString(), color = Couleurs.gris, fontSize = 24.sp, modifier = Modifier.width(48.dp))
        Box(Modifier.width(220.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(4.dp)).background(Couleurs.carte)
            .then(if (survol) Modifier.border(2.dp, Color.White, RoundedCornerShape(4.dp)) else Modifier)) {
            ep.vignette?.let { AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
            if (survol) Box(Modifier.align(Alignment.Center).size(44.dp).clip(CircleShape).background(Color(0xAA000000)).border(2.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center) { Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(30.dp)) }
            if (ep.progression > 0.01f && !ep.vu) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color(0x66FFFFFF))) {
                Box(Modifier.fillMaxWidth(ep.progression).height(4.dp).background(Couleurs.rouge))
            }
            if (ep.vu) Icon(Icons.Filled.Visibility, "vu", tint = Color.White, modifier = Modifier.align(Alignment.TopEnd).padding(5.dp).size(18.dp))
        }
        Spacer(Modifier.width(20.dp))
        Column(Modifier.weight(1f)) {
            Row {
                Text(ep.titre, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(duree(ep.duree), color = Couleurs.gris, fontSize = 15.sp)
            }
            Spacer(Modifier.height(6.dp))
            Text(ep.resume, color = Couleurs.gris, fontSize = 14.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, lineHeight = 20.sp)
        }
    }
}


/** Films d'une saga : sur plusieurs lignes (toute la saga visible, comme les grilles Films / Séries). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun GrilleSaga(films: List<fr.pdfl.tv.data.Vignette>, ouvrir: (fr.pdfl.tv.data.Vignette) -> Unit) {
    Column(Modifier.padding(bottom = 26.dp)) {
        Text("Films de la saga", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(start = 56.dp, bottom = 12.dp))
        // autant de colonnes que la largeur en permet (cartes de 260 à ~340), les cartes s'élargissent pour remplir la ligne
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 56.dp)) {
            val ecart = 12
            val dispo = maxWidth.value.toInt()
            val colonnes = ((dispo + ecart) / (260 + ecart)).coerceAtLeast(1)
            val largeur = (dispo - ecart * (colonnes - 1)) / colonnes
            Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                films.chunked(colonnes).forEach { ligne ->
                    Row(horizontalArrangement = Arrangement.spacedBy(ecart.dp)) {
                        ligne.forEach { f -> Carte(f, largeur, lire = ::lireVignette) { ouvrir(it) } }
                    }
                }
            }
        }
    }
}


/** Une saison : état sur le NAS / en téléchargement ; bouton pour télécharger ce qui manque. */
@Composable
private fun CarteSaisonDl(s: fr.pdfl.tv.data.SaisonDl, onClick: () -> Unit) {
    Column(Modifier.width(250.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF1C1C1F)).padding(12.dp)) {
        Text(s.nom.ifEmpty { "Saison ${s.numero}" }, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(s.texte, color = when (s.etat) { "complet" -> Color(0xFF4ADE80); "en cours" -> Color(0xFFC084FC); else -> Couleurs.gris },
            fontSize = 13.sp, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
        if (s.etat == "en cours") Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x44888888))) {
            Box(Modifier.fillMaxWidth(s.progression.coerceIn(0f, 1f)).height(5.dp).background(Couleurs.rouge))
        }
        if (s.telechargeable) Box(Modifier.padding(top = 8.dp)) { Bouton("Télécharger la saison", Icons.Filled.Download, onClick = onClick) }
    }
}
