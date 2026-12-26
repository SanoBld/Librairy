# Écrire ou ajouter une application

## Écrire les écrans d'une application existante

Tout part de `apps/<id>/src/commonMain/.../<Nom>App.kt`, un objet `SuiteApp` :

| Champ | Rôle |
|---|---|
| `tabs` | les onglets. Un seul onglet : pas de barre de navigation |
| `styles` | les styles proposés. `setOf(DesignStyle.Material)` : Material You seul, le choix disparaît des réglages |
| `strings` | les textes de l'application, un fichier JSON par langue |
| `settingsPages` | les pages de réglages propres à l'application, affichées en premier |
| `credits` | les sources de données, affichées dans « À propos » (obligatoire pour beaucoup d'API) |
| `overlay` | un écran qui couvre toute l'application tant qu'il est visible (une alarme qui sonne) |
| `onStart` | du travail lancé à chaque démarrage du processus, même sans écran |
| `keepsRunning` | sur ordinateur : tant que c'est vrai, fermer la fenêtre laisse l'application ouverte en fond (zone de notification) |

Le socle s'occupe du reste : thème, barre d'onglets ou volet latéral, transitions, retour, réglages, langues, mode allégé.

Un onglet commence par `TabPage(titre) { ... }`. Sur la page :

- **Style** : `LocalDesignStyle.current` dit lequel est choisi. Les composants du socle s'adaptent seuls ; ne tester le style que pour un dessin différent (cadran, courbe, clavier).
- **Animations** : durées et ressorts viennent de `LocalStyleMotion` et de `MaterialTheme.motionScheme`. Respecter `LocalReducedMotion` et `LocalNoAnimations`.
- **Grands chiffres** : utiliser les styles `display` de `MaterialTheme.typography`, en points dans le style Nothing.
- **Supprimer d'un balayage** : toujours `SwipeRow` du socle, jamais `SwipeToDismissBox` (il efface au moindre geste), avec un message « Annuler » après.
- **Économie** : `LocalPageActive` est faux quand l'écran est caché. Arrêter alors boucles, minuteries d'affichage et capteurs. `rememberLoop` le fait déjà.
- **Code propre à un système** : `expect` / `actual` dans `androidMain`, `desktopMain`, `iosMain`, comme dans `core/design`.

Une permission Android se déclare dans `apps/<id>/android/src/main/AndroidManifest.xml`. Sur iPhone, ajouter son texte dans `app.properties` :

```
iosInfo.NSMicrophoneUsageDescription=Used to record your voice.
```

## Un même style partout

Toutes les applications doivent se ressembler. Utiliser les composants du socle plutôt que les redessiner :

| Besoin | Composant |
|---|---|
| Écran principal | `TabPage` : titre à gauche, actions puis réglages à droite |
| Écran ouvert par-dessus | `PageScaffold` |
| Réglages | `SettingsPageFrame`, `SettingsSection`, les lignes `Setting…Row` |
| Liste de cartes | groupées : `segmentedGroupShape`, 4 dp entre deux, `settingsRowContainerColor()` |
| Boîte de dialogue | `AlertDialog` avec `M3DialogButtons` |
| Choix entre quelques vues | `M3FilterGroup` |
| Écran vide | `EmptyState` |
| Heures | `is24Hours()` et `SettingHourFormatRow()` |

Une application qui ne peut pas s'y plier (une carte plein écran) garde au moins les réglages, les dialogues, les boutons et les animations du socle.

## Ajouter une application

1. Copier `apps/weather` vers `apps/<id>` (`<id>` : lettres minuscules) et remplacer `weather` et `Weather` partout, y compris dans les noms de dossiers et de fichiers.
2. Remplir `app.properties`. `name` en ASCII, et un **nouveau** `windowsUuid` (`uuidgen`), à ne plus jamais changer.
3. Dessiner `icon.svg`, puis `python3 tools/icons.py <id>`.
4. Mettre le nom de l'application dans `android/src/main/res/values*/strings.xml` : l'iPhone le reprend.

Gradle, les workflows GitHub et le projet iPhone trouvent l'application tout seuls.

## Vérifier

`./gradlew desktopTest -Pshots=/tmp/captures` lance les tests et enregistre une image des écrans du socle dans les deux styles. Pour tester une application, ajouter ses tests dans `apps/<id>/src/desktopTest`, sur le modèle de `core/design/src/desktopTest`.
