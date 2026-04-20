#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
GRADLEW="$ROOT_DIR/gradlew"

echo "==> Checking Java"
if command -v java >/dev/null 2>&1; then
  java -version
else
  echo "Java not found on PATH."
  exit 1
fi

echo
echo "==> Checking Gradle wrapper"
if [ ! -f "$GRADLEW" ]; then
  echo "gradlew not found in project root."
  exit 1
fi

if [ ! -x "$GRADLEW" ]; then
  chmod +x "$GRADLEW"
fi

"$GRADLEW" --version

echo
echo "==> Android SDK note"
if [ -f "$ROOT_DIR/local.properties" ] && rg '^sdk.dir=' "$ROOT_DIR/local.properties" >/dev/null 2>&1; then
  echo "local.properties contains sdk.dir"
else
  echo "local.properties with sdk.dir is missing."
  echo "Open the project in Android Studio once to generate it automatically."
fi
