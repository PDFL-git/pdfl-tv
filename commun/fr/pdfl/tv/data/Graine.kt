package fr.pdfl.tv.data

/**
 * Graine du mélange de l'accueil (rangées de genres, « Au hasard pour toi », grande image) : tirée au lancement de l'appli,
 * envoyée au serveur → les mêmes films tant que l'appli reste ouverte. « Rafraîchir » en tire une nouvelle.
 */
object Graine {
    var valeur: Int = kotlin.random.Random.nextInt(1, Int.MAX_VALUE)
        private set
    /** change à chaque « Rafraîchir » : l'accueil est recréé et relu */
    val tour = androidx.compose.runtime.mutableIntStateOf(0)
    fun nouvelle() { valeur = kotlin.random.Random.nextInt(1, Int.MAX_VALUE); tour.intValue++ }
}
