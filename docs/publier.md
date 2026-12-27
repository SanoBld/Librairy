# Publier une version

Toutes les applications sortent ensemble, avec un seul numéro, à partir de `1.0.0`.

## À chaque version

Le changelog est en anglais, comme sur LastStats.

1. Dans `CHANGELOG.md`, remplacer « ## Next version » par le numéro, par exemple `## v1.0.0`
   (`## v1.1.0-beta` pour une pré-version).
2. Pousser sur `main`, ou fusionner la demande qui contient ce changement.

Le workflow « Release suite » (onglet **Actions**) teste, compile les cinq systèmes, puis crée l'étiquette et la
version GitHub avec les notes et les fichiers. Compter environ une heure. Si une étape échoue, rien n'est publié :
relancer avec **Re-run failed jobs**.

Une version déjà publiée n'est jamais republiée. Pour préparer la suivante, ajouter une nouvelle section
« ## Next version » au-dessus.

## Ce qui suit la publication

- Le **site** se reconstruit tout seul à la fin du workflow (« Deploy site ») : les téléchargements et la page des
  versions montrent la nouvelle version au bout de quelques minutes. Une pré-version apparaît dans la page des
  versions, mais les boutons de téléchargement gardent la dernière version stable.
- Les **applications** la trouvent à leur ouverture (au plus deux fois par jour) ou avec la recherche dans les
  réglages, et Librairy la propose pour chaque application installée. Les pré-versions ne sont proposées qu'à ceux
  qui les ont demandées.
- Si Android refuse d'installer la première version par-dessus un APK d'essai, désinstaller l'essai une fois.

## Autres façons

- Pousser une étiquette : `git tag v1.0.0 && git push origin v1.0.0`.
- Onglet **Actions › Release suite › Run workflow**, en tapant le numéro.

Dans les deux cas, les notes viennent de la section de `CHANGELOG.md` qui porte le même numéro.

## La signature des APK

Comme sur LastStats, les APK sont signés avec `debug.keystore`, qui est dans le dépôt : il n'y a rien à créer. Cette
clé est publique, elle ne prouve donc pas d'où vient un APK. Ne télécharger les applications que depuis les versions
de ce dépôt.

## Ce que ça coûte

Rien. Le dépôt est public (les machines standard de GitHub Actions y sont gratuites), les
versions et le site sont hébergés par GitHub, et aucun compte Apple ou Microsoft n'est nécessaire (les fichiers
iPhone et Windows ne sont pas signés).

À prévoir : Google impose peu à peu une [vérification des développeurs Android](https://developer.android.com/developer-verification)
(généralisée à partir de 2027). Sans elle, installer un APK demandera d'activer une « procédure avancée » sur le
téléphone. Le compte complet coûte 25 $ ; le compte à diffusion limitée est gratuit mais limité à quelques appareils.
