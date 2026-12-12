package fr.pdfl.tv.data

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Tout ce que l'appli demande au serveur PDFL. */
class Bibliotheque(val s: Serveur) {

    // ---------- connexion ----------
    suspend fun etat(): EtatServeur = s.get("/api/etat")

    suspend fun premierProfil(nom: String, motDePasse: String): ReponseAppareil =
        s.post("/api/premier-profil", buildJsonObject { put("nom", nom); put("motDePasse", motDePasse); put("appareil", s.nomAppareil) }.toString())

    suspend fun autoriserAppareil(nom: String, motDePasse: String): ReponseAppareil =
        s.post("/api/appareil", buildJsonObject { put("nom", nom); put("motDePasse", motDePasse); put("appareil", s.nomAppareil) }.toString())

    suspend fun profils(): List<Profil> { s.choisirAdresse(); return s.get("/api/profils", appareil = true) }

    suspend fun ouvrirProfil(id: String, code: String?): ReponseProfil =
        s.post("/api/profils/$id/ouvrir", buildJsonObject { if (code != null) put("code", code) }.toString(), appareil = true)

    suspend fun moi(): Profil = s.get("/api/moi")
    /** Photo de profil : image générique (« g:N »), photo (PNG / JPEG en base64) ou rien (initiale). */
    suspend fun changerAvatar(id: String, generique: String?, image: String?): Profil =
        s.post("/api/profils/$id/avatar", buildJsonObject {
            if (generique != null) put("generique", generique); if (image != null) put("image", image)
        }.toString())
    /** Logo de l'appli (administrateur) : image PNG / JPEG / GIF en base64, ou null pour le retirer ; renvoie sa version. */
    suspend fun changerLogo(image: String?): String? {
        val r: kotlinx.serialization.json.JsonObject = s.post("/api/admin/logo", buildJsonObject { if (image != null) put("image", image) }.toString())
        return (r["logo"] as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it.isString }?.content.also { s.logo = it }
    }
    /** Adresse de la photo envoyée d'un profil (null si image générique ou aucune). */
    fun urlAvatar(p: Profil): String? = p.avatar?.takeIf { it.startsWith("photo:") }?.let { s.url("/api/avatars/${p.id}", mapOf("c" to it.removePrefix("photo:"))).toString() }

