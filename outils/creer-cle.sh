#!/usr/bin/env bash
# SFX Ambiance — sons d'ambiance pour Android
# Copyright (C) 2026 TheZuzul
#
# Ce programme est un logiciel libre : vous pouvez le redistribuer et/ou le
# modifier selon les termes de la Licence publique générale GNU (GNU GPL),
# publiée par la Free Software Foundation, soit la version 3 de la licence,
# soit (à votre choix) toute version ultérieure.
#
# Ce programme est distribué dans l'espoir qu'il sera utile, mais SANS AUCUNE
# GARANTIE, sans même la garantie implicite de QUALITÉ MARCHANDE ou
# d'ADÉQUATION À UN USAGE PARTICULIER. Voir le fichier LICENSE (texte officiel
# en anglais) ou <https://www.gnu.org/licenses/>.
#
# SPDX-License-Identifier: GPL-3.0-or-later
# Crée une clé de signature personnelle (keystore PKCS12) avec keytool,
# puis prépare la valeur base64 à coller dans le secret GitHub SIGNING_KEYSTORE_BASE64.
#
# Usage : ./outils/creer-cle.sh [fichier.jks] [alias]
#   par défaut : sfx-ambiance.jks, alias « sfx-ambiance »
# Prérequis : un JDK (Java 17 ou plus récent), qui fournit keytool.
set -euo pipefail

FICHIER="${1:-sfx-ambiance.jks}"
ALIAS="${2:-sfx-ambiance}"

command -v keytool >/dev/null 2>&1 || { echo "keytool introuvable : installez un JDK (Java 17 ou plus récent)."; exit 1; }
if [ -e "$FICHIER" ]; then
  echo "« $FICHIER » existe déjà : je ne l'écrase pas."
  exit 1
fi

cat <<'EOF'
ATTENTION : un APK signé avec une NOUVELLE clé ne s'installe pas par-dessus
une version signée avec une autre clé. Il faudrait désinstaller l'application,
et ses dossiers et boutons seraient perdus.
Si vous avez déjà une clé, gardez-la et n'en créez pas de nouvelle.

EOF
read -r -p "Créer une nouvelle clé ? (o/N) " rep
case "$rep" in o|O|oui|Oui|OUI) ;; *) echo "Annulé."; exit 0 ;; esac

read -r -p "Nom inscrit dans le certificat [SFX Ambiance usage prive] : " CN
CN="${CN:-SFX Ambiance usage prive}"

# keytool demande lui-même le mot de passe (6 caractères minimum), sans l'afficher.
keytool -genkeypair -v \
  -keystore "$FICHIER" -storetype PKCS12 \
  -alias "$ALIAS" -keyalg RSA -keysize 4096 -validity 10000 \
  -dname "CN=$CN"

B64="$FICHIER.base64.txt"
base64 < "$FICHIER" | tr -d '\n' > "$B64"

cat <<EOF

Clé créée : $FICHIER (alias « $ALIAS »).
Gardez une copie de ce fichier et de son mot de passe en lieu sûr :
sans eux, aucune mise à jour ne pourra s'installer par-dessus.

Secrets à créer sur GitHub (Settings → Secrets and variables → Actions) :
  SIGNING_KEYSTORE_BASE64 = contenu de $B64
  SIGNING_STORE_PASSWORD  = le mot de passe saisi
  SIGNING_KEY_PASSWORD    = le même mot de passe
  SIGNING_KEY_ALIAS       = $ALIAS

Avec l'outil gh (facultatif) :
  gh secret set SIGNING_KEYSTORE_BASE64 < "$B64"
  gh secret set SIGNING_KEY_ALIAS --body "$ALIAS"
  gh secret set SIGNING_STORE_PASSWORD
  gh secret set SIGNING_KEY_PASSWORD

Supprimez ensuite $B64 : c'est une copie de votre clé.
Ne mettez jamais le fichier .jks dans le dépôt (le .gitignore l'exclut).
EOF
