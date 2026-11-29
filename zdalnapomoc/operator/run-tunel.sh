#!/bin/bash
# Tunel Cloudflare do aplikacji Zdalna Pomoc (port 8080)
PORT=8080
LOG=/tmp/tunel.log
trap 'kill $PID 2>/dev/null; exit' INT TERM
while true; do
  : > "$LOG"
  cloudflared tunnel --url http://localhost:$PORT --protocol http2 --no-autoupdate > "$LOG" 2>&1 &
  PID=$!
  URL=""
  for i in $(seq 1 30); do
    URL=$(grep -o 'https://[a-z0-9-]*\.trycloudflare\.com' "$LOG" | head -1)
    [ -n "$URL" ] && break
    sleep 1
  done
  echo "$URL" > ~/adres.txt
  echo "=== Adres tunelu: $URL ==="
  wait $PID
  echo "Tunel padł, restart za 3 s…"; sleep 3
done
