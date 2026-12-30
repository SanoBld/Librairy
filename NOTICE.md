# Librairy

Copyright (C) 2026 Sano Bld

Librairy is free software: you can redistribute it and/or modify it under the terms of the GNU General
Public License, version 3, as published by the Free Software Foundation. It is distributed WITHOUT ANY
WARRANTY; see the `LICENSE` file for the full text.

This project is not affiliated with, or endorsed by, Nothing Technology Ltd. or Google LLC.

## Third-party work

### Code and design (GPL-3.0)

- [LastStats](https://github.com/SanoBld/LastStats) — Copyright (C) 2026 Sano Bld. The theme, the components,
  the navigation, the settings, the desktop shell, the workflows and the style and scripts of the site come from it.
- [Metrolist](https://github.com/MetrolistGroup/Metrolist) — Copyright (C) 2026 Metrolist Project. Through LastStats:
  the bubble selection menu, the extra colour styles, the page transitions, the list scrollbar, the settings home
  and the filter groups are adapted or copied from it.
- [Tomato](https://github.com/nsh07/tomato) — Copyright (C) 2026 Nishant Mishra. Through LastStats: the floating
  tab bar, the segmented settings rows and the expressive title font settings follow it.

Those parts keep their original copyright notices in addition to the one above.

### Download site

The site shows Google Sans Flex and Geist (SIL Open Font License, see `licenses/`) and a subset of
Material Symbols (Apache License 2.0). Its description page loads marked (MIT License) from cdnjs.

### Libraries

Kotlin, Compose Multiplatform, Compose Material 3, Material Icons, androidx.graphics shapes, kotlinx (coroutines,
serialization), Okio and AndroidX are under the Apache License 2.0. JNA is under the Apache License 2.0 (or LGPL-2.1).
MaterialKolor is under the MIT License. ionspin's Kotlin Multiplatform BigNum, Ktor and OkHttp
(calculator) are under the Apache License 2.0.

The calculator reads exchange rates from [Frankfurter](https://frankfurter.dev), without a key.

The dictaphone writes speech down with [whisper.cpp](https://github.com/ggml-org/whisper.cpp) — Copyright (c)
2023-2026 The ggml authors, MIT License — built from source on Android, and reached on desktop through
[whisper-jni](https://github.com/GiviMAD/whisper-jni) (Apache License 2.0). Its Whisper models (OpenAI, MIT License)
are downloaded on demand and are part of neither the repository nor the applications.

The file explorer plays videos and music on Android with [AndroidX Media3](https://github.com/androidx/media), and
draws PDF pages on computers with [Apache PDFBox](https://pdfbox.apache.org), reads 7z, bzip2 and xz with
[Apache Commons Compress](https://commons.apache.org/compress/) and [XZ for Java](https://tukaani.org/xz/java.html)
(0BSD), and draws SVG on Android with [AndroidSVG](https://github.com/BigBadaboom/androidsvg) (the others are under
the Apache License 2.0).

### Data

The world clock names its cities with data from [GeoNames](https://www.geonames.org) (CC BY 4.0), shortened and
reorganised, and names countries, days and months with data from [Unicode CLDR](https://cldr.unicode.org)
(Unicode License v3).

The Map app uses the [Android for Cars App Library](https://developer.android.com/training/cars/apps) (Apache
License 2.0). Its map comes from [OpenFreeMap](https://openfreemap.org) (© OpenMapTiles), with data © OpenStreetMap
contributors (ODbL), also in the test tile of `apps/maps`; addresses and routes come from the
[IGN Géoplateforme](https://geoservices.ign.fr) (Licence Ouverte 2.0), from Valhalla servers run by FOSSGIS and from
[Open-Meteo](https://open-meteo.com) (towns, CC BY 4.0). Aerial pictures come from the IGN, public transport from
[Transitous](https://transitous.org/sources), fuel prices from data.economie.gouv.fr (Licence Ouverte), electric chargers from the national IRVE list on data.gouv.fr (Licence Ouverte), opening hours
from Nominatim (OpenStreetMap) and street pictures from [Panoramax](https://panoramax.fr). Weather from
[MET Norway](https://api.met.no) (CC BY 4.0), reviews from [Mangrove Reviews](https://mangrove.reviews) (CC BY 4.0),
articles from Wikipedia (CC BY-SA). Danger zones are built from the list of fixed speed cameras of the French road
safety agency (data.gouv.fr, Licence Ouverte 2.0). Road works and
incidents come from Bison Futé (Licence Ouverte), and live traffic, with a personal key only, from
[TomTom](https://developer.tomtom.com). Live sharing uses [PeerJS](https://peerjs.com) (MIT, see
`licenses/PeerJS-MIT.txt`); the page that follows a trip draws its map with
[MapLibre GL JS](https://maplibre.org) (BSD 3-Clause).

Shared bikes are told by [CityBikes](https://citybik.es), the relief by the Valhalla server of FOSSGIS.

### Neural voices
Map can download a voice that runs on the phone: the engine is [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx)
(Apache 2.0, with ONNX Runtime, MIT). The voices are downloaded on request and not shipped with the app:
[Supertonic 3](https://huggingface.co/Supertone/supertonic-3) by Supertone Inc. (model under the OpenRAIL-M license,
with its use restrictions) and, for Chinese, the [Piper](https://github.com/rhasspy/piper) voice "chaowen"
(recordings CC0, [OHF-Voice](https://github.com/OHF-Voice/voice-datasets)).

### Brand logos
Map draws the logos of well-known shops from [Simple Icons](https://simpleicons.org) (CC0 1.0 for the files).
The names and logos remain trademarks of their owners; they only say which shop stands where, and imply no
link with or approval by them. A brand with no file there keeps the neutral sign of its kind.

### Fonts

Google Sans Flex, Inter, Roboto, Roboto Slab, Open Sans, Space Grotesk, Space Mono, Dancing Script, Mynerve,
Single Day, Spirax, Betania Patmos GDL, Besley, Geist and Geist Mono. They are under the SIL Open Font License 1.1
(Roboto Slab: Apache License 2.0). The texts are in `licenses/`.

The fonts of Nothing (Ndot, NType 82) are **not** part of this repository: their licence reserves them to the Nothing
brand. On a Nothing phone the apps only try to read the copy installed by the system.
