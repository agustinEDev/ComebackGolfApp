#!/usr/bin/env bash
# Fails if signing material was ever committed, in the current tree or in any commit
# of the history: the Android upload or app signing key, its export for Play, Apple
# keys and profiles, or the Google Play service account key. Whoever has them can
# publish updates as Comeback Golf; if one shows up here, rotate it first.
#
# Usage: bash .github/scripts/sin_material_de_firma.sh   (from the root, full history)
set -euo pipefail

PATRON='\.(jks|keystore|p8|p12|pepk|pem|mobileprovision)$|(^|/)(keystore|key|signing)\.properties$|(^|/)[^/]*service[-_]account[^/]*\.json$|(^|/)play[^/]*credentials[^/]*\.json$|(^|/)fastlane/[^/]*\.json$'

encontrados=$( { git ls-files; git log --all --name-only --format=; } | grep -Ei "$PATRON" | sort -u || true)
if [ -n "$encontrados" ]; then
  echo "::error::Signing material is or was tracked by git. Rotate the key, then remove it:"
  echo "$encontrados"
  exit 1
fi
echo "No signing material in the tree or the history"
