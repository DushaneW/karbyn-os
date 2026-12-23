#!/bin/sh
# Try Karbyn on two emulated phones. See docs/install.
cd "$(dirname "$0")" && exec python3 tools/start.py "$@"
