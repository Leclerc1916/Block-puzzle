# TuneShelf

TuneShelf est une application Android dédiée à Spotify.

## Fonctionnalités
- Ouverture de Spotify dans un lecteur GeckoView intégré.
- Connexion au compte Spotify depuis le site officiel.
- Navigation limitée aux domaines nécessaires à Spotify.
- Commandes multimédias Android et notification de lecture lorsque Spotify les expose.
- Protection anti-pistage renforcée de GeckoView.

## Widget Android Spotify

Le widget d'écran d'accueil est un lecteur translucide inspiré du lecteur de l'écran verrouillé iPhone. Il est pensé pour un format large 4 × 3, redimensionnable. Son carrousel de cartes se parcourt par balayage vertical (StackView Android) : lecture en cours, top titres, top artistes, écoutes récentes et playlists. La barre inférieure conserve la progression et les boutons précédent, lecture/pause et suivant.

### Configuration Spotify

1. Crée une application dans le [Spotify Developer Dashboard](https://developer.spotify.com/dashboard).
2. Ajoute exactement l'URI de redirection `tuneshelf://spotify-callback`.
3. Copie son Client ID dans les paramètres du widget, puis lance la connexion Spotify.
4. Ajoute le widget TuneShelf depuis le sélecteur de widgets Android. Le bouton d'actualisation permet de forcer une synchronisation ; Android gère aussi l'actualisation périodique demandée à 30 minutes.

**Conditions Spotify :** le mode Personal/Development de Spotify exige un compte Premium pour le développeur et est limité à cinq utilisateurs. Les commandes de lecture à distance exigent également Premium pour le compte Spotify contrôlé. Le widget n'extrait et ne diffuse aucun flux audio.

## Protection et limites
La protection anti-pistage de GeckoView s'appuie sur les listes de protection de Firefox. Elle peut limiter certains traqueurs et contenus tiers connus, mais ne constitue pas un bloqueur Brave complet. Elle ne bloque pas les publicités audio diffusées par Spotify et ne contourne pas les restrictions de lecture de Spotify.

La disponibilité du lecteur web, de la lecture en arrière-plan et de certaines fonctions dépend de Spotify, du navigateur intégré et du type de compte. Ce projet ne récupère pas et ne télécharge pas les flux audio.

## APK
Le workflow GitHub Actions **Build Android APK** compile l'application à chaque push sur `main` et peut aussi être lancé manuellement. L'APK debug est publié comme artefact `tuneshelf-debug-apk`.
