@file:Suppress("PropertyName")

package fr.pdfl.tv.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// Objets renvoyés par le serveur PDFL (champs inconnus ignorés).

val JSON = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true; isLenient = true }

@Serializable
data class EtatServeur(val nom: String = "", val version: String = "", val premierLancement: Boolean = false,
    /** Adresse du serveur depuis l'extérieur de la maison (ex. https://pdfl-tv.duckdns.org), si elle est réglée. */
    val exterieur: String? = null,
    /** Version du logo de l'appli (GET /api/logo), null s'il n'y en a pas. */
    val logo: String? = null)

/** Appareil autorisé (écran « Gérer la famille »). */
@Serializable
data class Appareil(val id: String = "", val nom: String = "", val cree: Long = 0, val vu: Long = 0, val ip: String? = null,
    val par: String? = null, val ici: Boolean = false)

@Serializable
data class Profil(
    val id: String = "",
    val nom: String = "",
    val couleur: String = "#FF1493",
    val admin: Boolean = false,
    val code: Boolean = false,
    val enfant: Boolean = false,
    /** Âge maximum des titres visibles (null = tout, 0 = tous publics, 10, 12, 16). */
    val ageMax: Int? = null,
    /** Le profil a un mot de passe (il peut autoriser un appareil). */
    val motDePasse: Boolean = false,
    /** Photo de profil : « g:N » (image générique de l'appli), « photo:<clé> » (photo envoyée), null = initiale. */
    val avatar: String? = null,
)

@Serializable
data class ReponseAppareil(val appareil: String = "", val profil: Profil? = null)

@Serializable
data class ReponseProfil(val jeton: String = "", val profil: Profil? = null)

@Serializable
data class Badge(val t: String = "", val k: String = "")

/** Notes publiques d'un film : IMDb (sur 10), Rotten Tomatoes critiques (Tomatometer) et public (Popcornmeter), en %. */
@Serializable
data class Notes(val imdb: Double? = null, val tomatometer: Int? = null, val popcornmeter: Int? = null)

/** Une vignette (film, saga, série ou épisode). */
@Serializable
data class Vignette(
    val id: String = "",
    val type: String = "",
    val titre: String = "",
    val annee: Int? = null,
    val fond: String? = null,
    val logo: String? = null,
    val affiche: String? = null,
    val resume: String = "",
    val genres: List<String> = emptyList(),
    val note: Int? = null,
    val age: String = "",
    val liste: Boolean = false,
    val duree: Int? = null,
    val badges: List<Badge> = emptyList(),
    val vu: Boolean = false,
    /** true : pas (encore) sur le NAS (Découvrir, catalogue TMDb). */
    val absent: Boolean = false,
    /** En téléchargement : avancement (0 à 1), sinon null. */
    val telechargement: Float? = null,
    /** Onglet « À venir » : sortie estimée (« Vers le 30 janv. 2027 »). */
    val attente: String? = null,
    val progression: Float = 0f,
    val bandeAnnonce: String? = null,
    /** true : la bande-annonce est gardée sur le serveur (/api/bandes-annonces/<id>). */
    val bandeAnnonceLocale: Boolean = false,
    val notes: Notes? = null,
    val nombre: Int? = null,
    val saisons: Int? = null,
    val episode: String? = null,
    val serie: String? = null,
    val fondGrand: String? = null,
    /** Événement sportif (onglet Sports) : l'appli dessine la jaquette de la ligue. */
    val sport: Sport? = null,
    /** « Film », « Série », « Saga », « Sport » ou « Concert » : petit badge en bas à droite de la jaquette. */
    val nature: String? = null,
    /** Match : blasons des deux équipes (dessinés sur le fond de la ligue, façon Canal+). */
    val equipes: List<String>? = null,
) {
    val estSerie get() = type == "serie"
    val estSaga get() = type == "saga"
    val estEpisode get() = type == "episode"
}

/** Ligue d'un événement sportif : couleurs (« #rrggbb »), emoji et nom pour dessiner sa jaquette. */
@Serializable
data class Sport(val ligue: String = "", val nom: String = "", val sport: String = "", val emoji: String = "", val couleur1: String = "", val couleur2: String = "")

