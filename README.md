# TuneShelf

TuneShelf est une application Android personnelle qui organise des liens YouTube Music dans des playlists locales.

## Fonctionnalités
- Recherche d'un titre ou d'un artiste en ouvrant YouTube Music.
- Création et suppression de playlists locales.
- Ajout de liens YouTube Music copiés ou partagés depuis l'application officielle.
- Ouverture d'un morceau enregistré dans YouTube Music.
- Bibliothèque conservée sur le téléphone.

## Limites
TuneShelf n'extrait pas les flux audio, ne télécharge pas les morceaux et ne supprime pas les publicités. La lecture et les téléchargements hors connexion restent gérés par YouTube Music et ses conditions officielles.

## APK
Le workflow GitHub Actions **Build Android APK** compile automatiquement l'application à chaque push sur `main` et peut aussi être lancé manuellement. L'APK debug est publié comme artefact `tuneshelf-debug-apk`.
