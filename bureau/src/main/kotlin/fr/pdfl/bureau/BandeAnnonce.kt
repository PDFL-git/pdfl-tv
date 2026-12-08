package fr.pdfl.bureau

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.StringArray
import com.sun.jna.ptr.PointerByReference
import kotlinx.coroutines.delay
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ImageInfo
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Bandes-annonces YouTube en fond (accueil, fiche), comme Netflix : l'adresse de la vidéo est trouvée par yt-dlp
 * (installé avec l'appli, mis à jour une fois par jour), mpv la lit sans fenêtre et chaque image est dessinée dans
 * l'appli. Si quoi que ce soit échoue, l'image fixe reste : rien ne s'affiche en erreur.
 */
object BandeAnnonce {
    @Suppress("FunctionName")
    private interface Mpv : Library {
        fun mpv_create(): Pointer?
        fun mpv_initialize(h: Pointer): Int
        fun mpv_set_option_string(h: Pointer, nom: String, valeur: String): Int
        fun mpv_set_property_string(h: Pointer, nom: String, valeur: String): Int
        fun mpv_command(h: Pointer, args: StringArray): Int
        fun mpv_wait_event(h: Pointer, timeout: Double): Pointer
        fun mpv_terminate_destroy(h: Pointer)
        fun mpv_render_context_create(res: PointerByReference, h: Pointer, params: Pointer): Int
        fun mpv_render_context_update(ctx: Pointer): Long
        fun mpv_render_context_render(ctx: Pointer, params: Pointer): Int
        fun mpv_render_context_free(ctx: Pointer)
        fun mpv_render_context_set_update_callback(ctx: Pointer, cb: Rappel?, donnee: Pointer?)
        fun mpv_request_log_messages(h: Pointer, niveau: String): Int
        fun mpv_get_property_string(h: Pointer, nom: String): Pointer?
        fun mpv_free(p: Pointer)
    }
    /** Appelé par mpv quand une nouvelle image est prête. */
    fun interface Rappel : com.sun.jna.Callback { fun invoke(donnee: Pointer?) }
    private val mpv: Mpv? by lazy {
        runCatching {
            val dll = File(App.ressources, "libmpv-2.dll")
            Native.load(if (dll.exists()) dll.absolutePath else "libmpv-2", Mpv::class.java, mapOf(Library.OPTION_STRING_ENCODING to "UTF-8"))
        }.onFailure { Journal.erreur("bande-annonce", it) }.getOrNull()
    }

    /** Son coupé (comme Netflix au départ) ; mémorisé. */
    val muet = mutableStateOf(Prefs.oui("baMuet", true))
    fun changerMuet(v: Boolean) { muet.value = v; Prefs.ecrireOui("baMuet", v); muetAChanger = true }
    /** Le son est changé par le fil de la bande-annonce lui-même (depuis l'écran, mpv pouvait bloquer l'image). */
    @Volatile private var muetAChanger = false

    /** Image courante (mise à jour par le fil de mpv) et son numéro (pour redessiner). */
    val image = mutableStateOf<Bitmap?>(null)
    val numero = mutableIntStateOf(0)
    val enCours = mutableStateOf<String?>(null)       // id YouTube lu en ce moment
    val fini = mutableIntStateOf(0)                   // augmente à la fin d'une bande-annonce

    /** Numéro de la lecture voulue : un fil dont le numéro n'est plus le bon s'arrête de lui-même. */
    @Volatile private var generation = 0
    @Volatile private var proprietes: ((String, String) -> Unit)? = null
    private val rappels = java.util.Collections.synchronizedList(mutableListOf<Rappel>())

    // ---------- yt-dlp ----------
    private val dossier = File(System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home"), "PDFL")
    private val ytdlp: File? by lazy {
        runCatching {
            val local = File(dossier, "yt-dlp.exe")
            val fourni = File(App.ressources, "yt-dlp.exe")
            if (!local.exists() && fourni.exists()) fourni.copyTo(local, overwrite = true)
            if (!local.exists()) return@runCatching null
            // mise à jour une fois par jour (YouTube change souvent)
            val marque = File(dossier, "yt-dlp.maj")
            if (System.currentTimeMillis() - marque.lastModified() > 24 * 3600_000L) {
                marque.writeText(System.currentTimeMillis().toString())
                thread(isDaemon = true) { runCatching { executer(local, listOf("-U"), 120) } }
            }
            local
        }.getOrNull()
    }
    private fun executer(exe: File, args: List<String>, secondes: Long): String {
        val p = ProcessBuilder(listOf(exe.absolutePath) + args).redirectErrorStream(true).start()
        val sortie = StringBuilder()
        val lecteur = thread(isDaemon = true) { runCatching { p.inputStream.bufferedReader().forEachLine { sortie.appendLine(it) } } }
        if (!p.waitFor(secondes, TimeUnit.SECONDS)) { p.destroyForcibly(); Journal.ecrire("bande-annonce : yt-dlp trop long, arrêté") }
        lecteur.join(2000)
        return sortie.toString()
    }

    /**
     * Deno (moteur JavaScript) : sans lui, YouTube bride le téléchargement à quelques dizaines de ko/s
     * (image figée, son qui continue) et ne donne pas les meilleures qualités. Téléchargé une fois depuis GitHub.
     */
    private val deno: File? by lazy {
        runCatching {
            val exe = File(dossier, "deno/deno.exe")
            if (exe.exists()) return@runCatching exe
            Journal.ecrire("bande-annonce : téléchargement de Deno (une seule fois)")
            val zip = File(dossier, "deno.zip")
            val c = java.net.URI("https://github.com/denoland/deno/releases/latest/download/deno-x86_64-pc-windows-msvc.zip").toURL().openConnection() as java.net.HttpURLConnection
            c.instanceFollowRedirects = true; c.connectTimeout = 15000; c.readTimeout = 60000
            c.inputStream.use { i -> zip.outputStream().use { o -> i.copyTo(o) } }
            exe.parentFile.mkdirs()
            java.util.zip.ZipInputStream(zip.inputStream()).use { z ->
                var e = z.nextEntry
                while (e != null) { if (e.name.endsWith("deno.exe")) File(exe.parentFile, "deno.exe").outputStream().use { z.copyTo(it) }; e = z.nextEntry }
            }
            zip.delete()
            exe.takeIf { it.exists() }
        }.onFailure { Journal.erreur("bande-annonce : Deno", it) }.getOrNull()
    }

    // bandes-annonces gardées sur le disque (meilleure qualité, lecture fluide, instantané la 2e fois), 3 Go au plus
    private val cache = File(dossier, "bandes-annonces").apply { mkdirs() }
    private val verrous = java.util.concurrent.ConcurrentHashMap<String, Any>()

    private fun fichiersDe(yt: String): List<File> {
        val l = cache.listFiles { f -> (f.name.startsWith("$yt.v.") || f.name.startsWith("$yt.a.")) && !f.name.endsWith(".part") && !f.name.endsWith(".ytdl") && f.length() > 0 }
            ?.toList() ?: emptyList()
        val v = l.firstOrNull { it.name.startsWith("$yt.v.") } ?: return emptyList()
        return listOfNotNull(v, l.firstOrNull { it.name.startsWith("$yt.a.") })
    }

    private fun menage() = runCatching {
        val l = cache.listFiles()?.sortedBy { it.lastModified() } ?: return@runCatching
        var total = l.sumOf { it.length() }
        for (f in l) { if (total < 3L shl 30) break; total -= f.length(); f.delete() }
    }

    /** Vidéo (1080p au plus, la meilleure) puis son de la bande-annonce, téléchargés une fois. */
    private fun fichiers(yt: String): List<File> {
        fichiersDe(yt).let { if (it.isNotEmpty()) { it.forEach { f -> f.setLastModified(System.currentTimeMillis()) }; return it } }
        val exe = ytdlp ?: return emptyList()
        synchronized(verrous.getOrPut(yt) { Any() }) {
            fichiersDe(yt).let { if (it.isNotEmpty()) return it }
            val js = deno?.let { listOf("--js-runtimes", "deno:" + it.absolutePath) } ?: emptyList()
            val url = "https://www.youtube.com/watch?v=$yt"
            val t0 = System.currentTimeMillis()
            val base = js + listOf("--no-warnings", "--no-playlist", "--no-mtime", "-N", "4")
            val v = executer(exe, base + listOf("-f", "bv*[height<=1080][vcodec^=avc1]/bv*[height<=1080][vcodec^=vp09]/bv*[height<=1080]/b[height<=1080]/b",
                "-o", File(cache, "$yt.v.%(ext)s").absolutePath, url), 180)
            executer(exe, base + listOf("-f", "ba[ext=m4a]/ba", "-o", File(cache, "$yt.a.%(ext)s").absolutePath, url), 120)
            val r = fichiersDe(yt)
            if (r.isEmpty()) Journal.ecrire("bande-annonce $yt : échec de yt-dlp : " + v.lines().filter { it.contains("ERROR") }.take(3).joinToString(" | "))
            else Journal.ecrire("bande-annonce $yt : téléchargée en ${(System.currentTimeMillis() - t0) / 1000} s (${r.sumOf { it.length() } / 1_000_000} Mo)")
            menage()
            return r
        }
    }

    /** Télécharge la bande-annonce à l'avance (en arrière-plan), pour qu'elle démarre tout de suite ensuite. */
    private val prechargements = java.util.concurrent.Executors.newFixedThreadPool(2) { r -> Thread(r, "pdfl-ba-avance").apply { isDaemon = true } }
    fun precharger(yt: String?) {
        if (yt == null || !Reglages.bandesAnnonces.value || fichiersDe(yt).isNotEmpty()) return
        prechargements.execute { runCatching { fichiers(yt) } }
    }

    /** Lance la bande-annonce (remplace celle en cours). */
    fun lire(yt: String) {
        if (enCours.value == yt) return
        val g = ++generation
        enCours.value = yt
        image.value = null
        thread(name = "pdfl-bande-annonce", isDaemon = true) { runCatching { boucle(yt, g) }.onFailure { Journal.erreur("bande-annonce", it) } }
    }

    fun arreter() {
        generation++
        enCours.value = null
        image.value = null
    }

    // mpv_render_param : { int type ; void* data } = 16 octets sur Windows 64 bits
    private fun params(vararg p: Pair<Int, Pointer?>): Memory {
        val m = Memory(16L * (p.size + 1)).apply { clear() }
        p.forEachIndexed { i, (t, d) -> m.setInt(16L * i, t); m.setPointer(16L * i + 8, d) }
        return m
    }
    private fun texte(s: String) = Memory(s.length + 1L).apply { setString(0, s, "UTF-8") }

    private fun boucle(yt: String, g: Int) {
        val l = mpv ?: return
        val urls = fichiers(yt).map { it.absolutePath }
        if (urls.isEmpty() || g != generation || Lecteur.occupe()) return
        val h = l.mpv_create() ?: return
        var ctx: Pointer? = null
        try {
            fun opt(n: String, v: String) = l.mpv_set_option_string(h, n, v)
            opt("config", "no"); opt("terminal", "no"); opt("vo", "libmpv"); opt("hwdec", "auto-copy-safe")
            opt("idle", "yes"); opt("keep-open", "no"); opt("osc", "no"); opt("input-default-bindings", "no")
            opt("mute", if (muet.value) "yes" else "no"); opt("volume", "60"); opt("cache", "yes"); opt("ytdl", "no")
            opt("vd-lavc-threads", "4"); opt("framedrop", "vo"); opt("audio-client-name", "PDFL")
            if (l.mpv_initialize(h) < 0) return
            val r = PointerByReference()
            if (l.mpv_render_context_create(r, h, params(1 to texte("sw"))) < 0) return
            ctx = r.value
            // mpv prévient quand une image est prête (sans ça, la vidéo pouvait se figer alors que le son continuait)
            val pret = java.util.concurrent.atomic.AtomicBoolean(true)
            val rappel = Rappel { pret.set(true) }
            rappels.add(rappel)                       // gardé en mémoire tant que mpv peut l'appeler
            l.mpv_render_context_set_update_callback(r.value, rappel, null)
            l.mpv_request_log_messages(h, "warn")
            var dernierRendu = System.currentTimeMillis()
            if (g == generation) proprietes = { n, v -> runCatching { l.mpv_set_property_string(h, n, v) } }
            // son dans un fichier à part (YouTube sépare image et son) : donné avant l'ouverture
            if (urls.size > 1) l.mpv_set_property_string(h, "audio-files", urls[1])
            l.mpv_command(h, StringArray(arrayOf("loadfile", urls[0], "replace"), "UTF-8"))
            val larg = 1920; val haut = 1080
            val taille = Memory(8).apply { setInt(0, larg); setInt(4, haut) }
            val pas = Memory(8).apply { setLong(0, larg * 4L) }
            val tampon = Memory(larg * haut * 4L)
            val format = texte("bgr0")
            val rendu = params(17 to taille, 18 to format, 19 to pas, 20 to tampon)
            val octets = ByteArray(larg * haut * 4)
            val info = ImageInfo.makeN32(larg, haut, ColorAlphaType.PREMUL)
            var bitmaps = listOf(Bitmap().apply { allocPixels(info) }, Bitmap().apply { allocPixels(info) })
            var k = 0
            var audioAjoute = false
            var suivi = System.currentTimeMillis()
            var rendus = 0
            while (g == generation && !Lecteur.occupe()) {
                if (muetAChanger) { muetAChanger = false; l.mpv_set_property_string(h, "mute", if (muet.value) "yes" else "no") }
                // contrôle toutes les 5 s : images affichées, position (dans le journal, pour les soucis d'image figée)
                if (System.currentTimeMillis() - suivi > 5000) {
                    suivi = System.currentTimeMillis()
                    val lire = { n: String -> l.mpv_get_property_string(h, n)?.let { x -> val v = x.getString(0, "UTF-8"); l.mpv_free(x); v } }
                    Journal.ecrire("bande-annonce $yt : ${lire("time-pos")?.take(5)} s, $rendus images en 5 s, perdues ${lire("frame-drop-count")}, pause ${lire("paused-for-cache")}")
                    rendus = 0
                }
                val ev = l.mpv_wait_event(h, 0.01)
                when (ev.getInt(0)) {
                    1 -> break                                           // arrêt
                    2 -> runCatching { val m = ev.getPointer(16); Journal.ecrire("bande-annonce mpv [${m.getPointer(0).getString(0)}] ${m.getPointer(16).getString(0).trim()}") }
                    8 -> if (!audioAjoute) {                             // fichier ouvert : piste son choisie ?
                        audioAjoute = true
                        val lire = { n: String -> l.mpv_get_property_string(h, n)?.let { x -> val v = x.getString(0, "UTF-8"); l.mpv_free(x); v } }
                        if (lire("aid") == "no" && urls.size > 1) l.mpv_command(h, StringArray(arrayOf("audio-add", urls[1], "select"), "UTF-8"))
                        Journal.ecrire("bande-annonce $yt : lecture (son ${lire("aid")}, coupé ${lire("mute")}, ${lire("current-ao") ?: "pas de sortie son"})")
                    }
                    7 -> { fini.intValue++; break }                      // fin de la bande-annonce
                }
                val c = ctx ?: break
                // nouvelle image annoncée, ou par sécurité toutes les 100 ms
                if (!pret.getAndSet(false) && System.currentTimeMillis() - dernierRendu < 100) continue
                if (l.mpv_render_context_update(c) and 1L != 0L) {
                    dernierRendu = System.currentTimeMillis()
                    l.mpv_render_context_render(c, rendu)
                    tampon.read(0, octets, 0, octets.size)
                    // mpv laisse l'octet de transparence à 0 : on le met à 255 (sinon l'image s'ajoute au fond, toute délavée)
                    var i = 3; while (i < octets.size) { octets[i] = -1; i += 4 }
                    val b = bitmaps[k]; k = 1 - k
                    b.installPixels(info, octets, larg * 4)
                    if (g == generation) { image.value = b; numero.intValue++ }
                    rendus++
                }
            }
        } finally {
            if (g == generation) { proprietes = null; image.value = null }
            ctx?.let { runCatching { l.mpv_render_context_set_update_callback(it, null, null); l.mpv_render_context_free(it) } }
            if (rappels.size > 20) rappels.subList(0, 10).clear()
            runCatching { l.mpv_terminate_destroy(h) }
        }
    }
}

/**
 * Bande-annonce par-dessus une image de fond : commence après [delai] ms, apparaît en fondu, s'arrête quand
 * l'écran disparaît ou quand un film démarre. Bouton son en bas à droite.
 */
@Composable
fun BoxScope.BandeAnnonceFond(yt: String?, delai: Long = 2500, coinSon: Modifier = Modifier.align(Alignment.BottomEnd).padding(end = 56.dp, bottom = 40.dp)) {
    if (yt == null || !Reglages.bandesAnnonces.value) return
    var demarree by remember(yt) { mutableStateOf(false) }
    LaunchedEffect(yt) { BandeAnnonce.precharger(yt); delay(delai); demarree = true; BandeAnnonce.lire(yt) }
    DisposableEffect(yt) { onDispose { if (BandeAnnonce.enCours.value == yt) BandeAnnonce.arreter() } }
    val img = BandeAnnonce.image.value
    val visible = demarree && img != null && BandeAnnonce.enCours.value == yt
    val opacite by animateFloatAsState(if (visible) 1f else 0f, tween(900), label = "ba")
    if (opacite > 0f) {
        BandeAnnonce.numero.intValue      // relu : redessine à chaque nouvelle image
        Canvas(Modifier.fillMaxSize().clipToBounds().alpha(opacite)) {
            val b = BandeAnnonce.image.value ?: return@Canvas
            // remplir la zone en gardant les proportions (recadrage comme ContentScale.Crop, calé en haut)
            val e = maxOf(size.width / b.width, size.height / b.height)
            val w = (b.width * e).toInt(); val hh = (b.height * e).toInt()
            drawImage(b.asComposeImageBitmap(), dstOffset = IntOffset(((size.width - w) / 2).toInt(), 0), dstSize = IntSize(w, hh))
        }
    }
    if (visible) {
        val muet = BandeAnnonce.muet.value
        Box(coinSon.size(44.dp).clip(CircleShape).border(2.dp, Color(0xB3FFFFFF), CircleShape).background(Color(0x66000000)).main()
            .clickable { BandeAnnonce.changerMuet(!muet) }, contentAlignment = Alignment.Center) {
            Icon(if (muet) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp, if (muet) "Activer le son" else "Couper le son",
                tint = Color.White, modifier = Modifier.size(24.dp))
        }
    }
}
