package fr.pdfl.tv.data

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * Connexion au serveur PDFL : adresse, jeton de l'appareil (autorisé une fois) et jeton du profil ouvert.
 * Tout est gardé dans les préférences privées de l'appli (jamais dans le code).
 */
class Serveur(contexte: Context) {
    private val prefs: SharedPreferences = contexte.getSharedPreferences("pdfl", Context.MODE_PRIVATE)

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    var adresse: String
        get() = prefs.getString("adresse", "") ?: ""
        set(v) = prefs.edit().putString("adresse", v.trim().trimEnd('/')).apply()

    var jetonAppareil: String
        get() = prefs.getString("appareil", "") ?: ""
        set(v) = prefs.edit().putString("appareil", v).apply()

    var jetonProfil: String
        get() = prefs.getString("profil_jeton", "") ?: ""
        set(v) = prefs.edit().putString("profil_jeton", v).apply()

    var profil: Profil? = null

    val nomAppareil: String = (Build.MODEL ?: "Android TV")

    fun url(chemin: String, params: Map<String, Any?> = emptyMap()): HttpUrl {
        val b = (adresse + chemin).toHttpUrl().newBuilder()
        params.forEach { (k, v) -> if (v != null) b.addQueryParameter(k, v.toString()) }
        return b.build()
    }

    /** En-tête d'accès : jeton du profil (ou de l'appareil pour « Qui regarde ? »). */
    fun entete(appareil: Boolean = false): String? {
        val j = if (appareil) jetonAppareil else jetonProfil
        return if (j.isEmpty()) null else "Bearer $j"
    }

    suspend fun texte(methode: String, chemin: String, params: Map<String, Any?> = emptyMap(), corps: String? = null, appareil: Boolean = false): String =
        withContext(Dispatchers.IO) {
            val b = Request.Builder().url(url(chemin, params))
            entete(appareil)?.let { b.header("Authorization", it) }
            val body = (corps ?: "").toRequestBody("application/json".toMediaType())
            when (methode) {
                "GET" -> b.get()
                "DELETE" -> b.delete()
                else -> b.method(methode, body)
            }
            http.newCall(b.build()).execute().use { r ->
                val t = r.body?.string() ?: ""
                if (!r.isSuccessful) {
                    val msg = runCatching { JSON.decodeFromString<Map<String, String>>(t)["erreur"] }.getOrNull() ?: "HTTP ${r.code}"
                    throw ErreurServeur(r.code, msg)
                }
                t
            }
        }

    suspend inline fun <reified T> get(chemin: String, params: Map<String, Any?> = emptyMap(), appareil: Boolean = false): T =
        JSON.decodeFromString(texte("GET", chemin, params, appareil = appareil))

    suspend inline fun <reified T> post(chemin: String, corps: String = "{}", appareil: Boolean = false): T =
        JSON.decodeFromString(texte("POST", chemin, corps = corps, appareil = appareil))
}

class ErreurServeur(val code: Int, message: String) : Exception(message)
