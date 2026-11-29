#!/usr/bin/env bash
# tel.sh — sterowanie telefonem z aplikacją "Zdalna Pomoc" przez ntfy.sh.
#
# Konfiguracja (kod sesji z aplikacji na telefonie):
#   export TEL_BASE=zp-xxxxxxxxxx     # pole "Temat" z aplikacji (tryb ntfy)
#   export TEL_TOKEN=xxxxxxxx         # pole "Token" z aplikacji
#
# Tryb TUNELU (szybki, bez ntfy i jego limitów): na telefonie w Termuxie uruchom
# ~/run.sh (cloudflared) i ustaw adres, który wypisze:
#   export TEL_URL=https://xxxx.trycloudflare.com
# Wtedy TEL_BASE nie jest potrzebne, a wynik każdego polecenia wraca od razu.
#
# Użycie:
#   ./tel.sh ping
#   ./tel.sh shot [plik.jpg]              # zrzut ekranu -> plik (domyślnie ostatni.jpg)
#   ./tel.sh tap X Y
#   ./tel.sh longpress X Y
#   ./tel.sh swipe X1 Y1 X2 Y2 [DUR_MS]
#   ./tel.sh text "tekst"                 # wpisuje w aktywne pole
#   ./tel.sh enter                        # zatwierdza (np. wyszukiwanie)
#   ./tel.sh key back|home|recents|notifications|quicksettings|lock|power
#   ./tel.sh taptext "Napis"             # znajdź element po tekście i dotknij
#   ./tel.sh launch pakiet_lub_nazwa     # uruchom aplikację
#   ./tel.sh apps                         # lista aplikacji (JSON)
#   ./tel.sh dump                         # widoczne elementy z REALNYMI współrzędnymi (JSON)
#   ./tel.sh done ["tekst"]              # górny pasek "Claude skończył pracować" (znika przy dotknięciu/ruchu)
#   ./tel.sh banner "tekst"             # dowolny górny pasek
#   ./tel.sh show "tekst" [SEKUNDY]      # panel z tekstem na środku (dotknij, by zamknąć)
#   ./tel.sh image URL [SEKUNDY]         # obraz spod URL na środku ekranu
#   ./tel.sh clearoverlay                 # usuń nakładki
#   ./tel.sh raw '{"cmd":"tap","x":1,"y":2}'   # dowolne polecenie (token dodawany automatycznie)
#
# WAŻNE o współrzędnych:
#   dispatchGesture używa RZECZYWISTYCH pikseli ekranu telefonu.
#   Zrzut ekranu jest PRZESKALOWANY (dłuższy bok = 900 px), więc NIE bierz
#   współrzędnych wprost z obrazka. Po realne pozycje elementów użyj `dump`
#   (pola cx, cy, b="left,top,right,bottom") albo `taptext`.

set -u
NTFY="https://ntfy.sh"
TEL_URL="${TEL_URL:-}"; TEL_URL="${TEL_URL%/}"
[ -z "$TEL_URL" ] && : "${TEL_BASE:?Ustaw TEL_BASE (pole Temat z aplikacji) albo TEL_URL (adres tunelu)}"
: "${TEL_TOKEN:?Ustaw TEL_TOKEN (pole Token z aplikacji)}"
OUTDIR="${TEL_OUTDIR:-.}"

# Publikacja polecenia z ponawianiem na limit 429 (współdzielone IP bywa ograniczane).
_pub() {
  local body="$1" i code
  for i in 1 2 3 4 5 6; do
    code=$(curl -s -o /dev/null -w '%{http_code}' -d "$body" "$NTFY/$TEL_BASE-cmd")
    [ "$code" = "200" ] && return 0
    echo "  ntfy $code — czekam ${i}0 s…" >&2
    sleep "${i}0"
  done
  echo "BŁĄD: nie udało się wysłać ($body)" >&2
  return 1
}

# --- tryb tunelu: żądanie HTTP, wynik wraca w odpowiedzi ---
LAST="$(mktemp)"
_http() {
  local i code
  for i in 1 2 3; do
    code=$(curl -s -m 40 -o "$LAST" -w '%{http_code}' -H 'Content-Type: application/json' -d "$1" "$TEL_URL/cmd")
    [ "$code" = "200" ] && return 0
    echo "  tunel $code — ponawiam…" >&2
    sleep 2
  done
  echo "BŁĄD: tunel nie odpowiada ($(head -c 200 "$LAST"))" >&2
  return 1
}
# W trybie ntfy trzeba chwilę poczekać na odpowiedź, w trybie tunelu nie.
_wait() { [ -z "$TEL_URL" ] && sleep "$1"; return 0; }

