#!/usr/bin/env bash
# TikTok Neo: buduje zmodyfikowaną aplikację TikTok (bez reklam, dodatkowe
# menu w Ustawieniach, własna nazwa i ikona) z TWOJEGO oryginalnego pliku TikToka.
#
# Łatki: HushFeed (https://github.com/SysAdminDoc/HushFeed, GPL-3.0)
# Patcher: Morphe Desktop (https://github.com/MorpheApp/morphe-desktop, GPL-3.0)
#
# Skrypt NIE pobiera samego TikToka: plik .apk/.apkm wskazujesz sam.
set -euo pipefail

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
WORK="$HERE/work"
KEYDIR="${XDG_CONFIG_HOME:-$HOME/.config}/tiktokneo"
KEYSTORE="$KEYDIR/tiktokneo.keystore"
KEYPASS_FILE="$KEYDIR/keystore.pass"
KEY_ALIAS="tiktokneo"
OUT="$HERE/TikTok-Neo.apk"

# Nazwa pod ikoną i obrazek ikony. Pusta wartość = bez zmiany (np. APP_NAME= ./build.sh ...).
APP_NAME="${APP_NAME-TikTok Neo}"
ICON="${ICON-$HERE/neo/icon.png}"

HUSHFEED_REPO="SysAdminDoc/HushFeed"
MORPHE_REPO="MorpheApp/morphe-desktop"
HUSHFEED_TAG="${HUSHFEED_TAG:-latest}"   # np. HUSHFEED_TAG=v0.87.0
MORPHE_TAG="${MORPHE_TAG:-latest}"       # np. MORPHE_TAG=v2.6.3
JAVA="${JAVA:-java}"
PACKAGE="com.zhiliaoapp.musically"

# Łatki w trybie domyślnym ("tylko reklamy"). Wymagane muszą istnieć w paczce.
REQUIRED_PATCHES=("Settings" "Feed filter")
# Dodatkowe łatki od reklam i logowania: dokładane, jeśli są w paczce.
OPTIONAL_PATCHES=("Skip the splash ad" "Hide comment popup ads" "Fix Google login" "Skip passkey sign-in")

red()   { printf '\033[31m%s\033[0m\n' "$*" >&2; }
green() { printf '\033[32m%s\033[0m\n' "$*"; }
info()  { printf '\033[36m==>\033[0m %s\n' "$*"; }
die()   { red "BŁĄD: $*"; exit 1; }

usage() {
  cat <<EOF
Użycie:
  ./build.sh --sprawdz               pobiera narzędzia i pokazuje, którą wersję TikToka pobrać
  ./build.sh [opcje] <tiktok.apk>    buduje TikTok-Neo.apk (przyjmuje też .apkm)

Opcje:
  --pelny      wszystkie domyślne łatki HushFeed (zamiast samego blokowania reklam)
  --instaluj   po zbudowaniu instaluje na telefonie przez adb (USB, debugowanie USB włączone)
  -h, --help   ta pomoc

Zmienne środowiskowe:
  HUSHFEED_TAG, MORPHE_TAG    przypięcie wersji (domyślnie: najnowsze wydanie)
  PATCHES_MPP, MORPHE_JAR     własne, już pobrane pliki (pomija pobieranie)
  APP_NAME                    nazwa pod ikoną (domyślnie "TikTok Neo"; pusta = bez zmiany)
  ICON                        kwadratowy PNG 432-1024 px (domyślnie neo/icon.png; pusta = bez zmiany)
  JAVA                        ścieżka do Javy 21+
EOF
}

need() { command -v "$1" >/dev/null 2>&1 || die "brak programu '$1' ($2)"; }

check_java() {
  command -v "$JAVA" >/dev/null 2>&1 || die "brak Javy. Zainstaluj JDK 21+, np.: sudo apt install openjdk-21-jre"
  local v major
  v="$("$JAVA" -version 2>&1 | head -n1)"
  major="$(printf '%s' "$v" | sed -E 's/.*version "([0-9]+).*/\1/')"
  [[ "$major" =~ ^[0-9]+$ ]] || die "nie rozpoznano wersji Javy: $v"
  (( major >= 21 )) || die "Morphe wymaga Javy 21+, a masz $major. Zainstaluj openjdk-21."
}

