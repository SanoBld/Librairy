"""Texts of the download site. Every text is a pair (French, English).

The pages are built by tools/site.py. An app listed here appears as "in progress" until its folder
exists in apps/; from then on it can be downloaded as soon as a release is published.
"""

REPO = "SanoBld/Librairy"
AUTHOR = "Sano Bld"

HEADLINE = ("Les applis de tous les jours.", "Your everyday apps.")

TAGLINE = (
    "Gratuites, sans pub et sans compte. Sur votre téléphone et sur votre ordinateur.",
    "Free, with no ads and no account. On your phone and on your computer.",
)

CHIPS = [
    ("Android, Windows, Linux, macOS et iPhone", "Android, Windows, Linux, macOS and iPhone"),
    ("Gratuit, sans pub", "Free, no ads"),
    ("Sans compte", "No account"),
    ("Material You", "Material You"),
    ("Dix langues", "Ten languages"),
    ("Code ouvert", "Open source"),
]

# the app that installs and updates the others
HUB = {
    "id": "library",
    "name": ("Librairy", "Librairy"),
    "title": ("Une appli pour toutes les autres", "One app for all the others"),
    "short": ("Installe et met à jour les applis de la suite.", "Installs and updates the apps of the suite."),
    "about": (
        "Installez Librairy, choisissez vos applis, et elle s'occupe des mises à jour.",
        "Install Librairy, pick your apps, and it takes care of the updates.",
    ),
    "features": [
        (("Installer", "Install"), ("Toutes les applis au même endroit.", "Every app in one place.")),
        (("Mettre à jour", "Update"), ("Sans revenir sur ce site.", "Without coming back to this site.")),
        (
            ("Être prévenu", "Get told"),
            ("Une notification à chaque nouveauté, si vous la voulez.", "A notification for new versions, if you want it."),
        ),
        (("Choisir sa version", "Pick a version"), ("Les anciennes restent disponibles.", "Older ones stay available.")),
        (
            ("Sauvegarder", "Back up"),
            (
                "Les données de toute la suite dans un seul fichier, sur Android et ordinateur.",
                "The data of the whole suite in one file, on Android and computers.",
            ),
        ),
            (('Découvrir', 'Discover'), ("Chercher sur GitHub, GitLab, Codeberg et F-Droid, ou coller une adresse, pour ajouter d'autres applis.", 'Search GitHub, GitLab, Codeberg and F-Droid, or paste an address, to add other apps.')),
            (('Gérer la place', 'Manage storage'), ('Voir la taille des applis, vider les installateurs gardés et désinstaller.', 'See how much room the apps take, clear kept installers and uninstall.')),
            (('LastStats', 'LastStats'), ('Mon autre appli est dans la liste, mise à jour depuis ses propres versions.', 'My other app is in the list, updated from its own releases.')),],
}

