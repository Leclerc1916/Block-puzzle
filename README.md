# Empty the Lake

Prototype 3D Android développé avec Godot 4. Le dépôt est désormais consacré à **Empty the Lake** ; l'ancien prototype Block Puzzle reste disponible dans l'historique Git de la branche `main`.

## Prototype actuel
- Environnement 3D stylisé : lac, berges, collines, arbres, quai et station de pompage.
- Personnage contrôlable en troisième personne.
- Récolte d'eau au bord du lac, transport dans un réservoir et vente à la cuve.
- Amélioration du débit et de la capacité.
- Premières pompes automatiques avec production passive.
- Niveau d'eau qui évolue avec la quantité totale retirée.
- Commandes clavier, écran tactile et prise en charge initiale des manettes Bluetooth (axes du stick gauche, croix directionnelle, bouton principal et gâchette/épaule selon le mapping Android).

## Commandes
- Clavier : WASD / flèches pour bouger, E / Entrée pour vendre, Espace pour pomper.
- Manette : stick gauche ou croix directionnelle pour bouger, bouton principal pour vendre, bouton épaule droit pour pomper.
- Écran tactile : flèches à gauche, boutons pomper et vendre à droite.

La disposition des boutons DualSense peut varier selon le téléphone et Android. Le mapping devra être vérifié sur l'appareil cible.

## Ouvrir le projet
1. Installer Godot 4.4 ou plus récent.
2. Cloner le dépôt et ouvrir le dossier contenant `project.godot`.
3. Lancer `scenes/main.tscn`.

## Android
Le projet utilise le renderer Mobile/Compatibility (GL Compatibility) pour viser une meilleure couverture des téléphones Android. L'export APK nécessite les modèles d'export Android Godot et le SDK Android configuré dans l'éditeur.

## État
Ceci est une première version jouable de prototype, pas encore le jeu final : les systèmes de construction libre, la sauvegarde persistante, les animations avancées, le niveau d'eau physiquement réaliste et l'optimisation approfondie restent à développer.