# Zwraca URL pliku z wydania na GitHubie pasującego do wzorca (regex).
release_asset_url() {
  local repo="$1" tag="$2" pattern="$3" api json
  if [[ "$tag" == latest ]]; then
    api="https://api.github.com/repos/$repo/releases/latest"
  else
    api="https://api.github.com/repos/$repo/releases/tags/$tag"
  fi
  json="$(curl -fsSL -H 'Accept: application/vnd.github+json' "$api")" \
    || die "nie udało się pobrać informacji o wydaniu $repo ($tag)"
  printf '%s\n' "$json" \
    | grep -o '"browser_download_url": *"[^"]*"' \
    | sed -E 's/.*"(https[^"]*)"$/\1/' \
    | grep -E "$pattern" | head -n1
}

download() {
  local url="$1" dest="$2"
  if [[ -s "$dest" ]]; then return 0; fi
  info "Pobieram $(basename "$dest")"
  curl -fL --retry 3 -o "$dest.part" "$url" || die "pobieranie nie powiodło się: $url"
  mv "$dest.part" "$dest"
}

fetch_tools() {
  mkdir -p "$WORK"
  if [[ -n "${MORPHE_JAR:-}" ]]; then
    [[ -f "$MORPHE_JAR" ]] || die "MORPHE_JAR nie istnieje: $MORPHE_JAR"
  else
    local url
    url="$(release_asset_url "$MORPHE_REPO" "$MORPHE_TAG" 'morphe-desktop-.*-all\.jar$')"
    [[ -n "$url" ]] || die "nie znaleziono pliku morphe-desktop-*-all.jar w wydaniu $MORPHE_TAG"
    MORPHE_JAR="$WORK/$(basename "$url")"
    download "$url" "$MORPHE_JAR"
  fi

  if [[ -n "${PATCHES_MPP:-}" ]]; then
    [[ -f "$PATCHES_MPP" ]] || die "PATCHES_MPP nie istnieje: $PATCHES_MPP"
  else
    local url sums
    url="$(release_asset_url "$HUSHFEED_REPO" "$HUSHFEED_TAG" '\.mpp$')"
    [[ -n "$url" ]] || die "nie znaleziono pliku .mpp w wydaniu HushFeed $HUSHFEED_TAG"
    PATCHES_MPP="$WORK/$(basename "$url")"
    download "$url" "$PATCHES_MPP"

    # Weryfikacja sumy kontrolnej paczki łatek, jeśli wydanie ją publikuje.
    sums="$(release_asset_url "$HUSHFEED_REPO" "$HUSHFEED_TAG" 'SHA256SUMS(\.txt)?$' || true)"
    if [[ -n "$sums" ]]; then
      download "$sums" "$WORK/SHA256SUMS-$(basename "$PATCHES_MPP").txt"
      local want got
      want="$(grep -F "$(basename "$PATCHES_MPP")" "$WORK/SHA256SUMS-$(basename "$PATCHES_MPP").txt" | awk '{print $1}' | head -n1)"
      got="$(sha256sum "$PATCHES_MPP" | awk '{print $1}')"
      if [[ -n "$want" ]]; then
        [[ "$want" == "$got" ]] || { rm -f "$PATCHES_MPP"; die "zła suma SHA-256 paczki łatek (usunięto plik, uruchom ponownie)"; }
        green "Suma SHA-256 paczki łatek zgodna."
      fi
    fi
  fi
}

# Uruchamia podkomendę "list-*" Morphe; próbuje obu składni (z --patches i bez).
morphe_list() {
  local cmd="$1"
  "$JAVA" -jar "$MORPHE_JAR" "$cmd" --patches "$PATCHES_MPP" 2>/dev/null \
    || "$JAVA" -jar "$MORPHE_JAR" "$cmd" "$PATCHES_MPP" 2>/dev/null \
    || true
}

