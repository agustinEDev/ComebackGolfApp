#!/usr/bin/env bash
# Fails if signing material was ever committed, in the current tree or in any commit
# of the history (merge commits included): the Android upload or app signing key,
# its export for Play, Apple keys and profiles, or the Google Play service account
# key, by name or, for the latter, by content. Whoever has them can publish updates
# as Comeback Golf; if one shows up here, rotate it first.
#
# Usage: bash .github/scripts/sin_material_de_firma.sh   (from the root, full history)
set -euo pipefail

PATRON='\.(jks|keystore|p8|p12|pepk|pem|mobileprovision)$|(^|/)(keystore|key|signing)\.properties$|(^|/)[^/]*service[-_]account[^/]*\.json$|(^|/)play[^/]*credentials[^/]*\.json$|(^|/)fastlane/[^/]*\.json$'

# git first, on its own: if it fails, the script fails, never «nothing found»
arbol=$(git ls-files)
historia=$(git log --all -m --name-only --format=)

# grep exits 1 when nothing matches: only that is turned into an empty result
encontrados=$(printf '%s\n%s\n' "$arbol" "$historia" | { grep -Ei "$PATRON" || test $? -eq 1; } | sort -u)

# A service account key downloaded as is has a generated name (api-123-abc.json):
# it is recognised by what it holds
while IFS= read -r json; do
  [ -n "$json" ] || continue
  if grep -q '"type": *"service_account"' "$json" && grep -q '"private_key"' "$json"; then
    encontrados=$(printf '%s\n%s' "$encontrados" "$json")
  fi
done < <(printf '%s\n' "$arbol" | { grep -Ei '\.json$' || test $? -eq 1; })

encontrados=$(printf '%s\n' "$encontrados" | sed '/^$/d')
if [ -n "$encontrados" ]; then
  echo "::error::Signing material is or was tracked by git. Rotate the key, then remove it:"
  echo "$encontrados"
  exit 1
fi
echo "No signing material in the tree or the history"
