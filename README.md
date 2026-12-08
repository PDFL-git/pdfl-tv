# PDFL TV

Appli Android TV (Shield, Google TV) pour regarder les films et séries d'un serveur **Jellyfin**,
avec une interface façon Netflix et un lecteur fait pour la télécommande.

- Lecture directe uniquement (jamais de conversion), télé calée sur la fréquence du film (24 Hz…),
  son envoyé tel quel à l'ampli (Atmos, DTS:X).
- Audio en français par défaut, sous-titres SRT français forcés ; si on passe dans une autre langue,
  sous-titres français complets.
- « Qui regarde ? », accueil avec bande-annonce, Films, Séries, Ma liste, recherche, fiches, sagas dans l'ordre de visionnage.

## Installer sur la Shield

Avec l'appli **Downloader**, ouvrir :

    https://github.com/PDFL-git/pdfl-tv/releases/latest/download/pdfl-tv.apk

puis **Installer**. Les nouvelles versions s'installent par-dessus (même adresse).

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