# order of the cards on the home page
APPS = [
    {
        "id": "calculator",
        "name": ("Calculatrice", "Calculator"),
        "short": (
            "Calculs, conversions et dates.",
            "Sums, conversions and dates.",
        ),
        "about": (
            "Des résultats justes, un historique, et les unités et devises à portée de main.",
            "Exact results, a history, and units and currencies at hand.",
        ),
        "features": [
            (
                ("Calculs exacts", "Exact arithmetic"),
                (
                    "Touches scientifiques, pourcentages, aperçu du résultat en direct et fraction exacte.",
                    "Scientific keys, percent, live preview of the result and exact fraction.",
                ),
            ),
            (
                ("Historique et mémoire", "History and memory"),
                (
                    "L'historique est enregistré, avec des touches mémoire et le clavier physique.",
                    "The history is saved, with memory keys and physical keyboard support.",
                ),
            ),
            (
                ("Convertisseur", "Converter"),
                (
                    "Treize catégories d'unités et les devises, qui restent disponibles hors ligne.",
                    "Thirteen unit categories and currencies, which stay available offline.",
                ),
            ),
            (
                ("Calcul de dates", "Date calculation"),
                (
                    "Le temps entre deux jours, ou une date plus ou moins une durée.",
                    "The time between two days, or a date plus or minus a duration.",
                ),
            ),
            (
                ("Partager l'addition", "Split the bill"),
                (
                    "Le pourboire et la part de chacun.",
                    "The tip and each person's share.",
                ),
            ),
        ],
    },
    {
        "id": "clock",
        "name": ("Horloge", "Clock"),
        "short": (
            "Alarmes, minuteurs et heure du monde.",
            "Alarms, timers and world time.",
        ),
        "about": (
            "Pour se réveiller, chronométrer, et savoir l'heure qu'il est ailleurs.",
            "To wake up, to time things, and to know what time it is elsewhere.",
        ),
        "features": [
            (
                ("Alarmes", "Alarms"),
                (
                    "Sur Android, elles sonnent même application fermée, avec des boutons dans la notification.",
                    "On Android they ring even when the app is closed, with buttons in the notification.",
                ),
            ),
            (
                ("Horloge mondiale", "World clock"),
                (
                    "Plus de 4 400 villes, disponibles hors ligne.",
                    "More than 4,400 cities, available offline.",
                ),
            ),
            (
                ("Minuteurs et chronomètre", "Timers and stopwatch"),
                (
                    "Plusieurs minuteurs avec les dernières durées en raccourcis, un chronomètre avec tours.",
                    "Several timers with recent durations as shortcuts, a stopwatch with laps.",
                ),
            ),
            (
                ("Widgets Android", "Android widgets"),
                (
                    "Trois widgets pour l'écran d'accueil, et les demandes d'alarme des assistants.",
                    "Three home screen widgets, and alarm requests from assistants.",
                ),
            ),
            (
                ("Coucher", "Bedtime"),
                (
                    "Un rappel pour aller dormir et des sons pour s'endormir.",
                    "A reminder to go to bed and sounds to fall asleep.",
                ),
            ),
        ],
    },
    {
        "id": "weather",
        "name": ("Météo", "Weather"),
        "short": (
            "Prévisions, pluie et alertes.",
            "Forecast, rain and warnings.",
        ),
        "about": (
            "Le temps chez vous et ailleurs, avec les données d'Open-Meteo, MeteoAlarm, NWS et RainViewer.",
            "The weather at home and elsewhere, with data from Open-Meteo, MeteoAlarm, NWS and RainViewer.",
        ),
        "features": [
            (
                ("Prévisions détaillées", "Detailed forecast"),
                (
                    "Maintenant, heure par heure et sur 16 jours, avec la pluie des deux prochaines heures.",
                    "Now, hour by hour and over 16 days, with the rain of the next two hours.",
                ),
            ),
            (
                ("Air et pollens", "Air and pollen"),
                (
                    "Qualité de l'air, pollens, UV, vent, humidité, soleil et lune.",
                    "Air quality, pollen, UV, wind, humidity, sun and moon.",
                ),
            ),
            (
                ("Alertes et radar", "Warnings and radar"),
                (
                    "Alertes officielles en Europe et aux États-Unis, radar de pluie sur une carte.",
                    "Official warnings in Europe and the United States, rain radar on a map.",
                ),
            ),
            (
                ("Sur Android", "On Android"),
                (
                    "Un widget et, au choix, la météo du matin et les alertes de pluie en notification.",
                    "A widget and, if you want, the morning forecast and rain alerts as notifications.",
                ),
            ),
        ],
    },
    {
        "id": "recorder",
        "name": ("Dictaphone", "Recorder"),
        "short": (
            "Enregistrer, puis lire le texte.",
            "Record, then read it as text.",
        ),
        "about": (
            "La transcription se fait sur votre appareil : rien n'est envoyé.",
            "Transcription happens on your device: nothing is sent.",
        ),
        "features": [
            (
                ("Enregistrement", "Recording"),
                (
                    "Pause, repères, arrière-plan, et un nom à donner dès l'arrêt si vous voulez.",
                    "Pause, markers, background recording, and naming on stop if you want.",
                ),
            ),
            (
                ("Bibliothèque", "Library"),
                (
                    "Recherche dans les titres et les paroles, favoris et corbeille de 30 jours.",
                    "Search in titles and words, favourites and a 30-day bin.",
                ),
            ),
            (
                ("Lecteur", "Player"),
                (
                    "Vitesse de lecture, saut des silences, coupe et partage.",
                    "Playback speed, silence skipping, cutting and sharing.",
                ),
            ),
            (
                ("Transcription", "Transcription"),
                (
                    "Faite sur l'appareil, avec whisper.cpp sur Android et ordinateur. Pas sur Windows ARM.",
                    "Done on the device, with whisper.cpp on Android and computers. Not on Windows ARM.",
                ),
            ),
        ],
    },
    {
        "id": "files",
        "name": ("Fichiers", "Files"),
        "short": (
            "Ranger, ouvrir et faire de la place.",
            "Tidy up, open and free space.",
        ),
        "about": (
            "Vos fichiers, avec une corbeille pour rattraper les erreurs. Elle ouvre aussi la plupart des documents.",
            "Your files, with a trash to undo mistakes. It opens most documents too.",
        ),
        "features": [
            (
                ("Ranger", "Tidy up"),
                (
                    "Catégories, favoris, fichiers récents, recherche et sélection multiple.",
                    "Categories, favourites, recent files, search and multiple selection.",
                ),
            ),
            (
                ("Ouvrir", "Open"),
                (
                    "Photos, PDF, documents, texte, vidéos et musique, en plein écran.",
                    "Pictures, PDF, documents, text, video and music, full screen.",
                ),
            ),
            (
                ("Corbeille et archives", "Trash and archives"),
                (
                    "Annulation et restauration, création de zip et extraction des archives.",
                    "Undo and restore, zip creation and archive extraction.",
                ),
            ),
            (
                ("Faire de la place", "Free space"),
                (
                    "Les plus gros fichiers, les doublons et les dossiers vides.",
                    "Biggest files, duplicates and empty folders.",
                ),
            ),
            (
                ("Drive et OneDrive", "Drive and OneDrive"),
                (
                    "Possible avec vos propres identifiants Google ou Microsoft.",
                    "Possible with your own Google or Microsoft identifiers.",
                ),
            ),
            (
                ("Au quotidien", "Day to day"),
                (
                    "Application par défaut possible sur Android, et un dossier gardé à jour avec Drive ou OneDrive.",
                    "Can be the default app on Android, and keeps a folder in step with Drive or OneDrive.",
                ),
            ),
        ],
    },
    {
        "id": "maps",
        "name": ("Map", "Map"),
        "short": (
            "Carte, lieux et guidage vocal.",
            "Map, places and voice guidance.",
        ),
        "about": (
            "Disponible en Material You seulement. Zones de danger en France, sans jamais montrer les radars (la loi l'interdit).",
            "Material You only. Danger zones in France, never showing speed cameras (the law forbids it).",
        ),
        "features": [
            (
                ("Itinéraires", "Routes"),
                (
                    "En voiture, à vélo, à pied et en transports en commun, avec des variantes et des étapes.",
                    "By car, bike, on foot and by public transport, with alternatives and stops.",
                ),
            ),
            (
                ("Carte et lieux", "Map and places"),
                (
                    "Commerces, bâtiments en relief, vues satellite, transports et vélo, lieux autour et prix du carburant.",
                    "Shops, raised buildings, satellite, transit and cycling views, places nearby and fuel prices.",
                ),
            ),
            (
                ("Guidage", "Guidance"),
                (
                    "Voix, limitations de vitesse, recalcul et guidage écran éteint sur Android.",
                    "Voice, speed limits, rerouting and guidance with the screen off on Android.",
                ),
            ),
            (
                ("Android Auto", "Android Auto"),
                (
                    "Une vraie voiture ne l'affiche que si l'application est installée depuis Google Play.",
                    "A real car only shows it when the app is installed from Google Play.",
                ),
            ),
            (('Trajets et pauses', 'Trips and breaks'), ('Au choix : un trajet prévu avec rappel sur Android, et des arrêts proposés sur les longs trajets.', 'If you want: a trip saved for a day with a reminder on Android, and stops suggested on long trips.')),
            (('Carrefours lisibles', 'Clear junctions'), ('Nom de la prochaine rue sur la carte, numéro de sortie, voies à prendre et vraies sorties des ronds-points.', 'The next road name on the map, exit numbers, the lanes to take and the real exits of roundabouts.')),],
    },
]

