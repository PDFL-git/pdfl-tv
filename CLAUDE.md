# Consignes pour Claude (projet PDFL TV)

- Français simple ; l'utilisateur teste sur sa Shield et fait ses retours (photos).
- Appli Kotlin + Jetpack Compose for TV + Media3 ; fabriquée uniquement par GitHub Actions (pas de SDK Android dans le bac à sable).
- Serveur : le **serveur PDFL** du dépôt privé PDFL-TOOL (dossier `serveur/`, port 8095, API `/api/...`), plus de Jellyfin.
  Le serveur calcule badges, sagas (ordre), « Ma liste », 👍/👎 (`note` -1/0/1, champ `maNote`), positions (secondes).
  L'appli garde la règle des pistes (`data/Regles.kt` : français, SRT forcé / complet si l'audio change).
- Connexion : jeton d'appareil (autorisé une fois) + jeton de profil (« Qui regarde ? »), gardés dans les préférences privées.
- **Jamais de secret** dans le dépôt (public) ni dans le chat : clé de signature dans les secrets GitHub.
- Livraison : commit + push sur `main` (message en français) ; l'APK sort dans les Releases.
