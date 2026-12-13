# SFX Ambiance — guide technique

Présentation et mode d'emploi de l'application : voir [README.md](README.md). Ce guide détaille la construction, la signature et la publication.

Licence : GNU GPL v3 ou ultérieure, voir [LICENSE](LICENSE). Tout nouveau fichier source doit reprendre l'en-tête de licence des fichiers existants (ligne `SPDX-License-Identifier: GPL-3.0-or-later`).

Application Android en Java pur, sans aucune bibliothèque externe. Android 8.0 ou plus récent.

## Fonctionnement
- Les dossiers s'affichent en longues bandes horizontales repliables, avec leurs boutons en grille dessous.
- Appui court sur un bouton : jouer / arrêter. Appui long : propriétés. Glissière sous chaque bouton : volume propre à ce son.
- Appui court sur un dossier : replier / déplier. Appui long : propriétés (nom, couleurs, boutons en largeur, ajouter un bouton, dupliquer, monter / descendre, supprimer).
- « Tout arrêter » coupe tous les sons (avec leur fondu de sortie s'il est réglé) et replie tous les dossiers.
- Propriétés d'un bouton :
  - nom, couleurs (reprises du dossier par défaut), largeur en cases ;
  - son : fichier du téléphone ou lien web direct en https ;
  - volume ;
  - boucle, ou répétition toutes les 5 s à 30 min, avec aléatoire ± 5 à 50 % (nécessite la répétition) ;
  - fondu : aucun, en introduction, en sortie, ou les deux, sur 1 à 3 s.
- Un bouton en répétition aléatoire active est mis en surbrillance renforcée : fond éclairci, bordure épaisse, anneau intérieur et symbole ≈.
- Les sons ne demandent jamais le « focus audio » : Spotify, Deezer, etc. continuent sans être coupés ni baissés.
- Un service de premier plan (notification « SFX Ambiance », action « Tout arrêter ») garde les sons actifs écran éteint. Il s'arrête de lui-même quand plus aucun son n'est actif.

## Confidentialité
- Aucune donnée collectée, aucune statistique, aucune publicité, aucune bibliothèque tierce.
- Le seul accès à Internet est le téléchargement d'un son quand vous utilisez « Lien web (URL) ». Seul le https est autorisé.
- La sauvegarde automatique dans le cloud Google est désactivée (`allowBackup="false"`) : vos dossiers et sons restent sur le téléphone.

## Déploiement avec GitHub
Le dépôt contient tout le nécessaire : `.github/workflows/build.yml`, `app/build.gradle`, `settings.gradle`, `.gitignore`.

1. **Créer un dépôt privé** sur github.com et y envoyer le contenu de ce dossier, sans le dossier `build/`. Le `.gitignore` exclut automatiquement les APK et les clés.
2. **Ajouter les secrets de signature.** Sans eux, l'APK serait signé avec une clé de débogage et ne s'installerait pas par-dessus votre version actuelle. Ils se règlent dans Settings → Secrets and variables → Actions → New repository secret :

   | Nom du secret | Valeur |
   |---|---|
   | `SIGNING_KEYSTORE_BASE64` | contenu de la clé `.jks` encodé en base64 (voir ci-dessous) |
   | `SIGNING_STORE_PASSWORD` | mot de passe de la clé |
   | `SIGNING_KEY_ALIAS` | alias de la clé (`sfx-ambiance` pour une clé créée par les scripts ci-dessous) |
   | `SIGNING_KEY_PASSWORD` | mot de passe de la clé (le même) |

   Pour encoder une clé existante :
   - Linux / macOS : `base64 -w0 cle.jks` (sur macOS : `base64 -i cle.jks`)
   - Windows (PowerShell) : `[Convert]::ToBase64String([IO.File]::ReadAllBytes("cle.jks"))`

   Ne mettez jamais le fichier `.jks` lui-même dans le dépôt.
3. **Construire.** Chaque envoi déclenche la construction : onglet Actions → dernière exécution → artefact « SFX-Ambiance-apk ».
4. **Publier une version.** Sur la page du dépôt : **Releases → Draft a new release**. Choisissez une étiquette (`1.4`, `v1.4`… le nom est libre), puis **Publish release**. L'APK est construit et joint automatiquement à la Release en une minute environ.
5. **Compléter une Release sans APK.** **Actions → Construire l'APK → Run workflow**, puis indiquez l'étiquette de la Release (par exemple `1.3`) dans le champ « Étiquette d'une Release existante ».

Avant chaque nouvelle version, augmentez `versionCode` et `versionName` dans `app/build.gradle` (et dans `AndroidManifest.xml` et `build.sh` pour la construction manuelle).

## Créer une clé de signature avec keytool
Uniquement si vous n'avez pas encore de clé : un APK signé avec une nouvelle clé ne s'installe pas par-dessus une version signée avec une autre clé. Il faudrait désinstaller l'app, et vos dossiers et boutons seraient perdus.

Prérequis : un JDK (Java 17 ou plus récent), qui fournit `keytool`.

- Linux / macOS : `./outils/creer-cle.sh` (options : `./outils/creer-cle.sh ma-cle.jks mon-alias`)
- Windows : `powershell -ExecutionPolicy Bypass -File outils\creer-cle.ps1`

Le script crée une clé RSA 4096 bits au format PKCS12, valable environ 27 ans. `keytool` demande le mot de passe sans l'afficher. Le script prépare ensuite le fichier base64 et liste les 4 secrets GitHub à créer.

Commande équivalente, à la main :

```
keytool -genkeypair -v -keystore sfx-ambiance.jks -storetype PKCS12 -alias sfx-ambiance -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=SFX Ambiance usage prive"
```

Gardez une copie de la clé et de son mot de passe en lieu sûr : sans eux, aucune mise à jour ne pourra s'installer par-dessus.

## Autres façons de construire
- **Android Studio** : ouvrir le dossier, puis Build → Build APK(s).
- **Ligne de commande** : `build.sh` (aapt2 + javac + d8 + apksigner). Adaptez les chemins des outils en tête du script. La signature utilise les mêmes variables que GitHub : `SIGNING_KEYSTORE_PATH`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`.
