#!/usr/bin/env bash
# Builds the release bundle (.aab) for Google Play, signed with the upload key.
#
# The key stays outside the repository (by default in the material folder) and
# its password is asked here, without echo: it lives only in this shell and in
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
if [[ ! -x "$keytool" || ! -x "$jarsigner" ]]; then
  echo "No Java 21 at $JAVA_HOME (brew install openjdk@21)" >&2
  exit 1
fi

read -r -s -p "Upload key password: " clave
echo
if [[ -z "$clave" ]]; then
  echo "Empty password" >&2
  exit 1
fi

# The certificate of the upload key: the one the bundle has to carry
huella_de_la_clave="$(
  CG_CLAVE="$clave" "$keytool" -list -v -keystore "$almacen" -alias "$alias_de_la_clave" \
    -storepass:env CG_CLAVE | awk -F': ' '/SHA256:/ {print $2; exit}'
)"
if [[ -z "$huella_de_la_clave" ]]; then
  echo "Could not read the upload key (wrong password or alias?)" >&2
  exit 1
fi

cd "$raiz"
npx cap sync android
(
  cd android
  CG_UPLOAD_KEYSTORE="$almacen" \
    CG_UPLOAD_STORE_PASSWORD="$clave" \
    CG_UPLOAD_KEY_ALIAS="$alias_de_la_clave" \
    CG_UPLOAD_KEY_PASSWORD="$clave" \
    ./gradlew --no-daemon clean bundleRelease
)
unset clave

aab="$raiz/android/app/build/outputs/bundle/release/app-release.aab"
"$jarsigner" -verify "$aab" >/dev/null
huella_del_aab="$(
  "$keytool" -printcert -jarfile "$aab" | awk -F': ' '/SHA256:/ {print $2; exit}'
)"
if [[ "$huella_del_aab" != "$huella_de_la_clave" ]]; then
  echo "The bundle is not signed with the upload key" >&2
  exit 1
fi

echo "Signed with the upload key: $aab"
echo "Upload certificate SHA-256: $huella_de_la_clave"
