package fr.pdfl.mobile.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import fr.pdfl.mobile.App
import fr.pdfl.mobile.MainActivity
import fr.pdfl.mobile.R
import fr.pdfl.tv.data.Notification
import java.util.concurrent.TimeUnit

/**
 * Notifications Android (dans la barre du téléphone) pour les notifications du serveur PDFL :
 * demandes à valider (administrateur), demande acceptée / refusée, film téléchargé…
 * Pas de service de « push » : le téléphone demande au serveur toutes les 15 min (minimum d'Android),
 * et toutes les 15 s tant que l'appli est ouverte ou en arrière-plan récent.
 * Elles concernent le dernier profil ouvert sur ce téléphone.
 */
object Alertes {
    private const val CANAL = "pdfl"
    private const val TRAVAIL = "pdfl-notifications"

    /** Vérification en arrière-plan toutes les 15 min (avec réseau), même appli fermée. */
    fun programmer(ctx: Context) {
        val t = PeriodicWorkRequestBuilder<Verification>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(TRAVAIL, ExistingPeriodicWorkPolicy.KEEP, t)
    }

    private fun canal(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val m = ctx.getSystemService(NotificationManager::class.java)
            if (m.getNotificationChannel(CANAL) == null)
                m.createNotificationChannel(NotificationChannel(CANAL, "PDFL TV", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Demandes, téléchargements, films disponibles"
                })
        }
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("pdfl", Context.MODE_PRIVATE)

    /** Demande au serveur les notifications du profil et affiche celles que ce téléphone n'a pas encore montrées. */
    suspend fun verifier(ctx: Context) {
        App.preparer(ctx)
        val s = App.serveur
        if (s.adresse.isEmpty() || s.jetonProfil.isEmpty()) return
        if (s.adresseActive == s.adresse) runCatching { s.choisirAdresse() }      // maison ou extérieur
        val l = runCatching { App.bib.toutesNotifications() }.getOrNull() ?: return
        afficher(ctx, l)
    }

    /** Affiche les notifications non lues jamais montrées sur ce téléphone. */
    fun afficher(ctx: Context, l: List<Notification>) {
        val p = prefs(ctx)
        val premiere = !p.contains("notifs_vues")
        val vues = (p.getString("notifs_vues", "") ?: "").split(",").filter { it.isNotEmpty() }.toMutableList()
        val neuves = l.filter { !it.lu && it.n !in vues }
            // tout premier passage : seulement celles de la dernière heure (pas tout l'historique d'un coup)
            .filter { !premiere || System.currentTimeMillis() - it.date < 3600_000 }
        vues.addAll(0, l.map { it.n }.filter { it !in vues })
        p.edit().putString("notifs_vues", vues.take(300).joinToString(",")).apply()
        if (neuves.isEmpty()) return
        neuves.take(8).forEach { montrer(ctx, it) }
    }

    /** Une notification arrivée par Firebase (instantanée) : affichée, et retenue pour ne pas la remontrer. */
    fun recue(ctx: Context, x: Notification) {
        val p = prefs(ctx)
        val vues = (p.getString("notifs_vues", "") ?: "").split(",").filter { it.isNotEmpty() }
        if (x.n in vues) return
        p.edit().putString("notifs_vues", (listOf(x.n) + vues).take(300).joinToString(",")).apply()
        montrer(ctx, x)
    }

    private fun montrer(ctx: Context, x: Notification) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        canal(ctx)
        val ouvrir = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("notif_n", x.n); putExtra("notif_id", x.id); putExtra("notif_cible", x.cible ?: if (x.type == "demande") "telechargements" else "fiche")
        }
        val pi = PendingIntent.getActivity(ctx, x.n.hashCode(), ouvrir, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, CANAL)
            .setSmallIcon(R.drawable.notif)
            .setColor(0xFFFF1493.toInt())
            .setContentTitle(if (x.type == "demande") "Demande de film" else "PDFL TV")
            .setContentText(x.texte)
            .setStyle(NotificationCompat.BigTextStyle().bigText(x.texte))
            .setWhen(if (x.date > 0) x.date else System.currentTimeMillis()).setShowWhen(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(x.n.hashCode(), n) }
    }

    // ---------- Firebase (notifications instantanées, si l'appli a été fabriquée avec la config Firebase) ----------
    private fun firebasePret(ctx: Context): Boolean = runCatching { com.google.firebase.FirebaseApp.getApps(ctx).isNotEmpty() || com.google.firebase.FirebaseApp.initializeApp(ctx) != null }.getOrDefault(false)

    private suspend fun jetonFirebase(ctx: Context): String? {
        if (!firebasePret(ctx)) return null
        return kotlinx.coroutines.suspendCancellableCoroutine { k ->
            runCatching {
                com.google.firebase.messaging.FirebaseMessaging.getInstance().token
                    .addOnCompleteListener { t -> if (k.isActive) k.resumeWith(kotlin.Result.success(if (t.isSuccessful) t.result else null)) }
            }.onFailure { if (k.isActive) k.resumeWith(kotlin.Result.success(null)) }
        }
    }

    /** Le téléphone donne au serveur son adresse Firebase pour le profil ouvert (à chaque ouverture d'un profil). */
    suspend fun inscrire(ctx: Context, jeton: String? = null) {
        App.preparer(ctx)
        if (App.serveur.jetonProfil.isEmpty()) return
        val j = jeton ?: jetonFirebase(ctx) ?: return
        runCatching { App.serveur.texte("POST", "/api/push", corps = kotlinx.serialization.json.buildJsonObject { put("jeton", kotlinx.serialization.json.JsonPrimitive(j)) }.toString()) }
    }

    /** « Changer de profil » : plus de notifications pour l'ancien profil sur ce téléphone. */
    suspend fun desinscrire(ctx: Context) {
        val j = jetonFirebase(ctx) ?: return
        runCatching { App.serveur.texte("DELETE", "/api/push", corps = kotlinx.serialization.json.buildJsonObject { put("jeton", kotlinx.serialization.json.JsonPrimitive(j)) }.toString()) }
    }

    class Verification(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
        override suspend fun doWork(): Result { runCatching { verifier(applicationContext) }; return Result.success() }
    }
}