patch_exists() {
  local name="$1" list="$2"
  grep -Eiq "^[[:space:]]*Name:[[:space:]]*${name}[[:space:]]*$" <<<"$list" \
    || grep -Fqx "$name" <<<"$list"
}

show_versions() {
  info "Wersje TikToka obsługiwane przez tę paczkę łatek:"
  local v
  v="$(morphe_list list-versions)"
  if [[ -n "$v" ]]; then
    printf '%s\n' "$v" | grep -iE "$PACKAGE|[0-9]+\.[0-9]+\.[0-9]+" | head -n 20
    local ver
    ver="$(printf '%s\n' "$v" | grep -oE '[0-9]+\.[0-9]+\.[0-9]+' | head -n1)"
    if [[ -n "$ver" ]]; then
      echo
      echo "Pobierz ORYGINALNY TikTok $ver (pakiet $PACKAGE, arm64-v8a), np. z APKMirror:"
      echo "  https://www.apkmirror.com/?post_type=app_release&searchtype=apk&s=tiktok+$ver"
    fi
  else
    echo "  (nie udało się odczytać; sprawdź README HushFeed: https://github.com/$HUSHFEED_REPO)"
  fi
}

# Dokłada łatki "Change app name" i "Custom launcher icon" z opcjami.
# Korzysta z tablicy args i zmiennej list (lista łatek) z main().
add_branding() {
  local apk="$1"
  [[ -n "${list+x}" ]] || list="$(morphe_list list-patches)"
  if [[ -n "$APP_NAME" ]]; then
    if [[ -z "$list" ]] || patch_exists "Change app name" "$list"; then
      args+=(-e "Change app name" "-OappName=$APP_NAME")
      info "Nazwa pod ikoną: $APP_NAME"
    else
      echo "    (pomijam zmianę nazwy: brak łatki 'Change app name' w tej wersji łatek)"
    fi
  fi
  if [[ -n "$ICON" ]]; then
    [[ -f "$ICON" ]] || die "nie ma pliku ikony: $ICON"
    [[ "$(head -c 4 "$ICON" | tail -c 3)" == PNG ]] || die "ikona musi być plikiem PNG: $ICON"
    if [[ "$apk" == *.apkm ]]; then
      red "UWAGA: z plikiem .apkm łatka ikony na komputerze nie działa (HushFeed). Pomijam ikonę."
      red "       Żeby mieć ikonę, użyj zwykłego .apk tej samej wersji TikToka."
    elif [[ -z "$list" ]] || patch_exists "Custom launcher icon" "$list"; then
      args+=(-e "Custom launcher icon" "-OiconStyle=black" "-OiconBackground=#000000" "-OiconPicture=$ICON")
      info "Ikona: $ICON"
    else
      echo "    (pomijam ikonę: brak łatki 'Custom launcher icon' w tej wersji łatek)"
    fi
  fi
}

ensure_keystore() {
  mkdir -p "$KEYDIR"
  chmod 700 "$KEYDIR"
  if [[ ! -s "$KEYPASS_FILE" ]]; then
    ( umask 077; head -c 24 /dev/urandom | base64 | tr -d '/+=\n' > "$KEYPASS_FILE" )
  fi
  if [[ ! -s "$KEYSTORE" ]]; then
    need keytool "jest w pakiecie JDK"
    info "Tworzę Twój klucz podpisu: $KEYSTORE"
    keytool -genkeypair -noprompt -storetype PKCS12 -keystore "$KEYSTORE" \
      -alias "$KEY_ALIAS" -keyalg RSA -keysize 2048 -validity 36500 \
      -dname "CN=tiktokneo" \
      -storepass "$(cat "$KEYPASS_FILE")" -keypass "$(cat "$KEYPASS_FILE")" >/dev/null
    chmod 600 "$KEYSTORE"
    green "Klucz utworzony. Zachowaj folder $KEYDIR: bez tego samego klucza aktualizacja wymaga odinstalowania."
  fi
}

