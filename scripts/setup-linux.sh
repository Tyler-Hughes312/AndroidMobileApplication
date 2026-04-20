#!/usr/bin/env bash
set -euo pipefail

if command -v java >/dev/null 2>&1 && java -version 2>&1 | rg 'version "17|version "2[0-9]' >/dev/null 2>&1; then
  echo "Java 17+ already installed."
else
  echo "Java 17+ not detected. Attempting installation..."
  if command -v apt-get >/dev/null 2>&1; then
    sudo apt-get update
    sudo apt-get install -y openjdk-17-jdk
  elif command -v dnf >/dev/null 2>&1; then
    sudo dnf install -y java-17-openjdk-devel
  elif command -v yum >/dev/null 2>&1; then
    sudo yum install -y java-17-openjdk-devel
  elif command -v pacman >/dev/null 2>&1; then
    sudo pacman -Sy --noconfirm jdk17-openjdk
  else
    echo "Could not detect a supported package manager."
    echo "Please install Java 17 manually and rerun this script."
    exit 1
  fi
fi

if command -v javac >/dev/null 2>&1; then
  JAVA_BIN_PATH="$(readlink -f "$(command -v javac)")"
  JAVA_HOME_DIR="$(dirname "$(dirname "$JAVA_BIN_PATH")")"
else
  echo "javac not found after install. Please ensure JDK (not JRE) is installed."
  exit 1
fi

SHELL_RC="${HOME}/.bashrc"
if [ -n "${ZSH_VERSION:-}" ]; then
  SHELL_RC="${HOME}/.zshrc"
elif [ -n "${BASH_VERSION:-}" ]; then
  SHELL_RC="${HOME}/.bashrc"
fi

touch "$SHELL_RC"
JAVA_HOME_LINE="export JAVA_HOME=$JAVA_HOME_DIR"
PATH_LINE='export PATH="$JAVA_HOME/bin:$PATH"'

if ! rg -F "export JAVA_HOME=" "$SHELL_RC" >/dev/null 2>&1; then
  echo "$JAVA_HOME_LINE" >> "$SHELL_RC"
  echo "Added JAVA_HOME to $SHELL_RC"
fi

if ! rg -F "$PATH_LINE" "$SHELL_RC" >/dev/null 2>&1; then
  echo "$PATH_LINE" >> "$SHELL_RC"
  echo "Added JAVA_HOME/bin to PATH in $SHELL_RC"
fi

export JAVA_HOME="$JAVA_HOME_DIR"
export PATH="$JAVA_HOME/bin:$PATH"

echo "Java configured for current shell:"
java -version
