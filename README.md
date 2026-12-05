# Block Puzzle (Android)

Petit jeu de puzzle de blocs inspiré du genre Block Blast, développé en Kotlin et Jetpack Compose.

## Fonctionnalités
- Grille 10 × 10
- Trois pièces à placer à chaque tour
- Sélection d'une pièce puis placement en touchant la case de départ
- Effacement des lignes et colonnes complètes
- Score, record de session et détection de fin de partie
- Bouton pour recommencer

## Générer l'APK avec GitHub Actions
1. Ouvre l'onglet **Actions** du dépôt.
2. Le workflow **Build Android APK** se lance à chaque push sur `main`.
3. Ouvre l'exécution terminée et récupère l'artefact `block-puzzle-debug-apk`.

L'APK généré est un APK debug installable pour tester le jeu. Une version release signée nécessitera une clé de signature.

## Compilation locale
Avec JDK 17 et Gradle installé :
```bash
gradle :app:assembleDebug
```
