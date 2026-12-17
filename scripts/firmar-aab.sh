#!/usr/bin/env bash
# Builds the release bundle (.aab) for Google Play, signed with the upload key.
#
# The key stays outside the repository (by default in the material folder) and
# its passwords are asked here, without echo: they live only in this shell and in
# the environment of the one Gradle process that signs. Nothing is written to a
# file. Play App Signing re-signs the bundle with the app key that Google keeps.
#
#   scripts/firmar-aab.sh            # the key in its usual place
#   CG_UPLOAD_KEYSTORE=/path/to/upload-keystore.jks scripts/firmar-aab.sh
set -euo pipefail

raiz="$(cd "$(dirname "$0")/.." && pwd)"
almacen="${CG_UPLOAD_KEYSTORE:-$HOME/Documents/ComebackGolf-material/android/upload-keystore.jks}"
alias_de_la_clave="${CG_UPLOAD_KEY_ALIAS:-upload}"
export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@21}"
keytool="$JAVA_HOME/bin/keytool"
jarsigner="$JAVA_HOME/bin/jarsigner"

if [[ ! -f "$almacen" ]]; then
  echo "No upload key at $almacen" >&2
  exit 1
fi
# Absolute: Gradle would resolve a relative path against android/app
almacen="$(cd "$(dirname "$almacen")" && pwd)/$(basename "$almacen")"
if [[ ! -x "$keytool" || ! -x "$jarsigner" ]]; then
  echo "No Java 21 at $JAVA_HOME (brew install openjdk@21)" >&2
  exit 1
fi

# IFS= keeps leading and trailing spaces: a password may have them
IFS= read -r -s -p "Upload keystore password: " clave
echo
# A PKCS12 keystore (keytool's default) has one password for both; an old JKS
# one may have another for the key
IFS= read -r -s -p "Key password (Enter if it is the same): " clave_de_la_clave
echo
if [[ -z "$clave" ]]; then
  echo "Empty password" >&2
  exit 1
fi
clave_de_la_clave="${clave_de_la_clave:-$clave}"

# The certificate of the upload key: the one the bundle has to carry. keytool
# takes the password from its environment, not from its arguments (ps shows those)
if ! listado="$(
  CG_CLAVE="$clave" "$keytool" -list -v -keystore "$almacen" -alias "$alias_de_la_clave" \
    -storepass:env CG_CLAVE 2>/dev/null
)"; then
  echo "Could not read the upload key (wrong password or alias?)" >&2
  exit 1
fi
huella_de_la_clave="$(awk -F': ' '/SHA256:/ {print $2; exit}' <<<"$listado")"
if [[ -z "$huella_de_la_clave" ]]; then
  echo "No SHA-256 fingerprint in the upload key" >&2
  exit 1
fi

cd "$raiz"
npx --no-install cap sync android
(
  cd android
  CG_UPLOAD_KEYSTORE="$almacen" \
    CG_UPLOAD_STORE_PASSWORD="$clave" \
    CG_UPLOAD_KEY_ALIAS="$alias_de_la_clave" \
    CG_UPLOAD_KEY_PASSWORD="$clave_de_la_clave" \
    ./gradlew --no-daemon clean bundleRelease
)
unset clave clave_de_la_clave

aab="$raiz/android/app/build/outputs/bundle/release/app-release.aab"
# jarsigner catches a tampered bundle; it also passes an unsigned one, so the
# real check is the next one: the bundle carries the upload certificate
if ! "$jarsigner" -verify "$aab" >/dev/null; then
  echo "The bundle does not verify: $aab" >&2
  exit 1
fi
huella_del_aab="$(
  "$keytool" -printcert -jarfile "$aab" | awk -F': ' '/SHA256:/ {print $2; exit}'
)"
if [[ "$huella_del_aab" != "$huella_de_la_clave" ]]; then
  echo "The bundle is not signed with the upload key" >&2
  exit 1
fi

# R8's mapping: the bundle already carries it (BUNDLE-METADATA) and Play uses it on
# its own; this copy, next to the bundle, is a backup to keep with it
mapping="$raiz/android/app/build/outputs/mapping/release/mapping.txt"
if [[ ! -f "$mapping" ]]; then
  echo "No R8 mapping at $mapping" >&2
  exit 1
fi
version_name="$(awk -F'"' '/versionName/ {print $2; exit}' "$raiz/android/app/build.gradle")"
version_code="$(awk '/versionCode/ {print $2; exit}' "$raiz/android/app/build.gradle")"
copia_del_mapping="$(dirname "$aab")/ComebackGolf-android-${version_name}-${version_code}-mapping.txt"
cp "$mapping" "$copia_del_mapping"

echo "Signed with the upload key: $aab"
echo "Upload certificate SHA-256: $huella_de_la_clave"
echo "R8 mapping (backup; the bundle carries it): $copia_del_mapping"
