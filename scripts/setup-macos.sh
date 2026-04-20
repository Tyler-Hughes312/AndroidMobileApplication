#!/usr/bin/env bash
set -euo pipefail

if ! command -v brew >/dev/null 2>&1; then
  echo "Homebrew is required to install Java automatically."
  echo "Install Homebrew first: https://brew.sh"
  exit 1
fi

if /usr/libexec/java_home -v 17 >/dev/null 2>&1; then
  echo "Java 17 already installed."
else
  echo "Installing Temurin 17 via Homebrew..."
  brew install --cask temurin@17
fi

JAVA_HOME_17="$(/usr/libexec/java_home -v 17)"
ZSHRC_FILE="${HOME}/.zshrc"
JAVA_HOME_LINE='export JAVA_HOME=$(/usr/libexec/java_home -v 17)'
PATH_LINE='export PATH="$JAVA_HOME/bin:$PATH"'

touch "$ZSHRC_FILE"
if ! rg -F "$JAVA_HOME_LINE" "$ZSHRC_FILE" >/dev/null 2>&1; then
  echo "$JAVA_HOME_LINE" >> "$ZSHRC_FILE"
  echo "Added JAVA_HOME to $ZSHRC_FILE"
fi

if ! rg -F "$PATH_LINE" "$ZSHRC_FILE" >/dev/null 2>&1; then
  echo "$PATH_LINE" >> "$ZSHRC_FILE"
  echo "Added JAVA_HOME/bin to PATH in $ZSHRC_FILE"
fi

export JAVA_HOME="$JAVA_HOME_17"
export PATH="$JAVA_HOME/bin:$PATH"

echo "Java configured for current shell:"
java -version