@Serializable
/** suite : rangée sans fin (« sorties ») — la suite se demande à /api/decouvrir/suite. */
data class Rangee(val titre: String = "", val elements: List<Vignette> = emptyList(), val suite: String? = null,
    /** « personnes » : photos rondes + nom + rôle, comme la distribution d'un film (pilotes de F1…) ; « classement » : tableau (classement). */
    val style: String? = null, val classement: Classement? = null)

// ---------------- sport : classements, résultats, compositions (serveur : resultats.js) ----------------
@Serializable
data class LigneClassement(val pos: Int = 0, val nom: String = "", val court: String = "", val logo: String? = null, val valeurs: List<String> = emptyList())
@Serializable
data class GroupeClassement(val nom: String = "", val lignes: List<LigneClassement> = emptyList())
@Serializable
data class Classement(val titre: String = "", val colonnes: List<String> = emptyList(), val groupes: List<GroupeClassement> = emptyList(), val note: String? = null)
@Serializable
data class EquipeResultat(val nom: String = "", val logo: String? = null, val couleur: String? = null)
@Serializable
data class ResultatSport(val titre: String = "", val texte: String = "", val lignes: List<String> = emptyList(), val score: List<String>? = null,
    val equipes: List<EquipeResultat> = emptyList(), val vainqueur: Int? = null, val etat: String = "")
@Serializable
data class JoueurCompo(val nom: String = "", val numero: String = "", val poste: String = "", val x: Double = 0.5, val y: Double = 0.5,
    val sorti: Boolean = false, val entre: Boolean = false)
@Serializable
data class Compo(val nom: String = "", val court: String = "", val logo: String? = null, val couleur: String? = null, val couleur2: String? = null,
    val schema: String = "", val titulaires: List<JoueurCompo> = emptyList(), val remplacants: List<JoueurCompo> = emptyList())
/** Fiche d'un match / d'une séance : résultat (caché jusqu'au clic), compositions (terrain : « foot », « rugby », « basket »). */
@Serializable
data class DetailsSport(val resultat: ResultatSport? = null, val compos: List<Compo> = emptyList(), val terrain: String? = null)

/** Rangées où l'ordre récent compte : relues telles quelles. */
private val RANGEES_VIVANTES = setOf("Continuer à regarder", "En téléchargement", "Derniers ajouts", "À suivre", "Nouvelles sorties", "Populaires sur C411", "Bientôt au cinéma")

/**
 * Accueil relu (retour d'une fiche, téléchargement…) : le serveur mélange les rangées (genres, Au hasard…) à chaque fois.
 * On garde l'ordre déjà affiché tant que l'appli reste ouverte : vignettes connues à leur place, nouvelles à la fin.
 */
fun stabiliser(ancien: List<Rangee>, nouveau: List<Rangee>): List<Rangee> {
    if (ancien.isEmpty()) return nouveau
    val avant = ancien.associateBy { it.titre }
    val rangees = nouveau.map { r ->
        val a = avant[r.titre]
        if (a == null || r.titre in RANGEES_VIVANTES || r.suite != null) r
        else {
            val parId = r.elements.associateBy { it.id }
            r.copy(elements = a.elements.mapNotNull { parId[it.id] } + r.elements.filter { v -> a.elements.none { it.id == v.id } })
        }
    }
    // rangées dans l'ordre d'avant aussi (une nouvelle rangée garde sa place dans la liste du serveur)
    val rang = ancien.withIndex().associate { it.value.titre to it.index }
    return rangees.withIndex().sortedWith(compareBy<IndexedValue<Rangee>>({ rang[it.value.titre]?.toDouble() ?: (it.index - 0.5) }, { it.index })).map { it.value }
}

@Serializable
data class Accueil(val vedette: List<Vignette> = emptyList(), val rangees: List<Rangee> = emptyList())

