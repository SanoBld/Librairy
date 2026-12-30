# Le thème Nothing

Valeurs suivies par `core/design/.../ui/theme/NothingStyle.kt`, et idées pour chaque application.

Cotes, durées et couleurs d'interface sont des **estimations**, faites à partir de textes publiés : aucune n'a été mesurée sur un appareil. À ajuster à l'œil. Ce thème s'inspire du langage de Nothing sans reprendre ses icônes, son logo ni ses polices.

## Polices

- **Librairy Dot** (la police à points de la suite, `tools/dotfont.py`) pour les grands chiffres, **Geist** pour le texte, **Geist Mono** pour les étiquettes et les valeurs. Geist est sous licence OFL.
- Une seule grille pour les points, dans toutes les applications : 5 × 7, points d'un diamètre de 0,8 pas, donc un vide visible entre deux points. L'horloge, qui dessine ses chiffres pour les animer, suit la même.
- Sur un téléphone Nothing, l'application essaie de lire la police à points déjà installée dans le système, sans la copier. Celle de la suite prend le relais si elle manque. Pas encore essayé sur un vrai appareil.
- Le réglage « Importer une police à points » laisse choisir un fichier de son appareil.
- Ne jamais ajouter Ndot ni NType 82 au dépôt ou à une application : leur licence les réserve à Nothing.
- Ndot n'a pas `° × ÷ √ π ² ³` et ses chiffres n'ont pas tous la même largeur : écrire les expressions en Geist Mono, et placer chaque chiffre d'une horloge dans une case fixe.
- Pour animer point par point, dessiner une matrice sur un Canvas : une police ne le permet pas.

Les fonds sombres (noir `#000000`, cartes `#1C1C1C`) ont été mesurés sur les captures officielles de Nothing X et Nothing Gallery (30/12/2026). Nothing Weather utilise un noir plus doux (`#1B1B1B`), non repris.

## Le langage Nothing

### Principes
- « Functional aesthetics » : l'esthétique découle de la fonction.
- Monochrome, avec un peu de rouge pour attirer l'attention. Moins de couleurs, donc moins de distraction.
- Minimaliste, mais différent de tout le reste.

### Évolution
| Version | Points utiles |
|---|---|
| OS 1 (2022) | Police à points dans les titres, widgets et l'écran verrouillé ; Roboto ailleurs |
| OS 3 (2024) | Ndot retirée de la plupart de l'interface (réglages compris) au profit d'une police sans empattement ; gardée dans widgets, icônes et horloges. Moteur d'animation à points, montré sur l'écran verrouillé et la météo. Animation de points pour l'empreinte et la charge |
| OS 4 (2025) | Interactions avec poids et élan plus naturels ; retour haptique léger au volume minimum et maximum |
| OS 5 (2026) | Geist, Geist Mono pour certains éléments, matière translucide givrée, couleurs tirées du fond d'écran, contraste plus fort, blanc pur plus fréquent |

