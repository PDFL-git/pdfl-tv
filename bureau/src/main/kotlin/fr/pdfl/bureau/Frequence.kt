package fr.pdfl.bureau

import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.WString
import com.sun.jna.win32.StdCallLibrary
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Fréquence de l'écran calée sur celle du film (comme la Shield) : 23,976 i/s → 23 Hz (ou 47, 71, 119…),
 * 25 → 25 / 50 Hz, 29,97 → 29 / 59 Hz… Seulement la fréquence change (même définition), et l'écran revient
 * à son réglage d'avant à la fin de la lecture. Rien n'est changé si l'écran ne propose aucune fréquence adaptée.
 */
object Frequence {
    private interface User32 : StdCallLibrary {
        fun EnumDisplaySettingsW(device: WString?, mode: Int, devmode: Pointer): Boolean
        fun ChangeDisplaySettingsExW(device: WString?, devmode: Pointer?, hwnd: Pointer?, flags: Int, param: Pointer?): Int
        fun MonitorFromWindow(hwnd: Pointer, flags: Int): Pointer?
        fun GetMonitorInfoW(monitor: Pointer, info: Pointer): Boolean
        fun SetWindowPos(hwnd: Pointer, apres: Pointer?, x: Int, y: Int, cx: Int, cy: Int, flags: Int): Boolean
    }

    /** Nom Windows (« \\.\DISPLAY2 ») de l'écran où se trouve la fenêtre, null = écran principal. */
    fun ecranDe(fenetre: java.awt.Window?): String? {
        val u = u32 ?: return null
        return runCatching {
            val hwnd = Native.getWindowPointer(fenetre ?: return null) ?: return null
            val mon = u.MonitorFromWindow(hwnd, 2) ?: return null
            val info = Memory(104).apply { clear(); setInt(0, 104) }
            if (u.GetMonitorInfoW(mon, info)) info.getWideString(40) else null
        }.getOrNull()
    }
    /**
     * Pose la fenêtre exactement sur tout l'écran où elle se trouve, en vrais pixels (Windows) : avec la mise à l'échelle
     * de Windows (125 %, 150 %…), les coordonnées Java arrondies laissaient voir une ligne de la barre des tâches.
     */
    fun couvrirEcran(fenetre: java.awt.Window?) {
        val u = u32 ?: return
        runCatching {
            val hwnd = Native.getWindowPointer(fenetre ?: return) ?: return
            val mon = u.MonitorFromWindow(hwnd, 2) ?: return
            val info = Memory(104).apply { clear(); setInt(0, 104) }
            if (!u.GetMonitorInfoW(mon, info)) return
            val g = info.getInt(4); val h = info.getInt(8); val d = info.getInt(12); val b = info.getInt(16)
            u.SetWindowPos(hwnd, null, g, h, d - g, b - h, 0x0004 or 0x0010)      // SWP_NOZORDER | SWP_NOACTIVATE
        }
    }
    private val u32: User32? by lazy { runCatching { Native.load("user32", User32::class.java) }.getOrNull() }

    // DEVMODEW (220 octets) : décalages des champs utiles
    private const val TAILLE = 220
    private const val O_SIZE = 68
    private const val O_FIELDS = 72
    private const val O_BITS = 168
    private const val O_LARGEUR = 172
    private const val O_HAUTEUR = 176
    private const val O_FREQ = 184
    private const val DM_FREQ = 0x400000
    private const val ENUM_ACTUEL = -1
    private const val CDS_PLEIN_ECRAN = 4     // changement temporaire, oublié au redémarrage

    private data class Mode(val l: Int, val h: Int, val bits: Int, val hz: Int)

    @Volatile private var change: String? = null     // écran dont on a changé la fréquence (null = aucun)
    @Volatile private var hzAvant = 0

    private fun lire(u: User32, ecran: WString?, n: Int): Mode? {
        val m = Memory(TAILLE.toLong()).apply { clear(); setShort(O_SIZE.toLong(), TAILLE.toShort()) }
        if (!u.EnumDisplaySettingsW(ecran, n, m)) return null
        return Mode(m.getInt(O_LARGEUR.toLong()), m.getInt(O_HAUTEUR.toLong()), m.getInt(O_BITS.toLong()), m.getInt(O_FREQ.toLong()))
    }