@Serializable
data class Piste(
    val Type: String = "",
    val Index: Int = 0,
    val Codec: String? = null,
    val Language: String? = null,
    val Title: String? = null,
    val DisplayTitle: String? = null,
    val Profile: String? = null,
    val IsForced: Boolean = false,
    val IsDefault: Boolean = false,
    val IsHearingImpaired: Boolean = false,
    val IsExternal: Boolean = false,
    /** vidéo : part de l'image vraiment occupée (bandes noires incrustées retirées), mesurée par le serveur */
    val ImageLargeur: Float? = null,
    val ImageHauteur: Float? = null,
    val Channels: Int? = null,
    val Width: Int? = null,
    val Height: Int? = null,
    val BitRate: Long? = null,
    val VideoRangeType: String? = null,
    val RealFrameRate: Float? = null,
    /** Nombre de sous-titres de la piste (statistiques de mkvmerge), si connu. */
    val Images: Long? = null,
    /** Décalage trouvé par le serveur pour un sous-titre texte mal calé (secondes, + = à afficher plus tard). */
    val Decalage: Double? = null,
    /** Rôle corrigé par l'appli d'après le contenu : "force", "complet" ou "sdh" (null = d'après le nom). */
    val Role: String? = null,
)

@Serializable
data class Version(
    val id: String = "",
    val nom: String = "",
    val taille: Long = 0,
    val duree: Int? = null,
    val bdmv: Boolean = false,
    val pistes: List<Piste> = emptyList(),
    val badges: List<Badge> = emptyList(),
)

@Serializable
data class Personne(val nom: String = "", val role: String = "", val photo: String? = null)

@Serializable
data class BandeAnnonce(val yt: String = "", val nom: String? = null)

@Serializable
data class SagaDuFilm(val id: String = "", val nom: String = "", val films: List<Vignette> = emptyList())

@Serializable
data class SaisonCourte(val numero: Int = 0, val nom: String = "", val episodes: Int = 0)

@Serializable
data class Suivant(val id: String = "", val saison: Int = 0, val numero: Int = 0, val titre: String = "", val position: Int = 0)

@Serializable
data class Choix(val version: String? = null, val audio: Int? = null, val sous: Int? = null)

@Serializable
data class Fiche(
    val id: String = "",
    val type: String = "",
    val titre: String = "",
    val annee: Int? = null,
    val anneeFin: Int? = null,
    val fond: String? = null,
    val fondGrand: String? = null,
    val logo: String? = null,
    val resume: String = "",
    val slogan: String = "",
    val genres: List<String> = emptyList(),
    val note: Int? = null,
    val age: String = "",
    val duree: Int? = null,
    val liste: Boolean = false,
    val vu: Boolean = false,
    /** true : pas (encore) sur le NAS (fiche lue sur TMDb, aucun fichier). */
    val absent: Boolean = false,
    /** true : l'administrateur peut le télécharger (C411 → qBittorrent). */
    val telechargeable: Boolean = false,
    /** profil non administrateur : peut demander ce film (un administrateur accepte ou refuse). */
    val demandable: Boolean = false,
    /** attendu « dès sa sortie » (demande acceptée ou lancé par un administrateur) */
    val surveille: Boolean = false,
    /** demande en attente pour ce titre (moi : je l'ai demandé ; noms : qui l'a demandé). */
    val demande: DemandeInfo? = null,
    val telechargement: Telechargement? = null,
    val progression: Float = 0f,
    val position: Int = 0,
    val badges: List<Badge> = emptyList(),
    val realisateur: String? = null,
    val createurs: List<String> = emptyList(),
    val casting: List<Personne> = emptyList(),
    val bandesAnnonces: List<BandeAnnonce> = emptyList(),
    val versions: List<Version> = emptyList(),
    val saga: SagaDuFilm? = null,
    val films: List<Vignette> = emptyList(),
    val saisons: List<SaisonCourte> = emptyList(),
    val suivant: Suivant? = null,
    val nombre: Int? = null,
    val choix: Choix = Choix(),
    /** 👍 = 1, 👎 = -1, rien = 0 (note du profil, pas celle de TMDb). */
    val maNote: Int = 0,
    val notes: Notes? = null,
    val bandeAnnonce: String? = null,
    val bandeAnnonceLocale: Boolean = false,
    val episode: String? = null,
    val serie: String? = null,
    /** série, administrateur : téléchargement saison par saison (null : pas permis / pas configuré). */
    val serieDl: SerieDl? = null,
    /** Événement sportif : jaquette de la ligue dessinée par l'appli (pas d'image). */
    val sport: Sport? = null,
) {
    val estSerie get() = type == "serie"
    val estSaga get() = type == "saga"
    val estFilm get() = type == "film"
}

