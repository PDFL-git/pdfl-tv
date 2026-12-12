package fr.pdfl.bureau

import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.StringArray
import fr.pdfl.tv.data.Fiche
import fr.pdfl.tv.data.Piste
import fr.pdfl.tv.data.Pistes
import fr.pdfl.tv.data.Suivant
import kotlinx.coroutines.runBlocking
import java.io.File
import javax.swing.SwingUtilities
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
    fun mpv_request_log_messages(h: Pointer, niveau: String): Int
    fun mpv_wait_event(h: Pointer, timeout: Double): Pointer
    fun mpv_terminate_destroy(h: Pointer)
}

/** Ce que l'on veut lire (ids : films ou épisodes à enchaîner ; debut en secondes, négatif = reprise −5 s). */
data class DemandeLecture(val ids: List<String>, val version: String?, val audio: Int?, val sous: Int?, val debut: Long, val numero: Long = System.nanoTime(), val directUrl: String? = null, val directTitre: String? = null, val directGroupe: String? = null)

/** État du lecteur, affiché par les commandes (écran de lecture). */
object EtatLecture {
    val titre = mutableStateOf("")
    val episode = mutableStateOf("")
    val position = mutableLongStateOf(0L)
    val duree = mutableLongStateOf(0L)
    val tampon = mutableLongStateOf(0L)      // secondes déjà chargées devant
    val pause = mutableStateOf(false)
    val attente = mutableStateOf(true)
    val volume = mutableFloatStateOf(100f)
    val muet = mutableStateOf(false)
    val pistes = mutableStateOf<List<Piste>>(emptyList())
    /** Chapitres du fichier (lus sur le serveur) : bouton « Chapitres ». */
    val chapitres = mutableStateOf<List<fr.pdfl.tv.data.Chapitre>>(emptyList())
    val audio = mutableStateOf<Int?>(null)
    val sous = mutableStateOf<Int?>(null)
    val decalage = mutableLongStateOf(0L)          // décalage des sous-titres (ms), remis à 0 à chaque film
    val suivant = mutableStateOf<String?>(null)    // « S1 É2 · Titre » si un épisode suit
}

/**
 * Lecteur PDFL pour PC : mpv intégré dans la fenêtre de l'appli (comme Plex), nos commandes par-dessus.
 * Fichier lu tel quel, HDR / Dolby Vision, pistes selon la règle de la maison, progression envoyée au serveur,
 * épisode suivant enchaîné.
 */
object Lecteur {
    private const val EV_SHUTDOWN = 1
    private const val EV_LOG = 2
    private const val EV_END_FILE = 7
    private const val EV_FILE_LOADED = 8
    private const val FIN_EOF = 0
    private const val FIN_ERREUR = 4

    @Volatile private var poignee: Pointer? = null
    @Volatile private var lib: LibMpv? = null
    @Volatile private var audiosMpv: List<Piste> = emptyList()
    @Volatile private var textesMpv: List<Piste> = emptyList()
    @Volatile private var rechargement = false