### Couleurs publiées
| Couleur | Valeur |
|---|---|
| Noir, blanc | `#000000`, `#FFFFFF` |
| Rouge des widgets Nothing OS | `#D71920` |
| Rouge du site communautaire (theme-color) | `#D71921` |
| N-Red (marque, pas l'OS) | `#C8102E` |
| Gris « Window Grey », « N-Grey » | `#B1B3B3`, `#DCD7D2` |
| N-Blue, N-Yellow | `#002F6C`, `#FFC700` |

Retenir `#D71921` pour l'interface. L'écart avec `#D71920` est invisible.

### Mouvement
- OS 5 : le mouvement suit les gestes et **répond si l'on change de sens en cours de route**. Les animations doivent donc être interruptibles.
- Barre d'état : en mode avion, l'avion monte du bas pendant que les icônes voisines glissent vers la droite.
- Galerie : animation de points quand on maintient un sujet.
- Météo : voir plus bas.
- Un guide tiers populaire interdit ressorts et flou. Il contredit OS 4 et OS 5 sur ces deux points : ne pas le suivre là-dessus.

## Constaté sur des images officielles (30/12/2026)

Images de Nothing OS 5 (lk.nothing.tech/nothing-os) et de la fiche Play de Nothing Weather.

- Un choix retenu est **entouré d'un anneau clair**, sans aplat de couleur ; son nom passe dans une pilule pleine.
- Une liste est **une seule carte** coupée de filets fins.
- Dialogue : « Annuler » en pilule à contour, l'action en pilule pleine, les deux séparées.
- Titres d'écran à empattements (NType 82) dans Weather, Nothing X et Gallery : « Titres en écriture journal » est donc coché d'origine (Besley, libre).
- Cartes aux coins d'environ 16 dp.
- Couleurs du site nothing.tech : rouge `#C8102E`, gris `#B1B3B3`, fonds sombres `#040404` et `#181818`. Dans les applis le rouge est plus vif (environ `#EC232B`) ; le thème garde `#D71921`.
- Polices : Ndot, NType 82 (Nothing, partage interdit dans leurs fichiers) et Lettera (Lineto, payante) ne sont pas intégrées. Les deux premières s'importent dans Apparence.

## Valeurs prêtes à reprendre pour le socle

Les deux points de départ sont les textes officiels et deux systèmes non officiels.

### Couleurs
| Rôle | Sombre | Clair |
|---|---|---|
| Fond | `#000000` | `#F2F2F2` |
| Surface (carte) | `#1C1C1C` | `#FFFFFF` |
| Surface haute (menu, feuille) | `#333333` | `#FFFFFF` |
| Contour discret | `#262626` | `#E2E2E2` |
| Contour visible | `#3A3A3A` | `#C8C8C8` |
| Texte principal | `#FFFFFF` | `#000000` |
| Texte secondaire | `#9E9E9E` | `#616161` |
| Texte désactivé | `#6B6B6B` | `#8C8C8C` |
| Bouton plein / son texte | `#FFFFFF` / `#000000` | `#000000` / `#FFFFFF` |
| Accent / texte dessus | `#D71921` / `#FFFFFF` | `#D71921` / `#FFFFFF` |
| Point éteint | blanc 13 % | noir 10 % |
| Verre givré (fond / bord) | blanc 7 % / blanc 12 % | blanc 66 % / noir 8 % |

- Contraste calculé du rouge : 4,05 sur `#000000`, 3,61 sur `#121212`, 5,18 sur blanc, 4,63 sur `#F2F2F2`. **En sombre, pas de petit texte rouge** : rouge pour un aplat, une icône ou un grand chiffre.
- Le rouge signale un état (en cours, maintenant, erreur, action principale), jamais une décoration. Un seul élément rouge fort par écran.
- Pas d'ombre portée ni de dégradé.

### Typographie
| Rôle | Police | Taille / interligne (sp) | Graisse | Espacement |
|---|---|---|---|---|
| Chiffre héros | à points | 72 à 96 / ×1,0 | 700 | 0 |
| Chiffre moyen | à points | 40 / 44 | idem | 0 |
| Titre d'écran | Geist | 30 / 34 | 400 | -0,6 sp |
| Titre de section | Geist | 17 / 22 | 500 | 0 |
| Corps | Geist | 16 / 22 | 400 | 0 |
| Corps petit | Geist | 14 / 19 | 400 | 0 |
| Étiquette, unité | Geist Mono | 12 / 16 | 500 | +0,8 sp, majuscules |
| Valeur | Geist Mono | 20 / 24 | 400 | 0 |

- Police à points : 36 sp minimum, un seul bloc par écran, jamais pour lire une phrase.
- Chiffres qui défilent : Librairy Dot et Geist Mono sont à chasse fixe, mais pas Ndot ; avec Geist, activer `tnum`. Vérifié dans les fichiers.

### Formes et espaces
| Élément | Valeur |
|---|---|
| Carte | rayon 24 dp, marge interne 20 dp |
| Tuile | rayon 20 dp |
| Feuille du bas, menu | rayon 28 dp, 16 dp |
| Bouton, puce, champ de recherche | entièrement ronds |
| Grille | multiples de 4 dp |
| Marge d'écran / entre blocs | 16 dp / 12 dp |
| Contour | 1 dp |
| Icônes | trait 1,5 dp, 24 dp, sans remplissage |
| Zone tactile minimale | 48 dp |

### Mouvement
| Usage | Valeur |
|---|---|
| Retour d'appui, entrée | 90 ms, `cubic-bezier(0.2, 0, 0, 1)` |
| Retour d'appui, sortie | 180 ms, même courbe |
| Petit changement d'état | 180 ms, même courbe |
| Changement d'écran | 300 ms, même courbe, fondu et translation de 24 dp |
| Élément suivi au doigt | ressort, amortissement 0,9, raideur 500 |
| Apparition d'un motif à points | 450 ms au total, retard proportionnel à la distance au centre, chaque point 120 ms |
| Changement d'un chiffre à points | 160 ms, point par point, sans glissement |

- Reprendre toute animation depuis sa valeur actuelle si l'utilisateur change d'avis.
- Si Android demande de réduire les animations : fondu de 100 ms, points figés.

### Composants
- **Appui** : échelle 0,97 et fond éclairci de 8 %. Pas d'onde Material. Vibration courte sur les touches.
- **Barre d'onglets** : pilule flottante de 64 dp, à 16 dp des bords. OS 5 a une barre flottante avec flou en direct. L'onglet actif est une pilule pleine (blanche en sombre, noire en clair) avec son étiquette ; les autres n'ont que l'icône. Sans flou (avant Android 12), surface haute opaque.
- **Interrupteur** : piste ronde 52 × 32 dp. Éteint : piste `Contour visible`, pastille texte secondaire. Allumé : piste blanche et pastille noire en sombre, l'inverse en clair. Rouge réservé aux alarmes actives si l'on veut un accent.
- **Progression** : barre en segments ou anneau de points, tête de lecture rouge.
- **Chargement** : petite matrice de points qui s'allume en boucle.
- **Matrice décorative** : points au pas de 8 dp, diamètre à 70 % du pas.

### Autres plateformes que le téléphone Android
- Vibration : seulement là où l'appareil la permet, sinon échelle et fond suffisent.
- Souris : au survol, contour discret qui devient contour visible, sans changement d'échelle. Focus clavier : contour de 2 dp, couleur du texte principal.
- Fenêtre large : la pilule d'onglets passe à gauche, à la verticale.
- Flou indisponible : surface haute opaque.

### Personnalisation proposée
Clair, sombre ou système ; accent rouge ou tiré du fond d'écran (l'idée existe dans OS 5) ; points ou police normale pour les grands chiffres. Rien d'autre.

