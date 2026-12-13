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

# Crée une clé de signature personnelle (keystore PKCS12) avec keytool, sous Windows,
# puis prépare la valeur base64 à coller dans le secret GitHub SIGNING_KEYSTORE_BASE64.
#
# Usage (PowerShell) : .\outils\creer-cle.ps1 [-Fichier sfx-ambiance.jks] [-Alias sfx-ambiance]
# Prérequis : un JDK (Java 17 ou plus récent), qui fournit keytool.
param(
    [string]$Fichier = "sfx-ambiance.jks",
    [string]$Alias = "sfx-ambiance"
)
$ErrorActionPreference = "Stop"

if (-not (Get-Command keytool -ErrorAction SilentlyContinue)) {
    Write-Host "keytool introuvable : installez un JDK (Java 17 ou plus récent) et ajoutez son dossier bin au PATH."
    exit 1
}
if (Test-Path $Fichier) {
    Write-Host "« $Fichier » existe déjà : je ne l'écrase pas."
    exit 1
}

Write-Host @"
ATTENTION : un APK signé avec une NOUVELLE clé ne s'installe pas par-dessus
une version signée avec une autre clé. Il faudrait désinstaller l'application,
et ses dossiers et boutons seraient perdus.
Si vous avez déjà une clé, gardez-la et n'en créez pas de nouvelle.

"@
$rep = Read-Host "Créer une nouvelle clé ? (o/N)"
if ($rep -notmatch '^(o|oui)$') { Write-Host "Annulé."; exit 0 }

$cn = Read-Host "Nom inscrit dans le certificat [SFX Ambiance usage prive]"
if ([string]::IsNullOrWhiteSpace($cn)) { $cn = "SFX Ambiance usage prive" }

# keytool demande lui-même le mot de passe (6 caractères minimum), sans l'afficher.
& keytool -genkeypair -v -keystore $Fichier -storetype PKCS12 -alias $Alias `
    -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=$cn"
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

$b64 = "$Fichier.base64.txt"
[Convert]::ToBase64String([IO.File]::ReadAllBytes((Resolve-Path $Fichier))) | Set-Content -NoNewline $b64

Write-Host @"

Clé créée : $Fichier (alias « $Alias »).
Gardez une copie de ce fichier et de son mot de passe en lieu sûr :
sans eux, aucune mise à jour ne pourra s'installer par-dessus.

Secrets à créer sur GitHub (Settings → Secrets and variables → Actions) :
  SIGNING_KEYSTORE_BASE64 = contenu de $b64
  SIGNING_STORE_PASSWORD  = le mot de passe saisi
  SIGNING_KEY_PASSWORD    = le même mot de passe
  SIGNING_KEY_ALIAS       = $Alias

Supprimez ensuite $b64 : c'est une copie de votre clé.
Ne mettez jamais le fichier .jks dans le dépôt (le .gitignore l'exclut).
"@
