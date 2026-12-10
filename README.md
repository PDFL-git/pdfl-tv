# PDFL TV

Appli Android TV (Shield, Google TV) pour regarder les films et séries du **serveur PDFL**
(notre propre serveur, sans Jellyfin ni Plex), avec une interface façon Netflix et un lecteur fait pour la télécommande.

- Lecture directe uniquement (jamais de conversion), télé calée sur la fréquence du film (24 Hz…),
  son envoyé tel quel à l'ampli (Atmos, DTS:X).
- Audio en français par défaut, sous-titres SRT français forcés ; si on passe dans une autre langue,
  sous-titres français complets.
- « Qui regarde ? », accueil avec bande-annonce, Films, Séries, Ma liste, recherche, fiches, sagas dans l'ordre de visionnage.

## Accès réservé à la famille

Le code de l'appli est public, mais il ne contient **aucun film ni aucune clé** : sans compte sur le serveur PDFL, elle ne montre rien.

1. Première ouverture : adresse du serveur (ex. `http://192.168.1.79:8095`).
2. **Autoriser cet appareil**, une seule fois, avec le nom et le mot de passe d'un profil
   (la toute première fois, l'appli fait créer le profil administrateur).
3. **Qui regarde ?** : choisir son profil (code à 4 chiffres si le profil en a un).

L'administrateur peut retirer un appareil à tout moment : il n'a alors plus accès à rien.

## Installer sur la Shield

Avec l'appli **Downloader**, ouvrir :

    https://github.com/PDFL-git/pdfl-tv/releases/latest/download/pdfl-tv.apk

puis **Installer**. Ensuite, l'appli se met à jour toute seule : au lancement, fenêtre « Nouvelle version » → **Installer**
(la première fois, autoriser PDFL à installer des applis). Les versions sont signées avec la clé PDFL (secrets du dépôt).

## Télécommande pendant la lecture

| Touche | Action |
|---|---|
| OK | pause / lecture |
| ← → | reculer / avancer de 10 s (maintenir : 30 s) |
| ↑ ↓ ou Menu | audio et sous-titres |
| Retour | quitter |

## Fabrication

Chaque envoi sur `main` fabrique l'appli (GitHub Actions) et la publie dans les *Releases*.
Clé de signature : secrets du dépôt `ANDROID_KEYSTORE_B64` et `ANDROID_KEYSTORE_PASS`
(jamais dans le code ; sans eux, clé de débogage).

## Appli PC (Windows)

Installateur : https://github.com/PDFL-git/pdfl-tv/releases (fichier `pdfl-tv-pc-setup.exe` de la dernière version « pc-0.N »).
Même style Netflix, lecteur mpv intégré (lecture directe, HDR / Dolby Vision, même règle des pistes), mises à jour depuis l'appli.
Code dans `bureau/`, partagé avec l'appli TV dans `commun/`.