    // ---------- listes ----------
    suspend fun accueil(): Accueil = s.get("/api/accueil", mapOf("graine" to Graine.valeur, "actualiser" to Graine.prendreActualiser()))
    suspend fun films(): List<Vignette> = s.get("/api/films")
    suspend fun series(): List<Vignette> = s.get("/api/series")
    suspend fun maListe(): List<Vignette> = s.get("/api/maliste")
    suspend fun recherche(q: String): List<Vignette> = s.get("/api/recherche", mapOf("q" to q))
    /** Découvrir : tout le catalogue TMDb (rangées), même ce qui n'est pas sur le NAS. */
    suspend fun decouvrir(): Accueil = s.get("/api/decouvrir")
    /** Concerts : sur le NAS, bientôt, disponibles sur C411 (suite : « concerts »). */
    suspend fun concerts(): Accueil = s.get("/api/concerts")
    /** Sports : ce qui est sur le NAS, puis une rangée par ligue (derniers uploads de C411). */
    suspend fun sports(): Accueil = s.get("/api/sports")
    /** Page d'une ligue (« l-nba ») : sur le NAS, puis toutes ses vidéos (suite : « sport:<ligue> »). */
    suspend fun ligue(id: String): Accueil = s.get("/api/sports/$id")
    /** Résultat et compositions d'un match / d'une séance (fiche de sport). */
    suspend fun detailsSport(id: String): DetailsSport = s.get("/api/sports/details/$id")
    /** Suite d'une rangée sans fin de Découvrir (40 vignettes à partir de « depuis »). */
    suspend fun suiteDecouvrir(rangee: String, depuis: Int): List<Vignette> = s.get("/api/decouvrir/suite", mapOf("rangee" to rangee, "depuis" to depuis.toString()))
    suspend fun rechercheTmdb(q: String): List<Vignette> = s.get("/api/decouvrir/recherche", mapOf("q" to q))
    // téléchargements (administrateur) : C411 → qBittorrent
    /** Profil non administrateur : demande (ou retire sa demande de) ce film. */
    suspend fun demander(id: String, oui: Boolean) { s.texte(if (oui) "POST" else "DELETE", "/api/titres/$id/demander", corps = if (oui) "{}" else null) }
    /** Administrateur : accepte (téléchargement lancé, ou dès sa sortie) ou refuse une demande. */
    suspend fun deciderDemande(id: String, accepter: Boolean, gratuit: Boolean = false): String =
        s.texte("POST", "/api/demandes/$id/" + (if (accepter) "accepter" else "refuser"), corps = if (gratuit) "{\"gratuit\":true}" else "{}")
    /** Administrateur : DL gratuits restants sur C411. */
    suspend fun compteC411(): CompteC411 = s.get("/api/c411/compte")
    /** Administrateur : supprime le film du NAS (torrent qBittorrent + fichiers + dossier). */
    suspend fun supprimerFilm(id: String, saison: Int? = null): BilanSuppression =
        JSON.decodeFromString(s.texte("DELETE", "/api/admin/titres/$id", if (saison != null) mapOf("saison" to saison) else emptyMap()))
    /** Titres en attente de sortie (« Télécharger dès que disponible »). */
    suspend fun aVenir(): List<Vignette> = s.get("/api/avenir")
    suspend fun releases(id: String): ListeReleases = s.get("/api/titres/$id/releases")
    /** Administrateur : films TMDb pour corriger un film mal reconnu. */
    suspend fun chercherFilmsTmdb(q: String): List<ResultatTmdb> =
        s.get<ResultatsTmdb>("/api/admin/tmdb/films", mapOf("q" to q)).resultats
    /** Administrateur : séries TMDb pour corriger une série mal reconnue. */
    suspend fun chercherSeriesTmdb(q: String): List<ResultatTmdb> =
        s.get<ResultatsTmdb>("/api/admin/tmdb/series", mapOf("q" to q)).resultats
    /** Films ou séries selon l'identifiant (« s… » = série). */
    suspend fun chercherTmdb(id: String, q: String): List<ResultatTmdb> = if (id.startsWith("s")) chercherSeriesTmdb(q) else chercherFilmsTmdb(q)
    /** Administrateur : ce film (toutes ses versions) est en fait le film TMDb [tmdb]. Renvoie le nouvel identifiant. */
    suspend fun identifier(id: String, tmdb: Int): String =
        s.post<Identifie>("/api/admin/identifier", buildJsonObject { put("titre", id); put("tmdb", tmdb) }.toString()).id
    /** Identifie puis attend que la nouvelle analyse ait rangé le film (60 s max). */
    suspend fun identifierEtAttendre(id: String, tmdb: Int): String {
        val n = identifier(id, tmdb)
        repeat(40) {
            kotlinx.coroutines.delay(1500)
            if (runCatching { !fiche(n).absent }.getOrDefault(false)) return n
        }
        return n
    }
    suspend fun telecharger(id: String, guid: String? = null, gratuit: Boolean = false): Telechargement =
        s.post("/api/titres/$id/telecharger", buildJsonObject { if (guid != null) put("guid", guid); if (gratuit) put("gratuit", true) }.toString())
    suspend fun annulerTelechargement(id: String) { s.texte("DELETE", "/api/titres/$id/telecharger") }
    /** Série : une saison (ce qui manque), ou toute la série (null : suivie, chaque nouvel épisode ensuite). */
    suspend fun telechargerSerie(id: String, saison: Int? = null) { s.texte("POST", "/api/titres/$id/telecharger", corps = buildJsonObject { if (saison != null) put("saison", saison) }.toString()) }
    /** Onglet Téléchargements : en cours, puis terminés (7 jours). */
    suspend fun telechargements(): List<LigneTelechargement> = s.get("/api/telechargements")
    /** Chapitres du fichier d'une version (vide si le fichier n'en a pas). */
    suspend fun chapitres(versionId: String): List<Chapitre> = s.get<Chapitres>("/api/fichiers/$versionId/chapitres").chapitres
    suspend fun disponibilite(id: String): Disponibilite = s.get("/api/titres/$id/disponibilite")
    /** « Télécharger dès que disponible » (true) ou l'annuler (false). */
    suspend fun surveiller(id: String, oui: Boolean) { s.texte(if (oui) "POST" else "DELETE", "/api/titres/$id/surveiller", corps = if (oui) "{}" else null) }
    suspend fun notifications(): List<Notification> = s.get("/api/notifications")
    /** Centre de notifications : les dernières, lues comprises. */
    suspend fun toutesNotifications(): List<Notification> = s.get("/api/notifications", mapOf("toutes" to 1))
    suspend fun notificationsLues(ns: List<String>) {
        s.texte("POST", "/api/notifications/lues", corps = kotlinx.serialization.json.buildJsonObject {
            put("n", kotlinx.serialization.json.JsonArray(ns.map { kotlinx.serialization.json.JsonPrimitive(it) }))
        }.toString())
    }
    /** Recherche sur le NAS, puis ce qui n'y est pas (catalogue TMDb). */
    suspend fun rechercheTout(q: String): List<Vignette> {
        val ici = recherche(q)
        val ailleurs = runCatching { rechercheTmdb(q) }.getOrDefault(emptyList())
        val vus = ici.map { it.id }.toMutableSet()
        return ici + ailleurs.filter { it.absent && vus.add(it.id) }
    }

