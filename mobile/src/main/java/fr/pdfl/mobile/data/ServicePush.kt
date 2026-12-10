package fr.pdfl.mobile.data

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import fr.pdfl.tv.data.Notification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Notification envoyée par le serveur PDFL via Firebase : affichée tout de suite, même téléphone verrouillé. */
class ServicePush : FirebaseMessagingService() {
    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onMessageReceived(m: RemoteMessage) {
        val d = m.data
        val n = d["n"] ?: return
        Alertes.recue(applicationContext, Notification(n = n, texte = d["texte"] ?: "", id = d["id"], type = d["type"], cible = d["cible"],
            date = d["date"]?.toLongOrNull() ?: System.currentTimeMillis()))
    }

    /** Nouvelle adresse Firebase du téléphone : donnée au serveur. */
    override fun onNewToken(token: String) { portee.launch { Alertes.inscrire(applicationContext, token) } }
}
