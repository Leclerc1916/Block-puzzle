# TuneShelf

TuneShelf est une application Android dédiée à Spotify.

## Fonctionnalités
- Ouverture de Spotify dans un lecteur GeckoView intégré.
- Connexion au compte Spotify depuis le site officiel.
- Navigation limitée aux domaines nécessaires à Spotify.
- Commandes multimédias Android et notification de lecture lorsque Spotify les expose.
- Protection anti-pistage renforcée de GeckoView.

## Protection et limites
La protection anti-pistage de GeckoView s'appuie sur les listes de protection de Firefox. Elle peut limiter certains traqueurs et contenus tiers connus, mais ne constitue pas un bloqueur Brave complet. Elle ne bloque pas les publicités audio diffusées par Spotify et ne contourne pas les restrictions de lecture de Spotify.

La disponibilité du lecteur web, de la lecture en arrière-plan et de certaines fonctions dépend de Spotify, du navigateur intégré et du type de compte. Ce projet ne récupère pas et ne télécharge pas les flux audio.

## APK
Le workflow GitHub Actions **Build Android APK** compile l'application à chaque push sur `main` et peut aussi être lancé manuellement. L'APK debug est publié comme artefact `tuneshelf-debug-apk`.