    suspend fun fiche(id: String): Fiche = corriger(s.get<Fiche>("/api/titres/$id"))
    suspend fun similaires(id: String): List<Vignette> = s.get("/api/titres/$id/similaires")
    suspend fun episodes(serie: String, saison: Int): List<Episode> =
        s.get<List<Episode>>("/api/series/$serie/saisons/$saison").map { e -> e.copy(versions = e.versions.map { v -> v.copy(pistes = Pistes.corriger(v.pistes)) }) }

    /** Rôles des sous-titres d'après leur contenu (forcés / complets / SDH mal nommés). */
    private fun corriger(f: Fiche) = f.copy(versions = f.versions.map { v -> v.copy(pistes = Pistes.corriger(v.pistes)) })

    // ---------- actions ----------
    suspend fun mettreDansListe(id: String, dedans: Boolean): Fiche = corriger(s.post<Fiche>("/api/titres/$id/liste", buildJsonObject { put("dedans", dedans) }.toString()))
    suspend fun marquerVu(id: String, vu: Boolean): Fiche = corriger(s.post<Fiche>("/api/titres/$id/vu", buildJsonObject { put("vu", vu) }.toString()))
    /** 1 = 👍, -1 = 👎, 0 = rien. */
    suspend fun noter(id: String, note: Int): Fiche = corriger(s.post<Fiche>("/api/titres/$id/note", buildJsonObject { put("note", note) }.toString()))
    suspend fun memoriserChoix(id: String, version: String?, audio: Int?, sous: Int?) {
        s.texte("POST", "/api/titres/$id/choix", corps = buildJsonObject {
            if (version != null) put("version", version); if (audio != null) put("audio", audio); put("sous", sous ?: -1)
        }.toString())
    }

    // ---------- famille (profil administrateur) ----------
    suspend fun profilsAdmin(): List<Profil> = s.get("/api/admin/profils")
    suspend fun appareils(): List<Appareil> = s.get("/api/admin/appareils")
    /** Tableau de bord (administrateur) : lectures en cours, débit, processeur, mémoire, visionnage. */
    suspend fun tableau(): Tableau = s.get("/api/admin/tableau")
    /** Arrêter une lecture en cours (la personne est prévenue). */
    suspend fun stopperLecture(cle: String) { s.texte("POST", "/api/admin/lectures/stopper", corps = buildJsonObject { put("cle", cle) }.toString()) }
    /** Nombre de lectures en cours (pastille de l'icône du tableau de bord) ; 0 si le serveur ne le sait pas encore. */
    suspend fun nombreLectures(): Int = runCatching { s.get<NombreLectures>("/api/admin/lectures").lectures }.getOrDefault(0)
    /** Création ou modification d'un profil ; champs null = inchangés (code "" = retirer le code, ageMax -1 = tout). */
    suspend fun enregistrerProfil(id: String?, nom: String?, motDePasse: String?, code: String?, admin: Boolean?, ageMax: Int?): Profil {
        val corps = buildJsonObject {
            if (nom != null) put("nom", nom)
            if (!motDePasse.isNullOrEmpty()) put("motDePasse", motDePasse)
            if (code != null) put("code", code)
            if (admin != null) put("admin", admin)
            if (ageMax != null) { if (ageMax < 0) put("ageMax", kotlinx.serialization.json.JsonNull) else put("ageMax", ageMax) }
        }.toString()
        return JSON.decodeFromString(if (id == null) s.texte("POST", "/api/admin/profils", corps = corps) else s.texte("PATCH", "/api/admin/profils/$id", corps = corps))
    }
    suspend fun supprimerProfil(id: String) { s.texte("DELETE", "/api/admin/profils/$id") }
    suspend fun renommerAppareil(id: String, nom: String) { s.texte("PATCH", "/api/admin/appareils/$id", corps = buildJsonObject { put("nom", nom) }.toString()) }
    suspend fun retirerAppareil(id: String) { s.texte("DELETE", "/api/admin/appareils/$id") }

    // ---------- lecture ----------
    /** [arret] : le lecteur est fermé (la lecture disparaît tout de suite du tableau de bord). */
    suspend fun signaler(id: String, version: String, positionS: Long, dureeS: Long, fini: Boolean, audio: Int?, sous: Int?, arret: Boolean = false): ReponseLecture =
        s.post("/api/lecture", buildJsonObject {
            put("id", id); put("version", version); put("position", positionS); put("duree", dureeS); put("fini", fini)
            if (arret) put("arret", true)
            if (audio != null) put("audio", audio); put("sous", sous ?: -1)
        }.toString())

    /** Fichier tel quel (lecture directe, jamais de conversion). */
    fun adresseFichier(version: String): String = s.url("/api/fichiers/$version").toString()
}