    @Volatile private var nomFichier = ""
    /** Infos techniques en direct (panneau « Infos de lecture »). */
    fun infos(): List<Pair<String, String>> {
        val l = lib ?: return emptyList(); val h = poignee ?: return emptyList()
        fun p(n: String): String? = runCatching { l.mpv_get_property_string(h, n)?.let { x -> val v = x.getString(0, "UTF-8"); l.mpv_free(x); v } }.getOrNull()?.takeIf { it.isNotEmpty() }
        fun d(n: String) = p(n)?.toDoubleOrNull()
        fun debit(n: String) = d(n)?.let { if (it >= 1e6) "%.1f Mb/s".format(it / 1e6) else "%.0f kb/s".format(it / 1e3) } ?: "—"
        val piste = EtatLecture.pistes.value
        val v = piste.firstOrNull { it.Type == "Video" }
        val sousP = piste.firstOrNull { it.Type == "Subtitle" && it.Index == EtatLecture.sous.value }
        val ecranHz = Frequence.actuelle(FenetreLecture.ecran())
        return listOf(
            "Vidéo" to listOfNotNull(p("video-codec")?.substringBefore(" ("), p("video-params/w")?.let { "${it}×${p("video-params/h")}" },
                v?.VideoRangeType, p("video-params/gamma")).joinToString(" · "),
            "Images / s (film)" to (p("container-fps")?.toDoubleOrNull()?.let { "%.3f".format(it) } ?: v?.RealFrameRate?.toString() ?: "—"),
            "Fréquence écran" to listOfNotNull(ecranHz?.let { "$it Hz" }, d("display-fps")?.let { "mpv : %.2f Hz".format(it) }).joinToString(" · "),
            "Calage écran" to Frequence.derniere.ifEmpty { "—" },
            "Décodage" to (p("hwdec-current")?.let { if (it == "no") "processeur" else "carte graphique ($it)" } ?: "—"),
            "Sortie" to listOfNotNull(p("current-vo"), p("current-gpu-context")).joinToString(" · "),
            "Images perdues" to "décodeur ${p("decoder-frame-drop-count") ?: "0"} · affichage ${p("frame-drop-count") ?: "0"} · en retard ${p("vo-delayed-frame-count") ?: "0"}",
            "Débit vidéo" to debit("video-bitrate"),
            "" to "",
            "Audio" to listOfNotNull(p("audio-codec-name"), p("audio-params/channel-count")?.let { "$it canaux" }, p("audio-params/samplerate")?.let { "$it Hz" }).joinToString(" · "),
            "Sortie audio" to listOfNotNull(p("current-ao"), p("audio-out-params/format")?.let { if (it.startsWith("spdif")) "tel quel vers l'ampli ($it)" else it }).joinToString(" · "),
            "Débit audio" to debit("audio-bitrate"),
            "Synchro A/V" to (d("avsync")?.let { "%+.0f ms".format(it * 1000) } ?: "—"),
            "" to "",
            "Sous-titres" to (sousP?.let { Pistes.nomSousTitre(it) } ?: "aucun"),
            "Décalage" to (d("sub-delay")?.let { "%+.2f s".format(it) } ?: "0 s"),
            "Mémoire tampon" to listOfNotNull(d("demuxer-cache-duration")?.let { "%.0f s d'avance".format(it) },
                d("cache-speed")?.let { "réseau %.0f Mb/s".format(it * 8 / 1e6) }).joinToString(" · "),
            "Fichier" to nomFichier.take(70),
        )
    }

    /** Un film est en cours de lecture (les bandes-annonces s'arrêtent). */
    fun occupe(): Boolean = poignee != null || App.pile.actuel is Ecran.Lecture

    private fun charger(): LibMpv {
        lib?.let { return it }
        val dll = File(App.ressources, "libmpv-2.dll")
        val nom = if (dll.exists()) dll.absolutePath else "libmpv-2"
        return Native.load(nom, LibMpv::class.java, mapOf(Library.OPTION_STRING_ENCODING to "UTF-8")).also { lib = it }
    }

    // ---------------- commandes (depuis l'écran) ----------------
    private fun cmd(vararg a: String) { val l = lib ?: return; val h = poignee ?: return; runCatching { l.mpv_command(h, StringArray(arrayOf(*a), "UTF-8")) } }
    private fun prop(n: String, v: String) { val l = lib ?: return; val h = poignee ?: return; runCatching { l.mpv_set_property_string(h, n, v) } }

    fun arreter() = cmd("quit")
    fun pauseLecture() = cmd("cycle", "pause")
    fun avancer(s: Int) = cmd("seek", s.toString(), "relative+exact")
    fun allerA(s: Double) = cmd("seek", "%.2f".format(java.util.Locale.ROOT, s), "absolute")
    fun volume(v: Float) { val x = v.coerceIn(0f, 130f); EtatLecture.volume.floatValue = x; prop("volume", x.toInt().toString()); if (x > 0) muet(false) }
    /** Sous-titres en avance / en retard sur un fichier mal calé : + = plus tard, − = plus tôt (pas de 0,25 s). */
    fun decaler(ms: Long) {
        EtatLecture.decalage.longValue = if (ms == 0L) 0L else (EtatLecture.decalage.longValue + ms).coerceIn(-60_000, 60_000)
        appliquerDecalage()
    }
    /** Décalage trouvé par le serveur pour la piste choisie (SRT mal calé) + réglage à la main. */
    fun decalageAuto(): Double = EtatLecture.sous.value?.let { i -> EtatLecture.pistes.value.firstOrNull { it.Type == "Subtitle" && it.Index == i }?.Decalage } ?: 0.0
    private fun appliquerDecalage() = prop("sub-delay", "%.3f".format(java.util.Locale.ROOT, decalageAuto() + EtatLecture.decalage.longValue / 1000.0))
    fun muet(m: Boolean) { EtatLecture.muet.value = m; prop("mute", if (m) "yes" else "no") }
    fun episodeSuivant() = cmd("seek", "100", "absolute-percent")

