#!/usr/bin/env bash
# Jedna komenda: instaluje wtyczkę tapety wideo dla KDE Plasma 6,
# pobiera tapetę z ośmiorniczką, ustawia ją na wszystkich pulpitach
# i porządkuje ikony na pulpicie (alfabetycznie, kolumnami od lewej, zablokowane).
#
# Uruchomienie (jako zwykły użytkownik, NIE przez sudo):
#   bash <(curl -fsSL https://raw.githubusercontent.com/vsake-clean/xt/claude/nice-darwin-sy3n8i/logoswap/install-kde.sh)
#
# Opcje (zmienne środowiskowe):
#   TAPETA=1920x1080   – inna rozdzielczość (domyślnie wykrywana: 1366x768 albo 1920x1080)
#   IKONY=0            – nie ruszaj ikon
set -euo pipefail

REPO_RAW="https://raw.githubusercontent.com/vsake-clean/xt/claude/nice-darwin-sy3n8i/logoswap"
PLUGIN_ID="luisbocanegra.smart.video.wallpaper.reborn"
PLUGIN_GIT="https://github.com/luisbocanegra/plasma-smart-video-wallpaper-reborn"
DEST="$HOME/.local/share/wallpapers/osmiorniczka"
APPLETSRC="$HOME/.config/plasma-org.kde.plasma.desktop-appletsrc"

info() { printf '\033[1;35m==>\033[0m %s\n' "$*"; }
warn() { printf '\033[1;33m[!]\033[0m %s\n' "$*"; }
die()  { printf '\033[1;31m[x]\033[0m %s\n' "$*"; exit 1; }

[ "$(id -u)" -eq 0 ] && die "Uruchom jako zwykły użytkownik (bez sudo). O hasło zapyta sam, gdy będzie trzeba."

# --- qdbus (różne nazwy w różnych dystrybucjach) ---
QDBUS=""
for q in qdbus6 qdbus-qt6 qdbus; do command -v "$q" >/dev/null && { QDBUS="$q"; break; }; done
[ -n "$QDBUS" ] || die "Nie znaleziono qdbus (pakiet qt6-tools / qdbus-qt6). Zainstaluj go i uruchom ponownie."

plasma_js() { "$QDBUS" org.kde.plasmashell /PlasmaShell org.kde.PlasmaShell.evaluateScript "$1"; }

plugin_installed() {
  [ -d "$HOME/.local/share/plasma/wallpapers/$PLUGIN_ID" ] ||
  [ -d "/usr/share/plasma/wallpapers/$PLUGIN_ID" ] ||
  [ -d "/usr/local/share/plasma/wallpapers/$PLUGIN_ID" ]
}

build_from_source() {
  info "Buduję wtyczkę ze źródeł..."
  local tmp; tmp="$(mktemp -d)"
  git clone --depth 1 "$PLUGIN_GIT" "$tmp/plugin"
  (cd "$tmp/plugin" && sh ./install.sh)
  rm -rf "$tmp"
}

# --- 1. Wtyczka + kodeki ---
if plugin_installed; then
  info "Wtyczka Smart Video Wallpaper Reborn już jest."
else
  info "Instaluję wtyczkę Smart Video Wallpaper Reborn i kodeki wideo (zapyta o hasło)..."
  . /etc/os-release 2>/dev/null || true
  ids=" ${ID:-} ${ID_LIKE:-} "
  if command -v pacman >/dev/null; then
    sudo pacman -S --needed --noconfirm qt6-multimedia qt6-multimedia-ffmpeg git
    if command -v yay >/dev/null; then yay -S --needed --noconfirm plasma6-wallpapers-smart-video-wallpaper-reborn
    elif command -v paru >/dev/null; then paru -S --needed --noconfirm plasma6-wallpapers-smart-video-wallpaper-reborn
    else
      sudo pacman -S --needed --noconfirm base-devel cmake extra-cmake-modules libplasma
      build_from_source
    fi
  elif command -v dnf >/dev/null; then
    sudo dnf install -y qt6-qtmultimedia plasma-smart-video-wallpaper-reborn || {
      sudo dnf install -y git gcc-c++ cmake extra-cmake-modules libplasma-devel qt6-qtmultimedia-devel
      build_from_source; }
  elif command -v zypper >/dev/null; then
    sudo zypper --non-interactive install git gcc-c++ cmake kf6-extra-cmake-modules libplasma6-devel qt6-multimedia-devel
    build_from_source
  elif command -v apt-get >/dev/null; then
    sudo apt-get update
    sudo apt-get install -y libqt6multimedia6 qml6-module-qtmultimedia git g++ cmake extra-cmake-modules \
      libplasma-dev qt6-base-dev qt6-declarative-dev
    build_from_source
  else
    warn "Nieznana dystrybucja ($ids). Instaluję ze źródeł, zależności musisz mieć sam."
    build_from_source
  fi
  plugin_installed || die "Wtyczka się nie zainstalowała. Zainstaluj ją ręcznie: Pulpit > PPM > Skonfiguruj pulpit i tapetę > Pobierz nowe wtyczki > 'Smart Video Wallpaper Reborn', potem uruchom tę komendę ponownie."
