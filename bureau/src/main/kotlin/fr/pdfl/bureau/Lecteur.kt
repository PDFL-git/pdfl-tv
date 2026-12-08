package fr.pdfl.bureau

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.StringArray
import fr.pdfl.tv.data.Fiche
import fr.pdfl.tv.data.Pistes
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.concurrent.thread

/** Fonctions de libmpv utilisées (https://mpv.io/manual/master/#embedding-into-other-programs-libmpv). */
@Suppress("FunctionName")
interface LibMpv : Library {
    fun mpv_create(): Pointer?
    fun mpv_initialize(h: Pointer): Int
    fun mpv_set_option_string(h: Pointer, nom: String, valeur: String): Int
    fun mpv_set_property_string(h: Pointer, nom: String, valeur: String): Int
    fun mpv_get_property_string(h: Pointer, nom: String): Pointer?
    fun mpv_free(p: Pointer)
    fun mpv_command(h: Pointer, args: StringArray): Int
    fun mpv_wait_event(h: Pointer, timeout: Double): Pointer
    fun mpv_wakeup(h: Pointer)
    fun mpv_terminate_destroy(h: Pointer)
}

/**
 * Lecteur PDFL pour PC : mpv dans sa propre fenêtre (plein écran par défaut), fichier lu tel quel,
 * HDR / Dolby Vision, pistes selon la règle de la maison, progression envoyée au serveur, épisode suivant enchaîné.
 * Touches de mpv : Espace pause · ← → 5 s · ↑ ↓ 1 min · F plein écran · # audio · J sous-titres · Q ou Retour arrière quitter.
 */
object Lecteur {
    private const val EV_SHUTDOWN = 1
    private const val EV_END_FILE = 7
    private const val EV_FILE_LOADED = 8
    private const val FIN_EOF = 0
    private const val FIN_ERREUR = 4

    @Volatile private var poignee: Pointer? = null
    @Volatile private var lib: LibMpv? = null

    private fun charger(): LibMpv {
        lib?.let { return it }
        val dll = File(App.ressources, "libmpv-2.dll")
        val nom = if (dll.exists()) dll.absolutePath else "libmpv-2"
        return Native.load(nom, LibMpv::class.java, mapOf(Library.OPTION_STRING_ENCODING to "UTF-8")).also { lib = it }
    }

    /** Ferme la lecture en cours (fermeture de l'appli). */
    fun arreter() {
        val l = lib ?: return; val h = poignee ?: return
        runCatching { l.mpv_command(h, StringArray(arrayOf("quit"), "UTF-8")) }
    }

    /**
     * ids : films ou épisodes à enchaîner. version / audio / sous : choix de la fiche (sinon mémorisés, sinon règle de la maison).
     * debut : secondes ; négatif = reprendre où on s'était arrêté (−5 s).
     */
    fun lancer(ids: List<String>, version: String? = null, audio: Int? = null, sous: Int? = null, debut: Long = 0L) {
        if (ids.isEmpty()) return
        if (poignee != null) { App.message.value = "Une lecture est déjà en cours."; return }
        thread(name = "pdfl-lecteur", isDaemon = true) {
            runCatching { jouer(ids, version, audio, sous, debut) }
                .onFailure { Journal.erreur("lecture", it); App.message.value = "Lecture impossible : ${it.message ?: it.javaClass.simpleName}" }
            poignee = null
            App.retourLecture.value++
        }
    }

