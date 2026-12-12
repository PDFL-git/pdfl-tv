package fr.pdfl.tv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.text.Normalizer
import java.util.concurrent.TimeUnit

data class ChaineDirect(
    val id: String,
    val nom: String,
    val logo: String?,
    val groupe: String,
    val url: String,
    val numero: Int,
    val categorie: String = "Autres",
)

object Direct {
    /** Adresse locale de Dispatcharr sur le NAS (à la maison). */
    var urlLocale: String = "http://192.168.1.79:9191/output/m3u"

    /** Adresse extérieure de Dispatcharr (accessible de partout). */
    var urlExterieure: String = "https://pdfl-direct.duckdns.org/output/m3u"

    private val ordreFrancais: List<Pair<Int, List<String>>> = listOf(
        1 to listOf("tf1"),
        2 to listOf("france 2", "france2"),
        3 to listOf("france 3", "france3"),
        4 to listOf("canal+", "canal plus", "canal+ sport", "canal+ cinema", "canal+ series"),
        5 to listOf("france 5", "france5"),
        6 to listOf("m6"),
        7 to listOf("arte"),
        8 to listOf("c8"),
        9 to listOf("w9"),
        10 to listOf("tmc"),
        11 to listOf("tfx"),
        12 to listOf("nrj 12", "nrj12"),
        13 to listOf("lcp", "public senat"),
        14 to listOf("france 4", "france4"),
        15 to listOf("bfm tv", "bfmtv"),
        16 to listOf("cnews", "c news"),
        17 to listOf("lci"),
        18 to listOf("franceinfo", "france info"),
        19 to listOf("gulli"),
        20 to listOf("6ter", "6 ter"),
        21 to listOf("rmc story"),
        22 to listOf("rmc decouverte"),
        23 to listOf("cherie 25"),
        24 to listOf("l'equipe", "lequipe", "l equipe"),
        25 to listOf("tv5monde", "tv5 monde"),
        26 to listOf("teva"),
        27 to listOf("paris premiere"),
        28 to listOf("serie club"),
        29 to listOf("ab1"),
        30 to listOf("13eme rue", "13e rue"),
    )

    private fun normaliser(s: String): String {
        val clean = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return clean.replace(Regex("\\([^)]*\\)"), " ")
            .replace(Regex("\\[[^]]*\\]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun rangFrancais(nom: String): Int {
        val n = normaliser(nom)
        for ((rang, motifs) in ordreFrancais) {
            if (motifs.any { m ->
                    n == m ||
                        n.startsWith("$m ") ||
                        n.endsWith(" $m") ||
                        n.contains(" $m ")
                }) {
                return rang
            }
        }
        return Int.MAX_VALUE
    }

    fun categorieFiltre(groupe: String, nom: String): String {
        val g = normaliser(groupe)
        val n = normaliser(nom)
        return when {
            rangFrancais(nom) <= 30 || g.contains("france") || g.contains("tnt") || n.contains("(france)") -> "France"
            g.contains("sport") || n.contains("sport") || n.contains("bein") || n.contains("foot") || n.contains("golf") || n.contains("equipe") -> "Sports"
            g.contains("news") || g.contains("info") || g.contains("bfm") || g.contains("cnews") || g.contains("lci") -> "Infos"
            g.contains("movie") || g.contains("film") || g.contains("serie") || g.contains("cinema") -> "Cinéma & Séries"
            g.contains("music") || n.contains("trace") || n.contains("nrj") -> "Musique"
            g.contains("kid") || g.contains("anim") || g.contains("jeunesse") || n.contains("gulli") -> "Jeunesse"
            g.contains("entertain") || g.contains("divert") || g.contains("general") -> "Divertissement"
            else -> "Autres"
        }
    }

    /**
     * Utilise l'adresse locale uniquement si le serveur PDFL est lui-même joint sur une IP locale (192.168.x.x).
     * Sinon (connexion via domaine externe ou hors domicile), passe directement par l'adresse extérieure.
     */
    fun urlActive(serveur: Serveur): String {
        val base = serveur.adresseActive
        val estLocal = !serveur.dehors && (base.contains("192.168.") || base.contains("10.") || base.contains("127.0.0.1"))
        return if (estLocal) urlLocale else urlExterieure
    }

    suspend fun chargerChaines(serveur: Serveur): List<ChaineDirect> = withContext(Dispatchers.IO) {
        val preferee = urlActive(serveur)
        val (urlUtilisee, texte) = if (preferee == urlLocale) {
            val rapide = serveur.http.newBuilder()
                .connectTimeout(2, TimeUnit.SECONDS)
                .readTimeout(4, TimeUnit.SECONDS)
                .build()
            runCatching { urlLocale to telecharger(rapide, urlLocale) }
                .getOrElse { urlExterieure to telecharger(serveur.http, urlExterieure) }
        } else {
            urlExterieure to telecharger(serveur.http, urlExterieure)
        }

        val externe = urlUtilisee == urlExterieure
        val lignes = texte.lines()
        val brutes = mutableListOf<ChaineDirect>()
        var i = 0
        while (i < lignes.size) {
            val l = lignes[i].trim()
            if (l.startsWith("#EXTINF:")) {
                val nom = l.substringAfterLast(",").trim()
                var logo = Regex("""tvg-logo="([^"]*)"""").find(l)?.groupValues?.get(1)?.ifBlank { null }
                var groupe = Regex("""group-title="([^"]*)"""").find(l)?.groupValues?.get(1)?.ifBlank { null } ?: "Direct"
                val tvgId = Regex("""tvg-id="([^"]*)"""").find(l)?.groupValues?.get(1)?.ifBlank { null } ?: "ch-${brutes.size + 1}"

                var j = i + 1
                var flux = ""
                while (j < lignes.size) {
                    val suivante = lignes[j].trim()
                    if (suivante.startsWith("#EXTINF:")) break
                    if (suivante.startsWith("#EXTGRP:")) {
                        groupe = suivante.removePrefix("#EXTGRP:").trim().ifBlank { groupe }
                    } else if (suivante.isNotEmpty() && !suivante.startsWith("#")) {
                        flux = suivante
                        break
                    }
                    j++
                }

                if (flux.startsWith("http")) {
                    if (externe) {
                        flux = flux.replace("http://192.168.1.79:9191", "https://pdfl-direct.duckdns.org")
                        logo = logo?.replace("http://192.168.1.79:9191", "https://pdfl-direct.duckdns.org")
                    }
                    val cat = categorieFiltre(groupe, nom)
                    brutes.add(ChaineDirect(tvgId, nom, logo, groupe, flux, brutes.size + 1, cat))
                    i = j
                }
            }
            i++
        }

        val triees = brutes.sortedWith(
            compareBy<ChaineDirect> { rangFrancais(it.nom) }
                .thenBy { if (it.categorie == "France") 0 else 1 }
                .thenBy { it.nom.lowercase() }
        )
        triees.mapIndexed { idx, c -> c.copy(numero = idx + 1) }
    }

    private fun telecharger(http: okhttp3.OkHttpClient, url: String): String {
        val req = Request.Builder().url(url).build()
        return http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw Exception("HTTP ${r.code} sur $url")
            r.body?.string() ?: ""
        }
    }
}
