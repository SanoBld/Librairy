# Map

Carte (plan, satellite, transports, vélo) avec commerces et bâtiments en relief, recherche, lieux autour, fiches,
prix du carburant, itinéraires (voiture, vélo, à pied, transports en commun), guidage vocal, limite de vitesse,
favoris, place de la voiture, simulation et Android Auto. Material You seulement. Vue inclinée en guidage, météo, avis, et zones de danger
(France) : jamais la position d'un radar (article R. 413-15 du code de la route), seulement des tronçons d'au
moins 600 m en ville, 2 km hors ville et 4 km sur autoroute, construits à partir de la liste publique des radars
fixes (`files/dangers.csv`, édition 12/2025, à rafraîchir chaque année).

## Android Auto

L'application suit la bibliothèque Android for Cars (catégorie navigation). Une voiture n'affiche une telle
application que si elle est installée depuis Google Play (un test interne privé suffit) : l'option « sources
inconnues » d'Android Auto ne s'applique pas à ces applications
([documentation](https://developer.android.com/training/cars/testing)). Sur un ordinateur, le « Desktop Head Unit »
de Google l'affiche quel que soit le mode d'installation.

Pour publier sur Play, il faudra une vraie clé de signature (pas `debug.keystore`).

## Services

Tous gratuits et sans clé. Le serveur Valhalla de FOSSGIS est prévu pour un usage modéré : avant une diffusion
large, prévenir ses responsables ou héberger le sien. Il reçoit l'en-tête `X-Client-Id: librairy-gps`, et l'appli
ne lui envoie pas plus d'une requête par seconde.

## Limites

- Horaires, téléphone et photo de rue dépendent de ce que contiennent OpenStreetMap et Panoramax.
- MET Norway demande un User-Agent identifiable et un cache ; les avis Mangrove sont encore peu nombreux.
- Transitous est réservé aux projets libres et non commerciaux ; prévenir l'équipe avant une diffusion large.
- Vue satellite détaillée en France seulement. Les noms de commerces se cherchent à quelques kilomètres autour.
- Pas de trafic en temps réel, pas de cartes ni d'itinéraires hors ligne (les zones déjà vues restent en cache).
- La recherche d'adresses précises ne couvre que la France ; ailleurs, les villes.
- Sur ordinateur, pas de position : préparation de trajets et simulation.