# Help page: (anchor, title, [(question, answer)]). Answers may hold links (trusted HTML).
HELP = [
    (
        "install",
        ("Installer une application", "Installing an app"),
        [
            (
                ("Android", "Android"),
                (
                    "Téléchargez le fichier .apk puis ouvrez-le. Android demande la première fois "
                    "d'autoriser votre navigateur à installer des applications.",
                    "Download the .apk file and open it. The first time, Android asks you to allow your "
                    "browser to install apps.",
                ),
            ),
            (
                ("Windows", "Windows"),
                (
                    "Prenez le fichier Setup.exe. Les fichiers ne sont pas signés : si SmartScreen "
                    "s'affiche, choisissez « Informations complémentaires » puis « Exécuter quand même ». "
                    "La version .zip fonctionne sans installation.",
                    "Take the Setup.exe file. The files are not signed: if SmartScreen shows up, choose "
                    "“More info” then “Run anyway”. The .zip version needs no installation.",
                ),
            ),
            (
                ("Linux", "Linux"),
                (
                    "L'AppImage marche sur toutes les distributions : rendez-la exécutable puis lancez-la. "
                    "Les paquets .deb et .rpm s'installent avec votre gestionnaire de paquets.",
                    "The AppImage runs on every distribution: make it executable and start it. The .deb and "
                    ".rpm packages install with your package manager.",
                ),
            ),
            (
                ("macOS", "macOS"),
                (
                    "Ouvrez le .dmg et glissez l'application dans Applications. Elle n'est pas signée : au "
                    "premier lancement, autorisez-la dans Réglages Système, Confidentialité et sécurité.",
                    "Open the .dmg and drag the app to Applications. It is not signed: on first launch, allow "
                    "it in System Settings, Privacy & Security.",
                ),
            ),
            (
                ("iPhone", "iPhone"),
                (
                    "Le fichier .ipa n'est pas signé : installez-le avec "
                    '<a href="https://altstore.io" target="_blank" rel="noopener">AltStore</a> ou '
                    '<a href="https://sideloadly.io" target="_blank" rel="noopener">Sideloadly</a>.',
                    "The .ipa file is not signed: install it with "
                    '<a href="https://altstore.io" target="_blank" rel="noopener">AltStore</a> or '
                    '<a href="https://sideloadly.io" target="_blank" rel="noopener">Sideloadly</a>.',
                ),
            ),
        ],
    ),
    (
        "use",
        ("Utiliser les applications", "Using the apps"),
        [
            (
                ("Comment changer de style ?", "How do I change the style?"),
                (
                    "Dans les réglages de chaque application, choisissez Material You ou Nothing.",
                    "In the settings of each app, pick Material You or Nothing.",
                ),
            ),
            (
                ("Comment garder mes données ?", "How do I keep my data?"),
                (
                    "La page « Sauvegarde » des réglages enregistre tout dans un fichier à restaurer plus tard. Ce fichier n'est pas chiffré.",
                    "The “Backup” page of the settings saves everything to a file you can restore later. That file is not encrypted.",
                ),
            ),
            (
                ("Comment supprimer un élément ?", "How do I delete something?"),
                (
                    "Faites-le glisser sur le côté. « Annuler » le fait revenir.",
                    "Swipe it sideways. “Undo” brings it back.",
                ),
            ),
            (
                ("Faut-il un compte ?", "Do I need an account?"),
                ("Non. Aucune application n'en demande.", "No. None of the apps asks for one."),
            ),
            (
                ("Comment mettre à jour ?", "How do I update?"),
                (
                    "Depuis Librairy, ou depuis la page « Mise à jour » de chaque application. Vos réglages restent.",
                    "From Librairy, or from the “Update” page of each app. Your settings are kept.",
                ),
            ),
            (
                ("Puis-je ajouter une appli d'ailleurs ?", 'Can I add an app from elsewhere?'),
                ("Oui, dans l'onglet Découvrir de Librairy. Vérifiez qui publie le projet avant de l'installer.", 'Yes, in the Discover tab of Librairy. Check who publishes the project before you install it.'),
            ),
        ],
    ),
    (
        "problem",
        ("Un problème ?", "A problem?"),
        [
            (
                ("Signaler un bug", "Report a bug"),
                (
                    f'Ouvrez un <a href="https://github.com/{REPO}/issues" target="_blank" rel="noopener">'
                    "ticket sur GitHub</a> avec votre système, la version et ce que vous faisiez.",
                    f'Open an <a href="https://github.com/{REPO}/issues" target="_blank" rel="noopener">'
                    "issue on GitHub</a> with your system, the version and what you were doing.",
                ),
            ),
        ],
    ),
]

