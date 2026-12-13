# SFX Ambiance

Une table de bruitage pour Android : de grands boutons qui lancent des sons d'ambiance (pluie, feu de cheminée, taverne, cloches…), rangés dans des dossiers que vous créez vous-même.

Pensée pour l'animation de parties de jeu de rôle, la lecture à voix haute ou l'ambiance d'une pièce. Elle joue **en même temps que votre musique**, sans la couper ni la baisser.

Application privée, non commerciale, hors Play Store. Android 8.0 ou plus récent. Logiciel libre sous licence **GNU GPL v3 ou ultérieure**.

---

## Ce que fait l'application

- **Dossiers.** Longues bandes de couleur, qu'on replie ou déplie d'un appui. Chaque dossier contient autant de boutons que vous voulez.
- **Boutons.** Un appui lance le son, un second appui l'arrête. Plusieurs sons peuvent jouer en même temps, dans des dossiers différents.
- **Volume par bouton.** Une glissière dans chaque bouton règle le volume de ce son seul.
- **Répétition.**
  - en boucle continue ;
  - ou toutes les 5 s, 10 s, 15 s, 30 s, 1, 2, 5, 10, 20 ou 30 min ;
  - avec, en option, un écart aléatoire de ± 5 à 50 % pour que la répétition semble naturelle (un coup de tonnerre, une cloche lointaine…).
- **Fondus.** Montée et/ou baisse progressive du volume sur 1 à 3 s, à l'entrée, à la sortie, ou les deux.
- **Personnalisation.** Nom, couleur du fond et du texte pour chaque dossier et chaque bouton, nombre de boutons par ligne, boutons plus larges.
- **Sons au choix.** Un fichier audio du téléphone (mp3, ogg, wav, m4a…) ou un lien web direct vers un fichier audio.
- **Écran éteint.** Les sons continuent quand l'écran est éteint ou l'application en arrière-plan. Une notification permet de tout arrêter.

## Installer l'application sur le téléphone

1. Téléchargez **`SFX Ambiance.apk`** depuis la page [Releases](../../releases) du dépôt, directement sur le téléphone.
2. Ouvrez le fichier. Android demande d'autoriser l'installation d'applications inconnues pour le navigateur ou le gestionnaire de fichiers : acceptez.
3. Si Play Protect affiche un avertissement (l'application ne vient pas du Play Store), choisissez **Installer quand même**.
4. Au premier lancement, acceptez les notifications : c'est ce qui garde les sons actifs écran éteint.

Les nouvelles versions s'installent par-dessus l'ancienne sans perdre vos dossiers ni vos boutons, tant qu'elles sont signées avec la même clé (voir [LISEZMOI.md](LISEZMOI.md)).

## Utiliser l'application

| Geste | Effet |
|---|---|
| Appui court sur un bouton | jouer / arrêter le son |
| Glissière sous le bouton | volume de ce son |
| Appui long sur un bouton | propriétés : nom, son, volume, répétition, fondu, couleurs, largeur, dupliquer, déplacer, supprimer |
| Appui court sur un dossier | le replier / le déplier |
| Appui long sur un dossier | propriétés : nom, couleurs, boutons par ligne, ajouter un bouton, dupliquer, monter / descendre, supprimer |
| Case « + » dans un dossier | ajouter un bouton |
| « + Dossier » en haut | créer un dossier |
| « ■ Tout arrêter » | couper tous les sons et replier tous les dossiers |
| Appui sur le titre « SFX Ambiance » | aide |

Repères sur les boutons :
- **▶** : en lecture ;
- **⏱** : en attente de la prochaine répétition ;
- **≈** avec une surbrillance renforcée : répétition aléatoire en cours.

**Premiers pas :**
1. Appui long sur « Mon premier dossier » : renommez-le et choisissez sa couleur.
2. Touchez **+** dans le dossier, puis **Fichier du téléphone** : choisissez un son.
3. Cochez **Répétition du son en boucle**, puis **OK**.
4. Touchez le bouton pour lancer le son.

**À savoir :**
- Le volume d'un bouton s'applique à l'intérieur du volume « multimédia » du téléphone : montez ce dernier si tout est trop faible.
- Pour des boucles sans coupure audible, préférez des fichiers **OGG** ou **WAV** : le format MP3 ajoute souvent un court silence en début et en fin de fichier.

## Confidentialité

- Aucune donnée collectée, aucune statistique, aucune publicité, aucune bibliothèque tierce.
- La seule connexion à Internet a lieu quand vous importez un son par **Lien web (URL)**, uniquement en https.
- La sauvegarde automatique dans le cloud est désactivée : vos dossiers et vos sons restent sur le téléphone.

## Contenu du dépôt

| Chemin | Rôle |
|---|---|
| `app/src/main/java/…` | code de l'application (Java, sans bibliothèque externe) |
| `app/src/main/res/` | icône et notification |
| `app/build.gradle`, `settings.gradle`, `build.gradle` | construction avec Gradle / Android Studio |
| `.github/workflows/build.yml` | construction automatique de l'APK sur GitHub |
| `outils/creer-cle.sh`, `outils/creer-cle.ps1` | création d'une clé de signature avec keytool |
| `build.sh` | construction manuelle en ligne de commande |
| [`LISEZMOI.md`](LISEZMOI.md) | guide détaillé : signature, secrets GitHub, publication d'une version |
| [`LICENSE`](LICENSE) | texte officiel de la licence GNU GPL v3 |

## Licence

SFX Ambiance est un logiciel libre, distribué sous la **Licence publique générale GNU, version 3 ou (à votre choix) toute version ultérieure** (`GPL-3.0-or-later`). Le texte officiel, en anglais, figure dans le fichier [LICENSE](LICENSE).

Concrètement :
- vous pouvez utiliser, étudier, modifier et redistribuer le programme ;
- toute version redistribuée, modifiée ou non, doit rester sous la même licence et être accompagnée de son code source ;
- le programme est fourni **sans aucune garantie**.

Chaque fichier source porte l'en-tête `SPDX-License-Identifier: GPL-3.0-or-later`.

Aucun nom d'auteur n'est revendiqué : le projet n'affiche pas de mention de copyright, seulement sa licence libre.

Les sons que vous importez ne font pas partie du logiciel : ils restent soumis à leur propre licence.
