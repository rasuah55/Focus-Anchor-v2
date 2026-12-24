#!/usr/bin/env bash
T="$(cd "$(dirname "$0")" && pwd)"; E="$T/../../../../work/env.sh"; [ -f "$E" ] && . "$E"   # this computer's own paths, where it needs any
exec python "$T/putin.py" "$@"