    /** Choix de l'audio : les sous-titres suivent (règle de la maison). */
    fun choisirAudio(index: Int) {
        val p = EtatLecture.pistes.value
        EtatLecture.audio.value = index
        EtatLecture.sous.value = Pistes.sousTitreSelon(p, p.firstOrNull { it.Type == "Audio" && it.Index == index })?.Index
        // le fichier est rouvert à la même seconde avec les nouvelles pistes (comme au lancement) : changer de piste
        // en pleine lecture laissait mpv sans son sur certains fichiers (Dolby Vision en deux pistes vidéo)
        rechargement = true
    }
    /** « Aucun » s'applique tout de suite ; une autre piste rouvre le fichier à la même seconde (sinon mpv
     *  n'affichait rien avant d'avoir relu le fichier : même souci que pour l'audio). */
    fun choisirSous(index: Int?) {
        if (index == EtatLecture.sous.value) return
        EtatLecture.sous.value = index
        if (index == null) prop("sid", "no") else rechargement = true
    }

    // pistes du serveur (numéros du fichier) → numéros de mpv (1, 2, 3… par type, dans l'ordre du fichier)
    // une fois le fichier ouvert : numéros de mpv retrouvés par le nom des pistes (voir Correspondance)
    @Volatile private var carteAudio: Map<Int, String> = emptyMap()
    @Volatile private var carteSous: Map<Int, String> = emptyMap()
    private fun aid(i: Int?) = carteAudio[i] ?: audiosMpv.indexOfFirst { it.Index == i }.let { if (it < 0) "auto" else (it + 1).toString() }
    private fun sid(i: Int?) = if (i == null) "no" else carteSous[i] ?: textesMpv.indexOfFirst { it.Index == i }.let { if (it < 0) "no" else (it + 1).toString() }

    /** Ouvre l'écran de lecture (dans la fenêtre de l'appli). */
    fun lancer(ids: List<String>, version: String? = null, audio: Int? = null, sous: Int? = null, debut: Long = 0L) {
        if (ids.isEmpty()) return
        if (poignee != null || App.pile.actuel is Ecran.Lecture) return
        App.pile.aller(Ecran.Lecture(DemandeLecture(ids, version, audio, sous, debut)))
    }

    fun lancerDirect(url: String, titre: String, groupe: String = "") {
        if (url.isBlank()) return
        if (poignee != null || App.pile.actuel is Ecran.Lecture) return
        App.pile.aller(Ecran.Lecture(DemandeLecture(emptyList(), null, null, null, 0L, directUrl = url, directTitre = titre, directGroupe = groupe)))
    }

    /** Démarre mpv dans la fenêtre native wid (appelé par l'écran de lecture). */
    fun demarrer(d: DemandeLecture, wid: Long) {
        EtatLecture.decalage.longValue = 0
        thread(name = "pdfl-lecteur", isDaemon = true) {
            runCatching { jouer(d, wid) }
                .onFailure { Journal.erreur("lecture", it); App.message.value = "Lecture impossible : ${it.message ?: it.javaClass.simpleName}" }
            poignee = null
            SwingUtilities.invokeLater {
                if (App.pile.actuel is Ecran.Lecture) App.pile.retour()
                App.retourLecture.intValue++
            }
        }
    }