@Serializable
data class Episode(
    val id: String = "",
    val saison: Int = 0,
    val numero: Int = 0,
    val titre: String = "",
    val resume: String = "",
    val duree: Int? = null,
    val vignette: String? = null,
    val vu: Boolean = false,
    val progression: Float = 0f,
    val position: Int = 0,
    val versions: List<Version> = emptyList(),
)

@Serializable
data class ReponseLecture(val ok: Boolean = true, val suivant: Suivant? = null, val stop: Boolean = false, val message: String? = null)

// ---------- tableau de bord (administrateur) ----------
@Serializable
data class VersionLue(val nom: String = "", val badges: List<String> = emptyList(), val debit: Long = 0)

@Serializable
data class LectureEnCours(
    val cle: String = "", val profil: Profil? = null, val appareil: String = "", val ip: String = "", val local: Boolean = true,
    val titre: String = "", val episode: String? = null, val fond: String? = null, val version: VersionLue? = null,
    val position: Int = 0, val duree: Int = 0, val pause: Boolean = false, val debit: Long = 0,
)

@Serializable
data class NombreLectures(val lectures: Int = 0)

@Serializable
data class TempsVisionnage(val profil: Profil? = null, val minutes7: Int = 0, val minutes30: Int = 0)

@Serializable
data class LigneHistorique(
    val debut: Long = 0, val fin: Long = 0, val profil: Profil? = null, val appareil: String = "", val local: Boolean = true,
    val titre: String = "", val episode: String? = null, val fond: String? = null, val position: Int = 0, val duree: Int = 0,
)

@Serializable
data class Tableau(
    val maintenant: Long = 0, val pas: Int = 2, val coeurs: Int = 0,
    val ramTotale: Long = 0, val ramUtilisee: Long = 0, val ramPdfl: Long = 0,
    val lectures: List<LectureEnCours> = emptyList(),
    val debitLocal: List<Double> = emptyList(), val debitDistant: List<Double> = emptyList(),
    val cpuPdfl: List<Double> = emptyList(), val cpuSysteme: List<Double> = emptyList(),
    val ramPdflPct: List<Double> = emptyList(), val ramSystemePct: List<Double> = emptyList(),
    val visionnage: List<TempsVisionnage> = emptyList(), val historique: List<LigneHistorique> = emptyList(),
    val telechargements: List<LigneTelechargement> = emptyList(),
    val disques: List<Disque> = emptyList(),
)

/** Place sur un disque des bibliothèques (octets). */
@Serializable
data class Disque(val nom: String = "", val chemin: String = "", val total: Long = 0, val libre: Long = 0)

// ---------- téléchargements (C411 → qBittorrent) ----------
@Serializable
data class Telechargement(
    /** « en cours », « import » (fini, arrive dans la bibliothèque), « pret », « erreur » */
    val etat: String = "", val progression: Float = 0f, val vitesse: Long = 0, val reste: Long? = null, val sources: Int = 0,
    val release: String = "", val taille: Long = 0, val erreur: String? = null,
) { val actif: Boolean get() = etat == "en cours" || etat == "import" }

@Serializable
data class Release(
    val guid: String = "", val titre: String = "", val taille: Long = 0, val sources: Int = 0, val clients: Int = 0, val gratuit: Boolean = false,
    val res: Int = 0, val source: String = "", val langue: String = "", val dv: Boolean = false, val hdr10p: Boolean = false, val hdr: Boolean = false,
    val atmos: Boolean = false, val note: Int = 0, val refus: String? = null, val conseille: Boolean = false,
) {
    /** « 4K · REMUX · MULTI VFF · DV · Atmos » */
    val resume: String get() = listOfNotNull(
        when (res) { 2160 -> "4K"; 1080 -> "1080p"; 720 -> "720p"; 0 -> null; else -> "${res}p" }, source.ifEmpty { null }, langue,
        if (dv) "DV" else null, if (hdr10p) "HDR10+" else if (hdr) "HDR" else null, if (atmos) "Atmos" else null,
    ).joinToString(" · ")
}

