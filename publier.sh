#!/usr/bin/env bash
# Teste, compile, signe et publie la version de version.properties sur GitHub.
set -euo pipefail
cd "$(dirname "$0")"
version=$(grep '^versionName=' version.properties | cut -d= -f2)
notes="docs/versions/$version.md"
apk="app/build/MiniGolfClub-$version.apk"
test -f "$notes" || { echo "Il manque $notes"; exit 1; }
test -z "$(git status --porcelain)" || { echo "Des changements ne sont pas validés dans Git"; exit 1; }

./gradlew testDebugUnitTest lintDebug assembleRelease --console=plain -q
cp app/build/outputs/apk/release/app-release.apk "$apk" # app-release.apk n'existe que si la clé est présente
git push -u origin main
gh release create "v$version" "$apk" --target "$(git rev-parse HEAD)" --title "MiniGolf Club $version" --notes-file "$notes"