fi

# --- 2. Tapeta ---
if [ -z "${TAPETA:-}" ]; then
  w=0
  if command -v kscreen-doctor >/dev/null; then
    w="$(kscreen-doctor -o 2>/dev/null | sed 's/\x1b\[[0-9;]*m//g' | grep -oE 'Geometry: [0-9]+,[0-9]+ [0-9]+x' | head -1 | grep -oE '[0-9]+x$' | tr -d x || true)"
  fi
  if [ "${w:-0}" -gt 1400 ] 2>/dev/null; then TAPETA=1920x1080; else TAPETA=1366x768; fi
fi
mkdir -p "$DEST"
FILE="$DEST/tapeta_${TAPETA}.mp4"
info "Pobieram tapetę $TAPETA..."
curl -fL --progress-bar -o "$FILE" "$REPO_RAW/tapeta_${TAPETA}.mp4" ||
  die "Nie ma tapety w rozdzielczości $TAPETA (są: 1366x768, 1920x1080)."

# --- 3. Kopia zapasowa ustawień pulpitu ---
[ -f "$APPLETSRC" ] && cp "$APPLETSRC" "$APPLETSRC.bak-$(date +%Y%m%d-%H%M%S)" &&
  info "Kopia ustawień pulpitu: $APPLETSRC.bak-*"

# --- 4. Ustawienie tapety ---
info "Ustawiam tapetę na wszystkich pulpitach..."
URL="file://$FILE"
VIDEOS='[{"filename":"'"$URL"'","enabled":true,"duration":0,"customDuration":0,"playbackRate":0,"alternativePlaybackRate":0,"loop":false,"dayNightPhase":0}]'
VIDEOS_JS="${VIDEOS//\"/\\\"}"
plasma_js "
desktops().forEach(function (d) {
  d.wallpaperPlugin = '$PLUGIN_ID';
  d.currentConfigGroup = ['Wallpaper', '$PLUGIN_ID', 'General'];
  d.writeConfig('VideoUrls', \"$VIDEOS_JS\");
  d.writeConfig('FillMode', 2);
  d.writeConfig('BackgroundColor', '#000000');
  d.writeConfig('MuteMode', 5);
  d.reloadConfig();
});"

# --- 5. Ikony ---
if [ "${IKONY:-1}" = "1" ]; then
  info "Porządkuję ikony: alfabetycznie, kolumnami od lewej, zablokowane..."
  plasma_js "
desktops().forEach(function (d) {
  if (d.type !== 'org.kde.plasma.folder') return;
  d.currentConfigGroup = ['General'];
  d.writeConfig('positions', []);
  d.writeConfig('sortMode', 1);
  d.writeConfig('sortDirsFirst', true);
  d.writeConfig('arrangement', 1);
  d.writeConfig('alignment', 0);
  d.writeConfig('locked', true);
  d.reloadConfig();
});"
fi

info "Gotowe! Tapeta: $FILE"
echo "   Jeśli pulpit jest czarny: wyloguj się i zaloguj ponownie (kodeki wideo)."
echo "   Ikony odblokujesz: PPM na pulpicie > Ikony > odznacz 'Zablokuj'."
echo "   Cofnięcie zmian pulpitu: cp $APPLETSRC.bak-<data> $APPLETSRC && plasmashell --replace &"
