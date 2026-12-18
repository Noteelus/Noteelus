#!/bin/bash
# Prints the path of a Python interpreter with Pillow (AVIF + WebP) available, creating
# build/site-venv on first use. Usage: PY="$(tools/site/pillow_python.sh)"
set -euo pipefail
cd "$(dirname "$0")/../.."
VENV="build/site-venv"
if ! "$VENV/bin/python" -c "from PIL import features; assert features.check('avif')" >/dev/null 2>&1; then
    python3 -m venv "$VENV" >&2
    "$VENV/bin/pip" install -q --upgrade "pillow>=11.3" >&2
fi
echo "$PWD/$VENV/bin/python"
