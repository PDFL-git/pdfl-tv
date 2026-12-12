package fr.pdfl.tv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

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

    /** Adresse extérieure de Dispatcharr (depuis l'extérieur, ex. chez ton père). */
    var urlExterieure: String = "https://pdfl-direct.duckdns.org/output/m3u"

    fun urlActive(serveur: Serveur): String = if (serveur.dehors) urlExterieure else urlLocale

    suspend fun chargerChaines(serveur: Serveur): List<ChaineDirect> = withContext(Dispatchers.IO) {
        val url = urlActive(serveur)
        val req = Request.Builder().url(url).build()
        val texte = serveur.http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw Exception("HTTP ${r.code} sur $url")
            r.body?.string() ?: ""
        }
        val lignes = texte.lines()
        val res = mutableListOf<ChaineDirect>()
        var num = 1
        var i = 0
        while (i < lignes.size) {
            val l = lignes[i].trim()
            if (l.startsWith("#EXTINF:")) {
                val nom = l.substringAfterLast(",").trim()
                val logo = Regex("""tvg-logo="([^"]*)"""").find(l)?.groupValues?.get(1)?.ifBlank { null }
                var groupe = Regex("""group-title="([^"]*)"""").find(l)?.groupValues?.get(1)?.ifBlank { null } ?: "Direct"
                val tvgId = Regex("""tvg-id="([^"]*)"""").find(l)?.groupValues?.get(1)?.ifBlank { null } ?: "ch-$num"

                // Cherche l'URL du flux en ignorant les lignes vides et balises intermédiaires (#EXTGRP, #EXTVLCOPT...)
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
                    res.add(ChaineDirect(tvgId, nom, logo, groupe, flux, num++))
                    i = j
                }
            }
            i++
        }
        res
    }
}