@Serializable
data class ListeReleases(val releases: List<Release> = emptyList(), val libre: Long? = null)

/** Téléchargement d'une série : suivie (tout ce qui manque, puis chaque nouvel épisode) et état de chaque saison. */
@Serializable
data class SerieDl(val suivie: Boolean = false, val saisons: List<SaisonDl> = emptyList())

/** etat : « complet », « partiel », « absent », « en cours », « a venir ». */
@Serializable
data class SaisonDl(val numero: Int = 0, val nom: String = "", val episodes: Int = 0, val surNas: Int = 0, val etat: String = "",
                    val progression: Float = 0f, val date: String? = null) {
    val texte: String get() = when (etat) {
        "complet" -> "Sur le NAS ($episodes épisodes)"
        "partiel" -> "$surNas / $episodes épisodes sur le NAS"
        "en cours" -> "Téléchargement en cours · ${(progression * 100).toInt()} %"
        "a venir" -> "À venir" + (date?.let { d -> " (" + d.split("-").reversed().joinToString("/") + ")" } ?: "")
        else -> "$episodes épisodes · pas sur le NAS"
    }
    /** bouton « Télécharger la saison » proposé */
    val telechargeable: Boolean get() = etat == "absent" || etat == "partiel"
}

@Serializable
data class LigneTelechargement(
    /** fiche à ouvrir (une série pour ses saisons / épisodes) */
    val fiche: String? = null,
    val id: String = "", val titre: String = "", val release: String = "", val taille: Long = 0, val etat: String = "", val progression: Float = 0f,
    val vitesse: Long = 0, val reste: Long? = null, val sources: Int = 0, val debut: Long = 0, val par: Profil? = null, val erreur: String? = null,
    val fond: String? = null, val logo: String? = null,
) {
    val enTelechargement: Telechargement get() = Telechargement(etat, progression, vitesse, reste, sources, release, taille, erreur)
}

/** « 1,2 Go », « 850 Mo » */
fun tailleLisible(o: Long): String = if (o >= 1_000_000_000) "%.1f Go".format(java.util.Locale.FRANCE, o / 1e9) else "${o / 1_000_000} Mo"
/** Texte d'un téléchargement : « 45 % · 12,3 Mo/s · 3 min restantes · 25 sources » */
fun texteTelechargement(t: Telechargement): String = when (t.etat) {
    "en cours" -> listOfNotNull("${(t.progression * 100).toInt()} %", if (t.vitesse > 0) "%.1f Mo/s".format(java.util.Locale.FRANCE, t.vitesse / 1e6) else null,
        t.reste?.let { r -> if (r >= 3600) "${r / 3600} h ${"%02d".format(r % 3600 / 60)} restantes" else if (r >= 60) "${r / 60} min restantes" else "$r s restantes" },
        "${t.sources} source${if (t.sources > 1) "s" else ""}").joinToString(" · ")
    "import" -> "Téléchargé : arrivée dans la bibliothèque…"
    "pret" -> "Prêt à regarder"
    "erreur" -> "Erreur : ${t.erreur ?: "?"}"
    "demande" -> "Demande en attente de validation par l'administrateur"
    else -> t.etat
}

// ---------- pas encore disponible / notifications ----------
@Serializable
data class Sortie(val date: Long = 0, val type: String = "", val pays: String = "", val estimee: Boolean = false, val cinema: Long? = null)

@Serializable
data class Disponibilite(val versions: Int = 0, val trouvees: Int = 0, val refus: List<String> = emptyList(), val sortie: Sortie? = null, val surveille: Boolean = false,
                         val choix: ChoixRelease? = null, val libre: Long? = null)

/** « Place libre sur le NAS : 1,2 To (assez pour cette version) » */
fun textePlace(d: Disponibilite): String? {
    val l = d.libre ?: return null
    val t = if (l >= 1_000_000_000_000) "%.2f To".format(java.util.Locale.FRANCE, l / 1e12) else tailleLisible(l)
    val c = d.choix
    val avis = when {
        c == null || c.taille <= 0 -> ""
        l - c.taille < 20_000_000_000 -> " — pas assez pour cette version"
        else -> " — il restera " + (if (l - c.taille >= 1_000_000_000_000) "%.2f To".format(java.util.Locale.FRANCE, (l - c.taille) / 1e12) else tailleLisible(l - c.taille)) + " après"
    }
    return "Place libre sur le NAS : $t$avis"
}

