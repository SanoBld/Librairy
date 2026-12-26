# Publier une version

Toutes les applications sortent ensemble, avec un seul numéro, à partir de `1.0.0`.

## Une seule fois : la clé de signature

Android n'accepte une mise à jour que si elle est signée avec la même clé que l'application installée. La clé
`debug.keystore` du dépôt est publique : n'importe qui pourrait s'en servir pour fabriquer une fausse mise à jour.
Les versions publiées sont donc signées avec une clé privée, que seul le propriétaire du dépôt détient.

1. Créer la clé. `keytool` est fourni avec Java (et avec Android Studio, dans son dossier `jbr/bin`) :

   ```sh
   keytool -genkeypair -keystore librairy.keystore -storetype PKCS12 -alias librairy -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Librairy"
   ```

   Il demande un mot de passe.

2. La transformer en texte.

   Windows (PowerShell) : `[Convert]::ToBase64String([IO.File]::ReadAllBytes("$PWD\librairy.keystore")) | Set-Clipboard`

   Linux et macOS : `base64 < librairy.keystore | tr -d '\n'`

3. Sur GitHub, dans **Settings › Secrets and variables › Actions › New repository secret**, ajouter :
   - `SIGNING_KEYSTORE` : le texte de l'étape 2 ;
   - `SIGNING_PASSWORD` : le mot de passe de l'étape 1.

4. **Garder `librairy.keystore` et son mot de passe en lieu sûr, hors du dépôt.** Sans eux, plus aucune mise à jour
   n'est possible pour les applications déjà installées.

Les APK d'essai installés avant la première version sont signés avec la clé publique : les désinstaller avant
d'installer la version publiée.

## À chaque version

1. Dans `CHANGELOG.md`, remplacer « ## Prochaine version » par le numéro, par exemple `## v1.0.0`
   (`## v1.1.0-beta` pour une pré-version).
2. Pousser sur `main`, ou fusionner la demande qui contient ce changement.

Le workflow « Release suite » (onglet **Actions**) teste, compile les cinq systèmes, puis crée l'étiquette et la
version GitHub avec les notes et les fichiers. Compter environ une heure. Si une étape échoue, rien n'est publié :
relancer avec **Re-run failed jobs**.

Une version déjà publiée n'est jamais republiée. Pour préparer la suivante, ajouter une nouvelle section
« ## Prochaine version » au-dessus.

## Autres façons

- Pousser une étiquette : `git tag v1.0.0 && git push origin v1.0.0`.
- Onglet **Actions › Release suite › Run workflow**, en tapant le numéro.

Dans les deux cas, les notes viennent de la section de `CHANGELOG.md` qui porte le même numéro.

## Ce que ça coûte

Rien. La clé se crée soi-même, le dépôt est public (les machines standard de GitHub Actions y sont gratuites), les
versions et le site sont hébergés par GitHub, et aucun compte Apple ou Microsoft n'est nécessaire (les fichiers
iPhone et Windows ne sont pas signés).

À prévoir : Google impose peu à peu une [vérification des développeurs Android](https://developer.android.com/developer-verification)
(généralisée à partir de 2027). Sans elle, installer un APK demandera d'activer une « procédure avancée » sur le
téléphone. Le compte complet coûte 25 $ ; le compte à diffusion limitée est gratuit mais limité à quelques appareils.
