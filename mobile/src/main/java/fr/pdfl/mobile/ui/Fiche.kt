@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package fr.pdfl.mobile.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import fr.pdfl.mobile.App
import fr.pdfl.mobile.player.lancer
import fr.pdfl.tv.data.CompteC411
import fr.pdfl.tv.data.Disponibilite
import fr.pdfl.tv.data.Episode
import fr.pdfl.tv.data.Fiche
import fr.pdfl.tv.data.Piste
import fr.pdfl.tv.data.Pistes
import fr.pdfl.tv.data.ResultatTmdb
import fr.pdfl.tv.data.Vignette
import fr.pdfl.tv.data.tailleLisible
import fr.pdfl.tv.data.texteChoix
import fr.pdfl.tv.data.textePlace
import fr.pdfl.tv.data.texteSortie
import fr.pdfl.tv.data.texteTelechargement
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Reprise : 5 secondes avant l'endroit où on s'est arrêté. */
private fun reprise(position: Int) = (position - 5L).coerceAtLeast(0L)
private fun nomSaga(n: String) = n.replace(Regex("\\s*[-–—:]\\s*saga\\b.*$", RegexOption.IGNORE_CASE), "")

@Composable
fun EcranFiche(pile: Pile, id: String) {
    val ctx = LocalContext.current
    val portee = rememberCoroutineScope()
    val admin = App.serveur.profil?.admin == true
    var f by remember(id) { mutableStateOf<Fiche?>(null) }
    var erreur by remember(id) { mutableStateOf("") }
    var similaires by remember(id) { mutableStateOf<List<Vignette>>(emptyList()) }
    var saison by rememberSaveable(id) { mutableStateOf<Int?>(null) }
    var episodes by remember(id) { mutableStateOf<List<Episode>>(emptyList()) }
    var rafraichir by remember(id) { mutableIntStateOf(0) }
    // sport : résultat (caché jusqu'au toucher) et compositions
    var detailsSport by remember(id) { mutableStateOf<fr.pdfl.tv.data.DetailsSport?>(null) }
    val revele = remember(id) { mutableStateOf(false) }
    var version by remember(id) { mutableStateOf<String?>(null) }
    var audio by remember(id) { mutableStateOf<Int?>(null) }
    var sous by remember(id) { mutableStateOf<Int?>(null) }      // -1 = aucun, null = règle de la maison
    var choix by remember { mutableStateOf<String?>(null) }      // fenêtre ouverte : version, audio, sous, supprimer, identifier
    var resumeComplet by remember { mutableStateOf(false) }
    var bandeLocale by remember { mutableStateOf<String?>(null) }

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
    LaunchedEffect(id, f?.sport != null) { if (f?.sport != null) runCatching { App.bib.detailsSport(id) }.onSuccess { detailsSport = it } }
    LaunchedEffect(saison, rafraichir) { val n = saison ?: return@LaunchedEffect; episodes = runCatching { App.bib.episodes(id, n) }.getOrDefault(emptyList()) }
    // retour du lecteur : position et « vu » ont changé
    androidx.lifecycle.compose.LifecycleResumeEffect(id) { if (f != null) rafraichir++; onPauseOrDispose { } }
    val agir: (suspend () -> Fiche) -> Unit = { a -> portee.launch { runCatching { a() }.onSuccess { f = it } } }

    // téléchargement (C411 → qBittorrent)
    var messageTel by remember(id) { mutableStateOf("") }
    var dispo by remember(id) { mutableStateOf<Disponibilite?>(null) }
    var relireDispo by remember(id) { mutableIntStateOf(0) }
    LaunchedEffect(id, f?.telechargeable, relireDispo) {
        if (f?.telechargeable == true) runCatching { App.bib.disponibilite(id) }.onSuccess { dispo = it }.onFailure { messageTel = it.message ?: "erreur" }
    }
    LaunchedEffect(f?.telechargement?.actif) { while (f?.telechargement?.actif == true) { delay(3000); rafraichir++ } }
    // série : saisons en téléchargement → fiche relue toutes les 5 s
    val serieEnCours = f?.serieDl?.saisons?.any { it.etat == "en cours" } == true
    LaunchedEffect(serieEnCours) { while (f?.serieDl?.saisons?.any { it.etat == "en cours" } == true) { delay(5000); rafraichir++ } }
    val telechargerSerie: (Int?) -> Unit = { n ->
        messageTel = "Recherche sur C411…"
        portee.launch {
            runCatching { App.bib.telechargerSerie(id, n) }
                .onSuccess { messageTel = if (n == null) "Série suivie : ce qui manque se télécharge, puis chaque nouvel épisode dès sa sortie sur C411." else ""; rafraichir++ }
                .onFailure { messageTel = it.message ?: "erreur" }
        }
    }
    val arreterSuivi: () -> Unit = { portee.launch { runCatching { App.bib.surveiller(id, false) }; rafraichir++ } }
    LaunchedEffect(f?.demande != null) { while (f?.demande != null) { delay(10_000); rafraichir++ } }
    var compte by remember(id) { mutableStateOf<CompteC411?>(null) }
    LaunchedEffect(id, f?.telechargeable, rafraichir) { if (f?.telechargeable == true) runCatching { App.bib.compteC411() }.onSuccess { compte = it } }
    val telecharger: (Boolean) -> Unit = { gratuit ->
        messageTel = "Recherche sur C411…"
        portee.launch { runCatching { App.bib.telecharger(id, null, gratuit) }.onSuccess { messageTel = ""; rafraichir++ }.onFailure { messageTel = it.message ?: "erreur" } }
    }

    val x = f
    if (x == null) {
        Box(Modifier.fillMaxSize().statusBarsPadding()) {
            IconButton({ pile.retour() }, Modifier.padding(4.dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") }
            Chargement(erreur) { erreur = ""; rafraichir++ }
        }
        return
    }
    val versions = x.versions
    val v = versions.firstOrNull { it.id == version } ?: versions.firstOrNull()
    val pistes: List<Piste> = v?.pistes ?: emptyList()
    val audioPiste = pistes.firstOrNull { it.Type == "Audio" && it.Index == audio } ?: Pistes.audioParDefaut(pistes)
    val sousPiste: Piste? = if (sous == -1) null else pistes.firstOrNull { it.Type == "Subtitle" && it.Index == sous } ?: Pistes.sousTitreSelon(pistes, audioPiste)
    val memoriser: (Int?, Int?) -> Unit = { a, st -> portee.launch { runCatching { App.bib.memoriserChoix(id, v?.id, a, st ?: -1) } } }
    val yt = x.bandeAnnonce ?: x.bandesAnnonces.firstOrNull()?.yt

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            // ---- image du haut ----
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 10f)) {
                val jaq = x.sport
                if (jaq != null && (x.fondGrand ?: x.fond) == null) fr.pdfl.tv.sport.JaquetteSport(jaq, Modifier.fillMaxSize())        // sport : jaquette de la ligue
                else AsyncImage(x.fondGrand ?: x.fond, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x88000000), 0.25f to Color.Transparent, 0.6f to Color.Transparent, 1f to Couleurs.fond)))
                if (x.logo != null) AsyncImage(x.logo, x.titre, contentScale = ContentScale.Fit, alignment = Alignment.BottomStart,
                    modifier = Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = 4.dp).height(70.dp).fillMaxWidth(0.65f))
            }
            Column(Modifier.padding(horizontal = 16.dp)) {
                if (x.logo == null) Text(x.titre, fontSize = 26.sp, fontWeight = FontWeight.Black, lineHeight = 30.sp)
                val annees = if (x.estSerie && x.anneeFin != null && x.anneeFin != x.annee) "${x.annee ?: ""}–${x.anneeFin}" else x.annee?.toString()
                val longueur = when {
                    x.estSaga -> x.films.size.let { if (it > 0) "$it films" else "" }
                    x.estSerie -> x.saisons.count { it.numero > 0 }.let { if (it > 0) "$it saison${if (it > 1) "s" else ""}" else "" }
                    else -> duree(x.duree)
                }
                LigneMetaPdfl(x.note, annees, x.age, longueur, x.notes, Modifier.padding(top = 8.dp))
                if (x.genres.isNotEmpty()) Text(x.genres.take(4).joinToString(" · "), color = Couleurs.grisFonce, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
                val b = if (v != null && versions.size > 1) v.badges else x.badges
                if (b.isNotEmpty()) BadgesPdfl(b, Modifier.padding(top = 10.dp))

                // ---- bouton principal ----
                Spacer(Modifier.height(14.dp))
                val enCours = x.estFilm && x.position > 0 && !x.vu
                val tl = x.telechargement
                when {
                    x.absent && tl?.actif == true && !admin -> GrosBouton("Téléchargement en cours", Icons.Filled.Download, false) {}
                    x.absent && tl?.actif == true -> GrosBouton("Annuler le téléchargement", Icons.Filled.Close, false) { portee.launch { runCatching { App.bib.annulerTelechargement(id) }; rafraichir++ } }
                    x.absent && x.estSerie && x.serieDl != null -> {
                        val suivie = x.serieDl?.suivie == true
                        GrosBouton(if (suivie) "Série suivie (arrêter)" else "Télécharger la série", if (suivie) Icons.Filled.Check else Icons.Filled.Download, !suivie) {
                            if (suivie) arreterSuivi() else telechargerSerie(null)
                        }
                    }
                    x.absent && x.surveille && !admin -> GrosBouton("Téléchargé dès sa sortie", Icons.Filled.Check, false) {}
                    x.absent && x.demandable -> {
                        val moi = x.demande?.moi == true
                        GrosBouton(if (moi) "Demande envoyée (retirer)" else if (x.estSerie) "Demander cette série" else "Demander ce film", if (moi) Icons.Filled.Check else Icons.Filled.Add, !moi) {
                            portee.launch { runCatching { App.bib.demander(id, !moi) }.onFailure { messageTel = it.message ?: "erreur" }; rafraichir++ }
                        }
                    }
                    x.absent && x.telechargeable && dispo == null -> GrosBouton("Recherche sur C411…", Icons.Filled.Schedule, false) {}
                    x.absent && x.telechargeable && dispo?.versions == 0 -> {
                        val d = dispo!!
                        Text("Pas encore disponible", fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
                        GrosBouton(if (d.surveille) "Téléchargement automatique prévu" else "Télécharger dès que disponible",
                            if (d.surveille) Icons.Filled.Check else Icons.Filled.NotificationsActive, !d.surveille) {
                            portee.launch { runCatching { App.bib.surveiller(id, !d.surveille) }.onFailure { messageTel = it.message ?: "erreur" }; relireDispo++ }
                        }
                    }
                    x.absent && x.telechargeable -> {
                        GrosBouton("Télécharger", Icons.Filled.Download) { telecharger(false) }
                        val cp = compte
                        if (cp != null && cp.proposer && dispo?.choix?.gratuit != true && x.sport == null)
                            GrosBouton("Avec un DL gratuit" + (cp.dl?.let { " ($it)" } ?: ""), Icons.Filled.Download, false, Modifier.padding(top = 8.dp)) { telecharger(true) }
                    }
                    x.absent -> GrosBouton("Pas encore sur le NAS", Icons.Filled.CloudOff, false) {}
                    x.estSerie -> {
                        val ep = x.suivant
                        GrosBouton(if (ep != null) "${if (ep.position > 0) "Reprendre" else "Lecture"} S${ep.saison} É${ep.numero}" else "Lecture", Icons.Filled.PlayArrow) {
                            if (ep != null) lancer(ctx, listOf(ep.id), debut = reprise(ep.position)) else episodes.firstOrNull()?.let { lancer(ctx, listOf(it.id)) }
                        }
                    }
                    x.estSaga -> GrosBouton("Lecture", Icons.Filled.PlayArrow) {
                        val l = x.films; val k = l.indexOfFirst { !it.vu }.coerceAtLeast(0)
                        if (l.isNotEmpty()) lancer(ctx, l.drop(k).map { it.id }, debut = if (l[k].progression > 0f) -1L else 0L)
                    }
                    else -> {
                        GrosBouton(if (enCours) "Reprendre" else "Lecture", Icons.Filled.PlayArrow) {
                            lancer(ctx, listOf(x.id), v?.id, audioPiste?.Index, sousPiste?.Index ?: -1, if (enCours) reprise(x.position) else 0L)
                        }
                        if (enCours) {
                            LinearProgressIndicator({ x.progression.coerceIn(0f, 1f) }, Modifier.padding(top = 8.dp).fillMaxWidth(), color = Couleurs.rose, trackColor = Color(0x33FFFFFF))
                            GrosBouton("Recommencer", Icons.Filled.Replay, false, Modifier.padding(top = 8.dp)) {
                                lancer(ctx, listOf(x.id), v?.id, audioPiste?.Index, sousPiste?.Index ?: -1, 0L)
                            }
                        }
                    }
                }

                // ---- petites actions ----
                // même ordre que le PC et la TV : bande-annonce, vu, 👍, 👎, puis ⋮ (options du film, administrateur)
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    if (yt != null) Action(Icons.Filled.Movie, "Bande-annonce", false) {
                        if (x.bandeAnnonceLocale && yt == x.bandeAnnonce) bandeLocale = yt
                        else runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$yt"))) }
                    }
                    if (!x.absent) Action(if (x.vu) Icons.Filled.Visibility else Icons.Outlined.VisibilityOff, if (x.vu) "Vu" else "Pas vu", x.vu) { agir { App.bib.marquerVu(id, !x.vu) } }
                    Action(if (x.maNote == 1) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp, "J'aime", x.maNote == 1) { agir { App.bib.noter(id, if (x.maNote == 1) 0 else 1) } }
                    Action(if (x.maNote == -1) Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown, "Pas pour moi", x.maNote == -1) { agir { App.bib.noter(id, if (x.maNote == -1) 0 else -1) } }
                    if ((x.estFilm || x.estSerie) && !x.absent && admin) Box {
                        var menu by remember { mutableStateOf(false) }
                        Action(Icons.Filled.MoreVert, "Options", false) { menu = true }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem({ Text(if (x.estSerie) "Mauvaise série ?" else "Mauvais film ?") }, { menu = false; choix = "identifier" }, leadingIcon = { Icon(Icons.Filled.Edit, null) })
                            if (x.estSerie && saison != null) DropdownMenuItem({ Text("Supprimer la saison $saison du NAS", color = Couleurs.rose) }, { menu = false; choix = "supprimerSaison" },
                                leadingIcon = { Icon(Icons.Filled.Delete, null, tint = Couleurs.rose) })
                            DropdownMenuItem({ Text(if (x.estSerie) "Supprimer la série du NAS" else "Supprimer du NAS", color = Couleurs.rose) }, { menu = false; choix = "supprimer" },
                                leadingIcon = { Icon(Icons.Filled.Delete, null, tint = Couleurs.rose) })
                        }
                    }
                }

                // ---- téléchargement : demande, version choisie, sortie, avancement ----
                val dm = x.demande
                if (x.absent && dm != null && tl?.actif != true) Text(
                    if (admin) "Demandé par " + dm.noms.joinToString(", ") + " : accepte-la dans Téléchargements, ou télécharge directement."
                    else "Ta demande est envoyée : l'administrateur va la valider. Tu seras prévenu.", color = Couleurs.violet, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
                val dv = dispo
                val ch = dv?.choix
                if (x.absent && tl == null && x.telechargeable && ch != null && dv != null && dv.versions > 0) Column(Modifier.padding(top = 10.dp)) {
                    Text("Version qui sera téléchargée : " + texteChoix(ch), fontSize = 14.sp)
                    Text(ch.titre, color = Couleurs.grisFonce, fontSize = 11.sp, maxLines = 2, modifier = Modifier.padding(top = 2.dp))
                    textePlace(dv)?.let { Text(it, color = if (it.contains("pas assez")) Couleurs.rose else Color(0xFFBBBBBB), fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp)) }
                }
                if (x.absent && tl == null && dv != null && dv.versions == 0) Column(Modifier.padding(top = 10.dp)) {
                    Text(texteSortie(dv), fontSize = 14.sp)
                    Text(if (dv.surveille) "C411 est vérifié toutes les 30 min : le film se téléchargera tout seul et tu seras prévenu."
                        else "« Télécharger dès que disponible » : il se téléchargera tout seul dès sa sortie sur C411, et tu seras prévenu.",
                        color = Couleurs.grisFonce, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                }
                if (x.absent && tl != null) Column(Modifier.padding(top = 10.dp)) {
                    Text(texteTelechargement(tl), color = if (tl.etat == "erreur") Couleurs.rose else Color.White, fontSize = 14.sp)
                    if (tl.actif) LinearProgressIndicator({ tl.progression.coerceIn(0f, 1f) }, Modifier.padding(top = 6.dp).fillMaxWidth(), color = Couleurs.rose, trackColor = Color(0x33FFFFFF))
                    Text(tl.release + if (tl.taille > 0) " · ${tailleLisible(tl.taille)}" else "", color = Couleurs.grisFonce, fontSize = 11.sp, maxLines = 2, modifier = Modifier.padding(top = 4.dp))
                }
                if (messageTel.isNotEmpty()) Text(messageTel, color = Couleurs.gris, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))

                // ---- série : suivre / saison par saison (administrateur) ----
                val sdl = x.serieDl
                if (x.estSerie && sdl != null) Column(Modifier.padding(top = 12.dp)) {
                    if (!x.absent) {
                        val suivie = sdl.suivie
                        GrosBouton(if (suivie) "Série suivie (arrêter)" else "Suivre la série (ce qui manque + nouveaux épisodes)", if (suivie) Icons.Filled.Check else Icons.Filled.Download, false) {
                            if (suivie) arreterSuivi() else telechargerSerie(null)
                        }
                    }
                    for (sa in sdl.saisons) Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(sa.nom.ifEmpty { "Saison ${sa.numero}" }, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(sa.texte, color = when (sa.etat) { "complet" -> Color(0xFF4ADE80); "en cours" -> Couleurs.violet; else -> Couleurs.gris }, fontSize = 12.sp)
                            if (sa.etat == "en cours") LinearProgressIndicator({ sa.progression.coerceIn(0f, 1f) }, Modifier.padding(top = 4.dp).fillMaxWidth(), color = Couleurs.rose, trackColor = Color(0x33FFFFFF))
                        }
                        if (sa.telechargeable) TextButton({ telechargerSerie(sa.numero) }) { Icon(Icons.Filled.Download, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Télécharger") }
                    }
                }

                // ---- version / audio / sous-titres ----
                if (x.estFilm && v != null) FlowRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (versions.size > 1) Puce("Version", v.badges.joinToString(" · ") { it.t }.ifEmpty { v.nom }) { choix = "version" }
                    Puce("Audio", audioPiste?.let { Pistes.nomAudio(it) } ?: "—") { choix = "audio" }
                    Puce("Sous-titres", sousPiste?.let { Pistes.nomSousTitre(it) } ?: "Aucun") { choix = "sous" }
                }

                // ---- résumé ----
                if (x.slogan.isNotEmpty()) Text(x.slogan, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(top = 14.dp))
                if (x.resume.isNotEmpty()) Text(x.resume, color = Color(0xFFE5E5E5), fontSize = 14.sp, lineHeight = 20.sp, maxLines = if (resumeComplet) Int.MAX_VALUE else 4,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp).clickable { resumeComplet = !resumeComplet })
                val acteurs = x.casting.take(4).joinToString(", ") { it.nom }
                if (acteurs.isNotEmpty()) Text("Avec : $acteurs", color = Couleurs.grisFonce, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                val par = if (x.estSerie) x.createurs.joinToString(", ").ifEmpty { null } else x.realisateur
                if (par != null) Text((if (x.estSerie) "Créée par : " else "Réalisé par : ") + par, color = Couleurs.grisFonce, fontSize = 12.sp)
            }

            // ---- sport : résultat caché, compositions sur le terrain ----
            detailsSport?.let { d ->
                if (x.sport != null) fr.pdfl.tv.sport.SectionResultatSport(d, { url, m -> AsyncImage(url, null, contentScale = ContentScale.Fit, modifier = m) },
                    tele = false, marge = 16.dp, revele = revele, modifier = Modifier.padding(top = 12.dp))
            }

            // ---- saisons et épisodes ----
            if (x.estSerie && x.saisons.isNotEmpty()) {
                LazyRow(Modifier.padding(top = 16.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(x.saisons) { s ->
                        FilterChip(s.numero == saison, { saison = s.numero }, { Text(s.nom.ifEmpty { if (s.numero == 0) "Bonus" else "Saison ${s.numero}" }) })
                    }
                }
                episodes.forEach { ep -> LigneEpisode(ep) { if (!x.absent) lancer(ctx, listOf(ep.id), debut = if (ep.vu) 0L else reprise(ep.position)) } }
            }
            if (x.estSaga) Rangee("Films de la saga", x.films) { pile.fiche(it) }
            val sg = x.saga
            if (sg != null && sg.films.isNotEmpty()) Rangee("${nomSaga(sg.nom)} : la saga", sg.films) { pile.fiche(it) }
            if (x.casting.isNotEmpty()) {
                TitreSection("Distribution")
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(x.casting.take(20)) { p ->
                        Column(Modifier.width(84.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(72.dp).clip(CircleShape).background(Couleurs.carte), contentAlignment = Alignment.Center) {
                                if (p.photo != null) AsyncImage(p.photo, p.nom, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                else Text(p.nom.take(1), color = Couleurs.gris, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                            }
                            Text(p.nom, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 2, textAlign = TextAlign.Center, lineHeight = 14.sp, modifier = Modifier.padding(top = 4.dp))
                            Text(p.role, color = Couleurs.grisFonce, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
            Rangee("Titres similaires", similaires) { pile.fiche(it) }
            Spacer(Modifier.height(32.dp))
        }
        // flèche retour par-dessus l'image
        IconButton({ pile.retour() }, Modifier.statusBarsPadding().padding(6.dp).clip(CircleShape).background(Color(0x66000000))) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour", tint = Color.White)
        }
    }

    // ---- fenêtres ----
    when (choix) {
        "version" -> FenetreChoix("Version", versions.map { it.id to (it.badges.joinToString(" · ") { b -> b.t }.ifEmpty { it.nom }) }, v?.id, { choix = null }) { c ->
            version = c; audio = null; sous = null
            portee.launch { runCatching { App.bib.memoriserChoix(id, c, null, null) } }
        }
        "audio" -> FenetreChoix("Audio", pistes.filter { it.Type == "Audio" }.map { it.Index.toString() to Pistes.nomAudio(it) }, audioPiste?.Index?.toString(), { choix = null }) { c ->
            val a = c.toInt(); audio = a
            // règle de la maison : les sous-titres suivent la langue de l'audio
            val st = Pistes.sousTitreSelon(pistes, pistes.firstOrNull { it.Type == "Audio" && it.Index == a })?.Index ?: -1
            sous = st; memoriser(a, st)
        }
        "sous" -> FenetreChoix("Sous-titres", listOf("-1" to "Aucun") + pistes.filter { it.Type == "Subtitle" }.map { it.Index.toString() to Pistes.nomSousTitre(it) },
            (sousPiste?.Index ?: -1).toString(), { choix = null }) { c -> val st = c.toInt(); sous = st; memoriser(audioPiste?.Index, st) }
        "supprimer", "supprimerSaison" -> { val sa = if (choix == "supprimerSaison") saison else null
          AlertDialog({ choix = null }, title = { Text(if (sa != null) "Supprimer la saison $sa de « ${x.titre} » du NAS ?" else "Supprimer « ${x.titre} » du NAS ?") },
            text = { Text(if (x.estSerie && sa == null) "Tous les épisodes, dossiers et torrents seront supprimés définitivement ; la série ne sera plus suivie." else "Fichiers, dossier et torrent seront supprimés définitivement.") },
            confirmButton = { TextButton({
                choix = null; messageTel = "Suppression…"
                portee.launch {
                    runCatching { App.bib.supprimerFilm(x.id, sa) }
                        .onSuccess { b ->
                            if (sa == null) Cache.retirer(x.id)
                            if (b.erreurs.isNotEmpty()) messageTel = "Suppression incomplète : " + b.erreurs.joinToString(" ; ")
                            else if (sa != null) { delay(4000); Cache.vider(); pile.retour(); pile.aller(Ecran.Fiche(x.id)) }      // fiche relue sans la saison
                            else pile.retour() }
                        .onFailure { messageTel = it.message ?: "erreur" }
                }
            }, colors = ButtonDefaults.textButtonColors(contentColor = Couleurs.rose)) { Text("Supprimer") } },
            dismissButton = { TextButton({ choix = null }) { Text("Annuler") } }) }
        "identifier" -> FenetreIdentifier(x.titre, versions.firstOrNull()?.nom ?: "", { choix = null }, serie = x.estSerie) { r ->
            choix = null; messageTel = "Nouvelle analyse…"
            portee.launch {
                runCatching { App.bib.identifierEtAttendre(x.id, r.tmdb) }
                    .onSuccess { n -> Cache.vider(); pile.retour(); pile.aller(Ecran.Fiche(n)) }
                    .onFailure { messageTel = it.message ?: "erreur" }
            }
        }
    }
    bandeLocale?.let { b -> fr.pdfl.mobile.player.BandeAnnonceNas(b) { bandeLocale = null } }
}

@Composable
private fun GrosBouton(texte: String, icone: ImageVector, principal: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(onClick, modifier.fillMaxWidth().height(46.dp), shape = RoundedCornerShape(6.dp),
        colors = if (principal) ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
        else ButtonDefaults.buttonColors(containerColor = Color(0xFF2E2E33), contentColor = Color.White)) {
        Icon(icone, null, Modifier.size(22.dp)); Spacer(Modifier.width(8.dp)); Text(texte, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
    }
}

@Composable
private fun Action(icone: ImageVector, texte: String, actif: Boolean, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(8.dp)).clickable { onClick() }.padding(horizontal = 6.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icone, texte, tint = if (actif) Couleurs.rose else Color.White, modifier = Modifier.size(24.dp))
        Text(texte, fontSize = 10.sp, color = Couleurs.gris, modifier = Modifier.padding(top = 3.dp), maxLines = 1)
    }
}

@Composable
private fun Puce(titre: String, valeur: String, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(8.dp)).background(Couleurs.carte).clickable { onClick() }.padding(horizontal = 12.dp, vertical = 7.dp)) {
        Text(titre, color = Couleurs.grisFonce, fontSize = 10.sp)
        Text(valeur, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 260.dp))
    }
}