install_adb() {
  need adb "sudo apt install adb"
  info "Instaluję przez adb"
  local res
  if res="$(adb install -r "$OUT" 2>&1)"; then
    green "Zainstalowano."
  else
    printf '%s\n' "$res" >&2
    if grep -qE 'UPDATE_INCOMPATIBLE|signatures do not match' <<<"$res"; then
      red "Na telefonie jest TikTok z innym podpisem (np. oficjalny ze Sklepu Play)."
      red "Odinstaluj go (to usuwa dane lokalne, konto zostaje na serwerze TikToka):"
      red "  adb uninstall $PACKAGE"
      red "i uruchom ponownie: ./build.sh --instaluj <plik>"
    fi
    exit 1
  fi
}

main() {
  local mode=minimal do_install=0 check_only=0 apk=""
  while (($#)); do
    case "$1" in
      --pelny) mode=full ;;
      --instaluj) do_install=1 ;;
      --sprawdz) check_only=1 ;;
      -h|--help) usage; exit 0 ;;
      -*) usage; die "nieznana opcja: $1" ;;
      *) [[ -z "$apk" ]] || die "podaj jeden plik TikToka"; apk="$1" ;;
    esac
    shift
  done

  need curl "sudo apt install curl"
  need sha256sum "coreutils"
  check_java
  fetch_tools
  info "Patcher: $(basename "$MORPHE_JAR"), łatki: $(basename "$PATCHES_MPP")"

  if ((check_only)); then
    show_versions
    exit 0
  fi

  [[ -n "$apk" ]] || { usage; die "podaj plik oryginalnego TikToka (.apk lub .apkm)"; }
  [[ -f "$apk" ]] || die "plik nie istnieje: $apk"
  case "$apk" in *.apk|*.apkm) ;; *) die "oczekiwano pliku .apk lub .apkm: $apk" ;; esac
  info "Plik wejściowy: $apk"
  echo "    SHA-256: $(sha256sum "$apk" | awk '{print $1}')"
  show_versions

  local args=(patch -p "$PATCHES_MPP")
  if [[ "$mode" == minimal ]]; then
    local list p
    list="$(morphe_list list-patches)"
    args+=(--exclusive)
    for p in "${REQUIRED_PATCHES[@]}"; do
      if [[ -n "$list" ]] && ! patch_exists "$p" "$list"; then
        die "w paczce łatek nie ma łatki '$p'. Spróbuj: ./build.sh --pelny <plik>"
      fi
      args+=(-e "$p")
    done
    for p in "${OPTIONAL_PATCHES[@]}"; do
      if [[ -z "$list" ]] || patch_exists "$p" "$list"; then
        args+=(-e "$p")
      else
        echo "    (pomijam '$p': brak w tej wersji łatek)"
      fi
    done
    info "Tryb: tylko reklamy + menu ustawień"
  else
    info "Tryb: pełny (domyślny zestaw HushFeed)"
  fi
  add_branding "$apk"

  ensure_keystore
  local pass
  pass="$(cat "$KEYPASS_FILE")"
  args+=(--keystore "$KEYSTORE" --keystore-password "$pass"
         --keystore-entry-alias "$KEY_ALIAS" --keystore-entry-password "$pass"
         -t "$WORK/tmp" -o "$OUT" "$apk")

  info "Łatam (może potrwać kilka minut)"
  "$JAVA" -Xmx2g -jar "$MORPHE_JAR" "${args[@]}"
  [[ -s "$OUT" ]] || die "patcher nie utworzył $OUT"
  green "Gotowe: $OUT"

  if ((do_install)); then
    install_adb
  else
    echo "Zainstaluj: skopiuj plik na telefon i otwórz go albo uruchom: ./build.sh --instaluj $apk"
  fi
}

main "$@"
