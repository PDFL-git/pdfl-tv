package fr.pdfl.bureau

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import fr.pdfl.tv.data.JSON
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

@Serializable
data class FichierGithubPc(val name: String = "", val browser_download_url: String = "", val size: Long = 0)

@Serializable
data class VersionGithubPc(val tag_name: String = "", val body: String = "", val assets: List<FichierGithubPc> = emptyList())

/** Nouvelle version de l'appli PC : numéro, adresse de l'installateur, taille, notes. */
data class NouveautePc(val numero: Int, val url: String, val taille: Long, val notes: String)

/** Mise à jour depuis les Releases GitHub (étiquettes « pc-0.N », installateur pdfl-tv-pc-setup.exe). */
object MiseAJourPc {
    private val http = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(120, TimeUnit.SECONDS).build()

    suspend fun verifier(): NouveautePc? = withContext(Dispatchers.IO) {
        if (App.version <= 0) return@withContext null
        runCatching {
            // les versions TV (« v0.N ») sortent souvent : on feuillette jusqu'à trouver une version PC (5 pages de 100 au plus)
            var v: VersionGithubPc? = null
            for (page in 1..5) {
                val req = Request.Builder().url("https://api.github.com/repos/PDFL-git/pdfl-tv/releases?per_page=100&page=$page")
                    .header("Accept", "application/vnd.github+json").header("User-Agent", "pdfl-pc").build()
                val liste = http.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) null else JSON.decodeFromString<List<VersionGithubPc>>(r.body?.string() ?: "[]")
                } ?: break
                // GitHub ne range pas les versions dans un ordre fiable : on regarde toutes les pages et on garde la plus haute
                val m = liste.filter { it.tag_name.startsWith("pc-") && it.assets.any { a -> a.name.endsWith(".exe") } }
                    .maxByOrNull { Regex("(\\d+)$").find(it.tag_name)?.groupValues?.get(1)?.toIntOrNull() ?: 0 }
                fun num(x: VersionGithubPc?) = x?.let { Regex("(\\d+)$").find(it.tag_name)?.groupValues?.get(1)?.toIntOrNull() } ?: 0
                if (num(m) > num(v)) v = m
                if (liste.size < 100) break
            }
            val w = v ?: return@runCatching null
            val n = Regex("(\\d+)$").find(w.tag_name)?.groupValues?.get(1)?.toIntOrNull() ?: return@runCatching null
            val msi = w.assets.firstOrNull { it.name.endsWith(".exe") } ?: return@runCatching null
            if (n > App.version) NouveautePc(n, msi.browser_download_url, msi.size, w.body.lines().firstOrNull() ?: "") else null
        }.getOrNull()
    }

    /** Télécharge l'installateur, le lance (installation par-dessus, sans droits administrateur) et ferme l'appli. */
    suspend fun installer(n: NouveautePc, progression: (Float) -> Unit): Nothing = withContext(Dispatchers.IO) {
        val fichier = File(System.getProperty("java.io.tmpdir"), "pdfl-tv-pc-setup-${n.numero}.exe")
        http.newCall(Request.Builder().url(n.url).header("User-Agent", "pdfl-pc").build()).execute().use { r ->
            if (!r.isSuccessful) throw Exception("téléchargement impossible (HTTP ${r.code})")
            val corps = r.body ?: throw Exception("téléchargement vide")
            val total = corps.contentLength().takeIf { it > 0 } ?: n.taille
            fichier.outputStream().use { sortie ->
                corps.byteStream().use { entree ->
                    val tampon = ByteArray(256 * 1024); var lu = 0L
                    while (true) {
                        val k = entree.read(tampon); if (k < 0) break
                        sortie.write(tampon, 0, k); lu += k
                        if (total > 0) progression((lu.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
        }
        // installation silencieuse ; l'installateur rouvre PDFL à la fin
        ProcessBuilder(fichier.absolutePath, "/VERYSILENT", "/SUPPRESSMSGBOXES", "/NORESTART").start()
        Lecteur.arreter()
        delay(500)
        exitProcess(0)
    }
}

@Composable
fun FenetreMiseAJour() {
    val portee = rememberCoroutineScope()
    var n by remember { mutableStateOf<NouveautePc?>(null) }
    var plusTard by remember { mutableStateOf(false) }
    var progression by remember { mutableStateOf<Float?>(null) }
    var message by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        while (true) {
            if (progression == null) MiseAJourPc.verifier()?.let { if (it.numero != n?.numero) { n = it; plusTard = false } }
            delay(60 * 60_000L)
        }
    }
    val x = n ?: return
    if (plusTard) return
    Dialog(onDismissRequest = { if (progression == null) plusTard = true }) {
        Column(Modifier.width(560.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF1F1F1F)).padding(28.dp)) {
            Text("Nouvelle version de PDFL", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text("Version 0.${x.numero} (tu as la 0.${App.version})", color = Couleurs.gris, fontSize = 15.sp)
            if (x.notes.isNotBlank()) Text(x.notes, color = Color(0xFFE5E5E5), fontSize = 15.sp, modifier = Modifier.padding(top = 10.dp))
            Spacer(Modifier.height(22.dp))
            val p = progression
            if (p != null) {
                Text("Téléchargement… ${(p * 100).toInt()} %", color = Color.White, fontSize = 16.sp)
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x55FFFFFF))) {
                    Box(Modifier.fillMaxWidth(p).height(6.dp).background(Couleurs.rouge))
                }
            } else Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Bouton("Installer", principal = true) {
                    progression = 0f; message = ""
                    portee.launch {
                        runCatching { MiseAJourPc.installer(x) { progression = it } }.onFailure { message = "Échec : ${it.message}"; progression = null }
                    }
                }
                Bouton("Plus tard") { plusTard = true }
            }
            if (message.isNotEmpty()) Text(message, color = Couleurs.rouge, fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp))
        }
    }
}
