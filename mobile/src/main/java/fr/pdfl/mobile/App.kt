package fr.pdfl.mobile

import android.content.Context
import android.os.Build
import fr.pdfl.tv.data.Bibliotheque
import fr.pdfl.tv.data.Serveur
import fr.pdfl.tv.data.Stockage

/** Accès partagé au serveur PDFL (une seule connexion pour toute l'appli). */
object App {
    lateinit var serveur: Serveur
    lateinit var bib: Bibliotheque
    fun preparer(contexte: Context) {
        if (::serveur.isInitialized) return
        val prefs = contexte.applicationContext.getSharedPreferences("pdfl", Context.MODE_PRIVATE)
        val stockage = object : Stockage {
            override fun lire(cle: String): String? = prefs.getString(cle, null)
            override fun ecrire(cle: String, valeur: String) { prefs.edit().putString(cle, valeur).apply() }
        }
        serveur = Serveur(stockage, (Build.MANUFACTURER?.replaceFirstChar { it.uppercase() }?.let { "$it " } ?: "") + (Build.MODEL ?: "Téléphone"))
        bib = Bibliotheque(serveur)
        // images GIF animées (logo de l'appli, photos de profil)
        coil.Coil.setImageLoader(coil.ImageLoader.Builder(contexte.applicationContext).components {
            if (Build.VERSION.SDK_INT >= 28) add(coil.decode.ImageDecoderDecoder.Factory()) else add(coil.decode.GifDecoder.Factory())
        }.crossfade(true).build())
    }
}