# Polecenie z automatycznym tokenem. Argument = treść JSON bez tokenu, np. '"cmd":"ping"'
_cmd() {
  if [ -n "$TEL_URL" ]; then _http "{\"token\":\"$TEL_TOKEN\",$1}"; else _pub "{\"token\":\"$TEL_TOKEN\",$1}"; fi
}

# Odczyt ostatnich wyników z tematu -res.
_res() {
  if [ -n "$TEL_URL" ]; then cat "$LAST"; echo; return 0; fi
  curl -fsS "$NTFY/$TEL_BASE-res/json?poll=1&since=${1:-30s}" 2>/dev/null | tail -"${2:-1}"
}

_json_escape() { printf '%s' "$1" | python3 -c 'import json,sys; print(json.dumps(sys.stdin.read()))'; }

_shot() {
  local out="${1:-ostatni.jpg}"
  _cmd '"cmd":"screenshot"' || return 1
  if [ -n "$TEL_URL" ]; then
    python3 -c 'import json,base64,sys; d=json.load(open(sys.argv[1])); open(sys.argv[2],"wb").write(base64.b64decode(d["jpg_b64"]))' "$LAST" "$OUTDIR/$out" \
      && echo "Zapisano: $OUTDIR/$out" || { echo "Brak zrzutu: $(head -c 200 "$LAST")" >&2; return 1; }
    return 0
  fi
  local url="" i
  for i in 1 2 3 4 5; do
    sleep 4
    url=$(curl -fsS "$NTFY/$TEL_BASE-img/json?poll=1&since=40s" 2>/dev/null | tail -1 \
          | grep -o '"url":"[^"]*"' | tail -1 | cut -d'"' -f4)
    [ -n "$url" ] && break
  done
  [ -z "$url" ] && { echo "Brak zrzutu (sprawdź czy sesja aktywna)" >&2; return 1; }
  curl -fsS -o "$OUTDIR/$out" "$url" && echo "Zapisano: $OUTDIR/$out"
}

cmd="${1:-}"; shift || true
case "$cmd" in
  ping)      _cmd '"cmd":"ping"'; _wait 2; _res ;;
  shot)      _shot "${1:-ostatni.jpg}" ;;
  tap)       _cmd "\"cmd\":\"tap\",\"x\":$1,\"y\":$2" ;;
  longpress) _cmd "\"cmd\":\"longpress\",\"x\":$1,\"y\":$2" ;;
  swipe)     _cmd "\"cmd\":\"swipe\",\"x1\":$1,\"y1\":$2,\"x2\":$3,\"y2\":$4,\"dur\":${5:-300}" ;;
  text)      _cmd "\"cmd\":\"text\",\"value\":$(_json_escape "$1")" ; _wait 2; _res ;;
  enter)     _cmd '"cmd":"enter"' ;;
  key)       _cmd "\"cmd\":\"key\",\"value\":\"$1\"" ;;
  taptext)   _cmd "\"cmd\":\"taptext\",\"value\":$(_json_escape "$1")" ; _wait 2; _res ;;
  launch)    _cmd "\"cmd\":\"launch\",\"pkg\":$(_json_escape "$1")" ; _wait 3; _res ;;
  apps)      _cmd '"cmd":"apps"'; _wait 3; _res 30s 2 ;;
  dump)      _cmd '"cmd":"dump"'; _wait 3; _res 30s 2 ;;
  done)      _cmd "\"cmd\":\"done\"$([ -n "${1:-}" ] && printf ',"value":%s' "$(_json_escape "$1")")" ;;
  banner)    _cmd "\"cmd\":\"banner\",\"value\":$(_json_escape "$1")" ;;
  show)      _cmd "\"cmd\":\"show\",\"value\":$(_json_escape "$1")${2:+,\"secs\":$2}" ;;
  image)     _cmd "\"cmd\":\"image\",\"url\":$(_json_escape "$1")${2:+,\"secs\":$2}" ; _wait 3; _res ;;
  clearoverlay) _cmd '"cmd":"clearoverlay"' ;;
  raw)       _cmd "$(printf '%s' "$1" | sed -E 's/^\{//; s/\}$//')" ; _wait 2; _res ;;
  res)       _res "${1:-60s}" "${2:-5}" ;;
  *) grep -E '^#( |$)' "$0" | sed 's/^# \{0,1\}//' ;;
esac