LEGAL = [
    (
        "publisher",
        ("Éditeur du site", "Publisher"),
        [(f"Site personnel et non commercial édité par {AUTHOR}.", f"Personal, non-commercial site published by {AUTHOR}.")],
    ),
    (
        "hosting",
        ("Hébergement", "Hosting"),
        [
            (
                "GitHub Pages, GitHub Inc., 88 Colin P Kelly Jr Street, San Francisco, CA 94107, États-Unis.",
                "GitHub Pages, GitHub Inc., 88 Colin P Kelly Jr Street, San Francisco, CA 94107, United States.",
            )
        ],
    ),
    (
        "data",
        ("Données et cookies", "Data and cookies"),
        [
            (
                "Ce site ne dépose aucun cookie et ne contient aucune mesure d'audience. Vos préférences "
                "(langue, thème, couleur) restent dans votre navigateur.",
                "This site sets no cookie and has no analytics. Your preferences (language, theme, colour) stay "
                "in your browser.",
            ),
            (
                "GitHub, qui héberge le site et les fichiers, reçoit votre adresse IP. Certaines pages "
                "interrogent l'API de GitHub. Le bouton « Traduire », quand vous l'utilisez, envoie le texte "
                "à Google Traduction. La page de description charge la bibliothèque marked depuis cdnjs.",
                "GitHub, which hosts the site and the files, receives your IP address. Some pages query the "
                "GitHub API. The “Translate” button, when you use it, sends the text to Google Translate. The "
                "description page loads the marked library from cdnjs.",
            ),
            (
                "Les applications demandent à GitHub s'il existe une nouvelle version. La page qui suit un trajet "
                "partagé par Map charge la carte depuis unpkg et OpenFreeMap, et passe par le serveur public PeerJS "
                "pour relier directement les deux appareils.",
                "The apps ask GitHub whether there is a new version. The page that follows a trip shared from Map "
                "loads the map from unpkg and OpenFreeMap, and uses the public PeerJS server to link the two "
                "devices directly.",
            ),
            ("Dans Librairy, l'onglet Découvrir envoie votre recherche à GitHub, GitLab, Codeberg ou F-Droid.", 'In Librairy, the Discover tab sends your search to GitHub, GitLab, Codeberg or F-Droid.'),
        ],
    ),
    (
        "apps",
        ("Les applications", "The apps"),
        [
            (
                "Les applications n'ont ni publicité ni mesure d'audience. La météo et Map envoient la "
                "position ou le lieu cherché aux services qui répondent (par exemple Open-Meteo, l'IGN ou "
                "FOSSGIS), la calculatrice demande les taux de change à Frankfurter, et le dictaphone "
                "télécharge ses modèles de transcription.",
                "The apps have no ads and no analytics. Weather and Map send your position or the place you "
                "search to the services that answer (for example Open-Meteo, IGN or FOSSGIS), the calculator "
                "asks Frankfurter for exchange rates, and the recorder downloads its transcription models.",
            ),
            ('Pour les bornes de recharge, Map interroge la liste nationale sur data.gouv.fr.', 'For electric chargers, Map queries the national list on data.gouv.fr.'),
        ],
    ),
    (
        "license",
        ("Licence et crédits", "Licence and credits"),
        [
            (
                f'Le code est publié sous <a href="https://github.com/{REPO}/blob/main/LICENSE" target="_blank" '
                'rel="noopener">GPL-3.0</a> ; les crédits sont dans '
                f'<a href="https://github.com/{REPO}/blob/main/NOTICE.md" target="_blank" rel="noopener">NOTICE.md</a>. '
                "Ce projet n'est lié ni à Nothing Technology, ni à Google.",
                f'The code is released under <a href="https://github.com/{REPO}/blob/main/LICENSE" target="_blank" '
                'rel="noopener">GPL-3.0</a>; credits are in '
                f'<a href="https://github.com/{REPO}/blob/main/NOTICE.md" target="_blank" rel="noopener">NOTICE.md</a>. '
                "This project is not affiliated with Nothing Technology or Google.",
            )
        ],
    ),
    (
        "liability",
        ("Responsabilité", "Liability"),
        [
            (
                "Les applications sont fournies sans aucune garantie.",
                "The apps are provided with no warranty.",
            )
        ],
    ),
]