@Composable
private fun LigneEpisode(ep: Episode, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(130.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(6.dp)).background(Couleurs.carte)) {
                ep.vignette?.let { AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                Icon(Icons.Filled.PlayCircleOutline, null, tint = Color(0xDDFFFFFF), modifier = Modifier.align(Alignment.Center).size(32.dp))
                if (ep.progression > 0.01f && !ep.vu) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color(0x66FFFFFF))) {
                    Box(Modifier.fillMaxWidth(ep.progression.coerceIn(0f, 1f)).fillMaxHeight().background(Couleurs.rose))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("${ep.numero}. ${ep.titre}", fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(duree(ep.duree) + if (ep.vu) "  ·  vu ✓" else "", color = Couleurs.grisFonce, fontSize = 12.sp)
            }
        }
        if (ep.resume.isNotEmpty()) Text(ep.resume, color = Couleurs.gris, fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, lineHeight = 16.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

/** Liste de choix (version, audio, sous-titres). */
@Composable
fun FenetreChoix(titre: String, options: List<Pair<String, String>>, actuel: String?, fermer: () -> Unit, choisir: (String) -> Unit) {
    ModalBottomSheet(fermer, containerColor = Color(0xFF1A1A1D)) {
        Text(titre, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 20.dp, bottom = 8.dp))
        LazyColumn(Modifier.padding(bottom = 24.dp)) {
            items(options) { (k, t) ->
                Row(Modifier.fillMaxWidth().clickable { choisir(k); fermer() }.padding(horizontal = 20.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (k == actuel) "✓" else "", color = Couleurs.rose, fontWeight = FontWeight.Bold, modifier = Modifier.width(26.dp))
                    Text(t, fontSize = 15.sp, color = if (k == actuel) Color.White else Color(0xFFDDDDDD))
                }
            }
        }
    }
}

