# Contribuer

- Une fonction utile à plusieurs applications va dans `core/design`, le reste dans l'application.
- Tout ce qui se touche utilise `m3Clickable` ou un composant du socle, jamais un `clickable` nu : l'effet d'appui suit alors le style choisi.
- Pas de couleur, de durée ni de police en dur dans une application : `MaterialTheme`, `LocalStyleMotion` et `LocalNothingFonts` les donnent.
- Tout texte visible passe par `tx("clé")` et existe dans les dix langues (`composeResources/files/strings`).
- Chaque écran doit rester utilisable sur téléphone, en fenêtre large, au clavier, en arabe (de droite à gauche), avec un texte agrandi et sans animations.
- Avant d'envoyer : `./gradlew desktopTest`.

## À ne jamais mettre dans le dépôt

- Les polices Ndot et NType 82 : leur licence les réserve à Nothing.
- Des clés d'API, mots de passe ou clés de signature. `debug.keystore` est une clé de test publique, faite pour être partagée : elle ne prouve pas l'origine d'un APK et ne convient pas au Play Store.

## Publier

1. Ajouter la section `## vX.Y.Z` en haut de `CHANGELOG.md`.
2. Lancer « Release suite » dans l'onglet Actions, ou pousser l'étiquette `vX.Y.Z`. Toutes les applications sortent ensemble.
