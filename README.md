# Librairy

Une suite d'applications du quotidien, libres, gratuites et sans publicité, pour Android, Windows, Linux, macOS et iPhone.

Chaque application, sauf Map, existe dans deux styles, au choix dans ses réglages :

- **Material You** : les couleurs, formes, polices et animations de Material 3 Expressive, avec toutes les options de personnalisation de [LastStats](https://github.com/SanoBld/LastStats) ;
- **Nothing** : noir, blanc, une touche de rouge et des points, avec des animations courtes et nettes.

| Application | Dossier | État |
|---|---|---|
| Horloge | `apps/clock` | alarmes, fuseaux, minuteurs, chronomètre, coucher |
| Calculatrice | `apps/calculator` | calcul exact, mode scientifique, convertisseur, dates |
| Map | `apps/maps` | carte, lieux, itinéraires (voiture, vélo, à pied, transports), guidage vocal, Android Auto |
| Météo | `apps/weather` | prévisions, qualité de l'air, alertes, radar |
| Dictaphone | `apps/recorder` | enregistrement, lecture, coupe et transcription sur l'appareil |
| Librairy | `apps/library` | l'application principale : installe les autres et les met à jour |

## Mises à jour

Chaque application cherche ses nouvelles versions dans les [releases GitHub](https://github.com/SanoBld/Librairy/releases) (réglages, « Mises à jour ») et peut prévenir par une notification sur Android. Librairy installe aussi les autres. Sur iPhone, et pour les versions portables sur ordinateur, la page de téléchargement s'ouvre.

## Site de téléchargement

`site/` contient le site qui présente les applications et sert les fichiers des versions publiées. Il se construit
avec `python3 tools/site.py` (résultat dans `build/site`) et il est publié sur GitHub Pages par
`.github/workflows/deploy-site.yml`. Les textes sont dans `site/content.py`, les actualités dans `site/news.json`,
les captures dans `site/screens/`.

## Organisation

```
core/design     le socle commun : les deux styles, la navigation, les réglages, les langues
apps/<id>       une application : ses écrans, son logo, ses textes
  android/      son enveloppe Android
  desktop/      son enveloppe Windows, Linux et macOS
  ios/          son icône iPhone (l'enveloppe Swift, commune, est dans iosApp/)
build-logic     les réglages de compilation partagés
tools           icônes, projet Xcode, liste des applications
```

## Compiler

Il faut un JDK 17 ou plus récent, et le SDK Android pour les APK.

```sh
./gradlew :apps:clock:desktop:run                # lancer sur ordinateur
./gradlew :apps:clock:android:assembleDebug      # APK de test
./gradlew desktopTest -Pshots=/tmp/captures      # tests, avec images des écrans
```

Pour l'iPhone (sur un Mac, avec XcodeGen) : `python3 tools/ios_project.py 0.1.0 1 && cd iosApp && xcodegen generate`.

À lire avant de coder : [ajouter ou écrire une application](docs/ajouter-une-appli.md), [le thème Nothing](docs/design-nothing.md), [contribuer](CONTRIBUTING.md).

## Licence

[GPL-3.0](LICENSE). Les crédits sont dans [NOTICE.md](NOTICE.md). Ce projet n'est lié ni à Nothing Technology, ni à Google.
