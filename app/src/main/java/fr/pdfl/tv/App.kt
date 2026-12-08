package fr.pdfl.tv

import android.content.Context
import fr.pdfl.tv.data.Bibliotheque
import fr.pdfl.tv.data.Serveur

/** Accès partagé au serveur (une seule connexion pour toute l'appli). */
object App {
    lateinit var serveur: Serveur
    lateinit var bib: Bibliotheque
    fun preparer(contexte: Context) {
        if (::serveur.isInitialized) return
        serveur = Serveur(contexte.applicationContext)
        bib = Bibliotheque(serveur)
    }
}
