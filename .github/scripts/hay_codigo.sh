#!/usr/bin/env bash
# Tells the CI jobs whether there is code to check, and FAILS when the tree is half
# there: a package.json without its lockfile, or an android/ folder without its
# Gradle wrapper, would otherwise turn the gates off silently.
#
# Writes js=true|false and android=true|false to $GITHUB_OUTPUT (or stdout).
# Usage: bash .github/scripts/hay_codigo.sh   (from the repository root)
set -euo pipefail

salida="${GITHUB_OUTPUT:-/dev/stdout}"
js=false
android=false

if [ -f package.json ] || [ -f package-lock.json ]; then
  if [ ! -f package.json ] || [ ! -f package-lock.json ]; then
    echo "::error::package.json and package-lock.json must exist together"
    exit 1
  fi
  js=true
fi

if [ -e android ]; then
  if [ ! -f android/gradlew ] || [ ! -f android/gradle/wrapper/gradle-wrapper.properties ]; then
    echo "::error::android/ exists without its Gradle wrapper"
    exit 1
  fi
  # The Android project includes Capacitor from node_modules
  if [ "$js" != true ]; then
    echo "::error::android/ needs package.json and package-lock.json (Capacitor comes from npm)"
    exit 1
  fi
  android=true
fi

[ "$js" = true ] || echo "No package.json yet: the JavaScript checks have nothing to check"
[ "$android" = true ] || echo "No android/ project yet: the Android checks have nothing to check"
printf 'js=%s\nandroid=%s\n' "$js" "$android" >> "$salida"