/** Administrateur : chercher le bon film sur TMDb pour un film mal reconnu. */
@Composable
private fun FenetreIdentifier(depart: String, fichier: String, fermer: () -> Unit, serie: Boolean = false, choisir: (ResultatTmdb) -> Unit) {
    var q by remember { mutableStateOf(depart) }
    var res by remember { mutableStateOf<List<ResultatTmdb>>(emptyList()) }
    LaunchedEffect(q) { delay(500); if (q.isNotBlank()) res = runCatching { if (serie) App.bib.chercherSeriesTmdb(q) else App.bib.chercherFilmsTmdb(q) }.getOrDefault(emptyList()) }
    Dialog(fermer, DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.85f).clip(RoundedCornerShape(12.dp)).background(Color(0xFF1A1A1D)).padding(16.dp)) {
            Text("Quel est ce film ?", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            if (fichier.isNotEmpty()) Text(fichier, color = Couleurs.grisFonce, fontSize = 11.sp, maxLines = 2)
            OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(vertical = 10.dp), singleLine = true, label = { Text("Titre") })
            LazyColumn(Modifier.weight(1f)) {
                items(res) { r ->
                    Row(Modifier.fillMaxWidth().clickable { choisir(r) }.padding(vertical = 6.dp)) {
                        Box(Modifier.width(54.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(4.dp)).background(Couleurs.carte)) {
                            r.affiche?.let { AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                        }
                        Column(Modifier.padding(start = 10.dp)) {
                            Text(r.titre + (r.annee?.let { " ($it)" } ?: ""), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            if (r.titreOriginal.isNotEmpty() && r.titreOriginal != r.titre) Text(r.titreOriginal, color = Couleurs.gris, fontSize = 12.sp)
                            Text(r.resume, color = Couleurs.grisFonce, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            TextButton(fermer, Modifier.align(Alignment.End)) { Text("Annuler") }
        }
    }
}
