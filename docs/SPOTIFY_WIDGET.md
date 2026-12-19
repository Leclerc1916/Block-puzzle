# Spotify Widget — application Android autonome

Spotify Widget est une application Android séparée de TuneShelf, avec son propre identifiant (`fr.tuneshelf.spotifywidget`), sa propre configuration, son compte Spotify et ses jetons chiffrés.

## Installation et connexion
1. Installer l'APK **Spotify Widget**.
2. Ouvrir l'application ou ajouter son widget depuis le sélecteur de widgets Android.
3. Renseigner le Client ID de l'application Spotify Developer et connecter le compte Spotify.
4. Ajouter exactement cette URI de redirection dans les réglages de l'application Spotify Developer : `spotifywidget://spotify-callback`.
5. Choisir les sections à afficher et enregistrer.

L'authentification utilise OAuth Authorization Code avec PKCE. Aucun Client Secret n'est intégré à l'APK.

## Comportement du widget
Un appui sur la surface principale du widget ouvre l'application Spotify Android (`com.spotify.music`). Si Spotify n'est pas installé, le site Spotify s'ouvre dans le navigateur. Les boutons Actualiser et Paramètres gardent leur action dédiée.

## Données affichées
Morceau en cours, artiste, pochette, progression, dernière écoute, titre et artiste les plus écoutés, playlists et nom du compte selon les données et permissions renvoyées par Spotify. Le widget n'accède pas au flux audio : il affiche uniquement des données de l'API Spotify.
