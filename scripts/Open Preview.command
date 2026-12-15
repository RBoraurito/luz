#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
url='http://127.0.0.1:8765/'
if ! curl -fs --max-time 2 "$url" | grep -q 'Luz · Prueba local'; then
    echo "Starting the local Luz preview…"
    scripts/preview.sh &
    pid=$!
    for ((n=0;n<180;n++)); do
        if curl -fs --max-time 2 "$url" | grep -q 'Luz · Prueba local'; then break; fi
        kill -0 "$pid" || exit 1
        sleep 1
    done
fi
if ! curl -fs --max-time 2 "$url" | grep -q 'Luz · Prueba local'; then
    echo "The preview did not start. Check the compiler output above."
    exit 1
fi
open -a "Google Chrome" "$url" || open "$url"
if [[ -n "${pid:-}" ]]; then
    echo "Keep this window open. Press Control + C to stop the server."
    wait "$pid"
fi
