#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

echo "==> AndroidNightlifeApp setup"
echo "Detected OS: $(uname -s)"

case "$(uname -s)" in
  Darwin)
    bash "$ROOT_DIR/scripts/setup-macos.sh"
    ;;
  Linux)
    bash "$ROOT_DIR/scripts/setup-linux.sh"
    ;;
  *)
    echo "Unsupported OS: $(uname -s)"
    echo "This setup script currently supports macOS and Linux only."
    exit 1
    ;;
esac

echo
echo "==> Running environment verification"
bash "$ROOT_DIR/scripts/verify-env.sh"
