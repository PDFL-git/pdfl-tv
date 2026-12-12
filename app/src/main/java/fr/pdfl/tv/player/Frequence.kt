package fr.pdfl.tv.player

import android.app.Activity
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import kotlin.math.abs

/**
 * Fréquence de la télé calée sur celle du film (23,976 → 23,976 Hz / 24 Hz, 25 → 50 Hz…), comme Kodi ou Plex.
 * La Shield change de mode d'affichage ; on attend qu'elle ait fini avant de lancer la vidéo.
 */
object Frequence {
    private fun ecran(a: Activity): Display? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) a.display else @Suppress("DEPRECATION") a.windowManager.defaultDisplay

    /** Mode d'affichage adapté au film, ou null si l'écran est déjà bon / rien ne convient. */
    fun modePour(a: Activity, fps: Float): Display.Mode? {
        if (fps < 10f) return null
        val d = ecran(a) ?: return null
        val actuel = d.mode
        val memeTaille = d.supportedModes.filter { it.physicalWidth == actuel.physicalWidth && it.physicalHeight == actuel.physicalHeight }
        // le mode le plus PROCHE (avant : le premier « à 2 % près », donc souvent 24 Hz pour un film en 23,976 i/s :
        // une image répétée toutes les ~40 s, saccade visible) ; à égalité, la fréquence simple avant le double
        val choix = memeTaille.flatMap { m -> listOf(1, 2).map { k -> Triple(m, k, abs(m.refreshRate - fps * k) / k) } }
            .filter { it.third < 0.02f * fps }
            .minWithOrNull(compareBy<Triple<Display.Mode, Int, Float>>({ Math.round(it.third * 1000) }, { it.second }))?.first ?: return null
        return if (choix.modeId == actuel.modeId) null else choix
    }

    /** Change de mode puis appelle [ensuite] (au plus tard après 4 s). */
    fun appliquer(a: Activity, mode: Display.Mode?, ensuite: () -> Unit) {
        if (mode == null) { ensuite(); return }
        val dm = a.getSystemService(DisplayManager::class.java)
        val h = Handler(Looper.getMainLooper())
        var fait = false
        val fin = { if (!fait) { fait = true; ensuite() } }
        val ecoute = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(id: Int) {}
            override fun onDisplayRemoved(id: Int) {}
            override fun onDisplayChanged(id: Int) {
                if (ecran(a)?.mode?.modeId == mode.modeId) { dm.unregisterDisplayListener(this); h.postDelayed({ fin() }, 600) }
            }
        }
        dm.registerDisplayListener(ecoute, h)
        a.window.attributes = a.window.attributes.apply { preferredDisplayModeId = mode.modeId }
        h.postDelayed({ dm.unregisterDisplayListener(ecoute); fin() }, 4000)
    }

    fun remettre(a: Activity) {
        a.window.attributes = a.window.attributes.apply { preferredDisplayModeId = 0 }
    }
}
