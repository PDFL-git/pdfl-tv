package fr.pdfl.bureau

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import fr.pdfl.tv.data.Bibliotheque
import fr.pdfl.tv.data.Serveur
import fr.pdfl.tv.data.Stockage
import java.io.File
import java.net.InetAddress
import java.util.prefs.Preferences

/** Préférences du compte Windows (adresse du serveur, jetons, réglages). */
object Prefs : Stockage {
    private val p: Preferences = Preferences.userRoot().node("fr/pdfl/bureau")
    override fun lire(cle: String): String? = p.get(cle, null)
    override fun ecrire(cle: String, valeur: String) { p.put(cle, valeur); runCatching { p.flush() } }
    fun oui(cle: String, defaut: Boolean) = p.getBoolean(cle, defaut)
    fun ecrireOui(cle: String, v: Boolean) { p.putBoolean(cle, v); runCatching { p.flush() } }
}

/** Réglages de lecture de ce PC. */
object Reglages {
    /** Son envoyé tel quel à l'ampli (TrueHD, DTS-HD, Atmos) : seulement si le PC est branché sur un ampli. */
    val passthrough = mutableStateOf(Prefs.oui("passthrough", false))
    val pleinEcran = mutableStateOf(true)   // toujours (plus de réglage : le mieux pour tout le monde)
    /** Décodage par la carte graphique (sinon par le processeur, si l'image fait des carrés). */
    val decodageMateriel = mutableStateOf(true)   // toujours (plus de réglage : le mieux pour tout le monde)
    fun changerDecodage(v: Boolean) { decodageMateriel.value = v; Prefs.ecrireOui("decodageMateriel", v) }
    fun changerPassthrough(v: Boolean) { passthrough.value = v; Prefs.ecrireOui("passthrough", v) }
    fun changerPleinEcran(v: Boolean) { pleinEcran.value = v; Prefs.ecrireOui("pleinEcran", v) }
    /** Écran calé sur la fréquence du film (23,976 Hz…), comme la Shield. */
    val frequence = mutableStateOf(true)   // toujours (plus de réglage : le mieux pour tout le monde)
    fun changerFrequence(v: Boolean) { frequence.value = v; Prefs.ecrireOui("frequence", v) }
    /** Infos techniques en direct pendant la lecture (touche I). */
    val infos = mutableStateOf(Prefs.oui("infos", false))
    fun changerInfos(v: Boolean) { infos.value = v; Prefs.ecrireOui("infos", v) }
    /** Bandes-annonces en fond (accueil, fiches). */
    val bandesAnnonces = mutableStateOf(true)   // toujours (plus de réglage : le mieux pour tout le monde)
    fun changerBandesAnnonces(v: Boolean) { bandesAnnonces.value = v; Prefs.ecrireOui("bandesAnnonces", v); if (!v) BandeAnnonce.arreter() }
}

object App {
    val serveur = Serveur(Prefs, "PC " + runCatching { InetAddress.getLocalHost().hostName }.getOrDefault("Windows"))
    val bib = Bibliotheque(serveur)
    /** Augmente à chaque fin de lecture : les écrans se rechargent (progression, vu). */
    val retourLecture = mutableIntStateOf(0)
    /** Message d'erreur à afficher en bas de l'écran. */
    val message = mutableStateOf("")
    lateinit var pile: Pile
    var fenetre: androidx.compose.ui.awt.ComposeWindow? = null
    var etatFenetre: androidx.compose.ui.window.WindowState? = null

    /** Dossier des ressources installées avec l'appli (libmpv-2.dll, icône). */
    val ressources: File by lazy {
        System.getProperty("compose.application.resources.dir")?.let { File(it) } ?: File("ressources/common")
    }
    /** Numéro de version (1.0.N → N) ; 0 hors installation. */
    /** Numéro de version : d'abord version.ini (écrit par l'installateur), sinon la ligne de commande du raccourci. */
    val versionTexte: String? by lazy {
        val ini = runCatching {
            val res = System.getProperty("compose.application.resources.dir") ?: return@runCatching null
            java.io.File(res).absoluteFile.parentFile?.parentFile?.resolve("version.ini")?.takeIf { it.exists() }?.readLines()
                ?.firstNotNullOfOrNull { Regex("""^\s*version\s*=\s*(\S+)""").find(it)?.groupValues?.get(1) }
        }.getOrNull()
        ini ?: System.getProperty("jpackage.app-version")
    }
    val version: Int by lazy { versionTexte?.substringAfterLast('.')?.toIntOrNull() ?: 0 }
}

