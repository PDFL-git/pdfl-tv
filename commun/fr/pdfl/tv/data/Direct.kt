package fr.pdfl.tv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class ChaineDirect(
    val id: String,
    val nom: String,
    val logo: String?,
    val groupe: String,
    val url: String,
    val numero: Int,
)

object Direct {
    /** Adresse locale de Dispatcharr sur le NAS (à la maison). */
    var urlLocale: String = "http://192.168.1.79:9191/output/m3u"

    /** Adresse extérieure de Dispatcharr (accessible de partout). */
    var urlExterieure: String = "https://pdfl-direct.duckdns.org/output/m3u"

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
            // En local : test rapide (2 s), bascule automatique sur l'adresse extérieure en cas d'échec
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
        val res = mutableListOf<ChaineDirect>()
        var num = 1
        var i = 0
        while (i < lignes.size) {
            val l = lignes[i].trim()
            if (l.startsWith("#EXTINF:")) {
                val nom = l.substringAfterLast(",").trim()
                var logo = Regex("""tvg-logo="([^"]*)"""").find(l)?.groupValues?.get(1)?.ifBlank { null }
                var groupe = Regex("""group-title="([^"]*)"""").find(l)?.groupValues?.get(1)?.ifBlank { null } ?: "Direct"
                val tvgId = Regex("""tvg-id="([^"]*)"""").find(l)?.groupValues?.get(1)?.ifBlank { null } ?: "ch-$num"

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
                    res.add(ChaineDirect(tvgId, nom, logo, groupe, flux, num++))
                    i = j
                }
            }
            i++
        }
        res
    }

    private fun telecharger(http: okhttp3.OkHttpClient, url: String): String {
        val req = Request.Builder().url(url).build()
        return http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw Exception("HTTP ${r.code} sur $url")
            r.body?.string() ?: ""
        }
    }
}
