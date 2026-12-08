package fr.pdfl.tv.data

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Tout ce que l'appli demande au serveur Jellyfin (mêmes données que l'interface web PDFL). */
class Bibliotheque(val s: Serveur) {

    // champs demandés pour les vignettes (badges, bande-annonce, logo) et pour les fiches
    private val champsListe = "Overview,Genres,MediaSources,ProviderIds,RemoteTrailers,OfficialRating,CriticRating,CommunityRating,ProductionYear,PremiereDate,ChildCount,Path,Taglines"
    private val champsFiche = "$champsListe,People,MediaStreams,EndDate,Status,RecursiveItemCount,OriginalTitle"
    private val images = "Primary,Backdrop,Thumb,Logo"

    private val uid get() = s.utilisateurId

    // ---------- connexion ----------
    suspend fun profils(): List<Utilisateur> = s.get("/Users/Public")

    suspend fun connecter(nom: String, motDePasse: String): Authentification {
        val corps = buildJsonObject { put("Username", nom); put("Pw", motDePasse) }
        return JSON.decodeFromString(s.texte("POST", "/Users/AuthenticateByName", corps = corps.toString(), avecJeton = false))
    }

    suspend fun connexionRapideDebut(): ConnexionRapide =
        JSON.decodeFromString(s.texte("POST", "/QuickConnect/Initiate", avecJeton = false))

    suspend fun connexionRapideEtat(secret: String): ConnexionRapide =
        JSON.decodeFromString(s.texte("GET", "/QuickConnect/Connect", mapOf("Secret" to secret), avecJeton = false))

    suspend fun connexionRapideFin(secret: String): Authentification {
        val corps = buildJsonObject { put("Secret", secret) }
        return JSON.decodeFromString(s.texte("POST", "/Users/AuthenticateWithQuickConnect", corps = corps.toString(), avecJeton = false))
    }

    suspend fun moi(): Utilisateur = s.get("/Users/Me")

    // ---------- listes ----------
    suspend fun elements(params: Map<String, Any?>): List<Element> {
        val p = mutableMapOf<String, Any?>("userId" to uid, "Fields" to champsListe, "EnableImageTypes" to images, "ImageTypeLimit" to 1)
        p.putAll(params)
        return s.get<Resultat>("/Items", p).Items
    }

    suspend fun reprendre(): List<Element> =
        s.get<Resultat>("/UserItems/Resume", mapOf("userId" to uid, "Limit" to 20, "MediaTypes" to "Video", "Fields" to champsListe, "EnableImageTypes" to images)).Items

    suspend fun aSuivre(): List<Element> =
        s.get<Resultat>("/Shows/NextUp", mapOf("userId" to uid, "Limit" to 20, "Fields" to champsListe, "EnableImageTypes" to images)).Items

    suspend fun maListe(): List<Element> = elements(mapOf(
        "Recursive" to true, "IncludeItemTypes" to "Movie,Series,BoxSet", "Filters" to "Likes", "SortBy" to "DateCreated", "SortOrder" to "Descending"))

    suspend fun ajoutsRecents(): List<Element> = elements(mapOf(
        "Recursive" to true, "IncludeItemTypes" to "Movie,Series", "SortBy" to "DateCreated", "SortOrder" to "Descending", "Limit" to 24))

    suspend fun sagas(): List<Element> = elements(mapOf(
        "Recursive" to true, "IncludeItemTypes" to "BoxSet", "SortBy" to "Random", "Limit" to 30))

    suspend fun parGenre(genre: String, limite: Int = 30): List<Element> = elements(mapOf(
        "Recursive" to true, "IncludeItemTypes" to "Movie", "Genres" to genre, "SortBy" to "Random", "Limit" to limite))

    suspend fun auHasard(): List<Element> = elements(mapOf(
        "Recursive" to true, "IncludeItemTypes" to "Movie,Series", "SortBy" to "Random", "Limit" to 30))

    /** Films (sagas regroupées) ou séries, triés par titre. */
    suspend fun tous(type: String): List<Element> = elements(mapOf(
        "Recursive" to true, "IncludeItemTypes" to type, "SortBy" to "SortName", "SortOrder" to "Ascending",
        "CollapseBoxSetItems" to (type == "Movie")))

    suspend fun recherche(texte: String): List<Element> = elements(mapOf(
        "Recursive" to true, "IncludeItemTypes" to "Movie,Series,BoxSet", "SearchTerm" to texte, "Limit" to 40))

    suspend fun element(id: String): Element =
        s.get("/Items/$id", mapOf("userId" to uid, "Fields" to champsFiche))

    suspend fun similaires(id: String): List<Element> =
        s.get<Resultat>("/Items/$id/Similar", mapOf("userId" to uid, "Limit" to 18, "Fields" to champsListe, "EnableImageTypes" to images)).Items

    suspend fun filmsDeSaga(id: String): List<Element> {
        val l = elements(mapOf("ParentId" to id, "IncludeItemTypes" to "Movie", "Recursive" to true, "SortBy" to "PremiereDate,ProductionYear,SortName"))
        return ordreSaga(id, l)
    }

    suspend fun sagaDe(film: Element): Element? {
        // la saga qui contient ce film (collections de la bibliothèque)
        return runCatching {
            elements(mapOf("Recursive" to true, "IncludeItemTypes" to "BoxSet", "Limit" to 200, "Fields" to "ChildCount"))
                .firstOrNull { saga -> runCatching { filmsIds(saga.Id).contains(film.Id) }.getOrDefault(false) }
        }.getOrNull()
    }

