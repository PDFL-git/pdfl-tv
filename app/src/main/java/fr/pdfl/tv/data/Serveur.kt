package fr.pdfl.tv.data

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import fr.pdfl.tv.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Connexion au serveur Jellyfin : adresse, appareil, jeton du profil choisi.
 * Tout est gardé dans les préférences de l'appli (jamais dans le code).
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

    val appareil: String by lazy {
        prefs.getString("appareil", null) ?: UUID.randomUUID().toString().also { prefs.edit().putString("appareil", it).apply() }
    }

    var utilisateurId: String
        get() = prefs.getString("utilisateur", "") ?: ""
        set(v) = prefs.edit().putString("utilisateur", v).apply()

    var jeton: String
        get() = if (utilisateurId.isEmpty()) "" else prefs.getString("jeton_$utilisateurId", "") ?: ""
        set(v) = prefs.edit().putString("jeton_$utilisateurId", v).apply()

    fun jetonDe(id: String) = prefs.getString("jeton_$id", "") ?: ""

    /** Profils déjà connectés sur cet appareil (id → nom), pour « Qui regarde ? » même si le compte est masqué. */
    var profilsConnus: Map<String, String>
        get() = (prefs.getString("profils", "") ?: "").split(";").mapNotNull {
            val p = it.split("|", limit = 2); if (p.size == 2 && p[0].isNotEmpty()) p[0] to p[1] else null }.toMap()
        set(v) = prefs.edit().putString("profils", v.entries.joinToString(";") { "${it.key}|${it.value.replace("|", " ").replace(";", " ")}" }).apply()
    fun oublierJeton(id: String) = prefs.edit().remove("jeton_$id").apply()

    val nomAppareil: String = (Build.MODEL ?: "Android TV").replace("\"", "")

    fun entete(avecJeton: Boolean = true): String {
        val base = "MediaBrowser Client=\"PDFL TV\", Device=\"$nomAppareil\", DeviceId=\"$appareil\", Version=\"${BuildConfig.VERSION_NAME}\""
        return if (avecJeton && jeton.isNotEmpty()) "$base, Token=\"$jeton\"" else base
    }

    fun url(chemin: String, params: Map<String, Any?> = emptyMap()): HttpUrl {
        val b = (adresse + chemin).toHttpUrl().newBuilder()
        params.forEach { (k, v) -> if (v != null) b.addQueryParameter(k, v.toString()) }
        return b.build()
    }

    /** Adresse d'une image (pas de jeton : les images de Jellyfin sont publiques). */
    fun image(id: String, type: String, tag: String? = null, largeur: Int = 780, index: Int? = null): String {
        val chemin = if (index != null) "/Items/$id/Images/$type/$index" else "/Items/$id/Images/$type"
        return url(chemin, mapOf("maxWidth" to largeur, "quality" to 90, "tag" to tag)).toString()
    }

    suspend fun texte(methode: String, chemin: String, params: Map<String, Any?> = emptyMap(), corps: String? = null, avecJeton: Boolean = true): String =
        withContext(Dispatchers.IO) {
            val b = Request.Builder().url(url(chemin, params)).header("Authorization", entete(avecJeton))
            val body = corps?.toRequestBody("application/json".toMediaType())
            when (methode) {
                "GET" -> b.get()
                "DELETE" -> if (body != null) b.delete(body) else b.delete()
                else -> b.method(methode, body ?: "".toRequestBody("application/json".toMediaType()))
            }
            http.newCall(b.build()).execute().use { r ->
                val t = r.body?.string() ?: ""
                if (!r.isSuccessful) throw ErreurServeur(r.code, t.take(200))
                t
            }
        }

    suspend inline fun <reified T> get(chemin: String, params: Map<String, Any?> = emptyMap()): T =
        JSON.decodeFromString(texte("GET", chemin, params))

    suspend fun post(chemin: String, params: Map<String, Any?> = emptyMap(), corps: JsonElement? = null): String =
        texte("POST", chemin, params, corps?.toString() ?: "")

    suspend fun delete(chemin: String, params: Map<String, Any?> = emptyMap()): String = texte("DELETE", chemin, params)
}

class ErreurServeur(val code: Int, message: String) : Exception("HTTP $code $message")
