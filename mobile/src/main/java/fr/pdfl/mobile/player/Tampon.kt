package fr.pdfl.mobile.player

import androidx.media3.exoplayer.DefaultLoadControl

/**
 * Mémoire tampon du lecteur, grande pour les gros fichiers lus de l'extérieur (REMUX 4K ≈ 70 Mb/s) :
 * par défaut ExoPlayer s'arrête à ~130 Mo, soit ~15 s d'un REMUX 4K, et le moindre creux du réseau coupe l'image.
 * Ici : jusqu'à la moitié de la mémoire de l'appli (largeHeap), entre 128 Mo et 768 Mo (~1 min 30 d'un REMUX 4K),
 * remplie dès que le réseau le permet ; après une coupure, on attend 10 s d'avance avant de repartir
 * (moins d'arrêts / reprises à répétition).
 */
object Tampon {
    val octets: Int by lazy {
        val max = Runtime.getRuntime().maxMemory()
        (max / 2).coerceIn(128L shl 20, 768L shl 20).toInt()
    }

    fun controle(): DefaultLoadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            /* minBufferMs */ 10 * 60_000,
            /* maxBufferMs */ 10 * 60_000,
            /* bufferForPlaybackMs */ 2_500,
            /* bufferForPlaybackAfterRebufferMs */ 10_000)
        .setTargetBufferBytes(octets)
        .setPrioritizeTimeOverSizeThresholds(false)
        .build()
}