    private val cacheSagas = mutableMapOf<String, Set<String>>()
    private suspend fun filmsIds(sagaId: String): Set<String> = cacheSagas.getOrPut(sagaId) {
        s.get<Resultat>("/Items", mapOf("userId" to uid, "ParentId" to sagaId, "Recursive" to true, "IncludeItemTypes" to "Movie", "EnableImages" to false))
            .Items.map { it.Id }.toSet()
    }

    suspend fun saisons(serieId: String): List<Element> =
        s.get<Resultat>("/Shows/$serieId/Seasons", mapOf("userId" to uid, "Fields" to "ChildCount")).Items
            .sortedWith(compareBy({ (it.IndexNumber ?: 0) == 0 }, { it.IndexNumber ?: 0 }))   // spéciaux à la fin

    suspend fun episodes(serieId: String, saisonId: String): List<Element> =
        s.get<Resultat>("/Shows/$serieId/Episodes", mapOf("userId" to uid, "SeasonId" to saisonId,
            "Fields" to "Overview,MediaSources,Path", "EnableImageTypes" to "Primary,Thumb")).Items

    suspend fun prochainEpisode(serieId: String): Element? =
        s.get<Resultat>("/Shows/NextUp", mapOf("userId" to uid, "SeriesId" to serieId, "Fields" to "MediaSources,Overview")).Items.firstOrNull()

    // ---------- actions ----------
    suspend fun marquerVu(id: String, vu: Boolean) {
        if (vu) s.post("/UserPlayedItems/$id", mapOf("userId" to uid)) else s.delete("/UserPlayedItems/$id", mapOf("userId" to uid))
    }

    /** « Ma liste » = Likes (comme le 🔖 de l'interface web). */
    suspend fun maListe(id: String, dedans: Boolean) {
        if (dedans) s.post("/UserItems/$id/Rating", mapOf("userId" to uid, "likes" to true))
        else s.delete("/UserItems/$id/Rating", mapOf("userId" to uid))
    }

    /** 👍 = 10, 👎 = 1, rien = 0 (comme l'interface web). */
    suspend fun noter(id: String, note: Int) {
        s.post("/UserItems/$id/UserData", mapOf("userId" to uid), buildJsonObject { put("Rating", note) })
    }

    // ---------- lecture ----------
    suspend fun signalerDebut(id: String, source: String, audio: Int?, sous: Int?, ticks: Long) =
        s.post("/Sessions/Playing", corps = etatLecture(id, source, audio, sous, ticks, false))

    suspend fun signalerProgression(id: String, source: String, audio: Int?, sous: Int?, ticks: Long, pause: Boolean) =
        s.post("/Sessions/Playing/Progress", corps = etatLecture(id, source, audio, sous, ticks, pause))

    suspend fun signalerFin(id: String, source: String, ticks: Long) =
        s.post("/Sessions/Playing/Stopped", corps = buildJsonObject {
            put("ItemId", id); put("MediaSourceId", source); put("PositionTicks", ticks)
        })

    private fun etatLecture(id: String, source: String, audio: Int?, sous: Int?, ticks: Long, pause: Boolean) = buildJsonObject {
        put("ItemId", id); put("MediaSourceId", source); put("PositionTicks", ticks); put("IsPaused", pause)
        put("CanSeek", true); put("PlayMethod", "DirectPlay")
        if (audio != null) put("AudioStreamIndex", audio)
        put("SubtitleStreamIndex", sous ?: -1)
    }

    /** Fichier tel quel (lecture directe, jamais de conversion). */
    fun adresseFichier(id: String, source: String): String =
        s.url("/Videos/$id/stream", mapOf("static" to true, "mediaSourceId" to source)).toString()

    // ---------- ordre de visionnage des sagas (même réglage que l'interface web) ----------
    private val chrono: List<List<Any>> = listOf(
        // Star Wars : I, II, III, Solo, Rogue One, IV, V, VI, The Mandalorian & Grogu, VII, VIII, IX
        listOf("1893", "1894", "1895", "348350", "330459", "11", "1891", "1892", Regex("mandalorian", RegexOption.IGNORE_CASE), "140607", "181808", "181812"),
        listOf("259316", "338952", "338953", "671", "672", "673", "674", "675", "767", "12444", "12445"),
        listOf("211672", "438148", "20352", "93456", "324852", "519182"),
        listOf("62211", "585"),
    )

    private fun rang(liste: List<Any>, e: Element) = liste.indexOfFirst { k ->
        if (k is Regex) k.containsMatchIn(e.Name) || k.containsMatchIn(e.OriginalTitle ?: "") else e.ProviderIds["Tmdb"] == k
    }

    suspend fun ordreSaga(sagaId: String, films: List<Element>): List<Element> {
        val choix = runCatching {
            s.get<PreferencesAffichage>("/DisplayPreferences/pdfl-sagas", mapOf("userId" to uid, "client" to "pdfl"))
                .CustomPrefs["ordre-$sagaId"]
        }.getOrNull()?.split(",")?.filter { it.isNotBlank() } ?: emptyList()
        if (choix.isNotEmpty()) return films.sortedBy { f -> choix.indexOf(f.Id).let { if (it < 0) 1_000_000 else it } }
        val liste = chrono.firstOrNull { l -> films.count { rang(l, it) >= 0 } >= minOf(3, films.size) && films.any { rang(l, it) >= 0 } }
            ?: return films
        val res = films.filter { rang(liste, it) >= 0 }.sortedBy { rang(liste, it) }.toMutableList()
        films.forEachIndexed { i, f ->
            if (rang(liste, f) >= 0) return@forEachIndexed
            val avant = films.subList(0, i).lastOrNull { it in res }
            res.add(if (avant != null) res.indexOf(avant) + 1 else 0, f)
        }
        return res
    }

}
