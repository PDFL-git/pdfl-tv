# Consignes pour Claude (projet PDFL TV)

- Français simple ; l'utilisateur teste sur sa Shield et fait ses retours (photos).
- Appli Kotlin + Jetpack Compose for TV + Media3 ; fabriquée uniquement par GitHub Actions (pas de SDK Android dans le bac à sable).
- Serveur : le **serveur PDFL** du dépôt privé PDFL-TOOL (dossier `serveur/`, port 8095, API `/api/...`), plus de Jellyfin.
  Le serveur calcule badges, sagas (ordre), « Ma liste », 👍/👎 (`note` -1/0/1, champ `maNote`), positions (secondes).
  L'appli garde la règle des pistes (`data/Regles.kt` : français, SRT forcé / complet si l'audio change).
- Connexion : jeton d'appareil (autorisé une fois) + jeton de profil (« Qui regarde ? »), gardés dans les préférences privées.
- Appli PC (Windows) dans `bureau/` (Compose Desktop + libmpv via JNA), code commun TV/PC dans `commun/` ; fabriquée par `.github/workflows/pc.yml`
  (installateur Inno Setup `pdfl-tv-pc-setup.exe`, étiquettes `pc-0.N`, jamais « latest » car l'appli TV se met à jour avec releases/latest).
  Pas de Windows dans le bac à sable : l'utilisateur teste et envoie captures + `%LOCALAPPDATA%\PDFL\journal-pdfl.txt`.
- **Jamais de secret** dans le dépôt (public) ni dans le chat : clé de signature dans les secrets GitHub.
- Livraison : commit + push sur `main` (message en français) ; l'APK sort dans les Releases.
- **À la fin de chaque mini-chantier** : proposer à l'utilisateur la suite (ce qu'il reste à faire et à vérifier), en quelques points.
