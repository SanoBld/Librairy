<h1 align="center">
  <img src="site/suite.svg" width="96" alt=""><br>
  Librairy
</h1>

<p align="center">
  <a href="https://github.com/SanoBld/Librairy/releases"><img src="https://img.shields.io/github/v/release/SanoBld/Librairy?include_prereleases&style=flat-square&label=release&color=7C3AED" alt="Latest release"></a>
  <a href="https://github.com/SanoBld/Librairy/releases"><img src="https://img.shields.io/github/downloads/SanoBld/Librairy/total?style=flat-square&label=downloads&color=7C3AED" alt="Downloads"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL%20v3-7C3AED?style=flat-square" alt="GPL v3 license"></a>
</p>

Librairy is a suite of everyday apps, open source, free and without ads, for Android, Windows, Linux, macOS and iPhone. It is written in Kotlin with Compose Multiplatform and Material 3 Expressive.

🌐 [Website](https://sanobld.github.io/Librairy/) · 📦 [Releases](https://github.com/SanoBld/Librairy/releases) · 📝 [Changelog](CHANGELOG.md)

---

## The apps

| | App | What it does |
|---|---|---|
| <img src="apps/library/icon.svg" width="48" alt=""> | **Librairy** | The main app: it installs the others and keeps them up to date, finds apps from GitHub, GitLab, Codeberg and F-Droid, and manages their storage. |
| <img src="apps/calculator/icon.svg" width="48" alt=""> | **Calculator** | Exact results, scientific mode, history, unit and currency converter, date calculation. |
| <img src="apps/clock/icon.svg" width="48" alt=""> | **Clock** | Alarms, world clock, timers, stopwatch and Android widgets. |
| <img src="apps/maps/icon.svg" width="48" alt=""> | **Map** | Places, routes by car, bike, foot and public transport, voice guidance and Android Auto. |
| <img src="apps/weather/icon.svg" width="48" alt=""> | **Weather** | 16-day forecast, rain, air quality, pollen, alerts and radar. |
| <img src="apps/recorder/icon.svg" width="48" alt=""> | **Voice recorder** | Recording, playback, trimming and transcription on the device. |
| <img src="apps/files/icon.svg" width="48" alt=""> | **Files** | Explorer with trash, archives, search, space analysis, viewers, Google Drive and OneDrive. |

Every app except Map comes in two styles, picked in its settings:

- **Material You:** the colours, shapes, fonts and motion of Material 3 Expressive, with the customisation options of [LastStats](https://github.com/SanoBld/LastStats);
- **Nothing:** black, white, a touch of red and dots, with short, sharp motion.

The apps speak ten languages.

---

## Install

The easiest way is to install **Librairy**, then add the other apps from it. Files are on the [releases page](https://github.com/SanoBld/Librairy/releases). The names of the apps in file names are `Librairy`, `Calculatrice`, `Horloge`, `Meteo`, `Dictaphone`, `Fichiers` and `Map`.

| System | File (replace `Librairy` with the app's name) |
|---|---|
| Android 8 or newer | [`Librairy-android-arm64.apk`](https://github.com/SanoBld/Librairy/releases/latest/download/Librairy-android-arm64.apk) (most phones), `-android-armv7.apk` (older 32-bit phones), `-android-x86_64.apk`, or [`Librairy-android.apk`](https://github.com/SanoBld/Librairy/releases/latest/download/Librairy-android.apk) which works everywhere |
| Windows | [`Librairy-Setup.exe`](https://github.com/SanoBld/Librairy/releases/latest/download/Librairy-Setup.exe) (x64), `Librairy-Setup-arm64.exe` (ARM64), or the `.zip` with no installation |
| macOS | `Librairy-macos-arm64.dmg` (Apple silicon) or `Librairy-macos-x64.dmg` (Intel) |
| Linux | `Librairy-linux.AppImage`, `.deb`, `.rpm` or `.zip`; the same names with `-arm64` for ARM64 |
| iPhone and iPad | `Librairy-iphone.ipa`, unsigned: install it with AltStore or Sideloadly |

These links give the last version published for the whole suite. An app updated on its own since then updates itself once installed; its newest file is in its own release, such as `clock-v1.1.1`.

If Android blocks the install, allow "Install unknown apps" for the app that opened the file, then try again.

## Updates

Each app looks for its new versions in the [GitHub releases](https://github.com/SanoBld/Librairy/releases) (settings, "Update") and can tell you with a notification on Android. It takes the file made for your device (processor and kind of install). Librairy installs the other apps too, [LastStats](https://github.com/SanoBld/LastStats) included, and the projects you add to its list. On iPhone, and for portable copies on computers, the browser downloads the same kind of file.

---

## Build from source

You need JDK 17 or newer, and the Android SDK for the APKs.

```sh
git clone https://github.com/SanoBld/Librairy.git
cd Librairy
./gradlew :apps:clock:desktop:run                # run on your computer
./gradlew :apps:clock:android:assembleDebug      # test APK
./gradlew desktopTest -Pshots=/tmp/screens       # tests, with pictures of the screens
```

For iPhone (on a Mac, with XcodeGen): `python3 tools/ios_project.py 1.0.0 1 && cd iosApp && xcodegen generate`.

## Project layout

```
core/design     the common base: both styles, navigation, settings, languages
apps/<id>       one app: its screens, logo and texts
  android/      its Android shell
  desktop/      its Windows, Linux and macOS shell
  ios/          its iPhone icon (the common Swift shell is in iosApp/)
build-logic     shared build settings
site            the download site
tools           icons, site, Xcode project, list of apps, changelog
```

The site is built with `python3 tools/site.py` (result in `build/site`) and published on GitHub Pages by `.github/workflows/deploy-site.yml`. Its texts are in `site/content.py` (French and English) and `site/i18n/` (the eight other languages), the news in `site/news.json`, the screenshots in `site/screens/`.

Before coding (in French): [add or write an app](docs/ajouter-une-appli.md), [the Nothing theme](docs/design-nothing.md), [contributing](CONTRIBUTING.md), [publishing a version](docs/publier.md).

---

## Legal

**Independent project.** Librairy is not affiliated with or endorsed by Nothing Technology or Google.

**License.** GNU GPL v3, © 2026 Sano Bld. See [LICENSE](LICENSE) and [NOTICE.md](NOTICE.md).

**AI.** AI helped with development and with the in-app translations.
