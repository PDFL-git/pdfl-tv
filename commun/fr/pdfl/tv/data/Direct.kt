package fr.pdfl.tv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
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
    /** Adresse locale de Dispatcharr sur le NAS. */
    var urlM3u: String = "http://192.168.1.79:9191/output/m3u"

    suspend fun chargerChaines(http: OkHttpClient): List<ChaineDirect> = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(urlM3u).build()
        val texte = http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw Exception("HTTP ${r.code}")
            r.body?.string() ?: ""
        }
        val lignes = texte.lines()
        val res = mutableListOf<ChaineDirect>()
        var num = 1
        var i = 0
        while (i < lignes.size) {
            val l = lignes[i].trim()
            if (l.startsWith("#EXTINF:")) {
                val url = lignes.getOrNull(i + 1)?.trim() ?: ""
                if (url.startsWith("http")) {
                    val nom = l.substringAfterLast(",").trim()
                    val logo = Regex("""tvg-logo="([^"]*)"""").find(l)?.groupValues?.get(1)?.ifBlank { null }
                    val groupe = Regex("""group-title="([^"]*)"""").find(l)?.groupValues?.get(1)?.ifBlank { null } ?: "Direct"
                    val tvgId = Regex("""tvg-id="([^"]*)"""").find(l)?.groupValues?.get(1)?.ifBlank { null } ?: "ch-$num"
                    res.add(ChaineDirect(tvgId, nom, logo, groupe, url, num++))
                    i++
                }
            }
            i++
        }
        res
    }
}