## Fiches par appli

### Météo (modèle réel : Nothing Weather)
Constaté, version 3.0 de mars 2025 :
- température en haut en Ndot ;
- accents rouges sur les données clés (lever et coucher du soleil, humidité, qualité de l'air) ;
- à l'ouverture, animation de points selon le temps : pluie, soleil, nuages et nuit ont chacun la leur ;
- appui long sur l'icône : on joue avec les points, qui forment le symbole depuis une matrice cachée ;
- page des lieux avec recherche et panneaux (temps et température) ;
- panneaux visibilité, pression, probabilité de pluie sur 10 jours.

Des versions plus récentes existent (3.6.2) ; leur apparence n'a pas été vue. Les icônes météo appartiennent à Nothing : redessiner les nôtres.

Proposé : matrice d'environ 25 × 25 points en tête. Pluie : colonnes qui tombent. Soleil : disque qui pulse. Nuages : dérive lente. Nuit : croissant et points qui scintillent.

### Dictaphone (modèle réel : Nothing Recorder)
Constaté : aspect de bande magnétique, proche de l'écran de l'OP-1 et du mode « Tape » de l'OB-4 de Teenage Engineering ; interface à points ; modes voix et environnement, AAC jusqu'à 256 kbit/s ; pas de transcription à l'époque.

Proposé : durée en chiffres à points ; deux bobines dont la vitesse suit l'enregistrement, qu'on peut tourner du doigt pour naviguer ; forme d'onde en colonnes de points, colonne courante en rouge ; grand bouton rouge rond qui devient carré.

### Horloge (interprétation)
Constaté : widgets officiels d'horloge analogique suisse avec date et d'horloge numérique à deux lignes en police à points. OS 5 ajoute deux cadrans : Gooey, aux formes fluides, et Micrographics, d'inspiration mécanique, avec date, heure, météo et prochains rendez-vous.

Proposé :
- **Horloge** : heures et minutes sur deux lignes en points ; villes en liste, heure en Geist Mono, décalage en étiquette.
- **Alarme** : liste plate, heure en points 40 sp, interrupteur du thème.
- **Minuteur** : anneau de 60 points qui s'éteignent un à un, dernier point allumé en rouge.
- **Chronomètre** : grands chiffres, centièmes plus petits en Geist Mono, tours en tableau.

### Calculatrice (interprétation)
Aucun modèle officiel. Proposé :
- expression en Geist Mono 28 sp, texte secondaire ; résultat à points, réduit jusqu'à 36 sp, puis Geist Mono ;
- touches rondes : chiffres sur surface, opérateurs à contour, **seul `=` est rouge** ;
- appui : échelle 0,97 et vibration courte ; à `=`, le résultat se forme point par point ;
- paysage : fonctions scientifiques en touches plus petites.

### Traduction (si retenue)
Aucun modèle officiel trouvé. Geist pour les textes, points seulement pour l'état d'écoute.

### Logos Une même grille de points pour toute la suite, symbole blanc sur noir (et inverse), un seul point rouge. Aucun logo ni icône de Nothing.
