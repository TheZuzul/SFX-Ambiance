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
# Construction manuelle de l'APK (sans Gradle) : aapt2 + javac + d8 + apksigner.
# Usage : SDKDL=/chemin/outils SIGNING_KEYSTORE_PATH=cle.jks SIGNING_STORE_PASSWORD=... ./build.sh
set -euo pipefail
cd "$(dirname "$0")"
SDKDL="${SDKDL:-/home/claude/sdkdl}"
ANDROID_JAR="$SDKDL/ap/android-34/android.jar"
AAPT2="$SDKDL/tools/build-tools/aapt2"
ZIPALIGN="$SDKDL/tools/build-tools/zipalign"
R8_JAR="$SDKDL/r8repo/r8.jar"
APKSIGNER_JAR="$SDKDL/apksigner.jar"
PKG=fr.prive.ambiance
SRC=app/src/main
OUT=build
rm -rf "$OUT"; mkdir -p "$OUT"/{res,gen,classes,dex}

# Manifest avec package + uses-sdk (le source ne les contient pas, pour Gradle/AGP 8)
sed -e "s#<manifest #<manifest package=\"$PKG\" #" \
    -e "s#<application#<uses-sdk android:minSdkVersion=\"26\" android:targetSdkVersion=\"34\" />\n\n    <application#" \
    "$SRC/AndroidManifest.xml" > "$OUT/AndroidManifest.xml"

"$AAPT2" compile --dir "$SRC/res" -o "$OUT/res/res.zip"
"$AAPT2" link -I "$ANDROID_JAR" --manifest "$OUT/AndroidManifest.xml" \
    -o "$OUT/base.apk" --java "$OUT/gen" --auto-add-overlay \
    --min-sdk-version 26 --target-sdk-version 34 --version-code 5 --version-name 1.3 \
    "$OUT/res/res.zip"

javac -encoding UTF-8 --release 8 -nowarn -Xlint:-options \
    -cp "$ANDROID_JAR" -d "$OUT/classes" \
    $(find "$SRC/java" "$OUT/gen" -name '*.java')

(cd "$OUT/classes" && jar cf ../classes.jar .)
java -cp "$R8_JAR" com.android.tools.r8.D8 --release --min-api 26 \
    --lib "$ANDROID_JAR" --output "$OUT/dex" "$OUT/classes.jar"

cp "$OUT/base.apk" "$OUT/unsigned.apk"
(cd "$OUT/dex" && zip -q -j ../unsigned.apk classes.dex)
"$ZIPALIGN" -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

# Signature : mêmes variables que sur GitHub (voir LISEZMOI.md).
KS="${SIGNING_KEYSTORE_PATH:?Indiquez la clé : SIGNING_KEYSTORE_PATH=/chemin/cle.jks (créez-en une avec outils/creer-cle.sh)}"
: "${SIGNING_STORE_PASSWORD:?Indiquez SIGNING_STORE_PASSWORD}"
ALIAS="${SIGNING_KEY_ALIAS:-sfx-ambiance}"
KEYPASS="${SIGNING_KEY_PASSWORD:-$SIGNING_STORE_PASSWORD}"
java -jar "$APKSIGNER_JAR" sign --ks "$KS" --ks-pass env:SIGNING_STORE_PASSWORD --key-pass pass:"$KEYPASS" \
    --ks-key-alias "$ALIAS" --out "$OUT/SFX Ambiance.apk" "$OUT/aligned.apk"
java -jar "$APKSIGNER_JAR" verify --verbose "$OUT/SFX Ambiance.apk" | head -5
ls -la "$OUT/SFX Ambiance.apk"
