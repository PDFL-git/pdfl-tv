package fr.pdfl.tv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/** Où l'appli garde l'adresse et les jetons (préférences privées d'Android, ou du compte Windows). */
interface Stockage {
    fun lire(cle: String): String?
    fun ecrire(cle: String, valeur: String)
}

/**
 * Connexion au serveur PDFL : adresse, jeton de l'appareil (autorisé une fois) et jeton du profil ouvert.
 * Code commun à l'appli TV (Android) et à l'appli PC (Windows).
 */
class Serveur(private val prefs: Stockage, val nomAppareil: String) {

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    /** Adresse du serveur à la maison (celle tapée à l'installation). */
    var adresse: String
        get() = prefs.lire("adresse") ?: ""
        set(v) { prefs.ecrire("adresse", v.trim().trimEnd('/')); active = null }

    /** Adresse depuis l'extérieur (donnée par le serveur, ex. https://pdfl-tv.duckdns.org). */
    var exterieur: String
        get() = prefs.lire("exterieur") ?: ""
        set(v) = prefs.ecrire("exterieur", v.trim().trimEnd('/'))

    /** Adresse utilisée en ce moment (maison si elle répond, sinon extérieur). */
    @Volatile private var active: String? = null
    val adresseActive: String get() = active ?: adresse
    val dehors: Boolean get() = active != null && active != adresse

    private val rapide: OkHttpClient by lazy { http.newBuilder().connectTimeout(2, TimeUnit.SECONDS).readTimeout(3, TimeUnit.SECONDS).build() }

    private fun etatDe(base: String): EtatServeur? = runCatching {
        rapide.newCall(Request.Builder().url("$base/api/etat").build()).execute().use { r ->
            if (r.isSuccessful) JSON.decodeFromString<EtatServeur>(r.body?.string() ?: "") else null
        }
    }.getOrNull()

    /**
     * Choisit l'adresse : celle de la maison si le serveur y répond (on retient alors son adresse extérieure),
     * sinon l'adresse extérieure. À appeler au lancement (écran « Qui regarde ? »).
     */
    suspend fun choisirAdresse() = withContext(Dispatchers.IO) {
        val maison = adresse
        val e = etatDe(maison)
        if (e != null) { active = maison; logo = e.logo; e.exterieur?.takeIf { it.startsWith("http") }?.let { if (it.trimEnd('/') != maison) exterieur = it }; return@withContext }
        val ext = exterieur
        val ee = if (ext.isNotEmpty() && ext != maison) etatDe(ext) else null
        active = if (ee != null) ext else maison
        if (ee != null) logo = ee.logo
    }

    /** Version du logo de l'appli (retenue au lancement), null s'il n'y en a pas. */
    var logo: String?
        get() = prefs.lire("logo")?.ifEmpty { null }
        set(v) = prefs.ecrire("logo", v ?: "")
    /** Relit la version du logo sur le serveur (au démarrage de l'écran principal). */
    suspend fun rafraichirLogo(): String? = withContext(Dispatchers.IO) { etatDe(adresseActive)?.let { logo = it.logo }; logo }
    /** Adresse du logo de l'appli (anti-cache par sa version). */
    fun urlLogo(): String? = logo?.let { url("/api/logo", mapOf("v" to it)).toString() }

    var jetonAppareil: String
        get() = prefs.lire("appareil") ?: ""
        set(v) = prefs.ecrire("appareil", v)

    var jetonProfil: String
        get() = prefs.lire("profil_jeton") ?: ""
        set(v) = prefs.ecrire("profil_jeton", v)

    var profil: Profil? = null

    /** Écrans à retrouver après un film (appli TV recréée par Android pendant la lecture). */
    fun lireRetour(): String = prefs.lire("retour") ?: ""
    fun ecrireRetour(v: String) = prefs.ecrire("retour", v)

    fun url(chemin: String, params: Map<String, Any?> = emptyMap()): HttpUrl {
        val b = (adresseActive + chemin).toHttpUrl().newBuilder()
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