/** La version que « Télécharger » prendrait. */
@Serializable
data class ChoixRelease(val titre: String = "", val palier: String = "", val taille: Long = 0, val langue: String = "", val sources: Int = 0, val refus: String? = null,
                        val gratuit: Boolean = false)

/** Compte C411 de l'administrateur : DL gratuits restants (null si inconnu), freeleech en cours pour lui. */
@Serializable
data class CompteC411(val dlConfigure: Boolean = false, val profilConfigure: Boolean = false, val dl: Int? = null, val freeleech: Boolean = false,
                      val erreur: String? = null) {
    /** proposer « avec un DL gratuit » : clé configurée, pas de freeleech, il en reste (ou nombre inconnu) */
    val proposer: Boolean get() = dlConfigure && !freeleech && (dl == null || dl > 0)
    val texte: String get() = when { freeleech -> "Freeleech en cours sur C411"; dl != null -> "🎟 $dl DL gratuit" + (if (dl > 1) "s" else ""); else -> "" }
}

/** « REMUX 4K · 58,2 Go · MULTI · 34 sources » */
fun texteChoix(c: ChoixRelease): String = (if (c.gratuit) "GRATUIT · " else "") + listOf(c.palier, if (c.taille > 0) tailleLisible(c.taille) else "", c.langue, if (c.sources > 0) "${c.sources} sources" else "")
    .filter { it.isNotBlank() }.joinToString(" · ") + (c.refus?.let { " — $it" } ?: "")

@Serializable
/** cible : où mène un clic (« telechargements », « avenir », « fiche »), calculé par le serveur selon l'état actuel du titre */
data class Notification(val n: String = "", val texte: String = "", val id: String? = null, val date: Long = 0, val lu: Boolean = false, val type: String? = null,
                        val cible: String? = null)

/** « Sortie numérique prévue vers le 2 janvier 2027 (estimation : 45 jours après le cinéma) » */
fun texteSortie(d: Disponibilite): String {
    val s = d.sortie
    val fmt = java.text.SimpleDateFormat("d MMMM yyyy", java.util.Locale.FRANCE)
    val base = when {
        s == null -> "Date de sortie en numérique inconnue"
        s.date > System.currentTimeMillis() -> (if (s.estimee) "Sortie en numérique prévue vers le " else "Sortie en numérique prévue le ") + fmt.format(java.util.Date(s.date)) +
            (if (s.estimee && s.cinema != null) " (estimation : sorti au cinéma le ${fmt.format(java.util.Date(s.cinema))})" else "")
        else -> (if (s.estimee) "Devrait déjà être sorti en numérique (vers le " else "Sorti en numérique le ") + fmt.format(java.util.Date(s.date)) + (if (s.estimee) ")" else "") + ", mais pas encore sur C411"
    }
    return base + if (d.refus.isNotEmpty()) " · versions écartées : " + d.refus.joinToString(", ") else ""
}

@Serializable
data class ResultatTmdb(val tmdb: Int = 0, val titre: String = "", val titreOriginal: String = "", val annee: Int? = null, val affiche: String? = null, val resume: String = "")
@Serializable
data class ResultatsTmdb(val resultats: List<ResultatTmdb> = emptyList())
@Serializable
data class Identifie(val id: String = "")
@Serializable
data class DemandeInfo(val moi: Boolean = false, val noms: List<String> = emptyList())
@Serializable
data class BilanSuppression(val torrents: Int = 0, val fichiers: Int = 0, val dossiers: Int = 0, val erreurs: List<String> = emptyList())

/** Chapitre d'un fichier vidéo (bouton « Chapitres » du lecteur) : début en secondes. */
@Serializable
data class Chapitre(val debut: Double = 0.0, val titre: String = "")
@Serializable
data class Chapitres(val chapitres: List<Chapitre> = emptyList())