    /** Fréquences (Hz, telles que Windows les nomme) qui conviennent à ce film, de la meilleure à la moins bonne. */
    private fun voulues(ips: Float): List<Int> = when {
        abs(ips - 23.976f) < 0.01f -> listOf(23, 47, 71, 119)
        abs(ips - 24f) < 0.01f -> listOf(24, 48, 72, 120, 144)
        abs(ips - 25f) < 0.05f -> listOf(25, 50, 100)
        abs(ips - 29.97f) < 0.02f -> listOf(29, 59, 119)
        abs(ips - 30f) < 0.02f -> listOf(30, 60, 120)
        abs(ips - 50f) < 0.05f -> listOf(50, 100)
        abs(ips - 59.94f) < 0.02f -> listOf(59, 119)
        abs(ips - 60f) < 0.02f -> listOf(60, 120)
        else -> emptyList()
    }

    /** ecran : nom Windows de l'écran (« \\.\DISPLAY1 », null = principal). */
    fun adapter(ips: Float?, ecran: String?) {
        derniere = if (!Reglages.frequence.value) "réglage coupé" else ""
        if (!Reglages.frequence.value || ips == null || ips <= 0f) return
        val u = u32 ?: return
        val nom = ecran?.let { WString(it) }
        runCatching {
            val actuel = lire(u, nom, ENUM_ACTUEL) ?: return
            val voulues = voulues(ips)
            if (voulues.isEmpty()) return
            if (actuel.hz in voulues) { derniere = "déjà à ${actuel.hz} Hz"; Journal.ecrire("fréquence : déjà ${actuel.hz} Hz pour $ips i/s"); return }
            val modes = generateSequence(0) { it + 1 }.map { lire(u, nom, it) }.takeWhile { it != null }.filterNotNull()
                .filter { it.l == actuel.l && it.h == actuel.h && it.bits == actuel.bits }.map { it.hz }.toSet()
            val hz = voulues.firstOrNull { it in modes }
            if (hz == null) { derniere = "pas de ${voulues.first()} Hz sur cet écran (${modes.sorted().joinToString(", ")} Hz)"; Journal.ecrire("fréquence : aucune fréquence adaptée à $ips i/s (écran : ${modes.sorted()})"); return }
            val m = Memory(TAILLE.toLong()).apply { clear(); setShort(O_SIZE.toLong(), TAILLE.toShort()) }
            if (!u.EnumDisplaySettingsW(nom, ENUM_ACTUEL, m)) return
            m.setInt(O_FREQ.toLong(), hz); m.setInt(O_FIELDS.toLong(), DM_FREQ)
            val r = u.ChangeDisplaySettingsExW(nom, m, null, CDS_PLEIN_ECRAN, null)
            Journal.ecrire("fréquence : ${actuel.hz} → $hz Hz pour $ips i/s (${ecran ?: "écran principal"}) : ${if (r == 0) "ok" else "refusé ($r)"}")
            derniere = if (r == 0) "passé de ${actuel.hz} à $hz Hz" else "changement refusé par Windows ($r)"
            if (r == 0) { if (change == null) hzAvant = actuel.hz; change = ecran ?: "" }
        }.onFailure { Journal.erreur("fréquence", it) }
    }

    /** Fréquence actuelle de l'écran (Hz), pour les infos de lecture. */
    fun actuelle(ecran: String?): Int? = u32?.let { u -> runCatching { lire(u, ecran?.let { WString(it) }, ENUM_ACTUEL)?.hz }.getOrNull() }
    /** Dernière décision (« 240 Hz, aucune fréquence adaptée… »), pour les infos de lecture. */
    @Volatile var derniere: String = ""

    /** Remet l'écran comme avant la lecture. */
    fun retablir() {
        val e = change ?: return
        change = null
        val u = u32 ?: return
        runCatching {
            val r = u.ChangeDisplaySettingsExW(if (e.isEmpty()) null else WString(e), null, null, 0, null)
            Journal.ecrire("fréquence : retour à $hzAvant Hz : ${if (r == 0) "ok" else "refusé ($r)"}")
        }
    }

    fun ipsArrondies(ips: Float?) = ips?.let { (it * 1000).roundToInt() / 1000f }
}
