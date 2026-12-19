# Widget Spotify de TuneShelf

Le widget Android est un App Widget natif indépendant de l'écran WebView Spotify.

## Données affichables

- Morceau en cours, artiste, pochette et progression de lecture.
- Dernière écoute.
- Meilleur morceau et meilleur artiste sur la période moyenne proposée par Spotify (environ six mois).
- Nombre de playlists et nom d'une playlist.
- Nom du compte Spotify.

Les sections et l'accent de couleur se règlent depuis le bouton Paramètres du widget. Le widget peut être redimensionné depuis l'écran d'accueil Android. La mise à jour automatique Android est configurée toutes les 30 minutes ; le bouton d'actualisation force une synchronisation immédiate.

## Première connexion

1. Créer une application dans le Spotify Developer Dashboard, si le compte est éligible au programme Personal.
2. Dans les réglages de l'application Spotify, ajouter exactement cette Redirect URI : tuneshelf://spotify-callback.
3. Sur le widget, ouvrir Paramètres, puis Connecter / gérer mon compte Spotify.
4. Coller le Client ID (pas le Client Secret), puis choisir Se connecter à Spotify.
5. Accepter les autorisations demandées dans la page Spotify.

L'authentification utilise Authorization Code avec PKCE. Aucun Client Secret n'est intégré à l'APK. Les jetons d'accès et de renouvellement sont chiffrés avec Android Keystore.

## Autorisations demandées

- user-read-currently-playing
- user-read-recently-played
- user-top-read
- playlist-read-private
- user-read-private

## Limites

Les données disponibles dépendent des autorisations, des endpoints proposés à l'application par Spotify et des éventuelles limites du mode Personal. Spotify ne fournit pas, avec ces appels, un total exact de minutes écoutées ou des statistiques de type Spotify Wrapped. Le widget affiche des métadonnées et ne lit ni ne télécharge aucun fichier audio.

Le programme Spotify Personal est destiné aux projets individuels non commerciaux. Les conditions de développement et les quotas d'utilisateurs autorisés sont fixés par Spotify et peuvent évoluer.
