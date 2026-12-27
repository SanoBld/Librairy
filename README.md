<h1 align="center">
  <img src="site/suite.svg" width="96" alt=""><br>
  Librairy
</h1>

<p align="center">
  <a href="https://github.com/SanoBld/Librairy/releases"><img src="https://img.shields.io/github/v/release/SanoBld/Librairy?include_prereleases&style=flat-square&label=version&color=7C3AED" alt="Dernière version"></a>
  <a href="https://github.com/SanoBld/Librairy/releases"><img src="https://img.shields.io/github/downloads/SanoBld/Librairy/total?style=flat-square&label=t%C3%A9l%C3%A9chargements&color=7C3AED" alt="Téléchargements"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/licence-GPL%20v3-7C3AED?style=flat-square" alt="Licence GPL v3"></a>
</p>

Librairy est une suite d'applications du quotidien, libres, gratuites et sans publicité, pour Android, Windows, Linux, macOS et iPhone. Elle est écrite en Kotlin avec Compose Multiplatform et Material 3 Expressive.

🌐 [Site](https://sanobld.github.io/Librairy/) · 📦 [Versions](https://github.com/SanoBld/Librairy/releases) · 📝 [Changelog](CHANGELOG.md)

---

## Les applications

| | Application | Ce qu'elle fait |
|---|---|---|
| <img src="apps/library/icon.svg" width="48" alt=""> | **Librairy** | L'application principale : elle installe les autres et les met à jour. |
| <img src="apps/calculator/icon.svg" width="48" alt=""> | **Calculatrice** | Calcul exact, mode scientifique, historique, convertisseur d'unités et de devises, calcul de dates. |
| <img src="apps/clock/icon.svg" width="48" alt=""> | **Horloge** | Alarmes, horloge mondiale, minuteurs, chronomètre et widgets Android. |
| <img src="apps/maps/icon.svg" width="48" alt=""> | **Map** | Carte, lieux, itinéraires en voiture, à vélo, à pied et en transports, guidage vocal et Android Auto. |
| <img src="apps/weather/icon.svg" width="48" alt=""> | **Météo** | Prévisions sur 16 jours, pluie, qualité de l'air, pollens, alertes et radar. |
| <img src="apps/recorder/icon.svg" width="48" alt=""> | **Dictaphone** | Enregistrement, lecture, coupe et transcription sur l'appareil. |
| <img src="apps/files/icon.svg" width="48" alt=""> | **Fichiers** | Explorateur avec corbeille, archives, recherche, analyse de l'espace, visionneuses, Google Drive et OneDrive. |

Chaque application, sauf Map, existe dans deux styles, au choix dans ses réglages :

- **Material You** : les couleurs, formes, polices et animations de Material 3 Expressive, avec les options de personnalisation de [LastStats](https://github.com/SanoBld/LastStats) ;
- **Nothing** : noir, blanc, une touche de rouge et des points, avec des animations courtes et nettes.

Elles parlent dix langues.

---

## Installer

Le plus simple : installer **Librairy**, puis ajouter les autres applications depuis elle. Les fichiers se téléchargent sur la [page des versions](https://github.com/SanoBld/Librairy/releases).

| Système | Fichier (remplacer `Librairy` par le nom de l'application) |
|---|---|
| Android 8 ou plus | [`Librairy-android-arm64.apk`](https://github.com/SanoBld/Librairy/releases/latest/download/Librairy-android-arm64.apk) (la plupart des téléphones), `-android-armv7.apk` (anciens téléphones 32 bits), `-android-x86_64.apk`, ou [`Librairy-android.apk`](https://github.com/SanoBld/Librairy/releases/latest/download/Librairy-android.apk) qui marche partout |
| Windows | [`Librairy-Setup.exe`](https://github.com/SanoBld/Librairy/releases/latest/download/Librairy-Setup.exe) (x64), `Librairy-Setup-arm64.exe` (ARM64), ou le `.zip` sans installation |
| macOS | `Librairy-macos-arm64.dmg` (Apple silicon) ou `Librairy-macos-x64.dmg` (Intel) |
| Linux | `Librairy-linux.AppImage`, `.deb`, `.rpm` ou `.zip` ; les mêmes noms avec `-arm64` pour ARM64 |
| iPhone et iPad | `Librairy-iphone.ipa`, non signé : à installer avec AltStore ou Sideloadly |

Si Android bloque l'installation, autoriser « Installer des applications inconnues » pour l'application qui a ouvert le fichier, puis recommencer.

## Mises à jour

Chaque application cherche ses nouvelles versions dans les [releases GitHub](https://github.com/SanoBld/Librairy/releases) (réglages, « Mise à jour ») et peut prévenir par une notification sur Android. Elle prend le fichier fait pour l'appareil (processeur et type d'installation). Librairy installe aussi les autres. Sur iPhone, et pour les versions portables sur ordinateur, le navigateur télécharge le même type de fichier.

---

## Compiler

Il faut un JDK 17 ou plus récent, et le SDK Android pour les APK.

```sh
git clone https://github.com/SanoBld/Librairy.git
cd Librairy
./gradlew :apps:clock:desktop:run                # lancer sur ordinateur
./gradlew :apps:clock:android:assembleDebug      # APK de test
./gradlew desktopTest -Pshots=/tmp/captures      # tests, avec images des écrans
```

Pour l'iPhone (sur un Mac, avec XcodeGen) : `python3 tools/ios_project.py 1.0.0 1 && cd iosApp && xcodegen generate`.

## Organisation

```
core/design     le socle commun : les deux styles, la navigation, les réglages, les langues
apps/<id>       une application : ses écrans, son logo, ses textes
  android/      son enveloppe Android
  desktop/      son enveloppe Windows, Linux et macOS
  ios/          son icône iPhone (l'enveloppe Swift, commune, est dans iosApp/)
build-logic     les réglages de compilation partagés
site            le site de téléchargement
tools           icônes, site, projet Xcode, liste des applications, changelog
```

Le site se construit avec `python3 tools/site.py` (résultat dans `build/site`) et `.github/workflows/deploy-site.yml` le publie sur GitHub Pages. Ses textes sont dans `site/content.py`, les actualités dans `site/news.json`, les captures dans `site/screens/`.

À lire avant de coder : [ajouter ou écrire une application](docs/ajouter-une-appli.md), [le thème Nothing](docs/design-nothing.md), [contribuer](CONTRIBUTING.md), [publier une version](docs/publier.md).

---

## Mentions

**Projet indépendant.** Librairy n'est lié ni à Nothing Technology, ni à Google, et n'est approuvé par aucun d'eux.

**Licence.** GNU GPL v3, © 2026 Sano Bld. Voir [LICENSE](LICENSE) et [NOTICE.md](NOTICE.md).

**IA.** Une IA a aidé au développement et aux traductions des applications.
