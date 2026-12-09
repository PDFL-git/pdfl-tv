package fr.pdfl.tv.data

import androidx.compose.runtime.mutableStateOf

/**
 * Centre de notifications (TV et PC) : relu toutes les 15 s par l'appli ; [nouvelle] = texte des notifications
 * arrivées depuis la dernière lecture (bandeau), [liste] = les dernières (lues comprises) pour la cloche.
 */
object CentreNotifications {
    val liste = mutableStateOf<List<Notification>>(emptyList())
    val nouvelle = mutableStateOf("")
    private val vues = mutableSetOf<String>()
    private var profil: String? = null

    val nonLues: Int get() = liste.value.count { !it.lu }

    suspend fun relire(bib: Bibliotheque, profilActuel: String?) {
        if (profilActuel != profil) { profil = profilActuel; vues.clear(); liste.value = emptyList() }
        val l = runCatching { bib.toutesNotifications() }.getOrNull() ?: return
        liste.value = l
        val neuves = l.filter { !it.lu && it.n !in vues }
        vues += l.map { it.n }
        if (neuves.isNotEmpty()) nouvelle.value = "🔔 " + neuves.joinToString("  ·  ") { it.texte }
    }

    /** Une notification lue (clic dessus). */
    suspend fun lu(bib: Bibliotheque, n: String) {
        if (liste.value.none { it.n == n && !it.lu }) return
        liste.value = liste.value.map { if (it.n == n) it.copy(lu = true) else it }
        runCatching { bib.notificationsLues(listOf(n)) }
    }

    /** « Tout lu ». */
    suspend fun toutLu(bib: Bibliotheque) {
        val ns = liste.value.filter { !it.lu }.map { it.n }
        if (ns.isEmpty()) return
        runCatching { bib.notificationsLues(ns) }
        liste.value = liste.value.map { it.copy(lu = true) }
    }

    /** « à l'instant », « il y a 5 min », « il y a 2 h », « il y a 3 j » */
    fun quand(date: Long): String {
        val s = (System.currentTimeMillis() - date) / 1000
        return when { s < 60 -> "à l'instant"; s < 3600 -> "il y a ${s / 60} min"; s < 86400 -> "il y a ${s / 3600} h"; else -> "il y a ${s / 86400} j" }
    }
}