    private fun jouer(d: DemandeLecture, wid: Long) {
        val l = charger()
        val h = l.mpv_create() ?: throw Exception("mpv n'a pas pu démarrer")
        poignee = h
        fun opt(n: String, v: String) = l.mpv_set_option_string(h, n, v)
        fun lire(n: String): String? = l.mpv_get_property_string(h, n)?.let { p -> val s = p.getString(0, "UTF-8"); l.mpv_free(p); s }

        opt("wid", wid.toString())
        opt("config", "no")
        opt("terminal", "no")
        opt("idle", "yes")
        opt("keep-open", "no")
        opt("osc", "no")
        opt("osd-level", "1")
        opt("input-default-bindings", "no")
        opt("input-vo-keyboard", "no")
        opt("input-cursor", "no")
        opt("cursor-autohide", "no")
        opt("background-color", "#000000")
        opt("vo", "gpu-next")
        opt("gpu-api", "d3d11")
        opt("hwdec", if (Reglages.decodageMateriel.value) "auto-copy-safe" else "no")
        opt("target-colorspace-hint", "yes")       // HDR envoyé tel quel si Windows est en HDR
        opt("cache", "yes")
        opt("demuxer-max-bytes", "1024MiB")
        opt("demuxer-max-back-bytes", "256MiB")
        opt("sub-auto", "no")
        opt("audio-file-auto", "no")
        opt("sub-font-size", "42")
        opt("stretch-image-subs-to-screen", "yes")   // sous-titres PGS en bas de l'écran (bande noire), comme Netflix
        // un peu au-dessus du bas : jamais sous la barre de lecture (mpv ne déplace un sous-titre image
        // qu'au suivant, donc pas de va-et-vient selon les commandes)
        opt("sub-pos", "92")
        opt("sub-use-margins", "yes")
        opt("sub-ass-force-margins", "yes")
        opt("user-agent", "PDFL")
        if (d.directUrl == null) opt("http-header-fields", "Authorization: Bearer ${App.serveur.jetonProfil}")
        opt("volume", EtatLecture.volume.floatValue.toInt().toString())
        if (Reglages.passthrough.value) {
            opt("audio-spdif", "ac3,eac3,dts,dts-hd,truehd")
            opt("audio-exclusive", "yes")
        }
        if (l.mpv_initialize(h) < 0) { l.mpv_terminate_destroy(h); throw Exception("mpv n'a pas pu s'initialiser") }
        l.mpv_request_log_messages(h, "warn")

        if (d.directUrl != null) {
            try {
                EtatLecture.attente.value = true
                EtatLecture.pistes.value = emptyList()
                EtatLecture.chapitres.value = emptyList()
                EtatLecture.audio.value = null
                EtatLecture.sous.value = null
                EtatLecture.titre.value = d.directTitre ?: "Direct"
                EtatLecture.episode.value = d.directGroupe ?: "EN DIRECT"
                EtatLecture.position.longValue = 0L
                EtatLecture.duree.longValue = 0L
                EtatLecture.suivant.value = null
                nomFichier = d.directTitre ?: "Direct"
                l.mpv_set_property_string(h, "force-media-title", d.directTitre ?: "Direct")
                l.mpv_command(h, StringArray(arrayOf("loadfile", d.directUrl, "replace"), "UTF-8"))
                while (true) {
                    val ev = l.mpv_wait_event(h, 0.25)
                    when (ev.getInt(0)) {
                        EV_SHUTDOWN -> return
                        EV_FILE_LOADED -> EtatLecture.attente.value = false
                        EV_END_FILE -> {
                            val raison = ev.getPointer(16)?.getInt(0) ?: -1
                            if (raison == FIN_ERREUR) {
                                App.message.value = "Flux indisponible : ${d.directTitre ?: "Direct"}"
                                return
                            }
                        }
                    }
                    EtatLecture.pause.value = lire("pause") == "yes"
                    if (lire("core-idle") == "no") EtatLecture.attente.value = false
                }
            } finally {
                l.mpv_terminate_destroy(h)
            }
        }

        var file = d.ids
        var rang = 0
        var premier = true
        try {
            boucle@ while (rang < file.size) {
                EtatLecture.attente.value = true
                val f = runBlocking { App.bib.fiche(file[rang]) }
                val v = f.versions.firstOrNull { it.id == (if (premier) d.version else null) ?: f.choix.version } ?: f.versions.firstOrNull()
                    ?: throw Exception("aucun fichier pour « ${f.titre} »")
                val pistes = v.pistes
                val memeVersion = premier && d.version != null || f.choix.version == null || f.choix.version == v.id
                val aVoulu = (if (premier) d.audio else null) ?: f.choix.audio.takeIf { memeVersion }
                val sVoulu = (if (premier) d.sous else null) ?: f.choix.sous.takeIf { memeVersion }
                val a = pistes.firstOrNull { it.Type == "Audio" && it.Index == aVoulu } ?: Pistes.audioParDefaut(pistes)
                val sous: Int? = when {
                    sVoulu == -1 -> null
                    sVoulu != null && pistes.any { it.Type == "Subtitle" && it.Index == sVoulu } -> sVoulu
                    else -> Pistes.sousTitreSelon(pistes, a)?.Index
                }
                val debut = (if (premier) d.debut else 0L).let { if (it < 0) (f.position - 5L).coerceAtLeast(0L) else it }
                premier = false

                carteAudio = emptyMap(); carteSous = emptyMap()
                audiosMpv = pistes.filter { it.Type == "Audio" && !it.IsExternal }.sortedBy { it.Index }
                textesMpv = pistes.filter { it.Type == "Subtitle" && !it.IsExternal }.sortedBy { it.Index }
                EtatLecture.pistes.value = pistes
                EtatLecture.audio.value = a?.Index
                EtatLecture.sous.value = sous
                EtatLecture.titre.value = f.titre
                EtatLecture.episode.value = f.episode ?: ""
                EtatLecture.position.longValue = debut
                EtatLecture.duree.longValue = (v.duree ?: 0).toLong()
                EtatLecture.suivant.value = null

                // écran calé sur la fréquence du film (23,976 → 23 Hz…), remis comme avant à la fin
                Frequence.adapter(pistes.firstOrNull { it.Type == "Video" }?.RealFrameRate, FenetreLecture.ecran())
                l.mpv_set_property_string(h, "start", debut.toString())
                l.mpv_set_property_string(h, "aid", aid(a?.Index))
                l.mpv_set_property_string(h, "sid", sid(sous))
                l.mpv_set_property_string(h, "force-media-title", f.titre)
                val url = App.bib.adresseFichier(v.id)
                EtatLecture.chapitres.value = emptyList()
                Thread { EtatLecture.chapitres.value = runCatching { runBlocking { App.bib.chapitres(v.id) } }.getOrDefault(emptyList()) }.start()
                l.mpv_command(h, StringArray(arrayOf("loadfile", url, "replace"), "UTF-8"))
                rechargement = false
                var enRechargement = false
                Journal.ecrire("lecture : ${f.titre} ${f.episode ?: ""} (${v.nom})")
                nomFichier = v.nom

                var dernierEnvoi = System.currentTimeMillis()
                var charge = false
                var suivantCherche = false
                var decodeurNote = false
                while (true) {
                    val ev = l.mpv_wait_event(h, 0.25)
                    when (ev.getInt(0)) {
                        EV_SHUTDOWN -> { signaler(f, v.id, false, arret = true); return }
                        EV_LOG -> runCatching {
                            val m = ev.getPointer(16)
                            Journal.ecrire("mpv [${m.getPointer(0).getString(0)}] ${m.getPointer(16).getString(0).trim()}")
                        }
                        EV_FILE_LOADED -> {
                            charge = true; enRechargement = false
                            // pistes vues par mpv → nos numéros (par le nom), puis on réapplique audio et sous-titres
                            val n = lire("track-list/count")?.toIntOrNull() ?: 0
                            val mt = (0 until n).map { i -> listOf(lire("track-list/$i/type") ?: "", lire("track-list/$i/id") ?: "", lire("track-list/$i/title") ?: "") }
                            carteAudio = fr.pdfl.tv.data.Correspondance.associer(audiosMpv, mt.filter { it[0] == "audio" }) { it[2] }.mapValues { it.value[1] }
                            carteSous = fr.pdfl.tv.data.Correspondance.associer(textesMpv, mt.filter { it[0] == "sub" }) { it[2] }.mapValues { it.value[1] }
                            l.mpv_set_property_string(h, "aid", aid(EtatLecture.audio.value))
                            l.mpv_set_property_string(h, "sid", sid(EtatLecture.sous.value))
                            appliquerDecalage()
                        }
                        EV_END_FILE -> {
                            val raison = ev.getPointer(16)?.getInt(0) ?: -1
                            if ((enRechargement || !charge) && raison != FIN_ERREUR) continue
                            when (raison) {
                                FIN_EOF -> {
                                    val r = signaler(f, v.id, true)
                                    if (rang + 1 < file.size) { rang++; continue@boucle }
                                    val s = r?.suivant
                                    if (s != null && s.id != f.id) { file = listOf(s.id); rang = 0; continue@boucle }
                                    return
                                }
                                FIN_ERREUR -> throw Exception("mpv ne peut pas lire ce fichier")
                                else -> { signaler(f, v.id, false, arret = true); return }
                            }
                        }
                    }
                    if (!charge) continue
                    if (rechargement) {
                        rechargement = false; enRechargement = true; charge = false
                        EtatLecture.attente.value = true
                        l.mpv_set_property_string(h, "start", EtatLecture.position.longValue.coerceAtLeast(0).toString())
                        l.mpv_set_property_string(h, "aid", aid(EtatLecture.audio.value))
                        l.mpv_set_property_string(h, "sid", sid(EtatLecture.sous.value))
                        l.mpv_command(h, StringArray(arrayOf("loadfile", url, "replace"), "UTF-8"))
                        Journal.ecrire("changement de pistes : audio ${EtatLecture.audio.value} (mpv ${aid(EtatLecture.audio.value)}), sous-titres ${EtatLecture.sous.value} (mpv ${sid(EtatLecture.sous.value)})")
                        continue
                    }
                    if (!decodeurNote && (lire("time-pos")?.toDoubleOrNull() ?: 0.0) > debut + 2) {
                        decodeurNote = true
                        Journal.ecrire("mpv : décodage ${lire("hwdec-current") ?: "?"}, sortie ${lire("current-vo") ?: "?"}, " +
                            "image ${lire("video-params/w")}x${lire("video-params/h")} ${lire("video-params/gamma") ?: ""}")
                        val n = lire("track-list/count")?.toIntOrNull() ?: 0
                        for (i in 0 until n) Journal.ecrire("  piste mpv ${lire("track-list/$i/type")} ${lire("track-list/$i/id")} " +
                            "${lire("track-list/$i/codec")} [${lire("track-list/$i/lang") ?: ""}] « ${lire("track-list/$i/title") ?: ""} »" +
                            (if (lire("track-list/$i/selected") == "yes") " ← choisie" else ""))
                    }
                    lire("time-pos")?.toDoubleOrNull()?.let { EtatLecture.position.longValue = it.toLong() }
                    lire("duration")?.toDoubleOrNull()?.let { EtatLecture.duree.longValue = it.toLong() }
                    lire("demuxer-cache-time")?.toDoubleOrNull()?.let { EtatLecture.tampon.longValue = it.toLong() }
                    EtatLecture.pause.value = lire("pause") == "yes"
                    EtatLecture.attente.value = lire("paused-for-cache") == "yes" || lire("seeking") == "yes"
                    // dernières minutes d'un épisode : bouton « Épisode suivant »
                    if (!suivantCherche && f.episode != null && EtatLecture.duree.longValue > 0 &&
                        EtatLecture.duree.longValue - EtatLecture.position.longValue < 180) {
                        suivantCherche = true
                        thread(isDaemon = true) { prochain(f)?.let { s -> EtatLecture.suivant.value = "S${s.saison} É${s.numero} · ${s.titre}" } }
                    }
                    if (System.currentTimeMillis() - dernierEnvoi > 10_000) {   // en pause aussi (tableau de bord)
                        dernierEnvoi = System.currentTimeMillis()
                        thread(isDaemon = true) {
                            // lecture arrêtée par un administrateur (tableau de bord) : le lecteur se ferme avec un message
                            val r = signaler(f, v.id, false)
                            if (r?.stop == true) { App.message.value = r.message ?: "Un administrateur a arrêté ta lecture."; arreter() }
                        }
                    }
                }
            }
        } finally {
            Frequence.retablir()
            poignee = null
            runCatching { l.mpv_terminate_destroy(h) }
        }
    }

    /** Épisode qui suit celui-ci (d'après le serveur, sans le marquer vu). */
    private fun prochain(f: Fiche): Suivant? {
        val id = f.serie ?: return null
        val eps = runCatching { runBlocking { App.bib.fiche(id) } }.getOrNull() ?: return null
        val saisons = eps.saisons.map { it.numero }
        val liste = runCatching { runBlocking { saisons.flatMap { n -> App.bib.episodes(id, n) } } }.getOrNull() ?: return null
        val k = liste.indexOfFirst { it.id == f.id }
        val e = liste.getOrNull(k + 1) ?: return null
        return Suivant(e.id, e.saison, e.numero, e.titre, 0)
    }

    private fun signaler(f: Fiche, version: String, fini: Boolean, arret: Boolean = false): fr.pdfl.tv.data.ReponseLecture? {
        val pos = if (fini) EtatLecture.duree.longValue else EtatLecture.position.longValue
        if (pos < 5 && !fini && !arret) return null
        return runCatching {
            runBlocking { App.bib.signaler(f.id, version, pos, EtatLecture.duree.longValue, fini, EtatLecture.audio.value, EtatLecture.sous.value, arret) }
        }.getOrNull()
    }
}
