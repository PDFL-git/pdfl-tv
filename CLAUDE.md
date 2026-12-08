# Consignes pour Claude (projet PDFL TV)

- Français simple ; l'utilisateur teste sur sa Shield et fait ses retours (photos).
- Appli Kotlin + Jetpack Compose for TV + Media3 ; fabriquée uniquement par GitHub Actions (pas de SDK Android dans le bac à sable).
- Même serveur et mêmes règles que le dépôt privé PDFL-TOOL (dossier `jellyfin/`) : badges, ordre des sagas (DisplayPreferences `pdfl-sagas`),
  « Ma liste » = Likes, 👍/👎 = UserData Rating 10/1, règle des pistes (français, SRT forcé / complet).
- **Jamais de secret** dans le dépôt (public) ni dans le chat : clé de signature dans les secrets GitHub.
- Livraison : commit + push sur `main` (message en français) ; l'APK sort dans les Releases.
