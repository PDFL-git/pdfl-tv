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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Movie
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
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
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import fr.pdfl.tv.App
import fr.pdfl.tv.data.Badges
import fr.pdfl.tv.data.Element
import fr.pdfl.tv.data.Piste
import fr.pdfl.tv.data.Pistes
import fr.pdfl.tv.player.LecteurActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Choix de version / audio / sous-titres retenus pour un film sur cet appareil. */
private fun memo(ctx: Context) = ctx.getSharedPreferences("pistes", Context.MODE_PRIVATE)

fun lancer(ctx: Context, ids: List<String>, source: String? = null, audio: Int? = null, sous: Int? = null, debut: Long = 0L) {
    ctx.startActivity(Intent(ctx, LecteurActivity::class.java).apply {
        putStringArrayListExtra("ids", ArrayList(ids))
        if (source != null) putExtra("source", source)
        if (audio != null) putExtra("audio", audio)
        if (sous != null) putExtra("sous", sous)
        putExtra("debut", debut)
    })
}

@Composable
fun EcranFiche(pile: Pile, id: String) {
    val ctx = LocalContext.current
    val portee = rememberCoroutineScope()
    var e by remember(id) { mutableStateOf<Element?>(null) }
    var saga by remember(id) { mutableStateOf<Element?>(null) }
    var filmsSaga by remember(id) { mutableStateOf<List<Element>>(emptyList()) }
    var similaires by remember(id) { mutableStateOf<List<Element>>(emptyList()) }
    var saisons by remember(id) { mutableStateOf<List<Element>>(emptyList()) }
    var saison by remember(id) { mutableStateOf<Element?>(null) }
    var episodes by remember(id) { mutableStateOf<List<Element>>(emptyList()) }
    var suivant by remember(id) { mutableStateOf<Element?>(null) }
    var bandeAnnonce by remember(id) { mutableStateOf<String?>(null) }
    var plein by remember(id) { mutableStateOf(false) }   // bande-annonce en grand, avec le son
    var rafraichir by remember(id) { mutableStateOf(0) }
    val fLire = remember { FocusRequester() }

    // choix de pistes (films)
    val m = memo(ctx)
    var src by remember(id) { mutableStateOf(m.getString("src_$id", null)) }
    var audio by remember(id) { mutableStateOf(m.getInt("audio_$id", Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE }) }
    var sous by remember(id) { mutableStateOf(m.getInt("sous_$id", Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE }) }
    var choix by remember { mutableStateOf<String?>(null) }   // "src", "audio", "sous" : fenêtre de choix ouverte

    LaunchedEffect(id, rafraichir) {
        val b = App.bib
        val x = runCatching { b.element(id) }.getOrNull() ?: return@LaunchedEffect
        e = x
        when {
            x.estSaga -> filmsSaga = runCatching { b.filmsDeSaga(id) }.getOrDefault(emptyList())
            x.estSerie -> {
                saisons = runCatching { b.saisons(id) }.getOrDefault(emptyList())
                suivant = runCatching { b.prochainEpisode(id) }.getOrNull()
                saison = saisons.firstOrNull { it.Id == suivant?.SeasonId } ?: saisons.firstOrNull()
            }
            else -> portee.launch {
                saga = runCatching { b.sagaDe(x) }.getOrNull()
                saga?.let { s -> filmsSaga = runCatching { b.filmsDeSaga(s.Id) }.getOrDefault(emptyList()).filter { it.Id != id } }
            }
        }
        similaires = runCatching { b.similaires(id) }.getOrDefault(emptyList())
    }
    LaunchedEffect(saison?.Id) {
        val s = saison ?: return@LaunchedEffect
        episodes = runCatching { App.bib.episodes(id, s.Id) }.getOrDefault(emptyList())
    }
    LaunchedEffect(e?.Id) { if (e != null) { delay(150); runCatching { fLire.requestFocus() } } }
    LaunchedEffect(e?.Id) {
        val x = e ?: return@LaunchedEffect
        delay(3000)
        bandeAnnonce = youtube(x)
    }
    // revenir du lecteur : la position et « vu » ont changé
    androidx.lifecycle.compose.LifecycleResumeEffect(id) {
        if (e != null) rafraichir++
        onPauseOrDispose { }
    }

    val x = e
    Box(Modifier.fillMaxSize()) {
        if (x == null) { Text("Chargement…", color = Couleurs.gris, modifier = Modifier.align(Alignment.Center)); return@Box }
        // fond
        Box(Modifier.fillMaxWidth(0.72f).fillMaxHeight(0.8f).align(Alignment.TopEnd)) {
            AsyncImage(fondDe(x, 1920), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            val yt = bandeAnnonce
            if (yt != null && !plein) BandeAnnonceFond(yt)
        }
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Couleurs.fond, 0.32f to Couleurs.fond.copy(alpha = 0.94f), 0.6f to Color.Transparent)))
        Box(Modifier.fillMaxWidth().fillMaxHeight(0.8f).background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Couleurs.fond)))

        // pistes du film (version choisie)
        val sources = x.MediaSources
        val source = sources.firstOrNull { it.Id == src } ?: sources.firstOrNull()
        val pistes: List<Piste> = source?.MediaStreams ?: emptyList()
        val audioPiste = pistes.firstOrNull { it.Type == "Audio" && it.Index == audio } ?: Pistes.audioParDefaut(pistes)
        val sousPiste: Piste? = if (sous == -1) null else pistes.firstOrNull { it.Type == "Subtitle" && it.Index == sous } ?: if (sous == null) Pistes.sousTitreSelon(pistes, audioPiste) else null

        DefilementNetflix(0.05f) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 48.dp, bottom = 120.dp)) {
                item {
                    Column(Modifier.padding(start = 48.dp).fillMaxWidth(0.5f)) {
                        val logo = logoDe(x)
                        if (logo != null) AsyncImage(logo, x.Name, contentScale = ContentScale.Fit, alignment = Alignment.BottomStart,
                            modifier = Modifier.height(120.dp).fillMaxWidth(0.85f))
                        else Text(x.Name, fontSize = 44.sp, fontWeight = FontWeight.Black, color = Color.White)
                        Spacer(Modifier.height(14.dp))
                        LigneMeta(x)
                        Spacer(Modifier.height(10.dp))
                        val b = remember(x.Id, source?.Id) { if (source != null && sources.size > 1) Badges.deSource(source) else Badges.de(x) }
                        if (b.isNotEmpty()) LigneBadges(b)
                        Spacer(Modifier.height(14.dp))
                        Text(x.Overview ?: "", color = Color(0xFFE5E5E5), fontSize = 16.sp, maxLines = 4, overflow = TextOverflow.Ellipsis, lineHeight = 23.sp)
                        val realisateur = x.People.firstOrNull { it.Type == "Director" }?.Name
                        val acteurs = x.People.filter { it.Type == "Actor" }.take(4).joinToString(", ") { it.Name }
                        if (acteurs.isNotEmpty()) Text("Avec : $acteurs", color = Couleurs.grisFonce, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp), maxLines = 1)
                        if (realisateur != null) Text((if (x.estSerie) "Créée par : " else "Réalisé par : ") + realisateur, color = Couleurs.grisFonce, fontSize = 14.sp, maxLines = 1)
                    }
                }
                item {
                    // boutons
                    Row(Modifier.padding(start = 48.dp, top = 22.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        val pos = x.position
                        val reprise = !x.estSaga && !x.estSerie && pos > 0 && !x.vu
                        when {
                            x.estSerie -> {
                                val ep = suivant
                                val txt = if (ep != null) "${if (ep.position > 0) "Reprendre" else "Lecture"} S${ep.ParentIndexNumber ?: 1} É${ep.IndexNumber ?: 1}" else "Lecture"
                                Bouton(txt, Icons.Filled.PlayArrow, principal = true, modifier = Modifier.focusRequester(fLire)) {
                                    val cible = ep ?: episodes.firstOrNull()
                                    if (cible != null) lancer(ctx, listOf(cible.Id), debut = (cible.position - 50_000_000L).coerceAtLeast(0))
                                }
                            }
                            x.estSaga -> Bouton("Lecture", Icons.Filled.PlayArrow, principal = true, modifier = Modifier.focusRequester(fLire)) {
                                val l = filmsSaga
                                val k = l.indexOfFirst { !it.vu }.coerceAtLeast(0)
                                if (l.isNotEmpty()) lancer(ctx, l.drop(k).map { it.Id }, debut = (l[k].position - 50_000_000L).coerceAtLeast(0))
                            }
                            else -> {
                                Bouton(if (reprise) "Reprendre" else "Lecture", Icons.Filled.PlayArrow, principal = true, modifier = Modifier.focusRequester(fLire)) {
                                    lancer(ctx, listOf(x.Id), source?.Id, audioPiste?.Index, sousPiste?.Index ?: -1, if (reprise) (pos - 50_000_000L).coerceAtLeast(0) else 0L)
                                }
                                if (reprise) Bouton("Recommencer", Icons.Filled.Replay) {
                                    lancer(ctx, listOf(x.Id), source?.Id, audioPiste?.Index, sousPiste?.Index ?: -1, 0L)
                                }
                            }
                        }
                        if (youtube(x) != null) Bouton(null, Icons.Filled.Movie) { plein = true }
                        val dansListe = x.UserData?.Likes == true
                        Bouton(null, if (dansListe) Icons.Filled.Check else Icons.Filled.Add, actif = dansListe) {
                            portee.launch { runCatching { App.bib.maListe(x.Id, !dansListe) }; rafraichir++ }
                        }
                        Bouton(null, if (x.vu) Icons.Filled.Visibility else Icons.Filled.VisibilityOff, actif = x.vu) {
                            portee.launch { runCatching { App.bib.marquerVu(x.Id, !x.vu) }; rafraichir++ }
                        }
                        val note = (x.UserData?.Rating ?: 0.0).toInt()
                        Bouton(null, Icons.Filled.ThumbUp, actif = note >= 6) { portee.launch { runCatching { App.bib.noter(x.Id, if (note >= 6) 0 else 10) }; rafraichir++ } }
                        Bouton(null, Icons.Filled.ThumbDown, actif = note in 1..5) { portee.launch { runCatching { App.bib.noter(x.Id, if (note in 1..5) 0 else 1) }; rafraichir++ } }
                    }
                }
                if (!x.estSaga && !x.estSerie && source != null) item {
                    Row(Modifier.padding(start = 48.dp, top = 6.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (sources.size > 1) Choix("Version", Badges.deSource(source).joinToString(" · ") { it.texte }) { choix = "src" }
                        Choix("Audio", audioPiste?.let { Pistes.nomAudio(it) } ?: "—") { choix = "audio" }
                        Choix("Sous-titres", sousPiste?.let { Pistes.nomSousTitre(it) } ?: "Aucun") { choix = "sous" }
                    }
                }
                if (x.estSerie && saisons.isNotEmpty()) item {
                    Column(Modifier.padding(top = 10.dp)) {
                        LazyRow(contentPadding = PaddingValues(horizontal = 48.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(saisons, key = { it.Id }) { s ->
                                Bouton(s.Name, actif = s.Id == saison?.Id) { saison = s }
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        LazyRow(contentPadding = PaddingValues(horizontal = 48.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            items(episodes, key = { it.Id }) { ep -> CarteEpisode(ep) { lancer(ctx, listOf(ep.Id), debut = (ep.position - 50_000_000L).coerceAtLeast(0)) } }
                        }
                    }
                }
                if (x.estSaga) item { Rangee("Films de la saga", filmsSaga) { pile.aller(Ecran.Fiche(it.Id)) } }
                val sg = saga
                if (sg != null && filmsSaga.isNotEmpty()) item { Rangee("${sg.Name.replace(Regex("\\s*[-–—:]\\s*saga\\b.*$", RegexOption.IGNORE_CASE), "")} : la saga", filmsSaga) { pile.aller(Ecran.Fiche(it.Id)) } }
                val casting = x.People.filter { it.Type == "Actor" }.take(20)
                if (casting.isNotEmpty()) item {
                    Column(Modifier.padding(bottom = 18.dp)) {
                        Text("Distribution", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(start = 48.dp, bottom = 10.dp))
                        LazyRow(contentPadding = PaddingValues(horizontal = 48.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                            items(casting, key = { it.Id + it.Role }) { p ->
                                Column(Modifier.width(110.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(Modifier.size(96.dp).clip(RoundedCornerShape(50)).background(Couleurs.carte)) {
                                        if (p.PrimaryImageTag != null) AsyncImage(App.serveur.image(p.Id, "Primary", p.PrimaryImageTag, 200), p.Name,
                                            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                    }
                                    Text(p.Name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 2, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
                                    Text(p.Role ?: "", color = Couleurs.grisFonce, fontSize = 12.sp, maxLines = 1, textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }
                }
                item { Rangee("Titres similaires", similaires) { pile.aller(Ecran.Fiche(it.Id)) } }
            }
        }

        // bande-annonce en grand, avec le son (Retour pour fermer)
        val yt = youtube(x)
        if (plein && yt != null) {
            Box(Modifier.fillMaxSize().background(Color.Black)) { BandeAnnonceFond(yt, son = true) }
            androidx.activity.compose.BackHandler { plein = false }
        }

        // fenêtres de choix
        when (choix) {
            "src" -> FenetreChoix("Version", sources.map { it.Id to Badges.deSource(it).joinToString(" · ") { b -> b.texte } }, source?.Id, { choix = null }) { v ->
                src = v; audio = null; sous = null
                m.edit().putString("src_$id", v).remove("audio_$id").remove("sous_$id").apply()
            }
            "audio" -> FenetreChoix("Audio", pistes.filter { it.Type == "Audio" }.map { it.Index.toString() to Pistes.nomAudio(it) }, audioPiste?.Index?.toString(), { choix = null }) { v ->
                val a = v.toInt(); audio = a
                // règle de la maison : les sous-titres suivent la langue de l'audio
                val st = Pistes.sousTitreSelon(pistes, pistes.firstOrNull { it.Type == "Audio" && it.Index == a })
                sous = st?.Index ?: -1
                m.edit().putInt("audio_$id", a).putInt("sous_$id", sous ?: -1).apply()
            }
            "sous" -> FenetreChoix("Sous-titres", listOf("-1" to "Aucun") + pistes.filter { it.Type == "Subtitle" }.map { it.Index.toString() to Pistes.nomSousTitre(it) },
                (sousPiste?.Index ?: -1).toString(), { choix = null }) { v ->
                sous = v.toInt(); m.edit().putInt("sous_$id", v.toInt()).apply()
            }
        }
    }
}

@Composable
private fun Choix(titre: String, valeur: String, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focus by source.collectIsFocusedAsState()
    Column(
        Modifier.scale(if (focus) 1.04f else 1f).clip(RoundedCornerShape(6.dp))
            .background(if (focus) Color.White else Color(0x40808080))
            .clickable(interactionSource = source, indication = null) { onClick() }
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(titre, color = if (focus) Color(0xFF555555) else Couleurs.grisFonce, fontSize = 12.sp)
        Text("$valeur ▾", color = if (focus) Color.Black else Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun FenetreChoix(titre: String, options: List<Pair<String, String>>, actuel: String?, fermer: () -> Unit, choisir: (String) -> Unit) {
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
                            .then(if (v == actuel) Modifier.focusRequester(fr) else Modifier)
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
    LaunchedEffect(Unit) { delay(120); runCatching { fr.requestFocus() } }
}

@Composable
private fun CarteEpisode(ep: Element, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focus by source.collectIsFocusedAsState()
    Column(Modifier.width(300.dp).scale(if (focus) 1.06f else 1f).clickable(interactionSource = source, indication = null) { onClick() }) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(6.dp))
            .border(if (focus) BorderStroke(3.dp, Color.White) else BorderStroke(0.dp, Color.Transparent), RoundedCornerShape(6.dp))
            .background(Couleurs.carte)) {
            vignetteEpisode(ep)?.let { AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
            if (ep.progression > 0.01f && !ep.vu) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color(0x66FFFFFF))) {
                Box(Modifier.fillMaxWidth(ep.progression).height(4.dp).background(Couleurs.rouge))
            }
            if (ep.vu) androidx.tv.material3.Icon(Icons.Filled.Visibility, null, tint = Color.White, modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp))
        }
        Row(Modifier.padding(top = 8.dp)) {
            Text("${ep.IndexNumber ?: ""}. ${ep.Name}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(duree(ep.RunTimeTicks), color = Couleurs.grisFonce, fontSize = 13.sp)
        }
        if (focus) Text(ep.Overview ?: "", color = Couleurs.gris, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, lineHeight = 18.sp)
    }
}
