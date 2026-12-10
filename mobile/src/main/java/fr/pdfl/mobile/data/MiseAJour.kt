package fr.pdfl.mobile.data

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import fr.pdfl.mobile.BuildConfig
import fr.pdfl.tv.data.JSON
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

@Serializable
data class FichierGithub(val name: String = "", val browser_download_url: String = "", val size: Long = 0)

@Serializable
data class VersionGithub(val tag_name: String = "", val name: String = "", val body: String = "", val assets: List<FichierGithub> = emptyList())

/** Nouvelle version disponible : numéro, adresse de l'APK, taille, notes. */
data class Nouveaute(val numero: Int, val url: String, val taille: Long, val notes: String)

/**
 * Mise à jour de l'appli du téléphone depuis les Releases GitHub (étiquettes « mob-0.N », jamais « latest » :
 * « latest » est l'APK de la TV). L'appli s'installe par-dessus elle-même (même clé de signature).
 */
object MiseAJour {
    private const val LISTE = "https://api.github.com/repos/PDFL-git/pdfl-tv/releases?per_page=100"
    private val http = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()

    val versionActuelle: Int get() = BuildConfig.VERSION_CODE

    suspend fun verifier(): Nouveaute? = withContext(Dispatchers.IO) {
        runCatching {
            // GitHub ne range pas les versions dans un ordre fiable (TV, PC et téléphone mélangés) : on lit tout (3 pages de 100)
            val l = (1..3).flatMap { page ->
                val req = Request.Builder().url("$LISTE&page=$page").header("Accept", "application/vnd.github+json").header("User-Agent", "pdfl-mobile").build()
                http.newCall(req).execute().use { r -> if (!r.isSuccessful) emptyList() else JSON.decodeFromString<List<VersionGithub>>(r.body?.string() ?: "[]") }
            }
            run {
                val v = l.filter { it.tag_name.startsWith("mob-") }.maxByOrNull { Regex("(\\d+)$").find(it.tag_name)?.groupValues?.get(1)?.toIntOrNull() ?: 0 } ?: return@run null
                val n = Regex("(\\d+)$").find(v.tag_name)?.groupValues?.get(1)?.toIntOrNull() ?: return@run null
                val apk = v.assets.firstOrNull { it.name.endsWith(".apk") } ?: return@run null
                if (n > versionActuelle) Nouveaute(n, apk.browser_download_url, apk.size, v.body.lines().firstOrNull() ?: "") else null
            }
        }.getOrNull()
    }

    /** Autorisation « installer des applis inconnues » pour PDFL (une seule fois). */
    fun peutInstaller(ctx: Context): Boolean = ctx.packageManager.canRequestPackageInstalls()

    fun demanderAutorisation(ctx: Context) {
        runCatching {
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure {
            ctx.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    /** Télécharge l'APK dans une session d'installation puis demande la confirmation d'Android. */
    suspend fun installer(ctx: Context, n: Nouveaute, progression: (Float) -> Unit) = withContext(Dispatchers.IO) {
        val pi = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setInstallLocation(android.content.pm.PackageInfo.INSTALL_LOCATION_AUTO)
            setAppPackageName(ctx.packageName)
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = pi.createSession(params)
        pi.openSession(id).use { session ->
            http.newCall(Request.Builder().url(n.url).header("User-Agent", "pdfl-mobile").build()).execute().use { r ->
                if (!r.isSuccessful) throw Exception("téléchargement impossible (HTTP ${r.code})")
                val corps = r.body ?: throw Exception("téléchargement vide")
                val total = corps.contentLength().takeIf { it > 0 } ?: n.taille
                session.openWrite("pdfl-mobile.apk", 0, total.takeIf { it > 0 } ?: -1).use { sortie ->
                    corps.byteStream().use { entree ->
                        val tampon = ByteArray(256 * 1024)
                        var lu = 0L
                        while (true) {
                            val k = entree.read(tampon); if (k < 0) break
                            sortie.write(tampon, 0, k); lu += k
                            if (total > 0) progression((lu.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                    session.fsync(sortie)
                }
            }
            val intent = Intent(ctx, RecepteurMiseAJour::class.java)
            val drapeaux = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            session.commit(PendingIntent.getBroadcast(ctx, id, intent, drapeaux).intentSender)
        }
    }
}

/** Réponse d'Android à l'installation : demande de confirmation, ou erreur à afficher. */
class RecepteurMiseAJour : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (val statut = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirmer = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                else intent.getParcelableExtra(Intent.EXTRA_INTENT)
                confirmer?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let { ctx.startActivity(it) }
            }
            PackageInstaller.STATUS_SUCCESS -> {}
            PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                Toast.makeText(ctx, "Mise à jour refusée : cette version n'a pas la même signature. Désinstalle PDFL puis réinstalle-le une dernière fois.", Toast.LENGTH_LONG).show()
            else -> if (statut != PackageInstaller.STATUS_FAILURE_ABORTED)
                Toast.makeText(ctx, "Mise à jour impossible : " + (intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "erreur $statut"), Toast.LENGTH_LONG).show()
        }
    }
}