    private fun jouer(ids: List<String>, versionDemandee: String?, audioDemande: Int?, sousDemande: Int?, debutDemande: Long) {
        val l = charger()
        val h = l.mpv_create() ?: throw Exception("mpv n'a pas pu démarrer")
        poignee = h
        fun opt(n: String, v: String) = l.mpv_set_option_string(h, n, v)
        fun prop(n: String, v: String) = l.mpv_set_property_string(h, n, v)
        fun cmd(vararg a: String) = l.mpv_command(h, StringArray(arrayOf(*a), "UTF-8"))
        fun lire(n: String): String? = l.mpv_get_property_string(h, n)?.let { p -> val s = p.getString(0, "UTF-8"); l.mpv_free(p); s }

        opt("config", "no")
        opt("terminal", "no")
        opt("title", "PDFL")
        opt("force-window", "yes")
        opt("idle", "yes")
        opt("keep-open", "no")
        opt("fullscreen", if (Reglages.pleinEcran.value) "yes" else "no")
        opt("osc", "yes")
        opt("script-opts", "osc-layout=bottombar,osc-seekbarstyle=bar,osc-hidetimeout=1500,osc-title=\${media-title}")
        opt("input-default-bindings", "yes")
        opt("input-vo-keyboard", "yes")
        opt("background-color", "#000000")
        opt("vo", "gpu-next")
        opt("hwdec", "auto-safe")
        opt("target-colorspace-hint", "yes")       // HDR envoyé tel quel si Windows est en HDR
        opt("cache", "yes")
        opt("demuxer-max-bytes", "1024MiB")
        opt("demuxer-max-back-bytes", "256MiB")
        opt("sub-auto", "no")
        opt("audio-file-auto", "no")
        opt("user-agent", "PDFL")
        opt("http-header-fields", "Authorization: Bearer ${App.serveur.jetonProfil}")
        if (Reglages.passthrough.value) {
            opt("audio-spdif", "ac3,eac3,dts,dts-hd,truehd")
            opt("audio-exclusive", "yes")
        }
        if (l.mpv_initialize(h) < 0) { l.mpv_terminate_destroy(h); throw Exception("mpv n'a pas pu s'initialiser") }
        cmd("keybind", "BS", "quit")
        cmd("keybind", "ENTER", "cycle fullscreen")
        cmd("keybind", "MBTN_LEFT_DBL", "cycle fullscreen")

        var file = ids
        var rang = 0
        var premier = true
        try {
            boucle@ while (rang < file.size) {
                val f = runBlocking { App.bib.fiche(file[rang]) }
                val v = f.versions.firstOrNull { it.id == (if (premier) versionDemandee else null) ?: f.choix.version } ?: f.versions.firstOrNull()
                    ?: throw Exception("aucun fichier pour « ${f.titre} »")
                val pistes = v.pistes
                val memeVersion = premier && versionDemandee != null || f.choix.version == null || f.choix.version == v.id
                val aVoulu = (if (premier) audioDemande else null) ?: f.choix.audio.takeIf { memeVersion }
                val sVoulu = (if (premier) sousDemande else null) ?: f.choix.sous.takeIf { memeVersion }
                val a = pistes.firstOrNull { it.Type == "Audio" && it.Index == aVoulu } ?: Pistes.audioParDefaut(pistes)
                var sous: Int? = when {
                    sVoulu == -1 -> null
                    sVoulu != null && pistes.any { it.Type == "Subtitle" && it.Index == sVoulu } -> sVoulu
                    else -> Pistes.sousTitreSelon(pistes, a)?.Index
                }
                var audio: Int? = a?.Index
                val debut = (if (premier) debutDemande else 0L).let { if (it < 0) (f.position - 5L).coerceAtLeast(0L) else it }
                premier = false

                // pistes du serveur (numéros du fichier) → numéros de mpv (1, 2, 3… par type, dans l'ordre du fichier)
                val audios = pistes.filter { it.Type == "Audio" && !it.IsExternal }.sortedBy { it.Index }
                val textes = pistes.filter { it.Type == "Subtitle" && !it.IsExternal }.sortedBy { it.Index }
                fun aid(i: Int?) = audios.indexOfFirst { it.Index == i }.let { if (it < 0) "auto" else (it + 1).toString() }
                fun sid(i: Int?) = textes.indexOfFirst { it.Index == i }.let { if (it < 0) "no" else (it + 1).toString() }

                prop("start", debut.toString())
                prop("aid", aid(audio))
                prop("sid", sid(sous))
                prop("force-media-title", titre(f))
                cmd("loadfile", App.bib.adresseFichier(v.id), "replace")

                var position = debut
                var duree = 0L
                var dernierEnvoi = System.currentTimeMillis()
                var charge = false
                var aidVu: String? = null
                while (true) {
                    val ev = l.mpv_wait_event(h, 0.5)
                    when (ev.getInt(0)) {
                        EV_SHUTDOWN -> { signaler(f, v.id, position, duree, false, audio, sous); return }
                        EV_FILE_LOADED -> charge = true
                        EV_END_FILE -> {
                            val raison = ev.getPointer(16)?.getInt(0) ?: -1
                            if (!charge && raison != FIN_ERREUR) continue
                            when (raison) {
                                FIN_EOF -> {
                                    val r = signaler(f, v.id, duree, duree, true, audio, sous)
                                    if (rang + 1 < file.size) { rang++; continue@boucle }
                                    val s = r?.suivant
                                    if (s != null && s.id != f.id) {
                                        cmd("show-text", "Épisode suivant : S${s.saison} É${s.numero} · ${s.titre}", "4000")
                                        file = listOf(s.id); rang = 0; continue@boucle
                                    }
                                    return
                                }
                                FIN_ERREUR -> throw Exception("mpv ne peut pas lire ce fichier")
                                else -> { signaler(f, v.id, position, duree, false, audio, sous); return }
                            }
                        }
                    }
                    if (!charge) continue
                    lire("time-pos")?.toDoubleOrNull()?.let { position = it.toLong() }
                    lire("duration")?.toDoubleOrNull()?.let { duree = it.toLong() }
                    // règle de la maison : on change la langue audio → les sous-titres suivent
                    val aidActuel = lire("aid")
                    if (aidVu != null && aidActuel != aidVu) {
                        val n = aidActuel?.toIntOrNull()
                        val nouvelle = if (n != null) audios.getOrNull(n - 1) else null
                        audio = nouvelle?.Index
                        sous = Pistes.sousTitreSelon(pistes, nouvelle)?.Index
                        prop("sid", sid(sous))
                        sous?.let { s -> pistes.firstOrNull { it.Index == s } }?.let { cmd("show-text", "Sous-titres : " + Pistes.nomSousTitre(it), "2500") }
                    }
                    aidVu = aidActuel
                    lire("sid")?.let { s -> sous = s.toIntOrNull()?.let { textes.getOrNull(it - 1)?.Index } }
                    if (System.currentTimeMillis() - dernierEnvoi > 10_000 && lire("pause") == "no") {
                        dernierEnvoi = System.currentTimeMillis()
                        val p = position; val d = duree; val au = audio; val so = sous
                        thread(isDaemon = true) { signaler(f, v.id, p, d, false, au, so) }
                    }
                }
            }
        } finally {
            poignee = null
            runCatching { l.mpv_terminate_destroy(h) }
        }
    }

    private fun titre(f: Fiche): String = if (f.episode != null) "${f.titre} · ${f.episode}" else f.titre

    private fun signaler(f: Fiche, version: String, pos: Long, duree: Long, fini: Boolean, audio: Int?, sous: Int?) =
        if (pos < 5 && !fini) null
        else runCatching { runBlocking { App.bib.signaler(f.id, version, pos, duree, fini, audio, sous) } }.getOrNull()
}