/** Journal de l'appli : %LOCALAPPDATA%\PDFL\journal-pdfl.txt (pour comprendre un plantage). */
object Journal {
    private val fichier: File? = runCatching {
        File(System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home"), "PDFL").apply { mkdirs() }.resolve("journal-pdfl.txt")
    }.getOrNull()
    fun ecrire(t: String) {
        runCatching { fichier?.appendText("${java.time.LocalDateTime.now().withNano(0)}  $t\n") }
    }
    fun erreur(t: String, e: Throwable) = ecrire(t + " : " + e.stackTraceToString())
}

fun main() {
    System.setProperty("jna.encoding", "UTF-8")
    Journal.ecrire("démarrage PDFL ${App.versionTexte ?: "dev"}, Java ${System.getProperty("java.version")}, ${System.getProperty("os.name")}, lancé par ${ProcessHandle.current().info().command().map { java.io.File(it).name }.orElse("?")}")
    Thread.setDefaultUncaughtExceptionHandler { t, e -> Journal.erreur("plantage (${t.name})", e) }
    try { lancerFenetre() } catch (e: Throwable) {
        Journal.erreur("plantage au démarrage", e)
        runCatching { javax.swing.JOptionPane.showMessageDialog(null, "PDFL TV n'a pas pu démarrer :\n${e.message}\n\nDétails dans %LOCALAPPDATA%\\PDFL\\journal-pdfl.txt", "PDFL TV", javax.swing.JOptionPane.ERROR_MESSAGE) }
    }
}

private fun lancerFenetre() {
    application {
        val etat = rememberWindowState(placement = WindowPlacement.Maximized, size = DpSize(1600.dp, 900.dp))
        val icone = androidx.compose.runtime.remember { runCatching { BitmapPainter(org.jetbrains.skia.Image.makeFromEncoded(File(App.ressources, "icone.png").readBytes()).toComposeImageBitmap()) }.getOrNull() }
        val pile = androidx.compose.runtime.remember { Pile.depart().also { App.pile = it } }
        App.etatFenetre = etat
        Window(
            onCloseRequest = { Lecteur.arreter(); exitApplication() },
            title = "PDFL TV",
            state = etat,
            icon = icone,
            onPreviewKeyEvent = { e ->
                if (e.type == KeyEventType.KeyDown && (e.key == Key.Escape || e.key == Key.Backspace && !Saisie.active)) pile.retour() else false
            },
        ) {
            window.minimumSize = java.awt.Dimension(1100, 650)
            App.fenetre = window
            androidx.compose.runtime.LaunchedEffect(Unit) { barreTitreSombre(window) }
            ThemePdfl { AppPdfl(pile) }
        }
    }
}

/** Barre de titre de Windows en noir (mode sombre de la fenêtre, Windows 10 20H1 et plus). */
@Suppress("FunctionName")
private interface Dwm : com.sun.jna.Library {
    fun DwmSetWindowAttribute(hwnd: com.sun.jna.Pointer, attribut: Int, valeur: com.sun.jna.ptr.IntByReference, taille: Int): Int
}

fun barreTitreSombre(w: java.awt.Window) {
    runCatching {
        val dwm = com.sun.jna.Native.load("dwmapi", Dwm::class.java)
        val hwnd = com.sun.jna.Native.getWindowPointer(w)
        dwm.DwmSetWindowAttribute(hwnd, 20, com.sun.jna.ptr.IntByReference(1), 4)
        dwm.DwmSetWindowAttribute(hwnd, 35, com.sun.jna.ptr.IntByReference(0x00141414), 4)   // couleur de la barre (Windows 11)
    }
}

/** Vrai quand un champ de texte a le focus (Retour arrière ne doit pas quitter la page). */
object Saisie { @Volatile var active = false }
